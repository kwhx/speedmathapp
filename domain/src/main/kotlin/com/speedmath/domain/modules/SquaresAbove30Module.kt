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

class SquaresAbove30Module : MathModule {
    override val id: String = ModuleIds.SQUARES_ABOVE_30
    override val displayName: String = "Squares Above 30"
    override val shortName: String = "Sq 31+"
    override val kind: ModuleKind = ModuleKind.CALCULATION
    override val answerInputMode: AnswerInputMode = AnswerInputMode.INTEGER
    override val defaultDailyCount: Int = 5

    override val levels: List<LevelSpec> = listOf(
        LevelSpec(0, "Level 0", "51–80", targetSeconds = 12, tolerance = Tolerance.Exact),
        LevelSpec(1, "Level 1", "31–50 (+ 51–80 mix)", targetSeconds = 12, tolerance = Tolerance.Exact),
        LevelSpec(2, "Level 2", "81–130 (+ lower mix)", targetSeconds = 15, tolerance = Tolerance.Exact)
    )

    override fun generate(
        level: Int,
        random: Random,
        recentQuestionKeys: Set<String>,
        factWeights: Map<String, Double>
    ): Question {
        val clamped = clampLevel(level)
        return GeneratorUtils.retryNonRepeating(recentQuestionKeys) {
            val n = when (clamped) {
                0 -> GeneratorUtils.nextIntAvoidingMultiplesOf10(51, 80, random)
                1 -> {
                    if (random.nextDouble() < 0.25) {
                        GeneratorUtils.nextIntAvoidingMultiplesOf10(51, 80, random)
                    } else {
                        GeneratorUtils.nextIntAvoidingMultiplesOf10(31, 50, random)
                    }
                }
                else -> {
                    val roll = random.nextDouble()
                    when {
                        roll < 0.15 -> GeneratorUtils.nextIntAvoidingMultiplesOf10(51, 80, random)
                        roll < 0.30 -> GeneratorUtils.nextIntAvoidingMultiplesOf10(31, 50, random)
                        else -> GeneratorUtils.nextIntAvoidingMultiplesOf10(81, 130, random)
                    }
                }
            }
            val sq = n * n
            Question(
                moduleId = id,
                level = clamped,
                questionKey = "sq_above30:$n",
                prompt = "$n²",
                operands = listOf(n.toString()),
                correctAnswerDisplay = sq.toString(),
                exactValue = BigDecimal(sq),
                inputMode = answerInputMode,
                factKey = "L$clamped"
            )
        }
    }

    override fun explain(question: Question): WorkedSolution {
        val n = question.operands.firstOrNull()?.toIntOrNull() ?: 0
        val sq = n * n
        val steps = mutableListOf<SolutionStep>()

        return if (n in 31..80) {
            val x = n - 50
            val xSq = x * x
            val lastTwo = xSq % 100
            val carry = xSq / 100
            val firstDigits = 25 + x + carry
            val xSigned = if (x >= 0) "+$x" else "$x"
            val xLabel = if (x >= 0) "$x" else "($x)"

            steps += SolutionStep("$n = 50 + ($xSigned)", "Express relative to base 50")
            steps += SolutionStep("$xLabel² = $xSq", "Last two digits = ${lastTwo.toString().padStart(2, '0')}, carry = $carry")
            steps += SolutionStep(
                if (carry > 0) "25 + ($xSigned) + $carry = $firstDigits" else "25 + ($xSigned) = $firstDigits",
                "Compute leading digits from 25 + x + carry"
            )
            steps += SolutionStep(
                "$firstDigits | ${lastTwo.toString().padStart(2, '0')} = $sq",
                "Combine leading digits and last two digits"
            )
            WorkedSolution("Base-50 Method (50 ± x)", steps, sq.toString())
        } else {
            val x = n - 100
            val xSq = x * x
            val lastTwo = xSq % 100
            val carry = xSq / 100
            val firstDigits = n + x + carry
            val xSigned = if (x >= 0) "+$x" else "$x"
            val xLabel = if (x >= 0) "$x" else "($x)"

            steps += SolutionStep("$n = 100 + ($xSigned)", "Express relative to base 100")
            steps += SolutionStep("$xLabel² = $xSq", "Last two digits = ${lastTwo.toString().padStart(2, '0')}, carry = $carry")
            steps += SolutionStep(
                if (carry > 0) "$n + ($xSigned) + $carry = $firstDigits" else "$n + ($xSigned) = $firstDigits",
                "Compute leading digits from n + x + carry"
            )
            steps += SolutionStep(
                "$firstDigits | ${lastTwo.toString().padStart(2, '0')} = $sq",
                "Combine leading digits and last two digits"
            )
            WorkedSolution("Base-100 Method (100 ± x)", steps, sq.toString())
        }
    }
}

