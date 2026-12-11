package `in`.rahulja.medicinekit.data.queries

import androidx.sqlite.db.SimpleSQLiteQuery
import `in`.rahulja.medicinekit.data.dto.Kit
import `in`.rahulja.medicinekit.utils.BLANK
import `in`.rahulja.medicinekit.utils.enums.Sorting

object MedicinesQueryBuilder {
    fun selectBy(search: String, order: Sorting, hideEmpty: Boolean, kits: Set<Kit>): SimpleSQLiteQuery {
        val args = mutableListOf<Any>()
        val basicQuery = StringBuilder(
            """
                SELECT m.id, m.productName, m.nameAlias, m.prodAmount, m.doseType, m.expDate, m.prodFormNormName,
                (SELECT image FROM images WHERE medicineId = m.id ORDER BY position ASC LIMIT 1) as image,
                (SELECT GROUP_CONCAT(kitId) FROM medicines_kits WHERE medicineId = m.id) as kitIdsString
                FROM medicines m
                WHERE 1=1
                """.trimIndent()
        )

        if (hideEmpty) {
            basicQuery.append(" AND m.prodAmount > 0")
        }

        if (search.isNotBlank()) {
            basicQuery.append(" AND m.id IN (SELECT rowid FROM medicines_fts WHERE medicines_fts MATCH ?)")
            args.add(buildFtsQuery(search))
        }

        if (kits.isNotEmpty()) {
            val kitIds = kits.map(Kit::kitId)
            val placeholders = kitIds.joinToString(",") { "?" }

            basicQuery.append(" AND m.id IN (SELECT medicineId FROM medicines_kits WHERE kitId IN ($placeholders))")
            args.addAll(kitIds)
        }

        val orderClause = when (order) {
            Sorting.IN_NAME -> "COALESCE(NULLIF(m.nameAlias, ''), m.productName) COLLATE NOCASE ASC"
            Sorting.RE_NAME -> "COALESCE(NULLIF(m.nameAlias, ''), m.productName) COLLATE NOCASE DESC"
            Sorting.IN_DATE -> "(m.expDate < 0), m.expDate ASC"
            Sorting.RE_DATE -> "(m.expDate < 0), m.expDate DESC"
        }

        basicQuery.append(" ORDER BY $orderClause")

        return SimpleSQLiteQuery(basicQuery.toString(), args.toTypedArray())
    }

    private fun buildFtsQuery(search: String): String {
        // Per-token prefix terms AND-joined. Quoted-phrase prefix ("para"*) matches nothing in FTS4.
        val terms = search.trim().split(Regex("\\s+"))
            .mapNotNull { token ->
                val clean = token.replace(Regex("[^\\p{L}\\p{N}_-]"), "")
                if (clean.isEmpty()) null else "$clean*"
            }
        return terms.joinToString(" AND ").ifBlank { "*" }
    }

    val selectAll = selectBy(BLANK, Sorting.IN_NAME, false, emptySet())
}