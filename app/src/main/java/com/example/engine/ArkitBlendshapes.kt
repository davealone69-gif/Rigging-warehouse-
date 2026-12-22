package com.example.engine

import com.example.model.FacialExpression
import kotlin.math.abs

enum class MorphGroup(val label: String) {
    ARKIT_EYES("ARKit Eyes"),
    ARKIT_BROWS("ARKit Brows"),
    ARKIT_JAW_MOUTH("ARKit Jaw & Mouth"),
    ARKIT_CHEEKS_NOSE("ARKit Cheeks & Nose"),
    ARKIT_TONGUE("ARKit Tongue"),
    VAMPIRE_TEETH("Vampire Teeth"),
    BEAST_JAW("Beast Jaw"),
    VAMPIRE_EYES("Eyes & Expression"),
    TRANSFORMATION("Transformation")
}

data class BlendshapeSpec(
    val name: String,
    val group: MorphGroup,
    val description: String,
    val isCustomVampire: Boolean = false
)

data class VampireTransformSnapshot(
    val beastMorph: Float,
    val stageLabel: String,
    val eyeGlow: Float,
    val eyeNarrow: Float,
    val lipCurl: Float,
    val fangReveal: Float,
    val fangUpperLength: Float,
    val fangLowerLength: Float,
    val jawWiden: Float,
    val jawForward: Float,
    val jawExtremeOpen: Float,
    val snarlUpper: Float,
    val snarlLower: Float,
    val browPredator: Float,
    val skinCrimsonGrowth: Float,
    val activeWeights: Map<String, Float>
)

/**
 * Full specification of all 52 standard ARKit facial blendshapes plus
 * 23 custom Elenith vampire / beast transformation morph targets.
 */
object ArkitBlendshapes {

