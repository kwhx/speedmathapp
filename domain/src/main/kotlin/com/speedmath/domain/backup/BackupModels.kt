package com.speedmath.domain.backup

import com.speedmath.domain.config.RoutineConfig
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.model.SessionStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupSession(
    val id: Long,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val mode: SessionMode,
    val status: SessionStatus,
    val localDate: String,
    val currentModuleIndex: Int,
    val currentQuestionInModule: Int
)

@Serializable
data class BackupAttempt(
    val id: Long,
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
    val discarded: Boolean
)

@Serializable
data class BackupModuleState(
    val moduleId: String,
    val currentLevel: Int,
    val windowResetAtMs: Long,
    val lastUpdatedMs: Long
)

@Serializable
data class BackupLevelHistory(
    val id: Long,
    val moduleId: String,
    val fromLevel: Int,
    val toLevel: Int,
    val reason: String,
    val timestampMs: Long
)

@Serializable
data class BackupSettings(
    val alarmEnabled: Boolean,
    val alarmHour: Int,
    val alarmMinute: Int,
    val alarmDaysMask: Int,
    val themeMode: String,
    val placementCompleted: Boolean,
    val routineConfig: RoutineConfig
)

@Serializable
data class BackupDailyModuleMetric(
    val localDate: String,
    val moduleId: String,
    val attemptCount: Int,
    val correctCount: Int,
    val totalTimeMs: Long,
    val avgTimeMs: Long,
    val medianTimeMs: Long,
    val updatedAtMs: Long
)

@Serializable
data class BackupBundle(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMs: Long,
    val sessions: List<BackupSession>,
    val attempts: List<BackupAttempt>,
    val moduleStates: List<BackupModuleState>,
    val levelHistory: List<BackupLevelHistory>,
    val settings: BackupSettings,
    val dailyModuleMetrics: List<BackupDailyModuleMetric> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1

        val json = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}

