package com.haven.safety.data.model

data class JourneySession(
    val id: String,
    val destination: String,
    val durationMinutes: Int,
    val totalSeconds: Int,
    val secondsRemaining: Int,
    val safetyPin: String,
    val startTime: Long = System.currentTimeMillis(),
    val isGracePeriodActive: Boolean = false,
    val graceSecondsRemaining: Int = 30
)

data class CloudEvidenceItem(
    val id: String,
    val fileName: String,
    val localPath: String,
    val fileSizeBytes: Long,
    val durationSeconds: Int,
    val recordedAt: Long,
    val isUploaded: Boolean = false,
    val uploadProgress: Float = 0f,
    val cloudDownloadUrl: String? = null
)
