package com.squartor.reader.comic

/**
 * Self-contained Venera-compatible JavaScript runtime prelude (`doc/js_api.md` + `doc/comic_source.md`).
 * Bridges synchronously via `__sqSync(json)` and asynchronously via `__sqAsync(json)` to Kotlin host
 * implementations (`VeneraHostBridge`) with Base64 binary marshalling for `ArrayBuffer` / `Uint8Array`.
 */
internal object VeneraJsBootstrap {
    val SCRIPT: String = """
(function() {
    const _b64Chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
    function _bytesToB64(input) {
        if (input == null) return "";
        if (typeof input === "string") {
            return _sync({ method: "convert", type: "utf8ToB64", value: input }) || "";
        }
        let u8;
        if (input instanceof ArrayBuffer) {
            u8 = new Uint8Array(input);
        } else if (ArrayBuffer.isView(input)) {
            u8 = new Uint8Array(input.buffer, input.byteOffset, input.byteLength);
        } else if (Array.isArray(input)) {
            u8 = new Uint8Array(input);
        } else {
            return _sync({ method: "convert", type: "utf8ToB64", value: String(input) }) || "";
        }
        let out = "";
        const len = u8.length;
        for (let i = 0; i < len; i += 3) {
            const b0 = u8[i];
            const b1 = i + 1 < len ? u8[i + 1] : 0;
            const b2 = i + 2 < len ? u8[i + 2] : 0;
            const triplet = (b0 << 16) | (b1 << 8) | b2;
            out += _b64Chars[(triplet >> 18) & 63];
            out += _b64Chars[(triplet >> 12) & 63];
            out += i + 1 < len ? _b64Chars[(triplet >> 6) & 63] : "=";
            out += i + 2 < len ? _b64Chars[triplet & 63] : "=";
        }
        return out;
    }

    function _b64ToArrayBuffer(b64) {
        if (!b64) return new ArrayBuffer(0);
        const clean = String(b64).replace(/[^A-Za-z0-9+/=]/g, "");
        let pad = 0;
        if (clean.endsWith("==")) pad = 2;
        else if (clean.endsWith("=")) pad = 1;
        const len = clean.length;
        const byteLen = ((len * 3) >> 2) - pad;
        const bytes = new Uint8Array(Math.max(0, byteLen));
        let p = 0;
        for (let i = 0; i < len; i += 4) {
            const c0 = _b64Chars.indexOf(clean[i]);
            const c1 = _b64Chars.indexOf(clean[i + 1]);
            const c2 = clean[i + 2] === "=" ? 0 : _b64Chars.indexOf(clean[i + 2]);
            const c3 = clean[i + 3] === "=" ? 0 : _b64Chars.indexOf(clean[i + 3]);
            const n = (c0 << 18) | (c1 << 12) | (c2 << 6) | c3;
            if (p < byteLen) bytes[p++] = (n >> 16) & 255;
            if (p < byteLen) bytes[p++] = (n >> 8) & 255;
            if (p < byteLen) bytes[p++] = n & 255;
        }
        return bytes.buffer;
    }

    function _sync(payload) {
        const raw = __sqSync(JSON.stringify(payload));
        if (raw == null || raw === "") return null;
        const parsed = JSON.parse(raw);
        if (parsed && parsed.__error) {
            throw new Error(parsed.__error);
        }
        return parsed ? parsed.value : null;
    }

    async function _async(payload) {
        const raw = await __sqAsync(JSON.stringify(payload));
        if (raw == null || raw === "") return null;
        const parsed = JSON.parse(raw);
        if (parsed && parsed.__error) {
            throw new Error(parsed.__error);
        }
        return parsed ? parsed.value : null;
    }

    globalThis.__sqBytesToB64 = _bytesToB64;
    globalThis.__sqB64ToArrayBuffer = _b64ToArrayBuffer;
    globalThis.appVersion = "1.5.0";

    globalThis.sendMessage = function(obj) {
        const m = obj && obj.method;
        if (m === "http" || m === "delay") {
            return _async(obj);
        }
        return _sync(obj);
    };

    globalThis.setTimeout = function(cb, ms) {
        _async({ method: "delay", time: Math.max(0, Number(ms) || 0) }).then(() => {
            if (typeof cb === "function") cb();
        });
        return 0;
    };

    globalThis.console = {
        log: (...args) => _sync({ method: "log", level: "info", title: "JS", content: args.map(String).join(" ") }),
        info: (...args) => _sync({ method: "log", level: "info", title: "JS", content: args.map(String).join(" ") }),
        warn: (...args) => _sync({ method: "log", level: "warn", title: "JS", content: args.map(String).join(" ") }),
        error: (...args) => _sync({ method: "log", level: "error", title: "JS", content: args.map(String).join(" ") }),
    };

    globalThis.createUuid = function() {
        return _sync({ method: "uuid" }) || "";
    };
    globalThis.randomInt = function(min, max) {
        return Number(_sync({ method: "random", type: "int", min: Number(min), max: Number(max) }) ?? min);
    };
    globalThis.randomDouble = function(min, max) {
        return Number(_sync({ method: "random", type: "double", min: Number(min), max: Number(max) }) ?? min);
    };

    globalThis.Convert = {
        encodeUtf8: (str) => _b64ToArrayBuffer(_sync({ method: "convert", type: "utf8ToB64", value: String(str ?? "") })),
        decodeUtf8: (buf) => _sync({ method: "convert", type: "b64ToUtf8", value: _bytesToB64(buf) }) || "",
        encodeBase64: (buf) => _bytesToB64(buf),
        decodeBase64: (str) => _b64ToArrayBuffer(String(str ?? "")),
        hexEncode: (buf) => _sync({ method: "convert", type: "hexEncode", value: _bytesToB64(buf) }) || "",
        md5: (buf) => _b64ToArrayBuffer(_sync({ method: "convert", type: "md5", value: _bytesToB64(buf) })),
        sha1: (buf) => _b64ToArrayBuffer(_sync({ method: "convert", type: "sha1", value: _bytesToB64(buf) })),
        sha256: (buf) => _b64ToArrayBuffer(_sync({ method: "convert", type: "sha256", value: _bytesToB64(buf) })),
        sha512: (buf) => _b64ToArrayBuffer(_sync({ method: "convert", type: "sha512", value: _bytesToB64(buf) })),
        hmac: (key, val, hash) => _b64ToArrayBuffer(_sync({
            method: "convert", type: "hmac", key: _bytesToB64(key), value: _bytesToB64(val), hash: String(hash || "sha256")
        })),
        hmacString: (key, val, hash) => _sync({
            method: "convert", type: "hmacString", key: _bytesToB64(key), value: _bytesToB64(val), hash: String(hash || "sha256")
        }) || "",
        decryptAesEcb: (val, key) => _b64ToArrayBuffer(_sync({
            method: "convert", type: "decryptAesEcb", value: _bytesToB64(val), key: _bytesToB64(key)
        })),
        decryptAesCbc: (val, key, iv) => _b64ToArrayBuffer(_sync({
            method: "convert", type: "decryptAesCbc", value: _bytesToB64(val), key: _bytesToB64(key), iv: _bytesToB64(iv)
        })),
        decryptAesCfb: (val, key, iv) => _b64ToArrayBuffer(_sync({
            method: "convert", type: "decryptAesCfb", value: _bytesToB64(val), key: _bytesToB64(key), iv: _bytesToB64(iv)
        })),
        decryptAesOfb: (val, key, iv) => _b64ToArrayBuffer(_sync({
            method: "convert", type: "decryptAesOfb", value: _bytesToB64(val), key: _bytesToB64(key), iv: _bytesToB64(iv)
        })),
        decryptRsa: (val, key) => _b64ToArrayBuffer(_sync({
            method: "convert", type: "decryptRsa", value: _bytesToB64(val), key: _bytesToB64(key)
        })),
    };

    function Cookie(arg) {
        const a = arg || {};
        this.name = a.name || "";
        this.value = a.value || "";
        this.domain = a.domain || "";
        this.path = a.path || "/";
        this.expiresAtMillis = a.expiresAtMillis ?? null;
        this.secure = Boolean(a.secure);
        this.httpOnly = Boolean(a.httpOnly);
        this.hostOnly = Boolean(a.hostOnly);
    }
    globalThis.Cookie = Cookie;

    function _normalizeBodyB64(data) {
        if (data == null) return null;
        if (typeof data === "string") return _bytesToB64(data);
        if (data instanceof ArrayBuffer || ArrayBuffer.isView(data)) return _bytesToB64(data);
        if (typeof data === "object") return _bytesToB64(JSON.stringify(data));
        return _bytesToB64(String(data));
    }

    globalThis.Network = {
        fetchBytes: async (method, url, headers, data) => {
            const res = await _async({
                method: "http",
                http_method: String(method || "GET").toUpperCase(),
                url: String(url || ""),
                headers: headers || {},
                dataB64: _normalizeBodyB64(data),
                bytes: true,
            });
            return {
                status: res.status || 0,
                headers: res.headers || {},
                body: _b64ToArrayBuffer(res.bodyB64 || ""),
            };
        },
        sendRequest: async (method, url, headers, data) => {
            const doReq = () => _async({
                method: "http",
                http_method: String(method || "GET").toUpperCase(),
                url: String(url || ""),
                headers: headers || {},
                dataB64: _normalizeBodyB64(data),
                bytes: false,
            });
            let res = await doReq();
            // CopyManga & similar sources return HTTP 210 on transient rate-limit bursts: retry once cleanly.
            if (res && res.status === 210) {
                await new Promise((resolve) => setTimeout(resolve, 1200));
                res = await doReq();
            }
            return {
                status: res.status || 0,
                headers: res.headers || {},
                body: res.body || "",
            };
        },
        get: (url, headers) => Network.sendRequest("GET", url, headers || {}, null),
        post: (url, headers, data) => Network.sendRequest("POST", url, headers || {}, data),
        put: (url, headers, data) => Network.sendRequest("PUT", url, headers || {}, data),
        delete: (url, headers) => Network.sendRequest("DELETE", url, headers || {}, null),
        patch: (url, headers, data) => Network.sendRequest("PATCH", url, headers || {}, data),
        setCookies: (url, cookies) => {
            _sync({ method: "cookie", function: "set", url: String(url || ""), cookies: cookies || [] });
        },
        getCookies: (url) => {
            const arr = _sync({ method: "cookie", function: "get", url: String(url || "") }) || [];
            return arr.map((c) => new Cookie(c));
        },
        deleteCookies: (url) => {
            _sync({ method: "cookie", function: "delete", url: String(url || "") });
        },
    };

    globalThis.fetch = async function(url, options) {
        const opts = options || {};
        const method = opts.method || "GET";
        const headers = opts.headers || {};
        const res = await Network.fetchBytes(method, url, headers, opts.body ?? null);
        return {
            status: res.status,
            ok: res.status >= 200 && res.status < 300,
            headers: {
                get: (k) => res.headers[String(k || "").toLowerCase()] ?? null,
                raw: res.headers,
            },
            arrayBuffer: async () => res.body,
            text: async () => Convert.decodeUtf8(res.body),
            json: async () => JSON.parse(Convert.decodeUtf8(res.body)),
        };
    };

    class HtmlNode {
        constructor(key, docKey) {
            this.key = key;
            this.docKey = docKey;
        }
        get type() {
            return _sync({ method: "html", function: "getNodeType", key: this.key, docKey: this.docKey }) || "unknown";
        }
        get text() {
            return _sync({ method: "html", function: "getText", key: this.key, docKey: this.docKey }) || "";
        }
        toElement() {
            const k = _sync({ method: "html", function: "nodeToElement", key: this.key, docKey: this.docKey });
            return k != null ? new HtmlElement(k, this.docKey) : null;
        }
    }

    class HtmlElement {
        constructor(key, docKey) {
            this.key = key;
            this.docKey = docKey;
        }
        querySelector(selector) {
            const k = _sync({ method: "html", function: "querySelector", key: this.key, docKey: this.docKey, data: String(selector || "") });
            return k != null ? new HtmlElement(k, this.docKey) : null;
        }
        querySelectorAll(selector) {
            const arr = _sync({ method: "html", function: "querySelectorAll", key: this.key, docKey: this.docKey, data: String(selector || "") }) || [];
            return arr.map((k) => new HtmlElement(k, this.docKey));
        }
        getElementById(id) {
            const k = _sync({ method: "html", function: "getElementById", key: this.key, docKey: this.docKey, data: String(id || "") });
            return k != null ? new HtmlElement(k, this.docKey) : null;
        }
        get text() {
            return _sync({ method: "html", function: "getText", key: this.key, docKey: this.docKey }) || "";
        }
        get attributes() {
            return _sync({ method: "html", function: "getAttributes", key: this.key, docKey: this.docKey }) || {};
        }
        get children() {
            const arr = _sync({ method: "html", function: "getChildren", key: this.key, docKey: this.docKey }) || [];
            return arr.map((k) => new HtmlElement(k, this.docKey));
        }
        get nodes() {
            const arr = _sync({ method: "html", function: "getNodes", key: this.key, docKey: this.docKey }) || [];
            return arr.map((k) => new HtmlNode(k, this.docKey));
        }
        get parent() {
            const k = _sync({ method: "html", function: "getParent", key: this.key, docKey: this.docKey });
            return k != null ? new HtmlElement(k, this.docKey) : null;
        }
        get innerHtml() {
            return _sync({ method: "html", function: "getInnerHtml", key: this.key, docKey: this.docKey }) || "";
        }
        get classNames() {
            return _sync({ method: "html", function: "getClassNames", key: this.key, docKey: this.docKey }) || [];
        }
        get id() {
            return _sync({ method: "html", function: "getId", key: this.key, docKey: this.docKey });
        }
        get localName() {
            return _sync({ method: "html", function: "getLocalName", key: this.key, docKey: this.docKey }) || "";
        }
        get previousSibling() {
            const k = _sync({ method: "html", function: "getPreviousSibling", key: this.key, docKey: this.docKey });
            return k != null ? new HtmlElement(k, this.docKey) : null;
        }
        get nextSibling() {
            const k = _sync({ method: "html", function: "getNextSibling", key: this.key, docKey: this.docKey });
            return k != null ? new HtmlElement(k, this.docKey) : null;
        }
    }

    class HtmlDocument {
        constructor(html) {
            this.key = _sync({ method: "html", function: "parse", data: String(html || "") });
        }
        querySelector(selector) {
            const k = _sync({ method: "html", function: "querySelector", key: this.key, docKey: this.key, data: String(selector || "") });
            return k != null ? new HtmlElement(k, this.key) : null;
        }
        querySelectorAll(selector) {
            const arr = _sync({ method: "html", function: "querySelectorAll", key: this.key, docKey: this.key, data: String(selector || "") }) || [];
            return arr.map((k) => new HtmlElement(k, this.key));
        }
        getElementById(id) {
            const k = _sync({ method: "html", function: "getElementById", key: this.key, docKey: this.key, data: String(id || "") });
            return k != null ? new HtmlElement(k, this.key) : null;
        }
        dispose() {
            _sync({ method: "html", function: "dispose", key: this.key });
        }
    }
    globalThis.HtmlNode = HtmlNode;
    globalThis.HtmlElement = HtmlElement;
    globalThis.HtmlDocument = HtmlDocument;

    class Image {
        constructor(key) {
            this.key = key;
        }
        copyRange(x, y, width, height) {
            const k = _sync({ method: "image", function: "copyRange", key: this.key, x, y, width, height });
            return k != null ? new Image(k) : null;
        }
        copyAndRotate90() {
            const k = _sync({ method: "image", function: "copyAndRotate90", key: this.key });
            return k != null ? new Image(k) : null;
        }
        fillImageAt(x, y, image) {
            _sync({ method: "image", function: "fillImageAt", key: this.key, x, y, image: image.key });
        }
        fillImageRangeAt(x, y, image, srcX, srcY, width, height) {
            _sync({ method: "image", function: "fillImageRangeAt", key: this.key, x, y, image: image.key, srcX, srcY, width, height });
        }
        get width() {
            return Number(_sync({ method: "image", function: "getWidth", key: this.key }) || 0);
        }
        get height() {
            return Number(_sync({ method: "image", function: "getHeight", key: this.key }) || 0);
        }
        static empty(width, height) {
            const k = _sync({ method: "image", function: "emptyImage", width, height });
            return new Image(k);
        }
    }
    globalThis.Image = Image;

    globalThis.UI = {
        showMessage: (message) => _sync({ method: "UI", function: "showMessage", message: String(message ?? "") }),
        showDialog: (title, content, actions) => _sync({ method: "UI", function: "showDialog", title: String(title ?? ""), content: String(content ?? "") }),
        launchUrl: (url) => _sync({ method: "UI", function: "launchUrl", url: String(url ?? "") }),
        showLoading: () => 0,
        cancelLoading: () => {},
        showInputDialog: async () => null,
        showSelectDialog: async () => null,
    };

    globalThis.APP = {
        get version() { return globalThis.appVersion; },
        get locale() { return _sync({ method: "getLocale" }) || "zh_CN"; },
        get platform() { return "android"; },
    };

    globalThis.setClipboard = async (text) => { _sync({ method: "setClipboard", text: String(text ?? "") }); };
    globalThis.getClipboard = async () => _sync({ method: "getClipboard" }) || "";
    globalThis.compute = async (funcStr, ...args) => {
        const fn = eval("(" + funcStr + ")");
        return await fn(...args);
    };

    function Comic(arg) {
        const a = arg || {};
        this.id = a.id != null ? String(a.id) : "";
        this.title = a.title != null ? String(a.title) : "";
        this.subtitle = a.subtitle ?? a.subTitle ?? "";
        this.subTitle = this.subtitle;
        this.cover = a.cover != null ? String(a.cover) : "";
        this.tags = Array.isArray(a.tags) ? a.tags.map(String) : [];
        this.description = a.description != null ? String(a.description) : "";
        this.maxPage = a.maxPage ?? null;
        this.language = a.language ?? null;
        this.favoriteId = a.favoriteId ?? null;
        this.stars = a.stars ?? null;
    }
    globalThis.Comic = Comic;

    function ComicDetails(arg) {
        const a = arg || {};
        this.title = a.title != null ? String(a.title) : "";
        this.subtitle = a.subtitle ?? a.subTitle ?? "";
        this.subTitle = this.subtitle;
        this.cover = a.cover != null ? String(a.cover) : "";
        this.description = a.description != null ? String(a.description) : "";
        this.tags = a.tags ?? {};
        this.chapters = a.chapters ?? {};
        this.isFavorite = a.isFavorite ?? null;
        this.subId = a.subId ?? null;
        this.thumbnails = a.thumbnails ?? null;
        this.recommend = a.recommend ?? null;
        this.commentCount = a.commentCount ?? null;
        this.likesCount = a.likesCount ?? null;
        this.isLiked = a.isLiked ?? null;
        this.uploader = a.uploader ?? null;
        this.updateTime = a.updateTime ?? null;
        this.uploadTime = a.uploadTime ?? null;
        this.url = a.url ?? null;
        this.stars = a.stars ?? null;
        this.maxPage = a.maxPage ?? null;
        this.comments = a.comments ?? null;
    }
    globalThis.ComicDetails = ComicDetails;

    function Comment(arg) {
        const a = arg || {};
        this.userName = a.userName ?? "";
        this.avatar = a.avatar ?? null;
        this.content = a.content ?? "";
        this.time = a.time ?? null;
        this.replyCount = a.replyCount ?? null;
        this.id = a.id ?? null;
        this.isLiked = a.isLiked ?? null;
        this.score = a.score ?? null;
        this.voteStatus = a.voteStatus ?? null;
    }
    globalThis.Comment = Comment;

    function ImageLoadingConfig(arg) {
        const a = arg || {};
        this.url = a.url ?? null;
        this.method = a.method ?? null;
        this.data = a.data ?? null;
        this.headers = a.headers ?? null;
        this.onResponse = a.onResponse ?? null;
        this.modifyImage = a.modifyImage ?? null;
        this.onLoadFailed = a.onLoadFailed ?? null;
    }
    globalThis.ImageLoadingConfig = ImageLoadingConfig;

    class ComicSource {
        name = "";
        key = "";
        version = "1.0.0";
        minAppVersion = "1.0.0";
        url = "";

        loadData(dataKey) {
            return _sync({ method: "load_data", key: this.key, data_key: String(dataKey) });
        }
        loadSetting(settingKey) {
            const entry = this.settings ? this.settings[settingKey] : undefined;
            let def = null;
            if (entry !== undefined && entry !== null) {
                if (typeof entry === "object") {
                    if (entry.default !== undefined) {
                        def = entry.default;
                    } else if (Array.isArray(entry.options) && entry.options.length > 0) {
                        const first = entry.options[0];
                        def = (first && typeof first === "object" && first.value !== undefined) ? first.value : first;
                    }
                } else {
                    // Handle Venera scripts (e.g. copy_manga.js refreshAppApi) that assign primitive strings directly to `this.settings[key]`!
                    def = entry;
                }
            }
            return _sync({ method: "load_setting", key: this.key, setting_key: String(settingKey), default_value: def });
        }
        saveData(dataKey, data) {
            return _sync({ method: "save_data", key: this.key, data_key: String(dataKey), data: data });
        }
        deleteData(dataKey) {
            return _sync({ method: "delete_data", key: this.key, data_key: String(dataKey) });
        }
        get isLogged() {
            return Boolean(_sync({ method: "isLogged", key: this.key }));
        }
        translate(key) {
            const locale = APP.locale || "zh_CN";
            return (this.translation && this.translation[locale] && this.translation[locale][key]) || key;
        }
        init() {}
        static sources = {};
    }
    globalThis.ComicSource = ComicSource;

    globalThis.__sqOnResponseCallbacks = {};
    let _cbSeq = 1;

    function _mapOrObjToEntries(val) {
        if (!val) return [];
        if (val instanceof Map) {
            return Array.from(val.entries());
        }
        if (typeof val === "object") {
            return Object.entries(val);
        }
        return [];
    }

    function _normalizeComic(c) {
        if (!c || typeof c !== "object") return null;
        let normTags = [];
        if (Array.isArray(c.tags)) {
            normTags = c.tags.map(String).filter(Boolean);
        } else if (c.tags && typeof c.tags === "object") {
            for (const [, vals] of _mapOrObjToEntries(c.tags)) {
                if (Array.isArray(vals)) {
                    for (const v of vals) {
                        const s = String(v || "").trim();
                        if (s) normTags.push(s);
                    }
                } else if (vals != null) {
                    const s = String(vals).trim();
                    if (s) normTags.push(s);
                }
            }
        }
        return {
            id: c.id != null ? String(c.id) : "",
            title: c.title != null ? String(c.title) : "",
            subtitle: c.subtitle != null ? String(c.subtitle) : (c.subTitle != null ? String(c.subTitle) : ""),
            cover: c.cover != null ? String(c.cover) : "",
            tags: normTags,
            description: c.description != null ? String(c.description) : "",
            maxPage: c.maxPage != null ? Number(c.maxPage) : null,
            language: c.language != null ? String(c.language) : null,
            stars: c.stars != null ? Number(c.stars) : null,
        };
    }

    globalThis.__sqInspectSource = function(src) {
        const settingsList = [];
        if (src.settings && typeof src.settings === "object") {
            for (const [k, def] of Object.entries(src.settings)) {
                if (!def || typeof def !== "object") continue;
                const opts = Array.isArray(def.options)
                    ? def.options.map((o) => {
                        if (typeof o === "string") return { value: o, text: o };
                        return { value: String(o.value ?? ""), text: String(o.text ?? o.value ?? "") };
                    })
                    : [];
                settingsList.push({
                    key: k,
                    title: src.translate(String(def.title ?? k)),
                    type: String(def.type ?? "input"),
                    options: opts,
                    defaultValue: def.default != null ? String(def.default) : "",
                    validator: def.validator != null ? String(def.validator) : null,
                    buttonText: src.translate(String(def.buttonText ?? "执行")),
                });
            }
        }
        const searchOpts = [];
        if (src.search && Array.isArray(src.search.optionList)) {
            for (const grp of src.search.optionList) {
                if (!grp || typeof grp !== "object") continue;
                const grpType = String(grp.type ?? "select");
                const opts = Array.isArray(grp.options)
                    ? grp.options.map((raw) => {
                        const s = String(raw);
                        const idx = s.indexOf("-");
                        if (idx >= 0) {
                            return { value: s.slice(0, idx), text: src.translate(s.slice(idx + 1)) };
                        }
                        return { value: s, text: src.translate(s) };
                    })
                    : [];
                let defaultVal = null;
                if (grpType.toLowerCase() === "multi-select") {
                    if (Array.isArray(grp.default)) {
                        defaultVal = JSON.stringify(grp.default.map(String));
                    } else if (typeof grp.default === "string" && grp.default.trim().startsWith("[")) {
                        defaultVal = grp.default.trim();
                    } else {
                        defaultVal = "[]";
                    }
                } else if (grp.default != null) {
                    defaultVal = String(grp.default);
                }
                searchOpts.push({
                    label: src.translate(String(grp.label ?? "")),
                    type: grpType,
                    options: opts,
                    defaultValue: defaultVal,
                });
            }
        }
        const explorePages = [];
        if (Array.isArray(src.explore)) {
            for (const ep of src.explore) {
                if (!ep || typeof ep !== "object") continue;
                const title = src.translate(String(ep.title ?? "")).trim();
                if (!title) continue;
                explorePages.push({
                    title,
                    type: String(ep.type ?? "multiPageComicList"),
                });
            }
        }
        const acc = src.account || null;
        const rawIdMatch = src.comic && src.comic.idMatch != null
            ? (src.comic.idMatch instanceof RegExp ? src.comic.idMatch.source : String(src.comic.idMatch))
            : null;
        const linkDomains = (src.comic && src.comic.link && Array.isArray(src.comic.link.domains))
            ? src.comic.link.domains.map(String)
            : [];
        return JSON.stringify({
            key: String(src.key || ""),
            name: String(src.name || ""),
            version: String(src.version || "1.0.0"),
            minAppVersion: String(src.minAppVersion || "1.0.0"),
            url: String(src.url || ""),
            hasSearch: Boolean(src.search && (typeof src.search.load === "function" || typeof src.search.loadNext === "function")),
            hasComments: Boolean(src.comic && typeof src.comic.loadComments === "function"),
            idMatch: rawIdMatch,
            linkDomains: linkDomains,
            hasAccount: Boolean(acc),
            hasPasswordLogin: Boolean(acc && typeof acc.login === "function"),
            hasWebviewLogin: Boolean(acc && acc.loginWithWebview && acc.loginWithWebview.url),
            webviewLoginUrl: acc && acc.loginWithWebview ? String(acc.loginWithWebview.url || "") : "",
            hasCookieLogin: Boolean(acc && acc.loginWithCookies && Array.isArray(acc.loginWithCookies.fields) && acc.loginWithCookies.fields.length > 0),
            cookieLoginFields: acc && acc.loginWithCookies && Array.isArray(acc.loginWithCookies.fields) ? acc.loginWithCookies.fields.map(String) : [],
            registerWebsite: acc && acc.registerWebsite ? String(acc.registerWebsite) : null,
            settingsSchema: settingsList,
            searchOptions: searchOpts,
            explorePages: explorePages,
            hasThumbnailLoadHook: Boolean(src.comic && typeof src.comic.onThumbnailLoad === "function"),
            hasImageLoadHook: Boolean(src.comic && typeof src.comic.onImageLoad === "function"),
        });
    };

    const _isJmSource = (src) => {
        const k = String((src && src.key) || "").toLowerCase();
        const n = String((src && src.name) || "").toLowerCase();
        return k === "jm" || k.includes("jmcomic") || n.includes("禁漫");
    };

    const _JM_LIVE_FALLBACK_DOMAINS = [
        "www.cdngwc.net",
        "www.cdngwc.club",
        "www.cdnutc.cc",
        "www.cdnutc.club",
        "www.cdnhjk.net",
        "www.cdngwc.cc",
    ];
    const _JM_DEAD_DOMAINS = new Set([
        "www.cdntwice.org",
        "www.cdnsha.org",
        "www.cdnaspa.cc",
        "www.cdnntr.cc",
        "www.cdnutc.me",
    ]);

    const _jmFailCounts = new Map();
    let _jmLastGoodDomain = null;

    const _mergeJmLiveDomains = (ctor) => {
        if (!ctor) return [];
        const existing = Array.isArray(ctor.apiDomains) ? ctor.apiDomains.slice() : [];
        const merged = [];
        const seen = new Set();
        const pushUnique = (d) => {
            const s = String(d || "").trim();
            if (s && !_JM_DEAD_DOMAINS.has(s) && !seen.has(s)) {
                seen.add(s);
                merged.push(s);
            }
        };
        if (_jmLastGoodDomain) pushUnique(_jmLastGoodDomain);
        for (const d of _JM_LIVE_FALLBACK_DOMAINS) pushUnique(d);
        for (const d of existing) pushUnique(d);
        merged.sort((a, b) => {
            if (a === _jmLastGoodDomain) return -1;
            if (b === _jmLastGoodDomain) return 1;
            return (_jmFailCounts.get(a) || 0) - (_jmFailCounts.get(b) || 0);
        });
        ctor.apiDomains = merged;
        if (Array.isArray(ctor.fallbackServers)) {
            ctor.fallbackServers = _JM_LIVE_FALLBACK_DOMAINS.slice();
        }
        return merged;
    };

    const _activeJmDomain = (src, ctor) => {
        try {
            const rawIdx = typeof src.loadSetting === "function" ? parseInt(src.loadSetting("apiDomain"), 10) : 1;
            const idx = Number.isFinite(rawIdx) && rawIdx >= 1 ? rawIdx - 1 : 0;
            if (ctor && Array.isArray(ctor.apiDomains) && ctor.apiDomains.length > 0) {
                return ctor.apiDomains[idx % ctor.apiDomains.length];
            }
        } catch (_) {}
        return ctor && Array.isArray(ctor.apiDomains) ? ctor.apiDomains[0] : null;
    };

    const _compareSemver = (a, b) => {
        const pa = String(a || "0").split(".").map(n => parseInt(n, 10) || 0);
        const pb = String(b || "0").split(".").map(n => parseInt(n, 10) || 0);
        for (let i = 0; i < Math.max(pa.length, pb.length); i++) {
            const da = pa[i] || 0;
            const db = pb[i] || 0;
            if (da !== db) return da - db;
        }
        return 0;
    };

    const _ensureJmDomains = async (src) => {
        const ctor = src && src.constructor;
        if (!ctor) return;
        // Upgrade stale local jm.js client version (older <2.0.16 versions trigger HTTP 200 {"data":[]} -> "Invalid Data")
        if (!ctor.jmVersion || _compareSemver(ctor.jmVersion, "2.0.16") < 0) {
            ctor.jmVersion = "2.0.16";
        }
        const cur = Array.isArray(ctor.apiDomains) ? ctor.apiDomains : [];
        const allDeadOrEmpty = cur.length === 0 || cur.every(d => _JM_DEAD_DOMAINS.has(String(d || "").trim()));
        if (allDeadOrEmpty) {
            if (typeof src.refreshApiDomains === "function") {
                try { await src.refreshApiDomains(false); } catch (_) {}
            }
            _mergeJmLiveDomains(ctor);
        }
    };

    // Guard JM fire-and-forget async side effects (`init() -> refreshImgUrl(false)` and
    // `getApiHeaders() -> dailyCheckIn(true)`) so background HTTP 500 / check-in errors never leak
    // unhandled Promise rejections that abort subsequent QuickJS-kt evaluations (e.g. explore/category).
    globalThis.__sqPrepareSourceInstance = function(src) {
        if (!src || !_isJmSource(src)) return;
        const ctor = src.constructor;
        if (ctor) {
            if (!ctor.jmVersion || _compareSemver(ctor.jmVersion, "2.0.16") < 0) {
                ctor.jmVersion = "2.0.16";
            }
            _mergeJmLiveDomains(ctor);
        }
        if (typeof src.overwriteApiDomains === "function" && !src.__sqPatchedOverwriteDomains) {
            const origOverwrite = src.overwriteApiDomains.bind(src);
            src.overwriteApiDomains = function(domains) {
                origOverwrite(domains);
                if (src.constructor) _mergeJmLiveDomains(src.constructor);
            };
            src.__sqPatchedOverwriteDomains = true;
        }
        if (typeof src.refreshImgUrl === "function" && !src.__sqPatchedRefreshImgUrl) {
            const origRefreshImg = src.refreshImgUrl.bind(src);
            src.refreshImgUrl = async function(showMessage) {
                try {
                    return await origRefreshImg(showMessage);
                } catch (err) {
                    if (showMessage) throw err;
                    return null;
                }
            };
            src.__sqPatchedRefreshImgUrl = true;
        }
        if (typeof src.dailyCheckIn === "function" && !src.__sqPatchedDailyCheckIn) {
            const origDailyCheckIn = src.dailyCheckIn.bind(src);
            src.dailyCheckIn = async function(isTask) {
                if (!isTask) {
                    return await origDailyCheckIn(isTask);
                }
                try {
                    return await origDailyCheckIn(true);
                } catch (_) {
                    return null;
                }
            };
            src.__sqPatchedDailyCheckIn = true;
        }
    };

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

    globalThis.__sqLoadComments = async function(sourceKey, comicId, subId, page) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.comic || typeof src.comic.loadComments !== "function") {
            return JSON.stringify({ supported: false, comments: [], maxPage: 1 });
        }
        let cleanComicId = String(comicId ?? "");
        const keyLow = String(src.key || "").toLowerCase();
        if ((keyLow === "jm" || keyLow.includes("jmcomic")) && /^jm\d+$/i.test(cleanComicId)) {
            cleanComicId = cleanComicId.substring(2);
        }
        const res = await _withJmDomainFailover(
            src,
            () => src.comic.loadComments.call(src, cleanComicId, subId || null, page || 1, null)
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

    globalThis.__sqSearch = async function(sourceKey, keyword, optionsJson, page, nextToken) {
        const src = ComicSource.sources[sourceKey];
        if (!src || !src.search) throw new Error("Source does not support search: " + sourceKey);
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
        let res;
        if (typeof src.search.load === "function") {
            res = await _withJmDomainFailover(src, () => src.search.load.call(src, keyword, options, page));
        } else if (typeof src.search.loadNext === "function") {
            res = await _withJmDomainFailover(src, () => src.search.loadNext.call(src, keyword, options, nextToken || null));
        } else {
            throw new Error("Source search.load not implemented");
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
        return "ok";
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
""".trimIndent()
}
