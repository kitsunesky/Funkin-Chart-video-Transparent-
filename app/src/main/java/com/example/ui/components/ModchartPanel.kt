package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.modchart.ModchartEngine
import com.example.model.MiddlescrollOverrideMode
import com.example.model.ModchartBehavior
import com.example.model.ModchartEasing
import com.example.model.ModchartEvent
import com.example.model.ModchartTarget
import com.example.model.ScrollOverrideMode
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
            text = "Tap a preset above or Add Keyframe to animate unlimited arrow positions, mutual mirror, scroll/layout swaps, angle, scale, alpha, and easing.",
            style = MaterialTheme.typography.bodySmall,
            color = FnfTextMuted,
          )
        }
      }
    } else {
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
                val laneSummary = if (ev.mutualMirror) {
                  "Mutual"
                } else if (ev.targetLanes.isNotEmpty()) {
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

          // Mutual Modchart Interactive Editor
          MutualModchartPadCard(
            event = selectedEvent,
            onUpdateEvent = onUpdateEvent,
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

          // Scroll Direction & Layout Modchart Overrides
          Text("Scroll Direction Modchart Override", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            ScrollOverrideMode.entries.forEach { mode ->
              FilterChip(
                selected = selectedEvent.scrollMode == mode,
                onClick = { onUpdateEvent(selectedEvent.copy(scrollMode = mode)) },
                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = FnfYellow,
                  selectedLabelColor = FnfBackground,
                ),
                modifier = Modifier.testTag("modchart_scroll_mode_${mode.name.lowercase()}"),
              )
            }
          }

          Text("Middlescroll / Sidescroll Modchart Override", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            MiddlescrollOverrideMode.entries.forEach { mode ->
              FilterChip(
                selected = selectedEvent.middlescrollMode == mode,
                onClick = { onUpdateEvent(selectedEvent.copy(middlescrollMode = mode)) },
                label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = FnfCyan,
                  selectedLabelColor = FnfBackground,
                ),
                modifier = Modifier.testTag("modchart_mid_mode_${mode.name.lowercase()}"),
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

          // Step range controls (direct numeric + nudge)
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            StepAdjustBox(
              label = "Start Step",
              value = selectedEvent.startStep,
              onSetExact = { next ->
                val clamped = next.coerceAtLeast(0f)
                onUpdateEvent(selectedEvent.copy(startStep = clamped, endStep = maxOf(selectedEvent.endStep, clamped + 0.5f)))
              },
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
              onSetExact = { next ->
                val clamped = next.coerceAtLeast(selectedEvent.startStep + 0.5f)
                onUpdateEvent(selectedEvent.copy(endStep = clamped))
              },
              onAdjust = { delta ->
                val next = (selectedEvent.endStep + delta).coerceAtLeast(selectedEvent.startStep + 1f)
                onUpdateEvent(selectedEvent.copy(endStep = next))
              },
              modifier = Modifier.weight(1f),
            )
          }

          // Unlimited Position, Wave, Drunk, Angle & Scale Controls (Any Positive or Negative Number!)
          UnlimitedNumericModRow(
            label = "Offset X (Unlimited px)",
            value = selectedEvent.offsetX,
            sliderRange = -1280f..1280f,
            nudgeStep = 100f,
            unit = "px",
            testTag = "mod_offset_x_input",
            onValueChange = { onUpdateEvent(selectedEvent.copy(offsetX = it)) },
          )
          UnlimitedNumericModRow(
            label = "Offset Y (Unlimited px)",
            value = selectedEvent.offsetY,
            sliderRange = -720f..720f,
            nudgeStep = 100f,
            unit = "px",
            testTag = "mod_offset_y_input",
            onValueChange = { onUpdateEvent(selectedEvent.copy(offsetY = it)) },
          )
          UnlimitedNumericModRow(
            label = "Wave Amp X (Unlimited)",
            value = selectedEvent.waveAmpX,
            sliderRange = -400f..400f,
            nudgeStep = 50f,
            unit = "px",
            testTag = "mod_wave_x_input",
            onValueChange = { onUpdateEvent(selectedEvent.copy(waveAmpX = it)) },
          )
          UnlimitedNumericModRow(
            label = "Wave Amp Y (Unlimited)",
            value = selectedEvent.waveAmpY,
            sliderRange = -400f..400f,
            nudgeStep = 50f,
            unit = "px",
            testTag = "mod_wave_y_input",
            onValueChange = { onUpdateEvent(selectedEvent.copy(waveAmpY = it)) },
          )
          UnlimitedNumericModRow(
            label = "Wave Speed",
            value = selectedEvent.waveSpeed,
            sliderRange = 0f..10f,
            nudgeStep = 0.5f,
            unit = "x",
            testTag = "mod_wave_speed_input",
            onValueChange = { onUpdateEvent(selectedEvent.copy(waveSpeed = it)) },
          )
          UnlimitedNumericModRow(
            label = "Drunk Sway (Unlimited)",
            value = selectedEvent.drunkAmp,
            sliderRange = -400f..400f,
            nudgeStep = 50f,
            unit = "px",
            testTag = "mod_drunk_input",
            onValueChange = { onUpdateEvent(selectedEvent.copy(drunkAmp = it)) },
          )
          UnlimitedNumericModRow(
            label = "Angle (Unlimited deg)",
            value = selectedEvent.angleDeg,
            sliderRange = -720f..720f,
            nudgeStep = 90f,
            unit = "deg",
            testTag = "mod_angle_input",
            onValueChange = { onUpdateEvent(selectedEvent.copy(angleDeg = it)) },
          )
          ModSliderRow(
            label = "Scale X",
            value = selectedEvent.scaleX,
            range = 0.1f..4.0f,
            display = String.format(Locale.US, "%.2fx", selectedEvent.scaleX),
            onValueChange = { onUpdateEvent(selectedEvent.copy(scaleX = it)) },
          )
          ModSliderRow(
            label = "Scale Y",
            value = selectedEvent.scaleY,
            range = 0.1f..4.0f,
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

          Surface(
            color = FnfBackground,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, FnfCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
          ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("MODCHART WINDOWS (FLOATING STAGE FRAME)", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
              ToggleRow(
                title = "Animate Stage Window in Keyframe",
                checked = selectedEvent.affectWindow,
                onCheckedChange = { onUpdateEvent(selectedEvent.copy(affectWindow = it)) },
                testTag = "modchart_affect_window_switch",
              )
              if (selectedEvent.affectWindow) {
                UnlimitedNumericModRow(
                  label = "Window Offset X (Unlimited px)",
                  value = selectedEvent.winOffsetX,
                  sliderRange = -640f..640f,
                  nudgeStep = 60f,
                  unit = "px",
                  testTag = "mod_win_x_input",
                  onValueChange = { onUpdateEvent(selectedEvent.copy(winOffsetX = it)) },
                )
                UnlimitedNumericModRow(
                  label = "Window Offset Y (Unlimited px)",
                  value = selectedEvent.winOffsetY,
                  sliderRange = -360f..360f,
                  nudgeStep = 50f,
                  unit = "px",
                  testTag = "mod_win_y_input",
                  onValueChange = { onUpdateEvent(selectedEvent.copy(winOffsetY = it)) },
                )
                ModSliderRow(
                  label = "Window Width Scale",
                  value = selectedEvent.winWidthScale,
                  range = 0.2f..2.0f,
                  display = String.format(Locale.US, "%.2fx", selectedEvent.winWidthScale),
                  onValueChange = { onUpdateEvent(selectedEvent.copy(winWidthScale = it)) },
                )
                ModSliderRow(
                  label = "Window Height Scale",
                  value = selectedEvent.winHeightScale,
                  range = 0.2f..2.0f,
                  display = String.format(Locale.US, "%.2fx", selectedEvent.winHeightScale),
                  onValueChange = { onUpdateEvent(selectedEvent.copy(winHeightScale = it)) },
                )
                UnlimitedNumericModRow(
                  label = "Window Angle (deg)",
                  value = selectedEvent.winAngleDeg,
                  sliderRange = -360f..360f,
                  nudgeStep = 15f,
                  unit = "deg",
                  testTag = "mod_win_angle_input",
                  onValueChange = { onUpdateEvent(selectedEvent.copy(winAngleDeg = it)) },
                )
                ModSliderRow(
                  label = "Window Alpha",
                  value = selectedEvent.winAlpha,
                  range = 0f..1f,
                  display = "${(selectedEvent.winAlpha * 100).roundToInt()}%",
                  onValueChange = { onUpdateEvent(selectedEvent.copy(winAlpha = it)) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MutualModchartPadCard(
  event: ModchartEvent,
  onUpdateEvent: (ModchartEvent) -> Unit,
) {
  Surface(
    color = FnfBackground,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfMagenta.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text("MUTUAL EDITOR (PAIRED OPP + BF XY PAD)", style = MaterialTheme.typography.labelSmall, color = FnfMagenta)
      ToggleRow(
        title = "Mutual Mirror (Opp <-> BF Symmetrical X & Angle)",
        checked = event.mutualMirror,
        onCheckedChange = { checked ->
          onUpdateEvent(
            event.copy(
              mutualMirror = checked,
              target = if (checked) ModchartTarget.ALL else event.target,
              targetLanes = if (checked) (0..7).toSet() else event.targetLanes,
            )
          )
        },
        testTag = "modchart_mutual_mirror_switch",
      )

      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(110.dp)
          .background(FnfPanelElevated, RoundedCornerShape(6.dp))
          .border(1.dp, FnfBorder, RoundedCornerShape(6.dp))
          .pointerInput(event.id, event.mutualMirror) {
            detectTapGestures { pos ->
              val nx = ((pos.x / size.width) - 0.5f) * 2f
              val ny = ((pos.y / size.height) - 0.5f) * 2f
              onUpdateEvent(
                event.copy(
                  offsetX = (nx * 640f).roundToInt().toFloat(),
                  offsetY = (ny * 320f).roundToInt().toFloat(),
                )
              )
            }
          }
          .pointerInput(event.id, event.mutualMirror) {
            detectDragGestures { change, _ ->
              change.consume()
              val pos = change.position
              val nx = ((pos.x / size.width) - 0.5f) * 2f
              val ny = ((pos.y / size.height) - 0.5f) * 2f
              onUpdateEvent(
                event.copy(
                  offsetX = (nx * 640f).roundToInt().toFloat(),
                  offsetY = (ny * 320f).roundToInt().toFloat(),
                )
              )
            }
          }
          .testTag("mutual_modchart_xy_pad"),
      ) {
        val w = size.width
        val h = size.height
        drawLine(FnfBorder, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.5f)
        drawLine(FnfBorder, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.5f)

        val dx = (event.offsetX / 640f).coerceIn(-0.46f, 0.46f) * (w * 0.48f)
        val dy = (event.offsetY / 320f).coerceIn(-0.45f, 0.45f) * (h * 0.48f)
        val oppX = (w * 0.27f + dx).coerceIn(10f, w - 10f)
        val oppY = (h * 0.5f + dy).coerceIn(10f, h - 10f)
        val bfMirrorSign = if (event.mutualMirror) -1f else 1f
        val bfX = (w * 0.73f + dx * bfMirrorSign).coerceIn(10f, w - 10f)
        val bfY = (h * 0.5f + dy).coerceIn(10f, h - 10f)

        drawLine(FnfMagenta.copy(alpha = 0.45f), Offset(w * 0.27f, h * 0.5f), Offset(oppX, oppY), strokeWidth = 2f)
        drawLine(FnfCyan.copy(alpha = 0.45f), Offset(w * 0.73f, h * 0.5f), Offset(bfX, bfY), strokeWidth = 2f)
        drawCircle(FnfMagenta, radius = 9f, center = Offset(oppX, oppY))
        drawCircle(FnfCyan, radius = 9f, center = Offset(bfX, bfY))
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
          onClick = { onUpdateEvent(event.copy(offsetX = 0f, offsetY = 0f, angleDeg = 0f)) },
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
        ) {
          Text("Center (0,0)", style = MaterialTheme.typography.labelSmall)
        }
        OutlinedButton(
          onClick = {
            onUpdateEvent(
              event.copy(
                mutualMirror = true,
                target = ModchartTarget.ALL,
                targetLanes = (0..7).toSet(),
                offsetX = 576f,
                offsetY = 0f,
              )
            )
          },
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("mutual_swap_sides_button"),
        ) {
          Text("Swap Sides", style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
private fun StepAdjustBox(
  label: String,
  value: Float,
  onSetExact: (Float) -> Unit,
  onAdjust: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  var text by remember(value) { mutableStateOf(value.roundToInt().toString()) }
  LaunchedEffect(value) {
    text = value.roundToInt().toString()
  }

  Surface(
    color = FnfBackground,
    shape = RoundedCornerShape(6.dp),
    modifier = modifier.border(1.dp, FnfBorder, RoundedCornerShape(6.dp)),
  ) {
    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      OutlinedTextField(
        value = text,
        onValueChange = { raw ->
          text = raw
          raw.trim().toFloatOrNull()?.let { onSetExact(it) }
        },
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = FnfCyan,
          unfocusedBorderColor = FnfBorder,
          focusedTextColor = FnfTextPrimary,
          unfocusedTextColor = FnfTextPrimary,
        ),
        modifier = Modifier.fillMaxWidth(),
      )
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
private fun UnlimitedNumericModRow(
  label: String,
  value: Float,
  sliderRange: ClosedFloatingPointRange<Float>,
  nudgeStep: Float,
  unit: String,
  testTag: String,
  onValueChange: (Float) -> Unit,
) {
  val formatted = if (nudgeStep < 1f) {
    String.format(Locale.US, "%.2f", value)
  } else {
    value.roundToInt().toString()
  }
  var text by remember(value) { mutableStateOf(formatted) }
  LaunchedEffect(formatted) {
    if (text.trim().toFloatOrNull() != value) {
      text = formatted
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = FnfTextMuted, modifier = Modifier.weight(1f))
      Text("$formatted $unit", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = { onValueChange(value - nudgeStep) },
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Text("-${if (nudgeStep < 1f) nudgeStep.toString() else nudgeStep.roundToInt().toString()}", style = MaterialTheme.typography.labelSmall)
      }
      OutlinedTextField(
        value = text,
        onValueChange = { raw ->
          text = raw
          val parsed = raw.trim().toFloatOrNull()
          if (parsed != null && parsed.isFinite()) {
            onValueChange(parsed)
          }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = FnfCyan,
          unfocusedBorderColor = FnfBorder,
          focusedTextColor = FnfTextPrimary,
          unfocusedTextColor = FnfTextPrimary,
        ),
        modifier = Modifier.weight(1f).testTag(testTag),
      )
      OutlinedButton(
        onClick = { onValueChange(value + nudgeStep) },
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Text("+${if (nudgeStep < 1f) nudgeStep.toString() else nudgeStep.roundToInt().toString()}", style = MaterialTheme.typography.labelSmall)
      }
    }

    Slider(
      value = value.coerceIn(sliderRange.start, sliderRange.endInclusive),
      onValueChange = onValueChange,
      valueRange = sliderRange,
      colors = SliderDefaults.colors(
        thumbColor = FnfMagenta,
        activeTrackColor = FnfMagenta,
        inactiveTrackColor = FnfBorder,
      ),
    )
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

