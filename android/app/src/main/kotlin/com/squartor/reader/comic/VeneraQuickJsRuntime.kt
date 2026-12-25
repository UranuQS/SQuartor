package com.squartor.reader.comic

import android.graphics.Bitmap
import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.newSingleThreadContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

/**
 * Thread-safe QuickJS runtime hosting Venera-compatible `.js` comic sources:
 * - Isolates each source into its own [SourceEngineSlot] so multi-source search and concurrent
 *   source switching run in parallel with zero cross-source mutex blocking.
 * - Routes `onThumbnailLoad` / `onImageLoad` / `onResponse` through a zero-lock bypass (when a
 *   source defines no hook) or a dedicated fast-lane per-source `imageEngine` so slow explore /
 *   details / search calls NEVER block cover grids or comic reader page loads.
 * - Pools up to 3 pre-warmed QuickJS workers for `ImageLoadingConfig.modifyImage` unscrambling
 *   instead of creating/parsing/destroying a fresh QuickJS VM on every manga page.
 */
@OptIn(DelicateCoroutinesApi::class, ExperimentalCoroutinesApi::class)
internal class VeneraQuickJsRuntime(
    private val httpClient: VeneraHttpClient,
    private val cookieStore: VeneraCookieStore,
    private val storage: VeneraSourceStorage,
    private val onUiMessage: (String) -> Unit = {},
) {
    private class SourceEngineSlot(
        val sourceKey: String,
        val dispatcher: ExecutorCoroutineDispatcher,
        val engine: QuickJs,
        val normalizedScript: String,
        val className: String,
        val hasThumbnailLoadHook: Boolean,
        val hasImageLoadHook: Boolean,
    ) {
        val mutex = Mutex()
        val imageMutex = Mutex()
        @Volatile
        var imageDispatcher: ExecutorCoroutineDispatcher? = null
        @Volatile
        var imageEngine: QuickJs? = null

        fun closeImageEngineLocked() {
            runCatching { imageEngine?.close() }
            imageEngine = null
            runCatching { imageDispatcher?.close() }
            imageDispatcher = null
        }

        fun closeAll() {
            runCatching { engine.close() }
            runCatching { dispatcher.close() }
            closeImageEngineLocked()
        }
    }

    private class ModifyImageWorker(
        val dispatcher: ExecutorCoroutineDispatcher,
        val imageStore: VeneraBitmapImageStore,
        val engine: QuickJs,
    ) {
        fun close() {
            runCatching { imageStore.releaseExcept(null) }
            runCatching { engine.close() }
            runCatching { dispatcher.close() }
        }
    }

    private val htmlStore = VeneraHtmlDomStore()
    private val sourceSlots = ConcurrentHashMap<String, SourceEngineSlot>()
    private val onResponseOwners = ConcurrentHashMap<String, SourceEngineSlot>()
    private val asyncReqSeq = AtomicInteger(1)
    private val pendingAsyncCalls = ConcurrentHashMap<Int, CompletableDeferred<String>>()
    private val modifyWorkerPool = Channel<ModifyImageWorker>(capacity = MAX_MODIFY_WORKERS)
    private val modifyWorkerCreated = AtomicInteger(0)
    @Volatile
    private var closed = false

    private suspend fun createBootstrappedEngine(
        dispatcher: CoroutineDispatcher,
        imageStore: VeneraBitmapImageStore? = null,
        timeoutMs: Long = 25_000L,
    ): QuickJs {
        val engine = QuickJs.create(jobDispatcher = dispatcher)
        engine.evaluationTimeoutMillis = timeoutMs
        bindHostBridges(engine, imageStore = imageStore)
        engine.evaluate<Any?>(VeneraJsBootstrap.SCRIPT)
        return engine
    }

    private fun requireSlot(sourceKey: String): SourceEngineSlot =
        sourceSlots[sourceKey] ?: throw IllegalStateException("书源未加载：$sourceKey")

    private suspend inline fun <T> withSourceEngine(
        sourceKey: String,
        timeoutMs: Long,
        crossinline block: suspend (QuickJs) -> T,
    ): T {
        val slot = requireSlot(sourceKey)
        return slot.mutex.withLock {
            withContext(slot.dispatcher) {
                withTimeout(timeoutMs) {
                    block(slot.engine)
                }
            }
        }
    }

    private suspend fun ensureImageEngineLocked(slot: SourceEngineSlot): Pair<ExecutorCoroutineDispatcher, QuickJs> {
        val existingDisp = slot.imageDispatcher
        val existingEng = slot.imageEngine
        if (existingDisp != null && existingEng != null && !existingEng.isClosed) {
            return existingDisp to existingEng
        }
        slot.closeImageEngineLocked()
        val safeName = slot.sourceKey.replace(Regex("[^a-zA-Z0-9_]"), "_").take(14).ifBlank { "src" }
        val disp = newSingleThreadContext("SQuartorImg_$safeName")
        val eng = withContext(disp) {
            val created = createBootstrappedEngine(disp, imageStore = null, timeoutMs = 15_000L)
            val initWrapper = """
                (async function() {
                    ${slot.normalizedScript}
                    const __inst = new ${slot.className}();
                    ComicSource.sources[__inst.key] = __inst;
                    if (typeof __sqPrepareSourceInstance === "function") {
                        try { __sqPrepareSourceInstance(__inst); } catch (_) {}
                    }
                    if (typeof __inst.init === "function") {
                        try {
                            if (typeof __sqRunSourceInit === "function") {
                                await __sqRunSourceInit(__inst, 1800);
                            } else {
                                await Promise.race([
                                    Promise.resolve().then(() => __inst.init()).catch(() => {}),
                                    _async({ method: "delay", time: 1800 }),
                                ]);
                            }
                        } catch (_) {}
                    }
                    return "ok";
                })()
            """.trimIndent()
            evalAsyncStringLocked(created, initWrapper)
            created
        }
        slot.imageDispatcher = disp
        slot.imageEngine = eng
        return disp to eng
    }

    /** Invalidates the fast-lane image hook engine after a user changes source settings / CDN lines. */
    fun invalidateImageEngine(sourceKey: String) {
        val slot = sourceSlots[sourceKey] ?: return
        if (slot.imageMutex.tryLock()) {
            try {
                slot.closeImageEngineLocked()
            } finally {
                slot.imageMutex.unlock()
            }
        } else {
            // Engine currently mid-call; close on next ensure or force close flag by nulling reference safely.
            slot.imageEngine?.let { eng -> runCatching { eng.close() } }
        }
    }

    private suspend fun borrowModifyWorker(): ModifyImageWorker {
        modifyWorkerPool.tryReceive().getOrNull()?.let { existing ->
            if (!existing.engine.isClosed) return existing
            existing.close()
            modifyWorkerCreated.decrementAndGet()
        }
        while (true) {
            val cur = modifyWorkerCreated.get()
            if (cur < MAX_MODIFY_WORKERS) {
                if (modifyWorkerCreated.compareAndSet(cur, cur + 1)) {
                    val idx = cur + 1
                    val disp = newSingleThreadContext("SQuartorModImg_$idx")
                    val store = VeneraBitmapImageStore()
                    return try {
                        val eng = withContext(disp) {
                            createBootstrappedEngine(disp, imageStore = store, timeoutMs = 15_000L)
                        }
                        ModifyImageWorker(disp, store, eng)
                    } catch (t: Throwable) {
                        runCatching { disp.close() }
                        modifyWorkerCreated.decrementAndGet()
                        throw t
                    }
                }
            } else {
                val pooled = modifyWorkerPool.receive()
                if (!pooled.engine.isClosed) return pooled
                pooled.close()
                modifyWorkerCreated.decrementAndGet()
            }
        }
    }

    private fun returnModifyWorker(worker: ModifyImageWorker, healthy: Boolean) {
        if (!healthy || closed || worker.engine.isClosed) {
            worker.close()
            modifyWorkerCreated.decrementAndGet()
            return
        }
        if (modifyWorkerPool.trySend(worker).isFailure) {
            worker.close()
            modifyWorkerCreated.decrementAndGet()
        }
    }

    companion object {
        private const val MAX_MODIFY_WORKERS = 3
    }

    private fun bindHostBridges(engine: QuickJs, imageStore: VeneraBitmapImageStore?) {
        engine.function("__sqSync") { args ->
            val raw = args.firstOrNull()?.toString() ?: return@function ""
            handleSyncBridge(raw, imageStore)
        }
        engine.asyncFunction("__sqAsync") { args ->
            val raw = args.firstOrNull()?.toString() ?: return@asyncFunction ""
            handleAsyncBridge(raw)
        }
        engine.function("__sqResolve") { args ->
            val reqId = (args.getOrNull(0) as? Number)?.toInt() ?: return@function Unit
            val value = args.getOrNull(1)?.toString().orEmpty()
            pendingAsyncCalls.remove(reqId)?.complete(value)
        }
        engine.function("__sqReject") { args ->
            val reqId = (args.getOrNull(0) as? Number)?.toInt() ?: return@function Unit
            val msg = args.getOrNull(1)?.toString().orEmpty().ifBlank { "JS Promise rejected" }
            pendingAsyncCalls.remove(reqId)?.completeExceptionally(IllegalStateException(msg))
        }
    }

    private suspend fun evalAsyncStringLocked(engine: QuickJs, jsExpr: String): String {
        val reqId = asyncReqSeq.getAndIncrement()
        val deferred = CompletableDeferred<String>()
        pendingAsyncCalls[reqId] = deferred
        try {
            val wrapped = """
                (async () => {
                    try {
                        const __res = await ($jsExpr);
                        __sqResolve($reqId, __res == null ? "" : String(__res));
                    } catch (__e) {
                        __sqReject($reqId, (__e && __e.message) ? String(__e.message) : String(__e));
                    }
                })();
            """.trimIndent()
            engine.evaluate<Any?>(wrapped)
            return deferred.await()
        } finally {
            pendingAsyncCalls.remove(reqId)
        }
    }

    private fun wrapOk(value: Any?): String = JSONObject().apply {
        put("value", value ?: JSONObject.NULL)
    }.toString()

    private fun wrapErr(message: String): String = JSONObject().apply {
        put("__error", message)
    }.toString()

    private fun handleSyncBridge(rawJson: String, imageStore: VeneraBitmapImageStore?): String {
        return try {
            val payload = JSONObject(rawJson)
            when (val method = payload.optString("method", "")) {
                "convert" -> wrapOk(handleConvert(payload))
                "html" -> wrapOk(htmlStore.handle(payload))
                "cookie" -> wrapOk(handleCookie(payload))
                "load_data" -> {
                    val key = payload.optString("key", "")
                    val dk = payload.optString("data_key", "")
                    wrapOk(storage.loadData(key, dk))
                }
                "save_data" -> {
                    val key = payload.optString("key", "")
                    val dk = payload.optString("data_key", "")
                    val data = if (payload.isNull("data")) null else payload.opt("data")
                    storage.saveData(key, dk, data)
                    wrapOk(null)
                }
                "delete_data" -> {
                    storage.deleteData(payload.optString("key", ""), payload.optString("data_key", ""))
                    wrapOk(null)
                }
                "load_setting" -> {
                    val key = payload.optString("key", "")
                    val sk = payload.optString("setting_key", "")
                    val def = if (payload.isNull("default_value")) null else payload.opt("default_value")
                    wrapOk(storage.loadSetting(key, sk, def))
                }
                "isLogged" -> wrapOk(storage.isLogged(payload.optString("key", "")))
                "uuid" -> wrapOk(createVeneraUuid())
                "random" -> {
                    val type = payload.optString("type", "int")
                    if (type == "double") {
                        val min = payload.optDouble("min", 0.0)
                        val max = payload.optDouble("max", 1.0)
                        wrapOk(if (max > min) Random.nextDouble(min, max) else min)
                    } else {
                        val min = payload.optInt("min", 0)
                        val max = payload.optInt("max", 100)
                        wrapOk(if (max >= min) Random.nextInt(min, max + 1) else min)
                    }
                }
                "getLocale" -> {
                    val loc = Locale.getDefault()
                    val code = if (loc.country.isNotBlank()) "${loc.language}_${loc.country}" else "zh_CN"
                    wrapOk(code)
                }
                "getPlatform" -> wrapOk("android")
                "image" -> wrapOk(imageStore?.handle(payload))
                "UI" -> {
                    if (payload.optString("function") == "showMessage") {
                        val msg = payload.optString("message", "")
                        if (msg.isNotBlank()) onUiMessage(msg)
                    }
                    wrapOk(null)
                }
                "log" -> {
                    val level = payload.optString("level", "info")
                    val content = payload.optString("content", "")
                    if (content.isNotBlank() && (level == "warn" || level == "error")) {
                        runCatching { android.util.Log.w("VeneraJS", content.take(400)) }
                    }
                    wrapOk(null)
                }
                "setClipboard", "getClipboard" -> wrapOk(null)
                else -> wrapOk(null)
            }
        } catch (t: Throwable) {
            wrapErr(t.message ?: t.javaClass.simpleName)
        }
    }

    private suspend fun handleAsyncBridge(rawJson: String): String {
        return try {
            val payload = JSONObject(rawJson)
            when (payload.optString("method", "")) {
                "delay" -> {
                    val ms = payload.optLong("time", 0L).coerceIn(0L, 15_000L)
                    if (ms > 0L) delay(ms)
                    wrapOk(null)
                }
                "http" -> {
                    val httpMethod = payload.optString("http_method", "GET")
                    val url = payload.optString("url", "")
                    val headersObj = payload.optJSONObject("headers")
                    val headers = linkedMapOf<String, String>()
                    if (headersObj != null) {
                        val it = headersObj.keys()
                        while (it.hasNext()) {
                            val k = it.next()
                            headers[k] = headersObj.optString(k, "")
                        }
                    }
                    val bodyBytes = payload.optString("dataB64")
                        .takeIf { !payload.isNull("dataB64") && it.isNotEmpty() }
                        ?.let { VeneraCryptoBridge.decodeBase64(it) }
                    val wantBytes = payload.optBoolean("bytes", false)
                    val resp = withContext(Dispatchers.IO) {
                        httpClient.execute(httpMethod, url, headers, bodyBytes)
                    }
                    val respHeaders = JSONObject().apply {
                        resp.headers.forEach { (k, v) -> put(k, v) }
                    }
                    val resJson = JSONObject().apply {
                        put("status", resp.status)
                        put("headers", respHeaders)
                        if (wantBytes) {
                            put("bodyB64", VeneraCryptoBridge.encodeBase64(resp.bodyBytes))
                        } else {
                            put("body", String(resp.bodyBytes, Charsets.UTF_8))
                        }
                    }
                    wrapOk(resJson)
                }
                else -> wrapOk(null)
            }
        } catch (t: Throwable) {
            wrapErr(t.message ?: t.javaClass.simpleName)
        }
    }

    private fun handleConvert(payload: JSONObject): String {
        val type = payload.optString("type", "")
        return when (type) {
            "utf8ToB64" -> VeneraCryptoBridge.encodeBase64(payload.optString("value", "").toByteArray(Charsets.UTF_8))
            "b64ToUtf8" -> String(VeneraCryptoBridge.decodeBase64(payload.optString("value", "")), Charsets.UTF_8)
            "hexEncode" -> VeneraCryptoBridge.hexEncode(VeneraCryptoBridge.decodeBase64(payload.optString("value", "")))
            "md5" -> VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.digest("MD5", VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))))
            "sha1" -> VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.digest("SHA-1", VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))))
            "sha256" -> VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.digest("SHA-256", VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))))
            "sha512" -> VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.digest("SHA-512", VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))))
            "hmac" -> {
                val key = VeneraCryptoBridge.decodeBase64(payload.optString("key", ""))
                val value = VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))
                VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.hmac(key, value, payload.optString("hash", "sha256")))
            }
            "hmacString" -> {
                val key = VeneraCryptoBridge.decodeBase64(payload.optString("key", ""))
                val value = VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))
                VeneraCryptoBridge.hexEncode(VeneraCryptoBridge.hmac(key, value, payload.optString("hash", "sha256")))
            }
            "decryptAesEcb" -> {
                val value = VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))
                val key = VeneraCryptoBridge.decodeBase64(payload.optString("key", ""))
                VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.decryptAesEcb(value, key))
            }
            "decryptAesCbc" -> {
                val value = VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))
                val key = VeneraCryptoBridge.decodeBase64(payload.optString("key", ""))
                val iv = VeneraCryptoBridge.decodeBase64(payload.optString("iv", ""))
                VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.decryptAesCbc(value, key, iv))
            }
            "decryptAesCfb" -> {
                val value = VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))
                val key = VeneraCryptoBridge.decodeBase64(payload.optString("key", ""))
                val iv = VeneraCryptoBridge.decodeBase64(payload.optString("iv", ""))
                VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.decryptAesCfb(value, key, iv))
            }
            "decryptAesOfb" -> {
                val value = VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))
                val key = VeneraCryptoBridge.decodeBase64(payload.optString("key", ""))
                val iv = VeneraCryptoBridge.decodeBase64(payload.optString("iv", ""))
                VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.decryptAesOfb(value, key, iv))
            }
            "decryptRsa" -> {
                val value = VeneraCryptoBridge.decodeBase64(payload.optString("value", ""))
                val key = VeneraCryptoBridge.decodeBase64(payload.optString("key", ""))
                VeneraCryptoBridge.encodeBase64(VeneraCryptoBridge.decryptRsa(value, key))
            }
            else -> ""
        }
    }

    private fun handleCookie(payload: JSONObject): Any? {
        val fn = payload.optString("function", "")
        val url = payload.optString("url", "")
        return when (fn) {
            "set" -> {
                val arr = payload.optJSONArray("cookies")
                val list = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            add(
                                VeneraCookie(
                                    name = o.optString("name", ""),
                                    value = o.optString("value", ""),
                                    domain = o.optString("domain", ""),
                                    path = o.optString("path", "/"),
                                    expiresAtMillis = if (o.isNull("expiresAtMillis")) null else o.optLong("expiresAtMillis"),
                                    secure = o.optBoolean("secure", false),
                                    httpOnly = o.optBoolean("httpOnly", false),
                                    hostOnly = o.optBoolean("hostOnly", false),
                                ),
                            )
                        }
                    }
                }
                cookieStore.setCookies(url, list)
                null
            }
            "get" -> {
                JSONArray().apply {
                    cookieStore.getCookies(url).forEach { c ->
                        put(JSONObject().apply {
                            put("name", c.name)
                            put("value", c.value)
                            put("domain", c.domain)
                            put("path", c.path)
                            put("expiresAtMillis", c.expiresAtMillis ?: JSONObject.NULL)
                            put("secure", c.secure)
                            put("httpOnly", c.httpOnly)
                            put("hostOnly", c.hostOnly)
                        })
                    }
                }
            }
            "delete" -> {
                cookieStore.deleteCookies(url)
                null
            }
            else -> null
        }
    }

    /**
     * Parses, instantiates, and registers a Venera `.js` comic source script in QuickJS,
     * returning the inspected [VeneraSourceRecord].
     */
    suspend fun registerSourceScript(
        scriptText: String,
        scriptFileName: String = "",
        repoUrl: String = "",
        description: String = "",
        enabled: Boolean = true,
    ): VeneraSourceRecord {
        val normalized = scriptText.replace("\r\n", "\n")
        val classMatch = Regex("""^\s*class\s+([A-Za-z_$][A-Za-z0-9_$]*)\s+extends\s+ComicSource\b""", RegexOption.MULTILINE)
            .find(normalized)
            ?: Regex("""^\s*class\s+([A-Za-z_$][A-Za-z0-9_$]*)\b""", RegexOption.MULTILINE).find(normalized)
            ?: throw IllegalArgumentException("无法识别书源类声明（未找到 `class ... extends ComicSource`）")
        val className = classMatch.groupValues[1]
        val threadLabel = className.take(14).ifBlank { "src" }
        val disp = newSingleThreadContext("SQuartorQjs_$threadLabel")
        var createdEngine: QuickJs? = null
        return try {
            val obj = withContext(disp) {
                withTimeout(20_000L) {
                    val engine = createBootstrappedEngine(disp, imageStore = null, timeoutMs = 25_000L)
                    createdEngine = engine
                    val wrapper = """
                        (async function() {
                            $normalized
                            const __inst = new $className();
                            if (!__inst.key || !__inst.name) {
                                throw new Error("书源缺少必填字段 key 或 name");
                            }
                            ComicSource.sources[__inst.key] = __inst;
                            if (typeof __sqPrepareSourceInstance === "function") {
                                try { __sqPrepareSourceInstance(__inst); } catch (_) {}
                            }
                            if (typeof __inst.init === "function") {
                                try {
                                    if (typeof __sqRunSourceInit === "function") {
                                        await __sqRunSourceInit(__inst, 3500);
                                    } else {
                                        await Promise.race([
                                            Promise.resolve().then(() => __inst.init()).catch(() => {}),
                                            _async({ method: "delay", time: 3500 }),
                                        ]);
                                    }
                                } catch (_) {}
                            }
                            return __sqInspectSource(__inst);
                        })()
                    """.trimIndent()
                    val metaJson = evalAsyncStringLocked(engine, wrapper)
                    JSONObject(metaJson)
                }
            }
            val key = obj.optString("key", "").trim()
            val slot = SourceEngineSlot(
                sourceKey = key,
                dispatcher = disp,
                engine = createdEngine!!,
                normalizedScript = normalized,
                className = className,
                hasThumbnailLoadHook = obj.optBoolean("hasThumbnailLoadHook", true),
                hasImageLoadHook = obj.optBoolean("hasImageLoadHook", true),
            )
            sourceSlots.put(key, slot)?.closeAll()
            parseInspectedRecord(
                obj = obj,
                scriptFileName = scriptFileName.ifBlank { "${key}.js" },
                repoUrl = repoUrl,
                description = description,
                enabled = enabled,
            )
        } catch (t: Throwable) {
            runCatching { createdEngine?.close() }
            runCatching { disp.close() }
            throw t
        }
    }

    private fun parseInspectedRecord(
        obj: JSONObject,
        scriptFileName: String,
        repoUrl: String,
        description: String,
        enabled: Boolean,
    ): VeneraSourceRecord {
        val key = obj.optString("key", "")
        val base = VeneraSourceRecord.fromJson(
            JSONObject().apply {
                put("key", key)
                put("name", obj.optString("name", key))
                put("version", obj.optString("version", "1.0.0"))
                put("minAppVersion", obj.optString("minAppVersion", "1.0.0"))
                put("updateUrl", obj.optString("url", ""))
                put("repoUrl", repoUrl)
                put("description", description)
                put("enabled", enabled)
                put("scriptFileName", scriptFileName)
                put("hasSearch", obj.optBoolean("hasSearch", true))
                put("hasComments", obj.optBoolean("hasComments", false))
                put("idMatch", if (obj.isNull("idMatch")) JSONObject.NULL else obj.optString("idMatch"))
                put("linkDomains", obj.optJSONArray("linkDomains") ?: JSONArray())
                put("hasAccount", obj.optBoolean("hasAccount", false))
                put("hasPasswordLogin", obj.optBoolean("hasPasswordLogin", false))
                put("hasWebviewLogin", obj.optBoolean("hasWebviewLogin", false))
                put("webviewLoginUrl", obj.optString("webviewLoginUrl", ""))
                put("hasCookieLogin", obj.optBoolean("hasCookieLogin", false))
                put("cookieLoginFields", obj.optJSONArray("cookieLoginFields") ?: JSONArray())
                put("registerWebsite", if (obj.isNull("registerWebsite")) JSONObject.NULL else obj.optString("registerWebsite"))
                put("isLoggedIn", storage.isLogged(key))
                put("loggedInUsername", storage.loggedUsername(key))
                put("settingsSchema", obj.optJSONArray("settingsSchema") ?: JSONArray())
                put("searchOptions", obj.optJSONArray("searchOptions") ?: JSONArray())
                put("explorePages", obj.optJSONArray("explorePages") ?: JSONArray())
                put("installedAtMillis", System.currentTimeMillis())
                put("updatedAtMillis", System.currentTimeMillis())
            },
        )
        return base
    }

    suspend fun unregisterSource(sourceKey: String) {
        val removed = sourceSlots.remove(sourceKey) ?: return
        removed.mutex.withLock {
            removed.imageMutex.withLock {
                removed.closeAll()
            }
        }
    }

    private fun parseComicListFromResult(
        sourceKey: String,
        sourceName: String,
        obj: JSONObject,
    ): VeneraSearchResult {
        val arr = obj.optJSONArray("comics") ?: JSONArray()
        val comics = buildList {
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val tagsArr = c.optJSONArray("tags")
                val tags = buildList {
                    if (tagsArr != null) {
                        for (j in 0 until tagsArr.length()) {
                            val t = tagsArr.optString(j, "")
                            if (t.isNotEmpty()) add(t)
                        }
                    }
                }
                add(
                    VeneraComicSummary(
                        sourceKey = sourceKey,
                        sourceName = sourceName,
                        id = c.optString("id", ""),
                        title = c.optString("title", ""),
                        subtitle = c.optString("subtitle", ""),
                        cover = c.optString("cover", ""),
                        tags = tags,
                        description = c.optString("description", ""),
                        maxPage = if (c.isNull("maxPage")) null else c.optInt("maxPage"),
                        language = if (c.isNull("language")) null else c.optString("language"),
                        stars = if (c.isNull("stars")) null else c.optDouble("stars"),
                    ),
                )
            }
        }
        return VeneraSearchResult(
            sourceKey = sourceKey,
            comics = comics,
            maxPage = if (obj.isNull("maxPage")) null else obj.optInt("maxPage"),
            nextToken = if (obj.isNull("nextToken")) null else obj.optString("nextToken"),
        )
    }

    suspend fun search(
        sourceKey: String,
        sourceName: String,
        keyword: String,
        options: List<String?>,
        page: Int,
        nextToken: String?,
    ): VeneraSearchResult = withSourceEngine(sourceKey, timeoutMs = 30_000L) { engine ->
        val optsJson = JSONArray().apply {
            options.forEach { if (it == null) put(JSONObject.NULL) else put(it) }
        }.toString()
        val call = "__sqSearch(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(keyword)}, ${JSONObject.quote(optsJson)}, $page, ${if (nextToken == null) "null" else JSONObject.quote(nextToken)})"
        val raw = evalAsyncStringLocked(engine, call)
        parseComicListFromResult(sourceKey, sourceName, JSONObject(raw))
    }

    suspend fun loadExplore(
        sourceKey: String,
        sourceName: String,
        exploreIndex: Int,
        page: Int = 1,
    ): VeneraSearchResult = withSourceEngine(sourceKey, timeoutMs = 30_000L) { engine ->
        val call = "__sqLoadExplore(${JSONObject.quote(sourceKey)}, $exploreIndex, $page)"
        val raw = evalAsyncStringLocked(engine, call)
        parseComicListFromResult(sourceKey, sourceName, JSONObject(raw))
    }

    suspend fun resolveTagAction(
        sourceKey: String,
        namespace: String,
        tag: String,
        altTag: String? = null,
    ): VeneraTagAction = withSourceEngine(sourceKey, timeoutMs = 10_000L) { engine ->
        val altArg = if (altTag == null) "null" else JSONObject.quote(altTag)
        val call = "__sqResolveTagAction(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(namespace)}, ${JSONObject.quote(tag)}, $altArg)"
        val raw = evalAsyncStringLocked(engine, call)
        val obj = JSONObject(raw)
        VeneraTagAction(
            action = obj.optString("action", "search"),
            keyword = obj.optString("keyword", tag).ifBlank { tag },
            param = obj.optString("param").takeIf { it.isNotEmpty() && !obj.isNull("param") },
        )
    }

    suspend fun matchCategoryByName(
        sourceKey: String,
        keyword: String,
        altKeyword: String? = null,
    ): VeneraTagAction? = withSourceEngine(sourceKey, timeoutMs = 5_000L) { engine ->
        val altArg = if (altKeyword == null) "null" else JSONObject.quote(altKeyword)
        val raw = engine.evaluate<String>(
            "__sqMatchCategoryByName(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(keyword)}, $altArg)",
        ).trim()
        if (raw.isEmpty()) return@withSourceEngine null
        val obj = JSONObject(raw)
        VeneraTagAction(
            action = obj.optString("action", "category"),
            keyword = obj.optString("keyword", keyword).ifBlank { keyword },
            param = obj.optString("param").takeIf { it.isNotEmpty() && !obj.isNull("param") },
        )
    }

    suspend fun loadCategoryComics(
        sourceKey: String,
        sourceName: String,
        category: String,
        param: String? = null,
        options: List<String> = emptyList(),
        page: Int = 1,
    ): VeneraSearchResult = withSourceEngine(sourceKey, timeoutMs = 30_000L) { engine ->
        val optsJson = JSONArray().apply { options.forEach { put(it) } }.toString()
        val paramArg = if (param == null) "null" else JSONObject.quote(param)
        val call = "__sqLoadCategory(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(category)}, $paramArg, ${JSONObject.quote(optsJson)}, $page)"
        val raw = evalAsyncStringLocked(engine, call)
        parseComicListFromResult(sourceKey, sourceName, JSONObject(raw))
    }

    suspend fun getCategorySchema(sourceKey: String): VeneraCategorySchema =
        withSourceEngine(sourceKey, timeoutMs = 15_000L) { engine ->
            val call = "__sqGetCategorySchema(${JSONObject.quote(sourceKey)})"
            val raw = evalAsyncStringLocked(engine, call)
            val obj = JSONObject(raw)
                val partsArr = obj.optJSONArray("parts")
                val parts = buildList {
                    if (partsArr != null) {
                        for (i in 0 until partsArr.length()) {
                            val p = partsArr.optJSONObject(i) ?: continue
                            val itemType = p.optString("itemType", "category")
                            val itemsArr = p.optJSONArray("items")
                            val items = buildList {
                                if (itemsArr != null) {
                                    for (j in 0 until itemsArr.length()) {
                                        val itObj = itemsArr.optJSONObject(j) ?: continue
                                        val lbl = itObj.optString("label", "").trim()
                                        if (lbl.isEmpty()) continue
                                        add(
                                            VeneraCategoryItem(
                                                label = lbl,
                                                displayLabel = itObj.optString("displayLabel", lbl).ifBlank { lbl },
                                                param = itObj.optString("param").takeIf { it.isNotEmpty() && !itObj.isNull("param") },
                                                itemType = itObj.optString("itemType", itemType).ifBlank { itemType },
                                            ),
                                        )
                                    }
                                }
                            }
                            if (items.isNotEmpty()) {
                                add(
                                    VeneraCategoryPart(
                                        name = p.optString("name", ""),
                                        itemType = itemType,
                                        items = items,
                                    ),
                                )
                            }
                        }
                    }
                }
                val optGroupsArr = obj.optJSONArray("optionGroups")
                val optionGroups = buildList {
                    if (optGroupsArr != null) {
                        for (i in 0 until optGroupsArr.length()) {
                            val g = optGroupsArr.optJSONObject(i) ?: continue
                            val optsArr = g.optJSONArray("options")
                            val opts = buildList {
                                if (optsArr != null) {
                                    for (j in 0 until optsArr.length()) {
                                        val o = optsArr.optJSONObject(j) ?: continue
                                        add(
                                            VeneraSettingOption(
                                                value = o.optString("value", ""),
                                                text = o.optString("text", ""),
                                            ),
                                        )
                                    }
                                }
                            }
                            val showArr = g.optJSONArray("showWhen")
                            val showWhen = buildList {
                                if (showArr != null) {
                                    for (j in 0 until showArr.length()) {
                                        val s = showArr.optString(j, "")
                                        if (s.isNotEmpty()) add(s)
                                    }
                                }
                            }
                            val notShowArr = g.optJSONArray("notShowWhen")
                            val notShowWhen = buildList {
                                if (notShowArr != null) {
                                    for (j in 0 until notShowArr.length()) {
                                        val s = notShowArr.optString(j, "")
                                        if (s.isNotEmpty()) add(s)
                                    }
                                }
                            }
                            if (opts.isNotEmpty()) {
                                add(
                                    VeneraCategoryOptionGroup(
                                        options = opts,
                                        showWhen = showWhen,
                                        notShowWhen = notShowWhen,
                                    ),
                                )
                            }
                        }
                    }
                }
                val rankOptsArr = obj.optJSONArray("rankingOptions")
                val rankingOptions = buildList {
                    if (rankOptsArr != null) {
                        for (i in 0 until rankOptsArr.length()) {
                            val o = rankOptsArr.optJSONObject(i) ?: continue
                            add(
                                VeneraSettingOption(
                                    value = o.optString("value", ""),
                                    text = o.optString("text", ""),
                                ),
                            )
                        }
                    }
                }
            VeneraCategorySchema(
                sourceKey = sourceKey,
                title = obj.optString("title", ""),
                supportsCategory = obj.optBoolean("supportsCategory", false),
                parts = parts,
                optionGroups = optionGroups,
                supportsDedicatedRanking = obj.optBoolean("supportsDedicatedRanking", false),
                rankingOptions = rankingOptions,
            )
        }

    suspend fun loadRankingComics(
        sourceKey: String,
        sourceName: String,
        optionValue: String,
        page: Int = 1,
    ): VeneraSearchResult = withSourceEngine(sourceKey, timeoutMs = 30_000L) { engine ->
        val call = "__sqLoadRanking(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(optionValue)}, $page)"
        val raw = evalAsyncStringLocked(engine, call)
        parseComicListFromResult(sourceKey, sourceName, JSONObject(raw))
    }

    suspend fun loadComments(
        sourceKey: String,
        comicId: String,
        subId: String? = null,
        page: Int = 1,
        replyTo: String? = null,
    ): VeneraCommentsResult = withSourceEngine(sourceKey, timeoutMs = 25_000L) { engine ->
        val subArg = if (subId == null) "null" else JSONObject.quote(subId)
        val replyArg = if (replyTo.isNullOrBlank()) "null" else JSONObject.quote(replyTo)
        val call = "__sqLoadComments(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(comicId)}, $subArg, $page, $replyArg)"
        val raw = evalAsyncStringLocked(engine, call)
        val obj = JSONObject(raw)
        val supported = obj.optBoolean("supported", true)
        val arr = obj.optJSONArray("comments") ?: JSONArray()
        val list = buildList {
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val content = c.optString("content", "").trim()
                if (content.isEmpty()) continue
                add(
                    VeneraComicComment(
                        id = c.optString("id", "cm_${page}_$i"),
                        userName = c.optString("userName", "匿名读者"),
                        avatar = c.optString("avatar").takeIf { it.isNotEmpty() && !c.isNull("avatar") },
                        content = content,
                        time = c.optString("time").takeIf { it.isNotEmpty() && !c.isNull("time") },
                        replyCount = if (c.isNull("replyCount") || !c.has("replyCount")) null else c.optInt("replyCount"),
                        score = if (c.isNull("score") || !c.has("score")) null else c.optInt("score"),
                    ),
                )
            }
        }
        VeneraCommentsResult(
            comments = list,
            maxPage = if (obj.isNull("maxPage")) null else obj.optInt("maxPage"),
            supported = supported,
        )
    }

    suspend fun resolveDirectComicId(
        sourceKey: String,
        rawInput: String,
    ): String? = withSourceEngine(sourceKey, timeoutMs = 5_000L) { engine ->
        val res = engine.evaluate<String>(
            "__sqResolveDirectId(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(rawInput)})",
        ).trim()
        res.takeIf { it.isNotEmpty() }
    }

    suspend fun loadComicDetails(
        sourceKey: String,
        sourceName: String,
        comicId: String,
        timeoutMs: Long = 30_000L,
    ): VeneraComicDetails = withSourceEngine(sourceKey, timeoutMs = timeoutMs) { engine ->
        val raw = evalAsyncStringLocked(
            engine,
            "__sqLoadInfo(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(comicId)})",
        )
        val obj = JSONObject(raw)
        val tagsMap = linkedMapOf<String, List<String>>()
        val tagsObj = obj.optJSONObject("tags")
        if (tagsObj != null) {
            val it = tagsObj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val arr = tagsObj.optJSONArray(k)
                val vals = buildList {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val v = arr.optString(i, "")
                            if (v.isNotEmpty()) add(v)
                        }
                    }
                }
                if (vals.isNotEmpty()) tagsMap[k] = vals
            }
        }
        val chArr = obj.optJSONArray("chapters") ?: JSONArray()
        val chapters = buildList {
            for (i in 0 until chArr.length()) {
                val co = chArr.optJSONObject(i) ?: continue
                add(
                    VeneraComicChapter(
                        id = co.optString("id", "$i"),
                        title = co.optString("title", "第 ${i + 1} 话"),
                        index = co.optInt("index", i),
                    ),
                )
            }
        }
        VeneraComicDetails(
            sourceKey = sourceKey,
            sourceName = sourceName,
            id = comicId,
            title = obj.optString("title", ""),
            subtitle = obj.optString("subtitle", ""),
            cover = obj.optString("cover", ""),
            description = obj.optString("description", ""),
            tags = tagsMap,
            chapters = chapters,
            uploader = if (obj.isNull("uploader")) null else obj.optString("uploader"),
            updateTime = if (obj.isNull("updateTime")) null else obj.optString("updateTime"),
            stars = if (obj.isNull("stars")) null else obj.optDouble("stars"),
            url = if (obj.isNull("url")) null else obj.optString("url"),
            subId = obj.optString("subId").takeIf { it.isNotEmpty() && !obj.isNull("subId") },
        )
    }

    suspend fun loadEpisodeImages(
        sourceKey: String,
        comicId: String,
        epId: String?,
    ): List<String> = withSourceEngine(sourceKey, timeoutMs = 30_000L) { engine ->
        val raw = evalAsyncStringLocked(
            engine,
            "__sqLoadEp(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(comicId)}, ${if (epId == null) "null" else JSONObject.quote(epId)})",
        )
        val arr = JSONObject(raw).optJSONArray("images") ?: JSONArray()
        buildList {
            for (i in 0 until arr.length()) {
                val u = arr.optString(i, "")
                if (u.isNotBlank()) add(u)
            }
        }
    }

    suspend fun resolveImageLoadConfig(
        sourceKey: String,
        url: String,
        comicId: String = "",
        epId: String = "",
        isThumbnail: Boolean = false,
    ): VeneraImageLoadConfig {
        val slot = sourceSlots[sourceKey] ?: return VeneraImageLoadConfig(url = url)
        if (isThumbnail && !slot.hasThumbnailLoadHook) return VeneraImageLoadConfig(url = url)
        if (!isThumbnail && !slot.hasImageLoadHook) return VeneraImageLoadConfig(url = url)
        return slot.imageMutex.withLock {
            val (disp, engine) = ensureImageEngineLocked(slot)
            withContext(disp) {
                withTimeout(15_000L) {
                    val raw = evalAsyncStringLocked(
                        engine,
                        "__sqImageConfig(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(url)}, ${JSONObject.quote(comicId)}, ${JSONObject.quote(epId)}, $isThumbnail)",
                    )
                    val obj = JSONObject(raw)
                    val headers = linkedMapOf<String, String>()
                    val ho = obj.optJSONObject("headers")
                    if (ho != null) {
                        val it = ho.keys()
                        while (it.hasNext()) {
                            val k = it.next()
                            headers[k] = ho.optString(k, "")
                        }
                    }
                    val cbId = if (obj.isNull("onResponseCallbackId")) null else obj.optString("onResponseCallbackId")
                    if (!cbId.isNullOrBlank()) {
                        if (onResponseOwners.size > 256) onResponseOwners.clear()
                        onResponseOwners[cbId] = slot
                    }
                    VeneraImageLoadConfig(
                        url = obj.optString("url", url).ifBlank { url },
                        method = obj.optString("method", "GET"),
                        headers = headers,
                        bodyBase64 = if (obj.isNull("bodyBase64")) null else obj.optString("bodyBase64"),
                        modifyImageScript = if (obj.isNull("modifyImageScript")) null else obj.optString("modifyImageScript"),
                        onResponseCallbackId = cbId,
                    )
                }
            }
        }
    }

    suspend fun invokeOnResponse(callbackId: String, bytes: ByteArray): ByteArray {
        val slot = onResponseOwners.remove(callbackId) ?: return bytes
        return slot.imageMutex.withLock {
            val (disp, engine) = ensureImageEngineLocked(slot)
            withContext(disp) {
                withTimeout(15_000L) {
                    val inB64 = VeneraCryptoBridge.encodeBase64(bytes)
                    val outB64 = evalAsyncStringLocked(
                        engine,
                        "__sqInvokeOnResponse(${JSONObject.quote(callbackId)}, ${JSONObject.quote(inB64)})",
                    )
                    VeneraCryptoBridge.decodeBase64(outB64)
                }
            }
        }
    }

    /**
     * Executes Venera's isolated `ImageLoadingConfig.modifyImage` script against a decoded Android
     * [Bitmap] on a pooled, pre-warmed background QuickJS worker, eliminating per-page VM creation
     * and Bootstrap parsing overhead.
     */
    suspend fun applyModifyImageScript(
        modifyImageScript: String,
        sourceBitmap: Bitmap,
    ): Bitmap {
        val worker = borrowModifyWorker()
        var healthy = true
        return try {
            withContext(worker.dispatcher) {
                val inputKey = worker.imageStore.register(sourceBitmap)
                try {
                    val runCode = """
                        (function() {
                            $modifyImageScript
                            const __inImg = new Image($inputKey);
                            const __outImg = modifyImage(__inImg);
                            return (__outImg && __outImg.key) ? Number(__outImg.key) : $inputKey;
                        })();
                    """.trimIndent()
                    val outKey = withTimeout(12_000L) {
                        (worker.engine.evaluate<Any?>(runCode) as? Number)?.toInt() ?: inputKey
                    }
                    worker.imageStore.releaseExcept(outKey) ?: sourceBitmap
                } catch (_: Throwable) {
                    healthy = false
                    worker.imageStore.releaseExcept(inputKey) ?: sourceBitmap
                }
            }
        } finally {
            returnModifyWorker(worker, healthy = healthy)
        }
    }

    suspend fun loginWithPassword(sourceKey: String, account: String, password: String) {
        withSourceEngine(sourceKey, timeoutMs = 25_000L) { engine ->
            evalAsyncStringLocked(
                engine,
                "__sqLogin(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(account)}, ${JSONObject.quote(password)})",
            )
            storage.saveData(sourceKey, "account", JSONArray(listOf(account, password)))
            storage.setLogged(sourceKey, true, account)
        }
        invalidateImageEngine(sourceKey)
    }

    suspend fun reLogin(sourceKey: String): Boolean {
        val ok = withSourceEngine(sourceKey, timeoutMs = 25_000L) { engine ->
            evalAsyncStringLocked(
                engine,
                "__sqReLogin(${JSONObject.quote(sourceKey)})",
            ) == "true"
        }
        if (ok) {
            invalidateImageEngine(sourceKey)
        }
        return ok
    }

    suspend fun tryAutoReLogin(sourceKey: String): Boolean =
        runCatching { reLogin(sourceKey) }.getOrDefault(false)

    suspend fun loginWithCookies(sourceKey: String, values: List<String>): Boolean =
        withSourceEngine(sourceKey, timeoutMs = 25_000L) { engine ->
            val arrJson = JSONArray(values).toString()
            val ok = evalAsyncStringLocked(
                engine,
                "__sqValidateCookies(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(arrJson)})",
            ) == "true"
            if (ok) {
                storage.setLogged(sourceKey, true, "Cookie")
            }
            ok
        }

    suspend fun checkWebviewLogin(sourceKey: String, url: String, title: String): Boolean =
        withSourceEngine(sourceKey, timeoutMs = 10_000L) { engine ->
            val ok = engine.evaluate<String>(
                "__sqCheckWebviewLogin(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(url)}, ${JSONObject.quote(title)})",
            ) == "true"
            if (ok) {
                storage.setLogged(sourceKey, true, "WebView")
            }
            ok
        }

    suspend fun logout(sourceKey: String) {
        withSourceEngine(sourceKey, timeoutMs = 15_000L) { engine ->
            evalAsyncStringLocked(engine, "__sqLogout(${JSONObject.quote(sourceKey)})")
            storage.deleteData(sourceKey, "account")
            storage.setLogged(sourceKey, false, "")
        }
        invalidateImageEngine(sourceKey)
    }

    suspend fun runSettingCallback(sourceKey: String, settingKey: String) {
        withSourceEngine(sourceKey, timeoutMs = 25_000L) { engine ->
            evalAsyncStringLocked(
                engine,
                "__sqRunSettingCallback(${JSONObject.quote(sourceKey)}, ${JSONObject.quote(settingKey)})",
            )
        }
        invalidateImageEngine(sourceKey)
    }

    fun close() {
        closed = true
        sourceSlots.values.forEach { it.closeAll() }
        sourceSlots.clear()
        onResponseOwners.clear()
        while (true) {
            val worker = modifyWorkerPool.tryReceive().getOrNull() ?: break
            worker.close()
        }
        modifyWorkerPool.close()
        htmlStore.clear()
    }
}
