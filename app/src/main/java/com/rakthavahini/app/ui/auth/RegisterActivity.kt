package com.rakthavahini.app.ui.auth

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.rakthavahini.app.MainActivity
import com.rakthavahini.app.data.model.Donor
import com.rakthavahini.app.R
import com.rakthavahini.app.databinding.ActivityRegisterBinding
import com.rakthavahini.app.ui.map.MapActivity

class RegisterActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private lateinit var database: FirebaseDatabase
    private lateinit var binding: ActivityRegisterBinding
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var userLat: Double = 0.0
    private var userLon: Double = 0.0

    private val mapLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result: ActivityResult ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            userLat = data?.getDoubleExtra("latitude", 0.0) ?: 0.0
            userLon = data?.getDoubleExtra("longitude", 0.0) ?: 0.0
            Toast.makeText(this, getString(R.string.location_set_format, userLat, userLon), Toast.LENGTH_SHORT).show()
            binding.btnPickLocation.text = getString(R.string.location_selected)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        auth = FirebaseAuth.getInstance()
        database = FirebaseDatabase.getInstance("https://rakthavahini-aa881-default-rtdb.asia-southeast1.firebasedatabase.app")
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        setupBloodGroupDropdown()
        getUserLocation()

        binding.btnPickLocation.setOnClickListener {
            val intent = Intent(this, MapActivity::class.java)
            intent.putExtra("is_picker_mode", true)
            mapLauncher.launch(intent)
        }

        binding.btnRegister.setOnClickListener {
            registerUser()
        }
    }

    private fun setupBloodGroupDropdown() {
        val bloodGroups = arrayOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-")
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, bloodGroups)
        binding.actvBloodGroup.setAdapter(adapter)
    }

    private fun getUserLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
            return
        }
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                userLat = location.latitude
                userLon = location.longitude
            }
        }
    }

    private fun registerUser() {
        val name = binding.etFullName.text.toString().trim()
        val email = binding.etEmail.text.toString().trim()
        val bloodGroup = binding.actvBloodGroup.text.toString().trim()
        val phone = binding.etPhone.text.toString().trim()
        val password = binding.etPassword.text.toString().trim()

        if (name.isEmpty() || email.isEmpty() || bloodGroup.isEmpty() || phone.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, getString(R.string.fill_in_fields), Toast.LENGTH_SHORT).show()
            return
        }

        binding.progressBar.visibility = View.VISIBLE
        binding.btnRegister.isEnabled = false

        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    val userId = auth.currentUser?.uid
                    if (userId != null) {
                        saveUserToDatabase(userId, name, bloodGroup, phone)
                    }
                } else {
                    binding.progressBar.visibility = View.GONE
                    binding.btnRegister.isEnabled = true
                    Toast.makeText(this, getString(R.string.registration_failed_format, task.exception?.message),
                        Toast.LENGTH_SHORT).show()
                }
            }
    }

    private fun saveUserToDatabase(userId: String, name: String, bloodGroup: String, phone: String) {
        // Create a donor object with default location (0,0) for now
        val donor = Donor(
            id = 0,
            name = name,
            bloodGroup = bloodGroup,
            latitude = userLat,
            longitude = userLon,
            lastDonationDate = null,
            isReadyToDonate = true,
            phoneNumber = phone
        )

        database.getReference("donors").child(userId).setValue(donor)
            .addOnCompleteListener { task ->
                binding.progressBar.visibility = View.GONE
                binding.btnRegister.isEnabled = true
                if (task.isSuccessful) {
                    startActivity(Intent(this, MainActivity::class.java))
                    finish()
                } else {
                    Toast.makeText(this, getString(R.string.failed_save_user, task.exception?.message),
                        Toast.LENGTH_SHORT).show()
                }
            }
    }
}
