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

class LegadoNovelEngineTest {

    @Test
    fun freshRepositoryHasZeroBuiltinsAndParsesBothExploreFormats() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-empty-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-empty-cache-").toFile()
        try {
            val repo = LegadoSourceRepository(tmpRoot, tmpCache)
            assertTrue("Must ship with zero built-in novel sources", repo.sources.value.isEmpty())
            assertTrue("Must ship with zero default repo URLs", repo.repoUrls.value.isEmpty())

            val lineKinds = LegadoBookSource.parseExploreKinds("热门榜::/top/{{page}}.html\n最新更新::/new/{{page}}.html")
            assertEquals(2, lineKinds.size)
            assertEquals("热门榜", lineKinds[0].title)
            assertEquals("/top/{{page}}.html", lineKinds[0].url)

            val jsonKinds = LegadoBookSource.parseExploreKinds(
                """[{"title":"轻小说周榜","url":"/rank/week/{{page}}.html"},{"title":"完结精品","url":"/finish/{{page}}.html"}]""",
            )
            assertEquals(2, jsonKinds.size)
            assertEquals("轻小说周榜", jsonKinds[0].title)
            assertEquals("/finish/{{page}}.html", jsonKinds[1].url)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun fullLightNovelPipeline_supportsHtmlExploreSearchVolumesMultiPageContentIllustrationsAndCache() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-e2e-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-e2e-cache-").toFile()
        try {
            val chapterFetchCount = AtomicInteger(0)
            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { method, url, _, body ->
                when {
                    url.endsWith("/sources.json") -> {
                        val sourceJson = """
                            [
                              {
                                "bookSourceUrl": "https://ln.example.test",
                                "bookSourceName": "测试轻小说文库",
                                "bookSourceGroup": "轻小说",
                                "bookSourceType": 0,
                                "exploreUrl": "热门轻小说::/top/{{page}}.html",
                                "searchUrl": "/search.php,{\"method\":\"POST\",\"body\":\"q={{key}}&p={{page}}\",\"charset\":\"GBK\"}",
                                "ruleExplore": {
                                  "bookList": "@css:div.book-card",
                                  "name": "@css:h3 a@text",
                                  "author": "@css:.author@text##作者：",
                                  "bookUrl": "@css:h3 a@href",
                                  "coverUrl": "@css:img@data-src||@css:img@src",
                                  "intro": "@css:.intro@text"
                                },
                                "ruleSearch": {
                                  "bookList": "class.search-row",
                                  "name": "tag.a.0@text",
                                  "author": "class.writer.0@text",
                                  "bookUrl": "tag.a.0@href",
                                  "coverUrl": "tag.img.0@src"
                                },
                                "ruleBookInfo": {
                                  "name": "@css:h1.title@text",
                                  "author": "@css:.meta-author@text##作者：",
                                  "intro": "@css:.synopsis@text",
                                  "kind": "@css:.tags span@text",
                                  "coverUrl": "@css:.hero-cover img@src",
                                  "tocUrl": "@css:a.toc-link@href"
                                },
                                "ruleToc": {
                                  "chapterList": "@css:#toc li",
                                  "chapterName": "@css:a@text||@css:span.vol@text",
                                  "chapterUrl": "@css:a@href",
                                  "isVolume": "@css:span.vol@text"
                                },
                                "ruleContent": {
                                  "content": "@css:#chapter-body@html",
                                  "nextContentUrl": "@css:a.next-subpage@href",
                                  "replaceRegex": "##【广告勿删】##"
                                }
                              },
                              {
                                "bookSourceUrl": "https://audio.example.test",
                                "bookSourceName": "Ignored Audio Source",
                                "bookSourceType": 1
                              }
                            ]
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), sourceJson.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://ln.example.test/top/1.html" -> {
                        val html = """
                            <html><body>
                              <div class="book-card">
                                <img data-src="/covers/majo.jpg" />
                                <h3><a href="/book/101.html">魔女之旅</a></h3>
                                <span class="author">作者：白石定规</span>
                                <p class="intro">旅人伊蕾娜的奇妙游记。</p>
                              </div>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://ln.example.test/search.php" && method == "POST" -> {
                        val bodyStr = body?.toString(Charset.forName("GB18030")).orEmpty()
                        assertTrue("POST body must include page=1", bodyStr.contains("p=1"))
                        val gbkHtml = """
                            <html><head><meta charset="gbk"></head><body>
                              <div class="search-row">
                                <img src="/covers/majo.jpg" />
                                <a href="/book/101.html">魔女之旅</a>
                                <span class="writer">白石定规</span>
                              </div>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), gbkHtml.toByteArray(Charset.forName("GB18030")))
                    }
                    url == "https://ln.example.test/book/101.html" -> {
                        val html = """
                            <html><body>
                              <div class="hero-cover"><img src="/covers/majo-hd.jpg" /></div>
                              <h1 class="title">魔女之旅</h1>
                              <div class="meta-author">作者：白石定规</div>
                              <div class="tags"><span>奇幻</span><span>旅行</span></div>
                              <div class="synopsis">在世界的某处，有一位旅行的魔女。</div>
                              <a class="toc-link" href="/book/101/toc.html">目录</a>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://ln.example.test/book/101/toc.html" -> {
                        val html = """
                            <html><body>
                              <ul id="toc">
                                <li><span class="vol">第一卷</span></li>
                                <li><a href="/book/101/ch1.html">第一章 旅人伊蕾娜</a></li>
                                <li><a href="/book/101/ch2.html">第二章 魔法师之国</a></li>
                                <li><span class="vol">第二卷</span></li>
                                <li><a href="/book/101/ch3.html">第一章 踏上旅途</a></li>
                              </ul>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://ln.example.test/book/101/ch1.html" -> {
                        chapterFetchCount.incrementAndGet()
                        val html = """
                            <html><body>
                              <div id="chapter-body">
                                <p>灰发少女骑着扫帚飞越草原。【广告勿删】</p>
                                <img data-src="/illust/ch1_01.jpg" alt="彩页插图1" />
                              </div>
                              <a class="next-subpage" href="/book/101/ch1_2.html">下一页</a>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://ln.example.test/book/101/ch1_2.html" -> {
                        val html = """
                            <html><body>
                              <div id="chapter-body">
                                <p>夕阳映照着远方的尖塔。</p>
                              </div>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                    else -> VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            val imported = repo.importSourcesFromUrl("https://repo.example.test/sources.json")
            assertEquals("Only bookSourceType=0 text sources should be imported", 1, imported)
            assertEquals(1, repo.sources.value.size)
            assertTrue(repo.repoUrls.value.contains("https://repo.example.test/sources.json"))

            val src = repo.sources.value[0]
            val explore = repo.loadExplore(src.bookSourceUrl, src.exploreKinds[0], page = 1)
            assertEquals(null, explore.error)
            assertEquals(1, explore.novels.size)
            assertEquals("魔女之旅", explore.novels[0].title)
            assertEquals("白石定规", explore.novels[0].author)
            assertEquals("https://ln.example.test/covers/majo.jpg", explore.novels[0].coverUrl)

            val search = repo.searchSource(src.bookSourceUrl, "魔女", page = 1)
            assertEquals(null, search.error)
            assertEquals(1, search.novels.size)
            assertEquals("魔女之旅", search.novels[0].title)

            val details = repo.loadNovelDetails(src.bookSourceUrl, explore.novels[0].bookUrl, explore.novels[0])
            assertEquals("https://ln.example.test/covers/majo-hd.jpg", details.coverUrl)
            assertEquals(5, details.chapters.size)
            assertTrue(details.chapters[0].isVolume)
            assertEquals("第一卷", details.chapters[0].title)
            assertFalse(details.chapters[1].isVolume)
            assertEquals("第一卷", details.chapters[1].volumeTitle)
            assertEquals("第二卷", details.chapters[4].volumeTitle)

            // Multi-page chapter stitching + ad regex removal + inline illustration extraction
            val blocks = repo.loadChapterBlocks(src.bookSourceUrl, details.chapters[1].url)
            assertEquals(3, blocks.size)
            assertEquals("paragraph", blocks[0].kind)
            assertEquals("灰发少女骑着扫帚飞越草原。", blocks[0].text)
            assertEquals("image", blocks[1].kind)
            assertEquals("彩页插图1", blocks[1].text)
            val parsedIllust = WebNovelStreamEngine.parseIllustrationUri(blocks[1].imageSrc.orEmpty())
            assertNotNull(parsedIllust)
            assertEquals("https://ln.example.test/illust/ch1_01.jpg", parsedIllust!!.second)
            assertEquals("paragraph", blocks[2].kind)
            assertEquals("夕阳映照着远方的尖塔。", blocks[2].text)

            // Second read must hit cache without a second HTTP request
            val cachedBlocks = repo.loadChapterBlocks(src.bookSourceUrl, details.chapters[1].url)
            assertEquals(3, cachedBlocks.size)
            assertEquals(1, chapterFetchCount.get())
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun jsonPathAndQuickJsPostProcessAndBookEntryRoundTripWorkCleanly() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-json-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-json-cache-").toFile()
        try {
            val apiSource = """
                {
                  "bookSourceUrl": "https://api.ln.test",
                  "bookSourceName": "JSON API 轻小说源",
                  "bookSourceType": 0,
                  "searchUrl": "/api/search?q={{key}}&p={{page}}",
                  "ruleSearch": {
                    "bookList": "$.data.items[*]",
                    "name": "$.title@js:return result.trim() + ' [轻]';",
                    "author": "$.author",
                    "bookUrl": "https://api.ln.test/book/{{$.id}}",
                    "coverUrl": "$.cover"
                  }
                }
            """.trimIndent()
            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, _, _, _ ->
                val json = """{"data":{"items":[{"id":"77","title":"  狼与香辛料  ","author":"支仓冻砂","cover":"https://img.test/77.jpg"}]}}"""
                VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
            }
            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(apiSource))

            val res = repo.searchSource("https://api.ln.test", "狼", 1)
            assertEquals(null, res.error)
            assertEquals(1, res.novels.size)
            assertEquals("狼与香辛料 [轻]", res.novels[0].title)
            assertEquals("https://api.ln.test/book/77", res.novels[0].bookUrl)

            // Verify BookFormat.webNovel + RemoteNovelMeta JSON round-trip
            val meta = RemoteNovelMeta(
                sourceUrl = "https://api.ln.test",
                sourceName = "JSON API 轻小说源",
                bookUrl = "https://api.ln.test/book/77",
                tocUrl = "https://api.ln.test/book/77/toc",
                coverUrl = "https://img.test/77.jpg",
                tags = listOf("奇幻", "经济"),
            )
            val book = BookEntry(
                id = "webnovel_test_77",
                title = "狼与香辛料",
                author = "支仓冻砂",
                format = BookFormat.webNovel,
                bookDir = "",
                sourcePath = "sq-webnovel-book://77",
                importedAtMillis = 1234L,
                chapters = listOf(ReaderChapter(title = "第一话", href = "https://api.ln.test/c/1", filePath = "sq-webnovel://test")),
                remoteNovelMeta = meta,
            )
            val decoded = BookEntry.fromJson(book.toJson())
            assertEquals(BookFormat.webNovel, decoded.format)
            assertEquals("在线轻小说", decoded.formatLabel)
            assertEquals(meta, decoded.remoteNovelMeta)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun realWorldLegado3xConstructs_jsLibDynamicExploreJsoupT2sExtractRegexXPathAndInitWork() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-3x-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-3x-cache-").toFile()
        try {
            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, _, _ ->
                when {
                    url == "https://real3x.test/filters" -> {
                        val html = """
                            <html><body>
                              <ul id="filters">
                                <li class="sort-li">
                                  <h3>人氣排行</h3>
                                  <a data-filter-type="order" data-filter-value="hot">熱門輕小說</a>
                                </li>
                              </ul>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://real3x.test/api/novel?page=0&level=1" -> {
                        val json = """
                            {
                              "items": [
                                {
                                  "providerId": "syosetu",
                                  "novelId": "n1234",
                                  "titleZh": "無職轉生",
                                  "titleJp": "無職転生",
                                  "cover": "https://img.real3x.test/n1234.jpg",
                                  "attentions": ["R15"],
                                  "type": "连载中",
                                  "keywords": ["异世界", "转生"]
                                }
                              ]
                            }
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://real3x.test/api/novel/syosetu/n1234" -> {
                        val json = """
                            {
                              "titleZh": "無職轉生",
                              "authors": [{"name": "理不盡な孫の手"}],
                              "cover": "https://img.real3x.test/n1234-hd.jpg",
                              "visited": 998,
                              "toc": [
                                {"titleZh": "第一卷 幼年期"},
                                {"titleZh": "第一話 轉生異世界", "chapterId": "c1"}
                              ]
                            }
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://real3x.test/api/novel/syosetu/n1234/chapter/c1" -> {
                        val html = """
                            <html><body>
                              <div id="acontent">
                                <p>這是繁體中文測試段落。</p>
                                <img src="https://img.real3x.test/p1.jpg,{\"headers\":{\"Referer\":\"https://real3x.test\"}}" />
                              </div>
                              <script>var url_next='/api/novel/syosetu/n1234/chapter/c1_2';</script>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                    url == "https://real3x.test/api/novel/syosetu/n1234/chapter/c1_2" -> {
                        val html = """
                            <html><body>
                              <div id="acontent"><p>第二頁正文。</p></div>
                              <script>var url_next='/api/novel/syosetu/n1234/chapter/c2.html';</script>
                            </body></html>
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                    else -> VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }

            val sourceJson = """
                {
                  "bookSourceUrl": "https://real3x.test",
                  "bookSourceName": "Real 3.x Test",
                  "bookSourceType": 0,
                  "jsLib": "function fetchWithLib(u) { const { java } = this; return java.ajax(u); }",
                  "exploreUrl": "@js:\nresult = [{title: '>> 分类 <<', url: null}];\nvar doc = org.jsoup.Jsoup.parse(java.t2s(fetchWithLib(source.bookSourceUrl + '/filters')));\ndoc.select('ul#filters li.sort-li a').forEach(a => {\n  result.push({ title: a.text(), url: '/api/novel?page={{page-1}}&level={{source.getLoginHeader() ? 0 : 1}}' });\n});\n// Simulate trailing WebView failure after valid entries are populated\nvar broken = null; broken.select('x');\nJSON.stringify(result)",
                  "ruleSearch": {
                    "bookList": "$.items",
                    "name": "$.titleZh||$.titleJp\n@js:\njava.t2s(result)",
                    "bookUrl": "@js:\n`/api/novel/{{${'$'}.providerId}}/{{${'$'}.novelId}}`",
                    "coverUrl": "$.cover",
                    "kind": "$.attentions&&$.type&&$.keywords\n@js:Array.from(new Set(result))"
                  },
                  "ruleBookInfo": {
                    "init": "@js:\nresult = JSON.parse(result);\nresult.visited += ' 浏览';\nJSON.stringify(result)",
                    "name": "$.titleZh\n@js:java.t2s(result)",
                    "author": "$.authors.*.name||$.authors",
                    "coverUrl": "$.cover",
                    "lastChapter": "{{${'$'}.toc[-1].titleZh||${'$'}.toc[-1].titleJp}}"
                  },
                  "ruleToc": {
                    "chapterList": "$.toc",
                    "chapterName": "$.titleZh\n@js:java.t2s(result)",
                    "chapterUrl": "@js:\nresult.chapterId ? `{{baseUrl}}/chapter/${'$'}{result.chapterId}` : ''",
                    "isVolume": "@js:\n!result.chapterId"
                  },
                  "ruleContent": {
                    "content": "id.acontent@html\n@js:\njava.t2s(result)",
                    "nextContentUrl": "##url_next='([^']*)'##${'$'}1###\n@js:\n/\\.html$/.test(result) ? '' : result"
                  }
                }
            """.trimIndent()

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))
            val src = repo.sources.value[0]
            assertTrue(src.hasDynamicExplore)
            assertTrue(src.hasExplore)

            val kinds = repo.resolveExploreKinds(src.bookSourceUrl)
            assertEquals(1, kinds.size)
            assertEquals("热门轻小说", kinds[0].title)

            val explore = repo.loadExplore(src.bookSourceUrl, kinds[0], page = 1)
            assertEquals(null, explore.error)
            assertEquals(1, explore.novels.size)
            assertTrue(explore.hasMore)
            assertEquals("无职转生", explore.novels[0].title)
            assertEquals("https://real3x.test/api/novel/syosetu/n1234", explore.novels[0].bookUrl)
            assertTrue(explore.novels[0].tags.contains("异世界"))

            val details = repo.loadNovelDetails(src.bookSourceUrl, explore.novels[0].bookUrl, explore.novels[0])
            assertEquals("无职转生", details.summary.title)
            assertEquals("第一話 轉生異世界", details.lastChapter)
            assertEquals(2, details.chapters.size)
            assertTrue(details.chapters[0].isVolume)
            assertFalse(details.chapters[1].isVolume)
            assertEquals("第一卷 幼年期", details.chapters[1].volumeTitle)
            assertEquals("第一话 转生异世界", details.chapters[1].title)

            val blocks = repo.loadChapterBlocks(src.bookSourceUrl, details.chapters[1].url)
            assertEquals(3, blocks.size)
            assertEquals("这是繁体中文测试段落。", blocks[0].text)
            assertEquals("image", blocks[1].kind)
            assertEquals("https://img.real3x.test/p1.jpg", WebNovelStreamEngine.parseIllustrationUri(blocks[1].imageSrc.orEmpty())?.second)
            assertEquals("第二页正文。", blocks[2].text)

            // Verify XPath, multi-class, and relative-child selectors
            val htmlSnippet = """
                <div id="content">
                  <table><tr><td>
                    <div class="list-unstyled mb-2 book-detail">
                      <div></div>
                      <div><b><a href="/book/9.htm" title="刀剑神域">SAO</a></b><p>作者:川原砾/分类:科幻</p></div>
                    </div>
                  </td></tr></table>
                </div>
            """.trimIndent()
            val items = LegadoRuleEngine.evalList(htmlSnippet, "//div[@id='content']//td/div", "https://wenku.test")
            assertEquals(1, items.size)
            assertEquals("刀剑神域", LegadoRuleEngine.evalString(items[0], "//div[2]/b/a/@title", "https://wenku.test"))
            assertEquals("https://wenku.test/book/9.htm", LegadoRuleEngine.evalString(items[0], "//div[2]/b/a/@href", "https://wenku.test", isUrl = true))
            assertEquals("SAO", LegadoRuleEngine.evalString(htmlSnippet, "class.list-unstyled mb-2 book-detail@tag.a.0@text", "https://wenku.test"))
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun universalMetadataNormalizer_extractsEmbeddedTagsFormatsWordCountAndAvoidsExploreCacheCollision() = runBlocking {
        // 1) Embedded emoji tag line in intro + stats/date mixed in kind + raw numeric wordCount
        val esjLike = LegadoSourceRepository.normalizeLegadoMetadata(
            rawIntro = "<p>🏷️R18g🏷️血腥🏷️悬疑🏷️女性主角🏷️怪物</p><br><p>深夜雨巷里的离奇悬案正在悄然展开。</p>",
            rawTags = listOf("关注：635", "喜欢：5", "2026-12-06"),
            rawWordCount = "16722",
            maxTags = 16,
        )
        assertEquals("1.7万字", esjLike.wordCount)
        assertEquals("2026-12-06", esjLike.updateDate)
        assertEquals("深夜雨巷里的离奇悬案正在悄然展开。", esjLike.intro)
        assertEquals(
            listOf("R18g", "血腥", "悬疑", "女性主角", "怪物"),
            esjLike.tags,
        )

        // 2) Hashtag / labeled tag lines + large wordCount + unit normalization (stat counters excluded from tags)
        val hashtagLike = LegadoSourceRepository.normalizeLegadoMetadata(
            rawIntro = "#异世界 #慢热 #冒险\n标签：后宫 / 轻喜剧\n被裁员后继承了奶奶的破旧公寓。",
            rawTags = listOf("连载中 / 1598 PT / 484 浏览 / 奇幻 / 现代迷宫"),
            rawWordCount = "469718",
            maxTags = 16,
        )
        assertEquals("47万字", hashtagLike.wordCount)
        assertEquals("被裁员后继承了奶奶的破旧公寓。", hashtagLike.intro)
        assertFalse("Pure PT stat badge must not appear in clickable tags", "1598 PT" in hashtagLike.tags)
        assertFalse("Pure view-count stat badge must not appear in clickable tags", "484 浏览" in hashtagLike.tags)
        assertTrue(hashtagLike.tags.containsAll(listOf("连载中", "奇幻", "现代迷宫", "异世界", "慢热", "冒险", "后宫", "轻喜剧")))
        assertEquals("3500 字", LegadoSourceRepository.formatNormalizedWordCount("3500"))
        assertEquals("12.5万字", LegadoSourceRepository.formatNormalizedWordCount("12.5萬"))

        // 2.5) Generic HTML comment avatar enrichment matches author avatar imgs & skips book cover / emojis
        val sampleHtml = """
            <html><body>
              <img class="book-cover" src="https://img.example.test/cover.jpg" alt="Cover" />
              <div class="comments-section">
                <div class="comment-item">
                  <img class="user-avatar" data-src="/avatars/alice.jpg" />
                  <span class="comment-author">Alice</span>
                  <p>Great chapter! <img src="/emoji/smile.png" /></p>
                </div>
                <div class="comment-item">
                  <span class="comment-author">Bob</span>
                  <p>No custom avatar here.</p>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        val rawComments = listOf(
            com.squartor.reader.comic.VeneraComicComment(id = "c1", userName = "Alice", content = "Great chapter!"),
            com.squartor.reader.comic.VeneraComicComment(id = "c2", userName = "Bob", content = "No custom avatar here."),
        )
        val enriched = LegadoMetadataNormalizer.enrichCommentsWithHtmlAvatars(
            html = sampleHtml,
            baseUrl = "https://novel.example.test/book/1.html",
            comments = rawComments,
            excludeCoverUrl = "https://img.example.test/cover.jpg",
        )
        assertEquals("https://novel.example.test/avatars/alice.jpg", enriched[0].avatar)
        assertEquals(null, enriched[1].avatar)

        // 3) Explore cache keys by kind.url (not kind.title) so duplicate sort titles never collide
        val tmpRoot = Files.createTempDirectory("squartor-legado-cachekey-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-cachekey-cache-").toFile()
        try {
            val sourceJson = """
                {
                  "bookSourceUrl": "https://dup.example.test",
                  "bookSourceName": "双分类测试源",
                  "bookSourceType": 0,
                  "exploreUrl": "最新更新::/web/{{page}}\n最新更新::/wenku/{{page}}",
                  "ruleExplore": {
                    "bookList": "@css:.item",
                    "name": "@css:.t@text",
                    "bookUrl": "@css:a@href"
                  }
                }
            """.trimIndent()
            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, _, _ ->
                val title = if (url.contains("/web/")) "网络小说作品A" else "文库小说作品B"
                val html = """<div class="item"><a class="t" href="$url/1">$title</a></div>"""
                VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
            }
            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))
            val kinds = repo.resolveExploreKinds("https://dup.example.test")
            assertEquals(2, kinds.size)
            val webRes = repo.loadExplore("https://dup.example.test", kinds[0], 1)
            val wenkuRes = repo.loadExplore("https://dup.example.test", kinds[1], 1)
            assertEquals("网络小说作品A", webRes.novels.single().title)
            assertEquals("文库小说作品B", wenkuRes.novels.single().title)
            assertEquals("网络小说作品A", repo.peekCachedExplore("https://dup.example.test", kinds[0].url, 1)?.novels?.single()?.title)
            assertEquals("文库小说作品B", repo.peekCachedExplore("https://dup.example.test", kinds[1].url, 1)?.novels?.single()?.title)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun embeddedCommentsExtractor_parsesLegadoIntroCommentsIntoNativeList() = runBlocking {
        // 1) Verify @js: java.getString("@@.comments-section@html") sees original rawSrc even after narrowed prefix rule
        val detailHtml = """
            <html><body>
              <div class="description"><p>主角穿越到了异世界。</p></div>
              <section class="comments-section">
                <div class="comment-item">第一条读者书评</div>
              </section>
            </body></html>
        """.trimIndent()
        val combinedIntro = LegadoRuleEngine.evalString(
            contextItem = detailHtml,
            rule = """.description@html
                @js:
                var c = java.getString("@@.comments-section@text");
                result + "\n☕【评论】\n评论数：1\n[2026-12-06] 1F 【路人读者】\n" + c
            """.trimIndent(),
            baseUrl = "https://novel.example.test",
        )
        assertTrue(combinedIntro.contains("☕【评论】"))
        assertTrue(combinedIntro.contains("第一条读者书评"))

        // 2) Verify normalizeLegadoMetadata cleanly separates embedded comments from intro into native comments list
        val normalized = LegadoSourceRepository.normalizeLegadoMetadata(
            rawIntro = """
                <p>🏷️异世界🏷️冒险</p>
                <p>主角穿越到了异世界，开启奇幻旅程。</p>
                ☕【评论】
                评论数：2
                [2026-12-06 10:20] 2F 【读者甲】
                『引用内容：开局很稳』
                写得太有代入感了，催更！
                [2026-12-05] 1F 【读者乙】
                先收藏追读。
            """.trimIndent(),
            rawTags = listOf("关注：500"),
            rawWordCount = "128000",
        )
        assertEquals("主角穿越到了异世界，开启奇幻旅程。", normalized.intro)
        assertEquals(2, normalized.comments.size)
        assertEquals("读者甲", normalized.comments[0].userName)
        assertEquals("2026-12-06 10:20", normalized.comments[0].time)
        assertTrue(normalized.comments[0].content.contains("写得太有代入感了"))
        assertEquals("读者乙", normalized.comments[1].userName)
        assertEquals("先收藏追读。", normalized.comments[1].content)
    }

    @Test
    fun wenku8StyleRules_supportGbkEncodingCookieVolumeAndPostRelay() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-wenku8-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-wenku8-cache-").toFile()
        try {
            val capturedUrls = mutableListOf<String>()
            val capturedPosts = mutableListOf<Pair<String, String>>()
            val gbk = Charset.forName("GBK")
            val sourceJson = """
                {
                  "bookSourceUrl": "https://wenku8.example.test",
                  "bookSourceName": "文库兼容测试源",
                  "bookSourceType": 0,
                  "searchUrl": "/modules/article/search.php?searchtype=articlename&searchkey={{java.put('key', key)}}&page={{page}},{\"charset\":\"gbk\"}",
                  "exploreUrl": "@js:JSON.stringify([{title:'全本推荐',url:'/top/{{page}}.htm'}])",
                  "ruleSearch": {
                    "bookList": "//div[@id='content']//td/div",
                    "name": "//div[2]/b/a/@title",
                    "author": "//div[2]/p[1]/text()##作者:([^/]+).*##$1",
                    "coverUrl": "//div[1]/a/img/@src",
                    "bookUrl": "//div[2]/b/a/@href"
                  },
                  "ruleBookInfo": {
                    "coverUrl": "id.content@.0@.3@.0@.0@tag.img@src",
                    "tocUrl": "text.小说目录@href",
                    "kind": "id.content@.0@.3@.0@.0@.1@tag.span.0@text##作品Tags：\n@js:\nres=[]\nresult.forEach(item=>{\n    item.split(\" \").forEach(i=>res.push(i))\n})\nres",
                    "intro": "#intro@text"
                  },
                  "ruleToc": {
                    "chapterList": ".css td",
                    "chapterName": "text",
                    "chapterUrl": "tag.a@href",
                    "isVolume": "<js>java.getString(\"tag.a@text\")==\"\"?true:false</js>"
                  },
                  "ruleContent": {
                    "content": "@js:var res = java.post('https://relay.example.test/api', 'request=' + java.base64Encode('aid=1&cid=10'), {}); res.body()"
                  }
                }
            """.trimIndent()

            val searchHtml = """
                <html><body><div id="content"><table><tr><td>
                  <div>
                    <div><a href="/book/1.htm"><img src="/cover/1.jpg" /></a></div>
                    <div><b><a href="/book/1.htm" title="日常物语">日常</a></b><p>作者:测试君/分类:校园</p></div>
                  </div>
                </td></tr></table></div></body></html>
            """.trimIndent()
            val detailHtml = """
                <html><body>
                  <div id="content">
                    <div>
                      <table>
                        <tr><td>标题</td></tr>
                        <tr><td>分类：校园</td><td>作者：测试君</td><td>状态：连载中</td></tr>
                      </table>
                      <div class="pad1"></div>
                      <div class="pad2"></div>
                      <table><tr><td><img src="/cover/1-hq.jpg" /></td><td><span>作品Tags：校园 连载中 轻松</span></td></tr></table>
                    </div>
                    <a href="/novel/0/1/index.htm">小说目录</a>
                    <div id="intro">轻松愉快的校园轻小说。</div>
                  </div>
                </body></html>
            """.trimIndent()
            val tocHtml = """
                <html><body><table class="css">
                  <tr><td class="vcss">第一卷 入学篇</td></tr>
                  <tr><td class="ccss"><a href="10.htm">序章</a></td></tr>
                  <tr><td class="ccss"><a href="11.htm">第一章 开学典礼</a></td></tr>
                </table></body></html>
            """.trimIndent()

            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { method, url, _, body ->
                capturedUrls += "$method $url"
                if (method == "POST") {
                    capturedPosts += url to String(body ?: ByteArray(0), Charsets.UTF_8)
                    VeneraHttpResponse(200, mapOf("Set-Cookie" to "jieqiVisitTime=1700000000; Path=/"), "第一段正文内容。\n第二段正文内容。".toByteArray(Charsets.UTF_8))
                } else when {
                    url.contains("search.php") -> VeneraHttpResponse(200, mapOf("Set-Cookie" to "jieqiVisitTime=1700000001; Path=/"), searchHtml.toByteArray(gbk))
                    url.contains("/book/1.htm") -> VeneraHttpResponse(200, emptyMap(), detailHtml.toByteArray(gbk))
                    url.contains("/index.htm") -> VeneraHttpResponse(200, emptyMap(), tocHtml.toByteArray(gbk))
                    else -> VeneraHttpResponse(200, emptyMap(), "ok".toByteArray(Charsets.UTF_8))
                }
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))

            // 1) GBK query encoding verification: "日常" in GBK is %C8%D5%B3%A3
            val searchPage = repo.searchSource("https://wenku8.example.test", "日常", page = 1)
            assertTrue("Expected GBK-encoded searchkey in URL, got: $capturedUrls", capturedUrls.any { it.contains("searchkey=%C8%D5%B3%A3") })
            assertEquals(1, searchPage.novels.size)
            assertEquals("日常物语", searchPage.novels[0].title)
            assertEquals("测试君", searchPage.novels[0].author)

            // 2) Positional index chain + text.小说目录@href + @js: array tags + <js> isVolume detection
            val details = repo.loadNovelDetails("https://wenku8.example.test", searchPage.novels[0].bookUrl, searchPage.novels[0])
            assertEquals("https://wenku8.example.test/cover/1-hq.jpg", details.coverUrl)
            assertTrue("Expected extracted tags, got ${details.tags}", details.tags.containsAll(listOf("校园", "连载中")))
            assertEquals(3, details.chapters.size)
            assertTrue("First TOC row must be detected as volume header", details.chapters[0].isVolume)
            assertEquals("第一卷 入学篇", details.chapters[0].title)
            assertFalse(details.chapters[1].isVolume)
            assertEquals("https://wenku8.example.test/novel/0/1/10.htm", details.chapters[1].url)

            // 3) java.post().body() + java.base64Encode relay content extraction
            val blocks = repo.loadChapterBlocks("https://wenku8.example.test", details.chapters[1].url)
            assertTrue("Expected relay POST body with base64", capturedPosts.any { it.second.contains("YWlkPTEmY2lkPTEw") })
            assertTrue(blocks.any { it.text.contains("第一段正文内容。") })
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun searchSource_t2sFallbackMergesAndHasMoreRespectsPaginationAndPageSize() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-t2s-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-t2s-cache-").toFile()
        try {
            val sourceJson = """
                {
                  "bookSourceUrl": "https://search.example.test",
                  "bookSourceName": "机翻测试源",
                  "bookSourceType": 0,
                  "searchUrl": "/api/novel?page={{page-1}}&pageSize=20&query={{key}}",
                  "ruleSearch": {
                    "bookList": "$.items",
                    "name": "$.titleZh",
                    "bookUrl": "/api/novel/{{$.id}}"
                  }
                }
            """.trimIndent()

            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, _, _ ->
                val decodedUrl = java.net.URLDecoder.decode(url, "UTF-8")
                when {
                    decodedUrl.contains("query=稀少词") -> {
                        val json = """{"pageNumber":1,"items":[{"id":"1","titleZh":"稀少书A"},{"id":"2","titleZh":"稀少书B"}]}"""
                        VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
                    }
                    decodedUrl.contains("query=校園") && decodedUrl.contains("page=0") -> {
                        val json = """{"pageNumber":1,"items":[{"id":"t1","titleZh":"繁体校园书1"},{"id":"shared","titleZh":"共有校园书"}]}"""
                        VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
                    }
                    decodedUrl.contains("query=校园") && decodedUrl.contains("page=0") -> {
                        val items = (1..20).joinToString(",") { i ->
                            val id = if (i == 1) "shared" else "s$i"
                            """{"id":"$id","titleZh":"简体校园书$i"}"""
                        }
                        val json = """{"pageNumber":10,"items":[$items]}"""
                        VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
                    }
                    decodedUrl.contains("query=校园") && decodedUrl.contains("page=1") -> {
                        val json = """{"pageNumber":10,"items":[{"id":"p2_1","titleZh":"第二页简体书"}]}"""
                        VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
                    }
                    else -> VeneraHttpResponse(200, emptyMap(), """{"pageNumber":1,"items":[]}""".toByteArray(Charsets.UTF_8))
                }
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))

            // 1) Sparse final page (2 items, pageNumber=1, pageSize=20) must NEVER falsely set hasMore=true
            val sparse = repo.searchSource("https://search.example.test", "稀少词", page = 1)
            assertEquals(2, sparse.novels.size)
            assertFalse("Final page with 2 items must not report hasMore=true", sparse.hasMore)

            // 2) Traditional query "校園" (2 items) auto-falls back to Simplified "校园" (20 items, deduplicated -> 21)
            val merged = repo.searchSource("https://search.example.test", "校園", page = 1)
            assertEquals(21, merged.novels.size)
            assertTrue("Merged multi-page fallback search should have more pages", merged.hasMore)
            assertTrue(merged.novels.any { it.title == "繁体校园书1" })
            assertTrue(merged.novels.any { it.title == "简体校园书20" })

            // 3) Page 2 transparently uses the remembered Simplified fallback key
            val page2 = repo.searchSource("https://search.example.test", "校園", page = 2)
            assertEquals(1, page2.novels.size)
            assertEquals("第二页简体书", page2.novels[0].title)

            // 4) Non-JSON pageSize heuristic also prevents false hasMore when itemCount < pageSize
            assertFalse(
                LegadoSourceRepository.computeHasMore(
                    rawTemplate = "/list?page={{page}}&pageSize=20",
                    resolvedRequestUrl = "https://example.test/list?page=1&pageSize=20",
                    responseBody = "<html><body><div>only 2</div></body></html>",
                    page = 1,
                    itemCount = 2,
                ),
            )
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun loginUiPersistenceExecuteLoginCookieImportAndExploreErrorStatusWork() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-login-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-login-cache-").toFile()
        try {
            val sourceJson = """
                {
                  "bookSourceUrl": "https://auth.example.test",
                  "bookSourceName": "需登录测试文库",
                  "bookSourceComment": "请务必先登录",
                  "bookSourceType": 0,
                  "loginUi": "[{\"name\":\"账号\",\"type\":\"text\"},{\"name\":\"密码\",\"type\":\"password\"}]",
                  "loginUrl": "function login() { var u = source.getLoginInfoMap().get('账号'); var p = source.getLoginInfoMap().get('密码'); if (!u || !p) throw('缺少账号密码'); var res = java.post(source.bookSourceUrl + '/login.php', 'u=' + u + '&p=' + p, {'Content-Type':'application/x-www-form-urlencoded'}); if (res.body().indexOf('ERR') >= 0) throw('账号或密码错误'); source.putLoginHeader(JSON.stringify({'Authorization': 'Bearer ' + res.body()})); }",
                  "exploreUrl": "@js:\nvar res = [{title:'排行榜', url:''}];\nvar html = java.ajax(source.bookSourceUrl + '/explore');\nif (html.indexOf('OK_CAT:') < 0) { html.match(/MISSING/)[0]; }\nres.push({title: '热门轻小说', url: '/hot/{{page}}'});\nJSON.stringify(res)",
                  "ruleExplore": {
                    "bookList": "@css:.item",
                    "name": "@css:a@text",
                    "bookUrl": "@css:a@href"
                  }
                }
            """.trimIndent()

            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { method, url, headers, body ->
                when {
                    method == "POST" && url.endsWith("/login.php") -> {
                        val b = body?.toString(Charsets.UTF_8).orEmpty()
                        if (b.contains("u=alice&p=secret")) {
                            VeneraHttpResponse(200, mapOf("Set-Cookie" to "sid=xyz123; Path=/"), "TOKEN_999".toByteArray(Charsets.UTF_8))
                        } else {
                            VeneraHttpResponse(200, emptyMap(), "ERR_BAD_CRED".toByteArray(Charsets.UTF_8))
                        }
                    }
                    url.endsWith("/explore") -> {
                        val auth = headers.entries.firstOrNull { it.key.equals("Authorization", ignoreCase = true) }?.value.orEmpty()
                        val cookie = headers.entries.firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value.orEmpty()
                        if (auth == "Bearer TOKEN_999" || cookie.contains("cf_clearance=ok")) {
                            VeneraHttpResponse(200, emptyMap(), "OK_CAT:ready".toByteArray(Charsets.UTF_8))
                        } else {
                            VeneraHttpResponse(200, emptyMap(), "对不起，您还没有登录，请先登录".toByteArray(Charsets.UTF_8))
                        }
                    }
                    else -> VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))
            val src = repo.findSource("https://auth.example.test")!!
            assertTrue(src.hasLoginConfig)
            assertEquals(2, src.loginUiFields.size)
            assertEquals("账号", src.loginUiFields[0].name)
            assertEquals("password", src.loginUiFields[1].type)
            assertFalse(repo.hasSavedLoginState(src.bookSourceUrl))

            // 1) Before login: explore fails honestly with requiresLogin=true & does not poison cache
            val unauthRes = repo.resolveExploreKindsWithStatus(src.bookSourceUrl)
            assertTrue(unauthRes.kinds.isEmpty())
            assertTrue(unauthRes.requiresLogin)
            assertNotNull(unauthRes.error)
            assertEquals(null, repo.peekCachedExploreKinds(src.bookSourceUrl))

            // 2) Bad credentials propagate JS error cleanly
            val badLogin = repo.executeSourceLogin(src.bookSourceUrl, mapOf("账号" to "alice", "密码" to "wrong"))
            assertTrue(badLogin.isFailure)
            assertTrue(badLogin.exceptionOrNull()?.message.orEmpty().contains("账号或密码错误"))

            // 3) Valid login persists loginHeader + cookies and unlocks explore
            val okLogin = repo.executeSourceLogin(src.bookSourceUrl, mapOf("账号" to "alice", "密码" to "secret"))
            assertTrue("Expected login success, got: $okLogin", okLogin.isSuccess)
            assertTrue(repo.hasSavedLoginState(src.bookSourceUrl))
            val authRes = repo.resolveExploreKindsWithStatus(src.bookSourceUrl)
            assertEquals(null, authRes.error)
            assertFalse(authRes.requiresLogin)
            assertEquals(1, authRes.kinds.size)
            assertEquals("热门轻小说", authRes.kinds[0].title)

            // 4) Persisted login state survives repository restart
            val restartedRepo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertTrue(restartedRepo.hasSavedLoginState(src.bookSourceUrl))

            // 5) Clear login state + manual cookie import unlocks via cookieStore
            restartedRepo.clearSourceLoginState(src.bookSourceUrl)
            assertFalse(restartedRepo.hasSavedLoginState(src.bookSourceUrl))
            restartedRepo.importSourceCookies(src.bookSourceUrl, "https://auth.example.test/explore", "cf_clearance=ok")
            assertTrue(restartedRepo.hasSavedLoginState(src.bookSourceUrl))
            val cookieRes = restartedRepo.resolveExploreKindsWithStatus(src.bookSourceUrl, forceRefresh = true)
            assertEquals(1, cookieRes.kinds.size)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun accountOnlyExploreKindsNeverPoisonCacheAndRecoverOnRetry() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-esj-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-esj-cache-").toFile()
        try {
            val sourceJson = """
                {
                  "bookSourceUrl": "https://esj.example.test",
                  "bookSourceName": "防毒化测试源",
                  "bookSourceType": 0,
                  "exploreUrl": "@js:\nresult=[{title:'>> 个人中心 <<',url:''},{title:'我的收藏',url:'/my/favorite/{{page}}'},{title:'观看记录',url:'/my/view/{{page}}'}];\nvar doc=org.jsoup.Jsoup.parse(java.ajax(source.bookSourceUrl+'/list-01/'));\ndoc.select('#sorting option').forEach(function(opt){ result.push({title:opt.text(), url:'/list-0'+opt.attr('value')+'/{{page}}.html'}); });\nJSON.stringify(result)",
                  "ruleSearch": {
                    "bookList": "@css:.card",
                    "name": "@css:a@text",
                    "bookUrl": "@css:a@href"
                  }
                }
            """.trimIndent()

            val attempt = AtomicInteger(0)
            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, _, _ ->
                if (url.endsWith("/list-01/")) {
                    if (attempt.incrementAndGet() == 1) {
                        VeneraHttpResponse(522, emptyMap(), "Cloudflare Origin Timed Out".toByteArray(Charsets.UTF_8))
                    } else {
                        val html = """<select id="sorting"><option value="1">最新更新</option><option value="3">最高评分</option></select>"""
                        VeneraHttpResponse(200, emptyMap(), html.toByteArray(Charsets.UTF_8))
                    }
                } else {
                    VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))

            // 1) First call hits HTTP 522 -> must NOT return/cache [我的收藏, 观看记录]
            val failed = repo.resolveExploreKindsWithStatus("https://esj.example.test")
            assertTrue("Account-only fallback must not masquerade as valid public explore", failed.kinds.isEmpty())
            assertNotNull(failed.error)
            assertEquals(null, repo.peekCachedExploreKinds("https://esj.example.test"))

            // 2) Retry after origin recovers -> gets real public categories & skips 我的收藏 by default
            val recovered = repo.resolveExploreKindsWithStatus("https://esj.example.test", forceRefresh = true)
            assertEquals(null, recovered.error)
            assertTrue(recovered.kinds.size >= 4)
            val defaultIdx = LegadoBookSource.pickDefaultExploreKindIndex(recovered.kinds)
            assertEquals("最新更新", recovered.kinds[defaultIdx].title)
            assertFalse(LegadoBookSource.isAccountExploreKind(recovered.kinds[defaultIdx]))
            assertNotNull(repo.peekCachedExploreKinds("https://esj.example.test"))
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun ruleBookInfoInitStringContractUnlocksNoveliaCommentsAndGuestEsjAndToArray() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-cmt-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-cmt-cache-").toFile()
        try {
            val sourceJson = """
                {
                  "bookSourceUrl": "https://novelia.example.test",
                  "bookSourceName": "机翻书评测试源",
                  "bookSourceType": 0,
                  "ruleBookInfo": {
                    "init": "@js:\nresult = JSON.parse(result);\nresult.visited += ' 浏览';\nJSON.stringify(result)",
                    "name": "$.titleZh",
                    "intro": "@js:\nconst d = JSON.parse(result);\nconst c = JSON.parse(java.get('https://forum.example.test/comments?page=1', {}).body() || '{}');\nconst lines = c.items.map(it => it.author + ' | 2026-10-05 09:30:00\\n' + it.content + (it.reply ? '\\n└' + it.reply.author + ' | 2026-10-05 10:15:00 | @' + it.author + '\\nㅤ' + it.reply.content : ''));\n'[书籍简介]：\\n' + d.introductionZh + '\\n\\u200b\\n💬 [书籍评论 | 时间倒序]：\\n' + lines.join('\\n\\u200b\\n');",
                    "kind": "$.keywords"
                  },
                  "ruleToc": {
                    "chapterList": "$.toc",
                    "chapterName": "$.titleZh",
                    "chapterUrl": "@js:\nresult.chapterId ? `{{baseUrl}}/chapter/${'$'}{result.chapterId}` : ''",
                    "isVolume": "@js:\n!result.chapterId"
                  }
                }
            """.trimIndent()

            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, _, _ ->
                when {
                    url == "https://novelia.example.test/api/novel/syosetu/n1" -> {
                        val json = """
                            {
                              "titleZh": "校园异世界日常",
                              "visited": 120,
                              "introductionZh": "转生后在魔法学院过上悠闲校园生活。",
                              "keywords": ["校园", "奇幻"],
                              "toc": [
                                {"titleZh": "第一卷 入学篇"},
                                {"titleZh": "第一话 开学", "chapterId": "c1"}
                              ]
                            }
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
                    }
                    url.startsWith("https://forum.example.test/comments") -> {
                        val json = """
                            {
                              "items": [
                                {
                                  "author": "阿拉阿罗拉",
                                  "content": "超赞，节奏很舒服！",
                                  "reply": {"author": "真炎幸魂", "content": "同感，坐等更新"}
                                }
                              ]
                            }
                        """.trimIndent()
                        VeneraHttpResponse(200, emptyMap(), json.toByteArray(Charsets.UTF_8))
                    }
                    else -> VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))
            assertTrue(repo.sourceSupportsComments("https://novelia.example.test"))

