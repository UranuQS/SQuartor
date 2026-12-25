package com.squartor.reader.comic

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File
import java.net.URI
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Comment as JsoupComment
import org.jsoup.nodes.Document as JsoupDocument
import org.jsoup.nodes.Element as JsoupElement
import org.jsoup.nodes.Node as JsoupNode
import org.jsoup.nodes.TextNode as JsoupTextNode

/**
 * Pure JVM + Android host implementations for the Venera JS API (`doc/js_api.md`):
 * - `VeneraCryptoBridge`: UTF-8 / Base64 / Hex / MD5 / SHA / HMAC / AES / RSA
 * - `VeneraHtmlDomStore`: Jsoup-backed `HtmlDocument` / `HtmlElement` / `HtmlNode`
 * - `VeneraCookieStore`: Persistent domain-scoped cookie jar
 * - `VeneraHttpClient`: Full HTTP client with headers, cookies, gzip, and binary body support
 * - `VeneraSourceStorage`: Per-source persistent key-value data, settings, and login flags
 * - `VeneraBitmapImageStore`: Android Bitmap/Canvas host backing `ImageLoadingConfig.modifyImage`
 */
internal object VeneraCryptoBridge {
    private val hexChars = "0123456789abcdef".toCharArray()

    fun encodeBase64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

    fun decodeBase64(value: String): ByteArray {
        val cleaned = value
            .trimStart('\uFEFF')
            .replace(Regex("\\s+"), "")
        if (cleaned.isEmpty()) return ByteArray(0)
        val padded = when (cleaned.length % 4) {
            2 -> "$cleaned=="
            3 -> "$cleaned="
            else -> cleaned
        }
        return runCatching { Base64.getDecoder().decode(padded) }
            .getOrElse { Base64.getUrlDecoder().decode(padded) }
    }

    fun hexEncode(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }

    fun digest(algorithm: String, bytes: ByteArray): ByteArray =
        MessageDigest.getInstance(algorithm).digest(bytes)

    fun hmac(key: ByteArray, value: ByteArray, hash: String): ByteArray {
        val algo = when (hash.lowercase(Locale.US).replace("-", "")) {
            "md5" -> "HmacMD5"
            "sha1" -> "HmacSHA1"
            "sha256" -> "HmacSHA256"
            "sha384" -> "HmacSHA384"
            "sha512" -> "HmacSHA512"
            else -> "HmacSHA256"
        }
        val mac = Mac.getInstance(algo)
        mac.init(SecretKeySpec(key, algo))
        return mac.doFinal(value)
    }

    fun decryptAesEcb(value: ByteArray, key: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/ECB/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
        return cipher.doFinal(value)
    }

    fun decryptAesCbc(value: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(value)
    }

    fun decryptAesCfb(value: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CFB/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(value)
    }

    fun decryptAesOfb(value: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/OFB/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(value)
    }

    fun decryptRsa(value: ByteArray, keyBytes: ByteArray): ByteArray {
        val raw = String(keyBytes, Charsets.UTF_8)
        val stripped = raw
            .replace("-----BEGIN PRIVATE KEY-----", "")
            .replace("-----END PRIVATE KEY-----", "")
            .replace("-----BEGIN RSA PRIVATE KEY-----", "")
            .replace("-----END RSA PRIVATE KEY-----", "")
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .replace("\\s".toRegex(), "")
        val der = runCatching { decodeBase64(stripped) }.getOrElse { keyBytes }
        val kf = KeyFactory.getInstance("RSA")
        val cipher = Cipher.getInstance("RSA/ECB/PKCS1Padding")
        val key = runCatching { kf.generatePrivate(PKCS8EncodedKeySpec(der)) }
            .getOrElse { kf.generatePublic(X509EncodedKeySpec(der)) }
        cipher.init(Cipher.DECRYPT_MODE, key)
        return cipher.doFinal(value)
    }
}

internal class VeneraHtmlDomStore {
    private val nextId = AtomicInteger(1)
    private val objects = ConcurrentHashMap<Int, Any>()
    private val docChildren = ConcurrentHashMap<Int, MutableList<Int>>()

