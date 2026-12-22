package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.ArmoryCollectionStore
import com.example.data.CostumeLayoutMode
import com.example.data.CostumeSheetPresets
import com.example.data.ImageScraperClient
import com.example.data.SamplePresets
import com.example.data.db.RigDiagnosticsDatabase
import com.example.data.db.RigKnowledgeRepository
import com.example.engine.ArkitBlendshapes
import com.example.engine.ElenithFacialRig
import com.example.engine.HeadCloneProfile
import com.example.engine.HeadCloneRigBuilder
import com.example.engine.HeadHairStyle
import com.example.engine.MeshBuilder
import com.example.engine.RigFkSolver
import com.example.engine.RigSerializer
import com.example.engine.WingRigBuilder
import com.example.model.ArmorPiece
import com.example.model.ArmoryFilter
import com.example.model.CollectedArmoryItem
import com.example.model.FacialExpression
import com.example.model.MeshPart
import com.example.model.MeshShapeType
import com.example.model.PosePreset
import com.example.model.RigCategory
import com.example.model.RigJoint
import com.example.model.RiggedModel3D
import com.example.model.SkinWeight
import com.example.model.Vec3
import com.example.model.WingType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.net.InetAddress
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RigEngineUnitTest {

    @Test
    fun parseAndRepairCycles_producesValidGroundedRigAndObj() {
        val sampleJson = """
            {
              "title": "Test Biped",
              "category": "Humanoid",
              "description": "Unit test humanoid",
              "confidence": 0.92,
              "riggingNotes": "Symmetric test rig",
              "joints": [
                {"id": "pelvis", "name": "Pelvis", "parentId": null, "restOffset": {"x": 0, "y": 1.0, "z": 0}, "radius": 0.06, "boneGroup": "CORE", "mirrorId": null},
                {"id": "chest", "name": "Chest", "parentId": "pelvis", "restOffset": {"x": 0, "y": 0.4, "z": 0}, "radius": 0.06, "boneGroup": "SPINE", "mirrorId": null},
                {"id": "shoulder_l", "name": "Left Shoulder", "parentId": "chest", "restOffset": {"x": 0.2, "y": 0.1, "z": 0}, "radius": 0.045, "boneGroup": "LEFT_ARM", "mirrorId": "shoulder_r"},
                {"id": "shoulder_r", "name": "Right Shoulder", "parentId": "chest", "restOffset": {"x": -0.2, "y": 0.1, "z": 0}, "radius": 0.045, "boneGroup": "RIGHT_ARM", "mirrorId": "shoulder_l"},
                {"id": "loop_a", "name": "Loop A", "parentId": "loop_b", "restOffset": {"x": 0.1, "y": 0, "z": 0}, "radius": 0.04, "boneGroup": "TAIL", "mirrorId": null},
                {"id": "loop_b", "name": "Loop B", "parentId": "loop_a", "restOffset": {"x": -0.1, "y": 0, "z": 0}, "radius": 0.04, "boneGroup": "TAIL", "mirrorId": null}
              ],
              "meshParts": [
                {
                  "id": "torso_box",
                  "name": "Torso",
                  "jointId": "chest",
                  "shapeType": "box",
                  "scale": {"x": 0.36, "y": 0.44, "z": 0.24},
                  "offset": {"x": 0, "y": 0, "z": 0},
                  "rotationDeg": {"x": 0, "y": 0, "z": 0},
                  "colorHex": "#22D3EE",
                  "metallic": 0.6,
                  "roughness": 0.3,
                  "secondaryWeights": [{"jointId": "pelvis", "weight": 0.25}]
                },
                {
                  "id": "arm_l",
                  "name": "Left Arm",
                  "jointId": "shoulder_l",
                  "shapeType": "capsule",
                  "scale": {"x": 0.14, "y": 0.38, "z": 0.14},
                  "offset": {"x": 0.05, "y": -0.15, "z": 0},
                  "rotationDeg": {"x": 0, "y": 0, "z": 0},
                  "colorHex": "#CBD5E1",
                  "metallic": 0.4,
                  "roughness": 0.5,
                  "secondaryWeights": [{"jointId": "chest", "weight": 0.2}]
                }
              ]
            }
        """.trimIndent()

        val model = RigSerializer.parseRiggedModel(sampleJson)
        assertEquals(6, model.joints.size)
        assertEquals(2, model.meshParts.size)
        assertNull(model.jointById("pelvis")?.parentId)
        assertEquals("shoulder_r", model.jointById("shoulder_l")?.mirrorId)

        val poseRest = RigFkSolver.solve(model, emptyMap(), PosePreset.T_POSE, 0f)
        val poseRotated = RigFkSolver.solve(
            model,
            mapOf("shoulder_l" to Vec3(45f, 0f, -30f)),
            PosePreset.T_POSE,
            0f
        )
        assertNotNull(poseRest.jointWorldPositions["chest"])
        assertEquals(poseRest.jointWorldPositions["chest"], poseRotated.jointWorldPositions["chest"])

        val walkA = RigFkSolver.solve(model, emptyMap(), PosePreset.WALK, 0.2f)
        val walkB = RigFkSolver.solve(model, emptyMap(), PosePreset.WALK, 0.7f)
        assertTrue(walkA.jointWorldPositions["pelvis"] != walkB.jointWorldPositions["pelvis"])

        val obj = MeshBuilder.exportToWavefrontObj(model, poseRest)
        assertTrue(obj.contains("o Torso"))
        assertTrue(obj.contains("v "))
        assertTrue(obj.contains("f "))

        val rigJson = RigSerializer.exportRigToJson(model, mapOf("chest" to Vec3(10f, 5f, 0f)))
        assertTrue(rigJson.contains("rigforge.skeleton.v1"))
        assertTrue(rigJson.contains("skinWeights"))

        val stats = MeshBuilder.computeStats(model)
        assertTrue(stats.vertexCount > 20)
        assertTrue(stats.triangleCount > 20)
    }

    @Test
    fun headCloneRig_hasMoreThan57Joints_andAnimatesExpressionsAndLipSync() {
        val profile = HeadCloneProfile(
            title = "Nova Head",
            description = "Test portrait bust",
            confidence = 0.95f,
            riggingNotes = "Unit test",
            skinHex = "#B87E5B",
            skinShadowHex = "#945F40",
            hairHex = "#4A2C2A",
            hairAccentHex = "#22D3EE",
            eyeIrisHex = "#B45309",
            eyeScleraHex = "#F1F5F9",
            eyebrowHex = "#3B231E",
            lipHex = "#B56A5A",
            innerMouthHex = "#4A1D24",
            cheekTintHex = "#B9755A",
            collarHex = "#CBD5E1",
            collarAccentHex = "#22D3EE",
            metallic = 0.08f,
            roughness = 0.52f,
            faceWidthRatio = 1.0f,
            faceHeightRatio = 1.0f,
            jawWidthRatio = 0.95f,
            chinLengthRatio = 1.0f,
            eyeSpacingRatio = 1.0f,
            eyeSizeRatio = 1.05f,
            noseWidthRatio = 1.0f,
            noseLengthRatio = 1.0f,
            lipFullnessRatio = 1.05f,
            mouthWidthRatio = 1.0f,
            earSizeRatio = 1.0f,
            hairStyle = HeadHairStyle.SHORT,
            hasGlasses = true,
            glassesHex = "#334155",
            hasBeard = false,
            beardHex = "#4A2C2A"
        )

        val headModel = HeadCloneRigBuilder.build(profile)
        assertTrue("Expected > 57 joints, got ${headModel.joints.size}", headModel.joints.size > 57)
        assertEquals(62, headModel.joints.size)

        // Ensure unique IDs and valid parent links
        val ids = headModel.joints.map { it.id }.toSet()
        assertEquals(headModel.joints.size, ids.size)
        for (j in headModel.joints) {
            if (j.parentId != null) {
                assertTrue("Missing parent ${j.parentId} for ${j.id}", j.parentId in ids)
            }
        }
        for (p in headModel.meshParts) {
            assertTrue("Missing primary joint ${p.jointId} for ${p.id}", p.jointId in ids)
        }

        // Verify talking jaw & facial lip-sync move the jaw_tip joint
        val silent = RigFkSolver.solve(headModel, emptyMap(), PosePreset.IDLE, 0.25f, FacialExpression.NEUTRAL, 0f)
        val speaking = RigFkSolver.solve(headModel, emptyMap(), PosePreset.IDLE, 0.25f, FacialExpression.SURPRISED, 0.95f)
        assertTrue(silent.jointWorldPositions["jaw_tip"] != speaking.jointWorldPositions["jaw_tip"])

        val obj = MeshBuilder.exportToWavefrontObj(headModel, speaking)
        assertTrue(obj.contains("o Cranium"))
        assertTrue(obj.contains("o Upper_Lip"))
    }

    @Test
    fun costumeSheetPresets_andSamples_areValid() {
        assertEquals(23, CostumeSheetPresets.styles.size)
        val styleIds = CostumeSheetPresets.styles.map { it.id }.toSet()
        assertEquals(23, styleIds.size)
        assertTrue("medieval_plate" in styleIds)
        assertTrue("gothic_plate" in styleIds)
        assertTrue("demon_wings_rig" in styleIds)
        assertTrue("angel_wings_rig" in styleIds)
        assertTrue("valkyrie_wings_rig" in styleIds)

        val gothicArmor = CostumeSheetPresets.styles.first { it.id == "gothic_plate" }
        val prompt = CostumeSheetPresets.buildCalloutPrompt(gothicArmor, CostumeLayoutMode.GHOST_MANNEQUIN)
        assertTrue(prompt.contains("#FFFFFF"))
        assertTrue(prompt.contains("ghost-mannequin"))
        assertTrue(prompt.contains(gothicArmor.name))
        assertTrue(prompt.contains("Matching accessories"))

        val costumeSamples = SamplePresets.samples.filter { it.suggestedCategory == RigCategory.COSTUME_SHEET }
        assertEquals(6, costumeSamples.size)
        assertTrue(costumeSamples.any { it.id == "sample_medieval_armor" })
        assertTrue(costumeSamples.any { it.id == "sample_gothic_armor" })
        assertTrue(costumeSamples.any { it.id == "sample_demon_wings" })
        assertTrue(costumeSamples.any { it.id == "sample_angel_wings" })
    }

    @Test
    fun wingRigBuilder_attachesTransformsAndAnimatesAllThreeTypes() {
        val baseHero = RiggedModel3D(
            id = "hero_base",
            title = "Valkyrie Base",
            category = "Humanoid",
            description = "Base humanoid for wing attachment",
            joints = listOf(
                RigJoint("pelvis", "Pelvis", null, Vec3(0f, 0.95f, 0f)),
                RigJoint("spine_01", "Spine", "pelvis", Vec3(0f, 0.25f, 0f)),
                RigJoint("chest", "Chest", "spine_01", Vec3(0f, 0.28f, 0f))
            ),
            meshParts = listOf(
                MeshPart("torso", "Torso", "chest", MeshShapeType.BOX, Vec3(0.36f, 0.42f, 0.22f))
            )
        )

        var current = baseHero
        for (type in listOf(WingType.DEMON, WingType.ANGEL, WingType.VALKYRIE)) {
            current = WingRigBuilder.attachOrTransformWings(current, type)
            assertEquals(type, WingRigBuilder.detectWingType(current))
            // 3 base joints + 18 wing joints (9 per side)
            assertEquals(21, current.joints.size)
            val wingJoints = current.joints.filter { it.id.startsWith("wing_") }
            assertEquals(18, wingJoints.size)
            assertTrue(wingJoints.all { it.mirrorId != null && current.jointById(it.mirrorId) != null })
            assertTrue(wingJoints.filter { it.id.startsWith("wing_root_") }.all { it.parentId == "chest" })

            val folded = RigFkSolver.solve(current, emptyMap(), PosePreset.WING_FOLD, 0f)
            val spread = RigFkSolver.solve(current, emptyMap(), PosePreset.WING_SPREAD, 0f)
            val flapA = RigFkSolver.solve(current, emptyMap(), PosePreset.WING_FLAP, 0.1f)
            val flapB = RigFkSolver.solve(current, emptyMap(), PosePreset.WING_FLAP, 0.6f)
            assertTrue(folded.jointWorldPositions["wing_tip_l"] != spread.jointWorldPositions["wing_tip_l"])
            assertTrue(flapA.jointWorldPositions["wing_tip_l"] != flapB.jointWorldPositions["wing_tip_l"])
        }

        // Removing wings cleanly restores exact original skeleton & mesh count
        val stripped = WingRigBuilder.attachOrTransformWings(current, WingType.NONE)
        assertEquals(3, stripped.joints.size)
        assertEquals(1, stripped.meshParts.size)
        assertEquals(WingType.NONE, WingRigBuilder.detectWingType(stripped))
    }

    @Test
    fun imageScraper_extractsValidImages_andBlocksPrivateAddresses() {
        val html = """
            <html>
              <head>
                <meta property="og:image" content="https://example.com/armor/gothic_plate.jpg" />
              </head>
              <body>
                <img src="/assets/medieval_helm.png" alt="Medieval Helm" />
                <img src="/assets/icon.svg" alt="Vector Icon" />
                <img src="data:image/png;base64,AAAA" alt="Inline" />
                <img src="/assets/favicon.png" alt="Favicon" />
                <img data-src="https://example.com/armor/gauntlets.webp" alt="Steel Gauntlets" />
              </body>
            </html>
        """.trimIndent()

        val candidates = ImageScraperClient.extractImageCandidatesFromHtml(html, "https://example.com/gallery/index.html")
        assertEquals(3, candidates.size)
        assertEquals("https://example.com/armor/gothic_plate.jpg", candidates[0].url)
        assertEquals("https://example.com/assets/medieval_helm.png", candidates[1].url)
        assertEquals("https://example.com/armor/gauntlets.webp", candidates[2].url)

        assertFalse(ImageScraperClient.isPublicAddress(InetAddress.getByName("127.0.0.1")))
        assertFalse(ImageScraperClient.isPublicAddress(InetAddress.getByName("10.0.0.5")))
        assertFalse(ImageScraperClient.isPublicAddress(InetAddress.getByName("192.168.1.20")))
        assertFalse(ImageScraperClient.isPublicAddress(InetAddress.getByName("169.254.169.254")))
        assertTrue(ImageScraperClient.isPublicAddress(InetAddress.getByName("93.184.216.34")))
    }

    @Test
    fun armoryCollectionStore_roundTripsJson_andFilters() {
        val item = CollectedArmoryItem(
            id = "armory_test1",
            title = "Fluted Gothic Suit",
            styleTag = "Gothic Plate",
            category = "Gothic",
            sourceLabel = "example.com",
            summary = "Dark fluted iron armor with crimson velvet tabard.",
            calloutPrompt = "Ghost-mannequin render on #FFFFFF.",
            paletteHexes = listOf("#1F2937", "#7F1D1D", "#94A3B8"),
            pieces = listOf(
                ArmorPiece("Sallet Helm", "Head", "Blackened Steel", "#272A30"),
                ArmorPiece("Velvet Tabard", "Waist", "Velvet", "#7F1D1D")
            ),
            thumbnailPath = "/tmp/armory_test1.jpg",
            createdAtMs = 123456789L
        )
        val json = ArmoryCollectionStore.serializeItemsJson(listOf(item))
        val parsed = ArmoryCollectionStore.parseItemsJson(json)
        assertEquals(1, parsed.size)
        assertEquals(item.title, parsed[0].title)
        assertEquals(2, parsed[0].pieces.size)
        assertTrue(parsed[0].matchesFilter(ArmoryFilter.ALL))
        assertTrue(parsed[0].matchesFilter(ArmoryFilter.GOTHIC))
        assertTrue(parsed[0].matchesFilter(ArmoryFilter.MEDIEVAL))
        assertFalse(parsed[0].matchesFilter(ArmoryFilter.CYBERPUNK))
    }

    @Test
    fun rigSerializer_mirrorBoundaryAndAuditRepair_workAccurately() {
        val ids = setOf("upper_leg_l", "upper_leg_r", "left_arm", "right_arm")
        assertEquals("upper_leg_r", RigSerializer.inferMirrorId("upper_leg_l", ids))
        assertEquals("upper_leg_l", RigSerializer.inferMirrorId("upper_leg_r", ids))
        assertEquals("right_arm", RigSerializer.inferMirrorId("left_arm", ids))
        assertEquals("#00FF00", RigSerializer.normalizeHex("#0f0"))

        val broken = RiggedModel3D(
            id = "broken_1",
            title = "Broken Test",
            category = "Humanoid",
            description = "Malformed rig",
            joints = listOf(
                RigJoint("root", "Root", "missing_parent", Vec3(0f, 1f, 0f)),
                RigJoint("upper_leg_l", "Left Leg", "root", Vec3(0.15f, -0.1f, 0f)),
                RigJoint("upper_leg_r", "Right Leg", "root", Vec3(-0.15f, -0.1f, 0f))
            ),
            meshParts = listOf(
                MeshPart(
                    id = "dup",
                    name = "Armor A",
                    jointId = "nonexistent",
                    shapeType = MeshShapeType.BOX,
                    scale = Vec3(0.2f, 0.2f, 0.2f),
                    colorHex = "#f00",
                    secondaryWeights = listOf(SkinWeight("upper_leg_l", 0.9f))
                ),
                MeshPart(
                    id = "dup",
                    name = "Armor B",
                    jointId = "root",
                    shapeType = MeshShapeType.BOX,
                    scale = Vec3(Float.NaN, 0.2f, 0.2f),
                    colorHex = "badhex"
                )
            )
        )

        val result = RigSerializer.auditAndRepair(broken)
        assertTrue(result.repairs.isNotEmpty())
        assertNull(result.model.jointById("root")?.parentId)
        assertEquals("upper_leg_r", result.model.jointById("upper_leg_l")?.mirrorId)
        assertEquals(2, result.model.meshParts.map { it.id }.toSet().size)
        assertEquals("root", result.model.meshParts[0].jointId)
        assertEquals("#FF0000", result.model.meshParts[0].colorHex)
        assertTrue(result.model.meshParts[0].secondaryWeights.first().weight <= 0.751f)
        assertTrue(result.model.meshParts[1].scale.x.isFinite())
        assertEquals("#94A3B8", result.model.meshParts[1].colorHex)
    }

    @Test
    fun roomAiKnowledgeDb_storesLearnsAndInjectsRules() = runTest {
        val db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RigDiagnosticsDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            val repo = RigKnowledgeRepository(db.knowledgeDao())
            repo.ensureBaselineRules()
            val baselineCount = repo.getRuleCount()
            assertTrue(baselineCount >= 4)

            repo.recordRiggingProblem(
                category = "COSTUME_SHEET",
                issueType = "ARMOR_FIT",
                problemSummary = "Gothic pauldrons float slightly outward",
                correctionInstruction = "Offset shoulder pauldrons inward toward shoulder joint.",
                source = "USER_REPORT"
            )
            // Recording same issue increments hit count rather than duplicating row
            repo.recordRiggingProblem(
                category = "COSTUME_SHEET",
                issueType = "ARMOR_FIT",
                problemSummary = "Gothic pauldrons float slightly outward",
                correctionInstruction = "Offset shoulder pauldrons inward toward shoulder joint.",
                source = "USER_REPORT"
            )

            assertEquals(baselineCount + 1, repo.getRuleCount())
            val promptBlock = repo.buildLearnedPromptBlock(RigCategory.COSTUME_SHEET)
            assertTrue(promptBlock.contains("seen 2×"))
            assertTrue(promptBlock.contains("Offset shoulder pauldrons inward"))

            repo.saveReport(
                totalChecks = 10,
                passedChecks = 9,
                repairedChecks = 1,
                failedChecks = 0,
                targetModelTitle = "Gothic Armor",
                summaryText = "9 passed • 1 repaired • 0 failed",
                detailsJson = "{\"format\":\"rigforge.diagnostics.v1\"}"
            )
            val (_, reportsCount) = repo.getCounts()
            assertEquals(1, reportsCount)
        } finally {
            db.close()
        }
    }

    @Test
    fun elenithVampireRig_has74JointsSeparateDentals52ArkitAndContinuousMorph() {
        val elenith = ElenithFacialRig.buildElenith()
        assertEquals(74, elenith.joints.size)
        assertTrue(ElenithFacialRig.isVampireDentalRig(elenith))

        // Verify unique IDs and valid parent links
        val ids = elenith.joints.map { it.id }.toSet()
        assertEquals(elenith.joints.size, ids.size)
        assertTrue(elenith.joints.all { it.parentId == null || it.parentId in ids })
        assertTrue(elenith.meshParts.all { it.jointId in ids })

        // Verify separate skull-fixed upper vs mandible-fixed lower dental arches + 3-bone tongue
        assertEquals("head_root", elenith.jointById("upper_teeth_root")?.parentId)
        assertEquals("jaw_base", elenith.jointById("lower_teeth_root")?.parentId)
        assertEquals("tongue_base", elenith.jointById("tongue_mid")?.parentId)
        assertEquals("tongue_mid", elenith.jointById("tongue_tip")?.parentId)

        // Verify official ARKit 52 + 23 custom vampire morph targets
        assertEquals(52, ArkitBlendshapes.standard52.size)
        assertEquals(52, ArkitBlendshapes.arkit52Names.toSet().size)
        assertEquals(23, ArkitBlendshapes.vampireCustom23.size)
        assertEquals(23, ArkitBlendshapes.vampireCustomNames.toSet().size)

        // Upper teeth stay fixed to skull when jaw_base rotates; lower teeth follow mandible
        val jawClosed = RigFkSolver.solve(elenith, emptyMap(), PosePreset.T_POSE, 0f)
        val jawOpen = RigFkSolver.solve(
            elenith,
            mapOf("jaw_base" to Vec3(32f, 0f, 0f)),
            PosePreset.T_POSE,
            0f
        )
        assertEquals(jawClosed.jointWorldPositions["upper_teeth_root"], jawOpen.jointWorldPositions["upper_teeth_root"])
        assertTrue(jawClosed.jointWorldPositions["lower_teeth_root"] != jawOpen.jointWorldPositions["lower_teeth_root"])
        assertTrue(jawClosed.jointWorldPositions["lower_fang_l"] != jawOpen.jointWorldPositions["lower_fang_l"])

        // Verify sequenced beast transformation (0% -> 25% -> 50% -> 75% -> 100%)
        val s0 = ArkitBlendshapes.evaluateSequence(0f)
        val s25 = ArkitBlendshapes.evaluateSequence(0.25f)
        val s50 = ArkitBlendshapes.evaluateSequence(0.50f)
        val s100 = ArkitBlendshapes.evaluateSequence(1.0f)
        assertTrue(s25.eyeGlow > s0.eyeGlow)
        assertTrue(s50.fangReveal > s25.fangReveal)
        assertTrue(s100.jawExtremeOpen > s50.jawExtremeOpen)
        assertTrue(s100.skinCrimsonGrowth > s50.skinCrimsonGrowth)

        // Verify solver outputs dynamic fang extension, emissive eye glow, and crimson skin growth
        val normalPose = RigFkSolver.solve(elenith, emptyMap(), PosePreset.IDLE, 0f, beastMorph = 0f, fangExtension = 0f)
        val beastPose = RigFkSolver.solve(elenith, emptyMap(), PosePreset.IDLE, 0f, beastMorph = 1f, fangExtension = 1f)
        assertTrue(normalPose.jointWorldPositions["upper_fang_l"] != beastPose.jointWorldPositions["upper_fang_l"])
        assertTrue(
            (beastPose.meshScaleOverrides["upper_fang_l_m"]?.y ?: 1f) >
                (normalPose.meshScaleOverrides["upper_fang_l_m"]?.y ?: 1f)
        )
        assertNotNull(beastPose.meshColorOverrides["iris_l_m"])
        assertTrue((beastPose.meshEmissiveOverrides["iris_l_m"] ?: 0f) > 0.5f)
        assertNotNull(beastPose.meshColorOverrides["cheek_l"])

        // Verify JSON export preserves ARKit 52 + vampire custom morph metadata
        val json = RigSerializer.exportRigToJson(elenith, emptyMap())
        assertTrue(json.contains("\"arkit52Count\": 52"))
        assertTrue(json.contains("\"vampireCustomCount\": 23"))
        assertTrue(json.contains("fangs_extend"))
        assertTrue(json.contains("upper_teeth_root"))
        assertTrue(json.contains("lower_teeth_root"))
    }

    @Test
    fun qualityUpgrades_sanitizerBoneFiltersCameraPresetsAndMorphLibraryAreValid() {
        assertEquals(
            "elenith_vampire_queen_v2.obj",
            com.example.util.ExportUtils.sanitizeFileName("Elenith: Vampire Queen / v2!", "obj")
        )
        assertEquals(
            "rigforge_model.rig.json",
            com.example.util.ExportUtils.sanitizeFileName("   !!!  ", "rig.json")
        )

        val elenith = ElenithFacialRig.buildElenith()
        val teethJoints = elenith.joints.filter { com.example.model.BoneFilter.TEETH_JAW.matches(it) }
        assertTrue(teethJoints.any { it.id == "upper_fang_l" })
        assertTrue(teethJoints.any { it.id == "lower_teeth_root" })
        assertTrue(teethJoints.any { it.id == "tongue_tip" })

        val wingRig = WingRigBuilder.buildStandaloneWingRig(WingType.DEMON)
        val wingJoints = wingRig.joints.filter { com.example.model.BoneFilter.WINGS.matches(it) }
        assertEquals(18, wingJoints.size)

        val presets = com.example.model.CameraPreset.entries
        assertEquals(5, presets.size)
        assertTrue(presets.any { it == com.example.model.CameraPreset.FRONT })
        assertTrue(presets.any { it == com.example.model.CameraPreset.BACK })

        val allSpecs = ArkitBlendshapes.allSpecs
        assertEquals(75, allSpecs.size)
        assertEquals(75, allSpecs.map { it.name }.toSet().size)
        assertTrue(allSpecs.all { it.name.isNotBlank() && it.description.isNotBlank() })
    }

    @Test
    fun knowledgeExporter_andLocalLlmClient_workAccurately() {
        val sampleRules = listOf(
            com.example.data.db.RigLearningRuleEntity(
                id = 1L,
                ruleKey = "HEAD_CLONE::DENTAL_SEPARATION",
                category = "HEAD_CLONE",
                issueType = "DENTAL_SEPARATION",
                problemSummary = "Lower teeth detach when jaw opens",
                correctionInstruction = "Parent lower teeth under jaw_base and upper teeth under head_root.",
                hitCount = 3,
                source = "USER_REPORT",
                isActive = true,
                updatedAtMs = 1700000000000L
            ),
            com.example.data.db.RigLearningRuleEntity(
                id = 2L,
                ruleKey = "ALL::DISABLED_TEST",
                category = "ALL",
                issueType = "CUSTOM",
                problemSummary = "Inactive test rule",
                correctionInstruction = "Should appear in JSON but not active Markdown list.",
                hitCount = 1,
                source = "USER_REPORT",
                isActive = false,
                updatedAtMs = 1700000000000L
            )
        )
        val sampleReports = listOf(
            com.example.data.db.DiagnosticReportEntity(
                id = 10L,
                timestampMs = 1700000001000L,
                totalChecks = 13,
                passedChecks = 12,
                repairedChecks = 1,
                failedChecks = 0,
                targetModelTitle = "Elenith",
                summaryText = "12 passed • 1 repaired • 0 failed",
                detailsJson = "{}"
            )
        )

        val json = com.example.engine.RigKnowledgeExporter.buildKnowledgeJson(sampleRules, sampleReports, 1700000002000L)
        assertTrue(json.contains("\"schema\": \"rigforge.knowledge.v1\""))
        assertTrue(json.contains("elenith_vampire_74"))
        assertTrue(json.contains("wing_skeleton_18"))
        assertTrue(json.contains("Lower teeth detach when jaw opens"))
        assertTrue(json.contains("\"activeRules\": 1"))
        assertTrue(json.contains("\"totalRules\": 2"))

        val md = com.example.engine.RigKnowledgeExporter.buildAgentSkillMarkdown(sampleRules, sampleReports)
        assertTrue(md.contains("name: rigforge-rigging-knowledge"))
        assertTrue(md.contains("Lower teeth detach when jaw opens"))
        assertFalse(md.contains("Inactive test rule"))
        assertTrue(md.contains("ARKit 52:"))
        assertTrue(md.contains("upper_teeth_root"))
        assertTrue(md.contains("WING_FLAP"))

        // Local LLM URL validation: allow local/private HTTP + any HTTPS; block public HTTP & invalid schemes
        assertEquals(
            "http://192.168.1.50:11434/v1",
            com.example.data.LocalLlmClient.validateAndNormalizeUrl("http://192.168.1.50:11434/v1/chat/completions/").getOrThrow()
        )
        assertEquals(
            "http://10.0.2.2:1234/v1",
            com.example.data.LocalLlmClient.validateAndNormalizeUrl("http://10.0.2.2:1234/v1/").getOrThrow()
        )
        assertEquals(
            "http://localhost:8080/v1",
            com.example.data.LocalLlmClient.validateAndNormalizeUrl("http://localhost:8080/v1/models").getOrThrow()
        )
        assertEquals(
            "https://my-rig-llm.example.com/v1",
            com.example.data.LocalLlmClient.validateAndNormalizeUrl("https://my-rig-llm.example.com/v1/").getOrThrow()
        )
        assertTrue(com.example.data.LocalLlmClient.validateAndNormalizeUrl("http://public-api.example.com/v1").isFailure)
        assertTrue(com.example.data.LocalLlmClient.validateAndNormalizeUrl("file:///etc/passwd").isFailure)
        assertTrue(com.example.data.LocalLlmClient.validateAndNormalizeUrl("   ").isFailure)

        // Reply parsing: JSON + stripped <think> block + plain text expression fallback
        val jsonReply = com.example.data.LocalLlmClient.parseChatCompletionReply(
            "<think>Internal reasoning here</think>\n```json\n{\"reply\":\"The fangs are razor sharp tonight.\",\"expression\":\"vampire_grin\"}\n```"
        )
        assertEquals("The fangs are razor sharp tonight.", jsonReply.first)
        assertEquals(FacialExpression.VAMPIRE_GRIN, jsonReply.second)

        val plainReply = com.example.data.LocalLlmClient.parseChatCompletionReply(
            "<think>hmm</think> I hear you — ready to test another pose?"
        )
        assertEquals("I hear you — ready to test another pose?", plainReply.first)
        assertEquals(FacialExpression.CURIOUS, plainReply.second)

        val models = com.example.data.LocalLlmClient.parseModelsList(
            """{"data":[{"id":"llama3.2"},{"id":"qwen2.5:14b"},{"id":"llama3.2"}]}"""
        )
        assertEquals(listOf("llama3.2", "qwen2.5:14b"), models)
    }

    @Test
    fun rigBundleExporter_buildsReadableFullAndPartialZipArchives() {
        val sampleRules = listOf(
            com.example.data.db.RigLearningRuleEntity(
                id = 1L,
                ruleKey = "ALL::GROUNDING",
                category = "ALL",
                issueType = "FLOATING_GROUND",
                problemSummary = "Boots float above floor",
                correctionInstruction = "Ground feet flush to Y = 0.",
                hitCount = 2,
                source = "DIAGNOSTIC",
                isActive = true,
                updatedAtMs = 1700000000000L
            )
        )
        val sampleReports = listOf(
            com.example.data.db.DiagnosticReportEntity(
                id = 1L,
                timestampMs = 1700000001000L,
                totalChecks = 13,
                passedChecks = 13,
                repairedChecks = 0,
                failedChecks = 0,
                targetModelTitle = "Elenith",
                summaryText = "13 passed • 0 repaired • 0 failed",
                detailsJson = "{\"format\":\"rigforge.diagnostics.v1\"}"
            )
        )

        val tempThumb = java.io.File.createTempFile("armory_thumb_test", ".jpg")
        tempThumb.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xD9.toByte()))
        try {
            val armoryItems = listOf(
                CollectedArmoryItem(
                    id = "armory_1",
                    title = "Gothic Plate",
                    styleTag = "Gothic",
                    category = "Gothic",
                    sourceLabel = "test",
                    summary = "Fluted gothic armor.",
                    calloutPrompt = "White background.",
                    paletteHexes = listOf("#111827"),
                    pieces = listOf(ArmorPiece("Cuirass", "Chest", "Steel", "#334155")),
                    thumbnailPath = tempThumb.absolutePath,
                    createdAtMs = 1700000000000L
                ),
                CollectedArmoryItem(
                    id = "armory_missing",
                    title = "Missing Thumb Set",
                    styleTag = "Medieval",
                    category = "Medieval",
                    sourceLabel = "test",
                    summary = "Tests graceful skip of missing thumbnail.",
                    calloutPrompt = "",
                    paletteHexes = listOf("#475569"),
                    pieces = emptyList(),
                    thumbnailPath = "/nonexistent/does_not_exist.jpg",
                    createdAtMs = 1700000000000L
                )
            )
            val elenith = ElenithFacialRig.buildElenith()
            val fullArchive = com.example.engine.RigBundleExporter.buildBundleZip(
                rules = sampleRules,
                reports = sampleReports,
                latestDiagnosticsJson = "{\"status\":\"ok\"}",
                activeModel = elenith,
                armoryItems = armoryItems,
                exportedAtMs = 1700000002000L
            )

            assertTrue(fullArchive.fileName.endsWith(".zip"))
            assertTrue(fullArchive.bytes.isNotEmpty())
            val fullEntries = mutableMapOf<String, String>()
            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(fullArchive.bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val data = zis.readBytes()
                    fullEntries[entry.name] = data.toString(Charsets.UTF_8)
                    entry = zis.nextEntry
                }
            }
            assertTrue(fullEntries.containsKey("knowledge/rigforge_knowledge_db.json"))
            assertTrue(fullEntries.containsKey("knowledge/rigforge_agent_skill.md"))
            assertTrue(fullEntries.keys.any { it.startsWith("model/") && it.endsWith(".obj") })
            assertTrue(fullEntries.keys.any { it.startsWith("model/") && it.endsWith(".rig.json") })
            assertTrue(fullEntries.containsKey("armory/armory_collection.json"))
            assertTrue(fullEntries.containsKey("armory/thumbnails/armory_1.jpg"))
            assertFalse(fullEntries.containsKey("armory/thumbnails/armory_missing.jpg"))
            assertTrue(fullEntries.containsKey("diagnostics/latest_diagnostics.json"))
            assertTrue(fullEntries.containsKey("README.md"))
            assertTrue(fullEntries["README.md"]!!.contains("Export as ZIP"))
            assertTrue(fullEntries["knowledge/rigforge_knowledge_db.json"]!!.contains("rigforge.knowledge.v1"))

            // Partial export without active model or armory items still succeeds cleanly
            val partialArchive = com.example.engine.RigBundleExporter.buildBundleZip(
                rules = sampleRules,
                reports = emptyList(),
                latestDiagnosticsJson = null,
                activeModel = null,
                armoryItems = emptyList(),
                exportedAtMs = 1700000002000L
            )
            assertTrue(partialArchive.entryNames.contains("knowledge/rigforge_knowledge_db.json"))
            assertTrue(partialArchive.entryNames.contains("knowledge/rigforge_agent_skill.md"))
            assertTrue(partialArchive.entryNames.contains("README.md"))
            assertFalse(partialArchive.entryNames.any { it.startsWith("model/") })
            assertEquals("512 B", com.example.engine.RigBundleExporter.formatByteSize(512L))
            assertEquals("4 KB", com.example.engine.RigBundleExporter.formatByteSize(4096L))
            assertEquals("2.0 MB", com.example.engine.RigBundleExporter.formatByteSize(2L * 1024L * 1024L))
        } finally {
            tempThumb.delete()
        }
    }
}
