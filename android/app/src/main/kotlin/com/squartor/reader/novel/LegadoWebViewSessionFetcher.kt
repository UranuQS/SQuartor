package com.squartor.reader.novel

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.util.Log
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.Keep
import com.squartor.reader.comic.VeneraHttpResponse
import java.io.ByteArrayInputStream
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Same-origin Chromium WebView `fetch()` bridge that preserves a user's already-authenticated
 * visible WebView session (TLS/JA4 fingerprint, HTTP/2 stack, Client Hints, and `CookieManager`)
 * when an origin behind Cloudflare rejects OkHttp's non-Chromium TLS stack with HTTP 403.
 *
 * Security & policy contract:
 * - Strictly NEVER solves, clicks through, waits out, or bypasses any CAPTCHA, Turnstile,
 *   or anti-bot challenge.
 * - Anchors the origin via a synthetic local empty HTML document (`/__sq_origin_bridge__`)
 *   intercepted in `shouldInterceptRequest` (zero network traffic to anchor origin).
 * - Executes a single `window.fetch(..., { credentials: 'include' })` and immediately returns
 *   whatever status the server responds with (including HTTP 403 / challenge HTML so the UI
 *   prompts the user to verify manually in the visible WebView login dialog).
 */
internal object LegadoWebViewSessionFetcher {
    private const val TAG = "SquartorWebSession"
    private const val BRIDGE_PATH = "/__sq_origin_bridge__"
    private const val IDLE_DESTROY_DELAY_MS = 120_000L

    private val fetchMutex = Mutex()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val reqSeq = AtomicInteger(1)
    private val pendingResults = ConcurrentHashMap<Int, CompletableDeferred<VeneraHttpResponse>>()

    @Volatile
    private var cachedWebView: WebView? = null
    @Volatile
    private var cachedOrigin: String = ""
    @Volatile
    private var originReadyDeferred: CompletableDeferred<Boolean>? = null

    private val destroyIdleRunnable = Runnable {
        destroyBridgeOnMain()
    }

    private val FORBIDDEN_FETCH_HEADERS = setOf(
        "user-agent",
        "cookie",
        "host",
        "origin",
        "referer",
        "accept-encoding",
        "content-length",
        "connection",
        "upgrade-insecure-requests",
    )

    internal fun sanitizeChromeMobileUserAgent(rawUa: String): String =
        rawUa
            .replace("; wv)", ")")
            .replace("; wv;", ";")
            .replace(Regex("""\bVersion/\d+(?:\.\d+)*\s+"""), "")
            .trim()

    private fun extractOrigin(url: String): String? {
        val parsed = runCatching { URL(url.trim()) }.getOrNull() ?: return null
        val scheme = parsed.protocol?.lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") return null
        val host = parsed.host?.lowercase(Locale.US).orEmpty()
        if (host.isBlank()) return null
        val portPart = if (parsed.port > 0 &&
            !((scheme == "http" && parsed.port == 80) || (scheme == "https" && parsed.port == 443))
        ) {
            ":${parsed.port}"
        } else {
            ""
        }
        return "$scheme://$host$portPart"
    }

    internal fun hasExistingCookiesForUrl(url: String): Boolean =
        LegadoSilentWebAuthRefresher.readAndroidWebViewCookies(url).isNotBlank()

