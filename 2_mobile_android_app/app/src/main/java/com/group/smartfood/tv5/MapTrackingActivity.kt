package com.group.smartfood.tv5

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.location.Location
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.LocationServices
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiService
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.SocketManager
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.util.Locale

class MapTrackingActivity : AppCompatActivity() {

    private var orderId: Int = 0
    private var restaurantId: Int = 0
    private var role: String = ""
    private var deliveryAddress: String = ""
    private var restaurantName: String = "Quán ăn"
    private var restaurantAddress: String = ""

    private lateinit var mapView: MapView
    private lateinit var restaurantMarker: Marker
    private lateinit var customerMarker: Marker
    private lateinit var shipperMarker: Marker
    private lateinit var routePolyline: Polyline
    private lateinit var tvDistance: TextView
    private lateinit var tvCoords: TextView
    private lateinit var btnRow: LinearLayout
    private lateinit var btnGps: Button
    private lateinit var btnSimulate: Button

    private var socketManager: SocketManager? = null
    private lateinit var apiService: ApiService

    // Tọa độ mặc định tại Quận 1, TP.HCM
    private var currentLat = AppConfig.DEFAULT_LAT
    private var currentLng = AppConfig.DEFAULT_LNG

    private var restPoint: GeoPoint? = null
    private var customerPoint: GeoPoint? = null
    private var shipperPoint: GeoPoint? = null
    private var hasCenteredMap = false
    private var restaurantLookupStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Configuration.getInstance().userAgentValue = packageName

        orderId = readIntExtraCompat("order_id")
        restaurantId = readIntExtraCompat("restaurant_id")
        deliveryAddress = intent.getStringExtra("delivery_address")
            ?.takeIf { it.isNotBlank() && it != "null" }
            .orEmpty()

        val initLat = intent.getDoubleExtra("delivery_lat", Double.NaN)
        val initLng = intent.getDoubleExtra("delivery_lng", Double.NaN)
        if (isValidCoord(initLat, initLng)) {
            customerPoint = GeoPoint(initLat, initLng)
        }

