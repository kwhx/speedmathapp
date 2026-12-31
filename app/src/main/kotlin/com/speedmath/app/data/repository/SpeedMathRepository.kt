package com.speedmath.app.data.repository

import androidx.room.withTransaction
import com.speedmath.app.data.db.AppSettingsEntity
import com.speedmath.app.data.db.AttemptEntity
import com.speedmath.app.data.db.DailyModuleMetricEntity
import com.speedmath.app.data.db.LevelHistoryEntity
import com.speedmath.app.data.db.ModuleStateEntity
import com.speedmath.app.data.db.SessionEntity
import com.speedmath.app.data.db.SpeedMathDatabase
import com.speedmath.domain.adaptive.AdaptiveDecision
import com.speedmath.domain.adaptive.AdaptiveDifficultyEngine
import com.speedmath.domain.adaptive.AttemptSample
import com.speedmath.domain.config.RoutineConfig
import com.speedmath.domain.model.ModuleKind
import com.speedmath.domain.model.Question
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.model.SessionStatus
import com.speedmath.domain.modules.CubesRecallModule
import com.speedmath.domain.modules.MathModule
import com.speedmath.domain.modules.ModuleRegistry
import com.speedmath.domain.session.CompletedDay
import com.speedmath.domain.session.RecallWeightCalculator
import com.speedmath.domain.session.SessionPlan
import com.speedmath.domain.session.SessionPlanner
import com.speedmath.domain.session.StreakCalculator
import com.speedmath.domain.session.StreakSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class AppSettings(
    val alarmEnabled: Boolean = true,
    val alarmHour: Int = 8,
    val alarmMinute: Int = 0,
    val alarmDaysMask: Int = 0b1111111,
    val snoozedForDate: String? = null,
    val abandonReminderSessionId: Long? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val placementCompleted: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val routineConfig: RoutineConfig = RoutineConfig(),
    val autoBackupTreeUri: String? = null,
    val lastBackupStatus: String? = null,
    val customAlarmUri: String? = null,
    val customAlarmLabel: String? = null
)

