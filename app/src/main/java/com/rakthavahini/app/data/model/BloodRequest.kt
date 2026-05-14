package com.rakthavahini.app.data.model

data class BloodRequest(
    val id: String = "",
    val userId: String = "",
    val name: String = "",
    val bloodGroup: String = "",
    val hospital: String = "",
    val phone: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isUrgent: Boolean = true
)
