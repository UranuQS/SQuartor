package com.squartor.reader.ui.screens

import android.graphics.Color as AndroidColor
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.squartor.reader.AmbientSubpageBackground
import com.squartor.reader.data.TtsEngineKind
import com.squartor.reader.data.TtsEngineRegistry
import com.squartor.reader.data.TtsSettings
import com.squartor.reader.data.TtsVoiceOption
import com.squartor.reader.model.AppBrightnessMode
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.AppThemeId
import com.squartor.reader.model.AppearanceOverride
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookStorageMode
import com.squartor.reader.model.CloudSyncSettings
import com.squartor.reader.model.ImportedFont
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.StorageStats
import com.squartor.reader.model.ThemeColorSource
import com.squartor.reader.model.buildPaletteFromSeed
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.FusedCapsuleAction
import com.squartor.reader.ui.glass.FusedGlassCapsule
import com.squartor.reader.ui.glass.glassLegibleTextShadow
import com.squartor.reader.ui.glass.ios27FeatheredCenterVeil
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.InWindowVitroModal
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.Ios27PrecisionSlider
import com.squartor.reader.ui.glass.IsolatedAmbientGlassContainer
import com.squartor.reader.ui.glass.LocalKyantBackdrop
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalRootHandlesBottomAmbient
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.StatusBarEdgeVeil
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.ios27ElevatedDockSurface
import com.squartor.reader.ui.glass.ios27GlassSurface
import com.squartor.reader.ui.glass.ios27LiftedInnerPillSurface
import com.squartor.reader.ui.glass.vitroInteractiveCard
import com.squartor.reader.ui.state.AppViewModel
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.LocalGlassDarkTheme
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val SYNC_TIME_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

internal val STORAGE_COLOR_BOOKS = Color(0xFF3E7BFA)
internal val STORAGE_COLOR_COVERS = Color(0xFF7B6EF6)
internal val STORAGE_COLOR_CACHE = Color(0xFFF5A243)
internal val STORAGE_COLOR_META = Color(0xFF28C9B5)

internal fun formatSyncTimestamp(millis: Long?): String {
    if (millis == null || millis <= 0L) return "暂无"
    return runCatching {
        Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
            .format(SYNC_TIME_FORMATTER)
    }.getOrDefault("暂无")
}

/**
 * 「存储空间」子页：
 * - 4 色无边框分段条 + 精确 4 分类字节统计；
 * - 默认导入存储方式（引用原文件 / 托管副本）；
 * - 「安全清理缓存」与「释放冗余原书副本」+ 独立 `storageFeedbackMessage` 反馈胶囊；
 * - Top 10 体积最大书籍列表。
 */
