package com.speedmath.app.data.db

import androidx.room.TypeConverter
import com.speedmath.domain.model.SessionMode
import com.speedmath.domain.model.SessionStatus

class SpeedMathConverters {
    @TypeConverter
    fun fromSessionMode(mode: SessionMode): String = mode.name

    @TypeConverter
    fun toSessionMode(value: String): SessionMode = SessionMode.valueOf(value)

    @TypeConverter
    fun fromSessionStatus(status: SessionStatus): String = status.name

    @TypeConverter
    fun toSessionStatus(value: String): SessionStatus = SessionStatus.valueOf(value)
}

