package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.ClimaDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.remote.GeminiAdvisorRepository
import com.example.data.remote.WeatherRepository
import com.example.debug.DebugWeatherOverrideFactory
import com.example.debug.DebugWeatherOverrideProvider

class ClimaApp : Application() {
  lateinit var database: ClimaDatabase
    private set
  lateinit var preferencesRepository: PreferencesRepository
    private set
  lateinit var weatherRepository: WeatherRepository
    private set
  lateinit var geminiAdvisorRepository: GeminiAdvisorRepository
    private set
  lateinit var debugOverrideProvider: DebugWeatherOverrideProvider
    private set

  override fun onCreate() {
    super.onCreate()
    database = ClimaDatabase.getInstance(this)
    preferencesRepository = PreferencesRepository(this)
    weatherRepository = WeatherRepository(this, preferencesRepository)
    geminiAdvisorRepository = GeminiAdvisorRepository()
    debugOverrideProvider = DebugWeatherOverrideFactory.create()
    createNotificationChannel()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_CHECKIN_ID,
        getString(R.string.notification_channel_name),
        NotificationManager.IMPORTANCE_DEFAULT,
      ).apply {
        description = getString(R.string.notification_channel_desc)
      }
      val manager = getSystemService(NotificationManager::class.java)
      manager?.createNotificationChannel(channel)
    }
  }

  companion object {
    const val CHANNEL_CHECKIN_ID = "clima_evening_checkin"
  }
}
