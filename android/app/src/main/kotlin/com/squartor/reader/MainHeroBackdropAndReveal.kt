package com.squartor.reader

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Rect as AndroidRect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.TxtStreamEngine
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.HeroLandingSlotKind
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.PageElement
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderImageCache
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.computeReaderPaginationMetrics
import com.squartor.reader.ui.reader.decodeReaderImageBitmap
import com.squartor.reader.ui.screens.SpineCreaseBitmapCache
import com.squartor.reader.ui.state.AppViewModel
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Stable
internal class ThemeCircularRevealState(
    val oldSnapshotLayer: GraphicsLayer,
    val revealClipPath: Path,
    val revealRuntimeShader: RuntimeShader?,
    val revealShaderBrush: ShaderBrush?,
    val prewarmTransparentBitmap: Bitmap?,
    val revealShaderMatrix: Matrix,
) {
    var reusableRevealBitmap by mutableStateOf<Bitmap?>(null)
    var pendingCaptureSignal by mutableStateOf<CompletableDeferred<Unit>?>(null)
    var frozenOldSnapshotBitmap by mutableStateOf<ImageBitmap?>(null)
    var frozenOldRevealAndroidBitmap by mutableStateOf<Bitmap?>(null)
    var isThemeRevealing by mutableStateOf(false)
    var revealOrigin by mutableStateOf(Offset.Zero)
    var revealFraction by mutableFloatStateOf(1f)
    var revealJob by mutableStateOf<Job?>(null)
    val revealTokenRef = intArrayOf(0)
    var runRevealShaderPrewarm by mutableStateOf(false)
    var revealShaderPrewarmed by mutableStateOf(false)

    fun triggerCircularThemeToggle(
        originInRoot: Offset,
        view: View,
        viewModel: AppViewModel,
        isSystemDark: Boolean,
        isRobolectric: Boolean,
        scope: CoroutineScope,
    ) {
        val currentStyleSnapshot = viewModel.style.value
        val nextMode = currentStyleSnapshot.nextCycleBrightnessMode(isSystemDark)
        val willFlipBrightness = currentStyleSnapshot.copy(brightnessMode = nextMode)
            .isEffectiveLight(isSystemDark) != currentStyleSnapshot.isEffectiveLight(isSystemDark)
        val myToken = ++revealTokenRef[0]
        revealJob?.cancel()
        pendingCaptureSignal?.let { if (!it.isCompleted) it.cancel() }
        pendingCaptureSignal = null
        isThemeRevealing = false
        frozenOldSnapshotBitmap = null
        frozenOldRevealAndroidBitmap = null
        revealFraction = 1f

        // Transitions that keep effective light/dark unchanged (e.g. light -> system on light device)
        // must not freeze/capture a full-screen snapshot or flash a circular reveal.
        if (!willFlipBrightness) {
            viewModel.toggleDayNight(isSystemDark)
            return
        }

        val w = view.width
        val h = view.height
        val effectiveOrigin = if (originInRoot.x > 0f && originInRoot.y > 0f) {
            originInRoot
        } else {
            Offset(w * 0.90f, h * 0.08f)
        }
        revealOrigin = effectiveOrigin
        revealFraction = 0f

        revealJob = scope.launch {
            var capturedBitmap: ImageBitmap? = null
            var capturedAndroidBitmap: Bitmap? = null
            val window = (view.context as? Activity)?.window
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                !isRobolectric &&
                window != null &&
                view.isAttachedToWindow &&
                w > 1 &&
                h > 1
            ) {
                capturedBitmap = withTimeoutOrNull(120L) {
                    suspendCancellableCoroutine { cont ->
                        val bmp = reusableRevealBitmap?.takeIf {
                            !it.isRecycled && it.width == w && it.height == h
                        } ?: runCatching {
                            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        }.getOrNull()?.also { created ->
                            if (w.toLong() * h.toLong() * 4L <= 32L * 1024L * 1024L) {
                                reusableRevealBitmap = created
                            }
                        }
                        if (bmp == null) {
                            if (cont.isActive) cont.resume(null)
                            return@suspendCancellableCoroutine
                        }
                        val loc = IntArray(2)
                        view.getLocationInWindow(loc)
                        val srcRect = AndroidRect(loc[0], loc[1], loc[0] + w, loc[1] + h)
                        try {
                            PixelCopy.request(
                                window,
                                srcRect,
                                bmp,
                                { copyResult ->
                                    if (!cont.isActive) return@request
                                    if (copyResult == PixelCopy.SUCCESS) {
                                        bmp.prepareToDraw()
                                        capturedAndroidBitmap = bmp
                                        cont.resume(bmp.asImageBitmap())
                                    } else {
                                        cont.resume(null)
                                    }
                                },
                                Handler(Looper.getMainLooper()),
                            )
                        } catch (_: Throwable) {
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                }
                if (revealTokenRef[0] != myToken) return@launch
            }

            if (capturedBitmap == null) {
                val captureSignal = CompletableDeferred<Unit>()
                pendingCaptureSignal = captureSignal
                // Fallback when PixelCopy is unavailable (e.g. headless/Robolectric tests)
                withTimeoutOrNull(80L) {
                    captureSignal.await()
                }
                if (revealTokenRef[0] != myToken) return@launch
                pendingCaptureSignal = null
                capturedBitmap = runCatching { oldSnapshotLayer.toImageBitmap() }.getOrNull()
                if (revealTokenRef[0] != myToken) return@launch
            }

            frozenOldSnapshotBitmap = capturedBitmap
            frozenOldRevealAndroidBitmap = capturedAndroidBitmap
            isThemeRevealing = capturedBitmap != null
            viewModel.toggleDayNight(isSystemDark)

            if (capturedBitmap == null) {
                revealFraction = 1f
                isThemeRevealing = false
                return@launch
            }
            try {
                // 等待两帧让全应用深浅色重组与 themeRevealCacheLayer 录制在 revealFraction=0（旧屏完美遮盖）时完成，
                // 彻底避免首帧重排卡顿吃掉圆形扩散前 100ms 导致“点击怪异+跳帧”
                if (!isRobolectric) {
                    withFrameNanos { }
                    if (revealTokenRef[0] != myToken) return@launch
                    withFrameNanos { }
                    if (revealTokenRef[0] != myToken) return@launch
                }
                animate(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                ) { value, _ -> revealFraction = value }
            } finally {
                if (revealTokenRef[0] == myToken) {
                    isThemeRevealing = false
                    frozenOldSnapshotBitmap = null
                    frozenOldRevealAndroidBitmap = null
                    revealFraction = 1f
                }
            }
        }
    }
}

@Composable
internal fun rememberThemeCircularRevealState(
    isRobolectric: Boolean,
    isPowerSave: Boolean,
): ThemeCircularRevealState {
    val oldSnapshotLayer = rememberGraphicsLayer()
    val revealClipPath = remember { Path() }
    val revealRuntimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            RuntimeShader(
                """
                uniform shader image;
                uniform float2 center;
                uniform float radius;
                uniform float feather;
                half4 main(float2 coord) {
                    float d = distance(coord, center);
                    float alpha = smoothstep(radius - feather, radius + feather, d);
                    return image.eval(coord) * alpha;
                }
                """.trimIndent(),
            )
        } else {
            null
        }
    }
    val revealShaderBrush = remember(revealRuntimeShader) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && revealRuntimeShader != null) {
            object : ShaderBrush() {
                override fun createShader(size: Size): Shader = revealRuntimeShader
            }
        } else {
            null
        }
    }
    val prewarmTransparentBitmap = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        } else {
            null
        }
    }
    val revealShaderMatrix = remember { Matrix() }
    val state = remember(
        oldSnapshotLayer,
        revealClipPath,
        revealRuntimeShader,
        revealShaderBrush,
        prewarmTransparentBitmap,
        revealShaderMatrix,
    ) {
        ThemeCircularRevealState(
            oldSnapshotLayer = oldSnapshotLayer,
            revealClipPath = revealClipPath,
            revealRuntimeShader = revealRuntimeShader,
            revealShaderBrush = revealShaderBrush,
            prewarmTransparentBitmap = prewarmTransparentBitmap,
            revealShaderMatrix = revealShaderMatrix,
        )
    }
    LaunchedEffect(isRobolectric, isPowerSave, state) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !isRobolectric &&
            !isPowerSave &&
            !state.revealShaderPrewarmed
        ) {
            delay(2_400L)
            if (!state.revealShaderPrewarmed) {
                state.runRevealShaderPrewarm = true
                withFrameNanos { }
                state.runRevealShaderPrewarm = false
            }
        }
    }
    return state
}

