package com.squartor.reader.novel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Immutable
import com.squartor.reader.comic.VeneraCookieStore
import com.squartor.reader.comic.VeneraHttpClient
import com.squartor.reader.comic.VeneraHttpResponse
import com.squartor.reader.data.EpubBlock
import com.squartor.reader.data.TraditionalSimplifiedConverter
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.toHardwareBitmapOrSelf
import com.squartor.reader.ui.screens.OnlineComicCoverAccentCache
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class LegadoExploreKindsResult(
    val kinds: List<LegadoExploreKind>,
    val error: String? = null,
    val requiresLogin: Boolean = false,
)

/**
 * Central manager for Legado-compatible JSON online light novel book sources:
 * - Zero built-in sources & zero default third-party URLs (strictly user-supplied `.json` URLs/files/text)
 * - Explore feeds, multi-source search, book details + volume-aware TOC, multi-page chapter text & illustrations
 * - Disk-backed chapter cache, GPU-resident `Bitmap.Config.HARDWARE` cover LRU with bounded decode concurrency
 */
class LegadoSourceRepository internal constructor(
    private val sourcesRootDir: File,
    private val cacheRootDir: File,
    customHttpExecutor: ((method: String, url: String, headers: Map<String, String>, body: ByteArray?) -> VeneraHttpResponse)? = null,
    private val appContext: Context? = null,
) {
    private val sourcesFile = File(sourcesRootDir, "novel_sources.json")
    private val repoUrlsFile = File(sourcesRootDir, "novel_repo_urls.json")
    private val loginStateFile = File(sourcesRootDir, "novel_login_state.json")
    private val chaptersCacheDir = File(cacheRootDir, "chapters")
    private val coversCacheDir = File(cacheRootDir, "covers")
    private val illustrationsCacheDir = File(cacheRootDir, "illustrations")

    internal val cookieStore = VeneraCookieStore(File(sourcesRootDir, "novel_cookies.json"))
    internal val httpClient = VeneraHttpClient(
        cookieStore = cookieStore,
        customExecutor = customHttpExecutor,
        http1HostsCacheFile = if (customHttpExecutor == null) File(sourcesRootDir, "http1_preferred_hosts.json") else null,
        webViewSessionFallback = if (customHttpExecutor == null && appContext != null) {
            { m, u, hdrs, reqBody, timeoutMs ->
                if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                    null
                } else {
                    kotlinx.coroutines.runBlocking {
                        LegadoWebViewSessionFetcher.fetch(appContext, m, u, hdrs, reqBody, timeoutMs)
                    }
                }
            }
        } else {
            null
        },
        hasWebViewSessionCookies = if (customHttpExecutor == null && appContext != null) {
            { u -> LegadoWebViewSessionFetcher.hasExistingCookiesForUrl(u) }
        } else {
            null
        },
    )

    private val _sources = MutableStateFlow<List<LegadoBookSource>>(emptyList())
    val sources: StateFlow<List<LegadoBookSource>> = _sources.asStateFlow()

    private val _repoUrls = MutableStateFlow<List<String>>(emptyList())
    val repoUrls: StateFlow<List<String>> = _repoUrls.asStateFlow()

    /**
     * 线程安全的访问序有界 LRU 缓存，避免满额 `.clear()` 全清引起的重复网络请求抖动。
     */
    internal class BoundedLruCache<K, V>(private val maxEntries: Int) {
        private val lock = Any()
        private val map = object : LinkedHashMap<K, V>(maxEntries + 1, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxEntries
        }

        operator fun get(key: K): V? = synchronized(lock) { map[key] }

        operator fun set(key: K, value: V) {
            synchronized(lock) { map[key] = value }
        }

        fun removeIfKey(predicate: (K) -> Boolean) {
            synchronized(lock) {
                val it = map.keys.iterator()
                while (it.hasNext()) {
                    if (predicate(it.next())) it.remove()
                }
            }
        }

        fun clear() = synchronized(lock) { map.clear() }

        val size: Int get() = synchronized(lock) { map.size }
    }

    private val exploreKindsCache = ConcurrentHashMap<String, List<LegadoExploreKind>>()
    internal val exploreCache = BoundedLruCache<String, OnlineNovelSearchResult>(48)
    internal val detailsCache = BoundedLruCache<String, OnlineNovelDetails>(32)
    internal val chapterBlocksMemoryCache = BoundedLruCache<String, List<EpubBlock>>(40)
    private val diskCacheWritesSincePrune = AtomicInteger(0)
    private val sourceKvStores = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()
    private val sourceVariables = ConcurrentHashMap<String, String>()
    private val savedLoginHeaders = ConcurrentHashMap<String, String>()
    private val savedLoginInfos = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()
    private val savedWebLocalStorage = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()
    private val sourceUrlRedirects = ConcurrentHashMap<String, String>()
    private val searchFallbackKeys = ConcurrentHashMap<String, String>()
    private val inFlightCoverLoads = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()
    private val inFlightChapterLoads = ConcurrentHashMap<String, CompletableDeferred<List<EpubBlock>>>()
    private val coverDecodeSemaphore = Semaphore(6)
    private val isCustomTestHttp = customHttpExecutor != null
    private val hostConcurrencySemaphores = ConcurrentHashMap<String, Semaphore>()
    private val hostThrottledUntilMs = ConcurrentHashMap<String, Long>()
    private val hostRequestMutexes = ConcurrentHashMap<String, Mutex>()
    private val hostNextAllowedAtMs = ConcurrentHashMap<String, Long>()
    private val silentRefreshMutexes = ConcurrentHashMap<String, Mutex>()
    private val lastSilentRefreshAtMs = ConcurrentHashMap<String, Long>()
    private val knownMissingCovers = ConcurrentHashMap.newKeySet<String>()

    private fun extractHttpHost(url: String): String =
        runCatching { java.net.URL(url).host.lowercase() }.getOrDefault("")

    private fun logNovelNet(msg: String) {
        if (!isCustomTestHttp) {
            runCatching { android.util.Log.d("SquartorNovelNet", msg) }
        }
    }

    /**
     * Passively reads existing Android WebView CookieManager entries (zero hidden WebView launch,
     * zero CAPTCHA/challenge bypass) and imports them if newer cookies are available.
     */
    private fun tryPassiveCookieManagerSync(src: LegadoBookSource): Boolean {
        if (isCustomTestHttp || appContext == null) return false
        val currentHeaders = effectiveSourceHeaders(src)
        val prevCookie = currentHeaders.entries
            .firstOrNull { it.key.equals("Cookie", ignoreCase = true) }
            ?.value
            .orEmpty()
        val cmCookies = LegadoSilentWebAuthRefresher.readAndroidWebViewCookies(src.bookSourceUrl, src.loginUrl)
        if (cmCookies.isBlank() || cmCookies == prevCookie) return false
        importSourceCookies(
            sourceUrl = src.bookSourceUrl,
            targetUrl = src.bookSourceUrl,
            rawCookieHeader = cmCookies,
        )
        return true
    }

    private fun formatHttpFailureMessage(
        status: Int,
        headers: Map<String, String>,
        body: String,
        actionLabel: String,
    ): String = when {
        status == 403 && LegadoRuleEngine.isCloudflareChallengeResponse(status, headers, body) ->
            "书源触发 Cloudflare 验证 (HTTP 403)，Cookie 可能已过期，请点击「登录 / 同步 Cookie」刷新后重试"
        status == 403 ->
            "访问被拒 (HTTP 403)，Cookie 可能已过期或被站点限流，请点击「登录 / 同步 Cookie」刷新后重试"
        status == 429 ->
            "站点请求过于频繁 (HTTP 429)，请稍后重试"
        status == 522 || status == 524 ->
            "源站响应超时 (HTTP $status)，站点服务器较拥堵，可稍后重试或切换镜像域名"
        else -> "$actionLabel (HTTP $status)"
    }

    private fun parseRetryAfterMs(headers: Map<String, String>): Long? {
        val raw = headers.entries
            .firstOrNull { it.key.equals("Retry-After", ignoreCase = true) }
            ?.value
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val sec = raw.toLongOrNull() ?: return null
        return (sec * 1000L).coerceIn(1_000L, 8_000L)
    }

    /**
     * Executes page/chapter/API HTTP requests with adaptive per-host concurrency & rate-limiting:
     * - Healthy hosts run up to 6 concurrent HTTP/2 multiplexed requests with 0ms artificial sleep
     *   (unlocking 3x-6x faster chapter loading, prefetch, and gallery scanning on high-RTT hosts).
     * - Only hosts that actually emit HTTP 429 or 503 with Retry-After automatically enter a
     *   per-host serialized gentle-pacing window (360ms spacing for 5 minutes) with exponential
     *   backoff retry, protecting strict hosts (e.g. Wenku8) without slowing healthy hosts.
     */
    private suspend fun executeWithRateLimitRetry(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?,
        maxAttempts: Int = 4,
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 25_000,
    ): VeneraHttpResponse {
        val host = extractHttpHost(url)
        val throttledSpacingMs = if (isCustomTestHttp) 0L else 360L
        val adaptiveWindowMs = if (isCustomTestHttp) 500L else 300_000L
        var lastResp: VeneraHttpResponse? = null
        for (attempt in 0 until maxAttempts) {
            val resp = if (host.isNotBlank()) {
                val now = System.currentTimeMillis()
                val isHostThrottled = now < (hostThrottledUntilMs[host] ?: 0L)
                if (isHostThrottled) {
                    val mutex = hostRequestMutexes.computeIfAbsent(host) { Mutex() }
                    mutex.withLock {
                        val tNow = System.currentTimeMillis()
                        val allowedAt = hostNextAllowedAtMs[host] ?: 0L
                        if (allowedAt > tNow) {
                            delay(allowedAt - tNow)
                        }
                        val executed = httpClient.execute(method, url, headers, body, connectTimeoutMs, readTimeoutMs)
                        if (throttledSpacingMs > 0L) {
                            val after = System.currentTimeMillis()
                            val nextSlot = after + throttledSpacingMs
                            val curSlot = hostNextAllowedAtMs[host] ?: 0L
                            if (nextSlot > curSlot) hostNextAllowedAtMs[host] = nextSlot
                        }
                        executed
                    }
                } else {
                    val gate = hostConcurrencySemaphores.computeIfAbsent(host) { Semaphore(6) }
                    gate.withPermit {
                        httpClient.execute(method, url, headers, body, connectTimeoutMs, readTimeoutMs)
                    }
                }
            } else {
                httpClient.execute(method, url, headers, body, connectTimeoutMs, readTimeoutMs)
            }
            lastResp = resp
            val retryAfterMs = parseRetryAfterMs(resp.headers)
            val isRateLimited = resp.status == 429 || (resp.status == 503 && retryAfterMs != null)
            val isTransientOriginTimeout = (resp.status == 522 || resp.status == 524) && attempt == 0
            if (resp.status == 403 && host.isNotBlank()) {
                // Switch strict hosts that emit HTTP 403 onto gentle serialized pacing so subsequent
                // requests (including after user WebView Cookie sync) never fire 6-way concurrent bursts.
                hostThrottledUntilMs[host] = System.currentTimeMillis() + adaptiveWindowMs
            }
            if ((!isRateLimited && !isTransientOriginTimeout) || attempt == maxAttempts - 1) {
                if (isRateLimited && host.isNotBlank()) {
                    hostThrottledUntilMs[host] = System.currentTimeMillis() + adaptiveWindowMs
                }
                return resp
            }
            val backoffMs = if (isCustomTestHttp) {
                10L
            } else if (isTransientOriginTimeout) {
                900L
            } else {
                retryAfterMs ?: when (attempt) {
                    0 -> 1_200L
                    1 -> 2_600L
                    else -> 4_500L
                }
            }
            if (host.isNotBlank() && isRateLimited) {
                val nowAfter = System.currentTimeMillis()
                hostThrottledUntilMs[host] = nowAfter + adaptiveWindowMs
                val cooldownUntil = nowAfter + backoffMs
                val cur = hostNextAllowedAtMs[host] ?: 0L
                if (cooldownUntil > cur) hostNextAllowedAtMs[host] = cooldownUntil
            }
            delay(backoffMs)
        }
        return lastResp ?: httpClient.execute(method, url, headers, body, connectTimeoutMs, readTimeoutMs)
    }

    private fun findSavedLoginHeader(sourceUrl: String): String {
        savedLoginHeaders[sourceUrl]?.takeIf { it.isNotBlank() }?.let { return it }
        val targetCanon = canonicalSourceKey(sourceUrl)
        if (targetCanon.isBlank()) return ""
        return savedLoginHeaders.entries
            .firstOrNull { (k, v) -> v.isNotBlank() && canonicalSourceKey(k) == targetCanon }
            ?.value
            .orEmpty()
    }

    private fun findSavedLoginInfo(sourceUrl: String): Map<String, String> {
        savedLoginInfos[sourceUrl]?.takeIf { it.isNotEmpty() }?.let { return it.toMap() }
        val targetCanon = canonicalSourceKey(sourceUrl)
        if (targetCanon.isBlank()) return emptyMap()
        return savedLoginInfos.entries
            .firstOrNull { (k, v) -> v.isNotEmpty() && canonicalSourceKey(k) == targetCanon }
            ?.value
            ?.toMap()
            .orEmpty()
    }

    internal fun findSavedWebLocalStorage(sourceUrl: String): Map<String, String> {
        savedWebLocalStorage[sourceUrl]?.takeIf { it.isNotEmpty() }?.let { return it.toMap() }
        val targetCanon = canonicalSourceKey(sourceUrl)
        if (targetCanon.isBlank()) return emptyMap()
        return savedWebLocalStorage.entries
            .firstOrNull { (k, v) -> v.isNotEmpty() && canonicalSourceKey(k) == targetCanon }
            ?.value
            ?.toMap()
            .orEmpty()
    }

    private fun sourceSupportsBearerAuth(src: LegadoBookSource, currentHeaders: Map<String, String>): Boolean {
        if (LegadoSilentWebAuthRefresher.extractBearerToken(currentHeaders) != null) return true
        return src.loginUrl.contains("Bearer", ignoreCase = true) ||
            src.loginCheckJs.contains("Authorization", ignoreCase = true) ||
            src.header.contains("Authorization", ignoreCase = true) ||
            src.rawJson.contains("Bearer", ignoreCase = true)
    }

    private suspend fun ensureFreshCredentialsBeforeRequest(src: LegadoBookSource) {
        if (isCustomTestHttp) return
        val currentHeaders = effectiveSourceHeaders(src)
        val bearer = LegadoSilentWebAuthRefresher.extractBearerToken(currentHeaders)
        if (!bearer.isNullOrBlank() && LegadoSilentWebAuthRefresher.isJwtExpiredOrExpiring(bearer)) {
            trySilentRefreshCredentials(src, forceWebView = true)
            return
        }
        if (appContext != null && !hasSavedLoginState(src.bookSourceUrl) && src.hasLoginConfig) {
            val webCookies = LegadoSilentWebAuthRefresher.readAndroidWebViewCookies(
                src.bookSourceUrl,
                src.loginUrl,
            )
            if (webCookies.isNotBlank()) {
                importSourceCookies(
                    sourceUrl = src.bookSourceUrl,
                    targetUrl = src.bookSourceUrl,
                    rawCookieHeader = webCookies,
                )
            }
        }
    }

    private suspend fun trySilentRefreshCredentials(
        src: LegadoBookSource,
        forceWebView: Boolean = false,
    ): Boolean {
        if (isCustomTestHttp) return false
        val key = canonicalSourceKey(src.bookSourceUrl).ifBlank { src.bookSourceUrl }
        val mutex = silentRefreshMutexes.computeIfAbsent(key) { Mutex() }
        return mutex.withLock {
            val now = System.currentTimeMillis()
            val lastAt = lastSilentRefreshAtMs[key] ?: 0L
            val cooldownMs = if (forceWebView) 20_000L else 8_000L
            if (now - lastAt < cooldownMs) return@withLock false
            lastSilentRefreshAtMs[key] = now

            val currentHeaders = effectiveSourceHeaders(src)
            val prevBearer = LegadoSilentWebAuthRefresher.extractBearerToken(currentHeaders)
            val prevCookie = currentHeaders.entries
                .firstOrNull { it.key.equals("Cookie", ignoreCase = true) }
                ?.value
                .orEmpty()
            val supportsBearer = sourceSupportsBearerAuth(src, currentHeaders)
            val bearerExpired = !prevBearer.isNullOrBlank() &&
                LegadoSilentWebAuthRefresher.isJwtExpiredOrExpiring(prevBearer)

            // Step 1: Fast sync from Android WebView CookieManager (<2ms, no WebView needed)
            val cmCookies = if (appContext != null) {
                LegadoSilentWebAuthRefresher.readAndroidWebViewCookies(src.bookSourceUrl, src.loginUrl)
            } else {
                ""
            }
            if (cmCookies.isNotBlank() && !bearerExpired && !forceWebView && cmCookies != prevCookie) {
                importSourceCookies(
                    sourceUrl = src.bookSourceUrl,
                    targetUrl = src.bookSourceUrl,
                    rawCookieHeader = cmCookies,
                )
                return@withLock true
            }

            // Step 2: Re-run saved JS form login if credentials exist
            val savedInfo = findSavedLoginInfo(src.bookSourceUrl)
            val rawLogin = src.loginUrl.trim()
            val isJsLogin = rawLogin.startsWith("@js:", ignoreCase = true) ||
                rawLogin.startsWith("<js>", ignoreCase = true) ||
                rawLogin.contains("function login") ||
                rawLogin.contains("source.") ||
                rawLogin.contains("java.")
            if (isJsLogin && savedInfo.isNotEmpty()) {
                val res = runCatching { executeSourceLogin(src.bookSourceUrl, savedInfo) }.getOrNull()
                if (res?.isSuccess == true) return@withLock true
            }

            // Step 3: Headless offscreen WebView refresh for SPA Bearer JWT / WebView-persisted sessions
            val ctx = appContext ?: return@withLock false
            val savedWebStorage = findSavedWebLocalStorage(src.bookSourceUrl)
            val canTryWebRefresh = hasSavedLoginState(src.bookSourceUrl) ||
                cmCookies.isNotBlank() ||
                savedWebStorage.isNotEmpty() ||
                !prevBearer.isNullOrBlank()
            if (!canTryWebRefresh) return@withLock false
            val webTargetUrl = when {
                rawLogin.startsWith("http://", ignoreCase = true) || rawLogin.startsWith("https://", ignoreCase = true) -> rawLogin
                src.bookSourceUrl.startsWith("http://", ignoreCase = true) || src.bookSourceUrl.startsWith("https://", ignoreCase = true) -> src.bookSourceUrl
                else -> ""
            }
            if (webTargetUrl.isBlank()) return@withLock false

            val refreshed = LegadoSilentWebAuthRefresher.refreshViaHiddenWebView(
                appContext = ctx,
                targetUrl = webTargetUrl,
                sourceUrl = src.bookSourceUrl,
                previousBearer = prevBearer,
                previousCookie = prevCookie,
                extractBearer = supportsBearer,
                seedCookieHeader = prevCookie,
                seedLocalStorage = savedWebStorage,
            ) ?: return@withLock false

            val extraHeaders = linkedMapOf<String, String>()
            if (refreshed.userAgent.isNotBlank()) {
                extraHeaders["User-Agent"] = refreshed.userAgent
            }
            if (!refreshed.bearerToken.isNullOrBlank()) {
                extraHeaders["Authorization"] = "Bearer ${refreshed.bearerToken}"
            }
            if (refreshed.cookieHeader.isBlank() && refreshed.bearerToken.isNullOrBlank()) {
                return@withLock false
            }
            importSourceCookies(
                sourceUrl = src.bookSourceUrl,
                targetUrl = refreshed.resolvedUrl.ifBlank { webTargetUrl },
                rawCookieHeader = refreshed.cookieHeader,
                extraHeaders = extraHeaders,
                webLocalStorage = refreshed.webLocalStorage,
            )
            true
        }
    }

    private fun effectiveSourceHeaders(src: LegadoBookSource): Map<String, String> {
        val merged = linkedMapOf<String, String>()
        LegadoRuleEngine.parseSourceHeaders(src.header).forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
        }
        val loginHeader = findSavedLoginHeader(src.bookSourceUrl)
        if (loginHeader.isNotBlank()) {
            LegadoRuleEngine.parseSourceHeaders(loginHeader).forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    // Case-insensitive override so WebView User-Agent / Cookie replaces lowercase source headers
                    merged.keys.removeIf { it.equals(k, ignoreCase = true) }
                    merged[k] = v
                }
            }
        }
        if (src.bookSourceUrl.startsWith("http", ignoreCase = true)) {
            val liveStoreCookie = cookieStore.buildCookieHeader(src.bookSourceUrl).orEmpty()
            if (liveStoreCookie.isNotBlank()) {
                val existingCookie = merged.entries
                    .firstOrNull { it.key.equals("Cookie", ignoreCase = true) }
                    ?.value
                    .orEmpty()
                val combinedCookie = LegadoSilentWebAuthRefresher.mergeCookieHeaders(existingCookie, liveStoreCookie)
                if (combinedCookie.isNotBlank()) {
                    merged.keys.removeIf { it.equals("Cookie", ignoreCase = true) }
                    merged["Cookie"] = combinedCookie
                }
            }
        }
        return merged
    }

    private fun saveLoginHeader(sourceUrl: String, rawHeader: String) {
        val trimmed = rawHeader.trim()
        if (trimmed.isEmpty()) {
            savedLoginHeaders.remove(sourceUrl)
        } else {
            val parsed = LegadoRuleEngine.parseSourceHeaders(trimmed)
                .filter { (k, v) -> k.isNotBlank() && v.isNotBlank() }
            if (parsed.isEmpty()) {
                // Reject empty placeholders like {"Cookie":""} from failed login requests
                return
            }
            val cleanedObj = JSONObject()
            parsed.forEach { (k, v) -> cleanedObj.put(k, v) }
            savedLoginHeaders[sourceUrl] = cleanedObj.toString()
            val cookieVal = parsed.entries.firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value.orEmpty()
            if (cookieVal.isNotBlank() && sourceUrl.startsWith("http", ignoreCase = true)) {
                cookieStore.setCookieHeaderString(sourceUrl, cookieVal)
            }
        }
        persistLoginState()
    }

    private fun jsContextFor(
        src: LegadoBookSource,
        sourceHeaders: Map<String, String>,
        key: String = "",
        page: Int = 1,
        bookUrl: String = "",
        bookName: String = "",
        chapterTitle: String = "",
        chapterUrl: String = "",
        connectTimeoutMs: Int = 15_000,
        readTimeoutMs: Int = 25_000,
        httpTrace: LegadoJsHttpTrace? = null,
    ): LegadoJsContext = LegadoJsContext(
        source = src,
        httpClient = httpClient,
        cookieStore = cookieStore,
        sourceHeaders = sourceHeaders,
        key = key,
        page = page,
        bookUrl = bookUrl,
        bookName = bookName,
        chapterTitle = chapterTitle,
        chapterUrl = chapterUrl,
        kvStore = sourceKvStores.getOrPut(src.bookSourceUrl) { ConcurrentHashMap() },
        sourceVariables = sourceVariables,
        loginHeaderProvider = { findSavedLoginHeader(src.bookSourceUrl) },
        loginHeaderSaver = { headerStr -> saveLoginHeader(src.bookSourceUrl, headerStr) },
        loginInfoMap = findSavedLoginInfo(src.bookSourceUrl),
        connectTimeoutMs = connectTimeoutMs,
        readTimeoutMs = readTimeoutMs,
        httpTrace = httpTrace,
    )

    // Pure-JVM byte-budgeted access-order LRU (32 MB) so unit tests run cleanly without Android stubs.
    private val coverBitmapCacheLock = Any()
    private val coverBitmapCacheMaxBytes = 32L * 1024L * 1024L
    private var coverBitmapCacheBytes = 0L
    private val coverBitmapCache = LinkedHashMap<String, Bitmap>(32, 0.75f, true)

    init {
        loadPersistedState()
    }

    private fun estimateBitmapBytes(bmp: Bitmap): Long =
        (bmp.width.toLong() * bmp.height.toLong() * 4L).coerceAtLeast(1024L)

    private fun putCoverBitmapLru(key: String, bmp: Bitmap) {
        val bytes = estimateBitmapBytes(bmp)
        synchronized(coverBitmapCacheLock) {
            coverBitmapCache.put(key, bmp)?.let { prev ->
                coverBitmapCacheBytes = (coverBitmapCacheBytes - estimateBitmapBytes(prev)).coerceAtLeast(0L)
            }
            coverBitmapCacheBytes += bytes
            val it = coverBitmapCache.entries.iterator()
            while (coverBitmapCacheBytes > coverBitmapCacheMaxBytes && coverBitmapCache.size > 1 && it.hasNext()) {
                val eldest = it.next()
                coverBitmapCacheBytes = (coverBitmapCacheBytes - estimateBitmapBytes(eldest.value)).coerceAtLeast(0L)
                it.remove()
            }
        }
    }

    private fun loadPersistedState() {
        if (repoUrlsFile.exists()) {
            runCatching {
                val arr = JSONArray(repoUrlsFile.readText(Charsets.UTF_8))
                _repoUrls.value = buildList {
                    for (i in 0 until arr.length()) {
                        val u = arr.optString(i, "").trim()
                        if (u.isNotEmpty()) add(u)
                    }
                }
            }
        }
        if (loginStateFile.exists()) {
            runCatching {
                val root = JSONObject(loginStateFile.readText(Charsets.UTF_8))
                val headersObj = root.optJSONObject("headers")
                if (headersObj != null) {
                    val ks = headersObj.keys()
                    while (ks.hasNext()) {
                        val k = ks.next()
                        val v = headersObj.optString(k, "").trim()
                        if (k.isNotBlank() && v.isNotEmpty()) {
                            savedLoginHeaders[k] = v
                            if (k.startsWith("http", ignoreCase = true) && cookieStore.getCookies(k).isEmpty()) {
                                val parsedCookie = LegadoRuleEngine.parseSourceHeaders(v)
                                    .entries
                                    .firstOrNull { it.key.equals("Cookie", ignoreCase = true) }
                                    ?.value
                                    .orEmpty()
                                if (parsedCookie.isNotBlank()) {
                                    cookieStore.setCookieHeaderString(k, parsedCookie)
                                }
                            }
                        }
                    }
                }
                val infosObj = root.optJSONObject("infos")
                if (infosObj != null) {
                    val ks = infosObj.keys()
                    while (ks.hasNext()) {
                        val srcUrl = ks.next()
                        val mapObj = infosObj.optJSONObject(srcUrl) ?: continue
                        val map = ConcurrentHashMap<String, String>()
                        val fks = mapObj.keys()
                        while (fks.hasNext()) {
                            val fk = fks.next()
                            val fv = mapObj.optString(fk, "")
                            if (fk.isNotBlank()) map[fk] = fv
                        }
                        if (map.isNotEmpty()) savedLoginInfos[srcUrl] = map
                    }
                }
                val varsObj = root.optJSONObject("vars")
                if (varsObj != null) {
                    val ks = varsObj.keys()
                    while (ks.hasNext()) {
                        val srcUrl = ks.next()
                        val v = varsObj.optString(srcUrl, "")
                        if (srcUrl.isNotBlank() && v.isNotEmpty()) sourceVariables[srcUrl] = v
                    }
                }
                val kvsObj = root.optJSONObject("kvs")
                if (kvsObj != null) {
                    val ks = kvsObj.keys()
                    while (ks.hasNext()) {
                        val srcUrl = ks.next()
                        val mapObj = kvsObj.optJSONObject(srcUrl) ?: continue
                        val map = ConcurrentHashMap<String, String>()
                        val fks = mapObj.keys()
                        while (fks.hasNext()) {
                            val fk = fks.next()
                            val fv = mapObj.optString(fk, "")
                            if (fk.isNotBlank()) map[fk] = fv
                        }
                        if (map.isNotEmpty()) sourceKvStores[srcUrl] = map
                    }
                }
                val redirectsObj = root.optJSONObject("redirects")
                if (redirectsObj != null) {
                    val ks = redirectsObj.keys()
                    while (ks.hasNext()) {
                        val oldKey = ks.next()
                        val newUrl = redirectsObj.optString(oldKey, "").trim()
                        if (oldKey.isNotBlank() && newUrl.isNotBlank()) {
                            sourceUrlRedirects[oldKey] = newUrl
                        }
                    }
                }
                val webStorageObj = root.optJSONObject("webStorage")
                if (webStorageObj != null) {
                    val ks = webStorageObj.keys()
                    while (ks.hasNext()) {
                        val srcUrl = ks.next()
                        val mapObj = webStorageObj.optJSONObject(srcUrl) ?: continue
                        val map = ConcurrentHashMap<String, String>()
                        val fks = mapObj.keys()
                        while (fks.hasNext()) {
                            val fk = fks.next()
                            val fv = mapObj.optString(fk, "")
                            if (fk.isNotBlank() && fv.isNotEmpty()) map[fk] = fv
                        }
                        if (map.isNotEmpty()) savedWebLocalStorage[srcUrl] = map
                    }
                }
            }
        }
        if (sourcesFile.exists()) {
            runCatching {
                val arr = JSONArray(sourcesFile.readText(Charsets.UTF_8))
                val loaded = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        LegadoBookSource.fromJson(o)?.let { add(it) }
                    }
                }
                val dedupedByKey = linkedMapOf<String, LegadoBookSource>()
                for (src in loaded) {
                    val key = canonicalSourceKey(src.bookSourceUrl)
                    val existing = dedupedByKey[key]
                    if (existing == null) {
                        dedupedByKey[key] = src
                    } else {
                        val existingLogged = hasSavedLoginState(existing.bookSourceUrl)
                        val candidateLogged = hasSavedLoginState(src.bookSourceUrl)
                        val existingHttps = existing.bookSourceUrl.startsWith("https://", ignoreCase = true)
                        val candidateHttps = src.bookSourceUrl.startsWith("https://", ignoreCase = true)
                        val preferCandidate = when {
                            candidateLogged != existingLogged -> candidateLogged
                            candidateHttps != existingHttps -> candidateHttps
                            else -> false
                        }
                        if (preferCandidate) {
                            dedupedByKey[key] = src.copy(enabled = existing.enabled || src.enabled)
                        }
                    }
                }
                var siblingHealed = false
                val cleaned = dedupedByKey.values.map { src ->
                    val healed = healSiblingMirrorRulesIfNeeded(src)
                    if (healed !== src) siblingHealed = true
                    healed
                }
                _sources.value = cleaned
                if (cleaned.size < loaded.size || siblingHealed) {
                    persistSources(cleaned)
                }
            }
        }
    }

    private fun healSiblingMirrorRulesIfNeeded(src: LegadoBookSource): LegadoBookSource {
        if (!src.bookSourceUrl.startsWith("http://", ignoreCase = true) &&
            !src.bookSourceUrl.startsWith("https://", ignoreCase = true)
        ) {
            return src
        }
        return runCatching {
            val baseObj = if (src.rawJson.isNotBlank()) JSONObject(src.rawJson) else src.toPersistedJson()
            val (healedObj, changed) = rewriteSiblingMirrorsInSourceJson(baseObj, src.bookSourceUrl)
            if (!changed) return src
            healedObj.put("bookSourceUrl", src.bookSourceUrl)
            val reparsed = LegadoBookSource.fromJson(healedObj) ?: return src
            reparsed.copy(
                bookSourceUrl = src.bookSourceUrl,
                enabled = src.enabled,
                enabledExplore = src.enabledExplore,
                customOrder = src.customOrder,
                rawJson = healedObj.toString(),
            )
        }.getOrElse { src }
    }

    private fun persistLoginState() {
        runCatching {
            sourcesRootDir.mkdirs()
            val root = JSONObject()
            val headersObj = JSONObject()
            savedLoginHeaders.forEach { (k, v) -> if (v.isNotBlank()) headersObj.put(k, v) }
            val infosObj = JSONObject()
            savedLoginInfos.forEach { (srcUrl, map) ->
                if (map.isNotEmpty()) {
                    val mObj = JSONObject()
                    map.forEach { (fk, fv) -> mObj.put(fk, fv) }
                    infosObj.put(srcUrl, mObj)
                }
            }
            val varsObj = JSONObject()
            sourceVariables.forEach { (k, v) -> if (v.isNotBlank()) varsObj.put(k, v) }
            val kvsObj = JSONObject()
            sourceKvStores.forEach { (srcUrl, map) ->
                if (map.isNotEmpty()) {
                    val mObj = JSONObject()
                    map.forEach { (fk, fv) -> mObj.put(fk, fv) }
                    kvsObj.put(srcUrl, mObj)
                }
            }
            val redirectsObj = JSONObject()
            sourceUrlRedirects.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) redirectsObj.put(k, v) }
            val webStorageObj = JSONObject()
            savedWebLocalStorage.forEach { (srcUrl, map) ->
                if (map.isNotEmpty()) {
                    val mObj = JSONObject()
                    map.forEach { (fk, fv) -> if (fk.isNotBlank() && fv.isNotEmpty()) mObj.put(fk, fv) }
                    if (mObj.length() > 0) webStorageObj.put(srcUrl, mObj)
                }
            }
            root.put("headers", headersObj)
            root.put("infos", infosObj)
            root.put("vars", varsObj)
            root.put("kvs", kvsObj)
            root.put("redirects", redirectsObj)
            root.put("webStorage", webStorageObj)
            loginStateFile.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    private fun invalidateCachesForSource(sourceUrl: String) {
        exploreKindsCache.remove(sourceUrl)
        exploreCache.removeIfKey { it.startsWith("$sourceUrl::") }
        detailsCache.removeIfKey { it.startsWith("$sourceUrl::") }
        searchFallbackKeys.keys.removeIf { it.startsWith("$sourceUrl::") }
    }

    /**
     * 清空全部内存缓存（在用户点击设置页「清理缓存」或磁盘缓存被外部删除时同步调用，避免陈旧命中）。
     */
    fun clearMemoryCaches() {
        exploreKindsCache.clear()
        exploreCache.clear()
        detailsCache.clear()
        chapterBlocksMemoryCache.clear()
        knownMissingCovers.clear()
        searchFallbackKeys.clear()
        synchronized(coverBitmapCacheLock) {
            coverBitmapCache.clear()
            coverBitmapCacheBytes = 0L
        }
    }

    /**
     * 判断书架或临时阅读记录中的 [RemoteNovelMeta] 是否与目标 `(sourceUrl, bookUrl)` 指向同一本书。
     * 兼容书源切换镜像域名（含 `sourceUrlRedirects`、同站不同后缀、`www.` 差异）以及 `http://` -> `https://` 协议升级。
     */
    fun matchesBook(
        meta: RemoteNovelMeta?,
        sourceUrl: String,
        bookUrl: String,
    ): Boolean {
        if (meta == null) return false
        if (meta.sourceUrl == sourceUrl && meta.bookUrl == bookUrl) return true
        if (!isSameSourceUrl(meta.sourceUrl, sourceUrl, meta.sourceName)) return false
        return isSameBookUrl(meta.sourceUrl, meta.bookUrl, sourceUrl, bookUrl)
    }

    /**
     * 返回用于在线发现/搜索流 O(1) 查找已收藏轻小说的所有等价键：
     * 包含原始 `sourceUrl::bookUrl`，以及当书源已切换镜像域名或升级 HTTPS 后的当前活跃源等价键。
     */
    fun shelfLookupKeys(meta: RemoteNovelMeta): List<String> {
        val rawKey = "${meta.sourceUrl}::${meta.bookUrl}"
        val resolvedSrc = findSource(meta.sourceUrl, fallbackSourceName = meta.sourceName) ?: return listOf(rawKey)
        val resolvedBookUrl = rewriteUrlIfSourceRedirected(meta.sourceUrl, resolvedSrc, meta.bookUrl)
        val resolvedKey = "${resolvedSrc.bookSourceUrl}::$resolvedBookUrl"
        return if (resolvedKey == rawKey) listOf(rawKey) else listOf(rawKey, resolvedKey)
    }

    private fun isSameSourceUrl(
        storedSourceUrl: String,
        targetSourceUrl: String,
        storedSourceName: String = "",
    ): Boolean {
        if (storedSourceUrl == targetSourceUrl) return true
        val c1 = canonicalSourceKey(storedSourceUrl)
        val c2 = canonicalSourceKey(targetSourceUrl)
        if (c1.isNotBlank() && c2.isNotBlank()) {
            if (c1 == c2 || c1.removePrefix("www.") == c2.removePrefix("www.")) return true
        }
        val s1 = findSource(storedSourceUrl, fallbackSourceName = storedSourceName)
        val s2 = findSource(targetSourceUrl)
        if (s1 != null && s2 != null && s1.bookSourceUrl == s2.bookSourceUrl) return true
        return false
    }

    private fun isSameBookUrl(
        storedSourceUrl: String,
        storedBookUrl: String,
        targetSourceUrl: String,
        targetBookUrl: String,
    ): Boolean {
        if (storedBookUrl == targetBookUrl) return true
        val normStored = normalizeComparableBookUrl(storedBookUrl)
        val normTarget = normalizeComparableBookUrl(targetBookUrl)
        if (normStored == normTarget) return true
        val rewritten = rewriteMirrorHostInText(storedBookUrl, storedSourceUrl, targetSourceUrl)
        if (normalizeComparableBookUrl(rewritten) == normTarget) return true
        val p1 = extractBookPathAndQuery(storedBookUrl)
        val p2 = extractBookPathAndQuery(targetBookUrl)
        if (p1 != null && p2 != null && p1 == p2) return true
        return false
    }

    private fun normalizeComparableBookUrl(url: String): String {
        val trimmed = url.trim()
        val parsed = runCatching { java.net.URL(trimmed) }.getOrNull() ?: return trimmed.trimEnd('/')
        val host = parsed.host.lowercase().removePrefix("www.")
        val portPart = if (parsed.port > 0 && parsed.port != 80 && parsed.port != 443) ":${parsed.port}" else ""
        val path = parsed.path.orEmpty().trimEnd('/')
        val query = parsed.query?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
        return "$host$portPart$path$query"
    }

    private fun extractBookPathAndQuery(url: String): String? {
        val parsed = runCatching { java.net.URL(url.trim()) }.getOrNull() ?: return null
        val path = parsed.path.orEmpty().trimEnd('/')
        val query = parsed.query?.takeIf { it.isNotEmpty() }?.let { "?$it" }.orEmpty()
        val combined = "$path$query"
        return combined.takeIf { it.isNotEmpty() && it != "/" }
    }

    private fun persistSources(list: List<LegadoBookSource>) {
        runCatching {
            sourcesRootDir.mkdirs()
            val arr = JSONArray()
            list.forEach { arr.put(it.toPersistedJson()) }
            sourcesFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    private fun persistRepoUrls(list: List<String>) {
        runCatching {
            sourcesRootDir.mkdirs()
            val arr = JSONArray()
            list.forEach { arr.put(it) }
            repoUrlsFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    fun findSource(
        sourceUrl: String,
        fallbackSourceName: String? = null,
    ): LegadoBookSource? {
        val currentSources = _sources.value
        currentSources.firstOrNull { it.bookSourceUrl == sourceUrl }?.let { return it }
        val startCanon = canonicalSourceKey(sourceUrl)
        if (startCanon.isNotBlank()) {
            currentSources.firstOrNull { canonicalSourceKey(it.bookSourceUrl) == startCanon }?.let { return it }
            val bareCanon = startCanon.removePrefix("www.")
            currentSources
                .sortedByDescending { it.enabled }
                .firstOrNull { canonicalSourceKey(it.bookSourceUrl).removePrefix("www.") == bareCanon }
                ?.let { return it }
            var curKey = startCanon
            val visited = HashSet<String>(4)
            repeat(4) {
                if (!visited.add(curKey)) return@repeat
                val mappedUrl = sourceUrlRedirects[curKey] ?: return@repeat
                currentSources.firstOrNull { it.bookSourceUrl == mappedUrl }?.let { return it }
                val mappedCanon = canonicalSourceKey(mappedUrl)
                currentSources.firstOrNull { canonicalSourceKey(it.bookSourceUrl) == mappedCanon }?.let { return it }
                curKey = mappedCanon
            }
            // Generic sibling-TLD mirror match (e.g. saved book on `www.site.old` while active
            // installed source migrated to `www.site.new` without an explicit redirect record).
            val targetSld = extractRegistrableSld(sourceUrl)
            if (targetSld != null) {
                currentSources
                    .sortedByDescending { it.enabled }
                    .firstOrNull { extractRegistrableSld(it.bookSourceUrl) == targetSld }
                    ?.let { return it }
            }
        }
        val cleanName = fallbackSourceName?.trim().orEmpty()
        if (cleanName.isNotEmpty()) {
            currentSources
                .sortedByDescending { it.enabled }
                .firstOrNull { it.bookSourceName.trim().equals(cleanName, ignoreCase = true) }
                ?.let { return it }
        }
        return null
    }

    private fun rewriteUrlIfSourceRedirected(
        requestedSourceUrl: String,
        resolvedSource: LegadoBookSource,
        targetUrl: String,
    ): String {
        if (targetUrl.isBlank()) return targetUrl
        val afterRedirect = if (canonicalSourceKey(requestedSourceUrl) != canonicalSourceKey(resolvedSource.bookSourceUrl)) {
            rewriteMirrorHostInText(targetUrl, requestedSourceUrl, resolvedSource.bookSourceUrl)
        } else {
            targetUrl
        }
        return rewriteSiblingMirrorHostInText(afterRedirect, resolvedSource.bookSourceUrl)
    }

    fun toggleSourceEnabled(sourceUrl: String, enabled: Boolean) {
        val next = _sources.value.map { if (it.bookSourceUrl == sourceUrl) it.copy(enabled = enabled) else it }
        _sources.value = next
        persistSources(next)
    }

    fun removeSource(sourceUrl: String) {
        val next = _sources.value.filterNot { it.bookSourceUrl == sourceUrl }
        _sources.value = next
        persistSources(next)
        invalidateCachesForSource(sourceUrl)
    }

    fun sourceSupportsComments(sourceUrl: String): Boolean {
        val introRule = findSource(sourceUrl)?.ruleBookInfo?.intro.orEmpty()
        if (introRule.isBlank()) return false
        val low = introRule.lowercase()
        return low.contains("comment") ||
            introRule.contains("评论") ||
            introRule.contains("評論") ||
            introRule.contains("书评") ||
            introRule.contains("書評") ||
            low.contains("forum.novelia.cc") ||
            low.contains("comments-section")
    }

    fun hasSavedLoginState(sourceUrl: String): Boolean {
        val hdr = findSavedLoginHeader(sourceUrl)
        val parsedHeaders = if (hdr.isNotBlank()) LegadoRuleEngine.parseSourceHeaders(hdr) else emptyMap()
        val bearer = LegadoSilentWebAuthRefresher.extractBearerToken(parsedHeaders)
        val hasWebStorageSession = findSavedWebLocalStorage(sourceUrl).isNotEmpty()
        if (!bearer.isNullOrBlank()) {
            if (!LegadoSilentWebAuthRefresher.isJwtExpiredOrExpiring(bearer)) return true
            // Expired Bearer JWT is only usable if we have synced webStorage or saved form credentials to silently renew it.
            return hasWebStorageSession || findSavedLoginInfo(sourceUrl).isNotEmpty()
        }
        val hasNonUaHeader = parsedHeaders.entries.any { (k, v) ->
            v.isNotBlank() && !k.equals("User-Agent", ignoreCase = true)
        }
        if (hasNonUaHeader) return true
        if (hasWebStorageSession) return true
        if (sourceUrl.startsWith("http", ignoreCase = true) && cookieStore.getCookies(sourceUrl).isNotEmpty()) return true
        return false
    }

    suspend fun executeSourceLogin(
        sourceUrl: String,
        formValues: Map<String, String>,
    ): Result<String> = withContext(Dispatchers.IO) {
        val src = findSource(sourceUrl)
            ?: return@withContext Result.failure(IllegalStateException("找不到对应轻小说书源"))
        val cleaned = formValues.entries
            .filter { it.key.isNotBlank() }
            .associate { it.key to it.value }
        if (cleaned.isNotEmpty()) {
            val map = savedLoginInfos.getOrPut(sourceUrl) { ConcurrentHashMap() }
            map.putAll(cleaned)
            persistLoginState()
        }
        val rawLoginUrl = src.loginUrl.trim()
        val isJsLogin = rawLoginUrl.startsWith("@js:", ignoreCase = true) ||
            rawLoginUrl.startsWith("<js>", ignoreCase = true) ||
            rawLoginUrl.contains("function login") ||
            rawLoginUrl.contains("source.") ||
            rawLoginUrl.contains("java.")
        if (!isJsLogin) {
            return@withContext if (rawLoginUrl.isNotBlank()) {
                Result.failure(IllegalStateException("该书源采用网页登录，请切换到「网页登录 / 过盾同步 Cookie」完成登录"))
            } else {
                Result.failure(IllegalStateException("该书源未配置账号登录脚本，请使用网页同步 Cookie"))
            }
        }
        val headers = effectiveSourceHeaders(src)
        val prevLoginHeader = savedLoginHeaders[sourceUrl].orEmpty()
        val prevCookies = if (sourceUrl.startsWith("http", ignoreCase = true)) {
            cookieStore.getCookies(sourceUrl)
        } else {
            emptyList()
        }
        val prevCookieCount = prevCookies.size
        val res = LegadoRuleEngine.evalLoginScript(src, jsContextFor(src, headers))
        if (res.isFailure) {
            // Roll back any bogus guest cookie/header (e.g. unauthenticated PHPSESSID from a
            // CAPTCHA-rejected login POST) so failed form login never falsely marks source "已登录".
            if (prevLoginHeader.isBlank()) {
                savedLoginHeaders.remove(sourceUrl)
            } else {
                savedLoginHeaders[sourceUrl] = prevLoginHeader
            }
            if (sourceUrl.startsWith("http", ignoreCase = true)) {
                cookieStore.deleteCookies(sourceUrl)
                if (prevCookies.isNotEmpty()) {
                    cookieStore.setCookies(sourceUrl, prevCookies)
                }
            }
            persistLoginState()
            return@withContext res
        }
        if (res.isSuccess) {
            val newLoginHeader = savedLoginHeaders[sourceUrl].orEmpty()
            val newCookieCount = if (sourceUrl.startsWith("http", ignoreCase = true)) {
                cookieStore.getCookies(sourceUrl).size
            } else {
                0
            }
            val acquiredAuth = newLoginHeader.isNotBlank() || newCookieCount > prevCookieCount
            if (!acquiredAuth && prevLoginHeader.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("登录未获取到有效凭据（请检查账号密码、网络连通性，或切到「网页 / Cookie」登录）"),
                )
            }
            invalidateCachesForSource(sourceUrl)
        }
        res
    }

    fun importSourceCookies(
        sourceUrl: String,
        targetUrl: String,
        rawCookieHeader: String,
        extraHeaders: Map<String, String> = emptyMap(),
        webLocalStorage: Map<String, String> = emptyMap(),
    ) {
        val cleanedCookie = rawCookieHeader.trim()
        if (cleanedCookie.isNotEmpty()) {
            fun clearAndStore(rawUrl: String) {
                if (!rawUrl.startsWith("http", ignoreCase = true)) return
                cookieStore.deleteCookies(rawUrl)
                val host = extractHttpHost(rawUrl)
                if (host.startsWith("www.") && host.count { it == '.' } >= 2) {
                    cookieStore.deleteCookies("https://${host.removePrefix("www.")}/")
                }
                cookieStore.setCookieHeaderString(rawUrl, cleanedCookie)
            }
            clearAndStore(targetUrl)
            if (sourceUrl != targetUrl) {
                clearAndStore(sourceUrl)
            }
        }
        val cleanedExtras = linkedMapOf<String, String>()
        if (cleanedCookie.isNotEmpty()) {
            cleanedExtras["Cookie"] = cleanedCookie
        }
        extraHeaders.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .forEach { (k, v) -> cleanedExtras[k.trim()] = v.trim() }
        var stateDirty = false
        if (cleanedExtras.isNotEmpty()) {
            val merged = linkedMapOf<String, String>()
            LegadoRuleEngine.parseSourceHeaders(savedLoginHeaders[sourceUrl].orEmpty()).forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
            }
            cleanedExtras.forEach { (k, v) ->
                merged.keys.removeIf { it.equals(k, ignoreCase = true) }
                merged[k] = v
            }
            val obj = JSONObject()
            merged.forEach { (k, v) -> obj.put(k, v) }
            savedLoginHeaders[sourceUrl] = obj.toString()
            stateDirty = true
        }
        val cleanedStorage = webLocalStorage.entries
            .filter { (k, v) -> k.isNotBlank() && v.isNotEmpty() && v.length <= 4096 }
        if (cleanedStorage.isNotEmpty()) {
            val targetMap = savedWebLocalStorage.getOrPut(sourceUrl) { ConcurrentHashMap() }
            cleanedStorage.forEach { (k, v) -> targetMap[k] = v }
            stateDirty = true
        }
        if (stateDirty) {
            persistLoginState()
        }
        invalidateCachesForSource(sourceUrl)
    }

    /**
     * Updates a user-imported source's `bookSourceUrl` (e.g., switching to a working mirror domain)
     * while preserving its trailing-slash convention, enabled flag, and saved credentials.
     */
    fun updateSourceUrl(oldSourceUrl: String, rawNewUrl: String): Result<LegadoBookSource> {
        val existing = findSource(oldSourceUrl)
            ?: return Result.failure(IllegalStateException("找不到对应轻小说书源"))
        val trimmed = rawNewUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return Result.failure(IllegalArgumentException("请输入以 http:// 或 https:// 开头的完整域名地址"))
        }
        val normalizedNewUrl = if (oldSourceUrl.endsWith("/")) {
            if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        } else {
            trimmed.trimEnd('/')
        }
        val normalizedCanon = canonicalSourceKey(normalizedNewUrl)
        val existingOldCanon = canonicalSourceKey(oldSourceUrl)
        if (normalizedNewUrl != oldSourceUrl &&
            _sources.value.any {
                it.bookSourceUrl != oldSourceUrl && (
                    it.bookSourceUrl == normalizedNewUrl ||
                        (normalizedCanon.isNotBlank() && canonicalSourceKey(it.bookSourceUrl) == normalizedCanon && normalizedCanon != existingOldCanon)
                    )
            }
        ) {
            return Result.failure(IllegalStateException("已存在相同地址的书源"))
        }
        val updated = runCatching {
            val baseObj = if (existing.rawJson.isNotBlank()) JSONObject(existing.rawJson) else existing.toPersistedJson()
            val hostRewrittenObj = if (normalizedNewUrl != oldSourceUrl) {
                rewriteMirrorHostInSourceJson(
                    sourceObj = baseObj,
                    oldSourceUrl = oldSourceUrl,
                    newSourceUrl = normalizedNewUrl,
                )
            } else {
                baseObj
            }
            val (siblingRewrittenObj, siblingChanged) = rewriteSiblingMirrorsInSourceJson(
                sourceObj = hostRewrittenObj,
                targetSourceUrl = normalizedNewUrl,
            )
            if (normalizedNewUrl == oldSourceUrl && !siblingChanged) {
                return Result.success(existing)
            }
            siblingRewrittenObj.put("bookSourceUrl", normalizedNewUrl)
            val reparsed = LegadoBookSource.fromJson(siblingRewrittenObj)
            reparsed?.copy(
                bookSourceUrl = normalizedNewUrl,
                enabled = existing.enabled,
                enabledExplore = existing.enabledExplore,
                customOrder = existing.customOrder,
                rawJson = siblingRewrittenObj.toString(),
            )
        }.getOrNull() ?: run {
            if (normalizedNewUrl == oldSourceUrl) return Result.success(existing)
            existing.copy(
                bookSourceUrl = normalizedNewUrl,
                header = rewriteSiblingMirrorHostInText(rewriteMirrorHostInText(existing.header, oldSourceUrl, normalizedNewUrl), normalizedNewUrl),
                jsLib = rewriteSiblingMirrorHostInText(rewriteMirrorHostInText(existing.jsLib, oldSourceUrl, normalizedNewUrl), normalizedNewUrl),
                loginUrl = rewriteSiblingMirrorHostInText(rewriteMirrorHostInText(existing.loginUrl, oldSourceUrl, normalizedNewUrl), normalizedNewUrl),
                loginCheckJs = rewriteSiblingMirrorHostInText(rewriteMirrorHostInText(existing.loginCheckJs, oldSourceUrl, normalizedNewUrl), normalizedNewUrl),
                bookUrlPattern = rewriteSiblingMirrorHostInText(rewriteMirrorHostInText(existing.bookUrlPattern, oldSourceUrl, normalizedNewUrl), normalizedNewUrl),
                exploreUrl = rewriteSiblingMirrorHostInText(rewriteMirrorHostInText(existing.exploreUrl, oldSourceUrl, normalizedNewUrl), normalizedNewUrl),
                searchUrl = rewriteSiblingMirrorHostInText(rewriteMirrorHostInText(existing.searchUrl, oldSourceUrl, normalizedNewUrl), normalizedNewUrl),
                rawJson = rewriteRawJsonSourceUrl(existing, normalizedNewUrl),
            )
        }
        val nextList = _sources.value.map { if (it.bookSourceUrl == oldSourceUrl) updated else it }
        _sources.value = nextList
        persistSources(nextList)
        if (normalizedNewUrl == oldSourceUrl) {
            savedLoginHeaders[oldSourceUrl]?.let { oldHdr ->
                savedLoginHeaders[oldSourceUrl] = rewriteSiblingMirrorHostInText(oldHdr, normalizedNewUrl)
            }
            persistLoginState()
            invalidateCachesForSource(oldSourceUrl)
            return Result.success(updated)
        }

        savedLoginHeaders.remove(oldSourceUrl)?.let { oldHdr ->
            savedLoginHeaders[normalizedNewUrl] = rewriteMirrorHostInText(oldHdr, oldSourceUrl, normalizedNewUrl)
        }
        savedLoginInfos.remove(oldSourceUrl)?.let { savedLoginInfos[normalizedNewUrl] = it }
        savedWebLocalStorage.remove(oldSourceUrl)?.let { savedWebLocalStorage[normalizedNewUrl] = it }
        sourceVariables.remove(oldSourceUrl)?.let { sourceVariables[normalizedNewUrl] = it }
        sourceKvStores.remove(oldSourceUrl)?.let { sourceKvStores[normalizedNewUrl] = it }
        val oldCanon = canonicalSourceKey(oldSourceUrl)
        val newCanon = canonicalSourceKey(normalizedNewUrl)
        if (oldCanon.isNotBlank() && newCanon.isNotBlank() && oldCanon != newCanon) {
            sourceUrlRedirects.remove(newCanon)
            for ((k, v) in sourceUrlRedirects.entries) {
                if (canonicalSourceKey(v) == oldCanon) {
                    sourceUrlRedirects[k] = normalizedNewUrl
                }
            }
            sourceUrlRedirects[oldCanon] = normalizedNewUrl
        }
        val oldCookies = if (oldSourceUrl.startsWith("http", ignoreCase = true)) {
            cookieStore.buildCookieHeader(oldSourceUrl).orEmpty()
        } else {
            ""
        }
        if (oldCookies.isNotBlank()) {
            cookieStore.setCookieHeaderString(normalizedNewUrl, oldCookies)
        }
        if (appContext != null &&
            com.squartor.reader.ui.screens.loadSavedNovelSourceUrl(appContext) == oldSourceUrl
        ) {
            com.squartor.reader.ui.screens.saveNovelSourceUrl(appContext, normalizedNewUrl)
        }
        persistLoginState()
        invalidateCachesForSource(oldSourceUrl)
        invalidateCachesForSource(normalizedNewUrl)
        return Result.success(updated)
    }

    fun moveSource(sourceUrl: String, delta: Int): Boolean {
        if (delta == 0) return false
        val cur = _sources.value
        val idx = cur.indexOfFirst { it.bookSourceUrl == sourceUrl }
        if (idx < 0) return false
        val target = (idx + delta).coerceIn(0, cur.lastIndex)
        if (target == idx) return false
        val reordered = cur.toMutableList()
        val moved = reordered.removeAt(idx)
        reordered.add(target, moved)
        val next = reordered.mapIndexed { orderIdx, src ->
            if (src.customOrder == orderIdx) src else src.copy(customOrder = orderIdx)
        }
        _sources.value = next
        persistSources(next)
        return true
    }

    fun clearSourceLoginState(sourceUrl: String) {
        savedLoginHeaders.remove(sourceUrl)
        savedLoginInfos.remove(sourceUrl)
        savedWebLocalStorage.remove(sourceUrl)
        if (sourceUrl.startsWith("http", ignoreCase = true)) {
            cookieStore.deleteCookies(sourceUrl)
        }
        persistLoginState()
        invalidateCachesForSource(sourceUrl)
    }

    fun clearAllSources() {
        _sources.value = emptyList()
        persistSources(emptyList())
        exploreKindsCache.clear()
        exploreCache.clear()
        detailsCache.clear()
    }

    /**
     * Exports all installed Legado light-novel sources (preserving user-edited mirror URLs,
     * enabled flags, and custom order), repository subscriptions, saved login/session state,
     * and domain cookies for WebDAV cloud sync.
     */
    fun exportCloudSyncSnapshot(): JSONObject {
        val root = JSONObject()
        val reposArr = JSONArray()
        _repoUrls.value.forEach { reposArr.put(it) }
        root.put("repoUrls", reposArr)

        val sourcesArr = JSONArray()
        _sources.value.forEach { sourcesArr.put(it.toPersistedJson()) }
        root.put("sources", sourcesArr)

        val loginStateObj = JSONObject()
        val headersObj = JSONObject()
        savedLoginHeaders.forEach { (k, v) -> if (v.isNotBlank()) headersObj.put(k, v) }
        val infosObj = JSONObject()
        savedLoginInfos.forEach { (srcUrl, map) ->
            if (map.isNotEmpty()) {
                val mObj = JSONObject()
                map.forEach { (fk, fv) -> mObj.put(fk, fv) }
                infosObj.put(srcUrl, mObj)
            }
        }
        val varsObj = JSONObject()
        sourceVariables.forEach { (k, v) -> if (v.isNotBlank()) varsObj.put(k, v) }
        val kvsObj = JSONObject()
        sourceKvStores.forEach { (srcUrl, map) ->
            if (map.isNotEmpty()) {
                val mObj = JSONObject()
                map.forEach { (fk, fv) -> mObj.put(fk, fv) }
                kvsObj.put(srcUrl, mObj)
            }
        }
        val redirectsObj = JSONObject()
        sourceUrlRedirects.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) redirectsObj.put(k, v) }
        val webStorageObj = JSONObject()
        savedWebLocalStorage.forEach { (srcUrl, map) ->
            if (map.isNotEmpty()) {
                val mObj = JSONObject()
                map.forEach { (fk, fv) -> if (fk.isNotBlank() && fv.isNotEmpty()) mObj.put(fk, fv) }
                if (mObj.length() > 0) webStorageObj.put(srcUrl, mObj)
            }
        }
        loginStateObj.put("headers", headersObj)
        loginStateObj.put("infos", infosObj)
        loginStateObj.put("vars", varsObj)
        loginStateObj.put("kvs", kvsObj)
        loginStateObj.put("redirects", redirectsObj)
        loginStateObj.put("webStorage", webStorageObj)
        root.put("loginState", loginStateObj)

        root.put("cookies", cookieStore.exportCookiesJson())
        return root
    }

    /**
     * Restores Legado light-novel sources, repository subscriptions, saved login/session state,
     * and domain cookies downloaded from WebDAV cloud sync.
     */
    fun importCloudSyncSnapshot(
        snapshot: JSONObject?,
        overwriteExisting: Boolean = true,
    ): Int {
        if (snapshot == null) return 0
        var changedCount = 0

        val reposArr = snapshot.optJSONArray("repoUrls")
        if (reposArr != null) {
            val mergedRepos = _repoUrls.value.toMutableList()
            var reposChanged = false
            for (i in 0 until reposArr.length()) {
                val u = reposArr.optString(i, "").trim()
                if (u.isNotEmpty() && !mergedRepos.contains(u)) {
                    mergedRepos.add(u)
                    reposChanged = true
                    changedCount++
                }
            }
            if (reposChanged) {
                _repoUrls.value = mergedRepos
                persistRepoUrls(mergedRepos)
            }
        }

        var loginChanged = false
        val loginObj = snapshot.optJSONObject("loginState")
        if (loginObj != null) {
            val headersObj = loginObj.optJSONObject("headers")
            if (headersObj != null) {
                val ks = headersObj.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    val v = headersObj.optString(k, "").trim()
                    if (k.isNotBlank() && v.isNotEmpty() && (overwriteExisting || !savedLoginHeaders.containsKey(k))) {
                        if (savedLoginHeaders[k] != v) {
                            savedLoginHeaders[k] = v
                            loginChanged = true
                            changedCount++
                        }
                    }
                }
            }
            val infosObj = loginObj.optJSONObject("infos")
            if (infosObj != null) {
                val ks = infosObj.keys()
                while (ks.hasNext()) {
                    val srcUrl = ks.next()
                    val mapObj = infosObj.optJSONObject(srcUrl) ?: continue
                    val targetMap = savedLoginInfos.getOrPut(srcUrl) { ConcurrentHashMap() }
                    val fks = mapObj.keys()
                    while (fks.hasNext()) {
                        val fk = fks.next()
                        val fv = mapObj.optString(fk, "")
                        if (fk.isNotBlank() && (overwriteExisting || !targetMap.containsKey(fk))) {
                            if (targetMap[fk] != fv) {
                                targetMap[fk] = fv
                                loginChanged = true
                                changedCount++
                            }
                        }
                    }
                }
            }
            val varsObj = loginObj.optJSONObject("vars")
            if (varsObj != null) {
                val ks = varsObj.keys()
                while (ks.hasNext()) {
                    val srcUrl = ks.next()
                    val v = varsObj.optString(srcUrl, "")
                    if (srcUrl.isNotBlank() && v.isNotEmpty() && (overwriteExisting || !sourceVariables.containsKey(srcUrl))) {
                        if (sourceVariables[srcUrl] != v) {
                            sourceVariables[srcUrl] = v
                            loginChanged = true
                            changedCount++
                        }
                    }
                }
            }
            val kvsObj = loginObj.optJSONObject("kvs")
            if (kvsObj != null) {
                val ks = kvsObj.keys()
                while (ks.hasNext()) {
                    val srcUrl = ks.next()
                    val mapObj = kvsObj.optJSONObject(srcUrl) ?: continue
                    val targetMap = sourceKvStores.getOrPut(srcUrl) { ConcurrentHashMap() }
                    val fks = mapObj.keys()
                    while (fks.hasNext()) {
                        val fk = fks.next()
                        val fv = mapObj.optString(fk, "")
                        if (fk.isNotBlank() && (overwriteExisting || !targetMap.containsKey(fk))) {
                            if (targetMap[fk] != fv) {
                                targetMap[fk] = fv
                                loginChanged = true
                                changedCount++
                            }
                        }
                    }
                }
            }
            val redirectsObj = loginObj.optJSONObject("redirects")
            if (redirectsObj != null) {
                val ks = redirectsObj.keys()
                while (ks.hasNext()) {
                    val oldKey = ks.next()
                    val newUrl = redirectsObj.optString(oldKey, "").trim()
                    if (oldKey.isNotBlank() && newUrl.isNotBlank() && (overwriteExisting || !sourceUrlRedirects.containsKey(oldKey))) {
                        if (sourceUrlRedirects[oldKey] != newUrl) {
                            sourceUrlRedirects[oldKey] = newUrl
                            loginChanged = true
                            changedCount++
                        }
                    }
                }
            }
            val webStorageObj = loginObj.optJSONObject("webStorage")
            if (webStorageObj != null) {
                val ks = webStorageObj.keys()
                while (ks.hasNext()) {
                    val srcUrl = ks.next()
                    val mapObj = webStorageObj.optJSONObject(srcUrl) ?: continue
                    val targetMap = savedWebLocalStorage.getOrPut(srcUrl) { ConcurrentHashMap() }
                    val fks = mapObj.keys()
                    while (fks.hasNext()) {
                        val fk = fks.next()
                        val fv = mapObj.optString(fk, "")
                        if (fk.isNotBlank() && fv.isNotEmpty() && (overwriteExisting || !targetMap.containsKey(fk))) {
                            if (targetMap[fk] != fv) {
                                targetMap[fk] = fv
                                loginChanged = true
                                changedCount++
                            }
                        }
                    }
                }
            }
        }
        val cookiesChanged = cookieStore.mergeCookiesJson(snapshot.optJSONArray("cookies"), overwriteExisting)
        changedCount += cookiesChanged
        if (loginChanged) {
            persistLoginState()
        }

        val sourcesArr = snapshot.optJSONArray("sources")
        if (sourcesArr != null && sourcesArr.length() > 0) {
            val merged = _sources.value.toMutableList()
            var sourcesChanged = false
            for (i in 0 until sourcesArr.length()) {
                val o = sourcesArr.optJSONObject(i) ?: continue
                val incoming = LegadoBookSource.fromJson(o) ?: continue
                val incomingCanon = canonicalSourceKey(incoming.bookSourceUrl)
                val incomingSld = extractRegistrableSld(incoming.bookSourceUrl)
                val existingIdx = merged.indexOfFirst { cur ->
                    cur.bookSourceUrl == incoming.bookSourceUrl ||
                        (incomingCanon.isNotBlank() && canonicalSourceKey(cur.bookSourceUrl) == incomingCanon) ||
                        (
                            incomingSld != null &&
                                extractRegistrableSld(cur.bookSourceUrl) == incomingSld &&
                                cur.bookSourceName.trim().equals(incoming.bookSourceName.trim(), ignoreCase = true)
                            )
                }
                if (existingIdx >= 0) {
                    if (overwriteExisting && merged[existingIdx] != incoming) {
                        merged[existingIdx] = incoming
                        sourcesChanged = true
                        changedCount++
                    }
                } else {
                    merged.add(incoming)
                    sourcesChanged = true
                    changedCount++
                }
            }
            if (sourcesChanged) {
                _sources.value = merged
                persistSources(merged)
                clearMemoryCaches()
            }
        } else if (loginChanged || cookiesChanged > 0) {
            clearMemoryCaches()
        }
        return changedCount
    }

    fun addRepoUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        val next = (_repoUrls.value.filterNot { it == trimmed } + trimmed)
        _repoUrls.value = next
        persistRepoUrls(next)
    }

    fun removeRepoUrl(url: String) {
        val next = _repoUrls.value.filterNot { it == url }
        _repoUrls.value = next
        persistRepoUrls(next)
    }

    private fun rewriteRawJsonSourceUrl(src: LegadoBookSource, targetUrl: String): String {
        if (src.bookSourceUrl == targetUrl) return src.rawJson
        return runCatching {
            val obj = if (src.rawJson.isNotBlank()) JSONObject(src.rawJson) else src.toPersistedJson()
            obj.put("bookSourceUrl", targetUrl)
            obj.toString()
        }.getOrElse { src.rawJson }
    }

    private fun normalizeRuleContentForDiff(src: LegadoBookSource): String = runCatching {
        val obj = if (src.rawJson.isNotBlank()) JSONObject(src.rawJson) else src.toPersistedJson()
        obj.remove("bookSourceUrl")
        obj.remove("enabled")
        obj.remove("lastUpdateTime")
        obj.toString()
    }.getOrElse { src.rawJson }

    /**
     * Imports one or more Legado JSON book sources from raw JSON text (single object or JSON array).
     * Only text/light-novel sources (`bookSourceType == 0`) are accepted; duplicates merge by
     * canonical host+path (ignoring `http://` vs `https://` and trailing slash) while preserving
     * any existing HTTPS upgrade & saved login state.
     */
    suspend fun importSourcesFromJsonText(jsonText: String): Int =
        importSourcesFromJsonTextDetailed(jsonText).first

    private suspend fun importSourcesFromJsonTextDetailed(jsonText: String): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val trimmed = jsonText.trim().removePrefix("\uFEFF")
        if (trimmed.isEmpty()) throw IllegalArgumentException("JSON 内容为空")
        val parsed = ArrayList<LegadoBookSource>()
        when {
            trimmed.startsWith("[") -> {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val src = LegadoBookSource.fromJson(obj) ?: continue
                    if (src.bookSourceType == 0) parsed.add(src)
                }
            }
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                val src = LegadoBookSource.fromJson(obj)
                    ?: throw IllegalArgumentException("不是有效的 Legado 书源 JSON")
                if (src.bookSourceType == 0) parsed.add(src)
            }
            else -> throw IllegalArgumentException("仅支持 Legado JSON 对象或数组格式")
        }
        if (parsed.isEmpty()) {
            throw IllegalArgumentException("未找到可用的文字/轻小说书源（bookSourceType = 0）")
        }
        val mergedByCanonical = linkedMapOf<String, LegadoBookSource>()
        _sources.value.forEach { mergedByCanonical[canonicalSourceKey(it.bookSourceUrl)] = it }
        var changedCount = 0
        val touchedUrls = ArrayList<String>(parsed.size)
        fun extractHostStem(rawUrl: String): String {
            val host = runCatching { java.net.URI(rawUrl.trim()).host.orEmpty().lowercase(java.util.Locale.ROOT) }
                .getOrDefault("")
                .removePrefix("www.")
                .removePrefix("m.")
            if (host.isBlank()) return ""
            val parts = host.split('.').filter { it.isNotBlank() }
            return when {
                parts.size >= 2 -> parts[parts.size - 2]
                parts.size == 1 -> parts[0]
                else -> ""
            }
        }
        parsed.forEach { incoming ->
            val key = canonicalSourceKey(incoming.bookSourceUrl)
            val redirectedKey = sourceUrlRedirects[key]?.let { canonicalSourceKey(it) }
            val incomingNameNorm = incoming.bookSourceName.trim().lowercase(java.util.Locale.ROOT)
            val incomingStem = extractHostStem(incoming.bookSourceUrl)
            val matchedKey = when {
                mergedByCanonical.containsKey(key) -> key
                !redirectedKey.isNullOrBlank() && mergedByCanonical.containsKey(redirectedKey) -> redirectedKey
                incomingNameNorm.isNotBlank() && incomingStem.length >= 3 -> {
                    mergedByCanonical.entries.firstOrNull { (_, cand) ->
                        cand.bookSourceName.trim().lowercase(java.util.Locale.ROOT) == incomingNameNorm &&
                            extractHostStem(cand.bookSourceUrl) == incomingStem
                    }?.key
                }
                else -> null
            }
            val existing = matchedKey?.let { mergedByCanonical[it] }
            if (existing != null) {
                val resolvedMatchedKey = matchedKey!!
                val migratedMirror = resolvedMatchedKey != key
                val preserveExistingUrl = migratedMirror || (
                    existing.bookSourceUrl != incoming.bookSourceUrl && (
                        hasSavedLoginState(existing.bookSourceUrl) ||
                            (existing.bookSourceUrl.startsWith("https://", ignoreCase = true) &&
                                incoming.bookSourceUrl.startsWith("http://", ignoreCase = true))
                        )
                    )
                val resolvedUrl = if (preserveExistingUrl) existing.bookSourceUrl else incoming.bookSourceUrl
                val merged = if (migratedMirror && incoming.rawJson.isNotBlank()) {
                    runCatching {
                        val baseObj = JSONObject(incoming.rawJson)
                        val hostRewritten = rewriteMirrorHostInSourceJson(
                            sourceObj = baseObj,
                            oldSourceUrl = incoming.bookSourceUrl,
                            newSourceUrl = resolvedUrl,
                        )
                        val (siblingRewritten, _) = rewriteSiblingMirrorsInSourceJson(
                            sourceObj = hostRewritten,
                            targetSourceUrl = resolvedUrl,
                        )
                        siblingRewritten.put("bookSourceUrl", resolvedUrl)
                        LegadoBookSource.fromJson(siblingRewritten)?.copy(
                            bookSourceUrl = resolvedUrl,
                            enabled = existing.enabled,
                            enabledExplore = existing.enabledExplore,
                            customOrder = existing.customOrder,
                            rawJson = siblingRewritten.toString(),
                        )
                    }.getOrNull()
                } else {
                    null
                } ?: incoming.copy(
                    bookSourceUrl = resolvedUrl,
                    enabled = existing.enabled,
                    enabledExplore = existing.enabledExplore,
                    customOrder = existing.customOrder,
                    rawJson = rewriteRawJsonSourceUrl(incoming, resolvedUrl),
                )
                if (normalizeRuleContentForDiff(existing) != normalizeRuleContentForDiff(merged) ||
                    existing.bookSourceUrl != merged.bookSourceUrl
                ) {
                    changedCount++
                }
                mergedByCanonical[resolvedMatchedKey] = merged
                touchedUrls.add(resolvedUrl)
            } else {
                mergedByCanonical[key] = incoming
                changedCount++
                touchedUrls.add(incoming.bookSourceUrl)
            }
        }
        val nextList = mergedByCanonical.values.toList()
        _sources.value = nextList
        persistSources(nextList)
        touchedUrls.forEach { exploreKindsCache.remove(it) }
        parsed.size to changedCount
    }

    suspend fun importSourcesFromUrl(url: String): Int = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        require(trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            "请输入有效的 http/https 书源订阅链接"
        }
        val headers = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36",
        )
        val resp = httpClient.execute("GET", trimmed, headers, null)
        if (resp.status !in 200..299 || resp.bodyBytes.isEmpty()) {
            throw IllegalStateException("拉取轻小说书源失败 (HTTP ${resp.status})")
        }
        val body = LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers)
        val count = importSourcesFromJsonText(body)
        addRepoUrl(trimmed)
        count
    }

    /**
     * Re-syncs a subscribed Legado JSON URL and returns the number of sources that were newly
     * added or actually had rule changes (0 when everything is already up to date).
     */
    suspend fun syncSourcesFromUrl(url: String): Int = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        require(trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            "请输入有效的 http/https 书源订阅链接"
        }
        val headers = mapOf(
            "Accept" to "application/json, text/plain, */*",
            "User-Agent" to "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36",
        )
        val resp = httpClient.execute("GET", trimmed, headers, null)
        if (resp.status !in 200..299 || resp.bodyBytes.isEmpty()) {
            throw IllegalStateException("拉取轻小说书源失败 (HTTP ${resp.status})")
        }
        val body = LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers)
        val (_, changed) = importSourcesFromJsonTextDetailed(body)
        addRepoUrl(trimmed)
        changed
    }

    fun peekCachedExploreKinds(sourceUrl: String): List<LegadoExploreKind>? {
        val src = findSource(sourceUrl) ?: return null
        if (!src.hasDynamicExplore) return src.exploreKinds
        val cached = exploreKindsCache[sourceUrl] ?: return null
        if (cached.isEmpty() || cached.all { LegadoBookSource.isAccountExploreKind(it) }) return null
        return cached
    }

    suspend fun resolveExploreKindsWithStatus(
        sourceUrl: String,
        forceRefresh: Boolean = false,
    ): LegadoExploreKindsResult = withContext(Dispatchers.IO) {
        val src = findSource(sourceUrl)
            ?: return@withContext LegadoExploreKindsResult(emptyList(), error = "书源不存在")
        if (!src.hasDynamicExplore) {
            return@withContext LegadoExploreKindsResult(src.exploreKinds)
        }
        if (forceRefresh) {
            exploreKindsCache.remove(sourceUrl)
        } else {
            peekCachedExploreKinds(sourceUrl)?.let { cached ->
                return@withContext LegadoExploreKindsResult(cached)
            }
        }
        ensureFreshCredentialsBeforeRequest(src)
        suspend fun runKindsOnce(): LegadoExploreKindsResult {
            val sourceHeaders = effectiveSourceHeaders(src)
            val trace = LegadoJsHttpTrace()
            return runCatching {
                LegadoRuleEngine.evalExploreKindsWithStatus(
                    source = src,
                    jsCtx = jsContextFor(
                        src = src,
                        sourceHeaders = sourceHeaders,
                        connectTimeoutMs = 12_000,
                        readTimeoutMs = 18_000,
                        httpTrace = trace,
                    ),
                    hasSavedLogin = hasSavedLoginState(sourceUrl),
                )
            }.getOrElse { err ->
                LegadoExploreKindsResult(
                    kinds = emptyList(),
                    error = err.message ?: "获取发现分类失败",
                    requiresLogin = src.hasLoginConfig && !hasSavedLoginState(sourceUrl),
                )
            }
        }
        var res = runKindsOnce()
        val isCloudflare403 = res.error?.contains("403") == true ||
            res.error?.contains("Cloudflare", ignoreCase = true) == true
        val kindsHitAuthError = res.kinds.isEmpty() && (
            res.requiresLogin ||
                res.error?.contains("401") == true ||
                res.error?.contains("登录") == true
            )
        if (isCloudflare403 && tryPassiveCookieManagerSync(src)) {
            res = runKindsOnce()
        } else if (!isCloudflare403 && kindsHitAuthError && trySilentRefreshCredentials(src, forceWebView = true)) {
            res = runKindsOnce()
        }
        val canCache = res.error == null &&
            res.kinds.isNotEmpty() &&
            !res.kinds.all { LegadoBookSource.isAccountExploreKind(it) }
        if (canCache) {
            exploreKindsCache[sourceUrl] = res.kinds
        }
        res
    }

    suspend fun resolveExploreKinds(
        sourceUrl: String,
        forceRefresh: Boolean = false,
    ): List<LegadoExploreKind> = resolveExploreKindsWithStatus(sourceUrl, forceRefresh).kinds

    fun peekCachedExplore(sourceUrl: String, kindUrl: String, page: Int): OnlineNovelSearchResult? =
        exploreCache["$sourceUrl::$kindUrl::$page"]

    suspend fun loadExplore(
        sourceUrl: String,
        kind: LegadoExploreKind,
        page: Int = 1,
        forceRefresh: Boolean = false,
    ): OnlineNovelSearchResult = withContext(Dispatchers.IO) {
        val cacheKey = "$sourceUrl::${kind.url}::$page"
        if (!forceRefresh) {
            exploreCache[cacheKey]?.let { return@withContext it }
        }
        val src = findSource(sourceUrl)
            ?: return@withContext OnlineNovelSearchResult(sourceUrl, sourceUrl, emptyList(), false, "书源不存在")
        val rule = src.ruleExplore ?: src.ruleSearch
            ?: return@withContext OnlineNovelSearchResult(src.bookSourceUrl, src.bookSourceName, emptyList(), false, "该书源未配置发现规则")
        try {
            ensureFreshCredentialsBeforeRequest(src)
            var refreshedAuth = false
            while (true) {
                val sourceHeaders = effectiveSourceHeaders(src)
                val jsCtx = jsContextFor(src, sourceHeaders, page = page)
                val req = LegadoRuleEngine.buildRequestSpecAsync(
                    rawTemplate = kind.url,
                    baseUrl = src.bookSourceUrl,
                    sourceHeaders = sourceHeaders,
                    page = page,
                    jsCtx = jsCtx,
                )
                val targetExploreUrl = rewriteSiblingMirrorHostInText(req.url, src.bookSourceUrl)
                val t0 = System.currentTimeMillis()
                val resp = executeWithRateLimitRetry(req.method, targetExploreUrl, req.headers, req.body)
                logNovelNet("explore host=${extractHttpHost(targetExploreUrl)} page=$page status=${resp.status} ms=${System.currentTimeMillis() - t0}")
                if (resp.status == 401 && !refreshedAuth && trySilentRefreshCredentials(src, forceWebView = true)) {
                    refreshedAuth = true
                    continue
                }
                if (resp.status == 403 && !refreshedAuth && tryPassiveCookieManagerSync(src)) {
                    refreshedAuth = true
                    continue
                }
                if (resp.status !in 200..299) {
                    val errBody = runCatching { LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers, req.charset) }.getOrDefault("")
                    val errText = formatHttpFailureMessage(resp.status, resp.headers, errBody, "加载发现页失败")
                    return@withContext OnlineNovelSearchResult(src.bookSourceUrl, src.bookSourceName, emptyList(), false, errText)
                }
                val resolvedExploreUrl = resp.finalUrl.ifBlank { targetExploreUrl }
                val body = LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers, req.charset)
                val novels = parseNovelList(src, body, rule, resolvedExploreUrl, jsCtx)
                if (novels.isEmpty() && (
                    LegadoRuleEngine.isLoginRedirectUrl(req.url, resp.finalUrl) ||
                        LegadoRuleEngine.isLoginRequiredBody(resp.status, body)
                    )
                ) {
                    if (!refreshedAuth && trySilentRefreshCredentials(src, forceWebView = true)) {
                        refreshedAuth = true
                        continue
                    }
                    return@withContext OnlineNovelSearchResult(
                        sourceUrl = src.bookSourceUrl,
                        sourceName = src.bookSourceName,
                        novels = emptyList(),
                        hasMore = false,
                        error = "该书源需要先登录账号（或当前登录态已失效），请登录 / 同步 Cookie 后重试",
                    )
                }
                val res = OnlineNovelSearchResult(
                    sourceUrl = src.bookSourceUrl,
                    sourceName = src.bookSourceName,
                    novels = novels,
                    hasMore = computeHasMore(kind.url, req.url, body, page, novels.size),
                    error = null,
                )
                if (novels.isNotEmpty()) {
                    exploreCache[cacheKey] = res
                }
                return@withContext res
            }
            @Suppress("UNREACHABLE_CODE")
            OnlineNovelSearchResult(src.bookSourceUrl, src.bookSourceName, emptyList(), false, "未知错误")
        } catch (t: Throwable) {
            logNovelNet("explore err host=${extractHttpHost(src.bookSourceUrl)} err=${t.javaClass.simpleName}:${t.message?.take(120)}")
            OnlineNovelSearchResult(src.bookSourceUrl, src.bookSourceName, emptyList(), false, t.message ?: t.javaClass.simpleName)
        }
    }

    private suspend fun executeSearchOnce(
        src: LegadoBookSource,
        rule: LegadoBookListRule,
        sourceHeaders: Map<String, String>,
        cleanKey: String,
        page: Int,
        searchUrlOverride: String? = null,
    ): OnlineNovelSearchResult {
        val searchConnectTimeoutMs = 10_000
        val searchReadTimeoutMs = 15_000
        val t0 = System.currentTimeMillis()
        val effectiveSearchTemplate = searchUrlOverride?.takeIf { it.isNotBlank() } ?: src.searchUrl
        val jsCtx = jsContextFor(
            src = src,
            sourceHeaders = sourceHeaders,
            key = cleanKey,
            page = page,
            connectTimeoutMs = searchConnectTimeoutMs,
            readTimeoutMs = searchReadTimeoutMs,
        )
        val req = LegadoRuleEngine.buildRequestSpecAsync(
            rawTemplate = effectiveSearchTemplate,
            baseUrl = src.bookSourceUrl,
            sourceHeaders = sourceHeaders,
            key = cleanKey,
            page = page,
            jsCtx = jsCtx,
        )
        val targetSearchUrl = rewriteSiblingMirrorHostInText(req.url, src.bookSourceUrl)
        val searchPath = runCatching { java.net.URL(targetSearchUrl).file }.getOrDefault("")
        logNovelNet("search start method=${req.method} host=${extractHttpHost(targetSearchUrl)} path=$searchPath page=$page hasBody=${req.body != null}")
        val resp = executeWithRateLimitRetry(
            method = req.method,
            url = targetSearchUrl,
            headers = req.headers,
            body = req.body,
            maxAttempts = 2,
            connectTimeoutMs = searchConnectTimeoutMs,
            readTimeoutMs = searchReadTimeoutMs,
        )
        if (resp.status !in 200..299) {
            val errBody = runCatching { LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers, req.charset) }.getOrDefault("")
            logNovelNet("search host=${extractHttpHost(targetSearchUrl)} page=$page status=${resp.status} ms=${System.currentTimeMillis() - t0}")
            return OnlineNovelSearchResult(
                sourceUrl = src.bookSourceUrl,
                sourceName = src.bookSourceName,
                novels = emptyList(),
                hasMore = false,
                error = formatHttpFailureMessage(resp.status, resp.headers, errBody, "搜索失败"),
            )
        }
        val resolvedSearchUrl = resp.finalUrl.ifBlank { targetSearchUrl }
        val body = LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers, req.charset)
        val novels = parseNovelList(src, body, rule, resolvedSearchUrl, jsCtx)
        logNovelNet("search host=${extractHttpHost(resolvedSearchUrl)} page=$page status=${resp.status} count=${novels.size} ms=${System.currentTimeMillis() - t0}")
        if (novels.isEmpty() && (
            LegadoRuleEngine.isLoginRedirectUrl(req.url, resp.finalUrl) ||
                LegadoRuleEngine.isLoginRequiredBody(resp.status, body)
            )
        ) {
            return OnlineNovelSearchResult(
                sourceUrl = src.bookSourceUrl,
                sourceName = src.bookSourceName,
                novels = emptyList(),
                hasMore = false,
                error = "该书源需要先登录账号（或当前登录态已失效），请登录 / 同步 Cookie 后重试",
            )
        }
        return OnlineNovelSearchResult(
            sourceUrl = src.bookSourceUrl,
            sourceName = src.bookSourceName,
            novels = novels,
            hasMore = computeHasMore(effectiveSearchTemplate, req.url, body, page, novels.size),
            error = null,
        )
    }

    suspend fun searchSource(
        sourceUrl: String,
        keyword: String,
        page: Int = 1,
        searchUrlOverride: String? = null,
    ): OnlineNovelSearchResult = withContext(Dispatchers.IO) {
        val src = findSource(sourceUrl)
            ?: return@withContext OnlineNovelSearchResult(sourceUrl, sourceUrl, emptyList(), false, "书源不存在")
        val rule = src.ruleSearch
            ?: return@withContext OnlineNovelSearchResult(src.bookSourceUrl, src.bookSourceName, emptyList(), false, "该书源不支持搜索")
        if (src.searchUrl.isBlank()) {
            return@withContext OnlineNovelSearchResult(src.bookSourceUrl, src.bookSourceName, emptyList(), false, "未配置 searchUrl")
        }
        try {
            ensureFreshCredentialsBeforeRequest(src)
            var sourceHeaders = effectiveSourceHeaders(src)
            val cleanKey = keyword.trim()
            val fallbackMapKey = "${src.bookSourceUrl}::$cleanKey::${searchUrlOverride.orEmpty()}"
            val effectiveKey = if (page > 1) searchFallbackKeys[fallbackMapKey] ?: cleanKey else cleanKey
            val primaryStartMs = System.currentTimeMillis()
            var primary = executeSearchOnce(src, rule, sourceHeaders, effectiveKey, page, searchUrlOverride)
            val searchHit403 = primary.novels.isEmpty() && primary.error?.contains("403") == true
            if (searchHit403 && tryPassiveCookieManagerSync(src)) {
                sourceHeaders = effectiveSourceHeaders(src)
                primary = executeSearchOnce(src, rule, sourceHeaders, effectiveKey, page, searchUrlOverride)
            }
            val searchHitAuthError = primary.novels.isEmpty() && (
                primary.error?.contains("401") == true ||
                    primary.error?.contains("登录") == true
                )
            if (!searchHit403 && searchHitAuthError && trySilentRefreshCredentials(src, forceWebView = true)) {
                sourceHeaders = effectiveSourceHeaders(src)
                primary = executeSearchOnce(src, rule, sourceHeaders, effectiveKey, page, searchUrlOverride)
            }
            val primaryElapsedMs = System.currentTimeMillis() - primaryStartMs
            // Only issue a secondary Simplified/Traditional variant request when the primary
            // search returned quickly (<7s) so slow sources never double past the 30s budget.
            if (page == 1 &&
                primary.error == null &&
                primary.novels.size < 5 &&
                cleanKey.isNotEmpty() &&
                primaryElapsedMs < 7_000L
            ) {
                val simplified = TraditionalSimplifiedConverter.toSimplified(cleanKey)
                val traditional = TraditionalSimplifiedConverter.toTraditional(cleanKey)
                val altKey = when {
                    simplified != cleanKey -> simplified
                    primary.novels.isEmpty() && traditional != cleanKey -> traditional
                    else -> null
                }
                if (altKey != null) {
                    val alt = runCatching {
                        executeSearchOnce(src, rule, sourceHeaders, altKey, page = 1, searchUrlOverride = searchUrlOverride)
                    }.getOrNull()
                    if (alt != null && alt.error == null && alt.novels.isNotEmpty()) {
                        if (alt.novels.size > primary.novels.size) {
                            if (searchFallbackKeys.size > 64) searchFallbackKeys.clear()
                            searchFallbackKeys[fallbackMapKey] = altKey
                        }
                        val seen = primary.novels.mapTo(HashSet()) { it.bookUrl }
                        val merged = primary.novels + alt.novels.filter { seen.add(it.bookUrl) }
                        return@withContext primary.copy(
                            novels = merged,
                            hasMore = primary.hasMore || alt.hasMore,
                        )
                    }
                }
            }
            primary
        } catch (t: Throwable) {
            logNovelNet("search err host=${extractHttpHost(src.bookSourceUrl)} err=${t.javaClass.simpleName}:${t.message?.take(120)}")
            OnlineNovelSearchResult(src.bookSourceUrl, src.bookSourceName, emptyList(), false, t.message ?: t.javaClass.simpleName)
        }
    }

    private suspend fun parseNovelList(
        src: LegadoBookSource,
        body: String,
        rule: LegadoBookListRule,
        responseUrl: String,
        jsCtx: LegadoJsContext,
    ): List<OnlineNovelSummary> {
        val items = LegadoRuleEngine.evalList(body, rule.bookList, responseUrl, jsCtx = jsCtx)
        val seenUrls = HashSet<String>()
        val out = ArrayList<OnlineNovelSummary>(items.size)
        for (item in items) {
            val title = LegadoRuleEngine.evalString(item, rule.name, responseUrl, jsCtx = jsCtx)
                .replace(Regex("\\s+"), " ")
                .trim()
            if (title.isEmpty()) continue
            val bookUrl = LegadoRuleEngine.evalString(item, rule.bookUrl, responseUrl, isUrl = true, jsCtx = jsCtx)
                .ifBlank { responseUrl }
            val dedupeKey = "$bookUrl::$title"
            if (!seenUrls.add(dedupeKey)) continue
            val author = LegadoRuleEngine.evalString(item, rule.author, responseUrl, jsCtx = jsCtx)
                .removePrefix("作者：").removePrefix("作者:").trim()
            val coverUrl = LegadoRuleEngine.evalString(item, rule.coverUrl, responseUrl, isUrl = true, jsCtx = jsCtx)
            val rawIntro = LegadoRuleEngine.evalString(item, rule.intro, responseUrl, jsCtx = jsCtx)
            val rawTags = LegadoRuleEngine.evalStringList(item, rule.kind, responseUrl, jsCtx = jsCtx)
            val lastChapter = LegadoRuleEngine.evalString(item, rule.lastChapter, responseUrl, jsCtx = jsCtx)
                .removePrefix("最新章节：").removePrefix("最新章节:").removePrefix("最新：").removePrefix("最新:").trim()
            val rawWordCount = LegadoRuleEngine.evalString(item, rule.wordCount, responseUrl, jsCtx = jsCtx)
            val normalized = normalizeLegadoMetadata(
                rawIntro = rawIntro,
                rawTags = rawTags,
                rawWordCount = rawWordCount,
                maxTags = 16,
            )
            out.add(
                OnlineNovelSummary(
                    sourceUrl = src.bookSourceUrl,
                    sourceName = src.bookSourceName,
                    bookUrl = bookUrl,
                    title = title,
                    author = author,
                    coverUrl = coverUrl,
                    intro = normalized.intro,
                    tags = normalized.tags,
                    lastChapter = lastChapter,
                    wordCount = normalized.wordCount,
                    updateDate = normalized.updateDate,
                ),
            )
        }
        return out
    }

    fun peekCachedDetails(sourceUrl: String, bookUrl: String): OnlineNovelDetails? =
        detailsCache["$sourceUrl::$bookUrl"]

    suspend fun loadNovelDetails(
        sourceUrl: String,
        bookUrl: String,
        fallbackSummary: OnlineNovelSummary? = null,
        forceRefresh: Boolean = false,
    ): OnlineNovelDetails = withContext(Dispatchers.IO) {
        val cacheKey = "$sourceUrl::$bookUrl"
        if (!forceRefresh) {
            detailsCache[cacheKey]?.let { return@withContext it }
        }
        val src = findSource(sourceUrl, fallbackSourceName = fallbackSummary?.sourceName)
            ?: throw IllegalStateException("找不到对应轻小说书源")
        val effectiveBookUrl = rewriteUrlIfSourceRedirected(sourceUrl, src, bookUrl)
        ensureFreshCredentialsBeforeRequest(src)
        var sourceHeaders = effectiveSourceHeaders(src)
        var infoReq = LegadoRuleEngine.buildRequestSpecAsync(
            rawTemplate = effectiveBookUrl,
            baseUrl = src.bookSourceUrl,
            sourceHeaders = sourceHeaders,
            jsCtx = jsContextFor(src, sourceHeaders, bookUrl = effectiveBookUrl, bookName = fallbackSummary?.title.orEmpty()),
        )
        var targetInfoUrl = rewriteSiblingMirrorHostInText(infoReq.url, src.bookSourceUrl)
        val detailStartMs = System.currentTimeMillis()
        var infoResp = executeWithRateLimitRetry(infoReq.method, targetInfoUrl, infoReq.headers, infoReq.body)
        if ((infoResp.status == 401 && trySilentRefreshCredentials(src, forceWebView = true)) ||
            (infoResp.status == 403 && tryPassiveCookieManagerSync(src))
        ) {
            sourceHeaders = effectiveSourceHeaders(src)
            infoReq = LegadoRuleEngine.buildRequestSpecAsync(
                rawTemplate = effectiveBookUrl,
                baseUrl = src.bookSourceUrl,
                sourceHeaders = sourceHeaders,
                jsCtx = jsContextFor(src, sourceHeaders, bookUrl = effectiveBookUrl, bookName = fallbackSummary?.title.orEmpty()),
            )
            targetInfoUrl = rewriteSiblingMirrorHostInText(infoReq.url, src.bookSourceUrl)
            infoResp = executeWithRateLimitRetry(infoReq.method, targetInfoUrl, infoReq.headers, infoReq.body)
        }
        logNovelNet("detail host=${extractHttpHost(targetInfoUrl)} status=${infoResp.status} ms=${System.currentTimeMillis() - detailStartMs}")
        if (infoResp.status !in 200..299) {
            val errBody = runCatching { LegadoRuleEngine.decodeResponseText(infoResp.bodyBytes, infoResp.headers, infoReq.charset) }.getOrDefault("")
            val detailErr = formatHttpFailureMessage(infoResp.status, infoResp.headers, errBody, "加载详情页失败")
            throw IllegalStateException(detailErr)
        }
        val resolvedInfoUrl = infoResp.finalUrl.ifBlank { targetInfoUrl }
        val infoBody = LegadoRuleEngine.decodeResponseText(infoResp.bodyBytes, infoResp.headers, infoReq.charset)
        val infoJsCtx = jsContextFor(
            src = src,
            sourceHeaders = sourceHeaders,
            bookUrl = resolvedInfoUrl,
            bookName = fallbackSummary?.title.orEmpty(),
        )
        val infoRule = src.ruleBookInfo
        // Standard Legado 3.x: `ruleBookInfo.init` returns a body string (e.g. `JSON.stringify(result)`)
        // so downstream `@js:` rules like `const $ = JSON.parse(result)` receive a String while JSONPath
        // rules (`$.xxx`) and `ruleToc.chapterList` (`$.toc`) still parse JSON transparently via `toJsonValue`.
        val infoCtx: Any = if (infoRule != null && infoRule.init.isNotBlank()) {
            when (val rawInit = LegadoRuleEngine.evalList(infoBody, infoRule.init, resolvedInfoUrl, jsCtx = infoJsCtx).firstOrNull()) {
                is JSONObject -> rawInit.toString()
                is JSONArray -> rawInit.toString()
                null -> infoBody
                else -> rawInit
            }
        } else {
            infoBody
        }
        val resolvedTitle = infoRule?.name?.takeIf { it.isNotBlank() }?.let {
            LegadoRuleEngine.evalString(infoCtx, it, resolvedInfoUrl, jsCtx = infoJsCtx)
        }.orEmpty().ifBlank { fallbackSummary?.title.orEmpty() }.ifBlank { "未命名轻小说" }
        val resolvedAuthor = infoRule?.author?.takeIf { it.isNotBlank() }?.let {
            LegadoRuleEngine.evalString(infoCtx, it, resolvedInfoUrl, jsCtx = infoJsCtx)
                .removePrefix("作者：").removePrefix("作者:").trim()
        }.orEmpty().ifBlank { fallbackSummary?.author.orEmpty() }
        val rawDetailIntro = infoRule?.intro?.takeIf { it.isNotBlank() }?.let {
            LegadoRuleEngine.evalString(infoCtx, it, resolvedInfoUrl, jsCtx = infoJsCtx)
        }.orEmpty().ifBlank { fallbackSummary?.intro.orEmpty() }
        val resolvedCover = infoRule?.coverUrl?.takeIf { it.isNotBlank() }?.let {
            LegadoRuleEngine.evalString(infoCtx, it, resolvedInfoUrl, isUrl = true, jsCtx = infoJsCtx)
        }.orEmpty().ifBlank { fallbackSummary?.coverUrl.orEmpty() }
        val resolvedLast = infoRule?.lastChapter?.takeIf { it.isNotBlank() }?.let {
            LegadoRuleEngine.evalString(infoCtx, it, resolvedInfoUrl, jsCtx = infoJsCtx)
                .removePrefix("最新章节：").removePrefix("最新章节:").removePrefix("最新：").removePrefix("最新:").trim()
        }.orEmpty().ifBlank { fallbackSummary?.lastChapter.orEmpty() }
        val rawDetailTags = infoRule?.kind?.takeIf { it.isNotBlank() }?.let {
            LegadoRuleEngine.evalStringList(infoCtx, it, resolvedInfoUrl, jsCtx = infoJsCtx)
        }.orEmpty().ifEmpty { fallbackSummary?.tags.orEmpty() }
        val rawDetailWordCount = infoRule?.wordCount?.takeIf { it.isNotBlank() }?.let {
            LegadoRuleEngine.evalString(infoCtx, it, resolvedInfoUrl, jsCtx = infoJsCtx)
        }.orEmpty().ifBlank { fallbackSummary?.wordCount.orEmpty() }
        val normalizedDetail = normalizeLegadoMetadata(
            rawIntro = rawDetailIntro,
            rawTags = rawDetailTags,
            rawWordCount = rawDetailWordCount,
            maxTags = 18,
        )
        val resolvedIntro = normalizedDetail.intro
        val resolvedTags = normalizedDetail.tags
        val resolvedComments = if (normalizedDetail.comments.isNotEmpty() && infoBody.contains("<img", ignoreCase = true)) {
            LegadoMetadataNormalizer.enrichCommentsWithHtmlAvatars(
                html = infoBody,
                baseUrl = resolvedInfoUrl,
                comments = normalizedDetail.comments,
                excludeCoverUrl = resolvedCover,
            )
        } else {
            normalizedDetail.comments
        }
        val resolvedWordCount = normalizedDetail.wordCount.ifBlank { fallbackSummary?.wordCount.orEmpty() }
        val resolvedUpdateDate = normalizedDetail.updateDate.ifBlank { fallbackSummary?.updateDate.orEmpty() }
        val tocUrl = infoRule?.tocUrl?.takeIf { it.isNotBlank() }?.let {
            LegadoRuleEngine.evalString(infoCtx, it, resolvedInfoUrl, isUrl = true, jsCtx = infoJsCtx)
        }.orEmpty().ifBlank { resolvedInfoUrl }
            .let { rewriteSiblingMirrorHostInText(it, src.bookSourceUrl) }

        val tocRule = src.ruleToc ?: throw IllegalStateException("该书源未配置目录规则（ruleToc）")
        val tocJsCtx = infoJsCtx.copy(bookName = resolvedTitle)
        val chapters = ArrayList<OnlineNovelChapter>()
        var currentTocUrl = tocUrl
        var currentTocPayload: Any? = if (
            currentTocUrl == resolvedInfoUrl ||
            currentTocUrl == targetInfoUrl ||
            currentTocUrl == infoReq.url
        ) {
            infoCtx
        } else {
            null
        }
        var activeVolumeTitle: String? = null
        val visitedTocUrls = HashSet<String>()
        var pageCount = 0
        var tocRefreshedAuth = false
        while (currentTocUrl.isNotBlank() && visitedTocUrls.add(currentTocUrl) && pageCount < 24) {
            pageCount++
            val fetchedIndependentToc = currentTocPayload == null
            var lastTocStatus = 200
            val payloadForPage: Any = currentTocPayload ?: run {
                var tocReq = LegadoRuleEngine.buildRequestSpecAsync(currentTocUrl, src.bookSourceUrl, sourceHeaders, jsCtx = tocJsCtx)
                var targetTocUrl = rewriteSiblingMirrorHostInText(tocReq.url, src.bookSourceUrl)
                var tocResp = executeWithRateLimitRetry(tocReq.method, targetTocUrl, tocReq.headers, tocReq.body)
                if (!tocRefreshedAuth && (
                    (tocResp.status == 401 && trySilentRefreshCredentials(src, forceWebView = true)) ||
                        (tocResp.status == 403 && tryPassiveCookieManagerSync(src))
                    )
                ) {
                    tocRefreshedAuth = true
                    sourceHeaders = effectiveSourceHeaders(src)
                    val refreshedTocJsCtx = jsContextFor(
                        src = src,
                        sourceHeaders = sourceHeaders,
                        bookUrl = effectiveBookUrl,
                        bookName = resolvedTitle,
                    )
                    tocReq = LegadoRuleEngine.buildRequestSpecAsync(currentTocUrl, src.bookSourceUrl, sourceHeaders, jsCtx = refreshedTocJsCtx)
                    targetTocUrl = rewriteSiblingMirrorHostInText(tocReq.url, src.bookSourceUrl)
                    tocResp = executeWithRateLimitRetry(tocReq.method, targetTocUrl, tocReq.headers, tocReq.body)
                }
                lastTocStatus = tocResp.status
                if (tocResp.status !in 200..299) {
                    // 独立目录页首页失败时显式抛错，避免静默渲染空目录；翻页后续页失败则保留已拉取章节
                    if (pageCount == 1 && chapters.isEmpty()) {
                        val errBody = runCatching {
                            LegadoRuleEngine.decodeResponseText(tocResp.bodyBytes, tocResp.headers, tocReq.charset)
                        }.getOrDefault("")
                        throw IllegalStateException(formatHttpFailureMessage(tocResp.status, tocResp.headers, errBody, "加载目录页失败"))
                    }
                    break
                }
                LegadoRuleEngine.decodeResponseText(tocResp.bodyBytes, tocResp.headers, tocReq.charset)
            }
            currentTocPayload = null
            val listItems = LegadoRuleEngine.evalList(payloadForPage, tocRule.chapterList, currentTocUrl, jsCtx = tocJsCtx)
            if (fetchedIndependentToc && pageCount == 1 && listItems.isEmpty() && chapters.isEmpty()) {
                val tocText = payloadForPage as? String
                if (tocText != null && LegadoRuleEngine.isLoginRequiredBody(lastTocStatus, tocText)) {
                    throw IllegalStateException("该书源目录页需要先登录账号（或当前登录态已失效），请登录 / 同步 Cookie 后重试")
                }
            }
            for (item in listItems) {
                val chTitle = LegadoRuleEngine.evalString(item, tocRule.chapterName, currentTocUrl, jsCtx = tocJsCtx)
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (chTitle.isEmpty()) continue
                val chUrl = LegadoRuleEngine.evalString(item, tocRule.chapterUrl, currentTocUrl, isUrl = true, jsCtx = tocJsCtx)
                val isVolByRule = tocRule.isVolume.takeIf { it.isNotBlank() }?.let { vr ->
                    val v = LegadoRuleEngine.evalString(item, vr, currentTocUrl, jsCtx = tocJsCtx)
                    v.equals("true", ignoreCase = true) || v == "1" || (v.isNotEmpty() && !v.equals("false", ignoreCase = true) && !v.equals("0", ignoreCase = true))
                } ?: false
                val isPseudoUrl = chUrl.isBlank() || chUrl == "#" || chUrl.startsWith("javascript:", ignoreCase = true)
                val isVolume = isVolByRule || isPseudoUrl
                if (isVolume) {
                    activeVolumeTitle = chTitle
                    chapters.add(
                        OnlineNovelChapter(
                            title = chTitle,
                            url = "",
                            isVolume = true,
                            volumeTitle = chTitle,
                        ),
                    )
                } else {
                    val upd = tocRule.updateTime.takeIf { it.isNotBlank() }?.let {
                        LegadoRuleEngine.evalString(item, it, currentTocUrl, jsCtx = tocJsCtx).takeIf { s -> s.isNotEmpty() }
                    }
                    chapters.add(
                        OnlineNovelChapter(
                            title = chTitle,
                            url = chUrl,
                            isVolume = false,
                            volumeTitle = activeVolumeTitle,
                            updateTime = upd,
                        ),
                    )
                }
            }
            val nextUrl = tocRule.nextTocUrl.takeIf { it.isNotBlank() }?.let {
                LegadoRuleEngine.evalString(payloadForPage, it, currentTocUrl, isUrl = true, jsCtx = tocJsCtx)
            }.orEmpty()
            currentTocUrl = if (nextUrl != currentTocUrl) nextUrl else ""
        }

        val summary = OnlineNovelSummary(
            sourceUrl = src.bookSourceUrl,
            sourceName = src.bookSourceName,
            bookUrl = infoReq.url,
            title = resolvedTitle,
            author = resolvedAuthor,
            coverUrl = resolvedCover,
            intro = resolvedIntro,
            tags = resolvedTags,
            lastChapter = resolvedLast.ifBlank { chapters.lastOrNull { !it.isVolume }?.title.orEmpty() },
            wordCount = resolvedWordCount,
            updateDate = resolvedUpdateDate,
        )
        val details = OnlineNovelDetails(
            summary = summary,
            tocUrl = tocUrl,
            chapters = chapters,
            description = resolvedIntro,
            tags = resolvedTags,
            coverUrl = resolvedCover,
            lastChapter = summary.lastChapter,
            comments = resolvedComments,
        )
        detailsCache[cacheKey] = details
        details
    }

    fun peekCachedChapterBlocks(
        sourceUrl: String,
        chapterUrl: String,
    ): List<EpubBlock>? {
        val cacheKey = "$sourceUrl::$chapterUrl"
        chapterBlocksMemoryCache[cacheKey]?.let { return it }
        return readCachedChapterBlocksFromDisk(cacheKey)?.also { cached ->
            putChapterBlocksMemory(cacheKey, cached)
        }
    }

    /**
     * Fetches and caches chapter blocks (paragraphs + inline light novel illustrations),
     * automatically stitching multi-page chapters (`ruleContent.nextContentUrl`) up to 16 sub-pages.
     */
    suspend fun loadChapterBlocks(
        sourceUrl: String,
        chapterUrl: String,
        forceRefresh: Boolean = false,
    ): List<EpubBlock> = withContext(Dispatchers.IO) {
        val cacheKey = "$sourceUrl::$chapterUrl"
        if (!forceRefresh) {
            chapterBlocksMemoryCache[cacheKey]?.let { return@withContext it }
            readCachedChapterBlocksFromDisk(cacheKey)?.let { cached ->
                putChapterBlocksMemory(cacheKey, cached)
                return@withContext cached
            }
        }
        val ownedDeferred = CompletableDeferred<List<EpubBlock>>()
        val existing = inFlightChapterLoads.putIfAbsent(cacheKey, ownedDeferred)
        if (existing != null) return@withContext existing.await()
        try {
            val src = findSource(sourceUrl)
                ?: throw IllegalStateException("找不到对应轻小说书源")
            val contentRule = src.ruleContent
                ?: throw IllegalStateException("该书源未配置正文规则（ruleContent）")
            ensureFreshCredentialsBeforeRequest(src)
            var sourceHeaders = effectiveSourceHeaders(src)
            var refreshedAuth = false
            val allBlocks = ArrayList<EpubBlock>()
            var currentUrl = rewriteUrlIfSourceRedirected(sourceUrl, src, chapterUrl)
            val visited = HashSet<String>()
            var subPage = 0
            while (currentUrl.isNotBlank() && visited.add(currentUrl) && subPage < 16) {
                subPage++
                var chJsCtx = jsContextFor(src, sourceHeaders, chapterUrl = currentUrl)
                var req = LegadoRuleEngine.buildRequestSpecAsync(currentUrl, src.bookSourceUrl, sourceHeaders, jsCtx = chJsCtx)
                var targetChapterUrl = rewriteSiblingMirrorHostInText(req.url, src.bookSourceUrl)
                val chapterStartMs = System.currentTimeMillis()
                var resp = executeWithRateLimitRetry(req.method, targetChapterUrl, req.headers, req.body)
                if (!refreshedAuth && (
                    (resp.status == 401 && trySilentRefreshCredentials(src, forceWebView = true)) ||
                        (resp.status == 403 && tryPassiveCookieManagerSync(src))
                    )
                ) {
                    refreshedAuth = true
                    sourceHeaders = effectiveSourceHeaders(src)
                    chJsCtx = jsContextFor(src, sourceHeaders, chapterUrl = currentUrl)
                    req = LegadoRuleEngine.buildRequestSpecAsync(currentUrl, src.bookSourceUrl, sourceHeaders, jsCtx = chJsCtx)
                    targetChapterUrl = rewriteSiblingMirrorHostInText(req.url, src.bookSourceUrl)
                    resp = executeWithRateLimitRetry(req.method, targetChapterUrl, req.headers, req.body)
                }
                logNovelNet("chapter host=${extractHttpHost(targetChapterUrl)} subPage=$subPage status=${resp.status} ms=${System.currentTimeMillis() - chapterStartMs}")
                if (resp.status !in 200..299) {
                    if (allBlocks.isEmpty()) {
                        val errBody = runCatching { LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers, req.charset) }.getOrDefault("")
                        val msg = when (resp.status) {
                            429 -> "站点请求过于频繁 (HTTP 429)，稍后翻回本章会自动重试"
                            else -> formatHttpFailureMessage(resp.status, resp.headers, errBody, "加载章节正文失败")
                        }
                        throw IllegalStateException(msg)
                    }
                    break
                }
                val resolvedChapterUrl = resp.finalUrl.ifBlank { targetChapterUrl }
                val body = LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers, req.charset)
                val rawContent = LegadoRuleEngine.evalString(
                    contextItem = body,
                    rule = contentRule.content,
                    baseUrl = resolvedChapterUrl,
                    asHtml = true,
                    jsCtx = chJsCtx,
                )
                val pageBlocks = LegadoRuleEngine.parseChapterHtmlToBlocks(
                    rawHtmlOrText = rawContent,
                    sourceUrl = src.bookSourceUrl,
                    chapterUrl = resolvedChapterUrl,
                    replaceRegex = contentRule.replaceRegex,
                )
                allBlocks.addAll(pageBlocks)
                val nextUrl = contentRule.nextContentUrl.takeIf { it.isNotBlank() }?.let {
                    LegadoRuleEngine.evalString(body, it, resolvedChapterUrl, isUrl = true, jsCtx = chJsCtx)
                }.orEmpty().let { rewriteSiblingMirrorHostInText(it, src.bookSourceUrl) }
                currentUrl = if (nextUrl != currentUrl && nextUrl != resolvedChapterUrl) nextUrl else ""
            }
            if (allBlocks.isNotEmpty()) {
                putChapterBlocksMemory(cacheKey, allBlocks)
                writeCachedChapterBlocksToDisk(cacheKey, allBlocks)
            }
            ownedDeferred.complete(allBlocks)
            allBlocks
        } catch (t: Throwable) {
            ownedDeferred.completeExceptionally(t)
            throw t
        } finally {
            inFlightChapterLoads.remove(cacheKey, ownedDeferred)
        }
    }

    private fun putChapterBlocksMemory(key: String, blocks: List<EpubBlock>) {
        chapterBlocksMemoryCache[key] = blocks
    }

    /**
     * 按写入频次节流触发磁盘缓存上限清理（默认上限 150 MB，超限时按最旧修改时间清理至 120 MB）。
     */
    private fun maybePruneDiskCache() {
        if (diskCacheWritesSincePrune.incrementAndGet() % DISK_CACHE_PRUNE_WRITE_INTERVAL == 0) {
            pruneDiskCacheIfNeeded()
        }
    }

    internal fun pruneDiskCacheIfNeeded(
        maxBytes: Long = DEFAULT_DISK_CACHE_MAX_BYTES,
        targetBytes: Long = DEFAULT_DISK_CACHE_TARGET_BYTES,
    ) {
        runCatching {
            val dirs = listOf(chaptersCacheDir, coversCacheDir, illustrationsCacheDir)
            val files = ArrayList<File>()
            var totalBytes = 0L
            for (dir in dirs) {
                if (!dir.exists() || !dir.isDirectory) continue
                dir.listFiles()?.forEach { f ->
                    if (f.isFile) {
                        val len = f.length()
                        totalBytes += len
                        files.add(f)
                    }
                }
            }
            if (totalBytes <= maxBytes) return
            files.sortBy { it.lastModified() }
            val safeTarget = targetBytes.coerceAtMost(maxBytes)
            for (f in files) {
                if (totalBytes <= safeTarget) break
                val len = f.length()
                if (f.delete()) {
                    totalBytes = (totalBytes - len).coerceAtLeast(0L)
                }
            }
        }
    }

    private fun chapterCacheFile(cacheKey: String): File =
        File(chaptersCacheDir, "${sha1Hex(cacheKey)}.json")

    private fun readCachedChapterBlocksFromDisk(cacheKey: String): List<EpubBlock>? = runCatching {
        val f = chapterCacheFile(cacheKey)
        if (!f.exists() || f.length() < 4L) return null
        val arr = JSONArray(f.readText(Charsets.UTF_8))
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val kind = o.optString("k", "paragraph")
                val rawText = o.optString("t", "")
                val text = if (kind == "paragraph") {
                    LegadoRuleEngine.sanitizeNovelParagraphText(rawText)
                } else {
                    rawText
                }
                val img = o.optString("img", "").takeIf { it.isNotEmpty() }
                if (kind == "paragraph" && text.isEmpty() && img == null) continue
                add(
                    EpubBlock(
                        kind = kind,
                        text = text,
                        imageSrc = img,
                    ),
                )
            }
        }.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun writeCachedChapterBlocksToDisk(cacheKey: String, blocks: List<EpubBlock>) {
        runCatching {
            chaptersCacheDir.mkdirs()
            val arr = JSONArray()
            blocks.forEach { b ->
                arr.put(
                    JSONObject().apply {
                        put("k", b.kind)
                        put("t", b.text)
                        if (!b.imageSrc.isNullOrBlank()) put("img", b.imageSrc)
                    },
                )
            }
            chapterCacheFile(cacheKey).writeText(arr.toString(), Charsets.UTF_8)
            maybePruneDiskCache()
        }
    }

    fun getCachedCoverBitmap(sourceUrl: String, coverUrl: String): Bitmap? {
        if (coverUrl.isBlank()) return null
        val key = "$sourceUrl::$coverUrl"
        return synchronized(coverBitmapCacheLock) { coverBitmapCache[key] }?.takeIf { !it.isRecycled }
    }

    fun isCoverKnownMissing(sourceUrl: String, coverUrl: String): Boolean {
        if (coverUrl.isBlank()) return true
        return "$sourceUrl::$coverUrl" in knownMissingCovers
    }

    suspend fun loadCoverBitmap(sourceUrl: String, coverUrl: String): Bitmap? {
        if (coverUrl.isBlank()) return null
        val cacheKey = "$sourceUrl::$coverUrl"
        synchronized(coverBitmapCacheLock) { coverBitmapCache[cacheKey] }
            ?.takeIf { !it.isRecycled }
            ?.let { return it }
        if (cacheKey in knownMissingCovers) return null
        val ownedDeferred = CompletableDeferred<Bitmap?>()
        val existing = inFlightCoverLoads.putIfAbsent(cacheKey, ownedDeferred)
        if (existing != null) return existing.await()
        var result: Bitmap? = null
        try {
            result = withContext(Dispatchers.IO) {
                val diskFile = File(coversCacheDir, "${sha1Hex(cacheKey)}.img")
                if (diskFile.exists() && diskFile.length() > 64L) {
                    val finalized = coverDecodeSemaphore.withPermit {
                        decodeAndFinalizeCover(
                            decodeBounds = { opts -> BitmapFactory.decodeFile(diskFile.absolutePath, opts) },
                            decodeBitmap = { opts -> BitmapFactory.decodeFile(diskFile.absolutePath, opts) },
                        )
                    }
                    if (finalized != null) {
                        knownMissingCovers.remove(cacheKey)
                        putCoverBitmapLru(cacheKey, finalized)
                        return@withContext finalized
                    }
                }
                val src = findSource(sourceUrl)
                val effectiveCoverUrl = if (src != null) rewriteUrlIfSourceRedirected(sourceUrl, src, coverUrl) else coverUrl
                val headers = buildImageHeaders(src, src?.bookSourceUrl ?: sourceUrl, effectiveCoverUrl)
                val resp = runCatching { httpClient.execute("GET", effectiveCoverUrl, headers, null) }.getOrNull()
                    ?: return@withContext null
                if (resp.status !in 200..299 || resp.bodyBytes.isEmpty()) {
                    knownMissingCovers.add(cacheKey)
                    return@withContext null
                }
                runCatching {
                    diskFile.parentFile?.mkdirs()
                    diskFile.writeBytes(resp.bodyBytes)
                    maybePruneDiskCache()
                }
                val finalized = coverDecodeSemaphore.withPermit {
                    decodeAndFinalizeCover(
                        decodeBounds = { opts -> BitmapFactory.decodeByteArray(resp.bodyBytes, 0, resp.bodyBytes.size, opts) },
                        decodeBitmap = { opts -> BitmapFactory.decodeByteArray(resp.bodyBytes, 0, resp.bodyBytes.size, opts) },
                    )
                }
                if (finalized != null) {
                    knownMissingCovers.remove(cacheKey)
                    putCoverBitmapLru(cacheKey, finalized)
                    return@withContext finalized
                }
                knownMissingCovers.add(cacheKey)
                null
            }
            return result
        } finally {
            inFlightCoverLoads.remove(cacheKey, ownedDeferred)
            if (!ownedDeferred.isCompleted) ownedDeferred.complete(result)
        }
    }

    suspend fun fetchInlineIllustrationFile(sourceUrl: String, imageUrl: String): File? = withContext(Dispatchers.IO) {
        if (imageUrl.isBlank()) return@withContext null
        val outFile = File(illustrationsCacheDir, "${sha1Hex("$sourceUrl::$imageUrl")}.img")
        if (outFile.exists() && outFile.length() > 64L) return@withContext outFile
        val src = findSource(sourceUrl)
        val effectiveImageUrl = if (src != null) rewriteUrlIfSourceRedirected(sourceUrl, src, imageUrl) else imageUrl
        val headers = buildImageHeaders(src, src?.bookSourceUrl ?: sourceUrl, effectiveImageUrl)
        val resp = runCatching { httpClient.execute("GET", effectiveImageUrl, headers, null) }.getOrNull()
            ?: return@withContext null
        if (resp.status !in 200..299 || resp.bodyBytes.isEmpty()) return@withContext null
        outFile.parentFile?.mkdirs()
        val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
        tmp.writeBytes(resp.bodyBytes)
        if (!tmp.renameTo(outFile)) {
            outFile.writeBytes(resp.bodyBytes)
            tmp.delete()
        }
        maybePruneDiskCache()
        outFile
    }

    private fun buildImageHeaders(
        src: LegadoBookSource?,
        sourceUrl: String,
        imageUrl: String = "",
    ): Map<String, String> {
        val headers = linkedMapOf<String, String>()
        val srcHost = runCatching { java.net.URL(sourceUrl).host.lowercase() }.getOrDefault("")
        val imgHost = runCatching { java.net.URL(imageUrl).host.lowercase() }.getOrDefault("")
        val sameSite = srcHost.isBlank() || imgHost.isBlank() || srcHost == imgHost || (
            srcHost.split('.').takeLast(2) == imgHost.split('.').takeLast(2)
        )
        if (src != null) {
            effectiveSourceHeaders(src).forEach { (k, v) ->
                if (k.equals("Sec-Fetch-Site", ignoreCase = true)) return@forEach
                if (!sameSite && (k.equals("Cookie", ignoreCase = true) || k.equals("Authorization", ignoreCase = true))) {
                    return@forEach
                }
                headers[k] = v
            }
        }
        if (!headers.keys.any { it.equals("Referer", ignoreCase = true) } && sourceUrl.startsWith("http")) {
            headers["Referer"] = sourceUrl
        }
        if (!headers.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
            headers["User-Agent"] = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36"
        }
        return headers
    }

    private fun decodeAndFinalizeCover(
        decodeBounds: (BitmapFactory.Options) -> Unit,
        decodeBitmap: (BitmapFactory.Options) -> Bitmap?,
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        decodeBounds(bounds)
        val rawW = bounds.outWidth
        val rawH = bounds.outHeight
        val swBmp = if (rawW <= 0 || rawH <= 0) {
            decodeBitmap(BitmapFactory.Options())
        } else {
            var sample = 1
            while (maxOf(rawW / sample, rawH / sample) >= 720 * 2) sample *= 2
            val decoded = decodeBitmap(
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            ) ?: return null
            val maxCur = maxOf(decoded.width, decoded.height)
            if (maxCur > 720) {
                val scale = 720f / maxCur.toFloat()
                val scaled = runCatching {
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                }.getOrNull()
                if (scaled != null && scaled !== decoded) {
                    decoded.recycle()
                    scaled
                } else {
                    decoded
                }
            } else {
                decoded
            }
        } ?: return null
        val accent = runCatching { CoverAssetCache.extractVibrantColorPair(swBmp)?.first }.getOrNull()
        val hwBmp = swBmp.toHardwareBitmapOrSelf(recycleOriginal = true)
        if (accent != null) {
            OnlineComicCoverAccentCache.seedByBitmap(hwBmp, accent)
        }
        return hwBmp
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    companion object {
        @Volatile
        private var instance: LegadoSourceRepository? = null

        private val NON_REWRITABLE_SOURCE_KEYS = setOf("bookSourceName", "bookSourceComment")

        /**
         * Generically rewrites occurrences of an old mirror origin/host inside arbitrary rule,
         * header, or JS text when the user switches a Legado book source to a faster mirror URL.
         * - Upgrades `http(s)://<oldHost>` / `http(s)://<www.oldBareHost>` / `http(s)://<oldBareHost>`
         *   to the new origin (`<newScheme>://<newHost>[:port]`).
         * - Rewrites standalone `<oldHost>` / `<www.oldBareHost>` -> `<newHost>` and standalone
         *   `<oldBareHost>` -> `<newBareHost>` strictly on hostname boundaries (never mangling
         *   unrelated subdomains like `cdn.old-host.example`!).
         * - Contains zero hardcoded third-party domains.
         */
        internal fun rewriteMirrorHostInText(
            text: String,
            oldSourceUrl: String,
            newSourceUrl: String,
        ): String {
            if (text.isBlank()) return text
            val oldParsed = runCatching { java.net.URL(oldSourceUrl.trim()) }.getOrNull() ?: return text
            val newParsed = runCatching { java.net.URL(newSourceUrl.trim()) }.getOrNull() ?: return text
            val oldHost = oldParsed.host.lowercase(java.util.Locale.US)
            val newHost = newParsed.host.lowercase(java.util.Locale.US)
            if (oldHost.isBlank() || newHost.isBlank()) return text
            val oldScheme = oldParsed.protocol.lowercase(java.util.Locale.US)
            val newScheme = newParsed.protocol.lowercase(java.util.Locale.US)
            val oldPortPart = if (oldParsed.port > 0 && oldParsed.port != 80 && oldParsed.port != 443) ":${oldParsed.port}" else ""
            val newPortPart = if (newParsed.port > 0 && newParsed.port != 80 && newParsed.port != 443) ":${newParsed.port}" else ""
            val oldOrigin = "$oldScheme://$oldHost$oldPortPart"
            val newOrigin = "$newScheme://$newHost$newPortPart"
            val oldBareHost = oldHost.removePrefix("www.")
            val newBareHost = newHost.removePrefix("www.")
            val hostRightBoundary = "(?![A-Za-z0-9._-])"
            val hostLeftBoundary = "(?<![A-Za-z0-9._-])"

            var out = text
            // 1. Scheme-only or exact origin upgrade (handles `http://same-host` -> `https://same-host` too)
            if (!oldOrigin.equals(newOrigin, ignoreCase = true)) {
                val originRegex = Regex(Regex.escape(oldOrigin) + hostRightBoundary, RegexOption.IGNORE_CASE)
                out = originRegex.replace(out, Regex.escapeReplacement(newOrigin))
            }
            if (oldHost == newHost && oldPortPart == newPortPart) {
                return out
            }
            // 2. Replace `https?://<oldHost>` (and `www.` / bare variants) with `newOrigin`
            val originHosts = linkedSetOf(oldHost)
            if (oldBareHost.contains('.')) {
                originHosts.add("www.$oldBareHost")
                originHosts.add(oldBareHost)
            }
            for (h in originHosts.sortedByDescending { it.length }) {
                val schemeHostRegex = Regex(
                    "https?://" + Regex.escape(h + oldPortPart) + hostRightBoundary,
                    RegexOption.IGNORE_CASE,
                )
                out = schemeHostRegex.replace(out, Regex.escapeReplacement(newOrigin))
            }
            // 3. Replace remaining standalone host strings (e.g. `//oldHost/...`, `Host: oldHost`, JS checks)
            val fullHostVariants = linkedSetOf(oldHost)
            if (oldBareHost.contains('.')) fullHostVariants.add("www.$oldBareHost")
            for (h in fullHostVariants.sortedByDescending { it.length }) {
                val hostRegex = Regex(
                    hostLeftBoundary + Regex.escape(h) + hostRightBoundary,
                    RegexOption.IGNORE_CASE,
                )
                out = hostRegex.replace(out, Regex.escapeReplacement(newHost))
            }
            if (oldBareHost.contains('.') && oldBareHost != newBareHost) {
                val bareRegex = Regex(
                    hostLeftBoundary + Regex.escape(oldBareHost) + hostRightBoundary,
                    RegexOption.IGNORE_CASE,
                )
                out = bareRegex.replace(out, Regex.escapeReplacement(newBareHost))
            }
            return out
        }

        internal fun rewriteMirrorHostInSourceJson(
            sourceObj: JSONObject,
            oldSourceUrl: String,
            newSourceUrl: String,
        ): JSONObject {
            fun rewriteValue(value: Any?, isRootKey: String? = null): Any? = when (value) {
                is String -> {
                    if (isRootKey != null && isRootKey in NON_REWRITABLE_SOURCE_KEYS) {
                        value
                    } else {
                        rewriteMirrorHostInText(value, oldSourceUrl, newSourceUrl)
                    }
                }
                is JSONObject -> {
                    val copy = JSONObject()
                    val ks = value.keys()
                    while (ks.hasNext()) {
                        val k = ks.next()
                        copy.put(k, rewriteValue(value.opt(k), isRootKey = null))
                    }
                    copy
                }
                is JSONArray -> {
                    val copy = JSONArray()
                    for (i in 0 until value.length()) {
                        copy.put(rewriteValue(value.opt(i), isRootKey = null))
                    }
                    copy
                }
                else -> value
            }

            val rootCopy = JSONObject()
            val keys = sourceObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                rootCopy.put(k, rewriteValue(sourceObj.opt(k), isRootKey = k))
            }
            return rootCopy
        }

        /**
         * Generically normalizes same-brand sibling-TLD mirror URLs (e.g. `https://www.site.old/...`
         * or `https://site.alt/...` -> `https://www.site.new/...`) onto [targetSourceUrl]'s active
         * origin whenever the registrable bare host shares the exact same two-label SLD (>=4 chars).
         * Strictly skips distinct subdomains (`cdn.*`, `img.*`, `api.*`) and unrelated domains, and
         * contains zero hardcoded third-party hostnames.
         */
        internal fun extractRegistrableSld(rawUrl: String): String? {
            val parsed = runCatching { java.net.URL(rawUrl.trim()) }.getOrNull() ?: return null
            val host = parsed.host.lowercase(java.util.Locale.US)
            if (host.isBlank()) return null
            val bareParts = host.removePrefix("www.").split('.')
            if (bareParts.size != 2) return null
            val sld = bareParts[0]
            val tld = bareParts[1]
            if (sld.length < 4 || !sld.all { it.isLetterOrDigit() || it == '-' }) return null
            if (tld.length !in 2..10 || !tld.all { it.isLetter() }) return null
            return sld
        }

        internal fun rewriteSiblingMirrorHostInText(
            text: String,
            targetSourceUrl: String,
        ): String {
            if (text.isBlank()) return text
            val parsedTarget = runCatching { java.net.URL(targetSourceUrl.trim()) }.getOrNull() ?: return text
            val targetHost = parsedTarget.host.lowercase(java.util.Locale.US)
            if (targetHost.isBlank()) return text
            val bareParts = targetHost.removePrefix("www.").split('.')
            if (bareParts.size != 2) return text
            val sld = bareParts[0]
            val tld = bareParts[1]
            if (sld.length < 4 || !sld.all { it.isLetterOrDigit() || it == '-' }) return text
            if (tld.length !in 2..10 || !tld.all { it.isLetter() }) return text
            if (!text.contains(sld, ignoreCase = true)) return text

            val targetScheme = parsedTarget.protocol.lowercase(java.util.Locale.US)
            val targetPortPart = if (parsedTarget.port > 0 && parsedTarget.port != 80 && parsedTarget.port != 443) {
                ":${parsedTarget.port}"
            } else {
                ""
            }
            val targetOrigin = "$targetScheme://$targetHost$targetPortPart"
            val pattern = Regex(
                """https?://((?:www\.)?${Regex.escape(sld)}\.[a-z]{2,10})(?::\d+)?(?![A-Za-z0-9._-])""",
                RegexOption.IGNORE_CASE,
            )
            return pattern.replace(text) { m ->
                val matchedHost = m.groupValues[1].lowercase(java.util.Locale.US)
                if (matchedHost == targetHost && m.value.equals(targetOrigin, ignoreCase = true)) {
                    m.value
                } else {
                    targetOrigin
                }
            }
        }

        internal fun rewriteSiblingMirrorsInSourceJson(
            sourceObj: JSONObject,
            targetSourceUrl: String,
        ): Pair<JSONObject, Boolean> {
            var changed = false
            fun rewriteValue(value: Any?, isRootKey: String? = null): Any? = when (value) {
                is String -> {
                    if (isRootKey != null && isRootKey in NON_REWRITABLE_SOURCE_KEYS) {
                        value
                    } else {
                        val next = rewriteSiblingMirrorHostInText(value, targetSourceUrl)
                        if (next != value) changed = true
                        next
                    }
                }
                is JSONObject -> {
                    val copy = JSONObject()
                    val ks = value.keys()
                    while (ks.hasNext()) {
                        val k = ks.next()
                        copy.put(k, rewriteValue(value.opt(k), isRootKey = null))
                    }
                    copy
                }
                is JSONArray -> {
                    val copy = JSONArray()
                    for (i in 0 until value.length()) {
                        copy.put(rewriteValue(value.opt(i), isRootKey = null))
                    }
                    copy
                }
                else -> value
            }

            val rootCopy = JSONObject()
            val keys = sourceObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                rootCopy.put(k, rewriteValue(sourceObj.opt(k), isRootKey = k))
            }
            return rootCopy to changed
        }

        internal fun canonicalSourceKey(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            val parsed = runCatching { java.net.URL(trimmed) }.getOrNull()
            if (parsed != null && parsed.host.isNotBlank()) {
                val host = parsed.host.lowercase()
                val portPart = if (parsed.port > 0 && parsed.port != 80 && parsed.port != 443) ":${parsed.port}" else ""
                val path = parsed.path.orEmpty().trimEnd('/')
                return "$host$portPart$path"
            }
            return trimmed
                .removePrefix("https://")
                .removePrefix("http://")
                .trimEnd('/')
                .lowercase()
        }

        internal const val DEFAULT_DISK_CACHE_MAX_BYTES = 150L * 1024L * 1024L
        internal const val DEFAULT_DISK_CACHE_TARGET_BYTES = 120L * 1024L * 1024L
        private const val DISK_CACHE_PRUNE_WRITE_INTERVAL = 24

        fun clearCachesIfInitialized() {
            instance?.clearMemoryCaches()
        }

        fun getInstance(context: Context): LegadoSourceRepository {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: LegadoSourceRepository(
                    sourcesRootDir = File(context.applicationContext.filesDir, "novel_sources"),
                    cacheRootDir = File(context.applicationContext.cacheDir, "novel_cache"),
                    appContext = context.applicationContext,
                ).also { instance = it }
            }
        }

        internal fun computeHasMore(
            rawTemplate: String,
            resolvedRequestUrl: String,
            responseBody: String,
            page: Int,
            itemCount: Int,
        ): Boolean = LegadoMetadataNormalizer.computeHasMore(
            rawTemplate = rawTemplate,
            resolvedRequestUrl = resolvedRequestUrl,
            responseBody = responseBody,
            page = page,
            itemCount = itemCount,
        )

        internal fun splitEmbeddedIntroComments(
            cleanedIntro: String,
        ) = LegadoMetadataNormalizer.splitEmbeddedIntroComments(cleanedIntro)

        internal fun cleanLegadoIntroText(raw: String): String =
            LegadoMetadataNormalizer.cleanLegadoIntroText(raw)

        internal fun formatNormalizedWordCount(raw: String): String =
            LegadoMetadataNormalizer.formatNormalizedWordCount(raw)

        internal fun normalizeLegadoMetadata(
            rawIntro: String,
            rawTags: List<String>,
            rawWordCount: String,
            maxTags: Int = 16,
        ): LegadoMetadataNormalizer.NormalizedLegadoMeta = LegadoMetadataNormalizer.normalizeLegadoMetadata(
            rawIntro = rawIntro,
            rawTags = rawTags,
            rawWordCount = rawWordCount,
            maxTags = maxTags,
        )
    }
}
