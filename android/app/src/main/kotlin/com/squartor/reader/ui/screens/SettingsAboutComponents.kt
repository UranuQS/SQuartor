package com.squartor.reader.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography

@Composable
internal fun AboutIconDetailRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    @Suppress("UNUSED_PARAMETER") badgeContainerColor: Color,
    badgeIconTint: Color,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .settingsSolidRowPressFeedback(
                enabled = true,
                palette = palette,
                scaleOnPress = false,
                tintOnPress = true,
                onClick = onClick,
            )
            .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeIconTint,
                modifier = Modifier.size(21.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = palette.text,
                style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = SquartorIcons.ChevronRight,
            contentDescription = null,
            tint = settingsChevronTint(palette),
            modifier = Modifier.size(SquartorIconSizes.Menu),
        )
    }
}

/**
 * Three-part Liquid Glass sheet header:
 * Left: `34.dp` neutral circular `[×]` | Center: `SheetTitle` | Right: optional `34.dp` action pill.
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
    val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.06f) else SquartorSurfaces.InsetOrbDark
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SquartorDimensions.SheetTopBarHeight),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(SquartorDimensions.SheetActionOrbSize)
                .clip(CircleShape)
                .background(neutralOrbBg)
                .settingsSolidRowPressFeedback(
                    enabled = true,
                    palette = palette,
                    tintOnPress = false,
                    onClick = onClose,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = SquartorIcons.Close,
                contentDescription = "关闭",
                tint = palette.text,
                modifier = Modifier.size(SquartorIconSizes.Inline),
            )
        }

        Text(
            text = title,
            color = palette.text,
            style = opticalCenteredButtonTextStyle(SquartorTypography.SheetTitle.fontSize, FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center),
        )

        if (trailingLabel != null && onTrailingClick != null) {
            val trailingBg by animateColorAsState(
                targetValue = if (trailingIsPrimary) {
                    accentColor
                } else {
                    if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f)
                },
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "aboutSheetTrailingBg",
            )
            val trailingInk by animateColorAsState(
                targetValue = if (trailingIsPrimary) {
                    com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(accentColor)
                } else {
                    palette.accentText
                },
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "aboutSheetTrailingInk",
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(SquartorDimensions.SheetActionOrbSize)
                    .clip(CircleShape)
                    .background(trailingBg)
                    .settingsSolidRowPressFeedback(
                        enabled = true,
                        palette = palette,
                        tintOnPress = !trailingIsPrimary,
                        onClick = onTrailingClick,
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = trailingLabel,
                    transitionSpec = {
                        fadeIn(tween(durationMillis = 160, easing = FastOutSlowInEasing))
                            .togetherWith(fadeOut(tween(durationMillis = 120, easing = FastOutSlowInEasing)))
                            .using(
                                SizeTransform(
                                    clip = false,
                                    sizeAnimationSpec = { _, _ -> spring(dampingRatio = 0.90f, stiffness = 400f) },
                                ),
                            )
                    },
                    label = "aboutSheetTrailingLabel",
                ) { labelText ->
                    Text(
                        text = labelText,
                        color = trailingInk,
                        style = opticalCenteredButtonTextStyle(SquartorTypography.Subhead.fontSize, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun AboutSubPageActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    palette: AppPalette,
    accentColor: Color,
    @Suppress("UNUSED_PARAMETER") badgeBg: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .settingsSolidRowPressFeedback(
                enabled = true,
                palette = palette,
                scaleOnPress = false,
                tintOnPress = true,
                onClick = onClick,
            )
            .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(modifier = Modifier.width(SquartorSpacing.Sm))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                color = palette.text,
                style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = settingsSecondaryTextColor(palette),
                    style = SquartorTypography.Caption,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = SquartorIcons.ChevronRight,
            contentDescription = null,
            tint = settingsChevronTint(palette),
            modifier = Modifier.size(SquartorIconSizes.Menu),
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
