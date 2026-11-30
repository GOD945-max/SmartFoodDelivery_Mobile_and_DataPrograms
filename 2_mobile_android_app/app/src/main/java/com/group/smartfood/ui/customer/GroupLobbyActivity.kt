package com.group.smartfood.ui.customer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.MenuItemDto
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.UiFormatters
import kotlinx.coroutines.launch

class GroupLobbyActivity : AppCompatActivity() {

    private lateinit var sessionManager: SessionManager
    private lateinit var containerLobbyMembers: LinearLayout
    private lateinit var tvMemberCountHeader: TextView
    private lateinit var tvLobbyTotalAmount: TextView
    private lateinit var tvLobbyRoomName: TextView
    private lateinit var tvLobbyRestaurant: TextView
    private lateinit var tvLobbyRoomCode: TextView
    private lateinit var tvLobbyCutoff: TextView
    private lateinit var tvLobbyPaymentBadge: TextView
    private lateinit var tvLobbyRealtimeStatus: TextView

    private var restaurantMenuItems: List<MenuItemDto> = emptyList()

    private val onGroupChanged: () -> Unit = {
        renderRoomHeader()
        renderMembers()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_lobby)

        sessionManager = SessionManager(this)

        if (GroupOrderManager.roomCode.isBlank()) {
            GroupOrderManager.roomCode = GroupOrderManager.generateSixCharCode()
            val defaultRest = SeedFallbackData.getRestaurantById(GroupOrderManager.restaurantId)
                ?: SeedFallbackData.restaurants.first()
            GroupOrderManager.restaurantId = defaultRest.id
            GroupOrderManager.restaurantName = defaultRest.name
            GroupOrderManager.isFreeship = defaultRest.isFreeship
        }

        findViewById<TextView>(R.id.btnBackLobby).setOnClickListener { finish() }
        tvLobbyRoomName = findViewById(R.id.tvLobbyRoomName)
        tvLobbyRestaurant = findViewById(R.id.tvLobbyRestaurant)
        tvLobbyRoomCode = findViewById(R.id.tvLobbyRoomCode)
        tvLobbyCutoff = findViewById(R.id.tvLobbyCutoff)
        tvLobbyPaymentBadge = findViewById(R.id.tvLobbyPaymentBadge)
        tvLobbyRealtimeStatus = findViewById(R.id.tvLobbyRealtimeStatus)
        containerLobbyMembers = findViewById(R.id.containerLobbyMembers)
        tvMemberCountHeader = findViewById(R.id.tvMemberCountHeader)
        tvLobbyTotalAmount = findViewById(R.id.tvLobbyTotalAmount)

