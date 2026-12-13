package com.squartor.reader.ui.reader

import android.app.Activity
import android.content.Intent
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.squartor.reader.HeroCoverTarget
import com.squartor.reader.computeFittedCoverRectInBox
import com.squartor.reader.data.BookSearchAndGalleryEngine
import com.squartor.reader.data.ReaderDictionaryEngine
import com.squartor.reader.data.ReaderTtsController
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookBookmark
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookExtendedMeta
import com.squartor.reader.model.BookImageItem
import com.squartor.reader.model.BookReadingOverride
import com.squartor.reader.model.BookSearchHit
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.DictionaryLookupResult
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReaderChapter
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingFlowMode
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.computeWeightedReadingProgress
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext

internal data class PagerWindowSlot(
    val chapterIndex: Int,
    val pageIndexInChapter: Int,
    val pageCountInChapter: Int,
    val page: ComposedPage?,
    val isPlaceholder: Boolean = false,
)

internal data class PagerWindowState(
    val centerChapterIndex: Int,
    val prevCount: Int,
    val currCount: Int,
    val nextCount: Int,
    val prevPlaceholder: Boolean,
    val currPlaceholder: Boolean,
    val nextPlaceholder: Boolean,
    val initialWindowIndex: Int,
    val slots: List<PagerWindowSlot>,
    val isDirectChapterStream: Boolean = false,
) {
    fun hasSameWindowTopology(other: PagerWindowState): Boolean {
        if (isDirectChapterStream && other.isDirectChapterStream) {
            return slots.size == other.slots.size
        }
        return !isDirectChapterStream &&
            !other.isDirectChapterStream &&
            centerChapterIndex == other.centerChapterIndex &&
            prevCount == other.prevCount &&
            currCount == other.currCount &&
            nextCount == other.nextCount &&
            prevPlaceholder == other.prevPlaceholder &&
            currPlaceholder == other.currPlaceholder &&
            nextPlaceholder == other.nextPlaceholder &&
            slots.size == other.slots.size
    }
}

internal sealed interface ScrollStreamItem {
    val key: String
    val chapterIndex: Int
    val pageIndexInChapter: Int
    val pageCountInChapter: Int

    data class ChapterDivider(
        override val chapterIndex: Int,
        val chapterTitle: String,
        override val pageCountInChapter: Int,
    ) : ScrollStreamItem {
        override val key: String = "scroll-div-$chapterIndex"
        override val pageIndexInChapter: Int = 0
    }

    data class PageBlock(
        override val chapterIndex: Int,
        override val pageIndexInChapter: Int,
        override val pageCountInChapter: Int,
        val page: ComposedPage,
        val naturalHeightPx: Int,
    ) : ScrollStreamItem {
        override val key: String = "scroll-ch-$chapterIndex-p-$pageIndexInChapter"
    }

    /**
     * 漫画全书直通滚动流的轻量占位槽：key 与 PageBlock(chapterIndex, 0) 完全一致，
     * 章节分页就绪后原地替换为真实画面，全程零索引偏移、零 scrollToItem 跳动、零闪烁。
     */
    data class MangaPlaceholder(
        override val chapterIndex: Int,
        val naturalHeightPx: Int,
    ) : ScrollStreamItem {
        override val key: String = "scroll-ch-$chapterIndex-p-0"
        override val pageIndexInChapter: Int = 0
        override val pageCountInChapter: Int = 1
    }
}

internal enum class ReaderOverlayState {
    None,
    Chrome,
    Toc,
    Settings,
    PageWheel,
    Search,
    ImagesGallery,
    BookInfo,
    TtsSettings,
}

internal data class ReaderImageViewerState(
    val src: String,
    val sourceBounds: Rect?,
    val galleryImages: List<BookImageItem> = emptyList(),
    val initialGalleryIndex: Int = 0,
)

internal data class PendingAnchorJump(
    val chapterIndex: Int,
    val charOffset: Int,
    val fallbackPage: Int,
    val targetImageSrc: String? = null,
)

internal fun extractPagePlainText(page: ComposedPage?): String {
    if (page == null) return ""
    val sb = StringBuilder()
    for (el in page.elements) {
        if (el is PageElement.TextSlice) {
            val text = el.text.toString().trim()
            if (text.isNotEmpty()) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(text)
            }
        }
    }
    return sb.toString().ifBlank { page.plainSnippet }
}

