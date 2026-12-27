package com.speedmath.domain

import com.speedmath.domain.adaptive.AdaptiveDifficultyEngine
import com.speedmath.domain.adaptive.AttemptSample
import com.speedmath.domain.adaptive.ModulePlacementProbe
import com.speedmath.domain.backup.BackupAttempt
import com.speedmath.domain.backup.BackupBundle
import com.speedmath.domain.backup.BackupLevelHistory
import com.speedmath.domain.backup.BackupModuleState
import com.speedmath.domain.backup.BackupSession
import com.speedmath.domain.backup.BackupSettings
import com.speedmath.domain.config.RoutineConfig
import com.speedmath.domain.model.ModuleIds
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.model.SessionStatus
import com.speedmath.domain.modules.AdditionModule
import com.speedmath.domain.modules.ModuleRegistry
import com.speedmath.domain.modules.SubtractionModule
import com.speedmath.domain.session.CompletedDay
import com.speedmath.domain.session.RecallWeightCalculator
import com.speedmath.domain.session.SessionPlanner
import com.speedmath.domain.session.StreakCalculator
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AdaptiveAndSessionTest {

    private val day1 = LocalDate.of(2026, 12, 1)
    private val day2 = LocalDate.of(2026, 12, 2)

    private fun makeAttempts(
        count: Int,
        wrongIndices: Set<Int> = emptySet(),
        level: Int = 0,
        timeMs: Long = 5000L,
        twoDays: Boolean = true,
        startEpochMs: Long = 1_000_000L,
        discardedIndices: Set<Int> = emptySet()
    ): List<AttemptSample> {
        return (0 until count).map { i ->
            val day = if (twoDays && i >= count / 2) day2 else day1
            AttemptSample(
                timestampMs = startEpochMs + i * 10_000L,
                localDate = day,
                level = level,
                isCorrect = i !in wrongIndices,
                timeTakenMs = timeMs,
                discarded = i in discardedIndices
            )
        }
    }

    @Test
    fun promotesWhenLast15AcrossAtLeast2DaysMeetsAccuracyAndMedianTarget() {
        val add = AdditionModule() // L0 target = 8s
        // 14/15 = 93.3% >= 90%, median 7s <= 8s, 2 distinct days
        val attempts = makeAttempts(count = 15, wrongIndices = setOf(2), timeMs = 7000L, twoDays = true)
        val decision = AdaptiveDifficultyEngine.evaluate(
            module = add,
            currentLevel = 0,
            windowResetAtMs = 0L,
            attempts = attempts
        )
        assertTrue(decision.changed)
        assertEquals(0, decision.previousLevel)
        assertEquals(1, decision.newLevel)
        assertNotNull(decision.reason)
    }

    @Test
    fun doesNotPromoteOnSingleDayEvenWithPerfectFastAnswers() {
        val add = AdditionModule()
        val attempts = makeAttempts(count = 15, timeMs = 3000L, twoDays = false)
        val decision = AdaptiveDifficultyEngine.evaluate(add, 0, 0L, attempts)
        assertFalse(decision.changed)
        assertEquals(0, decision.newLevel)
    }

    @Test
    fun doesNotPromoteWhenAccuracyBelow90Percent() {
        val add = AdditionModule()
        // 13/15 = 86.7% < 90%
        val attempts = makeAttempts(count = 15, wrongIndices = setOf(1, 9), timeMs = 4000L, twoDays = true)
        val decision = AdaptiveDifficultyEngine.evaluate(add, 0, 0L, attempts)
        assertFalse(decision.changed)
    }

    @Test
    fun doesNotPromoteWhenMedianCorrectTimeExceedsTarget() {
        val add = AdditionModule() // L0 target = 8s
        val attempts = makeAttempts(count = 15, timeMs = 8500L, twoDays = true)
        val decision = AdaptiveDifficultyEngine.evaluate(add, 0, 0L, attempts)
        assertFalse(decision.changed)
    }

    @Test
    fun demotesWhenLast10AccuracyBelow70Percent() {
        val sub = SubtractionModule() // L2 target = 6s
        // 6/10 = 60% < 70%
        val attempts = makeAttempts(
            count = 10,
            wrongIndices = setOf(0, 2, 5, 8),
            level = 2,
            timeMs = 4000L
        )
        val decision = AdaptiveDifficultyEngine.evaluate(sub, 2, 0L, attempts)
        assertTrue(decision.changed)
        assertEquals(1, decision.newLevel)
        assertNotNull(decision.reason)
    }

    @Test
    fun doesNotDemoteAt70PercentOrAtLevel0() {
        val sub = SubtractionModule()
        // 7/10 = 70% -> stays
        val at70 = makeAttempts(count = 10, wrongIndices = setOf(1, 4, 9), level = 2)
        assertFalse(AdaptiveDifficultyEngine.evaluate(sub, 2, 0L, at70).changed)

        // 0/10 at Level 0 -> cannot go below 0
        val atL0 = makeAttempts(count = 10, wrongIndices = (0..9).toSet(), level = 0)
        assertFalse(AdaptiveDifficultyEngine.evaluate(sub, 0, 0L, atL0).changed)
    }

    @Test
    fun windowResetAndDiscardedAttemptsAreRespected() {
        val add = AdditionModule()
        val preReset = makeAttempts(count = 15, timeMs = 3000L, twoDays = true, startEpochMs = 1_000L)
        val postReset = makeAttempts(count = 5, timeMs = 3000L, twoDays = true, startEpochMs = 500_000L)
        val decision = AdaptiveDifficultyEngine.evaluate(
            module = add,
            currentLevel = 0,
            windowResetAtMs = 400_000L,
            attempts = preReset + postReset
        )
        assertFalse(decision.changed)

        // Discarded attempts do not count toward the 15-attempt window
        val withDiscarded = makeAttempts(
            count = 16,
            discardedIndices = setOf(0, 1), // leaves 14 valid < 15
            timeMs = 3000L,
            twoDays = true
        )
        assertFalse(AdaptiveDifficultyEngine.evaluate(add, 0, 0L, withDiscarded).changed)
    }

    @Test
    fun placementProbeAdvancesAndPlacesCorrectly() {
        val add = AdditionModule()
        val probe = ModulePlacementProbe(add, questionsPerLevel = 2)
        // Pass L0 fast (target 8s)
        probe.recordAnswer(true, 4000L)
        probe.recordAnswer(true, 5000L)
        assertEquals(1, probe.currentProbeLevel)
        assertFalse(probe.isFinished)

        // Pass L1 fast (target 20s)
        probe.recordAnswer(true, 12000L)
        probe.recordAnswer(true, 14000L)
        assertEquals(2, probe.currentProbeLevel)

        // Fail L2 -> placed at L1
        probe.recordAnswer(false, 9000L)
        assertTrue(probe.isFinished)
        assertEquals(1, probe.placedLevel)
    }

    @Test
    fun sessionPlannerFullAndMinimumCountsMatchSpec() {
        val config = RoutineConfig()
        val fullPlan = SessionPlanner.buildPlan(config, emptyMap(), isMinimumDay = false)
        assertEquals(listOf(5, 10, 8, 6, 10, 5, 4, 6), fullPlan.items.map { it.questionCount })
        assertEquals(54, fullPlan.totalQuestions)

        val minPlan = SessionPlanner.buildPlan(config, emptyMap(), isMinimumDay = true)
        assertEquals(listOf(3, 5, 4, 3, 5, 3, 2, 3), minPlan.items.map { it.questionCount })
        assertEquals(28, minPlan.totalQuestions)
    }

    @Test
    fun streakCalculatorHandlesFullMinimumAndGaps() {
        val today = LocalDate.of(2026, 12, 27)
        val days = listOf(
            CompletedDay(today.minusDays(10), SessionMode.FULL),
            CompletedDay(today.minusDays(9), SessionMode.FULL),
            CompletedDay(today.minusDays(8), SessionMode.FULL),
            CompletedDay(today.minusDays(7), SessionMode.FULL),
            // gap on day -6
            CompletedDay(today.minusDays(2), SessionMode.FULL),
            CompletedDay(today.minusDays(1), SessionMode.MINIMUM)
        )
        // Before finishing today, yesterday's streak of 2 is still alive
        val beforeToday = StreakCalculator.calculate(days, today)
        assertEquals(2, beforeToday.currentStreak)
        assertEquals(4, beforeToday.longestStreak)
        assertFalse(beforeToday.todayCompleted)

        // Completing today makes it 3
        val afterToday = StreakCalculator.calculate(days + CompletedDay(today, SessionMode.FULL), today)
        assertEquals(3, afterToday.currentStreak)
        assertEquals(4, afterToday.longestStreak)
        assertTrue(afterToday.todayCompleted)
        assertEquals(SessionMode.FULL, afterToday.todayMode)
        assertEquals(6, afterToday.totalFullDays)
        assertEquals(1, afterToday.totalMinimumDays)
    }

    @Test
    fun recallWeightsFavorUnseenWeakAndSlowFacts() {
        val now = 1_000_000_000L
        val history = listOf(
            // "2" is fast & accurate, seen recently
            RecallWeightCalculator.FactAttemptSummary("2", true, 1200L, now - 10_000L),
            RecallWeightCalculator.FactAttemptSummary("2", true, 1100L, now - 5_000L),
            // "17" is slow & inaccurate
            RecallWeightCalculator.FactAttemptSummary("17", false, 9000L, now - 86_400_000L * 3),
            RecallWeightCalculator.FactAttemptSummary("17", false, 8500L, now - 86_400_000L * 2)
        )
        val weights = RecallWeightCalculator.computeWeights(
            allFacts = listOf("2", "17", "23"),
            history = history,
            targetSeconds = 4,
            nowMs = now
        )
        assertTrue(weights.getValue("17") > weights.getValue("2") * 3.0)
        assertTrue(weights.getValue("23") > weights.getValue("2"))
    }

    @Test
    fun backupBundleRoundTripJson() {
        val bundle = BackupBundle(
            exportedAtMs = 123456L,
            sessions = listOf(
                BackupSession(1L, 100L, 200L, SessionMode.FULL, SessionStatus.COMPLETED, "2026-12-27", 7, 6)
            ),
            attempts = listOf(
                BackupAttempt(1L, 1L, 150L, "2026-12-27", ModuleIds.ADDITION, 0, "add:10+11+12+13+14", "10 + 11 + 12 + 13 + 14", "[\"10\",\"11\",\"12\",\"13\",\"14\"]", "60", "60", true, 4200L, false)
            ),
            moduleStates = ModuleRegistry.modules.map {
                BackupModuleState(it.id, 0, 0L, 100L)
            },
            levelHistory = listOf(
                BackupLevelHistory(1L, ModuleIds.ADDITION, 0, 1, "Promoted", 200L)
            ),
            settings = BackupSettings(
                alarmEnabled = true,
                alarmHour = 7,
                alarmMinute = 0,
                alarmDaysMask = 0b1111111,
                themeMode = "SYSTEM",
                placementCompleted = false,
                routineConfig = RoutineConfig()
            )
        )
        val encoded = BackupBundle.json.encodeToString(BackupBundle.serializer(), bundle)
        val decoded = BackupBundle.json.decodeFromString(BackupBundle.serializer(), encoded)
        assertEquals(bundle, decoded)
    }
}

