package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
  entities = [DailyFeedbackEntity::class],
  version = 1,
  exportSchema = false,
)
abstract class ClimaDatabase : RoomDatabase() {
  abstract fun dailyFeedbackDao(): DailyFeedbackDao

  companion object {
    @Volatile
    private var INSTANCE: ClimaDatabase? = null

    fun getInstance(context: Context): ClimaDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          ClimaDatabase::class.java,
          "clima_local.db",
        ).build().also { INSTANCE = it }
      }
    }
  }
}
