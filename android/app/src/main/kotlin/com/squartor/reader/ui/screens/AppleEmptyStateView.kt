package com.squartor.reader.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.appleOpticalTracking
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill

@Immutable
internal data class AppleEmptyStateAction(
    val label: String,
    val icon: ImageVector? = null,
    val onClick: () -> Unit,
)

/**
 * Unified Apple HIG empty-state / zero-results trio:
 * 1. Low-saturation rounded icon badge (`56.dp`, `RoundedCornerShape(16.dp)`)
 * 2. Crisp bold headline with Apple optical tracking + empathetic guidance subtitle
 * 3. Solid 0-stroke pill escape CTA buttons (no hairline boxes or fallback glass borders)
 */
@Composable
internal fun AppleEmptyStateView(
    icon: ImageVector,
    headline: String,
    subtitle: String,
    palette: AppPalette,
    modifier: Modifier = Modifier,
    primaryAction: AppleEmptyStateAction? = null,
    secondaryAction: AppleEmptyStateAction? = null,
    accentOverride: Color = Color.Unspecified,
    iconTintOverride: Color = Color.Unspecified,
) {
    val isLight = palette.isLight
    val iconSurfaceBg = if (isLight) {
        Color.Black.copy(alpha = 0.055f)
    } else {
        Color.White.copy(alpha = 0.09f)
    }
    val iconTint = when {
        iconTintOverride.isSpecified -> iconTintOverride
        accentOverride.isSpecified -> accentOverride
        else -> resolveAppleCrispAccentInk(palette, !isLight)
    }
    val primaryPillBg = if (accentOverride.isSpecified) {
        accentOverride
    } else {
        resolveAppleSolidAccentFill(palette, !isLight)
    }
    val secondaryPillBg = if (isLight) {
        palette.text.copy(alpha = 0.08f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(iconSurfaceBg),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = headline,
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = appleOpticalTracking(17.sp, isCjk = true),
            textAlign = TextAlign.Center,
        )
        if (subtitle.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = palette.text.copy(alpha = if (isLight) 0.58f else 0.66f),
                fontSize = 13.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 280.dp),
            )
        }
        if (primaryAction != null || secondaryAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (primaryAction != null) {
                    val primaryPillInk = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(primaryPillBg)
                    AppleEmptyStatePillButton(
                        action = primaryAction,
                        containerColor = primaryPillBg,
                        contentColor = primaryPillInk,
                        isDarkSurface = primaryPillInk == Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (secondaryAction != null) {
                    AppleEmptyStatePillButton(
                        action = secondaryAction,
                        containerColor = secondaryPillBg,
                        contentColor = palette.text,
                        isDarkSurface = !isLight,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleEmptyStatePillButton(
    action: AppleEmptyStateAction,
    containerColor: Color,
    contentColor: Color,
    isDarkSurface: Boolean,
    fontWeight: FontWeight,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .defaultMinSize(minHeight = 40.dp)
            .glassPressable(
                onClick = action.onClick,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                isDarkSurface = isDarkSurface,
                contentDescription = action.label,
            )
            .clip(CircleShape)
            .background(containerColor)
            .padding(horizontal = 18.dp, vertical = 9.dp),
    ) {
        if (action.icon != null) {
            Icon(
                imageVector = action.icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = action.label,
            color = contentColor,
            fontSize = 13.5.sp,
            fontWeight = fontWeight,
            maxLines = 1,
        )
    }
}
