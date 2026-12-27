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
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.random.Random

class DivisionModule : MathModule {
    override val id: String = ModuleIds.DIVISION
    override val displayName: String = "Division"
    override val shortName: String = "Div"
    override val kind: ModuleKind = ModuleKind.CALCULATION
    override val answerInputMode: AnswerInputMode = AnswerInputMode.DECIMAL
    override val defaultDailyCount: Int = 6

    override val levels: List<LevelSpec> = listOf(
        LevelSpec(0, "Level 0", "1-digit ÷ 1-digit", targetSeconds = 6, tolerance = Tolerance.Relative(BigDecimal("0.02"))),
        LevelSpec(1, "Level 1", "2-digit ÷ 2-digit", targetSeconds = 12, tolerance = Tolerance.Relative(BigDecimal("0.02"))),
        LevelSpec(2, "Level 2", "3-digit ÷ 3-digit", targetSeconds = 20, tolerance = Tolerance.Relative(BigDecimal("0.02"))),
        LevelSpec(3, "Level 3", "4-digit ÷ 4-digit", targetSeconds = 30, tolerance = Tolerance.Relative(BigDecimal("0.01"))),
        LevelSpec(4, "Master", "Unequal lengths, up to 6 digits", targetSeconds = 45, tolerance = Tolerance.Relative(BigDecimal("0.01")))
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
                    var num: Int
                    var den: Int
                    do {
                        num = random.nextInt(2, 10)
                        den = random.nextInt(2, 10)
                    } while (num == den || num % den == 0)
                    num to den
                }
                1 -> pickEqualLengthPair(11, 99, random)
                2 -> pickEqualLengthPair(101, 999, random)
                3 -> pickEqualLengthPair(1001, 9999, random)
                else -> pickUnequalLengthPair(random)
            }

            val exact = BigDecimal(a).divide(BigDecimal(b), 10, RoundingMode.HALF_UP)
            val display = formatDisplay(exact)
            Question(
                moduleId = id,
                level = clamped,
                questionKey = "div:$a/$b",
                prompt = "$a ÷ $b",
                operands = listOf(a.toString(), b.toString()),
                correctAnswerDisplay = display,
                exactValue = exact,
                inputMode = answerInputMode,
                hint = "Answer as a decimal",
                factKey = "L$clamped"
            )
        }
    }

    private fun pickEqualLengthPair(min: Int, max: Int, random: Random): Pair<Int, Int> {
        while (true) {
            val a = GeneratorUtils.nextIntAvoidingMultiplesOf10(min, max, random)
            val b = GeneratorUtils.nextIntAvoidingMultiplesOf10(min, max, random)
            if (a != b) return a to b
        }
    }

    private fun pickUnequalLengthPair(random: Random): Pair<Int, Int> {
        val ranges = listOf(
            2 to (11..99),
            3 to (101..999),
            4 to (1001..9999),
            5 to (10001..99999),
            6 to (100001..999999)
        )
        val (lenA, rangeA) = ranges[random.nextInt(ranges.size)]
        val candidatesB = ranges.filter { abs(it.first - lenA) >= 2 }.ifEmpty {
            ranges.filter { it.first != lenA }
        }
        val (_, rangeB) = candidatesB[random.nextInt(candidatesB.size)]
        val a = GeneratorUtils.nextIntAvoidingMultiplesOf10(rangeA.first, rangeA.last, random)
        val b = GeneratorUtils.nextIntAvoidingMultiplesOf10(rangeB.first, rangeB.last, random)
        return a to b
    }

    override fun explain(question: Question): WorkedSolution {
        val aStr = question.operands.getOrNull(0) ?: "0"
        val bStr = question.operands.getOrNull(1) ?: "1"
        val a = BigDecimal(aStr)
        val b = BigDecimal(bStr)
        val steps = mutableListOf<SolutionStep>()

        val lenDiff = aStr.length - bStr.length
        if (question.level == 4 && lenDiff != 0) {
            // Add-zeros method from notes (§3.3)
            val zerosAdded = abs(lenDiff)
            val zeros = "0".repeat(zerosAdded)
            val paddedA = if (lenDiff < 0) "${aStr}$zeros" else aStr
            val paddedB = if (lenDiff > 0) "${bStr}$zeros" else bStr
            val leadA = paddedA.take(3).toInt()
            val leadB = paddedB.take(3).toInt()
            val leadEst = BigDecimal(leadA).divide(BigDecimal(leadB), 3, RoundingMode.HALF_UP).toPlainString()
            val direction = if (lenDiff < 0) "left" else "right"
            val paddedTarget = if (lenDiff < 0) "numerator" else "denominator"

            steps += SolutionStep(
                "$paddedA ÷ $paddedB",
                "Add $zerosAdded zero(s) to $paddedTarget so both have ${maxOf(aStr.length, bStr.length)} digits"
            )
            steps += SolutionStep(
                "$leadA ÷ $leadB ≈ $leadEst",
                "Estimate using the leading 3 digits"
            )
            steps += SolutionStep(
                "Shift decimal $zerosAdded place(s) $direction → ${question.correctAnswerDisplay}",
                "Undo the $zerosAdded zero(s) added to $paddedTarget"
            )
            return WorkedSolution("Add-Zeros & Leading Digits Method", steps, question.correctAnswerDisplay)
        }

        // Quotients through percentages (§8.2)
        val pct = a.multiply(BigDecimal(100)).divide(b, 2, RoundingMode.HALF_UP)
        val wholePct = pct.toInt()
        val tenPct = b.divide(BigDecimal(10), 2, RoundingMode.HALF_UP)
        val onePct = b.divide(BigDecimal(100), 3, RoundingMode.HALF_UP)

        if (a >= b) {
            val hundreds = wholePct / 100
            val base = b.multiply(BigDecimal(hundreds))
            val rem1 = a.subtract(base)
            steps += SolutionStep(
                "$b × $hundreds = ${base.stripTrailingZeros().toPlainString()} (${hundreds * 100}%)",
                "100% of $b is $bStr"
            )
            steps += SolutionStep(
                "Remainder: $aStr − ${base.stripTrailingZeros().toPlainString()} = ${rem1.stripTrailingZeros().toPlainString()}",
                "10% of $bStr is ${tenPct.stripTrailingZeros().toPlainString()}"
            )
        } else {
            val tensDigit = wholePct / 10
            val approxTenPart = tenPct.multiply(BigDecimal(tensDigit))
            val rem = a.subtract(approxTenPart)
            steps += SolutionStep(
                "10% of $bStr = ${tenPct.stripTrailingZeros().toPlainString()} → × $tensDigit = ${approxTenPart.stripTrailingZeros().toPlainString()} (${tensDigit * 10}%)",
                "Find multiples of 10% fitting into $aStr"
            )
            steps += SolutionStep(
                "Remainder ≈ ${rem.stripTrailingZeros().toPlainString()} (1% ≈ ${onePct.stripTrailingZeros().toPlainString()})",
                "Convert remainder to percentage of $bStr"
            )
        }
        steps += SolutionStep(
            "${pct.stripTrailingZeros().toPlainString()}% → ${question.correctAnswerDisplay}",
            "Convert percentage back to decimal (÷ 100)"
        )

        return WorkedSolution("Quotients Through Percentages", steps, question.correctAnswerDisplay)
    }

    companion object {
        fun formatDisplay(exact: BigDecimal): String {
            if (exact.compareTo(BigDecimal.ZERO) == 0) return "0"
            val absVal = exact.abs()
            val formatted = if (absVal < BigDecimal("0.1")) {
                exact.round(MathContext(3, RoundingMode.HALF_UP))
            } else {
                exact.setScale(3, RoundingMode.HALF_UP)
            }
            val stripped = formatted.stripTrailingZeros()
            return if (stripped.scale() < 0) stripped.setScale(0).toPlainString() else stripped.toPlainString()
        }
    }
}

