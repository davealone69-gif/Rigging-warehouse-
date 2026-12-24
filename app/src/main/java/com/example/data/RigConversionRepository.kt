package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.engine.HeadCloneProfile
import com.example.engine.HeadCloneRigBuilder
import com.example.engine.HeadHairStyle
import com.example.engine.RigSerializer
import com.example.model.ArmorPiece
import com.example.model.CollectedArmoryItem
import com.example.model.ConversionStage
import com.example.model.FacialExpression
import com.example.model.HeadChatMessage
import com.example.model.RigCategory
import com.example.model.RigDensity
import com.example.model.RiggedModel3D
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "RigConversionRepo"
private const val MAX_INPUT_IMAGE_PX = 896


class RigConversionRepository(
    private val localLlmConfigProvider: () -> LocalLlmConfig
) {

    suspend fun convertImageToRig(
        bitmap: Bitmap,
        category: RigCategory,
        density: RigDensity,
        learnedRulesPrompt: String = "",
        onAutoRepairs: (List<String>) -> Unit = {},
        onProgress: (ConversionStage, String, Int) -> Unit
    ): RiggedModel3D {
        val scaledBitmap = withContext(Dispatchers.Default) { downscaleForInference(bitmap) }
        val promptText = buildRiggingPrompt(category, density, learnedRulesPrompt)
        onProgress(ConversionStage.ANALYZING_SILHOUETTE, "Analyzing image with the configured local vision model…", 0)
        val jsonText = LocalLlmClient.generateVisionJson(
            config = localLlmConfigProvider(),
            bitmap = scaledBitmap,
            prompt = promptText,
            maxTokens = 8192
        )
        onProgress(ConversionStage.SYNTHESIZING_MESH, "Local model returned structured rig data; validating geometry…", jsonText.length)

        if (jsonText.isBlank()) {
            throw IllegalStateException("The model returned an empty 3D rig response.")
        }

        onProgress(ConversionStage.FINALIZING, "Normalizing rig scale and validating bone hierarchy…", jsonText.length)
        val result = withContext(Dispatchers.Default) {
            RigSerializer.parseRiggedModelWithReport(jsonText)
        }
        if (result.repairs.isNotEmpty()) {
            onAutoRepairs(result.repairs)
        }
        return result.model
    }

    suspend fun cloneHeadFromImage(
        bitmap: Bitmap,
        onProgress: (ConversionStage, String, Int) -> Unit
    ): RiggedModel3D {
        val scaledBitmap = withContext(Dispatchers.Default) { downscaleForInference(bitmap) }
        val promptText = """
Analyze the face/head in this image carefully to clone it as a detailed 3D bust with a 62-joint facial rig for close-up chat.
Sample exact realistic colors (skin, subtle skin shadow, cheek tint, eyebrows, eye iris, sclera, lips, inner mouth, hair, hair highlight streak if any, collar/shoulders, glasses/beard if present).
Estimate accurate facial proportion ratios around 1.0 (faceWidthRatio, faceHeightRatio, jawWidthRatio, chinLengthRatio, eyeSpacingRatio, eyeSizeRatio, noseWidthRatio, noseLengthRatio, lipFullnessRatio, mouthWidthRatio, earSizeRatio).
Pick the closest hairStyle from SHORT, MEDIUM, LONG, BUZZ, BALD, CURLY, SPIKY, HELMET.
        """.trimIndent()

        onProgress(ConversionStage.ANALYZING_SILHOUETTE, "Analyzing facial image with the local vision model…", 0)
        val jsonText = LocalLlmClient.generateVisionJson(
            config = localLlmConfigProvider(),
            bitmap = scaledBitmap,
            prompt = promptText + """

Return ONLY one valid JSON object with these fields:
title, description, confidence, riggingNotes, skinHex, skinShadowHex, hairHex, hairAccentHex,
eyeIrisHex, eyeScleraHex, eyebrowHex, lipHex, innerMouthHex, cheekTintHex, collarHex,
collarAccentHex, metallic, roughness, faceWidthRatio, faceHeightRatio, jawWidthRatio,
chinLengthRatio, eyeSpacingRatio, eyeSizeRatio, noseWidthRatio, noseLengthRatio,
lipFullnessRatio, mouthWidthRatio, earSizeRatio, hairStyle, hasGlasses, glassesHex,
hasBeard, beardHex.
Use numeric values for all ratios and material values. hairStyle must be SHORT, MEDIUM, LONG,
BUZZ, BALD, CURLY, SPIKY, or HELMET. Do not include markdown or commentary.
""".trimIndent(),
            maxTokens = 4096
        )
        onProgress(ConversionStage.SYNTHESIZING_MESH, "Local model returned facial profile; assembling rig…", jsonText.length)

        if (jsonText.isBlank()) {
            throw IllegalStateException("The model returned an empty head clone profile.")
        }

        onProgress(ConversionStage.FINALIZING, "Assembling 62-bone facial rig for close-up chat…", jsonText.length)
        return withContext(Dispatchers.Default) {
            val j = JSONObject(jsonText)
            val profile = HeadCloneProfile(
                title = j.optString("title", "Cloned Head").ifBlank { "Cloned Head" },
                description = j.optString("description", "High-density 62-joint cloned 3D head rig."),
                confidence = j.optDouble("confidence", 0.92).toFloat().coerceIn(0.5f, 0.99f),
                riggingNotes = j.optString("riggingNotes", ""),
                skinHex = j.optString("skinHex", "#B87E5B"),
                skinShadowHex = j.optString("skinShadowHex", "#945F40"),
                hairHex = j.optString("hairHex", "#4A2C2A"),
                hairAccentHex = if (j.isNull("hairAccentHex")) null else j.optString("hairAccentHex").takeIf { it.isNotBlank() },
                eyeIrisHex = j.optString("eyeIrisHex", "#B45309"),
                eyeScleraHex = j.optString("eyeScleraHex", "#F1F5F9"),
                eyebrowHex = j.optString("eyebrowHex", "#3B231E"),
                lipHex = j.optString("lipHex", "#B56A5A"),
                innerMouthHex = j.optString("innerMouthHex", "#4A1D24"),
                cheekTintHex = j.optString("cheekTintHex", "#B9755A"),
                collarHex = j.optString("collarHex", "#CBD5E1"),
                collarAccentHex = j.optString("collarAccentHex", "#22D3EE"),
                metallic = j.optDouble("metallic", 0.06).toFloat(),
                roughness = j.optDouble("roughness", 0.56).toFloat(),
                faceWidthRatio = j.optDouble("faceWidthRatio", 1.0).toFloat(),
                faceHeightRatio = j.optDouble("faceHeightRatio", 1.0).toFloat(),
                jawWidthRatio = j.optDouble("jawWidthRatio", 0.95).toFloat(),
                chinLengthRatio = j.optDouble("chinLengthRatio", 1.0).toFloat(),
                eyeSpacingRatio = j.optDouble("eyeSpacingRatio", 1.0).toFloat(),
                eyeSizeRatio = j.optDouble("eyeSizeRatio", 1.05).toFloat(),
                noseWidthRatio = j.optDouble("noseWidthRatio", 1.0).toFloat(),
                noseLengthRatio = j.optDouble("noseLengthRatio", 1.0).toFloat(),
                lipFullnessRatio = j.optDouble("lipFullnessRatio", 1.05).toFloat(),
                mouthWidthRatio = j.optDouble("mouthWidthRatio", 1.0).toFloat(),
                earSizeRatio = j.optDouble("earSizeRatio", 1.0).toFloat(),
                hairStyle = HeadHairStyle.fromRaw(j.optString("hairStyle", "SHORT")),
                hasGlasses = j.optBoolean("hasGlasses", false),
                glassesHex = j.optString("glassesHex", "#334155"),
                hasBeard = j.optBoolean("hasBeard", false),
                beardHex = j.optString("beardHex", j.optString("hairHex", "#3B231E"))
            )
            HeadCloneRigBuilder.build(profile)
        }
    }

    suspend fun sendHeadChatReply(
        model: RiggedModel3D,
        history: List<HeadChatMessage>,
        userMessage: String
    ): Pair<String, FacialExpression> {
        return LocalLlmClient.sendChatReply(
            config = localLlmConfigProvider(),
            model = model,
            history = history,
            userMessage = userMessage,
            knowledgeContext = ""
        )
    }

    suspend fun extractArmoryItemFromImage(
        bitmap: Bitmap,
        sourceLabel: String
    ): CollectedArmoryItem {
        val scaledBitmap = withContext(Dispatchers.Default) { downscaleForInference(bitmap) }
        val prompt = """
You are a costume & armor archive specialist and 3D concept artist.
Analyze the clothing, armor, or costume pieces visible in this image.
Ignore any human wearer's identity and focus strictly on extracting the garments, armor plates, textiles, hardware, and matching accessories into a reusable Armory Collection entry.
Return:
- Short evocative title (2-4 words)
- styleTag (e.g. Medieval Plate, Gothic Armor, Dark Elven, Cyber Vampire)
- category from Medieval, Gothic, Fantasy, Cyberpunk, Custom
- concise summary
- 3 to 5 accurate hex palette swatches
- 5 to 12 extracted pieces (name, slot, material, colorHex)
- calloutPrompt: a crisp white-background (#FFFFFF) ghost-mannequin full outfit callout sheet prompt describing every garment and surrounding matching accessories, editorial & PG-13, no text/watermarks.
        """.trimIndent()

        val jsonText = LocalLlmClient.generateVisionJson(
            config = localLlmConfigProvider(),
            bitmap = scaledBitmap,
            prompt = prompt + """

Return ONLY one valid JSON object with fields title, styleTag, category, summary,
paletteHexes (array of 3-5 hex strings), pieces (array of 5-12 objects with name, slot,
material, colorHex), and calloutPrompt. category must be Medieval, Gothic, Fantasy,
Cyberpunk, or Custom. No markdown or commentary.
""".trimIndent(),
            maxTokens = 4096
        )

        if (jsonText.isBlank()) {
            throw IllegalStateException("The model returned an empty outfit breakdown.")
        }

        return withContext(Dispatchers.Default) {
            val obj = JSONObject(jsonText)
            val palette = mutableListOf<String>()
            obj.optJSONArray("paletteHexes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optString(i).trim().takeIf { it.startsWith("#") && it.length in 4..9 }?.let(palette::add)
                }
            }
            if (palette.isEmpty()) {
                palette.addAll(listOf("#272A30", "#64748B", "#B91C1C"))
            }

            val pieces = mutableListOf<ArmorPiece>()
            obj.optJSONArray("pieces")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val p = arr.optJSONObject(i) ?: continue
                    pieces.add(
                        ArmorPiece(
                            name = p.optString("name", "Armor Piece").ifBlank { "Armor Piece" },
                            slot = p.optString("slot", "Torso").ifBlank { "Torso" },
                            material = p.optString("material", "Steel").ifBlank { "Steel" },
                            colorHex = p.optString("colorHex", "#94A3B8").ifBlank { "#94A3B8" }
                        )
                    )
                }
            }

            CollectedArmoryItem(
                id = "armory_${UUID.randomUUID().toString().take(8)}",
                title = obj.optString("title", "Collected Outfit").ifBlank { "Collected Outfit" },
                styleTag = obj.optString("styleTag", "Custom").ifBlank { "Custom" },
                category = obj.optString("category", "Custom").ifBlank { "Custom" },
                sourceLabel = sourceLabel.take(48),
                summary = obj.optString("summary", "Extracted costume & armor set."),
                calloutPrompt = obj.optString("calloutPrompt", ""),
                paletteHexes = palette.take(5),
                pieces = pieces,
                thumbnailPath = "",
                createdAtMs = System.currentTimeMillis()
            )
        }
    }

    private fun buildRiggingPrompt(
        category: RigCategory,
        density: RigDensity,
        learnedRulesPrompt: String = ""
    ): String {
        val costumeAddendum = if (category == RigCategory.COSTUME_SHEET) {
            """
COSTUME DESIGN / ARMOR / GHOST-MANNEQUIN SHEET MODE:
- The image is an isolated costume design sheet, medieval/gothic armor callout sheet, or ghost-mannequin render on a white background with matching accessories arranged around the center outfit.
- Do NOT model a human head or exposed mannequin body unless a helmet/visor/mask/collar is shown—assemble the 3D outfit or armor set onto a clean wearable skeletal mannequin frame!
- Integrate the arranged matching accessories directly onto their proper anatomical bones:
  * Helmets/visors/crowns -> head bone; gorgets/chokers/collars -> neck bone
  * Shoulder pauldrons/capes/wings/draped sleeves -> chest/clavicle/shoulder/wing bones
  * Vambraces/gauntlets/gloves/bracers -> forearm/wrist bones; shields -> left forearm bone if shown
  * Cuirass/breastplate/corset -> spine_01/chest bones; belts/tassets/faulds/tabards/skirts -> pelvis/spine/tail bones
  * Cuisses/poleyns/greaves/sabatons/boots -> thigh/knee/ankle/foot bones
- Add dedicated secondary bones for flowing capes, tabards, layered skirts, or wings when visible so they animate fluidly.
- Faithfully capture surface finishes: brushed/fluted steel & chrome armor (metallic 0.82-0.96, roughness 0.16-0.34), blackened gothic iron (metallic 0.72-0.88, roughness 0.24-0.42), matte velvet/silk/lace/tabards (metallic 0.0-0.08, roughness 0.65-0.88), leather straps/belts (metallic 0.12-0.25, roughness 0.38-0.58).
            """.trimIndent()
        } else ""

        val learnedBlock = if (learnedRulesPrompt.isNotBlank()) "\n$learnedRulesPrompt\n" else ""

        return """
You are an expert 3D character artist and technical rigging director.
Analyze the attached image carefully and reconstruct it as a complete articulated 3D rigged model in JSON matching the response schema.

Target Rig Archetype: ${category.label} — ${category.promptHint}
Skeleton Density: ${density.label} (${density.minBones} to ${density.maxBones} joints).
$costumeAddendum$learnedBlock
Coordinate & Hierarchy Rules (RIGHT-HANDED Y-UP):
- +Y is UP, +Z faces the viewer (front of subject), +X is the subject's LEFT (viewer's right), -X is the subject's RIGHT (viewer's left).
- Root joint (usually "pelvis" or "root") MUST have parentId = null and restOffset near {x:0, y:0.95, z:0} for bipedal standing figures (or ~{x:0, y:0.55, z:0} for quadrupeds).
- Every child joint's restOffset is RELATIVE to its parent joint! Keep bone offsets anatomically accurate and symmetric for left/right pairs.
- Example bipedal joint chain (~18-24 bones): pelvis -> spine_01 -> chest -> neck -> head; chest -> clavicle_l -> shoulder_l -> elbow_l -> wrist_l; symmetric _r arm chain; pelvis -> hip_l -> knee_l -> ankle_l -> foot_l; symmetric _r leg chain.
- Example quadruped chain (~18-24 bones): pelvis -> spine_01 -> chest -> neck -> head -> snout; chest -> front_shoulder_l -> front_elbow_l -> front_paw_l; symmetric _r; pelvis -> hind_hip_l -> hind_knee_l -> hind_ankle_l -> hind_paw_l; symmetric _r; pelvis -> tail_01 -> tail_02 -> tail_03.
- Custom wing anatomy (when wings are visible): attach BOTH wings inside the same character skeleton under `chest` using boneGroup `WING_LEFT`/`WING_RIGHT`: `wing_root_{l,r}` -> `wing_upper_{l,r}` -> `wing_elbow_{l,r}` -> `wing_fore_{l,r}` -> finger rays or covert/secondary/primary feather rows (`wing_ray_1_{l,r}`, `wing_ray_2_{l,r}`, `wing_ray_3_{l,r}`) -> `wing_tip_{l,r}`. Demon wings use bone arms + elbow claw + blended membrane webbing; Angel wings use layered feather rows + flexible tips; Valkyrie wings use armored shoulder roots + sculpted blade feathers.
- Keep bone IDs clean snake_case and set mirrorId accurately for symmetric left/right pairs.

Mesh Geometry & Material Rules:
- Create 16 to 28 well-proportioned volumetric meshParts covering the FULL silhouette: torso/bodice/corset/jacket, waist/belt, pelvis, neck/collar, head/visor/helmet/ears, upper arms, forearms/gauntlets, hands, shoulder armor/pauldrons, capes/wings/skirts, thighs, shins, boots/paws, and accessories visible in the image.
- Each meshPart's `offset` is LOCAL relative to its `jointId` (e.g. offset midway along the bone toward the child joint so parts connect solidly with NO floating gaps!).
- Choose accurate `scale` {x, y, z} dimensions (full width, height, depth of the segment) so parts overlap cleanly at joints like a real stylized 3D character.
- Use `colorHex` sampled faithfully from the actual colors of that exact part in the image (include accent colors, crimson/cyan piping, silver filigree, trim, armor plates).
- Set realistic `metallic` and `roughness` values (steel/chrome: metallic 0.65-0.95, roughness 0.18-0.42; cloth/velvet/fur/skin: metallic 0.0-0.1, roughness 0.65-0.9).
- Populate `secondaryWeights` (1-2 nearby parent/child joints with weights 0.1-0.35) on limb, garment, and torso parts for smooth skeletal skinning.

Be precise, clean, and concise with strings so the entire rig JSON fits comfortably within the output budget.

Return ONLY one valid JSON object with exactly these top-level fields:
"title", "category", "description", "confidence", "riggingNotes", "joints", "meshParts".
Each joint must contain "id", "name", "parentId" (null for the single root), "restOffset" ({x,y,z}),
"radius", "boneGroup", and "mirrorId" (null if not mirrored).
Each meshPart must contain "id", "name", "jointId", "shapeType", "scale" ({x,y,z}),
"offset" ({x,y,z}), "rotationDeg" ({x,y,z}), "colorHex", "metallic", "roughness",
and "secondaryWeights" (array of {jointId,weight}).
Use only JSON values, no markdown fences, no prose, no trailing commas.
        """.trimIndent()
    }

    private fun downscaleForInference(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val maxDim = maxOf(w, h)
        if (maxDim <= MAX_INPUT_IMAGE_PX) return source
        val scale = MAX_INPUT_IMAGE_PX.toFloat() / maxDim.toFloat()
        val nw = (w * scale).toInt().coerceAtLeast(1)
        val nh = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, nw, nh, true)
    }

    companion object {
        suspend fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val maxSide = maxOf(info.size.width, info.size.height)
                        if (maxSide > 1024) {
                            val ratio = 1024f / maxSide.toFloat()
                            decoder.setTargetSize(
                                (info.size.width * ratio).toInt().coerceAtLeast(1),
                                (info.size.height * ratio).toInt().coerceAtLeast(1)
                            )
                        }
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode user image URI", e)
                null
            }
        }

        suspend fun loadBitmapFromDrawable(context: Context, resId: Int): Bitmap? = withContext(Dispatchers.IO) {
            try {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
                BitmapFactory.decodeResource(context.resources, resId, opts)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode sample drawable", e)
                null
            }
        }
    }
}
