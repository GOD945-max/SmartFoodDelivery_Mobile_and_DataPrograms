package com.group.smartfood.ui.customer

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.OrderDto
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.utils.UiFormatters

class CustomerOrdersAdapter(
    private val onDetailQrClick: (OrderDto) -> Unit,
    private val onCancelClick: (OrderDto) -> Unit
) : RecyclerView.Adapter<CustomerOrdersAdapter.OrderViewHolder>() {

    private val orders = mutableListOf<OrderDto>()
    private var highlightOrderId: Int = -1

    fun submitOrders(newOrders: List<OrderDto>, highlightId: Int = highlightOrderId) {
        highlightOrderId = highlightId
        orders.clear()
        orders.addAll(newOrders)
        notifyDataSetChanged()
    }

    fun updateOrderStatus(orderId: Int, newStatus: String): Int {
        val index = orders.indexOfFirst { it.id == orderId }
        if (index < 0) return -1
        orders[index] = orders[index].copy(orderStatus = UiFormatters.normalizeOrderStatus(newStatus))
        notifyItemChanged(index)
        return index
    }

    fun findOrderPosition(orderId: Int): Int = orders.indexOfFirst { it.id == orderId }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrderViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_customer_order, parent, false)
        return OrderViewHolder(view)
    }

    override fun onBindViewHolder(holder: OrderViewHolder, position: Int) {
        holder.bind(orders[position])
    }

    override fun getItemCount(): Int = orders.size

    inner class OrderViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardRoot: LinearLayout = itemView.findViewById(R.id.cardOrderRoot)
        private val tvOrderId: TextView = itemView.findViewById(R.id.tvOrderId)
        private val tvOrderMeta: TextView = itemView.findViewById(R.id.tvOrderMeta)
        private val tvStatusBadge: TextView = itemView.findViewById(R.id.tvOrderStatusBadge)

        private val layoutProgressSteps: LinearLayout = itemView.findViewById(R.id.layoutProgressSteps)
        private val tvCancelledNotice: TextView = itemView.findViewById(R.id.tvOrderCancelledNotice)

        private val stepDots: List<View> = listOf(
            itemView.findViewById(R.id.stepDot0),
            itemView.findViewById(R.id.stepDot1),
            itemView.findViewById(R.id.stepDot2),
            itemView.findViewById(R.id.stepDot3),
            itemView.findViewById(R.id.stepDot4)
        )
        private val stepBars: List<View> = listOf(
            itemView.findViewById(R.id.stepBar0),
            itemView.findViewById(R.id.stepBar1),
            itemView.findViewById(R.id.stepBar2),
            itemView.findViewById(R.id.stepBar3)
        )
        private val stepLabels: List<TextView> = listOf(
            itemView.findViewById(R.id.stepLabel0),
            itemView.findViewById(R.id.stepLabel1),
            itemView.findViewById(R.id.stepLabel2),
            itemView.findViewById(R.id.stepLabel3),
            itemView.findViewById(R.id.stepLabel4)
        )

        private val tvItemsSummary: TextView = itemView.findViewById(R.id.tvOrderItemsSummary)
        private val tvAddressShort: TextView = itemView.findViewById(R.id.tvOrderAddressShort)
        private val tvTotalAmount: TextView = itemView.findViewById(R.id.tvOrderTotalAmount)
        private val btnDetailQr: MaterialButton = itemView.findViewById(R.id.btnOrderDetailQr)
        private val btnCancelOrder: MaterialButton = itemView.findViewById(R.id.btnCancelOrder)

        fun bind(order: OrderDto) {
            val ctx = itemView.context
            cardRoot.setBackgroundResource(
                if (order.id == highlightOrderId) R.drawable.bg_tv4_card_pale else R.drawable.bg_tv4_card
            )

            tvOrderId.text = "Đơn #${order.id}"

            val restaurantName = SeedFallbackData.getRestaurantById(order.restaurantId)?.brandName
                ?: "Nhà hàng #${order.restaurantId}"
            val timeStr = UiFormatters.formatShortTimestamp(order.createdAt)
            tvOrderMeta.text = if (timeStr.isNotBlank()) "$restaurantName • $timeStr" else restaurantName

            val fgColor = UiFormatters.orderStatusColorInt(order.orderStatus)
            val bgColor = UiFormatters.orderStatusBadgeBgColorInt(order.orderStatus)
            tvStatusBadge.text = UiFormatters.orderStatusLabel(order.orderStatus)
            tvStatusBadge.setTextColor(fgColor)
            val badgeDrawable = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 12f * ctx.resources.displayMetrics.density
                setColor(bgColor)
                setStroke((1 * ctx.resources.displayMetrics.density).toInt(), fgColor)
            }
            tvStatusBadge.background = badgeDrawable

            val stepIndex = UiFormatters.orderStatusStepIndex(order.orderStatus)
            if (stepIndex < 0) {
                layoutProgressSteps.visibility = View.GONE
                tvCancelledNotice.visibility = View.VISIBLE
            } else {
                layoutProgressSteps.visibility = View.VISIBLE
                tvCancelledNotice.visibility = View.GONE
                val activeColor = ContextCompat.getColor(ctx, R.color.brand_primary)
                val inactiveBarColor = ContextCompat.getColor(ctx, R.color.divider_light)
                val mutedTextColor = ContextCompat.getColor(ctx, R.color.text_secondary)

                for (i in stepDots.indices) {
                    val active = i <= stepIndex
                    stepDots[i].setBackgroundResource(
                        if (active) R.drawable.bg_tv4_chip_active else R.drawable.bg_tv4_chip_inactive
                    )
                    stepLabels[i].setTextColor(if (active) activeColor else mutedTextColor)
                    stepLabels[i].setTypeface(null, if (i == stepIndex) Typeface.BOLD else Typeface.NORMAL)
                }
                for (i in stepBars.indices) {
                    stepBars[i].setBackgroundColor(if (i < stepIndex) activeColor else inactiveBarColor)
                }
            }

            tvItemsSummary.text = if (order.items.isNotEmpty()) {
                order.items.joinToString(", ") { "${it.quantity}x ${it.name}" }
            } else {
                "Nhấn \"Chi tiết & Mã QR\" để xem danh sách món và lịch sử trạng thái"
            }

            tvAddressShort.text = "📍 ${order.deliveryAddress.ifBlank { "TP. Hồ Chí Minh" }}"
            tvTotalAmount.text = UiFormatters.formatVnd(order.totalAmount)

            val cancellable = UiFormatters.isOrderCancellable(order.orderStatus)
            btnCancelOrder.visibility = if (cancellable) View.VISIBLE else View.GONE

            btnDetailQr.setOnClickListener { onDetailQrClick(order) }
            btnCancelOrder.setOnClickListener { onCancelClick(order) }
        }
    }
}
