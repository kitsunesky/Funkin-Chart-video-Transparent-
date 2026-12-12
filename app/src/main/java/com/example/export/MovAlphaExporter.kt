package com.example.export

import android.content.Context
import android.graphics.Bitmap
import com.example.model.CustomHudConfig
import com.example.model.CustomNoteskin
import com.example.model.CustomSplash
import com.example.model.FnfChart
import com.example.model.ModchartEvent
import com.example.render.FnfStageBitmapRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil

/**
 * Exports a transparent QuickTime .mov video encoded as 32-bit RGBA PNG frames
 * ('png ' video track with depth=32) for lossless alpha support across desktop & mobile editors.
 */
object MovAlphaExporter {

  suspend fun export(
    context: Context,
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

    val renderer = FnfStageBitmapRenderer(width, height)
    val pngBuffer = ByteArrayOutputStream(256 * 1024)
    val tempFile = File.createTempFile("fnf_alpha_", ".mov", context.cacheDir)

    val frameSizes = IntArray(totalFrames)
    val chunkOffsets = IntArray(totalFrames)

    try {
      RandomAccessFile(tempFile, "rw").use { raf ->
        // 1. ftyp box ('qt  ')
        val ftyp = buildFtypAtom()
        raf.write(ftyp)

        // 2. mdat header placeholder (patch exact size after writing frames)
        val mdatOffset = raf.filePointer
        raf.writeInt(0)
        raf.write("mdat".toByteArray(Charsets.US_ASCII))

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
          pngBuffer.reset()
          bmp.compress(Bitmap.CompressFormat.PNG, 100, pngBuffer)
          val frameBytes = pngBuffer.toByteArray()

          val framePos = raf.filePointer
          check(framePos + frameBytes.size <= Int.MAX_VALUE.toLong()) {
            "MOV file exceeds 2GB 32-bit QuickTime offset limit."
          }
          chunkOffsets[frameIdx] = framePos.toInt()
          frameSizes[frameIdx] = frameBytes.size
          raf.write(frameBytes)

          if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
            val pct = (frameIdx + 1).toFloat() / totalFrames.toFloat()
            onProgress(0.02f + pct * 0.90f, "Encoding MOV Alpha frame ${frameIdx + 1} / $totalFrames")
          }
        }

        val mdatEnd = raf.filePointer
        val mdatSize = (mdatEnd - mdatOffset).toInt()
        raf.seek(mdatOffset)
        raf.writeInt(mdatSize)
        raf.seek(mdatEnd)

        onProgress(0.94f, "Muxing QuickTime MOV Alpha atoms...")
        val moov = buildMoovAtom(
          width = width,
          height = height,
          fps = fps,
          frameSizes = frameSizes,
          chunkOffsets = chunkOffsets,
        )
        raf.write(moov)
      }

