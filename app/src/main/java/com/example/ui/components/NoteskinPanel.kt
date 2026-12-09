package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.model.CustomNoteskin
import com.example.model.FnfDirection
import com.example.model.NoteskinEnginePreset
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCheckerSubtleA
import com.example.ui.theme.FnfCheckerSubtleB
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfLime
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import kotlin.math.roundToInt

@Composable
fun NoteskinPanel(
  noteskin: CustomNoteskin,
  onPickSpritesheet: () -> Unit,
  onPickXml: () -> Unit,
  onSelectEnginePreset: (NoteskinEnginePreset) -> Unit,
  onToggleEnabled: (Boolean) -> Unit,
  onClearNoteskin: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val atlas = noteskin.atlas
  val bmp = noteskin.bitmap

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(FnfSurface)
      .verticalScroll(rememberScrollState())
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "CUSTOM NOTESKIN (SPRITESHEET + SPARROW XML)",
      style = MaterialTheme.typography.titleSmall,
      color = FnfCyan,
    )

    Text(
      text = "Load any FNF engine NOTE_assets.png and Sparrow .xml (Psych, V-Slice, P-Slice, Codename, Kade, Forever, Nightmare).",
      style = MaterialTheme.typography.bodySmall,
      color = FnfTextMuted,
    )

    Text("Engine XML Tag Matcher", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      NoteskinEnginePreset.entries.forEach { preset ->
        FilterChip(
          selected = noteskin.enginePreset == preset,
          onClick = { onSelectEnginePreset(preset) },
          label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = FnfCyan,
            selectedLabelColor = FnfBackground,
          ),
          modifier = Modifier.testTag("noteskin_preset_${preset.name.lowercase()}"),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onPickSpritesheet,
        colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
        modifier = Modifier
          .weight(1f)
          .minimumInteractiveComponentSize()
          .testTag("load_noteskin_png_button"),
      ) {
        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Load Sheet .png", style = MaterialTheme.typography.labelMedium)
      }

      Button(
        onClick = onPickXml,
        colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
        modifier = Modifier
          .weight(1f)
          .minimumInteractiveComponentSize()
          .testTag("load_noteskin_xml_button"),
      ) {
        Icon(Icons.Default.Code, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Load Atlas .xml", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
      }
    }

    // Asset Diagnostics Card
    Surface(
      color = FnfSurfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
    ) {
      Column(
        modifier = Modifier.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Spritesheet PNG", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Text(
            text = if (bmp != null) {
              "${noteskin.sheetName ?: "Loaded"} (${bmp.width}x${bmp.height})"
            } else {
              "Not loaded"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (bmp != null) FnfLime else FnfRed,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Sparrow XML Atlas", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Text(
            text = if (atlas != null) {
              "${noteskin.xmlName ?: "Loaded"} (${atlas.subTextures.size} frames)"
            } else {
              "Not loaded"
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (atlas != null) FnfLime else FnfRed,
          )
        }

        if (atlas != null) {
          Text(
            text = "Mapped: Notes ${atlas.detectedNoteCount}/4 | Strums ${atlas.detectedReceptorCount}/4 | Confirm ${atlas.detectedConfirmCount}/4 | Holds ${atlas.detectedHoldCount}/4",
            style = MaterialTheme.typography.labelSmall,
            color = FnfCyan,
          )
        }
      }
    }

    // Sliced Preview Strip
    val previewImg = noteskin.imageBitmap
    if (previewImg != null && atlas != null && atlas.hasMinimumSprites) {
      Surface(
        color = FnfBackground,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, FnfCyan, RoundedCornerShape(8.dp)),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("SLICED NOTESKIN PREVIEW", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
          Canvas(
            modifier = Modifier
              .fillMaxWidth()
              .height(78.dp),
          ) {
            val tile = 16f
            val cols = (size.width / tile).toInt() + 1
            val rows = (size.height / tile).toInt() + 1
            for (r in 0 until rows) {
              for (c in 0 until cols) {
                drawRect(
                  color = if ((r + c) % 2 == 0) FnfCheckerSubtleA else FnfCheckerSubtleB,
                  topLeft = Offset(c * tile, r * tile),
                  size = Size(tile, tile),
                )
              }
            }

            val dirs = FnfDirection.entries
            val cellW = size.width / dirs.size
            val targetH = size.height * 0.78f
            dirs.forEachIndexed { idx, dir ->
              val set = atlas.byDirection[dir] ?: return@forEachIndexed
              val sub = set.noteArrow.firstOrNull() ?: set.idleReceptor.firstOrNull() ?: return@forEachIndexed
              val maxDim = maxOf(sub.width, sub.height).coerceAtLeast(1).toFloat()
              val drawW = (sub.width / maxDim) * targetH
              val drawH = (sub.height / maxDim) * targetH
              val cx = cellW * (idx + 0.5f)
              val cy = size.height * 0.5f
              val sx = sub.x.coerceIn(0, previewImg.width - 1)
              val sy = sub.y.coerceIn(0, previewImg.height - 1)
              val sw = sub.width.coerceIn(1, previewImg.width - sx)
              val sh = sub.height.coerceIn(1, previewImg.height - sy)

              drawImage(
                image = previewImg,
                srcOffset = IntOffset(sx, sy),
                srcSize = IntSize(sw, sh),
                dstOffset = IntOffset((cx - drawW / 2f).roundToInt(), (cy - drawH / 2f).roundToInt()),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
              )
            }
          }
        }
      }
    }

    ToggleRow(
      title = "Use Custom Noteskin",
      checked = noteskin.enabled,
      onCheckedChange = onToggleEnabled,
      testTag = "enable_custom_noteskin_switch",
    )

    if (bmp != null || atlas != null) {
      OutlinedButton(
        onClick = onClearNoteskin,
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("clear_noteskin_button"),
      ) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Reset to Default 2021 Arrows", style = MaterialTheme.typography.labelMedium)
      }
    }
  }
}
