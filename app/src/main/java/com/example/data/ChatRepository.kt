package com.example.data

import com.example.util.awaitFirebaseAuthSync
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.random.Random

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    /**
     * Waits via AuthStateListener until FirebaseAuth.currentUser is non-null and ensures
     * a valid ID token is available before sending any Firestore request.
     */
    suspend fun awaitAuthenticatedUserId(expectedUid: String? = null): String {
        val user = awaitFirebaseAuthSync(auth = auth, expectedUid = expectedUid)
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        user.getIdToken(false).await()
        return user.uid
    }

    private fun generateCandidateAccountId(): String {
        val number = Random.nextInt(100_000, 999_999)
        return "PX-$number"
    }

    fun directConversationId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA, uidB).sorted()
        return "dm_${sorted[0]}_${sorted[1]}"
    }

    fun requestDocId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA, uidB).sorted()
        return "${sorted[0]}_${sorted[1]}"
    }

    /** Ensures the signed-in Google user has private profile, public profile, and unique PX-XXXXXX ID. */
    suspend fun ensureUserProfile(
        displayName: String,
        email: String,
        photoUrl: String?,
        languageCode: String,
        themeMode: String,
    ): Result<UserPrivate> = try {
        val uid = awaitAuthenticatedUserId()
        val userRef = db.collection("users").document(uid)
        val profileRef = db.collection("profiles").document(uid)

        val existingUserSnap = userRef.get().await()
        if (existingUserSnap.exists()) {
            val existingUser = existingUserSnap.toObject(
                UserPrivate::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            if (existingUser != null && existingUser.accountId.isNotBlank()) {
                val safeName = existingUser.displayName.ifBlank { displayName.ifBlank { "PulseChat User" } }.take(80)
                val safePhoto = (photoUrl?.takeIf { it.isNotBlank() } ?: existingUser.photoUrl).take(600)
                // Ensure public profile and online presence stay in sync
                val profileSnap = profileRef.get().await()
                if (!profileSnap.exists()) {
                    val createPublic = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "accountId" to existingUser.accountId,
                        "displayName" to safeName,
                        "displayNameLower" to safeName.lowercase(),
                        "online" to true,
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (safePhoto.isNotBlank()) createPublic["photoUrl"] = safePhoto
                    profileRef.set(createPublic).await()
                } else {
                    val updPublic = mutableMapOf<String, Any>(
                        "online" to true,
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                    if (safePhoto.isNotBlank()) updPublic["photoUrl"] = safePhoto
                    profileRef.update(updPublic).await()
                }
                return Result.success(existingUser)
            }
        }

        // Allocate a unique PX-XXXXXX ID not already reserved in /accountIds
        var chosenId = generateCandidateAccountId()
        for (attempt in 0 until 10) {
            val candidate = generateCandidateAccountId()
            val snap = db.collection("accountIds").document(candidate).get().await()
            if (!snap.exists()) {
                chosenId = candidate
                break
            }
        }

        val safeName = displayName.trim().ifBlank { "PulseChat User" }.take(80)
        val safeEmail = email.trim().take(160)
        val safePhoto = photoUrl?.trim()?.take(600).orEmpty()

        val privatePayload = mutableMapOf<String, Any>(
            "userId" to uid,
            "accountId" to chosenId,
            "displayName" to safeName,
            "language" to languageCode,
            "themeMode" to themeMode,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).apply {
            if (safeEmail.isNotBlank()) put("email", safeEmail)
            if (safePhoto.isNotBlank()) put("photoUrl", safePhoto)
        }

        val publicPayload = mutableMapOf<String, Any>(
            "userId" to uid,
            "accountId" to chosenId,
            "displayName" to safeName,
            "displayNameLower" to safeName.lowercase(),
            "online" to true,
            "lastSeen" to FieldValue.serverTimestamp(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).apply {
            if (safePhoto.isNotBlank()) put("photoUrl", safePhoto)
        }

        val idEntryPayload = mutableMapOf<String, Any>(
            "accountId" to chosenId,
            "userId" to uid,
            "displayName" to safeName,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).apply {
            if (safePhoto.isNotBlank()) put("photoUrl", safePhoto)
        }

        val batch = db.batch()
        batch.set(userRef, privatePayload)
        batch.set(profileRef, publicPayload)
        batch.set(db.collection("accountIds").document(chosenId), idEntryPayload)
        batch.commit().await()

        val created = userRef.get().await().toObject(
            UserPrivate::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
        ) ?: UserPrivate(
            id = uid,
            userId = uid,
            accountId = chosenId,
            displayName = safeName,
            email = safeEmail,
            photoUrl = safePhoto,
            language = languageCode,
            themeMode = themeMode,
        )
        Result.success(created)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}")
        Result.failure(e)
    }

    suspend fun setPresence(online: Boolean): Result<Unit> = try {
        val uid = requireUserId()
        val profileRef = db.collection("profiles").document(uid)
        val snap = profileRef.get().await()
        if (snap.exists()) {
            profileRef.update(
                mapOf(
                    "online" to online,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "profiles/${auth.currentUser?.uid}")
        Result.failure(e)
    }

    suspend fun updateDisplayName(newName: String, accountId: String): Result<Unit> = try {
        val uid = requireUserId()
        val clean = newName.trim().take(80)
        require(clean.isNotEmpty()) { "Display name cannot be blank" }
        val batch = db.batch()
        batch.update(
            db.collection("users").document(uid),
            mapOf("displayName" to clean, "updatedAt" to FieldValue.serverTimestamp())
        )
        batch.update(
            db.collection("profiles").document(uid),
            mapOf(
                "displayName" to clean,
                "displayNameLower" to clean.lowercase(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        if (accountId.matches(Regex("^PX-[0-9]{6}$"))) {
            batch.update(
                db.collection("accountIds").document(accountId),
                mapOf("displayName" to clean, "updatedAt" to FieldValue.serverTimestamp())
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
        Result.failure(e)
    }

    suspend fun updatePreferences(languageCode: String?, themeMode: String?): Result<Unit> = try {
        val uid = requireUserId()
        val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        if (languageCode != null) updates["language"] = languageCode
        if (themeMode != null) updates["themeMode"] = themeMode
        db.collection("users").document(uid).update(updates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
        Result.failure(e)
    }

    fun observeUserPrivate(uid: String): Flow<UserPrivate?> = flow {
        awaitAuthenticatedUserId(expectedUid = uid)
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.GET, path, uid); throw error }
        )
    }

    fun observeFriendRequests(uid: String): Flow<List<FriendRequest>> = flow {
        awaitAuthenticatedUserId(expectedUid = uid)
        val path = "friendRequests"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        awaitAuthenticatedUserId(expectedUid = uid)
        val path = "conversations"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt?.toDate()?.time ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    fun observeMessages(conversationId: String, uid: String): Flow<List<ChatMessage>> = flow {
        awaitAuthenticatedUserId(expectedUid = uid)
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    fun observeCalls(uid: String): Flow<List<CallSession>> = flow {
        awaitAuthenticatedUserId(expectedUid = uid)
        val path = "calls"
        emitAll(
            db.collection(path)
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                }
                .catch { error -> logFlowError(error, OperationType.LIST, path, uid); throw error }
        )
    }

    fun observePublicProfile(targetUid: String): Flow<PublicProfile?> = flow {
        awaitAuthenticatedUserId()
        val path = "profiles/$targetUid"
        emitAll(
            db.collection("profiles").document(targetUid)
                .snapshots()
                .map { it.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error -> logFlowError(error, OperationType.GET, path, targetUid); throw error }
        )
    }

    suspend fun searchUsers(query: String): Result<List<PublicProfile>> {
        var currentOp = OperationType.LIST
        var currentPath = "profiles"
        return try {
            awaitAuthenticatedUserId()
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return Result.success(emptyList())

            val upper = trimmed.uppercase()
            val accountIdMatch = Regex("^PX-\\d{6}$").matchEntire(upper)?.value
            if (accountIdMatch != null) {
                currentOp = OperationType.GET
                currentPath = "accountIds/$accountIdMatch"
                val idSnap = db.collection("accountIds").document(accountIdMatch).get().await()
                if (!idSnap.exists()) return Result.success(emptyList())
                val entry = idSnap.toObject(AccountIdEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return Result.success(emptyList())
                if (entry.userId.isBlank()) return Result.success(emptyList())
                currentPath = "profiles/${entry.userId}"
                val profileSnap = db.collection("profiles").document(entry.userId).get().await()
                val profile = profileSnap.toObject(
                    PublicProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: PublicProfile(
                    id = entry.userId,
                    userId = entry.userId,
                    accountId = entry.accountId,
                    displayName = entry.displayName,
                    displayNameLower = entry.displayName.lowercase(),
                    photoUrl = entry.photoUrl,
                )
                return Result.success(listOf(profile))
            }

            val lower = trimmed.lowercase()
            currentOp = OperationType.LIST
            currentPath = "profiles"
            val snap = db.collection("profiles")
                .whereGreaterThanOrEqualTo("displayNameLower", lower)
                .whereLessThanOrEqualTo("displayNameLower", "$lower\uf8ff")
                .limit(15)
                .get()
                .await()
            val results = snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(results)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            Result.failure(e)
        }
    }

    suspend fun sendFriendRequest(me: UserPrivate, target: PublicProfile): Result<Unit> {
        var currentOp = OperationType.GET
        var currentPath = "friendRequests"
        return try {
            val uid = awaitAuthenticatedUserId()
            val targetUid = target.userId.trim()
            require(targetUid.isNotEmpty() && targetUid != uid) { "Cannot add yourself" }
            val accountIdRegex = Regex("^PX-\\d{6}$")
            require(accountIdRegex.matches(me.accountId)) { "Invalid sender account ID: ${me.accountId}" }
            require(accountIdRegex.matches(target.accountId)) { "Invalid target account ID: ${target.accountId}" }

            val docId = requestDocId(uid, targetUid)
            currentPath = "friendRequests/$docId"
            val ref = db.collection("friendRequests").document(docId)

            currentOp = OperationType.GET
            val existing = ref.get().await()
            if (existing.exists()) {
                val status = existing.getString("status")
                if (status == FriendRequest.STATUS_ACCEPTED || status == FriendRequest.STATUS_PENDING) {
                    return Result.success(Unit)
                }
                currentOp = OperationType.DELETE
                ref.delete().await()
            }

            val fromName = me.displayName.trim().ifBlank { "PulseChat User" }.take(80)
            val toName = target.displayName.trim().ifBlank { "PulseChat User" }.take(80)
            val payload = mutableMapOf<String, Any>(
                "fromUid" to uid,
                "toUid" to targetUid,
                "fromAccountId" to me.accountId,
                "fromName" to fromName,
                "toAccountId" to target.accountId,
                "toName" to toName,
                "participantUids" to listOf(uid, targetUid).sorted(),
                "status" to FriendRequest.STATUS_PENDING,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).apply {
                if (me.photoUrl.isNotBlank()) put("fromPhotoUrl", me.photoUrl.take(600))
                if (target.photoUrl.isNotBlank()) put("toPhotoUrl", target.photoUrl.take(600))
            }
            currentOp = OperationType.CREATE
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(requestId: String, accept: Boolean): Result<Unit> = try {
        requireUserId()
        require(requestId.isNotBlank()) { "Invalid friend request ID" }
        db.collection("friendRequests").document(requestId).update(
            mapOf(
                "status" to if (accept) FriendRequest.STATUS_ACCEPTED else FriendRequest.STATUS_REJECTED,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "friendRequests/$requestId")
        Result.failure(e)
    }

    suspend fun openOrCreateDirectConversation(me: UserPrivate, other: PublicProfile): Result<String> {
        var currentOp = OperationType.GET
        var currentPath = "conversations"
        return try {
            val uid = requireUserId()
            val otherUid = other.userId.trim()
            require(otherUid.isNotEmpty() && otherUid != uid) { "Invalid conversation peer" }
            val convId = directConversationId(uid, otherUid)
            currentPath = "conversations/$convId"
            val ref = db.collection("conversations").document(convId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val myName = me.displayName.trim().ifBlank { "PulseChat User" }.take(80)
                val otherName = other.displayName.trim().ifBlank { "PulseChat User" }.take(80)
                val payload = mapOf(
                    "type" to Conversation.TYPE_DIRECT,
                    "memberUids" to listOf(uid, otherUid).sorted(),
                    "adminUids" to listOf(uid, otherUid).sorted(),
                    "memberNames" to mapOf(uid to myName, otherUid to otherName),
                    "memberPhotos" to mapOf(uid to me.photoUrl, otherUid to other.photoUrl),
                    "memberAccountIds" to mapOf(uid to me.accountId, otherUid to other.accountId),
                    "createdBy" to uid,
                    "lastMessageText" to "",
                    "lastMessageType" to ChatMessage.TYPE_TEXT,
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderName" to myName,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to mapOf(uid to 0, otherUid to 0),
                    "typingUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                currentOp = OperationType.CREATE
                ref.set(payload).await()
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, currentOp, currentPath)
            Result.failure(e)
        }
    }

    suspend fun createGroupConversation(
        me: UserPrivate,
        groupTitle: String,
        members: List<PublicProfile>,
    ): Result<String> = try {
        val uid = requireUserId()
        val cleanTitle = groupTitle.trim().take(80)
        require(cleanTitle.isNotEmpty()) { "Group title required" }
        val convId = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val allUids = (listOf(uid) + members.map { it.userId }).distinct().take(50)
        val namesMap = mutableMapOf(uid to me.displayName)
        val photosMap = mutableMapOf(uid to me.photoUrl)
        val idsMap = mutableMapOf(uid to me.accountId)
        val unreadMap = mutableMapOf(uid to 0)
        members.forEach {
            namesMap[it.userId] = it.displayName
            photosMap[it.userId] = it.photoUrl
            idsMap[it.userId] = it.accountId
            unreadMap[it.userId] = 0
        }
        val payload = mapOf(
            "type" to Conversation.TYPE_GROUP,
            "title" to cleanTitle,
            "memberUids" to allUids,
            "adminUids" to listOf(uid),
            "memberNames" to namesMap,
            "memberPhotos" to photosMap,
            "memberAccountIds" to idsMap,
            "createdBy" to uid,
            "lastMessageText" to "",
            "lastMessageType" to ChatMessage.TYPE_SYSTEM,
            "lastMessageSenderId" to uid,
            "lastMessageSenderName" to me.displayName,
            "lastMessageAt" to FieldValue.serverTimestamp(),
            "unreadCounts" to unreadMap,
            "typingUids" to emptyList<String>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        db.collection("conversations").document(convId).set(payload).await()
        Result.success(convId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "conversations")
        Result.failure(e)
    }

    suspend fun addGroupMembers(
        conversation: Conversation,
        newMembers: List<PublicProfile>,
    ): Result<Unit> = try {
        requireUserId()
        val updatedUids = (conversation.memberUids + newMembers.map { it.userId }).distinct().take(50)
        val names = conversation.memberNames.toMutableMap()
        val photos = conversation.memberPhotos.toMutableMap()
        val ids = conversation.memberAccountIds.toMutableMap()
        val unread = conversation.unreadCounts.toMutableMap()
        newMembers.forEach {
            names[it.userId] = it.displayName
            photos[it.userId] = it.photoUrl
            ids[it.userId] = it.accountId
            unread.putIfAbsent(it.userId, 0L)
        }
        db.collection("conversations").document(conversation.id).update(
            mapOf(
                "memberUids" to updatedUids,
                "memberNames" to names,
                "memberPhotos" to photos,
                "memberAccountIds" to ids,
                "unreadCounts" to unread,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
        Result.failure(e)
    }

    suspend fun leaveGroup(conversation: Conversation): Result<Unit> = try {
        val uid = requireUserId()
        val updatedUids = conversation.memberUids.filterNot { it == uid }
        val updatedAdmins = conversation.adminUids.filterNot { it == uid }
        val names = conversation.memberNames.toMutableMap().apply { remove(uid) }
        val photos = conversation.memberPhotos.toMutableMap().apply { remove(uid) }
        val ids = conversation.memberAccountIds.toMutableMap().apply { remove(uid) }
        val unread = conversation.unreadCounts.toMutableMap().apply { remove(uid) }
        val typing = conversation.typingUids.filterNot { it == uid }
        db.collection("conversations").document(conversation.id).update(
            mapOf(
                "memberUids" to updatedUids,
                "adminUids" to updatedAdmins,
                "memberNames" to names,
                "memberPhotos" to photos,
                "memberAccountIds" to ids,
                "unreadCounts" to unread,
                "typingUids" to typing,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
        Result.failure(e)
    }

    suspend fun sendMessage(
        conversation: Conversation,
        me: UserPrivate,
        type: String,
        text: String,
        mediaName: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Long? = null,
        mediaDataBase64: String? = null,
        replyTo: ChatMessage? = null,
        previewLabel: String? = null,
    ): Result<Unit> = try {
        val uid = requireUserId()
        val msgRef = db.collection("conversations").document(conversation.id)
            .collection("messages").document()

        val msgPayload = mutableMapOf<String, Any>(
            "conversationId" to conversation.id,
            "senderId" to uid,
            "senderName" to me.displayName.take(80),
            "senderAccountId" to me.accountId,
            "type" to type,
            "text" to text.take(4000),
            "deliveredToUids" to listOf(uid),
            "readByUids" to listOf(uid),
            "deletedForAll" to false,
            "deletedForUids" to emptyList<String>(),
            "memberUids" to conversation.memberUids,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).apply {
            if (!mediaName.isNullOrBlank()) put("mediaName", mediaName.take(180))
            if (!mediaMimeType.isNullOrBlank()) put("mediaMimeType", mediaMimeType.take(100))
            if (mediaSizeBytes != null && mediaSizeBytes >= 0) put("mediaSizeBytes", mediaSizeBytes)
            if (!mediaDataBase64.isNullOrBlank()) put("mediaDataBase64", mediaDataBase64.take(500_000))
            if (replyTo != null) {
                put("replyToMessageId", replyTo.id.take(128))
                put("replyToSenderName", replyTo.senderName.take(80))
                put("replyToText", replyTo.text.ifBlank { replyTo.mediaName }.take(300))
            }
        }

        val updatedUnread = conversation.unreadCounts.toMutableMap()
        conversation.memberUids.forEach { memberUid ->
            if (memberUid == uid) updatedUnread[memberUid] = 0L
            else updatedUnread[memberUid] = (updatedUnread[memberUid] ?: 0L) + 1L
        }

        val preview = (previewLabel ?: text).take(500)
        val batch = db.batch()
        batch.set(msgRef, msgPayload)
        batch.update(
            db.collection("conversations").document(conversation.id),
            mapOf(
                "lastMessageText" to preview,
                "lastMessageType" to type,
                "lastMessageSenderId" to uid,
                "lastMessageSenderName" to me.displayName.take(80),
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts" to updatedUnread,
                "typingUids" to conversation.typingUids.filterNot { it == uid },
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        )
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "conversations/${conversation.id}/messages")
        Result.failure(e)
    }

    suspend fun markConversationRead(conversation: Conversation, messages: List<ChatMessage>): Result<Unit> = try {
        val uid = requireUserId()
        val unread = conversation.unreadCounts.toMutableMap()
        val convNeedsReset = (unread[uid] ?: 0L) > 0L
        val unreadMsgs = messages.filter { it.senderId != uid && !it.readByUids.contains(uid) }
        if (!convNeedsReset && unreadMsgs.isEmpty()) return Result.success(Unit)

        val batch = db.batch()
        if (convNeedsReset) {
            unread[uid] = 0L
            batch.update(
                db.collection("conversations").document(conversation.id),
                mapOf("unreadCounts" to unread, "updatedAt" to FieldValue.serverTimestamp())
            )
        }
        unreadMsgs.take(20).forEach { msg ->
            val delivered = (msg.deliveredToUids + uid).distinct()
            val read = (msg.readByUids + uid).distinct()
            batch.update(
                db.collection("conversations").document(conversation.id)
                    .collection("messages").document(msg.id),
                mapOf(
                    "deliveredToUids" to delivered,
                    "readByUids" to read,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
        Result.failure(e)
    }

    suspend fun setTyping(conversation: Conversation, isTyping: Boolean): Result<Unit> = try {
        val uid = requireUserId()
        val alreadyTyping = conversation.typingUids.contains(uid)
        if (alreadyTyping == isTyping) return Result.success(Unit)
        val updated = if (isTyping) (conversation.typingUids + uid).distinct()
        else conversation.typingUids.filterNot { it == uid }
        db.collection("conversations").document(conversation.id).update(
            mapOf("typingUids" to updated, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteMessageForMe(conversationId: String, message: ChatMessage): Result<Unit> = try {
        val uid = requireUserId()
        val updated = (message.deletedForUids + uid).distinct()
        db.collection("conversations").document(conversationId)
            .collection("messages").document(message.id)
            .update(
                mapOf(
                    "deletedForUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}")
        Result.failure(e)
    }

    suspend fun deleteMessageForEveryone(conversationId: String, message: ChatMessage): Result<Unit> = try {
        requireUserId()
        db.collection("conversations").document(conversationId)
            .collection("messages").document(message.id)
            .update(
                mapOf(
                    "deletedForAll" to true,
                    "text" to "",
                    "mediaDataBase64" to "",
                    "mediaName" to "",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}")
        Result.failure(e)
    }

    suspend fun editMessage(
        conversation: Conversation,
        message: ChatMessage,
        newText: String,
    ): Result<Unit> = try {
        val uid = requireUserId()
        val clean = newText.trim().take(4000)
        require(clean.isNotEmpty()) { "Message text cannot be empty" }
        val msgRef = db.collection("conversations").document(conversation.id)
            .collection("messages").document(message.id)
        val batch = db.batch()
        batch.update(
            msgRef,
            mapOf(
                "text" to clean,
                "edited" to true,
                "editedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        )
        val isLatestByMe = conversation.lastMessageSenderId == uid &&
            conversation.lastMessageText == message.text
        if (isLatestByMe) {
            batch.update(
                db.collection("conversations").document(conversation.id),
                mapOf(
                    "lastMessageText" to clean.take(500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
        }
        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}/messages/${message.id}")
        Result.failure(e)
    }

    suspend fun startCall(
        conversationId: String,
        me: UserPrivate,
        callee: PublicProfile,
        type: String,
    ): Result<String> = try {
        val uid = requireUserId()
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val payload = mutableMapOf<String, Any>(
            "conversationId" to conversationId,
            "callerId" to uid,
            "callerName" to me.displayName.take(80),
            "callerAccountId" to me.accountId,
            "calleeId" to callee.userId,
            "calleeName" to callee.displayName.take(80),
            "calleeAccountId" to callee.accountId,
            "participantUids" to listOf(uid, callee.userId).sorted(),
            "type" to type,
            "status" to CallSession.STATUS_RINGING,
            "callerCandidates" to emptyList<String>(),
            "calleeCandidates" to emptyList<String>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        ).apply {
            if (me.photoUrl.isNotBlank()) put("callerPhotoUrl", me.photoUrl.take(600))
            if (callee.photoUrl.isNotBlank()) put("calleePhotoUrl", callee.photoUrl.take(600))
        }
        db.collection("calls").document(callId).set(payload).await()
        Result.success(callId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "calls")
        Result.failure(e)
    }

    suspend fun updateCallStatus(callId: String, status: String): Result<Unit> = try {
        requireUserId()
        val updates = mutableMapOf<String, Any>(
            "status" to status,
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (status == CallSession.STATUS_ENDED || status == CallSession.STATUS_DECLINED) {
            updates["screenSharingUid"] = ""
            updates["screenSharingName"] = ""
        }
        db.collection("calls").document(callId).update(updates).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
        Result.failure(e)
    }

    suspend fun updateCallOfferSdp(callId: String, offerSdp: String): Result<Unit> = try {
        requireUserId()
        db.collection("calls").document(callId).update(
            mapOf(
                "offerSdp" to offerSdp.take(16_000),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
        Result.failure(e)
    }

    suspend fun updateCallAnswerSdp(callId: String, answerSdp: String): Result<Unit> = try {
        requireUserId()
        db.collection("calls").document(callId).update(
            mapOf(
                "answerSdp" to answerSdp.take(16_000),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
        Result.failure(e)
    }

    suspend fun appendIceCandidate(
        callId: String,
        isCaller: Boolean,
        candidateJson: String,
    ): Result<Unit> = try {
        requireUserId()
        val field = if (isCaller) "callerCandidates" else "calleeCandidates"
        db.collection("calls").document(callId).update(
            mapOf(
                field to FieldValue.arrayUnion(candidateJson),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
        Result.failure(e)
    }

    suspend fun updateFcmToken(token: String): Result<Unit> = try {
        val uid = requireUserId()
        val clean = token.trim().take(512)
        if (clean.isEmpty()) return Result.success(Unit)
        db.collection("users").document(uid).update(
            mapOf(
                "fcmToken" to clean,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateScreenSharing(
        callId: String,
        sharingUid: String,
        sharingName: String,
    ): Result<Unit> = try {
        requireUserId()
        db.collection("calls").document(callId).update(
            mapOf(
                "screenSharingUid" to sharingUid.take(128),
                "screenSharingName" to sharingName.take(80),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
        Result.failure(e)
    }

    private fun logFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception) ?: return
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
