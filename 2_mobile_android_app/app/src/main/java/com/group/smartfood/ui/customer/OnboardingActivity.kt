package com.group.smartfood.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.ui.auth.LoginActivity

class OnboardingActivity : AppCompatActivity() {

    private var currentSlide = 0

    private val badges = listOf(
        "GIAO NHANH QUẬN 1",
        "ĐẶT NHÓM THÔNG MINH",
        "THEO DÕI REALTIME & QR"
    )

    private val titles = listOf(
        "Giao nhanh chuẩn vị, ưu đãi mỗi ngày",
        "Đặt đơn nhóm & chia tiền tự động",
        "Thanh toán VietQR & theo dõi trực tiếp"
    )

    private val descriptions = listOf(
        "Khám phá Highlands Coffee, Phúc Long, Pizza 4P's và Cơm Tấm Sài Gòn với gợi ý voucher tiết kiệm nhất.",
        "Tạo phòng nhóm theo mã 6 ký tự, gom món thời gian thực và chia hóa đơn minh bạch cho từng thành viên.",
        "Tạo mã VietQR nhanh chóng, theo dõi tiến trình đơn hàng và hiển thị mã QR giao nhận an toàn."
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_onboarding)

        val tvSkip = findViewById<TextView>(R.id.tvSkip)
        val tvBadge = findViewById<TextView>(R.id.tvSlideBadge)
        val tvTitle = findViewById<TextView>(R.id.tvSlideTitle)
        val tvDesc = findViewById<TextView>(R.id.tvSlideDesc)
        val btnNext = findViewById<MaterialButton>(R.id.btnNext)
        val dots = listOf<View>(
            findViewById(R.id.dot1),
            findViewById(R.id.dot2),
            findViewById(R.id.dot3)
        )

        fun updateSlide() {
            tvBadge.text = badges[currentSlide]
            tvTitle.text = titles[currentSlide]
            tvDesc.text = descriptions[currentSlide]

            val density = resources.displayMetrics.density
            dots.forEachIndexed { index, dot ->
                val params = dot.layoutParams
                if (index == currentSlide) {
                    params.width = (24 * density).toInt()
                    dot.setBackgroundResource(R.drawable.bg_tv4_chip_active)
                } else {
                    params.width = (8 * density).toInt()
                    dot.setBackgroundResource(R.drawable.bg_tv4_chip_inactive)
                }
                dot.layoutParams = params
            }

            if (currentSlide == titles.lastIndex) {
                btnNext.text = "Bắt đầu"
                tvSkip.visibility = View.INVISIBLE
            } else {
                btnNext.text = "Tiếp theo"
                tvSkip.visibility = View.VISIBLE
            }
        }

        fun goToLogin() {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }

        btnNext.setOnClickListener {
            if (currentSlide < titles.lastIndex) {
                currentSlide++
                updateSlide()
            } else {
                goToLogin()
            }
        }

        tvSkip.setOnClickListener { goToLogin() }

        updateSlide()
    }
}
