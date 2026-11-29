package com.group.smartfood.tv5

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import com.group.smartfood.utils.NotificationHelper
import com.group.smartfood.utils.SocketManager
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class PartnerMainActivity : AppCompatActivity() {

    private var restaurantId: Int = 1
    private var baseUrl: String = "http://10.0.2.2:3000"
    private var jwtToken: String = ""
    private lateinit var fragmentContainer: FrameLayout
    private lateinit var tvTitle: TextView
    private var socketManager: SocketManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restaurantId = intent.getIntExtra("restaurant_id", 1)
        baseUrl = intent.getStringExtra("api_base_url") ?: "http://10.0.2.2:3000"
        jwtToken = intent.getStringExtra("jwt").orEmpty()

        // Lưu đồng bộ vào prefs để các màn con đọc được
        getSharedPreferences("smartfood_prefs", MODE_PRIVATE).edit()
            .putString("base_url", baseUrl)
            .putString("jwt_token", jwtToken)
            .apply()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F6F8"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#FF5722"))
            setPadding(32, 40, 32, 32)
            gravity = Gravity.CENTER_VERTICAL
        }
        tvTitle = TextView(this).apply {
            text = "Chủ Quán #$restaurantId"
            setTextColor(Color.WHITE)
            textSize = 17f
            setTypeface(null, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnLogin = Button(this).apply {
            text = "Đăng nhập"
            setOnClickListener { showPartnerLoginDialog() }
        }
        val btnMenu = Button(this).apply {
            text = "Thực đơn"
            setOnClickListener {
                startActivity(Intent(this@PartnerMainActivity, MenuManageActivity::class.java).apply {
                    putExtra("restaurant_id", restaurantId)
                    putExtra("api_base_url", baseUrl)
                    putExtra("jwt", jwtToken)
                })
            }
        }
        header.addView(tvTitle)
        header.addView(btnLogin)
        header.addView(btnMenu)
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

    private fun showPartnerLoginDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val edtUrl = EditText(this).apply { setText(baseUrl) }
        val edtEmail = EditText(this).apply {
            hint = "Email / SĐT Chủ quán (xem 06_seed_data.sql)"
            setText("partner1@smartfood.vn")
        }
        val edtPass = EditText(this).apply {
            hint = "Mật khẩu"
            setText("123456")
        }
        box.addView(TextView(this).apply { text = "Server URL:" })
        box.addView(edtUrl)
        box.addView(TextView(this).apply { text = "Tài khoản Chủ quán:" })
        box.addView(edtEmail)
        box.addView(TextView(this).apply { text = "Mật khẩu:" })
        box.addView(edtPass)

        AlertDialog.Builder(this)
            .setTitle("Kết nối Backend Chủ Quán")
            .setView(box)
            .setPositiveButton("Đăng nhập & Tải dữ liệu") { _, _ ->
                baseUrl = edtUrl.text.toString().trim().ifEmpty { "http://10.0.2.2:3000" }
                loginPartner(edtEmail.text.toString().trim(), edtPass.text.toString().trim())
            }
            .setNegativeButton("Bỏ qua") { _, _ -> showOrdersFragment() }
            .show()
    }

    private fun loginPartner(email: String, password: String) {
        val body = JSONObject().apply {
            put("email", email)
            put("phone", email)
            put("password", password)
        }
        RetrofitClient.create(baseUrl, "").login(body.requestBody()).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                val raw = response.body()?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = response.errorBody()?.string().orEmpty()
                    Toast.makeText(this@PartnerMainActivity, "Đăng nhập lỗi (${response.code()}): $err", Toast.LENGTH_LONG).show()
                    showOrdersFragment()
                    return
                }
                val json = JSONObject(raw)
                val data = json.optJSONObject("data") ?: json
                jwtToken = data.optString("token", data.optString("accessToken", json.optString("token", "")))
                val userObj = data.optJSONObject("user")
                if (userObj != null && userObj.has("restaurant_id")) {
                    restaurantId = userObj.optInt("restaurant_id", restaurantId)
                }

                getSharedPreferences("smartfood_prefs", MODE_PRIVATE).edit()
                    .putString("base_url", baseUrl)
                    .putString("jwt_token", jwtToken)
                    .apply()

                tvTitle.text = "Chủ Quán #$restaurantId (Online)"
                Toast.makeText(this@PartnerMainActivity, "Đã kết nối & lấy JWT thành công!", Toast.LENGTH_SHORT).show()
                connectSocket()
                showOrdersFragment()
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Toast.makeText(this@PartnerMainActivity, "Lỗi mạng: ${t.message}", Toast.LENGTH_LONG).show()
                showOrdersFragment()
            }
        })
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