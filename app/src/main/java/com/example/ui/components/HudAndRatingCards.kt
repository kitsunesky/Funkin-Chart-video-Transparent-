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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.model.CustomHudConfig
import com.example.model.IconBopStyle
import com.example.model.RatingComboAnimStyle
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCheckerSubtleA
import com.example.ui.theme.FnfCheckerSubtleB
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfLime
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import com.example.viewmodel.HealthIconSlot
import com.example.viewmodel.RatingPopupSlot
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HealthBarAndIconBopSection(
  customHud: CustomHudConfig,
  onPickIconSlot: (HealthIconSlot) -> Unit,
  onClearIconSlot: (HealthIconSlot) -> Unit,
  onUpdateHudConfig: ((CustomHudConfig) -> CustomHudConfig) -> Unit,
) {
  Text("Opponent Icons (P2 + Change Icon Alt)", style = MaterialTheme.typography.labelSmall, color = FnfMagenta)
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    HudIconSlotCard(
      title = "Opp Main",
      fileName = customHud.oppIconName,
      loaded = customHud.oppIconBitmap != null,
      accentColor = FnfMagenta,
      testTag = "load_opp_icon_button",
      onPick = { onPickIconSlot(HealthIconSlot.OPP_MAIN) },
      onClear = { onClearIconSlot(HealthIconSlot.OPP_MAIN) },
      modifier = Modifier.weight(1f),
    )
    HudIconSlotCard(
      title = "Opp Win",
      fileName = customHud.oppWinningIconName,
      loaded = customHud.oppWinningIconBitmap != null,
      accentColor = FnfLime,
      testTag = "load_opp_winning_icon_button",
      onPick = { onPickIconSlot(HealthIconSlot.OPP_WINNING) },
      onClear = { onClearIconSlot(HealthIconSlot.OPP_WINNING) },
      modifier = Modifier.weight(1f),
    )
    HudIconSlotCard(
      title = "Opp Lose",
      fileName = customHud.oppLosingIconName,
      loaded = customHud.oppLosingIconBitmap != null,
      accentColor = FnfRed,
      testTag = "load_opp_losing_icon_button",
      onPick = { onPickIconSlot(HealthIconSlot.OPP_LOSING) },
      onClear = { onClearIconSlot(HealthIconSlot.OPP_LOSING) },
      modifier = Modifier.weight(1f),
    )
    HudIconSlotCard(
      title = "Opp Alt",
      fileName = customHud.oppAltIconName,
      loaded = customHud.oppAltIconBitmap != null,
      accentColor = FnfYellow,
      testTag = "load_opp_alt_icon_button",
      onPick = { onPickIconSlot(HealthIconSlot.OPP_ALT) },
      onClear = { onClearIconSlot(HealthIconSlot.OPP_ALT) },
      modifier = Modifier.weight(1f),
    )
  }

  Text("Player Icons (BF / P1 + Change Icon Alt)", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    HudIconSlotCard(
      title = "BF Main",
      fileName = customHud.bfIconName,
      loaded = customHud.bfIconBitmap != null,
      accentColor = FnfCyan,
      testTag = "load_bf_icon_button",
      onPick = { onPickIconSlot(HealthIconSlot.BF_MAIN) },
      onClear = { onClearIconSlot(HealthIconSlot.BF_MAIN) },
      modifier = Modifier.weight(1f),
    )
    HudIconSlotCard(
      title = "BF Win",
      fileName = customHud.bfWinningIconName,
      loaded = customHud.bfWinningIconBitmap != null,
      accentColor = FnfLime,
      testTag = "load_bf_winning_icon_button",
      onPick = { onPickIconSlot(HealthIconSlot.BF_WINNING) },
      onClear = { onClearIconSlot(HealthIconSlot.BF_WINNING) },
      modifier = Modifier.weight(1f),
    )
    HudIconSlotCard(
      title = "BF Lose",
      fileName = customHud.bfLosingIconName,
      loaded = customHud.bfLosingIconBitmap != null,
      accentColor = FnfRed,
      testTag = "load_bf_losing_icon_button",
      onPick = { onPickIconSlot(HealthIconSlot.BF_LOSING) },
      onClear = { onClearIconSlot(HealthIconSlot.BF_LOSING) },
      modifier = Modifier.weight(1f),
    )
    HudIconSlotCard(
      title = "BF Alt",
      fileName = customHud.bfAltIconName,
      loaded = customHud.bfAltIconBitmap != null,
      accentColor = FnfYellow,
      testTag = "load_bf_alt_icon_button",
      onPick = { onPickIconSlot(HealthIconSlot.BF_ALT) },
      onClear = { onClearIconSlot(HealthIconSlot.BF_ALT) },
      modifier = Modifier.weight(1f),
    )
  }

  // Health Bar Length, Thickness, Icon Size & Icon Bop Editor
  Surface(
    color = FnfSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "HEALTH BAR DIMENSIONS & ICON BOP EDITOR",
        style = MaterialTheme.typography.titleSmall,
        color = FnfCyan,
      )

      HudFloatSlider(
        label = "Health Bar Length",
        value = customHud.healthBarLengthScale,
        range = 0.35f..1.80f,
        display = "${(customHud.healthBarLengthScale * 100).roundToInt()}%",
        testTag = "health_bar_length_slider",
        onValueChange = { next -> onUpdateHudConfig { it.copy(healthBarLengthScale = next) } },
      )
      HudFloatSlider(
        label = "Health Bar Height",
        value = customHud.healthBarHeightScale,
        range = 0.50f..2.00f,
        display = "${(customHud.healthBarHeightScale * 100).roundToInt()}%",
        testTag = "health_bar_height_slider",
        onValueChange = { next -> onUpdateHudConfig { it.copy(healthBarHeightScale = next) } },
      )
      HudFloatSlider(
        label = "Icon Size Scale",
        value = customHud.iconSizeScale,
        range = 0.50f..2.20f,
        display = String.format(Locale.US, "%.2fx", customHud.iconSizeScale),
        testTag = "icon_size_slider",
        onValueChange = { next -> onUpdateHudConfig { it.copy(iconSizeScale = next) } },
      )
      HudFloatSlider(
        label = "Icon Bop Strength",
        value = customHud.iconBopStrength,
        range = 0.0f..0.70f,
        display = "${(customHud.iconBopStrength * 100).roundToInt()}%",
        testTag = "icon_bop_strength_slider",
        onValueChange = { next -> onUpdateHudConfig { it.copy(iconBopStrength = next) } },
      )
      HudFloatSlider(
        label = "Icon Bop Tilt Angle",
        value = customHud.iconBopTiltDeg,
        range = 0.0f..30.0f,
        display = "${customHud.iconBopTiltDeg.roundToInt()} deg",
        testTag = "icon_bop_tilt_slider",
        onValueChange = { next -> onUpdateHudConfig { it.copy(iconBopTiltDeg = next) } },
      )

      Text("Bop Interval (Every N Beats)", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(1, 2, 4).forEach { beats ->
          FilterChip(
            selected = customHud.iconBopBeats == beats,
            onClick = { onUpdateHudConfig { it.copy(iconBopBeats = beats) } },
            label = { Text("Every $beats Beat${if (beats > 1) "s" else ""}", style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfMagenta,
              selectedLabelColor = FnfTextPrimary,
            ),
            modifier = Modifier.testTag("icon_bop_beats_$beats"),
          )
        }
      }

      Text("Icon Bop Curve Style", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        IconBopStyle.entries.forEach { style ->
          FilterChip(
            selected = customHud.iconBopStyle == style,
            onClick = { onUpdateHudConfig { it.copy(iconBopStyle = style) } },
            label = { Text(style.label, style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfCyan,
              selectedLabelColor = FnfBackground,
            ),
            modifier = Modifier.testTag("icon_bop_style_${style.name.lowercase()}"),
          )
        }
      }
    }
  }
}

