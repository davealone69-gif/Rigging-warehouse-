package com.example.model

import androidx.annotation.DrawableRes
import kotlin.math.sqrt

data class Vec3(
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
) {
    operator fun plus(other: Vec3) = Vec3(x + other.x, y + other.y, z + other.z)
    operator fun minus(other: Vec3) = Vec3(x - other.x, y - other.y, z - other.z)
    operator fun times(scalar: Float) = Vec3(x * scalar, y * scalar, z * scalar)

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z

    fun cross(other: Vec3): Vec3 = Vec3(
        y * other.z - z * other.y,
        z * other.x - x * other.z,
        x * other.y - y * other.x
    )

    fun lengthSquared(): Float = x * x + y * y + z * z

    fun length(): Float = sqrt(lengthSquared())

    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }

    companion object {
        val Zero = Vec3(0f, 0f, 0f)
        val One = Vec3(1f, 1f, 1f)
    }
}

enum class RigCategory(val label: String, val promptHint: String) {
    AUTO("Auto", "Detect the best skeletal archetype directly from the image subject."),
    HUMANOID("Humanoid", "Full bipedal humanoid rig with pelvis, spine, chest, neck, head, clavicles, arms, hands, legs, and feet."),
    QUADRUPED("Quadruped", "Four-legged quadruped rig with pelvis, spine chain, chest, neck, head, four articulated legs (hip/shoulder, knee/elbow, ankle/paw), and tail chain."),
    MECH("Mech", "Articulated mechanical robot rig with hard-surface armor segments, piston-like joint offsets, torso, cockpit/head, arms, legs, and optional thruster/wing mounts."),
    CREATURE("Creature", "Organic fantasy or stylized creature rig adapting limbs, wings, ears, horns, and tail segments faithfully to the silhouette."),
    PROP("Prop / Asset", "Articulated hard-surface or prop rig with root anchor and logical movable sub-assemblies (hinges, turrets, lids, wheels, cables)."),
    HEAD_CLONE("Head Clone", "High-density 62-joint facial rig built for close-up lip-sync, eye gaze, blinking, brows, cheeks, jaw, and interactive chat."),
    COSTUME_SHEET("Costume Sheet", "Ghost-mannequin outfit & accessory callout sheet converted into a full articulated 3D garment, cape/wing, boot, and accessory rig.")
}

enum class RigDensity(val label: String, val minBones: Int, val maxBones: Int) {
    STANDARD("Standard", 14, 19),
    DETAILED("Detailed", 20, 28),
    HEAD_62("Head 62+", 62, 62)
}

enum class BoneGroup(val label: String) {
    CORE("Core"),
    SPINE("Spine"),
    HEAD("Head"),
    LEFT_ARM("Left Arm"),
    RIGHT_ARM("Right Arm"),
    LEFT_LEG("Left Leg"),
    RIGHT_LEG("Right Leg"),
    TAIL("Tail / Extra"),
    WING_LEFT("Left Wing"),
    WING_RIGHT("Right Wing"),
    FACE_EYE("Eyes & Lids"),
    FACE_BROW("Eyebrows"),
    FACE_MOUTH("Lips & Mouth"),
    FACE_JAW("Jaw & Cheeks")
}

enum class WingType(val label: String, val summary: String) {
    NONE("None", "Standard skeleton without wings"),
    DEMON("Demon", "Articulated bone arms, curved elbow claw & leathery membrane"),
    ANGEL("Angel", "Layered covert, secondary & primary feather rows with flexible tips"),
    VALKYRIE("Valkyrie", "Armored shoulder root & sculpted metallic blade feathers")
}

enum class MeshShapeType(val id: String) {
    ELLIPSOID("ellipsoid"),
    CAPSULE("capsule"),
    BOX("box"),
    TAPERED_CYLINDER("tapered_cylinder"),
    SPHERE("sphere"),
    CONICAL("conical");

    companion object {
        fun fromId(raw: String): MeshShapeType = when (raw.lowercase().trim()) {
            "capsule", "limb" -> CAPSULE
            "box", "cube", "plate", "armor" -> BOX
            "tapered_cylinder", "cylinder", "tube", "cone_frustum" -> TAPERED_CYLINDER
            "sphere", "ball", "orb" -> SPHERE
            "conical", "cone", "spike", "pyramid", "prism" -> CONICAL
            else -> ELLIPSOID
        }
    }
}

data class SkinWeight(
    val jointId: String,
    val weight: Float
)

data class RigJoint(
    val id: String,
    val name: String,
    val parentId: String?,
    val restOffset: Vec3,
    val radius: Float = 0.055f,
    val boneGroup: BoneGroup = BoneGroup.CORE,
    val mirrorId: String? = null,
    val dofMin: Vec3 = Vec3(-90f, -65f, -65f),
    val dofMax: Vec3 = Vec3(90f, 65f, 65f)
)

data class MeshPart(
    val id: String,
    val name: String,
    val jointId: String,
    val shapeType: MeshShapeType,
    val scale: Vec3,
    val offset: Vec3 = Vec3.Zero,
    val rotationDeg: Vec3 = Vec3.Zero,
    val colorHex: String = "#94A3B8",
    val metallic: Float = 0.2f,
    val roughness: Float = 0.6f,
    val secondaryWeights: List<SkinWeight> = emptyList()
)

data class RiggedModel3D(
    val id: String,
    val title: String,
    val category: String,
    val description: String,
    val joints: List<RigJoint>,
    val meshParts: List<MeshPart>,
    val confidenceScore: Float = 0.9f,
    val riggingNotes: String = ""
) {
    fun jointById(id: String): RigJoint? = joints.firstOrNull { it.id == id }
    fun childrenOf(parentId: String?): List<RigJoint> = joints.filter { it.parentId == parentId }
}

