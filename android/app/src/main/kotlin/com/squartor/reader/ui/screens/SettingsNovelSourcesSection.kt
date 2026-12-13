package com.squartor.reader.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassToggle
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.VitroGlassPopoverItem
import com.squartor.reader.ui.glass.VitroGlassPopoverMenu
import kotlinx.coroutines.launch
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Installed Light Novel sources list hosted inside the `已安装书源` secondary subpage under
 * the `轻小说` segment (1:1 visual parity with installed Comic sources: green dot `已登录`,
 * `[···]` Liquid Glass popover, and `Ios27GlassToggle`).
 */
@Composable
internal fun SettingsNovelInstalledSourcesContent(
    repo: LegadoSourceRepository,
    sources: List<LegadoBookSource>,
    loginStateVersion: Int,
    reorderMode: Boolean = false,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onOpenLogin: (LegadoBookSource) -> Unit,
    onEditUrl: (LegadoBookSource) -> Unit,
    onRemoveSource: (LegadoBookSource) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    val powerSave = LocalPowerSaveMode.current
    val emeraldCol = if (isDark) Color(0xFF7AD4A6) else Color(0xFF1E9B63)

    var menuTargetSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    var menuLastSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    if (menuTargetSource != null) {
        menuLastSource = menuTargetSource
    }
    var menuAnchorRect by remember { mutableStateOf(Rect.Zero) }
    var menuOrbVisibility by remember { mutableFloatStateOf(1f) }
    var removingNovelUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    val novelRemoveScope = androidx.compose.runtime.rememberCoroutineScope()
    val activeMenuOwnerUrl = (menuTargetSource ?: menuLastSource)?.bookSourceUrl

    IosSettingsSection(
        header = "已安装（${sources.size}）",
        footer = if (sources.isNotEmpty()) "点击书源行或「···」展开账号管理、源地址与移除" else null,
        palette = palette,
    ) {
        if (sources.isEmpty()) {
            Text(
                text = "尚未安装轻小说书源。请前往「书源仓库与获取」切换至轻小说粘贴 Legado .json 链接，或直接导入本地 .json 文件。",
                color = palette.muted,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        } else {
            sources.forEachIndexed { idx, src ->
                androidx.compose.runtime.key(src.bookSourceUrl) {
                var rowHeightPx by remember { mutableFloatStateOf(0f) }
                var prevRowIndex by remember { androidx.compose.runtime.mutableIntStateOf(idx) }
                val swapOffsetY = remember { Animatable(0f) }
                LaunchedEffect(idx) {
                    val delta = prevRowIndex - idx
                    prevRowIndex = idx
                    if (delta != 0 && rowHeightPx > 1f && !powerSave) {
                        swapOffsetY.snapTo(delta * rowHeightPx)
                        swapOffsetY.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = 460f,
                                visibilityThreshold = 0.5f,
                            ),
                        )
                    } else {
                        swapOffsetY.snapTo(0f)
                    }
                }
                androidx.compose.animation.AnimatedVisibility(
                    visible = src.bookSourceUrl !in removingNovelUrls,
                    enter = androidx.compose.animation.EnterTransition.None,
                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                    modifier = Modifier
                        .zIndex(if (kotlin.math.abs(swapOffsetY.value) > 1f) 2f else 0f)
                        .graphicsLayer { translationY = swapOffsetY.value }
                        .onSizeChanged { sz ->
                            if (sz.height > 0) rowHeightPx = sz.height.toFloat()
                        },
                ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                if (idx > 0) SettingsRowDivider(palette)
                val isLoggedIn = remember(src.bookSourceUrl, loginStateVersion, sources) {
                    repo.hasSavedLoginState(src.bookSourceUrl)
                }
                var rowMoreAnchor by remember(src.bookSourceUrl) { mutableStateOf(Rect.Zero) }
                val isMenuOwner = activeMenuOwnerUrl == src.bookSourceUrl
                val rowOrbVisibility by rememberUpdatedState(if (isMenuOwner) menuOrbVisibility else 1f)
                val rowOrbLandScale = remember(src.bookSourceUrl) { Animatable(1f) }
                LaunchedEffect(src.bookSourceUrl, powerSave) {
                    var armed = false
                    snapshotFlow { rowOrbVisibility < 0.15f }
                        .distinctUntilChanged()
                        .collect { hidden ->
                            if (hidden) {
                                armed = true
                            } else if (armed) {
                                armed = false
                                if (!powerSave) {
                                    rowOrbLandScale.snapTo(0.84f)
                                    rowOrbLandScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(dampingRatio = 0.36f, stiffness = 460f),
                                        initialVelocity = 1.6f,
                                    )
                                }
                            }
                        }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 60.dp)
                        .glassPressable(
                            enabled = !reorderMode,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                menuAnchorRect = rowMoreAnchor
                                menuTargetSource = src
                            },
                            shape = RoundedCornerShape(0.dp),
                            tier = GlassPressTier.Row,
                            isDarkSurface = isDark,
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = src.bookSourceName,
                            color = palette.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val caps = buildList {
                            if (src.bookSourceGroup.isNotBlank()) add(src.bookSourceGroup)
                            if (src.hasExplore) add("发现")
                            if (src.hasSearch) add("搜索")
                        }.joinToString(" · ").ifBlank { src.bookSourceUrl.substringAfter("://").trimEnd('/') }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(
                                text = caps,
                                color = palette.muted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isLoggedIn) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(emeraldCol),
                                )
                                Text(
                                    text = "已登录",
                                    color = emeraldCol,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            } else if (src.hasLoginConfig) {
                                Text(
                                    text = "· 未登录",
                                    color = palette.muted.copy(alpha = 0.8f),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    androidx.compose.animation.AnimatedContent(
                        targetState = reorderMode,
                        transitionSpec = {
                            (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(180, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { if (targetState) it / 4 else -it / 4 })
                                .togetherWith(
                                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120, easing = androidx.compose.animation.core.FastOutSlowInEasing)) +
                                        androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(120, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { if (targetState) -it / 4 else it / 4 },
                                )
                        },
                        label = "novelSourceReorderTrailing",
                    ) { inReorder ->
                    if (inReorder) {
                        val canMoveUp = idx > 0
                        val canMoveDown = idx < sources.lastIndex
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .glassPressable(
                                        enabled = canMoveUp,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            repo.moveSource(src.bookSourceUrl, -1)
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.Orb,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(palette.text.copy(alpha = if (canMoveUp) (if (isDark) 0.10f else 0.07f) else 0.03f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "上移",
                                    tint = if (canMoveUp) palette.text else palette.muted.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .glassPressable(
                                        enabled = canMoveDown,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            repo.moveSource(src.bookSourceUrl, 1)
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.Orb,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(palette.text.copy(alpha = if (canMoveDown) (if (isDark) 0.10f else 0.07f) else 0.03f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "下移",
                                    tint = if (canMoveDown) palette.text else palette.muted.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(30.dp)
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached) rowMoreAnchor = coords.boundsInRoot()
                                    }
                                    .graphicsLayer {
                                        alpha = rowOrbVisibility.coerceIn(0f, 1f)
                                        val s = rowOrbLandScale.value
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .glassPressable(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            menuAnchorRect = rowMoreAnchor
                                            menuTargetSource = src
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.Orb,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(palette.text.copy(alpha = if (isDark) 0.07f else 0.055f)),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreHoriz,
                                    contentDescription = "书源操作",
                                    tint = palette.muted,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            Ios27GlassToggle(
                                checked = src.enabled,
                                onCheckedChange = { checked ->
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    repo.toggleSourceEnabled(src.bookSourceUrl, checked)
                                },
                                palette = rememberSettingsAccentPalette(palette),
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

    val popoverSrc = menuTargetSource ?: menuLastSource
    val popoverSrcLoggedIn = remember(popoverSrc?.bookSourceUrl, loginStateVersion, sources) {
        popoverSrc != null && repo.hasSavedLoginState(popoverSrc.bookSourceUrl)
    }
    val popoverItems = remember(popoverSrc, popoverSrcLoggedIn, sources) {
        val s = popoverSrc ?: return@remember emptyList()
        val sIdx = sources.indexOfFirst { it.bookSourceUrl == s.bookSourceUrl }
        buildList {
            if (sIdx > 0) {
                add(
                    VitroGlassPopoverItem(
                        label = "上移",
                        icon = Icons.Rounded.KeyboardArrowUp,
                        onClick = { repo.moveSource(s.bookSourceUrl, -1) },
                    ),
                )
            }
            if (sIdx in 0 until sources.lastIndex) {
                add(
                    VitroGlassPopoverItem(
                        label = "下移",
                        icon = Icons.Rounded.KeyboardArrowDown,
                        onClick = { repo.moveSource(s.bookSourceUrl, 1) },
                    ),
                )
            }
            add(
                VitroGlassPopoverItem(
                    label = if (popoverSrcLoggedIn) "账号管理" else "登录账号",
                    icon = if (popoverSrcLoggedIn) Icons.Rounded.Person else Icons.AutoMirrored.Rounded.Login,
                    onClick = { onOpenLogin(s) },
                ),
            )
            add(
                VitroGlassPopoverItem(
                    label = "修改源地址",
                    icon = Icons.Rounded.Edit,
                    onClick = { onEditUrl(s) },
                ),
            )
            add(
                VitroGlassPopoverItem(
                    label = "移除书源",
                    icon = Icons.Rounded.DeleteOutline,
                    tint = Color(0xFFE5484D),
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        novelRemoveScope.launch {
                            removingNovelUrls = removingNovelUrls + s.bookSourceUrl
                            kotlinx.coroutines.delay(240L)
                            onRemoveSource(s)
                            removingNovelUrls = removingNovelUrls - s.bookSourceUrl
                        }
                    },
                ),
            )
        }
    }
    VitroGlassPopoverMenu(
        visible = menuTargetSource != null,
        anchorBoundsInRoot = menuAnchorRect,
        items = popoverItems,
        palette = palette,
        onDismiss = { menuTargetSource = null },
        backdrop = backdrop,
        width = 176.dp,
        anchorCornerDp = 15.dp,
        anchorIcon = Icons.Rounded.MoreHoriz,
        anchorIconSize = 17.dp,
        onOrbVisibilityChanged = { menuOrbVisibility = it },
    )
}

/**
 * Light Novel repositories & Legado JSON import panel hosted inside the `书源仓库与获取` secondary
 * subpage under the `轻小说` segment (1:1 visual parity with Comic `书源仓库与获取`: floating
 * borderless URL/JSON pill input on canvas + flat single-layer subscribed repo list + local `.json` import).
 */
@Composable
internal fun SettingsNovelReposAndImportContent(
    repoUrls: List<String>,
    sourcesCount: Int,
    enabledCount: Int,
    urlOrJsonInput: String,
    onUrlOrJsonInputChange: (String) -> Unit,
    busyMessage: String?,
    statusMessage: String?,
    statusIsError: Boolean,
    palette: AppPalette,
    onSubmitUrlOrJson: (String) -> Unit,
    onRemoveRepoUrl: (String) -> Unit,
    onPickLocalJson: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    val accent = if (palette.isLight) palette.primary else palette.primarySoft
    val rimCol = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f)

    // Floating borderless URL / JSON input capsule directly on canvas (1:1 with Comic Repos subpage)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
                .clip(CircleShape)
                .background(if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.05f))
                .border(0.6.dp, rimCol, CircleShape)
                .padding(horizontal = 15.dp),
        ) {
            if (urlOrJsonInput.isEmpty()) {
                Text(
                    text = "粘贴 Legado .json 链接或 JSON 文本",
                    color = palette.muted.copy(alpha = 0.65f),
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = urlOrJsonInput,
                onValueChange = onUrlOrJsonInputChange,
                singleLine = true,
                textStyle = TextStyle(color = palette.text, fontSize = 13.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val canSubmit = urlOrJsonInput.isNotBlank() && busyMessage == null
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(42.dp)
                .glassPressable(
                    onClick = { onSubmitUrlOrJson(urlOrJsonInput) },
                    shape = CircleShape,
                    tier = GlassPressTier.CapsuleItem,
                    enabled = canSubmit,
                    isDarkSurface = isDark,
                )
                .clip(CircleShape)
                .background(
                    if (canSubmit) accent.copy(alpha = if (isDark) 0.22f else 0.14f)
                    else palette.text.copy(alpha = if (isDark) 0.06f else 0.04f),
                )
                .border(0.6.dp, if (canSubmit) accent.copy(alpha = 0.36f) else rimCol, CircleShape)
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = "导入",
                color = if (canSubmit) accent else palette.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }

    if (busyMessage != null || !statusMessage.isNullOrBlank()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        ) {
            if (busyMessage != null) {
                CircularProgressIndicator(
                    color = accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = busyMessage ?: statusMessage.orEmpty(),
                color = if (statusIsError && busyMessage == null) Color(0xFFE5484D) else accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    IosSettingsSection(
        header = "轻小说书源订阅（${repoUrls.size}）",
        footer = "支持粘贴公开的 Legado .json 书源链接、直接粘贴 JSON 文本，或导入本地 .json 文件；应用本身不内置任何书源链接。",
        palette = palette,
    ) {
        if (repoUrls.isEmpty()) {
            Text(
                text = "暂未订阅轻小说书源链接，可在上方粘贴 Legado .json 链接或直接导入本地 .json 文件。",
                color = palette.muted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        } else {
            repoUrls.forEachIndexed { idx, savedUrl ->
                if (idx > 0) SettingsRowDivider(palette)
                val displayHost = savedUrl.substringAfter("://").substringBefore('/').ifBlank { savedUrl }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .glassPressable(
                            onClick = { onSubmitUrlOrJson(savedUrl) },
                            shape = RoundedCornerShape(0.dp),
                            tier = GlassPressTier.Row,
                            enabled = busyMessage == null,
                            isDarkSurface = isDark,
                        )
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = displayHost,
                            color = palette.text,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = savedUrl,
                            color = palette.muted,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "重新同步",
                        tint = palette.muted,
                        modifier = Modifier.size(16.dp),
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "移除订阅",
                        tint = palette.muted.copy(alpha = 0.78f),
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onRemoveRepoUrl(savedUrl) },
                    )
                }
            }
        }
        SettingsRowDivider(palette)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .glassPressable(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPickLocalJson()
                    },
                    shape = RoundedCornerShape(0.dp),
                    tier = GlassPressTier.Row,
                    enabled = busyMessage == null,
                    isDarkSurface = isDark,
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(
                text = "从本地导入 .json 书源",
                color = palette.text,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$enabledCount/$sourcesCount 启用",
                color = palette.muted,
                fontSize = 12.5.sp,
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = palette.muted.copy(alpha = 0.62f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Root-mounted Liquid Glass sheets for Light Novel source login & domain editing so they always
 * sit above the morphed secondary subpages with full backdrop refraction.
 */
@Composable
internal fun SettingsNovelSourceModalsHost(
    repo: LegadoSourceRepository,
    loginTargetSource: LegadoBookSource?,
    editUrlTargetSource: LegadoBookSource?,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onSourceUrlUpdated: (LegadoBookSource) -> Unit,
    onLoginSuccess: (String) -> Unit,
    onLoginStateCleared: () -> Unit,
    onDismissLogin: () -> Unit,
    onSaveEditedUrl: (LegadoBookSource, String) -> Unit,
    onDismissEditUrl: () -> Unit,
) {
    LegadoSourceLoginDialog(
        visible = loginTargetSource != null,
        source = loginTargetSource,
        repo = repo,
        palette = palette,
        backdrop = backdrop,
        onSourceUrlUpdated = onSourceUrlUpdated,
        onLoginSuccess = onLoginSuccess,
        onLoginStateCleared = onLoginStateCleared,
        onDismiss = onDismissLogin,
    )

    LegadoSourceUrlEditSheet(
        visible = editUrlTargetSource != null,
        source = editUrlTargetSource,
        palette = palette,
        backdrop = backdrop,
        onSave = onSaveEditedUrl,
        onDismiss = onDismissEditUrl,
    )
}

@Composable
private fun LegadoSourceUrlEditSheet(
    visible: Boolean,
    source: LegadoBookSource?,
    palette: AppPalette,
    backdrop: io.github.itshedimisawi.vitro.GlassBackdrop?,
    onSave: (LegadoBookSource, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val accent = if (isLight) palette.primary else palette.primarySoft
    val fieldBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
    val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
    var retained by remember { mutableStateOf<LegadoBookSource?>(null) }
    if (source != null) retained = source
    val target = source ?: retained
    var urlDraft by remember(target?.bookSourceUrl, visible) {
        mutableStateOf(target?.bookSourceUrl.orEmpty())
    }
    var focused by remember { mutableStateOf(false) }
    val canSave = target != null && urlDraft.trim().let {
        (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) && it.length > 10
    }
    val sheetFrostTint = remember(isLight) {
        if (isLight) Color(0xFFF6F7FB).copy(alpha = 0.86f) else Color(0xFF151822).copy(alpha = 0.82f)
    }

    InWindowVitroBottomSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 75f,
        bottomPadding = 14.dp,
        showGrabber = true,
        horizontalPadding = 16.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = backdrop == null,
        tintOverride = if (backdrop != null) sheetFrostTint else Color.Unspecified,
    ) {
        val active = target ?: return@InWindowVitroBottomSheet
        val saveBg by animateColorAsState(
            targetValue = if (canSave) {
                palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
            } else {
                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
            },
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "editSourceUrlSaveBg",
        )
        val saveInk by animateColorAsState(
            targetValue = if (canSave) Color.White else palette.text.copy(alpha = 0.36f),
            animationSpec = tween(220, easing = FastOutSlowInEasing),
            label = "editSourceUrlSaveInk",
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .glassPressable(
                        onClick = onDismiss,
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(neutralOrbBg),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "关闭",
                    tint = palette.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = "修改源地址",
                color = palette.text,
                style = opticalCenteredButtonTextStyle(16.5.sp, FontWeight.Bold),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(34.dp)
                    .glassPressable(
                        onClick = {
                            if (canSave) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSave(active, urlDraft.trim())
                            }
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = canSave,
                        isDarkSurface = isDark,
                    )
                    .clip(CircleShape)
                    .background(saveBg)
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = "保存",
                    color = saveInk,
                    style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }

        Text(
            text = "为「${active.bookSourceName}」指定可用镜像域名（http:// 或 https:// 开头），保存后将自动同步替换规则、请求头与已收藏书籍中的旧域名。",
            color = palette.muted,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(horizontal = 2.dp),
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(fieldBg)
                .then(
                    if (focused) {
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
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f),
            ) {
                if (urlDraft.isEmpty()) {
                    Text(
                        text = "https://example.com",
                        color = palette.muted.copy(alpha = 0.56f),
                        fontSize = 14.5.sp,
                        maxLines = 1,
                    )
                }
                BasicTextField(
                    value = urlDraft,
                    onValueChange = { urlDraft = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = palette.text,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (canSave) onSave(active, urlDraft.trim())
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                )
            }
            if (urlDraft.isNotEmpty()) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { urlDraft = "" },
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
    }
}
