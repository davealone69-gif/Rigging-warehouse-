package com.example.engine

import com.example.model.BoneGroup
import com.example.model.MeshPart
import com.example.model.MeshShapeType
import com.example.model.RigJoint
import com.example.model.RiggedModel3D
import com.example.model.SkinWeight
import com.example.model.Vec3
import com.example.model.WingType
import com.example.model.PosePreset
import java.util.UUID

data class WingCheatSheetEntry(
    val component: String,
    val riggingRole: String
)

/**
 * Builds and attaches articulated Demon, Angel, or Valkyrie wings directly inside
 * the active character's skeleton hierarchy (parented under chest/spine/root),
 * or spawns a standalone armored wing harness rig when no character is loaded.
 */
object WingRigBuilder {

    const val WING_JOINT_PREFIX = "wing_"
    const val WING_PART_PREFIX = "wing_mesh_"

    val cheatSheet: List<WingCheatSheetEntry> = listOf(
        WingCheatSheetEntry("Wing root", "Parent bone anchored inside chest/spine so wings move seamlessly with the torso"),
        WingCheatSheetEntry("Upper wing", "Controls sweeping up, down, forward, and backward flap motion"),
        WingCheatSheetEntry("Elbow joint", "Secondary hinge that folds or unfolds the inner wing span"),
        WingCheatSheetEntry("Forewing", "Supports outer feather rows or spreading bat-finger membrane rays"),
        WingCheatSheetEntry("Feather rows", "Layered covert, secondary, and primary bones for Angel & Valkyrie overlap"),
        WingCheatSheetEntry("Feather tips", "Flexible distal bones adding delayed follow-through and aerodynamic curve"),
        WingCheatSheetEntry("Membrane", "Blended skin weights between finger rays so Demon webbing stretches cleanly"),
        WingCheatSheetEntry("Wing tip", "Outer apex bone for crisp swoop, banking, and mid-flight flex")
    )

    fun stripWings(model: RiggedModel3D): RiggedModel3D {
        val wingJointIds = model.joints
            .filter { it.id.startsWith(WING_JOINT_PREFIX) }
            .map { it.id }
            .toSet()
        if (wingJointIds.isEmpty() && model.meshParts.none { it.id.startsWith(WING_PART_PREFIX) }) {
            return model
        }
        val keptJoints = model.joints.filterNot { it.id in wingJointIds }
        val keptParts = model.meshParts
            .filterNot { it.id.startsWith(WING_PART_PREFIX) || it.jointId in wingJointIds }
            .map { part ->
                val filteredWeights = part.secondaryWeights.filterNot { it.jointId in wingJointIds }
                if (filteredWeights.size == part.secondaryWeights.size) part
                else part.copy(secondaryWeights = filteredWeights)
            }
        return model.copy(joints = keptJoints, meshParts = keptParts)
    }

    fun detectWingType(model: RiggedModel3D?): WingType {
        if (model == null) return WingType.NONE
        val notes = (model.riggingNotes + " " + model.meshParts.filter { it.id.startsWith(WING_PART_PREFIX) }.joinToString(" ") { it.name }).lowercase()
        val hasWings = model.joints.any { it.id.startsWith(WING_JOINT_PREFIX) }
        if (!hasWings) return WingType.NONE
        return when {
            "valkyrie" in notes || "blade feather" in notes -> WingType.VALKYRIE
            "angel" in notes || "ivory" in notes -> WingType.ANGEL
            else -> WingType.DEMON
        }
    }

