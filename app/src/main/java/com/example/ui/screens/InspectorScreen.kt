package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.ArkitBlendshapes
import com.example.engine.ElenithFacialRig
import com.example.engine.WingRigBuilder
import com.example.model.BoneFilter
import com.example.model.InspectorSection
import com.example.model.MeshPart
import com.example.model.RigJoint
import com.example.model.RiggedModel3D
import com.example.model.Vec3
import com.example.model.WingType
import com.example.ui.theme.RigAmber
import com.example.ui.theme.RigCoral
import com.example.ui.theme.RigCyan
import com.example.ui.theme.RigMint
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.ui.viewport.boneGroupColor
import com.example.viewmodel.RigStudioScreenState
import java.util.Locale

private data class FlattenedBone(
    val joint: RigJoint,
    val depth: Int
)

@Composable
fun InspectorScreen(
    state: RigStudioScreenState,
    onSelectSection: (InspectorSection) -> Unit,
    onSelectJoint: (String) -> Unit,
    onJointRotationChange: (String, Vec3) -> Unit,
    onResetSelectedJoint: () -> Unit,
    onResetAllPoses: () -> Unit,
    onToggleMirror: () -> Unit,
    onExportObj: () -> Unit,
    onExportJson: () -> Unit,
    onCopyJson: () -> Unit,
    onExportBundleZip: () -> Unit,
    onOpenStudio: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onSelectWingType: (WingType) -> Unit,
    onBeastMorphChange: (Float) -> Unit,
    onFangExtensionChange: (Float) -> Unit,
    onResetMorphs: () -> Unit,
    onUpgradeDental: () -> Unit,
    modifier: Modifier = Modifier
) {
    val model = state.currentModel
    if (model == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(StudioVoid)
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = RigCyan, modifier = Modifier.size(40.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "No skeleton loaded",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Convert an image in Studio to inspect its bone tree, pose joints, and export files.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onOpenStudio,
                    colors = ButtonDefaults.buttonColors(containerColor = RigCyan, contentColor = StudioVoid),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("inspector_empty_go_studio_button")
                ) {
                    Text(stringResource(R.string.action_go_to_studio))
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenDiagnostics,
                    border = BorderStroke(1.dp, RigMint.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("inspector_empty_diagnostics_button")
                ) {
                    Icon(Icons.Rounded.HealthAndSafety, contentDescription = null, tint = RigMint, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.diagnostics_title), color = RigMint)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onSelectWingType(WingType.DEMON) },
                    border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("inspector_empty_wing_forge_button")
                ) {
                    Icon(Icons.Rounded.Air, contentDescription = null, tint = RigCoral, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_launch_wing_rig), color = RigCoral)
                }
            }
        }
        return
    }

    val activeSection = state.inspectorSection
    val selectedJoint = state.selectedJointId?.let { model.jointById(it) } ?: model.joints.firstOrNull()
    val scrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${model.joints.size} joints • ${model.meshParts.size} mesh parts • ${model.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RigCyan
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RigMint.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, RigMint.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "${(model.confidenceScore * 100).toInt()}% FIT",
                            style = MaterialTheme.typography.labelSmall,
                            color = RigMint,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenDiagnostics,
                        modifier = Modifier.testTag("inspector_diagnostics_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HealthAndSafety,
                            contentDescription = stringResource(R.string.diagnostics_title),
                            tint = RigCyan
                        )
                    }
                }
            }

            // Segmented section pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                InspectorSection.entries.forEach { sec ->
                    val selected = activeSection == sec
                    Surface(
                        onClick = { onSelectSection(sec) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) RigCyan.copy(alpha = 0.16f) else StudioSurface,
                        border = BorderStroke(1.dp, if (selected) RigCyan else StudioOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("inspector_tab_${sec.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = sec.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val isHeadRig = model.category.contains("head", ignoreCase = true) || model.joints.size >= 58
                when (activeSection) {
                    InspectorSection.SKELETON -> {
                        if (isHeadRig) {
                            FacialMorphLibraryCard(
                                model = model,
                                state = state,
                                onBeastMorphChange = onBeastMorphChange,
                                onFangExtensionChange = onFangExtensionChange,
                                onResetMorphs = onResetMorphs,
                                onUpgradeDental = onUpgradeDental
                            )
                        }
                        WingForgeCard(
                            activeWingType = state.activeWingType,
                            onSelectWingType = onSelectWingType
                        )
                        SkeletonHierarchySection(
                            model = model,
                            selectedJointId = selectedJoint?.id,
                            posedJointIds = state.poseOverrides.keys,
                            onSelectJoint = onSelectJoint
                        )
                    }

                    InspectorSection.POSE -> {
                        if (isHeadRig) {
                            FacialMorphLibraryCard(
                                model = model,
                                state = state,
                                onBeastMorphChange = onBeastMorphChange,
                                onFangExtensionChange = onFangExtensionChange,
                                onResetMorphs = onResetMorphs,
                                onUpgradeDental = onUpgradeDental
                            )
                        }
                        if (selectedJoint != null) {
                            PoseEditorSection(
                                joint = selectedJoint,
                                rotation = state.poseOverrides[selectedJoint.id] ?: Vec3.Zero,
                                mirrorEnabled = state.mirrorSymmetry,
                                onRotationChange = { rot -> onJointRotationChange(selectedJoint.id, rot) },
                                onToggleMirror = onToggleMirror,
                                onResetJoint = onResetSelectedJoint,
                                onResetAll = onResetAllPoses
                            )
                        }
                    }

                    InspectorSection.WEIGHTS -> SkinWeightsSection(
                        model = model,
                        selectedJoint = selectedJoint,
                        onSelectJoint = onSelectJoint
                    )

                    InspectorSection.EXPORT -> ExportRigSection(
                        state = state,
                        model = model,
                        onExportObj = onExportObj,
                        onExportJson = onExportJson,
                        onCopyJson = onCopyJson,
                        onExportBundleZip = onExportBundleZip
                    )
                }
            }
        }
    }
}

