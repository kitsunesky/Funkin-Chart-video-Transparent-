package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.model.CustomHudConfig
import com.example.model.CustomNoteskin
import com.example.model.CustomSplash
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
import com.example.ui.theme.FnfYellow
import kotlin.math.roundToInt

private data class HudColorPreset(
  val label: String,
  val oppArgb: Int,
  val bfArgb: Int,
)

private val HUD_COLOR_PRESETS = listOf(
  HudColorPreset("Classic", 0xFFAF66CE.toInt(), 0xFF31B0D1.toInt()),
  HudColorPreset("Pico/BF", 0xFFB7D855.toInt(), 0xFF31B0D1.toInt()),
  HudColorPreset("Crimson/Lime", 0xFFF9393F.toInt(), 0xFF12FA05.toInt()),
  HudColorPreset("Gold/Violet", 0xFFFFD84A.toInt(), 0xFF8A2BE2.toInt()),
  HudColorPreset("Monochrome", 0xFFE6E6E6.toInt(), 0xFF3A3A48.toInt()),
)

@Composable
fun NoteskinPanel(
  noteskin: CustomNoteskin,
  customSplash: CustomSplash,
  customHud: CustomHudConfig,
  onPickSpritesheet: () -> Unit,
  onPickXml: () -> Unit,
  onSelectEnginePreset: (NoteskinEnginePreset) -> Unit,
  onToggleEnabled: (Boolean) -> Unit,
  onClearNoteskin: () -> Unit,
  onPickSplashPng: () -> Unit,
  onPickSplashXml: () -> Unit,
  onToggleSplashEnabled: (Boolean) -> Unit,
  onClearSplash: () -> Unit,
  onPickOppIcon: () -> Unit,
  onPickBfIcon: () -> Unit,
  onClearOppIcon: () -> Unit,
  onClearBfIcon: () -> Unit,
  onUpdateHudConfig: ((CustomHudConfig) -> CustomHudConfig) -> Unit,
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
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // 1. Custom Noteskin Section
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
        StatusPairRow(
          label = "Spritesheet PNG",
          value = if (bmp != null) "${noteskin.sheetName ?: "Loaded"} (${bmp.width}x${bmp.height})" else "Not loaded",
          ok = bmp != null,
        )
        StatusPairRow(
          label = "Sparrow XML Atlas",
          value = if (atlas != null) "${noteskin.xmlName ?: "Loaded"} (${atlas.subTextures.size} frames)" else "Not loaded",
          ok = atlas != null,
        )
        if (atlas != null) {
          Text(
            text = "Mapped: Notes ${atlas.detectedNoteCount}/4 | Strums ${atlas.detectedReceptorCount}/4 | Confirm ${atlas.detectedConfirmCount}/4 | Holds ${atlas.detectedHoldCount}/4",
            style = MaterialTheme.typography.labelSmall,
            color = FnfCyan,
          )
        }
      }
    }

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
              .height(74.dp),
          ) {
            drawChecker(size.width, size.height)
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

    // 2. Custom Note Splash Section
    Text(
      text = "CUSTOM NOTE SPLASHES (PNG + XML)",
      style = MaterialTheme.typography.titleSmall,
      color = FnfYellow,
    )
    Text(
      text = "Load Psych/V-Slice noteSplashes.png + .xml for custom hit splashes in preview and video export.",
      style = MaterialTheme.typography.bodySmall,
      color = FnfTextMuted,
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onPickSplashPng,
        colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
        modifier = Modifier
          .weight(1f)
          .minimumInteractiveComponentSize()
          .testTag("load_splash_png_button"),
      ) {
        Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Splash .png", style = MaterialTheme.typography.labelMedium)
      }

      Button(
        onClick = onPickSplashXml,
        colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
        modifier = Modifier
          .weight(1f)
          .minimumInteractiveComponentSize()
          .testTag("load_splash_xml_button"),
      ) {
        Icon(Icons.Default.Code, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Splash .xml", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
      }
    }

    Surface(
      color = FnfSurfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusPairRow(
          label = "Splash Sheet PNG",
          value = customSplash.sheetName ?: "Built-in burst",
          ok = customSplash.bitmap != null,
        )
        StatusPairRow(
          label = "Splash Sparrow XML",
          value = if (customSplash.totalFrames > 0) {
            "${customSplash.xmlName ?: "Loaded"} (${customSplash.detectedDirectionCount}/4 dirs)"
          } else {
            "Not loaded"
          },
          ok = customSplash.detectedDirectionCount > 0,
        )
      }
    }

    val splashImg = customSplash.imageBitmap
    if (splashImg != null && customSplash.detectedDirectionCount > 0) {
      Surface(
        color = FnfBackground,
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .border(1.dp, FnfYellow, RoundedCornerShape(8.dp)),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text("SLICED SPLASH PREVIEW", style = MaterialTheme.typography.labelSmall, color = FnfYellow)
          Canvas(
            modifier = Modifier
              .fillMaxWidth()
              .height(68.dp),
          ) {
            drawChecker(size.width, size.height)
            val dirs = FnfDirection.entries
            val cellW = size.width / dirs.size
            val targetH = size.height * 0.8f
            dirs.forEachIndexed { idx, dir ->
              val sub = customSplash.splashFrameAt(dir, 0.35f) ?: return@forEachIndexed
              val maxDim = maxOf(sub.width, sub.height).coerceAtLeast(1).toFloat()
              val drawW = (sub.width / maxDim) * targetH
              val drawH = (sub.height / maxDim) * targetH
              val cx = cellW * (idx + 0.5f)
              val cy = size.height * 0.5f
              val sx = sub.x.coerceIn(0, splashImg.width - 1)
              val sy = sub.y.coerceIn(0, splashImg.height - 1)
              val sw = sub.width.coerceIn(1, splashImg.width - sx)
              val sh = sub.height.coerceIn(1, splashImg.height - sy)
              drawImage(
                image = splashImg,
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
      title = "Use Custom Splash Sheet",
      checked = customSplash.enabled,
      onCheckedChange = onToggleSplashEnabled,
      testTag = "enable_custom_splash_switch",
    )

    if (customSplash.bitmap != null || customSplash.totalFrames > 0) {
      OutlinedButton(
        onClick = onClearSplash,
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("clear_splash_button"),
      ) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Reset to Default 2021 Splashes", style = MaterialTheme.typography.labelMedium)
      }
    }

    // 3. Custom Health Icons & 2021 FNF HUD
    Text(
      text = "CUSTOM HEALTH ICONS & 2021 HUD",
      style = MaterialTheme.typography.titleSmall,
      color = FnfMagenta,
    )
    Text(
      text = "Supports classic 2-frame icon-dad.png / icon-bf.png (neutral + losing) or square portraits, plus HUD styling.",
      style = MaterialTheme.typography.bodySmall,
      color = FnfTextMuted,
    )

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Button(
        onClick = onPickOppIcon,
        colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
        modifier = Modifier
          .weight(1f)
          .minimumInteractiveComponentSize()
          .testTag("load_opp_icon_button"),
      ) {
        Icon(Icons.Default.Face, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Opp Icon .png", style = MaterialTheme.typography.labelMedium)
      }

      Button(
        onClick = onPickBfIcon,
        colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
        modifier = Modifier
          .weight(1f)
          .minimumInteractiveComponentSize()
          .testTag("load_bf_icon_button"),
      ) {
        Icon(Icons.Default.Face, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("BF Icon .png", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
      }
    }

    if (customHud.oppIconImageBitmap != null || customHud.bfIconImageBitmap != null) {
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
            .padding(10.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val oppImg = customHud.oppIconImageBitmap
          val bfImg = customHud.bfIconImageBitmap
          if (oppImg != null) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "Opp: ${customHud.oppIconName ?: "Loaded"}",
                style = MaterialTheme.typography.labelSmall,
                color = FnfLime,
                maxLines = 1,
              )
              OutlinedButton(
                onClick = onClearOppIcon,
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
              ) {
                Text("Clear Opp", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
          if (bfImg != null) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                text = "BF: ${customHud.bfIconName ?: "Loaded"}",
                style = MaterialTheme.typography.labelSmall,
                color = FnfCyan,
                maxLines = 1,
              )
              OutlinedButton(
                onClick = onClearBfIcon,
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
              ) {
                Text("Clear BF", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
      }
    }

    Text("Health Bar Color Preset", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      HUD_COLOR_PRESETS.forEach { preset ->
        val selected = customHud.oppBarColorArgb == preset.oppArgb && customHud.bfBarColorArgb == preset.bfArgb
        FilterChip(
          selected = selected,
          onClick = {
            onUpdateHudConfig {
              it.copy(oppBarColorArgb = preset.oppArgb, bfBarColorArgb = preset.bfArgb)
            }
          },
          leadingIcon = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .background(Color(preset.oppArgb), RoundedCornerShape(2.dp)),
              )
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .background(Color(preset.bfArgb), RoundedCornerShape(2.dp)),
              )
            }
          },
          label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
          colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = FnfCyan,
            selectedLabelColor = FnfBackground,
          ),
          modifier = Modifier.testTag("hud_palette_${preset.label.lowercase().replace("/", "_")}"),
        )
      }
    }

    OutlinedTextField(
      value = customHud.customHudTitle,
      onValueChange = { next -> onUpdateHudConfig { it.copy(customHudTitle = next) } },
      label = { Text("Custom HUD Watermark / Song Subtitle (Optional)") },
      singleLine = true,
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = FnfCyan,
        unfocusedBorderColor = FnfBorder,
        focusedTextColor = FnfTextPrimary,
        unfocusedTextColor = FnfTextPrimary,
        focusedLabelColor = FnfCyan,
        unfocusedLabelColor = FnfTextMuted,
      ),
      modifier = Modifier.fillMaxWidth().testTag("custom_hud_title_input"),
    )

    ToggleRow(
      title = "Show Score, Misses & Rating Text",
      checked = customHud.showScoreText,
      onCheckedChange = { checked -> onUpdateHudConfig { it.copy(showScoreText = checked) } },
      testTag = "hud_score_text_switch",
    )
    ToggleRow(
      title = "Show Song Time Bar",
      checked = customHud.showTimeBar,
      onCheckedChange = { checked -> onUpdateHudConfig { it.copy(showTimeBar = checked) } },
      testTag = "hud_time_bar_switch",
    )
    ToggleRow(
      title = "Show Sick!! / Combo Rating Popup",
      checked = customHud.showRatingPopup,
      onCheckedChange = { checked -> onUpdateHudConfig { it.copy(showRatingPopup = checked) } },
      testTag = "hud_rating_popup_switch",
    )
  }
}

@Composable
private fun StatusPairRow(label: String, value: String, ok: Boolean) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
    Text(
      text = value,
      style = MaterialTheme.typography.labelSmall,
      color = if (ok) FnfLime else FnfRed,
    )
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChecker(width: Float, height: Float) {
  val tile = 16f
  val cols = (width / tile).toInt() + 1
  val rows = (height / tile).toInt() + 1
  for (r in 0 until rows) {
    for (c in 0 until cols) {
      drawRect(
        color = if ((r + c) % 2 == 0) FnfCheckerSubtleA else FnfCheckerSubtleB,
        topLeft = Offset(c * tile, r * tile),
        size = Size(tile, tile),
      )
    }
  }
}
