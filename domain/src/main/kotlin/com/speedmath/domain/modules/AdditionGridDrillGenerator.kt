package com.speedmath.domain.modules

import kotlin.random.Random

enum class GridItemType {
    CELL_SUM,
    ROW_TOTAL,
    COL_TOTAL
}

data class GridPrompt(
    val index: Int,
    val type: GridItemType,
    val row: Int,
    val col: Int,
    val label: String,
    val promptText: String,
    val expectedAnswer: Int
)

data class AdditionGridDrill(
    val rowHeaders: List<Int>,
    val colHeaders: List<Int>,
    val prompts: List<GridPrompt>
)

/**
 * Generates the optional 10x10 two-digit addition drill from the notes as a sequence of
 * mobile-friendly direct prompts: row[r] + col[c] cell by cell, row totals after each row,
 * and column totals at the end.
 */
object AdditionGridDrillGenerator {
    fun generate(random: Random = Random.Default): AdditionGridDrill {
        val rowHeaders = List(10) { GeneratorUtils.nextIntAvoidingMultiplesOf10(11, 99, random) }
        val colHeaders = List(10) { GeneratorUtils.nextIntAvoidingMultiplesOf10(11, 99, random) }

        val prompts = mutableListOf<GridPrompt>()
        var idx = 0

        for (r in 0 until 10) {
            var rowSum = 0
            for (c in 0 until 10) {
                val cellVal = rowHeaders[r] + colHeaders[c]
                rowSum += cellVal
                prompts += GridPrompt(
                    index = idx++,
                    type = GridItemType.CELL_SUM,
                    row = r,
                    col = c,
                    label = "Row ${r + 1}, Col ${c + 1}",
                    promptText = "${rowHeaders[r]} + ${colHeaders[c]}",
                    expectedAnswer = cellVal
                )
            }
            prompts += GridPrompt(
                index = idx++,
                type = GridItemType.ROW_TOTAL,
                row = r,
                col = -1,
                label = "Row ${r + 1} Total",
                promptText = "Row ${r + 1} total (${rowHeaders[r]} + all columns)",
                expectedAnswer = rowSum
            )
        }

        for (c in 0 until 10) {
            var colSum = 0
            for (r in 0 until 10) {
                colSum += rowHeaders[r] + colHeaders[c]
            }
            prompts += GridPrompt(
                index = idx++,
                type = GridItemType.COL_TOTAL,
                row = -1,
                col = c,
                label = "Col ${c + 1} Total",
                promptText = "Column ${c + 1} total (${colHeaders[c]} + all rows)",
                expectedAnswer = colSum
            )
        }

        return AdditionGridDrill(
            rowHeaders = rowHeaders,
            colHeaders = colHeaders,
            prompts = prompts
        )
    }
}

