package com.squartor.reader.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.util.Log
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import java.net.URL
import java.security.MessageDigest
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.squartor.reader.model.AppPalette
import com.squartor.reader.novel.LegadoBookSource
import com.squartor.reader.novel.LegadoLoginField
import com.squartor.reader.novel.LegadoSourceRepository
import com.squartor.reader.ui.glass.GlassPressTier
import com.squartor.reader.ui.glass.InWindowVitroBottomSheet
import com.squartor.reader.ui.glass.LocalPowerSaveMode
import com.squartor.reader.ui.glass.displayAppZh
import com.squartor.reader.ui.glass.glassPressable
import com.squartor.reader.ui.glass.opticalCenteredButtonTextStyle
import io.github.itshedimisawi.vitro.GlassBackdrop
import kotlinx.coroutines.launch

private enum class LegadoLoginTab {
    Form,
    WebView,
}

/**
 * Generic viewport-height polyfill for embedded Android WebViews hosted inside Jetpack Compose
 * sheets: Chromium WebView inside non-root overlays can report `100dvh == 0px`, which collapses
 * modern CSS modals using `max-height: calc(100dvh - 2rem)` + `overflow: hidden` into a single
 * 1px horizontal hairline. Patches `dvh` (recursing into `@layer`/`@media` rules) to `vh` or
 * live `window.innerHeight` only when `100dvh` actually evaluates to `< 50px`.
 */
private val WEBVIEW_DVH_POLYFILL_JS = """
(function() {
  try {
    function syncVhVar() {
      var h = window.innerHeight || document.documentElement.clientHeight || 0;
      if (h > 100) document.documentElement.style.setProperty('--sq-vh', (h / 100) + 'px');
      return h;
    }
    function applyFix() {
      var vhPx = syncVhVar();
      if (vhPx < 100) return;
      if (!document.getElementById('__sq_webview_dialog_fix')) {
        var st = document.createElement('style');
        st.id = '__sq_webview_dialog_fix';
        st.textContent = '[role="dialog"]{max-width:calc(100vw - 24px) !important;max-height:calc(var(--sq-vh, 1vh) * 90) !important;}';
        (document.head || document.documentElement).appendChild(st);
      }
      var p1 = document.createElement('div');
      p1.style.cssText = 'position:fixed;height:100dvh;top:-9999px;pointer-events:none;visibility:hidden;';
      (document.body || document.documentElement).appendChild(p1);
      var dvhPx = p1.getBoundingClientRect().height;
      p1.remove();
      if (dvhPx >= 50) return;
      var p2 = document.createElement('div');
      p2.style.cssText = 'position:fixed;height:100vh;top:-9999px;pointer-events:none;visibility:hidden;';
      (document.body || document.documentElement).appendChild(p2);
      var stdVhPx = p2.getBoundingClientRect().height;
      p2.remove();
      var useVar = stdVhPx < 50;
      function replaceUnit(val) {
        if (!val) return val;
        if (useVar) {
          return val.replace(/(\d+(?:\.\d+)?)(?:d|s|l)?vh\b/g, 'calc($1 * var(--sq-vh))');
        }
        return val.replace(/(\d+(?:\.\d+)?)(?:d|s|l)vh\b/g, '$1vh');
      }
      function patchRuleList(rules) {
        if (!rules) return;
        for (var i = 0; i < rules.length; i++) {
          var r = rules[i];
          if (!r) continue;
          if (r.cssRules) patchRuleList(r.cssRules);
          if (r.style) {
            for (var j = 0; j < r.style.length; j++) {
              var prop = r.style[j];
              var v = r.style.getPropertyValue(prop);
              if ((v && /(?:d|s|l)vh\b/.test(v)) || (useVar && v && /\bvh\b/.test(v))) {
                var next = replaceUnit(v);
                if (next !== v) {
                  r.style.setProperty(prop, next, r.style.getPropertyPriority(prop));
                }
              }
            }
          }
        }
      }
      for (var s = 0; s < document.styleSheets.length; s++) {
        try {
          patchRuleList(document.styleSheets[s].cssRules);
        } catch (e) {}
      }
    }
    applyFix();
    if (!window.__sqVhResizeBound) {
      window.__sqVhResizeBound = true;
      window.addEventListener('resize', applyFix);
      setTimeout(applyFix, 350);
    }
  } catch (e) {}
})();
""".trimIndent()

/**
 * Upgrades an `http://` WebView login page to `https://` on the exact same host whenever the page
 * itself submits a `<form action="https://<same-host>/...">` (e.g. legacy PHP/JIEQI sites whose
 * login form & captcha image are served over HTTPS while the imported source URL is `http://`).
 * Without this, Chromium's Schemeful Same-Site policy treats `http://` -> `https://` as cross-site
 * and silently drops `SameSite=Lax` captcha session cookies (`PHPSESSID`), causing perpetual
 * "invalid captcha" errors even when the user types the exact right code.
 */
