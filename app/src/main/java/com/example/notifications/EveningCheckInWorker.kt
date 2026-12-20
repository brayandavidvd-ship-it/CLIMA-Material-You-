package com.example.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.ClimaApp
import com.example.MainActivity
import com.example.R
import com.example.model.ThermalResponse
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class EveningCheckInWorker(
  appContext: Context,
  params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

  override suspend fun doWork(): Result {
    val app = applicationContext as? ClimaApp ?: return Result.success()
    val profile = app.preferencesRepository.userProfileFlow.first()
    val settings = app.preferencesRepository.settingsFlow.first()

    if (!profile.isConfigured || !settings.eveningCheckInEnabled) {
      return Result.success()
    }

    val todayIso = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val existing = app.database.dailyFeedbackDao().getByDateOnce(todayIso)
    if (existing == null && canPostNotifications()) {
      postCheckInNotification(todayIso)
    }

    EveningCheckInScheduler.scheduleNext(
      context = applicationContext,
      hour = settings.eveningCheckInHour,
      minute = settings.eveningCheckInMinute,
      forceNextDay = true,
    )
    return Result.success()
  }

  private fun canPostNotifications(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        applicationContext,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  private fun postCheckInNotification(dateIso: String) {
    val openIntent = Intent(applicationContext, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentPendingIntent = PendingIntent.getActivity(
      applicationContext,
      100,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val builder = NotificationCompat.Builder(applicationContext, ClimaApp.CHANNEL_CHECKIN_ID)
      .setSmallIcon(R.drawable.ic_launcher_monochrome)
      .setContentTitle("Cierre del día · Clima")
      .setContentText("¿Cómo sentiste la ropa que te recomendé hoy?")
      .setPriority(NotificationCompat.PRIORITY_DEFAULT)
      .setAutoCancel(true)
      .setContentIntent(contentPendingIntent)
      .addAction(
        0,
        ThermalResponse.COLD.labelEs,
        actionPendingIntent(ThermalResponse.COLD, dateIso, 201),
      )
      .addAction(
        0,
        ThermalResponse.OK.labelEs,
        actionPendingIntent(ThermalResponse.OK, dateIso, 202),
      )
      .addAction(
        0,
        ThermalResponse.HOT.labelEs,
        actionPendingIntent(ThermalResponse.HOT, dateIso, 203),
      )

    try {
      NotificationManagerCompat.from(applicationContext).notify(NOTIFICATION_ID, builder.build())
    } catch (_: SecurityException) {
      // Permission revoked
    }
  }

  private fun actionPendingIntent(
    response: ThermalResponse,
    dateIso: String,
    requestCode: Int,
  ): PendingIntent {
    val intent = Intent(applicationContext, CheckInActionReceiver::class.java).apply {
      action = CheckInActionReceiver.ACTION_RECORD_RESPONSE
      putExtra(CheckInActionReceiver.EXTRA_RESPONSE, response.name)
      putExtra(CheckInActionReceiver.EXTRA_DATE_ISO, dateIso)
    }
    return PendingIntent.getBroadcast(
      applicationContext,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  companion object {
    const val NOTIFICATION_ID = 4102
  }
}