class SpeedMathRepository(
    private val db: SpeedMathDatabase,
    private val backupManager: AutoBackupWriter
) {
    private val sessionDao = db.sessionDao()
    private val attemptDao = db.attemptDao()
    private val moduleStateDao = db.moduleStateDao()
    private val levelHistoryDao = db.levelHistoryDao()
    private val settingsDao = db.appSettingsDao()
    private val dailyModuleMetricDao = db.dailyModuleMetricDao()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val settingsMutex = Mutex()

    suspend fun ensureInitialized() {
        settingsMutex.withLock {
            ensureInitializedLocked()
        }
    }

    private suspend fun ensureInitializedLocked() {
        val now = System.currentTimeMillis()
        if (settingsDao.get() == null) {
            settingsDao.upsert(
                AppSettingsEntity(
                    id = 1,
                    routineConfigJson = json.encodeToString(RoutineConfig.serializer(), RoutineConfig())
                )
            )
        }
        val existingStates = moduleStateDao.getAll().associateBy { it.moduleId }
        val missing = ModuleRegistry.modules.mapNotNull { mod ->
            if (existingStates.containsKey(mod.id)) null
            else ModuleStateEntity(mod.id, currentLevel = 0, windowResetAtMs = 0L, lastUpdatedMs = now)
        }
        if (missing.isNotEmpty()) {
            moduleStateDao.upsertAll(missing)
        }
    }

    fun observeSettings(): Flow<AppSettings> = settingsDao.observe().map { entity ->
        entity?.toDomain() ?: AppSettings()
    }

    suspend fun getSettings(): AppSettings = settingsMutex.withLock {
        ensureInitializedLocked()
        settingsDao.get()?.toDomain() ?: AppSettings()
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        settingsMutex.withLock {
            ensureInitializedLocked()
            val current = settingsDao.get()?.toDomain() ?: AppSettings()
            val updated = transform(current)
            settingsDao.upsert(updated.toEntity())
        }
    }

    fun observeModuleStates(): Flow<Map<String, ModuleStateEntity>> =
        moduleStateDao.observeAll().map { list -> list.associateBy { it.moduleId } }

    suspend fun getLevelsByModule(): Map<String, Int> {
        ensureInitialized()
        return moduleStateDao.getAll().associate { it.moduleId to it.currentLevel }
    }

    fun observeStreakSummary(): Flow<StreakSummary> =
        sessionDao.observeCompletedDailySessions().map { sessions ->
            val today = LocalDate.now()
            val completed = sessions.mapNotNull { s ->
                runCatching { LocalDate.parse(s.localDate) }.getOrNull()?.let { d ->
                    CompletedDay(d, s.mode)
                }
            }
            StreakCalculator.calculate(completed, today)
        }

    fun observeCompletedSessions(): Flow<List<SessionEntity>> =
        sessionDao.observeCompletedDailySessions()

    fun observeActiveTodaySession(): Flow<SessionEntity?> =
        sessionDao.observeActiveDailySession(LocalDate.now().toString())

    suspend fun getActiveTodaySession(): SessionEntity? =
        sessionDao.getActiveDailySession(LocalDate.now().toString())

    fun observeAllValidAttempts(): Flow<List<AttemptEntity>> =
        attemptDao.observeAllValid()

    fun observeLevelHistory(): Flow<List<LevelHistoryEntity>> =
        levelHistoryDao.observeAll()

    fun observeDailyModuleMetrics(): Flow<List<DailyModuleMetricEntity>> =
        dailyModuleMetricDao.observeAll()

    suspend fun hasCompletedToday(date: LocalDate = LocalDate.now()): Boolean =
        sessionDao.countCompletedDailyForDate(date.toString()) > 0

    suspend fun buildSessionPlan(isMinimumDay: Boolean): SessionPlan {
        val settings = getSettings()
        val levels = getLevelsByModule()
        return SessionPlanner.buildPlan(
            config = settings.routineConfig,
            levelsByModule = levels,
            isMinimumDay = isMinimumDay
        )
    }

    suspend fun startOrResumeDailySession(isMinimumDay: Boolean): SessionEntity {
        ensureInitialized()
        val todayStr = LocalDate.now().toString()
        val existing = sessionDao.getActiveDailySession(todayStr)
        if (existing != null) {
            return existing
        }
        val mode = if (isMinimumDay) SessionMode.MINIMUM else SessionMode.FULL
        val entity = SessionEntity(
            startedAtMs = System.currentTimeMillis(),
            mode = mode,
            status = SessionStatus.IN_PROGRESS,
            localDate = todayStr,
            currentModuleIndex = 0,
            currentQuestionInModule = 0
        )
        val id = sessionDao.insert(entity)
        return entity.copy(id = id)
    }

    suspend fun getSession(sessionId: Long): SessionEntity? = sessionDao.getById(sessionId)

    suspend fun getValidAttemptsForSession(sessionId: Long): List<AttemptEntity> =
        attemptDao.getValidForSession(sessionId)

    suspend fun getRecentQuestionKeys(moduleId: String, days: Int = 7): Set<String> {
        val cutoff = System.currentTimeMillis() - days * 86_400_000L
        return attemptDao.getRecentQuestionKeys(moduleId, cutoff).toSet()
    }

    suspend fun getFactWeightsForModule(
        module: MathModule,
        level: Int,
        currentSessionFactCounts: Map<String, Int>
    ): Map<String, Double> {
        if (module.kind != ModuleKind.RECALL) return emptyMap()
        val allFacts = when (module) {
            is CubesRecallModule -> {
                val maxBase = when (module.clampLevel(level)) {
                    0 -> 10
                    1 -> 15
                    else -> 20
                }
                (1..maxBase).map { it.toString() }
            }
            else -> (1..30).map { it.toString() }
        }
        val pastAttempts = attemptDao.getValidForModule(module.id).mapNotNull { att ->
            val factKey = att.questionKey.substringAfter(':', "")
                .takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            RecallWeightCalculator.FactAttemptSummary(
                factKey = factKey,
                isCorrect = att.isCorrect,
                timeTakenMs = att.timeTakenMs,
                timestampMs = att.timestampMs
            )
        }
        val settings = getSettings()
        val targetSec = settings.routineConfig.targetSecondsFor(
            module.id,
            level,
            module.levelSpec(level).targetSeconds
        )
        return RecallWeightCalculator.computeWeights(
            allFacts = allFacts,
            history = pastAttempts,
            targetSeconds = targetSec,
            nowMs = System.currentTimeMillis(),
            currentSessionFactCounts = currentSessionFactCounts
        )
    }

    suspend fun recordAttemptAndAdvance(
        sessionId: Long,
        question: Question,
        userAnswer: String,
        isCorrect: Boolean,
        timeTakenMs: Long,
        nextModuleIndex: Int,
        nextQuestionInModule: Int
    ) {
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toString()
        val operandsJson = json.encodeToString(question.operands)
        db.withTransaction {
            attemptDao.insert(
                AttemptEntity(
                    sessionId = sessionId,
                    timestampMs = now,
                    localDate = today,
                    moduleId = question.moduleId,
                    level = question.level,
                    questionKey = question.questionKey,
                    questionDisplay = question.prompt,
                    operandsJson = operandsJson,
                    userAnswer = userAnswer,
                    correctAnswer = question.correctAnswerDisplay,
                    isCorrect = isCorrect,
                    timeTakenMs = timeTakenMs,
                    discarded = false
                )
            )
            val session = sessionDao.getById(sessionId) ?: return@withTransaction
            sessionDao.update(
                session.copy(
                    currentModuleIndex = nextModuleIndex,
                    currentQuestionInModule = nextQuestionInModule
                )
            )
            refreshDailyModuleMetric(today, question.moduleId, now)
        }
    }

    private suspend fun refreshDailyModuleMetric(localDate: String, moduleId: String, nowMs: Long) {
        val valid = attemptDao.getValidForDateAndModule(localDate, moduleId)
        if (valid.isEmpty()) return
        val totalMs = valid.sumOf { it.timeTakenMs }
        val avgMs = totalMs / valid.size
        val medianMs = AdaptiveDifficultyEngine.medianLong(valid.map { it.timeTakenMs })
        dailyModuleMetricDao.upsert(
            DailyModuleMetricEntity(
                localDate = localDate,
                moduleId = moduleId,
                attemptCount = valid.size,
                correctCount = valid.count { it.isCorrect },
                totalTimeMs = totalMs,
                avgTimeMs = avgMs,
                medianTimeMs = medianMs,
                updatedAtMs = nowMs
            )
        )
    }

    suspend fun recordDiscardedQuestion(
        sessionId: Long,
        question: Question,
        elapsedMs: Long
    ) {
        val operandsJson = json.encodeToString(question.operands)
        attemptDao.insert(
            AttemptEntity(
                sessionId = sessionId,
                timestampMs = System.currentTimeMillis(),
                localDate = LocalDate.now().toString(),
                moduleId = question.moduleId,
                level = question.level,
                questionKey = question.questionKey,
                questionDisplay = question.prompt,
                operandsJson = operandsJson,
                userAnswer = "",
                correctAnswer = question.correctAnswerDisplay,
                isCorrect = false,
                timeTakenMs = elapsedMs,
                discarded = true
            )
        )
    }

    suspend fun completeSessionAndEvaluateLevels(sessionId: Long): List<AdaptiveDecision> {
        val now = System.currentTimeMillis()
        val settings = getSettings()
        val decisions = mutableListOf<AdaptiveDecision>()

        db.withTransaction {
            val session = sessionDao.getById(sessionId)
            if (session != null && session.status != SessionStatus.COMPLETED) {
                sessionDao.update(
                    session.copy(
                        status = SessionStatus.COMPLETED,
                        endedAtMs = now
                    )
                )
            }
            if (settings.abandonReminderSessionId == sessionId) {
                settingsDao.upsert(settings.copy(abandonReminderSessionId = null).toEntity())
            }

            for (module in ModuleRegistry.modules) {
                val state = moduleStateDao.getById(module.id)
                    ?: ModuleStateEntity(module.id, 0, 0L, now)
                val targetOverride = settings.routineConfig.targetSecondsFor(
                    module.id,
                    state.currentLevel,
                    module.levelSpec(state.currentLevel).targetSeconds
                )
                val attempts = attemptDao.getValidForModule(module.id).mapNotNull { att ->
                    val date = runCatching { LocalDate.parse(att.localDate) }.getOrNull()
                        ?: return@mapNotNull null
                    AttemptSample(
                        timestampMs = att.timestampMs,
                        localDate = date,
                        level = att.level,
                        isCorrect = att.isCorrect,
                        timeTakenMs = att.timeTakenMs,
                        discarded = att.discarded
                    )
                }
                val decision = AdaptiveDifficultyEngine.evaluate(
                    module = module,
                    currentLevel = state.currentLevel,
                    windowResetAtMs = state.windowResetAtMs,
                    attempts = attempts,
                    targetSecondsOverride = targetOverride
                )
                decisions += decision
                val reasonText = decision.reason
                if (decision.changed && reasonText != null) {
                    moduleStateDao.upsert(
                        state.copy(
                            currentLevel = decision.newLevel,
                            windowResetAtMs = now + 1L,
                            lastUpdatedMs = now
                        )
                    )
                    levelHistoryDao.insert(
                        LevelHistoryEntity(
                            moduleId = module.id,
                            fromLevel = decision.previousLevel,
                            toLevel = decision.newLevel,
                            reason = reasonText,
                            timestampMs = now
                        )
                    )
                }
            }
        }

        // Trigger SAF auto-backup if configured (best-effort, never blocks session completion)
        runCatching { backupManager.writeAutoBackupIfConfigured() }
        return decisions
    }

    suspend fun applyPlacementResults(levelsByModule: Map<String, Int>) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            for (module in ModuleRegistry.modules) {
                val targetLevel = module.clampLevel(levelsByModule[module.id] ?: 0)
                val existing = moduleStateDao.getById(module.id)
                val prevLevel = existing?.currentLevel ?: 0
                moduleStateDao.upsert(
                    ModuleStateEntity(
                        moduleId = module.id,
                        currentLevel = targetLevel,
                        windowResetAtMs = now,
                        lastUpdatedMs = now
                    )
                )
                if (targetLevel != prevLevel) {
                    levelHistoryDao.insert(
                        LevelHistoryEntity(
                            moduleId = module.id,
                            fromLevel = prevLevel,
                            toLevel = targetLevel,
                            reason = "Initial placement: ${module.levelSpec(targetLevel).label}",
                            timestampMs = now
                        )
                    )
                }
            }
            val current = getSettings()
            settingsDao.upsert(current.copy(placementCompleted = true, onboardingCompleted = true).toEntity())
        }
    }

    suspend fun markPlacementSkipped() {
        updateSettings { it.copy(placementCompleted = true, onboardingCompleted = true) }
    }

    suspend fun markSnoozedToday(dateStr: String) {
        updateSettings { it.copy(snoozedForDate = dateStr) }
    }

    suspend fun setAbandonReminderSessionId(sessionId: Long?) {
        updateSettings { it.copy(abandonReminderSessionId = sessionId) }
    }

    suspend fun recordGridDrillSession(correctCount: Int, totalCount: Int, elapsedMs: Long) {
        val now = System.currentTimeMillis()
        val sessionId = sessionDao.insert(
            SessionEntity(
                startedAtMs = now - elapsedMs,
                endedAtMs = now,
                mode = SessionMode.GRID_DRILL,
                status = SessionStatus.COMPLETED,
                localDate = LocalDate.now().toString(),
                currentModuleIndex = totalCount,
                currentQuestionInModule = correctCount
            )
        )
        runCatching { backupManager.writeAutoBackupIfConfigured() }
        // sessionId recorded for optional history
        sessionId
    }

    private fun AppSettingsEntity.toDomain(): AppSettings {
        val config = runCatching {
            json.decodeFromString(RoutineConfig.serializer(), routineConfigJson)
        }.getOrElse { RoutineConfig() }
        val theme = runCatching { ThemeMode.valueOf(themeMode) }.getOrElse { ThemeMode.DARK }
        return AppSettings(
            alarmEnabled = alarmEnabled,
            alarmHour = alarmHour,
            alarmMinute = alarmMinute,
            alarmDaysMask = alarmDaysMask,
            snoozedForDate = snoozedForDate,
            abandonReminderSessionId = abandonReminderSessionId,
            themeMode = theme,
            placementCompleted = placementCompleted,
            onboardingCompleted = onboardingCompleted,
            routineConfig = config,
            autoBackupTreeUri = autoBackupTreeUri,
            lastBackupStatus = lastBackupStatus,
            customAlarmUri = customAlarmUri,
            customAlarmLabel = customAlarmLabel
        )
    }

    private fun AppSettings.toEntity(): AppSettingsEntity = AppSettingsEntity(
        id = 1,
        alarmEnabled = alarmEnabled,
        alarmHour = alarmHour,
        alarmMinute = alarmMinute,
        alarmDaysMask = alarmDaysMask,
        snoozedForDate = snoozedForDate,
        abandonReminderSessionId = abandonReminderSessionId,
        themeMode = themeMode.name,
        placementCompleted = placementCompleted,
        onboardingCompleted = onboardingCompleted,
        routineConfigJson = json.encodeToString(RoutineConfig.serializer(), routineConfig),
        autoBackupTreeUri = autoBackupTreeUri,
        lastBackupStatus = lastBackupStatus,
        customAlarmUri = customAlarmUri,
        customAlarmLabel = customAlarmLabel
    )
}

