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
import java.math.RoundingMode
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.random.Random

class SquareRootsModule : MathModule {
    override val id: String = ModuleIds.SQUARE_ROOTS
    override val displayName: String = "Square Roots"
    override val shortName: String = "√n"
    override val kind: ModuleKind = ModuleKind.CALCULATION
    override val answerInputMode: AnswerInputMode = AnswerInputMode.DECIMAL
    override val defaultDailyCount: Int = 4

    override val levels: List<LevelSpec> = listOf(
        LevelSpec(0, "Level 0", "Perfect squares up to 900", targetSeconds = 8, tolerance = Tolerance.Exact),
        LevelSpec(1, "Level 1", "Perfect squares up to 16,900", targetSeconds = 12, tolerance = Tolerance.Exact),
        LevelSpec(2, "Level 2", "Non-perfect, 10–999", targetSeconds = 25, tolerance = Tolerance.Absolute(BigDecimal("0.05"))),
        LevelSpec(3, "Level 3", "Small numbers 2–9 (×100 trick)", targetSeconds = 25, tolerance = Tolerance.Absolute(BigDecimal("0.01"))),
        LevelSpec(4, "Level 4", "Non-perfect, 4-digit", targetSeconds = 35, tolerance = Tolerance.Absolute(BigDecimal("0.05")))
    )

    private val smallNonSquares = listOf(2, 3, 5, 6, 7, 8)

    override fun generate(
        level: Int,
        random: Random,
        recentQuestionKeys: Set<String>,
        factWeights: Map<String, Double>
    ): Question {
        val clamped = clampLevel(level)
        return GeneratorUtils.retryNonRepeating(recentQuestionKeys) {
            when (clamped) {
                0 -> {
                    val root = random.nextInt(2, 31)
                    val n = root * root
                    Question(
                        moduleId = id,
                        level = 0,
                        questionKey = "sqrt:$n",
                        prompt = "√$n",
                        operands = listOf(n.toString()),
                        correctAnswerDisplay = root.toString(),
                        exactValue = BigDecimal(root),
                        inputMode = AnswerInputMode.INTEGER,
                        factKey = "L0"
                    )
                }
                1 -> {
                    val root = if (random.nextDouble() < 0.25) {
                        GeneratorUtils.nextIntAvoidingMultiplesOf10(11, 29, random)
                    } else {
                        GeneratorUtils.nextIntAvoidingMultiplesOf10(31, 130, random)
                    }
                    val n = root * root
                    Question(
                        moduleId = id,
                        level = 1,
                        questionKey = "sqrt:$n",
                        prompt = "√$n",
                        operands = listOf(n.toString()),
                        correctAnswerDisplay = root.toString(),
                        exactValue = BigDecimal(root),
                        inputMode = AnswerInputMode.INTEGER,
                        factKey = "L1"
                    )
                }
                2 -> buildDecimalRootQuestion(clamped, randomNonPerfect(10, 999, random), scaleDisplay = 2)
                3 -> {
                    val n = smallNonSquares[random.nextInt(smallNonSquares.size)]
                    buildDecimalRootQuestion(clamped, n, scaleDisplay = 3)
                }
                else -> buildDecimalRootQuestion(clamped, randomNonPerfect(1000, 9999, random), scaleDisplay = 2)
            }
        }
    }

    private fun buildDecimalRootQuestion(level: Int, n: Int, scaleDisplay: Int): Question {
        val exact = bigDecimalSqrt(BigDecimal(n), scale = 10)
        val display = exact.setScale(scaleDisplay, RoundingMode.HALF_UP)
            .stripTrailingZeros()
            .let { if (it.scale() < 0) it.setScale(0) else it }
            .toPlainString()
        val hint = if (level == 3) {
            "Answer as a decimal (±0.01, use ×100 trick)"
        } else {
            "Answer as a decimal (±0.05)"
        }
        return Question(
            moduleId = id,
            level = level,
            questionKey = "sqrt:$n",
            prompt = "√$n",
            operands = listOf(n.toString()),
            correctAnswerDisplay = display,
            exactValue = exact,
            inputMode = AnswerInputMode.DECIMAL,
            hint = hint,
            factKey = "L$level"
        )
    }

