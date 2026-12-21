package com.example.ui

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAttachment
import com.example.ai.AiChatMessage
import com.example.ai.AiChatSession
import com.example.ai.AiChatStore
import com.example.ai.AiRepository
import com.example.ai.FirebaseAiRepository
import com.example.audio.PulseSoundEngine
import com.example.i18n.AppLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "AiChatViewModel"

sealed interface AiErrorKind {
    data object Timeout : AiErrorKind
    data object Empty : AiErrorKind
    data object ImageTimeout : AiErrorKind
    data object ImageEmpty : AiErrorKind
    data class Connection(val detail: String?) : AiErrorKind
}

data class PendingAiRetry(
    val prompt: String,
    val attachment: AiAttachment?,
    val sessionId: String,
    val isImageGen: Boolean = false,
)

data class AiChatUiState(
    val sessions: List<AiChatSession> = emptyList(),
    val currentSessionId: String? = null,
    val isThinking: Boolean = false,
    val isGeneratingImage: Boolean = false,
    val thinkingSessionId: String? = null,
    val streamingText: String = "",
    val error: AiErrorKind? = null,
    val lastFailed: PendingAiRetry? = null,
    val completedEventCounter: Int = 0,
    val lastCompletedSessionId: String? = null,
) {
    val currentSession: AiChatSession?
        get() = sessions.firstOrNull { it.id == currentSessionId }
}

/**
 * Activity-scoped ViewModel for PulseChat AI Assistant.
 * Keeping Gemini streaming inside [viewModelScope] guarantees that switching to Chats,
 * Friends, Groups, or Profile never cancels an in-flight AI request or drops its reply.
 */
class AiChatViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val store = AiChatStore(application.applicationContext)
    private val repository: AiRepository = FirebaseAiRepository()

    private val _uiState = MutableStateFlow(
        run {
            val loaded = store.loadSessions()
            AiChatUiState(
                sessions = loaded,
                currentSessionId = loaded.firstOrNull()?.id,
            )
        }
    )
    val uiState: StateFlow<AiChatUiState> = _uiState.asStateFlow()

    private fun persistSessions(updated: List<AiChatSession>) {
        store.saveSessions(updated)
    }

    fun startNewChat() {
        PulseSoundEngine.playClick()
        _uiState.update {
            it.copy(
                currentSessionId = null,
                error = null,
                lastFailed = null,
            )
        }
    }

    fun selectSession(sessionId: String) {
        PulseSoundEngine.playOpenChat()
        _uiState.update {
            it.copy(
                currentSessionId = sessionId,
                error = null,
                lastFailed = null,
            )
        }
    }

    fun deleteSession(sessionId: String) {
        PulseSoundEngine.playClick()
        _uiState.update { state ->
            val updated = state.sessions.filterNot { it.id == sessionId }
            persistSessions(updated)
            state.copy(
                sessions = updated,
                currentSessionId = if (state.currentSessionId == sessionId) {
                    updated.firstOrNull()?.id
                } else {
                    state.currentSessionId
                },
            )
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null, lastFailed = null) }
    }

    fun sendPrompt(
        rawText: String,
        language: AppLanguage,
        attachment: AiAttachment? = null,
        isRetry: Boolean = false,
        targetSessionOverride: String? = null,
    ) {
        val text = rawText.trim()
        val state = _uiState.value
        if ((text.isEmpty() && attachment == null) || state.isThinking) return

        PulseSoundEngine.playSendMessage()

        val activeSessionId = targetSessionOverride ?: state.currentSessionId
        val existing = state.sessions.firstOrNull { it.id == activeSessionId }
        val sessionId = existing?.id ?: UUID.randomUUID().toString()
        val fallbackTitle = attachment?.name ?: "AI Chat"
        val sessionTitle = existing?.title?.takeIf { it.isNotBlank() }
            ?: (text.ifBlank { fallbackTitle }).take(42)

        val historyBefore = if (isRetry) {
            existing?.messages.orEmpty().dropLastWhile {
                it.role == "user" && it.text == text
            }
        } else {
            existing?.messages.orEmpty()
        }

        val userMessage = AiChatMessage(
            role = "user",
            text = text,
            attachmentName = attachment?.name,
            attachmentMimeType = attachment?.mimeType,
            imageBase64 = if (attachment?.isImage == true) attachment.base64Data else null,
        )

        val updatedSession = AiChatSession(
            id = sessionId,
            title = sessionTitle,
            updatedAtMs = System.currentTimeMillis(),
            messages = historyBefore + userMessage,
        )

        _uiState.update { curr ->
            val nextSessions = listOf(updatedSession) + curr.sessions.filterNot { it.id == sessionId }
            persistSessions(nextSessions)
            curr.copy(
                sessions = nextSessions,
                currentSessionId = sessionId,
                isThinking = true,
                thinkingSessionId = sessionId,
                streamingText = "",
                error = null,
                lastFailed = null,
            )
        }

        // Launched on viewModelScope so switching tabs NEVER cancels the request.
        viewModelScope.launch {
            try {
                val reply = repository.sendMessage(
                    prompt = text,
                    history = historyBefore,
                    language = language,
                    attachment = attachment,
                    onPartialText = { partial ->
                        _uiState.update { curr ->
                            if (curr.thinkingSessionId == sessionId) {
                                curr.copy(streamingText = partial)
                            } else {
                                curr
                            }
                        }
                    },
                )
                PulseSoundEngine.playReceiveMessage(getApplication())
                _uiState.update { curr ->
                    val latest = curr.sessions.firstOrNull { it.id == sessionId } ?: updatedSession
                    val withReply = latest.copy(
                        updatedAtMs = System.currentTimeMillis(),
                        messages = latest.messages + reply,
                    )
                    val nextSessions = listOf(withReply) + curr.sessions.filterNot { it.id == sessionId }
                    persistSessions(nextSessions)
                    curr.copy(
                        sessions = nextSessions,
                        isThinking = false,
                        thinkingSessionId = null,
                        streamingText = "",
                        completedEventCounter = curr.completedEventCounter + 1,
                        lastCompletedSessionId = sessionId,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini request timed out", e)
                _uiState.update {
                    it.copy(
                        isThinking = false,
                        thinkingSessionId = null,
                        streamingText = "",
                        error = AiErrorKind.Timeout,
                        lastFailed = PendingAiRetry(text, attachment, sessionId),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini request failed", e)
                val kind = if (e.message == "EMPTY_MODEL_RESPONSE") {
                    AiErrorKind.Empty
                } else {
                    AiErrorKind.Connection(e.localizedMessage?.takeIf { it.isNotBlank() })
                }
                _uiState.update {
                    it.copy(
                        isThinking = false,
                        isGeneratingImage = false,
                        thinkingSessionId = null,
                        streamingText = "",
                        error = kind,
                        lastFailed = PendingAiRetry(text, attachment, sessionId, isImageGen = false),
                    )
                }
            }
        }
    }

    fun generateImage(
        rawPrompt: String,
        referenceImage: AiAttachment? = null,
        labelFallback: String = "",
        isRetry: Boolean = false,
        targetSessionOverride: String? = null,
    ) {
        val text = rawPrompt.trim()
        val state = _uiState.value
        if (text.isEmpty() || state.isThinking) return

        PulseSoundEngine.playSendMessage()

        val activeSessionId = targetSessionOverride ?: state.currentSessionId
        val existing = state.sessions.firstOrNull { it.id == activeSessionId }
        val sessionId = existing?.id ?: UUID.randomUUID().toString()
        val sessionTitle = existing?.title?.takeIf { it.isNotBlank() } ?: text.take(42)

        val historyBefore = if (isRetry) {
            existing?.messages.orEmpty().dropLastWhile { it.role == "user" && it.text == text }
        } else {
            existing?.messages.orEmpty()
        }

        val userMessage = AiChatMessage(
            role = "user",
            text = text,
            attachmentName = referenceImage?.name,
            attachmentMimeType = referenceImage?.mimeType,
            imageBase64 = if (referenceImage?.isImage == true) referenceImage.base64Data else null,
        )

        val updatedSession = AiChatSession(
            id = sessionId,
            title = sessionTitle,
            updatedAtMs = System.currentTimeMillis(),
            messages = historyBefore + userMessage,
        )

        _uiState.update { curr ->
            val nextSessions = listOf(updatedSession) + curr.sessions.filterNot { it.id == sessionId }
            persistSessions(nextSessions)
            curr.copy(
                sessions = nextSessions,
                currentSessionId = sessionId,
                isThinking = true,
                isGeneratingImage = true,
                thinkingSessionId = sessionId,
                streamingText = "",
                error = null,
                lastFailed = null,
            )
        }

        viewModelScope.launch {
            try {
                val reply = repository.generateImage(
                    prompt = text,
                    referenceImage = referenceImage,
                    labelFallback = labelFallback,
                )
                PulseSoundEngine.playReceiveMessage(getApplication())
                _uiState.update { curr ->
                    val latest = curr.sessions.firstOrNull { it.id == sessionId } ?: updatedSession
                    val withReply = latest.copy(
                        updatedAtMs = System.currentTimeMillis(),
                        messages = latest.messages + reply,
                    )
                    val nextSessions = listOf(withReply) + curr.sessions.filterNot { it.id == sessionId }
                    persistSessions(nextSessions)
                    curr.copy(
                        sessions = nextSessions,
                        isThinking = false,
                        isGeneratingImage = false,
                        thinkingSessionId = null,
                        streamingText = "",
                        completedEventCounter = curr.completedEventCounter + 1,
                        lastCompletedSessionId = sessionId,
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _uiState.update {
                    it.copy(
                        isThinking = false,
                        isGeneratingImage = false,
                        thinkingSessionId = null,
                        streamingText = "",
                        error = AiErrorKind.ImageTimeout,
                        lastFailed = PendingAiRetry(text, referenceImage, sessionId, isImageGen = true),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                val kind = if (e.message == "EMPTY_IMAGE_RESPONSE") {
                    AiErrorKind.ImageEmpty
                } else {
                    AiErrorKind.Connection(e.localizedMessage?.takeIf { it.isNotBlank() })
                }
                _uiState.update {
                    it.copy(
                        isThinking = false,
                        isGeneratingImage = false,
                        thinkingSessionId = null,
                        streamingText = "",
                        error = kind,
                        lastFailed = PendingAiRetry(text, referenceImage, sessionId, isImageGen = true),
                    )
                }
            }
        }
    }

    fun regenerateLastReply(language: AppLanguage) {
        val state = _uiState.value
        val session = state.currentSession ?: return
        if (state.isThinking) return

        val lastUserIdx = session.messages.indexOfLast { it.role == "user" }
        if (lastUserIdx == -1) return
        val lastUserMsg = session.messages[lastUserIdx]
        val historyBefore = session.messages.take(lastUserIdx)

        val trimmedSession = session.copy(
            messages = historyBefore,
            updatedAtMs = System.currentTimeMillis(),
        )
        _uiState.update { curr ->
            val nextSessions = listOf(trimmedSession) + curr.sessions.filterNot { it.id == session.id }
            persistSessions(nextSessions)
            curr.copy(sessions = nextSessions)
        }

        val rebuiltAttachment = if (!lastUserMsg.imageBase64.isNullOrBlank()) {
            AiAttachment(
                name = lastUserMsg.attachmentName ?: "image.jpg",
                mimeType = lastUserMsg.attachmentMimeType ?: "image/jpeg",
                base64Data = lastUserMsg.imageBase64,
            )
        } else {
            null
        }
        sendPrompt(
            rawText = lastUserMsg.text,
            language = language,
            attachment = rebuiltAttachment,
            isRetry = false,
            targetSessionOverride = session.id,
        )
    }
}