internal fun resolvePageIndexForAnchor(
    pages: List<ComposedPage>,
    charOffset: Int,
    fallbackPage: Int,
    targetImageSrc: String? = null,
): Int {
    if (pages.isEmpty()) return 0
    if (!targetImageSrc.isNullOrBlank()) {
        val exactImgPage = pages.indexOfFirst { p ->
            p.elements.any { it is PageElement.ImageSlice && it.imageSrc == targetImageSrc }
        }
        if (exactImgPage >= 0) return exactImgPage
    }
    if (charOffset > 0) {
        return NativeStaticLayoutPager.findPageIndexForCharOffset(pages, charOffset)
    }
    return fallbackPage.coerceIn(0, pages.lastIndex)
}

internal fun findBookmarkMatchingPage(
    bookmarks: List<BookBookmark>,
    chapterIndex: Int,
    pageIndex: Int,
    page: ComposedPage?,
    chapterPages: List<ComposedPage>?,
): BookBookmark? {
    return bookmarks.firstOrNull { bm ->
        if (bm.chapterIndex != chapterIndex) return@firstOrNull false
        if (bm.charOffset > 0 && !chapterPages.isNullOrEmpty()) {
            NativeStaticLayoutPager.findPageIndexForCharOffset(chapterPages, bm.charOffset) == pageIndex
        } else if (bm.charOffset > 0 && page != null) {
            val end = page.endCharOffset.coerceAtLeast(page.startCharOffset + 1)
            bm.charOffset in page.startCharOffset until end
        } else {
            bm.page == pageIndex
        }
    }
}

internal fun buildLogicalChapterTextForTts(pages: List<ComposedPage>): String {
    if (pages.isEmpty()) return ""
    val sb = StringBuilder()
    for (p in pages) {
        val (pageText, firstOffset) = NativeStaticLayoutPager.extractPagePlainTextWithOffsets(p)
        if (pageText.isEmpty()) continue
        if (firstOffset > sb.length) {
            repeat(firstOffset - sb.length) { sb.append(' ') }
        }
        val overlap = sb.length - firstOffset
        if (overlap <= 0) {
            sb.append(pageText)
        } else if (overlap < pageText.length) {
            sb.append(pageText.substring(overlap))
        }
    }
    return sb.toString()
}

internal data class ReaderGlassColors(
    val dark: Boolean,
    val panelSurface: Color,
    val innerCard: Color,
    val pill: Color,
    val pillSelected: Color,
    val text: Color,
    val muted: Color,
    val subtle: Color,
    val line: Color,
    val scrim: Color,
) {
    companion object {
        fun from(
            appPalette: AppPalette,
            readerPaper: ReaderPalette,
            overlayOpacity: Float = 0.50f,
        ): ReaderGlassColors {
            val isDark = readerPaper.background.luminance() < 0.5f
            val op = overlayOpacity.coerceIn(0f, 1f)
            val opEase = 0.35f * op + 0.65f * op * op
            val targetPanelAlpha = computeReaderOverlayTargetOpacity(op, isDark)
            return if (isDark) {
                ReaderGlassColors(
                    dark = true,
                    panelSurface = Color(0xFF1A1B22).copy(
                        alpha = targetPanelAlpha,
                    ),
                    innerCard = Color.White.copy(alpha = (0.065f + op * 0.025f).coerceIn(0.065f, 0.095f)),
                    pill = Color.White.copy(alpha = 0.11f),
                    pillSelected = Color.White.copy(alpha = 0.20f),
                    text = Color(0xFFF5F5F7),
                    muted = Color(0xFFAEAEB6),
                    subtle = Color(0xFF83838D),
                    line = Color.White.copy(alpha = 0.14f),
                    scrim = Color.Black.copy(alpha = 0.28f),
                )
            } else {
                ReaderGlassColors(
                    dark = false,
                    panelSurface = Color(0xFFF8F8FC).copy(
                        alpha = targetPanelAlpha,
                    ),
                    innerCard = Color.White.copy(
                        alpha = (0.18f + opEase * 0.78f).coerceIn(0.18f, 0.96f),
                    ),
                    pill = Color.Black.copy(alpha = 0.055f),
                    pillSelected = Color.White.copy(alpha = 0.86f),
                    text = Color(0xFF1D1D1F),
                    muted = Color(0xFF5C5C64),
                    subtle = Color(0xFF8C8C94),
                    line = Color.Black.copy(alpha = 0.09f),
                    scrim = Color.Black.copy(alpha = 0.14f),
                )
            }
        }
    }
}

