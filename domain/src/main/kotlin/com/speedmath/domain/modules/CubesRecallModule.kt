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

class CubesRecallModule : MathModule {
    override val id: String = ModuleIds.CUBES_RECALL
    override val displayName: String = "Cubes"
    override val shortName: String = "Cubes"
    override val kind: ModuleKind = ModuleKind.RECALL
    override val answerInputMode: AnswerInputMode = AnswerInputMode.INTEGER
    override val defaultDailyCount: Int = 6

    override val levels: List<LevelSpec> = listOf(
        LevelSpec(0, "Level 0", "1–10", targetSeconds = 5, tolerance = Tolerance.Exact),
        LevelSpec(1, "Level 1", "1–15", targetSeconds = 5, tolerance = Tolerance.Exact),
        LevelSpec(2, "Level 2", "1–20", targetSeconds = 5, tolerance = Tolerance.Exact)
    )

    override fun generate(
        level: Int,
        random: Random,
        recentQuestionKeys: Set<String>,
        factWeights: Map<String, Double>
    ): Question {
        val clamped = clampLevel(level)
        val maxBase = when (clamped) {
            0 -> 10
            1 -> 15
            else -> 20
        }
        val facts = (1..maxBase).map { it.toString() }
        val picked = GeneratorUtils.weightedPick(facts, factWeights, random).toInt()
        val cube = picked * picked * picked
        return Question(
            moduleId = id,
            level = clamped,
            questionKey = "cube_recall:$picked",
            prompt = "$picked³",
            operands = listOf(picked.toString()),
            correctAnswerDisplay = cube.toString(),
            exactValue = BigDecimal(cube),
            inputMode = answerInputMode,
            factKey = picked.toString()
        )
    }

    override fun explain(question: Question): WorkedSolution {
        val n = question.operands.firstOrNull()?.toIntOrNull() ?: 0
        val sq = n * n
        val cube = sq * n
        val steps = listOf(
            SolutionStep("$n² = $sq", "Recall $n²"),
            SolutionStep("$sq × $n = $cube", "Multiply $sq by $n — hold $cube for 2 seconds")
        )
        return WorkedSolution("Cubes Retrieval", steps, cube.toString())
    }
}