@Composable
internal fun StorageSubPage(
    style: ReadingStyle,
    storageStats: StorageStats,
    books: List<BookEntry>,
    palette: AppPalette,
    storageFeedbackMessage: String?,
    onDismissStorageFeedback: () -> Unit,
    onSetDefaultStorageMode: (BookStorageMode) -> Unit,
    onClearCache: () -> Unit,
    onReclaimRedundantCopies: () -> Unit,
    onRequestRelinkFolderPicker: () -> Unit,
    onBack: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val relinkInProgress by AppViewModel.relinkInProgressFlow.collectAsState()
    val relinkProgressText by AppViewModel.relinkProgressTextFlow.collectAsState()
    val diskManagedStats by AppViewModel.managedCopyStatsFlow.collectAsState()

    val bookManagedCount = remember(books) {
        books.count { it.storageMode == BookStorageMode.MANAGED_COPY }
    }
    val managedCopyCount = if (diskManagedStats.first > 0) diskManagedStats.first else bookManagedCount
    val managedCopyBytes = when {
        diskManagedStats.second > 0L -> diskManagedStats.second
        storageStats.bookFilesBytes > 0L -> storageStats.bookFilesBytes
        else -> 0L
    }
    val showRelinkCard = managedCopyCount > 0 || storageStats.bookFilesBytes > 0L || relinkInProgress
    val transitionSettled = LocalSettingsSubPageTransitionSettled.current
    val initialManagedCopyEntries = remember(books) {
        books.mapNotNull { book ->
            if (book.storageMode == BookStorageMode.MANAGED_COPY) {
                book to book.fileSizeBytes.coerceAtLeast(0L)
            } else {
                null
            }
        }.sortedByDescending { it.second }
    }
    var managedCopyEntries by remember(books) { mutableStateOf(initialManagedCopyEntries) }
    LaunchedEffect(books, diskManagedStats, transitionSettled) {
        if (!transitionSettled) return@LaunchedEffect
        val scanned = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            books.mapNotNull { book ->
                val diskSize = if (book.bookDir.isNotBlank()) {
                    val f = java.io.File(book.bookDir, book.format.managedFileName())
                    if (f.exists() && f.isFile) f.length().coerceAtLeast(0L) else 0L
                } else {
                    0L
                }
                val effectiveSize = when {
                    diskSize > 0L -> diskSize
                    book.storageMode == BookStorageMode.MANAGED_COPY -> book.fileSizeBytes.coerceAtLeast(0L)
                    else -> 0L
                }
                if (diskSize > 0L || book.storageMode == BookStorageMode.MANAGED_COPY) {
                    book to effectiveSize
                } else {
                    null
                }
            }.sortedByDescending { it.second }
        }
        managedCopyEntries = scanned
    }
    val powerSave = LocalPowerSaveMode.current
    var selectedBucketIndex by remember { mutableStateOf<Int?>(null) }
    var cylinderReplayToken by remember { mutableIntStateOf(0) }

    val storageBuckets = remember(storageStats, managedCopyCount) {
        val raw = listOf(
            StorageCylinderBucket(
                index = 0,
                label = "书籍原文件",
                color = STORAGE_COLOR_BOOKS,
                bytes = storageStats.bookFilesBytes,
                formattedValue = if (managedCopyCount > 0) {
                    "$managedCopyCount 本 · ${StorageStats.formatBytes(storageStats.bookFilesBytes)}"
                } else {
                    StorageStats.formatBytes(storageStats.bookFilesBytes)
                },
            ),
            StorageCylinderBucket(
                index = 1,
                label = "封面与字体",
                color = STORAGE_COLOR_COVERS,
                bytes = storageStats.coversAndFontsBytes,
                formattedValue = StorageStats.formatBytes(storageStats.coversAndFontsBytes),
            ),
            StorageCylinderBucket(
                index = 2,
                label = "临时与渲染缓存",
                color = STORAGE_COLOR_CACHE,
                bytes = storageStats.tempAndRenderCacheBytes,
                formattedValue = StorageStats.formatBytes(storageStats.tempAndRenderCacheBytes),
            ),
            StorageCylinderBucket(
                index = 3,
                label = "应用数据",
                color = STORAGE_COLOR_META,
                bytes = storageStats.metadataBytes,
                formattedValue = StorageStats.formatBytes(storageStats.metadataBytes),
            ),
        )
        // Match HyperOS: largest non-zero category on top (both in the tall cylinder AND right-side legend)
        raw.sortedWith(compareByDescending<StorageCylinderBucket> { it.bytes > 0L }.thenByDescending { it.bytes }.thenBy { it.index })
    }
    val selectedBucket = selectedBucketIndex?.let { idx -> storageBuckets.firstOrNull { it.index == idx } }
    val totalSafeBytes = storageStats.totalBytes.coerceAtLeast(1L)
    val importModeShortLabel = if (style.defaultBookStorageMode == BookStorageMode.LINKED_URI) {
        "引用原文件"
    } else {
        "托管副本"
    }

    SubPageScaffold(
        title = "存储空间",
        palette = palette,
        onBack = onBack,
    ) {
        // Authentic Xiaomi HyperOS Storage Layout:
        // 1. Clean 1-line summary directly beneath the page title (no boxy outer container)
        // 2. Tall slender left 3D cylinder (~1:2.9) aligned 1:1 alongside the right vertical category list
        val activePct = if (selectedBucket != null && storageStats.totalBytes > 0L) {
            ((selectedBucket.bytes.toDouble() / totalSafeBytes.toDouble()) * 100.0)
                .roundToInt()
                .coerceIn(0, 100)
        } else {
            null
        }
        val summaryLine = if (selectedBucket != null && activePct != null) {
            "${selectedBucket.label} ${StorageStats.formatBytes(selectedBucket.bytes)}  |  占比 $activePct%  |  再次点击取消"
        } else {
            "已使用 ${StorageStats.formatBytes(storageStats.totalBytes)}  |  共 ${books.size} 本藏书  |  $importModeShortLabel"
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        ) {
            Text(
                text = summaryLine,
                color = selectedBucket?.color ?: palette.muted,
                fontSize = 13.5.sp,
                fontWeight = if (selectedBucket != null) FontWeight.Medium else FontWeight.Normal,
                style = TabularNumStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 18.dp),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HyperOs3DStorageCylinder(
                    buckets = storageBuckets,
                    selectedBucketIndex = selectedBucketIndex,
                    replayToken = cylinderReplayToken,
                    palette = palette,
                    powerSave = powerSave,
                    onSelectBucket = { idx ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedBucketIndex = if (selectedBucketIndex == idx) null else idx
                    },
                    onReplay = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedBucketIndex = null
                        cylinderReplayToken += 1
                    },
                    modifier = Modifier
                        .width(124.dp)
                        .height(312.dp),
                )

                Spacer(modifier = Modifier.width(22.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    storageBuckets.forEach { bucket ->
                        val isSelected = selectedBucketIndex == bucket.index
                        val isDimmed = selectedBucketIndex != null && !isSelected
                        val pct = if (storageStats.totalBytes > 0L && bucket.bytes > 0L) {
                            ((bucket.bytes.toDouble() / totalSafeBytes.toDouble()) * 100.0)
                                .roundToInt()
                                .coerceIn(0, 100)
                        } else {
                            null
                        }
                        HyperOsStorageLegendItem(
                            dotColor = bucket.color,
                            label = bucket.label,
                            value = bucket.formattedValue,
                            percentLabel = pct?.let { "$it%" },
                            selected = isSelected,
                            dimmed = isDimmed,
                            palette = palette,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedBucketIndex = if (isSelected) null else bucket.index
                            },
                        )
                    }
                }
            }
        }

        // Card 2: Unified Storage Management (Import Mode + Relink + Safe Clean + Reclaim)
        val topRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
        val bottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }
        val modeOptions = remember {
            listOf(
                BookStorageMode.LINKED_URI to "引用原文件",
                BookStorageMode.MANAGED_COPY to "托管副本",
            )
        }
        IosSettingsSection(
            header = "存储管理",
            palette = palette,
        ) {
            SettingsPickerRow(
                title = "默认导入方式",
                options = modeOptions,
                selected = style.defaultBookStorageMode,
                palette = palette,
                rowShape = topRowShape,
                onSelect = onSetDefaultStorageMode,
            )
            if (showRelinkCard) {
                SettingsRowDivider(palette)
                SettingsActionRow(
                    title = "释放应用内书籍",
                    subtitle = if (relinkInProgress) relinkProgressText ?: "正在处理…" else null,
                    value = if (relinkInProgress) "处理中…" else "$managedCopyCount 本 · ${StorageStats.formatBytes(managedCopyBytes)}",
                    palette = palette,
                    accentTitle = !relinkInProgress,
                    enabled = !relinkInProgress,
                    onClick = { AppViewModel.requestAutoReleaseManagedBooksGlobal() },
                )
            }
            SettingsRowDivider(palette)
            SettingsActionRow(
                title = "清理缓存",
                value = StorageStats.formatBytes(storageStats.tempAndRenderCacheBytes),
                palette = palette,
                rowShape = bottomRowShape,
                onClick = onClearCache,
            )
        }

        if (managedCopyEntries.isNotEmpty()) {
            IosSettingsSection(
                header = "应用内书籍（${managedCopyEntries.size} 本）",
                palette = palette,
            ) {
                val visibleEntries = managedCopyEntries.take(8)
                visibleEntries.forEachIndexed { index, (book, bytes) ->
                    if (index > 0) SettingsRowDivider(palette)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = book.title.ifBlank { "未命名书籍" },
                                color = palette.text,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = book.format.name.uppercase(),
                                color = palette.muted,
                                fontSize = 11.5.sp,
                            )
                        }
                        Text(
                            text = StorageStats.formatBytes(bytes),
                            color = palette.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                if (managedCopyEntries.size > visibleEntries.size) {
                    SettingsRowDivider(palette)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "以及其余 ${managedCopyEntries.size - visibleEntries.size} 本",
                            color = palette.muted,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = !storageFeedbackMessage.isNullOrBlank(),
            enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
            exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
        ) {
            SyncFeedbackStatusPill(
                message = storageFeedbackMessage.orEmpty(),
                palette = rememberSettingsAccentPalette(palette),
                onDismiss = onDismissStorageFeedback,
            )
        }
    }
}