internal data class ReaderPaginationMetrics(
    val readerPaper: ReaderPalette,
    val effectiveTopPadding: Dp,
    val horizontalMarginPx: Int,
    val topMarginPx: Int,
    val bottomMarginPx: Int,
    val contentWidthPx: Int,
    val contentHeightPx: Int,
    val textArgb: Int,
    val signature: String,
)

internal fun resolveEffectiveReaderPalette(
    style: ReadingStyle,
    palette: AppPalette,
): ReaderPalette {
    return if (style.readerBackground == ReaderBackgroundId.theme) {
        resolveThemeReaderPalette(palette)
    } else {
        val base = style.readerPalette
        if (style.autoNightPaper && !palette.isLight) {
            when (base.id) {
                ReaderBackgroundId.paper -> readerPalettes[ReaderBackgroundId.warm]!!
                ReaderBackgroundId.green -> readerPalettes[ReaderBackgroundId.black]!!
                else -> base
            }
        } else {
            base
        }
    }
}

internal fun computeReaderPaginationMetrics(
    bookId: String,
    style: ReadingStyle,
    palette: AppPalette,
    screenWidthPx: Int,
    screenHeightPx: Int,
    density: Float,
    safeTopDp: Dp,
    safeBottomDp: Dp,
): ReaderPaginationMetrics {
    val readerPaper = resolveEffectiveReaderPalette(style, palette)
    val effectiveTopPadding = maxOf(style.verticalMargin.dp, safeTopDp + 54.dp)
    val horizontalMarginPx = (style.pageMargin * density).roundToInt()
    val topMarginPx = (effectiveTopPadding.value * density).roundToInt()
    val bottomMarginPx = (maxOf(style.verticalMargin.dp, maxOf(48.dp, safeBottomDp + 28.dp)).value * density).roundToInt()
    val contentWidthPx = (screenWidthPx - horizontalMarginPx * 2).coerceAtLeast(120)
    val contentHeightPx = (screenHeightPx - topMarginPx - bottomMarginPx).coerceAtLeast(180)
    val textArgb = readerPaper.text.toArgb()
    val signature = ReaderPreloadCache.buildPaginationSignature(
        bookId = bookId,
        style = style,
        topMarginPx = topMarginPx,
        contentWidthPx = contentWidthPx,
        contentHeightPx = contentHeightPx,
        textArgb = textArgb,
    )
    return ReaderPaginationMetrics(
        readerPaper = readerPaper,
        effectiveTopPadding = effectiveTopPadding,
        horizontalMarginPx = horizontalMarginPx,
        topMarginPx = topMarginPx,
        bottomMarginPx = bottomMarginPx,
        contentWidthPx = contentWidthPx,
        contentHeightPx = contentHeightPx,
        textArgb = textArgb,
        signature = signature,
    )
}

internal const val PREDICTED_COVER_TARGET_SENTINEL = "__predicted_page0_cover__"

