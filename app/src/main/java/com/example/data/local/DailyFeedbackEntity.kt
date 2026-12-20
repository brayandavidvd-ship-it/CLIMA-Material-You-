package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "daily_feedback",
  indices = [Index(value = ["dateIso"], unique = true)],
)
data class DailyFeedbackEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val dateIso: String,
  val departureTempC: Double,
  val departureWindKmh: Double,
  val recommendedOutfit: String,
  val responseName: String,
  val timestampMillis: Long,
)