    private fun randomNonPerfect(min: Int, max: Int, random: Random): Int {
        while (true) {
            val n = random.nextInt(min, max + 1)
            val r = floor(sqrt(n.toDouble())).toInt()
            if (r * r != n && (r + 1) * (r + 1) != n) return n
        }
    }

    override fun explain(question: Question): WorkedSolution {
        val n = question.operands.firstOrNull()?.toIntOrNull() ?: 0
        val steps = mutableListOf<SolutionStep>()

        if (question.level <= 1) {
            val root = floor(sqrt(n.toDouble())).toInt()
            val tens = root / 10
            val units = root % 10
            steps += SolutionStep(
                "${tens * 10}² = ${tens * tens * 100} ≤ $n < ${(tens + 1) * (tens + 1) * 100} = ${(tens + 1) * 10}²",
                "Bracket the tens digit ($tens)"
            )
            steps += SolutionStep(
                "Last digit of $n is ${n % 10} → units digit is $units (check $root²)",
                "Verify exact root"
            )
            steps += SolutionStep("$root × $root = $n", "√$n = $root")
            return WorkedSolution("Perfect Square Bracketing", steps, root.toString())
        }

        if (question.level == 3) {
            val scaled = n * 100
            val x = floor(sqrt(scaled.toDouble())).toInt()
            val xSq = x * x
            val num = scaled - xSq
            val den = 2 * x + 1
            val frac = BigDecimal(num).divide(BigDecimal(den), 2, RoundingMode.HALF_UP)
            val approxScaled = BigDecimal(x).add(frac)
            val approxDiv10 = approxScaled.divide(BigDecimal(10), 3, RoundingMode.HALF_UP)

            steps += SolutionStep("√$n = √$scaled ÷ 10", "Multiply inside by 100, then divide root by 10")
            steps += SolutionStep("$x² = $xSq ≤ $scaled", "Nearest perfect square below $scaled")
            steps += SolutionStep(
                "√$scaled ≈ $x + ($scaled − $xSq) / (2×$x + 1) = $x + $num/$den ≈ ${approxScaled.toPlainString()}",
                "Apply x + (N − x²)/(2x + 1)"
            )
            steps += SolutionStep(
                "${approxScaled.toPlainString()} ÷ 10 = ${approxDiv10.toPlainString()} (exact ≈ ${question.correctAnswerDisplay})",
                "Shift decimal 1 place left"
            )
            return WorkedSolution("×100 Trick + Square Root Formula", steps, question.correctAnswerDisplay)
        }

        val x = floor(sqrt(n.toDouble())).toInt()
        val xSq = x * x
        val num = n - xSq
        val den = 2 * x + 1
        val frac = BigDecimal(num).divide(BigDecimal(den), 2, RoundingMode.HALF_UP)
        val approx = BigDecimal(x).add(frac)
        steps += SolutionStep("$x² = $xSq ≤ $n", "Find nearest perfect square below $n")
        steps += SolutionStep(
            "√$n ≈ $x + ($n − $xSq) / (2×$x + 1) = $x + $num/$den",
            "Apply x + (N − x²)/(2x + 1)"
        )
        steps += SolutionStep(
            "$x + ${frac.toPlainString()} = ${approx.toPlainString()} (true ≈ ${question.correctAnswerDisplay})",
            "Compare with true value"
        )
        return WorkedSolution("Linear Square-Root Approximation", steps, question.correctAnswerDisplay)
    }

    companion object {
        /**
         * Pure-Kotlin Newton-Raphson square root using BigDecimal so it works identically on API 28+.
         */
        fun bigDecimalSqrt(value: BigDecimal, scale: Int = 10): BigDecimal {
            require(value >= BigDecimal.ZERO)
            if (value.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO
            var x = BigDecimal(sqrt(value.toDouble()).toString())
            val two = BigDecimal(2)
            repeat(12) {
                x = x.add(value.divide(x, scale + 4, RoundingMode.HALF_UP))
                    .divide(two, scale + 4, RoundingMode.HALF_UP)
            }
            return x.setScale(scale, RoundingMode.HALF_UP)
        }
    }
}

