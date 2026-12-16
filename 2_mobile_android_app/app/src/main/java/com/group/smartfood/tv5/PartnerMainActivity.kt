package com.group.smartfood.tv5

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import com.group.smartfood.ui.auth.LoginActivity
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.NotificationHelper
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.SocketManager
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class PartnerMainActivity : AppCompatActivity() {

    private var restaurantId: Int = 1
    private var baseUrl: String = AppConfig.BASE_URL
    private var jwtToken: String = ""
    private lateinit var fragmentContainer: FrameLayout
    private lateinit var tvTitle: TextView
    private lateinit var btnLogin: Button
    private lateinit var btnLogout: Button
    private var socketManager: SocketManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE)
        val savedRole = prefs.getString(AppConfig.KEY_USER_ROLE, "") ?: ""
        restaurantId = intent.getIntExtra(
            "restaurant_id",
            prefs.getInt(AppConfig.KEY_RESTAURANT_ID, 1).takeIf { it > 0 } ?: 1
        )
        baseUrl = intent.getStringExtra("api_base_url")
            ?: prefs.getString("base_url", AppConfig.BASE_URL)
            ?: AppConfig.BASE_URL
        jwtToken = intent.getStringExtra("jwt")
            ?: if (savedRole == "RESTAURANT") prefs.getString(AppConfig.KEY_JWT_TOKEN, "").orEmpty() else ""

        // Lưu đồng bộ vào AppConfig.PREFS_NAME để các màn con đọc được
        prefs.edit()
            .putString("base_url", baseUrl)
            .apply {
                if (jwtToken.isNotBlank()) {
                    putString(AppConfig.KEY_JWT_TOKEN, jwtToken)
                    putInt(AppConfig.KEY_RESTAURANT_ID, restaurantId)
                    putString(AppConfig.KEY_USER_ROLE, "RESTAURANT")
                }
            }
            .apply()

        requestNotificationPermissionIfNeeded()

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
        tvTitle = TextView(this).apply {
            text = if (jwtToken.isNotBlank()) "Chủ Quán #$restaurantId (Online)" else "Chủ Quán #$restaurantId"
            setTextColor(Color.WHITE)
            textSize = 15f
            maxLines = 1
            setTypeface(null, android.graphics.Typeface.BOLD)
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
            setOnClickListener { showPartnerLoginDialog() }
        }
        val btnMenu = Button(this).apply {
            text = "Thực đơn"
            textSize = 12f
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(20, 8, 20, 8)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(8, 0, 0, 0) }
            setOnClickListener {
                startActivity(Intent(this@PartnerMainActivity, MenuManageActivity::class.java).apply {
                    putExtra("restaurant_id", restaurantId)
                    putExtra("api_base_url", baseUrl)
                    putExtra("jwt", jwtToken)
                })
            }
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
        header.addView(tvTitle)
        header.addView(btnLogin)
        header.addView(btnMenu)
        header.addView(btnLogout)
        root.addView(header)

        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            setPadding(16, 12, 16, 12)
        }
        val btnTabOrders = Button(this).apply {
            text = "Đơn hàng"
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnTabReport = Button(this).apply {
            text = "Doanh thu"
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        tabBar.addView(btnTabOrders)
        tabBar.addView(btnTabReport)
        root.addView(tabBar)

        fragmentContainer = FrameLayout(this).apply {
            id = android.view.View.generateViewId()
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        root.addView(fragmentContainer)

        setContentView(root)

        btnTabOrders.setOnClickListener { showOrdersFragment() }
        btnTabReport.setOnClickListener { showReportFragment() }

        if (jwtToken.isBlank()) {
            showPartnerLoginDialog()
        } else if (savedInstanceState == null) {
            showOrdersFragment()
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 201)
        }
    }

    private fun showPartnerLoginDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val edtUrl = EditText(this).apply { setText(baseUrl) }
        val edtUsername = EditText(this).apply {
            hint = "Username Chủ quán (VD: chuquan_highlands)"
            setText("chuquan_highlands")
        }
        val edtPass = EditText(this).apply {
            hint = "Mật khẩu"
            setText("123456")
        }
        box.addView(TextView(this).apply { text = "Server URL:" })
        box.addView(edtUrl)
        box.addView(TextView(this).apply { text = "Tài khoản Chủ quán (username):" })
        box.addView(edtUsername)
        box.addView(TextView(this).apply { text = "Mật khẩu:" })
        box.addView(edtPass)

        AlertDialog.Builder(this)
            .setTitle("Kết nối Backend Chủ Quán")
            .setView(box)
            .setPositiveButton("Đăng nhập & Tải dữ liệu") { _, _ ->
                baseUrl = edtUrl.text.toString().trim().ifEmpty { AppConfig.BASE_URL }
                loginPartner(edtUsername.text.toString().trim(), edtPass.text.toString().trim())
            }
            .setNegativeButton("Bỏ qua") { _, _ -> showOrdersFragment() }
            .show()
    }

    private fun loginPartner(username: String, password: String) {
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
                    Toast.makeText(this@PartnerMainActivity, "Đăng nhập lỗi (${response.code()}): $err", Toast.LENGTH_LONG).show()
                    showOrdersFragment()
                    return
                }
                val json = JSONObject(raw)
                val data = json.optJSONObject("data") ?: json
                val token = data.optString("token", data.optString("accessToken", json.optString("token", "")))
                val userObj = data.optJSONObject("user") ?: data
                val role = userObj.optString("role", "")
                if (role != "RESTAURANT" || userObj.isNull("restaurant_id")) {
                    Toast.makeText(this@PartnerMainActivity, "Tài khoản không thuộc vai trò Chủ quán!", Toast.LENGTH_LONG).show()
                    return
                }
                jwtToken = token
                restaurantId = userObj.getInt("restaurant_id")

                getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE).edit()
                    .putString("base_url", baseUrl)
                    .putString(AppConfig.KEY_JWT_TOKEN, jwtToken)
                    .putInt(AppConfig.KEY_USER_ID, userObj.optInt("id", 0))
                    .putString(AppConfig.KEY_USER_ROLE, role)
                    .putInt(AppConfig.KEY_RESTAURANT_ID, restaurantId)
                    .apply()

                tvTitle.text = "Chủ Quán #$restaurantId (Online)"
                btnLogin.visibility = if (jwtToken.isNotBlank()) View.GONE else View.VISIBLE
                Toast.makeText(this@PartnerMainActivity, "Đã kết nối & lấy JWT thành công!", Toast.LENGTH_SHORT).show()
                connectSocket()
                showOrdersFragment()
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isFinishing || isDestroyed) return
                Toast.makeText(this@PartnerMainActivity, "Lỗi mạng: ${t.message}", Toast.LENGTH_LONG).show()
                showOrdersFragment()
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

    private fun connectSocket() {
        socketManager?.close()
        socketManager = SocketManager(baseUrl, jwtToken).apply {
            listenNewOrderAlert { orderId, totalAmount ->
                runOnUiThread {
                    NotificationHelper.showNewOrderAlert(this@PartnerMainActivity, orderId, totalAmount)
                    val current = supportFragmentManager.findFragmentById(fragmentContainer.id)
                    if (current is PartnerOrdersFragment) current.reloadOrders()
                }
            }
            listenOrderStatus { _, _ ->
                runOnUiThread {
                    val current = supportFragmentManager.findFragmentById(fragmentContainer.id)
                    if (current is PartnerOrdersFragment) current.reloadOrders()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (jwtToken.isNotBlank()) connectSocket()
    }

    override fun onPause() {
        super.onPause()
        socketManager?.close()
        socketManager = null
    }

    private fun showOrdersFragment() {
        supportFragmentManager.beginTransaction()
            .replace(fragmentContainer.id, PartnerOrdersFragment.newInstance(restaurantId))
            .commitAllowingStateLoss()
    }

    private fun showReportFragment() {
        supportFragmentManager.beginTransaction()
            .replace(fragmentContainer.id, RevenueChartFragment.newInstance(restaurantId))
            .commitAllowingStateLoss()
    }
}