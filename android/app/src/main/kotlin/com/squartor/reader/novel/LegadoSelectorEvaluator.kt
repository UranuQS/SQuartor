package com.squartor.reader.novel

import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.nodes.Element

/**
 * Pure stateless selector, JSONPath, lightweight XPath, and Legado regex cleanup evaluators
 * used by [LegadoRuleEngine].
 */
internal object LegadoSelectorEvaluator {
    // ── Lightweight XPath subset on Jsoup DOM (`//div[@id='content']//td/div`, `//div[2]/b/a/@href`, `//p[4]`) ──

    internal fun evalXPathString(root: Element, rawXPath: String, asHtml: Boolean): String {
        var xp = rawXPath.trim()
        var attr: String? = null
        when {
            xp.endsWith("/text()") -> {
                xp = xp.removeSuffix("/text()")
                attr = "text"
            }
            xp.contains("/@") -> {
                val idx = xp.lastIndexOf("/@")
                attr = xp.substring(idx + 2).trim()
                xp = xp.substring(0, idx)
            }
        }
        val elements = evalXPathElements(root, xp)
        return LegadoRuleEngine.extractFromElements(elements, attr, asHtml)
    }

    internal fun evalXPathElements(root: Element, rawXPath: String): List<Element> {
        val xp = rawXPath.trim().removePrefix(".")
        if (xp.isEmpty()) return listOf(root)
        // Tokenize into (isDescendant, stepSpec) pairs
        val steps = ArrayList<Pair<Boolean, String>>()
        var i = 0
        while (i < xp.length) {
            val isDescendant = if (xp.startsWith("//", i)) {
                i += 2
                true
            } else if (xp[i] == '/') {
                i += 1
                false
            } else {
                true
            }
            val start = i
            var bracketDepth = 0
            while (i < xp.length) {
                val ch = xp[i]
                if (ch == '[') bracketDepth++
                else if (ch == ']') bracketDepth = (bracketDepth - 1).coerceAtLeast(0)
                else if (ch == '/' && bracketDepth == 0) break
                i++
            }
            val token = xp.substring(start, i).trim()
            if (token.isNotEmpty()) steps.add(isDescendant to token)
        }
        var current: List<Element> = listOf(root)
        for ((isDescendant, step) in steps) {
            val next = ArrayList<Element>()
            val tagName = step.substringBefore('[').trim().ifEmpty { "*" }
            val predicate = if (step.contains('[')) step.substringAfter('[').substringBeforeLast(']').trim() else ""
            for (el in current) {
                val candidates = if (isDescendant) {
                    if (tagName == "*") el.allElements.filter { it !== el }
                    else el.getElementsByTag(tagName).filter { it !== el }
                } else {
                    if (tagName == "*") el.children().toList()
                    else el.children().filter { it.tagName().equals(tagName, ignoreCase = true) }
                }
                val filtered = filterXPathPredicate(candidates, predicate)
                next.addAll(filtered)
            }
            current = next
            if (current.isEmpty()) break
        }
        return current
    }

    private fun filterXPathPredicate(candidates: List<Element>, predicate: String): List<Element> {
        if (predicate.isEmpty() || candidates.isEmpty()) return candidates
        val oneBased = predicate.toIntOrNull()
        if (oneBased != null) {
            val idx = oneBased - 1
            return if (idx in candidates.indices) listOf(candidates[idx]) else emptyList()
        }
        val attrEq = Regex("""^@([a-zA-Z0-9_-]+)\s*=\s*['"]([^'"]*)['"]$""").matchEntire(predicate)
        if (attrEq != null) {
            val k = attrEq.groupValues[1]
            val v = attrEq.groupValues[2]
            return candidates.filter { it.attr(k) == v }
        }
        val attrContains = Regex("""^contains\(\s*@([a-zA-Z0-9_-]+)\s*,\s*['"]([^'"]*)['"]\s*\)$""").matchEntire(predicate)
        if (attrContains != null) {
            val k = attrContains.groupValues[1]
            val v = attrContains.groupValues[2]
            return candidates.filter { it.attr(k).contains(v) }
        }
        return candidates
    }

    internal fun applyIndexToken(list: List<Element>, idxToken: String?): List<Element> {
        if (idxToken.isNullOrBlank() || list.isEmpty()) return list
        val idx = idxToken.toIntOrNull() ?: return list
        val resolved = if (idx < 0) list.size + idx else idx
        return if (resolved in list.indices) listOf(list[resolved]) else emptyList()
    }