private val WEBVIEW_UPGRADE_HTTP_FORM_TO_HTTPS_JS = """
(function() {
  try {
    if (location.protocol !== 'http:') return;
    var guardKey = '__sq_https_form_upgrade_' + location.host.toLowerCase();
    if (sessionStorage.getItem(guardKey)) return;
    var forms = document.forms || [];
    for (var i = 0; i < forms.length; i++) {
      var act = (forms[i].getAttribute('action') || '').trim();
      if (/^https:\/\//i.test(act)) {
        var u = new URL(act, location.href);
        if (u.host.toLowerCase() === location.host.toLowerCase()) {
          sessionStorage.setItem(guardKey, '1');
          location.replace('https://' + location.host + location.pathname + location.search + location.hash);
          return;
        }
      }
    }
  } catch (e) {}
})();
""".trimIndent()

/** Scans WebView `localStorage` for a valid JWT token (for Bearer-authenticated SPA sources). */
private val WEBVIEW_EXTRACT_JWT_JS = """
(function() {
  try {
    var re = /eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}/;
    for (var i = 0; i < localStorage.length; i++) {
      var k = localStorage.key(i);
      var v = localStorage.getItem(k) || '';
      var m = v.match(re);
      if (m && m[0]) return m[0];
    }
  } catch (e) {}
  return '';
})();
""".trimIndent()

private fun extractOriginUrl(rawUrl: String): String? = runCatching {
    val u = URL(rawUrl.trim())
    val portPart = if (u.port > 0 && u.port != u.defaultPort) ":${u.port}" else ""
    "${u.protocol}://${u.host}$portPart"
}.getOrNull()

private fun extractHostLower(rawUrl: String): String = runCatching {
    URL(rawUrl.trim()).host.lowercase()
}.getOrDefault("")

private fun summarizeCookieKeysForLog(rawUrl: String): String {
    val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return "cm=null"
    val raw = runCatching { cm.getCookie(rawUrl) }.getOrNull().orEmpty()
    if (raw.isBlank()) return "keys=[]"
    val parts = raw.split(';').mapNotNull { seg ->
        val eq = seg.indexOf('=')
        if (eq <= 0) return@mapNotNull null
        val k = seg.substring(0, eq).trim()
        val v = seg.substring(eq + 1).trim()
        if (k.equals("PHPSESSID", ignoreCase = true) || k.equals("jieqiUserInfo", ignoreCase = true)) {
            val hash = runCatching {
                MessageDigest.getInstance("SHA-256")
                    .digest(v.toByteArray(Charsets.UTF_8))
                    .take(3)
                    .joinToString("") { "%02x".format(it) }
            }.getOrDefault("?")
            "$k#$hash(len=${v.length})"
        } else {
            k
        }
    }
    return "keys=$parts"
}

private fun clearWebViewCookiesForUrls(vararg urls: String) {
    val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
    val origins = LinkedHashSet<String>()
    for (rawUrl in urls) {
        val host = extractHostLower(rawUrl)
        if (host.isNotBlank()) {
            origins.add("https://$host/")
            origins.add("http://$host/")
        }
    }
    for (origin in origins) {
        val existing = runCatching { cm.getCookie(origin) }.getOrNull().orEmpty()
        if (existing.isBlank()) continue
        existing.split(';').forEach { seg ->
            val name = seg.substringBefore('=').trim()
            if (name.isNotEmpty()) {
                runCatching { cm.setCookie(origin, "$name=; Max-Age=0; path=/") }
            }
        }
    }
    runCatching { cm.flush() }
}

private fun collectMergedWebViewCookies(vararg urls: String): String {
    val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return ""
    runCatching { cm.flush() }
    val expanded = LinkedHashSet<String>()
    for (rawUrl in urls) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            continue
        }
        expanded.add(url)
        val host = extractHostLower(url)
        if (host.isNotBlank()) {
            expanded.add("https://$host/")
            expanded.add("http://$host/")
            if (host.startsWith("www.") && host.count { it == '.' } >= 2) {
                val apex = host.removePrefix("www.")
                expanded.add("https://$apex/")
                expanded.add("http://$apex/")
            }
        }
    }
    val merged = LinkedHashMap<String, String>()
    for (url in expanded) {
        val cookieStr = runCatching { cm.getCookie(url) }.getOrNull().orEmpty()
        if (cookieStr.isBlank()) continue
        cookieStr.split(';').forEach { part ->
            val trimmed = part.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0) {
                val key = trimmed.substring(0, eqIdx).trim()
                val value = trimmed.substring(eqIdx + 1).trim()
                if (key.isNotEmpty()) {
                    merged[key] = value
                }
            }
        }
    }
    return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
}

