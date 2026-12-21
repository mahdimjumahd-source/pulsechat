package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEmotions
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.ChatMessage
import com.example.data.Conversation
import com.example.data.PublicProfile
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.ChatWallpaperBackdrop
import com.example.ui.components.UserAvatar
import com.example.ui.components.WallpaperPickerDialog
import com.example.ui.components.formatMessageTime
import com.example.ui.theme.LocalPulseColors
import com.example.util.MediaUtils
import com.example.util.VoiceRecorderHelper
import java.io.ByteArrayOutputStream

private val QUICK_EMOJIS = listOf("😊", "❤️", "👍", "😂", "🙏", "🎉", "🔥", "👌", "😍", "🤝")

@Composable
fun ChatDetailScreen(
    conversation: Conversation,
    currentUserId: String,
    messages: List<ChatMessage>,
    peerProfile: PublicProfile?,
    friends: List<PublicProfile>,
    onBack: () -> Unit,
    onSendText: (String, ChatMessage?) -> Unit,
    onSendMedia: (type: String, label: String, name: String, mime: String, size: Long, b64: String, replyTo: ChatMessage?) -> Unit,
    onMarkRead: (List<ChatMessage>) -> Unit,
    onSetTyping: (Boolean) -> Unit,
    onDeleteForMe: (ChatMessage) -> Unit,
    onDeleteForEveryone: (ChatMessage) -> Unit,
    onEditMessage: (ChatMessage, String) -> Unit = { _, _ -> },
    onStartVoiceCall: (PublicProfile) -> Unit,
    onStartVideoCall: (PublicProfile) -> Unit,
    onAddMembers: (List<PublicProfile>) -> Unit,
    onLeaveGroup: () -> Unit,
    onShowMessage: (String) -> Unit,
    chatWallpaper: String = "preset:emerald_mist",
    isDark: Boolean = false,
    onSelectWallpaper: (String) -> Unit = {},
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    val pulseColors = LocalPulseColors.current
    val context = LocalContext.current

    val isGroup = conversation.type == Conversation.TYPE_GROUP
    val headerTitle = conversationDisplayTitle(conversation, currentUserId)
    val headerPhoto = conversationPeerPhoto(conversation, currentUserId)
    val peerUid = conversationPeerUid(conversation, currentUserId)
    val peerAccountId = conversationPeerAccountId(conversation, currentUserId)

    val peerForCall = remember(peerUid, headerTitle, headerPhoto, peerAccountId, peerProfile) {
        if (peerUid != null) {
            PublicProfile(
                id = peerUid,
                userId = peerUid,
                accountId = peerAccountId.ifBlank { peerProfile?.accountId.orEmpty() },
                displayName = headerTitle,
                displayNameLower = headerTitle.lowercase(),
                photoUrl = headerPhoto.orEmpty(),
                online = peerProfile?.online ?: false,
            )
        } else null
    }

    var messageText by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editingTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var pendingPastedImage by remember { mutableStateOf<Triple<String, Int, String>?>(null) }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showAttachBar by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var inChatQuery by remember { mutableStateOf("") }
    var showGroupMenu by remember { mutableStateOf(false) }
    var showAddMembersDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var actionTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var playingMessageId by remember { mutableStateOf<String?>(null) }

    val voiceHelper = remember(context) { VoiceRecorderHelper(context) }
    DisposableEffect(Unit) {
        onDispose {
            voiceHelper.release()
            onSetTyping(false)
        }
    }

    val visibleMessages = remember(messages, currentUserId, inChatQuery) {
        val base = messages.filterNot { it.deletedForUids.contains(currentUserId) }
        val q = inChatQuery.trim().lowercase()
        if (q.isEmpty()) base
        else base.filter {
            it.text.lowercase().contains(q) ||
                it.mediaName.lowercase().contains(q) ||
                it.senderName.lowercase().contains(q)
        }
    }

    var isTypingSent by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val isImeOpen = WindowInsets.ime.getBottom(density) > 0

    // Throttle Firestore typing updates so we don't write on every keystroke
    LaunchedEffect(messageText) {
        val hasText = messageText.isNotBlank()
        if (!hasText) {
            if (isTypingSent) {
                isTypingSent = false
                onSetTyping(false)
            }
            return@LaunchedEffect
        }
        if (!isTypingSent) {
            isTypingSent = true
            onSetTyping(true)
        }
        kotlinx.coroutines.delay(2200L)
        if (isTypingSent) {
            isTypingSent = false
            onSetTyping(false)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(visibleMessages.size) {
        if (visibleMessages.isNotEmpty()) {
            listState.animateScrollToItem(visibleMessages.lastIndex)
        }
        onMarkRead(messages)
    }
    LaunchedEffect(isImeOpen) {
        if (isImeOpen && visibleMessages.isNotEmpty()) {
            listState.scrollToItem(visibleMessages.lastIndex)
        }
    }

    // Zero-permission Android Photo Picker (Google Play policy compliant!)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                val compressed = MediaUtils.compressImageToBase64(context, uri)
                if (compressed != null) {
                    val name = MediaUtils.resolveDisplayName(context, uri)
                    onSendMedia(
                        ChatMessage.TYPE_IMAGE,
                        strings.imageMessageLabel,
                        name,
                        "image/jpeg",
                        compressed.second.toLong(),
                        compressed.first,
                        replyTarget,
                    )
                    replyTarget = null
                } else {
                    onShowMessage(strings.fileTooLargeNotice)
                }
            }
        },
    )

    // Capture small camera snapshot
    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
        onResult = { bitmap ->
            if (bitmap != null) {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 70, out)
                val bytes = out.toByteArray()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (b64.length <= MediaUtils.MAX_BASE64_LENGTH) {
                    onSendMedia(
                        ChatMessage.TYPE_IMAGE,
                        strings.imageMessageLabel,
                        "photo_${System.currentTimeMillis()}.jpg",
                        "image/jpeg",
                        bytes.size.toLong(),
                        b64,
                        replyTarget,
                    )
                    replyTarget = null
                } else {
                    onShowMessage(strings.fileTooLargeNotice)
                }
            }
        },
    )

    val cameraCapturePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) takePhotoLauncher.launch(null)
            else onShowMessage(strings.cameraPermissionBody)
        },
    )

    // Zero-permission Document Picker (PDF, TXT, docs)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri ->
            if (uri != null) {
                val result = MediaUtils.readSmallFileBase64(context, uri)
                if (result != null) {
                    val name = MediaUtils.resolveDisplayName(context, uri)
                    onSendMedia(
                        ChatMessage.TYPE_FILE,
                        name,
                        name,
                        result.second,
                        result.third,
                        result.first,
                        replyTarget,
                    )
                    replyTarget = null
                } else {
                    onShowMessage(strings.fileTooLargeNotice)
                }
            }
        },
    )

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                isRecording = voiceHelper.startRecording()
            } else {
                onShowMessage(strings.micPermissionBody)
            }
        },
    )

    val typingOthers = conversation.typingUids.any { it != currentUserId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding(),
    ) {
        // Top Header
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding(),
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("chat_back_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.close)
                    }
                    UserAvatar(
                        name = headerTitle,
                        photoUrl = headerPhoto,
                        size = 40.dp,
                        online = if (isGroup) null else (peerProfile?.online ?: false),
                        isGroup = isGroup,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerTitle,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = when {
                                typingOthers -> strings.typingNow
                                isGroup -> strings.membersCount(conversation.memberUids.size)
                                peerProfile?.online == true -> strings.online
                                else -> peerAccountId.ifBlank { strings.offline }
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (typingOthers || (!isGroup && peerProfile?.online == true))
                                MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    if (!isGroup && peerForCall != null) {
                        IconButton(
                            onClick = { onStartVoiceCall(peerForCall) },
                            modifier = Modifier.testTag("chat_voice_call_button"),
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = strings.voiceCall, tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(
                            onClick = { onStartVideoCall(peerForCall) },
                            modifier = Modifier.testTag("chat_video_call_button"),
                        ) {
                            Icon(Icons.Filled.Videocam, contentDescription = strings.videoCall, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    IconButton(
                        onClick = { showWallpaperDialog = true },
                        modifier = Modifier.testTag("chat_wallpaper_button"),
                    ) {
                        Icon(
                            Icons.Filled.Wallpaper,
                            contentDescription = strings.chatWallpaperTitle,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    IconButton(
                        onClick = { showSearchBar = !showSearchBar },
                        modifier = Modifier.testTag("chat_search_toggle"),
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = strings.searchInChatHint)
                    }
                    if (isGroup) {
                        Box {
                            IconButton(onClick = { showGroupMenu = true }) {
                                Icon(Icons.Filled.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(
                                expanded = showGroupMenu,
                                onDismissRequest = { showGroupMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(strings.addMembers) },
                                    leadingIcon = { Icon(Icons.Filled.GroupAdd, contentDescription = null) },
                                    onClick = {
                                        showGroupMenu = false
                                        showAddMembersDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(strings.leaveGroup, color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ExitToApp,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    },
                                    onClick = {
                                        showGroupMenu = false
                                        onLeaveGroup()
                                    },
                                )
                            }
                        }
                    }
                }
                AnimatedVisibility(visible = showSearchBar) {
                    OutlinedTextField(
                        value = inChatQuery,
                        onValueChange = { inChatQuery = it },
                        placeholder = { Text(strings.searchInChatHint) },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = {
                                inChatQuery = ""
                                showSearchBar = false
                            }) {
                                Icon(Icons.Filled.Close, contentDescription = strings.close)
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Messages list with customizable wallpaper backdrop
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            ChatWallpaperBackdrop(wallpaper = chatWallpaper, isDark = isDark)

            if (visibleMessages.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    ) {
                        Text(
                            text = if (inChatQuery.isNotBlank()) strings.emptySearchResults else strings.noMessagesYet,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                items(visibleMessages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == currentUserId
                    val isRead = msg.readByUids.any { it != currentUserId }
                    val isDelivered = msg.deliveredToUids.any { it != currentUserId } || isRead
                    MessageBubble(
                        message = msg,
                        isMine = isMine,
                        showSenderName = isGroup && !isMine,
                        isDelivered = isDelivered,
                        isRead = isRead,
                        languageCode = lang.code,
                        isPlaying = playingMessageId == msg.id,
                        onToggleVoicePlay = {
                            if (playingMessageId == msg.id) {
                                voiceHelper.stopPlayback()
                                playingMessageId = null
                            } else {
                                playingMessageId = msg.id
                                voiceHelper.playBase64Audio(msg.mediaDataBase64, msg.id) {
                                    playingMessageId = null
                                }
                            }
                        },
                        onLongPress = { actionTargetMessage = msg },
                        readTickColor = pulseColors.readTick,
                        outgoingBg = pulseColors.outgoingBubble,
                        outgoingFg = pulseColors.onOutgoingBubble,
                        incomingBg = pulseColors.incomingBubble,
                        incomingFg = pulseColors.onIncomingBubble,
                    )
                }
            }
            }
        }

        // Editing preview bar
        AnimatedVisibility(visible = editingTarget != null) {
            editingTarget?.let { target ->
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editing_message_bar"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = strings.editMessage,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.editingMessage,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = target.text.ifBlank { target.mediaName },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = {
                                editingTarget = null
                                messageText = ""
                            },
                            modifier = Modifier.testTag("cancel_edit_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                        }
                    }
                }
            }
        }

        // Pending pasted image preview bar
        AnimatedVisibility(visible = pendingPastedImage != null) {
            pendingPastedImage?.let { (b64, _, name) ->
                val previewBmp = remember(b64) { MediaUtils.decodeBase64ToBitmap(b64)?.asImageBitmap() }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pasted_image_preview"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (previewBmp != null) {
                            Image(
                                bitmap = previewBmp,
                                contentDescription = name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.imagePasted,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { pendingPastedImage = null },
                            modifier = Modifier.testTag("discard_pasted_image_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                        }
                    }
                }
            }
        }

        // Reply preview bar
        AnimatedVisibility(visible = replyTarget != null && editingTarget == null) {
            replyTarget?.let { target ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Reply,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.replyingTo}: ${target.senderName}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = target.text.ifBlank { target.mediaName },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(onClick = { replyTarget = null }) {
                            Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                        }
                    }
                }
            }
        }

        // Emoji bar
        AnimatedVisibility(visible = showEmojiBar) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(QUICK_EMOJIS) { emoji ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    messageText += emoji
                                    onSetTyping(true)
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = emoji, style = MaterialTheme.typography.titleLarge)
                        }
                    }
                }
            }
        }

        // Attachment picker bar
        AnimatedVisibility(visible = showAttachBar) {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    AttachChip(
                        icon = { Icon(Icons.Filled.Image, contentDescription = strings.attachImage) },
                        label = strings.imageMessageLabel,
                        onClick = {
                            showAttachBar = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    )
                    AttachChip(
                        icon = { Icon(Icons.Filled.CameraAlt, contentDescription = strings.attachImage) },
                        label = strings.cameraOn,
                        onClick = {
                            showAttachBar = false
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) takePhotoLauncher.launch(null)
                            else cameraCapturePermLauncher.launch(Manifest.permission.CAMERA)
                        },
                    )
                    AttachChip(
                        icon = { Icon(Icons.Filled.ContentPaste, contentDescription = strings.pasteImage) },
                        label = strings.pasteImage,
                        onClick = {
                            showAttachBar = false
                            val pasted = MediaUtils.readClipboardImageBase64(context)
                            if (pasted != null) {
                                editingTarget = null
                                pendingPastedImage = pasted
                                onShowMessage(strings.imagePasted)
                            } else {
                                onShowMessage(strings.noImageInClipboard)
                            }
                        },
                    )
                    AttachChip(
                        icon = { Icon(Icons.AutoMirrored.Filled.InsertDriveFile, contentDescription = strings.attachFile) },
                        label = strings.fileMessageLabel,
                        onClick = {
                            showAttachBar = false
                            filePickerLauncher.launch(arrayOf("application/pdf", "text/plain", "application/*"))
                        },
                    )
                }
            }
        }

        // Composer bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime)),
        ) {
            if (isRecording) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.recordingVoice,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            voiceHelper.cancelRecording()
                            isRecording = false
                        }
                    ) { Text(strings.cancel) }
                    Button(
                        onClick = {
                            val recorded = voiceHelper.stopRecording()
                            isRecording = false
                            if (recorded != null) {
                                onSendMedia(
                                    ChatMessage.TYPE_VOICE,
                                    strings.voiceMessageLabel,
                                    "voice_${System.currentTimeMillis()}.m4a",
                                    "audio/mp4",
                                    recorded.second,
                                    recorded.first,
                                    replyTarget,
                                )
                                replyTarget = null
                            } else {
                                onShowMessage(strings.fileTooLargeNotice)
                            }
                        },
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.send)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            showEmojiBar = !showEmojiBar
                            if (showEmojiBar) showAttachBar = false
                        },
                        modifier = Modifier.testTag("chat_emoji_button"),
                    ) {
                        Icon(
                            Icons.Filled.EmojiEmotions,
                            contentDescription = "Emoji",
                            tint = if (showEmojiBar) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            showAttachBar = !showAttachBar
                            if (showAttachBar) showEmojiBar = false
                        },
                        modifier = Modifier.testTag("chat_attach_button"),
                    ) {
                        Icon(
                            Icons.Filled.AttachFile,
                            contentDescription = strings.attachFile,
                            tint = if (showAttachBar) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedTextField(
                        value = messageText,
                        onValueChange = {
                            messageText = it
                        },
                        placeholder = {
                            Text(
                                text = when {
                                    editingTarget != null -> strings.editingMessage
                                    pendingPastedImage != null -> strings.addCaptionHint
                                    else -> strings.typeMessageHint
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        maxLines = 4,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("message_input"),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    if (messageText.isNotBlank() || pendingPastedImage != null) {
                        IconButton(
                            onClick = {
                                val currentEdit = editingTarget
                                val pasted = pendingPastedImage
                                when {
                                    currentEdit != null -> {
                                        val clean = messageText.trim()
                                        if (clean.isNotEmpty()) {
                                            onEditMessage(currentEdit, clean)
                                            editingTarget = null
                                            messageText = ""
                                            onSetTyping(false)
                                        }
                                    }
                                    pasted != null -> {
                                        val caption = messageText.trim().ifBlank { strings.imageMessageLabel }
                                        onSendMedia(
                                            ChatMessage.TYPE_IMAGE,
                                            caption,
                                            pasted.third,
                                            "image/jpeg",
                                            pasted.second.toLong(),
                                            pasted.first,
                                            replyTarget,
                                        )
                                        pendingPastedImage = null
                                        messageText = ""
                                        replyTarget = null
                                        onSetTyping(false)
                                    }
                                    else -> {
                                        val toSend = messageText
                                        messageText = ""
                                        onSetTyping(false)
                                        onSendText(toSend, replyTarget)
                                        replyTarget = null
                                    }
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("send_message_button"),
                        ) {
                            Icon(
                                imageVector = if (editingTarget != null) Icons.Filled.Check else Icons.AutoMirrored.Filled.Send,
                                contentDescription = if (editingTarget != null) strings.save else strings.send,
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) isRecording = voiceHelper.startRecording()
                                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .testTag("record_voice_button"),
                        ) {
                            Icon(
                                Icons.Filled.Mic,
                                contentDescription = strings.recordVoice,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }

    // Message actions dialog (Reply / Delete for me / Delete for everyone)
    actionTargetMessage?.let { msg ->
        val isMine = msg.senderId == currentUserId
        AlertDialog(
            onDismissRequest = { actionTargetMessage = null },
            title = { Text(msg.senderName) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            editingTarget = null
                            replyTarget = msg
                            actionTargetMessage = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.reply)
                    }
                    if (isMine && !msg.deletedForAll && msg.type in listOf(
                            ChatMessage.TYPE_TEXT,
                            ChatMessage.TYPE_IMAGE,
                            ChatMessage.TYPE_FILE,
                        )
                    ) {
                        TextButton(
                            onClick = {
                                pendingPastedImage = null
                                replyTarget = null
                                editingTarget = msg
                                messageText = msg.text
                                actionTargetMessage = null
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_message_action"),
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.editMessage)
                        }
                    }
                    TextButton(
                        onClick = {
                            onDeleteForMe(msg)
                            actionTargetMessage = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.deleteForMe)
                    }
                    if (isMine && !msg.deletedForAll) {
                        TextButton(
                            onClick = {
                                onDeleteForEveryone(msg)
                                actionTargetMessage = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.deleteForEveryone, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionTargetMessage = null }) { Text(strings.close) }
            },
        )
    }

    // Add members dialog (group)
    if (showAddMembersDialog) {
        val available = friends.filter { f -> !conversation.memberUids.contains(f.userId) }
        val picked = remember { mutableStateListOf<PublicProfile>() }
        AlertDialog(
            onDismissRequest = { showAddMembersDialog = false },
            title = { Text(strings.addMembers) },
            text = {
                Column {
                    if (available.isEmpty()) {
                        Text(strings.noFriendsToAdd)
                    } else {
                        available.forEach { friend ->
                            val checked = picked.any { it.userId == friend.userId }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (checked) picked.removeAll { it.userId == friend.userId }
                                        else picked.add(friend)
                                    },
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        if (isChecked) {
                                            if (picked.none { it.userId == friend.userId }) picked.add(friend)
                                        } else picked.removeAll { it.userId == friend.userId }
                                    },
                                )
                                Text(friend.displayName)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (picked.isNotEmpty()) onAddMembers(picked.toList())
                        showAddMembersDialog = false
                    },
                    enabled = picked.isNotEmpty(),
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showAddMembersDialog = false }) { Text(strings.cancel) }
            },
        )
    }

    if (showWallpaperDialog) {
        WallpaperPickerDialog(
            currentWallpaper = chatWallpaper,
            isDark = isDark,
            onSelectWallpaper = onSelectWallpaper,
            onDismiss = { showWallpaperDialog = false },
        )
    }
}

@Composable
private fun AttachChip(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    showSenderName: Boolean,
    isDelivered: Boolean,
    isRead: Boolean,
    languageCode: String,
    isPlaying: Boolean,
    onToggleVoicePlay: () -> Unit,
    onLongPress: () -> Unit,
    readTickColor: androidx.compose.ui.graphics.Color,
    outgoingBg: androidx.compose.ui.graphics.Color,
    outgoingFg: androidx.compose.ui.graphics.Color,
    incomingBg: androidx.compose.ui.graphics.Color,
    incomingFg: androidx.compose.ui.graphics.Color,
) {
    val strings = LocalAppStrings.current
    val bgColor = if (isMine) outgoingBg else incomingBg
    val fgColor = if (isMine) outgoingFg else incomingFg

    val imageBitmap = remember(message.mediaDataBase64, message.type) {
        if (message.type == ChatMessage.TYPE_IMAGE && message.mediaDataBase64.isNotBlank()) {
            MediaUtils.decodeBase64ToBitmap(message.mediaDataBase64)?.asImageBitmap()
        } else null
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = bgColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMine) 18.dp else 4.dp,
                bottomEnd = if (isMine) 4.dp else 18.dp,
            ),
            tonalElevation = if (isMine) 0.dp else 1.dp,
            modifier = Modifier
                .widthIn(max = 290.dp)
                .pointerInput(message.id) {
                    detectTapGestures(onLongPress = { onLongPress() })
                },
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (showSenderName) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }
                if (message.replyToMessageId.isNotBlank() && !message.deletedForAll) {
                    Surface(
                        color = fgColor.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                            Text(
                                text = message.replyToSenderName,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = message.replyToText,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                when {
                    message.deletedForAll -> Text(
                        text = strings.messageDeletedAll,
                        style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                        color = fgColor.copy(alpha = 0.6f),
                    )
                    message.type == ChatMessage.TYPE_IMAGE && imageBitmap != null -> {
                        Column {
                            Image(
                                bitmap = imageBitmap,
                                contentDescription = message.mediaName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                            if (message.text.isNotBlank() && message.text != strings.imageMessageLabel) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = message.text,
                                    color = fgColor,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                    message.type == ChatMessage.TYPE_VOICE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable(onClick = onToggleVoicePlay),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                                contentDescription = strings.voiceMessageLabel,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.GraphicEq,
                                contentDescription = null,
                                tint = fgColor.copy(alpha = 0.7f),
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.voiceMessageLabel, color = fgColor, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    message.type == ChatMessage.TYPE_FILE -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.AutoMirrored.Filled.InsertDriveFile,
                                contentDescription = strings.fileMessageLabel,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = message.mediaName.ifBlank { message.text },
                                color = fgColor,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    else -> Text(
                        text = message.text,
                        color = fgColor,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (message.edited && !message.deletedForAll) {
                        Text(
                            text = "${strings.editedLabel} • ",
                            style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                            color = fgColor.copy(alpha = 0.62f),
                        )
                    }
                    Text(
                        text = formatMessageTime(message.createdAt, languageCode),
                        style = MaterialTheme.typography.labelSmall,
                        color = fgColor.copy(alpha = 0.62f),
                    )
                    if (isMine && !message.deletedForAll) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = if (isDelivered) Icons.Filled.DoneAll else Icons.Filled.Done,
                            contentDescription = null,
                            tint = if (isRead) readTickColor else fgColor.copy(alpha = 0.55f),
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }
        }
    }
}
