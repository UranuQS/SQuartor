package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorZLayer

/**
 * Root-mounted Liquid Glass sheets for Light Novel source login & domain editing so they always
 * sit above the pushed secondary subpages with full backdrop refraction.
 */
@Composable
internal fun SettingsNovelSourceModalsHost(
    repo: LegadoSourceRepository,
    loginTargetSource: LegadoBookSource?,
    editUrlTargetSource: LegadoBookSource?,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    onSourceUrlUpdated: (LegadoBookSource) -> Unit,
    onLoginSuccess: (String) -> Unit,
    onLoginStateCleared: () -> Unit,
    onDismissLogin: () -> Unit,
    onSaveEditedUrl: (LegadoBookSource, String) -> Unit,
    onDismissEditUrl: () -> Unit,
) {
    LegadoSourceLoginDialog(
        visible = loginTargetSource != null,
        source = loginTargetSource,
        repo = repo,
        palette = palette,
        backdrop = backdrop,
        onSourceUrlUpdated = onSourceUrlUpdated,
        onLoginSuccess = onLoginSuccess,
        onLoginStateCleared = onLoginStateCleared,
        onDismiss = onDismissLogin,
    )

    LegadoSourceUrlEditSheet(
        visible = editUrlTargetSource != null,
        source = editUrlTargetSource,
        palette = palette,
        backdrop = backdrop,
        onSave = onSaveEditedUrl,
        onDismiss = onDismissEditUrl,
    )
}

@Composable
private fun LegadoSourceUrlEditSheet(
    visible: Boolean,
    source: LegadoBookSource?,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    onSave: (LegadoBookSource, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val isLight = palette.isLight
    val accent = resolveAppleCrispAccentInk(palette, !isLight)
    val solidAccentFill = resolveAppleSolidAccentFill(palette, !isLight)
    val insetShape = RoundedCornerShape(SquartorRadius.InsetGroup)
    var retained by remember { mutableStateOf<LegadoBookSource?>(null) }
    if (source != null) retained = source
    val target = source ?: retained
    var urlDraft by remember(target?.bookSourceUrl, visible) {
        mutableStateOf(target?.bookSourceUrl.orEmpty())
    }
    val canSave = target != null && urlDraft.trim().let {
        (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) && it.length > 10
    }

    LiquidGlassSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = SquartorZLayer.RootModal,
        bottomPadding = 14.dp,
        showGrabber = true,
        horizontalPadding = SquartorSpacing.ScreenHorizontal,
        verticalPadding = 14.dp,
    ) {
        val active = target ?: return@LiquidGlassSheet
        val saveBg by animateColorAsState(
            targetValue = if (canSave) {
                solidAccentFill
            } else {
                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
            },
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "editSourceUrlSaveBg",
        )
        val saveInk by animateColorAsState(
            targetValue = if (canSave) {
                com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill)
            } else {
                palette.text.copy(alpha = SquartorSurfaces.DisabledAlpha)
            },
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "editSourceUrlSaveInk",
        )
        SettingsSheetHeaderBar(
            title = "修改源地址",
            palette = palette,
            onDismiss = onDismiss,
            trailingContent = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(SquartorDimensions.SheetActionOrbSize)
                        .clip(CircleShape)
                        .background(saveBg)
                        .settingsSolidRowPressFeedback(
                            enabled = canSave,
                            palette = palette,
                            tintOnPress = false,
                            onClick = { onSave(active, urlDraft.trim()) },
                        )
                        .padding(horizontal = 14.dp),
                ) {
                    Text(
                        text = "保存",
                        color = saveInk,
                        style = opticalCenteredButtonTextStyle(SquartorTypography.Subhead.fontSize, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            },
        )

        Text(
            text = "为「${active.bookSourceName}」指定可用镜像域名（http:// 或 https:// 开头），保存后将自动同步替换规则、请求头与已收藏书籍中的旧域名。",
            color = palette.muted,
            style = SquartorTypography.Caption,
            modifier = Modifier.padding(horizontal = 2.dp),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = SquartorDimensions.RowCompact)
                .clip(insetShape)
                .background(SquartorSurfaces.insetCard(isLight), insetShape)
                .padding(horizontal = SquartorSpacing.Md, vertical = SquartorSpacing.Sm),
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f),
            ) {
                if (urlDraft.isEmpty()) {
                    Text(
                        text = "https://example.com",
                        color = palette.muted.copy(alpha = 0.56f),
                        style = SquartorTypography.Body,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    singleLine = true,
                    textStyle = SquartorTypography.Body.copy(
                        color = palette.text,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (canSave) onSave(active, urlDraft.trim())
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (urlDraft.isNotEmpty()) {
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
                        ) { urlDraft = "" },
                ) {
                    Icon(
                        imageVector = SquartorIcons.Close,
                        contentDescription = "清空",
                        tint = palette.text.copy(alpha = 0.58f),
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}
