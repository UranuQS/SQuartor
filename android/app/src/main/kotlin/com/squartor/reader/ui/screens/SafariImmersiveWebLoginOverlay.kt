package com.squartor.reader.ui.screens

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.squartor.reader.model.AppPalette
import com.squartor.reader.ui.glass.Ios27GlassVariant
import com.squartor.reader.ui.glass.LiquidGlassActivityIndicator
import com.squartor.reader.ui.glass.LiquidGlassCapsule
import com.squartor.reader.ui.glass.LiquidGlassContactGroup
import com.squartor.reader.ui.glass.LiquidGlassFullScreenOverlay
import com.squartor.reader.ui.glass.LiquidGlassOrb
import com.squartor.reader.ui.glass.LocalReadingStyle
import com.squartor.reader.ui.glass.ProvideSubpageGlassPreBlur
import com.squartor.reader.ui.glass.rememberSubpageGlassPreBlurBundle
import com.squartor.reader.ui.glass.resolveAppleCrispAccentInk
import com.squartor.reader.ui.glass.resolveAppleSolidAccentFill
import com.squartor.reader.ui.glass.subpageGlassSceneBackdrop
import com.squartor.reader.ui.icons.SquartorIcons
import com.squartor.reader.ui.theme.SquartorIconSizes
import com.squartor.reader.ui.theme.SquartorMotion
import com.squartor.reader.ui.theme.SquartorRadius
import com.squartor.reader.ui.theme.SquartorSpacing
import com.squartor.reader.ui.theme.SquartorSurfaces
import com.squartor.reader.ui.theme.SquartorTypography
import com.squartor.reader.ui.theme.SquartorZLayer
import kotlinx.coroutines.delay

private const val WEBVIEW_SAFARI_BOTTOM_INSET_JS = """
(function(){
  try {
    if (!document || !document.head) return;
    if (!document.getElementById('squartor-safari-bottom-inset')) {
      var st = document.createElement('style');
      st.id = 'squartor-safari-bottom-inset';
      st.textContent = 'body { padding-bottom: 92px !important; }';
      document.head.appendChild(st);
    }
  } catch (e) {}
})();
"""

/**
 * Shared iOS 26 Safari-style full-screen immersive WebView login overlay:
 * - Zero top chrome bar: edge-to-edge rounded-top WebView fills ~95% of screen height.
 * - Eliminates dead pitch-black frames with a matched loading surface, slow-load guidance,
 *   and inline retry/error state.
 * - Floating bottom Liquid Glass dock inside a single-pass AGSL [LiquidGlassContactGroup]:
 *   - Left capsule: `[×]` close · `(●) domain` (tap to edit URL) · `[↻]` reload
 *   - Right 44dp `.glassProminent` orb: accent `[✓]` save.
 */
