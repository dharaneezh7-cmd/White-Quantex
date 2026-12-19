package com.whitequantex.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whitequantex.app.ui.navigation.AppMode
import com.whitequantex.app.ui.navigation.AppRoute
import com.whitequantex.app.ui.theme.WqTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WqMenuBottomSheet(
    mode: AppMode,
    currentRoute: String?,
    sectionStatus: Map<String, Boolean> = emptyMap(),
    onNavigate: (String) -> Unit,
    onSwitchMode: () -> Unit,
    onDismiss: () -> Unit,
    sheetState: SheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
) {
    val colors = WqTheme.colors

    fun isEnabled(key: String): Boolean = sectionStatus[key] != false

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.fg,
        scrimColor = Color.Black.copy(alpha = 0.65f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(colors.fg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "WQ",
                            color = colors.bg,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (mode == AppMode.COMMUNITY) "COMMUNITY MENU" else "INVESTMENT MENU",
                        color = colors.fg,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.5.sp,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close Menu",
                        tint = colors.muted,
                    )
                }
            }

            HorizontalDivider(color = colors.border, thickness = 1.dp)

            if (mode == AppMode.COMMUNITY && isEnabled("community")) {
                // NAVIGATION FEEDS
                Text(
                    text = "NAVIGATION FEEDS",
                    color = colors.subtle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MenuRowItem(
                        icon = Icons.Outlined.Home,
                        label = "Home Feed",
                        selected = currentRoute == AppRoute.Home.route,
                        onClick = { onNavigate(AppRoute.Home.route) },
                    )
                    MenuRowItem(
                        icon = Icons.Outlined.Apartment,
                        label = "Companies Post",
                        selected = false,
                        onClick = { onNavigate(AppRoute.Home.route) },
                    )
                    if (isEnabled("venture")) {
                        MenuRowItem(
                            icon = Icons.Outlined.RocketLaunch,
                            label = "Ventures Post",
                            selected = false,
                            onClick = { onNavigate(AppRoute.Home.route) },
                        )
                    }
                    MenuRowItem(
                        icon = Icons.AutoMirrored.Outlined.Assignment,
                        label = "My Posts",
                        selected = false,
                        onClick = { onNavigate(AppRoute.Post.route) },
                    )
                    MenuRowItem(
                        icon = Icons.Outlined.Groups,
                        label = "Popular Hubs",
                        selected = currentRoute == AppRoute.Hubs.route,
                        onClick = { onNavigate(AppRoute.Hubs.route) },
                    )
                    MenuRowItem(
                        icon = Icons.Outlined.CheckCircle,
                        label = "My Communities",
                        selected = false,
                        onClick = { onNavigate(AppRoute.Hubs.route) },
                    )
                    MenuRowItem(
                        icon = Icons.Outlined.Explore,
                        label = "Founders & Network",
                        selected = currentRoute == AppRoute.Network.route,
                        onClick = { onNavigate(AppRoute.Network.route) },
                    )
                    MenuRowItem(
                        icon = Icons.Outlined.Newspaper,
                        label = "Ecosystem News",
                        selected = false,
                        onClick = { onNavigate(AppRoute.Home.route) },
                    )
                    MenuRowItem(
                        icon = Icons.Outlined.Person,
                        label = "Profile",
                        selected = currentRoute == AppRoute.Profile.route,
                        onClick = { onNavigate(AppRoute.Profile.route) },
                    )
                }

                HorizontalDivider(color = colors.border, thickness = 1.dp)

                // ECOSYSTEM TOOLS
                Text(
                    text = "ECOSYSTEM TOOLS",
                    color = colors.subtle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isEnabled("market")) {
                        MenuRowItem(
                            icon = Icons.AutoMirrored.Outlined.TrendingUp,
                            label = "Markets & Analytics",
                            selected = false,
                            onClick = { onNavigate(AppRoute.Markets.route) },
                        )
                    }
                    MenuRowItem(
                        icon = Icons.Outlined.Policy,
                        label = "Community Policy",
                        selected = false,
                        onClick = { onNavigate(AppRoute.Settings.route) },
                    )
                }
            } else {
                // INVESTMENT PORTALS
                Text(
                    text = "INVESTMENT PORTALS",
                    color = colors.subtle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isEnabled("explore")) {
                        MenuRowItem(
                            icon = Icons.Outlined.Explore,
                            label = "Explore Dossiers",
                            selected = currentRoute == AppRoute.Explore.route,
                            onClick = { onNavigate(AppRoute.Explore.route) },
                        )
                    }
                    if (isEnabled("market")) {
                        MenuRowItem(
                            icon = Icons.AutoMirrored.Outlined.TrendingUp,
                            label = "Live Markets",
                            selected = currentRoute == AppRoute.Markets.route,
                            onClick = { onNavigate(AppRoute.Markets.route) },
                        )
                    }
                    if (isEnabled("venture")) {
                        MenuRowItem(
                            icon = Icons.Outlined.BusinessCenter,
                            label = "Venture Launchpad",
                            selected = currentRoute == AppRoute.Ventures.route,
                            onClick = { onNavigate(AppRoute.Ventures.route) },
                        )
                    }
                    if (isEnabled("holding")) {
                        MenuRowItem(
                            icon = Icons.Outlined.AccountBalanceWallet,
                            label = "Portfolio Holdings",
                            selected = currentRoute == AppRoute.Holdings.route,
                            onClick = { onNavigate(AppRoute.Holdings.route) },
                        )
                    }
                    MenuRowItem(
                        icon = Icons.Outlined.Star,
                        label = "Watchlist Equities",
                        selected = currentRoute == AppRoute.Watchlist.route,
                        onClick = { onNavigate(AppRoute.Watchlist.route) },
                    )
                }

                HorizontalDivider(color = colors.border, thickness = 1.dp)

                // ACCOUNT & TOOLS
                Text(
                    text = "ACCOUNT & TOOLS",
                    color = colors.subtle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MenuRowItem(
                        icon = Icons.Outlined.Settings,
                        label = "Profile & Settings",
                        selected = currentRoute == AppRoute.Settings.route,
                        onClick = { onNavigate(AppRoute.Settings.route) },
                    )
                    if (isEnabled("community")) {
                        MenuRowItem(
                            icon = Icons.Outlined.Groups,
                            label = "Community Network",
                            selected = false,
                            onClick = { onSwitchMode(); onNavigate(AppRoute.Network.route) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRowItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = WqTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) colors.elevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) colors.accent else colors.muted,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                color = if (selected) colors.fg else colors.fg.copy(alpha = 0.85f),
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Black else FontWeight.Bold,
            )
        }
    }
}
