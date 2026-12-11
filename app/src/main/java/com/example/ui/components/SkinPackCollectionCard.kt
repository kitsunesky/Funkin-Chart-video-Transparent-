package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.CustomSkinPack
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfLime
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow

@Composable
fun SkinPackCollectionCard(
  skinPacks: List<CustomSkinPack>,
  activeSkinPackId: String?,
  onSaveCurrentPack: (String) -> Unit,
  onApplyPack: (String) -> Unit,
  onDeletePack: (String) -> Unit,
) {
  var packNameInput by remember { mutableStateOf("My Custom Pack") }

  Surface(
    color = FnfSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfYellow.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Default.Collections, contentDescription = null, tint = FnfYellow, modifier = Modifier.size(18.dp))
        Text(
          text = "CUSTOM SKIN PACK COLLECTION",
          style = MaterialTheme.typography.titleSmall,
          color = FnfYellow,
        )
      }
      Text(
        text = "Bundle your active Noteskin, Note Splashes, Rating Popups, and 0-9 Digits into a reusable pack or apply a starter collection.",
        style = MaterialTheme.typography.bodySmall,
        color = FnfTextMuted,
      )

      OutlinedTextField(
        value = packNameInput,
        onValueChange = { packNameInput = it },
        label = { Text("New Skin Pack Name") },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
          focusedBorderColor = FnfYellow,
          unfocusedBorderColor = FnfBorder,
          focusedTextColor = FnfTextPrimary,
          unfocusedTextColor = FnfTextPrimary,
          focusedLabelColor = FnfYellow,
          unfocusedLabelColor = FnfTextMuted,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("skin_pack_name_input"),
      )

      Button(
        onClick = {
          onSaveCurrentPack(packNameInput.trim().ifBlank { "Custom Skin Pack" })
        },
        colors = ButtonDefaults.buttonColors(containerColor = FnfYellow),
        modifier = Modifier
          .fillMaxWidth()
          .minimumInteractiveComponentSize()
          .testTag("save_skin_pack_button"),
      ) {
        Icon(Icons.Default.Save, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Save Current Assets as Skin Pack", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
      }

      skinPacks.forEach { pack ->
        val isActive = pack.id == activeSkinPackId
        Surface(
          color = FnfBackground,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, if (isActive) FnfCyan else FnfBorder, RoundedCornerShape(8.dp))
            .testTag("skin_pack_item_${pack.id}"),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = pack.name,
                  style = MaterialTheme.typography.labelLarge,
                  color = if (isActive) FnfCyan else FnfTextPrimary,
                )
                Text(
                  text = "${pack.noteskinPreset.label} | ${pack.updatedAtLabel}",
                  style = MaterialTheme.typography.labelSmall,
                  color = FnfTextMuted,
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                  onClick = { onApplyPack(pack.id) },
                  modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("apply_skin_pack_${pack.id}"),
                ) {
                  if (isActive) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = FnfLime, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                  }
                  Text(if (isActive) "Applied" else "Apply", style = MaterialTheme.typography.labelSmall)
                }
                if (!pack.isBuiltIn) {
                  IconButton(
                    onClick = { onDeletePack(pack.id) },
                    modifier = Modifier
                      .minimumInteractiveComponentSize()
                      .testTag("delete_skin_pack_${pack.id}"),
                  ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Skin Pack", tint = FnfRed)
                  }
                }
              }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              if (pack.includesNoteskin) PackTagBadge("NOTESKIN", FnfMagenta)
              if (pack.includesSplash) PackTagBadge("SPLASH", FnfYellow)
              if (pack.includesRatingPopup) PackTagBadge("RATING", FnfCyan)
              if (pack.includesDigits) PackTagBadge("0-9 DIGITS", FnfLime)
            }
            if (pack.assetSummary.isNotBlank()) {
              Text(pack.assetSummary, style = MaterialTheme.typography.bodySmall, color = FnfTextMuted)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PackTagBadge(label: String, accent: androidx.compose.ui.graphics.Color) {
  Text(
    text = label,
    style = MaterialTheme.typography.labelSmall,
    color = accent,
    modifier = Modifier
      .background(accent.copy(alpha = 0.14f), RoundedCornerShape(4.dp))
      .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
      .padding(horizontal = 6.dp, vertical = 2.dp),
  )
}
