package com.speedmath.domain.session

import com.speedmath.domain.model.SessionMode
import java.time.LocalDate

data class CompletedDay(
    val date: LocalDate,
    val mode: SessionMode
)

data class StreakSummary(
    val currentStreak: Int,
    val longestStreak: Int,
    val todayCompleted: Boolean,
    val todayMode: SessionMode?,
    val totalFullDays: Int,
    val totalMinimumDays: Int
)

object StreakCalculator {
    fun calculate(
        completedDays: List<CompletedDay>,
        today: LocalDate
    ): StreakSummary {
        // Deduplicate by date; FULL takes precedence over MINIMUM if both exist on the same date.
        val byDate = mutableMapOf<LocalDate, SessionMode>()
        for (entry in completedDays) {
            if (entry.mode != SessionMode.FULL && entry.mode != SessionMode.MINIMUM) continue
            val existing = byDate[entry.date]
            if (existing == null || entry.mode == SessionMode.FULL) {
                byDate[entry.date] = entry.mode
            }
        }

        val todayMode = byDate[today]
        val todayCompleted = todayMode != null

        var currentStreak = 0
        var cursor = if (todayCompleted) today else today.minusDays(1)
        while (byDate.containsKey(cursor)) {
            currentStreak++
            cursor = cursor.minusDays(1)
        }

        val sortedDates = byDate.keys.sorted()
        var longestStreak = 0
        var run = 0
        var prevDate: LocalDate? = null
        for (d in sortedDates) {
            run = if (prevDate != null && d == prevDate.plusDays(1)) run + 1 else 1
            if (run > longestStreak) longestStreak = run
            prevDate = d
        }

        val fullDays = byDate.values.count { it == SessionMode.FULL }
        val minDays = byDate.values.count { it == SessionMode.MINIMUM }

        return StreakSummary(
            currentStreak = currentStreak,
            longestStreak = longestStreak,
            todayCompleted = todayCompleted,
            todayMode = todayMode,
            totalFullDays = fullDays,
            totalMinimumDays = minDays
        )
    }
}

