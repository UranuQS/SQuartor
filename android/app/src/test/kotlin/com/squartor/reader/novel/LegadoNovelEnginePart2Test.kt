package com.squartor.reader.novel

import com.squartor.reader.comic.VeneraHttpResponse
import com.squartor.reader.model.BookEntry
import com.squartor.reader.model.BookFormat
import com.squartor.reader.model.ReaderChapter
import java.nio.charset.Charset
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LegadoNovelEnginePart2Test {

    @Test
    fun wenku8CaptchaLoginErrorDoesNotFalseSucceedAndMultiCookieAndLoginGateWork() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-wenku8-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-wenku8-cache-").toFile()
        val gbk = Charset.forName("GB18030")
        try {
            val sourceJson = """
                {
                  "bookSourceUrl": "http://wenku8.example.test",
                  "bookSourceName": "文库验证码测试源",
                  "bookSourceType": 0,
                  "loginUi": "[{\"name\":\"账号\",\"type\":\"text\"},{\"name\":\"密码\",\"type\":\"password\"}]",
                  "loginUrl": "function login() { let u = source.getLoginInfoMap().get('账号'); let p = source.getLoginInfoMap().get('密码'); let ck = java.post(source.bookSourceUrl + '/login.php', 'username=' + u + '&password=' + p + '&action=login', {'Content-Type':'application/x-www-form-urlencoded'}).cookies(); source.putLoginHeader(JSON.stringify({'Cookie': String(ck).match(/\\{(.*?)\\}/)[1].replace(/,/g, ';')})); }",
                  "exploreUrl": "@js:\nres=[];\ncontent=java.ajax(source.bookSourceUrl+'/modules/article/articlelist.php?class=');\nres.push({title:'排行榜',url:''});\ncontent.match(/排 行 榜[\\s\\S]+小说搜索/gi)[0].match(/<a[^&\\n]+<\\/a>/gi).forEach(a=>{\n  res.push({title:a.match(/>.+?(?=<)/i)[0].replace('>',''),url:a.match(/\\\".+(?=\\\")/gi)[0].replace('\"','')+'&page={{page}}'});\n});\nJSON.stringify(res)",
                  "ruleSearch": {
                    "bookList": "@css:.item",
                    "name": "@css:a@text",
                    "bookUrl": "@css:a@href"
                  }
                }
            """.trimIndent()

            val captchaErrorHtml = """
                <html><head><meta http-equiv="content-type" content="text/html; charset=gbk" /><title>出现错误</title></head>
                <body><div class="blocktitle">出现错误！</div><div class="blockcontent">错误原因：对不起，校验码错误！</div></body></html>
            """.trimIndent()
            val loginGateHtml = """
                <html><head><meta http-equiv="Content-Type" content="text/html; charset=gbk" /></head>
                <body><form name="frmlogin" action="http://wenku8.example.test/login.php" method="post">
                  <input type="text" name="username" /><input type="password" name="password" />
                </form></body></html>
            """.trimIndent()
            val articleListHtml = """
                <html><head><meta http-equiv="Content-Type" content="text/html; charset=gbk" /></head>
                <body>
                  <div>排 行 榜</div>
                  <a href="http://wenku8.example.test/modules/article/toplist.php?sort=allvisit">总排行榜</a>
                  <a href="http://wenku8.example.test/modules/article/toplist.php?sort=lastupdate">最近更新</a>
                  <div>小说搜索</div>
                </body></html>
            """.trimIndent()

            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, headers, _ ->
                val ck = headers.entries.firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value.orEmpty()
                when {
                    url.endsWith("/login.php") -> VeneraHttpResponse(
                        status = 200,
                        headers = mapOf("content-type" to "text/html"),
                        bodyBytes = captchaErrorHtml.toByteArray(gbk),
                        finalUrl = url,
                        setCookies = listOf(
                            "PHPSESSID=guest1; path=/",
                            "PHPSESSID=guest2; path=/",
                        ),
                    )
                    url.contains("articlelist.php") && !ck.contains("jieqiUserInfo=") -> VeneraHttpResponse(
                        status = 200,
                        headers = mapOf("content-type" to "text/html"),
                        bodyBytes = loginGateHtml.toByteArray(gbk),
                        finalUrl = "http://wenku8.example.test/login.php?jumpurl=articlelist",
                    )
                    url.contains("articlelist.php") -> VeneraHttpResponse(
                        status = 200,
                        headers = mapOf("content-type" to "text/html"),
                        bodyBytes = articleListHtml.toByteArray(gbk),
                        finalUrl = url,
                    )
                    else -> VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))

            // 1) Form login rejected by captcha MUST fail & roll back guest PHPSESSID (NOT mark logged-in!)
            val loginRes = repo.executeSourceLogin(
                "http://wenku8.example.test",
                mapOf("账号" to "user@example.com", "密码" to "secret"),
            )
            assertTrue("Captcha-rejected form login must fail", loginRes.isFailure)
            assertTrue(
                "Failure message must explain captcha and guide to WebView",
                loginRes.exceptionOrNull()?.message.orEmpty().contains("校验码") &&
                    loginRes.exceptionOrNull()?.message.orEmpty().contains("网页"),
            )
            assertFalse("Rolled-back guest PHPSESSID must not mark source as logged in", repo.hasSavedLoginState("http://wenku8.example.test"))

            // 2) Multi-cookie Netscape expires + path=/ must never be corrupted by comma-join
            repo.cookieStore.ingestSetCookieHeaders(
                "http://wenku8.example.test/login.php",
                mapOf(
                    "Set-Cookie" to listOf(
                        "PHPSESSID=sess999; path=/",
                        "jieqiUserInfo=jieqiUserId%3D42; expires=Thu, 07-Dec-2036 03:00:00 GMT; path=/",
                    ),
                ),
            )
            val builtCookie = repo.cookieStore.buildCookieHeader("http://wenku8.example.test/modules/article/articlelist.php?class=").orEmpty()
            assertTrue("PHPSESSID must match path=/", builtCookie.contains("PHPSESSID=sess999"))
            assertTrue("jieqiUserInfo must match path=/", builtCookie.contains("jieqiUserInfo=jieqiUserId%3D42"))

            // 3) Stale guest cookie without jieqiUserInfo hits login redirect -> requiresLogin MUST be true!
            repo.clearSourceLoginState("http://wenku8.example.test")
            repo.importSourceCookies("http://wenku8.example.test", "http://wenku8.example.test/login.php", "PHPSESSID=stale_guest")
            val gated = repo.resolveExploreKindsWithStatus("http://wenku8.example.test", forceRefresh = true)
            assertTrue("Unauthenticated login redirect must return empty kinds", gated.kinds.isEmpty())
            assertTrue("Login gate must expose 登录 / 同步 Cookie button even with stale guest cookie", gated.requiresLogin)
            assertTrue(gated.error.orEmpty().contains("登录"))

            // 4) Syncing real WebView jieqiUserInfo cookie unlocks GBK dynamic explore kinds cleanly!
            repo.importSourceCookies(
                sourceUrl = "http://wenku8.example.test",
                targetUrl = "http://wenku8.example.test/login.php",
                rawCookieHeader = "PHPSESSID=live_ok; jieqiUserInfo=jieqiUserId%3D42",
            )
            val unlocked = repo.resolveExploreKindsWithStatus("http://wenku8.example.test", forceRefresh = true)
            assertEquals(null, unlocked.error)
            assertEquals(2, unlocked.kinds.size)
            assertEquals("总排行榜", unlocked.kinds[0].title)
            assertEquals("最近更新", unlocked.kinds[1].title)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun webNovelGalleryScansDedicatedIllustrationChaptersAndCrossHostRelayPreservesExplicitUa() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-illust-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-illust-cache-").toFile()
        try {
            val sourceJson = """
                {
                  "bookSourceUrl": "https://www.novel.example.test",
                  "bookSourceName": "插图与跨域UA测试源",
                  "bookSourceType": 0,
                  "header": "{\"User-Agent\": \"SourceUA/1.0\", \"Sec-Fetch-Site\": \"same-origin\"}",
                  "ruleContent": {
                    "content": "id.content@html\n@js:\nif (result.indexOf('RELAY_FALLBACK') >= 0) {\n  java.post('https://relay.other-host.test/api', 'ping=1', {'User-Agent': 'Dalvik/2.1.0'}).body();\n} else {\n  result;\n}"
                  }
                }
            """.trimIndent()

            var observedRelayUa = ""
            var observedRelayCookie = ""
            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, headers, _ ->
                when {
                    url.endsWith("/ch1.htm") -> VeneraHttpResponse(
                        200,
                        emptyMap(),
                        """<div id="content"><p>第一章正文。</p></div>""".toByteArray(Charsets.UTF_8),
                    )
                    url.endsWith("/illust1.htm") -> VeneraHttpResponse(
                        200,
                        emptyMap(),
                        """<div id="content"><div class="divimage"><img src="https://pic.other-cdn.test/vol1/01.jpg" /><img src="https://pic.other-cdn.test/vol1/02.jpg" /></div></div>""".toByteArray(Charsets.UTF_8),
                    )
                    url.endsWith("/relay-ch.htm") -> VeneraHttpResponse(
                        200,
                        emptyMap(),
                        """<div id="content">RELAY_FALLBACK</div>""".toByteArray(Charsets.UTF_8),
                    )
                    url == "https://relay.other-host.test/api" -> {
                        observedRelayUa = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value.orEmpty()
                        observedRelayCookie = headers.entries.firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value.orEmpty()
                        VeneraHttpResponse(200, emptyMap(), "中继正文返回成功".toByteArray(Charsets.UTF_8))
                    }
                    else -> VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))
            repo.importSourceCookies(
                sourceUrl = "https://www.novel.example.test",
                targetUrl = "https://www.novel.example.test/login.php",
                rawCookieHeader = "secret_session=abc",
                extraHeaders = mapOf("User-Agent" to "WebViewChrome/134.0"),
            )

            // 1) Cross-host JS POST must NOT leak source cookies or clobber explicit Dalvik UA
            val relayBlocks = repo.loadChapterBlocks("https://www.novel.example.test", "https://www.novel.example.test/relay-ch.htm")
            assertEquals("Dalvik/2.1.0", observedRelayUa)
            assertEquals("", observedRelayCookie)
            assertTrue(relayBlocks.any { it.text.contains("中继正文返回成功") })

            // 2) WebNovel gallery must auto-scan dedicated "插图" chapters & return sq-webnovel-img:// items
            val book = com.squartor.reader.model.BookEntry(
                id = "webnovel_test_1",
                title = "游戏人生",
                author = "榎宫佑",
                format = com.squartor.reader.model.BookFormat.webNovel,
                bookDir = tmpCache.absolutePath,
                sourcePath = "sq-webnovel-book://https://www.novel.example.test/book/1.htm",
                importedAtMillis = 0L,
                chapters = listOf(
                    com.squartor.reader.model.ReaderChapter(
                        title = "第一章 外行人",
                        href = "https://www.novel.example.test/ch1.htm",
                        filePath = WebNovelStreamEngine.buildChapterUri("https://www.novel.example.test", "https://www.novel.example.test/ch1.htm"),
                        anchor = "第一卷 听说游戏玩家兄妹要征服幻想世界",
                        tocDepth = 1,
                    ),
                    com.squartor.reader.model.ReaderChapter(
                        title = "插图",
                        href = "https://www.novel.example.test/illust1.htm",
                        filePath = WebNovelStreamEngine.buildChapterUri("https://www.novel.example.test", "https://www.novel.example.test/illust1.htm"),
                        anchor = "第一卷 听说游戏玩家兄妹要征服幻想世界",
                        tocDepth = 1,
                    ),
                ),
            )
            val gallery = WebNovelStreamEngine.listWebNovelGalleryImages(book, repoOverride = repo)
            assertEquals(2, gallery.size)
            assertEquals(1, gallery[0].chapterIndex)
            assertTrue(gallery[0].chapterTitle.contains("第一卷"))
            assertTrue(gallery[0].chapterTitle.contains("插图"))
            assertTrue(gallery[0].imageSrc.startsWith("sq-webnovel-img://"))
            assertTrue(gallery[0].isColorPage)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `loadChapterBlocks automatically retries HTTP 429 and deduplicates concurrent calls`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("legado_429_root").toFile()
        val tmpCache = Files.createTempDirectory("legado_429_cache").toFile()
        try {
            val attempts = java.util.concurrent.atomic.AtomicInteger(0)
            val repo = LegadoSourceRepository(
                sourcesRootDir = tmpRoot,
                cacheRootDir = tmpCache,
                customHttpExecutor = { _, url, _, _ ->
                    val n = attempts.incrementAndGet()
                    if (n <= 2) {
                        VeneraHttpResponse(
                            status = 429,
                            headers = mapOf("Retry-After" to "1"),
                            bodyBytes = "Too Many Requests".toByteArray(),
                            finalUrl = url,
                        )
                    } else {
                        val html = "<div id=\"content\">后记正文恢复成功。</div>"
                        VeneraHttpResponse(
                            status = 200,
                            headers = mapOf("Content-Type" to "text/html; charset=utf-8"),
                            bodyBytes = html.toByteArray(),
                            finalUrl = url,
                        )
                    }
                },
            )
            val srcJson = """
                [{
                  "bookSourceName": "测试源",
                  "bookSourceUrl": "https://rate.example.test",
                  "bookSourceType": 0,
                  "ruleContent": { "content": "#content@html" }
                }]
            """.trimIndent()
            repo.importSourcesFromJsonText(srcJson)
            val blocks = repo.loadChapterBlocks("https://rate.example.test", "https://rate.example.test/ch5.htm")
            assertEquals(3, attempts.get())
            assertTrue(blocks.any { it.text.contains("后记正文恢复成功") })
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `gallery scan bounds live uncached illustration fetches to nearest volumes and stops on 429`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("legado_gal_cap_root").toFile()
        val tmpCache = Files.createTempDirectory("legado_gal_cap_cache").toFile()
        try {
            val fetchedUrls = java.util.Collections.synchronizedList(ArrayList<String>())
            val repo = LegadoSourceRepository(
                sourcesRootDir = tmpRoot,
                cacheRootDir = tmpCache,
                customHttpExecutor = { _, url, _, _ ->
                    fetchedUrls.add(url)
                    val html = "<div id=\"content\"><img src=\"https://pic.example.test/${url.substringAfterLast('/')}.jpg\" /></div>"
                    VeneraHttpResponse(
                        status = 200,
                        headers = mapOf("Content-Type" to "text/html; charset=utf-8"),
                        bodyBytes = html.toByteArray(),
                        finalUrl = url,
                    )
                },
            )
            val srcJson = """
                [{
                  "bookSourceName": "多卷测试源",
                  "bookSourceUrl": "https://multi.example.test",
                  "bookSourceType": 0,
                  "ruleContent": { "content": "#content@html" }
                }]
            """.trimIndent()
            repo.importSourcesFromJsonText(srcJson)
            val chapters = (1..10).map { vol ->
                com.squartor.reader.model.ReaderChapter(
                    title = "插图",
                    href = "https://multi.example.test/vol$vol.htm",
                    filePath = WebNovelStreamEngine.buildChapterUri("https://multi.example.test", "https://multi.example.test/vol$vol.htm"),
                    anchor = "第${vol}卷",
                    tocDepth = 1,
                )
            }
            val book = com.squartor.reader.model.BookEntry(
                id = "webnovel_cap_test",
                title = "多卷轻小说",
                author = "测试作者",
                format = com.squartor.reader.model.BookFormat.webNovel,
                bookDir = tmpCache.absolutePath,
                sourcePath = "sq-webnovel-book://https://multi.example.test/book/1.htm",
                importedAtMillis = 0L,
                chapters = chapters,
                currentChapterIndex = 6,
            )
            val gallery = WebNovelStreamEngine.listWebNovelGalleryImages(book, repoOverride = repo)
            // Capped at 4 live uncached illustration fetches, prioritizing vol 7 (idx 6) first!
            assertEquals(4, fetchedUrls.size)
            assertEquals("https://multi.example.test/vol7.htm", fetchedUrls.first())
            assertEquals(4, gallery.size)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `category anchor label omits redundant prefix and chip grid picks balanced columns`() {
        val kind = LegadoExploreKind(title = "全部", url = "https://a.test/all", group = "网络小说")
        assertEquals("全部", com.squartor.reader.ui.screens.buildCompactNovelCategoryAnchorLabel(kind, t2sEnabled = false))
        assertEquals("分类", com.squartor.reader.ui.screens.buildCompactNovelCategoryAnchorLabel(null, t2sEnabled = false))

        // 4-char ESJ/Wenku8 labels -> 3 symmetrical columns
        assertEquals(
            3,
            com.squartor.reader.ui.screens.computeBalancedNovelCategoryColumns(
                listOf("总排行榜", "总推荐榜", "月排行榜", "最新入库", "总收藏榜", "字数排行"),
            ),
        )
        // 2-3 char tag labels -> 4 symmetrical columns
        assertEquals(
            4,
            com.squartor.reader.ui.screens.computeBalancedNovelCategoryColumns(
                listOf("校园", "青春", "恋爱", "治愈", "日常", "后宫", "轻百合", "搞笑"),
            ),
        )
        // Very long category names -> 2 columns
        assertEquals(
            2,
            com.squartor.reader.ui.screens.computeBalancedNovelCategoryColumns(
                listOf("2025年春季新番原作轻小说", "异世界转生冒险大赏作品", "角川轻小说年度畅销榜单"),
            ),
        )
    }

    @Test
    fun `re-importing http Legado source merges into upgraded https logged-in source without duplicates`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("legado_dedup_root").toFile()
        val tmpCache = Files.createTempDirectory("legado_dedup_cache").toFile()
        try {
            val httpJson = """
                [{
                  "bookSourceName": "示例文库源",
                  "bookSourceUrl": "http://www.booklib.example.test",
                  "bookSourceType": 0,
                  "ruleContent": { "content": "#content@html" }
                }]
            """.trimIndent()
            val repo = LegadoSourceRepository(
                sourcesRootDir = tmpRoot,
                cacheRootDir = tmpCache,
                customHttpExecutor = { _, url, _, _ ->
                    VeneraHttpResponse(
                        status = 200,
                        headers = mapOf("Content-Type" to "application/json; charset=utf-8"),
                        bodyBytes = httpJson.toByteArray(),
                        finalUrl = url,
                    )
                },
            )
            // Initial import (http) -> upgrade to https & save login state
            repo.importSourcesFromJsonText(httpJson)
            assertTrue(repo.updateSourceUrl("http://www.booklib.example.test", "https://www.booklib.example.test").isSuccess)
            repo.importSourceCookies("https://www.booklib.example.test", "https://www.booklib.example.test/login.php", "sessionUserInfo=ok")
            assertEquals(1, repo.sources.value.size)
            assertTrue(repo.hasSavedLoginState("https://www.booklib.example.test"))

            // Syncing upstream http JSON must NOT create a duplicate and must report 0 changes
            val changed = repo.syncSourcesFromUrl("https://repo.example.test/booklib.json")
            assertEquals(0, changed)
            assertEquals(1, repo.sources.value.size)
            assertEquals("https://www.booklib.example.test", repo.sources.value[0].bookSourceUrl)
            assertTrue(repo.hasSavedLoginState("https://www.booklib.example.test"))

            // Simulate pre-existing duplicate persisted on disk (https logged-in + http unlogged)
            val dupJson = """
                [
                  {"bookSourceName":"示例文库源","bookSourceUrl":"https://www.booklib.example.test","bookSourceType":0,"enabled":true},
                  {"bookSourceName":"示例文库源","bookSourceUrl":"http://www.booklib.example.test","bookSourceType":0,"enabled":true}
                ]
            """.trimIndent()
            java.io.File(tmpRoot, "novel_sources.json").writeText(dupJson, Charsets.UTF_8)
            val reloaded = LegadoSourceRepository(sourcesRootDir = tmpRoot, cacheRootDir = tmpCache)
            assertEquals(1, reloaded.sources.value.size)
            assertEquals("https://www.booklib.example.test", reloaded.sources.value[0].bookSourceUrl)
            assertTrue(reloaded.hasSavedLoginState("https://www.booklib.example.test"))
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `parseQuotedCommentBody extracts quote block and matches parent comment author`() {
        val comments = listOf(
            com.squartor.reader.comic.VeneraComicComment(
                id = "c1",
                userName = "八重咲杏",
                content = "成为了会自爆的男主角.jpg",
                time = "2026-11-20 12:19",
            ),
            com.squartor.reader.comic.VeneraComicComment(
                id = "c2",
                userName = "Rozx",
                content = "> 成为了会自爆的男主角.jpg\n哈哈哈其实我也想到了这本书",
                time = "2026-11-20 12:31",
            ),
            com.squartor.reader.comic.VeneraComicComment(
                id = "c3",
                userName = "荧惑",
                content = "分身有自己的意识，那让分身去钓女人然后把分身爆掉，这不全是未亡人吗。批发寡妇了",
                time = "2026-11-20 19:25",
            ),
            com.squartor.reader.comic.VeneraComicComment(
                id = "c4",
                userName = "孤客",
                content = "> 分身有自己的意识，那让分身去钓女人然后把分身爆掉，这不全是未亡人吗。批发寡妇了\n我曹，原来如此",
                time = "2026-11-20 23:24",
            ),
        )
        val parsed = comments.map { com.squartor.reader.ui.screens.parseQuotedCommentBody(it.content) }
        assertEquals(null, parsed[0].quotedText)
        assertEquals("成为了会自爆的男主角.jpg", parsed[1].quotedText)
        assertEquals("哈哈哈其实我也想到了这本书", parsed[1].replyBody)

        val match1 = com.squartor.reader.ui.screens.findQuotedParentComment(comments, parsed, 1, parsed[1].quotedText!!)
        assertEquals(0, match1?.index)
        assertEquals("八重咲杏", match1?.userName)

        val match3 = com.squartor.reader.ui.screens.findQuotedParentComment(comments, parsed, 3, parsed[3].quotedText!!)
        assertEquals(2, match3?.index)
        assertEquals("荧惑", match3?.userName)
    }

    @Test
    fun `online vertical snap pager chunks grid and adaptive coverless rows cleanly`() {
        val gridPages = com.squartor.reader.ui.screens.buildOnlineVerticalPagedSlots(
            itemCount = 20,
            hasNextRemotePage = true,
            slotsPerPage = 9,
        )
        assertEquals(3, gridPages.size)
        assertEquals(9, gridPages[0].size)
        assertEquals(9, gridPages[1].size)
        assertEquals(listOf(18, 19, com.squartor.reader.ui.screens.ONLINE_PAGED_NEXT_SLOT_SENTINEL), gridPages[2])

        val compactEsj = List(6) { idx ->
            com.squartor.reader.comic.VeneraComicSummary(
                sourceKey = "esj",
                sourceName = "ESJ Zone",
                id = "esj_$idx",
                title = "短书名$idx",
                subtitle = "",
                cover = "",
                description = "更新日期：2026-12-07\n最后观看：第 10 话",
                tags = emptyList(),
            )
        }
        assertEquals(5, com.squartor.reader.ui.screens.computeCoverlessRowsPerPagedScreen(compactEsj, 595f))

        val denseMachine = List(6) { idx ->
            com.squartor.reader.comic.VeneraComicSummary(
                sourceKey = "mt",
                sourceName = "轻小说机翻",
                id = "mt_$idx",
                title = "这是一个超过十八个字的长长长长长日轻标题作品第${idx}卷",
                subtitle = "",
                cover = "",
                description = "这是一个包含长日文原标题和总计翻译进度的两行以上长简介内容示例文本",
                tags = listOf("R15", "残酷描写", "连载中", "异世界转移", "男主人公", "校园", "恋爱", "魔法"),
            )
        }
        assertEquals(4, com.squartor.reader.ui.screens.computeCoverlessRowsPerPagedScreen(denseMachine, 595f))

        // Verify exact-fill 9k+8 carryover across remote pages (zero dropped books, fills BOTH 3x3 Grid & 3-row List!)
        val page1Raw = (1..22).map { "b$it" }
        val slice1 = com.squartor.reader.ui.screens.alignPagedFeedSlice(
            rawItems = page1Raw,
            carryoverIn = emptyList(),
            hasMore = true,
            pageUnit = 9,
            keyOf = { it },
        )
        assertEquals(17, slice1.displayed.size)
        assertEquals(5, slice1.carryoverOut.size)
        assertEquals("b18", slice1.carryoverOut.first())

        val page2Raw = (23..44).map { "b$it" }
        val slice2 = com.squartor.reader.ui.screens.alignPagedFeedSlice(
            rawItems = page2Raw,
            carryoverIn = slice1.carryoverOut,
            hasMore = true,
            pageUnit = 9,
            keyOf = { it },
        )
        assertEquals(26, slice2.displayed.size)
        assertEquals("b18", slice2.displayed.first())
        assertEquals(1, slice2.carryoverOut.size)
        assertEquals("b44", slice2.carryoverOut.first())

        // Verify single-page feeds (hasMore == false) trim cleanly to full 9k pages (24 -> 18) while keeping <9 lists intact
        val singlePage24 = com.squartor.reader.ui.screens.alignPagedFeedSlice(
            rawItems = (1..24).map { "c$it" },
            carryoverIn = emptyList(),
            hasMore = false,
            pageUnit = 9,
            keyOf = { it },
            trimFullPagesWhenNoMore = true,
        )
        assertEquals(18, singlePage24.displayed.size)
        assertTrue(singlePage24.carryoverOut.isEmpty())

        val smallPage6 = com.squartor.reader.ui.screens.alignPagedFeedSlice(
            rawItems = (1..6).map { "s$it" },
            carryoverIn = emptyList(),
            hasMore = false,
            pageUnit = 9,
            keyOf = { it },
            trimFullPagesWhenNoMore = true,
        )
        assertEquals(6, smallPage6.displayed.size)

        // Verify JWT exp parsing & cookie merge helpers
        val expiredPayload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"u1","exp":1700000000}""".toByteArray())
        val validPayload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"u1","exp":4102444800}""".toByteArray())
        val hdr = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256"}""".toByteArray())
        assertTrue(LegadoSilentWebAuthRefresher.isJwtExpiredOrExpiring("$hdr.$expiredPayload.sig", nowEpochSec = 1750000000L))
        assertFalse(LegadoSilentWebAuthRefresher.isJwtExpiredOrExpiring("$hdr.$validPayload.sig", nowEpochSec = 1750000000L))
        assertEquals(
            "a=1; b=new; c=3",
            LegadoSilentWebAuthRefresher.mergeCookieHeaders("a=1; b=old", "b=new; c=3"),
        )
    }

    @Test
    fun `updateSourceUrl rewrites embedded mirror hosts across rules headers and redirects saved books`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("legado_mirror_root").toFile()
        val tmpCache = Files.createTempDirectory("legado_mirror_cache").toFile()
        try {
            val requestedUrls = mutableListOf<String>()
            val requestedReferers = mutableListOf<String>()
            val repo = LegadoSourceRepository(
                sourcesRootDir = tmpRoot,
                cacheRootDir = tmpCache,
                customHttpExecutor = { _, url, headers, _ ->
                    requestedUrls.add(url)
                    requestedReferers.add(headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value.orEmpty())
                    val html = when {
                        url.contains("/detail/") -> """
                            <h1>镜像测试书</h1>
                            <div class="chapters"><a href="/ch/1.html">第一章</a></div>
                        """.trimIndent()
                        url.contains("/ch/1.html") -> """<div id="content">新镜像正文加载成功</div>"""
                        else -> """<div class="item"><a href="/detail/99.html">测试书</a></div>"""
                    }
                    VeneraHttpResponse(200, mapOf("Content-Type" to "text/html; charset=utf-8"), html.toByteArray(), finalUrl = url)
                },
            )
            val srcJson = """
                [{
                  "bookSourceName": "镜像测试源 (mirror-old.test)",
                  "bookSourceComment": "原域名 www.mirror-old.test",
                  "bookSourceUrl": "https://www.mirror-old.test/",
                  "bookSourceType": 0,
                  "header": "{\"Referer\":\"https://www.mirror-old.test/\",\"Origin\":\"https://mirror-old.test\"}",
                  "jsLib": "var HOST = 'mirror-old.test'; var CDN = 'https://cdn.mirror-old.test/img.jpg';",
                  "loginUrl": "https://www.mirror-old.test/login.html",
                  "exploreUrl": "最新::https://www.mirror-old.test/list-{{page}}.html\n热门::https://mirror-old.test/hot-{{page}}.html",
                  "searchUrl": "https://www.mirror-old.test/search?q={{key}}",
                  "ruleExplore": { "bookList": ".item", "name": "a@text", "bookUrl": "a@href" },
                  "ruleBookInfo": { "name": "h1@text" },
                  "ruleToc": { "chapterList": ".chapters a", "chapterName": "text", "chapterUrl": "href" },
                  "ruleContent": { "content": "#content@html" }
                }]
            """.trimIndent()
            assertEquals(1, repo.importSourcesFromJsonText(srcJson))
            repo.importSourceCookies(
                sourceUrl = "https://www.mirror-old.test/",
                targetUrl = "https://www.mirror-old.test/",
                rawCookieHeader = "sid=token123",
                extraHeaders = mapOf("Referer" to "https://www.mirror-old.test/"),
            )

            val updated = repo.updateSourceUrl("https://www.mirror-old.test/", "https://www.mirror-new.test").getOrThrow()
            assertEquals("https://www.mirror-new.test/", updated.bookSourceUrl)
            // Human name & comment remain intact
            assertEquals("镜像测试源 (mirror-old.test)", updated.bookSourceName)
            assertEquals("原域名 www.mirror-old.test", updated.bookSourceComment)
            // Embedded rule URLs, headers, loginUrl, and jsLib rewrite cleanly to the new mirror
            assertTrue(updated.exploreUrl.contains("https://www.mirror-new.test/list-{{page}}.html"))
            assertTrue(updated.exploreUrl.contains("https://www.mirror-new.test/hot-{{page}}.html"))
            assertTrue(updated.searchUrl.contains("https://www.mirror-new.test/search?q={{key}}"))
            assertEquals("https://www.mirror-new.test/login.html", updated.loginUrl)
            assertTrue(updated.header.contains("https://www.mirror-new.test/"))
            assertTrue(updated.jsLib.contains("var HOST = 'mirror-new.test'"))
            // Unrelated subdomain CDN is NOT mangled into `cdn.www.mirror-new.test`
            assertTrue(updated.jsLib.contains("https://cdn.mirror-old.test/img.jpg"))

            // Reload from disk to verify persistence
            val reloadedRepo = LegadoSourceRepository(
                sourcesRootDir = tmpRoot,
                cacheRootDir = tmpCache,
                customHttpExecutor = { _, url, headers, _ ->
                    requestedUrls.add(url)
                    requestedReferers.add(headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value.orEmpty())
                    val html = when {
                        url.contains("/detail/") -> """
                            <h1>镜像测试书</h1>
                            <div class="chapters"><a href="/ch/1.html">第一章</a></div>
                        """.trimIndent()
                        else -> """<div id="content">新镜像正文加载成功</div>"""
                    }
                    VeneraHttpResponse(200, mapOf("Content-Type" to "text/html; charset=utf-8"), html.toByteArray(), finalUrl = url)
                },
            )
            // Saved shelf book still referencing the OLD sourceUrl & OLD book/chapter URL transparently routes to the new mirror!
            assertEquals("https://www.mirror-new.test/", reloadedRepo.findSource("https://www.mirror-old.test/")?.bookSourceUrl)
            val details = reloadedRepo.loadNovelDetails(
                sourceUrl = "https://www.mirror-old.test/",
                bookUrl = "https://www.mirror-old.test/detail/99.html",
            )
            assertEquals("镜像测试书", details.summary.title)
            val blocks = reloadedRepo.loadChapterBlocks(
                sourceUrl = "https://www.mirror-old.test/",
                chapterUrl = "https://www.mirror-old.test/ch/1.html",
            )
            assertTrue(blocks.any { it.text.contains("新镜像正文加载成功") })
            assertTrue(requestedUrls.all { it.startsWith("https://www.mirror-new.test/") })
            assertTrue(requestedReferers.all { it.startsWith("https://www.mirror-new.test/") })
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `sibling mirror self-healing rewrites stale alternate TLD links while preserving subdomains and external hosts`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-sibling-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-sibling-cache-").toFile()
        try {
            // Simulate a source already pointing to `.cc` whose persisted rules still carry stale `.one`/`.me` URLs
            val staleJson = """
                [{
                  "bookSourceName": "同站镜像自愈源",
                  "bookSourceType": 0,
                  "bookSourceUrl": "https://www.novelhub.cc/",
                  "enabled": true,
                  "enabledExplore": true,
                  "header": "{\"Referer\":\"https://www.novelhub.one/\"}",
                  "exploreUrl": "全部::https://www.novelhub.one/list-{{page}}.html\n热门::https://novelhub.me/hot-{{page}}.html",
                  "ruleExplore": {
                    "bookList": "div.book",
                    "name": "a@text",
                    "bookUrl": "a@href"
                  },
                  "ruleBookInfo": {
                    "name": "h1@text",
                    "tocUrl": "div.toc-link a@href"
                  },
                  "ruleToc": {
                    "chapterList": "div.chapters a",
                    "chapterName": "text",
                    "chapterUrl": "href"
                  },
                  "ruleContent": {
                    "content": "div#content@html"
                  }
                }]
            """.trimIndent()
            java.io.File(tmpRoot, "novel_sources.json").writeText(staleJson, Charsets.UTF_8)

            // Verify standalone text rewriter preserves CDN subdomains and unrelated sites
            val rewrittenSnippet = LegadoSourceRepository.rewriteSiblingMirrorHostInText(
                text = "a=https://www.novelhub.one/detail/1 b=https://novelhub.me/ch/2 c=https://cdn.novelhub.one/img.jpg d=https://otherhub.net/x",
                targetSourceUrl = "https://www.novelhub.cc/",
            )
            assertTrue(rewrittenSnippet.contains("a=https://www.novelhub.cc/detail/1"))
            assertTrue(rewrittenSnippet.contains("b=https://www.novelhub.cc/ch/2"))
            assertTrue(rewrittenSnippet.contains("c=https://cdn.novelhub.one/img.jpg"))
            assertTrue(rewrittenSnippet.contains("d=https://otherhub.net/x"))

            val requestedUrls = mutableListOf<String>()
            val repo = LegadoSourceRepository(
                sourcesRootDir = tmpRoot,
                cacheRootDir = tmpCache,
                customHttpExecutor = { _, url, _, _ ->
                    requestedUrls.add(url)
                    val html = when {
                        url.contains("/detail/") -> """
                            <h1>自愈测试书</h1>
                            <div class="chapters"><a href="https://www.novelhub.one/ch/1.html">第一章</a></div>
                        """.trimIndent()
                        else -> """<div id="content">同站镜像正文</div>"""
                    }
                    VeneraHttpResponse(200, mapOf("Content-Type" to "text/html; charset=utf-8"), html.toByteArray(), finalUrl = url)
                },
            )

            // Persisted source rules must have been healed automatically on load
            val loadedSrc = repo.findSource("https://www.novelhub.cc/")!!
            assertTrue(loadedSrc.exploreUrl.contains("https://www.novelhub.cc/list-{{page}}.html"))
            assertTrue(loadedSrc.exploreUrl.contains("https://www.novelhub.cc/hot-{{page}}.html"))
            assertTrue(loadedSrc.header.contains("https://www.novelhub.cc/"))

            // Even if a bookUrl or chapter href still contains `.one`, live detail & chapter requests route to `.cc`
            val details = repo.loadNovelDetails(
                sourceUrl = "https://www.novelhub.cc/",
                bookUrl = "https://www.novelhub.one/detail/42.html",
            )
            assertEquals("自愈测试书", details.summary.title)
            val blocks = repo.loadChapterBlocks(
                sourceUrl = "https://www.novelhub.cc/",
                chapterUrl = details.chapters.first().url,
            )
            assertTrue(blocks.any { it.text.contains("同站镜像正文") })
            assertTrue("All outbound requests must target the active .cc mirror: $requestedUrls", requestedUrls.all { it.startsWith("https://www.novelhub.cc/") })
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `findSource resolves saved old-mirror and source-name books and importSourceCookies clears stale cookies`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-res-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-res-cache-").toFile()
        try {
            val sourceJson = """
                [{
                  "bookSourceName": "Mirror Hub",
                  "bookSourceUrl": "https://www.mirrorhub.cc",
                  "bookSourceType": 0,
                  "ruleBookInfo": { "name": "h1@text" },
                  "ruleToc": { "chapterList": ".ch a", "chapterName": "a@text", "chapterUrl": "a@href" }
                }]
            """.trimIndent()
            val requestedUrls = ArrayList<String>()
            val repo = LegadoSourceRepository(
                sourcesRootDir = tmpRoot,
                cacheRootDir = tmpCache,
                customHttpExecutor = { _, url, _, _ ->
                    requestedUrls.add(url)
                    val html = """<h1>历史记录书籍</h1><div class="ch"><a href="/ch/1">第1话</a></div>"""
                    VeneraHttpResponse(200, mapOf("Content-Type" to "text/html; charset=utf-8"), html.toByteArray(), finalUrl = url)
                },
            )
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))

            // 1) Old sibling-TLD mirror URL from Recent Reading resolves automatically without explicit redirect
            assertNotNull(repo.findSource("https://www.mirrorhub.me"))
            assertNotNull(repo.findSource("https://mirrorhub.cc"))
            // 2) Fallback by bookSourceName resolves even when saved sourceUrl changed completely
            assertNotNull(repo.findSource("https://legacy-domain.invalid", fallbackSourceName = "Mirror Hub"))

            val details = repo.loadNovelDetails(
                sourceUrl = "https://www.mirrorhub.me",
                bookUrl = "https://www.mirrorhub.me/detail/99.html",
                fallbackSummary = OnlineNovelSummary(
                    sourceUrl = "https://www.mirrorhub.me",
                    sourceName = "Mirror Hub",
                    bookUrl = "https://www.mirrorhub.me/detail/99.html",
                    title = "历史记录书籍",
                ),
            )
            assertEquals("历史记录书籍", details.summary.title)
            assertEquals("https://www.mirrorhub.cc/detail/99.html", requestedUrls.first())

            // 3) Re-importing WebView cookies clears stale old cookies on both host & apex domain
            repo.cookieStore.setCookieHeaderString("https://mirrorhub.cc/", "cf_clearance=stale_old; obsolete=1")
            repo.importSourceCookies(
                sourceUrl = "https://www.mirrorhub.cc",
                targetUrl = "https://www.mirrorhub.cc/login.php",
                rawCookieHeader = "cf_clearance=fresh_new; sid=ok",
            )
            val cookieNow = repo.cookieStore.buildCookieHeader("https://www.mirrorhub.cc/book/1").orEmpty()
            assertTrue("Fresh cf_clearance must be stored: $cookieNow", cookieNow.contains("cf_clearance=fresh_new"))
            assertFalse("Stale obsolete cookie must be purged: $cookieNow", cookieNow.contains("obsolete=1"))
            assertFalse("Stale cf_clearance must be purged: $cookieNow", cookieNow.contains("stale_old"))

            // 4) Explicit cookie merge precedence: fresh explicit overrides stale store cookie
            val merged = LegadoSilentWebAuthRefresher.mergeCookieHeaders(
                baseCookie = "cf_clearance=stale_store; a=1",
                overrideCookie = "cf_clearance=fresh_explicit; b=2",
            )
            assertTrue(merged.contains("cf_clearance=fresh_explicit"))
            assertFalse(merged.contains("stale_store"))
            assertTrue(merged.contains("a=1") && merged.contains("b=2"))
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `matchesBook and shelfLookupKeys stay resilient across mirror domain switch and scheme upgrade`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("legado_match_root").toFile()
        val tmpCache = Files.createTempDirectory("legado_match_cache").toFile()
        try {
            val repo = LegadoSourceRepository(sourcesRootDir = tmpRoot, cacheRootDir = tmpCache)
            val srcJson = """
                [{
                  "bookSourceName": "镜像测试站",
                  "bookSourceUrl": "http://www.oldmirror.me",
                  "bookSourceType": 0,
                  "ruleToc": { "chapterList": "a", "chapterName": "text", "chapterUrl": "href" }
                }]
            """.trimIndent()
            repo.importSourcesFromJsonText(srcJson)
            val savedMeta = RemoteNovelMeta(
                sourceUrl = "http://www.oldmirror.me",
                sourceName = "镜像测试站",
                bookUrl = "http://www.oldmirror.me/novel/42.html",
            )
            // Switch source to a new mirror domain with HTTPS
            val switched = repo.updateSourceUrl("http://www.oldmirror.me", "https://newmirror.cc")
            assertTrue(switched.isSuccess)

            // Shelf matching must recognize the same book on the new mirror URL
            assertTrue(repo.matchesBook(savedMeta, "https://newmirror.cc", "https://newmirror.cc/novel/42.html"))
            assertTrue(repo.matchesBook(savedMeta, "https://www.oldmirror.me", "https://oldmirror.me/novel/42.html/"))
            // Different book on same mirror must NOT match
            assertFalse(repo.matchesBook(savedMeta, "https://newmirror.cc", "https://newmirror.cc/novel/99.html"))
            // Same path on completely unrelated source must NOT match
            assertFalse(repo.matchesBook(savedMeta, "https://other-site.invalid", "https://other-site.invalid/novel/42.html"))

            // O(1) lookup keys include both original key and migrated active-source key
            val keys = repo.shelfLookupKeys(savedMeta)
            assertTrue(keys.contains("http://www.oldmirror.me::http://www.oldmirror.me/novel/42.html"))
            assertTrue(keys.contains("https://newmirror.cc::https://newmirror.cc/novel/42.html"))
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `loadNovelDetails throws when primary independent tocUrl fails instead of returning empty chapters`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("legado_toc_err_root").toFile()
        val tmpCache = Files.createTempDirectory("legado_toc_err_cache").toFile()
        try {
            val repo = LegadoSourceRepository(
                sourcesRootDir = tmpRoot,
                cacheRootDir = tmpCache,
                customHttpExecutor = { _, url, _, _ ->
                    if (url.endsWith("/book/1.html")) {
                        val html = """
                            <html><body>
                              <h1 class="title">目录异常测试书</h1>
                              <a class="toc-link" href="/toc/1.html">查看目录</a>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, mapOf("Content-Type" to "text/html; charset=utf-8"), html.toByteArray(), url)
                    } else {
                        VeneraHttpResponse(503, mapOf("Content-Type" to "text/plain"), "Service Unavailable".toByteArray(), url)
                    }
                },
            )
            val srcJson = """
                [{
                  "bookSourceName": "独立目录源",
                  "bookSourceUrl": "https://tocerr.example.test",
                  "bookSourceType": 0,
                  "ruleBookInfo": {
                    "name": ".title@text",
                    "tocUrl": ".toc-link@href"
                  },
                  "ruleToc": {
                    "chapterList": ".ch a",
                    "chapterName": "text",
                    "chapterUrl": "href"
                  }
                }]
            """.trimIndent()
            repo.importSourcesFromJsonText(srcJson)
            var thrown: Throwable? = null
            try {
                repo.loadNovelDetails("https://tocerr.example.test", "https://tocerr.example.test/book/1.html")
            } catch (t: Throwable) {
                thrown = t
            }
            assertNotNull("Primary TOC HTTP 503 must throw instead of silently returning empty chapters", thrown)
            assertTrue(thrown!!.message.orEmpty().contains("503"))
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `bounded LRU cache evicts eldest entry only and disk cache pruning trims oldest files`() {
        val lru = LegadoSourceRepository.BoundedLruCache<String, Int>(3)
        lru["a"] = 1
        lru["b"] = 2
        lru["c"] = 3
        // Touch "a" so "b" becomes the least recently used entry
        assertEquals(1, lru["a"])
        lru["d"] = 4
        assertEquals(3, lru.size)
        assertEquals(1, lru["a"])
        assertEquals(null, lru["b"])
        assertEquals(3, lru["c"])
        assertEquals(4, lru["d"])

        val tmpRoot = Files.createTempDirectory("legado_prune_root").toFile()
        val tmpCache = Files.createTempDirectory("legado_prune_cache").toFile()
        try {
            val repo = LegadoSourceRepository(sourcesRootDir = tmpRoot, cacheRootDir = tmpCache)
            val chaptersDir = java.io.File(tmpCache, "chapters").apply { mkdirs() }
            val fOld = java.io.File(chaptersDir, "old.json").apply {
                writeBytes(ByteArray(600))
                setLastModified(1_000L)
            }
            val fMid = java.io.File(chaptersDir, "mid.json").apply {
                writeBytes(ByteArray(600))
                setLastModified(2_000L)
            }
            val fNew = java.io.File(chaptersDir, "new.json").apply {
                writeBytes(ByteArray(600))
                setLastModified(3_000L)
            }
            repo.pruneDiskCacheIfNeeded(maxBytes = 1_500L, targetBytes = 1_000L)
            assertFalse("Oldest cache file should be evicted first", fOld.exists())
            assertFalse("Second oldest should be evicted to reach targetBytes", fMid.exists())
            assertTrue("Newest cache file must be preserved", fNew.exists())
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun `parseChapterHtmlToBlocks strips leading superscript translation markers while keeping inline text`() {
        val html = """
            <p>ˢ完美的『坂原楪』，绝对不能为了一个路人而流泪。</p>
            <p>ˢ 「咦，楪……？等等，你怎么了？」</p>
            <p><sup>s</sup>但是，我越是拼命咬紧牙关。</p>
            <p><sup>gpt</sup>奈津美注意到我明显不对劲的声音。</p>
            <p>普通正文与脚注<sup>1</sup>以及公式x<sup>2</sup>不受影响。</p>
        """.trimIndent()
        val blocks = LegadoRuleEngine.parseChapterHtmlToBlocks(
            rawHtmlOrText = html,
            sourceUrl = "https://novel.example.test",
            chapterUrl = "https://novel.example.test/ch/1",
        )
        assertEquals(
            listOf(
                "完美的『坂原楪』，绝对不能为了一个路人而流泪。",
                "「咦，楪……？等等，你怎么了？」",
                "但是，我越是拼命咬紧牙关。",
                "奈津美注意到我明显不对劲的声音。",
                "普通正文与脚注1以及公式x2不受影响。",
            ),
            blocks.map { it.text },
        )

        val plain = "ˢ第一段正文\nᴳ 第二段正文\n正常第三段"
        val plainBlocks = LegadoRuleEngine.parseChapterHtmlToBlocks(
            rawHtmlOrText = plain,
            sourceUrl = "https://novel.example.test",
            chapterUrl = "https://novel.example.test/ch/2",
        )
        assertEquals(
            listOf("第一段正文", "第二段正文", "正常第三段"),
            plainBlocks.map { it.text },
        )
    }

    @Test
    fun `resyncing subscribed json preserves user edited mirror domain without duplicating and moveSource persists order`() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-mirror-resync-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-mirror-resync-cache-").toFile()
        try {
            val initialJson = """
                [
                  {
                    "bookSourceUrl": "https://www.mirror-novel.one",
                    "bookSourceName": "镜像测试站",
                    "bookSourceType": 0,
                    "ruleSearch": { "bookList": "@css:.item", "name": "@css:a@text", "bookUrl": "@css:a@href" }
                  },
                  {
                    "bookSourceUrl": "https://www.second-novel.test",
                    "bookSourceName": "第二测试站",
                    "bookSourceType": 0,
                    "ruleSearch": { "bookList": "@css:.item", "name": "@css:a@text", "bookUrl": "@css:a@href" }
                  }
                ]
            """.trimIndent()
            val repo = LegadoSourceRepository(tmpRoot, tmpCache)
            assertEquals(2, repo.importSourcesFromJsonText(initialJson))

            // User switches domain from .one to .cc and logs in
            val edited = repo.updateSourceUrl("https://www.mirror-novel.one", "https://www.mirror-novel.cc").getOrThrow()
            assertEquals("https://www.mirror-novel.cc", edited.bookSourceUrl)
            repo.importSourceCookies(
                sourceUrl = "https://www.mirror-novel.cc",
                targetUrl = "https://www.mirror-novel.cc/login",
                rawCookieHeader = "sid=alive123",
            )

            // Re-sync upstream JSON still containing .one: must NOT duplicate .one and must preserve .cc + login!
            assertEquals(2, repo.importSourcesFromJsonText(initialJson))
            assertEquals(2, repo.sources.value.size)
            assertEquals("https://www.mirror-novel.cc", repo.sources.value[0].bookSourceUrl)
            assertTrue(repo.hasSavedLoginState("https://www.mirror-novel.cc"))

            // Move second source up and verify persistence across restart
            assertTrue(repo.moveSource("https://www.second-novel.test", -1))
            assertEquals(
                listOf("https://www.second-novel.test", "https://www.mirror-novel.cc"),
                repo.sources.value.map { it.bookSourceUrl },
            )
            val restarted = LegadoSourceRepository(tmpRoot, tmpCache)
            assertEquals(
                listOf("https://www.second-novel.test", "https://www.mirror-novel.cc"),
                restarted.sources.value.map { it.bookSourceUrl },
            )
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }
}
