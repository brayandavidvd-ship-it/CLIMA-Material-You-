package com.example.data.remote

import android.content.Context
import android.location.Geocoder
import android.os.Build
import com.example.data.local.PreferencesRepository
import com.example.data.local.SavedLocation
import com.example.model.CitySearchResult
import com.example.model.DailyForecastItem
import com.example.model.HourlyForecastItem
import com.example.model.WeatherCodeMapper
import com.example.model.WeatherSnapshot
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

class WeatherRepository(
  private val context: Context,
  private val preferencesRepository: PreferencesRepository,
) {
  private val moshi: Moshi = Moshi.Builder()
    .addLast(KotlinJsonAdapterFactory())
    .build()

  private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .build()

  private val forecastApi: OpenMeteoForecastApi = Retrofit.Builder()
    .baseUrl("https://api.open-meteo.com/")
    .client(okHttpClient)
    .addConverterFactory(MoshiConverterFactory.create(moshi))
    .build()
    .create(OpenMeteoForecastApi::class.java)

  private val geocodingApi: OpenMeteoGeocodingApi = Retrofit.Builder()
    .baseUrl("https://geocoding-api.open-meteo.com/")
    .client(okHttpClient)
    .addConverterFactory(MoshiConverterFactory.create(moshi))
    .build()
    .create(OpenMeteoGeocodingApi::class.java)

  suspend fun fetchWeather(location: SavedLocation): Result<WeatherSnapshot> =
    withContext(Dispatchers.IO) {
      try {
        val response = forecastApi.getForecast(
          latitude = location.latitude,
          longitude = location.longitude,
        )
        val snapshot = mapResponseToSnapshot(response, location)
        preferencesRepository.saveWeatherCache(snapshot)
        Result.success(snapshot)
      } catch (t: Throwable) {
        Result.failure(t)
      }
    }

  suspend fun readCachedWeather(): WeatherSnapshot? {
    val cached = preferencesRepository.readWeatherCache() ?: return null
    return reanchorCachedHourly(cached)
  }

  suspend fun searchCities(query: String): Result<List<CitySearchResult>> =
    withContext(Dispatchers.IO) {
      val trimmed = query.trim()
      if (trimmed.length < 2) return@withContext Result.success(emptyList())
      try {
        val response = geocodingApi.searchCities(query = trimmed)
        val results = response.results.orEmpty().map {
          CitySearchResult(
            name = it.name,
            admin1 = it.admin1,
            country = it.country,
            latitude = it.latitude,
            longitude = it.longitude,
          )
        }
        Result.success(results)
      } catch (t: Throwable) {
        Result.failure(t)
      }
    }

  suspend fun resolveCityName(latitude: Double, longitude: Double): Pair<String, String> =
    withContext(Dispatchers.IO) {
      try {
        val geocoder = Geocoder(context, Locale("es", "MX"))
        val address = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          suspendCancellableCoroutine { cont ->
            geocoder.getFromLocation(latitude, longitude, 1) { list ->
              cont.resume(list.firstOrNull())
            }
          }
        } else {
          @Suppress("DEPRECATION")
          geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
        }
        val city = address?.locality
          ?: address?.subAdminArea
          ?: address?.adminArea
          ?: "Mi ubicación"
        val subtitle = listOfNotNull(address?.adminArea, address?.countryName)
          .distinct()
          .joinToString(", ")
          .ifBlank { "Ubicación actual" }
        city to subtitle
      } catch (_: Throwable) {
        "Mi ubicación" to "Ubicación actual"
      }
    }

  private fun currentLocalHourPrefix(utcOffsetSeconds: Int): String {
    val cal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      timeInMillis = System.currentTimeMillis() + utcOffsetSeconds * 1000L
    }
    return String.format(
      Locale.US,
      "%04d-%02d-%02dT%02d",
      cal.get(Calendar.YEAR),
      cal.get(Calendar.MONTH) + 1,
      cal.get(Calendar.DAY_OF_MONTH),
      cal.get(Calendar.HOUR_OF_DAY),
    )
  }

  private fun reanchorCachedHourly(snapshot: WeatherSnapshot): WeatherSnapshot {
    if (snapshot.hourly24.isEmpty()) return snapshot
    val nowPrefix = currentLocalHourPrefix(snapshot.utcOffsetSeconds)
    val startIdx = snapshot.hourly24.indexOfFirst { it.isoTime.take(13) >= nowPrefix }
      .takeIf { it >= 0 } ?: return snapshot
    if (startIdx == 0) return snapshot
    val trimmed = snapshot.hourly24.drop(startIdx).mapIndexed { offset, item ->
      if (offset == 0) {
        item.copy(
          hourLabel = "Ahora",
          isCurrentHour = true,
          tempC = snapshot.currentTempC,
          apparentTempC = snapshot.apparentTempC,
          weatherCode = snapshot.weatherCode,
          isDay = snapshot.isDay,
          rainMm = snapshot.rainMmCurrent,
          windSpeedKmh = snapshot.windSpeedKmh,
          windGustsKmh = snapshot.windGustsKmh,
          windDirectionDeg = snapshot.windDirectionDeg,
          uvIndex = snapshot.uvIndex,
        )
      } else {
        item.copy(
          hourLabel = String.format(Locale.US, "%02d:00", item.hour24),
          isCurrentHour = false,
        )
      }
    }
    return snapshot.copy(hourly24 = trimmed)
  }

  private fun isPrecipitationCode(code: Int): Boolean =
    code in 51..67 || code in 80..82 || code in 95..99

  private fun resolveDominantDailyCode(
    dateIso: String,
    rawDailyCode: Int,
    rainProbMax: Int,
    hourly: HourlyBlock,
  ): Int {
    val indicesForDay = hourly.time.indices.filter { hourly.time[it].startsWith(dateIso) }
    if (indicesForDay.isEmpty()) {
      return if (isPrecipitationCode(rawDailyCode) && rainProbMax < RAIN_ICON_THRESHOLD_PERCENT) {
        if (rainProbMax >= 20) 2 else 1
      } else {
        rawDailyCode
      }
    }

    val dayIndices = indicesForDay.filter { (hourly.isDay.getOrNull(it) ?: 1) == 1 }
      .ifEmpty { indicesForDay }
    val codes = dayIndices.mapNotNull { hourly.weatherCode.getOrNull(it) }
    if (codes.isEmpty()) {
      return if (isPrecipitationCode(rawDailyCode) && rainProbMax < RAIN_ICON_THRESHOLD_PERCENT) {
        if (rainProbMax >= 20) 2 else 1
      } else {
        rawDailyCode
      }
    }

    val counts = codes.groupingBy { it }.eachCount()
    val maxFreq = counts.values.maxOrNull() ?: 0
    val topCodes = counts.filterValues { it == maxFreq }.keys
    val dominantCode = if (topCodes.size == 1) {
      topCodes.first()
    } else {
      // Break ties preferring non-precipitation if probability is below threshold, else midday
      val nonPrecip = topCodes.filterNot { isPrecipitationCode(it) }
      if (rainProbMax < RAIN_ICON_THRESHOLD_PERCENT && nonPrecip.isNotEmpty()) {
        nonPrecip.minOrNull() ?: topCodes.first()
      } else {
        topCodes.first()
      }
    }

    val dominantIsRain = isPrecipitationCode(dominantCode)
    return if (dominantIsRain && rainProbMax < RAIN_ICON_THRESHOLD_PERCENT) {
      // Avoid rain icon when rain probability is low (< 40%) unless non-rain hours don't exist
      val bestDryCode = counts
        .filterKeys { !isPrecipitationCode(it) }
        .maxByOrNull { it.value }
        ?.key
      bestDryCode ?: if (rainProbMax >= 20) 2 else 1
    } else {
      dominantCode
    }
  }

  private fun mapResponseToSnapshot(
    response: OpenMeteoForecastResponse,
    location: SavedLocation,
  ): WeatherSnapshot {
    val current = response.current ?: CurrentBlock()
    val hourly = response.hourly ?: HourlyBlock()
    val daily = response.daily ?: DailyBlock()
    val utcOffsetSeconds = response.utcOffsetSeconds

    val currentIso = current.time.orEmpty()
    val apiHourPrefix = currentIso.take(13) // YYYY-MM-DDTHH
    val deviceHourPrefix = currentLocalHourPrefix(utcOffsetSeconds)
    // Always anchor to the later of Open-Meteo's current timestamp and the true location clock
    // so past hours are never shown (e.g. if Open-Meteo returns 12:45 while local time is 13:04).
    val targetHourPrefix = if (apiHourPrefix.length == 13 && apiHourPrefix > deviceHourPrefix) {
      apiHourPrefix
    } else {
      deviceHourPrefix
    }

    val calNow = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
      timeInMillis = System.currentTimeMillis() + utcOffsetSeconds * 1000L
    }
    val currentMinutes = calNow.get(Calendar.HOUR_OF_DAY) * 60 + calNow.get(Calendar.MINUTE)

    val startIndex = hourly.time.indexOfFirst { it.take(13) >= targetHourPrefix }
      .takeIf { it >= 0 }
      ?: hourly.time.indexOfFirst { it.startsWith(apiHourPrefix) }.takeIf { it >= 0 }
      ?: 0

    val isDay = current.isDay == 1
    val currentRainProb = hourly.precipitationProbability.getOrNull(startIndex)
      ?: daily.precipitationProbabilityMax.firstOrNull()
      ?: 0
    val currentRainMm = maxOf(current.precipitation, current.rain)

    val hourly24 = (startIndex until minOf(startIndex + 24, hourly.time.size)).mapIndexed { offset, idx ->
      val iso = hourly.time[idx]
      val hour24 = iso.substringAfter("T", "00:00").take(2).toIntOrNull() ?: 0
      if (offset == 0) {
        // Use the exact same `current` source as the hero temperature and widgets (E2)
        HourlyForecastItem(
          isoTime = iso,
          hourLabel = "Ahora",
          hour24 = hour24,
          tempC = current.temperature2m,
          apparentTempC = current.apparentTemperature,
          weatherCode = current.weatherCode,
          isDay = isDay,
          rainProbability = currentRainProb,
          rainMm = currentRainMm,
          windSpeedKmh = current.windSpeed10m,
          windGustsKmh = current.windGusts10m,
          windDirectionDeg = current.windDirection10m,
          uvIndex = current.uvIndex,
          isCurrentHour = true,
        )
      } else {
        val code = hourly.weatherCode.getOrNull(idx) ?: current.weatherCode
        val itemIsDay = (hourly.isDay.getOrNull(idx) ?: current.isDay) == 1
        HourlyForecastItem(
          isoTime = iso,
          hourLabel = String.format(Locale.US, "%02d:00", hour24),
          hour24 = hour24,
          tempC = hourly.temperature2m.getOrNull(idx) ?: current.temperature2m,
          apparentTempC = hourly.apparentTemperature.getOrNull(idx) ?: current.apparentTemperature,
          weatherCode = code,
          isDay = itemIsDay,
          rainProbability = hourly.precipitationProbability.getOrNull(idx) ?: 0,
          rainMm = hourly.precipitation.getOrNull(idx) ?: 0.0,
          windSpeedKmh = hourly.windSpeed10m.getOrNull(idx) ?: current.windSpeed10m,
          windGustsKmh = hourly.windGusts10m.getOrNull(idx) ?: current.windGusts10m,
          windDirectionDeg = hourly.windDirection10m.getOrNull(idx) ?: current.windDirection10m,
          uvIndex = hourly.uvIndex.getOrNull(idx) ?: 0.0,
          isCurrentHour = false,
        )
      }
    }

    val daily10 = daily.time.indices.take(10).map { idx ->
      val dateIso = daily.time[idx]
      val rainProbMax = daily.precipitationProbabilityMax.getOrNull(idx) ?: 0
      val rawCode = daily.weatherCode.getOrNull(idx) ?: current.weatherCode
      val dominantCode = resolveDominantDailyCode(
        dateIso = dateIso,
        rawDailyCode = rawCode,
        rainProbMax = rainProbMax,
        hourly = hourly,
      )
      DailyForecastItem(
        isoDate = dateIso,
        dayLabel = formatDayLabelEs(dateIso, idx),
        weatherCode = dominantCode,
        rainProbabilityMax = rainProbMax,
        tempMaxC = daily.temperature2mMax.getOrNull(idx) ?: current.temperature2m,
        tempMinC = daily.temperature2mMin.getOrNull(idx) ?: current.temperature2m,
        sunriseIso = daily.sunrise.getOrNull(idx).orEmpty(),
        sunsetIso = daily.sunset.getOrNull(idx).orEmpty(),
        uvIndexMax = daily.uvIndexMax.getOrNull(idx) ?: current.uvIndex,
      )
    }

    val todaySunriseIso = daily10.firstOrNull()?.sunriseIso.orEmpty()
    val todaySunsetIso = daily10.firstOrNull()?.sunsetIso.orEmpty()

    return WeatherSnapshot(
      cityName = location.cityName,
      citySubtitle = location.citySubtitle,
      latitude = location.latitude,
      longitude = location.longitude,
      isCurrentLocation = location.isCurrentLocation,
      currentTempC = current.temperature2m,
      apparentTempC = current.apparentTemperature,
      weatherCode = current.weatherCode,
      isDay = isDay,
      conditionKind = WeatherCodeMapper.toConditionKind(current.weatherCode, isDay),
      conditionLabelEs = WeatherCodeMapper.toSpanishLabel(current.weatherCode, isDay),
      todayMaxC = daily10.firstOrNull()?.tempMaxC ?: current.temperature2m,
      todayMinC = daily10.firstOrNull()?.tempMinC ?: current.temperature2m,
      rainProbCurrent = currentRainProb,
      rainMmCurrent = currentRainMm,
      windSpeedKmh = current.windSpeed10m,
      windGustsKmh = current.windGusts10m,
      windDirectionDeg = current.windDirection10m,
      uvIndex = current.uvIndex,
      humidityPercent = current.relativeHumidity2m,
      pressureHpa = current.pressureMsl,
      visibilityKm = (current.visibility / 1000.0).coerceAtLeast(0.1),
      sunriseLabel = formatClockFromIso(todaySunriseIso, "06:30"),
      sunsetLabel = formatClockFromIso(todaySunsetIso, "18:30"),
      sunriseMinutes = parseTimeMinutes(todaySunriseIso, 6 * 60 + 30),
      sunsetMinutes = parseTimeMinutes(todaySunsetIso, 18 * 60 + 30),
      currentMinutes = currentMinutes,
      hourly24 = hourly24,
      daily10 = daily10,
      fetchedAtMillis = System.currentTimeMillis(),
      utcOffsetSeconds = utcOffsetSeconds,
    )
  }

  companion object {
    const val RAIN_ICON_THRESHOLD_PERCENT = 40
  }

  private fun parseTimeMinutes(iso: String, fallbackMinutes: Int = 12 * 60): Int {
    val timePart = iso.substringAfter("T", "")
    if (timePart.length < 5) return fallbackMinutes
    val h = timePart.substring(0, 2).toIntOrNull() ?: return fallbackMinutes
    val m = timePart.substring(3, 5).toIntOrNull() ?: return fallbackMinutes
    return h * 60 + m
  }

  private fun formatClockFromIso(iso: String, fallback: String): String {
    val timePart = iso.substringAfter("T", "")
    return if (timePart.length >= 5) timePart.take(5) else fallback
  }

  private fun formatDayLabelEs(dateIso: String, index: Int): String {
    if (index == 0) return "Hoy"
    if (index == 1) return "Mañana"
    return try {
      val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
      val date = parser.parse(dateIso) ?: return dateIso
      val cal = Calendar.getInstance().apply { time = date }
      when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.MONDAY -> "Lun"
        Calendar.TUESDAY -> "Mar"
        Calendar.WEDNESDAY -> "Mié"
        Calendar.THURSDAY -> "Jue"
        Calendar.FRIDAY -> "Vie"
        Calendar.SATURDAY -> "Sáb"
        Calendar.SUNDAY -> "Dom"
        else -> dateIso.takeLast(5)
      }
    } catch (_: Throwable) {
      dateIso.takeLast(5)
    }
  }
}
