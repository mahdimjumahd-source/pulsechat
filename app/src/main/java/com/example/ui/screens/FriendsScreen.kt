package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PeopleOutline
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.FriendRequest
import com.example.data.PublicProfile
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.UserAvatar

@Composable
fun FriendsScreen(
    currentUserId: String,
    friends: List<PublicProfile>,
    requests: List<FriendRequest>,
    searchResults: List<PublicProfile>,
    isSearching: Boolean,
    searchPerformed: Boolean,
    onSearch: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSendRequest: (PublicProfile) -> Unit,
    onRespondRequest: (String, Boolean) -> Unit,
    onStartChat: (PublicProfile) -> Unit,
    onOpenQrScanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalAppStrings.current
    var query by remember { mutableStateOf("") }

    val incomingPending = remember(requests, currentUserId) {
        requests.filter { it.status == FriendRequest.STATUS_PENDING && it.toUid == currentUserId }
    }
    val outgoingPending = remember(requests, currentUserId) {
        requests.filter { it.status == FriendRequest.STATUS_PENDING && it.fromUid == currentUserId }
    }
    val friendUids = remember(friends) { friends.map { it.userId }.toSet() }
    val pendingUids = remember(requests) {
        requests.filter { it.status == FriendRequest.STATUS_PENDING }
            .flatMap { it.participantUids }.toSet()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Add friend search bar + QR button
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            if (it.isBlank()) onClearSearch()
                        },
                        placeholder = {
                            Text(
                                strings.searchFriendHint,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        query = ""
                                        onClearSearch()
                                    }
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = strings.close)
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch(query) }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("friend_search_input"),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = { onSearch(query) },
                            enabled = query.isNotBlank() && !isSearching,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("friend_search_button"),
                        ) {
                            if (isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.addButton)
                            }
                        }
                        FilledTonalButton(
                            onClick = onOpenQrScanner,
                            shape = CircleShape,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("friends_scan_qr_button"),
                        ) {
                            Icon(Icons.Filled.QrCodeScanner, contentDescription = strings.scanQrTitle, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.scanQrCta)
                        }
                    }
                }
            }
        }

        // Search results
        if (searchPerformed && !isSearching) {
            if (searchResults.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = strings.userNotFound,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(searchResults, key = { "res_${it.userId}" }) { user ->
                    val isSelf = user.userId == currentUserId
                    val isAlreadyFriend = friendUids.contains(user.userId)
                    val isPending = pendingUids.contains(user.userId)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            UserAvatar(
                                name = user.displayName,
                                photoUrl = user.photoUrl,
                                size = 48.dp,
                                online = user.online,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    user.accountId,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            when {
                                isSelf -> Text(
                                    strings.cannotAddSelf,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                isAlreadyFriend -> OutlinedButton(
                                    onClick = { onStartChat(user) },
                                    shape = CircleShape,
                                ) {
                                    Text(strings.chatNow)
                                }
                                isPending -> Text(
                                    strings.requestSent,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                else -> Button(
                                    onClick = { onSendRequest(user) },
                                    shape = CircleShape,
                                    modifier = Modifier.testTag("send_friend_request_${user.accountId}"),
                                ) {
                                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.addFriendCta)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Incoming friend requests
        if (incomingPending.isNotEmpty()) {
            item {
                Text(
                    text = strings.incomingRequests,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(incomingPending, key = { "in_${it.id}" }) { req ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(name = req.fromName, photoUrl = req.fromPhotoUrl, size = 44.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(req.fromName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                req.fromAccountId,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = { onRespondRequest(req.id, true) },
                            modifier = Modifier.testTag("accept_request_${req.id}"),
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = strings.accept,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        IconButton(
                            onClick = { onRespondRequest(req.id, false) },
                            modifier = Modifier.testTag("decline_request_${req.id}"),
                        ) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = strings.decline,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }

        // Outgoing pending requests
        if (outgoingPending.isNotEmpty()) {
            item {
                Text(
                    text = strings.outgoingRequests,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            items(outgoingPending, key = { "out_${it.id}" }) { req ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(name = req.toName, photoUrl = req.toPhotoUrl, size = 40.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(req.toName, style = MaterialTheme.typography.titleSmall)
                            Text(req.toAccountId, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(
                            strings.pendingLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Friends list
        item {
            Text(
                text = strings.myFriends,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (friends.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = {
                        Icon(
                            imageVector = Icons.Filled.PeopleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                        )
                    },
                    title = strings.friendsEmptyTitle,
                    subtitle = strings.friendsEmptySubtitle,
                )
            }
        } else {
            items(friends, key = { it.userId }) { friend ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.5.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        UserAvatar(
                            name = friend.displayName,
                            photoUrl = friend.photoUrl,
                            size = 48.dp,
                            online = friend.online,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(friend.displayName, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = friend.accountId,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        FilledTonalButton(
                            onClick = { onStartChat(friend) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("chat_friend_${friend.accountId}"),
                        ) {
                            Icon(Icons.Filled.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.chatNow)
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}
