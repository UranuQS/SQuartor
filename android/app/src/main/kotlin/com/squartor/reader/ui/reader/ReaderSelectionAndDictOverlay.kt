package com.squartor.reader.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.CompositingStrategy as LayerCompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.squartor.reader.data.ReaderDictionaryEngine
import com.squartor.reader.model.AnnotationStyle
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.CharacterNote
import com.squartor.reader.model.DictionaryLookupResult
import com.squartor.reader.model.ReaderAnnotation
import com.squartor.reader.model.ReaderPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassPopupOpening
import com.squartor.reader.ui.glass.LiquidPopupFrameSnapshot
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.PopoverBlurEffectCache
import com.squartor.reader.ui.glass.RenderPerfLabState
import com.squartor.reader.ui.glass.SinglePassAgslPopoverGlassLayer
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.rememberLiquidGlassPopupDriver
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.tanh
import kotlinx.coroutines.launch

internal data class HighlightSwatch(
    val argb: Int,
    val defaultLabel: String,
)

internal val SquartorHighlightPalette = listOf(
    HighlightSwatch(0xFFE8B04B.toInt(), "金句"), // 琥珀
    HighlightSwatch(0xFF8DB580.toInt(), "共鸣"), // 苔绿
    HighlightSwatch(0xFF6FA8DC.toInt(), "伏笔"), // 湖蓝
    HighlightSwatch(0xFFE39AAE.toInt(), "喜爱"), // 藕粉
    HighlightSwatch(0xFFA59BD8.toInt(), "存疑"), // 雾紫
)

internal enum class SelectionPanelMode {
    CompactBar,
    StyleAndColor,
    NoteEditor,
    Dictionary,
    MoreMenu,
    CharacterEditor,
}

private val LegacySemanticLabelAliases = mapOf(
    "金句摘录" to "金句",
    "人物描写" to "共鸣",
    "伏笔线索" to "伏笔",
    "核心冲突" to "喜爱",
    "个人感想" to "存疑",
)

internal fun resolveSemanticLabel(argb: Int, customMap: Map<Int, String>): String {
    val custom = customMap[argb]?.trim()
    if (!custom.isNullOrEmpty()) {
        return LegacySemanticLabelAliases[custom] ?: custom
    }
    return SquartorHighlightPalette.firstOrNull { it.argb == argb }?.defaultLabel ?: "标记"
}

internal fun estimateSelectionPanelMaxHeightDp(
    mode: SelectionPanelMode,
    hasExistingCharacterNote: Boolean = false,
): Float = when (mode) {
    SelectionPanelMode.CompactBar -> 48f
    SelectionPanelMode.StyleAndColor -> 132f
    SelectionPanelMode.MoreMenu -> 168f
    SelectionPanelMode.NoteEditor -> 266f
    SelectionPanelMode.Dictionary -> if (hasExistingCharacterNote) 268f else 288f
    SelectionPanelMode.CharacterEditor -> 236f
}

/**
 * Resolves whether the selection / more / dictionary / character popup should anchor ABOVE or
 * BELOW the selected text strictly from the target mode's full estimated height — never from
 * live animating height — preventing mid-animation or post-async-load flips.
 */
internal fun computeSelectionPopupPlaceAbove(
    firstRectTopPx: Float,
    lastRectBottomPx: Float,
    safeTopPx: Float,
    safeBottomPx: Float,
    screenHeightPx: Float,
    liftGapPx: Float,
    estimatedPanelHeightPx: Float,
): Boolean {
    val spaceAbove = (firstRectTopPx - liftGapPx - safeTopPx).coerceAtLeast(0f)
    val spaceBelow = (screenHeightPx - lastRectBottomPx - liftGapPx - safeBottomPx).coerceAtLeast(0f)
    if (spaceAbove >= estimatedPanelHeightPx) return true
    if (spaceBelow >= estimatedPanelHeightPx) return false
    return spaceAbove >= spaceBelow
}

