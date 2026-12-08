package com.squartor.reader.ui.screens

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import com.squartor.reader.ui.glass.glassPressable
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.launch

@Composable
internal fun ShelfSeriesVolumeAndRenameDialogs(
    seriesActionTargetBookState: MutableState<BookEntry?>,
    seriesActionAnchorRectState: MutableState<Rect?>,
    renamingSeriesBlock: ShelfBookBlock?,
    onDismissRename: () -> Unit,
    parentBlock: ShelfBookBlock?,
    palette: AppPalette,
    activeScreenBackdrop: GlassBackdrop?,
    seriesTileCoverCoords: Map<String, LayoutCoordinates>,
    activeSeriesBlockKeyState: MutableState<String?>,
    seriesReorderModeState: MutableState<Boolean>,
    onLaunchBook: (BookEntry, Rect?) -> Unit,
    onEditBook: (BookEntry) -> Unit,
    onRemoveFromSeries: (String) -> Unit,
    onRestartReading: (String) -> Unit = {},
    onGroupSeries: (Set<String>, String) -> Unit,
    onActionMenuPresentingChanged: (Boolean) -> Unit = {},
    onActionMenuOrbVisibilityChanged: (Float) -> Unit = {},
) {
    val haptics = LocalHapticFeedback.current
    val effectiveBackdrop = if (LocalPowerSaveMode.current || !LocalSurfaceMaterialMode.current.usesRealtimeBackdrop) null else activeScreenBackdrop
    var lastActionVolume by remember { mutableStateOf<BookEntry?>(null) }
    val currentActionVolume = seriesActionTargetBookState.value
    if (currentActionVolume != null) {
        lastActionVolume = currentActionVolume
    }
    // Single Volume Action Compact Morphing Vitro Popover (anchors directly to tile `...` glass orb)
    val volumeMenuItems = remember(lastActionVolume, parentBlock?.books?.size, palette.isLight, haptics) {
        val actionVolume = lastActionVolume ?: return@remember emptyList()
        buildList {
            if (actionVolume.isFinished) {
                add(
                    VitroGlassPopoverItem(
                        label = "重新阅读",
                        icon = Icons.Rounded.Replay,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            seriesActionTargetBookState.value = null
                            onRestartReading(actionVolume.id)
                        },
                    ),
                )
            }
            add(
                VitroGlassPopoverItem(
                    label = "编辑书籍信息",
                    icon = Icons.Rounded.Edit,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        seriesActionTargetBookState.value = null
                        onEditBook(actionVolume)
                    },
                ),
            )
            add(
                VitroGlassPopoverItem(
                    label = "移出当前系列",
                    icon = Icons.Rounded.DeleteOutline,
                    tint = Color(0xFFEF4444),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        seriesActionTargetBookState.value = null
                        onRemoveFromSeries(actionVolume.id)
                        if ((parentBlock?.books?.size ?: 0) <= 2) {
                            activeSeriesBlockKeyState.value = null
                        }
                    },
                ),
            )
        }
    }
    VitroGlassPopoverMenu(
        visible = currentActionVolume != null && volumeMenuItems.isNotEmpty(),
        anchorBoundsInRoot = seriesActionAnchorRectState.value,
        items = volumeMenuItems,
        palette = palette,
        onDismiss = { seriesActionTargetBookState.value = null },
        backdrop = effectiveBackdrop,
        width = 184.dp,
        anchorCornerDp = 13.dp,
        anchorIcon = Icons.Rounded.MoreHoriz,
        anchorIconSize = 15.dp,
        onPresentingChanged = onActionMenuPresentingChanged,
        onOrbVisibilityChanged = onActionMenuOrbVisibilityChanged,
    )

    var lastRenamingBlock by remember { mutableStateOf<ShelfBookBlock?>(null) }
    if (renamingSeriesBlock != null) {
        lastRenamingBlock = renamingSeriesBlock
    }
    // Rename Series Apple iOS 26 Liquid Glass Bottom Sheet (unified with 合并为系列)
    InWindowVitroBottomSheet(
        visible = renamingSeriesBlock != null,
        onDismissRequest = onDismissRename,
        palette = palette,
        backdrop = effectiveBackdrop,
        zIndex = 62f,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
    ) {
        lastRenamingBlock?.let { seriesBlock ->
            var newSeriesName by remember(seriesBlock.key, renamingSeriesBlock != null) {
                mutableStateOf(seriesBlock.title)
            }
            val isLight = palette.isLight
            val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
            val selectionColors = remember(accent) {
                TextSelectionColors(
                    handleColor = accent,
                    backgroundColor = accent.copy(alpha = 0.24f),
                )
            }
            var inputFocused by remember { mutableStateOf(false) }
            val trayBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.088f)
            val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
            val canSave = newSeriesName.isNotBlank()
            val submitRename = {
                val trimmed = newSeriesName.trim()
                if (trimmed.isNotEmpty()) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onGroupSeries(
                        seriesBlock.books.map { it.id }.toSet(),
                        trimmed,
                    )
                    onDismissRename()
                    activeSeriesBlockKeyState.value = null
                }
            }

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
                            onClick = onDismissRename,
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
                    text = "重命名系列分组",
                    color = palette.text,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center),
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(34.dp)
                        .then(
                            if (canSave) {
                                Modifier.glassPressable(
                                    onClick = submitRename,
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = !isLight,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(
                            if (canSave) {
                                palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                            } else {
                                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                            },
                        )
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "保存",
                        color = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(trayBg)
                    .then(
                        if (inputFocused) {
                            Modifier.border(
                                width = 1.dp,
                                color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                                shape = RoundedCornerShape(16.dp),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (newSeriesName.isEmpty()) {
                        Text(
                            text = "输入系列丛书名称",
                            color = palette.muted.copy(alpha = 0.72f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                        BasicTextField(
                            value = newSeriesName,
                            onValueChange = { newSeriesName = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitRename() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { inputFocused = it.isFocused },
                        )
                    }
                }
                if (newSeriesName.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val clearInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                            .clickable(
                                interactionSource = clearInteraction,
                                indication = null,
                            ) { newSeriesName = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空",
                            tint = palette.text.copy(alpha = 0.58f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

/**
 * 统一的 Apple iOS 26 底部液态玻璃「编辑书籍信息」抽屉（规范基准：docs/UI_DESIGN_SPEC.md）：
 * - 供书架列表、系列展开卡片、书架单本多选栏、阅读器「书籍信息」页多入口共同复用；
 * - 支持修改书名、作者，以及通过系统相册实时预览并更换封面。
 */
@Composable
internal fun BookMetaEditBottomSheet(
    visible: Boolean,
    book: BookEntry?,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    zIndex: Float = 62f,
    onDismiss: () -> Unit,
    onSave: (bookId: String, title: String, author: String, coverFile: File?) -> Unit,
    onRestartReading: ((String) -> Unit)? = null,
    onMarkBookFinished: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    var lastEditingBook by remember { mutableStateOf<BookEntry?>(null) }
    if (book != null) {
        lastEditingBook = book
    }

    var titleInput by remember(lastEditingBook?.id, visible) {
        mutableStateOf(lastEditingBook?.title.orEmpty())
    }
    var authorInput by remember(lastEditingBook?.id, visible) {
        mutableStateOf(lastEditingBook?.author.orEmpty())
    }
    var pickedCoverFile by remember(lastEditingBook?.id, visible) {
        mutableStateOf<File?>(null)
    }
    var pickedCoverPreview by remember(lastEditingBook?.id, visible) {
        mutableStateOf<ImageBitmap?>(null)
    }

    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val targetId = lastEditingBook?.id ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.cacheDir, "picked_covers").apply { mkdirs() }
                    val mime = context.contentResolver.getType(uri)?.lowercase().orEmpty()
                    val ext = when {
                        mime.contains("png") -> "png"
                        mime.contains("webp") -> "webp"
                        else -> "jpg"
                    }
                    val dest = File(dir, "cover_${targetId}_${System.currentTimeMillis()}.$ext")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dest.outputStream().use { out -> input.copyTo(out) }
                    } ?: return@runCatching null
                    if (!dest.exists() || dest.length() <= 0L) return@runCatching null
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(dest.absolutePath, opts)
                    val maxDim = maxOf(opts.outWidth, opts.outHeight).coerceAtLeast(1)
                    var sample = 1
                    while (maxDim / sample > 512) sample *= 2
                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val bmp = BitmapFactory.decodeFile(dest.absolutePath, decodeOpts)?.asImageBitmap()
                    dest to bmp
                }.getOrNull()
            }
            if (result != null) {
                pickedCoverFile?.takeIf { it.absolutePath != result.first.absolutePath }?.let { old ->
                    runCatching { old.delete() }
                }
                pickedCoverFile = result.first
                pickedCoverPreview = result.second
            }
        }
    }

    InWindowVitroBottomSheet(
        visible = visible && lastEditingBook != null,
        onDismissRequest = {
            pickedCoverFile?.let { runCatching { it.delete() } }
            pickedCoverFile = null
            pickedCoverPreview = null
            onDismiss()
        },
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
    ) {
        lastEditingBook?.let { target ->
            val isLight = palette.isLight
            val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
            val selectionColors = remember(accent) {
                TextSelectionColors(
                    handleColor = accent,
                    backgroundColor = accent.copy(alpha = 0.24f),
                )
            }
            var titleFocused by remember { mutableStateOf(false) }
            var authorFocused by remember { mutableStateOf(false) }
            val trayBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.088f)
            val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
            val canSave = titleInput.isNotBlank()

            val submitEdit = {
                val cleanTitle = titleInput.trim()
                if (cleanTitle.isNotEmpty()) {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val coverToCommit = pickedCoverFile
                    pickedCoverFile = null
                    pickedCoverPreview = null
                    onSave(
                        target.id,
                        cleanTitle,
                        authorInput.trim().ifEmpty { target.author },
                        coverToCommit,
                    )
                }
            }

            // Apple iOS 26 Sheet Navigation Header: [×]   编辑书籍信息   [保存]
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
                            onClick = {
                                pickedCoverFile?.let { runCatching { it.delete() } }
                                pickedCoverFile = null
                                pickedCoverPreview = null
                                onDismiss()
                            },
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
                    text = "编辑书籍信息",
                    color = palette.text,
                    style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.Center),
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .height(34.dp)
                        .then(
                            if (canSave) {
                                Modifier.glassPressable(
                                    onClick = submitEdit,
                                    shape = CircleShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = !isLight,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .clip(CircleShape)
                        .background(
                            if (canSave) {
                                palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                            } else {
                                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
                            },
                        )
                        .padding(horizontal = 15.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "保存",
                        color = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }

            // Centered Tactile Cover Preview Hero with Ambient Primary Aura + Photo Picker
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val auraBrush = remember(palette.primary, isLight) {
                    Brush.radialGradient(
                        colors = listOf(
                            palette.primary.copy(alpha = if (isLight) 0.16f else 0.26f),
                            Color.Transparent,
                        ),
                    )
                }
                val launchCoverPicker = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    coverPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                }
                Box(
                    modifier = Modifier
                        .size(width = 104.dp, height = 98.dp)
                        .drawBehind {
                            drawCircle(
                                brush = auraBrush,
                                radius = size.width * 0.56f,
                                center = Offset(size.width * 0.5f, size.height * 0.52f),
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 64.dp, height = 90.dp)
                            .graphicsLayer {
                                shadowElevation = 8.dp.toPx()
                                shape = RoundedCornerShape(9.dp)
                                clip = false
                            }
                            .clip(RoundedCornerShape(9.dp))
                            .border(
                                width = 0.7.dp,
                                color = if (isLight) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.22f),
                                shape = RoundedCornerShape(9.dp),
                            )
                            .glassPressable(
                                onClick = launchCoverPicker,
                                shape = RoundedCornerShape(9.dp),
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                            ),
                    ) {
                        val previewBmp = pickedCoverPreview
                        if (previewBmp != null) {
                            Image(
                                bitmap = previewBmp,
                                contentDescription = "新封面预览",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            BookCover(
                                book = target,
                                palette = palette,
                                width = 64.dp,
                                height = 90.dp,
                                cornerRadius = 9.dp,
                            )
                        }
                    }

                    // Bottom-right tactile camera badge orb
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-12).dp, y = (-2).dp)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(palette.primary)
                            .border(1.5.dp, if (isLight) Color.White else Color(0xFF1E2028), CircleShape)
                            .clickable(onClick = launchCoverPicker),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = "更换封面",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(neutralOrbBg)
                            .glassPressable(
                                onClick = launchCoverPicker,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                            )
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = if (pickedCoverPreview != null) "已选新封面 · 重新选择" else "更换封面",
                            color = if (pickedCoverPreview != null) accent else palette.text.copy(alpha = if (isLight) 0.72f else 0.78f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    if (pickedCoverPreview != null) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(neutralOrbBg)
                                .clickable {
                                    pickedCoverFile?.let { runCatching { it.delete() } }
                                    pickedCoverFile = null
                                    pickedCoverPreview = null
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = "撤回",
                                color = palette.text.copy(alpha = if (isLight) 0.60f else 0.68f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Full-Width Apple iOS Grouped Input Capsule: 书名
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(trayBg)
                    .then(
                        if (titleFocused) {
                            Modifier.border(
                                width = 1.dp,
                                color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                                shape = RoundedCornerShape(16.dp),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "书名",
                    color = palette.muted.copy(alpha = 0.82f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (titleInput.isEmpty()) {
                        Text(
                            text = "输入书名",
                            color = palette.muted.copy(alpha = 0.62f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                        BasicTextField(
                            value = titleInput,
                            onValueChange = { titleInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { titleFocused = it.isFocused },
                        )
                    }
                }
                if (titleInput.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val clearInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                            .clickable(
                                interactionSource = clearInteraction,
                                indication = null,
                            ) { titleInput = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空书名",
                            tint = palette.text.copy(alpha = 0.58f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            // Full-Width Apple iOS Grouped Input Capsule: 作者
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(trayBg)
                    .then(
                        if (authorFocused) {
                            Modifier.border(
                                width = 1.dp,
                                color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                                shape = RoundedCornerShape(16.dp),
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 15.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "作者",
                    color = palette.muted.copy(alpha = 0.82f),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 12.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds(),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (authorInput.isEmpty()) {
                        Text(
                            text = "输入作者名",
                            color = palette.muted.copy(alpha = 0.62f),
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                        BasicTextField(
                            value = authorInput,
                            onValueChange = { authorInput = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = palette.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitEdit() }),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { authorFocused = it.isFocused },
                        )
                    }
                }
                if (authorInput.isNotEmpty()) {
                    Spacer(modifier = Modifier.width(8.dp))
                    val clearInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                            .clickable(
                                interactionSource = clearInteraction,
                                indication = null,
                            ) { authorInput = "" },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空作者",
                            tint = palette.text.copy(alpha = 0.58f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            if (target.isFinished && onRestartReading != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 46.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                pickedCoverFile?.let { runCatching { it.delete() } }
                                pickedCoverFile = null
                                pickedCoverPreview = null
                                onRestartReading(target.id)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(16.dp),
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !isLight,
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = if (isLight) 0.10f else 0.16f))
                        .padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "重新阅读（清空已读完并回到第 1 页）",
                        color = accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else if (!target.isFinished && onMarkBookFinished != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 46.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                pickedCoverFile?.let { runCatching { it.delete() } }
                                pickedCoverFile = null
                                pickedCoverPreview = null
                                onMarkBookFinished(target.id)
                                onDismiss()
                            },
                            shape = RoundedCornerShape(16.dp),
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !isLight,
                        )
                        .clip(RoundedCornerShape(16.dp))
                        .background(accent.copy(alpha = if (isLight) 0.10f else 0.16f))
                        .padding(horizontal = 15.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "标注为已读完",
                        color = accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

