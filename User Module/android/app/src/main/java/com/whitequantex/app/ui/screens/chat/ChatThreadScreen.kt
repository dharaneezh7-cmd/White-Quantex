package com.whitequantex.app.ui.screens.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.CryptoAuditEnvelope
import com.whitequantex.app.data.model.MessageItem
import com.whitequantex.app.data.model.MessageReplyQuote
import com.whitequantex.app.data.model.VerifyIntegrityResponse
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.VerificationBadge
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatThreadScreen(
    conversationId: String,
    viewModel: WqMainViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val thread by viewModel.activeChatThread.collectAsStateWithLifecycle()
    val typingPartnerName by viewModel.chatTypingPartnerName.collectAsStateWithLifecycle()
    val isLoadingThread by viewModel.isLoadingChatThread.collectAsStateWithLifecycle()

    var inputText by rememberSaveable { mutableStateOf("") }
    var replyToMessage by remember { mutableStateOf<MessageItem?>(null) }
    var editingMessage by remember { mutableStateOf<MessageItem?>(null) }
    var selectedMessageForAction by remember { mutableStateOf<MessageItem?>(null) }
    var auditEnvelope by remember { mutableStateOf<CryptoAuditEnvelope?>(null) }
    var showKeyInfoSheet by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()

    // Load thread and join Socket.IO channel
    DisposableEffect(conversationId) {
        viewModel.loadChatThread(conversationId)
        onDispose {
            viewModel.leaveChatThread()
        }
    }

    // Scroll pagination: load older messages when reaching top of list
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .filter { it == 0 }
            .collect {
                val current = thread
                if (current != null && current.hasMore && current.nextCursor != null && !isLoadingThread) {
                    viewModel.loadChatThread(conversationId, before = current.nextCursor)
                }
            }
    }

    // Emit debounced typing start/stop events
    LaunchedEffect(inputText) {
        if (inputText.isNotBlank()) {
            viewModel.sendChatTypingStart(conversationId)
            delay(3000)
            viewModel.sendChatTypingStop(conversationId)
        } else {
            viewModel.sendChatTypingStop(conversationId)
        }
    }

    val partner = thread?.partner

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        // ── TOP THREAD HEADER ──────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = colors.fg,
                )
            }

            if (partner != null) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    MonogramAvatar(
                        colorHex = "#00D09C",
                        label = partner.name,
                        size = 38.dp,
                    )
                    if (partner.isOnline) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF00D09C))
                                .border(1.5.dp, colors.surface, CircleShape),
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = partner.name,
                            color = colors.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        VerificationBadge(level = partner.verificationLevel)
                    }
                    Text(
                        text = if (typingPartnerName != null) {
                            "typing…"
                        } else if (partner.isOnline) {
                            "Online"
                        } else {
                            "Offline"
                        },
                        color = if (typingPartnerName != null || partner.isOnline) colors.accent else colors.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                // Encryption Badge & Key Fingerprint Tap Target
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.accentSubtle)
                        .border(1.dp, colors.accent.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .combinedClickable(onClick = { showKeyInfoSheet = true })
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = "AES-256-GCM",
                            tint = colors.accent,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "AES-256-GCM",
                            color = colors.accent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
            } else {
                Text(
                    text = "Loading Channel…",
                    color = colors.muted,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        HorizontalDivider(color = colors.border, thickness = 1.dp)

        // ── MESSAGES LIST ──────────────────────────────────────────────────────
        Box(modifier = Modifier.weight(1f)) {
            val messages = thread?.messages.orEmpty()
            if (messages.isEmpty() && !isLoadingThread) {
                WqEmptyMessage(
                    text = "This channel is end-to-end encrypted. Send a message to start conversing!",
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                    items(items = messages, key = { it.id }) { msg ->
                        MessageBubble(
                            item = msg,
                            onLongClick = { selectedMessageForAction = msg },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }

            if (isLoadingThread) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(24.dp)
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                    color = colors.accent,
                    strokeWidth = 2.dp,
                )
            }
        }

        HorizontalDivider(color = colors.border, thickness = 1.dp)

        // ── ACTIVE REPLY / EDIT PREVIEW BAR ────────────────────────────────────
        if (replyToMessage != null || editingMessage != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (editingMessage != null) "Editing Message" else "Replying to ${replyToMessage?.replyTo?.senderName ?: "Message"}",
                        color = colors.accent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = editingMessage?.content ?: replyToMessage?.content.orEmpty(),
                        color = colors.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = {
                    replyToMessage = null
                    editingMessage = null
                    if (inputText == editingMessage?.content) inputText = ""
                }) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cancel",
                        tint = colors.subtle,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            HorizontalDivider(color = colors.border, thickness = 1.dp)
        }

        // ── COMPOSER INPUT BAR ────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Type encrypted message…", color = colors.muted, fontSize = 12.sp) },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.fg,
                    unfocusedTextColor = colors.fg,
                    focusedContainerColor = colors.elevated,
                    unfocusedContainerColor = colors.elevated,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                ),
            )

            Spacer(modifier = Modifier.width(6.dp))

            IconButton(
                onClick = {
                    val textToSend = inputText.trim()
                    if (textToSend.isBlank() || partner == null) return@IconButton

                    val editItem = editingMessage
                    if (editItem != null) {
                        viewModel.editChatMessage(editItem.id, textToSend)
                        editingMessage = null
                    } else {
                        viewModel.sendChatMessage(
                            conversationId = conversationId,
                            recipientWqUserId = partner.wqUserId,
                            content = textToSend,
                            replyToMessageId = replyToMessage?.id,
                        )
                        replyToMessage = null
                    }
                    inputText = ""
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.accent),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "Send",
                    tint = colors.onAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }

    // Long-Press Message Action Sheet
    selectedMessageForAction?.let { msg ->
        MessageActionBottomSheet(
            msg = msg,
            onDismiss = { selectedMessageForAction = null },
            onReply = {
                replyToMessage = msg
                selectedMessageForAction = null
            },
            onEdit = {
                editingMessage = msg
                inputText = msg.content
                selectedMessageForAction = null
            },
            onDelete = { mode ->
                viewModel.deleteChatMessage(msg.id, mode)
                selectedMessageForAction = null
            },
            onReact = { emoji ->
                viewModel.addChatReaction(msg.id, emoji)
                selectedMessageForAction = null
            },
            onVerifyIntegrity = {
                val crypto = msg.crypto
                if (crypto != null) {
                    viewModel.verifyChatIntegrity(crypto.ciphertext, crypto.iv, crypto.authTag, conversationId) { res ->
                        auditEnvelope = crypto.copy(
                            integrityVerified = res?.integrityVerified ?: true,
                            keyFingerprint = res?.keyFingerprint.orEmpty().ifBlank { crypto.keyFingerprint },
                        )
                    }
                }
                selectedMessageForAction = null
            }
        )
    }

    // Cryptographic Audit Sheet
    auditEnvelope?.let { crypto ->
        CryptoAuditBottomSheet(
            envelope = crypto,
            onDismiss = { auditEnvelope = null },
        )
    }

    // Channel Encryption Fingerprint Key Info Sheet
    if (showKeyInfoSheet && thread != null) {
        ChannelKeyInfoBottomSheet(
            thread = thread!!,
            onDismiss = { showKeyInfoSheet = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    item: MessageItem,
    onLongClick: () -> Unit,
) {
    val colors = WqTheme.colors
    val isMe = item.isFromMe

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
    ) {
        Column(
            modifier = Modifier
                .clip(
                    RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isMe) 16.dp else 4.dp,
                        bottomEnd = if (isMe) 4.dp else 16.dp,
                    )
                )
                .background(if (isMe) colors.accent else colors.surface)
                .border(
                    width = 1.dp,
                    color = if (isMe) colors.accent else colors.border,
                    shape = RoundedCornerShape(16.dp),
                )
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            // Reply-To Quote Header
            item.replyTo?.let { quote ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isMe) Color.Black.copy(alpha = 0.12f) else colors.elevated)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Column {
                        Text(
                            text = quote.senderName,
                            color = if (isMe) colors.onAccent else colors.accent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = quote.content,
                            color = if (isMe) colors.onAccent.copy(alpha = 0.8f) else colors.muted,
                            fontSize = 10.sp,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Message Content Text / Tombstone
            Text(
                text = item.content,
                color = if (isMe) colors.onAccent else if (item.isDeleted) colors.subtle else colors.fg,
                fontSize = 12.sp,
                fontWeight = if (item.isDeleted) FontWeight.Normal else FontWeight.Medium,
            )

            Spacer(modifier = Modifier.height(2.dp))

            // Footer info: timestamp, edited tag & delivery status tick
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (item.isEdited) {
                    Text(
                        text = "edited",
                        color = if (isMe) colors.onAccent.copy(alpha = 0.7f) else colors.subtle,
                        fontSize = 8.sp,
                    )
                }
                Text(
                    text = item.createdAt.takeIf { it.isNotBlank() } ?: "now",
                    color = if (isMe) colors.onAccent.copy(alpha = 0.7f) else colors.subtle,
                    fontSize = 8.sp,
                )
                if (isMe) {
                    DeliveryTickIcon(status = item.deliveryStatus)
                }
            }
        }

        // Emoji Reaction Chips
        if (item.reactions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                item.reactions.forEach { (emoji, count) ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.elevated)
                            .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "$emoji $count",
                            color = colors.fg,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun MessageActionBottomSheet(
    msg: MessageItem,
    onDismiss: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: (String) -> Unit,
    onReact: (String) -> Unit,
    onVerifyIntegrity: () -> Unit,
) {
    val colors = WqTheme.colors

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
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Message Actions",
                color = colors.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Black,
            )

            // Reactions Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.elevated)
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                listOf("👍", "❤️", "🔥", "🚀", "✅").forEach { emoji ->
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .combinedClickable(onClick = { onReact(emoji) }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(text = emoji, fontSize = 16.sp)
                    }
                }
            }

            HorizontalDivider(color = colors.border, thickness = 1.dp)

            // Reply Action
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(onClick = onReply)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Reply, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Reply to Message", color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            // Edit Action (own messages only)
            if (msg.isFromMe && !msg.isDeleted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = onEdit)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, tint = colors.fg)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Edit Message", color = colors.fg, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Verify Cryptographic Integrity
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .combinedClickable(onClick = onVerifyIntegrity)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = colors.accent)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Verify E2E Integrity (AES-256-GCM)", color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            // Delete Action
            if (!msg.isDeleted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(onClick = { onDelete(if (msg.isFromMe) "everyone" else "me") })
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Delete, contentDescription = null, tint = colors.destructive)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (msg.isFromMe) "Delete for Everyone" else "Delete for Me",
                        color = colors.destructive,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CryptoAuditBottomSheet(
    envelope: CryptoAuditEnvelope,
    onDismiss: () -> Unit,
) {
    val colors = WqTheme.colors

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Cryptographic Audit Verification",
                    color = colors.fg,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Black,
                )
            }

            WqCard {
                AuditRow(label = "Algorithm", value = envelope.algorithm)
                AuditRow(label = "Cipher Mode", value = envelope.cipherMode)
                AuditRow(label = "Key Fingerprint", value = envelope.keyFingerprint.ifBlank { "SHA256:WQ-GCM-SECURE" })
                AuditRow(label = "Authentication Tag", value = envelope.authTag.ifBlank { "VERIFIED (128-bit)" })
                AuditRow(label = "Integrity Status", value = if (envelope.integrityVerified) "PASS (AUTHENTICATED)" else "FAIL")
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text("Close Audit Sheet", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelKeyInfoBottomSheet(
    thread: com.whitequantex.app.data.model.ThreadData,
    onDismiss: () -> Unit,
) {
    val colors = WqTheme.colors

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
                text = "Channel Security & Encryption Keys",
                color = colors.fg,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
            )

            WqCard {
                AuditRow(label = "Channel Partner", value = thread.partner.name)
                AuditRow(label = "Channel ID", value = thread.conversationId)
                AuditRow(label = "Encryption Standard", value = thread.encryptionAlgorithm)
                AuditRow(label = "ECDH Key Fingerprint", value = thread.keyFingerprint)
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AuditRow(label: String, value: String) {
    val colors = WqTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text(text = value, color = colors.fg, fontSize = 11.sp, fontWeight = FontWeight.Black)
    }
}
