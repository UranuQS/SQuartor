package com.squartor.reader.ui.reader

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.data.AudiobookPlaybackState
import com.squartor.reader.data.ChapterTextProvider
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.screens.TabularNumStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class AudiobookPlayerTray {
    None,
    Speed,
    Timer,
    Voice,
}

@Composable
internal fun AudiobookControlsAndTraysSection(
    state: AudiobookPlaybackState,
    palette: AppPalette,
    colors: AudioPlayerThemeColors,
    backdrop: GlassBackdrop?,
    lyricsMode: Boolean,
    activeTray: AudiobookPlayerTray,
    onActiveTrayChange: (AudiobookPlayerTray) -> Unit,
    onToggleLyricsMode: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipSentence: (Int) -> Unit,
    onSkipChapter: (Int) -> Unit,
    onSeekSentence: (Int) -> Unit,
    onSetSpeechRate: (Float) -> Unit,
    onSetSleepTimer: (Int?, Boolean) -> Unit,
    onSelectVoice: (String?) -> Unit,
    onSetFollowHighlight: (Boolean) -> Unit,
) {
    val view = LocalView.current

    // In-place Dark Liquid Glass Popover Tray (Speed / Timer / Voice)
    AnimatedVisibility(
        visible = activeTray != AudiobookPlayerTray.None,
        enter = fadeIn(tween(170, easing = FastOutSlowInEasing)) +
            expandVertically(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
                expandFrom = Alignment.Bottom,
            ) +
            scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
            ),
        exit = fadeOut(tween(130)) +
            shrinkVertically(
                animationSpec = tween(150, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Bottom,
            ) +
            scaleOut(targetScale = 0.95f, animationSpec = tween(130)),
    ) {
        Box(modifier = Modifier.padding(bottom = 14.dp)) {
            when (activeTray) {
                AudiobookPlayerTray.Speed -> SpeedLiquidGlassPopover(
                    currentRate = state.speechRate,
                    palette = palette,
                    colors = colors,
                    backdrop = backdrop,
                    onSelect = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSetSpeechRate(it)
                    },
                )
                AudiobookPlayerTray.Timer -> SleepTimerLiquidGlassPopover(
                    currentMinutes = state.sleepTimerMinutes,
                    atChapterEnd = state.sleepAtChapterEnd,
                    palette = palette,
                    colors = colors,
                    backdrop = backdrop,
                    onSelect = { mins, chEnd ->
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSetSleepTimer(mins, chEnd)
                        onActiveTrayChange(AudiobookPlayerTray.None)
                    },
                )
                AudiobookPlayerTray.Voice -> VoiceLiquidGlassPopover(
                    state = state,
                    palette = palette,
                    colors = colors,
                    backdrop = backdrop,
                    onSelectVoice = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelectVoice(it)
                    },
                    onSetFollowHighlight = onSetFollowHighlight,
                )
                AudiobookPlayerTray.None -> Unit
            }
        }
    }

    // Ultra-thin elastic Apple Music progress bar
    AudiobookElasticProgressBar(
        state = state,
        palette = palette,
        colors = colors,
        backdrop = backdrop,
        onSeekSentence = { idx ->
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onSeekSentence(idx)
        },
    )

    Spacer(modifier = Modifier.height(14.dp))

    // Enlarged luminous frameless transport controls (⏮ ↺ ▶⏸ ↻ ⏭)
    AudiobookFramelessTransportRow(
        state = state,
        colors = colors,
        onTogglePlayPause = {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onTogglePlayPause()
        },
        onSkipSentence = { delta ->
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onSkipSentence(delta)
        },
        onSkipChapter = { delta ->
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            onSkipChapter(delta)
        },
    )

    Spacer(modifier = Modifier.height(18.dp))

    // 4 strict 1:1 square Apple Music bottom tool buttons (1.0× / 词句 / 定时 / 音色)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val speedLabel = formatExactSpeedRate(state.speechRate)
        AudiobookFramelessBottomActionButton(
            icon = Icons.Rounded.Speed,
            label = speedLabel,
            selected = activeTray == AudiobookPlayerTray.Speed,
            colors = colors,
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onActiveTrayChange(
                    if (activeTray == AudiobookPlayerTray.Speed) {
                        AudiobookPlayerTray.None
                    } else {
                        AudiobookPlayerTray.Speed
                    },
                )
            },
        )

        AudiobookFramelessBottomActionButton(
            icon = Icons.AutoMirrored.Rounded.FormatAlignLeft,
            label = "词句",
            selected = lyricsMode,
            colors = colors,
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onToggleLyricsMode()
            },
        )

        val timerLabel = when {
            state.sleepAtChapterEnd -> "本章末"
            state.sleepTimerRemainingSec != null -> formatMmSs(state.sleepTimerRemainingSec)
            else -> "定时"
        }
        AudiobookFramelessBottomActionButton(
            icon = Icons.Rounded.Schedule,
            label = timerLabel,
            selected = activeTray == AudiobookPlayerTray.Timer ||
                state.sleepTimerRemainingSec != null ||
                state.sleepAtChapterEnd,
            colors = colors,
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onActiveTrayChange(
                    if (activeTray == AudiobookPlayerTray.Timer) {
                        AudiobookPlayerTray.None
                    } else {
                        AudiobookPlayerTray.Timer
                    },
                )
            },
        )

        AudiobookFramelessBottomActionButton(
            icon = Icons.Rounded.RecordVoiceOver,
            label = "音色",
            selected = activeTray == AudiobookPlayerTray.Voice,
            colors = colors,
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onActiveTrayChange(
                    if (activeTray == AudiobookPlayerTray.Voice) {
                        AudiobookPlayerTray.None
                    } else {
                        AudiobookPlayerTray.Voice
                    },
                )
            },
        )
    }
}

