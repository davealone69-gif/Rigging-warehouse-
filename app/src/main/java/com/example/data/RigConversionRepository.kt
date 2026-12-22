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
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "RigConversionRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INPUT_IMAGE_PX = 896

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class RigConversionRepository {

    private val vec3Schema: Schema = Schema.obj(
        properties = mapOf(
            "x" to Schema.double(description = "X coordinate or angle"),
            "y" to Schema.double(description = "Y coordinate or angle"),
            "z" to Schema.double(description = "Z coordinate or angle")
        )
    )

    private val jointSchema: Schema = Schema.obj(
        properties = mapOf(
            "id" to Schema.string(description = "Unique snake_case joint identifier e.g. pelvis, spine_01, shoulder_l"),
            "name" to Schema.string(description = "Human-readable bone name"),
            "parentId" to Schema.string(description = "Parent joint id or null for root joint", nullable = true),
            "restOffset" to vec3Schema,
            "radius" to Schema.double(description = "Joint sphere radius in model units, typically 0.03 to 0.08"),
            "boneGroup" to Schema.enumeration(
                values = listOf("CORE", "SPINE", "HEAD", "LEFT_ARM", "RIGHT_ARM", "LEFT_LEG", "RIGHT_LEG", "TAIL", "WING_LEFT", "WING_RIGHT"),
                description = "Semantic bone group for color coding and animation"
            ),
            "mirrorId" to Schema.string(description = "Opposite L/R joint id if symmetric, otherwise null", nullable = true)
        ),
        optionalProperties = listOf("parentId", "mirrorId")
    )

    private val weightSchema: Schema = Schema.obj(
        properties = mapOf(
            "jointId" to Schema.string(description = "Secondary influencing joint id"),
            "weight" to Schema.double(description = "Influence weight between 0.05 and 0.45")
        )
    )

    private val meshPartSchema: Schema = Schema.obj(
        properties = mapOf(
            "id" to Schema.string(description = "Unique snake_case part id"),
            "name" to Schema.string(description = "Readable part name e.g. Chest Armor, Left Thigh"),
            "jointId" to Schema.string(description = "Primary joint id this mesh segment attaches to"),
            "shapeType" to Schema.enumeration(
                values = listOf("ellipsoid", "capsule", "box", "tapered_cylinder", "sphere", "conical"),
                description = "3D primitive shape best matching this anatomical or armor segment"
            ),
            "scale" to vec3Schema,
            "offset" to vec3Schema,
            "rotationDeg" to vec3Schema,
            "colorHex" to Schema.string(description = "Sampled albedo hex color from image e.g. #CBD5E1"),
            "metallic" to Schema.double(description = "0.0 matte fabric/organic to 1.0 polished metal"),
            "roughness" to Schema.double(description = "0.1 glossy to 1.0 rough matte"),
            "secondaryWeights" to Schema.array(
                items = weightSchema,
                description = "Up to 2 nearby parent/child joints for smooth skinning transitions"
            )
        ),
        optionalProperties = listOf("secondaryWeights")
    )

    private val rigModelSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short descriptive name of the 3D subject"),
            "category" to Schema.string(description = "Detected rig category e.g. Humanoid, Quadruped, Mech, Creature, Prop"),
            "description" to Schema.string(description = "One-sentence summary of the reconstructed geometry and skeleton"),
            "confidence" to Schema.double(description = "Reconstruction confidence from 0.5 to 0.99"),
            "riggingNotes" to Schema.string(description = "Concise notes on proportions, limb symmetry, and skin weighting"),
            "joints" to Schema.array(
                items = jointSchema,
                description = "Full hierarchical skeleton ordered root-first with accurate Y-up right-handed offsets"
            ),
            "meshParts" to Schema.array(
                items = meshPartSchema,
                description = "Detailed 3D volumetric segments covering torso, head, limbs, armor/accessories, and tail matching image colors"
            )
        )
    )

    private val headCloneSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short name for the cloned 3D head bust"),
            "description" to Schema.string(description = "Brief visual summary of face, hair, eyes, and collar"),
            "confidence" to Schema.double(description = "0.6 to 0.99 confidence score"),
            "riggingNotes" to Schema.string(description = "Short note on detected facial proportions and styling"),
            "skinHex" to Schema.string(description = "Primary skin hex color sampled from photo"),
            "skinShadowHex" to Schema.string(description = "Slightly darker neck/jaw shading skin hex"),
            "hairHex" to Schema.string(description = "Primary hair/helmet hex color"),
            "hairAccentHex" to Schema.string(description = "Optional hair highlight/streak hex color", nullable = true),
            "eyeIrisHex" to Schema.string(description = "Eye iris hex color"),
            "eyeScleraHex" to Schema.string(description = "Eye sclera hex color usually #F1F5F9"),
            "eyebrowHex" to Schema.string(description = "Eyebrow hex color"),
            "lipHex" to Schema.string(description = "Natural lip hex color"),
            "innerMouthHex" to Schema.string(description = "Dark inner oral cavity hex color e.g. #4A1D24"),
            "cheekTintHex" to Schema.string(description = "Subtle warm cheek tint hex close to skin tone"),
            "collarHex" to Schema.string(description = "Jacket/shirt/collar primary hex color"),
            "collarAccentHex" to Schema.string(description = "Collar trim or glow accent hex color"),
            "metallic" to Schema.double(description = "0.04 organic skin to 0.75 metallic droid head"),
            "roughness" to Schema.double(description = "0.25 shiny to 0.75 matte"),
            "faceWidthRatio" to Schema.double(description = "0.85 narrow to 1.20 wide"),
            "faceHeightRatio" to Schema.double(description = "0.90 short to 1.20 elongated"),
            "jawWidthRatio" to Schema.double(description = "0.75 tapered to 1.20 square"),
            "chinLengthRatio" to Schema.double(description = "0.80 short to 1.20 prominent"),
            "eyeSpacingRatio" to Schema.double(description = "0.90 close to 1.18 wide"),
            "eyeSizeRatio" to Schema.double(description = "0.88 smaller to 1.28 expressive"),
            "noseWidthRatio" to Schema.double(description = "0.80 slim to 1.25 broad"),
            "noseLengthRatio" to Schema.double(description = "0.80 short to 1.22 long"),
            "lipFullnessRatio" to Schema.double(description = "0.82 thin to 1.35 full"),
            "mouthWidthRatio" to Schema.double(description = "0.85 narrow to 1.20 wide"),
            "earSizeRatio" to Schema.double(description = "0.82 small to 1.22 prominent"),
            "hairStyle" to Schema.enumeration(
                values = listOf("SHORT", "MEDIUM", "LONG", "BUZZ", "BALD", "CURLY", "SPIKY", "HELMET"),
                description = "Closest matching hair or helmet style"
            ),
            "hasGlasses" to Schema.boolean(description = "True if glasses/eyewear visible"),
            "glassesHex" to Schema.string(description = "Glasses frame hex or #334155"),
            "hasBeard" to Schema.boolean(description = "True if beard or mustache visible"),
            "beardHex" to Schema.string(description = "Beard hex color or hair color")
        ),
        optionalProperties = listOf("hairAccentHex")
    )

    private val headChatSchema: Schema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Friendly, concise conversational reply in 1-2 sentences matching the cloned character persona"),
            "expression" to Schema.enumeration(
                values = listOf("neutral", "happy", "surprised", "thinking", "curious", "sad"),
                description = "Facial expression emotion that matches the reply"
            )
        )
    )

    private val armoryPieceSchema: Schema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Specific piece name e.g. Fluted Gothic Pauldrons, Sallet Helm, Velvet Tabard"),
            "slot" to Schema.string(description = "Body slot e.g. Head, Neck, Shoulders, Chest, Waist, Arms, Hands, Legs, Feet, Shield, Cape"),
            "material" to Schema.string(description = "Primary material e.g. Blackened Steel, Chainmail, Velvet, Leather"),
            "colorHex" to Schema.string(description = "Sampled hex color e.g. #272A30")
        )
    )

    private val armoryExtractionSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short evocative name for this outfit or armor set (2-4 words)"),
            "styleTag" to Schema.string(description = "Specific aesthetic tag e.g. Gothic Plate, Medieval Steel, Cyber Vampire, Victorian Gothic"),
            "category" to Schema.enumeration(
                values = listOf("Medieval", "Gothic", "Fantasy", "Cyberpunk", "Custom"),
                description = "Broad collection filter category"
            ),
            "summary" to Schema.string(description = "Concise 1-2 sentence description of the extracted garments or armor silhouette"),
            "paletteHexes" to Schema.array(
                items = Schema.string(description = "Hex color string like #1F2937"),
                description = "3 to 5 dominant color swatches sampled from the outfit or armor"
            ),
            "pieces" to Schema.array(
                items = armoryPieceSchema,
                description = "5 to 12 distinct extracted clothing, armor, or accessory pieces"
            ),
            "calloutPrompt" to Schema.string(description = "Clean studio white-background #FFFFFF ghost-mannequin callout sheet prompt recreating this exact outfit and accessories with no model inside")
        )
    )

    private fun buildConfig(level: ThinkingLevel, schema: Schema = rigModelSchema) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, rigModelSchema)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, rigModelSchema)
        )
    }

    private val primaryHeadModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, headCloneSchema)
        )
    }

    private val fallbackHeadModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, headCloneSchema)
        )
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, headChatSchema)
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, headChatSchema)
        )
    }

    private val primaryArmoryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, armoryExtractionSchema)
        )
    }

    private val fallbackArmoryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, armoryExtractionSchema)
        )
    }

    suspend fun convertImageToRig(
        bitmap: Bitmap,
        category: RigCategory,
        density: RigDensity,
        learnedRulesPrompt: String = "",
        onAutoRepairs: (List<String>) -> Unit = {},
        localLlmConfig: LocalLlmConfig? = null,
        onProgress: (ConversionStage, String, Int) -> Unit
    ): RiggedModel3D {
        val scaledBitmap = withContext(Dispatchers.Default) { downscaleForInference(bitmap) }
        val promptText = buildRiggingPrompt(category, density, learnedRulesPrompt)
        val inputContent = content {
            image(scaledBitmap)
            text(promptText)
        }

        val localConfig = localLlmConfig?.takeIf { it.isReadyForChat() }
        val jsonText = if (localConfig != null) {
            onProgress(ConversionStage.ANALYZING_SILHOUETTE, "Sending image to configured local vision model…", 0)
            LocalLlmClient.generateVisionCompletion(
                config = localConfig,
                bitmap = scaledBitmap,
                prompt = promptText,
                maxTokens = 12000
            )
        } else runWithFallback { model ->
            val buffer = StringBuilder()
            onProgress(ConversionStage.ANALYZING_SILHOUETTE, "Scanning subject silhouette and proportions…", 0)
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val len = buffer.length
                    val stage = when {
                        buffer.contains("\"secondaryWeights\"") || len > 5200 -> ConversionStage.BINDING_WEIGHTS
                        buffer.contains("\"meshParts\"") || len > 2800 -> ConversionStage.SYNTHESIZING_MESH
                        buffer.contains("\"joints\"") || len > 400 -> ConversionStage.RIGGING_SKELETON
                        else -> ConversionStage.ANALYZING_SILHOUETTE
                    }
                    val detail = when (stage) {
                        ConversionStage.ANALYZING_SILHOUETTE -> "Extracting pose, colors, and limb landmarks…"
                        ConversionStage.RIGGING_SKELETON -> "Generating hierarchical bone tree…"
                        ConversionStage.SYNTHESIZING_MESH -> "Constructing volumetric 3D segments…"
                        ConversionStage.BINDING_WEIGHTS -> "Computing smooth skin weight influences…"
                        ConversionStage.FINALIZING -> "Normalizing coordinates and grounding…"
                    }
                    onProgress(stage, detail, len)
                }
            }
            buffer.toString()
        }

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
        localLlmConfig: LocalLlmConfig? = null,
        learnedRulesPrompt: String = "",
        onProgress: (ConversionStage, String, Int) -> Unit
    ): RiggedModel3D {
        val scaledBitmap = withContext(Dispatchers.Default) { downscaleForInference(bitmap) }
        val learnedBlock = learnedRulesPrompt.takeIf { it.isNotBlank() }?.let { "\n\n$it" }.orEmpty()
        val promptText = """
Analyze the face/head in this image carefully to clone it as a detailed 3D bust with a 62-joint facial rig for close-up chat.
Sample exact realistic colors (skin, subtle skin shadow, cheek tint, eyebrows, eye iris, sclera, lips, inner mouth, hair, hair highlight streak if any, collar/shoulders, glasses/beard if present).
Estimate accurate facial proportion ratios around 1.0 (faceWidthRatio, faceHeightRatio, jawWidthRatio, chinLengthRatio, eyeSpacingRatio, eyeSizeRatio, noseWidthRatio, noseLengthRatio, lipFullnessRatio, mouthWidthRatio, earSizeRatio).
Pick the closest hairStyle from SHORT, MEDIUM, LONG, BUZZ, BALD, CURLY, SPIKY, HELMET.
        """.trimIndent() + learnedBlock

        val inputContent = content {
            image(scaledBitmap)
            text(promptText)
        }

        val localConfig = localLlmConfig?.takeIf { it.isReadyForChat() }
        val jsonText = if (localConfig != null) {
            onProgress(ConversionStage.ANALYZING_SILHOUETTE, "Sending portrait to configured local vision model…", 0)
            LocalLlmClient.generateVisionCompletion(
                config = localConfig,
                bitmap = scaledBitmap,
                prompt = promptText,
                maxTokens = 7000
            )
        } else runWithFallback(primaryHeadModel, fallbackHeadModel) { model ->
            val buffer = StringBuilder()
            onProgress(ConversionStage.ANALYZING_SILHOUETTE, "Scanning facial landmarks and skin/hair tones…", 0)
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    val len = buffer.length
                    val stage = when {
                        len > 900 -> ConversionStage.BINDING_WEIGHTS
                        len > 500 -> ConversionStage.RIGGING_SKELETON
                        len > 200 -> ConversionStage.SYNTHESIZING_MESH
                        else -> ConversionStage.ANALYZING_SILHOUETTE
                    }
                    val detail = when (stage) {
                        ConversionStage.ANALYZING_SILHOUETTE -> "Extracting iris, brow, lip, and hair colors…"
                        ConversionStage.SYNTHESIZING_MESH -> "Sculpting layered facial mesh geometry…"
                        ConversionStage.RIGGING_SKELETON -> "Generating 62-joint facial rig hierarchy…"
                        ConversionStage.BINDING_WEIGHTS -> "Binding eyes, lids, brows, jaw, and lip weights…"
                        ConversionStage.FINALIZING -> "Calibrating close-up portrait camera…"
                    }
                    onProgress(stage, detail, len)
                }
            }
            buffer.toString()
        }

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
        val transcript = history.takeLast(6).joinToString("\n") { msg ->
            if (msg.isUser) "User: ${msg.text}" else "${model.title}: ${msg.text}"
        }
        val prompt = """
You are speaking directly through an animated 3D cloned head bust named "${model.title}" (${model.description}) rigged with ${model.joints.size} facial joints in a close-up chat window.
Reply naturally, warmly, and concisely in 1-2 short sentences suitable for real-time lip-sync speech.
Select the matching facial expression from: neutral, happy, surprised, thinking, curious, sad.

Recent conversation:
$transcript
User: $userMessage
        """.trimIndent()

        val jsonText = runWithFallback(primaryChatModel, fallbackChatModel) { gm ->
            val buffer = StringBuilder()
            gm.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Empty chat response received.")
        }
        val obj = JSONObject(jsonText)
        val reply = obj.optString("reply", "I'm ready to chat!").ifBlank { "I'm ready to chat!" }
        val expr = FacialExpression.fromName(obj.optString("expression", "neutral"))
        return reply to expr
    }

    suspend fun extractArmoryItemFromImage(
        bitmap: Bitmap,
        sourceLabel: String,
        localLlmConfig: LocalLlmConfig? = null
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

        val inputContent = content {
            image(scaledBitmap)
            text(prompt)
        }

        val localConfig = localLlmConfig?.takeIf { it.isReadyForChat() }
        val jsonText = if (localConfig != null) {
            // Local vision model selected for this extraction.
            LocalLlmClient.generateVisionCompletion(
                config = localConfig,
                bitmap = scaledBitmap,
                prompt = promptText,
                maxTokens = 7000
            )
        } else runWithFallback(primaryArmoryModel, fallbackArmoryModel) { gm ->
            val buffer = StringBuilder()
            gm.generateContentStream(inputContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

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

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T =
        runWithFallback(primaryModel, fallbackModel, block)

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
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