            val details = repo.loadNovelDetails(
                sourceUrl = "https://novelia.example.test",
                bookUrl = "https://novelia.example.test/api/novel/syosetu/n1",
            )
            assertTrue("Synopsis must come from JSON.parse(result) intro", details.description.contains("转生后在魔法学院过上悠闲校园生活。"))
            assertFalse("Comments must be separated out of synopsis", details.description.contains("超赞，节奏很舒服"))
            assertEquals(2, details.comments.size)
            assertEquals("阿拉阿罗拉", details.comments[0].userName)
            assertEquals("2026-10-05 09:30:00", details.comments[0].time)
            assertEquals("超赞，节奏很舒服！", details.comments[0].content)
            assertEquals("真炎幸魂", details.comments[1].userName)
            assertTrue(details.comments[1].content.contains("@阿拉阿罗拉"))
            assertTrue(details.comments[1].content.contains("同感，坐等更新"))
            // Verify ruleToc still works seamlessly with JSONObject chapter items
            assertEquals(2, details.chapters.size)
            assertTrue(details.chapters[0].isVolume)
            assertEquals("https://novelia.example.test/api/novel/syosetu/n1/chapter/c1", details.chapters[1].url)

            // Verify ESJ guest comment with empty 【】 brackets parses cleanly
            val esjGuest = LegadoSourceRepository.normalizeLegadoMetadata(
                rawIntro = "<p>简介正文。</p><br><p>☕【评论】\n评论数：1</p><p>[2026-04-05 15:41] #2 【】</p><p>匿名读者好评</p>",
                rawTags = emptyList(),
                rawWordCount = "",
            )
            assertEquals(1, esjGuest.comments.size)
            assertEquals("访客", esjGuest.comments[0].userName)
            assertEquals("匿名读者好评", esjGuest.comments[0].content)

