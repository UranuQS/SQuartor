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
 * Parsed HTTP request spec from a Legado URL expression such as:
 *   `/search.php,{"method":"POST","body":"key={{key}}&page={{page}}","charset":"GBK","headers":{"Referer":"..."}}`
 */
internal data class LegadoHttpRequestSpec(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val body: ByteArray? = null,
    val charset: String = "UTF-8",
)

/**
 * Lightweight trace captured across HTTP & JS calls inside a single QuickJS evaluation
 * (used by dynamic `exploreUrl` resolution to surface real HTTP/Cloudflare/login errors
 * instead of silently swallowing failures into empty categories).
 */
internal class LegadoJsHttpTrace {
    @Volatile var requestCount: Int = 0
    @Volatile var failureCount: Int = 0
    @Volatile var lastHttpStatus: Int = 0
    @Volatile var lastError: String? = null
    @Volatile var sawCloudflareChallenge: Boolean = false
    @Volatile var sawLoginGate: Boolean = false
    @Volatile var loginErrorReason: String? = null
    @Volatile var jsError: String? = null
}

/**
 * Shared execution context passed into Legado rule & QuickJS evaluations for a book source request.
 */
internal data class LegadoJsContext(
    val source: LegadoBookSource? = null,
    val httpClient: VeneraHttpClient? = null,
    val cookieStore: VeneraCookieStore? = null,
    val sourceHeaders: Map<String, String> = emptyMap(),
    val key: String = "",
    val page: Int = 1,
    val bookUrl: String = "",
    val bookName: String = "",
    val chapterTitle: String = "",
    val chapterUrl: String = "",
    val kvStore: MutableMap<String, String> = ConcurrentHashMap(),
    val sourceVariables: MutableMap<String, String> = ConcurrentHashMap(),
    val loginHeaderProvider: (() -> String)? = null,
    val loginHeaderSaver: ((String) -> Unit)? = null,
    val loginInfoMap: Map<String, String> = emptyMap(),
    val connectTimeoutMs: Int = 15_000,
    val readTimeoutMs: Int = 25_000,
    val httpTrace: LegadoJsHttpTrace? = null,
)

/**
 * Lightweight, standards-compliant Legado 3.x book-source rule engine built on Jsoup + org.json + QuickJS.
 *
 * Supported Legado 3.x features:
 * - Static and `@js:` / `<js>` dynamic `exploreUrl` & `searchUrl` resolution
 * - URL templating (`{{key}}`, `{{page}}`, `{{page-1}}`, JS mustache `{{source.getLoginHeader() ? 0 : 1}}`,
 *   `,{"method":"POST","body":...,"charset":"GBK","headers":...}`)
 * - Rule combinators (`||` fallback OR, `&&` concat AND)
 * - Regex cleanup (`##pattern##replacement`) AND exact extraction (`##pattern##replacement###`)
 * - JSONPath (`$.data.list[*]`, `$..name`, `$.data['a','b'][*]`, `$.toc[-1].title`, `@json:$.items`)
 * - CSS / Jsoup selectors (`@css:`, `@@`, multi-class `class.a b`, relative child `.0`, `[attr = val]` normalization)
 * - Classic Legado chain syntax (`class.odd.0@tag.a.0@text`, `id.content@html`, `tag.li!0:1`, `.-1`, `text.xxx@href`)
 * - Lightweight XPath subset (`//div[@id='content']//td/div`, `//div[2]/b/a/@href`, `//p[4]`, `//span[6]`)
 * - Full Legado QuickJS runtime (`jsLib`, non-strict global `this`, completion-value return without `return`,
 *   `org.jsoup.Jsoup` DOM bridge, `java.ajax/get/post/put/setContent/getString/getElements/t2s/s2t/toURL/timeFormatUTC`,
 *   `source.*`, `book.*`, `chapter.*`, `cookie.*`)
 * - HTML-to-EpubBlock conversion extracting clean text paragraphs AND inline light-novel illustrations
 */
internal object LegadoRuleEngine {

    private val LEGADO_URL_SPLIT_REGEX = Regex(""",\s*(\{[\s\S]*\})\s*$""")
    private val META_CHARSET_REGEX = Regex("""charset\s*=\s*["']?([a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE)
    private val HEADER_CHARSET_REGEX = Regex("""charset\s*=\s*([a-zA-Z0-9_-]+)""", RegexOption.IGNORE_CASE)
    private val INLINE_JS_TAG_REGEX = Regex("""<js>([\s\S]*?)</js>""", RegexOption.IGNORE_CASE)
    private val MUSTACHE_REGEX = Regex("""\{\{([\s\S]*?)\}\}""")
    private val CSS_ATTR_UNQUOTED_REGEX = Regex("""\[\s*([a-zA-Z0-9_-]+)\s*=\s*([^"'\]\n]+?)\s*\]""")
    private val RELATIVE_INDEX_STEP_REGEX = Regex("""^\.(-?\d+)$""")
    private val TRAILING_INDEX_REGEX = Regex("""^(.*)\.(-?\d+)$""")
    private val QUOTED_LITERAL_REGEX = Regex("""^(['"])([\s\S]*)\1$""")
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private sealed class RuleStep {
        data class Expr(val rule: String) : RuleStep()
        data class Js(val script: String) : RuleStep()
    }

    fun parseSourceHeaders(rawHeader: String): Map<String, String> {
        val trimmed = rawHeader.trim()
        if (trimmed.isEmpty()) return emptyMap()
        val out = linkedMapOf<String, String>()
        runCatching {
            val obj = JSONObject(trimmed)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = if (obj.isNull(k)) "" else obj.optString(k, "").trim()
                if (k.isNotBlank() && v.isNotEmpty()) out[k] = v
            }
        }
        return out
    }

    /**
     * Strips optional Legado trailing request option JSON (`,{"headers":{...}}`) from an image or page URL.
     */
    fun stripLegadoUrlOptions(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val m = LEGADO_URL_SPLIT_REGEX.find(trimmed)
        if (m != null) {
            val candidate = m.groupValues[1]
            if (runCatching { JSONObject(candidate) }.isSuccess ||
                runCatching { JSONObject(candidate.replace('\'', '"')) }.isSuccess
            ) {
                return trimmed.substring(0, m.range.first).trim()
            }
        }
        // Also handle truncated `,{"...` when a Legado JS snippet emits `<img src="url,{\"headers\":...}">`
        // and Jsoup's HTML5 parser terminates the `src` attribute at the first unescaped quote.
        val truncatedIdx = trimmed.indexOf(",{")
        if (truncatedIdx > 0) {
            return trimmed.substring(0, truncatedIdx).trim()
        }
        return trimmed
    }

    fun resolveUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val trimmed = stripLegadoUrlOptions(relativeOrAbsolute)
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }
        if (trimmed.startsWith("//")) {
            val scheme = if (baseUrl.startsWith("http://", ignoreCase = true)) "http:" else "https:"
            return "$scheme$trimmed"
        }
        if (trimmed.startsWith("data:", ignoreCase = true) || trimmed.startsWith("javascript:", ignoreCase = true)) {
            return ""
        }
        return runCatching { URL(URL(baseUrl), trimmed).toString() }.getOrElse { trimmed }
    }

    /**
     * Evaluates a dynamic `@js:` / `<js>` `exploreUrl` (or parses a static `exploreUrl`) into usable
     * [LegadoExploreKind] tabs, automatically filtering divider headers where `url` is blank/null.
     */
    suspend fun evalExploreKinds(
        source: LegadoBookSource,
        jsCtx: LegadoJsContext,
    ): List<LegadoExploreKind> = evalExploreKindsWithStatus(source, jsCtx).kinds

