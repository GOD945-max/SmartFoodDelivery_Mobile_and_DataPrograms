package com.group.smartfood.tv5

import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.group.smartfood.R
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.UiFormatters
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.math.RoundingMode

class PartnerOrdersFragment : Fragment() {

    private var restaurantId: Int = 1
    private var currentFilter: String? = null
    private lateinit var listContainer: LinearLayout
    private val filterButtons = mutableListOf<Pair<String?, Button>>()
    private var isUpdatingStatus: Boolean = false

    private val qrScannerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK && isAdded) {
            reloadOrders()
        }
    }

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
            setBackgroundColor(Color.parseColor("#F9F9F9"))
            setPadding(24, 16, 24, 16)
        }

        val filterScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, 12)
        }
        val filterRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val statuses = listOf(
            null to "Tất cả",
            "PENDING" to "Chờ duyệt",
            "ACCEPTED" to "Đã nhận",
            "COOKING" to "Đang nấu",
            "DELIVERING" to "Đang giao",
            "COMPLETED" to "Hoàn tất"
        )
        filterButtons.clear()
        statuses.forEach { (code, label) ->
            val btn = Button(ctx).apply {
                text = label
                textSize = 12f
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setPadding(24, 10, 24, 10)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 10, 0) }
                setOnClickListener {
                    currentFilter = code
                    updateFilterButtonStyles()
                    reloadOrders()
                }
            }
            filterButtons.add(code to btn)
            filterRow.addView(btn)
        }
        filterScroll.addView(filterRow)
        root.addView(filterScroll)
        updateFilterButtonStyles()

        val scrollView = ScrollView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        listContainer = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        scrollView.addView(listContainer)
        root.addView(scrollView)

        reloadOrders()
        return root
    }

    private fun updateFilterButtonStyles() {
        filterButtons.forEach { (code, button) ->
            val selected = code == currentFilter
            if (selected) {
                button.setBackgroundColor(Color.parseColor("#FF6A13"))
                button.setTextColor(Color.WHITE)
            } else {
                button.setBackgroundColor(Color.parseColor("#FFF1E8"))
                button.setTextColor(Color.parseColor("#FF6A13"))
            }
        }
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
                val orders = try {
                    when {
                        raw.isEmpty() -> JSONArray()
                        raw.startsWith("[") -> JSONArray(raw)
                        else -> {
                            val rootObj = JSONObject(raw)
                            rootObj.optJSONArray("data") ?: rootObj.optJSONArray("orders") ?: JSONArray()
                        }
                    }
                } catch (_: Exception) {
                    JSONArray()
                }
                renderOrders(orders)
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (!isAdded) return
                Toast.makeText(requireContext(), "Lỗi mạng: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun renderOrders(orders: JSONArray) {
        listContainer.removeAllViews()
        val ctx = requireContext()
        if (orders.length() == 0) {
            listContainer.addView(TextView(ctx).apply {
                text = "Không có đơn hàng nào."
                setTextColor(Color.parseColor("#777777"))
                setBackgroundResource(R.drawable.tv5_bg_card)
                setPadding(28, 32, 28, 32)
            })
            return
        }

        for (i in 0 until orders.length()) {
            val item = orders.optJSONObject(i) ?: continue
            val orderIdInt = item.optInt("id", item.optInt("order_id", 0))
            val orderId = optSafeString(item, "id")
                .ifBlank { optSafeString(item, "order_id") }
                .ifBlank { orderIdInt.toString() }
            val itemRestaurantId = item.optInt("restaurant_id", restaurantId).takeIf { it > 0 } ?: restaurantId
            val status = optSafeString(item, "order_status").ifBlank { "PENDING" }
            val formattedTotal = formatOrderTotal(item)
            val address = optSafeString(item, "delivery_address").ifBlank { "Khách tại quán" }
            val deliveryLat = optSafeDouble(item, "delivery_lat", AppConfig.DEFAULT_LAT)
            val deliveryLng = optSafeDouble(item, "delivery_lng", AppConfig.DEFAULT_LNG)
            val shipper = optSafeString(item, "shipper_name")
            val customerName = optSafeString(item, "customer_name")
            val customerPhone = optSafeString(item, "customer_phone")
            val itemsSummary = formatItemsSummary(item.optJSONArray("items"))

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.tv5_bg_card)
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
                setTextColor(UiFormatters.orderStatusColorInt(status))
            })

            val detailText = buildList {
                add("Tổng tiền: $formattedTotal")
                val customerParts = listOfNotNull(
                    customerName.takeIf { it.isNotBlank() },
                    customerPhone.takeIf { it.isNotBlank() }
                )
                if (customerParts.isNotEmpty()) {
                    add("Khách hàng: ${customerParts.joinToString(" • ")}")
                }
                add("Địa chỉ: $address")
                if (shipper.isNotBlank()) {
                    add("Shipper: $shipper")
                }
                if (itemsSummary.isNotBlank()) {
                    add("Món: $itemsSummary")
                }
            }.joinToString("\n")

            card.addView(TextView(ctx).apply {
                text = detailText
                textSize = 14f
                setTextColor(Color.parseColor("#222222"))
                setPadding(0, 8, 0, 12)
            })

            val actionRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            when (status) {
                "PENDING" -> {
                    actionRow.addView(Button(ctx).apply {
                        text = "Nhận đơn"
                        isAllCaps = false
                        setBackgroundColor(Color.parseColor("#FF6A13"))
                        setTextColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(0, 0, 10, 0)
                        }
                        setOnClickListener { updateStatus(orderId, "ACCEPTED", null) }
                    })
                    actionRow.addView(Button(ctx).apply {
                        text = "Hủy đơn"
                        isAllCaps = false
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        setOnClickListener { confirmCancelOrder(orderId) }
                    })
                }
                "ACCEPTED" -> {
                    actionRow.addView(Button(ctx).apply {
                        text = "Đang nấu"
                        isAllCaps = false
                        setBackgroundColor(Color.parseColor("#FF6A13"))
                        setTextColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(0, 0, 10, 0)
                        }
                        setOnClickListener { updateStatus(orderId, "COOKING", null) }
                    })
                    actionRow.addView(Button(ctx).apply {
                        text = "Hủy đơn"
                        isAllCaps = false
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        setOnClickListener { confirmCancelOrder(orderId) }
                    })
                }
                "COOKING" -> actionRow.addView(Button(ctx).apply {
                    text = "Giao Shipper"
                    isAllCaps = false
                    setBackgroundColor(Color.parseColor("#FF6A13"))
                    setTextColor(Color.WHITE)
                    setOnClickListener { promptShipperAndDeliver(orderId) }
                })
                "DELIVERING" -> {
                    actionRow.addView(Button(ctx).apply {
                        text = "Xem Bản Đồ"
                        isAllCaps = false
                        setBackgroundColor(Color.parseColor("#FF6A13"))
                        setTextColor(Color.WHITE)
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            setMargins(0, 0, 10, 0)
                        }
                        setOnClickListener {
                            startActivity(Intent(ctx, MapTrackingActivity::class.java).apply {
                                putExtra("order_id", orderIdInt)
                                putExtra("restaurant_id", itemRestaurantId)
                                putExtra("delivery_lat", deliveryLat)
                                putExtra("delivery_lng", deliveryLng)
                                putExtra("delivery_address", address)
                            })
                        }
                    })
                    actionRow.addView(Button(ctx).apply {
                        text = "Quét QR"
                        isAllCaps = false
                        layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        setOnClickListener {
                            qrScannerLauncher.launch(Intent(ctx, QrScannerActivity::class.java).apply {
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

    private fun optSafeString(obj: JSONObject, key: String): String {
        if (obj.isNull(key)) return ""
        return obj.optString(key, "").trim()
            .takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
            .orEmpty()
    }

    private fun optSafeDouble(obj: JSONObject, key: String, fallback: Double): Double {
        if (obj.isNull(key)) return fallback
        val value = obj.optDouble(key, fallback)
        return if (value.isNaN() || value.isInfinite()) fallback else value
    }

    private fun formatOrderTotal(item: JSONObject): String {
        val rawTotal = if (item.isNull("total_amount")) {
            "0"
        } else {
            item.opt("total_amount")?.toString()?.trim().orEmpty()
        }
        val normalized = if (rawTotal.matches(Regex("""^-?\d+(\.\d+)?$"""))) {
            rawTotal.toBigDecimalOrNull()?.setScale(0, RoundingMode.HALF_UP)?.toLong()?.toString() ?: "0"
        } else {
            rawTotal
        }
        return UiFormatters.formatVnd(UiFormatters.parseVndToLong(normalized))
    }

    private fun formatItemsSummary(itemsArray: JSONArray?): String {
        if (itemsArray == null || itemsArray.length() == 0) return ""
        val parts = mutableListOf<String>()
        for (i in 0 until itemsArray.length()) {
            val line = itemsArray.optJSONObject(i) ?: continue
            val name = optSafeString(line, "name").ifBlank { optSafeString(line, "item_name") }
            if (name.isBlank()) continue
            val qty = line.optInt("quantity", 1).coerceAtLeast(1)
            parts.add("${qty}x $name")
        }
        return parts.joinToString(", ")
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
        getApi().shippers().enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (!isAdded) return
                if (!response.isSuccessful) {
                    val err = response.errorBody()?.string().orEmpty()
                    showShipperLoadFallbackDialog(
                        orderId,
                        "Không tải được danh sách shipper (${response.code()}): ${err.ifBlank { "Lỗi máy chủ" }}"
                    )
                    return
                }
                val raw = response.body()?.string().orEmpty().trim()
                val shippersArr = try {
                    when {
                        raw.isEmpty() -> JSONArray()
                        raw.startsWith("[") -> JSONArray(raw)
                        else -> JSONObject(raw).optJSONArray("data") ?: JSONArray()
                    }
                } catch (_: Exception) {
                    JSONArray()
                }
                if (shippersArr.length() == 0) {
                    showShipperLoadFallbackDialog(orderId, "Hiện chưa có shipper nào trên hệ thống.")
                    return
                }

                val shipperIds = ArrayList<Int>(shippersArr.length())
                val labels = ArrayList<String>(shippersArr.length())
                for (i in 0 until shippersArr.length()) {
                    val s = shippersArr.optJSONObject(i) ?: continue
                    val id = s.optInt("id", 0)
                    if (id <= 0) continue
                    val fullName = optSafeString(s, "full_name")
                        .ifBlank { optSafeString(s, "username") }
                        .ifBlank { "Shipper #$id" }
                    val deliveringCount = s.optInt("delivering_count", 0)
                    shipperIds.add(id)
                    labels.add("$fullName (#$id) — Đang giao: $deliveringCount/2 đơn")
                }

                if (shipperIds.isEmpty()) {
                    showShipperLoadFallbackDialog(orderId, "Danh sách shipper không hợp lệ.")
                    return
                }

                AlertDialog.Builder(requireContext())
                    .setTitle("Chọn Shipper giao đơn #$orderId")
                    .setItems(labels.toTypedArray()) { _, which ->
                        val selectedId = shipperIds[which]
                        updateStatus(orderId, "DELIVERING", selectedId)
                    }
                    .setNegativeButton("Hủy", null)
                    .show()
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (!isAdded) return
                showShipperLoadFallbackDialog(orderId, "Lỗi mạng khi tải shipper: ${t.message}")
            }
        })
    }

    private fun showShipperLoadFallbackDialog(orderId: String, message: String) {
        if (!isAdded) return
        val ctx = requireContext()
        AlertDialog.Builder(ctx)
            .setTitle("Không thể tải danh sách Shipper")
            .setMessage(message)
            .setPositiveButton("Nhập ID thủ công") { _, _ ->
                val input = EditText(ctx).apply {
                    inputType = InputType.TYPE_CLASS_NUMBER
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
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun updateStatus(orderId: String, nextStatus: String, shipperId: Int?, reason: String? = null) {
        if (isUpdatingStatus) return
        isUpdatingStatus = true
        val json = JSONObject().apply {
            put("new_status", nextStatus)
            if (shipperId != null) put("shipper_id", shipperId)
            if (!reason.isNullOrBlank()) put("reason", reason)
        }
        getApi().updateStatus(orderId, json.requestBody()).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                isUpdatingStatus = false
                if (!isAdded) return
                if (response.isSuccessful) {
                    Toast.makeText(requireContext(), "Đã chuyển sang $nextStatus", Toast.LENGTH_SHORT).show()
                    reloadOrders()
                } else {
                    val errRaw = response.errorBody()?.string().orEmpty()
                    val parsedMsg = runCatching {
                        JSONObject(errRaw).optString("message", "").trim()
                    }.getOrDefault("")
                    AlertDialog.Builder(requireContext())
                        .setTitle("Không thể cập nhật (${response.code()})")
                        .setMessage(parsedMsg.ifBlank { errRaw.ifBlank { "Vi phạm ràng buộc Trigger (Shipper quá 2 đơn)." } })
                        .setPositiveButton("Đóng") { _, _ -> reloadOrders() }
                        .show()
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                isUpdatingStatus = false
                if (!isAdded) return
                Toast.makeText(requireContext(), "Lỗi: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }
}