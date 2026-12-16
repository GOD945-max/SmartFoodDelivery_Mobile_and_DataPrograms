package com.group.smartfood.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.OrderDto
import com.group.smartfood.data.local_room.CartRepository
import com.group.smartfood.ui.auth.LoginActivity
import com.group.smartfood.utils.CustomerSocketClient
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.UiFormatters
import kotlinx.coroutines.launch

class CustomerOrdersActivity : AppCompatActivity() {

    private lateinit var sessionManager: SessionManager
    private lateinit var apiRepository: CustomerApiRepository
    private lateinit var cartRepository: CartRepository
    private lateinit var ordersAdapter: CustomerOrdersAdapter
    private var socketClient: CustomerSocketClient? = null

    private lateinit var btnBackOrders: TextView
    private lateinit var tvSocketStatusBadge: TextView
    private lateinit var swipeRefreshOrders: SwipeRefreshLayout
    private lateinit var rvCustomerOrders: RecyclerView
    private lateinit var layoutOrdersEmpty: LinearLayout
    private lateinit var tvOrdersEmptyTitle: TextView
    private lateinit var tvOrdersEmptyDesc: TextView
    private lateinit var btnOrdersEmptyAction: MaterialButton
    private lateinit var bottomNavOrders: BottomNavigationView

