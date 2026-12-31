package com.speedmath.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.speedmath.app.alarm.AlarmScheduler
import com.speedmath.app.data.db.SessionEntity
import com.speedmath.app.data.db.SpeedMathDatabase
import com.speedmath.app.data.repository.BackupRepository
import com.speedmath.app.data.repository.SpeedMathRepository
import com.speedmath.app.ui.grid.GridDrillViewModel
import com.speedmath.app.ui.placement.PlacementViewModel
import com.speedmath.app.ui.session.SessionStage
import com.speedmath.app.ui.session.SessionViewModel
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.model.SessionStatus
import com.speedmath.domain.modules.ModuleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class SessionAndViewModelRaceTest {

    private lateinit var context: Context
    private lateinit var db: SpeedMathDatabase
    private lateinit var repo: SpeedMathRepository
    private lateinit var alarmScheduler: AlarmScheduler

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SpeedMathDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val backupRepo = BackupRepository(context, db)
        repo = SpeedMathRepository(db, backupRepo)
        alarmScheduler = AlarmScheduler(context, repo)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun fullSessionCompletesLastQuestionOfLastModuleWithoutHalting(): Unit = runBlocking {
        repo.ensureInitialized()
        val vm = withContext(Dispatchers.Main) {
            SessionViewModel(repo, alarmScheduler, isMinimumDay = false, revealDelayMs = 15L)
        }

        awaitState(vm, "initial module intro") { it.stage == SessionStage.MODULE_INTRO }

        var answeredTotal = 0
        for (modIdx in ModuleRegistry.modules.indices) {
            val stateIntro = vm.state.value
            assertEquals(modIdx, stateIntro.moduleIndex)
            val expectedCount = stateIntro.currentModuleItem!!.questionCount

            // Double-tap Continue must not skip questions or double-launch
            withContext(Dispatchers.Main) {
                vm.startCurrentModuleOrQuestion()
                vm.startCurrentModuleOrQuestion()
            }

            for (qIdx in 0 until expectedCount) {
                val qState = awaitState(vm, "mod=$modIdx q=$qIdx question") {
                    it.stage == SessionStage.QUESTION &&
                        it.moduleIndex == modIdx &&
                        it.questionIndexInModule == qIdx &&
                        it.currentQuestion != null
                }
                val question = qState.currentQuestion!!
                answeredTotal++

                withContext(Dispatchers.Main) {
                    // Rapid type + double submit must only submit once
                    for (ch in question.correctAnswerDisplay) {
                        if (ch == '.') vm.onDecimal() else vm.onDigit(ch.toString())
                    }
                    vm.submitAnswer(gaveUp = false)
                    vm.submitAnswer(gaveUp = false)
                }

                // Every question including last question of last module (Cubes 6/6) must advance past REVEAL
                if (qIdx == expectedCount - 1) {
                    if (modIdx == ModuleRegistry.modules.lastIndex) {
                        awaitState(vm, "summary after last question of last module") {
                            it.stage == SessionStage.SUMMARY
                        }
                    } else {
                        awaitState(vm, "next module intro after mod=$modIdx") {
                            it.stage == SessionStage.MODULE_INTRO && it.moduleIndex == modIdx + 1
                        }
                    }
                } else {
                    awaitState(vm, "next question mod=$modIdx q=${qIdx + 1}") {
                        it.stage == SessionStage.QUESTION &&
                            it.moduleIndex == modIdx &&
                            it.questionIndexInModule == qIdx + 1 &&
                            it.currentQuestion != null
                    }
                }
            }
        }

        val finalState = vm.state.value
        assertEquals(SessionStage.SUMMARY, finalState.stage)
        assertEquals(answeredTotal, finalState.totalQuestions)
        assertEquals(answeredTotal, finalState.totalCorrect)
        val savedSession = db.sessionDao().getById(finalState.sessionId)
        assertNotNull(savedSession)
        assertEquals(SessionStatus.COMPLETED, savedSession.status)
    }

    @Test
    fun workedSolutionDoubleTapAndBackgroundDuringRevealRecoverCleanly(): Unit = runBlocking {
        repo.ensureInitialized()
        val vm = withContext(Dispatchers.Main) {
            SessionViewModel(repo, alarmScheduler, isMinimumDay = true, revealDelayMs = 40L)
        }
        awaitState(vm, "module intro") { it.stage == SessionStage.MODULE_INTRO }

        withContext(Dispatchers.Main) { vm.startCurrentModuleOrQuestion() }
        val q0 = awaitState(vm, "q0") { it.stage == SessionStage.QUESTION && it.currentQuestion != null }

        // Background mid-question -> foreground must discard cleanly and load fresh question
        withContext(Dispatchers.Main) { vm.onAppBackgroundedMidQuestion() }
        assertTrue(vm.state.value.currentQuestion == null)
        withContext(Dispatchers.Main) { vm.onAppForegrounded() }
        awaitState(vm, "fresh q0 after discard") {
            it.stage == SessionStage.QUESTION &&
                it.questionIndexInModule == 0 &&
                it.currentQuestion != null &&
                it.discardedNotice
        }

        // Submit wrong answer, open worked solution, double-tap Continue -> must advance by exactly 1
        withContext(Dispatchers.Main) {
            vm.onDigit("9")
            vm.onDigit("9")
            vm.onDigit("9")
            vm.onDigit("9")
            vm.onDigit("9")
            vm.onDigit("9")
            vm.submitAnswer(gaveUp = false)
            vm.openWorkedSolution()
        }
        awaitState(vm, "worked solution") { it.stage == SessionStage.WORKED_SOLUTION }
        withContext(Dispatchers.Main) {
            vm.continueFromWorkedSolution()
            vm.continueFromWorkedSolution()
        }
        val q1 = awaitState(vm, "q1 after worked solution") {
            it.stage == SessionStage.QUESTION &&
                it.moduleIndex == q0.moduleIndex &&
                it.questionIndexInModule == 1 &&
                it.currentQuestion != null
        }

        // Answer q1 correctly, background during REVEAL, then foreground -> must advance instead of halting
        withContext(Dispatchers.Main) {
            for (ch in q1.currentQuestion!!.correctAnswerDisplay) {
                if (ch == '.') vm.onDecimal() else vm.onDigit(ch.toString())
            }
            vm.submitAnswer(gaveUp = false)
            vm.onAppBackgroundedMidQuestion()
        }
        delay(80L)
        withContext(Dispatchers.Main) { vm.onAppForegrounded() }
        awaitState(vm, "advanced past reveal on foreground") {
            it.stage == SessionStage.QUESTION &&
                it.questionIndexInModule == 2 &&
                it.currentQuestion != null
        }
    }

    @Test
    fun resumingSessionAtEndCursorFinalizesToSummaryImmediately(): Unit = runBlocking {
        repo.ensureInitialized()
        val today = LocalDate.now().toString()
        db.sessionDao().insert(
            SessionEntity(
                startedAtMs = System.currentTimeMillis() - 5000L,
                mode = SessionMode.FULL,
                status = SessionStatus.IN_PROGRESS,
                localDate = today,
                currentModuleIndex = ModuleRegistry.modules.size,
                currentQuestionInModule = 0
            )
        )

        val vm = withContext(Dispatchers.Main) {
            SessionViewModel(repo, alarmScheduler, isMinimumDay = false, revealDelayMs = 15L)
        }
        val done = awaitState(vm, "summary on resumed finished cursor") {
            it.stage == SessionStage.SUMMARY
        }
        assertEquals(SessionStage.SUMMARY, done.stage)
    }

    @Test
    fun gridDrillAndPlacementCompleteCleanlyWithRapidInputs(): Unit = runBlocking {
        repo.ensureInitialized()
        val gridVm = withContext(Dispatchers.Main) {
            GridDrillViewModel(repo, revealDelayCorrectMs = 5L, revealDelayWrongMs = 5L)
        }
        val total = gridVm.state.value.drill.prompts.size
        for (i in 0 until total) {
            val st = awaitGridState(gridVm, "prompt $i") {
                !it.finished && it.currentIndex == i && it.lastRevealText == null
            }
            val ans = st.drill.prompts[i].expectedAnswer.toString()
            withContext(Dispatchers.Main) {
                ans.forEach { ch -> gridVm.onDigit(ch.toString()) }
                gridVm.submit(skip = false)
                gridVm.submit(skip = false)
            }
        }
        val finishedGrid = awaitGridState(gridVm, "grid finished") { it.finished }
        assertEquals(total, finishedGrid.correctCount)

        val placementVm = withContext(Dispatchers.Main) { PlacementViewModel(repo) }
        withContext(Dispatchers.Main) {
            placementVm.skipAndSave()
            placementVm.skipAndSave()
        }
        val deadline = System.currentTimeMillis() + 5000L
        while (!placementVm.state.value.finished && System.currentTimeMillis() < deadline) {
            delay(10L)
        }
        assertTrue(placementVm.state.value.finished)
    }

    private suspend fun awaitState(
        vm: SessionViewModel,
        label: String,
        timeoutMs: Long = 5000L,
        predicate: (com.speedmath.app.ui.session.SessionUiState) -> Boolean
    ): com.speedmath.app.ui.session.SessionUiState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val cur = vm.state.value
            if (predicate(cur)) return cur
            delay(5L)
        }
        error("Timed out waiting for '$label'. Current state=${vm.state.value}")
    }

    private suspend fun awaitGridState(
        vm: GridDrillViewModel,
        label: String,
        timeoutMs: Long = 5000L,
        predicate: (com.speedmath.app.ui.grid.GridDrillUiState) -> Boolean
    ): com.speedmath.app.ui.grid.GridDrillUiState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val cur = vm.state.value
            if (predicate(cur)) return cur
            delay(2L)
        }
        error("Timed out waiting for grid '$label'. Current state=${vm.state.value}")
    }
}

