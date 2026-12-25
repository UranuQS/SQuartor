package com.squartor.reader.comic

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.squartor.reader.ui.glass.CoverAssetCache
import com.squartor.reader.ui.glass.computeBoundedImageTargetSize
import com.squartor.reader.ui.glass.toHardwareBitmapOrSelf
import com.squartor.reader.ui.screens.OnlineComicCoverAccentCache
import java.io.File
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * Central manager for Venera-compatible JS comic sources:
 * - Repository `index.json` subscriptions & one-tap install/update
 * - Local `.js` file / URL / pasted script import
 * - Per-source settings & account auth (password / cookies / WebView)
 * - Multi-source search, ComicDetails, episode image lists, and cover/page image fetching with disk cache
 */
class VeneraSourceRepository internal constructor(
    private val sourcesRootDir: File,
    private val imageCacheRootDir: File,
    customHttpExecutor: ((method: String, url: String, headers: Map<String, String>, body: ByteArray?) -> VeneraHttpResponse)? = null,
) {
    private val scriptsDir = File(sourcesRootDir, "scripts").apply { mkdirs() }
    private val manifestFile = File(sourcesRootDir, "sources_manifest.json")
    private val reposFile = File(sourcesRootDir, "repo_urls.json")
    internal val cookieStore = VeneraCookieStore(File(sourcesRootDir, "cookies.json"))
    internal val httpClient = VeneraHttpClient(cookieStore, customHttpExecutor)
    internal val storage = VeneraSourceStorage(sourcesRootDir)
    private val uiMessageFlow = MutableStateFlow<String?>(null)
    val uiMessages: StateFlow<String?> = uiMessageFlow.asStateFlow()

    internal val runtime = VeneraQuickJsRuntime(
        httpClient = httpClient,
        cookieStore = cookieStore,
        storage = storage,
        onUiMessage = { msg -> uiMessageFlow.value = msg },
    )

    private val _sources = MutableStateFlow<List<VeneraSourceRecord>>(emptyList())
    val sources: StateFlow<List<VeneraSourceRecord>> = _sources.asStateFlow()

    private val _repoUrls = MutableStateFlow<List<String>>(emptyList())
    val repoUrls: StateFlow<List<String>> = _repoUrls.asStateFlow()

    private val _cachedRepoEntries = MutableStateFlow<List<VeneraRepoIndexEntry>>(emptyList())
    val cachedRepoEntries: StateFlow<List<VeneraRepoIndexEntry>> = _cachedRepoEntries.asStateFlow()

    private val loadedIntoRuntime = ConcurrentHashMap.newKeySet<String>()
    private val sourceLoadMutex = kotlinx.coroutines.sync.Mutex()
    // Cap concurrent CPU cover decodes + GPU HARDWARE GraphicBuffer uploads to 5 on multi-core
    // mobile SoCs so grid covers decode rapidly while HTTP/2 fetches fly concurrently.
    private val coverDecodeSemaphore = Semaphore(5)
    // True byte-budgeted access-order LRU (48 MB ≈ 180–240 downsampled GPU-resident covers) replacing
    // the old `size > 180 -> clear()` cliff. Uses pure JVM LinkedHashMap so non-Robolectric unit tests
    // run cleanly without mocking `android.util.LruCache`.
    private val coverBitmapCacheLock = Any()
    private val coverBitmapCache = LinkedHashMap<String, Bitmap>(64, 0.75f, true)
    private var coverBitmapCacheBytes: Long = 0L
    private val coverBitmapCacheMaxBytes: Long = 48L * 1024L * 1024L
    private val inFlightCoverLoads = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()
    internal data class ComicPageDisplayResult(
        val file: File,
        val hardwareBitmap: Bitmap? = null,
        val rawWidth: Int = 0,
        val rawHeight: Int = 0,
    )
    private data class UnscrambledHandoffEntry(
        val bitmap: Bitmap,
        val rawWidth: Int,
        val rawHeight: Int,
    )
    private val inFlightComicPages = ConcurrentHashMap<String, CompletableDeferred<ComicPageDisplayResult?>>()
    private val pendingComicDiskWrites = ConcurrentHashMap<String, Job>()
    private val unscrambledHandoffLock = Any()
    private val unscrambledHandoff = LinkedHashMap<String, UnscrambledHandoffEntry>(12, 0.75f, true)
    private val backgroundDiskScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val exploreCache = ConcurrentHashMap<String, VeneraSearchResult>()
    private val autoReLoginMutexes = ConcurrentHashMap<String, Mutex>()
    private val autoReLoginLastAttemptMs = ConcurrentHashMap<String, Long>()
    private val autoReLoginLastSuccessMs = ConcurrentHashMap<String, Long>()

    private fun isAuthChallengeImageResponse(resp: VeneraHttpResponse): Boolean {
        if (resp.status == 401 || resp.status == 402) return true
        return resp.status == 403 && resp.headers.keys.any { it.equals("www-authenticate", ignoreCase = true) }
    }

    /**
     * Single-flight silent re-authentication for sources whose image CDN returns 401/402/403
     * (`www-authenticate`) after a short-lived JWT or session cookie expires while public
     * metadata/episode endpoints still succeed.
     */
    internal suspend fun tryAutoReLoginOnce(sourceKey: String, force: Boolean = false): Boolean {
        val lock = autoReLoginMutexes.computeIfAbsent(sourceKey) { Mutex() }
        return lock.withLock {
            val now = System.currentTimeMillis()
            val lastSuccess = autoReLoginLastSuccessMs[sourceKey] ?: 0L
            if (now - lastSuccess in 0L..10_000L) {
                return@withLock true
            }
            val lastAttempt = autoReLoginLastAttemptMs[sourceKey] ?: 0L
            if (!force && now - lastAttempt in 0L..45_000L) {
                return@withLock false
            }
            autoReLoginLastAttemptMs[sourceKey] = now
            val refreshed = runCatching {
                ensureSourceLoaded(sourceKey)
                runtime.tryAutoReLogin(sourceKey)
            }.getOrDefault(false)
            if (refreshed) {
                autoReLoginLastSuccessMs[sourceKey] = System.currentTimeMillis()
            }
            refreshed
        }
    }

    private fun putUnscrambledHandoff(path: String, bmp: Bitmap, rawWidth: Int, rawHeight: Int) {
        if (bmp.isRecycled) return
        synchronized(unscrambledHandoffLock) {
            unscrambledHandoff[path] = UnscrambledHandoffEntry(bmp, rawWidth, rawHeight)
            val it = unscrambledHandoff.entries.iterator()
            while (unscrambledHandoff.size > 10 && it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    private fun getUnscrambledHandoff(path: String): UnscrambledHandoffEntry? =
        synchronized(unscrambledHandoffLock) {
            unscrambledHandoff[path]?.takeIf { !it.bitmap.isRecycled }
        }

    suspend fun probeEndpointLatencyMs(rawUrlOrHost: String, timeoutMs: Long = 4500L): Long? =
        withContext(Dispatchers.IO) {
            httpClient.probeEndpointLatencyMs(rawUrlOrHost, timeoutMs)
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

    init {
        loadPersistedState()
    }

    private fun loadPersistedState() {
        if (reposFile.exists()) {
            runCatching {
                val arr = JSONArray(reposFile.readText(Charsets.UTF_8))
                _repoUrls.value = buildList {
                    for (i in 0 until arr.length()) {
                        val u = arr.optString(i, "").trim()
                        if (u.isNotEmpty()) add(u)
                    }
                }
            }
        } else {
            _repoUrls.value = emptyList()
        }
        if (manifestFile.exists()) {
            runCatching {
                val arr = JSONArray(manifestFile.readText(Charsets.UTF_8))
                _sources.value = buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val rec = VeneraSourceRecord.fromJson(o)
                        if (rec.key.isNotBlank() && File(scriptsDir, rec.scriptFileName).exists()) {
                            val storageLogged = storage.isLogged(rec.key)
                            val storageUser = storage.loggedUsername(rec.key)
                            val effectiveLogged = storageLogged || rec.isLoggedIn
                            val effectiveUser = storageUser.ifBlank { rec.loggedInUsername }
                            if (effectiveLogged && !storageLogged) {
                                storage.setLogged(rec.key, true, effectiveUser.ifBlank { "WebView" })
                            }
                            add(
                                rec.copy(
                                    isLoggedIn = effectiveLogged,
                                    loggedInUsername = if (effectiveLogged) effectiveUser else "",
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Kept as an explicit no-op: SQuartor ships with zero built-in comic sources and zero
     * default third-party repository URLs. Users add their own repositories or `.js` scripts.
     */
    suspend fun seedBuiltinSourcesIfNeeded() {
        // Intentionally empty: user-supplied sources only.
    }

    private fun persistManifest(list: List<VeneraSourceRecord>) {
        runCatching {
            sourcesRootDir.mkdirs()
            val arr = JSONArray()
            list.forEach { arr.put(it.toJson()) }
            manifestFile.writeText(arr.toString(), Charsets.UTF_8)
        }
    }

    private fun persistRepoUrls(urls: List<String>) {
        runCatching {
            sourcesRootDir.mkdirs()
            reposFile.writeText(JSONArray(urls).toString(), Charsets.UTF_8)
        }
    }

    suspend fun ensureSourceLoaded(sourceKey: String): VeneraSourceRecord {
        val rec = _sources.value.firstOrNull { it.key == sourceKey }
            ?: throw IllegalStateException("未找到书源: $sourceKey")
        if (loadedIntoRuntime.contains(sourceKey)) return rec
        return sourceLoadMutex.withLock {
            val latestRec = _sources.value.firstOrNull { it.key == sourceKey }
                ?: throw IllegalStateException("未找到书源: $sourceKey")
            if (loadedIntoRuntime.contains(sourceKey)) return@withLock latestRec
            val scriptFile = File(scriptsDir, latestRec.scriptFileName)
            if (!scriptFile.exists()) throw IllegalStateException("书源脚本文件缺失: ${latestRec.name}")
            val script = withContext(Dispatchers.IO) { scriptFile.readText(Charsets.UTF_8) }
            val refreshed = runtime.registerSourceScript(
                scriptText = script,
                scriptFileName = latestRec.scriptFileName,
                repoUrl = latestRec.repoUrl,
                description = latestRec.description,
                enabled = latestRec.enabled,
            ).copy(
                installedAtMillis = latestRec.installedAtMillis,
                updatedAtMillis = latestRec.updatedAtMillis,
            )
            loadedIntoRuntime.add(sourceKey)
            updateRecordInList(refreshed)
            refreshed
        }
    }

    private fun updateRecordInList(record: VeneraSourceRecord) {
        val cur = _sources.value.toMutableList()
        val idx = cur.indexOfFirst { it.key == record.key }
        if (idx >= 0) cur[idx] = record else cur.add(record)
        _sources.value = cur
        persistManifest(cur)
    }

    fun addRepoUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return
        val next = (_repoUrls.value + trimmed).distinct()
        _repoUrls.value = next
        persistRepoUrls(next)
    }

    fun removeRepoUrl(url: String) {
        val next = _repoUrls.value.filterNot { it == url }
        _repoUrls.value = next
        persistRepoUrls(next)
    }

    suspend fun fetchRepoIndex(repoUrl: String): List<VeneraRepoIndexEntry> = withContext(Dispatchers.IO) {
        val trimmed = repoUrl.trim()
        val resp = httpClient.execute("GET", trimmed, emptyMap(), null)
        if (resp.status !in 200..299) {
            throw IllegalStateException("拉取书源索引失败 (HTTP ${resp.status})")
        }
        val body = String(resp.bodyBytes, Charsets.UTF_8)
        parseAndCacheRepoIndex(trimmed, body)
    }

    internal fun parseAndCacheRepoIndex(repoUrl: String, rawBody: String): List<VeneraRepoIndexEntry> {
        val trimmedUrl = repoUrl.trim()
        val body = rawBody.trim().removePrefix("\uFEFF")
        val arr = if (body.startsWith("{")) {
            val root = JSONObject(body)
            root.optJSONArray("sources") ?: root.optJSONArray("comics") ?: JSONArray()
        } else {
            JSONArray(body)
        }
        val baseUrl = URL(trimmedUrl)
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                val directUrl = o.optString("url", "").trim().takeIf { it.isNotEmpty() && !o.isNull("url") }
                val filename = (
                    o.optString("fileName", "").trim().takeIf { it.isNotEmpty() && !o.isNull("fileName") }
                        ?: o.optString("filename", "").trim().takeIf { it.isNotEmpty() && !o.isNull("filename") }
                    )
                val resolved = directUrl ?: filename?.let { URL(baseUrl, it).toString() } ?: continue
                add(
                    VeneraRepoIndexEntry(
                        name = name.ifBlank { filename ?: resolved.substringAfterLast('/') },
                        url = directUrl,
                        filename = filename,
                        version = o.optString("version", "1.0.0"),
                        description = o.optString("description", ""),
                        resolvedScriptUrl = resolved,
                        repoUrl = trimmedUrl,
                    ),
                )
            }
        }.also { entries ->
            if (entries.isNotEmpty()) {
                _cachedRepoEntries.value = entries
            }
        }
    }

    suspend fun installFromUrl(
        scriptUrl: String,
        repoUrl: String = "",
        description: String = "",
    ): VeneraSourceRecord = withContext(Dispatchers.IO) {
        val resp = httpClient.execute("GET", scriptUrl.trim(), emptyMap(), null)
        if (resp.status !in 200..299) {
            throw IllegalStateException("下载书源脚本失败 (HTTP ${resp.status})")
        }
        val script = String(resp.bodyBytes, Charsets.UTF_8)
        installFromScript(
            scriptText = script,
            repoUrl = repoUrl,
            description = description,
            fallbackUpdateUrl = scriptUrl.trim(),
        )
    }

    suspend fun installFromScript(
        scriptText: String,
        repoUrl: String = "",
        description: String = "",
        fallbackUpdateUrl: String = "",
    ): VeneraSourceRecord {
        val existingList = _sources.value
        val inspected = runtime.registerSourceScript(
            scriptText = scriptText,
            repoUrl = repoUrl,
            description = description,
            enabled = true,
        )
        val safeFile = "${inspected.key.replace(Regex("[^a-zA-Z0-9._-]"), "_")}.js"
        withContext(Dispatchers.IO) {
            scriptsDir.mkdirs()
            File(scriptsDir, safeFile).writeText(scriptText, Charsets.UTF_8)
        }
        val prev = existingList.firstOrNull { it.key == inspected.key }
        val preservedLoggedIn = storage.isLogged(inspected.key) || (prev?.isLoggedIn == true)
        val preservedUsername = storage.loggedUsername(inspected.key).ifBlank { prev?.loggedInUsername.orEmpty() }
        val finalRec = inspected.copy(
            scriptFileName = safeFile,
            updateUrl = inspected.updateUrl.ifBlank { fallbackUpdateUrl },
            repoUrl = repoUrl.ifBlank { prev?.repoUrl.orEmpty() },
            description = description.ifBlank { prev?.description.orEmpty() },
            enabled = prev?.enabled ?: true,
            isLoggedIn = preservedLoggedIn,
            loggedInUsername = preservedUsername,
            installedAtMillis = prev?.installedAtMillis ?: System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis(),
        )
        loadedIntoRuntime.add(finalRec.key)
        updateRecordInList(finalRec)
        return finalRec
    }

    fun setSourceEnabled(sourceKey: String, enabled: Boolean) {
        val rec = _sources.value.firstOrNull { it.key == sourceKey } ?: return
        updateRecordInList(rec.copy(enabled = enabled))
    }

    fun moveSource(sourceKey: String, delta: Int): Boolean {
        if (delta == 0) return false
        val cur = _sources.value
        val idx = cur.indexOfFirst { it.key == sourceKey }
        if (idx < 0) return false
        val target = (idx + delta).coerceIn(0, cur.lastIndex)
        if (target == idx) return false
        val next = cur.toMutableList()
        val moved = next.removeAt(idx)
        next.add(target, moved)
        _sources.value = next
        persistManifest(next)
        return true
    }

    suspend fun removeSource(sourceKey: String) {
        val rec = _sources.value.firstOrNull { it.key == sourceKey }
        loadedIntoRuntime.remove(sourceKey)
        runtime.unregisterSource(sourceKey)
        storage.deleteAllForSource(sourceKey)
        if (rec != null) {
            withContext(Dispatchers.IO) {
                File(scriptsDir, rec.scriptFileName).delete()
                File(imageCacheRootDir, safePathSegment(sourceKey)).deleteRecursively()
            }
        }
        val next = _sources.value.filterNot { it.key == sourceKey }
        _sources.value = next
        persistManifest(next)
    }

    fun loadSourceSettings(sourceKey: String): Map<String, Any?> = storage.loadAllSettings(sourceKey)

    fun saveSourceSetting(sourceKey: String, settingKey: String, value: Any?) {
        storage.saveSetting(sourceKey, settingKey, value)
        runtime.invalidateImageEngine(sourceKey)
    }

    /** Re-reads persisted login flags into the observable source list after a backup import. */
    fun refreshSourceAuthState(sourceKey: String) {
        val rec = _sources.value.firstOrNull { it.key == sourceKey } ?: return
        updateRecordInList(
            rec.copy(
                isLoggedIn = storage.isLogged(sourceKey),
                loggedInUsername = storage.loggedUsername(sourceKey),
            ),
        )
    }

    /**
     * Exports all installed comic sources (including JS scripts), repository subscriptions,
     * per-source settings/auth data, and domain cookies for WebDAV cloud sync.
     */
    fun exportCloudSyncSnapshot(): JSONObject {
        val root = JSONObject()
        val reposArr = JSONArray()
        _repoUrls.value.forEach { reposArr.put(it) }
        root.put("repoUrls", reposArr)

        val currentSources = _sources.value
        val sourcesArr = JSONArray()
        val settingsObj = JSONObject()
        val dataObj = JSONObject()
        for (rec in currentSources) {
            val scriptFile = File(scriptsDir, rec.scriptFileName)
            val scriptText = runCatching {
                if (scriptFile.exists()) scriptFile.readText(Charsets.UTF_8) else ""
            }.getOrDefault("")
            if (scriptText.isBlank()) continue
            val entry = JSONObject()
            entry.put("record", rec.toJson())
            entry.put("scriptContent", scriptText)
            sourcesArr.put(entry)

            val sObj = storage.loadAllSettingsJson(rec.key)
            if (sObj.length() > 0) settingsObj.put(rec.key, sObj)
            val dObj = storage.loadAllDataJson(rec.key)
            if (rec.isLoggedIn && dObj.optBoolean("__sq_logged_in", false) != true) {
                dObj.put("__sq_logged_in", true)
                if (rec.loggedInUsername.isNotBlank()) {
                    dObj.put("__sq_logged_user", rec.loggedInUsername)
                }
            }
            if (dObj.length() > 0) dataObj.put(rec.key, dObj)
        }
        root.put("sources", sourcesArr)
        root.put("sourceSettings", settingsObj)
        root.put("sourceData", dataObj)
        root.put("cookies", cookieStore.exportCookiesJson())
        return root
    }

    /**
     * Restores comic sources, scripts, repository URLs, per-source settings/data, and cookies
     * downloaded from WebDAV cloud sync.
     */
    internal fun buildSavedSeedCookieHeader(url: String): String {
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return ""
        }
        return cookieStore.buildCookieHeader(url).orEmpty()
    }

    suspend fun importCloudSyncSnapshot(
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

        val settingsObj = snapshot.optJSONObject("sourceSettings")
        if (settingsObj != null) {
            val ks = settingsObj.keys()
            while (ks.hasNext()) {
                val sourceKey = ks.next()
                val c = storage.mergeSettingsJson(sourceKey, settingsObj.optJSONObject(sourceKey), overwriteExisting)
                if (c > 0) {
                    runtime.invalidateImageEngine(sourceKey)
                    changedCount += c
                }
            }
        }

        val dataObj = snapshot.optJSONObject("sourceData")
        if (dataObj != null) {
            val ks = dataObj.keys()
            while (ks.hasNext()) {
                val sourceKey = ks.next()
                val rawIncoming = dataObj.optJSONObject(sourceKey) ?: continue
                val sanitizedIncoming = if (overwriteExisting) {
                    rawIncoming
                } else {
                    // During bidirectional merge, NEVER let an older cloud snapshot's negative login
                    // flag (`__sq_logged_in = false` or empty `__sq_logged_user`) downgrade local auth!
                    JSONObject().apply {
                        val innerKeys = rawIncoming.keys()
                        while (innerKeys.hasNext()) {
                            val k = innerKeys.next()
                            val v = rawIncoming.opt(k)
                            if (k == "__sq_logged_in" && v != true) continue
                            if (k == "__sq_logged_user" && (v as? String).isNullOrBlank()) continue
                            put(k, v)
                        }
                    }
                }
                val c = storage.mergeDataJson(sourceKey, sanitizedIncoming, overwriteExisting)
                if (c > 0) changedCount += c
            }
        }

        val cookiesChanged = cookieStore.mergeCookiesJson(snapshot.optJSONArray("cookies"), overwriteExisting)
        changedCount += cookiesChanged
        if (cookiesChanged > 0) {
            cookieStore.seedToAndroidWebViewCookieManager()
        }

        val sourcesArr = snapshot.optJSONArray("sources")
        if (sourcesArr != null && sourcesArr.length() > 0) {
            scriptsDir.mkdirs()
            val curList = _sources.value.toMutableList()
            val indexByKey = HashMap<String, Int>(curList.size)
            curList.forEachIndexed { idx, rec -> indexByKey[rec.key] = idx }
            var manifestChanged = false
            for (i in 0 until sourcesArr.length()) {
                val item = sourcesArr.optJSONObject(i) ?: continue
                val recObj = item.optJSONObject("record") ?: continue
                val scriptContent = item.optString("scriptContent", "")
                if (scriptContent.isBlank()) continue
                val parsed = VeneraSourceRecord.fromJson(recObj)
                if (parsed.key.isBlank()) continue
                val safeFileName = parsed.scriptFileName.ifBlank { "${safePathSegment(parsed.key)}.js" }
                val existingIdx = indexByKey[parsed.key]
                val scriptFile = File(scriptsDir, safeFileName)
                if (existingIdx == null || overwriteExisting || !scriptFile.exists()) {
                    val prevContent = if (scriptFile.exists()) {
                        runCatching { scriptFile.readText(Charsets.UTF_8) }.getOrNull()
                    } else {
                        null
                    }
                    if (prevContent != scriptContent) {
                        runCatching { scriptFile.writeText(scriptContent, Charsets.UTF_8) }
                        if (loadedIntoRuntime.remove(parsed.key)) {
                            runCatching { runtime.unregisterSource(parsed.key) }
                        }
                    }
                    val restoredLogged = storage.isLogged(parsed.key) ||
                        parsed.isLoggedIn ||
                        (!overwriteExisting && existingIdx != null && curList[existingIdx].isLoggedIn)
                    val restoredUser = storage.loggedUsername(parsed.key)
                        .ifBlank { parsed.loggedInUsername }
                        .ifBlank { if (existingIdx != null) curList[existingIdx].loggedInUsername else "" }
                    if (restoredLogged && !storage.isLogged(parsed.key)) {
                        storage.setLogged(parsed.key, true, restoredUser.ifBlank { "已登录" })
                    }
                    val restoredRec = parsed.copy(
                        scriptFileName = safeFileName,
                        isLoggedIn = restoredLogged,
                        loggedInUsername = if (restoredLogged) restoredUser else "",
                    )
                    if (existingIdx != null) {
                        if (curList[existingIdx] != restoredRec) {
                            curList[existingIdx] = restoredRec
                            manifestChanged = true
                            changedCount++
                        }
                    } else {
                        indexByKey[restoredRec.key] = curList.size
                        curList.add(restoredRec)
                        manifestChanged = true
                        changedCount++
                    }
                }
            }
            // Refresh login flags on all existing entries (monotonically preserving local login on merge)
            for (i in curList.indices) {
                val rec = curList[i]
                val storageLogged = storage.isLogged(rec.key)
                val logged = if (overwriteExisting) storageLogged else (storageLogged || rec.isLoggedIn)
                val user = storage.loggedUsername(rec.key).ifBlank { if (logged) rec.loggedInUsername else "" }
                if (logged && !storageLogged) {
                    storage.setLogged(rec.key, true, user.ifBlank { "WebView" })
                }
                if (rec.isLoggedIn != logged || rec.loggedInUsername != user) {
                    curList[i] = rec.copy(isLoggedIn = logged, loggedInUsername = user)
                    manifestChanged = true
                }
            }
            if (manifestChanged) {
                _sources.value = curList
                persistManifest(curList)
            }
        } else if (dataObj != null || cookiesChanged > 0) {
            val curList = _sources.value.map { rec ->
                val storageLogged = storage.isLogged(rec.key)
                val logged = if (overwriteExisting) storageLogged else (storageLogged || rec.isLoggedIn)
                val user = storage.loggedUsername(rec.key).ifBlank { if (logged) rec.loggedInUsername else "" }
                if (logged && !storageLogged) {
                    storage.setLogged(rec.key, true, user.ifBlank { "WebView" })
                }
                rec.copy(
                    isLoggedIn = logged,
                    loggedInUsername = user,
                )
            }
            if (curList != _sources.value) {
                _sources.value = curList
                persistManifest(curList)
            }
        }
        return changedCount
    }

    suspend fun runSettingCallback(sourceKey: String, settingKey: String) {
        ensureSourceLoaded(sourceKey)
        runtime.runSettingCallback(sourceKey, settingKey)
    }

    suspend fun loginWithPassword(sourceKey: String, account: String, password: String) {
        val rec = ensureSourceLoaded(sourceKey)
        runtime.loginWithPassword(sourceKey, account, password)
        updateRecordInList(rec.copy(isLoggedIn = true, loggedInUsername = account))
    }

    suspend fun reLogin(sourceKey: String): Boolean {
        val rec = ensureSourceLoaded(sourceKey)
        val ok = runtime.reLogin(sourceKey)
        if (ok) {
            autoReLoginLastSuccessMs[sourceKey] = System.currentTimeMillis()
            val user = storage.loggedUsername(sourceKey).ifBlank { rec.loggedInUsername }
            if (!storage.isLogged(sourceKey)) {
                storage.setLogged(sourceKey, true, user.ifBlank { "已登录" })
            }
            if (!rec.isLoggedIn || rec.loggedInUsername != user) {
                updateRecordInList(rec.copy(isLoggedIn = true, loggedInUsername = user))
            }
        }
        return ok
    }

    suspend fun loginWithCookies(sourceKey: String, values: List<String>): Boolean {
        val rec = ensureSourceLoaded(sourceKey)
        val ok = runtime.loginWithCookies(sourceKey, values)
        if (ok) {
            updateRecordInList(rec.copy(isLoggedIn = true, loggedInUsername = "Cookie"))
        }
        return ok
    }

    suspend fun checkWebviewLogin(
        sourceKey: String,
        url: String,
        title: String,
        cookieHeader: String?,
        fallbackCookies: List<Pair<String, String>> = emptyList(),
        allowCookieFallbackOnManualComplete: Boolean = false,
    ): Boolean {
        val rec = ensureSourceLoaded(sourceKey)
        var savedAnyCookie = false
        if (!cookieHeader.isNullOrBlank()) {
            cookieStore.setCookieHeaderString(url, cookieHeader)
            savedAnyCookie = true
        }
        for ((cookieUrl, header) in fallbackCookies) {
            if (cookieUrl.isNotBlank() && header.isNotBlank()) {
                cookieStore.setCookieHeaderString(cookieUrl, header)
                savedAnyCookie = true
            }
        }
        val ok = runCatching { runtime.checkWebviewLogin(sourceKey, url, title) }.getOrDefault(false)
        if (ok || (allowCookieFallbackOnManualComplete && savedAnyCookie)) {
            if (!storage.isLogged(sourceKey)) {
                storage.setLogged(sourceKey, true, "WebView")
            }
            updateRecordInList(rec.copy(isLoggedIn = true, loggedInUsername = "WebView"))
            return true
        }
        return false
    }

    suspend fun logout(sourceKey: String) {
        val rec = ensureSourceLoaded(sourceKey)
        runtime.logout(sourceKey)
        runCatching {
            if (rec.webviewLoginUrl.startsWith("http", ignoreCase = true)) {
                cookieStore.deleteCookies(rec.webviewLoginUrl)
            }
            rec.linkDomains.forEach { dom ->
                val clean = dom.trim()
                    .removePrefix("https://")
                    .removePrefix("http://")
                    .substringBefore('/')
                if (clean.isNotBlank()) {
                    cookieStore.deleteCookies("https://$clean/")
                }
            }
        }
        updateRecordInList(rec.copy(isLoggedIn = false, loggedInUsername = ""))
    }

    suspend fun searchSource(
        sourceKey: String,
        keyword: String,
        options: List<String?> = emptyList(),
        page: Int = 1,
        nextToken: String? = null,
    ): VeneraSearchResult {
        return try {
            val rec = ensureSourceLoaded(sourceKey)
            // When caller passes empty options, delegate default option resolution to `__sqSearch`
            // so live `src.search.optionList` (including `multi-select` JSON arrays, `dropdown`
            // nulls, and empty-value `"-Label"` prefixes) is always respected even for previously
            // installed sources with older cached metadata.
            val res = runtime.search(
                sourceKey = rec.key,
                sourceName = rec.name,
                keyword = keyword,
                options = options,
                page = page,
                nextToken = nextToken,
            )
            // When searching a genre/tag word (e.g. "搞笑" on Komiic whose search.load only matches comic titles),
            // enrich sparse page-1 results with exact matching declared category comics (deduplicated by id).
            if (page == 1 && res.error == null && res.comics.size < 6) {
                val altKw = com.squartor.reader.data.TraditionalSimplifiedConverter.toTraditional(keyword)
                    .takeIf { it != keyword }
                val catMatch = runCatching { runtime.matchCategoryByName(rec.key, keyword, altKw) }.getOrNull()
                if (catMatch != null) {
                    val catRes = runCatching {
                        runtime.loadCategoryComics(
                            sourceKey = rec.key,
                            sourceName = rec.name,
                            category = catMatch.keyword,
                            param = catMatch.param,
                            page = 1,
                        )
                    }.getOrNull()
                    if (catRes != null && catRes.comics.isNotEmpty()) {
                        val seen = res.comics.mapTo(HashSet()) { it.id }
                        val merged = res.comics + catRes.comics.filter { seen.add(it.id) }
                        return res.copy(
                            comics = merged,
                            maxPage = maxOf(res.maxPage ?: 1, catRes.maxPage ?: 1),
                        )
                    }
                }
            }
            res
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            VeneraSearchResult(
                sourceKey = sourceKey,
                comics = emptyList(),
                error = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    fun peekCachedExplore(
        sourceKey: String,
        exploreIndex: Int,
        page: Int = 1,
    ): VeneraSearchResult? = exploreCache["$sourceKey::$exploreIndex::$page"]

    suspend fun loadExplore(
        sourceKey: String,
        exploreIndex: Int,
        page: Int = 1,
        forceRefresh: Boolean = false,
    ): VeneraSearchResult {
        val cacheKey = "$sourceKey::$exploreIndex::$page"
        if (!forceRefresh) {
            exploreCache[cacheKey]?.let { return it }
        }
        return try {
            val rec = ensureSourceLoaded(sourceKey)
            val result = runtime.loadExplore(
                sourceKey = rec.key,
                sourceName = rec.name,
                exploreIndex = exploreIndex,
                page = page,
            )
            val enriched = if (result.comics.isNotEmpty()) {
                result.copy(comics = enrichCachedTags(result.comics))
            } else {
                result
            }
            if (enriched.error == null && enriched.comics.isNotEmpty()) {
                if (exploreCache.size > 48) exploreCache.clear()
                exploreCache[cacheKey] = enriched
            }
            enriched
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            VeneraSearchResult(
                sourceKey = sourceKey,
                comics = emptyList(),
                error = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    private val comicTagsCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    private fun enrichCachedTags(comics: List<VeneraComicSummary>): List<VeneraComicSummary> =
        comics.map { c ->
            if (c.tags.isNotEmpty()) {
                c
            } else {
                val cached = comicTagsCache["${c.sourceKey}::${c.id}"]
                if (!cached.isNullOrEmpty()) c.copy(tags = cached) else c
            }
        }

    suspend fun loadComicDetails(sourceKey: String, comicId: String): VeneraComicDetails {
        val rec = ensureSourceLoaded(sourceKey)
        val details = runtime.loadComicDetails(rec.key, rec.name, comicId)
        val flatTags = details.tags.entries
            .filterNot { (k, _) -> k.contains("作者") || k.contains("更新") || k.equals("author", ignoreCase = true) }
            .flatMap { it.value }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(6)
        if (flatTags.isNotEmpty()) {
            if (comicTagsCache.size > 512) comicTagsCache.clear()
            comicTagsCache["${rec.key}::$comicId"] = flatTags
        }
        return details
    }

    suspend fun resolveTagAction(
        sourceKey: String,
        namespace: String,
        tag: String,
    ): VeneraTagAction {
        return try {
            val rec = ensureSourceLoaded(sourceKey)
            val altTag = com.squartor.reader.data.TraditionalSimplifiedConverter.toTraditional(tag)
                .takeIf { it != tag }
            runtime.resolveTagAction(rec.key, namespace, tag, altTag)
        } catch (_: Throwable) {
            VeneraTagAction(action = "search", keyword = tag, param = null)
        }
    }

    private val categorySchemaCache = java.util.concurrent.ConcurrentHashMap<String, VeneraCategorySchema>()
    private val categoryComicsCache = java.util.concurrent.ConcurrentHashMap<String, VeneraSearchResult>()

    private fun categoryCacheKey(
        sourceKey: String,
        category: String,
        param: String?,
        options: List<String>,
        page: Int,
    ): String = "$sourceKey::$category::${param.orEmpty()}::${options.joinToString("|")}::$page"

    fun peekCachedCategoryComics(
        sourceKey: String,
        category: String,
        param: String? = null,
        options: List<String> = emptyList(),
        page: Int = 1,
    ): VeneraSearchResult? = categoryComicsCache[categoryCacheKey(sourceKey, category, param, options, page)]

    suspend fun getCategorySchema(
        sourceKey: String,
        forceRefresh: Boolean = false,
    ): VeneraCategorySchema {
        if (!forceRefresh) {
            categorySchemaCache[sourceKey]?.let { return it }
        }
        return try {
            val rec = ensureSourceLoaded(sourceKey)
            val schema = runtime.getCategorySchema(rec.key)
            categorySchemaCache[rec.key] = schema
            schema
        } catch (_: Throwable) {
            VeneraCategorySchema(sourceKey = sourceKey)
        }
    }

    suspend fun loadCategoryComics(
        sourceKey: String,
        category: String,
        param: String? = null,
        options: List<String> = emptyList(),
        page: Int = 1,
    ): VeneraSearchResult {
        val cKey = categoryCacheKey(sourceKey, category, param, options, page)
        categoryComicsCache[cKey]?.let { return it }
        return try {
            val rec = ensureSourceLoaded(sourceKey)
            val res = runtime.loadCategoryComics(
                sourceKey = rec.key,
                sourceName = rec.name,
                category = category,
                param = param,
                options = options,
                page = page,
            )
            val enriched = res.copy(comics = enrichCachedTags(res.comics))
            if (enriched.error == null && enriched.comics.isNotEmpty()) {
                if (categoryComicsCache.size > 48) categoryComicsCache.clear()
                categoryComicsCache[cKey] = enriched
            }
            enriched
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            VeneraSearchResult(
                sourceKey = sourceKey,
                comics = emptyList(),
                error = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    suspend fun loadRankingComics(
        sourceKey: String,
        optionValue: String,
        page: Int = 1,
    ): VeneraSearchResult {
        return try {
            val rec = ensureSourceLoaded(sourceKey)
            val res = runtime.loadRankingComics(
                sourceKey = rec.key,
                sourceName = rec.name,
                optionValue = optionValue,
                page = page,
            )
            res.copy(comics = enrichCachedTags(res.comics))
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            VeneraSearchResult(
                sourceKey = sourceKey,
                comics = emptyList(),
                error = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    /**
     * Resolves a numeric comic ID (e.g. JM `114514` / `jm114514`, nhentai `177013`) or direct comic URL
     * across all enabled Venera sources via each source's `comic.idMatch` / `comic.link.linkToId`,
     * invoking [onResolved] as soon as each matching source returns its comic details.
     */
    suspend fun resolveDirectComicCandidates(
        rawInput: String,
        onResolved: suspend (VeneraComicSummary) -> Unit,
    ): List<VeneraComicSummary> = coroutineScope {
        val trimmed = rawInput.trim()
        if (trimmed.length < 3) return@coroutineScope emptyList()
        val looksUrl = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
        val looksDirectCode = looksUrl || Regex("^(?:jm)?\\d{3,10}$", RegexOption.IGNORE_CASE).matches(trimmed)
        val activeSources = _sources.value.filter { it.enabled }
        val matchedPairs = activeSources.mapNotNull { src ->
            val canTry = looksDirectCode || !src.idMatch.isNullOrBlank() || (looksUrl && src.linkDomains.isNotEmpty())
            if (!canTry) return@mapNotNull null
            runCatching {
                ensureSourceLoaded(src.key)
                val resolvedId = runtime.resolveDirectComicId(src.key, trimmed)
                if (!resolvedId.isNullOrBlank()) src to resolvedId else null
            }.getOrNull()
        }
        if (matchedPairs.isEmpty()) return@coroutineScope emptyList()
        // Each source gets its own fair post-mutex 9s timeout inside runtime.loadComicDetails so a
        // slow earlier source (e.g. JM) holding the QuickJS mutex never starves/times out later
        // sources (e.g. nhentai) before they even acquire the lock!
        val results = matchedPairs.map { (src, resolvedId) ->
            async(Dispatchers.IO) {
                runCatching {
                    val details = runtime.loadComicDetails(
                        sourceKey = src.key,
                        sourceName = src.name,
                        comicId = resolvedId,
                        timeoutMs = 9_000L,
                    )
                    if (details.title.isBlank() && details.cover.isBlank()) return@runCatching null
                    val flatTags = details.tags.values.flatten().distinct().take(12)
                    VeneraComicSummary(
                        sourceKey = src.key,
                        sourceName = src.name,
                        id = details.id.ifBlank { resolvedId },
                        title = details.title.ifBlank { "#$resolvedId" },
                        subtitle = details.subtitle.ifBlank {
                            details.tags["作者"]?.firstOrNull()
                                ?: details.tags["author"]?.firstOrNull()
                                ?: details.tags["artist"]?.firstOrNull()
                                ?: details.uploader.orEmpty()
                        },
                        cover = details.cover,
                        tags = flatTags,
                        description = details.description,
                        stars = details.stars,
                    )
                }.getOrNull()?.also { summary ->
                    onResolved(summary)
                }
            }
        }.awaitAll().filterNotNull()
        results
    }

    suspend fun loadComicComments(
        sourceKey: String,
        comicId: String,
        subId: String? = null,
        page: Int = 1,
        replyTo: String? = null,
    ): VeneraCommentsResult {
        return try {
            ensureSourceLoaded(sourceKey)
            runtime.loadComments(sourceKey, comicId, subId, page, replyTo)
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            VeneraCommentsResult(
                comments = emptyList(),
                error = t.message ?: t.javaClass.simpleName,
            )
        }
    }

    suspend fun loadEpisodeImages(sourceKey: String, comicId: String, epId: String?): List<String> {
        ensureSourceLoaded(sourceKey)
        return runtime.loadEpisodeImages(sourceKey, comicId, epId)
    }

    /**
     * Synchronous in-memory cache lookup so grid/list view switches & horizontal carousels
     * render already-decoded covers on Frame 0 with ZERO grey-placeholder flash!
     */
    private val knownMissingCovers = ConcurrentHashMap.newKeySet<String>()

    fun getCachedCoverBitmap(sourceKey: String, coverUrl: String): Bitmap? {
        if (coverUrl.isBlank()) return null
        val key = "$sourceKey::$coverUrl"
        return synchronized(coverBitmapCacheLock) { coverBitmapCache[key] }?.takeIf { !it.isRecycled }
    }

    fun isCoverKnownMissing(sourceKey: String, coverUrl: String): Boolean {
        if (coverUrl.isBlank()) return true
        return "$sourceKey::$coverUrl" in knownMissingCovers
    }

    private fun finalizeCoverBitmap(swBmp: Bitmap): Bitmap {
        // Extract vibrant cover accent ONCE on Dispatchers.IO while still software ARGB_8888,
        // then upload off-thread to GPU-resident Bitmap.Config.HARDWARE (0ms RenderThread upload,
        // ~50% less RAM) and pre-seed OnlineComicCoverAccentCache by identity for 0ms UI accent hit!
        val extractedAccent = runCatching { CoverAssetCache.extractVibrantColorPair(swBmp)?.first }.getOrNull()
        val hwBmp = swBmp.toHardwareBitmapOrSelf(recycleOriginal = true)
        if (extractedAccent != null) {
            OnlineComicCoverAccentCache.seedByBitmap(hwBmp, extractedAccent)
        }
        return hwBmp
    }

    private fun decodeDownsampledCover(
        decodeBounds: (BitmapFactory.Options) -> Unit,
        decodeBitmap: (BitmapFactory.Options) -> Bitmap?,
        maxEdgePx: Int = 720,
    ): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        decodeBounds(boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) {
            return decodeBitmap(BitmapFactory.Options())
        }
        var sample = 1
        while (maxOf(rawW / sample, rawH / sample) >= maxEdgePx * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = decodeBitmap(decodeOpts) ?: return null
        val maxCur = maxOf(decoded.width, decoded.height)
        if (maxCur <= maxEdgePx) return decoded
        val scale = maxEdgePx.toFloat() / maxCur.toFloat()
        val dstW = (decoded.width * scale).toInt().coerceAtLeast(1)
        val dstH = (decoded.height * scale).toInt().coerceAtLeast(1)
        val scaled = runCatching { Bitmap.createScaledBitmap(decoded, dstW, dstH, true) }.getOrNull()
        if (scaled != null && scaled !== decoded) {
            decoded.recycle()
            return scaled
        }
        return decoded
    }

    /**
     * Fetches and caches a thumbnail / cover bitmap (honoring `onThumbnailLoad` headers & cookies).
     * Downsamples to `<= 720px` max edge (still >1.8x native resolution for Grid & Detail covers)
     * so GPU texture uploads never thrash on 2000px+ source covers.
     */
    suspend fun loadCoverBitmap(sourceKey: String, coverUrl: String): Bitmap? {
        if (coverUrl.isBlank()) return null
        val cacheKey = "$sourceKey::$coverUrl"
        synchronized(coverBitmapCacheLock) { coverBitmapCache[cacheKey] }
            ?.takeIf { !it.isRecycled }
            ?.let { return it }
        if (cacheKey in knownMissingCovers) return null
        val ownedDeferred = CompletableDeferred<Bitmap?>()
        val existingDeferred = inFlightCoverLoads.putIfAbsent(cacheKey, ownedDeferred)
        if (existingDeferred != null) {
            return existingDeferred.await()
        }
        var result: Bitmap? = null
        try {
            result = withContext(Dispatchers.IO) {
                val diskFile = File(
                    File(imageCacheRootDir, "${safePathSegment(sourceKey)}/covers"),
                    "${sha1Hex(coverUrl)}.img",
                )
                if (diskFile.exists() && diskFile.length() > 64L) {
                    val finalized = coverDecodeSemaphore.withPermit {
                        val bmp = runCatching {
                            decodeDownsampledCover(
                                decodeBounds = { opts -> BitmapFactory.decodeFile(diskFile.absolutePath, opts) },
                                decodeBitmap = { opts -> BitmapFactory.decodeFile(diskFile.absolutePath, opts) },
                            )
                        }.getOrNull()
                        bmp?.let { finalizeCoverBitmap(it) }
                    }
                    if (finalized != null) {
                        putCoverBitmapLru(cacheKey, finalized)
                        return@withContext finalized
                    }
                }
                var cfg = runCatching {
                    ensureSourceLoaded(sourceKey)
                    runtime.resolveImageLoadConfig(sourceKey, coverUrl, isThumbnail = true)
                }.getOrElse { VeneraImageLoadConfig(url = coverUrl) }
                var body = cfg.bodyBase64?.let { VeneraCryptoBridge.decodeBase64(it) }
                var resp = runCatching { httpClient.execute(cfg.method, cfg.url, cfg.headers, body) }.getOrNull()
                    ?: return@withContext null
                if (isAuthChallengeImageResponse(resp) && tryAutoReLoginOnce(sourceKey)) {
                    cfg = runCatching {
                        runtime.resolveImageLoadConfig(sourceKey, coverUrl, isThumbnail = true)
                    }.getOrElse { VeneraImageLoadConfig(url = coverUrl) }
                    body = cfg.bodyBase64?.let { VeneraCryptoBridge.decodeBase64(it) }
                    resp = runCatching { httpClient.execute(cfg.method, cfg.url, cfg.headers, body) }.getOrNull()
                        ?: return@withContext null
                }
                if (resp.status !in 200..299 || resp.bodyBytes.isEmpty()) {
                    if (resp.status !in setOf(401, 402, 429) && resp.status < 500) {
                        knownMissingCovers.add(cacheKey)
                    }
                    return@withContext null
                }
                runCatching {
                    diskFile.parentFile?.mkdirs()
                    diskFile.writeBytes(resp.bodyBytes)
                }
                val finalized = coverDecodeSemaphore.withPermit {
                    val bmp = runCatching {
                        decodeDownsampledCover(
                            decodeBounds = { opts -> BitmapFactory.decodeByteArray(resp.bodyBytes, 0, resp.bodyBytes.size, opts) },
                            decodeBitmap = { opts -> BitmapFactory.decodeByteArray(resp.bodyBytes, 0, resp.bodyBytes.size, opts) },
                        )
                    }.getOrNull()
                    bmp?.let { finalizeCoverBitmap(it) }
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
            if (!ownedDeferred.isCompleted) {
                ownedDeferred.complete(result)
            }
        }
    }

    /**
     * Downloads, decrypts (`onResponse`), unscrambles (`modifyImage`), and caches a comic page to disk.
     * Guarantees the cached [File] is flushed to disk before returning.
     */
    suspend fun fetchAndCacheComicPage(
        sourceKey: String,
        comicId: String,
        epId: String,
        pageIndex: Int,
        imageUrl: String,
    ): File? {
        val display = fetchComicPageInternal(
            sourceKey = sourceKey,
            comicId = comicId,
            epId = epId,
            pageIndex = pageIndex,
            imageUrl = imageUrl,
            allowAsyncDiskPersist = false,
        ) ?: return null
        pendingComicDiskWrites[display.file.absolutePath]?.join()
        return display.file.takeIf { it.exists() && it.length() > 64L }
    }

    /**
     * Zero-copy fast display path for comic pages:
     * - For scrambled (`modifyImage`) pages, promotes the unscrambled `Bitmap` directly to an
     *   immutable GPU-resident `Bitmap.Config.HARDWARE` copy (`maxEdgePx = 1600`) and hands it to
     *   Reader immediately (skipping ~90ms JPEG encode + ~45ms JPEG re-decode), while persisting
     *   the JPEG cache file asynchronously on `Dispatchers.IO`.
     * - For unscrambled pages or disk-cache hits, returns the disk [File] so Reader's
     *   `ImageDecoder(ALLOCATOR_HARDWARE)` decodes straight to GPU without extra heap copies.
     */
    private fun isValidDecodableImageBytes(bytes: ByteArray): Boolean {
        if (bytes.size < 32) return false
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            opts.outWidth > 0 && opts.outHeight > 0
        }.getOrDefault(false)
    }

    private fun isValidDecodableImageFile(file: File): Boolean {
        if (!file.exists() || file.length() <= 64L) return false
        return runCatching {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            opts.outWidth > 0 && opts.outHeight > 0
        }.getOrDefault(false)
    }

    internal suspend fun fetchComicPageForDisplay(
        sourceKey: String,
        comicId: String,
        epId: String,
        pageIndex: Int,
        imageUrl: String,
        forceRefresh: Boolean = false,
    ): ComicPageDisplayResult? = fetchComicPageInternal(
        sourceKey = sourceKey,
        comicId = comicId,
        epId = epId,
        pageIndex = pageIndex,
        imageUrl = imageUrl,
        allowAsyncDiskPersist = true,
        forceRefresh = forceRefresh,
    )

    private suspend fun fetchComicPageInternal(
        sourceKey: String,
        comicId: String,
        epId: String,
        pageIndex: Int,
        imageUrl: String,
        allowAsyncDiskPersist: Boolean,
        forceRefresh: Boolean = false,
    ): ComicPageDisplayResult? {
        val epDir = File(
            imageCacheRootDir,
            "${safePathSegment(sourceKey)}/${safePathSegment(comicId)}/${safePathSegment(epId)}",
        )
        val outFile = File(epDir, "p_${pageIndex}_${sha1Hex(imageUrl).take(10)}.img")
        val dedupKey = outFile.absolutePath
        if (forceRefresh) {
            synchronized(unscrambledHandoffLock) { unscrambledHandoff.remove(dedupKey) }
            runCatching { if (outFile.exists()) outFile.delete() }
        }
        if (!forceRefresh && allowAsyncDiskPersist) {
            getUnscrambledHandoff(dedupKey)?.let { handoff ->
                return ComicPageDisplayResult(
                    file = outFile,
                    hardwareBitmap = handoff.bitmap,
                    rawWidth = handoff.rawWidth,
                    rawHeight = handoff.rawHeight,
                )
            }
        }
        if (!forceRefresh && outFile.exists()) {
            if (isValidDecodableImageFile(outFile)) {
                val handoff = if (allowAsyncDiskPersist) getUnscrambledHandoff(dedupKey) else null
                return ComicPageDisplayResult(
                    file = outFile,
                    hardwareBitmap = handoff?.bitmap,
                    rawWidth = handoff?.rawWidth ?: 0,
                    rawHeight = handoff?.rawHeight ?: 0,
                )
            } else {
                // Purge poisoned / truncated / HTML-error cached file so we re-download cleanly
                runCatching { outFile.delete() }
            }
        }

        val ownedDeferred = CompletableDeferred<ComicPageDisplayResult?>()
        val existingDeferred = inFlightComicPages.putIfAbsent(dedupKey, ownedDeferred)
        if (existingDeferred != null) {
            return existingDeferred.await()
        }
        var result: ComicPageDisplayResult? = null
        try {
            result = withContext(Dispatchers.IO) {
                if (!forceRefresh && outFile.exists()) {
                    if (isValidDecodableImageFile(outFile)) {
                        val handoff = getUnscrambledHandoff(dedupKey)
                        return@withContext ComicPageDisplayResult(
                            file = outFile,
                            hardwareBitmap = handoff?.bitmap,
                            rawWidth = handoff?.rawWidth ?: 0,
                            rawHeight = handoff?.rawHeight ?: 0,
                        )
                    } else {
                        runCatching { outFile.delete() }
                    }
                }
                ensureSourceLoaded(sourceKey)
                val maxAttempts = 3
                var attempt = 0
                var attemptedAutoReLogin = false
                while (attempt < maxAttempts) {
                    if (attempt > 0) {
                        delay(if (attempt == 1) 600L else 1400L)
                    }
                    val cfg = runCatching {
                        runtime.resolveImageLoadConfig(
                            sourceKey = sourceKey,
                            url = imageUrl,
                            comicId = comicId,
                            epId = epId,
                            isThumbnail = false,
                        )
                    }.getOrElse { VeneraImageLoadConfig(url = imageUrl) }
                    val reqBody = cfg.bodyBase64?.let { VeneraCryptoBridge.decodeBase64(it) }
                    val resp = withTimeoutOrNull(18_000L) {
                        runCatching { httpClient.execute(cfg.method, cfg.url, cfg.headers, reqBody) }.getOrNull()
                    }
                    if (resp != null && isAuthChallengeImageResponse(resp)) {
                        if (!attemptedAutoReLogin) {
                            attemptedAutoReLogin = true
                            if (tryAutoReLoginOnce(sourceKey, force = forceRefresh)) {
                                // Session refreshed (new JWT/cookie): immediately retry without burning an attempt.
                                continue
                            }
                        }
                        break
                    }
                    if (resp == null || resp.status !in 200..299 || resp.bodyBytes.isEmpty()) {
                        attempt++
                        continue
                    }
                    var bytes = resp.bodyBytes
                    val cbId = cfg.onResponseCallbackId
                    if (!cbId.isNullOrBlank()) {
                        bytes = runCatching { runtime.invokeOnResponse(cbId, bytes) }.getOrElse {
                            attempt++
                            continue
                        }
                    }
                    if (!isValidDecodableImageBytes(bytes)) {
                        // Reject HTML block pages / truncated streams so bad bytes never poison disk cache
                        attempt++
                        continue
                    }
                    val modifyScript = cfg.modifyImageScript
                    if (!modifyScript.isNullOrBlank()) {
                        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (decoded != null) {
                            val transformed = runtime.applyModifyImageScript(modifyScript, decoded)
                            if (transformed !== decoded && !decoded.isRecycled) decoded.recycle()
                            val rawW = transformed.width
                            val rawH = transformed.height
                            val (dstW, dstH) = computeBoundedImageTargetSize(rawW, rawH, maxEdgePx = 1600)
                            val scaledForDisplay = if (dstW != rawW || dstH != rawH) {
                                runCatching { Bitmap.createScaledBitmap(transformed, dstW, dstH, true) }.getOrNull() ?: transformed
                            } else {
                                transformed
                            }
                            val hwCopy = scaledForDisplay.toHardwareBitmapOrSelf(recycleOriginal = scaledForDisplay !== transformed)
                            val independentHw = hwCopy !== transformed && !hwCopy.isRecycled
                            if (independentHw) {
                                putUnscrambledHandoff(dedupKey, hwCopy, rawW, rawH)
                            }
                            if (allowAsyncDiskPersist && independentHw) {
                                val persistJob = backgroundDiskScope.launch {
                                    try {
                                        val encoded = VeneraBitmapImageStore().encodeJpegOrPng(transformed)
                                        epDir.mkdirs()
                                        val tmp = File(epDir, "${outFile.name}.tmp")
                                        tmp.writeBytes(encoded)
                                        if (!tmp.renameTo(outFile)) {
                                            outFile.writeBytes(encoded)
                                            tmp.delete()
                                        }
                                    } catch (_: Throwable) {
                                    } finally {
                                        if (!transformed.isRecycled) transformed.recycle()
                                        pendingComicDiskWrites.remove(dedupKey)
                                    }
                                }
                                pendingComicDiskWrites[dedupKey] = persistJob
                                return@withContext ComicPageDisplayResult(
                                    file = outFile,
                                    hardwareBitmap = hwCopy,
                                    rawWidth = rawW,
                                    rawHeight = rawH,
                                )
                            }
                            val store = VeneraBitmapImageStore()
                            bytes = store.encodeJpegOrPng(transformed)
                            if (!transformed.isRecycled) transformed.recycle()
                            epDir.mkdirs()
                            val tmp = File(epDir, "${outFile.name}.tmp")
                            tmp.writeBytes(bytes)
                            if (!tmp.renameTo(outFile)) {
                                outFile.writeBytes(bytes)
                                tmp.delete()
                            }
                            return@withContext ComicPageDisplayResult(
                                file = outFile,
                                hardwareBitmap = if (independentHw) hwCopy else null,
                                rawWidth = rawW,
                                rawHeight = rawH,
                            )
                        } else {
                            attempt++
                            continue
                        }
                    }
                    epDir.mkdirs()
                    val tmp = File(epDir, "${outFile.name}.tmp")
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(outFile)) {
                        outFile.writeBytes(bytes)
                        tmp.delete()
                    }
                    return@withContext ComicPageDisplayResult(file = outFile)
                }
                null
            }
            return result
        } finally {
            inFlightComicPages.remove(dedupKey, ownedDeferred)
            if (!ownedDeferred.isCompleted) {
                ownedDeferred.complete(result)
            }
        }
    }

    fun downloadCoverToFile(sourceKey: String, coverUrl: String, destFile: File): Boolean {
        if (coverUrl.isBlank()) return false
        return runCatching {
            val cached = File(
                File(imageCacheRootDir, "${safePathSegment(sourceKey)}/covers"),
                "${sha1Hex(coverUrl)}.img",
            )
            if (cached.exists() && cached.length() > 64L) {
                destFile.parentFile?.mkdirs()
                cached.copyTo(destFile, overwrite = true)
                return true
            }
            val resp = httpClient.execute("GET", coverUrl, emptyMap(), null)
            if (resp.status in 200..299 && resp.bodyBytes.isNotEmpty()) {
                destFile.parentFile?.mkdirs()
                destFile.writeBytes(resp.bodyBytes)
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }

    fun cachedCoverBitmapBytes(): Long = synchronized(coverBitmapCacheLock) { coverBitmapCacheBytes }

    fun trimMemory(level: Int) {
        if (level < 10) return
        if (level >= 15) {
            synchronized(unscrambledHandoffLock) {
                unscrambledHandoff.clear()
            }
        }
        val targetBytes = when {
            level >= 40 -> 0L
            level >= 20 -> 16L * 1024L * 1024L
            level >= 15 -> 12L * 1024L * 1024L
            else -> 24L * 1024L * 1024L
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

    fun close() {
        runtime.close()
        synchronized(coverBitmapCacheLock) {
            coverBitmapCache.clear()
            coverBitmapCacheBytes = 0L
        }
        synchronized(unscrambledHandoffLock) {
            unscrambledHandoff.clear()
        }
    }

    companion object {
        @Volatile
        private var instance: VeneraSourceRepository? = null

        fun trimMemoryIfInitialized(level: Int) {
            instance?.trimMemory(level)
        }

        fun getInstance(context: Context): VeneraSourceRepository {
            instance?.let { return it }
            return synchronized(this) {
                instance ?: VeneraSourceRepository(
                    sourcesRootDir = File(context.applicationContext.filesDir, "comic_sources"),
                    imageCacheRootDir = File(context.applicationContext.cacheDir, "web_comics"),
                ).also { instance = it }
            }
        }

        private fun safePathSegment(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(64).ifBlank { "x" }

        private fun sha1Hex(text: String): String {
            val digest = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
            return VeneraCryptoBridge.hexEncode(digest)
        }
    }
}
