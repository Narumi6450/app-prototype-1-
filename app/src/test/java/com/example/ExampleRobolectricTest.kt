package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.AqiCategory
import com.example.service.NotificationArtworkRenderer
import com.example.model.NotificationDisplayMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("AirPulse", appName)
  }

  @Test
  fun `aqi category maps pm25 thresholds accurately`() {
    assertEquals(AqiCategory.GOOD, AqiCategory.fromPm25(12.0))
    assertEquals(AqiCategory.MODERATE, AqiCategory.fromPm25(20.0))
    assertEquals(AqiCategory.SENSITIVE, AqiCategory.fromPm25(32.0))
    assertEquals(AqiCategory.UNHEALTHY, AqiCategory.fromPm25(55.0))
    assertEquals(AqiCategory.VERY_UNHEALTHY, AqiCategory.fromPm25(110.0))
    assertEquals(AqiCategory.HAZARDOUS, AqiCategory.fromPm25(210.0))
  }

  @Test
  fun `notification artwork bitmap renders expected dimensions`() {
    val bitmap =
      NotificationArtworkRenderer.renderArtwork(
        snapshot = null,
        mode = NotificationDisplayMode.AIR_QUALITY,
        isPaused = false,
      )
    assertTrue(bitmap.width == 320 && bitmap.height == 320)
  }
}
