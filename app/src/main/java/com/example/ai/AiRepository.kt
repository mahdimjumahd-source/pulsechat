package com.example.ai

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.i18n.AppLanguage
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
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

private const val TAG = "FirebaseAiRepo"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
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

data class AiAttachment(
    val name: String,
    val mimeType: String,
    val base64Data: String? = null,
    val textContent: String? = null,
) {
    val isImage: Boolean get() = mimeType.startsWith("image/")
}

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" or "assistant"
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val attachmentName: String? = null,
    val attachmentMimeType: String? = null,
    val imageBase64: String? = null,
)

data class AiChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val messages: List<AiChatMessage> = emptyList(),
)

/**
 * Abstraction for live PulseChat AI Assistant responses powered by Firebase AI Logic (Gemini).
 * Errors are propagated directly to the UI — never swallowed or replaced with sample text.
 */
interface AiRepository {
    suspend fun sendMessage(
        prompt: String,
        history: List<AiChatMessage>,
        language: AppLanguage,
        attachment: AiAttachment? = null,
        onPartialText: (String) -> Unit = {},
    ): AiChatMessage
}

/**
 * Live Gemini repository backed by Firebase AI Logic (`Firebase.ai`) and App Check.
 * Supports text, multimodal image analysis, and document/text attachments with automatic failover
 * from `gemini-4-hydrogen` (`ThinkingLevel.LOW`) to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`).
 */
class FirebaseAiRepository : AiRepository {

    private fun buildSystemInstruction(): Content = content {
        text(
            "You are PulseChat AI Assistant, a helpful, concise, and friendly assistant inside " +
                "the PulseChat messaging app created by Mahdi. Always reply clearly in the " +
                "same language the user writes in (supporting Arabic, English, Chinese, Spanish, " +
                "Russian, French, and Turkish fluently). You can analyze images, summarize documents, " +
                "translate, write messages, explain code, and answer questions thoroughly."
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = buildSystemInstruction(),
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW keeps latency low safely.
        createModel(modelName = PRIMARY_MODEL, level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = FALLBACK_MODEL, level = ThinkingLevel.MINIMAL)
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

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient failure; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun buildUserContent(prompt: String, attachment: AiAttachment?): Content =
        content("user") {
            if (attachment != null) {
                when {
                    attachment.isImage && !attachment.base64Data.isNullOrBlank() -> {
                        val bytes = Base64.decode(attachment.base64Data, Base64.NO_WRAP)
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bitmap != null) {
                            image(bitmap)
                        } else {
                            inlineData(bytes, attachment.mimeType)
                        }
                    }
                    !attachment.textContent.isNullOrBlank() -> {
                        text("Attached file: ${attachment.name}\n\n${attachment.textContent.take(24_000)}")
                    }
                    !attachment.base64Data.isNullOrBlank() -> {
                        val bytes = Base64.decode(attachment.base64Data, Base64.NO_WRAP)
                        inlineData(bytes, attachment.mimeType)
                    }
                }
            }
            val cleanPrompt = prompt.trim()
            if (cleanPrompt.isNotEmpty()) {
                text(cleanPrompt)
            } else if (attachment != null) {
                text("Please analyze this attachment and explain what it contains.")
            }
        }

    override suspend fun sendMessage(
        prompt: String,
        history: List<AiChatMessage>,
        language: AppLanguage,
        attachment: AiAttachment?,
        onPartialText: (String) -> Unit,
    ): AiChatMessage {
        val chatHistory = history
            .filter { it.text.isNotBlank() || !it.imageBase64.isNullOrBlank() }
            .map { msg ->
                val role = if (msg.role == "user") "user" else "model"
                content(role) {
                    if (!msg.attachmentName.isNullOrBlank() && msg.role == "user") {
                        text("[Attachment: ${msg.attachmentName}]")
                    }
                    if (msg.text.isNotBlank()) {
                        text(msg.text)
                    }
                }
            }

        val userContent = buildUserContent(prompt, attachment)

        val replyText = runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(userContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            buffer.toString().trim()
        }

        if (replyText.isBlank()) {
            throw IllegalStateException("EMPTY_MODEL_RESPONSE")
        }

        return AiChatMessage(
            role = "assistant",
            text = replyText,
        )
    }
}

/**
 * Local persistent storage for saved AI chat sessions and message history (including image thumbnails).
 */
class AiChatStore(context: Context) {
    private val file = File(context.filesDir, "pulsechat_ai_history.json")

    fun loadSessions(): List<AiChatSession> {
        if (!file.exists()) return emptyList()
        return try {
            val raw = file.readText()
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
                val messages = (0 until msgsArr.length()).mapNotNull { mIdx ->
                    val m = msgsArr.optJSONObject(mIdx) ?: return@mapNotNull null
                    AiChatMessage(
                        id = m.optString("id", UUID.randomUUID().toString()),
                        role = m.optString("role", "user"),
                        text = m.optString("text", ""),
                        timestampMs = m.optLong("timestampMs", 0L),
                        attachmentName = m.optString("attachmentName").takeIf { it.isNotBlank() },
                        attachmentMimeType = m.optString("attachmentMimeType").takeIf { it.isNotBlank() },
                        imageBase64 = m.optString("imageBase64").takeIf { it.isNotBlank() },
                    )
                }
                AiChatSession(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    title = obj.optString("title", "AI Chat"),
                    updatedAtMs = obj.optLong("updatedAtMs", 0L),
                    messages = messages,
                )
            }.sortedByDescending { it.updatedAtMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSessions(sessions: List<AiChatSession>) {
        try {
            val arr = JSONArray()
            sessions.take(50).forEach { session ->
                val obj = JSONObject()
                obj.put("id", session.id)
                obj.put("title", session.title)
                obj.put("updatedAtMs", session.updatedAtMs)
                val msgsArr = JSONArray()
                session.messages.takeLast(200).forEach { msg ->
                    val m = JSONObject()
                    m.put("id", msg.id)
                    m.put("role", msg.role)
                    m.put("text", msg.text)
                    m.put("timestampMs", msg.timestampMs)
                    if (!msg.attachmentName.isNullOrBlank()) m.put("attachmentName", msg.attachmentName)
                    if (!msg.attachmentMimeType.isNullOrBlank()) m.put("attachmentMimeType", msg.attachmentMimeType)
                    if (!msg.imageBase64.isNullOrBlank()) m.put("imageBase64", msg.imageBase64)
                    msgsArr.put(m)
                }
                obj.put("messages", msgsArr)
                arr.put(obj)
            }
            file.writeText(arr.toString())
        } catch (_: Exception) {
        }
    }
}