    private fun register(docId: Int, node: Any): Int {
        val id = nextId.getAndIncrement()
        objects[id] = node
        if (docId > 0) {
            docChildren.computeIfAbsent(docId) { mutableListOf() }.add(id)
        }
        return id
    }

    fun handle(payload: JSONObject): Any? {
        val fn = payload.optString("function", "")
        return when (fn) {
            "parse" -> {
                val html = payload.optString("data", "")
                val doc = Jsoup.parse(html)
                val id = nextId.getAndIncrement()
                objects[id] = doc
                docChildren[id] = mutableListOf(id)
                id
            }

            "dispose" -> {
                val docId = payload.optInt("key", -1)
                val ids = docChildren.remove(docId)
                ids?.forEach { objects.remove(it) }
                objects.remove(docId)
                null
            }

            "querySelector" -> {
                val id = payload.optInt("key", -1)
                val docId = payload.optInt("docKey", id)
                val selector = payload.optString("data", "")
                val el = (objects[id] as? JsoupElement)?.let {
                    runCatching { it.selectFirst(selector) }.getOrNull()
                }
                el?.let { register(docId, it) }
            }

            "querySelectorAll" -> {
                val id = payload.optInt("key", -1)
                val docId = payload.optInt("docKey", id)
                val selector = payload.optString("data", "")
                val els = (objects[id] as? JsoupElement)?.let {
                    runCatching { it.select(selector) }.getOrNull()
                }
                JSONArray().apply {
                    els?.forEach { put(register(docId, it)) }
                }
            }

            "getElementById" -> {
                val id = payload.optInt("key", -1)
                val docId = payload.optInt("docKey", id)
                val targetId = payload.optString("data", "")
                val el = (objects[id] as? JsoupElement)?.getElementById(targetId)
                el?.let { register(docId, it) }
            }

            "getText" -> {
                val node = objects[payload.optInt("key", -1)]
                when (node) {
                    is JsoupElement -> node.text()
                    is JsoupTextNode -> node.text()
                    is JsoupNode -> node.outerHtml()
                    else -> ""
                }
            }

            "getAttributes" -> {
                val el = objects[payload.optInt("key", -1)] as? JsoupElement
                JSONObject().apply {
                    el?.attributes()?.forEach { attr -> put(attr.key, attr.value) }
                }
            }

            "getChildren" -> {
                val id = payload.optInt("key", -1)
                val docId = payload.optInt("docKey", id)
                val el = objects[id] as? JsoupElement
                JSONArray().apply {
                    el?.children()?.forEach { put(register(docId, it)) }
                }
            }

            "getNodes" -> {
                val id = payload.optInt("key", -1)
                val docId = payload.optInt("docKey", id)
                val el = objects[id] as? JsoupElement
                JSONArray().apply {
                    el?.childNodes()?.forEach { put(register(docId, it)) }
                }
            }

            "getParent" -> {
                val id = payload.optInt("key", -1)
                val docId = payload.optInt("docKey", id)
                val parent = (objects[id] as? JsoupNode)?.parent() as? JsoupElement
                parent?.let { register(docId, it) }
            }

            "getInnerHtml" -> {
                (objects[payload.optInt("key", -1)] as? JsoupElement)?.html() ?: ""
            }

            "getClassNames" -> {
                val el = objects[payload.optInt("key", -1)] as? JsoupElement
                JSONArray().apply {
                    el?.classNames()?.forEach { put(it) }
                }
            }

            "getId" -> {
                (objects[payload.optInt("key", -1)] as? JsoupElement)?.id()?.takeIf { it.isNotEmpty() }
            }

            "getLocalName" -> {
                (objects[payload.optInt("key", -1)] as? JsoupElement)?.tagName() ?: ""
            }

            "getPreviousSibling" -> {
                val id = payload.optInt("key", -1)
                val docId = payload.optInt("docKey", id)
                val prev = (objects[id] as? JsoupElement)?.previousElementSibling()
                prev?.let { register(docId, it) }
            }

            "getNextSibling" -> {
                val id = payload.optInt("key", -1)
                val docId = payload.optInt("docKey", id)
                val next = (objects[id] as? JsoupElement)?.nextElementSibling()
                next?.let { register(docId, it) }
            }

            "getNodeType" -> {
                when (objects[payload.optInt("key", -1)]) {
                    is JsoupDocument -> "document"
                    is JsoupElement -> "element"
                    is JsoupTextNode -> "text"
                    is JsoupComment -> "comment"
                    else -> "unknown"
                }
            }

            "nodeToElement" -> {
                val id = payload.optInt("key", -1)
                if (objects[id] is JsoupElement) id else null
            }

            else -> null
        }
    }

