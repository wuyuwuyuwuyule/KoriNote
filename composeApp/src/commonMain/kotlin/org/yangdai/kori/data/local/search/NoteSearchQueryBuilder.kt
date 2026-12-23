package org.yangdai.kori.data.local.search

import androidx.room.RoomRawQuery
import org.yangdai.kori.domain.sort.NoteSortType

private const val MAX_SEARCH_TERMS = 8
private const val FTS_TRIGRAM_MIN_LENGTH = 3
private const val SNIPPET_HEAD_SKIP_CHARS = 80
private const val SNIPPET_LEADING_CONTEXT = 24
private const val SNIPPET_WINDOW_LENGTH = 120

private val WHITESPACE_SPLIT_REGEX = Regex("[\\s\u3000]+")
private val MULTI_WHITESPACE_REGEX = Regex("\\s+")

private const val SEARCH_SUMMARY_INNER_COLUMNS =
    "n.id, n.title, n.created_at, n.updated_at, n.is_pinned, n.is_deleted, " +
        "n.folder_id, n.note_type, n.is_template, n.preview_title, n.preview_text, " +
        "n.formatted_preview, n.first_image_url, n.summary_version"

private const val SEARCH_SUMMARY_OUTER_COLUMNS =
    "id, title, created_at, updated_at, is_pinned, is_deleted, " +
        "folder_id, note_type, is_template, preview_title, preview_text, " +
        "formatted_preview, first_image_url, summary_version"

/**
 * Splits a user query on whitespace (including full-width ideographic spaces) into distinct
 * non-empty search terms (case-insensitive dedup, capped at [MAX_SEARCH_TERMS]).
 */
fun tokenizeSearchQuery(rawQuery: String): List<String> {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return emptyList()
    val seenLower = HashSet<String>()
    val result = ArrayList<String>()
    for (part in trimmed.split(WHITESPACE_SPLIT_REGEX)) {
        if (part.isEmpty()) continue
        if (seenLower.add(part.lowercase())) {
            result.add(part)
            if (result.size >= MAX_SEARCH_TERMS) break
        }
    }
    return result
}

/**
 * Wraps a single term as a quoted FTS5 literal phrase so special operators/punctuation
 * (`"`, `*`, `-`, `(`, `)`, `:`, `AND`, `OR`, `NOT`, `NEAR`) never trigger syntax errors.
 */
fun escapeFts5Phrase(term: String): String =
    "\"${term.replace("\"", "\"\"")}\""

/**
 * Escapes SQLite `LIKE` wildcards (`\`, `%`, `_`) for use with `ESCAPE '\'`.
 */
fun escapeSqlLike(term: String): String = buildString(term.length + 4) {
    for (ch in term) {
        when (ch) {
            '\\', '%', '_' -> {
                append('\\')
                append(ch)
            }
            else -> append(ch)
        }
    }
}

private fun sortOrderClause(sortType: NoteSortType): String = when (sortType) {
    NoteSortType.NAME_ASC -> "title ASC"
    NoteSortType.NAME_DESC -> "title DESC"
    NoteSortType.CREATE_TIME_ASC -> "created_at ASC"
    NoteSortType.CREATE_TIME_DESC -> "created_at DESC"
    NoteSortType.UPDATE_TIME_ASC -> "updated_at ASC"
    NoteSortType.UPDATE_TIME_DESC -> "updated_at DESC"
}

/**
 * Builds a Room [RoomRawQuery] using hybrid FTS5 `trigram` + clean plain-text `LIKE` routing:
 * - Terms of length >= 3 use the `notes_fts` trigram inverted index (AND semantics).
 * - Terms of length 1..2 filter against the clean `note_search_content` plain-text columns
 *   (avoiding HTML tags, base64 payloads, and trigram's 3-char minimum).
 * - Computes a compact ~120-char `matched_snippet` around deep body matches directly inside SQLite
 *   so full note bodies are never materialized into app memory.
 */
