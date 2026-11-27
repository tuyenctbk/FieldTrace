package com.example.data

/**
 * Represents a single live magnetic field reading projected onto the 2D spatial heatmap grid.
 * [gridX] and [gridY] are normalized coordinates in [0f, 1f].
 */
data class LiveSpatialEmfSample(
    val gridX: Float,
    val gridY: Float,
    val emfMagnitude: Float,
    val emfX: Float,
    val emfY: Float,
    val emfZ: Float,
    val timestamp: Long
)
