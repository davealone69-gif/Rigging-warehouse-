package com.example.engine

import com.example.model.BoneGroup
import com.example.model.FacialExpression
import com.example.model.MeshPart
import com.example.model.PosePreset
import com.example.model.RigJoint
import com.example.model.RiggedModel3D
import com.example.model.Vec3
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class Mat4(val m: FloatArray = FloatArray(16)) {

    operator fun times(o: Mat4): Mat4 {
        val out = FloatArray(16)
        for (row in 0..3) {
            for (col in 0..3) {
                var sum = 0f
                for (k in 0..3) {
                    sum += m[row * 4 + k] * o.m[k * 4 + col]
                }
                out[row * 4 + col] = sum
            }
        }
        return Mat4(out)
    }

    fun transformPoint(v: Vec3): Vec3 {
        val x = m[0] * v.x + m[1] * v.y + m[2] * v.z + m[3]
        val y = m[4] * v.x + m[5] * v.y + m[6] * v.z + m[7]
        val z = m[8] * v.x + m[9] * v.y + m[10] * v.z + m[11]
        return Vec3(x, y, z)
    }

    fun transformDirection(v: Vec3): Vec3 {
        val x = m[0] * v.x + m[1] * v.y + m[2] * v.z
        val y = m[4] * v.x + m[5] * v.y + m[6] * v.z
        val z = m[8] * v.x + m[9] * v.y + m[10] * v.z
        return Vec3(x, y, z)
    }

    fun translation(): Vec3 = Vec3(m[3], m[7], m[11])

    companion object {
        fun identity(): Mat4 = Mat4(
            floatArrayOf(
                1f, 0f, 0f, 0f,
                0f, 1f, 0f, 0f,
                0f, 0f, 1f, 0f,
                0f, 0f, 0f, 1f
            )
        )

        fun translation(t: Vec3): Mat4 = Mat4(
            floatArrayOf(
                1f, 0f, 0f, t.x,
                0f, 1f, 0f, t.y,
                0f, 0f, 1f, t.z,
                0f, 0f, 0f, 1f
            )
        )

        fun scale(s: Vec3): Mat4 = Mat4(
            floatArrayOf(
                s.x, 0f, 0f, 0f,
                0f, s.y, 0f, 0f,
                0f, 0f, s.z, 0f,
                0f, 0f, 0f, 1f
            )
        )

        fun rotationEulerDeg(deg: Vec3): Mat4 {
            val rx = (deg.x * PI / 180.0).toFloat()
            val ry = (deg.y * PI / 180.0).toFloat()
            val rz = (deg.z * PI / 180.0).toFloat()
            val cx = cos(rx); val sx = sin(rx)
            val cy = cos(ry); val sy = sin(ry)
            val cz = cos(rz); val sz = sin(rz)

            val matX = Mat4(
                floatArrayOf(
                    1f, 0f, 0f, 0f,
                    0f, cx, -sx, 0f,
                    0f, sx, cx, 0f,
                    0f, 0f, 0f, 1f
                )
            )
            val matY = Mat4(
                floatArrayOf(
                    cy, 0f, sy, 0f,
                    0f, 1f, 0f, 0f,
                    -sy, 0f, cy, 0f,
                    0f, 0f, 0f, 1f
                )
            )
            val matZ = Mat4(
                floatArrayOf(
                    cz, -sz, 0f, 0f,
                    sz, cz, 0f, 0f,
                    0f, 0f, 1f, 0f,
                    0f, 0f, 0f, 1f
                )
            )
            return matY * matX * matZ
        }

        fun trs(t: Vec3, rotDeg: Vec3, s: Vec3 = Vec3.One): Mat4 {
            return translation(t) * rotationEulerDeg(rotDeg) * scale(s)
        }
    }
}

data class SolvedRigPose(
    val jointWorldMatrices: Map<String, Mat4>,
    val jointWorldPositions: Map<String, Vec3>,
    val appliedLocalRotations: Map<String, Vec3>,
    val meshScaleOverrides: Map<String, Vec3> = emptyMap(),
    val meshOffsetOverrides: Map<String, Vec3> = emptyMap(),
    val meshColorOverrides: Map<String, String> = emptyMap(),
    val meshEmissiveOverrides: Map<String, Float> = emptyMap(),
    val vampireTransform: VampireTransformSnapshot? = null
)

object RigFkSolver {

