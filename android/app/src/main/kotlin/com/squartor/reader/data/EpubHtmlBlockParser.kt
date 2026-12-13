package com.squartor.reader.data

import com.squartor.reader.data.EpubStreamEngine.CssDeclarations
import com.squartor.reader.data.EpubStreamEngine.CssRule
import com.squartor.reader.model.ReaderChapter
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object EpubHtmlBlockParser {

    private val cssCacheLock = Any()

    private val cssRuleCache = object : LinkedHashMap<String, List<CssRule>>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<CssRule>>?): Boolean = size > 48
    }

    private val ignoredTags = setOf("script", "style", "noscript", "template", "head")

    internal val headingTags = setOf("h1", "h2", "h3", "h4", "h5", "h6")

    private val containerTags = setOf(
        "body", "main", "article", "section", "header", "footer",
        "aside", "nav", "div", "figure", "figcaption", "ul", "ol", "dl"
    )

    internal val blockTags = headingTags + containerTags + setOf(
        "p", "li", "dt", "dd", "blockquote", "pre", "table", "tr", "hr", "img", "svg", "image"
    )

    private val linkTagRegex = Regex("""<link\b([^>]*)>""", RegexOption.IGNORE_CASE)

    private val linkAttrRelRegex = Regex("""\brel\s*=\s*["']?([^"'\s>]+)""", RegexOption.IGNORE_CASE)

    private val linkAttrHrefRegex = Regex("""\bhref\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private val linkAttrTypeRegex = Regex("""\btype\s*=\s*["']?([^"'\s>]+)""", RegexOption.IGNORE_CASE)

    private val cssCommentRegex = Regex("""/\*[\s\S]*?\*/""")

    internal val cssUrlRegex = Regex("""url\(\s*['"]?([^'")]+)['"]?\s*\)""", RegexOption.IGNORE_CASE)

    private val cssColorMap = mapOf(
        "black" to 0xFF000000.toInt(),
        "white" to 0xFFFFFFFF.toInt(),
        "red" to 0xFFFF0000.toInt(),
        "crimson" to 0xFFDC143C.toInt(),
        "darkred" to 0xFF8B0000.toInt(),
        "firebrick" to 0xFFB22222.toInt(),
        "indianred" to 0xFFCD5C5C.toInt(),
        "coral" to 0xFFFF7F50.toInt(),
        "tomato" to 0xFFFF6347.toInt(),
        "orangered" to 0xFFFF4500.toInt(),
        "orange" to 0xFFFFA500.toInt(),
        "darkorange" to 0xFFFF8C00.toInt(),
        "gold" to 0xFFFFD700.toInt(),
        "goldenrod" to 0xFFDAA520.toInt(),
        "darkgoldenrod" to 0xFFB8860B.toInt(),
        "yellow" to 0xFFFFFF00.toInt(),
        "green" to 0xFF008000.toInt(),
        "darkgreen" to 0xFF006400.toInt(),
        "forestgreen" to 0xFF228B22.toInt(),
        "seagreen" to 0xFF2E8B57.toInt(),
        "olive" to 0xFF808000.toInt(),
        "lime" to 0xFF00FF00.toInt(),
        "teal" to 0xFF008080.toInt(),
        "cyan" to 0xFF00FFFF.toInt(),
        "aqua" to 0xFF00FFFF.toInt(),
        "darkcyan" to 0xFF008B8B.toInt(),
        "lightseagreen" to 0xFF20B2AA.toInt(),
        "blue" to 0xFF0000FF.toInt(),
        "darkblue" to 0xFF00008B.toInt(),
        "mediumblue" to 0xFF0000CD.toInt(),
        "royalblue" to 0xFF4169E1.toInt(),
        "dodgerblue" to 0xFF1E90FF.toInt(),
        "deepskyblue" to 0xFF00BFFF.toInt(),
        "skyblue" to 0xFF87CEEB.toInt(),
        "steelblue" to 0xFF4682B4.toInt(),
        "cornflowerblue" to 0xFF6495ED.toInt(),
        "navy" to 0xFF000080.toInt(),
        "indigo" to 0xFF4B0082.toInt(),
        "purple" to 0xFF800080.toInt(),
        "darkviolet" to 0xFF9400D3.toInt(),
        "blueviolet" to 0xFF8A2BE2.toInt(),
        "magenta" to 0xFFFF00FF.toInt(),
        "fuchsia" to 0xFFFF00FF.toInt(),
        "deeppink" to 0xFFFF1493.toInt(),
        "hotpink" to 0xFFFF69B4.toInt(),
        "pink" to 0xFFFFC0CB.toInt(),
        "brown" to 0xFFA52A2A.toInt(),
        "maroon" to 0xFF800000.toInt(),
        "sienna" to 0xFFA0522D.toInt(),
        "saddlebrown" to 0xFF8B4513.toInt(),
        "chocolate" to 0xFFD2691E.toInt(),
        "peru" to 0xFFCD853F.toInt(),
        "gray" to 0xFF808080.toInt(),
        "grey" to 0xFF808080.toInt(),
        "darkgray" to 0xFFA9A9A9.toInt(),
        "darkgrey" to 0xFFA9A9A9.toInt(),
        "dimgray" to 0xFF696969.toInt(),
        "dimgrey" to 0xFF696969.toInt(),
        "lightgray" to 0xFFD3D3D3.toInt(),
        "lightgrey" to 0xFFD3D3D3.toInt(),
        "silver" to 0xFFC0C0C0.toInt(),
    )

    internal val chapterNavAnchorRegex = Regex(
        """(第\s*[0-9一二三四五六七八九十百千两零〇]+\s*[章节回卷部篇]|(?i)^(chapter|part|section|vol|book|next|prev|contents|toc)\b|目录|封面|扉页|返回目录|上一章|下一章)"""
    )

    private val footnoteDigitsRegex = Regex("""\d+""")

    internal data class FootnoteExtractionResult(
        val notes: Map<String, String>,
        val hiddenElements: Set<Element>,
    )

    internal fun clearCssCache() {
        synchronized(cssCacheLock) {
            cssRuleCache.clear()
        }
    }

    internal fun estimateWordCount(text: String): Int {
        if (text.isEmpty()) return 0
        var count = 0
        var inAsciiWord = false
        for (i in 0 until text.length) {
            val ch = text[i]
            val code = ch.code
            if (code in 0x3400..0x9FFF || code in 0xF900..0xFAFF) {
                count++
                inAsciiWord = false
            } else if ((ch in 'A'..'Z') || (ch in 'a'..'z') || (ch in '0'..'9')) {
                if (!inAsciiWord) {
                    count++
                    inAsciiWord = true
                }
            } else {
                inAsciiWord = false
            }
        }
        return count
    }

    /**
     * 零 DOM 分配的极速 HTML 正文字数统计：跳过 `<head>`、`<script>`、`<style>` 与所有标签，
     * 避免在导入 EPUB 时为几十至上百个章节逐一构建 Jsoup DOM 树造成明显卡顿。
     */

    internal fun estimateHtmlWordCount(html: String): Int {
        val len = html.length
        if (len == 0) return 0
        var count = 0
        var inAsciiWord = false
        var i = 0
        var skipUntilCloseTag: String? = null
        while (i < len) {
            val ch = html[i]
            if (ch == '<') {
                val tagClose = html.indexOf('>', i + 1)
                if (tagClose < 0) break
                val isSelfClosing = tagClose > i + 1 && html[tagClose - 1] == '/'
                if (skipUntilCloseTag != null) {
                    if (html.regionMatches(i + 1, skipUntilCloseTag, 0, skipUntilCloseTag.length, ignoreCase = true)) {
                        skipUntilCloseTag = null
                    }
                } else if (!isSelfClosing) {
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
                inAsciiWord = false
                i = tagClose + 1
                continue
            }
            if (skipUntilCloseTag != null) {
                i++
                continue
            }
            if (ch == '&') {
                val semi = html.indexOf(';', i + 1)
                if (semi in (i + 2)..(i + 10)) {
                    inAsciiWord = false
                    i = semi + 1
                    continue
                }
            }
            val code = ch.code
            if (code in 0x3040..0x30FF ||
                code in 0x3400..0x9FFF ||
                code in 0xAC00..0xD7AF ||
                code in 0xF900..0xFAFF
            ) {
                count++
                inAsciiWord = false
            } else if ((ch in 'A'..'Z') || (ch in 'a'..'z') || (ch in '0'..'9')) {
                if (!inAsciiWord) {
                    count++
                    inAsciiWord = true
                }
            } else {
                inAsciiWord = false
            }
            i++
        }
        return count
    }

    internal fun parseHtmlToBlocks(
        html: String,
        epubPath: String,
        entryHref: String,
        startAnchor: String?,
        endAnchor: String?,
        footnoteResolver: ((targetHref: String, fragmentId: String) -> String?)? = null,
        externalCssRules: List<CssRule> = emptyList(),
    ): List<EpubBlock> {
        val doc = Jsoup.parse(html)
        val body = doc.body()
        val entryDir = EpubMediaAndResourceReader.posixDirname(entryHref.substringBefore('#'))
        val inlineStyleCssText = doc.select("style").joinToString("\n") { it.data() }
        val combinedCssRules = if (inlineStyleCssText.isBlank()) {
            externalCssRules
        } else {
            val inlineRules = parseCssStylesheet(
                cssText = inlineStyleCssText,
                orderOffset = externalCssRules.size + 10000,
                cssBaseDir = entryDir,
            )
            if (externalCssRules.isEmpty()) inlineRules else externalCssRules + inlineRules
        }
        val normalizedEntryHref = EpubMediaAndResourceReader.normalizeEpubHref(entryHref.substringBefore('#'))
        val noteExtraction = extractFootnoteDefinitionsDetailed(body)
        val sameFileNotes = noteExtraction.notes
        val hiddenFootnoteElements = noteExtraction.hiddenElements
        var autoFootnoteSeq = 0

        val cleanStart = startAnchor?.trim()?.takeIf { it.isNotEmpty() && it != "top" }
        val cleanEnd = endAnchor?.trim()?.takeIf { it.isNotEmpty() }

        val startTarget = cleanStart?.takeIf { hasAnchorInTree(body, it) }
        val endTarget = cleanEnd?.takeIf { hasAnchorInTree(body, it) }

        var started = startTarget == null
        var ended = false
        val blocks = mutableListOf<EpubBlock>()
        val emittedBackgroundImages = HashSet<String>()

        fun buildImageUri(rawSrc: String): String? {
            val trimmed = rawSrc.trim()
            if (trimmed.isEmpty()) return null
            if (trimmed.startsWith("data:") || trimmed.startsWith("http://") ||
                trimmed.startsWith("https://") || trimmed.startsWith("sq-epub://") ||
                trimmed.startsWith("sq-cbz://") || trimmed.startsWith("sq-mobi://") ||
                trimmed.startsWith("file://")
            ) {
                return trimmed
            }
            val cleanRaw = trimmed.substringBefore('#').substringBefore('?')
            if (cleanRaw.isEmpty()) return null
            val resolved = if (cleanRaw.startsWith("/")) {
                EpubMediaAndResourceReader.normalizeEpubHref(cleanRaw.trimStart('/'))
            } else {
                EpubMediaAndResourceReader.resolveEpubHref(entryDir, cleanRaw).substringBefore('#')
            }
            return if (epubPath.isNotEmpty()) {
                "sq-epub://$epubPath?entry=${EpubMediaAndResourceReader.encodeUriQueryComponent(resolved)}"
            } else {
                resolved
            }
        }

        fun checkNodeAnchors(node: Node): Boolean {
            if (node !is Element) return false
            if (!started) {
                if (startTarget != null && matchesElementAnchor(node, startTarget)) {
                    started = true
                }
                return false
            }
            if (endTarget != null && matchesElementAnchor(node, endTarget)) {
                ended = true
                return true
            }
            return false
        }

        class StyledLineAccumulator(
            val kind: String,
            val align: String?,
            val noIndent: Boolean = false,
        ) {
            private val sb = StringBuilder()
            private val rawSpans = mutableListOf<InlineStyleSpan>()

            fun appendText(
                raw: String,
                activeStyles: Set<InlineStyleKind>,
                activeColorArgb: Int? = null,
                activeFontScale: Float? = null,
            ) {
                if (raw.isEmpty()) return
                val norm = normalizeReaderPunctuation(raw.replace('\u00A0', ' '))
                val startIdx = sb.length
                for (ch in norm) {
                    if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n') {
                        if (sb.isNotEmpty() && sb[sb.length - 1] != ' ') {
                            sb.append(' ')
                        }
                    } else {
                        sb.append(ch)
                    }
                }
                val endIdx = sb.length
                if (endIdx > startIdx) {
                    if (activeStyles.isNotEmpty()) {
                        for (style in activeStyles) {
                            if (style != InlineStyleKind.COLOR && style != InlineStyleKind.FONT_SCALE) {
                                rawSpans.add(InlineStyleSpan(start = startIdx, end = endIdx, kind = style))
                            }
                        }
                    }
                    if (activeColorArgb != null) {
                        rawSpans.add(
                            InlineStyleSpan(
                                start = startIdx,
                                end = endIdx,
                                kind = InlineStyleKind.COLOR,
                                colorArgb = activeColorArgb,
                            )
                        )
                    }
                    if (activeFontScale != null && abs(activeFontScale - 1f) > 0.04f) {
                        rawSpans.add(
                            InlineStyleSpan(
                                start = startIdx,
                                end = endIdx,
                                kind = InlineStyleKind.FONT_SCALE,
                                fontScale = activeFontScale.coerceIn(0.78f, 1.60f),
                            )
                        )
                    }
                }
            }

            fun appendFootnoteMarker(label: String, content: String) {
                val cleanLabel = normalizeFootnoteBadgeLabel(label)
                val startIdx = sb.length
                sb.append(cleanLabel)
                val endIdx = sb.length
                if (endIdx > startIdx) {
                    rawSpans.add(
                        InlineStyleSpan(
                            start = startIdx,
                            end = endIdx,
                            kind = InlineStyleKind.FOOTNOTE_REF,
                            noteLabel = cleanLabel,
                            noteContent = content.trim(),
                        )
                    )
                }
            }

            fun flushLineToBlocks() {
                while (sb.isNotEmpty() && sb[sb.length - 1] == ' ') {
                    sb.setLength(sb.length - 1)
                }
                val text = sb.toString()
                if (text.isNotEmpty()) {
                    val len = text.length
                    val clamped = rawSpans.mapNotNull { span ->
                        val s = span.start.coerceIn(0, len)
                        val e = span.end.coerceIn(0, len)
                        if (e > s) span.copy(start = s, end = e) else null
                    }
                    blocks.add(
                        EpubBlock(
                            kind = kind,
                            text = text,
                            inlineSpans = mergeStyleSpans(clamped),
                            align = align,
                            noIndent = noIndent,
                        )
                    )
                }
                sb.setLength(0)
                rawSpans.clear()
            }
        }

        fun resolveFootnoteRef(element: Element): Pair<String, String>? {
            val tag = element.tagName().lowercase()
            val anchor: Element
            val supWrapper: Element?
            if (tag == "sup") {
                val childAnchors = element.select("> a")
                if (childAnchors.size == 1 && element.ownText().isBlank()) {
                    anchor = childAnchors.first()!!
                    supWrapper = element
                } else {
                    return null
                }
            } else if (tag == "a") {
                anchor = element
                supWrapper = element.parent()?.takeIf { it.tagName().equals("sup", ignoreCase = true) }
            } else {
                return null
            }

            val anchorMeta = listOf(
                anchor.attr("epub:type"),
                anchor.attr("type"),
                anchor.attr("role"),
                anchor.attr("class"),
                supWrapper?.attr("epub:type") ?: "",
                supWrapper?.attr("class") ?: "",
            ).joinToString(" ").lowercase()

            val hasMarkerImg = anchor.selectFirst("img, svg, image")?.let(::isAnnotationMarkerMedia) == true
            val isExplicitNoteRef = anchorMeta.contains("noteref") ||
                anchorMeta.contains("duokan-footnote") ||
                anchorMeta.contains("footnote") ||
                anchorMeta.contains("note-ref") ||
                anchorMeta.contains("doc-noteref") ||
                anchorMeta.contains("endnote") ||
                hasMarkerImg

            val inlineAttrNote = anchor.attr("data-note").trim()
                .ifBlank { anchor.attr("data-footnote").trim() }
                .ifBlank { if (isExplicitNoteRef) anchor.attr("title").trim() else "" }

            val rawHref = anchor.attr("href").trim()
            var resolvedContent: String? = inlineAttrNote.takeIf { it.isNotEmpty() }
            var targetIsVerifiedNote = inlineAttrNote.isNotEmpty() || isExplicitNoteRef
            if (resolvedContent == null && rawHref.contains('#')) {
                val rawFrag = EpubMediaAndResourceReader.decodeLooseUriComponent(rawHref.substringAfter('#')).trim()
                if (rawFrag.isNotEmpty()) {
                    val hrefPath = rawHref.substringBefore('#').trim()
                    if (hrefPath.isEmpty()) {
                        val hit = sameFileNotes[rawFrag] ?: sameFileNotes[rawFrag.lowercase()]
                        if (hit != null) {
                            resolvedContent = hit
                            targetIsVerifiedNote = true
                        }
                    } else {
                        val targetResolved = EpubMediaAndResourceReader.resolveEpubHref(entryDir, hrefPath).substringBefore('#')
                        if (EpubMediaAndResourceReader.normalizeEpubHref(targetResolved) == normalizedEntryHref) {
                            val hit = sameFileNotes[rawFrag] ?: sameFileNotes[rawFrag.lowercase()]
                            if (hit != null) {
                                resolvedContent = hit
                                targetIsVerifiedNote = true
                            }
                        } else {
                            val hit = footnoteResolver?.invoke(targetResolved, rawFrag)
                            if (!hit.isNullOrBlank()) {
                                resolvedContent = hit
                                targetIsVerifiedNote = true
                            }
                        }
                    }
                }
            }

            if (resolvedContent.isNullOrBlank()) return null

            val rawAnchorText = anchor.text()
                .ifBlank { anchor.selectFirst("img")?.attr("alt") ?: "" }
                .trim()
                .trim('[', ']', '(', ')', '【', '】', '〔', '〕')
                .trim()
            val looksLikeNav = rawAnchorText.isNotEmpty() && looksLikeChapterOrTocNavLink(rawAnchorText)
            if (looksLikeNav && !isExplicitNoteRef) return null

            val textLooksLikeRef = supWrapper != null ||
                isExplicitNoteRef ||
                (rawAnchorText.length in 1..8 && targetIsVerifiedNote) ||
                (rawAnchorText.length <= 4 && Regex("""^(\d+|[*※†‡§注]|[①-⑳])$""").matches(rawAnchorText))
            if (!textLooksLikeRef) return null

            val label = when {
                rawAnchorText.length in 1..8 && rawAnchorText != "*" -> rawAnchorText
                else -> {
                    autoFootnoteSeq++
                    autoFootnoteSeq.toString()
                }
            }
            return label to resolvedContent
        }

        fun extractInlineBuffer(
            node: Node,
            acc: StyledLineAccumulator,
            activeStyles: Set<InlineStyleKind>,
            activeColorArgb: Int?,
            activeFontScale: Float?,
        ) {
            if (ended) return
            if (checkNodeAnchors(node)) return
            when (node) {
                is TextNode -> {
                    if (started) {
                        acc.appendText(node.wholeText, activeStyles, activeColorArgb, activeFontScale)
                    }
                }
                is Element -> {
                    val tag = node.tagName().lowercase()
                    if (ignoredTags.contains(tag) ||
                        isFootnoteContainer(node) ||
                        hiddenFootnoteElements.contains(node)
                    ) return
                    if (tag == "rt" || tag == "rp") return
                    val elCss = resolveElementCssDeclarations(node, combinedCssRules)
                    if (elCss.displayNone == true) return
                    if ((tag == "sup" || tag == "a") && started) {
                        val fn = resolveFootnoteRef(node)
                        if (fn != null) {
                            acc.appendFootnoteMarker(fn.first, fn.second)
                            return
                        }
                    }
                    if (tag == "br") {
                        if (started) acc.flushLineToBlocks()
                        return
                    }
                    if (tag == "img" || tag == "svg" || tag == "image") {
                        if (started && !isAnnotationMarkerMedia(node)) {
                            val src = extractMediaSrc(node)
                            val resolved = src?.let(::buildImageUri)
                            if (!resolved.isNullOrEmpty()) {
                                acc.flushLineToBlocks()
                                blocks.add(
                                    EpubBlock(
                                        kind = "image",
                                        text = node.attr("alt").trim(),
                                        imageSrc = resolved,
                                        align = detectElementAlign(node, combinedCssRules) ?: acc.align,
                                        imageSizeHint = resolveImageSizeHint(node, elCss, combinedCssRules),
                                    )
                                )
                            }
                        }
                        return
                    }
                    val elementStyles = inlineKindsForElement(node, elCss)
                    val mergedStyles = if (elementStyles.isEmpty()) activeStyles else activeStyles + elementStyles
                    val nextColor = elCss.colorArgb ?: activeColorArgb
                    val nextScale = elCss.fontScale ?: activeFontScale
                    for (child in node.childNodes()) {
                        extractInlineBuffer(child, acc, mergedStyles, nextColor, nextScale)
                        if (ended) return
                    }
                }
            }
        }

        fun emitFormattedElement(kind: String, element: Element) {
            val elCss = resolveElementCssDeclarations(element, combinedCssRules)
            if (elCss.displayNone == true) return
            val align = detectElementAlign(element, combinedCssRules)
            val noIndent = detectElementNoIndent(element, combinedCssRules)
            val rootStyles = inlineKindsForElement(element, elCss)
            val acc = StyledLineAccumulator(kind = kind, align = align, noIndent = noIndent)
            for (child in element.childNodes()) {
                extractInlineBuffer(
                    node = child,
                    acc = acc,
                    activeStyles = rootStyles,
                    activeColorArgb = elCss.colorArgb,
                    activeFontScale = elCss.fontScale,
                )
                if (ended) break
            }
            acc.flushLineToBlocks()
        }

        fun walk(node: Node) {
            if (ended) return
            if (checkNodeAnchors(node)) return

            if (node is TextNode) {
                if (started) {
                    val text = cleanInlineText(node.wholeText)
                    if (text.isNotEmpty()) {
                        blocks.add(EpubBlock(kind = "paragraph", text = text))
                    }
                }
                return
            }

            if (node !is Element) return
            val tag = node.tagName().lowercase()
            if (ignoredTags.contains(tag) ||
                isFootnoteContainer(node) ||
                hiddenFootnoteElements.contains(node)
            ) return
            val nodeCss = resolveElementCssDeclarations(node, combinedCssRules)
            if (nodeCss.displayNone == true) return

            if (!started && startTarget != null && !hasAnchorInTree(node, startTarget)) {
                return
            }

            if (started) {
                val bgHref = nodeCss.backgroundImageHref
                if (!bgHref.isNullOrBlank()) {
                    val resolvedBg = buildImageUri(bgHref)
                    if (!resolvedBg.isNullOrEmpty() && emittedBackgroundImages.add(resolvedBg)) {
                        blocks.add(
                            EpubBlock(
                                kind = "image",
                                text = "",
                                imageSrc = resolvedBg,
                                align = detectElementAlign(node, combinedCssRules),
                                imageSizeHint = resolveImageSizeHint(node, nodeCss, combinedCssRules),
                            ),
                        )
                    }
                }
            }

            when {
                headingTags.contains(tag) -> {
                    emitFormattedElement("heading", node)
                }
                tag == "blockquote" -> {
                    if (hasDirectBlockChild(node)) {
                        val before = blocks.size
                        for (child in node.childNodes()) {
                            walk(child)
                            if (ended) break
                        }
                        for (idx in before until blocks.size) {
                            if (blocks[idx].kind == "paragraph") {
                                blocks[idx] = blocks[idx].copy(kind = "quote")
                            }
                        }
                    } else {
                        emitFormattedElement("quote", node)
                    }
                }
                tag == "img" || tag == "svg" || tag == "image" -> {
                    if (started && !isAnnotationMarkerMedia(node)) {
                        val rawSrc = extractMediaSrc(node)
                        val resolved = rawSrc?.let(::buildImageUri)
                        if (!resolved.isNullOrEmpty()) {
                            blocks.add(
                                EpubBlock(
                                    kind = "image",
                                    text = node.attr("alt").trim(),
                                    imageSrc = resolved,
                                    align = detectElementAlign(node, combinedCssRules),
                                    imageSizeHint = resolveImageSizeHint(node, nodeCss, combinedCssRules),
                                )
                            )
                        }
                    }
                }
                tag == "p" || tag == "li" || tag == "dt" || tag == "dd" -> {
                    val isQuote = node.classNames().any {
                        val lower = it.lowercase()
                        lower.contains("quote") || lower.contains("blockquote")
                    }
                    emitFormattedElement(if (isQuote) "quote" else "paragraph", node)
                }
                tag == "pre" -> {
                    if (started) {
                        val raw = normalizeReaderPunctuation(node.wholeText()).trim()
                        if (raw.isNotEmpty()) {
                            blocks.add(
                                EpubBlock(
                                    kind = "quote",
                                    text = raw,
                                    inlineSpans = listOf(
                                        InlineStyleSpan(0, raw.length, InlineStyleKind.CODE)
                                    ),
                                )
                            )
                        }
                    }
                }
                tag == "table" -> {
                    for (row in node.select("tr")) {
                        if (checkNodeAnchors(row)) return
                        if (!started) continue
                        val rowText = row.select("th, td")
                            .map { cleanInlineText(it.text()) }
                            .filter { it.isNotEmpty() }
                            .joinToString("　")
                        if (rowText.isNotEmpty()) {
                            blocks.add(EpubBlock(kind = "paragraph", text = rowText))
                        }
                    }
                }
                containerTags.contains(tag) -> {
                    if (hasDirectBlockChild(node)) {
                        for (child in node.childNodes()) {
                            walk(child)
                            if (ended) return
                        }
                    } else {
                        emitFormattedElement("paragraph", node)
                    }
                }
                else -> {
                    if (hasDirectBlockChild(node)) {
                        for (child in node.childNodes()) {
                            walk(child)
                            if (ended) return
                        }
                    } else {
                        emitFormattedElement("paragraph", node)
                    }
                }
            }
        }

        if (started) {
            val bodyBgHref = resolveElementCssDeclarations(body, combinedCssRules).backgroundImageHref
            if (!bodyBgHref.isNullOrBlank()) {
                val resolvedBodyBg = buildImageUri(bodyBgHref)
                if (!resolvedBodyBg.isNullOrEmpty() && emittedBackgroundImages.add(resolvedBodyBg)) {
                    blocks.add(EpubBlock(kind = "image", text = "", imageSrc = resolvedBodyBg))
                }
            }
        }
        for (child in body.childNodes()) {
            walk(child)
            if (ended) break
        }

        // Fallback for CSS background-image cover pages
        if (blocks.isEmpty()) {
            val bgHref = extractCssBackgroundImage(doc, body)
            val resolvedBg = bgHref?.let(::buildImageUri)
            if (!resolvedBg.isNullOrEmpty()) {
                blocks.add(EpubBlock(kind = "image", text = "", imageSrc = resolvedBg))
            }
        }

        return blocks
    }

    internal fun loadCssRulesForHtml(
        epubKey: String,
        html: String,
        entryDir: String,
        reader: SafZipReader,
        zipIndex: EpubZipIndex,
    ): List<CssRule> {
        val headLimit = html.indexOf("</head>", ignoreCase = true).let { if (it > 0) it else min(html.length, 4096) }
        val headSlice = html.substring(0, headLimit)
        val merged = mutableListOf<CssRule>()
        var orderBase = 0
        for (match in linkTagRegex.findAll(headSlice)) {
            val attrs = match.groupValues[1]
            val rel = linkAttrRelRegex.find(attrs)?.groupValues?.getOrNull(1)?.lowercase() ?: ""
            val type = linkAttrTypeRegex.find(attrs)?.groupValues?.getOrNull(1)?.lowercase() ?: ""
            val href = linkAttrHrefRegex.find(attrs)?.groupValues?.getOrNull(1)?.trim() ?: continue
            if (href.isEmpty()) continue
            if (rel.isNotEmpty() && !rel.contains("stylesheet") && type != "text/css" && !href.endsWith(".css", ignoreCase = true)) {
                continue
            }
            val resolvedCss = if (href.startsWith("/")) {
                EpubMediaAndResourceReader.normalizeEpubHref(href.trimStart('/'))
            } else {
                EpubMediaAndResourceReader.resolveEpubHref(entryDir, href).substringBefore('#')
            }
            val cacheKey = "$epubKey|$resolvedCss"
            val cached = synchronized(cssCacheLock) { cssRuleCache[cacheKey] }
            val fileRules = if (cached != null) {
                cached
            } else {
                val cssEntry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, resolvedCss)
                val parsed = if (cssEntry != null) {
                    val cssDir = EpubMediaAndResourceReader.posixDirname(resolvedCss)
                    parseCssStylesheet(
                        cssText = EpubMediaAndResourceReader.readEntryString(reader, cssEntry),
                        orderOffset = 0,
                        cssBaseDir = cssDir,
                    )
                } else {
                    emptyList()
                }
                synchronized(cssCacheLock) { cssRuleCache[cacheKey] = parsed }
                parsed
            }
            for (rule in fileRules) {
                merged.add(rule.copy(order = orderBase + rule.order))
            }
            orderBase += fileRules.size + 1
        }
        return merged
    }

    internal fun parseCssStylesheet(
        cssText: String,
        orderOffset: Int = 0,
        cssBaseDir: String? = null,
    ): List<CssRule> {
        if (cssText.isBlank()) return emptyList()
        val stripped = cssCommentRegex.replace(cssText, "")
        val out = mutableListOf<CssRule>()
        var orderCounter = orderOffset

        fun parseBlockText(input: String) {
            var i = 0
            val len = input.length
            while (i < len) {
                while (i < len && (input[i].isWhitespace() || input[i] == ';')) i++
                if (i >= len) break
                val openIdx = input.indexOf('{', i)
                if (openIdx < 0) break
                val header = input.substring(i, openIdx).trim()
                // Find matching closing brace accounting for nested braces (@media, @supports, etc.)
                var depth = 1
                var j = openIdx + 1
                while (j < len && depth > 0) {
                    when (input[j]) {
                        '{' -> depth++
                        '}' -> depth--
                    }
                    j++
                }
                val bodyClose = if (depth == 0) j - 1 else len
                val bodyText = input.substring(openIdx + 1, bodyClose)
                i = j
                if (header.startsWith("@")) {
                    val lowerHeader = header.lowercase()
                    if (lowerHeader.startsWith("@media") || lowerHeader.startsWith("@supports")) {
                        parseBlockText(bodyText)
                    }
                    continue
                }
                val decl = parseCssDeclarations(bodyText, cssBaseDir)
                if (!decl.hasAnyStyle()) continue
                for (rawSel in header.split(',')) {
                    val sel = rawSel.trim()
                    if (sel.isEmpty() || sel.contains("::before", ignoreCase = true) ||
                        sel.contains("::after", ignoreCase = true) ||
                        sel.contains(":before", ignoreCase = true) ||
                        sel.contains(":after", ignoreCase = true)
                    ) {
                        continue
                    }
                    val chain = sel
                        .replace('>', ' ')
                        .replace('+', ' ')
                        .replace('~', ' ')
                        .trim()
                        .split(Regex("""\s+"""))
                        .map { part -> part.substringBefore(':').trim() }
                        .filter { it.isNotEmpty() && it != "*" }
                    if (chain.isEmpty()) continue
                    val specificity = chain.sumOf { computeSelectorSpecificity(it) }
                    out.add(
                        CssRule(
                            selectorChain = chain,
                            specificity = specificity,
                            order = orderCounter++,
                            decl = decl,
                        )
                    )
                }
            }
        }

        parseBlockText(stripped)
        return out
    }

    private fun CssDeclarations.hasAnyStyle(): Boolean =
        colorArgb != null || align != null || bold != null || italic != null ||
            underline != null || strikethrough != null || fontScale != null ||
            noIndent != null || displayNone != null || backgroundImageHref != null ||
            width != null || height != null || maxWidth != null || maxHeight != null

    internal fun parseCssLength(rawValue: String): CssLength? {
        val v = rawValue.trim().lowercase()
        if (v.isEmpty() || v == "inherit" || v == "initial" || v == "unset") return null
        if (v == "auto") return CssLength.AUTO
        if (v == "none") return CssLength.NONE
        return when {
            v.endsWith("%") -> v.removeSuffix("%").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it, CssLengthUnit.PERCENT) }
            v.endsWith("vw") -> v.removeSuffix("vw").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it, CssLengthUnit.VW) }
            v.endsWith("vh") -> v.removeSuffix("vh").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it, CssLengthUnit.VH) }
            v.endsWith("rem") -> v.removeSuffix("rem").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it, CssLengthUnit.EM) }
            v.endsWith("em") -> v.removeSuffix("em").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it, CssLengthUnit.EM) }
            v.endsWith("ch") -> v.removeSuffix("ch").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it * 0.55f, CssLengthUnit.EM) }
            v.endsWith("px") -> v.removeSuffix("px").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it, CssLengthUnit.PX) }
            v.endsWith("pt") -> v.removeSuffix("pt").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it * (4f / 3f), CssLengthUnit.PX) }
            v.endsWith("mm") -> v.removeSuffix("mm").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it * 3.7795f, CssLengthUnit.PX) }
            v.endsWith("cm") -> v.removeSuffix("cm").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it * 37.795f, CssLengthUnit.PX) }
            v.endsWith("in") -> v.removeSuffix("in").trim().toFloatOrNull()
                ?.takeIf { it.isFinite() && it > 0f }
                ?.let { CssLength(it * 96f, CssLengthUnit.PX) }
            else -> null
        }
    }

    internal fun parseCssColor(rawValue: String): Int? {
        val v = rawValue.trim().lowercase()
        if (v.isEmpty() || v == "inherit" || v == "initial" || v == "unset" || v == "currentcolor" || v == "transparent") {
            return null
        }
        cssColorMap[v]?.let { return it }
        if (v.startsWith("#")) {
            val hex = v.substring(1)
            return when (hex.length) {
                3 -> {
                    val r = hex[0].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                    val g = hex[1].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                    val b = hex[2].digitToIntOrNull(16)?.let { it * 17 } ?: return null
                    (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                6 -> {
                    val rgb = hex.toIntOrNull(16) ?: return null
                    (0xFF shl 24) or rgb
                }
                8 -> {
                    val rrggbb = hex.substring(0, 6).toIntOrNull(16) ?: return null
                    val aa = hex.substring(6, 8).toIntOrNull(16) ?: return null
                    if (aa == 0) null else (aa shl 24) or rrggbb
                }
                else -> null
            }
        }
        if (v.startsWith("rgb(") || v.startsWith("rgba(")) {
            val inside = v.substringAfter('(').substringBeforeLast(')')
            val parts = inside.split(',', ' ', '/').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.size < 3) return null
            fun parseChannel(s: String): Int? = if (s.endsWith("%")) {
                s.removeSuffix("%").toFloatOrNull()?.let { ((it / 100f) * 255f).roundToInt().coerceIn(0, 255) }
            } else {
                s.toFloatOrNull()?.roundToInt()?.coerceIn(0, 255)
            }
            val r = parseChannel(parts[0]) ?: return null
            val g = parseChannel(parts[1]) ?: return null
            val b = parseChannel(parts[2]) ?: return null
            val a = if (parts.size >= 4) {
                val rawA = parts[3]
                val af = if (rawA.endsWith("%")) {
                    (rawA.removeSuffix("%").toFloatOrNull() ?: 100f) / 100f
                } else {
                    rawA.toFloatOrNull() ?: 1f
                }
                (af.coerceIn(0f, 1f) * 255f).roundToInt()
            } else {
                255
            }
            if (a <= 4) return null
            return (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return null
    }

    internal fun mergeStyleSpans(spans: List<InlineStyleSpan>): List<InlineStyleSpan> {
        if (spans.size <= 1) return spans
        val result = mutableListOf<InlineStyleSpan>()
        for (kind in InlineStyleKind.entries) {
            val kindSpans = spans.filter { it.kind == kind && it.end > it.start }
                .sortedWith(compareBy<InlineStyleSpan> { it.start }.thenBy { it.end })
            if (kindSpans.isEmpty()) continue
            if (kind == InlineStyleKind.FOOTNOTE_REF) {
                result.addAll(kindSpans)
                continue
            }
            var cur = kindSpans.first()
            for (i in 1 until kindSpans.size) {
                val next = kindSpans[i]
                val samePayload = when (kind) {
                    InlineStyleKind.COLOR -> cur.colorArgb == next.colorArgb
                    InlineStyleKind.FONT_SCALE -> cur.fontScale == next.fontScale
                    else -> true
                }
                if (samePayload && next.start <= cur.end) {
                    cur = cur.copy(end = max(cur.end, next.end))
                } else {
                    result.add(cur)
                    cur = next
                }
            }
            result.add(cur)
        }
        result.sortWith(compareBy<InlineStyleSpan> { it.start }.thenBy { it.end }.thenBy { it.kind.ordinal })
        return result
    }

    internal fun extractFootnoteDefinitions(root: Element): Map<String, String> =
        extractFootnoteDefinitionsDetailed(root).notes

    internal fun normalizeFootnoteBadgeLabel(raw: String): String {
        val stripped = raw.replace("\u2060", "").trim()
        if (stripped.isEmpty()) return "注"
        val expanded = buildString(stripped.length * 2) {
            for (ch in stripped) {
                when (ch) {
                    in '\u2460'..'\u2473' -> append((ch.code - 0x2460) + 1) // ①..⑳
                    in '\u2474'..'\u2487' -> append((ch.code - 0x2474) + 1) // ⑴..⒇
                    in '\u2776'..'\u277F' -> append((ch.code - 0x2776) + 1) // ❶..❿
                    in '\u2780'..'\u2789' -> append((ch.code - 0x2780) + 1) // ➀..➉
                    in '\u3251'..'\u325F' -> append((ch.code - 0x3251) + 21) // ㉑..㉟
                    in '\u32B1'..'\u32BF' -> append((ch.code - 0x32B1) + 36) // ㊱..㊿
                    in '０'..'９' -> append(('0' + (ch - '０')))
                    else -> append(ch)
                }
            }
        }
        return footnoteDigitsRegex.find(expanded)?.value ?: "注"
    }

    internal fun normalizeReaderPunctuation(input: String): String {
        if (input.isEmpty()) return input
        return input
            .replace(Regex("""\uFF5C{2,}""")) { "—".repeat(it.value.length) }
            .replace('\uFF5C', '—')
            .replace(Regex("""\uFE31+""")) { "—".repeat(it.value.length) }
            .replace(Regex("""\uFE32+""")) { "–".repeat(it.value.length) }
            .replace('\uFE33', '_')
            .replace('\uFE34', '～')
            .replace('\uFE30', '‥')
            .replace('\uFE19', '…')
            .replace(Regex("""\u2502{2,}""")) { "—".repeat(it.value.length) }
            .replace(Regex("""\u4E28{2,}""")) { "—".repeat(it.value.length) }
            .replace(
                Regex("""(?<=[\u4E00-\u9FA5\u3000-\u303F\uFF00-\uFFEF])\|{2,}(?=[\u4E00-\u9FA5\u3000-\u303F\uFF00-\uFFEF])""")
            ) { "—".repeat(it.value.length) }
    }

    internal fun scanBookHtmlTextCounts(
        epubSource: String,
        chapters: List<ReaderChapter>,
    ): Pair<Int, Int> {
        val resolved = EpubMediaAndResourceReader.resolveEpubSource(epubSource) ?: return 0 to 0
        val uniqueHrefs = LinkedHashSet<String>()
        for (ch in chapters) {
            val (_, entryHref) = EpubMediaAndResourceReader.parseChapterFilePath(ch, resolved)
            for (part in entryHref.split('|')) {
                val clean = part.trim()
                if (clean.isNotEmpty()) uniqueHrefs.add(clean)
            }
        }
        if (uniqueHrefs.isEmpty()) return 0 to 0
        var totalChars = 0
        var pureChars = 0
        try {
            SafZipReader.withReader(resolved) { reader ->
                val zipIndex = EpubMediaAndResourceReader.getOrBuildZipIndex(reader)
                for (href in uniqueHrefs) {
                    val entry = EpubMediaAndResourceReader.resolveZipEntryFromIndex(reader, zipIndex, href) ?: continue
                    val rawHtml = EpubMediaAndResourceReader.readEntryString(reader, entry)
                    val (t, p) = countHtmlVisibleAndPureChars(rawHtml)
                    totalChars += t
                    pureChars += p
                }
            }
        } catch (_: Throwable) {
        }
        return totalChars to pureChars
    }
}
