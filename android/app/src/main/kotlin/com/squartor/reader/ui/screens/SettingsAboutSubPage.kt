package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.squartor.reader.R
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.ui.components.PredictiveBackSubpageHost
import com.squartor.reader.ui.components.computeUnderlyingParallaxScrimAlpha
import com.squartor.reader.ui.components.computeUnderlyingParallaxTranslationX
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ScrollEdgeTokens
import com.squartor.reader.ui.glass.glassSceneBackdrop
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.rememberGlassSceneBackdrop
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.glass.scrollEdgeVeil
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorTypography.tabularNumbers
import com.squartor.reader.ui.theme.SquartorZLayer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 「关于 SQuartor」子页（统一 `SubPageScaffold` + L1-Tonal 单轨 + Option B 水平 Push 三级页）：
 * - 居中品牌标识卡（图标 + `SQuartor` + 版本徽章）+ 双等宽动作按钮；
 * - 3 组 L1-Tonal 分组卡（源码/反馈、自动更新/性能实验室/日志与配置、开源许可）；
 * - 更新下载面板迁至 `LiquidGlassSheet` + 0 描边 L1-Inset 卡片 + 安全 `scrollEdgeVeil`（无 `Offscreen + DstIn`）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutSubPage(
    palette: AppPalette,
    bookCount: Int = 0,
    onApplyImportedStyle: ((ReadingStyle) -> Unit)? = null,
    onBack: () -> Unit,
    onNestedChildActiveChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val style = LocalReadingStyle.current
    val canvasBg = iosSettingsCanvasBackground(palette)
    val isLight = palette.isLight
    val accentColor = resolveAppleSolidAccentFill(palette, !isLight)
    val crispAccentInk = resolveAppleCrispAccentInk(palette, !isLight)

    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)

    val aboutVersionName = remember(context) {
        com.squartor.reader.resolveAppVersionName(context)
    }
    val aboutVersionCode = remember(context) {
        resolveAppVersionCode(context)
    }
    val materialShortLabel = "液态光学"
    val brandTitle = remember(crispAccentInk, palette.text) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = crispAccentInk)) {
                append("SQ")
            }
            withStyle(SpanStyle(color = palette.text)) {
                append("uartor")
            }
        }
    }

    var feedbackBanner by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(feedbackBanner) {
        if (feedbackBanner != null) {
            delay(2500L)
            feedbackBanner = null
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            cleanupStaleUpdateApks(context)
        }
    }

    var updatePillState by remember { mutableStateOf(UpdatePillState.Idle) }
    LaunchedEffect(updatePillState) {
        if (updatePillState == UpdatePillState.UpToDate) {
            delay(2400L)
            updatePillState = UpdatePillState.Idle
        }
    }

    var activeChild by remember { mutableStateOf<AboutChildPage?>(null) }
    var retainedChild by remember { mutableStateOf<AboutChildPage?>(null) }
    val childPresenceState = remember { mutableFloatStateOf(0f) }

    fun openChildPage(child: AboutChildPage) {
        retainedChild = child
        activeChild = child
    }

    var updateSheetResult by remember { mutableStateOf<AboutUpdateCheckResult?>(null) }
    var changelogEntries by remember { mutableStateOf(BuiltInReleaseNotes) }
    var isFetchingChangelog by remember { mutableStateOf(false) }

    // Only active L3 children or open modal sheets own Back above L2; never disable L2's
    // predictive back during L3's exit tail (retainedChild != null), and publish synchronously
    // via SideEffect to eliminate any frame gap between child dismiss and L2 back re-enable.
    val hasNestedChild = activeChild != null || updateSheetResult != null
    val latestOnNestedChildActiveChanged by rememberUpdatedState(onNestedChildActiveChanged)
    SideEffect {
        latestOnNestedChildActiveChanged(hasNestedChild)
    }
    DisposableEffect(Unit) {
        onDispose { latestOnNestedChildActiveChanged(false) }
    }

    BackHandler(enabled = updateSheetResult != null) {
        updateSheetResult = null
    }

    val exportDiagnosticLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val report = buildDiagnosticReport(
                            context = context,
                            versionName = aboutVersionName,
                            versionCode = aboutVersionCode,
                            isLight = isLight,
                            bookCount = bookCount,
                        )
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(report.toByteArray(Charsets.UTF_8))
                        } ?: error("无法打开输出流")
                        true
                    }.getOrDefault(false)
                }
                feedbackBanner = if (ok) "诊断日志已导出" else "导出诊断日志失败"
            }
        }
    }

    val exportSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        val payload = JSONObject().apply {
                            put("app", "SQuartor")
                            put("version", aboutVersionName)
                            put("exportedAt", Instant.now().toString())
                            put("style", style.toJson())
                        }.toString(2)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(payload.toByteArray(Charsets.UTF_8))
                        } ?: error("无法打开输出流")
                        true
                    }.getOrDefault(false)
                }
                feedbackBanner = if (ok) "设置配置已导出为 JSON" else "导出设置配置失败"
            }
        }
    }

    val importSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: return@runCatching null
                        val root = JSONObject(raw)
                        val styleJson = root.optJSONObject("style") ?: root
                        ReadingStyle.fromJson(styleJson)
                    }.getOrNull()
                }
                if (imported != null && onApplyImportedStyle != null) {
                    onApplyImportedStyle(imported)
                    feedbackBanner = "已导入并应用阅读与外观设置"
                } else {
                    feedbackBanner = "文件格式无效，请选择 SQuartor 导出的设置 JSON"
                }
            }
        }
    }

    val sheetPageBackdrop = rememberGlassSceneBackdrop()
    val useUpdateSheetBackdrop = updateSheetResult != null
    val resolvedSheetBackdrop = if (useUpdateSheetBackdrop) sheetPageBackdrop else null
    val badgeContainerColor = if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.08f)
    val badgeIconTint = settingsMonochromeIconTint(palette)
    val neutralTagBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.095f)

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (activeChild != null) Modifier.clearAndSetSemantics {} else Modifier)
                .drawWithContent {
                    val cp = childPresenceState.floatValue.coerceIn(0f, 1f)
                    if (cp < 0.999f) {
                        drawContent()
                        if (cp > 0.001f) {
                            val scrimA = computeUnderlyingParallaxScrimAlpha(
                                foregroundPresence = cp,
                                isLight = palette.isLight,
                            )
                            if (scrimA > 0.001f) {
                                drawRect(Color.Black.copy(alpha = scrimA))
                            }
                        }
                    }
                }
                .graphicsLayer {
                    val cp = childPresenceState.floatValue.coerceIn(0f, 1f)
                    translationX = if (cp > 0.001f) {
                        computeUnderlyingParallaxTranslationX(
                            widthPx = size.width,
                            foregroundPresence = cp,
                        )
                    } else {
                        0f
                    }
                }
                .then(if (useUpdateSheetBackdrop) Modifier.glassSceneBackdrop(sheetPageBackdrop) else Modifier)
                .background(canvasBg),
        ) {
            SubPageScaffold(
                title = "关于 SQuartor",
                palette = palette,
                onBack = onBack,
            ) {
                // Brand Identity Header Card
                SettingsTonalGroupCard(
                    palette = palette,
                    cornerRadius = SquartorRadius.SettingsGroup,
                    contentPadding = PaddingValues(SquartorSpacing.Md),
                ) {
                    val iconShape = RoundedCornerShape(16.dp)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Sm),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .settingsSolidRowPressFeedback(
                                    enabled = true,
                                    palette = palette,
                                    onClick = {
                                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        clipboard?.setPrimaryClip(
                                            ClipData.newPlainText(
                                                "SQuartor Version",
                                                "SQuartor v$aboutVersionName (Build $aboutVersionCode)",
                                            ),
                                        )
                                        feedbackBanner = "已复制版本信息 v$aboutVersionName (Build $aboutVersionCode)"
                                    },
                                )
                                .padding(SquartorSpacing.Xxs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(iconShape)
                                    .border(
                                        width = SquartorSurfaces.HairlineWidth,
                                        color = SquartorSurfaces.hairline(isLight),
                                        shape = iconShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.ic_squartor_about_icon),
                                    contentDescription = "SQuartor 应用图标",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = brandTitle,
                                    style = SquartorTypography.TopBarTitle,
                                    maxLines = 1,
                                )
                                Text(
                                    text = "v$aboutVersionName (Build $aboutVersionCode) · 本地轻阅读器",
                                    color = palette.muted,
                                    style = SquartorTypography.Caption.tabularNumbers(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(SquartorDimensions.MinTouchTarget)
                                    .clip(CircleShape)
                                    .background(badgeContainerColor, CircleShape)
                                    .settingsSolidRowPressFeedback(
                                        enabled = updatePillState != UpdatePillState.Checking,
                                        palette = palette,
                                        tintOnPress = false,
                                        onClick = {
                                            updatePillState = UpdatePillState.Checking
                                            scope.launch {
                                                val result = withContext(Dispatchers.IO) {
                                                    fetchLatestGithubRelease(aboutVersionName)
                                                }
                                                if (result.errorMessage == null && !result.hasUpdate) {
                                                    updatePillState = UpdatePillState.UpToDate
                                                } else {
                                                    updatePillState = UpdatePillState.Idle
                                                    updateSheetResult = result
                                                }
                                            }
                                        },
                                        onLongClick = {
                                            updatePillState = UpdatePillState.Checking
                                            scope.launch {
                                                val result = withContext(Dispatchers.IO) {
                                                    fetchLatestGithubRelease(
                                                        currentVersion = aboutVersionName,
                                                        forceShowLatestAsUpdate = true,
                                                    )
                                                }
                                                updatePillState = UpdatePillState.Idle
                                                updateSheetResult = result
                                            }
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                AnimatedContent(
                                    targetState = updatePillState,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "aboutUpdatePill",
                                ) { state ->
                                    when (state) {
                                        UpdatePillState.Idle -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    imageVector = SquartorIcons.SystemUpdateAlt,
                                                    contentDescription = null,
                                                    tint = badgeIconTint,
                                                    modifier = Modifier.size(SquartorIconSizes.Inline),
                                                )
                                                Text(
                                                    text = "检查更新",
                                                    color = palette.text,
                                                    style = opticalCenteredButtonTextStyle(
                                                        SquartorTypography.Subhead.fontSize,
                                                        FontWeight.SemiBold,
                                                    ),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        UpdatePillState.Checking -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                LiquidGlassActivityIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    color = palette.accentText,
                                                )
                                                Text(
                                                    text = "正在检查...",
                                                    color = palette.muted,
                                                    style = opticalCenteredButtonTextStyle(
                                                        SquartorTypography.Subhead.fontSize,
                                                        FontWeight.SemiBold,
                                                    ),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        UpdatePillState.UpToDate -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                Icon(
                                                    imageVector = SquartorIcons.Check,
                                                    contentDescription = null,
                                                    tint = SquartorSurfaces.success(isLight),
                                                    modifier = Modifier.size(SquartorIconSizes.Inline),
                                                )
                                                Text(
                                                    text = "已是最新",
                                                    color = palette.text,
                                                    style = opticalCenteredButtonTextStyle(
                                                        SquartorTypography.Subhead.fontSize,
                                                        FontWeight.SemiBold,
                                                    ),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(SquartorDimensions.MinTouchTarget)
                                    .clip(CircleShape)
                                    .background(badgeContainerColor, CircleShape)
                                    .settingsSolidRowPressFeedback(
                                        enabled = true,
                                        palette = palette,
                                        tintOnPress = false,
                                        onClick = {
                                            openChildPage(AboutChildPage.Changelog)
                                            if (!isFetchingChangelog) {
                                                isFetchingChangelog = true
                                                scope.launch {
                                                    val remote = withContext(Dispatchers.IO) {
                                                        fetchGithubReleaseHistory(aboutVersionName)
                                                    }
                                                    if (!remote.isNullOrEmpty()) {
                                                        changelogEntries = remote
                                                    }
                                                    isFetchingChangelog = false
                                                }
                                            }
                                        },
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.History,
                                        contentDescription = null,
                                        tint = badgeIconTint,
                                        modifier = Modifier.size(SquartorIconSizes.Inline),
                                    )
                                    Text(
                                        text = "更新日志",
                                        color = palette.text,
                                        style = opticalCenteredButtonTextStyle(
                                            SquartorTypography.Subhead.fontSize,
                                            FontWeight.SemiBold,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Group 1: Repository & Feedback
                SettingsTonalSection(
                    header = "项目与反馈",
                    palette = palette,
                ) {
                    AboutIconDetailRow(
                        icon = SquartorIcons.Code,
                        title = "项目源码",
                        badgeContainerColor = badgeContainerColor,
                        badgeIconTint = badgeIconTint,
                        palette = palette,
                        onClick = {
                            if (!openExternalUrl(context, SQUARTOR_GITHUB_REPO_URL)) {
                                feedbackBanner = "无法打开浏览器"
                            }
                        },
                    )
                    SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                    AboutIconDetailRow(
                        icon = SquartorIcons.BugReport,
                        title = "问题反馈",
                        badgeContainerColor = badgeContainerColor,
                        badgeIconTint = badgeIconTint,
                        palette = palette,
                        onClick = {
                            if (!openExternalUrl(context, SQUARTOR_GITHUB_ISSUES_URL)) {
                                feedbackBanner = "无法打开浏览器"
                            }
                        },
                    )
                }

                // Group 2: Updates, Render Lab & Diagnostics
                SettingsTonalSection(
                    header = "工具与诊断",
                    palette = palette,
                ) {
                    SettingsToggleRow(
                        title = "进入应用自动检测更新",
                        checked = style.autoCheckUpdatesOnStartup,
                        palette = palette,
                        onCheckedChange = { enabled ->
                            onApplyImportedStyle?.invoke(style.copy(autoCheckUpdatesOnStartup = enabled))
                        },
                    )
                    SettingsRowDivider(palette)
                    AboutIconDetailRow(
                        icon = SquartorIcons.Tune,
                        title = "渲染与性能实验室",
                        badgeContainerColor = badgeContainerColor,
                        badgeIconTint = badgeIconTint,
                        palette = palette,
                        onClick = { openChildPage(AboutChildPage.RenderPerfLab) },
                    )
                    SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                    AboutIconDetailRow(
                        icon = SquartorIcons.Description,
                        title = "日志与配置",
                        badgeContainerColor = badgeContainerColor,
                        badgeIconTint = badgeIconTint,
                        palette = palette,
                        onClick = { openChildPage(AboutChildPage.LogsAndConfig) },
                    )
                }

                // Group 3: Licenses
                SettingsTonalSection(
                    header = "致谢",
                    palette = palette,
                ) {
                    AboutIconDetailRow(
                        icon = SquartorIcons.MenuBook,
                        title = "引用库与开源许可",
                        badgeContainerColor = badgeContainerColor,
                        badgeIconTint = badgeIconTint,
                        palette = palette,
                        onClick = { openChildPage(AboutChildPage.Licenses) },
                    )
                }
            }
        }

        // Third-level child subpages (Option B: PredictiveBackSubpageHost)
        val childPageContent: @Composable (AboutChildPage) -> Unit = { childPage ->
            when (childPage) {
                AboutChildPage.Changelog -> {
                    SubPageScaffold(
                        title = "版本更新日志",
                        palette = palette,
                        onBack = { activeChild = null },
                    ) {
                        changelogEntries.forEachIndexed { idx, entry ->
                            SettingsTonalSection(
                                header = if (entry.date.isNotBlank()) "${entry.version} · ${entry.date}" else entry.version,
                                palette = palette,
                                contentPadding = PaddingValues(SquartorSpacing.Md),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(if (idx == 0) accentColor else neutralTagBg)
                                            .padding(horizontal = 10.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = if (idx == 0) "${entry.version} · 最新" else entry.version,
                                            color = if (idx == 0) {
                                                com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(accentColor)
                                            } else {
                                                palette.text
                                            },
                                            style = SquartorTypography.MicroBadge.copy(fontWeight = FontWeight.Bold),
                                        )
                                    }
                                    if (entry.title.isNotBlank() &&
                                        !entry.title.equals(entry.version, ignoreCase = true) &&
                                        !entry.title.removePrefix("v").equals(entry.version.removePrefix("v"), ignoreCase = true)
                                    ) {
                                        Text(
                                            text = entry.title,
                                            color = palette.text,
                                            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                val formattedNotes = remember(entry.notes, palette.text, palette.accentText) {
                                    formatReleaseMarkdown(
                                        raw = entry.notes,
                                        textColor = palette.text,
                                        accentColor = palette.accentText,
                                    )
                                }
                                Text(
                                    text = formattedNotes,
                                    style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                )
                            }
                        }

                        Ios27GlassCapsuleButton(
                            text = "在 GitHub 查看全部版本",
                            icon = SquartorIcons.OpenInNew,
                            palette = palette,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { openExternalUrl(context, SQUARTOR_GITHUB_RELEASES_URL) },
                        )
                    }
                }

                AboutChildPage.LogsAndConfig -> {
                    SubPageScaffold(
                        title = "日志与配置",
                        palette = palette,
                        onBack = { activeChild = null },
                    ) {
                        SettingsTonalSection(
                            header = "诊断日志",
                            footer = "包含设备参数与运行日志，不含个人书籍正文。",
                            palette = palette,
                        ) {
                            AboutSubPageActionRow(
                                icon = SquartorIcons.Description,
                                title = "导出诊断日志 (.txt)",
                                palette = palette,
                                accentColor = badgeIconTint,
                                badgeBg = badgeContainerColor,
                                onClick = {
                                    val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                                        .withZone(ZoneId.systemDefault())
                                        .format(Instant.now())
                                    exportDiagnosticLauncher.launch("squartor_diag_v${aboutVersionName}_$stamp.txt")
                                },
                            )
                            SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = SquartorSpacing.Md, vertical = SquartorSpacing.Sm),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "当前运行环境",
                                    color = settingsSecondaryTextColor(palette),
                                    style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                )
                                Text(
                                    text = "v$aboutVersionName · $materialShortLabel · $bookCount 本",
                                    color = palette.text.copy(alpha = 0.85f),
                                    style = SquartorTypography.Subhead.tabularNumbers(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = SquartorSpacing.Sm),
                                )
                            }
                        }

                        SettingsTonalSection(
                            header = "配置备份与恢复",
                            footer = "备份或恢复字体、主题配色与阅读排版偏好。",
                            palette = palette,
                        ) {
                            AboutSubPageActionRow(
                                icon = SquartorIcons.Upload,
                                title = "导出当前设置 (.json)",
                                palette = palette,
                                accentColor = badgeIconTint,
                                badgeBg = badgeContainerColor,
                                onClick = {
                                    val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                                        .withZone(ZoneId.systemDefault())
                                        .format(Instant.now())
                                    exportSettingsLauncher.launch("squartor_settings_$stamp.json")
                                },
                            )
                            SettingsRowDivider(palette, startIndent = 52.dp, endIndent = SquartorSpacing.Md)
                            AboutSubPageActionRow(
                                icon = SquartorIcons.Download,
                                title = "导入设置配置 (.json)",
                                palette = palette,
                                accentColor = badgeIconTint,
                                badgeBg = badgeContainerColor,
                                onClick = {
                                    importSettingsLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                            )
                        }
                    }
                }

                AboutChildPage.RenderPerfLab -> {
                    RenderPerfLabSubPage(
                        style = style,
                        palette = palette,
                        onBack = { activeChild = null },
                    )
                }

                AboutChildPage.Licenses -> {
                    SubPageScaffold(
                        title = "引用库",
                        palette = palette,
                        onBack = { activeChild = null },
                    ) {
                        SettingsTonalSection(
                            header = "第三方开源项目与字体",
                            palette = palette,
                        ) {
                            OpenSourceLibraries.forEachIndexed { idx, lib ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
                                        .settingsSolidRowPressFeedback(
                                            enabled = true,
                                            palette = palette,
                                            onClick = { openExternalUrl(context, lib.url) },
                                        )
                                        .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Xxs),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
                                        ) {
                                            Text(
                                                text = lib.name,
                                                color = palette.text,
                                                style = SquartorTypography.Body.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(neutralTagBg)
                                                    .padding(horizontal = SquartorSpacing.Xs, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = lib.license,
                                                    color = palette.muted,
                                                    style = SquartorTypography.MicroBadge,
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${lib.version} · ${lib.description}",
                                            color = palette.muted,
                                            style = SquartorTypography.Caption.tabularNumbers(),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Icon(
                                        imageVector = SquartorIcons.OpenInNew,
                                        contentDescription = null,
                                        tint = palette.text.copy(alpha = 0.34f),
                                        modifier = Modifier.size(SquartorIconSizes.Inline),
                                    )
                                }
                                if (idx < OpenSourceLibraries.lastIndex) {
                                    SettingsRowDivider(palette)
                                }
                            }
                        }
                    }
                }
            }
        }

        val overlayChild = activeChild ?: retainedChild
        PredictiveBackSubpageHost(
            visible = activeChild != null,
            backEnabled = activeChild != null && updateSheetResult == null,
            isLight = palette.isLight,
            onDismiss = { activeChild = null },
            onPresenceChanged = { p ->
                childPresenceState.floatValue = p
                if (p <= 0.001f && activeChild == null && retainedChild != null) {
                    retainedChild = null
                }
            },
            absorbBackDuringExit = false,
            modifier = Modifier.fillMaxSize(),
        ) {
            val child = overlayChild ?: return@PredictiveBackSubpageHost
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg),
            ) {
                childPageContent(child)
            }
        }

        // Transient floating feedback toast
        AnimatedVisibility(
            visible = feedbackBanner != null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topInset + SquartorDimensions.TopBarOffset + 4.dp),
        ) {
            feedbackBanner?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isLight) SquartorSurfaces.TonalCardLight.copy(alpha = 0.96f)
                            else SquartorSurfaces.InsetCardDark.copy(alpha = 0.96f),
                        )
                        .border(
                            width = SquartorSurfaces.HairlineWidth,
                            color = SquartorSurfaces.hairline(isLight),
                            shape = CircleShape,
                        )
                        .padding(horizontal = SquartorSpacing.Md, vertical = SquartorSpacing.Xs),
                ) {
                    Text(
                        text = msg,
                        color = palette.text,
                        style = SquartorTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }

        // Update / Release Notes LiquidGlassSheet (100% in-app APK download & PackageInstaller, zero browser redirects)
        val updateDownloadController = rememberAppUpdateDownloadController(
            context = context,
            currentVersionName = aboutVersionName,
        )
        AppUpdateReleaseSheet(
            updateResult = updateSheetResult,
            currentVersionName = aboutVersionName,
            palette = palette,
            backdrop = resolvedSheetBackdrop,
            downloadState = updateDownloadController.state,
            onDismiss = {
                updateDownloadController.reset()
                updateSheetResult = null
            },
            onCancelDownload = { updateDownloadController.cancel() },
            onStartDownload = { result -> updateDownloadController.startDownload(result) },
            onLaunchInstall = { dlState -> updateDownloadController.launchInstall(dlState) },
        )
    }
}

@androidx.compose.runtime.Stable
internal class AppUpdateDownloadController(
    private val context: Context,
    private val currentVersionName: String,
    private val scope: kotlinx.coroutines.CoroutineScope,
) {
    var state by mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle)
        private set
    private var job: Job? = null

    fun cancel() {
        job?.cancel()
        job = null
        state = UpdateDownloadState.Idle
    }

    fun reset() {
        cancel()
    }

    fun startDownload(result: AboutUpdateCheckResult) {
        val apkUrl = result.apkDownloadUrl
        if (apkUrl.isNullOrBlank()) {
            state = UpdateDownloadState.Failed("当前发布版本暂未附带应用内 APK 安装包，请稍后重试。")
            return
        }
        val fileName = result.apkFileName ?: "SQuartor-${result.latestVersion ?: "latest"}.apk"
        job?.cancel()
        state = UpdateDownloadState.Downloading(0L, result.apkSizeBytes)
        job = scope.launch {
            try {
                val apkFile = downloadUpdateApk(
                    context = context,
                    downloadUrl = apkUrl,
                    fileName = fileName,
                    expectedBytes = result.apkSizeBytes,
                    currentVersion = currentVersionName,
                    onProgress = { dl, total ->
                        state = UpdateDownloadState.Downloading(dl, total)
                    },
                )
                when (launchApkInstaller(context, apkFile)) {
                    ApkInstallLaunchResult.Launched -> {
                        state = UpdateDownloadState.ReadyToInstall(
                            apkFile = apkFile,
                            needsUnknownSourcesPermission = false,
                        )
                    }
                    ApkInstallLaunchResult.NeedsPermission -> {
                        state = UpdateDownloadState.ReadyToInstall(
                            apkFile = apkFile,
                            needsUnknownSourcesPermission = true,
                        )
                    }
                    ApkInstallLaunchResult.Failed -> {
                        state = UpdateDownloadState.Failed("无法拉起系统安装器，请检查安装未知应用权限后点击重试。")
                    }
                }
            } catch (_: CancellationException) {
                state = UpdateDownloadState.Idle
            } catch (err: Throwable) {
                state = UpdateDownloadState.Failed(
                    "下载失败（${err.message ?: err.javaClass.simpleName}），请点击右上角重试。",
                )
            }
        }
    }

    fun launchInstall(dlState: UpdateDownloadState.ReadyToInstall) {
        when (launchApkInstaller(context, dlState.apkFile)) {
            ApkInstallLaunchResult.Launched -> {
                state = dlState.copy(needsUnknownSourcesPermission = false)
            }
            ApkInstallLaunchResult.NeedsPermission -> {
                state = dlState.copy(needsUnknownSourcesPermission = true)
            }
            ApkInstallLaunchResult.Failed -> {
                state = UpdateDownloadState.Failed("无法拉起系统安装器，请检查安装未知应用权限后点击重试。")
            }
        }
    }
}

@Composable
internal fun rememberAppUpdateDownloadController(
    context: Context,
    currentVersionName: String,
): AppUpdateDownloadController {
    val scope = rememberCoroutineScope()
    val controller = remember(context, currentVersionName, scope) {
        AppUpdateDownloadController(
            context = context,
            currentVersionName = currentVersionName,
            scope = scope,
        )
    }
    DisposableEffect(controller) {
        onDispose { controller.cancel() }
    }
    return controller
}

/**
 * Shared Liquid Glass release-update sheet conforming to DESIGN.md:
 * `LiquidGlassSheet` (`showGrabber = true`, 0-border `SquartorSurfaces.insetCard`,
 * `AboutIos26SheetHeader`, scroll-gated `scrollEdgeVeil(ScrollEdgeTokens.Footnote)`).
 * Performs 100% in-app APK download and PackageInstaller launch with zero browser redirects.
 */
@Composable
internal fun AppUpdateReleaseSheet(
    updateResult: AboutUpdateCheckResult?,
    currentVersionName: String,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    zIndex: Float = SquartorZLayer.RootModal,
    downloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    onDismiss: () -> Unit,
    onCancelDownload: () -> Unit = {},
    onStartDownload: (AboutUpdateCheckResult) -> Unit,
    onLaunchInstall: (UpdateDownloadState.ReadyToInstall) -> Unit = {},
) {
    val isLight = palette.isLight
    val accentColor = resolveAppleSolidAccentFill(palette, !isLight)
    val crispAccentInk = resolveAppleCrispAccentInk(palette, !isLight)
    val neutralTagBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.095f)
    // Retain the last non-null release payload while visible flips false so LiquidGlassSheet keeps
    // its full card height throughout the slide-down exit transition instead of collapsing to 0dp!
    var retainedResult by remember { mutableStateOf(updateResult) }
    if (updateResult != null) {
        retainedResult = updateResult
    }
    val displayResult = updateResult ?: retainedResult

    LiquidGlassSheet(
        visible = updateResult != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = zIndex,
        bottomPadding = SquartorSpacing.Sm,
        showGrabber = true,
        horizontalPadding = SquartorSpacing.ScreenHorizontal,
        verticalPadding = SquartorSpacing.Md,
    ) {
        if (displayResult != null) {
            val insetShape = RoundedCornerShape(SquartorRadius.InsetGroup)
            val headerActionLabel = when {
                !displayResult.hasUpdate -> null
                downloadState is UpdateDownloadState.Downloading -> "取消"
                downloadState is UpdateDownloadState.ReadyToInstall -> "安装"
                downloadState is UpdateDownloadState.Failed -> "重试"
                else -> "立即更新"
            }
            AboutIos26SheetHeader(
                title = if (displayResult.errorMessage != null) "检查更新" else "发现新版本",
                palette = palette,
                accentColor = accentColor,
                onClose = onDismiss,
                trailingLabel = headerActionLabel,
                trailingIsPrimary = displayResult.hasUpdate && downloadState !is UpdateDownloadState.Downloading,
                onTrailingClick = if (headerActionLabel != null) {
                    {
                        when (downloadState) {
                            is UpdateDownloadState.Downloading -> onCancelDownload()
                            is UpdateDownloadState.ReadyToInstall -> onLaunchInstall(downloadState)
                            else -> onStartDownload(displayResult)
                        }
                    }
                } else {
                    null
                },
            )

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SquartorSpacing.Xs),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_squartor_about_icon),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(14.dp)),
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(neutralTagBg)
                        .padding(horizontal = SquartorSpacing.Sm, vertical = SquartorSpacing.Xxs),
                ) {
                    Text(
                        text = if (displayResult.errorMessage != null) {
                            "当前 v$currentVersionName"
                        } else {
                            "v$currentVersionName  →  ${displayResult.latestVersion}"
                        },
                        color = crispAccentInk,
                        style = SquartorTypography.Caption.tabularNumbers().copy(fontWeight = FontWeight.Bold),
                    )
                }
                if (displayResult.publishedDate.isNotBlank()) {
                    val sizeSuffix = if (displayResult.apkSizeBytes > 0L) {
                        " · ${formatUpdateTransferSize(displayResult.apkSizeBytes)}"
                    } else {
                        ""
                    }
                    Text(
                        text = "发布于 ${displayResult.publishedDate}$sizeSuffix · GitHub Release",
                        color = palette.muted,
                        style = SquartorTypography.MicroBadge,
                    )
                }
            }

            var retainedDownloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
            if (downloadState !is UpdateDownloadState.Idle) {
                retainedDownloadState = downloadState
            }
            // Keep lower stage height strictly constant (268.dp) across Idle <-> Downloading/Ready/Failed
            // so the outer LiquidGlassSheet, header, icon, and version badge NEVER jump up or down.
            val progressExpand by animateFloatAsState(
                targetValue = if (downloadState !is UpdateDownloadState.Idle) 1f else 0f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 360f),
                label = "updateDownloadProgressCard",
            )
            val totalLowerStageDp = 268f
            val progressCardSlotDp = 78f
            val activeProgressSlotDp = (progressCardSlotDp * progressExpand).coerceIn(0f, progressCardSlotDp)
            val notesBoxHeightDp = (totalLowerStageDp - activeProgressSlotDp).coerceAtLeast(160f)

            Spacer(modifier = Modifier.height(SquartorSpacing.Sm))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalLowerStageDp.dp),
            ) {
                if (progressExpand > 0.004f) {
                    val activeDisplayState = if (downloadState !is UpdateDownloadState.Idle) {
                        downloadState
                    } else {
                        retainedDownloadState
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(activeProgressSlotDp.dp)
                            .graphicsLayer {
                                alpha = ((progressExpand - 0.12f) / 0.88f).coerceIn(0f, 1f)
                                clip = true
                            },
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(insetShape)
                                .background(SquartorSurfaces.insetCard(isLight), insetShape)
                                .padding(horizontal = SquartorSpacing.Md, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            when (activeDisplayState) {
                                is UpdateDownloadState.Downloading -> {
                                    val targetFraction = if (activeDisplayState.totalBytes > 0L) {
                                        (activeDisplayState.downloadedBytes.toFloat() / activeDisplayState.totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    val animatedFraction by animateFloatAsState(
                                        targetValue = targetFraction,
                                        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
                                        label = "updateDownloadBarFraction",
                                    )
                                    val pctText = if (activeDisplayState.totalBytes > 0L) "${(targetFraction * 100f).roundToInt()}%" else "下载中…"
                                    val bytesText = if (activeDisplayState.totalBytes > 0L) {
                                        "${formatUpdateTransferSize(activeDisplayState.downloadedBytes)} / ${formatUpdateTransferSize(activeDisplayState.totalBytes)}"
                                    } else {
                                        formatUpdateTransferSize(activeDisplayState.downloadedBytes)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "正在下载安装包 · $bytesText",
                                            color = palette.text,
                                            style = SquartorTypography.Caption.tabularNumbers().copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = pctText,
                                            color = palette.accentText,
                                            style = SquartorTypography.Caption.tabularNumbers().copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(fraction = animatedFraction.coerceAtLeast(0.02f))
                                                .height(5.dp)
                                                .clip(CircleShape)
                                                .background(accentColor),
                                        )
                                    }
                                }
                                is UpdateDownloadState.ReadyToInstall -> {
                                    Text(
                                        text = if (activeDisplayState.needsUnknownSourcesPermission) {
                                            "安装包已就绪，请在系统设置开启「允许安装未知来源应用」后返回点击「安装」。"
                                        } else {
                                            "安装包已下载完成，如未自动弹出安装界面请点击右上角「安装」。"
                                        },
                                        color = palette.text,
                                        style = SquartorTypography.Caption,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                is UpdateDownloadState.Failed -> {
                                    Text(
                                        text = activeDisplayState.message,
                                        color = palette.muted,
                                        style = SquartorTypography.Caption,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                UpdateDownloadState.Idle -> Unit
                            }
                        }
                    }
                }

                val formattedUpdateNotes = remember(displayResult.errorMessage, displayResult.releaseNotes, palette.text, palette.accentText) {
                    formatReleaseMarkdown(
                        raw = displayResult.errorMessage ?: displayResult.releaseNotes,
                        textColor = palette.text,
                        accentColor = palette.accentText,
                    )
                }
                val notesScrollState = rememberScrollState()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(notesBoxHeightDp.dp)
                        .clip(insetShape)
                        .background(SquartorSurfaces.insetCard(isLight), insetShape),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .scrollEdgeVeil(
                                spec = ScrollEdgeTokens.Footnote,
                                enableTop = notesScrollState.canScrollBackward,
                                enableBottom = notesScrollState.canScrollForward,
                            )
                            .verticalScroll(notesScrollState)
                            .padding(SquartorSpacing.Md),
                    ) {
                        Text(
                            text = formattedUpdateNotes,
                            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                        )
                    }
                }
            }
        }
    }
}