@Composable
internal fun StorageSegmentedBar(
    storageStats: StorageStats,
    palette: AppPalette,
    height: Dp,
    monochrome: Boolean = false,
) {
    val total = storageStats.totalBytes.coerceAtLeast(1L).toFloat()
    val rawSegments = listOf(
        STORAGE_COLOR_BOOKS to storageStats.bookFilesBytes,
        STORAGE_COLOR_COVERS to storageStats.coversAndFontsBytes,
        STORAGE_COLOR_CACHE to storageStats.tempAndRenderCacheBytes,
        STORAGE_COLOR_META to storageStats.metadataBytes,
    ).filter { it.second > 0L }

    // 单色分段条：由 Hero 封面主色派生出深→浅四档，不再写死蓝色。
    val heroAccentForBar = SettingsHeroTheme.accent(palette.isLight)
    val monoShades = if (palette.isLight) {
        val soft = lerpColor(heroAccentForBar, Color.White, 0.58f)
        listOf(
            lerpColor(heroAccentForBar, Color.Black, 0.10f),
            lerpColor(heroAccentForBar, Color.White, 0.30f),
            soft,
            soft.copy(alpha = 0.56f),
        )
    } else {
        listOf(
            lerpColor(heroAccentForBar, Color.White, 0.55f),
            heroAccentForBar,
            heroAccentForBar.copy(alpha = 0.44f),
            heroAccentForBar.copy(alpha = 0.24f),
        )
    }

    val trackBg = if (palette.isLight) Color(0xFF141C2E).copy(alpha = 0.08f) else Color.White.copy(alpha = 0.09f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(trackBg),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (rawSegments.isEmpty()) {
            Spacer(modifier = Modifier.fillMaxSize())
        } else {
            rawSegments.forEachIndexed { idx, (multiColor, bytes) ->
                val segColor = if (monochrome) {
                    monoShades[idx.coerceAtMost(monoShades.lastIndex)]
                } else {
                    multiColor
                }
                val weight = (bytes.toFloat() / total).coerceAtLeast(if (monochrome) 0.06f else 0.03f)
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(segColor, CircleShape),
                )
            }
        }
    }
}

@Immutable
internal data class StorageCylinderBucket(
    val index: Int,
    val label: String,
    val color: Color,
    val bytes: Long,
    val formattedValue: String,
)

private data class CylinderPuckHitZone(
    val bucketIndex: Int,
    val topY: Float,
    val bottomY: Float,
)

private data class CylinderLivePuck(
    val bucket: StorageCylinderBucket,
    val curTopY: Float,
    val curBotY: Float,
    val restTopY: Float,
    val restBotY: Float,
    val entryAlpha: Float,
    val landed: Boolean,
)

/**
 * 澎湃 OS 风格 3D 玻璃圆柱存储动效组件（仅展示于「存储空间」子页）：
 * - 半透明玻璃管体 + 底部柔光投影 + 顶口立体椭圆高光；
 * - 4 分类数据层按底部到顶部顺序错峰自由落体进入圆柱，触底带物理压扁与阻尼回弹；
 * - 清理缓存或释放副本导致字节变化时自动触发残余图层重新下落收拢；
 * - 动效完成（1.35s）后退出帧循环，静态零 GPU 帧开销；支持点击任意图层与下方图例双向联动。
 */
