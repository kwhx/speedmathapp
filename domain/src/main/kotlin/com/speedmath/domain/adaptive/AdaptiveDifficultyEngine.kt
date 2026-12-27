package com.speedmath.domain.adaptive

import com.speedmath.domain.modules.MathModule
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale

data class AttemptSample(
    val timestampMs: Long,
    val localDate: LocalDate,
    val level: Int,
    val isCorrect: Boolean,
    val timeTakenMs: Long,
    val discarded: Boolean = false
)

data class AdaptiveDecision(
    val moduleId: String,
    val moduleName: String,
    val previousLevel: Int,
    val newLevel: Int,
    val newLevelLabel: String,
    val reason: String?
) {
    val changed: Boolean get() = previousLevel != newLevel
}

/**
 * Pure-Kotlin adaptive difficulty evaluator.
 *
 * Rules:
 * - Promote +1 level when last 15 valid attempts at current level (since last level change):
 *   1) span >= 2 distinct calendar days,
 *   2) accuracy >= 90%,
 *   3) median time on correct answers <= targetSeconds.
 * - Demote -1 level when >= 10 valid attempts at current level and last 10 have accuracy < 70%.
 * - Never jump more than 1 level; window resets after any level change.
 */
object AdaptiveDifficultyEngine {
    const val PROMOTE_WINDOW = 15
    const val PROMOTE_MIN_DAYS = 2
    val PROMOTE_MIN_ACCURACY = BigDecimal("0.90")

    const val DEMOTE_WINDOW = 10
    val DEMOTE_MIN_ACCURACY = BigDecimal("0.70")

    fun evaluate(
        module: MathModule,
        currentLevel: Int,
        windowResetAtMs: Long,
        attempts: List<AttemptSample>,
        targetSecondsOverride: Int? = null
    ): AdaptiveDecision {
        val clampedLevel = module.clampLevel(currentLevel)
        val maxLevel = module.levels.lastIndex
        val spec = module.levelSpec(clampedLevel)
        val targetSeconds = targetSecondsOverride ?: spec.targetSeconds

        val eligible = attempts
            .asSequence()
            .filter { !it.discarded && it.level == clampedLevel && it.timestampMs >= windowResetAtMs }
            .sortedBy { it.timestampMs }
            .toList()

        // Check promotion first if eligible (>= 15 attempts and not already at max)
        if (clampedLevel < maxLevel && eligible.size >= PROMOTE_WINDOW) {
            val window = eligible.takeLast(PROMOTE_WINDOW)
            val distinctDays = window.map { it.localDate }.distinct().size
            val correctList = window.filter { it.isCorrect }
            val accuracy = BigDecimal(correctList.size)
                .divide(BigDecimal(window.size), 4, RoundingMode.HALF_UP)

            if (distinctDays >= PROMOTE_MIN_DAYS && accuracy >= PROMOTE_MIN_ACCURACY && correctList.isNotEmpty()) {
                val medianMs = medianLong(correctList.map { it.timeTakenMs })
                if (medianMs <= targetSeconds * 1000L) {
                    val nextLevel = clampedLevel + 1
                    val nextSpec = module.levelSpec(nextLevel)
                    val pct = accuracy.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toInt()
                    val medianSec = String.format(Locale.US, "%.1f", medianMs / 1000.0)
                    return AdaptiveDecision(
                        moduleId = module.id,
                        moduleName = module.displayName,
                        previousLevel = clampedLevel,
                        newLevel = nextLevel,
                        newLevelLabel = nextSpec.label,
                        reason = "${module.displayName} → ${nextSpec.label}: $pct% accuracy across $distinctDays days, ${medianSec}s median (target ${targetSeconds}s)"
                    )
                }
            }
        }

        // Check demotion (>= 10 attempts and not already at Level 0)
        if (clampedLevel > 0 && eligible.size >= DEMOTE_WINDOW) {
            val window = eligible.takeLast(DEMOTE_WINDOW)
            val correctCount = window.count { it.isCorrect }
            val accuracy = BigDecimal(correctCount)
                .divide(BigDecimal(window.size), 4, RoundingMode.HALF_UP)
            if (accuracy < DEMOTE_MIN_ACCURACY) {
                val prevLevel = clampedLevel - 1
                val prevSpec = module.levelSpec(prevLevel)
                val pct = accuracy.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP).toInt()
                return AdaptiveDecision(
                    moduleId = module.id,
                    moduleName = module.displayName,
                    previousLevel = clampedLevel,
                    newLevel = prevLevel,
                    newLevelLabel = prevSpec.label,
                    reason = "${module.displayName} → ${prevSpec.label}: $pct% accuracy over last $DEMOTE_WINDOW answers (below 70%)"
                )
            }
        }

        return AdaptiveDecision(
            moduleId = module.id,
            moduleName = module.displayName,
            previousLevel = clampedLevel,
            newLevel = clampedLevel,
            newLevelLabel = spec.label,
            reason = null
        )
    }

    internal fun medianLong(values: List<Long>): Long {
        require(values.isNotEmpty())
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2L
        }
    }
}

/**
 * Interactive placement probe state machine for one module.
 * Asks [questionsPerLevel] questions starting at Level 0 and climbs while accurate and within target time.
 */
class ModulePlacementProbe(
    val module: MathModule,
    private val questionsPerLevel: Int = 2
) {
    var currentProbeLevel: Int = 0
        private set
    var placedLevel: Int? = null
        private set

    private val currentLevelResults = mutableListOf<Pair<Boolean, Long>>()

    val isFinished: Boolean get() = placedLevel != null

    fun recordAnswer(isCorrect: Boolean, timeTakenMs: Long) {
        if (isFinished) return
        currentLevelResults += (isCorrect to timeTakenMs)

        if (!isCorrect) {
            placedLevel = (currentProbeLevel - 1).coerceAtLeast(0)
            return
        }

        val targetMs = module.levelSpec(currentProbeLevel).targetSeconds * 1000L
        if (currentLevelResults.size >= questionsPerLevel) {
            val medianTime = AdaptiveDifficultyEngine.medianLong(currentLevelResults.map { it.second })
            if (medianTime <= targetMs && currentProbeLevel < module.levels.lastIndex) {
                currentProbeLevel += 1
                currentLevelResults.clear()
            } else {
                placedLevel = if (medianTime <= (targetMs * 1.25).toLong()) {
                    currentProbeLevel
                } else {
                    (currentProbeLevel - 1).coerceAtLeast(0)
                }
            }
        }
    }
}

