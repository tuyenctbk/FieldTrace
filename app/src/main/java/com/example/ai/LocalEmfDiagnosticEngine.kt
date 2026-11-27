package com.example.ai

import android.hardware.SensorManager
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Tier 3 — Zero-Cost On-Device Deterministic EMF Diagnostic Engine.
 * Works completely offline and consumes 0 cloud tokens, combining live 3-axis vector geometry,
 * waveform variance, NOAA SWPC Kp-index space weather, and OpenCelliD RF tower proximity.
 */
object LocalEmfDiagnosticEngine {

    fun diagnose(input: EmfDiagnosticInput): EmfDiagnosticReport {
        val mag = input.emfMagnitudeUt
        val absX = abs(input.emfX)
        val absY = abs(input.emfY)
        val absZ = abs(input.emfZ)
        val sumAxis = (absX + absY + absZ).coerceAtLeast(0.01f)
        val maxAxis = max(absX, max(absY, absZ))
        val axisDominance = maxAxis / sumAxis
        val dominantAxisLabel = when (maxAxis) {
            absX -> "X-axis (lateral)"
            absY -> "Y-axis (longitudinal)"
            else -> "Z-axis (perpendicular)"
        }

        val kp: Float? = input.spaceWeather?.kpIndex
        val stormLevel = input.spaceWeather?.stormCategory ?: "G0"
        val towerCount = input.rfSummary?.nearbyTowers?.size ?: 0
        val nearestDist = input.rfSummary?.nearestTowerDistanceM ?: Int.MAX_VALUE

        val isHighVariance = input.varianceUt >= 12f
        val isOverThreshold = mag >= input.warningThresholdUt

        val (probableSource, confidence, riskLevel, summary) = when {
            mag >= 150f && isHighVariance -> Quad(
                "High-Current AC Load / Breaker Panel or Transformer",
                86,
                EmfRiskLevel.HIGH,
                String.format(
                    Locale.US,
                    "Strong fluctuating magnetic flux (%.1f µT, variance %.1f µT) strongly indicates active 50/60 Hz AC current in heavy wiring, a breaker panel, or a power supply.",
                    mag,
                    input.varianceUt
                )
            )
            mag >= 120f && !isHighVariance -> Quad(
                "Permanent Magnet, Speaker Driver, or Ferromagnetic Mass",
                88,
                EmfRiskLevel.ELEVATED,
                String.format(
                    Locale.US,
                    "High steady DC field (%.1f µT, low variance %.1f µT) dominated along the %s points to a static permanent magnet, motor housing, or magnetized steel stud.",
                    mag,
                    input.varianceUt,
                    dominantAxisLabel
                )
            )
            isOverThreshold && axisDominance >= 0.62f -> Quad(
                "Concealed Wall Wiring or Localized Electronic Appliance",
                79,
                EmfRiskLevel.ELEVATED,
                String.format(
                    Locale.US,
                    "Directional spike (%.1f µT, %.0f%% concentrated on %s) exceeds your %.0f µT alert threshold, typical of a live conduit, laptop brick, or inductive charger.",
                    mag,
                    axisDominance * 100f,
                    dominantAxisLabel,
                    input.warningThresholdUt
                )
            )
            isOverThreshold -> Quad(
                "Elevated Multi-Axis Magnetic Field Source",
                81,
                EmfRiskLevel.ELEVATED,
                String.format(
                    Locale.US,
                    "Measured flux (%.1f µT, variance %.1f µT) exceeds your %.0f µT alert threshold across multiple axes, indicating a nearby powered device, wiring bundle, or ferromagnetic structure.",
                    mag,
                    input.varianceUt,
                    input.warningThresholdUt
                )
            )
            mag >= 65f -> Quad(
                "Mild Ambient Electronic / Structural Field",
                76,
                EmfRiskLevel.MODERATE,
                String.format(
                    Locale.US,
                    "Moderately elevated flux (%.1f µT vs ~45 µT Earth baseline). Likely caused by nearby consumer electronics, steel framing, or moderate AC load.",
                    mag
                )
            )
            else -> Quad(
                "Normal Earth Geomagnetic Background",
                91,
                EmfRiskLevel.LOW,
                String.format(
                    Locale.US,
                    "Measured field (%.1f µT) sits comfortably within Earth's natural geomagnetic range (25–65 µT) with stable vector distribution.",
                    mag
                )
            )
        }

        val spaceWeatherCorrelation = when {
            kp == null ->
                "NOAA SWPC space weather telemetry unavailable offline; local spike diagnosis relies on magnetometer vectors."
            kp >= 5.0f -> String.format(
                Locale.US,
                "NOAA SWPC Kp %.1f (%s): Active geomagnetic storm conditions can introduce subtle global baseline drift (~0.1–1 µT), though local spikes >80 µT remain man-made.",
                kp,
                stormLevel
            )
            kp >= 4.0f -> String.format(
                Locale.US,
                "NOAA SWPC Kp %.1f (%s): Unsettled geomagnetic field; minimal direct impact on indoor microtesla readings.",
                kp,
                stormLevel
            )
            else -> String.format(
                Locale.US,
                "NOAA SWPC Kp %.1f (%s): Quiet solar-geomagnetic background—any spikes above 65 µT are strictly localized sources.",
                kp,
                stormLevel
            )
        }

        val rfCorrelation = when {
            towerCount > 0 && nearestDist <= 300 ->
                "OpenCelliD detects $towerCount RF site(s) nearby (closest ~${nearestDist}m). Cellular RF is high-frequency EM radiation; phone magnetometers measure low-frequency/DC magnetic fields, so inspect nearby power cabinets or antennas."
            towerCount > 0 ->
                "OpenCelliD reports $towerCount cellular tower(s) in area (closest ~${nearestDist}m). Distance makes direct magnetic coupling negligible."
            else ->
                "No nearby OpenCelliD cellular tower telemetry locked; correlation limited to local magnetometer vectors."
        }

        val recommendations = buildList {
            if (input.sensorAccuracy < SensorManager.SENSOR_STATUS_ACCURACY_HIGH) {
                add("Perform a quick Figure-8 calibration to remove hard-iron bias and boost precision.")
            }
            if (isOverThreshold) {
                add("Step back 30–50 cm and check if field drops by ~1/r² (confirms a compact point source vs long cable run).")
                add("Switch off the suspected appliance or breaker briefly to confirm active AC current.")
            } else {
                add("Sweep slowly in Heatmap Grid mode to map subtle spatial gradients around outlets or walls.")
            }
            if (input.photoEvidence != null) {
                add("Photo attached locally—run Cloud AI when credits refresh for visual object & panel recognition.")
            }
        }

        return EmfDiagnosticReport(
            probableSource = probableSource,
            confidencePercent = confidence,
            riskLevel = riskLevel,
            summary = summary,
            recommendations = recommendations,
            spaceWeatherCorrelation = spaceWeatherCorrelation,
            rfInfrastructureCorrelation = rfCorrelation,
            tierUsed = DiagnosticTier.TIER_3_LOCAL_RULE_ENGINE,
            modelLabel = AiModelConfig.LOCAL_RULE_ENGINE_ID,
            fromCache = false
        )
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
