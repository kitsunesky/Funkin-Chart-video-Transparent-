package com.example.export

import android.graphics.Bitmap
import android.os.Build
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
 * Animated WebP Alpha exporter: encodes each rendered stage frame using Android's lossless WebP
 * encoder (preserving 8-bit alpha) and muxes them into an animated RIFF WEBP container
 * (VP8X + ANIM + ANMF chunks).
 */
object WebpAlphaExporter {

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
    val frameDurationMs = (1000.0 / fps).toInt().coerceAtLeast(16)

    val renderer = FnfStageBitmapRenderer(width, height)
    val frameBuffer = ByteArrayOutputStream(256 * 1024)
    val payloads = ArrayList<ByteArray>(totalFrames)

    @Suppress("DEPRECATION")
    val compressFmt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      Bitmap.CompressFormat.WEBP_LOSSLESS
    } else {
      Bitmap.CompressFormat.WEBP
    }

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
      frameBuffer.reset()
      bmp.compress(compressFmt, 92, frameBuffer)
      val singleWebp = frameBuffer.toByteArray()
      payloads.add(extractWebpFramePayload(singleWebp))

      if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
        val pct = (frameIdx + 1).toFloat() / totalFrames.toFloat()
        onProgress(pct * 0.92f, "Encoding WebP Alpha frame ${frameIdx + 1} / $totalFrames")
      }
    }

    onProgress(0.95f, "Muxing animated WebP container...")
    muxWebpChunksToAnimatedWebp(
      framePayloads = payloads,
      width = width,
      height = height,
      frameDurationMs = frameDurationMs,
      outputStream = outputStream,
    )
    onProgress(1f, "WebP Alpha export complete")
  }

  /**
   * Strips RIFF/WEBP container and metadata headers from a single-frame WebP file, retaining
   * image bitstream chunks (`ALPH`, `VP8 `, `VP8L`) ready to embed inside an `ANMF` frame chunk.
   */
  internal fun extractWebpFramePayload(singleFrameWebp: ByteArray): ByteArray {
    require(singleFrameWebp.size >= 12) { "Invalid WebP frame bytes." }
    val riffTag = String(singleFrameWebp, 0, 4, Charsets.US_ASCII)
    val webpTag = String(singleFrameWebp, 8, 4, Charsets.US_ASCII)
    require(riffTag == "RIFF" && webpTag == "WEBP") { "Expected RIFF/WEBP header." }

    val out = ByteArrayOutputStream(singleFrameWebp.size)
    var offset = 12
    while (offset + 8 <= singleFrameWebp.size) {
      val chunkId = String(singleFrameWebp, offset, 4, Charsets.US_ASCII)
      val chunkSize = readIntLE(singleFrameWebp, offset + 4)
      val paddedSize = chunkSize + (chunkSize and 1)
      val totalChunkBytes = 8 + paddedSize
      if (chunkSize < 0 || offset + 8 + chunkSize > singleFrameWebp.size) break

      if (chunkId == "ALPH" || chunkId == "VP8 " || chunkId == "VP8L") {
        val available = minOf(totalChunkBytes, singleFrameWebp.size - offset)
        out.write(singleFrameWebp, offset, available)
        if ((chunkSize and 1) == 1 && available < totalChunkBytes) {
          out.write(0)
        }
      }
      offset += totalChunkBytes
    }
    return out.toByteArray()
  }

  internal fun muxWebpChunksToAnimatedWebp(
    framePayloads: List<ByteArray>,
    width: Int,
    height: Int,
    frameDurationMs: Int,
    outputStream: OutputStream,
  ) {
    require(framePayloads.isNotEmpty()) { "At least one WebP frame is required." }
    require(width in 1..16_777_215 && height in 1..16_777_215)

    // VP8X (10 bytes): flags = Animation (0x02) + Alpha (0x10) = 0x12
    val vp8xPayload = ByteArray(10).apply {
      this[0] = 0x12
      writeUint24LE(this, 4, width - 1)
      writeUint24LE(this, 7, height - 1)
    }

    // ANIM (6 bytes): background color = transparent black (0), loop count = 0 (infinite)
    val animPayload = ByteArray(6)

    // Precompute total RIFF payload size
    var anmfTotalBytes = 0
    for (payload in framePayloads) {
      val anmfDataLen = 16 + payload.size
      val paddedAnmfDataLen = anmfDataLen + (anmfDataLen and 1)
      anmfTotalBytes += 8 + paddedAnmfDataLen
    }

    val riffPayloadSize = 4 + (8 + vp8xPayload.size) + (8 + animPayload.size) + anmfTotalBytes

    BufferedOutputStream(outputStream, 64 * 1024).use { out ->
      out.write("RIFF".toByteArray(Charsets.US_ASCII))
      writeIntLE(out, riffPayloadSize)
      out.write("WEBP".toByteArray(Charsets.US_ASCII))

      writeChunk(out, "VP8X", vp8xPayload)
      writeChunk(out, "ANIM", animPayload)

      val durClamped = frameDurationMs.coerceIn(1, 16_777_215)
      val anmfHeader = ByteArray(16)
      writeUint24LE(anmfHeader, 0, 0) // x
      writeUint24LE(anmfHeader, 3, 0) // y
      writeUint24LE(anmfHeader, 6, width - 1)
      writeUint24LE(anmfHeader, 9, height - 1)
      writeUint24LE(anmfHeader, 12, durClamped)
      // Flags byte: bit 1 = blending (1 = do not blend), bit 0 = disposal (1 = dispose to bg -> 0x03; wait: let's check WebP spec!)
      // WebP ANMF flags: bit 0 (LSB) = Disposal method (1 = dispose to bg), bit 1 = Blending method (1 = do not blend).
      // 0x03 ensures clean frame-by-frame transparency replacement!
      anmfHeader[15] = 0x03

      for (payload in framePayloads) {
        val dataSize = 16 + payload.size
        out.write("ANMF".toByteArray(Charsets.US_ASCII))
        writeIntLE(out, dataSize)
        out.write(anmfHeader)
        out.write(payload)
        if ((dataSize and 1) == 1) out.write(0)
      }
      out.flush()
    }
  }

  private fun writeChunk(out: OutputStream, fourCc: String, payload: ByteArray) {
    out.write(fourCc.toByteArray(Charsets.US_ASCII))
    writeIntLE(out, payload.size)
    out.write(payload)
    if ((payload.size and 1) == 1) out.write(0)
  }

  private fun readIntLE(buf: ByteArray, offset: Int): Int =
    (buf[offset].toInt() and 0xFF) or
      ((buf[offset + 1].toInt() and 0xFF) shl 8) or
      ((buf[offset + 2].toInt() and 0xFF) shl 16) or
      ((buf[offset + 3].toInt() and 0xFF) shl 24)

  private fun writeIntLE(out: OutputStream, value: Int) {
    out.write(value and 0xFF)
    out.write((value ushr 8) and 0xFF)
    out.write((value ushr 16) and 0xFF)
    out.write((value ushr 24) and 0xFF)
  }

  private fun writeUint24LE(buf: ByteArray, offset: Int, value: Int) {
    buf[offset] = (value and 0xFF).toByte()
    buf[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    buf[offset + 2] = ((value ushr 16) and 0xFF).toByte()
  }
}