@Composable
fun CustomRatingAndScoreDigitsSection(
  customHud: CustomHudConfig,
  onPickRatingSlot: (RatingPopupSlot) -> Unit,
  onClearRatingSlot: (RatingPopupSlot) -> Unit,
  onPickScoreDigit: (Int) -> Unit,
  onClearScoreDigit: (Int) -> Unit,
  onPickRatingPng: () -> Unit,
  onPickRatingXml: () -> Unit,
  onToggleRatingPopupEnabled: (Boolean) -> Unit,
  onClearRatingPopup: () -> Unit,
  onUpdateHudConfig: ((CustomHudConfig) -> CustomHudConfig) -> Unit,
) {
  val ratingPopup = customHud.customRatingPopup

  Text(
    text = "RATING & COMBO MOVEMENT ANIMATION",
    style = MaterialTheme.typography.titleSmall,
    color = FnfCyan,
  )
  Row(
    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    RatingComboAnimStyle.entries.forEach { animStyle ->
      FilterChip(
        selected = customHud.ratingComboAnim == animStyle,
        onClick = { onUpdateHudConfig { it.copy(ratingComboAnim = animStyle) } },
        label = { Text(animStyle.label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
          selectedContainerColor = FnfMagenta,
          selectedLabelColor = FnfTextPrimary,
        ),
        modifier = Modifier.testTag("rating_anim_${animStyle.name.lowercase()}"),
      )
    }
  }

  Text(
    text = "CUSTOM RATING POPUPS (INDIVIDUAL PNGs + OPTIONAL XML)",
    style = MaterialTheme.typography.titleSmall,
    color = FnfYellow,
  )
  Text(
    text = "Upload an individual PNG for every judgement (Sick, Good, Bad, Shit, and Miss), or load a Sparrow spritesheet + XML.",
    style = MaterialTheme.typography.bodySmall,
    color = FnfTextMuted,
  )

  // Individual PNG slots per Rating (Sick, Good, Bad, Shit, Miss)
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    RatingSlotButton(
      slot = RatingPopupSlot.SICK,
      fileName = ratingPopup.sickPngName,
      loaded = ratingPopup.sickPngBitmap != null,
      accent = FnfCyan,
      onPick = { onPickRatingSlot(RatingPopupSlot.SICK) },
      onClear = { onClearRatingSlot(RatingPopupSlot.SICK) },
      modifier = Modifier.weight(1f),
    )
    RatingSlotButton(
      slot = RatingPopupSlot.GOOD,
      fileName = ratingPopup.goodPngName,
      loaded = ratingPopup.goodPngBitmap != null,
      accent = FnfLime,
      onPick = { onPickRatingSlot(RatingPopupSlot.GOOD) },
      onClear = { onClearRatingSlot(RatingPopupSlot.GOOD) },
      modifier = Modifier.weight(1f),
    )
    RatingSlotButton(
      slot = RatingPopupSlot.BAD,
      fileName = ratingPopup.badPngName,
      loaded = ratingPopup.badPngBitmap != null,
      accent = FnfYellow,
      onPick = { onPickRatingSlot(RatingPopupSlot.BAD) },
      onClear = { onClearRatingSlot(RatingPopupSlot.BAD) },
      modifier = Modifier.weight(1f),
    )
  }

  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    RatingSlotButton(
      slot = RatingPopupSlot.SHIT,
      fileName = ratingPopup.shitPngName,
      loaded = ratingPopup.shitPngBitmap != null,
      accent = FnfMagenta,
      onPick = { onPickRatingSlot(RatingPopupSlot.SHIT) },
      onClear = { onClearRatingSlot(RatingPopupSlot.SHIT) },
      modifier = Modifier.weight(1f),
    )
    RatingSlotButton(
      slot = RatingPopupSlot.MISS,
      fileName = ratingPopup.missPngName,
      loaded = ratingPopup.missPngBitmap != null,
      accent = FnfRed,
      onPick = { onPickRatingSlot(RatingPopupSlot.MISS) },
      onClear = { onClearRatingSlot(RatingPopupSlot.MISS) },
      modifier = Modifier.weight(1f),
    )
  }

  // Individual Score & Combo Number PNGs (0.png .. 9.png)
  Text(
    text = "CUSTOM SCORE & COMBO NUMBER PNGs (0-9)",
    style = MaterialTheme.typography.titleSmall,
    color = FnfCyan,
  )
  Text(
    text = "Assign a PNG image for each number 0 through 9. Used for combo digits and the score counter readout.",
    style = MaterialTheme.typography.bodySmall,
    color = FnfTextMuted,
  )

  listOf(0..4, 5..9).forEach { rowDigits ->
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      rowDigits.forEach { d ->
        val loaded = ratingPopup.digitPngBitmaps[d] != null
        Surface(
          color = FnfSurfaceVariant,
          shape = RoundedCornerShape(6.dp),
          modifier = Modifier
            .weight(1f)
            .border(1.dp, if (loaded) FnfCyan else FnfBorder, RoundedCornerShape(6.dp)),
        ) {
          Column(
            modifier = Modifier.padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Button(
              onClick = { onPickScoreDigit(d) },
              colors = ButtonDefaults.buttonColors(containerColor = if (loaded) FnfCyan else FnfMagenta),
              modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("load_digit_png_$d"),
            ) {
              Text("$d", color = if (loaded) FnfBackground else FnfTextPrimary, style = MaterialTheme.typography.labelMedium)
            }
            if (loaded) {
              OutlinedButton(
                onClick = { onClearScoreDigit(d) },
                modifier = Modifier.fillMaxWidth().height(34.dp),
              ) {
                Text("Clr", style = MaterialTheme.typography.labelSmall)
              }
            }
          }
        }
      }
    }
  }

  // Optional Spritesheet + Sparrow XML Fallback
  Text("Optional Rating Spritesheet + XML", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Button(
      onClick = onPickRatingPng,
      colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
      modifier = Modifier
        .weight(1f)
        .minimumInteractiveComponentSize()
        .testTag("load_rating_png_button"),
    ) {
      Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("Sheet .png", style = MaterialTheme.typography.labelMedium)
    }

    Button(
      onClick = onPickRatingXml,
      colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
      modifier = Modifier
        .weight(1f)
        .minimumInteractiveComponentSize()
        .testTag("load_rating_xml_button"),
    ) {
      Icon(Icons.Default.Code, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("Sheet .xml", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
    }
  }

  val indPreviews = listOfNotNull(
    ratingPopup.sickPngImageBitmap,
    ratingPopup.goodPngImageBitmap,
    ratingPopup.badPngImageBitmap,
    ratingPopup.shitPngImageBitmap,
    ratingPopup.missPngImageBitmap,
  ) + (0..9).mapNotNull { ratingPopup.digitPngImageBitmaps[it] }

  if (indPreviews.isNotEmpty()) {
    Surface(
      color = FnfBackground,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfCyan, RoundedCornerShape(8.dp)),
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "LOADED PNG ASSETS (${ratingPopup.detectedIndividualRatingsCount}/5 RATINGS, ${ratingPopup.detectedIndividualDigitsCount}/10 DIGITS)",
          style = MaterialTheme.typography.labelSmall,
          color = FnfCyan,
        )
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height(54.dp),
        ) {
          drawHudChecker(size.width, size.height)
          val cellW = size.width / indPreviews.size.coerceAtLeast(1)
          val targetH = size.height * 0.78f
          indPreviews.forEachIndexed { idx, img ->
            drawThumbImage(img, cellW * (idx + 0.5f), size.height * 0.5f, cellW * 0.88f, targetH)
          }
        }
      }
    }
  }

  ToggleRow(
    title = "Use Custom Rating & Score PNGs",
    checked = ratingPopup.enabled,
    onCheckedChange = onToggleRatingPopupEnabled,
    testTag = "enable_custom_rating_switch",
  )

  if (ratingPopup.isReady || ratingPopup.bitmap != null || ratingPopup.totalFrames > 0) {
    OutlinedButton(
      onClick = onClearRatingPopup,
      modifier = Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .testTag("clear_rating_popup_button"),
    ) {
      Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
      Spacer(Modifier.width(6.dp))
      Text("Clear All Rating & Score PNGs", style = MaterialTheme.typography.labelMedium)
    }
  }
}