    fun attachOrTransformWings(model: RiggedModel3D, wingType: WingType): RiggedModel3D {
        val cleaned = stripWings(model)
        if (wingType == WingType.NONE) {
            return cleaned.copy(
                riggingNotes = cleaned.riggingNotes
                    .replace(Regex("\\s*\\[Wing Forge:[^\\]]*]"), "")
                    .trim()
            )
        }
        if (cleaned.joints.isEmpty()) {
            return buildStandaloneWingRig(wingType)
        }

        val anchorJoint = findWingAnchorJoint(cleaned)
        val anchorWorldPos = RigFkSolver.solve(cleaned, emptyMap(), PosePreset.T_POSE, 0f)
            .jointWorldPositions[anchorJoint.id] ?: Vec3(0f, 1.28f, 0f)

        // Mount slightly behind the ribcage at shoulder-blade height relative to the anchor joint
        val mountOffsetY = when {
            anchorJoint.id.contains("chest", ignoreCase = true) -> 0.08f
            anchorJoint.id.contains("spine", ignoreCase = true) -> 0.20f
            anchorJoint.id.contains("neck", ignoreCase = true) -> -0.10f
            else -> 0.30f
        }
        val mountOffsetZ = -0.10f

        // Compute scale multiplier based on character height so wings always fit heroically
        val scale = (anchorWorldPos.y / 1.25f).coerceIn(0.68f, 1.25f)

        val wingJoints = mutableListOf<RigJoint>()
        val wingParts = mutableListOf<MeshPart>()

        buildWingSide(
            side = WingSide.LEFT,
            anchorJointId = anchorJoint.id,
            mountOffsetY = mountOffsetY,
            mountOffsetZ = mountOffsetZ,
            scale = scale,
            wingType = wingType,
            jointsOut = wingJoints,
            partsOut = wingParts
        )
        buildWingSide(
            side = WingSide.RIGHT,
            anchorJointId = anchorJoint.id,
            mountOffsetY = mountOffsetY,
            mountOffsetZ = mountOffsetZ,
            scale = scale,
            wingType = wingType,
            jointsOut = wingJoints,
            partsOut = wingParts
        )

        val baseNotes = cleaned.riggingNotes
            .replace(Regex("\\s*\\[Wing Forge:[^\\]]*]"), "")
            .trim()
        val updatedNotes = (if (baseNotes.isNotBlank()) "$baseNotes " else "") +
            "[Wing Forge: ${wingType.label} skeleton attached to '${anchorJoint.id}' with ${wingJoints.size} articulated bones]"

        val combined = cleaned.copy(
            joints = cleaned.joints + wingJoints,
            meshParts = cleaned.meshParts + wingParts,
            riggingNotes = updatedNotes
        )
        return RigSerializer.auditAndRepair(combined).model
    }

    /**
     * Spawns a standalone armored ghost-mannequin harness wearing the requested
     * articulated wing pair when no character is currently loaded in Viewport.
     */
    fun buildStandaloneWingRig(wingType: WingType): RiggedModel3D {
        val type = if (wingType == WingType.NONE) WingType.DEMON else wingType
        val coreHex = when (type) {
            WingType.DEMON -> "#231A1D"
            WingType.ANGEL -> "#CBD5E1"
            WingType.VALKYRIE -> "#334155"
            WingType.NONE -> "#334155"
        }
        val trimHex = when (type) {
            WingType.DEMON -> "#991B1B"
            WingType.ANGEL -> "#EAB308"
            WingType.VALKYRIE -> "#F59E0B"
            WingType.NONE -> "#94A3B8"
        }
        val baseMetallic = if (type == WingType.VALKYRIE) 0.85f else if (type == WingType.ANGEL) 0.65f else 0.52f
        val baseRoughness = if (type == WingType.VALKYRIE) 0.24f else 0.36f

        val harnessModel = RiggedModel3D(
            id = "wing_harness_${UUID.randomUUID().toString().take(8)}",
            title = "${type.label} Wing Harness",
            category = "Winged Armor",
            description = "Articulated ${type.label.lowercase()} wing skeleton mounted on an invisible ghost-mannequin shoulder harness.",
            joints = listOf(
                RigJoint("pelvis", "Pelvis Anchor", null, Vec3(0f, 0.82f, 0f), 0.055f, BoneGroup.CORE),
                RigJoint("spine_01", "Harness Spine", "pelvis", Vec3(0f, 0.24f, 0f), 0.05f, BoneGroup.SPINE),
                RigJoint("chest", "Chest Mount", "spine_01", Vec3(0f, 0.24f, 0f), 0.055f, BoneGroup.SPINE),
                RigJoint("neck", "Collar Gorget", "chest", Vec3(0f, 0.16f, 0f), 0.04f, BoneGroup.HEAD)
            ),
            meshParts = listOf(
                MeshPart(
                    id = "harness_stand",
                    name = "Mannequin Stand",
                    jointId = "pelvis",
                    shapeType = MeshShapeType.TAPERED_CYLINDER,
                    scale = Vec3(0.08f, 0.82f, 0.08f),
                    offset = Vec3(0f, -0.41f, 0f),
                    colorHex = "#334155",
                    metallic = 0.7f,
                    roughness = 0.32f
                ),
                MeshPart(
                    id = "harness_base",
                    name = "Stand Plinth",
                    jointId = "pelvis",
                    shapeType = MeshShapeType.TAPERED_CYLINDER,
                    scale = Vec3(0.46f, 0.06f, 0.46f),
                    offset = Vec3(0f, -0.79f, 0f),
                    colorHex = "#1E293B",
                    metallic = 0.75f,
                    roughness = 0.3f
                ),
                MeshPart(
                    id = "harness_corset",
                    name = "Harness Waist Strap",
                    jointId = "spine_01",
                    shapeType = MeshShapeType.TAPERED_CYLINDER,
                    scale = Vec3(0.28f, 0.22f, 0.20f),
                    offset = Vec3(0f, 0.02f, 0f),
                    colorHex = coreHex,
                    metallic = baseMetallic * 0.7f,
                    roughness = baseRoughness + 0.1f,
                    secondaryWeights = listOf(SkinWeight("pelvis", 0.25f))
                ),
                MeshPart(
                    id = "harness_cuirass",
                    name = "Back Harness Plate",
                    jointId = "chest",
                    shapeType = MeshShapeType.BOX,
                    scale = Vec3(0.34f, 0.28f, 0.22f),
                    offset = Vec3(0f, 0.02f, -0.02f),
                    colorHex = coreHex,
                    metallic = baseMetallic,
                    roughness = baseRoughness,
                    secondaryWeights = listOf(SkinWeight("spine_01", 0.2f))
                ),
                MeshPart(
                    id = "harness_strap_l",
                    name = "Left Shoulder Clasp",
                    jointId = "chest",
                    shapeType = MeshShapeType.BOX,
                    scale = Vec3(0.11f, 0.12f, 0.23f),
                    offset = Vec3(0.14f, 0.12f, 0f),
                    colorHex = trimHex,
                    metallic = 0.86f,
                    roughness = 0.22f
                ),
                MeshPart(
                    id = "harness_strap_r",
                    name = "Right Shoulder Clasp",
                    jointId = "chest",
                    shapeType = MeshShapeType.BOX,
                    scale = Vec3(0.11f, 0.12f, 0.23f),
                    offset = Vec3(-0.14f, 0.12f, 0f),
                    colorHex = trimHex,
                    metallic = 0.86f,
                    roughness = 0.22f
                ),
                MeshPart(
                    id = "harness_gorget",
                    name = "Collar Ring",
                    jointId = "neck",
                    shapeType = MeshShapeType.ELLIPSOID,
                    scale = Vec3(0.18f, 0.08f, 0.18f),
                    offset = Vec3(0f, -0.02f, 0f),
                    colorHex = trimHex,
                    metallic = 0.85f,
                    roughness = 0.24f
                )
            ),
            confidenceScore = 0.96f,
            riggingNotes = "Standalone ghost-mannequin wing harness ready for Fold, Spread, and Flap animation."
        )

        return RigFkSolver.normalizeModelScaleAndGrounding(attachOrTransformWings(harnessModel, type))
    }