    /**
     * Evaluates forward kinematics for every joint in hierarchical order,
     * combining preset procedural animation with interactive user Euler overrides.
     */
    fun solve(
        model: RiggedModel3D,
        manualRotations: Map<String, Vec3>,
        preset: PosePreset,
        timeSec: Float,
        expression: FacialExpression = FacialExpression.NEUTRAL,
        speechAmplitude: Float = 0f,
        beastMorph: Float = 0f,
        fangExtension: Float = 0f
    ): SolvedRigPose {
        val isHeadClone = model.category.contains("head", ignoreCase = true) || model.joints.size >= 58
        val isVampireRig = isHeadClone && ElenithFacialRig.isVampireDentalRig(model)
        val isQuadruped = !isHeadClone && (
            model.category.contains("quad", ignoreCase = true) ||
                model.category.contains("fox", ignoreCase = true) ||
                model.joints.any { it.name.contains("front_left", ignoreCase = true) || it.name.contains("hind", ignoreCase = true) }
            )

        val vampState = if (isHeadClone) {
            ArkitBlendshapes.evaluateSequence(beastMorph, fangExtension, expression, speechAmplitude)
        } else null

        val jointMap = model.joints.associateBy { it.id }
        val worldMatrices = LinkedHashMap<String, Mat4>(model.joints.size)
        val worldPositions = LinkedHashMap<String, Vec3>(model.joints.size)
        val appliedRotations = LinkedHashMap<String, Vec3>(model.joints.size)

        val rootOffsetAnim = if (isHeadClone) Vec3.Zero else computeRootMotion(preset, timeSec, isQuadruped)
        val visiting = HashSet<String>()

        fun evaluate(jointId: String): Mat4 {
            worldMatrices[jointId]?.let { return it }
            val joint = jointMap[jointId] ?: return Mat4.identity()
            if (!visiting.add(jointId)) return Mat4.identity() // Cycle safety

            val presetRot = if (isHeadClone) {
                computeHeadCloneJointRotation(joint, preset, timeSec, expression, speechAmplitude, vampState)
            } else {
                computeProceduralJointRotation(joint, preset, timeSec, isQuadruped)
            }
            val manualRot = manualRotations[jointId] ?: Vec3.Zero
            val totalRot = presetRot + manualRot
            appliedRotations[jointId] = totalRot

            val morphOffset = if (vampState != null) {
                computeVampireJointOffset(joint, vampState, isVampireRig)
            } else Vec3.Zero

            val localOffset = if (joint.parentId == null) {
                joint.restOffset + rootOffsetAnim + morphOffset
            } else {
                joint.restOffset + morphOffset
            }

            val localMat = Mat4.translation(localOffset) * Mat4.rotationEulerDeg(totalRot)
            val parentMat = joint.parentId?.let { parentId ->
                if (jointMap.containsKey(parentId)) evaluate(parentId) else Mat4.identity()
            } ?: Mat4.identity()

            val worldMat = parentMat * localMat
            worldMatrices[jointId] = worldMat
            worldPositions[jointId] = worldMat.translation()
            visiting.remove(jointId)
            return worldMat
        }

        for (joint in model.joints) {
            evaluate(joint.id)
        }

        val scaleOverrides = mutableMapOf<String, Vec3>()
        val offsetOverrides = mutableMapOf<String, Vec3>()
        val colorOverrides = mutableMapOf<String, String>()
        val emissiveOverrides = mutableMapOf<String, Float>()

        if (vampState != null) {
            for (part in model.meshParts) {
                when (part.id) {
                    "upper_fang_l_m", "upper_fang_r_m" -> {
                        val grow = 0.55f + vampState.fangUpperLength * 1.45f
                        val width = 0.92f + vampState.fangUpperLength * 0.25f
                        scaleOverrides[part.id] = Vec3(part.scale.x * width, part.scale.y * grow, part.scale.z * width)
                        // Grow smoothly downward from upper gum socket
                        offsetOverrides[part.id] = Vec3(
                            part.offset.x,
                            part.offset.y - vampState.fangUpperLength * part.scale.y * 0.55f,
                            part.offset.z
                        )
                    }
                    "lower_fang_l_m", "lower_fang_r_m" -> {
                        val grow = 0.55f + vampState.fangLowerLength * 1.25f
                        scaleOverrides[part.id] = Vec3(part.scale.x, part.scale.y * grow, part.scale.z)
                        offsetOverrides[part.id] = Vec3(
                            part.offset.x,
                            part.offset.y + vampState.fangLowerLength * part.scale.y * 0.42f,
                            part.offset.z
                        )
                    }
                    "iris_l_m", "iris_r_m" -> {
                        if (vampState.eyeGlow > 0.02f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#FF1E38", vampState.eyeGlow)
                            emissiveOverrides[part.id] = vampState.eyeGlow * 0.85f
                        }
                    }
                    "pupil_l_m", "pupil_r_m" -> {
                        if (vampState.eyeNarrow > 0.05f) {
                            // Vertical predator slit pupil narrowing
                            scaleOverrides[part.id] = Vec3(
                                part.scale.x * (1f - vampState.eyeNarrow * 0.52f),
                                part.scale.y * (1f + vampState.eyeNarrow * 0.24f),
                                part.scale.z
                            )
                        }
                    }
                    "jaw_mesh" -> {
                        if (vampState.jawWiden > 0.02f) {
                            scaleOverrides[part.id] = Vec3(
                                part.scale.x * (1f + vampState.jawWiden * 0.20f),
                                part.scale.y * (1f + vampState.jawWiden * 0.08f),
                                part.scale.z * (1f + vampState.jawForward * 0.14f)
                            )
                        }
                        if (vampState.skinCrimsonGrowth > 0.02f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#7B2232", vampState.skinCrimsonGrowth * 0.72f)
                        }
                    }
                    "cheek_l", "cheek_r" -> {
                        if (vampState.jawWiden > 0.02f) {
                            scaleOverrides[part.id] = Vec3(
                                part.scale.x * (1f + vampState.jawWiden * 0.18f),
                                part.scale.y * (1f - vampState.jawWiden * 0.06f),
                                part.scale.z * (1f + vampState.jawWiden * 0.12f)
                            )
                        }
                        if (vampState.skinCrimsonGrowth > 0.02f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#8C1E33", vampState.skinCrimsonGrowth * 0.85f)
                        }
                    }
                    "forehead" -> {
                        if (vampState.skinCrimsonGrowth > 0.02f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#7A1F2E", vampState.skinCrimsonGrowth * 0.65f)
                        }
                    }
                    "cranium" -> {
                        if (vampState.skinCrimsonGrowth > 0.02f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#9B6D6C", vampState.skinCrimsonGrowth * 0.45f)
                        }
                    }
                    "chin_mesh", "ear_l_m", "ear_r_m" -> {
                        if (vampState.skinCrimsonGrowth > 0.02f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#701C2A", vampState.skinCrimsonGrowth * 0.68f)
                        }
                    }
                    "lip_u_m", "lip_l_m", "corner_l_m", "corner_r_m" -> {
                        if (vampState.skinCrimsonGrowth > 0.02f || vampState.lipCurl > 0.1f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#5E1120", maxOf(vampState.skinCrimsonGrowth, vampState.lipCurl * 0.4f))
                        }
                    }
                    "upper_gum_arch_m", "lower_gum_arch_m" -> {
                        if (vampState.fangReveal > 0.1f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#5C1220", vampState.fangReveal * 0.6f)
                        }
                    }
                    "eyeball_l_m", "eyeball_r_m" -> {
                        if (vampState.skinCrimsonGrowth > 0.1f) {
                            colorOverrides[part.id] = ArkitBlendshapes.lerpHex(part.colorHex, "#C89D9E", vampState.skinCrimsonGrowth * 0.55f)
                        }
                    }
                }
            }
        }

        return SolvedRigPose(
            jointWorldMatrices = worldMatrices,
            jointWorldPositions = worldPositions,
            appliedLocalRotations = appliedRotations,
            meshScaleOverrides = scaleOverrides,
            meshOffsetOverrides = offsetOverrides,
            meshColorOverrides = colorOverrides,
            meshEmissiveOverrides = emissiveOverrides,
            vampireTransform = vampState
        )
    }

