package com.squartor.reader.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.net.URL
import java.security.MessageDigest
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal enum class LegadoLoginTab {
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
internal val WEBVIEW_DVH_POLYFILL_JS = """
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
internal val WEBVIEW_UPGRADE_HTTP_FORM_TO_HTTPS_JS = """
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

internal fun extractOriginUrl(rawUrl: String): String? = runCatching {
    val u = URL(rawUrl.trim())
    val portPart = if (u.port > 0 && u.port != u.defaultPort) ":${u.port}" else ""
    "${u.protocol}://${u.host}$portPart"
}.getOrNull()

internal fun extractHostLower(rawUrl: String): String = runCatching {
    URL(rawUrl.trim()).host.lowercase()
}.getOrDefault("")

internal fun summarizeCookieKeysForLog(rawUrl: String): String {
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

internal const val WEBVIEW_SYNTHETIC_WIPE_PATH = "/__sq_wipe_origin__"
internal const val WEBVIEW_WIPE_DONE_MARKER = "__SQ_WIPE_DONE__"

private const val WEBVIEW_WIPE_PREFS_NAME = "squartor_webview_wipe"
private const val PREF_KEY_PENDING_HOSTS = "pending_hosts"
private const val PREF_KEY_VISITED_PREFIX = "visited_hosts::"
private const val PREF_KEY_WIPE_V2_MIGRATED = "wipe_v2_migrated"

private val IPV4_HOST_REGEX = Regex("""^\d+(?:\.\d+){3}$""")

private val pendingWebStorageWipeHosts: MutableSet<String> =
    Collections.synchronizedSet(HashSet<String>())

internal fun isSyntheticWipeUrl(url: String): Boolean {
    val trimmed = url.trim()
    return trimmed.contains(WEBVIEW_SYNTHETIC_WIPE_PATH, ignoreCase = true)
}

internal fun buildSyntheticWipeUrl(rawUrl: String): String {
    val origin = extractOriginUrl(rawUrl)
    if (!origin.isNullOrBlank()) {
        return "$origin$WEBVIEW_SYNTHETIC_WIPE_PATH"
    }
    val host = extractHostLower(rawUrl)
    return if (host.isNotBlank()) "https://$host$WEBVIEW_SYNTHETIC_WIPE_PATH" else ""
}

internal fun extractApexHost(host: String): String? {
    val clean = host.trim().lowercase()
    if (clean.isBlank() || IPV4_HOST_REGEX.matches(clean)) return null
    val parts = clean.split('.').filter { it.isNotBlank() }
    if (parts.size <= 2) return null
    return "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
}

internal fun expandHostsForSessionWipe(rawUrlsOrHosts: Collection<String>): Set<String> {
    val hosts = LinkedHashSet<String>()
    for (raw in rawUrlsOrHosts) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) continue
        val host = if (trimmed.contains("://")) {
            extractHostLower(trimmed)
        } else {
            trimmed.substringBefore('/').substringBefore(':').lowercase()
        }
        if (host.isBlank() || host.contains(' ') || host.contains('\n')) continue
        hosts.add(host)
        val apex = extractApexHost(host)
        if (apex != null) {
            hosts.add(apex)
            hosts.add("www.$apex")
            hosts.add("api.$apex")
            hosts.add("auth.$apex")
        } else if (!IPV4_HOST_REGEX.matches(host) && host.contains('.')) {
            hosts.add("www.$host")
            hosts.add("api.$host")
            hosts.add("auth.$host")
        }
    }
    return hosts
}

