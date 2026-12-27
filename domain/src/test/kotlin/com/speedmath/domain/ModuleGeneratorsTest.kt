package com.speedmath.domain

import com.speedmath.domain.model.AnswerInputMode
import com.speedmath.domain.model.ModuleIds
import com.speedmath.domain.model.Question
import com.speedmath.domain.modules.AdditionGridDrillGenerator
import com.speedmath.domain.modules.AdditionModule
import com.speedmath.domain.modules.CubesRecallModule
import com.speedmath.domain.modules.DivisionModule
import com.speedmath.domain.modules.GridItemType
import com.speedmath.domain.modules.ModuleRegistry
import com.speedmath.domain.modules.MultiplicationModule
import com.speedmath.domain.modules.SquareRootsModule
import com.speedmath.domain.modules.SquaresAbove30Module
import com.speedmath.domain.modules.SquaresRecallModule
import com.speedmath.domain.modules.SubtractionModule
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleGeneratorsTest {

    @Test
    fun allModulesRegisteredInExpectedOrder() {
        val ids = ModuleRegistry.modules.map { it.id }
        assertEquals(
            listOf(
                ModuleIds.ADDITION,
                ModuleIds.SUBTRACTION,
                ModuleIds.MULTIPLICATION,
                ModuleIds.DIVISION,
                ModuleIds.SQUARES_RECALL,
                ModuleIds.SQUARES_ABOVE_30,
                ModuleIds.SQUARE_ROOTS,
                ModuleIds.CUBES_RECALL
            ),
            ids
        )
    }

    @Test
    fun additionBoundsAnswersAndExplainers() {
        val mod = AdditionModule()
        val rng = Random(42)
        val expectedSpecs = listOf(
            Triple(5, 10, 20),
            Triple(10, 20, 30),
            Triple(5, 2, 39),
            Triple(10, 2, 59),
            Triple(5, 2, 99),
            Triple(10, 10, 99)
        )
        for (level in mod.levels.indices) {
            val (count, minV, maxV) = expectedSpecs[level]
            repeat(1000) {
                val q = mod.generate(level, rng)
                val ops = q.operands.map { it.toInt() }
                assertEquals(count, ops.size)
                assertTrue(ops.all { it in minV..maxV }, "L$level out of bounds: $ops")
                val sum = ops.sum()
                assertEquals(BigDecimal(sum), q.exactValue)
                assertTrue(mod.grade(q, sum.toString()).isCorrect)
                assertFalse(mod.grade(q, (sum + 1).toString()).isCorrect)
                val gaveUp = mod.grade(q, "")
                assertFalse(gaveUp.isCorrect)
                assertTrue(gaveUp.gaveUp)
                val sol = mod.explain(q)
                assertTrue(sol.steps.isNotEmpty())
                assertEquals(q.correctAnswerDisplay, sol.finalAnswer)
            }
        }
    }

    @Test
    fun subtractionBoundsBorrowRulesAndExplainers() {
        val mod = SubtractionModule()
        val rng = Random(101)
        for (level in mod.levels.indices) {
            repeat(1000) {
                val q = mod.generate(level, rng)
                val a = q.operands[0].toInt()
                val b = q.operands[1].toInt()
                assertTrue(a > b, "Answer must be positive: $a - $b")
                assertEquals(BigDecimal(a - b), q.exactValue)
                when (level) {
                    0 -> {
                        assertTrue(a in 10..99 && b in 2..9)
                    }
                    1 -> {
                        assertTrue(a in 10..99 && b in 11..99 && b % 10 != 0)
                        assertTrue(a % 10 >= b % 10, "L1 must have no borrow: $a - $b")
                    }
                    2 -> {
                        assertTrue(a in 10..99 && b in 11..99 && b % 10 != 0)
                        assertTrue(a % 10 < b % 10, "L2 must require borrow: $a - $b")
                    }
                    3 -> assertTrue(a in 100..999 && b in 11..99 && b % 10 != 0)
                    4 -> assertTrue(a in 100..999 && b in 101..999 && b % 10 != 0)
                    5 -> assertTrue(a in 1000..9999 && b in 101..9999 && b % 10 != 0)
                }
                assertTrue(mod.grade(q, (a - b).toString()).isCorrect)
                assertFalse(mod.grade(q, (a - b + 1).toString()).isCorrect)
                val sol = mod.explain(q)
                assertEquals(q.correctAnswerDisplay, sol.finalAnswer)
            }
        }
    }

    @Test
    fun multiplicationBoundsAndNoTrivialTens() {
        val mod = MultiplicationModule()
        val rng = Random(202)
        for (level in mod.levels.indices) {
            repeat(1000) {
                val q = mod.generate(level, rng)
                val a = q.operands[0].toInt()
                val b = q.operands[1].toInt()
                assertTrue(a != 10 && b != 10 && a != 1 && b != 1)
                if (level > 0) {
                    assertTrue(a % 10 != 0 && b % 10 != 0, "Avoid multiples of 10 above L0: $a x $b")
                }
                when (level) {
                    0 -> assertTrue(a in 2..9 && b in 2..9)
                    1 -> assertTrue(a in 11..19 && b in 2..9)
                    2 -> assertTrue(a in 21..99 && b in 2..9)
                    3 -> assertTrue(a in 11..99 && b in 11..25)
                    4 -> assertTrue(a in 11..99 && b in 11..99)
                    5 -> assertTrue(a in 101..999 && b in 11..99)
                }
                val prod = a.toLong() * b.toLong()
                assertEquals(BigDecimal(prod), q.exactValue)
                assertTrue(mod.grade(q, prod.toString()).isCorrect)
                val sol = mod.explain(q)
                assertEquals(q.correctAnswerDisplay, sol.finalAnswer)
            }
        }
    }

    @Test
    fun divisionBoundsAndRelativeErrorTolerances() {
        val mod = DivisionModule()
        val rng = Random(303)
        for (level in mod.levels.indices) {
            repeat(1000) {
                val q = mod.generate(level, rng)
                assertEquals("Answer as a decimal", q.hint)
                assertEquals(AnswerInputMode.DECIMAL, q.inputMode)
                val aStr = q.operands[0]
                val bStr = q.operands[1]
                val a = aStr.toInt()
                val b = bStr.toInt()
                assertTrue(a != b)
                when (level) {
                    0 -> assertTrue(a in 2..9 && b in 2..9)
                    1 -> assertTrue(a in 11..99 && b in 11..99 && a % 10 != 0 && b % 10 != 0)
                    2 -> assertTrue(a in 101..999 && b in 101..999 && a % 10 != 0 && b % 10 != 0)
                    3 -> assertTrue(a in 1001..9999 && b in 1001..9999 && a % 10 != 0 && b % 10 != 0)
                    4 -> assertTrue(aStr.length != bStr.length && aStr.length in 2..6 && bStr.length in 2..6)
                }
                assertTrue(mod.grade(q, q.exactValue.toPlainString()).isCorrect)
                assertTrue(mod.grade(q, q.correctAnswerDisplay).isCorrect)
                assertTrue(mod.explain(q).steps.isNotEmpty())
            }
        }

        // Verify the 32 / 73 note example explicitly: 0.43 and 0.44 pass 2%, feedback shows 0.438
        val exact32by73 = BigDecimal(32).divide(BigDecimal(73), 10, RoundingMode.HALF_UP)
        val q32by73 = Question(
            moduleId = ModuleIds.DIVISION,
            level = 1,
            questionKey = "div:32/73",
            prompt = "32 ÷ 73",
            operands = listOf("32", "73"),
            correctAnswerDisplay = DivisionModule.formatDisplay(exact32by73),
            exactValue = exact32by73,
            inputMode = AnswerInputMode.DECIMAL
        )
        assertEquals("0.438", q32by73.correctAnswerDisplay)
        assertTrue(mod.grade(q32by73, "0.43").isCorrect)
        assertTrue(mod.grade(q32by73, "0.44").isCorrect)
        assertTrue(mod.grade(q32by73, "0.438").isCorrect)
        assertFalse(mod.grade(q32by73, "0.41").isCorrect)

        // Verify L3 1% relative error boundary
        val qL3 = Question(
            moduleId = ModuleIds.DIVISION,
            level = 3,
            questionKey = "div:5000/2000",
            prompt = "5000 ÷ 2000",
            operands = listOf("5000", "2000"),
            correctAnswerDisplay = "2.5",
            exactValue = BigDecimal("2.5"),
            inputMode = AnswerInputMode.DECIMAL
        )
        assertTrue(mod.grade(qL3, "2.52").isCorrect) // 0.8% error <= 1%
        assertFalse(mod.grade(qL3, "2.54").isCorrect) // 1.6% error > 1%
    }

    @Test
    fun squaresRecallAndAbove30Rules() {
        val recall = SquaresRecallModule()
        val rng = Random(404)
        repeat(1000) {
            val q = recall.generate(0, rng)
            val n = q.operands[0].toInt()
            assertTrue(n in 1..30)
            assertEquals(BigDecimal(n * n), q.exactValue)
            assertTrue(recall.grade(q, (n * n).toString()).isCorrect)
        }

        // Weighted sampling picks weak fact "17" much more often than strong fact "2"
        val weights = (1..30).associate { it.toString() to if (it == 17) 20.0 else 1.0 }
        var count17 = 0
        var count2 = 0
        repeat(600) {
            val f = recall.generate(0, rng, factWeights = weights).factKey
            if (f == "17") count17++
            if (f == "2") count2++
        }
        assertTrue(count17 > count2 * 4, "Expected weak fact 17 ($count17) >> strong fact 2 ($count2)")

        val above30 = SquaresAbove30Module()
        for (level in above30.levels.indices) {
            repeat(1000) {
                val q = above30.generate(level, rng)
                val n = q.operands[0].toInt()
                assertTrue(n % 10 != 0)
                when (level) {
                    0 -> assertTrue(n in 51..80)
                    1 -> assertTrue(n in 31..80)
                    2 -> assertTrue(n in 31..130)
                }
                assertEquals(BigDecimal(n * n), q.exactValue)
                assertEquals(q.correctAnswerDisplay, above30.explain(q).finalAnswer)
            }
        }
    }

    @Test
    fun squareRootsBoundsAndSqrt3Fix() {
        val mod = SquareRootsModule()
        val rng = Random(505)
        for (level in mod.levels.indices) {
            repeat(1000) {
                val q = mod.generate(level, rng)
                val n = q.operands[0].toInt()
                val rootDouble = sqrt(n.toDouble())
                when (level) {
                    0 -> {
                        assertTrue(n in 4..900)
                        val r = floor(rootDouble).toInt()
                        assertEquals(n, r * r)
                        assertEquals(AnswerInputMode.INTEGER, q.inputMode)
                    }
                    1 -> {
                        assertTrue(n in 121..16900)
                        val r = floor(rootDouble).toInt()
                        assertEquals(n, r * r)
                        assertEquals(AnswerInputMode.INTEGER, q.inputMode)
                    }
                    2 -> {
                        assertTrue(n in 10..999)
                        val r = floor(rootDouble).toInt()
                        assertTrue(r * r != n)
                        assertEquals(AnswerInputMode.DECIMAL, q.inputMode)
                    }
                    3 -> {
                        assertTrue(n in listOf(2, 3, 5, 6, 7, 8))
                        assertEquals(AnswerInputMode.DECIMAL, q.inputMode)
                    }
                    4 -> {
                        assertTrue(n in 1000..9999)
                        val r = floor(rootDouble).toInt()
                        assertTrue(r * r != n)
                        assertEquals(AnswerInputMode.DECIMAL, q.inputMode)
                    }
                }
                assertTrue(abs(q.exactValue.toDouble() - rootDouble) < 1e-6)
                assertTrue(mod.grade(q, q.correctAnswerDisplay).isCorrect)
                assertTrue(mod.explain(q).steps.isNotEmpty())
            }
        }

        // Verify sqrt(3) bug from notes is fixed: ~1.732, NOT 17.32
        val exactSqrt3 = SquareRootsModule.bigDecimalSqrt(BigDecimal(3), scale = 10)
        val qSqrt3 = Question(
            moduleId = ModuleIds.SQUARE_ROOTS,
            level = 3,
            questionKey = "sqrt:3",
            prompt = "√3",
            operands = listOf("3"),
            correctAnswerDisplay = "1.732",
            exactValue = exactSqrt3,
            inputMode = AnswerInputMode.DECIMAL
        )
        assertTrue(mod.grade(qSqrt3, "1.73").isCorrect)
        assertTrue(mod.grade(qSqrt3, "1.74").isCorrect)
        assertFalse(mod.grade(qSqrt3, "1.75").isCorrect) // > 0.01 error
        assertFalse(mod.grade(qSqrt3, "17.32").isCorrect)
        val sol = mod.explain(qSqrt3)
        assertTrue(sol.steps.last().expression.contains("1.73"))
    }

    @Test
    fun cubesRecallBounds() {
        val mod = CubesRecallModule()
        val rng = Random(606)
        val maxByLevel = listOf(10, 15, 20)
        for (level in mod.levels.indices) {
            repeat(1000) {
                val q = mod.generate(level, rng)
                val n = q.operands[0].toInt()
                assertTrue(n in 1..maxByLevel[level])
                assertEquals(BigDecimal(n * n * n), q.exactValue)
                assertTrue(mod.grade(q, (n * n * n).toString()).isCorrect)
            }
        }
    }

    @Test
    fun sevenDayNonRepetitionAvoidsRecentKeys() {
        val mul = MultiplicationModule()
        val rng = Random(707)
        val recent = mutableSetOf<String>()
        repeat(40) {
            val q = mul.generate(level = 4, random = rng, recentQuestionKeys = recent)
            assertFalse(q.questionKey in recent, "Repeated recent key ${q.questionKey}")
            recent += q.questionKey
        }
    }

    @Test
    fun additionGridDrillProducesConsistentRowAndColTotals() {
        val drill = AdditionGridDrillGenerator.generate(Random(808))
        assertEquals(10, drill.rowHeaders.size)
        assertEquals(10, drill.colHeaders.size)
        assertEquals(120, drill.prompts.size)

        val cells = drill.prompts.filter { it.type == GridItemType.CELL_SUM }
        val rowTotals = drill.prompts.filter { it.type == GridItemType.ROW_TOTAL }
        val colTotals = drill.prompts.filter { it.type == GridItemType.COL_TOTAL }

        assertEquals(100, cells.size)
        assertEquals(10, rowTotals.size)
        assertEquals(10, colTotals.size)

        for (r in 0 until 10) {
            val expectedRow = cells.filter { it.row == r }.sumOf { it.expectedAnswer }
            assertEquals(expectedRow, rowTotals.first { it.row == r }.expectedAnswer)
        }
        for (c in 0 until 10) {
            val expectedCol = cells.filter { it.col == c }.sumOf { it.expectedAnswer }
            assertEquals(expectedCol, colTotals.first { it.col == c }.expectedAnswer)
        }
    }
}

