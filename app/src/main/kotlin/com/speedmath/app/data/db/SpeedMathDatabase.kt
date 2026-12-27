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
        AppSettingsEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(SpeedMathConverters::class)
abstract class SpeedMathDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun attemptDao(): AttemptDao
    abstract fun moduleStateDao(): ModuleStateDao
    abstract fun levelHistoryDao(): LevelHistoryDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        const val DB_NAME = "speedmath.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_settings ADD COLUMN customAlarmUri TEXT")
                db.execSQL("ALTER TABLE app_settings ADD COLUMN customAlarmLabel TEXT")
            }
        }

        /**
         * Versioned migrations list. Never use fallbackToDestructiveMigration().
         */
        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2)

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

