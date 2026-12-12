package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.model.CustomHudConfig
import com.example.model.CustomNoteskin
import com.example.model.CustomSplash
import com.example.model.FnfChart
import com.example.model.ModchartEvent
import com.example.render.FnfStageBitmapRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil

object Mp4VideoExporter {

  private const val MIME_AVC = MediaFormat.MIMETYPE_VIDEO_AVC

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
    val argbPixels = IntArray(width * height)
    val ySize = width * height
    val uvSize = ySize / 4
    val yPlane = ByteArray(ySize)
    val uPlane = ByteArray(uvSize)
    val vPlane = ByteArray(uvSize)

    val tempFile = File.createTempFile("fnf_chart_", ".mp4", context.cacheDir)
    var codec: MediaCodec? = null
    var muxer: MediaMuxer? = null
    var muxerStarted = false

    try {
      val format = MediaFormat.createVideoFormat(MIME_AVC, width, height).apply {
        setInteger(
          MediaFormat.KEY_COLOR_FORMAT,
          MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
        )
        setInteger(MediaFormat.KEY_BIT_RATE, if (width >= 1920) 8_000_000 else 5_000_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
      }

      codec = MediaCodec.createEncoderByType(MIME_AVC).apply {
        configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        start()
      }
      muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

      val bufferInfo = MediaCodec.BufferInfo()
      var videoTrackIndex = -1

      fun drain(endOfStream: Boolean) {
        val activeCodec = codec ?: return
        val activeMuxer = muxer ?: return
        val timeoutUs = if (endOfStream) 15_000L else 0L
        var emptyLoops = 0
        while (true) {
          val outputIdx = activeCodec.dequeueOutputBuffer(bufferInfo, timeoutUs)
          when {
            outputIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
              if (!endOfStream) break
              emptyLoops++
              if (emptyLoops > 25) break
            }
            outputIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
              if (!muxerStarted) {
                videoTrackIndex = activeMuxer.addTrack(activeCodec.outputFormat)
                activeMuxer.start()
                muxerStarted = true
              }
            }
            outputIdx >= 0 -> {
              emptyLoops = 0
              val outBuf = activeCodec.getOutputBuffer(outputIdx)
              val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
              if (outBuf != null && bufferInfo.size > 0 && !isConfig && muxerStarted && videoTrackIndex >= 0) {
                outBuf.position(bufferInfo.offset)
                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                activeMuxer.writeSampleData(videoTrackIndex, outBuf, bufferInfo)
              }
              activeCodec.releaseOutputBuffer(outputIdx, false)
              if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
            else -> break
          }
        }
      }

      onProgress(0.02f, "Encoding MP4 (H.264) frames...")
      for (frameIdx in 0 until totalFrames) {
        coroutineContext.ensureActive()
        val timeMs = startMsForFrame(settings.startMs, frameIdx, fps)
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
        extractColoredBackgroundYuv(
          argbPixels = argbPixels,
          width = width,
          height = height,
          backgroundArgb = settings.mp4BackgroundArgb,
          yOut = yPlane,
          uOut = uPlane,
          vOut = vPlane,
        )

        val inputIdx = codec.dequeueInputBuffer(20_000L)
        if (inputIdx >= 0) {
          val ptsUs = (frameIdx * 1_000_000L) / fps
          val image = codec.getInputImage(inputIdx)
          if (image != null) {
            fillMediaImage(image, width, height, yPlane, uPlane, vPlane)
            codec.queueInputBuffer(inputIdx, 0, (ySize * 3) / 2, ptsUs, 0)
          } else {
            val inputBuf = codec.getInputBuffer(inputIdx)!!
            inputBuf.clear()
            inputBuf.put(yPlane)
            inputBuf.put(uPlane)
            inputBuf.put(vPlane)
            codec.queueInputBuffer(inputIdx, 0, (ySize * 3) / 2, ptsUs, 0)
          }
        }
        drain(endOfStream = false)

        if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
          val pct = (frameIdx + 1).toFloat() / totalFrames.toFloat()
          onProgress(0.02f + pct * 0.90f, "Encoding MP4 frame ${frameIdx + 1} / $totalFrames")
        }
      }