            // Verify __wrapEls.toArray() bridge works for Jsoup scripts
            val countStr = LegadoRuleEngine.evalString(
                contextItem = """<section class="comments-section"><div class="comment">A</div><div class="comment">B</div></section>""",
                rule = "@js:\nvar doc = org.jsoup.Jsoup.parse(src);\nString(doc.select('section.comments-section div.comment').toArray().length);",
                baseUrl = "https://esj.example.test",
            )
            assertEquals("2", countStr)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun updateSourceUrlMigratesCredentialsAndPreservesWebViewUserAgent() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-legado-mirror-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-legado-mirror-cache-").toFile()
        try {
            val sourceJson = """
                {
                  "bookSourceUrl": "https://old.mirror.test",
                  "bookSourceName": "镜像切换测试源",
                  "bookSourceType": 0,
                  "header": "{\"User-Agent\": \"StaleStaticUA/1.0\"}",
                  "exploreUrl": "@js:\nvar html = java.get(source.bookSourceUrl + '/explore', JSON.parse(source.header)).body();\nJSON.stringify([{title: html, url: '/list'}]);",
                  "ruleSearch": {
                    "bookList": "@css:.item",
                    "name": "@css:a@text",
                    "bookUrl": "@css:a@href"
                  }
                }
            """.trimIndent()

            var observedUrl = ""
            var observedUa = ""
            var observedCookie = ""
            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, headers, _ ->
                observedUrl = url
                observedUa = headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value.orEmpty()
                observedCookie = headers.entries.firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value.orEmpty()
                VeneraHttpResponse(200, emptyMap(), "镜像正常".toByteArray(Charsets.UTF_8))
            }

