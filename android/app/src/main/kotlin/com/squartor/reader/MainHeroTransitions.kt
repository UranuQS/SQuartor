package com.squartor.reader

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect as AndroidRect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.squartor.reader.data.EpubStreamEngine
import com.squartor.reader.data.TxtStreamEngine
import com.squartor.reader.model.AmbientGlowSource
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderBackgroundId
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.readerPalettes
import com.squartor.reader.model.resolveThemeReaderPalette
import com.squartor.reader.ui.glass.CoverAssetCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.squartor.reader.ui.reader.NativeStaticLayoutPager
import com.squartor.reader.ui.reader.ReaderBlockItem
import com.squartor.reader.ui.reader.ReaderPreloadCache
import com.squartor.reader.ui.reader.ReaderScreen
import com.squartor.reader.ui.reader.computeReaderPaginationMetrics
import com.squartor.reader.ui.screens.BookCoverFrame
import com.squartor.reader.ui.screens.TypographicCoverPlaceholder
import com.squartor.reader.ui.state.AppViewModel
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.MutableState
import androidx.compose.ui.graphics.layer.GraphicsLayer
import kotlinx.coroutines.CoroutineScope

@Stable
internal class ThemeCircularRevealState(
    val oldSnapshotLayer: GraphicsLayer,
    val revealClipPath: Path,
    val revealRuntimeShader: android.graphics.RuntimeShader?,
    val revealShaderBrush: androidx.compose.ui.graphics.ShaderBrush?,
    val prewarmTransparentBitmap: Bitmap?,
    val revealShaderMatrix: android.graphics.Matrix,
) {
    var reusableRevealBitmap by mutableStateOf<Bitmap?>(null)
    var pendingCaptureSignal by mutableStateOf<CompletableDeferred<Unit>?>(null)
    var frozenOldSnapshotBitmap by mutableStateOf<ImageBitmap?>(null)
    var frozenOldRevealAndroidBitmap by mutableStateOf<Bitmap?>(null)
    var isThemeRevealing by mutableStateOf(false)
    var revealOrigin by mutableStateOf(Offset.Zero)
    var revealFraction by mutableFloatStateOf(1f)
    var revealJob by mutableStateOf<kotlinx.coroutines.Job?>(null)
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
                animate(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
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
        android.graphics.RuntimeShader(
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
        object : androidx.compose.ui.graphics.ShaderBrush() {
            override fun createShader(size: Size): android.graphics.Shader = revealRuntimeShader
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
    val revealShaderMatrix = remember { android.graphics.Matrix() }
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
            delay(900L)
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
            android.graphics.BitmapShader(
                bmp,
                android.graphics.Shader.TileMode.CLAMP,
                android.graphics.Shader.TileMode.CLAMP,
            )
        } else {
            null
        }
    }
    val cachedPrewarmShader = remember(revealState.prewarmTransparentBitmap) {
        val bmp = revealState.prewarmTransparentBitmap
        if (bmp != null && !bmp.isRecycled) {
            android.graphics.BitmapShader(
                bmp,
                android.graphics.Shader.TileMode.CLAMP,
                android.graphics.Shader.TileMode.CLAMP,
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
                            if (kotlin.math.abs(bw - w) > 0.5f || kotlin.math.abs(bh - h) > 0.5f) {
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
    LaunchedEffect(activeReaderBookIdState.value) {
        val targetId = activeReaderBookIdState.value ?: return@LaunchedEffect
        val targetBook = books.firstOrNull { it.id == targetId } ?: return@LaunchedEffect
        val usesCoverTheme = style.customThemeColorValue == null &&
            style.appTheme == AppThemeId.wallpaper &&
            style.ambientGlowSource == AmbientGlowSource.bookCover
        if (usesCoverTheme && !targetBook.coverPath.isNullOrBlank() && CoverAssetCache.getExtractedCoverColor(targetBook) == null) {
            CoverAssetCache.ensureLoaded(targetBook)
        }
        val effectiveReaderPalette = if (usesCoverTheme) {
            val bookSeed = CoverAssetCache.getExtractedCoverColor(targetBook)
                ?: dynamicSeed
                ?: AppThemeId.wallpaper.seedColor
            style.resolvePalette(isLight = isLight, dynamicSeedColor = bookSeed)
        } else {
            palette
        }
        val (screenW, screenH) = resolveRootSizePx()
        val chCount = targetBook.chapters.size.coerceAtLeast(1)
        val chIdx = targetBook.currentChapterIndex.coerceIn(0, chCount - 1)
        val metrics = computeReaderPaginationMetrics(
            bookId = targetBook.id,
            style = style,
            palette = effectiveReaderPalette,
            screenWidthPx = screenW.roundToInt(),
            screenHeightPx = screenH.roundToInt(),
            density = rootDensity.density,
            safeTopDp = preloadSafeTopDp,
            safeBottomDp = preloadSafeBottomDp,
        )
        if (ReaderPreloadCache.getPages(targetBook.id, chIdx, "${metrics.signature}#0") != null) {
            return@LaunchedEffect
        }
        // Yield the first couple of vsync frames so the Hero zoom spring commits smoothly without GC/IO contention.
        delay(24L)
        val blocks = ReaderPreloadCache.getBlocks(targetBook.id, chIdx)
            ?: withContext(Dispatchers.IO) {
                readBookChapterBlocksSync(targetBook, chIdx)
            }.also {
                ReaderPreloadCache.putBlocks(targetBook.id, chIdx, it)
            }
        val chTitle = targetBook.chapters.getOrNull(chIdx)?.title ?: targetBook.title
        val pages = withContext(Dispatchers.Default) {
            NativeStaticLayoutPager.paginateChapter(
                context = context,
                chapterIndex = chIdx,
                chapterTitle = chTitle,
                blocks = blocks,
                style = style,
                contentWidthPx = metrics.contentWidthPx,
                contentHeightPx = metrics.contentHeightPx,
                density = rootDensity.density,
                textColorArgb = metrics.textArgb,
            )
        }
        ReaderPreloadCache.putPages(targetBook.id, chIdx, "${metrics.signature}#0", pages)
    }
    LaunchedEffect(readyForInitialPrewarm, ambientHeroBook?.id, glassReadingStyle, palette) {
        if (isRobolectric || !readyForInitialPrewarm || activeReaderBookIdState.value != null) return@LaunchedEffect
        val hero = ambientHeroBook ?: return@LaunchedEffect
        delay(1100L)
        if (isThemeRevealingState.value || isTabPagerTransitioningState.value || activeReaderBookIdState.value != null) return@LaunchedEffect
        val chCount = hero.chapters.size.coerceAtLeast(1)
        val chIdx = hero.currentChapterIndex.coerceIn(0, chCount - 1)
        val usesCoverTheme = style.customThemeColorValue == null &&
            style.appTheme == AppThemeId.wallpaper &&
            style.ambientGlowSource == AmbientGlowSource.bookCover
        if (usesCoverTheme && !hero.coverPath.isNullOrBlank() && CoverAssetCache.getExtractedCoverColor(hero) == null) {
            CoverAssetCache.ensureLoaded(hero)
        }
        val effectiveReaderPalette = if (usesCoverTheme) {
            val bookSeed = CoverAssetCache.getExtractedCoverColor(hero)
                ?: dynamicSeed
                ?: AppThemeId.wallpaper.seedColor
            style.resolvePalette(isLight = isLight, dynamicSeedColor = bookSeed)
        } else {
            palette
        }
        val (screenW, screenH) = resolveRootSizePx()
        val metrics = computeReaderPaginationMetrics(
            bookId = hero.id,
            style = style,
            palette = effectiveReaderPalette,
            screenWidthPx = screenW.roundToInt(),
            screenHeightPx = screenH.roundToInt(),
            density = rootDensity.density,
            safeTopDp = preloadSafeTopDp,
            safeBottomDp = preloadSafeBottomDp,
        )
        if (ReaderPreloadCache.getPages(hero.id, chIdx, "${metrics.signature}#0") != null) return@LaunchedEffect
        val blocks = ReaderPreloadCache.getBlocks(hero.id, chIdx)
            ?: withContext(Dispatchers.IO) {
                readBookChapterBlocksSync(hero, chIdx)
            }.also {
                ReaderPreloadCache.putBlocks(hero.id, chIdx, it)
            }
        if (activeReaderBookIdState.value != null || isThemeRevealingState.value || isTabPagerTransitioningState.value) return@LaunchedEffect
        val chTitle = hero.chapters.getOrNull(chIdx)?.title ?: hero.title
        val pages = withContext(Dispatchers.Default) {
            NativeStaticLayoutPager.paginateChapter(
                context = context,
                chapterIndex = chIdx,
                chapterTitle = chTitle,
                blocks = blocks,
                style = style,
                contentWidthPx = metrics.contentWidthPx,
                contentHeightPx = metrics.contentHeightPx,
                density = rootDensity.density,
                textColorArgb = metrics.textArgb,
            )
        }
        ReaderPreloadCache.putPages(hero.id, chIdx, "${metrics.signature}#0", pages)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MainReaderHeroOverlay(
    viewModel: AppViewModel,
    style: ReadingStyle,
    palette: AppPalette,
    isLight: Boolean,
    dynamicSeed: Color?,
    rootDensity: Density,
    resolveRootSizePx: () -> Pair<Float, Float>,
    displayedReaderBookState: State<BookEntry?>,
    activeReaderBookIdState: MutableState<String?>,
    retainedReaderBookIdState: State<String?>,
    launchSourceRectState: State<Rect?>,
    launchedFromSeriesSheetState: State<Boolean>,
    selectedTabState: IntState,
    showStatsDetailState: State<Boolean>,
    showImportPageState: State<Boolean>,
    shelfSeriesSheetOpenState: State<Boolean>,
    shelfDismissSeriesRef: Array<(() -> Unit)?>,
    shelfBookBoundsResolverState: State<((String) -> Rect?)?>,
    shelfClosingAlphaResolverState: State<((String) -> Float)?>,
    shelfClipBoundsResolverState: State<((String) -> Rect?)?>,
    readerExpand: Animatable<Float, AnimationVector1D>,
    readerContentReveal: Animatable<Float, AnimationVector1D>,
    readerExpandSettledState: State<Boolean>,
    onSaveImageToGallery: (ByteArray, String) -> Unit,
) {
    // 原生 120Hz 阅读器全屏层（零重组 Apple Books 式封面共享边界弹性放大/收回过渡）
    val readerBook = remember(
        displayedReaderBookState.value?.id,
        displayedReaderBookState.value?.bookmarks,
        displayedReaderBookState.value?.title,
        displayedReaderBookState.value?.chapters?.size,
        displayedReaderBookState.value?.sourcePath,
    ) {
        displayedReaderBookState.value
    }
    if (readerBook != null) {
        val (screenW, screenH) = resolveRootSizePx()
        BackHandler(enabled = retainedReaderBookIdState.value != null) {
            val currentActiveId = activeReaderBookIdState.value
            if (currentActiveId != null) {
                viewModel.closeActiveBook(currentActiveId)
                activeReaderBookIdState.value = null
            } else if (launchedFromSeriesSheetState.value && selectedTabState.intValue == 1 && shelfSeriesSheetOpenState.value) {
                shelfDismissSeriesRef[0]?.invoke()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(),
        ) {
        val srcRect = launchSourceRectState.value?.takeIf { it.width >= 8f && it.height >= 8f }?.let { r ->
            Rect(
                left = r.left.coerceIn(-screenW * 0.2f, screenW * 0.95f),
                top = r.top.coerceIn(-screenH * 0.2f, screenH * 0.95f),
                right = r.right.coerceIn(r.left + 8f, screenW * 1.2f),
                bottom = r.bottom.coerceIn(r.top + 8f, screenH * 1.2f),
            )
        }
        val startRect = srcRect ?: Rect(
            left = screenW * 0.13f,
            top = screenH * 0.13f,
            right = screenW * 0.87f,
            bottom = screenH * 0.87f,
        )
        val heroFromShelfTile = selectedTabState.intValue == 1 && !showStatsDetailState.value && !showImportPageState.value
        val startCornerPx = with(rootDensity) {
            if (srcRect != null) {
                if (heroFromShelfTile) {
                    // 书架主网格 / SeriesModal 卷册卡片统一 12.dp 圆角：Hero 落地圆角逐像素对齐
                    12.dp.toPx()
                } else {
                    val wDp = srcRect.width.toDp().value
                    (wDp * 0.112f).coerceIn(7f, 13f).dp.toPx()
                }
            } else {
                28.dp.toPx()
            }
        }
        val baseScale = (startRect.width / screenW).coerceIn(0.28f, 0.94f)
        val dynamicBoundsShape = remember(startRect, screenW, screenH, startCornerPx) {
            DynamicReaderBoundsShape(
                startRect = startRect,
                screenW = screenW,
                screenH = screenH,
                startCornerPx = startCornerPx,
                progressProvider = { readerExpand.value },
            )
        }

        val coverThumb = remember(readerBook.id, CoverAssetCache.versionTick) {
            CoverAssetCache.getThumb(readerBook.id)
        }
        val statusBarTopPx = with(rootDensity) {
            WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding().toPx()
        }
        val navBarBottomPx = with(rootDensity) {
            WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding().toPx()
        }
        val readerUsesBookCoverTheme = style.customThemeColorValue == null &&
            style.appTheme == AppThemeId.wallpaper &&
            style.ambientGlowSource == AmbientGlowSource.bookCover
        val readerCoverVersionTick = if (readerUsesBookCoverTheme) CoverAssetCache.versionTick else 0
        val readerBookThemeSeed = remember(
            readerBook.id,
            readerBook.coverPath,
            readerCoverVersionTick,
            readerUsesBookCoverTheme,
            dynamicSeed,
        ) {
            if (!readerUsesBookCoverTheme) {
                null
            } else {
                CoverAssetCache.getExtractedCoverColor(readerBook)
                    ?: dynamicSeed
                    ?: AppThemeId.wallpaper.seedColor
            }
        }
        val targetReaderThemePalette = remember(
            style,
            isLight,
            readerUsesBookCoverTheme,
            readerBookThemeSeed,
            palette,
        ) {
            if (!readerUsesBookCoverTheme || readerBookThemeSeed == null) {
                palette
            } else {
                style.resolvePalette(isLight = isLight, dynamicSeedColor = readerBookThemeSeed)
            }
        }
        val rawCoverAmbient = remember(readerBook.id, readerCoverVersionTick, targetReaderThemePalette) {
            CoverAssetCache.getAmbientColor(readerBook, 0, targetReaderThemePalette)
        }
        val coverAmbientState = animateColorAsState(
            targetValue = rawCoverAmbient,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            label = "readerCoverAmbientMorph",
        )
        val targetReaderPaperBg = remember(style.readerBackground, style.autoNightPaper, targetReaderThemePalette) {
            if (style.readerBackground == ReaderBackgroundId.theme) {
                resolveThemeReaderPalette(targetReaderThemePalette).background
            } else {
                val base = style.readerPalette
                if (style.autoNightPaper && !targetReaderThemePalette.isLight &&
                    (base.id == ReaderBackgroundId.paper || base.id == ReaderBackgroundId.green)
                ) {
                    readerPalettes[ReaderBackgroundId.warm]?.background ?: base.background
                } else {
                    base.background
                }
            }
        }
        val readerPaperBgState = animateColorAsState(
            targetValue = targetReaderPaperBg,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
            label = "readerPaperBgMorph",
        )

        val hasHeroCoverOverlay = srcRect != null
        if (hasHeroCoverOverlay) {
            // Apple Books 风格：有封面 EPUB 与无封面 TXT/EPUB 统一走居中封面展示台 + 氛围光 + 一镜到底同框缩放退场
            val coverAspect = if (coverThumb != null) {
                val bmpW = coverThumb.width.toFloat().coerceAtLeast(1f)
                val bmpH = coverThumb.height.toFloat().coerceAtLeast(1f)
                (bmpW / bmpH).coerceIn(0.42f, 1.6f)
            } else {
                (startRect.width / startRect.height.coerceAtLeast(1f)).coerceIn(0.55f, 0.85f)
            }
            val hPadPx = with(rootDensity) { 22.dp.toPx() }
            val topPadPx = statusBarTopPx + with(rootDensity) { 38.dp.toPx() }
            val bottomPadPx = navBarBottomPx + with(rootDensity) { 38.dp.toPx() }
            val availW = (screenW - hPadPx * 2f).coerceAtLeast(120f)
            val availH = (screenH - topPadPx - bottomPadPx).coerceAtLeast(180f)
            val rawFitW = minOf(availW, availH * coverAspect)
            val rawFitH = rawFitW / coverAspect
            val fitWPx = rawFitW.roundToInt().coerceAtLeast(1)
            val fitHPx = rawFitH.roundToInt().coerceAtLeast(1)
            val fitW = fitWPx.toFloat()
            val fitH = fitHPx.toFloat()
            val fitLeft = (screenW - fitW) * 0.5f
            val fitTop = topPadPx + (availH - fitH) * 0.5f
            val showcaseEndCornerPx = with(rootDensity) { 6.dp.toPx() }
            val glowAlpha = if (isLight) 0.16f else 0.24f
            val glowCache = remember(screenW, fitTop, fitW, fitH, glowAlpha) {
                object {
                    var lastColor: Color = Color.Unspecified
                    var brush: Brush? = null
                }
            }
            val resolveLiveStartRect: () -> Rect = {
                val closingId = retainedReaderBookIdState.value
                if (
                    activeReaderBookIdState.value == null &&
                    closingId != null &&
                    selectedTabState.intValue == 1 &&
                    !showStatsDetailState.value &&
                    !showImportPageState.value
                ) {
                    shelfBookBoundsResolverState.value?.invoke(closingId)
                        ?.takeIf { it.width >= 8f && it.height >= 8f }
                        ?: startRect
                } else {
                    startRect
                }
            }
            val showcaseCornerShape = remember(startRect, fitW, fitH, startCornerPx, showcaseEndCornerPx) {
                DynamicShowcaseCropShape(
                    startWidth = startRect.width,
                    startHeight = startRect.height,
                    fitWidth = fitW,
                    fitHeight = fitH,
                    startCornerPx = startCornerPx,
                    endCornerPx = showcaseEndCornerPx,
                    progressProvider = { readerExpand.value },
                    startRectProvider = resolveLiveStartRect,
                )
            }
            val fitWidthDp = with(rootDensity) { fitWPx.toDp() }
            val fitHeightDp = with(rootDensity) { fitHPx.toDp() }
            val closeShowcaseCornerShape = remember(startRect, fitW, fitH, screenW, screenH, startCornerPx) {
                DynamicShowcaseCropShape(
                    startWidth = startRect.width,
                    startHeight = startRect.height,
                    fitWidth = fitW,
                    fitHeight = fitH,
                    startCornerPx = startCornerPx,
                    endCornerPx = 0f,
                    progressProvider = { readerExpand.value },
                    targetWidth = screenW,
                    targetHeight = screenH,
                    startRectProvider = resolveLiveStartRect,
                )
            }
            val closeReaderCornerShape = remember(startRect, screenW, screenH, startCornerPx) {
                DynamicShowcaseCornerShape(
                    startWidth = startRect.width,
                    startHeight = startRect.height,
                    fitWidth = screenW,
                    fitHeight = screenH,
                    startCornerPx = startCornerPx,
                    endCornerPx = 0f,
                    progressProvider = { readerExpand.value },
                    startRectProvider = resolveLiveStartRect,
                )
            }

            // 标记本轮阅读会话是否已经真正挂载过正文阅读器：
            // - 若已挂载，则退场全程保持挂载（仅在 revealT <= 0.002f 跳过绘制），避免 85ms 节点销毁打断缩放帧率；
            // - 同时退场时 Hero 封面与 ReaderScreen 共用全屏 (0,0,screenW,screenH) -> startRect 同一边界盒，彻底消除阶跃突变。
            var mountedReaderForSession by remember(readerBook.id) {
                mutableStateOf(
                    activeReaderBookIdState.value != null &&
                        (readerExpandSettledState.value || readerContentReveal.value > 0.001f),
                )
            }
            if (activeReaderBookIdState.value != null &&
                (readerExpandSettledState.value || readerContentReveal.value > 0.001f)
            ) {
                mountedReaderForSession = true
            }

            // [0] Apple Books 展示台背景层：仅在开书期（或开书尚未进入正文即撤销）承接展示；直接 drawWithContent 零 saveLayer 1080x2400
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0f)
                    .drawWithContent {
                        val t = readerExpand.value.coerceIn(0f, 1f)
                        val drawAlpha = if (activeReaderBookIdState.value != null || !mountedReaderForSession) {
                            smoothstep01(t / 0.65f)
                        } else {
                            0f
                        }
                        if (drawAlpha > 0.002f) {
                            val ambientNow = coverAmbientState.value
                            val baseColor = if (isLight) {
                                lerpColor(Color(0xFFF2F3F6), ambientNow, 0.08f)
                            } else {
                                Color(0xFF0E1015)
                            }
                            val glowBrush = if (glowCache.brush != null && glowCache.lastColor == ambientNow) {
                                glowCache.brush!!
                            } else {
                                Brush.radialGradient(
                                    0.0f to ambientNow.copy(alpha = glowAlpha),
                                    0.58f to ambientNow.copy(alpha = glowAlpha * 0.32f),
                                    1.0f to Color.Transparent,
                                    center = Offset(screenW * 0.5f, fitTop + fitH * 0.5f),
                                    radius = maxOf(fitW, fitH) * 0.95f,
                                ).also {
                                    glowCache.lastColor = ambientNow
                                    glowCache.brush = it
                                }
                            }
                            drawRect(color = baseColor, alpha = drawAlpha)
                            drawRect(brush = glowBrush, alpha = drawAlpha)
                        }
                    },
            )

            // [0.5] 阅读纸张过渡层：开书承接正文淡入不露底，关书归零让随框缩小的正文直接溶解入封面（零 saveLayer）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0.5f)
                    .drawWithContent {
                        val drawAlpha = if (activeReaderBookIdState.value != null) {
                            smoothstep01(readerContentReveal.value.coerceIn(0f, 1f) / 0.48f)
                        } else {
                            0f
                        }
                        if (drawAlpha > 0.002f) {
                            drawRect(color = readerPaperBgState.value, alpha = drawAlpha)
                        }
                    },
            )

            // [1] 阅读器全屏层：开书时待 Hero 封面基本到位后挂载；关书时置于封面之上、同框缩回并前 85ms 溶解，结束后仅跳过绘制不中途销毁
            val readerImmersiveReady by remember(activeReaderBookIdState.value) {
                derivedStateOf {
                    activeReaderBookIdState.value != null &&
                        readerExpand.value >= 0.99f &&
                        readerContentReveal.value >= 0.99f
                }
            }
            if (mountedReaderForSession) {
                val readerLoadChapterBlocks = remember {
                    suspend { targetBook: BookEntry, chIdx: Int ->
                        withContext(Dispatchers.IO) {
                            readBookChapterBlocksSync(targetBook, chIdx)
                        }
                    }
                }
                val readerLoadImageBytes = remember {
                    suspend { src: String ->
                        withContext(Dispatchers.IO) {
                            EpubStreamEngine.readEpubImageBytes(src)
                        }
                    }
                }
                val readerOnProgressChanged = remember(readerBook.id, viewModel) {
                    { chIdx: Int, page: Int, pageCount: Int, prog: Double ->
                        viewModel.updateBookProgress(
                            bookId = readerBook.id,
                            chapterIndex = chIdx,
                            page = page,
                            pageCount = pageCount,
                            progress = prog,
                        )
                    }
                }
                val latestReaderBook by rememberUpdatedState(readerBook)
                val readerOnToggleBookmark = remember(readerBook.id, viewModel) {
                    { bm: com.squartor.reader.model.BookBookmark ->
                        val cur = latestReaderBook
                        val exists = cur.bookmarks.any {
                            it.id == bm.id || (it.chapterIndex == bm.chapterIndex && it.page == bm.page)
                        }
                        if (exists) {
                            viewModel.removeBookmark(cur.id, bm.id)
                        } else {
                            viewModel.addBookmark(cur.id, bm)
                        }
                    }
                }
                val readerOnRemoveBookmark = remember(readerBook.id, viewModel) {
                    { bmId: String ->
                        viewModel.removeBookmark(readerBook.id, bmId)
                    }
                }
                val readerOnBack = remember(readerBook.id, viewModel) {
                    {
                        viewModel.closeActiveBook(readerBook.id)
                        activeReaderBookIdState.value = null
                    }
                }

                val readerCloseFreezeLayer = rememberGraphicsLayer()
                val readerCloseFreezeState = remember {
                    object {
                        var recorded = false
                        var bookId: String? = null
                        var size: IntSize = IntSize.Zero
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(if (activeReaderBookIdState.value != null || hasHeroCoverOverlay) 1f else 2f)
                        .drawWithContent {
                            if (activeReaderBookIdState.value != null ||
                                readerContentReveal.value > if (hasHeroCoverOverlay) 0.01f else 0.002f
                            ) {
                                drawContent()
                            } else if (readerCloseFreezeState.recorded) {
                                readerCloseFreezeState.recorded = false
                                readerCloseFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            }
                        }
                        .graphicsLayer {
                            val t = readerExpand.value.coerceIn(0f, 1f)
                            val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                            if (activeReaderBookIdState.value != null) {
                                val textEase = smoothstep01((revealT - 0.20f) / 0.80f)
                                transformOrigin = TransformOrigin(0.5f, 0.5f)
                                translationX = 0f
                                translationY = 0f
                                scaleX = 1f
                                scaleY = 1f
                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                clip = false
                                alpha = textEase
                            } else {
                                val activeCloseRect = resolveLiveStartRect()
                                val curLeft = lerpFloat(activeCloseRect.left, 0f, t)
                                val curTop = lerpFloat(activeCloseRect.top, 0f, t)
                                val curW = lerpFloat(activeCloseRect.width, screenW, t).coerceAtLeast(1f)
                                val curH = lerpFloat(activeCloseRect.height, screenH, t).coerceAtLeast(1f)
                                transformOrigin = TransformOrigin(0f, 0f)
                                translationX = curLeft
                                translationY = curTop
                                scaleX = (curW / screenW.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                                scaleY = (curH / screenH.coerceAtLeast(1f)).coerceAtLeast(0.05f)
                                val isClosingOverlay = activeReaderBookIdState.value == null
                                val hasVisibleReaderContent =
                                    !isClosingOverlay ||
                                        readerContentReveal.value > if (hasHeroCoverOverlay) 0.01f else 0.002f
                                compositingStrategy = if (hasHeroCoverOverlay) {
                                    CompositingStrategy.Auto
                                } else {
                                    CompositingStrategy.ModulateAlpha
                                }
                                shape = closeReaderCornerShape
                                clip = t < 0.998f && hasVisibleReaderContent
                                alpha = if (hasHeroCoverOverlay) 1f else smoothstep01(revealT)
                            }
                        }
                        .drawWithContent {
                            val freezeClose = activeReaderBookIdState.value == null &&
                                hasHeroCoverOverlay &&
                                readerContentReveal.value > 0.01f
                            if (freezeClose) {
                                val wPx = size.width.roundToInt()
                                val hPx = size.height.roundToInt()
                                if (wPx > 0 && hPx > 0) {
                                    val sizeInt = IntSize(wPx, hPx)
                                    val canReuse = readerCloseFreezeState.recorded &&
                                        readerCloseFreezeState.bookId == readerBook.id &&
                                        readerCloseFreezeState.size == sizeInt
                                    if (!canReuse) {
                                        readerCloseFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                        readerCloseFreezeLayer.record(size = sizeInt) {
                                            this@drawWithContent.drawContent()
                                        }
                                        readerCloseFreezeState.recorded = true
                                        readerCloseFreezeState.bookId = readerBook.id
                                        readerCloseFreezeState.size = sizeInt
                                    }
                                    drawLayer(readerCloseFreezeLayer)
                                    return@drawWithContent
                                }
                            }
                            if (readerCloseFreezeState.recorded) {
                                readerCloseFreezeState.recorded = false
                                readerCloseFreezeLayer.compositingStrategy = LayerCompositingStrategy.Auto
                            }
                            drawContent()
                        },
                ) {
                    ReaderScreen(
                    book = readerBook,
                    style = style,
                    palette = targetReaderThemePalette,
                    loadChapterBlocks = readerLoadChapterBlocks,
                    loadImageBytes = readerLoadImageBytes,
                    onProgressChanged = readerOnProgressChanged,
                    onUpdateStyle = viewModel::updateStyle,
                    onToggleBookmark = readerOnToggleBookmark,
                    onRemoveBookmark = readerOnRemoveBookmark,
                    onSaveImageToGallery = onSaveImageToGallery,
                    onBack = readerOnBack,
                    immersiveReady = readerImmersiveReady,
                    manageSystemBars = false,
                )
                }
            }

            val resolveHeroCoverAlpha: () -> Float = {
                val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                val closingId = retainedReaderBookIdState.value
                if (activeReaderBookIdState.value != null) {
                    1f - smoothstep01(revealT / 0.62f)
                } else {
                    val revealFadeIn = if (mountedReaderForSession) {
                        1f - smoothstep01(revealT)
                    } else {
                        1f
                    }
                    val stackFadeOut = if (launchedFromSeriesSheetState.value && closingId != null && selectedTabState.intValue == 1 && !shelfSeriesSheetOpenState.value) {
                        shelfClosingAlphaResolverState.value?.invoke(closingId)?.coerceIn(0f, 1f) ?: 1f
                    } else {
                        1f
                    }
                    revealFadeIn * stackFadeOut
                }
            }

            val seriesClipCornerPx = with(rootDensity) { 28.dp.toPx() }
            val seriesClipPath = remember { Path() }
            val resolveHeroSeriesClipRect: () -> Rect? = {
                val bookIdForClip = activeReaderBookIdState.value ?: retainedReaderBookIdState.value
                if (
                    launchedFromSeriesSheetState.value &&
                    shelfSeriesSheetOpenState.value &&
                    bookIdForClip != null &&
                    selectedTabState.intValue == 1 &&
                    !showStatsDetailState.value &&
                    !showImportPageState.value &&
                    readerExpand.value < 0.35f
                ) {
                    shelfClipBoundsResolverState.value?.invoke(bookIdForClip)
                        ?.takeIf { it.width >= 20f && it.height >= 20f }
                } else {
                    null
                }
            }

            // [2] Hero 封面展示层：居中等比 ContentScale.Crop 几何裁剪 + RenderThread 零偏移缩放，消除退场末帧拉伸回弹
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(if (activeReaderBookIdState.value != null || mountedReaderForSession) 2f else 1f)
                    .drawWithContent {
                        val modalClipRect = resolveHeroSeriesClipRect()
                        if (modalClipRect != null) {
                            val clipT = smoothstep01(readerExpand.value.coerceIn(0f, 1f) / 0.35f)
                            val cLeft = lerpFloat(modalClipRect.left, 0f, clipT)
                            val cTop = lerpFloat(modalClipRect.top, 0f, clipT)
                            val cRight = lerpFloat(modalClipRect.right, screenW, clipT)
                            val cBottom = lerpFloat(modalClipRect.bottom, screenH, clipT)
                            val cRadius = lerpFloat(seriesClipCornerPx, 0f, clipT)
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
                                this@drawWithContent.drawContent()
                            }
                        } else {
                            drawContent()
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .size(width = fitWidthDp, height = fitHeightDp)
                        .drawWithContent {
                            if (resolveHeroCoverAlpha() > 0.003f) {
                                drawContent()
                            }
                        }
                        .graphicsLayer {
                            val t = readerExpand.value.coerceIn(0f, 1f)
                            val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                            val useFullscreenClose = activeReaderBookIdState.value == null && mountedReaderForSession
                            val activeStartRect = resolveLiveStartRect()
                            val targetLeft = if (useFullscreenClose) 0f else fitLeft
                            val targetTop = if (useFullscreenClose) 0f else fitTop
                            val targetW = if (useFullscreenClose) screenW else fitW
                            val targetH = if (useFullscreenClose) screenH else fitH
                            val curLeft = lerpFloat(activeStartRect.left, targetLeft, t)
                            val curTop = lerpFloat(activeStartRect.top, targetTop, t)
                            val curW = lerpFloat(activeStartRect.width, targetW, t)
                                .coerceAtLeast(activeStartRect.width * 0.90f)
                                .coerceAtLeast(1f)
                            val curH = lerpFloat(activeStartRect.height, targetH, t)
                                .coerceAtLeast(activeStartRect.height * 0.90f)
                                .coerceAtLeast(1f)
                            val cropScale = maxOf(
                                curW / fitW.coerceAtLeast(1f),
                                curH / fitH.coerceAtLeast(1f),
                            ).coerceAtLeast(0.05f)
                            val dissolveLift = if (activeReaderBookIdState.value != null) 1f + 0.036f * revealT else 1f
                            transformOrigin = TransformOrigin.Center
                            scaleX = cropScale * dissolveLift
                            scaleY = cropScale * dissolveLift
                            translationX = (curLeft + curW * 0.5f) - fitW * 0.5f
                            translationY = (curTop + curH * 0.5f) - fitH * 0.5f
                            shape = if (useFullscreenClose) closeShowcaseCornerShape else showcaseCornerShape
                            clip = true
                            shadowElevation = 0f
                            alpha = 1f
                        },
                ) {
                    if (coverThumb != null) {
                        Image(
                            bitmap = coverThumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val heroAlpha = resolveHeroCoverAlpha()
                                    compositingStrategy = if (heroAlpha < 0.999f) {
                                        CompositingStrategy.ModulateAlpha
                                    } else {
                                        CompositingStrategy.Auto
                                    }
                                    alpha = heroAlpha
                                },
                        )
                    } else {
                        val cardW = startRect.width.coerceAtLeast(1f)
                        val cardH = startRect.height.coerceAtLeast(1f)
                        val cardWDp = with(rootDensity) { cardW.toDp() }
                        val cardHDp = with(rootDensity) { cardH.toDp() }
                        val heroCoverBorderBrush = remember(targetReaderThemePalette.isLight) {
                            Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = if (targetReaderThemePalette.isLight) 0.58f else 0.24f),
                                0.28f to Color.White.copy(alpha = if (targetReaderThemePalette.isLight) 0.14f else 0.08f),
                                1.0f to Color.Black.copy(alpha = if (targetReaderThemePalette.isLight) 0.12f else 0.30f),
                            )
                        }
                        val cardShape = remember { RoundedCornerShape(12.dp) }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val heroAlpha = resolveHeroCoverAlpha()
                                    compositingStrategy = if (heroAlpha < 0.999f) {
                                        CompositingStrategy.ModulateAlpha
                                    } else {
                                        CompositingStrategy.Auto
                                    }
                                    alpha = heroAlpha
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = cardWDp, height = cardHDp)
                                    .graphicsLayer {
                                        scaleX = (fitW / cardW).coerceAtLeast(0.1f)
                                        scaleY = (fitH / cardH).coerceAtLeast(0.1f)
                                    }
                                    .border(0.75.dp, heroCoverBorderBrush, cardShape),
                            ) {
                                BookCoverFrame(
                                    palette = targetReaderThemePalette,
                                    modifier = Modifier.fillMaxSize(),
                                    width = cardWDp,
                                    height = cardHDp,
                                    cornerRadius = 12.dp,
                                    showPlaceholderBacking = true,
                                ) {
                                    TypographicCoverPlaceholder(
                                        book = readerBook,
                                        palette = targetReaderThemePalette,
                                        isCompact = cardWDp < 72.dp || cardHDp < 96.dp,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // 无封面书籍回退过渡
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val maxScrim = if (isLight) 0.24f else 0.44f
                        val scrimT = readerExpand.value.coerceIn(0f, 1f)
                        // 关书时暗色遮罩在 readerExpand 降至 0.18f 前完全退场，不在收回尾段残留一圈暗晕
                        val scrimFactor = if (activeReaderBookIdState.value != null) {
                            scrimT
                        } else {
                            ((scrimT - 0.65f) / 0.35f).coerceIn(0f, 1f)
                        }
                        alpha = scrimFactor * maxScrim
                    }
                    .background(Color.Black),
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = readerExpand.value.coerceIn(0f, 1f)
                        alpha = smoothstep01(t / 0.14f)
                        if (t < 0.998f) {
                            shape = dynamicBoundsShape
                            clip = true
                        } else {
                            clip = false
                        }
                        shadowElevation = 0f
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent { drawRect(color = readerPaperBgState.value) },
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val rawT = readerExpand.value.coerceIn(0f, 1.05f)
                            val t = rawT.coerceIn(0f, 1f)
                            val revealT = readerContentReveal.value.coerceIn(0f, 1f)
                            if (t >= 0.998f && rawT <= 1.002f && revealT >= 0.998f) {
                                scaleX = 1f
                                scaleY = 1f
                                translationX = 0f
                                translationY = 0f
                                alpha = 1f
                            } else {
                                val curLeft = lerpFloat(startRect.left, 0f, t)
                                val curTop = lerpFloat(startRect.top, 0f, t)
                                val curRight = lerpFloat(startRect.right, screenW, t)
                                val curBottom = lerpFloat(startRect.bottom, screenH, t)
                                val readerScale = lerpFloat(baseScale, 1f, rawT)
                                scaleX = readerScale
                                scaleY = readerScale
                                translationX = (curLeft + curRight) * 0.5f - screenW * 0.5f
                                translationY = (curTop + curBottom) * 0.5f - screenH * 0.5f
                                alpha = smoothstep01(revealT.coerceAtLeast((t - 0.04f) / 0.30f))
                            }
                        },
                ) {
                    ReaderScreen(
                        book = readerBook,
                        style = style,
                        palette = palette,
                        loadChapterBlocks = { targetBook, chIdx ->
                            withContext(Dispatchers.IO) {
                                val ch = targetBook.chapters.getOrNull(chIdx)
                                if (targetBook.format == BookFormat.epub) {
                                    val blocks = if (ch != null) {
                                        EpubStreamEngine.readChapterBlocks(ch, targetBook.sourcePath)
                                    } else emptyList()
                                    blocks.map {
                                        ReaderBlockItem(
                                            kind = it.kind,
                                            text = it.text,
                                            imageSrc = it.imageSrc,
                                            inlineSpans = it.inlineSpans,
                                            align = it.align,
                                        )
                                    }
                                } else {
                                    val txtContent = if (ch != null) {
                                        TxtStreamEngine.readChapterText(ch, targetBook.sourcePath)
                                    } else ""
                                    txtContent.lines()
                                        .map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .map { ReaderBlockItem(kind = "paragraph", text = it) }
                                }
                            }
                        },
                        loadImageBytes = { src ->
                            withContext(Dispatchers.IO) {
                                EpubStreamEngine.readEpubImageBytes(src)
                            }
                        },
                        onProgressChanged = { chIdx, page, pageCount, prog ->
                            viewModel.updateBookProgress(
                                bookId = readerBook.id,
                                chapterIndex = chIdx,
                                page = page,
                                pageCount = pageCount,
                                progress = prog,
                            )
                        },
                        onUpdateStyle = viewModel::updateStyle,
                        onToggleBookmark = { bm ->
                            val exists = readerBook.bookmarks.any {
                                it.id == bm.id || (it.chapterIndex == bm.chapterIndex && it.page == bm.page)
                            }
                            if (exists) {
                                viewModel.removeBookmark(readerBook.id, bm.id)
                            } else {
                                viewModel.addBookmark(readerBook.id, bm)
                            }
                        },
                        onRemoveBookmark = { bmId ->
                            viewModel.removeBookmark(readerBook.id, bmId)
                        },
                        onSaveImageToGallery = onSaveImageToGallery,
                        onBack = {
                            viewModel.closeActiveBook(readerBook.id)
                            activeReaderBookIdState.value = null
                        },
                    )
                }
            }
        }
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun smoothstep01(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

private class DynamicShowcaseCornerShape(
    private val startWidth: Float,
    private val startHeight: Float,
    private val fitWidth: Float,
    private val fitHeight: Float,
    private val startCornerPx: Float,
    private val endCornerPx: Float,
    private val progressProvider: () -> Float,
    private val wProgressProvider: () -> Float = progressProvider,
    private val hProgressProvider: () -> Float = progressProvider,
    private val startRectProvider: (() -> Rect)? = null,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val wt = wProgressProvider()
        val ht = hProgressProvider()
        val t = progressProvider().coerceIn(0f, 1f)
        val liveRect = startRectProvider?.invoke()
        val liveStartW = liveRect?.width ?: startWidth
        val liveStartH = liveRect?.height ?: startHeight
        val curW = lerpFloat(liveStartW, fitWidth, wt).coerceAtLeast(1f)
        val curH = lerpFloat(liveStartH, fitHeight, ht).coerceAtLeast(1f)
        val sx = (curW / fitWidth.coerceAtLeast(1f)).coerceAtLeast(0.05f)
        val sy = (curH / fitHeight.coerceAtLeast(1f)).coerceAtLeast(0.05f)
        val cornerScreenPx = lerpFloat(startCornerPx, endCornerPx, t).coerceAtLeast(0f)
        val uniformScale = kotlin.math.sqrt(sx * sy).coerceAtLeast(0.05f)
        val uniformRadius = (cornerScreenPx / uniformScale).coerceAtMost(minOf(size.width, size.height) * 0.5f)
        return Outline.Rounded(
            RoundRect(
                left = 0f,
                top = 0f,
                right = size.width,
                bottom = size.height,
                cornerRadius = CornerRadius(uniformRadius, uniformRadius),
            ),
        )
    }
}

private class DynamicShowcaseCropShape(
    private val startWidth: Float,
    private val startHeight: Float,
    private val fitWidth: Float,
    private val fitHeight: Float,
    private val startCornerPx: Float,
    private val endCornerPx: Float,
    private val progressProvider: () -> Float,
    private val wProgressProvider: () -> Float = progressProvider,
    private val hProgressProvider: () -> Float = progressProvider,
    private val targetWidth: Float = fitWidth,
    private val targetHeight: Float = fitHeight,
    private val startRectProvider: (() -> Rect)? = null,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val wt = wProgressProvider()
        val ht = hProgressProvider()
        val t = progressProvider().coerceIn(0f, 1f)
        val liveRect = startRectProvider?.invoke()
        val liveStartW = liveRect?.width ?: startWidth
        val liveStartH = liveRect?.height ?: startHeight
        val curW = lerpFloat(liveStartW, targetWidth, wt)
            .coerceAtLeast(liveStartW * 0.90f)
            .coerceAtLeast(1f)
        val curH = lerpFloat(liveStartH, targetHeight, ht)
            .coerceAtLeast(liveStartH * 0.90f)
            .coerceAtLeast(1f)
        val safeFitW = fitWidth.coerceAtLeast(1f)
        val safeFitH = fitHeight.coerceAtLeast(1f)
        val cropScale = maxOf(curW / safeFitW, curH / safeFitH).coerceAtLeast(0.05f)
        val localW = (curW / cropScale).coerceIn(1f, size.width.coerceAtLeast(1f))
        val localH = (curH / cropScale).coerceIn(1f, size.height.coerceAtLeast(1f))
        val insetX = (size.width - localW) * 0.5f
        val insetY = (size.height - localH) * 0.5f
        val cornerScreenPx = lerpFloat(startCornerPx, endCornerPx, t).coerceAtLeast(0f)
        val localCorner = (cornerScreenPx / cropScale).coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                left = insetX,
                top = insetY,
                right = insetX + localW,
                bottom = insetY + localH,
                cornerRadius = CornerRadius(localCorner, localCorner),
            ),
        )
    }
}

private class DynamicReaderBoundsShape(
    private val startRect: Rect,
    private val screenW: Float,
    private val screenH: Float,
    private val startCornerPx: Float,
    private val progressProvider: () -> Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val t = progressProvider().coerceIn(0f, 1f)
        val safeL = lerpFloat(startRect.left, 0f, t).coerceIn(0f, size.width)
        val safeT = lerpFloat(startRect.top, 0f, t).coerceIn(0f, size.height)
        val safeR = lerpFloat(startRect.right, screenW, t).coerceIn(safeL + 1f, size.width.coerceAtLeast(safeL + 1f))
        val safeB = lerpFloat(startRect.bottom, screenH, t).coerceIn(safeT + 1f, size.height.coerceAtLeast(safeT + 1f))
        val cr = lerpFloat(startCornerPx, 0f, (t * 1.15f).coerceIn(0f, 1f)).coerceAtLeast(0f)
        return Outline.Rounded(
            RoundRect(
                left = safeL,
                top = safeT,
                right = safeR,
                bottom = safeB,
                cornerRadius = CornerRadius(cr, cr),
            ),
        )
    }
}

internal fun readBookChapterBlocksSync(targetBook: BookEntry, chIdx: Int): List<ReaderBlockItem> {
    val ch = targetBook.chapters.getOrNull(chIdx)
    return if (targetBook.format == BookFormat.epub) {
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
            )
        }
    } else {
        val txtContent = if (ch != null) {
            TxtStreamEngine.readChapterText(ch, targetBook.sourcePath)
        } else {
            ""
        }
        txtContent.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { ReaderBlockItem(kind = "paragraph", text = it) }
    }
}
