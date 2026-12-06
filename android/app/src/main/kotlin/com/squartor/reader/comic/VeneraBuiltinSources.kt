package com.squartor.reader.comic

/**
 * Official open-catalog defaults for SQuartor's Venera-compatible source manager:
 * - [VENERA_OFFICIAL_REPO_URL]: Venera's official open-source `venera-configs` index (`index.json`),
 *   giving users the exact same one-tap source catalog experience as Venera out of the box.
 * - [MANGADEX_BUILTIN_SCRIPT]: Built-in MangaDex source backed exclusively by MangaDex's official
 *   public REST API (`https://api.mangadex.org`), ready immediately on first launch with zero setup.
 */
object VeneraBuiltinSources {
    const val VENERA_OFFICIAL_REPO_URL: String =
        "https://cdn.jsdelivr.net/gh/venera-app/venera-configs@main/index.json"

    const val MANGADEX_KEY: String = "mangadex"

    val MANGADEX_BUILTIN_SCRIPT: String = """
        class MangaDexBuiltinSource extends ComicSource {
            name = "MangaDex"
            key = "mangadex"
            version = "1.1.0"
            minAppVersion = "1.0.0"
            url = ""

            _headers = {
                "Accept": "application/json",
                "User-Agent": "SQuartor-Reader/1.1"
            }

            _pickTitle(attr) {
                const t = (attr && attr.title) || {};
                const alt = (attr && attr.altTitles) || [];
                const pick = (obj, keys) => {
                    for (const k of keys) {
                        if (obj && typeof obj[k] === "string" && obj[k].trim()) return obj[k].trim();
                    }
                    return "";
                };
                const pref = ["zh", "zh-hk", "zh-ro"];
                let hit = pick(t, pref);
                if (hit) return hit;
                for (const a of alt) {
                    hit = pick(a, pref);
                    if (hit) return hit;
                }
                hit = pick(t, ["ja", "ja-ro", "en"]);
                if (hit) return hit;
                const firstKey = Object.keys(t)[0];
                return firstKey ? String(t[firstKey]) : "未命名漫画";
            }

            _pickDesc(attr) {
                const d = (attr && attr.description) || {};
                for (const k of ["zh", "zh-hk", "en", "ja"]) {
                    if (typeof d[k] === "string" && d[k].trim()) return d[k].trim();
                }
                const firstKey = Object.keys(d)[0];
                return firstKey ? String(d[firstKey]) : "";
            }

            _buildCover(mangaId, rels) {
                if (!Array.isArray(rels)) return "";
                const cov = rels.find(r => r && r.type === "cover_art" && r.attributes && r.attributes.fileName);
                if (!cov) return "";
                return "https://uploads.mangadex.org/covers/" + mangaId + "/" + cov.attributes.fileName + ".256.jpg";
            }

            _pickAuthor(rels) {
                if (!Array.isArray(rels)) return "";
                const a = rels.find(r => r && (r.type === "author" || r.type === "artist") && r.attributes && r.attributes.name);
                return a ? String(a.attributes.name) : "";
            }

            settings = {
                chapterLang: {
                    title: "优先章节语言",
                    type: "select",
                    options: [
                        { value: "zh", text: "中文优先" },
                        { value: "all", text: "全部语言" },
                        { value: "ja", text: "日文" },
                        { value: "en", text: "英文" }
                    ],
                    default: "zh"
                },
                imageQuality: {
                    title: "图片画质",
                    type: "select",
                    options: [
                        { value: "data", text: "原图" },
                        { value: "data-saver", text: "省流" }
                    ],
                    default: "data"
                }
            }

            _parseMangaList(json, limit) {
                const list = Array.isArray(json.data) ? json.data : [];
                const total = Number(json.total || list.length);
                const maxPage = Math.max(1, Math.ceil(total / limit));
                const comics = list.map(item => {
                    const attr = item.attributes || {};
                    const rels = item.relationships || [];
                    const tags = Array.isArray(attr.tags)
                        ? attr.tags.map(tg => {
                            const nm = (tg.attributes && tg.attributes.name) || {};
                            return nm.zh || nm["zh-hk"] || nm.en || "";
                        }).filter(Boolean).slice(0, 5)
                        : [];
                    return new Comic({
                        id: String(item.id || ""),
                        title: this._pickTitle(attr),
                        subtitle: this._pickAuthor(rels),
                        cover: this._buildCover(item.id, rels),
                        tags: tags
                    });
                });
                return { comics, maxPage };
            }

            explore = [
                {
                    title: "热门漫画",
                    type: "multiPageComicList",
                    load: async (page) => {
                        const limit = 24;
                        const offset = Math.max(0, (Number(page || 1) - 1) * limit);
                        const url = "https://api.mangadex.org/manga?limit=" + limit
                            + "&offset=" + offset
                            + "&includes[]=cover_art&includes[]=author"
                            + "&order[followedCount]=desc"
                            + "&contentRating[]=safe&contentRating[]=suggestive"
                            + "&hasAvailableChapters=true";
                        const res = await Network.get(url, this._headers);
                        if (res.status < 200 || res.status >= 300) {
                            throw new Error("MangaDex API HTTP " + res.status);
                        }
                        return this._parseMangaList(JSON.parse(res.body || "{}"), limit);
                    }
                },
                {
                    title: "最新更新",
                    type: "multiPageComicList",
                    load: async (page) => {
                        const limit = 24;
                        const offset = Math.max(0, (Number(page || 1) - 1) * limit);
                        const url = "https://api.mangadex.org/manga?limit=" + limit
                            + "&offset=" + offset
                            + "&includes[]=cover_art&includes[]=author"
                            + "&order[latestUploadedChapter]=desc"
                            + "&contentRating[]=safe&contentRating[]=suggestive"
                            + "&hasAvailableChapters=true";
                        const res = await Network.get(url, this._headers);
                        if (res.status < 200 || res.status >= 300) {
                            throw new Error("MangaDex API HTTP " + res.status);
                        }
                        return this._parseMangaList(JSON.parse(res.body || "{}"), limit);
                    }
                }
            ]

            search = {
                optionList: [
                    {
                        type: "select",
                        label: "排序",
                        options: ["relevance-相关度", "followedCount-热度", "latestUploadedChapter-最新更新"],
                        default: "relevance"
                    }
                ],
                load: async (keyword, options, page) => {
                    const limit = 24;
                    const offset = Math.max(0, (Number(page || 1) - 1) * limit);
                    const sortKey = (options && options[0]) ? String(options[0]) : "relevance";
                    const q = encodeURIComponent(String(keyword || "").trim());
                    const url = "https://api.mangadex.org/manga?title=" + q
                        + "&limit=" + limit
                        + "&offset=" + offset
                        + "&includes[]=cover_art&includes[]=author"
                        + "&order[" + encodeURIComponent(sortKey) + "]=desc"
                        + "&contentRating[]=safe&contentRating[]=suggestive";
                    const res = await Network.get(url, this._headers);
                    if (res.status < 200 || res.status >= 300) {
                        throw new Error("MangaDex API HTTP " + res.status);
                    }
                    return this._parseMangaList(JSON.parse(res.body || "{}"), limit);
                }
            }

            comic = {
                loadInfo: async (id) => {
                    const infoUrl = "https://api.mangadex.org/manga/" + encodeURIComponent(id)
                        + "?includes[]=cover_art&includes[]=author&includes[]=artist";
                    const res = await Network.get(infoUrl, this._headers);
                    if (res.status < 200 || res.status >= 300) {
                        throw new Error("获取漫画详情失败 (HTTP " + res.status + ")");
                    }
                    const infoJson = JSON.parse(res.body || "{}");
                    const item = infoJson.data || {};
                    const attr = item.attributes || {};
                    const rels = item.relationships || [];

                    const prefLang = this.loadSetting("chapterLang") || "zh";
                    let langQuery = "";
                    if (prefLang === "zh") {
                        langQuery = "&translatedLanguage[]=zh&translatedLanguage[]=zh-hk";
                    } else if (prefLang === "ja") {
                        langQuery = "&translatedLanguage[]=ja";
                    } else if (prefLang === "en") {
                        langQuery = "&translatedLanguage[]=en";
                    }
                    const buildFeedUrl = (lq) => "https://api.mangadex.org/manga/" + encodeURIComponent(id)
                        + "/feed?limit=200&order[volume]=asc&order[chapter]=asc"
                        + "&contentRating[]=safe&contentRating[]=suggestive&includeEmptyPages=0" + lq;

                    let feedRes = await Network.get(buildFeedUrl(langQuery), this._headers);
                    let feedJson = feedRes.status >= 200 && feedRes.status < 300 ? JSON.parse(feedRes.body || "{}") : {};
                    let feedData = Array.isArray(feedJson.data) ? feedJson.data : [];
                    if (feedData.length === 0 && langQuery) {
                        feedRes = await Network.get(buildFeedUrl(""), this._headers);
                        feedJson = feedRes.status >= 200 && feedRes.status < 300 ? JSON.parse(feedRes.body || "{}") : {};
                        feedData = Array.isArray(feedJson.data) ? feedJson.data : [];
                    }

                    const chapters = new Map();
                    feedData.forEach((ch, idx) => {
                        const ca = ch.attributes || {};
                        if (ca.externalUrl) return;
                        const chNum = ca.chapter ? ("第 " + ca.chapter + " 话") : ("章节 " + (idx + 1));
                        const chTitle = ca.title ? (chNum + " · " + ca.title) : chNum;
                        const langTag = ca.translatedLanguage ? (" [" + ca.translatedLanguage + "]") : "";
                        chapters.set(String(ch.id), chTitle + langTag);
                    });

                    const tagList = Array.isArray(attr.tags)
                        ? attr.tags.map(tg => {
                            const nm = (tg.attributes && tg.attributes.name) || {};
                            return nm.zh || nm["zh-hk"] || nm.en || "";
                        }).filter(Boolean).slice(0, 8)
                        : [];

                    return new ComicDetails({
                        title: this._pickTitle(attr),
                        subtitle: this._pickAuthor(rels),
                        cover: this._buildCover(id, rels),
                        description: this._pickDesc(attr),
                        updateTime: attr.updatedAt ? String(attr.updatedAt).slice(0, 10) : "",
                        tags: tagList.length ? { "标签": tagList } : {},
                        chapters: chapters
                    });
                },
                loadEp: async (comicId, epId) => {
                    const res = await Network.get(
                        "https://api.mangadex.org/at-home/server/" + encodeURIComponent(epId),
                        this._headers
                    );
                    if (res.status < 200 || res.status >= 300) {
                        throw new Error("获取章节页面失败 (HTTP " + res.status + ")");
                    }
                    const json = JSON.parse(res.body || "{}");
                    const baseUrl = json.baseUrl || "https://uploads.mangadex.org";
                    const ch = json.chapter || {};
                    const hash = ch.hash || "";
                    const quality = this.loadSetting("imageQuality") || "data";
                    const files = (quality === "data-saver" && Array.isArray(ch.dataSaver) && ch.dataSaver.length > 0)
                        ? ch.dataSaver
                        : (Array.isArray(ch.data) ? ch.data : []);
                    const pathMode = (quality === "data-saver" && files === ch.dataSaver) ? "data-saver" : "data";
                    const images = files.map(f => baseUrl + "/" + pathMode + "/" + hash + "/" + f);
                    return { images };
                },
                onImageLoad: (url) => ({
                    url: url,
                    headers: { "Referer": "https://mangadex.org/" }
                }),
                onThumbnailLoad: (url) => ({
                    url: url,
                    headers: { "Referer": "https://mangadex.org/" }
                })
            }
        }
    """.trimIndent()
}
