package com.kalpe.app.data.util

import java.text.Normalizer
import java.util.Locale

/**
 * Accent-insensitive, multi-token search matching for all ERP pickers and search bars.
 */
object SearchUtils {

    private val COMBINING_DIACRITICAL_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
        return COMBINING_DIACRITICAL_REGEX.replace(decomposed, "")
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /**
     * Returns true when [query] is blank OR every whitespace-separated token in [query]
     * appears in the combined normalized candidate [fields].
     */
    fun matchesNormalized(query: String?, vararg fields: String?): Boolean {
        val cleanQuery = normalize(query)
        if (cleanQuery.isEmpty()) return true
        val tokens = cleanQuery.split(' ').filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        val haystack = fields.joinToString(" ") { normalize(it) }
        return tokens.all { token -> haystack.contains(token) }
    }
}
