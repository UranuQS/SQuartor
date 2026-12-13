package com.squartor.reader.novel

import org.json.JSONArray
import org.json.JSONObject

/**
 * Stateless mirror-host rewriting and canonical source key utilities for Legado sources.
 * Contains zero hardcoded third-party domains.
 */
internal object LegadoSourceMirrorRewriter {
    private val NON_REWRITABLE_SOURCE_KEYS = setOf("bookSourceName", "bookSourceComment")

    /**
     * Generically rewrites occurrences of an old mirror origin/host inside arbitrary rule,
     * header, or JS text when the user switches a Legado book source to a faster mirror URL.
     * - Upgrades `http(s)://<oldHost>` / `http(s)://<www.oldBareHost>` / `http(s)://<oldBareHost>`
     *   to the new origin (`<newScheme>://<newHost>[:port]`).
     * - Rewrites standalone `<oldHost>` / `<www.oldBareHost>` -> `<newHost>` and standalone
     *   `<oldBareHost>` -> `<newBareHost>` strictly on hostname boundaries (never mangling
     *   unrelated subdomains like `cdn.old-host.example`!).
     * - Contains zero hardcoded third-party domains.
     */
    internal fun rewriteMirrorHostInText(
        text: String,
        oldSourceUrl: String,
        newSourceUrl: String,
    ): String {
        if (text.isBlank()) return text
        val oldParsed = runCatching { java.net.URL(oldSourceUrl.trim()) }.getOrNull() ?: return text
        val newParsed = runCatching { java.net.URL(newSourceUrl.trim()) }.getOrNull() ?: return text
        val oldHost = oldParsed.host.lowercase(java.util.Locale.US)
        val newHost = newParsed.host.lowercase(java.util.Locale.US)
        if (oldHost.isBlank() || newHost.isBlank()) return text
        val oldScheme = oldParsed.protocol.lowercase(java.util.Locale.US)
        val newScheme = newParsed.protocol.lowercase(java.util.Locale.US)
        val oldPortPart = if (oldParsed.port > 0 && oldParsed.port != 80 && oldParsed.port != 443) ":${oldParsed.port}" else ""
        val newPortPart = if (newParsed.port > 0 && newParsed.port != 80 && newParsed.port != 443) ":${newParsed.port}" else ""
        val oldOrigin = "$oldScheme://$oldHost$oldPortPart"
        val newOrigin = "$newScheme://$newHost$newPortPart"
        val oldBareHost = oldHost.removePrefix("www.")
        val newBareHost = newHost.removePrefix("www.")
        val hostRightBoundary = "(?![A-Za-z0-9._-])"
        val hostLeftBoundary = "(?<![A-Za-z0-9._-])"

        var out = text
        // 1. Scheme-only or exact origin upgrade (handles `http://same-host` -> `https://same-host` too)
        if (!oldOrigin.equals(newOrigin, ignoreCase = true)) {
            val originRegex = Regex(Regex.escape(oldOrigin) + hostRightBoundary, RegexOption.IGNORE_CASE)
            out = originRegex.replace(out, Regex.escapeReplacement(newOrigin))
        }
        if (oldHost == newHost && oldPortPart == newPortPart) {
            return out
        }
        // 2. Replace `https?://<oldHost>` (and `www.` / bare variants) with `newOrigin`
        val originHosts = linkedSetOf(oldHost)
        if (oldBareHost.contains('.')) {
            originHosts.add("www.$oldBareHost")
            originHosts.add(oldBareHost)
        }
        for (h in originHosts.sortedByDescending { it.length }) {
            val schemeHostRegex = Regex(
                "https?://" + Regex.escape(h + oldPortPart) + hostRightBoundary,
                RegexOption.IGNORE_CASE,
            )
            out = schemeHostRegex.replace(out, Regex.escapeReplacement(newOrigin))
        }
        // 3. Replace remaining standalone host strings (e.g. `//oldHost/...`, `Host: oldHost`, JS checks)
        val fullHostVariants = linkedSetOf(oldHost)
        if (oldBareHost.contains('.')) fullHostVariants.add("www.$oldBareHost")
        for (h in fullHostVariants.sortedByDescending { it.length }) {
            val hostRegex = Regex(
                hostLeftBoundary + Regex.escape(h) + hostRightBoundary,
                RegexOption.IGNORE_CASE,
            )
            out = hostRegex.replace(out, Regex.escapeReplacement(newHost))
        }
        if (oldBareHost.contains('.') && oldBareHost != newBareHost) {
            val bareRegex = Regex(
                hostLeftBoundary + Regex.escape(oldBareHost) + hostRightBoundary,
                RegexOption.IGNORE_CASE,
            )
            out = bareRegex.replace(out, Regex.escapeReplacement(newBareHost))
        }
        return out
    }

    internal fun rewriteMirrorHostInSourceJson(
        sourceObj: JSONObject,
        oldSourceUrl: String,
        newSourceUrl: String,
    ): JSONObject {
        fun rewriteValue(value: Any?, isRootKey: String? = null): Any? = when (value) {
            is String -> {
                if (isRootKey != null && isRootKey in NON_REWRITABLE_SOURCE_KEYS) {
                    value
                } else {
                    rewriteMirrorHostInText(value, oldSourceUrl, newSourceUrl)
                }
            }
            is JSONObject -> {
                val copy = JSONObject()
                val ks = value.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    copy.put(k, rewriteValue(value.opt(k), isRootKey = null))
                }
                copy
            }
            is JSONArray -> {
                val copy = JSONArray()
                for (i in 0 until value.length()) {
                    copy.put(rewriteValue(value.opt(i), isRootKey = null))
                }
                copy
            }
            else -> value
        }

