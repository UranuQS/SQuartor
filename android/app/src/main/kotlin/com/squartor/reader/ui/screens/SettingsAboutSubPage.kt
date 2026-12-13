package com.squartor.reader.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.RuntimeShader
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squartor.reader.R
import com.squartor.reader.model.AppPalette
import com.squartor.reader.model.ReadingStyle
import com.squartor.reader.model.SurfaceMaterialMode
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.LocalPreBlurredVitroBackdrops
import com.squartor.reader.ui.glass.LocalPreBlurredVitroLayers
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.LocalSurfaceMaterialMode
import com.squartor.reader.ui.glass.LocalVitroBackdrop
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.vitroInteractiveCard
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.rememberGlassBackdrop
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

private enum class AboutOriginCard {
    Changelog,
    ToolsGroup,
    Licenses,
}

private fun AboutChildPage.originCard(): AboutOriginCard = when (this) {
    AboutChildPage.Changelog -> AboutOriginCard.Changelog
    AboutChildPage.LogsAndConfig,
    AboutChildPage.RenderPerfLab -> AboutOriginCard.ToolsGroup
    AboutChildPage.Licenses -> AboutOriginCard.Licenses
}

/**
 * 「关于 SQuartor」严格对齐 V2 方案 2 SVG：
 * - 上半 ~42% 呈现轻景深虚化（10.dp DoF）樱花插画光幕，C2 平滑渐隐融入设置页统一净底；
 * - 居中大图标（72.dp）+ SQuartor + 版本串 + 检查新版本胶囊；
 * - 下方 3 组 YumeBox 风格极简无图标分组玻璃卡（复用 HyperOsUnifiedGlassSheet，克制中性微光边，无紫红霓虹描边）；
 * - 全部内容严格收束在一屏内不可上下滑动，无底部版权行；
 * - 弹窗全部走无界 InWindowVitroBottomSheet + iOS 26 三段式顶栏。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AboutSubPage(
    palette: AppPalette,
    bookCount: Int = 0,
    onApplyImportedStyle: ((ReadingStyle) -> Unit)? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val powerSave = LocalPowerSaveMode.current
    val surfaceMaterial = LocalSurfaceMaterialMode.current
    val style = LocalReadingStyle.current
    val useRealtimeBackdrop = !powerSave && surfaceMaterial.usesRealtimeBackdrop
    val canvasBg = iosSettingsCanvasBackground(palette)
    val heroPrimary = SettingsHeroTheme.primary
    val accentColor = SettingsHeroTheme.accent(palette.isLight, heroPrimary)
    val isLight = palette.isLight

    val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
    val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
    val topInset = maxOf(statusTopInset, cutoutTopInset)
    val bottomInset = WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues().calculateBottomPadding()

    val aboutVersionName = remember(context) {
        com.squartor.reader.resolveAppVersionName(context)
    }
    val aboutVersionCode = remember(context) {
        resolveAppVersionCode(context)
    }
    val materialPipelineLabel = when (surfaceMaterial) {
        SurfaceMaterialMode.liquidGlass -> "单趟 AGSL 液态光学"
        SurfaceMaterialMode.frostedGlass -> "原生预模糊磨砂"
        SurfaceMaterialMode.cleanMinimal -> "纯净极简渲染"
    }
    val materialShortLabel = when (surfaceMaterial) {
        SurfaceMaterialMode.liquidGlass -> "液态光学"
        SurfaceMaterialMode.frostedGlass -> "磨砂玻璃"
        SurfaceMaterialMode.cleanMinimal -> "纯净极简"
    }
    val brandTitle = remember(accentColor, palette.text) {
        buildAnnotatedString {
            withStyle(SpanStyle(color = accentColor)) {
                append("SQ")
            }
            withStyle(SpanStyle(color = palette.text)) {
                append("uartor")
            }
        }
    }

    // Transient floating feedback capsule
    var feedbackBanner by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(feedbackBanner) {
        if (feedbackBanner != null) {
            delay(2500L)
            feedbackBanner = null
        }
    }

    // Auto-clean stale cached update APKs on About entry so updates never bloat app storage
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            cleanupStaleUpdateApks(context)
        }
    }

    // Inline Check-Update pill state (up-to-date morphs in-place; new release/error opens Sheet ①)
    var updatePillState by remember { mutableStateOf(UpdatePillState.Idle) }
    var updateDownloadState by remember { mutableStateOf<UpdateDownloadState>(UpdateDownloadState.Idle) }
    var updateDownloadJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(updatePillState) {
        if (updatePillState == UpdatePillState.UpToDate) {
            delay(2400L)
            updatePillState = UpdatePillState.Idle
        }
    }

    // Child sub-pages driven by shared Apple Card Container-Transform Hero controller
    val suppressHeroCanopy = LocalSuppressAboutHeroCanopy.current
    val aboutCatalogGlassEnv = remember { SettingsCatalogGlassEnv() }
    val morphBackdropFill = remember(palette.isLight, palette.background) {
        if (palette.isLight) lerpColor(palette.background, Color(0xFF141820), 0.12f) else Color.Black
    }
    val childMorph = rememberSettingsNestedChildMorphController<AboutChildPage, AboutOriginCard>(
        slotForChild = { it.originCard() },
        cardOriginCornerDp = 22.dp,
        fallbackScreenCornerDp = 32.dp,
    )
    val aboutSinkClipPath = remember { Path() }

    var updateSheetResult by remember { mutableStateOf<AboutUpdateCheckResult?>(null) }
    var changelogEntries by remember { mutableStateOf(BuiltInReleaseNotes) }
    var isFetchingChangelog by remember { mutableStateOf(false) }

    val hasNestedOverlay = childMorph.activeChild != null || childMorph.retainedChild != null || updateSheetResult != null
    BackHandler(enabled = hasNestedOverlay) {
        if (updateSheetResult != null) {
            updateSheetResult = null
        } else {
            childMorph.close()
        }
    }

    // SAF Launchers for Diagnostic Log Export & Settings JSON Export/Import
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
                            surfaceMaterial = surfaceMaterial,
                            powerSave = powerSave,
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

    // Full-page opaque backdrop ONLY while the update modal sheet is actually open; keeping
    // Modifier.glassBackdrop attached unconditionally breaks Android 16 HWUI Offscreen capture
    // when SettingsScreen records subPageFrozenLayer on close (producing a solid black frame).
    val sheetPageBackdrop = rememberGlassBackdrop()
    val useUpdateSheetBackdrop = useRealtimeBackdrop && updateSheetResult != null
    val resolvedSheetBackdrop = if (useUpdateSheetBackdrop) sheetPageBackdrop else null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                if (childMorph.retainedChild != null && childMorph.progressAnim.value > 0.002f) {
                    drawRect(morphBackdropFill)
                }
            },
    ) {
        SettingsUnifiedGlassBackdropHost(
            palette = palette,
            heroPrimaryColor = heroPrimary,
            useSharedSubPagePreBlur = true,
            drawAtmosphereBackground = !suppressHeroCanopy,
            catalogGlassEnv = aboutCatalogGlassEnv,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = childMorph.sinkScale()
                    scaleX = s
                    scaleY = s
                }
                .drawWithContent {
                    val sinkCorner = childMorph.sinkCornerRadiusPx()
                        .coerceIn(0f, minOf(size.width, size.height) * 0.25f)
                    if (sinkCorner > 0.5f) {
                        aboutSinkClipPath.rewind()
                        aboutSinkClipPath.addRoundRect(
                            RoundRect(
                                left = 0f,
                                top = 0f,
                                right = size.width,
                                bottom = size.height,
                                cornerRadius = CornerRadius(sinkCorner, sinkCorner),
                            ),
                        )
                        clipPath(aboutSinkClipPath) {
                            this@drawWithContent.drawContent()
                        }
                    } else {
                        drawContent()
                    }
                }
                .then(if (useUpdateSheetBackdrop) Modifier.glassBackdrop(sheetPageBackdrop) else Modifier)
                .then(if (suppressHeroCanopy) Modifier else Modifier.background(canvasBg)),
        ) {
            val sharedBackdrop = LocalVitroBackdrop.current
            val aboutOrbBackdrop = rememberGlassBackdrop()
            val useAboutOrbBackdrop = useRealtimeBackdrop && !suppressHeroCanopy

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .then(childMorph.originHostModifier()),
            ) {
            // Dynamic Liquid Mesh Orbs ambient canopy (Scheme B) dissolving seamlessly into canvasBg
            val canopyHeight = (maxHeight * 0.42f).coerceIn(280.dp, 380.dp)
            val brandTopPadding = (maxHeight * 0.19f).coerceIn(topInset + 86.dp, 204.dp)
            val aboutScrollState = rememberScrollState()
            val badgeContainerColor = accentColor.copy(alpha = if (isLight) 0.12f else 0.18f)
            val badgeIconTint = if (isLight) accentColor else Color(0xFFFFB7C5)

            // ===== LAYER 0 + 1: SCROLLABLE EDITORIAL ABOUT LAYOUT WITH LIVE LIQUID MESH ORBS =====
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (useAboutOrbBackdrop) Modifier.glassBackdrop(aboutOrbBackdrop) else Modifier)
                    .then(if (useAboutOrbBackdrop) Modifier.background(canvasBg) else Modifier)
                    .verticalScroll(aboutScrollState),
            ) {
                if (!suppressHeroCanopy) {
                    AboutLiquidMeshOrbsCanopy(
                        isLight = isLight,
                        powerSave = powerSave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(canopyHeight),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 18.dp,
                            end = 18.dp,
                            top = brandTopPadding,
                            bottom = bottomInset + 24.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Horizontal Brand Identity Row (App Icon Left + Wordmark & Subtitle Right)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(
                                    ClipData.newPlainText(
                                        "SQuartor Version",
                                        "SQuartor v$aboutVersionName (Build $aboutVersionCode)",
                                    ),
                                )
                                feedbackBanner = "已复制版本信息 v$aboutVersionName (Build $aboutVersionCode)"
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (isLight) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.20f),
                                    shape = RoundedCornerShape(16.dp),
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
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = brandTitle,
                                fontSize = 27.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = (-0.6).sp,
                                maxLines = 1,
                            )
                            Text(
                                text = "v$aboutVersionName (Build $aboutVersionCode) · 本地轻阅读器",
                                color = palette.muted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                style = TabularNumStyle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Dual Equal-Width Action Cards unified with HyperOsUnifiedGlassSheet below: [ 检查更新 ] | [ 更新日志 ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left Action: Check Update
                        HyperOsUnifiedGlassSheet(
                            palette = palette,
                            heroAccentColor = heroPrimary,
                            cornerRadius = 22.dp,
                            interactiveDrag = false,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable {
                                        if (updatePillState == UpdatePillState.Checking) return@clickable
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                contentAlignment = Alignment.Center,
                            ) {
                                AnimatedContent(
                                    targetState = updatePillState,
                                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                                    label = "aboutV2UpdatePill",
                                ) { state ->
                                    when (state) {
                                        UpdatePillState.Idle -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.SystemUpdateAlt,
                                                    contentDescription = null,
                                                    tint = badgeIconTint,
                                                    modifier = Modifier.size(17.dp),
                                                )
                                                Text(
                                                    text = "检查更新",
                                                    color = badgeIconTint,
                                                    style = opticalCenteredButtonTextStyle(14.5.sp, FontWeight.SemiBold),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                        UpdatePillState.Checking -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                            ) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(14.dp),
                                                    strokeWidth = 1.8.dp,
                                                    color = badgeIconTint,
                                                )
                                                Text(
                                                    text = "正在检查...",
                                                    color = badgeIconTint,
                                                    style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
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
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = badgeIconTint,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Text(
                                                    text = "已是最新",
                                                    color = badgeIconTint,
                                                    style = opticalCenteredButtonTextStyle(14.sp, FontWeight.SemiBold),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Right Action: Changelog (container-transform origin for AboutChildPage.Changelog)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .then(childMorph.originCardBoundsModifier(AboutOriginCard.Changelog)),
                        ) {
                            HyperOsUnifiedGlassSheet(
                                palette = palette,
                                heroAccentColor = heroPrimary,
                                cornerRadius = 22.dp,
                                interactiveDrag = false,
                                contentDrawModifier = childMorph.originCardContentCaptureModifier(AboutOriginCard.Changelog),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(childMorph.originCardHiddenAlphaModifier(AboutOriginCard.Changelog)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            childMorph.open(AboutChildPage.Changelog)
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
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = palette.text,
                                            modifier = Modifier.size(17.dp),
                                        )
                                        Text(
                                            text = "更新日志",
                                            color = palette.text,
                                            style = opticalCenteredButtonTextStyle(14.5.sp, FontWeight.SemiBold),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Group 1: 项目源码 / 问题反馈
                    HyperOsUnifiedGlassSheet(
                        palette = palette,
                        heroAccentColor = heroPrimary,
                        cornerRadius = 22.dp,
                        interactiveDrag = false,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AboutIconDetailRow(
                                icon = Icons.Rounded.Code,
                                title = "项目源码",
                                subtitle = "github.com/UranuQS/SQuartor",
                                badgeContainerColor = badgeContainerColor,
                                badgeIconTint = badgeIconTint,
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!openExternalUrl(context, SQUARTOR_GITHUB_REPO_URL)) {
                                        feedbackBanner = "无法打开浏览器"
                                    }
                                },
                            )
                            SettingsRowDivider(palette, startIndent = 68.dp, endIndent = 18.dp)
                            AboutIconDetailRow(
                                icon = Icons.Rounded.BugReport,
                                title = "问题反馈",
                                subtitle = "GitHub Issues · 缺陷汇报与功能建议",
                                badgeContainerColor = badgeContainerColor,
                                badgeIconTint = badgeIconTint,
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!openExternalUrl(context, SQUARTOR_GITHUB_ISSUES_URL)) {
                                        feedbackBanner = "无法打开浏览器"
                                    }
                                },
                            )
                        }
                    }

                    // Group 2: 进入应用自动检测更新 / 渲染与性能实验室 / 日志与配置（收进二级子页）
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(childMorph.originCardBoundsModifier(AboutOriginCard.ToolsGroup)),
                    ) {
                        HyperOsUnifiedGlassSheet(
                            palette = palette,
                            heroAccentColor = heroPrimary,
                            cornerRadius = 22.dp,
                            interactiveDrag = false,
                            contentDrawModifier = childMorph.originCardContentCaptureModifier(AboutOriginCard.ToolsGroup),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(childMorph.originCardHiddenAlphaModifier(AboutOriginCard.ToolsGroup)),
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                SettingsToggleRow(
                                    title = "进入应用自动检测更新",
                                    checked = style.autoCheckUpdatesOnStartup,
                                    palette = palette.copy(primary = accentColor),
                                    onCheckedChange = { enabled ->
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onApplyImportedStyle?.invoke(style.copy(autoCheckUpdatesOnStartup = enabled))
                                    },
                                )
                                SettingsRowDivider(palette, startIndent = 68.dp, endIndent = 18.dp)
                                AboutIconDetailRow(
                                    icon = Icons.Rounded.Tune,
                                    title = "渲染与性能实验室",
                                    subtitle = "当前材质：$materialPipelineLabel",
                                    badgeContainerColor = badgeContainerColor,
                                    badgeIconTint = badgeIconTint,
                                    palette = palette,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        childMorph.open(AboutChildPage.RenderPerfLab)
                                    },
                                )
                                SettingsRowDivider(palette, startIndent = 68.dp, endIndent = 18.dp)
                                AboutIconDetailRow(
                                    icon = Icons.Rounded.Description,
                                    title = "日志与配置",
                                    subtitle = "导出诊断日志 · 导入 / 导出设置 JSON",
                                    badgeContainerColor = badgeContainerColor,
                                    badgeIconTint = badgeIconTint,
                                    palette = palette,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        childMorph.open(AboutChildPage.LogsAndConfig)
                                    },
                                )
                            }
                        }
                    }

                    // Group 3: 引用库与开源许可
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(childMorph.originCardBoundsModifier(AboutOriginCard.Licenses)),
                    ) {
                        HyperOsUnifiedGlassSheet(
                            palette = palette,
                            heroAccentColor = heroPrimary,
                            cornerRadius = 22.dp,
                            interactiveDrag = false,
                            contentDrawModifier = childMorph.originCardContentCaptureModifier(AboutOriginCard.Licenses),
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(childMorph.originCardHiddenAlphaModifier(AboutOriginCard.Licenses)),
                        ) {
                            AboutIconDetailRow(
                                icon = Icons.AutoMirrored.Rounded.MenuBook,
                                title = "引用库与开源许可",
                                subtitle = "Jetpack Compose · Vitro · Backdrop · …",
                                badgeContainerColor = badgeContainerColor,
                                badgeIconTint = badgeIconTint,
                                palette = palette,
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    childMorph.open(AboutChildPage.Licenses)
                                },
                            )
                        }
                    }
                }
            }

            // ===== LAYER 2: TOP-LEFT FLOATING INTERACTIVE LIQUID GLASS BACK ORB & TOAST =====
            CompositionLocalProvider(
                LocalPreBlurredVitroBackdrops provides emptyList(),
                LocalPreBlurredVitroLayers provides emptyList(),
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 20.dp, top = topInset + 10.dp)
                        .size(44.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "返回"
                        }
                        .vitroInteractiveCard(
                            shape = CircleShape,
                            variant = Ios27GlassVariant.Chrome,
                            palette = palette,
                            style = style,
                            backdrop = if (useAboutOrbBackdrop) aboutOrbBackdrop else sharedBackdrop,
                            disableVitroBackdrop = !useAboutOrbBackdrop && sharedBackdrop == null,
                            tintOverride = if (isLight) {
                                Color.White.copy(alpha = 0.22f)
                            } else {
                                Color(0xFF1A1420).copy(alpha = 0.34f)
                            },
                            showFloatingCapsuleChrome = true,
                            verticalOnly = false,
                            maxPullDp = 14.dp,
                            pressScaleTarget = 1.12f,
                            onClick = onBack,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        tint = if (isLight) Color(0xFF1D1721) else Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        }

        // Soft dim scrim over Z=0 while Z=1 is expanding/collapsing (identical to SettingsScreen!)
        SettingsNestedChildDimScrim(
            controller = childMorph,
            isLight = palette.isLight,
        )

        // =========================================================================
        // FULL-SCREEN SETTINGS-STYLE CHILD SUB-PAGES WITH 100% SETTINGS CARD CONTAINER-TRANSFORM PARITY
        // =========================================================================
        val accentPalette = rememberSettingsAccentPalette(palette)
        val badgeBg = accentColor.copy(alpha = if (isLight) 0.12f else 0.19f)
        val neutralTagBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.095f)

        val childPageContent: @Composable (AboutChildPage) -> Unit = { childPage ->
            when (childPage) {
                        AboutChildPage.Changelog -> {
                            SubPageScaffold(
                                title = "版本更新日志",
                                palette = palette,
                                onBack = { childMorph.close() },
                            ) {
                                changelogEntries.forEachIndexed { idx, entry ->
                                    IosSettingsSection(
                                        header = if (entry.date.isNotBlank()) "${entry.version} · ${entry.date}" else entry.version,
                                        palette = palette,
                                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 15.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(CircleShape)
                                                        .background(if (idx == 0) badgeBg else neutralTagBg)
                                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                                ) {
                                                    Text(
                                                        text = if (idx == 0) "${entry.version} · 最新" else entry.version,
                                                        color = if (idx == 0) accentColor else palette.text,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        style = TabularNumStyle,
                                                    )
                                                }
                                                if (entry.title.isNotBlank() &&
                                                    !entry.title.equals(entry.version, ignoreCase = true) &&
                                                    !entry.title.removePrefix("v").equals(entry.version.removePrefix("v"), ignoreCase = true)
                                                ) {
                                                    Text(
                                                        text = entry.title,
                                                        color = palette.text,
                                                        fontSize = 14.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        val formattedNotes = remember(entry.notes, palette.text, accentColor) {
                                            formatReleaseMarkdown(
                                                raw = entry.notes,
                                                textColor = palette.text,
                                                accentColor = accentColor,
                                            )
                                        }
                                        Text(
                                            text = formattedNotes,
                                            fontSize = 13.5.sp,
                                            lineHeight = 21.sp,
                                        )
                                    }
                                }

                                Ios27GlassCapsuleButton(
                                    text = "在 GitHub 查看全部版本",
                                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                    palette = accentPalette,
                                    prominent = false,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        openExternalUrl(context, SQUARTOR_GITHUB_RELEASES_URL)
                                    },
                                )
                            }
                        }

                        AboutChildPage.LogsAndConfig -> {
                            SubPageScaffold(
                                title = "日志与配置",
                                palette = palette,
                                onBack = { childMorph.close() },
                            ) {
                                IosSettingsSection(
                                    header = "诊断日志",
                                    footer = "导出设备型号、系统版本、渲染材质状态与近期进程日志，不包含任何个人书籍正文内容。",
                                    palette = palette,
                                ) {
                                    AboutSubPageActionRow(
                                        icon = Icons.Rounded.Description,
                                        title = "导出诊断日志 (.txt)",
                                        subtitle = "保存设备参数、渲染状态与近期运行日志",
                                        palette = palette,
                                        accentColor = accentColor,
                                        badgeBg = badgeBg,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                                                .withZone(ZoneId.systemDefault())
                                                .format(Instant.now())
                                            exportDiagnosticLauncher.launch("squartor_diag_v${aboutVersionName}_$stamp.txt")
                                        },
                                    )
                                    SettingsRowDivider(palette, startIndent = 64.dp, endIndent = 18.dp)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 18.dp, vertical = 13.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "当前运行环境",
                                            color = palette.muted,
                                            fontSize = 13.sp,
                                        )
                                        Text(
                                            text = "v$aboutVersionName · $materialShortLabel · $bookCount 本",
                                            color = palette.text.copy(alpha = 0.85f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            style = TabularNumStyle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(start = 12.dp),
                                        )
                                    }
                                }

                                IosSettingsSection(
                                    header = "配置备份与恢复",
                                    footer = "导入后将立即应用字体大小、行距、主题配色、液态玻璃模糊度与排版偏好。",
                                    palette = palette,
                                ) {
                                    AboutSubPageActionRow(
                                        icon = Icons.Rounded.Upload,
                                        title = "导出当前设置 (.json)",
                                        subtitle = "备份字号、行距、主题配色与液态玻璃偏好",
                                        palette = palette,
                                        accentColor = accentColor,
                                        badgeBg = badgeBg,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")
                                                .withZone(ZoneId.systemDefault())
                                                .format(Instant.now())
                                            exportSettingsLauncher.launch("squartor_settings_$stamp.json")
                                        },
                                    )
                                    SettingsRowDivider(palette, startIndent = 64.dp, endIndent = 18.dp)
                                    AboutSubPageActionRow(
                                        icon = Icons.Rounded.Download,
                                        title = "导入设置配置 (.json)",
                                        subtitle = "选择之前导出的 SQuartor 配置并立即生效",
                                        palette = palette,
                                        accentColor = accentColor,
                                        badgeBg = badgeBg,
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                onBack = { childMorph.close() },
                            )
                        }

                        AboutChildPage.Licenses -> {
                            SubPageScaffold(
                                title = "引用库",
                                palette = palette,
                                onBack = { childMorph.close() },
                            ) {
                                IosSettingsSection(
                                    header = "第三方开源项目与字体",
                                    footer = "点击任意条目可在浏览器中查看对应的开源仓库与许可证详情。",
                                    palette = palette,
                                ) {
                            OpenSourceLibraries.forEachIndexed { idx, lib ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            openExternalUrl(context, lib.url)
                                        }
                                        .padding(horizontal = 18.dp, vertical = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = lib.name,
                                                color = palette.text,
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(badgeBg)
                                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = lib.license,
                                                    color = accentColor,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${lib.version} · ${lib.description}",
                                            color = palette.muted,
                                            fontSize = 12.5.sp,
                                            lineHeight = 18.sp,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        tint = palette.muted.copy(alpha = 0.65f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                if (idx < OpenSourceLibraries.lastIndex) {
                                    SettingsRowDivider(palette, startIndent = 18.dp, endIndent = 18.dp)
                                }
                            }
                        }
                    }
                }
            }
        }

        SettingsNestedChildMorphOverlayHost(
            controller = childMorph,
            palette = palette,
            style = style,
            heroAccentColor = heroPrimary,
            catalogGlassEnv = aboutCatalogGlassEnv,
            childContent = childPageContent,
        )

        // Floating toast overlay above both AboutSubPage and child sub-pages
        AnimatedVisibility(
            visible = feedbackBanner != null,
            enter = fadeIn() + scaleIn(initialScale = 0.92f),
            exit = fadeOut() + scaleOut(targetScale = 0.92f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topInset + 15.dp),
        ) {
            feedbackBanner?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (isLight) Color.White.copy(alpha = 0.92f) else Color(0xFF211B28).copy(alpha = 0.94f),
                        )
                        .border(
                            width = 0.7.dp,
                            color = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f),
                            shape = CircleShape,
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = msg,
                        color = palette.text,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }

        // =========================================================================
        // LIGHTWEIGHT UPDATE MODAL (ONLY SHOWN ON NEW RELEASE OR NETWORK ERROR)
        // Uses opaque full-page sheetPageBackdrop for authentic frosted glass like 图2
        // =========================================================================
        val sheetHairline = if (isLight) Color.Black.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.095f)
        val updateNotesFadeMask = remember {
            Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.06f to Color.Black,
                0.92f to Color.Black,
                1.00f to Color.Transparent,
            )
        }
        val updateResult = updateSheetResult
        fun dismissUpdateSheet() {
            updateDownloadJob?.cancel()
            updateDownloadJob = null
            updateDownloadState = UpdateDownloadState.Idle
            updateSheetResult = null
        }
        fun triggerInAppApkDownload(result: AboutUpdateCheckResult) {
            val apkUrl = result.apkDownloadUrl
            if (apkUrl.isNullOrBlank()) {
                dismissUpdateSheet()
                openExternalUrl(context, result.releaseUrl)
                return
            }
            val fileName = result.apkFileName ?: "SQuartor-${result.latestVersion ?: "latest"}.apk"
            updateDownloadJob?.cancel()
            updateDownloadState = UpdateDownloadState.Downloading(0L, result.apkSizeBytes)
            updateDownloadJob = scope.launch {
                try {
                    val apkFile = downloadUpdateApk(
                        context = context,
                        downloadUrl = apkUrl,
                        fileName = fileName,
                        expectedBytes = result.apkSizeBytes,
                        currentVersion = aboutVersionName,
                        onProgress = { dl, total ->
                            updateDownloadState = UpdateDownloadState.Downloading(dl, total)
                        },
                    )
                    when (launchApkInstaller(context, apkFile)) {
                        ApkInstallLaunchResult.Launched -> {
                            updateDownloadState = UpdateDownloadState.ReadyToInstall(
                                apkFile = apkFile,
                                needsUnknownSourcesPermission = false,
                            )
                        }
                        ApkInstallLaunchResult.NeedsPermission -> {
                            updateDownloadState = UpdateDownloadState.ReadyToInstall(
                                apkFile = apkFile,
                                needsUnknownSourcesPermission = true,
                            )
                        }
                        ApkInstallLaunchResult.Failed -> {
                            updateDownloadState = UpdateDownloadState.Failed("无法拉起系统安装器，请尝试在浏览器下载。")
                        }
                    }
                } catch (_: CancellationException) {
                    updateDownloadState = UpdateDownloadState.Idle
                } catch (err: Throwable) {
                    updateDownloadState = UpdateDownloadState.Failed(
                        "下载失败（${err.message ?: err.javaClass.simpleName}），可重试或改用浏览器下载。",
                    )
                }
            }
        }
        InWindowVitroBottomSheet(
            visible = updateResult != null,
            onDismissRequest = { dismissUpdateSheet() },
            palette = palette,
            backdrop = resolvedSheetBackdrop,
            zIndex = 62f,
            bottomPadding = 12.dp,
            showGrabber = true,
            horizontalPadding = 18.dp,
            verticalPadding = 14.dp,
            preferOpaqueIosSheet = false,
        ) {
            if (updateResult != null) {
                val dlState = updateDownloadState
                val headerActionLabel = when {
                    !updateResult.hasUpdate -> "Releases"
                    dlState is UpdateDownloadState.Downloading -> "取消"
                    dlState is UpdateDownloadState.ReadyToInstall -> "安装"
                    dlState is UpdateDownloadState.Failed -> "重试"
                    else -> "下载"
                }
                AboutIos26SheetHeader(
                    title = if (updateResult.errorMessage != null) "检查更新" else "发现新版本",
                    palette = palette,
                    accentColor = accentColor,
                    onClose = { dismissUpdateSheet() },
                    trailingLabel = headerActionLabel,
                    trailingIsPrimary = updateResult.hasUpdate && dlState !is UpdateDownloadState.Downloading,
                    onTrailingClick = {
                        when {
                            !updateResult.hasUpdate -> {
                                dismissUpdateSheet()
                                openExternalUrl(context, updateResult.releaseUrl)
                            }
                            dlState is UpdateDownloadState.Downloading -> {
                                updateDownloadJob?.cancel()
                                updateDownloadJob = null
                                updateDownloadState = UpdateDownloadState.Idle
                            }
                            dlState is UpdateDownloadState.ReadyToInstall -> {
                                when (launchApkInstaller(context, dlState.apkFile)) {
                                    ApkInstallLaunchResult.Launched -> {
                                        updateDownloadState = dlState.copy(needsUnknownSourcesPermission = false)
                                    }
                                    ApkInstallLaunchResult.NeedsPermission -> {
                                        updateDownloadState = dlState.copy(needsUnknownSourcesPermission = true)
                                    }
                                    ApkInstallLaunchResult.Failed -> {
                                        updateDownloadState = UpdateDownloadState.Failed("无法拉起系统安装器，请尝试在浏览器下载。")
                                    }
                                }
                            }
                            else -> triggerInAppApkDownload(updateResult)
                        }
                    },
                )

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        0f to accentColor.copy(alpha = if (isLight) 0.26f else 0.34f),
                                        1f to Color.Transparent,
                                    ),
                                    radius = size.minDimension * 0.72f,
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_squartor_about_icon),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = if (updateResult.errorMessage != null) {
                                "当前 v$aboutVersionName"
                            } else {
                                "v$aboutVersionName  →  ${updateResult.latestVersion}"
                            },
                            color = accentColor,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            style = TabularNumStyle,
                        )
                    }
                    if (updateResult.publishedDate.isNotBlank()) {
                        Spacer(modifier = Modifier.height(5.dp))
                        val sizeSuffix = if (updateResult.apkSizeBytes > 0L) {
                            " · ${formatUpdateTransferSize(updateResult.apkSizeBytes)}"
                        } else {
                            ""
                        }
                        Text(
                            text = "发布于 ${updateResult.publishedDate}$sizeSuffix · GitHub Release",
                            color = palette.muted,
                            fontSize = 11.5.sp,
                            style = TabularNumStyle,
                        )
                    }
                }

                if (dlState !is UpdateDownloadState.Idle) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val statusCardBg = if (isLight) {
                        Color.Black.copy(alpha = 0.045f)
                    } else {
                        Color.White.copy(alpha = 0.065f)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(statusCardBg)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        when (dlState) {
                            is UpdateDownloadState.Downloading -> {
                                val fraction = if (dlState.totalBytes > 0L) {
                                    (dlState.downloadedBytes.toFloat() / dlState.totalBytes.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                val pctText = if (dlState.totalBytes > 0L) "${(fraction * 100f).roundToInt()}%" else "下载中…"
                                val bytesText = if (dlState.totalBytes > 0L) {
                                    "${formatUpdateTransferSize(dlState.downloadedBytes)} / ${formatUpdateTransferSize(dlState.totalBytes)}"
                                } else {
                                    formatUpdateTransferSize(dlState.downloadedBytes)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "正在下载安装包 · $bytesText",
                                        color = palette.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        style = TabularNumStyle,
                                    )
                                    Text(
                                        text = pctText,
                                        color = accentColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        style = TabularNumStyle,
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
                                            .fillMaxWidth(fraction = fraction.coerceAtLeast(0.02f))
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(accentColor),
                                    )
                                }
                            }
                            is UpdateDownloadState.ReadyToInstall -> {
                                Text(
                                    text = if (dlState.needsUnknownSourcesPermission) {
                                        "安装包已就绪，请在系统设置开启「允许安装未知来源应用」后返回点击「安装」。"
                                    } else {
                                        "安装包已下载完成，如未自动弹出安装界面请点击右上角「安装」。"
                                    },
                                    color = palette.text,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                            is UpdateDownloadState.Failed -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = dlState.message,
                                        color = palette.muted,
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "浏览器打开",
                                        color = accentColor,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                openExternalUrl(context, updateResult.releaseUrl)
                                            }
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            UpdateDownloadState.Idle -> Unit
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(sheetHairline),
                )

                val formattedUpdateNotes = remember(updateResult.errorMessage, updateResult.releaseNotes, palette.text, accentColor) {
                    formatReleaseMarkdown(
                        raw = updateResult.errorMessage ?: updateResult.releaseNotes,
                        textColor = palette.text,
                        accentColor = accentColor,
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            drawRect(brush = updateNotesFadeMask, blendMode = BlendMode.DstIn)
                        }
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 12.dp),
                ) {
                    Text(
                        text = formattedUpdateNotes,
                        fontSize = 13.5.sp,
                        lineHeight = 20.5.sp,
                    )
                }
            }
        }
    }
}

private const val ABOUT_LIQUID_MESH_ORBS_AGSL = """
uniform float2 uRes;
uniform float uTime;
uniform float uIsLight;

float smootherstep(float e0, float e1, float x) {
    float t = clamp((x - e0) / max(e1 - e0, 0.0001), 0.0, 1.0);
    return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
}

float orbFalloff(float2 uv, float2 center, float radius, float aspect) {
    float2 d = (uv - center) * float2(1.0, aspect);
    float dist = length(d) / max(radius, 0.001);
    float falloff = 1.0 - smootherstep(0.0, 1.0, dist);
    return falloff * falloff;
}

float triDither(float2 p) {
    float n1 = fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453);
    float n2 = fract(sin(dot(p + 17.3, float2(39.3468, 11.135))) * 43758.5453);
    return (n1 + n2 - 1.0) * (0.85 / 255.0);
}

half4 main(float2 fragCoord) {
    float2 res = max(uRes, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float aspect = res.y / res.x;
    float t = uTime;

    // Three luminous translucent orbs orbiting smoothly on organic Lissajous paths
    float2 c1 = float2(0.32 + 0.28 * sin(t * 0.58), 0.26 + 0.14 * sin(t * 0.88));
    float2 c2 = float2(0.72 + 0.24 * cos(t * 0.48), 0.36 + 0.13 * sin(t * 0.66 + 1.4));
    float2 c3 = float2(0.48 + 0.26 * sin(t * 0.40 + 2.5), 0.18 + 0.11 * cos(t * 0.74));

    float w1 = orbFalloff(uv, c1, 0.78, aspect);
    float w2 = orbFalloff(uv, c2, 0.74, aspect);
    float w3 = orbFalloff(uv, c3, 0.72, aspect);

    float3 darkCol1 = float3(0.965, 0.424, 0.580);
    float3 darkCol2 = float3(0.984, 0.659, 0.502);
    float3 darkCol3 = float3(0.573, 0.596, 1.000);

    float3 lightCol1 = float3(0.957, 0.470, 0.620);
    float3 lightCol2 = float3(0.988, 0.690, 0.545);
    float3 lightCol3 = float3(0.620, 0.655, 0.988);

    float3 col1 = mix(darkCol1, lightCol1, uIsLight);
    float3 col2 = mix(darkCol2, lightCol2, uIsLight);
    float3 col3 = mix(darkCol3, lightCol3, uIsLight);

    float a1 = w1 * mix(0.56, 0.38, uIsLight);
    float a2 = w2 * mix(0.44, 0.34, uIsLight);
    float a3 = w3 * mix(0.44, 0.31, uIsLight);

    // Smooth optical screen-like fusion across all three orbs
    float3 accum = float3(0.0);
    accum = 1.0 - (1.0 - accum) * (1.0 - col1 * a1);
    accum = 1.0 - (1.0 - accum) * (1.0 - col2 * a2);
    accum = 1.0 - (1.0 - accum) * (1.0 - col3 * a3);

    float alpha = 1.0 - (1.0 - a1) * (1.0 - a2) * (1.0 - a3);
    float3 rgb = alpha > 0.001 ? clamp(accum / max(alpha, 0.001), 0.0, 1.0) : float3(0.0);

    // Seamless C2 bottom dissolution into page canvas
    float bottomFade = 1.0 - smootherstep(0.44, 0.98, uv.y);
    float outA = clamp(alpha * bottomFade, 0.0, 1.0);
    float d = triDither(fragCoord);
    float3 outRgb = clamp(rgb + d, 0.0, 1.0) * outA;
    return half4(half3(outRgb), half(outA));
}
"""

/**
 * Scheme B — Liquid Mesh Orbs: three translucent luminous orbs (sakura rose, warm peach,
 * cool lavender) gliding along organic Lissajous paths in a single-pass AGSL RuntimeShader
 * with OLED anti-banding dithering, falling back to native radial Canvas gradients below API 33.
 */
