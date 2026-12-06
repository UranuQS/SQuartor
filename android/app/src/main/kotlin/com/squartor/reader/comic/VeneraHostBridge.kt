package com.squartor.reader.comic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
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
}

internal data class VeneraHttpResponse(
    val status: Int,
    val headers: Map<String, String>,
    val bodyBytes: ByteArray,
)

internal class VeneraHttpClient(
    private val cookieStore: VeneraCookieStore,
    private val customExecutor: ((method: String, url: String, headers: Map<String, String>, body: ByteArray?) -> VeneraHttpResponse)? = null,
) {
    fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 25_000,
    ): VeneraHttpResponse {
        customExecutor?.let { return it(method, url, headers, body) }
        val upper = method.uppercase(Locale.US).ifBlank { "GET" }
        var currentUrl = url
        var redirects = 0
        while (redirects < 6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = upper
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept-Encoding", "gzip, deflate")
                var hasUa = false
                var hasCookie = false
                for ((k, v) in headers) {
                    // Never advertise `br` or `zstd` from JS scripts (e.g. jm.js) because HttpURLConnection only
                    // decompresses gzip/deflate — letting Cloudflare return brotli/zstd corrupts JSON & image payloads!
                    if (k.equals("Accept-Encoding", ignoreCase = true)) continue
                    if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
                    if (k.equals("Cookie", ignoreCase = true)) hasCookie = true
                    setRequestProperty(k, v)
                }
                if (!hasUa) {
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36",
                    )
                }
                if (!hasCookie) {
                    cookieStore.buildCookieHeader(currentUrl)?.let { setRequestProperty("Cookie", it) }
                }
                if (body != null && upper !in setOf("GET", "HEAD")) {
                    doOutput = true
                    outputStream.use { it.write(body) }
                }
            }
            try {
                val status = conn.responseCode
                val rawHeaders = conn.headerFields.orEmpty()
                    .filterKeys { it != null }
                    .mapKeys { it.key!! }
                cookieStore.ingestSetCookieHeaders(currentUrl, rawHeaders)
                if (status in setOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location")
                    if (!location.isNullOrBlank()) {
                        currentUrl = URL(URL(currentUrl), location).toString()
                        redirects++
                        continue
                    }
                }
                val stream = if (status in 200..399) conn.inputStream else conn.errorStream
                val rawBytes = if (stream != null) {
                    val enc = conn.contentEncoding?.trim()?.lowercase(Locale.US).orEmpty()
                    val input = when (enc) {
                        "gzip" -> GZIPInputStream(stream)
                        "deflate" -> InflaterInputStream(stream)
                        else -> stream
                    }
                    input.use { it.readBytes() }
                } else {
                    ByteArray(0)
                }
                val flatHeaders = linkedMapOf<String, String>()
                for ((k, vList) in rawHeaders) {
                    flatHeaders[k.lowercase(Locale.US)] = vList.joinToString(", ")
                }
                return VeneraHttpResponse(
                    status = status,
                    headers = flatHeaders,
                    bodyBytes = rawBytes,
                )
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("Too many redirects for $url")
    }
}

internal class VeneraSourceStorage(private val rootDir: File) {
    private val dataDir = File(rootDir, "data").apply { mkdirs() }
    private val settingsDir = File(rootDir, "settings").apply { mkdirs() }
    private val lock = Any()

