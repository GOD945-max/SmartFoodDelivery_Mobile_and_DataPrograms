package com.group.smartfood.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.AuthSessionResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.ui.customer.DashboardActivity
import com.group.smartfood.utils.SessionManager
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var etUsername: EditText
    private lateinit var etPassword: EditText
    private lateinit var pbLogin: ProgressBar
    private lateinit var btnLogin: MaterialButton
    private lateinit var btnDemoCustomer: MaterialButton
    private lateinit var btnDemoRestaurant: MaterialButton
    private lateinit var btnDemoShipper: MaterialButton
    private lateinit var btnGoRegister: MaterialButton

    private lateinit var sessionManager: SessionManager
    private lateinit var apiRepository: CustomerApiRepository
    private var isSubmitting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        sessionManager = SessionManager(this)
        apiRepository = CustomerApiRepository(sessionManager)

        etUsername = findViewById(R.id.etUsername)
        etPassword = findViewById(R.id.etPassword)
        pbLogin = findViewById(R.id.pbLogin)
        btnLogin = findViewById(R.id.btnLogin)
        btnDemoCustomer = findViewById(R.id.btnDemoCustomer)
        btnDemoRestaurant = findViewById(R.id.btnDemoRestaurant)
        btnDemoShipper = findViewById(R.id.btnDemoShipper)
        btnGoRegister = findViewById(R.id.btnGoRegister)

        btnLogin.setOnClickListener {
            val username = etUsername.text.toString().trim()
            val password = etPassword.text.toString()
            if (username.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập tên đăng nhập và mật khẩu", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            performLogin(username, password)
        }

        btnDemoCustomer.setOnClickListener {
            quickLogin(DEMO_CUSTOMER_USERNAME, DEMO_PASSWORD)
        }

        btnDemoRestaurant.setOnClickListener {
            quickLogin(DEMO_RESTAURANT_USERNAME, DEMO_PASSWORD)
        }

        btnDemoShipper.setOnClickListener {
            quickLogin(DEMO_SHIPPER_USERNAME, DEMO_PASSWORD)
        }

        btnGoRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun quickLogin(username: String, password: String) {
        etUsername.setText(username)
        etPassword.setText(password)
        performLogin(username, password)
    }

    private fun performLogin(username: String, password: String) {
        if (isSubmitting) return
        setLoading(true)

        lifecycleScope.launch {
            when (val result = apiRepository.login(username, password)) {
                is ApiResult.Success -> {
                    setLoading(false)
                    handleLoginSuccess(result.data)
                }
                is ApiResult.Error -> {
                    setLoading(false)
                    showLoginError(result.httpCode, result.message)
                }
            }
        }
    }

    private fun handleLoginSuccess(session: AuthSessionResult) {
        sessionManager.saveAuthSession(session)
        val role = session.user.role.ifBlank { session.role }.uppercase()
        val targetIntent = when (role) {
            "CUSTOMER" -> Intent(this, DashboardActivity::class.java)
            "RESTAURANT", "SHIPPER" -> PartnerHandoffActivity.createPartnerIntent(this)
            else -> {
                showLoginError(0, "Vai trò tài khoản không được hỗ trợ: $role")
                return
            }
        }
        targetIntent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        Toast.makeText(
            this,
            "Đăng nhập thành công (${session.user.username.ifBlank { role }} • $role)",
            Toast.LENGTH_SHORT
        ).show()
        startActivity(targetIntent)
        finish()
    }

    private fun showLoginError(httpCode: Int, message: String) {
        val title = when (httpCode) {
            401 -> "Sai thông tin đăng nhập (HTTP 401)"
            400 -> "Dữ liệu không hợp lệ (HTTP 400)"
            0 -> "Không thể kết nối máy chủ"
            else -> "Đăng nhập thất bại"
        }
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        if (!isFinishing && !isDestroyed) {
            AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Đóng", null)
                .show()
        }
    }

    private fun setLoading(loading: Boolean) {
        isSubmitting = loading
        pbLogin.visibility = if (loading) View.VISIBLE else View.GONE
        btnLogin.isEnabled = !loading
        btnDemoCustomer.isEnabled = !loading
        btnDemoRestaurant.isEnabled = !loading
        btnDemoShipper.isEnabled = !loading
        btnGoRegister.isEnabled = !loading
    }

    companion object {
        const val DEMO_CUSTOMER_USERNAME = "khach_trung"
        const val DEMO_RESTAURANT_USERNAME = "chuquan_highlands"
        const val DEMO_SHIPPER_USERNAME = "shipper_nam"
        const val DEMO_PASSWORD = "123456"
    }
}
