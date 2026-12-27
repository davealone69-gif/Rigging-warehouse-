package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ArmoryCollectionStore
import com.example.data.CostumeLayoutMode
import com.example.data.CostumeSheetPresets
import com.example.data.CostumeStylePreset
import com.example.data.ImageScraperClient
import com.example.data.LocalLlmClient
import com.example.data.LocalLlmConfig
import com.example.data.LocalLlmStore
import com.example.data.LocalLlmTestResult
import com.example.data.TermuxOllamaStarter
import com.example.data.RigConversionRepository
import com.example.data.SamplePresets
import com.example.data.db.DiagnosticReportEntity
import com.example.data.db.RigDiagnosticsDatabase
import com.example.data.db.RigKnowledgeRepository
import com.example.data.db.RigLearningRuleEntity
import com.example.engine.DiagnosticSuiteResult
import com.example.engine.ElenithFacialRig
import com.example.engine.MeshBuilder
import com.example.engine.ModelStats
import com.example.engine.ReportedRigIssueTemplate
import com.example.engine.RigBundleExporter
import com.example.engine.RigDiagnosticsEngine
import com.example.engine.RigKnowledgeExporter
import com.example.engine.RigFkSolver
import com.example.engine.RigSerializer
import com.example.engine.WingRigBuilder
import com.example.model.AppTab
import com.example.model.ArmoryFilter
import com.example.model.CameraPreset
import com.example.model.CollectedArmoryItem
import com.example.model.ConversionStage
import com.example.model.FacialExpression
import com.example.model.HeadChatMessage
import com.example.model.InspectorSection
import com.example.model.PosePreset
import com.example.model.RenderMode
import com.example.model.RigCategory
import com.example.model.RigDensity
import com.example.model.RigUiState
import com.example.model.RiggedModel3D
import com.example.model.SampleAsset
import com.example.model.ScrapeResult
import com.example.model.ScrapedImageCandidate
import com.example.model.Vec3
import com.example.model.WingType
import com.example.ui.viewport.CameraOrbitState
import com.example.util.ExportUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

private const val TAG = "RigStudioViewModel"

data class RigStudioScreenState(
    val activeTab: AppTab = AppTab.STUDIO,
    val inspectorSection: InspectorSection = InspectorSection.SKELETON,
    val selectedSample: SampleAsset = SamplePresets.samples.first(),
    val previewBitmap: Bitmap? = null,
    val customImageLabel: String? = null,
    val selectedCategory: RigCategory = RigCategory.HEAD_CLONE,
    val selectedDensity: RigDensity = RigDensity.HEAD_62,
    val rigState: RigUiState = RigUiState.Idle,
    val currentModel: RiggedModel3D? = null,
    val modelStats: ModelStats? = null,
    val selectedJointId: String? = null,
    val poseOverrides: Map<String, Vec3> = emptyMap(),
    val mirrorSymmetry: Boolean = true,
    val activeWingType: WingType = WingType.NONE,
    val activePosePreset: PosePreset = PosePreset.IDLE,
    val isPlayingAnimation: Boolean = true,
    val animationSpeed: Float = 1.0f,
    val renderMode: RenderMode = RenderMode.SHADED,
    val showSkeletonOverlay: Boolean = true,
    val showGrid: Boolean = true,
    val autoRotate: Boolean = false,
    val camera: CameraOrbitState = CameraOrbitState(),
    val chatCamera: CameraOrbitState = CameraOrbitState(yawDeg = 6f, pitchDeg = 3f, distance = 2.15f, targetY = 1.15f),
    val chatMessages: List<HeadChatMessage> = emptyList(),
    val isChatSending: Boolean = false,
    val chatError: String? = null,
    val activeExpression: FacialExpression = FacialExpression.NEUTRAL,
    val beastMorph: Float = 0f,
    val fangExtension: Float = 0f,
    val isSpeaking: Boolean = false,
    val chatVoiceEnabled: Boolean = true,
    val showChatRigOverlay: Boolean = false,
    val selectedCostumeStyle: CostumeStylePreset = CostumeSheetPresets.styles.first(),
    val selectedCostumeLayout: CostumeLayoutMode = CostumeLayoutMode.GHOST_MANNEQUIN,
    val scraperUrlInput: String = "",
    val isScrapingUrl: Boolean = false,
    val scraperError: String? = null,
    val scrapedCandidates: List<ScrapedImageCandidate> = emptyList(),
    val candidateThumbnails: Map<String, Bitmap> = emptyMap(),
    val scraperPreviewBitmap: Bitmap? = null,
    val scraperPreviewLabel: String? = null,
    val selectedCandidateUrl: String? = null,
    val isExtractingArmory: Boolean = false,
    val armoryItems: List<CollectedArmoryItem> = emptyList(),
    val armoryThumbnails: Map<String, Bitmap> = emptyMap(),
    val selectedArmoryFilter: ArmoryFilter = ArmoryFilter.ALL,
    val isDiagnosticsOpen: Boolean = false,
    val isRunningDiagnostics: Boolean = false,
    val latestDiagnostics: DiagnosticSuiteResult? = null,
    val learningRules: List<RigLearningRuleEntity> = emptyList(),
    val diagnosticReports: List<DiagnosticReportEntity> = emptyList(),
    val localLlmConfig: LocalLlmConfig = LocalLlmConfig(),
    val isTestingLocalLlm: Boolean = false,
    val localLlmTestStatus: String? = null,
    val localLlmAutoStartStatus: String? = null,
    val localLlmTestSuccess: Boolean? = null,
    val discoveredLocalModels: List<String> = emptyList(),
    val localLlmModelsReady: Boolean? = null,
    val isExportingZip: Boolean = false,
    val statusMessage: String? = null
)

class RigStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val localLlmStore = LocalLlmStore(application)
    private val repository = RigConversionRepository { localLlmStore.load() }
    private val armoryStore = ArmoryCollectionStore(application)
    private val knowledgeRepository = RigKnowledgeRepository(
        RigDiagnosticsDatabase.getInstance(application).knowledgeDao()
    )
    private val _state = MutableStateFlow(RigStudioScreenState(localLlmConfig = localLlmStore.load()))
    val state: StateFlow<RigStudioScreenState> = _state.asStateFlow()

    private var conversionJob: Job? = null
    private var localLlmMonitorJob: Job? = null
    private var speechTimerJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false

    init {
        selectSample(SamplePresets.samples.first())
        initTts(application)
        loadArmoryCollection()
        initKnowledgeDatabase()
        startLocalLlmMonitoring()
    }

    private fun initTts(app: Application) {
        try {
            tts = TextToSpeech(app) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    tts?.language = Locale.US
                    ttsReady = true
                }
            }.apply {
                setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _state.update { it.copy(isSpeaking = true) }
                    }
                    override fun onDone(utteranceId: String?) {
                        _state.update { it.copy(isSpeaking = false) }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.update { it.copy(isSpeaking = false) }
                    }
                })
            }
        } catch (e: Exception) {
            Log.w(TAG, "TextToSpeech unavailable", e)
        }
    }

    override fun onCleared() {
        super.onCleared()
        speechTimerJob?.cancel()
        localLlmMonitorJob?.cancel()
        tts?.stop()
        tts?.shutdown()
    }

    fun selectTab(tab: AppTab) {
        _state.update { it.copy(activeTab = tab) }
    }

    fun openInspectorSection(section: InspectorSection) {
        _state.update { it.copy(activeTab = AppTab.INSPECTOR, inspectorSection = section) }
    }

    fun setInspectorSection(section: InspectorSection) {
        _state.update { it.copy(inspectorSection = section) }
    }

    fun prepareHeadCloneStudio() {
        val headSample = SamplePresets.samples.firstOrNull { it.suggestedCategory == RigCategory.HEAD_CLONE }
            ?: SamplePresets.samples.first()
        _state.update {
            it.copy(
                activeTab = AppTab.STUDIO,
                selectedCategory = RigCategory.HEAD_CLONE,
                selectedDensity = RigDensity.HEAD_62
            )
        }
        if (_state.value.customImageLabel == null) {
            selectSample(headSample)
        }
    }

    fun selectSample(sample: SampleAsset) {
        viewModelScope.launch {
            val bmp = RigConversionRepository.loadBitmapFromDrawable(getApplication(), sample.drawableRes)
            val suggestedDensity = when {
                sample.suggestedCategory == RigCategory.HEAD_CLONE -> RigDensity.HEAD_62
                sample.suggestedCategory == RigCategory.COSTUME_SHEET -> RigDensity.DETAILED
                _state.value.selectedDensity == RigDensity.HEAD_62 -> RigDensity.STANDARD
                else -> _state.value.selectedDensity
            }
            _state.update {
                it.copy(
                    selectedSample = sample,
                    previewBitmap = bmp,
                    customImageLabel = null,
                    selectedCategory = sample.suggestedCategory,
                    selectedDensity = suggestedDensity,
                    rigState = if (it.rigState is RigUiState.Error) RigUiState.Idle else it.rigState
                )
            }
        }
    }

    fun onUserImagePicked(uri: Uri) {
        viewModelScope.launch {
            val bmp = RigConversionRepository.loadBitmapFromUri(getApplication(), uri)
            if (bmp != null) {
                _state.update {
                    it.copy(
                        previewBitmap = bmp,
                        customImageLabel = "Custom Photo (${bmp.width}×${bmp.height})",
                        rigState = if (it.rigState is RigUiState.Error) RigUiState.Idle else it.rigState
                    )
                }
            } else {
                _state.update {
                    it.copy(statusMessage = "Unable to decode the selected image.")
                }
            }
        }
    }

    fun setCategory(category: RigCategory) {
        _state.update { current ->
            val nextDensity = when {
                category == RigCategory.HEAD_CLONE -> RigDensity.HEAD_62
                category == RigCategory.COSTUME_SHEET -> RigDensity.DETAILED
                current.selectedDensity == RigDensity.HEAD_62 -> RigDensity.STANDARD
                else -> current.selectedDensity
            }
            current.copy(selectedCategory = category, selectedDensity = nextDensity)
        }
    }

    fun selectCostumeStyle(style: CostumeStylePreset) {
        _state.update { it.copy(selectedCostumeStyle = style) }
    }

    fun selectCostumeLayout(layout: CostumeLayoutMode) {
        _state.update { it.copy(selectedCostumeLayout = layout) }
    }

    fun copyCostumeCalloutPrompt() {
        val snapshot = _state.value
        val prompt = CostumeSheetPresets.buildCalloutPrompt(
            snapshot.selectedCostumeStyle,
            snapshot.selectedCostumeLayout
        )
        ExportUtils.copyToClipboard(
            getApplication(),
            "${snapshot.selectedCostumeStyle.name} Callout Prompt",
            prompt
        )
        _state.update {
            it.copy(statusMessage = "Copied ${snapshot.selectedCostumeStyle.name} callout prompt.")
        }
    }

    fun setDensity(density: RigDensity) {
        _state.update { current ->
            val nextCategory = when {
                density == RigDensity.HEAD_62 -> RigCategory.HEAD_CLONE
                current.selectedCategory == RigCategory.HEAD_CLONE -> RigCategory.HUMANOID
                else -> current.selectedCategory
            }
            current.copy(selectedDensity = density, selectedCategory = nextCategory)
        }
    }

    fun startConversion() {
        val snapshot = _state.value
        val bitmap = snapshot.previewBitmap
        if (bitmap == null) {
            _state.update { it.copy(statusMessage = "Pick an image or select a studio sample first.") }
            return
        }

        val isHeadCloneMode = snapshot.selectedCategory == RigCategory.HEAD_CLONE ||
            snapshot.selectedDensity == RigDensity.HEAD_62

        conversionJob?.cancel()
        conversionJob = viewModelScope.launch {
            _state.update {
                it.copy(
                    rigState = RigUiState.Converting(
                        stage = ConversionStage.ANALYZING_SILHOUETTE,
                        detail = if (isHeadCloneMode) "Preparing portrait for 74-joint facial & dental cloning…" else "Preparing image for 3D reconstruction…",
                        streamedChars = 0
                    )
                )
            }
            try {
                val learnedPrompt = knowledgeRepository.buildLearnedPromptBlock(snapshot.selectedCategory)
                val model = if (isHeadCloneMode) {
                    val cloned = repository.cloneHeadFromImage(bitmap) { stage, detail, chars ->
                        _state.update { it.copy(rigState = RigUiState.Converting(stage, detail, chars)) }
                    }
                    // Upgrade cloned portrait with separate upper/lower dental arches, extendable fangs & 3-bone tongue
                    ElenithFacialRig.upgradeToVampireDentalRig(cloned)
                } else {
                    repository.convertImageToRig(
                        bitmap = bitmap,
                        category = snapshot.selectedCategory,
                        density = snapshot.selectedDensity,
                        learnedRulesPrompt = learnedPrompt,
                        onAutoRepairs = { repairList ->
                            viewModelScope.launch {
                                val summary = repairList.take(2).joinToString("; ")
                                knowledgeRepository.recordRiggingProblem(
                                    category = snapshot.selectedCategory.name,
                                    issueType = "AUTO_REPAIR",
                                    problemSummary = "AI rig needed ${repairList.size} repair(s): $summary",
                                    correctionInstruction = "Ensure valid unique joint/part IDs, acyclic parent links, accurate _l/_r mirror pairs, valid #RRGGBB hex colors, and normalized skin weights.",
                                    source = "AUTO_REPAIR"
                                )
                            }
                        }
                    ) { stage, detail, chars ->
                        _state.update { it.copy(rigState = RigUiState.Converting(stage, detail, chars)) }
                    }
                }

                val stats = MeshBuilder.computeStats(model)
                val defaultJoint = if (isHeadCloneMode) {
                    model.jointById("jaw_base")?.id ?: model.jointById("head_root")?.id
                } else {
                    model.joints.firstOrNull {
                        it.name.contains("chest", true) || it.name.contains("spine", true)
                    }?.id ?: model.joints.firstOrNull()?.id
                }

                val targetCenterY = if (isHeadCloneMode) {
                    (stats.heightUnits * 0.62f).coerceIn(0.85f, 1.35f)
                } else {
                    (stats.heightUnits * 0.5f).coerceIn(0.45f, 1.15f)
                }

                _state.update {
                    it.copy(
                        rigState = RigUiState.Success(model),
                        currentModel = model,
                        modelStats = stats,
                        selectedJointId = defaultJoint,
                        poseOverrides = emptyMap(),
                        activeWingType = WingRigBuilder.detectWingType(model),
                        activePosePreset = PosePreset.IDLE,
                        isPlayingAnimation = true,
                        renderMode = RenderMode.SHADED,
                        showSkeletonOverlay = !isHeadCloneMode,
                        activeExpression = if (isHeadCloneMode) FacialExpression.HAPPY else FacialExpression.NEUTRAL,
                        beastMorph = 0f,
                        fangExtension = 0f,
                        chatMessages = if (isHeadCloneMode) emptyList() else it.chatMessages,
                        chatError = null,
                        camera = CameraOrbitState(
                            yawDeg = if (isHeadCloneMode) 10f else 22f,
                            pitchDeg = if (isHeadCloneMode) 5f else 12f,
                            distance = if (isHeadCloneMode) 2.95f else 3.7f,
                            targetY = targetCenterY
                        ),
                        chatCamera = CameraOrbitState(
                            yawDeg = 6f,
                            pitchDeg = 3f,
                            distance = 2.05f,
                            targetY = targetCenterY
                        ),
                        activeTab = if (isHeadCloneMode) AppTab.CHAT else AppTab.VIEWPORT,
                        statusMessage = "Rigged ${model.title} • ${stats.jointCount} bones, ${stats.triangleCount} tris"
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image-to-3D conversion timed out", e)
                knowledgeRepository.recordRiggingProblem(
                    category = snapshot.selectedCategory.name,
                    issueType = "TIMEOUT",
                    problemSummary = "AI 3D conversion timed out (${snapshot.selectedDensity.label})",
                    correctionInstruction = "Keep bone IDs and part descriptions concise so the full JSON skeleton completes quickly without exceeding the output budget.",
                    source = "AUTO_REPAIR"
                )
                _state.update {
                    it.copy(
                        rigState = RigUiState.Error(
                            "3D conversion timed out. Please try again with a clearer image or Standard density."
                        )
                    )
                }
            } catch (e: CancellationException) {
                _state.update { it.copy(rigState = RigUiState.Idle) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image-to-3D conversion failed", e)
                knowledgeRepository.recordRiggingProblem(
                    category = snapshot.selectedCategory.name,
                    issueType = "CONVERSION_ERROR",
                    problemSummary = e.localizedMessage?.take(80) ?: "Invalid or incomplete rig JSON returned",
                    correctionInstruction = "Always emit valid JSON matching the schema with at least one root joint (parentId = null) and valid meshPart jointId references.",
                    source = "AUTO_REPAIR"
                )
                _state.update {
                    it.copy(
                        rigState = RigUiState.Error(
                            e.localizedMessage ?: "Failed to convert image into a 3D rigged model."
                        )
                    )
                }
            }
        }
    }

    fun cancelConversion() {
        conversionJob?.cancel()
        _state.update { it.copy(rigState = RigUiState.Idle) }
    }

    fun selectJoint(jointId: String) {
        _state.update { it.copy(selectedJointId = jointId) }
    }

    fun setJointRotation(jointId: String, rotation: Vec3) {
        val model = _state.value.currentModel ?: return
        val joint = model.jointById(jointId) ?: return
        val clamped = Vec3(
            rotation.x.coerceIn(joint.dofMin.x, joint.dofMax.x),
            rotation.y.coerceIn(joint.dofMin.y, joint.dofMax.y),
            rotation.z.coerceIn(joint.dofMin.z, joint.dofMax.z)
        )
        _state.update { current ->
            val updated = current.poseOverrides.toMutableMap()
            updated[jointId] = clamped
            if (current.mirrorSymmetry && joint.mirrorId != null) {
                val mirrorJoint = model.jointById(joint.mirrorId)
                if (mirrorJoint != null) {
                    updated[mirrorJoint.id] = Vec3(
                        clamped.x.coerceIn(mirrorJoint.dofMin.x, mirrorJoint.dofMax.x),
                        (-clamped.y).coerceIn(mirrorJoint.dofMin.y, mirrorJoint.dofMax.y),
                        (-clamped.z).coerceIn(mirrorJoint.dofMin.z, mirrorJoint.dofMax.z)
                    )
                }
            }
            current.copy(
                poseOverrides = updated,
                activePosePreset = if (current.activePosePreset.animated) current.activePosePreset else PosePreset.T_POSE
            )
        }
    }

    fun resetSelectedJointPose() {
        val id = _state.value.selectedJointId ?: return
        _state.update { current ->
            val updated = current.poseOverrides.toMutableMap()
            updated.remove(id)
            if (current.mirrorSymmetry) {
                current.currentModel?.jointById(id)?.mirrorId?.let { updated.remove(it) }
            }
            current.copy(poseOverrides = updated)
        }
    }

    fun resetAllPoses() {
        _state.update {
            it.copy(
                poseOverrides = emptyMap(),
                activePosePreset = PosePreset.T_POSE,
                activeExpression = FacialExpression.NEUTRAL,
                isPlayingAnimation = false
            )
        }
    }

    fun toggleMirrorSymmetry() {
        _state.update { it.copy(mirrorSymmetry = !it.mirrorSymmetry) }
    }

    fun setRenderMode(mode: RenderMode) {
        _state.update { it.copy(renderMode = mode) }
    }

    fun setPosePreset(preset: PosePreset) {
        _state.update {
            it.copy(
                activePosePreset = preset,
                isPlayingAnimation = preset.animated
            )
        }
    }

    fun attachOrTransformWings(wingType: WingType) {
        val current = _state.value.currentModel
        val updatedModel = if (current == null) {
            if (wingType == WingType.NONE) return
            WingRigBuilder.buildStandaloneWingRig(wingType)
        } else {
            WingRigBuilder.attachOrTransformWings(current, wingType)
        }
        val stats = MeshBuilder.computeStats(updatedModel)
        val hasWings = wingType != WingType.NONE
        val defaultJoint = if (hasWings) {
            updatedModel.jointById("wing_root_l")?.id ?: updatedModel.joints.firstOrNull()?.id
        } else {
            updatedModel.joints.firstOrNull {
                it.name.contains("chest", true) || it.name.contains("spine", true)
            }?.id ?: updatedModel.joints.firstOrNull()?.id
        }
        val nextPose = when {
            hasWings && _state.value.activePosePreset !in listOf(PosePreset.WING_FOLD, PosePreset.WING_SPREAD, PosePreset.WING_FLAP) ->
                PosePreset.WING_FLAP
            !hasWings && _state.value.activePosePreset in listOf(PosePreset.WING_FOLD, PosePreset.WING_SPREAD, PosePreset.WING_FLAP) ->
                PosePreset.IDLE
            else -> _state.value.activePosePreset
        }
        _state.update {
            it.copy(
                rigState = RigUiState.Success(updatedModel),
                currentModel = updatedModel,
                modelStats = stats,
                activeWingType = wingType,
                selectedJointId = defaultJoint,
                activePosePreset = nextPose,
                isPlayingAnimation = nextPose.animated,
                activeTab = AppTab.VIEWPORT,
                camera = if (current == null || (it.activeWingType == WingType.NONE && hasWings)) {
                    CameraOrbitState(
                        yawDeg = 165f,
                        pitchDeg = 12f,
                        distance = 4.6f,
                        targetY = (stats.heightUnits * 0.56f).coerceIn(0.65f, 1.35f)
                    )
                } else {
                    it.camera
                },
                statusMessage = when {
                    wingType == WingType.NONE -> "Removed wing skeleton from ${updatedModel.title}."
                    current == null -> "Spawned ${wingType.label} wing harness (${stats.jointCount} bones)."
                    else -> "Attached ${wingType.label} wings to ${updatedModel.title} (${stats.jointCount} bones)."
                }
            )
        }
    }

    fun togglePlayAnimation() {
        _state.update { current ->
            val nextPreset = if (!current.isPlayingAnimation && !current.activePosePreset.animated) {
                PosePreset.IDLE
            } else {
                current.activePosePreset
            }
            current.copy(
                isPlayingAnimation = !current.isPlayingAnimation,
                activePosePreset = nextPreset
            )
        }
    }

    fun cycleAnimationSpeed() {
        val speeds = listOf(0.5f, 1.0f, 1.5f, 2.0f)
        val current = _state.value.animationSpeed
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        val next = speeds[(idx + 1) % speeds.size]
        _state.update { it.copy(animationSpeed = next) }
    }

    fun toggleSkeletonOverlay() {
        _state.update { it.copy(showSkeletonOverlay = !it.showSkeletonOverlay) }
    }

    fun toggleGrid() {
        _state.update { it.copy(showGrid = !it.showGrid) }
    }

    fun toggleAutoRotate() {
        _state.update { it.copy(autoRotate = !it.autoRotate) }
    }

    fun orbitCamera(yawDelta: Float, pitchDelta: Float, zoomFactor: Float) {
        _state.update { current ->
            val c = current.camera
            current.copy(
                autoRotate = false,
                camera = c.copy(
                    yawDeg = c.yawDeg + yawDelta,
                    pitchDeg = (c.pitchDeg + pitchDelta).coerceIn(-55f, 75f),
                    distance = (c.distance / zoomFactor.coerceIn(0.6f, 1.6f)).coerceIn(1.5f, 7.2f)
                )
            )
        }
    }

    fun orbitChatCamera(yawDelta: Float, pitchDelta: Float, zoomFactor: Float) {
        _state.update { current ->
            val c = current.chatCamera
            current.copy(
                chatCamera = c.copy(
                    yawDeg = (c.yawDeg + yawDelta).coerceIn(-48f, 48f),
                    pitchDeg = (c.pitchDeg + pitchDelta).coerceIn(-25f, 35f),
                    distance = (c.distance / zoomFactor.coerceIn(0.7f, 1.5f)).coerceIn(1.45f, 3.6f)
                )
            )
        }
    }

    fun resetChatCamera() {
        val h = _state.value.modelStats?.heightUnits ?: 1.85f
        _state.update {
            it.copy(
                chatCamera = CameraOrbitState(
                    yawDeg = 6f,
                    pitchDeg = 3f,
                    distance = 2.05f,
                    targetY = (h * 0.62f).coerceIn(0.85f, 1.35f)
                )
            )
        }
    }

    fun toggleChatRigOverlay() {
        _state.update { it.copy(showChatRigOverlay = !it.showChatRigOverlay) }
    }

    fun toggleChatVoice() {
        _state.update { current ->
            val next = !current.chatVoiceEnabled
            if (!next) tts?.stop()
            current.copy(chatVoiceEnabled = next, isSpeaking = if (!next) false else current.isSpeaking)
        }
    }

    fun setExpression(expression: FacialExpression) {
        _state.update { it.copy(activeExpression = expression, isPlayingAnimation = true, activePosePreset = PosePreset.IDLE) }
    }

    fun setBeastMorph(value: Float) {
        _state.update {
            it.copy(
                beastMorph = value.coerceIn(0f, 1f),
                isPlayingAnimation = true,
                activePosePreset = if (it.activePosePreset == PosePreset.T_POSE) PosePreset.IDLE else it.activePosePreset
            )
        }
    }

    fun setFangExtension(value: Float) {
        _state.update {
            it.copy(
                fangExtension = value.coerceIn(0f, 1f),
                isPlayingAnimation = true
            )
        }
    }

    fun resetBeastMorphs() {
        _state.update {
            it.copy(
                beastMorph = 0f,
                fangExtension = 0f,
                activeExpression = FacialExpression.NEUTRAL,
                statusMessage = "Reset facial morphs to normal state."
            )
        }
    }

    fun loadElenithVampireRig() {
        val elenith = ElenithFacialRig.buildElenith()
        val stats = MeshBuilder.computeStats(elenith)
        val targetCenterY = (stats.heightUnits * 0.62f).coerceIn(0.85f, 1.35f)
        _state.update {
            it.copy(
                rigState = RigUiState.Success(elenith),
                currentModel = elenith,
                modelStats = stats,
                selectedJointId = "upper_fang_l",
                poseOverrides = emptyMap(),
                activeWingType = WingRigBuilder.detectWingType(elenith),
                activePosePreset = PosePreset.IDLE,
                isPlayingAnimation = true,
                activeExpression = FacialExpression.VAMPIRE_GRIN,
                beastMorph = 0f,
                fangExtension = 0.25f,
                showChatRigOverlay = false,
                chatMessages = emptyList(),
                chatError = null,
                chatCamera = CameraOrbitState(
                    yawDeg = 8f,
                    pitchDeg = 3f,
                    distance = 2.02f,
                    targetY = targetCenterY
                ),
                camera = CameraOrbitState(
                    yawDeg = 12f,
                    pitchDeg = 4f,
                    distance = 2.85f,
                    targetY = targetCenterY
                ),
                activeTab = AppTab.CHAT,
                statusMessage = "Loaded Elenith (${stats.jointCount} facial rigs • 52 ARKit + 23 vampire morphs)."
            )
        }
    }

    fun upgradeActiveHeadToVampireDental() {
        val current = _state.value.currentModel ?: return
        val upgraded = ElenithFacialRig.upgradeToVampireDentalRig(current)
        if (upgraded === current) {
            _state.update { it.copy(statusMessage = "${current.title} already has the dental & fang rig.") }
            return
        }
        val stats = MeshBuilder.computeStats(upgraded)
        _state.update {
            it.copy(
                rigState = RigUiState.Success(upgraded),
                currentModel = upgraded,
                modelStats = stats,
                selectedJointId = "upper_fang_l",
                statusMessage = "Upgraded ${upgraded.title} to ${stats.jointCount} dental & facial joints."
            )
        }
    }

    fun sendChatMessage(text: String) {
        val trimmed = text.trim()
        val model = _state.value.currentModel ?: return
        if (trimmed.isEmpty() || _state.value.isChatSending) return

        val userMsg = HeadChatMessage(UUID.randomUUID().toString(), isUser = true, text = trimmed)
        val historySnapshot = _state.value.chatMessages
        _state.update {
            it.copy(
                chatMessages = it.chatMessages + userMsg,
                isChatSending = true,
                chatError = null,
                activeExpression = FacialExpression.THINKING,
                isPlayingAnimation = true,
                activePosePreset = PosePreset.IDLE
            )
        }

        viewModelScope.launch {
            try {
                val llmConfig = _state.value.localLlmConfig
                val usingLocalLlm = llmConfig.isReadyForChat()
                val (reply, expr) = if (usingLocalLlm) {
                    val kbContext = if (llmConfig.includeKnowledgeContext) {
                        knowledgeRepository.buildLearnedPromptBlock(RigCategory.HEAD_CLONE)
                    } else {
                        ""
                    }
                    LocalLlmClient.sendChatReply(
                        config = llmConfig,
                        model = model,
                        history = historySnapshot,
                        userMessage = trimmed,
                        knowledgeContext = kbContext
                    )
                } else {
                    repository.sendHeadChatReply(model, historySnapshot, trimmed)
                }
                val engineLabel = if (usingLocalLlm) "LOCAL LLM • ${llmConfig.displayModelName()}" else ""
                val botMsg = HeadChatMessage(
                    id = UUID.randomUUID().toString(),
                    isUser = false,
                    text = reply,
                    expression = expr,
                    engineTag = engineLabel
                )
                _state.update {
                    it.copy(
                        chatMessages = it.chatMessages + botMsg,
                        isChatSending = false,
                        activeExpression = expr
                    )
                }
                triggerLipSyncSpeech(reply)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Close-up chat failed", e)
                val isLocal = _state.value.localLlmConfig.isReadyForChat()
                val msg = if (isLocal) {
                    "Local AI unavailable: ${e.localizedMessage ?: "check the local Ollama server, model and connection settings"}."
                } else {
                    e.localizedMessage ?: "Failed to generate reply."
                }
                _state.update {
                    it.copy(
                        isChatSending = false,
                        activeExpression = FacialExpression.SAD,
                        chatError = msg
                    )
                }
            }
        }
    }

    private fun triggerLipSyncSpeech(reply: String) {
        speechTimerJob?.cancel()
        val estimatedDurationMs = (reply.length * 62L).coerceIn(1400L, 7500L)
        _state.update { it.copy(isSpeaking = true, isPlayingAnimation = true) }

        if (_state.value.chatVoiceEnabled && ttsReady) {
            tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
        }
        speechTimerJob = viewModelScope.launch {
            delay(estimatedDurationMs)
            _state.update { it.copy(isSpeaking = false) }
        }
    }

    fun advanceTurntable(deltaSec: Float) {
        _state.update { current ->
            if (!current.autoRotate) current
            else current.copy(camera = current.camera.copy(yawDeg = current.camera.yawDeg + deltaSec * 24f))
        }
    }

    fun snapCameraPreset(preset: CameraPreset) {
        val h = _state.value.modelStats?.heightUnits ?: 1.85f
        val isHead = _state.value.currentModel?.let { it.category.contains("head", true) || it.joints.size >= 58 } == true
        val baseDist = if (isHead) 2.95f else 3.7f
        val targetY = (h * if (isHead) 0.62f else 0.5f).coerceIn(0.45f, 1.35f)
        _state.update {
            it.copy(
                autoRotate = false,
                camera = CameraOrbitState(
                    yawDeg = preset.yawDeg,
                    pitchDeg = preset.pitchDeg,
                    distance = (baseDist * preset.distanceFactor).coerceIn(1.5f, 7.2f),
                    targetY = targetY
                )
            )
        }
    }

    fun resetCamera() {
        val h = _state.value.modelStats?.heightUnits ?: 1.85f
        val isHead = _state.value.currentModel?.let { it.category.contains("head", true) || it.joints.size >= 58 } == true
        _state.update {
            it.copy(
                autoRotate = false,
                camera = CameraOrbitState(
                    yawDeg = if (isHead) 10f else 22f,
                    pitchDeg = if (isHead) 5f else 12f,
                    distance = if (isHead) 2.95f else 3.7f,
                    targetY = (h * if (isHead) 0.62f else 0.5f).coerceIn(0.45f, 1.35f)
                )
            )
        }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    fun exportWavefrontObj(timeSec: Float) {
        val snapshot = _state.value
        val model = snapshot.currentModel ?: return
        val pose = RigFkSolver.solve(
            model = model,
            manualRotations = snapshot.poseOverrides,
            preset = snapshot.activePosePreset,
            timeSec = timeSec,
            expression = snapshot.activeExpression,
            speechAmplitude = 0f,
            beastMorph = snapshot.beastMorph,
            fangExtension = snapshot.fangExtension
        )
        val objText = MeshBuilder.exportToWavefrontObj(model, pose)
        val ok = ExportUtils.shareFile(
            context = getApplication(),
            fileName = ExportUtils.sanitizeFileName(model.title, "obj"),
            content = objText,
            mimeType = "text/plain",
            chooserTitle = "Export 3D Mesh (.obj)"
        )
        _state.update {
            it.copy(statusMessage = if (ok) "OBJ mesh ready to share." else "Export failed.")
        }
    }

    fun exportRigJson() {
        val snapshot = _state.value
        val model = snapshot.currentModel ?: return
        val json = RigSerializer.exportRigToJson(model, snapshot.poseOverrides)
        val ok = ExportUtils.shareFile(
            context = getApplication(),
            fileName = ExportUtils.sanitizeFileName(model.title, "rig.json"),
            content = json,
            mimeType = "application/json",
            chooserTitle = "Export Skeleton & Rig (.json)"
        )
        _state.update {
            it.copy(statusMessage = if (ok) "Skeleton rig JSON ready to share." else "Export failed.")
        }
    }

    fun copyRigJson() {
        val snapshot = _state.value
        val model = snapshot.currentModel ?: return
        val json = RigSerializer.exportRigToJson(model, snapshot.poseOverrides)
        ExportUtils.copyToClipboard(getApplication(), "${model.title} Rig JSON", json)
        _state.update { it.copy(statusMessage = "Copied rig JSON to clipboard.") }
    }

    // ---- Armory Collection & Image Scraper ----

    private fun loadArmoryCollection() {
        viewModelScope.launch {
            val items = armoryStore.loadAll()
            val thumbs = mutableMapOf<String, Bitmap>()
            items.forEach { item ->
                armoryStore.loadThumbnail(item.thumbnailPath)?.let { bmp ->
                    thumbs[item.id] = bmp
                }
            }
            _state.update { it.copy(armoryItems = items, armoryThumbnails = thumbs) }
        }
    }

    fun updateScraperUrl(url: String) {
        _state.update { it.copy(scraperUrlInput = url, scraperError = null) }
    }

    fun setArmoryFilter(filter: ArmoryFilter) {
        _state.update { it.copy(selectedArmoryFilter = filter) }
    }

    fun fetchImagesFromUrl() {
        val rawUrl = _state.value.scraperUrlInput.trim()
        if (rawUrl.isEmpty()) {
            _state.update { it.copy(scraperError = "Paste an image URL or webpage URL first.") }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    isScrapingUrl = true,
                    scraperError = null,
                    scrapedCandidates = emptyList(),
                    candidateThumbnails = emptyMap()
                )
            }
            try {
                when (val result = ImageScraperClient.fetchFromUrl(rawUrl)) {
                    is ScrapeResult.DirectImage -> {
                        val hostLabel = runCatching { android.net.Uri.parse(result.url).host }.getOrNull() ?: "Web image"
                        _state.update {
                            it.copy(
                                isScrapingUrl = false,
                                scraperPreviewBitmap = result.bitmap,
                                scraperPreviewLabel = hostLabel,
                                statusMessage = "Loaded image from $hostLabel"
                            )
                        }
                    }

                    is ScrapeResult.WebPageImages -> {
                        val hostLabel = runCatching { android.net.Uri.parse(result.pageUrl).host }.getOrNull() ?: "Web page"
                        _state.update {
                            it.copy(
                                isScrapingUrl = false,
                                scrapedCandidates = result.candidates,
                                statusMessage = "Found ${result.candidates.size} images on $hostLabel"
                            )
                        }
                        // Preload up to 8 candidate thumbnails asynchronously
                        result.candidates.take(8).forEach { candidate ->
                            launch {
                                val bmp = runCatching { ImageScraperClient.downloadBitmap(candidate.url) }.getOrNull()
                                if (bmp != null) {
                                    _state.update { cur ->
                                        val nextThumbs = cur.candidateThumbnails + (candidate.url to bmp)
                                        val shouldAutoSelect = cur.scraperPreviewBitmap == null
                                        cur.copy(
                                            candidateThumbnails = nextThumbs,
                                            scraperPreviewBitmap = if (shouldAutoSelect) bmp else cur.scraperPreviewBitmap,
                                            scraperPreviewLabel = if (shouldAutoSelect) candidate.label else cur.scraperPreviewLabel,
                                            selectedCandidateUrl = if (shouldAutoSelect) candidate.url else cur.selectedCandidateUrl
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "URL image scrape failed", e)
                _state.update {
                    it.copy(
                        isScrapingUrl = false,
                        scraperError = e.localizedMessage ?: "Unable to fetch images from that URL."
                    )
                }
            }
        }
    }

    fun selectScrapedCandidate(candidate: ScrapedImageCandidate) {
        val cached = _state.value.candidateThumbnails[candidate.url]
        if (cached != null) {
            _state.update {
                it.copy(
                    scraperPreviewBitmap = cached,
                    scraperPreviewLabel = candidate.label,
                    selectedCandidateUrl = candidate.url,
                    scraperError = null
                )
            }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isScrapingUrl = true, scraperError = null) }
            try {
                val bmp = ImageScraperClient.downloadBitmap(candidate.url)
                _state.update { cur ->
                    cur.copy(
                        isScrapingUrl = false,
                        candidateThumbnails = cur.candidateThumbnails + (candidate.url to bmp),
                        scraperPreviewBitmap = bmp,
                        scraperPreviewLabel = candidate.label,
                        selectedCandidateUrl = candidate.url
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isScrapingUrl = false,
                        scraperError = e.localizedMessage ?: "Could not download that image."
                    )
                }
            }
        }
    }

    fun onScraperImagePicked(uri: Uri) {
        viewModelScope.launch {
            val bmp = RigConversionRepository.loadBitmapFromUri(getApplication(), uri)
            if (bmp != null) {
                _state.update {
                    it.copy(
                        scraperPreviewBitmap = bmp,
                        scraperPreviewLabel = "Uploaded Photo",
                        scraperError = null
                    )
                }
            } else {
                _state.update { it.copy(scraperError = "Unable to decode the selected image.") }
            }
        }
    }

    fun loadSampleIntoScraper(sample: SampleAsset) {
        viewModelScope.launch {
            val bmp = RigConversionRepository.loadBitmapFromDrawable(getApplication(), sample.drawableRes)
            if (bmp != null) {
                _state.update {
                    it.copy(
                        scraperPreviewBitmap = bmp,
                        scraperPreviewLabel = sample.title,
                        scraperError = null
                    )
                }
            }
        }
    }

    fun extractAndCollectCurrentPreview() {
        val bmp = _state.value.scraperPreviewBitmap
        val label = _state.value.scraperPreviewLabel ?: "Imported Image"
        if (bmp == null) {
            _state.update { it.copy(scraperError = "Fetch an image URL, pick a photo, or tap a bundled armor sheet first.") }
            return
        }
        extractAndSaveBitmap(bmp, label)
    }

    fun collectCurrentStudioImage() {
        val snapshot = _state.value
        val bmp = snapshot.previewBitmap ?: run {
            _state.update { it.copy(statusMessage = "Select an image first to add it to your collection.") }
            return
        }
        val label = snapshot.customImageLabel ?: snapshot.selectedSample.title
        _state.update {
            it.copy(
                activeTab = AppTab.COLLECTION,
                scraperPreviewBitmap = bmp,
                scraperPreviewLabel = label,
                scraperError = null
            )
        }
        extractAndSaveBitmap(bmp, label)
    }

    private fun extractAndSaveBitmap(bitmap: Bitmap, sourceLabel: String) {
        if (_state.value.isExtractingArmory || bitmap.isRecycled) return
        viewModelScope.launch {
            _state.update { it.copy(isExtractingArmory = true, scraperError = null) }
            try {
                val extracted = repository.extractArmoryItemFromImage(bitmap, sourceLabel)
                val saved = armoryStore.saveItem(extracted, bitmap)
                // Keep only the persisted 512px thumbnail in Compose state. Retaining the
                // full source bitmap here kept every collected original alive in memory.
                val thumbnail = armoryStore.loadThumbnail(saved.thumbnailPath)
                    ?: throw IllegalStateException("The item was saved, but its thumbnail could not be reopened.")
                _state.update { cur ->
                    cur.copy(
                        isExtractingArmory = false,
                        previewBitmap = thumbnail,
                        scraperPreviewBitmap = thumbnail,
                        candidateThumbnails = emptyMap(),
                        scrapedCandidates = emptyList(),
                        selectedCandidateUrl = null,
                        armoryItems = listOf(saved) + cur.armoryItems.filterNot { it.id == saved.id },
                        armoryThumbnails = cur.armoryThumbnails + (saved.id to thumbnail),
                        selectedArmoryFilter = ArmoryFilter.ALL,
                        statusMessage = "Collected ${saved.title} (${saved.pieces.size} pieces)"
                    )
                }
            } catch (e: CancellationException) {
                _state.update { it.copy(isExtractingArmory = false) }
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Armor/clothing extraction failed", e)
                _state.update {
                    it.copy(
                        isExtractingArmory = false,
                        scraperError = e.localizedMessage ?: "Failed to extract clothing or armor details."
                    )
                }
            }
        }
    }

    fun rigCollectedItemInStudio(item: CollectedArmoryItem) {
        val bmp = _state.value.armoryThumbnails[item.id]
        if (bmp == null) {
            viewModelScope.launch {
                val loaded = armoryStore.loadThumbnail(item.thumbnailPath)
                if (loaded != null) {
                    _state.update { cur ->
                        cur.copy(
                            armoryThumbnails = cur.armoryThumbnails + (item.id to loaded),
                            previewBitmap = loaded,
                            customImageLabel = item.title,
                            selectedCategory = RigCategory.COSTUME_SHEET,
                            selectedDensity = RigDensity.DETAILED,
                            activeTab = AppTab.STUDIO,
                            statusMessage = "Loaded ${item.title} into Studio"
                        )
                    }
                } else {
                    _state.update { it.copy(statusMessage = "Saved image file missing for ${item.title}.") }
                }
            }
            return
        }
        _state.update {
            it.copy(
                previewBitmap = bmp,
                customImageLabel = item.title,
                selectedCategory = RigCategory.COSTUME_SHEET,
                selectedDensity = RigDensity.DETAILED,
                activeTab = AppTab.STUDIO,
                statusMessage = "Loaded ${item.title} into Studio"
            )
        }
    }

    fun copyCollectedItemPrompt(item: CollectedArmoryItem) {
        val prompt = item.calloutPrompt.ifBlank {
            "Full outfit callout sheet, ghost-mannequin 3D render isolated on pure #FFFFFF white background. ${item.title} (${item.styleTag}): ${item.summary}"
        }
        ExportUtils.copyToClipboard(getApplication(), "${item.title} Callout Prompt", prompt)
        _state.update { it.copy(statusMessage = "Copied ${item.title} prompt.") }
    }

    fun deleteCollectedItem(id: String) {
        viewModelScope.launch {
            val remaining = armoryStore.deleteItem(id)
            _state.update { cur ->
                cur.copy(
                    armoryItems = remaining,
                    armoryThumbnails = cur.armoryThumbnails - id,
                    statusMessage = "Removed item from collection."
                )
            }
        }
    }

    // ---- Built-in Diagnostics, Auto-Repair & AI Knowledge Database ----

    private fun initKnowledgeDatabase() {
        viewModelScope.launch {
            knowledgeRepository.ensureBaselineRules()
        }
        viewModelScope.launch {
            knowledgeRepository.allRules.collect { rules ->
                _state.update { it.copy(learningRules = rules) }
            }
        }
        viewModelScope.launch {
            knowledgeRepository.recentReports.collect { reports ->
                _state.update { it.copy(diagnosticReports = reports) }
            }
        }
    }

    fun openDiagnostics() {
        _state.update { it.copy(isDiagnosticsOpen = true) }
    }

    fun closeDiagnostics() {
        _state.update { it.copy(isDiagnosticsOpen = false) }
    }

    fun runDiagnosticsAndRepair() {
        if (_state.value.isRunningDiagnostics) return
        viewModelScope.launch {
            _state.update { it.copy(isRunningDiagnostics = true) }
            try {
                val result = RigDiagnosticsEngine.runFullDiagnostics(
                    context = getApplication(),
                    activeModel = _state.value.currentModel,
                    knowledgeRepository = knowledgeRepository,
                    armoryStore = armoryStore,
                    localLlmConfig = _state.value.localLlmConfig
                )
                _state.update { cur ->
                    val updatedModel = result.repairedModel ?: cur.currentModel
                    val updatedStats = result.repairedModel?.let { MeshBuilder.computeStats(it) } ?: cur.modelStats
                    val prunedIds = result.prunedOrphanArmoryIds.toSet()
                    cur.copy(
                        isRunningDiagnostics = false,
                        latestDiagnostics = result,
                        currentModel = updatedModel,
                        modelStats = updatedStats,
                        armoryItems = if (prunedIds.isEmpty()) cur.armoryItems else cur.armoryItems.filterNot { it.id in prunedIds },
                        armoryThumbnails = if (prunedIds.isEmpty()) cur.armoryThumbnails else cur.armoryThumbnails - prunedIds,
                        statusMessage = "Diagnostics: ${result.summaryText}"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Diagnostics run failed", e)
                _state.update {
                    it.copy(
                        isRunningDiagnostics = false,
                        statusMessage = "Diagnostics failed: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    fun reportRiggingIssue(template: ReportedRigIssueTemplate) {
        val category = _state.value.currentModel?.category?.uppercase() ?: _state.value.selectedCategory.name
        viewModelScope.launch {
            knowledgeRepository.recordRiggingProblem(
                category = when {
                    category.contains("COSTUME") || category.contains("ARMOR") -> "COSTUME_SHEET"
                    category.contains("HEAD") -> "HEAD_CLONE"
                    category.contains("QUAD") -> "QUADRUPED"
                    category.contains("MECH") -> "MECH"
                    else -> "ALL"
                },
                issueType = template.issueType,
                problemSummary = template.summary,
                correctionInstruction = template.correction,
                source = "USER_REPORT"
            )
            _state.update {
                it.copy(statusMessage = "Saved '${template.label}' rule to AI Knowledge DB.")
            }
        }
    }

    fun addCustomLearningRule(problemSummary: String, correctionInstruction: String) {
        val prob = problemSummary.trim()
        val corr = correctionInstruction.trim()
        if (prob.isEmpty() || corr.isEmpty()) {
            _state.update { it.copy(statusMessage = "Enter both a rigging problem and its fix rule.") }
            return
        }
        viewModelScope.launch {
            knowledgeRepository.recordRiggingProblem(
                category = _state.value.selectedCategory.name,
                issueType = "CUSTOM",
                problemSummary = prob,
                correctionInstruction = corr,
                source = "USER_REPORT"
            )
            _state.update { it.copy(statusMessage = "Added custom rigging rule to AI Knowledge DB.") }
        }
    }

    fun toggleLearningRule(id: Long, active: Boolean) {
        viewModelScope.launch {
            knowledgeRepository.toggleRule(id, active)
        }
    }

    fun deleteLearningRule(id: Long) {
        viewModelScope.launch {
            knowledgeRepository.deleteRule(id)
            _state.update { it.copy(statusMessage = "Deleted rule from AI Knowledge DB.") }
        }
    }

    fun exportDiagnosticReport() {
        val latest = _state.value.latestDiagnostics
        val json = latest?.reportJson ?: _state.value.diagnosticReports.firstOrNull()?.detailsJson
        if (json.isNullOrBlank()) {
            _state.update { it.copy(statusMessage = "Run diagnostics first to generate a report.") }
            return
        }
        val ok = ExportUtils.shareFile(
            context = getApplication(),
            fileName = "rigforge_diagnostics_report.json",
            content = json,
            mimeType = "application/json",
            chooserTitle = "Share Diagnostics Report"
        )
        _state.update {
            it.copy(statusMessage = if (ok) "Diagnostic report ready to share." else "Export failed.")
        }
    }

    fun exportKnowledgeDbJson() {
        val snapshot = _state.value
        val json = RigKnowledgeExporter.buildKnowledgeJson(
            rules = snapshot.learningRules,
            reports = snapshot.diagnosticReports
        )
        val ok = ExportUtils.shareFile(
            context = getApplication(),
            fileName = "rigforge_knowledge_db.json",
            content = json,
            mimeType = "application/json",
            chooserTitle = "Export AI Knowledge DB (.json)"
        )
        _state.update {
            it.copy(statusMessage = if (ok) "Knowledge DB JSON ready to share." else "Export failed.")
        }
    }

    fun exportAgentSkillMarkdown() {
        val snapshot = _state.value
        val md = RigKnowledgeExporter.buildAgentSkillMarkdown(
            rules = snapshot.learningRules,
            reports = snapshot.diagnosticReports
        )
        val ok = ExportUtils.shareFile(
            context = getApplication(),
            fileName = "rigforge_agent_skill.md",
            content = md,
            mimeType = "text/markdown",
            chooserTitle = "Export Agent Skill Pack (.md)"
        )
        _state.update {
            it.copy(statusMessage = if (ok) "Agent Skill Pack (.md) ready to share." else "Export failed.")
        }
    }

    fun copyKnowledgeDbJson() {
        val snapshot = _state.value
        val json = RigKnowledgeExporter.buildKnowledgeJson(
            rules = snapshot.learningRules,
            reports = snapshot.diagnosticReports
        )
        ExportUtils.copyToClipboard(getApplication(), "RigForge Knowledge DB", json)
        _state.update {
            it.copy(statusMessage = "Copied ${snapshot.learningRules.size} rigging rule(s) JSON to clipboard.")
        }
    }

    // ---- Plug-In Local LLM Endpoint Configuration ----

    fun saveLocalLlmConfig(draft: LocalLlmConfig) {
        val trimmedUrl = draft.baseUrl.trim()
        val normalizedUrl = if (trimmedUrl.isNotEmpty()) {
            LocalLlmClient.validateAndNormalizeUrl(trimmedUrl).getOrElse { err ->
                _state.update {
                    it.copy(
                        localLlmTestSuccess = false,
                        localLlmTestStatus = err.message ?: "Invalid server URL.",
                        statusMessage = err.message ?: "Invalid Local LLM URL."
                    )
                }
                return
            }
        } else {
            ""
        }

        val cleaned = draft.copy(
            baseUrl = normalizedUrl,
            modelName = draft.modelName.trim(),
            visionModelName = draft.visionModelName.trim(),
            apiKey = draft.apiKey.trim(),
            enabled = draft.enabled && normalizedUrl.isNotBlank()
        )
        localLlmStore.save(cleaned)
        _state.update {
            it.copy(
                localLlmConfig = cleaned,
                localLlmTestStatus = if (cleaned.isReadyForChat()) "Checking saved local AI endpoint…" else null,
                localLlmAutoStartStatus = null,
                localLlmTestSuccess = null,
                discoveredLocalModels = emptyList(),
                localLlmModelsReady = null,
                statusMessage = when {
                    cleaned.isReadyForChat() -> "Saved local AI settings. Checking the server before marking it connected."
                    draft.enabled && normalizedUrl.isBlank() -> "Enter a server URL first to enable Local LLM."
                    else -> "Saved local AI settings. Enable the local endpoint to use rigging and chat."
                }
            )
        }
        if (cleaned.baseUrl.isNotBlank() && cleaned.modelName.isNotBlank()) {
            viewModelScope.launch {
                startOllamaIfLocal(cleaned)
                checkLocalLlmConnection(cleaned)
            }
        }
    }

    fun testLocalLlmConnection(draft: LocalLlmConfig) {
        if (_state.value.isTestingLocalLlm) return
        viewModelScope.launch { checkLocalLlmConnection(draft) }
    }

    private suspend fun checkLocalLlmConnection(config: LocalLlmConfig) {
        if (config.baseUrl.isBlank() || config.modelName.isBlank()) {
            _state.update {
                it.copy(
                    isTestingLocalLlm = false,
                    localLlmTestStatus = "Local AI is disabled or incomplete.",
                    localLlmTestSuccess = false,
                    discoveredLocalModels = emptyList()
                )
            }
            return
        }
        _state.update {
            it.copy(
                isTestingLocalLlm = true,
                localLlmTestStatus = "Checking ${config.baseUrl.trim()}…",
                localLlmTestSuccess = null
            )
        }
        val result = try {
            LocalLlmClient.testConnection(config)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LocalLlmTestResult(
                ok = false,
                latencyMs = 0L,
                message = "Connection check failed: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
        val autoStartStatus = _state.value.localLlmAutoStartStatus
        val displayMessage = if (autoStartStatus.isNullOrBlank()) {
            result.message
        } else {
            "${result.message}\nAuto-start: $autoStartStatus"
        }
        _state.update {
            it.copy(
                isTestingLocalLlm = false,
                localLlmTestStatus = displayMessage,
                localLlmTestSuccess = result.ok,
                discoveredLocalModels = result.discoveredModels,
                localLlmModelsReady = result.modelsReady,
                statusMessage = displayMessage
            )
        }
    }

    private fun startLocalLlmMonitoring() {
        if (localLlmMonitorJob?.isActive == true) return
        localLlmMonitorJob = viewModelScope.launch {
            val initial = _state.value.localLlmConfig
            if (initial.baseUrl.isNotBlank()) {
                startOllamaIfLocal(initial)
            }
            while (true) {
                val current = _state.value.localLlmConfig
                if (current.baseUrl.isNotBlank() && current.modelName.isNotBlank() && !_state.value.isTestingLocalLlm) {
                    checkLocalLlmConnection(current)
                }
                delay(30_000L)
            }
        }
    }

    private suspend fun startOllamaIfLocal(config: LocalLlmConfig) {
        val uri = runCatching { android.net.Uri.parse(config.baseUrl) }.getOrNull() ?: return
        val host = uri.host?.lowercase().orEmpty()
        val isLoopback = host == "127.0.0.1" || host == "localhost" || host == "::1"
        if (!isLoopback || uri.port != 11434) return

        _state.update {
            it.copy(
                localLlmTestStatus = "Starting local Ollama service through Termux…",
                localLlmTestSuccess = null
            )
        }
        val error = TermuxOllamaStarter.start(getApplication())
        _state.update {
            it.copy(localLlmAutoStartStatus = error ?: "Start request accepted by Termux.")
        }
        if (error == null) delay(1_500L)
    }

    fun clearLocalLlmConfig() {
        localLlmStore.clear()
        _state.update {
            it.copy(
                localLlmConfig = LocalLlmConfig(),
                localLlmTestStatus = null,
                localLlmAutoStartStatus = null,
                localLlmTestSuccess = null,
                discoveredLocalModels = emptyList(),
                localLlmModelsReady = null,
                statusMessage = "Cleared local AI settings. Configure Ollama before running AI rigging or chat."
            )
        }
    }

    fun exportBundleZip(timeSec: Float) {
        val snapshot = _state.value
        if (snapshot.isExportingZip) return
        viewModelScope.launch {
            _state.update { it.copy(isExportingZip = true) }
            try {
                val archive = withContext(Dispatchers.IO) {
                    val activeModel = snapshot.currentModel
                    val solvedPose = activeModel?.let { model ->
                        RigFkSolver.solve(
                            model = model,
                            manualRotations = snapshot.poseOverrides,
                            preset = snapshot.activePosePreset,
                            timeSec = timeSec,
                            expression = snapshot.activeExpression,
                            speechAmplitude = 0f,
                            beastMorph = snapshot.beastMorph,
                            fangExtension = snapshot.fangExtension
                        )
                    }
                    RigBundleExporter.buildBundleZip(
                        rules = snapshot.learningRules,
                        reports = snapshot.diagnosticReports,
                        latestDiagnosticsJson = snapshot.latestDiagnostics?.reportJson,
                        activeModel = activeModel,
                        activePose = solvedPose,
                        poseOverrides = snapshot.poseOverrides,
                        armoryItems = snapshot.armoryItems
                    )
                }
                val ok = ExportUtils.shareBinaryFile(
                    context = getApplication(),
                    fileName = archive.fileName,
                    bytes = archive.bytes,
                    mimeType = "application/zip",
                    chooserTitle = "Export RigForge Bundle (.zip)"
                )
                val sizeLabel = RigBundleExporter.formatByteSize(archive.sizeBytes)
                _state.update {
                    it.copy(
                        isExportingZip = false,
                        statusMessage = if (ok) {
                            "Packed ${archive.entryCount} files ($sizeLabel) into ${archive.fileName}."
                        } else {
                            "Unable to open share sheet for ZIP archive."
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to build ZIP bundle", e)
                _state.update {
                    it.copy(
                        isExportingZip = false,
                        statusMessage = "ZIP export failed: ${e.localizedMessage ?: "unexpected error"}"
                    )
                }
            }
        }
    }
}
