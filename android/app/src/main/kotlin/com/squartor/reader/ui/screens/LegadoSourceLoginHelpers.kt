package com.squartor.reader.ui.screens

import android.annotation.SuppressLint
import android.util.Log
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoLoginField
import com.squartor.reader.novel.LegadoRuleEngine
import com.squartor.reader.novel.LegadoSilentWebAuthRefresher
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.glass.GlassSceneBackdrop
import com.squartor.reader.ui.glass.LiquidGlassSheet
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.glass.squartorDirectoryExpandEnter
import com.squartor.reader.ui.glass.squartorDirectoryExpandExit
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorDimensions
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorZLayer
import kotlinx.coroutines.launch

/**
 * Unified Apple iOS 26 authentication host for Legado light-novel sources:
 * - **Form mode** (compact [LiquidGlassSheet]): single flat inset card for all `loginUi` fields,
 *   1-tap switch to Safari WebView login, and borderless inline login-state clearing (zero nested boxes).
 * - **WebView mode** (Option B [SafariImmersiveWebLoginOverlay]): full-screen 95%+ rounded-top
 *   browser viewport with bottom floating Liquid Glass dock (`× · domain · ↻` capsule + `···` & `✓`
 *   dual 44dp orbs), mirror-domain sync, manual Cookie paste, and zero dead pitch-black frames.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun LegadoSourceLoginDialog(
    visible: Boolean,
    source: LegadoBookSource?,
    repo: LegadoSourceRepository,
    palette: AppPalette,
    backdrop: GlassSceneBackdrop?,
    onLoginSuccess: (String) -> Unit,
    onLoginStateCleared: (() -> Unit)? = null,
    onSourceUrlUpdated: ((LegadoBookSource) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val accent = resolveAppleCrispAccentInk(palette, isDark)
    val solidAccentFill = resolveAppleSolidAccentFill(palette, isDark)
    val emeraldCol = SquartorSurfaces.success(isLight)
    val dangerCol = SquartorSurfaces.danger(isLight)
    val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.10f)

    var retainedSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    if (source != null) retainedSource = source
    val target = source ?: retainedSource ?: return

    val inputFields = remember(target.bookSourceUrl, target.loginUiFields) {
        target.loginUiFields.filter { f ->
            val t = f.type.trim().lowercase()
            t.isEmpty() || t == "text" || t == "password"
        }
    }
    val hasFormFields = inputFields.isNotEmpty()

    val formValues = remember(target.bookSourceUrl, inputFields) {
        mutableStateMapOf<String, String>().apply {
            inputFields.forEach { put(it.name, "") }
        }
    }
    var hasSavedLogin by remember(target.bookSourceUrl, visible) {
        mutableStateOf(repo.hasSavedLoginState(target.bookSourceUrl))
    }
    var submitting by remember(target.bookSourceUrl) { mutableStateOf(false) }
    var feedback by remember(target.bookSourceUrl) { mutableStateOf<String?>(null) }
    var feedbackIsError by remember(target.bookSourceUrl) { mutableStateOf(false) }

    val initialWebUrl = remember(target.bookSourceUrl, target.loginUrl) {
        val rawLogin = target.loginUrl.trim()
        val isJsLogin = rawLogin.startsWith("@js:", ignoreCase = true) ||
            rawLogin.startsWith("<js>", ignoreCase = true) ||
            rawLogin.contains("function login") ||
            rawLogin.contains("source.") ||
            rawLogin.contains("java.")
        val jsRelativeLoginPath = if (isJsLogin) {
            Regex("""bookSourceUrl\s*\+\s*['"](/[^'"\s]+)['"]""")
                .find(rawLogin)
                ?.groupValues
                ?.getOrNull(1)
                ?.takeIf { path -> !path.contains("/api/", ignoreCase = true) }
        } else {
            null
        }
        when {
            !isJsLogin && (rawLogin.startsWith("http://", ignoreCase = true) ||
                rawLogin.startsWith("https://", ignoreCase = true)) -> rawLogin
            !isJsLogin && rawLogin.startsWith("/") && target.bookSourceUrl.startsWith("http", ignoreCase = true) ->
                LegadoRuleEngine.resolveUrl(target.bookSourceUrl, rawLogin)
            jsRelativeLoginPath != null && target.bookSourceUrl.startsWith("http", ignoreCase = true) ->
                LegadoRuleEngine.resolveUrl(target.bookSourceUrl, jsRelativeLoginPath)
            target.bookSourceUrl.trim().startsWith("http://", ignoreCase = true) ||
                target.bookSourceUrl.trim().startsWith("https://", ignoreCase = true) -> target.bookSourceUrl.trim()
            else -> ""
        }
    }

    // Default ALL book sources with a web URL directly to full-screen Safari WebView login
    // so native password-manager autofill works out of the box.
    var activeTab by remember(target.bookSourceUrl, initialWebUrl, hasFormFields) {
        mutableStateOf(
            if (initialWebUrl.isNotBlank() || !hasFormFields) {
                LegadoLoginTab.WebView
            } else {
                LegadoLoginTab.Form
            },
        )
    }

    var currentWebUrl by remember(target.bookSourceUrl) { mutableStateOf(initialWebUrl) }
    var webViewRef by remember(target.bookSourceUrl) { mutableStateOf<WebView?>(null) }
    var webViewUserAgent by remember(target.bookSourceUrl) { mutableStateOf("") }
    var manualCookieInput by remember(target.bookSourceUrl) { mutableStateOf("") }

    val canSubmitForm = hasFormFields && !submitting && inputFields.any { formValues[it.name].orEmpty().isNotBlank() }

    fun clearSavedLogin() {
        repo.clearSourceLoginState(target.bookSourceUrl)
        webViewRef?.let { wv ->
            runCatching { wv.clearCache(true) }
        }
        hasSavedLogin = repo.hasSavedLoginState(target.bookSourceUrl)
        feedback = "已清除该书源的登录态与网页数据"
        feedbackIsError = false
        onLoginStateCleared?.invoke()
        scope.launch {
            wipeWebViewSessionNow(
                context = context,
                sourceKey = "legado::${target.bookSourceUrl}",
                target.bookSourceUrl,
                currentWebUrl,
                initialWebUrl,
            )
        }
    }

    fun submitFormLogin() {
        if (!canSubmitForm) return
        scope.launch {
            submitting = true
            feedback = null
            feedbackIsError = false
            val payload = LinkedHashMap<String, String>().apply {
                inputFields.forEach { f ->
                    put(f.name, formValues[f.name].orEmpty().trim())
                }
            }
            val result = runCatching {
                repo.executeSourceLogin(target.bookSourceUrl, payload)
            }.getOrElse { err ->
                Result.failure(err)
            }
            submitting = false
            result.onSuccess { msg ->
                val okText = msg.trim().ifBlank { "「${target.bookSourceName}」登录成功" }
                hasSavedLogin = repo.hasSavedLoginState(target.bookSourceUrl)
                feedback = okText
                feedbackIsError = false
                Toast.makeText(context, okText, Toast.LENGTH_SHORT).show()
                onLoginSuccess(okText)
            }.onFailure { err ->
                feedback = err.message?.takeIf { it.isNotBlank() }
                    ?: "登录失败，请检查账号密码或切换至「网页登录」过盾"
                feedbackIsError = true
            }
        }
    }

    fun finishSaveWebCredentials(
        mergedCookie: String,
        bearerToken: String?,
        webLocalStorage: Map<String, String> = emptyMap(),
    ) {
        val targetUrl = currentWebUrl.ifBlank { initialWebUrl.ifBlank { target.bookSourceUrl } }
        val extraHeaders = linkedMapOf<String, String>()
        if (webViewUserAgent.isNotBlank()) {
            extraHeaders["User-Agent"] = webViewUserAgent
        }
        if (!bearerToken.isNullOrBlank()) {
            extraHeaders["Authorization"] = "Bearer $bearerToken"
        }
        if (mergedCookie.isBlank() && bearerToken.isNullOrBlank()) {
            submitting = false
            feedback = "暂未读取到登录凭据，请先在网页中完成登录或验证"
            feedbackIsError = true
            return
        }
        var effectiveSourceUrl = target.bookSourceUrl
        val srcHost = extractHostLower(target.bookSourceUrl)
        val curHost = extractHostLower(targetUrl)
        val curOrigin = extractOriginUrl(targetUrl)
        var upgradedSource: LegadoBookSource? = null
        if (srcHost.isNotBlank() &&
            srcHost == curHost &&
            target.bookSourceUrl.startsWith("http://", ignoreCase = true) &&
            targetUrl.startsWith("https://", ignoreCase = true) &&
            curOrigin != null
        ) {
            repo.updateSourceUrl(target.bookSourceUrl, curOrigin).onSuccess { updated ->
                effectiveSourceUrl = updated.bookSourceUrl
                upgradedSource = updated
            }
        }
        runCatching {
            repo.importSourceCookies(
                sourceUrl = effectiveSourceUrl,
                targetUrl = targetUrl,
                rawCookieHeader = mergedCookie,
                extraHeaders = extraHeaders,
                webLocalStorage = webLocalStorage,
            )
        }.onSuccess {
            submitting = false
            hasSavedLogin = repo.hasSavedLoginState(effectiveSourceUrl)
            upgradedSource?.let { onSourceUrlUpdated?.invoke(it) }
            val okText = if (!bearerToken.isNullOrBlank() && mergedCookie.isBlank()) {
                "已同步「${target.bookSourceName}」登录 Token"
            } else {
                "已同步「${target.bookSourceName}」网页 Cookie"
            }
            Toast.makeText(context, okText, Toast.LENGTH_SHORT).show()
            onLoginSuccess(okText)
        }.onFailure { err ->
            submitting = false
            feedback = "保存凭据失败：${err.message ?: "未知错误"}"
            feedbackIsError = true
        }
    }

    fun saveCurrentWebViewCookies() {
        if (submitting) return
        val merged = collectMergedWebViewCookies(
            currentWebUrl,
            initialWebUrl,
            target.bookSourceUrl,
        )
        submitting = true
        feedback = null
        feedbackIsError = false
        val supportsBearer = target.loginUrl.contains("Bearer", ignoreCase = true) ||
            target.loginCheckJs.contains("Authorization", ignoreCase = true) ||
            target.header.contains("Authorization", ignoreCase = true) ||
            target.rawJson.contains("Bearer", ignoreCase = true)
        val wv = webViewRef
        if (wv != null) {
            wv.evaluateJavascript(LegadoSilentWebAuthRefresher.EXTRACT_AUTH_STORAGE_JS) { rawStorage ->
                val storageMap = LegadoSilentWebAuthRefresher.parseWebStorageJson(rawStorage)
                if (supportsBearer) {
                    wv.evaluateJavascript(LegadoSilentWebAuthRefresher.EXTRACT_JWT_JS) { rawJsOut ->
                        val jwt = rawJsOut
                            ?.trim()
                            ?.removeSurrounding("\"")
                            ?.takeIf { it.startsWith("eyJ") && it.count { ch -> ch == '.' } == 2 }
                        finishSaveWebCredentials(merged, jwt, storageMap)
                    }
                } else {
                    finishSaveWebCredentials(merged, null, storageMap)
                }
            }
        } else {
            finishSaveWebCredentials(merged, null)
        }
    }

    fun saveManualCookieString() {
        val raw = manualCookieInput.trim()
        if (raw.isEmpty() || submitting) return
        submitting = true
        feedback = null
        feedbackIsError = false
        val targetUrl = currentWebUrl.ifBlank { initialWebUrl.ifBlank { target.bookSourceUrl } }
        val extraHeaders = if (webViewUserAgent.isNotBlank()) {
            mapOf("User-Agent" to webViewUserAgent)
        } else {
            emptyMap()
        }
        runCatching {
            repo.importSourceCookies(
                sourceUrl = target.bookSourceUrl,
                targetUrl = targetUrl,
                rawCookieHeader = raw,
                extraHeaders = extraHeaders,
            )
        }.onSuccess {
            submitting = false
            manualCookieInput = ""
            hasSavedLogin = repo.hasSavedLoginState(target.bookSourceUrl)
            val okText = "已导入「${target.bookSourceName}」Cookie"
            Toast.makeText(context, okText, Toast.LENGTH_SHORT).show()
            onLoginSuccess(okText)
        }.onFailure { err ->
            submitting = false
            feedback = "导入失败：${err.message ?: "格式有误"}"
            feedbackIsError = true
        }
    }

    // 1. Compact Apple-grouped Form Sheet (only active when source defines `loginUi` and Form mode is selected)
    val showFormSheet = visible && source != null && activeTab == LegadoLoginTab.Form
    val sheetFrostTint = remember(isLight) {
        if (isLight) Color(0xFFF6F7FB).copy(alpha = 0.88f) else Color(0xFF1A1B24).copy(alpha = 0.84f)
    }
    LiquidGlassSheet(
        visible = showFormSheet,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = SquartorZLayer.RootModal,
        bottomPadding = 16.dp,
        showGrabber = true,
        horizontalPadding = SquartorSpacing.ScreenHorizontal,
        verticalPadding = 14.dp,
        tintOverride = if (backdrop != null) sheetFrostTint else Color.Unspecified,
        enableDragToDismiss = true,
    ) {
        val headerBtnBg by animateColorAsState(
            targetValue = if (canSubmitForm) {
                solidAccentFill
            } else {
                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
            },
            animationSpec = tween(200, easing = FastOutSlowInEasing),
            label = "legadoFormHeaderBtnBg",
        )
        val headerBtnTextColor by animateColorAsState(
            targetValue = if (canSubmitForm) {
                com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill)
            } else {
                palette.text.copy(alpha = 0.36f)
            },
            animationSpec = tween(200, easing = FastOutSlowInEasing),
            label = "legadoFormHeaderBtnInk",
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
                    .size(SquartorDimensions.SheetActionOrbSize)
                    .clip(CircleShape)
                    .background(neutralOrbBg)
                    .settingsSolidRowPressFeedback(
                        enabled = true,
                        palette = palette,
                        tintOnPress = false,
                        onClick = onDismiss,
                    ),
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "关闭",
                    tint = palette.text.copy(alpha = 0.78f),
                    modifier = Modifier.size(SquartorIconSizes.Inline),
                )
            }

            Text(
                text = target.bookSourceName.displayAppZh(),
                color = palette.text,
                style = opticalCenteredButtonTextStyle(SquartorTypography.SheetTitle.fontSize, FontWeight.Bold),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .height(SquartorDimensions.SheetActionOrbSize)
                    .clip(CircleShape)
                    .background(headerBtnBg)
                    .settingsSolidRowPressFeedback(
                        enabled = canSubmitForm,
                        palette = palette,
                        tintOnPress = false,
                        onClick = { submitFormLogin() },
                    )
                    .padding(horizontal = 14.dp),
            ) {
                AnimatedContent(
                    targetState = if (submitting) "登录中" else "登录",
                    transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(110)) },
                    label = "legadoFormSubmitLabel",
                ) { lbl ->
                    Text(
                        text = lbl,
                        color = headerBtnTextColor,
                        style = opticalCenteredButtonTextStyle(SquartorTypography.Subhead.fontSize, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }

        val insetShape = RoundedCornerShape(SquartorRadius.InsetGroup)
        val sheetScrollState = rememberScrollState()
        val sheetOverscrollMod = Modifier.shelfTanhVerticalOverscroll()
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .then(sheetOverscrollMod)
                    .verticalScroll(sheetScrollState),
            ) {
                // Single unified inset card for all login fields (zero stacked separate boxes!)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(insetShape)
                        .background(SquartorSurfaces.insetCard(isLight), insetShape),
                ) {
                    inputFields.forEachIndexed { idx, field ->
                        if (idx > 0) SettingsRowDivider(palette)
                        val isPwd = field.type.equals("password", ignoreCase = true)
                        LegadoGroupedFormFieldRow(
                            field = field,
                            value = formValues[field.name].orEmpty(),
                            onValueChange = { formValues[field.name] = it },
                            palette = palette,
                            accent = accent,
                            isPassword = isPwd,
                        )
                    }
                }

                // Clean single row to enter Option B full-screen Safari WebView login
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(insetShape)
                        .background(SquartorSurfaces.insetCard(isLight), insetShape),
                ) {
                    SettingsActionRow(
                        title = "网页 / Cookie 登录",
                        value = "验证码与过盾",
                        palette = palette,
                        onClick = {
                            feedback = null
                            activeTab = LegadoLoginTab.WebView
                        },
                    )
                }

                // Borderless quiet inline login state strip (zero nested pill inside box!)
                AnimatedVisibility(
                    visible = hasSavedLogin,
                    enter = squartorDirectoryExpandEnter(),
                    exit = squartorDirectoryExpandExit(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(emeraldCol),
                            )
                            Text(
                                text = "已保存登录态",
                                color = settingsSecondaryTextColor(palette),
                                style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                            )
                        }
                        Text(
                            text = "清除登录态",
                            color = dangerCol,
                            style = SquartorTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .settingsSolidRowPressFeedback(
                                    enabled = !submitting,
                                    palette = palette,
                                    scaleOnPress = false,
                                    tintOnPress = true,
                                    onClick = { clearSavedLogin() },
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !feedback.isNullOrBlank(),
                    enter = squartorDirectoryExpandEnter(),
                    exit = squartorDirectoryExpandExit(),
                ) {
                    val msgNow = feedback.orEmpty()
                    val isCaptchaHint = msgNow.contains("校验码") ||
                        msgNow.contains("验证码") ||
                        msgNow.contains("captcha", ignoreCase = true)
                    val suggestWebLogin = feedbackIsError &&
                        (isCaptchaHint ||
                            msgNow.contains("Cloudflare", ignoreCase = true) ||
                            msgNow.contains("防爬") ||
                            msgNow.contains("403") ||
                            msgNow.contains("网页"))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = msgNow,
                            color = if (feedbackIsError) dangerCol else accent,
                            style = SquartorTypography.Caption,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        if (suggestWebLogin) {
                            Ios27GlassCapsuleButton(
                                text = if (isCaptchaHint) "切到网页填验证码登录" else "切到网页过盾登录",
                                palette = palette,
                                prominent = true,
                                onClick = {
                                    activeTab = LegadoLoginTab.WebView
                                    feedback = null
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

    // 2. Full-Screen Safari Immersive WebView Overlay (Option B)
    val showWebOverlay = visible && source != null && activeTab == LegadoLoginTab.WebView
    val srcHost = extractHostLower(target.bookSourceUrl)
    val srcOrigin = extractOriginUrl(target.bookSourceUrl)
    val curHost = extractHostLower(currentWebUrl)
    val curOrigin = extractOriginUrl(currentWebUrl)
    val mirrorOriginForBanner = if (
        srcHost.isNotBlank() &&
        curHost.isNotBlank() &&
        curOrigin != null &&
        !curOrigin.equals(srcOrigin, ignoreCase = true) &&
        !curHost.startsWith("auth.") &&
        !curHost.contains("cloudflare")
    ) {
        curOrigin
    } else {
        null
    }

    val savedSeedCookieHeader = remember(target.bookSourceUrl, initialWebUrl, hasSavedLogin, showWebOverlay) {
        if (hasSavedLogin && showWebOverlay) {
            repo.buildSavedSeedCookieHeader(target.bookSourceUrl, initialWebUrl)
        } else {
            ""
        }
    }
    val savedSeedLocalStorage = remember(target.bookSourceUrl, hasSavedLogin, showWebOverlay) {
        if (hasSavedLogin && showWebOverlay) {
            repo.findSavedWebLocalStorage(target.bookSourceUrl)
        } else {
            emptyMap()
        }
    }

    SafariImmersiveWebLoginOverlay(
        visible = showWebOverlay,
        sessionKey = "legado::${target.bookSourceUrl}",
        sourceTitle = target.bookSourceName.displayAppZh(),
        initialUrl = initialWebUrl,
        palette = palette,
        hasSavedLogin = hasSavedLogin,
        submitting = submitting,
        saveEnabled = !submitting && (initialWebUrl.isNotBlank() || currentWebUrl.isNotBlank() || manualCookieInput.isNotBlank()),
        feedbackMessage = feedback,
        feedbackIsError = feedbackIsError,
        onDismissFeedback = { feedback = null },
        supportsManualCookie = true,
        manualCookieInput = manualCookieInput,
        onManualCookieInputChange = { manualCookieInput = it },
        onImportManualCookie = { saveManualCookieString() },
        mirrorSyncOrigin = mirrorOriginForBanner,
        seedCookieHeader = savedSeedCookieHeader,
        seedLocalStorage = savedSeedLocalStorage,
        seedUrls = listOfNotNull(
            target.bookSourceUrl.takeIf { it.isNotBlank() },
            initialWebUrl.takeIf { it.isNotBlank() },
        ),
        onApplyMirrorSync = { origin ->
            repo.updateSourceUrl(target.bookSourceUrl, origin)
                .onSuccess { updated ->
                    feedback = "已将书源地址更新为 ${updated.bookSourceUrl}"
                    feedbackIsError = false
                    onSourceUrlUpdated?.invoke(updated)
                }
                .onFailure { err ->
                    feedback = err.message ?: "更新源地址失败"
                    feedbackIsError = true
                }
        },
        onWebUrlChanged = { u, _ ->
            currentWebUrl = u
            Log.i("SquartorWebLogin", "start=$u ${summarizeCookieKeysForLog(u)}")
        },
        onWebPageFinished = { u, _, _ ->
            currentWebUrl = u
            if (u.isNotBlank()) {
                Log.i("SquartorWebLogin", "finish=$u ${summarizeCookieKeysForLog(u)}")
            }
        },
        onWebViewReady = { wv, ua ->
            webViewRef = wv
            if (ua.isNotBlank()) webViewUserAgent = ua
        },
        onWebResourceLogged = { u ->
            if (u.contains("checkcode", ignoreCase = true) ||
                u.contains("captcha", ignoreCase = true) ||
                u.contains("login", ignoreCase = true)
            ) {
                Log.i("SquartorWebLogin", "res=$u ${summarizeCookieKeysForLog(u)}")
            }
        },
        onJsDialogMessage = { msg ->
            feedback = msg
            feedbackIsError = false
        },
        injectLegacyFixes = true,
        onSave = {
            if (initialWebUrl.isNotBlank() || currentWebUrl.isNotBlank()) {
                saveCurrentWebViewCookies()
            } else {
                saveManualCookieString()
            }
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun LegadoGroupedFormFieldRow(
    field: LegadoLoginField,
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    accent: Color,
    isPassword: Boolean,
) {
    val isLight = palette.isLight
    var passwordVisible by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SquartorDimensions.RowStandard)
            .padding(horizontal = SquartorSpacing.Md, vertical = 10.dp),
    ) {
        Text(
            text = field.name,
            color = palette.text,
            style = SquartorTypography.Body.copy(fontWeight = FontWeight.Medium),
            modifier = Modifier
                .width(72.dp)
                .padding(end = SquartorSpacing.Xs),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .weight(1f)
                .clipToBounds(),
        ) {
            if (value.isEmpty()) {
                Text(
                    text = "输入${field.name}",
                    color = palette.muted.copy(alpha = 0.62f),
                    style = SquartorTypography.Body,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                visualTransformation = if (isPassword && !passwordVisible) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                },
                textStyle = SquartorTypography.Body.copy(color = palette.text),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (isPassword) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { passwordVisible = !passwordVisible },
            ) {
                Icon(
                    imageVector = if (passwordVisible) SquartorIcons.VisibilityOff else SquartorIcons.Visibility,
                    contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                    tint = palette.text.copy(alpha = 0.56f),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
        if (value.isNotEmpty()) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onValueChange("") },
            ) {
                Icon(
                    imageVector = SquartorIcons.Close,
                    contentDescription = "清空${field.name}",
                    tint = palette.text.copy(alpha = 0.58f),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}
