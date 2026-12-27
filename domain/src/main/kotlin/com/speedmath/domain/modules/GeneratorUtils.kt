package com.speedmath.domain.modules

import com.speedmath.domain.model.Question
import kotlin.random.Random

internal object GeneratorUtils {
    fun retryNonRepeating(
        recentQuestionKeys: Set<String>,
        maxAttempts: Int = 60,
        producer: () -> Question
    ): Question {
        var candidate = producer()
        if (candidate.questionKey !in recentQuestionKeys) return candidate
        repeat(maxAttempts - 1) {
            candidate = producer()
            if (candidate.questionKey !in recentQuestionKeys) return candidate
        }
        return candidate
    }

    fun nextIntAvoidingMultiplesOf10(
        min: Int,
        max: Int,
        random: Random
    ): Int {
        require(min <= max)
        val hasNonMultiple = (min..max).any { it % 10 != 0 }
        if (!hasNonMultiple) return random.nextInt(min, max + 1)
        while (true) {
            val value = random.nextInt(min, max + 1)
            if (value % 10 != 0) return value
        }
    }

    fun weightedPick(
        items: List<String>,
        weights: Map<String, Double>,
        random: Random
    ): String {
        require(items.isNotEmpty())
        val positiveWeights = items.map { (weights[it] ?: 1.0).coerceAtLeast(0.05) }
        val total = positiveWeights.sum()
        var target = random.nextDouble() * total
        for (i in items.indices) {
            target -= positiveWeights[i]
            if (target <= 0.0) return items[i]
        }
        return items.last()
    }
}

