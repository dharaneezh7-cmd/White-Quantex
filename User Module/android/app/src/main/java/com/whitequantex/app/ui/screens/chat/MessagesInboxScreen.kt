package com.whitequantex.app.ui.screens.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.ConnectionStatus
import com.whitequantex.app.data.model.ConversationItem
import com.whitequantex.app.data.model.NetworkMember
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.VerificationBadge
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqFilterChip
import com.whitequantex.app.ui.components.WqSearchBar
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesInboxScreen(
    viewModel: WqMainViewModel,
    onOpenThread: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val conversations by viewModel.chatConversations.collectAsStateWithLifecycle()
    val connectionStatus by viewModel.chatConnectionStatus.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoadingChatConversations.collectAsStateWithLifecycle()
    val networkMembers by viewModel.communityMembers.collectAsStateWithLifecycle()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var filterTab by rememberSaveable { mutableStateOf("All") }
    var showMemberPicker by rememberSaveable { mutableStateOf(false) }

    val filteredConversations = remember(conversations, searchQuery, filterTab) {
        conversations.filter { item ->
            val matchFilter = when (filterTab) {
                "Unread" -> item.unreadCount > 0
                "Pinned" -> item.isPinned
                "Archived" -> item.isArchived
                else -> !item.isArchived
            }
            val matchQuery = searchQuery.isBlank() ||
                    item.partner.name.contains(searchQuery, ignoreCase = true) ||
                    item.partner.username.contains(searchQuery, ignoreCase = true) ||
                    item.lastMessage?.content?.contains(searchQuery, ignoreCase = true) == true

            matchFilter && matchQuery
        }
    }

    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = { viewModel.refreshChatConversations() },
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Messages",
                            color = colors.fg,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        ConnectionStatusPill(status = connectionStatus)
                    }
                    Text(
                        text = "Encrypted 1-on-1 private channels (AES-256-GCM)",
                        color = colors.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                IconButton(
                    onClick = { showMemberPicker = true },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accentSubtle),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "New Chat",
                        tint = colors.accent,
                    )
                }
            }

            // Search Bar & Filter Chips
            WqSearchBar(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = "Search conversations or messages…",
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("All", "Unread", "Pinned", "Archived").forEach { tag ->
                    WqFilterChip(
                        text = tag,
                        selected = filterTab == tag,
                        onClick = { filterTab = tag },
                    )
                }
            }

            // Conversations List
            if (filteredConversations.isEmpty()) {
                WqEmptyMessage(text = if (searchQuery.isBlank()) "No conversations found. Start a new chat with a network member!" else "No messages match your search.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filteredConversations.forEach { item ->
                        ConversationCard(
                            item = item,
                            onClick = { onOpenThread(item.conversationId) },
                            onTogglePin = { viewModel.toggleChatPin(item.conversationId) },
                            onToggleMute = { viewModel.toggleChatMute(item.conversationId) },
                            onToggleArchive = { viewModel.toggleChatArchive(item.conversationId) },
                        )
                    }
                }
            }
        }
    }

    if (showMemberPicker) {
        MemberPickerBottomSheet(
            members = networkMembers,
            onDismiss = { showMemberPicker = false },
            onSelectMember = { member ->
                showMemberPicker = false
                viewModel.startChatConversation(
                    targetWqUserId = member.id,
                    targetUsername = member.handle.replace("@", ""),
                    targetName = member.name,
                    onSuccess = { conversationId -> onOpenThread(conversationId) }
                )
            }
        )
    }
}

