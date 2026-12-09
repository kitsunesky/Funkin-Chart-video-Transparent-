package com.example.export

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class EncodedVp8Frame(
  val data: ByteArray,
  val ptsMs: Long,
  val isKeyFrame: Boolean,
)

/**
 * Pure-Kotlin Matroska/WebM EBML muxer writing VP8 color frames in Block (0xA1)
 * and VP8 alpha plane frames in BlockAdditions -> BlockMore -> BlockAdditional (0xA5)
 * with AlphaMode = 1 (0x53C0) and BlockAddID = 1 (0xEE).
 */
object WebmEbmlMuxer {

  fun muxVp8AlphaWebm(
    tempFile: java.io.File,
    outputStream: OutputStream,
    width: Int,
    height: Int,
    durationMs: Double,
    colorFrames: List<EncodedVp8Frame>,
    alphaFrames: List<EncodedVp8Frame>,
  ) {
    val frameCount = minOf(colorFrames.size, alphaFrames.size)
    require(frameCount > 0) { "No encoded VP8 frames to mux." }

    RandomAccessFile(tempFile, "rw").use { raf ->
      raf.setLength(0L)
      raf.write(buildEbmlHeader())

      // Segment ID (0x18538067) + 8-byte placeholder size
      raf.write(byteArrayOf(0x18, 0x53, 0x80.toByte(), 0x67))
      val segmentSizeOffset = raf.filePointer
      raf.write(ByteArray(8))
      val segmentBodyStart = raf.filePointer

      // Segment Info + Tracks
      raf.write(buildSegmentInfo(durationMs))
      raf.write(buildTracks(width, height))

      // Group frames into Clusters (new cluster on keyframe or >= 2500ms)
      var idx = 0
      while (idx < frameCount) {
        val clusterStartMs = colorFrames[idx].ptsMs
        val clusterStartIdx = idx
        idx++
        while (idx < frameCount) {
          val f = colorFrames[idx]
          if ((f.isKeyFrame && f.ptsMs - clusterStartMs >= 800L) ||
            (f.ptsMs - clusterStartMs >= 2500L)
          ) {
            break
          }
          idx++
        }
        val clusterBytes = buildCluster(
          clusterStartMs = clusterStartMs,
          colorFrames = colorFrames,
          alphaFrames = alphaFrames,
          fromIdx = clusterStartIdx,
          toIdxExclusive = idx,
        )
        raf.write(clusterBytes)
      }

      val totalSegmentSize = raf.filePointer - segmentBodyStart
      raf.seek(segmentSizeOffset)
      raf.write(encodeFixed8ByteVint(totalSegmentSize))
    }

    tempFile.inputStream().use { input ->
      input.copyTo(outputStream)
    }
    outputStream.flush()
  }

  internal fun buildEbmlHeader(): ByteArray {
    val body = ByteArrayOutputStream()
    writeUintElement(body, 0x4286, 1L) // EBMLVersion
    writeUintElement(body, 0x42F7, 1L) // EBMLReadVersion
    writeUintElement(body, 0x42F2, 4L) // EBMLMaxIDLength
    writeUintElement(body, 0x42F3, 8L) // EBMLMaxSizeLength
    writeStringElement(body, 0x4282, "webm") // DocType
    writeUintElement(body, 0x4287, 4L) // DocTypeVersion
    writeUintElement(body, 0x4285, 2L) // DocTypeReadVersion
    return wrapElement(0x1A45DFA3, body.toByteArray())
  }

  private fun buildSegmentInfo(durationMs: Double): ByteArray {
    val body = ByteArrayOutputStream()
    writeUintElement(body, 0x2AD7B1, 1_000_000L) // TimecodeScale = 1ms
    writeStringElement(body, 0x4D80, "FunkinChart")
    writeStringElement(body, 0x5741, "FunkinChart")
    writeFloat64Element(body, 0x4489, durationMs.coerceAtLeast(1.0))
    return wrapElement(0x1549A966, body.toByteArray())
  }

  private fun buildTracks(width: Int, height: Int): ByteArray {
    val videoBody = ByteArrayOutputStream()
    writeUintElement(videoBody, 0xB0, width.toLong()) // PixelWidth
    writeUintElement(videoBody, 0xBA, height.toLong()) // PixelHeight
    writeUintElement(videoBody, 0x53C0, 1L) // AlphaMode = 1

    val entryBody = ByteArrayOutputStream()
    writeUintElement(entryBody, 0xD7, 1L) // TrackNumber
    writeUintElement(entryBody, 0x73C5, 1L) // TrackUID
    writeUintElement(entryBody, 0x83, 1L) // TrackType = video
    writeStringElement(entryBody, 0x86, "V_VP8") // CodecID
    writeUintElement(entryBody, 0x55EE, 1L) // MaxBlockAdditionID
    entryBody.write(wrapElement(0xE0, videoBody.toByteArray()))

    val tracksBody = ByteArrayOutputStream()
    tracksBody.write(wrapElement(0xAE, entryBody.toByteArray()))
    return wrapElement(0x1654AE6B, tracksBody.toByteArray())
  }