    fun clear() {
        objects.clear()
        docChildren.clear()
    }
}

internal data class VeneraCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAtMillis: Long? = null,
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
    val hostOnly: Boolean = false,
)

internal data class VeneraCookieImportResult(
    val imported: Int,
    val skipped: Int,
    val expired: Int,
)

internal class VeneraCookieStore(private val storageFile: File?) {
    private val lock = Any()
    private val cookies = mutableListOf<VeneraCookie>()

    init {
        loadFromDisk()
    }

    private fun normalizeDomain(raw: String): String {
        val trimmed = raw.trim().lowercase(Locale.US)
        val host = if (trimmed.contains("://")) {
            runCatching { URI(trimmed).host.orEmpty() }.getOrDefault(trimmed)
        } else {
            trimmed.substringBefore('/').substringBefore(':')
        }
        return host.removePrefix(".")
    }

    private fun domainMatches(cookieDomain: String, requestHost: String): Boolean {
        val c = normalizeDomain(cookieDomain)
        val r = normalizeDomain(requestHost)
        if (c.isEmpty() || r.isEmpty()) return false
        return r == c || r.endsWith(".$c")
    }

    private fun normalizePath(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return when {
            trimmed.isEmpty() -> "/"
            trimmed.startsWith("/") -> trimmed
            else -> "/$trimmed"
        }
    }

    private fun requestPath(url: String): String =
        runCatching { URI(url).path?.ifBlank { "/" } ?: "/" }.getOrDefault("/")

    private fun isSecureUrl(url: String): Boolean =
        runCatching { URI(url).scheme.equals("https", ignoreCase = true) }.getOrDefault(false)

    private fun pathMatches(cookiePath: String, requestPath: String): Boolean {
        val normalizedCookiePath = normalizePath(cookiePath)
        val normalizedRequestPath = requestPath.ifBlank { "/" }
        if (normalizedCookiePath == normalizedRequestPath) return true
        if (normalizedCookiePath == "/") return true
        if (normalizedCookiePath.endsWith("/")) return normalizedRequestPath.startsWith(normalizedCookiePath)
        return normalizedRequestPath.startsWith(normalizedCookiePath) &&
            normalizedRequestPath.getOrNull(normalizedCookiePath.length) == '/'
    }

    private fun cookieMatches(cookie: VeneraCookie, url: String, nowMillis: Long): Boolean {
        val host = normalizeDomain(url)
        val cookieDomain = normalizeDomain(cookie.domain)
        if (host.isEmpty() || cookieDomain.isEmpty()) return false
        val domainOk = if (cookie.hostOnly) {
            host == cookieDomain
        } else {
            domainMatches(cookieDomain, host)
        }
        if (!domainOk) return false
        if (cookie.secure && !isSecureUrl(url)) return false
        if (cookie.expiresAtMillis != null && cookie.expiresAtMillis <= nowMillis) return false
        return pathMatches(cookie.path, requestPath(url))
    }

    private fun cookieKey(cookie: VeneraCookie): String =
        "${cookie.name}\u0000${normalizeDomain(cookie.domain)}\u0000${normalizePath(cookie.path)}"

    private fun resolveCookie(url: String, cookie: VeneraCookie): VeneraCookie {
        val rawDomain = cookie.domain.trim()
        val resolvedDomain = normalizeDomain(rawDomain.ifBlank { url })
        val resolvedHostOnly = when {
            rawDomain.isBlank() -> true
            else -> cookie.hostOnly
        }
        return cookie.copy(
            domain = resolvedDomain,
            path = normalizePath(cookie.path),
            hostOnly = resolvedHostOnly,
        )
    }

