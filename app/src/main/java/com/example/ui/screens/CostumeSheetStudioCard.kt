package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CostumeLayoutMode
import com.example.data.CostumeSheetPresets
import com.example.data.CostumeStylePreset
import com.example.ui.theme.RigAmber
import com.example.ui.theme.RigCyan
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface

@Composable
fun CostumeSheetStudioCard(
    selectedStyle: CostumeStylePreset,
    selectedLayout: CostumeLayoutMode,
    enabled: Boolean,
    onSelectStyle: (CostumeStylePreset) -> Unit,
    onSelectLayout: (CostumeLayoutMode) -> Unit,
    onCopyPrompt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val builtPrompt = CostumeSheetPresets.buildCalloutPrompt(selectedStyle, selectedLayout)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(1.dp, RigAmber.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.Checkroom,
                        contentDescription = null,
                        tint = RigAmber,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.label_costume_sheet_studio),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = RigAmber.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = selectedStyle.category.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = RigAmber,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Layout selector (Ghost Mannequin / Flat-Lay / Concept Callout)
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                CostumeLayoutMode.entries.forEach { layout ->
                    val active = selectedLayout == layout
                    Surface(
                        onClick = { if (enabled) onSelectLayout(layout) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) RigCyan.copy(alpha = 0.18f) else StudioSurface,
                        border = BorderStroke(1.dp, if (active) RigCyan else StudioOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("costume_layout_${layout.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = layout.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Aesthetic style chips
            LazyRow(
                contentPadding = PaddingValues(horizontal = 0.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(CostumeSheetPresets.styles, key = { it.id }) { style ->
                    val active = selectedStyle.id == style.id
                    Surface(
                        onClick = { if (enabled) onSelectStyle(style) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) RigAmber.copy(alpha = 0.18f) else StudioSurface,
                        border = BorderStroke(1.dp, if (active) RigAmber else StudioOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("costume_style_${style.id}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = style.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) RigAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Live generated callout prompt preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioSurface, RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(
                    text = builtPrompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = onCopyPrompt,
                enabled = enabled,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("copy_costume_prompt_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = RigCyan,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.action_copy_prompt),
                    color = RigCyan,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
