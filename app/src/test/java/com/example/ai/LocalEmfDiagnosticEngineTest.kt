package com.example.ai

import android.hardware.SensorManager
import com.example.data.EmfUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalEmfDiagnosticEngineTest {

    private fun baseInput(
        mag: Float,
        x: Float = mag / 1.732f,
        y: Float = mag / 1.732f,
        z: Float = mag / 1.732f,
        variance: Float = 2f,
        threshold: Float = 80f,
        accuracy: Int = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    ) = EmfDiagnosticInput(
        emfMagnitudeUt = mag,
        emfX = x,
        emfY = y,
        emfZ = z,
        peakEmfUt = mag,
        avgEmfUt = mag,
        varianceUt = variance,
        warningThresholdUt = threshold,
        sensorAccuracy = accuracy,
        spaceWeather = null,
        rfSummary = null
    )

    @Test
    fun highAcLoadClassifiedAsHighRisk() {
        val report = LocalEmfDiagnosticEngine.diagnose(baseInput(mag = 165f, variance = 18f))
        assertEquals(EmfRiskLevel.HIGH, report.riskLevel)
        assertTrue(report.probableSource.contains("AC", ignoreCase = true))
    }

    @Test
    fun highSteadyFieldClassifiedAsElevatedPermanentMagnet() {
        val report = LocalEmfDiagnosticEngine.diagnose(baseInput(mag = 135f, variance = 1.5f))
        assertEquals(EmfRiskLevel.ELEVATED, report.riskLevel)
        assertTrue(report.probableSource.contains("Magnet", ignoreCase = true))
    }

    @Test
    fun directionalOverThresholdClassifiedAsConcealedWiring() {
        val report = LocalEmfDiagnosticEngine.diagnose(
            baseInput(mag = 95f, x = 90f, y = 10f, z = 10f, threshold = 80f)
        )
        assertEquals(EmfRiskLevel.ELEVATED, report.riskLevel)
        assertTrue(report.probableSource.contains("Wiring", ignoreCase = true))
    }

    @Test
    fun balancedAxesOverThresholdNotMisclassifiedAsNormalEarthBackground() {
        // Previously fell through to "Normal Earth Geomagnetic Background" (LOW) when mag in [threshold, 120) and balanced axes.
        val report = LocalEmfDiagnosticEngine.diagnose(
            baseInput(mag = 95f, x = 55f, y = 55f, z = 55f, threshold = 80f)
        )
        assertEquals(EmfRiskLevel.ELEVATED, report.riskLevel)
        assertTrue(report.probableSource.contains("Elevated", ignoreCase = true))
    }

    @Test
    fun customLowThresholdStillFlagsElevatedRisk() {
        val report = LocalEmfDiagnosticEngine.diagnose(
            baseInput(mag = 62f, x = 35f, y = 35f, z = 35f, threshold = 60f)
        )
        assertEquals(EmfRiskLevel.ELEVATED, report.riskLevel)
    }

    @Test
    fun mildAmbientAboveEarthRangeClassifiedAsModerate() {
        val report = LocalEmfDiagnosticEngine.diagnose(
            baseInput(mag = 72f, threshold = 80f)
        )
        assertEquals(EmfRiskLevel.MODERATE, report.riskLevel)
    }

    @Test
    fun normalEarthBackgroundClassifiedAsLow() {
        val report = LocalEmfDiagnosticEngine.diagnose(
            baseInput(mag = 45f, threshold = 80f)
        )
        assertEquals(EmfRiskLevel.LOW, report.riskLevel)
        assertTrue(report.probableSource.contains("Earth", ignoreCase = true))
    }

    @Test
    fun emfUnitConversionAndFormatting() {
        assertEquals(45.0f, EmfUnit.MICROTESLA.convert(45.0f), 0.001f)
        assertEquals(450.0f, EmfUnit.MILLIGAUSS.convert(45.0f), 0.001f)
        assertEquals("45.0 µT", EmfUnit.MICROTESLA.format(45.0f))
        assertEquals("450.0 mG", EmfUnit.MILLIGAUSS.format(45.0f))
    }
}
