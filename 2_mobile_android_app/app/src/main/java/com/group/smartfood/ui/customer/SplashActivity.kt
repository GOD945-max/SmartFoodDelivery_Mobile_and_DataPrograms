package com.group.smartfood.ui.customer

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.R
import com.group.smartfood.ui.auth.PartnerHandoffActivity
import com.group.smartfood.utils.SessionManager

class SplashActivity : AppCompatActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private val routeRunnable = Runnable { routeNext() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        handler.postDelayed(routeRunnable, 900L)
    }

    override fun onDestroy() {
        handler.removeCallbacks(routeRunnable)
        super.onDestroy()
    }

    private fun routeNext() {
        if (isFinishing || isDestroyed) return
        val session = SessionManager(this)
        val nextIntent = if (session.isLoggedIn()) {
            when (session.getUserRole().uppercase()) {
                "CUSTOMER" -> Intent(this, DashboardActivity::class.java)
                "RESTAURANT", "SHIPPER" -> PartnerHandoffActivity.createPartnerIntent(this)
                else -> Intent(this, OnboardingActivity::class.java)
            }
        } else {
            Intent(this, OnboardingActivity::class.java)
        }
        startActivity(nextIntent)
        finish()
    }
}
