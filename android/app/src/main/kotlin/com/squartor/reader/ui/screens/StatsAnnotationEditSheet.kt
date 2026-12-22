package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.ui.glass.AppleContinuousRoundedCornerShape
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.GlassSceneBackdrop

@Composable
internal fun StatsAnnotationEditSheet(
    editingItem: StatsAnnotationWallItem?,
    existingAnnotation: ReaderAnnotation?,
    palette: AppPalette,
    isDark: Boolean,
    backdrop: GlassSceneBackdrop?,
    onDismiss: () -> Unit,
    onSaveBookmarkTitle: (StatsAnnotationWallItem, String?) -> Unit,
    onSaveAnnotation: (ReaderAnnotation) -> Unit,
) {
    var retainedItem by remember { mutableStateOf<StatsAnnotationWallItem?>(null) }
    var retainedExisting by remember { mutableStateOf<ReaderAnnotation?>(null) }
    if (editingItem != null) {
        retainedItem = editingItem
        retainedExisting = existingAnnotation
    }

    LiquidGlassSheet(
        visible = editingItem != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 68f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
    ) {
        val item = retainedItem ?: return@LiquidGlassSheet
        val existing = retainedExisting
        val isBookmark = item.kind == StatsAnnotationItemKind.Bookmark
        var textValue by remember(item.key, editingItem != null) {
            mutableStateOf(
                if (isBookmark) {
                    item.customTitle.orEmpty()
                } else {
                    item.noteText.orEmpty()
                },
            )
        }
        val initialColorArgb = remember(item.key, existing, editingItem != null) {
            existing?.colorArgb
                ?: item.highlightColorArgb
                ?: item.highlightColorIndex?.let { STATS_HIGHLIGHT_SWATCHES.getOrNull(it)?.argb }
                ?: STATS_HIGHLIGHT_SWATCHES.first().argb
        }
        var selectedColorArgb by remember(item.key, editingItem != null) { mutableIntStateOf(initialColorArgb) }
        var inputFocused by remember(item.key, editingItem != null) { mutableStateOf(false) }

        val isLight = !isDark
        val primaryText = if (isDark) Color(0xFFF5F6FA) else Color(0xFF14161F)
        val secondaryText = if (isDark) Color(0xFFA8ADBE) else Color(0xFF565B6C)
        val trayBg = if (isLight) Color.White else Color(0xFF1F2026).copy(alpha = 0.92f)
        val neutralOrbBg = if (isLight) Color.White else Color(0xFF26272E).copy(alpha = 0.88f)
        val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
        val selectionColors = remember(accent) {
            TextSelectionColors(
                handleColor = accent,
                backgroundColor = accent.copy(alpha = 0.24f),
            )
        }
        val submitSave = {
            if (isBookmark) {
                onSaveBookmarkTitle(item, textValue.trim().takeIf { it.isNotEmpty() })
            } else {
                val cleanedNote = textValue.trim().takeIf { it.isNotEmpty() }
                val base = existing ?: ReaderAnnotation(
                    id = item.id,
                    bookId = item.book.id,
                    chapterIndex = item.chapterIndex,
                    startCharOffset = item.charOffset,
                    endCharOffset = item.charOffset + item.excerptText.length,
                    quoteText = item.excerptText,
                    createdAtMillis = item.createdAtMillis,
                )
                onSaveAnnotation(
                    base.copy(
                        colorArgb = selectedColorArgb,
                        noteText = cleanedNote,
                        updatedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
        }

        // Apple iOS 26 three-part sheet header ([ × ]  Title  [ 保存 ]) per UI_DESIGN_SPEC §2.1
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                        contentDescription = "取消",
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "取消",
                    tint = primaryText.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp),
                )
            }

            Text(
                text = if (isBookmark) "编辑书签名称" else "编辑标注",
                color = primaryText,
                style = opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .glassPressable(
                        onClick = submitSave,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = true,
                        contentDescription = "保存",
                    )
                    .clip(CircleShape)
                    .background(palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f))
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = "保存",
                    color = Color.White,
                    style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        if (!isBookmark) {
            Spacer(modifier = Modifier.height(14.dp))
            // Solid L1 Inset Grouped card (0 stroke) for excerpt preview + highlight swatch picker
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppleContinuousRoundedCornerShape(18.dp))
                    .background(trayBg)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                if (item.excerptText.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(Color(selectedColorArgb)),
                        )
                        Spacer(modifier = Modifier.width(9.dp))
                        Text(
                            text = item.excerptText,
                            color = secondaryText,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    STATS_HIGHLIGHT_SWATCHES.forEach { swatch ->
                        val picked = selectedColorArgb == swatch.argb
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(swatch.argb))
                                .then(
                                    if (picked) {
                                        Modifier.border(2.dp, primaryText.copy(alpha = 0.85f), CircleShape)
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { selectedColorArgb = swatch.argb },
                                ),
                        ) {
                            if (picked) {
                                Icon(
                                    imageVector = SquartorIcons.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        // Solid high-contrast 0-stroke input tray (1dp primary focus ring + built-in 24dp clear button)
        val inputShape = AppleContinuousRoundedCornerShape(18.dp)
        Row(
            verticalAlignment = if (isBookmark) Alignment.CenterVertically else Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .clip(inputShape)
                .background(trayBg)
                .then(
                    if (inputFocused) {
                        Modifier.border(1.dp, palette.primary.copy(alpha = 0.85f), inputShape)
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (textValue.isEmpty()) {
                    Text(
                        text = if (isBookmark) {
                            item.chapterTitle.ifBlank { "第 ${item.chapterIndex + 1} 章" }
                        } else {
                            "输入想法或笔记（留空则仅保留划线）"
                        },
                        color = secondaryText.copy(alpha = 0.62f),
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        maxLines = if (isBookmark) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current, platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                }
                CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                    BasicTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        singleLine = isBookmark,
                        maxLines = if (isBookmark) 1 else 5,
                        cursorBrush = SolidColor(palette.primary),
                        textStyle = TextStyle(
                            fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                            color = primaryText,
                            fontSize = 14.5.sp,
                            lineHeight = 21.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { inputFocused = it.isFocused },
                    )
                }
            }
            if (textValue.isNotEmpty()) {
                Spacer(modifier = Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(primaryText.copy(alpha = if (isLight) 0.10f else 0.14f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { textValue = "" },
                        ),
                ) {
                    Icon(
                        imageVector = SquartorIcons.Close,
                        contentDescription = "清空",
                        tint = secondaryText,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}