        val rootCopy = JSONObject()
        val keys = sourceObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            rootCopy.put(k, rewriteValue(sourceObj.opt(k), isRootKey = k))
        }
        return rootCopy
    }

    /**
     * Generically normalizes same-brand sibling-TLD mirror URLs (e.g. `https://www.site.old/...`
     * or `https://site.alt/...` -> `https://www.site.new/...`) onto [targetSourceUrl]'s active
     * origin whenever the registrable bare host shares the exact same two-label SLD (>=4 chars).
     * Strictly skips distinct subdomains (`cdn.*`, `img.*`, `api.*`) and unrelated domains, and
     * contains zero hardcoded third-party hostnames.
     */
    internal fun extractRegistrableSld(rawUrl: String): String? {
        val parsed = runCatching { java.net.URL(rawUrl.trim()) }.getOrNull() ?: return null
        val host = parsed.host.lowercase(java.util.Locale.US)
        if (host.isBlank()) return null
        val bareParts = host.removePrefix("www.").split('.')
        if (bareParts.size != 2) return null
        val sld = bareParts[0]
        val tld = bareParts[1]
        if (sld.length < 4 || !sld.all { it.isLetterOrDigit() || it == '-' }) return null
        if (tld.length !in 2..10 || !tld.all { it.isLetter() }) return null
        return sld
    }

    internal fun rewriteSiblingMirrorHostInText(
        text: String,
        targetSourceUrl: String,
    ): String {
        if (text.isBlank()) return text
        val parsedTarget = runCatching { java.net.URL(targetSourceUrl.trim()) }.getOrNull() ?: return text
        val targetHost = parsedTarget.host.lowercase(java.util.Locale.US)
        if (targetHost.isBlank()) return text
        val bareParts = targetHost.removePrefix("www.").split('.')
        if (bareParts.size != 2) return text
        val sld = bareParts[0]
        val tld = bareParts[1]
        if (sld.length < 4 || !sld.all { it.isLetterOrDigit() || it == '-' }) return text
        if (tld.length !in 2..10 || !tld.all { it.isLetter() }) return text
        if (!text.contains(sld, ignoreCase = true)) return text

        val targetScheme = parsedTarget.protocol.lowercase(java.util.Locale.US)
        val targetPortPart = if (parsedTarget.port > 0 && parsedTarget.port != 80 && parsedTarget.port != 443) {
            ":${parsedTarget.port}"
        } else {
            ""
        }
        val targetOrigin = "$targetScheme://$targetHost$targetPortPart"
        val pattern = Regex(
            """https?://((?:www\.)?${Regex.escape(sld)}\.[a-z]{2,10})(?::\d+)?(?![A-Za-z0-9._-])""",
            RegexOption.IGNORE_CASE,
        )
        return pattern.replace(text) { m ->
            val matchedHost = m.groupValues[1].lowercase(java.util.Locale.US)
            if (matchedHost == targetHost && m.value.equals(targetOrigin, ignoreCase = true)) {
                m.value
            } else {
                targetOrigin
            }
        }
    }

    internal fun rewriteSiblingMirrorsInSourceJson(
        sourceObj: JSONObject,
        targetSourceUrl: String,
    ): Pair<JSONObject, Boolean> {
        var changed = false
        fun rewriteValue(value: Any?, isRootKey: String? = null): Any? = when (value) {
            is String -> {
                if (isRootKey != null && isRootKey in NON_REWRITABLE_SOURCE_KEYS) {
                    value
                } else {
                    val next = rewriteSiblingMirrorHostInText(value, targetSourceUrl)
                    if (next != value) changed = true
                    next
                }
            }
            is JSONObject -> {
                val copy = JSONObject()
                val ks = value.keys()
                while (ks.hasNext()) {
                    val k = ks.next()
                    copy.put(k, rewriteValue(value.opt(k), isRootKey = null))
                }
                copy
            }
            is JSONArray -> {
                val copy = JSONArray()
                for (i in 0 until value.length()) {
                    copy.put(rewriteValue(value.opt(i), isRootKey = null))
                }
                copy
            }
            else -> value
        }

        val rootCopy = JSONObject()
        val keys = sourceObj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            rootCopy.put(k, rewriteValue(sourceObj.opt(k), isRootKey = k))
        }
        return rootCopy to changed
    }

    internal fun canonicalSourceKey(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        val parsed = runCatching { java.net.URL(trimmed) }.getOrNull()
        if (parsed != null && parsed.host.isNotBlank()) {
            val host = parsed.host.lowercase()
            val portPart = if (parsed.port > 0 && parsed.port != 80 && parsed.port != 443) ":${parsed.port}" else ""
            val path = parsed.path.orEmpty().trimEnd('/')
            return "$host$portPart$path"
        }
        return trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
            .lowercase()
    }
}
