package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.model.ExportFormat
import com.example.model.ExportResolution
import com.example.model.FnfEngineFormat
import com.example.model.Mp4BackgroundMode
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfLime
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import java.util.Locale
import kotlin.math.roundToInt

enum class ExportRangeMode(val label: String) {
  CURRENT_SECTION("Current Section"),
  FULL_SONG("Full Song"),
}

sealed interface ExportUiState {
  data object Idle : ExportUiState
  data class Exporting(val progress: Float, val status: String) : ExportUiState
  data class Success(val message: String) : ExportUiState
  data class Error(val message: String) : ExportUiState
}

@Composable
fun ExportPanel(
  format: ExportFormat,
  resolution: ExportResolution,
  fps: Int,
  rangeMode: ExportRangeMode,
  targetEngine: FnfEngineFormat,
  mp4BackgroundMode: Mp4BackgroundMode,
  mp4CustomColorArgb: Int,
  showOpponent: Boolean,
  showPlayer: Boolean,
  downscroll: Boolean,
  middlescroll: Boolean,
  showHealthBar: Boolean,
  showSplashes: Boolean,
  exportState: ExportUiState,
  onSelectFormat: (ExportFormat) -> Unit,
  onSelectResolution: (ExportResolution) -> Unit,
  onSelectFps: (Int) -> Unit,
  onSelectRangeMode: (ExportRangeMode) -> Unit,
  onSelectTargetEngine: (FnfEngineFormat) -> Unit,
  onSelectMp4BackgroundMode: (Mp4BackgroundMode) -> Unit,
  onUpdateMp4CustomColor: (Int) -> Unit,
  onToggleOpponent: (Boolean) -> Unit,
  onTogglePlayer: (Boolean) -> Unit,
  onToggleDownscroll: (Boolean) -> Unit,
  onToggleMiddlescroll: (Boolean) -> Unit,
  onToggleHealthBar: (Boolean) -> Unit,
  onToggleSplashes: (Boolean) -> Unit,
  onDownloadVideo: () -> Unit,
  onCancelExport: () -> Unit,
  onExportJson: () -> Unit,
  onExportEventsJson: () -> Unit,
  onExportVSliceMetadata: () -> Unit,
  onExportLua: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isBusy = exportState is ExportUiState.Exporting

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(FnfSurface)
      .verticalScroll(rememberScrollState())
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "VIDEO & SCRIPT DOWNLOAD",
      style = MaterialTheme.typography.titleSmall,
      color = FnfCyan,
    )

    // Output Format
    Text("Video Output Format", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ExportFormat.entries.forEach { fmt ->
        FilterChip(
          selected = format == fmt,
          onClick = { if (!isBusy) onSelectFormat(fmt) },
          label = { Text(fmt.label, style = MaterialTheme.typography.labelSmall) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = FnfMagenta,
            selectedLabelColor = FnfTextPrimary,
          ),
          modifier = Modifier.testTag("export_format_${fmt.name.lowercase()}"),
        )
      }
    }
    Text(
      text = when (format) {
        ExportFormat.MOV_ALPHA -> "QuickTime .mov (32-bit RGBA PNG) preserves full alpha transparency."
        ExportFormat.GIF_ALPHA -> "Animated transparent .gif (GIF89a) with binary alpha transparency for stickers & web."
        ExportFormat.WEBP_ALPHA -> "Animated lossless .webp with 8-bit alpha channel for crisp transparent playback."
        ExportFormat.MP4 -> "Standard H.264 .mp4 on Black, Green Screen, Blue Screen, or Custom Color backdrop."
        ExportFormat.WEBM_ALPHA -> "VP8 WebM with embedded alpha plane for web and mobile overlays."
        ExportFormat.PNG_ZIP -> "Lossless 32-bit RGBA PNG frame sequence packaged in ZIP."
        ExportFormat.BOTH -> "Downloads WebM Alpha video followed by lossless PNG sequence ZIP."
      },
      style = MaterialTheme.typography.labelSmall,
      color = FnfTextMuted,
    )

    // Screen Background Controls: ONLY available for MP4 format
    if (format == ExportFormat.MP4) {
      Surface(
        color = FnfSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, FnfCyan.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
          .testTag("mp4_screen_color_card"),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "MP4 CHROMA / SCREEN BACKGROUND (MP4 ONLY)",
            style = MaterialTheme.typography.labelSmall,
            color = FnfYellow,
          )
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Mp4BackgroundMode.entries.forEach { bgMode ->
              val swatchArgb = if (bgMode == Mp4BackgroundMode.CUSTOM) mp4CustomColorArgb else bgMode.defaultArgb
              FilterChip(
                selected = mp4BackgroundMode == bgMode,
                onClick = { if (!isBusy) onSelectMp4BackgroundMode(bgMode) },
                leadingIcon = {
                  Box(
                    modifier = Modifier
                      .size(12.dp)
                      .background(Color(swatchArgb), RoundedCornerShape(2.dp))
                      .border(1.dp, FnfTextPrimary, RoundedCornerShape(2.dp)),
                  )
                },
                label = { Text(bgMode.label, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = FnfCyan,
                  selectedLabelColor = FnfBackground,
                ),
                modifier = Modifier.testTag("mp4_bg_mode_${bgMode.name.lowercase()}"),
              )
            }
          }

          if (mp4BackgroundMode == Mp4BackgroundMode.CUSTOM) {
            val r = (mp4CustomColorArgb ushr 16) and 0xFF
            val g = (mp4CustomColorArgb ushr 8) and 0xFF
            val b = mp4CustomColorArgb and 0xFF
            val hex = String.format(Locale.US, "#%02X%02X%02X", r, g, b)
            var hexInput by remember(mp4CustomColorArgb) { mutableStateOf(hex) }
            LaunchedEffect(hex) { hexInput = hex }

            OutlinedTextField(
              value = hexInput,
              onValueChange = { raw ->
                hexInput = raw
                val clean = raw.trim().removePrefix("#").uppercase(Locale.US)
                if (clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' }) {
                  clean.toIntOrNull(16)?.let { rgb ->
                    onUpdateMp4CustomColor((0xFF shl 24) or rgb)
                  }
                }
              },
              label = { Text("Custom Screen Hex (#RRGGBB)") },
              singleLine = true,
              leadingIcon = {
                Box(
                  modifier = Modifier
                    .size(18.dp)
                    .background(Color(mp4CustomColorArgb), RoundedCornerShape(4.dp))
                    .border(1.dp, FnfTextPrimary, RoundedCornerShape(4.dp)),
                )
              },
              colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = FnfCyan,
                unfocusedBorderColor = FnfBorder,
                focusedTextColor = FnfTextPrimary,
                unfocusedTextColor = FnfTextPrimary,
              ),
              modifier = Modifier.fillMaxWidth().testTag("mp4_custom_color_hex_input"),
            )

            Mp4ChannelSlider("R", r, Color(0xFFFF4D6D)) { nr ->
              onUpdateMp4CustomColor((0xFF shl 24) or (nr shl 16) or (g shl 8) or b)
            }
            Mp4ChannelSlider("G", g, Color(0xFF42F56C)) { ng ->
              onUpdateMp4CustomColor((0xFF shl 24) or (r shl 16) or (ng shl 8) or b)
            }
            Mp4ChannelSlider("B", b, Color(0xFF31B0D1)) { nb ->
              onUpdateMp4CustomColor((0xFF shl 24) or (r shl 16) or (g shl 8) or nb)
            }
          }
        }
      }
    }

    // Resolution & FPS
    Text("Resolution", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ExportResolution.entries.forEach { res ->
        FilterChip(
          selected = resolution == res,
          onClick = { if (!isBusy) onSelectResolution(res) },
          label = { Text(res.label, style = MaterialTheme.typography.labelSmall) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = FnfCyan,
            selectedLabelColor = FnfBackground,
          ),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text("Frame Rate", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(30, 60).forEach { targetFps ->
            FilterChip(
              selected = fps == targetFps,
              onClick = { if (!isBusy) onSelectFps(targetFps) },
              label = { Text("$targetFps FPS", style = MaterialTheme.typography.labelSmall) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = FnfCyan,
                selectedLabelColor = FnfBackground,
              ),
            )
          }
        }
      }
      Column(modifier = Modifier.weight(1f)) {
        Text("Clip Range", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ExportRangeMode.entries.forEach { mode ->
            FilterChip(
              selected = rangeMode == mode,
              onClick = { if (!isBusy) onSelectRangeMode(mode) },
              label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = FnfMagenta,
                selectedLabelColor = FnfTextPrimary,
              ),
            )
          }
        }
      }
    }

    ToggleRow(
      title = "Include Opponent Strums (P2)",
      checked = showOpponent,
      onCheckedChange = { if (!isBusy) onToggleOpponent(it) },
      testTag = "export_show_opp_switch",
    )
    ToggleRow(
      title = "Include Player Strums (P1)",
      checked = showPlayer,
      onCheckedChange = { if (!isBusy) onTogglePlayer(it) },
      testTag = "export_show_bf_switch",
    )
    ToggleRow(
      title = "Downscroll Notes",
      checked = downscroll,
      onCheckedChange = { if (!isBusy) onToggleDownscroll(it) },
      testTag = "export_downscroll_switch",
    )
    ToggleRow(
      title = "Middlescroll Layout",
      checked = middlescroll,
      onCheckedChange = { if (!isBusy) onToggleMiddlescroll(it) },
      testTag = "export_middlescroll_switch",
    )
    ToggleRow(
      title = "Show FNF Health Bar",
      checked = showHealthBar,
      onCheckedChange = { if (!isBusy) onToggleHealthBar(it) },
      testTag = "export_health_bar_switch",
    )
    ToggleRow(
      title = "Note Splash Effects",
      checked = showSplashes,
      onCheckedChange = { if (!isBusy) onToggleSplashes(it) },
      testTag = "export_splashes_switch",
    )

    // Progress / Status Card
    when (exportState) {
      is ExportUiState.Exporting -> {
        Surface(
          color = FnfSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, FnfCyan, RoundedCornerShape(8.dp)),
        ) {
          Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(exportState.status, style = MaterialTheme.typography.labelMedium, color = FnfCyan)
              Text("${(exportState.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = FnfTextPrimary)
            }
            LinearProgressIndicator(
              progress = { exportState.progress.coerceIn(0f, 1f) },
              color = FnfMagenta,
              trackColor = FnfBackground,
              modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
              onClick = onCancelExport,
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
            ) {
              Text("Cancel Render", color = FnfRed, style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }
      is ExportUiState.Success -> {
        Surface(
          color = FnfSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, FnfLime, RoundedCornerShape(8.dp)),
        ) {
          Text(
            text = exportState.message,
            style = MaterialTheme.typography.bodySmall,
            color = FnfLime,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
      is ExportUiState.Error -> {
        Surface(
          color = FnfSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, FnfRed, RoundedCornerShape(8.dp)),
        ) {
          Text(
            text = exportState.message,
            style = MaterialTheme.typography.bodySmall,
            color = FnfRed,
            modifier = Modifier.padding(12.dp),
          )
        }
      }
      ExportUiState.Idle -> Unit
    }

    Button(
      onClick = onDownloadVideo,
      enabled = !isBusy && (showOpponent || showPlayer),
      colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
      modifier = Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .testTag("download_transparent_video_button"),
    ) {
      Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
      Spacer(Modifier.width(8.dp))
      Text("Download ${format.label}", style = MaterialTheme.typography.titleSmall)
    }

    Text("Target Chart Engine (.json export)", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      FnfEngineFormat.entries.forEach { engine ->
        FilterChip(
          selected = targetEngine == engine,
          onClick = { if (!isBusy) onSelectTargetEngine(engine) },
          label = { Text(engine.shortLabel, style = MaterialTheme.typography.labelSmall) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = FnfCyan,
            selectedLabelColor = FnfBackground,
          ),
          modifier = Modifier.testTag("export_engine_${engine.name.lowercase()}"),
        )
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        onClick = onExportJson,
        enabled = !isBusy,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_psych_json_button"),
      ) {
        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("${targetEngine.shortLabel} .json", style = MaterialTheme.typography.labelMedium)
      }
      OutlinedButton(
        onClick = onExportLua,
        enabled = !isBusy,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("export_psych_lua_button"),
      ) {
        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Modchart .lua", style = MaterialTheme.typography.labelMedium)
      }
    }

    OutlinedButton(
      onClick = onExportEventsJson,
      enabled = !isBusy,
      modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("export_events_json_button"),
    ) {
      Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("Optional events.json (Psych Format)", style = MaterialTheme.typography.labelMedium)
    }

    if (targetEngine == FnfEngineFormat.V_SLICE) {
      OutlinedButton(
        onClick = onExportVSliceMetadata,
        enabled = !isBusy,
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("export_vslice_metadata_button"),
      ) {
        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Download V-Slice -metadata.json", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
private fun Mp4ChannelSlider(
  label: String,
  value: Int,
  tint: Color,
  onChange: (Int) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = "$label ${value.toString().padStart(3, ' ')}",
      style = MaterialTheme.typography.labelSmall,
      color = FnfTextMuted,
      modifier = Modifier.width(42.dp),
    )
    Slider(
      value = value.toFloat(),
      onValueChange = { onChange(it.roundToInt().coerceIn(0, 255)) },
      valueRange = 0f..255f,
      colors = SliderDefaults.colors(
        thumbColor = tint,
        activeTrackColor = tint,
        inactiveTrackColor = FnfBackground,
      ),
      modifier = Modifier.weight(1f).height(24.dp),
    )
  }
}