    private fun compareSpecificity(left: VeneraCookie, right: VeneraCookie): Int =
        compareValuesBy(
            left,
            right,
            { if (it.hostOnly) 1 else 0 },
            { normalizeDomain(it.domain).length },
            { normalizePath(it.path).length },
        )

    fun setCookies(url: String, incoming: List<VeneraCookie>) {
        synchronized(lock) {
            for (c in incoming) {
                val resolved = resolveCookie(url, c)
                if (resolved.domain.isEmpty() || resolved.name.isBlank()) continue
                val key = cookieKey(resolved)
                cookies.removeAll { cookieKey(it) == key }
                if (resolved.expiresAtMillis != null && resolved.expiresAtMillis <= System.currentTimeMillis()) {
                    continue
                }
                cookies.add(resolved)
            }
            saveToDiskLocked()
        }
    }

    /**
     * Merges cookies from a Venera backup without exposing their values to logs.
     * Existing entries are preserved by default, keyed by name + domain + path.
     */
    fun importCookies(
        incoming: List<VeneraCookie>,
        overwriteExisting: Boolean = false,
    ): VeneraCookieImportResult {
        synchronized(lock) {
            val nowMillis = System.currentTimeMillis()
            var imported = 0
            var skipped = 0
            var expired = 0
            for (raw in incoming) {
                val resolved = resolveCookie("https://${raw.domain}", raw)
                if (resolved.name.isBlank() || resolved.domain.isEmpty()) {
                    skipped++
                    continue
                }
                val key = cookieKey(resolved)
                val existingIndex = cookies.indexOfFirst { cookieKey(it) == key }
                if (resolved.expiresAtMillis != null && resolved.expiresAtMillis <= nowMillis) {
                    if (existingIndex >= 0 && overwriteExisting) cookies.removeAt(existingIndex)
                    expired++
                    continue
                }
                if (existingIndex >= 0 && !overwriteExisting) {
                    skipped++
                    continue
                }
                if (existingIndex >= 0) cookies.removeAt(existingIndex)
                cookies.add(resolved)
                imported++
            }
            saveToDiskLocked()
            return VeneraCookieImportResult(imported, skipped, expired)
        }
    }

    fun setCookieHeaderString(url: String, cookieHeader: String) {
        val domain = normalizeDomain(url)
        if (domain.isEmpty()) return
        val parsed = cookieHeader.split(";").mapNotNull { part ->
            val idx = part.indexOf('=')
            if (idx <= 0) return@mapNotNull null
            val name = part.substring(0, idx).trim()
            val value = part.substring(idx + 1).trim()
            if (name.isEmpty()) {
                null
            } else {
                VeneraCookie(
                    name = name,
                    value = value,
                    domain = domain,
                    path = "/",
                    hostOnly = true,
                )
            }
        }
        if (parsed.isNotEmpty()) setCookies(url, parsed)
    }

    fun getCookies(url: String): List<VeneraCookie> {
        synchronized(lock) {
            val nowMillis = System.currentTimeMillis()
            val expiredKeys = cookies
                .filter { it.expiresAtMillis != null && it.expiresAtMillis <= nowMillis }
                .mapTo(HashSet()) { cookieKey(it) }
            if (expiredKeys.isNotEmpty()) {
                cookies.removeAll { cookieKey(it) in expiredKeys }
                saveToDiskLocked()
            }
            return cookies
                .filter { cookieMatches(it, url, nowMillis) }
                .sortedWith(
                    compareByDescending<VeneraCookie> { normalizePath(it.path).length }
                        .thenByDescending { normalizeDomain(it.domain).length }
                        .thenByDescending { it.hostOnly },
                )
        }
    }