    private fun computeVampireJointOffset(
        joint: RigJoint,
        vamp: VampireTransformSnapshot,
        isVampireRig: Boolean
    ): Vec3 {
        val id = joint.id
        return when {
            isVampireRig && id == "jaw_base" -> Vec3(0f, 0f, vamp.jawForward * 0.042f)
            isVampireRig && id.startsWith("upper_fang_") -> Vec3(0f, -vamp.fangUpperLength * 0.028f, 0.004f * vamp.fangUpperLength)
            isVampireRig && id.startsWith("lower_fang_") -> Vec3(0f, vamp.fangLowerLength * 0.020f, 0.003f * vamp.fangLowerLength)
            id.startsWith("lip_upper") -> Vec3(0f, vamp.snarlUpper * 0.048f, vamp.lipCurl * 0.014f)
            id.startsWith("lip_lower") -> Vec3(0f, -vamp.snarlLower * 0.036f, vamp.lipCurl * 0.010f)
            id.startsWith("cheek_upper_") -> {
                val side = if (id.endsWith("_l")) 1f else -1f
                Vec3(side * vamp.jawWiden * 0.024f, vamp.jawWiden * 0.014f, 0.01f * vamp.jawWiden)
            }
            else -> Vec3.Zero
        }
    }

    private fun computeHeadCloneJointRotation(
        joint: RigJoint,
        preset: PosePreset,
        t: Float,
        expression: FacialExpression,
        speechAmplitude: Float,
        vamp: VampireTransformSnapshot?
    ): Vec3 {
        val hasVampActivity = vamp != null && (
            vamp.beastMorph > 0.01f || vamp.fangReveal > 0.01f || vamp.eyeGlow > 0.01f
            )
        if (preset == PosePreset.T_POSE && speechAmplitude <= 0.01f && expression == FacialExpression.NEUTRAL && !hasVampActivity) {
            return Vec3.Zero
        }

        val id = joint.id
        // Natural blink curve every ~3.8 seconds
        val blinkCycle = t % 3.8f
        val blinkAmount = when {
            blinkCycle in 3.45f..3.60f -> (blinkCycle - 3.45f) / 0.15f
            blinkCycle in 3.60f..3.76f -> 1f - (blinkCycle - 3.60f) / 0.16f
            else -> 0f
        }

        val effectiveTalk = maxOf(
            speechAmplitude.coerceIn(0f, 1f),
            if (preset == PosePreset.WAVE || preset == PosePreset.ACTION) 0.55f else 0f
        )
        val syllableWave = (abs(sin(t * 11.5f)) * 0.65f + abs(sin(t * 17.3f + 0.8f)) * 0.35f) * effectiveTalk

        val eyeNarrow = vamp?.eyeNarrow ?: 0f
        val browPredator = vamp?.browPredator ?: 0f
        val lipCurl = vamp?.lipCurl ?: 0f
        val snarlUpper = vamp?.snarlUpper ?: 0f
        val snarlLower = vamp?.snarlLower ?: 0f
        val jawExtremeOpen = vamp?.jawExtremeOpen ?: 0f
        val roarShake = if (jawExtremeOpen > 0.72f) sin(t * 28f) * 1.8f * jawExtremeOpen else 0f

        val exprBrowTilt = when (expression) {
            FacialExpression.HAPPY -> -6f
            FacialExpression.SURPRISED -> -18f
            FacialExpression.THINKING -> 8f
            FacialExpression.CURIOUS -> -12f
            FacialExpression.SAD -> 14f
            FacialExpression.VAMPIRE_GRIN -> 6f
            FacialExpression.PREDATOR -> 16f
            FacialExpression.SNARL -> 20f
            FacialExpression.FERAL_ROAR -> 24f
            FacialExpression.NEUTRAL -> 0f
        } + browPredator * 18f

        val exprSmileCorner = when (expression) {
            FacialExpression.HAPPY -> -18f
            FacialExpression.VAMPIRE_GRIN -> -24f
            FacialExpression.SURPRISED -> 12f
            FacialExpression.CURIOUS -> -6f
            FacialExpression.SAD -> 16f
            FacialExpression.SNARL -> -20f
            FacialExpression.FERAL_ROAR -> -14f
            else -> 0f
        }

        return when {
            id == "neck_mid" -> Vec3(
                sin(t * 1.4f) * 2.5f + if (effectiveTalk > 0.1f) sin(t * 4.2f) * 2.8f else 0f - jawExtremeOpen * 8f,
                sin(t * 0.85f) * 4.5f,
                if (expression == FacialExpression.CURIOUS || expression == FacialExpression.THINKING) 5f else sin(t * 0.7f) * 1.8f
            )
            id == "head_root" -> Vec3(
                when (expression) {
                    FacialExpression.SURPRISED -> -6f
                    FacialExpression.SAD -> 8f
                    FacialExpression.THINKING -> -4f
                    FacialExpression.PREDATOR -> 10f
                    FacialExpression.FERAL_ROAR -> -14f
                    else -> sin(t * 1.9f) * 3.0f
                } + if (effectiveTalk > 0.1f) sin(t * 5.2f) * 3.4f else 0f + roarShake,
                sin(t * 0.9f) * (if (preset == PosePreset.WALK) 14f else 7f) +
                    if (expression == FacialExpression.THINKING) -9f else 0f,
                if (expression == FacialExpression.CURIOUS) -7f else sin(t * 1.1f) * 2.5f
            )
            id == "jaw_base" -> Vec3(
                (if (expression == FacialExpression.SURPRISED) 16f else if (expression == FacialExpression.HAPPY) 5f else 0f) +
                    syllableWave * 22f +
                    (if (expression == FacialExpression.VAMPIRE_GRIN) 6f else 0f) +
                    jawExtremeOpen * 34f +
                    lipCurl * 6f,
                0f,
                0f
            )
            id == "jaw_tip" -> Vec3(syllableWave * 8f + jawExtremeOpen * 6f, 0f, 0f)
            id == "tongue_base" -> Vec3(jawExtremeOpen * 8f - syllableWave * 4f, sin(t * 6f) * (effectiveTalk + jawExtremeOpen * 0.35f) * 6f, 0f)
            id == "tongue_mid" -> Vec3(-syllableWave * 8f + jawExtremeOpen * 10f, sin(t * 7.5f + 0.5f) * effectiveTalk * 7f, 0f)
            id == "tongue_tip" -> Vec3(-syllableWave * 14f - jawExtremeOpen * 12f, sin(t * 9f) * (effectiveTalk + jawExtremeOpen * 0.4f) * 8f, 0f)
            id.startsWith("eyeball_") -> Vec3(
                (if (expression == FacialExpression.THINKING) -10f else sin(t * 1.3f) * 4f) - if (expression == FacialExpression.PREDATOR) 6f else 0f,
                if (expression == FacialExpression.THINKING) 12f else sin(t * 0.8f) * 8f,
                0f
            )
            id.startsWith("eyelid_upper") -> Vec3(
                blinkAmount * 48f +
                    if (expression == FacialExpression.SURPRISED || expression == FacialExpression.FERAL_ROAR) -12f else 0f +
                    eyeNarrow * 18f,
                0f,
                if (id.endsWith("_l")) -browPredator * 10f else browPredator * 10f
            )
            id.startsWith("eyelid_lower") -> Vec3(
                -blinkAmount * 14f +
                    (if (expression == FacialExpression.HAPPY || expression == FacialExpression.VAMPIRE_GRIN) -8f else 0f) -
                    eyeNarrow * 16f,
                0f,
                0f
            )
            id.startsWith("brow_inner") -> Vec3(
                exprBrowTilt + if (effectiveTalk > 0.1f) -abs(sin(t * 3.5f)) * 5f else 0f,
                0f,
                when {
                    expression == FacialExpression.SAD && id.endsWith("_l") -> 14f
                    expression == FacialExpression.SAD && id.endsWith("_r") -> -14f
                    expression == FacialExpression.THINKING && id.endsWith("_l") -> -10f
                    expression == FacialExpression.CURIOUS && id.endsWith("_r") -> -12f
                    (browPredator > 0.1f || expression == FacialExpression.PREDATOR) && id.endsWith("_l") -> -16f * maxOf(browPredator, 0.8f)
                    (browPredator > 0.1f || expression == FacialExpression.PREDATOR) && id.endsWith("_r") -> 16f * maxOf(browPredator, 0.8f)
                    else -> 0f
                }
            )
            id.startsWith("brow_mid") -> Vec3(exprBrowTilt * 0.7f, 0f, 0f)
            id.startsWith("mouth_corner_l") -> Vec3(exprSmileCorner - snarlUpper * 16f, 0f, if (expression == FacialExpression.HAPPY || expression == FacialExpression.VAMPIRE_GRIN) -16f else -lipCurl * 12f)
            id.startsWith("mouth_corner_r") -> Vec3(exprSmileCorner - snarlUpper * 16f, 0f, if (expression == FacialExpression.HAPPY || expression == FacialExpression.VAMPIRE_GRIN) 16f else lipCurl * 12f)
            id.startsWith("lip_upper") -> Vec3(-syllableWave * 10f - snarlUpper * 28f - if (expression == FacialExpression.SURPRISED) 8f else 0f, 0f, 0f)
            id.startsWith("lip_lower") -> Vec3(syllableWave * 12f + snarlLower * 24f + if (expression == FacialExpression.SURPRISED) 8f else 0f, 0f, 0f)
            id.startsWith("cheek_") && (expression == FacialExpression.HAPPY || lipCurl > 0.2f) -> Vec3(-6f - lipCurl * 8f, 0f, 0f)
            else -> Vec3.Zero
        }
    }

