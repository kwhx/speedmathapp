package com.speedmath.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.model.SessionStatus

@Entity(
    tableName = "sessions",
    indices = [Index("localDate"), Index("status")]
)
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val mode: SessionMode,
    val status: SessionStatus,
    val localDate: String,
    val currentModuleIndex: Int = 0,
    val currentQuestionInModule: Int = 0
)

@Entity(
    tableName = "attempts",
    foreignKeys = [
        ForeignKey(
            entity = SessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("sessionId"),
        Index("moduleId"),
        Index("localDate"),
        Index("timestampMs")
    ]
)
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val timestampMs: Long,
    val localDate: String,
    val moduleId: String,
    val level: Int,
    val questionKey: String,
    val questionDisplay: String,
    val operandsJson: String,
    val userAnswer: String,
    val correctAnswer: String,
    val isCorrect: Boolean,
    val timeTakenMs: Long,
    val discarded: Boolean = false
)

@Entity(tableName = "module_states")
data class ModuleStateEntity(
    @PrimaryKey val moduleId: String,
    val currentLevel: Int,
    val windowResetAtMs: Long,
    val lastUpdatedMs: Long
)

@Entity(
    tableName = "level_history",
    indices = [Index("moduleId"), Index("timestampMs")]
)
data class LevelHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val moduleId: String,
    val fromLevel: Int,
    val toLevel: Int,
    val reason: String,
    val timestampMs: Long
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val alarmEnabled: Boolean = true,
    val alarmHour: Int = 8,
    val alarmMinute: Int = 0,
    val alarmDaysMask: Int = 0b1111111,
    val snoozedForDate: String? = null,
    val abandonReminderSessionId: Long? = null,
    val themeMode: String = "DARK",
    val placementCompleted: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val routineConfigJson: String,
    val autoBackupTreeUri: String? = null,
    val lastBackupStatus: String? = null,
    val customAlarmUri: String? = null,
    val customAlarmLabel: String? = null
)

@Entity(
    tableName = "daily_module_metrics",
    primaryKeys = ["localDate", "moduleId"],
    indices = [Index("moduleId"), Index("localDate")]
)
data class DailyModuleMetricEntity(
    val localDate: String,
    val moduleId: String,
    val attemptCount: Int,
    val correctCount: Int,
    val totalTimeMs: Long,
    val avgTimeMs: Long,
    val medianTimeMs: Long,
    val updatedAtMs: Long
)