internal fun buildSyntheticWipeHtml(host: String): String {
    val safeHost = host.trim().lowercase().replace(Regex("""[^a-z0-9.\-:]"""), "")
    val safeApex = extractApexHost(safeHost).orEmpty()
    return """
<!doctype html>
<html>
<head><meta charset="utf-8"><title>Clearing</title></head>
<body>
<script>
(async function() {
  var finish = function() {
    try { document.title = '$WEBVIEW_WIPE_DONE_MARKER'; } catch (e) {}
    try { console.log('$WEBVIEW_WIPE_DONE_MARKER'); } catch (e) {}
  };
  try { window.localStorage && window.localStorage.clear(); } catch (e) {}
  try { window.sessionStorage && window.sessionStorage.clear(); } catch (e) {}
  try {
    var rawCookies = document.cookie || '';
    if (rawCookies) {
      var pairs = rawCookies.split(';');
      var paths = ['/', '/api', '/api/auth', '/auth', '/user'];
      var domains = ['', '$safeHost', '.$safeHost'];
      if ('$safeApex') { domains.push('$safeApex', '.$safeApex'); }
      for (var i = 0; i < pairs.length; i++) {
        var name = pairs[i].split('=')[0].trim();
        if (!name) continue;
        for (var p = 0; p < paths.length; p++) {
          for (var d = 0; d < domains.length; d++) {
            var domAttr = domains[d] ? '; domain=' + domains[d] : '';
            document.cookie = name + '=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; path=' + paths[p] + domAttr;
            document.cookie = name + '=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; path=' + paths[p] + domAttr + '; Secure';
          }
        }
      }
    }
  } catch (e) {}
  var tasks = [];
  try {
    if (window.indexedDB && typeof window.indexedDB.databases === 'function') {
      tasks.push(window.indexedDB.databases().then(function(dbs) {
        return Promise.all((dbs || []).map(function(db) {
          return new Promise(function(resolve) {
            if (!db || !db.name) { resolve(); return; }
            var done = false;
            var ok = function() { if (!done) { done = true; resolve(); } };
            setTimeout(ok, 450);
            try {
              var req = window.indexedDB.deleteDatabase(db.name);
              req.onsuccess = ok;
              req.onerror = ok;
              req.onblocked = ok;
            } catch (e) { ok(); }
          });
        }));
      }).catch(function(){}));
    }
  } catch (e) {}
  try {
    if (window.caches && typeof window.caches.keys === 'function') {
      tasks.push(window.caches.keys().then(function(keys) {
        return Promise.all((keys || []).map(function(k) {
          return window.caches.delete(k).catch(function(){});
        }));
      }).catch(function(){}));
    }
  } catch (e) {}
  try {
    if (navigator.serviceWorker && typeof navigator.serviceWorker.getRegistrations === 'function') {
      tasks.push(navigator.serviceWorker.getRegistrations().then(function(regs) {
        return Promise.all((regs || []).map(function(r) {
          return r.unregister().catch(function(){});
        }));
      }).catch(function(){}));
    }
  } catch (e) {}
  try {
    await Promise.race([
      Promise.all(tasks),
      new Promise(function(resolve) { setTimeout(resolve, 750); })
    ]);
  } catch (e) {}
  try { window.localStorage && window.localStorage.clear(); } catch (e) {}
  try { window.sessionStorage && window.sessionStorage.clear(); } catch (e) {}
  finish();
})();
</script>
</body>
</html>
    """.trimIndent()
}

internal fun buildSyntheticWipeResponse(host: String): WebResourceResponse {
    val html = buildSyntheticWipeHtml(host)
    val headers = mapOf(
        "Clear-Site-Data" to "\"cache\", \"cookies\", \"storage\"",
        "Cache-Control" to "no-store, no-cache, must-revalidate",
        "Pragma" to "no-cache",
    )
    return WebResourceResponse(
        "text/html",
        "utf-8",
        200,
        "OK",
        headers,
        ByteArrayInputStream(html.toByteArray(Charsets.UTF_8)),
    )
}

internal fun recordLoginVisitedHost(context: Context?, sourceKey: String?, url: String) {
    if (context == null || sourceKey.isNullOrBlank()) return
    val host = extractHostLower(url)
    if (host.isBlank() || isSyntheticWipeUrl(url)) return
    runCatching {
        val prefs = context.applicationContext.getSharedPreferences(WEBVIEW_WIPE_PREFS_NAME, Context.MODE_PRIVATE)
        val key = "$PREF_KEY_VISITED_PREFIX$sourceKey"
        val cur = prefs.getStringSet(key, null)?.toMutableSet() ?: LinkedHashSet()
        if (cur.size < 8 && cur.add(host)) {
            prefs.edit().putStringSet(key, cur).apply()
        }
    }
}