    private fun computeRootMotion(preset: PosePreset, t: Float, isQuadruped: Boolean): Vec3 {
        return when (preset) {
            PosePreset.T_POSE -> Vec3.Zero
            PosePreset.IDLE -> Vec3(0f, sin(t * 2.1f) * 0.018f, 0f)
            PosePreset.WALK -> {
                val bob = kotlin.math.abs(sin(t * 4.8f)) * if (isQuadruped) 0.03f else 0.055f
                Vec3(sin(t * 2.4f) * 0.025f, bob, 0f)
            }
            PosePreset.WAVE -> Vec3(0f, sin(t * 2.6f) * 0.02f, 0f)
            PosePreset.ACTION -> Vec3(0f, sin(t * 3.6f) * 0.045f, 0f)
            PosePreset.CROUCH -> Vec3(0f, -0.22f, 0f)
            PosePreset.WING_FOLD -> Vec3.Zero
            PosePreset.WING_SPREAD -> Vec3(0f, 0.04f, 0f)
            PosePreset.WING_FLAP -> Vec3(0f, sin(t * 4.2f - 0.6f) * 0.09f + 0.06f, 0f)
        }
    }

    private fun computeProceduralJointRotation(
        joint: RigJoint,
        preset: PosePreset,
        t: Float,
        isQuadruped: Boolean
    ): Vec3 {
        if (preset == PosePreset.T_POSE) return Vec3.Zero
        val n = (joint.name + " " + joint.id).lowercase()

        val isUpper = n.contains("upper") || n.contains("thigh") || n.contains("hip") || n.contains("shoulder") || n.contains("humerus") || n.contains("femur")
        val isLower = n.contains("fore") || n.contains("elbow") || n.contains("knee") || n.contains("shin") || n.contains("calf") || n.contains("tibia") || n.contains("radius")
        val isHandOrFoot = n.contains("hand") || n.contains("wrist") || n.contains("foot") || n.contains("ankle") || n.contains("paw")
        val isClavicle = n.contains("clav") || n.contains("collar")

        return when (preset) {
            PosePreset.T_POSE -> Vec3.Zero

            PosePreset.IDLE -> when {
                joint.boneGroup == BoneGroup.SPINE -> Vec3(sin(t * 2.1f) * 3.5f, sin(t * 1.1f) * 2f, 0f)
                joint.boneGroup == BoneGroup.HEAD -> Vec3(sin(t * 1.8f + 0.5f) * 4f, sin(t * 0.9f) * 10f, 0f)
                joint.boneGroup == BoneGroup.LEFT_ARM && isUpper && !isClavicle -> Vec3(sin(t * 2.1f) * 3f, 0f, -5f - sin(t * 2.1f) * 2f)
                joint.boneGroup == BoneGroup.RIGHT_ARM && isUpper && !isClavicle -> Vec3(sin(t * 2.1f + 0.4f) * 3f, 0f, 5f + sin(t * 2.1f) * 2f)
                joint.boneGroup == BoneGroup.TAIL -> Vec3(sin(t * 2.8f) * 8f, sin(t * 3.2f) * 16f, 0f)
                joint.boneGroup == BoneGroup.WING_LEFT || joint.boneGroup == BoneGroup.WING_RIGHT -> computeWingJointRotation(joint, PosePreset.IDLE, t)
                else -> Vec3.Zero
            }

            PosePreset.WALK -> {
                val w = t * 4.8f
                val s = sin(w)
                val c = cos(w)
                when {
                    joint.boneGroup == BoneGroup.SPINE -> Vec3(if (isQuadruped) s * 4f else 5f, -s * 7f, s * 3f)
                    joint.boneGroup == BoneGroup.HEAD -> Vec3(sin(w * 2f) * 3f, s * 4f, 0f)
                    joint.boneGroup == BoneGroup.TAIL -> Vec3(cos(w) * 9f, sin(w) * 22f, 0f)
                    joint.boneGroup == BoneGroup.LEFT_LEG && isUpper -> Vec3(s * 32f, 0f, 0f)
                    joint.boneGroup == BoneGroup.RIGHT_LEG && isUpper -> Vec3(-s * 32f, 0f, 0f)
                    joint.boneGroup == BoneGroup.LEFT_LEG && isLower -> Vec3(maxOf(0f, -c) * -36f - 6f, 0f, 0f)
                    joint.boneGroup == BoneGroup.RIGHT_LEG && isLower -> Vec3(maxOf(0f, c) * -36f - 6f, 0f, 0f)
                    joint.boneGroup == BoneGroup.LEFT_LEG && isHandOrFoot -> Vec3(c * 14f, 0f, 0f)
                    joint.boneGroup == BoneGroup.RIGHT_LEG && isHandOrFoot -> Vec3(-c * 14f, 0f, 0f)
                    joint.boneGroup == BoneGroup.LEFT_ARM && isUpper && !isClavicle -> Vec3(-s * 28f, 0f, if (isQuadruped) 0f else -4f)
                    joint.boneGroup == BoneGroup.RIGHT_ARM && isUpper && !isClavicle -> Vec3(s * 28f, 0f, if (isQuadruped) 0f else 4f)
                    joint.boneGroup == BoneGroup.LEFT_ARM && isLower -> Vec3(if (isQuadruped) maxOf(0f, c) * -28f else 22f + s * 10f, 0f, 0f)
                    joint.boneGroup == BoneGroup.RIGHT_ARM && isLower -> Vec3(if (isQuadruped) maxOf(0f, -c) * -28f else 22f - s * 10f, 0f, 0f)
                    else -> Vec3.Zero
                }
            }

            PosePreset.WAVE -> when {
                joint.boneGroup == BoneGroup.RIGHT_ARM && isUpper && !isClavicle -> Vec3(24f, 0f, 118f)
                joint.boneGroup == BoneGroup.RIGHT_ARM && isLower -> Vec3(12f, 0f, 22f + sin(t * 7.5f) * 26f)
                joint.boneGroup == BoneGroup.RIGHT_ARM && isHandOrFoot -> Vec3(0f, 0f, sin(t * 7.5f + 0.5f) * 18f)
                joint.boneGroup == BoneGroup.LEFT_ARM && isUpper && !isClavicle -> Vec3(sin(t * 2.6f) * 6f, 0f, -10f)
                joint.boneGroup == BoneGroup.HEAD -> Vec3(-4f, -8f + sin(t * 2.6f) * 5f, -5f)
                joint.boneGroup == BoneGroup.SPINE -> Vec3(0f, -6f, 4f)
                joint.boneGroup == BoneGroup.TAIL -> Vec3(12f, sin(t * 6.5f) * 28f, 0f)
                else -> Vec3.Zero
            }

            PosePreset.ACTION -> {
                val p = sin(t * 3.6f)
                when {
                    joint.boneGroup == BoneGroup.SPINE -> Vec3(16f + p * 6f, -18f + p * 8f, 0f)
                    joint.boneGroup == BoneGroup.HEAD -> Vec3(-12f, 18f, 0f)
                    joint.boneGroup == BoneGroup.LEFT_ARM && isUpper && !isClavicle -> Vec3(58f + p * 18f, 14f, -24f)
                    joint.boneGroup == BoneGroup.LEFT_ARM && isLower -> Vec3(68f, 0f, 0f)
                    joint.boneGroup == BoneGroup.RIGHT_ARM && isUpper && !isClavicle -> Vec3(-35f - p * 14f, -18f, 34f)
                    joint.boneGroup == BoneGroup.RIGHT_ARM && isLower -> Vec3(52f, 0f, 0f)
                    joint.boneGroup == BoneGroup.LEFT_LEG && isUpper -> Vec3(32f, 0f, -8f)
                    joint.boneGroup == BoneGroup.LEFT_LEG && isLower -> Vec3(-38f, 0f, 0f)
                    joint.boneGroup == BoneGroup.RIGHT_LEG && isUpper -> Vec3(-24f, 0f, 8f)
                    joint.boneGroup == BoneGroup.RIGHT_LEG && isLower -> Vec3(-22f, 0f, 0f)
                    joint.boneGroup == BoneGroup.TAIL -> Vec3(18f, p * 26f, 0f)
                    else -> Vec3.Zero
                }
            }

            PosePreset.CROUCH -> when {
                joint.boneGroup == BoneGroup.SPINE -> Vec3(22f, 0f, 0f)
                joint.boneGroup == BoneGroup.HEAD -> Vec3(-18f, 0f, 0f)
                joint.boneGroup == BoneGroup.LEFT_LEG && isUpper -> Vec3(52f, 0f, -8f)
                joint.boneGroup == BoneGroup.RIGHT_LEG && isUpper -> Vec3(52f, 0f, 8f)
                joint.boneGroup == BoneGroup.LEFT_LEG && isLower -> Vec3(-74f, 0f, 0f)
                joint.boneGroup == BoneGroup.RIGHT_LEG && isLower -> Vec3(-74f, 0f, 0f)
                joint.boneGroup == BoneGroup.LEFT_LEG && isHandOrFoot -> Vec3(22f, 0f, 0f)
                joint.boneGroup == BoneGroup.RIGHT_LEG && isHandOrFoot -> Vec3(22f, 0f, 0f)
                joint.boneGroup == BoneGroup.LEFT_ARM && isUpper && !isClavicle -> Vec3(24f, 0f, -16f)
                joint.boneGroup == BoneGroup.RIGHT_ARM && isUpper && !isClavicle -> Vec3(24f, 0f, 16f)
                joint.boneGroup == BoneGroup.LEFT_ARM && isLower -> Vec3(36f, 0f, 0f)
                joint.boneGroup == BoneGroup.RIGHT_ARM && isLower -> Vec3(36f, 0f, 0f)
                joint.boneGroup == BoneGroup.WING_LEFT || joint.boneGroup == BoneGroup.WING_RIGHT -> computeWingJointRotation(joint, PosePreset.WING_FOLD, t)
                else -> Vec3.Zero
            }

            PosePreset.WING_FOLD, PosePreset.WING_SPREAD, PosePreset.WING_FLAP -> when {
                joint.boneGroup == BoneGroup.WING_LEFT || joint.boneGroup == BoneGroup.WING_RIGHT ->
                    computeWingJointRotation(joint, preset, t)
                preset == PosePreset.WING_FLAP && joint.boneGroup == BoneGroup.SPINE ->
                    Vec3(6f + sin(t * 4.2f) * 4f, 0f, 0f)
                preset == PosePreset.WING_SPREAD && joint.boneGroup == BoneGroup.SPINE ->
                    Vec3(-6f, 0f, 0f)
                else -> Vec3.Zero
            }
        }
    }

