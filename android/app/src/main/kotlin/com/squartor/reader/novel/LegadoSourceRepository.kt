package com.squartor.reader.novel

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import com.squartor.reader.comic.VeneraCookieStore
import com.squartor.reader.comic.VeneraHttpClient
import com.squartor.reader.comic.VeneraHttpResponse
import com.squartor.reader.data.EpubBlock
import com.squartor.reader.data.TraditionalSimplifiedConverter
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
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
    internal val appContext: Context? = null,
) {

    internal val sourcesFile = File(sourcesRootDir, "novel_sources.json")

    internal val repoUrlsFile = File(sourcesRootDir, "novel_repo_urls.json")

    internal val loginStateFile = File(sourcesRootDir, "novel_login_state.json")

    internal val chaptersCacheDir = File(cacheRootDir, "chapters")

    internal val coversCacheDir = File(cacheRootDir, "covers")

    internal val illustrationsCacheDir = File(cacheRootDir, "illustrations")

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

    internal val _sources = MutableStateFlow<List<LegadoBookSource>>(emptyList())

    val sources: StateFlow<List<LegadoBookSource>> = _sources.asStateFlow()

    internal val _repoUrls = MutableStateFlow<List<String>>(emptyList())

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

    internal val exploreKindsCache = ConcurrentHashMap<String, List<LegadoExploreKind>>()

    internal val exploreCache = BoundedLruCache<String, OnlineNovelSearchResult>(48)

    internal val detailsCache = BoundedLruCache<String, OnlineNovelDetails>(32)

    internal val chapterBlocksMemoryCache = BoundedLruCache<String, List<EpubBlock>>(40)

    internal val diskCacheWritesSincePrune = AtomicInteger(0)

    internal val sourceKvStores = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    internal val sourceVariables = ConcurrentHashMap<String, String>()

    internal val savedLoginHeaders = ConcurrentHashMap<String, String>()

    internal val savedLoginInfos = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    internal val savedWebLocalStorage = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    internal val sourceUrlRedirects = ConcurrentHashMap<String, String>()

    internal val searchFallbackKeys = ConcurrentHashMap<String, String>()

    internal val inFlightCoverLoads = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()

    private val inFlightChapterLoads = ConcurrentHashMap<String, CompletableDeferred<List<EpubBlock>>>()

    internal val coverDecodeSemaphore = Semaphore(6)

    internal val isCustomTestHttp = customHttpExecutor != null

    internal val hostConcurrencySemaphores = ConcurrentHashMap<String, Semaphore>()

    internal val hostThrottledUntilMs = ConcurrentHashMap<String, Long>()

    internal val hostRequestMutexes = ConcurrentHashMap<String, Mutex>()

    internal val hostNextAllowedAtMs = ConcurrentHashMap<String, Long>()

    internal val silentRefreshMutexes = ConcurrentHashMap<String, Mutex>()

    internal val lastSilentRefreshAtMs = ConcurrentHashMap<String, Long>()

    internal val knownMissingCovers = ConcurrentHashMap.newKeySet<String>()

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

    internal fun buildSavedSeedCookieHeader(sourceUrl: String, targetUrl: String = sourceUrl): String {
        var merged = ""
        val loginHeader = findSavedLoginHeader(sourceUrl)
        if (loginHeader.isNotBlank()) {
            val savedCookie = LegadoRuleEngine.parseSourceHeaders(loginHeader).entries
                .firstOrNull { it.key.equals("Cookie", ignoreCase = true) }
                ?.value
                .orEmpty()
            if (savedCookie.isNotBlank()) {
                merged = LegadoSilentWebAuthRefresher.mergeCookieHeaders(merged, savedCookie)
            }
        }
        for (u in listOf(sourceUrl, targetUrl).distinct()) {
            if (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) {
                val storeCookie = cookieStore.buildCookieHeader(u).orEmpty()
                if (storeCookie.isNotBlank()) {
                    merged = LegadoSilentWebAuthRefresher.mergeCookieHeaders(merged, storeCookie)
                }
            }
        }
        return merged
    }

    internal fun effectiveSourceHeaders(src: LegadoBookSource): Map<String, String> {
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

    internal val coverBitmapCacheLock = Any()

    private val coverBitmapCacheMaxBytes = 32L * 1024L * 1024L

    private var coverBitmapCacheBytes = 0L

    internal val coverBitmapCache = LinkedHashMap<String, Bitmap>(32, 0.75f, true)

    init {
        loadPersistedState()
    }

    internal fun cachedCoverBitmapBytes(): Long = synchronized(coverBitmapCacheLock) { coverBitmapCacheBytes }

    fun trimMemory(level: Int) {
        if (level < 10) return
        val targetBytes = when {
            level >= 40 -> 0L
            level >= 20 -> 12L * 1024L * 1024L
            level >= 15 -> 8L * 1024L * 1024L
            else -> 16L * 1024L * 1024L
        }
        synchronized(coverBitmapCacheLock) {
            if (targetBytes <= 0L) {
                coverBitmapCache.clear()
                coverBitmapCacheBytes = 0L
            } else {
                val it = coverBitmapCache.entries.iterator()
                while (coverBitmapCacheBytes > targetBytes && it.hasNext()) {
                    val eldest = it.next()
                    coverBitmapCacheBytes = (coverBitmapCacheBytes - estimateBitmapBytes(eldest.value)).coerceAtLeast(0L)
                    it.remove()
                }
            }
        }
    }

    internal fun putCoverBitmapLru(key: String, bmp: Bitmap) {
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

    internal fun buildLoginStateJson(): JSONObject {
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
        return root
    }

    internal fun persistLoginState() {
        runCatching {
            sourcesRootDir.mkdirs()
            loginStateFile.writeText(buildLoginStateJson().toString(), Charsets.UTF_8)
        }
    }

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

    internal fun persistSources(list: List<LegadoBookSource>) {
        runCatching {
            sourcesRootDir.mkdirs()
            val arr = JSONArray()
            list.forEach { arr.put(it.toPersistedJson()) }
            sourcesFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    internal fun persistRepoUrls(list: List<String>) {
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

    internal fun rewriteUrlIfSourceRedirected(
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

    suspend fun reLoginSource(sourceUrl: String): Result<Boolean> = withContext(Dispatchers.IO) {
        val src = findSource(sourceUrl)
            ?: return@withContext Result.failure(IllegalStateException("找不到对应轻小说书源"))
        val rawLoginUrl = src.loginUrl.trim()
        val isJsLogin = rawLoginUrl.startsWith("@js:", ignoreCase = true) ||
            rawLoginUrl.startsWith("<js>", ignoreCase = true) ||
            rawLoginUrl.contains("function login") ||
            rawLoginUrl.contains("source.") ||
            rawLoginUrl.contains("java.")
        val savedInfo = findSavedLoginInfo(src.bookSourceUrl)
        if (isJsLogin && savedInfo.isNotEmpty()) {
            val res = executeSourceLogin(src.bookSourceUrl, savedInfo)
            return@withContext res.fold(
                onSuccess = { Result.success(true) },
                onFailure = { Result.failure(it) },
            )
        }
        val key = canonicalSourceKey(src.bookSourceUrl).ifBlank { src.bookSourceUrl }
        lastSilentRefreshAtMs.remove(key)
        val refreshed = runCatching {
            trySilentRefreshCredentials(src, forceWebView = true)
        }.getOrDefault(false)
        Result.success(refreshed)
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

    fun updateSourceUrl(oldSourceUrl: String, rawNewUrl: String): Result<LegadoBookSource> = updateSourceUrlImpl(oldSourceUrl, rawNewUrl)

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

    fun exportCloudSyncSnapshot(): JSONObject = exportCloudSyncSnapshotImpl()

    fun importCloudSyncSnapshot(
        snapshot: JSONObject?,
        overwriteExisting: Boolean = true,
    ): Int = importCloudSyncSnapshotImpl(snapshot = snapshot, overwriteExisting = overwriteExisting)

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

    suspend fun importSourcesFromJsonText(jsonText: String): Int =
        importSourcesFromJsonTextDetailed(jsonText).first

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

    fun peekCachedDetails(sourceUrl: String, bookUrl: String): OnlineNovelDetails? =
        detailsCache["$sourceUrl::$bookUrl"]

    suspend fun loadNovelDetails(
        sourceUrl: String,
        bookUrl: String,
        fallbackSummary: OnlineNovelSummary? = null,
        forceRefresh: Boolean = false,
    ): OnlineNovelDetails = loadNovelDetailsImpl(sourceUrl, bookUrl, fallbackSummary, forceRefresh)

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

    internal fun pruneDiskCacheIfNeeded(
        maxBytes: Long = DEFAULT_DISK_CACHE_MAX_BYTES,
        targetBytes: Long = DEFAULT_DISK_CACHE_TARGET_BYTES,
    ) = pruneDiskCacheIfNeededImpl(maxBytes = maxBytes, targetBytes = targetBytes)

    fun getCachedCoverBitmap(sourceUrl: String, coverUrl: String): Bitmap? =
        getCachedCoverBitmapImpl(sourceUrl = sourceUrl, coverUrl = coverUrl)

    fun isCoverKnownMissing(sourceUrl: String, coverUrl: String): Boolean =
        isCoverKnownMissingImpl(sourceUrl = sourceUrl, coverUrl = coverUrl)

    suspend fun loadCoverBitmap(sourceUrl: String, coverUrl: String): Bitmap? =
        loadCoverBitmapImpl(sourceUrl = sourceUrl, coverUrl = coverUrl)

    suspend fun fetchInlineIllustrationFile(sourceUrl: String, imageUrl: String): File? =
        fetchInlineIllustrationFileImpl(sourceUrl = sourceUrl, imageUrl = imageUrl)

    companion object {
        @Volatile
        internal var instance: LegadoSourceRepository? = null

        internal fun rewriteMirrorHostInText(
            text: String,
            oldSourceUrl: String,
            newSourceUrl: String,
        ): String = LegadoSourceMirrorRewriter.rewriteMirrorHostInText(text, oldSourceUrl, newSourceUrl)

        internal fun rewriteMirrorHostInSourceJson(
            sourceObj: JSONObject,
            oldSourceUrl: String,
            newSourceUrl: String,
        ): JSONObject = LegadoSourceMirrorRewriter.rewriteMirrorHostInSourceJson(sourceObj, oldSourceUrl, newSourceUrl)

        internal fun extractRegistrableSld(rawUrl: String): String? =
            LegadoSourceMirrorRewriter.extractRegistrableSld(rawUrl)

        internal fun rewriteSiblingMirrorHostInText(
            text: String,
            targetSourceUrl: String,
        ): String = LegadoSourceMirrorRewriter.rewriteSiblingMirrorHostInText(text, targetSourceUrl)

        internal fun rewriteSiblingMirrorsInSourceJson(
            sourceObj: JSONObject,
            targetSourceUrl: String,
        ): Pair<JSONObject, Boolean> = LegadoSourceMirrorRewriter.rewriteSiblingMirrorsInSourceJson(sourceObj, targetSourceUrl)

        internal fun canonicalSourceKey(rawUrl: String): String =
            LegadoSourceMirrorRewriter.canonicalSourceKey(rawUrl)

        internal const val DEFAULT_DISK_CACHE_MAX_BYTES = 150L * 1024L * 1024L
        internal const val DEFAULT_DISK_CACHE_TARGET_BYTES = 120L * 1024L * 1024L
        internal const val DISK_CACHE_PRUNE_WRITE_INTERVAL = 24

        fun clearCachesIfInitialized() {
            instance?.clearMemoryCaches()
        }

        fun trimMemoryIfInitialized(level: Int) {
            instance?.trimMemory(level)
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
