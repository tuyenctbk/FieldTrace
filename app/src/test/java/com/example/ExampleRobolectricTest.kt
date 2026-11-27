package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.sensor.EmfWidgetProvider
import com.example.sensor.EmfWidgetUpdateWorker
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
        assertEquals("FieldTrace", appName)
    }

    @Test
    fun `widget records last captured EMF reading and formats Quick Scan strings`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        EmfWidgetProvider.recordCapturedEmfReading(
            context = context,
            lastEmfUt = 64.5f,
            peakEmfUt = 92.3f,
            timestampMs = 1700000000000L
        )

        val prefs = context.getSharedPreferences(EmfWidgetUpdateWorker.PREFS_NAME, Context.MODE_PRIVATE)
        assertEquals(64.5f, prefs.getFloat(EmfWidgetUpdateWorker.KEY_LAST_EMF, 0f), 0.01f)
        assertEquals(92.3f, prefs.getFloat(EmfWidgetUpdateWorker.KEY_PEAK_EMF, 0f), 0.01f)
        assertEquals(1700000000000L, prefs.getLong(EmfWidgetUpdateWorker.KEY_LAST_TIMESTAMP, 0L))

        val quickScanText = context.getString(R.string.widget_quick_scan)
        val lastReadingLabel = context.getString(R.string.widget_last_reading)
        assertTrue(quickScanText.isNotBlank())
        assertTrue(lastReadingLabel.isNotBlank())
    }
}
