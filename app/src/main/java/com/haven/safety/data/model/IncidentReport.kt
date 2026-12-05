package com.haven.safety.data.model

enum class IncidentCategory(val displayName: String, val severity: Int) {
    POOR_LIGHTING("Poor Street Lighting", 1),
    DESERTED_AREA("Deserted / Isolated Zone", 2),
    STREET_HARASSMENT("Harassment Hotspot", 3),
    SUSPICIOUS_ACTIVITY("Suspicious Activity", 2),
    SAFE_HAVEN("Verified Safe Spot (24/7)", 0)
}

data class IncidentReport(
    val id: String,
    val title: String,
    val description: String,
    val category: IncidentCategory,
    val latitude: Double,
    val longitude: Double,
    val reportedAt: Long,
    val verificationCount: Int = 1
)