@Composable
internal fun MainThemeCircularRevealOverlay(
    revealState: ThemeCircularRevealState,
) {
    val cachedRevealBitmapShader = remember(revealState.frozenOldRevealAndroidBitmap, revealState.isThemeRevealing) {
        val bmp = revealState.frozenOldRevealAndroidBitmap
        if (revealState.isThemeRevealing && bmp != null && !bmp.isRecycled) {
            BitmapShader(
                bmp,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
        } else {
            null
        }
    }
    val cachedPrewarmShader = remember(revealState.prewarmTransparentBitmap) {
        val bmp = revealState.prewarmTransparentBitmap
        if (bmp != null && !bmp.isRecycled) {
            BitmapShader(
                bmp,
                Shader.TileMode.CLAMP,
                Shader.TileMode.CLAMP,
            )
        } else {
            null
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(999f)
            .graphicsLayer()
            .drawWithContent {
                if (revealState.runRevealShaderPrewarm &&
                    !revealState.revealShaderPrewarmed &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    revealState.revealRuntimeShader != null &&
                    revealState.revealShaderBrush != null &&
                    cachedPrewarmShader != null
                ) {
                    revealState.revealRuntimeShader.setInputShader("image", cachedPrewarmShader)
                    revealState.revealRuntimeShader.setFloatUniform("center", 1f, 1f)
                    revealState.revealRuntimeShader.setFloatUniform("radius", 10f)
                    revealState.revealRuntimeShader.setFloatUniform("feather", 2f)
                    drawRect(brush = revealState.revealShaderBrush, size = Size(2f, 2f))
                    revealState.revealShaderPrewarmed = true
                }
                val snapshot = revealState.frozenOldSnapshotBitmap
                val p = revealState.revealFraction.coerceIn(0f, 1f)
                if (revealState.isThemeRevealing && snapshot != null && p < 0.999f) {
                    val w = size.width
                    val h = size.height
                    if (w > 1f && h > 1f) {
                        val startRadius = 12.dp.toPx()
                        val maxDx = max(revealState.revealOrigin.x, w - revealState.revealOrigin.x)
                        val maxDy = max(revealState.revealOrigin.y, h - revealState.revealOrigin.y)
                        val endRadius = (hypot(maxDx, maxDy) / 0.85f).coerceAtLeast(startRadius + 1f)
                        val currentRadius = startRadius + (endRadius - startRadius) * p
                        val bmp = revealState.frozenOldRevealAndroidBitmap
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            revealState.revealRuntimeShader != null &&
                            revealState.revealShaderBrush != null &&
                            cachedRevealBitmapShader != null &&
                            bmp != null &&
                            !bmp.isRecycled
                        ) {
                            val bw = bmp.width.coerceAtLeast(1).toFloat()
                            val bh = bmp.height.coerceAtLeast(1).toFloat()
                            if (abs(bw - w) > 0.5f || abs(bh - h) > 0.5f) {
                                revealState.revealShaderMatrix.setScale(w / bw, h / bh)
                                cachedRevealBitmapShader.setLocalMatrix(revealState.revealShaderMatrix)
                            } else {
                                revealState.revealShaderMatrix.reset()
                                cachedRevealBitmapShader.setLocalMatrix(revealState.revealShaderMatrix)
                            }
                            revealState.revealRuntimeShader.setInputShader("image", cachedRevealBitmapShader)
                            revealState.revealRuntimeShader.setFloatUniform("center", revealState.revealOrigin.x, revealState.revealOrigin.y)
                            revealState.revealRuntimeShader.setFloatUniform("radius", currentRadius)
                            revealState.revealRuntimeShader.setFloatUniform("feather", (1.5f * density).coerceIn(1.5f, 4f))
                            drawRect(brush = revealState.revealShaderBrush, size = size)
                        } else {
                            revealState.revealClipPath.reset()
                            revealState.revealClipPath.addOval(
                                Rect(
                                    left = revealState.revealOrigin.x - currentRadius,
                                    top = revealState.revealOrigin.y - currentRadius,
                                    right = revealState.revealOrigin.x + currentRadius,
                                    bottom = revealState.revealOrigin.y + currentRadius,
                                ),
                            )
                            clipPath(revealState.revealClipPath, clipOp = ClipOp.Difference) {
                                drawImage(
                                    image = snapshot,
                                    dstSize = IntSize(
                                        w.roundToInt().coerceAtLeast(1),
                                        h.roundToInt().coerceAtLeast(1),
                                    ),
                                )
                            }
                        }
                    }
                }
            },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainReaderPrewarmEffects(
    activeReaderBookIdState: State<String?>,
    books: List<BookEntry>,
    style: ReadingStyle,
    isLight: Boolean,
    dynamicSeed: Color?,
    palette: AppPalette,
    resolveRootSizePx: () -> Pair<Float, Float>,
    rootDensity: Density,
    context: Context,
    isRobolectric: Boolean,
    readyForInitialPrewarm: Boolean,
    ambientHeroBook: BookEntry?,
    glassReadingStyle: ReadingStyle,
    isThemeRevealingState: State<Boolean>,
    isTabPagerTransitioningState: State<Boolean>,
) {
    val preloadStatusTop = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val preloadCutoutTop = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val preloadSafeTopDp = maxOf(preloadStatusTop, preloadCutoutTop)
    val preloadNavBottom = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()
    val preloadSafeBottomDp = maxOf(preloadNavBottom, 12.dp)
    LaunchedEffect(
        readyForInitialPrewarm,
        ambientHeroBook?.id,
        ambientHeroBook?.readingOverride,
        books.size,
        glassReadingStyle,
        palette,
    ) {
        if (isRobolectric || !readyForInitialPrewarm || activeReaderBookIdState.value != null) return@LaunchedEffect
        // First: cheaply pre-blur the top Hero online comic's Detail header off-thread (~3ms)
        // right after launch settles so tapping the center Hero card immediately hits a warm blurred header!
        val topOnlineMeta = ambientHeroBook?.remoteComicMeta
        if (ambientHeroBook != null && topOnlineMeta != null) {
            delay(24L)
            val prewarmKey = "${topOnlineMeta.sourceKey}::${topOnlineMeta.comicId}"
            if (com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache.get(prewarmKey) == null) {
                val bmp = CoverAssetCache.getThumb(ambientHeroBook.id)?.asAndroidBitmap()
                    ?: CoverAssetCache.getRawCoverBitmap(ambientHeroBook.id)
                if (bmp != null && !bmp.isRecycled) {
                    withContext(Dispatchers.Default) {
                        com.squartor.reader.ui.screens.OnlineComicBlurredHeaderCache.getOrCreate(prewarmKey, bmp)
                    }
                }
            }
        }
        delay(900L)
        if (isThemeRevealingState.value || isTabPagerTransitioningState.value || activeReaderBookIdState.value != null) return@LaunchedEffect
        val recentCandidates = buildList {
            if (ambientHeroBook != null) add(ambientHeroBook)
            AppViewModel.sortRecentBooks(books).take(4).forEach { b ->
                if (none { it.id == b.id }) add(b)
            }
        }
        val (screenW, screenH) = resolveRootSizePx()
        val usesCoverTheme = style.themeColorSource == ThemeColorSource.bookCover
        for (candidate in recentCandidates) {
            if (activeReaderBookIdState.value != null || isThemeRevealingState.value || isTabPagerTransitioningState.value) return@LaunchedEffect
            val chCount = candidate.chapters.size.coerceAtLeast(1)
            val chIdx = candidate.currentChapterIndex.coerceIn(0, chCount - 1)
            val pgIdx = candidate.currentPage.coerceAtLeast(0)
            if (usesCoverTheme && !candidate.coverPath.isNullOrBlank() && CoverAssetCache.getExtractedCoverColor(candidate) == null) {
                CoverAssetCache.ensureLoaded(candidate)
            }
            if (candidate.format == com.squartor.reader.model.BookFormat.pdf) {
                // Pre-render the active PDF page off the main thread for the top hero book (0ms decode on Hero Open!)
                if (candidate.id == ambientHeroBook?.id) {
                    val renderWidthPx = screenW.roundToInt().coerceIn(720, 1080)
                    if (com.squartor.reader.data.PdfPageBitmapCache.getPage(candidate.id, renderWidthPx, chIdx) == null) {
                        withContext(Dispatchers.IO) {
                            val transient = com.squartor.reader.data.PdfRenderSession.open(
                                sourcePath = candidate.sourcePath,
                                bookDir = candidate.bookDir,
                                sourceUri = candidate.sourceUri,
                                bookId = null,
                            ) ?: return@withContext
                            try {
                                val safeIdx = chIdx.coerceIn(0, (transient.pageCount - 1).coerceAtLeast(0))
                                val rendered = transient.renderPageBitmap(safeIdx, renderWidthPx)
                                if (rendered != null) {
                                    com.squartor.reader.data.PdfPageBitmapCache.putPage(
                                        candidate.id,
                                        renderWidthPx,
                                        safeIdx,
                                        rendered,
                                    )
                                }
                            } finally {
                                transient.close()
                            }
                        }
                    }
                }
                continue
            }
            val effectiveCandidateStyle = style.applyOverride(candidate.readingOverride)
            val effectiveReaderPalette = if (usesCoverTheme) {
                val bookSeed = CoverAssetCache.getExtractedCoverColor(candidate)
                    ?: dynamicSeed
                    ?: AppThemeId.wallpaper.seedColor
                style.resolvePalette(isLight = isLight, dynamicSeedColor = bookSeed)
            } else {
                palette
            }
            val metrics = computeReaderPaginationMetrics(
                bookId = candidate.id,
                style = effectiveCandidateStyle,
                palette = effectiveReaderPalette,
                screenWidthPx = screenW.roundToInt(),
                screenHeightPx = screenH.roundToInt(),
                density = rootDensity.density,
                safeTopDp = preloadSafeTopDp,
                safeBottomDp = preloadSafeBottomDp,
            )
            val existingPages = ReaderPreloadCache.getPages(candidate.id, chIdx, "${metrics.signature}#0")
            val pages = if (existingPages != null) {
                existingPages
            } else {
                val blocks = ReaderPreloadCache.getBlocks(candidate.id, chIdx)
                    ?: withContext(Dispatchers.IO) {
                        readBookChapterBlocksSync(candidate, chIdx)
                    }.also {
                        ReaderPreloadCache.putBlocks(candidate.id, chIdx, it)
                    }
                if (activeReaderBookIdState.value != null || isThemeRevealingState.value || isTabPagerTransitioningState.value) return@LaunchedEffect
                val chTitle = candidate.chapters.getOrNull(chIdx)?.title ?: candidate.title
                withContext(Dispatchers.Default) {
                    NativeStaticLayoutPager.paginateChapter(
                        context = context,
                        chapterIndex = chIdx,
                        chapterTitle = chTitle,
                        blocks = blocks,
                        style = effectiveCandidateStyle,
                        contentWidthPx = metrics.contentWidthPx,
                        contentHeightPx = metrics.contentHeightPx,
                        density = rootDensity.density,
                        textColorArgb = metrics.textArgb,
                    )
                }.also { computed ->
                    ReaderPreloadCache.putPages(candidate.id, chIdx, "${metrics.signature}#0", computed)
                }
            }
            val targetPage = pages.getOrNull(pgIdx.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))
            val singleImgSrc = targetPage?.elements
                ?.filterIsInstance<PageElement.ImageSlice>()
                ?.singleOrNull()
                ?.imageSrc
            if (!singleImgSrc.isNullOrBlank() && ReaderImageCache.getBitmap(singleImgSrc) == null) {
                withContext(Dispatchers.IO) {
                    decodeReaderImageBitmap(singleImgSrc) { src ->
                        when {
                            src.startsWith("sq-cbz://", ignoreCase = true) ->
                                com.squartor.reader.data.CbzStreamEngine.readCbzImageBytes(src)
                            src.startsWith("sq-webcomic://", ignoreCase = true) ->
                                com.squartor.reader.comic.WebComicStreamEngine.readWebComicImageBytes(src)
                            src.startsWith("sq-mobi://", ignoreCase = true) ->
                                com.squartor.reader.data.MobiStreamEngine.readMobiImageBytes(src)
                            else -> EpubStreamEngine.readEpubImageBytes(src)
                        }
                    }
                }
            }
        }
    }
}

/**
 * [0.8] Pre-baked hollow 9-patch GPU outer drop shadow beneath the expanding Hero card.
 * Zero shadowElevation, zero dynamic Outline, zero RenderThread 3D shadow mesh tessellation.
 */
@Composable
internal fun HeroBackdropPrebakedShadowLayer(
    rootDensity: Density,
    isLight: Boolean,
    slotShadowConfig: HeroSlotShadowConfig,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    resolveCloseSeriesStackFade: () -> Float,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    resolveLandingClipRect: (() -> Rect?)? = null,
    landingClipCornerPx: Float = 0f,
) {
    remember { PrebakedOuterShadow.getBitmap() }
    val slotElevPx = with(rootDensity) { slotShadowConfig.elevationDp.dp.toPx() }
    val flightElevPx = with(rootDensity) { (if (isLight) 14.dp else 18.dp).toPx() }
    val slotTint = if (slotElevPx >= 0.5f) slotShadowConfig.tint else Color.Transparent
    val flightTint = if (isLight) Color.Black.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.44f)
    val scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val clipPath = remember { Path() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(0.8f)
            .drawBehind {
                val tx = heroExpandX.value.coerceIn(0f, 1f)
                val ty = heroExpandY.value.coerceIn(0f, 1f)
                val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                val fullyExpanded = tx >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                    ty >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                if (fullyExpanded) return@drawBehind
                val riseBlend = heroFlightSmoothstep01((tAvg - 0.06f) / 0.50f)
                val fullScreenFade = 1f - heroFlightSmoothstep01((tAvg - 0.86f) / 0.12f)
                val stackFade = resolveCloseSeriesStackFade()
                val curElevPx = heroFlightLerpFloat(slotElevPx, flightElevPx, riseBlend) * fullScreenFade * stackFade
                val shadowAlpha = resolveHeroShadowVisibility(curElevPx) * stackFade
                if (curElevPx <= 0.1f || shadowAlpha <= 0.003f) return@drawBehind
                val curTint = lerpColor(slotTint, flightTint, riseBlend)
                resolveCoverBoxState(scratch)
                val clipTarget = if (tAvg < 0.28f) resolveLandingClipRect?.invoke() else null
                if (clipTarget != null && clipTarget.width > 1f && clipTarget.height > 1f) {
                    val clipT = heroFlightSmoothstep01((tAvg / 0.28f).coerceIn(0f, 1f))
                    val cLeft = heroFlightLerpFloat(clipTarget.left, 0f, clipT)
                    val cTop = heroFlightLerpFloat(clipTarget.top, 0f, clipT)
                    val cRight = heroFlightLerpFloat(clipTarget.right, size.width, clipT)
                    val cBottom = heroFlightLerpFloat(clipTarget.bottom, size.height, clipT)
                    val cRad = heroFlightLerpFloat(landingClipCornerPx, 0f, clipT)
                    clipPath.rewind()
                    clipPath.addRoundRect(
                        RoundRect(
                            left = cLeft,
                            top = cTop,
                            right = cRight,
                            bottom = cBottom,
                            cornerRadius = CornerRadius(cRad, cRad),
                        ),
                    )
                    clipPath(clipPath) {
                        drawHeroSlotPrebakedShadow(
                            scope = this,
                            left = scratch[HeroGeo.HOST_LEFT],
                            top = scratch[HeroGeo.HOST_TOP],
                            width = scratch[HeroGeo.HOST_W],
                            height = scratch[HeroGeo.HOST_H],
                            elevationPx = curElevPx,
                            tint = curTint,
                            alpha = shadowAlpha,
                            cornerRadiusPx = scratch[HeroGeo.HOST_CORNER],
                        )
                    }
                } else {
                    drawHeroSlotPrebakedShadow(
                        scope = this,
                        left = scratch[HeroGeo.HOST_LEFT],
                        top = scratch[HeroGeo.HOST_TOP],
                        width = scratch[HeroGeo.HOST_W],
                        height = scratch[HeroGeo.HOST_H],
                        elevationPx = curElevPx,
                        tint = curTint,
                        alpha = shadowAlpha,
                        cornerRadiusPx = scratch[HeroGeo.HOST_CORNER],
                    )
                }
            },
    )
}

/**
 * [0.9] Shelf list / 3x3 grid landing ambient glow + double-back stacked series cards layer.
 * Matches ShelfListRowItem / ShelfBookGridPager 1:1 on landing.
 */
@Composable
internal fun HeroBackdropShelfGlowAndStackLayer(
    isGrid3Landing: Boolean,
    isDoubleBackSeriesClosing: Boolean,
    isLight: Boolean,
    shelfGlowAccent: Color?,
    heroGlowBitmap: ImageBitmap,
    heroGlowColorFilter: ColorFilter,
    activeReaderBookIdState: State<String?>,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    resolveHeroCoverCompositeAlpha: () -> Float,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    resolveBottomFadeAttenuation: () -> Float = { 1f },
) {
    val stackBackFill = remember(shelfGlowAccent, isLight) {
        val base = shelfGlowAccent ?: if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
        if (isLight) lerpColor(Color(0xFFE9EDF5), base, 0.24f) else lerpColor(Color(0xFF262B38), base, 0.34f)
    }
    val stackMidFill = remember(shelfGlowAccent, isLight) {
        val base = shelfGlowAccent ?: if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
        if (isLight) lerpColor(Color(0xFFF3F6FC), base, 0.14f) else lerpColor(Color(0xFF343B4D), base, 0.40f)
    }
    val stackRimColor = remember(shelfGlowAccent, isLight, isGrid3Landing) {
        if (isLight) {
            lerpColor(Color(0xFF334155), shelfGlowAccent ?: Color(0xFF334155), 0.35f).copy(alpha = 0.38f)
        } else {
            lerpColor(Color.White, shelfGlowAccent ?: Color.White, 0.32f).copy(
                alpha = if (isGrid3Landing) 0.56f else 0.54f,
            )
        }
    }
    val scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(0.9f)
            .drawBehind {
                val tx = heroExpandX.value.coerceIn(0f, 1f)
                val ty = heroExpandY.value.coerceIn(0f, 1f)
                val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                val heroAlphaNow = resolveHeroCoverCompositeAlpha().coerceIn(0f, 1f)
                val chromeReveal = if (activeReaderBookIdState.value == null) {
                    heroFlightSmoothstep01((0.52f - tAvg) / 0.50f) * heroAlphaNow
                } else {
                    (1f - heroFlightSmoothstep01(tAvg / 0.25f)) * heroAlphaNow
                }
                if (chromeReveal <= 0.005f) return@drawBehind
                resolveCoverBoxState(scratch)
                val curLeft = scratch[HeroGeo.HOST_LEFT]
                val curTop = scratch[HeroGeo.HOST_TOP]
                val curW = scratch[HeroGeo.HOST_W]
                val curH = scratch[HeroGeo.HOST_H]
                val peakAlpha = if (isGrid3Landing) {
                    when {
                        shelfGlowAccent != null && isLight -> 0.14f
                        shelfGlowAccent != null -> 0.18f
                        isLight -> 0.08f
                        else -> 0.10f
                    }
                } else {
                    when {
                        shelfGlowAccent != null && isLight -> 0.19f
                        shelfGlowAccent != null -> 0.27f
                        isLight -> 0.11f
                        else -> 0.14f
                    }
                }
                val glowRadius = curH * (if (isGrid3Landing) 0.64f else 0.72f)
                val glowCx = curLeft + curW * 0.50f
                val glowCy = curTop + curH * (if (isGrid3Landing) 0.54f else 0.52f)
                val diameterPx = (glowRadius * 2f).roundToInt().coerceAtLeast(1)
                val glowAttenuation = resolveBottomFadeAttenuation().coerceIn(0f, 1f)
                drawImage(
                    image = heroGlowBitmap,
                    dstOffset = IntOffset(
                        (glowCx - glowRadius).roundToInt(),
                        (glowCy - glowRadius).roundToInt(),
                    ),
                    dstSize = IntSize(diameterPx, diameterPx),
                    alpha = (peakAlpha * chromeReveal * glowAttenuation).coerceIn(0f, 1f),
                    colorFilter = heroGlowColorFilter,
                )
                if (isDoubleBackSeriesClosing) {
                    if (isGrid3Landing) {
                        // Match ShelfBookGridPager top-peeking 2-layer stacked series cards 1:1
                        val strokePx = 0.95.dp.toPx()
                        val rBack = 4.5.dp.toPx()
                        val rMid = 5.dp.toPx()
                        val insetBack = 8.dp.toPx()
                        val dyBack = (-6.2).dp.toPx() * chromeReveal
                        val hStrip = 13.dp.toPx()
                        val wBack = (curW - insetBack * 2f).coerceAtLeast(1f)
                        drawRoundRect(
                            color = stackBackFill.copy(alpha = 0.84f * chromeReveal),
                            topLeft = Offset(curLeft + insetBack, curTop + dyBack),
                            size = Size(wBack, hStrip),
                            cornerRadius = CornerRadius(rBack, rBack),
                        )
                        drawRoundRect(
                            color = stackRimColor.copy(alpha = stackRimColor.alpha * 0.78f * chromeReveal),
                            topLeft = Offset(curLeft + insetBack, curTop + dyBack),
                            size = Size(wBack, hStrip),
                            cornerRadius = CornerRadius(rBack, rBack),
                            style = Stroke(width = strokePx),
                        )
                        val insetMid = 4.dp.toPx()
                        val dyMid = (-3.2).dp.toPx() * chromeReveal
                        val wMid = (curW - insetMid * 2f).coerceAtLeast(1f)
                        drawRoundRect(
                            color = stackMidFill.copy(alpha = 0.96f * chromeReveal),
                            topLeft = Offset(curLeft + insetMid, curTop + dyMid),
                            size = Size(wMid, hStrip),
                            cornerRadius = CornerRadius(rMid, rMid),
                        )
                        drawRoundRect(
                            color = stackRimColor.copy(alpha = stackRimColor.alpha * chromeReveal),
                            topLeft = Offset(curLeft + insetMid, curTop + dyMid),
                            size = Size(wMid, hStrip),
                            cornerRadius = CornerRadius(rMid, rMid),
                            style = Stroke(width = strokePx),
                        )
                    } else {
                        val strokePx = 1.05.dp.toPx()
                        val rBack = 10.dp.toPx()
                        val rMid = 11.dp.toPx()
                        val dxBack = 9.5.dp.toPx() * chromeReveal
                        val dyBack = (-6.5).dp.toPx() * chromeReveal
                        val hBack = (curH - 9.dp.toPx()).coerceAtLeast(1f)
                        val wBack = (curW - 3.dp.toPx()).coerceAtLeast(1f)
                        drawRoundRect(
                            color = stackBackFill.copy(alpha = 0.86f * chromeReveal),
                            topLeft = Offset(curLeft + dxBack, curTop + dyBack),
                            size = Size(wBack, hBack),
                            cornerRadius = CornerRadius(rBack, rBack),
                        )
                        drawRoundRect(
                            color = stackRimColor.copy(alpha = stackRimColor.alpha * 0.78f * chromeReveal),
                            topLeft = Offset(curLeft + dxBack, curTop + dyBack),
                            size = Size(wBack, hBack),
                            cornerRadius = CornerRadius(rBack, rBack),
                            style = Stroke(width = strokePx),
                        )
                        val dxMid = 4.8.dp.toPx() * chromeReveal
                        val dyMid = (-3.2).dp.toPx() * chromeReveal
                        val hMid = (curH - 4.5.dp.toPx()).coerceAtLeast(1f)
                        val wMid = (curW - 1.5.dp.toPx()).coerceAtLeast(1f)
                        drawRoundRect(
                            color = stackMidFill.copy(alpha = 0.96f * chromeReveal),
                            topLeft = Offset(curLeft + dxMid, curTop + dyMid),
                            size = Size(wMid, hMid),
                            cornerRadius = CornerRadius(rMid, rMid),
                        )
                        drawRoundRect(
                            color = stackRimColor.copy(alpha = stackRimColor.alpha * chromeReveal),
                            topLeft = Offset(curLeft + dxMid, curTop + dyMid),
                            size = Size(wMid, hMid),
                            cornerRadius = CornerRadius(rMid, rMid),
                            style = Stroke(width = strokePx),
                        )
                    }
                }
            },
    )
}

