package com.squartor.reader.data

import com.squartor.reader.data.EpubHtmlBlockParser.FootnoteExtractionResult
import com.squartor.reader.data.EpubStreamEngine.CssDeclarations
import com.squartor.reader.data.EpubStreamEngine.CssRule
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.math.max

internal fun EpubHtmlBlockParser.extractMediaSrc(element: Element): String? {
    val tag = element.tagName().lowercase()
    if (tag == "img") {
        val srcsetUrl = element.attr("srcset")
            .substringBefore(',')
            .trim()
            .substringBefore(' ')
            .trim()
        return element.attr("src")
            .ifBlank { element.attr("data-src") }
            .ifBlank { element.attr("data-original") }
            .ifBlank { srcsetUrl }
            .takeIf { it.isNotBlank() }
    }
    if (tag == "image") {
        return element.attr("href")
            .ifBlank { element.attr("xlink:href") }
            .ifBlank {
                element.attributes().firstOrNull { it.key.endsWith(":href") }?.value ?: ""
            }
            .takeIf { it.isNotBlank() }
    }
    if (tag == "svg") {
        val imageEl = element.selectFirst("image") ?: return null
        return extractMediaSrc(imageEl)
    }
    return null
}

internal fun EpubHtmlBlockParser.extractCssBackgroundImage(doc: Document, body: Element): String? {
    val urlRegex = Regex(
        """background(?:-image)?\s*:\s*[^;}]*url\(\s*['"]?([^'")]+)['"]?\s*\)""",
        RegexOption.IGNORE_CASE
    )
    val bodyStyle = body.attr("style")
    urlRegex.find(bodyStyle)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    for (child in body.children()) {
        val style = child.attr("style")
        urlRegex.find(style)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    for (styleEl in doc.select("style")) {
        urlRegex.find(styleEl.data())?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    return null
}

internal fun EpubHtmlBlockParser.hasDirectBlockChild(element: Element): Boolean {
    return element.children().any { child ->
        blockTags.contains(child.tagName().lowercase())
    }
}

internal fun EpubHtmlBlockParser.matchesElementAnchor(el: Element, anchor: String): Boolean {
    if (anchor.startsWith("@title:")) {
        val tag = el.tagName().lowercase()
        if (!headingTags.contains(tag)) return false
        val targetTitle = cleanInlineText(anchor.removePrefix("@title:"))
        return targetTitle.isNotEmpty() && cleanInlineText(el.text()) == targetTitle
    }
    val id = el.id().trim()
    val name = el.attr("name").trim()
    return id == anchor || name == anchor
}

internal fun EpubHtmlBlockParser.hasAnchorInTree(root: Element, anchor: String): Boolean {
    if (matchesElementAnchor(root, anchor)) return true
    for (el in root.allElements) {
        if (matchesElementAnchor(el, anchor)) return true
    }
    return false
}

internal fun EpubHtmlBlockParser.computeSelectorSpecificity(simpleSelector: String): Int {
    var score = 0
    var idx = 0
    if (simpleSelector.isNotEmpty() && simpleSelector[0] != '.' && simpleSelector[0] != '#') {
        score += 1
    }
    while (idx < simpleSelector.length) {
        when (simpleSelector[idx]) {
            '#' -> score += 100
            '.' -> score += 10
        }
        idx++
    }
    return score
}

internal fun EpubHtmlBlockParser.parseCssBackgroundImageUrl(rawValue: String, cssBaseDir: String?): String? {
    val rawUrl = cssUrlRegex.find(rawValue)?.groupValues?.getOrNull(1)?.trim() ?: return null
    if (rawUrl.isEmpty() || rawUrl.equals("none", ignoreCase = true)) return null
    val lower = rawUrl.substringBefore('#').substringBefore('?').lowercase()
    if (lower.endsWith(".ttf") || lower.endsWith(".otf") || lower.endsWith(".woff") ||
        lower.endsWith(".woff2") || lower.endsWith(".eot") || lower.endsWith(".css") ||
        lower.endsWith(".js") || lower.startsWith("data:font")
    ) {
        return null
    }
    if (rawUrl.startsWith("data:", ignoreCase = true) ||
        rawUrl.startsWith("http://", ignoreCase = true) ||
        rawUrl.startsWith("https://", ignoreCase = true) ||
        rawUrl.startsWith("sq-epub://", ignoreCase = true) ||
        rawUrl.startsWith("sq-cbz://", ignoreCase = true) ||
        rawUrl.startsWith("sq-mobi://", ignoreCase = true) ||
        rawUrl.startsWith("file://", ignoreCase = true) ||
        rawUrl.startsWith("/")
    ) {
        return rawUrl
    }
    return if (cssBaseDir != null) {
        val resolved = EpubMediaAndResourceReader.resolveEpubHref(cssBaseDir, rawUrl).substringBefore('#')
        if (resolved.isNotEmpty()) "/$resolved" else null
    } else {
        rawUrl
    }
}

internal fun EpubHtmlBlockParser.parseCssDeclarations(declText: String, cssBaseDir: String? = null): CssDeclarations {
    val out = CssDeclarations()
    for (rawProp in declText.split(';')) {
        val colonIdx = rawProp.indexOf(':')
        if (colonIdx <= 0) continue
        val prop = rawProp.substring(0, colonIdx).trim().lowercase()
        val value = rawProp.substring(colonIdx + 1)
            .replace("!important", "", ignoreCase = true)
            .trim()
        if (value.isEmpty()) continue
        when (prop) {
            "color" -> parseCssColor(value)?.let { out.colorArgb = it }
            "text-align" -> when (value.lowercase()) {
                "center", "-webkit-center" -> out.align = "center"
                "right", "end" -> out.align = "right"
                "left", "start", "justify" -> out.align = "left"
            }
            "font-weight" -> {
                val lower = value.lowercase()
                if (lower == "bold" || lower == "bolder" || (lower.toIntOrNull()?.let { it >= 600 } == true)) {
                    out.bold = true
                } else if (lower == "normal" || lower == "lighter" || (lower.toIntOrNull()?.let { it in 100..500 } == true)) {
                    out.bold = false
                }
            }
            "font-style" -> {
                val lower = value.lowercase()
                if (lower == "italic" || lower == "oblique") {
                    out.italic = true
                } else if (lower == "normal") {
                    out.italic = false
                }
            }
            "text-decoration", "text-decoration-line" -> {
                val lower = value.lowercase()
                if (lower.contains("underline")) out.underline = true
                if (lower.contains("line-through")) out.strikethrough = true
                if (lower == "none") {
                    out.underline = false
                    out.strikethrough = false
                }
            }
            "font-size" -> parseCssFontScale(value)?.let { out.fontScale = it }
            "text-indent" -> {
                val lower = value.lowercase()
                if (Regex("""^0+(?:\.0+)?(?:px|em|rem|pt|%|pc|ex|ch)?$""").matches(lower)) {
                    out.noIndent = true
                } else if (Regex("""^[1-9]\d*(?:\.\d+)?(?:em|rem|px|pt|%)""").containsMatchIn(lower)) {
                    out.noIndent = false
                }
            }
            "display" -> if (value.equals("none", ignoreCase = true)) {
                out.displayNone = true
            } else {
                out.displayNone = false
            }
            "background-image", "background" -> {
                parseCssBackgroundImageUrl(value, cssBaseDir)?.let { out.backgroundImageHref = it }
            }
            "width" -> parseCssLength(value)?.let { out.width = it }
            "height" -> parseCssLength(value)?.let { out.height = it }
            "max-width" -> parseCssLength(value)?.let { out.maxWidth = it }
            "max-height" -> parseCssLength(value)?.let { out.maxHeight = it }
        }
    }
    return out
}

internal fun EpubHtmlBlockParser.parseHtmlDimensionAttr(rawValue: String): CssLength? {
    val v = rawValue.trim()
    if (v.isEmpty()) return null
    parseCssLength(v)?.let { return it }
    return v.toFloatOrNull()
        ?.takeIf { it.isFinite() && it > 0f }
        ?.let { CssLength(it, CssLengthUnit.PX) }
}

internal fun EpubHtmlBlockParser.isConcreteLength(len: CssLength?): Boolean =
    len != null && len.unit != CssLengthUnit.AUTO && len.unit != CssLengthUnit.NONE && len.value > 0f

internal fun EpubHtmlBlockParser.isFullPercent(len: CssLength?): Boolean =
    len != null &&
        (len.unit == CssLengthUnit.PERCENT || len.unit == CssLengthUnit.VW || len.unit == CssLengthUnit.VH) &&
        len.value >= 99f

internal fun EpubHtmlBlockParser.isConstrainingLength(len: CssLength?): Boolean =
    isConcreteLength(len) && !isFullPercent(len)

internal fun EpubHtmlBlockParser.resolveImageSizeHint(
    element: Element,
    elCss: CssDeclarations,
    cssRules: List<CssRule>,
): ImageSizeHint? {
    var width = elCss.width
    var height = elCss.height
    var maxWidth = elCss.maxWidth
    var maxHeight = elCss.maxHeight

    // HTML presentational width/height attributes serve as fallback when CSS doesn't specify them.
    if (width == null) {
        parseHtmlDimensionAttr(element.attr("width"))?.let { width = it }
    }
    if (height == null) {
        parseHtmlDimensionAttr(element.attr("height"))?.let { height = it }
    }

    // For <svg><image .../></svg>, inherit inner <image> dimensions only when <svg> itself has none.
    if (element.tagName().equals("svg", ignoreCase = true) &&
        !isConcreteLength(width) && !isConcreteLength(height) &&
        !isConcreteLength(maxWidth) && !isConcreteLength(maxHeight)
    ) {
        val innerImg = element.selectFirst("image")
        if (innerImg != null) {
            val innerCss = resolveElementCssDeclarations(innerImg, cssRules)
            if (width == null) width = innerCss.width ?: parseHtmlDimensionAttr(innerImg.attr("width"))
            if (height == null) height = innerCss.height ?: parseHtmlDimensionAttr(innerImg.attr("height"))
            if (maxWidth == null) maxWidth = innerCss.maxWidth
            if (maxHeight == null) maxHeight = innerCss.maxHeight
        }
    }

    // Propagate constraining width/max-width/height from an immediate dedicated image wrapper
    // (e.g. `<div style="width: 15%"><img style="width: 100%" /></div>`).
    val parent = element.parent()
    if (parent != null && parent.tagName().lowercase() in setOf("p", "div", "span", "figure", "a")) {
        val parentHasText = parent.ownText().trim().isNotEmpty()
        if (!parentHasText) {
            val parentCss = resolveElementCssDeclarations(parent, cssRules)
            val pWidth = parentCss.width
            val pMaxWidth = parentCss.maxWidth
            val pHeight = parentCss.height
            val pMaxHeight = parentCss.maxHeight

            if (isConstrainingLength(pWidth)) {
                if (width != null && width.unit == CssLengthUnit.PERCENT && pWidth!!.unit == CssLengthUnit.PERCENT) {
                    width = CssLength(width.value * pWidth.value / 100f, CssLengthUnit.PERCENT)
                } else if (isFullPercent(width)) {
                    width = pWidth
                } else if (!isConcreteLength(width) && !isConcreteLength(maxWidth)) {
                    maxWidth = pWidth
                }
            }
            if (isConstrainingLength(pMaxWidth) && !isConcreteLength(maxWidth)) {
                maxWidth = pMaxWidth
            }
            if (isConstrainingLength(pHeight)) {
                if (height != null && height.unit == CssLengthUnit.PERCENT && pHeight!!.unit == CssLengthUnit.PERCENT) {
                    height = CssLength(height.value * pHeight.value / 100f, CssLengthUnit.PERCENT)
                } else if (isFullPercent(height)) {
                    height = pHeight
                } else if (!isConcreteLength(height) && !isConcreteLength(maxHeight)) {
                    maxHeight = pHeight
                }
            }
            if (isConstrainingLength(pMaxHeight) && !isConcreteLength(maxHeight)) {
                maxHeight = pMaxHeight
            }
        }
    }

    val cleanW = width?.takeIf { isConcreteLength(it) }
    val cleanH = height?.takeIf { isConcreteLength(it) }
    val cleanMaxW = maxWidth?.takeIf { isConcreteLength(it) }
    val cleanMaxH = maxHeight?.takeIf { isConcreteLength(it) }
    if (cleanW == null && cleanH == null && cleanMaxW == null && cleanMaxH == null) {
        return null
    }
    return ImageSizeHint(
        width = cleanW,
        height = cleanH,
        maxWidth = cleanMaxW,
        maxHeight = cleanMaxH,
    )
}

internal fun EpubHtmlBlockParser.parseCssFontScale(rawValue: String): Float? {
    val v = rawValue.trim().lowercase()
    when (v) {
        "xx-small" -> return 0.78f
        "x-small" -> return 0.82f
        "small", "smaller" -> return 0.88f
        "medium" -> return 1.0f
        "large", "larger" -> return 1.15f
        "x-large" -> return 1.32f
        "xx-large" -> return 1.50f
    }
    return when {
        v.endsWith("rem") -> v.removeSuffix("rem").toFloatOrNull()?.coerceIn(0.75f, 1.65f)
        v.endsWith("em") -> v.removeSuffix("em").toFloatOrNull()?.coerceIn(0.75f, 1.65f)
        v.endsWith("%") -> v.removeSuffix("%").toFloatOrNull()?.let { (it / 100f).coerceIn(0.75f, 1.65f) }
        v.endsWith("px") -> v.removeSuffix("px").toFloatOrNull()?.let { (it / 16f).coerceIn(0.75f, 1.65f) }
        v.endsWith("pt") -> v.removeSuffix("pt").toFloatOrNull()?.let { (it / 12f).coerceIn(0.75f, 1.65f) }
        else -> null
    }
}

internal fun EpubHtmlBlockParser.matchesSimpleSelector(el: Element, simple: String): Boolean {
    if (simple.isEmpty()) return false
    val elTag = el.tagName().lowercase()
    val elId = el.id()
    val elClasses = el.classNames()

    var i = 0
    if (simple[0] != '.' && simple[0] != '#') {
        var end = 0
        while (end < simple.length && simple[end] != '.' && simple[end] != '#') end++
        val targetTag = simple.substring(0, end)
        if (targetTag != "*" && !elTag.equals(targetTag, ignoreCase = true)) return false
        i = end
    }
    while (i < simple.length) {
        val marker = simple[i]
        var end = i + 1
        while (end < simple.length && simple[end] != '.' && simple[end] != '#') end++
        val token = simple.substring(i + 1, end)
        if (token.isEmpty()) return false
        when (marker) {
            '#' -> if (!elId.equals(token, ignoreCase = false)) return false
            '.' -> if (!elClasses.contains(token) && elClasses.none { it.equals(token, ignoreCase = true) }) return false
        }
        i = end
    }
    return true
}

internal fun EpubHtmlBlockParser.matchesCssSelectorChain(el: Element, chain: List<String>): Boolean {
    if (chain.isEmpty()) return false
    if (!matchesSimpleSelector(el, chain.last())) return false
    if (chain.size == 1) return true
    var chainIdx = chain.size - 2
    var cur: Element? = el.parent()
    while (chainIdx >= 0 && cur != null) {
        if (matchesSimpleSelector(cur, chain[chainIdx])) {
            chainIdx--
        }
        cur = cur.parent()
    }
    return chainIdx < 0
}

internal fun EpubHtmlBlockParser.mergeDeclarationsInto(target: CssDeclarations, src: CssDeclarations) {
    src.colorArgb?.let { target.colorArgb = it }
    src.align?.let { target.align = it }
    src.bold?.let { target.bold = it }
    src.italic?.let { target.italic = it }
    src.underline?.let { target.underline = it }
    src.strikethrough?.let { target.strikethrough = it }
    src.fontScale?.let { target.fontScale = it }
    src.noIndent?.let { target.noIndent = it }
    src.displayNone?.let { target.displayNone = it }
    src.backgroundImageHref?.let { target.backgroundImageHref = it }
    src.width?.let { target.width = it }
    src.height?.let { target.height = it }
    src.maxWidth?.let { target.maxWidth = it }
    src.maxHeight?.let { target.maxHeight = it }
}

internal fun EpubHtmlBlockParser.resolveElementCssDeclarations(el: Element, cssRules: List<CssRule>): CssDeclarations {
    val merged = CssDeclarations()
    if (cssRules.isNotEmpty()) {
        val matched = mutableListOf<CssRule>()
        for (rule in cssRules) {
            if (matchesCssSelectorChain(el, rule.selectorChain)) {
                matched.add(rule)
            }
        }
        if (matched.size > 1) {
            matched.sortWith(compareBy<CssRule> { it.specificity }.thenBy { it.order })
        }
        for (rule in matched) {
            mergeDeclarationsInto(merged, rule.decl)
        }
    }
    if (el.tagName().equals("font", ignoreCase = true)) {
        val fontColor = el.attr("color").trim()
        if (fontColor.isNotEmpty()) {
            parseCssColor(fontColor)?.let { merged.colorArgb = it }
        }
        val fontSizeAttr = el.attr("size").trim().toIntOrNull()
        if (fontSizeAttr != null) {
            merged.fontScale = when (fontSizeAttr.coerceIn(1, 7)) {
                1 -> 0.78f
                2 -> 0.88f
                3 -> 1.0f
                4 -> 1.15f
                5 -> 1.32f
                6 -> 1.48f
                else -> 1.60f
            }
        }
    }
    val inlineStyle = el.attr("style")
    if (inlineStyle.isNotEmpty()) {
        mergeDeclarationsInto(merged, parseCssDeclarations(inlineStyle))
    }
    return merged
}

internal fun EpubHtmlBlockParser.inlineKindsForElement(el: Element, elCss: CssDeclarations): Set<InlineStyleKind> {
    val tag = el.tagName().lowercase()
    val kinds = LinkedHashSet<InlineStyleKind>()
    when (tag) {
        "b", "strong" -> kinds.add(InlineStyleKind.BOLD)
        "i", "em", "cite", "dfn", "var" -> kinds.add(InlineStyleKind.ITALIC)
        "u", "ins" -> kinds.add(InlineStyleKind.UNDERLINE)
        "s", "strike", "del" -> kinds.add(InlineStyleKind.STRIKETHROUGH)
        "code", "kbd", "samp", "tt" -> kinds.add(InlineStyleKind.CODE)
    }
    if (elCss.bold == true) kinds.add(InlineStyleKind.BOLD)
    if (elCss.italic == true) kinds.add(InlineStyleKind.ITALIC)
    if (elCss.underline == true) kinds.add(InlineStyleKind.UNDERLINE)
    if (elCss.strikethrough == true) kinds.add(InlineStyleKind.STRIKETHROUGH)
    for (cls in el.classNames()) {
        when (cls.lowercase()) {
            "bold", "strong", "fw-bold", "font-bold" -> kinds.add(InlineStyleKind.BOLD)
            "italic", "em", "fst-italic" -> kinds.add(InlineStyleKind.ITALIC)
            "underline" -> kinds.add(InlineStyleKind.UNDERLINE)
            "strikethrough", "line-through" -> kinds.add(InlineStyleKind.STRIKETHROUGH)
            "code", "monospace" -> kinds.add(InlineStyleKind.CODE)
        }
    }
    return kinds
}

internal fun EpubHtmlBlockParser.detectElementAlign(element: Element, cssRules: List<CssRule>): String? {
    var cur: Element? = element
    var depth = 0
    while (cur != null && depth < 3) {
        val tag = cur.tagName().lowercase()
        if (tag == "body" || tag == "html") break
        val alignAttr = cur.attr("align").trim().lowercase()
        if (alignAttr == "center" || alignAttr == "right") return alignAttr
        if (alignAttr == "left" || alignAttr == "justify") return null
        val css = resolveElementCssDeclarations(cur, cssRules)
        when (css.align) {
            "center", "right" -> return css.align
            "left" -> return null
        }
        for (cls in cur.classNames()) {
            when (cls.lowercase()) {
                "center", "text-center", "align-center", "duokan-image-single" -> return "center"
                "right", "text-right", "align-right" -> return "right"
            }
        }
        cur = cur.parent()
        depth++
    }
    return null
}

internal fun EpubHtmlBlockParser.detectElementNoIndent(element: Element, cssRules: List<CssRule>): Boolean {
    var cur: Element? = element
    var depth = 0
    while (cur != null && depth < 3) {
        val tag = cur.tagName().lowercase()
        if (tag == "body" || tag == "html") break
        val css = resolveElementCssDeclarations(cur, cssRules)
        if (css.noIndent != null) return css.noIndent == true
        for (cls in cur.classNames()) {
            val lower = cls.lowercase()
            if (lower == "noindent" || lower == "no-indent" || lower == "text-noindent") {
                return true
            }
        }
        cur = cur.parent()
        depth++
    }
    return false
}

internal fun EpubHtmlBlockParser.looksLikeChapterOrTocNavLink(rawAnchorText: String): Boolean {
    return chapterNavAnchorRegex.containsMatchIn(rawAnchorText.trim())
}

internal fun EpubHtmlBlockParser.extractFootnoteDefinitionsDetailed(root: Element): FootnoteExtractionResult {
    val out = LinkedHashMap<String, String>()
    val hiddenElements: MutableSet<Element> = Collections.newSetFromMap(IdentityHashMap())
    val referencedIds = HashSet<String>()
    val sourceRefIdsByTarget = HashMap<String, MutableSet<String>>()
    for (a in root.select("a[href*=#]")) {
        val frag = EpubMediaAndResourceReader.decodeLooseUriComponent(a.attr("href").substringAfter('#')).trim()
        if (frag.isNotEmpty()) {
            referencedIds.add(frag)
            referencedIds.add(frag.lowercase())
            val selfId = a.id().ifBlank { a.parent()?.id().orEmpty() }.trim()
            if (selfId.isNotEmpty()) {
                sourceRefIdsByTarget.getOrPut(frag.lowercase()) { HashSet() }.add(selfId.lowercase())
            }
        }
    }
    val noteIdRegex = Regex(
        """^(fn|note|footnote|endnote|zhushi|zhu|fnote|comment|ftn)[_-]?\d+""",
        RegexOption.IGNORE_CASE,
    )
    val allWithId = root.select("[id], a[name]")
    for (el in allWithId) {
        val rawId = el.id().ifBlank { el.attr("name") }.trim()
        if (rawId.isEmpty()) continue
        val tag = el.tagName().lowercase()
        val isExplicitNoteContainer = isFootnoteContainer(el) ||
            el.parents().any { isFootnoteContainer(it) } ||
            noteIdRegex.containsMatchIn(rawId) ||
            rawId.contains("footnote", ignoreCase = true) ||
            rawId.contains("endnote", ignoreCase = true)
        val isReferencedTarget = referencedIds.contains(rawId) || referencedIds.contains(rawId.lowercase())
        if (!isExplicitNoteContainer && !isReferencedTarget) continue

        // Avoid matching inline anchors, chapter headings, or section wrappers when only ID-referenced
        if (!isExplicitNoteContainer) {
            if (tag == "a" || headingTags.contains(tag)) continue
            if (el.selectFirst("h1, h2, h3, h4, h5, h6") != null) continue
            val sourceBackIds = sourceRefIdsByTarget[rawId.lowercase()].orEmpty()
            val hasBacklink = el.select("a[href]").any { link ->
                if (link === el) return@any false
                val lt = link.text().trim()
                val lcls = link.attr("class").lowercase()
                val lrole = (link.attr("epub:type") + " " + link.attr("role")).lowercase()
                val lfrag = EpubMediaAndResourceReader.decodeLooseUriComponent(
                    link.attr("href").substringAfter('#', "")
                ).trim().lowercase()
                lt == "↩" || lt == "↑" || lt == "▲" || lt == "返回" || lt == "[返回]" ||
                    lcls.contains("backlink") || lrole.contains("backlink") ||
                    (lfrag.isNotEmpty() && sourceBackIds.contains(lfrag))
            }
            val inNoteParent = el.parents().any { p ->
                val pMeta = "${p.tagName()} ${p.className()} ${p.id()} ${p.attr("epub:type")}".lowercase()
                p.tagName().equals("aside", ignoreCase = true) ||
                    pMeta.contains("footnote") || pMeta.contains("endnote") ||
                    pMeta.contains("notes") || pMeta.contains("zhushi")
            }
            val isLeafNoteItem = tag == "li" || tag == "p" || tag == "aside" || tag == "dd" || tag == "div"
            if (!hasBacklink && !inNoteParent && !isLeafNoteItem) continue
        }

        // Avoid matching giant section wrappers unless it's specifically a footnote container
        val text = cleanFootnoteElementText(el)
        if (text.isNotEmpty() && text.length <= 2000) {
            out.putIfAbsent(rawId, text)
            out.putIfAbsent(rawId.lowercase(), text)
            if (isExplicitNoteContainer || el.select("p").size <= 3) {
                hiddenElements.add(el)
            }
        }
    }
    return FootnoteExtractionResult(notes = out, hiddenElements = hiddenElements)
}

internal fun EpubHtmlBlockParser.cleanFootnoteElementText(element: Element): String {
    val clone = element.clone()
    // Strip back-reference anchors (↩, ↑, 返回)
    for (a in clone.select("a")) {
        val t = a.text().trim()
        val cls = a.attr("class").lowercase()
        val role = (a.attr("epub:type") + " " + a.attr("role")).lowercase()
        if (t == "↩" || t == "↑" || t == "▲" || t == "返回" || t == "[返回]" ||
            cls.contains("backlink") || role.contains("backlink")
        ) {
            a.remove()
        }
    }
    val paragraphs = clone.select("p")
    val raw = if (paragraphs.size > 1) {
        paragraphs.map { cleanInlineText(it.text()) }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    } else {
        cleanInlineText(clone.text())
    }
    return raw.trim()
}

internal fun EpubHtmlBlockParser.isFootnoteContainer(element: Element): Boolean {
    val tag = element.tagName().lowercase()
    val epubType = listOf(
        element.attr("epub:type"),
        element.attr("type"),
        element.attr("role"),
    ).joinToString(" ").lowercase()
    if (epubType.contains("noteref")) return false
    val marker = listOf(
        tag,
        epubType,
        element.attr("class"),
        element.id(),
    ).joinToString(" ").lowercase()
    return (tag == "aside" && (marker.contains("footnote") || marker.contains("endnote") || marker.contains("note"))) ||
        marker.contains("doc-footnote") ||
        marker.contains("doc-endnote") ||
        marker.contains("footnotes") ||
        marker.contains("duokan-footnote-content") ||
        marker.contains("duokan-footnote-item") ||
        marker.contains("endnote") ||
        marker.contains("sq-footnote-body")
}

internal fun EpubHtmlBlockParser.isAnnotationMarkerMedia(element: Element): Boolean {
    val mediaHref = extractMediaSrc(element) ?: ""
    val source = listOf(
        mediaHref,
        element.attr("alt"),
        element.attr("title"),
        element.attr("class"),
        element.id(),
    ).joinToString(" ").lowercase()
    val parent = element.parent()
    val parentText = if (parent != null) {
        listOf(
            parent.attr("class"),
            parent.id(),
            parent.attr("epub:type"),
            parent.attr("type"),
            parent.attr("role"),
        ).joinToString(" ").lowercase()
    } else {
        ""
    }
    val markerText = "$source $parentText"
    val looksLikeNote = Regex("""(footnote|noteref|note|annotation|marker|kobo|duokan|kindle)""").containsMatchIn(markerText) ||
        markerText.contains("注") || markerText.contains("脚") || markerText.contains("註")
    if (!looksLikeNote) return false

    val width = element.attr("width").toDoubleOrNull()
    val height = element.attr("height").toDoubleOrNull()
    if (width != null && height != null) {
        return width <= 96.0 && height <= 96.0
    }
    return Regex("""(^|/)(note|footnote|noteref|marker)\.(png|jpe?g|gif|webp|svg)$""")
        .containsMatchIn(mediaHref.lowercase())
}

internal fun EpubHtmlBlockParser.cleanInlineText(input: String): String {
    return normalizeReaderPunctuation(input.replace('\u00A0', ' '))
        .replace(Regex("""[ \t\r\n]+"""), " ")
        .trim()
}

/**
 * 归一化所有 EPUB 注释角标：
 * - 剥离圆圈数字（①..⑳、⑴..⒇、❶..❿、➀..➉、㉑..㉟、㊱..㊿）、全角数字与括号；
 * - 带编号的注释统一提取为纯数字（如 `"1"`、`"2"`）；无编号注释统一归为 `"注"`。
 */

internal fun EpubHtmlBlockParser.countHtmlVisibleAndPureChars(html: String): Pair<Int, Int> {
    val len = html.length
    if (len == 0) return 0 to 0
    var total = 0
    var pure = 0
    var i = 0
    var skipUntilCloseTag: String? = null
    while (i < len) {
        val ch = html[i]
        if (ch == '<') {
            val tagClose = html.indexOf('>', i + 1)
            if (tagClose < 0) break
            if (skipUntilCloseTag != null) {
                if (html.regionMatches(i + 1, skipUntilCloseTag, 0, skipUntilCloseTag.length, ignoreCase = true)) {
                    skipUntilCloseTag = null
                }
            } else {
                if (html.regionMatches(i + 1, "head", 0, 4, ignoreCase = true) &&
                    (i + 5 < len && (html[i + 5] == '>' || html[i + 5].isWhitespace()))
                ) {
                    skipUntilCloseTag = "/head"
                } else if (html.regionMatches(i + 1, "script", 0, 6, ignoreCase = true) &&
                    (i + 7 < len && (html[i + 7] == '>' || html[i + 7].isWhitespace()))
                ) {
                    skipUntilCloseTag = "/script"
                } else if (html.regionMatches(i + 1, "style", 0, 5, ignoreCase = true) &&
                    (i + 6 < len && (html[i + 6] == '>' || html[i + 6].isWhitespace()))
                ) {
                    skipUntilCloseTag = "/style"
                }
            }
            i = tagClose + 1
            continue
        }
        if (skipUntilCloseTag != null) {
            i++
            continue
        }
        if (ch == '&') {
            val semi = html.indexOf(';', i + 1)
            if (semi > i && semi - i <= 10) {
                val entity = html.substring(i + 1, semi).lowercase()
                if (entity != "nbsp") {
                    total++
                }
                i = semi + 1
                continue
            }
        }
        if (!ch.isWhitespace() && ch != '\u00A0') {
            total++
            if (TxtStreamEngine.isPureTextChar(ch)) {
                pure++
            }
        }
        i++
    }
    return total to pure
}