      val eosIdx = codec.dequeueInputBuffer(20_000L)
      if (eosIdx >= 0) {
        val ptsUs = (totalFrames * 1_000_000L) / fps
        codec.queueInputBuffer(eosIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
      }
      drain(endOfStream = true)

      runCatching { codec.stop() }
      runCatching { codec.release() }
      codec = null

      if (muxerStarted) {
        muxer.stop()
        muxerStarted = false
      }
      muxer.release()
      muxer = null

      onProgress(0.96f, "Writing MP4 container...")
      FileInputStream(tempFile).use { input ->
        input.copyTo(outputStream, bufferSize = 64 * 1024)
      }
      outputStream.flush()
      onProgress(1f, "MP4 export complete")
    } finally {
      codec?.let { c ->
        runCatching { c.stop() }
        runCatching { c.release() }
      }
      muxer?.let { m ->
        if (muxerStarted) runCatching { m.stop() }
        runCatching { m.release() }
      }
      tempFile.delete()
    }
  }

  private fun startMsForFrame(startMs: Double, frameIdx: Int, fps: Int): Double =
    startMs + (frameIdx * 1000.0 / fps)

  internal fun extractColoredBackgroundYuv(
    argbPixels: IntArray,
    width: Int,
    height: Int,
    backgroundArgb: Int,
    yOut: ByteArray,
    uOut: ByteArray,
    vOut: ByteArray,
  ) {
    val bgR = (backgroundArgb ushr 16) and 0xFF
    val bgG = (backgroundArgb ushr 8) and 0xFF
    val bgB = backgroundArgb and 0xFF
    var uvIdx = 0
    for (row in 0 until height) {
      val rowOffset = row * width
      for (col in 0 until width) {
        // Bitmap.getPixels returns premultiplied ARGB_8888, so S_out = S_premul + Bg * (1 - A).
        val px = argbPixels[rowOffset + col]
        val a = (px ushr 24) and 0xFF
        val invA = 255 - a
        val r = (((px ushr 16) and 0xFF) + (bgR * invA + 127) / 255).coerceIn(0, 255)
        val g = (((px ushr 8) and 0xFF) + (bgG * invA + 127) / 255).coerceIn(0, 255)
        val b = ((px and 0xFF) + (bgB * invA + 127) / 255).coerceIn(0, 255)

        val yVal = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
        yOut[rowOffset + col] = yVal.coerceIn(0, 255).toByte()

        if ((row and 1) == 0 && (col and 1) == 0 && uvIdx < uOut.size) {
          val uVal = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
          val vVal = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
          uOut[uvIdx] = uVal.coerceIn(0, 255).toByte()
          vOut[uvIdx] = vVal.coerceIn(0, 255).toByte()
          uvIdx++
        }
      }
    }
  }

  private fun fillMediaImage(
    image: android.media.Image,
    width: Int,
    height: Int,
    yPlane: ByteArray,
    uPlane: ByteArray,
    vPlane: ByteArray,
  ) {
    try {
      val planes = image.planes
      writePlane(planes[0], yPlane, width, height)
      writePlane(planes[1], uPlane, width / 2, height / 2)
      writePlane(planes[2], vPlane, width / 2, height / 2)
    } finally {
      image.close()
    }
  }

  private fun writePlane(
    plane: android.media.Image.Plane,
    src: ByteArray,
    planeW: Int,
    planeH: Int,
  ) {
    val buf = plane.buffer
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    if (pixelStride == 1 && rowStride == planeW) {
      buf.position(0)
      buf.put(src, 0, planeW * planeH)
      return
    }
    var srcIdx = 0
    for (r in 0 until planeH) {
      var dstPos = r * rowStride
      for (c in 0 until planeW) {
        buf.put(dstPos, src[srcIdx++])
        dstPos += pixelStride
      }
    }
  }
}
