package com.squartor.reader.comic

/**
 * Self-contained Venera-compatible JavaScript runtime prelude (`doc/js_api.md` + `doc/comic_source.md`).
 * Bridges synchronously via `__sqSync(json)` and asynchronously via `__sqAsync(json)` to Kotlin host
 * implementations (`VeneraHostBridge`) with Base64 binary marshalling for `ArrayBuffer` / `Uint8Array`.
 */
internal object VeneraJsBootstrap {
    val SCRIPT: String = (SCRIPT_PART_1 + "\n" + VeneraJsBootstrapRuntimePart2).trimIndent()

    private const val SCRIPT_PART_1: String = """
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

    let _activeInitHttpBucket = null;

    function _async(payload) {
        const p = (async () => {
            const raw = await __sqAsync(JSON.stringify(payload));
            if (raw == null || raw === "") return null;
            const parsed = JSON.parse(raw);
            if (parsed && parsed.__error) {
                throw new Error(parsed.__error);
            }
            return parsed ? parsed.value : null;
        })();
        if (_activeInitHttpBucket && payload && payload.method === "http") {
            // Yield 8 microtask turns after HTTP resolves so multi-step fire-and-forget async helpers
            // (`await fetch(...)` -> `await res.text()` / `await res.json()` + field assignments) commit cleanly.
            _activeInitHttpBucket.push(
                p.then(() => {}, () => {})
                    .then(() => {})
                    .then(() => {})
                    .then(() => {})
                    .then(() => {})
                    .then(() => {})
                    .then(() => {})
                    .then(() => {})
                    .then(() => {})
            );
        }
        return p;
    }

    globalThis.__sqRunSourceInit = async function(src, timeoutMs) {
        if (!src || typeof src.init !== "function") return;
        const bucket = [];
        const prevBucket = _activeInitHttpBucket;
        _activeInitHttpBucket = bucket;
        let ret;
        try {
            ret = src.init();
        } catch (_) {
            ret = null;
        } finally {
            _activeInitHttpBucket = prevBucket;
        }
        const settledPromise = (async () => {
            try { await Promise.resolve(ret); } catch (_) {}
            if (bucket.length > 0) {
                try { await Promise.all(bucket.slice()); } catch (_) {}
            }
        })();
        src.__sqInitSettledPromise = settledPromise;
        const cap = Math.max(200, Number(timeoutMs) || 3500);
        try {
            await Promise.race([
                settledPromise,
                _async({ method: "delay", time: cap }),
            ]);
        } catch (_) {}
    };

    globalThis.__sqBytesToB64 = _bytesToB64;
    globalThis.__sqB64ToArrayBuffer = _b64ToArrayBuffer;
    globalThis.appVersion = "1.6.2";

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
        const method = String(opts.method || "GET").toUpperCase();
        const headers = opts.headers || {};
        const res = await _async({
            method: "http",
            http_method: method,
            url: String(url || ""),
            headers: headers,
            dataB64: _normalizeBodyB64(opts.body ?? null),
            bytes: true,
        });
        const status = (res && res.status) || 0;
        const rawHeaders = (res && res.headers) || {};
        const bodyB64 = (res && res.bodyB64) || "";
        let cachedBuf = null;
        let cachedText = null;
        const readText = () => {
            if (cachedText === null) {
                cachedText = _sync({ method: "convert", type: "b64ToUtf8", value: bodyB64 }) || "";
            }
            return cachedText;
        };
        return {
            status: status,
            ok: status >= 200 && status < 300,
            headers: {
                get: (k) => rawHeaders[String(k || "").toLowerCase()] ?? null,
                raw: rawHeaders,
            },
            arrayBuffer: async () => {
                if (cachedBuf === null) cachedBuf = _b64ToArrayBuffer(bodyB64);
                return cachedBuf;
            },
            text: async () => readText(),
            json: async () => JSON.parse(readText()),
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
"""
}
