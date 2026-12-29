package com.speedmath.app

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.speedmath.app.data.db.SpeedMathDatabase
import com.speedmath.app.data.repository.BackupRepository
import com.speedmath.app.data.repository.SpeedMathRepository
import com.speedmath.app.data.repository.ThemeMode
import com.speedmath.domain.model.ModuleIds
import com.speedmath.domain.modules.AdditionModule
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@RunWith(AndroidJUnit4::class)
class DatabaseAndBackupTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        SpeedMathDatabase::class.java
    )

    private lateinit var db: SpeedMathDatabase
    private lateinit var backupRepo: BackupRepository
    private lateinit var repo: SpeedMathRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, SpeedMathDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        backupRepo = BackupRepository(context, db)
        repo = SpeedMathRepository(db, backupRepo)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun migrate1To2PreservesExistingSettingsAndAddsAlarmSoundColumns() {
        val dbName = "migration-1-2-test"
        migrationHelper.createDatabase(dbName, 1).apply {
            execSQL(
                """
                INSERT INTO app_settings (
                    id, alarmEnabled, alarmHour, alarmMinute, alarmDaysMask,
                    snoozedForDate, abandonReminderSessionId, themeMode,
                    placementCompleted, onboardingCompleted, routineConfigJson,
                    autoBackupTreeUri, lastBackupStatus
                ) VALUES (1, 1, 8, 0, 127, NULL, NULL, 'DARK', 1, 1, '{}', NULL, NULL)
                """.trimIndent()
            )
            close()
        }

        val migrated = migrationHelper.runMigrationsAndValidate(
            dbName,
            2,
            true,
            SpeedMathDatabase.MIGRATION_1_2
        )
        migrated.query("SELECT alarmHour, themeMode, customAlarmUri, customAlarmLabel FROM app_settings WHERE id = 1").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(8, c.getInt(0))
            assertEquals("DARK", c.getString(1))
            assertTrue(c.isNull(2))
            assertTrue(c.isNull(3))
        }
        migrated.close()
    }

    @Test
    fun migrate2To3CreatesAndBackfillsDailyModuleMetrics() {
        val dbName = "migration-2-3-test"
        migrationHelper.createDatabase(dbName, 2).apply {
            execSQL(
                """
                INSERT INTO sessions (id, startedAtMs, endedAtMs, mode, status, localDate, currentModuleIndex, currentQuestionInModule)
                VALUES (1, 1000, 20000, 'FULL', 'COMPLETED', '2026-12-28', 0, 2)
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO attempts (id, sessionId, timestampMs, localDate, moduleId, level, questionKey, questionDisplay, operandsJson, userAnswer, correctAnswer, isCorrect, timeTakenMs, discarded)
                VALUES
                    (1, 1, 2000, '2026-12-28', 'addition', 0, 'add:1', '10+10', '[]', '20', '20', 1, 4000, 0),
                    (2, 1, 8000, '2026-12-28', 'addition', 0, 'add:2', '12+12', '[]', '24', '24', 1, 6000, 0),
                    (3, 1, 9000, '2026-12-28', 'addition', 0, 'add:3', '14+14', '[]', '', '28', 0, 9999, 1)
                """.trimIndent()
            )
            close()
        }

        val migrated = migrationHelper.runMigrationsAndValidate(
            dbName,
            3,
            true,
            SpeedMathDatabase.MIGRATION_2_3
        )
        migrated.query("SELECT attemptCount, correctCount, totalTimeMs, avgTimeMs FROM daily_module_metrics WHERE localDate = '2026-12-28' AND moduleId = 'addition'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(2, c.getInt(0))
            assertEquals(2, c.getInt(1))
            assertEquals(10000L, c.getLong(2))
            assertEquals(5000L, c.getLong(3))
        }
        migrated.close()
    }

    @Test
    fun exportFollowedByImportRestoresAllTablesCleanly() = runTest {
        repo.ensureInitialized()
        repo.updateSettings {
            it.copy(
                alarmEnabled = true,
                alarmHour = 6,
                alarmMinute = 45,
                themeMode = ThemeMode.DARK,
                placementCompleted = true
            )
        }
        val session = repo.startOrResumeDailySession(isMinimumDay = false)
        val add = AdditionModule()
        val q = add.generate(0)
        repo.recordAttemptAndAdvance(
            sessionId = session.id,
            question = q,
            userAnswer = q.correctAnswerDisplay,
            isCorrect = true,
            timeTakenMs = 4500L,
            nextModuleIndex = 0,
            nextQuestionInModule = 1
        )
        repo.applyPlacementResults(mapOf(ModuleIds.ADDITION to 2))

        val exportedJson = backupRepo.exportToJson()
        val originalSettings = repo.getSettings()
        val originalLevels = repo.getLevelsByModule()
        val originalAttempts = db.attemptDao().getAll()

        // Wipe DB completely and mutate settings
        db.attemptDao().deleteAll()
        db.sessionDao().deleteAll()
        db.moduleStateDao().deleteAll()
        db.levelHistoryDao().deleteAll()
        repo.updateSettings {
            it.copy(alarmEnabled = false, alarmHour = 9, themeMode = ThemeMode.LIGHT)
        }

        val restored = backupRepo.restoreFromJson(exportedJson)
        assertTrue(restored.isSuccess, "Restore failed: ${restored.exceptionOrNull()}")

        val restoredSettings = repo.getSettings()
        val restoredLevels = repo.getLevelsByModule()
        val restoredAttempts = db.attemptDao().getAll()
        val restoredDailyMetrics = db.dailyModuleMetricDao().getAll()

        assertEquals(originalSettings.alarmEnabled, restoredSettings.alarmEnabled)
        assertEquals(originalSettings.alarmHour, restoredSettings.alarmHour)
        assertEquals(originalSettings.alarmMinute, restoredSettings.alarmMinute)
        assertEquals(originalSettings.themeMode, restoredSettings.themeMode)
        assertEquals(originalLevels[ModuleIds.ADDITION], restoredLevels[ModuleIds.ADDITION])
        assertEquals(originalAttempts.size, restoredAttempts.size)
        assertEquals(originalAttempts.first().questionKey, restoredAttempts.first().questionKey)
        assertEquals(1, restoredDailyMetrics.size)
        assertEquals(4500L, restoredDailyMetrics.first().avgTimeMs)
        assertNotNull(db.sessionDao().getById(session.id))
    }
}