fun buildHybridSearchQuery(
    rawQuery: String,
    sortType: NoteSortType
): RoomRawQuery? {
    val terms = tokenizeSearchQuery(rawQuery)
    if (terms.isEmpty()) return null

    val ftsTerms = terms.filter { it.length >= FTS_TRIGRAM_MIN_LENGTH }
    val shortTerms = terms.filter { it.length < FTS_TRIGRAM_MIN_LENGTH }
    val args = ArrayList<String>(terms.size * 6 + 4)

    // 1. Prefer locating a term occurrence deeper in the body (beyond the ~80-char card head),
    //    then fall back to the first occurrence anywhere in plain_content.
    val matchPosCandidates = ArrayList<String>(terms.size * 2)
    for (term in terms) {
        matchPosCandidates.add(
            "NULLIF(instr(lower(substr(s.plain_content, ${SNIPPET_HEAD_SKIP_CHARS + 1})), ?), 0) + $SNIPPET_HEAD_SKIP_CHARS"
        )
        args.add(term.lowercase())
    }
    for (term in terms) {
        matchPosCandidates.add("NULLIF(instr(lower(s.plain_content), ?), 0)")
        args.add(term.lowercase())
    }
    val matchPosExpr = "COALESCE(${matchPosCandidates.joinToString(", ")}, 0)"

    // 2. Title match rank: 2 = all terms appear in title/preview_title, 1 = any term appears, 0 = body only.
    val allTitlePredicates = terms.joinToString(" AND ") {
        args.add("%${escapeSqlLike(it)}%")
        args.add("%${escapeSqlLike(it)}%")
        "(s.title LIKE ? ESCAPE '\\' OR n.preview_title LIKE ? ESCAPE '\\')"
    }
    val anyTitlePredicates = terms.joinToString(" OR ") {
        args.add("%${escapeSqlLike(it)}%")
        args.add("%${escapeSqlLike(it)}%")
        "(s.title LIKE ? ESCAPE '\\' OR n.preview_title LIKE ? ESCAPE '\\')"
    }
    val titleRankExpr = "CASE WHEN ($allTitlePredicates) THEN 2 WHEN ($anyTitlePredicates) THEN 1 ELSE 0 END"

    // 3. FROM & WHERE clauses
    val fromClause: String
    val whereParts = ArrayList<String>()
    if (ftsTerms.isNotEmpty()) {
        fromClause = """
            FROM notes_fts
            JOIN note_search_content s ON s.id = notes_fts.rowid
            JOIN notes n ON n.id = s.note_id
        """.trimIndent()
        whereParts.add("notes_fts MATCH ?")
        args.add(ftsTerms.joinToString(" ") { escapeFts5Phrase(it) })
    } else {
        fromClause = """
            FROM note_search_content s
            JOIN notes n ON n.id = s.note_id
        """.trimIndent()
    }

    whereParts.add("n.is_deleted = 0")
    whereParts.add("n.is_template = 0")

    for (shortTerm in shortTerms) {
        val likePattern = "%${escapeSqlLike(shortTerm)}%"
        whereParts.add("(s.title LIKE ? ESCAPE '\\' OR s.plain_content LIKE ? ESCAPE '\\')")
        args.add(likePattern)
        args.add(likePattern)
    }

    val snippetWindowStart = "max(1, match_pos - $SNIPPET_LEADING_CONTEXT)"
    val snippetExpr = """
        CASE
            WHEN match_pos > 0 THEN
                (CASE WHEN match_pos > ${SNIPPET_LEADING_CONTEXT + 1} THEN '…' ELSE '' END) ||
                substr(plain_content, $snippetWindowStart, $SNIPPET_WINDOW_LENGTH) ||
                (CASE WHEN ($snippetWindowStart + ${SNIPPET_WINDOW_LENGTH - 1}) < content_len THEN '…' ELSE '' END)
            ELSE NULL
        END
    """.trimIndent()

    val sql = """
        SELECT
            $SEARCH_SUMMARY_OUTER_COLUMNS,
            $snippetExpr AS matched_snippet
        FROM (
            SELECT
                $SEARCH_SUMMARY_INNER_COLUMNS,
                s.plain_content AS plain_content,
                length(s.plain_content) AS content_len,
                $matchPosExpr AS match_pos,
                $titleRankExpr AS title_match_rank
            $fromClause
            WHERE ${whereParts.joinToString(" AND ")}
        )
        ORDER BY is_pinned DESC, title_match_rank DESC, ${sortOrderClause(sortType)}
    """.trimIndent()

    return RoomRawQuery(sql) { stmt ->
        for (i in args.indices) {
            stmt.bindText(i + 1, args[i])
        }
    }
}

