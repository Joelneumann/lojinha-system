package de.joelneumann.lojinha.domain.service

import de.joelneumann.lojinha.domain.model.DiningHallMasterItem

/**
 * Parses CSV exports of the Dining Hall Master List.
 *
 * Supports two formats:
 * 1. The stakeholder's 2-column spreadsheet (`Quant.,Produtos`) where category headers appear
 *    as rows with an empty quantity column following a blank separator row (or matching known
 *    category headers), and only the first two columns are considered if extra columns exist.
 * 2. A 3-column format (`Category,Quantity,Product` / `Categoria,Quant.,Produtos`).
 */
object DiningHallMasterCsvParser {

    fun parse(csvContent: String): List<DiningHallMasterItem> {
        val lines = csvContent.lineSequence().map { it.trimEnd('\r') }.toList()
        if (lines.isEmpty()) return emptyList()

        val rows = lines.map { parseCsvRow(it) }
        val nonBlankHeaderRow = rows.firstOrNull { row -> row.any { it.isNotBlank() } } ?: return emptyList()
        val hasThreeColumnHeader = nonBlankHeaderRow.size >= 3 &&
            nonBlankHeaderRow[0].trim().lowercase().let { it == "category" || it == "categoria" } &&
            nonBlankHeaderRow[2].trim().lowercase().let { it == "product" || it == "produto" || it == "produtos" || it == "name" }

        return if (hasThreeColumnHeader) {
            parseThreeColumnFormat(rows)
        } else {
            parseTwoColumnSectionedFormat(rows)
        }
    }

    private fun parseThreeColumnFormat(rows: List<List<String>>): List<DiningHallMasterItem> {
        val result = mutableListOf<DiningHallMasterItem>()
        var started = false
        for (row in rows) {
            if (!started) {
                if (row.any { it.isNotBlank() }) {
                    started = true
                }
                continue
            }
            val category = row.getOrNull(0)?.trim()?.ifBlank { null }
            val qty = row.getOrNull(1)?.trim()?.ifBlank { "1" } ?: "1"
            val name = row.getOrNull(2)?.trim().orEmpty()
            if (name.isBlank()) continue
            result.add(
                DiningHallMasterItem(
                    name = name,
                    defaultQuantity = qty,
                    category = category
                )
            )
        }
        return result
    }

    private fun parseTwoColumnSectionedFormat(rows: List<List<String>>): List<DiningHallMasterItem> {
        val result = mutableListOf<DiningHallMasterItem>()
        var currentCategory: String? = null
        var sawBlankRowSinceLastItem = true

        for (rawRow in rows) {
            val col0 = rawRow.getOrNull(0)?.trim().orEmpty()
            val col1 = rawRow.getOrNull(1)?.trim().orEmpty()

            if (col0.isBlank() && col1.isBlank()) {
                sawBlankRowSinceLastItem = true
                continue
            }

            // Skip spreadsheet title/header rows
            val lowerCol0 = col0.lowercase()
            val lowerCol1 = col1.lowercase()
            if (lowerCol0.startsWith("lista de compras") ||
                ((lowerCol0 == "quant." || lowerCol0 == "quant" || lowerCol0 == "quantity") &&
                    (lowerCol1 == "produtos" || lowerCol1 == "produto" || lowerCol1 == "products"))
            ) {
                sawBlankRowSinceLastItem = true
                continue
            }

            if (col1.isBlank()) {
                continue
            }

            // If quantity is blank right after a blank separator row, treat col1 as a category header
            if (col0.isBlank() && sawBlankRowSinceLastItem) {
                currentCategory = col1
                sawBlankRowSinceLastItem = false
                continue
            }

            sawBlankRowSinceLastItem = false
            result.add(
                DiningHallMasterItem(
                    name = col1,
                    defaultQuantity = col0.ifBlank { "1" },
                    category = currentCategory
                )
            )
        }
        return result
    }

    private fun parseCsvRow(line: String): List<String> {
        val cells = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    cells.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        cells.add(current.toString())
        return cells
    }
}