    /**
     * Evaluates `exploreUrl` and returns structured diagnostics ([LegadoExploreKindsResult]) so callers
     * can distinguish unconfigured static sources from failed/login-gated/Cloudflare-challenged dynamic scripts,
     * and avoid caching poisoned account-only fallback tabs.
     */
    suspend fun evalExploreKindsWithStatus(
        source: LegadoBookSource,
        jsCtx: LegadoJsContext,
        hasSavedLogin: Boolean = false,
    ): LegadoExploreKindsResult {
        val raw = source.exploreUrl.trim()
        if (raw.isEmpty()) return LegadoExploreKindsResult(emptyList())
        if (!source.hasDynamicExplore) {
            return LegadoExploreKindsResult(LegadoBookSource.parseExploreKinds(raw))
        }
        val steps = splitOrderedSteps(raw)
        val jsScript = steps.filterIsInstance<RuleStep.Js>().joinToString("\n") { it.script }
        if (jsScript.isBlank()) {
            return LegadoExploreKindsResult(LegadoBookSource.parseExploreKinds(raw))
        }
        val trace = jsCtx.httpTrace ?: LegadoJsHttpTrace()
        val exploreCtx = jsCtx.copy(
            source = source,
            connectTimeoutMs = minOf(jsCtx.connectTimeoutMs, 12_000),
            readTimeoutMs = minOf(jsCtx.readTimeoutMs, 18_000),
            httpTrace = trace,
        )
        val evaluated = evalQuickJs(
            script = jsScript,
            result = "",
            rawSrc = "",
            baseUrl = source.bookSourceUrl,
            jsCtx = exploreCtx,
            rescueExploreGlobalsOnThrow = true,
        )
        val parsedKinds = when (evaluated) {
            is String -> LegadoBookSource.parseExploreKinds(evaluated)
            is JSONArray -> LegadoBookSource.parseExploreKinds(evaluated.toString())
            is List<*> -> {
                val arr = JSONArray()
                for (item in evaluated) {
                    when (item) {
                        is JSONObject -> arr.put(item)
                        is String -> runCatching { JSONObject(item) }.getOrNull()?.let { arr.put(it) }
                    }
                }
                LegadoBookSource.parseExploreKinds(arr.toString())
            }
            else -> emptyList()
        }
        val onlyAccountKinds = parsedKinds.isNotEmpty() && parsedKinds.all { LegadoBookSource.isAccountExploreKind(it) }
        val hasPublicKinds = parsedKinds.isNotEmpty() && !onlyAccountKinds
        if (hasPublicKinds) {
            return LegadoExploreKindsResult(kinds = parsedKinds)
        }
        // Only return account-only kinds cleanly if the user is logged in and zero HTTP/challenge/JS errors occurred.
        if (onlyAccountKinds && hasSavedLogin && trace.failureCount == 0 && !trace.sawCloudflareChallenge && !trace.sawLoginGate && trace.jsError == null) {
            return LegadoExploreKindsResult(kinds = parsedKinds)
        }
        val commentMentionsLogin = source.bookSourceComment.contains("登录") || source.bookSourceComment.contains("登錄")
        val requiresLogin: Boolean
        val errorMsg: String
        when {
            trace.sawLoginGate -> {
                requiresLogin = true
                errorMsg = if (hasSavedLogin) {
                    "当前登录态已失效，请重新登录或同步 Cookie 后重试"
                } else {
                    "该书源需要先登录账号才可获取发现分类"
                }
            }
            trace.sawCloudflareChallenge -> {
                requiresLogin = true
                val codeSuffix = if (trace.lastHttpStatus > 0) " (HTTP ${trace.lastHttpStatus})" else ""
                errorMsg = "书源触发 Cloudflare 防爬验证$codeSuffix，请通过网页登录/过盾同步 Cookie 后重试"
            }
            trace.lastHttpStatus >= 400 -> {
                requiresLogin = trace.lastHttpStatus in setOf(401, 403) || (source.hasLoginConfig && !hasSavedLogin)
                errorMsg = "书源连接失败 (HTTP ${trace.lastHttpStatus})，请稍后重试"
            }
            trace.failureCount > 0 -> {
                requiresLogin = !hasSavedLogin && (source.hasLoginConfig && commentMentionsLogin)
                val detail = trace.lastError?.take(64)?.takeIf { it.isNotBlank() }
                errorMsg = if (detail != null) {
                    "无法连接书源服务器（$detail），请检查网络或代理"
                } else {
                    "书源连接超时或触发防爬验证，请稍后重试"
                }
            }
            onlyAccountKinds -> {
                requiresLogin = !hasSavedLogin
                errorMsg = "书源连接超时或触发防爬验证，请稍后重试"
            }
            !hasSavedLogin && (source.hasLoginConfig || commentMentionsLogin) -> {
                requiresLogin = true
                errorMsg = "该书源需要先登录账号或验证后才可获取发现分类"
            }
            source.hasLoginConfig || commentMentionsLogin -> {
                requiresLogin = true
                errorMsg = "动态分类加载失败（当前登录态可能已失效或需验证），请重新登录 / 同步 Cookie 后重试"
            }
            else -> {
                requiresLogin = false
                errorMsg = "动态分类加载失败，请点击重试"
            }
        }
        return LegadoExploreKindsResult(
            kinds = emptyList(),
            error = errorMsg,
            requiresLogin = requiresLogin,
        )
    }

    /**
     * Executes a Legado `loginUrl` JS script (`@js:`, `<js>...</js>`, or raw JS defining `function login()`).
     */
    suspend fun evalLoginScript(
        source: LegadoBookSource,
        jsCtx: LegadoJsContext,
    ): Result<String> {
        val raw = source.loginUrl.trim()
        if (raw.isEmpty()) {
            return Result.failure(IllegalStateException("该书源未配置登录脚本"))
        }
        val steps = splitOrderedSteps(raw)
        val scriptBody = if (steps.any { it is RuleStep.Js }) {
            steps.filterIsInstance<RuleStep.Js>().joinToString("\n") { it.script }
        } else {
            raw
        }
        val wrappedScript = """
            $scriptBody
            if (typeof login === "function") {
                login();
            }
            "__SQ_LOGIN_OK__";
        """.trimIndent()
        val trace = jsCtx.httpTrace ?: LegadoJsHttpTrace()
        val out = evalQuickJs(
            script = wrappedScript,
            result = "",
            rawSrc = "",
            baseUrl = source.bookSourceUrl,
            jsCtx = jsCtx.copy(source = source, httpTrace = trace),
            rescueExploreGlobalsOnThrow = false,
        )
        val jsErr = trace.jsError?.trim().orEmpty()
        if (jsErr.isNotEmpty()) {
            return Result.failure(IllegalStateException(jsErr))
        }
        if (trace.sawCloudflareChallenge) {
            return Result.failure(IllegalStateException("书源触发 Cloudflare 防爬验证，请切换至「网页 / Cookie」完成验证并保存 Cookie"))
        }
        val loginErr = trace.loginErrorReason?.trim().orEmpty()
        if (loginErr.isNotEmpty()) {
            val needsCaptcha = loginErr.contains("校验码") ||
                loginErr.contains("验证码") ||
                loginErr.contains("驗證碼") ||
                loginErr.contains("captcha", ignoreCase = true)
            val msg = if (needsCaptcha) {
                "登录失败（$loginErr），该站点需要图形验证码，请切换至「网页 / Cookie」完成登录并点击右上角「保存」"
            } else {
                "登录失败（$loginErr），请检查账号密码或切到「网页 / Cookie」登录"
            }
            return Result.failure(IllegalStateException(msg))
        }
        if (trace.failureCount > 0) {
            val detail = trace.lastError?.take(80)?.takeIf { it.isNotBlank() } ?: "连接超时或被拒绝"
            return Result.failure(IllegalStateException("无法连接书源服务器（$detail），请检查网络/代理或更换可用镜像域名"))
        }
        if (trace.lastHttpStatus >= 400) {
            return Result.failure(IllegalStateException("登录请求失败 (HTTP ${trace.lastHttpStatus})，请检查账号密码或切到「网页 / Cookie」"))
        }
        if (out == null) {
            return Result.failure(IllegalStateException("登录脚本执行失败"))
        }
        return Result.success("登录完成")
    }

