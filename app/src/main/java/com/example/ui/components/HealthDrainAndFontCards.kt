package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FontDownload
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CustomHudConfig
import com.example.model.HealthDrainConfig
import com.example.model.HealthDrainPreset
import com.example.model.StatsFontPreset
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfLime
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HealthDrainEditorCard(
  healthDrain: HealthDrainConfig,
  onUpdateDrain: (HealthDrainConfig) -> Unit,
) {
  Surface(
    color = FnfSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfMagenta.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "HEALTH DRAIN EDITOR",
        style = MaterialTheme.typography.titleSmall,
        color = FnfMagenta,
      )
      Text(
        text = "Customize HP gain per hit/hold, opponent drain strength, miss penalty, or disable health drain completely.",
        style = MaterialTheme.typography.bodySmall,
        color = FnfTextMuted,
      )

      ToggleRow(
        title = "Enable Health Drain System",
        checked = healthDrain.enabled,
        onCheckedChange = { checked -> onUpdateDrain(healthDrain.copy(enabled = checked)) },
        testTag = "health_drain_enabled_switch",
      )
      ToggleRow(
        title = "Opponent Drains Health on Hit",
        checked = healthDrain.opponentDrainEnabled,
        onCheckedChange = { checked -> onUpdateDrain(healthDrain.copy(opponentDrainEnabled = checked)) },
        testTag = "opp_health_drain_switch",
      )

      Text("Quick Presets", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        HealthDrainPreset.entries.forEach { preset ->
          FilterChip(
            selected = false,
            onClick = { onUpdateDrain(HealthDrainConfig.fromPreset(preset)) },
            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
              containerColor = FnfBackground,
              labelColor = FnfTextPrimary,
            ),
            modifier = Modifier.testTag("drain_preset_${preset.name.lowercase()}"),
          )
        }
      }

      DrainFloatSlider(
        label = "Starting HP",
        value = healthDrain.startingHealth,
        range = 0.10f..1.90f,
        display = "${((healthDrain.startingHealth / 2f) * 100f).roundToInt()}%",
        testTag = "drain_start_hp_slider",
        onValueChange = { v -> onUpdateDrain(healthDrain.copy(startingHealth = v)) },
      )
      DrainFloatSlider(
        label = "Player Gain / Hit",
        value = healthDrain.playerGainPerHit,
        range = 0.0f..0.25f,
        display = String.format(Locale.US, "+%.3f", healthDrain.playerGainPerHit),
        testTag = "drain_player_gain_slider",
        onValueChange = { v -> onUpdateDrain(healthDrain.copy(playerGainPerHit = v)) },
      )
      DrainFloatSlider(
        label = "Hold Gain Bonus",
        value = healthDrain.holdGainBonus,
        range = 0.0f..0.20f,
        display = String.format(Locale.US, "+%.3f", healthDrain.holdGainBonus),
        testTag = "drain_hold_gain_slider",
        onValueChange = { v -> onUpdateDrain(healthDrain.copy(holdGainBonus = v)) },
      )
      DrainFloatSlider(
        label = "Opponent Drain / Hit",
        value = healthDrain.opponentDrainPerHit,
        range = 0.0f..0.15f,
        display = String.format(Locale.US, "-%.3f", healthDrain.opponentDrainPerHit),
        testTag = "drain_opp_hit_slider",
        onValueChange = { v -> onUpdateDrain(healthDrain.copy(opponentDrainPerHit = v)) },
      )
      DrainFloatSlider(
        label = "Opponent Hold Drain",
        value = healthDrain.opponentDrainPerHold,
        range = 0.0f..0.10f,
        display = String.format(Locale.US, "-%.3f", healthDrain.opponentDrainPerHold),
        testTag = "drain_opp_hold_slider",
        onValueChange = { v -> onUpdateDrain(healthDrain.copy(opponentDrainPerHold = v)) },
      )
      DrainFloatSlider(
        label = "Opponent Drain Floor",
        value = healthDrain.opponentDrainFloor,
        range = 0.05f..1.50f,
        display = "${((healthDrain.opponentDrainFloor / 2f) * 100f).roundToInt()}% HP",
        testTag = "drain_opp_floor_slider",
        onValueChange = { v -> onUpdateDrain(healthDrain.copy(opponentDrainFloor = v)) },
      )
      DrainFloatSlider(
        label = "Miss / Hurt HP Penalty",
        value = healthDrain.missPenalty,
        range = 0.0f..0.80f,
        display = String.format(Locale.US, "-%.2f", healthDrain.missPenalty),
        testTag = "drain_miss_penalty_slider",
        onValueChange = { v -> onUpdateDrain(healthDrain.copy(missPenalty = v)) },
      )
    }
  }
}

