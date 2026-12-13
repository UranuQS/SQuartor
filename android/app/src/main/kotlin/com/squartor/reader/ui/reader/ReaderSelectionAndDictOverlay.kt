package com.squartor.reader.ui.reader

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.ios27GlassSurface
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassEffectContainer
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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

internal fun resolveSemanticLabel(argb: Int, customMap: Map<Int, String>): String {
    val custom = customMap[argb]?.trim()
    if (!custom.isNullOrEmpty()) return custom
    return SquartorHighlightPalette.firstOrNull { it.argb == argb }?.defaultLabel ?: "标记"
}

/**
 * Organic liquid-glass droplet-neck text-selection toolbar & expandable inspector.
 *
 * Motion grammar:
 * - On long-press confirm: a glass pearl spawns directly on the selection edge and lifts
 *   outward inside a shared `glassEffectContainer(spacing = 24.dp)`, optically stretching a real
 *   liquid-glass neck before cleanly pinching off into a directional caret + single-row pill.
 * - While dragging selection handles: compresses smoothly back into a small tracking pearl riding
 *   the selection edge, then blooms back open 200ms after handle release.
 * - On dismiss: plays the exact reverse retraction back into the selection edge.
 */
internal fun estimateSelectionPanelMaxHeightDp(
    mode: SelectionPanelMode,
    hasExistingCharacterNote: Boolean = false,
): Float = when (mode) {
    SelectionPanelMode.CompactBar -> 48f
    SelectionPanelMode.StyleAndColor -> 224f
    SelectionPanelMode.MoreMenu -> 168f
    SelectionPanelMode.NoteEditor -> 266f
    SelectionPanelMode.Dictionary -> if (hasExistingCharacterNote) 268f else 288f
    SelectionPanelMode.CharacterEditor -> 236f
}