    val standard52: List<BlendshapeSpec> = listOf(
        // Eyes (14)
        BlendshapeSpec("eyeBlinkLeft", MorphGroup.ARKIT_EYES, "Left upper/lower eyelid close"),
        BlendshapeSpec("eyeBlinkRight", MorphGroup.ARKIT_EYES, "Right upper/lower eyelid close"),
        BlendshapeSpec("eyeLookDownLeft", MorphGroup.ARKIT_EYES, "Left eye gaze downward"),
        BlendshapeSpec("eyeLookDownRight", MorphGroup.ARKIT_EYES, "Right eye gaze downward"),
        BlendshapeSpec("eyeLookInLeft", MorphGroup.ARKIT_EYES, "Left eye gaze inward"),
        BlendshapeSpec("eyeLookInRight", MorphGroup.ARKIT_EYES, "Right eye gaze inward"),
        BlendshapeSpec("eyeLookOutLeft", MorphGroup.ARKIT_EYES, "Left eye gaze outward"),
        BlendshapeSpec("eyeLookOutRight", MorphGroup.ARKIT_EYES, "Right eye gaze outward"),
        BlendshapeSpec("eyeLookUpLeft", MorphGroup.ARKIT_EYES, "Left eye gaze upward"),
        BlendshapeSpec("eyeLookUpRight", MorphGroup.ARKIT_EYES, "Right eye gaze upward"),
        BlendshapeSpec("eyeSquintLeft", MorphGroup.ARKIT_EYES, "Left lower lid contraction"),
        BlendshapeSpec("eyeSquintRight", MorphGroup.ARKIT_EYES, "Right lower lid contraction"),
        BlendshapeSpec("eyeWideLeft", MorphGroup.ARKIT_EYES, "Left eyelid wide open"),
        BlendshapeSpec("eyeWideRight", MorphGroup.ARKIT_EYES, "Right eyelid wide open"),
        // Brows (5)
        BlendshapeSpec("browDownLeft", MorphGroup.ARKIT_BROWS, "Left brow furrowed down"),
        BlendshapeSpec("browDownRight", MorphGroup.ARKIT_BROWS, "Right brow furrowed down"),
        BlendshapeSpec("browInnerUp", MorphGroup.ARKIT_BROWS, "Inner brows lifted"),
        BlendshapeSpec("browOuterUpLeft", MorphGroup.ARKIT_BROWS, "Left outer brow arch lift"),
        BlendshapeSpec("browOuterUpRight", MorphGroup.ARKIT_BROWS, "Right outer brow arch lift"),
        // Jaw (4)
        BlendshapeSpec("jawForward", MorphGroup.ARKIT_JAW_MOUTH, "Mandible protruded forward"),
        BlendshapeSpec("jawLeft", MorphGroup.ARKIT_JAW_MOUTH, "Mandible shifted left"),
        BlendshapeSpec("jawRight", MorphGroup.ARKIT_JAW_MOUTH, "Mandible shifted right"),
        BlendshapeSpec("jawOpen", MorphGroup.ARKIT_JAW_MOUTH, "Primary lower jaw drop"),
        // Mouth & Lips (23)
        BlendshapeSpec("mouthClose", MorphGroup.ARKIT_JAW_MOUTH, "Lips pressed closed over open jaw"),
        BlendshapeSpec("mouthFunnel", MorphGroup.ARKIT_JAW_MOUTH, "Lips rounded into O funnel"),
        BlendshapeSpec("mouthPucker", MorphGroup.ARKIT_JAW_MOUTH, "Lips pushed forward together"),
        BlendshapeSpec("mouthLeft", MorphGroup.ARKIT_JAW_MOUTH, "Mouth shifted left"),
        BlendshapeSpec("mouthRight", MorphGroup.ARKIT_JAW_MOUTH, "Mouth shifted right"),
        BlendshapeSpec("mouthSmileLeft", MorphGroup.ARKIT_JAW_MOUTH, "Left mouth corner smile lift"),
        BlendshapeSpec("mouthSmileRight", MorphGroup.ARKIT_JAW_MOUTH, "Right mouth corner smile lift"),
        BlendshapeSpec("mouthFrownLeft", MorphGroup.ARKIT_JAW_MOUTH, "Left mouth corner frown drop"),
        BlendshapeSpec("mouthFrownRight", MorphGroup.ARKIT_JAW_MOUTH, "Right mouth corner frown drop"),
        BlendshapeSpec("mouthDimpleLeft", MorphGroup.ARKIT_JAW_MOUTH, "Left corner dimple pull"),
        BlendshapeSpec("mouthDimpleRight", MorphGroup.ARKIT_JAW_MOUTH, "Right corner dimple pull"),
        BlendshapeSpec("mouthStretchLeft", MorphGroup.ARKIT_JAW_MOUTH, "Left mouth corner stretch"),
        BlendshapeSpec("mouthStretchRight", MorphGroup.ARKIT_JAW_MOUTH, "Right mouth corner stretch"),
        BlendshapeSpec("mouthRollLower", MorphGroup.ARKIT_JAW_MOUTH, "Lower lip rolled inward"),
        BlendshapeSpec("mouthRollUpper", MorphGroup.ARKIT_JAW_MOUTH, "Upper lip rolled inward"),
        BlendshapeSpec("mouthShrugLower", MorphGroup.ARKIT_JAW_MOUTH, "Lower lip pushed upward"),
        BlendshapeSpec("mouthShrugUpper", MorphGroup.ARKIT_JAW_MOUTH, "Upper lip pushed upward"),
        BlendshapeSpec("mouthPressLeft", MorphGroup.ARKIT_JAW_MOUTH, "Left lip press"),
        BlendshapeSpec("mouthPressRight", MorphGroup.ARKIT_JAW_MOUTH, "Right lip press"),
        BlendshapeSpec("mouthLowerDownLeft", MorphGroup.ARKIT_JAW_MOUTH, "Left lower lip retract down"),
        BlendshapeSpec("mouthLowerDownRight", MorphGroup.ARKIT_JAW_MOUTH, "Right lower lip retract down"),
        BlendshapeSpec("mouthUpperUpLeft", MorphGroup.ARKIT_JAW_MOUTH, "Left upper lip curl up"),
        BlendshapeSpec("mouthUpperUpRight", MorphGroup.ARKIT_JAW_MOUTH, "Right upper lip curl up"),
        // Cheeks & Nose (5)
        BlendshapeSpec("cheekPuff", MorphGroup.ARKIT_CHEEKS_NOSE, "Both cheeks puffed out"),
        BlendshapeSpec("cheekSquintLeft", MorphGroup.ARKIT_CHEEKS_NOSE, "Left cheek raise"),
        BlendshapeSpec("cheekSquintRight", MorphGroup.ARKIT_CHEEKS_NOSE, "Right cheek raise"),
        BlendshapeSpec("noseSneerLeft", MorphGroup.ARKIT_CHEEKS_NOSE, "Left nostril snarl lift"),
        BlendshapeSpec("noseSneerRight", MorphGroup.ARKIT_CHEEKS_NOSE, "Right nostril snarl lift"),
        // Tongue (1)
        BlendshapeSpec("tongueOut", MorphGroup.ARKIT_TONGUE, "Tongue extended forward")
    )

