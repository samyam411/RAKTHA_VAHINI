package com.rakthavahini.app.ui.adapter

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.rakthavahini.app.R
import com.rakthavahini.app.data.model.Donor
import com.rakthavahini.app.utils.EligibilityUtil
import com.rakthavahini.app.utils.LocationUtil

class DonorAdapter(
    private var donors: List<Donor>,
    private var userLat: Double? = null,
    private var userLon: Double? = null,
    private val onCallClicked: (String) -> Unit
) : RecyclerView.Adapter<DonorAdapter.DonorViewHolder>() {

    class DonorViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tvName)
        val tvBloodGroup: TextView = view.findViewById(R.id.tvBloodGroup)
        val tvDistance: TextView = view.findViewById(R.id.tvDistance)
        val tvEligibility: TextView = view.findViewById(R.id.tvEligibility)
        val btnCall: MaterialButton = view.findViewById(R.id.btnCall)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DonorViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_donor, parent, false)
        return DonorViewHolder(view)
    }

    override fun onBindViewHolder(holder: DonorViewHolder, position: Int) {
        val donor = donors[position]
        
        holder.tvName.text = donor.name
        holder.tvBloodGroup.text = donor.bloodGroup
        
        // Show distance if user location is available
        if (userLat != null && userLon != null) {
            val distance = LocationUtil.calculateDistanceInKm(
                userLat!!, userLon!!, donor.latitude, donor.longitude
            )
            holder.tvDistance.text = holder.itemView.context.getString(R.string.distance_format, distance)
            if (distance <= 10.0) holder.tvDistance.append(" " + holder.itemView.context.getString(R.string.nearby))
        } else {
            holder.tvDistance.text = holder.itemView.context.getString(R.string.distance_unknown)
        }

        // Eligibility Logic
        val isEligible = EligibilityUtil.isEligibleToDonate(donor.lastDonationDate)
        val nextDate = EligibilityUtil.getNextEligibleDate(donor.lastDonationDate)

        if (isEligible) {
            holder.tvEligibility.text = holder.itemView.context.getString(R.string.eligible)
            holder.tvEligibility.setTextColor(Color.parseColor("#2A9D8F")) // Success Green
        } else {
            holder.tvEligibility.text = holder.itemView.context.getString(R.string.eligible_after, nextDate)
            holder.tvEligibility.setTextColor(Color.parseColor("#E63946")) // Error Red
        }

        if (donor.lastDonationDate == null) {
            holder.tvEligibility.text = holder.itemView.context.getString(R.string.never_donated)
            holder.tvEligibility.setTextColor(Color.parseColor("#457B9D")) // Accent Blue
        }

        holder.btnCall.setOnClickListener {
            onCallClicked(donor.phoneNumber)
        }
    }

    override fun getItemCount(): Int = donors.size

    fun updateData(newDonors: List<Donor>, lat: Double? = null, lon: Double? = null) {
        this.donors = newDonors
        this.userLat = lat
        this.userLon = lon
        notifyDataSetChanged() 
    }
}
