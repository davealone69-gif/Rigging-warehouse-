package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LocalLlmConfig
import com.example.data.LocalLlmPresets
import com.example.ui.theme.RigAmber
import com.example.ui.theme.RigCoral
import com.example.ui.theme.RigCyan
import com.example.ui.theme.RigMint
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid

@Composable
fun LocalLlmSettingsCard(
    savedConfig: LocalLlmConfig,
    isTesting: Boolean,
    testStatus: String?,
    testSuccess: Boolean?,
    modelsReady: Boolean?,
    discoveredModels: List<String>,
    onSave: (LocalLlmConfig) -> Unit,
    onTest: (LocalLlmConfig) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(savedConfig.baseUrl.isNotBlank() || savedConfig.enabled) }
    var draftEnabled by remember(savedConfig) { mutableStateOf(savedConfig.enabled) }
    var draftUrl by remember(savedConfig) { mutableStateOf(savedConfig.baseUrl) }
    var draftModel by remember(savedConfig) { mutableStateOf(savedConfig.modelName) }
    var draftVisionModel by remember(savedConfig) { mutableStateOf(savedConfig.visionModelName) }
    var draftApiKey by remember(savedConfig) { mutableStateOf(savedConfig.apiKey) }
    var draftInjectKb by remember(savedConfig) { mutableStateOf(savedConfig.includeKnowledgeContext) }
    var showApiKey by remember { mutableStateOf(false) }

    LaunchedEffect(testSuccess) {
        if (testSuccess == false) expanded = true
    }

    val currentDraft = LocalLlmConfig(
        enabled = draftEnabled,
        baseUrl = draftUrl,
        modelName = draftModel,
        visionModelName = draftVisionModel,
        apiKey = draftApiKey,
        includeKnowledgeContext = draftInjectKb
    )
    // "ACTIVE" only described a saved toggle, not a live connection. Never label
    // an endpoint connected until a real /models request has succeeded.
    val badgeColor = when {
        isTesting -> RigCyan
        savedConfig.baseUrl.isNotBlank() && testSuccess == true && modelsReady == false -> RigAmber
        savedConfig.baseUrl.isNotBlank() && testSuccess == true && savedConfig.enabled -> RigMint
        savedConfig.baseUrl.isNotBlank() && testSuccess == true -> RigCyan
        savedConfig.baseUrl.isNotBlank() && testSuccess == false -> RigCoral
        else -> RigAmber
    }
    val badgeText = when {
        isTesting -> "CHECKING"
        savedConfig.baseUrl.isNotBlank() && testSuccess == true && modelsReady == false -> "MODEL MISSING"
        savedConfig.baseUrl.isNotBlank() && testSuccess == true && savedConfig.enabled -> "CONNECTED"
        savedConfig.baseUrl.isNotBlank() && testSuccess == true -> "CONNECTED · DISABLED"
        savedConfig.baseUrl.isNotBlank() && testSuccess == false -> "OFFLINE"
        savedConfig.isReadyForChat() -> "NOT CHECKED"
        savedConfig.baseUrl.isNotBlank() -> "STANDBY"
        else -> "ADD LATER"
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.42f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.Dns,
                    contentDescription = null,
                    tint = badgeColor,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.label_local_llm_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.label_local_llm_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = badgeColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("local_llm_expand_button")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse Local LLM settings" else "Expand Local LLM settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Use Local AI for all rigging and chat",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (draftEnabled) {
                                    "Routes rig conversion, head cloning, armory extraction and chat to your local server. No cloud fallback."
                                } else {
                                    "All AI tasks require this local server. No cloud AI fallback is available."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = draftEnabled,
                            onCheckedChange = { draftEnabled = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = StudioVoid,
                                checkedTrackColor = RigMint
                            ),
                            modifier = Modifier.testTag("local_llm_enable_switch")
                        )
                    }

                    // Server quick-fill presets
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(LocalLlmPresets.all, key = { it.id }) { preset ->
                            Surface(
                                onClick = {
                                    draftUrl = preset.defaultUrl
                                    if (draftModel.isBlank()) draftModel = preset.exampleModel
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = StudioSurface,
                                border = BorderStroke(1.dp, StudioOutline),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("local_llm_preset_${preset.id}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RigCyan
                                    )
                                }
                            }
                        }
                    }

                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RigCyan,
                        unfocusedBorderColor = StudioOutline,
                        focusedContainerColor = StudioSurface,
                        unfocusedContainerColor = StudioSurface
                    )

                    OutlinedTextField(
                        value = draftUrl,
                        onValueChange = { draftUrl = it },
                        label = { Text("Server URL (OpenAI /v1)") },
                        placeholder = { Text("http://192.168.1.50:11434/v1") },
                        supportingText = {
                            Text("HTTP allowed for local LAN/localhost; HTTPS required for public hosts.")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("local_llm_url_input")
                    )

                    OutlinedTextField(
                        value = draftModel,
                        onValueChange = { draftModel = it },
                        label = { Text("Model name") },
                        placeholder = { Text("llama3.2, qwen2.5:14b, etc.") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("local_llm_model_input")
                    )

                    OutlinedTextField(
                        value = draftVisionModel,
                        onValueChange = { draftVisionModel = it },
                        label = { Text("Vision model name") },
                        placeholder = { Text("qwen2.5vl:3b or llava:7b") },
                        supportingText = {
                            Text("Image-to-rig, head cloning and armory extraction require a vision-capable model. Leave blank to reuse the text model.")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("local_llm_vision_model_input")
                    )

                    if (discoveredModels.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(discoveredModels, key = { it }) { modelId ->
                                val selected = draftModel.trim() == modelId
                                Surface(
                                    onClick = { draftModel = modelId },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) RigMint.copy(alpha = 0.2f) else StudioSurface,
                                    border = BorderStroke(1.dp, if (selected) RigMint else StudioOutline),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = modelId,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) RigMint else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = draftApiKey,
                        onValueChange = { draftApiKey = it },
                        label = { Text("Optional API key (leave blank for Ollama)") },
                        singleLine = true,
                        visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(
                                onClick = { showApiKey = !showApiKey },
                                modifier = Modifier.testTag("local_llm_toggle_key_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showApiKey) "Hide API key" else "Show API key",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("local_llm_apikey_input")
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Inject active Knowledge DB rules as context",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = draftInjectKb,
                            onCheckedChange = { draftInjectKb = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = StudioVoid,
                                checkedTrackColor = RigCyan
                            ),
                            modifier = Modifier.testTag("local_llm_inject_kb_switch")
                        )
                    }

                    if (!testStatus.isNullOrBlank()) {
                        val statusColor = when (testSuccess) {
                            true -> RigMint
                            false -> RigCoral
                            null -> RigCyan
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = statusColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, statusColor.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (testSuccess == false) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = testStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { onTest(currentDraft) },
                            enabled = !isTesting && draftUrl.isNotBlank(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("local_llm_test_button")
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = RigCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Testing…", color = RigCyan)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.WifiFind,
                                    contentDescription = null,
                                    tint = RigCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.action_test_connection),
                                    color = RigCyan,
                                    maxLines = 1
                                )
                            }
                        }
                        Button(
                            onClick = { onSave(currentDraft) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RigMint,
                                contentColor = StudioVoid
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("local_llm_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_save_llm),
                                maxLines = 1
                            )
                        }
                    }

                    if (savedConfig.baseUrl.isNotBlank() || draftUrl.isNotBlank()) {
                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(
                                onClick = {
                                    draftEnabled = false
                                    draftUrl = ""
                                    draftModel = ""
                                    draftApiKey = ""
                                    draftInjectKb = true
                                    onClear()
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("local_llm_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = RigCoral,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.action_clear_llm),
                                    color = RigCoral
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