    fun buildCookieHeader(url: String): String? {
        val matched = getCookies(url)
        if (matched.isEmpty()) return null
        val chosen = linkedMapOf<String, VeneraCookie>()
        for (cookie in matched) {
            val previous = chosen[cookie.name]
            if (previous == null || compareSpecificity(cookie, previous) > 0) {
                chosen[cookie.name] = cookie
            }
        }
        return chosen.values.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun deleteCookies(url: String) {
        val host = normalizeDomain(url)
        synchronized(lock) {
            cookies.removeAll { domainMatches(it.domain, host) }
            saveToDiskLocked()
        }
    }

    private fun parseSetCookie(url: String, raw: String): VeneraCookie? {
        val segments = raw.split(";")
        val pair = segments.firstOrNull()?.trim().orEmpty()
        val eq = pair.indexOf('=')
        if (eq <= 0) return null
        val name = pair.substring(0, eq).trim()
        val value = pair.substring(eq + 1).trim()
        if (name.isEmpty()) return null

        var domain = ""
        var path = "/"
        var expiresAtMillis: Long? = null
        var secure = false
        var httpOnly = false
        var hasDomainAttribute = false
        for (segment in segments.drop(1)) {
            val attribute = segment.trim()
            val separator = attribute.indexOf('=')
            val key = if (separator >= 0) attribute.substring(0, separator).trim() else attribute
            val attributeValue = if (separator >= 0) attribute.substring(separator + 1).trim() else ""
            when {
                key.equals("Domain", ignoreCase = true) -> {
                    domain = attributeValue
                    hasDomainAttribute = true
                }
                key.equals("Path", ignoreCase = true) -> path = attributeValue
                key.equals("Max-Age", ignoreCase = true) -> {
                    val seconds = attributeValue.toLongOrNull()
                    if (seconds != null) {
                        val now = System.currentTimeMillis()
                        expiresAtMillis = if (seconds <= 0L) {
                            now
                        } else {
                            val delta = runCatching { Math.multiplyExact(seconds, 1000L) }.getOrDefault(Long.MAX_VALUE)
                            runCatching { Math.addExact(now, delta) }.getOrDefault(Long.MAX_VALUE)
                        }
                    }
                }
                key.equals("Expires", ignoreCase = true) && expiresAtMillis == null -> {
                    expiresAtMillis = runCatching {
                        ZonedDateTime.parse(attributeValue, DateTimeFormatter.RFC_1123_DATE_TIME)
                            .toInstant()
                            .toEpochMilli()
                    }.getOrNull() ?: runCatching {
                        ZonedDateTime.parse(attributeValue, NETSCAPE_COOKIE_DATE_FORMATTER)
                            .toInstant()
                            .toEpochMilli()
                    }.getOrNull()
                }
                key.equals("Secure", ignoreCase = true) -> secure = true
                key.equals("HttpOnly", ignoreCase = true) -> httpOnly = true
            }
        }
        return VeneraCookie(
            name = name,
            value = value,
            domain = domain.ifBlank { normalizeDomain(url) },
            path = normalizePath(path),
            expiresAtMillis = expiresAtMillis,
            secure = secure,
            httpOnly = httpOnly,
            hostOnly = !hasDomainAttribute,
        )
    }

    fun ingestSetCookieHeaders(url: String, headers: Map<String, List<String>>) {
        val incoming = mutableListOf<VeneraCookie>()
        for ((k, values) in headers) {
            if (!k.equals("Set-Cookie", ignoreCase = true)) continue
            for (raw in values) {
                parseSetCookie(url, raw)?.let { incoming.add(it) }
            }
        }
        if (incoming.isNotEmpty()) setCookies(url, incoming)
    }

    fun exportCookiesJson(): JSONArray = synchronized(lock) {
        val arr = JSONArray()
        cookies.forEach { c ->
            arr.put(JSONObject().apply {
                put("name", c.name)
                put("value", c.value)
                put("domain", c.domain)
                put("path", normalizePath(c.path))
                put("expiresAtMillis", c.expiresAtMillis ?: JSONObject.NULL)
                put("secure", c.secure)
                put("httpOnly", c.httpOnly)
                put("hostOnly", c.hostOnly)
            })
        }
        arr
    }

    /**
     * Seeds stored domain cookies into Android's system [android.webkit.CookieManager] so that
     * opening an in-app WebView login page on a freshly synced device immediately reflects the
     * synced authenticated session without requiring a manual re-login.
     */
    fun seedToAndroidWebViewCookieManager() {
        if ("robolectric".equals(android.os.Build.FINGERPRINT, ignoreCase = true)) return
        val snapshot = synchronized(lock) {
            val nowMillis = System.currentTimeMillis()
            cookies.filter { it.expiresAtMillis == null || it.expiresAtMillis > nowMillis }
        }
        if (snapshot.isEmpty()) return
        runCatching {
            val cm = android.webkit.CookieManager.getInstance()
            cm.setAcceptCookie(true)
            for (c in snapshot) {
                val domain = normalizeDomain(c.domain)
                if (domain.isEmpty() || c.name.isBlank()) continue
                val path = normalizePath(c.path)
                val targetUrl = "https://$domain/"
                val header = buildString {
                    append(c.name).append('=').append(c.value)
                    append("; Path=").append(path)
                    if (!c.hostOnly) {
                        append("; Domain=").append(domain)
                    }
                    if (c.secure) {
                        append("; Secure")
                    }
                }
                runCatching { cm.setCookie(targetUrl, header) }
            }
            cm.flush()
        }
    }

    fun mergeCookiesJson(arr: JSONArray?, overwriteExisting: Boolean = true): Int {
        if (arr == null || arr.length() == 0) return 0
        var changed = 0
        synchronized(lock) {
            val existingByKey = LinkedHashMap<String, Int>(cookies.size)
            cookies.forEachIndexed { idx, c -> existingByKey[cookieKey(c)] = idx }
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                val value = o.optString("value", "")
                val rawDomain = o.optString("domain", "").trim()
                val domain = normalizeDomain(rawDomain)
                if (name.isEmpty() || domain.isEmpty()) continue
                val parsed = VeneraCookie(
                    name = name,
                    value = value,
                    domain = domain,
                    path = normalizePath(o.optString("path", "/")),
                    expiresAtMillis = if (o.isNull("expiresAtMillis") || !o.has("expiresAtMillis")) null else o.optLong("expiresAtMillis"),
                    secure = o.optBoolean("secure", false),
                    httpOnly = o.optBoolean("httpOnly", false),
                    hostOnly = o.optBoolean("hostOnly", !rawDomain.startsWith(".")),
                )
                val key = cookieKey(parsed)
                val existingIdx = existingByKey[key]
                if (existingIdx != null) {
                    if (overwriteExisting && cookies[existingIdx] != parsed) {
                        cookies[existingIdx] = parsed
                        changed++
                    }
                } else {
                    existingByKey[key] = cookies.size
                    cookies.add(parsed)
                    changed++
                }
            }
            if (changed > 0) {
                saveToDiskLocked()
            }
        }
        return changed
    }

