package com.group.smartfood.ui.customer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CreateOrderRequest
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.VoucherSuggestDto
import com.group.smartfood.utils.GroupSplitCalculator
import com.group.smartfood.utils.GroupSplitSummary
import com.group.smartfood.utils.MemberBillShare
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.SplitMode
import com.group.smartfood.utils.UiFormatters
import com.group.smartfood.utils.VietQrHelper
import kotlinx.coroutines.launch
import java.util.Locale

class GroupSplitActivity : AppCompatActivity() {

    private lateinit var sessionManager: SessionManager
    private lateinit var apiRepository: CustomerApiRepository

    private var currentMode: SplitMode = SplitMode.BY_ITEM
    private var appliedVoucherCode: String? = null
    private var appliedDiscountVnd: Long = 0L
    private val paidMembers = mutableSetOf<String>()
    private var currentSummary: GroupSplitSummary? = null

    private lateinit var tvSplitSubtitle: TextView
    private lateinit var tvSplitSubtotal: TextView
    private lateinit var tvSplitShipping: TextView
    private lateinit var tvSplitDiscount: TextView
    private lateinit var tvTotalBill: TextView
    private lateinit var tvPaidProgress: TextView
    private lateinit var tvPerPersonShare: TextView
    private lateinit var etGroupVoucherCode: EditText
    private lateinit var tvGroupVoucherFeedback: TextView
    private lateinit var rvMemberSplits: RecyclerView
    private lateinit var btnConfirmSplit: MaterialButton
    private lateinit var splitAdapter: MemberSplitAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_group_split)

        sessionManager = SessionManager(this)
        apiRepository = CustomerApiRepository(sessionManager)

        findViewById<TextView>(R.id.btnBackSplit).setOnClickListener { finish() }
        tvSplitSubtitle = findViewById(R.id.tvSplitSubtitle)
        tvSplitSubtotal = findViewById(R.id.tvSplitSubtotal)
        tvSplitShipping = findViewById(R.id.tvSplitShipping)
        tvSplitDiscount = findViewById(R.id.tvSplitDiscount)
        tvTotalBill = findViewById(R.id.tvTotalBill)
        tvPaidProgress = findViewById(R.id.tvPaidProgress)
        tvPerPersonShare = findViewById(R.id.tvPerPersonShare)
        etGroupVoucherCode = findViewById(R.id.etGroupVoucherCode)
        tvGroupVoucherFeedback = findViewById(R.id.tvGroupVoucherFeedback)
        rvMemberSplits = findViewById(R.id.rvMemberSplits)
        btnConfirmSplit = findViewById(R.id.btnConfirmSplit)

        val roomCode = intent.getStringExtra("ROOM_CODE").orEmpty()
            .ifBlank { GroupOrderManager.roomCode }
            .ifBlank { "GROUP" }

        tvSplitSubtitle.text = "${GroupOrderManager.restaurantName} • Mã phòng $roomCode"

        splitAdapter = MemberSplitAdapter(
            itemsSummaryByMember = { memberName -> buildMemberItemsSummary(memberName) },
            onShowVietQr = { share -> showVietQrDialog(share, roomCode) },
            onTogglePaid = { share ->
                if (share.memberName in paidMembers) {
                    paidMembers.remove(share.memberName)
                } else {
                    paidMembers.add(share.memberName)
                }
                recalculateAndRender()
            }
        )
        rvMemberSplits.layoutManager = LinearLayoutManager(this)
        rvMemberSplits.adapter = splitAdapter

        val rgSplitMode = findViewById<RadioGroup>(R.id.rgSplitMode)
        val rbByItem = findViewById<RadioButton>(R.id.rbByItem)
        val rbSplitEqual = findViewById<RadioButton>(R.id.rbSplitEqual)

        rgSplitMode.setOnCheckedChangeListener { _, checkedId ->
            currentMode = if (checkedId == R.id.rbSplitEqual) SplitMode.SPLIT_EQUAL else SplitMode.BY_ITEM
            recalculateAndRender()
        }
        rbByItem.setOnClickListener {
            currentMode = SplitMode.BY_ITEM
            recalculateAndRender()
        }
        rbSplitEqual.setOnClickListener {
            currentMode = SplitMode.SPLIT_EQUAL
            recalculateAndRender()
        }

        findViewById<TextView>(R.id.btnSuggestGroupVoucher).setOnClickListener {
            openVoucherPickerDialog()
        }
        findViewById<MaterialButton>(R.id.btnApplyGroupVoucher).setOnClickListener {
            applyEnteredVoucher()
        }

        btnConfirmSplit.setOnClickListener {
            placeGroupOrder()
        }

        recalculateAndRender()
    }

    private fun resolveShippingFee(): Long = if (GroupOrderManager.isFreeship) 0L else 15000L

    private fun recalculateAndRender() {
        val shippingFee = resolveShippingFee()
        val lines = GroupOrderManager.toGroupMemberLines()
        val allNames = GroupOrderManager.getUniqueMemberNames()
        val roomCode = GroupOrderManager.roomCode.ifBlank { null }

        val summary = GroupSplitCalculator.calculate(
            lines = lines,
            allMemberNames = allNames,
            shippingFee = shippingFee,
            discountAmount = appliedDiscountVnd,
            mode = currentMode,
            paidMembers = paidMembers,
            roomCode = roomCode
        )
        currentSummary = summary

        tvSplitSubtotal.text = UiFormatters.formatVnd(summary.itemsSubtotal)
        tvSplitShipping.text = if (shippingFee == 0L) "0 đ (Freeship)" else UiFormatters.formatVnd(shippingFee)
        tvSplitDiscount.text = if (summary.discountAmount > 0L) {
            "-${UiFormatters.formatVnd(summary.discountAmount)}"
        } else {
            "-0 đ"
        }
        tvTotalBill.text = UiFormatters.formatVnd(summary.grandTotal)

        val paidCount = summary.memberShares.count { it.isPaid }
        val totalMembers = summary.memberShares.size
        tvPaidProgress.text = "Trạng thái thu tiền: $paidCount/$totalMembers thành viên đã thanh toán"

        tvPerPersonShare.text = when (currentMode) {
            SplitMode.BY_ITEM -> "Chế độ Theo món: mỗi người trả đúng món đã chọn ($totalMembers thành viên)."
            SplitMode.SPLIT_EQUAL -> {
                val avg = if (totalMembers > 0) summary.grandTotal / totalMembers else 0L
                "Chế độ Chia đều: khoảng ${UiFormatters.formatVnd(avg)} / người ($totalMembers thành viên)."
            }
        }

        splitAdapter.submitList(summary.memberShares)
    }

    private fun buildMemberItemsSummary(memberName: String): String {
        val orders = GroupOrderManager.memberOrders.filter {
            it.memberName.equals(memberName, ignoreCase = true)
        }
        if (orders.isEmpty()) return "Tham gia chia hóa đơn nhóm"
        return orders.joinToString(", ") { "${it.quantity}x ${it.itemName}" }
    }

    private fun applyEnteredVoucher() {
        val code = etGroupVoucherCode.text?.toString()?.trim()?.uppercase(Locale.US).orEmpty()
        if (code.isEmpty()) {
            appliedVoucherCode = null
            appliedDiscountVnd = 0L
            tvGroupVoucherFeedback.visibility = View.GONE
            recalculateAndRender()
            return
        }

        val subtotal = GroupOrderManager.getTotalAmount()
        val shipping = resolveShippingFee()
        lifecycleScope.launch {
            when (val res = apiRepository.suggestVouchers(GroupOrderManager.restaurantId, subtotal, shipping, allowOfflineFallback = true)) {
                is ApiResult.Success -> {
                    val matched = res.data.firstOrNull { it.code.equals(code, ignoreCase = true) }
                    if (matched != null) {
                        if (matched.isEligible) {
                            appliedVoucherCode = matched.code
                            appliedDiscountVnd = matched.estimatedSaving
                            tvGroupVoucherFeedback.visibility = View.VISIBLE
                            tvGroupVoucherFeedback.setTextColor(ContextCompat.getColor(this@GroupSplitActivity, R.color.status_success))
                            tvGroupVoucherFeedback.text = "Đã áp dụng ${matched.code}: giảm ${UiFormatters.formatVnd(matched.estimatedSaving)} (${matched.note})"
                        } else {
                            appliedVoucherCode = null
                            appliedDiscountVnd = 0L
                            tvGroupVoucherFeedback.visibility = View.VISIBLE
                            tvGroupVoucherFeedback.setTextColor(ContextCompat.getColor(this@GroupSplitActivity, R.color.status_error))
                            tvGroupVoucherFeedback.text = "Mã ${matched.code} chưa đủ điều kiện: ${matched.note}"
                        }
                    } else {
                        // Allow user to still pass raw voucher code to backend for server-side validation
                        appliedVoucherCode = code
                        appliedDiscountVnd = 0L
                        tvGroupVoucherFeedback.visibility = View.VISIBLE
                        tvGroupVoucherFeedback.setTextColor(ContextCompat.getColor(this@GroupSplitActivity, R.color.brand_primary))
                        tvGroupVoucherFeedback.text = "Mã $code sẽ được máy chủ xác thực khi đặt đơn."
                    }
                    recalculateAndRender()
                }
                is ApiResult.Error -> {
                    appliedVoucherCode = code
                    appliedDiscountVnd = 0L
                    tvGroupVoucherFeedback.visibility = View.VISIBLE
                    tvGroupVoucherFeedback.setTextColor(ContextCompat.getColor(this@GroupSplitActivity, R.color.brand_primary))
                    tvGroupVoucherFeedback.text = "Mã $code sẽ được gửi kèm đơn hàng để xác thực."
                    recalculateAndRender()
                }
            }
        }
    }

    private fun openVoucherPickerDialog() {
        val subtotal = GroupOrderManager.getTotalAmount()
        val shipping = resolveShippingFee()
        lifecycleScope.launch {
            when (val res = apiRepository.suggestVouchers(GroupOrderManager.restaurantId, subtotal, shipping, allowOfflineFallback = true)) {
                is ApiResult.Success -> showVoucherSelectionDialog(res.data)
                is ApiResult.Error -> Toast.makeText(this@GroupSplitActivity, res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showVoucherSelectionDialog(vouchers: List<VoucherSuggestDto>) {
        if (vouchers.isEmpty()) {
            Toast.makeText(this, "Chưa có mã ưu đãi khả dụng", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = vouchers.map { v ->
            val savingTxt = if (v.isEligible) "Tiết kiệm ${UiFormatters.formatVnd(v.estimatedSaving)}" else v.note
            "${v.code} — $savingTxt"
        }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Chọn mã ưu đãi cho đơn nhóm")
            .setItems(labels) { _, which ->
                val chosen = vouchers[which]
                etGroupVoucherCode.setText(chosen.code)
                if (chosen.isEligible) {
                    appliedVoucherCode = chosen.code
                    appliedDiscountVnd = chosen.estimatedSaving
                    tvGroupVoucherFeedback.visibility = View.VISIBLE
                    tvGroupVoucherFeedback.setTextColor(ContextCompat.getColor(this, R.color.status_success))
                    tvGroupVoucherFeedback.text = "Đã áp dụng ${chosen.code}: giảm ${UiFormatters.formatVnd(chosen.estimatedSaving)}"
                } else {
                    appliedVoucherCode = chosen.code
                    appliedDiscountVnd = 0L
                    tvGroupVoucherFeedback.visibility = View.VISIBLE
                    tvGroupVoucherFeedback.setTextColor(ContextCompat.getColor(this, R.color.status_error))
                    tvGroupVoucherFeedback.text = "${chosen.code}: ${chosen.note}"
                }
                recalculateAndRender()
            }
            .setNeutralButton("Bỏ mã") { _, _ ->
                etGroupVoucherCode.setText("")
                appliedVoucherCode = null
                appliedDiscountVnd = 0L
                tvGroupVoucherFeedback.visibility = View.GONE
                recalculateAndRender()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun showVietQrDialog(share: MemberBillShare, roomCode: String) {
        val transferNote = "FF_GRP_${roomCode}_${share.memberName}"
        val qrUrl = VietQrHelper.buildVietQrUrl(share.finalPayable, transferNote)
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(16), dp(20), dp(8))
        }

        val tvAmount = TextView(this).apply {
            text = UiFormatters.formatVnd(share.finalPayable)
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@GroupSplitActivity, R.color.brand_primary))
        }
        val tvNote = TextView(this).apply {
            text = "Nội dung CK: $transferNote"
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@GroupSplitActivity, R.color.text_primary))
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(12))
        }
        val ivQr = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(250), dp(250))
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Mã QR VietQR thanh toán"
        }
        Glide.with(this)
            .load(qrUrl)
            .fitCenter()
            .placeholder(R.drawable.bg_tv4_badge_gray)
            .error(R.drawable.bg_tv4_badge_gray)
            .into(ivQr)

        val tvBank = TextView(this).apply {
            text = "MBBank • STK: 0901234567 • SMART FOOD DELIVERY"
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@GroupSplitActivity, R.color.text_secondary))
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }

        container.addView(tvAmount)
        container.addView(tvNote)
        container.addView(ivQr)
        container.addView(tvBank)

        AlertDialog.Builder(this)
            .setTitle("VietQR • ${share.memberName}")
            .setView(container)
            .setPositiveButton("Đánh dấu đã trả") { _, _ ->
                paidMembers.add(share.memberName)
                recalculateAndRender()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun placeGroupOrder() {
        val summary = currentSummary
        if (GroupOrderManager.memberOrders.isEmpty() || summary == null) {
            Toast.makeText(this, "Không có món nào trong đơn nhóm để đặt", Toast.LENGTH_SHORT).show()
            return
        }

        if (sessionManager.getJwtToken().isBlank()) {
            AlertDialog.Builder(this)
                .setTitle("Cần đăng nhập")
                .setMessage("Vui lòng đăng nhập tài khoản khách hàng trước khi gửi đơn nhóm lên máy chủ.")
                .setPositiveButton("Đóng", null)
                .show()
            return
        }

        val groupBillSplitJson = summary.toGroupBillSplitJson().toString()
        val request = CreateOrderRequest(
            restaurantId = GroupOrderManager.restaurantId,
            voucherCode = appliedVoucherCode,
            deliveryAddress = sessionManager.getDeliveryAddress(),
            deliveryLat = sessionManager.getDeliveryLat(),
            deliveryLng = sessionManager.getDeliveryLng(),
            paymentMethod = "VIETQR",
            takeUtensils = false,
            isGroupOrder = true,
            groupBillSplitJson = groupBillSplitJson,
            items = GroupOrderManager.toOrderRequestItems()
        )

        btnConfirmSplit.isEnabled = false
        btnConfirmSplit.text = "Đang gửi đơn nhóm..."

        lifecycleScope.launch {
            when (val res = apiRepository.createOrder(request)) {
                is ApiResult.Success -> {
                    val order = res.data
                    GroupOrderManager.clearAfterOrder()
                    Toast.makeText(
                        this@GroupSplitActivity,
                        "Đặt đơn nhóm #${order.id} thành công!",
                        Toast.LENGTH_LONG
                    ).show()

                    val ordersIntent = Intent().setClassName(
                        this@GroupSplitActivity,
                        "com.group.smartfood.ui.customer.CustomerOrdersActivity"
                    ).putExtra("HIGHLIGHT_ORDER_ID", order.id)

                    try {
                        startActivity(ordersIntent)
                        finish()
                    } catch (_: ActivityNotFoundException) {
                        AlertDialog.Builder(this@GroupSplitActivity)
                            .setTitle("Đặt Đơn Nhóm Thành Công!")
                            .setMessage(
                                "Mã đơn hàng: #${order.id}\n" +
                                    "Tổng thanh toán: ${UiFormatters.formatVnd(order.totalAmount)}\n" +
                                    "Trạng thái: ${UiFormatters.orderStatusLabel(order.orderStatus)}"
                            )
                            .setPositiveButton("Về trang chủ") { _, _ ->
                                startActivity(
                                    Intent(this@GroupSplitActivity, DashboardActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
                                )
                                finish()
                            }
                            .setCancelable(false)
                            .show()
                    }
                }
                is ApiResult.Error -> {
                    btnConfirmSplit.isEnabled = true
                    btnConfirmSplit.text = "Đặt Đơn Nhóm Ngay"
                    val title = if (res.httpCode > 0) {
                        "Đặt đơn thất bại (HTTP ${res.httpCode})"
                    } else {
                        "Không thể kết nối máy chủ"
                    }
                    AlertDialog.Builder(this@GroupSplitActivity)
                        .setTitle(title)
                        .setMessage(res.message)
                        .setPositiveButton("Đóng", null)
                        .show()
                }
            }
        }
    }

    private class MemberSplitAdapter(
        private val itemsSummaryByMember: (String) -> String,
        private val onShowVietQr: (MemberBillShare) -> Unit,
        private val onTogglePaid: (MemberBillShare) -> Unit
    ) : RecyclerView.Adapter<MemberSplitAdapter.ShareViewHolder>() {

        private val shares = mutableListOf<MemberBillShare>()

        fun submitList(list: List<MemberBillShare>) {
            shares.clear()
            shares.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = shares.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ShareViewHolder {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_group_member_split, parent, false)
            return ShareViewHolder(view)
        }

        override fun onBindViewHolder(holder: ShareViewHolder, position: Int) {
            holder.bind(shares[position], itemsSummaryByMember, onShowVietQr, onTogglePaid)
        }

        class ShareViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            private val tvName: TextView = itemView.findViewById(R.id.tvMemberSplitName)
            private val tvPaidBadge: TextView = itemView.findViewById(R.id.tvMemberPaidBadge)
            private val tvItems: TextView = itemView.findViewById(R.id.tvMemberItemsSummary)
            private val tvDetail: TextView = itemView.findViewById(R.id.tvMemberBreakdownDetail)
            private val tvFinalPay: TextView = itemView.findViewById(R.id.tvMemberFinalPay)
            private val btnShowQr: MaterialButton = itemView.findViewById(R.id.btnShowVietQr)
            private val btnTogglePaid: MaterialButton = itemView.findViewById(R.id.btnTogglePaid)

            fun bind(
                share: MemberBillShare,
                itemsSummaryByMember: (String) -> String,
                onShowVietQr: (MemberBillShare) -> Unit,
                onTogglePaid: (MemberBillShare) -> Unit
            ) {
                val ctx = itemView.context
                tvName.text = share.memberName
                tvItems.text = itemsSummaryByMember(share.memberName)
                tvDetail.text = "Món: ${UiFormatters.formatVnd(share.itemsSubtotal)} • " +
                    "Ship: ${UiFormatters.formatVnd(share.shippingShare)} • " +
                    "Giảm: -${UiFormatters.formatVnd(share.discountShare)}"
                tvFinalPay.text = UiFormatters.formatVnd(share.finalPayable)

                if (share.isPaid) {
                    tvPaidBadge.text = "Đã thanh toán"
                    tvPaidBadge.setBackgroundResource(R.drawable.bg_tv4_badge_green)
                    tvPaidBadge.setTextColor(ContextCompat.getColor(ctx, R.color.status_success))

                    btnTogglePaid.text = "Đã trả ✓"
                    btnTogglePaid.backgroundTintList =
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.status_success))
                } else {
                    tvPaidBadge.text = "Chưa trả"
                    tvPaidBadge.setBackgroundResource(R.drawable.bg_tv4_badge_orange)
                    tvPaidBadge.setTextColor(ContextCompat.getColor(ctx, R.color.brand_primary))

                    btnTogglePaid.text = "Đánh dấu đã trả"
                    btnTogglePaid.backgroundTintList =
                        ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.brand_primary))
                }

                btnShowQr.setOnClickListener { onShowVietQr(share) }
                btnTogglePaid.setOnClickListener { onTogglePaid(share) }
            }
        }
    }
}
