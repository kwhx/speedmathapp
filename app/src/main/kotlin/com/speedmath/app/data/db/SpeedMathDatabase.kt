package com.speedmath.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SessionEntity::class,
        AttemptEntity::class,
        ModuleStateEntity::class,
        LevelHistoryEntity::class,
        AppSettingsEntity::class,
        DailyModuleMetricEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(SpeedMathConverters::class)
abstract class SpeedMathDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun attemptDao(): AttemptDao
    abstract fun moduleStateDao(): ModuleStateDao
    abstract fun levelHistoryDao(): LevelHistoryDao
    abstract fun appSettingsDao(): AppSettingsDao
    abstract fun dailyModuleMetricDao(): DailyModuleMetricDao

    companion object {
        const val DB_NAME = "speedmath.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_settings ADD COLUMN customAlarmUri TEXT")
                db.execSQL("ALTER TABLE app_settings ADD COLUMN customAlarmLabel TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_module_metrics` (
                        `localDate` TEXT NOT NULL,
                        `moduleId` TEXT NOT NULL,
                        `attemptCount` INTEGER NOT NULL,
                        `correctCount` INTEGER NOT NULL,
                        `totalTimeMs` INTEGER NOT NULL,
                        `avgTimeMs` INTEGER NOT NULL,
                        `medianTimeMs` INTEGER NOT NULL,
                        `updatedAtMs` INTEGER NOT NULL,
                        PRIMARY KEY(`localDate`, `moduleId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_daily_module_metrics_moduleId` ON `daily_module_metrics` (`moduleId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_daily_module_metrics_localDate` ON `daily_module_metrics` (`localDate`)"
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `daily_module_metrics` (
                        `localDate`, `moduleId`, `attemptCount`, `correctCount`,
                        `totalTimeMs`, `avgTimeMs`, `medianTimeMs`, `updatedAtMs`
                    )
                    SELECT
                        `localDate`,
                        `moduleId`,
                        COUNT(*),
                        SUM(CASE WHEN `isCorrect` = 1 THEN 1 ELSE 0 END),
                        SUM(`timeTakenMs`),
                        SUM(`timeTakenMs`) / COUNT(*),
                        SUM(`timeTakenMs`) / COUNT(*),
                        MAX(`timestampMs`)
                    FROM `attempts`
                    WHERE `discarded` = 0
                    GROUP BY `localDate`, `moduleId`
                    """.trimIndent()
                )
            }
        }

        /**
         * Versioned migrations list. Never use fallbackToDestructiveMigration().
         */
        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

        fun create(context: Context): SpeedMathDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SpeedMathDatabase::class.java,
                DB_NAME
            )
                .addMigrations(*ALL_MIGRATIONS)
                .build()
        }
    }
}