enum class RenderMode(val label: String) {
    SHADED("Shaded"),
    WIREFRAME("Wire"),
    X_RAY("X-Ray"),
    SKELETON("Rig"),
    WEIGHTS("Weights")
}

enum class PosePreset(val label: String, val animated: Boolean) {
    T_POSE("Rest", false),
    IDLE("Idle", true),
    WALK("Walk", true),
    WAVE("Wave", true),
    ACTION("Action", true),
    CROUCH("Crouch", false),
    WING_FOLD("Fold", false),
    WING_SPREAD("Spread", false),
    WING_FLAP("Flap", true)
}

enum class AppTab(val label: String) {
    STUDIO("Studio"),
    COLLECTION("Collect"),
    VIEWPORT("3D View"),
    CHAT("Chat"),
    INSPECTOR("Rig")
}

enum class FacialExpression(val label: String) {
    NEUTRAL("Neutral"),
    HAPPY("Happy"),
    SURPRISED("Surprised"),
    THINKING("Thinking"),
    CURIOUS("Curious"),
    SAD("Sad"),
    VAMPIRE_GRIN("Vamp Grin"),
    PREDATOR("Predator"),
    SNARL("Snarl"),
    FERAL_ROAR("Feral Roar");

    companion object {
        fun fromName(raw: String): FacialExpression = when (raw.lowercase().trim()) {
            "happy", "smile", "excited", "cheerful", "warm" -> HAPPY
            "surprised", "amazed", "shocked", "wow" -> SURPRISED
            "thinking", "thoughtful", "pondering", "focused" -> THINKING
            "curious", "interested", "inquisitive" -> CURIOUS
            "sad", "sorry", "empathetic", "concerned" -> SAD
            "vampire_grin", "grin", "smirk", "fangs" -> VAMPIRE_GRIN
            "predator", "stare", "hunter" -> PREDATOR
            "snarl", "hiss", "growl" -> SNARL
            "feral_roar", "roar", "beast", "rage" -> FERAL_ROAR
            else -> NEUTRAL
        }
    }
}

enum class InspectorSection(val label: String) {
    SKELETON("Skeleton"),
    POSE("Pose"),
    WEIGHTS("Weights"),
    EXPORT("Export")
}

enum class CameraPreset(val label: String, val yawDeg: Float, val pitchDeg: Float, val distanceFactor: Float) {
    FRONT("Front", 0f, 4f, 1.0f),
    THREE_QUARTER("3/4", 28f, 12f, 1.0f),
    SIDE("Side", 90f, 6f, 1.0f),
    BACK("Back", 180f, 10f, 1.08f),
    TOP("Top", 12f, 52f, 1.12f)
}

enum class BoneFilter(val label: String) {
    ALL("All"),
    FACE("Face"),
    TEETH_JAW("Teeth/Jaw"),
    BODY("Body"),
    WINGS("Wings");

    fun matches(joint: RigJoint): Boolean = when (this) {
        ALL -> true
        FACE -> joint.boneGroup == BoneGroup.HEAD ||
            joint.boneGroup == BoneGroup.FACE_EYE ||
            joint.boneGroup == BoneGroup.FACE_BROW
        TEETH_JAW -> joint.boneGroup == BoneGroup.FACE_MOUTH ||
            joint.boneGroup == BoneGroup.FACE_JAW ||
            joint.id.contains("tooth", true) ||
            joint.id.contains("teeth", true) ||
            joint.id.contains("fang", true) ||
            joint.id.contains("gum", true) ||
            joint.id.contains("tongue", true) ||
            joint.id.contains("jaw", true)
        BODY -> joint.boneGroup == BoneGroup.CORE ||
            joint.boneGroup == BoneGroup.SPINE ||
            joint.boneGroup == BoneGroup.LEFT_ARM ||
            joint.boneGroup == BoneGroup.RIGHT_ARM ||
            joint.boneGroup == BoneGroup.LEFT_LEG ||
            joint.boneGroup == BoneGroup.RIGHT_LEG ||
            joint.boneGroup == BoneGroup.TAIL
        WINGS -> joint.boneGroup == BoneGroup.WING_LEFT ||
            joint.boneGroup == BoneGroup.WING_RIGHT ||
            joint.id.startsWith("wing_")
    }
}

data class HeadChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val expression: FacialExpression = FacialExpression.NEUTRAL,
    val engineTag: String = ""
)

enum class ConversionStage(val label: String, val progress: Float) {
    ANALYZING_SILHOUETTE("Analyzing silhouette", 0.2f),
    SYNTHESIZING_MESH("Synthesizing 3D mesh", 0.48f),
    RIGGING_SKELETON("Building skeleton hierarchy", 0.72f),
    BINDING_WEIGHTS("Binding skin weights", 0.9f),
    FINALIZING("Optimizing topology", 0.97f)
}

data class SampleAsset(
    val id: String,
    val title: String,
    val subtitle: String,
    @param:DrawableRes val drawableRes: Int,
    val suggestedCategory: RigCategory
)

sealed interface RigUiState {
    data object Idle : RigUiState
    data class Converting(
        val stage: ConversionStage,
        val detail: String,
        val streamedChars: Int
    ) : RigUiState
    data class Success(val model: RiggedModel3D) : RigUiState
    data class Error(val message: String, val canRetry: Boolean = true) : RigUiState
}
