package com.squartor.reader.ui.screens

import com.squartor.reader.ui.icons.SquartorIcons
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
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
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.VitroGlassMorphingPanel
import com.squartor.reader.ui.glass.glassPressable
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
                            color = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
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

/**
 * 悬浮液态玻璃形变「编辑书籍信息」面板：
 * - 用于系列弹窗内从长按菜单列表直接形变为窗口（1:1 复刻重命名书架形变动效）；
 * - 复用与 [BookMetaEditBottomSheet] 完全同源的封面更换、书名/作者编辑与完结/重读表单逻辑。
 */
@Composable
internal fun BookMetaEditMorphingPanel(
    visible: Boolean,
    book: BookEntry?,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    anchorBoundsInRoot: Rect?,
    anchorCornerDp: Dp = 24.dp,
    anchorContent: (@Composable () -> Unit)? = null,
    onPresentingChanged: ((Boolean) -> Unit)? = null,
    onOrbVisibilityChanged: ((Float) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (bookId: String, title: String, author: String, coverFile: File?) -> Unit,
    onRestartReading: ((String) -> Unit)? = null,
    onMarkBookFinished: ((String) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val readingStyle = LocalReadingStyle.current
    val keyboard = LocalSoftwareKeyboardController.current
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
    val anchorTint = remember(isLight, readingStyle.glassBlurLevel) {
        resolveChromeAnchorTint(
            isDark = !isLight,
            blurLevel = readingStyle.glassBlurLevel,
        )
    }

    var lastEditingBook by remember { mutableStateOf<BookEntry?>(null) }
    if (book != null) {
        lastEditingBook = book
    }
    val state = rememberBookMetaEditFormState(book = lastEditingBook, visible = visible)
    LaunchedEffect(visible) {
        if (!visible) {
            keyboard?.hide()
        }
    }
    val dismissEdit: () -> Unit = {
        keyboard?.hide()
        state.discardPickedCover()
        onDismiss()
    }

    VitroGlassMorphingPanel(
        visible = visible && lastEditingBook != null,
        anchorBoundsInRoot = anchorBoundsInRoot,
        palette = palette,
        onDismiss = dismissEdit,
        backdrop = backdrop,
        width = panelWidthDp,
        horizontalMarginDp = 20.dp,
        anchorCornerDp = anchorCornerDp,
        panelCornerDp = 28.dp,
        anchorContent = anchorContent,
        tintOverride = panelTintOverride,
        anchorTintOverride = anchorTint,
        scrimAlpha = if (isLight) 0.16f else 0.36f,
        onPresentingChanged = onPresentingChanged,
        onOrbVisibilityChanged = onOrbVisibilityChanged,
    ) {
        lastEditingBook?.let { target ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BookMetaEditFormBody(
                    target = target,
                    state = state,
                    palette = palette,
                    compactMorph = true,
                    onDismiss = dismissEdit,
                    onSave = { id, title, author, cover ->
                        keyboard?.hide()
                        onSave(id, title, author, cover)
                    },
                    onRestartReading = onRestartReading,
                    onMarkBookFinished = onMarkBookFinished,
                )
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
    onRestartReading: ((String) -> Unit)? = null,
    onMarkBookFinished: ((String) -> Unit)? = null,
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
                onRestartReading = onRestartReading,
                onMarkBookFinished = onMarkBookFinished,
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
    onRestartReading: ((String) -> Unit)? = null,
    onMarkBookFinished: ((String) -> Unit)? = null,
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
                color = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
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
                    .border(1.5.dp, if (isLight) Color.White else Color(0xFF1E2028), CircleShape)
                    .clickable(onClick = launchCoverPicker),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = SquartorIcons.PhotoCamera,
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
    if (target.isFinished && onRestartReading != null) {
        if (!compactMorph) Spacer(modifier = Modifier.height(4.dp))
        val restartShape = RoundedCornerShape(fieldCorner)
        val actionInk = if (isLight) lerpColor(accent, palette.text, 0.32f) else accent
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = fieldMinH)
                .glassPressable(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        state.discardPickedCover()
                        onRestartReading(target.id)
                        onDismiss()
                    },
                    shape = restartShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = !isLight,
                )
                .clip(restartShape)
                .background(
                    if (isLight) Color.White else Color(0xFF242428),
                )
                .border(
                    width = 0.8.dp,
                    color = actionInk.copy(alpha = if (isLight) 0.42f else 0.50f),
                    shape = restartShape,
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = SquartorIcons.Replay,
                contentDescription = null,
                tint = actionInk,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "重新阅读（清空已读完并回到第 1 页）",
                color = actionInk,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    } else if (!target.isFinished && onMarkBookFinished != null) {
        if (!compactMorph) Spacer(modifier = Modifier.height(4.dp))
        val markFinishedShape = RoundedCornerShape(fieldCorner)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = fieldMinH)
                .glassPressable(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        state.discardPickedCover()
                        onMarkBookFinished(target.id)
                        onDismiss()
                    },
                    shape = markFinishedShape,
                    tier = GlassPressTier.CapsuleItem,
                    isDarkSurface = !isLight,
                )
                .clip(markFinishedShape)
                .background(
                    palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f),
                )
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = SquartorIcons.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(17.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "标注为已读完",
                color = Color.White,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
    if (!compactMorph) Spacer(modifier = Modifier.height(2.dp))
}

