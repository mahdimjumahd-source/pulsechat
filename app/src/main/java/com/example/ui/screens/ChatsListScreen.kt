package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Conversation
import com.example.data.PublicProfile
import com.example.i18n.LocalAppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar
import com.example.ui.components.formatMessageTime
import com.example.ui.theme.LocalPulseColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsListScreen(
    currentUserId: String,
    conversations: List<Conversation>,
    friends: List<PublicProfile>,
    onOpenConversation: (Conversation) -> Unit,
    onStartDirectChat: (PublicProfile) -> Unit,
    onNavigateToFriends: () -> Unit,
    onOpenQrScanner: () -> Unit,
    pendingRequestsCount: Int = 0,
    onOpenFriendRequests: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    val lang = LocalAppLanguage.current
    val pulse = LocalPulseColors.current
    var searchQuery by remember { mutableStateOf("") }
    var showNewChatSheet by remember { mutableStateOf(false) }

    val filtered = remember(conversations, searchQuery, currentUserId) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) conversations
        else conversations.filter { conv ->
            val display = conversationDisplayTitle(conv, currentUserId).lowercase()
            val peerId = conversationPeerAccountId(conv, currentUserId).lowercase()
            display.contains(q) || peerId.contains(q) || conv.lastMessageText.lowercase().contains(q)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Futuristic Glass Search Pill
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(strings.searchChatsHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = {
                    Icon(
                        Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = strings.close)
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = pulse.glassSurface,
                    unfocusedContainerColor = pulse.glassSurface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = pulse.glassBorder,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("search_chats_input"),
            )

            // Quick-access glowing Friend Requests banner pill when requests are waiting
            if (pendingRequestsCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = pulse.glassSurface,
                    border = BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(listOf(pulse.auroraStart, pulse.auroraEnd)),
                    ),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenFriendRequests)
                        .testTag("chats_pending_requests_banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(pulse.auroraStart, pulse.auroraEnd))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.GroupAdd,
                                contentDescription = null,
                                tint = if (pulse.isDark) Color(0xFF022624) else Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = strings.friendRequestsQueueTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFFDC2626))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = pendingRequestsCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 64.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (searchQuery.isNotBlank()) {
                        Text(
                            text = strings.emptySearchResults,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        EmptyStateCard(
                            icon = {
                                Icon(
                                    imageVector = Icons.Filled.ChatBubbleOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp),
                                )
                            },
                            title = strings.noChatsTitle,
                            subtitle = strings.noChatsSubtitle,
                            actions = {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = onNavigateToFriends,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("empty_add_friend_button"),
                                    ) {
                                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.addFriendCta)
                                    }
                                    OutlinedButton(
                                        onClick = onOpenQrScanner,
                                        shape = CircleShape,
                                        border = BorderStroke(1.dp, pulse.glassBorder),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("empty_scan_qr_button"),
                                    ) {
                                        Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.scanQrCta)
                                    }
                                }
                            },
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filtered, key = { it.id }) { conv ->
                        ConversationRowCard(
                            conversation = conv,
                            currentUserId = currentUserId,
                            languageCode = lang.code,
                            onClick = { onOpenConversation(conv) },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }

        FloatingActionButton(
            onClick = { showNewChatSheet = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = CircleShape,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("new_chat_fab"),
        ) {
            Icon(Icons.Filled.AddComment, contentDescription = strings.newChat)
        }
    }

    if (showNewChatSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showNewChatSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Text(
                    text = strings.newChat,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.padding(bottom = 12.dp),
                )
                if (friends.isEmpty()) {
                    Text(
                        text = strings.friendsEmptySubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                    Button(
                        onClick = {
                            showNewChatSheet = false
                            onNavigateToFriends()
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .padding(bottom = 24.dp),
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.addFriendCta)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 28.dp),
                    ) {
                        items(friends, key = { it.userId }) { friend ->
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = pulse.glassSurface,
                                border = BorderStroke(1.dp, pulse.glassBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showNewChatSheet = false
                                        onStartDirectChat(friend)
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    UserAvatar(name = friend.displayName, photoUrl = friend.photoUrl, size = 44.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(friend.displayName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        Text(
                                            friend.accountId,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                                    ) {
                                        Text(
                                            strings.chatNow,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRowCard(
    conversation: Conversation,
    currentUserId: String,
    languageCode: String,
    onClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val pulse = LocalPulseColors.current
    val title = conversationDisplayTitle(conversation, currentUserId)
    val peerPhoto = conversationPeerPhoto(conversation, currentUserId)
    val peerId = conversationPeerAccountId(conversation, currentUserId)
    val isGroup = conversation.type == Conversation.TYPE_GROUP
    val unread = (conversation.unreadCounts[currentUserId] ?: 0L).toInt()
    val typingOthers = conversation.typingUids.any { it != currentUserId }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = pulse.glassSurface,
        border = BorderStroke(
            width = if (unread > 0) 1.2.dp else 1.dp,
            color = if (unread > 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else pulse.glassBorder,
        ),
        shadowElevation = if (unread > 0) 5.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .testTag("conversation_item_${conversation.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserAvatar(
                name = title,
                photoUrl = peerPhoto,
                size = 50.dp,
                online = if (isGroup) null else true,
                isGroup = isGroup,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = if (unread > 0) FontWeight.Bold else FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (peerId.isNotBlank() && !isGroup) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = peerId,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = formatMessageTime(conversation.lastMessageAt, languageCode),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (unread > 0) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            typingOthers -> strings.typingNow
                            conversation.lastMessageText.isNotBlank() -> conversation.lastMessageText
                            else -> if (isGroup) strings.membersCount(conversation.memberUids.size) else strings.noMessagesYet
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (typingOthers) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (unread > 0) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(pulse.auroraStart, pulse.auroraEnd)))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (unread > 99) strings.unreadBadgeOverflow else unread.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (pulse.isDark) Color(0xFF022624) else Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

fun conversationDisplayTitle(conversation: Conversation, currentUserId: String): String {
    if (conversation.type == Conversation.TYPE_GROUP) {
        return conversation.title.ifBlank { "Group" }
    }
    val peerUid = conversation.memberUids.firstOrNull { it != currentUserId } ?: currentUserId
    return conversation.memberNames[peerUid]?.ifBlank { "User" } ?: "User"
}

fun conversationPeerPhoto(conversation: Conversation, currentUserId: String): String? {
    if (conversation.type == Conversation.TYPE_GROUP) return conversation.photoUrl.ifBlank { null }
    val peerUid = conversation.memberUids.firstOrNull { it != currentUserId } ?: return null
    return conversation.memberPhotos[peerUid]?.ifBlank { null }
}

fun conversationPeerAccountId(conversation: Conversation, currentUserId: String): String {
    if (conversation.type == Conversation.TYPE_GROUP) return ""
    val peerUid = conversation.memberUids.firstOrNull { it != currentUserId } ?: return ""
    return conversation.memberAccountIds[peerUid].orEmpty()
}

fun conversationPeerUid(conversation: Conversation, currentUserId: String): String? {
    if (conversation.type == Conversation.TYPE_GROUP) return null
    return conversation.memberUids.firstOrNull { it != currentUserId }
}