    private fun safeKey(key: String): String =
        key.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "default" }

    private fun readMapLocked(file: File): JSONObject {
        if (!file.exists()) return JSONObject()
        return runCatching { JSONObject(file.readText(Charsets.UTF_8)) }.getOrElse { JSONObject() }
    }

    fun loadData(sourceKey: String, dataKey: String): Any? = synchronized(lock) {
        val obj = readMapLocked(File(dataDir, "${safeKey(sourceKey)}.json"))
        if (!obj.has(dataKey) || obj.isNull(dataKey)) null else obj.get(dataKey)
    }

    fun saveData(sourceKey: String, dataKey: String, value: Any?) = synchronized(lock) {
        val file = File(dataDir, "${safeKey(sourceKey)}.json")
        val obj = readMapLocked(file)
        if (value == null) obj.remove(dataKey) else obj.put(dataKey, value)
        file.parentFile?.mkdirs()
        file.writeText(obj.toString(), Charsets.UTF_8)
    }

    /**
     * Merges a batch of persisted source data. Missing keys are added; existing keys are preserved
     * unless [overwriteExisting] is explicitly enabled.
     */
    fun mergeData(
        sourceKey: String,
        values: Map<String, Any?>,
        overwriteExisting: Boolean = false,
    ): Int = synchronized(lock) {
        val file = File(dataDir, "${safeKey(sourceKey)}.json")
        val obj = readMapLocked(file)
        var changed = 0
        for ((key, value) in values) {
            if (key.isBlank()) continue
            if (!overwriteExisting && obj.has(key)) continue
            if (value == null || value === JSONObject.NULL) {
                if (obj.has(key)) {
                    obj.remove(key)
                    changed++
                }
            } else {
                obj.put(key, value)
                changed++
            }
        }
        if (changed > 0) {
            file.parentFile?.mkdirs()
            file.writeText(obj.toString(), Charsets.UTF_8)
        }
        changed
    }

    fun deleteData(sourceKey: String, dataKey: String) = synchronized(lock) {
        val file = File(dataDir, "${safeKey(sourceKey)}.json")
        if (!file.exists()) return@synchronized
        val obj = readMapLocked(file)
        obj.remove(dataKey)
        file.writeText(obj.toString(), Charsets.UTF_8)
    }

    fun loadSetting(sourceKey: String, settingKey: String, defaultValue: Any? = null): Any? = synchronized(lock) {
        val obj = readMapLocked(File(settingsDir, "${safeKey(sourceKey)}.json"))
        if (!obj.has(settingKey) || obj.isNull(settingKey)) defaultValue else obj.get(settingKey)
    }

    fun loadAllSettings(sourceKey: String): Map<String, Any?> = synchronized(lock) {
        val obj = readMapLocked(File(settingsDir, "${safeKey(sourceKey)}.json"))
        val out = linkedMapOf<String, Any?>()
        val it = obj.keys()
        while (it.hasNext()) {
            val k = it.next()
            out[k] = if (obj.isNull(k)) null else obj.get(k)
        }
        out
    }

    fun saveSetting(sourceKey: String, settingKey: String, value: Any?) = synchronized(lock) {
        val file = File(settingsDir, "${safeKey(sourceKey)}.json")
        val obj = readMapLocked(file)
        if (value == null) obj.remove(settingKey) else obj.put(settingKey, value)
        file.parentFile?.mkdirs()
        file.writeText(obj.toString(), Charsets.UTF_8)
    }

    fun mergeSettings(
        sourceKey: String,
        values: Map<String, Any?>,
        overwriteExisting: Boolean = false,
    ): Int = synchronized(lock) {
        val file = File(settingsDir, "${safeKey(sourceKey)}.json")
        val obj = readMapLocked(file)
        var changed = 0
        for ((key, value) in values) {
            if (key.isBlank()) continue
            if (!overwriteExisting && obj.has(key)) continue
            if (value == null || value === JSONObject.NULL) {
                if (obj.has(key)) {
                    obj.remove(key)
                    changed++
                }
            } else {
                obj.put(key, value)
                changed++
            }
        }
        if (changed > 0) {
            file.parentFile?.mkdirs()
            file.writeText(obj.toString(), Charsets.UTF_8)
        }
        changed
    }

    fun isLogged(sourceKey: String): Boolean = (loadData(sourceKey, "__sq_logged_in") as? Boolean) == true

    fun setLogged(sourceKey: String, logged: Boolean, username: String = "") {
        saveData(sourceKey, "__sq_logged_in", logged)
        saveData(sourceKey, "__sq_logged_user", if (logged) username else "")
    }

    fun loggedUsername(sourceKey: String): String =
        (loadData(sourceKey, "__sq_logged_user") as? String).orEmpty()

    fun deleteAllForSource(sourceKey: String) = synchronized(lock) {
        File(dataDir, "${safeKey(sourceKey)}.json").delete()
        File(settingsDir, "${safeKey(sourceKey)}.json").delete()
    }
}