@Composable
private fun AboutLiquidMeshOrbsCanopy(
    isLight: Boolean,
    powerSave: Boolean,
    modifier: Modifier = Modifier,
) {
    val isRobolectric = remember {
        "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)
    }
    val timeSecState = remember { mutableFloatStateOf(0.8f) }
    LaunchedEffect(powerSave, isRobolectric) {
        if (powerSave || isRobolectric) return@LaunchedEffect
        var startNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos == 0L) startNanos = frameNanos
                val elapsedSec = ((frameNanos - startNanos) / 1_000_000_000.0).toFloat()
                // Wrap cleanly at a very long period (20 minutes) to preserve float precision forever
                timeSecState.floatValue = 0.8f + (elapsedSec % 1200f)
            }
        }
    }

    val useAgsl = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isRobolectric
    val agslShader = remember(useAgsl) {
        if (useAgsl) {
            runCatching { RuntimeShader(ABOUT_LIQUID_MESH_ORBS_AGSL) }.getOrNull()
        } else {
            null
        }
    }
    val agslPaint = remember(agslShader) {
        if (agslShader != null) {
            android.graphics.Paint().apply {
                isAntiAlias = true
                shader = agslShader
            }
        } else {
            null
        }
    }

    androidx.compose.foundation.Canvas(
        modifier = modifier.semantics { contentDescription = "SQuartor 液态流光氛围" },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas
        val t = timeSecState.floatValue
        if (agslShader != null && agslPaint != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            agslShader.setFloatUniform("uRes", w, h)
            agslShader.setFloatUniform("uTime", t)
            agslShader.setFloatUniform("uIsLight", if (isLight) 1f else 0f)
            drawContext.canvas.nativeCanvas.drawRect(0f, 0f, w, h, agslPaint)
        } else {
            val aScale = if (isLight) 0.72f else 1.0f
            val orbs = arrayOf(
                Triple(
                    androidx.compose.ui.geometry.Offset(
                        w * (0.32f + 0.28f * kotlin.math.sin(t * 0.58f)),
                        h * (0.26f + 0.14f * kotlin.math.sin(t * 0.88f)),
                    ),
                    w * 0.78f,
                    Color(if (isLight) 0xFFF4789E else 0xFFF66C94).copy(alpha = 0.48f * aScale),
                ),
                Triple(
                    androidx.compose.ui.geometry.Offset(
                        w * (0.72f + 0.24f * kotlin.math.cos(t * 0.48f)),
                        h * (0.36f + 0.13f * kotlin.math.sin(t * 0.66f + 1.4f)),
                    ),
                    w * 0.74f,
                    Color(if (isLight) 0xFFFCB08B else 0xFFFBA880).copy(alpha = 0.38f * aScale),
                ),
                Triple(
                    androidx.compose.ui.geometry.Offset(
                        w * (0.48f + 0.26f * kotlin.math.sin(t * 0.40f + 2.5f)),
                        h * (0.18f + 0.11f * kotlin.math.cos(t * 0.74f)),
                    ),
                    w * 0.72f,
                    Color(if (isLight) 0xFFA8B0FC else 0xFF9298FF).copy(alpha = 0.38f * aScale),
                ),
            )
            for ((center, radius, color) in orbs) {
                drawCircle(
                    brush = Brush.radialGradient(
                        0f to color,
                        0.5f to color.copy(alpha = color.alpha * 0.36f),
                        1f to Color.Transparent,
                        center = center,
                        radius = radius,
                    ),
                    radius = radius,
                    center = center,
                )
            }
        }
    }
}

