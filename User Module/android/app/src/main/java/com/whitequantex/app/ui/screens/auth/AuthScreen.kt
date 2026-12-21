package com.whitequantex.app.ui.screens.auth

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.whitequantex.app.ui.components.WqCard
import com.whitequantex.app.ui.components.WqFilterChip
import com.whitequantex.app.ui.components.WqPill
import com.whitequantex.app.ui.components.WqSegmentedTabs
import com.whitequantex.app.ui.theme.WqTheme
import com.whitequantex.app.ui.viewmodel.AuthMode
import com.whitequantex.app.ui.viewmodel.WqMainViewModel

@Composable
fun AuthScreen(
    viewModel: WqMainViewModel,
    onAuthenticated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    val auth by viewModel.auth.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()
    val signingIn = auth.mode == AuthMode.SIGN_IN

    LaunchedEffect(session) {
        if (session?.hasIdentity == true) onAuthenticated()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.fg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "WQ",
                    color = colors.bg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Black,
                )
            }
            Spacer(modifier = Modifier.size(12.dp))
            Column {
                Text(
                    text = "White Quantex",
                    color = colors.fg,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                )
                Text(
                    text = "Institutional access • private capital",
                    color = colors.muted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Text(
            text = if (signingIn) "Welcome back" else "Create your account",
            color = colors.fg,
            fontSize = 24.sp,
            fontWeight = FontWeight.Black,
        )
        Text(
            text = if (signingIn) {
                "Sign in to sync your watchlist, portfolio and community profile."
            } else {
                "Register to access verified deals, the quant desk and private hubs."
            },
            color = colors.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
        )

        WqSegmentedTabs(
            options = listOf("Sign In", "Register"),
            selectedIndex = if (signingIn) 0 else 1,
            onSelect = { index ->
                viewModel.setAuthMode(if (index == 0) AuthMode.SIGN_IN else AuthMode.REGISTER)
            },
        )

        WqCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!signingIn) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AuthField(
                            value = auth.firstName,
                            onValueChange = viewModel::updateAuthFirstName,
                            label = "First name",
                            modifier = Modifier.weight(1f),
                        )
                        AuthField(
                            value = auth.lastName,
                            onValueChange = viewModel::updateAuthLastName,
                            label = "Last name",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    AuthField(
                        value = auth.username,
                        onValueChange = viewModel::updateAuthUsername,
                        label = "Username (optional)",
                    )
                    Text(
                        text = "I am a…",
                        color = colors.subtle,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("INVESTOR", "FOUNDER").forEach { role ->
                            WqFilterChip(
                                text = role.lowercase().replaceFirstChar { it.uppercase() },
                                selected = auth.role.equals(role, ignoreCase = true),
                                onClick = { viewModel.updateAuthRole(role) },
                            )
                        }
                    }
                }

                AuthField(
                    value = auth.email,
                    onValueChange = viewModel::updateAuthEmail,
                    label = "Email",
                    keyboardType = KeyboardType.Email,
                )
                AuthField(
                    value = auth.password,
                    onValueChange = viewModel::updateAuthPassword,
                    label = "Password",
                    isPassword = true,
                )

                auth.error?.let { message ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.destructive.copy(alpha = 0.1f))
                            .border(
                                1.dp,
                                colors.destructive.copy(alpha = 0.35f),
                                RoundedCornerShape(10.dp),
                            )
                            .padding(10.dp),
                    ) {
                        Text(
                            text = message,
                            color = colors.destructive,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                auth.info?.let { message ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.accentSubtle)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = message,
                            color = colors.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Button(
                    onClick = { if (signingIn) viewModel.login() else viewModel.register() },
                    enabled = !auth.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent,
                        disabledContainerColor = colors.elevated,
                        disabledContentColor = colors.subtle,
                    ),
                ) {
                    if (auth.isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = colors.onAccent,
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                    }
                    Text(
                        text = if (signingIn) "Sign In" else "Create Account",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                // OR Divider
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.border)
                    Text(
                        text = "OR",
                        color = colors.subtle,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f), color = colors.border)
                }

                // ⚡ ONE-CLICK DEMO ACCOUNT ACCESS BUTTON
                OutlinedButton(
                    onClick = { viewModel.demoLogin() },
                    enabled = !auth.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.accent.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = colors.accent,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FlashOn,
                        contentDescription = "One-Click Demo Access",
                        tint = colors.accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "One-Click Demo Access",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = colors.subtle,
                modifier = Modifier.size(12.dp),
            )
            Spacer(modifier = Modifier.size(5.dp))
            Text(
                text = "Sessions are stored securely on-device and synced with Spring Auth.",
                color = colors.subtle,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WqPill(text = "SPRING AUTH", tint = colors.info)
            WqPill(text = "TIERED KYC", tint = colors.accent)
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    isPassword: Boolean = false,
) {
    val colors = WqTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(text = label, color = colors.muted, fontSize = 11.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (isPassword) {
            PasswordVisualTransformation()
        } else {
            androidx.compose.ui.text.input.VisualTransformation.None
        },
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
        ),
    )
}