    private enum class WingSide(val suffix: String, val mirrorSuffix: String, val xSign: Float, val group: BoneGroup, val label: String) {
        LEFT("l", "r", 1f, BoneGroup.WING_LEFT, "Left"),
        RIGHT("r", "l", -1f, BoneGroup.WING_RIGHT, "Right")
    }

    private fun findWingAnchorJoint(model: RiggedModel3D): RigJoint {
        val candidates = model.joints
        return candidates.firstOrNull { it.id.equals("chest", true) || it.name.contains("chest", true) }
            ?: candidates.firstOrNull { it.id.contains("spine_02", true) || it.id.contains("upper_spine", true) }
            ?: candidates.firstOrNull { it.boneGroup == BoneGroup.SPINE }
            ?: candidates.firstOrNull { it.parentId == null }
            ?: candidates.first()
    }

    private fun buildWingSide(
        side: WingSide,
        anchorJointId: String,
        mountOffsetY: Float,
        mountOffsetZ: Float,
        scale: Float,
        wingType: WingType,
        jointsOut: MutableList<RigJoint>,
        partsOut: MutableList<MeshPart>
    ) {
        val s = side.xSign
        val sfx = side.suffix
        val msfx = side.mirrorSuffix
        val g = side.group
        val lbl = side.label

        val rootId = "wing_root_$sfx"
        val upperId = "wing_upper_$sfx"
        val elbowId = "wing_elbow_$sfx"
        val foreId = "wing_fore_$sfx"
        val tipId = "wing_tip_$sfx"
        val ray1Id = "wing_ray_1_$sfx"
        val ray2Id = "wing_ray_2_$sfx"
        val ray3Id = "wing_ray_3_$sfx"
        val tipFeatherId = "wing_feather_tip_$sfx"

        // Shared articulated wing skeleton hierarchy matching the cheat sheet:
        // chest -> wing_root -> wing_upper -> wing_elbow -> wing_fore -> (wing_ray_1/2/3 + wing_tip -> wing_feather_tip)
        jointsOut += RigJoint(
            id = rootId,
            name = "$lbl Wing Root",
            parentId = anchorJointId,
            restOffset = Vec3(s * 0.13f * scale, mountOffsetY, mountOffsetZ * scale),
            radius = 0.042f * scale,
            boneGroup = g,
            mirrorId = "wing_root_$msfx",
            dofMin = Vec3(-65f, -95f, -95f),
            dofMax = Vec3(65f, 95f, 95f)
        )
        jointsOut += RigJoint(
            id = upperId,
            name = "$lbl Upper Wing",
            parentId = rootId,
            restOffset = Vec3(s * 0.24f * scale, 0.19f * scale, -0.07f * scale),
            radius = 0.036f * scale,
            boneGroup = g,
            mirrorId = "wing_upper_$msfx",
            dofMin = Vec3(-55f, -85f, -95f),
            dofMax = Vec3(55f, 85f, 95f)
        )
        jointsOut += RigJoint(
            id = elbowId,
            name = "$lbl Wing Elbow",
            parentId = upperId,
            restOffset = Vec3(s * 0.28f * scale, 0.16f * scale, -0.05f * scale),
            radius = 0.032f * scale,
            boneGroup = g,
            mirrorId = "wing_elbow_$msfx",
            dofMin = Vec3(-50f, -100f, -80f),
            dofMax = Vec3(50f, 100f, 80f)
        )
        jointsOut += RigJoint(
            id = foreId,
            name = "$lbl Forewing",
            parentId = elbowId,
            restOffset = Vec3(s * 0.30f * scale, -0.04f * scale, -0.03f * scale),
            radius = 0.028f * scale,
            boneGroup = g,
            mirrorId = "wing_fore_$msfx",
            dofMin = Vec3(-55f, -95f, -75f),
            dofMax = Vec3(55f, 95f, 75f)
        )
        jointsOut += RigJoint(
            id = ray1Id,
            name = if (wingType == WingType.DEMON) "$lbl Finger Ray 1" else "$lbl Covert Row",
            parentId = elbowId,
            restOffset = Vec3(s * 0.06f * scale, -0.22f * scale, -0.02f * scale),
            radius = 0.022f * scale,
            boneGroup = g,
            mirrorId = "wing_ray_1_$msfx",
            dofMin = Vec3(-45f, -65f, -55f),
            dofMax = Vec3(45f, 65f, 55f)
        )
        jointsOut += RigJoint(
            id = ray2Id,
            name = if (wingType == WingType.DEMON) "$lbl Finger Ray 2" else "$lbl Secondary Row",
            parentId = foreId,
            restOffset = Vec3(s * -0.02f * scale, -0.26f * scale, -0.02f * scale),
            radius = 0.022f * scale,
            boneGroup = g,
            mirrorId = "wing_ray_2_$msfx",
            dofMin = Vec3(-45f, -65f, -55f),
            dofMax = Vec3(45f, 65f, 55f)
        )
        jointsOut += RigJoint(
            id = ray3Id,
            name = if (wingType == WingType.DEMON) "$lbl Finger Ray 3" else "$lbl Primary Row",
            parentId = foreId,
            restOffset = Vec3(s * 0.16f * scale, -0.21f * scale, -0.02f * scale),
            radius = 0.022f * scale,
            boneGroup = g,
            mirrorId = "wing_ray_3_$msfx",
            dofMin = Vec3(-45f, -65f, -55f),
            dofMax = Vec3(45f, 65f, 55f)
        )
        jointsOut += RigJoint(
            id = tipId,
            name = "$lbl Wing Tip",
            parentId = foreId,
            restOffset = Vec3(s * 0.30f * scale, -0.10f * scale, -0.02f * scale),
            radius = 0.022f * scale,
            boneGroup = g,
            mirrorId = "wing_tip_$msfx",
            dofMin = Vec3(-55f, -75f, -65f),
            dofMax = Vec3(55f, 75f, 65f)
        )
        jointsOut += RigJoint(
            id = tipFeatherId,
            name = if (wingType == WingType.DEMON) "$lbl Apex Claw" else "$lbl Feather Tips",
            parentId = tipId,
            restOffset = Vec3(s * 0.18f * scale, -0.16f * scale, -0.01f * scale),
            radius = 0.018f * scale,
            boneGroup = g,
            mirrorId = "wing_feather_tip_$msfx",
            dofMin = Vec3(-50f, -65f, -60f),
            dofMax = Vec3(50f, 65f, 60f)
        )

        when (wingType) {
            WingType.DEMON -> buildDemonGeometry(s, sfx, lbl, scale, rootId, upperId, elbowId, foreId, ray1Id, ray2Id, ray3Id, tipId, tipFeatherId, partsOut)
            WingType.ANGEL -> buildAngelGeometry(s, sfx, lbl, scale, rootId, upperId, elbowId, foreId, ray1Id, ray2Id, ray3Id, tipId, tipFeatherId, partsOut)
            WingType.VALKYRIE -> buildValkyrieGeometry(s, sfx, lbl, scale, rootId, upperId, elbowId, foreId, ray1Id, ray2Id, ray3Id, tipId, tipFeatherId, partsOut)
            WingType.NONE -> Unit
        }
    }

