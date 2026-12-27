package com.speedmath.domain.model

import kotlinx.serialization.Serializable
import java.math.BigDecimal

/**
 * Stable string identifiers for built-in math modules.
 * Future modules simply declare a new unique string key and register in [com.speedmath.domain.modules.ModuleRegistry].
 */
object ModuleIds {
    const val ADDITION = "addition"
    const val SUBTRACTION = "subtraction"
    const val MULTIPLICATION = "multiplication"
    const val DIVISION = "division"
    const val SQUARES_RECALL = "squares_recall"
    const val SQUARES_ABOVE_30 = "squares_above_30"
    const val SQUARE_ROOTS = "square_roots"
    const val CUBES_RECALL = "cubes_recall"
}

enum class ModuleKind {
    CALCULATION,
    RECALL
}

enum class AnswerInputMode {
    INTEGER,
    DECIMAL
}

sealed interface Tolerance {
    data object Exact : Tolerance
    data class Absolute(val delta: BigDecimal) : Tolerance
    data class Relative(val ratio: BigDecimal) : Tolerance
}

data class LevelSpec(
    val index: Int,
    val label: String,
    val description: String,
    val targetSeconds: Int,
    val tolerance: Tolerance = Tolerance.Exact
)

data class Question(
    val moduleId: String,
    val level: Int,
    val questionKey: String,
    val prompt: String,
    val operands: List<String>,
    val correctAnswerDisplay: String,
    val exactValue: BigDecimal,
    val inputMode: AnswerInputMode,
    val hint: String? = null,
    val factKey: String? = null
)

data class GradeResult(
    val isCorrect: Boolean,
    val userInputNormalized: String,
    val correctAnswerDisplay: String,
    val gaveUp: Boolean = false
)

data class SolutionStep(
    val expression: String,
    val note: String
)

data class WorkedSolution(
    val methodTitle: String,
    val steps: List<SolutionStep>,
    val finalAnswer: String
)

@Serializable
enum class SessionMode {
    FULL,
    MINIMUM,
    PLACEMENT,
    GRID_DRILL
}

@Serializable
enum class SessionStatus {
    IN_PROGRESS,
    COMPLETED,
    ABANDONED
}

