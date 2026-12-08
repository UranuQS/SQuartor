package com.squartor.reader.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle


@Composable
internal fun AboutIconDetailRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeContainerColor: Color,
    badgeIconTint: Color,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(badgeContainerColor),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeIconTint,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.muted.copy(alpha = 0.62f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
internal fun AboutCleanTextRow(
    title: String,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = palette.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.muted.copy(alpha = 0.65f),
            modifier = Modifier.size(19.dp),
        )
    }
}

/**
 * Apple iOS 26 Three-Part Bottom Sheet Header (strictly matching docs/UI_DESIGN_SPEC.md §1):
 * Left: 34.dp circular neutral glass [×] | Center: 17.sp Bold title | Right: optional 34.dp pill.
 */
@Composable
internal fun AboutIos26SheetHeader(
    title: String,
    palette: AppPalette,
    accentColor: Color,
    onClose: () -> Unit,
    trailingLabel: String? = null,
    trailingIsPrimary: Boolean = false,
    onTrailingClick: (() -> Unit)? = null,
) {
    val isLight = palette.isLight
    val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(34.dp)
                .glassPressable(
                    onClick = onClose,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = !isLight,
                )
                .clip(CircleShape)
                .background(neutralOrbBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "关闭",
                tint = palette.text.copy(alpha = 0.78f),
                modifier = Modifier.size(16.dp),
            )
        }

        Text(
            text = title,
            color = palette.text,
            style = opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center),
        )

        if (trailingLabel != null && onTrailingClick != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .glassPressable(
                        onClick = onTrailingClick,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !isLight,
                    )
                    .clip(CircleShape)
                    .background(
                        if (trailingIsPrimary) {
                            accentColor.copy(alpha = if (isLight) 0.94f else 0.90f)
                        } else {
                            accentColor.copy(alpha = if (isLight) 0.12f else 0.18f)
                        },
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = trailingLabel,
                    color = if (trailingIsPrimary) Color.White else accentColor,
                    style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun AboutSubPageActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    palette: AppPalette,
    accentColor: Color,
    badgeBg: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.muted.copy(alpha = 0.65f),
            modifier = Modifier.size(19.dp),
        )
    }
}

internal fun formatReleaseMarkdown(
    raw: String,
    textColor: Color,
    accentColor: Color,
) = buildAnnotatedString {
    val bodyColor = textColor.copy(alpha = 0.84f)
    val lines = raw.replace("\r\n", "\n").lines()
    lines.forEachIndexed { index, rawLine ->
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) {
            if (index > 0 && index < lines.lastIndex) append("\n")
            return@forEachIndexed
        }
        if (length > 0 && !toString().endsWith("\n")) {
            append("\n")
        }
        when {
            trimmed.startsWith("#") -> {
                val heading = trimmed.trimStart('#').trim()
                if (length > 0 && !toString().endsWith("\n\n")) {
                    append("\n")
                }
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                    append(heading)
                }
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                    append("• ")
                }
                appendInlineBold(trimmed.drop(2).trim(), textColor, bodyColor)
            }
            else -> {
                appendInlineBold(trimmed, textColor, bodyColor)
            }
        }
    }
}

internal fun androidx.compose.ui.text.AnnotatedString.Builder.appendInlineBold(
    line: String,
    boldColor: Color,
    bodyColor: Color,
) {
    var cursor = 0
    while (cursor < line.length) {
        val start = line.indexOf("**", cursor)
        if (start < 0) {
            withStyle(SpanStyle(color = bodyColor)) {
                append(line.substring(cursor).replace("`", ""))
            }
            break
        }
        if (start > cursor) {
            withStyle(SpanStyle(color = bodyColor)) {
                append(line.substring(cursor, start).replace("`", ""))
            }
        }
        val end = line.indexOf("**", start + 2)
        if (end < 0) {
            withStyle(SpanStyle(color = bodyColor)) {
                append(line.substring(start + 2).replace("`", ""))
            }
            break
        }
        withStyle(SpanStyle(color = boldColor, fontWeight = FontWeight.SemiBold)) {
            append(line.substring(start + 2, end).replace("`", ""))
        }
        cursor = end + 2
    }
}