@Composable
internal fun HyperOs3DStorageCylinder(
    buckets: List<StorageCylinderBucket>,
    selectedBucketIndex: Int?,
    replayToken: Int,
    palette: AppPalette,
    powerSave: Boolean,
    onSelectBucket: (Int) -> Unit,
    onReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeBuckets = remember(buckets) { buckets.filter { it.bytes > 0L } }
    val bucketSignature = remember(activeBuckets) {
        activeBuckets.joinToString("|") { "${it.index}:${it.bytes}" }
    }
    val transitionSettled = LocalSettingsSubPageTransitionSettled.current
    var animTimeSec by remember { mutableFloatStateOf(if (powerSave) 2.5f else 0f) }
    var hasStartedIntroForToken by remember(replayToken, bucketSignature) { mutableStateOf(powerSave) }

    LaunchedEffect(replayToken, bucketSignature, powerSave, transitionSettled) {
        if (powerSave) {
            hasStartedIntroForToken = true
            animTimeSec = 2.5f
            return@LaunchedEffect
        }
        if (!transitionSettled) {
            // Only hold at 0f BEFORE the open morph settles; when closing (transitionSettled: true -> false),
            // preserve the filled colored blocks so the exiting cylinder snapshot never flashes hollow.
            if (!hasStartedIntroForToken) {
                animTimeSec = 0f
            }
            return@LaunchedEffect
        }
        if (hasStartedIntroForToken && animTimeSec >= 2.5f) {
            return@LaunchedEffect
        }
        hasStartedIntroForToken = true
        animTimeSec = 0f
        var startNanos = -1L
        val leadSec = 0.02f
        val totalAnimDurationSec = 1.75f
        while (true) {
            val done = withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                val elapsed = ((frameNanos - startNanos) / 1_000_000_000f).coerceAtLeast(0f)
                if (elapsed >= leadSec) {
                    animTimeSec = elapsed
                }
                elapsed >= totalAnimDurationSec
            }
            if (done) {
                animTimeSec = 2.5f
                break
            }
        }
    }

    val hitState = remember {
        object {
            var zones: List<CylinderPuckHitZone> = emptyList()
            var topMouthY: Float = 0f
            var topFilledY: Float = 0f
        }
    }
    val cylinderGeometryCache = remember {
        object {
            var w = -1f
            var h = -1f
            var isLight = false
            val bodyPath = Path()
            val bandPath = Path()
            var shadowBrush: Brush? = null
            var bodyBrush: Brush? = null
            var lidBrush: Brush? = null
        }
    }
    val latestOnSelect = rememberUpdatedState(onSelectBucket)
    val latestOnReplay = rememberUpdatedState(onReplay)
    val isLight = palette.isLight

    Canvas(
        modifier = modifier
            .graphicsLayer()
            .pointerInput(bucketSignature) {
                detectTapGestures { offset ->
                    val hit = hitState.zones.lastOrNull { zone ->
                        offset.y in zone.topY..zone.bottomY
                    }
                    if (hit != null) {
                        latestOnSelect.value(hit.bucketIndex)
                    } else if (offset.y < hitState.topFilledY.coerceAtLeast(hitState.topMouthY + 42.dp.toPx())) {
                        latestOnReplay.value()
                    }
                }
            },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        // Authentic HyperOS tall slender 3D cylinder geometry:
        // - Slim shallow perspective ellipse (ry = rx * 0.165f)
        // - Flush wall-to-wall matte-satin colored layers (ZERO hollow bottle gap, ZERO vertical glare stripes, ZERO wireframe lines!)
        // - Top-to-bottom bucket order mirrors the right-side legend 1:1 (largest block on top)
        val cx = w * 0.5f
        val rx = w * 0.42f
        val ry = rx * 0.165f
        val topY = ry + 6.dp.toPx()
        val baseY = h - ry - 12.dp.toPx()
        val shaftH = (baseY - topY).coerceAtLeast(48.dp.toPx())
        hitState.topMouthY = topY

        if (abs(cylinderGeometryCache.w - w) > 0.5f ||
            abs(cylinderGeometryCache.h - h) > 0.5f ||
            cylinderGeometryCache.isLight != isLight ||
            cylinderGeometryCache.bodyBrush == null
        ) {
            cylinderGeometryCache.w = w
            cylinderGeometryCache.h = h
            cylinderGeometryCache.isLight = isLight
            cylinderGeometryCache.bodyPath.reset()
            cylinderGeometryCache.bodyPath.apply {
                moveTo(cx - rx, topY)
                lineTo(cx - rx, baseY)
                arcTo(
                    rect = Rect(cx - rx, baseY - ry, cx + rx, baseY + ry),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
                lineTo(cx + rx, topY)
                arcTo(
                    rect = Rect(cx - rx, topY - ry, cx + rx, topY + ry),
                    startAngleDegrees = 0f,
                    sweepAngleDegrees = -180f,
                    forceMoveTo = false,
                )
                close()
            }
            cylinderGeometryCache.shadowBrush = Brush.radialGradient(
                colors = listOf(
                    Color.Black.copy(alpha = if (isLight) 0.085f else 0.30f),
                    Color.Black.copy(alpha = if (isLight) 0.03f else 0.10f),
                    Color.Transparent,
                ),
                center = Offset(cx, baseY + 4.dp.toPx()),
                radius = rx * 1.12f,
            )
            cylinderGeometryCache.bodyBrush = Brush.horizontalGradient(
                colorStops = if (isLight) {
                    arrayOf(
                        0.00f to Color(0xFFE5E8F0).copy(alpha = 0.88f),
                        0.28f to Color(0xFFF9FAFD).copy(alpha = 0.94f),
                        0.66f to Color(0xFFEDF0F6).copy(alpha = 0.90f),
                        1.00f to Color(0xFFD9DEE9).copy(alpha = 0.90f),
                    )
                } else {
                    arrayOf(
                        0.00f to Color(0xFF202637).copy(alpha = 0.92f),
                        0.28f to Color(0xFF31394F).copy(alpha = 0.95f),
                        0.66f to Color(0xFF252C3F).copy(alpha = 0.93f),
                        1.00f to Color(0xFF191E2D).copy(alpha = 0.94f),
                    )
                },
                startX = cx - rx,
                endX = cx + rx,
            )
            cylinderGeometryCache.lidBrush = Brush.radialGradient(
                colors = if (isLight) {
                    listOf(
                        Color.White.copy(alpha = 0.98f),
                        Color(0xFFF2F4F9).copy(alpha = 0.95f),
                    )
                } else {
                    listOf(
                        Color(0xFF3E4864).copy(alpha = 0.96f),
                        Color(0xFF2E364C).copy(alpha = 0.94f),
                    )
                },
                center = Offset(cx - rx * 0.18f, topY - ry * 0.12f),
                radius = rx * 1.25f,
            )
        }
        val cylinderBodyPath = cylinderGeometryCache.bodyPath

        // 0. Whisper-soft clean elliptical contact shadow under base (no dark muddy puddle)
        cylinderGeometryCache.shadowBrush?.let { sBrush ->
            drawOval(
                brush = sBrush,
                topLeft = Offset(cx - rx * 1.12f, baseY - ry * 0.65f + 4.dp.toPx()),
                size = Size(rx * 2.24f, ry * 2.15f),
            )
        }

        // 1. Clean silky matte-frosted upper empty cylinder body (zero outlines, zero fake highlight bars)
        cylinderGeometryCache.bodyBrush?.let { bBrush ->
            drawPath(
                path = cylinderBodyPath,
                brush = bBrush,
            )
        }

        // Clean flat-lit top lid ellipse of the empty frosted tube (exact HyperOS bright matte cap)
        cylinderGeometryCache.lidBrush?.let { lBrush ->
            drawOval(
                brush = lBrush,
                topLeft = Offset(cx - rx, topY - ry),
                size = Size(rx * 2f, ry * 2f),
            )
        }

        // 2. Flush wall-to-wall matte-satin stacked data strata with authentic HyperOS
        //    "top-drop gravity fall -> landing impact squash -> elastic upward swell" physics!
        // `activeBuckets` is ordered top-to-bottom (largest first); reverse to lay out bottom-to-top.
        val bottomUpBuckets = activeBuckets.asReversed()
        val maxFillH = shaftH * 0.74f // ~26% clean frosted headroom matching HyperOS proportions
        val newHitZones = ArrayList<CylinderPuckHitZone>(bottomUpBuckets.size)
        hitState.topFilledY = baseY - maxFillH

        if (bottomUpBuckets.isNotEmpty()) {
            val minSliceH = 14.dp.toPx().coerceAtMost(maxFillH / bottomUpBuckets.size)
            val flexPool = (maxFillH - minSliceH * bottomUpBuckets.size).coerceAtLeast(0f)
            val totalActiveBytes = bottomUpBuckets.sumOf { it.bytes }.coerceAtLeast(1L).toFloat()

            var stackCursorY = baseY
            val restSpecs = bottomUpBuckets.map { bucket ->
                val sliceH = minSliceH + flexPool * (bucket.bytes.toFloat() / totalActiveBytes)
                val botY = stackCursorY
                val topLayerY = botY - sliceH
                stackCursorY = topLayerY
                Triple(bucket, topLayerY, botY)
            }
            hitState.topFilledY = restSpecs.last().second

            // Pre-compute coupled physical positions bottom-to-top:
            // Each puck drops from top mouth as a compact disc under gravity (p^2),
            // compresses briefly on impact, then smoothly swells upward to its full height,
            // seamlessly carrying any upper pucks resting on its top surface!
            val leadSec = if (replayToken == 0) 0.14f else 0.02f
            val staggerSec = 0.090f
            val dropDur = 0.28f
            val squashDur = 0.065f
            val maxFallDiscH = 22.dp.toPx()

            val livePucks = ArrayList<CylinderLivePuck>(restSpecs.size)
            var landedTopY = baseY
            var expectedLandingY = baseY

            restSpecs.forEachIndexed { idx, (bucket, restTopY, restBotY) ->
                val restH = (restBotY - restTopY).coerceAtLeast(4f)
                val fallH = restH.coerceAtMost(maxFallDiscH).coerceAtLeast(minSliceH.coerceAtMost(restH))
                val t = animTimeSec - (leadSec + idx * staggerSec)

                if (t <= 0f) {
                    expectedLandingY -= fallH
                    return@forEachIndexed
                }

                if (t < dropDur) {
                    // Phase 1: Free-fall from upper cylinder mouth under gravity acceleration (p^2)
                    val p = (t / dropDur).coerceIn(0f, 1f)
                    val fallEase = p * p
                    val startBotY = topY + fallH * 0.55f
                    val targetLandBotY = expectedLandingY
                    val curBotY = startBotY + (targetLandBotY - startBotY) * fallEase
                    val curTopY = curBotY - fallH
                    val entryAlpha = (p / 0.18f).coerceIn(0f, 1f)
                    livePucks += CylinderLivePuck(
                        bucket = bucket,
                        curTopY = curTopY,
                        curBotY = curBotY,
                        restTopY = restTopY,
                        restBotY = restBotY,
                        entryAlpha = entryAlpha,
                        landed = false,
                    )
                    expectedLandingY -= fallH
                } else {
                    // Phase 2: Impact compression -> elastic upward swell ("掉下来再涨上来")
                    val lt = t - dropDur
                    val compressedH = (fallH * 0.84f).coerceAtLeast(4f)
                    val curH = if (lt < squashDur) {
                        val sp = (lt / squashDur).coerceIn(0f, 1f)
                        fallH - (fallH - compressedH) * sin(sp * (PI.toFloat() * 0.5f))
                    } else {
                        val u = (lt - squashDur).coerceAtLeast(0f)
                        val swell = (1f - exp(-6.5f * u) * (cos(5.8f * u) + 0.42f * sin(5.8f * u)))
                            .coerceIn(0f, 1.06f)
                        (compressedH + (restH - compressedH) * swell).coerceAtLeast(4f)
                    }
                    val curBotY = landedTopY
                    val curTopY = curBotY - curH
                    landedTopY = curTopY
                    expectedLandingY = curTopY
                    livePucks += CylinderLivePuck(
                        bucket = bucket,
                        curTopY = curTopY,
                        curBotY = curBotY,
                        restTopY = restTopY,
                        restBotY = restBotY,
                        entryAlpha = 1f,
                        landed = true,
                    )
                }
            }

            if (livePucks.isNotEmpty()) {
                val drawAllPucks: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit = {
                    val bandPath = cylinderGeometryCache.bandPath
                    livePucks.forEachIndexed { idx, puck ->
                        val bucket = puck.bucket
                        newHitZones += CylinderPuckHitZone(
                            bucketIndex = bucket.index,
                            topY = puck.restTopY - ry * 0.5f,
                            bottomY = puck.restBotY + ry * 0.5f,
                        )

                        val nextPuck = livePucks.getOrNull(idx + 1)
                        val coveredAbove = puck.landed &&
                            nextPuck != null &&
                            nextPuck.landed &&
                            abs(nextPuck.curBotY - puck.curTopY) <= 2f
                        val isSelected = selectedBucketIndex == bucket.index
                        val selectionAlpha = when {
                            selectedBucketIndex == null -> 1f
                            isSelected -> 1f
                            else -> 0.28f
                        }
                        val alpha = (puck.entryAlpha * selectionAlpha).coerceIn(0f, 1f)

                        val baseCol = bucket.color
                        val deepShade = lerpColor(baseCol, Color(0xFF0A1024), if (isLight) 0.20f else 0.34f)
                        val softLit = lerpColor(baseCol, Color.White, if (isSelected) 0.24f else 0.14f)
                        val leftTurn = lerpColor(baseCol, deepShade, 0.14f)
                        val rightTurn = lerpColor(baseCol, deepShade, 0.34f)
                        val rightBounce = lerpColor(baseCol, deepShade, 0.22f)

                        val overlapTop = if (!coveredAbove) puck.curTopY else puck.curTopY - 0.8f
                        bandPath.reset()
                        bandPath.apply {
                            moveTo(cx - rx, overlapTop)
                            lineTo(cx - rx, puck.curBotY)
                            arcTo(
                                rect = Rect(cx - rx, puck.curBotY - ry, cx + rx, puck.curBotY + ry),
                                startAngleDegrees = 180f,
                                sweepAngleDegrees = -180f,
                                forceMoveTo = false,
                            )
                            lineTo(cx + rx, overlapTop)
                            if (coveredAbove) {
                                arcTo(
                                    rect = Rect(cx - rx, overlapTop - ry, cx + rx, overlapTop + ry),
                                    startAngleDegrees = 0f,
                                    sweepAngleDegrees = 180f,
                                    forceMoveTo = false,
                                )
                            }
                            close()
                        }

                        // Silky 5-stop matte-satin cylindrical wrap shading (no metallic bars!)
                        drawPath(
                            path = bandPath,
                            brush = Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.00f to leftTurn.copy(alpha = alpha),
                                    0.28f to softLit.copy(alpha = alpha),
                                    0.60f to baseCol.copy(alpha = alpha),
                                    0.88f to rightTurn.copy(alpha = alpha),
                                    1.00f to rightBounce.copy(alpha = alpha),
                                ),
                                startX = cx - rx,
                                endX = cx + rx,
                            ),
                        )

                        // Draw crisp 3D solid top cap whenever puck is falling in mid-air or sitting topmost!
                        if (!coveredAbove) {
                            val capFar = lerpColor(baseCol, deepShade, if (isLight) 0.14f else 0.22f)
                            val capNear = lerpColor(baseCol, Color.White, if (isSelected) 0.18f else 0.08f)
                            drawOval(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        capFar.copy(alpha = alpha),
                                        capNear.copy(alpha = alpha),
                                    ),
                                    startY = puck.curTopY - ry,
                                    endY = puck.curTopY + ry,
                                ),
                                topLeft = Offset(cx - rx, puck.curTopY - ry),
                                size = Size(rx * 2f, ry * 2f),
                            )
                        }
                    }
                }
                val needsTopMouthClip = livePucks.any { it.curTopY < topY + ry }
                if (needsTopMouthClip) {
                    clipPath(cylinderBodyPath) {
                        drawAllPucks()
                    }
                } else {
                    drawAllPucks()
                }
            }
        }
        hitState.zones = newHitZones
    }
}

