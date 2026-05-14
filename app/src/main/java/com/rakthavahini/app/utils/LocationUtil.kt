package com.rakthavahini.app.utils

import kotlin.math.*

object LocationUtil {
    private const val EARTH_RADIUS_KM = 6371.0

    fun calculateDistanceInKm(
        seekerLat: Double, seekerLon: Double,
        donorLat: Double, donorLon: Double
    ): Double {
        val dLat = Math.toRadians(donorLat - seekerLat)
        val dLon = Math.toRadians(donorLon - seekerLon)
        val originLat = Math.toRadians(seekerLat)
        val destinationLat = Math.toRadians(donorLat)

        val a = sin(dLat / 2).pow(2) +
                cos(originLat) * cos(destinationLat) *
                sin(dLon / 2).pow(2)
        val c = 2 * asin(sqrt(a))
        return EARTH_RADIUS_KM * c
    }
}