    private var highlightOrderId: Int = -1
    private var hasScrolledToHighlight: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_customer_orders)

        sessionManager = SessionManager(this)
        apiRepository = CustomerApiRepository(sessionManager)
        cartRepository = CartRepository(this)

        highlightOrderId = intent.getIntExtra(EXTRA_HIGHLIGHT_ORDER_ID, -1)
        val passedPaymentMethod = intent.getStringExtra(EXTRA_PAYMENT_METHOD)
        if (highlightOrderId > 0 && !passedPaymentMethod.isNullOrBlank()) {
            CartActivity.saveOrderPaymentMethod(this, highlightOrderId, passedPaymentMethod)
        }

        bindViews()
        setupRecyclerView()
        setupBottomNav()
        observeCartBadge()
        loadOrders(showSpinner = true)
    }

    override fun onStart() {
        super.onStart()
        connectRealtimeSocket()
    }

    override fun onResume() {
        super.onResume()
        bottomNavOrders.selectedItemId = R.id.nav_orders
    }

    override fun onStop() {
        super.onStop()
        socketClient?.disconnect()
        socketClient = null
    }

    private fun bindViews() {
        btnBackOrders = findViewById(R.id.btnBackOrders)
        tvSocketStatusBadge = findViewById(R.id.tvSocketStatusBadge)
        swipeRefreshOrders = findViewById(R.id.swipeRefreshOrders)
        rvCustomerOrders = findViewById(R.id.rvCustomerOrders)
        layoutOrdersEmpty = findViewById(R.id.layoutOrdersEmpty)
        tvOrdersEmptyTitle = findViewById(R.id.tvOrdersEmptyTitle)
        tvOrdersEmptyDesc = findViewById(R.id.tvOrdersEmptyDesc)
        btnOrdersEmptyAction = findViewById(R.id.btnOrdersEmptyAction)
        bottomNavOrders = findViewById(R.id.bottomNavOrders)

        btnBackOrders.setOnClickListener { finish() }

        swipeRefreshOrders.setColorSchemeColors(
            ContextCompat.getColor(this, R.color.brand_primary)
        )
        swipeRefreshOrders.setOnRefreshListener {
            loadOrders(showSpinner = false)
        }
    }

    private fun setupRecyclerView() {
        ordersAdapter = CustomerOrdersAdapter(
            onDetailQrClick = { order -> openOrderDetailDialog(order) },
            onCancelClick = { order -> showCancelOrderDialog(order) }
        )
        rvCustomerOrders.layoutManager = LinearLayoutManager(this)
        rvCustomerOrders.adapter = ordersAdapter
    }

    private fun setupBottomNav() {
        bottomNavOrders.selectedItemId = R.id.nav_orders
        bottomNavOrders.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> {
                    val intent = Intent(this, DashboardActivity::class.java)
                    intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    startActivity(intent)
                    true
                }
                R.id.nav_orders -> true
                R.id.nav_group -> {
                    startActivity(Intent(this, GroupOrderActivity::class.java))
                    true
                }
                R.id.nav_cart -> {
                    startActivity(Intent(this, CartActivity::class.java))
                    true
                }
                else -> false
            }
        }
    }

    private fun observeCartBadge() {
        cartRepository.totalQuantityLiveData.observe(this) { totalQty ->
            val count = totalQty ?: 0
            if (count > 0) {
                val badge = bottomNavOrders.getOrCreateBadge(R.id.nav_cart)
                badge.isVisible = true
                badge.number = count
                badge.backgroundColor = ContextCompat.getColor(this, R.color.brand_primary)
                badge.badgeTextColor = ContextCompat.getColor(this, R.color.surface_card)
            } else {
                bottomNavOrders.removeBadge(R.id.nav_cart)
            }
        }
    }

    private fun connectRealtimeSocket() {
        val jwt = sessionManager.getJwtToken()
        if (!sessionManager.isLoggedIn() || jwt.isBlank()) {
            updateSocketBadge(connected = false, label = "Chưa đăng nhập")
            return
        }

        updateSocketBadge(connected = false, label = "● Đang kết nối")
        val client = CustomerSocketClient(jwt = jwt)
        client.onOrderStatusChanged { event ->
            val updatedIndex = ordersAdapter.updateOrderStatus(event.orderId, event.newStatus)
            val label = UiFormatters.orderStatusLabel(event.newStatus)
            Toast.makeText(
                this,
                "Đơn #${event.orderId}: $label",
                Toast.LENGTH_SHORT
            ).show()

            val openDialog = supportFragmentManager.findFragmentByTag(OrderDetailQrDialog.TAG) as? OrderDetailQrDialog
            if (openDialog != null && openDialog.getTargetOrderId() == event.orderId) {
                openDialog.applyLiveStatusUpdate(event.newStatus)
            }

            if (updatedIndex < 0) {
                loadOrders(showSpinner = false)
            }
        }

        client.connect(
            onConnected = {
                updateSocketBadge(connected = true, label = "● Live")
            },
            onError = {
                updateSocketBadge(connected = false, label = "● Offline")
            }
        )
        socketClient = client
    }

    private fun updateSocketBadge(connected: Boolean, label: String) {
        tvSocketStatusBadge.text = label
        if (connected) {
            tvSocketStatusBadge.setBackgroundResource(R.drawable.bg_tv4_badge_green)
            tvSocketStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.status_success))
        } else {
            tvSocketStatusBadge.setBackgroundResource(R.drawable.bg_tv4_badge_gray)
            tvSocketStatusBadge.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        }
    }

    private fun loadOrders(showSpinner: Boolean) {
        if (!sessionManager.isLoggedIn()) {
            swipeRefreshOrders.isRefreshing = false
            showEmptyState(
                title = "Vui lòng đăng nhập",
                description = "Đăng nhập tài khoản khách hàng để xem đơn hàng và theo dõi trạng thái realtime.",
                buttonText = "Đăng nhập ngay",
                onAction = {
                    startActivity(Intent(this, LoginActivity::class.java))
                }
            )
            return
        }

        if (showSpinner) {
            swipeRefreshOrders.isRefreshing = true
        }

        val customerId = sessionManager.getUserId()
        lifecycleScope.launch {
            when (val result = apiRepository.getCustomerOrders(customerId)) {
                is ApiResult.Success -> {
                    swipeRefreshOrders.isRefreshing = false
                    val list = result.data
                    if (list.isEmpty()) {
                        ordersAdapter.submitOrders(emptyList(), highlightOrderId)
                        showEmptyState(
                            title = "Chưa có đơn hàng nào",
                            description = "Đặt món ngay để theo dõi tiến trình giao hàng realtime và nhận mã QR xác thực.",
                            buttonText = "Đặt món ngay",
                            onAction = {
                                val intent = Intent(this@CustomerOrdersActivity, DashboardActivity::class.java)
                                intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                startActivity(intent)
                            }
                        )
                    } else {
                        layoutOrdersEmpty.visibility = View.GONE
                        rvCustomerOrders.visibility = View.VISIBLE
                        ordersAdapter.submitOrders(list, highlightOrderId)

                        if (highlightOrderId > 0 && !hasScrolledToHighlight) {
                            val pos = ordersAdapter.findOrderPosition(highlightOrderId)
                            if (pos >= 0) {
                                hasScrolledToHighlight = true
                                rvCustomerOrders.scrollToPosition(pos)
                            }
                        }
                    }
                }
                is ApiResult.Error -> {
                    swipeRefreshOrders.isRefreshing = false
                    Toast.makeText(
                        this@CustomerOrdersActivity,
                        result.message,
                        Toast.LENGTH_LONG
                    ).show()
                    if (ordersAdapter.itemCount == 0) {
                        showEmptyState(
                            title = "Không thể tải danh sách đơn",
                            description = result.message,
                            buttonText = "Thử lại",
                            onAction = { loadOrders(showSpinner = true) }
                        )
                    }
                }
            }
        }
    }

    private fun showEmptyState(
        title: String,
        description: String,
        buttonText: String,
        onAction: () -> Unit
    ) {
        rvCustomerOrders.visibility = View.GONE
        layoutOrdersEmpty.visibility = View.VISIBLE
        tvOrdersEmptyTitle.text = title
        tvOrdersEmptyDesc.text = description
        btnOrdersEmptyAction.text = buttonText
        btnOrdersEmptyAction.setOnClickListener { onAction() }
    }

    private fun openOrderDetailDialog(order: OrderDto) {
        val savedPm = CartActivity.getSavedOrderPaymentMethod(this, order.id)
        val dialog = OrderDetailQrDialog.newInstance(order, savedPm)
        dialog.show(supportFragmentManager, OrderDetailQrDialog.TAG)
    }

    private fun showCancelOrderDialog(order: OrderDto) {
        val density = resources.displayMetrics.density
        val padH = (20 * density).toInt()
        val padV = (10 * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padH, padV, padH, padV)
        }

        val tvMessage = TextView(this).apply {
            text = "Bạn chắc chắn muốn hủy đơn #${order.id}? Tồn kho món ăn và lượt mã giảm giá (nếu có) sẽ được hoàn trả tự động."
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
        }

        val etReason = EditText(this).apply {
            hint = "Nhập lý do hủy đơn (VD: Đổi ý, đặt nhầm món)"
            setBackgroundResource(R.drawable.bg_tv4_input)
            setPadding((12 * density).toInt(), (10 * density).toInt(), (12 * density).toInt(), (10 * density).toInt())
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (12 * density).toInt()
            }
        }

        container.addView(tvMessage)
        container.addView(etReason)

        AlertDialog.Builder(this)
            .setTitle("Hủy đơn hàng #${order.id}?")
            .setView(container)
            .setPositiveButton("Xác nhận hủy") { _, _ ->
                val reason = etReason.text?.toString()?.trim().orEmpty()
                    .ifBlank { "Khách hàng hủy đơn" }
                executeCancelOrder(order.id, reason)
            }
            .setNegativeButton("Giữ đơn", null)
            .show()
    }

    private fun executeCancelOrder(orderId: Int, reason: String) {
        swipeRefreshOrders.isRefreshing = true
        lifecycleScope.launch {
            when (val result = apiRepository.cancelOrder(orderId, reason)) {
                is ApiResult.Success -> {
                    Toast.makeText(
                        this@CustomerOrdersActivity,
                        result.data,
                        Toast.LENGTH_LONG
                    ).show()
                    loadOrders(showSpinner = true)
                }
                is ApiResult.Error -> {
                    swipeRefreshOrders.isRefreshing = false
                    AlertDialog.Builder(this@CustomerOrdersActivity)
                        .setTitle("Không thể hủy đơn #$orderId")
                        .setMessage(result.message)
                        .setPositiveButton("Đóng", null)
                        .show()
                }
            }
        }
    }

    companion object {
        const val EXTRA_HIGHLIGHT_ORDER_ID = "HIGHLIGHT_ORDER_ID"
        const val EXTRA_PAYMENT_METHOD = "PAYMENT_METHOD"
    }
}
