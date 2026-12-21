package com.whitequantex.app.ui.screens.profile

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.data.model.UpdateProfileRequest
import com.whitequantex.app.data.model.UserDeviceSession
import com.whitequantex.app.data.model.UserProfileData
import com.whitequantex.app.data.model.UserSessionActivity
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.VerificationBadge
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqEmptyMessage
import com.whitequantex.app.ui.components.WqFilterChip
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSegmentedTabs
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: WqMainViewModel,
    onNavigateDashboard: () -> Unit,
    onNavigateSettings: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val context = LocalContext.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val profile by viewModel.userProfile.collectAsStateWithLifecycle()
    val sessions by viewModel.userSessions.collectAsStateWithLifecycle()
    val activities by viewModel.sessionActivities.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoadingProfile.collectAsStateWithLifecycle()

    var activeTab by rememberSaveable { mutableStateOf("Overview") }
    var showEditSheet by rememberSaveable { mutableStateOf(false) }

    val scrollState = rememberSaveable(saver = androidx.compose.foundation.ScrollState.Saver) { androidx.compose.foundation.ScrollState(0) }

    LaunchedEffect(Unit) {
        viewModel.loadUserProfile()
        viewModel.loadUserSessions()
        viewModel.loadSessionActivities()
    }

    val effectiveUser = profile ?: UserProfileData(
        userId = session?.userId.orEmpty(),
        email = session?.email.orEmpty(),
        displayName = session?.displayName.orEmpty(),
        username = session?.username.orEmpty(),
        primaryRole = session?.role ?: "INVESTOR",
        accountType = session?.accountType ?: "INDIVIDUAL",
        verificationLevel = session?.verificationLevel ?: "NONE",
    )

    PullToRefreshBox(
        isRefreshing = isLoading,
        onRefresh = {
            viewModel.loadUserProfile()
            viewModel.loadUserSessions()
            viewModel.loadSessionActivities()
        },
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp)
                .padding(top = 12.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ── PROFILE IDENTITY HERO CARD ────────────────────────────────────
            ProfileHeroCard(
                user = effectiveUser,
                onCopyId = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("WQ User ID", effectiveUser.effectiveUserId))
                    Toast.makeText(context, "User ID copied to clipboard", Toast.LENGTH_SHORT).show()
                },
                onShare = {
                    val sendIntent = Intent().apply {
                        action = Intent.ACTION_SEND
                        putExtra(Intent.EXTRA_TEXT, "White Quantex Investor Identity: ${effectiveUser.effectiveDisplayName} (${effectiveUser.effectiveHandle}) - ID: ${effectiveUser.effectiveUserId}")
                        type = "text/plain"
                    }
                    context.startActivity(Intent.createChooser(sendIntent, "Share Profile"))
                },
                onEditProfile = { showEditSheet = true },
            )

            // ── SUB-TABS (Overview | Activity | Security & Sessions) ──────────
            WqSegmentedTabs(
                options = listOf("Overview", "Activity", "Security & Sessions"),
                selectedIndex = when (activeTab) {
                    "Activity" -> 1
                    "Security & Sessions" -> 2
                    else -> 0
                },
                onSelect = { index ->
                    activeTab = when (index) {
                        1 -> "Activity"
                        2 -> "Security & Sessions"
                        else -> "Overview"
                    }
                },
            )

            when (activeTab) {
                "Activity" -> ProfileActivityTab(activities = activities)
                "Security & Sessions" -> ProfileSessionsTab(
                    sessions = sessions,
                    onRevoke = { sessionId -> viewModel.revokeUserSession(sessionId) },
                )
                else -> ProfileOverviewTab(
                    user = effectiveUser,
                    isDark = colors.isDark,
                    onToggleDarkMode = viewModel::toggleDarkMode,
                    onNavigateDashboard = onNavigateDashboard,
                    onNavigateSettings = onNavigateSettings,
                    onSignOut = {
                        viewModel.signOut()
                        onSignedOut()
                    },
                )
            }
        }
    }

    if (showEditSheet) {
        EditProfileBottomSheet(
            user = effectiveUser,
            onDismiss = { showEditSheet = false },
            onSave = { req ->
                showEditSheet = false
                viewModel.updateUserProfile(req)
            },
        )
    }
}

