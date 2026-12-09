package com.group.smartfood.tv5

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.R
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import com.group.smartfood.ui.auth.LoginActivity
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.SocketManager
import com.group.smartfood.utils.UiFormatters
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.math.RoundingMode
import java.util.Locale

class ShipperMainActivity : AppCompatActivity() {

    private var shipperId: Int = 8
    private var baseUrl: String = AppConfig.BASE_URL
    private var jwtToken: String = ""
    private var currentStatusFilter: String? = null
    private var socketManager: SocketManager? = null

    private lateinit var tvStatus: TextView
    private lateinit var btnLogin: Button
    private lateinit var btnLogout: Button
    private lateinit var edtOrderId: EditText
    private lateinit var ordersContainer: LinearLayout
    private val filterButtons = mutableListOf<Pair<String?, Button>>()

    private val qrScannerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && jwtToken.isNotBlank() && shipperId > 0) {
            loadShipperOrders()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE)
        val savedRole = prefs.getString(AppConfig.KEY_USER_ROLE, "") ?: ""
        baseUrl = intent.getStringExtra("api_base_url")
            ?: prefs.getString("base_url", AppConfig.BASE_URL)
            ?: AppConfig.BASE_URL
        if (savedRole == "SHIPPER") {
            jwtToken = prefs.getString(AppConfig.KEY_JWT_TOKEN, "").orEmpty()
            shipperId = prefs.getInt(AppConfig.KEY_USER_ID, 8).takeIf { it > 0 } ?: 8
        }
        intent.getStringExtra("jwt")?.takeIf { it.isNotBlank() }?.let { jwtToken = it }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F9F9F9"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#FF6A13"))
            setPadding(24, 36, 20, 28)
            gravity = Gravity.CENTER_VERTICAL
        }
        tvStatus = TextView(this).apply {
            text = if (jwtToken.isNotBlank()) "Shipper #$shipperId (Online)" else "Shipper (Chưa đăng nhập)"
            setTextColor(Color.WHITE)
            textSize = 15f
            maxLines = 1
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnLogin = Button(this).apply {
            text = "Đăng nhập"
            textSize = 12f
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(20, 8, 20, 8)
            visibility = if (jwtToken.isNotBlank()) View.GONE else View.VISIBLE
            setOnClickListener { showLoginDialog() }
        }
        btnLogout = Button(this).apply {
            text = "Đăng xuất"
            textSize = 12f
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(20, 8, 20, 8)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(8, 0, 0, 0) }
            setOnClickListener { logoutToLogin() }
        }
        header.addView(tvStatus)
        header.addView(btnLogin)
        header.addView(btnLogout)
        root.addView(header)

        val filterBarScroll = HorizontalScrollView(this).apply {
            setBackgroundColor(Color.WHITE)
            setPadding(16, 12, 16, 12)
            isHorizontalScrollBarEnabled = false
        }
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val filters = listOf(
            null to "Tất cả",
            "DELIVERING" to "Đang giao",
            "COMPLETED" to "Hoàn tất"
        )
        filters.forEach { (statusCode, label) ->
            val btn = Button(this).apply {
                text = label
                textSize = 12f
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setPadding(24, 10, 24, 10)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 10, 0) }
                setOnClickListener {
                    currentStatusFilter = statusCode
                    updateFilterButtonStyles()
                    if (jwtToken.isNotBlank() && shipperId > 0) {
                        loadShipperOrders()
                    } else {
                        showLoginDialog()
                    }
                }
            }
            filterButtons.add(statusCode to btn)
            filterRow.addView(btn)
        }
        val btnRefresh = Button(this).apply {
            text = "Làm mới"
            textSize = 12f
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(24, 10, 24, 10)
            setOnClickListener {
                if (jwtToken.isNotBlank() && shipperId > 0) {
                    loadShipperOrders()
                } else {
                    showLoginDialog()
                }
            }
        }
        filterRow.addView(btnRefresh)
        filterBarScroll.addView(filterRow)
        root.addView(filterBarScroll)
        updateFilterButtonStyles()

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val scrollContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 20, 24, 24)
        }

        ordersContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scrollContent.addView(ordersContainer)

        val manualCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.tv5_bg_card)
            setPadding(24, 20, 24, 20)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 16, 0, 0) }
        }
        manualCard.addView(TextView(this).apply {
            text = "Thao tác nhanh theo mã đơn (order_id):"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#222222"))
        })
        edtOrderId = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Nhập order_id (VD: 1)"
            val initialId = intent.getIntExtra("order_id", 0)
            if (initialId > 0) setText(initialId.toString())
        }
        manualCard.addView(edtOrderId)

        val manualActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 0)
        }
        manualActions.addView(Button(this).apply {
            text = "Mở GPS"
            textSize = 12f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 8, 0)
            }
            setOnClickListener {
                if (jwtToken.isBlank()) {
                    Toast.makeText(this@ShipperMainActivity, "Vui lòng đăng nhập tài khoản Shipper trước!", Toast.LENGTH_SHORT).show()
                    showLoginDialog()
                    return@setOnClickListener
                }
                val orderId = edtOrderId.text.toString().trim().toIntOrNull() ?: 0
                if (orderId <= 0) {
                    Toast.makeText(this@ShipperMainActivity, "Vui lòng nhập order_id hợp lệ", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                openMapTracking(orderId, 0, AppConfig.DEFAULT_LAT, AppConfig.DEFAULT_LNG, "")
            }
        })
        manualActions.addView(Button(this).apply {
            text = "Quét QR"
            textSize = 12f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                if (jwtToken.isBlank()) {
                    Toast.makeText(this@ShipperMainActivity, "Vui lòng đăng nhập tài khoản Shipper trước!", Toast.LENGTH_SHORT).show()
                    showLoginDialog()
                    return@setOnClickListener
                }
                val orderId = edtOrderId.text.toString().trim().toIntOrNull() ?: 0
                if (orderId <= 0) {
                    Toast.makeText(this@ShipperMainActivity, "Vui lòng nhập order_id hợp lệ", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                openQrScanner(orderId.toString())
            }
        })
        manualCard.addView(manualActions)
        scrollContent.addView(manualCard)

        scrollView.addView(scrollContent)
        root.addView(scrollView)

        setContentView(root)
        if (jwtToken.isBlank()) {
            renderEmptyState("Vui lòng đăng nhập tài khoản Shipper để tải đơn hàng.")
            showLoginDialog()
        }
    }

    override fun onResume() {
        super.onResume()
        if (jwtToken.isNotBlank() && shipperId > 0) {
            loadShipperOrders()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        socketManager?.close()
        socketManager = null
    }

    private fun updateFilterButtonStyles() {
        filterButtons.forEach { (code, button) ->
            val selected = code == currentStatusFilter
            if (selected) {
                button.setBackgroundColor(Color.parseColor("#FF6A13"))
                button.setTextColor(Color.WHITE)
            } else {
                button.setBackgroundColor(Color.parseColor("#FFF1E8"))
                button.setTextColor(Color.parseColor("#FF6A13"))
            }
        }
    }

    private fun loadShipperOrders() {
        if (jwtToken.isBlank() || shipperId <= 0) return
        RetrofitClient.create(baseUrl, jwtToken).shipperOrders(shipperId, currentStatusFilter)
            .enqueue(object : Callback<ResponseBody> {
                override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                    if (isFinishing || isDestroyed) return
                    if (!response.isSuccessful) {
                        val err = response.errorBody()?.string().orEmpty()
                        Toast.makeText(
                            this@ShipperMainActivity,
                            "Lỗi tải đơn (${response.code()}): ${err.ifBlank { "Không lấy được danh sách đơn" }}",
                            Toast.LENGTH_SHORT
                        ).show()
                        return
                    }
                    val raw = response.body()?.string().orEmpty().trim()
                    val orders = try {
                        when {
                            raw.isEmpty() -> JSONArray()
                            raw.startsWith("[") -> JSONArray(raw)
                            else -> {
                                val rootObj = JSONObject(raw)
                                rootObj.optJSONArray("data") ?: rootObj.optJSONArray("orders") ?: JSONArray()
                            }
                        }
                    } catch (_: Exception) {
                        JSONArray()
                    }
                    renderOrders(orders)
                }

                override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                    if (isFinishing || isDestroyed) return
                    Toast.makeText(this@ShipperMainActivity, "Lỗi mạng: ${t.message}", Toast.LENGTH_SHORT).show()
                }
            })
    }

    private fun renderEmptyState(message: String) {
        ordersContainer.removeAllViews()
        ordersContainer.addView(TextView(this).apply {
            text = message
            textSize = 14f
            setTextColor(Color.parseColor("#777777"))
            setBackgroundResource(R.drawable.tv5_bg_card)
            setPadding(28, 32, 28, 32)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        })
    }

    private fun renderOrders(orders: JSONArray) {
        ordersContainer.removeAllViews()
        if (orders.length() == 0) {
            renderEmptyState("Không có đơn hàng nào.")
            return
        }

        for (i in 0 until orders.length()) {
            val item = orders.optJSONObject(i) ?: continue
            val orderId = item.optInt("id", item.optInt("order_id", 0))
            val restaurantId = item.optInt("restaurant_id", 0)
            val status = optSafeString(item, "order_status").ifBlank { "PENDING" }
            val formattedTotal = formatOrderTotal(item)
            val deliveryAddress = optSafeString(item, "delivery_address").ifBlank { "Không có địa chỉ" }
            val deliveryLat = optSafeDouble(item, "delivery_lat", AppConfig.DEFAULT_LAT)
            val deliveryLng = optSafeDouble(item, "delivery_lng", AppConfig.DEFAULT_LNG)
            val customerName = optSafeString(item, "customer_name")
            val customerPhone = optSafeString(item, "customer_phone")
            val itemsSummary = formatItemsSummary(item.optJSONArray("items"))

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.tv5_bg_card)
                setPadding(28, 24, 28, 24)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 16) }
            }

            card.addView(TextView(this).apply {
                text = "Đơn #$orderId • Quán #$restaurantId • [$status]"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(UiFormatters.orderStatusColorInt(status))
            })

            val detailLines = buildList {
                add("Tổng tiền: $formattedTotal")
                val customerParts = listOfNotNull(
                    customerName.takeIf { it.isNotBlank() },
                    customerPhone.takeIf { it.isNotBlank() }
                )
                if (customerParts.isNotEmpty()) {
                    add("Khách hàng: ${customerParts.joinToString(" • ")}")
                }
                add("Địa chỉ: $deliveryAddress")
                add(String.format(Locale.US, "Tọa độ giao: %.5f, %.5f", deliveryLat, deliveryLng))
                if (itemsSummary.isNotBlank()) {
                    add("Món: $itemsSummary")
                }
            }.joinToString("\n")

            card.addView(TextView(this).apply {
                text = detailLines
                textSize = 14f
                setTextColor(Color.parseColor("#222222"))
                setPadding(0, 10, 0, 12)
            })

            if (status.equals("DELIVERING", ignoreCase = true)) {
                val actionRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                actionRow.addView(Button(this).apply {
                    text = "Mở GPS"
                    textSize = 13f
                    isAllCaps = false
                    setBackgroundColor(Color.parseColor("#FF6A13"))
                    setTextColor(Color.WHITE)
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(0, 0, 10, 0)
                    }
                    setOnClickListener {
                        openMapTracking(orderId, restaurantId, deliveryLat, deliveryLng, deliveryAddress)
                    }
                })
                actionRow.addView(Button(this).apply {
                    text = "Quét QR"
                    textSize = 13f
                    isAllCaps = false
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        openQrScanner(orderId.toString())
                    }
                })
                card.addView(actionRow)
            }

            ordersContainer.addView(card)
        }
    }

    private fun openMapTracking(
        orderId: Int,
        restaurantId: Int,
        deliveryLat: Double,
        deliveryLng: Double,
        deliveryAddress: String
    ) {
        startActivity(Intent(this, MapTrackingActivity::class.java).apply {
            putExtra("order_id", orderId)
            putExtra("restaurant_id", restaurantId)
            putExtra("delivery_lat", deliveryLat)
            putExtra("delivery_lng", deliveryLng)
            putExtra("delivery_address", deliveryAddress)
        })
    }

    private fun openQrScanner(orderId: String) {
        qrScannerLauncher.launch(Intent(this, QrScannerActivity::class.java).apply {
            putExtra("order_id", orderId)
        })
    }

    private fun optSafeString(obj: JSONObject, key: String): String {
        if (obj.isNull(key)) return ""
        return obj.optString(key, "").trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            .orEmpty()
    }

    private fun optSafeDouble(obj: JSONObject, key: String, fallback: Double): Double {
        if (obj.isNull(key)) return fallback
        val value = obj.optDouble(key, fallback)
        return if (value.isNaN() || value.isInfinite()) fallback else value
    }

    private fun formatOrderTotal(item: JSONObject): String {
        val rawTotal = item.opt("total_amount")?.toString()?.trim().orEmpty()
        val normalized = if (rawTotal.matches(Regex("""^-?\d+(\.\d+)?$"""))) {
            rawTotal.toBigDecimalOrNull()?.setScale(0, RoundingMode.HALF_UP)?.toLong()?.toString() ?: "0"
        } else {
            rawTotal
        }
        return UiFormatters.formatVnd(UiFormatters.parseVndToLong(normalized))
    }

    private fun formatItemsSummary(itemsArray: JSONArray?): String {
        if (itemsArray == null || itemsArray.length() == 0) return ""
        val parts = mutableListOf<String>()
        for (i in 0 until itemsArray.length()) {
            val line = itemsArray.optJSONObject(i) ?: continue
            val name = optSafeString(line, "name").ifBlank { optSafeString(line, "item_name") }
            if (name.isBlank()) continue
            val qty = line.optInt("quantity", 1).coerceAtLeast(1)
            parts.add("${qty}x $name")
        }
        return parts.joinToString(", ")
    }

    private fun showLoginDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val edtUrl = EditText(this).apply { setText(baseUrl) }
        val edtUser = EditText(this).apply {
            hint = "Username Shipper (VD: shipper_nam)"
            setText("shipper_nam")
        }
        val edtPass = EditText(this).apply {
            hint = "Mật khẩu"
            setText("123456")
        }
        box.addView(TextView(this).apply { text = "Server URL:" })
        box.addView(edtUrl)
        box.addView(TextView(this).apply { text = "Tài khoản Shipper (username):" })
        box.addView(edtUser)
        box.addView(TextView(this).apply { text = "Mật khẩu:" })
        box.addView(edtPass)

        AlertDialog.Builder(this)
            .setTitle("Đăng nhập Shipper")
            .setView(box)
            .setPositiveButton("Đăng nhập") { _, _ ->
                baseUrl = edtUrl.text.toString().trim().ifEmpty { AppConfig.BASE_URL }
                loginShipper(edtUser.text.toString().trim(), edtPass.text.toString().trim())
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun loginShipper(username: String, password: String) {
        val body = JSONObject().apply {
            put("username", username)
            put("password", password)
        }
        RetrofitClient.create(baseUrl, "").login(body.requestBody()).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (isFinishing || isDestroyed) return
                val raw = response.body()?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = response.errorBody()?.string().orEmpty()
                    Toast.makeText(this@ShipperMainActivity, "Đăng nhập lỗi (${response.code()}): $err", Toast.LENGTH_LONG).show()
                    return
                }
                val json = JSONObject(raw)
                val data = json.optJSONObject("data") ?: json
                val token = data.optString("token", data.optString("accessToken", json.optString("token", "")))
                val userObj = data.optJSONObject("user") ?: data
                val role = userObj.optString("role", "")
                if (role != "SHIPPER") {
                    Toast.makeText(this@ShipperMainActivity, "Tài khoản không thuộc vai trò SHIPPER!", Toast.LENGTH_LONG).show()
                    return
                }
                jwtToken = token
                shipperId = userObj.optInt("id", 8)

                getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE).edit()
                    .putString("base_url", baseUrl)
                    .putString(AppConfig.KEY_JWT_TOKEN, jwtToken)
                    .putInt(AppConfig.KEY_USER_ID, shipperId)
                    .putString(AppConfig.KEY_USER_ROLE, role)
                    .apply()

                tvStatus.text = "Shipper #$shipperId (Online)"
                btnLogin.visibility = if (jwtToken.isNotBlank()) View.GONE else View.VISIBLE
                Toast.makeText(this@ShipperMainActivity, "Đăng nhập Shipper thành công!", Toast.LENGTH_SHORT).show()
                loadShipperOrders()
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isFinishing || isDestroyed) return
                Toast.makeText(this@ShipperMainActivity, "Lỗi mạng: ${t.message}", Toast.LENGTH_LONG).show()
            }
        })
    }

    private fun logoutToLogin() {
        socketManager?.close()
        socketManager = null
        SessionManager(this).clearSession()
        startActivity(Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }
}