    internal fun applyExclusions(list: List<Element>, excludeSpec: String): List<Element> {
        if (excludeSpec.isBlank() || list.isEmpty()) return list
        val excluded = HashSet<Int>()
        for (tok in excludeSpec.split(':', ',', ' ')) {
            val n = tok.trim().toIntOrNull() ?: continue
            val resolved = if (n < 0) list.size + n else n
            if (resolved in list.indices) excluded.add(resolved)
        }
        if (excluded.isEmpty()) return list
        return list.filterIndexed { i, _ -> i !in excluded }
    }

    // ── Pure-Kotlin JSONPath subset (`$.a.b[*].c[-1]`, `$..name`, `$.data['a','b'][*]`) ──

    internal fun toJsonValue(payload: Any): Any? = when (payload) {
        is JSONObject, is JSONArray -> payload
        is String -> {
            val t = payload.trim()
            when {
                t.startsWith("{") -> runCatching { JSONObject(t) }.getOrNull()
                t.startsWith("[") -> runCatching { JSONArray(t) }.getOrNull()
                else -> null
            }
        }
        else -> null
    }


    internal fun evalJsonPathList(root: Any, rawPath: String): List<Any> {
        val path = rawPath.trim().removePrefix("$")
        if (path.isEmpty() || path == ".") {
            return when (root) {
                is JSONArray -> (0 until root.length()).mapNotNull { root.opt(it) }
                else -> listOf(root)
            }
        }
        var current: List<Any> = listOf(root)
        val tokens = tokenizeJsonPath(path)
        for (tok in tokens) {
            val next = ArrayList<Any>()
            for (node in current) {
                when {
                    tok.startsWith("..") -> {
                        val targetKey = tok.removePrefix("..")
                        collectRecursiveJsonKey(node, targetKey, next)
                    }
                    tok == "*" -> when (node) {
                        is JSONArray -> for (i in 0 until node.length()) node.opt(i)?.let { next.add(it) }
                        is JSONObject -> {
                            val keys = node.keys()
                            while (keys.hasNext()) node.opt(keys.next())?.let { next.add(it) }
                        }
                    }
                    tok.contains(',') -> {
                        val multiKeys = tok.split(',').map { it.trim().trim('\'', '"') }.filter { it.isNotEmpty() }
                        if (node is JSONObject) {
                            for (mk in multiKeys) {
                                if (node.has(mk) && !node.isNull(mk)) {
                                    when (val v = node.opt(mk)) {
                                        is JSONArray -> for (i in 0 until v.length()) v.opt(i)?.let { next.add(it) }
                                        null -> Unit
                                        else -> next.add(v)
                                    }
                                }
                            }
                        }
                    }
                    tok.toIntOrNull() != null -> {
                        val idx = tok.toInt()
                        if (node is JSONArray) {
                            val resolved = if (idx < 0) node.length() + idx else idx
                            if (resolved in 0 until node.length()) node.opt(resolved)?.let { next.add(it) }
                        }
                    }
                    else -> {
                        if (node is JSONObject && node.has(tok) && !node.isNull(tok)) {
                            val v = node.opt(tok)
                            if (v != null) next.add(v)
                        } else if (node is JSONArray) {
                            for (i in 0 until node.length()) {
                                val el = node.optJSONObject(i) ?: continue
                                if (el.has(tok) && !el.isNull(tok)) el.opt(tok)?.let { next.add(it) }
                            }
                        }
                    }
                }
            }
            current = next
            if (current.isEmpty()) break
        }
        if (current.size == 1 && current[0] is JSONArray) {
            val arr = current[0] as JSONArray
            return (0 until arr.length()).mapNotNull { arr.opt(it) }
        }
        return current
    }

