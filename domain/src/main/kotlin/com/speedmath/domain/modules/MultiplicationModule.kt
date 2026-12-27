package com.speedmath.domain.modules

import com.speedmath.domain.model.AnswerInputMode
import com.speedmath.domain.model.LevelSpec
import com.speedmath.domain.model.ModuleIds
import com.speedmath.domain.model.ModuleKind
import com.speedmath.domain.model.Question
import com.speedmath.domain.model.SolutionStep
import com.speedmath.domain.model.Tolerance
import com.speedmath.domain.model.WorkedSolution
import java.math.BigDecimal
import kotlin.random.Random

class MultiplicationModule : MathModule {
    override val id: String = ModuleIds.MULTIPLICATION
    override val displayName: String = "Multiplication"
    override val shortName: String = "Mul"
    override val kind: ModuleKind = ModuleKind.CALCULATION
    override val answerInputMode: AnswerInputMode = AnswerInputMode.INTEGER
    override val defaultDailyCount: Int = 8

    override val levels: List<LevelSpec> = listOf(
        LevelSpec(0, "Level 0", "2–9 × 2–9", targetSeconds = 3, tolerance = Tolerance.Exact),
        LevelSpec(1, "Level 1", "11–19 × 2–9", targetSeconds = 6, tolerance = Tolerance.Exact),
        LevelSpec(2, "Level 2", "2-digit × 1-digit", targetSeconds = 10, tolerance = Tolerance.Exact),
        LevelSpec(3, "Level 3", "2-digit × 11–25", targetSeconds = 15, tolerance = Tolerance.Exact),
        LevelSpec(4, "Level 4", "2-digit × 2-digit", targetSeconds = 20, tolerance = Tolerance.Exact),
        LevelSpec(5, "Master", "3-digit × 2-digit", targetSeconds = 35, tolerance = Tolerance.Exact)
    )

    override fun generate(
        level: Int,
        random: Random,
        recentQuestionKeys: Set<String>,
        factWeights: Map<String, Double>
    ): Question {
        val clamped = clampLevel(level)
        return GeneratorUtils.retryNonRepeating(recentQuestionKeys) {
            val (a, b) = when (clamped) {
                0 -> random.nextInt(2, 10) to random.nextInt(2, 10)
                1 -> random.nextInt(11, 20) to random.nextInt(2, 10)
                2 -> GeneratorUtils.nextIntAvoidingMultiplesOf10(21, 99, random) to random.nextInt(2, 10)
                3 -> {
                    val left = GeneratorUtils.nextIntAvoidingMultiplesOf10(12, 99, random)
                    val right = GeneratorUtils.nextIntAvoidingMultiplesOf10(11, 25, random)
                    left to right
                }
                4 -> {
                    val left = GeneratorUtils.nextIntAvoidingMultiplesOf10(12, 99, random)
                    val right = GeneratorUtils.nextIntAvoidingMultiplesOf10(12, 99, random)
                    left to right
                }
                else -> {
                    val left = GeneratorUtils.nextIntAvoidingMultiplesOf10(102, 999, random)
                    val right = GeneratorUtils.nextIntAvoidingMultiplesOf10(12, 99, random)
                    left to right
                }
            }

            val product = a.toLong() * b.toLong()
            val canonicalKey = if (a <= b) "mul:${a}x$b" else "mul:${b}x$a"
            Question(
                moduleId = id,
                level = clamped,
                questionKey = canonicalKey,
                prompt = "$a × $b",
                operands = listOf(a.toString(), b.toString()),
                correctAnswerDisplay = product.toString(),
                exactValue = BigDecimal(product),
                inputMode = answerInputMode,
                factKey = "L$clamped"
            )
        }
    }

    override fun explain(question: Question): WorkedSolution {
        val a = question.operands.getOrNull(0)?.toIntOrNull() ?: 0
        val b = question.operands.getOrNull(1)?.toIntOrNull() ?: 0
        val product = a.toLong() * b.toLong()
        val steps = mutableListOf<SolutionStep>()

        return when {
            a < 10 && b < 10 -> {
                steps += SolutionStep("$a × $b = $product", "Direct single-digit product")
                WorkedSolution("Direct Table Recall", steps, product.toString())
            }
            b < 10 -> {
                val tens = (a / 10) * 10
                val units = a % 10
                val p1 = tens * b
                val p2 = units * b
                steps += SolutionStep("$a = $tens + $units", "Split $a into tens and units")
                steps += SolutionStep("$tens × $b = $p1", "Multiply tens part")
                steps += SolutionStep("$units × $b = $p2", "Multiply units part")
                steps += SolutionStep("$p1 + $p2 = $product", "Combine partial products")
                WorkedSolution("Tens & Units Decomposition", steps, product.toString())
            }
            a in 10..99 && b in 10..99 -> {
                // Two-Digit Cross-Multiplication from notes (§6.3)
                val aT = a / 10
                val aU = a % 10
                val bT = b / 10
                val bU = b % 10
                val hundredsTerm = aT * bT * 100
                val cross1 = aT * bU * 10
                val cross2 = aU * bT * 10
                val unitsTerm = aU * bU
                steps += SolutionStep("($aT × $bT) × 100 = $hundredsTerm", "Multiply tens digits")
                steps += SolutionStep("($aT × $bU) × 10 = $cross1", "Outer cross-product")
                steps += SolutionStep("($aU × $bT) × 10 = $cross2", "Inner cross-product")
                steps += SolutionStep("$aU × $bU = $unitsTerm", "Multiply units digits")
                steps += SolutionStep(
                    "$hundredsTerm + $cross1 + $cross2 + $unitsTerm = $product",
                    "Sum all partial products"
                )
                WorkedSolution("Two-Digit Cross-Multiplication", steps, product.toString())
            }
            else -> {
                // Decomposition for 3-digit × 2-digit (§6.1)
                val bTens = b / 10
                val bUnits = b % 10
                val partTens = a.toLong() * bTens * 10L
                val partUnits = a.toLong() * bUnits
                steps += SolutionStep("$a × $bTens = ${a * bTens} → ×10 = $partTens", "Multiply by tens digit (${bTens}0)")
                steps += SolutionStep("$a × $bUnits = $partUnits", "Multiply by units digit ($bUnits)")
                steps += SolutionStep("$partTens + $partUnits = $product", "Add partial products")
                WorkedSolution("Multiplication by Decomposition", steps, product.toString())
            }
        }
    }
}