/**
 * Unified Apple iOS 26/27 Liquid Glass sheet for Legado book source authentication & Cloudflare/WebView
 * cookie clearance. Supports both schema-driven `loginUi` form login and embedded WebView cookie sync
 * (plus optional manual Cookie paste) for any user-imported Legado source.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun LegadoSourceLoginDialog(
    visible: Boolean,
    source: LegadoBookSource?,
    repo: LegadoSourceRepository,
    palette: AppPalette,
    backdrop: GlassBackdrop?,
    onLoginSuccess: (String) -> Unit,
    onLoginStateCleared: (() -> Unit)? = null,
    onSourceUrlUpdated: ((LegadoBookSource) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val powerSave = LocalPowerSaveMode.current
    val isDark = !palette.isLight
    val isLight = palette.isLight
    val accent = if (isLight) palette.primary else palette.primarySoft
    val fieldBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.09f)
    val neutralOrbBg = if (isLight) Color.Black.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.10f)
    val rimColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.07f)

    // Retain last non-null source across exit slide animation so sheet content never flashes blank.
    var retainedSource by remember { mutableStateOf<LegadoBookSource?>(null) }
    if (source != null) {
        retainedSource = source
    }
    val activeTarget = source ?: retainedSource
    val hoistedInputFields = remember(activeTarget?.bookSourceUrl, activeTarget?.loginUiFields) {
        activeTarget?.loginUiFields.orEmpty().filter { f ->
            val t = f.type.trim().lowercase()
            t.isEmpty() || t == "text" || t == "password"
        }
    }
    val hoistedHasFormFields = hoistedInputFields.isNotEmpty()
    var activeTab by remember(activeTarget?.bookSourceUrl, hoistedHasFormFields) {
        mutableStateOf(if (hoistedHasFormFields) LegadoLoginTab.Form else LegadoLoginTab.WebView)
    }

    val sheetFrostTint = remember(isLight) {
        if (isLight) {
            Color(0xFFF6F7FB).copy(alpha = 0.86f)
        } else {
            Color(0xFF151822).copy(alpha = 0.82f)
        }
    }

    InWindowVitroBottomSheet(
        visible = visible && source != null,
        onDismissRequest = onDismiss,
        palette = palette,
        backdrop = backdrop,
        zIndex = 74f,
        bottomPadding = 14.dp,
        showGrabber = true,
        horizontalPadding = 16.dp,
        verticalPadding = 14.dp,
        preferOpaqueIosSheet = backdrop == null,
        tintOverride = if (backdrop != null) sheetFrostTint else Color.Unspecified,
        enableDragToDismiss = activeTab != LegadoLoginTab.WebView,
        fillHeightSymmetric = activeTab == LegadoLoginTab.WebView,
    ) {
        val target = source ?: retainedSource ?: return@InWindowVitroBottomSheet
        val inputFields = hoistedInputFields
        val hasFormFields = hoistedHasFormFields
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
                    com.squartor.reader.novel.LegadoRuleEngine.resolveUrl(target.bookSourceUrl, rawLogin)
                jsRelativeLoginPath != null && target.bookSourceUrl.startsWith("http", ignoreCase = true) ->
                    com.squartor.reader.novel.LegadoRuleEngine.resolveUrl(target.bookSourceUrl, jsRelativeLoginPath)
                target.bookSourceUrl.trim().startsWith("http://", ignoreCase = true) ||
                    target.bookSourceUrl.trim().startsWith("https://", ignoreCase = true) -> target.bookSourceUrl.trim()
                else -> ""
            }
        }
        var currentWebUrl by remember(target.bookSourceUrl) { mutableStateOf(initialWebUrl) }
        var urlBarDraft by remember(target.bookSourceUrl) { mutableStateOf(initialWebUrl.substringAfter("://")) }
        var urlBarFocused by remember(target.bookSourceUrl) { mutableStateOf(false) }
        var webViewUserAgent by remember(target.bookSourceUrl) { mutableStateOf("") }
        var webProgress by remember(target.bookSourceUrl) { mutableIntStateOf(0) }
        var webCanGoBack by remember(target.bookSourceUrl) { mutableStateOf(false) }
        var webViewRef by remember(target.bookSourceUrl) { mutableStateOf<WebView?>(null) }

        fun navigateWebToInput(rawInput: String) {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return
            val resolved = if (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
            ) {
                trimmed
            } else {
                "https://$trimmed"
            }
            currentWebUrl = resolved
            urlBarDraft = resolved.substringAfter("://")
            feedback = null
            webViewRef?.loadUrl(resolved)
        }

        var manualCookieExpanded by remember(target.bookSourceUrl) { mutableStateOf(initialWebUrl.isBlank()) }
        var manualCookieInput by remember(target.bookSourceUrl) { mutableStateOf("") }

        DisposableEffect(target.bookSourceUrl) {
            onDispose {
                webViewRef?.let { wv ->
                    runCatching {
                        wv.stopLoading()
                        wv.destroy()
                    }
                }
                webViewRef = null
            }
        }

        val canSubmitForm = hasFormFields && !submitting && inputFields.any { formValues[it.name].orEmpty().isNotBlank() }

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
                        ?: "登录失败，请检查账号密码或切换至「网页 / Cookie」过盾登录"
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
                feedback = "暂未读取到登录凭据，请先在上方网页完成登录或验证"
                feedbackIsError = true
                return
            }
            // If the source URL used cleartext `http://` but WebView logged in over `https://`
            // on the exact same host, automatically upgrade the source URL to `https://` so
            // subsequent API requests share the same origin and Secure/SameSite cookies.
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
                wv.evaluateJavascript(com.squartor.reader.novel.LegadoSilentWebAuthRefresher.EXTRACT_AUTH_STORAGE_JS) { rawStorage ->
                    val storageMap = com.squartor.reader.novel.LegadoSilentWebAuthRefresher.parseWebStorageJson(rawStorage)
                    if (supportsBearer) {
                        wv.evaluateJavascript(com.squartor.reader.novel.LegadoSilentWebAuthRefresher.EXTRACT_JWT_JS) { rawJsOut ->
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

        // Apple iOS 26 3-segment Sheet Header: [×]   <书源> · 登录   [登录 / 保存]
        val headerActionEnabled = when (activeTab) {
            LegadoLoginTab.Form -> canSubmitForm
            LegadoLoginTab.WebView -> !submitting && (initialWebUrl.isNotBlank() || manualCookieInput.isNotBlank())
        }
        val headerActionLabel = when {
            submitting && activeTab == LegadoLoginTab.Form -> "登录中"
            submitting -> "保存中"
            activeTab == LegadoLoginTab.Form -> "登录"
            else -> "保存"
        }
        val headerBtnBg by animateColorAsState(
            targetValue = if (headerActionEnabled) {
                palette.primary.copy(alpha = if (isLight) 0.94f else 0.90f)
            } else {
                palette.text.copy(alpha = if (isLight) 0.08f else 0.12f)
            },
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "legadoLoginHeaderBtnBg",
        )
        val headerBtnTextColor by animateColorAsState(
            targetValue = if (headerActionEnabled) Color.White else palette.text.copy(alpha = 0.36f),
            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
            label = "legadoLoginHeaderBtnText",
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
                text = "${target.bookSourceName.displayAppZh()} · 登录",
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
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (activeTab == LegadoLoginTab.Form) {
                                submitFormLogin()
                            } else if (initialWebUrl.isNotBlank() || currentWebUrl.isNotBlank()) {
                                saveCurrentWebViewCookies()
                            } else {
                                saveManualCookieString()
                            }
                        },
                        shape = CircleShape,
                        tier = GlassPressTier.CapsuleItem,
                        enabled = headerActionEnabled,
                        isDarkSurface = isDark,
                        contentDescription = headerActionLabel,
                    )
                    .clip(CircleShape)
                    .background(headerBtnBg)
                    .padding(horizontal = 14.dp),
            ) {
                AnimatedContent(
                    targetState = headerActionLabel,
                    transitionSpec = {
                        fadeIn(tween(150)) togetherWith fadeOut(tween(110))
                    },
                    label = "legadoLoginHeaderLabel",
                ) { lbl ->
                    Text(
                        text = lbl,
                        color = headerBtnTextColor,
                        style = opticalCenteredButtonTextStyle(13.5.sp, FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
        }

        // Saved Login State Banner + Clear Action (animated visibility, zero hard cut)
        AnimatedVisibility(
            visible = hasSavedLogin,
            enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
            exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = if (isDark) 0.14f else 0.08f))
                    .border(0.6.dp, accent.copy(alpha = if (isDark) 0.28f else 0.18f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = "已保存登录态 / Cookie",
                        color = palette.text,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .height(28.dp)
                        .glassPressable(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                repo.clearSourceLoginState(target.bookSourceUrl)
                                clearWebViewCookiesForUrls(target.bookSourceUrl, currentWebUrl, initialWebUrl)
                                webViewRef?.let { wv ->
                                    runCatching {
                                        wv.clearCache(true)
                                        wv.reload()
                                    }
                                }
                                hasSavedLogin = repo.hasSavedLoginState(target.bookSourceUrl)
                                feedback = "已清除该书源的登录态与网页 Cookie"
                                feedbackIsError = false
                                onLoginStateCleared?.invoke()
                            },
                            shape = CircleShape,
                            tier = GlassPressTier.CapsuleItem,
                            enabled = !submitting,
                            isDarkSurface = isDark,
                        )
                        .clip(CircleShape)
                        .background(Color(0xFFE5484D).copy(alpha = if (isLight) 0.11f else 0.18f))
                        .padding(horizontal = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = Color(0xFFE5484D),
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "清除已存登录态",
                            color = Color(0xFFE5484D),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Segmented Mode Pill when the source defines `loginUi` fields (Form <-> WebView/Cookie)
        if (hasFormFields) {
            LegadoLoginSegmentedPill(
                selectedTab = activeTab,
                onSelectTab = { next ->
                    if (activeTab != next) {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        activeTab = next
                        feedback = null
                    }
                },
                palette = palette,
                accent = accent,
            )
        }

        val sheetScrollState = rememberScrollState()
        val sheetOverscrollMod = Modifier.shelfTanhVerticalOverscroll(powerSave = powerSave)

        val isWebTab = activeTab == LegadoLoginTab.WebView
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isWebTab) Modifier.weight(1f) else Modifier.heightIn(max = 560.dp))
                    .padding(bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        val enterSlide = slideInHorizontally(
                            animationSpec = tween(220, easing = FastOutSlowInEasing),
                        ) { fullW -> if (forward) fullW / 6 else -fullW / 6 }
                        val exitSlide = slideOutHorizontally(
                            animationSpec = tween(180, easing = FastOutSlowInEasing),
                        ) { fullW -> if (forward) -fullW / 6 else fullW / 6 }
                        (enterSlide + fadeIn(tween(200, easing = FastOutSlowInEasing))) togetherWith
                            (exitSlide + fadeOut(tween(150, easing = FastOutSlowInEasing)))
                    },
                    modifier = if (isWebTab) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth(),
                    label = "legadoLoginTabContent",
                ) { tab ->
                    when (tab) {
                        LegadoLoginTab.Form -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(sheetOverscrollMod)
                                    .verticalScroll(sheetScrollState),
                            ) {
                                inputFields.forEach { field ->
                                    val isPwd = field.type.equals("password", ignoreCase = true)
                                    LegadoLoginInputSlot(
                                        field = field,
                                        value = formValues[field.name].orEmpty(),
                                        onValueChange = { formValues[field.name] = it },
                                        palette = palette,
                                        fieldBg = fieldBg,
                                        accent = accent,
                                        isPassword = isPwd,
                                    )
                                }
                            }
                        }

                        LegadoLoginTab.WebView -> {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                if (initialWebUrl.isNotBlank() || currentWebUrl.isNotBlank()) {
                                    // Editable WebView Address & Nav Row (allows typing mirror domains directly!)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(36.dp)
                                            .clip(CircleShape)
                                            .background(fieldBg)
                                            .border(
                                                width = if (urlBarFocused) 1.dp else 0.6.dp,
                                                color = if (urlBarFocused) accent.copy(alpha = 0.52f) else rimColor,
                                                shape = CircleShape,
                                            )
                                            .padding(horizontal = 8.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .clickable(enabled = webCanGoBack) {
                                                    webViewRef?.goBack()
                                                },
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                                contentDescription = "返回上一页",
                                                tint = palette.text.copy(alpha = if (webCanGoBack) 0.80f else 0.25f),
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                        BasicTextField(
                                            value = urlBarDraft,
                                            onValueChange = { urlBarDraft = it },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                color = if (urlBarFocused) palette.text else palette.muted,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                            ),
                                            cursorBrush = SolidColor(accent),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                            keyboardActions = KeyboardActions(
                                                onGo = { navigateWebToInput(urlBarDraft) },
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .onFocusChanged { urlBarFocused = it.isFocused },
                                        )
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .clickable {
                                                    if (urlBarFocused) {
                                                        navigateWebToInput(urlBarDraft)
                                                    } else {
                                                        webViewRef?.reload()
                                                    }
                                                },
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "刷新网页",
                                                tint = palette.text.copy(alpha = 0.75f),
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }

                                    // Offer 1-tap source domain sync when the user navigates WebView to a working mirror host or scheme
                                    val srcHost = extractHostLower(target.bookSourceUrl)
                                    val srcOrigin = extractOriginUrl(target.bookSourceUrl)
                                    val curHost = extractHostLower(currentWebUrl)
                                    val curOrigin = extractOriginUrl(currentWebUrl)
                                    val showMirrorSyncBanner = srcHost.isNotBlank() &&
                                        curHost.isNotBlank() &&
                                        curOrigin != null &&
                                        !curOrigin.equals(srcOrigin, ignoreCase = true) &&
                                        !curHost.startsWith("auth.") &&
                                        !curHost.contains("cloudflare")
                                    AnimatedVisibility(
                                        visible = showMirrorSyncBanner,
                                        enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                                        exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(accent.copy(alpha = if (isDark) 0.14f else 0.08f))
                                                .border(0.6.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                        ) {
                                            Text(
                                                text = "已切换到 ${curOrigin ?: curHost}",
                                                color = palette.text,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .height(26.dp)
                                                    .glassPressable(
                                                        onClick = {
                                                            val origin = curOrigin ?: return@glassPressable
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                                        shape = CircleShape,
                                                        tier = GlassPressTier.CapsuleItem,
                                                        isDarkSurface = isDark,
                                                    )
                                                    .clip(CircleShape)
                                                    .background(accent.copy(alpha = if (isDark) 0.24f else 0.16f))
                                                    .padding(horizontal = 10.dp),
                                            ) {
                                                Text(
                                                    text = "设为书源域名",
                                                    color = accent,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }

                                    // Embedded WebView fills all remaining height symmetrically (unwrapped from Compose scroll!)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .clip(RoundedCornerShape(18.dp))
                                            .border(0.7.dp, rimColor, RoundedCornerShape(18.dp)),
                                    ) {
                                        androidx.compose.runtime.key(target.bookSourceUrl) {
                                        AndroidView(
                                            factory = { ctx ->
                                                WebView(ctx).apply {
                                                    layoutParams = ViewGroup.LayoutParams(
                                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                                    )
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
                                                    settings.databaseEnabled = true
                                                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                                    settings.useWideViewPort = true
                                                    settings.loadWithOverviewMode = true
                                                    settings.builtInZoomControls = true
                                                    settings.displayZoomControls = false
                                                    // Strip Android WebView `; wv` AND `Version/4.0 ` markers so Cloudflare & site login scripts treat it as normal Chrome Mobile
                                                    val cleanUa = settings.userAgentString.orEmpty()
                                                        .replace("; wv)", ")")
                                                        .replace("; wv;", ";")
                                                        .replace(Regex("""\bVersion/\d+(?:\.\d+)*\s+"""), "")
                                                    if (cleanUa.isNotBlank()) {
                                                        settings.userAgentString = cleanUa
                                                    }
                                                    webViewUserAgent = settings.userAgentString.orEmpty()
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

                                                        override fun onLoadResource(view: WebView?, url: String?) {
                                                            val u = url.orEmpty()
                                                            if (u.contains("checkcode", ignoreCase = true) ||
                                                                u.contains("captcha", ignoreCase = true) ||
                                                                u.contains("login", ignoreCase = true)
                                                            ) {
                                                                Log.i("SquartorWebLogin", "res=$u ${summarizeCookieKeysForLog(u)}")
                                                            }
                                                        }

                                                        override fun onPageStarted(
                                                            view: WebView?,
                                                            url: String?,
                                                            favicon: Bitmap?,
                                                        ) {
                                                            if (!url.isNullOrBlank()) {
                                                                Log.i("SquartorWebLogin", "start=$url ${summarizeCookieKeysForLog(url)}")
                                                                currentWebUrl = url
                                                                if (!urlBarFocused) {
                                                                    urlBarDraft = url.substringAfter("://")
                                                                }
                                                            }
                                                            webCanGoBack = view?.canGoBack() == true
                                                        }

                                                        override fun onPageCommitVisible(view: WebView?, url: String?) {
                                                            view?.evaluateJavascript(WEBVIEW_DVH_POLYFILL_JS, null)
                                                            if (url?.startsWith("http://", ignoreCase = true) == true) {
                                                                view?.evaluateJavascript(WEBVIEW_UPGRADE_HTTP_FORM_TO_HTTPS_JS, null)
                                                            }
                                                        }

                                                        override fun onPageFinished(view: WebView?, url: String?) {
                                                            if (!url.isNullOrBlank()) {
                                                                currentWebUrl = url
                                                                if (!urlBarFocused) {
                                                                    urlBarDraft = url.substringAfter("://")
                                                                }
                                                            }
                                                            webCanGoBack = view?.canGoBack() == true
                                                            view?.evaluateJavascript(WEBVIEW_DVH_POLYFILL_JS, null)
                                                            if (url?.startsWith("http://", ignoreCase = true) == true) {
                                                                view?.evaluateJavascript(WEBVIEW_UPGRADE_HTTP_FORM_TO_HTTPS_JS, null)
                                                            }
                                                            runCatching { CookieManager.getInstance().flush() }
                                                            if (!url.isNullOrBlank()) {
                                                                Log.i("SquartorWebLogin", "finish=$url ${summarizeCookieKeysForLog(url)}")
                                                            }
                                                        }

                                                        override fun onReceivedError(
                                                            view: WebView?,
                                                            request: WebResourceRequest?,
                                                            error: WebResourceError?,
                                                        ) {
                                                            if (request?.isForMainFrame == true) {
                                                                val desc = error?.description?.toString().orEmpty()
                                                                if (desc.isNotBlank()) {
                                                                    feedback = "网页加载失败：$desc"
                                                                    feedbackIsError = true
                                                                }
                                                            }
                                                        }
                                                    }
                                                    webChromeClient = object : WebChromeClient() {
                                                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                                            webProgress = newProgress
                                                        }

                                                        override fun onJsAlert(
                                                            view: WebView?,
                                                            url: String?,
                                                            message: String?,
                                                            result: JsResult?,
                                                        ): Boolean {
                                                            if (!message.isNullOrBlank()) {
                                                                feedback = message
                                                                feedbackIsError = false
                                                            }
                                                            result?.confirm()
                                                            return true
                                                        }

                                                        override fun onJsConfirm(
                                                            view: WebView?,
                                                            url: String?,
                                                            message: String?,
                                                            result: JsResult?,
                                                        ): Boolean {
                                                            if (!message.isNullOrBlank()) {
                                                                feedback = message
                                                                feedbackIsError = false
                                                            }
                                                            result?.confirm()
                                                            return true
                                                        }
                                                    }
                                                    webViewRef = this
                                                    loadUrl(initialWebUrl)
                                                }
                                            },
                                            onRelease = { wv ->
                                                runCatching {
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

                                        val progressAlpha by animateFloatAsState(
                                            targetValue = if (webProgress in 1..99) 1f else 0f,
                                            animationSpec = tween(180),
                                            label = "legadoWebProgressAlpha",
                                        )
                                        if (progressAlpha > 0.01f) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .fillMaxWidth((webProgress / 100f).coerceIn(0.05f, 1f))
                                                    .height(2.dp)
                                                    .graphicsLayer { alpha = progressAlpha }
                                                    .background(accent),
                                            )
                                        }

                                        // Bottom overlay tray for manual Cookie paste so expanding/collapsing
                                        // NEVER resizes the native WebView surface (eliminates abrupt layout snap!).
                                        val overlayTrayBg = if (isDark) {
                                            Color(0xFF171B24).copy(alpha = 0.96f)
                                        } else {
                                            Color(0xFFF6F7FB).copy(alpha = 0.97f)
                                        }
                                        androidx.compose.animation.AnimatedVisibility(
                                            visible = manualCookieExpanded,
                                            enter = slideInVertically(
                                                animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
                                                initialOffsetY = { it },
                                            ) + fadeIn(tween(180, easing = FastOutSlowInEasing)),
                                            exit = slideOutVertically(
                                                animationSpec = spring(dampingRatio = 0.90f, stiffness = 460f),
                                                targetOffsetY = { it },
                                            ) + fadeOut(tween(140, easing = FastOutSlowInEasing)),
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth(),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(overlayTrayBg)
                                                    .border(0.6.dp, rimColor, RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                            ) {
                                                var cookieFocused by remember { mutableStateOf(false) }
                                                Box(
                                                    contentAlignment = Alignment.CenterStart,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .defaultMinSize(minHeight = 42.dp)
                                                        .clip(RoundedCornerShape(13.dp))
                                                        .background(fieldBg)
                                                        .then(
                                                            if (cookieFocused) {
                                                                Modifier.border(
                                                                    width = 1.dp,
                                                                    color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                                                                    shape = RoundedCornerShape(13.dp),
                                                                )
                                                            } else {
                                                                Modifier
                                                            },
                                                        )
                                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                                ) {
                                                    if (manualCookieInput.isEmpty()) {
                                                        Text(
                                                            text = "粘贴 key=value; ...",
                                                            color = palette.muted.copy(alpha = 0.58f),
                                                            fontSize = 13.sp,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                    BasicTextField(
                                                        value = manualCookieInput,
                                                        onValueChange = { manualCookieInput = it },
                                                        singleLine = true,
                                                        textStyle = TextStyle(color = palette.text, fontSize = 13.sp),
                                                        cursorBrush = SolidColor(accent),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .onFocusChanged { cookieFocused = it.isFocused },
                                                    )
                                                }
                                                val canManualImport = manualCookieInput.isNotBlank() && !submitting
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .height(42.dp)
                                                        .glassPressable(
                                                            onClick = {
                                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                saveManualCookieString()
                                                            },
                                                            shape = RoundedCornerShape(13.dp),
                                                            tier = GlassPressTier.CapsuleItem,
                                                            enabled = canManualImport,
                                                            isDarkSurface = isDark,
                                                        )
                                                        .clip(RoundedCornerShape(13.dp))
                                                        .background(
                                                            if (canManualImport) accent.copy(alpha = if (isDark) 0.24f else 0.14f)
                                                            else palette.text.copy(alpha = if (isDark) 0.06f else 0.04f),
                                                        )
                                                        .border(
                                                            0.6.dp,
                                                            if (canManualImport) accent.copy(alpha = 0.36f) else rimColor,
                                                            RoundedCornerShape(13.dp),
                                                        )
                                                        .padding(horizontal = 14.dp),
                                                ) {
                                                    Text(
                                                        text = "导入",
                                                        color = if (canManualImport) accent else palette.muted,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Smooth collapsible Manual Cookie Paste toggle (overlays WebView bottom without resizing it)
                                val manualArrowRot by animateFloatAsState(
                                    targetValue = if (manualCookieExpanded) 180f else 0f,
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                                    label = "legadoManualCookieArrow",
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { manualCookieExpanded = !manualCookieExpanded }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        text = "手动粘贴 Cookie",
                                        color = palette.muted,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = null,
                                        tint = palette.muted,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .graphicsLayer { rotationZ = manualArrowRot },
                                    )
                                }

                                // Headless fallback when no WebView URL is configured
                                val hasWebViewUrl = initialWebUrl.isNotBlank() || currentWebUrl.isNotBlank()
                                AnimatedVisibility(
                                    visible = manualCookieExpanded && !hasWebViewUrl,
                                    enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        var cookieFocused by remember { mutableStateOf(false) }
                                        Box(
                                            contentAlignment = Alignment.CenterStart,
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 44.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(fieldBg)
                                                .then(
                                                    if (cookieFocused) {
                                                        Modifier.border(
                                                            width = 1.dp,
                                                            color = accent.copy(alpha = if (isLight) 0.45f else 0.58f),
                                                            shape = RoundedCornerShape(14.dp),
                                                        )
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                .padding(horizontal = 13.dp, vertical = 10.dp),
                                        ) {
                                            if (manualCookieInput.isEmpty()) {
                                                Text(
                                                    text = "粘贴 key=value; ...",
                                                    color = palette.muted.copy(alpha = 0.58f),
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            BasicTextField(
                                                value = manualCookieInput,
                                                onValueChange = { manualCookieInput = it },
                                                singleLine = true,
                                                textStyle = TextStyle(color = palette.text, fontSize = 13.sp),
                                                cursorBrush = SolidColor(accent),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .onFocusChanged { cookieFocused = it.isFocused },
                                            )
                                        }
                                        val canManualImport = manualCookieInput.isNotBlank() && !submitting
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .height(44.dp)
                                                .glassPressable(
                                                    onClick = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        saveManualCookieString()
                                                    },
                                                    shape = RoundedCornerShape(14.dp),
                                                    tier = GlassPressTier.CapsuleItem,
                                                    enabled = canManualImport,
                                                    isDarkSurface = isDark,
                                                )
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(
                                                    if (canManualImport) accent.copy(alpha = if (isDark) 0.24f else 0.14f)
                                                    else palette.text.copy(alpha = if (isDark) 0.06f else 0.04f),
                                                )
                                                .border(
                                                    0.6.dp,
                                                    if (canManualImport) accent.copy(alpha = 0.36f) else rimColor,
                                                    RoundedCornerShape(14.dp),
                                                )
                                                .padding(horizontal = 14.dp),
                                        ) {
                                            Text(
                                                text = "导入",
                                                color = if (canManualImport) accent else palette.muted,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline Feedback Message (animated, zero hard cut)
                AnimatedVisibility(
                    visible = !feedback.isNullOrBlank(),
                    enter = com.squartor.reader.ui.glass.squartorDirectoryExpandEnter(),
                    exit = com.squartor.reader.ui.glass.squartorDirectoryExpandExit(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = feedback.orEmpty(),
                            color = if (feedbackIsError) Color(0xFFE5484D) else accent,
                            fontSize = 12.5.sp,
                            lineHeight = 17.5.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                        val msgNow = feedback.orEmpty()
                        val isCaptchaHint = msgNow.contains("校验码") ||
                            msgNow.contains("验证码") ||
                            msgNow.contains("captcha", ignoreCase = true)
                        val suggestWebLogin = feedbackIsError &&
                            activeTab == LegadoLoginTab.Form &&
                            (isCaptchaHint ||
                                msgNow.contains("Cloudflare", ignoreCase = true) ||
                                msgNow.contains("防爬") ||
                                msgNow.contains("403") ||
                                msgNow.contains("网页"))
                        if (suggestWebLogin) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(36.dp)
                                    .glassPressable(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            activeTab = LegadoLoginTab.WebView
                                            feedback = null
                                        },
                                        shape = CircleShape,
                                        tier = GlassPressTier.CapsuleItem,
                                        isDarkSurface = isDark,
                                    )
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (isDark) 0.22f else 0.13f))
                                    .border(0.6.dp, accent.copy(alpha = 0.34f), CircleShape),
                            ) {
                                Text(
                                    text = if (isCaptchaHint) "切到「网页 / Cookie」填验证码登录" else "切到「网页 / Cookie」过盾登录",
                                    color = accent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegadoLoginSegmentedPill(
    selectedTab: LegadoLoginTab,
    onSelectTab: (LegadoLoginTab) -> Unit,
    palette: AppPalette,
    accent: Color,
) {
    val isDark = !palette.isLight
    val trackBg = if (isDark) Color.White.copy(alpha = 0.075f) else Color.Black.copy(alpha = 0.055f)
    val thumbBg = if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.92f)
    val thumbBorder = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.06f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(CircleShape)
            .background(trackBg)
            .padding(3.dp),
    ) {
        val halfWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selectedTab == LegadoLoginTab.Form) 0.dp else halfWidth,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f),
            label = "legadoLoginSegThumb",
        )
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(halfWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(thumbBg)
                .border(0.6.dp, thumbBorder, CircleShape),
        )
        Row(modifier = Modifier.fillMaxSize()) {
            val formSelected = selectedTab == LegadoLoginTab.Form
            val formColor by animateColorAsState(
                targetValue = if (formSelected) (if (isDark) palette.text else accent) else palette.muted,
                animationSpec = tween(180),
                label = "legadoSegFormColor",
            )
            val webColor by animateColorAsState(
                targetValue = if (!formSelected) (if (isDark) palette.text else accent) else palette.muted,
                animationSpec = tween(180),
                label = "legadoSegWebColor",
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectTab(LegadoLoginTab.Form) },
            ) {
                Text(
                    text = "账号登录",
                    color = formColor,
                    fontSize = 13.sp,
                    fontWeight = if (formSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onSelectTab(LegadoLoginTab.WebView) },
            ) {
                Text(
                    text = "网页 / Cookie",
                    color = webColor,
                    fontSize = 13.sp,
                    fontWeight = if (!formSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LegadoLoginInputSlot(
    field: LegadoLoginField,
    value: String,
    onValueChange: (String) -> Unit,
    palette: AppPalette,
    fieldBg: Color,
    accent: Color,
    isPassword: Boolean,
) {
    val isLight = palette.isLight
    var focused by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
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
        Text(
            text = field.name,
            color = palette.muted.copy(alpha = 0.82f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(end = 12.dp),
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
                    color = palette.muted.copy(alpha = 0.58f),
                    fontSize = 15.sp,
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
                textStyle = TextStyle(
                    color = palette.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                ),
                cursorBrush = SolidColor(accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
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
                    imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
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
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onValueChange("") },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "清空${field.name}",
                    tint = palette.text.copy(alpha = 0.58f),
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
