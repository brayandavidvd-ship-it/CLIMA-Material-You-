package com.example.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.Calendar
import java.util.concurrent.TimeUnit

object EveningCheckInScheduler {
  private const val UNIQUE_WORK_NAME = "clima_evening_checkin"

  fun scheduleNext(context: Context, hour: Int, minute: Int, forceNextDay: Boolean = false) {
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
      set(Calendar.MINUTE, minute.coerceIn(0, 59))
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
      if (forceNextDay || !after(now)) {
        add(Calendar.DAY_OF_YEAR, 1)
      }
    }
    val delayMillis = (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
    val request = OneTimeWorkRequestBuilder<EveningCheckInWorker>()
      .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
      .build()
    WorkManager.getInstance(context).enqueueUniqueWork(
      UNIQUE_WORK_NAME,
      ExistingWorkPolicy.REPLACE,
      request,
    )
  }

  fun cancel(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
  }
}