internal fun resolveSingleCoverTargetOnPage(
    chapterIndex: Int,
    pageIndex: Int,
    page: ComposedPage?,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    contentHeightPx: Int,
    fallbackCoverAspect: Float,
    allowScrollCheck: Boolean = true,
    imageAspectOverride: ((String) -> Float?)? = null,
    isMangaScrollMode: Boolean = false,
    screenWidthPx: Int = contentWidthPx,
): HeroCoverTarget? {
    if (chapterIndex < 0 || pageIndex < 0 || page == null || !allowScrollCheck) return null
    val imageSlices = page.elements.filterIsInstance<PageElement.ImageSlice>()
    if (imageSlices.size != 1) return null
    val textSlices = page.elements.filterIsInstance<PageElement.TextSlice>()
    if (textSlices.size > 1) return null
    val el = imageSlices.first()
    if (el.height < contentHeightPx * 0.35f) return null
    val safeFallback = fallbackCoverAspect.coerceIn(0.25f, 4.0f)
    val overridden = imageAspectOverride?.invoke(el.imageSrc)
    val rawImgAspect = if (overridden != null) {
        overridden.coerceIn(0.25f, 4.0f)
    } else {
        NativeStaticLayoutPager.getCachedAspectRatio(el.imageSrc)
            ?: ReaderImageCache.getBitmap(el.imageSrc)?.takeIf { it.height > 0 }?.let {
                (it.width.toFloat() / it.height.toFloat()).coerceIn(0.25f, 4.0f)
            }
            ?: safeFallback
    }
    if (!isMangaScrollMode && abs(rawImgAspect - safeFallback) / safeFallback.coerceAtLeast(0.1f) > 0.38f) return null
    // Only snap near-cover aspect ratio to coverAspect on Chapter 0 Page 0 (the actual cover page).
    // Interior manga pages (e.g. Ch 32 with aspect 0.661 vs volume cover 0.696) MUST keep their exact
    // rawImgAspect so opening or closing never crops top & bottom panels then snaps back!
    val effectiveAspect = if (
        !isMangaScrollMode &&
        chapterIndex == 0 &&
        pageIndex == 0 &&
        textSlices.isEmpty() &&
        abs(rawImgAspect - safeFallback) / safeFallback.coerceAtLeast(0.1f) <= 0.06f
    ) {
        safeFallback
    } else {
        rawImgAspect
    }
    if (isMangaScrollMode) {
        // Vertical scroll-mode manga renders full-width flush at top = 0 with 0.dp corners —
        // never apply paged-mode topMarginPx or 10.dp rounded corners (prevents top dark band flash!).
        val fullW = screenWidthPx.coerceAtLeast(1).toFloat()
        val fullH = (fullW / effectiveAspect.coerceIn(0.20f, 4.0f)).coerceAtLeast(1f)
        return HeroCoverTarget(
            imageSrc = el.imageSrc,
            rect = Rect(0f, 0f, fullW, fullH),
            cornerRadiusDp = 0f,
        )
    }
    val rect = computeFittedCoverRectInBox(
        boxLeft = horizontalMarginPx.toFloat(),
        boxTop = topMarginPx + el.yOffset,
        boxWidth = contentWidthPx.toFloat(),
        boxHeight = el.height,
        imageAspect = effectiveAspect,
    )
    return HeroCoverTarget(
        imageSrc = el.imageSrc,
        rect = rect,
        cornerRadiusDp = 10f,
    )
}

internal fun predictInitialCoverTargetForPage0(
    book: BookEntry,
    horizontalMarginPx: Int,
    topMarginPx: Int,
    contentWidthPx: Int,
    contentHeightPx: Int,
    coverAspect: Float,
    matchedCoverSrcOverride: String? = null,
): HeroCoverTarget? {
    if (book.coverPath.isNullOrBlank()) return null
    if (book.format != com.squartor.reader.model.BookFormat.epub && matchedCoverSrcOverride == null) return null
    val targetCh = book.currentChapterIndex.coerceIn(0, (book.chapters.size - 1).coerceAtLeast(0))
    val targetPg = book.currentPage.coerceAtLeast(0)
    val ch = book.chapters.getOrNull(targetCh)
    val cachedBlocks = runCatching { ReaderPreloadCache.getBlocks(book.id, targetCh) }.getOrNull()
    if (matchedCoverSrcOverride == null) {
        if (ch == null) return null
        val isSingleImageTarget = if (cachedBlocks != null) {
            if (targetPg == 0) {
                val first = cachedBlocks.firstOrNull()
                first != null && (
                    first.kind.equals("image", ignoreCase = true) ||
                        (!first.imageSrc.isNullOrBlank() && first.text.isBlank())
                    )
            } else {
                cachedBlocks.all { b ->
                    b.kind.equals("image", ignoreCase = true) ||
                        (!b.imageSrc.isNullOrBlank() && b.text.isBlank())
                }
            }
        } else {
            val chWords = ch.wordCount ?: 0
            val titleLower = ch.title.trim().lowercase()
            val hrefLower = ch.href.trim().lowercase()
            val isImageChapterLabel = titleLower.contains("封面") ||
                titleLower.contains("表紙") ||
                titleLower.contains("cover") ||
                titleLower.contains("彩页") ||
                titleLower.contains("插图") ||
                titleLower.contains("插画") ||
                titleLower.contains("口绘") ||
                titleLower.contains("扉页") ||
                hrefLower.contains("cover") ||
                hrefLower.contains("titlepage") ||
                hrefLower.contains("illust") ||
                hrefLower.contains("color")
            if (targetCh == 0 && targetPg == 0) {
                chWords <= 60 || isImageChapterLabel
            } else {
                chWords <= 30 && isImageChapterLabel
            }
        }
        if (!isSingleImageTarget) return null
    }
    val safeWidth = contentWidthPx.coerceAtLeast(120).toFloat()
    val safeHeight = contentHeightPx.coerceAtLeast(180).toFloat()
    val safeAspect = coverAspect.coerceIn(0.25f, 4.0f)
    val resolvedSrc = matchedCoverSrcOverride
        ?: cachedBlocks?.getOrNull(targetPg)?.takeIf {
            it.kind.equals("image", ignoreCase = true) || (!it.imageSrc.isNullOrBlank() && it.text.isBlank())
        }?.let { (it.imageSrc ?: it.text).trim() }?.takeIf { it.isNotEmpty() }
        ?: PREDICTED_COVER_TARGET_SENTINEL
    // Never write volume coverAspect into NativeStaticLayoutPager's aspectRatioCache before reading
    // the real image bounds (prevents interior manga pages from laying out at cover aspect then snapping).
    val desiredHeight = (safeWidth / safeAspect).coerceIn(safeHeight * 0.18f, safeHeight * 0.96f)
    val finalHeight = minOf(desiredHeight, safeHeight)
    val centeredY = if (finalHeight >= safeHeight * 0.60f) {
        ((safeHeight - finalHeight) * 0.5f).coerceAtLeast(0f)
    } else {
        0f
    }
    val rect = computeFittedCoverRectInBox(
        boxLeft = horizontalMarginPx.toFloat(),
        boxTop = topMarginPx + centeredY,
        boxWidth = safeWidth,
        boxHeight = finalHeight,
        imageAspect = safeAspect,
    )
    return HeroCoverTarget(
        imageSrc = resolvedSrc,
        rect = rect,
        cornerRadiusDp = 10f,
    )
}