@Composable
fun CustomStatsFontCard(
  customHud: CustomHudConfig,
  onPickStatsFont: () -> Unit,
  onClearStatsFont: () -> Unit,
  onUpdateHudConfig: ((CustomHudConfig) -> CustomHudConfig) -> Unit,
) {
  val r = (customHud.statsFontColorArgb ushr 16) and 0xFF
  val g = (customHud.statsFontColorArgb ushr 8) and 0xFF
  val b = customHud.statsFontColorArgb and 0xFF
  val canonicalHex = String.format(Locale.US, "#%02X%02X%02X", r, g, b)
  var hexText by remember(canonicalHex) { mutableStateOf(canonicalHex) }

  LaunchedEffect(canonicalHex) {
    hexText = canonicalHex
  }

  Surface(
    color = FnfSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "CUSTOM STATS FONT (SCORE, TIME BAR & RATING)",
        style = MaterialTheme.typography.titleSmall,
        color = FnfCyan,
      )
      Text(
        text = "Pick a built-in typeface or import a .ttf / .otf font file to restyle the score bar, misses, accuracy, and time bar.",
        style = MaterialTheme.typography.bodySmall,
        color = FnfTextMuted,
      )

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        StatsFontPreset.entries.forEach { preset ->
          if (preset == StatsFontPreset.CUSTOM_FILE && customHud.customTypeface == null) return@forEach
          FilterChip(
            selected = customHud.statsFontPreset == preset,
            onClick = { onUpdateHudConfig { it.copy(statsFontPreset = preset) } },
            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfCyan,
              selectedLabelColor = FnfBackground,
            ),
            modifier = Modifier.testTag("stats_font_preset_${preset.name.lowercase()}"),
          )
        }
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = onPickStatsFont,
          colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
          modifier = Modifier
            .weight(1f)
            .minimumInteractiveComponentSize()
            .testTag("load_stats_font_button"),
        ) {
          Icon(Icons.Default.FontDownload, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Load .ttf / .otf", style = MaterialTheme.typography.labelMedium)
        }

        if (customHud.customTypeface != null || customHud.statsFontPreset != StatsFontPreset.DEFAULT_MONO) {
          OutlinedButton(
            onClick = onClearStatsFont,
            modifier = Modifier
              .minimumInteractiveComponentSize()
              .testTag("reset_stats_font_button"),
          ) {
            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Reset", style = MaterialTheme.typography.labelMedium)
          }
        }
      }

      Text(
        text = "Active Font: ${customHud.statsFontName ?: customHud.statsFontPreset.label}",
        style = MaterialTheme.typography.labelSmall,
        color = if (customHud.customTypeface != null) FnfLime else FnfYellow,
      )

      DrainFloatSlider(
        label = "Stats Font Size Scale",
        value = customHud.statsFontScale,
        range = 0.65f..1.65f,
        display = String.format(Locale.US, "%.2fx", customHud.statsFontScale),
        testTag = "stats_font_scale_slider",
        onValueChange = { scale -> onUpdateHudConfig { it.copy(statsFontScale = scale) } },
      )

      val quickSwatches = listOf(
        "White" to 0xFFFFFFFF.toInt(),
        "Cyan" to 0xFF00FFFF.toInt(),
        "Gold" to 0xFFF9D423.toInt(),
        "Magenta" to 0xFFFF3CC7.toInt(),
        "Lime" to 0xFF39FF14.toInt(),
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        quickSwatches.forEach { (label, argb) ->
          FilterChip(
            selected = customHud.statsFontColorArgb == argb,
            onClick = { onUpdateHudConfig { it.copy(statsFontColorArgb = argb) } },
            leadingIcon = {
              Box(
                modifier = Modifier
                  .size(10.dp)
                  .background(Color(argb), RoundedCornerShape(2.dp)),
              )
            },
            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfCyan,
              selectedLabelColor = FnfBackground,
            ),
          )
        }
      }

      OutlinedTextField(
        value = hexText,
        onValueChange = { raw ->
          hexText = raw
          val clean = raw.trim().removePrefix("#").uppercase(Locale.US)
          if (clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' }) {
            val rgb = clean.toIntOrNull(16)
            if (rgb != null) {
              onUpdateHudConfig { it.copy(statsFontColorArgb = (0xFF shl 24) or rgb) }
            }
          }
        },
        label = { Text("Stats Text Hex Color (#RRGGBB)") },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = FnfCyan,
          unfocusedBorderColor = FnfBorder,
          focusedTextColor = FnfTextPrimary,
          unfocusedTextColor = FnfTextPrimary,
          focusedLabelColor = FnfCyan,
          unfocusedLabelColor = FnfTextMuted,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("stats_font_color_input"),
      )
    }
  }
}

@Composable
private fun DrainFloatSlider(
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
