package com.speedmath.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.speedmath.domain.model.SessionStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionDao {
    @Insert
    suspend fun insert(session: SessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(sessions: List<SessionEntity>)

    @Update
    suspend fun update(session: SessionEntity)

    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: Long): SessionEntity?

    @Query("SELECT * FROM sessions WHERE localDate = :localDate AND status = 'IN_PROGRESS' AND mode IN ('FULL', 'MINIMUM') ORDER BY startedAtMs DESC LIMIT 1")
    suspend fun getActiveDailySession(localDate: String): SessionEntity?

    @Query("SELECT * FROM sessions WHERE localDate = :localDate AND status = 'IN_PROGRESS' AND mode IN ('FULL', 'MINIMUM') ORDER BY startedAtMs DESC LIMIT 1")
    fun observeActiveDailySession(localDate: String): Flow<SessionEntity?>

    @Query("SELECT * FROM sessions WHERE status = 'COMPLETED' AND mode IN ('FULL', 'MINIMUM') ORDER BY localDate ASC")
    fun observeCompletedDailySessions(): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE status = 'COMPLETED' AND mode IN ('FULL', 'MINIMUM') ORDER BY localDate ASC")
    suspend fun getCompletedDailySessions(): List<SessionEntity>

    @Query("SELECT COUNT(*) FROM sessions WHERE localDate = :localDate AND status = 'COMPLETED' AND mode IN ('FULL', 'MINIMUM')")
    suspend fun countCompletedDailyForDate(localDate: String): Int

    @Query("SELECT * FROM sessions ORDER BY id ASC")
    suspend fun getAll(): List<SessionEntity>

    @Query("DELETE FROM sessions")
    suspend fun deleteAll()
}

@Dao
interface AttemptDao {
    @Insert
    suspend fun insert(attempt: AttemptEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(attempts: List<AttemptEntity>)

    @Query("SELECT * FROM attempts WHERE sessionId = :sessionId AND discarded = 0 ORDER BY timestampMs ASC")
    suspend fun getValidForSession(sessionId: Long): List<AttemptEntity>

    @Query("SELECT DISTINCT questionKey FROM attempts WHERE moduleId = :moduleId AND timestampMs >= :sinceMs AND discarded = 0")
    suspend fun getRecentQuestionKeys(moduleId: String, sinceMs: Long): List<String>

    @Query("SELECT * FROM attempts WHERE moduleId = :moduleId AND discarded = 0 ORDER BY timestampMs ASC")
    suspend fun getValidForModule(moduleId: String): List<AttemptEntity>

    @Query("SELECT * FROM attempts WHERE localDate = :localDate AND moduleId = :moduleId AND discarded = 0 ORDER BY timestampMs ASC")
    suspend fun getValidForDateAndModule(localDate: String, moduleId: String): List<AttemptEntity>

    @Query("SELECT * FROM attempts WHERE discarded = 0 ORDER BY timestampMs ASC")
    fun observeAllValid(): Flow<List<AttemptEntity>>

    @Query("SELECT * FROM attempts ORDER BY id ASC")
    suspend fun getAll(): List<AttemptEntity>

    @Query("DELETE FROM attempts")
    suspend fun deleteAll()
}

@Dao
interface ModuleStateDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: ModuleStateEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(states: List<ModuleStateEntity>)

    @Query("SELECT * FROM module_states")
    fun observeAll(): Flow<List<ModuleStateEntity>>

    @Query("SELECT * FROM module_states")
    suspend fun getAll(): List<ModuleStateEntity>

    @Query("SELECT * FROM module_states WHERE moduleId = :moduleId")
    suspend fun getById(moduleId: String): ModuleStateEntity?

    @Query("DELETE FROM module_states")
    suspend fun deleteAll()
}

@Dao
interface LevelHistoryDao {
    @Insert
    suspend fun insert(entry: LevelHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(entries: List<LevelHistoryEntity>)

    @Query("SELECT * FROM level_history ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<LevelHistoryEntity>>

    @Query("SELECT * FROM level_history ORDER BY id ASC")
    suspend fun getAll(): List<LevelHistoryEntity>

    @Query("DELETE FROM level_history")
    suspend fun deleteAll()
}

@Dao
interface AppSettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(settings: AppSettingsEntity)

    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observe(): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun get(): AppSettingsEntity?
}

@Dao
interface DailyModuleMetricDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metric: DailyModuleMetricEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(metrics: List<DailyModuleMetricEntity>)

    @Query("SELECT * FROM daily_module_metrics ORDER BY localDate DESC, moduleId ASC")
    fun observeAll(): Flow<List<DailyModuleMetricEntity>>

    @Query("SELECT * FROM daily_module_metrics ORDER BY localDate ASC, moduleId ASC")
    suspend fun getAll(): List<DailyModuleMetricEntity>

    @Query("SELECT * FROM daily_module_metrics WHERE localDate = :localDate ORDER BY moduleId ASC")
    suspend fun getForDate(localDate: String): List<DailyModuleMetricEntity>

    @Query("DELETE FROM daily_module_metrics")
    suspend fun deleteAll()
}