/**
 * Temporary fallback query used only during the brief window after upgrading from DB v7 -> v8
 * while background search-index backfill is still running, ensuring zero missed notes on second 0.
 */
fun buildLegacyFallbackSearchQuery(
    rawQuery: String,
    sortType: NoteSortType
): RoomRawQuery? {
    val terms = tokenizeSearchQuery(rawQuery)
    if (terms.isEmpty()) return null

    val args = ArrayList<String>(terms.size * 6)
    val whereParts = ArrayList<String>(terms.size + 2)
    whereParts.add("n.is_deleted = 0")
    whereParts.add("n.is_template = 0")
    for (term in terms) {
        val likePattern = "%${escapeSqlLike(term)}%"
        whereParts.add("(n.title LIKE ? ESCAPE '\\' OR n.content LIKE ? ESCAPE '\\')")
        args.add(likePattern)
        args.add(likePattern)
    }

    val allTitlePredicates = terms.joinToString(" AND ") {
        args.add("%${escapeSqlLike(it)}%")
        args.add("%${escapeSqlLike(it)}%")
        "(n.title LIKE ? ESCAPE '\\' OR n.preview_title LIKE ? ESCAPE '\\')"
    }
    val anyTitlePredicates = terms.joinToString(" OR ") {
        args.add("%${escapeSqlLike(it)}%")
        args.add("%${escapeSqlLike(it)}%")
        "(n.title LIKE ? ESCAPE '\\' OR n.preview_title LIKE ? ESCAPE '\\')"
    }
    val titleRankExpr = "CASE WHEN ($allTitlePredicates) THEN 2 WHEN ($anyTitlePredicates) THEN 1 ELSE 0 END"

    val sql = """
        SELECT
            $SEARCH_SUMMARY_INNER_COLUMNS,
            NULL AS matched_snippet
        FROM notes n
        WHERE ${whereParts.joinToString(" AND ")}
        ORDER BY n.is_pinned DESC, $titleRankExpr DESC, n.${sortOrderClause(sortType)}
    """.trimIndent()

    return RoomRawQuery(sql) { stmt ->
        for (i in args.indices) {
            stmt.bindText(i + 1, args[i])
        }
    }
}

/**
 * Returns true when at least one search term is NOT already visible in the card's title or
 * default preview lines (meaning it matched deeper in the note body, so showing the extracted
 * body snippet improves scannability).
 */
fun shouldUseSearchSnippet(
    resolvedTitle: String,
    resolvedPreview: String,
    terms: List<String>
): Boolean {
    if (terms.isEmpty()) return false
    return !terms.all { term ->
        resolvedTitle.contains(term, ignoreCase = true) ||
            resolvedPreview.contains(term, ignoreCase = true)
    }
}

/**
 * Collapses newlines and redundant whitespace in a raw SQL snippet for clean multi-line card display.
 */
fun normalizeSnippetForCard(rawSnippet: String?): String? {
    if (rawSnippet.isNullOrBlank()) return null
    val collapsed = MULTI_WHITESPACE_REGEX.replace(rawSnippet.trim(), " ").trim()
    return collapsed.takeIf { it.isNotEmpty() }
}