    val vampireCustom23: List<BlendshapeSpec> = listOf(
        // Vampire teeth (6)
        BlendshapeSpec("fangs_reveal", MorphGroup.VAMPIRE_TEETH, "Lips part slightly to reveal canines", true),
        BlendshapeSpec("fangs_extend", MorphGroup.VAMPIRE_TEETH, "Canine fangs descend from upper gums", true),
        BlendshapeSpec("fangs_retract", MorphGroup.VAMPIRE_TEETH, "Fangs withdraw cleanly into gum sockets", true),
        BlendshapeSpec("fangs_upper_length", MorphGroup.VAMPIRE_TEETH, "Upper canine length multiplier", true),
        BlendshapeSpec("fangs_lower_length", MorphGroup.VAMPIRE_TEETH, "Lower mandibular canine extension", true),
        BlendshapeSpec("predator_bite", MorphGroup.VAMPIRE_TEETH, "Jaw snap clamp around extended fangs", true),
        // Beast jaw (7)
        BlendshapeSpec("jaw_beast_widen", MorphGroup.BEAST_JAW, "Mandible and lower cheeks widen", true),
        BlendshapeSpec("jaw_forward", MorphGroup.BEAST_JAW, "Predatory underbite jaw thrust", true),
        BlendshapeSpec("jaw_extreme_open", MorphGroup.BEAST_JAW, "Wide beast roar hinge beyond human limit", true),
        BlendshapeSpec("snarl_upper", MorphGroup.BEAST_JAW, "Upper lip lifts high over gums and fangs", true),
        BlendshapeSpec("snarl_lower", MorphGroup.BEAST_JAW, "Lower lip curls down exposing lower fangs", true),
        BlendshapeSpec("lip_curl_left", MorphGroup.BEAST_JAW, "Left lip curls sharply off canine", true),
        BlendshapeSpec("lip_curl_right", MorphGroup.BEAST_JAW, "Right lip curls sharply off canine", true),
        // Eyes and expression (6)
        BlendshapeSpec("beast_eye_narrow", MorphGroup.VAMPIRE_EYES, "Upper/lower eyelids narrow to predator slit", true),
        BlendshapeSpec("beast_eye_glow", MorphGroup.VAMPIRE_EYES, "Irises shift to emissive feral crimson", true),
        BlendshapeSpec("brow_predator", MorphGroup.VAMPIRE_EYES, "Inner brows drop and outer arches flare", true),
        BlendshapeSpec("predator_stare", MorphGroup.VAMPIRE_EYES, "Locked gaze with narrowed lids and tension", true),
        BlendshapeSpec("vampire_grin", MorphGroup.VAMPIRE_EYES, "Aristocratic smirk revealing upper canines", true),
        BlendshapeSpec("feral_roar", MorphGroup.VAMPIRE_EYES, "Full beast roar combining extreme jaw & snarl", true),
        // Transformation stages (4)
        BlendshapeSpec("face_beast_25", MorphGroup.TRANSFORMATION, "Stage 1: eyes narrow & glow, brow sharpens", true),
        BlendshapeSpec("face_beast_50", MorphGroup.TRANSFORMATION, "Stage 2: lips curl & fangs emerge from gums", true),
        BlendshapeSpec("face_beast_75", MorphGroup.TRANSFORMATION, "Stage 3: jaw widens, cheekbones sharpen", true),
        BlendshapeSpec("face_beast_100", MorphGroup.TRANSFORMATION, "Stage 4: full beast snarl & crimson skin growth", true)
    )

    val allSpecs: List<BlendshapeSpec> get() = standard52 + vampireCustom23

