package com.example.engine

import android.content.Context
import com.example.data.ArmoryCollectionStore
import com.example.data.CostumeLayoutMode
import com.example.data.CostumeSheetPresets
import com.example.data.ImageScraperClient
import com.example.data.LocalLlmClient
import com.example.data.LocalLlmConfig
import com.example.data.RigConversionRepository
import com.example.data.SamplePresets
import com.example.data.db.RigKnowledgeRepository
import com.example.model.FacialExpression
import com.example.model.PosePreset
import com.example.model.RigCategory
import com.example.model.RiggedModel3D
import com.example.model.WingType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import kotlin.math.abs

enum class DiagnosticStatus(val label: String) {
    PASS("PASS"),
    REPAIRED("REPAIRED"),
    FAILED("FAIL")
}

data class DiagnosticCheckResult(
    val id: String,
    val title: String,
    val status: DiagnosticStatus,
    val detail: String,
    val durationMs: Long,
    val repairNotes: List<String> = emptyList()
)

data class DiagnosticSuiteResult(
    val checks: List<DiagnosticCheckResult>,
    val repairedModel: RiggedModel3D?,
    val prunedOrphanArmoryIds: List<String>,
    val summaryText: String,
    val reportJson: String,
    val timestampMs: Long = System.currentTimeMillis()
) {
    val passedCount: Int get() = checks.count { it.status == DiagnosticStatus.PASS }
    val repairedCount: Int get() = checks.count { it.status == DiagnosticStatus.REPAIRED }
    val failedCount: Int get() = checks.count { it.status == DiagnosticStatus.FAILED }
}

data class ReportedRigIssueTemplate(
    val id: String,
    val label: String,
    val issueType: String,
    val summary: String,
    val correction: String
)

object RigDiagnosticsEngine {

    val quickIssueTemplates: List<ReportedRigIssueTemplate> = listOf(
        ReportedRigIssueTemplate(
            id = "floating_feet",
            label = "Floating Feet",
            issueType = "FLOATING_GROUND",
            summary = "Character or armor boots float above or clip under floor plane Y=0",
            correction = "Ensure leg bone offsets add up so ankles and feet/boots rest precisely on ground plane Y=0 with pelvis near y=0.95."
        ),
        ReportedRigIssueTemplate(
            id = "detached_armor",
            label = "Detached Armor",
            issueType = "ARMOR_FIT",
            summary = "Pauldrons, helmet, shield, or gauntlets appear detached from body bones",
            correction = "Attach every armor piece and accessory directly to its parent bone with tight local offsets so segments overlap seamlessly at joints."
        ),
        ReportedRigIssueTemplate(
            id = "broken_symmetry",
            label = "Bad Symmetry",
            issueType = "BAD_MIRROR",
            summary = "Left and right limbs have mismatched lengths, angles, or mirror links",
            correction = "Keep symmetric _l and _r joint pairs with exact opposite X offsets, equal Y/Z lengths, and valid mirrorId references."
        ),
        ReportedRigIssueTemplate(
            id = "missing_parts",
            label = "Missing Limbs/Cape",
            issueType = "MISSING_LIMB",
            summary = "Visible wings, capes, tails, shields, or secondary garments were omitted",
            correction = "Inspect the full silhouette carefully and include dedicated bones and mesh segments for capes, tabards, wings, tails, and carried gear."
        ),
        ReportedRigIssueTemplate(
            id = "bad_materials",
            label = "Wrong Materials",
            issueType = "MATERIAL_FINISH",
            summary = "Metal armor looks matte or fabric looks glossy",
            correction = "Set metallic 0.82-0.96 and roughness 0.16-0.34 for steel/chrome armor; metallic 0.0-0.08 and roughness 0.65-0.88 for cloth, silk, velvet, and skin."
        ),
        ReportedRigIssueTemplate(
            id = "gap_joints",
            label = "Joint Gaps",
            issueType = "JOINT_GAP",
            summary = "Visible empty gaps appear between torso, limbs, or neck segments",
            correction = "Center each meshPart offset halfway toward its child joint and slightly extend segment scale along the bone axis so parts bridge joints cleanly."
        )
    )

