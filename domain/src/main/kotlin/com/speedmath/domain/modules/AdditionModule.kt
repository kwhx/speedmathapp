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

class AdditionModule : MathModule {
    override val id: String = ModuleIds.ADDITION
    override val displayName: String = "Addition"
    override val shortName: String = "Add"
    override val kind: ModuleKind = ModuleKind.CALCULATION
    override val answerInputMode: AnswerInputMode = AnswerInputMode.INTEGER
    override val defaultDailyCount: Int = 5

    override val levels: List<LevelSpec> = listOf(
        LevelSpec(0, "Level 0", "5 numbers, 10–20", targetSeconds = 8, tolerance = Tolerance.Exact),
        LevelSpec(1, "Level 1", "10 numbers, 20–30", targetSeconds = 20, tolerance = Tolerance.Exact),
        LevelSpec(2, "Level 2", "5 numbers, 2–39", targetSeconds = 10, tolerance = Tolerance.Exact),
        LevelSpec(3, "Level 3", "10 numbers, 2–59", targetSeconds = 25, tolerance = Tolerance.Exact),
        LevelSpec(4, "Level 4", "5 numbers, 2–99", targetSeconds = 14, tolerance = Tolerance.Exact),
        LevelSpec(5, "Master", "10 numbers, 10–99", targetSeconds = 30, tolerance = Tolerance.Exact)
    )

    override fun generate(
        level: Int,
        random: Random,
        recentQuestionKeys: Set<String>,
        factWeights: Map<String, Double>
    ): Question {
        val clamped = clampLevel(level)
        val (count, minVal, maxVal) = when (clamped) {
            0 -> Triple(5, 10, 20)
            1 -> Triple(10, 20, 30)
            2 -> Triple(5, 2, 39)
            3 -> Triple(10, 2, 59)
            4 -> Triple(5, 2, 99)
            else -> Triple(10, 10, 99)
        }

        return GeneratorUtils.retryNonRepeating(recentQuestionKeys) {
            val numbers = List(count) {
                if (clamped >= 2) {
                    GeneratorUtils.nextIntAvoidingMultiplesOf10(minVal, maxVal, random)
                } else {
                    random.nextInt(minVal, maxVal + 1)
                }
            }
            val sum = numbers.sum()
            val key = "add:${numbers.joinToString("+")}"
            Question(
                moduleId = id,
                level = clamped,
                questionKey = key,
                prompt = numbers.joinToString(" + "),
                operands = numbers.map { it.toString() },
                correctAnswerDisplay = sum.toString(),
                exactValue = BigDecimal(sum),
                inputMode = answerInputMode,
                factKey = "L$clamped"
            )
        }
    }

    override fun explain(question: Question): WorkedSolution {
        val nums = question.operands.mapNotNull { it.toIntOrNull() }
        if (nums.isEmpty()) {
            return WorkedSolution("Tens & Units", emptyList(), question.correctAnswerDisplay)
        }
        val steps = mutableListOf<SolutionStep>()
        var running = nums.first()
        steps += SolutionStep(running.toString(), "Start with first number")

        for (i in 1 until nums.size) {
            val n = nums[i]
            val tens = (n / 10) * 10
            val units = n % 10
            if (tens > 0) {
                val next = running + tens
                steps += SolutionStep("$running + $tens = $next", "Add tens of $n")
                running = next
            }
            if (units > 0 || tens == 0) {
                val next = running + units
                val label = if (tens > 0) "Add units of $n" else "Add $n"
                steps += SolutionStep("$running + $units = $next", label)
                running = next
            }
        }
        return WorkedSolution(
            methodTitle = "Break into Tens & Units",
            steps = steps,
            finalAnswer = running.toString()
        )
    }
}