    internal fun isCloudflareChallengeResponse(
        status: Int,
        headers: Map<String, String>,
        body: String,
    ): Boolean {
        val cfMitigated = headers.entries.firstOrNull { it.key.equals("cf-mitigated", ignoreCase = true) }?.value.orEmpty()
        if (cfMitigated.contains("challenge", ignoreCase = true)) return true
        if (status in setOf(520, 521, 522, 523, 524, 525, 526)) return true
        if (status in setOf(403, 503)) {
            val head = body.take(4096)
            if (head.contains("challenges.cloudflare.com", ignoreCase = true) ||
                head.contains("cf-browser-verification", ignoreCase = true) ||
                head.contains("Just a moment", ignoreCase = true) ||
                head.contains("_cf_chl_opt", ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    internal fun isLoginRedirectUrl(requestUrl: String, finalUrl: String): Boolean {
        val req = requestUrl.trim().lowercase(Locale.ROOT)
        val fin = finalUrl.trim().lowercase(Locale.ROOT)
        if (fin.isEmpty() || req == fin) return false
        val reqLooksLogin = req.contains("/login") || req.contains("login.php") || req.contains("/signin")
        if (reqLooksLogin) return false
        return fin.contains("/login.php") ||
            fin.contains("/login?") ||
            fin.endsWith("/login") ||
            fin.contains("/signin") ||
            (fin.contains("jumpurl=") && fin.contains("login"))
    }

    internal fun isLoginRequiredBody(status: Int, body: String): Boolean {
        if (status == 401) return true
        val sample = body.take(8192)
        if (sample.contains("您还没有登录") ||
            sample.contains("您還沒有登錄") ||
            sample.contains("您还没有登陆") ||
            sample.contains("您還沒有登陸") ||
            sample.contains("请先登录") ||
            sample.contains("請先登錄") ||
            sample.contains("请先登陆") ||
            sample.contains("請先登陸") ||
            sample.contains("尚未登录") ||
            sample.contains("尚未登錄") ||
            sample.contains("尚未登陆") ||
            sample.contains("尚未登陸") ||
            sample.contains("请登录后再访问") ||
            sample.contains("需要登录后") ||
            sample.contains("需要登錄後") ||
            sample.contains("Token不合法或者过期") ||
            sample.contains("游客没有权限执行此操作")
        ) {
            return true
        }
        val low = sample.lowercase(Locale.ROOT)
        if (low.contains("name=\"frmlogin\"") || low.contains("name='frmlogin'")) {
            return true
        }
        if (low.contains("<form") &&
            (low.contains("login.php") || low.contains("action=\"/login\"") || low.contains("action='/login'")) &&
            (low.contains("type=\"password\"") || low.contains("type='password'"))
        ) {
            return true
        }
        return false
    }

    /**
     * Extracts explicit server-returned login failure reasons (e.g. JIEQI / Wenku8 HTTP 200
     * `<title>出现错误</title> 错误原因：对不起，校验码错误！` or wrong-password notices) so
     * form-login scripts never misreport a failed login with a guest `PHPSESSID` cookie as success.
     */
    internal fun extractLoginFailureReason(status: Int, body: String): String? {
        val trimmed = body.trim()
        if (trimmed.isEmpty() || trimmed.length > 32_768) return null
        // JIEQI CMS / Wenku8 error page (`错误原因：...`)
        val jieqiReason = Regex("""错误原因[：:]\s*([^<\r\n]{2,80})""").find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        if (!jieqiReason.isNullOrBlank()) return jieqiReason
        val jieqiReasonTrad = Regex("""錯誤原因[：:]\s*([^<\r\n]{2,80})""").find(trimmed)?.groupValues?.getOrNull(1)?.trim()
        if (!jieqiReasonTrad.isNullOrBlank()) return jieqiReasonTrad
        val sample = trimmed.take(4096)
        return when {
            sample.contains("校验码错误") -> "校验码错误"
            sample.contains("校驗碼錯誤") -> "校验码错误"
            sample.contains("验证码错误") -> "验证码错误"
            sample.contains("驗證碼錯誤") -> "验证码错误"
            sample.contains("请输入验证码") || sample.contains("请输入校验码") -> "需要输入验证码"
            sample.contains("密码错误") || sample.contains("密碼錯誤") -> "账号或密码错误"
            sample.contains("用户名或密码") || sample.contains("账号或密码") -> "账号或密码错误"
            sample.contains("用户不存在") || sample.contains("用戶不存在") -> "用户不存在"
            sample.contains("登录失败") || sample.contains("登入失敗") -> "账号或密码验证未通过"
            status in 400..499 && sample.contains("invalid", ignoreCase = true) -> "登录凭据无效"
            else -> null
        }
    }

    /**
     * Full async request-spec builder supporting `@js:` / `<js>` URL generators and JS mustache
     * expressions (e.g. `{{source.getLoginHeader() ? 0 : 1}}`, `{{java.put('key', key)}}`).
     */
    suspend fun buildRequestSpecAsync(
        rawTemplate: String,
        baseUrl: String,
        sourceHeaders: Map<String, String> = emptyMap(),
        key: String = "",
        page: Int = 1,
        jsCtx: LegadoJsContext? = null,
    ): LegadoHttpRequestSpec {
        var template = rawTemplate.trim()
        if (template.isEmpty()) {
            return buildRequestSpec(template, baseUrl, sourceHeaders, key, page)
        }
        val activeCtx = (jsCtx ?: LegadoJsContext(sourceHeaders = sourceHeaders)).copy(
            key = key,
            page = page,
            sourceHeaders = sourceHeaders,
        )
        val steps = splitOrderedSteps(template)
        val hasJsStep = steps.any { it is RuleStep.Js }
        if (hasJsStep) {
            var current: Any = ""
            for (step in steps) {
                current = when (step) {
                    is RuleStep.Expr -> {
                        if (step.rule.isBlank()) current else expandUrlMustacheWithJs(step.rule, baseUrl, key, page, activeCtx)
                    }
                    is RuleStep.Js -> {
                        val out = evalQuickJs(
                            script = step.script,
                            result = current,
                            rawSrc = current.toString(),
                            baseUrl = baseUrl,
                            jsCtx = activeCtx,
                        )
                        out?.toString().orEmpty()
                    }
                }
            }
            template = current.toString().trim()
        }
        // Expand any non-trivial JS mustache inside the resulting URL (e.g. {{source.getLoginHeader() ? 0 : 1}})
        if (MUSTACHE_REGEX.containsMatchIn(template)) {
            template = expandUrlMustacheWithJs(template, baseUrl, key, page, activeCtx)
        }
        return buildRequestSpec(template, baseUrl, sourceHeaders, key, page)
    }

    private suspend fun expandUrlMustacheWithJs(
        input: String,
        baseUrl: String,
        key: String,
        page: Int,
        jsCtx: LegadoJsContext,
    ): String {
        val matches = MUSTACHE_REGEX.findAll(input).toList()
        if (matches.isEmpty()) return input
        val sb = StringBuilder(input.length)
        var lastEnd = 0
        for (m in matches) {
            sb.append(input, lastEnd, m.range.first)
            val expr = m.groupValues[1].trim()
            val isSimple = expr.equals("page", ignoreCase = true) ||
                expr.equals("key", ignoreCase = true) ||
                expr.equals("baseUrl", ignoreCase = true) ||
                expr.matches(Regex("""page\s*[-+]\s*\d+""")) ||
                expr.matches(Regex("""\(page\s*-\s*1\)\s*\*\s*\d+"""))
            if (isSimple) {
                sb.append(m.value)
            } else {
                val evaluated = evalQuickJs(
                    script = expr,
                    result = "",
                    rawSrc = "",
                    baseUrl = baseUrl,
                    jsCtx = jsCtx,
                )?.toString().orEmpty()
                sb.append(evaluated)
            }
            lastEnd = m.range.last + 1
        }
        sb.append(input, lastEnd, input.length)
        return sb.toString()
    }

    fun buildRequestSpec(
        rawTemplate: String,
        baseUrl: String,
        sourceHeaders: Map<String, String> = emptyMap(),
        key: String = "",
        page: Int = 1,
    ): LegadoHttpRequestSpec {
        val trimmed = rawTemplate.trim()
        var urlPart = trimmed
        var optObj: JSONObject? = null
        val optMatch = LEGADO_URL_SPLIT_REGEX.find(trimmed)
        if (optMatch != null) {
            val candidateJson = optMatch.groupValues[1]
            val parsed = runCatching { JSONObject(candidateJson) }.getOrNull()
                ?: runCatching { JSONObject(candidateJson.replace('\'', '"')) }.getOrNull()
            if (parsed != null) {
                optObj = parsed
                urlPart = trimmed.substring(0, optMatch.range.first).trim()
            }
        }
        val charsetName = optObj?.optString("charset", "")?.trim()?.ifBlank { "UTF-8" } ?: "UTF-8"
        val resolvedCharset = resolveCharset(charsetName)
        val encodedKey = runCatching { URLEncoder.encode(key, resolvedCharset.name()) }.getOrElse { key }

        fun substituteVars(input: String, urlEncodeKey: Boolean): String {
            var s = input
                .replace("{{page}}", page.toString())
                .replace("{{baseUrl}}", baseUrl)
            s = s.replace("{{key}}", if (urlEncodeKey) encodedKey else key)
            s = MUSTACHE_REGEX.replace(s) { m ->
                val expr = m.groupValues[1].trim()
                when {
                    expr.equals("page", ignoreCase = true) -> page.toString()
                    expr.equals("key", ignoreCase = true) -> if (urlEncodeKey) encodedKey else key
                    expr.matches(Regex("""page\s*-\s*\d+""")) -> {
                        val delta = expr.substringAfter('-').trim().toIntOrNull() ?: 0
                        (page - delta).coerceAtLeast(0).toString()
                    }
                    expr.matches(Regex("""page\s*\+\s*\d+""")) -> {
                        val delta = expr.substringAfter('+').trim().toIntOrNull() ?: 0
                        (page + delta).toString()
                    }
                    expr.matches(Regex("""\(page\s*-\s*1\)\s*\*\s*\d+""")) -> {
                        val mul = expr.substringAfter('*').trim().toIntOrNull() ?: 1
                        ((page - 1).coerceAtLeast(0) * mul).toString()
                    }
                    else -> m.value
                }
            }
            return s
        }

        val rawSubstitutedUrl = resolveUrl(baseUrl, substituteVars(urlPart, urlEncodeKey = true))
        val finalUrl = if (resolvedCharset != Charsets.UTF_8) {
            encodeNonAsciiQueryChars(rawSubstitutedUrl, resolvedCharset)
        } else {
            rawSubstitutedUrl
        }
        val method = optObj?.optString("method", "GET")?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "GET" } ?: "GET"
        val headers = linkedMapOf<String, String>()
        headers.putAll(sourceHeaders)
        if (!headers.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
            headers["User-Agent"] = DEFAULT_UA
        }
        val optHeadersRaw = optObj?.opt("headers")
        when (optHeadersRaw) {
            is JSONObject -> {
                val keys = optHeadersRaw.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = if (optHeadersRaw.isNull(k)) "" else optHeadersRaw.optString(k, "").trim()
                    if (k.isNotBlank() && v.isNotEmpty()) headers[k] = v
                }
            }
            is String -> headers.putAll(parseSourceHeaders(optHeadersRaw))
        }
        val rawBody = optObj?.optString("body", "")?.takeIf { optObj.has("body") && !optObj.isNull("body") }
        val bodyBytes = if (rawBody != null) {
            val substituted = substituteVars(rawBody, urlEncodeKey = !rawBody.trimStart().startsWith("{"))
            if (method == "POST" && !headers.keys.any { it.equals("Content-Type", ignoreCase = true) }) {
                headers["Content-Type"] = if (substituted.trimStart().startsWith("{")) {
                    "application/json; charset=${resolvedCharset.name()}"
                } else {
                    "application/x-www-form-urlencoded; charset=${resolvedCharset.name()}"
                }
            }
            substituted.toByteArray(resolvedCharset)
        } else {
            null
        }
        return LegadoHttpRequestSpec(
            url = finalUrl,
            method = method,
            headers = headers,
            body = bodyBytes,
            charset = resolvedCharset.name(),
        )
    }

    /**
     * Percent-encodes any raw non-ASCII characters inside a URL's query/path using [charset]
     * (critical for GBK Legado sources like Wenku8 where `{{java.put('key', key)}}` or explore
     * tag links interpolate raw CJK characters into GET query strings with `{"charset":"gbk"}`).
     */
    internal fun encodeNonAsciiQueryChars(url: String, charset: Charset): String {
        if (url.all { it.code < 128 }) return url
        val sb = StringBuilder(url.length + 24)
        for (ch in url) {
            if (ch.code < 128) {
                sb.append(ch)
            } else {
                val bytes = ch.toString().toByteArray(charset)
                for (b in bytes) {
                    sb.append('%')
                    sb.append(String.format(Locale.US, "%02X", b.toInt() and 0xFF))
                }
            }
        }
        return sb.toString()
    }

    fun decodeResponseText(
        bytes: ByteArray,
        responseHeaders: Map<String, String>,
        preferredCharset: String = "UTF-8",
    ): String {
        if (bytes.isEmpty()) return ""
        val contentType = responseHeaders.entries.firstOrNull { it.key.equals("content-type", ignoreCase = true) }?.value.orEmpty()
        val headerCharset = HEADER_CHARSET_REGEX.find(contentType)?.groupValues?.getOrNull(1)
        if (!headerCharset.isNullOrBlank()) {
            return String(bytes, resolveCharset(headerCharset))
        }
        if (!preferredCharset.equals("UTF-8", ignoreCase = true)) {
            return String(bytes, resolveCharset(preferredCharset))
        }
        val headAscii = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
        val metaCharset = META_CHARSET_REGEX.find(headAscii)?.groupValues?.getOrNull(1)
        if (!metaCharset.isNullOrBlank()) {
            return String(bytes, resolveCharset(metaCharset))
        }
        // Fallback for legacy GBK/GB18030 Chinese novel sites (e.g. wenku8) whose responses omit
        // charset headers/meta tags: validate UTF-8 strictly before falling back to GB18030.
        val utf8Valid = runCatching {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes))
            true
        }.getOrDefault(false)
        return if (utf8Valid) {
            String(bytes, Charsets.UTF_8)
        } else {
            String(bytes, resolveCharset("GB18030"))
        }
    }

