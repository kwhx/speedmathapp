package com.speedmath.domain.modules

import com.speedmath.domain.model.AnswerInputMode
import com.speedmath.domain.model.GradeResult
import com.speedmath.domain.model.LevelSpec
import com.speedmath.domain.model.ModuleKind
import com.speedmath.domain.model.Question
import com.speedmath.domain.model.Tolerance
import com.speedmath.domain.model.WorkedSolution
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.random.Random

/**
 * Contract every SpeedMath training module implements.
 * Adding a new module requires implementing this interface and registering it in [ModuleRegistry].
 */
interface MathModule {
    val id: String
    val displayName: String
    val shortName: String
    val kind: ModuleKind
    val answerInputMode: AnswerInputMode
    val defaultDailyCount: Int
    val levels: List<LevelSpec>

    /**
     * Generates a question for [level] (clamped to valid range).
     *
     * @param recentQuestionKeys Canonical keys shown in the last 7 days (avoided for CALCULATION modules).
     * @param factWeights Optional per-fact weights for RECALL modules (higher weight = more frequent).
     */
    fun generate(
        level: Int,
        random: Random = Random.Default,
        recentQuestionKeys: Set<String> = emptySet(),
        factWeights: Map<String, Double> = emptyMap()
    ): Question

    fun grade(question: Question, rawInput: String): GradeResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return GradeResult(
                isCorrect = false,
                userInputNormalized = "",
                correctAnswerDisplay = question.correctAnswerDisplay,
                gaveUp = true
            )
        }

        val parsed = trimmed.toBigDecimalOrNull()
            ?: return GradeResult(
                isCorrect = false,
                userInputNormalized = trimmed,
                correctAnswerDisplay = question.correctAnswerDisplay
            )

        val levelSpec = levels.getOrElse(question.level) { levels.last() }
        val isCorrect = when (val tol = levelSpec.tolerance) {
            Tolerance.Exact -> parsed.compareTo(question.exactValue) == 0
            is Tolerance.Absolute -> parsed.subtract(question.exactValue).abs() <= tol.delta
            is Tolerance.Relative -> {
                val exactAbs = question.exactValue.abs()
                if (exactAbs.compareTo(BigDecimal.ZERO) == 0) {
                    parsed.compareTo(BigDecimal.ZERO) == 0
                } else {
                    val relError = parsed.subtract(question.exactValue)
                        .abs()
                        .divide(exactAbs, 10, RoundingMode.HALF_UP)
                    relError <= tol.ratio
                }
            }
        }

        return GradeResult(
            isCorrect = isCorrect,
            userInputNormalized = trimmed,
            correctAnswerDisplay = question.correctAnswerDisplay
        )
    }

    fun explain(question: Question): WorkedSolution

    fun clampLevel(level: Int): Int = level.coerceIn(0, levels.lastIndex)

    fun levelSpec(level: Int): LevelSpec = levels[clampLevel(level)]
}

