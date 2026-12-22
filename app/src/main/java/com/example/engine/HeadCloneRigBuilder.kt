package com.example.engine

import com.example.model.BoneGroup
import com.example.model.MeshPart
import com.example.model.MeshShapeType
import com.example.model.RigJoint
import com.example.model.RiggedModel3D
import com.example.model.SkinWeight
import com.example.model.Vec3
import java.util.UUID

enum class HeadHairStyle {
    SHORT, MEDIUM, LONG, BUZZ, BALD, CURLY, SPIKY, HELMET;

    companion object {
        fun fromRaw(raw: String): HeadHairStyle = when (raw.lowercase().trim()) {
            "medium", "bob", "shoulder" -> MEDIUM
            "long", "flowing" -> LONG
            "buzz", "fade", "cropped" -> BUZZ
            "bald", "none", "shaved" -> BALD
            "curly", "afro", "wavy" -> CURLY
            "spiky", "anime", "sculpted" -> SPIKY
            "helmet", "visor", "hood", "mech" -> HELMET
            else -> SHORT
        }
    }
}

data class HeadCloneProfile(
    val title: String,
    val description: String,
    val confidence: Float,
    val riggingNotes: String,
    val skinHex: String,
    val skinShadowHex: String,
    val hairHex: String,
    val hairAccentHex: String?,
    val eyeIrisHex: String,
    val eyeScleraHex: String,
    val eyebrowHex: String,
    val lipHex: String,
    val innerMouthHex: String,
    val cheekTintHex: String,
    val collarHex: String,
    val collarAccentHex: String,
    val metallic: Float,
    val roughness: Float,
    val faceWidthRatio: Float,
    val faceHeightRatio: Float,
    val jawWidthRatio: Float,
    val chinLengthRatio: Float,
    val eyeSpacingRatio: Float,
    val eyeSizeRatio: Float,
    val noseWidthRatio: Float,
    val noseLengthRatio: Float,
    val lipFullnessRatio: Float,
    val mouthWidthRatio: Float,
    val earSizeRatio: Float,
    val hairStyle: HeadHairStyle,
    val hasGlasses: Boolean,
    val glassesHex: String,
    val hasBeard: Boolean,
    val beardHex: String
)

/**
 * Generates an anatomical, fully hierarchical 62-joint facial rig (> 57 bones)
 * plus layered volumetric 3D head mesh parts parameterized by real AI vision
 * proportions and colors extracted from the input portrait photo.
 */
object HeadCloneRigBuilder {

    const val HEAD_CLONE_JOINT_COUNT = 62