        val prefs = getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE)
        val baseUrl = intent.getStringExtra("api_base_url")
            ?: prefs.getString("base_url", AppConfig.BASE_URL)
            ?: AppConfig.BASE_URL
        val jwt = intent.getStringExtra("jwt")
            ?: prefs.getString(AppConfig.KEY_JWT_TOKEN, "")
            ?: ""
        role = (prefs.getString(AppConfig.KEY_USER_ROLE, "") ?: "").trim().uppercase(Locale.US)
        apiService = RetrofitClient.create(baseUrl, jwt)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F9F9F9"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val headerCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.tv5_bg_card)
            setPadding(28, 22, 28, 22)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(20, 20, 20, 12) }
        }

        tvDistance = TextView(this).apply {
            text = if (orderId > 0) "Đơn #$orderId • Đang tải tọa độ..." else "Thiếu mã đơn hàng hợp lệ"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#FF6A13"))
        }
        tvCoords = TextView(this).apply {
            text = "Vai trò: ${role.ifBlank { "CHƯA ĐĂNG NHẬP" }} • Tọa độ: $currentLat, $currentLng"
            textSize = 13f
            setTextColor(Color.parseColor("#555555"))
            setPadding(0, 6, 0, 0)
        }
        headerCard.addView(tvDistance)
        headerCard.addView(tvCoords)
        root.addView(headerCard)

        btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(20, 0, 20, 12)
        }
        btnGps = Button(this).apply {
            text = "Lấy GPS thật"
            setBackgroundColor(Color.parseColor("#FF6A13"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 8
            }
            setOnClickListener { fetchRealGps() }
        }
        btnSimulate = Button(this).apply {
            text = "Giả lập di chuyển (+)"
            setBackgroundColor(Color.parseColor("#222222"))
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 8
            }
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
            controller.setZoom(15.5)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(mapView)

        setContentView(root)

        initMapOverlays()
        mapView.controller.setCenter(customerPoint ?: GeoPoint(currentLat, currentLng))

        if (orderId <= 0) {
            btnGps.isEnabled = false
            btnSimulate.isEnabled = false
            btnRow.visibility = View.GONE
            Toast.makeText(this, "Không có order_id hợp lệ để theo dõi bản đồ!", Toast.LENGTH_LONG).show()
            return
        }

        socketManager = SocketManager(baseUrl, jwt)

        // Phân biệt vai trò: chỉ SHIPPER mới phát GPS; RESTAURANT chỉ theo dõi realtime
        if (role == "SHIPPER") {
            btnRow.visibility = View.VISIBLE
            btnGps.isEnabled = true
            btnSimulate.isEnabled = true
            fetchRealGps()
        } else {
            btnGps.isEnabled = false
            btnSimulate.isEnabled = false
            btnRow.visibility = View.GONE
            if (role == "RESTAURANT") {
                tvCoords.text = "Chế độ Chủ quán • Đang theo dõi Shipper realtime"
            } else {
                Toast.makeText(this, "Chế độ chỉ xem: Cần đăng nhập SHIPPER để phát GPS!", Toast.LENGTH_LONG).show()
            }
            socketManager?.track(orderId.toString()) { lat, lng ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    currentLat = lat
                    currentLng = lng
                    shipperPoint = GeoPoint(lat, lng)
                    updateMapOverlays()
                }
            }
        }

        resolveCoordinates()
    }

    private fun readIntExtraCompat(key: String): Int {
        val intVal = intent.getIntExtra(key, 0)
        if (intVal > 0) return intVal
        return intent.getStringExtra(key)?.trim()?.toIntOrNull() ?: 0
    }

    private fun isValidCoord(lat: Double, lng: Double): Boolean {
        return !lat.isNaN() && !lng.isNaN() &&
            lat in -90.0..90.0 && lng in -180.0..180.0 &&
            !(lat == 0.0 && lng == 0.0)
    }

    private fun initMapOverlays() {
        routePolyline = Polyline(mapView).apply {
            outlinePaint.color = Color.parseColor("#FF6A13")
            outlinePaint.strokeWidth = 8f
        }
        restaurantMarker = createMarker("Quán ăn", Color.parseColor("#2E7D32"))
        customerMarker = createMarker("Khách hàng", Color.parseColor("#1565C0"))
        shipperMarker = createMarker("Shipper Đơn #$orderId", Color.parseColor("#FF6A13"))
        mapView.overlays.add(routePolyline)
    }

    private fun createMarker(defaultTitle: String, tintColor: Int): Marker {
        return Marker(mapView).apply {
            title = defaultTitle
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            icon?.mutate()?.let {
                it.setTint(tintColor)
                icon = it
            }
        }
    }

    private fun resolveCoordinates() {
        if (orderId <= 0) return

        if (customerPoint == null || restaurantId <= 0) {
            fetchOrderDetailsAndThenRestaurant()
        }
        if (restaurantId > 0) {
            resolveRestaurantCoordinates()
        }
    }

    private fun fetchOrderDetailsAndThenRestaurant() {
        if (orderId <= 0) return
        apiService.details(orderId.toString()).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (isFinishing || isDestroyed) return
                if (response.isSuccessful) {
                    val raw = response.body()?.string().orEmpty().trim()
                    if (raw.isNotEmpty()) {
                        try {
                            val root = JSONObject(raw)
                            val data = root.optJSONObject("data") ?: root
                            if (restaurantId <= 0) {
                                val fetchedRestId = data.optInt("restaurant_id", 0)
                                if (fetchedRestId > 0) restaurantId = fetchedRestId
                            }
                            if (deliveryAddress.isBlank() && !data.isNull("delivery_address")) {
                                deliveryAddress = data.optString("delivery_address", "")
                                    .takeIf { it != "null" }
                                    .orEmpty()
                            }
                            val dLat = data.optDouble("delivery_lat", Double.NaN)
                            val dLng = data.optDouble("delivery_lng", Double.NaN)
                            if (customerPoint == null && isValidCoord(dLat, dLng)) {
                                customerPoint = GeoPoint(dLat, dLng)
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
                if (customerPoint == null) {
                    customerPoint = GeoPoint(AppConfig.DEFAULT_LAT, AppConfig.DEFAULT_LNG)
                }
                updateMapOverlays()
                if (!restaurantLookupStarted) {
                    if (restaurantId > 0) {
                        resolveRestaurantCoordinates()
                    } else {
                        applyRestaurantFallback()
                        updateMapOverlays()
                    }
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isFinishing || isDestroyed) return
                if (customerPoint == null) {
                    customerPoint = GeoPoint(AppConfig.DEFAULT_LAT, AppConfig.DEFAULT_LNG)
                }
                if (!restaurantLookupStarted) {
                    if (restaurantId > 0) {
                        resolveRestaurantCoordinates()
                    } else {
                        applyRestaurantFallback()
                    }
                }
                updateMapOverlays()
            }
        })
    }

    private fun resolveRestaurantCoordinates() {
        if (restaurantLookupStarted || restaurantId <= 0) return
        restaurantLookupStarted = true

        apiService.restaurants().enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (isFinishing || isDestroyed) return
                var resolved = false
                if (response.isSuccessful) {
                    val raw = response.body()?.string().orEmpty().trim()
                    if (raw.isNotEmpty()) {
                        try {
                            val arr = when {
                                raw.startsWith("[") -> JSONArray(raw)
                                raw.startsWith("{") -> JSONObject(raw).optJSONArray("data") ?: JSONArray()
                                else -> JSONArray()
                            }
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                if (item.optInt("id", 0) == restaurantId) {
                                    val rLat = item.optDouble("latitude", Double.NaN)
                                    val rLng = item.optDouble("longitude", Double.NaN)
                                    if (isValidCoord(rLat, rLng)) {
                                        restaurantName = item.optString("name", "Quán ăn")
                                            .takeIf { it.isNotBlank() && it != "null" }
                                            ?: "Quán ăn"
                                        restaurantAddress = item.optString("address", "")
                                            .takeIf { it != "null" }
                                            .orEmpty()
                                        restPoint = GeoPoint(rLat, rLng)
                                        resolved = true
                                    }
                                    break
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
                if (!resolved) {
                    applyRestaurantFallback()
                }
                updateMapOverlays()
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isFinishing || isDestroyed) return
                applyRestaurantFallback()
                updateMapOverlays()
            }
        })
    }

    private fun applyRestaurantFallback() {
        val seed = SeedFallbackData.getRestaurantById(restaurantId)
        if (seed != null) {
            restaurantName = seed.name
            restaurantAddress = seed.address
            restPoint = GeoPoint(seed.latitude, seed.longitude)
        } else {
            restPoint = GeoPoint(AppConfig.DEFAULT_LAT, AppConfig.DEFAULT_LNG)
        }
    }

    private fun updateMapOverlays() {
        if (isFinishing || isDestroyed) return

        if (!mapView.overlays.contains(routePolyline)) {
            mapView.overlays.add(0, routePolyline)
        }

        restPoint?.let { rp ->
            restaurantMarker.position = rp
            restaurantMarker.title = "Quán: $restaurantName"
            restaurantMarker.snippet = restaurantAddress.ifBlank { "Điểm lấy món" }
            if (!mapView.overlays.contains(restaurantMarker)) {
                mapView.overlays.add(restaurantMarker)
            }
        }

        customerPoint?.let { cp ->
            customerMarker.position = cp
            customerMarker.title = "Khách hàng"
            customerMarker.snippet = deliveryAddress.ifBlank { "Điểm giao hàng" }
            if (!mapView.overlays.contains(customerMarker)) {
                mapView.overlays.add(customerMarker)
            }
        }

        shipperPoint?.let { sp ->
            shipperMarker.position = sp
            shipperMarker.title = "Shipper Đơn #$orderId"
            shipperMarker.snippet = "%.5f, %.5f".format(Locale.US, sp.latitude, sp.longitude)
            if (!mapView.overlays.contains(shipperMarker)) {
                mapView.overlays.add(shipperMarker)
            }
        }

        val routePoints = listOfNotNull(restPoint, shipperPoint, customerPoint)
        routePolyline.setPoints(routePoints)
        routePolyline.isEnabled = routePoints.size >= 2

        val sPoint = shipperPoint
        val cPoint = customerPoint
        if (sPoint != null && cPoint != null) {
            val results = FloatArray(1)
            Location.distanceBetween(
                sPoint.latitude,
                sPoint.longitude,
                cPoint.latitude,
                cPoint.longitude,
                results
            )
            tvDistance.text = "Đơn #$orderId • Cách khách: %.2f km".format(Locale.US, results[0] / 1000.0)
        } else if (cPoint != null && role != "SHIPPER") {
            tvDistance.text = "Đơn #$orderId • Đang chờ vị trí Shipper..."
        } else {
            tvDistance.text = "Đơn #$orderId • Đang định vị bản đồ..."
        }

        val shipperCoordText = sPoint?.let {
            "Shipper: %.5f, %.5f".format(Locale.US, it.latitude, it.longitude)
        } ?: "Chưa có GPS Shipper"
        val addrSummary = deliveryAddress.ifBlank { "Đang cập nhật địa chỉ" }
        tvCoords.text = "$shipperCoordText • Giao tới: $addrSummary"

        val focusPoint = sPoint ?: cPoint ?: restPoint
        if (focusPoint != null) {
            if (!hasCenteredMap) {
                hasCenteredMap = true
                mapView.controller.setCenter(focusPoint)
            } else if (sPoint != null) {
                mapView.controller.animateTo(sPoint)
            }
        }

        mapView.invalidate()
    }

    private fun fetchRealGps() {
        if (orderId <= 0 || role != "SHIPPER") return
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 101)
            return
        }
        val client = LocationServices.getFusedLocationProviderClient(this)
        client.lastLocation.addOnSuccessListener { loc ->
            if (isFinishing || isDestroyed) return@addOnSuccessListener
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
        if (orderId <= 0 || role != "SHIPPER") return
        currentLat = lat
        currentLng = lng
        shipperPoint = GeoPoint(lat, lng)
        updateMapOverlays()

        socketManager?.emitShipperLocation(orderId, lat, lng) { ok, err ->
            if (!ok && !err.isNullOrBlank()) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    Toast.makeText(this, "Socket từ chối: $err", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && role == "SHIPPER" && orderId > 0) {
            if (grantResults.any { it == PackageManager.PERMISSION_GRANTED }) {
                fetchRealGps()
            } else {
                pushLocationToSocket(currentLat, currentLng)
                Toast.makeText(this, "Chưa cấp quyền GPS, dùng tọa độ mẫu TP.HCM", Toast.LENGTH_SHORT).show()
            }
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