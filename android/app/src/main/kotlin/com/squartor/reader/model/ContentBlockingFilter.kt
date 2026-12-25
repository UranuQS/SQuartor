package com.squartor.reader.model

import com.squartor.reader.data.TraditionalSimplifiedConverter
import java.util.Locale

/**
 * Pure content-blocking filter & normalization helpers for online Discovery / Category / Search results.
 * Normalizes whitespace, case, and Traditional/Simplified Chinese so blocking a tag works consistently
 * across mixed-script sources while never touching Shelf / Updates / Recent Reading books.
 */
object ContentBlockingFilter {
    private val SPLIT_REGEX = Regex("[,，、;；\\n\\r]+")

    fun normalizeToken(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val simplified = TraditionalSimplifiedConverter.toSimplified(trimmed)
        return simplified.lowercase(Locale.ROOT)
    }

    fun isTagBlocked(tag: String, blockedTags: List<String>): Boolean {
        if (blockedTags.isEmpty()) return false
        val target = normalizeToken(tag)
        if (target.isEmpty()) return false
        for (rule in blockedTags) {
            val normRule = normalizeToken(rule)
            if (normRule.isNotEmpty() && normRule == target) return true
        }
        return false
    }

    fun addBlockedTags(current: List<String>, rawInput: String): List<String> {
        val tokens = rawInput.split(SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return current
        val existingNorm = current.mapNotNullTo(HashSet()) { t ->
            normalizeToken(t).takeIf { it.isNotEmpty() }
        }
        val additions = mutableListOf<String>()
        for (token in tokens) {
            val norm = normalizeToken(token)
            if (norm.isNotEmpty() && existingNorm.add(norm)) {
                additions.add(token)
            }
        }
        return if (additions.isEmpty()) current else additions + current
    }

    fun removeBlockedTag(current: List<String>, target: String): List<String> {
        val normTarget = normalizeToken(target)
        if (normTarget.isEmpty() || current.isEmpty()) return current
        val next = current.filterNot { normalizeToken(it) == normTarget }
        return if (next.size == current.size) current else next
    }

    fun toggleBlockedTag(current: List<String>, tag: String): Pair<List<String>, Boolean> {
        val trimmed = tag.trim()
        if (trimmed.isEmpty()) return current to false
        return if (isTagBlocked(trimmed, current)) {
            removeBlockedTag(current, trimmed) to false
        } else {
            addBlockedTags(current, trimmed) to true
        }
    }

    fun shouldBlockOnlineItem(
        title: String,
        tags: List<String>,
        subtitle: String = "",
        blockedTags: List<String>,
        matchTitle: Boolean = true,
    ): Boolean {
        if (blockedTags.isEmpty()) return false
        val normalizedRules = ArrayList<String>(blockedTags.size)
        for (rule in blockedTags) {
            val n = normalizeToken(rule)
            if (n.isNotEmpty()) normalizedRules.add(n)
        }
        if (normalizedRules.isEmpty()) return false

        for (rawTag in tags) {
            val normTag = normalizeToken(rawTag)
            if (normTag.isEmpty()) continue
            val strippedTag = normTag.substringAfter(':', normTag).trim()
            for (rule in normalizedRules) {
                if (normTag == rule || strippedTag == rule) return true
                if (strippedTag.contains(rule) && rule.length >= 2) return true
            }
        }

        if (matchTitle) {
            val normTitle = normalizeToken(title)
            val normSub = normalizeToken(subtitle)
            for (rule in normalizedRules) {
                if (normTitle.isNotEmpty() && normTitle.contains(rule)) return true
                if (normSub.isNotEmpty() && normSub.contains(rule)) return true
            }
        }
        return false
    }
}
