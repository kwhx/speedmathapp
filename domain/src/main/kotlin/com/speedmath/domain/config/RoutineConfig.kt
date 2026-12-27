package com.speedmath.domain.config

import com.speedmath.domain.model.ModuleIds
import kotlinx.serialization.Serializable

/**
 * Central defaults for daily question counts, minimum-day halving, and per-level target seconds.
 * User overrides are persisted in [RoutineConfig].
 */
object RoutineDefaults {
    val orderedModuleIds: List<String> = listOf(
        ModuleIds.ADDITION,
        ModuleIds.SUBTRACTION,
        ModuleIds.MULTIPLICATION,
        ModuleIds.DIVISION,
        ModuleIds.SQUARES_RECALL,
        ModuleIds.SQUARES_ABOVE_30,
        ModuleIds.SQUARE_ROOTS,
        ModuleIds.CUBES_RECALL
    )

    val defaultDailyCounts: Map<String, Int> = mapOf(
        ModuleIds.ADDITION to 5,
        ModuleIds.SUBTRACTION to 10,
        ModuleIds.MULTIPLICATION to 8,
        ModuleIds.DIVISION to 6,
        ModuleIds.SQUARES_RECALL to 10,
        ModuleIds.SQUARES_ABOVE_30 to 5,
        ModuleIds.SQUARE_ROOTS to 4,
        ModuleIds.CUBES_RECALL to 6
    )

    fun minimumDayCount(fullCount: Int): Int =
        if (fullCount <= 0) 0 else (fullCount + 1) / 2
}

@Serializable
data class RoutineConfig(
    val dailyCounts: Map<String, Int> = RoutineDefaults.defaultDailyCounts,
    /** Key format: "<moduleId>:<levelIndex>" -> targetSeconds */
    val targetSecondsOverrides: Map<String, Int> = emptyMap()
) {
    fun countFor(moduleId: String, isMinimumDay: Boolean, fallback: Int): Int {
        val full = (dailyCounts[moduleId] ?: fallback).coerceAtLeast(1)
        return if (isMinimumDay) RoutineDefaults.minimumDayCount(full) else full
    }

    fun targetSecondsFor(moduleId: String, levelIndex: Int, defaultTargetSeconds: Int): Int {
        return targetSecondsOverrides["$moduleId:$levelIndex"] ?: defaultTargetSeconds
    }
}

