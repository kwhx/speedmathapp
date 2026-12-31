package com.speedmath.app.ui.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.speedmath.app.alarm.AlarmScheduler
import com.speedmath.app.data.db.AttemptEntity
import com.speedmath.app.data.repository.SpeedMathRepository
import com.speedmath.domain.adaptive.AdaptiveDecision
import com.speedmath.domain.adaptive.AdaptiveDifficultyEngine
import com.speedmath.domain.model.GradeResult
import com.speedmath.domain.model.ModuleKind
import com.speedmath.domain.model.Question
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.model.WorkedSolution
import com.speedmath.domain.modules.ModuleRegistry
import com.speedmath.domain.session.ModulePlanItem
import com.speedmath.domain.session.SessionPlan
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class SessionStage {
    LOADING,
    MODULE_INTRO,
    QUESTION,
    REVEAL,
    WORKED_SOLUTION,
    SUMMARY
}

data class ModuleSummaryRow(
    val moduleName: String,
    val levelLabel: String,
    val correct: Int,
    val total: Int,
    val avgSeconds: Double,
    val medianSeconds: Double
)

data class SessionUiState(
    val stage: SessionStage = SessionStage.LOADING,
    val sessionId: Long = 0L,
    val isMinimumDay: Boolean = false,
    val moduleIndex: Int = 0,
    val questionIndexInModule: Int = 0,
    val totalModules: Int = 0,
    val currentModuleItem: ModulePlanItem? = null,
    val currentQuestion: Question? = null,
    val typedAnswer: String = "",
    val elapsedMs: Long = 0L,
    val lastGrade: GradeResult? = null,
    val workedSolution: WorkedSolution? = null,
    val discardedNotice: Boolean = false,
    val summaryRows: List<ModuleSummaryRow> = emptyList(),
    val totalCorrect: Int = 0,
    val totalQuestions: Int = 0,
    val overallAvgSeconds: Double = 0.0,
    val overallMedianSeconds: Double = 0.0,
    val levelDecisions: List<AdaptiveDecision> = emptyList(),
    val backupStatus: String? = null
)

