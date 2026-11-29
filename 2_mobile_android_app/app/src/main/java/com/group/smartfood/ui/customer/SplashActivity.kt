package com.group.smartfood.ui.customer
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.R
import com.group.smartfood.ui.auth.LoginActivity
import com.group.smartfood.utils.AppConfig
class SplashActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        Handler(Looper.getMainLooper()).postDelayed({
            val prefs = getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE)
            val token = prefs.getString(AppConfig.KEY_JWT_TOKEN, null)
            val role = prefs.getString(AppConfig.KEY_USER_ROLE, "")

            val nextIntent = when {
                token.isNullOrBlank() -> Intent(this, OnboardingActivity::class.java)
                role == "CUSTOMER" -> Intent(this, DashboardActivity::class.java)
                else -> Intent(this, LoginActivity::class.java)
            }
            startActivity(nextIntent)
            finish()
        }, 1500)
    }
}