@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SafariImmersiveWebLoginOverlay(
    visible: Boolean,
    sessionKey: String,
    sourceTitle: String,
    initialUrl: String,
    palette: AppPalette,
    hasSavedLogin: Boolean,
    submitting: Boolean,
    saveEnabled: Boolean,
    feedbackMessage: String?,
    feedbackIsError: Boolean,
    onDismissFeedback: () -> Unit,
    supportsManualCookie: Boolean = false,
    manualCookieInput: String = "",
    onManualCookieInputChange: ((String) -> Unit)? = null,
    onImportManualCookie: (() -> Unit)? = null,
    mirrorSyncOrigin: String? = null,
    onApplyMirrorSync: ((String) -> Unit)? = null,
    onWebUrlChanged: (url: String, title: String) -> Unit = { _, _ -> },
    onWebPageFinished: (url: String, title: String, webView: WebView?) -> Unit = { _, _, _ -> },
    onWebViewReady: (webView: WebView?, userAgent: String) -> Unit = { _, _ -> },
    onWebResourceLogged: ((url: String) -> Unit)? = null,
    onJsDialogMessage: ((String) -> Unit)? = null,
    injectLegacyFixes: Boolean = false,
    seedCookieHeader: String = "",
    seedLocalStorage: Map<String, String> = emptyMap(),
    seedUrls: List<String> = emptyList(),
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    LiquidGlassFullScreenOverlay(
        visible = visible,
        palette = palette,
        zIndex = SquartorZLayer.RootModal,
        onDismissRequest = onDismiss,
    ) {
        val isDark = !palette.isLight
        val isLight = palette.isLight
        val accent = resolveAppleCrispAccentInk(palette, isDark)
        val solidAccentFill = resolveAppleSolidAccentFill(palette, isDark)
        val emeraldCol = SquartorSurfaces.success(isLight)
        val dangerCol = SquartorSurfaces.danger(isLight)
        val context = LocalContext.current
        val focusManager = LocalFocusManager.current

        val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
        val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
        val topInset = maxOf(statusTopInset, cutoutTopInset)

        val viewportSurfaceBg = if (isDark) Color(0xFF14151B) else Color.White
        val viewportSurfaceArgb = if (isDark) android.graphics.Color.parseColor("#14151B") else android.graphics.Color.WHITE
        val readingStyle = LocalReadingStyle.current
        val dockPrimaryInk = if (isDark) Color.White else Color(0xFF1C1C1E)
        val dockSecondaryInk = if (isDark) Color.White.copy(alpha = 0.80f) else Color(0xFF1C1C1E).copy(alpha = 0.78f)
        val floatingTrayBg = if (isDark) Color(0xFF1B1C24).copy(alpha = 0.96f) else Color(0xFFFAFAFC).copy(alpha = 0.97f)
        val inputFieldBg = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.055f)

        var currentUrl by remember(sessionKey) { mutableStateOf(initialUrl) }
        var urlDraft by remember(sessionKey) { mutableStateOf(initialUrl) }
        var urlEditorOpen by remember(sessionKey) { mutableStateOf(false) }
        var manualCookieOpen by remember(sessionKey) { mutableStateOf(supportsManualCookie && initialUrl.isBlank()) }
        var webProgress by remember(sessionKey) { mutableIntStateOf(0) }
        var isWipingOrigin by remember(sessionKey) {
            mutableStateOf(initialUrl.isNotBlank() && hasPendingWebStorageWipe(context, initialUrl))
        }
        var pendingClearHistoryAfterWipe by remember(sessionKey) { mutableStateOf(isWipingOrigin) }
        var pageCommitted by remember(sessionKey) { mutableStateOf(initialUrl.isBlank()) }
        var loadErrorMessage by remember(sessionKey) { mutableStateOf<String?>(null) }
        var slowLoadingHint by remember(sessionKey) { mutableStateOf(false) }
        var webCanGoBack by remember(sessionKey) { mutableStateOf(false) }
        var webViewRef by remember(sessionKey) { mutableStateOf<WebView?>(null) }

        LaunchedEffect(sessionKey, currentUrl, pageCommitted, loadErrorMessage) {
            if (!pageCommitted && loadErrorMessage == null && currentUrl.isNotBlank()) {
                slowLoadingHint = false
                delay(7500L)
                if (!pageCommitted && loadErrorMessage == null) {
                    slowLoadingHint = true
                }
            } else {
                slowLoadingHint = false
            }
        }

        DisposableEffect(sessionKey) {
            onDispose {
                webViewRef?.let { wv ->
                    runCatching {
                        wv.stopLoading()
                        wv.destroy()
                    }
                }
                webViewRef = null
                onWebViewReady(null, "")
            }
        }

        fun navigateToUrl(rawInput: String) {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return
            val resolved = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
            currentUrl = resolved
            urlDraft = resolved
            loadErrorMessage = null
            pageCommitted = false
            slowLoadingHint = false
            urlEditorOpen = false
            focusManager.clearFocus()
            onDismissFeedback()
            webViewRef?.loadUrl(resolved)
        }

        fun reloadWebView() {
            loadErrorMessage = null
            pageCommitted = false
            slowLoadingHint = false
            onDismissFeedback()
            val wv = webViewRef
            if (wv != null) {
                if (wv.url.isNullOrBlank() && currentUrl.isNotBlank()) {
                    wv.loadUrl(currentUrl)
                } else {
                    wv.reload()
                }
            }
        }

        BackHandler(enabled = visible) {
            when {
                urlEditorOpen -> {
                    focusManager.clearFocus()
                    urlEditorOpen = false
                }
                manualCookieOpen && initialUrl.isNotBlank() -> {
                    focusManager.clearFocus()
                    manualCookieOpen = false
                }
                webCanGoBack -> webViewRef?.goBack()
                else -> onDismiss()
            }
        }

        val displayHost = remember(currentUrl, sourceTitle) {
            val host = currentUrl.trim()
                .substringAfter("://", "")
                .substringBefore('/')
                .removePrefix("www.")
            host.ifBlank { sourceTitle }
        }

        val webPreBlurBundle = rememberSubpageGlassPreBlurBundle(
            readingStyle = readingStyle,
            isLight = isLight,
            enabled = true,
        )
        val webEffectiveBackdrop = webPreBlurBundle.effectiveBackdrop

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topInset + 14.dp),
        ) {
            // Full-screen rounded-top WebView stage:
            // WebView uses `View.LAYER_TYPE_HARDWARE` (QWEA0/Liquid-Glass-Android functor isolation)
            // so Chromium rasterizes DrawWebViewFunctor once into its own GPU hardware texture;
            // `subpageGlassSceneBackdrop` safely pre-blurs the bottom band on GPU for 100% live
            // single-pass AGSL Liquid Glass refraction directly over the scrolling webpage!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .subpageGlassSceneBackdrop(
                        bundle = webPreBlurBundle,
                        fullFrameBakeProvider = { false },
                        topBandDp = 1.dp,
                        bottomBandDp = 196.dp,
                        topOnly = false,
                        useHeroPatchFreeze = false,
                    )
                    .background(viewportSurfaceBg),
            ) {
                    if (initialUrl.isNotBlank() || currentUrl.isNotBlank()) {
                        key(sessionKey) {
                            AndroidView(
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                        )
                                        setBackgroundColor(viewportSurfaceArgb)
                                        // Isolate Chromium's DrawWebViewFunctor into its own GPU hardware texture
                                        // layer so downstream AGSL backdrop sampling reads the cached texture
                                        // without triggering mutual constraint-mismatch redraws or flicker.
                                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                            settings.offscreenPreRaster = true
                                        }
                                        setOnScrollChangeListener { _, _, _, _, _ ->
                                            webPreBlurBundle.requestRefresh()
                                        }
                                        isFocusable = true
                                        isFocusableInTouchMode = true
                                        isVerticalScrollBarEnabled = true
                                        setOnTouchListener { v, ev ->
                                            if (ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE) {
                                                v.parent?.requestDisallowInterceptTouchEvent(true)
                                            }
                                            false
                                        }
                                        settings.javaScriptEnabled = true
                                        settings.javaScriptCanOpenWindowsAutomatically = true
                                        settings.setSupportMultipleWindows(false)
                                        settings.domStorageEnabled = true
                                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = true
                                        settings.builtInZoomControls = true
                                        settings.displayZoomControls = false
                                        val cleanUa = settings.userAgentString.orEmpty()
                                            .replace("; wv)", ")")
                                            .replace("; wv;", ";")
                                            .replace(Regex("""\bVersion/\d+(?:\.\d+)*\s+"""), "")
                                        if (cleanUa.isNotBlank()) {
                                            settings.userAgentString = cleanUa
                                        }
                                        val ua = settings.userAgentString.orEmpty()
                                        val cm = CookieManager.getInstance()
                                        cm.setAcceptCookie(true)
                                        cm.setAcceptThirdPartyCookies(this, true)
                                        if (!isWipingOrigin && hasSavedLogin && seedCookieHeader.isNotBlank()) {
                                            val cookieSeedUrls = buildList {
                                                if (initialUrl.isNotBlank()) add(initialUrl)
                                                addAll(seedUrls)
                                            }
                                            com.squartor.reader.novel.LegadoSilentWebAuthRefresher
                                                .seedAndroidWebViewCookies(cookieSeedUrls, seedCookieHeader)
                                        }
                                        var localStorageSeededOnce = false
                                        var wipeCompletedLocally = !isWipingOrigin
                                        var finishWipeRunnable: Runnable? = null
                                        fun finishPreLoadWipeAndNavigate(wv: WebView) {
                                            if (wipeCompletedLocally) return
                                            wipeCompletedLocally = true
                                            finishWipeRunnable?.let { wv.removeCallbacks(it) }
                                            finishWipeRunnable = null
                                            consumePendingWebStorageWipe(ctx, initialUrl)
                                            runCatching { wv.clearCache(true) }
                                            runCatching { CookieManager.getInstance().flush() }
                                            isWipingOrigin = false
                                            pageCommitted = false
                                            if (initialUrl.isNotBlank()) {
                                                wv.loadUrl(initialUrl)
                                            }
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldInterceptRequest(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                            ): WebResourceResponse? {
                                                val reqUrl = request?.url?.toString().orEmpty()
                                                if (isSyntheticWipeUrl(reqUrl)) {
                                                    return buildSyntheticWipeResponse(extractHostLower(reqUrl))
                                                }
                                                return super.shouldInterceptRequest(view, request)
                                            }

                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                            ): Boolean {
                                                val u = request?.url?.toString().orEmpty()
                                                return !(u.startsWith("http://", ignoreCase = true) ||
                                                    u.startsWith("https://", ignoreCase = true))
                                            }

                                            override fun onLoadResource(view: WebView?, url: String?) {
                                                val u = url.orEmpty()
                                                if (u.isNotBlank() && !isSyntheticWipeUrl(u)) {
                                                    onWebResourceLogged?.invoke(u)
                                                }
                                            }

                                            override fun onPageStarted(
                                                view: WebView?,
                                                url: String?,
                                                favicon: Bitmap?,
                                            ) {
                                                val raw = url.orEmpty()
                                                if (isSyntheticWipeUrl(raw)) return
                                                if (raw.isNotBlank()) {
                                                    recordLoginVisitedHost(ctx, sessionKey, raw)
                                                    currentUrl = raw
                                                    if (!urlEditorOpen) urlDraft = raw
                                                    onWebUrlChanged(raw, view?.title.orEmpty())
                                                }
                                                loadErrorMessage = null
                                                webCanGoBack = view?.canGoBack() == true
                                            }

                                            override fun onPageCommitVisible(view: WebView?, url: String?) {
                                                val raw = url.orEmpty()
                                                if (isSyntheticWipeUrl(raw) || isWipingOrigin) return
                                                pageCommitted = true
                                                webPreBlurBundle.requestRefresh()
                                                view?.evaluateJavascript(WEBVIEW_SAFARI_BOTTOM_INSET_JS, null)
                                                if (injectLegacyFixes) {
                                                    view?.evaluateJavascript(WEBVIEW_DVH_POLYFILL_JS, null)
                                                    if (raw.startsWith("http://", ignoreCase = true)) {
                                                        view?.evaluateJavascript(WEBVIEW_UPGRADE_HTTP_FORM_TO_HTTPS_JS, null)
                                                    }
                                                }
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                val raw = url.orEmpty()
                                                if (isSyntheticWipeUrl(raw)) {
                                                    if (view != null && !wipeCompletedLocally) {
                                                        val fallback = Runnable { finishPreLoadWipeAndNavigate(view) }
                                                        finishWipeRunnable?.let { view.removeCallbacks(it) }
                                                        finishWipeRunnable = fallback
                                                        view.postDelayed(fallback, 850L)
                                                    }
                                                    return
                                                }
                                                if (isWipingOrigin) return
                                                if (pendingClearHistoryAfterWipe) {
                                                    pendingClearHistoryAfterWipe = false
                                                    runCatching { view?.clearHistory() }
                                                }
                                                pageCommitted = true
                                                val resolvedUrl = raw.ifBlank { currentUrl }
                                                val title = view?.title.orEmpty()
                                                if (resolvedUrl.isNotBlank()) {
                                                    recordLoginVisitedHost(ctx, sessionKey, resolvedUrl)
                                                    currentUrl = resolvedUrl
                                                    if (!urlEditorOpen) urlDraft = resolvedUrl
                                                }
                                                webCanGoBack = view?.canGoBack() == true
                                                view?.evaluateJavascript(WEBVIEW_SAFARI_BOTTOM_INSET_JS, null)
                                                if (injectLegacyFixes) {
                                                    view?.evaluateJavascript(WEBVIEW_DVH_POLYFILL_JS, null)
                                                    if (resolvedUrl.startsWith("http://", ignoreCase = true)) {
                                                        view?.evaluateJavascript(WEBVIEW_UPGRADE_HTTP_FORM_TO_HTTPS_JS, null)
                                                    }
                                                }
                                                runCatching { CookieManager.getInstance().flush() }
                                                webPreBlurBundle.requestRefresh()
                                                if (!localStorageSeededOnce &&
                                                    hasSavedLogin &&
                                                    seedLocalStorage.isNotEmpty() &&
                                                    view != null &&
                                                    resolvedUrl.startsWith("http", ignoreCase = true)
                                                ) {
                                                    localStorageSeededOnce = true
                                                    val seedJs = com.squartor.reader.novel.LegadoSilentWebAuthRefresher
                                                        .buildSeedLocalStorageJs(seedLocalStorage)
                                                    runCatching {
                                                        view.evaluateJavascript(seedJs) { rawSeeded ->
                                                            val count = rawSeeded?.trim()?.toIntOrNull() ?: 0
                                                            if (count > 0) {
                                                                view.reload()
                                                            }
                                                        }
                                                    }
                                                }
                                                onWebPageFinished(resolvedUrl, title, view)
                                            }

                                            override fun onReceivedError(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                                error: WebResourceError?,
                                            ) {
                                                val reqUrl = request?.url?.toString().orEmpty()
                                                if (isSyntheticWipeUrl(reqUrl)) return
                                                if (request?.isForMainFrame == true) {
                                                    val desc = error?.description?.toString().orEmpty()
                                                    loadErrorMessage = desc.ifBlank { "网络连接超时或站点不可达" }
                                                }
                                            }
                                        }
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                if (isWipingOrigin) return
                                                webProgress = newProgress
                                                if (newProgress >= 80) {
                                                    pageCommitted = true
                                                }
                                            }

                                            override fun onReceivedTitle(view: WebView?, title: String?) {
                                                if (!wipeCompletedLocally && title == WEBVIEW_WIPE_DONE_MARKER && view != null) {
                                                    finishPreLoadWipeAndNavigate(view)
                                                }
                                            }

                                            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                                                if (!wipeCompletedLocally && consoleMessage?.message() == WEBVIEW_WIPE_DONE_MARKER) {
                                                    webViewRef?.let { finishPreLoadWipeAndNavigate(it) }
                                                    return true
                                                }
                                                return super.onConsoleMessage(consoleMessage)
                                            }

                                            override fun onJsAlert(
                                                view: WebView?,
                                                url: String?,
                                                message: String?,
                                                result: JsResult?,
                                            ): Boolean {
                                                if (!message.isNullOrBlank()) onJsDialogMessage?.invoke(message)
                                                result?.confirm()
                                                return true
                                            }

                                            override fun onJsConfirm(
                                                view: WebView?,
                                                url: String?,
                                                message: String?,
                                                result: JsResult?,
                                            ): Boolean {
                                                if (!message.isNullOrBlank()) onJsDialogMessage?.invoke(message)
                                                result?.confirm()
                                                return true
                                            }
                                        }
                                        webViewRef = this
                                        onWebViewReady(this, ua)
                                        if (initialUrl.isNotBlank()) {
                                            if (isWipingOrigin) {
                                                val wipeUrl = buildSyntheticWipeUrl(initialUrl)
                                                if (wipeUrl.isNotBlank()) {
                                                    val fallback = Runnable { finishPreLoadWipeAndNavigate(this) }
                                                    finishWipeRunnable = fallback
                                                    postDelayed(fallback, 1500L)
                                                    loadUrl(wipeUrl)
                                                } else {
                                                    finishPreLoadWipeAndNavigate(this)
                                                }
                                            } else {
                                                loadUrl(initialUrl)
                                            }
                                        }
                                    }
                                },
                                onRelease = { wv ->
                                    runCatching {
                                        wv.setOnScrollChangeListener(null)
                                        wv.setLayerType(View.LAYER_TYPE_NONE, null)
                                        wv.stopLoading()
                                        wv.destroy()
                                    }
                                    if (webViewRef === wv) {
                                        webViewRef = null
                                        onWebViewReady(null, "")
                                    }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 32.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = sourceTitle,
                                    color = palette.text,
                                    style = SquartorTypography.SheetTitle,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "该书源未配置登录网页，可在下方手动粘贴 Cookie，或点击地址栏输入镜像网址。",
                                    color = settingsSecondaryTextColor(palette),
                                    style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }

                    // Matched loading veil before first WebView paint (eliminates pitch-black brick!)
                    AnimatedVisibility(
                        visible = (isWipingOrigin || !pageCommitted) && loadErrorMessage == null && (initialUrl.isNotBlank() || currentUrl.isNotBlank()),
                        enter = fadeIn(tween(150)),
                        exit = fadeOut(tween(220)),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(viewportSurfaceBg)
                                .padding(horizontal = 32.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LiquidGlassActivityIndicator(
                                    color = accent,
                                    size = 26.dp,
                                )
                                Text(
                                    text = "正在加载 $displayHost…",
                                    color = settingsSecondaryTextColor(palette),
                                    style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                AnimatedVisibility(visible = slowLoadingHint) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(top = 4.dp),
                                    ) {
                                        Text(
                                            text = "站点响应较慢，可轻点下方域名切换镜像网址，或重试加载。",
                                            color = settingsSecondaryTextColor(palette).copy(alpha = 0.85f),
                                            style = SquartorTypography.Caption,
                                            textAlign = TextAlign.Center,
                                        )
                                        Ios27GlassCapsuleButton(
                                            text = "重新加载",
                                            palette = palette,
                                            compact = true,
                                            onClick = ::reloadWebView,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Clean inline error overlay when main-frame load fails
                    AnimatedVisibility(
                        visible = loadErrorMessage != null,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(150)),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(viewportSurfaceBg)
                                .padding(horizontal = 32.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "登录页加载失败",
                                    color = palette.text,
                                    style = SquartorTypography.SheetTitle,
                                )
                                Text(
                                    text = loadErrorMessage.orEmpty(),
                                    color = settingsSecondaryTextColor(palette),
                                    style = SquartorTypography.Caption,
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(top = 4.dp),
                                ) {
                                    Ios27GlassCapsuleButton(
                                        text = "重试",
                                        palette = palette,
                                        compact = true,
                                        prominent = true,
                                        onClick = ::reloadWebView,
                                    )
                                    if (supportsManualCookie) {
                                        Ios27GlassCapsuleButton(
                                            text = "粘贴 Cookie",
                                            palette = palette,
                                            compact = true,
                                            onClick = { manualCookieOpen = true },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Ultra-thin top progress hairline while page loads
                    val progressAlpha by animateFloatAsState(
                        targetValue = if (webProgress in 1..99 && pageCommitted) 1f else 0f,
                        animationSpec = tween(180),
                        label = "safariWebProgressAlpha",
                    )
                    if (progressAlpha > 0.01f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth((webProgress / 100f).coerceIn(0.06f, 1f))
                                .height(2.5.dp)
                                .graphicsLayer { alpha = progressAlpha }
                                .background(accent),
                        )
                    }
                }

                // Floating Bottom Chrome Stack (OUTSIDE recorded backdrop -> true live AGSL refraction!)
                ProvideSubpageGlassPreBlur(webPreBlurBundle) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .imePadding()
                                .navigationBarsPadding()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                    // Optional Mirror Domain Sync floating pill
                    AnimatedVisibility(
                        visible = !mirrorSyncOrigin.isNullOrBlank() && onApplyMirrorSync != null,
                        enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 2 } + fadeIn(tween(180)),
                        exit = slideOutVertically(spring(dampingRatio = 0.90f, stiffness = 460f)) { it / 2 } + fadeOut(tween(140)),
                    ) {
                        val origin = mirrorSyncOrigin.orEmpty()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(floatingTrayBg)
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "已切换至 $origin",
                                color = palette.text,
                                style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .background(solidAccentFill)
                                    .settingsSolidRowPressFeedback(
                                        enabled = true,
                                        palette = palette,
                                        tintOnPress = false,
                                        onClick = { onApplyMirrorSync?.invoke(origin) },
                                    )
                                    .padding(horizontal = 11.dp),
                            ) {
                                Text(
                                    text = "设为书源域名",
                                    color = com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill),
                                    style = SquartorTypography.MicroBadge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Optional transient Feedback floating pill
                    AnimatedVisibility(
                        visible = !feedbackMessage.isNullOrBlank(),
                        enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 2 } + fadeIn(tween(180)),
                        exit = slideOutVertically(spring(dampingRatio = 0.90f, stiffness = 460f)) { it / 2 } + fadeOut(tween(140)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(floatingTrayBg)
                                .settingsSolidRowPressFeedback(
                                    enabled = true,
                                    palette = palette,
                                    scaleOnPress = false,
                                    tintOnPress = true,
                                    onClick = onDismissFeedback,
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Text(
                                text = feedbackMessage.orEmpty(),
                                color = if (feedbackIsError) dangerCol else palette.text,
                                style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = SquartorIcons.Close,
                                contentDescription = "关闭提示",
                                tint = palette.muted,
                                modifier = Modifier.size(SquartorIconSizes.Inline),
                            )
                        }
                    }

                    // Expandable floating URL Editor tray (never resizes WebView!)
                    AnimatedVisibility(
                        visible = urlEditorOpen,
                        enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 2 } + fadeIn(tween(180)),
                        exit = slideOutVertically(spring(dampingRatio = 0.90f, stiffness = 460f)) { it / 2 } + fadeOut(tween(140)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(SquartorRadius.Card))
                                .background(floatingTrayBg)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 38.dp)
                                    .clip(CircleShape)
                                    .background(inputFieldBg)
                                    .padding(horizontal = 13.dp),
                            ) {
                                if (urlDraft.isEmpty()) {
                                    Text(
                                        text = "输入登录或镜像网址",
                                        color = palette.muted.copy(alpha = 0.62f),
                                        style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = urlDraft,
                                    onValueChange = { urlDraft = it },
                                    singleLine = true,
                                    textStyle = SquartorTypography.Subhead.copy(color = palette.text),
                                    cursorBrush = SolidColor(accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(onGo = { navigateToUrl(urlDraft) }),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            val canGo = urlDraft.isNotBlank()
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .background(if (canGo) solidAccentFill else inputFieldBg)
                                    .settingsSolidRowPressFeedback(
                                        enabled = canGo,
                                        palette = palette,
                                        tintOnPress = false,
                                        onClick = { navigateToUrl(urlDraft) },
                                    )
                                    .padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = "前往",
                                    color = if (canGo) {
                                        com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill)
                                    } else {
                                        palette.muted
                                    },
                                    style = SquartorTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }

                    // Expandable floating Manual Cookie Paste tray (never resizes WebView!)
                    AnimatedVisibility(
                        visible = supportsManualCookie && manualCookieOpen,
                        enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 2 } + fadeIn(tween(180)),
                        exit = slideOutVertically(spring(dampingRatio = 0.90f, stiffness = 460f)) { it / 2 } + fadeOut(tween(140)),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(SquartorRadius.Card))
                                .background(floatingTrayBg)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 38.dp)
                                    .clip(CircleShape)
                                    .background(inputFieldBg)
                                    .padding(horizontal = 13.dp),
                            ) {
                                if (manualCookieInput.isEmpty()) {
                                    Text(
                                        text = "粘贴 key=value; ...",
                                        color = palette.muted.copy(alpha = 0.62f),
                                        style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                        maxLines = 1,
                                    )
                                }
                                BasicTextField(
                                    value = manualCookieInput,
                                    onValueChange = { onManualCookieInputChange?.invoke(it) },
                                    singleLine = true,
                                    textStyle = SquartorTypography.Subhead.copy(color = palette.text),
                                    cursorBrush = SolidColor(accent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (manualCookieInput.isNotBlank() && !submitting) {
                                                focusManager.clearFocus()
                                                onImportManualCookie?.invoke()
                                            }
                                        },
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            val canImport = manualCookieInput.isNotBlank() && !submitting
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(36.dp)
                                    .clip(CircleShape)
                                    .background(if (canImport) solidAccentFill else inputFieldBg)
                                    .settingsSolidRowPressFeedback(
                                        enabled = canImport,
                                        palette = palette,
                                        tintOnPress = false,
                                        onClick = {
                                            focusManager.clearFocus()
                                            onImportManualCookie?.invoke()
                                        },
                                    )
                                    .padding(horizontal = 14.dp),
                            ) {
                                Text(
                                    text = "导入",
                                    color = if (canImport) {
                                        com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill)
                                    } else {
                                        palette.muted
                                    },
                                    style = SquartorTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }

                    // Canonical iOS 26 Safari Liquid Glass Bottom Dock:
                    // Single-pass AGSL metaball contact group over live pre-blurred WebView texture
                    // (`× · domain · ↻` capsule + `.glassProminent` `✓` 44dp orb)
                    LiquidGlassContactGroup(
                        palette = palette,
                        variant = Ios27GlassVariant.Chrome,
                        backdrop = webEffectiveBackdrop,
                        darkPaperOverride = isDark,
                        tintOverride = Color.Unspecified,
                        fusionSpacing = 10.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            LiquidGlassCapsule(
                                palette = palette,
                                shape = CircleShape,
                                variant = Ios27GlassVariant.Chrome,
                                backdrop = webEffectiveBackdrop,
                                darkPaperOverride = isDark,
                                tintOverride = Color.Unspecified,
                                allowPressLift = false,
                                maxPullX = SquartorMotion.StandardGlassDragPull,
                                maxPullY = SquartorMotion.StandardGlassDragPull,
                                onTap = null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 4.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { onDismiss() },
                                    ) {
                                        Icon(
                                            imageVector = SquartorIcons.Close,
                                            contentDescription = "关闭",
                                            tint = dockSecondaryInk,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                manualCookieOpen = false
                                                urlEditorOpen = !urlEditorOpen
                                            }
                                            .padding(horizontal = 4.dp),
                                    ) {
                                        if (hasSavedLogin) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(emeraldCol),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = displayHost,
                                            color = dockPrimaryInk,
                                            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { reloadWebView() },
                                    ) {
                                        Icon(
                                            imageVector = SquartorIcons.Refresh,
                                            contentDescription = "刷新网页",
                                            tint = dockSecondaryInk,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                }
                            }

                            val rightOrbTint = if (saveEnabled) {
                                solidAccentFill.copy(alpha = 0.90f)
                            } else {
                                Color.Unspecified
                            }
                            LiquidGlassOrb(
                                onTap = { onSave() },
                                palette = palette,
                                size = 44.dp,
                                variant = Ios27GlassVariant.Chrome,
                                backdrop = webEffectiveBackdrop,
                                darkPaperOverride = isDark,
                                tintOverride = rightOrbTint,
                                maxPullX = SquartorMotion.StandardGlassDragPull,
                                maxPullY = SquartorMotion.StandardGlassDragPull,
                                enabled = saveEnabled && !submitting,
                                hapticFeedback = HapticFeedbackType.TextHandleMove,
                                contentDescription = "保存登录态",
                            ) {
                                if (submitting) {
                                    LiquidGlassActivityIndicator(
                                        color = if (saveEnabled) {
                                            com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill)
                                        } else {
                                            Color.White
                                        },
                                        size = 18.dp,
                                    )
                                } else {
                                    Icon(
                                        imageVector = SquartorIcons.Check,
                                        contentDescription = null,
                                        tint = if (saveEnabled) {
                                            com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill)
                                        } else {
                                            dockSecondaryInk.copy(alpha = 0.42f)
                                        },
                                        modifier = Modifier.size(20.dp),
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

/**
 * Apple iOS 26 Safari-style full-screen immersive in-app webpage viewer for Online Comic / Light
 * Novel original book pages:
 * - Edge-to-edge 28.dp rounded-top WebView with `View.LAYER_TYPE_HARDWARE` functor isolation.
 * - Live pre-blurred bottom band feeding a single-pass AGSL [LiquidGlassContactGroup]:
 *   - Left capsule: `[×]` close · `[‹]` back · `domain` (tap for URL/copy/go tray) · `[↻]` reload
 *   - Right 44.dp neutral Liquid Glass orb: `[↗]` hand off to system default browser.
 */
@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun SafariImmersiveBookWebOverlay(
    visible: Boolean,
    sessionKey: String,
    bookTitle: String,
    initialUrl: String,
    palette: AppPalette,
    zIndex: Float = SquartorZLayer.RootModal,
    onDismiss: () -> Unit,
) {
    LiquidGlassFullScreenOverlay(
        visible = visible,
        palette = palette,
        zIndex = zIndex,
        onDismissRequest = onDismiss,
    ) {
        val isDark = !palette.isLight
        val isLight = palette.isLight
        val accent = resolveAppleCrispAccentInk(palette, isDark)
        val solidAccentFill = resolveAppleSolidAccentFill(palette, isDark)
        val context = LocalContext.current
        val focusManager = LocalFocusManager.current

        val statusTopInset = WindowInsets.statusBarsIgnoringVisibility.asPaddingValues().calculateTopPadding()
        val cutoutTopInset = WindowInsets.displayCutout.asPaddingValues().calculateTopPadding()
        val topInset = maxOf(statusTopInset, cutoutTopInset)

        val viewportSurfaceBg = if (isDark) Color(0xFF14151B) else Color.White
        val viewportSurfaceArgb = if (isDark) android.graphics.Color.parseColor("#14151B") else android.graphics.Color.WHITE
        val readingStyle = LocalReadingStyle.current
        val dockPrimaryInk = if (isDark) Color.White else Color(0xFF1C1C1E)
        val dockSecondaryInk = if (isDark) Color.White.copy(alpha = 0.82f) else Color(0xFF1C1C1E).copy(alpha = 0.78f)
        val floatingTrayBg = if (isDark) Color(0xFF1B1C24).copy(alpha = 0.96f) else Color(0xFFFAFAFC).copy(alpha = 0.97f)
        val inputFieldBg = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.055f)

        var currentUrl by remember(sessionKey, initialUrl) { mutableStateOf(initialUrl) }
        var urlDraft by remember(sessionKey, initialUrl) { mutableStateOf(initialUrl) }
        var urlEditorOpen by remember(sessionKey) { mutableStateOf(false) }
        var webProgress by remember(sessionKey) { mutableIntStateOf(0) }
        var pageCommitted by remember(sessionKey, initialUrl) { mutableStateOf(initialUrl.isBlank()) }
        var loadErrorMessage by remember(sessionKey, initialUrl) { mutableStateOf<String?>(null) }
        var slowLoadingHint by remember(sessionKey, initialUrl) { mutableStateOf(false) }
        var webCanGoBack by remember(sessionKey) { mutableStateOf(false) }
        var webViewRef by remember(sessionKey) { mutableStateOf<WebView?>(null) }
        var transientToast by remember(sessionKey) { mutableStateOf<String?>(null) }

        LaunchedEffect(transientToast) {
            if (transientToast != null) {
                delay(1600L)
                transientToast = null
            }
        }

        LaunchedEffect(sessionKey, currentUrl, pageCommitted, loadErrorMessage) {
            if (!pageCommitted && loadErrorMessage == null && currentUrl.isNotBlank()) {
                slowLoadingHint = false
                delay(7500L)
                if (!pageCommitted && loadErrorMessage == null) {
                    slowLoadingHint = true
                }
            } else {
                slowLoadingHint = false
            }
        }

        DisposableEffect(sessionKey) {
            onDispose {
                webViewRef?.let { wv ->
                    runCatching {
                        wv.setOnScrollChangeListener(null)
                        wv.setLayerType(View.LAYER_TYPE_NONE, null)
                        wv.stopLoading()
                        wv.destroy()
                    }
                }
                webViewRef = null
            }
        }

        fun navigateToUrl(rawInput: String) {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return
            val resolved = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
            currentUrl = resolved
            urlDraft = resolved
            loadErrorMessage = null
            pageCommitted = false
            slowLoadingHint = false
            urlEditorOpen = false
            focusManager.clearFocus()
            webViewRef?.loadUrl(resolved)
        }

        fun reloadWebView() {
            loadErrorMessage = null
            pageCommitted = false
            slowLoadingHint = false
            val wv = webViewRef
            if (wv != null) {
                if (wv.url.isNullOrBlank() && currentUrl.isNotBlank()) {
                    wv.loadUrl(currentUrl)
                } else {
                    wv.reload()
                }
            }
        }

        fun openInExternalBrowser() {
            val target = currentUrl.trim().ifBlank { initialUrl.trim() }
            if (!(target.startsWith("http://", ignoreCase = true) || target.startsWith("https://", ignoreCase = true))) {
                transientToast = "当前页面无有效网址"
                return
            }
            val opened = runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (!opened) {
                transientToast = "未找到可用的外部浏览器"
            }
        }

        fun copyCurrentUrl() {
            val target = currentUrl.trim().ifBlank { initialUrl.trim() }
            if (target.isEmpty()) return
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("book_url", target))
            }
            transientToast = "已复制原网址"
        }

        BackHandler(enabled = visible) {
            when {
                urlEditorOpen -> {
                    focusManager.clearFocus()
                    urlEditorOpen = false
                }
                webCanGoBack -> webViewRef?.goBack()
                else -> onDismiss()
            }
        }

        val displayHost = remember(currentUrl, bookTitle) {
            val host = currentUrl.trim()
                .substringAfter("://", "")
                .substringBefore('/')
                .removePrefix("www.")
            host.ifBlank { bookTitle.ifBlank { "原网页" } }
        }

        val webPreBlurBundle = rememberSubpageGlassPreBlurBundle(
            readingStyle = readingStyle,
            isLight = isLight,
            enabled = true,
        )
        val webEffectiveBackdrop = webPreBlurBundle.effectiveBackdrop

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topInset + 14.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .subpageGlassSceneBackdrop(
                        bundle = webPreBlurBundle,
                        fullFrameBakeProvider = { false },
                        topBandDp = 1.dp,
                        bottomBandDp = 196.dp,
                        topOnly = false,
                        useHeroPatchFreeze = false,
                    )
                    .background(viewportSurfaceBg),
            ) {
                if (initialUrl.isNotBlank() || currentUrl.isNotBlank()) {
                    key(sessionKey) {
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    setBackgroundColor(viewportSurfaceArgb)
                                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                                        settings.offscreenPreRaster = true
                                    }
                                    setOnScrollChangeListener { _, _, _, _, _ ->
                                        webPreBlurBundle.requestRefresh()
                                    }
                                    isFocusable = true
                                    isFocusableInTouchMode = true
                                    isVerticalScrollBarEnabled = true
                                    setOnTouchListener { v, ev ->
                                        if (ev.action == MotionEvent.ACTION_DOWN || ev.action == MotionEvent.ACTION_MOVE) {
                                            v.parent?.requestDisallowInterceptTouchEvent(true)
                                        }
                                        false
                                    }
                                    settings.javaScriptEnabled = true
                                    settings.javaScriptCanOpenWindowsAutomatically = true
                                    settings.setSupportMultipleWindows(false)
                                    settings.domStorageEnabled = true
                                    settings.cacheMode = WebSettings.LOAD_DEFAULT
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    val cleanUa = settings.userAgentString.orEmpty()
                                        .replace("; wv)", ")")
                                        .replace("; wv;", ";")
                                        .replace(Regex("""\bVersion/\d+(?:\.\d+)*\s+"""), "")
                                    if (cleanUa.isNotBlank()) {
                                        settings.userAgentString = cleanUa
                                    }
                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, true)
                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                        ): Boolean {
                                            val u = request?.url?.toString().orEmpty()
                                            return !(u.startsWith("http://", ignoreCase = true) ||
                                                u.startsWith("https://", ignoreCase = true))
                                        }

                                        override fun onPageStarted(
                                            view: WebView?,
                                            url: String?,
                                            favicon: Bitmap?,
                                        ) {
                                            val raw = url.orEmpty()
                                            if (raw.isNotBlank()) {
                                                currentUrl = raw
                                                if (!urlEditorOpen) urlDraft = raw
                                            }
                                            loadErrorMessage = null
                                            webCanGoBack = view?.canGoBack() == true
                                        }

                                        override fun onPageCommitVisible(view: WebView?, url: String?) {
                                            pageCommitted = true
                                            webPreBlurBundle.requestRefresh()
                                            view?.evaluateJavascript(WEBVIEW_SAFARI_BOTTOM_INSET_JS, null)
                                        }

                                        override fun onPageFinished(view: WebView?, url: String?) {
                                            pageCommitted = true
                                            val resolvedUrl = url.orEmpty().ifBlank { currentUrl }
                                            if (resolvedUrl.isNotBlank()) {
                                                currentUrl = resolvedUrl
                                                if (!urlEditorOpen) urlDraft = resolvedUrl
                                            }
                                            webCanGoBack = view?.canGoBack() == true
                                            view?.evaluateJavascript(WEBVIEW_SAFARI_BOTTOM_INSET_JS, null)
                                            runCatching { CookieManager.getInstance().flush() }
                                            webPreBlurBundle.requestRefresh()
                                        }

                                        override fun onReceivedError(
                                            view: WebView?,
                                            request: WebResourceRequest?,
                                            error: WebResourceError?,
                                        ) {
                                            if (request?.isForMainFrame == true) {
                                                val desc = error?.description?.toString().orEmpty()
                                                loadErrorMessage = desc.ifBlank { "网络连接超时或站点不可达" }
                                            }
                                        }
                                    }
                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                            webProgress = newProgress
                                            if (newProgress >= 80) {
                                                pageCommitted = true
                                            }
                                        }
                                    }
                                    webViewRef = this
                                    if (initialUrl.isNotBlank()) {
                                        loadUrl(initialUrl)
                                    }
                                }
                            },
                            onRelease = { wv ->
                                runCatching {
                                    wv.setOnScrollChangeListener(null)
                                    wv.setLayerType(View.LAYER_TYPE_NONE, null)
                                    wv.stopLoading()
                                    wv.destroy()
                                }
                                if (webViewRef === wv) {
                                    webViewRef = null
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                // Matched loading veil before first WebView paint
                AnimatedVisibility(
                    visible = !pageCommitted && loadErrorMessage == null && (initialUrl.isNotBlank() || currentUrl.isNotBlank()),
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(220)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(viewportSurfaceBg)
                            .padding(horizontal = 32.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            LiquidGlassActivityIndicator(
                                color = accent,
                                size = 26.dp,
                            )
                            Text(
                                text = "正在加载 $displayHost…",
                                color = settingsSecondaryTextColor(palette),
                                style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Medium),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            AnimatedVisibility(visible = slowLoadingHint) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(top = 4.dp),
                                ) {
                                    Text(
                                        text = "站点响应较慢，可重试加载或用外部浏览器打开。",
                                        color = settingsSecondaryTextColor(palette).copy(alpha = 0.85f),
                                        style = SquartorTypography.Caption,
                                        textAlign = TextAlign.Center,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Ios27GlassCapsuleButton(
                                            text = "重新加载",
                                            palette = palette,
                                            compact = true,
                                            onClick = ::reloadWebView,
                                        )
                                        Ios27GlassCapsuleButton(
                                            text = "外部打开",
                                            palette = palette,
                                            compact = true,
                                            onClick = ::openInExternalBrowser,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Clean inline error overlay when main-frame load fails
                AnimatedVisibility(
                    visible = loadErrorMessage != null,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(viewportSurfaceBg)
                            .padding(horizontal = 32.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "网页加载失败",
                                color = palette.text,
                                style = SquartorTypography.SheetTitle,
                            )
                            Text(
                                text = loadErrorMessage.orEmpty(),
                                color = settingsSecondaryTextColor(palette),
                                style = SquartorTypography.Caption,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                Ios27GlassCapsuleButton(
                                    text = "重试",
                                    palette = palette,
                                    compact = true,
                                    prominent = true,
                                    onClick = { reloadWebView() },
                                )
                                Ios27GlassCapsuleButton(
                                    text = "外部浏览器",
                                    palette = palette,
                                    compact = true,
                                    onClick = { openInExternalBrowser() },
                                )
                            }
                        }
                    }
                }

                // Ultra-thin top progress hairline while page loads
                val progressAlpha by animateFloatAsState(
                    targetValue = if (webProgress in 1..99 && pageCommitted) 1f else 0f,
                    animationSpec = tween(180),
                    label = "safariBookWebProgressAlpha",
                )
                if (progressAlpha > 0.01f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth((webProgress / 100f).coerceIn(0.06f, 1f))
                            .height(2.5.dp)
                            .graphicsLayer { alpha = progressAlpha }
                            .background(accent),
                    )
                }
            }

            // Floating Bottom Chrome Stack (OUTSIDE recorded backdrop -> true live AGSL refraction!)
            ProvideSubpageGlassPreBlur(webPreBlurBundle) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .imePadding()
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        // Transient toast feedback pill
                        AnimatedVisibility(
                            visible = !transientToast.isNullOrBlank(),
                            enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 2 } + fadeIn(tween(180)),
                            exit = slideOutVertically(spring(dampingRatio = 0.90f, stiffness = 460f)) { it / 2 } + fadeOut(tween(140)),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(floatingTrayBg)
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                ) {
                                    Text(
                                        text = transientToast.orEmpty(),
                                        color = palette.text,
                                        style = SquartorTypography.Caption.copy(fontWeight = FontWeight.Medium),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }

                        // Expandable floating URL bar + copy tray (never resizes WebView!)
                        AnimatedVisibility(
                            visible = urlEditorOpen,
                            enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 2 } + fadeIn(tween(180)),
                            exit = slideOutVertically(spring(dampingRatio = 0.90f, stiffness = 460f)) { it / 2 } + fadeOut(tween(140)),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(SquartorRadius.Card))
                                    .background(floatingTrayBg)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.CenterStart,
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 38.dp)
                                        .clip(CircleShape)
                                        .background(inputFieldBg)
                                        .padding(horizontal = 13.dp),
                                ) {
                                    if (urlDraft.isEmpty()) {
                                        Text(
                                            text = "输入网址",
                                            color = palette.muted.copy(alpha = 0.62f),
                                            style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Normal),
                                            maxLines = 1,
                                        )
                                    }
                                    BasicTextField(
                                        value = urlDraft,
                                        onValueChange = { urlDraft = it },
                                        singleLine = true,
                                        textStyle = SquartorTypography.Subhead.copy(color = palette.text),
                                        cursorBrush = SolidColor(accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(onGo = { navigateToUrl(urlDraft) }),
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(inputFieldBg)
                                        .settingsSolidRowPressFeedback(
                                            enabled = true,
                                            palette = palette,
                                            tintOnPress = true,
                                            onClick = { copyCurrentUrl() },
                                        ),
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.ContentCopy,
                                        contentDescription = "复制网址",
                                        tint = dockPrimaryInk,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                val canGo = urlDraft.isNotBlank()
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .height(36.dp)
                                        .clip(CircleShape)
                                        .background(if (canGo) solidAccentFill else inputFieldBg)
                                        .settingsSolidRowPressFeedback(
                                            enabled = canGo,
                                            palette = palette,
                                            tintOnPress = false,
                                            onClick = { navigateToUrl(urlDraft) },
                                        )
                                        .padding(horizontal = 14.dp),
                                ) {
                                    Text(
                                        text = "前往",
                                        color = if (canGo) {
                                            com.squartor.reader.ui.glass.resolveAppleSolidAccentOnInk(solidAccentFill)
                                        } else {
                                            palette.muted
                                        },
                                        style = SquartorTypography.Caption.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                }
                            }
                        }

                        // Canonical iOS 26 Safari Liquid Glass Bottom Dock:
                        // Left capsule (`× · ‹ · domain · ↻`) + Right 44dp orb (`↗` system browser)
                        LiquidGlassContactGroup(
                            palette = palette,
                            variant = Ios27GlassVariant.Chrome,
                            backdrop = webEffectiveBackdrop,
                            darkPaperOverride = isDark,
                            tintOverride = Color.Unspecified,
                            fusionSpacing = 10.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                LiquidGlassCapsule(
                                    palette = palette,
                                    shape = CircleShape,
                                    variant = Ios27GlassVariant.Chrome,
                                    backdrop = webEffectiveBackdrop,
                                    darkPaperOverride = isDark,
                                    tintOverride = Color.Unspecified,
                                    allowPressLift = false,
                                    maxPullX = SquartorMotion.StandardGlassDragPull,
                                    maxPullY = SquartorMotion.StandardGlassDragPull,
                                    onTap = null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 4.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                ) { onDismiss() },
                                        ) {
                                            Icon(
                                                imageVector = SquartorIcons.Close,
                                                contentDescription = "关闭",
                                                tint = dockSecondaryInk,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }

                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .clickable(
                                                    enabled = webCanGoBack,
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                ) { webViewRef?.goBack() },
                                        ) {
                                            Icon(
                                                imageVector = SquartorIcons.ChevronLeft,
                                                contentDescription = "后退",
                                                tint = if (webCanGoBack) dockSecondaryInk else dockSecondaryInk.copy(alpha = 0.30f),
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                ) { urlEditorOpen = !urlEditorOpen }
                                                .padding(horizontal = 4.dp),
                                        ) {
                                            Text(
                                                text = displayHost,
                                                color = dockPrimaryInk,
                                                style = SquartorTypography.Subhead.copy(fontWeight = FontWeight.Medium),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }

                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                ) { reloadWebView() },
                                        ) {
                                            Icon(
                                                imageVector = SquartorIcons.Refresh,
                                                contentDescription = "刷新网页",
                                                tint = dockSecondaryInk,
                                                modifier = Modifier.size(17.dp),
                                            )
                                        }
                                    }
                                }

                                LiquidGlassOrb(
                                    onTap = { openInExternalBrowser() },
                                    palette = palette,
                                    size = 44.dp,
                                    variant = Ios27GlassVariant.Chrome,
                                    backdrop = webEffectiveBackdrop,
                                    darkPaperOverride = isDark,
                                    tintOverride = Color.Unspecified,
                                    maxPullX = SquartorMotion.StandardGlassDragPull,
                                    maxPullY = SquartorMotion.StandardGlassDragPull,
                                    hapticFeedback = HapticFeedbackType.TextHandleMove,
                                    contentDescription = "在外部浏览器打开",
                                ) {
                                    Icon(
                                        imageVector = SquartorIcons.OpenInNew,
                                        contentDescription = null,
                                        tint = dockPrimaryInk,
                                        modifier = Modifier.size(18.dp),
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
