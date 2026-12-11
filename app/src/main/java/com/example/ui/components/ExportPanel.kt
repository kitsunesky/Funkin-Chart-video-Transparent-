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
import com.example.model.ExportFormat
import com.example.model.ExportResolution
import com.example.model.FnfEngineFormat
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
        ExportFormat.MP4 -> "Standard H.264 .mp4 on solid black (#000000) for universal playback or Screen/Luma blend."
        ExportFormat.WEBM_ALPHA -> "VP8 WebM with embedded alpha plane for web and mobile overlays."
        ExportFormat.PNG_ZIP -> "Lossless 32-bit RGBA PNG frame sequence packaged in ZIP."
        ExportFormat.BOTH -> "Downloads WebM Alpha video followed by lossless PNG sequence ZIP."
      },
      style = MaterialTheme.typography.labelSmall,
      color = FnfTextMuted,
    )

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