/**
 * [0.95] Isolated paper background leaf inside the clipped Hero card container.
 * Decouples paperAlpha reads & repaints from the parent [1+2] DisplayList.
 */
@Composable
internal fun HeroBackdropPaperFillLeaf(
    activeReaderBookIdState: State<String?>,
    isAnnotationCardLaunch: Boolean = false,
    annotationCardBgColor: Color? = null,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    readerContentReveal: Animatable<Float, AnimationVector1D>,
    readerPaperBgState: State<Color>,
    resolveCoverBoxState: (FloatArray) -> Boolean,
) {
    val scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val tx = heroExpandX.value.coerceIn(0f, 1f)
                val ty = heroExpandY.value.coerceIn(0f, 1f)
                val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                val isClosingNowLocal = activeReaderBookIdState.value == null
                val fullyExpanded = tx >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                    ty >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                if (!isClosingNowLocal && fullyExpanded && revealT >= 0.995f) return@drawBehind
                if (isAnnotationCardLaunch && annotationCardBgColor != null) {
                    val bgT = if (!isClosingNowLocal) {
                        heroFlightSmoothstep01(((tAvg - 0.05f) / 0.32f).coerceIn(0f, 1f))
                    } else {
                        heroFlightSmoothstep01(((tAvg - 0.18f) / 0.44f).coerceIn(0f, 1f))
                    }
                    drawRect(color = lerpColor(annotationCardBgColor, readerPaperBgState.value, bgT))
                    return@drawBehind
                }
                val paperAlpha = if (isAnnotationCardLaunch || (!isClosingNowLocal && fullyExpanded)) {
                    1f
                } else {
                    resolveCoverBoxState(scratch)
                    scratch[HeroGeo.PAPER]
                }
                if (paperAlpha > 0.004f) {
                    drawRect(color = readerPaperBgState.value.copy(alpha = paperAlpha))
                }
            },
    )
}