    val arkit52Names: List<String> get() = standard52.map { it.name }
    val vampireCustomNames: List<String> get() = vampireCustom23.map { it.name }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * Evaluates Elenith's continuous sequenced transformation from normal vampire (0.0)
     * to full transformed beast (1.0), combined with optional fang extension override
     * and active facial expression.
     */
    fun evaluateSequence(
        beastMorph: Float,
        fangExtensionOverride: Float = 0f,
        expression: FacialExpression = FacialExpression.NEUTRAL,
        speechAmplitude: Float = 0f
    ): VampireTransformSnapshot {
        val b = beastMorph.coerceIn(0f, 1f)
        val exprBoost = when (expression) {
            FacialExpression.VAMPIRE_GRIN -> 0.25f
            FacialExpression.PREDATOR -> 0.42f
            FacialExpression.SNARL -> 0.62f
            FacialExpression.FERAL_ROAR -> 0.92f
            else -> 0f
        }
        val eff = maxOf(b, exprBoost).coerceIn(0f, 1f)

        // Exact sequence requested:
        // 1. Eyes narrow and change colour (0.00 -> 0.30)
        val eyeNarrow = smoothStep(0.0f, 0.32f, eff)
        val eyeGlow = smoothStep(0.0f, 0.38f, eff)
        val browPredator = smoothStep(0.05f, 0.48f, eff)

        // 2. Lips begin curling back (0.18 -> 0.55)
        val lipCurl = maxOf(
            smoothStep(0.18f, 0.56f, eff),
            if (expression == FacialExpression.VAMPIRE_GRIN) 0.55f else 0f,
            if (expression == FacialExpression.SNARL) 0.85f else 0f
        ).coerceIn(0f, 1f)
        val snarlUpper = maxOf(smoothStep(0.22f, 0.65f, eff), if (expression == FacialExpression.SNARL) 0.82f else 0f)
        val snarlLower = maxOf(smoothStep(0.45f, 0.88f, eff), if (expression == FacialExpression.FERAL_ROAR) 0.95f else 0f)

        // 3. Canines emerge from gums and lengthen (0.30 -> 0.72) + independent override
        val autoFang = smoothStep(0.28f, 0.72f, eff)
        val fangReveal = maxOf(
            autoFang,
            fangExtensionOverride.coerceIn(0f, 1f),
            if (expression == FacialExpression.VAMPIRE_GRIN) 0.68f else 0f
        ).coerceIn(0f, 1f)
        val fangUpperLength = fangReveal
        val fangLowerLength = maxOf(
            smoothStep(0.40f, 0.84f, eff),
            (fangExtensionOverride * 0.85f).coerceIn(0f, 1f)
        ).coerceIn(0f, 1f)

        // 4. Jaw widens, shifts forward, cheekbones & brow sharpen (0.52 -> 0.88)
        val jawWiden = smoothStep(0.50f, 0.86f, eff)
        val jawForward = smoothStep(0.55f, 0.90f, eff)

        // 5. Full beast snarl / roar opening (0.68 -> 1.00)
        val jawExtremeOpen = maxOf(
            smoothStep(0.68f, 1.0f, eff),
            if (expression == FacialExpression.FERAL_ROAR) 1.0f else 0f,
            if (expression == FacialExpression.SNARL) 0.42f else 0f
        ).coerceIn(0f, 1f)

        // 6. Organic crimson skin growth creeping over cheeks, brow & jaw
        val skinCrimsonGrowth = smoothStep(0.48f, 1.0f, b)

        val stageLabel = when {
            b >= 0.88f || expression == FacialExpression.FERAL_ROAR -> "Stage 4 • Feral Beast Form"
            b >= 0.62f -> "Stage 3 • Jaw & Brow Shift"
            b >= 0.34f -> "Stage 2 • Lips Curl & Fangs Emerge"
            b >= 0.08f -> "Stage 1 • Predator Eyes & Glow"
            fangExtensionOverride > 0.2f -> "Normal Vampire • Fangs Extended"
            else -> "Normal Vampire Form"
        }

        val weights = linkedMapOf<String, Float>()
        // Subset of live ARKit 52 weights matching current pose
        weights["jawOpen"] = maxOf(jawExtremeOpen * 0.92f, speechAmplitude * 0.68f, if (expression == FacialExpression.SURPRISED) 0.5f else 0f)
        weights["jawForward"] = jawForward
        weights["eyeSquintLeft"] = eyeNarrow * 0.72f
        weights["eyeSquintRight"] = eyeNarrow * 0.72f
        weights["browDownLeft"] = browPredator * 0.85f
        weights["browDownRight"] = browPredator * 0.85f
        weights["mouthUpperUpLeft"] = snarlUpper * 0.9f
        weights["mouthUpperUpRight"] = snarlUpper * 0.9f
        weights["mouthLowerDownLeft"] = snarlLower * 0.85f
        weights["mouthLowerDownRight"] = snarlLower * 0.85f
        weights["noseSneerLeft"] = lipCurl * 0.8f
        weights["noseSneerRight"] = lipCurl * 0.8f
        weights["mouthSmileLeft"] = if (expression == FacialExpression.HAPPY || expression == FacialExpression.VAMPIRE_GRIN) 0.85f else 0f
        weights["mouthSmileRight"] = if (expression == FacialExpression.HAPPY || expression == FacialExpression.VAMPIRE_GRIN) 0.85f else 0f

        // All 23 custom Elenith vampire morph target weights
        weights["fangs_reveal"] = fangReveal
        weights["fangs_extend"] = fangUpperLength
        weights["fangs_retract"] = (1f - fangReveal).coerceIn(0f, 1f)
        weights["fangs_upper_length"] = fangUpperLength
        weights["fangs_lower_length"] = fangLowerLength
        weights["predator_bite"] = if (expression == FacialExpression.PREDATOR) 0.75f else 0f
        weights["jaw_beast_widen"] = jawWiden
        weights["jaw_forward"] = jawForward
        weights["jaw_extreme_open"] = jawExtremeOpen
        weights["snarl_upper"] = snarlUpper
        weights["snarl_lower"] = snarlLower
        weights["lip_curl_left"] = lipCurl
        weights["lip_curl_right"] = lipCurl
        weights["beast_eye_narrow"] = eyeNarrow
        weights["beast_eye_glow"] = eyeGlow
        weights["brow_predator"] = browPredator
        weights["predator_stare"] = if (expression == FacialExpression.PREDATOR) 1f else eyeNarrow * 0.65f
        weights["vampire_grin"] = if (expression == FacialExpression.VAMPIRE_GRIN) 1f else 0f
        weights["feral_roar"] = if (expression == FacialExpression.FERAL_ROAR) 1f else smoothStep(0.85f, 1.0f, b)
        weights["face_beast_25"] = (1f - abs(b - 0.25f) * 4f).coerceIn(0f, 1f)
        weights["face_beast_50"] = (1f - abs(b - 0.50f) * 4f).coerceIn(0f, 1f)
        weights["face_beast_75"] = (1f - abs(b - 0.75f) * 4f).coerceIn(0f, 1f)
        weights["face_beast_100"] = smoothStep(0.75f, 1.0f, b)

        return VampireTransformSnapshot(
            beastMorph = b,
            stageLabel = stageLabel,
            eyeGlow = eyeGlow,
            eyeNarrow = eyeNarrow,
            lipCurl = lipCurl,
            fangReveal = fangReveal,
            fangUpperLength = fangUpperLength,
            fangLowerLength = fangLowerLength,
            jawWiden = jawWiden,
            jawForward = jawForward,
            jawExtremeOpen = jawExtremeOpen,
            snarlUpper = snarlUpper,
            snarlLower = snarlLower,
            browPredator = browPredator,
            skinCrimsonGrowth = skinCrimsonGrowth,
            activeWeights = weights
        )
    }

    /** Linearly blends two #RRGGBB hex colors. */
    fun lerpHex(fromHex: String, toHex: String, fraction: Float): String {
        val t = fraction.coerceIn(0f, 1f)
        if (t <= 0.001f) return fromHex
        if (t >= 0.999f) return toHex
        val c1 = RigSerializer.normalizeHex(fromHex).removePrefix("#").toLong(16).toInt()
        val c2 = RigSerializer.normalizeHex(toHex).removePrefix("#").toLong(16).toInt()
        val r = (((c1 shr 16) and 0xFF) * (1f - t) + ((c2 shr 16) and 0xFF) * t).toInt().coerceIn(0, 255)
        val g = (((c1 shr 8) and 0xFF) * (1f - t) + ((c2 shr 8) and 0xFF) * t).toInt().coerceIn(0, 255)
        val b = ((c1 and 0xFF) * (1f - t) + (c2 and 0xFF) * t).toInt().coerceIn(0, 255)
        return "#%02X%02X%02X".format(r, g, b)
    }
}
