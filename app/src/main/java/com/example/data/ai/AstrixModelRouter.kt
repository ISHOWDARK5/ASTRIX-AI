package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AstrixModel
import com.example.data.model.ChatMessage
import com.example.data.model.ModelProvider
import com.example.data.preferences.LocalPreferencesStore
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "AstrixModelRouter"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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
    "deadline exceeded",
)

sealed interface StreamEvent {
    data class Delta(val accumulatedText: String) : StreamEvent
    data class Completed(
        val fullText: String,
        val inputTokens: Long,
        val outputTokens: Long,
        val usedFallback: Boolean,
        val latencyMs: Long,
    ) : StreamEvent
}

class AstrixModelRouter(
    private val localPreferencesStore: LocalPreferencesStore,
) {
    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val fallbackFlashModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private fun buildSystemInstruction(model: AstrixModel, projectSystemPrompt: String?): Content? {
        val roleNote = when (model.modelIdentifier) {
            "astrix-code" -> "You are ASTRIX Code, a senior software architect and systems engineer. Deliver clean, idiomatic, production-ready code with concise explanations."
            "astrix-reasoning" -> "You are ASTRIX Reasoning. Think rigorously step-by-step, verify edge cases, and present clear structured conclusions."
            "astrix-vision" -> "You are ASTRIX Vision, a precise multimodal analyst for UI, diagrams, documents, and visual artifacts."
            "astrix-ultra" -> "You are ASTRIX Ultra, a deep frontier intelligence model built for comprehensive architecture, strategy, and research."
            "astrix-flash" -> "You are ASTRIX Flash, a fast, crisp, high-precision assistant."
            else -> "You are ${model.name} on the ASTRIX AI platform. Be accurate, clear, and helpful."
        }
        val combined = buildString {
            append(roleNote)
            if (!projectSystemPrompt.isNullOrBlank()) {
                append("\n\nWorkspace instructions:\n")
                append(projectSystemPrompt.trim())
            }
        }
        return content { text(combined) }
    }

    private fun resolveThinkingLevel(model: AstrixModel): ThinkingLevel {
        return when {
            model.backendModelId == "gemini-3.5-flash-lite" -> ThinkingLevel.MINIMAL
            model.modelIdentifier == "astrix-reasoning" -> ThinkingLevel.MEDIUM
            else -> ThinkingLevel.LOW
        }
    }

    private fun createPrimaryGeminiModel(
        model: AstrixModel,
        projectSystemPrompt: String?,
    ): GenerativeModel {
        val backendId = model.backendModelId.ifBlank { "gemini-4-hydrogen" }
        val level = resolveThinkingLevel(model)
        return Firebase.ai.generativeModel(
            modelName = backendId,
            generationConfig = generationConfig {
                maxOutputTokens = model.maxOutputTokens.toInt().coerceIn(512, 32768)
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = buildSystemInstruction(model, projectSystemPrompt),
        )
    }

    private fun createFallbackGeminiModel(
        model: AstrixModel,
        projectSystemPrompt: String?,
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                maxOutputTokens = model.maxOutputTokens.toInt().coerceIn(512, 8192)
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = buildSystemInstruction(model, projectSystemPrompt),
        )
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

    fun streamCompletion(
        model: AstrixModel,
        history: List<ChatMessage>,
        userPrompt: String,
        attachedImage: Bitmap? = null,
        attachedTextContent: String? = null,
        attachedFileName: String? = null,
        projectSystemPrompt: String? = null,
    ): Flow<StreamEvent> = flow {
        val startedAt = System.currentTimeMillis()
        val effectivePrompt = buildString {
            if (!attachedTextContent.isNullOrBlank()) {
                append("Attached file (${attachedFileName ?: "document"}):\n```\n")
                append(attachedTextContent.take(24_000))
                append("\n```\n\n")
            }
            append(userPrompt)
        }

        if (model.parsedProvider != ModelProvider.ASTRIX_CORE) {
            val result = invokeExternalEndpoint(
                model = model,
                history = history,
                userPrompt = effectivePrompt,
                projectSystemPrompt = projectSystemPrompt,
            )
            val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
            emit(StreamEvent.Delta(result.text))
            emit(
                StreamEvent.Completed(
                    fullText = result.text,
                    inputTokens = result.inputTokens,
                    outputTokens = result.outputTokens,
                    usedFallback = false,
                    latencyMs = latency,
                )
            )
            return@flow
        }

        val chatHistory = history.takeLast(18).mapNotNull { msg ->
            val role = when (msg.role) {
                "user" -> "user"
                "assistant" -> "model"
                else -> null
            } ?: return@mapNotNull null
            if (msg.content.isBlank()) return@mapNotNull null
            content(role) { text(msg.content) }
        }

        val currentContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(effectivePrompt)
        }

        suspend fun runStreamingAttempt(
            generativeModel: GenerativeModel,
            timeoutMs: Long,
        ): Triple<String, Long, Long> = withTimeout(timeoutMs) {
            val buffer = StringBuilder()
            var promptTokens = 0L
            var outputTokens = 0L

            val stream = if (chatHistory.isEmpty()) {
                generativeModel.generateContentStream(currentContent)
            } else {
                val chat = generativeModel.startChat(history = chatHistory)
                chat.sendMessageStream(currentContent)
            }

            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(StreamEvent.Delta(buffer.toString()))
                }
                chunk.usageMetadata?.let { meta ->
                    val inCount = meta.promptTokenCount ?: 0
                    val outCount = meta.candidatesTokenCount ?: 0
                    if (inCount > 0) promptTokens = inCount.toLong()
                    if (outCount > 0) outputTokens = outCount.toLong()
                }
            }
            val fullText = buffer.toString()
            if (promptTokens <= 0L) {
                promptTokens = estimateTokenCount(
                    history.joinToString("\n") { it.content } + "\n" + effectivePrompt
                ) + if (attachedImage != null) 258L else 0L
            }
            if (outputTokens <= 0L) {
                outputTokens = estimateTokenCount(fullText)
            }
            Triple(fullText, promptTokens, outputTokens)
        }

        var usedFallback = false
        val (fullText, inTokens, outTokens) = try {
            val primary = createPrimaryGeminiModel(model, projectSystemPrompt)
            runStreamingAttempt(primary, PRIMARY_TIMEOUT_MS)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ${model.backendModelId} timed out; failing over", e)
            usedFallback = true
            val fallback = if (model.backendModelId == "gemini-3.5-flash-lite") {
                fallbackFlashModel
            } else {
                createFallbackGeminiModel(model, projectSystemPrompt)
            }
            runStreamingAttempt(fallback, FALLBACK_TIMEOUT_MS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e) || model.backendModelId == "gemini-3.5-flash-lite") {
                throw e
            }
            Log.w(TAG, "Primary model ${model.backendModelId} hit transient error; failing over", e)
            usedFallback = true
            val fallback = createFallbackGeminiModel(model, projectSystemPrompt)
            runStreamingAttempt(fallback, FALLBACK_TIMEOUT_MS)
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("The model returned an empty response. Please try again.")
        }

        val latency = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        emit(
            StreamEvent.Completed(
                fullText = fullText,
                inputTokens = inTokens,
                outputTokens = outTokens,
                usedFallback = usedFallback,
                latencyMs = latency,
            )
        )
    }

    suspend fun testModelConnection(model: AstrixModel): Result<String> {
        return try {
            val started = System.currentTimeMillis()
            var responseText = ""
            var tokens = 0L
            streamCompletion(
                model = model,
                history = emptyList(),
                userPrompt = "Reply with exactly: ASTRIX_CONNECTION_OK",
            ).collect { event ->
                if (event is StreamEvent.Completed) {
                    responseText = event.fullText.trim()
                    tokens = event.inputTokens + event.outputTokens
                }
            }
            val elapsed = System.currentTimeMillis() - started
            Result.success("Connected (${elapsed}ms • $tokens tokens): $responseText")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Model connection test failed for ${model.modelIdentifier}", e)
            Result.failure(e)
        }
    }

    private data class ExternalCompletionResult(
        val text: String,
        val inputTokens: Long,
        val outputTokens: Long,
    )

    private suspend fun invokeExternalEndpoint(
        model: AstrixModel,
        history: List<ChatMessage>,
        userPrompt: String,
        projectSystemPrompt: String?,
    ): ExternalCompletionResult = withContext(Dispatchers.IO) {
        val rawUrl = model.endpointUrl?.trim().orEmpty()
        require(rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            "Connected model '${model.name}' requires a valid HTTP/HTTPS inference endpoint URL."
        }
        val targetUrl = if (rawUrl.endsWith("/chat/completions")) {
            rawUrl
        } else {
            rawUrl.trimEnd('/') + "/v1/chat/completions"
        }

        val messagesJson = JSONArray().apply {
            if (!projectSystemPrompt.isNullOrBlank()) {
                put(JSONObject().put("role", "system").put("content", projectSystemPrompt))
            }
            history.takeLast(16).forEach { msg ->
                if (msg.content.isNotBlank() && (msg.role == "user" || msg.role == "assistant")) {
                    put(JSONObject().put("role", msg.role).put("content", msg.content))
                }
            }
            put(JSONObject().put("role", "user").put("content", userPrompt))
        }

        val bodyJson = JSONObject().apply {
            put("model", model.backendModelId)
            put("messages", messagesJson)
            put("max_tokens", model.maxOutputTokens.coerceAtMost(8192L))
            put("stream", false)
        }

        val token = localPreferencesStore.getCustomEndpointToken(model.id)
        val requestBuilder = Request.Builder()
            .url(targetUrl)
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .header("Content-Type", "application/json")

        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        httpClient.newCall(requestBuilder.build()).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("External endpoint HTTP ${response.code}: ${rawBody.take(240)}")
            }
            val parsed = JSONObject(rawBody)
            val choices = parsed.optJSONArray("choices")
            val content = choices?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("External endpoint returned no assistant content.")

            val usage = parsed.optJSONObject("usage")
            val inTokens = usage?.optLong("prompt_tokens", 0L)?.takeIf { it > 0L }
                ?: estimateTokenCount(userPrompt)
            val outTokens = usage?.optLong("completion_tokens", 0L)?.takeIf { it > 0L }
                ?: estimateTokenCount(content)

            ExternalCompletionResult(
                text = content,
                inputTokens = inTokens,
                outputTokens = outTokens,
            )
        }
    }

    companion object {
        fun estimateTokenCount(text: String): Long {
            if (text.isBlank()) return 0L
            return ((text.length + 3) / 4).toLong().coerceAtLeast(1L)
        }
    }
}