@Composable
private fun HyperOsStorageLegendItem(
    dotColor: Color,
    label: String,
    value: String,
    percentLabel: String?,
    selected: Boolean,
    dimmed: Boolean,
    palette: AppPalette,
    onClick: () -> Unit,
) {
    val itemShape = RoundedCornerShape(14.dp)
    val bg = if (selected) {
        dotColor.copy(alpha = if (palette.isLight) 0.10f else 0.16f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(itemShape)
            .background(bg, itemShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .graphicsLayer { alpha = if (dimmed) 0.42f else 1f }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(if (selected) 9.dp else 8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = label,
                    color = if (selected) palette.text else palette.muted,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Text(
                    text = value,
                    color = palette.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                    style = TabularNumStyle,
                    maxLines = 1,
                )
                if (!percentLabel.isNullOrBlank()) {
                    Text(
                        text = percentLabel,
                        color = if (selected) dotColor else palette.subtle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularNumStyle,
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = if (selected) dotColor else palette.subtle.copy(alpha = 0.65f),
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
internal fun StorageCategoryLegendRow(
    dotColor: Color,
    label: String,
    value: String,
    palette: AppPalette,
    percentLabel: String? = null,
    selected: Boolean = false,
    dimmed: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val rowShape = RoundedCornerShape(12.dp)
    val rowBg = if (selected) {
        dotColor.copy(alpha = if (palette.isLight) 0.10f else 0.16f)
    } else {
        Color.Transparent
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(rowBg, rowShape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            )
            .graphicsLayer { alpha = if (dimmed) 0.46f else 1f }
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 10.dp else 9.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = if (selected) palette.text else palette.muted,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
        )
        if (!percentLabel.isNullOrBlank()) {
            Text(
                text = percentLabel,
                color = if (selected) dotColor else palette.subtle,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                style = TabularNumStyle,
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = value,
            color = palette.text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            style = TabularNumStyle,
        )
    }
}

private const val WEBDAV_SYNC_SCOPE_FOOTER =
    "同步内容：阅读进度、书签、书架分类、阅读统计、应用设置、在线藏书、书源与 Cookie（不含本地书籍文件与批注）。"

/**
 * 「WebDAV 同步」子页：
 * - 未配置首次进入时直接内嵌标准 iOS Inset Grouped 配置表单 + 「保存并连接」，一步完成配置无需二次弹窗；
 * - 已配置时以统一 `IosSettingsSection` 分组展示连接状态、立即同步、编辑配置与二次确认覆盖操作。
 */
@Composable
internal fun CloudSyncSubPage(
    cloudSync: CloudSyncSettings,
    palette: AppPalette,
    isSyncing: Boolean,
    syncFeedbackMessage: String?,
    onDismissSyncFeedback: () -> Unit,
    onSaveCloudSync: (CloudSyncSettings) -> Unit = {},
    onOpenWebDavConfig: () -> Unit,
    onSyncSmart: (() -> Unit)? = null,
    onSyncUpload: () -> Unit,
    onSyncDownload: () -> Unit,
    onBack: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val accentPalette = rememberSettingsAccentPalette(palette)
    var pendingOverwriteAction by remember { mutableStateOf<String?>(null) }
    var endpoint by remember(cloudSync.endpoint) { mutableStateOf(cloudSync.endpoint) }
    var username by remember(cloudSync.username) { mutableStateOf(cloudSync.username) }
    var password by remember(cloudSync.password) { mutableStateOf(cloudSync.password) }
    var showPassword by remember { mutableStateOf(false) }

    SubPageScaffold(
        title = "WebDAV 同步",
        palette = palette,
        onBack = onBack,
    ) {
        if (!cloudSync.configured) {
            val canSaveInline = !isSyncing &&
                endpoint.trim().isNotEmpty() &&
                username.trim().isNotEmpty() &&
                password.isNotEmpty()

            IosSettingsSection(
                header = "WebDAV 服务器",
                footer = WEBDAV_SYNC_SCOPE_FOOTER,
                palette = palette,
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                InsetGlassTextFieldRow(
                    label = "服务器",
                    value = endpoint,
                    placeholder = "https://dav.example.com/squartor",
                    palette = palette,
                    enabled = !isSyncing,
                    onValueChange = { endpoint = it },
                )
                SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
                InsetGlassTextFieldRow(
                    label = "账号",
                    value = username,
                    placeholder = "用户名或邮箱",
                    palette = palette,
                    enabled = !isSyncing,
                    onValueChange = { username = it },
                )
                SettingsRowDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
                InsetGlassTextFieldRow(
                    label = "授权码",
                    value = password,
                    placeholder = "应用专用密码",
                    palette = palette,
                    enabled = !isSyncing,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    onValueChange = { password = it },
                    trailingContent = {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { showPassword = !showPassword },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "隐藏授权码" else "显示授权码",
                                tint = palette.muted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
            }

            Ios27GlassCapsuleButton(
                text = if (isSyncing) "正在连接…" else "保存并连接",
                icon = Icons.Rounded.Save,
                palette = accentPalette,
                enabled = canSaveInline,
                prominent = true,
                isLoading = isSyncing,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val ep = endpoint.trim()
                    val un = username.trim()
                    onSaveCloudSync(
                        cloudSync.copy(
                            enabled = ep.isNotEmpty() && un.isNotEmpty() && password.isNotEmpty(),
                            endpoint = ep,
                            username = un,
                            password = password,
                        ),
                    )
                },
            )

            AnimatedVisibility(
                visible = !isSyncing && !syncFeedbackMessage.isNullOrBlank(),
                enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
            ) {
                SyncFeedbackStatusPill(
                    message = syncFeedbackMessage.orEmpty(),
                    palette = accentPalette,
                    onDismiss = onDismissSyncFeedback,
                )
            }
        } else {
            val topRowShape = remember { RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp) }
            val bottomRowShape = remember { RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp) }
            val resolvedSmartSync = onSyncSmart ?: onSyncUpload
            IosSettingsSection(
                header = "连接状态",
                footer = WEBDAV_SYNC_SCOPE_FOOTER,
                palette = palette,
            ) {
                SettingsActionRow(
                    title = "已连接 WebDAV",
                    subtitle = cloudSync.endpoint,
                    value = "编辑",
                    palette = palette,
                    enabled = !isSyncing,
                    rowShape = topRowShape,
                    onClick = onOpenWebDavConfig,
                    leadingContent = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981)),
                        )
                    },
                )
                SettingsRowDivider(palette)
                val syncTitle = if (isSyncing) "正在双向同步…" else "立即同步"
                val syncSubtitle = when {
                    isSyncing -> "正在拉取合并云端并推送最新状态…"
                    !syncFeedbackMessage.isNullOrBlank() -> syncFeedbackMessage
                    else -> "自动合并云端与本机最新数据"
                }
                val syncTitleColor by androidx.compose.animation.animateColorAsState(
                    targetValue = if (isSyncing) palette.muted else accentPalette.accentText,
                    animationSpec = androidx.compose.animation.core.tween(220),
                    label = "webDavSyncTitleColor",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp)
                        .clickable(
                            enabled = !isSyncing,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            resolvedSmartSync()
                        }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    androidx.compose.animation.AnimatedContent(
                        targetState = syncTitle to syncSubtitle,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(
                                androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                            ) + androidx.compose.animation.slideInVertically(
                                androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                            ) { it / 5 })
                                .togetherWith(
                                    androidx.compose.animation.fadeOut(
                                        androidx.compose.animation.core.tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    ) + androidx.compose.animation.slideOutVertically(
                                        androidx.compose.animation.core.tween(140, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                    ) { -it / 5 },
                                )
                        },
                        label = "webDavSyncStatusCrossfade",
                        modifier = Modifier.weight(1f),
                    ) { (animatedTitle, animatedSub) ->
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = animatedTitle,
                                color = syncTitleColor,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = animatedSub,
                                color = palette.muted,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    androidx.compose.animation.AnimatedContent(
                        targetState = isSyncing,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200)) +
                                androidx.compose.animation.scaleIn(initialScale = 0.8f, animationSpec = androidx.compose.animation.core.tween(200)))
                                .togetherWith(
                                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(140)) +
                                        androidx.compose.animation.scaleOut(targetScale = 0.8f, animationSpec = androidx.compose.animation.core.tween(140)),
                                )
                        },
                        label = "webDavSyncTrailingIndicator",
                    ) { syncingNow ->
                        if (syncingNow) {
                            androidx.compose.material3.CircularProgressIndicator(
                                color = accentPalette.accentText,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = palette.muted.copy(alpha = 0.55f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                SettingsRowDivider(palette)
                SettingsToggleRow(
                    title = "冷启动自动下载",
                    subtitle = "每次冷启动静默拉取并合并云端进度与配置",
                    checked = cloudSync.autoDownloadOnStartup,
                    palette = palette,
                    onCheckedChange = { enabled ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSaveCloudSync(cloudSync.copy(autoDownloadOnStartup = enabled))
                    },
                )
                SettingsRowDivider(palette)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StorageMetricRow(
                        label = "上次上传",
                        value = formatSyncTimestamp(cloudSync.lastUploadAtMillis),
                        palette = palette,
                    )
                    StorageMetricRow(
                        label = "上次下载",
                        value = formatSyncTimestamp(cloudSync.lastDownloadAtMillis),
                        palette = palette,
                    )
                }
            }

            // Dangerous one-way overwrite controls with two-step confirmation
            IosSettingsSection(
                header = "单向强制覆盖",
                footer = "「立即同步」会自动双向合并；仅当需要用单端数据彻底覆盖另一端时再使用以下操作。",
                palette = palette,
            ) {
                SettingsActionRow(
                    title = "仅上传覆盖云端",
                    palette = palette,
                    enabled = !isSyncing,
                    rowShape = topRowShape,
                    onClick = { pendingOverwriteAction = "upload" },
                )
                SettingsRowDivider(palette)
                SettingsActionRow(
                    title = "仅下载覆盖本机",
                    palette = palette,
                    enabled = !isSyncing,
                    rowShape = bottomRowShape,
                    onClick = { pendingOverwriteAction = "download" },
                )
            }
        }
    }

    val isUploadConfirm = pendingOverwriteAction == "upload"
    InWindowVitroModal(
        visible = pendingOverwriteAction != null,
        onDismissRequest = { pendingOverwriteAction = null },
        palette = accentPalette,
        backdrop = LocalVitroBackdrop.current ?: LocalSettingsModalBackdrop.current,
    ) {
        Text(
            text = if (isUploadConfirm) "确认上传覆盖云端？" else "确认下载覆盖本机？",
            color = palette.text,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = if (isUploadConfirm) {
                "将使用当前设备的进度、统计、设置、书源与 Cookie 覆盖云端备份（不含本地书籍文件与批注）。"
            } else {
                "将使用云端备份同步当前设备的进度、统计、设置、书源与 Cookie（不含本地书籍文件与批注）。"
            },
            color = palette.muted,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Ios27GlassCapsuleButton(
                text = "取消",
                palette = accentPalette,
                compact = true,
                modifier = Modifier.weight(1f),
                onClick = { pendingOverwriteAction = null },
            )
            Ios27GlassCapsuleButton(
                text = "确认覆盖",
                palette = accentPalette,
                compact = true,
                prominent = true,
                modifier = Modifier.weight(1f),
                onClick = {
                    val action = pendingOverwriteAction
                    pendingOverwriteAction = null
                    if (action == "upload") onSyncUpload() else onSyncDownload()
                },
            )
        }
    }
}

