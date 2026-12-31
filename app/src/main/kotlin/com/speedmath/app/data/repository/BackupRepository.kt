package com.speedmath.app.data.repository

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import com.speedmath.app.data.db.AppSettingsEntity
import com.speedmath.app.data.db.AttemptEntity
import com.speedmath.app.data.db.DailyModuleMetricEntity
import com.speedmath.app.data.db.LevelHistoryEntity
import com.speedmath.app.data.db.ModuleStateEntity
import com.speedmath.app.data.db.SessionEntity
import com.speedmath.app.data.db.SpeedMathDatabase
import com.speedmath.domain.adaptive.AdaptiveDifficultyEngine
import com.speedmath.domain.backup.BackupAttempt
import com.speedmath.domain.backup.BackupBundle
import com.speedmath.domain.backup.BackupDailyModuleMetric
import com.speedmath.domain.backup.BackupLevelHistory
import com.speedmath.domain.backup.BackupModuleState
import com.speedmath.domain.backup.BackupSession
import com.speedmath.domain.backup.BackupSettings
import com.speedmath.domain.config.RoutineConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

interface AutoBackupWriter {
    suspend fun writeAutoBackupIfConfigured(): Result<String?>
}

class BackupRepository(
    private val context: Context,
    private val db: SpeedMathDatabase
) : AutoBackupWriter {

    suspend fun exportBundle(): BackupBundle = withContext(Dispatchers.IO) {
        val sessions = db.sessionDao().getAll().map {
            BackupSession(
                id = it.id,
                startedAtMs = it.startedAtMs,
                endedAtMs = it.endedAtMs,
                mode = it.mode,
                status = it.status,
                localDate = it.localDate,
                currentModuleIndex = it.currentModuleIndex,
                currentQuestionInModule = it.currentQuestionInModule
            )
        }
        val attempts = db.attemptDao().getAll().map {
            BackupAttempt(
                id = it.id,
                sessionId = it.sessionId,
                timestampMs = it.timestampMs,
                localDate = it.localDate,
                moduleId = it.moduleId,
                level = it.level,
                questionKey = it.questionKey,
                questionDisplay = it.questionDisplay,
                operandsJson = it.operandsJson,
                userAnswer = it.userAnswer,
                correctAnswer = it.correctAnswer,
                isCorrect = it.isCorrect,
                timeTakenMs = it.timeTakenMs,
                discarded = it.discarded
            )
        }
        val states = db.moduleStateDao().getAll().map {
            BackupModuleState(
                moduleId = it.moduleId,
                currentLevel = it.currentLevel,
                windowResetAtMs = it.windowResetAtMs,
                lastUpdatedMs = it.lastUpdatedMs
            )
        }
        val history = db.levelHistoryDao().getAll().map {
            BackupLevelHistory(
                id = it.id,
                moduleId = it.moduleId,
                fromLevel = it.fromLevel,
                toLevel = it.toLevel,
                reason = it.reason,
                timestampMs = it.timestampMs
            )
        }
        val dailyMetrics = db.dailyModuleMetricDao().getAll().map {
            BackupDailyModuleMetric(
                localDate = it.localDate,
                moduleId = it.moduleId,
                attemptCount = it.attemptCount,
                correctCount = it.correctCount,
                totalTimeMs = it.totalTimeMs,
                avgTimeMs = it.avgTimeMs,
                medianTimeMs = it.medianTimeMs,
                updatedAtMs = it.updatedAtMs
            )
        }
        val settingsEntity = db.appSettingsDao().get()
        val config = settingsEntity?.let {
            runCatching {
                BackupBundle.json.decodeFromString(RoutineConfig.serializer(), it.routineConfigJson)
            }.getOrNull()
        } ?: RoutineConfig()
        val backupSettings = BackupSettings(
            alarmEnabled = settingsEntity?.alarmEnabled ?: true,
            alarmHour = settingsEntity?.alarmHour ?: 8,
            alarmMinute = settingsEntity?.alarmMinute ?: 0,
            alarmDaysMask = settingsEntity?.alarmDaysMask ?: 0b1111111,
            themeMode = settingsEntity?.themeMode ?: "DARK",
            placementCompleted = settingsEntity?.placementCompleted ?: false,
            routineConfig = config
        )

        BackupBundle(
            schemaVersion = BackupBundle.CURRENT_SCHEMA_VERSION,
            exportedAtMs = System.currentTimeMillis(),
            sessions = sessions,
            attempts = attempts,
            moduleStates = states,
            levelHistory = history,
            settings = backupSettings,
            dailyModuleMetrics = dailyMetrics
        )
    }

    suspend fun exportToJson(): String {
        val bundle = exportBundle()
        return BackupBundle.json.encodeToString(BackupBundle.serializer(), bundle)
    }

    suspend fun restoreFromJson(rawJson: String): Result<BackupBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val bundle = BackupBundle.json.decodeFromString(BackupBundle.serializer(), rawJson)
            require(bundle.schemaVersion in 1..BackupBundle.CURRENT_SCHEMA_VERSION) {
                "Unsupported backup schema version ${bundle.schemaVersion}"
            }
            val currentSettings = db.appSettingsDao().get()
            db.withTransaction {
                db.dailyModuleMetricDao().deleteAll()
                db.attemptDao().deleteAll()
                db.sessionDao().deleteAll()
                db.moduleStateDao().deleteAll()
                db.levelHistoryDao().deleteAll()

                db.sessionDao().insertAll(
                    bundle.sessions.map {
                        SessionEntity(
                            id = it.id,
                            startedAtMs = it.startedAtMs,
                            endedAtMs = it.endedAtMs,
                            mode = it.mode,
                            status = it.status,
                            localDate = it.localDate,
                            currentModuleIndex = it.currentModuleIndex,
                            currentQuestionInModule = it.currentQuestionInModule
                        )
                    }
                )
                db.attemptDao().insertAll(
                    bundle.attempts.map {
                        AttemptEntity(
                            id = it.id,
                            sessionId = it.sessionId,
                            timestampMs = it.timestampMs,
                            localDate = it.localDate,
                            moduleId = it.moduleId,
                            level = it.level,
                            questionKey = it.questionKey,
                            questionDisplay = it.questionDisplay,
                            operandsJson = it.operandsJson,
                            userAnswer = it.userAnswer,
                            correctAnswer = it.correctAnswer,
                            isCorrect = it.isCorrect,
                            timeTakenMs = it.timeTakenMs,
                            discarded = it.discarded
                        )
                    }
                )
                db.moduleStateDao().upsertAll(
                    bundle.moduleStates.map {
                        ModuleStateEntity(
                            moduleId = it.moduleId,
                            currentLevel = it.currentLevel,
                            windowResetAtMs = it.windowResetAtMs,
                            lastUpdatedMs = it.lastUpdatedMs
                        )
                    }
                )
                db.levelHistoryDao().insertAll(
                    bundle.levelHistory.map {
                        LevelHistoryEntity(
                            id = it.id,
                            moduleId = it.moduleId,
                            fromLevel = it.fromLevel,
                            toLevel = it.toLevel,
                            reason = it.reason,
                            timestampMs = it.timestampMs
                        )
                    }
                )
                val restoredMetrics = if (bundle.dailyModuleMetrics.isNotEmpty()) {
                    bundle.dailyModuleMetrics.map {
                        DailyModuleMetricEntity(
                            localDate = it.localDate,
                            moduleId = it.moduleId,
                            attemptCount = it.attemptCount,
                            correctCount = it.correctCount,
                            totalTimeMs = it.totalTimeMs,
                            avgTimeMs = it.avgTimeMs,
                            medianTimeMs = it.medianTimeMs,
                            updatedAtMs = it.updatedAtMs
                        )
                    }
                } else {
                    bundle.attempts
                        .filter { !it.discarded }
                        .groupBy { it.localDate to it.moduleId }
                        .map { (key, list) ->
                            val totalMs = list.sumOf { it.timeTakenMs }
                            DailyModuleMetricEntity(
                                localDate = key.first,
                                moduleId = key.second,
                                attemptCount = list.size,
                                correctCount = list.count { it.isCorrect },
                                totalTimeMs = totalMs,
                                avgTimeMs = totalMs / list.size,
                                medianTimeMs = AdaptiveDifficultyEngine.medianLong(list.map { it.timeTakenMs }),
                                updatedAtMs = list.maxOf { it.timestampMs }
                            )
                        }
                }
                if (restoredMetrics.isNotEmpty()) {
                    db.dailyModuleMetricDao().upsertAll(restoredMetrics)
                }

                db.appSettingsDao().upsert(
                    AppSettingsEntity(
                        id = 1,
                        alarmEnabled = bundle.settings.alarmEnabled,
                        alarmHour = bundle.settings.alarmHour,
                        alarmMinute = bundle.settings.alarmMinute,
                        alarmDaysMask = bundle.settings.alarmDaysMask,
                        themeMode = bundle.settings.themeMode,
                        placementCompleted = bundle.settings.placementCompleted,
                        onboardingCompleted = true,
                        routineConfigJson = BackupBundle.json.encodeToString(
                            RoutineConfig.serializer(),
                            bundle.settings.routineConfig
                        ),
                        autoBackupTreeUri = currentSettings?.autoBackupTreeUri,
                        lastBackupStatus = "Restored from backup",
                        customAlarmUri = currentSettings?.customAlarmUri,
                        customAlarmLabel = currentSettings?.customAlarmLabel
                    )
                )
            }
            bundle
        }
    }

    suspend fun exportToUri(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = exportToJson()
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Could not open destination file")
            Unit
        }
    }

    suspend fun importFromUri(uri: Uri): Result<BackupBundle> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = context.contentResolver.openInputStream(uri)?.use { input ->
                input.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Could not read selected backup file")
            restoreFromJson(payload).getOrThrow()
        }
    }

    override suspend fun writeAutoBackupIfConfigured(): Result<String?> = withContext(Dispatchers.IO) {
        val settings = db.appSettingsDao().get() ?: return@withContext Result.success(null)
        val treeStr = settings.autoBackupTreeUri ?: return@withContext Result.success(null)
        runCatching {
            val treeUri = Uri.parse(treeStr)
            val parentDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, parentDocId)
            val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss")
                .withZone(ZoneId.systemDefault())
                .format(Instant.now())
            val fileName = "speedmath-backup-$stamp.json"
            val docUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentUri,
                "application/json",
                fileName
            ) ?: error("Could not create backup file in chosen folder")

            val payload = exportToJson()
            context.contentResolver.openOutputStream(docUri, "wt")?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Could not write auto-backup file")

            val statusMsg = "Auto-backed up $fileName"
            val latest = db.appSettingsDao().get() ?: settings
            db.appSettingsDao().upsert(latest.copy(lastBackupStatus = statusMsg))
            statusMsg
        }.onFailure { err ->
            runCatching {
                val latest = db.appSettingsDao().get() ?: settings
                db.appSettingsDao().upsert(
                    latest.copy(lastBackupStatus = "Auto-backup failed: ${err.message ?: "check folder access"}")
                )
            }
        }
    }
}

