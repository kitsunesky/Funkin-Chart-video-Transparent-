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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.FnfStarterBundle
import com.example.data.SampleFnfCharts
import com.example.model.FnfChart
import com.example.model.FnfEngineFormat
import com.example.model.FnfSection
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SectionPanel(
  chart: FnfChart,
  selectedSectionIndex: Int,
  onToggleMustHit: () -> Unit,
  onToggleAltAnim: () -> Unit,
  onToggleChangeBpm: (Boolean, Float) -> Unit,
  onCopyPreviousSection: () -> Unit,
  onSwapSectionSides: () -> Unit,
  onClearSectionNotes: () -> Unit,
  onAddSection: () -> Unit,
  onDeleteSection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val safeIdx = selectedSectionIndex.coerceIn(0, (chart.sections.size - 1).coerceAtLeast(0))
  val section = chart.sections.getOrElse(safeIdx) { FnfSection(index = 0, bpm = chart.bpm) }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(FnfSurface)
      .verticalScroll(rememberScrollState())
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "SECTION ${safeIdx + 1} SETTINGS",
      style = MaterialTheme.typography.titleSmall,
      color = FnfCyan,
    )

    ToggleRow(
      title = "Must Hit Section (Camera Focus BF)",
      checked = section.mustHitSection,
      onCheckedChange = { onToggleMustHit() },
      testTag = "section_must_hit_switch",
    )

    ToggleRow(
      title = "Alt Animation Section",
      checked = section.altAnim,
      onCheckedChange = { onToggleAltAnim() },
      testTag = "section_alt_anim_switch",
    )

    Surface(
      color = FnfSurfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Change BPM in Section", style = MaterialTheme.typography.bodyMedium, color = FnfTextPrimary)
          Switch(
            checked = section.changeBpm,
            onCheckedChange = { enabled -> onToggleChangeBpm(enabled, section.bpm) },
            colors = SwitchDefaults.colors(checkedThumbColor = FnfMagenta, checkedTrackColor = FnfMagenta.copy(alpha = 0.4f)),
          )
        }
        if (section.changeBpm) {
          Text("Section BPM: ${section.bpm.roundToInt()}", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
          Slider(
            value = section.bpm.coerceIn(40f, 280f),
            onValueChange = { onToggleChangeBpm(true, it.roundToInt().toFloat()) },
            valueRange = 40f..280f,
            colors = SliderDefaults.colors(thumbColor = FnfCyan, activeTrackColor = FnfCyan),
          )
        }
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        onClick = onCopyPreviousSection,
        enabled = safeIdx > 0,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("copy_last_section_button"),
      ) {
        Text("Copy Last Sec", style = MaterialTheme.typography.labelMedium)
      }
      OutlinedButton(
        onClick = onSwapSectionSides,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("swap_section_button"),
      ) {
        Text("Swap P1 / P2", style = MaterialTheme.typography.labelMedium)
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(
        onClick = onAddSection,
        colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
      ) {
        Text("Add Section", style = MaterialTheme.typography.labelMedium)
      }
      OutlinedButton(
        onClick = onClearSectionNotes,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
      ) {
        Text("Clear Notes", style = MaterialTheme.typography.labelMedium)
      }
    }

    if (chart.sections.size > 1) {
      OutlinedButton(
        onClick = onDeleteSection,
        modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
      ) {
        Text("Delete Current Section", color = FnfRed, style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}

@Composable
fun SongPanel(
  chart: FnfChart,
  audioFileName: String?,
  metronomeEnabled: Boolean,
  hasVSliceMetadata: Boolean,
  onUpdateSongName: (String) -> Unit,
  onUpdateBpm: (Float) -> Unit,
  onUpdateSpeed: (Float) -> Unit,
  onToggleMetronome: (Boolean) -> Unit,
  onPickAudio: () -> Unit,
  onClearAudio: () -> Unit,
  onPickVSliceMetadata: () -> Unit,
  onSelectVSliceDifficulty: (String) -> Unit,
  onLoadStarterBundle: (FnfStarterBundle) -> Unit,
  modifier: Modifier = Modifier,
) {
  val starters = SampleFnfCharts.starterBundles()

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(FnfSurface)
      .verticalScroll(rememberScrollState())
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "SONG & ENGINE METADATA",
        style = MaterialTheme.typography.titleSmall,
        color = FnfCyan,
      )
      Text(
        text = chart.sourceEngine.label.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = FnfMagenta,
      )
    }

    if (chart.sourceEngine == FnfEngineFormat.V_SLICE || chart.sourceEngine == FnfEngineFormat.P_SLICE) {
      Surface(
        color = FnfSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, FnfCyan, RoundedCornerShape(8.dp)),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "V-SLICE / P-SLICE DIFFICULTIES & METADATA",
            style = MaterialTheme.typography.labelSmall,
            color = FnfCyan,
          )
          if (chart.availableDifficulties.size > 1) {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              chart.availableDifficulties.forEach { diff ->
                FilterChip(
                  selected = chart.activeDifficulty == diff,
                  onClick = { onSelectVSliceDifficulty(diff) },
                  label = { Text(diff.uppercase(), style = MaterialTheme.typography.labelSmall) },
                  colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = FnfMagenta,
                    selectedLabelColor = FnfTextPrimary,
                  ),
                )
              }
            }
          }
          OutlinedButton(
            onClick = onPickVSliceMetadata,
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("import_vslice_metadata_button"),
          ) {
            Text(
              text = if (hasVSliceMetadata) "Reload -metadata.json (Loaded)" else "Load V-Slice -metadata.json",
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }
    }

    OutlinedTextField(
      value = chart.songName,
      onValueChange = onUpdateSongName,
      label = { Text("Song Name") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("song_name_input"),
    )

    Surface(
      color = FnfSurfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Base BPM", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Text("${chart.bpm.roundToInt()} BPM", style = MaterialTheme.typography.labelMedium, color = FnfCyan)
        }
        Slider(
          value = chart.bpm.coerceIn(40f, 280f),
          onValueChange = { onUpdateBpm(it.roundToInt().toFloat()) },
          valueRange = 40f..280f,
          colors = SliderDefaults.colors(thumbColor = FnfMagenta, activeTrackColor = FnfMagenta),
        )

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("Scroll Speed", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Text(
            String.format(Locale.US, "%.1f", chart.speed),
            style = MaterialTheme.typography.labelMedium,
            color = FnfCyan,
          )
        }
        Slider(
          value = chart.speed.coerceIn(0.5f, 5.0f),
          onValueChange = { onUpdateSpeed((it * 10f).roundToInt() / 10f) },
          valueRange = 0.5f..5.0f,
          colors = SliderDefaults.colors(thumbColor = FnfCyan, activeTrackColor = FnfCyan),
        )
      }
    }

    // Audio Track Loader
    Surface(
      color = FnfSurfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
    ) {
      Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("AUDIO SYNC (Inst / Song OGG / MP3 / WAV)", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
        Text(
          text = audioFileName ?: "No external audio loaded (using Beat Click cue)",
          style = MaterialTheme.typography.bodySmall,
          color = FnfTextPrimary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = onPickAudio,
            colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
            modifier = Modifier.minimumInteractiveComponentSize().testTag("import_audio_button"),
          ) {
            Text("Load Audio", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
          }
          if (audioFileName != null) {
            OutlinedButton(
              onClick = onClearAudio,
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Text("Clear Audio", style = MaterialTheme.typography.labelMedium)
            }
          }
        }
      }
    }

    ToggleRow(
      title = "Beat Metronome Click",
      checked = metronomeEnabled,
      onCheckedChange = onToggleMetronome,
      testTag = "metronome_switch",
    )

    Text("Built-in 2021 FNF Starter Charts", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      starters.forEach { bundle ->
        FilterChip(
          selected = chart.songName == bundle.chart.songName,
          onClick = { onLoadStarterBundle(bundle) },
          label = { Text(bundle.chart.songName, style = MaterialTheme.typography.labelSmall) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = FnfMagenta,
            selectedLabelColor = FnfTextPrimary,
          ),
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
fun ToggleRow(
  title: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String,
) {
  Surface(
    color = FnfSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(title, style = MaterialTheme.typography.bodyMedium, color = FnfTextPrimary)
      Spacer(Modifier.width(8.dp))
      Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
          checkedThumbColor = FnfMagenta,
          checkedTrackColor = FnfMagenta.copy(alpha = 0.4f),
        ),
        modifier = Modifier.testTag(testTag),
      )
    }
  }
}
