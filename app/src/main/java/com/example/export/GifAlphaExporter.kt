package com.example.export

import com.example.model.CustomHudConfig
import com.example.model.CustomNoteskin
import com.example.model.CustomSplash
import com.example.model.FnfChart
import com.example.model.ModchartEvent
import com.example.render.FnfStageBitmapRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil

/**
 * Pure-Kotlin GIF89a animated exporter with true per-frame binary transparency
 * (index 255 = transparent color key with disposal method 2 = restore to background).
 */
object GifAlphaExporter {

  private const val TRANSPARENT_INDEX = 255

  // 256-entry RGB Global Color Table:
  // 0..251 = 6x7x6 RGB cube, 252..254 = neutral mid-grays, 255 = transparent key.
  private val globalColorTable: ByteArray by lazy {
    val gct = ByteArray(256 * 3)
    var idx = 0
    val rbSteps = intArrayOf(0, 51, 102, 153, 204, 255)
    val gSteps = intArrayOf(0, 42, 85, 128, 170, 212, 255)
    for (r in rbSteps) {
      for (g in gSteps) {
        for (b in rbSteps) {
          gct[idx++] = r.toByte()
          gct[idx++] = g.toByte()
          gct[idx++] = b.toByte()
        }
      }
    }
    val extraGrays = intArrayOf(32, 96, 224)
    for (gray in extraGrays) {
      gct[idx++] = gray.toByte()
      gct[idx++] = gray.toByte()
      gct[idx++] = gray.toByte()
    }
    // Index 255 (transparent color key)
    gct[idx++] = 0
    gct[idx++] = 0
    gct[idx] = 0
    gct
  }