    private fun computeWingJointRotation(joint: RigJoint, preset: PosePreset, t: Float): Vec3 {
        val s = if (joint.boneGroup == BoneGroup.WING_LEFT) 1f else -1f
        val id = joint.id.lowercase()
        val isRoot = id.contains("wing_root")
        val isUpper = id.contains("wing_upper")
        val isElbow = id.contains("wing_elbow")
        val isFore = id.contains("wing_fore")
        val isTip = id.contains("wing_tip") || id.contains("feather_tip")
        val isRay = id.contains("wing_ray")

        return when (preset) {
            PosePreset.WING_FOLD -> when {
                isRoot -> Vec3(-8f, s * 58f, s * -38f)
                isUpper -> Vec3(6f, s * 18f, s * -26f)
                isElbow -> Vec3(0f, s * -64f, s * -22f)
                isFore -> Vec3(0f, s * -36f, s * -16f)
                isRay -> Vec3(0f, s * -14f, s * -10f)
                isTip -> Vec3(0f, s * -18f, s * -12f)
                else -> Vec3.Zero
            }

            PosePreset.WING_SPREAD -> when {
                isRoot -> Vec3(4f, s * -22f, s * 18f)
                isUpper -> Vec3(0f, s * -10f, s * 14f)
                isElbow -> Vec3(0f, s * 18f, s * 10f)
                isFore -> Vec3(0f, s * 10f, s * 6f)
                isRay -> Vec3(0f, s * 6f, s * 8f)
                isTip -> Vec3(0f, s * 8f, s * 12f)
                else -> Vec3.Zero
            }

            PosePreset.WING_FLAP -> {
                val w = t * 4.2f
                val mainBeat = sin(w)
                val elbowLag = sin(w - 0.65f)
                val tipLag = sin(w - 1.2f)
                when {
                    isRoot -> Vec3(mainBeat * 14f, s * (-14f + mainBeat * 22f), s * (10f + mainBeat * 34f))
                    isUpper -> Vec3(elbowLag * 8f, s * (mainBeat * 12f), s * (8f + elbowLag * 24f))
                    isElbow -> Vec3(0f, s * (10f - elbowLag * 18f), s * (elbowLag * 18f))
                    isFore -> Vec3(tipLag * 6f, s * (tipLag * 14f), s * (tipLag * 18f))
                    isRay -> Vec3(tipLag * 10f, 0f, s * (tipLag * 12f))
                    isTip -> Vec3(tipLag * 12f, 0f, s * (tipLag * 26f))
                    else -> Vec3.Zero
                }
            }

            else -> {
                // Subtle breathing wing hover during IDLE / other poses
                val sway = sin(t * 2.1f)
                when {
                    isRoot -> Vec3(sway * 2.5f, s * (10f + sway * 4f), s * (sway * 6f))
                    isElbow -> Vec3(0f, s * (-8f - sway * 4f), s * (sway * 4f))
                    isTip -> Vec3(0f, 0f, s * sin(t * 2.1f - 0.7f) * 6f)
                    else -> Vec3.Zero
                }
            }
        }
    }

