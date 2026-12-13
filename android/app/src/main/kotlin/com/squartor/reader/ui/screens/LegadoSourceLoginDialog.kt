package com.squartor.reader.ui.screens

import android.webkit.CookieManager
import android.webkit.WebView
import java.net.URL
import java.security.MessageDigest
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width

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

internal fun clearWebViewCookiesForUrls(vararg urls: String) {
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
