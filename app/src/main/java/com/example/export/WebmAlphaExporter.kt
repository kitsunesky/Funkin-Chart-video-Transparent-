package com.example.export

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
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
import java.io.OutputStream
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext
import kotlin.math.ceil

object WebmAlphaExporter {

  private const val MIME_VP8 = "video/x-vnd.on2.vp8"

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

    onProgress(0.02f, "Encoding VP8 RGB stream (Pass 1/2)")
    val colorFrames = encodePass(
      isAlphaPass = false,
      width = width,
      height = height,
      fps = fps,
      totalFrames = totalFrames,
      startMs = settings.startMs,
      renderer = renderer,
      chart = chart,
      events = events,
      settings = settings,
      noteskin = noteskin,
      customSplash = customSplash,
      customHud = customHud,
      argbPixels = argbPixels,
      onPassProgress = { p ->
        onProgress(0.02f + p * 0.45f, "Encoding RGB pass ${(p * 100).toInt()}%")
      },
    )

    onProgress(0.48f, "Encoding VP8 Alpha plane (Pass 2/2)")
    val alphaFrames = encodePass(
      isAlphaPass = true,
      width = width,
      height = height,
      fps = fps,
      totalFrames = totalFrames,
      startMs = settings.startMs,
      renderer = renderer,
      chart = chart,
      events = events,
      settings = settings,
      noteskin = noteskin,
      customSplash = customSplash,
      customHud = customHud,
      argbPixels = argbPixels,
      onPassProgress = { p ->
        onProgress(0.48f + p * 0.45f, "Encoding Alpha pass ${(p * 100).toInt()}%")
      },
    )

    onProgress(0.95f, "Muxing transparent WebM container")
    val tempFile = File.createTempFile("fnf_alpha_", ".webm", context.cacheDir)
    try {
      WebmEbmlMuxer.muxVp8AlphaWebm(
        tempFile = tempFile,
        outputStream = outputStream,
        width = width,
        height = height,
        durationMs = durationMs,
        colorFrames = colorFrames,
        alphaFrames = alphaFrames,
      )
    } finally {
      tempFile.delete()
    }
    onProgress(1f, "WebM Alpha export complete")
  }

  private suspend fun encodePass(
    isAlphaPass: Boolean,
    width: Int,
    height: Int,
    fps: Int,
    totalFrames: Int,
    startMs: Double,
    renderer: FnfStageBitmapRenderer,
    chart: FnfChart,
    events: List<ModchartEvent>,
    settings: ExportSettings,
    noteskin: CustomNoteskin?,
    customSplash: CustomSplash?,
    customHud: CustomHudConfig,
    argbPixels: IntArray,
    onPassProgress: (Float) -> Unit,
  ): List<EncodedVp8Frame> {
    val codec = MediaCodec.createEncoderByType(MIME_VP8)
    val encoded = ArrayList<EncodedVp8Frame>(totalFrames)

    try {
      val format = MediaFormat.createVideoFormat(MIME_VP8, width, height).apply {
        setInteger(
          MediaFormat.KEY_COLOR_FORMAT,
          MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
        )
        setInteger(MediaFormat.KEY_BIT_RATE, if (isAlphaPass) 1_800_000 else 3_600_000)
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
      }
      codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
      codec.start()

      val bufferInfo = MediaCodec.BufferInfo()
      val ySize = width * height
      val uvSize = ySize / 4
      val yPlane = ByteArray(ySize)
      val uPlane = ByteArray(uvSize)
      val vPlane = ByteArray(uvSize)

      for (frameIdx in 0 until totalFrames) {
        coroutineContext.ensureActive()
        val timeMs = startMs + (frameIdx * 1000.0 / fps)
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
        extractYuvFromBitmap(
          bitmap = bmp,
          width = width,
          height = height,
          isAlphaPass = isAlphaPass,
          argbPixels = argbPixels,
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
        drainEncoder(codec, bufferInfo, encoded, endOfStream = false)

        if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
          onPassProgress((frameIdx + 1).toFloat() / totalFrames.toFloat())
        }
      }

      // Signal EOS
      val eosIdx = codec.dequeueInputBuffer(20_000L)
      if (eosIdx >= 0) {
        val ptsUs = (totalFrames * 1_000_000L) / fps
        codec.queueInputBuffer(eosIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
      }
      drainEncoder(codec, bufferInfo, encoded, endOfStream = true)
    } finally {
      runCatching { codec.stop() }
      runCatching { codec.release() }
    }

    return encoded
  }

  private fun drainEncoder(
    codec: MediaCodec,
    bufferInfo: MediaCodec.BufferInfo,
    outFrames: MutableList<EncodedVp8Frame>,
    endOfStream: Boolean,
  ) {
    val timeoutUs = if (endOfStream) 15_000L else 0L
    var emptyLoops = 0
    while (true) {
      val outputIdx = codec.dequeueOutputBuffer(bufferInfo, timeoutUs)
      when {
        outputIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
          if (!endOfStream) break
          emptyLoops++
          if (emptyLoops > 25) break
        }
        outputIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
        outputIdx >= 0 -> {
          emptyLoops = 0
          val outBuf: ByteBuffer? = codec.getOutputBuffer(outputIdx)
          val isConfig = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
          if (outBuf != null && bufferInfo.size > 0 && !isConfig) {
            outBuf.position(bufferInfo.offset)
            outBuf.limit(bufferInfo.offset + bufferInfo.size)
            val bytes = ByteArray(bufferInfo.size)
            outBuf.get(bytes)
            val isKey = (bufferInfo.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
            outFrames.add(
              EncodedVp8Frame(
                data = bytes,
                ptsMs = bufferInfo.presentationTimeUs / 1000L,
                isKeyFrame = isKey,
              )
            )
          }
          codec.releaseOutputBuffer(outputIdx, false)
          if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
        }
        else -> break
      }
    }
  }

  private fun extractYuvFromBitmap(
    bitmap: Bitmap,
    width: Int,
    height: Int,
    isAlphaPass: Boolean,
    argbPixels: IntArray,
    yOut: ByteArray,
    uOut: ByteArray,
    vOut: ByteArray,
  ) {
    bitmap.getPixels(argbPixels, 0, width, 0, 0, width, height)
    if (isAlphaPass) {
      for (i in argbPixels.indices) {
        val alpha = (argbPixels[i] ushr 24) and 0xFF
        yOut[i] = alpha.toByte()
      }
      uOut.fill(128.toByte())
      vOut.fill(128.toByte())
      return
    }

    var uvIdx = 0
    for (row in 0 until height) {
      val rowOffset = row * width
      for (col in 0 until width) {
        val px = argbPixels[rowOffset + col]
        val a = (px ushr 24) and 0xFF
        val rRaw = (px ushr 16) and 0xFF
        val gRaw = (px ushr 8) and 0xFF
        val bRaw = px and 0xFF
        // Un-premultiply if semi-transparent so color fringes stay crisp against alpha
        val r = if (a in 1..254) ((rRaw * 255) / a).coerceIn(0, 255) else rRaw
        val g = if (a in 1..254) ((gRaw * 255) / a).coerceIn(0, 255) else gRaw
        val b = if (a in 1..254) ((bRaw * 255) / a).coerceIn(0, 255) else bRaw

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
