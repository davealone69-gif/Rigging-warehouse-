package com.example.engine

import com.example.model.BoneGroup
import com.example.model.MeshPart
import com.example.model.MeshShapeType
import com.example.model.RigJoint
import com.example.model.RiggedModel3D
import com.example.model.SkinWeight
import com.example.model.Vec3

/**
 * Dedicated vampire & dental anatomy rig builder for Elenith.
 *
 * Preserves her single recognizable identity (pale alabaster skin, flowing crimson-red
 * hair, refined cheekbones, ruby-amber eyes, black velvet silver-filigree gown) while
 * upgrading any head clone to 74 articulated facial joints with:
 * - Separate skull-fixed upper teeth arch, gums & extendable upper fangs (`head_root`)
 * - Separate mandible-fixed lower teeth arch, gums & lower fangs (`jaw_base`)
 * - Multi-bone deformable tongue (`tongue_base` -> `tongue_mid` -> `tongue_tip`)
 * - Continuous Normal Vampire (0%) <-> Beast Form (100%) morph compatibility
 */
object ElenithFacialRig {

    const val ELENITH_JOINT_COUNT = 74

    fun defaultElenithProfile(): HeadCloneProfile = HeadCloneProfile(
        title = "Elenith",
        description = "Aristocratic red-haired vampire with 74-joint facial rig, separate skull/mandible dental arches, extendable fangs, deformable tongue, and continuous Beast morph.",
        confidence = 0.98f,
        riggingNotes = "Includes 52 ARKit-compatible blendshapes + 23 custom Elenith vampire/beast morph targets.",
        skinHex = "#E4D3CE",
        skinShadowHex = "#BDA6A2",
        hairHex = "#7A1622",
        hairAccentHex = "#A32231",
        eyeIrisHex = "#B43728",
        eyeScleraHex = "#F1ECEB",
        eyebrowHex = "#5A181F",
        lipHex = "#A66A6B",
        innerMouthHex = "#3A1019",
        cheekTintHex = "#D2B2AE",
        collarHex = "#17171E",
        collarAccentHex = "#CBD5E1",
        metallic = 0.06f,
        roughness = 0.48f,
        faceWidthRatio = 0.94f,
        faceHeightRatio = 1.04f,
        jawWidthRatio = 0.84f,
        chinLengthRatio = 1.02f,
        eyeSpacingRatio = 1.02f,
        eyeSizeRatio = 1.06f,
        noseWidthRatio = 0.84f,
        noseLengthRatio = 1.02f,
        lipFullnessRatio = 1.06f,
        mouthWidthRatio = 0.98f,
        earSizeRatio = 0.96f,
        hairStyle = HeadHairStyle.LONG,
        hasGlasses = false,
        glassesHex = "#334155",
        hasBeard = false,
        beardHex = "#5A181F"
    )

    fun buildElenith(): RiggedModel3D = upgradeToVampireDentalRig(HeadCloneRigBuilder.build(defaultElenithProfile()))

    fun isVampireDentalRig(model: RiggedModel3D?): Boolean {
        if (model == null) return false
        return model.jointById("upper_fang_l") != null && model.jointById("lower_fang_l") != null
    }

