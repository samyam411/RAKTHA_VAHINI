package com.rakthavahini.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.*
import androidx.activity.result.ActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.navigation.NavigationView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.*
import com.rakthavahini.app.data.model.Donor
import com.rakthavahini.app.ui.adapter.DonorAdapter
import com.rakthavahini.app.ui.auth.LoginActivity
import com.rakthavahini.app.ui.map.MapActivity
import com.rakthavahini.app.ui.profile.ProfileActivity
import com.rakthavahini.app.utils.EligibilityUtil
import com.rakthavahini.app.utils.LocationUtil
import java.util.*

class MainActivity : AppCompatActivity() {

    private lateinit var donorAdapter: DonorAdapter
    private lateinit var rvDonors: RecyclerView
    private lateinit var auth: FirebaseAuth
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var userLat: Double? = null
    private var userLon: Double? = null
    private var tempDonorLat: Double? = null
    private var tempDonorLon: Double? = null

    private val mapLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result: ActivityResult ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            tempDonorLat = data?.getDoubleExtra("latitude", 0.0)
            tempDonorLon = data?.getDoubleExtra("longitude", 0.0)
            Toast.makeText(this, getString(R.string.donor_location_set, tempDonorLat, tempDonorLon), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        auth = FirebaseAuth.getInstance()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        getUserLocation()

        val drawerLayout = findViewById<DrawerLayout>(R.id.drawerLayout)
        val navView = findViewById<NavigationView>(R.id.navView)

        findViewById<View>(R.id.btnMenu).setOnClickListener {
            drawerLayout.openDrawer(GravityCompat.START)
        }

        navView.setNavigationItemSelectedListener { menuItem ->
            when (menuItem.itemId) {
                R.id.nav_map -> {
                    startActivity(Intent(this, MapActivity::class.java))
                }
                R.id.nav_profile -> {
                    startActivity(Intent(this, ProfileActivity::class.java))
                }
                R.id.nav_logout -> {
                    auth.signOut()
                    startActivity(Intent(this, LoginActivity::class.java))
                    finish()
                }
                R.id.nav_requests -> {
                    Toast.makeText(this, getString(R.string.requests_coming_soon), Toast.LENGTH_SHORT).show()
                }
            }
            drawerLayout.closeDrawer(GravityCompat.START)
            true
        }

        // Update Nav Header with User Info
        val headerView = navView.getHeaderView(0)
        val tvUserEmail = headerView.findViewById<TextView>(R.id.tvUserEmail)
        tvUserEmail.text = auth.currentUser?.email ?: getString(R.string.guest_user)

        findViewById<FloatingActionButton>(R.id.fabAddDonor).setOnClickListener {
            showAddDonorDialog()
        }

        findViewById<ExtendedFloatingActionButton>(R.id.fabRequestBlood).setOnClickListener {
            showRequestBloodDialog()
        }

        findViewById<ImageButton>(R.id.btnRefresh).setOnClickListener { view ->
            // Professional Rotation Animation
            view.animate().rotationBy(360f).setDuration(500).start()
            
            Toast.makeText(this, getString(R.string.refreshing_data), Toast.LENGTH_SHORT).show()
            getUserLocation()
            fetchDonorsFromFirebase()
        }

        setupRecyclerView()
        fetchDonorsFromFirebase()
        setupFilterChips()
        updateEligibilityStatus()
    }

    private var originalDonorsList: List<Donor> = emptyList()

    private fun setupFilterChips() {
        val chipGroup = findViewById<ChipGroup>(R.id.chipGroupFilters)
        
        // Ensure 'All' is checked programmatically on start
        findViewById<Chip>(R.id.chipAll).isChecked = true

        chipGroup.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isEmpty()) {
                // If nothing is checked, default to All
                findViewById<Chip>(R.id.chipAll).isChecked = true
                return@setOnCheckedStateChangeListener
            }

            val chip = findViewById<Chip>(checkedIds[0])
            val selectedFilter = chip.text.toString()
            val tvSubtitle = findViewById<TextView>(R.id.tvSubtitle)

