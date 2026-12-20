package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.http.GET
import retrofit2.http.Query

interface OpenMeteoForecastApi {
  @GET("v1/forecast")
  suspend fun getForecast(
    @Query("latitude") latitude: Double,
    @Query("longitude") longitude: Double,
    @Query("current")
    current: String =
      "temperature_2m,apparent_temperature,is_day,precipitation,rain,weather_code,pressure_msl,wind_speed_10m,wind_direction_10m,wind_gusts_10m,relative_humidity_2m,uv_index,visibility",
    @Query("hourly")
    hourly: String =
      "temperature_2m,apparent_temperature,precipitation_probability,precipitation,weather_code,wind_speed_10m,wind_direction_10m,wind_gusts_10m,uv_index,is_day",
    @Query("daily")
    daily: String =
      "weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,uv_index_max,precipitation_probability_max",
    @Query("forecast_days") forecastDays: Int = 10,
    @Query("timezone") timezone: String = "auto",
  ): OpenMeteoForecastResponse
}

interface OpenMeteoGeocodingApi {
  @GET("v1/search")
  suspend fun searchCities(
    @Query("name") query: String,
    @Query("count") count: Int = 10,
    @Query("language") language: String = "es",
    @Query("format") format: String = "json",
  ): OpenMeteoGeocodingResponse
}

@JsonClass(generateAdapter = true)
data class OpenMeteoForecastResponse(
  @Json(name = "utc_offset_seconds") val utcOffsetSeconds: Int = 0,
  val current: CurrentBlock? = null,
  val hourly: HourlyBlock? = null,
  val daily: DailyBlock? = null,
)

@JsonClass(generateAdapter = true)
data class CurrentBlock(
  val time: String? = null,
  @Json(name = "temperature_2m") val temperature2m: Double = 0.0,
  @Json(name = "apparent_temperature") val apparentTemperature: Double = 0.0,
  @Json(name = "is_day") val isDay: Int = 1,
  val precipitation: Double = 0.0,
  val rain: Double = 0.0,
  @Json(name = "weather_code") val weatherCode: Int = 0,
  @Json(name = "pressure_msl") val pressureMsl: Double = 1013.0,
  @Json(name = "wind_speed_10m") val windSpeed10m: Double = 0.0,
  @Json(name = "wind_direction_10m") val windDirection10m: Int = 0,
  @Json(name = "wind_gusts_10m") val windGusts10m: Double = 0.0,
  @Json(name = "relative_humidity_2m") val relativeHumidity2m: Int = 50,
  @Json(name = "uv_index") val uvIndex: Double = 0.0,
  val visibility: Double = 10000.0,
)

@JsonClass(generateAdapter = true)
data class HourlyBlock(
  val time: List<String> = emptyList(),
  @Json(name = "temperature_2m") val temperature2m: List<Double?> = emptyList(),
  @Json(name = "apparent_temperature") val apparentTemperature: List<Double?> = emptyList(),
  @Json(name = "precipitation_probability") val precipitationProbability: List<Int?> = emptyList(),
  val precipitation: List<Double?> = emptyList(),
  @Json(name = "weather_code") val weatherCode: List<Int?> = emptyList(),
  @Json(name = "wind_speed_10m") val windSpeed10m: List<Double?> = emptyList(),
  @Json(name = "wind_direction_10m") val windDirection10m: List<Int?> = emptyList(),
  @Json(name = "wind_gusts_10m") val windGusts10m: List<Double?> = emptyList(),
  @Json(name = "uv_index") val uvIndex: List<Double?> = emptyList(),
  @Json(name = "is_day") val isDay: List<Int?> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class DailyBlock(
  val time: List<String> = emptyList(),
  @Json(name = "weather_code") val weatherCode: List<Int?> = emptyList(),
  @Json(name = "temperature_2m_max") val temperature2mMax: List<Double?> = emptyList(),
  @Json(name = "temperature_2m_min") val temperature2mMin: List<Double?> = emptyList(),
  val sunrise: List<String?> = emptyList(),
  val sunset: List<String?> = emptyList(),
  @Json(name = "uv_index_max") val uvIndexMax: List<Double?> = emptyList(),
  @Json(name = "precipitation_probability_max") val precipitationProbabilityMax: List<Int?> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class OpenMeteoGeocodingResponse(
  val results: List<GeocodingResultItem>? = null,
)

@JsonClass(generateAdapter = true)
data class GeocodingResultItem(
  val name: String = "",
  val admin1: String? = null,
  val country: String? = null,
  val latitude: Double = 0.0,
  val longitude: Double = 0.0,
)