            val repo = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            assertEquals(1, repo.importSourcesFromJsonText(sourceJson))

            repo.importSourceCookies(
                sourceUrl = "https://old.mirror.test",
                targetUrl = "https://old.mirror.test/login.php",
                rawCookieHeader = "cf_clearance=live123; sid=ok",
                extraHeaders = mapOf("User-Agent" to "RealWebViewChrome/134.0"),
            )
            assertTrue(repo.hasSavedLoginState("https://old.mirror.test"))

            // Switch mirror URL (trailing slash normalized to match original)
            val updated = repo.updateSourceUrl("https://old.mirror.test", "https://new.mirror.test/").getOrThrow()
            assertEquals("https://new.mirror.test", updated.bookSourceUrl)
            assertTrue(repo.hasSavedLoginState("https://new.mirror.test"))

            // Verify persisted across repo restart + WebView UA preserved over static source.header
            val restarted = LegadoSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            val kindsRes = restarted.resolveExploreKindsWithStatus("https://new.mirror.test")
            assertEquals(null, kindsRes.error)
            assertEquals("https://new.mirror.test/explore", observedUrl)
            assertEquals("RealWebViewChrome/134.0", observedUa)
            assertTrue(observedCookie.contains("cf_clearance=live123"))
            assertEquals("镜像正常", kindsRes.kinds.firstOrNull()?.title)
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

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
                  "bookSourceName": "轻小说文库",
                  "bookSourceUrl": "http://www.wenku8.net",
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
            assertTrue(repo.updateSourceUrl("http://www.wenku8.net", "https://www.wenku8.net").isSuccess)
            repo.importSourceCookies("https://www.wenku8.net", "https://www.wenku8.net/login.php", "jieqiUserInfo=ok")
            assertEquals(1, repo.sources.value.size)
            assertTrue(repo.hasSavedLoginState("https://www.wenku8.net"))

