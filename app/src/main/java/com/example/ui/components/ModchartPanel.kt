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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.modchart.ModchartEngine
import com.example.model.ModchartBehavior
import com.example.model.ModchartEasing
import com.example.model.ModchartEvent
import com.example.model.ModchartTarget
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfPanelElevated
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun ModchartPanel(
  events: List<ModchartEvent>,
  selectedEventId: String?,
  currentStep: Double,
  onSelectEvent: (String) -> Unit,
  onAddBlankEvent: () -> Unit,
  onAddPreset: (String) -> Unit,
  onUpdateEvent: (ModchartEvent) -> Unit,
  onDeleteEvent: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val selectedEvent = events.firstOrNull { it.id == selectedEventId } ?: events.firstOrNull()

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(FnfSurface)
      .verticalScroll(rememberScrollState())
      .padding(10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Quick 2021 FNF Preset strip
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "MODCHART KEYFRAMES (${events.size})",
        style = MaterialTheme.typography.titleSmall,
        color = FnfCyan,
      )
      Button(
        onClick = onAddBlankEvent,
        colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("add_modchart_event_button"),
      ) {
        Icon(Icons.Default.Add, contentDescription = "New modchart keyframe", modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Add Keyframe", style = MaterialTheme.typography.labelMedium)
      }
    }

    Text(
      text = "Quick Presets (inserts at Step ${currentStep.roundToInt()})",
      style = MaterialTheme.typography.labelSmall,
      color = FnfTextMuted,
    )
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ModchartEngine.presetNames.forEach { preset ->
        AssistChip(
          onClick = { onAddPreset(preset) },
          label = { Text(preset, style = MaterialTheme.typography.labelSmall) },
          leadingIcon = {
            Icon(
              imageVector = Icons.Default.AutoAwesome,
              contentDescription = null,
              tint = FnfYellow,
              modifier = Modifier.size(14.dp),
            )
          },
          colors = AssistChipDefaults.assistChipColors(
            containerColor = FnfPanelElevated,
            labelColor = FnfTextPrimary,
          ),
          modifier = Modifier.testTag("preset_${preset.lowercase().replace(" ", "_")}"),
        )
      }
    }

    if (events.isEmpty()) {
      Surface(
        color = FnfSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
      ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "No Modchart Keyframes Yet",
            style = MaterialTheme.typography.titleSmall,
            color = FnfTextPrimary,
          )
          Text(
            text = "Tap a preset above or Add Keyframe to animate arrow motion, angle, scale, alpha, and easing.",
            style = MaterialTheme.typography.bodySmall,
            color = FnfTextMuted,
          )
        }
      }
    } else {
      // Keyframe track selector list
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        events.forEach { ev ->
          val isSelected = selectedEvent?.id == ev.id
          Surface(
            color = if (isSelected) FnfPanelElevated else FnfBackground,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) FnfMagenta else FnfBorder,
                shape = RoundedCornerShape(8.dp),
              )
              .clickable { onSelectEvent(ev.id) }
              .testTag("modchart_event_card_${ev.id}"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Column {
                Text(ev.name, style = MaterialTheme.typography.labelMedium, color = FnfTextPrimary)
                val laneSummary = if (ev.targetLanes.isNotEmpty()) {
                  "Arrows ${ev.targetLanes.sorted().joinToString(",")}"
                } else {
                  ev.target.label
                }
                Text(
                  text = "$laneSummary | ${ev.behavior.label} | St ${ev.startStep.roundToInt()}-${ev.endStep.roundToInt()}",
                  style = MaterialTheme.typography.labelSmall,
                  color = FnfCyan,
                )
              }
              IconButton(
                onClick = { onDeleteEvent(ev.id) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_mod_event_${ev.id}"),
              ) {
                Icon(
                  imageVector = Icons.Default.Delete,
                  contentDescription = "Delete modchart keyframe",
                  tint = FnfRed,
                  modifier = Modifier.size(16.dp),
                )
              }
            }
          }
        }
      }
    }

    if (selectedEvent != null) {
      Surface(
        color = FnfSurfaceVariant,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Text(
            text = "INSPECTOR: ${selectedEvent.name.uppercase()}",
            style = MaterialTheme.typography.titleSmall,
            color = FnfMagenta,
          )

          // Target Strum / Lane selector
          Text("Target Group Presets", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ModchartTarget.entries.forEach { target ->
              FilterChip(
                selected = selectedEvent.targetLanes.isEmpty() && selectedEvent.target == target,
                onClick = {
                  onUpdateEvent(selectedEvent.copy(target = target, targetLanes = emptySet()))
                },
                label = { Text(target.label, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = FnfCyan,
                  selectedLabelColor = FnfBackground,
                ),
              )
            }
          }

          // Multi-select individual arrow toggles (0..7)
          Text("Edit Individual Arrows (Multi-Select)", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          val activeLanes = selectedEvent.effectiveLanes()
          val laneLabels = listOf("O-L", "O-D", "O-U", "O-R", "B-L", "B-D", "B-U", "B-R")
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            laneLabels.forEachIndexed { laneIdx, lbl ->
              val isLaneActive = laneIdx in activeLanes
              FilterChip(
                selected = isLaneActive,
                onClick = {
                  val currentSet = selectedEvent.effectiveLanes().toMutableSet()
                  if (laneIdx in currentSet) {
                    if (currentSet.size > 1) currentSet.remove(laneIdx)
                  } else {
                    currentSet.add(laneIdx)
                  }
                  onUpdateEvent(selectedEvent.copy(targetLanes = currentSet))
                },
                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = if (laneIdx < 4) FnfMagenta else FnfCyan,
                  selectedLabelColor = if (laneIdx < 4) FnfTextPrimary else FnfBackground,
                ),
                modifier = Modifier.testTag("modchart_lane_toggle_$laneIdx"),
              )
            }
          }

          // Behavior + Easing
          Text("Envelope Behavior", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ModchartBehavior.entries.forEach { behavior ->
              FilterChip(
                selected = selectedEvent.behavior == behavior,
                onClick = { onUpdateEvent(selectedEvent.copy(behavior = behavior)) },
                label = { Text(behavior.label, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = FnfMagenta,
                  selectedLabelColor = FnfTextPrimary,
                ),
              )
            }
          }

          Text("Easing Curve", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ModchartEasing.entries.forEach { easing ->
              FilterChip(
                selected = selectedEvent.easing == easing,
                onClick = { onUpdateEvent(selectedEvent.copy(easing = easing)) },
                label = { Text(easing.label, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = FnfYellow,
                  selectedLabelColor = FnfBackground,
                ),
              )
            }
          }

          // Step range controls
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StepAdjustBox(
              label = "Start Step",
              value = selectedEvent.startStep,
              onAdjust = { delta ->
                val next = (selectedEvent.startStep + delta).coerceAtLeast(0f)
                val end = maxOf(selectedEvent.endStep, next + 1f)
                onUpdateEvent(selectedEvent.copy(startStep = next, endStep = end))
              },
              modifier = Modifier.weight(1f),
            )
            StepAdjustBox(
              label = "End Step",
              value = selectedEvent.endStep,
              onAdjust = { delta ->
                val next = (selectedEvent.endStep + delta).coerceAtLeast(selectedEvent.startStep + 1f)
                onUpdateEvent(selectedEvent.copy(endStep = next))
              },
              modifier = Modifier.weight(1f),
            )
          }

          // Motion, Angle, Scale, Alpha Sliders
          ModSliderRow(
            label = "Offset X",
            value = selectedEvent.offsetX,
            range = -240f..240f,
            display = "${selectedEvent.offsetX.roundToInt()} px",
            onValueChange = { onUpdateEvent(selectedEvent.copy(offsetX = it)) },
          )
          ModSliderRow(
            label = "Offset Y",
            value = selectedEvent.offsetY,
            range = -180f..180f,
            display = "${selectedEvent.offsetY.roundToInt()} px",
            onValueChange = { onUpdateEvent(selectedEvent.copy(offsetY = it)) },
          )
          ModSliderRow(
            label = "Wave Amp X",
            value = selectedEvent.waveAmpX,
            range = 0f..90f,
            display = "${selectedEvent.waveAmpX.roundToInt()} px",
            onValueChange = { onUpdateEvent(selectedEvent.copy(waveAmpX = it)) },
          )
          ModSliderRow(
            label = "Wave Amp Y",
            value = selectedEvent.waveAmpY,
            range = 0f..90f,
            display = "${selectedEvent.waveAmpY.roundToInt()} px",
            onValueChange = { onUpdateEvent(selectedEvent.copy(waveAmpY = it)) },
          )
          ModSliderRow(
            label = "Wave Speed",
            value = selectedEvent.waveSpeed,
            range = 0.2f..5f,
            display = String.format(Locale.US, "%.2fx", selectedEvent.waveSpeed),
            onValueChange = { onUpdateEvent(selectedEvent.copy(waveSpeed = it)) },
          )
          ModSliderRow(
            label = "Drunk Sway",
            value = selectedEvent.drunkAmp,
            range = 0f..90f,
            display = "${selectedEvent.drunkAmp.roundToInt()} px",
            onValueChange = { onUpdateEvent(selectedEvent.copy(drunkAmp = it)) },
          )
          ModSliderRow(
            label = "Angle",
            value = selectedEvent.angleDeg,
            range = -360f..360f,
            display = "${selectedEvent.angleDeg.roundToInt()} deg",
            onValueChange = { onUpdateEvent(selectedEvent.copy(angleDeg = it)) },
          )
          ModSliderRow(
            label = "Scale X",
            value = selectedEvent.scaleX,
            range = 0.3f..2.2f,
            display = String.format(Locale.US, "%.2fx", selectedEvent.scaleX),
            onValueChange = { onUpdateEvent(selectedEvent.copy(scaleX = it)) },
          )
          ModSliderRow(
            label = "Scale Y",
            value = selectedEvent.scaleY,
            range = 0.3f..2.2f,
            display = String.format(Locale.US, "%.2fx", selectedEvent.scaleY),
            onValueChange = { onUpdateEvent(selectedEvent.copy(scaleY = it)) },
          )
          ModSliderRow(
            label = "Strum Opacity",
            value = selectedEvent.alpha,
            range = 0f..1f,
            display = "${(selectedEvent.alpha * 100).roundToInt()}%",
            onValueChange = { onUpdateEvent(selectedEvent.copy(alpha = it)) },
          )
          ModSliderRow(
            label = "Note Opacity",
            value = selectedEvent.noteAlpha,
            range = 0f..1f,
            display = "${(selectedEvent.noteAlpha * 100).roundToInt()}%",
            onValueChange = { onUpdateEvent(selectedEvent.copy(noteAlpha = it)) },
          )
          ToggleRow(
            title = "Notes Visible (Keyframe State)",
            checked = selectedEvent.notesVisible,
            onCheckedChange = { onUpdateEvent(selectedEvent.copy(notesVisible = it)) },
            testTag = "modchart_notes_visible_switch",
          )
          ToggleRow(
            title = "Strums Visible (Keyframe State)",
            checked = selectedEvent.strumsVisible,
            onCheckedChange = { onUpdateEvent(selectedEvent.copy(strumsVisible = it)) },
            testTag = "modchart_strums_visible_switch",
          )
        }
      }
    }
  }
}

@Composable
private fun StepAdjustBox(
  label: String,
  value: Float,
  onAdjust: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = FnfBackground,
    shape = RoundedCornerShape(6.dp),
    modifier = modifier.border(1.dp, FnfBorder, RoundedCornerShape(6.dp)),
  ) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text("$label: ${value.roundToInt()}", style = MaterialTheme.typography.labelSmall, color = FnfTextPrimary)
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(-4f to "-4", -1f to "-1", 1f to "+1", 4f to "+4").forEach { (delta, txt) ->
          OutlinedButton(
            onClick = { onAdjust(delta) },
            modifier = Modifier.weight(1f).height(36.dp),
          ) {
            Text(txt, style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }
  }
}

@Composable
private fun ModSliderRow(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  display: String,
  onValueChange: (Float) -> Unit,
) {
  Column {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
      Text(display, style = MaterialTheme.typography.labelSmall, color = FnfCyan)
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = FnfMagenta,
        activeTrackColor = FnfMagenta,
        inactiveTrackColor = FnfBorder,
      ),
    )
  }
}