        findViewById<TextView>(R.id.btnShareRoomCode).setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Mã phòng SmartFood", GroupOrderManager.roomCode))
            Toast.makeText(this, "Đã sao chép mã phòng: ${GroupOrderManager.roomCode}", Toast.LENGTH_SHORT).show()
        }

        findViewById<TextView>(R.id.btnAddDemoFriend).setOnClickListener {
            val added = GroupOrderManager.addDemoFriendOrder(restaurantMenuItems)
            if (added != null) {
                Toast.makeText(
                    this,
                    "Đã thêm món mẫu: ${added.memberName} chọn ${added.itemName}",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                Toast.makeText(this, "Không tìm thấy món khả dụng cho quán này", Toast.LENGTH_SHORT).show()
            }
        }

        findViewById<MaterialButton>(R.id.btnAddMyItems).setOnClickListener {
            val intent = Intent(this, RestaurantMenuActivity::class.java).apply {
                putExtra("RESTAURANT_ID", GroupOrderManager.restaurantId)
                putExtra("RESTAURANT_NAME", GroupOrderManager.restaurantName)
                putExtra("IS_GROUP_ORDER", true)
                putExtra("ROOM_CODE", GroupOrderManager.roomCode)
            }
            startActivity(intent)
        }

        findViewById<MaterialButton>(R.id.btnLockAndCheckout).setOnClickListener {
            if (GroupOrderManager.memberOrders.isEmpty()) {
                Toast.makeText(
                    this,
                    "Vui lòng thêm ít nhất 1 món trước khi chốt phòng & chia tiền",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            val intent = Intent(this, GroupSplitActivity::class.java).apply {
                putExtra("IS_GROUP_ORDER", true)
                putExtra("ROOM_CODE", GroupOrderManager.roomCode)
            }
            startActivity(intent)
        }

        prefetchRestaurantMenu()
        renderRoomHeader()
        renderMembers()
    }

    override fun onStart() {
        super.onStart()
        GroupOrderManager.addChangeListener(onGroupChanged)
        renderRoomHeader()
        renderMembers()
    }

    override fun onStop() {
        super.onStop()
        GroupOrderManager.removeChangeListener(onGroupChanged)
    }

    override fun onResume() {
        super.onResume()
        renderRoomHeader()
        renderMembers()
    }

    private fun prefetchRestaurantMenu() {
        val repo = CustomerApiRepository(sessionManager)
        lifecycleScope.launch {
            val res = repo.getMenu(GroupOrderManager.restaurantId, allowOfflineFallback = true)
            if (res is ApiResult.Success) {
                restaurantMenuItems = res.data.allItems
                GroupOrderManager.cacheMenuItems(restaurantMenuItems)
                renderMembers()
            } else {
                restaurantMenuItems = SeedFallbackData.getMenu(GroupOrderManager.restaurantId)?.allItems.orEmpty()
                GroupOrderManager.cacheMenuItems(restaurantMenuItems)
            }
        }
    }

    private fun renderRoomHeader() {
        tvLobbyRoomName.text = GroupOrderManager.roomName
        tvLobbyRestaurant.text = GroupOrderManager.restaurantName
        tvLobbyRoomCode.text = "MÃ PHÒNG: ${GroupOrderManager.roomCode}"
        tvLobbyCutoff.text = "Chốt: ${GroupOrderManager.cutoffTime}"
        tvLobbyPaymentBadge.text = if (GroupOrderManager.paymentMode == GroupOrderManager.PAYMENT_HOST_PAYS) {
            "Thanh toán: Chủ phòng trả tất cả"
        } else {
            "Thanh toán: Tự trả (Self-pay)"
        }

        if (GroupOrderManager.isRealtimeSynced && GroupOrderManager.isSocketConnected()) {
            tvLobbyRealtimeStatus.text = "● Realtime"
            tvLobbyRealtimeStatus.setBackgroundResource(R.drawable.bg_tv4_badge_green)
            tvLobbyRealtimeStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success))
        } else {
            tvLobbyRealtimeStatus.text = "● Nội bộ"
            tvLobbyRealtimeStatus.setBackgroundResource(R.drawable.bg_tv4_badge_orange)
            tvLobbyRealtimeStatus.setTextColor(ContextCompat.getColor(this, R.color.brand_primary))
        }
    }

    private fun renderMembers() {
        containerLobbyMembers.removeAllViews()
        val orders = GroupOrderManager.memberOrders
        val totalQty = GroupOrderManager.getTotalQuantity()
        val memberCount = GroupOrderManager.getUniqueMemberNames().size.coerceAtLeast(1)
        tvMemberCountHeader.text = "THÀNH VIÊN ($memberCount) • $totalQty MÓN"
        tvLobbyTotalAmount.text = UiFormatters.formatVnd(GroupOrderManager.getTotalAmount())

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        if (orders.isEmpty()) {
            val emptyCard = TextView(this).apply {
                text = "Chưa có món nào trong phòng nhóm.\nNhấn \"Thêm món của tôi\" hoặc \"+ Thêm món bạn mẫu\" để bắt đầu chọn món!"
                textSize = 14f
                setTextColor(ContextCompat.getColor(this@GroupLobbyActivity, R.color.text_secondary))
                gravity = Gravity.CENTER
                setBackgroundResource(R.drawable.bg_tv4_card)
                setPadding(dp(20), dp(28), dp(20), dp(28))
            }
            containerLobbyMembers.addView(emptyCard)
            return
        }

        val currentUserId = sessionManager.getUserId()
        val isCurrentUserHost = currentUserId > 0 && currentUserId == GroupOrderManager.hostUserId

        for (order in orders) {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_tv4_card)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(10) }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tvName = TextView(this).apply {
                text = if (order.isHost) "${order.memberName} ★" else order.memberName
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@GroupLobbyActivity, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvPrice = TextView(this).apply {
                text = UiFormatters.formatVnd(order.lineTotal)
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@GroupLobbyActivity, R.color.brand_primary))
            }
            topRow.addView(tvName)
            topRow.addView(tvPrice)
            card.addView(topRow)

            val tvItem = TextView(this).apply {
                text = "${order.quantity}x ${order.itemName}"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(this@GroupLobbyActivity, R.color.text_primary))
                setPadding(0, dp(6), 0, 0)
            }
            card.addView(tvItem)

            if (order.optionsSummary.isNotBlank()) {
                val tvOpts = TextView(this).apply {
                    text = order.optionsSummary
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(this@GroupLobbyActivity, R.color.text_secondary))
                    setPadding(0, dp(3), 0, 0)
                }
                card.addView(tvOpts)
            }

            if (!order.kitchenNote.isNullOrBlank()) {
                val tvNote = TextView(this).apply {
                    text = "Ghi chú bếp: ${order.kitchenNote}"
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(this@GroupLobbyActivity, R.color.brand_primary_dark))
                    setPadding(0, dp(3), 0, 0)
                }
                card.addView(tvNote)
            }

            val canRemove = order.lineId.startsWith("local_") ||
                order.lineId.startsWith("demo_") ||
                isCurrentUserHost ||
                (currentUserId > 0 && order.userId == currentUserId) ||
                order.userId == 0

            if (canRemove) {
                val bottomRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                    setPadding(0, dp(8), 0, 0)
                }
                val btnRemove = TextView(this).apply {
                    text = "Xóa món"
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(ContextCompat.getColor(this@GroupLobbyActivity, R.color.status_error))
                    setBackgroundResource(R.drawable.bg_tv4_badge_gray)
                    setPadding(dp(10), dp(4), dp(10), dp(4))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        GroupOrderManager.removeOrderLine(order.lineId) { ok, err ->
                            if (!ok && !err.isNullOrBlank()) {
                                Toast.makeText(this@GroupLobbyActivity, err, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                bottomRow.addView(btnRemove)
                card.addView(bottomRow)
            }

            containerLobbyMembers.addView(card)
        }
    }
}
