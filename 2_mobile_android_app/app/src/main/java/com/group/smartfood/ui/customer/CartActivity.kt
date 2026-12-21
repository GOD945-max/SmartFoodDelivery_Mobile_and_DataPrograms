package com.group.smartfood.ui.customer

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CreateOrderRequest
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.OrderDto
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.data.api.VoucherSuggestDto
import com.group.smartfood.data.local_room.CartItemEntity
import com.group.smartfood.data.local_room.CartRepository
import com.group.smartfood.ui.auth.LoginActivity
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.UiFormatters
import com.group.smartfood.utils.VietQrHelper
import kotlinx.coroutines.launch

class CartActivity : AppCompatActivity() {

    private lateinit var sessionManager: SessionManager
    private lateinit var cartRepository: CartRepository
    private lateinit var apiRepository: CustomerApiRepository
    private lateinit var cartAdapter: CartAdapter

    private lateinit var btnBackCart: TextView
    private lateinit var btnClearCart: TextView
    private lateinit var layoutEmptyCart: LinearLayout
    private lateinit var btnExploreFood: MaterialButton
    private lateinit var scrollViewCart: NestedScrollView
    private lateinit var layoutBottomBar: LinearLayout

    private lateinit var tvDeliveryAddress: TextView
    private lateinit var tvDeliveryRecipient: TextView
    private lateinit var btnChangeAddress: TextView

    private lateinit var tvCartRestaurantName: TextView
    private lateinit var tvCartItemCountBadge: TextView
    private lateinit var rvCartItems: RecyclerView
    private lateinit var cbCutlery: CheckBox

    private lateinit var etVoucherCode: EditText
    private lateinit var btnApplyVoucher: MaterialButton
    private lateinit var btnRemoveVoucher: TextView
    private lateinit var tvVoucherStatus: TextView
    private lateinit var llVoucherChips: LinearLayout

    private lateinit var optionVietQr: LinearLayout
    private lateinit var optionCod: LinearLayout
    private lateinit var rbVietQr: RadioButton
    private lateinit var rbCod: RadioButton

    private lateinit var tvSubtotal: TextView
    private lateinit var tvShippingFee: TextView
    private lateinit var tvDiscountLabel: TextView
    private lateinit var tvDiscountAmount: TextView
    private lateinit var tvSummaryTotal: TextView
    private lateinit var btnTv5Checkout: MaterialButton

    private lateinit var tvCartTotal: TextView
    private lateinit var pbPlaceOrder: ProgressBar
    private lateinit var btnPayCart: MaterialButton

    private var currentItems: List<CartItemEntity> = emptyList()
    private var suggestedVouchers: List<VoucherSuggestDto> = emptyList()
    private var selectedPaymentMethod: String = PAYMENT_VIETQR
    private var appliedVoucherCode: String? = null
    private var appliedDiscountAmount: Long = 0L
    private var lastVoucherFetchKey: Pair<Int, Long>? = null
    private var isPlacingOrder: Boolean = false

