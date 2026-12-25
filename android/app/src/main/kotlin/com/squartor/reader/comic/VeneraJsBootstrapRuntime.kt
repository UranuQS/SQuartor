package com.squartor.reader.comic

internal const val VeneraJsBootstrapRuntimePart2: String = """

    const _isCopyMangaSource = (src) => {
        const k = String((src && src.key) || "").toLowerCase();
        const n = String((src && src.name) || "").toLowerCase();
        return k.includes("copy") || n.includes("拷贝") || n.includes("拷貝");
    };

    const _resetCopyMangaDevice = (src) => {
        if (!src) return;
        if (typeof src.clearDeviceInfo === "function") {
            try { src.clearDeviceInfo(); } catch (_) {}
        }
        if (typeof src.deleteData === "function") {
            try {
                src.deleteData("_deviceinfo");
                src.deleteData("_device");
                src.deleteData("_pseudoid");
            } catch (_) {}
        }
    };

    const _withJmDomainFailover = async (src, runFn, isEmptyResult) => {
        if (!_isJmSource(src)) {
            if (!_isCopyMangaSource(src)) return await runFn();
            let lastCopyErr = null;
            for (let attempt = 0; attempt < 3; attempt++) {
                try {
                    return await runFn();
                } catch (err) {
                    lastCopyErr = err;
                    const msg = String(err && err.message ? err.message : err || "");
                    if (msg.includes("210") && attempt < 2) {
                        _resetCopyMangaDevice(src);
                        await _async({ method: "delay", time: 700 + attempt * 500 });
                        continue;
                    }
                    throw err;
                }
            }
            throw lastCopyErr;
        }
        await _ensureJmDomains(src);
        const ctor = src && src.constructor;
        const domains = _mergeJmLiveDomains(ctor);
        if (domains.length === 0) {
            return await runFn();
        }
        let lastErr = null;
        let lastVal = null;
        for (let attempt = 0; attempt < domains.length; attempt++) {
            const curDom = _activeJmDomain(src, ctor);
            try {
                const val = await runFn();
                if (typeof isEmptyResult === "function" && isEmptyResult(val) && attempt < domains.length - 1) {
                    lastVal = val;
                } else {
                    if (curDom) {
                        _jmLastGoodDomain = curDom;
                        _jmFailCounts.set(curDom, 0);
                    }
                    if (attempt > 0 && typeof src.refreshImgUrl === "function") {
                        try { await src.refreshImgUrl(false); } catch (_) {}
                    }
                    return val;
                }
            } catch (err) {
                lastErr = err;
                if (curDom) {
                    _jmFailCounts.set(curDom, (_jmFailCounts.get(curDom) || 0) + 1);
                }
            }
            const head = ctor.apiDomains.shift();
            if (head != null) ctor.apiDomains.push(head);
        }
        if (lastVal != null) return lastVal;
        // All cached domains failed: silently refresh JM API domains (showConfirmDialog = false so
        // overwriteApiDomains actually executes!) and retry newly discovered live domains.
        if (typeof src.refreshApiDomains === "function") {
            try {
                await src.refreshApiDomains(false);
                const refreshed = _mergeJmLiveDomains(ctor);
                for (let attempt = 0; attempt < refreshed.length; attempt++) {
                    try {
                        const val = await runFn();
                        if (typeof isEmptyResult === "function" && isEmptyResult(val) && attempt < refreshed.length - 1) {
                            lastVal = val;
                        } else {
                            if (typeof src.refreshImgUrl === "function") {
                                try { await src.refreshImgUrl(false); } catch (_) {}
                            }
                            return val;
                        }
                    } catch (err) {
                        lastErr = err;
                    }
                    const head = ctor.apiDomains.shift();
                    if (head != null) ctor.apiDomains.push(head);
                }
                if (lastVal != null) return lastVal;
            } catch (_) {}
        }
        throw lastErr || new Error("JM API failed across all domains");
    };

    const _sqExploreNextTokens = new Map();
    const _sqCategoryNextTokens = new Map();

    globalThis.__sqLoadExplore = async function(sourceKey, exploreIndex, page, nextToken) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !Array.isArray(src.explore) || exploreIndex < 0 || exploreIndex >= src.explore.length) {
            throw new Error("Source explore page not found: " + sourceKey + "[" + exploreIndex + "]");
        }
        const ep = src.explore[exploreIndex];
        const pageNum = Math.max(1, Number(page) || 1);
        let res;
        if (ep && typeof ep.load === "function") {
            res = await _withJmDomainFailover(src, () => ep.load.call(src, pageNum));
        } else if (ep && typeof ep.loadNext === "function") {
            const cursorKey = String(sourceKey) + "::" + String(exploreIndex);
            let pageMap = _sqExploreNextTokens.get(cursorKey);
            if (!pageMap) {
                pageMap = new Map();
                _sqExploreNextTokens.set(cursorKey, pageMap);
            }
            if (pageNum <= 1) {
                pageMap.clear();
            }
            const cursor = nextToken != null && String(nextToken).trim() !== ""
                ? String(nextToken)
                : (pageNum <= 1 ? null : (pageMap.get(pageNum) ?? null));
            res = await _withJmDomainFailover(src, () => ep.loadNext.call(src, cursor));
            if (res && res.next != null && String(res.next).trim() !== "") {
                pageMap.set(pageNum + 1, String(res.next));
            }
        } else {
            throw new Error("Explore page load() not implemented");
        }
        const out = [];
        let maxPage = null;
        if (res) {
            const parseMaxPage = (raw) => {
                if (raw == null) return null;
                const parsed = Number(raw);
                return Number.isFinite(parsed) && parsed > 0 ? parsed : null;
            };
            const collectEntry = (entry) => {
                if (!entry) return;
                if (Array.isArray(entry)) {
                    for (const c of entry) {
                        collectEntry(c);
                    }
                } else if (typeof entry === "object" && Array.isArray(entry.comics)) {
                    for (const c of entry.comics) {
                        const norm = _normalizeComic(c);
                        if (norm && norm.id) out.push(norm);
                    }
                } else if (typeof entry === "object" && entry.id != null && String(entry.id).trim() !== "") {
                    const norm = _normalizeComic(entry);
                    if (norm && norm.id) out.push(norm);
                }
            };
            if (Array.isArray(res.comics)) {
                for (const c of res.comics) {
                    const norm = _normalizeComic(c);
                    if (norm && norm.id) out.push(norm);
                }
                maxPage = parseMaxPage(res.maxPage);
            } else if (Array.isArray(res.data)) {
                // type: "mixed" (e.g. nhentai): { data: [{ title, comics: [...] }, ...] | [Comic[], ...], maxPage }
                maxPage = parseMaxPage(res.maxPage) || 1;
                for (const part of res.data) {
                    collectEntry(part);
                }
            } else if (Array.isArray(res)) {
                // multiPartPage: [{ title, comics: [...] }, ...] or direct Comic[]
                maxPage = 1;
                for (const part of res) {
                    collectEntry(part);
                }
            } else if (res instanceof Map || typeof res === "object") {
                // singlePageWithMultiPart: { "Part A": [Comic, ...], ... }
                maxPage = parseMaxPage(res.maxPage) || 1;
                for (const [, val] of _mapOrObjToEntries(res)) {
                    if (Array.isArray(val)) {
                        for (const c of val) {
                            collectEntry(c);
                        }
                    }
                }
            }
        }
        // Deduplicate by comic id while preserving order; reject empty-id wrapper objects so
        // section headers or malformed entries can never leak into LazyGrid keys.
        const seen = new Set();
        const deduped = [];
        for (const item of out) {
            const k = (item.id || "").trim();
            if (!k || seen.has(k)) continue;
            seen.add(k);
            deduped.push(item);
        }
        const nextStr = res && res.next != null && String(res.next).trim() !== "" ? String(res.next) : null;
        if (maxPage == null && nextStr != null) {
            maxPage = pageNum + 1;
        }
        return JSON.stringify({
            comics: deduped,
            maxPage: maxPage,
            nextToken: nextStr,
        });
    };

    globalThis.__sqLoadComments = async function(sourceKey, comicId, subId, page, replyTo) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.comic || typeof src.comic.loadComments !== "function") {
            return JSON.stringify({ supported: false, comments: [], maxPage: 1 });
        }
        let cleanComicId = String(comicId ?? "");
        const keyLow = String(src.key || "").toLowerCase();
        if ((keyLow === "jm" || keyLow.includes("jmcomic")) && /^jm\d+$/i.test(cleanComicId)) {
            cleanComicId = cleanComicId.substring(2);
        }
        const cleanReplyTo = replyTo != null && String(replyTo).trim() !== "" ? String(replyTo) : null;
        const res = await _withJmDomainFailover(
            src,
            () => src.comic.loadComments.call(src, cleanComicId, subId || null, page || 1, cleanReplyTo)
        );
        const rawList = (res && Array.isArray(res.comments)) ? res.comments : (Array.isArray(res) ? res : []);
        const comments = rawList.map((cm, idx) => {
            if (!cm || typeof cm !== "object") return null;
            return {
                id: String(cm.id ?? ("cm_" + (page || 1) + "_" + idx)),
                userName: String(cm.userName ?? cm.name ?? cm.user ?? "匿名读者"),
                avatar: cm.avatar != null && String(cm.avatar).trim() ? String(cm.avatar) : null,
                content: String(cm.content ?? cm.text ?? "").trim(),
                time: cm.time != null && String(cm.time).trim() ? String(cm.time) : null,
                replyCount: cm.replyCount != null ? Number(cm.replyCount) : null,
                score: cm.score != null ? Number(cm.score) : (cm.likes != null ? Number(cm.likes) : null),
            };
        }).filter(c => c && c.content.length > 0);
        const rawMax = res && res.maxPage != null ? Number(res.maxPage) : null;
        const resolvedMaxPage = rawMax != null && Number.isFinite(rawMax) && rawMax > 0 ? Math.floor(rawMax) : null;
        return JSON.stringify({
            supported: true,
            comments,
            maxPage: resolvedMaxPage,
        });
    };

    async function _runDeclaredRefreshHooks(src, pattern, timeoutMs) {
        if (!src || typeof src !== "object") return false;
        const names = new Set();
        let obj = src;
        while (obj && obj !== Object.prototype && obj !== ComicSource.prototype) {
            for (const k of Object.getOwnPropertyNames(obj)) {
                if (k !== "constructor" && pattern.test(k) && typeof src[k] === "function") {
                    names.add(k);
                }
            }
            obj = Object.getPrototypeOf(obj);
        }
        if (names.size === 0) return false;
        const tasks = [];
        for (const fnName of names) {
            try {
                tasks.push(Promise.resolve().then(() => src[fnName].call(src)).catch(() => {}));
            } catch (_) {}
        }
        try {
            await Promise.race([
                Promise.all(tasks),
                _async({ method: "delay", time: Math.max(500, Number(timeoutMs) || 4500) }),
            ]);
        } catch (_) {}
        return true;
    }

    globalThis.__sqSearch = async function(sourceKey, keyword, optionsJson, page, nextToken) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.search) throw new Error("Source does not support search: " + sourceKey);
        if (src.__sqInitSettledPromise) {
            try {
                await Promise.race([
                    src.__sqInitSettledPromise,
                    _async({ method: "delay", time: 2500 }),
                ]);
            } catch (_) {}
        }
        let options = optionsJson ? JSON.parse(optionsJson) : [];
        if ((!Array.isArray(options) || options.length === 0) && Array.isArray(src.search.optionList)) {
            options = src.search.optionList.map((grp) => {
                if (!grp || typeof grp !== "object") return "";
                const t = String(grp.type ?? "select").toLowerCase();
                if (t === "multi-select") {
                    if (Array.isArray(grp.default)) return JSON.stringify(grp.default.map(String));
                    if (typeof grp.default === "string" && grp.default.trim().startsWith("[")) return grp.default.trim();
                    return "[]";
                }
                if (t === "dropdown") {
                    return grp.default != null ? String(grp.default) : null;
                }
                if (grp.default != null) return String(grp.default);
                const firstRaw = Array.isArray(grp.options) && grp.options.length > 0 ? String(grp.options[0]) : "";
                const idx = firstRaw.indexOf("-");
                return idx >= 0 ? firstRaw.slice(0, idx) : firstRaw;
            });
        }
        const execSearch = async () => {
            if (typeof src.search.load === "function") {
                return await _withJmDomainFailover(src, () => src.search.load.call(src, keyword, options, page));
            } else if (typeof src.search.loadNext === "function") {
                return await _withJmDomainFailover(src, () => src.search.loadNext.call(src, keyword, options, nextToken || null));
            } else {
                throw new Error("Source search.load not implemented");
            }
        };
        let res;
        try {
            res = await execSearch();
        } catch (err) {
            const msg = String(err && err.message ? err.message : err || "");
            if (msg.includes("404")) {
                const refreshed = await _runDeclaredRefreshHooks(src, /^refresh.*(search|api)/i, 4500);
                if (refreshed) {
                    res = await execSearch();
                } else {
                    throw err;
                }
            } else {
                throw err;
            }
        }
        const comics = (res && Array.isArray(res.comics) ? res.comics : [])
            .map(_normalizeComic)
            .filter(Boolean);
        return JSON.stringify({
            comics,
            maxPage: res && res.maxPage != null ? Number(res.maxPage) : null,
            nextToken: res && res.next != null ? String(res.next) : null,
        });
    };

    function _findCategoryPartMatch(src, targetTag, altTag) {
        if (!src || !src.category || !Array.isArray(src.category.parts)) return null;
        if (!src.categoryComics || (typeof src.categoryComics.load !== "function" && typeof src.categoryComics.loadNext !== "function")) return null;
        const cands = [targetTag, altTag]
            .map(s => String(s || "").trim())
            .filter(s => s.length > 0);
        if (cands.length === 0) return null;
        for (const part of src.category.parts) {
            if (!part || typeof part !== "object") continue;
            const cats = Array.isArray(part.categories) ? part.categories : [];
            const itemMap = part.itemType === "category" && part.categoryParams ? part.categoryParams : null;
            for (let i = 0; i < cats.length; i++) {
                const rawLabel = String(cats[i] || "").trim();
                if (!rawLabel) continue;
                const matched = cands.some(c => rawLabel === c || rawLabel.toLowerCase() === c.toLowerCase());
                if (matched) {
                    const paramVal = Array.isArray(itemMap) && i < itemMap.length && itemMap[i] != null
                        ? String(itemMap[i])
                        : (part.categoryParams && !Array.isArray(part.categoryParams) && part.categoryParams[rawLabel] != null
                            ? String(part.categoryParams[rawLabel])
                            : null);
                    return { action: "category", keyword: rawLabel, param: paramVal };
                }
            }
        }
        return null;
    }

    globalThis.__sqResolveTagAction = async function(sourceKey, namespace, tag, altTag) {
        const src = ComicSource.sources[sourceKey];
        const cleanTag = String(tag || "").trim();
        const cleanNs = String(namespace || "").trim();
        if (!src || !cleanTag) {
            return JSON.stringify({ action: "search", keyword: cleanTag, param: null });
        }
        const canLoadCategory = Boolean(src.categoryComics && (typeof src.categoryComics.load === "function" || typeof src.categoryComics.loadNext === "function"));
        if (src.comic && typeof src.comic.onClickTag === "function") {
            try {
                const res = await src.comic.onClickTag.call(src, cleanNs, cleanTag);
                if (res && typeof res === "object") {
                    const act = String(res.action || "search").trim().toLowerCase();
                    const kw = res.keyword != null ? String(res.keyword).trim() : cleanTag;
                    const param = res.param != null ? String(res.param) : null;
                    if (act === "category" && canLoadCategory) {
                        return JSON.stringify({ action: "category", keyword: kw || cleanTag, param });
                    }
                    if (kw) {
                        return JSON.stringify({ action: "search", keyword: kw, param });
                    }
                }
            } catch (_) {}
        }
        const matched = _findCategoryPartMatch(src, cleanTag, altTag);
        if (matched) {
            return JSON.stringify(matched);
        }
        return JSON.stringify({ action: "search", keyword: cleanTag, param: null });
    };

    globalThis.__sqMatchCategoryByName = function(sourceKey, keyword, altKeyword) {
        const src = ComicSource.sources[sourceKey];
        const matched = _findCategoryPartMatch(src, keyword, altKeyword);
        return matched ? JSON.stringify(matched) : "";
    };

    globalThis.__sqLoadCategory = async function(sourceKey, category, param, optionsJson, page, nextToken) {
        const src = ComicSource.sources[sourceKey];
        const hasLoad = Boolean(src && src.categoryComics && typeof src.categoryComics.load === "function");
        const hasLoadNext = Boolean(src && src.categoryComics && typeof src.categoryComics.loadNext === "function");
        if (!hasLoad && !hasLoadNext) {
            throw new Error("Source does not support categoryComics: " + sourceKey);
        }
        let options = [];
        try {
            const parsed = optionsJson ? JSON.parse(optionsJson) : [];
            if (Array.isArray(parsed)) options = parsed;
        } catch (_) {}
        if (options.length === 0 && Array.isArray(src.categoryComics.optionList)) {
            for (const optDef of src.categoryComics.optionList) {
                if (!optDef || typeof optDef !== "object") continue;
                if (Array.isArray(optDef.notShowWhen) && optDef.notShowWhen.includes(category)) {
                    continue;
                }
                if (Array.isArray(optDef.showWhen) && !optDef.showWhen.includes(category)) {
                    continue;
                }
                const arr = Array.isArray(optDef.options) ? optDef.options : [];
                if (arr.length > 0) {
                    const first = String(arr[0] || "");
                    const dashIdx = first.indexOf("-");
                    options.push(dashIdx >= 0 ? first.slice(0, dashIdx) : first);
                } else {
                    options.push("");
                }
            }
        }
        const pageNum = Math.max(1, Number(page) || 1);
        const catStr = String(category || "");
        const paramStr = param != null ? String(param) : null;
        let res;
        if (hasLoad) {
            res = await _withJmDomainFailover(
                src,
                () => src.categoryComics.load.call(src, catStr, paramStr, options, pageNum)
            );
        } else {
            const cursorKey = String(sourceKey) + "::" + catStr + "::" + String(paramStr || "") + "::" + JSON.stringify(options);
            let pageMap = _sqCategoryNextTokens.get(cursorKey);
            if (!pageMap) {
                pageMap = new Map();
                _sqCategoryNextTokens.set(cursorKey, pageMap);
            }
            if (pageNum <= 1) {
                pageMap.clear();
            }
            const cursor = nextToken != null && String(nextToken).trim() !== ""
                ? String(nextToken)
                : (pageNum <= 1 ? null : (pageMap.get(pageNum) ?? null));
            res = await _withJmDomainFailover(
                src,
                () => src.categoryComics.loadNext.call(src, catStr, paramStr, options, cursor)
            );
            if (res && res.next != null && String(res.next).trim() !== "") {
                pageMap.set(pageNum + 1, String(res.next));
            }
        }
        const comics = (res && Array.isArray(res.comics) ? res.comics : [])
            .map(_normalizeComic)
            .filter(Boolean);
        const nextStr = res && res.next != null && String(res.next).trim() !== "" ? String(res.next) : null;
        let maxPage = res && res.maxPage != null ? Number(res.maxPage) : null;
        if (maxPage == null && nextStr != null) {
            maxPage = pageNum + 1;
        }
        return JSON.stringify({
            comics,
            maxPage,
            nextToken: nextStr,
        });
    };

    function _parseOptionEntry(src, raw) {
        const s = String(raw ?? "");
        const dashIdx = s.indexOf("-");
        if (dashIdx >= 0) {
            return {
                value: s.slice(0, dashIdx),
                text: src.translate(s.slice(dashIdx + 1)),
            };
        }
        return { value: s, text: src.translate(s) };
    }

    globalThis.__sqGetCategorySchema = async function(sourceKey) {
        const src = ComicSource.sources[sourceKey];
        if (!src) {
            return JSON.stringify({
                title: "",
                supportsCategory: false,
                parts: [],
                optionGroups: [],
                supportsDedicatedRanking: false,
                rankingOptions: [],
            });
        }
        const canLoadCategory = Boolean(src.categoryComics && (typeof src.categoryComics.load === "function" || typeof src.categoryComics.loadNext === "function"));
        const partsOut = [];
        if (src.category && Array.isArray(src.category.parts)) {
            for (const part of src.category.parts) {
                if (!part || typeof part !== "object") continue;
                const partName = src.translate(String(part.name ?? "")).trim();
                const partItemType = String(part.itemType || "category").trim().toLowerCase();
                const items = [];
                if (part.type === "dynamic" && typeof part.loader === "function") {
                    try {
                        const loaded = await _withJmDomainFailover(src, () => part.loader.call(src));
                        if (Array.isArray(loaded)) {
                            for (const entry of loaded) {
                                if (typeof entry === "string") {
                                    const lbl = entry.trim();
                                    if (lbl) items.push({ label: lbl, displayLabel: src.translate(lbl), param: null, itemType: partItemType });
                                } else if (entry && typeof entry === "object") {
                                    const lbl = String(entry.label ?? entry.title ?? entry.name ?? "").trim();
                                    if (!lbl) continue;
                                    const target = entry.target && typeof entry.target === "object" ? entry.target : null;
                                    const rawParam = target && target.attributes && target.attributes.param != null
                                        ? String(target.attributes.param)
                                        : (entry.param != null ? String(entry.param) : null);
                                    const rawCat = target && target.attributes && target.attributes.category != null
                                        ? String(target.attributes.category)
                                        : lbl;
                                    items.push({
                                        label: rawCat,
                                        displayLabel: src.translate(lbl),
                                        param: rawParam,
                                        itemType: partItemType,
                                    });
                                }
                            }
                        }
                    } catch (_) {}
                } else {
                    const cats = Array.isArray(part.categories) ? part.categories : [];
                    const rawParams = part.categoryParams;
                    for (let i = 0; i < cats.length; i++) {
                        const rawLabel = String(cats[i] ?? "").trim();
                        if (!rawLabel) continue;
                        let paramVal = null;
                        if (Array.isArray(rawParams) && i < rawParams.length && rawParams[i] != null) {
                            paramVal = String(rawParams[i]);
                        } else if (rawParams && !Array.isArray(rawParams) && rawParams[rawLabel] != null) {
                            paramVal = String(rawParams[rawLabel]);
                        }
                        items.push({
                            label: rawLabel,
                            displayLabel: src.translate(rawLabel),
                            param: paramVal,
                            itemType: partItemType,
                        });
                    }
                }
                if (items.length > 0) {
                    partsOut.push({
                        name: partName,
                        itemType: partItemType,
                        items,
                    });
                }
            }
        }
        const optionGroupsOut = [];
        if (src.categoryComics && Array.isArray(src.categoryComics.optionList)) {
            for (const optDef of src.categoryComics.optionList) {
                if (!optDef || typeof optDef !== "object") continue;
                const opts = Array.isArray(optDef.options)
                    ? optDef.options.map((raw) => _parseOptionEntry(src, raw))
                    : [];
                if (opts.length === 0) continue;
                optionGroupsOut.push({
                    options: opts,
                    showWhen: Array.isArray(optDef.showWhen) ? optDef.showWhen.map(String) : [],
                    notShowWhen: Array.isArray(optDef.notShowWhen) ? optDef.notShowWhen.map(String) : [],
                });
            }
        }
        const rankingObj = src.categoryComics && src.categoryComics.ranking && typeof src.categoryComics.ranking === "object"
            ? src.categoryComics.ranking
            : null;
        const supportsDedicatedRanking = Boolean(rankingObj && typeof rankingObj.load === "function");
        const rankingOptions = supportsDedicatedRanking && Array.isArray(rankingObj.options)
            ? rankingObj.options.map((raw) => _parseOptionEntry(src, raw))
            : [];
        return JSON.stringify({
            title: src.category && src.category.title ? src.translate(String(src.category.title)) : String(src.name || ""),
            supportsCategory: canLoadCategory && partsOut.length > 0,
            parts: partsOut,
            optionGroups: optionGroupsOut,
            supportsDedicatedRanking,
            rankingOptions,
        });
    };

    globalThis.__sqLoadRanking = async function(sourceKey, optionValue, page) {
        const src = ComicSource.sources[sourceKey];
        const rankingObj = src && src.categoryComics && src.categoryComics.ranking;
        if (!rankingObj || typeof rankingObj.load !== "function") {
            throw new Error("Source does not support categoryComics.ranking: " + sourceKey);
        }
        const opt = optionValue != null ? String(optionValue) : "";
        const res = await _withJmDomainFailover(
            src,
            () => rankingObj.load.call(src, opt, Number(page) || 1)
        );
        const comics = (res && Array.isArray(res.comics) ? res.comics : [])
            .map(_normalizeComic)
            .filter(Boolean);
        return JSON.stringify({
            comics,
            maxPage: res && res.maxPage != null ? Number(res.maxPage) : null,
            nextToken: res && res.next != null ? String(res.next) : null,
        });
    };

    globalThis.__sqResolveDirectId = function(sourceKey, rawInput) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.comic || typeof src.comic.loadInfo !== "function") return "";
        const trimmed = String(rawInput || "").trim();
        if (!trimmed) return "";
        // 1. URL direct match via comic.link.domains + comic.link.linkToId(url)
        if (/^https?:\/\//i.test(trimmed) && src.comic.link && typeof src.comic.link.linkToId === "function") {
            const domains = Array.isArray(src.comic.link.domains) ? src.comic.link.domains : [];
            const lower = trimmed.toLowerCase();
            const domainOk = domains.length === 0 || domains.some(d => d && lower.includes(String(d).toLowerCase()));
            if (domainOk) {
                try {
                    const parsed = src.comic.link.linkToId.call(src, trimmed);
                    if (parsed != null && String(parsed).trim()) {
                        return String(parsed).trim();
                    }
                } catch (_) {}
            }
        }
        // 2. Regex direct ID match via comic.idMatch (Venera standard)
        const rawMatch = src.comic.idMatch;
        if (rawMatch != null && String(rawMatch).length > 0) {
            try {
                const re = rawMatch instanceof RegExp ? rawMatch : new RegExp(String(rawMatch), "i");
                if (re.test(trimmed)) {
                    const jmPrefix = /^jm(\d+)$/i.exec(trimmed);
                    const keyLow = String(src.key || "").toLowerCase();
                    const nameLow = String(src.name || "").toLowerCase();
                    if (jmPrefix && (keyLow === "jm" || keyLow.includes("jmcomic") || nameLow.includes("禁漫"))) {
                        return jmPrefix[1];
                    }
                    return trimmed;
                }
                const jmPrefix = /^jm(\d+)$/i.exec(trimmed);
                const keyLow = String(src.key || "").toLowerCase();
                const nameLow = String(src.name || "").toLowerCase();
                if (jmPrefix && (keyLow === "jm" || keyLow.includes("jmcomic") || nameLow.includes("禁漫")) && re.test(jmPrefix[1])) {
                    return jmPrefix[1];
                }
            } catch (_) {}
        } else {
            // Fallback for JM / nhentai scripts that omit comic.idMatch
            const keyLow = String(src.key || "").toLowerCase();
            const nameLow = String(src.name || "").toLowerCase();
            const isJm = keyLow === "jm" || keyLow.includes("jmcomic") || nameLow.includes("禁漫");
            const isNh = keyLow === "nhentai" || nameLow.includes("nhentai");
            if (isJm) {
                const m = /^(?:jm)?(\d{3,9})$/i.exec(trimmed);
                if (m) return m[1];
            } else if (isNh) {
                const m = /^(\d{3,7})$/.exec(trimmed);
                if (m) return m[1];
            }
        }
        return "";
    };

    globalThis.__sqLoadInfo = async function(sourceKey, comicId) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.comic || typeof src.comic.loadInfo !== "function") {
            throw new Error("Source comic.loadInfo not implemented");
        }
        const detail = await _withJmDomainFailover(src, () => src.comic.loadInfo.call(src, comicId));
        const tagsObj = {};
        for (const [k, v] of _mapOrObjToEntries(detail && detail.tags)) {
            tagsObj[String(k)] = Array.isArray(v) ? v.map(String) : [String(v)];
        }
        const chapters = [];
        const rawChapters = detail && detail.chapters;
        if (rawChapters) {
            const entries = _mapOrObjToEntries(rawChapters);
            let idx = 0;
            for (const [k, v] of entries) {
                if (v && (v instanceof Map || (typeof v === "object" && !Array.isArray(v)))) {
                    // Grouped chapters: Map<GroupName, Map<epId, epTitle>>
                    for (const [ek, ev] of _mapOrObjToEntries(v)) {
                        chapters.push({ id: String(ek), title: String(ev), index: idx++ });
                    }
                } else {
                    chapters.push({ id: String(k), title: String(v), index: idx++ });
                }
            }
        }
        return JSON.stringify({
            id: comicId,
            title: String((detail && detail.title) || ""),
            subtitle: String((detail && (detail.subtitle ?? detail.subTitle)) || ""),
            cover: String((detail && detail.cover) || ""),
            description: String((detail && detail.description) || ""),
            tags: tagsObj,
            chapters,
            uploader: detail && detail.uploader != null ? String(detail.uploader) : null,
            updateTime: detail && (detail.updateTime ?? detail.uploadTime) != null ? String(detail.updateTime ?? detail.uploadTime) : null,
            stars: detail && detail.stars != null ? Number(detail.stars) : null,
            url: detail && detail.url != null ? String(detail.url) : null,
            subId: detail && detail.subId != null && String(detail.subId).trim() ? String(detail.subId) : null,
        });
    };

    globalThis.__sqLoadEp = async function(sourceKey, comicId, epId) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.comic || typeof src.comic.loadEp !== "function") {
            throw new Error("Source comic.loadEp not implemented");
        }
        let cleanComicId = String(comicId ?? "");
        let cleanEpId = epId != null ? String(epId) : null;
        const keyLow = String(src.key || "").toLowerCase();
        if (keyLow === "jm" || keyLow.includes("jmcomic")) {
            if (/^jm\d+$/i.test(cleanComicId)) cleanComicId = cleanComicId.substring(2);
            if (cleanEpId && /^jm\d+$/i.test(cleanEpId)) cleanEpId = cleanEpId.substring(2);
            if (!cleanEpId) cleanEpId = cleanComicId;
        }
        const res = await _withJmDomainFailover(
            src,
            () => src.comic.loadEp.call(src, cleanComicId, cleanEpId || null),
            (r) => !r || !Array.isArray(r.images) || r.images.length === 0
        );
        const images = (res && Array.isArray(res.images) ? res.images : []).map(String);
        return JSON.stringify({ images });
    };

    globalThis.__sqImageConfig = async function(sourceKey, url, comicId, epId, isThumb) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.comic) return JSON.stringify({ url });
        const fn = isThumb ? src.comic.onThumbnailLoad : src.comic.onImageLoad;
        if (typeof fn !== "function") return JSON.stringify({ url });
        const cfg = await fn.call(src, url, comicId, epId);
        if (!cfg || typeof cfg !== "object") return JSON.stringify({ url });
        let cbId = null;
        if (!isThumb && typeof cfg.onResponse === "function") {
            cbId = "cb_" + (_cbSeq++);
            globalThis.__sqOnResponseCallbacks[cbId] = cfg.onResponse;
            const keys = Object.keys(globalThis.__sqOnResponseCallbacks);
            if (keys.length > 128) delete globalThis.__sqOnResponseCallbacks[keys[0]];
        }
        return JSON.stringify({
            url: cfg.url ? String(cfg.url) : url,
            method: cfg.method ? String(cfg.method).toUpperCase() : "GET",
            headers: cfg.headers && typeof cfg.headers === "object" ? cfg.headers : {},
            bodyBase64: cfg.data != null ? _normalizeBodyB64(cfg.data) : null,
            modifyImageScript: (!isThumb && typeof cfg.modifyImage === "string") ? cfg.modifyImage : null,
            onResponseCallbackId: cbId,
        });
    };

    globalThis.__sqInvokeOnResponse = async function(cbId, b64) {
        const fn = globalThis.__sqOnResponseCallbacks[cbId];
        delete globalThis.__sqOnResponseCallbacks[cbId];
        if (typeof fn !== "function") return b64;
        const buf = _b64ToArrayBuffer(b64);
        const out = await fn(buf);
        return _bytesToB64(out);
    };

    globalThis.__sqLogin = async function(sourceKey, account, pwd) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.account || typeof src.account.login !== "function") {
            throw new Error("Source does not support account login");
        }
        await src.account.login(account, pwd);
        if (typeof src.saveData === "function") {
            src.saveData("account", [String(account ?? ""), String(pwd ?? "")]);
        }
        return "ok";
    };

    globalThis.__sqReLogin = async function(sourceKey) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.account) return "false";
        if (typeof src.account.reLogin === "function") {
            await src.account.reLogin();
            return "true";
        }
        if (typeof src.account.login === "function" && typeof src.loadData === "function") {
            const acct = src.loadData("account");
            if (Array.isArray(acct) && acct.length >= 2 && acct[0] && acct[1]) {
                await src.account.login(String(acct[0]), String(acct[1]));
                return "true";
            }
        }
        return "false";
    };

    globalThis.__sqValidateCookies = async function(sourceKey, valuesJson) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.account || !src.account.loginWithCookies || typeof src.account.loginWithCookies.validate !== "function") {
            throw new Error("Source does not support cookie login");
        }
        const values = JSON.parse(valuesJson || "[]");
        const ok = await src.account.loginWithCookies.validate(values);
        return ok ? "true" : "false";
    };

    globalThis.__sqCheckWebviewLogin = function(sourceKey, url, title) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.account || !src.account.loginWithWebview || typeof src.account.loginWithWebview.checkStatus !== "function") {
            return "false";
        }
        const ok = Boolean(src.account.loginWithWebview.checkStatus(url, title));
        if (ok && typeof src.account.loginWithWebview.onLoginSuccess === "function") {
            src.account.loginWithWebview.onLoginSuccess();
        }
        return ok ? "true" : "false";
    };

    globalThis.__sqLogout = async function(sourceKey) {
        const src = ComicSource.sources[sourceKey];
        if (src && src.account && typeof src.account.logout === "function") {
            await src.account.logout();
        }
        if (src && typeof src.deleteData === "function") {
            src.deleteData("account");
        }
        return "ok";
    };

    globalThis.__sqRunSettingCallback = async function(sourceKey, settingKey) {
        const src = ComicSource.sources[sourceKey];
        const def = src && src.settings && src.settings[settingKey];
        if (def && typeof def.callback === "function") {
            await def.callback.call(src);
        }
        return "ok";
    };
})();
"""
