package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import android.webkit.WebView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoLoginField
import com.squartor.reader.ui.theme.SquartorSurfaces

@Composable
internal fun LegadoLoginSegmentedPill(
    selectedTab: LegadoLoginTab,
    onSelectTab: (LegadoLoginTab) -> Unit,
    palette: AppPalette,
    @Suppress("UNUSED_PARAMETER") accent: Color,
) {
    val isDark = !palette.isLight
    val trackBg = if (isDark) SquartorSurfaces.SegmentedTrackDark else SquartorSurfaces.SegmentedTrackLight
    val thumbBg = if (isDark) Color(0xFF636366) else Color.White
    val selectedInk = if (isDark) Color.White else Color(0xFF1C1C1E)
    val unselectedInk = if (isDark) Color(0xFFEBEBF5).copy(alpha = 0.60f) else Color(0xFF3C3C43).copy(alpha = 0.60f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
    ) {
        val halfWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selectedTab == LegadoLoginTab.Form) 0.dp else halfWidth,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
            label = "legadoLoginSegThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(halfWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(thumbBg),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            val formSelected = selectedTab == LegadoLoginTab.Form
            val formColor by animateColorAsState(
                targetValue = if (formSelected) selectedInk else unselectedInk,
                animationSpec = tween(180),
                label = "legadoSegFormColor",
            )
            val webColor by animateColorAsState(
                targetValue = if (!formSelected) selectedInk else unselectedInk,
                animationSpec = tween(180),
                label = "legadoSegWebColor",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectTab(LegadoLoginTab.Form) },
            ) {
                Text(
                    text = "账号登录",
                    color = formColor,
                    fontSize = 13.sp,
                    fontWeight = if (formSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectTab(LegadoLoginTab.WebView) },
            ) {
                Text(
                    text = "网页 / Cookie",
                    color = webColor,
                    fontSize = 13.sp,
                    fontWeight = if (!formSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun LegadoLoginInputSlot(
    field: LegadoLoginField,
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    fieldBg: Color,
    accent: Color,
    isPassword: Boolean,
) {
    val isLight = palette.isLight
    var passwordVisible by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(fieldBg)
            .padding(horizontal = 15.dp, vertical = 12.dp),
    ) {
        Text(
            text = field.name,
            color = palette.muted.copy(alpha = 0.82f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(end = 12.dp),
        )
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "输入${field.name}",
                    color = palette.muted.copy(alpha = 0.58f),
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (isPassword && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                textStyle = TextStyle(
                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (isPassword) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { passwordVisible = !passwordVisible },
            ) {
                Icon(
                    imageVector = if (passwordVisible) SquartorIcons.VisibilityOff else SquartorIcons.Visibility,
                    contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                    tint = palette.text.copy(alpha = 0.56f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (value.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onValueChange("") },
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "清空${field.name}",
                    tint = palette.text.copy(alpha = 0.58f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