@Composable
internal fun WebDavConfigBottomSheet(
    visible: Boolean,
    cloudSync: CloudSyncSettings,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onSave: (CloudSyncSettings) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var endpoint by remember(cloudSync.endpoint, visible) { mutableStateOf(cloudSync.endpoint) }
    var username by remember(cloudSync.username, visible) { mutableStateOf(cloudSync.username) }
    var password by remember(cloudSync.password, visible) { mutableStateOf(cloudSync.password) }
    var showPassword by remember(visible) { mutableStateOf(false) }

    val accentPalette = rememberSettingsAccentPalette(palette)
    val canSave = !isSyncing && endpoint.trim().isNotEmpty() && username.trim().isNotEmpty() && password.isNotEmpty()
    val formCardShape = RoundedCornerShape(18.dp)
    val formCardBg = if (palette.isLight) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.08f)
    val formCardBorder = if (palette.isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f)

    InWindowVitroBottomSheet(
        visible = visible,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        horizontalPadding = 16.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = false,
    ) {
        val isLight = palette.isLight
        val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
        // Apple iOS 26 3-segment Sheet Navigation Header: [×]   配置 WebDAV   [保存]
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !isLight,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "取消",
                    tint = palette.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = "配置 WebDAV",
                color = palette.text,
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )
            val saveBtnBg by androidx.compose.animation.animateColorAsState(
                targetValue = if (canSave) {
                    palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                } else {
                    palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                },
                animationSpec = tween(durationMillis = 260),
                label = "webDavSaveBtnBg",
            )
            val saveBtnTextColor by androidx.compose.animation.animateColorAsState(
                targetValue = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
                animationSpec = tween(durationMillis = 260),
                label = "webDavSaveBtnText",
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .height(34.dp)
                    .then(
                        if (canSave) {
                            Modifier.glassPressable(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val ep = endpoint.trim()
                                    val un = username.trim()
                                    onSave(
                                        cloudSync.copy(
                                            enabled = ep.isNotEmpty() && un.isNotEmpty() && password.isNotEmpty(),
                                            endpoint = ep,
                                            username = un,
                                            password = password,
                                        ),
                                    )
                                },
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .clip(CircleShape)
                    .background(saveBtnBg)
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "保存",
                    color = saveBtnTextColor,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        // Standard iOS Inset Grouped Form Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(formCardShape)
                .background(formCardBg, formCardShape)
                .border(width = 0.5.dp, color = formCardBorder, shape = formCardShape)
                .padding(horizontal = 16.dp),
        ) {
            InsetGlassTextFieldRow(
                label = "服务器",
                value = endpoint,
                placeholder = "https://dav.jianguoyun.com/dav/",
                onValueChange = { endpoint = it },
                enabled = !isSyncing,
                palette = palette,
            )
            Ios27GroupedDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
            InsetGlassTextFieldRow(
                label = "账号",
                value = username,
                placeholder = "用户名",
                onValueChange = { username = it },
                enabled = !isSyncing,
                palette = palette,
            )
            Ios27GroupedDivider(palette, startIndent = 0.dp, endIndent = 0.dp)
            InsetGlassTextFieldRow(
                label = "授权码",
                value = password,
                placeholder = "应用密码",
                onValueChange = { password = it },
                enabled = !isSyncing,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                palette = palette,
                trailingContent = {
                    IconButton(
                        onClick = { showPassword = !showPassword },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showPassword) "隐藏授权码" else "显示授权码",
                            tint = palette.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                },
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
    }
}



