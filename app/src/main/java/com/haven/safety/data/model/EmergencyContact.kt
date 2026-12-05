package com.haven.safety.data.model

data class EmergencyContact(
    val id: String,
    val name: String,
    val phoneNumber: String,
    val relationship: String = "Contact",
    val isPrimary: Boolean = false,
    val sendSms: Boolean = true
)