class SessionViewModel(
    private val repository: SpeedMathRepository,
    private val alarmScheduler: AlarmScheduler,
    private val isMinimumDay: Boolean,
    private val revealDelayMs: Long = 2000L
) : ViewModel() {

    private val _state = MutableStateFlow(SessionUiState(isMinimumDay = isMinimumDay))
    val state: StateFlow<SessionUiState> = _state.asStateFlow()

    private val stateMutex = Mutex()
    private var plan: SessionPlan? = null
    private var sessionId: Long = 0L
    private var moduleIndex: Int = 0
    private var questionIndexInModule: Int = 0
    private var questionStartMonoMs: Long = 0L
    private var timerJob: Job? = null
    private var revealJob: Job? = null
    private var revealToken: Long = 0L
    private var pendingAdvanceFromReveal: Boolean = false
    private var pendingPersistJob: Job? = null
    private var isInForeground: Boolean = true
    private var isSubmitting: Boolean = false
    private val sessionFactCounts = mutableMapOf<String, MutableMap<String, Int>>()

    init {
        viewModelScope.launch {
            stateMutex.withLock {
                val session = repository.startOrResumeDailySession(isMinimumDay)
                sessionId = session.id
                val effectiveMin = session.mode == SessionMode.MINIMUM
                val builtPlan = repository.buildSessionPlan(effectiveMin)
                plan = builtPlan

                val (normMod, normQ) = normalizeCursor(
                    activePlan = builtPlan,
                    rawModuleIndex = session.currentModuleIndex,
                    rawQuestionIndex = session.currentQuestionInModule
                )
                moduleIndex = normMod
                questionIndexInModule = normQ

                // Reconstruct in-session recall counts if resuming mid-session
                repository.getValidAttemptsForSession(sessionId).forEach { att ->
                    val fact = att.questionKey.substringAfter(':', "")
                    if (fact.isNotEmpty()) {
                        val map = sessionFactCounts.getOrPut(att.moduleId) { mutableMapOf() }
                        map[fact] = (map[fact] ?: 0) + 1
                    }
                }

                // Track 20-minute abandon reminder for this active session
                runCatching {
                    repository.setAbandonReminderSessionId(sessionId)
                    alarmScheduler.scheduleAbandonReminder20Minutes(sessionId)
                }

                if (moduleIndex >= builtPlan.items.size) {
                    finishSessionLocked()
                } else {
                    val item = builtPlan.items[moduleIndex]
                    _state.update {
                        it.copy(
                            stage = SessionStage.MODULE_INTRO,
                            sessionId = sessionId,
                            isMinimumDay = effectiveMin,
                            moduleIndex = moduleIndex,
                            questionIndexInModule = questionIndexInModule,
                            totalModules = builtPlan.items.size,
                            currentModuleItem = item
                        )
                    }
                }
            }
        }
    }

    fun startCurrentModuleOrQuestion() {
        viewModelScope.launch {
            stateMutex.withLock {
                if (_state.value.stage != SessionStage.MODULE_INTRO) return@withLock
                val activePlan = plan ?: return@withLock
                val (normMod, normQ) = normalizeCursor(activePlan, moduleIndex, questionIndexInModule)
                moduleIndex = normMod
                questionIndexInModule = normQ
                if (moduleIndex >= activePlan.items.size) {
                    finishSessionLocked()
                } else {
                    presentNextQuestionLocked(discardedNotice = false)
                }
            }
        }
    }

    fun onDigit(digit: String) {
        if (_state.value.stage != SessionStage.QUESTION || isSubmitting) return
        _state.update { st ->
            if (st.stage != SessionStage.QUESTION || st.currentQuestion == null) st
            else if (st.typedAnswer.length >= 14) st
            else st.copy(typedAnswer = st.typedAnswer + digit)
        }
    }

    fun onDecimal() {
        val st = _state.value
        if (st.stage != SessionStage.QUESTION || st.currentQuestion == null || isSubmitting) return
        if (st.typedAnswer.contains('.')) return
        val prefix = if (st.typedAnswer.isEmpty()) "0." else "."
        _state.update { cur ->
            if (cur.stage != SessionStage.QUESTION || cur.currentQuestion == null || cur.typedAnswer.contains('.')) cur
            else cur.copy(typedAnswer = cur.typedAnswer + prefix)
        }
    }

    fun onBackspace() {
        if (_state.value.stage != SessionStage.QUESTION || isSubmitting) return
        _state.update { st ->
            if (st.stage != SessionStage.QUESTION || st.currentQuestion == null || st.typedAnswer.isEmpty()) st
            else st.copy(typedAnswer = st.typedAnswer.dropLast(1))
        }
    }

    fun submitAnswer(gaveUp: Boolean = false) {
        if (isSubmitting) return
        val snap = _state.value
        if (snap.stage != SessionStage.QUESTION) return
        val q = snap.currentQuestion ?: return
        val item = snap.currentModuleItem ?: return
        val activePlan = plan ?: return
        isSubmitting = true
        timerJob?.cancel()

        val timeTakenMs = (System.currentTimeMillis() - questionStartMonoMs).coerceAtLeast(100L)
        val raw = if (gaveUp) "" else snap.typedAnswer
        val grade = item.module.grade(q, raw)

        q.factKey?.let { fk ->
            if (item.module.kind == ModuleKind.RECALL) {
                val map = sessionFactCounts.getOrPut(item.module.id) { mutableMapOf() }
                map[fk] = (map[fk] ?: 0) + 1
            }
        }

        val (nextMod, nextQ) = normalizeCursor(activePlan, moduleIndex, questionIndexInModule + 1)

        val previousPersist = pendingPersistJob
        pendingPersistJob = viewModelScope.launch {
            runCatching { previousPersist?.join() }
            runCatching {
                repository.recordAttemptAndAdvance(
                    sessionId = sessionId,
                    question = q,
                    userAnswer = if (gaveUp) "I don't know" else grade.userInputNormalized,
                    isCorrect = grade.isCorrect,
                    timeTakenMs = timeTakenMs,
                    nextModuleIndex = nextMod,
                    nextQuestionInModule = nextQ
                )
            }
        }

        val solution = if (!grade.isCorrect) item.module.explain(q) else null
        pendingAdvanceFromReveal = false
        _state.update {
            it.copy(
                stage = SessionStage.REVEAL,
                lastGrade = grade,
                workedSolution = solution,
                elapsedMs = timeTakenMs
            )
        }
        isSubmitting = false

        scheduleRevealAdvance()
    }

    fun openWorkedSolution() {
        val st = _state.value
        if (st.stage != SessionStage.REVEAL || st.workedSolution == null) return
        invalidateRevealJob()
        pendingAdvanceFromReveal = false
        _state.update { cur ->
            if (cur.stage == SessionStage.REVEAL && cur.workedSolution != null) {
                cur.copy(stage = SessionStage.WORKED_SOLUTION)
            } else {
                cur
            }
        }
    }

    fun continueFromWorkedSolution() {
        viewModelScope.launch {
            stateMutex.withLock {
                if (_state.value.stage != SessionStage.WORKED_SOLUTION) return@withLock
                pendingAdvanceFromReveal = false
                advanceAfterRevealLocked()
            }
        }
    }

    fun onAppBackgroundedMidQuestion() {
        isInForeground = false
        timerJob?.cancel()
        val st = _state.value
        when (st.stage) {
            SessionStage.QUESTION -> {
                val q = st.currentQuestion ?: return
                val elapsed = (System.currentTimeMillis() - questionStartMonoMs).coerceAtLeast(0L)
                val previousPersist = pendingPersistJob
                pendingPersistJob = viewModelScope.launch {
                    runCatching { previousPersist?.join() }
                    runCatching { repository.recordDiscardedQuestion(sessionId, q, elapsed) }
                }
                _state.update { cur ->
                    if (cur.stage == SessionStage.QUESTION) {
                        cur.copy(
                            currentQuestion = null,
                            typedAnswer = "",
                            discardedNotice = true
                        )
                    } else {
                        cur
                    }
                }
            }
            SessionStage.REVEAL -> {
                // Pause reveal timer while backgrounded so next question timer never starts off-screen
                invalidateRevealJob()
                pendingAdvanceFromReveal = true
            }
            else -> Unit
        }
    }

    fun onAppForegrounded() {
        isInForeground = true
        viewModelScope.launch {
            stateMutex.withLock {
                val st = _state.value
                when {
                    st.stage == SessionStage.QUESTION && st.currentQuestion == null -> {
                        presentNextQuestionLocked(discardedNotice = st.discardedNotice)
                    }
                    st.stage == SessionStage.REVEAL &&
                        (pendingAdvanceFromReveal || revealJob?.isActive != true) -> {
                        pendingAdvanceFromReveal = false
                        advanceAfterRevealLocked()
                    }
                }
            }
        }
    }

    private fun scheduleRevealAdvance() {
        revealToken += 1L
        val token = revealToken
        revealJob?.cancel()
        revealJob = viewModelScope.launch {
            delay(revealDelayMs)
            stateMutex.withLock {
                if (token != revealToken || _state.value.stage != SessionStage.REVEAL) {
                    return@withLock
                }
                if (!isInForeground) {
                    pendingAdvanceFromReveal = true
                    return@withLock
                }
                advanceAfterRevealLocked()
            }
        }
    }

    private fun invalidateRevealJob() {
        revealToken += 1L
        revealJob?.cancel()
        revealJob = null
    }

    private suspend fun advanceAfterRevealLocked() {
        val activePlan = plan ?: return
        val prevModuleIndex = moduleIndex
        val (nextMod, nextQ) = normalizeCursor(activePlan, moduleIndex, questionIndexInModule + 1)
        moduleIndex = nextMod
        questionIndexInModule = nextQ

        if (moduleIndex >= activePlan.items.size) {
            finishSessionLocked()
        } else if (moduleIndex != prevModuleIndex) {
            val nextItem = activePlan.items[moduleIndex]
            _state.update {
                it.copy(
                    stage = SessionStage.MODULE_INTRO,
                    moduleIndex = moduleIndex,
                    questionIndexInModule = 0,
                    currentModuleItem = nextItem,
                    currentQuestion = null,
                    typedAnswer = "",
                    lastGrade = null,
                    workedSolution = null,
                    discardedNotice = false
                )
            }
        } else {
            presentNextQuestionLocked(discardedNotice = false)
        }
    }

    private suspend fun presentNextQuestionLocked(discardedNotice: Boolean) {
        val activePlan = plan ?: return
        val (normMod, normQ) = normalizeCursor(activePlan, moduleIndex, questionIndexInModule)
        moduleIndex = normMod
        questionIndexInModule = normQ
        if (moduleIndex >= activePlan.items.size) {
            finishSessionLocked()
            return
        }

        val item = activePlan.items[moduleIndex]
        runCatching { pendingPersistJob?.join() }

        val recentKeys = if (item.module.kind == ModuleKind.CALCULATION) {
            runCatching { repository.getRecentQuestionKeys(item.module.id, days = 7) }.getOrDefault(emptySet())
        } else {
            emptySet()
        }
        val weights = if (item.module.kind == ModuleKind.RECALL) {
            runCatching {
                repository.getFactWeightsForModule(
                    module = item.module,
                    level = item.level,
                    currentSessionFactCounts = sessionFactCounts[item.module.id].orEmpty()
                )
            }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        val question = item.module.generate(
            level = item.level,
            recentQuestionKeys = recentKeys,
            factWeights = weights
        )

        if (!isInForeground) {
            _state.update {
                it.copy(
                    stage = SessionStage.QUESTION,
                    moduleIndex = moduleIndex,
                    questionIndexInModule = questionIndexInModule,
                    currentModuleItem = item,
                    currentQuestion = null,
                    typedAnswer = "",
                    elapsedMs = 0L,
                    lastGrade = null,
                    workedSolution = null,
                    discardedNotice = discardedNotice
                )
            }
            return
        }

        questionStartMonoMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                stage = SessionStage.QUESTION,
                moduleIndex = moduleIndex,
                questionIndexInModule = questionIndexInModule,
                currentModuleItem = item,
                currentQuestion = question,
                typedAnswer = "",
                elapsedMs = 0L,
                lastGrade = null,
                workedSolution = null,
                discardedNotice = discardedNotice
            )
        }
        startTimer()
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(100L)
                _state.update { cur ->
                    if (cur.stage == SessionStage.QUESTION && cur.currentQuestion != null) {
                        cur.copy(elapsedMs = System.currentTimeMillis() - questionStartMonoMs)
                    } else {
                        cur
                    }
                }
            }
        }
    }

    private suspend fun finishSessionLocked() {
        timerJob?.cancel()
        timerJob = null
        // Bump token without self-cancelling if finishSessionLocked is running inside revealJob
        revealToken += 1L
        pendingAdvanceFromReveal = false
        runCatching { pendingPersistJob?.join() }
        runCatching { alarmScheduler.cancelAbandonReminder() }

        val decisions = runCatching {
            repository.completeSessionAndEvaluateLevels(sessionId)
        }.getOrDefault(emptyList())

        runCatching { alarmScheduler.rescheduleDailyAlarm() }

        val attempts = runCatching { repository.getValidAttemptsForSession(sessionId) }.getOrDefault(emptyList())
        val backupStatus = runCatching { repository.getSettings().lastBackupStatus }.getOrNull()

        val rows = buildSummaryRows(attempts)
        val allTimes = attempts.map { it.timeTakenMs }
        val avgSec = if (allTimes.isEmpty()) 0.0 else (allTimes.sum().toDouble() / allTimes.size) / 1000.0
        val medianSec = if (allTimes.isEmpty()) 0.0 else AdaptiveDifficultyEngine.medianLong(allTimes) / 1000.0

        _state.update {
            it.copy(
                stage = SessionStage.SUMMARY,
                summaryRows = rows,
                totalCorrect = attempts.count { a -> a.isCorrect },
                totalQuestions = attempts.size,
                overallAvgSeconds = avgSec,
                overallMedianSeconds = medianSec,
                levelDecisions = decisions.filter { d -> d.changed },
                backupStatus = backupStatus
            )
        }
    }

    private fun normalizeCursor(
        activePlan: SessionPlan,
        rawModuleIndex: Int,
        rawQuestionIndex: Int
    ): Pair<Int, Int> {
        var mod = rawModuleIndex.coerceAtLeast(0)
        var q = rawQuestionIndex.coerceAtLeast(0)
        while (mod < activePlan.items.size) {
            val count = activePlan.items[mod].questionCount
            if (count <= 0 || q >= count) {
                mod += 1
                q = 0
            } else {
                return mod to q
            }
        }
        return activePlan.items.size to 0
    }

    private fun buildSummaryRows(attempts: List<AttemptEntity>): List<ModuleSummaryRow> {
        val grouped = attempts.groupBy { it.moduleId }
        return ModuleRegistry.modules.mapNotNull { mod ->
            val list = grouped[mod.id] ?: return@mapNotNull null
            val lvl = list.first().level
            val times = list.map { it.timeTakenMs }
            val avgSec = (times.sum().toDouble() / times.size) / 1000.0
            val medianSec = AdaptiveDifficultyEngine.medianLong(times) / 1000.0
            ModuleSummaryRow(
                moduleName = mod.displayName,
                levelLabel = mod.levelSpec(lvl).label,
                correct = list.count { it.isCorrect },
                total = list.size,
                avgSeconds = avgSec,
                medianSeconds = medianSec
            )
        }
    }

    override fun onCleared() {
        timerJob?.cancel()
        invalidateRevealJob()
        super.onCleared()
    }

    class Factory(
        private val repository: SpeedMathRepository,
        private val alarmScheduler: AlarmScheduler,
        private val isMinimumDay: Boolean
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SessionViewModel(repository, alarmScheduler, isMinimumDay) as T
        }
    }
}