@Composable
private fun FacialMorphLibraryCard(
    model: RiggedModel3D,
    state: RigStudioScreenState,
    onBeastMorphChange: (Float) -> Unit,
    onFangExtensionChange: (Float) -> Unit,
    onResetMorphs: () -> Unit,
    onUpgradeDental: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val isDental = ElenithFacialRig.isVampireDentalRig(model)
    var showLibrary by remember { mutableStateOf(false) }
    var libraryTab by remember { mutableIntStateOf(0) } // 0 = ARKit 52, 1 = Vampire 23
    var morphQuery by remember { mutableStateOf("") }
    var activeOnly by remember { mutableStateOf(false) }
    val snapshot = remember(state.beastMorph, state.fangExtension, state.activeExpression, state.isSpeaking) {
        ArkitBlendshapes.evaluateSequence(
            beastMorph = state.beastMorph,
            fangExtensionOverride = state.fangExtension,
            expression = state.activeExpression,
            speechAmplitude = if (state.isSpeaking) 0.92f else 0f
        )
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Rounded.FaceRetouchingNatural,
                        contentDescription = null,
                        tint = RigCoral,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.label_arkit_library),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isDental) {
                                "${model.joints.size} joints • Skull/Mandible dental arches & 3-bone tongue"
                            } else {
                                "${model.joints.size} joints • Upgrade to add skull/mandible fangs & tongue"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RigCoral.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.5f))
                ) {
                    Text(
                        text = "${(state.beastMorph * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = RigCoral,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (!isDental) {
                Button(
                    onClick = onUpgradeDental,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RigCoral, contentColor = StudioVoid),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("upgrade_dental_rig_button")
                ) {
                    Text("Upgrade to 74-Joint Dental & Fang Rig")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = snapshot.stageLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = RigAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (state.beastMorph > 0.01f || state.fangExtension > 0.01f) {
                    TextButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onResetMorphs()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reset_morphs_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = RigCyan, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset", color = RigCyan, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.label_beast_morph),
                        style = MaterialTheme.typography.labelLarge,
                        color = RigCoral
                    )
                    Text(
                        text = "${(state.beastMorph * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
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
                        inactiveTrackColor = StudioSurface
                    ),
                    modifier = Modifier.testTag("inspector_beast_morph_slider")
                )
            }

            Column {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.label_fang_extension),
                        style = MaterialTheme.typography.labelLarge,
                        color = RigCyan
                    )
                    Text(
                        text = "${(state.fangExtension * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Slider(
                    value = state.fangExtension,
                    onValueChange = onFangExtensionChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = RigCyan,
                        activeTrackColor = RigCyan,
                        inactiveTrackColor = StudioSurface
                    ),
                    modifier = Modifier.testTag("inspector_fang_extension_slider")
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(0, 25, 50, 75, 100).forEach { pct ->
                    val target = pct / 100f
                    val active = kotlin.math.abs(state.beastMorph - target) < 0.06f
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBeastMorphChange(target)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) RigCoral.copy(alpha = 0.22f) else StudioSurface,
                        border = BorderStroke(1.dp, if (active) RigCoral else StudioOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("inspector_beast_stage_$pct")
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

            TextButton(
                onClick = { showLibrary = !showLibrary },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("toggle_arkit_library_button")
            ) {
                Text(
                    text = if (showLibrary) {
                        "Hide Morph Target Library (75)"
                    } else {
                        "Browse ARKit 52 & Vampire 23 Morphs (75)"
                    },
                    color = RigCyan
                )
            }

            if (showLibrary) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("ARKit 52" to 0, "Vampire 23" to 1).forEach { (label, idx) ->
                        val selected = libraryTab == idx
                        val accent = if (idx == 0) RigCyan else RigCoral
                        Surface(
                            onClick = { libraryTab = idx },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent.copy(alpha = 0.18f) else StudioSurface,
                            border = BorderStroke(1.dp, if (selected) accent else StudioOutline),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("morph_library_tab_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = morphQuery,
                        onValueChange = { morphQuery = it },
                        placeholder = { Text("Search morphs…", maxLines = 1) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RigCyan, modifier = Modifier.size(18.dp)) },
                        trailingIcon = if (morphQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { morphQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(16.dp))
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RigCyan,
                            unfocusedBorderColor = StudioOutline,
                            focusedContainerColor = StudioSurface,
                            unfocusedContainerColor = StudioSurface
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("morph_search_input")
                    )
                    Surface(
                        onClick = { activeOnly = !activeOnly },
                        shape = RoundedCornerShape(10.dp),
                        color = if (activeOnly) RigAmber.copy(alpha = 0.2f) else StudioSurface,
                        border = BorderStroke(1.dp, if (activeOnly) RigAmber else StudioOutline),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("morph_active_only_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (activeOnly) RigAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                val baseList = if (libraryTab == 0) ArkitBlendshapes.standard52 else ArkitBlendshapes.vampireCustom23
                val list = remember(baseList, morphQuery, activeOnly, snapshot) {
                    val q = morphQuery.trim()
                    baseList.filter { spec ->
                        val matchesText = q.isEmpty() ||
                            spec.name.contains(q, ignoreCase = true) ||
                            spec.description.contains(q, ignoreCase = true)
                        val w = snapshot.activeWeights[spec.name] ?: 0f
                        matchesText && (!activeOnly || w > 0.01f)
                    }
                }
                val accent = if (libraryTab == 0) RigCyan else RigCoral
                if (list.isEmpty()) {
                    Text(
                        text = if (activeOnly) "No active morphs match your filter right now." else "No morph targets match '$morphQuery'.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    list.forEach { spec ->
                        val w = (snapshot.activeWeights[spec.name] ?: 0f).coerceIn(0f, 1f)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = StudioSurface,
                            border = BorderStroke(1.dp, if (w > 0.05f) accent.copy(alpha = 0.45f) else StudioOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = spec.name,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (w > 0.05f) accent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${(w * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (w > 0.05f) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = spec.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (w > 0.01f) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { w },
                                        color = accent,
                                        trackColor = StudioCardElevated,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WingForgeCard(
    activeWingType: WingType,
    onSelectWingType: (WingType) -> Unit
) {
    var showCheatSheet by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Air, contentDescription = null, tint = RigCoral, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.label_wing_forge),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = activeWingType.summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                WingType.entries.forEach { wing ->
                    val selected = activeWingType == wing
                    Surface(
                        onClick = { onSelectWingType(wing) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) RigCoral.copy(alpha = 0.22f) else StudioSurface,
                        border = BorderStroke(1.dp, if (selected) RigCoral else StudioOutline),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("inspector_wing_${wing.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = wing.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) RigCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            TextButton(
                onClick = { showCheatSheet = !showCheatSheet },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("toggle_wing_cheat_sheet_button")
            ) {
                Text(
                    text = if (showCheatSheet) "Hide Wing Rigging Cheat Sheet" else stringResource(R.string.label_wing_cheat_sheet),
                    color = RigCyan
                )
            }

            if (showCheatSheet) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WingRigBuilder.cheatSheet.forEachIndexed { idx, entry ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = entry.component,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = RigAmber,
                                modifier = Modifier.width(88.dp)
                            )
                            Text(
                                text = entry.riggingRole,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (idx < WingRigBuilder.cheatSheet.lastIndex) {
                            HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SkeletonHierarchySection(
    model: RiggedModel3D,
    selectedJointId: String?,
    posedJointIds: Set<String>,
    onSelectJoint: (String) -> Unit
) {
    val flattened = remember(model) { flattenHierarchy(model) }
    var boneQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(BoneFilter.ALL) }
    val filteredBones = remember(flattened, boneQuery, activeFilter) {
        val q = boneQuery.trim()
        flattened.filter { item ->
            val matchesFilter = activeFilter.matches(item.joint)
            val matchesQuery = q.isEmpty() ||
                item.joint.name.contains(q, ignoreCase = true) ||
                item.joint.id.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = RigCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Bone Hierarchy Tree (${model.joints.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (filteredBones.size != flattened.size) {
                    Text(
                        text = "${filteredBones.size} shown",
                        style = MaterialTheme.typography.labelSmall,
                        color = RigAmber
                    )
                }
            }

            // Search bar & group filter chips for fast navigation across 62–74+ bone rigs
            if (model.joints.size >= 16) {
                OutlinedTextField(
                    value = boneQuery,
                    onValueChange = { boneQuery = it },
                    placeholder = { Text("Search bones (e.g. fang, jaw, wing)…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RigCyan, modifier = Modifier.size(18.dp)) },
                    trailingIcon = if (boneQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { boneQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear bone search", modifier = Modifier.size(16.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RigCyan,
                        unfocusedBorderColor = StudioOutline,
                        focusedContainerColor = StudioSurface,
                        unfocusedContainerColor = StudioSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bone_search_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(BoneFilter.entries, key = { it.name }) { filter ->
                        val selected = activeFilter == filter
                        Surface(
                            onClick = { activeFilter = filter },
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) RigCyan.copy(alpha = 0.18f) else StudioSurface,
                            border = BorderStroke(1.dp, if (selected) RigCyan else StudioOutline),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("bone_filter_${filter.name.lowercase()}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (filteredBones.isEmpty()) {
                Text(
                    text = "No bones match your search/filter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                )
            }

            filteredBones.forEach { item ->
                val isSelected = item.joint.id == selectedJointId
                val isPosed = item.joint.id in posedJointIds
                val boneCol = boneGroupColor(item.joint.boneGroup)
                val partCount = model.meshParts.count { it.jointId == item.joint.id }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) RigAmber.copy(alpha = 0.16f) else Color.Transparent)
                        .clickable { onSelectJoint(item.joint.id) }
                        .padding(start = (10 + item.depth * 14).dp, end = 10.dp)
                        .testTag("bone_item_${item.joint.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(if (isSelected) RigAmber else boneCol, CircleShape)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = item.joint.name,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isSelected) RigAmber else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isPosed) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = RigAmber.copy(alpha = 0.18f),
                            modifier = Modifier.padding(end = 4.dp)
                        ) {
                            Text(
                                text = "posed",
                                style = MaterialTheme.typography.labelSmall,
                                color = RigAmber,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (partCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = StudioSurface
                        ) {
                            Text(
                                text = "$partCount mesh",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PoseEditorSection(
    joint: RigJoint,
    rotation: Vec3,
    mirrorEnabled: Boolean,
    onRotationChange: (Vec3) -> Unit,
    onToggleMirror: () -> Unit,
    onResetJoint: () -> Unit,
    onResetAll: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, tint = RigAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = joint.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = RigAmber
                        )
                    }
                    Text(
                        text = "Group: ${joint.boneGroup.label}" + (joint.mirrorId?.let { " • Pair: $it" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    onClick = onToggleMirror,
                    shape = RoundedCornerShape(10.dp),
                    color = if (mirrorEnabled) RigCyan.copy(alpha = 0.16f) else StudioSurface,
                    border = BorderStroke(1.dp, if (mirrorEnabled) RigCyan else StudioOutline),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("mirror_symmetry_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flip,
                            contentDescription = null,
                            tint = if (mirrorEnabled) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.label_mirror_symmetry),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (mirrorEnabled) RigCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            RotationAxisSlider(
                label = "Pitch (X)",
                value = rotation.x,
                min = joint.dofMin.x,
                max = joint.dofMax.x,
                accent = RigCoral,
                tag = "slider_rot_x",
                onChange = { onRotationChange(rotation.copy(x = it)) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            RotationAxisSlider(
                label = "Yaw (Y)",
                value = rotation.y,
                min = joint.dofMin.y,
                max = joint.dofMax.y,
                accent = RigMint,
                tag = "slider_rot_y",
                onChange = { onRotationChange(rotation.copy(y = it)) }
            )
            Spacer(modifier = Modifier.height(8.dp))
            RotationAxisSlider(
                label = "Roll (Z)",
                value = rotation.z,
                min = joint.dofMin.z,
                max = joint.dofMax.z,
                accent = RigCyan,
                tag = "slider_rot_z",
                onChange = { onRotationChange(rotation.copy(z = it)) }
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onResetJoint,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reset_joint_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_reset_joint))
                }
                OutlinedButton(
                    onClick = onResetAll,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RigCoral.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reset_all_pose_button")
                ) {
                    Text(stringResource(R.string.action_reset_pose), color = RigCoral)
                }
            }
        }
    }
}

@Composable
private fun RotationAxisSlider(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    accent: Color,
    tag: String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = accent)
            Text(
                text = String.format(Locale.US, "%+.0f°", value),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Slider(
            value = value.coerceIn(min, max),
            onValueChange = onChange,
            valueRange = min..max,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = StudioSurface
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun SkinWeightsSection(
    model: RiggedModel3D,
    selectedJoint: RigJoint?,
    onSelectJoint: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Layers, contentDescription = null, tint = RigCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (selectedJoint != null) "Weights for ${selectedJoint.name}" else "Mesh Skin Weights",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            val relevantParts = if (selectedJoint != null) {
                model.meshParts.filter { p ->
                    p.jointId == selectedJoint.id || p.secondaryWeights.any { it.jointId == selectedJoint.id }
                }.ifEmpty { model.meshParts }
            } else {
                model.meshParts
            }

            relevantParts.forEach { part: MeshPart ->
                val secondarySum = part.secondaryWeights.sumOf { it.weight.toDouble() }.toFloat()
                val primaryW = (1f - secondarySum).coerceIn(0.2f, 1f)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = part.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = part.shapeType.id,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        WeightBarRow(
                            jointId = part.jointId,
                            weight = primaryW,
                            accent = RigAmber,
                            onClick = { onSelectJoint(part.jointId) }
                        )
                        part.secondaryWeights.forEach { sw ->
                            WeightBarRow(
                                jointId = sw.jointId,
                                weight = sw.weight,
                                accent = RigCyan,
                                onClick = { onSelectJoint(sw.jointId) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeightBarRow(
    jointId: String,
    weight: Float,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = jointId,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(104.dp)
        )
        LinearProgressIndicator(
            progress = { weight.coerceIn(0f, 1f) },
            color = accent,
            trackColor = StudioCardElevated,
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "${(weight * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(34.dp)
        )
    }
}

@Composable
private fun ExportRigSection(
    state: RigStudioScreenState,
    model: RiggedModel3D,
    onExportObj: () -> Unit,
    onExportJson: () -> Unit,
    onCopyJson: () -> Unit,
    onExportBundleZip: () -> Unit
) {
    val stats = state.modelStats
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = StudioCard),
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ViewInAr, contentDescription = null, tint = RigCyan, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Mesh & Rig Summary",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (stats != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricPill("Vertices", stats.vertexCount.toString(), Modifier.weight(1f))
                    MetricPill("Triangles", stats.triangleCount.toString(), Modifier.weight(1f))
                    MetricPill("Bones", stats.jointCount.toString(), Modifier.weight(1f))
                }
            }

            if (model.riggingNotes.isNotBlank()) {
                Text(
                    text = model.riggingNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = onExportBundleZip,
                enabled = !state.isExportingZip,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RigMint, contentColor = StudioVoid),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("inspector_export_zip_button")
            ) {
                if (state.isExportingZip) {
                    CircularProgressIndicator(
                        color = StudioVoid,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.status_packaging_zip))
                } else {
                    Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_export_pack_zip),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            Button(
                onClick = onExportObj,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = RigCyan, contentColor = StudioVoid),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("export_obj_button")
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_export_obj))
            }

            OutlinedButton(
                onClick = onExportJson,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, RigAmber.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("export_json_button")
            ) {
                Icon(Icons.Rounded.Code, contentDescription = null, tint = RigAmber, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.action_export_json), color = RigAmber)
            }

            TextButton(
                onClick = onCopyJson,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp)
                    .testTag("copy_json_button")
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_copy_json))
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = RigCyan
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun flattenHierarchy(model: RiggedModel3D): List<FlattenedBone> {
    val result = ArrayList<FlattenedBone>(model.joints.size)
    val visited = HashSet<String>()

    fun visit(joint: RigJoint, depth: Int) {
        if (!visited.add(joint.id)) return
        result.add(FlattenedBone(joint, depth))
        model.childrenOf(joint.id).forEach { child -> visit(child, depth + 1) }
    }

    val roots = model.joints.filter { it.parentId == null || model.jointById(it.parentId) == null }
    roots.forEach { visit(it, 0) }
    model.joints.forEach { if (it.id !in visited) visit(it, 0) }
    return result
}
