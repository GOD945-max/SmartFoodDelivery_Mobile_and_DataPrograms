package com.group.smartfood.ui.customer

import android.app.TimePickerDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.RestaurantDto
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.utils.SessionManager
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class GroupOrderActivity : AppCompatActivity() {

    private var selectedMode: String = GroupOrderManager.PAYMENT_SELF_PAY
    private var selectedCutoff: String = "12:30"
    private var restaurants: List<RestaurantDto> = SeedFallbackData.restaurants

    private lateinit var sessionManager: SessionManager
    private lateinit var spinnerRestaurant: Spinner
    private lateinit var tvSelectedRestaurantMeta: TextView
    private lateinit var btnCreateGroupRoom: MaterialButton
    private lateinit var btnJoinGroupRoom: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_order)

        sessionManager = SessionManager(this)

        findViewById<TextView>(R.id.btnBackGroupConfig).setOnClickListener { finish() }

        val btnTabCreate = findViewById<TextView>(R.id.btnTabCreateRoom)
        val btnTabJoin = findViewById<TextView>(R.id.btnTabJoinRoom)
        val layoutCreate = findViewById<LinearLayout>(R.id.layoutCreateRoomSection)
        val layoutJoin = findViewById<LinearLayout>(R.id.layoutJoinRoomSection)

        val etRoomName = findViewById<EditText>(R.id.etRoomName)
        spinnerRestaurant = findViewById(R.id.spinnerRestaurant)
        tvSelectedRestaurantMeta = findViewById(R.id.tvSelectedRestaurantMeta)
        val btnModeSelfPay = findViewById<TextView>(R.id.btnModeSelfPay)
        val btnModeHostPays = findViewById<TextView>(R.id.btnModeHostPays)
        val tvPaymentModeDesc = findViewById<TextView>(R.id.tvPaymentModeDesc)
        val tvSelectedCutoff = findViewById<TextView>(R.id.tvSelectedCutoff)
        val btnPickCutoffTime = findViewById<MaterialButton>(R.id.btnPickCutoffTime)
        btnCreateGroupRoom = findViewById(R.id.btnCreateGroupRoom)

        val etJoinRoomCode = findViewById<EditText>(R.id.etJoinRoomCode)
        val etJoinDisplayName = findViewById<EditText>(R.id.etJoinDisplayName)
        btnJoinGroupRoom = findViewById(R.id.btnJoinGroupRoom)

        val defaultUserName = sessionManager.getFullName()
            .ifBlank { sessionManager.getUsername() }
            .ifBlank { "Bạn" }
        etJoinDisplayName.setText(defaultUserName)

        fun setActiveTab(isCreate: Boolean) {
            layoutCreate.visibility = if (isCreate) View.VISIBLE else View.GONE
            layoutJoin.visibility = if (isCreate) View.GONE else View.VISIBLE
            btnTabCreate.setBackgroundResource(if (isCreate) R.drawable.bg_tv4_chip_active else R.drawable.bg_tv4_chip_inactive)
            btnTabCreate.setTextColor(if (isCreate) Color.WHITE else ContextCompat.getColor(this, R.color.text_primary))
            btnTabJoin.setBackgroundResource(if (!isCreate) R.drawable.bg_tv4_chip_active else R.drawable.bg_tv4_chip_inactive)
            btnTabJoin.setTextColor(if (!isCreate) Color.WHITE else ContextCompat.getColor(this, R.color.text_primary))
        }

        btnTabCreate.setOnClickListener { setActiveTab(true) }
        btnTabJoin.setOnClickListener { setActiveTab(false) }

        fun updateModeUi() {
            val isSelfPay = selectedMode == GroupOrderManager.PAYMENT_SELF_PAY
            btnModeSelfPay.setBackgroundResource(if (isSelfPay) R.drawable.bg_tv4_chip_active else R.drawable.bg_tv4_chip_inactive)
            btnModeSelfPay.setTextColor(if (isSelfPay) Color.WHITE else ContextCompat.getColor(this, R.color.text_primary))
            btnModeHostPays.setBackgroundResource(if (!isSelfPay) R.drawable.bg_tv4_chip_active else R.drawable.bg_tv4_chip_inactive)
            btnModeHostPays.setTextColor(if (!isSelfPay) Color.WHITE else ContextCompat.getColor(this, R.color.text_primary))
            tvPaymentModeDesc.text = if (isSelfPay) {
                "Mỗi thành viên tự thanh toán phần món của mình qua mã VietQR sau khi chia ưu đãi."
            } else {
                "Chủ phòng đại diện thanh toán toàn bộ hóa đơn nhóm khi chốt đơn."
            }
        }

        btnModeSelfPay.setOnClickListener {
            selectedMode = GroupOrderManager.PAYMENT_SELF_PAY
            updateModeUi()
        }
        btnModeHostPays.setOnClickListener {
            selectedMode = GroupOrderManager.PAYMENT_HOST_PAYS
            updateModeUi()
        }
        updateModeUi()

        tvSelectedCutoff.text = "Chốt đơn lúc: $selectedCutoff"
        btnPickCutoffTime.setOnClickListener {
            val cal = Calendar.getInstance()
            TimePickerDialog(
                this,
                { _, hour, minute ->
                    selectedCutoff = String.format(Locale.US, "%02d:%02d", hour, minute)
                    tvSelectedCutoff.text = "Chốt đơn lúc: $selectedCutoff"
                },
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                true
            ).show()
        }

        bindRestaurantsSpinner(restaurants)
        loadRealRestaurants()

        btnCreateGroupRoom.setOnClickListener {
            val selectedIdx = spinnerRestaurant.selectedItemPosition.coerceIn(0, (restaurants.size - 1).coerceAtLeast(0))
            val chosenRestaurant = restaurants.getOrNull(selectedIdx) ?: SeedFallbackData.restaurants.first()
            val roomTitle = etRoomName.text?.toString()?.trim().orEmpty().ifBlank { "Nhóm Ăn Trưa" }

            btnCreateGroupRoom.isEnabled = false
            btnCreateGroupRoom.text = "Đang tạo phòng..."

            GroupOrderManager.createRoom(
                restaurantId = chosenRestaurant.id,
                restaurantName = chosenRestaurant.name,
                isFreeship = chosenRestaurant.isFreeship,
                roomName = roomTitle,
                paymentMode = selectedMode,
                cutoffTime = selectedCutoff,
                displayName = defaultUserName,
                currentUserId = sessionManager.getUserId().coerceAtLeast(0),
                jwt = sessionManager.getJwtToken()
            ) { code, isRealtime, notice ->
                btnCreateGroupRoom.isEnabled = true
                btnCreateGroupRoom.text = "Tạo phòng mới & Vào sảnh →"

                val toastMsg = when {
                    isRealtime -> "Đã tạo phòng realtime: $code"
                    !notice.isNullOrBlank() -> "Mã phòng $code ($notice)"
                    else -> "Đã tạo phòng: $code"
                }
                Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, GroupLobbyActivity::class.java))
            }
        }

        btnJoinGroupRoom.setOnClickListener {
            val code = etJoinRoomCode.text?.toString()?.trim()?.uppercase(Locale.US).orEmpty()
            val displayName = etJoinDisplayName.text?.toString()?.trim().orEmpty().ifBlank { defaultUserName }
            if (code.length < 4) {
                Toast.makeText(this, "Vui lòng nhập mã phòng hợp lệ", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            btnJoinGroupRoom.isEnabled = false
            btnJoinGroupRoom.text = "Đang tham gia phòng..."

            GroupOrderManager.joinRoom(
                code = code,
                displayName = displayName,
                jwt = sessionManager.getJwtToken()
            ) { success, errorMessage ->
                btnJoinGroupRoom.isEnabled = true
                btnJoinGroupRoom.text = "Tham gia phòng ngay →"
                if (success) {
                    Toast.makeText(this, "Đã tham gia phòng $code", Toast.LENGTH_SHORT).show()
                    startActivity(Intent(this, GroupLobbyActivity::class.java))
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Không thể tham gia phòng")
                        .setMessage(errorMessage ?: "Không tìm thấy phòng $code hoặc mất kết nối máy chủ.")
                        .setPositiveButton("Đóng", null)
                        .show()
                }
            }
        }
    }

    private fun loadRealRestaurants() {
        val repo = CustomerApiRepository(sessionManager)
        lifecycleScope.launch {
            when (val res = repo.getRestaurants(
                lat = sessionManager.getDeliveryLat(),
                lng = sessionManager.getDeliveryLng(),
                allowOfflineFallback = true
            )) {
                is ApiResult.Success -> {
                    if (res.data.isNotEmpty()) {
                        restaurants = res.data
                        bindRestaurantsSpinner(restaurants)
                    }
                }
                is ApiResult.Error -> {
                    restaurants = SeedFallbackData.restaurants
                    bindRestaurantsSpinner(restaurants)
                }
            }
        }
    }

    private fun bindRestaurantsSpinner(list: List<RestaurantDto>) {
        val names = list.map { it.name }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, names)
        spinnerRestaurant.adapter = adapter
        spinnerRestaurant.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val r = list.getOrNull(position) ?: return
                val shipLabel = if (r.isFreeship) "Freeship" else "Phí giao 15.000 đ"
                tvSelectedRestaurantMeta.text = String.format(
                    Locale.US,
                    "★ %.2f • %d phút • %s • %s",
                    r.rating,
                    r.prepTimeMinutes,
                    shipLabel,
                    r.address
                )
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }
    }
}
