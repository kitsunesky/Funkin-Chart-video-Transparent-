package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.FnfChart
import com.example.model.FnfDirection
import com.example.model.FnfNote
import com.example.model.FnfSection
import com.example.model.NoteTypeOption
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBeatLine
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCheckerA
import com.example.ui.theme.FnfCheckerB
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfHurtDark
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfNoteDown
import com.example.ui.theme.FnfNoteLeft
import com.example.ui.theme.FnfNoteRight
import com.example.ui.theme.FnfNoteUp
import com.example.ui.theme.FnfPanelElevated
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import kotlin.math.abs
import kotlin.math.roundToInt

private fun laneColor(lane: Int): Color =
  when (lane % 4) {
    0 -> FnfNoteLeft
    1 -> FnfNoteDown
    2 -> FnfNoteUp
    else -> FnfNoteRight
  }

@Composable
fun ChartGridPanel(
  chart: FnfChart,
  selectedSectionIndex: Int,
  currentTimeMs: Double,
  activeNoteType: NoteTypeOption,
  selectedNoteId: String?,
  onSelectSection: (Int) -> Unit,
  onAddSection: () -> Unit,
  onSelectNoteType: (NoteTypeOption) -> Unit,
  onToggleCellNote: (sectionIndex: Int, stepInSection: Int, lane: Int) -> Unit,
  onAdjustSelectedSustain: (deltaSteps: Int) -> Unit,
  onDeleteSelectedNote: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val safeSecIndex = selectedSectionIndex.coerceIn(0, (chart.sections.size - 1).coerceAtLeast(0))
  val section: FnfSection = chart.sections.getOrElse(safeSecIndex) { FnfSection(index = 0, bpm = chart.bpm) }
  val sectionStarts = remember(chart) { chart.sectionStartTimesMs() }
  val secStartMs = sectionStarts.getOrElse(safeSecIndex) { 0.0 }
  val activeBpm = remember(chart, safeSecIndex) {
    var b = chart.bpm
    for (i in 0..safeSecIndex.coerceAtMost(chart.sections.lastIndex)) {
      val s = chart.sections[i]
      if (s.changeBpm && s.bpm > 0f) b = s.bpm
    }
    b
  }
  val stepMs = FnfChart.stepCrochetMs(activeBpm)
  val totalStepsInSec = section.stepCount
  val playheadStepInSec = ((currentTimeMs - secStartMs) / stepMs)

  val selectedNote = remember(section, selectedNoteId) {
    section.notes.firstOrNull { it.id == selectedNoteId }
  }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(FnfSurface)
      .padding(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // Section navigation + Note type selector
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = { onSelectSection((safeSecIndex - 1).coerceAtLeast(0)) },
          enabled = safeSecIndex > 0,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("prev_section_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = "Previous section",
          )
        }
        Text(
          text = "SEC ${safeSecIndex + 1}/${chart.sections.size.coerceAtLeast(1)}",
          style = MaterialTheme.typography.titleSmall,
          color = if (section.mustHitSection) FnfCyan else FnfMagenta,
        )
        IconButton(
          onClick = { onSelectSection((safeSecIndex + 1).coerceAtMost(chart.sections.lastIndex.coerceAtLeast(0))) },
          enabled = safeSecIndex < chart.sections.lastIndex,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("next_section_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Next section",
          )
        }
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = if (section.mustHitSection) "MUST HIT: BF" else "MUST HIT: OPP",
          style = MaterialTheme.typography.labelSmall,
          color = FnfTextMuted,
        )
        OutlinedButton(
          onClick = onAddSection,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("add_section_button"),
        ) {
          Icon(Icons.Default.Add, contentDescription = "Add section", modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Sec", style = MaterialTheme.typography.labelMedium)
        }
      }
    }

    // Note type chips + Selected note sustain control
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      listOf(NoteTypeOption.NORMAL, NoteTypeOption.ALT_ANIM, NoteTypeOption.HURT).forEach { typeOpt ->
        FilterChip(
          selected = activeNoteType == typeOpt,
          onClick = { onSelectNoteType(typeOpt) },
          label = { Text(typeOpt.displayLabel, style = MaterialTheme.typography.labelSmall) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = if (typeOpt == NoteTypeOption.HURT) FnfRed else FnfMagenta,
            selectedLabelColor = FnfTextPrimary,
          ),
          modifier = Modifier.testTag("note_type_${typeOpt.name.lowercase()}"),
        )
      }

      if (selectedNote != null) {
        val sustainSteps = (selectedNote.sustainLengthMs / stepMs).roundToInt()
        Surface(
          color = FnfPanelElevated,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier.border(1.dp, FnfCyan, RoundedCornerShape(8.dp)),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp),
          ) {
            Text(
              text = "Hold ${sustainSteps}st",
              style = MaterialTheme.typography.labelSmall,
              color = FnfCyan,
            )
            IconButton(
              onClick = { onAdjustSelectedSustain(-1) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("sustain_minus_button"),
            ) {
              Icon(Icons.Default.Remove, contentDescription = "Decrease sustain", modifier = Modifier.size(16.dp))
            }
            IconButton(
              onClick = { onAdjustSelectedSustain(1) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("sustain_plus_button"),
            ) {
              Icon(Icons.Default.Add, contentDescription = "Increase sustain", modifier = Modifier.size(16.dp))
            }
            IconButton(
              onClick = onDeleteSelectedNote,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_note_button"),
            ) {
              Icon(Icons.Default.Delete, contentDescription = "Delete note", tint = FnfRed, modifier = Modifier.size(16.dp))
            }
          }
        }
      }
    }

    // 8-lane column headers (Opponent 0-3 | Player 4-7)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .background(FnfBackground, RoundedCornerShape(6.dp))
        .border(1.dp, FnfBorder, RoundedCornerShape(6.dp))
        .padding(vertical = 4.dp, horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "ST",
        style = MaterialTheme.typography.labelSmall,
        color = FnfTextMuted,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(30.dp),
      )
      for (lane in 0..7) {
        if (lane == 4) {
          Box(
            modifier = Modifier
              .width(3.dp)
              .height(20.dp)
              .background(FnfYellow),
          )
        }
        val dir = FnfDirection.fromLane(lane)
        val groupPrefix = if (lane < 4) "P2" else "P1"
        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = "$groupPrefix ${dir.shortLabel}",
            style = MaterialTheme.typography.labelSmall,
            color = laneColor(lane),
            fontWeight = FontWeight.Bold,
          )
        }
      }
    }

    // Checkerboard Step Grid
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .clip(RoundedCornerShape(6.dp))
        .border(2.dp, FnfBorder, RoundedCornerShape(6.dp))
        .verticalScroll(rememberScrollState()),
    ) {
      for (step in 0 until totalStepsInSec) {
        val isBeatStart = step % 4 == 0
        val isPlayheadRow = playheadStepInSec >= step && playheadStepInSec < step + 1.0
        val rowBorderColor = when {
          isPlayheadRow -> FnfMagenta
          isBeatStart -> FnfBeatLine
          else -> Color.Transparent
        }

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(if (isPlayheadRow) FnfMagenta.copy(alpha = 0.14f) else Color.Transparent)
            .then(
              if (rowBorderColor != Color.Transparent) {
                Modifier.border(1.dp, rowBorderColor)
              } else {
                Modifier
              }
            ),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val rowStartMs = secStartMs + step * stepMs
          val hasEventHere = chart.events.any { abs(it.timeMs - rowStartMs) < (stepMs * 0.45) }
          Box(
            modifier = Modifier
              .width(30.dp)
              .height(38.dp)
              .background(if (hasEventHere) FnfYellow else if (isBeatStart) FnfPanelElevated else FnfBackground),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = if (hasEventHere) "EV" else step.toString(),
              style = MaterialTheme.typography.labelSmall,
              color = if (hasEventHere) FnfBackground else if (isBeatStart) FnfTextPrimary else FnfTextMuted,
              fontWeight = if (hasEventHere) FontWeight.Bold else FontWeight.Normal,
            )
          }

          for (lane in 0..7) {
            if (lane == 4) {
              Box(
                modifier = Modifier
                  .width(3.dp)
                  .height(38.dp)
                  .background(FnfYellow.copy(alpha = 0.7f)),
              )
            }
            val cellBg = if ((step + lane) % 2 == 0) FnfCheckerA else FnfCheckerB
            val expectedTime = secStartMs + step * stepMs
            val cellNote: FnfNote? = section.notes.firstOrNull {
              it.lane == lane && abs(it.strumTimeMs - expectedTime) < (stepMs * 0.45)
            }
            val activeHoldNote: FnfNote? = if (cellNote == null) {
              section.notes.firstOrNull {
                it.lane == lane &&
                  it.sustainLengthMs > stepMs * 0.5 &&
                  expectedTime > it.strumTimeMs + stepMs * 0.45 &&
                  expectedTime <= it.strumTimeMs + it.sustainLengthMs + stepMs * 0.15
              }
            } else {
              null
            }
            val isNoteSelected = cellNote != null && cellNote.id == selectedNoteId

            Box(
              modifier = Modifier
                .weight(1f)
                .height(38.dp)
                .background(cellBg)
                .clickable { onToggleCellNote(safeSecIndex, step, lane) }
                .testTag("grid_cell_${step}_$lane"),
              contentAlignment = Alignment.Center,
            ) {
              if (activeHoldNote != null) {
                val isHurtHold = NoteTypeOption.fromRaw(activeHoldNote.noteType) == NoteTypeOption.HURT
                Box(
                  modifier = Modifier
                    .width(12.dp)
                    .fillMaxSize()
                    .background((if (isHurtHold) FnfRed else laneColor(lane)).copy(alpha = 0.55f))
                )
              }
              if (cellNote != null) {
                val isHurt = NoteTypeOption.fromRaw(cellNote.noteType) == NoteTypeOption.HURT
                val chipColor = if (isHurt) FnfHurtDark else laneColor(lane)
                val sustainSteps = (cellNote.sustainLengthMs / stepMs).roundToInt()

                Box(
                  modifier = Modifier
                    .padding(3.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(5.dp))
                    .background(chipColor)
                    .border(
                      width = if (isNoteSelected) 2.dp else 1.dp,
                      color = if (isNoteSelected) Color.White else if (isHurt) FnfRed else Color.Black,
                      shape = RoundedCornerShape(5.dp),
                    ),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = when {
                      isHurt -> "X"
                      sustainSteps > 0 -> "${sustainSteps}H"
                      cellNote.noteType.isNotEmpty() -> "A"
                      else -> FnfDirection.fromLane(lane).shortLabel
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isHurt) Color.White else FnfBackground,
                    fontWeight = FontWeight.Bold,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
