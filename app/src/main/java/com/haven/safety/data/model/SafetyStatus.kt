package com.haven.safety.data.model

sealed interface SosState {
    data object Idle : SosState
    data class CountingDown(val secondsRemaining: Int) : SosState
    data class Active(
        val triggeredAt: Long,
        val latitude: Double,
        val longitude: Double,
        val batteryPercentage: Int,
        val isAudioRecording: Boolean,
        val smsSentCount: Int
    ) : SosState
}

data class CurrentLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Long
)