    internal fun resolveCharset(name: String): Charset {
        val norm = name.trim().lowercase(Locale.ROOT)
        return when {
            norm == "gb2312" || norm == "gbk" || norm == "gb18030" ->
                runCatching { Charset.forName("GB18030") }.getOrElse { Charsets.UTF_8 }
            else -> runCatching { Charset.forName(name) }.getOrElse { Charsets.UTF_8 }
        }
    }

    /**
     * Evaluates a Legado list rule (`bookList`, `chapterList`, `init`) against an HTML or JSON payload.
     * Each returned item is either a Jsoup [Element], a [JSONObject], or a [String].
     */
    suspend fun evalList(
        payload: Any,
        rule: String,
        baseUrl: String,
        httpClient: VeneraHttpClient? = null,
        sourceHeaders: Map<String, String> = emptyMap(),
        jsCtx: LegadoJsContext? = null,
    ): List<Any> {
        val trimmed = rule.trim()
        if (trimmed.isEmpty()) return emptyList()
        val activeCtx = jsCtx ?: LegadoJsContext(httpClient = httpClient, sourceHeaders = sourceHeaders)
        val rawSrcStr = payloadToRawString(payload)
        val steps = splitOrderedSteps(trimmed)
        var current: Any = payload
        for (step in steps) {
            current = when (step) {
                is RuleStep.Expr -> evalListWithoutJs(current, step.rule, baseUrl)
                is RuleStep.Js -> {
                    val expandedScript = expandDataMustacheForJs(step.script, current, baseUrl)
                    evalQuickJs(
                        script = expandedScript,
                        result = current,
                        rawSrc = rawSrcStr,
                        baseUrl = baseUrl,
                        jsCtx = activeCtx,
                    ) ?: emptyList<Any>()
                }
            }
        }
        return when (current) {
            is List<*> -> current.filterNotNull()
            is Elements -> current.toList()
            is JSONObject -> listOf(current)
            is JSONArray -> buildList {
                for (i in 0 until current.length()) {
                    current.opt(i)?.let { add(it) }
                }
            }
            is String -> {
                val s = current.trim()
                when {
                    s.startsWith("[") -> runCatching {
                        val arr = JSONArray(s)
                        buildList<Any> {
                            for (i in 0 until arr.length()) arr.opt(i)?.let { add(it) }
                        }
                    }.getOrElse { emptyList() }
                    s.startsWith("{") -> runCatching { listOf<Any>(JSONObject(s)) }.getOrElse { emptyList() }
                    s.startsWith("<") -> Jsoup.parseBodyFragment(s, baseUrl).body().children().toList()
                    s.isEmpty() -> emptyList()
                    else -> listOf(s)
                }
            }
            else -> listOf(current)
        }
    }

