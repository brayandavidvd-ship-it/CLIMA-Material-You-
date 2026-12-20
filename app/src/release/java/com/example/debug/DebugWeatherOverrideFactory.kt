package com.example.debug

object DebugWeatherOverrideFactory {
  fun create(): DebugWeatherOverrideProvider = SharedWeatherOverrideProvider(isAvailable = false)
}
