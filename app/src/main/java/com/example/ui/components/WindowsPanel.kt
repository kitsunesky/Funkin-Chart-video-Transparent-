package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenWith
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
import com.example.model.FnfEventPreset
import com.example.model.WallpaperFitMode
import com.example.model.WallpaperPreset
import com.example.model.WindowConfig
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfLime
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import java.util.Locale
import kotlin.math.roundToInt

private data class WinColorSwatch(val label: String, val argb: Int)

private val WIN_ACCENT_SWATCHES = listOf(
  WinColorSwatch("Cyan", 0xFF00E5FF.toInt()),
  WinColorSwatch("Magenta", 0xFFFF2A85.toInt()),
  WinColorSwatch("Lime", 0xFF12FA05.toInt()),
  WinColorSwatch("Gold", 0xFFFFD84A.toInt()),
  WinColorSwatch("White", 0xFFFFFFFF.toInt()),
)

private val WIN_BG_SWATCHES = listOf(
  WinColorSwatch("Obsidian", 0xFF10121E.toInt()),
  WinColorSwatch("Slate", 0xFF1E2438.toInt()),
  WinColorSwatch("Pure Black", 0xFF05060A.toInt()),
  WinColorSwatch("Wine", 0xFF281020.toInt()),
)

@Composable
fun WindowsPanel(
  windowConfig: WindowConfig,
  currentStep: Int,
  onUpdateWindow: ((WindowConfig) -> WindowConfig) -> Unit,
  onPickWallpaperImage: () -> Unit,
  onClearWallpaperImage: () -> Unit,
  onResetWindow: () -> Unit,
  onAddWindowEventPreset: (FnfEventPreset) -> Unit,
  modifier: Modifier = Modifier,
) {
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
        text = "WINDOWS & WALLPAPER STAGE",
        style = MaterialTheme.typography.titleSmall,
        color = FnfCyan,
      )
      OutlinedButton(
        onClick = onResetWindow,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("reset_window_button"),
      ) {
        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Reset", style = MaterialTheme.typography.labelSmall)
      }
    }

    ToggleRow(
      title = "Enable Floating Stage Window",
      checked = windowConfig.enabled,
      onCheckedChange = { checked -> onUpdateWindow { it.copy(enabled = checked) } },
      testTag = "enable_floating_window_switch",
    )

    // Quick Song Window Events at playhead
    Surface(
      color = FnfSurfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfMagenta.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = "WINDOW MOVEMENT EVENTS (AT STEP $currentStep)",
          style = MaterialTheme.typography.labelSmall,
          color = FnfMagenta,
        )
        Text(
          text = "Insert Move Window or Resize Window song events at the playhead, or use the Mods tab for Modchart Windows.",
          style = MaterialTheme.typography.bodySmall,
          color = FnfTextMuted,
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = { onAddWindowEventPreset(FnfEventPreset.WINDOW_MOVE) },
            colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("insert_move_window_event_button"),
          ) {
            Icon(Icons.Default.OpenWith, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("+ Move Window", style = MaterialTheme.typography.labelSmall)
          }
          Button(
            onClick = { onAddWindowEventPreset(FnfEventPreset.WINDOW_RESIZE) },
            colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("insert_resize_window_event_button"),
          ) {
            Icon(Icons.Default.AspectRatio, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("+ Resize Window", color = FnfBackground, style = MaterialTheme.typography.labelSmall)
          }
        }
      }
    }

    // Window Frame Settings
    Surface(
      color = FnfSurfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("WINDOW FRAME & TRANSFORM", style = MaterialTheme.typography.labelSmall, color = FnfCyan)

        OutlinedTextField(
          value = windowConfig.title,
          onValueChange = { next -> onUpdateWindow { it.copy(title = next) } },
          label = { Text("Window Title") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FnfCyan,
            unfocusedBorderColor = FnfBorder,
            focusedTextColor = FnfTextPrimary,
            unfocusedTextColor = FnfTextPrimary,
          ),
          modifier = Modifier.fillMaxWidth().testTag("window_title_input"),
        )

        ToggleRow(
          title = "Show Title Bar",
          checked = windowConfig.showTitleBar,
          onCheckedChange = { v -> onUpdateWindow { it.copy(showTitleBar = v) } },
          testTag = "window_titlebar_switch",
        )
        ToggleRow(
          title = "Show Window Border",
          checked = windowConfig.showBorder,
          onCheckedChange = { v -> onUpdateWindow { it.copy(showBorder = v) } },
          testTag = "window_border_switch",
        )

        Text("Accent Color", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          WIN_ACCENT_SWATCHES.forEach { sw ->
            FilterChip(
              selected = windowConfig.accentColorArgb == sw.argb,
              onClick = { onUpdateWindow { it.copy(accentColorArgb = sw.argb) } },
              leadingIcon = {
                Box(modifier = Modifier.size(10.dp).background(Color(sw.argb), RoundedCornerShape(2.dp)))
              },
              label = { Text(sw.label, style = MaterialTheme.typography.labelSmall) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = FnfCyan,
                selectedLabelColor = FnfBackground,
              ),
            )
          }
        }

        Text("Window Backdrop Color", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          WIN_BG_SWATCHES.forEach { sw ->
            FilterChip(
              selected = windowConfig.bgColorArgb == sw.argb,
              onClick = { onUpdateWindow { it.copy(bgColorArgb = sw.argb) } },
              leadingIcon = {
                Box(modifier = Modifier.size(10.dp).background(Color(sw.argb), RoundedCornerShape(2.dp)))
              },
              label = { Text(sw.label, style = MaterialTheme.typography.labelSmall) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = FnfMagenta,
                selectedLabelColor = FnfTextPrimary,
              ),
            )
          }
        }

        WinSlider(
          label = "Window Backdrop Alpha",
          value = windowConfig.bgAlpha,
          range = 0f..1f,
          display = "${(windowConfig.bgAlpha * 100).roundToInt()}%",
          testTag = "window_bg_alpha_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(bgAlpha = v) } },
        )
        WinSlider(
          label = "Base Position X",
          value = windowConfig.baseX,
          range = -640f..640f,
          display = "${windowConfig.baseX.roundToInt()} px",
          testTag = "window_base_x_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(baseX = v) } },
        )
        WinSlider(
          label = "Base Position Y",
          value = windowConfig.baseY,
          range = -360f..360f,
          display = "${windowConfig.baseY.roundToInt()} px",
          testTag = "window_base_y_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(baseY = v) } },
        )
        WinSlider(
          label = "Window Width Scale",
          value = windowConfig.baseWidthScale,
          range = 0.25f..1.4f,
          display = String.format(Locale.US, "%.2fx", windowConfig.baseWidthScale),
          testTag = "window_width_scale_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(baseWidthScale = v) } },
        )
        WinSlider(
          label = "Window Height Scale",
          value = windowConfig.baseHeightScale,
          range = 0.25f..1.4f,
          display = String.format(Locale.US, "%.2fx", windowConfig.baseHeightScale),
          testTag = "window_height_scale_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(baseHeightScale = v) } },
        )
        WinSlider(
          label = "Corner Radius",
          value = windowConfig.cornerRadiusDp,
          range = 0f..48f,
          display = "${windowConfig.cornerRadiusDp.roundToInt()} dp",
          testTag = "window_corner_radius_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(cornerRadiusDp = v) } },
        )
        WinSlider(
          label = "Base Tilt Angle",
          value = windowConfig.angleDeg,
          range = -45f..45f,
          display = "${windowConfig.angleDeg.roundToInt()} deg",
          testTag = "window_angle_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(angleDeg = v) } },
        )
        WinSlider(
          label = "Window Opacity",
          value = windowConfig.alpha,
          range = 0.1f..1f,
          display = "${(windowConfig.alpha * 100).roundToInt()}%",
          testTag = "window_alpha_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(alpha = v) } },
        )
      }
    }

    // Wallpaper Behind Windows Card
    Surface(
      color = FnfSurfaceVariant,
      shape = RoundedCornerShape(8.dp),
      modifier = Modifier
        .fillMaxWidth()
        .border(1.dp, FnfYellow.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
    ) {
      Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("WALLPAPER BEHIND WINDOWS", style = MaterialTheme.typography.labelSmall, color = FnfYellow)
        Text(
          text = "Displayed behind the floating window stage and included in exported videos when Window Mode is enabled.",
          style = MaterialTheme.typography.bodySmall,
          color = FnfTextMuted,
        )

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          WallpaperPreset.entries.forEach { preset ->
            FilterChip(
              selected = windowConfig.wallpaperPreset == preset && windowConfig.wallpaperBitmap == null,
              onClick = { onUpdateWindow { it.copy(wallpaperPreset = preset) } },
              label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
              colors = FilterChipDefaults.filterChipColors(
                selectedContainerColor = FnfYellow,
                selectedLabelColor = FnfBackground,
              ),
              modifier = Modifier.testTag("wallpaper_preset_${preset.name.lowercase()}"),
            )
          }
        }

        if (windowConfig.wallpaperPreset == WallpaperPreset.SOLID_CUSTOM && windowConfig.wallpaperBitmap == null) {
          WallpaperCustomColorRow(
            argb = windowConfig.wallpaperCustomColorArgb,
            onColorChange = { next -> onUpdateWindow { it.copy(wallpaperCustomColorArgb = next) } },
          )
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(
            onClick = onPickWallpaperImage,
            colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("pick_wallpaper_image_button"),
          ) {
            Icon(Icons.Default.Image, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              text = windowConfig.wallpaperImageName ?: "Pick Wallpaper Image",
              color = FnfBackground,
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
            )
          }
          if (windowConfig.wallpaperBitmap != null) {
            OutlinedButton(
              onClick = onClearWallpaperImage,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("clear_wallpaper_image_button"),
            ) {
              Text("Clear", style = MaterialTheme.typography.labelSmall)
            }
          }
        }

        if (windowConfig.wallpaperBitmap != null) {
          Text(
            text = "Active Wallpaper: ${windowConfig.wallpaperImageName ?: "Custom Image"}",
            style = MaterialTheme.typography.labelSmall,
            color = FnfLime,
          )
          Text("Wallpaper Image Fit Mode", style = MaterialTheme.typography.labelSmall, color = FnfTextMuted)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WallpaperFitMode.entries.forEach { fit ->
              FilterChip(
                selected = windowConfig.wallpaperFitMode == fit,
                onClick = { onUpdateWindow { it.copy(wallpaperFitMode = fit) } },
                label = { Text(fit.label, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                  selectedContainerColor = FnfCyan,
                  selectedLabelColor = FnfBackground,
                ),
                modifier = Modifier.testTag("wallpaper_fit_${fit.name.lowercase()}"),
              )
            }
          }
        }

        WinSlider(
          label = "Wallpaper Dim Scrim",
          value = windowConfig.wallpaperDim,
          range = 0f..0.90f,
          display = "${(windowConfig.wallpaperDim * 100).roundToInt()}%",
          testTag = "wallpaper_dim_slider",
          onValueChange = { v -> onUpdateWindow { it.copy(wallpaperDim = v) } },
        )
      }
    }
  }
}

