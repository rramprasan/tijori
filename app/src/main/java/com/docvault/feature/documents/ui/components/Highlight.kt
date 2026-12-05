package com.docvault.feature.documents.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.docvault.feature.documents.domain.Document

/** Characters of context kept on each side of a match in a [matchSnippet]. */
private const val SNIPPET_CONTEXT = 32

/** The words of a search query, lower-cased; blank words are dropped. */
fun searchTerms(query: String?): List<String> =
    query.orEmpty().trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

/** Index ranges in [text] where any of [terms] occurs (case-insensitive), merged and in order. */
internal fun matchRanges(text: String, terms: List<String>): List<IntRange> {
    if (terms.isEmpty() || text.isEmpty()) return emptyList()
    val lower = text.lowercase()
    val ranges = terms.flatMap { term ->
        generateSequence(lower.indexOf(term).takeIf { it >= 0 }) { from ->
            lower.indexOf(term, from + term.length).takeIf { it >= 0 }
        }.map { it until it + term.length }.toList()
    }.sortedBy { it.first }
    val merged = mutableListOf<IntRange>()
    for (range in ranges) {
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.lastIndex] = last.first..maxOf(last.last, range.last)
        } else {
            merged += range
        }
    }
    return merged
}

/** [text] with every match of [terms] on a brand-tinted background (search results, section 11 B). */
@Composable
fun highlighted(text: String, terms: List<String>): AnnotatedString {
    val style = SpanStyle(
        background = MaterialTheme.colorScheme.primaryContainer,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
    )
    return remember(text, terms, style) {
        val ranges = matchRanges(text, terms)
        if (ranges.isEmpty()) return@remember AnnotatedString(text)
        buildAnnotatedString {
            append(text)
            ranges.forEach { addStyle(style, it.first, it.last + 1) }
        }
    }
}

/**
 * When the match is in a field the card doesn't show (reference number, notes), a short excerpt
 * around the first match, so the user sees why the document was found; null otherwise.
 */
fun matchSnippet(document: Document, terms: List<String>, shownTexts: List<String>): String? {
    if (terms.isEmpty() || shownTexts.any { matchRanges(it, terms).isNotEmpty() }) return null
    listOfNotNull(document.referenceNumber, document.notes).forEach { field ->
        val first = matchRanges(field, terms).firstOrNull() ?: return@forEach
        val start = (first.first - SNIPPET_CONTEXT).coerceAtLeast(0)
        val end = (first.last + 1 + SNIPPET_CONTEXT).coerceAtMost(field.length)
        val excerpt = field.substring(start, end).replace('\n', ' ').trim()
        return buildString {
            if (start > 0) append('…')
            append(excerpt)
            if (end < field.length) append('…')
        }
    }
    return null
}
