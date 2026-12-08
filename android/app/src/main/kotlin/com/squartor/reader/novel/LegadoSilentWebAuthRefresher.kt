package com.squartor.reader.novel

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.net.URL
import java.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

internal data class SilentWebAuthRefreshResult(
    val cookieHeader: String,
    val bearerToken: String?,
    val userAgent: String,
    val resolvedUrl: String,
)

/**
 * Pure-JVM helpers + Android headless WebView credential refresher for Legado SPA / Cookie sources.
 * When a saved Bearer JWT expires between cold starts (while Android WebView's persistent
 * `localStorage` / `CookieManager` still holds the live logged-in session & refresh token),
 * this silently boots the SPA in an offscreen WebView to pick up the renewed JWT / cookies
 * without forcing the user to manually re-open the login dialog and tap "保存".
 */
internal object LegadoSilentWebAuthRefresher {

    internal val EXTRACT_JWT_JS: String = """
        (function() {
          try {
            var re = /eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]{10,}/g;
            var nowSec = Math.floor(Date.now() / 1000);
            var fallback = '';
            function scanStorage(st) {
              if (!st) return '';
              for (var i = 0; i < st.length; i++) {
                var k = st.key(i);
                var v = st.getItem(k) || '';
                var matches = v.match(re);
                if (!matches) continue;
                for (var j = 0; j < matches.length; j++) {
                  var tok = matches[j];
                  if (!fallback) fallback = tok;
                  try {
                    var seg = tok.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
                    while (seg.length % 4 !== 0) seg += '=';
                    var payload = JSON.parse(atob(seg));
                    if (!payload || typeof payload.exp !== 'number' || payload.exp > nowSec + 30) {
                      return tok;
                    }
                  } catch (e) {
                    return tok;
                  }
                }
              }
              return '';
            }
            var fresh = scanStorage(window.localStorage) || scanStorage(window.sessionStorage);
            return fresh || fallback || '';
          } catch (e) {}
          return '';
        })();
    """.trimIndent()

    internal fun extractJwtExpEpochSec(jwt: String): Long? {
        val parts = jwt.trim().split('.')
        if (parts.size != 3 || !parts[0].startsWith("eyJ")) return null
        return runCatching {
            val payloadBytes = Base64.getUrlDecoder().decode(parts[1])
            val obj = JSONObject(String(payloadBytes, Charsets.UTF_8))
            if (obj.has("exp") && !obj.isNull("exp")) obj.optLong("exp", -1L).takeIf { it > 0L } else null
        }.getOrNull()
    }

    internal fun isJwtExpiredOrExpiring(
        jwt: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        skewSec: Long = 30L,
    ): Boolean {
        val exp = extractJwtExpEpochSec(jwt) ?: return false
        return exp <= nowEpochSec + skewSec
    }

    internal fun extractBearerToken(headers: Map<String, String>): String? {
        val raw = headers.entries
            .firstOrNull { it.key.equals("Authorization", ignoreCase = true) }
            ?.value
            ?.trim()
            ?: return null
        if (!raw.startsWith("Bearer ", ignoreCase = true)) return null
        return raw.substring(7).trim().takeIf { it.isNotEmpty() }
    }