    private fun loadFromDisk() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            synchronized(lock) {
                cookies.clear()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name", "")
                    val value = o.optString("value", "")
                    val domain = o.optString("domain", "")
                    if (name.isNotEmpty() && domain.isNotEmpty()) {
                        cookies.add(
                            VeneraCookie(
                                name = name,
                                value = value,
                                domain = normalizeDomain(domain),
                                path = normalizePath(o.optString("path", "/")),
                                expiresAtMillis = if (o.isNull("expiresAtMillis")) null else o.optLong("expiresAtMillis"),
                                secure = o.optBoolean("secure", false),
                                httpOnly = o.optBoolean("httpOnly", false),
                                hostOnly = o.optBoolean("hostOnly", false),
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun saveToDiskLocked() {
        val file = storageFile ?: return
        runCatching {
            file.parentFile?.mkdirs()
            val arr = JSONArray()
            cookies.forEach { c ->
                arr.put(JSONObject().apply {
                    put("name", c.name)
                    put("value", c.value)
                    put("domain", c.domain)
                    put("path", normalizePath(c.path))
                    put("expiresAtMillis", c.expiresAtMillis ?: JSONObject.NULL)
                    put("secure", c.secure)
                    put("httpOnly", c.httpOnly)
                    put("hostOnly", c.hostOnly)
                })
            }
            file.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    companion object {
        private val NETSCAPE_COOKIE_DATE_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("EEE, dd-MMM-yyyy HH:mm:ss zzz", Locale.US)
    }
}

internal data class VeneraHttpResponse(
    val status: Int,
    val headers: Map<String, String>,
    val bodyBytes: ByteArray,
    val finalUrl: String = "",
    val setCookies: List<String> = emptyList(),
)
