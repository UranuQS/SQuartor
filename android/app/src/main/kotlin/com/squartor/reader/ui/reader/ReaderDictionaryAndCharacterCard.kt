package com.squartor.reader.ui.reader

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.DictionaryLookupResult
import com.squartor.reader.model.ProcessTextAppOption
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.cleanBookTitle
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.toSoftwareReadableOrSelf
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.scrollEdgeVeil
import io.github.itshedimisawi.vitro.GlassBackdrop
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun Modifier.selectionCardRightEdgeFadeMask(
    enabled: Boolean = true,
    fadeWidthDp: Dp = 22.dp,
): Modifier {
    if (!enabled) return this
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val w = size.width.coerceAtLeast(1f)
            val fadePx = minOf(fadeWidthDp.toPx(), w * 0.25f)
            val stop = ((w - fadePx) / w).coerceIn(0.55f, 1f)
            val maskBrush = Brush.horizontalGradient(
                0.0f to Color.Black,
                stop to Color.Black,
                1.0f to Color.Transparent,
            )
            onDrawWithContent {
                drawContent()
                drawRect(
                    brush = maskBrush,
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OfflineDictionaryPanel(
    word: String,
    result: DictionaryLookupResult?,
    isLoading: Boolean,
    bookFontFamily: FontFamily,
    glass: ReaderGlassColors,
    selectedAccent: Color,
    onOpenCharacterEditor: () -> Unit,
    onSearchInBook: (String) -> Unit,
    onLaunchExternalApp: (ProcessTextAppOption) -> Unit,
    onWebLookup: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scrollState = rememberScrollState()
    val pulseAlpha = if (isLoading) {
        val t = rememberInfiniteTransition(label = "dictPulse")
        val a by t.animateFloat(
            initialValue = 0.30f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(640, easing = LinearEasing), RepeatMode.Reverse),
            label = "dictPulseAlpha",
        )
        a
    } else {
        0f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 328.dp)
            .padding(top = 12.dp, bottom = 10.dp),
    ) {
        // Header: Word in book font + optional offline pinyin (no orphaned loading dot) + close orb
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val displayWord = word.ifBlank { "查词" }
                var wordOverflow by remember(displayWord) { mutableStateOf(false) }
                Text(
                    text = displayWord,
                    color = glass.text,
                    fontSize = 20.sp,
                    fontFamily = bookFontFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { wordOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectionCardRightEdgeFadeMask(enabled = wordOverflow, fadeWidthDp = 20.dp),
                )
                val pinyin = result?.pinyin?.trim()?.takeIf { it.isNotEmpty() }
                if (pinyin != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    var pinyinOverflow by remember(pinyin) { mutableStateOf(false) }
                    Text(
                        text = pinyin,
                        color = selectedAccent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        onTextLayout = { pinyinOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectionCardRightEdgeFadeMask(enabled = pinyinOverflow, fadeWidthDp = 18.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(glass.pill)
                    .glassPressable(
                        onClick = onBack,
                        shape = CircleShape,
                        tier = GlassPressTier.Orb,
                        haptic = HapticFeedbackType.TextHandleMove,
                        isDarkSurface = glass.dark,
                        contentDescription = "返回工具栏",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = null,
                    tint = glass.text,
                    modifier = Modifier.size(15.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .scrollEdgeVeil(
                    spec = ScrollEdgeTokens.TocSheet,
                    enableTop = scrollState.canScrollBackward,
                    enableBottom = scrollState.canScrollForward,
                    enabled = true,
                )
                .verticalScroll(scrollState)
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            // 1. Character Note Banner (if matched)
            val charNote = result?.characterNote
            if (charNote != null) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(charNote.colorArgb).copy(alpha = if (glass.dark) 0.16f else 0.12f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 5.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(charNote.colorArgb)),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "人物便签 · ${charNote.name}",
                            color = glass.text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (charNote.note.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = charNote.note,
                                color = glass.muted,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑人物",
                        tint = glass.muted,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onOpenCharacterEditor() },
                    )
                }
            }

            // 2. Built-in Offline Dictionary Definition (or compact status / helpful fallback — never empty void)
            val def = result?.builtInDefinition?.takeIf { it.isNotBlank() }
            val bookCtx = result?.bookContext
            when {
                def != null -> {
                    Text(
                        text = def,
                        color = glass.text.copy(alpha = 0.92f),
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                    )
                }
                isLoading -> {
                    Text(
                        text = "正在查询离线词库与全书语境",
                        color = glass.muted.copy(alpha = pulseAlpha.coerceIn(0.38f, 0.92f)),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                }
                else -> {
                    val guidance = if (bookCtx != null && bookCtx.occurrenceCount > 0) {
                        "全书共出现 ${bookCtx.occurrenceCount} 处 · 可改选短词查离线词典或网页检索"
                    } else {
                        "暂未收录本地词条 · 可改选 1–4 字短词或使用网页检索"
                    }
                    Text(
                        text = guidance,
                        color = glass.muted,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                    )
                }
            }

            // 3. In-Book Context (first appearance + total occurrence jump to full-book search)
            if (bookCtx != null && bookCtx.occurrenceCount > 0) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(glass.innerCard)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val firstSeenText = "首见 · ${bookCtx.firstChapterTitle.ifBlank { "第 ${bookCtx.firstChapterIndex + 1} 章" }}"
                        var firstSeenOverflow by remember(firstSeenText) { mutableStateOf(false) }
                        Text(
                            text = firstSeenText,
                            color = glass.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip,
                            onTextLayout = { firstSeenOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                            modifier = Modifier
                                .weight(1f)
                                .selectionCardRightEdgeFadeMask(enabled = firstSeenOverflow, fadeWidthDp = 18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(selectedAccent.copy(alpha = if (glass.dark) 0.18f else 0.11f))
                                .glassPressable(
                                    onClick = { onSearchInBook(word) },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                )
                                .padding(start = 8.dp, top = 3.dp, end = 4.dp, bottom = 3.dp),
                        ) {
                            Text(
                                text = "书中出现 ${bookCtx.occurrenceCount} 次",
                                color = selectedAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = selectedAccent,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    if (bookCtx.firstSnippet.isNotBlank()) {
                        Text(
                            text = bookCtx.firstSnippet.replace("...", "").replace("…", ""),
                            color = glass.text.copy(alpha = 0.86f),
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontFamily = bookFontFamily,
                            maxLines = 2,
                        )
                    }
                }
            }

            // 4. Installed ACTION_PROCESS_TEXT external dictionary/translation apps + Character Tag + Web Search
            val extApps = result?.externalApps.orEmpty()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                extApps.take(4).forEach { app ->
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(glass.pill)
                            .glassPressable(
                                onClick = { onLaunchExternalApp(app) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = app.label,
                            color = glass.text,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
                if (charNote == null) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(glass.pill)
                            .glassPressable(
                                onClick = onOpenCharacterEditor,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = "设为人物",
                            color = selectedAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(glass.pill)
                        .glassPressable(
                            onClick = { onWebLookup(word) },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = glass.dark,
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        text = "网页检索",
                        color = glass.muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CharacterNoteEditorPanel(
    nameDraft: String,
    noteDraft: String,
    colorArgb: Int,
    existingId: String?,
    glass: ReaderGlassColors,
    selectedAccent: Color,
    onNameChange: (String) -> Unit,
    onNoteChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onDelete: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80L)
        runCatching { focusRequester.requestFocus() }
    }
    Column(
        verticalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "人物便签",
                color = glass.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.weight(1f))
            SquartorHighlightPalette.forEach { sw ->
                val active = sw.argb == colorArgb
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(sw.argb))
                        .clickable { onColorChange(sw.argb) },
                ) {
                    if (active) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(glass.innerCard)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            BasicTextField(
                value = nameDraft,
                onValueChange = { if (it.length <= 20) onNameChange(it) },
                singleLine = true,
                textStyle = TextStyle(color = glass.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                cursorBrush = SolidColor(selectedAccent),
                decorationBox = { inner ->
                    if (nameDraft.isEmpty()) Text("人物名（全书自动轻标点划线）", color = glass.subtle, fontSize = 13.sp)
                    inner()
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp, max = 96.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(glass.innerCard)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            BasicTextField(
                value = noteDraft,
                onValueChange = onNoteChange,
                textStyle = TextStyle(color = glass.text, fontSize = 13.sp, lineHeight = 18.sp),
                cursorBrush = SolidColor(selectedAccent),
                decorationBox = { inner ->
                    if (noteDraft.isEmpty()) Text("身份、关系或伏笔备忘…", color = glass.subtle, fontSize = 12.5.sp)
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
            if (existingId != null) {
                Text(
                    text = "移除人物",
                    color = Color(0xFFE5484D),
                    fontSize = 12.5.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onDelete(existingId) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "取消",
                color = glass.muted,
                fontSize = 12.5.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onCancel() }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(selectedAccent.copy(alpha = if (glass.dark) 0.24f else 0.14f))
                    .clickable { onSave() }
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = "保存",
                    color = selectedAccent,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(12.5.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Quote Card Bitmap Generator + Liquid-Glass Preview Overlay.
 * Renders the selected excerpt onto a 1080×1440 editorial card using the book's actual typeface,
 * current reader paper palette, and subtle cover-tinted radial ambient glow.
 */
@Composable
internal fun ReaderQuoteCardPreviewOverlay(
    book: BookEntry,
    quoteText: String,
    chapterTitle: String,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    palette: AppPalette,
    glass: ReaderGlassColors,
    backdrop: GlassBackdrop?,
    onSaveToGallery: (ByteArray, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var cardBitmap by remember(quoteText, book.id, readerPaper) { mutableStateOf<Bitmap?>(null) }
    var cardImageBitmap by remember(quoteText, book.id, readerPaper) { mutableStateOf<ImageBitmap?>(null) }
    var savedFeedback by remember { mutableStateOf(false) }

    LaunchedEffect(quoteText, book.id, readerPaper, style.fontPath, style.fontWeightValue) {
        val generated = withContext(Dispatchers.Default) {
            renderQuoteCardBitmap(
                context = context,
                book = book,
                quoteText = quoteText,
                chapterTitle = chapterTitle,
                style = style,
                readerPaper = readerPaper,
                palette = palette,
            )
        }
        cardBitmap = generated
        cardImageBitmap = generated.asImageBitmap()
    }

    val sheetShape = RoundedCornerShape(28.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onDismiss() }
            .padding(horizontal = 24.dp, vertical = 32.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 340.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {},
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(sheetShape)
                    .background(readerPaper.background),
            ) {
                val img = cardImageBitmap
                if (img != null) {
                    Image(
                        bitmap = img,
                        contentDescription = "摘录卡片预览",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .ios27GlassSurface(
                            shape = CircleShape,
                            palette = palette,
                            style = style,
                            variant = Ios27GlassVariant.ReaderControl,
                            backdrop = backdrop,
                            isInteractive = false,
                            showContrastBorder = false,
                            darkPaperOverride = true,
                            showFingerHighlight = false,
                        )
                        .glassPressable(
                            onClick = {
                                val bmp = cardBitmap ?: return@glassPressable
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                scope.launch(Dispatchers.IO) {
                                    val baos = ByteArrayOutputStream()
                                    bmp.compress(Bitmap.CompressFormat.PNG, 96, baos)
                                    val bytes = baos.toByteArray()
                                    withContext(Dispatchers.Main) {
                                        onSaveToGallery(bytes, "png")
                                        savedFeedback = true
                                    }
                                }
                            },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = null,
                            isDarkSurface = true,
                        )
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                ) {
                    Icon(
                        imageVector = if (savedFeedback) Icons.Rounded.Check else Icons.Rounded.SaveAlt,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = if (savedFeedback) "已保存" else "保存相册",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .ios27GlassSurface(
                            shape = CircleShape,
                            palette = palette,
                            style = style,
                            variant = Ios27GlassVariant.ReaderControl,
                            backdrop = backdrop,
                            isInteractive = false,
                            showContrastBorder = false,
                            darkPaperOverride = true,
                            showFingerHighlight = false,
                        )
                        .glassPressable(
                            onClick = {
                                val bmp = cardBitmap ?: return@glassPressable
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                scope.launch(Dispatchers.IO) {
                                    shareQuoteCardBitmapOrText(context, bmp, book, quoteText)
                                }
                            },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            haptic = null,
                            isDarkSurface = true,
                        )
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                    Text(
                        text = "系统分享",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

private fun renderQuoteCardBitmap(
    context: Context,
    book: BookEntry,
    quoteText: String,
    chapterTitle: String,
    style: ReadingStyle,
    readerPaper: ReaderPalette,
    palette: AppPalette,
): Bitmap {
    val width = 1080
    val height = 1440
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)

    // 1. Paper background
    canvas.drawColor(readerPaper.background.toArgb())

    // 2. Subtle cover-derived ambient radial glow in upper-left & lower-right
    val isDark = readerPaper.background.luminance() < 0.5f
    val coverSeed = CoverAssetCache.getExtractedCoverColor(book) ?: palette.primary
    val glowAlpha = if (isDark) 0.16f else 0.11f
    val glowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            width * 0.18f,
            height * 0.16f,
            width * 0.82f,
            intArrayOf(coverSeed.copy(alpha = glowAlpha).toArgb(), android.graphics.Color.TRANSPARENT),
            floatArrayOf(0f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glowPaint)

    val typeface = runCatching {
        NativeStaticLayoutPager.resolveTypeface(context, style.fontPath, style.fontWeightValue)
    }.getOrDefault(Typeface.SERIF)

    val marginX = 112f
    val contentW = (width - marginX * 2).roundToInt()

    // 3. Large editorial opening quotation mark
    val quoteGlyphPaint = TextPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = 140f
        color = coverSeed.copy(alpha = if (isDark) 0.34f else 0.24f).toArgb()
    }
    canvas.drawText("“", marginX - 16f, 275f, quoteGlyphPaint)

    // 4. Main excerpt text in book's real typeface
    val cleanQuote = quoteText.trim()
    val bodySize = when {
        cleanQuote.length <= 48 -> 52f
        cleanQuote.length <= 120 -> 44f
        cleanQuote.length <= 220 -> 38f
        else -> 33f
    }
    val bodyPaint = TextPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = bodySize
        color = readerPaper.text.toArgb()
    }
    val quoteLayout = StaticLayout.Builder
        .obtain(cleanQuote, 0, cleanQuote.length, bodyPaint, contentW)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(bodySize * 0.52f, 1.0f)
        .setIncludePad(false)
        .build()

    val quoteTop = (310f + ((760f - quoteLayout.height).coerceAtLeast(0f) * 0.32f))
    canvas.save()
    canvas.translate(marginX, quoteTop)
    quoteLayout.draw(canvas)
    canvas.restore()

    // 5. Delicate short accent hairline & footer colophon
    val footerY = height - 240f
    val linePaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = coverSeed.copy(alpha = if (isDark) 0.45f else 0.38f).toArgb()
        strokeWidth = 4f
        strokeCap = AndroidPaint.Cap.ROUND
    }
    canvas.drawLine(marginX, footerY - 44f, marginX + 68f, footerY - 44f, linePaint)

    var textStartX = marginX
    val rawThumbBmp = CoverAssetCache.getThumb(book.id)?.asAndroidBitmap()
    if (rawThumbBmp != null && !rawThumbBmp.isRecycled) {
        val (thumbBmp, recycleThumbCopy) = rawThumbBmp.toSoftwareReadableOrSelf()
        try {
            val thumbH = 112f
            val aspect = (thumbBmp.width.toFloat() / thumbBmp.height.coerceAtLeast(1).toFloat()).coerceIn(0.55f, 0.85f)
            val thumbW = thumbH * aspect
            val dst = RectF(marginX, footerY, marginX + thumbW, footerY + thumbH)
            val clipPath = android.graphics.Path().apply {
                addRoundRect(dst, 14f, 14f, android.graphics.Path.Direction.CW)
            }
            canvas.save()
            canvas.clipPath(clipPath)
            canvas.drawBitmap(thumbBmp, null, dst, AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG))
            canvas.restore()
            textStartX = marginX + thumbW + 28f
        } finally {
            if (recycleThumbCopy && !thumbBmp.isRecycled) {
                thumbBmp.recycle()
            }
        }
    }

    val titlePaint = TextPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        this.typeface = Typeface.create(typeface, Typeface.BOLD)
        textSize = 34f
        color = readerPaper.text.copy(alpha = 0.92f).toArgb()
    }
    val subPaint = TextPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = 26f
        color = readerPaper.muted.copy(alpha = 0.82f).toArgb()
    }
    val cleanTitle = cleanBookTitle(book.title)
    canvas.drawText("《$cleanTitle》", textStartX, footerY + 42f, titlePaint)
    val subLine = buildString {
        if (book.author.isNotBlank()) append(book.author)
        if (chapterTitle.isNotBlank()) {
            if (isNotEmpty()) append("  ·  ")
            append(chapterTitle.take(24))
        }
    }
    if (subLine.isNotBlank()) {
        canvas.drawText(subLine, textStartX, footerY + 88f, subPaint)
    }

    val colophonPaint = TextPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        this.typeface = Typeface.SANS_SERIF
        textSize = 21f
        letterSpacing = 0.14f
        color = readerPaper.muted.copy(alpha = 0.42f).toArgb()
    }
    canvas.drawText("SQUARTOR", marginX, height - 68f, colophonPaint)
    return bmp
}

private fun shareQuoteCardBitmapOrText(
    context: Context,
    bmp: Bitmap,
    book: BookEntry,
    quoteText: String,
) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val insertedUri = runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "squartor_quote_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Squartor")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out ->
                    bmp.compress(Bitmap.CompressFormat.PNG, 96, out)
                }
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            }
            uri
        }.getOrNull()
        if (insertedUri != null) {
            runCatching {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, insertedUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(intent, "分享摘录卡片").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }
    }
    runCatching {
        val shareText = "「${quoteText.trim()}」\n\n——《${cleanBookTitle(book.title)}》${if (book.author.isNotBlank()) " · ${book.author}" else ""}"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(
            Intent.createChooser(intent, "分享书摘").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/**
 * "Previously On" 3-day Recap Floating Card.
 * Appears calmly at the top of the reader when returning to a book after >= 3 days,
 * showing the last passage snippet and up to 3 recent highlights; dissolves naturally on any page turn.
 */
@Composable
internal fun ReaderRecapFloatingCard(
    visible: Boolean,
    daysAway: Int,
    lastPassageSnippet: String,
    recentAnnotations: List<ReaderAnnotation>,
    palette: AppPalette,
    style: ReadingStyle,
    glass: ReaderGlassColors,
    backdrop: GlassBackdrop?,
    safeTop: Dp,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bookFontFamily = remember(context, style.fontPath, style.fontWeightValue) {
        runCatching {
            FontFamily(NativeStaticLayoutPager.resolveTypeface(context, style.fontPath, style.fontWeightValue))
        }.getOrDefault(FontFamily.Default)
    }
    val accent = remember(glass.dark, palette.primarySoft, palette.accentText) {
        if (glass.dark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
    }
    val cardShape = RoundedCornerShape(22.dp)
    val tint = remember(glass.dark) {
        if (glass.dark) Color(0xFF1E2028).copy(alpha = 0.72f) else Color(0xFFF7F8FC).copy(alpha = 0.80f)
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(
            initialOffsetY = { -it / 2 },
            animationSpec = spring(dampingRatio = 0.84f, stiffness = 360f),
        ) + fadeIn(tween(240)),
        exit = slideOutVertically(
            targetOffsetY = { -it / 3 },
            animationSpec = tween(260, easing = FastOutSlowInEasing),
        ) + fadeOut(tween(260)),
        modifier = modifier
            .padding(top = safeTop + 14.dp, start = 18.dp, end = 18.dp)
            .widthIn(max = 348.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .ios27GlassSurface(
                    shape = cardShape,
                    palette = palette,
                    style = style,
                    variant = Ios27GlassVariant.ReaderSheet,
                    backdrop = backdrop,
                    tintOverride = tint,
                    isInteractive = false,
                    showContrastBorder = false,
                    darkPaperOverride = glass.dark,
                    showFingerHighlight = false,
                )
                .clip(cardShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onDismiss() }
                .padding(horizontal = 15.dp, vertical = 12.dp),
        ) {
            CompositionLocalProvider(
                LocalVitroBackdrop provides null,
                LocalKyantBackdrop provides null,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "距上次阅读已过 $daysAway 天 · 前情提要",
                            color = accent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "关闭提示",
                            tint = glass.muted,
                            modifier = Modifier
                                .size(15.dp)
                                .clickable { onDismiss() },
                        )
                    }

                    if (lastPassageSnippet.isNotBlank()) {
                        val cleanSnippet = lastPassageSnippet.replace("...", "").replace("…", "")
                        var snippetOverflow by remember(cleanSnippet) { mutableStateOf(false) }
                        Text(
                            text = cleanSnippet,
                            color = glass.text.copy(alpha = 0.90f),
                            fontSize = 12.5.sp,
                            lineHeight = 18.sp,
                            fontFamily = bookFontFamily,
                            maxLines = 2,
                            overflow = TextOverflow.Clip,
                            onTextLayout = { snippetOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectionCardRightEdgeFadeMask(enabled = snippetOverflow, fadeWidthDp = 20.dp),
                        )
                    }

                    if (recentAnnotations.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            recentAnnotations.take(3).forEach { ann ->
                                val cleanAnnQuote = ann.quoteText.replace('\n', ' ').trim()
                                var annOverflow by remember(ann.id, cleanAnnQuote) { mutableStateOf(false) }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(ann.colorArgb)),
                                    )
                                    Text(
                                        text = cleanAnnQuote,
                                        color = glass.muted,
                                        fontSize = 11.5.sp,
                                        fontFamily = bookFontFamily,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Clip,
                                        onTextLayout = { annOverflow = it.didOverflowWidth || it.hasVisualOverflow },
                                        modifier = Modifier
                                            .weight(1f)
                                            .selectionCardRightEdgeFadeMask(enabled = annOverflow, fadeWidthDp = 22.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
