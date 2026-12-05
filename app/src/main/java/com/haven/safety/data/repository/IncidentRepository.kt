package com.haven.safety.data.repository

import com.haven.safety.data.model.IncidentCategory
import com.haven.safety.data.model.IncidentReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class IncidentRepository {

    private val _incidents = MutableStateFlow<List<IncidentReport>>(
        listOf(
            IncidentReport(
                id = "1",
                title = "24/7 Police Assistance Booth",
                description = "Manned police checkpoint with active patrol and emergency beacon.",
                category = IncidentCategory.SAFE_HAVEN,
                latitude = 12.9716,
                longitude = 77.5946,
                reportedAt = System.currentTimeMillis() - 86400000,
                verificationCount = 42
            ),
            IncidentReport(
                id = "2",
                title = "Broken Streetlight & Poor Visibility",
                description = "Streetlights non-functional for past 3 days on pedestrian lane.",
                category = IncidentCategory.POOR_LIGHTING,
                latitude = 12.9730,
                longitude = 77.5960,
                reportedAt = System.currentTimeMillis() - 14400000,
                verificationCount = 18
            ),
            IncidentReport(
                id = "3",
                title = "Deserted Underpass at Night",
                description = "Underpass is completely isolated after 9 PM. Better to take the main road.",
                category = IncidentCategory.DESERTED_AREA,
                latitude = 12.9690,
                longitude = 77.5920,
                reportedAt = System.currentTimeMillis() - 28800000,
                verificationCount = 29
            )
        )
    )
    val incidents: StateFlow<List<IncidentReport>> = _incidents.asStateFlow()

    fun reportIncident(
        title: String,
        description: String,
        category: IncidentCategory,
        latitude: Double,
        longitude: Double
    ) {
        val newIncident = IncidentReport(
            id = UUID.randomUUID().toString(),
            title = title,
            description = description,
            category = category,
            latitude = latitude,
            longitude = longitude,
            reportedAt = System.currentTimeMillis(),
            verificationCount = 1
        )
        _incidents.value = listOf(newIncident) + _incidents.value
    }
}