@Composable
private fun ProfileHeroCard(
    user: UserProfileData,
    onCopyId: () -> Unit,
    onShare: () -> Unit,
    onEditProfile: () -> Unit,
) {
    val colors = WqTheme.colors

    WqCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonogramAvatar(
                    colorHex = "#00D09C",
                    label = user.effectiveDisplayName,
                    size = 64.dp,
                    textSize = 18.sp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = user.effectiveDisplayName,
                            color = colors.fg,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        VerificationBadge(level = user.effectiveVerificationLevel)
                    }
                    Text(
                        text = user.effectiveHandle,
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WqPill(
                            text = user.effectiveRole.uppercase(),
                            tint = colors.accent,
                        )
                        WqPill(
                            text = user.accountType?.uppercase() ?: "INDIVIDUAL",
                            tint = colors.info,
                        )
                    }
                }
            }

            if (!user.headline.isNullOrBlank()) {
                Text(
                    text = user.headline,
                    color = colors.fg,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            // Location & Email Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!user.location.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.LocationOn,
                            contentDescription = "Location",
                            tint = colors.muted,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(user.location, color = colors.muted, fontSize = 11.sp)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Email,
                        contentDescription = "Email",
                        tint = colors.muted,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(user.email, color = colors.muted, fontSize = 11.sp)
                }
            }

            // Canonical User ID & Copy/Share Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.elevated)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "ID: ${user.effectiveUserId.take(18)}…",
                    color = colors.subtle,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = onCopyId, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = "Copy User ID",
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share Profile",
                            tint = colors.accent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            // Trust Score & KYC Status Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.accentSubtle)
                        .padding(8.dp),
                ) {
                    Column {
                        Text("TRUST SCORE", color = colors.accent, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        Text("${user.trustScore} / 100", color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Black)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (user.effectiveKycStatus == "APPROVED") colors.accentSubtle
                            else colors.warning.copy(alpha = 0.15f)
                        )
                        .padding(8.dp),
                ) {
                    Column {
                        Text("KYC STATUS", color = if (user.effectiveKycStatus == "APPROVED") colors.accent else colors.warning, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = user.effectiveKycStatus,
                            color = if (user.effectiveKycStatus == "APPROVED") colors.accent else colors.warning,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
            }

            // Edit Profile Button
            Button(
                onClick = onEditProfile,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Edit Profile", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ProfileOverviewTab(
    user: UserProfileData,
    isDark: Boolean,
    onToggleDarkMode: () -> Unit,
    onNavigateDashboard: () -> Unit,
    onNavigateSettings: () -> Unit,
    onSignOut: () -> Unit,
) {
    val colors = WqTheme.colors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Bio Card
        if (!user.bio.isNullOrBlank()) {
            WqCard {
                Text("ABOUT & BIOGRAPHY", color = colors.subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(user.bio, color = colors.fg, fontSize = 12.sp, lineHeight = 16.sp)
            }
        }

        // Specializations / Sectors Chips
        if (user.specializationsList.isNotEmpty()) {
            WqCard {
                Text("SPECIALIZATIONS & SECTORS", color = colors.subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    user.specializationsList.forEach { tag ->
                        WqPill(text = tag, tint = colors.accent)
                    }
                }
            }
        }

        // Quick Links & Account Actions
        WqCard {
            Text("ACCOUNT ACTIONS", color = colors.subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))

            ActionRowItem(
                icon = Icons.Outlined.Dashboard,
                title = "Investor Dashboard",
                subtitle = "View portfolio performance, wallet & positions",
                onClick = onNavigateDashboard,
            )
            HorizontalDivider(color = colors.border, thickness = 1.dp)

            ActionRowItem(
                icon = Icons.Outlined.Settings,
                title = "Settings & Connections",
                subtitle = "Devtunnels backend URLs, theme & parameters",
                onClick = onNavigateSettings,
            )
            HorizontalDivider(color = colors.border, thickness = 1.dp)

            ActionRowItem(
                icon = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                title = if (isDark) "Light Mode" else "Dark Mode",
                subtitle = "Switch between light and dark appearance",
                onClick = onToggleDarkMode,
            )
            HorizontalDivider(color = colors.border, thickness = 1.dp)

            ActionRowItem(
                icon = Icons.AutoMirrored.Outlined.Logout,
                title = "Sign Out",
                subtitle = "Clear on-device identity and remote session",
                isDestructive = true,
                onClick = onSignOut,
            )
        }
    }
}

@Composable
private fun ActionRowItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = WqTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isDestructive) colors.destructive else colors.accent,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (isDestructive) colors.destructive else colors.fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                color = colors.muted,
                fontSize = 10.sp,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
            contentDescription = null,
            tint = colors.subtle,
            modifier = Modifier.size(14.dp),
        )
    }
}