/**
 * Android Bitmap/Canvas host backing Venera's `Image` API inside `ImageLoadingConfig.modifyImage`.
 * Safely cleans up all intermediate bitmaps once the transformation finishes.
 */
internal class VeneraBitmapImageStore {
    private val nextKey = AtomicInteger(1)
    private val bitmaps = ConcurrentHashMap<Int, Bitmap>()

    fun register(bitmap: Bitmap): Int {
        val k = nextKey.getAndIncrement()
        bitmaps[k] = bitmap
        return k
    }

    fun get(key: Int): Bitmap? = bitmaps[key]

    fun handle(payload: JSONObject): Any? {
        val fn = payload.optString("function", "")
        return when (fn) {
            "getWidth" -> bitmaps[payload.optInt("key", -1)]?.width ?: 0
            "getHeight" -> bitmaps[payload.optInt("key", -1)]?.height ?: 0
            "emptyImage" -> {
                val w = payload.optInt("width", 1).coerceAtLeast(1)
                val h = payload.optInt("height", 1).coerceAtLeast(1)
                register(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
            }

            "copyRange" -> {
                val src = bitmaps[payload.optInt("key", -1)] ?: return null
                val x = payload.optInt("x", 0).coerceIn(0, (src.width - 1).coerceAtLeast(0))
                val y = payload.optInt("y", 0).coerceIn(0, (src.height - 1).coerceAtLeast(0))
                val w = payload.optInt("width", 1).coerceIn(1, (src.width - x).coerceAtLeast(1))
                val h = payload.optInt("height", 1).coerceIn(1, (src.height - y).coerceAtLeast(1))
                register(Bitmap.createBitmap(src, x, y, w, h))
            }

            "copyAndRotate90" -> {
                val src = bitmaps[payload.optInt("key", -1)] ?: return null
                val m = Matrix().apply { postRotate(90f) }
                register(Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true))
            }

            "fillImageAt" -> {
                val dst = bitmaps[payload.optInt("key", -1)] ?: return null
                val src = bitmaps[payload.optInt("image", -1)] ?: return null
                val x = payload.optInt("x", 0).toFloat()
                val y = payload.optInt("y", 0).toFloat()
                Canvas(dst).drawBitmap(src, x, y, null)
                null
            }

            "fillImageRangeAt" -> {
                val dst = bitmaps[payload.optInt("key", -1)] ?: return null
                val src = bitmaps[payload.optInt("image", -1)] ?: return null
                val dx = payload.optInt("x", 0)
                val dy = payload.optInt("y", 0)
                val sx = payload.optInt("srcX", 0)
                val sy = payload.optInt("srcY", 0)
                val w = payload.optInt("width", 0).coerceAtLeast(0)
                val h = payload.optInt("height", 0).coerceAtLeast(0)
                if (w > 0 && h > 0) {
                    Canvas(dst).drawBitmap(
                        src,
                        Rect(sx, sy, sx + w, sy + h),
                        Rect(dx, dy, dx + w, dy + h),
                        null,
                    )
                }
                null
            }

            else -> null
        }
    }

    fun releaseExcept(keepKey: Int?): Bitmap? {
        val kept = keepKey?.let { bitmaps.remove(it) }
        bitmaps.values.forEach { bmp ->
            if (bmp !== kept && !bmp.isRecycled) {
                runCatching { bmp.recycle() }
            }
        }
        bitmaps.clear()
        return kept
    }

    fun encodeJpegOrPng(bitmap: Bitmap): ByteArray {
        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 92, baos)
        return baos.toByteArray()
    }
}

internal fun createVeneraUuid(): String = UUID.randomUUID().toString()
