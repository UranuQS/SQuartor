package com.squartor.reader.comic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Rect
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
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
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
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

internal class VeneraHttpClient(
    private val cookieStore: VeneraCookieStore,
    private val customExecutor: ((method: String, url: String, headers: Map<String, String>, body: ByteArray?) -> VeneraHttpResponse)? = null,
    http1HostsCacheFile: File? = null,
    private val webViewSessionFallback: ((method: String, url: String, headers: Map<String, String>, body: ByteArray?, timeoutMs: Int) -> VeneraHttpResponse?)? = null,
    private val hasWebViewSessionCookies: ((url: String) -> Boolean)? = null,
) {
    init {
        if (http1HostsCacheFile != null) {
            attachHttp1HostsCacheFile(http1HostsCacheFile)
        }
    }

    private data class CachedDnsEntry(
        val addresses: List<InetAddress>,
        val expiresAtMs: Long,
    )

    companion object {
        private const val DNS_CACHE_TTL_MS = 60_000L
        private const val DEFAULT_CONNECT_TIMEOUT_MS = 15_000
        private const val DEFAULT_READ_TIMEOUT_MS = 25_000
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"

        private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()
        private val http1PreferredHostsUntilMs = ConcurrentHashMap<String, Long>()
        private const val HTTP1_FALLBACK_TTL_MS = 24L * 60L * 60_000L
        private val webViewSessionHostsUntilMs = ConcurrentHashMap<String, Long>()
        private const val WEBVIEW_SESSION_TTL_MS = 30L * 60_000L
        private val http1CacheLock = Any()
        @Volatile
        private var persistedHttp1HostsFile: File? = null

        internal fun isHostUsingWebViewSession(hostname: String, nowMs: Long = System.currentTimeMillis()): Boolean {
            val key = hostname.trim().lowercase(Locale.US)
            if (key.isEmpty()) return false
            val until = webViewSessionHostsUntilMs[key] ?: return false
            if (until <= nowMs) {
                webViewSessionHostsUntilMs.remove(key, until)
                return false
            }
            return true
        }

        internal fun markHostUsingWebViewSession(hostname: String, nowMs: Long = System.currentTimeMillis()) {
            val key = hostname.trim().lowercase(Locale.US)
            if (key.isEmpty()) return
            if (webViewSessionHostsUntilMs.size > 64) webViewSessionHostsUntilMs.clear()
            webViewSessionHostsUntilMs[key] = nowMs + WEBVIEW_SESSION_TTL_MS
        }

        internal fun clearWebViewSessionHost(hostname: String) {
            val key = hostname.trim().lowercase(Locale.US)
            if (key.isNotEmpty()) webViewSessionHostsUntilMs.remove(key)
        }

        internal fun attachHttp1HostsCacheFile(file: File) {
            synchronized(http1CacheLock) {
                if (persistedHttp1HostsFile == file) return
                persistedHttp1HostsFile = file
                if (!file.exists()) return
                runCatching {
                    val now = System.currentTimeMillis()
                    val obj = JSONObject(file.readText(Charsets.UTF_8))
                    val ks = obj.keys()
                    while (ks.hasNext()) {
                        val host = ks.next().trim().lowercase(Locale.US)
                        val until = obj.optLong(host, 0L)
                        if (host.isNotEmpty() && until > now) {
                            http1PreferredHostsUntilMs[host] = until
                        }
                    }
                }
            }
        }

        private fun persistHttp1HostsLocked(nowMs: Long) {
            val file = persistedHttp1HostsFile ?: return
            runCatching {
                val obj = JSONObject()
                http1PreferredHostsUntilMs.entries
                    .filter { it.value > nowMs }
                    .forEach { (k, v) -> obj.put(k, v) }
                file.parentFile?.mkdirs()
                file.writeText(obj.toString(), Charsets.UTF_8)
            }
        }

        internal fun evictDnsHost(hostname: String) {
            val key = hostname.trim().lowercase(Locale.US)
            if (key.isNotEmpty()) dnsCache.remove(key)
        }

        internal fun isHostPreferringHttp1(hostname: String, nowMs: Long = System.currentTimeMillis()): Boolean {
            val key = hostname.trim().lowercase(Locale.US)
            if (key.isEmpty()) return false
            val until = http1PreferredHostsUntilMs[key] ?: return false
            if (until <= nowMs) {
                http1PreferredHostsUntilMs.remove(key, until)
                return false
            }
            return true
        }

        internal fun markHostPreferHttp1(hostname: String, nowMs: Long = System.currentTimeMillis()) {
            val key = hostname.trim().lowercase(Locale.US)
            if (key.isEmpty()) return
            if (http1PreferredHostsUntilMs.size > 128) http1PreferredHostsUntilMs.clear()
            http1PreferredHostsUntilMs[key] = nowMs + HTTP1_FALLBACK_TTL_MS
            synchronized(http1CacheLock) {
                persistHttp1HostsLocked(nowMs)
            }
        }

        internal fun isRetryableTransportAbort(t: Throwable): Boolean {
            if (t is java.net.SocketException ||
                t is java.io.EOFException ||
                t is java.net.ProtocolException ||
                t is javax.net.ssl.SSLException ||
                t.javaClass.simpleName.equals("StreamResetException", ignoreCase = true)
            ) {
                return true
            }
            val msg = t.message?.lowercase(Locale.US).orEmpty()
            return msg.contains("software caused connection abort") ||
                msg.contains("connection reset") ||
                msg.contains("broken pipe") ||
                msg.contains("unexpected end of stream") ||
                msg.contains("connection closed")
        }

        private val cachedDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                val key = hostname.lowercase(Locale.US)
                val now = System.currentTimeMillis()
                dnsCache[key]?.let { entry ->
                    if (entry.expiresAtMs > now && entry.addresses.isNotEmpty()) {
                        return entry.addresses
                    }
                }
                val resolved = Dns.SYSTEM.lookup(hostname)
                if (resolved.isNotEmpty()) {
                    if (dnsCache.size > 256) dnsCache.clear()
                    dnsCache[key] = CachedDnsEntry(resolved, now + DNS_CACHE_TTL_MS)
                }
                return resolved
            }
        }

        /**
         * Shared OkHttp 4 engine backed by HTTP/2 ALPN multiplexing, 45s keep-alive ConnectionPool
         * (shorter than mobile NAT/proxy idle timeouts to avoid ECONNABORTED on stale sockets),
         * 64/16 per-host concurrency Dispatcher, and 60s in-memory DNS cache.
         */
        internal val sharedOkHttpClient: OkHttpClient by lazy {
            val dispatcher = Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 16
            }
            OkHttpClient.Builder()
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .connectionPool(ConnectionPool(24, 45, TimeUnit.SECONDS))
                .dispatcher(dispatcher)
                .dns(cachedDns)
                .connectTimeout(DEFAULT_CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(DEFAULT_READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                .writeTimeout(DEFAULT_READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(true)
                .build()
        }

        /**
         * Dedicated HTTP/1.1 fallback client used for a single fresh-socket retry when an HTTP/2
         * ALPN stream or pooled keep-alive socket is abruptly aborted (`Software caused connection
         * abort` / `Connection reset` / `EOFException` / `StreamResetException`).
         */
        private val sharedHttp1FallbackClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .protocols(listOf(Protocol.HTTP_1_1))
                // Short 5s idle TTL avoids reusing half-open proxy/origin sockets after brief pauses
                // while keeping back-to-back chapter/image bursts hot (<200ms).
                .connectionPool(ConnectionPool(4, 5, TimeUnit.SECONDS))
                .dns(Dns.SYSTEM)
                .connectTimeout(DEFAULT_CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(DEFAULT_READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                .writeTimeout(DEFAULT_READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(true)
                .build()
        }

        private val EMBEDDED_URL_REGEX = Regex("""https?://[a-zA-Z0-9._-]+(?::\d+)?(?:/[^\s"'<>]*)?""", RegexOption.IGNORE_CASE)
        private val BARE_HOST_REGEX = Regex("""\b([a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(?:\.[a-zA-Z0-9](?:[a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?)+)\b""")

        /**
         * Generically extracts a probeable `https://` origin URL from an arbitrary option value,
         * label, or domain string (e.g. `https://api.example.com/v1` or `cdn.example.net`).
         */
        internal fun extractProbeUrl(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            EMBEDDED_URL_REGEX.find(trimmed)?.value?.let { found ->
                val uri = runCatching { URI(found) }.getOrNull()
                val host = uri?.host?.takeIf { it.contains('.') }
                if (host != null) {
                    val scheme = uri.scheme?.lowercase(Locale.US)?.takeIf { it == "http" || it == "https" } ?: "https"
                    val portPart = if (uri.port > 0) ":${uri.port}" else ""
                    return "$scheme://$host$portPart/"
                }
            }
            BARE_HOST_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { host ->
                val lower = host.lowercase(Locale.US)
                if (!lower.endsWith(".js") && !lower.endsWith(".json") && !lower.endsWith(".png") && !lower.endsWith(".jpg")) {
                    return "https://$lower/"
                }
            }
            return null
        }
    }

    private fun clientForTimeouts(connectTimeoutMs: Int, readTimeoutMs: Int): OkHttpClient {
        if (connectTimeoutMs == DEFAULT_CONNECT_TIMEOUT_MS && readTimeoutMs == DEFAULT_READ_TIMEOUT_MS) {
            return sharedOkHttpClient
        }
        return sharedOkHttpClient.newBuilder()
            .connectTimeout(connectTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .writeTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .build()
    }

    private fun http1FallbackClientForTimeouts(connectTimeoutMs: Int, readTimeoutMs: Int): OkHttpClient {
        if (connectTimeoutMs == DEFAULT_CONNECT_TIMEOUT_MS && readTimeoutMs == DEFAULT_READ_TIMEOUT_MS) {
            return sharedHttp1FallbackClient
        }
        return sharedHttp1FallbackClient.newBuilder()
            .connectTimeout(connectTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .writeTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .build()
    }

    fun execute(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS,
    ): VeneraHttpResponse {
        customExecutor?.let { exec ->
            val resp = exec(method, url, headers, body)
            val resolvedFinalUrl = resp.finalUrl.ifBlank { url }
            val rawSetCookies = if (resp.setCookies.isNotEmpty()) {
                resp.setCookies
            } else {
                resp.headers.entries
                    .filter { it.key.equals("set-cookie", ignoreCase = true) }
                    .map { it.value }
            }
            if (rawSetCookies.isNotEmpty()) {
                cookieStore.ingestSetCookieHeaders(resolvedFinalUrl, mapOf("Set-Cookie" to rawSetCookies))
            }
            return if (resp.finalUrl.isBlank()) resp.copy(finalUrl = resolvedFinalUrl) else resp
        }
        val upper = method.uppercase(Locale.US).ifBlank { "GET" }
        var currentMethod = upper
        var currentBody = body
        var currentUrl = url
        var redirects = 0
        while (redirects < 6) {
            val headersBuilder = Headers.Builder()
            var hasUa = false
            var hasAccept = false
            var hasAcceptLang = false
            var hasUpgradeInsecure = false
            var hasSecFetchDest = false
            var hasSecFetchMode = false
            var hasSecFetchSite = false
            var hasSecFetchUser = false
            var acceptHeaderValue = ""
            var uaHeaderValue = ""
            var explicitCookie = ""
            var explicitContentType: String? = null
            for ((rawK, rawV) in headers) {
                val k = rawK.trim()
                if (k.isEmpty()) continue
                val v = rawV.replace("\r", "").replace("\n", "")
                // Let OkHttp's BridgeInterceptor negotiate & transparently gunzip responses so scripts
                // advertising `br`/`zstd` never receive raw brotli/zstd bytes.
                if (k.equals("Accept-Encoding", ignoreCase = true)) continue
                if (k.equals("Content-Length", ignoreCase = true)) continue
                if (k.equals("Content-Type", ignoreCase = true)) {
                    if (currentBody != null) explicitContentType = v
                    continue
                }
                if (k.equals("User-Agent", ignoreCase = true)) {
                    hasUa = true
                    uaHeaderValue = v
                }
                if (k.equals("Accept", ignoreCase = true)) {
                    hasAccept = true
                    acceptHeaderValue = v
                }
                if (k.equals("Accept-Language", ignoreCase = true)) hasAcceptLang = true
                if (k.equals("Upgrade-Insecure-Requests", ignoreCase = true)) hasUpgradeInsecure = true
                if (k.equals("Sec-Fetch-Dest", ignoreCase = true)) hasSecFetchDest = true
                if (k.equals("Sec-Fetch-Mode", ignoreCase = true)) hasSecFetchMode = true
                if (k.equals("Sec-Fetch-Site", ignoreCase = true)) hasSecFetchSite = true
                if (k.equals("Sec-Fetch-User", ignoreCase = true)) hasSecFetchUser = true
                if (k.equals("Cookie", ignoreCase = true)) {
                    explicitCookie = v
                    continue
                }
                runCatching { headersBuilder.addUnsafeNonAscii(k, v) }
            }
            if (!hasUa) {
                headersBuilder.add("User-Agent", DEFAULT_USER_AGENT)
                uaHeaderValue = DEFAULT_USER_AGENT
            }
            if (!hasAccept) {
                val defaultAccept = "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
                headersBuilder.add("Accept", defaultAccept)
                acceptHeaderValue = defaultAccept
            }
            if (!hasAcceptLang) {
                headersBuilder.add("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            }
            val storeCookie = cookieStore.buildCookieHeader(currentUrl).orEmpty()
            val mergedCookie = when {
                explicitCookie.isBlank() -> storeCookie
                storeCookie.isBlank() -> explicitCookie
                // Explicit / freshly-synced Cookie header MUST override any older store entry
                // (e.g. a newly synced `cf_clearance` replacing an expired cookie on the same host).
                else -> com.squartor.reader.novel.LegadoSilentWebAuthRefresher.mergeCookieHeaders(storeCookie, explicitCookie)
            }
            if (mergedCookie.isNotBlank()) {
                runCatching { headersBuilder.addUnsafeNonAscii("Cookie", mergedCookie) }
                val isHtmlNavGet = currentMethod == "GET" &&
                    uaHeaderValue.contains("Mozilla/", ignoreCase = true) &&
                    !acceptHeaderValue.contains("application/json", ignoreCase = true) &&
                    !acceptHeaderValue.startsWith("image/", ignoreCase = true)
                if (isHtmlNavGet) {
                    if (!hasUpgradeInsecure) headersBuilder.add("Upgrade-Insecure-Requests", "1")
                    if (!hasSecFetchDest) headersBuilder.add("Sec-Fetch-Dest", "document")
                    if (!hasSecFetchMode) headersBuilder.add("Sec-Fetch-Mode", "navigate")
                    if (!hasSecFetchSite) headersBuilder.add("Sec-Fetch-Site", "none")
                    if (!hasSecFetchUser) headersBuilder.add("Sec-Fetch-User", "?1")
                }
            }
            val requiresBody = currentMethod in setOf("POST", "PUT", "PATCH", "PROPPATCH", "REPORT")
            val requestBody = when {
                currentMethod == "GET" || currentMethod == "HEAD" -> null
                currentBody != null -> currentBody.toRequestBody(explicitContentType?.toMediaTypeOrNull())
                requiresBody -> ByteArray(0).toRequestBody(explicitContentType?.toMediaTypeOrNull())
                else -> null
            }
            val request = Request.Builder()
                .url(currentUrl)
                .headers(headersBuilder.build())
                .method(currentMethod, requestBody)
                .build()

            var redirectLocation: String? = null
            var redirectStatus = 0
            var completedResponse: VeneraHttpResponse? = null
            val targetHost = request.url.host
            val webSessionBridge = webViewSessionFallback
            if (webSessionBridge != null && request.url.isHttps && isHostUsingWebViewSession(targetHost)) {
                val wvResp = webSessionBridge(currentMethod, currentUrl, headers, currentBody, readTimeoutMs)
                if (wvResp != null && wvResp.status > 0) {
                    val wvPreview = runCatching {
                        String(wvResp.bodyBytes, 0, minOf(wvResp.bodyBytes.size, 2048), Charsets.UTF_8)
                    }.getOrDefault("")
                    val wvCloudflare = com.squartor.reader.novel.LegadoRuleEngine.isCloudflareChallengeResponse(
                        wvResp.status,
                        wvResp.headers,
                        wvPreview,
                    )
                    if (!wvCloudflare && wvResp.status != 403) {
                        markHostUsingWebViewSession(targetHost)
                        return if (wvResp.finalUrl.isBlank()) wvResp.copy(finalUrl = currentUrl) else wvResp
                    }
                    // User's WebView session expired or requires visible verification — evict and surface 403.
                    clearWebViewSessionHost(targetHost)
                    return if (wvResp.finalUrl.isBlank()) wvResp.copy(finalUrl = currentUrl) else wvResp
                }
            }
            val preferHttp1Initially = isHostPreferringHttp1(targetHost)
            // Keep a generous attempt-0 read timeout (up to 15s) so slow dynamic origins (e.g.
            // 9-12s cold PHP/search TTFB) complete on the first attempt instead of being killed
            // mid-query and restarted from scratch, while dead TCP/TLS sockets still fail fast.
            val attempt0ReadMs = if (currentMethod == "GET" || currentMethod == "HEAD") {
                minOf(readTimeoutMs, 15_000)
            } else {
                readTimeoutMs
            }
            val attempt0Client = if (preferHttp1Initially) {
                http1FallbackClientForTimeouts(connectTimeoutMs, attempt0ReadMs)
            } else {
                clientForTimeouts(connectTimeoutMs, attempt0ReadMs)
            }
            for (attempt in 0..1) {
                val activeClient = if (attempt == 0) {
                    attempt0Client
                } else {
                    http1FallbackClientForTimeouts(connectTimeoutMs, minOf(readTimeoutMs, 12_000))
                }
                val activeRequest = if (attempt == 0) {
                    request
                } else {
                    request.newBuilder()
                        .header("Connection", "close")
                        .build()
                }
                try {
                    activeClient.newCall(activeRequest).execute().use { response ->
                        val status = response.code
                        val rawHeaders = response.headers.toMultimap()
                        cookieStore.ingestSetCookieHeaders(currentUrl, rawHeaders)
                        if (status in setOf(301, 302, 303, 307, 308)) {
                            val location = response.header("Location")
                            if (!location.isNullOrBlank()) {
                                redirectLocation = location
                                redirectStatus = status
                                return@use
                            }
                        }
                        val bodyStream = response.body?.byteStream()
                        val rawBytes = if (bodyStream != null) {
                            val enc = response.header("Content-Encoding")?.trim()?.lowercase(Locale.US).orEmpty()
                            val input = when (enc) {
                                "gzip" -> GZIPInputStream(bodyStream)
                                "deflate" -> InflaterInputStream(bodyStream)
                                else -> bodyStream
                            }
                            input.use { it.readBytes() }
                        } else {
                            ByteArray(0)
                        }
                        val flatHeaders = linkedMapOf<String, String>()
                        val setCookieList = mutableListOf<String>()
                        for ((k, vList) in rawHeaders) {
                            flatHeaders[k.lowercase(Locale.US)] = vList.joinToString(", ")
                            if (k.equals("set-cookie", ignoreCase = true)) {
                                setCookieList.addAll(vList)
                            }
                        }
                        completedResponse = VeneraHttpResponse(
                            status = status,
                            headers = flatHeaders,
                            bodyBytes = rawBytes,
                            finalUrl = currentUrl,
                            setCookies = setCookieList,
                        )
                    }
                    break
                } catch (ioe: java.io.IOException) {
                    val isIdempotentReadTimeout = ioe is java.net.SocketTimeoutException &&
                        (currentMethod == "GET" || currentMethod == "HEAD")
                    if (attempt == 0 && (isRetryableTransportAbort(ioe) || isIdempotentReadTimeout)) {
                        evictDnsHost(targetHost)
                        sharedOkHttpClient.connectionPool.evictAll()
                        sharedHttp1FallbackClient.connectionPool.evictAll()
                        if (!preferHttp1Initially) {
                            markHostPreferHttp1(targetHost)
                        }
                        continue
                    }
                    throw ioe
                }
            }
            if (redirectLocation != null) {
                currentUrl = URL(URL(currentUrl), redirectLocation).toString()
                // RFC 9110: 303 always switches to GET; 301/302 switch POST to GET (browser standard).
                if (redirectStatus == 303 || (redirectStatus in setOf(301, 302) && currentMethod == "POST")) {
                    currentMethod = "GET"
                    currentBody = null
                }
                redirects++
                continue
            }
            val finalResp = completedResponse!!
            if (finalResp.status == 403 && webSessionBridge != null) {
                val preview = runCatching {
                    String(finalResp.bodyBytes, 0, minOf(finalResp.bodyBytes.size, 2048), Charsets.UTF_8)
                }.getOrDefault("")
                val isCfChallenge = com.squartor.reader.novel.LegadoRuleEngine.isCloudflareChallengeResponse(
                    finalResp.status,
                    finalResp.headers,
                    preview,
                )
                val hasUserWebCookies = mergedCookie.isNotBlank() ||
                    hasWebViewSessionCookies?.invoke(currentUrl) == true
                if (isCfChallenge && hasUserWebCookies) {
                    val wvResp = webSessionBridge(currentMethod, currentUrl, headers, currentBody, readTimeoutMs)
                    if (wvResp != null && wvResp.status > 0) {
                        val wvPreview = runCatching {
                            String(wvResp.bodyBytes, 0, minOf(wvResp.bodyBytes.size, 2048), Charsets.UTF_8)
                        }.getOrDefault("")
                        val wvStillCf = com.squartor.reader.novel.LegadoRuleEngine.isCloudflareChallengeResponse(
                            wvResp.status,
                            wvResp.headers,
                            wvPreview,
                        )
                        if (!wvStillCf && wvResp.status != 403) {
                            markHostUsingWebViewSession(targetHost)
                            return if (wvResp.finalUrl.isBlank()) wvResp.copy(finalUrl = currentUrl) else wvResp
                        }
                    }
                }
            }
            return finalResp
        }
        throw IllegalStateException("Too many redirects for $url")
    }

    /**
     * Generic low-overhead HTTP HEAD latency probe for source endpoint speed-testing.
     * Returns elapsed RTT in milliseconds for any reachable HTTP response (<500), or `null`
     * on timeout, DNS failure, or TLS/connect error. Contains zero hardcoded hosts.
     */
    fun probeEndpointLatencyMs(rawUrlOrHost: String, timeoutMs: Long = 4500L): Long? {
        val probeUrl = extractProbeUrl(rawUrlOrHost) ?: return null
        val custom = customExecutor
        val startNs = System.nanoTime()
        return runCatching {
            if (custom != null) {
                val resp = custom("HEAD", probeUrl, mapOf("User-Agent" to DEFAULT_USER_AGENT), null)
                if (resp.status in 100..499) {
                    ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                } else {
                    null
                }
            } else {
                val probeClient = sharedOkHttpClient.newBuilder()
                    .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .writeTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .callTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                    .followRedirects(false)
                    .followSslRedirects(false)
                    .build()
                val req = Request.Builder()
                    .url(probeUrl)
                    .header("User-Agent", DEFAULT_USER_AGENT)
                    .head()
                    .build()
                probeClient.newCall(req).execute().use { resp ->
                    if (resp.code in 100..499) {
                        ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    } else {
                        null
                    }
                }
            }
        }.getOrNull()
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

    fun loadAllDataJson(sourceKey: String): JSONObject = synchronized(lock) {
        val obj = readMapLocked(File(dataDir, "${safeKey(sourceKey)}.json"))
        JSONObject(obj.toString())
    }

    fun loadAllSettingsJson(sourceKey: String): JSONObject = synchronized(lock) {
        val obj = readMapLocked(File(settingsDir, "${safeKey(sourceKey)}.json"))
        JSONObject(obj.toString())
    }

    fun mergeDataJson(
        sourceKey: String,
        incoming: JSONObject?,
        overwriteExisting: Boolean = true,
    ): Int {
        if (incoming == null || incoming.length() == 0) return 0
        val map = linkedMapOf<String, Any?>()
        val it = incoming.keys()
        while (it.hasNext()) {
            val k = it.next()
            map[k] = if (incoming.isNull(k)) null else incoming.get(k)
        }
        return mergeData(sourceKey, map, overwriteExisting = overwriteExisting)
    }

    fun mergeSettingsJson(
        sourceKey: String,
        incoming: JSONObject?,
        overwriteExisting: Boolean = true,
    ): Int {
        if (incoming == null || incoming.length() == 0) return 0
        val map = linkedMapOf<String, Any?>()
        val it = incoming.keys()
        while (it.hasNext()) {
            val k = it.next()
            map[k] = if (incoming.isNull(k)) null else incoming.get(k)
        }
        return mergeSettings(sourceKey, map, overwriteExisting = overwriteExisting)
    }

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
