package com.squartor.reader.novel

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import com.squartor.reader.comic.VeneraCookieStore
import com.squartor.reader.comic.VeneraCryptoBridge
import com.squartor.reader.comic.VeneraHttpClient
import com.squartor.reader.data.EpubBlock
import com.squartor.reader.data.TraditionalSimplifiedConverter
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.Elements


/**
 * QuickJS Legado 3.x JavaScript execution sandbox (Jsoup DOM bridge, HTTP/Cookie/KV/Login bindings).
 */
internal object LegadoQuickJsSandbox {
    suspend fun eval(
        script: String,
        result: Any,
        rawSrc: String,
        baseUrl: String,
        jsCtx: LegadoJsContext,
        rescueExploreGlobalsOnThrow: Boolean = false,
    ): Any? = withContext(Dispatchers.IO) {
        val jsoupNodes = ArrayList<Element>()
        // Standard Legado 3.x: `java.getString(...)` / `java.getElements(...)` query the original
        // document/item (`rawSrc`) rather than the narrowed string output of a preceding step!
        val initialJavaContent: Any = when {
            result is Element || result is JSONObject || result is JSONArray -> result
            rawSrc.isNotEmpty() -> rawSrc
            else -> result
        }
        val currentContentRef = arrayOf<Any>(initialJavaContent)

        fun registerEl(el: Element): Int {
            jsoupNodes.add(el)
            return jsoupNodes.size - 1
        }

        fun encodeValueToJs(v: Any?): String = when (v) {
            null -> "null"
            is Element -> "__wrapEl(${registerEl(v)})"
            is JSONObject -> v.toString()
            is JSONArray -> v.toString()
            is List<*> -> v.joinToString(prefix = "[", postfix = "]") { encodeValueToJs(it) }
            is Boolean -> if (v) "true" else "false"
            is Number -> v.toString()
            else -> JSONObject.quote(v.toString())
        }

        val initialResultJs = encodeValueToJs(result)
        val sourceUrl = jsCtx.source?.bookSourceUrl?.ifBlank { baseUrl } ?: baseUrl
        val sourceName = jsCtx.source?.bookSourceName.orEmpty()
        val jsLibCode = jsCtx.source?.jsLib.orEmpty()

        data class JsHttpResp(val code: Int, val body: String, val cookiesStr: String)

        fun isSameSiteAsSource(resolvedUrl: String): Boolean {
            val srcHost = runCatching { URL(sourceUrl).host.lowercase(Locale.ROOT) }.getOrDefault("")
            val dstHost = runCatching { URL(resolvedUrl).host.lowercase(Locale.ROOT) }.getOrDefault("")
            if (srcHost.isBlank() || dstHost.isBlank()) return true
            if (srcHost == dstHost) return true
            val srcParts = srcHost.split('.')
            val dstParts = dstHost.split('.')
            if (srcParts.size >= 2 && dstParts.size >= 2) {
                return srcParts.takeLast(2) == dstParts.takeLast(2)
            }
            return false
        }

        fun execHttp(
            method: String,
            targetUrl: String,
            extraHeadersJson: String = "",
            rawBody: String? = null,
        ): JsHttpResp {
            val client = jsCtx.httpClient ?: return JsHttpResp(0, "", "{}")
            if (targetUrl.isBlank()) return JsHttpResp(0, "", "{}")
            val resolvedProbeUrl = LegadoRuleEngine.resolveUrl(baseUrl, targetUrl)
            val sameSite = isSameSiteAsSource(resolvedProbeUrl)
            val liveLoginHeaders = if (sameSite) {
                LegadoRuleEngine.parseSourceHeaders(jsCtx.loginHeaderProvider?.invoke().orEmpty())
            } else {
                emptyMap()
            }
            val effectiveSourceHeaders = when {
                !sameSite -> emptyMap()
                liveLoginHeaders.isEmpty() -> jsCtx.sourceHeaders
                else -> linkedMapOf<String, String>().apply {
                    putAll(jsCtx.sourceHeaders)
                    putAll(liveLoginHeaders)
                }
            }
            val savedWebViewUa = liveLoginHeaders.entries
                .firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
                ?.value
                ?.takeIf { it.isNotBlank() }
            val spec = LegadoRuleEngine.buildRequestSpec(targetUrl, baseUrl, effectiveSourceHeaders, jsCtx.key, jsCtx.page)
            val effectiveSpecUrl = LegadoSourceRepository.rewriteSiblingMirrorHostInText(
                text = spec.url,
                targetSourceUrl = jsCtx.source?.bookSourceUrl.orEmpty(),
            )
            val mergedHeaders = linkedMapOf<String, String>()
            mergedHeaders.putAll(spec.headers)
            if (extraHeadersJson.isNotBlank()) {
                LegadoRuleEngine.parseSourceHeaders(extraHeadersJson).forEach { (k, v) ->
                    if (k.isBlank() || v.isBlank()) return@forEach
                    // Never let a source's static `source.header` User-Agent clobber a synced WebView
                    // User-Agent paired with Cloudflare clearance cookies on the same site.
                    if (sameSite && k.equals("User-Agent", ignoreCase = true) && savedWebViewUa != null) return@forEach
                    mergedHeaders.keys.removeIf { it.equals(k, ignoreCase = true) }
                    mergedHeaders[k] = v
                }
            }
            if (!mergedHeaders.keys.any { it.equals("Cookie", ignoreCase = true) }) {
                jsCtx.cookieStore?.buildCookieHeader(effectiveSpecUrl)?.let { mergedHeaders["Cookie"] = it }
            }
            val finalMethod = method.ifBlank { spec.method }
            val bodyBytes = rawBody?.toByteArray(LegadoRuleEngine.resolveCharset(spec.charset)) ?: spec.body
            jsCtx.httpTrace?.let { it.requestCount++ }
            val resp = try {
                client.execute(
                    method = finalMethod,
                    url = effectiveSpecUrl,
                    headers = mergedHeaders,
                    body = bodyBytes,
                    connectTimeoutMs = jsCtx.connectTimeoutMs,
                    readTimeoutMs = jsCtx.readTimeoutMs,
                )
            } catch (t: Throwable) {
                jsCtx.httpTrace?.let {
                    it.failureCount++
                    it.lastError = t.message ?: t.javaClass.simpleName
                }
                return JsHttpResp(0, "", "{}")
            }
            // VeneraHttpClient.execute already ingests raw un-joined `Set-Cookie` lists on every
            // hop (and on customExecutor responses); NEVER re-ingest comma-joined `resp.headers["set-cookie"]`
            // because commas between multiple cookies corrupt `path=/` into `path=/, PHPSESSID=...`!
            val cookiesMap = linkedMapOf<String, String>()
            jsCtx.cookieStore?.getCookies(spec.url)?.forEach { c -> cookiesMap[c.name] = c.value }
            if (resp.finalUrl.isNotBlank() && resp.finalUrl != spec.url) {
                jsCtx.cookieStore?.getCookies(resp.finalUrl)?.forEach { c -> cookiesMap[c.name] = c.value }
            }
            val cookiesStr = cookiesMap.entries.joinToString(prefix = "{", postfix = "}") { "${it.key}=${it.value}" }
            val decodedBody = LegadoRuleEngine.decodeResponseText(resp.bodyBytes, resp.headers, spec.charset)
            jsCtx.httpTrace?.let { trace ->
                if (resp.status !in 200..299) {
                    trace.failureCount++
                    trace.lastHttpStatus = resp.status
                }
                if (LegadoRuleEngine.isCloudflareChallengeResponse(resp.status, resp.headers, decodedBody)) {
                    trace.sawCloudflareChallenge = true
                    if (trace.lastHttpStatus == 0) trace.lastHttpStatus = resp.status
                }
                if (LegadoRuleEngine.isLoginRedirectUrl(spec.url, resp.finalUrl) ||
                    LegadoRuleEngine.isLoginRequiredBody(resp.status, decodedBody)
                ) {
                    trace.sawLoginGate = true
                }
                val failReason = LegadoRuleEngine.extractLoginFailureReason(resp.status, decodedBody)
                if (!failReason.isNullOrBlank()) {
                    trace.loginErrorReason = failReason
                }
            }
            return JsHttpResp(resp.status, decodedBody, cookiesStr)
        }

        runCatching {
            val engine = QuickJs.create(jobDispatcher = Dispatchers.IO)
            try {
                engine.function("__sqAjax") { args ->
                    execHttp("", args.getOrNull(0)?.toString().orEmpty()).body
                }
                engine.function("__sqHttpGet") { args ->
                    val r = execHttp("GET", args.getOrNull(0)?.toString().orEmpty(), args.getOrNull(1)?.toString().orEmpty())
                    JSONObject().put("code", r.code).put("body", r.body).put("cookies", r.cookiesStr).toString()
                }
                engine.function("__sqHttpPost") { args ->
                    val r = execHttp(
                        method = "POST",
                        targetUrl = args.getOrNull(0)?.toString().orEmpty(),
                        rawBody = args.getOrNull(1)?.toString().orEmpty(),
                        extraHeadersJson = args.getOrNull(2)?.toString().orEmpty(),
                    )
                    JSONObject().put("code", r.code).put("body", r.body).put("cookies", r.cookiesStr).toString()
                }
                engine.function("__sqSetContentStr") { args ->
                    currentContentRef[0] = args.getOrNull(0)?.toString().orEmpty()
                    ""
                }
                engine.function("__sqSetContentEl") { args ->
                    val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: -1
                    if (id in jsoupNodes.indices) currentContentRef[0] = jsoupNodes[id]
                    ""
                }
                engine.function("__sqGetString") { args ->
                    val r = args.getOrNull(0)?.toString().orEmpty()
                    LegadoRuleEngine.evalStringWithoutJs(currentContentRef[0], r, baseUrl, asHtml = false)
                }
                engine.function("__sqGetElements") { args ->
                    val r = args.getOrNull(0)?.toString().orEmpty()
                    val list = LegadoRuleEngine.evalListWithoutJs(currentContentRef[0], r, baseUrl)
                    val arr = JSONArray()
                    for (it in list) {
                        val el = it as? Element ?: LegadoRuleEngine.toJsoupElement(it, baseUrl)
                        if (el != null) arr.put(registerEl(el))
                    }
                    arr.toString()
                }
                engine.function("__sqJsoupParse") { args ->
                    val html = args.getOrNull(0)?.toString().orEmpty()
                    registerEl(Jsoup.parse(html, baseUrl))
                }
                engine.function("__sqJsoupSelect") { args ->
                    val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: -1
                    val css = LegadoRuleEngine.normalizeCssSelector(args.getOrNull(1)?.toString().orEmpty())
                    val arr = JSONArray()
                    if (id in jsoupNodes.indices && css.isNotEmpty()) {
                        runCatching { jsoupNodes[id].select(css) }.getOrNull()?.forEach { child ->
                            arr.put(registerEl(child))
                        }
                    }
                    arr.toString()
                }
                engine.function("__sqJsoupText") { args ->
                    val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: -1
                    if (id in jsoupNodes.indices) jsoupNodes[id].text() else ""
                }
                engine.function("__sqJsoupOwnText") { args ->
                    val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: -1
                    if (id in jsoupNodes.indices) jsoupNodes[id].ownText() else ""
                }
                engine.function("__sqJsoupHtml") { args ->
                    val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: -1
                    if (id in jsoupNodes.indices) jsoupNodes[id].html() else ""
                }
                engine.function("__sqJsoupOuterHtml") { args ->
                    val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: -1
                    if (id in jsoupNodes.indices) jsoupNodes[id].outerHtml() else ""
                }
                engine.function("__sqJsoupAttr") { args ->
                    val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: -1
                    val attr = args.getOrNull(1)?.toString().orEmpty()
                    if (id in jsoupNodes.indices && attr.isNotEmpty()) jsoupNodes[id].attr(attr) else ""
                }
                engine.function("__sqJsoupTextNodes") { args ->
                    val id = args.getOrNull(0)?.toString()?.toIntOrNull() ?: -1
                    val arr = JSONArray()
                    if (id in jsoupNodes.indices) {
                        jsoupNodes[id].textNodes().forEach { arr.put(it.text()) }
                    }
                    arr.toString()
                }
                engine.function("__sqKvPut") { args ->
                    val k = args.getOrNull(0)?.toString().orEmpty()
                    val v = args.getOrNull(1)?.toString().orEmpty()
                    if (k.isNotEmpty()) jsCtx.kvStore[k] = v
                    v
                }
                engine.function("__sqKvGet") { args ->
                    val k = args.getOrNull(0)?.toString().orEmpty()
                    jsCtx.kvStore[k].orEmpty()
                }
                engine.function("__sqSourceVarGet") { _ ->
                    jsCtx.sourceVariables[sourceUrl].orEmpty()
                }
                engine.function("__sqSourceVarSet") { args ->
                    val v = args.getOrNull(0)?.toString().orEmpty()
                    jsCtx.sourceVariables[sourceUrl] = v
                    v
                }
                engine.function("__sqCookieGet") { args ->
                    val u = args.getOrNull(0)?.toString()?.ifBlank { baseUrl } ?: baseUrl
                    jsCtx.cookieStore?.buildCookieHeader(u).orEmpty()
                }
                engine.function("__sqCookieKey") { args ->
                    val u = args.getOrNull(0)?.toString()?.ifBlank { baseUrl } ?: baseUrl
                    val k = args.getOrNull(1)?.toString().orEmpty()
                    jsCtx.cookieStore?.getCookies(u)?.firstOrNull { it.name == k }?.value.orEmpty()
                }
                engine.function("__sqCookieSet") { args ->
                    val u = args.getOrNull(0)?.toString()?.ifBlank { baseUrl } ?: baseUrl
                    val ck = args.getOrNull(1)?.toString().orEmpty()
                    if (ck.isNotBlank()) jsCtx.cookieStore?.setCookieHeaderString(u, ck)
                    ""
                }
                engine.function("__sqCookieRemove") { args ->
                    val u = args.getOrNull(0)?.toString()?.ifBlank { baseUrl } ?: baseUrl
                    jsCtx.cookieStore?.deleteCookies(u)
                    ""
                }
                engine.function("__sqT2s") { args ->
                    TraditionalSimplifiedConverter.toSimplified(args.getOrNull(0)?.toString().orEmpty())
                }
                engine.function("__sqS2t") { args ->
                    TraditionalSimplifiedConverter.toTraditional(args.getOrNull(0)?.toString().orEmpty())
                }
                engine.function("__sqToUrl") { args ->
                    val rawU = args.getOrNull(0)?.toString().orEmpty()
                    val parsed = runCatching { URL(rawU) }.getOrNull()
                    if (parsed == null) {
                        JSONObject().put("origin", "").put("host", "").put("protocol", "").put("pathname", "").put("href", rawU).toString()
                    } else {
                        val portPart = if (parsed.port > 0) ":${parsed.port}" else ""
                        JSONObject()
                            .put("origin", "${parsed.protocol}://${parsed.host}$portPart")
                            .put("host", "${parsed.host}$portPart")
                            .put("protocol", "${parsed.protocol}:")
                            .put("pathname", parsed.path.orEmpty())
                            .put("href", parsed.toString())
                            .toString()
                    }
                }
                engine.function("__sqTimeFormat") { args ->
                    val ms = args.getOrNull(0)?.toString()?.toDoubleOrNull()?.toLong() ?: 0L
                    val fmt = args.getOrNull(1)?.toString()?.ifBlank { "yyyy-MM-dd HH:mm:ss" } ?: "yyyy-MM-dd HH:mm:ss"
                    val offsetHrs = args.getOrNull(2)?.toString()?.toIntOrNull()
                    runCatching {
                        val sdf = SimpleDateFormat(fmt, Locale.US)
                        if (offsetHrs != null) {
                            val sign = if (offsetHrs >= 0) "+" else "-"
                            sdf.timeZone = TimeZone.getTimeZone("GMT$sign${kotlin.math.abs(offsetHrs)}")
                        }
                        sdf.format(Date(ms))
                    }.getOrDefault("")
                }
                engine.function("__sqBase64Decode") { args ->
                    val raw = args.getOrNull(0)?.toString().orEmpty()
                    runCatching { String(VeneraCryptoBridge.decodeBase64(raw), Charsets.UTF_8) }.getOrDefault("")
                }
                engine.function("__sqBase64Encode") { args ->
                    val raw = args.getOrNull(0)?.toString().orEmpty()
                    runCatching { VeneraCryptoBridge.encodeBase64(raw.toByteArray(Charsets.UTF_8)) }.getOrDefault("")
                }
                engine.function("__sqMd5") { args ->
                    val raw = args.getOrNull(0)?.toString().orEmpty()
                    runCatching { VeneraCryptoBridge.hexEncode(VeneraCryptoBridge.digest("MD5", raw.toByteArray(Charsets.UTF_8))) }.getOrDefault("")
                }
                engine.function("__sqLoginHeaderGet") { _ ->
                    jsCtx.loginHeaderProvider?.invoke().orEmpty()
                }
                engine.function("__sqLoginHeaderPut") { args ->
                    val v = args.getOrNull(0)?.toString().orEmpty()
                    jsCtx.loginHeaderSaver?.invoke(v)
                    v
                }
                engine.function("__sqLoginInfoJson") { _ ->
                    JSONObject().apply {
                        jsCtx.loginInfoMap.forEach { (k, v) -> put(k, v) }
                    }.toString()
                }
                engine.function("__sqReportJsError") { args ->
                    val msg = args.getOrNull(0)?.toString().orEmpty().trim()
                    if (msg.isNotEmpty()) {
                        jsCtx.httpTrace?.jsError = msg
                    }
                    ""
                }

                // 1. Setup non-strict global Legado environment (this === globalThis so jsLib `const { java, source, book } = this` works!)
                val bootstrapJs = """
                    function __wrapEls(ids) {
                        var arr = ids.map(function(id) { return __wrapEl(id); });
                        arr.text = function() { return arr.map(function(e) { return e.text(); }).join(" ").trim(); };
                        arr.ownText = function() { return arr.map(function(e) { return e.ownText(); }).join(" ").trim(); };
                        arr.html = function() { return arr.map(function(e) { return e.html(); }).join("\n"); };
                        arr.outerHtml = function() { return arr.map(function(e) { return e.outerHtml(); }).join("\n"); };
                        arr.attr = function(k) { return arr.length > 0 ? arr[0].attr(k) : ""; };
                        arr.select = function(css) {
                            var outIds = [];
                            for (var i = 0; i < ids.length; i++) {
                                var sub = JSON.parse(__sqJsoupSelect(ids[i], String(css || "")));
                                for (var j = 0; j < sub.length; j++) outIds.push(sub[j]);
                            }
                            return __wrapEls(outIds);
                        };
                        arr.textNodes = function() {
                            var out = [];
                            for (var i = 0; i < arr.length; i++) {
                                var ns = arr[i].textNodes();
                                for (var j = 0; j < ns.length; j++) out.push(ns[j]);
                            }
                            return out;
                        };
                        arr.first = function() { return arr.length > 0 ? arr[0] : null; };
                        arr.last = function() { return arr.length > 0 ? arr[arr.length - 1] : null; };
                        arr.size = function() { return arr.length; };
                        arr.get = function(i) { return arr[i]; };
                        arr.toArray = function() { return arr; };
                        arr.toString = function() { return arr.outerHtml(); };
                        return arr;
                    }
                    function __wrapEl(id) {
                        return {
                            __sqElId: id,
                            select: function(css) { return __wrapEls(JSON.parse(__sqJsoupSelect(id, String(css || "")))); },
                            text: function() { return __sqJsoupText(id); },
                            ownText: function() { return __sqJsoupOwnText(id); },
                            html: function() { return __sqJsoupHtml(id); },
                            outerHtml: function() { return __sqJsoupOuterHtml(id); },
                            attr: function(k) { return __sqJsoupAttr(id, String(k || "")); },
                            textNodes: function() {
                                return JSON.parse(__sqJsoupTextNodes(id)).map(function(t) {
                                    return { text: function() { return t; }, toString: function() { return t; } };
                                });
                            },
                            toString: function() { return __sqJsoupOuterHtml(id); }
                        };
                    }
                    var baseUrl = ${JSONObject.quote(baseUrl)};
                    var src = ${JSONObject.quote(rawSrc)};
                    var result = $initialResultJs;
                    var key = ${JSONObject.quote(jsCtx.key)};
                    var page = ${jsCtx.page};
                    var source = {
                        bookSourceUrl: ${JSONObject.quote(sourceUrl)},
                        bookSourceName: ${JSONObject.quote(sourceName)},
                        key: ${JSONObject.quote(sourceUrl)},
                        header: ${JSONObject.quote(jsCtx.source?.header.orEmpty())},
                        loginUrl: ${JSONObject.quote(jsCtx.source?.loginUrl.orEmpty())},
                        getKey: function() { return ${JSONObject.quote(sourceUrl)}; },
                        getVariable: function() { return __sqSourceVarGet(); },
                        setVariable: function(v) { return __sqSourceVarSet(v === undefined || v === null ? "" : String(v)); },
                        getLoginHeader: function() { return __sqLoginHeaderGet(); },
                        getLoginHeaderMap: function() {
                            var raw = __sqLoginHeaderGet();
                            if (!raw || !raw.trim()) return null;
                            try {
                                var obj = JSON.parse(raw);
                                if (!obj || typeof obj !== "object") return null;
                                return {
                                    get: function(k) {
                                        var keyName = String(k || "");
                                        return obj[keyName] !== undefined && obj[keyName] !== null ? String(obj[keyName]) : "";
                                    },
                                    toString: function() { return raw; }
                                };
                            } catch (e) {
                                return null;
                            }
                        },
                        getLoginInfoMap: function() {
                            var obj = {};
                            try { obj = JSON.parse(__sqLoginInfoJson()); } catch (e) {}
                            return {
                                get: function(k) {
                                    var keyName = String(k || "");
                                    return obj[keyName] !== undefined && obj[keyName] !== null ? String(obj[keyName]) : "";
                                },
                                toString: function() { return JSON.stringify(obj); }
                            };
                        },
                        putLoginHeader: function(v) {
                            var s = v === undefined || v === null ? "" : (typeof v === "string" ? v : JSON.stringify(v));
                            __sqLoginHeaderPut(s);
                            return s;
                        }
                    };
                    var book = {
                        bookUrl: ${JSONObject.quote(jsCtx.bookUrl.ifBlank { baseUrl })},
                        name: ${JSONObject.quote(jsCtx.bookName)},
                        type: 0,
                        getVariable: function() { return ""; },
                        putVariable: function() {}
                    };
                    var chapter = {
                        title: ${JSONObject.quote(jsCtx.chapterTitle)},
                        url: ${JSONObject.quote(jsCtx.chapterUrl)},
                        isVolume: function() { return false; }
                    };
                    var cookie = {
                        getCookie: function(u) { return __sqCookieGet(String(u || baseUrl)); },
                        getKey: function(u, k) { return __sqCookieKey(String(u || baseUrl), String(k || "")); },
                        setCookie: function(u, c) { __sqCookieSet(String(u || baseUrl), String(c || "")); },
                        replaceCookie: function(u, c) { __sqCookieSet(String(u || baseUrl), String(c || "")); },
                        removeCookie: function(u) { __sqCookieRemove(String(u || baseUrl)); }
                    };
                    var java = {
                        ajax: function(u) { return __sqAjax(String(u || "")); },
                        ajaxAll: function(urls) {
                            return (Array.isArray(urls) ? urls : [urls]).map(function(u) {
                                var t = __sqAjax(String(u || ""));
                                return { body: function() { return t; } };
                            });
                        },
                        connect: function(u, hdrs) {
                            var r = JSON.parse(__sqHttpGet(String(u || ""), hdrs ? JSON.stringify(hdrs) : ""));
                            return { body: function() { return r.body; }, code: function() { return r.code; }, cookies: function() { return r.cookies || "{}"; } };
                        },
                        get: function(a, b) {
                            if (arguments.length >= 2 || /^https?:\/\//i.test(String(a || ""))) {
                                var r = JSON.parse(__sqHttpGet(String(a || ""), b ? JSON.stringify(b) : ""));
                                return { body: function() { return r.body; }, code: function() { return r.code; }, cookies: function() { return r.cookies || "{}"; } };
                            }
                            return __sqKvGet(String(a || ""));
                        },
                        post: function(u, body, hdrs) {
                            var r = JSON.parse(__sqHttpPost(String(u || ""), String(body || ""), hdrs ? JSON.stringify(hdrs) : ""));
                            return { body: function() { return r.body; }, code: function() { return r.code; }, cookies: function() { return r.cookies || "{}"; } };
                        },
                        put: function(k, v) { return __sqKvPut(String(k || ""), v === undefined || v === null ? "" : String(v)); },
                        setContent: function(c) {
                            if (c && typeof c === "object" && typeof c.__sqElId === "number") {
                                __sqSetContentEl(c.__sqElId);
                            } else {
                                __sqSetContentStr(c === undefined || c === null ? "" : String(c));
                            }
                        },
                        getString: function(r) { return __sqGetString(String(r || "")); },
                        getElements: function(r) { return __wrapEls(JSON.parse(__sqGetElements(String(r || "")))); },
                        getElement: function(r) { return __wrapEls(JSON.parse(__sqGetElements(String(r || "")))); },
                        t2s: function(s) { return __sqT2s(s === undefined || s === null ? "" : String(s)); },
                        s2t: function(s) { return __sqS2t(s === undefined || s === null ? "" : String(s)); },
                        toURL: function(u) { return JSON.parse(__sqToUrl(String(u || ""))); },
                        timeFormat: function(ms) { return __sqTimeFormat(ms, "yyyy-MM-dd HH:mm:ss", ""); },
                        timeFormatUTC: function(ms, fmt, offset) { return __sqTimeFormat(ms, String(fmt || "yyyy-MM-dd HH:mm:ss"), offset === undefined ? "" : String(offset)); },
                        base64Decode: function(s) { return __sqBase64Decode(String(s || "")); },
                        base64Encode: function(s) { return __sqBase64Encode(String(s || "")); },
                        md5Encode: function(s) { return __sqMd5(String(s || "")); },
                        md5Encode16: function(s) { return __sqMd5(String(s || "")).slice(8, 24); },
                        cacheFile: function(u) { return __sqAjax(String(u || "")); },
                        webView: function(html, u, js) {
                            if (String(js || "").indexOf("cookie") >= 0) return "";
                            return u ? __sqAjax(String(u)) : String(html || "");
                        },
                        startBrowserAwait: function() { return { body: function() { return ""; } }; },
                        toast: function() {},
                        log: function() {}
                    };
                    var org = {
                        jsoup: {
                            Jsoup: {
                                parse: function(h) { return __wrapEl(__sqJsoupParse(String(h || ""))); }
                            }
                        }
                    };
                """.trimIndent()
                engine.evaluate<Any?>(bootstrapJs)

                if (jsLibCode.isNotBlank()) {
                    // Load source jsLib into global scope; ignore Rhino-only syntax failures safely
                    runCatching { engine.evaluate<Any?>(jsLibCode) }
                }

                val runnerJs = """
                    (function(__code, __rescueExplore) {
                        var __out;
                        try {
                            __out = (0, eval)(__code);
                        } catch (__e) {
                            if (__e instanceof SyntaxError && /\breturn\b/.test(__code)) {
                                try {
                                    __out = (new Function(__code))();
                                } catch (__e2) {
                                    __sqReportJsError(String(__e2 && __e2.message ? __e2.message : __e2));
                                    throw __e2;
                                }
                            } else if (__rescueExplore) {
                                __sqReportJsError(String(__e && __e.message ? __e.message : __e));
                                if (Array.isArray(globalThis.result) && globalThis.result.length > 0) {
                                    __out = globalThis.result;
                                } else if (Array.isArray(globalThis.res) && globalThis.res.length > 0) {
                                    __out = globalThis.res;
                                } else {
                                    throw __e;
                                }
                            } else {
                                __sqReportJsError(String(__e && __e.message ? __e.message : __e));
                                throw __e;
                            }
                        }
                        if (__out === undefined) __out = globalThis.result;
                        function __pack(v) {
                            if (v === null || v === undefined) return { t: "null" };
                            if (typeof v === "object" && typeof v.__sqElId === "number") return { t: "el", id: v.__sqElId };
                            if (Array.isArray(v)) return { t: "arr", items: v.map(__pack) };
                            if (typeof v === "boolean") return { t: "str", v: v ? "true" : "false" };
                            if (typeof v === "string") return { t: "str", v: v };
                            if (typeof v === "number") return { t: "str", v: String(v) };
                            return { t: "json", v: JSON.stringify(v) };
                        }
                        return JSON.stringify(__pack(__out));
                    })(${JSONObject.quote(script)}, ${if (rescueExploreGlobalsOnThrow) "true" else "false"});
                """.trimIndent()

                val packedStr = engine.evaluate<String>(runnerJs)
                unpackJsResult(JSONObject(packedStr), jsoupNodes)
            } finally {
                engine.close()
            }
        }.getOrNull()
    }

    private fun unpackJsResult(node: JSONObject, jsoupNodes: List<Element>): Any? {
        return when (node.optString("t")) {
            "null" -> null
            "el" -> jsoupNodes.getOrNull(node.optInt("id", -1))
            "str" -> node.optString("v", "")
            "json" -> {
                val raw = node.optString("v", "")
                when {
                    raw.startsWith("{") -> runCatching { JSONObject(raw) }.getOrDefault(raw)
                    raw.startsWith("[") -> runCatching { JSONArray(raw) }.getOrDefault(raw)
                    else -> raw
                }
            }
            "arr" -> {
                val items = node.optJSONArray("items") ?: return emptyList<Any>()
                buildList<Any> {
                    for (i in 0 until items.length()) {
                        val child = items.optJSONObject(i) ?: continue
                        unpackJsResult(child, jsoupNodes)?.let { add(it) }
                    }
                }
            }
            else -> null
        }
    }
}