internal object ReaderVolumeKeyBridge {
    @Volatile
    var onVolumeKeyAction: ((isVolumeUp: Boolean, isActionDown: Boolean, repeatCount: Int) -> Boolean)? = null
}

internal fun computeOverallReaderProgress(
    displayChapterIndex: Int,
    currentPageIndex: Int,
    pageCount: Int,
    chapterCount: Int,
    isScrollAtBookEnd: Boolean = false,
    chapters: List<ReaderChapter> = emptyList(),
    scopeByComicTrack: Boolean = false,
): Double {
    return computeWeightedReadingProgress(
        chapters = chapters,
        chapterCountFallback = chapterCount,
        chapterIndex = displayChapterIndex,
        page = currentPageIndex,
        pageCount = pageCount,
        isScrollAtBookEnd = isScrollAtBookEnd,
        scopeByComicTrack = scopeByComicTrack,
    )
}

internal class ScrollAnchorHolder(
    var key: String? = null,
    var offset: Int = 0,
)

internal data class ReaderProgressReportSnapshot(
    val chapterIndex: Int,
    val pageIndex: Int,
    val pageCount: Int,
    val overallProgress: Double,
)

internal class ReaderViewportCallbacksHolder {
    var liveChapterPageLookup: (Int) -> ComposedPage? = { null }
    var onImageDecoded: (String) -> Unit = {}
    var onImageLongPress: (String, Rect?) -> Unit = { _, _ -> }
    var onTapAnnotation: (ReaderAnnotation, Rect) -> Unit = { _, _ -> }
    var onTapCharacterNote: (CharacterNote, Rect) -> Unit = { _, _ -> }
    var onLongPressText: (CharHitResult, Offset) -> Unit = { _, _ -> }
    var onDragSelectionHandle: (Boolean, Offset) -> Unit = { _, _ -> }
    var onDragSelectionHandleEnd: () -> Unit = {}
}

internal class ReaderChromeDisplaySnapshot(
    var book: BookEntry,
    var displayChapterIndex: Int,
    var displayChapterTitle: String,
    var currentPageIndex: Int,
    var pageCount: Int,
    var overallProgress: Double,
    var hasBookmarkHere: Boolean,
    var returnToPositionLabel: String?,
    var totalReadSeconds: Long,
)