    /**
     * Attaches the 12 dedicated dental, gum, fang, and deformable tongue joints +
     * separate upper/lower dental meshes onto any existing 62-bone head clone rig.
     * Upper teeth/fangs parent to `head_root`; lower teeth/fangs strictly parent to `jaw_base`.
     */
    fun upgradeToVampireDentalRig(headModel: RiggedModel3D): RiggedModel3D {
        if (isVampireDentalRig(headModel)) return headModel
        val hasHead = headModel.jointById("head_root") != null
        val hasJaw = headModel.jointById("jaw_base") != null
        if (!hasHead || !hasJaw) return headModel

        val headRoot = headModel.jointById("head_root")!!
        val jawBase = headModel.jointById("jaw_base")!!
        // Estimate local unit scale relative to unnormalized HeadCloneRigBuilder space
        val refScale = (headRoot.radius / 0.05f).coerceIn(0.45f, 1.8f)

        val extraJoints = listOf(
            // Upper skull-fixed dental system (5) — parented to head_root
            RigJoint(
                id = "upper_teeth_root",
                name = "Upper Teeth Arch (Skull)",
                parentId = "head_root",
                restOffset = Vec3(0f, -0.155f * refScale, 0.345f * refScale),
                radius = 0.015f * refScale,
                boneGroup = BoneGroup.FACE_MOUTH
            ),
            RigJoint(
                id = "upper_gum_l",
                name = "L Upper Fang Gum",
                parentId = "upper_teeth_root",
                restOffset = Vec3(0.068f * refScale, 0.012f * refScale, 0.032f * refScale),
                radius = 0.012f * refScale,
                boneGroup = BoneGroup.FACE_MOUTH,
                mirrorId = "upper_gum_r"
            ),
            RigJoint(
                id = "upper_gum_r",
                name = "R Upper Fang Gum",
                parentId = "upper_teeth_root",
                restOffset = Vec3(-0.068f * refScale, 0.012f * refScale, 0.032f * refScale),
                radius = 0.012f * refScale,
                boneGroup = BoneGroup.FACE_MOUTH,
                mirrorId = "upper_gum_l"
            ),
            RigJoint(
                id = "upper_fang_l",
                name = "L Upper Canine Fang",
                parentId = "upper_gum_l",
                restOffset = Vec3(0f, -0.022f * refScale, 0.008f * refScale),
                radius = 0.011f * refScale,
                boneGroup = BoneGroup.FACE_MOUTH,
                mirrorId = "upper_fang_r"
            ),
            RigJoint(
                id = "upper_fang_r",
                name = "R Upper Canine Fang",
                parentId = "upper_gum_r",
                restOffset = Vec3(0f, -0.022f * refScale, 0.008f * refScale),
                radius = 0.011f * refScale,
                boneGroup = BoneGroup.FACE_MOUTH,
                mirrorId = "upper_fang_l"
            ),

            // Lower mandible-fixed dental system (5) — strictly parented to jaw_base
            RigJoint(
                id = "lower_teeth_root",
                name = "Lower Teeth Arch (Mandible)",
                parentId = "jaw_base",
                restOffset = Vec3(0f, -0.075f * refScale, 0.215f * refScale),
                radius = 0.015f * refScale,
                boneGroup = BoneGroup.FACE_JAW
            ),
            RigJoint(
                id = "lower_gum_l",
                name = "L Lower Fang Gum",
                parentId = "lower_teeth_root",
                restOffset = Vec3(0.060f * refScale, -0.010f * refScale, 0.024f * refScale),
                radius = 0.011f * refScale,
                boneGroup = BoneGroup.FACE_JAW,
                mirrorId = "lower_gum_r"
            ),
            RigJoint(
                id = "lower_gum_r",
                name = "R Lower Fang Gum",
                parentId = "lower_teeth_root",
                restOffset = Vec3(-0.060f * refScale, -0.010f * refScale, 0.024f * refScale),
                radius = 0.011f * refScale,
                boneGroup = BoneGroup.FACE_JAW,
                mirrorId = "lower_gum_l"
            ),
            RigJoint(
                id = "lower_fang_l",
                name = "L Lower Canine Fang",
                parentId = "lower_gum_l",
                restOffset = Vec3(0f, 0.018f * refScale, 0.006f * refScale),
                radius = 0.010f * refScale,
                boneGroup = BoneGroup.FACE_JAW,
                mirrorId = "lower_fang_r"
            ),
            RigJoint(
                id = "lower_fang_r",
                name = "R Lower Canine Fang",
                parentId = "lower_gum_r",
                restOffset = Vec3(0f, 0.018f * refScale, 0.006f * refScale),
                radius = 0.010f * refScale,
                boneGroup = BoneGroup.FACE_JAW,
                mirrorId = "lower_fang_l"
            ),

            // Multi-bone deformable tongue chain (2 extra + existing tongue_tip -> reparented)
            RigJoint(
                id = "tongue_base",
                name = "Tongue Base",
                parentId = "jaw_base",
                restOffset = Vec3(0f, -0.095f * refScale, 0.145f * refScale),
                radius = 0.014f * refScale,
                boneGroup = BoneGroup.FACE_MOUTH
            ),
            RigJoint(
                id = "tongue_mid",
                name = "Tongue Mid",
                parentId = "tongue_base",
                restOffset = Vec3(0f, 0.005f * refScale, 0.058f * refScale),
                radius = 0.013f * refScale,
                boneGroup = BoneGroup.FACE_MOUTH
            )
        )

        // Reparent existing tongue_tip onto tongue_mid so the tongue is a real deformable 3-bone chain
        val updatedBaseJoints = headModel.joints.map { j ->
            if (j.id == "tongue_tip") {
                j.copy(
                    parentId = "tongue_mid",
                    restOffset = Vec3(0f, 0.002f * refScale, 0.052f * refScale),
                    dofMin = Vec3(-35f, -45f, -20f),
                    dofMax = Vec3(35f, 45f, 20f)
                )
            } else if (j.id == jawBase.id) {
                // Allow wider extreme beast jaw opening + forward thrust
                j.copy(dofMin = Vec3(-12f, -24f, -15f), dofMax = Vec3(62f, 24f, 15f))
            } else {
                j
            }
        }

        val enamelHex = "#F5F0E6"
        val gumHex = "#8C3240"
        val dentalParts = listOf(
            // Upper skull-fixed teeth & gums
            MeshPart(
                id = "upper_gum_arch_m",
                name = "Upper Gum Line",
                jointId = "upper_teeth_root",
                shapeType = MeshShapeType.BOX,
                scale = Vec3(0.20f * refScale, 0.026f * refScale, 0.068f * refScale),
                offset = Vec3(0f, 0.014f * refScale, 0.018f * refScale),
                colorHex = gumHex,
                metallic = 0.05f,
                roughness = 0.36f
            ),
            MeshPart(
                id = "upper_teeth_arch_m",
                name = "Upper Teeth Arch",
                jointId = "upper_teeth_root",
                shapeType = MeshShapeType.BOX,
                scale = Vec3(0.185f * refScale, 0.032f * refScale, 0.052f * refScale),
                offset = Vec3(0f, -0.012f * refScale, 0.026f * refScale),
                colorHex = enamelHex,
                metallic = 0.14f,
                roughness = 0.18f
            ),
            MeshPart(
                id = "upper_fang_l_m",
                name = "L Upper Fang",
                jointId = "upper_fang_l",
                shapeType = MeshShapeType.CONICAL,
                scale = Vec3(0.024f * refScale, 0.052f * refScale, 0.024f * refScale),
                offset = Vec3(0f, -0.012f * refScale, 0.008f * refScale),
                rotationDeg = Vec3(180f, 0f, -6f),
                colorHex = enamelHex,
                metallic = 0.18f,
                roughness = 0.14f,
                secondaryWeights = listOf(SkinWeight("upper_gum_l", 0.25f))
            ),
            MeshPart(
                id = "upper_fang_r_m",
                name = "R Upper Fang",
                jointId = "upper_fang_r",
                shapeType = MeshShapeType.CONICAL,
                scale = Vec3(0.024f * refScale, 0.052f * refScale, 0.024f * refScale),
                offset = Vec3(0f, -0.012f * refScale, 0.008f * refScale),
                rotationDeg = Vec3(180f, 0f, 6f),
                colorHex = enamelHex,
                metallic = 0.18f,
                roughness = 0.14f,
                secondaryWeights = listOf(SkinWeight("upper_gum_r", 0.25f))
            ),

            // Lower mandible-fixed teeth & gums
            MeshPart(
                id = "lower_gum_arch_m",
                name = "Lower Gum Line",
                jointId = "lower_teeth_root",
                shapeType = MeshShapeType.BOX,
                scale = Vec3(0.18f * refScale, 0.024f * refScale, 0.062f * refScale),
                offset = Vec3(0f, -0.014f * refScale, 0.012f * refScale),
                colorHex = gumHex,
                metallic = 0.05f,
                roughness = 0.36f
            ),
            MeshPart(
                id = "lower_teeth_arch_m",
                name = "Lower Teeth Arch",
                jointId = "lower_teeth_root",
                shapeType = MeshShapeType.BOX,
                scale = Vec3(0.165f * refScale, 0.026f * refScale, 0.048f * refScale),
                offset = Vec3(0f, 0.010f * refScale, 0.018f * refScale),
                colorHex = enamelHex,
                metallic = 0.14f,
                roughness = 0.18f
            ),
            MeshPart(
                id = "lower_fang_l_m",
                name = "L Lower Fang",
                jointId = "lower_fang_l",
                shapeType = MeshShapeType.CONICAL,
                scale = Vec3(0.020f * refScale, 0.040f * refScale, 0.020f * refScale),
                offset = Vec3(0f, 0.008f * refScale, 0.006f * refScale),
                rotationDeg = Vec3(0f, 0f, 6f),
                colorHex = enamelHex,
                metallic = 0.18f,
                roughness = 0.14f,
                secondaryWeights = listOf(SkinWeight("lower_gum_l", 0.25f))
            ),
            MeshPart(
                id = "lower_fang_r_m",
                name = "R Lower Fang",
                jointId = "lower_fang_r",
                shapeType = MeshShapeType.CONICAL,
                scale = Vec3(0.020f * refScale, 0.040f * refScale, 0.020f * refScale),
                offset = Vec3(0f, 0.008f * refScale, 0.006f * refScale),
                rotationDeg = Vec3(0f, 0f, -6f),
                colorHex = enamelHex,
                metallic = 0.18f,
                roughness = 0.14f,
                secondaryWeights = listOf(SkinWeight("lower_gum_r", 0.25f))
            )
        )

        val upgraded = headModel.copy(
            category = "Head Clone",
            joints = updatedBaseJoints + extraJoints,
            meshParts = headModel.meshParts + dentalParts,
            riggingNotes = "${updatedBaseJoints.size + extraJoints.size}-joint facial rig (separate upper skull / lower mandible dental arches, extendable fangs, 3-bone deformable tongue, 52 ARKit + 23 custom vampire morph targets). ${headModel.riggingNotes}".trim()
        )
        return RigSerializer.auditAndRepair(upgraded).model
    }
}