@Composable
internal fun AudiobookElasticProgressBar(
    state: AudiobookPlaybackState,
    palette: AppPalette,
    colors: AudioPlayerThemeColors,
    backdrop: GlassBackdrop?,
    onSeekSentence: (Int) -> Unit,
) {
    val total = state.sentences.size
    val maxIdx = (total - 1).coerceAtLeast(1)
    var isInteracting by remember { mutableStateOf(false) }
    var dragIdxFloat by remember { mutableFloatStateOf(state.sentenceIndex.toFloat()) }

    LaunchedEffect(state.sentenceIndex, isInteracting) {
        if (!isInteracting) {
            dragIdxFloat = state.sentenceIndex.toFloat()
        }
    }

    val activeIdx = if (isInteracting) {
        dragIdxFloat.roundToInt().coerceIn(0, (total - 1).coerceAtLeast(0))
    } else {
        state.sentenceIndex.coerceIn(0, (total - 1).coerceAtLeast(0))
    }

    val (elapsedSec, remainingSec) = remember(state.sentences, activeIdx, state.speechRate) {
        if (state.sentences.isEmpty()) {
            0 to 0
        } else {
            var before = 0f
            var after = 0f
            for (i in state.sentences.indices) {
                val dur = ChapterTextProvider.estimateSentenceDurationSec(state.sentences[i].text, state.speechRate)
                if (i < activeIdx) before += dur else after += dur
            }
            before.roundToInt() to after.roundToInt()
        }
    }

    val trackHeight by animateDpAsState(
        targetValue = if (isInteracting) 8.5.dp else 4.dp,
        animationSpec = spring(dampingRatio = 0.64f, stiffness = 460f),
        label = "audioProgressTrackThickness",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // Floating dark Liquid Glass sentence-preview pill while dragging
        AnimatedVisibility(
            visible = isInteracting && state.sentences.isNotEmpty(),
            enter = fadeIn(tween(130)) + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(120)) + shrinkVertically(shrinkTowards = Alignment.Bottom),
        ) {
            val preview = state.sentences.getOrNull(activeIdx)?.text.orEmpty()
            AudiobookLiquidGlassCard(
                palette = palette,
                colors = colors,
                backdrop = backdrop,
                cornerRadius = 16.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = "松手跳转 · 第 ${activeIdx + 1} / $total 句",
                        color = colors.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TabularNumStyle,
                    )
                    Text(
                        text = preview,
                        color = colors.inkPrimary.copy(alpha = 0.92f),
                        fontSize = 12.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val progressFrac = if (total > 1) {
            (dragIdxFloat / maxIdx.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        // Apple Music ultra-thin elastic track (no permanent bulky ball; thickens smoothly on touch/drag)
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(total, maxIdx) {
                    if (total <= 1) return@pointerInput
                    detectTapGestures(
                        onPress = {
                            isInteracting = true
                            tryAwaitRelease()
                            isInteracting = false
                        },
                        onTap = { offset ->
                            val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val target = (frac * maxIdx).roundToInt().coerceIn(0, total - 1)
                            dragIdxFloat = target.toFloat()
                            onSeekSentence(target)
                        },
                    )
                }
                .pointerInput(total, maxIdx) {
                    if (total <= 1) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { startOffset ->
                            isInteracting = true
                            val frac = (startOffset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            dragIdxFloat = frac * maxIdx
                        },
                        onDragEnd = {
                            val target = dragIdxFloat.roundToInt().coerceIn(0, total - 1)
                            isInteracting = false
                            onSeekSentence(target)
                        },
                        onDragCancel = {
                            isInteracting = false
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            dragIdxFloat = frac * maxIdx
                        },
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(colors.trackInactive),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progressFrac.coerceIn(0.004f, 1f))
                        .clip(CircleShape)
                        .background(colors.trackActive),
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatMmSs(elapsedSec),
                color = colors.inkSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                style = TabularNumStyle,
            )
            Text(
                text = if (total > 0) "${activeIdx + 1} / $total 句" else "—",
                color = colors.inkMuted,
                fontSize = 11.sp,
                style = TabularNumStyle,
            )
            Text(
                text = "-${formatMmSs(remainingSec)}",
                color = colors.inkSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                style = TabularNumStyle,
            )
        }
    }
}

@Composable
internal fun AudiobookFramelessTransportRow(
    state: AudiobookPlaybackState,
    colors: AudioPlayerThemeColors,
    onTogglePlayPause: () -> Unit,
    onSkipSentence: (Int) -> Unit,
    onSkipChapter: (Int) -> Unit,
) {
    val canPrevCh = state.chapterIndex > 0
    val canNextCh = state.chapterIndex + 1 < state.chapterCount

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        FramelessTransportGlyph(
            icon = Icons.Rounded.SkipPrevious,
            contentDescription = "上一章",
            enabled = canPrevCh,
            iconSize = 34.dp,
            colors = colors,
            onClick = { onSkipChapter(-1) },
        )

        FramelessTransportGlyph(
            icon = Icons.Rounded.Replay10,
            contentDescription = "上一句",
            enabled = state.active,
            iconSize = 36.dp,
            colors = colors,
            onClick = { onSkipSentence(-1) },
        )

        // Enlarged primary luminous frameless Play/Pause glyph (56dp icon in 76dp touch target)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .glassPressable(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    tier = GlassPressTier.Orb,
                    haptic = HapticFeedbackType.TextHandleMove,
                    isDarkSurface = true,
                    contentDescription = if (state.isPlaying) "暂停听书" else "继续听书",
                ),
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(
                    color = colors.inkPrimary,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(34.dp),
                )
            } else {
                Icon(
                    imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = colors.inkPrimary,
                    modifier = Modifier.size(56.dp),
                )
            }
        }

        FramelessTransportGlyph(
            icon = Icons.Rounded.Forward10,
            contentDescription = "下一句",
            enabled = state.active,
            iconSize = 36.dp,
            colors = colors,
            onClick = { onSkipSentence(+1) },
        )

        FramelessTransportGlyph(
            icon = Icons.Rounded.SkipNext,
            contentDescription = "下一章",
            enabled = canNextCh,
            iconSize = 34.dp,
            colors = colors,
            onClick = { onSkipChapter(+1) },
        )
    }
}

