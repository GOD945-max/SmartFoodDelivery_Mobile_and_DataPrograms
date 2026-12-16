package com.group.smartfood.ui.auth

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.utils.SessionManager

/**
 * Clean handoff screen displayed for RESTAURANT / SHIPPER roles when TV5 PartnerMainActivity
 * has not yet been merged into the current build.
 */
class PartnerHandoffActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_partner_handoff)

        val session = SessionManager(this)
        val role = session.getUserRole().ifBlank { "PARTNER" }
        val username = session.getUsername().ifBlank { "user#${session.getUserId()}" }
        val fullName = session.getFullName().ifBlank { username }
        val restaurantId = session.getRestaurantId()
        val hasJwt = session.getJwtToken().isNotBlank()

        findViewById<TextView>(R.id.tvPartnerRoleBadge).text = role
        findViewById<TextView>(R.id.tvJwtActiveBadge).text =
            if (hasJwt) "JWT Active" else "Chưa có JWT"
        findViewById<TextView>(R.id.tvPartnerWelcome).text = when (role.uppercase()) {
            "RESTAURANT" -> "Xin chào Chủ quán, $fullName"
            "SHIPPER" -> "Xin chào Tài xế, $fullName"
            else -> "Xin chào Đối tác, $fullName"
        }
        findViewById<TextView>(R.id.tvPartnerRoleValue).text = role
        findViewById<TextView>(R.id.tvPartnerUsername).text = "$username (ID #${session.getUserId()})"
        findViewById<TextView>(R.id.tvPartnerFullName).text = fullName
        findViewById<TextView>(R.id.tvPartnerRestaurantId).text =
            restaurantId?.let { "#$it" } ?: "Không áp dụng"
        findViewById<TextView>(R.id.tvPartnerTokenInfo).text =
            if (hasJwt) "Đang hoạt động (${session.getJwtToken().take(16)}…)" else "Không hợp lệ"

        findViewById<MaterialButton>(R.id.btnPartnerLogout).setOnClickListener {
            session.clearSession()
            val intent = Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }
    }

    companion object {
        private const val PARTNER_MAIN_CLASS =
            "com.group.smartfood.tv5.PartnerMainActivity"
        private const val SHIPPER_MAIN_CLASS =
            "com.group.smartfood.tv5.ShipperMainActivity"

        /**
         * Routes RESTAURANT / SHIPPER users to TV5 PartnerMainActivity / ShipperMainActivity
         * when merged and registered, otherwise gracefully falls back to PartnerHandoffActivity.
         */
        fun createPartnerIntent(context: Context): Intent {
            val targetClassName = when (SessionManager(context).getUserRole().uppercase()) {
                "SHIPPER" -> SHIPPER_MAIN_CLASS
                else -> PARTNER_MAIN_CLASS
            }
            return try {
                val partnerClass = Class.forName(targetClassName)
                val partnerIntent = Intent(context, partnerClass)
                if (context.packageManager.resolveActivity(partnerIntent, 0) != null) {
                    partnerIntent
                } else {
                    Intent(context, PartnerHandoffActivity::class.java)
                }
            } catch (_: ClassNotFoundException) {
                Intent(context, PartnerHandoffActivity::class.java)
            }
        }
    }
}
