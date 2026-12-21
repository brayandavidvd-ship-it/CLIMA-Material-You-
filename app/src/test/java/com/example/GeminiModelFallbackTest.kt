package com.example

import com.example.data.remote.GeminiAdvisorRepository
import com.example.data.remote.GeminiAdvisorRepository.ShortTextResult
import com.example.model.AppSettings
import com.example.model.GeminiModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiModelFallbackTest {

  @Test
  fun defaultModelIsFlashLiteAndFallbackSwapsBetweenModels() {
    assertEquals(GeminiModel.FLASH_LITE, AppSettings().geminiModel)
    assertEquals("gemini-3.5-flash-lite", GeminiModel.FLASH_LITE.modelId)
    assertEquals("gemini-3-flash-preview", GeminiModel.FLASH.modelId)
    assertEquals(GeminiModel.FLASH, GeminiModel.FLASH_LITE.fallback)
    assertEquals(GeminiModel.FLASH_LITE, GeminiModel.FLASH.fallback)
  }

  @Test
  fun flashLiteOmitsDeprecatedSamplingAndThinkingConfig() {
    val liteConfig = GeminiAdvisorRepository.buildGenerationConfig(
      model = GeminiModel.FLASH_LITE,
      maxOutputTokens = 1024,
      responseMimeType = "application/json",
      legacyTemperature = 0.4,
      includeLegacyThinkingBudget = true,
    )
    assertEquals(1024, liteConfig.getInt("maxOutputTokens"))
    assertEquals("application/json", liteConfig.getString("responseMimeType"))
    assertFalse(liteConfig.has("temperature"))
    assertFalse(liteConfig.has("top_p"))
    assertFalse(liteConfig.has("topP"))
    assertFalse(liteConfig.has("top_k"))
    assertFalse(liteConfig.has("topK"))
    assertFalse(liteConfig.has("thinkingConfig"))

    val flashConfig = GeminiAdvisorRepository.buildGenerationConfig(
      model = GeminiModel.FLASH,
      maxOutputTokens = 1024,
      legacyTemperature = 0.35,
      includeLegacyThinkingBudget = true,
    )
    assertEquals(0.35, flashConfig.getDouble("temperature"), 0.001)
    assertTrue(flashConfig.has("thinkingConfig"))
  }

  @Test
  fun quotaDetectionCovers429AndResourceExhausted() {
    assertTrue(GeminiAdvisorRepository.isQuotaOrRateLimit(429, ""))
    assertTrue(GeminiAdvisorRepository.isQuotaOrRateLimit(503, """{"error":{"status":"RESOURCE_EXHAUSTED"}}"""))
    assertFalse(GeminiAdvisorRepository.isQuotaOrRateLimit(500, "internal error"))
    assertFalse(GeminiAdvisorRepository.isQuotaOrRateLimit(401, "unauthorized"))
  }

  @Test
  fun silentFallbackRetriesOnQuotaAndReturnsQuotaOnlyWhenBothFail() = runBlocking {
    val callsSuccess = mutableListOf<GeminiModel>()
    val resSuccess = GeminiAdvisorRepository.runWithSilentFallback<ShortTextResult>(
      preferredModel = GeminiModel.FLASH_LITE,
      shouldFallback = { it is ShortTextResult.QuotaExceeded || it is ShortTextResult.TransientError },
      isQuota = { it is ShortTextResult.QuotaExceeded },
      nonQuotaFailure = { ShortTextResult.TransientError },
    ) { model ->
      callsSuccess += model
      if (model == GeminiModel.FLASH_LITE) {
        ShortTextResult.QuotaExceeded
      } else {
        ShortTextResult.Success("Consejo listo")
      }
    }
    assertEquals(listOf(GeminiModel.FLASH_LITE, GeminiModel.FLASH), callsSuccess)
    assertTrue(resSuccess is ShortTextResult.Success)
    assertEquals("Consejo listo", (resSuccess as ShortTextResult.Success).text)

    val callsBothQuota = mutableListOf<GeminiModel>()
    val resBothQuota = GeminiAdvisorRepository.runWithSilentFallback<ShortTextResult>(
      preferredModel = GeminiModel.FLASH,
      shouldFallback = { it is ShortTextResult.QuotaExceeded || it is ShortTextResult.TransientError },
      isQuota = { it is ShortTextResult.QuotaExceeded },
      nonQuotaFailure = { ShortTextResult.TransientError },
    ) { model ->
      callsBothQuota += model
      ShortTextResult.QuotaExceeded
    }
    assertEquals(listOf(GeminiModel.FLASH, GeminiModel.FLASH_LITE), callsBothQuota)
    assertEquals(ShortTextResult.QuotaExceeded, resBothQuota)

    val resMixed = GeminiAdvisorRepository.runWithSilentFallback<ShortTextResult>(
      preferredModel = GeminiModel.FLASH_LITE,
      shouldFallback = { it is ShortTextResult.QuotaExceeded || it is ShortTextResult.TransientError },
      isQuota = { it is ShortTextResult.QuotaExceeded },
      nonQuotaFailure = { ShortTextResult.TransientError },
    ) { model ->
      if (model == GeminiModel.FLASH_LITE) ShortTextResult.TransientError else ShortTextResult.QuotaExceeded
    }
    assertEquals(ShortTextResult.TransientError, resMixed)

    val callsAuth = mutableListOf<GeminiModel>()
    val resAuth = GeminiAdvisorRepository.runWithSilentFallback<ShortTextResult>(
      preferredModel = GeminiModel.FLASH_LITE,
      shouldFallback = { it is ShortTextResult.QuotaExceeded || it is ShortTextResult.TransientError },
      isQuota = { it is ShortTextResult.QuotaExceeded },
      nonQuotaFailure = { ShortTextResult.TransientError },
    ) { model ->
      callsAuth += model
      ShortTextResult.InvalidOrAuthError
    }
    assertEquals(listOf(GeminiModel.FLASH_LITE), callsAuth)
    assertEquals(ShortTextResult.InvalidOrAuthError, resAuth)
  }
}
