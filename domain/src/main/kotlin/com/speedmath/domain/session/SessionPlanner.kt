package com.speedmath.domain.session

import com.speedmath.domain.config.RoutineConfig
import com.speedmath.domain.modules.MathModule
import com.speedmath.domain.modules.ModuleRegistry

data class ModulePlanItem(
    val module: MathModule,
    val level: Int,
    val questionCount: Int,
    val targetSeconds: Int
)

data class SessionPlan(
    val isMinimumDay: Boolean,
    val items: List<ModulePlanItem>
) {
    val totalQuestions: Int = items.sumOf { it.questionCount }
}

object SessionPlanner {
    fun buildPlan(
        config: RoutineConfig,
        levelsByModule: Map<String, Int>,
        isMinimumDay: Boolean,
        modules: List<MathModule> = ModuleRegistry.modules
    ): SessionPlan {
        val items = modules.map { module ->
            val level = module.clampLevel(levelsByModule[module.id] ?: 0)
            val count = config.countFor(module.id, isMinimumDay, module.defaultDailyCount)
            val defaultTarget = module.levelSpec(level).targetSeconds
            val targetSeconds = config.targetSecondsFor(module.id, level, defaultTarget)
            ModulePlanItem(
                module = module,
                level = level,
                questionCount = count,
                targetSeconds = targetSeconds
            )
        }
        return SessionPlan(isMinimumDay = isMinimumDay, items = items)
    }
}