    /**
     * Evaluates a Legado scalar rule (`name`, `author`, `bookUrl`, `coverUrl`, `content`, `isVolume`, etc.).
     */
    suspend fun evalString(
        contextItem: Any,
        rule: String,
        baseUrl: String,
        isUrl: Boolean = false,
        asHtml: Boolean = false,
        httpClient: VeneraHttpClient? = null,
        sourceHeaders: Map<String, String> = emptyMap(),
        jsCtx: LegadoJsContext? = null,
    ): String {
        val trimmed = rule.trim()
        if (trimmed.isEmpty()) return ""
        val activeCtx = jsCtx ?: LegadoJsContext(httpClient = httpClient, sourceHeaders = sourceHeaders)
        val rawSrcStr = payloadToRawString(contextItem)
        val steps = splitOrderedSteps(trimmed)
        var current: Any = contextItem
        for (step in steps) {
            current = when (step) {
                is RuleStep.Expr -> evalStringWithoutJs(current, step.rule, baseUrl, asHtml = asHtml)
                is RuleStep.Js -> {
                    val expandedScript = expandDataMustacheForJs(step.script, current, baseUrl)
                    evalQuickJs(
                        script = expandedScript,
                        result = current,
                        rawSrc = rawSrcStr,
                        baseUrl = baseUrl,
                        jsCtx = activeCtx,
                    ) ?: ""
                }
            }
        }
        val text = when (current) {
            is Element -> if (asHtml) current.html() else current.text()
            is List<*> -> current.filterNotNull().joinToString("\n") {
                if (it is Element) (if (asHtml) it.html() else it.text()) else it.toString()
            }
            else -> current.toString()
        }.trim()
        return if (isUrl && text.isNotEmpty()) resolveUrl(baseUrl, text) else text
    }