            // Syncing upstream http JSON must NOT create a duplicate and must report 0 changes
            val changed = repo.syncSourcesFromUrl("https://repo.example.test/wenku.json")
            assertEquals(0, changed)
            assertEquals(1, repo.sources.value.size)
            assertEquals("https://www.wenku8.net", repo.sources.value[0].bookSourceUrl)
            assertTrue(repo.hasSavedLoginState("https://www.wenku8.net"))

            // Simulate pre-existing duplicate persisted on disk (https logged-in + http unlogged)
            val dupJson = """
                [
                  {"bookSourceName":"轻小说文库","bookSourceUrl":"https://www.wenku8.net","bookSourceType":0,"enabled":true},
                  {"bookSourceName":"轻小说文库","bookSourceUrl":"http://www.wenku8.net","bookSourceType":0,"enabled":true}
                ]
            """.trimIndent()
            java.io.File(tmpRoot, "novel_sources.json").writeText(dupJson, Charsets.UTF_8)
            val reloaded = LegadoSourceRepository(sourcesRootDir = tmpRoot, cacheRootDir = tmpCache)
            assertEquals(1, reloaded.sources.value.size)
            assertEquals("https://www.wenku8.net", reloaded.sources.value[0].bookSourceUrl)
            assertTrue(reloaded.hasSavedLoginState("https://www.wenku8.net"))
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