@Composable
private fun WallpaperCustomColorRow(
  argb: Int,
  onColorChange: (Int) -> Unit,
) {
  val hex = String.format(Locale.US, "#%06X", argb and 0xFFFFFF)
  var text by remember(argb) { mutableStateOf(hex) }
  LaunchedEffect(hex) { text = hex }

  OutlinedTextField(
    value = text,
    onValueChange = { raw ->
      text = raw
      val clean = raw.trim().removePrefix("#").uppercase(Locale.US)
      if (clean.length == 6 && clean.all { it in '0'..'9' || it in 'A'..'F' }) {
        clean.toIntOrNull(16)?.let { rgb -> onColorChange((0xFF shl 24) or rgb) }
      }
    },
    label = { Text("Wallpaper Color Hex (#RRGGBB)") },
    singleLine = true,
    leadingIcon = {
      Box(
        modifier = Modifier
          .size(18.dp)
          .background(Color(argb), RoundedCornerShape(4.dp))
          .border(1.dp, FnfTextPrimary, RoundedCornerShape(4.dp)),
      )
    },
    colors = OutlinedTextFieldDefaults.colors(
      focusedBorderColor = FnfYellow,
      unfocusedBorderColor = FnfBorder,
      focusedTextColor = FnfTextPrimary,
      unfocusedTextColor = FnfTextPrimary,
    ),
    modifier = Modifier.fillMaxWidth().testTag("wallpaper_custom_hex_input"),
  )
}

@Composable
private fun WinSlider(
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
      modifier = Modifier.testTag(testTag),
    )
  }
}
