package com.group.smartfood.tv5

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.LocationServices
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.SocketManager
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

class MapTrackingActivity : AppCompatActivity() {

    private var orderId: Int = 0
    private lateinit var mapView: MapView
    private lateinit var shipperMarker: Marker
    private lateinit var tvCoords: TextView
    private var socketManager: SocketManager? = null

    // Tọa độ mặc định tại Quận 1, TP.HCM
    private var currentLat = AppConfig.DEFAULT_LAT
    private var currentLng = AppConfig.DEFAULT_LNG

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName
        orderId = intent.getIntExtra("order_id", 0)

        val prefs = getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE)
        val baseUrl = prefs.getString("base_url", AppConfig.BASE_URL) ?: AppConfig.BASE_URL
        val jwt = prefs.getString(AppConfig.KEY_JWT_TOKEN, "") ?: ""
        val role = prefs.getString(AppConfig.KEY_USER_ROLE, "") ?: ""
        if (role != "SHIPPER") {
            Toast.makeText(this, "Cảnh báo: Cần đăng nhập bằng tài khoản SHIPPER để phát GPS!", Toast.LENGTH_LONG).show()
        }
        socketManager = SocketManager(baseUrl, jwt)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        tvCoords = TextView(this).apply {
            text = "Đơn #$orderId • Tọa độ: $currentLat, $currentLng"
            setPadding(24, 24, 24, 16)
            textSize = 15f
        }
        root.addView(tvCoords)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 0, 16, 12)
        }
        val btnGps = Button(this).apply {
            text = "Lấy GPS thật"
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { fetchRealGps() }
        }
        val btnSimulate = Button(this).apply {
            text = "Giả lập di chuyển (+)"
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                currentLat += 0.0008
                currentLng += 0.0008
                pushLocationToSocket(currentLat, currentLng)
            }
        }
        btnRow.addView(btnGps)
        btnRow.addView(btnSimulate)
        root.addView(btnRow)

        mapView = MapView(this).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            controller.setZoom(16.0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(mapView)

        setContentView(root)

        val startPoint = GeoPoint(currentLat, currentLng)
        mapView.controller.setCenter(startPoint)
        shipperMarker = Marker(mapView).apply {
            position = startPoint
            title = "Shipper Đơn #$orderId"
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
        }
        mapView.overlays.add(shipperMarker)

        fetchRealGps()
    }

    private fun fetchRealGps() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 101)
            return
        }
        val client = LocationServices.getFusedLocationProviderClient(this)
        client.lastLocation.addOnSuccessListener { loc ->
            if (loc != null && loc.latitude in 8.0..24.0 && loc.longitude in 102.0..110.0) {
                pushLocationToSocket(loc.latitude, loc.longitude)
            } else {
                // Nếu Emulator trả tọa độ Mỹ (37.42, -122.08), giữ tọa độ Việt Nam an toàn
                pushLocationToSocket(currentLat, currentLng)
                Toast.makeText(this, "Đang dùng tọa độ chuẩn TP.HCM để phát Socket", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun pushLocationToSocket(lat: Double, lng: Double) {
        currentLat = lat
        currentLng = lng
        val point = GeoPoint(lat, lng)
        shipperMarker.position = point
        mapView.controller.animateTo(point)
        mapView.invalidate()

        tvCoords.text = "Đơn #$orderId • Đã phát Socket: %.5f, %.5f".format(lat, lng)
        socketManager?.emitShipperLocation(orderId, lat, lng) { ok, err ->
            if (!ok && !err.isNullOrBlank()) {
                runOnUiThread {
                    Toast.makeText(this, "Socket từ chối: $err", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
            fetchRealGps()
        } else if (requestCode == 101) {
            pushLocationToSocket(currentLat, currentLng)
            Toast.makeText(this, "Chưa cấp quyền GPS, dùng tọa độ mẫu TP.HCM", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        socketManager?.close()
        socketManager = null
    }
}