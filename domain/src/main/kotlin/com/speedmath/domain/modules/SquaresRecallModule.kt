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

class SquaresRecallModule : MathModule {
    override val id: String = ModuleIds.SQUARES_RECALL
    override val displayName: String = "Squares 1–30"
    override val shortName: String = "Sq 1–30"
    override val kind: ModuleKind = ModuleKind.RECALL
    override val answerInputMode: AnswerInputMode = AnswerInputMode.INTEGER
    override val defaultDailyCount: Int = 10

    override val levels: List<LevelSpec> = listOf(
        LevelSpec(0, "All 1–30", "Instant recall of 1²–30²", targetSeconds = 4, tolerance = Tolerance.Exact)
    )

    private val allFacts: List<String> = (1..30).map { it.toString() }

    override fun generate(
        level: Int,
        random: Random,
        recentQuestionKeys: Set<String>,
        factWeights: Map<String, Double>
    ): Question {
        val picked = GeneratorUtils.weightedPick(allFacts, factWeights, random).toInt()
        val sq = picked * picked
        return Question(
            moduleId = id,
            level = 0,
            questionKey = "sq_recall:$picked",
            prompt = "$picked²",
            operands = listOf(picked.toString()),
            correctAnswerDisplay = sq.toString(),
            exactValue = BigDecimal(sq),
            inputMode = answerInputMode,
            factKey = picked.toString()
        )
    }

    override fun explain(question: Question): WorkedSolution {
        val n = question.operands.firstOrNull()?.toIntOrNull() ?: 0
        val sq = n * n
        val steps = mutableListOf<SolutionStep>()
        if (n > 10) {
            val a = (n / 10) * 10
            val b = n % 10
            if (b != 0) {
                steps += SolutionStep(
                    "($a + $b)² = ${a * a} + ${2 * a * b} + ${b * b} = $sq",
                    "Check via (a + b)² if not yet instant"
                )
            }
        }
        steps += SolutionStep("$n × $n = $sq", "Hold $sq in memory for 2 seconds")
        return WorkedSolution("Squares 1–30 Retrieval", steps, sq.toString())
    }
}