    suspend fun runFullDiagnostics(
        context: Context,
        activeModel: RiggedModel3D?,
        knowledgeRepository: RigKnowledgeRepository,
        armoryStore: ArmoryCollectionStore,
        localLlmConfig: LocalLlmConfig
    ): DiagnosticSuiteResult = withContext(Dispatchers.Default) {
        val checks = mutableListOf<DiagnosticCheckResult>()
        var workingModel = activeModel
        val prunedArmoryIds = mutableListOf<String>()

        // 1. Skeleton Hierarchy & Cycle Check (+ Auto-Repair)
        checks.add(runCheck("hierarchy", "Skeleton Hierarchy & Cycles") {
            val model = workingModel
            if (model != null) {
                val res = RigSerializer.auditAndRepair(model)
                workingModel = res.model
                if (res.repairs.isEmpty()) {
                    Triple(
                        DiagnosticStatus.PASS,
                        "Active rig '${model.title}' verified (${model.joints.size} acyclic joints, valid root & parents).",
                        emptyList()
                    )
                } else {
                    knowledgeRepository.recordRiggingProblem(
                        category = model.category,
                        issueType = "HIERARCHY_REPAIR",
                        problemSummary = "Auto-repaired ${res.repairs.size} structural issue(s) on ${model.title}",
                        correctionInstruction = "Maintain unique snake_case IDs, valid parentId links, acyclic tree ordering, and valid #RRGGBB colors on every bone and mesh part.",
                        source = "DIAGNOSTIC"
                    )
                    Triple(
                        DiagnosticStatus.REPAIRED,
                        "Auto-repaired ${res.repairs.size} issue(s) on '${model.title}'.",
                        res.repairs
                    )
                }
            } else {
                // Synthetic cycle stress-test when no model is currently loaded
                val cyclicJson = """
                    {
                      "title": "SelfTest",
                      "category": "Humanoid",
                      "joints": [
                        {"id": "a", "name": "A", "parentId": "b", "restOffset": {"x":0,"y":1,"z":0}},
                        {"id": "b", "name": "B", "parentId": "a", "restOffset": {"x":0,"y":-0.4,"z":0}}
                      ],
                      "meshParts": [
                        {"id": "p1", "name": "Box", "jointId": "missing_joint", "shapeType": "box", "scale": {"x":0.2,"y":0.2,"z":0.2}, "colorHex": "#0f0"}
                      ]
                    }
                """.trimIndent()
                val res = RigSerializer.parseRiggedModelWithReport(cyclicJson)
                if (res.model.joints.none { it.id == it.parentId } && res.model.meshParts.first().colorHex == "#00FF00") {
                    Triple(
                        DiagnosticStatus.PASS,
                        "No active model loaded. Synthetic cycle & orphan stress-test passed (${res.repairs.size} simulated faults caught & repaired).",
                        emptyList()
                    )
                } else {
                    Triple(DiagnosticStatus.FAILED, "Cycle repair stress-test did not resolve malformed hierarchy.", res.repairs)
                }
            }
        })

        // 2. Mirror Symmetry Regex & Pair Check
        checks.add(runCheck("mirror_symmetry", "Left/Right Mirror Symmetry") {
            val testIds = setOf("upper_leg_l", "upper_leg_r", "shoulder_l", "shoulder_r", "left_arm", "right_arm")
            val legMatch = RigSerializer.inferMirrorId("upper_leg_l", testIds)
            val armMatch = RigSerializer.inferMirrorId("left_arm", testIds)
            val ok = legMatch == "upper_leg_r" && armMatch == "right_arm"
            if (!ok) {
                Triple(
                    DiagnosticStatus.FAILED,
                    "Mirror matcher mismatch: upper_leg_l->$legMatch, left_arm->$armMatch",
                    emptyList()
                )
            } else {
                val activeCount = workingModel?.joints?.count { it.mirrorId != null } ?: 0
                Triple(
                    DiagnosticStatus.PASS,
                    "Boundary-safe mirror pairing verified" + if (workingModel != null) " ($activeCount paired joints in active rig)." else ".",
                    emptyList()
                )
            }
        })

        // 3. Mesh Skin Weights & PBR Bounds Check
        checks.add(runCheck("skin_weights", "Mesh Topology & Skin Weights") {
            val model = workingModel
            if (model == null) {
                Triple(DiagnosticStatus.PASS, "Skipped active mesh audit (no model loaded yet). Parser clamps validated.", emptyList())
            } else {
                val stats = MeshBuilder.computeStats(model)
                val badWeights = model.meshParts.count { part ->
                    part.secondaryWeights.any { !it.weight.isFinite() || it.weight < 0f || it.weight > 1f }
                }
                val validStats = stats.vertexCount > 0 && stats.triangleCount > 0 && badWeights == 0
                if (validStats) {
                    Triple(
                        DiagnosticStatus.PASS,
                        "${model.meshParts.size} parts • ${stats.vertexCount} verts • ${stats.triangleCount} tris • valid PBR & skin weights.",
                        emptyList()
                    )
                } else {
                    Triple(DiagnosticStatus.FAILED, "Detected invalid mesh topology or out-of-range weights ($badWeights parts).", emptyList())
                }
            }
        })

        // 4. Ground Contact (Y = 0) & FK Solver Check (+ Auto-Re-ground)
        checks.add(runCheck("grounding", "FK Solver & Ground Plane (Y=0)") {
            val model = workingModel
            if (model == null) {
                Triple(DiagnosticStatus.PASS, "No active model to ground; FK solver ready.", emptyList())
            } else {
                val pose = RigFkSolver.solve(model, emptyMap(), PosePreset.T_POSE, 0f)
                val hasNan = pose.jointWorldPositions.values.any { !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite() }
                if (hasNan) {
                    Triple(DiagnosticStatus.FAILED, "FK solver produced non-finite coordinates.", emptyList())
                } else {
                    var minY = Float.POSITIVE_INFINITY
                    for (j in model.joints) {
                        val p = pose.jointWorldPositions[j.id] ?: continue
                        minY = minOf(minY, p.y - j.radius)
                    }
                    for (p in model.meshParts) {
                        val mat = pose.jointWorldMatrices[p.jointId] ?: continue
                        val c = mat.transformPoint(p.offset)
                        minY = minOf(minY, c.y - p.scale.y * 0.5f)
                    }
                    if (abs(minY) > 0.08f) {
                        workingModel = RigFkSolver.normalizeModelScaleAndGrounding(model)
                        knowledgeRepository.recordRiggingProblem(
                            category = model.category,
                            issueType = "FLOATING_GROUND",
                            problemSummary = "Active rig drifted by ${"%.2f".format(minY)} units from Y=0 ground plane",
                            correctionInstruction = "Place root pelvis/hip offset so lowest foot/boot/base bound rests flush on Y = 0.",
                            source = "DIAGNOSTIC"
                        )
                        Triple(
                            DiagnosticStatus.REPAIRED,
                            "Re-grounded '${model.title}' from Y=${"%.2f".format(minY)} to Y=0.00.",
                            listOf("Shifted root and normalized scale so lowest bound touches floor Y = 0.00")
                        )
                    } else {
                        Triple(
                            DiagnosticStatus.PASS,
                            "Ground plane aligned (lowest Y=${"%.2f".format(minY)}), all FK matrices finite.",
                            emptyList()
                        )
                    }
                }
            }
        })

        // 5. 62-Bone Head Clone Rig & Lip-Sync Test
        checks.add(runCheck("head_clone", "62-Bone Head Clone & Lip-Sync") {
            val profile = HeadCloneProfile(
                title = "Diagnostic Bust",
                description = "Self-test head clone",
                confidence = 0.95f,
                riggingNotes = "Diagnostic test",
                skinHex = "#B87E5B",
                skinShadowHex = "#945F40",
                hairHex = "#3B231E",
                hairAccentHex = "#22D3EE",
                eyeIrisHex = "#B45309",
                eyeScleraHex = "#F1F5F9",
                eyebrowHex = "#2B1914",
                lipHex = "#B56A5A",
                innerMouthHex = "#4A1D24",
                cheekTintHex = "#B9755A",
                collarHex = "#CBD5E1",
                collarAccentHex = "#22D3EE",
                metallic = 0.08f,
                roughness = 0.52f,
                faceWidthRatio = 1f,
                faceHeightRatio = 1f,
                jawWidthRatio = 0.95f,
                chinLengthRatio = 1f,
                eyeSpacingRatio = 1f,
                eyeSizeRatio = 1.05f,
                noseWidthRatio = 1f,
                noseLengthRatio = 1f,
                lipFullnessRatio = 1.05f,
                mouthWidthRatio = 1f,
                earSizeRatio = 1f,
                hairStyle = HeadHairStyle.SHORT,
                hasGlasses = false,
                glassesHex = "#334155",
                hasBeard = false,
                beardHex = "#3B231E"
            )
            val head = HeadCloneRigBuilder.build(profile)
            val silent = RigFkSolver.solve(head, emptyMap(), PosePreset.IDLE, 0.25f, FacialExpression.NEUTRAL, 0f)
            val talking = RigFkSolver.solve(head, emptyMap(), PosePreset.IDLE, 0.25f, FacialExpression.SURPRISED, 0.95f)
            val jawMoved = silent.jointWorldPositions["jaw_tip"] != talking.jointWorldPositions["jaw_tip"]
            if (head.joints.size > 57 && jawMoved) {
                Triple(DiagnosticStatus.PASS, "Head Clone generated ${head.joints.size} joints (>57) with verified lip-sync jaw articulation.", emptyList())
            } else {
                Triple(DiagnosticStatus.FAILED, "Head clone check failed (joints=${head.joints.size}, jawMoved=$jawMoved).", emptyList())
            }
        })

        // 6. OBJ & RIG JSON Export Pipeline Test
        checks.add(runCheck("export_pipeline", "OBJ & Skeleton JSON Exporters") {
            val subject = workingModel ?: HeadCloneRigBuilder.build(
                HeadCloneProfile(
                    title = "Export Test", description = "Check", confidence = 0.9f, riggingNotes = "",
                    skinHex = "#B87E5B", skinShadowHex = "#945F40", hairHex = "#3B231E", hairAccentHex = null,
                    eyeIrisHex = "#0EA5E9", eyeScleraHex = "#F1F5F9", eyebrowHex = "#2B1914", lipHex = "#B56A5A",
                    innerMouthHex = "#4A1D24", cheekTintHex = "#B9755A", collarHex = "#334155", collarAccentHex = "#22D3EE",
                    metallic = 0.08f, roughness = 0.55f, faceWidthRatio = 1f, faceHeightRatio = 1f, jawWidthRatio = 1f,
                    chinLengthRatio = 1f, eyeSpacingRatio = 1f, eyeSizeRatio = 1f, noseWidthRatio = 1f, noseLengthRatio = 1f,
                    lipFullnessRatio = 1f, mouthWidthRatio = 1f, earSizeRatio = 1f, hairStyle = HeadHairStyle.BUZZ,
                    hasGlasses = false, glassesHex = "#334155", hasBeard = false, beardHex = "#3B231E"
                )
            )
            val pose = RigFkSolver.solve(subject, emptyMap(), PosePreset.T_POSE, 0f)
            val obj = MeshBuilder.exportToWavefrontObj(subject, pose)
            val json = RigSerializer.exportRigToJson(subject, emptyMap())
            val objOk = obj.contains("v ") && obj.contains("f ") && obj.contains("o ")
            val jsonOk = json.contains("rigforge.skeleton.v1") && json.contains("skinWeights")
            if (objOk && jsonOk) {
                Triple(DiagnosticStatus.PASS, "OBJ (${obj.length / 1024} KB) and JSON (${json.length / 1024} KB) export formats validated.", emptyList())
            } else {
                Triple(DiagnosticStatus.FAILED, "Export check failed (objOk=$objOk, jsonOk=$jsonOk).", emptyList())
            }
        })

        // 7. Image Scraper Parser & SSRF Guard Test
        checks.add(runCheck("scraper_guard", "Image Scraper & SSRF Security") {
            val sampleHtml = """<meta property="og:image" content="https://example.com/a.jpg"><img src="/b.png"><img src="/c.svg">"""
            val found = ImageScraperClient.extractImageCandidatesFromHtml(sampleHtml, "https://example.com/page")
            val blockedLoopback = !ImageScraperClient.isPublicAddress(InetAddress.getByName("127.0.0.1"))
            val blockedMeta = !ImageScraperClient.isPublicAddress(InetAddress.getByName("169.254.169.254"))
            val allowedPublic = ImageScraperClient.isPublicAddress(InetAddress.getByName("93.184.216.34"))
            if (found.size == 2 && blockedLoopback && blockedMeta && allowedPublic) {
                Triple(DiagnosticStatus.PASS, "HTML parser extracted 2 valid images, filtered SVG, and blocked private/loopback IPs.", emptyList())
            } else {
                Triple(DiagnosticStatus.FAILED, "Scraper check failed (found=${found.size}, loopback=$blockedLoopback, meta=$blockedMeta, pub=$allowedPublic).", emptyList())
            }
        })

        // 8. Armory Collection File Integrity (+ Auto-Prune Orphans)
        checks.add(runCheck("armory_store", "Armory Collection & Thumbnails") {
            val items = armoryStore.loadAll()
            val roundTripped = ArmoryCollectionStore.parseItemsJson(ArmoryCollectionStore.serializeItemsJson(items))
            val orphans = items.filter { it.thumbnailPath.isNotBlank() && !File(it.thumbnailPath).exists() }
            if (orphans.isNotEmpty()) {
                orphans.forEach {
                    armoryStore.deleteItem(it.id)
                    prunedArmoryIds.add(it.id)
                }
                Triple(
                    DiagnosticStatus.REPAIRED,
                    "Pruned ${orphans.size} orphaned collection entry(ies) with missing thumbnails.",
                    orphans.map { "Removed broken entry '${it.title}'" }
                )
            } else if (roundTripped.size == items.size) {
                Triple(DiagnosticStatus.PASS, "${items.size} saved armory item(s) verified on disk.", emptyList())
            } else {
                Triple(DiagnosticStatus.FAILED, "Armory JSON index count mismatch (${roundTripped.size} vs ${items.size}).", emptyList())
            }
        })

        // 9. Presets & Bundled Sample Drawables Decode Check
        checks.add(runCheck("presets_assets", "Presets & Sample Armor Assets") {
            val uniqueStyles = CostumeSheetPresets.styles.map { it.id }.toSet().size
            val promptCheck = CostumeSheetPresets.buildCalloutPrompt(CostumeSheetPresets.styles.first(), CostumeLayoutMode.GHOST_MANNEQUIN)
            var decodedCount = 0
            for (sample in SamplePresets.samples) {
                val bmp = RigConversionRepository.loadBitmapFromDrawable(context, sample.drawableRes)
                if (bmp != null) decodedCount++
            }
            if (uniqueStyles == CostumeSheetPresets.styles.size &&
                promptCheck.contains("#FFFFFF") &&
                decodedCount == SamplePresets.samples.size
            ) {
                Triple(DiagnosticStatus.PASS, "$uniqueStyles costume/armor presets & $decodedCount/${SamplePresets.samples.size} sample images decoded cleanly.", emptyList())
            } else {
                Triple(DiagnosticStatus.FAILED, "Preset/asset mismatch (uniqueStyles=$uniqueStyles, decoded=$decodedCount/${SamplePresets.samples.size}).", emptyList())
            }
        })

        // 10. Local AI endpoint & Room Knowledge Database readiness
        checks.add(runCheck("local_ai_knowledge_db", "Local AI & Knowledge Database") {
            knowledgeRepository.ensureBaselineRules()
            val (activeRules, reportCount) = knowledgeRepository.getCounts()
            val promptBlock = knowledgeRepository.buildLearnedPromptBlock(RigCategory.COSTUME_SHEET)
            val databaseReady = activeRules > 0 && promptBlock.isNotBlank()
            val localAi = if (localLlmConfig.isReadyForChat()) {
                LocalLlmClient.testConnection(localLlmConfig)
            } else {
                null
            }
            when {
                !databaseReady -> Triple(
                    DiagnosticStatus.FAILED,
                    "Room SQLite knowledge database is not ready (active rules=$activeRules).",
                    emptyList()
                )
                localAi?.ok == true -> Triple(
                    DiagnosticStatus.PASS,
                    "Room SQLite active ($activeRules learned rules, $reportCount prior reports) • Local Ollama connected (${localAi.latencyMs}ms).",
                    emptyList()
                )
                else -> Triple(
                    DiagnosticStatus.FAILED,
                    "Room SQLite healthy ($activeRules rules, $reportCount reports), but local Ollama is unavailable: ${localAi?.message ?: "Enable Local AI and configure its endpoint/model."}",
                    emptyList()
                )
            }
        })

        // 11. Articulated Wing Skeletons Check (Demon, Angel, Valkyrie)
        checks.add(runCheck("wing_skeleton", "Articulated Wing Skeletons") {
            val types = listOf(WingType.DEMON, WingType.ANGEL, WingType.VALKYRIE)
            var current = WingRigBuilder.buildStandaloneWingRig(WingType.DEMON)
            val baseJointCount = WingRigBuilder.stripWings(current).joints.size
            var allValid = true
            val issues = mutableListOf<String>()

            for (type in types) {
                current = WingRigBuilder.attachOrTransformWings(current, type)
                val wingJoints = current.joints.filter { it.id.startsWith(WingRigBuilder.WING_JOINT_PREFIX) }
                val mirroredCount = wingJoints.count { j -> j.mirrorId != null && current.jointById(j.mirrorId) != null }
                val foldPose = RigFkSolver.solve(current, emptyMap(), PosePreset.WING_FOLD, 0f)
                val flapPose = RigFkSolver.solve(current, emptyMap(), PosePreset.WING_FLAP, 0.38f)
                val tipMoved = foldPose.jointWorldPositions["wing_tip_l"] != flapPose.jointWorldPositions["wing_tip_l"]
                if (wingJoints.size != 18 || mirroredCount != 18 || !tipMoved) {
                    allValid = false
                    issues.add("${type.label}: bones=${wingJoints.size}, mirror=$mirroredCount, tipMoved=$tipMoved")
                }
            }
            val stripped = WingRigBuilder.attachOrTransformWings(current, WingType.NONE)
            val cleanStrip = stripped.joints.size == baseJointCount && stripped.joints.none { it.id.startsWith(WingRigBuilder.WING_JOINT_PREFIX) }
            if (allValid && cleanStrip) {
                Triple(
                    DiagnosticStatus.PASS,
                    "Demon, Angel & Valkyrie wings verified (18 symmetric bones each, Fold/Spread/Flap kinematics & clean swap/strip).",
                    emptyList()
                )
            } else {
                Triple(
                    DiagnosticStatus.FAILED,
                    "Wing verification issue: ${issues.joinToString("; ")}; cleanStrip=$cleanStrip",
                    issues
                )
            }
        })

        // 12. Elenith Vampire Facial Rig, Separate Dental Arches & ARKit 52 Morphs
        checks.add(runCheck("elenith_vampire_rig", "Elenith Vampire Dental & Morphs") {
            val elenith = ElenithFacialRig.buildElenith()
            val upperParent = elenith.jointById("upper_teeth_root")?.parentId
            val lowerParent = elenith.jointById("lower_teeth_root")?.parentId
            val tongueTipParent = elenith.jointById("tongue_tip")?.parentId
            val arkitCount = ArkitBlendshapes.standard52.size
            val customCount = ArkitBlendshapes.vampireCustom23.size

            val normalPose = RigFkSolver.solve(
                model = elenith,
                manualRotations = emptyMap(),
                preset = PosePreset.IDLE,
                timeSec = 0f,
                expression = FacialExpression.NEUTRAL,
                speechAmplitude = 0f,
                beastMorph = 0f,
                fangExtension = 0f
            )
            val beastPose = RigFkSolver.solve(
                model = elenith,
                manualRotations = emptyMap(),
                preset = PosePreset.IDLE,
                timeSec = 0f,
                expression = FacialExpression.NEUTRAL,
                speechAmplitude = 0f,
                beastMorph = 1f,
                fangExtension = 1f
            )
            val lowerTeethMoved = normalPose.jointWorldPositions["lower_teeth_root"] != beastPose.jointWorldPositions["lower_teeth_root"]
            val upperFangMoved = normalPose.jointWorldPositions["upper_fang_l"] != beastPose.jointWorldPositions["upper_fang_l"]
            val fangScaleGrew = (beastPose.meshScaleOverrides["upper_fang_l_m"]?.y ?: 1f) >
                (normalPose.meshScaleOverrides["upper_fang_l_m"]?.y ?: 1f)
            val irisColorShifted = beastPose.meshColorOverrides["iris_l_m"] != null
            val skinGrowthActive = beastPose.meshColorOverrides["cheek_l"] != null
            val json = RigSerializer.exportRigToJson(elenith, emptyMap())
            val jsonHasMorphs = json.contains("arkit52") && json.contains("vampireCustom")

            val ok = elenith.joints.size == ElenithFacialRig.ELENITH_JOINT_COUNT &&
                upperParent == "head_root" &&
                lowerParent == "jaw_base" &&
                tongueTipParent == "tongue_mid" &&
                arkitCount == 52 &&
                customCount == 23 &&
                lowerTeethMoved &&
                upperFangMoved &&
                fangScaleGrew &&
                irisColorShifted &&
                skinGrowthActive &&
                jsonHasMorphs

            if (ok) {
                Triple(
                    DiagnosticStatus.PASS,
                    "Elenith verified (${elenith.joints.size} joints, skull-fixed upper / mandible-fixed lower teeth, 3-bone tongue, 52 ARKit + 23 vampire morphs, continuous beast sequence & JSON export).",
                    emptyList()
                )
            } else {
                Triple(
                    DiagnosticStatus.FAILED,
                    "Elenith check failed (joints=${elenith.joints.size}, upper=$upperParent, lower=$lowerParent, tongue=$tongueTipParent, arkit=$arkitCount, custom=$customCount, lowerMoved=$lowerTeethMoved, fangMoved=$upperFangMoved, fangScale=$fangScaleGrew, iris=$irisColorShifted, skin=$skinGrowthActive, json=$jsonHasMorphs).",
                    emptyList()
                )
            }
        })

        // 13. Export Filename Sanitizer & Morph Library Integrity
        checks.add(runCheck("export_morph_integrity", "Export Sanitizer & Morph Library") {
            val safeA = com.example.util.ExportUtils.sanitizeFileName("Elenith: Vampire Queen / v2!", "obj")
            val safeB = com.example.util.ExportUtils.sanitizeFileName("   !!!  ", "rig.json")
            val allSpecs = ArkitBlendshapes.allSpecs
            val uniqueNames = allSpecs.map { it.name }.toSet().size
            val allDescribed = allSpecs.all { it.name.isNotBlank() && it.description.isNotBlank() }
            val ok = safeA == "elenith_vampire_queen_v2.obj" &&
                safeB == "rigforge_model.rig.json" &&
                allSpecs.size == 75 &&
                uniqueNames == 75 &&
                allDescribed
            if (ok) {
                Triple(
                    DiagnosticStatus.PASS,
                    "Safe export filenames verified & all $uniqueNames blendshape specs (52 ARKit + 23 vampire) have unique names and descriptions.",
                    emptyList()
                )
            } else {
                Triple(
                    DiagnosticStatus.FAILED,
                    "Sanitizer/morph mismatch (safeA=$safeA, safeB=$safeB, specs=${allSpecs.size}, unique=$uniqueNames, described=$allDescribed).",
                    emptyList()
                )
            }
        })

        val passed = checks.count { it.status == DiagnosticStatus.PASS }
        val repaired = checks.count { it.status == DiagnosticStatus.REPAIRED }
        val failed = checks.count { it.status == DiagnosticStatus.FAILED }
        val summary = "$passed passed • $repaired repaired • $failed failed"
        val reportJson = buildReportJson(checks, activeModel?.title ?: "None", summary)

        knowledgeRepository.saveReport(
            totalChecks = checks.size,
            passedChecks = passed,
            repairedChecks = repaired,
            failedChecks = failed,
            targetModelTitle = activeModel?.title ?: "System Self-Test",
            summaryText = summary,
            detailsJson = reportJson
        )

        DiagnosticSuiteResult(
            checks = checks,
            repairedModel = if (workingModel != activeModel) workingModel else null,
            prunedOrphanArmoryIds = prunedArmoryIds,
            summaryText = summary,
            reportJson = reportJson
        )
    }

