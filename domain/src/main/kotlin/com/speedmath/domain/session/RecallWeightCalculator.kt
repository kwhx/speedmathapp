package com.speedmath.domain.session

/**
 * Computes per-fact sampling weights for recall modules (Squares 1-30, Cubes).
 * Weak, slow, and stale facts get higher weights; facts already asked in the current session
 * get dampened so one session explores a healthy spread of facts.
 */
object RecallWeightCalculator {
    data class FactAttemptSummary(
        val factKey: String,
        val isCorrect: Boolean,
        val timeTakenMs: Long,
        val timestampMs: Long
    )

    fun computeWeights(
        allFacts: List<String>,
        history: List<FactAttemptSummary>,
        targetSeconds: Int,
        nowMs: Long,
        currentSessionFactCounts: Map<String, Int> = emptyMap()
    ): Map<String, Double> {
        val grouped = history.groupBy { it.factKey }
        val targetMs = (targetSeconds.coerceAtLeast(1) * 1000L).toDouble()
        val dayMs = 86_400_000.0

        return allFacts.associateWith { fact ->
            val attempts = grouped[fact].orEmpty()
            val baseWeight = if (attempts.isEmpty()) {
                3.0
            } else {
                val accuracy = attempts.count { it.isCorrect }.toDouble() / attempts.size
                val errorBoost = 1.0 + 3.0 * (1.0 - accuracy)

                val correctTimes = attempts.filter { it.isCorrect }.map { it.timeTakenMs }.sorted()
                val medianMs = if (correctTimes.isEmpty()) {
                    targetMs * 1.5
                } else {
                    correctTimes[correctTimes.size / 2].toDouble()
                }
                val slownessRatio = ((medianMs / targetMs) - 1.0).coerceIn(0.0, 2.5)
                val speedBoost = 1.0 + slownessRatio

                val lastSeenMs = attempts.maxOf { it.timestampMs }
                val daysSince = ((nowMs - lastSeenMs).coerceAtLeast(0L)) / dayMs
                val stalenessBoost = 1.0 + (daysSince / 7.0).coerceAtMost(2.0)

                errorBoost * speedBoost * stalenessBoost
            }

            val inSessionCount = currentSessionFactCounts[fact] ?: 0
            val sessionPenalty = when (inSessionCount) {
                0 -> 1.0
                1 -> 0.20
                else -> 0.05
            }
            (baseWeight * sessionPenalty).coerceAtLeast(0.05)
        }
    }
}

