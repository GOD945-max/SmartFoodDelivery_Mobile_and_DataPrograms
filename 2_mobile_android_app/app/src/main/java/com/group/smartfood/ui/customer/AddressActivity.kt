package com.group.smartfood.ui.customer

import android.content.Intent
import android.os.Bundle
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.utils.LocationHelper
import com.group.smartfood.utils.SessionManager
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.util.Locale

class AddressActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var tvSelectedCoords: TextView
    private lateinit var etSearchAddress: EditText
    private lateinit var layoutHome: LinearLayout
    private lateinit var layoutOffice: LinearLayout
    private lateinit var sessionManager: SessionManager

    private var pinMarker: Marker? = null
    private var selectedLat: Double = HOME_LAT
    private var selectedLng: Double = HOME_LNG
    private var selectedAddress: String = HOME_ADDRESS

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName
        setContentView(R.layout.activity_address)

        sessionManager = SessionManager(this)
        selectedAddress = sessionManager.getDeliveryAddress()
        selectedLat = sessionManager.getDeliveryLat()
        selectedLng = sessionManager.getDeliveryLng()

        mapView = findViewById(R.id.mapView)
        tvSelectedCoords = findViewById(R.id.tvSelectedCoords)
        etSearchAddress = findViewById(R.id.etSearchAddress)
        layoutHome = findViewById(R.id.layoutHome)
        layoutOffice = findViewById(R.id.layoutOffice)
        val btnBack = findViewById<ImageView>(R.id.btnBack)
        val btnUseGps = findViewById<ImageView>(R.id.btnUseGps)
        val btnConfirmAddress = findViewById<MaterialButton>(R.id.btnConfirmAddress)

        etSearchAddress.setText(selectedAddress)
        setupMap()
        updateSelectedLocation(selectedAddress, selectedLat, selectedLng, moveCamera = true)

        btnBack.setOnClickListener {
            setResult(RESULT_CANCELED)
            finish()
        }

        btnUseGps.setOnClickListener {
            LocationHelper.fetchCurrentOrFallbackLocation(this) { lat, lng, isFallback ->
                if (isFinishing || isDestroyed) return@fetchCurrentOrFallbackLocation
                val label = if (isFallback) {
                    HOME_ADDRESS
                } else {
                    String.format(Locale.US, "Vị trí GPS hiện tại (%.4f, %.4f)", lat, lng)
                }
                updateSelectedLocation(label, lat, lng, moveCamera = true)
                etSearchAddress.setText(label)
                val msg = if (isFallback) {
                    "Đã dùng tọa độ mặc định Quận 1 (TP.HCM)"
                } else {
                    "Đã cập nhật tọa độ GPS hiện tại"
                }
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            }
        }

        layoutHome.setOnClickListener {
            updateSelectedLocation(HOME_ADDRESS, HOME_LAT, HOME_LNG, moveCamera = true)
            etSearchAddress.setText(HOME_ADDRESS)
            highlightSavedCard(isHome = true)
        }

        layoutOffice.setOnClickListener {
            updateSelectedLocation(OFFICE_ADDRESS, OFFICE_LAT, OFFICE_LNG, moveCamera = true)
            etSearchAddress.setText(OFFICE_ADDRESS)
            highlightSavedCard(isHome = false)
        }

        btnConfirmAddress.setOnClickListener {
            val typed = etSearchAddress.text.toString().trim()
            val finalAddress = typed.ifBlank { selectedAddress }.ifBlank { HOME_ADDRESS }
            val safe = LocationHelper.resolveSafeVietnamLocation(selectedLat, selectedLng)
            sessionManager.saveDeliveryAddress(finalAddress, safe.first, safe.second)

            val resultIntent = Intent().apply {
                putExtra(EXTRA_SELECTED_ADDRESS, finalAddress)
                putExtra(EXTRA_SELECTED_LAT, safe.first)
                putExtra(EXTRA_SELECTED_LNG, safe.second)
            }
            setResult(RESULT_OK, resultIntent)
            Toast.makeText(this, "Đã lưu địa chỉ giao hàng", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun setupMap() {
        mapView.setTileSource(TileSourceFactory.MAPNIK)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(16.0)

        val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p == null) return false
                val safe = LocationHelper.resolveSafeVietnamLocation(p.latitude, p.longitude)
                val currentText = etSearchAddress.text.toString().trim()
                val label = currentText.ifBlank {
                    String.format(Locale.US, "Vị trí đã ghim (%.4f, %.4f)", safe.first, safe.second)
                }
                updateSelectedLocation(label, safe.first, safe.second, moveCamera = false)
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        mapView.overlays.add(tapOverlay)
    }

    private fun updateSelectedLocation(
        address: String,
        lat: Double,
        lng: Double,
        moveCamera: Boolean
    ) {
        val safe = LocationHelper.resolveSafeVietnamLocation(lat, lng)
        selectedAddress = address
        selectedLat = safe.first
        selectedLng = safe.second

        val point = GeoPoint(selectedLat, selectedLng)
        tvSelectedCoords.text = String.format(Locale.US, "GPS: %.4f, %.4f", selectedLat, selectedLng)

        val marker = pinMarker ?: Marker(mapView).also {
            it.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            mapView.overlays.add(it)
            pinMarker = it
        }
        marker.position = point
        marker.title = "Điểm giao hàng"
        marker.snippet = address

        if (moveCamera) {
            mapView.controller.setCenter(point)
        }
        mapView.invalidate()
    }

    private fun highlightSavedCard(isHome: Boolean) {
        layoutHome.setBackgroundResource(if (isHome) R.drawable.bg_tv4_card_pale else R.drawable.bg_tv4_card)
        layoutOffice.setBackgroundResource(if (!isHome) R.drawable.bg_tv4_card_pale else R.drawable.bg_tv4_card)
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        mapView.onPause()
        super.onPause()
    }

    companion object {
        const val EXTRA_SELECTED_ADDRESS = "SELECTED_ADDRESS"
        const val EXTRA_SELECTED_LAT = "SELECTED_LAT"
        const val EXTRA_SELECTED_LNG = "SELECTED_LNG"

        const val HOME_ADDRESS = "123 Nguyễn Thị Minh Khai, Quận 1, TP.HCM"
        const val HOME_LAT = 10.7756
        const val HOME_LNG = 106.6924

        const val OFFICE_ADDRESS = "Bitexco Financial Tower, 2 Hải Triều, Quận 1, TP.HCM"
        const val OFFICE_LAT = 10.7717
        const val OFFICE_LNG = 106.7044
    }
}
