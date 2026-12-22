package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CallSession
import com.example.data.ChatMessage
import com.example.data.ChatRepository
import com.example.data.Conversation
import com.example.data.FriendRequest
import com.example.data.PublicProfile
import com.example.data.UiState
import com.example.data.UserPrivate
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PulseChatViewModel(
    private val repository: ChatRepository,
    val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String,
    initialPhotoUrl: String?,
    initialLanguageCode: String,
    initialThemeMode: String,
) : ViewModel() {

    private val _selectedConversationId = MutableStateFlow<String?>(null)
    val selectedConversationId: StateFlow<String?> = _selectedConversationId.asStateFlow()

    private val _activeCallId = MutableStateFlow<String?>(null)
    val activeCallId: StateFlow<String?> = _activeCallId.asStateFlow()

    private val _searchResults = MutableStateFlow<List<PublicProfile>>(emptyList())
    val searchResults: StateFlow<List<PublicProfile>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchPerformed = MutableStateFlow(false)
    val searchPerformed: StateFlow<Boolean> = _searchPerformed.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _profileReady = MutableStateFlow(false)
    val profileReady: StateFlow<Boolean> = _profileReady.asStateFlow()

    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    private val _isAuthSynced = MutableStateFlow(auth.currentUser?.uid == currentUserId)
    val isAuthSynced: StateFlow<Boolean> = _isAuthSynced.asStateFlow()

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        _isAuthSynced.value = firebaseAuth.currentUser?.uid == currentUserId
    }

    init {
        auth.addAuthStateListener(authStateListener)
        viewModelScope.launch {
            try {
                repository.awaitAuthenticatedUserId(expectedUid = currentUserId)
                _isAuthSynced.value = true
                val result = repository.ensureUserProfile(
                    displayName = initialDisplayName,
                    email = initialEmail,
                    photoUrl = initialPhotoUrl,
                    languageCode = initialLanguageCode,
                    themeMode = initialThemeMode,
                )
                result.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage
                }
            } catch (err: Exception) {
                if (err is CancellationException) throw err
                _feedbackMessage.value = err.localizedMessage
            } finally {
                _profileReady.value = true
            }
        }
    }

    override fun onCleared() {
        auth.removeAuthStateListener(authStateListener)
        super.onCleared()
    }

    val currentUserProfile: StateFlow<UiState<UserPrivate?>> =
        repository.observeUserPrivate(currentUserId)
            .map<UserPrivate?, UiState<UserPrivate?>> { UiState.Success(it) }
            .catch { error -> emitOrRethrow(error, "profile") { emit(UiState.Error(it)) } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val friendRequests: StateFlow<UiState<List<FriendRequest>>> =
        repository.observeFriendRequests(currentUserId)
            .map<List<FriendRequest>, UiState<List<FriendRequest>>> { UiState.Success(it) }
            .catch { error -> emitOrRethrow(error, "friendRequests") { emit(UiState.Error(it)) } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val conversations: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
            .catch { error -> emitOrRethrow(error, "conversations") { emit(UiState.Error(it)) } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val calls: StateFlow<UiState<List<CallSession>>> =
        repository.observeCalls(currentUserId)
            .map<List<CallSession>, UiState<List<CallSession>>> { UiState.Success(it) }
            .catch { error -> emitOrRethrow(error, "calls") { emit(UiState.Error(it)) } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val activeMessages: StateFlow<UiState<List<ChatMessage>>> =
        _selectedConversationId.flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf<UiState<List<ChatMessage>>>(UiState.Success(emptyList()))
            } else {
                repository.observeMessages(convId, currentUserId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error -> emitOrRethrow(error, "messages") { emit(UiState.Error(it)) } }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Success(emptyList()),
        )

    private val _observedPeerProfile = MutableStateFlow<PublicProfile?>(null)
    val observedPeerProfile: StateFlow<PublicProfile?> = _observedPeerProfile.asStateFlow()

    val currentUserValue: UserPrivate?
        get() = (currentUserProfile.value as? UiState.Success)?.data

    fun acceptedFriendsFrom(requests: List<FriendRequest>): List<PublicProfile> {
        return requests.filter { it.status == FriendRequest.STATUS_ACCEPTED }.map { req ->
            if (req.fromUid == currentUserId) {
                PublicProfile(
                    id = req.toUid,
                    userId = req.toUid,
                    accountId = req.toAccountId,
                    displayName = req.toName,
                    displayNameLower = req.toName.lowercase(),
                    photoUrl = req.toPhotoUrl,
                )
            } else {
                PublicProfile(
                    id = req.fromUid,
                    userId = req.fromUid,
                    accountId = req.fromAccountId,
                    displayName = req.fromName,
                    displayNameLower = req.fromName.lowercase(),
                    photoUrl = req.fromPhotoUrl,
                )
            }
        }.distinctBy { it.userId }
    }

    fun selectConversation(convId: String?) {
        _selectedConversationId.value = convId
    }

    fun observePeer(peerUid: String?) {
        if (peerUid.isNullOrBlank()) {
            _observedPeerProfile.value = null
            return
        }
        viewModelScope.launch {
            repository.observePublicProfile(peerUid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                }
                .collect { _observedPeerProfile.value = it }
        }
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun postFeedback(message: String) {
        _feedbackMessage.value = message
    }

    fun setPresence(online: Boolean) {
        viewModelScope.launch {
            repository.setPresence(online)
        }
    }

    suspend fun prepareSignOut() {
        repository.setPresence(false)
    }

    fun updateLanguagePreference(code: String) {
        viewModelScope.launch {
            repository.updatePreferences(languageCode = code, themeMode = null)
        }
    }

    fun updateThemePreference(mode: String) {
        viewModelScope.launch {
            repository.updatePreferences(languageCode = null, themeMode = mode)
        }
    }

    fun updateDisplayName(newName: String) {
        val accountId = currentUserValue?.accountId.orEmpty()
        viewModelScope.launch {
            repository.updateDisplayName(newName, accountId)
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun searchUsers(query: String) {
        viewModelScope.launch {
            _isSearching.value = true
            _searchPerformed.value = true
            try {
                // Ensure FirebaseAuth state listener has confirmed the signed-in user before searching
                repository.awaitAuthenticatedUserId(expectedUid = currentUserId)
                _isAuthSynced.value = true
                repository.searchUsers(query)
                    .onSuccess { list -> _searchResults.value = list }
                    .onFailure { err ->
                        _searchResults.value = emptyList()
                        _feedbackMessage.value = err.localizedMessage
                    }
            } catch (err: Exception) {
                if (err is CancellationException) throw err
                _searchResults.value = emptyList()
                _feedbackMessage.value = err.localizedMessage
            } finally {
                _isSearching.value = false
            }
        }
    }

    fun clearSearch() {
        _searchResults.value = emptyList()
        _searchPerformed.value = false
    }

    fun sendFriendRequest(target: PublicProfile, onDone: (Boolean) -> Unit = {}) {
        val me = currentUserValue ?: return
        viewModelScope.launch {
            repository.sendFriendRequest(me, target)
                .onSuccess { onDone(true) }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage
                    onDone(false)
                }
        }
    }

    fun respondToRequest(requestId: String, accept: Boolean) {
        viewModelScope.launch {
            repository.respondToFriendRequest(requestId, accept)
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun openDirectChat(friend: PublicProfile, onOpened: (String) -> Unit) {
        val me = currentUserValue ?: return
        viewModelScope.launch {
            repository.openOrCreateDirectConversation(me, friend)
                .onSuccess { convId ->
                    _selectedConversationId.value = convId
                    onOpened(convId)
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun createGroup(title: String, members: List<PublicProfile>, onCreated: (String) -> Unit) {
        val me = currentUserValue ?: return
        viewModelScope.launch {
            repository.createGroupConversation(me, title, members)
                .onSuccess { convId ->
                    _selectedConversationId.value = convId
                    onCreated(convId)
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun addMembersToGroup(conversation: Conversation, newMembers: List<PublicProfile>) {
        viewModelScope.launch {
            repository.addGroupMembers(conversation, newMembers)
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun leaveGroup(conversation: Conversation, onLeft: () -> Unit) {
        viewModelScope.launch {
            repository.leaveGroup(conversation)
                .onSuccess {
                    _selectedConversationId.value = null
                    onLeft()
                }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun sendTextMessage(conversation: Conversation, text: String, replyTo: ChatMessage?) {
        val me = currentUserValue ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.sendMessage(
                conversation = conversation,
                me = me,
                type = ChatMessage.TYPE_TEXT,
                text = clean,
                replyTo = replyTo,
            ).onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun sendMediaMessage(
        conversation: Conversation,
        type: String,
        label: String,
        mediaName: String,
        mediaMimeType: String,
        mediaSizeBytes: Long,
        mediaDataBase64: String,
        replyTo: ChatMessage?,
    ) {
        val me = currentUserValue ?: return
        viewModelScope.launch {
            repository.sendMessage(
                conversation = conversation,
                me = me,
                type = type,
                text = label,
                mediaName = mediaName,
                mediaMimeType = mediaMimeType,
                mediaSizeBytes = mediaSizeBytes,
                mediaDataBase64 = mediaDataBase64,
                replyTo = replyTo,
                previewLabel = label,
            ).onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun markRead(conversation: Conversation, messages: List<ChatMessage>) {
        viewModelScope.launch {
            repository.markConversationRead(conversation, messages)
        }
    }

    fun setTyping(conversation: Conversation, isTyping: Boolean) {
        viewModelScope.launch {
            repository.setTyping(conversation, isTyping)
        }
    }

    fun deleteMessageForMe(conversationId: String, message: ChatMessage) {
        viewModelScope.launch {
            repository.deleteMessageForMe(conversationId, message)
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun deleteMessageForEveryone(conversationId: String, message: ChatMessage) {
        viewModelScope.launch {
            repository.deleteMessageForEveryone(conversationId, message)
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun editMessage(
        conversation: Conversation,
        message: ChatMessage,
        newText: String,
        onDone: (Boolean) -> Unit = {},
    ) {
        val clean = newText.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.editMessage(conversation, message, clean)
                .onSuccess { onDone(true) }
                .onFailure {
                    _feedbackMessage.value = it.localizedMessage
                    onDone(false)
                }
        }
    }

    fun initiateCall(conversationId: String, callee: PublicProfile, type: String) {
        val me = currentUserValue ?: return
        viewModelScope.launch {
            repository.startCall(conversationId, me, callee, type)
                .onSuccess { callId -> _activeCallId.value = callId }
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun acceptCall(callId: String) {
        _activeCallId.value = callId
        viewModelScope.launch {
            repository.updateCallStatus(callId, CallSession.STATUS_ACCEPTED)
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun declineCall(callId: String) {
        if (_activeCallId.value == callId) _activeCallId.value = null
        viewModelScope.launch {
            repository.updateCallStatus(callId, CallSession.STATUS_DECLINED)
                .onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun endCall(callId: String) {
        _activeCallId.value = null
        viewModelScope.launch {
            repository.updateCallStatus(callId, CallSession.STATUS_ENDED)
        }
    }

    fun setCallScreenSharing(callId: String, isSharing: Boolean) {
        val name = currentUserValue?.displayName.orEmpty().ifBlank { "PulseChat" }
        viewModelScope.launch {
            repository.updateScreenSharing(
                callId = callId,
                sharingUid = if (isSharing) currentUserId else "",
                sharingName = if (isSharing) name else "",
            ).onFailure { _feedbackMessage.value = it.localizedMessage }
        }
    }

    fun updateCallOfferSdp(callId: String, offerSdp: String) {
        viewModelScope.launch {
            repository.updateCallOfferSdp(callId, offerSdp)
        }
    }

    fun updateCallAnswerSdp(callId: String, answerSdp: String) {
        viewModelScope.launch {
            repository.updateCallAnswerSdp(callId, answerSdp)
        }
    }

    fun appendIceCandidate(callId: String, isCaller: Boolean, candidateJson: String) {
        viewModelScope.launch {
            repository.appendIceCandidate(callId, isCaller, candidateJson)
        }
    }

    fun syncFcmToken(token: String) {
        viewModelScope.launch {
            repository.updateFcmToken(token)
        }
    }

    private suspend inline fun emitOrRethrow(
        error: Throwable,
        tag: String,
        emitError: (String) -> Unit,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing $tag", rootError)
        emitError(rootError.localizedMessage ?: "Failed to load $tag")
    }

    private companion object {
        const val TAG = "PulseChatVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
