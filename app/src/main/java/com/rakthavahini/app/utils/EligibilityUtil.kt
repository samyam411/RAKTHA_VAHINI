package com.rakthavahini.app.utils

import java.time.LocalDate
import java.time.temporal.ChronoUnit

object EligibilityUtil {
    fun isEligibleToDonate(lastDonationDateString: String?): Boolean {
        if (lastDonationDateString == null) return true
        return try {
            val lastDonationDate = LocalDate.parse(lastDonationDateString)
            val currentDate = LocalDate.now()
            val daysSinceLastDonation = ChronoUnit.DAYS.between(lastDonationDate, currentDate)
            daysSinceLastDonation >= 90
        } catch (e: Exception) {
            true
        }
    }

    fun getNextEligibleDate(lastDonationDateString: String?): LocalDate? {
        if (lastDonationDateString == null) return null
        return try {
            LocalDate.parse(lastDonationDateString).plusDays(90)
        } catch (e: Exception) {
            null
        }
    }
}
