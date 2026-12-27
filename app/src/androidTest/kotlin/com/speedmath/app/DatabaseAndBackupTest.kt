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

        assertEquals(originalSettings.alarmEnabled, restoredSettings.alarmEnabled)
        assertEquals(originalSettings.alarmHour, restoredSettings.alarmHour)
        assertEquals(originalSettings.alarmMinute, restoredSettings.alarmMinute)
        assertEquals(originalSettings.themeMode, restoredSettings.themeMode)
        assertEquals(originalLevels[ModuleIds.ADDITION], restoredLevels[ModuleIds.ADDITION])
        assertEquals(originalAttempts.size, restoredAttempts.size)
        assertEquals(originalAttempts.first().questionKey, restoredAttempts.first().questionKey)
        assertNotNull(db.sessionDao().getById(session.id))
    }
}