@Composable
private fun RatingSlotButton(
  slot: RatingPopupSlot,
  fileName: String?,
  loaded: Boolean,
  accent: Color,
  onPick: () -> Unit,
  onClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = FnfSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = modifier.border(1.dp, if (loaded) accent else FnfBorder, RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Button(
        onClick = onPick,
        colors = ButtonDefaults.buttonColors(containerColor = accent),
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("load_rating_${slot.name.lowercase()}_button"),
      ) {
        Text("${slot.label} .png", color = FnfBackground, style = MaterialTheme.typography.labelSmall, maxLines = 1)
      }
      Text(
        text = if (loaded) (fileName ?: "Loaded") else "Default",
        style = MaterialTheme.typography.labelSmall,
        color = if (loaded) FnfLime else FnfTextMuted,
        maxLines = 1,
      )
      if (loaded) {
        OutlinedButton(
          onClick = onClear,
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
        ) {
          Text("Clear", style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
private fun HudIconSlotCard(
  title: String,
  fileName: String?,
  loaded: Boolean,
  accentColor: Color,
  testTag: String,
  onPick: () -> Unit,
  onClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    color = FnfSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = modifier.border(1.dp, if (loaded) accentColor else FnfBorder, RoundedCornerShape(8.dp)),
  ) {
    Column(
      modifier = Modifier.padding(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Button(
        onClick = onPick,
        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag(testTag),
      ) {
        Icon(Icons.Default.Face, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(3.dp))
        Text(title, color = FnfBackground, style = MaterialTheme.typography.labelSmall, maxLines = 1)
      }
      Text(
        text = if (loaded) (fileName ?: "Loaded") else "Default",
        style = MaterialTheme.typography.labelSmall,
        color = if (loaded) FnfLime else FnfTextMuted,
        maxLines = 1,
      )
      if (loaded) {
        OutlinedButton(
          onClick = onClear,
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
        ) {
          Text("Clear", style = MaterialTheme.typography.labelSmall)
        }
      }
    }
  }
}

@Composable
private fun HudFloatSlider(
  label: String,
  value: Float,
  range: ClosedFloatingPointRange<Float>,
  display: String,
  testTag: String,
  onValueChange: (Float) -> Unit,
) {
  Column {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(label, style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
      Text(display, style = MaterialTheme.typography.labelSmall, color = FnfYellow)
    }
    Slider(
      value = value.coerceIn(range.start, range.endInclusive),
      onValueChange = onValueChange,
      valueRange = range,
      colors = SliderDefaults.colors(
        thumbColor = FnfCyan,
        activeTrackColor = FnfCyan,
        inactiveTrackColor = FnfBorder,
      ),
      modifier = Modifier.testTag(testTag),
    )
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHudChecker(width: Float, height: Float) {
  val tile = 14f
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

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawThumbImage(
  img: ImageBitmap,
  cx: Float,
  cy: Float,
  maxW: Float,
  maxH: Float,
) {
  val aspect = img.width.toFloat() / img.height.coerceAtLeast(1).toFloat()
  val drawH = maxH.coerceAtMost(maxW / aspect.coerceAtLeast(0.1f))
  val drawW = drawH * aspect
  drawImage(
    image = img,
    srcOffset = IntOffset.Zero,
    srcSize = IntSize(img.width, img.height),
    dstOffset = IntOffset((cx - drawW / 2f).roundToInt(), (cy - drawH / 2f).roundToInt()),
    dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
  )
}