internal fun getLoginVisitedHosts(context: Context?, sourceKey: String?): Set<String> {
    if (context == null || sourceKey.isNullOrBlank()) return emptySet()
    return runCatching {
        val prefs = context.applicationContext.getSharedPreferences(WEBVIEW_WIPE_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getStringSet("$PREF_KEY_VISITED_PREFIX$sourceKey", null)?.toSet().orEmpty()
    }.getOrDefault(emptySet())
}

private fun clearLoginVisitedHosts(context: Context?, sourceKey: String?) {
    if (context == null || sourceKey.isNullOrBlank()) return
    runCatching {
        val prefs = context.applicationContext.getSharedPreferences(WEBVIEW_WIPE_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove("$PREF_KEY_VISITED_PREFIX$sourceKey").apply()
    }
}

private fun persistPendingWipeHosts(context: Context?, addHosts: Collection<String> = emptyList(), removeHosts: Collection<String> = emptyList()) {
    if (context == null) return
    runCatching {
        val prefs = context.applicationContext.getSharedPreferences(WEBVIEW_WIPE_PREFS_NAME, Context.MODE_PRIVATE)
        val cur = prefs.getStringSet(PREF_KEY_PENDING_HOSTS, null)?.toMutableSet() ?: HashSet()
        var changed = false
        for (h in addHosts) {
            if (h.isNotBlank() && cur.add(h)) changed = true
        }
        for (h in removeHosts) {
            if (h.isNotBlank() && cur.remove(h)) changed = true
        }
        if (changed) {
            prefs.edit().putStringSet(PREF_KEY_PENDING_HOSTS, cur).apply()
        }
    }
}

private fun loadPersistedPendingWipeHosts(context: Context?): Set<String> {
    if (context == null) return emptySet()
    return runCatching {
        val prefs = context.applicationContext.getSharedPreferences(WEBVIEW_WIPE_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getStringSet(PREF_KEY_PENDING_HOSTS, null)?.toSet().orEmpty()
    }.getOrDefault(emptySet())
}

internal fun scheduleWipeForLoggedOutSourcesOnce(context: Context?, loggedOutUrls: Collection<String>) {
    if (context == null || loggedOutUrls.isEmpty()) return
    runCatching {
        val prefs = context.applicationContext.getSharedPreferences(WEBVIEW_WIPE_PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getBoolean(PREF_KEY_WIPE_V2_MIGRATED, false)) return
        val hosts = expandHostsForSessionWipe(loggedOutUrls)
        if (hosts.isNotEmpty()) {
            pendingWebStorageWipeHosts.addAll(hosts)
            persistPendingWipeHosts(context, addHosts = hosts)
        }
        prefs.edit().putBoolean(PREF_KEY_WIPE_V2_MIGRATED, true).apply()
    }
}

internal fun hasPendingWebStorageWipe(context: Context?, url: String): Boolean {
    val host = extractHostLower(url)
    if (host.isBlank()) return false
    val apex = extractApexHost(host)
    if (pendingWebStorageWipeHosts.contains(host) || (apex != null && pendingWebStorageWipeHosts.contains(apex))) {
        return true
    }
    val persisted = loadPersistedPendingWipeHosts(context)
    if (persisted.contains(host) || (apex != null && persisted.contains(apex))) {
        pendingWebStorageWipeHosts.addAll(persisted)
        return true
    }
    return false
}

internal fun consumePendingWebStorageWipe(context: Context?, url: String): Boolean {
    val host = extractHostLower(url)
    if (host.isBlank()) return false
    val apex = extractApexHost(host)
    val toRemove = buildList {
        add(host)
        if (apex != null) add(apex)
    }
    var matched = pendingWebStorageWipeHosts.remove(host)
    if (apex != null && pendingWebStorageWipeHosts.remove(apex)) {
        matched = true
    }
    val persisted = loadPersistedPendingWipeHosts(context)
    if (persisted.contains(host) || (apex != null && persisted.contains(apex))) {
        matched = true
    }
    persistPendingWipeHosts(context, removeHosts = toRemove)
    return matched
}

internal fun clearWebViewSessionForUrls(
    context: Context? = null,
    sourceKey: String? = null,
    vararg urls: String,
) {
    val allInputs = ArrayList<String>(urls.size + 8)
    urls.forEach { if (it.isNotBlank()) allInputs.add(it) }
    allInputs.addAll(getLoginVisitedHosts(context, sourceKey))
    val hosts = expandHostsForSessionWipe(allInputs)
    if (hosts.isEmpty()) return

    pendingWebStorageWipeHosts.addAll(hosts)
    persistPendingWipeHosts(context, addHosts = hosts)

    val apexSet = hosts.mapNotNull { extractApexHost(it) }.toSet()
    val probePaths = listOf("/", "/api/", "/api/auth/", "/auth/", "/user/")
    val expirePaths = listOf("/", "/api", "/api/auth", "/auth", "/user")

    val cm = runCatching { CookieManager.getInstance() }.getOrNull()
    if (cm != null) {
        val allCookieNames = LinkedHashSet<String>()
        for (host in hosts) {
            for (p in probePaths) {
                val existingHttps = runCatching { cm.getCookie("https://$host$p") }.getOrNull().orEmpty()
                if (existingHttps.isNotBlank()) {
                    existingHttps.split(';').forEach { seg ->
                        val name = seg.substringBefore('=').trim()
                        if (name.isNotEmpty()) allCookieNames.add(name)
                    }
                }
            }
            val existingHttp = runCatching { cm.getCookie("http://$host/") }.getOrNull().orEmpty()
            if (existingHttp.isNotBlank()) {
                existingHttp.split(';').forEach { seg ->
                    val name = seg.substringBefore('=').trim()
                    if (name.isNotEmpty()) allCookieNames.add(name)
                }
            }
        }
        for (name in allCookieNames) {
            for (host in hosts) {
                val httpsRoot = "https://$host/"
                val httpRoot = "http://$host/"
                for (path in expirePaths) {
                    runCatching {
                        cm.setCookie(httpsRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; path=$path")
                        cm.setCookie(httpsRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; path=$path; Secure")
                        cm.setCookie(httpsRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; path=$path; Secure; SameSite=None")
                        cm.setCookie(httpsRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; domain=$host; path=$path; Secure")
                        cm.setCookie(httpsRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; domain=.$host; path=$path; Secure")
                        cm.setCookie(httpsRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; domain=$host; path=$path")
                        cm.setCookie(httpsRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; domain=.$host; path=$path")
                        cm.setCookie(httpRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; path=$path")
                        cm.setCookie(httpRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; domain=$host; path=$path")
                        cm.setCookie(httpRoot, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; domain=.$host; path=$path")
                    }
                }
            }
        }
        runCatching { cm.flush() }
    }

    val ws = runCatching { WebStorage.getInstance() }.getOrNull()
    if (ws != null) {
        runCatching {
            ws.getOrigins { originMap ->
                originMap?.keys?.forEach { rawKey ->
                    val keyStr = rawKey?.toString().orEmpty()
                    val keyHost = extractHostLower(keyStr)
                    if (keyHost.isNotBlank() && (
                            keyHost in hosts ||
                                apexSet.any { apex -> keyHost == apex || keyHost.endsWith(".$apex") }
                            )
                    ) {
                        runCatching { ws.deleteOrigin(keyStr) }
                    }
                }
            }
        }
        for (host in hosts) {
            runCatching { ws.deleteOrigin("https://$host") }
            runCatching { ws.deleteOrigin("https://$host/") }
            runCatching { ws.deleteOrigin("http://$host") }
            runCatching { ws.deleteOrigin("http://$host/") }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
internal suspend fun wipeWebViewSessionNow(
    context: Context,
    sourceKey: String? = null,
    vararg urls: String,
) {
    val visited = getLoginVisitedHosts(context, sourceKey)
    clearWebViewSessionForUrls(context = context, sourceKey = sourceKey, urls = urls)

    val targetOrigins = LinkedHashSet<String>()
    for (raw in urls) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) continue
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            extractOriginUrl(trimmed)?.let { origin ->
                targetOrigins.add(origin)
                if (origin.startsWith("http://", ignoreCase = true)) {
                    targetOrigins.add("https://${origin.removePrefix("http://")}")
                }
            }
        } else {
            val host = trimmed.substringBefore('/').substringBefore(':').lowercase()
            if (host.isNotBlank() && !host.contains(' ') && host.contains('.')) {
                targetOrigins.add("https://$host")
            }
        }
    }
    visited.forEach { host ->
        if (host.isNotBlank()) targetOrigins.add("https://$host")
    }
    val originsToWipe = targetOrigins.take(4)
    if (originsToWipe.isEmpty()) {
        clearLoginVisitedHosts(context, sourceKey)
        return
    }

    withTimeoutOrNull(2_800L) {
        withContext(Dispatchers.Main.immediate) {
            var wv: WebView? = null
            try {
                val webView = WebView(context.applicationContext).also { wv = it }
                webView.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    loadsImagesAutomatically = false
                    blockNetworkImage = true
                }
                val cm = runCatching { CookieManager.getInstance() }.getOrNull()
                runCatching {
                    cm?.setAcceptCookie(true)
                    cm?.setAcceptThirdPartyCookies(webView, true)
                }

                for (origin in originsToWipe) {
                    val host = extractHostLower(origin)
                    if (host.isBlank()) continue
                    val done = CompletableDeferred<Boolean>()
                    webView.webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (isSyntheticWipeUrl(reqUrl)) {
                                return buildSyntheticWipeResponse(extractHostLower(reqUrl).ifBlank { host })
                            }
                            return WebResourceResponse(
                                "text/plain",
                                "utf-8",
                                204,
                                "No Content",
                                emptyMap(),
                                ByteArrayInputStream(ByteArray(0)),
                            )
                        }
                    }
                    webView.webChromeClient = object : WebChromeClient() {
                        override fun onReceivedTitle(view: WebView?, title: String?) {
                            if (title == WEBVIEW_WIPE_DONE_MARKER && !done.isCompleted) {
                                done.complete(true)
                            }
                        }

                        override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                            if (consoleMessage?.message() == WEBVIEW_WIPE_DONE_MARKER && !done.isCompleted) {
                                done.complete(true)
                                return true
                            }
                            return super.onConsoleMessage(consoleMessage)
                        }
                    }
                    webView.loadUrl(buildSyntheticWipeUrl(origin))
                    val ok = withTimeoutOrNull(1_100L) { done.await() } == true
                    if (ok) {
                        consumePendingWebStorageWipe(context, origin)
                    }
                }
                runCatching { webView.clearCache(true) }
                runCatching { webView.clearHistory() }
                runCatching { CookieManager.getInstance().flush() }
            } catch (_: Throwable) {
                // Pending wipe flags remain persisted so SafariImmersiveWebLoginOverlay finishes wiping on next open.
            } finally {
                wv?.let { instance ->
                    runCatching {
                        instance.stopLoading()
                        instance.destroy()
                    }
                }
            }
        }
    }
    clearLoginVisitedHosts(context, sourceKey)
}

internal fun clearWebViewCookiesForUrls(vararg urls: String) {
    clearWebViewSessionForUrls(context = null, sourceKey = null, urls = urls)
}

internal fun collectMergedWebViewCookies(vararg urls: String): String {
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
