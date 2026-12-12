package com.example.export

import android.graphics.Bitmap
import com.example.model.CustomHudConfig
import com.example.model.CustomNoteskin
import com.example.model.CustomSplash
import com.example.model.ExportResolution
import com.example.model.FnfChart
import com.example.model.ModchartEvent
import com.example.model.WindowConfig
import com.example.render.FnfStageBitmapRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.ceil

data class ExportSettings(
  val resolution: ExportResolution = ExportResolution.HD_720,
  val fps: Int = 30,
  val startMs: Double = 0.0,
  val endMs: Double = 10_000.0,
  val downscroll: Boolean = false,
  val middlescroll: Boolean = false,
  val showHealthBar: Boolean = true,
  val showSplashes: Boolean = true,
  val showOpponent: Boolean = true,
  val showPlayer: Boolean = true,
  val mp4BackgroundArgb: Int = 0xFF000000.toInt(),
  val windowConfig: WindowConfig = WindowConfig(),
)

object PngSequenceZipExporter {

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
    val fps = settings.fps.coerceIn(15, 60)
    val durationMs = (settings.endMs - settings.startMs).coerceAtLeast(250.0)
    val totalFrames = ceil((durationMs / 1000.0) * fps).toInt().coerceAtLeast(1)

    val renderer = FnfStageBitmapRenderer(settings.resolution.width, settings.resolution.height)
    val frameBuffer = ByteArrayOutputStream(256 * 1024)

    ZipOutputStream(BufferedOutputStream(outputStream)).use { zip ->
      // Metadata text file inside ZIP
      val readme = buildString {
        appendLine("FunkinChart Studio - Transparent PNG Frame Sequence")
        appendLine("Song: ${chart.songName}")
        appendLine("BPM: ${chart.bpm}")
        appendLine("Scroll Speed: ${chart.speed}")
        appendLine("Resolution: ${settings.resolution.width}x${settings.resolution.height}")
        appendLine("FPS: $fps")
        appendLine("Total Frames: $totalFrames")
      }.toByteArray()
      zip.putNextEntry(ZipEntry("chart_info.txt"))
      zip.write(readme)
      zip.closeEntry()

      for (frameIdx in 0 until totalFrames) {
        coroutineContext.ensureActive()
        val timeMs = settings.startMs + (frameIdx * 1000.0 / fps)
        val bitmap = renderer.renderFrame(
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
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, frameBuffer)

        val name = String.format(Locale.US, "frames/frame_%05d.png", frameIdx + 1)
        zip.putNextEntry(ZipEntry(name))
        zip.write(frameBuffer.toByteArray())
        zip.closeEntry()

        if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
          onProgress(
            (frameIdx + 1).toFloat() / totalFrames.toFloat(),
            "PNG Frame ${frameIdx + 1} / $totalFrames",
          )
        }
      }
      zip.finish()
    }
  }
}
