package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.FnfChart
import com.example.model.FnfEventPreset
import com.example.model.FnfSongEvent
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import java.util.Locale
import kotlin.math.floor

@Composable
fun EventsPanel(
  chart: FnfChart,
  currentTimeMs: Double,
  selectedSongEventId: String?,
  onSelectEvent: (String) -> Unit,
  onAddPreset: (FnfEventPreset) -> Unit,
  onAddBlank: () -> Unit,
  onImportEventsJson: () -> Unit,
  onUpdateEvent: (FnfSongEvent) -> Unit,
  onDeleteEvent: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val curStep = floor(chart.timeToStep(currentTimeMs)).toInt().coerceAtLeast(0)
  val selected = chart.events.firstOrNull { it.id == selectedSongEventId }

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
        text = "FNF SONG EVENTS (STEP $curStep)",
        style = MaterialTheme.typography.titleSmall,
        color = FnfYellow,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(
          onClick = onImportEventsJson,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("import_events_json_button"),
        ) {
          Icon(Icons.Default.FileOpen, contentDescription = "Import events.json", modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("events.json", style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(
          onClick = onAddBlank,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("add_song_event_button"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Add event", modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("New", style = MaterialTheme.typography.labelSmall)
        }
      }
    }

    Text("Quick Event Presets (Triggers at Step $curStep)", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      FnfEventPreset.entries.forEach { preset ->
        FilterChip(
          selected = false,
          onClick = { onAddPreset(preset) },
          label = { Text("+ ${preset.eventName}", style = MaterialTheme.typography.labelSmall) },
          colors = FilterChipDefaults.filterChipColors(
            containerColor = FnfSurfaceVariant,
            labelColor = FnfCyan,
          ),
        )
      }
    }

    if (chart.events.isEmpty()) {
      Surface(
        color = FnfSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
      ) {
        Text(
          text = "No events in chart yet. Scrub to a step and tap a preset above.",
          style = MaterialTheme.typography.bodySmall,
          color = FnfTextMuted,
          modifier = Modifier.padding(12.dp),
        )
      }
    } else {
      chart.events.forEach { ev ->
        val isSel = ev.id == selectedSongEventId
        val evStep = floor(chart.timeToStep(ev.timeMs)).toInt().coerceAtLeast(0)
        Surface(
          color = if (isSel) FnfMagenta.copy(alpha = 0.16f) else FnfSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .border(1.dp, if (isSel) FnfMagenta else FnfBorder, RoundedCornerShape(8.dp))
            .clickable { onSelectEvent(ev.id) },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(ev.eventName, style = MaterialTheme.typography.labelMedium, color = FnfYellow)
              Text(
                text = String.format(
                  Locale.US,
                  "ST %03d (%.0fms) | V1: %s | V2: %s",
                  evStep,
                  ev.timeMs,
                  ev.value1.ifBlank { "-" },
                  ev.value2.ifBlank { "-" },
                ),
                style = MaterialTheme.typography.labelSmall,
                color = FnfTextMuted,
              )
            }
            IconButton(
              onClick = { onDeleteEvent(ev.id) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            ) {
              Icon(Icons.Default.Delete, contentDescription = "Delete event", tint = FnfRed, modifier = Modifier.size(18.dp))
            }
          }
        }
      }
    }

    if (selected != null) {
      Surface(
        color = FnfSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, FnfCyan, RoundedCornerShape(8.dp)),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("EVENT INSPECTOR", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
          OutlinedTextField(
            value = selected.eventName,
            onValueChange = { onUpdateEvent(selected.copy(eventName = it)) },
            label = { Text("Event Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = selected.value1,
              onValueChange = { onUpdateEvent(selected.copy(value1 = it)) },
              label = { Text("Value 1") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = selected.value2,
              onValueChange = { onUpdateEvent(selected.copy(value2 = it)) },
              label = { Text("Value 2") },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
          }
          if (selected.eventName.lowercase().contains("icon")) {
            Text(
              text = "V1: opp | bf | both   •   V2: alt | default | pico / mom / spooky / senpai / tankman / gf",
              style = MaterialTheme.typography.labelSmall,
              color = FnfYellow,
            )
          } else if (selected.eventName.lowercase().contains("move window")) {
            Text(
              text = "V1: offsetX,offsetY (e.g. 140,-45)   •   V2: durationSec,easing (e.g. 0.6,sineInOut)",
              style = MaterialTheme.typography.labelSmall,
              color = FnfYellow,
            )
          } else if (selected.eventName.lowercase().contains("resize window")) {
            Text(
              text = "V1: widthScale,heightScale (e.g. 0.55,0.65)   •   V2: durationSec,easing (e.g. 0.6,backOut)",
              style = MaterialTheme.typography.labelSmall,
              color = FnfYellow,
            )
          }
          Button(
            onClick = { onUpdateEvent(selected.copy(timeMs = currentTimeMs)) },
            colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
          ) {
            Text("Move Event to Playhead (Step $curStep)", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }
  }
}
