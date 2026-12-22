package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.engine.RigFkSolver
import com.example.model.AppTab
import com.example.model.InspectorSection
import com.example.ui.screens.CloseUpChatScreen
import com.example.ui.screens.CollectionScreen
import com.example.ui.screens.DiagnosticsScreen
import com.example.ui.screens.InspectorScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.ViewportScreen
import com.example.ui.theme.RigCyan
import com.example.ui.theme.RigForgeTheme
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.viewmodel.RigStudioViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: RigStudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModel work
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            RigForgeTheme {
                RigForgeApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun RigForgeApp(viewModel: RigStudioViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var animTimeSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    // Real-time animation clock pauses when 3D viewport/chat is hidden to save CPU & battery
    LaunchedEffect(
        state.isPlayingAnimation,
        state.activePosePreset,
        state.autoRotate,
        state.animationSpeed,
        state.isSpeaking,
        state.activeTab,
        state.isDiagnosticsOpen,
        state.currentModel
    ) {
        val is3dVisible = !state.isDiagnosticsOpen &&
            state.currentModel != null &&
            (state.activeTab == AppTab.VIEWPORT || state.activeTab == AppTab.CHAT)
        val shouldTick = is3dVisible && (
            (state.isPlayingAnimation && state.activePosePreset.animated) ||
                (state.autoRotate && state.activeTab == AppTab.VIEWPORT) ||
                state.isSpeaking ||
                state.activeTab == AppTab.CHAT
            )
        if (!shouldTick) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000.0).toFloat().coerceIn(0f, 0.05f)
                    animTimeSec += dt * state.animationSpeed
                    if (state.autoRotate && state.activeTab == AppTab.VIEWPORT) {
                        viewModel.advanceTurntable(dt)
                    }
                }
                lastNanos = now
            }
        }
    }

    val solvedPose = remember(
        state.currentModel,
        state.poseOverrides,
        state.activePosePreset,
        state.activeExpression,
        state.isSpeaking,
        state.beastMorph,
        state.fangExtension,
        animTimeSec
    ) {
        state.currentModel?.let { model ->
            RigFkSolver.solve(
                model = model,
                manualRotations = state.poseOverrides,
                preset = state.activePosePreset,
                timeSec = animTimeSec,
                expression = state.activeExpression,
                speechAmplitude = if (state.isSpeaking) 0.92f else 0f,
                beastMorph = state.beastMorph,
                fangExtension = state.fangExtension
            )
        }
    }

    BackHandler(enabled = state.isDiagnosticsOpen || state.activeTab != AppTab.STUDIO) {
        if (state.isDiagnosticsOpen) {
            viewModel.closeDiagnostics()
        } else {
            viewModel.selectTab(AppTab.STUDIO)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioVoid)
    ) {
        val isExpanded = maxWidth >= 840.dp

        Scaffold(
            containerColor = StudioVoid,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isExpanded && !state.isDiagnosticsOpen) {
                    RigBottomNavBar(
                        activeTab = state.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpanded) {
                    RigNavigationRail(
                        activeTab = state.activeTab,
                        onSelectTab = viewModel::selectTab
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        state.isDiagnosticsOpen -> DiagnosticsScreen(
                            state = state,
                            onClose = viewModel::closeDiagnostics,
                            onRunDiagnostics = viewModel::runDiagnosticsAndRepair,
                            onExportReport = viewModel::exportDiagnosticReport,
                            onReportTemplate = viewModel::reportRiggingIssue,
                            onAddCustomRule = viewModel::addCustomLearningRule,
                            onToggleRule = viewModel::toggleLearningRule,
                            onDeleteRule = viewModel::deleteLearningRule,
                            onExportKnowledgeJson = viewModel::exportKnowledgeDbJson,
                            onExportAgentSkillMd = viewModel::exportAgentSkillMarkdown,
                            onCopyKnowledgeJson = viewModel::copyKnowledgeDbJson,
                            onExportBundleZip = { viewModel.exportBundleZip(animTimeSec) },
                            onSaveLocalLlm = viewModel::saveLocalLlmConfig,
                            onTestLocalLlm = viewModel::testLocalLlmConnection,
                            onClearLocalLlm = viewModel::clearLocalLlmConfig
                        )

                        isExpanded && state.activeTab == AppTab.VIEWPORT && state.currentModel != null -> {
                            Row(modifier = Modifier.fillMaxSize()) {
                                ViewportScreen(
                                    state = state,
                                    solvedPose = solvedPose,
                                    onOrbitChange = viewModel::orbitCamera,
                                    onResetCamera = viewModel::resetCamera,
                                    onSelectJoint = viewModel::selectJoint,
                                    onSetRenderMode = viewModel::setRenderMode,
                                    onSetPosePreset = viewModel::setPosePreset,
                                    onTogglePlay = viewModel::togglePlayAnimation,
                                    onCycleSpeed = viewModel::cycleAnimationSpeed,
                                    onToggleSkeleton = viewModel::toggleSkeletonOverlay,
                                    onToggleGrid = viewModel::toggleGrid,
                                    onToggleAutoRotate = viewModel::toggleAutoRotate,
                                    onExportObj = { viewModel.exportWavefrontObj(animTimeSec) },
                                    onOpenStudio = { viewModel.selectTab(AppTab.STUDIO) },
                                    onOpenInspector = { viewModel.openInspectorSection(InspectorSection.POSE) },
                                    onOpenChat = { viewModel.selectTab(AppTab.CHAT) },
                                    onOpenDiagnostics = viewModel::openDiagnostics,
                                    onSelectWingType = viewModel::attachOrTransformWings,
                                    onSnapCameraPreset = viewModel::snapCameraPreset,
                                    modifier = Modifier.weight(1.35f)
                                )
                                VerticalDivider(color = StudioOutline, thickness = 1.dp)
                                InspectorScreen(
                                    state = state,
                                    onSelectSection = viewModel::setInspectorSection,
                                    onSelectJoint = viewModel::selectJoint,
                                    onJointRotationChange = viewModel::setJointRotation,
                                    onResetSelectedJoint = viewModel::resetSelectedJointPose,
                                    onResetAllPoses = viewModel::resetAllPoses,
                                    onToggleMirror = viewModel::toggleMirrorSymmetry,
                                    onExportObj = { viewModel.exportWavefrontObj(animTimeSec) },
                                    onExportJson = viewModel::exportRigJson,
                                    onCopyJson = viewModel::copyRigJson,
                                    onExportBundleZip = { viewModel.exportBundleZip(animTimeSec) },
                                    onOpenStudio = { viewModel.selectTab(AppTab.STUDIO) },
                                    onOpenDiagnostics = viewModel::openDiagnostics,
                                    onSelectWingType = viewModel::attachOrTransformWings,
                                    onBeastMorphChange = viewModel::setBeastMorph,
                                    onFangExtensionChange = viewModel::setFangExtension,
                                    onResetMorphs = viewModel::resetBeastMorphs,
                                    onUpgradeDental = viewModel::upgradeActiveHeadToVampireDental,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        state.activeTab == AppTab.STUDIO -> StudioScreen(
                            state = state,
                            onImagePicked = viewModel::onUserImagePicked,
                            onSelectSample = viewModel::selectSample,
                            onSelectCategory = viewModel::setCategory,
                            onSelectDensity = viewModel::setDensity,
                            onStartConversion = viewModel::startConversion,
                            onCancelConversion = viewModel::cancelConversion,
                            onOpenViewport = { viewModel.selectTab(AppTab.VIEWPORT) },
                            onSelectCostumeStyle = viewModel::selectCostumeStyle,
                            onSelectCostumeLayout = viewModel::selectCostumeLayout,
                            onCopyCostumePrompt = viewModel::copyCostumeCalloutPrompt,
                            onCollectCurrent = viewModel::collectCurrentStudioImage,
                            onOpenDiagnostics = viewModel::openDiagnostics,
                            onLoadElenith = viewModel::loadElenithVampireRig
                        )

                        state.activeTab == AppTab.COLLECTION -> CollectionScreen(
                            state = state,
                            onUrlChange = viewModel::updateScraperUrl,
                            onFetchUrl = viewModel::fetchImagesFromUrl,
                            onSelectCandidate = viewModel::selectScrapedCandidate,
                            onPickPhoto = viewModel::onScraperImagePicked,
                            onLoadSample = viewModel::loadSampleIntoScraper,
                            onExtractAndSave = viewModel::extractAndCollectCurrentPreview,
                            onSelectFilter = viewModel::setArmoryFilter,
                            onRigItem = viewModel::rigCollectedItemInStudio,
                            onCopyPrompt = viewModel::copyCollectedItemPrompt,
                            onDeleteItem = viewModel::deleteCollectedItem
                        )

                        state.activeTab == AppTab.VIEWPORT -> ViewportScreen(
                            state = state,
                            solvedPose = solvedPose,
                            onOrbitChange = viewModel::orbitCamera,
                            onResetCamera = viewModel::resetCamera,
                            onSelectJoint = viewModel::selectJoint,
                            onSetRenderMode = viewModel::setRenderMode,
                            onSetPosePreset = viewModel::setPosePreset,
                            onTogglePlay = viewModel::togglePlayAnimation,
                            onCycleSpeed = viewModel::cycleAnimationSpeed,
                            onToggleSkeleton = viewModel::toggleSkeletonOverlay,
                            onToggleGrid = viewModel::toggleGrid,
                            onToggleAutoRotate = viewModel::toggleAutoRotate,
                            onExportObj = { viewModel.exportWavefrontObj(animTimeSec) },
                            onOpenStudio = { viewModel.selectTab(AppTab.STUDIO) },
                            onOpenInspector = { viewModel.openInspectorSection(InspectorSection.POSE) },
                            onOpenChat = { viewModel.selectTab(AppTab.CHAT) },
                            onOpenDiagnostics = viewModel::openDiagnostics,
                            onSelectWingType = viewModel::attachOrTransformWings,
                            onSnapCameraPreset = viewModel::snapCameraPreset
                        )

                        state.activeTab == AppTab.CHAT -> CloseUpChatScreen(
                            state = state,
                            solvedPose = solvedPose,
                            onOrbitChange = viewModel::orbitChatCamera,
                            onResetCamera = viewModel::resetChatCamera,
                            onSelectJoint = viewModel::selectJoint,
                            onToggleSkeleton = viewModel::toggleChatRigOverlay,
                            onToggleVoice = viewModel::toggleChatVoice,
                            onSetExpression = viewModel::setExpression,
                            onSendMessage = viewModel::sendChatMessage,
                            onCloneHeadFromStudio = viewModel::prepareHeadCloneStudio,
                            onBeastMorphChange = viewModel::setBeastMorph,
                            onFangExtensionChange = viewModel::setFangExtension,
                            onLoadElenith = viewModel::loadElenithVampireRig,
                            onOpenAiSettings = viewModel::openDiagnostics
                        )

                        state.activeTab == AppTab.INSPECTOR -> InspectorScreen(
                            state = state,
                            onSelectSection = viewModel::setInspectorSection,
                            onSelectJoint = viewModel::selectJoint,
                            onJointRotationChange = viewModel::setJointRotation,
                            onResetSelectedJoint = viewModel::resetSelectedJointPose,
                            onResetAllPoses = viewModel::resetAllPoses,
                            onToggleMirror = viewModel::toggleMirrorSymmetry,
                            onExportObj = { viewModel.exportWavefrontObj(animTimeSec) },
                            onExportJson = viewModel::exportRigJson,
                            onCopyJson = viewModel::copyRigJson,
                            onExportBundleZip = { viewModel.exportBundleZip(animTimeSec) },
                            onOpenStudio = { viewModel.selectTab(AppTab.STUDIO) },
                            onOpenDiagnostics = viewModel::openDiagnostics,
                            onSelectWingType = viewModel::attachOrTransformWings,
                            onBeastMorphChange = viewModel::setBeastMorph,
                            onFangExtensionChange = viewModel::setFangExtension,
                            onResetMorphs = viewModel::resetBeastMorphs,
                            onUpgradeDental = viewModel::upgradeActiveHeadToVampireDental
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RigBottomNavBar(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationBar(
        containerColor = StudioSurface,
        tonalElevation = 0.dp
    ) {
        AppTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val icon = when (tab) {
                AppTab.STUDIO -> if (selected) Icons.Rounded.AutoFixHigh else Icons.Outlined.AutoFixHigh
                AppTab.COLLECTION -> if (selected) Icons.Rounded.Shield else Icons.Outlined.Shield
                AppTab.VIEWPORT -> if (selected) Icons.Rounded.ViewInAr else Icons.Outlined.ViewInAr
                AppTab.CHAT -> if (selected) Icons.Rounded.Forum else Icons.Outlined.Forum
                AppTab.INSPECTOR -> if (selected) Icons.Rounded.AccountTree else Icons.Outlined.AccountTree
            }
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { Icon(icon, contentDescription = tab.label) },
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = RigCyan,
                    selectedTextColor = RigCyan,
                    indicatorColor = RigCyan.copy(alpha = 0.14f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
            )
        }
    }
}

@Composable
private fun RigNavigationRail(
    activeTab: AppTab,
    onSelectTab: (AppTab) -> Unit
) {
    NavigationRail(
        containerColor = StudioSurface
    ) {
        AppTab.entries.forEach { tab ->
            val selected = activeTab == tab
            val icon = when (tab) {
                AppTab.STUDIO -> if (selected) Icons.Rounded.AutoFixHigh else Icons.Outlined.AutoFixHigh
                AppTab.COLLECTION -> if (selected) Icons.Rounded.Shield else Icons.Outlined.Shield
                AppTab.VIEWPORT -> if (selected) Icons.Rounded.ViewInAr else Icons.Outlined.ViewInAr
                AppTab.CHAT -> if (selected) Icons.Rounded.Forum else Icons.Outlined.Forum
                AppTab.INSPECTOR -> if (selected) Icons.Rounded.AccountTree else Icons.Outlined.AccountTree
            }
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { Icon(icon, contentDescription = tab.label) },
                label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = RigCyan,
                    selectedTextColor = RigCyan,
                    indicatorColor = RigCyan.copy(alpha = 0.14f),
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
            )
        }
    }
}
