package com.squartor.reader.ui.reader

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Build
import android.view.HapticFeedbackConstants
import com.squartor.reader.data.TtsPlaybackState
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.RenderPerfLabState
import com.squartor.reader.ui.glass.findPreBlurredBackdrop
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27GlassSurface
import io.github.itshedimisawi.vitro.GlassBackdrop
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Compact upward-morphing TTS Settings Panel (hosted inside ReaderMorphingSheetHost):
 * speech rate slider with tactile detent ticks at 1.0×/1.5×/2.0×, sleep timer pills,
 * voice selector, follow-highlight switch, and stop button.
 */
@Composable
internal fun ReaderTtsSettingsPanel(
    chapterTitle: String = "",
    ttsState: TtsPlaybackState,
    palette: AppPalette,
    glass: ReaderGlassColors,
    isInteractive: Boolean,
    onTogglePlayPause: () -> Unit = {},
    onSkipSentence: (Int) -> Unit = {},
    onOpenFullScreenPlayer: (() -> Unit)? = null,
    onSetSpeechRate: (Float) -> Unit,
    onSetSleepTimer: (minutes: Int?, atChapterEnd: Boolean) -> Unit,
    onSelectVoice: (String?) -> Unit,
    onSetFollowHighlight: (Boolean) -> Unit,
    onStopTts: () -> Unit,
    onPullDownDelta: ((Float) -> Unit)? = null,
    onPullDownRelease: ((Float) -> Unit)? = null,
    onClose: () -> Unit,
) {
    val view = LocalView.current
    val accent = remember(glass.dark, palette.primarySoft, palette.accentText) {
        if (glass.dark) lerpColor(palette.primarySoft, Color.White, 0.22f) else palette.accentText
    }
    var lastDetentKey by remember { mutableStateOf("") }
    val latestOnPullDownDelta by rememberUpdatedState(onPullDownDelta)
    val latestOnPullDownRelease by rememberUpdatedState(onPullDownRelease)
    val totalSentences = ttsState.totalSentences.coerceAtLeast(0)
    val currentSentenceNumber = if (totalSentences > 0) (ttsState.sentenceIndex + 1).coerceIn(1, totalSentences) else 0
    val headerSubtitle = remember(chapterTitle, currentSentenceNumber, totalSentences) {
        buildString {
            if (chapterTitle.isNotBlank()) append(chapterTitle)
            if (totalSentences > 0) {
                if (isNotEmpty()) append(" · ")
                append("$currentSentenceNumber/$totalSentences 句")
            }
        }
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(11.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        // Pull-down grabber + Header (pull down anywhere here to elastically dismiss back into bottom strip)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(isInteractive) {
                    if (!isInteractive) return@pointerInput
                    var tracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = {
                            tracker = VelocityTracker()
                        },
                        onVerticalDrag = { change, dragAmount ->
                            tracker.addPosition(change.uptimeMillis, change.position)
                            latestOnPullDownDelta?.invoke(dragAmount)
                        },
                        onDragEnd = {
                            val vy = tracker.calculateVelocity().y
                            latestOnPullDownRelease?.invoke(vy)
                        },
                        onDragCancel = {
                            latestOnPullDownRelease?.invoke(0f)
                        },
                    )
                },
        ) {
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(glass.muted.copy(alpha = if (glass.dark) 0.42f else 0.30f)),
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "听书",
                        color = glass.text,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    if (headerSubtitle.isNotEmpty()) {
                        Text(
                            text = headerSubtitle,
                            color = glass.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
                if (onOpenFullScreenPlayer != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(glass.pill)
                            .glassPressable(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onOpenFullScreenPlayer()
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.Orb,
                                enabled = isInteractive,
                                haptic = null,
                                isDarkSurface = glass.dark,
                                contentDescription = "展开全屏听书",
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = null,
                            tint = glass.muted,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(glass.pill)
                        .glassPressable(
                            onClick = onClose,
                            shape = CircleShape,
                            tier = GlassPressTier.Orb,
                            enabled = isInteractive,
                            haptic = HapticFeedbackType.TextHandleMove,
                            isDarkSurface = glass.dark,
                            contentDescription = "关闭听书面板",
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
        }

        // Sleek in-Reader Transport Row: [Prev Sentence] [Play / Pause Primary Pill] [Next Sentence]
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 48.dp, height = 40.dp)
                    .clip(CircleShape)
                    .background(glass.pill)
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSkipSentence(-1)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive && totalSentences > 1,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        contentDescription = "上一句",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = null,
                    tint = if (totalSentences > 1) glass.text else glass.muted.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(CircleShape)
                    .background(
                        accent.copy(alpha = if (ttsState.isPlaying) (if (glass.dark) 0.28f else 0.16f) else (if (glass.dark) 0.22f else 0.13f)),
                    )
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onTogglePlayPause()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        contentDescription = if (ttsState.isPlaying) "暂停听书" else "开始听书",
                    ),
            ) {
                Icon(
                    imageVector = if (ttsState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = when {
                        ttsState.isPlaying -> "暂停朗读"
                        ttsState.active && totalSentences > 0 -> "开始朗读"
                        else -> "开始听书"
                    },
                    color = accent,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(width = 48.dp, height = 40.dp)
                    .clip(CircleShape)
                    .background(glass.pill)
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSkipSentence(1)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive && totalSentences > 1,
                        haptic = null,
                        isDarkSurface = glass.dark,
                        contentDescription = "下一句",
                    ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = null,
                    tint = if (totalSentences > 1) glass.text else glass.muted.copy(alpha = 0.45f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Speech Rate Slider (0.5x – 3.0x) with magnetic detent ticks at 1.0x / 1.5x / 2.0x
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "语速",
                    color = glass.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = String.format(Locale.US, "%.2f×", ttsState.speechRate),
                    color = accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            Slider(
                value = ttsState.speechRate.coerceIn(0.5f, 3.0f),
                onValueChange = { raw ->
                    val stepped = (raw * 20f).roundToInt() / 20f
                    val snapped = when {
                        abs(stepped - 1.0f) <= 0.06f -> 1.0f
                        abs(stepped - 1.5f) <= 0.06f -> 1.5f
                        abs(stepped - 2.0f) <= 0.06f -> 2.0f
                        else -> stepped
                    }
                    val detentTag = if (snapped == 1.0f || snapped == 1.5f || snapped == 2.0f) "$snapped" else ""
                    if (detentTag.isNotEmpty() && detentTag != lastDetentKey) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    lastDetentKey = detentTag
                    onSetSpeechRate(snapped)
                },
                valueRange = 0.5f..3.0f,
                enabled = isInteractive,
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = glass.pill,
                ),
                modifier = Modifier.fillMaxWidth().height(28.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                listOf(0.8f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { preset ->
                    val selected = abs(ttsState.speechRate - preset) < 0.04f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) accent.copy(alpha = if (glass.dark) 0.24f else 0.14f) else glass.pill)
                            .glassPressable(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSetSpeechRate(preset)
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = null,
                                isDarkSurface = glass.dark,
                            )
                            .padding(vertical = 5.dp),
                    ) {
                        Text(
                            text = if (preset == 1.25f) "1.25×" else String.format(Locale.US, "%.1f×", preset),
                            color = if (selected) accent else glass.muted,
                            fontSize = 11.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }

        // Sleep Timer
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "睡眠定时",
                color = glass.muted,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                val options: List<Triple<String, Int?, Boolean>> = listOf(
                    Triple("关闭", null, false),
                    Triple("15分", 15, false),
                    Triple("30分", 30, false),
                    Triple("60分", 60, false),
                    Triple("本章完", null, true),
                )
                options.forEach { (label, mins, chEnd) ->
                    val active = (ttsState.sleepAtChapterEnd == chEnd) && (ttsState.sleepTimerMinutes == mins)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (active) accent.copy(alpha = if (glass.dark) 0.24f else 0.14f) else glass.pill)
                            .glassPressable(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSetSleepTimer(mins, chEnd)
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = null,
                                isDarkSurface = glass.dark,
                            )
                            .padding(vertical = 6.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (active) accent else glass.muted,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Voice Selection (horizontal borderless pill row)
        if (ttsState.availableVoices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "朗读音色",
                    color = glass.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    val isDefault = ttsState.selectedVoiceName == null
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isDefault) accent.copy(alpha = if (glass.dark) 0.24f else 0.14f) else glass.pill)
                            .glassPressable(
                                onClick = { onSelectVoice(null) },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                enabled = isInteractive,
                                haptic = HapticFeedbackType.TextHandleMove,
                                isDarkSurface = glass.dark,
                            )
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = "系统默认",
                            color = if (isDefault) accent else glass.text,
                            fontSize = 11.5.sp,
                            fontWeight = if (isDefault) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                    ttsState.availableVoices.take(8).forEach { voice ->
                        val active = ttsState.selectedVoiceName == voice.name
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) accent.copy(alpha = if (glass.dark) 0.24f else 0.14f) else glass.pill)
                                .glassPressable(
                                    onClick = { onSelectVoice(voice.name) },
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    enabled = isInteractive,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    isDarkSurface = glass.dark,
                                )
                                .padding(horizontal = 11.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = voice.displayName,
                                color = if (active) accent else glass.text,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // Follow-Highlight Switch + Stop TTS
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(glass.pill)
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onSetFollowHighlight(!ttsState.followHighlight)
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive,
                        haptic = null,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "跟读高亮",
                    color = glass.text,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(width = 32.dp, height = 18.dp)
                        .clip(CircleShape)
                        .background(
                            if (ttsState.followHighlight) accent else glass.subtle.copy(alpha = 0.35f),
                        )
                        .padding(2.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(if (ttsState.followHighlight) Alignment.CenterEnd else Alignment.CenterStart)
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFFE5484D).copy(alpha = if (glass.dark) 0.22f else 0.13f))
                    .glassPressable(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onStopTts()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = isInteractive,
                        haptic = null,
                        isDarkSurface = glass.dark,
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = "停止听书",
                    color = Color(0xFFE5484D),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * Minimalist 88×28dp breathing liquid-glass soundwave capsule displayed at bottom-center
 * when TTS is actively playing and reader HUD chrome is hidden.
 * Tap: toggle play/pause; Long-press: wake HUD chrome.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ReaderTtsMiniFloatingCapsule(
    ttsState: TtsPlaybackState,
    palette: AppPalette,
    style: ReadingStyle,
    isPaperDark: Boolean,
    backdrop: GlassBackdrop?,
    onTogglePlayPause: () -> Unit,
    onStopTts: () -> Unit,
    onRestoreHud: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val accent = remember(isPaperDark, palette.primarySoft, palette.accentText) {
        if (isPaperDark) lerpColor(palette.primarySoft, Color.White, 0.24f) else palette.accentText
    }
    val wavePhase = if (ttsState.isPlaying) {
        val t = rememberInfiniteTransition(label = "ttsMiniWave")
        val p by t.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(durationMillis = 1200, easing = LinearEasing), RepeatMode.Restart),
            label = "ttsWavePhase",
        )
        p
    } else {
        0f
    }
    val capsuleWidth by animateDpAsState(
        targetValue = if (ttsState.isPlaying) 88.dp else 112.dp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "ttsMiniCapsuleWidth",
    )
    val inkColor = if (isPaperDark) Color.White.copy(alpha = 0.88f) else Color(0xFF1F1E24)
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val powerSave = LocalPowerSaveMode.current
    val preBlurredBackdrops = LocalPreBlurredVitroBackdrops.current
    val miniGlassTint = rememberReaderDockGlassTint(isLight = !isPaperDark, blurLevel = style.glassBlurLevel)
    val useAgslLiquidMini = backdrop != null &&
        surfaceMaterial == SurfaceMaterialMode.liquidGlass &&
        RenderPerfLabState.singlePassAgslGlass &&
        !powerSave &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        findPreBlurredBackdrop(backdrop, preBlurredBackdrops) != null
    val useLiveVitroMini = backdrop != null && surfaceMaterial.usesOpticalRefraction && !powerSave && !useAgslLiquidMini

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(width = capsuleWidth, height = 28.dp)
            .ios27GlassSurface(
                shape = CircleShape,
                palette = palette,
                style = style,
                variant = READER_HUD_GLASS_VARIANT,
                backdrop = backdrop,
                tintOverride = miniGlassTint,
                isInteractive = useLiveVitroMini,
                showContrastBorder = false,
                darkPaperOverride = isPaperDark,
                shadowScale = if (useLiveVitroMini || useAgslLiquidMini) 1f else 0f,
                showFingerHighlight = false,
            )
            .readerDockOpticalSpecularRim(
                isLight = !isPaperDark,
                enabled = !useLiveVitroMini && !useAgslLiquidMini && surfaceMaterial.usesRealtimeBackdrop && !powerSave,
            )
            .clip(CircleShape)
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onTogglePlayPause()
                },
                onLongClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    onRestoreHud()
                },
            )
            .padding(horizontal = 10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Canvas(modifier = Modifier.size(width = 24.dp, height = 13.dp)) {
                val barCount = 5
                val barW = 2.1.dp.toPx()
                val gap = (size.width - barCount * barW) / (barCount - 1).coerceAtLeast(1)
                for (i in 0 until barCount) {
                    val frac = if (ttsState.isPlaying) {
                        val s = sin(wavePhase + i * 0.95f) * 0.5f + 0.5f
                        (0.28f + 0.72f * s).coerceIn(0.24f, 1f)
                    } else {
                        0.32f
                    }
                    val bh = size.height * frac
                    val x = i * (barW + gap)
                    val top = (size.height - bh) * 0.5f
                    drawRoundRect(
                        color = accent,
                        topLeft = Offset(x, top),
                        size = androidx.compose.ui.geometry.Size(barW, bh),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(barW * 0.5f, barW * 0.5f),
                    )
                }
            }
            Text(
                text = if (ttsState.isPlaying) String.format(Locale.US, "%.1f×", ttsState.speechRate) else "已停",
                color = inkColor,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                style = TextStyle(
                    fontFeatureSettings = "tnum",
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                ),
            )
            if (!ttsState.isPlaying) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPaperDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                        )
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onStopTts()
                        },
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "停止听书",
                        tint = inkColor.copy(alpha = 0.85f),
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
    }
}