/**
 * [2.5] Landing border, Stats poster vignette & crisp frame, series progress bar,
 * 6dp skeuomorphic spine crease, and series floating MoreHoriz orb decoration layer (zIndex 2f).
 */
@Composable
internal fun HeroLandingChromeDecorationLayer(
    effectiveLandingBook: BookEntry,
    effectiveLandingSlotKind: HeroLandingSlotKind,
    landingPalette: AppPalette,
    landingProgressProvider: () -> Double,
    landingFinishedProvider: () -> Boolean,
    isLight: Boolean,
    screenW: Float,
    screenH: Float,
    rootDensity: Density,
    activeReaderBookIdState: State<String?>,
    launchedFromSeriesSheetState: State<Boolean>,
    shelfSeriesSheetOpenState: State<Boolean>,
    heroExpandX: Animatable<Float, AnimationVector1D>,
    heroExpandY: Animatable<Float, AnimationVector1D>,
    resolveHeroCoverCompositeAlpha: () -> Float,
    resolveCoverBoxState: (FloatArray) -> Boolean,
    resolveHeroSeriesClipRect: () -> Rect?,
) {
    val seriesClipCornerPx = with(rootDensity) { 28.dp.toPx() }
    val heroSeriesGridMinWidthPx = with(rootDensity) { 72.dp.toPx() }
    val heroOrbSizePx = with(rootDensity) { 26.dp.toPx() }
    val heroOrbPadPx = with(rootDensity) { 5.dp.toPx() }
    val heroSeriesProgressHPx = with(rootDensity) { 3.dp.toPx() }
    val heroRimStrokeNormalPx = with(rootDensity) { 0.7.dp.toPx() }
    val heroRimStrokeSeriesPx = with(rootDensity) { 0.5.dp.toPx() }
    val seriesClipPath = remember { Path() }
    val heroProgressClipPath = remember { Path() }
    val scratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }
    val orbScratch = remember { FloatArray(HERO_GEOMETRY_SIZE) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(2f)
            .drawBehind {
                val tx = heroExpandX.value.coerceIn(0f, 1f)
                val ty = heroExpandY.value.coerceIn(0f, 1f)
                val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                val heroAlphaNow = resolveHeroCoverCompositeAlpha().coerceIn(0f, 1f)
                val chromeReveal = if (activeReaderBookIdState.value == null) {
                    heroFlightSmoothstep01((0.52f - tAvg) / 0.50f) * heroAlphaNow
                } else {
                    (1f - heroFlightSmoothstep01(tAvg / 0.25f)) * heroAlphaNow
                }
                if (chromeReveal <= 0.005f) return@drawBehind
                val slotKind = effectiveLandingSlotKind
                val isSeriesGridLanding = slotKind == HeroLandingSlotKind.SeriesGrid &&
                    launchedFromSeriesSheetState.value &&
                    shelfSeriesSheetOpenState.value
                val isShelfListLanding = slotKind == HeroLandingSlotKind.ShelfList
                val isShelfGrid3Landing = slotKind == HeroLandingSlotKind.ShelfGrid3
                val isReadingNowRecentLanding = slotKind == HeroLandingSlotKind.ReadingNowRecent
                val isStatsPosterLanding = slotKind == HeroLandingSlotKind.StatsPosterTile
                if (!isSeriesGridLanding && !isShelfListLanding && !isShelfGrid3Landing && !isReadingNowRecentLanding && !isStatsPosterLanding) {
                    return@drawBehind
                }
                // 描边/进度条跟随“有效封面框”：seamless 取封面框，否则取 card（二者均来自 HeroFrameGeometry 同一帧结果，无重算）。
                val hasSeamlessBox = resolveCoverBoxState(scratch)
                val curLeft = if (hasSeamlessBox) scratch[0] else scratch[HeroGeo.CARD_LEFT]
                val curTop = if (hasSeamlessBox) scratch[1] else scratch[HeroGeo.CARD_TOP]
                val curW = if (hasSeamlessBox) scratch[2] else scratch[HeroGeo.CARD_W]
                val curH = if (hasSeamlessBox) scratch[3] else scratch[HeroGeo.CARD_H]
                val fullyExpanded = tx >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD &&
                    ty >= HeroMotionSpec.FULLY_EXPANDED_THRESHOLD
                val curCornerPx = if (fullyExpanded) {
                    0f
                } else if (hasSeamlessBox) {
                    scratch[4]
                } else {
                    scratch[HeroGeo.CARD_CORNER]
                }

                fun drawLandingRimAndBar() {
                    if (isStatsPosterLanding) {
                        // Exact 1:1 handoff with StatsScreen's focused uncropped cover:
                        // subtle perimeter radial vignette + bottom cushion + crisp 2dp white / 1dp dark frame!
                        heroProgressClipPath.rewind()
                        heroProgressClipPath.addRoundRect(
                            RoundRect(
                                left = curLeft,
                                top = curTop,
                                right = curLeft + curW,
                                bottom = curTop + curH,
                                cornerRadius = CornerRadius(curCornerPx, curCornerPx),
                            ),
                        )
                        clipPath(heroProgressClipPath) {
                            val rad = hypot(curW, curH) * 0.56f
                            drawRect(
                                brush = Brush.radialGradient(
                                    0.00f to Color.Transparent,
                                    0.48f to Color(0xFF05060B).copy(alpha = 0.04f * chromeReveal),
                                    0.76f to Color(0xFF05060B).copy(alpha = 0.22f * chromeReveal),
                                    1.00f to Color(0xFF05060B).copy(alpha = 0.44f * chromeReveal),
                                    center = Offset(curLeft + curW * 0.5f, curTop + curH * 0.44f),
                                    radius = rad.coerceAtLeast(1f),
                                ),
                                topLeft = Offset(curLeft, curTop),
                                size = Size(curW, curH),
                            )
                            drawRect(
                                brush = Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.54f to Color.Transparent,
                                    0.80f to Color(0xFF05060B).copy(alpha = 0.28f * chromeReveal),
                                    1.00f to Color(0xFF05060B).copy(alpha = 0.54f * chromeReveal),
                                    startY = curTop,
                                    endY = curTop + curH,
                                ),
                                topLeft = Offset(curLeft, curTop),
                                size = Size(curW, curH),
                            )
                        }
                        val outerPx = 2.dp.toPx()
                        val innerPx = 1.dp.toPx()
                        val oHalf = outerPx * 0.5f
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.96f * chromeReveal),
                            topLeft = Offset(curLeft + oHalf, curTop + oHalf),
                            size = Size((curW - outerPx).coerceAtLeast(1f), (curH - outerPx).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius(curCornerPx, curCornerPx),
                            style = Stroke(width = outerPx),
                        )
                        val iOff = outerPx + innerPx * 0.5f
                        drawRoundRect(
                            color = Color(0xCC0A0B0F).copy(alpha = 0.80f * chromeReveal),
                            topLeft = Offset(curLeft + iOff, curTop + iOff),
                            size = Size((curW - iOff * 2f).coerceAtLeast(1f), (curH - iOff * 2f).coerceAtLeast(1f)),
                            cornerRadius = CornerRadius((curCornerPx - iOff).coerceAtLeast(0f), (curCornerPx - iOff).coerceAtLeast(0f)),
                            style = Stroke(width = innerPx),
                        )
                        return
                    }
                    val landingProgress = landingProgressProvider()
                    val landingFinished = landingFinishedProvider()
                    if (isSeriesGridLanding && (landingProgress > 0.0 || landingFinished)) {
                        heroProgressClipPath.rewind()
                        heroProgressClipPath.addRoundRect(
                            RoundRect(
                                left = curLeft,
                                top = curTop,
                                right = curLeft + curW,
                                bottom = curTop + curH,
                                cornerRadius = CornerRadius(curCornerPx, curCornerPx),
                            ),
                        )
                        val progFrac = if (landingFinished) 1f else landingProgress.toFloat().coerceIn(0.06f, 1f)
                        val barTop = curTop + curH - heroSeriesProgressHPx
                        clipPath(heroProgressClipPath) {
                            drawRect(
                                color = Color.Black.copy(alpha = 0.34f * chromeReveal),
                                topLeft = Offset(curLeft, barTop),
                                size = Size(curW, heroSeriesProgressHPx),
                            )
                            drawRect(
                                color = landingPalette.primary.copy(alpha = chromeReveal),
                                topLeft = Offset(curLeft, barTop),
                                size = Size(curW * progFrac, heroSeriesProgressHPx),
                            )
                        }
                    }
                    // Match BookCoverFrame's exact 6.dp left skeuomorphic spine crease so landing on
                    // ShelfGrid3 / ShelfList / ReadingNow never pops the left spine shadow mask on handoff.
                    if (!effectiveLandingBook.coverPath.isNullOrBlank() && chromeReveal > 0.005f && curW > 1f && curH > 1f) {
                        val creaseW = 6.dp.toPx().coerceAtMost(curW)
                        if (creaseW > 0.5f) {
                            val spineBmp = SpineCreaseBitmapCache.get(isLight)
                            heroProgressClipPath.rewind()
                            heroProgressClipPath.addRoundRect(
                                RoundRect(
                                    left = curLeft,
                                    top = curTop,
                                    right = curLeft + curW,
                                    bottom = curTop + curH,
                                    cornerRadius = CornerRadius(curCornerPx, curCornerPx),
                                ),
                            )
                            clipPath(heroProgressClipPath) {
                                drawImage(
                                    image = spineBmp,
                                    dstOffset = IntOffset(curLeft.roundToInt(), curTop.roundToInt()),
                                    dstSize = IntSize(
                                        width = creaseW.roundToInt().coerceAtLeast(1),
                                        height = curH.roundToInt().coerceAtLeast(1),
                                    ),
                                    alpha = chromeReveal,
                                )
                            }
                        }
                    }
                    val (rimColor, rimWidth) = when {
                        isReadingNowRecentLanding -> (
                            if (isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f)
                            ) to heroRimStrokeSeriesPx
                        isSeriesGridLanding -> (
                            if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f)
                            ) to heroRimStrokeSeriesPx
                        else -> (
                            if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.18f)
                            ) to heroRimStrokeNormalPx
                    }
                    drawRoundRect(
                        color = rimColor.copy(alpha = rimColor.alpha * chromeReveal),
                        topLeft = Offset(curLeft, curTop),
                        size = Size(curW, curH),
                        cornerRadius = CornerRadius(curCornerPx, curCornerPx),
                        style = Stroke(width = rimWidth),
                    )
                }

                val modalClipRect = resolveHeroSeriesClipRect()
                if (modalClipRect != null) {
                    val clipT = heroFlightSmoothstep01(tAvg / 0.35f)
                    val cLeft = heroFlightLerpFloat(modalClipRect.left, 0f, clipT)
                    val cTop = heroFlightLerpFloat(modalClipRect.top, 0f, clipT)
                    val cRight = heroFlightLerpFloat(modalClipRect.right, screenW, clipT)
                    val cBottom = heroFlightLerpFloat(modalClipRect.bottom, screenH, clipT)
                    val cRadius = heroFlightLerpFloat(seriesClipCornerPx, 0f, clipT)
                    seriesClipPath.rewind()
                    seriesClipPath.addRoundRect(
                        RoundRect(
                            left = cLeft,
                            top = cTop,
                            right = cRight,
                            bottom = cBottom,
                            cornerRadius = CornerRadius(cRadius, cRadius),
                        ),
                    )
                    clipPath(seriesClipPath) {
                        drawLandingRimAndBar()
                    }
                } else {
                    drawLandingRimAndBar()
                }
            },
    ) {
        if (launchedFromSeriesSheetState.value && shelfSeriesSheetOpenState.value) {
            val orbFillBrush = remember(isLight) {
                if (isLight) {
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.80f),
                        0.5f to Color(0xFFF6F7FB).copy(alpha = 0.72f),
                        1f to Color(0xFFEAEEF6).copy(alpha = 0.66f),
                    )
                } else {
                    Brush.verticalGradient(
                        0f to Color(0xFF333845).copy(alpha = 0.74f),
                        0.55f to Color(0xFF232732).copy(alpha = 0.66f),
                        1f to Color(0xFF171A22).copy(alpha = 0.60f),
                    )
                }
            }
            val orbRimBrush = remember(isLight) {
                if (isLight) {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.94f),
                        0.48f to Color.Black.copy(alpha = 0.10f),
                        1f to Color.White.copy(alpha = 0.64f),
                        start = Offset.Zero,
                        end = Offset(72f, 72f),
                    )
                } else {
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.58f),
                        0.48f to Color.White.copy(alpha = 0.14f),
                        1f to Color.White.copy(alpha = 0.34f),
                        start = Offset.Zero,
                        end = Offset(72f, 72f),
                    )
                }
            }
            val orbIconTint = if (isLight) Color(0xFF1D2129) else Color.White
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .graphicsLayer {
                        val tx = heroExpandX.value.coerceIn(0f, 1f)
                        val ty = heroExpandY.value.coerceIn(0f, 1f)
                        val tAvg = ((tx + ty) * 0.5f).coerceIn(0f, 1f)
                        val heroAlphaNow = resolveHeroCoverCompositeAlpha().coerceIn(0f, 1f)
                        val vis = if (activeReaderBookIdState.value == null) {
                            heroFlightSmoothstep01((0.40f - tAvg) / 0.36f) * heroAlphaNow
                        } else {
                            (1f - heroFlightSmoothstep01(tAvg / 0.22f)) * heroAlphaNow
                        }
                        if (vis <= 0.002f) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val hasSeamlessBox = resolveCoverBoxState(orbScratch)
                        if (orbScratch[HeroGeo.START_W] < heroSeriesGridMinWidthPx) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        val curLeft = if (hasSeamlessBox) orbScratch[HeroGeo.COVER_LEFT] else orbScratch[HeroGeo.CARD_LEFT]
                        val curTop = if (hasSeamlessBox) orbScratch[HeroGeo.COVER_TOP] else orbScratch[HeroGeo.CARD_TOP]
                        val curW = if (hasSeamlessBox) orbScratch[HeroGeo.COVER_W] else orbScratch[HeroGeo.CARD_W]
                        val orbScale = 0.86f + 0.14f * vis
                        translationX = curLeft + curW - heroOrbSizePx - heroOrbPadPx
                        translationY = curTop + heroOrbPadPx
                        alpha = vis
                        scaleX = orbScale
                        scaleY = orbScale
                    }
                    .clip(CircleShape)
                    .background(orbFillBrush, CircleShape)
                    .border(width = 0.75.dp, brush = orbRimBrush, shape = CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreHoriz,
                    contentDescription = null,
                    tint = orbIconTint,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

internal fun readBookChapterBlocksSync(targetBook: BookEntry, chIdx: Int): List<ReaderBlockItem> {
    val ch = targetBook.chapters.getOrNull(chIdx)
    return when (targetBook.format) {
        BookFormat.epub -> {
            val blocks = if (ch != null) {
                EpubStreamEngine.readChapterBlocks(ch, targetBook.sourcePath)
            } else {
                emptyList()
            }
            blocks.map {
                ReaderBlockItem(
                    kind = it.kind,
                    text = it.text,
                    imageSrc = it.imageSrc,
                    inlineSpans = it.inlineSpans,
                    align = it.align,
                    noIndent = it.noIndent,
                    imageSizeHint = it.imageSizeHint,
                )
            }
        }
        BookFormat.cbz -> {
            val blocks = if (ch != null) {
                com.squartor.reader.data.CbzStreamEngine.readChapterBlocks(
                    chapter = ch,
                    fallbackCbzPath = targetBook.sourcePath,
                    fallbackBookDir = targetBook.bookDir,
                    fallbackSourceUri = targetBook.sourceUri,
                )
            } else {
                emptyList()
            }
            blocks.map {
                ReaderBlockItem(
                    kind = it.kind,
                    text = it.text,
                    imageSrc = it.imageSrc,
                    inlineSpans = it.inlineSpans,
                    align = it.align,
                    noIndent = it.noIndent,
                    imageSizeHint = it.imageSizeHint,
                )
            }
        }
        BookFormat.webComic -> {
            val blocks = if (ch != null) {
                com.squartor.reader.comic.WebComicStreamEngine.readChapterBlocks(targetBook, ch)
            } else {
                emptyList()
            }
            blocks.map {
                ReaderBlockItem(
                    kind = it.kind,
                    text = it.text,
                    imageSrc = it.imageSrc,
                    inlineSpans = it.inlineSpans,
                    align = it.align,
                    noIndent = it.noIndent,
                    imageSizeHint = it.imageSizeHint,
                )
            }
        }
        BookFormat.webNovel -> {
            val blocks = if (ch != null) {
                com.squartor.reader.novel.WebNovelStreamEngine.readChapterBlocks(targetBook, ch)
            } else {
                emptyList()
            }
            blocks.map {
                ReaderBlockItem(
                    kind = it.kind,
                    text = it.text,
                    imageSrc = it.imageSrc,
                    inlineSpans = it.inlineSpans,
                    align = it.align,
                    noIndent = it.noIndent,
                    imageSizeHint = it.imageSizeHint,
                )
            }
        }
        BookFormat.mobi -> {
            val blocks = if (ch != null) {
                com.squartor.reader.data.MobiStreamEngine.readChapterBlocks(
                    chapter = ch,
                    fallbackMobiPath = targetBook.sourcePath,
                    fallbackBookDir = targetBook.bookDir,
                    fallbackSourceUri = targetBook.sourceUri,
                )
            } else {
                emptyList()
            }
            blocks.map {
                ReaderBlockItem(
                    kind = it.kind,
                    text = it.text,
                    imageSrc = it.imageSrc,
                    inlineSpans = it.inlineSpans,
                    align = it.align,
                    noIndent = it.noIndent,
                    imageSizeHint = it.imageSizeHint,
                )
            }
        }
        BookFormat.pdf -> emptyList()
        BookFormat.txt -> {
            val txtContent = if (ch != null) {
                TxtStreamEngine.readChapterText(
                    chapter = ch,
                    fallbackTxtPath = targetBook.sourcePath,
                    fallbackBookDir = targetBook.bookDir,
                    fallbackSourceUri = targetBook.sourceUri,
                )
            } else {
                ""
            }
            txtContent.lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { ReaderBlockItem(kind = "paragraph", text = it) }
        }
    }
}