/**
 * Resolves whether the selection / more / dictionary / character popup should anchor ABOVE or
 * BELOW the selected text strictly from the target mode's full estimated height — never from
 * live animating `onSizeChanged` height — preventing mid-animation or post-async-load flips.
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

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ReaderSelectionToolbarOverlay(
    book: BookEntry,
    selectedText: String,
    selectionRects: List<Rect>,
    existingAnnotation: ReaderAnnotation?,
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
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }
    val powerSave = LocalPowerSaveMode.current
    val latestOnDismissed by rememberUpdatedState(onDismissed)
    val latestOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val latestSelectionRects by rememberUpdatedState(selectionRects)
    val latestOnDragSelectionHandle by rememberUpdatedState(onDragSelectionHandle)
    val latestOnDragSelectionHandleEnd by rememberUpdatedState(onDragSelectionHandleEnd)
    val latestIsDismissing by rememberUpdatedState(isDismissing)

    val firstRect = selectionRects.firstOrNull() ?: return
    val lastRect = selectionRects.lastOrNull() ?: firstRect

    var panelMode by remember(existingAnnotation?.id, initialMode) { mutableStateOf(initialMode) }
    var chosenStyle by remember(existingAnnotation?.id) {
        mutableStateOf(existingAnnotation?.style ?: AnnotationStyle.highlight)
    }
    var chosenColorArgb by remember(existingAnnotation?.id) {
        mutableStateOf(existingAnnotation?.colorArgb ?: SquartorHighlightPalette.first().argb)
    }
    var noteDraft by remember(existingAnnotation?.id) {
        mutableStateOf(existingAnnotation?.noteText.orEmpty())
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
        mutableStateOf(existingCharacterNote?.colorArgb ?: SquartorHighlightPalette[2].argb)
    }

    val bookFontFamily = remember(context, style.fontPath, style.fontWeightValue) {
        runCatching {
            FontFamily(NativeStaticLayoutPager.resolveTypeface(context, style.fontPath, style.fontWeightValue))
        }.getOrDefault(FontFamily.Default)
    }

    // Organic droplet emergence state: 0f = fused on text edge, 0.24f = tracking pearl while dragging, 1f = full bloom
    val emergeAnim = remember { Animatable(0f) }
    LaunchedEffect(isDismissing, isDraggingHandle) {
        when {
            isDismissing -> {
                emergeAnim.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing),
                )
                latestOnDismissed()
            }
            isDraggingHandle -> {
                emergeAnim.animateTo(
                    targetValue = 0.22f,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = 540f),
                )
            }
            else -> {
                if (emergeAnim.value > 0.05f && emergeAnim.value < 0.5f) {
                    // Brief settle pause after handle release before springing toolbar back out
                    delay(120L)
                }
                emergeAnim.animateTo(
                    targetValue = 1f,
                    animationSpec = if (powerSave) {
                        tween(durationMillis = 120, easing = FastOutSlowInEasing)
                    } else {
                        spring(dampingRatio = 0.56f, stiffness = 430f, visibilityThreshold = 0.001f)
                    },
                )
            }
        }
    }

    LaunchedEffect(panelMode, selectedText) {
        if (panelMode == SelectionPanelMode.Dictionary && selectedText.isNotBlank()) {
            onRequestDictionaryLookup(selectedText.trim())
        }
    }

    val selectedAccent = remember(glass.dark, palette.primarySoft, palette.accentText) {
        if (glass.dark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
    }
    val selectionOpacityMix = remember(glass.dark, style.readerOverlayOpacity) {
        resolveReaderSheetOpacityMix(style.readerOverlayOpacity, glass.dark)
    }
    val sheetBaseColor = if (glass.dark) Color(0xFF1E2028) else Color(0xFFF6F7FB)
    val sheetBaseTint = remember(sheetBaseColor, selectionOpacityMix.vitroTintAlpha) {
        sheetBaseColor.copy(alpha = selectionOpacityMix.vitroTintAlpha)
    }
    val selectionCaretColor = remember(sheetBaseColor, selectionOpacityMix.targetOpacity) {
        sheetBaseColor.copy(alpha = selectionOpacityMix.targetOpacity)
    }
    val caretPath = remember { Path() }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val screenW = maxWidth
        val screenH = maxHeight
        val screenWPx = with(density) { screenW.toPx() }
        val screenHPx = with(density) { screenH.toPx() }
        val safeTopPx = with(density) { (safeTop + 12.dp).toPx() }
        val safeBottomPx = with(density) { (safeBottom + 16.dp).toPx() }

        val targetWidthDp = when (panelMode) {
            SelectionPanelMode.CompactBar -> minOf(316.dp, (screenW - 24.dp).coerceAtLeast(248.dp))
            SelectionPanelMode.StyleAndColor -> minOf(332.dp, (screenW - 24.dp).coerceAtLeast(264.dp))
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
        var measuredCardHeightPx by remember { mutableIntStateOf(0) }
        val targetWidthPx = with(density) { targetWidthDp.toPx() }
        val activeHeightPx = if (measuredCardHeightPx > 0) {
            measuredCardHeightPx.toFloat()
        } else {
            estimatedMaxHeightPx
        }
        val liftGapPx = with(density) { 13.dp.toPx() }
        val edgePadPx = with(density) { 12.dp.toPx() }

        // Lock vertical side (above vs below) on Frame 0 of each (anchor, panelMode) using the
        // target panel's full estimated height so animateContentSize growth or async dictionary
        // results never flip the card mid-animation from above to below.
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
        val anchorX = ((firstRect.left + firstRect.right) * 0.5f).coerceIn(edgePadPx + 18f, screenWPx - edgePadPx - 18f)
        val anchorY = if (placeAbove) firstRect.top else lastRect.bottom

        val pRaw = emergeAnim.value
        val p = pRaw.coerceIn(0f, 1f)
        val pearlWidthPx = with(density) { 26.dp.toPx() }
        val pearlHeightPx = with(density) { 12.dp.toPx() }

        val targetLeftPx = (anchorX - targetWidthPx * 0.5f)
            .coerceIn(edgePadPx, (screenWPx - targetWidthPx - edgePadPx).coerceAtLeast(edgePadPx))
        val targetTopPx = if (placeAbove) {
            (anchorY - liftGapPx - activeHeightPx).coerceIn(safeTopPx, (screenHPx - activeHeightPx - safeBottomPx).coerceAtLeast(safeTopPx))
        } else {
            (anchorY + liftGapPx).coerceIn(safeTopPx, (screenHPx - activeHeightPx - safeBottomPx).coerceAtLeast(safeTopPx))
        }

        // Smooth glide when an already-open CompactBar switches to a taller expanded mode near the
        // top edge and flips from above -> below on Frame 0 (zero 1-frame snap teleport).
        val flipOffsetYAnim = remember { Animatable(0f) }
        var flipSyncedPlaceAbove by remember { mutableStateOf(placeAbove) }
        val lastRenderedTopPxRef = remember { floatArrayOf(Float.NaN) }
        val pendingFlipDelta = if (
            flipSyncedPlaceAbove != placeAbove &&
            p > 0.5f &&
            !isDraggingHandle &&
            !lastRenderedTopPxRef[0].isNaN()
        ) {
            lastRenderedTopPxRef[0] - targetTopPx
        } else {
            0f
        }
        LaunchedEffect(placeAbove) {
            if (flipSyncedPlaceAbove != placeAbove) {
                val delta = if (p > 0.5f && !isDraggingHandle && !lastRenderedTopPxRef[0].isNaN()) {
                    lastRenderedTopPxRef[0] - targetTopPx
                } else {
                    0f
                }
                flipSyncedPlaceAbove = placeAbove
                if (kotlin.math.abs(delta) > 1f) {
                    flipOffsetYAnim.snapTo(delta)
                    flipOffsetYAnim.animateTo(
                        targetValue = 0f,
                        animationSpec = if (powerSave) {
                            tween(durationMillis = 110, easing = FastOutSlowInEasing)
                        } else {
                            spring(dampingRatio = 0.84f, stiffness = 460f, visibilityThreshold = 0.5f)
                        },
                    )
                } else {
                    flipOffsetYAnim.snapTo(0f)
                }
            }
        }
        val activeFlipOffsetY = if (flipSyncedPlaceAbove == placeAbove) flipOffsetYAnim.value else pendingFlipDelta

        // Full-screen gesture layer: routes start/end teardrop handle grabs straight to onDragSelectionHandle
        // (never blocking handles behind a blind clickable catcher) and dismisses cleanly on outside tap.
        if (!isDismissing) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(density.density) {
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
                            // Not grabbing a handle: wait for a clean tap outside toolbar to dismiss selection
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
                    },
            )
        }

        // Shared Vitro metaball glassEffectContainer(spacing = 24.dp) creates real optical liquid neck
        // between selection edge pearl and rising toolbar during separation & retraction.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (!powerSave && backdrop != null) {
                        Modifier.glassEffectContainer(spacing = 24.dp)
                    } else {
                        Modifier
                    },
                ),
        ) {
            // [A] Selection-edge anchor glass droplet pearl (merges optically via 24dp glassEffectContainer,
            // pinches off cleanly past p=0.68 and leaves directional caret pointing at selection midpoint)
            val pearlAlpha = when {
                isDraggingHandle -> 0.92f
                p <= 0.12f -> (p / 0.12f).coerceIn(0f, 1f)
                p < 0.72f -> (1f - (p - 0.35f) / 0.37f).coerceIn(0f, 1f)
                else -> 0f
            }
            if (pearlAlpha > 0.01f) {
                val pearlW = with(density) {
                    (pearlWidthPx * (1f - 0.35f * p)).coerceAtLeast(12.dp.toPx()).toDp()
                }
                val pearlH = with(density) {
                    (pearlHeightPx * (1f - 0.25f * p)).coerceAtLeast(8.dp.toPx()).toDp()
                }
                val pearlLeftPx = anchorX - with(density) { pearlW.toPx() } * 0.5f
                val pearlTopPx = if (placeAbove) {
                    anchorY - with(density) { pearlH.toPx() } - 2f
                } else {
                    anchorY + 2f
                }
                Box(
                    modifier = Modifier
                        .offset { IntOffset(pearlLeftPx.roundToInt(), pearlTopPx.roundToInt()) }
                        .size(width = pearlW, height = pearlH)
                        .graphicsLayer { alpha = pearlAlpha }
                        .ios27GlassSurface(
                            shape = CircleShape,
                            palette = palette,
                            style = style,
                            variant = Ios27GlassVariant.ReaderControl,
                            backdrop = backdrop,
                            tintOverride = sheetBaseTint,
                            isInteractive = false,
                            showContrastBorder = false,
                            darkPaperOverride = glass.dark,
                            showFingerHighlight = false,
                        ),
                )
            }

            // [B] Rising & expanding liquid-glass toolbar surface (unclamped pRaw preserves Q-elastic spring overshoot)
            val contentRevealAlpha = ((p - 0.28f) / 0.42f).coerceIn(0f, 1f)
            val cardScaleX = (0.36f + 0.64f * pRaw).coerceIn(0.28f, 1.12f)
            val cardScaleY = (0.40f + 0.60f * pRaw).coerceIn(0.32f, 1.12f)
            val startCenterX = anchorX
            val startCenterY = if (placeAbove) anchorY - pearlHeightPx * 0.5f else anchorY + pearlHeightPx * 0.5f
            val endCenterX = targetLeftPx + targetWidthPx * 0.5f
            val endCenterY = targetTopPx + activeHeightPx * 0.5f
            val curLeftPx = (startCenterX + (endCenterX - startCenterX) * pRaw) - targetWidthPx * 0.5f
            val curTopPx = ((startCenterY + (endCenterY - startCenterY) * pRaw) - activeHeightPx * 0.5f) + activeFlipOffsetY
            SideEffect {
                lastRenderedTopPxRef[0] = curTopPx
            }
            val cardCornerDp = if (panelMode == SelectionPanelMode.CompactBar) 23.dp else 24.dp
            val cardShape = RoundedCornerShape(cardCornerDp)
            val caretOffsetX = (anchorX - targetLeftPx).coerceIn(
                with(density) { 26.dp.toPx() },
                (targetWidthPx - with(density) { 26.dp.toPx() }).coerceAtLeast(with(density) { 26.dp.toPx() }),
            )

            Box(
                modifier = Modifier
                    .offset { IntOffset(curLeftPx.roundToInt(), curTopPx.roundToInt()) }
                    .width(targetWidthDp)
                    .onSizeChanged { sz ->
                        if (sz.height > 0 && sz.height != measuredCardHeightPx) {
                            measuredCardHeightPx = sz.height
                        }
                    }
                    .graphicsLayer {
                        scaleX = cardScaleX
                        scaleY = cardScaleY
                        alpha = (p * 3.5f).coerceIn(0f, 1f)
                    },
            ) {
                // Subtle directional caret pointing cleanly to the selection midpoint once separated
                val caretAlpha = ((p - 0.58f) / 0.32f).coerceIn(0f, 1f)
                if (caretAlpha > 0.02f) {
                    Canvas(
                        modifier = Modifier
                            .align(if (placeAbove) Alignment.BottomStart else Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    x = (caretOffsetX - 7.dp.toPx()).roundToInt(),
                                    y = if (placeAbove) 5.dp.toPx().roundToInt() else (-5.dp.toPx()).roundToInt(),
                                )
                            }
                            .size(width = 14.dp, height = 7.dp)
                            .graphicsLayer { alpha = caretAlpha * 0.92f },
                    ) {
                        caretPath.rewind()
                        if (placeAbove) {
                            caretPath.moveTo(0f, 0f)
                            caretPath.lineTo(size.width, 0f)
                            caretPath.lineTo(size.width * 0.5f, size.height)
                            caretPath.close()
                        } else {
                            caretPath.moveTo(0f, size.height)
                            caretPath.lineTo(size.width, size.height)
                            caretPath.lineTo(size.width * 0.5f, 0f)
                            caretPath.close()
                        }
                        drawPath(path = caretPath, color = selectionCaretColor)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateContentSize(
                            animationSpec = if (powerSave) {
                                tween(110)
                            } else {
                                spring(dampingRatio = 0.80f, stiffness = 420f)
                            },
                        )
                        .ios27GlassSurface(
                            shape = cardShape,
                            palette = palette,
                            style = style,
                            variant = Ios27GlassVariant.ReaderSheet,
                            backdrop = backdrop,
                            tintOverride = sheetBaseTint,
                            isInteractive = false,
                            showContrastBorder = false,
                            darkPaperOverride = glass.dark,
                            disableAcrossBlur = p < 0.96f,
                            showFingerHighlight = false,
                        )
                        .drawWithContent {
                            drawContent()
                            val postVeil = selectionOpacityMix.postVitroVeilAlpha
                            if (postVeil > 0.003f) {
                                val r = cardCornerDp.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
                                drawRoundRect(
                                    color = sheetBaseColor.copy(alpha = postVeil),
                                    cornerRadius = CornerRadius(r, r),
                                )
                            }
                        }
                        .clip(cardShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {},
                ) {
                    CompositionLocalProvider(
                        LocalVitroBackdrop provides null,
                        LocalKyantBackdrop provides null,
                        LocalGlassDarkTheme provides glass.dark,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer { alpha = contentRevealAlpha },
                        ) {
                            AnimatedContent(
                                targetState = panelMode,
                                transitionSpec = {
                                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.96f, animationSpec = tween(170)))
                                        .togetherWith(fadeOut(tween(110)) + scaleOut(targetScale = 0.97f, animationSpec = tween(110)))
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
                                            onOpenNote = { panelMode = SelectionPanelMode.NoteEditor },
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
            }
        }
    }
}
