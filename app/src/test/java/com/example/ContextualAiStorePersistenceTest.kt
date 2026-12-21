package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.ContextualAiStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ContextualAiStorePersistenceTest {

  @Test
  fun putPersistsToSharedPreferencesAndRejectsIncompleteResponses() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val store = ContextualAiStore.getInstance(context)
    store.clear()

    store.put(
      queryId = "widget_UV",
      dataFingerprint = "fp_4.8",
      text = "Usa protector solar SPF 50.",
      finishReason = "MAX_TOKENS",
    )
    assertNull(store.get("widget_UV", "fp_4.8"))

    store.put(
      queryId = "widget_UV",
      dataFingerprint = "fp_4.8",
      text = "Usa protector solar SPF 50 y gorra.",
      finishReason = "STOP",
    )
    val saved = store.get("widget_UV", "fp_4.8")
    assertNotNull(saved)
    assertEquals("Usa protector solar SPF 50 y gorra.", saved?.text)

    val prefs = context.getSharedPreferences(ContextualAiStore.PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(ContextualAiStore.KEY_ENTRIES_V3, null)
    assertNotNull(raw)
    assertTrue(raw!!.contains("Usa protector solar SPF 50 y gorra."))

    // Clear instance via reflection to simulate process restart reading synchronously from disk
    val field = ContextualAiStore::class.java.getDeclaredField("instance")
    field.isAccessible = true
    field.set(null, null)

    val reloadedStore = ContextualAiStore.getInstance(context)
    val reloaded = reloadedStore.get("widget_UV", "fp_4.8")
    assertNotNull(reloaded)
    assertEquals("Usa protector solar SPF 50 y gorra.", reloaded?.text)

    reloadedStore.clear()
    assertNull(prefs.getString(ContextualAiStore.KEY_ENTRIES_V3, null))
  }
}
