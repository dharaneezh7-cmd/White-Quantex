package com.whitequantex.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.whitequantex.app.ui.theme.WqTheme
import java.util.Locale
import kotlin.math.abs

// ─────────────────────────────────────────────────────────────────────────────
// Formatting helpers
// ─────────────────────────────────────────────────────────────────────────────

/** Parses `#RRGGBB` / `#AARRGGBB` logo colours from the API, falling back safely. */
fun parseHexColor(hex: String, fallback: Color = Color(0xFF00D09C)): Color {
    val cleaned = hex.trim().removePrefix("#")
    if (cleaned.isEmpty()) return fallback
    return runCatching {
        when (cleaned.length) {
            6 -> Color(0xFF000000L or cleaned.toLong(16))
            8 -> Color(cleaned.toLong(16))
            else -> fallback
        }
    }.getOrDefault(fallback)
}

fun formatMoney(value: Double, symbol: String = "₹"): String =
    symbol + String.format(Locale.US, "%,.2f", value)

fun formatCompactMoney(value: Double, symbol: String = "₹"): String =
    symbol + String.format(Locale.US, "%,.0f", value)

fun formatPercent(value: Double, positive: Boolean = value >= 0.0): String {
    val sign = if (positive) "+" else "-"
    return sign + String.format(Locale.US, "%.2f", abs(value)) + "%"
}

fun formatQuantity(value: Int): String = String.format(Locale.US, "%,d", value)

fun initialsOf(name: String): String {
    val parts = name.trim().split(" ").filter { it.isNotBlank() }
    val letters = parts.mapNotNull { it.firstOrNull() }.take(2)
    return if (letters.isEmpty()) "WQ" else letters.joinToString("").uppercase()
}

fun humanizeRole(role: String): String = when (role.uppercase()) {
    "PORTFOLIO_MANAGER" -> "Portfolio Manager"
    "RESEARCH_DIRECTOR" -> "Research Director"
    "FOUNDER" -> "Founder"
    "ANALYST" -> "Analyst"
    "ADVISOR" -> "Advisor"
    "INVESTOR" -> "Investor"
    else -> role.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
}

fun verificationTier(level: String): String = when (level.uppercase()) {
    "TIER_3" -> "Tier 3 Verified"
    "TIER_2" -> "Tier 2 Verified"
    "TIER_1" -> "Tier 1 Verified"
    else -> "Member"
}

// ─────────────────────────────────────────────────────────────────────────────
// Primitives
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MonogramAvatar(
    colorHex: String,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    textSize: TextUnit = 12.sp,
) {
    val colors = WqTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(parseHexColor(colorHex))
            .border(2.dp, colors.border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label.take(2).uppercase(),
            color = Color.White,
            fontSize = textSize,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            letterSpacing = (-0.3).sp,
        )
    }
}

@Composable
fun WqPill(
    text: String,
    tint: Color = WqTheme.colors.accent,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tint.copy(alpha = 0.12f))
            .border(1.dp, tint.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun WqFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = if (selected) colors.accentSubtle else colors.surface,
        contentColor = if (selected) colors.accent else colors.muted,
        border = BorderStroke(
            1.dp,
            if (selected) colors.accent.copy(alpha = 0.45f) else colors.border,
        ),
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
fun WqSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = colors.subtle, fontSize = 13.sp) },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
        },
        trailingIcon = if (value.isNotBlank()) {
            {
                IconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear search",
                        tint = colors.muted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        } else {
            null
        },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = colors.fg,
            unfocusedTextColor = colors.fg,
            focusedContainerColor = colors.elevated,
            unfocusedContainerColor = colors.elevated,
            cursorColor = colors.accent,
            focusedBorderColor = colors.accent.copy(alpha = 0.6f),
            unfocusedBorderColor = colors.border,
            focusedPlaceholderColor = colors.subtle,
            unfocusedPlaceholderColor = colors.subtle,
        ),
    )
}

@Composable
fun VerificationBadge(
    level: String,
    modifier: Modifier = Modifier,
    showLabel: Boolean = false,
) {
    val colors = WqTheme.colors
    val tint = if (level.uppercase() == "NONE") colors.subtle else colors.info
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            imageVector = Icons.Outlined.Verified,
            contentDescription = verificationTier(level),
            tint = tint,
            modifier = Modifier.size(13.dp),
        )
        if (showLabel) {
            Text(
                text = verificationTier(level),
                color = tint,
                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun WqSectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        color = WqTheme.colors.subtle,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = modifier,
    )
}

@Composable
fun WqEmptyMessage(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.elevated)
            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = colors.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun WqSegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = WqTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevated)
            .padding(4.dp),
    ) {
        options.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) colors.surface else Color.Transparent)
                    .clickable { onSelect(index) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (selected) colors.fg else colors.muted,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun WqInfoTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = WqTheme.colors.fg,
) {
    val colors = WqTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(colors.elevated)
            .border(1.dp, colors.border, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = colors.subtle,
            fontSize = 9.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun WqCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = WqTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .border(1.dp, colors.border, RoundedCornerShape(20.dp))
            .padding(14.dp),
    ) {
        content()
    }
}