internal class ReaderChromeCallbacksHolder {
    var onOverlayStateChange: (ReaderOverlayState) -> Unit = {}
    var onTocShowsBookmarksChange: (Boolean) -> Unit = {}
    var onToggleCurrentPageBookmark: () -> Unit = {}
    var onRequestExternalJump: (Int, Int) -> Unit = { _, _ -> }
    var onSelectBookmark: (BookBookmark) -> Unit = {}
    var onResetBookOverride: (() -> Unit)? = null
    var onPromoteBookOverrideToGlobal: (() -> Unit)? = null
    var onTypographyPreviewActiveChange: (Boolean) -> Unit = {}
    var onTypographyDragDraftChanged: (ReaderTypographyDragDraft?) -> Unit = {}
    var onTypographyDragCommit: (ReaderTypographyDragDraft) -> Unit = {}
    var onOverlayVisualVisibleChanged: (Boolean) -> Unit = {}
    var onLensModeChanged: (Boolean) -> Unit = {}
    var onSettingsBackdropSuspendChanged: (Boolean) -> Unit = {}
    var onLensPreviewBaselineChanged: (ReadingStyle?) -> Unit = {}
    var onSearchQueryChange: (String) -> Unit = {}
    var onSelectSearchHit: (BookSearchHit, Int) -> Unit = { _, _ -> }
    var onStepSearchHit: (Int) -> Unit = {}
    var resolveChapterThumbSrc: suspend (Int) -> String? = { null }
    var onOpenGalleryImage: (BookImageItem, Int, Rect?) -> Unit = { _, _, _ -> }
    var onLocateImageInText: (BookImageItem) -> Unit = {}
    var onReturnToPreviousPosition: (() -> Unit)? = null
    var onPageWheelJumpToPage: (Int) -> Unit = {}
    var onPageWheelSelectChapter: (Int) -> Unit = {}
    var onShareExcerpt: () -> Unit = {}
    var onSelectAnnotation: (ReaderAnnotation) -> Unit = {}
    var onDeleteAnnotation: (String) -> Unit = {}
    var onExportMarkdown: (() -> Unit)? = null
    var onStartOrToggleTts: () -> Unit = {}
    var onOpenListenFromStrip: (Rect?) -> Unit = {}
    var onCycleTtsSpeed: () -> Unit = {}
    var onSetTtsSpeechRate: (Float) -> Unit = {}
    var onSetTtsSleepTimer: (Int?, Boolean) -> Unit = { _, _ -> }
    var onSelectTtsVoice: (String?) -> Unit = {}
    var onSetTtsFollowHighlight: (Boolean) -> Unit = {}
    var onStopTts: () -> Unit = {}
}

@Composable
internal fun ReaderTypographyPreviewOverlaySlot(
    typographyDragDraftState: MutableState<ReaderTypographyDragDraft?>,
    pendingTypographyCommitDraftState: MutableState<ReaderTypographyDragDraft?>,
    pendingTypographyTargetSigState: MutableState<String?>,
    frozenTypographySnapshotPageState: MutableState<ComposedPage?>,
    chapterPaginatedSigMap: Map<Int, String>,
    currentChapterIndex: Int,
    currentTargetSignature: String,
    baseStyle: ReadingStyle,
    readerPaper: ReaderPalette,
    footnoteAccentArgb: Int,
    topMarginPx: Int,
    contentHeightPx: Int,
    baseContentWidthPx: Int,
    isPaperDark: Boolean,
    density: Float,
) {
    val activeDragDraft = typographyDragDraftState.value
    val pendingCommitDraft = pendingTypographyCommitDraftState.value
    val expectedTargetSig = pendingTypographyTargetSigState.value
    val frozenPage = frozenTypographySnapshotPageState.value
    val activePreviewDraft = activeDragDraft ?: pendingCommitDraft
    val chapterReadyForCommit = expectedTargetSig != null &&
        currentTargetSignature == expectedTargetSig &&
        chapterPaginatedSigMap[currentChapterIndex] == expectedTargetSig

    LaunchedEffect(pendingCommitDraft, expectedTargetSig, chapterReadyForCommit) {
        if (pendingCommitDraft != null) {
            if (chapterReadyForCommit) {
                withFrameNanos { }
                pendingTypographyCommitDraftState.value = null
                pendingTypographyTargetSigState.value = null
                if (typographyDragDraftState.value == null) {
                    frozenTypographySnapshotPageState.value = null
                }
            } else {
                delay(650L)
                pendingTypographyCommitDraftState.value = null
                pendingTypographyTargetSigState.value = null
                if (typographyDragDraftState.value == null) {
                    frozenTypographySnapshotPageState.value = null
                }
            }
        }
    }

    if (activePreviewDraft != null && frozenPage != null) {
        ReaderFixedPageTypographyPreviewCanvas(
            snapshotPage = frozenPage,
            draft = activePreviewDraft,
            baseStyle = baseStyle,
            readerPaper = readerPaper,
            footnoteAccentArgb = footnoteAccentArgb,
            topMarginPx = topMarginPx,
            contentHeightPx = contentHeightPx,
            baseContentWidthPx = baseContentWidthPx,
            isPaperDark = isPaperDark,
            isInteractiveDrag = activeDragDraft != null,
            density = density,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