/**
 * Unified Single-Pass AGSL Liquid Glass text-selection toolbar & annotation inspector powered by
 * `rememberLiquidGlassPopupDriver` (`LiquidGlassPopupOpening.Grow`):
 * - One seamless optical liquid-glass surface (zero two-layer rim/veil, zero mid-flight blur pop)
 * - 1-tap highlight flow: tapping `● 划线` applies highlight immediately AND expands seamlessly
 *   in-place into the compact 2-row Style & Color inspector (never resetting back to CompactBar)
 * - Tapping an existing highlight opens directly into Style & Color / NoteEditor
 * - 2D tanh rubber-band drag + live AGSL finger spotlight + drag-away-to-dismiss + elastic retract.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ReaderSelectionToolbarOverlay(
    book: BookEntry,
    selectedText: String,
    selectionRects: List<Rect>,
    existingAnnotation: ReaderAnnotation?,
    lastHighlightStyle: AnnotationStyle = AnnotationStyle.highlight,
    lastHighlightColorArgb: Int = SquartorHighlightPalette.first().argb,
    existingCharacterNote: CharacterNote?,
    colorSemantics: Map<Int, String>,
    isDraggingHandle: Boolean,
    isDismissing: Boolean,
    initialMode: SelectionPanelMode = SelectionPanelMode.CompactBar,
    dictionaryResult: DictionaryLookupResult?,
    isLoadingDictionary: Boolean,
    palette: AppPalette,
    readerPaper: ReaderPalette,
    style: ReadingStyle,
    glass: ReaderGlassColors,
    backdrop: GlassBackdrop?,
    safeTop: Dp,
    safeBottom: Dp,
    onRequestDictionaryLookup: (String) -> Unit,
    onApplyHighlight: (AnnotationStyle, Int) -> Unit,
    onSaveNote: (String, AnnotationStyle, Int) -> Unit,
    onDeleteAnnotation: (String) -> Unit,
    onUpdateColorSemantic: (Int, String) -> Unit,
    onSaveCharacterNote: (name: String, note: String, colorArgb: Int) -> Unit,
    onDeleteCharacterNote: (String) -> Unit,
    onReadFromHere: () -> Unit,
    onSearchInBook: (String) -> Unit,
    onOpenQuoteCard: (String) -> Unit,
    onShareText: (String) -> Unit,
    onDragSelectionHandle: ((isStartHandle: Boolean, offsetInPage: Offset) -> Unit)? = null,
    onDragSelectionHandleEnd: (() -> Unit)? = null,
    onDismissRequest: () -> Unit,
    onDismissed: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val latestOnDismissed by rememberUpdatedState(onDismissed)
    val latestOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val latestSelectionRects by rememberUpdatedState(selectionRects)
    val latestOnDragSelectionHandle by rememberUpdatedState(onDragSelectionHandle)
    val latestOnDragSelectionHandleEnd by rememberUpdatedState(onDragSelectionHandleEnd)
    val latestIsDismissing by rememberUpdatedState(isDismissing)

    val firstRect = selectionRects.firstOrNull() ?: return
    val lastRect = selectionRects.lastOrNull() ?: firstRect

    // Key panelMode ONLY on initialMode (NEVER on existingAnnotation?.id!) so creating a new
    // highlight via `● 划线` smoothly expands into StyleAndColor instead of resetting to CompactBar.
    var panelMode by remember(initialMode) { mutableStateOf(initialMode) }
    var chosenStyle by remember { mutableStateOf(existingAnnotation?.style ?: lastHighlightStyle) }
    var chosenColorArgb by remember { mutableIntStateOf(existingAnnotation?.colorArgb ?: lastHighlightColorArgb) }
    var noteDraft by remember { mutableStateOf(existingAnnotation?.noteText.orEmpty()) }
    var syncedAnnotationId by remember { mutableStateOf(existingAnnotation?.id) }
    LaunchedEffect(existingAnnotation?.id) {
        val ann = existingAnnotation
        if (ann != null && ann.id != syncedAnnotationId) {
            syncedAnnotationId = ann.id
            chosenStyle = ann.style
            chosenColorArgb = ann.colorArgb
            if (noteDraft.isEmpty() && !ann.noteText.isNullOrBlank()) {
                noteDraft = ann.noteText
            }
        }
    }
    var editingSemanticColorArgb by remember { mutableStateOf<Int?>(null) }
    var semanticDraft by remember { mutableStateOf("") }

    var charNameDraft by remember(selectedText, existingCharacterNote?.id) {
        mutableStateOf(existingCharacterNote?.name ?: selectedText.trim().take(16))
    }
    var charNoteDraft by remember(existingCharacterNote?.id) {
        mutableStateOf(existingCharacterNote?.note.orEmpty())
    }
    var charColorArgb by remember(existingCharacterNote?.id) {
        mutableIntStateOf(existingCharacterNote?.colorArgb ?: SquartorHighlightPalette[2].argb)
    }

    val bookFontFamily = remember(context, style.fontPath, style.fontWeightValue) {
        runCatching {
            FontFamily(NativeStaticLayoutPager.resolveTypeface(context, style.fontPath, style.fontWeightValue))
        }.getOrDefault(FontFamily.Default)
    }

    LaunchedEffect(panelMode, selectedText) {
        if (panelMode == SelectionPanelMode.Dictionary && selectedText.isNotBlank()) {
            onRequestDictionaryLookup(selectedText.trim())
        }
    }

    val targetVisible = !isDismissing && !isDraggingHandle
    val anchorRectRef = remember { arrayOfNulls<Rect>(1) }
    val targetRectRef = remember { arrayOfNulls<Rect>(1) }
    val cardCornerDp = if (panelMode == SelectionPanelMode.CompactBar) 23.dp else 22.dp
    val cardCornerPx = with(density) { cardCornerDp.toPx() }
    val dismissedNotifiedRef = remember { booleanArrayOf(false) }

    val driver = rememberLiquidGlassPopupDriver(
        visible = targetVisible,
        opening = LiquidGlassPopupOpening.Grow,
        animateOnEnter = true,
        instant = powerSave,
        itemCount = 1,
        anchorRectProvider = { anchorRectRef[0] },
        targetRectProvider = { targetRectRef[0] },
        densityVal = density.density,
        panelRadiusPx = cardCornerPx,
        largeSheetMode = false,
        onSettledClosedSync = {
            if (latestIsDismissing && !dismissedNotifiedRef[0]) {
                dismissedNotifiedRef[0] = true
                latestOnDismissed()
            }
        },
    )

    LaunchedEffect(isDismissing, driver.isSettledClosed) {
        if (isDismissing && driver.isSettledClosed && !dismissedNotifiedRef[0]) {
            dismissedNotifiedRef[0] = true
            latestOnDismissed()
        }
    }

    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val agslHolder = remember(backdrop, preBlurredBackdrops, powerSave, surfaceMaterial) {
        if (!powerSave &&
            surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
            RenderPerfLabState.singlePassAgslGlass &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            findPreBlurredBackdrop(backdrop, preBlurredBackdrops)
        } else {
            null
        }
    }
    val useSinglePassAgsl = agslHolder != null

    val selectedAccent = remember(glass.dark, palette.primarySoft, palette.accentText) {
        if (glass.dark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
    }
    val liveOpacityOverride = LocalLiveReaderOverlayOpacityState.current?.floatValue
    val effectiveOpacity = if (liveOpacityOverride != null && !liveOpacityOverride.isNaN()) {
        liveOpacityOverride
    } else {
        style.readerOverlayOpacity
    }
    val agslPanelTint = remember(glass.dark, effectiveOpacity) {
        val base = resolveReaderSheetGlassBaseColor(effectiveOpacity, glass.dark)
        val targetAlpha = computeReaderOverlayTargetOpacity(effectiveOpacity, glass.dark)
        base.copy(alpha = targetAlpha)
    }
    val fallbackOpacityMix = remember(glass.dark, effectiveOpacity) {
        resolveReaderSheetOpacityMix(effectiveOpacity, glass.dark)
    }
    val fallbackSheetTint = remember(glass.dark, effectiveOpacity, fallbackOpacityMix.vitroTintAlpha) {
        resolveReaderSheetGlassBaseColor(effectiveOpacity, glass.dark)
            .copy(alpha = fallbackOpacityMix.vitroTintAlpha.coerceAtLeast(0.24f))
    }

    val dragPullX = remember { Animatable(0f) }
    val dragPullY = remember { Animatable(0f) }
    var isTouching by remember { mutableStateOf(false) }
    var localPointer by remember { mutableStateOf(Offset.Unspecified) }

    LaunchedEffect(targetVisible) {
        if (!targetVisible) {
            isTouching = false
            localPointer = Offset.Unspecified
            if (abs(dragPullX.value) > 0.25f || abs(dragPullY.value) > 0.25f) {
                launch {
                    dragPullX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 460f))
                }
                launch {
                    dragPullY.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 460f))
                }
            }
        }
    }

    fun evaluateSnapshot(): LiquidPopupFrameSnapshot? {
        val a = anchorRectRef[0] ?: return null
        val t = targetRectRef[0] ?: return null
        val anchorCornerPx = (minOf(a.width, a.height) * 0.5f).coerceAtLeast(2f)
        return driver.evaluateSnapshot(
            anchorRect = a,
            targetRect = t,
            anchorCornerPx = anchorCornerPx,
            panelRadiusPx = cardCornerPx,
            density = density.density,
            sourceHasGlassBackground = false,
        )
    }

    fun resolveSurfaceAlpha(): Float {
        if (!targetVisible && driver.isSettledClosed) return 0f
        val snap = evaluateSnapshot() ?: return 0f
        return snap.openProgress.coerceIn(0f, 1f)
    }

    val contentBlurCache = remember { PopoverBlurEffectCache() }
    val panelClipPath = remember { Path() }
    val closeFreezeLayer = rememberGraphicsLayer()
    val closeFreezeReady = remember { mutableStateOf(false) }
    if (targetVisible && closeFreezeReady.value) {
        closeFreezeReady.value = false
    }
    val closeFreezeSizeRef = remember { arrayOf(IntSize.Zero) }
    val fallbackCornerSize = remember {
        object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float {
                val maxR = (minOf(shapeSize.width, shapeSize.height) * 0.5f).coerceAtLeast(0f)
                val r = evaluateSnapshot()?.panelRadiusPx ?: cardCornerPx
                return r.coerceIn(0f, maxR)
            }
        }
    }
    val fallbackShape = remember(fallbackCornerSize) { RoundedCornerShape(fallbackCornerSize) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenW = maxWidth
        val screenH = maxHeight
        val screenWPx = with(density) { screenW.toPx() }
        val screenHPx = with(density) { screenH.toPx() }
        val safeTopPx = with(density) { (safeTop + 12.dp).toPx() }
        val safeBottomPx = with(density) { (safeBottom + 16.dp).toPx() }

        val targetWidthDp = when (panelMode) {
            SelectionPanelMode.CompactBar -> minOf(316.dp, (screenW - 24.dp).coerceAtLeast(248.dp))
            SelectionPanelMode.StyleAndColor -> minOf(336.dp, (screenW - 24.dp).coerceAtLeast(268.dp))
            SelectionPanelMode.MoreMenu -> minOf(318.dp, (screenW - 24.dp).coerceAtLeast(260.dp))
            SelectionPanelMode.NoteEditor,
            SelectionPanelMode.Dictionary,
            SelectionPanelMode.CharacterEditor,
            -> minOf(342.dp, (screenW - 24.dp).coerceAtLeast(276.dp))
        }
        val estimatedMaxHeightDp = estimateSelectionPanelMaxHeightDp(
            mode = panelMode,
            hasExistingCharacterNote = existingCharacterNote != null,
        )
        val estimatedMaxHeightPx = with(density) { estimatedMaxHeightDp.dp.toPx() }
        val targetWidthPx = with(density) { targetWidthDp.toPx() }
        val liftGapPx = with(density) { 12.dp.toPx() }
        val edgePadPx = with(density) { 12.dp.toPx() }

        val placeAbove = remember(
            panelMode,
            firstRect.top.roundToInt(),
            lastRect.bottom.roundToInt(),
            safeTopPx.roundToInt(),
            safeBottomPx.roundToInt(),
            screenHPx.roundToInt(),
            existingCharacterNote != null,
        ) {
            computeSelectionPopupPlaceAbove(
                firstRectTopPx = firstRect.top,
                lastRectBottomPx = lastRect.bottom,
                safeTopPx = safeTopPx,
                safeBottomPx = safeBottomPx,
                screenHeightPx = screenHPx,
                liftGapPx = liftGapPx,
                estimatedPanelHeightPx = estimatedMaxHeightPx,
            )
        }

        val anchorX = ((firstRect.left + firstRect.right) * 0.5f)
            .coerceIn(edgePadPx + 18f, (screenWPx - edgePadPx - 18f).coerceAtLeast(edgePadPx + 18f))
        val anchorY = if (placeAbove) firstRect.top else lastRect.bottom
        val anchorHalfW = with(density) { 16.dp.toPx() }
        val anchorHalfH = with(density) { 6.dp.toPx() }
        val resolvedAnchorRect = Rect(
            left = anchorX - anchorHalfW,
            top = anchorY - anchorHalfH,
            right = anchorX + anchorHalfW,
            bottom = anchorY + anchorHalfH,
        )

        // Smooth glide if switching from CompactBar to a taller panel flips above -> below
        val flipOffsetYAnim = remember { Animatable(0f) }
        var flipSyncedPlaceAbove by remember { mutableStateOf(placeAbove) }
        val lastRenderedTopPxRef = remember { floatArrayOf(Float.NaN) }
        val lastResolvedTopPxRef = remember { floatArrayOf(Float.NaN) }
        LaunchedEffect(placeAbove) {
            if (flipSyncedPlaceAbove != placeAbove) {
                val prevTop = lastRenderedTopPxRef[0]
                val nextTop = lastResolvedTopPxRef[0]
                val delta = if (targetVisible && !prevTop.isNaN() && !nextTop.isNaN()) {
                    prevTop - nextTop
                } else {
                    0f
                }
                flipSyncedPlaceAbove = placeAbove
                if (abs(delta) > 1f) {
                    flipOffsetYAnim.snapTo(delta)
                    flipOffsetYAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = if (powerSave) {
                            tween(durationMillis = 110, easing = FastOutSlowInEasing)
                        } else {
                            spring(dampingRatio = 0.82f, stiffness = 460f, visibilityThreshold = 0.5f)
                        },
                    )
                } else {
                    flipOffsetYAnim.snapTo(0f)
                }
            }
        }

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                // [0] Full-screen gesture layer: routes start/end teardrop handle grabs directly to
                // onDragSelectionHandle and dismisses cleanly on outside tap.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (!isDismissing) {
                                Modifier.pointerInput(density.density) {
                                    val knobRadiusPx = 5.5.dp.toPx()
                                    val hitRadiusPx = 40.dp.toPx()
                                    val touchSlop = viewConfiguration.touchSlop
                                    fun distanceToVerticalStem(pX: Float, pY: Float, x: Float, yTop: Float, yBottom: Float): Float {
                                        val clampedY = pY.coerceIn(minOf(yTop, yBottom), maxOf(yTop, yBottom))
                                        return hypot(pX - x, pY - clampedY)
                                    }
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = true, pass = PointerEventPass.Main)
                                        if (latestIsDismissing) return@awaitEachGesture
                                        val selRects = latestSelectionRects
                                        val dragHandler = latestOnDragSelectionHandle
                                        if (selRects.isNotEmpty() && dragHandler != null) {
                                            val fRect = selRects.first()
                                            val lRect = selRects.last()
                                            val distStart = distanceToVerticalStem(
                                                pX = down.position.x,
                                                pY = down.position.y,
                                                x = fRect.left,
                                                yTop = fRect.top - knobRadiusPx * 1.6f,
                                                yBottom = fRect.bottom,
                                            )
                                            val distEnd = distanceToVerticalStem(
                                                pX = down.position.x,
                                                pY = down.position.y,
                                                x = lRect.right,
                                                yTop = lRect.top,
                                                yBottom = lRect.bottom + knobRadiusPx * 1.6f,
                                            )
                                            val grabbedStart = distStart <= hitRadiusPx && distStart <= distEnd
                                            val grabbedEnd = !grabbedStart && distEnd <= hitRadiusPx
                                            if (grabbedStart || grabbedEnd) {
                                                down.consume()
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                val isStart = grabbedStart
                                                val yAdjust = if (isStart) knobRadiusPx * 1.15f else -knobRadiusPx * 1.15f
                                                val pointerId = down.id
                                                try {
                                                    dragHandler(isStart, Offset(down.position.x, down.position.y + yAdjust))
                                                    while (true) {
                                                        val event = awaitPointerEvent(PointerEventPass.Main)
                                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                                            ?: event.changes.firstOrNull()
                                                        if (change == null) break
                                                        change.consume()
                                                        if (!change.pressed) break
                                                        latestOnDragSelectionHandle?.invoke(
                                                            isStart,
                                                            Offset(change.position.x, change.position.y + yAdjust),
                                                        )
                                                    }
                                                } finally {
                                                    latestOnDragSelectionHandleEnd?.invoke()
                                                }
                                                return@awaitEachGesture
                                            }
                                        }
                                        val startPos = down.position
                                        val pointerId = down.id
                                        var movedTooFar = false
                                        while (true) {
                                            val event = awaitPointerEvent(PointerEventPass.Main)
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                                ?: event.changes.firstOrNull()
                                            if (change == null || change.isConsumed) {
                                                movedTooFar = true
                                                break
                                            }
                                            if (hypot(change.position.x - startPos.x, change.position.y - startPos.y) > touchSlop) {
                                                movedTooFar = true
                                            }
                                            if (!change.pressed) {
                                                if (!movedTooFar) {
                                                    change.consume()
                                                    latestOnDismissRequest()
                                                }
                                                break
                                            }
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                )

                // [1] Single-Pass AGSL Liquid Glass (API 33+) or single-layer Vitro fallback
                if (agslHolder != null) {
                    SinglePassAgslPopoverGlassLayer(
                        holder = agslHolder,
                        snapshotProvider = { evaluateSnapshot() },
                        dragPullProvider = { Offset(dragPullX.value, dragPullY.value) },
                        surfaceAlphaProvider = { resolveSurfaceAlpha() },
                        isDark = glass.dark,
                        blurLevel = style.glassBlurLevel,
                        isDockOrbAnchor = false,
                        panelTintOverride = agslPanelTint,
                        anchorTintOverride = agslPanelTint,
                        pointerOverlayProvider = {
                            val t = targetRectRef[0]
                            if (localPointer != Offset.Unspecified && t != null) {
                                Offset(
                                    x = t.left + dragPullX.value + localPointer.x,
                                    y = t.top + dragPullY.value + localPointer.y,
                                )
                            } else {
                                Offset.Unspecified
                            }
                        },
                        pointerPressedProvider = { isTouching },
                        reserveRectProvider = { targetRectRef[0] },
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .graphicsLayer { alpha = resolveSurfaceAlpha() }
                            .ios27GlassSurface(
                                shape = fallbackShape,
                                palette = palette,
                                style = style,
                                variant = Ios27GlassVariant.Chrome,
                                backdrop = if (powerSave) null else backdrop,
                                tintOverride = fallbackSheetTint,
                                showContrastBorder = false,
                                darkPaperOverride = glass.dark,
                                disableAcrossBlur = false,
                                showFingerHighlight = false,
                            ),
                    )
                }

                // [2] Interactive toolbar body clipped to live Glasmio silhouette + 2D rubber-band drag
                Box(
                    modifier = Modifier
                        .drawWithContent {
                            val snap = evaluateSnapshot()
                            val t = targetRectRef[0]
                            if (snap != null && t != null) {
                                val clipL = snap.panelRect.left - t.left
                                val clipT = snap.panelRect.top - t.top
                                val clipR = snap.panelRect.right - t.left
                                val clipB = snap.panelRect.bottom - t.top
                                val radX = snap.panelRadiusXPx.coerceIn(1f, snap.panelRect.width * 0.5f)
                                val radY = snap.panelRadiusYPx.coerceIn(1f, snap.panelRect.height * 0.5f)
                                if (clipR > clipL + 1f && clipB > clipT + 1f) {
                                    panelClipPath.rewind()
                                    panelClipPath.addRoundRect(
                                        RoundRect(
                                            left = clipL,
                                            top = clipT,
                                            right = clipR,
                                            bottom = clipB,
                                            cornerRadius = CornerRadius(radX, radY),
                                        ),
                                    )
                                    clipPath(panelClipPath) {
                                        this@drawWithContent.drawContent()
                                    }
                                }
                            } else {
                                drawContent()
                            }
                        }
                        .graphicsLayer {
                            val snap = evaluateSnapshot()
                            val target = targetRectRef[0]
                            if (snap != null && target != null) {
                                val localL = snap.panelRect.left - target.left
                                val localT = snap.panelRect.top - target.top
                                val curW = snap.panelRect.width.coerceAtLeast(1f)
                                val curH = snap.panelRect.height.coerceAtLeast(1f)
                                val fullW = size.width.coerceAtLeast(1f)
                                val fullH = size.height.coerceAtLeast(1f)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = (curW / fullW) * snap.contentZoom
                                scaleY = (curH / fullH) * snap.contentZoom
                                translationX = localL + curW * 0.5f * (1f - snap.contentZoom)
                                translationY = localT + curH * 0.5f * (1f - snap.contentZoom)
                                alpha = snap.contentAlpha.coerceIn(0f, 1f)
                                renderEffect = contentBlurCache.resolveBlurEffect(
                                    blurDp = snap.contentBlurDp,
                                    densityVal = this.density,
                                    enabled = !powerSave,
                                )
                            } else {
                                alpha = 0f
                            }
                        },
                ) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .drawBehind {
                                if (!targetVisible && closeFreezeReady.value && closeFreezeSizeRef[0].width > 0) {
                                    drawLayer(closeFreezeLayer)
                                }
                            },
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize(
                                animationSpec = if (powerSave) {
                                    tween(110)
                                } else {
                                    spring(dampingRatio = 0.80f, stiffness = 460f)
                                },
                            )
                            .graphicsLayer {
                                if (!targetVisible && closeFreezeReady.value) {
                                    translationX = -100_000f
                                    alpha = 0f
                                }
                            }
                            .then(
                                if (targetVisible) {
                                    Modifier.pointerInput(targetVisible) {
                                        val maxPullPx = with(density) { 16.dp.toPx() }
                                        val dismissPullPx = with(density) { 56.dp.toPx() }
                                        awaitEachGesture {
                                            val firstEvent = awaitPointerEvent(PointerEventPass.Main)
                                            val down = firstEvent.changes.firstOrNull { it.pressed } ?: return@awaitEachGesture
                                            val startPos = down.position
                                            val pointerId = down.id
                                            isTouching = true
                                            localPointer = startPos
                                            var maxDragDist = 0f
                                            var draggingPanel = false

                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Main)
                                                val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                                if (!change.pressed) {
                                                    isTouching = false
                                                    localPointer = Offset.Unspecified
                                                    if (draggingPanel && maxDragDist >= dismissPullPx) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                        latestOnDismissRequest()
                                                    } else if (draggingPanel) {
                                                        scope.launch {
                                                            dragPullX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                                        }
                                                        scope.launch {
                                                            dragPullY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 420f))
                                                        }
                                                    }
                                                    break
                                                }
                                                localPointer = change.position
                                                if (!change.isConsumed) {
                                                    val dx = change.position.x - startPos.x
                                                    val dy = change.position.y - startPos.y
                                                    val dist = hypot(dx, dy)
                                                    if (!draggingPanel && dist > viewConfiguration.touchSlop) {
                                                        draggingPanel = true
                                                    }
                                                    if (draggingPanel) {
                                                        change.consume()
                                                        if (dist > maxDragDist) maxDragDist = dist
                                                        val rx = maxPullPx * tanh(dx * 0.28f / maxPullPx.coerceAtLeast(1f))
                                                        val ry = maxPullPx * tanh(dy * 0.28f / maxPullPx.coerceAtLeast(1f))
                                                        scope.launch {
                                                            dragPullX.snapTo(rx)
                                                            dragPullY.snapTo(ry)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            )
                            .drawWithContent {
                                if (!targetVisible) {
                                    val wPx = size.width.roundToInt()
                                    val hPx = size.height.roundToInt()
                                    if (wPx > 0 && hPx > 0) {
                                        val sz = IntSize(wPx, hPx)
                                        if (!closeFreezeReady.value || closeFreezeSizeRef[0] != sz) {
                                            closeFreezeLayer.alpha = 1f
                                            closeFreezeLayer.compositingStrategy = LayerCompositingStrategy.Offscreen
                                            closeFreezeLayer.record(size = sz) {
                                                this@drawWithContent.drawContent()
                                            }
                                            closeFreezeSizeRef[0] = sz
                                            closeFreezeReady.value = true
                                        }
                                        drawLayer(closeFreezeLayer)
                                        return@drawWithContent
                                    }
                                }
                                this@drawWithContent.drawContent()
                            },
                    ) {
                        CompositionLocalProvider(
                            LocalVitroBackdrop provides null,
                            LocalKyantBackdrop provides null,
                            LocalGlassDarkTheme provides glass.dark,
                        ) {
                            AnimatedContent(
                                targetState = panelMode,
                                transitionSpec = {
                                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.96f, animationSpec = tween(170)))
                                        .togetherWith(fadeOut(tween(100)) + scaleOut(targetScale = 0.97f, animationSpec = tween(100)))
                                },
                                label = "selectionPanelMode",
                            ) { mode ->
                                when (mode) {
                                    SelectionPanelMode.CompactBar -> {
                                        CompactSelectionBarRow(
                                            chosenColor = Color(chosenColorArgb),
                                            hasExisting = existingAnnotation != null,
                                            glass = glass,
                                            selectedAccent = selectedAccent,
                                            onTapHighlight = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                if (existingAnnotation == null) {
                                                    onApplyHighlight(chosenStyle, chosenColorArgb)
                                                }
                                                panelMode = SelectionPanelMode.StyleAndColor
                                            },
                                            onTapNote = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                panelMode = SelectionPanelMode.NoteEditor
                                            },
                                            onTapCopy = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                clipboardManager?.setPrimaryClip(
                                                    ClipData.newPlainText("plain text", selectedText),
                                                )
                                                onDismissRequest()
                                            },
                                            onTapDict = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                panelMode = SelectionPanelMode.Dictionary
                                            },
                                            onTapMore = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                panelMode = SelectionPanelMode.MoreMenu
                                            },
                                        )
                                    }

                                    SelectionPanelMode.StyleAndColor -> {
                                        HighlightStyleAndColorPanel(
                                            chosenStyle = chosenStyle,
                                            chosenColorArgb = chosenColorArgb,
                                            colorSemantics = colorSemantics,
                                            hasExisting = existingAnnotation != null,
                                            editingSemanticColorArgb = editingSemanticColorArgb,
                                            semanticDraft = semanticDraft,
                                            glass = glass,
                                            selectedAccent = selectedAccent,
                                            onSelectStyle = { nextStyle ->
                                                chosenStyle = nextStyle
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                onApplyHighlight(nextStyle, chosenColorArgb)
                                            },
                                            onSelectColor = { nextArgb ->
                                                chosenColorArgb = nextArgb
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                onApplyHighlight(chosenStyle, nextArgb)
                                            },
                                            onLongPressColor = { argb ->
                                                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                                editingSemanticColorArgb = argb
                                                semanticDraft = resolveSemanticLabel(argb, colorSemantics)
                                            },
                                            onSemanticDraftChange = { semanticDraft = it },
                                            onCommitSemantic = {
                                                val targetArgb = editingSemanticColorArgb
                                                val cleaned = semanticDraft.trim().take(8)
                                                if (targetArgb != null && cleaned.isNotEmpty()) {
                                                    onUpdateColorSemantic(targetArgb, cleaned)
                                                }
                                                editingSemanticColorArgb = null
                                            },
                                            onCancelSemantic = { editingSemanticColorArgb = null },
                                            onDelete = {
                                                existingAnnotation?.id?.let { onDeleteAnnotation(it) }
                                                onDismissRequest()
                                            },
                                            onBackToCompact = { panelMode = SelectionPanelMode.CompactBar },
                                        )
                                    }

                                    SelectionPanelMode.NoteEditor -> {
                                        NoteEditorPanel(
                                            quoteText = selectedText,
                                            noteDraft = noteDraft,
                                            accentColor = Color(chosenColorArgb),
                                            chosenColorArgb = chosenColorArgb,
                                            colorSemantics = colorSemantics,
                                            hasExisting = existingAnnotation != null,
                                            bookFontFamily = bookFontFamily,
                                            glass = glass,
                                            selectedAccent = selectedAccent,
                                            onSelectColor = { nextArgb ->
                                                chosenColorArgb = nextArgb
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            },
                                            onDraftChange = { noteDraft = it },
                                            onDelete = {
                                                existingAnnotation?.id?.let { onDeleteAnnotation(it) }
                                                onDismissRequest()
                                            },
                                            onCancel = { panelMode = SelectionPanelMode.CompactBar },
                                            onSave = {
                                                onSaveNote(noteDraft.trim(), chosenStyle, chosenColorArgb)
                                                onDismissRequest()
                                            },
                                        )
                                    }

                                    SelectionPanelMode.Dictionary -> {
                                        OfflineDictionaryPanel(
                                            word = selectedText.trim(),
                                            result = dictionaryResult,
                                            isLoading = isLoadingDictionary,
                                            bookFontFamily = bookFontFamily,
                                            glass = glass,
                                            selectedAccent = selectedAccent,
                                            onOpenCharacterEditor = {
                                                val existing = dictionaryResult?.characterNote ?: existingCharacterNote
                                                charNameDraft = existing?.name ?: selectedText.trim().take(16)
                                                charNoteDraft = existing?.note.orEmpty()
                                                charColorArgb = existing?.colorArgb ?: SquartorHighlightPalette[2].argb
                                                panelMode = SelectionPanelMode.CharacterEditor
                                            },
                                            onSearchInBook = { w ->
                                                onDismissRequest()
                                                onSearchInBook(w)
                                            },
                                            onLaunchExternalApp = { app ->
                                                ReaderDictionaryEngine.launchProcessTextApp(context, app, selectedText.trim())
                                            },
                                            onWebLookup = { w ->
                                                runCatching {
                                                    val encoded = Uri.encode(w)
                                                    val intent = Intent(
                                                        Intent.ACTION_VIEW,
                                                        Uri.parse("https://www.bing.com/dict/search?q=$encoded"),
                                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    context.startActivity(intent)
                                                }
                                            },
                                            onBack = { panelMode = SelectionPanelMode.CompactBar },
                                        )
                                    }

                                    SelectionPanelMode.MoreMenu -> {
                                        SelectionMoreMenuPanel(
                                            glass = glass,
                                            selectedAccent = selectedAccent,
                                            onReadFromHere = {
                                                onDismissRequest()
                                                onReadFromHere()
                                            },
                                            onSearchInBook = {
                                                onDismissRequest()
                                                onSearchInBook(selectedText.trim())
                                            },
                                            onQuoteCard = {
                                                onDismissRequest()
                                                onOpenQuoteCard(selectedText.trim())
                                            },
                                            onSetCharacter = {
                                                charNameDraft = existingCharacterNote?.name ?: selectedText.trim().take(16)
                                                charNoteDraft = existingCharacterNote?.note.orEmpty()
                                                charColorArgb = existingCharacterNote?.colorArgb ?: SquartorHighlightPalette[2].argb
                                                panelMode = SelectionPanelMode.CharacterEditor
                                            },
                                            onShare = {
                                                onDismissRequest()
                                                onShareText(selectedText.trim())
                                            },
                                            onBack = { panelMode = SelectionPanelMode.CompactBar },
                                        )
                                    }

                                    SelectionPanelMode.CharacterEditor -> {
                                        CharacterNoteEditorPanel(
                                            nameDraft = charNameDraft,
                                            noteDraft = charNoteDraft,
                                            colorArgb = charColorArgb,
                                            existingId = existingCharacterNote?.id ?: dictionaryResult?.characterNote?.id,
                                            glass = glass,
                                            selectedAccent = selectedAccent,
                                            onNameChange = { charNameDraft = it },
                                            onNoteChange = { charNoteDraft = it },
                                            onColorChange = { charColorArgb = it },
                                            onDelete = { id ->
                                                onDeleteCharacterNote(id)
                                                onDismissRequest()
                                            },
                                            onCancel = { panelMode = SelectionPanelMode.CompactBar },
                                            onSave = {
                                                val cleanName = charNameDraft.trim()
                                                if (cleanName.isNotEmpty()) {
                                                    onSaveCharacterNote(cleanName, charNoteDraft.trim(), charColorArgb)
                                                }
                                                onDismissRequest()
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val layoutW = constraints.maxWidth.coerceAtLeast(1)
            val layoutH = constraints.maxHeight.coerceAtLeast(1)
            val maxAvailW = (layoutW - (edgePadPx * 2f).roundToInt()).coerceAtLeast(220)
            val effectiveW = targetWidthPx.roundToInt().coerceIn(220.coerceAtMost(maxAvailW), maxAvailW)
            val maxAvailH = (layoutH - (safeTopPx + safeBottomPx).roundToInt()).coerceAtLeast(100)

            val gesturePlaceable = measurables[0].measure(Constraints.fixed(layoutW, layoutH))
            val contentPlaceable = measurables[2].measure(
                Constraints(
                    minWidth = effectiveW,
                    maxWidth = effectiveW,
                    minHeight = 0,
                    maxHeight = maxAvailH,
                ),
            )
            val contentWf = contentPlaceable.width.toFloat().coerceAtLeast(1f)
            val contentHf = contentPlaceable.height.toFloat().coerceAtLeast(1f)

            val targetLeftPx = (anchorX - contentWf * 0.5f)
                .coerceIn(edgePadPx, (layoutW - contentWf - edgePadPx).coerceAtLeast(edgePadPx))
            val rawTargetTopPx = if (placeAbove) {
                (anchorY - liftGapPx - contentHf).coerceIn(safeTopPx, (layoutH - contentHf - safeBottomPx).coerceAtLeast(safeTopPx))
            } else {
                (anchorY + liftGapPx).coerceIn(safeTopPx, (layoutH - contentHf - safeBottomPx).coerceAtLeast(safeTopPx))
            }
            lastResolvedTopPxRef[0] = rawTargetTopPx
            val activeFlipOffsetY = if (flipSyncedPlaceAbove == placeAbove) {
                flipOffsetYAnim.value
            } else if (targetVisible && !lastRenderedTopPxRef[0].isNaN()) {
                lastRenderedTopPxRef[0] - rawTargetTopPx
            } else {
                0f
            }
            val effectiveTopPx = (rawTargetTopPx + activeFlipOffsetY)
                .coerceIn(safeTopPx, (layoutH - contentHf - safeBottomPx).coerceAtLeast(safeTopPx))
            lastRenderedTopPxRef[0] = effectiveTopPx

            val resolvedTargetRect = Rect(
                left = targetLeftPx,
                top = effectiveTopPx,
                right = targetLeftPx + contentWf,
                bottom = effectiveTopPx + contentHf,
            )
            anchorRectRef[0] = resolvedAnchorRect
            targetRectRef[0] = resolvedTargetRect

            val fallbackSnap = if (!useSinglePassAgsl) evaluateSnapshot() else null
            val fallbackRect = fallbackSnap?.panelRect ?: resolvedTargetRect
            val glassPlaceable = if (useSinglePassAgsl) {
                measurables[1].measure(Constraints.fixed(layoutW, layoutH))
            } else {
                measurables[1].measure(
                    Constraints.fixed(
                        fallbackRect.width.roundToInt().coerceAtLeast(1),
                        fallbackRect.height.roundToInt().coerceAtLeast(1),
                    ),
                )
            }

            layout(layoutW, layoutH) {
                gesturePlaceable.placeRelative(0, 0)
                val pullX = dragPullX.value
                val pullY = dragPullY.value
                if (useSinglePassAgsl) {
                    glassPlaceable.placeRelative(0, 0)
                } else {
                    glassPlaceable.placeRelative(
                        (fallbackRect.left + pullX).roundToInt(),
                        (fallbackRect.top + pullY).roundToInt(),
                    )
                }
                contentPlaceable.placeRelative(
                    (resolvedTargetRect.left + pullX).roundToInt(),
                    (resolvedTargetRect.top + pullY).roundToInt(),
                )
            }
        }
    }
}
