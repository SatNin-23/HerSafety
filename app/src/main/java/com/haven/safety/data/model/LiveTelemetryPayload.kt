package com.haven.safety.data.model

import org.json.JSONObject

data class LiveTelemetryPayload(
    val sessionId: String = "HAVEN-LIVE",
    val timestamp: Long = System.currentTimeMillis(),
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float = 5.0f,
    val battery: Int = 100,
    val sosActive: Boolean = false,
    val status: String = "STANDBY",
    val destination: String? = null,
    val secondsRemaining: Int? = null,
    val latestEvidenceUrl: String? = null
) {
    fun toJson(): String {
        val obj = JSONObject()
        obj.put("sessionId", sessionId)
        obj.put("timestamp", timestamp)
        obj.put("latitude", latitude)
        obj.put("longitude", longitude)
        obj.put("accuracy", accuracy.toDouble())
        obj.put("battery", battery)
        obj.put("sosActive", sosActive)
        obj.put("status", status)
        if (destination != null) obj.put("destination", destination)
        if (secondsRemaining != null) obj.put("secondsRemaining", secondsRemaining)
        if (latestEvidenceUrl != null) obj.put("latestEvidenceUrl", latestEvidenceUrl)
        return obj.toString()
    }

    companion object {
        fun fromJson(jsonStr: String): LiveTelemetryPayload? {
            return try {
                val obj = JSONObject(jsonStr)
                LiveTelemetryPayload(
                    sessionId = obj.optString("sessionId", "HAVEN-LIVE"),
                    timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                    latitude = obj.optDouble("latitude", 0.0),
                    longitude = obj.optDouble("longitude", 0.0),
                    accuracy = obj.optDouble("accuracy", 5.0).toFloat(),
                    battery = obj.optInt("battery", 100),
                    sosActive = obj.optBoolean("sosActive", false),
                    status = obj.optString("status", "STANDBY"),
                    destination = if (obj.has("destination")) obj.optString("destination") else null,
                    secondsRemaining = if (obj.has("secondsRemaining")) obj.optInt("secondsRemaining") else null,
                    latestEvidenceUrl = if (obj.has("latestEvidenceUrl")) obj.optString("latestEvidenceUrl") else null
                )
            } catch (e: Exception) {
                null
            }
        }
    }
}