    /**
     * Evaluates a Legado multi-value string rule (primarily `kind` / tags) where `&&` parts can be fed
     * into `@js:` as an array (`result.forEach(...)` / `Array.from(new Set(result))`).
     */
    suspend fun evalStringList(
        contextItem: Any,
        rule: String,
        baseUrl: String,
        jsCtx: LegadoJsContext,
    ): List<String> {
        val trimmed = rule.trim()
        if (trimmed.isEmpty()) return emptyList()
        val steps = splitOrderedSteps(trimmed)
        val hasJs = steps.any { it is RuleStep.Js }
        val firstExpr = (steps.firstOrNull() as? RuleStep.Expr)?.rule.orEmpty()
        // If no mustache template and rule feeds into JS with `&&` or expects array iteration, preserve list
        // (unless the script explicitly calls `result.split(...)`, which expects a String).
        val useListStart = hasJs &&
            firstExpr.isNotBlank() &&
            !MUSTACHE_REGEX.containsMatchIn(firstExpr) &&
            !trimmed.contains("result.split(") &&
            (firstExpr.contains("&&") || trimmed.contains("forEach") || trimmed.contains("Set(result)"))
        if (!useListStart) {
            val s = evalString(contextItem, trimmed, baseUrl, jsCtx = jsCtx)
            return s.split(Regex("[,，/|\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        }
        val rawSrcStr = payloadToRawString(contextItem)
        var current: Any = contextItem
        for ((idx, step) in steps.withIndex()) {
            current = when (step) {
                is RuleStep.Expr -> {
                    if (idx == 0) {
                        evalStringListWithoutJs(current, step.rule, baseUrl)
                    } else {
                        evalStringWithoutJs(current, step.rule, baseUrl, asHtml = false)
                    }
                }
                is RuleStep.Js -> {
                    val expandedScript = expandDataMustacheForJs(step.script, current, baseUrl)
                    evalQuickJs(
                        script = expandedScript,
                        result = current,
                        rawSrc = rawSrcStr,
                        baseUrl = baseUrl,
                        jsCtx = jsCtx,
                    ) ?: emptyList<String>()
                }
            }
        }
        val rawItems = when (current) {
            is List<*> -> current.mapNotNull { it?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
            is JSONArray -> (0 until current.length()).mapNotNull { current.optString(it, "").trim().takeIf { s -> s.isNotEmpty() } }
            else -> current.toString().split(Regex("[,，/|\\n]+")).map { it.trim() }.filter { it.isNotEmpty() }
        }
        return rawItems.flatMap { it.split(Regex("[,，/|\\n]+")) }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private fun evalStringListWithoutJs(contextItem: Any, rule: String, baseUrl: String): List<String> {
        val (exprPart, regexCleanups) = splitRegexSuffix(rule)
        val orBranches = splitTopLevel(exprPart, "||")
        for (branch in orBranches) {
            val andParts = splitTopLevel(branch, "&&")
            val out = ArrayList<String>()
            for (part in andParts) {
                val p = part.trim()
                if (p.isEmpty()) continue
                if (p.startsWith("@json:", ignoreCase = true) || p.startsWith("$")) {
                    val path = p.removePrefix("@json:").removePrefix("@JSON:").trim()
                    val jsonRoot = toJsonValue(contextItem)
                    if (jsonRoot != null) {
                        val items = evalJsonPathList(jsonRoot, path)
                        for (it in items) {
                            if (it == JSONObject.NULL) continue
                            val cleaned = applyRegexCleanups(it.toString(), regexCleanups)
                            if (cleaned.isNotEmpty()) out.add(cleaned)
                        }
                    }
                } else {
                    val v = applyRegexCleanups(evalSingleStringRule(contextItem, p, baseUrl, asHtml = false), regexCleanups)
                    if (v.isNotEmpty()) out.add(v)
                }
            }
            if (out.isNotEmpty()) return out
        }
        return emptyList()
    }

    private fun expandDataMustacheForJs(script: String, contextItem: Any, baseUrl: String): String {
        if (!MUSTACHE_REGEX.containsMatchIn(script)) return script
        return MUSTACHE_REGEX.replace(script) { m ->
            val inner = m.groupValues[1].trim()
            when {
                inner == "baseUrl" -> baseUrl
                inner.startsWith("$") ||
                    inner.startsWith("@@") ||
                    inner.startsWith("@css:", ignoreCase = true) ||
                    inner.startsWith("@json:", ignoreCase = true) -> {
                    evalStringWithoutJs(contextItem, inner, baseUrl, asHtml = false)
                }
                else -> m.value
            }
        }
    }

    private fun payloadToRawString(payload: Any): String = when (payload) {
        is Element -> payload.outerHtml()
        is JSONObject -> payload.toString()
        is JSONArray -> payload.toString()
        else -> payload.toString()
    }

    internal fun evalListWithoutJs(payload: Any, rule: String, baseUrl: String): List<Any> {
        val orBranches = splitTopLevel(rule, "||")
        for (branch in orBranches) {
            val andParts = splitTopLevel(branch, "&&")
            val combined = ArrayList<Any>()
            for (part in andParts) {
                combined.addAll(evalSingleListRule(payload, part.trim(), baseUrl))
            }
            if (combined.isNotEmpty()) return combined
        }
        return emptyList()
    }

    private fun evalSingleListRule(payload: Any, rawRule: String, baseUrl: String): List<Any> {
        if (rawRule.isEmpty()) return emptyList()
        val reverse = rawRule.startsWith("-")
        val cleanRule = (if (reverse) rawRule.removePrefix("-") else rawRule).trim().removePrefix("@@").trim()
        val result: List<Any> = when {
            cleanRule.startsWith("@json:", ignoreCase = true) || cleanRule.startsWith("$") -> {
                val path = cleanRule.removePrefix("@json:").removePrefix("@JSON:").trim()
                val jsonRoot = toJsonValue(payload) ?: return emptyList()
                evalJsonPathList(jsonRoot, path)
            }
            cleanRule.startsWith("@css:", ignoreCase = true) -> {
                val css = normalizeCssSelector(cleanRule.substring(5).trim())
                val doc = toJsoupElement(payload, baseUrl) ?: return emptyList()
                selectCssWithExclusions(doc, css)
            }
            cleanRule.startsWith("@XPath:", ignoreCase = true) || cleanRule.startsWith("//") || cleanRule.startsWith("./") -> {
                val xp = cleanRule.removePrefix("@XPath:").removePrefix("@xpath:").trim()
                val doc = toJsoupElement(payload, baseUrl) ?: return emptyList()
                evalXPathElements(doc, xp)
            }
            else -> {
                val doc = toJsoupElement(payload, baseUrl)
                if (doc != null) {
                    evalLegadoDomElements(doc, cleanRule)
                } else {
                    val jsonRoot = toJsonValue(payload) ?: return emptyList()
                    evalJsonPathList(jsonRoot, cleanRule)
                }
            }
        }
        return if (reverse) result.reversed() else result
    }

    internal fun evalStringWithoutJs(
        contextItem: Any,
        rule: String,
        baseUrl: String,
        asHtml: Boolean,
    ): String {
        val trimmedRule = rule.trim()
        if (trimmedRule.isEmpty()) return ""
        // Mustache interpolation template e.g. `https://example.com/book/{{$.id}}/` or `{{@@class.tag@text}}`
        if (MUSTACHE_REGEX.containsMatchIn(trimmedRule) && !trimmedRule.startsWith("@js:", ignoreCase = true)) {
            val (templatePart, trailingCleanups) = splitTrailingTemplateRegex(trimmedRule)
            val interpolated = MUSTACHE_REGEX.replace(templatePart) { match ->
                val inner = match.groupValues[1].trim()
                val quoted = QUOTED_LITERAL_REGEX.matchEntire(inner)
                if (quoted != null) {
                    quoted.groupValues[2]
                        .replace("\\n", "\n")
                        .replace("\\t", "\t")
                } else if (inner == "baseUrl") {
                    baseUrl
                } else {
                    evalStringWithoutJs(contextItem, inner, baseUrl, asHtml = false)
                }
            }
            return applyRegexCleanups(interpolated, trailingCleanups)
        }
        val (exprPart, regexCleanups) = splitRegexSuffix(trimmedRule)
        if (exprPart.isEmpty()) {
            // Pure regex extraction/replacement against current payload (e.g. `##url_next:'([^']*)'##$1###`)
            val raw = when (contextItem) {
                is Element -> if (asHtml) contextItem.outerHtml() else contextItem.text()
                else -> contextItem.toString()
            }
            return applyRegexCleanups(raw, regexCleanups)
        }
        val orBranches = splitTopLevel(exprPart, "||")
        var rawValue = ""
        for (branch in orBranches) {
            val andParts = splitTopLevel(branch, "&&")
            val pieceStrings = andParts.mapNotNull { part ->
                val v = evalSingleStringRule(contextItem, part.trim(), baseUrl, asHtml = asHtml)
                v.takeIf { it.isNotEmpty() }
            }
            if (pieceStrings.isNotEmpty()) {
                rawValue = pieceStrings.joinToString("\n")
                break
            }
        }
        return applyRegexCleanups(rawValue, regexCleanups)
    }

    /**
     * Splits trailing `##regex##replacement` outside `{{...}}` blocks in a mustache template rule.
     */
    private fun splitTrailingTemplateRegex(rule: String): Pair<String, List<LegadoSelectorEvaluator.RegexCleanup>> {
        var depth = 0
        var i = 0
        while (i < rule.length - 1) {
            if (rule[i] == '{' && rule[i + 1] == '{') {
                depth++
                i += 2
                continue
            }
            if (rule[i] == '}' && rule[i + 1] == '}' && depth > 0) {
                depth--
                i += 2
                continue
            }
            if (depth == 0 && rule[i] == '#' && rule[i + 1] == '#') {
                val head = rule.substring(0, i)
                val (_, cleanups) = splitRegexSuffix(rule.substring(i))
                return head to cleanups
            }
            i++
        }
        return rule to emptyList()
    }

    private fun evalSingleStringRule(
        contextItem: Any,
        rawRule: String,
        baseUrl: String,
        asHtml: Boolean,
    ): String {
        val rule = rawRule.trim().removePrefix("@@").trim()
        if (rule.isEmpty()) return ""
        if (rule.startsWith("@json:", ignoreCase = true) || rule.startsWith("$")) {
            val path = rule.removePrefix("@json:").removePrefix("@JSON:").trim()
            val jsonRoot = toJsonValue(contextItem) ?: return ""
            return evalJsonPathString(jsonRoot, path)
        }
        if (rule.startsWith("@css:", ignoreCase = true)) {
            val expr = rule.substring(5).trim()
            val doc = toJsoupElement(contextItem, baseUrl) ?: return ""
            val (sel, attr) = splitCssAndAttr(expr)
            val normSel = normalizeCssSelector(sel)
            val matched = if (normSel.isEmpty()) listOf(doc) else selectCssWithExclusions(doc, normSel)
            return extractFromElements(matched, attr, asHtml)
        }
        if (rule.startsWith("@XPath:", ignoreCase = true) || rule.startsWith("//") || rule.startsWith("./")) {
            val xp = rule.removePrefix("@XPath:").removePrefix("@xpath:").trim()
            val doc = toJsoupElement(contextItem, baseUrl) ?: return ""
            return evalXPathString(doc, xp, asHtml)
        }
        if (contextItem is JSONObject && !rule.contains("@") && !rule.contains(" ")) {
            val direct = evalJsonPathString(contextItem, "$.$rule")
            if (direct.isNotEmpty()) return direct
        }
        val el = toJsoupElement(contextItem, baseUrl)
        if (el != null) {
            val pureAttr = rule.removePrefix("@")
            if (pureAttr in PURE_ATTR_NAMES || pureAttr.startsWith("data-", ignoreCase = true) || pureAttr in COMMON_HTML_ATTRS) {
                return extractFromElements(listOf(el), pureAttr, asHtml)
            }
            val segments = rule.split("@").map { it.trim() }.filter { it.isNotEmpty() }
            if (segments.isEmpty()) return ""
            val last = segments.last()
            val hasExplicitAttr = last in PURE_ATTR_NAMES ||
                last.startsWith("data-", ignoreCase = true) ||
                last in COMMON_HTML_ATTRS
            val selectorSegments = if (hasExplicitAttr && segments.size > 1) segments.dropLast(1) else segments
            val attrName = if (hasExplicitAttr) last else null
            var currentElements: List<Element> = listOf(el)
            for (seg in selectorSegments) {
                val next = ArrayList<Element>()
                for (cur in currentElements) {
                    next.addAll(evalLegadoDomStep(cur, seg))
                }
                currentElements = next
                if (currentElements.isEmpty()) break
            }
            return extractFromElements(currentElements, attrName, asHtml)
        }
        return ""
    }

    private val PURE_ATTR_NAMES = setOf("text", "textNodes", "ownText", "html", "all", "href", "src")
    private val COMMON_HTML_ATTRS = setOf("title", "alt", "value", "content", "data-src", "data-original", "data-lazy-src", "data-url")

    internal fun normalizeCssSelector(raw: String): String {
        if (raw.isBlank() || !raw.contains('[')) return raw.trim()
        return CSS_ATTR_UNQUOTED_REGEX.replace(raw.trim()) { m ->
            val attr = m.groupValues[1]
            val value = m.groupValues[2].trim()
            "[$attr=\"$value\"]"
        }
    }

    private fun splitCssAndAttr(expr: String): Pair<String, String?> {
        val lastAt = expr.lastIndexOf('@')
        if (lastAt < 0) return expr to null
        val tail = expr.substring(lastAt + 1).trim()
        val head = expr.substring(0, lastAt).trim()
        return head to tail.ifBlank { null }
    }

    internal fun extractFromElements(
        elements: List<Element>,
        attr: String?,
        defaultHtml: Boolean,
    ): String {
        if (elements.isEmpty()) return ""
        val effectiveAttr = attr ?: if (defaultHtml) "html" else "text"
        return when (effectiveAttr.lowercase(Locale.ROOT)) {
            "text" -> elements.mapNotNull { it.text().trim().takeIf { s -> s.isNotEmpty() } }.joinToString("\n")
            "owntext" -> elements.mapNotNull { it.ownText().trim().takeIf { s -> s.isNotEmpty() } }.joinToString("\n")
            "textnodes" -> elements.flatMap { el ->
                el.textNodes().map { it.text().trim() }.filter { it.isNotEmpty() }
            }.joinToString("\n")
            "html" -> elements.joinToString("\n") { it.html() }
            "all" -> elements.joinToString("\n") { it.outerHtml() }
            else -> elements.mapNotNull { el ->
                el.attr(effectiveAttr).trim().takeIf { it.isNotEmpty() }
            }.firstOrNull().orEmpty()
        }
    }

    private fun evalLegadoDomElements(root: Element, rule: String): List<Element> {
        val segments = rule.split("@").map { it.trim() }.filter { it.isNotEmpty() }
        var current = listOf(root)
        for (seg in segments) {
            val next = ArrayList<Element>()
            for (el in current) {
                next.addAll(evalLegadoDomStep(el, seg))
            }
            current = next
            if (current.isEmpty()) break
        }
        return current
    }

    /**
     * Evaluates one step of a Legado DOM selector:
     * - `children` or `.0` / `.-1` (direct child index)
     * - `class.item.0` / `class.foo bar` / `class.item!0:1`
     * - `tag.li.0` / `tag.a.-1`
     * - `id.content`
     * - `text.小说目录`
     * - Standard CSS selector (optionally with trailing `.index` or `!exclude` suffix)
     */
    private fun evalLegadoDomStep(root: Element, step: String): List<Element> {
        val trimmed = step.trim()
        if (trimmed.isEmpty()) return listOf(root)
        if (trimmed == "children") return root.children().toList()

        // Direct child index step like `.0`, `.3`, `.-1` (used in wenku.json!)
        val relIdxMatch = RELATIVE_INDEX_STEP_REGEX.matchEntire(trimmed)
        if (relIdxMatch != null) {
            return applyIndexToken(root.children().toList(), relIdxMatch.groupValues[1])
        }

        val bangIdx = trimmed.indexOf('!')
        val mainPart = if (bangIdx > 0) trimmed.substring(0, bangIdx).trim() else trimmed
        val excludeSpec = if (bangIdx > 0) trimmed.substring(bangIdx + 1).trim() else ""

        val matched: List<Element> = when {
            mainPart.startsWith("class.") -> {
                val after = mainPart.removePrefix("class.").trim()
                val idxMatch = TRAILING_INDEX_REGEX.matchEntire(after)
                val rawClass = (idxMatch?.groupValues?.get(1) ?: after).trim()
                val idxToken = idxMatch?.groupValues?.get(2)?.trim()
                val found = if (rawClass.isEmpty()) {
                    emptyList()
                } else if (rawClass.contains(' ')) {
                    val css = rawClass.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString("") { ".$it" }
                    runCatching { root.select(css).toList() }.getOrDefault(emptyList())
                } else {
                    root.getElementsByClass(rawClass).toList()
                }
                applyIndexToken(found, idxToken)
            }
            mainPart.startsWith("tag.") -> {
                val tokens = mainPart.removePrefix("tag.").split(".")
                val tag = tokens.firstOrNull().orEmpty().trim()
                val idxToken = tokens.getOrNull(1)?.trim()
                val found = if (tag.isEmpty()) emptyList() else root.getElementsByTag(tag).toList()
                applyIndexToken(found, idxToken)
            }
            mainPart.startsWith("id.") -> {
                val idVal = mainPart.removePrefix("id.").substringBefore('.').trim()
                if (idVal.isEmpty()) emptyList() else listOfNotNull(root.getElementById(idVal))
            }
            mainPart.startsWith("text.") -> {
                val needle = mainPart.removePrefix("text.").trim()
                if (needle.isEmpty()) emptyList() else root.getElementsContainingOwnText(needle).toList()
            }
            else -> {
                val normCss = normalizeCssSelector(mainPart)
                val idxMatch = TRAILING_INDEX_REGEX.matchEntire(normCss)
                if (idxMatch != null && !idxMatch.groupValues[1].endsWith("[")) {
                    val css = idxMatch.groupValues[1].trim()
                    val idx = idxMatch.groupValues[2]
                    val found = runCatching { root.select(css).toList() }.getOrDefault(emptyList())
                    applyIndexToken(found, idx)
                } else {
                    runCatching { root.select(normCss).toList() }.getOrDefault(emptyList())
                }
            }
        }
        return applyExclusions(matched, excludeSpec)
    }

    private fun selectCssWithExclusions(root: Element, cssWithOptionalBang: String): List<Element> {
        val bangIdx = cssWithOptionalBang.indexOf('!')
        val css = normalizeCssSelector(if (bangIdx > 0) cssWithOptionalBang.substring(0, bangIdx).trim() else cssWithOptionalBang)
        val excl = if (bangIdx > 0) cssWithOptionalBang.substring(bangIdx + 1).trim() else ""
        val found = runCatching { root.select(css).toList() }.getOrDefault(emptyList())
        return applyExclusions(found, excl)
    }

    internal fun toJsoupElement(payload: Any, baseUrl: String): Element? = when (payload) {
        is Element -> payload
        is String -> {
            val t = payload.trim()
            if (t.isEmpty() || t.startsWith("{") || t.startsWith("[")) null
            else Jsoup.parse(t, baseUrl)
        }
        else -> null
    }

    private fun evalXPathString(root: Element, rawXPath: String, asHtml: Boolean): String =
        LegadoSelectorEvaluator.evalXPathString(root, rawXPath, asHtml)
    private fun evalXPathElements(root: Element, rawXPath: String): List<Element> =
        LegadoSelectorEvaluator.evalXPathElements(root, rawXPath)
    private fun applyIndexToken(list: List<Element>, idxToken: String?): List<Element> =
        LegadoSelectorEvaluator.applyIndexToken(list, idxToken)
    private fun applyExclusions(list: List<Element>, excludeSpec: String): List<Element> =
        LegadoSelectorEvaluator.applyExclusions(list, excludeSpec)
    private fun toJsonValue(payload: Any): Any? =
        LegadoSelectorEvaluator.toJsonValue(payload)
    private fun evalJsonPathList(root: Any, rawPath: String): List<Any> =
        LegadoSelectorEvaluator.evalJsonPathList(root, rawPath)
    private fun evalJsonPathString(root: Any, rawPath: String): String =
        LegadoSelectorEvaluator.evalJsonPathString(root, rawPath)
    private fun splitRegexSuffix(rule: String): Pair<String, List<LegadoSelectorEvaluator.RegexCleanup>> =
        LegadoSelectorEvaluator.splitRegexSuffix(rule)
    private fun applyRegexCleanups(input: String, cleanups: List<LegadoSelectorEvaluator.RegexCleanup>): String =
        LegadoSelectorEvaluator.applyRegexCleanups(input, cleanups)
    private fun splitTopLevel(input: String, delimiter: String): List<String> =
        LegadoSelectorEvaluator.splitTopLevel(input, delimiter)

    /**
     * Splits a Legado rule into ordered execution steps preserving the exact relative position of
     * `<js>...</js>`, regular rule expressions, and trailing `@js:...` blocks.
     */
    private fun splitOrderedSteps(rule: String): List<RuleStep> {
        val steps = ArrayList<RuleStep>()
        var remaining = rule
        var trailingAtJs: String? = null
        val atJsIdx = findTopLevelAtJs(remaining)
        if (atJsIdx >= 0) {
            trailingAtJs = remaining.substring(atJsIdx + 4).trim()
            remaining = remaining.substring(0, atJsIdx).trim()
        }
        var cursor = 0
        for (m in INLINE_JS_TAG_REGEX.findAll(remaining)) {
            val before = remaining.substring(cursor, m.range.first).trim()
            if (before.isNotEmpty()) steps.add(RuleStep.Expr(before))
            val jsBody = m.groupValues[1].trim()
            if (jsBody.isNotEmpty()) steps.add(RuleStep.Js(jsBody))
            cursor = m.range.last + 1
        }
        val tail = remaining.substring(cursor).trim()
        if (tail.isNotEmpty()) steps.add(RuleStep.Expr(tail))
        if (!trailingAtJs.isNullOrBlank()) steps.add(RuleStep.Js(trailingAtJs))
        return steps
    }

    private fun findTopLevelAtJs(rule: String): Int {
        var i = 0
        var insideJsTag = false
        while (i < rule.length) {
            if (!insideJsTag && rule.startsWith("<js>", i, ignoreCase = true)) {
                insideJsTag = true
                i += 4
                continue
            }
            if (insideJsTag && rule.startsWith("</js>", i, ignoreCase = true)) {
                insideJsTag = false
                i += 5
                continue
            }
            if (!insideJsTag && rule.startsWith("@js:", i, ignoreCase = true)) {
                return i
            }
            i++
        }
        return -1
    }

    // ── QuickJS Legado 3.x Runtime Sandbox ──

    private suspend fun evalQuickJs(
        script: String,
        result: Any,
        rawSrc: String,
        baseUrl: String,
        jsCtx: LegadoJsContext,
        rescueExploreGlobalsOnThrow: Boolean = false,
    ): Any? = LegadoQuickJsSandbox.eval(
        script = script,
        result = result,
        rawSrc = rawSrc,
        baseUrl = baseUrl,
        jsCtx = jsCtx,
        rescueExploreGlobalsOnThrow = rescueExploreGlobalsOnThrow,
    )

    /**
     * Converts raw Legado chapter HTML or plain text into SQuartor's native [EpubBlock] sequence:
     * - Clean text paragraphs (`kind = "paragraph"`)
     * - Inline light novel illustrations (`kind = "image"`, `imageSrc = "sq-webnovel-img://..."`)
     * - Applies optional Legado `replaceRegex` purification rules cleanly.
     */
    fun parseChapterHtmlToBlocks(
        rawHtmlOrText: String,
        sourceUrl: String,
        chapterUrl: String,
        replaceRegex: String = "",
    ): List<EpubBlock> {
        var cleaned = rawHtmlOrText.trim()
        if (cleaned.isEmpty()) return emptyList()
        if (replaceRegex.isNotBlank()) {
            cleaned = applyContentReplaceRegex(cleaned, replaceRegex)
        }
        val looksLikeHtml = cleaned.contains("<p", ignoreCase = true) ||
            cleaned.contains("<br", ignoreCase = true) ||
            cleaned.contains("<div", ignoreCase = true) ||
            cleaned.contains("<img", ignoreCase = true)
        if (!looksLikeHtml) {
            return cleaned.lines()
                .map { sanitizeNovelParagraphText(it) }
                .filter { it.isNotEmpty() }
                .map { EpubBlock(kind = "paragraph", text = it) }
        }
        val doc: Document = Jsoup.parseBodyFragment(cleaned, chapterUrl)
        doc.select("script, style, noscript, iframe, ins, .ads, .ad, [style*='display:none']").remove()
        val blocks = ArrayList<EpubBlock>()
        val textBuffer = StringBuilder()

        fun flushParagraph() {
            val raw = textBuffer.toString()
            textBuffer.setLength(0)
            for (line in raw.lines()) {
                val t = sanitizeNovelParagraphText(line)
                if (t.isNotEmpty()) {
                    blocks.add(EpubBlock(kind = "paragraph", text = t))
                }
            }
        }

        fun walk(node: Node) {
            when (node) {
                is TextNode -> {
                    textBuffer.append(node.wholeText)
                }
                is Element -> {
                    val tag = node.tagName().lowercase(Locale.ROOT)
                    when (tag) {
                        "br" -> textBuffer.append('\n')
                        "sup" -> {
                            val supText = node.text().replace('\u00A0', ' ').replace('\u3000', ' ').trim()
                            val isParagraphStart = textBuffer.isEmpty() || textBuffer.all { it.isWhitespace() || it == '\u3000' }
                            val isLeadingEngineBadge = isParagraphStart &&
                                supText.length in 1..4 &&
                                supText.all { it in 'a'..'z' || it in 'A'..'Z' }
                            if (!isLeadingEngineBadge) {
                                for (child in node.childNodes()) walk(child)
                            }
                        }
                        "img" -> {
                            flushParagraph()
                            val rawSrc = node.attr("data-src").trim()
                                .ifBlank { node.attr("data-original").trim() }
                                .ifBlank { node.attr("data-lazy-src").trim() }
                                .ifBlank { node.attr("src").trim() }
                            val absUrl = resolveUrl(chapterUrl, rawSrc)
                            if (absUrl.isNotEmpty()) {
                                blocks.add(
                                    EpubBlock(
                                        kind = "image",
                                        text = node.attr("alt").trim(),
                                        imageSrc = WebNovelStreamEngine.buildIllustrationUri(sourceUrl, absUrl),
                                    ),
                                )
                            }
                        }
                        "p", "div", "section", "article", "li", "blockquote", "h1", "h2", "h3", "h4" -> {
                            flushParagraph()
                            for (child in node.childNodes()) walk(child)
                            flushParagraph()
                        }
                        else -> {
                            for (child in node.childNodes()) walk(child)
                        }
                    }
                }
            }
        }

        for (child in doc.body().childNodes()) {
            walk(child)
        }
        flushParagraph()
        return blocks
    }

    private fun applyContentReplaceRegex(input: String, replaceRegex: String): String {
        var out = input
        val lines = replaceRegex.lines().map { it.trim() }.filter { it.isNotEmpty() }
        for (line in lines) {
            val parts = line.removePrefix("##").split("##")
            val pattern = parts.getOrNull(0).orEmpty()
            val replacement = parts.getOrNull(1).orEmpty()
            if (pattern.isEmpty()) continue
            out = runCatching { Regex(pattern).replace(out, replacement) }.getOrDefault(out)
        }
        return out
    }

    /**
     * Generic paragraph normalization for web-novel chapters:
     * normalizes non-breaking / full-width spaces and strips leading Unicode superscript/modifier
     * translation-engine markers (e.g. `ˢ`, `ᴳ`, `ʸ`, `ᴮ`, `ᴰ`) when followed by body text.
     */
    internal fun sanitizeNovelParagraphText(raw: String): String {
        val trimmed = raw.replace('\u00A0', ' ').replace('\u3000', ' ').trim()
        if (trimmed.isEmpty()) return ""
        var i = 0
        while (i < trimmed.length && isLeadingSuperscriptMarkerChar(trimmed[i])) {
            i++
        }
        if (i == 0) return trimmed
        val rest = trimmed.substring(i).trimStart()
        return if (rest.isNotEmpty()) rest else trimmed
    }

    private fun isLeadingSuperscriptMarkerChar(ch: Char): Boolean {
        val code = ch.code
        return code in 0x02B0..0x02FF ||
            code in 0x1D2C..0x1D6A ||
            code in 0x1D9B..0x1DBF ||
            code == 0x2071 ||
            code == 0x207F
    }
}
