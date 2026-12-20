package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyFeedbackDao {
  @Query("SELECT * FROM daily_feedback ORDER BY timestampMillis DESC")
  fun observeAll(): Flow<List<DailyFeedbackEntity>>

  @Query("SELECT * FROM daily_feedback ORDER BY timestampMillis DESC")
  suspend fun getAllOnce(): List<DailyFeedbackEntity>

  @Query("SELECT * FROM daily_feedback WHERE dateIso = :dateIso LIMIT 1")
  fun observeByDate(dateIso: String): Flow<DailyFeedbackEntity?>

  @Query("SELECT * FROM daily_feedback WHERE dateIso = :dateIso LIMIT 1")
  suspend fun getByDateOnce(dateIso: String): DailyFeedbackEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entry: DailyFeedbackEntity)
}