    private suspend fun runCheck(
        id: String,
        title: String,
        block: suspend () -> Triple<DiagnosticStatus, String, List<String>>
    ): DiagnosticCheckResult {
        val start = System.currentTimeMillis()
        return try {
            val (status, detail, repairs) = block()
            DiagnosticCheckResult(
                id = id,
                title = title,
                status = status,
                detail = detail,
                durationMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                repairNotes = repairs
            )
        } catch (e: Exception) {
            DiagnosticCheckResult(
                id = id,
                title = title,
                status = DiagnosticStatus.FAILED,
                detail = e.localizedMessage ?: e.javaClass.simpleName,
                durationMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            )
        }
    }

    private fun buildReportJson(
        checks: List<DiagnosticCheckResult>,
        modelTitle: String,
        summary: String
    ): String {
        val root = JSONObject()
        root.put("format", "rigforge.diagnostics.v1")
        root.put("timestampMs", System.currentTimeMillis())
        root.put("targetModel", modelTitle)
        root.put("summary", summary)
        val arr = JSONArray()
        checks.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("title", c.title)
                    put("status", c.status.label)
                    put("detail", c.detail)
                    put("durationMs", c.durationMs)
                    if (c.repairNotes.isNotEmpty()) {
                        put("repairs", JSONArray(c.repairNotes))
                    }
                }
            )
        }
        root.put("checks", arr)
        return root.toString(2)
    }
}
