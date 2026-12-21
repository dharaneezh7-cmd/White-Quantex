package com.whitequantex.app.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.ui.components.MonogramAvatar
import com.whitequantex.app.ui.components.VerificationBadge
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSectionLabel
import com.whitequantex.app.ui.components.humanizeRole
import com.whitequantex.app.ui.components.initialsOf
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

@Composable
fun SettingsScreen(
    viewModel: WqMainViewModel,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val session by viewModel.session.collectAsStateWithLifecycle()
    val darkTheme by viewModel.darkTheme.collectAsStateWithLifecycle()
    val springBaseUrl by viewModel.springBaseUrl.collectAsStateWithLifecycle()
    val nodeBaseUrl by viewModel.nodeBaseUrl.collectAsStateWithLifecycle()

    var springInput by rememberSaveable { mutableStateOf(springBaseUrl) }
    var nodeInput by rememberSaveable { mutableStateOf(nodeBaseUrl) }

    LaunchedEffect(springBaseUrl) { springInput = springBaseUrl }
    LaunchedEffect(nodeBaseUrl) { nodeInput = nodeBaseUrl }

    val displayName = session?.displayName?.takeIf { it.isNotBlank() }
        ?: session?.username?.takeIf { it.isNotBlank() }
        ?: "Offline Guest"

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            Text(
                text = "Profile & Settings",
                color = colors.fg,
                fontSize = 21.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = "Identity, appearance and backend endpoints.",
                color = colors.muted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        WqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonogramAvatar(
                    colorHex = "#0F766E",
                    label = initialsOf(displayName),
                    size = 50.dp,
                    textSize = 14.sp,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = displayName,
                            color = colors.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (session != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            VerificationBadge(level = session?.verificationLevel ?: "NONE")
                        }
                    }
                    Text(
                        text = session?.email?.takeIf { it.isNotBlank() } ?: "Not signed in",
                        color = colors.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        WqPill(
                            text = humanizeRole(session?.role ?: "INVESTOR"),
                            tint = colors.accent,
                        )
                        WqPill(
                            text = session?.accountType ?: "INDIVIDUAL",
                            tint = colors.info,
                        )
                    }
                }
            }
        }

        WqSectionLabel(text = "Appearance")
        WqCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (darkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (darkTheme) "Dark theme" else "Light theme",
                        color = colors.fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Saved automatically and restored on launch.",
                        color = colors.muted,
                        fontSize = 10.sp,
                    )
                }
                Switch(
                    checked = darkTheme,
                    onCheckedChange = { enabled ->
                        if (enabled != darkTheme) viewModel.toggleDarkMode()
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent,
                        checkedBorderColor = colors.accent,
                        uncheckedThumbColor = colors.muted,
                        uncheckedTrackColor = colors.elevated,
                        uncheckedBorderColor = colors.borderStrong,
                    ),
                )
            }
        }

        WqSectionLabel(text = "Backend Endpoints")
        WqCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Dns,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Live API base URLs",
                        color = colors.fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                ServerField(
                    value = springInput,
                    onValueChange = { springInput = it },
                    label = "Spring Boot Base URL",
                    hint = "http://10.0.2.2:8080/api/",
                )
                ServerField(
                    value = nodeInput,
                    onValueChange = { nodeInput = it },
                    label = "Node.js Base URL",
                    hint = "http://10.0.2.2:3001/api/",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.updateServerUrls(springInput, nodeInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent,
                        ),
                    ) {
                        Text(text = "Save Endpoints", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = {
                            springInput = springBaseUrl
                            nodeInput = nodeBaseUrl
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp),
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(
                            text = "Reset",
                            color = colors.fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Text(
                    text = "Android emulators reach your machine through 10.0.2.2. Physical devices need the LAN IP.",
                    color = colors.subtle,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        WqSectionLabel(text = "Session")
        WqCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.elevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Person,
                            contentDescription = null,
                            tint = colors.muted,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (session != null) "Signed in on this device" else "No active session",
                            color = colors.fg,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Token and profile are stored in encrypted app preferences.",
                            color = colors.muted,
                            fontSize = 10.sp,
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        viewModel.signOut()
                        onSignedOut()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        colors.destructive.copy(alpha = 0.45f),
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.destructive,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Sign Out", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Text(
            text = "White Quantex Android • dual-mode Investment & Community shell",
            color = colors.subtle,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun ServerField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    hint: String,
) {
    val colors = WqTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(text = label, color = colors.muted, fontSize = 11.sp) },
        placeholder = { Text(text = hint, color = colors.subtle, fontSize = 11.sp) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        textStyle = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.fg,
            unfocusedTextColor = colors.fg,
            focusedContainerColor = colors.elevated,
            unfocusedContainerColor = colors.elevated,
            cursorColor = colors.accent,
            focusedBorderColor = colors.accent.copy(alpha = 0.6f),
            unfocusedBorderColor = colors.border,
            focusedLabelColor = colors.accent,
            unfocusedLabelColor = colors.muted,
            focusedPlaceholderColor = colors.subtle,
            unfocusedPlaceholderColor = colors.subtle,
        ),
    )
}