  suspend fun export(
    outputStream: OutputStream,
    chart: FnfChart,
    events: List<ModchartEvent>,
    settings: ExportSettings,
    noteskin: CustomNoteskin? = null,
    customSplash: CustomSplash? = null,
    customHud: CustomHudConfig = CustomHudConfig(),
    onProgress: (Float, String) -> Unit,
  ) = withContext(Dispatchers.Default) {
    val width = settings.resolution.width
    val height = settings.resolution.height
    val fps = settings.fps.coerceIn(15, 60)
    val durationMs = (settings.endMs - settings.startMs).coerceAtLeast(250.0)
    val totalFrames = ceil((durationMs / 1000.0) * fps).toInt().coerceAtLeast(1)
    val delayCs = ((100.0 / fps).toInt()).coerceIn(2, 100)

    val renderer = FnfStageBitmapRenderer(width, height)
    val argbPixels = IntArray(width * height)
    val indexed = ByteArray(width * height)

    BufferedOutputStream(outputStream, 64 * 1024).use { out ->
      writeGifHeader(out, width, height)

      for (frameIdx in 0 until totalFrames) {
        coroutineContext.ensureActive()
        val timeMs = settings.startMs + (frameIdx * 1000.0 / fps)
        val bmp = renderer.renderFrame(
          chart = chart,
          events = events,
          timeMs = timeMs,
          downscroll = settings.downscroll,
          showOpponent = settings.showOpponent,
          showPlayer = settings.showPlayer,
          middlescroll = settings.middlescroll,
          showHealthBar = settings.showHealthBar,
          showSplashes = settings.showSplashes,
          noteskin = noteskin,
          customSplash = customSplash,
          customHud = customHud,
          windowConfig = settings.windowConfig,
        )
        bmp.getPixels(argbPixels, 0, width, 0, 0, width, height)
        quantizePremulArgbToIndexed(argbPixels, indexed)
        writeGifFrame(out, width, height, delayCs, indexed)

        if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
          onProgress(
            (frameIdx + 1).toFloat() / totalFrames.toFloat(),
            "Encoding GIF Alpha frame ${frameIdx + 1} / $totalFrames",
          )
        }
      }

      out.write(0x3B) // GIF Trailer
      out.flush()
    }
    onProgress(1f, "GIF Alpha export complete")
  }

  /**
   * Direct IntArray (premultiplied or straight ARGB pixels) GIF encoder for deterministic JVM unit tests.
   */
  internal fun encodeRgbaFramesToGif(
    frames: List<IntArray>,
    width: Int,
    height: Int,
    fps: Int,
    outputStream: OutputStream,
  ) {
    require(frames.isNotEmpty()) { "At least one frame is required." }
    require(width in 1..65535 && height in 1..65535)
    val delayCs = ((100.0 / fps.coerceIn(1, 60)).toInt()).coerceIn(2, 100)
    val indexed = ByteArray(width * height)

    BufferedOutputStream(outputStream, 32 * 1024).use { out ->
      writeGifHeader(out, width, height)
      for (pixels in frames) {
        require(pixels.size == width * height) { "Frame buffer size mismatch." }
        quantizePremulArgbToIndexed(pixels, indexed)
        writeGifFrame(out, width, height, delayCs, indexed)
      }
      out.write(0x3B)
      out.flush()
    }
  }

  private fun quantizePremulArgbToIndexed(argb: IntArray, outIndexed: ByteArray) {
    for (i in argb.indices) {
      val px = argb[i]
      val a = (px ushr 24) and 0xFF
      if (a < 96) {
        outIndexed[i] = TRANSPARENT_INDEX.toByte()
        continue
      }
      val rRaw = (px ushr 16) and 0xFF
      val gRaw = (px ushr 8) and 0xFF
      val bRaw = px and 0xFF
      val r = if (a < 255) ((rRaw * 255) / a).coerceIn(0, 255) else rRaw
      val g = if (a < 255) ((gRaw * 255) / a).coerceIn(0, 255) else gRaw
      val b = if (a < 255) ((bRaw * 255) / a).coerceIn(0, 255) else bRaw

      val ri = (r * 5 + 127) / 255
      val gi = (g * 6 + 127) / 255
      val bi = (b * 5 + 127) / 255
      outIndexed[i] = ((ri * 7 + gi) * 6 + bi).toByte()
    }
  }

  private fun writeGifHeader(out: OutputStream, width: Int, height: Int) {
    out.write("GIF89a".toByteArray(Charsets.US_ASCII))
    writeShortLE(out, width)
    writeShortLE(out, height)
    // Logical Screen Descriptor: GCT flag = 1, color res = 7, sort = 0, GCT size = 7 (256 colors) -> 0xF7
    out.write(0xF7)
    out.write(TRANSPARENT_INDEX) // Background Color Index
    out.write(0x00) // Pixel Aspect Ratio
    out.write(globalColorTable)

    // NETSCAPE2.0 Infinite Loop Application Extension
    out.write(0x21)
    out.write(0xFF)
    out.write(0x0B)
    out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
    out.write(0x03)
    out.write(0x01)
    writeShortLE(out, 0) // loop forever
    out.write(0x00)
  }

  private fun writeGifFrame(
    out: OutputStream,
    width: Int,
    height: Int,
    delayCs: Int,
    indexed: ByteArray,
  ) {
    // Graphic Control Extension: disposal = 2 (restore to background/transparent), transparent color = 1 -> 0x09
    out.write(0x21)
    out.write(0xF9)
    out.write(0x04)
    out.write(0x09)
    writeShortLE(out, delayCs)
    out.write(TRANSPARENT_INDEX)
    out.write(0x00)

    // Image Descriptor
    out.write(0x2C)
    writeShortLE(out, 0)
    writeShortLE(out, 0)
    writeShortLE(out, width)
    writeShortLE(out, height)
    out.write(0x00) // No local color table

    // LZW Image Data (minimum code size = 8)
    out.write(0x08)
    writeLzwEncodedData(out, indexed)
    out.write(0x00) // Block Terminator
  }

  private fun writeLzwEncodedData(out: OutputStream, pixels: ByteArray) {
    val clearCode = 256
    val eoiCode = 257
    val maxTableSize = 4096
    // Open-addressing hash table for (prefix << 8) | suffix -> code
    val hashSize = 8192
    val keys = IntArray(hashSize) { -1 }
    val codes = IntArray(hashSize)

    fun resetDict() {
      keys.fill(-1)
    }

    var nextCode = 258
    var codeBits = 9
    var nextBump = 512

    var bitBuf = 0L
    var bitCount = 0
    val subBlock = ByteArray(255)
    var subLen = 0

    fun flushSubBlock() {
      if (subLen > 0) {
        out.write(subLen)
        out.write(subBlock, 0, subLen)
        subLen = 0
      }
    }

    fun emitCode(code: Int) {
      bitBuf = bitBuf or ((code.toLong() and 0xFFFL) shl bitCount)
      bitCount += codeBits
      while (bitCount >= 8) {
        subBlock[subLen++] = (bitBuf and 0xFFL).toByte()
        if (subLen == 255) flushSubBlock()
        bitBuf = bitBuf ushr 8
        bitCount -= 8
      }
    }

    resetDict()
    emitCode(clearCode)

    if (pixels.isNotEmpty()) {
      var ent = pixels[0].toInt() and 0xFF
      for (i in 1 until pixels.size) {
        val c = pixels[i].toInt() and 0xFF
        val key = (ent shl 8) or c
        var slot = ((key * 0x9E37) ushr 4) and (hashSize - 1)
        var found = -1
        while (keys[slot] != -1) {
          if (keys[slot] == key) {
            found = codes[slot]
            break
          }
          slot = (slot + 1) and (hashSize - 1)
        }
        if (found != -1) {
          ent = found
        } else {
          emitCode(ent)
          if (nextCode < maxTableSize) {
            keys[slot] = key
            codes[slot] = nextCode++
            if (nextCode > nextBump && codeBits < 12) {
              codeBits++
              nextBump = nextBump shl 1
            }
          } else {
            emitCode(clearCode)
            resetDict()
            nextCode = 258
            codeBits = 9
            nextBump = 512
          }
          ent = c
        }
      }
      emitCode(ent)
    }

    emitCode(eoiCode)
    if (bitCount > 0) {
      subBlock[subLen++] = (bitBuf and 0xFFL).toByte()
    }
    flushSubBlock()
  }

  private fun writeShortLE(out: OutputStream, value: Int) {
    out.write(value and 0xFF)
    out.write((value ushr 8) and 0xFF)
  }
}