  private fun buildCluster(
    clusterStartMs: Long,
    colorFrames: List<EncodedVp8Frame>,
    alphaFrames: List<EncodedVp8Frame>,
    fromIdx: Int,
    toIdxExclusive: Int,
  ): ByteArray {
    val body = ByteArrayOutputStream()
    writeUintElement(body, 0xE7, clusterStartMs.coerceAtLeast(0L))

    for (i in fromIdx until toIdxExclusive) {
      val color = colorFrames[i]
      val alpha = alphaFrames[i]
      val relTime = (color.ptsMs - clusterStartMs).coerceIn(-32768L, 32767L).toInt()
      val prevDeltaMs = if (i > 0) (colorFrames[i - 1].ptsMs - color.ptsMs) else -33L

      val blockPayload = ByteArrayOutputStream(color.data.size + 4)
      blockPayload.write(0x81) // Track 1 as VINT
      blockPayload.write((relTime ushr 8) and 0xFF)
      blockPayload.write(relTime and 0xFF)
      blockPayload.write(if (color.isKeyFrame) 0x80 else 0x00)
      blockPayload.write(color.data)

      val blockGroupBody = ByteArrayOutputStream(color.data.size + alpha.data.size + 32)
      blockGroupBody.write(wrapElement(0xA1, blockPayload.toByteArray()))

      if (!color.isKeyFrame) {
        writeSintElement(blockGroupBody, 0xFB, prevDeltaMs)
      }

      val blockMoreBody = ByteArrayOutputStream(alpha.data.size + 16)
      writeUintElement(blockMoreBody, 0xEE, 1L) // BlockAddID = 1 (Alpha)
      blockMoreBody.write(wrapElement(0xA5, alpha.data))

      val blockAdditions = wrapElement(0x75A1, wrapElement(0xA6, blockMoreBody.toByteArray()))
      blockGroupBody.write(blockAdditions)

      body.write(wrapElement(0xA0, blockGroupBody.toByteArray()))
    }

    return wrapElement(0x1F43B675, body.toByteArray())
  }

  private fun wrapElement(id: Int, payload: ByteArray): ByteArray {
    val out = ByteArrayOutputStream(payload.size + 12)
    writeId(out, id)
    writeVintSize(out, payload.size.toLong())
    out.write(payload)
    return out.toByteArray()
  }

  private fun writeUintElement(out: ByteArrayOutputStream, id: Int, value: Long) {
    val bytes = mutableListOf<Byte>()
    var v = value
    do {
      bytes.add(0, (v and 0xFF).toByte())
      v = v ushr 8
    } while (v != 0L)
    writeId(out, id)
    writeVintSize(out, bytes.size.toLong())
    for (b in bytes) out.write(b.toInt())
  }

  private fun writeSintElement(out: ByteArrayOutputStream, id: Int, value: Long) {
    val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(value).array()
    var start = 0
    while (start < 7) {
      val cur = buf[start].toInt()
      val next = buf[start + 1].toInt()
      if ((cur == 0 && (next and 0x80) == 0) || (cur == -1 && (next and 0x80) != 0)) {
        start++
      } else {
        break
      }
    }
    val len = 8 - start
    writeId(out, id)
    writeVintSize(out, len.toLong())
    out.write(buf, start, len)
  }

  private fun writeStringElement(out: ByteArrayOutputStream, id: Int, text: String) {
    val bytes = text.toByteArray(Charsets.UTF_8)
    writeId(out, id)
    writeVintSize(out, bytes.size.toLong())
    out.write(bytes)
  }

  private fun writeFloat64Element(out: ByteArrayOutputStream, id: Int, value: Double) {
    val bytes = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(value).array()
    writeId(out, id)
    writeVintSize(out, 8L)
    out.write(bytes)
  }

  private fun writeId(out: ByteArrayOutputStream, id: Int) {
    when {
      id <= 0xFF -> out.write(id)
      id <= 0xFFFF -> {
        out.write((id ushr 8) and 0xFF)
        out.write(id and 0xFF)
      }
      id <= 0xFFFFFF -> {
        out.write((id ushr 16) and 0xFF)
        out.write((id ushr 8) and 0xFF)
        out.write(id and 0xFF)
      }
      else -> {
        out.write((id ushr 24) and 0xFF)
        out.write((id ushr 16) and 0xFF)
        out.write((id ushr 8) and 0xFF)
        out.write(id and 0xFF)
      }
    }
  }

  private fun writeVintSize(out: ByteArrayOutputStream, size: Long) {
    when {
      size < 0x7FL -> out.write((size.toInt() and 0x7F) or 0x80)
      size < 0x3FFFL -> {
        val v = size.toInt() or 0x4000
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
      }
      size < 0x1FFFFFL -> {
        val v = size.toInt() or 0x200000
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
      }
      else -> {
        val v = size or 0x10000000L
        out.write(((v ushr 24) and 0xFF).toInt())
        out.write(((v ushr 16) and 0xFF).toInt())
        out.write(((v ushr 8) and 0xFF).toInt())
        out.write((v and 0xFF).toInt())
      }
    }
  }

  private fun encodeFixed8ByteVint(size: Long): ByteArray {
    val v = size or (0x01L shl 56)
    return ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putLong(v).array()
  }
}
