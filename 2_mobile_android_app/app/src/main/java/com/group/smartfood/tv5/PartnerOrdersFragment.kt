package com.group.smartfood.tv5

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.fragment.app.Fragment
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import com.group.smartfood.utils.AppConfig
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class PartnerOrdersFragment : Fragment() {

    private var restaurantId: Int = 1
    private var currentFilter: String? = null
    private lateinit var listContainer: LinearLayout

    companion object {
        fun newInstance(restaurantId: Int): PartnerOrdersFragment {
            return PartnerOrdersFragment().apply {
                arguments = Bundle().apply { putInt("restaurant_id", restaurantId) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restaurantId = arguments?.getInt("restaurant_id", 1) ?: 1
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 16, 24, 16)
        }

        val filterScroll = HorizontalScrollView(ctx)
        val filterRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val statuses = listOf(
            null to "Tất cả",
            "PENDING" to "Chờ duyệt",
            "ACCEPTED" to "Đã nhận",
            "COOKING" to "Đang nấu",
            "DELIVERING" to "Đang giao"
        )
        statuses.forEach { (code, label) ->
            filterRow.addView(Button(ctx).apply {
                text = label
                textSize = 12f
                setOnClickListener {
                    currentFilter = code
                    reloadOrders()
                }
            })
        }
        filterScroll.addView(filterRow)
        root.addView(filterScroll)

        val scrollView = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listContainer = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scrollView.addView(listContainer)
        root.addView(scrollView)

        reloadOrders()
        return root
    }

    private fun getApi() = requireContext().getSharedPreferences(AppConfig.PREFS_NAME, Context.MODE_PRIVATE).let { prefs ->
        val baseUrl = prefs.getString("base_url", AppConfig.BASE_URL) ?: AppConfig.BASE_URL
        val jwt = prefs.getString(AppConfig.KEY_JWT_TOKEN, "") ?: ""
        RetrofitClient.create(baseUrl, jwt)
    }

    override fun onResume() {
        super.onResume()
        reloadOrders()
    }

    fun reloadOrders() {
        getApi().restaurantOrders(restaurantId, currentFilter).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (!isAdded) return
                if (!response.isSuccessful) {
                    Toast.makeText(requireContext(), "Lỗi tải đơn: ${response.code()}", Toast.LENGTH_SHORT).show()
                    return
                }
                val raw = response.body()?.string().orEmpty().trim()
                val orders = if (raw.startsWith("[")) JSONArray(raw)
                else JSONObject(raw).optJSONArray("data") ?: JSONObject(raw).optJSONArray("orders") ?: JSONArray()
                renderOrders(orders)
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isAdded) Toast.makeText(requireContext(), "Lỗi mạng: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun renderOrders(orders: JSONArray) {
        listContainer.removeAllViews()
        val ctx = requireContext()
        if (orders.length() == 0) {
            listContainer.addView(TextView(ctx).apply {
                text = "Không có đơn hàng nào."
                setPadding(16, 32, 16, 32)
            })
            return
        }

        for (i in 0 until orders.length()) {
            val item = orders.getJSONObject(i)
            val orderId = item.optString("id", item.optString("order_id", "0"))
            val status = item.optString("order_status", "PENDING")
            val total = item.optString("total_amount", "0")
            val address = item.optString("delivery_address", "Khách tại quán")
            val shipper = item.optString("shipper_name", "")

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.WHITE)
                setPadding(28, 24, 28, 24)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 20) }
            }

            card.addView(TextView(ctx).apply {
                text = "Đơn #$orderId • [$status]"
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
            })
            card.addView(TextView(ctx).apply {
                text = "Tổng tiền: $total VNĐ\nĐịa chỉ: $address" +
                        if (shipper.isNotBlank() && shipper != "null") "\nShipper: $shipper" else ""
                setPadding(0, 8, 0, 12)
            })

            val actionRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            when (status) {
                "PENDING" -> {
                    actionRow.addView(Button(ctx).apply {
                        text = "Nhận đơn"
                        setOnClickListener { updateStatus(orderId, "ACCEPTED", null) }
                    })
                    actionRow.addView(Button(ctx).apply {
                        text = "Hủy đơn"
                        setOnClickListener { confirmCancelOrder(orderId) }
                    })
                }
                "ACCEPTED" -> {
                    actionRow.addView(Button(ctx).apply {
                        text = "Đang nấu"
                        setOnClickListener { updateStatus(orderId, "COOKING", null) }
                    })
                    actionRow.addView(Button(ctx).apply {
                        text = "Hủy đơn"
                        setOnClickListener { confirmCancelOrder(orderId) }
                    })
                }
                "COOKING" -> actionRow.addView(Button(ctx).apply {
                    text = "Giao Shipper"
                    setOnClickListener { promptShipperAndDeliver(orderId) }
                })
                "DELIVERING" -> {
                    actionRow.addView(Button(ctx).apply {
                        text = "Quét QR"
                        setOnClickListener {
                            startActivity(Intent(ctx, QrScannerActivity::class.java).apply {
                                putExtra("order_id", orderId)
                            })
                        }
                    })
                }
            }
            card.addView(actionRow)
            listContainer.addView(card)
        }
    }

    private fun confirmCancelOrder(orderId: String) {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            hint = "Lý do hủy đơn"
            setText("Quán tạm hết món")
        }
        AlertDialog.Builder(ctx)
            .setTitle("Hủy đơn #$orderId")
            .setView(input)
            .setPositiveButton("Xác nhận hủy") { _, _ ->
                val reason = input.text.toString().trim().ifEmpty { "Chủ quán hủy đơn" }
                updateStatus(orderId, "CANCELLED", null, reason)
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun promptShipperAndDeliver(orderId: String) {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = "Nhập ID Shipper (VD: 8 = shipper_nam)"
            setText("8")
        }
        AlertDialog.Builder(ctx)
            .setTitle("Gán Shipper giao đơn #$orderId")
            .setView(input)
            .setPositiveButton("Xác nhận") { _, _ ->
                val shipperId = input.text.toString().trim().toIntOrNull() ?: 8
                updateStatus(orderId, "DELIVERING", shipperId)
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun updateStatus(orderId: String, nextStatus: String, shipperId: Int?, reason: String? = null) {
        val json = JSONObject().apply {
            put("new_status", nextStatus)
            if (shipperId != null) put("shipper_id", shipperId)
            if (!reason.isNullOrBlank()) put("reason", reason)
        }
        getApi().updateStatus(orderId, json.requestBody()).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (!isAdded) return
                if (response.isSuccessful) {
                    Toast.makeText(requireContext(), "Đã chuyển sang $nextStatus", Toast.LENGTH_SHORT).show()
                    reloadOrders()
                } else {
                    val errMsg = response.errorBody()?.string().orEmpty()
                    AlertDialog.Builder(requireContext())
                        .setTitle("Không thể cập nhật (${response.code()})")
                        .setMessage(errMsg.ifBlank { "Vi phạm ràng buộc Trigger (Shipper quá 2 đơn)." })
                        .setPositiveButton("Đóng", null)
                        .show()
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isAdded) Toast.makeText(requireContext(), "Lỗi: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }
}