    private fun collectRecursiveJsonKey(node: Any, key: String, out: MutableList<Any>) {
        when (node) {
            is JSONObject -> {
                if (node.has(key) && !node.isNull(key)) {
                    node.opt(key)?.let { out.add(it) }
                }
                val ks = node.keys()
                while (ks.hasNext()) {
                    val child = node.opt(ks.next()) ?: continue
                    if (child is JSONObject || child is JSONArray) {
                        collectRecursiveJsonKey(child, key, out)
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val child = node.opt(i) ?: continue
                    if (child is JSONObject || child is JSONArray) {
                        collectRecursiveJsonKey(child, key, out)
                    }
                }
            }
        }
    }

    internal fun evalJsonPathString(root: Any, rawPath: String): String {
        val items = evalJsonPathList(root, rawPath)
        if (items.isEmpty()) return ""
        return items.mapNotNull { item ->
            when (item) {
                JSONObject.NULL -> null
                is String -> item.trim().takeIf { it.isNotEmpty() }
                else -> item.toString().trim().takeIf { it.isNotEmpty() }
            }
        }.joinToString("\n")
    }

    private fun tokenizeJsonPath(path: String): List<String> {
        val tokens = ArrayList<String>()
        val cur = StringBuilder()
        var i = 0
        var nextIsRecursive = false
        while (i < path.length) {
            val ch = path[i]
            when {
                ch == '.' && i + 1 < path.length && path[i + 1] == '.' -> {
                    if (cur.isNotEmpty()) {
                        tokens.add(if (nextIsRecursive) "..${cur}" else cur.toString())
                        cur.setLength(0)
                    }
                    nextIsRecursive = true
                    i += 2
                    continue
                }
                ch == '.' -> {
                    if (cur.isNotEmpty()) {
                        tokens.add(if (nextIsRecursive) "..${cur}" else cur.toString())
                        cur.setLength(0)
                        nextIsRecursive = false
                    }
                }
                ch == '[' -> {
                    if (cur.isNotEmpty()) {
                        tokens.add(if (nextIsRecursive) "..${cur}" else cur.toString())
                        cur.setLength(0)
                        nextIsRecursive = false
                    }
                    val end = path.indexOf(']', i + 1)
                    if (end > i) {
                        val inner = path.substring(i + 1, end).trim().let {
                            if (it.contains(',')) it else it.trim('\'', '"')
                        }
                        if (inner.isNotEmpty()) tokens.add(inner)
                        i = end
                    }
                }
                else -> cur.append(ch)
            }
            i++
        }
        if (cur.isNotEmpty()) {
            tokens.add(if (nextIsRecursive) "..${cur}" else cur.toString())
        }
        return tokens
    }

    // ── Regex cleanup (`##pattern##replacement`) & exact extraction (`##pattern##replacement###`) ──

    internal data class RegexCleanup(
        val pattern: String,
        val replacement: String,
        val extractFirstOnly: Boolean,
    )

    internal fun splitRegexSuffix(rule: String): Pair<String, List<RegexCleanup>> {
        val idx = rule.indexOf("##")
        if (idx < 0) return rule to emptyList()
        val expr = rule.substring(0, idx).trim()
        val rest = rule.substring(idx + 2)
        val extractFirstOnly = rest.endsWith("###")
        val trimmedRest = if (extractFirstOnly) rest.removeSuffix("###") else rest
        val parts = trimmedRest.split("##")
        val pattern = parts.getOrNull(0).orEmpty()
        val replacement = parts.getOrNull(1).orEmpty()
        if (pattern.isEmpty()) return expr to emptyList()
        return expr to listOf(RegexCleanup(pattern, replacement, extractFirstOnly))
    }

    internal fun applyRegexCleanups(input: String, cleanups: List<RegexCleanup>): String {
        var out = input
        for (c in cleanups) {
            out = runCatching {
                val rx = Regex(c.pattern)
                if (c.extractFirstOnly) {
                    val m = rx.find(out) ?: return@runCatching ""
                    if (c.replacement.isEmpty()) {
                        m.value
                    } else {
                        expandRegexReplacement(c.replacement, m)
                    }
                } else {
                    rx.replace(out, c.replacement)
                }
            }.getOrDefault(out)
        }
        return out.trim()
    }

    private fun expandRegexReplacement(template: String, match: MatchResult): String {
        return Regex("""\$(\d+)""").replace(template) { m ->
            val grp = m.groupValues[1].toIntOrNull() ?: 0
            match.groupValues.getOrNull(grp).orEmpty()
        }
    }

    internal fun splitTopLevel(input: String, delimiter: String): List<String> {
        val out = ArrayList<String>()
        var depthParen = 0
        var depthBracket = 0
        var last = 0
        var i = 0
        while (i <= input.length - delimiter.length) {
            val ch = input[i]
            when (ch) {
                '(' -> depthParen++
                ')' -> depthParen = (depthParen - 1).coerceAtLeast(0)
                '[' -> depthBracket++
                ']' -> depthBracket = (depthBracket - 1).coerceAtLeast(0)
            }
            if (depthParen == 0 && depthBracket == 0 && input.startsWith(delimiter, i)) {
                out.add(input.substring(last, i))
                i += delimiter.length
                last = i
                continue
            }
            i++
        }
        out.add(input.substring(last))
        return out
    }
}