@Composable
private fun FramelessTransportGlyph(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    iconSize: Dp,
    colors: AudioPlayerThemeColors,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .glassPressable(
                onClick = onClick,
                shape = CircleShape,
                tier = GlassPressTier.Orb,
                enabled = enabled,
                isDarkSurface = true,
                contentDescription = contentDescription,
            ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.inkPrimary.copy(alpha = if (enabled) 0.92f else 0.30f),
            modifier = Modifier.size(iconSize),
        )
    }
}

@Composable
internal fun AudiobookFramelessBottomActionButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    colors: AudioPlayerThemeColors,
    onClick: () -> Unit,
) {
    val squareShape = RoundedCornerShape(14.dp)
    val boxBg by animateColorAsState(
        targetValue = if (selected) colors.activeSquareBg else Color.Transparent,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "audioBottomSquareBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (selected) colors.activeSquareIconTint else colors.inkPrimary.copy(alpha = 0.72f),
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "audioBottomSquareTint",
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Strict 1:1 52×52.dp rounded square (Apple Music solid pure-white active box + deep ambient
        // inverted icon; purely frameless floating transparent icon when unselected)
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(52.dp)
                .clip(squareShape)
                .background(boxBg)
                .glassPressable(
                    onClick = onClick,
                    shape = squareShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = !selected,
                    contentDescription = label,
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(25.dp),
            )
        }
        Text(
            text = label,
            color = if (selected) colors.inkPrimary else colors.inkSecondary,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            style = TabularNumStyle.copy(platformStyle = PlatformTextStyle(includeFontPadding = false)),
            maxLines = 1,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                )
                .padding(horizontal = 4.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun AudiobookLiquidGlassCard(
    palette: AppPalette,
    colors: AudioPlayerThemeColors,
    backdrop: GlassBackdrop?,
    cornerRadius: Dp = 22.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val style = LocalReadingStyle.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val cardShape = RoundedCornerShape(cornerRadius)
    // Always translucent dark glass optical rim over the immersive dark fluid backdrop
    val rimBrush = remember {
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = 0.30f),
            0.45f to Color.White.copy(alpha = 0.08f),
            1f to Color.White.copy(alpha = 0.14f),
        )
    }

    Box(
        modifier = modifier
            .ios27GlassSurface(
                shape = cardShape,
                palette = palette,
                style = style,
                variant = Ios27GlassVariant.ReaderSheet,
                backdrop = backdrop,
                tintOverride = colors.popoverTint,
                isInteractive = false,
                showContrastBorder = false,
                darkPaperOverride = true,
                showFingerHighlight = false,
            )
            .drawWithContent {
                drawContent()
                if (surfaceMaterial.usesRealtimeBackdrop && !powerSave && size.width > 2f && size.height > 2f) {
                    val strokePx = 0.75.dp.toPx()
                    val half = strokePx * 0.5f
                    val r = cornerRadius.toPx().coerceAtMost(minOf(size.width, size.height) * 0.5f)
                    drawRoundRect(
                        brush = rimBrush,
                        topLeft = Offset(half, half),
                        size = Size((size.width - strokePx).coerceAtLeast(1f), (size.height - strokePx).coerceAtLeast(1f)),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = strokePx),
                    )
                }
            },
    ) {
        content()
    }
}