@Composable
private fun ProfileActivityTab(activities: List<UserSessionActivity>) {
    val colors = WqTheme.colors

    if (activities.isEmpty()) {
        WqEmptyMessage(text = "No recent account activity logged.")
    } else {
        WqCard {
            Text("RECENT ACCOUNT ACTIVITY LOG", color = colors.subtle, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            activities.forEachIndexed { index, act ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = act.action.ifBlank { "ACCOUNT_ACTIVITY" },
                            color = colors.fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${act.ipAddress} • ${act.userAgent}",
                            color = colors.muted,
                            fontSize = 10.sp,
                        )
                    }
                    Text(
                        text = act.createdAt.takeIf { it.isNotBlank() } ?: "recently",
                        color = colors.subtle,
                        fontSize = 9.sp,
                    )
                }
                if (index != activities.lastIndex) {
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            }
        }
    }
}

@Composable
private fun ProfileSessionsTab(
    sessions: List<UserDeviceSession>,
    onRevoke: (String) -> Unit,
) {
    val colors = WqTheme.colors

    if (sessions.isEmpty()) {
        WqEmptyMessage(text = "No device session information retrieved.")
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            sessions.forEach { sess ->
                WqCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = if (sess.isCurrent) colors.accent else colors.muted,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = sess.deviceName.ifBlank { "Device Session" },
                                    color = colors.fg,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (sess.isCurrent) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    WqPill(text = "CURRENT", tint = colors.accent)
                                }
                            }
                            Text(
                                text = "IP: ${sess.ipAddress} • Active: ${sess.lastActiveAt.ifBlank { "Now" }}",
                                color = colors.muted,
                                fontSize = 10.sp,
                            )
                        }

                        if (!sess.isCurrent) {
                            OutlinedButton(
                                onClick = { onRevoke(sess.effectiveSessionId) },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = colors.destructive,
                                ),
                            ) {
                                Text("Revoke", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileBottomSheet(
    user: UserProfileData,
    onDismiss: () -> Unit,
    onSave: (UpdateProfileRequest) -> Unit,
) {
    val colors = WqTheme.colors

    var displayName by remember { mutableStateOf(user.effectiveDisplayName) }
    var username by remember { mutableStateOf(user.effectiveUsername) }
    var headline by remember { mutableStateOf(user.headline.orEmpty()) }
    var bio by remember { mutableStateOf(user.bio.orEmpty()) }
    var specializations by remember { mutableStateOf(user.specializations.orEmpty()) }
    var location by remember { mutableStateOf(user.location.orEmpty()) }
    var website by remember { mutableStateOf(user.website.orEmpty()) }
    var twitterUrl by remember { mutableStateOf(user.twitterUrl.orEmpty()) }
    var linkedinUrl by remember { mutableStateOf(user.linkedinUrl.orEmpty()) }
    var githubUrl by remember { mutableStateOf(user.githubUrl.orEmpty()) }
    var primaryRole by remember { mutableStateOf(user.effectiveRole) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.fg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(550.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Edit Profile & Public Identity",
                color = colors.fg,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("Username", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = headline,
                onValueChange = { headline = it },
                label = { Text("Headline", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it },
                label = { Text("Biography", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
            )

            OutlinedTextField(
                value = specializations,
                onValueChange = { specializations = it },
                label = { Text("Specializations (comma-separated)", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Location", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            Text("Primary Role", color = colors.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("INVESTOR", "FOUNDER", "CORPORATE").forEach { r ->
                    WqFilterChip(
                        text = r,
                        selected = primaryRole.equals(r, ignoreCase = true),
                        onClick = { primaryRole = r },
                    )
                }
            }

            OutlinedTextField(
                value = website,
                onValueChange = { website = it },
                label = { Text("Website URL", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = linkedinUrl,
                onValueChange = { linkedinUrl = it },
                label = { Text("LinkedIn URL", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = githubUrl,
                onValueChange = { githubUrl = it },
                label = { Text("GitHub URL", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            OutlinedTextField(
                value = twitterUrl,
                onValueChange = { twitterUrl = it },
                label = { Text("Twitter / X URL", fontSize = 11.sp) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = {
                    val req = UpdateProfileRequest(
                        displayName = displayName.trim(),
                        username = username.trim(),
                        headline = headline.trim(),
                        bio = bio.trim(),
                        specializations = specializations.trim(),
                        location = location.trim(),
                        website = website.trim(),
                        twitterUrl = twitterUrl.trim(),
                        linkedinUrl = linkedinUrl.trim(),
                        githubUrl = githubUrl.trim(),
                        primaryRole = primaryRole,
                    )
                    onSave(req)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent,
                ),
            ) {
                Text("Save Profile Changes", fontWeight = FontWeight.Bold)
            }
        }
    }
}
