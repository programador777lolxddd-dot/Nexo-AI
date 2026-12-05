package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.AiAssistantMode
import com.example.model.AiModelOption
import com.example.model.AiStudioSettings
import com.example.model.ChatMessage
import com.example.model.ThinkingIntensity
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
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "CloudAiService"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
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

sealed interface CloudStreamEvent {
    data class Delta(val accumulatedText: String, val modelName: String) : CloudStreamEvent
    data class Completed(val fullText: String, val modelName: String) : CloudStreamEvent
}

class CloudAiService {

    private data class ModelCacheKey(
        val modelId: String,
        val thinkingLevel: ThinkingLevel,
        val temperature: Float,
        val systemInstruction: String
    )

    private val modelCache = mutableMapOf<ModelCacheKey, GenerativeModel>()

    private fun resolveThinkingLevel(
        model: AiModelOption,
        intensity: ThinkingIntensity
    ): ThinkingLevel {
        return when (intensity) {
            ThinkingIntensity.FAST ->
                if (model.supportsMinimalThinking) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
            ThinkingIntensity.BALANCED -> ThinkingLevel.MEDIUM
            ThinkingIntensity.DEEP -> ThinkingLevel.HIGH
        }
    }

    private fun buildSystemInstruction(
        mode: AiAssistantMode,
        settings: AiStudioSettings
    ): String = buildString {
        append(mode.systemInstruction)
        val lengthDirective = settings.responseLength.promptDirective
        if (lengthDirective.isNotBlank()) {
            append("\n\nPreferencia de extensión: ")
            append(lengthDirective)
        }
        val custom = settings.customInstructions.trim()
        if (custom.isNotBlank()) {
            append("\n\nInstrucciones personalizadas del usuario:\n")
            append(custom)
        }
    }

    private fun getModel(
        modelOption: AiModelOption,
        intensity: ThinkingIntensity,
        temperature: Float,
        systemInstruction: String
    ): GenerativeModel {
        val level = resolveThinkingLevel(modelOption, intensity)
        val key = ModelCacheKey(
            modelId = modelOption.modelId,
            thinkingLevel = level,
            temperature = temperature,
            systemInstruction = systemInstruction
        )
        return modelCache.getOrPut(key) {
            Firebase.ai.generativeModel(
                modelName = modelOption.modelId,
                generationConfig = generationConfig {
                    this.temperature = temperature
                    thinkingConfig = thinkingConfig {
                        this.thinkingLevel = level
                    }
                },
                systemInstruction = content { text(systemInstruction) }
            )
        }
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

    fun streamChatReply(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachmentBitmap: Bitmap?,
        mode: AiAssistantMode,
        settings: AiStudioSettings
    ): Flow<CloudStreamEvent> = flow {
        val historyContent: List<Content> = historyMessages.map { msg ->
            val role = if (msg.role == ChatMessage.ROLE_MODEL) "model" else "user"
            content(role) {
                text(msg.text)
            }
        }

        val userTurnContent: Content = content("user") {
            if (attachmentBitmap != null) {
                image(attachmentBitmap)
            }
            text(userPrompt)
        }

        val combinedInstruction = buildSystemInstruction(mode, settings)
        val primaryOption = settings.selectedModel
        val primaryName = primaryOption.modelId
        val canFallback = primaryOption != AiModelOption.FLASH_LITE_35

        suspend fun executeAttempt(
            model: GenerativeModel,
            timeoutMs: Long,
            onChunk: suspend (String) -> Unit
        ): String {
            return withTimeout(timeoutMs) {
                val chat = model.startChat(history = historyContent)
                val accumulated = StringBuilder()
                chat.sendMessageStream(userTurnContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onChunk(accumulated.toString())
                    }
                }
                accumulated.toString()
            }
        }

        var usedModel = primaryName
        val finalText = try {
            val primary = getModel(
                modelOption = primaryOption,
                intensity = settings.thinkingIntensity,
                temperature = settings.temperature,
                systemInstruction = combinedInstruction
            )
            executeAttempt(primary, PRIMARY_TIMEOUT_MS) { textSoFar ->
                emit(CloudStreamEvent.Delta(textSoFar, primaryName))
            }
        } catch (e: TimeoutCancellationException) {
            if (!canFallback) throw e
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $primaryName timed out; falling back to $FALLBACK_MODEL", e)
            usedModel = FALLBACK_MODEL
            val fallback = getModel(
                modelOption = AiModelOption.FLASH_LITE_35,
                intensity = ThinkingIntensity.FAST,
                temperature = settings.temperature,
                systemInstruction = combinedInstruction
            )
            executeAttempt(fallback, FALLBACK_TIMEOUT_MS) { textSoFar ->
                emit(CloudStreamEvent.Delta(textSoFar, FALLBACK_MODEL))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!canFallback || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $primaryName hit transient error; falling back to $FALLBACK_MODEL", e)
            usedModel = FALLBACK_MODEL
            val fallback = getModel(
                modelOption = AiModelOption.FLASH_LITE_35,
                intensity = ThinkingIntensity.FAST,
                temperature = settings.temperature,
                systemInstruction = combinedInstruction
            )
            executeAttempt(fallback, FALLBACK_TIMEOUT_MS) { textSoFar ->
                emit(CloudStreamEvent.Delta(textSoFar, FALLBACK_MODEL))
            }
        }

        emit(CloudStreamEvent.Completed(finalText, usedModel))
    }
}
