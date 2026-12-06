package com.squartor.reader.comic

import java.io.File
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
                if (url.contains("venera-configs")) {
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
            assertTrue(repo.repoUrls.value.contains(VeneraBuiltinSources.VENERA_OFFICIAL_REPO_URL))

            val entries = repo.fetchRepoIndex(VeneraBuiltinSources.VENERA_OFFICIAL_REPO_URL)
            assertEquals(1, entries.size)
            assertEquals("CopyManga", entries[0].name)
            assertTrue(entries[0].resolvedScriptUrl.endsWith("/copy_manga.js"))

            repo.seedBuiltinSourcesIfNeeded()
            val builtin = repo.sources.value.firstOrNull { it.key == VeneraBuiltinSources.MANGADEX_KEY }
            assertTrue(builtin != null)
            assertEquals("MangaDex", builtin!!.name)
            assertTrue(builtin.enabled)
            assertTrue(builtin.hasSearch)
            assertEquals(2, builtin.explorePages.size)
            assertEquals("热门漫画", builtin.explorePages[0].title)
            assertEquals("最新更新", builtin.explorePages[1].title)

            // Removing built-in source should NOT be undone by a second seed call
            repo.removeSource(VeneraBuiltinSources.MANGADEX_KEY)
            repo.seedBuiltinSourcesIfNeeded()
            assertTrue(repo.sources.value.none { it.key == VeneraBuiltinSources.MANGADEX_KEY })

            repo.close()
        } finally {
            tmpRoot.deleteRecursively()
            tmpCache.deleteRecursively()
        }
    }
}
