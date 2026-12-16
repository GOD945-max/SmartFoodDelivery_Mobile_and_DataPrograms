package com.group.smartfood.ui.customer

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.AuditLogDto
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.OrderDto
import com.group.smartfood.data.api.OrderItemDto
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.UiFormatters
import com.group.smartfood.utils.VietQrHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class OrderDetailQrDialog : DialogFragment() {

    private var orderId: Int = 0
    private var paymentMethod: String? = null
    private var currentOrder: OrderDto? = null
    private var isVietQrVisible: Boolean = false

    private lateinit var tvDialogOrderTitle: TextView
    private lateinit var tvDialogOrderStatus: TextView
    private lateinit var btnCloseOrderDialog: TextView
    private lateinit var pbOrderDetailLoading: ProgressBar

    private lateinit var layoutDialogSteps: LinearLayout
    private lateinit var stepDots: List<View>
    private lateinit var stepBars: List<View>
    private lateinit var tvDialogAddress: TextView

    private lateinit var ivOrderVerifyQr: ImageView
    private lateinit var tvOrderVerifyToken: TextView
    private lateinit var btnShowVietQrPayment: MaterialButton
    private lateinit var layoutVietQrContainer: LinearLayout
    private lateinit var tvVietQrNote: TextView
    private lateinit var ivOrderVietQr: ImageView

    private lateinit var llDialogOrderItems: LinearLayout
    private lateinit var tvDialogBreakdown: TextView
    private lateinit var tvDialogTotalAmount: TextView
    private lateinit var llDialogAuditLogs: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val args = requireArguments()
        orderId = args.getInt(ARG_ORDER_ID, 0)
        paymentMethod = args.getString(ARG_PAYMENT_METHOD)
        currentOrder = OrderDto(
            id = orderId,
            customerId = args.getInt(ARG_CUSTOMER_ID, 0),
            restaurantId = args.getInt(ARG_RESTAURANT_ID, 0),
            orderStatus = args.getString(ARG_ORDER_STATUS).orEmpty().ifBlank { "PENDING" },
            subtotal = args.getLong(ARG_SUBTOTAL, 0L),
            shippingFee = args.getLong(ARG_SHIPPING_FEE, 0L),
            discountAmount = args.getLong(ARG_DISCOUNT_AMOUNT, 0L),
            totalAmount = args.getLong(ARG_TOTAL_AMOUNT, 0L),
            qrVerifyToken = args.getString(ARG_QR_VERIFY_TOKEN).orEmpty(),
            deliveryAddress = args.getString(ARG_DELIVERY_ADDRESS).orEmpty(),
            deliveryLat = 0.0,
            deliveryLng = 0.0,
            createdAt = args.getString(ARG_CREATED_AT)
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return inflater.inflate(R.layout.dialog_order_detail_qr, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tvDialogOrderTitle = view.findViewById(R.id.tvDialogOrderTitle)
        tvDialogOrderStatus = view.findViewById(R.id.tvDialogOrderStatus)
        btnCloseOrderDialog = view.findViewById(R.id.btnCloseOrderDialog)
        pbOrderDetailLoading = view.findViewById(R.id.pbOrderDetailLoading)

        layoutDialogSteps = view.findViewById(R.id.layoutDialogSteps)
        stepDots = listOf(
            view.findViewById(R.id.dialogStepDot0),
            view.findViewById(R.id.dialogStepDot1),
            view.findViewById(R.id.dialogStepDot2),
            view.findViewById(R.id.dialogStepDot3),
            view.findViewById(R.id.dialogStepDot4)
        )
        stepBars = listOf(
            view.findViewById(R.id.dialogStepBar0),
            view.findViewById(R.id.dialogStepBar1),
            view.findViewById(R.id.dialogStepBar2),
            view.findViewById(R.id.dialogStepBar3)
        )
        tvDialogAddress = view.findViewById(R.id.tvDialogAddress)

        ivOrderVerifyQr = view.findViewById(R.id.ivOrderVerifyQr)
        tvOrderVerifyToken = view.findViewById(R.id.tvOrderVerifyToken)
        btnShowVietQrPayment = view.findViewById(R.id.btnShowVietQrPayment)
        layoutVietQrContainer = view.findViewById(R.id.layoutVietQrContainer)
        tvVietQrNote = view.findViewById(R.id.tvVietQrNote)
        ivOrderVietQr = view.findViewById(R.id.ivOrderVietQr)

        llDialogOrderItems = view.findViewById(R.id.llDialogOrderItems)
        tvDialogBreakdown = view.findViewById(R.id.tvDialogBreakdown)
        tvDialogTotalAmount = view.findViewById(R.id.tvDialogTotalAmount)
        llDialogAuditLogs = view.findViewById(R.id.llDialogAuditLogs)

        btnCloseOrderDialog.setOnClickListener { dismiss() }

        btnShowVietQrPayment.setOnClickListener {
            val order = currentOrder ?: return@setOnClickListener
            isVietQrVisible = !isVietQrVisible
            layoutVietQrContainer.visibility = if (isVietQrVisible) View.VISIBLE else View.GONE
            btnShowVietQrPayment.text = if (isVietQrVisible) {
                "Ẩn mã VietQR thanh toán"
            } else {
                "Hiện mã VietQR thanh toán"
            }
            if (isVietQrVisible) {
                val transferNote = "FF_ORDER_${order.id}"
                tvVietQrNote.text = "Nội dung CK: $transferNote • ${UiFormatters.formatVnd(order.totalAmount)}"
                val vietQrUrl = VietQrHelper.buildVietQrUrl(order.totalAmount, transferNote)
                Glide.with(this)
                    .load(vietQrUrl)
                    .fitCenter()
                    .placeholder(R.drawable.app_logo)
                    .error(R.drawable.app_logo)
                    .into(ivOrderVietQr)
            }
        }

        currentOrder?.let { renderOrder(it) }
        fetchFullOrderDetail()
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    }

    fun getTargetOrderId(): Int = orderId

    fun applyLiveStatusUpdate(newStatus: String) {
        val existing = currentOrder ?: return
        currentOrder = existing.copy(orderStatus = UiFormatters.normalizeOrderStatus(newStatus))
        if (isAdded && view != null) {
            renderOrder(currentOrder!!)
            fetchFullOrderDetail()
        }
    }

    private fun fetchFullOrderDetail() {
        val ctx = context ?: return
        if (orderId <= 0) return

        pbOrderDetailLoading.visibility = View.VISIBLE
        val apiRepository = CustomerApiRepository(SessionManager(ctx))
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = apiRepository.getOrderDetail(orderId)) {
                is ApiResult.Success -> {
                    currentOrder = result.data
                    if (isAdded) {
                        pbOrderDetailLoading.visibility = View.GONE
                        renderOrder(result.data)
                    }
                }
                is ApiResult.Error -> {
                    if (isAdded) {
                        pbOrderDetailLoading.visibility = View.GONE
                    }
                }
            }
        }
    }

    private fun renderOrder(order: OrderDto) {
        val ctx = context ?: return
        tvDialogOrderTitle.text = "Chi tiết đơn #${order.id}"
        tvDialogOrderStatus.text = UiFormatters.orderStatusLabel(order.orderStatus)
        tvDialogOrderStatus.setTextColor(UiFormatters.orderStatusColorInt(order.orderStatus))
        tvDialogAddress.text = "📍 ${order.deliveryAddress.ifBlank { "TP. Hồ Chí Minh" }}"

        val stepIndex = UiFormatters.orderStatusStepIndex(order.orderStatus)
        if (stepIndex < 0) {
            layoutDialogSteps.visibility = View.GONE
        } else {
            layoutDialogSteps.visibility = View.VISIBLE
            val activeColor = ContextCompat.getColor(ctx, R.color.brand_primary)
            val inactiveColor = ContextCompat.getColor(ctx, R.color.divider_light)
            for (i in stepDots.indices) {
                stepDots[i].setBackgroundResource(
                    if (i <= stepIndex) R.drawable.bg_tv4_chip_active else R.drawable.bg_tv4_chip_inactive
                )
            }
            for (i in stepBars.indices) {
                stepBars[i].setBackgroundColor(if (i < stepIndex) activeColor else inactiveColor)
            }
        }

        // Crisp 400x400px ZXing QR Bitmap for TV5 camera verification (TC-07)
        val token = order.qrVerifyToken.trim().ifEmpty { "FF_QR_ORDER_${order.id}" }
        tvOrderVerifyToken.text = token
        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.Default) {
                UiFormatters.generateOrderQrBitmap(token, QR_SIZE_PX)
            }
            if (isAdded) {
                ivOrderVerifyQr.setImageBitmap(bitmap)
            }
        }

        // Show VietQR payment button when paymentMethod == "VIETQR" (or unknown from server) and order active
        val normalizedStatus = UiFormatters.normalizeOrderStatus(order.orderStatus)
        val isActiveOrder = normalizedStatus != "COMPLETED" && normalizedStatus != "CANCELLED"
        val resolvedPm = paymentMethod ?: CartActivity.getSavedOrderPaymentMethod(ctx, order.id)
        val showVietQr = isActiveOrder && (resolvedPm == null || resolvedPm.equals(CartActivity.PAYMENT_VIETQR, ignoreCase = true))
        btnShowVietQrPayment.visibility = if (showVietQr) View.VISIBLE else View.GONE
        if (!showVietQr) {
            isVietQrVisible = false
            layoutVietQrContainer.visibility = View.GONE
        }

        renderItems(order.items)
        tvDialogBreakdown.text =
            "${UiFormatters.formatVnd(order.subtotal)} / ${UiFormatters.formatVnd(order.shippingFee)} / -${UiFormatters.formatVnd(order.discountAmount)}"
        tvDialogTotalAmount.text = UiFormatters.formatVnd(order.totalAmount)

        renderAuditLogs(order.auditLogs, order)
    }

    private fun renderItems(items: List<OrderItemDto>) {
        val ctx = context ?: return
        llDialogOrderItems.removeAllViews()
        if (items.isEmpty()) {
            val tv = TextView(ctx).apply {
                text = "Đang tải danh sách món ăn..."
                textSize = 13f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            }
            llDialogOrderItems.addView(tv)
            return
        }

        val density = ctx.resources.displayMetrics.density
        val padV = (6 * density).toInt()
        for (item in items) {
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, padV, 0, padV)
            }

            val topLine = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val titlePrefix = if (!item.groupMemberName.isNullOrBlank()) {
                "[${item.groupMemberName}] "
            } else {
                ""
            }
            val tvTitle = TextView(ctx).apply {
                text = "${item.quantity}x $titlePrefix${item.name}"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvPrice = TextView(ctx).apply {
                text = UiFormatters.formatVnd(item.subtotal)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.brand_primary))
            }

            topLine.addView(tvTitle)
            topLine.addView(tvPrice)
            row.addView(topLine)

            val optSummary = CartAdapter.formatSelectedOptions(item.selectedOptionsJson)
            if (optSummary.isNotBlank()) {
                val tvOpt = TextView(ctx).apply {
                    text = optSummary
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                }
                row.addView(tvOpt)
            }

            val note = item.kitchenNote?.trim().orEmpty()
            if (note.isNotBlank()) {
                val tvNote = TextView(ctx).apply {
                    text = "Ghi chú: $note"
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(ctx, R.color.brand_primary_dark))
                }
                row.addView(tvNote)
            }

            llDialogOrderItems.addView(row)
        }
    }

    private fun renderAuditLogs(logs: List<AuditLogDto>, order: OrderDto) {
        val ctx = context ?: return
        llDialogAuditLogs.removeAllViews()
        val density = ctx.resources.displayMetrics.density
        val padV = (6 * density).toInt()

        val displayLogs = if (logs.isNotEmpty()) {
            logs
        } else {
            listOf(
                AuditLogDto(
                    id = 0,
                    orderId = order.id,
                    oldStatus = null,
                    newStatus = order.orderStatus,
                    note = "Trạng thái hiện tại của đơn hàng",
                    changedAt = order.createdAt
                )
            )
        }

        for (log in displayLogs) {
            val container = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, padV, 0, padV)
            }

            val transitionText = if (!log.oldStatus.isNullOrBlank()) {
                "${UiFormatters.orderStatusLabel(log.oldStatus)} → ${UiFormatters.orderStatusLabel(log.newStatus)}"
            } else {
                UiFormatters.orderStatusLabel(log.newStatus)
            }

            val headerLine = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val tvStatus = TextView(ctx).apply {
                text = "• $transitionText"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(UiFormatters.orderStatusColorInt(log.newStatus))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val timeText = UiFormatters.formatShortTimestamp(log.changedAt)
            val tvTime = TextView(ctx).apply {
                text = timeText
                textSize = 11f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            }

            headerLine.addView(tvStatus)
            if (timeText.isNotBlank()) {
                headerLine.addView(tvTime)
            }
            container.addView(headerLine)

            val note = log.note?.trim().orEmpty()
            if (note.isNotBlank()) {
                val tvNote = TextView(ctx).apply {
                    text = note
                    textSize = 12f
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                    setPadding((10 * density).toInt(), (2 * density).toInt(), 0, 0)
                }
                container.addView(tvNote)
            }

            llDialogAuditLogs.addView(container)
        }
    }

    companion object {
        const val TAG = "OrderDetailQrDialog"
        private const val QR_SIZE_PX = 400

        private const val ARG_ORDER_ID = "arg_order_id"
        private const val ARG_CUSTOMER_ID = "arg_customer_id"
        private const val ARG_RESTAURANT_ID = "arg_restaurant_id"
        private const val ARG_ORDER_STATUS = "arg_order_status"
        private const val ARG_SUBTOTAL = "arg_subtotal"
        private const val ARG_SHIPPING_FEE = "arg_shipping_fee"
        private const val ARG_DISCOUNT_AMOUNT = "arg_discount_amount"
        private const val ARG_TOTAL_AMOUNT = "arg_total_amount"
        private const val ARG_QR_VERIFY_TOKEN = "arg_qr_verify_token"
        private const val ARG_DELIVERY_ADDRESS = "arg_delivery_address"
        private const val ARG_CREATED_AT = "arg_created_at"
        private const val ARG_PAYMENT_METHOD = "arg_payment_method"

        fun newInstance(order: OrderDto, paymentMethod: String? = null): OrderDetailQrDialog {
            return OrderDetailQrDialog().apply {
                arguments = Bundle().apply {
                    putInt(ARG_ORDER_ID, order.id)
                    putInt(ARG_CUSTOMER_ID, order.customerId)
                    putInt(ARG_RESTAURANT_ID, order.restaurantId)
                    putString(ARG_ORDER_STATUS, order.orderStatus)
                    putLong(ARG_SUBTOTAL, order.subtotal)
                    putLong(ARG_SHIPPING_FEE, order.shippingFee)
                    putLong(ARG_DISCOUNT_AMOUNT, order.discountAmount)
                    putLong(ARG_TOTAL_AMOUNT, order.totalAmount)
                    putString(ARG_QR_VERIFY_TOKEN, order.qrVerifyToken)
                    putString(ARG_DELIVERY_ADDRESS, order.deliveryAddress)
                    putString(ARG_CREATED_AT, order.createdAt)
                    if (!paymentMethod.isNullOrBlank()) {
                        putString(ARG_PAYMENT_METHOD, paymentMethod)
                    }
                }
            }
        }
    }
}