    private val addressLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val data = result.data
            val selectedAddress = data?.getStringExtra(AddressActivity.EXTRA_SELECTED_ADDRESS)
            if (!selectedAddress.isNullOrBlank()) {
                val lat = if (data.hasExtra(EXTRA_SELECTED_LAT)) {
                    data.getDoubleExtra(EXTRA_SELECTED_LAT, sessionManager.getDeliveryLat())
                } else {
                    sessionManager.getDeliveryLat()
                }
                val lng = if (data.hasExtra(EXTRA_SELECTED_LNG)) {
                    data.getDoubleExtra(EXTRA_SELECTED_LNG, sessionManager.getDeliveryLng())
                } else {
                    sessionManager.getDeliveryLng()
                }
                sessionManager.saveDeliveryAddress(selectedAddress, lat, lng)
            }
            renderDeliveryAddress()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cart)

        sessionManager = SessionManager(this)
        cartRepository = CartRepository(this)
        apiRepository = CustomerApiRepository(sessionManager)

        bindViews()
        setupRecyclerView()
        setupListeners()
        renderDeliveryAddress()
        updatePaymentMethodUi()
        observeRoomCart()
    }

    override fun onResume() {
        super.onResume()
        renderDeliveryAddress()
    }

    private fun bindViews() {
        btnBackCart = findViewById(R.id.btnBackCart)
        btnClearCart = findViewById(R.id.btnClearCart)
        layoutEmptyCart = findViewById(R.id.layoutEmptyCart)
        btnExploreFood = findViewById(R.id.btnExploreFood)
        scrollViewCart = findViewById(R.id.scrollViewCart)
        layoutBottomBar = findViewById(R.id.layoutBottomBar)

        tvDeliveryAddress = findViewById(R.id.tvDeliveryAddress)
        tvDeliveryRecipient = findViewById(R.id.tvDeliveryRecipient)
        btnChangeAddress = findViewById(R.id.btnChangeAddress)

        tvCartRestaurantName = findViewById(R.id.tvCartRestaurantName)
        tvCartItemCountBadge = findViewById(R.id.tvCartItemCountBadge)
        rvCartItems = findViewById(R.id.rvCartItems)
        cbCutlery = findViewById(R.id.cbCutlery)

        etVoucherCode = findViewById(R.id.etVoucherCode)
        btnApplyVoucher = findViewById(R.id.btnApplyVoucher)
        btnRemoveVoucher = findViewById(R.id.btnRemoveVoucher)
        tvVoucherStatus = findViewById(R.id.tvVoucherStatus)
        llVoucherChips = findViewById(R.id.llVoucherChips)

        optionVietQr = findViewById(R.id.optionVietQr)
        optionCod = findViewById(R.id.optionCod)
        rbVietQr = findViewById(R.id.rbVietQr)
        rbCod = findViewById(R.id.rbCod)

        tvSubtotal = findViewById(R.id.tvSubtotal)
        tvShippingFee = findViewById(R.id.tvShippingFee)
        tvDiscountLabel = findViewById(R.id.tvDiscountLabel)
        tvDiscountAmount = findViewById(R.id.tvDiscountAmount)
        tvSummaryTotal = findViewById(R.id.tvSummaryTotal)
        btnTv5Checkout = findViewById(R.id.btnTv5Checkout)

        tvCartTotal = findViewById(R.id.tvCartTotal)
        pbPlaceOrder = findViewById(R.id.pbPlaceOrder)
        btnPayCart = findViewById(R.id.btnPayCart)

        btnTv5Checkout.visibility = if (isTv5CheckoutAvailable()) View.VISIBLE else View.GONE
    }

    private fun setupRecyclerView() {
        cartAdapter = CartAdapter(
            onQuantityChanged = { item, newQty ->
                lifecycleScope.launch {
                    cartRepository.updateQuantity(item.id, newQty)
                }
            },
            onRemoveClick = { item ->
                lifecycleScope.launch {
                    cartRepository.removeItem(item.id)
                }
            }
        )
        rvCartItems.layoutManager = LinearLayoutManager(this)
        rvCartItems.adapter = cartAdapter
        rvCartItems.addItemDecoration(DividerItemDecoration(this, DividerItemDecoration.VERTICAL))
    }

    private fun setupListeners() {
        btnBackCart.setOnClickListener { finish() }

        btnExploreFood.setOnClickListener {
            val intent = Intent(this, DashboardActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            startActivity(intent)
            finish()
        }

        btnClearCart.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Xóa toàn bộ giỏ hàng?")
                .setMessage("Tất cả món ăn đang lưu trong giỏ sẽ bị xóa khỏi thiết bị.")
                .setPositiveButton("Xóa hết") { _, _ ->
                    lifecycleScope.launch {
                        cartRepository.clearCart()
                        clearAppliedVoucher(showFeedback = false)
                    }
                }
                .setNegativeButton("Hủy", null)
                .show()
        }

        btnChangeAddress.setOnClickListener {
            addressLauncher.launch(Intent(this, AddressActivity::class.java))
        }

        optionVietQr.setOnClickListener {
            selectedPaymentMethod = PAYMENT_VIETQR
            updatePaymentMethodUi()
        }

        optionCod.setOnClickListener {
            selectedPaymentMethod = PAYMENT_COD
            updatePaymentMethodUi()
        }

        btnApplyVoucher.setOnClickListener {
            val rawCode = etVoucherCode.text?.toString()?.trim()?.uppercase().orEmpty()
            if (rawCode.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập mã giảm giá", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            applyVoucherCode(rawCode, showToast = true)
        }

        btnRemoveVoucher.setOnClickListener {
            clearAppliedVoucher(showFeedback = true)
        }

        btnTv5Checkout.setOnClickListener {
            val intent = buildTv5CheckoutIntent(currentItems)
            if (intent != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, "Màn hình thanh toán nâng cao TV5 chưa được tích hợp", Toast.LENGTH_SHORT).show()
            }
        }

        btnPayCart.setOnClickListener {
            submitOrder()
        }
    }

    private fun observeRoomCart() {
        cartRepository.cartItemsLiveData.observe(this) { items ->
            currentItems = items
            cartAdapter.submitList(items)

            if (items.isEmpty()) {
                layoutEmptyCart.visibility = View.VISIBLE
                scrollViewCart.visibility = View.GONE
                layoutBottomBar.visibility = View.GONE
                btnClearCart.visibility = View.GONE
                tvCartTotal.text = UiFormatters.formatVnd(0L)
                lastVoucherFetchKey = null
                suggestedVouchers = emptyList()
                return@observe
            }

            layoutEmptyCart.visibility = View.GONE
            scrollViewCart.visibility = View.VISIBLE
            layoutBottomBar.visibility = View.VISIBLE
            btnClearCart.visibility = View.VISIBLE

            val first = items.first()
            val totalQty = items.sumOf { it.quantity }
            tvCartRestaurantName.text = first.restaurantName.ifBlank {
                SeedFallbackData.getRestaurantById(first.restaurantId)?.name ?: "Nhà hàng #${first.restaurantId}"
            }
            tvCartItemCountBadge.text = "$totalQty món"

            val subtotal = cartRepository.calculateSubtotal(items)
            val fetchKey = first.restaurantId to subtotal
            if (lastVoucherFetchKey != fetchKey) {
                lastVoucherFetchKey = fetchKey
                loadSuggestedVouchers(first.restaurantId, subtotal)
            } else {
                recalculateAppliedVoucherDiscount()
            }
            renderTotals(subtotal)
        }
    }

    private fun renderDeliveryAddress() {
        tvDeliveryAddress.text = sessionManager.getDeliveryAddress()
        val fullName = sessionManager.getFullName().ifBlank { sessionManager.getUsername() }
        val phone = sessionManager.getPhone()
        tvDeliveryRecipient.text = when {
            !sessionManager.isLoggedIn() -> "Chưa đăng nhập • Vui lòng đăng nhập để đặt đơn"
            phone.isNotBlank() -> "$fullName • $phone"
            fullName.isNotBlank() -> fullName
            else -> "Khách hàng SmartFood"
        }
    }

    private fun updatePaymentMethodUi() {
        val isVietQr = selectedPaymentMethod == PAYMENT_VIETQR
        rbVietQr.isChecked = isVietQr
        rbCod.isChecked = !isVietQr
        optionVietQr.setBackgroundResource(if (isVietQr) R.drawable.bg_tv4_card_pale else R.drawable.bg_tv4_card)
        optionCod.setBackgroundResource(if (!isVietQr) R.drawable.bg_tv4_card_pale else R.drawable.bg_tv4_card)
    }

    private fun loadSuggestedVouchers(restaurantId: Int, subtotal: Long) {
        lifecycleScope.launch {
            when (val result = apiRepository.suggestVouchers(restaurantId, subtotal, DEFAULT_SHIPPING_FEE)) {
                is ApiResult.Success -> {
                    suggestedVouchers = result.data
                    recalculateAppliedVoucherDiscount()
                    renderVoucherChips()
                    renderTotals(subtotal)
                }
                is ApiResult.Error -> {
                    suggestedVouchers = SeedFallbackData.suggestVouchers(restaurantId, subtotal, DEFAULT_SHIPPING_FEE)
                    recalculateAppliedVoucherDiscount()
                    renderVoucherChips()
                    renderTotals(subtotal)
                }
            }
        }
    }

    private fun renderVoucherChips() {
        llVoucherChips.removeAllViews()
        if (suggestedVouchers.isEmpty()) {
            val emptyChip = TextView(this).apply {
                text = "Hiện chưa có mã gợi ý"
                textSize = 12f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            }
            llVoucherChips.addView(emptyChip)
            return
        }

        val density = resources.displayMetrics.density
        val padH = (12 * density).toInt()
        val padV = (8 * density).toInt()
        val marginEnd = (8 * density).toInt()

        for (voucher in suggestedVouchers) {
            val isSelected = appliedVoucherCode.equals(voucher.code, ignoreCase = true)
            val chip = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(padH, padV, padH, padV)
                setBackgroundResource(
                    when {
                        isSelected -> R.drawable.bg_tv4_chip_active
                        voucher.isEligible -> R.drawable.bg_tv4_chip_inactive
                        else -> R.drawable.bg_tv4_badge_gray
                    }
                )
                alpha = if (voucher.isEligible || isSelected) 1f else 0.72f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    this.marginEnd = marginEnd
                }
                isClickable = true
                isFocusable = true
            }

            val tvCode = TextView(this).apply {
                text = voucher.code
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        if (isSelected) R.color.surface_card else R.color.text_primary
                    )
                )
            }

            val subLabel = when {
                voucher.isEligible && voucher.estimatedSaving > 0L ->
                    "Giảm ${UiFormatters.formatVnd(voucher.estimatedSaving)}" +
                        if (voucher.remainingUses == 1) " • Còn 1 lượt!" else ""
                voucher.isEligible -> "Đủ điều kiện"
                else -> voucher.note.ifBlank { "Chưa đủ điều kiện" }
            }

            val tvSub = TextView(this).apply {
                text = subLabel
                textSize = 11f
                setTextColor(
                    ContextCompat.getColor(
                        context,
                        when {
                            isSelected -> R.color.surface_card
                            voucher.isEligible -> R.color.brand_primary_dark
                            else -> R.color.text_secondary
                        }
                    )
                )
            }

            chip.addView(tvCode)
            chip.addView(tvSub)

            chip.setOnClickListener {
                if (voucher.isEligible) {
                    etVoucherCode.setText(voucher.code)
                    applyVoucherCode(voucher.code, showToast = true)
                } else {
                    Toast.makeText(
                        this,
                        "${voucher.code}: ${voucher.note.ifBlank { "Đơn hàng chưa đủ điều kiện áp dụng mã này" }}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }

            llVoucherChips.addView(chip)
        }
    }

    private fun applyVoucherCode(code: String, showToast: Boolean) {
        val cleanCode = code.trim().uppercase()
        appliedVoucherCode = cleanCode
        etVoucherCode.setText(cleanCode)
        btnRemoveVoucher.visibility = View.VISIBLE

        val matched = suggestedVouchers.firstOrNull { it.code.equals(cleanCode, ignoreCase = true) }
        if (matched != null && matched.isEligible) {
            appliedDiscountAmount = matched.estimatedSaving
            tvVoucherStatus.text = "Đã áp dụng $cleanCode — Tiết kiệm ${UiFormatters.formatVnd(appliedDiscountAmount)}"
            tvVoucherStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success))
            tvVoucherStatus.visibility = View.VISIBLE
            if (showToast) {
                Toast.makeText(this, "Áp dụng mã $cleanCode thành công!", Toast.LENGTH_SHORT).show()
            }
        } else if (matched != null) {
            appliedDiscountAmount = 0L
            tvVoucherStatus.text = "Mã $cleanCode: ${matched.note} (máy chủ sẽ kiểm tra lại khi đặt đơn)"
            tvVoucherStatus.setTextColor(ContextCompat.getColor(this, R.color.brand_primary_dark))
            tvVoucherStatus.visibility = View.VISIBLE
            if (showToast) {
                Toast.makeText(this, matched.note, Toast.LENGTH_SHORT).show()
            }
        } else {
            appliedDiscountAmount = 0L
            tvVoucherStatus.text = "Mã $cleanCode sẽ được xác thực trực tiếp trên máy chủ khi đặt đơn"
            tvVoucherStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
            tvVoucherStatus.visibility = View.VISIBLE
            if (showToast) {
                Toast.makeText(this, "Đã gắn mã $cleanCode vào đơn hàng", Toast.LENGTH_SHORT).show()
            }
        }

        renderVoucherChips()
        renderTotals(cartRepository.calculateSubtotal(currentItems))
    }

    private fun recalculateAppliedVoucherDiscount() {
        val code = appliedVoucherCode ?: return
        val matched = suggestedVouchers.firstOrNull { it.code.equals(code, ignoreCase = true) }
        if (matched != null && matched.isEligible) {
            appliedDiscountAmount = matched.estimatedSaving
            tvVoucherStatus.text = "Đã áp dụng $code — Tiết kiệm ${UiFormatters.formatVnd(appliedDiscountAmount)}"
            tvVoucherStatus.setTextColor(ContextCompat.getColor(this, R.color.status_success))
            tvVoucherStatus.visibility = View.VISIBLE
        } else if (matched != null) {
            appliedDiscountAmount = 0L
            tvVoucherStatus.text = "Mã $code: ${matched.note} (máy chủ sẽ kiểm tra lại khi đặt đơn)"
            tvVoucherStatus.setTextColor(ContextCompat.getColor(this, R.color.brand_primary_dark))
            tvVoucherStatus.visibility = View.VISIBLE
        }
    }

    private fun clearAppliedVoucher(showFeedback: Boolean) {
        appliedVoucherCode = null
        appliedDiscountAmount = 0L
        etVoucherCode.setText("")
        btnRemoveVoucher.visibility = View.GONE
        tvVoucherStatus.visibility = View.GONE
        renderVoucherChips()
        renderTotals(cartRepository.calculateSubtotal(currentItems))
        if (showFeedback) {
            Toast.makeText(this, "Đã gỡ mã giảm giá", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderTotals(subtotal: Long) {
        val shipping = if (currentItems.isEmpty()) 0L else DEFAULT_SHIPPING_FEE
        val discount = appliedDiscountAmount.coerceIn(0L, subtotal + shipping)
        val total = (subtotal + shipping - discount).coerceAtLeast(0L)

        tvSubtotal.text = UiFormatters.formatVnd(subtotal)
        tvShippingFee.text = UiFormatters.formatVnd(shipping)
        tvDiscountLabel.text = if (!appliedVoucherCode.isNullOrBlank()) {
            "Giảm giá ($appliedVoucherCode)"
        } else {
            "Giảm giá voucher"
        }
        tvDiscountAmount.text = "-${UiFormatters.formatVnd(discount)}"
        tvSummaryTotal.text = UiFormatters.formatVnd(total)
        tvCartTotal.text = UiFormatters.formatVnd(total)
    }

    private fun submitOrder() {
        if (isPlacingOrder) return

        if (!sessionManager.isLoggedIn() || !sessionManager.getUserRole().equals("CUSTOMER", ignoreCase = true)) {
            AlertDialog.Builder(this)
                .setTitle("Cần đăng nhập tài khoản Khách hàng")
                .setMessage("Vui lòng đăng nhập bằng tài khoản Khách hàng (VD: khach_trung) để đặt đơn.")
                .setPositiveButton("Đăng nhập ngay") { _, _ ->
                    startActivity(Intent(this, LoginActivity::class.java))
                }
                .setNegativeButton("Để sau", null)
                .show()
            return
        }

        if (currentItems.isEmpty()) {
            Toast.makeText(this, "Giỏ hàng đang trống", Toast.LENGTH_SHORT).show()
            return
        }

        val restaurantId = currentItems.first().restaurantId
        val typedVoucher = etVoucherCode.text?.toString()?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
        val finalVoucherCode = appliedVoucherCode ?: typedVoucher
        val request = CreateOrderRequest(
            restaurantId = restaurantId,
            voucherCode = finalVoucherCode,
            deliveryAddress = sessionManager.getDeliveryAddress(),
            deliveryLat = sessionManager.getDeliveryLat(),
            deliveryLng = sessionManager.getDeliveryLng(),
            paymentMethod = selectedPaymentMethod,
            takeUtensils = cbCutlery.isChecked,
            isGroupOrder = false,
            groupBillSplitJson = null,
            items = cartRepository.toOrderRequestItems(currentItems)
        )

        setPlacingOrderState(true)
        lifecycleScope.launch {
            when (val result = apiRepository.createOrder(request)) {
                is ApiResult.Success -> {
                    val order = result.data
                    saveOrderPaymentMethod(this@CartActivity, order.id, selectedPaymentMethod)
                    cartRepository.clearCart()
                    setPlacingOrderState(false)

                    if (selectedPaymentMethod == PAYMENT_VIETQR) {
                        showVietQrSuccessDialog(order)
                    } else {
                        Toast.makeText(
                            this@CartActivity,
                            "Đặt đơn #${order.id} thành công!",
                            Toast.LENGTH_SHORT
                        ).show()
                        openCustomerOrders(order.id, PAYMENT_COD)
                    }
                }
                is ApiResult.Error -> {
                    setPlacingOrderState(false)
                    // Preserve Room cart untouched on error (TC-03)
                    showOrderErrorDialog(result.httpCode, result.message)
                }
            }
        }
    }

    private fun setPlacingOrderState(loading: Boolean) {
        isPlacingOrder = loading
        btnPayCart.isEnabled = !loading
        btnPayCart.text = if (loading) "Đang xử lý..." else "Đặt Đơn Ngay"
        pbPlaceOrder.visibility = if (loading) View.VISIBLE else View.GONE
    }

    private fun showVietQrSuccessDialog(order: OrderDto) {
        val density = resources.displayMetrics.density
        val pad = (20 * density).toInt()
        val qrSize = (240 * density).toInt()
        val transferNote = "FF_ORDER_${order.id}"
        val qrUrl = VietQrHelper.buildVietQrUrl(order.totalAmount, transferNote)

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, (12 * density).toInt(), pad, (8 * density).toInt())
        }

        val tvAmount = TextView(this).apply {
            text = "Số tiền: ${UiFormatters.formatVnd(order.totalAmount)}"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.brand_primary))
        }

        val tvNote = TextView(this).apply {
            text = "Nội dung CK: $transferNote"
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setPadding(0, (4 * density).toInt(), 0, (12 * density).toInt())
        }

        val ivQr = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(qrSize, qrSize)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Mã VietQR thanh toán đơn #${order.id}"
        }

        Glide.with(this)
            .load(qrUrl)
            .fitCenter()
            .placeholder(R.drawable.app_logo)
            .error(R.drawable.app_logo)
            .into(ivQr)

        val tvHint = TextView(this).apply {
            text = "Quét mã bằng ứng dụng ngân hàng để thanh toán, sau đó theo dõi tiến trình giao hàng."
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(0, (10 * density).toInt(), 0, 0)
        }

        content.addView(tvAmount)
        content.addView(tvNote)
        content.addView(ivQr)
        content.addView(tvHint)

        AlertDialog.Builder(this)
            .setTitle("Đặt đơn #${order.id} thành công!")
            .setView(content)
            .setCancelable(false)
            .setPositiveButton("Xem đơn hàng") { _, _ ->
                openCustomerOrders(order.id, PAYMENT_VIETQR)
            }
            .show()
    }

    private fun showOrderErrorDialog(httpCode: Int, serverMessage: String) {
        val displayMessage = if (httpCode == 400) {
            serverMessage
        } else if (httpCode > 0) {
            "$serverMessage\n(Mã lỗi HTTP $httpCode)"
        } else {
            serverMessage
        }
        AlertDialog.Builder(this)
            .setTitle("Đặt đơn không thành công")
            .setMessage(displayMessage)
            .setPositiveButton("Đã hiểu", null)
            .show()
    }

    private fun openCustomerOrders(highlightOrderId: Int, paymentMethod: String) {
        val intent = Intent(this, CustomerOrdersActivity::class.java).apply {
            putExtra(CustomerOrdersActivity.EXTRA_HIGHLIGHT_ORDER_ID, highlightOrderId)
            putExtra(CustomerOrdersActivity.EXTRA_PAYMENT_METHOD, paymentMethod)
        }
        startActivity(intent)
        finish()
    }

    private fun isTv5CheckoutAvailable(): Boolean {
        return runCatching {
            Class.forName(TV5_SCREEN_ACTIVITY_CLASS)
            true
        }.getOrDefault(false)
    }

    /**
     * Optional bridge to TV5 SCR-16 Checkout screen when TV5 module is merged on classpath.
     * Standalone "Đặt Đơn Ngay" works 100% independently without TV5.
     */
    fun buildTv5CheckoutIntent(items: List<CartItemEntity>): Intent? {
        if (items.isEmpty()) return null
        val targetClass = runCatching { Class.forName(TV5_SCREEN_ACTIVITY_CLASS) }.getOrNull()
            ?: return null
        val first = items.first()
        val restaurant = SeedFallbackData.getRestaurantById(first.restaurantId)
        val cartJson = cartRepository.buildTv5CartJson(
            items = items,
            restaurantLat = restaurant?.latitude,
            restaurantLng = restaurant?.longitude,
            deliveryFee = DEFAULT_SHIPPING_FEE,
            takeUtensils = cbCutlery.isChecked,
            isGroupOrder = false
        )
        return Intent(this, targetClass).apply {
            putExtra(TV5_EXTRA_SCREEN, 16)
            putExtra("api_base_url", AppConfig.BASE_URL)
            putExtra("jwt", sessionManager.getJwtToken())
            putExtra("customer_id", sessionManager.getUserId())
            putExtra("cart_json", cartJson)
            putExtra("delivery_address", sessionManager.getDeliveryAddress())
            putExtra("delivery_lat", sessionManager.getDeliveryLat())
            putExtra("delivery_lng", sessionManager.getDeliveryLng())
        }
    }

    companion object {
        const val PAYMENT_VIETQR = "VIETQR"
        const val PAYMENT_COD = "COD"
        const val DEFAULT_SHIPPING_FEE = 15000L

        private const val EXTRA_SELECTED_LAT = "SELECTED_LAT"
        private const val EXTRA_SELECTED_LNG = "SELECTED_LNG"
        private const val TV5_SCREEN_ACTIVITY_CLASS = "com.group.smartfood.tv5.Tv5ScreenActivity"
        private const val TV5_EXTRA_SCREEN = "tv5_screen_number"
        private const val PREFS_ORDER_PAYMENT = "tv4_order_payment_prefs"

        fun saveOrderPaymentMethod(context: Context, orderId: Int, paymentMethod: String) {
            if (orderId <= 0) return
            context.applicationContext
                .getSharedPreferences(PREFS_ORDER_PAYMENT, Context.MODE_PRIVATE)
                .edit()
                .putString("order_pm_$orderId", paymentMethod.trim().uppercase())
                .apply()
        }

        fun getSavedOrderPaymentMethod(context: Context, orderId: Int): String? {
            if (orderId <= 0) return null
            return context.applicationContext
                .getSharedPreferences(PREFS_ORDER_PAYMENT, Context.MODE_PRIVATE)
                .getString("order_pm_$orderId", null)
        }
    }
}
