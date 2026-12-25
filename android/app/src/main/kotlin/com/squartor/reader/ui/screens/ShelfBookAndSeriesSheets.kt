package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorSurfaces
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.ShelfBookBlock
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.glassSafeHorizontalEdgeFade
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.resolveChromeAnchorTint
import com.squartor.reader.ui.glass.LocalReadingStyle

@Composable
internal fun ShelfSeriesVolumeAndRenameDialogs(
    renamingSeriesBlock: ShelfBookBlock?,
    onDismissRename: () -> Unit,
    palette: AppPalette,
    activeScreenBackdrop: GlassSceneBackdrop?,
    activeSeriesBlockKeyState: MutableState<String?>,
    onGroupSeries: (Set<String>, String) -> Unit,
    onRenameSeriesInPlace: ((newKey: String, newTitle: String) -> Unit)? = null,
    anchorBoundsInRoot: Rect? = null,
    closeAnchorBoundsInRoot: Rect? = null,
    anchorCornerDp: Dp = 22.dp,
    anchorContent: (@Composable () -> Unit)? = null,
    anchorTintOverride: Color = Color.Unspecified,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val readingStyle = LocalReadingStyle.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val isLight = palette.isLight
    val windowWidthDp = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val panelWidthDp = (windowWidthDp - 40.dp).coerceIn(280.dp, 360.dp)
    val panelTintOverride = remember(isLight, readingStyle.glassBlurLevel) {
        val blur = readingStyle.glassBlurLevel.coerceIn(0f, 1f)
        if (isLight) {
            Color(0xFFFDFDFF).copy(alpha = (0.34f + blur * 0.12f).coerceIn(0.32f, 0.46f))
        } else {
            Color(0xFF0E0F15).copy(alpha = (0.64f + blur * 0.12f).coerceIn(0.62f, 0.76f))
        }
    }
    val resolvedAnchorTint = remember(anchorTintOverride, isLight, readingStyle.glassBlurLevel) {
        if (anchorTintOverride != Color.Unspecified) {
            anchorTintOverride
        } else {
            resolveChromeAnchorTint(
                isDark = true,
                blurLevel = readingStyle.glassBlurLevel,
            )
        }
    }

    var lastRenamingBlock by remember { mutableStateOf<ShelfBookBlock?>(null) }
    if (renamingSeriesBlock != null) {
        lastRenamingBlock = renamingSeriesBlock
    }
    val visible = renamingSeriesBlock != null
    var newSeriesName by remember { mutableStateOf("") }
    var prevRenameVisible by remember { mutableStateOf(false) }
    if (renamingSeriesBlock != null && !prevRenameVisible) {
        newSeriesName = renamingSeriesBlock.title
    }
    prevRenameVisible = visible
    LaunchedEffect(visible, lastRenamingBlock?.key) {
        if (visible) {
            delay(100)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        } else {
            keyboard?.hide()
        }
    }
    val dismissRename: () -> Unit = {
        keyboard?.hide()
        onDismissRename()
    }

    // Rename Series floating Liquid Glass Morphing Panel (1:1 motion parity with Rename Bookshelf)
    VitroGlassMorphingPanel(
        visible = visible && lastRenamingBlock != null,
        anchorBoundsInRoot = anchorBoundsInRoot,
        closeAnchorBoundsInRoot = closeAnchorBoundsInRoot,
        palette = palette,
        onDismiss = dismissRename,
        backdrop = activeScreenBackdrop,
        width = panelWidthDp,
        horizontalMarginDp = 20.dp,
        anchorCornerDp = anchorCornerDp,
        panelCornerDp = 28.dp,
        anchorContent = anchorContent,
        tintOverride = panelTintOverride,
        anchorTintOverride = resolvedAnchorTint,
        scrimAlpha = if (isLight) 0.16f else 0.36f,
        onPresentingChanged = onPresentingChanged,
        onOrbVisibilityChanged = onOrbVisibilityChanged,
    ) {
        lastRenamingBlock?.let { seriesBlock ->
            val accent = if (isLight) lerpColor(palette.accentText, palette.text, 0.28f) else palette.accentText
            val selectionColors = remember(accent) {
                TextSelectionColors(
                    handleColor = accent,
                    backgroundColor = accent.copy(alpha = 0.24f),
                )
            }
            val trayBg = if (isLight) Color.White else Color(0xFF1F2026).copy(alpha = 0.92f)
            val neutralOrbBg = if (isLight) Color.White else Color(0xFF26272E).copy(alpha = 0.88f)
            val canSave = newSeriesName.isNotBlank()
            val submitRename = {
                val trimmed = newSeriesName.trim()
                if (trimmed.isNotEmpty()) {
                    val newSeriesKey = "series::${normalizeSeriesKey(normalizeSeriesBaseTitle(trimmed))}"
                    keyboard?.hide()
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onGroupSeries(
                        seriesBlock.books.map { it.id }.toSet(),
                        trimmed,
                    )
                    if (onRenameSeriesInPlace != null) {
                        onRenameSeriesInPlace(newSeriesKey, trimmed)
                    } else {
                        activeSeriesBlockKeyState.value = null
                    }
                    onDismissRename()
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(32.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .size(32.dp)
                            .glassPressable(
                                onClick = dismissRename,
                                shape = CircleShape,
                                tier = GlassPressTier.CapsuleItem,
                                isDarkSurface = !isLight,
                            )
                            .clip(CircleShape)
                            .background(neutralOrbBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = SquartorIcons.Close,
                            contentDescription = "取消",
                            tint = palette.text.copy(alpha = 0.78f),
                            modifier = Modifier.size(18.dp),
                        )
                    }

                    Text(
                        text = "重命名系列",
                        color = palette.text,
                        style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(16.sp, FontWeight.Bold),
                        maxLines = 1,
                        modifier = Modifier.align(Alignment.Center),
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .height(32.dp)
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
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "保存",
                            color = if (canSave) {
                                com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(palette.primary)
                            } else {
                                palette.text.copy(alpha = 0.36f)
                            },
                            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                            maxLines = 1,
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(trayBg)
                        .padding(horizontal = 14.dp, vertical = 11.dp),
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
                                color = palette.muted.copy(alpha = 0.70f),
                                fontSize = 14.5.sp,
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
                                    fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                                    color = palette.text,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(accent),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { submitRename() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                            )
                        }
                    }
                    if (newSeriesName.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        val clearInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                                .clickable(
                                    interactionSource = clearInteraction,
                                    indication = null,
                                ) { newSeriesName = "" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = SquartorIcons.Close,
                                contentDescription = "清空",
                                tint = palette.text.copy(alpha = 0.56f),
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private class BookMetaEditFormState(
    initialTitle: String,
    initialAuthor: String,
    val launchCoverPicker: () -> Unit,
) {
    var titleInput by mutableStateOf(initialTitle)
    var authorInput by mutableStateOf(initialAuthor)
    var pickedCoverFile by mutableStateOf<File?>(null)
    var pickedCoverPreview by mutableStateOf<ImageBitmap?>(null)

    fun discardPickedCover() {
        pickedCoverFile?.let { runCatching { it.delete() } }
        pickedCoverFile = null
        pickedCoverPreview = null
    }

    fun consumePickedCover(): File? {
        val cover = pickedCoverFile
        pickedCoverFile = null
        pickedCoverPreview = null
        return cover
    }
}

@Composable
private fun rememberBookMetaEditFormState(
    book: BookEntry?,
    visible: Boolean,
): BookMetaEditFormState {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val stateHolder = remember { arrayOfNulls<BookMetaEditFormState>(1) }
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val targetId = book?.id ?: return@rememberLauncherForActivityResult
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
            val currentState = stateHolder[0]
            if (result != null && currentState != null) {
                currentState.pickedCoverFile?.takeIf { it.absolutePath != result.first.absolutePath }?.let { old ->
                    runCatching { old.delete() }
                }
                currentState.pickedCoverFile = result.first
                currentState.pickedCoverPreview = result.second
            }
        }
    }
    val state = remember(book?.id, visible) {
        BookMetaEditFormState(
            initialTitle = book?.title.orEmpty(),
            initialAuthor = book?.author.orEmpty(),
            launchCoverPicker = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                coverPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
        )
    }
    stateHolder[0] = state
    return state
}

/**
 * 统一的 Apple iOS 26 底部液态玻璃「编辑书籍信息」抽屉（规范基准：docs/UI_DESIGN_SPEC.md）：
 * - 供书架列表、书架单本多选栏、阅读器「书籍信息」页多入口共同复用；
 * - 支持修改书名、作者，以及通过系统相册实时预览并更换封面。
 */
@Composable
internal fun BookMetaEditBottomSheet(
    visible: Boolean,
    book: BookEntry?,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    zIndex: Float = 62f,
    onDismiss: () -> Unit,
    onSave: (bookId: String, title: String, author: String, coverFile: File?) -> Unit,
) {
    var lastEditingBook by remember { mutableStateOf<BookEntry?>(null) }
    if (book != null) {
        lastEditingBook = book
    }
    val state = rememberBookMetaEditFormState(book = lastEditingBook, visible = visible)
    val dismissEdit: () -> Unit = {
        state.discardPickedCover()
        onDismiss()
    }

    InWindowVitroBottomSheet(
        visible = visible && lastEditingBook != null,
        onDismissRequest = dismissEdit,
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
    ) {
        lastEditingBook?.let { target ->
            BookMetaEditFormBody(
                target = target,
                state = state,
                palette = palette,
                compactMorph = false,
                onDismiss = dismissEdit,
                onSave = onSave,
            )
        }
    }
}

@Composable
private fun BookMetaEditFormBody(
    target: BookEntry,
    state: BookMetaEditFormState,
    palette: AppPalette,
    compactMorph: Boolean,
    onDismiss: () -> Unit,
    onSave: (bookId: String, title: String, author: String, coverFile: File?) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val isLight = palette.isLight
    val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
    val selectionColors = remember(accent) {
        TextSelectionColors(
            handleColor = accent,
            backgroundColor = accent.copy(alpha = 0.24f),
        )
    }
    val trayBg = if (isLight) Color.White else Color(0xFF1F2026).copy(alpha = 0.92f)
    val neutralOrbBg = if (isLight) Color.White else Color(0xFF26272E).copy(alpha = 0.88f)
    val canSave = state.titleInput.isNotBlank()
    val headerH = if (compactMorph) 32.dp else 36.dp
    val actionBtnH = if (compactMorph) 32.dp else 34.dp
    val fieldMinH = if (compactMorph) 46.dp else 48.dp
    val fieldCorner = if (compactMorph) 15.dp else 16.dp

    val submitEdit = {
        val cleanTitle = state.titleInput.trim()
        if (cleanTitle.isNotEmpty()) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val coverToCommit = state.consumePickedCover()
            onSave(
                target.id,
                cleanTitle,
                state.authorInput.trim().ifEmpty { target.author },
                coverToCommit,
            )
        }
    }

    // Apple iOS 26 Navigation Header: [×]   编辑书籍信息   [保存]
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(headerH),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(actionBtnH)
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
                imageVector = SquartorIcons.Close,
                contentDescription = "取消",
                tint = palette.text.copy(alpha = 0.78f),
                modifier = Modifier.size(if (compactMorph) 18.dp else 16.dp),
            )
        }

        Text(
            text = "编辑书籍信息",
            color = palette.text,
            style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                if (compactMorph) 16.sp else 17.sp,
                FontWeight.Bold,
            ),
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center),
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .height(actionBtnH)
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
                .padding(horizontal = if (compactMorph) 14.dp else 15.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "保存",
                color = if (canSave) {
                    com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(palette.primary)
                } else {
                    palette.text.copy(alpha = 0.36f)
                },
                style = com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle(
                    if (compactMorph) 13.5.sp else 14.sp,
                    FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
        }
    }

    // Centered Tactile Cover Preview Hero with Photo Picker
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (compactMorph) 2.dp else 4.dp, bottom = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val launchCoverPicker = state.launchCoverPicker
        Box(
            modifier = Modifier.size(width = 104.dp, height = 98.dp),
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
                    .glassPressable(
                        onClick = launchCoverPicker,
                        shape = RoundedCornerShape(9.dp),
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !isLight,
                    ),
            ) {
                val previewBmp = state.pickedCoverPreview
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

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-12).dp, y = (-2).dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(palette.primary)
                    .clickable(onClick = launchCoverPicker),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SquartorIcons.PhotoCamera,
                    contentDescription = "更换封面",
                    tint = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(palette.primary),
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
                    .glassPressable(
                        onClick = launchCoverPicker,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !isLight,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (state.pickedCoverPreview != null) "已选新封面 · 重新选择" else "更换封面",
                    color = if (state.pickedCoverPreview != null) accent else palette.text.copy(alpha = if (isLight) 0.72f else 0.78f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (state.pickedCoverPreview != null) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(neutralOrbBg)
                        .clickable { state.discardPickedCover() }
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

    // Full-Width Apple iOS Borderless Grouped Input Capsule: 书名
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = fieldMinH)
            .clip(RoundedCornerShape(fieldCorner))
            .background(trayBg)
            .padding(horizontal = 14.dp, vertical = 11.dp),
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
            if (state.titleInput.isEmpty()) {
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
                    value = state.titleInput,
                    onValueChange = { state.titleInput = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                    modifier = Modifier
                        .fillMaxWidth(),
                )
            }
        }
        if (state.titleInput.isNotEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
            val clearInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = null,
                    ) { state.titleInput = "" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "清空书名",
                    tint = palette.text.copy(alpha = 0.58f),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }

    // Full-Width Apple iOS Borderless Grouped Input Capsule: 作者
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = fieldMinH)
            .clip(RoundedCornerShape(fieldCorner))
            .background(trayBg)
            .padding(horizontal = 14.dp, vertical = 11.dp),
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
            if (state.authorInput.isEmpty()) {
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
                    value = state.authorInput,
                    onValueChange = { state.authorInput = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        fontFamily = com.squartor.reader.ui.theme.LocalSquartorUiFontFamily.current,
                        color = palette.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitEdit() }),
                    modifier = Modifier
                        .fillMaxWidth(),
                )
            }
        }
        if (state.authorInput.isNotEmpty()) {
            Spacer(modifier = Modifier.width(8.dp))
            val clearInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = null,
                    ) { state.authorInput = "" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "清空作者",
                    tint = palette.text.copy(alpha = 0.58f),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
    val cloudActions = com.squartor.reader.ui.glass.LocalCloudBookActions.current
    if (cloudActions != null && cloudActions.isConfigured() && target.isLocalFileFormat) {
        val sizeSuffix = target.fileSizeBytes.takeIf { it > 0L }?.let {
            " · ${com.squartor.reader.model.StorageStats.formatBytes(it)}"
        }.orEmpty()
        val cloudStatusText = when {
            target.isCloudOnly -> "仅保存在云端$sizeSuffix"
            !target.cloudBlobKey.isNullOrBlank() -> "已备份至云端$sizeSuffix"
            else -> "尚未上传至云端$sizeSuffix"
        }
        val actionLabel = when {
            target.isCloudOnly -> "下载本地"
            !target.cloudBlobKey.isNullOrBlank() -> "仅删本地"
            else -> "上传云端"
        }
        val actionIcon = when {
            target.isCloudOnly -> SquartorIcons.CloudDownload
            !target.cloudBlobKey.isNullOrBlank() -> SquartorIcons.CloudSync
            else -> SquartorIcons.CloudUpload
        }
        val actionPillBg = if (!target.isCloudOnly && !target.cloudBlobKey.isNullOrBlank()) {
            accent.copy(alpha = if (isLight) 0.11f else 0.16f)
        } else {
            neutralOrbBg
        }
        val actionPillInk = if (!target.isCloudOnly && !target.cloudBlobKey.isNullOrBlank()) {
            accent
        } else {
            palette.text.copy(alpha = if (isLight) 0.84f else 0.90f)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = fieldMinH)
                .clip(RoundedCornerShape(fieldCorner))
                .background(trayBg)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = actionIcon,
                contentDescription = null,
                tint = if (!target.cloudBlobKey.isNullOrBlank()) accent else palette.muted,
                modifier = Modifier.size(18.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = "云端书籍文件",
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                Text(
                    text = cloudStatusText,
                    color = palette.muted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .height(30.dp)
                    .glassPressable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            when {
                                target.isCloudOnly -> cloudActions.onDownloadBooks(setOf(target.id))
                                !target.cloudBlobKey.isNullOrBlank() -> cloudActions.onEvictLocalCopies(setOf(target.id))
                                else -> cloudActions.onUploadBooks(setOf(target.id))
                            }
                            onDismiss()
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !isLight,
                    )
                    .clip(CircleShape)
                    .background(actionPillBg)
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = actionLabel,
                    color = actionPillInk,
                    style = opticalCenteredButtonTextStyle(12.5.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
    if (!compactMorph) Spacer(modifier = Modifier.height(2.dp))
}

/**
 * Shared borderless Apple Photos-style upright overlapped book cover deck used by
 * [BatchReadingStatusBottomSheet] and Group Series sheet.
 */
@Composable
internal fun SelectedBooksCoverDeck(
    items: List<MergeSeriesPreviewItem>,
    palette: AppPalette,
    modifier: Modifier = Modifier,
) {
    val isLight = palette.isLight
    val cardWidthDp = 44.dp
    val cardHeightDp = 62.dp
    val cardOverlapDp = 16.dp
    val cardStepDp = cardWidthDp - cardOverlapDp
    val coverCornerDp = 7.dp
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp),
        contentAlignment = Alignment.Center,
    ) {
        val stripWidthDp = cardWidthDp + cardStepDp * (items.size - 1).coerceAtLeast(0)
        val needsHorizontalScroll = stripWidthDp + 12.dp > maxWidth
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .glassSafeHorizontalEdgeFade(
                    fadeWidth = 18.dp,
                    enabled = needsHorizontalScroll,
                ),
            contentPadding = PaddingValues(horizontal = if (needsHorizontalScroll) 16.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(
                space = -cardOverlapDp,
                alignment = if (needsHorizontalScroll) Alignment.Start else Alignment.CenterHorizontally,
            ),
            verticalAlignment = Alignment.CenterVertically,
            userScrollEnabled = needsHorizontalScroll,
        ) {
            itemsIndexed(
                items = items,
                key = { _, item -> item.key },
            ) { idx, item ->
                val rawCoverColor = remember(item.leadBook.id, item.leadBook.coverPath) {
                    CoverAssetCache.getExtractedCoverColor(item.leadBook)
                }
                val stackAccent = remember(rawCoverColor, isLight) {
                    rawCoverColor ?: if (isLight) Color(0xFF94A3B8) else Color(0xFF64748B)
                }
                val stackBackFill = remember(stackAccent, isLight) {
                    if (isLight) {
                        lerpColor(Color(0xFFE9EDF5), stackAccent, 0.24f)
                    } else {
                        lerpColor(Color(0xFF262B38), stackAccent, 0.34f)
                    }
                }
                val stackMidFill = remember(stackAccent, isLight) {
                    if (isLight) {
                        lerpColor(Color(0xFFF3F6FC), stackAccent, 0.14f)
                    } else {
                        lerpColor(Color(0xFF343B4D), stackAccent, 0.40f)
                    }
                }
                Box(
                    modifier = Modifier
                        .zIndex(idx.toFloat())
                        .padding(top = 8.dp, bottom = 6.dp)
                        .width(cardWidthDp)
                        .height(cardHeightDp)
                        .drawBehind {
                            if (!item.isSeries) return@drawBehind
                            val rBack = 4.dp.toPx()
                            val rMid = 4.5.dp.toPx()
                            val hStrip = 10.dp.toPx()
                            val insetBack = 6.dp.toPx()
                            val dyBack = (-5.2).dp.toPx()
                            drawRoundRect(
                                color = stackBackFill.copy(alpha = 0.88f),
                                topLeft = Offset(insetBack, dyBack),
                                size = Size((size.width - insetBack * 2f).coerceAtLeast(1f), hStrip),
                                cornerRadius = CornerRadius(rBack, rBack),
                            )
                            val insetMid = 3.dp.toPx()
                            val dyMid = (-2.6).dp.toPx()
                            drawRoundRect(
                                color = stackMidFill.copy(alpha = 0.96f),
                                topLeft = Offset(insetMid, dyMid),
                                size = Size((size.width - insetMid * 2f).coerceAtLeast(1f), hStrip),
                                cornerRadius = CornerRadius(rMid, rMid),
                            )
                        },
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            shadowElevation = 5.dp.toPx()
                            shape = RoundedCornerShape(coverCornerDp)
                            clip = false
                        },
                    ) {
                        BookCover(
                            book = item.leadBook,
                            palette = palette,
                            width = cardWidthDp,
                            height = cardHeightDp,
                            cornerRadius = coverCornerDp,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Unified Apple iOS 26 batch Reading Status bottom sheet (shared by Shelf multi-select and Series multi-select):
 * - Header: `[×]` + centered `阅读状态`
 * - Center: Overlapped upright book covers ([SelectedBooksCoverDeck]) + compact status summary
 * - Bottom: Strictly borderless solid capsules:
 *   Row 1: symmetric `[ 重读 ]` | `[ 已读完 ]` (smart disabled states for pure-unread / pure-finished)
 *   Row 2: `[ 加入搁置 ]` / `[ 移出搁置 ]` (symmetric split when mixed)
 */
@Composable
internal fun BatchReadingStatusBottomSheet(
    visible: Boolean,
    selectedBooks: List<BookEntry>,
    previewItems: List<MergeSeriesPreviewItem>? = null,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    zIndex: Float = 62f,
    onDismiss: () -> Unit,
    onRestartReading: (Set<String>) -> Unit,
    onMarkFinished: (Set<String>) -> Unit,
    onSetShelved: (Set<String>, Boolean) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var retainedBooks by remember { mutableStateOf<List<BookEntry>>(emptyList()) }
    var retainedPreview by remember { mutableStateOf<List<MergeSeriesPreviewItem>>(emptyList()) }
    if (selectedBooks.isNotEmpty()) {
        retainedBooks = selectedBooks
        retainedPreview = previewItems?.takeIf { it.isNotEmpty() } ?: selectedBooks.map { book ->
            MergeSeriesPreviewItem(
                key = "status_book_${book.id}",
                title = book.title,
                leadBook = book,
                selectedVolumeCount = 1,
                isSeries = false,
            )
        }
    }
    val activeBooks = if (selectedBooks.isNotEmpty()) selectedBooks else retainedBooks
    val activePreview = if (selectedBooks.isNotEmpty()) {
        previewItems?.takeIf { it.isNotEmpty() } ?: selectedBooks.map { book ->
            MergeSeriesPreviewItem(
                key = "status_book_${book.id}",
                title = book.title,
                leadBook = book,
                selectedVolumeCount = 1,
                isSeries = false,
            )
        }
    } else {
        retainedPreview
    }

    InWindowVitroBottomSheet(
        visible = visible && activeBooks.isNotEmpty(),
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        bottomPadding = 12.dp,
        showGrabber = true,
        horizontalPadding = 18.dp,
        verticalPadding = 14.dp,
    ) {
        val isLight = palette.isLight
        val accent = if (isLight) lerpColor(palette.accentText, Color.Black, 0.14f) else palette.accentText
        val actionInk = if (isLight) lerpColor(accent, palette.text, 0.32f) else accent
        val neutralOrbBg = if (isLight) Color.White else Color(0xFF26272E).copy(alpha = 0.88f)
        val neutralSolidBg = if (isLight) SquartorSurfaces.InsetCardLight else SquartorSurfaces.InsetOrbDark
        val disabledBg = palette.text.copy(alpha = if (isLight) 0.06f else 0.09f)
        val disabledInk = palette.text.copy(alpha = 0.34f)
        val accentSoftBg = actionInk.copy(alpha = if (isLight) 0.11f else 0.16f)

        val totalCount = activeBooks.size
        val finishedCount = activeBooks.count { it.isFinished }
        val unreadCount = activeBooks.count { !it.isFinished && it.progress <= 0.0 && it.lastReadAtMillis == null }
        val readingCount = (totalCount - finishedCount - unreadCount).coerceAtLeast(0)
        val shelvedCount = activeBooks.count { it.isShelved }

        val canRestart = activeBooks.any { it.isFinished || it.progress > 0.0 || it.lastReadAtMillis != null }
        val canMarkFinished = activeBooks.any { !it.isFinished }
        val allShelved = totalCount > 0 && shelvedCount == totalCount
        val mixedShelved = shelvedCount in 1 until totalCount

        val summaryText = remember(totalCount, finishedCount, readingCount, unreadCount, shelvedCount) {
            buildList {
                add("已选 $totalCount 本")
                if (finishedCount > 0) add("$finishedCount 本已读完")
                if (readingCount > 0) add("$readingCount 本在读")
                if (unreadCount > 0) add("$unreadCount 本未读")
                if (shelvedCount > 0) add("$shelvedCount 本已搁置")
            }.joinToString(" · ")
        }
        val targetIds = remember(activeBooks) { activeBooks.map { it.id }.toSet() }

        // Header: [×]   阅读状态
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
                    imageVector = SquartorIcons.Close,
                    contentDescription = "取消",
                    tint = palette.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp),
                )
            }

            Text(
                text = "阅读状态",
                color = palette.text,
                style = opticalCenteredButtonTextStyle(17.sp, FontWeight.Bold),
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        // Overlapped Cover Deck + Compact Summary
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (activePreview.isNotEmpty()) {
                SelectedBooksCoverDeck(
                    items = activePreview,
                    palette = palette,
                )
            }
            Text(
                text = summaryText,
                color = palette.text.copy(alpha = if (isLight) 0.56f else 0.64f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Row 1: Symmetric [ 重读 ] | [ 已读完 ]
        val pillShape = CircleShape
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .glassPressable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRestartReading(targetIds)
                            onDismiss()
                        },
                        shape = pillShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = canRestart,
                        isDarkSurface = !isLight,
                    )
                    .clip(pillShape)
                    .background(if (canRestart) neutralSolidBg else disabledBg)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = SquartorIcons.Replay,
                    contentDescription = null,
                    tint = if (canRestart) palette.text else disabledInk,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "重读",
                    color = if (canRestart) palette.text else disabledInk,
                    style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .glassPressable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onMarkFinished(targetIds)
                            onDismiss()
                        },
                        shape = pillShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = canMarkFinished,
                        isDarkSurface = !isLight,
                    )
                    .clip(pillShape)
                    .background(
                        if (canMarkFinished) {
                            palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
                        } else {
                            disabledBg
                        },
                    )
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = SquartorIcons.Check,
                    contentDescription = null,
                    tint = if (canMarkFinished) Color.White else disabledInk,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "已读完",
                    color = if (canMarkFinished) Color.White else disabledInk,
                    style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        // Row 2: Shelve control (full-width when uniform; symmetric split when mixed)
        Spacer(modifier = Modifier.height(10.dp))
        if (mixedShelved) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetShelved(targetIds, false)
                                onDismiss()
                            },
                            shape = pillShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !isLight,
                        )
                        .clip(pillShape)
                        .background(accentSoftBg)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = SquartorIcons.Unarchive,
                        contentDescription = null,
                        tint = actionInk,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "移出搁置",
                        color = actionInk,
                        style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetShelved(targetIds, true)
                                onDismiss()
                            },
                            shape = pillShape,
                            tier = GlassPressTier.CapsuleItem,
                            isDarkSurface = !isLight,
                        )
                        .clip(pillShape)
                        .background(neutralSolidBg)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = SquartorIcons.Archive,
                        contentDescription = null,
                        tint = palette.text,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "加入搁置",
                        color = palette.text,
                        style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        } else {
            val shelveBg = if (allShelved) accentSoftBg else neutralSolidBg
            val shelveInk = if (allShelved) actionInk else palette.text
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .glassPressable(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSetShelved(targetIds, !allShelved)
                            onDismiss()
                        },
                        shape = pillShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = !isLight,
                    )
                    .clip(pillShape)
                    .background(shelveBg)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = if (allShelved) SquartorIcons.Unarchive else SquartorIcons.Archive,
                    contentDescription = null,
                    tint = shelveInk,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (allShelved) "移出搁置" else "加入搁置",
                    color = shelveInk,
                    style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
        val cloudActions = com.squartor.reader.ui.glass.LocalCloudBookActions.current
        if (cloudActions != null && cloudActions.isConfigured()) {
            val uploadableIds = remember(activeBooks) {
                activeBooks
                    .filter { it.isLocalFileFormat && !it.isCloudOnly && it.cloudBlobKey.isNullOrBlank() }
                    .mapTo(LinkedHashSet()) { it.id }
            }
            val downloadableIds = remember(activeBooks) {
                activeBooks
                    .filter { it.isCloudOnly && !it.cloudBlobKey.isNullOrBlank() }
                    .mapTo(LinkedHashSet()) { it.id }
            }
            val evictableIds = remember(activeBooks) {
                activeBooks
                    .filter { it.isLocalFileFormat && !it.isCloudOnly && !it.cloudBlobKey.isNullOrBlank() }
                    .mapTo(LinkedHashSet()) { it.id }
            }
            if (uploadableIds.isNotEmpty() || downloadableIds.isNotEmpty() || evictableIds.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (uploadableIds.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .glassPressable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        cloudActions.onUploadBooks(uploadableIds)
                                        onDismiss()
                                    },
                                    shape = pillShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = !isLight,
                                )
                                .clip(pillShape)
                                .background(accentSoftBg)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = SquartorIcons.CloudUpload,
                                contentDescription = null,
                                tint = actionInk,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "上传至云端",
                                color = actionInk,
                                style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                                maxLines = 1,
                            )
                        }
                    }
                    if (downloadableIds.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .glassPressable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        cloudActions.onDownloadBooks(downloadableIds)
                                        onDismiss()
                                    },
                                    shape = pillShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = !isLight,
                                )
                                .clip(pillShape)
                                .background(accentSoftBg)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = SquartorIcons.CloudDownload,
                                contentDescription = null,
                                tint = actionInk,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "下载本地",
                                color = actionInk,
                                style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                                maxLines = 1,
                            )
                        }
                    }
                    if (evictableIds.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .glassPressable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        cloudActions.onEvictLocalCopies(evictableIds)
                                        onDismiss()
                                    },
                                    shape = pillShape,
                                    tier = GlassPressTier.CapsuleItem,
                                    isDarkSurface = !isLight,
                                )
                                .clip(pillShape)
                                .background(neutralSolidBg)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = SquartorIcons.CloudSync,
                                contentDescription = null,
                                tint = palette.text,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (uploadableIds.isEmpty() && downloadableIds.isEmpty()) {
                                    "仅删本地保留云端"
                                } else {
                                    "仅删本地"
                                },
                                color = palette.text,
                                style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
    }
}

