package com.rakthavahini.app.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "donors")
data class Donor(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String = "",
    val bloodGroup: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val lastDonationDate: String? = null, // Store as ISO-8601 string (e.g. "2023-10-27")
    val isReadyToDonate: Boolean = false,
    val phoneNumber: String = "",
    val balance: Double = 0.0
)
