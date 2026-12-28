package com.example.data

import android.graphics.Bitmap
import android.util.Base64
import java.io.ByteArrayOutputStream
import com.example.model.FacialExpression
import com.example.model.HeadChatMessage
import com.example.model.RiggedModel3D
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

object LocalLlmClient {

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val THINK_BLOCK_REGEX = Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)
    private val CODE_FENCE_JSON_REGEX = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\})\\s*```", RegexOption.IGNORE_CASE)
    private val FIRST_JSON_OBJ_REGEX = Regex("\\{[\\s\\S]*\\}")

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * Normalizes an OpenAI-compatible base URL (strips trailing slash and /chat/completions suffix).
     * Allows plain http:// for local loopback / private LAN hosts (Ollama, LM Studio, llama.cpp),
     * and enforces https:// for public internet hosts.
     */
    fun validateAndNormalizeUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Enter your local LLM server URL (e.g. http://192.168.1.50:11434/v1)."))
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Invalid URL. Include http:// or https:// and host/port."))
        if (parsed.scheme != "http" && parsed.scheme != "https") {
            return Result.failure(IllegalArgumentException("Only http:// (local LAN) or https:// URLs are supported."))
        }
        if (parsed.host.isBlank()) {
            return Result.failure(IllegalArgumentException("URL is missing a host address."))
        }
        if (parsed.scheme == "http" && !isPrivateOrLocalHost(parsed.host)) {
            return Result.failure(
                IllegalArgumentException("Use https:// for public internet hosts. Plain http:// is allowed for local LAN and localhost.")
            )
        }

        val cleanedPath = parsed.encodedPath
            .trimEnd('/')
            .removeSuffix("/chat/completions")
            .removeSuffix("/models")
            .trimEnd('/')

        val normalized = parsed.newBuilder()
            .encodedPath(if (cleanedPath.isEmpty()) "/" else "$cleanedPath")
            .query(null)
            .fragment(null)
            .build()
            .toString()
            .trimEnd('/')

        return Result.success(normalized)
    }

    fun isPrivateOrLocalHost(host: String): Boolean {
        val h = host.trim().lowercase().removeSurrounding("[", "]")
        if (h == "localhost" || h == "::1" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home.arpa")) {
            return true
        }
        val ipv4 = h.split('.')
        if (ipv4.size == 4) {
            val octets = ipv4.map { it.toIntOrNull() ?: return false }
            if (octets.any { it !in 0..255 }) return false
            val (a, b) = octets[0] to octets[1]
            return a == 127 ||
                a == 10 ||
                (a == 172 && b in 16..31) ||
                (a == 192 && b == 168) ||
                (a == 169 && b == 254)
        }
        return false
    }

    suspend fun testConnection(config: LocalLlmConfig): LocalLlmTestResult = withContext(Dispatchers.IO) {
        val baseUrl = validateAndNormalizeUrl(config.baseUrl).getOrElse { err ->
            return@withContext LocalLlmTestResult(
                ok = false,
                latencyMs = 0L,
                message = err.message ?: "Invalid server URL."
            )
        }

        val startMs = System.currentTimeMillis()
        val reqBuilder = Request.Builder()
            .url("$baseUrl/models")
            .get()
            .header("Accept", "application/json")
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        try {
            client.newCall(reqBuilder.build()).execute().use { response ->
                val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val hint = when (response.code) {
                        401, 403 -> "Authentication rejected (check optional API key)."
                        404 -> "Endpoint /models not found. Try ending the URL with /v1."
                        else -> "Server returned HTTP ${response.code}."
                    }
                    return@withContext LocalLlmTestResult(ok = false, latencyMs = latency, message = hint)
                }
                val models = parseModelsList(bodyText)
                val requiredModels = listOf(config.modelName, config.imageModelName())
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                val missingModels = if (models.isEmpty()) {
                    emptyList()
                } else {
                    requiredModels.filterNot { requested ->
                        models.any { installed ->
                            installed.equals(requested, ignoreCase = true) ||
                                installed.removeSuffix(":latest").equals(requested.removeSuffix(":latest"), ignoreCase = true)
                        }
                    }
                }
                val modelSummary = when {
                    models.isEmpty() ->
                        "Server connected (${latency}ms). It did not list model IDs, so model availability could not be verified."
                    missingModels.isNotEmpty() ->
                        "Server connected (${latency}ms), but selected model(s) are not installed: ${missingModels.joinToString()}. Choose an installed model ID or install the missing model."
                    else ->
                        "Connected (${latency}ms) • text and vision model IDs found."
                }
                LocalLlmTestResult(
                    ok = true,
                    latencyMs = latency,
                    message = modelSummary,
                    discoveredModels = models,
                    modelsReady = if (models.isEmpty()) null else missingModels.isEmpty()
                )
            }
        } catch (e: IOException) {
            val latency = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            LocalLlmTestResult(
                ok = false,
                latencyMs = latency,
                message = "Could not reach $baseUrl (${e.message ?: "connection failed"})."
            )
        }
    }

    /**
     * Sends an image and a structured-output prompt to a local OpenAI-compatible vision model.
     * The image is encoded in memory and is never uploaded to a hosted service.
     */
    suspend fun generateVisionJson(
        config: LocalLlmConfig,
        bitmap: Bitmap,
        prompt: String,
        maxTokens: Int = 8192
    ): String = withContext(Dispatchers.IO) {
        if (!config.isReadyForChat()) {
            throw IllegalStateException("Local AI is not configured. Enable Local LLM and save its server URL and text model first.")
        }
        val baseUrl = validateAndNormalizeUrl(config.baseUrl).getOrThrow()
        val targetModel = config.imageModelName()
        if (targetModel.isBlank()) {
            throw IllegalStateException("Enter a vision-capable Ollama model in Vision model name.")
        }
        val imageBytes = ByteArrayOutputStream().use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 82, output)) {
                throw IOException("Could not encode the selected image for local inference.")
            }
            output.toByteArray()
        }
        if (imageBytes.size > 8 * 1024 * 1024) {
            throw IOException("Encoded image exceeds the 8 MB local inference limit.")
        }
        val imageData = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", prompt))
            .put(
                JSONObject()
                    .put("type", "image_url")
                    .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageData"))
            )
        val messages = JSONArray().put(
            JSONObject()
                .put("role", "user")
                .put("content", content)
        )
        val payload = JSONObject().apply {
            put("model", targetModel)
            put("messages", messages)
            put("temperature", 0.1)
            put("max_tokens", maxTokens)
            put("stream", false)
            put("response_format", JSONObject().put("type", "json_object"))
        }
        val request = Request.Builder()
            .url("$baseUrl/chat/completions")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .header("Accept", "application/json")
            .apply {
                if (config.apiKey.isNotBlank()) {
                    header("Authorization", "Bearer ${config.apiKey.trim()}")
                }
            }
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = when (response.code) {
                    400, 422 -> "The selected local model may not support image input or JSON mode. Choose a vision-capable Ollama model."
                    401, 403 -> "Local vision model rejected the API key (HTTP ${response.code})."
                    404 -> "Local vision model or /chat/completions endpoint was not found (HTTP 404)."
                    else -> "Local vision model returned HTTP ${response.code}: ${body.take(240)}"
                }
                throw IOException(detail)
            }
            val raw = extractAssistantContent(body)
                ?: throw IOException("Local vision model returned an empty completion.")
            extractJsonObject(raw)
                ?: throw IOException("Local vision model did not return a valid JSON object. Try a vision model with reliable JSON output.")
        }
    }

    private fun extractJsonObject(raw: String): String? {
        val cleaned = raw.replace(THINK_BLOCK_REGEX, "").trim()
        val fenced = CODE_FENCE_JSON_REGEX.find(cleaned)?.groupValues?.get(1)
        val candidate = fenced ?: FIRST_JSON_OBJ_REGEX.find(cleaned)?.value ?: return null
        return runCatching { JSONObject(candidate).toString() }.getOrNull()
    }

    suspend fun sendChatReply(
        config: LocalLlmConfig,
        model: RiggedModel3D,
        history: List<HeadChatMessage>,
        userMessage: String,
        knowledgeContext: String
    ): Pair<String, FacialExpression> = withContext(Dispatchers.IO) {
        if (!config.isReadyForChat()) throw IllegalStateException("Enable Local AI and configure its local text model before using character chat.")
        val baseUrl = validateAndNormalizeUrl(config.baseUrl).getOrThrow()
        val targetModel = config.modelName.trim().ifBlank { "default" }

        val systemPrompt = buildString {
            appendLine(
                "You are speaking directly through an animated 3D cloned head bust named \"${model.title}\" " +
                    "(${model.description}) rigged with ${model.joints.size} facial joints in a close-up chat window."
            )
            appendLine("Reply naturally and concisely in 1-2 short sentences suitable for real-time lip-sync speech.")
            appendLine(
                "Prefer returning ONLY valid JSON: {\"reply\":\"...\",\"expression\":\"neutral|happy|surprised|thinking|curious|sad|vampire_grin|predator|snarl|feral_roar\"}."
            )
            if (knowledgeContext.isNotBlank()) {
                appendLine()
                appendLine(knowledgeContext)
            }
        }.trim()

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.takeLast(8).forEach { msg ->
                put(
                    JSONObject()
                        .put("role", if (msg.isUser) "user" else "assistant")
                        .put("content", msg.text)
                )
            }
            put(JSONObject().put("role", "user").put("content", userMessage))
        }

        val payload = JSONObject().apply {
            put("model", targetModel)
            put("messages", messages)
            put("temperature", 0.7)
            put("max_tokens", 220)
            put("stream", false)
        }

        val reqBuilder = Request.Builder()
            .url("$baseUrl/chat/completions")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .header("Accept", "application/json")
        if (config.apiKey.isNotBlank()) {
            reqBuilder.header("Authorization", "Bearer ${config.apiKey.trim()}")
        }

        client.newCall(reqBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val msg = when (response.code) {
                    401, 403 -> "Local LLM rejected API key (HTTP ${response.code})."
                    404 -> "Model or /chat/completions endpoint not found (HTTP 404)."
                    else -> "Local LLM returned HTTP ${response.code}."
                }
                throw IOException(msg)
            }
            val content = extractAssistantContent(rawBody)
                ?: throw IOException("Local LLM returned an empty completion payload.")
            parseChatCompletionReply(content)
        }
    }

    internal fun parseModelsList(bodyText: String): List<String> {
        return runCatching {
            val root = JSONObject(bodyText)
            val data = root.optJSONArray("data") ?: return emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val id = item.optString("id").trim()
                    if (id.isNotEmpty() && id !in this) add(id)
                }
            }.take(20)
        }.getOrDefault(emptyList())
    }

    private fun extractAssistantContent(rawBody: String): String? {
        return runCatching {
            val root = JSONObject(rawBody)
            val choices = root.optJSONArray("choices") ?: return null
            val first = choices.optJSONObject(0) ?: return null
            val message = first.optJSONObject("message")
            message?.optString("content")?.takeIf { it.isNotBlank() }
                ?: first.optString("text").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun parseChatCompletionReply(rawContent: String): Pair<String, FacialExpression> {
        val cleaned = rawContent
            .replace(THINK_BLOCK_REGEX, "")
            .trim()
        if (cleaned.isEmpty()) {
            return "I'm listening." to FacialExpression.NEUTRAL
        }

        val candidateJson = CODE_FENCE_JSON_REGEX.find(cleaned)?.groupValues?.get(1)
            ?: if (cleaned.startsWith("{") && cleaned.endsWith("}")) cleaned else FIRST_JSON_OBJ_REGEX.find(cleaned)?.value

        if (!candidateJson.isNullOrBlank()) {
            val parsed = runCatching {
                val obj = JSONObject(candidateJson)
                val reply = obj.optString("reply").trim()
                if (reply.isNotEmpty()) {
                    val expr = FacialExpression.fromName(obj.optString("expression", "neutral"))
                    reply to expr
                } else {
                    null
                }
            }.getOrNull()
            if (parsed != null) return parsed
        }

        val plain = cleaned
            .removeSurrounding("\"")
            .replace(Regex("\\s+"), " ")
            .take(360)
        return plain to inferExpressionFromText(plain)
    }

    private fun inferExpressionFromText(text: String): FacialExpression {
        val lower = text.lowercase()
        return when {
            "roar" in lower || "beast" in lower -> FacialExpression.FERAL_ROAR
            "fang" in lower || "vampire" in lower || "blood" in lower -> FacialExpression.VAMPIRE_GRIN
            "growl" in lower || "snarl" in lower || "hiss" in lower -> FacialExpression.SNARL
            "!" in text && ("glad" in lower || "great" in lower || "love" in lower || "happy" in lower || "hello" in lower) -> FacialExpression.HAPPY
            "wow" in lower || "whoa" in lower || "really?" in lower -> FacialExpression.SURPRISED
            "sorry" in lower || "unfortunately" in lower || "sad" in lower -> FacialExpression.SAD
            "?" in text -> FacialExpression.CURIOUS
            "think" in lower || "consider" in lower || "perhaps" in lower -> FacialExpression.THINKING
            else -> FacialExpression.NEUTRAL
        }
    }
}
