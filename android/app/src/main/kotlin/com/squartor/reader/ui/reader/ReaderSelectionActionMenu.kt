package com.squartor.reader.ui.reader

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.glassPressable
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay

@Composable
internal fun CompactSelectionBarRow(
    chosenColor: Color,
    hasExisting: Boolean,
    glass: ReaderGlassColors,
    selectedAccent: Color,
    onTapHighlight: () -> Unit,
    onTapNote: () -> Unit,
    onTapCopy: () -> Unit,
    onTapDict: () -> Unit,
    onTapMore: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(horizontal = 6.dp),
    ) {
        // ●划线
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(CircleShape)
                .glassPressable(
                    onClick = onTapHighlight,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    haptic = null,
                    isDarkSurface = glass.dark,
                )
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(chosenColor),
            )
            Text(
                text = if (hasExisting) "样式" else "划线",
                color = glass.text,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            )
        }

        CompactSelectionActionItem("想法", glass, onTapNote)
        CompactSelectionActionItem("复制", glass, onTapCopy)
        CompactSelectionActionItem("查词", glass, onTapDict, accent = selectedAccent)

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .glassPressable(
                    onClick = onTapMore,
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    haptic = null,
                    isDarkSurface = glass.dark,
                    contentDescription = "更多操作",
                ),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreHoriz,
                contentDescription = null,
                tint = glass.text,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CompactSelectionActionItem(
    label: String,
    glass: ReaderGlassColors,
    onClick: () -> Unit,
    accent: Color? = null,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(CircleShape)
            .glassPressable(
                onClick = onClick,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                haptic = null,
                isDarkSurface = glass.dark,
            )
            .padding(horizontal = 9.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            color = accent ?: glass.text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun HighlightStyleAndColorPanel(
    chosenStyle: AnnotationStyle,
    chosenColorArgb: Int,
    colorSemantics: Map<Int, String>,
    hasExisting: Boolean,
    editingSemanticColorArgb: Int?,
    semanticDraft: String,
    glass: ReaderGlassColors,
    selectedAccent: Color,
    onSelectStyle: (AnnotationStyle) -> Unit,
    onSelectColor: (Int) -> Unit,
    onLongPressColor: (Int) -> Unit,
    onSemanticDraftChange: (String) -> Unit,
    onCommitSemantic: () -> Unit,
    onCancelSemantic: () -> Unit,
    onOpenNote: () -> Unit,
    onDelete: () -> Unit,
    onBackToCompact: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Row 1: Style selector (荧光 / 下划线 / 波浪) + Note + Delete/Back
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            AnnotationStyle.entries.forEach { st ->
                val active = st == chosenStyle
                val swatchColor = Color(chosenColorArgb)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) glass.pillSelected else glass.pill)
                        .glassPressable(
                            onClick = { onSelectStyle(st) },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = null,
                            isDarkSurface = glass.dark,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Canvas(modifier = Modifier.size(width = 16.dp, height = 10.dp)) {
                        when (st) {
                            AnnotationStyle.highlight -> {
                                drawRoundRect(
                                    color = swatchColor.copy(alpha = 0.65f),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()),
                                )
                            }
                            AnnotationStyle.underline -> {
                                drawLine(
                                    color = swatchColor,
                                    start = Offset(0f, size.height * 0.75f),
                                    end = Offset(size.width, size.height * 0.75f),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }
                            AnnotationStyle.wavy -> {
                                val p = Path()
                                val steps = 12
                                for (i in 0..steps) {
                                    val frac = i / steps.toFloat()
                                    val x = frac * size.width
                                    val y = size.height * 0.55f + sin(frac * 2f * PI.toFloat()) * (size.height * 0.28f)
                                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                                }
                                drawPath(
                                    path = p,
                                    color = swatchColor,
                                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
                                )
                            }
                        }
                    }
                    Text(
                        text = st.label,
                        color = if (active) glass.text else glass.muted,
                        fontSize = 11.5.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            if (hasExisting) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFE5484D).copy(alpha = if (glass.dark) 0.18f else 0.11f))
                        .glassPressable(
                            onClick = onDelete,
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            haptic = HapticFeedbackType.LongPress,
                            isDarkSurface = glass.dark,
                            contentDescription = "删除划线",
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = Color(0xFFE5484D),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }

        // Row 2: 5 Morandi Color Beads with editable semantic labels (long press any bead to rename semantic)
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth(),
        ) {
            SquartorHighlightPalette.forEach { swatch ->
                val selected = swatch.argb == chosenColorArgb
                val label = resolveSemanticLabel(swatch.argb, colorSemantics)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .combinedClickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelectColor(swatch.argb) },
                            onLongClick = { onLongPressColor(swatch.argb) },
                        )
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(swatch.argb)),
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Text(
                        text = label,
                        color = if (selected) glass.text else glass.muted,
                        fontSize = 10.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                }
            }
        }

        // Inline color-semantic editor when user long-pressed a Morandi bead
        if (editingSemanticColorArgb != null) {
            val semFocus = remember { FocusRequester() }
            LaunchedEffect(editingSemanticColorArgb) {
                runCatching { semFocus.requestFocus() }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(glass.innerCard)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(editingSemanticColorArgb)),
                )
                BasicTextField(
                    value = semanticDraft,
                    onValueChange = { if (it.length <= 8) onSemanticDraftChange(it) },
                    singleLine = true,
                    textStyle = TextStyle(color = glass.text, fontSize = 12.5.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(selectedAccent),
                    decorationBox = { inner ->
                        if (semanticDraft.isEmpty()) {
                            Text("自定义色义（如 伏笔）", color = glass.subtle, fontSize = 12.sp)
                        }
                        inner()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(semFocus),
                )
                Text(
                    text = "取消",
                    color = glass.muted,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(12.sp, FontWeight.Normal),
                    modifier = Modifier
                        .clickable { onCancelSemantic() }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
                Text(
                    text = "保存",
                    color = selectedAccent,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(12.sp, FontWeight.SemiBold),
                    modifier = Modifier
                        .clickable { onCommitSemantic() }
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }

        // Row 3: Quick action footer (长按色珠改语义 hint + 写想法 + 返回)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "长按色珠可自定义语义",
                color = glass.subtle,
                fontSize = 10.5.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "记想法",
                color = selectedAccent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onOpenNote,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "返回",
                color = glass.muted,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onBackToCompact,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 8.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
internal fun NoteEditorPanel(
    quoteText: String,
    noteDraft: String,
    accentColor: Color,
    chosenColorArgb: Int,
    colorSemantics: Map<Int, String>,
    hasExisting: Boolean,
    bookFontFamily: FontFamily,
    glass: ReaderGlassColors,
    selectedAccent: Color,
    onSelectColor: (Int) -> Unit,
    onDraftChange: (String) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { focusRequester.requestFocus() }
    }
    val animatedStripColor by animateColorAsState(
        targetValue = accentColor,
        animationSpec = tween(durationMillis = 160),
        label = "noteEditorStripColor",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Quoted passage bar (accent vertical strip + book font + right-edge fade, zero ellipsis)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(animatedStripColor),
            )
            val cleanedQuote = quoteText.replace('\n', ' ').trim()
            var quoteOverflow by remember(cleanedQuote) { mutableStateOf(false) }
            Text(
                text = cleanedQuote,
                color = glass.muted,
                fontSize = 12.5.sp,
                fontFamily = bookFontFamily,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                onTextLayout = { quoteOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                modifier = Modifier
                    .weight(1f)
                    .selectionCardRightEdgeFadeMask(enabled = quoteOverflow, fadeWidthDp = 24.dp),
            )
        }

        // Compact 5-color Morandi highlight bead selector + active semantic label
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SquartorHighlightPalette.forEach { swatch ->
                    val selected = swatch.argb == chosenColorArgb
                    val beadColor = Color(swatch.argb)
                    val beadLabel = resolveSemanticLabel(swatch.argb, colorSemantics)
                    val innerSize by animateDpAsState(
                        targetValue = if (selected) 18.dp else 20.dp,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
                        label = "noteColorBeadInnerSize",
                    )
                    val ringColor by animateColorAsState(
                        targetValue = if (selected) beadColor else Color.Transparent,
                        animationSpec = tween(durationMillis = 150),
                        label = "noteColorBeadRingColor",
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .semantics { contentDescription = beadLabel }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectColor(swatch.argb) },
                            ),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(24.dp)
                                .border(width = 1.5.dp, color = ringColor, shape = CircleShape),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(innerSize)
                                    .clip(CircleShape)
                                    .background(beadColor),
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            AnimatedContent(
                targetState = resolveSemanticLabel(chosenColorArgb, colorSemantics),
                transitionSpec = {
                    fadeIn(tween(150)).togetherWith(fadeOut(tween(110)))
                },
                label = "noteEditorColorSemanticLabel",
            ) { label ->
                Text(
                    text = label,
                    color = animatedStripColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                )
            }
        }

        // Borderless translucent note input
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp, max = 140.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(glass.innerCard)
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = noteDraft,
                onValueChange = onDraftChange,
                textStyle = TextStyle(
                    color = glass.text,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                ),
                cursorBrush = SolidColor(selectedAccent),
                decorationBox = { inner ->
                    if (noteDraft.isEmpty()) {
                        Text(
                            text = "记下此刻的想法…",
                            color = glass.subtle,
                            fontSize = 13.5.sp,
                        )
                    }
                    inner()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (hasExisting) {
                Text(
                    text = "删除标注",
                    color = Color(0xFFE5484D),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .glassPressable(
                            onClick = onDelete,
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = HapticFeedbackType.LongPress,
                            isDarkSurface = glass.dark,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "取消",
                color = glass.muted,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onCancel,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(30.dp)
                    .clip(CircleShape)
                    .background(selectedAccent.copy(alpha = if (glass.dark) 0.24f else 0.14f))
                    .glassPressable(
                        onClick = onSave,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = "保存想法",
                    color = selectedAccent,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SelectionMoreMenuPanel(
    glass: ReaderGlassColors,
    selectedAccent: Color,
    onReadFromHere: () -> Unit,
    onSearchInBook: () -> Unit,
    onQuoteCard: () -> Unit,
    onSetCharacter: () -> Unit,
    onShare: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            MoreActionPill(Icons.Rounded.PlayArrow, "从此处朗读", glass, selectedAccent, onReadFromHere)
            MoreActionPill(Icons.Rounded.Search, "书内搜索", glass, glass.text, onSearchInBook)
            MoreActionPill(Icons.Rounded.Collections, "摘录卡片", glass, glass.text, onQuoteCard)
            MoreActionPill(Icons.Rounded.Edit, "设为人物", glass, glass.text, onSetCharacter)
            MoreActionPill(Icons.Rounded.Share, "分享文本", glass, glass.text, onShare)
        }
        Row(
            horizontalArrangement = Arrangement.End,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "返回",
                color = glass.muted,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .glassPressable(
                        onClick = onBack,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun MoreActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    glass: ReaderGlassColors,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier
            .clip(CircleShape)
            .background(glass.pill)
            .glassPressable(
                onClick = onClick,
                shape = CircleShape,
                tier = GlassPressTier.CapsuleItem,
                haptic = HapticFeedbackType.TextHandleMove,
                isDarkSurface = glass.dark,
            )
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(15.dp),
        )
        Text(
            text = label,
            color = glass.text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
        )
    }
}
