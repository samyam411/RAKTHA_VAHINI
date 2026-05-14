package com.rakthavahini.app.data.local

import androidx.room.Dao
import androidx.room.Query
import com.rakthavahini.app.data.model.Donor

@Dao
interface DonorDao {
    @Query("SELECT * FROM donors WHERE bloodGroup = :bloodGroup AND isReadyToDonate = 1")
    suspend fun getAvailableDonorsByBloodGroup(bloodGroup: String): List<Donor>
}