    /**
     * Normalizes an arbitrary rig returned by AI so its height is ~1.85 units
     * and the lowest point sits cleanly on ground plane Y = 0, centered on X/Z.
     */
    fun normalizeModelScaleAndGrounding(model: RiggedModel3D): RiggedModel3D {
        if (model.joints.isEmpty()) return model
        val restPose = solve(model, emptyMap(), PosePreset.T_POSE, 0f)

        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY

        for (joint in model.joints) {
            val p = restPose.jointWorldPositions[joint.id] ?: continue
            minX = minOf(minX, p.x - joint.radius)
            maxX = maxOf(maxX, p.x + joint.radius)
            minY = minOf(minY, p.y - joint.radius)
            maxY = maxOf(maxY, p.y + joint.radius)
            minZ = minOf(minZ, p.z - joint.radius)
            maxZ = maxOf(maxZ, p.z + joint.radius)
        }

        for (part in model.meshParts) {
            val mat = restPose.jointWorldMatrices[part.jointId] ?: continue
            val center = mat.transformPoint(part.offset)
            if (!center.x.isFinite() || !center.y.isFinite() || !center.z.isFinite()) continue
            minX = minOf(minX, center.x - part.scale.x * 0.5f)
            maxX = maxOf(maxX, center.x + part.scale.x * 0.5f)
            minY = minOf(minY, center.y - part.scale.y * 0.5f)
            maxY = maxOf(maxY, center.y + part.scale.y * 0.5f)
            minZ = minOf(minZ, center.z - part.scale.z * 0.5f)
            maxZ = maxOf(maxZ, center.z + part.scale.z * 0.5f)
        }

        if (!minX.isFinite() || !maxX.isFinite() || !minY.isFinite() || !maxY.isFinite() || !minZ.isFinite() || !maxZ.isFinite()) {
            return model
        }

        val spanX = (maxX - minX).coerceAtLeast(0.1f)
        val spanY = (maxY - minY).coerceAtLeast(0.1f)
        val spanZ = (maxZ - minZ).coerceAtLeast(0.1f)
        val maxSpan = maxOf(spanX, maxOf(spanY, spanZ))
        val targetSize = 1.9f
        val scaleFactor = (targetSize / maxSpan).coerceIn(0.25f, 6.0f)

        val centerX = (minX + maxX) * 0.5f
        val centerZ = (minZ + maxZ) * 0.5f

        val newJoints = model.joints.map { j ->
            val scaledOffset = if (j.parentId == null) {
                Vec3(
                    (j.restOffset.x - centerX) * scaleFactor,
                    (j.restOffset.y - minY) * scaleFactor,
                    (j.restOffset.z - centerZ) * scaleFactor
                )
            } else {
                j.restOffset * scaleFactor
            }
            j.copy(
                restOffset = scaledOffset,
                radius = (j.radius * scaleFactor).coerceIn(0.025f, 0.12f)
            )
        }

        val newParts = model.meshParts.map { p: MeshPart ->
            p.copy(
                scale = p.scale * scaleFactor,
                offset = p.offset * scaleFactor
            )
        }

        return model.copy(joints = newJoints, meshParts = newParts)
    }
}
