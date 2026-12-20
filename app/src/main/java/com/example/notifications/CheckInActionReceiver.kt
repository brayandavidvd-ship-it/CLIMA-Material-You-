package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.ClimaApp
import com.example.data.local.DailyFeedbackEntity
import com.example.data.local.LocalLearningEngine
import com.example.model.ThermalResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CheckInActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != ACTION_RECORD_RESPONSE) return
    val responseName = intent.getStringExtra(EXTRA_RESPONSE) ?: return
    val response = runCatching { ThermalResponse.valueOf(responseName) }.getOrNull() ?: return
    val dateIso = intent.getStringExtra(EXTRA_DATE_ISO)
      ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    val pendingResult = goAsync()
    val app = context.applicationContext as? ClimaApp
    if (app == null) {
      pendingResult.finish()
      return
    }

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val profile = app.preferencesRepository.userProfileFlow.first()
        val cachedWeather = app.weatherRepository.readCachedWeather()
        val cachedAi = app.preferencesRepository.readAiCacheOnce()

        val departureHourItem = cachedWeather?.hourly24?.firstOrNull {
          it.hour24 == profile.departureHour
        }
        val depTempC = departureHourItem?.tempC ?: cachedWeather?.currentTempC ?: 18.0
        val depWindKmh = departureHourItem?.windSpeedKmh ?: cachedWeather?.windSpeedKmh ?: 10.0
        val recommended = cachedAi?.advice?.principal?.takeIf { it.isNotBlank() }
          ?: profile.clothingAt15C?.titleEs
          ?: "Recomendación general"

        val existing = app.database.dailyFeedbackDao().getByDateOnce(dateIso)
        if (existing == null) {
          app.database.dailyFeedbackDao().upsert(
            DailyFeedbackEntity(
              dateIso = dateIso,
              departureTempC = depTempC,
              departureWindKmh = depWindKmh,
              recommendedOutfit = recommended,
              responseName = response.name,
              timestampMillis = System.currentTimeMillis(),
            ),
          )
          val nextOffset = LocalLearningEngine.nextPersonalOffset(
            profile.personalThermalOffsetC,
            response,
          )
          app.preferencesRepository.updatePersonalThermalOffset(nextOffset)
        }
      } finally {
        NotificationManagerCompat.from(context).cancel(EveningCheckInWorker.NOTIFICATION_ID)
        pendingResult.finish()
      }
    }
  }

  companion object {
    const val ACTION_RECORD_RESPONSE = "com.example.clima.ACTION_RECORD_THERMAL_RESPONSE"
    const val EXTRA_RESPONSE = "extra_response"
    const val EXTRA_DATE_ISO = "extra_date_iso"
  }
}
