package com.group.smartfood.tv5

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import com.group.smartfood.utils.AppConfig
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class ShipperMainActivity : AppCompatActivity() {

    private var shipperId: Int = 8
    private var baseUrl: String = AppConfig.BASE_URL
    private var jwtToken: String = ""
    private lateinit var tvStatus: TextView
    private lateinit var edtOrderId: EditText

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
            setBackgroundColor(Color.parseColor("#F5F6F8"))
            setPadding(32, 40, 32, 32)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 24)
        }
        tvStatus = TextView(this).apply {
            text = if (jwtToken.isNotBlank()) "Shipper #$shipperId (Online)" else "Shipper (Chưa đăng nhập)"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        header.addView(tvStatus)
        header.addView(Button(this).apply {
            text = "Đăng nhập"
            setOnClickListener { showLoginDialog() }
        })
        root.addView(header)

        root.addView(TextView(this).apply {
            text = "Mã đơn hàng đang giao (order_id):"
            textSize = 14f
        })
        edtOrderId = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Nhập order_id (VD: 1)"
            setText(intent.getIntExtra("order_id", 1).toString())
        }
        root.addView(edtOrderId)

        root.addView(Button(this).apply {
            text = "Mở GPS Shipper (Phát vị trí realtime)"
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
                startActivity(Intent(this@ShipperMainActivity, MapTrackingActivity::class.java).apply {
                    putExtra("order_id", orderId)
                })
            }
        })

        root.addView(Button(this).apply {
            text = "Quét QR xác nhận giao hàng"
            setOnClickListener {
                if (jwtToken.isBlank()) {
                    Toast.makeText(this@ShipperMainActivity, "Vui lòng đăng nhập tài khoản Shipper trước!", Toast.LENGTH_SHORT).show()
                    showLoginDialog()
                    return@setOnClickListener
                }
                val orderId = edtOrderId.text.toString().trim()
                if (orderId.toIntOrNull() == null || orderId.toInt() <= 0) {
                    Toast.makeText(this@ShipperMainActivity, "Vui lòng nhập order_id hợp lệ", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                startActivity(Intent(this@ShipperMainActivity, QrScannerActivity::class.java).apply {
                    putExtra("order_id", orderId)
                })
            }
        })

        setContentView(root)
        if (jwtToken.isBlank()) showLoginDialog()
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
                Toast.makeText(this@ShipperMainActivity, "Đăng nhập Shipper thành công!", Toast.LENGTH_SHORT).show()
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Toast.makeText(this@ShipperMainActivity, "Lỗi mạng: ${t.message}", Toast.LENGTH_LONG).show()
            }
        })
    }
}
