package com.speedmath.app.di

import android.app.Application
import android.content.Context
import com.speedmath.app.alarm.AlarmScheduler
import com.speedmath.app.data.db.SpeedMathDatabase
import com.speedmath.app.data.repository.BackupRepository
import com.speedmath.app.data.repository.SpeedMathRepository

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val database: SpeedMathDatabase = SpeedMathDatabase.create(appContext)
    val backupRepository: BackupRepository = BackupRepository(appContext, database)
    val repository: SpeedMathRepository = SpeedMathRepository(database, backupRepository)
    val alarmScheduler: AlarmScheduler = AlarmScheduler(appContext, repository)
}

class SpeedMathApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

