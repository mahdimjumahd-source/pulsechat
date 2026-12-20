package com.example.ai

import android.content.Context
import com.example.i18n.AppLanguage
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class AiChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: String, // "user" or "assistant"
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val isSample: Boolean = false,
)

data class AiChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val messages: List<AiChatMessage> = emptyList(),
)

/**
 * Abstraction for PulseChat AI Assistant responses.
 * When Firebase AI Logic is enabled, replace [PlaceholderAiRepository] with a
 * Firebase.ai implementation without changing any UI code.
 */
interface AiRepository {
    val isLiveModelConnected: Boolean
    suspend fun sendMessage(
        prompt: String,
        history: List<AiChatMessage>,
        language: AppLanguage,
    ): AiChatMessage
}

/**
 * Placeholder implementation used when Firebase AI Logic is not enabled.
 * Always returns clearly labeled sample responses — never calls REST APIs or uses embedded keys.
 */
class PlaceholderAiRepository : AiRepository {
    override val isLiveModelConnected: Boolean = false

    override suspend fun sendMessage(
        prompt: String,
        history: List<AiChatMessage>,
        language: AppLanguage,
    ): AiChatMessage {
        delay(550)
        val preview = prompt.trim().take(120)
        val reply = when (language) {
            AppLanguage.AR -> "[رد تجريبي — يتطلب تفعيل Firebase AI Logic]\n\n" +
                "لقد استلمت سؤالك: \"$preview\".\n" +
                "عند تفعيل Firebase AI Logic سيجيبك نموذج Gemini بشكل مباشر مع دعم الشرح والكتابة والترجمة باللغات السبع."
            AppLanguage.EN -> "[Sample Reply — Firebase AI Logic Required]\n\n" +
                "I received your prompt: \"$preview\".\n" +
                "Once Firebase AI Logic is enabled, Gemini will answer live across all 7 languages."
            AppLanguage.ZH -> "[示例回复 — 需要启用 Firebase AI Logic]\n\n" +
                "已收到您的提问：“$preview”。\n" +
                "启用 Firebase AI Logic 后，Gemini 将实时为您解答并支持 7 种语言。"
            AppLanguage.ES -> "[Respuesta de ejemplo — Se requiere Firebase AI Logic]\n\n" +
                "Recibí tu pregunta: \"$preview\".\n" +
                "Al activar Firebase AI Logic, Gemini responderá en vivo en los 7 idiomas."
            AppLanguage.RU -> "[Пример ответа — требуется Firebase AI Logic]\n\n" +
                "Ваш запрос получен: «$preview».\n" +
                "После включения Firebase AI Logic модель Gemini будет отвечать в реальном времени на всех 7 языках."
            AppLanguage.FR -> "[Réponse d'exemple — Firebase AI Logic requis]\n\n" +
                "J'ai bien reçu votre message : « $preview ».\n" +
                "Activez Firebase AI Logic pour obtenir des réponses Gemini en direct dans les 7 langues."
            AppLanguage.TR -> "[Örnek Yanıt — Firebase AI Logic Gerekli]\n\n" +
                "Sorunuz alındı: \"$preview\".\n" +
                "Firebase AI Logic etkinleştirildiğinde Gemini 7 dilde canlı yanıt verecektir."
        }
        return AiChatMessage(
            role = "assistant",
            text = reply,
            isSample = true,
        )
    }
}

/**
 * Local persistent storage for saved AI chat sessions and message history.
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
                        isSample = m.optBoolean("isSample", false),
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
                    m.put("isSample", msg.isSample)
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