@Composable
private fun SpeedLiquidGlassPopover(
    currentRate: Float,
    palette: AppPalette,
    colors: AudioPlayerThemeColors,
    backdrop: GlassBackdrop?,
    onSelect: (Float) -> Unit,
) {
    val presets = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    AudiobookLiquidGlassCard(
        palette = palette,
        colors = colors,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "朗读倍速",
                color = colors.inkSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(presets) { rate ->
                    val selected = abs(currentRate - rate) < 0.05f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) colors.activeChipBg else colors.inactiveChipBg)
                            .clickable { onSelect(rate) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = formatExactSpeedRate(rate),
                            color = if (selected) colors.activeSquareIconTint else colors.inkPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            style = TabularNumStyle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SleepTimerLiquidGlassPopover(
    currentMinutes: Int?,
    atChapterEnd: Boolean,
    palette: AppPalette,
    colors: AudioPlayerThemeColors,
    backdrop: GlassBackdrop?,
    onSelect: (Int?, Boolean) -> Unit,
) {
    val options: List<Triple<String, Int?, Boolean>> = listOf(
        Triple("关闭", null, false),
        Triple("15 分钟", 15, false),
        Triple("30 分钟", 30, false),
        Triple("60 分钟", 60, false),
        Triple("本章结束", null, true),
    )
    AudiobookLiquidGlassCard(
        palette = palette,
        colors = colors,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "定时停止",
                color = colors.inkSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(options) { (label, mins, chEnd) ->
                    val selected = (chEnd && atChapterEnd) || (!chEnd && !atChapterEnd && currentMinutes == mins)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) colors.activeChipBg else colors.inactiveChipBg)
                            .clickable { onSelect(mins, chEnd) }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (selected) colors.activeSquareIconTint else colors.inkPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceLiquidGlassPopover(
    state: AudiobookPlaybackState,
    palette: AppPalette,
    colors: AudioPlayerThemeColors,
    backdrop: GlassBackdrop?,
    onSelectVoice: (String?) -> Unit,
    onSetFollowHighlight: (Boolean) -> Unit,
) {
    AudiobookLiquidGlassCard(
        palette = palette,
        colors = colors,
        backdrop = backdrop,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "音色与跟读（更多引擎见 设置 → 听书与语音）",
                color = colors.inkSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "跟读高亮并自动翻页",
                    color = colors.inkPrimary.copy(alpha = 0.92f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Switch(
                    checked = state.followHighlight,
                    onCheckedChange = onSetFollowHighlight,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.activeSquareIconTint,
                        checkedTrackColor = colors.activeChipBg,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.80f),
                        uncheckedTrackColor = Color.White.copy(alpha = 0.22f),
                    ),
                )
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 152.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item(key = "__default__") {
                    VoiceRowItem(
                        label = "跟随系统默认音色",
                        selected = state.selectedVoiceName == null,
                        colors = colors,
                        onClick = { onSelectVoice(null) },
                    )
                }
                items(state.availableVoices, key = { it.name }) { voice ->
                    VoiceRowItem(
                        label = voice.displayName,
                        selected = state.selectedVoiceName == voice.name,
                        colors = colors,
                        onClick = { onSelectVoice(voice.name) },
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceRowItem(
    label: String,
    selected: Boolean,
    colors: AudioPlayerThemeColors,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.accentPillBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        Text(
            text = label,
            color = if (selected) colors.inkPrimary else colors.inkSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private fun formatMmSs(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val m = safe / 60
    val s = safe % 60
    return String.format(Locale.US, "%02d:%02d", m, s)
}

private fun formatExactSpeedRate(rate: Float): String {
    val hundredths = (rate * 100f).roundToInt()
    return when {
        hundredths % 100 == 0 -> "${hundredths / 100}.0×"
        hundredths % 10 == 0 -> "${hundredths / 100}.${(hundredths % 100) / 10}×"
        else -> String.format(Locale.US, "%.2f×", rate)
    }
}
