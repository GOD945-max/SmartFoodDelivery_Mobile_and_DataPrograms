package com.group.smartfood.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.ui.customer.DashboardActivity
import com.group.smartfood.utils.SessionManager
import kotlinx.coroutines.launch

class RegisterActivity : AppCompatActivity() {

    private lateinit var etFullName: EditText
    private lateinit var etUsername: EditText
    private lateinit var etPhone: EditText
    private lateinit var etPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var pbRegister: ProgressBar
    private lateinit var btnRegister: MaterialButton
    private lateinit var btnBackToLogin: MaterialButton

    private lateinit var sessionManager: SessionManager
    private lateinit var apiRepository: CustomerApiRepository
    private var isSubmitting = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        sessionManager = SessionManager(this)
        apiRepository = CustomerApiRepository(sessionManager)

        val btnBack = findViewById<ImageView>(R.id.btnBack)
        etFullName = findViewById(R.id.etRegFullName)
        etUsername = findViewById(R.id.etRegUsername)
        etPhone = findViewById(R.id.etRegPhone)
        etPassword = findViewById(R.id.etRegPassword)
        etConfirmPassword = findViewById(R.id.etRegConfirmPassword)
        pbRegister = findViewById(R.id.pbRegister)
        btnRegister = findViewById(R.id.btnRegister)
        btnBackToLogin = findViewById(R.id.btnBackToLogin)

        btnBack.setOnClickListener { finish() }
        btnBackToLogin.setOnClickListener { finish() }

        btnRegister.setOnClickListener {
            submitRegistration()
        }
    }

    private fun submitRegistration() {
        if (isSubmitting) return

        val fullName = etFullName.text.toString().trim()
        val username = etUsername.text.toString().trim()
        val phone = etPhone.text.toString().trim().takeIf { it.isNotEmpty() }
        val password = etPassword.text.toString()
        val confirmPassword = etConfirmPassword.text.toString()

        when {
            fullName.isEmpty() -> {
                etFullName.error = "Vui lòng nhập họ và tên"
                etFullName.requestFocus()
                return
            }
            username.length < 3 -> {
                etUsername.error = "Tên đăng nhập phải có ít nhất 3 ký tự"
                etUsername.requestFocus()
                return
            }
            password.length < MIN_PASSWORD_LENGTH -> {
                etPassword.error = "Mật khẩu phải có ít nhất $MIN_PASSWORD_LENGTH ký tự"
                etPassword.requestFocus()
                Toast.makeText(
                    this,
                    "Mật khẩu yêu cầu tối thiểu $MIN_PASSWORD_LENGTH ký tự",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            password != confirmPassword -> {
                etConfirmPassword.error = "Mật khẩu xác nhận không khớp"
                etConfirmPassword.requestFocus()
                return
            }
        }

        setLoading(true)
        lifecycleScope.launch {
            when (val result = apiRepository.register(username, password, fullName, phone)) {
                is ApiResult.Success -> {
                    setLoading(false)
                    sessionManager.saveAuthSession(result.data)
                    Toast.makeText(
                        this@RegisterActivity,
                        "Đăng ký thành công! Chào mừng ${result.data.user.fullName.ifBlank { username }}",
                        Toast.LENGTH_SHORT
                    ).show()
                    val intent = Intent(this@RegisterActivity, DashboardActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    startActivity(intent)
                    finish()
                }
                is ApiResult.Error -> {
                    setLoading(false)
                    Toast.makeText(this@RegisterActivity, result.message, Toast.LENGTH_LONG).show()
                    if (!isFinishing && !isDestroyed) {
                        AlertDialog.Builder(this@RegisterActivity)
                            .setTitle("Đăng ký không thành công")
                            .setMessage(result.message)
                            .setPositiveButton("Đóng", null)
                            .show()
                    }
                }
            }
        }
    }

    private fun setLoading(loading: Boolean) {
        isSubmitting = loading
        pbRegister.visibility = if (loading) View.VISIBLE else View.GONE
        btnRegister.isEnabled = !loading
        btnBackToLogin.isEnabled = !loading
    }

    companion object {
        private const val MIN_PASSWORD_LENGTH = 8
    }
}