    internal fun mergeCookieHeaders(baseCookie: String, overrideCookie: String): String {
        val map = LinkedHashMap<String, String>()
        fun ingest(raw: String) {
            raw.split(';').forEach { part ->
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq > 0) {
                    val k = trimmed.substring(0, eq).trim()
                    val v = trimmed.substring(eq + 1).trim()
                    if (k.isNotEmpty()) map[k] = v
                }
            }
        }
        if (baseCookie.isNotBlank()) ingest(baseCookie)
        if (overrideCookie.isNotBlank()) ingest(overrideCookie)
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    internal fun readAndroidWebViewCookies(vararg urls: String): String {
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return ""
        runCatching { cm.flush() }
        val expanded = LinkedHashSet<String>()
        for (raw in urls) {
            val u = raw.trim()
            if (!u.startsWith("http://", ignoreCase = true) && !u.startsWith("https://", ignoreCase = true)) {
                continue
            }
            expanded.add(u)
            val host = runCatching { URL(u).host.lowercase() }.getOrDefault("")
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
        var merged = ""
        for (url in expanded) {
            val cookieStr = runCatching { cm.getCookie(url) }.getOrNull().orEmpty()
            if (cookieStr.isNotBlank()) {
                merged = mergeCookieHeaders(merged, cookieStr)
            }
        }
        return merged
    }

    @SuppressLint("SetJavaScriptEnabled")
    internal suspend fun refreshViaHiddenWebView(
        appContext: Context,
        targetUrl: String,
        sourceUrl: String,
        previousBearer: String?,
        previousCookie: String,
        extractBearer: Boolean,
        timeoutMs: Long = 8_500L,
    ): SilentWebAuthRefreshResult? = withTimeoutOrNull(timeoutMs) {
        withContext(Dispatchers.Main.immediate) {
            val pageFinished = CompletableDeferred<String>()
            var wv: WebView? = null
            try {
                val webView = WebView(appContext).also { wv = it }
                val cm = runCatching { CookieManager.getInstance() }.getOrNull()
                runCatching {
                    cm?.setAcceptCookie(true)
                    cm?.setAcceptThirdPartyCookies(webView, true)
                }
                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    // Strip Android WebView `; wv` & `Version/4.0 ` markers so silent refreshes
                    // never overwrite a synced Chrome Mobile User-Agent bound to cf_clearance.
                    val cleanUa = userAgentString.orEmpty()
                        .replace("; wv)", ")")
                        .replace("; wv;", ";")
                        .replace(Regex("""\bVersion/\d+(?:\.\d+)*\s+"""), "")
                    if (cleanUa.isNotBlank()) {
                        userAgentString = cleanUa
                    }
                }
                val ua = runCatching { webView.settings.userAgentString.orEmpty() }.getOrDefault("")
                var latestUrl = targetUrl
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (!url.isNullOrBlank() && url != "about:blank") {
                            latestUrl = url
                            if (!pageFinished.isCompleted) {
                                pageFinished.complete(url)
                            }
                        }
                    }
                }
                webView.loadUrl(targetUrl)
                withTimeoutOrNull(4_500L) { pageFinished.await() }

                suspend fun evalJwt(): String? {
                    if (!extractBearer) return null
                    val done = CompletableDeferred<String?>()
                    runCatching {
                        webView.evaluateJavascript(EXTRACT_JWT_JS) { raw ->
                            val clean = raw
                                ?.trim()
                                ?.removeSurrounding("\"")
                                ?.takeIf { it.startsWith("eyJ") && it.count { ch -> ch == '.' } == 2 }
                            if (!done.isCompleted) done.complete(clean)
                        }
                    }.onFailure {
                        if (!done.isCompleted) done.complete(null)
                    }
                    return withTimeoutOrNull(1_200L) { done.await() }
                }

                var bestJwt: String? = null
                var bestCookie = ""
                // Poll briefly after page load so SPAs have time to complete their automatic
                // silent token renewal request and write the new JWT into localStorage.
                for (attempt in 0 until 12) {
                    val curJwt = evalJwt()
                    val curCookie = readAndroidWebViewCookies(latestUrl, targetUrl, sourceUrl)
                    if (!curJwt.isNullOrBlank()) bestJwt = curJwt
                    if (curCookie.isNotBlank()) bestCookie = curCookie

                    val jwtChangedAndValid = !curJwt.isNullOrBlank() &&
                        !isJwtExpiredOrExpiring(curJwt) &&
                        (previousBearer.isNullOrBlank() || curJwt != previousBearer)
                    val jwtValidFallback = attempt >= 4 &&
                        !curJwt.isNullOrBlank() &&
                        !isJwtExpiredOrExpiring(curJwt)
                    val cookieImproved = curCookie.isNotBlank() &&
                        (previousCookie.isBlank() || curCookie != previousCookie)

                    if (extractBearer) {
                        if (jwtChangedAndValid || jwtValidFallback || (previousBearer.isNullOrBlank() && cookieImproved && attempt >= 2)) {
                            return@withContext SilentWebAuthRefreshResult(
                                cookieHeader = curCookie,
                                bearerToken = curJwt,
                                userAgent = ua,
                                resolvedUrl = latestUrl,
                            )
                        }
                    } else if (cookieImproved || (attempt >= 3 && curCookie.isNotBlank())) {
                        return@withContext SilentWebAuthRefreshResult(
                            cookieHeader = curCookie,
                            bearerToken = null,
                            userAgent = ua,
                            resolvedUrl = latestUrl,
                        )
                    }
                    delay(320L)
                }

                if (!bestJwt.isNullOrBlank() || bestCookie.isNotBlank()) {
                    SilentWebAuthRefreshResult(
                        cookieHeader = bestCookie,
                        bearerToken = bestJwt,
                        userAgent = ua,
                        resolvedUrl = latestUrl,
                    )
                } else {
                    null
                }
            } catch (_: Throwable) {
                null
            } finally {
                wv?.let { view ->
                    runCatching {
                        view.stopLoading()
                        view.loadUrl("about:blank")
                        view.clearHistory()
                        view.destroy()
                    }
                }
            }
        }
    }
}
