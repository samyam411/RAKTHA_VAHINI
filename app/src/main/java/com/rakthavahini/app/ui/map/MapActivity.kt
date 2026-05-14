package com.rakthavahini.app.ui.map

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.preference.PreferenceManager
import com.google.android.gms.location.LocationServices
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.rakthavahini.app.R
import com.rakthavahini.app.data.model.Donor
import com.rakthavahini.app.databinding.ActivityMapBinding
import com.rakthavahini.app.utils.LocationUtil
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay

class MapActivity : AppCompatActivity() {

    private lateinit var map: MapView
    private lateinit var binding: ActivityMapBinding
    private var locationOverlay: MyLocationNewOverlay? = null
    private var isPickerMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // OSMdroid Configuration - MUST be called before setContentView or layout inflation
        val ctx = applicationContext
        Configuration.getInstance().load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx))
        Configuration.getInstance().userAgentValue = packageName

        binding = ActivityMapBinding.inflate(layoutInflater)
        setContentView(binding.root)

        isPickerMode = intent.getBooleanExtra("is_picker_mode", false)

        // Using findViewById to ensure we get the MapView correctly even if ViewBinding is stale
        map = findViewById<MapView>(R.id.map)
        
        map.setTileSource(TileSourceFactory.MAPNIK)
        map.setMultiTouchControls(true)
        
        val mapController = map.controller
        mapController.setZoom(12.0)

        if (isPickerMode) {
            binding.ivSelectionMarker.visibility = View.VISIBLE
            binding.btnConfirmLocation.visibility = View.VISIBLE
            
            binding.btnConfirmLocation.setOnClickListener {
                val center = map.mapCenter
                val resultIntent = android.content.Intent()
                resultIntent.putExtra("latitude", center.latitude)
                resultIntent.putExtra("longitude", center.longitude)
                setResult(android.app.Activity.RESULT_OK, resultIntent)
                finish()
            }
        }

        binding.fabBack.setOnClickListener {
            finish()
        }

        checkPermissions()
        
        if (!isPickerMode) {
            fetchDonorsAndAddMarkers()
        }
    }

    private fun checkPermissions() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            setupLocationOverlay()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
        }
    }

    private fun setupLocationOverlay() {
        try {
            locationOverlay = MyLocationNewOverlay(GpsMyLocationProvider(this), map)
            locationOverlay?.enableMyLocation()
            locationOverlay?.enableFollowLocation()
            map.overlays.add(locationOverlay)

            val fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
            fusedLocationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    val startPoint = GeoPoint(location.latitude, location.longitude)
                    map.controller.setCenter(startPoint)
                    map.controller.animateTo(startPoint)
                }
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error setting up location: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun fetchDonorsAndAddMarkers() {
        val database = FirebaseDatabase.getInstance("https://rakthavahini-aa881-default-rtdb.asia-southeast1.firebasedatabase.app")
        val donorsRef = database.getReference("donors")

        donorsRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                // Remove only Markers, keep the location overlay
                val markersToRemove = map.overlays.filterIsInstance<Marker>()
                map.overlays.removeAll(markersToRemove)

                if (!snapshot.exists()) {
                    return
                }

                val fusedLocationClient = LocationServices.getFusedLocationProviderClient(this@MapActivity)
                fusedLocationClient.lastLocation.addOnSuccessListener { userLocation ->
                    for (donorSnapshot in snapshot.children) {
                        val donor = donorSnapshot.getValue(Donor::class.java)
                        if (donor != null && donor.isReadyToDonate) {
                            
                            // Calculate Distance
                            var isInRadius = true
                            if (userLocation != null) {
                                val distance = LocationUtil.calculateDistanceInKm(
                                    userLocation.latitude, userLocation.longitude, donor.latitude, donor.longitude
                                )
                                isInRadius = distance <= 20.0
                            }

                            if (isInRadius) {
                                val donorPoint = GeoPoint(donor.latitude, donor.longitude)
                                val marker = Marker(map)
                                marker.position = donorPoint
                                marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                marker.title = "${donor.name} (${donor.bloodGroup})"
                                marker.snippet = "Phone: ${donor.phoneNumber}"
                                map.overlays.add(marker)
                            }
                        }
                    }
                    map.invalidate()
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@MapActivity, "Database error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    override fun onResume() {
        super.onResume()
        // Re-load config and resume map
        val ctx = applicationContext
        Configuration.getInstance().load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx))
        map.onResume()
    }

    override fun onPause() {
        super.onPause()
        // Pause map to save resources
        map.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            setupLocationOverlay()
        } else {
            Toast.makeText(this, "Location permission required for map", Toast.LENGTH_LONG).show()
        }
    }
}
