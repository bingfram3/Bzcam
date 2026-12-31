package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.model.AiApiProtocol
import com.example.model.AiEngineType
import com.example.model.AiProviderConfig
import com.example.model.AiRecipe
import com.example.model.LensCapabilities
import com.example.model.ReferenceMatchMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.concurrent.TimeUnit

/**
 * Dual-engine AI Camera Operator:
 * 1) Built-in Gemini via Firebase AI Logic using gemini-4-carbon with ThinkingLevel.HIGH
 *    (no maxOutputTokens set, honoring high-thinking reasoning requirement) and automatic
 *    transient-error failover to gemini-3.5-flash-lite.
 * 2) Optional user-configured OpenAI-compatible third-party vision/text API with encrypted keys.
 */
class AiCameraOperator {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun buildGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = AiRecipeSchema.recipeSchema
        // Note: Intentionally omitting maxOutputTokens per high-thinking configuration requirement.
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-carbon",
            generationConfig = buildGenerationConfig(ThinkingLevel.HIGH),
            systemInstruction = content { text(AiRecipeSchema.buildSystemPrompt()) }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(AiRecipeSchema.buildSystemPrompt()) }
        )
    }

    suspend fun generateRecipe(
        prompt: String,
        lens: LensCapabilities,
        config: AiProviderConfig,
        customApiKey: String,
        referenceBitmap: Bitmap? = null,
        matchMode: ReferenceMatchMode = ReferenceMatchMode.MATCH_CLOSELY,
        appContext: AiAppContext? = null,
        onStatus: (String) -> Unit
    ): AiRecipe {
        val contextPrompt = AiRecipeSchema.buildUserPrompt(prompt, lens, referenceBitmap != null, matchMode, appContext)

        if (config.engineType == AiEngineType.CUSTOM_OPENAI) {
            if (referenceBitmap != null && !config.visionCapable) {
                throw IllegalStateException(
                    "The selected custom model (${config.modelName}) is marked non-vision. Enable Vision Capable or switch to built-in Gemini for reference-photo analysis."
                )
            }
            if (customApiKey.isBlank()) {
                throw IllegalStateException("Enter an API key in AI Settings for ${config.providerName}, or switch to built-in Gemini.")
            }
            if (config.modelName.isBlank()) {
                throw IllegalStateException("Enter a model name for ${config.providerName} in AI Settings.")
            }
            onStatus("Calling ${config.providerName} (${config.modelName})...")
            val json = when (config.protocol) {
                AiApiProtocol.ANTHROPIC_MESSAGES -> callAnthropicMessages(config, customApiKey, contextPrompt, referenceBitmap)
                AiApiProtocol.OPENAI_COMPATIBLE -> callOpenAiCompatible(config, customApiKey, contextPrompt, referenceBitmap)
            }
            return RecipeValidator.parseRecipeJson(json)
        }

        // Built-in Firebase AI Logic (gemini-4-carbon with ThinkingLevel.HIGH)
        val inputContent = if (referenceBitmap != null) {
            val resized = resizeForVision(referenceBitmap, 1024)
            content {
                image(resized)
                text(contextPrompt)
            }
        } else {
            content { text(contextPrompt) }
        }

        onStatus(if (referenceBitmap != null) "Analyzing reference photo with Gemini high thinking..." else "Reasoning optimal camera recipe...")
        val jsonText = runWithFallback(
            primary = primaryModel,
            fallback = fallbackModel,
            onFallback = { onStatus("Primary busy — switching to fast Gemini fallback...") }
        ) { model ->
            val sb = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("AI returned an empty recipe. Please try again.")
        }
        return RecipeValidator.parseRecipeJson(jsonText)
    }

    suspend fun testCustomConnection(config: AiProviderConfig, apiKey: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = normalizeBaseUrl(config.baseUrl)
                validateHttpsUrl(baseUrl)
                if (apiKey.isBlank()) error("API key is empty.")
                if (config.modelName.isBlank()) error("Model name is empty.")

                val request = when (config.protocol) {
                    AiApiProtocol.ANTHROPIC_MESSAGES -> {
                        val bodyJson = JSONObject().apply {
                            put("model", config.modelName.trim())
                            put("max_tokens", 16)
                            put("messages", JSONArray().put(JSONObject().apply {
                                put("role", "user")
                                put("content", "Reply with OK.")
                            }))
                        }
                        Request.Builder()
                            .url("$baseUrl/messages")
                            .addHeader("x-api-key", apiKey.trim())
                            .addHeader("anthropic-version", ANTHROPIC_API_VERSION)
                            .addHeader("Content-Type", "application/json")
                            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                            .build()
                    }
                    AiApiProtocol.OPENAI_COMPATIBLE -> {
                        val bodyJson = JSONObject().apply {
                            put("model", config.modelName.trim())
                            put("messages", JSONArray().put(JSONObject().apply {
                                put("role", "user")
                                put("content", "Reply with OK.")
                            }))
                            put("max_tokens", 16)
                        }
                        buildOpenAiRequest("$baseUrl/chat/completions", baseUrl, apiKey.trim(), bodyJson)
                    }
                }

                httpClient.newCall(request).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val detail = extractErrorMessage(raw).ifBlank { resp.message }
                        error("HTTP ${resp.code}: ${detail.take(140)}")
                    }
                    val inlineErr = extractInlineError(raw)
                    if (inlineErr != null) error(inlineErr.take(140))
                    "Connected to ${config.providerName} · ${config.modelName} (HTTP ${resp.code})"
                }
            }
        }

    suspend fun fetchAvailableModels(config: AiProviderConfig, apiKey: String): Result<List<String>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val baseUrl = normalizeBaseUrl(config.baseUrl)
                validateHttpsUrl(baseUrl)
                if (config.protocol == AiApiProtocol.ANTHROPIC_MESSAGES) {
                    error("Use a suggested Claude model or type the model ID manually.")
                }
                val isOpenRouter = "openrouter.ai" in baseUrl.lowercase()
                if (!isOpenRouter && apiKey.isBlank()) {
                    error("Enter an API key first to fetch models from ${config.providerName}.")
                }
                val reqBuilder = Request.Builder()
                    .url("$baseUrl/models")
                    .get()
                if (apiKey.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer ${apiKey.trim()}")
                }
                if (isOpenRouter) {
                    reqBuilder.addHeader("HTTP-Referer", OPENROUTER_REFERER)
                    reqBuilder.addHeader("X-Title", OPENROUTER_TITLE)
                }

                httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val raw = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val detail = extractErrorMessage(raw).ifBlank { resp.message }
                        error("HTTP ${resp.code}: ${detail.take(120)}")
                    }
                    val data = JSONObject(raw).optJSONArray("data")
                        ?: error("Unexpected model list response.")
                    val ids = mutableListOf<String>()
                    for (i in 0 until data.length()) {
                        val id = data.optJSONObject(i)?.optString("id").orEmpty()
                        if (id.isNotBlank()) ids.add(id)
                    }
                    ids.distinct().sorted().take(120)
                }
            }
        }

    private suspend fun callOpenAiCompatible(
        config: AiProviderConfig,
        apiKey: String,
        promptText: String,
        bitmap: Bitmap?
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(config.baseUrl)
        validateHttpsUrl(baseUrl)
        val endpoint = "$baseUrl/chat/completions"
        val userContent: Any = if (bitmap != null) {
            val resized = resizeForVision(bitmap, 1024)
            val baos = ByteArrayOutputStream()
            resized.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", promptText))
                put(JSONObject().put("type", "image_url").put(
                    "image_url",
                    JSONObject().put("url", "data:image/jpeg;base64,$b64")
                ))
            }
        } else {
            promptText
        }

        val systemText = AiRecipeSchema.buildSystemPrompt() + "\n" + AiRecipeSchema.buildOpenAiJsonContract()
        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemText))
            put(JSONObject().put("role", "user").put("content", userContent))
        }

        fun executeChat(includeJsonResponseFormat: Boolean): Pair<Int, String> {
            val payload = JSONObject().apply {
                put("model", config.modelName.trim())
                if (includeJsonResponseFormat) {
                    put("response_format", JSONObject().put("type", "json_object"))
                }
                put("messages", messages)
            }
            val request = buildOpenAiRequest(endpoint, baseUrl, apiKey.trim(), payload)
            return httpClient.newCall(request).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        var (code, raw) = executeChat(includeJsonResponseFormat = true)
        if ((code == 400 || code == 422) && raw.lowercase().let {
                "response_format" in it || "json_object" in it || "structured" in it || "not support" in it
            }
        ) {
            Log.w(TAG, "${config.providerName} rejected response_format; retrying without it")
            val retry = executeChat(includeJsonResponseFormat = false)
            code = retry.first
            raw = retry.second
        }

        if (code !in 200..299) {
            val detail = extractErrorMessage(raw).ifBlank { raw.take(180) }
            error("${config.providerName} HTTP $code: ${detail.take(180)}")
        }
        val inlineErr = extractInlineError(raw)
        if (inlineErr != null) error("${config.providerName}: ${inlineErr.take(180)}")

        val parsed = JSONObject(raw)
        val messageObj = parsed.getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
        val contentAny = messageObj.opt("content")
        when (contentAny) {
            is String -> contentAny
            is JSONArray -> buildString {
                for (i in 0 until contentAny.length()) {
                    val part = contentAny.optJSONObject(i)
                    if (part != null && part.has("text")) append(part.optString("text"))
                }
            }
            else -> error("${config.providerName} returned an empty message.")
        }
    }

    private suspend fun callAnthropicMessages(
        config: AiProviderConfig,
        apiKey: String,
        promptText: String,
        bitmap: Bitmap?
    ): String = withContext(Dispatchers.IO) {
        val baseUrl = normalizeBaseUrl(config.baseUrl)
        validateHttpsUrl(baseUrl)
        val endpoint = "$baseUrl/messages"

        val contentBlocks = JSONArray().apply {
            if (bitmap != null) {
                val resized = resizeForVision(bitmap, 1024)
                val baos = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                put(JSONObject().apply {
                    put("type", "image")
                    put("source", JSONObject().apply {
                        put("type", "base64")
                        put("media_type", "image/jpeg")
                        put("data", b64)
                    })
                })
            }
            put(JSONObject().put("type", "text").put("text", promptText))
        }

        val payload = JSONObject().apply {
            put("model", config.modelName.trim())
            put("max_tokens", 2048)
            put("system", AiRecipeSchema.buildSystemPrompt() + "\n" + AiRecipeSchema.buildOpenAiJsonContract())
            put("messages", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("content", contentBlocks)
            }))
        }

        val request = Request.Builder()
            .url(endpoint)
            .addHeader("x-api-key", apiKey.trim())
            .addHeader("anthropic-version", ANTHROPIC_API_VERSION)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        httpClient.newCall(request).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                val detail = extractErrorMessage(raw).ifBlank { resp.message }
                error("${config.providerName} HTTP ${resp.code}: ${detail.take(180)}")
            }
            val parsed = JSONObject(raw)
            val contentArr = parsed.optJSONArray("content") ?: error("Anthropic returned empty content.")
            buildString {
                for (i in 0 until contentArr.length()) {
                    val block = contentArr.optJSONObject(i)
                    if (block?.optString("type") == "text") {
                        append(block.optString("text"))
                    }
                }
            }.ifBlank { error("Anthropic returned no text content.") }
        }
    }

    private fun buildOpenAiRequest(
        endpoint: String,
        baseUrl: String,
        apiKey: String,
        payload: JSONObject
    ): Request {
        val builder = Request.Builder()
            .url(endpoint)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
        if ("openrouter.ai" in baseUrl.lowercase()) {
            builder.addHeader("HTTP-Referer", OPENROUTER_REFERER)
            builder.addHeader("X-Title", OPENROUTER_TITLE)
        }
        return builder
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
    }

    private fun extractErrorMessage(raw: String): String {
        return runCatching {
            val obj = JSONObject(raw)
            val err = obj.opt("error")
            when (err) {
                is JSONObject -> err.optString("message").ifBlank { err.toString() }
                is String -> err
                else -> obj.optString("message")
            }
        }.getOrDefault("")
    }

    private fun extractInlineError(raw: String): String? {
        return runCatching {
            val obj = JSONObject(raw)
            if (obj.has("error") && !obj.isNull("error")) {
                extractErrorMessage(raw).ifBlank { "Upstream provider returned an error." }
            } else null
        }.getOrNull()
    }

    private fun normalizeBaseUrl(rawUrl: String): String {
        return rawUrl.trim()
            .trimEnd('/')
            .removeSuffix("/chat/completions")
            .removeSuffix("/messages")
            .trimEnd('/')
    }

    private fun validateHttpsUrl(url: String) {
        val uri = runCatching { URI(url.trim()) }.getOrNull()
            ?: throw IllegalArgumentException("Invalid base URL format.")
        if (uri.scheme?.lowercase() != "https") {
            throw IllegalArgumentException("Custom AI endpoint must use HTTPS for API key protection.")
        }
        val host = uri.host?.lowercase().orEmpty()
        if (host.isBlank() || host == "localhost" || host.startsWith("127.") ||
            host.startsWith("10.") || host.startsWith("169.254.") || host.startsWith("192.168.") ||
            PRIVATE_172_REGEX.containsMatchIn(host)
        ) {
            throw IllegalArgumentException("Private or loopback endpoints are blocked for security.")
        }
    }

    private fun resizeForVision(source: Bitmap, maxDim: Int): Bitmap {
        val longest = maxOf(source.width, source.height)
        if (longest <= maxDim) return source
        val scale = maxDim.toFloat() / longest.toFloat()
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).toInt().coerceAtLeast(1),
            (source.height * scale).toInt().coerceAtLeast(1),
            true
        )
    }


    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        onFallback: () -> Unit,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary gemini-4-carbon timed out; failing over", e)
            onFallback()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
            onFallback()
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    companion object {
        private const val TAG = "AiCameraOperator"
        private const val ANTHROPIC_API_VERSION = "2023-06-01"
        private const val OPENROUTER_REFERER = "https://optikstudio.app"
        private const val OPENROUTER_TITLE = "Optik Studio"
        private const val PRIMARY_TIMEOUT_MS = 45_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val PRIVATE_172_REGEX = Regex("^172\\.(?:1[6-9]|2\\d|3[01])\\.")
        private val TRANSIENT_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
