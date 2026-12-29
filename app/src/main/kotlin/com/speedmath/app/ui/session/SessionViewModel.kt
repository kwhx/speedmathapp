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
import kotlinx.coroutines.launch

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
    private val isMinimumDay: Boolean
) : ViewModel() {

    private val _state = MutableStateFlow(SessionUiState(isMinimumDay = isMinimumDay))
    val state: StateFlow<SessionUiState> = _state.asStateFlow()

    private lateinit var plan: SessionPlan
    private var sessionId: Long = 0L
    private var moduleIndex: Int = 0
    private var questionIndexInModule: Int = 0
    private var questionStartMonoMs: Long = 0L
    private var timerJob: Job? = null
    private var revealJob: Job? = null
    private val sessionFactCounts = mutableMapOf<String, MutableMap<String, Int>>()

    init {
        viewModelScope.launch {
            val session = repository.startOrResumeDailySession(isMinimumDay)
            sessionId = session.id
            val effectiveMin = session.mode == com.speedmath.domain.model.SessionMode.MINIMUM
            plan = repository.buildSessionPlan(effectiveMin)
            moduleIndex = session.currentModuleIndex.coerceIn(0, plan.items.lastIndex)
            questionIndexInModule = session.currentQuestionInModule.coerceAtLeast(0)

            // Reconstruct in-session recall counts if resuming mid-session
            repository.getValidAttemptsForSession(sessionId).forEach { att ->
                val fact = att.questionKey.substringAfter(':', "")
                if (fact.isNotEmpty()) {
                    val map = sessionFactCounts.getOrPut(att.moduleId) { mutableMapOf() }
                    map[fact] = (map[fact] ?: 0) + 1
                }
            }

            // Track 20-minute abandon reminder for this active session
            repository.setAbandonReminderSessionId(sessionId)
            alarmScheduler.scheduleAbandonReminder20Minutes(sessionId)

            if (moduleIndex >= plan.items.size ||
                (moduleIndex == plan.items.lastIndex && questionIndexInModule >= plan.items[moduleIndex].questionCount)
            ) {
                finishSession()
            } else {
                val item = plan.items[moduleIndex]
                _state.update {
                    it.copy(
                        stage = SessionStage.MODULE_INTRO,
                        sessionId = sessionId,
                        isMinimumDay = effectiveMin,
                        moduleIndex = moduleIndex,
                        questionIndexInModule = questionIndexInModule,
                        totalModules = plan.items.size,
                        currentModuleItem = item
                    )
                }
            }
        }
    }

    fun startCurrentModuleOrQuestion() {
        viewModelScope.launch {
            presentNextQuestion(discardedNotice = false)
        }
    }

    fun onDigit(digit: String) {
        if (_state.value.stage != SessionStage.QUESTION) return
        _state.update { st ->
            if (st.typedAnswer.length >= 14) st
            else st.copy(typedAnswer = st.typedAnswer + digit)
        }
    }

    fun onDecimal() {
        val st = _state.value
        if (st.stage != SessionStage.QUESTION) return
        if (st.typedAnswer.contains('.')) return
        val prefix = if (st.typedAnswer.isEmpty()) "0." else "."
        _state.update { it.copy(typedAnswer = it.typedAnswer + prefix) }
    }

    fun onBackspace() {
        if (_state.value.stage != SessionStage.QUESTION) return
        _state.update { st ->
            if (st.typedAnswer.isEmpty()) st
            else st.copy(typedAnswer = st.typedAnswer.dropLast(1))
        }
    }

    fun submitAnswer(gaveUp: Boolean = false) {
        val st = _state.value
        if (st.stage != SessionStage.QUESTION) return
        val q = st.currentQuestion ?: return
        val item = st.currentModuleItem ?: return
        timerJob?.cancel()

        val timeTakenMs = (System.currentTimeMillis() - questionStartMonoMs).coerceAtLeast(100L)
        val raw = if (gaveUp) "" else st.typedAnswer
        val grade = item.module.grade(q, raw)

        q.factKey?.let { fk ->
            if (item.module.kind == ModuleKind.RECALL) {
                val map = sessionFactCounts.getOrPut(item.module.id) { mutableMapOf() }
                map[fk] = (map[fk] ?: 0) + 1
            }
        }

        // Compute next cursor
        var nextMod = moduleIndex
        var nextQ = questionIndexInModule + 1
        if (nextQ >= item.questionCount) {
            nextMod += 1
            nextQ = 0
        }

        viewModelScope.launch {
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

        val solution = if (!grade.isCorrect) item.module.explain(q) else null
        _state.update {
            it.copy(
                stage = SessionStage.REVEAL,
                lastGrade = grade,
                workedSolution = solution,
                elapsedMs = timeTakenMs
            )
        }

        revealJob?.cancel()
        revealJob = viewModelScope.launch {
            delay(2000L)
            advanceAfterReveal()
        }
    }

    fun openWorkedSolution() {
        val st = _state.value
        if (st.stage != SessionStage.REVEAL || st.workedSolution == null) return
        revealJob?.cancel()
        _state.update { it.copy(stage = SessionStage.WORKED_SOLUTION) }
    }

    fun continueFromWorkedSolution() {
        if (_state.value.stage != SessionStage.WORKED_SOLUTION) return
        viewModelScope.launch {
            advanceAfterReveal()
        }
    }

    fun onAppBackgroundedMidQuestion() {
        val st = _state.value
        if (st.stage != SessionStage.QUESTION) return
        val q = st.currentQuestion ?: return
        timerJob?.cancel()
        val elapsed = (System.currentTimeMillis() - questionStartMonoMs).coerceAtLeast(0L)
        viewModelScope.launch {
            repository.recordDiscardedQuestion(sessionId, q, elapsed)
        }
        _state.update {
            it.copy(
                currentQuestion = null,
                typedAnswer = "",
                discardedNotice = true
            )
        }
    }

    fun onAppForegrounded() {
        val st = _state.value
        if (st.stage == SessionStage.QUESTION && st.currentQuestion == null) {
            viewModelScope.launch {
                presentNextQuestion(discardedNotice = true)
            }
        }
    }

    private suspend fun advanceAfterReveal() {
        val item = plan.items[moduleIndex]
        questionIndexInModule += 1
        if (questionIndexInModule >= item.questionCount) {
            moduleIndex += 1
            questionIndexInModule = 0
            if (moduleIndex >= plan.items.size) {
                finishSession()
            } else {
                val nextItem = plan.items[moduleIndex]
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
            }
        } else {
            presentNextQuestion(discardedNotice = false)
        }
    }

    private suspend fun presentNextQuestion(discardedNotice: Boolean) {
        val item = plan.items[moduleIndex]
        val recentKeys = if (item.module.kind == ModuleKind.CALCULATION) {
            repository.getRecentQuestionKeys(item.module.id, days = 7)
        } else {
            emptySet()
        }
        val weights = if (item.module.kind == ModuleKind.RECALL) {
            repository.getFactWeightsForModule(
                module = item.module,
                level = item.level,
                currentSessionFactCounts = sessionFactCounts[item.module.id].orEmpty()
            )
        } else {
            emptyMap()
        }
        val question = item.module.generate(
            level = item.level,
            recentQuestionKeys = recentKeys,
            factWeights = weights
        )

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
            while (true) {
                delay(100L)
                _state.update {
                    it.copy(elapsedMs = System.currentTimeMillis() - questionStartMonoMs)
                }
            }
        }
    }

    private suspend fun finishSession() {
        timerJob?.cancel()
        revealJob?.cancel()
        alarmScheduler.cancelAbandonReminder()
        val decisions = repository.completeSessionAndEvaluateLevels(sessionId)
        alarmScheduler.rescheduleDailyAlarm()
        val attempts = repository.getValidAttemptsForSession(sessionId)
        val settings = repository.getSettings()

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
                backupStatus = settings.lastBackupStatus
            )
        }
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
        revealJob?.cancel()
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

