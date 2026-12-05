package com.haven.safety.data.model

data class SosSettings(
    val delaySeconds: Int = 5,
    val playCountdownSound: Boolean = true,
    val enableShakeTrigger: Boolean = true,
    val customMessageNote: String = ""
)