    @Keep
    class FetchBridgeJsApi {
        @Keep
        @JavascriptInterface
        fun onResult(
            reqId: Int,
            status: Int,
            finalUrl: String?,
            contentType: String?,
            cfMitigated: String?,
            serverHeader: String?,
            bodyBase64: String?,
            errorMsg: String?,
        ) {
            Log.d(TAG, "onResult reqId=$reqId status=$status cf=${cfMitigated.orEmpty()} b64Len=${bodyBase64?.length ?: 0} err=${errorMsg.orEmpty()}")
            val deferred = pendingResults.remove(reqId) ?: return
            if (!errorMsg.isNullOrBlank() && status <= 0) {
                deferred.completeExceptionally(java.io.IOException("WebView fetch failed: $errorMsg"))
                return
            }
            val bytes = if (!bodyBase64.isNullOrEmpty()) {
                runCatching { Base64.decode(bodyBase64, Base64.DEFAULT) }.getOrDefault(ByteArray(0))
            } else {
                ByteArray(0)
            }
            val respHeaders = linkedMapOf<String, String>()
            if (!contentType.isNullOrBlank()) respHeaders["content-type"] = contentType
            if (!cfMitigated.isNullOrBlank()) respHeaders["cf-mitigated"] = cfMitigated
            if (!serverHeader.isNullOrBlank()) respHeaders["server"] = serverHeader
            deferred.complete(
                VeneraHttpResponse(
                    status = status,
                    headers = respHeaders,
                    bodyBytes = bytes,
                    finalUrl = finalUrl.orEmpty(),
                ),
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureBridgeWebViewOnMain(appContext: Context): WebView {
        cachedWebView?.let { return it }
        val wv = WebView(appContext.applicationContext)
        val cm = runCatching { CookieManager.getInstance() }.getOrNull()
        runCatching {
            cm?.setAcceptCookie(true)
            cm?.setAcceptThirdPartyCookies(wv, true)
        }
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            loadsImagesAutomatically = false
            blockNetworkImage = true
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            val cleanUa = sanitizeChromeMobileUserAgent(userAgentString.orEmpty())
            if (cleanUa.isNotBlank()) {
                userAgentString = cleanUa
            }
        }
        wv.addJavascriptInterface(FetchBridgeJsApi(), "__sqFetchBridge")
        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?,
            ): WebResourceResponse? {
                val u = request?.url ?: return null
                if (u.path == BRIDGE_PATH) {
                    val html = "<!doctype html><html><head><meta charset=\"utf-8\"></head><body></body></html>"
                    return WebResourceResponse(
                        "text/html",
                        "UTF-8",
                        200,
                        "OK",
                        mapOf("Cache-Control" to "no-store"),
                        ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)),
                    )
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (url?.contains(BRIDGE_PATH) == true) {
                    originReadyDeferred?.let { d ->
                        if (!d.isCompleted) d.complete(true)
                    }
                }
            }
        }
        cachedWebView = wv
        return wv
    }

    private fun destroyBridgeOnMain() {
        val wv = cachedWebView ?: return
        cachedWebView = null
        cachedOrigin = ""
        originReadyDeferred = null
        runCatching {
            wv.stopLoading()
            wv.removeJavascriptInterface("__sqFetchBridge")
            wv.destroy()
        }
    }

    private fun rescheduleIdleDestroy() {
        mainHandler.removeCallbacks(destroyIdleRunnable)
        mainHandler.postDelayed(destroyIdleRunnable, IDLE_DESTROY_DELAY_MS)
    }

    suspend fun fetch(
        appContext: Context,
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        timeoutMs: Int = 18_000,
    ): VeneraHttpResponse? {
        val origin = extractOrigin(url) ?: return null
        return fetchMutex.withLock {
            val reqId = reqSeq.getAndIncrement()
            val deferred = CompletableDeferred<VeneraHttpResponse>()
            pendingResults[reqId] = deferred
            try {
                val anchorOk = withContext(Dispatchers.Main.immediate) {
                    mainHandler.removeCallbacks(destroyIdleRunnable)
                    val wv = ensureBridgeWebViewOnMain(appContext)
                    if (cachedOrigin != origin) {
                        val ready = CompletableDeferred<Boolean>()
                        originReadyDeferred = ready
                        cachedOrigin = origin
                        wv.loadUrl("$origin$BRIDGE_PATH")
                        ready
                    } else {
                        null
                    }
                }
                if (anchorOk != null) {
                    val loaded = withTimeoutOrNull(3_000L) { anchorOk.await() } == true
                    if (!loaded) {
                        Log.w(TAG, "anchor timeout origin=$origin")
                        withContext(Dispatchers.Main.immediate) { destroyBridgeOnMain() }
                        return@withLock null
                    }
                    Log.d(TAG, "anchor ready origin=$origin")
                }

                val safeHeaders = JSONObject()
                for ((rawK, rawV) in headers) {
                    val k = rawK.trim()
                    val low = k.lowercase(Locale.US)
                    if (k.isEmpty() || low in FORBIDDEN_FETCH_HEADERS || low.startsWith("sec-") || low.startsWith("proxy-")) {
                        continue
                    }
                    safeHeaders.put(k, rawV.replace("\r", "").replace("\n", ""))
                }
                val upperMethod = method.uppercase(Locale.US).ifBlank { "GET" }
                val bodyBase64 = if (body != null && body.isNotEmpty() && upperMethod != "GET" && upperMethod != "HEAD") {
                    Base64.encodeToString(body, Base64.NO_WRAP)
                } else {
                    ""
                }
                val js = """
                    (async function() {
                      const reqId = $reqId;
                      try {
                        const opts = {
                          method: ${JSONObject.quote(upperMethod)},
                          credentials: 'include',
                          redirect: 'follow',
                          headers: $safeHeaders
                        };
                        const b64Body = ${JSONObject.quote(bodyBase64)};
                        if (b64Body && b64Body.length > 0) {
                          const bin = atob(b64Body);
                          const arr = new Uint8Array(bin.length);
                          for (let i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
                          opts.body = arr;
                        }
                        const resp = await fetch(${JSONObject.quote(url)}, opts);
                        const buf = await resp.arrayBuffer();
                        const bytes = new Uint8Array(buf);
                        let binStr = '';
                        const chunkSize = 0x8000;
                        for (let i = 0; i < bytes.length; i += chunkSize) {
                          binStr += String.fromCharCode.apply(null, bytes.subarray(i, i + chunkSize));
                        }
                        const outB64 = btoa(binStr);
                        __sqFetchBridge.onResult(
                          reqId,
                          resp.status || 0,
                          resp.url || ${JSONObject.quote(url)},
                          resp.headers.get('content-type') || '',
                          resp.headers.get('cf-mitigated') || '',
                          resp.headers.get('server') || '',
                          outB64,
                          ''
                        );
                      } catch (e) {
                        __sqFetchBridge.onResult(reqId, 0, ${JSONObject.quote(url)}, '', '', '', '', String(e && e.message ? e.message : e));
                      }
                    })();
                """.trimIndent()

                withContext(Dispatchers.Main.immediate) {
                    cachedWebView?.evaluateJavascript(js, null)
                        ?: deferred.completeExceptionally(IllegalStateException("WebView bridge unavailable"))
                }

                val resp = withTimeoutOrNull(timeoutMs.toLong().coerceIn(5_000L, 25_000L)) {
                    deferred.await()
                }
                rescheduleIdleDestroy()
                if (resp != null) {
                    runCatching { CookieManager.getInstance().flush() }
                    Log.d(TAG, "fetch host=${runCatching { URL(url).host }.getOrDefault("")} status=${resp.status} bytes=${resp.bodyBytes.size}")
                } else {
                    Log.w(TAG, "fetch timeout reqId=$reqId host=${runCatching { URL(url).host }.getOrDefault("")}")
                }
                resp
            } catch (t: Throwable) {
                Log.w(TAG, "fetch err=${t.javaClass.simpleName}:${t.message?.take(120)}")
                rescheduleIdleDestroy()
                null
            } finally {
                pendingResults.remove(reqId)
            }
        }
    }
}
