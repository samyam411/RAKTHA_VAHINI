package com.rakthavahini.app.ui.profile

import android.app.DatePickerDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.rakthavahini.app.R
import com.rakthavahini.app.data.model.Donor
import com.rakthavahini.app.databinding.ActivityProfileBinding
import com.rakthavahini.app.utils.EligibilityUtil
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.*

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding
    private lateinit var auth: FirebaseAuth
    private lateinit var database: FirebaseDatabase
    private var selectedDate: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        database = FirebaseDatabase.getInstance("https://rakthavahini-aa881-default-rtdb.asia-southeast1.firebasedatabase.app")

        setupBloodGroupDropdown()
        loadUserData()

        binding.btnBack.setOnClickListener {
            finish()
        }

        binding.etLastDonation.setOnClickListener {
            showDatePicker()
        }

        binding.btnSave.setOnClickListener {
            saveChanges()
        }

        binding.btnLogDonation.setOnClickListener {
            logDonationToday()
        }
    }

    private var currentBalance: Double = 0.0

    private fun logDonationToday() {
        val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
        val newBalance = currentBalance + 500.0 // Adding 500 as a reward/payment
        
        binding.progressBar.visibility = View.VISIBLE
        val userId = auth.currentUser?.uid ?: return
        
        database.getReference("donors").child(userId).get().addOnSuccessListener { snapshot ->
            val donor = snapshot.getValue(Donor::class.java) ?: return@addOnSuccessListener
            val updatedDonor = donor.copy(
                lastDonationDate = today,
                balance = newBalance,
                isReadyToDonate = false // Reset readiness
            )

            database.getReference("donors").child(userId).setValue(updatedDonor)
                .addOnSuccessListener {
                    binding.progressBar.visibility = View.GONE
                    currentBalance = newBalance
                    binding.tvBalance.text = String.format(Locale.getDefault(), getString(R.string.currency_format), newBalance)
                    binding.etLastDonation.setText(today)
                    showSuccessDialog()
                }
        }
    }

    private fun showSuccessDialog() {
        val builder = AlertDialog.Builder(this)
        
        builder.setTitle(getString(R.string.donation_logged_title))
        builder.setMessage(getString(R.string.donation_logged_message))
        
        builder.setPositiveButton(getString(R.string.btn_ok), null)
        val dialog = builder.create()
        dialog.show()
    }

    private fun setupBloodGroupDropdown() {
        val bloodGroups = arrayOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-")
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, bloodGroups)
        binding.actvBloodGroup.setAdapter(adapter)
    }

    private fun loadUserData() {
        val userId = auth.currentUser?.uid ?: return
        binding.progressBar.visibility = View.VISIBLE

        database.getReference("donors").child(userId).get()
            .addOnSuccessListener { snapshot ->
                binding.progressBar.visibility = View.GONE
                val donor = snapshot.getValue(Donor::class.java)
                if (donor != null) {
                    binding.etName.setText(donor.name)
                    binding.etPhone.setText(donor.phoneNumber)
                    binding.actvBloodGroup.setText(donor.bloodGroup, false)
                    binding.switchReady.isChecked = donor.isReadyToDonate
                    
                    // Update switch color based on eligibility
                    val isEligible = EligibilityUtil.isEligibleToDonate(donor.lastDonationDate)
                    if (isEligible) {
                        binding.switchReady.thumbTintList = ColorStateList.valueOf("#4CAF50".toColorInt())
                    } else {
                        binding.switchReady.thumbTintList = ColorStateList.valueOf("#F44336".toColorInt())
                    }

                    selectedDate = donor.lastDonationDate
                    binding.etLastDonation.setText(selectedDate ?: getString(R.string.never))
                    
                    currentBalance = donor.balance
                    binding.tvBalance.text = String.format(Locale.getDefault(), getString(R.string.currency_format), currentBalance)
                }
            }
            .addOnFailureListener {
                binding.progressBar.visibility = View.GONE
                Toast.makeText(this, getString(R.string.failed_load_profile), Toast.LENGTH_SHORT).show()
            }
    }

    private fun showDatePicker() {
        val calendar = Calendar.getInstance()
        val datePicker = DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                val date = LocalDate.of(year, month + 1, dayOfMonth)
                selectedDate = date.format(DateTimeFormatter.ISO_LOCAL_DATE)
                binding.etLastDonation.setText(selectedDate)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
        datePicker.show()
    }

    private fun saveChanges() {
        val userId = auth.currentUser?.uid ?: return
        val name = binding.etName.text.toString().trim()
        val phone = binding.etPhone.text.toString().trim()
        val bloodGroup = binding.actvBloodGroup.text.toString()
        val isReady = binding.switchReady.isChecked

        if (name.isEmpty() || phone.isEmpty() || bloodGroup.isEmpty()) {
            Toast.makeText(this, getString(R.string.fill_all_fields), Toast.LENGTH_SHORT).show()
            return
        }

        binding.progressBar.visibility = View.VISIBLE
        
        // We fetch current location from the existing record to avoid overwriting with 0,0
        database.getReference("donors").child(userId).get().addOnSuccessListener { snapshot ->
            val currentDonor = snapshot.getValue(Donor::class.java)
            val updatedDonor = Donor(
                id = currentDonor?.id ?: 0,
                name = name,
                bloodGroup = bloodGroup,
                latitude = currentDonor?.latitude ?: 0.0,
                longitude = currentDonor?.longitude ?: 0.0,
                lastDonationDate = selectedDate,
                isReadyToDonate = isReady,
                phoneNumber = phone,
                balance = currentDonor?.balance ?: 0.0
            )

            database.getReference("donors").child(userId).setValue(updatedDonor)
                .addOnCompleteListener { task ->
                    binding.progressBar.visibility = View.GONE
                    if (task.isSuccessful) {
                        Toast.makeText(this, getString(R.string.profile_updated), Toast.LENGTH_SHORT).show()
                        finish()
                    } else {
                        Toast.makeText(this, getString(R.string.update_failed_format, task.exception?.message), Toast.LENGTH_SHORT).show()
                    }
                }
        }
    }
}
