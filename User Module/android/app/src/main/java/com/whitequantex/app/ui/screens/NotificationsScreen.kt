package com.whitequantex.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Comment
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.NotificationItem
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqLoadingScreen
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.humanizeRole
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

private data class FilterChipData(
    val label: String,
    val value: String,
)

private val filterChips = listOf(
    FilterChipData("All", "all"),
    FilterChipData("Activity", "activity"),
    FilterChipData("Mentions", "mentions"),
    FilterChipData("Orders & KYC", "orders"),
)

@Composable
fun NotificationsScreen(
    viewModel: WqMainViewModel,
    onNavigateToAuth: () -> Unit,
    onNavigateToStock: (String) -> Unit,
    onNavigateToHoldings: () -> Unit,
    onNavigateToCommunity: () -> Unit,
    onNavigateToNetwork: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val state by viewModel.notificationsState.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()

    val isSignedIn = session != null && session?.hasIdentity == true
    val unreadCount = state.notifications.count { !it.read }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg),
    ) {
        // ── 1. Header Row ───────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Notifications",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.fg,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Social activity (Node.js) & financial alerts (Spring Boot)",
                    fontSize = 11.sp,
                    color = colors.muted,
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Mark all read pill button
                TextButton(
                    onClick = { viewModel.markAllNotificationsAsRead() },
                    enabled = unreadCount > 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "Mark all read",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (unreadCount > 0) colors.accent else colors.muted,
                    )
                }

                IconButton(
                    onClick = { viewModel.loadNotifications() },
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh notifications",
                        tint = colors.fg,
                    )
                }
            }
        }

        // ── 2. Filter Chip Row ─────────────────────────────────────────────
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filterChips) { chip ->
                val selected = state.selectedFilter == chip.value
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (selected) colors.fg else colors.surface)
                        .border(
                            width = 1.dp,
                            color = if (selected) colors.fg else colors.border,
                            shape = RoundedCornerShape(20.dp),
                        )
                        .clickable { viewModel.setNotificationFilter(chip.value) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = chip.label,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) colors.bg else colors.muted,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ── 3. Screen Content (Signed Out / Loading / Error / List) ──────
        when {
            !isSignedIn -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AccountCircle,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Sign In Required",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.fg,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Sign in to view your social notifications and real-time financial alerts.",
                            fontSize = 13.sp,
                            color = colors.muted,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = onNavigateToAuth,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent,
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Sign In", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            state.isLoading -> {
                WqLoadingScreen(modifier = Modifier.fillMaxSize())
            }

            state.error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.destructive.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsNone,
                            contentDescription = null,
                            tint = colors.destructive,
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Unable to load notifications",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.fg,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = state.error ?: "Check your connection and try again.",
                            fontSize = 12.sp,
                            color = colors.muted,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { viewModel.loadNotifications() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.fg,
                                contentColor = colors.bg,
                            ),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Retry", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            filteredNotifications(state.notifications, state.selectedFilter).isEmpty() -> {
                WqEmptyMessage(
                    text = "No notifications yet in this filter.",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                )
            }

            else -> {
                val displayList = filteredNotifications(state.notifications, state.selectedFilter)
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(displayList, key = { it.id }) { item ->
                        NotificationCard(
                            item = item,
                            onClick = {
                                viewModel.markNotificationAsRead(item.id)
                                handleDeepLink(
                                    item = item,
                                    onNavigateToStock = onNavigateToStock,
                                    onNavigateToHoldings = onNavigateToHoldings,
                                    onNavigateToCommunity = onNavigateToCommunity,
                                    onNavigateToNetwork = onNavigateToNetwork,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun filteredNotifications(
    list: List<NotificationItem>,
    filter: String,
): List<NotificationItem> {
    return when (filter.lowercase()) {
        "activity" -> list.filter { it.type in setOf("LIKE", "FOLLOW", "VENTURE") }
        "mentions" -> list.filter { it.type == "COMMENT" }
        "orders" -> list.filter { it.type in setOf("ORDER", "KYC") }
        else -> list
    }
}

private fun handleDeepLink(
    item: NotificationItem,
    onNavigateToStock: (String) -> Unit,
    onNavigateToHoldings: () -> Unit,
    onNavigateToCommunity: () -> Unit,
    onNavigateToNetwork: () -> Unit,
) {
    val target = item.targetId?.trim()
    when (item.type.uppercase()) {
        "ORDER", "KYC" -> {
            if (!target.isNullOrBlank()) {
                onNavigateToStock(target)
            } else {
                onNavigateToHoldings()
            }
        }
        "FOLLOW" -> {
            onNavigateToNetwork()
        }
        "LIKE", "COMMENT" -> {
            onNavigateToCommunity()
        }
        "VENTURE" -> {
            if (!target.isNullOrBlank()) {
                onNavigateToStock(target)
            } else {
                onNavigateToCommunity()
            }
        }
        else -> {
            if (!target.isNullOrBlank()) {
                onNavigateToStock(target)
            }
        }
    }
}

@Composable
private fun NotificationCard(
    item: NotificationItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors

    val cardBg = if (!item.read) colors.accentSubtle else colors.surface
    val borderColor = if (!item.read) {
        colors.accent.copy(alpha = 0.25f)
    } else {
        colors.border
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.Top,
        ) {
            // Left Avatar Box with Type Overlay
            Box(
                modifier = Modifier.size(44.dp),
                contentAlignment = Alignment.BottomEnd,
            ) {
                MonogramAvatar(
                    colorHex = "#00D09C",
                    label = item.actor.name.ifBlank { "WQ" },
                    size = 42.dp,
                )

                // Type Badge Overlay
                val (badgeIcon, badgeColor) = getBadgeIconAndColor(item.type, colors)
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.surface)
                        .border(1.dp, colors.border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = item.type,
                        tint = badgeColor,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Middle Info
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.actor.name.ifBlank { "System Alert" },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (item.actor.role.isNotBlank()) {
                        WqPill(
                            text = humanizeRole(item.actor.role),
                            tint = colors.accent,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = item.message,
                    fontSize = 13.sp,
                    color = colors.fg,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp,
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = item.time.ifBlank { "recently" },
                    fontSize = 11.sp,
                    color = colors.muted,
                )
            }

            // Right Unread Indicator Dot
            if (!item.read) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF00D09C)),
                )
            }
        }
    }
}

@Composable
private fun getBadgeIconAndColor(
    type: String,
    colors: com.whitequantex.app.ui.theme.WqColors,
): Pair<ImageVector, Color> {
    return when (type.uppercase()) {
        "LIKE" -> Pair(Icons.Filled.Favorite, Color(0xFFFF4D4D))
        "COMMENT" -> Pair(Icons.AutoMirrored.Outlined.Comment, colors.accent)
        "FOLLOW" -> Pair(Icons.Outlined.PersonAdd, colors.accent)
        "VENTURE" -> Pair(Icons.Outlined.RocketLaunch, colors.accent)
        "ORDER" -> Pair(Icons.AutoMirrored.Outlined.ReceiptLong, colors.warning)
        "KYC" -> Pair(Icons.Outlined.Shield, colors.info)
        else -> Pair(Icons.Outlined.CheckCircle, colors.accent)
    }
}
