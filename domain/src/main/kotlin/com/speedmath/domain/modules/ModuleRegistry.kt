package com.speedmath.domain.modules

/**
 * Single registration point for all active SpeedMath modules.
 * Preserves the fixed daily routine order.
 */
object ModuleRegistry {
    val modules: List<MathModule> = listOf(
        AdditionModule(),
        SubtractionModule(),
        MultiplicationModule(),
        DivisionModule(),
        SquaresRecallModule(),
        SquaresAbove30Module(),
        SquareRootsModule(),
        CubesRecallModule()
    )

    private val byId: Map<String, MathModule> = modules.associateBy { it.id }

    fun get(moduleId: String): MathModule =
        byId[moduleId] ?: error("Unknown moduleId: $moduleId")

    fun find(moduleId: String): MathModule? = byId[moduleId]
}

