package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.SolvedRigPose
import com.example.model.CameraPreset
import com.example.model.PosePreset
import com.example.model.RenderMode
import com.example.model.WingType
import com.example.ui.theme.RigAmber
import com.example.ui.theme.RigCoral
import com.example.ui.theme.RigCyan
import com.example.ui.theme.RigMint
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.ui.viewport.Viewport3DCanvas
import com.example.viewmodel.RigStudioScreenState

@Composable
fun ViewportScreen(
    state: RigStudioScreenState,
    solvedPose: SolvedRigPose?,
    onOrbitChange: (yawDelta: Float, pitchDelta: Float, zoomFactor: Float) -> Unit,
    onResetCamera: () -> Unit,
    onSelectJoint: (String) -> Unit,
    onSetRenderMode: (RenderMode) -> Unit,
    onSetPosePreset: (PosePreset) -> Unit,
    onTogglePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleSkeleton: () -> Unit,
    onToggleGrid: () -> Unit,
    onToggleAutoRotate: () -> Unit,
    onExportObj: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenInspector: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onSelectWingType: (WingType) -> Unit,
    onSnapCameraPreset: (CameraPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    val model = state.currentModel
    if (model == null || solvedPose == null) {
        ViewportEmptyState(
            onOpenStudio = onOpenStudio,
            onSelectWingType = onSelectWingType,
            modifier = modifier
        )
        return
    }

    val haptics = LocalHapticFeedback.current
    var showWingBar by remember { mutableStateOf(state.activeWingType != WingType.NONE) }
    val selectedJoint = state.selectedJointId?.let { model.jointById(it) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid)
    ) {
        // Full-bleed interactive 3D viewport
        Viewport3DCanvas(
            model = model,
            solvedPose = solvedPose,
            renderMode = state.renderMode,
            selectedJointId = state.selectedJointId,
            showSkeletonOverlay = state.showSkeletonOverlay,
            showGrid = state.showGrid,
            cameraState = state.camera,
            onOrbitChange = onOrbitChange,
            onDoubleTapReset = onResetCamera,
            onSelectJoint = onSelectJoint,
            modifier = Modifier
                .fillMaxSize()
                .testTag("viewport_3d_canvas")
        )

        // Top HUD: model stats + quick viewport action pills
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioVoid.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.weight(1f, fill = false)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Text(
                            text = model.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val stats = state.modelStats
                        if (stats != null) {
                            Text(
                                text = "${stats.jointCount} bones • ${stats.triangleCount} tris • ${model.category}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RigCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioVoid.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, StudioOutline)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleSkeleton,
                            modifier = Modifier.testTag("toggle_skeleton_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AccessibilityNew,
                                contentDescription = "Toggle skeleton overlay",
                                tint = if (state.showSkeletonOverlay) RigAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onToggleGrid,
                            modifier = Modifier.testTag("toggle_grid_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GridOn,
                                contentDescription = "Toggle floor grid",
                                tint = if (state.showGrid) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onToggleAutoRotate,
                            modifier = Modifier.testTag("toggle_turntable_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Autorenew,
                                contentDescription = "Toggle turntable rotation",
                                tint = if (state.autoRotate) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onResetCamera,
                            modifier = Modifier.testTag("reset_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CenterFocusStrong,
                                contentDescription = "Reset camera view",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.testTag("viewport_diagnostics_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HealthAndSafety,
                                contentDescription = stringResource(R.string.diagnostics_title),
                                tint = RigMint
                            )
                        }
                    }
                }
            }

            // Render Mode pill strip
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(RenderMode.entries, key = { it.name }) { mode ->
                    val active = state.renderMode == mode
                    Surface(
                        onClick = { onSetRenderMode(mode) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) RigCyan.copy(alpha = 0.2f) else StudioVoid.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, if (active) RigCyan else StudioOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("render_mode_${mode.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // One-tap camera angle presets (Front, 3/4, Side, Back, Top)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(CameraPreset.entries, key = { it.name }) { preset ->
                    val nearAngle = kotlin.math.abs(((state.camera.yawDeg - preset.yawDeg + 540f) % 360f) - 180f) < 6f &&
                        kotlin.math.abs(state.camera.pitchDeg - preset.pitchDeg) < 6f
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSnapCameraPreset(preset)
                        },
                        shape = RoundedCornerShape(9.dp),
                        color = if (nearAngle) RigAmber.copy(alpha = 0.2f) else StudioVoid.copy(alpha = 0.62f),
                        border = BorderStroke(1.dp, if (nearAngle) RigAmber else StudioOutline.copy(alpha = 0.8f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("camera_preset_${preset.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (nearAngle) RigAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Bottom HUD: Selected Joint Pill + Animation Playback Dock
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            val isHeadClone = model.category.contains("head", ignoreCase = true) || model.joints.size >= 58

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                if (selectedJoint != null) {
                    Surface(
                        onClick = onOpenInspector,
                        shape = RoundedCornerShape(12.dp),
                        color = StudioVoid.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, RigAmber.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("selected_joint_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(RigAmber, CircleShape)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = selectedJoint.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = RigAmber,
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Pose selected joint",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isHeadClone) {
                        Surface(
                            onClick = onOpenChat,
                            shape = RoundedCornerShape(12.dp),
                            color = RigCyan.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("quick_open_chat_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forum,
                                    contentDescription = "Open close-up chat",
                                    tint = RigCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Chat",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RigCyan
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = { showWingBar = !showWingBar },
                        shape = RoundedCornerShape(12.dp),
                        color = if (showWingBar || state.activeWingType != WingType.NONE) {
                            RigCoral.copy(alpha = 0.20f)
                        } else {
                            StudioVoid.copy(alpha = 0.85f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (showWingBar || state.activeWingType != WingType.NONE) {
                                RigCoral.copy(alpha = 0.7f)
                            } else {
                                StudioOutline
                            }
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quick_toggle_wings_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Air,
                                contentDescription = stringResource(R.string.label_wing_forge),
                                tint = if (state.activeWingType != WingType.NONE || showWingBar) RigCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.activeWingType != WingType.NONE) state.activeWingType.label else stringResource(R.string.action_wings),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (state.activeWingType != WingType.NONE || showWingBar) RigCoral else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        onClick = onExportObj,
                        shape = RoundedCornerShape(12.dp),
                        color = StudioVoid.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quick_export_obj_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Export OBJ mesh",
                                tint = RigCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "OBJ",
                                style = MaterialTheme.typography.labelMedium,
                                color = RigCyan
                            )
                        }
                    }
                }
            }

            // Collapsible Wing Forge selector strip (same character skeleton switch)
            AnimatedVisibility(visible = showWingBar) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StudioVoid.copy(alpha = 0.9f),
                    border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item {
                            Text(
                                text = stringResource(R.string.label_wing_forge),
                                style = MaterialTheme.typography.labelSmall,
                                color = RigCoral,
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                        items(WingType.entries, key = { it.name }) { type ->
                            val selected = state.activeWingType == type
                            Surface(
                                onClick = { onSelectWingType(type) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) RigCoral.copy(alpha = 0.22f) else StudioSurface,
                                border = BorderStroke(1.dp, if (selected) RigCoral else StudioOutline),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("wing_type_${type.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = type.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) RigCoral else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Animation / Pose Dock
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StudioVoid.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    IconButton(
                        onClick = onTogglePlay,
                        modifier = Modifier.testTag("play_pause_anim_button")
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = RigCyan,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (state.isPlayingAnimation) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (state.isPlayingAnimation) "Pause animation" else "Play animation",
                                    tint = StudioVoid,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        items(PosePreset.entries, key = { it.name }) { preset ->
                            val selected = state.activePosePreset == preset
                            Surface(
                                onClick = { onSetPosePreset(preset) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) RigAmber.copy(alpha = 0.18f) else StudioSurface,
                                border = BorderStroke(1.dp, if (selected) RigAmber else StudioOutline),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("pose_${preset.name.lowercase()}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp)
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) RigAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        onClick = onCycleSpeed,
                        shape = RoundedCornerShape(10.dp),
                        color = StudioSurface,
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("anim_speed_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        ) {
                            Text(
                                text = if (state.animationSpeed % 1f == 0f) {
                                    "${state.animationSpeed.toInt()}×"
                                } else {
                                    "${state.animationSpeed}×"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = RigCyan
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewportEmptyState(
    onOpenStudio: () -> Unit,
    onSelectWingType: (WingType) -> Unit,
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
                        .background(RigCyan.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ViewInAr,
                        contentDescription = null,
                        tint = RigCyan,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.viewport_empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.viewport_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onOpenStudio,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RigCyan,
                        contentColor = StudioVoid
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("empty_go_to_studio_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.action_go_to_studio))
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.action_launch_wing_rig),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(WingType.DEMON, WingType.ANGEL, WingType.VALKYRIE).forEach { wing ->
                        OutlinedButton(
                            onClick = { onSelectWingType(wing) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.55f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("empty_launch_wing_${wing.name.lowercase()}")
                        ) {
                            Text(wing.label, color = RigCoral, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
