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

class SubtractionModule : MathModule {
    override val id: String = ModuleIds.SUBTRACTION
    override val displayName: String = "Subtraction"
    override val shortName: String = "Sub"
    override val kind: ModuleKind = ModuleKind.CALCULATION
    override val answerInputMode: AnswerInputMode = AnswerInputMode.INTEGER
    override val defaultDailyCount: Int = 10

    override val levels: List<LevelSpec> = listOf(
        LevelSpec(0, "Level 0", "2-digit − 1-digit", targetSeconds = 3, tolerance = Tolerance.Exact),
        LevelSpec(1, "Level 1", "2-digit − 2-digit, no borrowing", targetSeconds = 4, tolerance = Tolerance.Exact),
        LevelSpec(2, "Level 2", "2-digit − 2-digit, with borrowing", targetSeconds = 6, tolerance = Tolerance.Exact),
        LevelSpec(3, "Level 3", "3-digit − 2-digit", targetSeconds = 8, tolerance = Tolerance.Exact),
        LevelSpec(4, "Level 4", "3-digit − 3-digit", targetSeconds = 10, tolerance = Tolerance.Exact),
        LevelSpec(5, "Master", "4-digit − 3 or 4-digit", targetSeconds = 15, tolerance = Tolerance.Exact)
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
                0 -> {
                    val top = random.nextInt(12, 100)
                    val bottom = random.nextInt(2, 10)
                    top to bottom
                }
                1 -> {
                    // 2-digit - 2-digit, no borrowing, b not multiple of 10
                    val bTens = random.nextInt(1, 9)
                    val aTens = random.nextInt(bTens + 1, 10)
                    val bUnits = random.nextInt(1, 10) // 1..9 avoids b % 10 == 0
                    val aUnits = random.nextInt(bUnits, 10)
                    (aTens * 10 + aUnits) to (bTens * 10 + bUnits)
                }
                2 -> {
                    // 2-digit - 2-digit, with borrowing, positive answer, b not multiple of 10
                    val bTens = random.nextInt(1, 9)
                    val aTens = random.nextInt(bTens + 1, 10)
                    val bUnits = random.nextInt(2, 10) // at least 2 so aUnits < bUnits can exist
                    val aUnits = random.nextInt(0, bUnits)
                    (aTens * 10 + aUnits) to (bTens * 10 + bUnits)
                }
                3 -> {
                    val top = GeneratorUtils.nextIntAvoidingMultiplesOf10(101, 999, random)
                    val bottom = GeneratorUtils.nextIntAvoidingMultiplesOf10(11, 99, random)
                    top to bottom
                }
                4 -> {
                    val top = GeneratorUtils.nextIntAvoidingMultiplesOf10(150, 999, random)
                    val bottom = GeneratorUtils.nextIntAvoidingMultiplesOf10(101, top - 11, random)
                    top to bottom
                }
                else -> {
                    val top = GeneratorUtils.nextIntAvoidingMultiplesOf10(1200, 9999, random)
                    val useFourDigitSub = random.nextBoolean() && top >= 1200
                    val minB = if (useFourDigitSub) 1001 else 101
                    val maxB = if (useFourDigitSub) top - 50 else 999
                    val bottom = GeneratorUtils.nextIntAvoidingMultiplesOf10(minB, maxB.coerceAtLeast(minB), random)
                    top to bottom
                }
            }

            val diff = a - b
            Question(
                moduleId = id,
                level = clamped,
                questionKey = "sub:$a-$b",
                prompt = "$a − $b",
                operands = listOf(a.toString(), b.toString()),
                correctAnswerDisplay = diff.toString(),
                exactValue = BigDecimal(diff),
                inputMode = answerInputMode,
                factKey = "L$clamped"
            )
        }
    }

    override fun explain(question: Question): WorkedSolution {
        val a = question.operands.getOrNull(0)?.toIntOrNull() ?: 0
        val b = question.operands.getOrNull(1)?.toIntOrNull() ?: 0
        val diff = a - b
        val steps = mutableListOf<SolutionStep>()
        val jumps = mutableListOf<Int>()

        if (a < 100 && b < 100) {
            val aUnits = a % 10
            val bUnits = b % 10
            if (aUnits == bUnits || a - b < 10) {
                steps += SolutionStep("$b + $diff = $a", "Direct jump from $b to $a")
                jumps += diff
            } else {
                // Units-matching distance bridge as in notes (e.g. 38 -> 42 -> 72)
                val firstJump = if (aUnits > bUnits) aUnits - bUnits else (10 + aUnits - bUnits)
                val mid = b + firstJump
                val secondJump = a - mid
                steps += SolutionStep("$b + $firstJump = $mid", "Match the units digit ($aUnits)")
                steps += SolutionStep("$mid + $secondJump = $a", "Jump by tens to $a")
                jumps += firstJump
                jumps += secondJump
            }
        } else {
            // Place-value distance bridging for 3- and 4-digit numbers
            var cursor = b
            val unitStep = if (cursor % 10 != 0 && cursor + (10 - cursor % 10) <= a) 10 - (cursor % 10) else 0
            if (unitStep > 0) {
                val next = cursor + unitStep
                steps += SolutionStep("$cursor + $unitStep = $next", "Bridge to nearest ten")
                jumps += unitStep
                cursor = next
            }
            val tenStep = if ((cursor % 100) != 0 && cursor + (100 - cursor % 100) <= a) 100 - (cursor % 100) else 0
            if (tenStep > 0) {
                val next = cursor + tenStep
                steps += SolutionStep("$cursor + $tenStep = $next", "Bridge to nearest hundred")
                jumps += tenStep
                cursor = next
            }
            val hundredJump = ((a - cursor) / 100) * 100
            if (hundredJump > 0) {
                val next = cursor + hundredJump
                steps += SolutionStep("$cursor + $hundredJump = $next", "Jump across hundreds")
                jumps += hundredJump
                cursor = next
            }
            val tail = a - cursor
            if (tail > 0) {
                steps += SolutionStep("$cursor + $tail = $a", "Remaining distance to $a")
                jumps += tail
            }
        }

        if (jumps.size > 1) {
            steps += SolutionStep("${jumps.joinToString(" + ")} = $diff", "Sum all jumps")
        }

        return WorkedSolution(
            methodTitle = "Distance on Number Line",
            steps = steps,
            finalAnswer = diff.toString()
        )
    }
}