@Composable
private fun ConnectionStatusPill(status: ConnectionStatus) {
    val (label, bg, fg) = when (status) {
        ConnectionStatus.CONNECTED -> Triple("CONNECTED", Color(0xFF00D09C).copy(alpha = 0.15f), Color(0xFF00D09C))
        ConnectionStatus.CONNECTING -> Triple("CONNECTING", Color(0xFFD97706).copy(alpha = 0.15f), Color(0xFFD97706))
        ConnectionStatus.RECONNECTING -> Triple("RECONNECTING", Color(0xFFEA580C).copy(alpha = 0.15f), Color(0xFFEA580C))
        ConnectionStatus.DISCONNECTED -> Triple("OFFLINE", Color(0xFF6B7080).copy(alpha = 0.15f), Color(0xFF6B7080))
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 8.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationCard(
    item: ConversationItem,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleArchive: () -> Unit,
) {
    val colors = WqTheme.colors
    var menuExpanded by remember { mutableStateOf(false) }

    val partner = item.partner
    val lastMsg = item.lastMessage

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.surface)
                .border(
                    width = 1.dp,
                    color = if (item.isPinned) colors.accent.copy(alpha = 0.35f) else colors.border,
                    shape = RoundedCornerShape(16.dp),
                )
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { menuExpanded = true },
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Partner Avatar + Online Indicator Dot
            Box(contentAlignment = Alignment.BottomEnd) {
                MonogramAvatar(
                    colorHex = "#00D09C",
                    label = partner.name,
                    size = 44.dp,
                )
                if (partner.isOnline) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00D09C))
                            .border(2.dp, colors.surface, CircleShape),
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // Partner Info & Last Message Preview
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = partner.name,
                        color = colors.fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    VerificationBadge(level = partner.verificationLevel)
                    if (item.isPinned) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = colors.accent,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    if (item.isMuted) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = "Muted",
                            tint = colors.subtle,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (lastMsg != null) {
                        if (lastMsg.isFromMe) {
                            Text(
                                text = "You: ",
                                color = colors.accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            DeliveryTickIcon(status = lastMsg.deliveryStatus)
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                        Text(
                            text = if (lastMsg.isDeleted) "This message was deleted" else lastMsg.content,
                            color = if (lastMsg.isDeleted) colors.subtle else colors.muted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text(
                            text = "No messages yet",
                            color = colors.subtle,
                            fontSize = 11.sp,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Timestamp, Unread Badge & Overflow Menu
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = item.updatedAt.takeIf { it.isNotBlank() } ?: "now",
                    color = colors.subtle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (item.unreadCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accent)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = item.unreadCount.toString(),
                                color = colors.onAccent,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black,
                            )
                        }
                    }
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(20.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreVert,
                            contentDescription = "Options",
                            tint = colors.subtle,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        // Long-Press / Overflow Menu
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text(if (item.isPinned) "Unpin Conversation" else "Pin Conversation") },
                onClick = {
                    menuExpanded = false
                    onTogglePin()
                },
                leadingIcon = {
                    Icon(Icons.Outlined.PushPin, contentDescription = null)
                },
            )
            DropdownMenuItem(
                text = { Text(if (item.isMuted) "Unmute Notifications" else "Mute Notifications") },
                onClick = {
                    menuExpanded = false
                    onToggleMute()
                },
                leadingIcon = {
                    Icon(Icons.Outlined.NotificationsOff, contentDescription = null)
                },
            )
            DropdownMenuItem(
                text = { Text(if (item.isArchived) "Unarchive Conversation" else "Archive Conversation") },
                onClick = {
                    menuExpanded = false
                    onToggleArchive()
                },
                leadingIcon = {
                    Icon(Icons.Outlined.Archive, contentDescription = null)
                },
            )
        }
    }
}

@Composable
fun DeliveryTickIcon(status: String) {
    val colors = WqTheme.colors
    when (status) {
        "READ" -> Icon(
            imageVector = Icons.Outlined.DoneAll,
            contentDescription = "Read",
            tint = colors.accent,
            modifier = Modifier.size(12.dp),
        )
        "DELIVERED" -> Icon(
            imageVector = Icons.Outlined.DoneAll,
            contentDescription = "Delivered",
            tint = colors.subtle,
            modifier = Modifier.size(12.dp),
        )
        else -> Icon(
            imageVector = Icons.Outlined.Check,
            contentDescription = "Sent",
            tint = colors.subtle,
            modifier = Modifier.size(12.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun MemberPickerBottomSheet(
    members: List<NetworkMember>,
    onDismiss: () -> Unit,
    onSelectMember: (NetworkMember) -> Unit,
) {
    val colors = WqTheme.colors
    var query by remember { mutableStateOf("") }
    val filtered = remember(members, query) {
        members.filter {
            query.isBlank() || it.name.contains(query, ignoreCase = true) || it.handle.contains(query, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.fg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Start Encrypted Conversation",
                color = colors.fg,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
            )

            WqSearchBar(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search network members…",
            )

            if (filtered.isEmpty()) {
                WqEmptyMessage(text = "No network members found.")
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filtered.forEach { member ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.elevated)
                                .combinedClickable(onClick = { onSelectMember(member) })
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MonogramAvatar(
                                colorHex = "#00D09C",
                                label = member.name,
                                size = 36.dp,
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(member.name, color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    VerificationBadge(level = member.verificationLevel)
                                }
                                Text(member.handle, color = colors.muted, fontSize = 10.sp)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colors.accent)
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text("Chat", color = colors.onAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
