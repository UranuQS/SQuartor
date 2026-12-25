package com.squartor.reader.comic

import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VeneraComicEngineTest {

    private val sampleVeneraScript = """
        class DemoComicSource extends ComicSource {
            name = "示例漫画源"
            key = "demo_venera_source"
            version = "1.2.3"
            minAppVersion = "1.0.0"
            url = "https://example.com/demo_venera_source.js"

            init() {
                this.saveData("inited", true);
            }

            account = {
                login: async (account, pwd) => {
                    if (pwd !== "secret123") throw new Error("密码错误");
                    this.saveData("token", "tok_" + account);
                    return true;
                },
                loginWithCookies: {
                    fields: ["session_id", "uid"],
                    validate: async (values) => {
                        return values.length === 2 && values[0] === "ok_sess";
                    },
                },
                logout: () => {
                    this.deleteData("token");
                },
            }

            settings = {
                quality: {
                    title: "画质",
                    type: "select",
                    options: [
                        { value: "hd", text: "高清" },
                        { value: "sd", text: "标清" },
                    ],
                    default: "hd",
                },
                preferMirror: {
                    title: "启用备用线路",
                    type: "switch",
                    default: true,
                },
            }

            search = {
                optionList: [
                    {
                        type: "select",
                        label: "排序",
                        options: ["hot-热度", "new-最新"],
                        default: "hot",
                    }
                ],
                load: async (keyword, options, page) => {
                    const res = await Network.get("https://mock.venera.test/search?q=" + keyword + "&sort=" + (options[0] || "hot") + "&p=" + page, {});
                    const doc = new HtmlDocument(res.body);
                    const items = doc.querySelectorAll(".comic-item");
                    const comics = items.map(el => new Comic({
                        id: el.attributes["data-id"],
                        title: el.querySelector(".title").text,
                        subtitle: el.querySelector(".author").text,
                        cover: el.querySelector("img").attributes["src"],
                        tags: ["日常", "奇幻"],
                    }));
                    doc.dispose();
                    return { comics, maxPage: 3 };
                }
            }

            comic = {
                loadInfo: async (id) => {
                    const sig = Convert.hexEncode(Convert.md5(Convert.encodeUtf8("comic:" + id)));
                    const res = await Network.get("https://mock.venera.test/comic/" + id + "?sig=" + sig, {});
                    const data = JSON.parse(res.body);
                    const chMap = new Map();
                    data.chapters.forEach(c => chMap.set(c.id, c.title));
                    return new ComicDetails({
                        title: data.title,
                        subtitle: data.author,
                        cover: data.cover,
                        description: data.desc,
                        tags: { "题材": ["奇幻", "冒险"] },
                        chapters: chMap,
                    });
                },
                loadEp: async (comicId, epId) => {
                    const q = this.loadSetting("quality") || "hd";
                    return {
                        images: [
                            "https://img.venera.test/" + comicId + "/" + epId + "/1.jpg?q=" + q,
                            "https://img.venera.test/" + comicId + "/" + epId + "/2.jpg?q=" + q,
                        ],
                    };
                },
                onImageLoad: (url, comicId, epId) => {
                    return {
                        url: url,
                        headers: {
                            "Referer": "https://mock.venera.test/comic/" + comicId,
                            "X-Ep": String(epId),
                        },
                    };
                },
                onThumbnailLoad: (url) => {
                    return {
                        url: url,
                        headers: { "Referer": "https://mock.venera.test/" },
                    };
                },
                loadComments: async (comicId, subId, page) => {
                    return {
                        comments: [
                            { id: "cm1", userName: "伊蕾娜", content: "旅途的风景很美！", time: "1 小时前", score: 12 }
                        ],
                        maxPage: 2,
                    };
                },
            }

            explore = [
                {
                    title: "热门排行",
                    type: "multiPageComicList",
                    load: async (page) => {
                        return {
                            comics: [
                                new Comic({ id: "e1", title: "葬送的芙莉莲", subtitle: "山田钟人", cover: "https://img.venera.test/e1.jpg" })
                            ],
                            maxPage: 4,
                        };
                    }
                }
            ]
        }
    """.trimIndent()

    @Test
    fun veneraSourceEngine_executesFullSearchDetailsEpisodeAuthAndCryptoFlow() = runBlocking {
        val tmpRoot = Files.createTempDirectory("venera_test_root").toFile()
        val tmpCache = Files.createTempDirectory("venera_test_cache").toFile()
        try {
            val repo = VeneraSourceRepository(
                sourcesRootDir = tmpRoot,
                imageCacheRootDir = tmpCache,
                customHttpExecutor = { _, url, _, _ ->
                    when {
                        url.contains("/index.json") -> VeneraHttpResponse(
                            status = 200,
                            headers = emptyMap(),
                            bodyBytes = """
                                [
                                  {
                                    "name": "示例漫画源",
                                    "filename": "demo.js",
                                    "version": "1.2.3",
                                    "description": "测试源"
                                  }
                                ]
                            """.trimIndent().toByteArray(Charsets.UTF_8),
                        )

                        url.contains("/search") -> VeneraHttpResponse(
                            status = 200,
                            headers = emptyMap(),
                            bodyBytes = """
                                <html><body>
                                  <div class="comic-item" data-id="c101">
                                    <span class="title">魔女之旅 漫画版</span>
                                    <span class="author">白石定规</span>
                                    <img src="https://img.venera.test/c101/cover.jpg" />
                                  </div>
                                </body></html>
                            """.trimIndent().toByteArray(Charsets.UTF_8),
                        )

                        url.contains("/comic/c101") -> VeneraHttpResponse(
                            status = 200,
                            headers = emptyMap(),
                            bodyBytes = """
                                {
                                  "title": "魔女之旅 漫画版",
                                  "author": "白石定规",
                                  "cover": "https://img.venera.test/c101/cover.jpg",
                                  "desc": "灰之魔女伊蕾娜的旅途。",
                                  "chapters": [
                                    { "id": "ep1", "title": "第 1 话 旅人" },
                                    { "id": "ep2", "title": "第 2 话 花田" }
                                  ]
                                }
                            """.trimIndent().toByteArray(Charsets.UTF_8),
                        )

                        else -> VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                    }
                },
            )

            // 1. Repo index parsing resolves relative `filename` cleanly
            val indexEntries = repo.fetchRepoIndex("https://mock.venera.test/repo/index.json")
            assertEquals(1, indexEntries.size)
            assertEquals("https://mock.venera.test/repo/demo.js", indexEntries[0].resolvedScriptUrl)

            // 2. Install & inspect Venera JS script
            val record = repo.installFromScript(sampleVeneraScript)
            assertEquals("demo_venera_source", record.key)
            assertEquals("示例漫画源", record.name)
            assertEquals("1.2.3", record.version)
            assertTrue(record.hasSearch)
            assertTrue(record.hasAccount)
            assertTrue(record.hasPasswordLogin)
            assertTrue(record.hasCookieLogin)
            assertEquals(listOf("session_id", "uid"), record.cookieLoginFields)
            assertEquals(2, record.settingsSchema.size)
            assertEquals(1, record.searchOptions.size)

            // 3. Search using Network.get + Jsoup HtmlDocument
            val searchRes = repo.searchSource(record.key, "魔女", page = 1)
            assertEquals(null, searchRes.error)
            assertEquals(1, searchRes.comics.size)
            assertEquals("c101", searchRes.comics[0].id)
            assertEquals("魔女之旅 漫画版", searchRes.comics[0].title)
            assertEquals(3, searchRes.maxPage)

            // 4. Load ComicDetails using Convert.md5 + hexEncode + Map chapters
            val details = repo.loadComicDetails(record.key, "c101")
            assertEquals("魔女之旅 漫画版", details.title)
            assertEquals(2, details.chapters.size)
            assertEquals("ep1", details.chapters[0].id)
            assertEquals("第 2 话 花田", details.chapters[1].title)

            // 5. Settings affect loadEp dynamically
            repo.saveSourceSetting(record.key, "quality", "sd")
            val epImages = repo.loadEpisodeImages(record.key, "c101", "ep1")
            assertEquals(2, epImages.size)
            assertTrue(epImages[0].endsWith("?q=sd"))

            // 6. Image loading config resolves custom Referer headers
            val imgCfg = repo.runtime.resolveImageLoadConfig(record.key, epImages[0], "c101", "ep1", isThumbnail = false)
            assertEquals("https://mock.venera.test/comic/c101", imgCfg.headers["Referer"])
            assertEquals("ep1", imgCfg.headers["X-Ep"])

            // 7. Explore feed & comments loading
            assertEquals(1, record.explorePages.size)
            assertEquals("热门排行", record.explorePages[0].title)
            assertTrue(record.hasComments)
            val exploreRes = repo.loadExplore(record.key, 0, page = 1)
            assertEquals(null, exploreRes.error)
            assertEquals(1, exploreRes.comics.size)
            assertEquals("葬送的芙莉莲", exploreRes.comics[0].title)
            assertEquals(4, exploreRes.maxPage)

            val commentsRes = repo.loadComicComments(record.key, "c101", page = 1)
            assertTrue(commentsRes.supported)
            assertEquals(null, commentsRes.error)
            assertEquals(1, commentsRes.comments.size)
            assertEquals("伊蕾娜", commentsRes.comments[0].userName)
            assertEquals(2, commentsRes.maxPage)

            // 8. Account password login + logout + cookie validation
            repo.loginWithPassword(record.key, "alice", "secret123")
            assertTrue(repo.sources.value.first { it.key == record.key }.isLoggedIn)
            repo.logout(record.key)
            assertFalse(repo.sources.value.first { it.key == record.key }.isLoggedIn)
            assertTrue(repo.loginWithCookies(record.key, listOf("ok_sess", "42")))
            assertTrue(repo.sources.value.first { it.key == record.key }.isLoggedIn)

            repo.close()
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun builtinMangaDexAndCamelCaseRepoIndexWorkOutOfTheBox() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-venera-builtin-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-venera-builtin-cache-").toFile()
        try {
            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, _, _ ->
                if (url.endsWith("/index.json")) {
                    val body = """
                        [
                          { "name": "CopyManga", "fileName": "copy_manga.js", "version": "1.0.5", "description": "Test camelCase fileName" }
                        ]
                    """.trimIndent()
                    VeneraHttpResponse(200, emptyMap(), body.toByteArray(Charsets.UTF_8))
                } else {
                    VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }
            val repo = VeneraSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            // Fresh install ships with zero hardcoded third-party repo URLs and zero built-in sources
            assertTrue(repo.repoUrls.value.isEmpty())
            assertTrue(repo.sources.value.isEmpty())

            val customIndexUrl = "https://example.invalid/comic-sources/index.json"
            val entries = repo.fetchRepoIndex(customIndexUrl)
            assertEquals(1, entries.size)
            assertEquals("CopyManga", entries[0].name)
            assertTrue(entries[0].resolvedScriptUrl.endsWith("/copy_manga.js"))

            repo.seedBuiltinSourcesIfNeeded()
            assertTrue(repo.sources.value.isEmpty())

            repo.close()
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun jmFireAndForgetInitAndDailyCheckInRejectionsDoNotPoisonRuntime() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-venera-jm-guard-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-venera-jm-guard-cache-").toFile()
        try {
            val jmLikeScript = """
                class JM extends ComicSource {
                    name = "禁漫天堂"
                    key = "jm"
                    version = "1.4.0"
                    minAppVersion = "1.5.0"
                    static jmVersion = "1.7.5"
                    static fallbackServers = ["www.cdntwice.org", "www.cdnsha.org"]
                    get baseUrl() {
                        let idx = parseInt(this.loadSetting("apiDomain")) - 1;
                        return "https://" + JM.apiDomains[idx];
                    }
                    overwriteApiDomains(domains) {
                        if (domains.length !== 0) JM.apiDomains = domains;
                    }
                    async refreshApiDomains(showDialog) {
                        this.overwriteApiDomains(["www.cdnutc.club", "www.cdnutc.cc", "www.cdngwc.net", "www.cdngwc.club"]);
                    }
                    async refreshImgUrl(showMessage) {
                        const res = await Network.get(this.baseUrl + "/setting?app_img_shunt=1", {});
                        if (res.status !== 200) throw "Invalid Status Code: " + res.status;
                    }
                    async dailyCheckIn(isTask = false) {
                        const res = await Network.get(this.baseUrl + "/daily?user_id=1", {});
                        if (res.status !== 200) throw "Invalid Status Code: " + res.status;
                    }
                    async init() {
                        await this.refreshApiDomains(false);
                        this.refreshImgUrl(false); // unawaited fire-and-forget like upstream jm.js!
                    }
                    getApiHeaders() {
                        if (this.loadSetting("dailyCheckInTask")) {
                            this.dailyCheckIn(true); // unawaited fire-and-forget like upstream jm.js!
                        }
                        return { "tokenparam": "1," + JM.jmVersion };
                    }
                    explore = [{
                        title: "禁漫天堂",
                        type: "multiPartPage",
                        load: async (page) => {
                            const res = await Network.get(this.baseUrl + "/promote?page=0", this.getApiHeaders());
                            if (res.status !== 200) throw "Invalid Status Code: " + res.status;
                            const arr = JSON.parse(res.body);
                            return [{ title: "推荐", comics: arr.map(c => new Comic(c)) }];
                        }
                    }]
                    category = {
                        title: "禁漫天堂",
                        parts: [{
                            name: "成人A漫",
                            type: "fixed",
                            categories: ["最新A漫", "同人"],
                            itemType: "category",
                            categoryParams: ["0", "doujin"]
                        }]
                    }
                    categoryComics = {
                        load: async (category, param, options, page) => ({ comics: [], maxPage: 1 })
                    }
                    settings = {
                        apiDomain: { title: "Api Domain", type: "select", options: [{ value: "1" }, { value: "2" }], default: "1" },
                        dailyCheckInTask: { title: "Daily Check-in Task", type: "switch", default: true }
                    }
                }
            """.trimIndent()

            val mockHttp: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, headers, _ ->
                when {
                    // Simulate background setting/daily returning HTTP 500 (previously caused unhandled rejection poisoning!)
                    url.contains("/setting") || url.contains("/daily") ->
                        VeneraHttpResponse(500, emptyMap(), ByteArray(0))
                    // Simulate first domain returning HTTP 500 on /promote, second domain returning HTTP 200!
                    url.contains("www.cdngwc.net/promote") ->
                        VeneraHttpResponse(500, emptyMap(), ByteArray(0))
                    url.contains("www.cdngwc.club/promote") -> {
                        assertTrue(headers["tokenparam"]?.endsWith(",2.0.16") == true)
                        val body = """[{"id":"422866","title":"测试漫画","subtitle":"作者","cover":"https://img/1.jpg"}]"""
                        VeneraHttpResponse(200, emptyMap(), body.toByteArray(Charsets.UTF_8))
                    }
                    else -> VeneraHttpResponse(500, emptyMap(), ByteArray(0))
                }
            }

            val repo = VeneraSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockHttp)
            val rec = repo.installFromScript(jmLikeScript)
            assertEquals("jm", rec.key)

            val schema = repo.getCategorySchema("jm")
            assertTrue("JM category schema must not be poisoned by init refreshImgUrl 500", schema.supportsCategory)
            assertEquals(1, schema.parts.size)
            assertEquals(2, schema.parts[0].items.size)

            val explore = repo.loadExplore("jm", 0, page = 1)
            assertEquals("JM explore must survive dailyCheckIn(true) 500 and failover to live domain", null, explore.error)
            assertEquals(1, explore.comics.size)
            assertEquals("测试漫画", explore.comics[0].title)

            repo.close()
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun nhentaiMixedExploreFormat_unwrapsSectionsAndNestedArraysWithoutEmptyIds() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-venera-nhentai-mixed-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-venera-nhentai-mixed-cache-").toFile()
        try {
            val mixedScript = """
                class NhentaiLike extends ComicSource {
                    name = "nhentai"
                    key = "nhentai"
                    version = "1.1.0"
                    minAppVersion = "1.0.0"
                    explore = [{
                        title: "nhentai",
                        type: "mixed",
                        load: async (page) => {
                            const p = page || 1;
                            const data = [];
                            if (p === 1) {
                                data.push({
                                    title: "Popular Now",
                                    comics: [
                                        new Comic({ id: "500001", title: "Popular One", cover: "https://t3/1.jpg" }),
                                        new Comic({ id: "500002", title: "Popular Two", cover: "https://t3/2.jpg" })
                                    ]
                                });
                                data.push({
                                    title: "New Uploads",
                                    comics: [
                                        new Comic({ id: "500002", title: "Dup Should Dedupe", cover: "https://t3/2.jpg" }),
                                        new Comic({ id: "500003", title: "Latest Three", cover: "https://t3/3.jpg" })
                                    ]
                                });
                            } else {
                                data.push([
                                    new Comic({ id: "500010", title: "Page2 Item", cover: "https://t3/10.jpg" }),
                                    new Comic({ id: "", title: "Broken Empty Id", cover: "" })
                                ]);
                            }
                            return { data, maxPage: 420 };
                        }
                    }]
                }
            """.trimIndent()

            val repo = VeneraSourceRepository(tmpRoot, tmpCache)
            repo.installFromScript(mixedScript)

            val page1 = repo.loadExplore("nhentai", 0, page = 1)
            assertEquals(null, page1.error)
            assertEquals(420, page1.maxPage)
            assertEquals(listOf("500001", "500002", "500003"), page1.comics.map { it.id })

            val page2 = repo.loadExplore("nhentai", 0, page = 2)
            assertEquals(null, page2.error)
            assertEquals(420, page2.maxPage)
            assertEquals(listOf("500010"), page2.comics.map { it.id })

            repo.close()
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun searchOptionList_leadingDashEmptyValue_multiSelectJson_dropdownNull_andLoadNextCursor() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-venera-search-opts-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-venera-search-opts-cache-").toFile()
        try {
            val script = """
                class SearchOptsTestSource extends ComicSource {
                    name = "SearchOptsTest"
                    key = "search_opts_test"
                    version = "1.0.0"
                    minAppVersion = "1.0.0"
                    search = {
                        optionList: [
                            {
                                label: "Sort",
                                type: "select",
                                options: ["-Recent", "popular-Popular"]
                            },
                            {
                                label: "Categories",
                                type: "multi-select",
                                options: ["doujinshi-Doujinshi", "manga-Manga"]
                            },
                            {
                                label: "MinRating",
                                type: "dropdown",
                                options: ["2-2 stars", "3-3 stars"]
                            },
                            {
                                label: "PresetMulti",
                                type: "multi-select",
                                options: ["zh-Chinese", "en-English"],
                                default: ["zh"]
                            }
                        ],
                        loadNext: async (keyword, options, next) => {
                            if (options[0] !== "") {
                                throw new Error("Expected empty string for -Recent, got: " + JSON.stringify(options[0]));
                            }
                            const cats = JSON.parse(options[1]);
                            if (!Array.isArray(cats) || cats.length !== 0) {
                                throw new Error("Expected empty JSON array for multi-select, got: " + JSON.stringify(options[1]));
                            }
                            if (options[2] !== null) {
                                throw new Error("Expected null for dropdown without default, got: " + JSON.stringify(options[2]));
                            }
                            const preset = JSON.parse(options[3]);
                            if (!Array.isArray(preset) || preset.length !== 1 || preset[0] !== "zh") {
                                throw new Error("Expected preset multi-select [\"zh\"], got: " + JSON.stringify(options[3]));
                            }
                            if (!next) {
                                return {
                                    comics: [new Comic({ id: "c1", title: keyword + " Page 1", cover: "https://img/1.jpg" })],
                                    next: "cursor_page_2"
                                };
                            }
                            if (next === "cursor_page_2") {
                                return {
                                    comics: [new Comic({ id: "c2", title: keyword + " Page 2", cover: "https://img/2.jpg" })],
                                    next: null
                                };
                            }
                            return { comics: [], next: null };
                        }
                    }
                }
            """.trimIndent()

            val repo = VeneraSourceRepository(tmpRoot, tmpCache)
            val rec = repo.installFromScript(script)

            assertEquals("", rec.searchOptions[0].options[0].value)
            assertEquals("Recent", rec.searchOptions[0].options[0].text)
            assertEquals("[]", rec.searchOptions[1].defaultValue)
            assertEquals(null, rec.searchOptions[2].defaultValue)
            assertEquals("[\"zh\"]", rec.searchOptions[3].defaultValue)

            val page1 = repo.searchSource("search_opts_test", "pvz", page = 1)
            assertEquals(null, page1.error)
            assertEquals(listOf("c1"), page1.comics.map { it.id })
            assertEquals("cursor_page_2", page1.nextToken)

            val page2 = repo.searchSource("search_opts_test", "pvz", page = 2, nextToken = page1.nextToken)
            assertEquals(null, page2.error)
            assertEquals(listOf("c2"), page2.comics.map { it.id })
            assertEquals(null, page2.nextToken)

            repo.close()
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }

    @Test
    fun syncInitFireAndForgetFetch_andSearch404RefreshRetry_workGenerically() = runBlocking {
        val tmpRoot = Files.createTempDirectory("squartor-venera-init-404-").toFile()
        val tmpCache = Files.createTempDirectory("squartor-venera-init-404-cache-").toFile()
        try {
            var discoveryCalls = 0
            val script = """
                class DynamicEndpointSource extends ComicSource {
                    name = "Dynamic Search Mock"
                    key = "dyn_search_mock"
                    version = "1.0.0"
                    minAppVersion = "1.6.0"
                    static searchPath = "/api/v1/old_stale_search"

                    init() {
                        // Fire-and-forget async discovery called inside synchronous init()
                        this.refreshSearchApi();
                    }

                    async refreshSearchApi() {
                        const res = await fetch("https://mock.dyn.test/discover");
                        if (res.status === 200) {
                            const txt = await res.text();
                            const m = txt.match(/endpoint="([^"]+)"/);
                            if (m && m[1]) {
                                DynamicEndpointSource.searchPath = m[1];
                            }
                        }
                    }

                    search = {
                        load: async (keyword, options, page) => {
                            const res = await Network.get(
                                "https://mock.dyn.test" + DynamicEndpointSource.searchPath + "?q=" + encodeURIComponent(keyword),
                                {}
                            );
                            if (res.status !== 200) {
                                throw "Invalid status code: " + res.status;
                            }
                            const data = JSON.parse(res.body);
                            return {
                                comics: data.items.map(i => new Comic({ id: i.id, title: i.title, cover: "" })),
                                maxPage: 1
                            };
                        }
                    }
                }
            """.trimIndent()

            val mockExec: (String, String, Map<String, String>, ByteArray?) -> VeneraHttpResponse = { _, url, _, _ ->
                when {
                    url.endsWith("/discover") -> {
                        discoveryCalls++
                        // First call simulates initial endpoint v2; second call simulates rotated endpoint v3.
                        val ep = if (discoveryCalls == 1) "/api/v2/live_search" else "/api/v3/rotated_search"
                        VeneraHttpResponse(200, mapOf("content-type" to "text/html"), """<html>endpoint="$ep"</html>""".toByteArray())
                    }
                    url.contains("/api/v2/live_search") && discoveryCalls == 1 -> {
                        // First search right after sync init() must hit /api/v2/live_search (NOT /api/v1/old_stale_search!)
                        VeneraHttpResponse(200, mapOf("content-type" to "application/json"), """{"items":[{"id":"ok1","title":"Hit V2"}]}""".toByteArray())
                    }
                    url.contains("/api/v2/live_search") -> {
                        // Endpoint rotated mid-session -> returns 404, triggering automatic refreshSearchApi() + retry!
                        VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                    }
                    url.contains("/api/v3/rotated_search") -> {
                        VeneraHttpResponse(200, mapOf("content-type" to "application/json"), """{"items":[{"id":"ok2","title":"Hit V3"}]}""".toByteArray())
                    }
                    else -> VeneraHttpResponse(404, emptyMap(), ByteArray(0))
                }
            }

            val repo = VeneraSourceRepository(tmpRoot, tmpCache, customHttpExecutor = mockExec)
            repo.installFromScript(script)

            val r1 = repo.searchSource("dyn_search_mock", "test", page = 1)
            assertEquals("Sync init() fire-and-forget fetch must settle before first search", null, r1.error)
            assertEquals(listOf("ok1"), r1.comics.map { it.id })

            // Simulate mid-session rotation: force v2 to start returning 404 by bumping discoveryCalls
            discoveryCalls = 1
            val r2 = repo.searchSource("dyn_search_mock", "test2", page = 1)
            // First hit still succeeds at v2 when discoveryCalls==1; bump to 2 to simulate v2 returning 404:
            assertEquals(null, r2.error)
            discoveryCalls = 2
            val r3 = repo.searchSource("dyn_search_mock", "test3", page = 1)
            assertEquals("HTTP 404 must auto-invoke declared refreshSearchApi() and retry once", null, r3.error)
            assertEquals(listOf("ok2"), r3.comics.map { it.id })

            repo.close()
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }
}