            when {
                selectedFilter == "All" -> {
                    tvSubtitle.text = getString(R.string.status_all_donors)
                    donorAdapter.updateData(originalDonorsList, userLat, userLon)
                }
                selectedFilter.contains("Nearby") -> {
                    tvSubtitle.text = getString(R.string.status_nearby_donors)
                    if (userLat != null && userLon != null) {
                        val filtered = originalDonorsList.filter { donor ->
                            val distance = LocationUtil.calculateDistanceInKm(
                                userLat!!, userLon!!, donor.latitude, donor.longitude
                            )
                            distance <= 20.0 || (donor.latitude == 0.0 && donor.longitude == 0.0)
                        }
                        donorAdapter.updateData(filtered, userLat, userLon)
                    } else {
                        Toast.makeText(this, getString(R.string.location_not_available), Toast.LENGTH_SHORT).show()
                    }
                }
                else -> {
                    tvSubtitle.text = getString(R.string.status_filter_group, selectedFilter)
                    val filtered = originalDonorsList.filter { 
                        it.bloodGroup.equals(selectedFilter, ignoreCase = true) 
                    }
                    donorAdapter.updateData(filtered, userLat, userLon)
                }
            }
        }
    }

    private fun updateEligibilityStatus() {
        val userId = auth.currentUser?.uid ?: return
        val database = FirebaseDatabase.getInstance("https://rakthavahini-aa881-default-rtdb.asia-southeast1.firebasedatabase.app")
        
        database.getReference("donors").child(userId).get().addOnSuccessListener { snapshot ->
            val donor = snapshot.getValue(Donor::class.java)
            if (donor != null) {
                val tvAppTitle = findViewById<TextView>(R.id.tvAppTitle)
                tvAppTitle.text = getString(R.string.greeting_format, donor.name.split(" ")[0])
                
                // Update Nav Header Balance
                val navView = findViewById<NavigationView>(R.id.navView)
                val headerView = navView.getHeaderView(0)
                val tvHeaderBalance = headerView.findViewById<TextView>(R.id.tvHeaderBalance)
                tvHeaderBalance.text = String.format(Locale.getDefault(), getString(R.string.balance_format), donor.balance)
                
                val isEligible = EligibilityUtil.isEligibleToDonate(donor.lastDonationDate)
                val tvTitle = findViewById<TextView>(R.id.tvStatusTitle)
                val tvDesc = findViewById<TextView>(R.id.tvStatusDesc)
                val ivIcon = findViewById<ImageView>(R.id.ivStatusIcon)

                if (isEligible) {
                    tvTitle.text = getString(R.string.status_ready)
                    tvDesc.text = getString(R.string.status_ready_desc)
                    tvTitle.setTextColor("#4CAF50".toColorInt())
                    ivIcon.setImageResource(android.R.drawable.presence_online)
                } else {
                    tvTitle.text = getString(R.string.status_rest)
                    tvDesc.text = getString(R.string.status_rest_desc)
                    tvTitle.setTextColor("#F44336".toColorInt())
                    ivIcon.setImageResource(android.R.drawable.presence_busy)
                }
            }
        }
    }

    private fun showAddDonorDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_add_donor, null)
        val etName = dialogView.findViewById<EditText>(R.id.etDialogName)
        val etBlood = dialogView.findViewById<EditText>(R.id.etDialogBlood)
        val etPhone = dialogView.findViewById<EditText>(R.id.etDialogPhone)
        val btnPick = dialogView.findViewById<com.google.android.material.button.MaterialButton>(R.id.btnDialogPickLocation)

        tempDonorLat = userLat
        tempDonorLon = userLon

        btnPick.setOnClickListener {
            val intent = Intent(this, MapActivity::class.java)
            intent.putExtra("is_picker_mode", true)
            mapLauncher.launch(intent)
        }

        val builder = AlertDialog.Builder(this)
        builder.setView(dialogView)
        builder.setPositiveButton("Add Donor") { _, _ ->
            val name = etName.text.toString().trim()
            val blood = etBlood.text.toString().trim()
            val phone = etPhone.text.toString().trim()
            if (name.isNotEmpty() && blood.isNotEmpty() && phone.isNotEmpty()) {
                addDonorToFirebase(name, blood, phone, tempDonorLat, tempDonorLon)
            } else {
                Toast.makeText(this, getString(R.string.fill_all_fields), Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton(getString(R.string.btn_cancel), null)
        builder.show()
    }

    private fun showRequestBloodDialog() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_emergency, null)
        val etHospital = dialogView.findViewById<EditText>(R.id.etDialogHospital)
        val etBlood = dialogView.findViewById<EditText>(R.id.etDialogBloodNeeded)

        val builder = AlertDialog.Builder(this)
        builder.setView(dialogView)
        builder.setPositiveButton("Post Emergency") { _, _ ->
            val hospital = etHospital.text.toString().trim()
            val blood = etBlood.text.toString().trim()
            if (hospital.isNotEmpty() && blood.isNotEmpty()) {
                postBloodRequest(hospital, blood)
            } else {
                Toast.makeText(this, getString(R.string.fill_all_fields), Toast.LENGTH_SHORT).show()
            }
        }
        builder.setNegativeButton(getString(R.string.btn_cancel), null)
        builder.show()
    }

    private fun addDonorToFirebase(name: String, blood: String, phone: String, lat: Double? = null, lon: Double? = null) {
        val database = FirebaseDatabase.getInstance("https://rakthavahini-aa881-default-rtdb.asia-southeast1.firebasedatabase.app")
        val donorsRef = database.getReference("donors")
        val donorId = donorsRef.push().key ?: return

        val donor = Donor(
            id = 0,
            name = name,
            bloodGroup = blood,
            latitude = lat ?: userLat ?: 0.0,
            longitude = lon ?: userLon ?: 0.0,
            lastDonationDate = null,
            isReadyToDonate = true,
            phoneNumber = phone,
            balance = 0.0
        )

        donorsRef.child(donorId).setValue(donor).addOnSuccessListener {
            Toast.makeText(this, getString(R.string.donor_added_success), Toast.LENGTH_SHORT).show()
            fetchDonorsFromFirebase() // Refresh list
        }
    }

    private fun postBloodRequest(hospital: String, blood: String) {
        val database = FirebaseDatabase.getInstance("https://rakthavahini-aa881-default-rtdb.asia-southeast1.firebasedatabase.app")
        val requestsRef = database.getReference("requests")
        val requestId = requestsRef.push().key ?: return

        val request = mapOf(
            "hospital" to hospital,
            "bloodGroup" to blood,
            "userId" to auth.currentUser?.uid,
            "timestamp" to System.currentTimeMillis()
        )

        requestsRef.child(requestId).setValue(request).addOnSuccessListener {
            Toast.makeText(this, getString(R.string.emergency_request_posted), Toast.LENGTH_LONG).show()
        }
    }

    private fun fetchDonorsFromFirebase() {
        val database = FirebaseDatabase.getInstance("https://rakthavahini-aa881-default-rtdb.asia-southeast1.firebasedatabase.app")
        val donorsRef = database.getReference("donors")

        donorsRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val donorsList = mutableListOf<Donor>()
                for (donorSnapshot in snapshot.children) {
                    val donor = donorSnapshot.getValue(Donor::class.java)
                    if (donor != null) {
                        donorsList.add(donor)
                    }
                }
                
                originalDonorsList = donorsList
                
                // Show count for debugging
                if (donorsList.isNotEmpty()) {
                    Toast.makeText(this@MainActivity, getString(R.string.donors_loaded_format, donorsList.size), Toast.LENGTH_SHORT).show()
                }

                donorAdapter.updateData(donorsList, userLat, userLon)
                
                // Professional Fade-in Animation
                rvDonors.alpha = 0f
                rvDonors.animate().alpha(1f).setDuration(500).start()
                
                setupSearch(donorsList)
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@MainActivity, getString(R.string.failed_load_donors, error.message), Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun setupSearch(fullList: List<Donor>) {
        val etSearch = findViewById<EditText>(R.id.etSearch)
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s.toString().trim().lowercase()
                val filteredList = if (query.isEmpty()) {
                    fullList
                } else {
                    fullList.filter { it.bloodGroup.lowercase().contains(query) }
                }
                donorAdapter.updateData(filteredList, userLat, userLon)
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupRecyclerView() {
        rvDonors = findViewById<RecyclerView>(R.id.rvDonors)
        donorAdapter = DonorAdapter(emptyList(), null, null) { phoneNumber ->
            initiateSecureCall(phoneNumber)
        }
        rvDonors.layoutManager = LinearLayoutManager(this)
        rvDonors.adapter = donorAdapter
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
                // Trigger a refresh of the list with new distances
                fetchDonorsFromFirebase()
            }
        }
    }

    private fun initiateSecureCall(phoneNumber: String) {
        val intent = Intent(Intent.ACTION_DIAL).apply {
            data = "tel:$phoneNumber".toUri()
        }
        startActivity(intent)
    }
}