    fun build(profile: HeadCloneProfile): RiggedModel3D {
        val fw = profile.faceWidthRatio.coerceIn(0.8f, 1.25f)
        val fh = profile.faceHeightRatio.coerceIn(0.85f, 1.25f)
        val jw = profile.jawWidthRatio.coerceIn(0.7f, 1.25f)
        val cl = profile.chinLengthRatio.coerceIn(0.75f, 1.28f)
        val es = profile.eyeSpacingRatio.coerceIn(0.85f, 1.22f)
        val ez = profile.eyeSizeRatio.coerceIn(0.82f, 1.32f)
        val nw = profile.noseWidthRatio.coerceIn(0.75f, 1.35f)
        val nl = profile.noseLengthRatio.coerceIn(0.75f, 1.32f)
        val lf = profile.lipFullnessRatio.coerceIn(0.78f, 1.42f)
        val mw = profile.mouthWidthRatio.coerceIn(0.82f, 1.24f)
        val earS = profile.earSizeRatio.coerceIn(0.78f, 1.28f)

        val joints = ArrayList<RigJoint>(HEAD_CLONE_JOINT_COUNT)
        fun j(
            id: String,
            name: String,
            parentId: String?,
            offset: Vec3,
            radius: Float = 0.024f,
            group: BoneGroup,
            mirrorId: String? = null,
            dofMin: Vec3 = Vec3(-35f, -35f, -35f),
            dofMax: Vec3 = Vec3(35f, 35f, 35f)
        ) {
            joints.add(RigJoint(id, name, parentId, offset, radius, group, mirrorId, dofMin, dofMax))
        }

        // 1. Neck & Skull Spine (5)
        j("neck_base", "Neck Base", null, Vec3(0f, 0.25f, -0.02f), 0.048f, BoneGroup.SPINE, null, Vec3(-28f, -40f, -25f), Vec3(32f, 40f, 25f))
        j("neck_mid", "Neck Mid", "neck_base", Vec3(0f, 0.28f, 0.02f), 0.042f, BoneGroup.SPINE, null, Vec3(-25f, -45f, -25f), Vec3(30f, 45f, 25f))
        j("head_root", "Head Root", "neck_mid", Vec3(0f, 0.36f, 0.04f), 0.05f, BoneGroup.HEAD, null, Vec3(-40f, -65f, -35f), Vec3(40f, 65f, 35f))
        j("skull_crown", "Skull Crown", "head_root", Vec3(0f, 0.56f * fh, -0.04f), 0.036f, BoneGroup.HEAD)
        j("jaw_base", "Jaw Base", "head_root", Vec3(0f, -0.10f * fh, 0.14f), 0.034f, BoneGroup.FACE_JAW, null, Vec3(-8f, -18f, -10f), Vec3(42f, 18f, 10f))

        // 2. Jaw & Chin & Throat (3)
        j("jaw_tip", "Jaw Tip", "jaw_base", Vec3(0f, -0.26f * cl, 0.30f), 0.026f, BoneGroup.FACE_JAW, null, Vec3(-12f, -15f, -12f), Vec3(24f, 15f, 12f))
        j("chin_center", "Chin Center", "jaw_tip", Vec3(0f, -0.07f * cl, 0.07f), 0.022f, BoneGroup.FACE_JAW)
        j("throat", "Throat / Adam", "neck_mid", Vec3(0f, 0.08f, 0.18f), 0.022f, BoneGroup.SPINE)

        // 3. Eyes & Gaze (6)
        val eyeX = 0.175f * es * fw
        val eyeY = 0.12f * fh
        val eyeZ = 0.36f
        j("eye_socket_l", "Left Eye Socket", "head_root", Vec3(eyeX, eyeY, eyeZ - 0.03f), 0.022f, BoneGroup.FACE_EYE, "eye_socket_r")
        j("eye_socket_r", "Right Eye Socket", "head_root", Vec3(-eyeX, eyeY, eyeZ - 0.03f), 0.022f, BoneGroup.FACE_EYE, "eye_socket_l")
        j("eyeball_l", "Left Eyeball", "eye_socket_l", Vec3(0f, 0f, 0.055f), 0.026f, BoneGroup.FACE_EYE, "eyeball_r", Vec3(-32f, -38f, -10f), Vec3(32f, 38f, 10f))
        j("eyeball_r", "Right Eyeball", "eye_socket_r", Vec3(0f, 0f, 0.055f), 0.026f, BoneGroup.FACE_EYE, "eyeball_l", Vec3(-32f, -38f, -10f), Vec3(32f, 38f, 10f))
        j("pupil_l", "Left Pupil / Iris", "eyeball_l", Vec3(0f, 0f, 0.082f * ez), 0.015f, BoneGroup.FACE_EYE, "pupil_r")
        j("pupil_r", "Right Pupil / Iris", "eyeball_r", Vec3(0f, 0f, 0.082f * ez), 0.015f, BoneGroup.FACE_EYE, "pupil_l")

        // 4. Eyelids Upper & Lower (8)
        j("eyelid_upper_in_l", "L Upper Lid Inner", "eye_socket_l", Vec3(-0.042f * ez, 0.068f * ez, 0.095f), 0.014f, BoneGroup.FACE_EYE, "eyelid_upper_in_r", Vec3(-20f, 0f, -10f), Vec3(55f, 0f, 10f))
        j("eyelid_upper_out_l", "L Upper Lid Outer", "eye_socket_l", Vec3(0.048f * ez, 0.062f * ez, 0.088f), 0.014f, BoneGroup.FACE_EYE, "eyelid_upper_out_r", Vec3(-20f, 0f, -10f), Vec3(55f, 0f, 10f))
        j("eyelid_lower_in_l", "L Lower Lid Inner", "eye_socket_l", Vec3(-0.042f * ez, -0.058f * ez, 0.094f), 0.014f, BoneGroup.FACE_EYE, "eyelid_lower_in_r", Vec3(-35f, 0f, -10f), Vec3(20f, 0f, 10f))
        j("eyelid_lower_out_l", "L Lower Lid Outer", "eye_socket_l", Vec3(0.048f * ez, -0.052f * ez, 0.086f), 0.014f, BoneGroup.FACE_EYE, "eyelid_lower_out_r", Vec3(-35f, 0f, -10f), Vec3(20f, 0f, 10f))

        j("eyelid_upper_in_r", "R Upper Lid Inner", "eye_socket_r", Vec3(0.042f * ez, 0.068f * ez, 0.095f), 0.014f, BoneGroup.FACE_EYE, "eyelid_upper_in_l", Vec3(-20f, 0f, -10f), Vec3(55f, 0f, 10f))
        j("eyelid_upper_out_r", "R Upper Lid Outer", "eye_socket_r", Vec3(-0.048f * ez, 0.062f * ez, 0.088f), 0.014f, BoneGroup.FACE_EYE, "eyelid_upper_out_l", Vec3(-20f, 0f, -10f), Vec3(55f, 0f, 10f))
        j("eyelid_lower_in_r", "R Lower Lid Inner", "eye_socket_r", Vec3(0.042f * ez, -0.058f * ez, 0.094f), 0.014f, BoneGroup.FACE_EYE, "eyelid_lower_in_l", Vec3(-35f, 0f, -10f), Vec3(20f, 0f, 10f))
        j("eyelid_lower_out_r", "R Lower Lid Outer", "eye_socket_r", Vec3(-0.048f * ez, -0.052f * ez, 0.086f), 0.014f, BoneGroup.FACE_EYE, "eyelid_lower_out_l", Vec3(-35f, 0f, -10f), Vec3(20f, 0f, 10f))

        // 5. Eyebrows (8)
        val browY = eyeY + 0.145f * fh
        val browZ = eyeZ + 0.10f
        j("brow_inner_l", "L Brow Inner", "head_root", Vec3(0.085f * fw, browY, browZ + 0.01f), 0.015f, BoneGroup.FACE_BROW, "brow_inner_r")
        j("brow_mid_in_l", "L Brow Mid-Inner", "brow_inner_l", Vec3(0.065f * fw, 0.022f, -0.01f), 0.014f, BoneGroup.FACE_BROW, "brow_mid_in_r")
        j("brow_mid_out_l", "L Brow Arch", "brow_mid_in_l", Vec3(0.072f * fw, 0.008f, -0.025f), 0.014f, BoneGroup.FACE_BROW, "brow_mid_out_r")
        j("brow_outer_l", "L Brow Tail", "brow_mid_out_l", Vec3(0.065f * fw, -0.028f, -0.045f), 0.013f, BoneGroup.FACE_BROW, "brow_outer_r")

        j("brow_inner_r", "R Brow Inner", "head_root", Vec3(-0.085f * fw, browY, browZ + 0.01f), 0.015f, BoneGroup.FACE_BROW, "brow_inner_l")
        j("brow_mid_in_r", "R Brow Mid-Inner", "brow_inner_r", Vec3(-0.065f * fw, 0.022f, -0.01f), 0.014f, BoneGroup.FACE_BROW, "brow_mid_in_l")
        j("brow_mid_out_r", "R Brow Arch", "brow_mid_in_r", Vec3(-0.072f * fw, 0.008f, -0.025f), 0.014f, BoneGroup.FACE_BROW, "brow_mid_out_l")
        j("brow_outer_r", "R Brow Tail", "brow_mid_out_r", Vec3(-0.065f * fw, -0.028f, -0.045f), 0.013f, BoneGroup.FACE_BROW, "brow_outer_l")

        // 6. Nose (5)
        j("nose_bridge", "Nose Bridge", "head_root", Vec3(0f, 0.14f * fh, 0.44f), 0.018f, BoneGroup.HEAD)
        j("nose_mid", "Nose Mid", "nose_bridge", Vec3(0f, -0.10f * nl, 0.065f), 0.016f, BoneGroup.HEAD)
        j("nose_tip", "Nose Tip", "nose_mid", Vec3(0f, -0.11f * nl, 0.078f), 0.018f, BoneGroup.HEAD)
        j("nostril_l", "Left Nostril", "nose_tip", Vec3(0.062f * nw, -0.025f, -0.048f), 0.014f, BoneGroup.HEAD, "nostril_r")
        j("nostril_r", "Right Nostril", "nose_tip", Vec3(-0.062f * nw, -0.025f, -0.048f), 0.014f, BoneGroup.HEAD, "nostril_l")

        // 7. Cheeks & Zygomatic (6)
        j("cheek_upper_l", "L Upper Cheek", "head_root", Vec3(0.24f * fw, -0.01f * fh, 0.36f), 0.022f, BoneGroup.FACE_JAW, "cheek_upper_r")
        j("cheek_mid_l", "L Cheek Apple", "cheek_upper_l", Vec3(0.055f * fw, -0.095f * fh, -0.02f), 0.022f, BoneGroup.FACE_JAW, "cheek_mid_r")
        j("cheek_lower_l", "L Lower Cheek", "jaw_base", Vec3(0.22f * jw, -0.04f, 0.14f), 0.022f, BoneGroup.FACE_JAW, "cheek_lower_r")

        j("cheek_upper_r", "R Upper Cheek", "head_root", Vec3(-0.24f * fw, -0.01f * fh, 0.36f), 0.022f, BoneGroup.FACE_JAW, "cheek_upper_l")
        j("cheek_mid_r", "R Cheek Apple", "cheek_upper_r", Vec3(-0.055f * fw, -0.095f * fh, -0.02f), 0.022f, BoneGroup.FACE_JAW, "cheek_mid_l")
        j("cheek_lower_r", "R Lower Cheek", "jaw_base", Vec3(-0.22f * jw, -0.04f, 0.14f), 0.022f, BoneGroup.FACE_JAW, "cheek_lower_l")

        // 8. Lips, Mouth Ring & Tongue (12)
        val lipW = 0.128f * mw
        j("mouth_root", "Mouth Anchor", "jaw_base", Vec3(0f, -0.06f * fh, 0.34f), 0.020f, BoneGroup.FACE_MOUTH)
        j("lip_upper_c", "Upper Lip Center", "head_root", Vec3(0f, -0.175f * fh, 0.475f), 0.015f, BoneGroup.FACE_MOUTH)
        j("lip_upper_l", "Upper Lip Left", "lip_upper_c", Vec3(lipW * 0.55f, -0.008f, -0.02f), 0.014f, BoneGroup.FACE_MOUTH, "lip_upper_r")
        j("lip_upper_r", "Upper Lip Right", "lip_upper_c", Vec3(-lipW * 0.55f, -0.008f, -0.02f), 0.014f, BoneGroup.FACE_MOUTH, "lip_upper_l")
        j("mouth_corner_l", "Mouth Corner Left", "mouth_root", Vec3(lipW * 1.05f, -0.01f, -0.04f), 0.016f, BoneGroup.FACE_MOUTH, "mouth_corner_r")
        j("mouth_corner_r", "Mouth Corner Right", "mouth_root", Vec3(-lipW * 1.05f, -0.01f, -0.04f), 0.016f, BoneGroup.FACE_MOUTH, "mouth_corner_l")
        j("lip_lower_c", "Lower Lip Center", "jaw_tip", Vec3(0f, 0.135f * cl, 0.045f), 0.015f, BoneGroup.FACE_MOUTH)
        j("lip_lower_l", "Lower Lip Left", "lip_lower_c", Vec3(lipW * 0.52f, 0.008f, -0.02f), 0.014f, BoneGroup.FACE_MOUTH, "lip_lower_r")
        j("lip_lower_r", "Lower Lip Right", "lip_lower_c", Vec3(-lipW * 0.52f, 0.008f, -0.02f), 0.014f, BoneGroup.FACE_MOUTH, "lip_lower_l")
        j("lip_inner_upper", "Inner Upper Lip", "lip_upper_c", Vec3(0f, -0.018f, -0.025f), 0.012f, BoneGroup.FACE_MOUTH)
        j("lip_inner_lower", "Inner Lower Lip", "lip_lower_c", Vec3(0f, 0.018f, -0.025f), 0.012f, BoneGroup.FACE_MOUTH)
        j("tongue_tip", "Tongue Tip", "jaw_base", Vec3(0f, -0.10f, 0.25f), 0.016f, BoneGroup.FACE_MOUTH)

        // 9. Ears (4)
        j("ear_upper_l", "L Ear Upper", "head_root", Vec3(0.415f * fw, 0.10f * fh, -0.04f), 0.020f, BoneGroup.HEAD, "ear_upper_r")
        j("ear_lobe_l", "L Ear Lobe", "ear_upper_l", Vec3(0.01f, -0.16f * earS, -0.01f), 0.018f, BoneGroup.HEAD, "ear_lobe_r")
        j("ear_upper_r", "R Ear Upper", "head_root", Vec3(-0.415f * fw, 0.10f * fh, -0.04f), 0.020f, BoneGroup.HEAD, "ear_upper_l")
        j("ear_lobe_r", "R Ear Lobe", "ear_upper_r", Vec3(-0.01f, -0.16f * earS, -0.01f), 0.018f, BoneGroup.HEAD, "ear_lobe_l")

        // 10. Hair & Crown Secondary Dynamics (5)
        j("hair_front_c", "Hair Front", "skull_crown", Vec3(0f, -0.02f, 0.36f), 0.024f, BoneGroup.TAIL)
        j("hair_temple_l", "Hair Temple Left", "skull_crown", Vec3(0.32f * fw, -0.14f, 0.18f), 0.022f, BoneGroup.TAIL, "hair_temple_r")
        j("hair_temple_r", "Hair Temple Right", "skull_crown", Vec3(-0.32f * fw, -0.14f, 0.18f), 0.022f, BoneGroup.TAIL, "hair_temple_l")
        j("hair_top", "Hair Crest", "skull_crown", Vec3(0f, 0.12f, -0.02f), 0.024f, BoneGroup.TAIL)
        j("hair_back", "Hair Nape", "skull_crown", Vec3(0f, -0.34f, -0.38f), 0.024f, BoneGroup.TAIL)

        // Build rich layered volumetric head & face geometry
        val parts = ArrayList<MeshPart>(42)
        val skinM = profile.metallic.coerceIn(0f, 0.85f)
        val skinR = profile.roughness.coerceIn(0.2f, 0.92f)
        val hairHex = profile.hairHex
        val hairAccent = profile.hairAccentHex ?: profile.hairHex

        fun p(
            id: String,
            name: String,
            jointId: String,
            shape: MeshShapeType,
            scale: Vec3,
            offset: Vec3 = Vec3.Zero,
            rot: Vec3 = Vec3.Zero,
            color: String = profile.skinHex,
            metallic: Float = skinM,
            roughness: Float = skinR,
            weights: List<SkinWeight> = emptyList()
        ) {
            parts.add(MeshPart(id, name, jointId, shape, scale, offset, rot, color, metallic, roughness, weights))
        }

        // Collar & shoulders
        p("shoulders", "Shoulders Bust", "neck_base", MeshShapeType.ELLIPSOID, Vec3(1.18f, 0.34f, 0.56f), Vec3(0f, -0.06f, 0.01f), Vec3.Zero, profile.collarHex, 0.25f, 0.48f)
        p("collar_ring", "Collar Rim", "neck_base", MeshShapeType.TAPERED_CYLINDER, Vec3(0.46f, 0.20f, 0.44f), Vec3(0f, 0.12f, 0.01f), Vec3.Zero, profile.collarHex, 0.38f, 0.36f, listOf(SkinWeight("neck_mid", 0.3f)))
        p("collar_trim", "Collar Accent", "neck_base", MeshShapeType.BOX, Vec3(0.24f, 0.06f, 0.08f), Vec3(0f, 0.16f, 0.21f), Vec3.Zero, profile.collarAccentHex, 0.55f, 0.24f)

        // Neck
        p("neck_column", "Neck", "neck_mid", MeshShapeType.TAPERED_CYLINDER, Vec3(0.32f, 0.42f, 0.31f), Vec3(0f, 0.06f, 0f), Vec3.Zero, profile.skinShadowHex, skinM, skinR, listOf(SkinWeight("neck_base", 0.32f), SkinWeight("head_root", 0.22f)))

        // Cranium & Face
        p("cranium", "Cranium", "head_root", MeshShapeType.ELLIPSOID, Vec3(0.84f * fw, 0.96f * fh, 0.90f), Vec3(0f, 0.16f * fh, -0.01f), Vec3.Zero, profile.skinHex, skinM, skinR, listOf(SkinWeight("skull_crown", 0.24f)))
        p("forehead", "Forehead Plane", "head_root", MeshShapeType.ELLIPSOID, Vec3(0.76f * fw, 0.40f * fh, 0.60f), Vec3(0f, 0.30f * fh, 0.18f), Vec3(-8f, 0f, 0f), profile.skinHex, skinM, skinR)

        // Cheeks
        p("cheek_l", "Left Cheek", "cheek_mid_l", MeshShapeType.ELLIPSOID, Vec3(0.30f * fw, 0.30f * fh, 0.30f), Vec3(-0.04f, 0.01f, -0.02f), Vec3.Zero, profile.cheekTintHex, skinM, skinR, listOf(SkinWeight("head_root", 0.35f)))
        p("cheek_r", "Right Cheek", "cheek_mid_r", MeshShapeType.ELLIPSOID, Vec3(0.30f * fw, 0.30f * fh, 0.30f), Vec3(0.04f, 0.01f, -0.02f), Vec3.Zero, profile.cheekTintHex, skinM, skinR, listOf(SkinWeight("head_root", 0.35f)))

        // Jaw & Chin
        p("jaw_mesh", "Jawline", "jaw_base", MeshShapeType.ELLIPSOID, Vec3(0.68f * jw, 0.42f * fh, 0.56f), Vec3(0f, -0.10f, 0.07f), Vec3(10f, 0f, 0f), profile.skinShadowHex, skinM, skinR, listOf(SkinWeight("jaw_tip", 0.38f)))
        p("chin_mesh", "Chin", "chin_center", MeshShapeType.ELLIPSOID, Vec3(0.32f * jw, 0.22f * cl, 0.28f), Vec3(0f, 0.01f, -0.02f), Vec3.Zero, profile.skinHex, skinM, skinR, listOf(SkinWeight("jaw_base", 0.28f)))

        // Nose
        p("nose_bridge_m", "Nose Bridge", "nose_bridge", MeshShapeType.TAPERED_CYLINDER, Vec3(0.11f * nw, 0.24f * nl, 0.14f), Vec3(0f, -0.08f, 0.04f), Vec3(-16f, 0f, 0f), profile.skinHex, skinM, skinR, listOf(SkinWeight("nose_mid", 0.3f)))
        p("nose_tip_m", "Nose Tip", "nose_tip", MeshShapeType.SPHERE, Vec3(0.14f * nw, 0.11f, 0.13f), Vec3(0f, 0.01f, 0f), Vec3.Zero, profile.skinHex, skinM, skinR)
        p("nostril_l_m", "L Nostril Wing", "nostril_l", MeshShapeType.SPHERE, Vec3(0.085f * nw, 0.07f, 0.085f), Vec3.Zero, Vec3.Zero, profile.skinShadowHex, skinM, skinR)
        p("nostril_r_m", "R Nostril Wing", "nostril_r", MeshShapeType.SPHERE, Vec3(0.085f * nw, 0.07f, 0.085f), Vec3.Zero, Vec3.Zero, profile.skinShadowHex, skinM, skinR)

        // Ears
        p("ear_l_m", "Left Ear", "ear_upper_l", MeshShapeType.ELLIPSOID, Vec3(0.12f, 0.26f * earS, 0.18f), Vec3(0.02f, -0.06f, 0f), Vec3(0f, 0f, -12f), profile.skinShadowHex, skinM, skinR, listOf(SkinWeight("ear_lobe_l", 0.3f)))
        p("ear_r_m", "Right Ear", "ear_upper_r", MeshShapeType.ELLIPSOID, Vec3(0.12f, 0.26f * earS, 0.18f), Vec3(-0.02f, -0.06f, 0f), Vec3(0f, 0f, 12f), profile.skinShadowHex, skinM, skinR, listOf(SkinWeight("ear_lobe_r", 0.3f)))

        // Eyes (Sclera + Iris + Pupil)
        p("eyeball_l_m", "Left Eye Sclera", "eyeball_l", MeshShapeType.SPHERE, Vec3(0.16f * ez, 0.115f * ez, 0.12f * ez), Vec3.Zero, Vec3.Zero, profile.eyeScleraHex, 0.1f, 0.15f)
        p("iris_l_m", "Left Iris", "pupil_l", MeshShapeType.SPHERE, Vec3(0.086f * ez, 0.086f * ez, 0.04f), Vec3(0f, 0f, -0.015f), Vec3.Zero, profile.eyeIrisHex, 0.2f, 0.12f)
        p("pupil_l_m", "Left Pupil", "pupil_l", MeshShapeType.SPHERE, Vec3(0.044f * ez, 0.044f * ez, 0.032f), Vec3(0f, 0f, 0.002f), Vec3.Zero, "#111827", 0.1f, 0.1f)

        p("eyeball_r_m", "Right Eye Sclera", "eyeball_r", MeshShapeType.SPHERE, Vec3(0.16f * ez, 0.115f * ez, 0.12f * ez), Vec3.Zero, Vec3.Zero, profile.eyeScleraHex, 0.1f, 0.15f)
        p("iris_r_m", "Right Iris", "pupil_r", MeshShapeType.SPHERE, Vec3(0.086f * ez, 0.086f * ez, 0.04f), Vec3(0f, 0f, -0.015f), Vec3.Zero, profile.eyeIrisHex, 0.2f, 0.12f)
        p("pupil_r_m", "Right Pupil", "pupil_r", MeshShapeType.SPHERE, Vec3(0.044f * ez, 0.044f * ez, 0.032f), Vec3(0f, 0f, 0.002f), Vec3.Zero, "#111827", 0.1f, 0.1f)

        // Eyelids (Upper & Lower)
        p("lid_u_l", "L Upper Eyelid", "eyelid_upper_in_l", MeshShapeType.BOX, Vec3(0.18f * ez, 0.036f * ez, 0.09f), Vec3(0.042f * ez, 0.006f, 0.005f), Vec3(0f, 0f, -6f), profile.skinShadowHex, skinM, skinR, listOf(SkinWeight("eyelid_upper_out_l", 0.4f)))
        p("lid_d_l", "L Lower Eyelid", "eyelid_lower_in_l", MeshShapeType.BOX, Vec3(0.17f * ez, 0.028f * ez, 0.08f), Vec3(0.042f * ez, -0.006f, 0.004f), Vec3(0f, 0f, 4f), profile.skinShadowHex, skinM, skinR, listOf(SkinWeight("eyelid_lower_out_l", 0.4f)))
        p("lid_u_r", "R Upper Eyelid", "eyelid_upper_in_r", MeshShapeType.BOX, Vec3(0.18f * ez, 0.036f * ez, 0.09f), Vec3(-0.042f * ez, 0.006f, 0.005f), Vec3(0f, 0f, 6f), profile.skinShadowHex, skinM, skinR, listOf(SkinWeight("eyelid_upper_out_r", 0.4f)))
        p("lid_d_r", "R Lower Eyelid", "eyelid_lower_in_r", MeshShapeType.BOX, Vec3(0.17f * ez, 0.028f * ez, 0.08f), Vec3(-0.042f * ez, -0.006f, 0.004f), Vec3(0f, 0f, -4f), profile.skinShadowHex, skinM, skinR, listOf(SkinWeight("eyelid_lower_out_r", 0.4f)))

        // Eyebrows (Left & Right 2-segment arches)
        p("brow_l_1", "L Brow Inner", "brow_mid_in_l", MeshShapeType.CAPSULE, Vec3(0.145f * fw, 0.038f, 0.055f), Vec3(0.0f, 0.0f, 0.0f), Vec3(0f, 0f, 84f), profile.eyebrowHex, 0.05f, 0.72f, listOf(SkinWeight("brow_inner_l", 0.35f)))
        p("brow_l_2", "L Brow Outer", "brow_mid_out_l", MeshShapeType.CAPSULE, Vec3(0.115f * fw, 0.032f, 0.05f), Vec3(0.015f, -0.008f, -0.01f), Vec3(0f, 0f, 108f), profile.eyebrowHex, 0.05f, 0.72f, listOf(SkinWeight("brow_outer_l", 0.38f)))
        p("brow_r_1", "R Brow Inner", "brow_mid_in_r", MeshShapeType.CAPSULE, Vec3(0.145f * fw, 0.038f, 0.055f), Vec3(0.0f, 0.0f, 0.0f), Vec3(0f, 0f, -84f), profile.eyebrowHex, 0.05f, 0.72f, listOf(SkinWeight("brow_inner_r", 0.35f)))
        p("brow_r_2", "R Brow Outer", "brow_mid_out_r", MeshShapeType.CAPSULE, Vec3(0.115f * fw, 0.032f, 0.05f), Vec3(-0.015f, -0.008f, -0.01f), Vec3(0f, 0f, -108f), profile.eyebrowHex, 0.05f, 0.72f, listOf(SkinWeight("brow_outer_r", 0.38f)))

        // Mouth cavity, lips, corners & tongue
        p("mouth_cavity", "Oral Cavity", "mouth_root", MeshShapeType.ELLIPSOID, Vec3(0.24f * mw, 0.085f * lf, 0.14f), Vec3(0f, -0.01f, 0.045f), Vec3.Zero, profile.innerMouthHex, 0.05f, 0.85f)
        p("tongue_m", "Tongue", "tongue_tip", MeshShapeType.ELLIPSOID, Vec3(0.13f * mw, 0.048f, 0.14f), Vec3(0f, -0.01f, 0.05f), Vec3.Zero, "#E17B8A", 0.08f, 0.5f)
        p("lip_u_m", "Upper Lip", "lip_upper_c", MeshShapeType.ELLIPSOID, Vec3(0.28f * mw, 0.052f * lf, 0.09f), Vec3(0f, 0.01f, -0.005f), Vec3.Zero, profile.lipHex, 0.12f, 0.44f, listOf(SkinWeight("lip_upper_l", 0.22f), SkinWeight("lip_upper_r", 0.22f)))
        p("lip_l_m", "Lower Lip", "lip_lower_c", MeshShapeType.ELLIPSOID, Vec3(0.26f * mw, 0.064f * lf, 0.095f), Vec3(0f, -0.012f, 0.005f), Vec3.Zero, profile.lipHex, 0.12f, 0.42f, listOf(SkinWeight("lip_lower_l", 0.22f), SkinWeight("lip_lower_r", 0.22f)))
        p("corner_l_m", "L Mouth Corner", "mouth_corner_l", MeshShapeType.SPHERE, Vec3(0.052f, 0.042f, 0.055f), Vec3(-0.01f, 0f, 0.02f), Vec3.Zero, profile.lipHex, 0.08f, 0.5f)
        p("corner_r_m", "R Mouth Corner", "mouth_corner_r", MeshShapeType.SPHERE, Vec3(0.052f, 0.042f, 0.055f), Vec3(0.01f, 0f, 0.02f), Vec3.Zero, profile.lipHex, 0.08f, 0.5f)

        // Hair style volume matched to AI vision analysis
        if (profile.hairStyle != HeadHairStyle.BALD) {
            when (profile.hairStyle) {
                HeadHairStyle.BUZZ -> {
                    p("hair_cap", "Buzz Hair Cap", "skull_crown", MeshShapeType.ELLIPSOID, Vec3(0.87f * fw, 0.62f * fh, 0.90f), Vec3(0f, -0.08f, -0.05f), Vec3.Zero, hairHex, 0.05f, 0.85f)
                }
                HeadHairStyle.HELMET -> {
                    p("hair_shell", "Helmet Shell", "skull_crown", MeshShapeType.ELLIPSOID, Vec3(0.96f * fw, 0.86f * fh, 0.98f), Vec3(0f, -0.10f, -0.05f), Vec3.Zero, hairHex, 0.72f, 0.28f)
                    p("hair_crest", "Helmet Crest", "hair_top", MeshShapeType.BOX, Vec3(0.18f, 0.24f, 0.68f), Vec3(0f, 0.02f, -0.04f), Vec3.Zero, hairAccent, 0.75f, 0.25f)
                }
                HeadHairStyle.LONG, HeadHairStyle.MEDIUM -> {
                    val backDrop = if (profile.hairStyle == HeadHairStyle.LONG) 0.95f else 0.58f
                    p("hair_crown", "Hair Crown", "skull_crown", MeshShapeType.ELLIPSOID, Vec3(0.96f * fw, 0.74f * fh, 0.98f), Vec3(0f, -0.04f, -0.04f), Vec3.Zero, hairHex, 0.08f, 0.62f)
                    p("hair_fringe", "Hair Front Sweep", "hair_front_c", MeshShapeType.ELLIPSOID, Vec3(0.76f * fw, 0.26f, 0.34f), Vec3(0.06f, 0.02f, -0.04f), Vec3(0f, -10f, -12f), hairAccent, 0.1f, 0.55f)
                    p("hair_side_l", "L Hair Fall", "hair_temple_l", MeshShapeType.CAPSULE, Vec3(0.28f, backDrop, 0.34f), Vec3(0.08f, -backDrop * 0.34f, -0.12f), Vec3(0f, 0f, -8f), hairHex, 0.08f, 0.62f)
                    p("hair_side_r", "R Hair Fall", "hair_temple_r", MeshShapeType.CAPSULE, Vec3(0.28f, backDrop, 0.34f), Vec3(-0.08f, -backDrop * 0.34f, -0.12f), Vec3(0f, 0f, 8f), hairHex, 0.08f, 0.62f)
                    p("hair_back_m", "Back Hair Volume", "hair_back", MeshShapeType.ELLIPSOID, Vec3(0.90f * fw, backDrop * 0.95f, 0.44f), Vec3(0f, -0.18f, -0.04f), Vec3.Zero, hairHex, 0.08f, 0.62f)
                }
                HeadHairStyle.CURLY -> {
                    p("hair_crown", "Curly Volume", "skull_crown", MeshShapeType.SPHERE, Vec3(1.06f * fw, 0.88f * fh, 1.02f), Vec3(0f, 0.04f, -0.04f), Vec3.Zero, hairHex, 0.04f, 0.82f)
                    p("hair_puff_l", "L Curl Cluster", "hair_temple_l", MeshShapeType.SPHERE, Vec3(0.46f, 0.44f, 0.46f), Vec3(0.10f, 0.04f, -0.06f), Vec3.Zero, hairAccent, 0.04f, 0.8f)
                    p("hair_puff_r", "R Curl Cluster", "hair_temple_r", MeshShapeType.SPHERE, Vec3(0.46f, 0.44f, 0.46f), Vec3(-0.10f, 0.04f, -0.06f), Vec3.Zero, hairHex, 0.04f, 0.8f)
                }
                else -> {
                    // SHORT / SPIKY sculpted hair
                    val topH = if (profile.hairStyle == HeadHairStyle.SPIKY) 0.46f else 0.36f
                    p("hair_crown", "Hair Crown", "skull_crown", MeshShapeType.ELLIPSOID, Vec3(0.94f * fw, 0.72f * fh, 0.96f), Vec3(0f, -0.04f, -0.06f), Vec3.Zero, hairHex, 0.1f, 0.56f)
                    p("hair_wave_top", "Hair Crest Wave", "hair_top", MeshShapeType.ELLIPSOID, Vec3(0.78f * fw, topH, 0.62f), Vec3(-0.08f, 0.02f, 0.06f), Vec3(8f, 0f, -14f), hairHex, 0.12f, 0.52f)
                    p("hair_streak", "Hair Accent Streak", "hair_front_c", MeshShapeType.ELLIPSOID, Vec3(0.56f * fw, 0.20f, 0.32f), Vec3(-0.12f, 0.08f, -0.04f), Vec3(-12f, -18f, -24f), hairAccent, 0.28f, 0.38f)
                    p("hair_side_l", "L Temple Hair", "hair_temple_l", MeshShapeType.ELLIPSOID, Vec3(0.28f, 0.42f, 0.42f), Vec3(0.06f, -0.04f, -0.08f), Vec3(0f, 0f, -10f), hairHex, 0.1f, 0.56f)
                    p("hair_side_r", "R Temple Hair", "hair_temple_r", MeshShapeType.ELLIPSOID, Vec3(0.28f, 0.42f, 0.42f), Vec3(-0.06f, -0.04f, -0.08f), Vec3(0f, 0f, 10f), hairHex, 0.1f, 0.56f)
                    p("hair_back_m", "Back Hair", "hair_back", MeshShapeType.ELLIPSOID, Vec3(0.84f * fw, 0.48f, 0.36f), Vec3(0f, 0.06f, 0.02f), Vec3.Zero, hairHex, 0.1f, 0.56f)
                }
            }
        }

        if (profile.hasBeard) {
            p("beard_jaw", "Beard Jaw", "jaw_tip", MeshShapeType.ELLIPSOID, Vec3(0.62f * jw, 0.28f * cl, 0.42f), Vec3(0f, -0.02f, -0.14f), Vec3.Zero, profile.beardHex, 0.05f, 0.85f, listOf(SkinWeight("jaw_base", 0.35f)))
            p("mustache", "Mustache", "lip_upper_c", MeshShapeType.ELLIPSOID, Vec3(0.32f * mw, 0.058f, 0.085f), Vec3(0f, 0.052f, -0.01f), Vec3.Zero, profile.beardHex, 0.05f, 0.85f)
        }

        if (profile.hasGlasses) {
            p("frame_l", "L Glasses Rim", "eye_socket_l", MeshShapeType.BOX, Vec3(0.26f * ez, 0.16f * ez, 0.032f), Vec3(0f, 0f, 0.145f), Vec3.Zero, profile.glassesHex, 0.72f, 0.25f)
            p("frame_r", "R Glasses Rim", "eye_socket_r", MeshShapeType.BOX, Vec3(0.26f * ez, 0.16f * ez, 0.032f), Vec3(0f, 0f, 0.145f), Vec3.Zero, profile.glassesHex, 0.72f, 0.25f)
            p("bridge", "Glasses Bridge", "nose_bridge", MeshShapeType.BOX, Vec3(0.14f, 0.028f, 0.03f), Vec3(0f, -0.01f, 0.11f), Vec3.Zero, profile.glassesHex, 0.72f, 0.25f)
        }

        val rawModel = RiggedModel3D(
            id = UUID.randomUUID().toString(),
            title = profile.title,
            category = "Head Clone",
            description = profile.description,
            joints = joints,
            meshParts = parts,
            confidenceScore = profile.confidence,
            riggingNotes = "${joints.size}-joint facial skeleton (${parts.size} layered parts) for close-up chat, blinking, gaze, brows, jaw, and lip-sync. ${profile.riggingNotes}".trim()
        )

        return RigFkSolver.normalizeModelScaleAndGrounding(rawModel)
    }
}
