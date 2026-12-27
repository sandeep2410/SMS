package com.sandeep.bulksmsdeleter

import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan

/**
 * Lightweight inline Markdown parser & renderer supporting:
 *   **bold**, *italic*, ~~strikethrough~~, `monospace`, and "- " bulleted lists.
 * Also provides stripFormatting() for plain-text SMS fallback.
 */
object RichTextFormatter {

    private val TOKEN_REGEX = Regex(
        "(\\*\\*([^*\\n]+)\\*\\*|~~([^~\\n]+)~~|`([^`\\n]+)`|(?<!\\*)\\*([^*\\n]+)\\*(?!\\*))"
    )

    /** Converts "- item" leading markers into "• item" and applies inline styles. */
    fun formatToSpannable(raw: String, codeBgColor: Int = 0x337DD3FC): SpannableStringBuilder {
        val normalizedLines = raw.lines().joinToString("\n") { line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("- ") || trimmed.startsWith("• ")) {
                "• " + trimmed.substring(2)
            } else {
                line
            }
        }
        val sb = SpannableStringBuilder()
        var cursor = 0
        for (m in TOKEN_REGEX.findAll(normalizedLines)) {
            if (m.range.first > cursor) {
                sb.append(normalizedLines.substring(cursor, m.range.first))
            }
            val start = sb.length
            when {
                m.groups[2] != null -> {
                    val inner = m.groups[2]!!.value
                    sb.append(inner)
                    sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                m.groups[3] != null -> {
                    val inner = m.groups[3]!!.value
                    sb.append(inner)
                    sb.setSpan(StrikethroughSpan(), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                m.groups[4] != null -> {
                    val inner = m.groups[4]!!.value
                    sb.append(inner)
                    sb.setSpan(TypefaceSpan("monospace"), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    sb.setSpan(BackgroundColorSpan(codeBgColor), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                m.groups[5] != null -> {
                    val inner = m.groups[5]!!.value
                    sb.append(inner)
                    sb.setSpan(StyleSpan(Typeface.ITALIC), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
            }
            cursor = m.range.last + 1
        }
        if (cursor < normalizedLines.length) {
            sb.append(normalizedLines.substring(cursor))
        }
        return sb
    }

    /** Strips Markdown markers cleanly for older SMS recipients / SMS-only mode. */
    fun stripFormatting(raw: String): String {
        val noTokens = TOKEN_REGEX.replace(raw) { m ->
            m.groups[2]?.value
                ?: m.groups[3]?.value
                ?: m.groups[4]?.value
                ?: m.groups[5]?.value
                ?: m.value
        }
        return noTokens.lines().joinToString("\n") { line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("- ")) "• " + trimmed.substring(2) else line
        }
    }

    fun hasMarkdown(raw: String): Boolean =
        TOKEN_REGEX.containsMatchIn(raw) || raw.lines().any { it.trimStart().startsWith("- ") }
}
