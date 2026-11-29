package com.group.smartfood.ui.auth

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.R
import com.group.smartfood.ui.customer.DashboardActivity

class LoginActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)
        val etUsername = findViewById<EditText>(R.id.etUsername)
        val etPassword = findViewById<EditText>(R.id.etPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        val btnDemoCustomer = findViewById<Button>(R.id.btnDemoCustomer)
        val btnDemoMerchant = findViewById<Button>(R.id.btnDemoMerchant)
        val btnDemoShipper = findViewById<Button>(R.id.btnDemoShipper)
        val btnGoRegister = findViewById<Button>(R.id.btnGoRegister)

        btnLogin.setOnClickListener {
            val username = etUsername.text.toString().trim()
            val password = etPassword.text.toString().trim()
            if (username.isEmpty() || password.isEmpty()) {
                Toast.makeText(this, "Enter username and password", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            loginAsRole(username, "CUSTOMER")
        }

        btnDemoCustomer.setOnClickListener {
            etUsername.setText("khach_trung")
            etPassword.setText("123456")
            loginAsRole("khach_trung", "CUSTOMER")
        }

        btnDemoMerchant.setOnClickListener {
            etUsername.setText("chuquan_highlands")
            etPassword.setText("123456")
            loginAsRole("chuquan_highlands", "MERCHANT")
        }

        btnDemoShipper.setOnClickListener {
            etUsername.setText("shipper_nam")
            etPassword.setText("123456")
            loginAsRole("shipper_nam", "SHIPPER")
        }

        btnGoRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }
    private fun loginAsRole(username: String, role: String) {
        getSharedPreferences("smartfood_prefs", MODE_PRIVATE)
            .edit()
            .putString("username", username)
            .putString("role", role)
            .apply()
        when (role) {
            "CUSTOMER" -> {
                startActivity(Intent(this, DashboardActivity::class.java))
                finish()
            }
            else -> {
                Toast.makeText(this, "Logged in as $username ($role)", Toast.LENGTH_SHORT).show()
            }
        }
    }
}