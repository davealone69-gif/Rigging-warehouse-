package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.SolvedRigPose
import com.example.model.FacialExpression
import com.example.model.HeadChatMessage
import com.example.model.RenderMode
import com.example.ui.theme.RigAmber
import com.example.ui.theme.RigCoral
import com.example.ui.theme.RigCyan
import com.example.ui.theme.RigMint
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.ui.viewport.Viewport3DCanvas
import com.example.viewmodel.RigStudioScreenState

@Composable
fun CloseUpChatScreen(
    state: RigStudioScreenState,
    solvedPose: SolvedRigPose?,
    onOrbitChange: (yawDelta: Float, pitchDelta: Float, zoomFactor: Float) -> Unit,
    onResetCamera: () -> Unit,
    onSelectJoint: (String) -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleVoice: () -> Unit,
    onSetExpression: (FacialExpression) -> Unit,
    onSendMessage: (String) -> Unit,
    onCloneHeadFromStudio: () -> Unit,
    onBeastMorphChange: (Float) -> Unit,
    onFangExtensionChange: (Float) -> Unit,
    onLoadElenith: () -> Unit,
    onOpenAiSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val model = state.currentModel
    val isHeadClone = model != null && (model.category.contains("head", ignoreCase = true) || model.joints.size >= 58)

    if (model == null || solvedPose == null || !isHeadClone) {
        CloseUpChatEmptyState(
            hasExistingBodyModel = model != null,
            onCloneHeadFromStudio = onCloneHeadFromStudio,
            onLoadElenith = onLoadElenith,
            modifier = modifier
        )
        return
    }

    var draftMessage by remember { mutableStateOf("") }
    var showBeastPanel by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    LaunchedEffect(state.chatMessages.size, state.isChatSending) {
        if (state.chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.chatMessages.lastIndex)
        }
    }

    val closeUpCam = remember(state.chatCamera) { state.chatCamera }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid)
    ) {
        // Upper live 3D close-up head viewport
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.52f)
        ) {
            Viewport3DCanvas(
                model = model,
                solvedPose = solvedPose,
                renderMode = RenderMode.SHADED,
                selectedJointId = state.selectedJointId,
                showSkeletonOverlay = state.showChatRigOverlay,
                showGrid = false,
                cameraState = closeUpCam,
                onOrbitChange = onOrbitChange,
                onDoubleTapReset = onResetCamera,
                onSelectJoint = onSelectJoint,
                isCloseUpPortrait = true,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("closeup_chat_viewport")
            )

            // Top overlay: Cloned Head badge + Rig, Beast & TTS toggles
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                val usingLocalLlm = state.localLlmConfig.isReadyForChat()
                Surface(
                    onClick = onOpenAiSettings,
                    shape = RoundedCornerShape(12.dp),
                    color = StudioVoid.copy(alpha = 0.82f),
                    border = BorderStroke(
                        1.dp,
                        when {
                            state.beastMorph > 0.05f -> RigCoral.copy(alpha = 0.65f)
                            usingLocalLlm -> RigMint.copy(alpha = 0.6f)
                            else -> StudioOutline
                        }
                    ),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(min = 48.dp)
                        .testTag("chat_ai_engine_chip")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(
                            text = model.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                if (state.beastMorph > 0.05f) {
                                    append("${model.joints.size} rigs • Beast ${(state.beastMorph * 100).toInt()}%")
                                } else {
                                    append("${model.joints.size} rigs • ${if (state.isSpeaking) "Speaking" else state.activeExpression.label}")
                                }
                                append(if (usingLocalLlm) " • Local LLM" else " • Tap to add LLM")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                state.beastMorph > 0.05f -> RigCoral
                                usingLocalLlm -> RigMint
                                state.isSpeaking -> RigMint
                                else -> RigCyan
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioVoid.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, StudioOutline)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { showBeastPanel = !showBeastPanel },
                            modifier = Modifier.testTag("chat_toggle_beast_panel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Toggle vampire beast transformation controls",
                                tint = if (showBeastPanel || state.beastMorph > 0.05f) RigCoral else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onToggleSkeleton,
                            modifier = Modifier.testTag("chat_toggle_rig_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = "Toggle facial rig overlay",
                                tint = if (state.showChatRigOverlay) RigAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onToggleVoice,
                            modifier = Modifier.testTag("chat_toggle_voice_button")
                        ) {
                            Icon(
                                imageVector = if (state.chatVoiceEnabled) {
                                    Icons.AutoMirrored.Rounded.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Rounded.VolumeOff
                                },
                                contentDescription = if (state.chatVoiceEnabled) "Mute voice speech" else "Enable voice speech",
                                tint = if (state.chatVoiceEnabled) RigMint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Bottom overlay: optional Vampire/Beast continuous transform drawer + expression chips
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                AnimatedVisibility(
                    visible = showBeastPanel,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioVoid.copy(alpha = 0.92f),
                        border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = solvedPose.vampireTransform?.stageLabel ?: "Normal Vampire Form",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = RigCoral,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${(state.beastMorph * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Slider(
                                value = state.beastMorph,
                                onValueChange = onBeastMorphChange,
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(
                                    thumbColor = RigCoral,
                                    activeTrackColor = RigCoral,
                                    inactiveTrackColor = StudioCard
                                ),
                                modifier = Modifier.testTag("beast_morph_slider")
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                listOf(0, 25, 50, 75, 100).forEach { pct ->
                                    val target = pct / 100f
                                    val active = kotlin.math.abs(state.beastMorph - target) < 0.06f
                                    Surface(
                                        onClick = { onBeastMorphChange(target) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (active) RigCoral.copy(alpha = 0.24f) else StudioCard,
                                        border = BorderStroke(1.dp, if (active) RigCoral else StudioOutline),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("beast_stage_$pct")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "$pct%",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (active) RigCoral else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Fangs",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RigCyan
                                )
                                Slider(
                                    value = state.fangExtension,
                                    onValueChange = onFangExtensionChange,
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = RigCyan,
                                        activeTrackColor = RigCyan,
                                        inactiveTrackColor = StudioCard
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("fang_extension_slider")
                                )
                                Text(
                                    text = "${(state.fangExtension * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Expression test chips along bottom edge of close-up camera
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                items(FacialExpression.entries, key = { it.name }) { expr ->
                    val active = state.activeExpression == expr
                    Surface(
                        onClick = { onSetExpression(expr) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) RigAmber.copy(alpha = 0.2f) else StudioVoid.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, if (active) RigAmber else StudioOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("chat_expr_${expr.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = expr.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) RigAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            }
        }

        // Lower real-time chat stream & composer
        Surface(
            color = StudioSurface,
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.48f)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (state.chatMessages.isEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Text(
                            text = "Start a close-up conversation with ${model.title}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val starters = listOf(
                                "Say hello and smile!",
                                "Show me a surprised look",
                                "What do you think of your rig?"
                            )
                            items(starters) { prompt ->
                                Surface(
                                    onClick = { onSendMessage(prompt) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = StudioCard,
                                    border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.4f)),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 14.dp)
                                    ) {
                                        Text(
                                            text = prompt,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = RigCyan
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(state.chatMessages, key = { it.id }) { msg ->
                            ChatBubble(message = msg)
                        }
                    }
                }

                // Error banner inside chat if a request fails
                if (state.chatError != null) {
                    Text(
                        text = state.chatError,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }

                // Composer bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    OutlinedTextField(
                        value = draftMessage,
                        onValueChange = { draftMessage = it },
                        singleLine = true,
                        label = { Text("Message ${model.title}") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RigCyan,
                            unfocusedBorderColor = StudioOutline,
                            focusedContainerColor = StudioCard,
                            unfocusedContainerColor = StudioCard
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                val trimmed = draftMessage.trim()
                                if (trimmed.isNotEmpty() && !state.isChatSending) {
                                    onSendMessage(trimmed)
                                    draftMessage = ""
                                }
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val trimmed = draftMessage.trim()
                            if (trimmed.isNotEmpty() && !state.isChatSending) {
                                onSendMessage(trimmed)
                                draftMessage = ""
                            }
                        },
                        enabled = draftMessage.isNotBlank() && !state.isChatSending,
                        modifier = Modifier
                            .size(48.dp)
                            .background(
                                color = if (draftMessage.isNotBlank() && !state.isChatSending) RigCyan else StudioCardElevated,
                                shape = CircleShape
                            )
                            .testTag("chat_send_button")
                    ) {
                        if (state.isChatSending) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = StudioVoid,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send chat message",
                                tint = if (draftMessage.isNotBlank()) StudioVoid else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(message: HeadChatMessage) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (message.isUser) RigCyan.copy(alpha = 0.2f) else StudioCardElevated,
            border = BorderStroke(1.dp, if (message.isUser) RigCyan.copy(alpha = 0.55f) else StudioOutline),
            modifier = Modifier.padding(
                start = if (message.isUser) 48.dp else 0.dp,
                end = if (message.isUser) 0.dp else 48.dp
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!message.isUser) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = message.expression.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = RigAmber
                        )
                        if (message.engineTag.isNotBlank()) {
                            Text(
                                text = message.engineTag,
                                style = MaterialTheme.typography.labelSmall,
                                color = RigMint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CloseUpChatEmptyState(
    hasExistingBodyModel: Boolean,
    onCloneHeadFromStudio: () -> Unit,
    onLoadElenith: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = StudioCard,
            border = BorderStroke(1.dp, StudioOutline)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(28.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(RigCoral.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (hasExistingBodyModel) Icons.Rounded.FaceRetouchingNatural else Icons.Rounded.Forum,
                        contentDescription = null,
                        tint = RigCoral,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "74-Joint Facial & Vampire Chat",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (hasExistingBodyModel) {
                        "Your active model is a full-body rig. Load Elenith's 74-joint vampire rig directly or clone a portrait in Studio to unlock lip-sync chat, separate fangs, and continuous beast morphs."
                    } else {
                        "Load Elenith (74 facial/dental joints with skull-fixed upper & mandible-fixed lower fangs + continuous Beast morph) or clone any portrait in Studio."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onLoadElenith,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RigCoral,
                        contentColor = StudioVoid
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("empty_load_elenith_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_load_elenith))
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onCloneHeadFromStudio,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("empty_clone_head_button")
                ) {
                    Icon(
                        Icons.Rounded.FaceRetouchingNatural,
                        contentDescription = null,
                        tint = RigCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_setup_head_clone), color = RigCyan)
                }
            }
        }
    }
}