    private fun buildDemonGeometry(
        s: Float,
        sfx: String,
        lbl: String,
        sc: Float,
        rootId: String,
        upperId: String,
        elbowId: String,
        foreId: String,
        ray1Id: String,
        ray2Id: String,
        ray3Id: String,
        tipId: String,
        tipFeatherId: String,
        out: MutableList<MeshPart>
    ) {
        val boneHex = "#1E1B24"
        val boneAccent = "#332B38"
        val membraneHex = "#6B121B"
        val membraneEdge = "#8F1D28"
        val clawHex = "#473F4D"

        // Bone arms
        out += MeshPart(
            id = "${WING_PART_PREFIX}root_bone_$sfx",
            name = "$lbl Demon Wing Root",
            jointId = rootId,
            shapeType = MeshShapeType.CAPSULE,
            scale = Vec3(0.085f * sc, 0.33f * sc, 0.085f * sc),
            offset = Vec3(s * 0.12f * sc, 0.09f * sc, -0.03f * sc),
            rotationDeg = Vec3(-12f, 0f, s * -52f),
            colorHex = boneHex,
            metallic = 0.25f,
            roughness = 0.42f
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}upper_bone_$sfx",
            name = "$lbl Demon Upper Bone",
            jointId = upperId,
            shapeType = MeshShapeType.TAPERED_CYLINDER,
            scale = Vec3(0.072f * sc, 0.35f * sc, 0.072f * sc),
            offset = Vec3(s * 0.14f * sc, 0.08f * sc, -0.02f * sc),
            rotationDeg = Vec3(-8f, 0f, s * -60f),
            colorHex = boneHex,
            metallic = 0.28f,
            roughness = 0.38f,
            secondaryWeights = listOf(SkinWeight(rootId, 0.22f))
        )
        // Iconic curved elbow claw
        out += MeshPart(
            id = "${WING_PART_PREFIX}elbow_claw_$sfx",
            name = "$lbl Demon Elbow Claw",
            jointId = elbowId,
            shapeType = MeshShapeType.CONICAL,
            scale = Vec3(0.06f * sc, 0.18f * sc, 0.06f * sc),
            offset = Vec3(s * 0.04f * sc, 0.085f * sc, 0.02f * sc),
            rotationDeg = Vec3(18f, 0f, s * -16f),
            colorHex = clawHex,
            metallic = 0.42f,
            roughness = 0.34f
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}fore_bone_$sfx",
            name = "$lbl Demon Forewing Spar",
            jointId = foreId,
            shapeType = MeshShapeType.TAPERED_CYLINDER,
            scale = Vec3(0.056f * sc, 0.34f * sc, 0.056f * sc),
            offset = Vec3(s * 0.15f * sc, -0.04f * sc, -0.01f * sc),
            rotationDeg = Vec3(0f, 0f, s * -106f),
            colorHex = boneAccent,
            metallic = 0.3f,
            roughness = 0.38f,
            secondaryWeights = listOf(SkinWeight(elbowId, 0.2f))
        )
        // Finger rays
        out += MeshPart(
            id = "${WING_PART_PREFIX}ray1_bone_$sfx",
            name = "$lbl Finger Ray 1",
            jointId = ray1Id,
            shapeType = MeshShapeType.TAPERED_CYLINDER,
            scale = Vec3(0.036f * sc, 0.38f * sc, 0.036f * sc),
            offset = Vec3(s * -0.04f * sc, -0.14f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * 14f),
            colorHex = boneHex,
            metallic = 0.24f,
            roughness = 0.42f,
            secondaryWeights = listOf(SkinWeight(upperId, 0.25f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}ray2_bone_$sfx",
            name = "$lbl Finger Ray 2",
            jointId = ray2Id,
            shapeType = MeshShapeType.TAPERED_CYLINDER,
            scale = Vec3(0.034f * sc, 0.42f * sc, 0.034f * sc),
            offset = Vec3(s * -0.03f * sc, -0.16f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * -8f),
            colorHex = boneHex,
            metallic = 0.24f,
            roughness = 0.42f,
            secondaryWeights = listOf(SkinWeight(foreId, 0.25f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}ray3_bone_$sfx",
            name = "$lbl Finger Ray 3",
            jointId = ray3Id,
            shapeType = MeshShapeType.TAPERED_CYLINDER,
            scale = Vec3(0.032f * sc, 0.40f * sc, 0.032f * sc),
            offset = Vec3(s * 0.09f * sc, -0.15f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * -30f),
            colorHex = boneHex,
            metallic = 0.24f,
            roughness = 0.42f,
            secondaryWeights = listOf(SkinWeight(foreId, 0.25f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}tip_claw_$sfx",
            name = "$lbl Apex Membrane Tip",
            jointId = tipFeatherId,
            shapeType = MeshShapeType.CONICAL,
            scale = Vec3(0.042f * sc, 0.26f * sc, 0.03f * sc),
            offset = Vec3(s * 0.08f * sc, -0.08f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * -128f),
            colorHex = boneAccent,
            metallic = 0.35f,
            roughness = 0.36f,
            secondaryWeights = listOf(SkinWeight(tipId, 0.3f))
        )

        // Stretched leathery crimson-black membrane panels between finger rays
        out += MeshPart(
            id = "${WING_PART_PREFIX}mem_inner_$sfx",
            name = "$lbl Inner Membrane",
            jointId = upperId,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.32f * sc, 0.42f * sc, 0.026f * sc),
            offset = Vec3(s * 0.04f * sc, -0.12f * sc, -0.02f * sc),
            rotationDeg = Vec3(4f, s * -8f, s * -18f),
            colorHex = membraneHex,
            metallic = 0.1f,
            roughness = 0.48f,
            secondaryWeights = listOf(SkinWeight(rootId, 0.25f), SkinWeight(ray1Id, 0.2f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}mem_mid_$sfx",
            name = "$lbl Mid Membrane",
            jointId = ray1Id,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.31f * sc, 0.48f * sc, 0.022f * sc),
            offset = Vec3(s * 0.12f * sc, -0.06f * sc, -0.01f * sc),
            rotationDeg = Vec3(0f, s * -6f, s * -22f),
            colorHex = membraneEdge,
            metallic = 0.12f,
            roughness = 0.45f,
            secondaryWeights = listOf(SkinWeight(elbowId, 0.22f), SkinWeight(ray2Id, 0.22f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}mem_outer_$sfx",
            name = "$lbl Outer Membrane",
            jointId = ray2Id,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.34f * sc, 0.48f * sc, 0.020f * sc),
            offset = Vec3(s * 0.14f * sc, -0.05f * sc, -0.01f * sc),
            rotationDeg = Vec3(0f, s * -5f, s * -32f),
            colorHex = membraneHex,
            metallic = 0.12f,
            roughness = 0.48f,
            secondaryWeights = listOf(SkinWeight(foreId, 0.22f), SkinWeight(ray3Id, 0.22f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}mem_tip_$sfx",
            name = "$lbl Wing Tip Membrane",
            jointId = tipId,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.32f * sc, 0.36f * sc, 0.018f * sc),
            offset = Vec3(s * -0.01f * sc, -0.11f * sc, 0f),
            rotationDeg = Vec3(0f, s * -4f, s * -42f),
            colorHex = membraneEdge,
            metallic = 0.14f,
            roughness = 0.44f,
            secondaryWeights = listOf(SkinWeight(ray3Id, 0.2f), SkinWeight(tipFeatherId, 0.25f))
        )
    }

    private fun buildAngelGeometry(
        s: Float,
        sfx: String,
        lbl: String,
        sc: Float,
        rootId: String,
        upperId: String,
        elbowId: String,
        foreId: String,
        ray1Id: String,
        ray2Id: String,
        ray3Id: String,
        tipId: String,
        tipFeatherId: String,
        out: MutableList<MeshPart>
    ) {
        val pearlHex = "#F1F5F9"
        val ivoryHex = "#E2E8F0"
        val champagneHex = "#FDE68A"
        val harnessGold = "#D4AF37"

        // Leading covert ridge
        out += MeshPart(
            id = "${WING_PART_PREFIX}root_covert_$sfx",
            name = "$lbl Angel Wing Root",
            jointId = rootId,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.18f * sc, 0.26f * sc, 0.11f * sc),
            offset = Vec3(s * 0.11f * sc, 0.09f * sc, -0.03f * sc),
            rotationDeg = Vec3(0f, 0f, s * -48f),
            colorHex = harnessGold,
            metallic = 0.62f,
            roughness = 0.28f
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}upper_covert_$sfx",
            name = "$lbl Covert Feather Crest",
            jointId = upperId,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.32f * sc, 0.22f * sc, 0.10f * sc),
            offset = Vec3(s * 0.13f * sc, 0.06f * sc, -0.02f * sc),
            rotationDeg = Vec3(-6f, 0f, s * -58f),
            colorHex = pearlHex,
            metallic = 0.06f,
            roughness = 0.62f,
            secondaryWeights = listOf(SkinWeight(rootId, 0.24f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}elbow_arch_$sfx",
            name = "$lbl Angel Elbow Plume",
            jointId = elbowId,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.34f * sc, 0.22f * sc, 0.085f * sc),
            offset = Vec3(s * 0.14f * sc, 0.0f, -0.01f * sc),
            rotationDeg = Vec3(0f, 0f, s * -82f),
            colorHex = pearlHex,
            metallic = 0.08f,
            roughness = 0.6f,
            secondaryWeights = listOf(SkinWeight(upperId, 0.2f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}fore_covert_$sfx",
            name = "$lbl Forewing Feather Ridge",
            jointId = foreId,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.34f * sc, 0.16f * sc, 0.07f * sc),
            offset = Vec3(s * 0.13f * sc, -0.02f * sc, -0.01f * sc),
            rotationDeg = Vec3(0f, 0f, s * -106f),
            colorHex = ivoryHex,
            metallic = 0.08f,
            roughness = 0.58f,
            secondaryWeights = listOf(SkinWeight(elbowId, 0.2f))
        )

        // Layered secondary flight feathers
        listOf(
            Triple(ray1Id, "Secondary Feather 1", Vec3(s * -0.02f * sc, -0.10f * sc, 0f)),
            Triple(ray2Id, "Secondary Feather 2", Vec3(s * -0.01f * sc, -0.13f * sc, 0f)),
            Triple(ray3Id, "Primary Feather 1", Vec3(s * 0.04f * sc, -0.13f * sc, 0f))
        ).forEachIndexed { idx, (jId, title, off) ->
            out += MeshPart(
                id = "${WING_PART_PREFIX}feather_row_${idx}_$sfx",
                name = "$lbl $title",
                jointId = jId,
                shapeType = MeshShapeType.ELLIPSOID,
                scale = Vec3((0.15f + idx * 0.02f) * sc, (0.44f + idx * 0.06f) * sc, 0.036f * sc),
                offset = off,
                rotationDeg = Vec3(0f, s * -6f, s * (10f - idx * 18f)),
                colorHex = if (idx == 0) ivoryHex else pearlHex,
                metallic = 0.06f,
                roughness = 0.62f,
                secondaryWeights = listOf(SkinWeight(foreId, 0.22f))
            )
        }

        // Secondary overlapping fan plumes
        out += MeshPart(
            id = "${WING_PART_PREFIX}feather_mid_inner_$sfx",
            name = "$lbl Inner Covert Fan",
            jointId = ray1Id,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.16f * sc, 0.36f * sc, 0.042f * sc),
            offset = Vec3(s * -0.12f * sc, -0.05f * sc, 0.01f * sc),
            rotationDeg = Vec3(4f, 0f, s * 24f),
            colorHex = champagneHex,
            metallic = 0.16f,
            roughness = 0.50f,
            secondaryWeights = listOf(SkinWeight(rootId, 0.22f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}feather_primary_outer_$sfx",
            name = "$lbl Outer Primary Plumes",
            jointId = tipId,
            shapeType = MeshShapeType.ELLIPSOID,
            scale = Vec3(0.18f * sc, 0.50f * sc, 0.032f * sc),
            offset = Vec3(s * 0.06f * sc, -0.12f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * -42f),
            colorHex = pearlHex,
            metallic = 0.08f,
            roughness = 0.58f,
            secondaryWeights = listOf(SkinWeight(foreId, 0.22f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}feather_tip_$sfx",
            name = "$lbl Angel Wing Tip",
            jointId = tipFeatherId,
            shapeType = MeshShapeType.CONICAL,
            scale = Vec3(0.11f * sc, 0.34f * sc, 0.028f * sc),
            offset = Vec3(s * 0.08f * sc, -0.07f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * -124f),
            colorHex = champagneHex,
            metallic = 0.22f,
            roughness = 0.44f,
            secondaryWeights = listOf(SkinWeight(tipId, 0.28f))
        )
    }

    private fun buildValkyrieGeometry(
        s: Float,
        sfx: String,
        lbl: String,
        sc: Float,
        rootId: String,
        upperId: String,
        elbowId: String,
        foreId: String,
        ray1Id: String,
        ray2Id: String,
        ray3Id: String,
        tipId: String,
        tipFeatherId: String,
        out: MutableList<MeshPart>
    ) {
        val armorSteel = "#CBD5E1"
        val darkSteel = "#475569"
        val goldTrim = "#F59E0B"
        val bladeEdge = "#E2E8F0"

        // Armored shoulder root & leading wing blade
        out += MeshPart(
            id = "${WING_PART_PREFIX}valk_root_$sfx",
            name = "$lbl Armored Wing Root",
            jointId = rootId,
            shapeType = MeshShapeType.BOX,
            scale = Vec3(0.20f * sc, 0.16f * sc, 0.14f * sc),
            offset = Vec3(s * 0.11f * sc, 0.08f * sc, -0.02f * sc),
            rotationDeg = Vec3(0f, 0f, s * -42f),
            colorHex = goldTrim,
            metallic = 0.88f,
            roughness = 0.22f
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}valk_upper_plate_$sfx",
            name = "$lbl Valkyrie Upper Armor",
            jointId = upperId,
            shapeType = MeshShapeType.BOX,
            scale = Vec3(0.36f * sc, 0.12f * sc, 0.09f * sc),
            offset = Vec3(s * 0.14f * sc, 0.07f * sc, -0.02f * sc),
            rotationDeg = Vec3(0f, 0f, s * -58f),
            colorHex = darkSteel,
            metallic = 0.84f,
            roughness = 0.26f,
            secondaryWeights = listOf(SkinWeight(rootId, 0.2f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}valk_elbow_guard_$sfx",
            name = "$lbl Valkyrie Elbow Guard",
            jointId = elbowId,
            shapeType = MeshShapeType.CONICAL,
            scale = Vec3(0.11f * sc, 0.22f * sc, 0.08f * sc),
            offset = Vec3(s * 0.06f * sc, 0.08f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * -30f),
            colorHex = goldTrim,
            metallic = 0.90f,
            roughness = 0.20f
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}valk_fore_edge_$sfx",
            name = "$lbl Valkyrie Leading Spar",
            jointId = foreId,
            shapeType = MeshShapeType.BOX,
            scale = Vec3(0.38f * sc, 0.085f * sc, 0.075f * sc),
            offset = Vec3(s * 0.14f * sc, -0.02f * sc, -0.01f * sc),
            rotationDeg = Vec3(0f, 0f, s * -106f),
            colorHex = armorSteel,
            metallic = 0.88f,
            roughness = 0.20f,
            secondaryWeights = listOf(SkinWeight(elbowId, 0.22f))
        )

        // Sculpted blade feathers
        listOf(
            Triple(ray1Id, "Blade Feather 1", Vec3(s * -0.04f * sc, -0.14f * sc, 0f)),
            Triple(ray2Id, "Blade Feather 2", Vec3(s * -0.02f * sc, -0.16f * sc, 0f)),
            Triple(ray3Id, "Blade Feather 3", Vec3(s * 0.05f * sc, -0.16f * sc, 0f))
        ).forEachIndexed { idx, (jId, title, off) ->
            out += MeshPart(
                id = "${WING_PART_PREFIX}valk_blade_${idx}_$sfx",
                name = "$lbl $title",
                jointId = jId,
                shapeType = MeshShapeType.CONICAL,
                scale = Vec3(0.11f * sc, (0.48f + idx * 0.06f) * sc, 0.028f * sc),
                offset = off,
                rotationDeg = Vec3(0f, 0f, s * (186f - idx * 20f)),
                colorHex = if (idx == 1) armorSteel else bladeEdge,
                metallic = 0.82f,
                roughness = 0.24f,
                secondaryWeights = listOf(SkinWeight(foreId, 0.22f))
            )
        }
        out += MeshPart(
            id = "${WING_PART_PREFIX}valk_blade_outer_$sfx",
            name = "$lbl Outer Blade Feather",
            jointId = tipId,
            shapeType = MeshShapeType.CONICAL,
            scale = Vec3(0.12f * sc, 0.54f * sc, 0.028f * sc),
            offset = Vec3(s * 0.07f * sc, -0.14f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * -138f),
            colorHex = armorSteel,
            metallic = 0.86f,
            roughness = 0.22f,
            secondaryWeights = listOf(SkinWeight(foreId, 0.2f))
        )
        out += MeshPart(
            id = "${WING_PART_PREFIX}valk_blade_tip_$sfx",
            name = "$lbl Valkyrie Blade Tip",
            jointId = tipFeatherId,
            shapeType = MeshShapeType.CONICAL,
            scale = Vec3(0.09f * sc, 0.36f * sc, 0.024f * sc),
            offset = Vec3(s * 0.10f * sc, -0.08f * sc, 0f),
            rotationDeg = Vec3(0f, 0f, s * -122f),
            colorHex = goldTrim,
            metallic = 0.92f,
            roughness = 0.18f,
            secondaryWeights = listOf(SkinWeight(tipId, 0.28f))
        )
    }
}