      onProgress(0.97f, "Writing MOV file...")
      FileInputStream(tempFile).use { input ->
        input.copyTo(outputStream, bufferSize = 64 * 1024)
      }
      outputStream.flush()
      onProgress(1f, "MOV Alpha export complete")
    } finally {
      tempFile.delete()
    }
  }

  /**
   * In-memory QuickTime PNG-in-MOV muxer primarily used for deterministic verification tests.
   */
  fun muxPngFramesToMov(
    frames: List<ByteArray>,
    width: Int,
    height: Int,
    fps: Int,
    outputStream: OutputStream,
  ) {
    require(frames.isNotEmpty()) { "At least one PNG frame is required." }
    val ftyp = buildFtypAtom()
    val mdatPayloadSize = frames.sumOf { it.size }
    val mdatHeaderSize = 8
    val chunkOffsets = IntArray(frames.size)
    val frameSizes = IntArray(frames.size)

    var cursor = ftyp.size + mdatHeaderSize
    frames.forEachIndexed { idx, bytes ->
      chunkOffsets[idx] = cursor
      frameSizes[idx] = bytes.size
      cursor += bytes.size
    }

    val moov = buildMoovAtom(
      width = width,
      height = height,
      fps = fps,
      frameSizes = frameSizes,
      chunkOffsets = chunkOffsets,
    )

    outputStream.write(ftyp)
    writeIntBE(outputStream, mdatHeaderSize + mdatPayloadSize)
    outputStream.write("mdat".toByteArray(Charsets.US_ASCII))
    frames.forEach { outputStream.write(it) }
    outputStream.write(moov)
    outputStream.flush()
  }

  private fun buildFtypAtom(): ByteArray {
    val out = ByteArrayOutputStream(24)
    out.write("qt  ".toByteArray(Charsets.US_ASCII))
    writeIntBE(out, 0x00000200)
    out.write("qt  ".toByteArray(Charsets.US_ASCII))
    return atom("ftyp", out.toByteArray())
  }

  private fun buildMoovAtom(
    width: Int,
    height: Int,
    fps: Int,
    frameSizes: IntArray,
    chunkOffsets: IntArray,
  ): ByteArray {
    val durationUnits = frameSizes.size
    val mvhd = buildMvhdAtom(timescale = fps, duration = durationUnits)
    val trak = buildTrakAtom(
      width = width,
      height = height,
      fps = fps,
      duration = durationUnits,
      frameSizes = frameSizes,
      chunkOffsets = chunkOffsets,
    )
    return atom("moov", mvhd + trak)
  }

  private fun buildMvhdAtom(timescale: Int, duration: Int): ByteArray {
    val out = ByteArrayOutputStream(100)
    writeIntBE(out, 0) // version + flags
    writeIntBE(out, 0) // creation time
    writeIntBE(out, 0) // modification time
    writeIntBE(out, timescale)
    writeIntBE(out, duration)
    writeIntBE(out, 0x00010000) // preferred rate 1.0
    writeShortBE(out, 0x0100) // preferred volume 1.0
    out.write(ByteArray(10)) // reserved
    writeUnityMatrix(out)
    repeat(6) { writeIntBE(out, 0) } // preview/poster/selection
    writeIntBE(out, 2) // next track ID
    return atom("mvhd", out.toByteArray())
  }

  private fun buildTrakAtom(
    width: Int,
    height: Int,
    fps: Int,
    duration: Int,
    frameSizes: IntArray,
    chunkOffsets: IntArray,
  ): ByteArray {
    val tkhd = buildTkhdAtom(width, height, duration)
    val mdia = buildMdiaAtom(width, height, fps, duration, frameSizes, chunkOffsets)
    return atom("trak", tkhd + mdia)
  }

  private fun buildTkhdAtom(width: Int, height: Int, duration: Int): ByteArray {
    val out = ByteArrayOutputStream(84)
    writeIntBE(out, 0x0000000F) // version 0, enabled | inMovie | inPreview | inPoster
    writeIntBE(out, 0) // creation
    writeIntBE(out, 0) // modification
    writeIntBE(out, 1) // track ID
    writeIntBE(out, 0) // reserved
    writeIntBE(out, duration)
    out.write(ByteArray(8)) // reserved
    writeShortBE(out, 0) // layer
    writeShortBE(out, 0) // alternate group
    writeShortBE(out, 0) // volume
    writeShortBE(out, 0) // reserved
    writeUnityMatrix(out)
    writeIntBE(out, width shl 16)
    writeIntBE(out, height shl 16)
    return atom("tkhd", out.toByteArray())
  }

  private fun buildMdiaAtom(
    width: Int,
    height: Int,
    fps: Int,
    duration: Int,
    frameSizes: IntArray,
    chunkOffsets: IntArray,
  ): ByteArray {
    val mdhd = buildMdhdAtom(timescale = fps, duration = duration)
    val hdlr = buildHdlrAtom()
    val minf = buildMinfAtom(width, height, frameSizes, chunkOffsets)
    return atom("mdia", mdhd + hdlr + minf)
  }

  private fun buildMdhdAtom(timescale: Int, duration: Int): ByteArray {
    val out = ByteArrayOutputStream(24)
    writeIntBE(out, 0) // version + flags
    writeIntBE(out, 0) // creation
    writeIntBE(out, 0) // modification
    writeIntBE(out, timescale)
    writeIntBE(out, duration)
    writeShortBE(out, 0x55C4) // language 'und'
    writeShortBE(out, 0) // quality
    return atom("mdhd", out.toByteArray())
  }

  private fun buildHdlrAtom(): ByteArray {
    val out = ByteArrayOutputStream(38)
    writeIntBE(out, 0) // version + flags
    out.write("mhlr".toByteArray(Charsets.US_ASCII)) // component type
    out.write("vide".toByteArray(Charsets.US_ASCII)) // component subtype
    writeIntBE(out, 0) // manufacturer
    writeIntBE(out, 0) // flags
    writeIntBE(out, 0) // flags mask
    val label = "VideoHandler".toByteArray(Charsets.US_ASCII)
    out.write(label.size)
    out.write(label)
    return atom("hdlr", out.toByteArray())
  }

  private fun buildMinfAtom(
    width: Int,
    height: Int,
    frameSizes: IntArray,
    chunkOffsets: IntArray,
  ): ByteArray {
    val vmhd = ByteArrayOutputStream(12).apply {
      writeIntBE(this, 0x00000001) // version 0, flags = 1
      writeShortBE(this, 0) // graphics mode
      writeShortBE(this, 0) // opcolor R
      writeShortBE(this, 0) // opcolor G
      writeShortBE(this, 0) // opcolor B
    }.let { atom("vmhd", it.toByteArray()) }

    val urlAtom = atom("url ", byteArrayOf(0, 0, 0, 1))
    val dref = ByteArrayOutputStream(8 + urlAtom.size).apply {
      writeIntBE(this, 0) // version + flags
      writeIntBE(this, 1) // entry count
      write(urlAtom)
    }.let { atom("dref", it.toByteArray()) }
    val dinf = atom("dinf", dref)

    val stbl = buildStblAtom(width, height, frameSizes, chunkOffsets)
    return atom("minf", vmhd + dinf + stbl)
  }

  private fun buildStblAtom(
    width: Int,
    height: Int,
    frameSizes: IntArray,
    chunkOffsets: IntArray,
  ): ByteArray {
    // stsd -> 'png ' 32-bit RGBA sample entry
    val sampleEntryPayload = ByteArrayOutputStream(78).apply {
      write(ByteArray(6)) // reserved
      writeShortBE(this, 1) // data ref index
      writeShortBE(this, 0) // version
      writeShortBE(this, 0) // revision
      write("appl".toByteArray(Charsets.US_ASCII)) // vendor
      writeIntBE(this, 0) // temporal quality
      writeIntBE(this, 0x00000200) // spatial quality
      writeShortBE(this, width)
      writeShortBE(this, height)
      writeIntBE(this, 0x00480000) // 72 dpi horiz
      writeIntBE(this, 0x00480000) // 72 dpi vert
      writeIntBE(this, 0) // data size
      writeShortBE(this, 1) // frame count
      val compressorName = ByteArray(32)
      compressorName[0] = 3
      compressorName[1] = 'P'.code.toByte()
      compressorName[2] = 'N'.code.toByte()
      compressorName[3] = 'G'.code.toByte()
      write(compressorName)
      writeShortBE(this, 32) // 32-bit RGBA depth for Alpha transparency
      writeShortBE(this, 0xFFFF) // color table ID = -1
    }.toByteArray()
    val pngSampleEntry = atom("png ", sampleEntryPayload)
    val stsd = ByteArrayOutputStream(8 + pngSampleEntry.size).apply {
      writeIntBE(this, 0)
      writeIntBE(this, 1)
      write(pngSampleEntry)
    }.let { atom("stsd", it.toByteArray()) }

    val stts = ByteArrayOutputStream(16).apply {
      writeIntBE(this, 0)
      writeIntBE(this, 1)
      writeIntBE(this, frameSizes.size)
      writeIntBE(this, 1)
    }.let { atom("stts", it.toByteArray()) }

    val stsc = ByteArrayOutputStream(20).apply {
      writeIntBE(this, 0)
      writeIntBE(this, 1)
      writeIntBE(this, 1) // first chunk
      writeIntBE(this, 1) // samples per chunk
      writeIntBE(this, 1) // sample description index
    }.let { atom("stsc", it.toByteArray()) }

    val stsz = ByteArrayOutputStream(12 + frameSizes.size * 4).apply {
      writeIntBE(this, 0)
      writeIntBE(this, 0) // variable sample size
      writeIntBE(this, frameSizes.size)
      frameSizes.forEach { writeIntBE(this, it) }
    }.let { atom("stsz", it.toByteArray()) }

    val stco = ByteArrayOutputStream(8 + chunkOffsets.size * 4).apply {
      writeIntBE(this, 0)
      writeIntBE(this, chunkOffsets.size)
      chunkOffsets.forEach { writeIntBE(this, it) }
    }.let { atom("stco", it.toByteArray()) }

    return atom("stbl", stsd + stts + stsc + stsz + stco)
  }

  private fun writeUnityMatrix(out: ByteArrayOutputStream) {
    writeIntBE(out, 0x00010000)
    writeIntBE(out, 0)
    writeIntBE(out, 0)
    writeIntBE(out, 0)
    writeIntBE(out, 0x00010000)
    writeIntBE(out, 0)
    writeIntBE(out, 0)
    writeIntBE(out, 0)
    writeIntBE(out, 0x40000000)
  }

  private fun atom(type: String, payload: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(8 + payload.size)
    writeIntBE(out, 8 + payload.size)
    out.write(type.toByteArray(Charsets.US_ASCII))
    out.write(payload)
    return out.toByteArray()
  }

  private fun writeIntBE(out: OutputStream, value: Int) {
    out.write((value ushr 24) and 0xFF)
    out.write((value ushr 16) and 0xFF)
    out.write((value ushr 8) and 0xFF)
    out.write(value and 0xFF)
  }

  private fun writeShortBE(out: OutputStream, value: Int) {
    out.write((value ushr 8) and 0xFF)
    out.write(value and 0xFF)
  }
}
