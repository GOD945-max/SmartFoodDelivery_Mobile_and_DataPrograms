package com.group.smartfood.tv5

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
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

class MenuManageActivity : AppCompatActivity() {

    private var restaurantId: Int = 1
    private lateinit var listContainer: LinearLayout
    private val categories = mutableListOf<Pair<Int, String>>()
    private var isSubmittingAction: Boolean = false

    private fun extractErrorMessage(response: Response<ResponseBody>, fallbackPrefix: String): String {
        val raw = runCatching { response.errorBody()?.string().orEmpty() }.getOrDefault("")
        val parsed = runCatching { JSONObject(raw).optString("message", "").trim() }.getOrDefault("")
        return if (parsed.isNotBlank()) parsed else "$fallbackPrefix (${response.code()})"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restaurantId = intent.getIntExtra("restaurant_id", 1)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F9F9F9"))
        }
        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#FF6A13"))
            setPadding(24, 32, 24, 24)
            gravity = Gravity.CENTER_VERTICAL
        }
        headerRow.addView(TextView(this).apply {
            text = "Quản Lý Thực Đơn & Tồn Kho"
            textSize = 17f
            setTextColor(Color.WHITE)
            setTypeface(null, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        headerRow.addView(Button(this).apply {
            text = "+ Thêm món"
            textSize = 12f
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(20, 10, 20, 10)
            setBackgroundColor(Color.WHITE)
            setTextColor(Color.parseColor("#FF6A13"))
            setOnClickListener { showAddDialog() }
        })
        root.addView(headerRow)

        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
            setPadding(24, 20, 24, 24)
        }
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scrollView.addView(listContainer)
        root.addView(scrollView)

        setContentView(root)
        loadMenu()
    }

    private fun getApi() = getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE).let { prefs ->
        val baseUrl = prefs.getString("base_url", AppConfig.BASE_URL) ?: AppConfig.BASE_URL
        val jwt = prefs.getString(AppConfig.KEY_JWT_TOKEN, "") ?: ""
        RetrofitClient.create(baseUrl, jwt)
    }

    private fun loadMenu() {
        getApi().menu(restaurantId).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (isFinishing || isDestroyed) return
                if (!response.isSuccessful) {
                    Toast.makeText(this@MenuManageActivity, "Lỗi tải menu: ${response.code()}", Toast.LENGTH_SHORT).show()
                    return
                }
                val raw = response.body()?.string().orEmpty().trim()
                if (raw.isEmpty()) return
                val rootObj = JSONObject(raw)
                val cats = rootObj.optJSONArray("categories") ?: JSONArray()
                val items = JSONArray()
                categories.clear()
                for (i in 0 until cats.length()) {
                    val cat = cats.getJSONObject(i)
                    val catId = cat.optInt("id", 0)
                    val catName = cat.optString("name", "Danh mục #$catId")
                    if (catId > 0) categories.add(catId to catName)
                    val catItems = cat.optJSONArray("items") ?: JSONArray()
                    for (j in 0 until catItems.length()) items.put(catItems.getJSONObject(j))
                }
                renderMenu(items)
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isFinishing || isDestroyed) return
                Toast.makeText(this@MenuManageActivity, "Lỗi mạng: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun parsePriceToLong(obj: JSONObject): Long {
        if (obj.isNull("price")) return 0L
        val raw = obj.opt("price")?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return 0L
        return if (raw.matches(Regex("""^-?\d+(\.\d+)?$"""))) {
            raw.toBigDecimalOrNull()?.setScale(0, RoundingMode.HALF_UP)?.toLong() ?: 0L
        } else {
            UiFormatters.parseVndToLong(raw)
        }
    }

    private fun renderMenu(items: JSONArray) {
        listContainer.removeAllViews()
        if (items.length() == 0) {
            listContainer.addView(TextView(this).apply {
                text = "Chưa có món nào trong thực đơn."
                setTextColor(Color.parseColor("#777777"))
                setBackgroundResource(R.drawable.tv5_bg_card)
                setPadding(24, 32, 24, 32)
            })
            return
        }
        for (i in 0 until items.length()) {
            val obj = items.getJSONObject(i)
            val id = obj.optInt("id", 0)
            val name = obj.optString("name", "Món #$id")
            val price = parsePriceToLong(obj)
            val formattedPrice = UiFormatters.formatVnd(price)
            val stock = obj.optInt("stock_quantity", 0)
            val isAvailable = obj.optBoolean("is_available", stock > 0)

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.tv5_bg_card)
                setPadding(24, 20, 24, 20)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 16) }
            }

            card.addView(TextView(this).apply {
                text = name
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#222222"))
            })
            card.addView(TextView(this).apply {
                text = "Giá: $formattedPrice • Tồn kho: $stock\nTrạng thái: ${if (isAvailable) "ĐANG BÁN" else "HẾT HÀNG"}"
                textSize = 14f
                setTextColor(Color.parseColor("#555555"))
                setPadding(0, 6, 0, 12)
            })
            val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            btnRow.addView(Button(this).apply {
                text = "Sửa giá / Tồn kho"
                isAllCaps = false
                setBackgroundColor(Color.parseColor("#FF6A13"))
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, 10, 0)
                }
                setOnClickListener { showEditDialog(id, name, price, stock) }
            })
            btnRow.addView(Button(this).apply {
                text = "Xóa món"
                isAllCaps = false
                setOnClickListener { confirmDeleteItem(id, name) }
            })
            card.addView(btnRow)
            listContainer.addView(card)
        }
    }

    private fun showAddDialog() {
        if (categories.isEmpty()) {
            Toast.makeText(this, "Chưa tải được danh mục của quán để thêm món.", Toast.LENGTH_SHORT).show()
            return
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val spCategory = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@MenuManageActivity,
                android.R.layout.simple_spinner_dropdown_item,
                categories.map { it.second }
            )
        }
        val edtName = EditText(this).apply { hint = "Tên món (VD: Trà sữa Oolong)" }
        val edtPrice = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Giá bán (> 0 VNĐ)"
        }
        val edtStock = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            hint = "Tồn kho (>= 0)"
            setText("20")
        }
        layout.addView(TextView(this).apply { text = "Danh mục:" })
        layout.addView(spCategory)
        layout.addView(TextView(this).apply { text = "Tên món:" })
        layout.addView(edtName)
        layout.addView(TextView(this).apply { text = "Giá bán (VNĐ):" })
        layout.addView(edtPrice)
        layout.addView(TextView(this).apply { text = "Tồn kho:" })
        layout.addView(edtStock)

        AlertDialog.Builder(this)
            .setTitle("Thêm món mới")
            .setView(layout)
            .setPositiveButton("Tạo món") { _, _ ->
                val itemName = edtName.text.toString().trim()
                val newPrice = edtPrice.text.toString().toLongOrNull() ?: 0L
                val newStock = edtStock.text.toString().toIntOrNull() ?: -1
                if (itemName.isBlank() || newPrice <= 0L || newStock < 0) {
                    Toast.makeText(this, "Vui lòng nhập tên món, giá > 0 và tồn kho >= 0", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val categoryId = categories[spCategory.selectedItemPosition].first
                val body = JSONObject().apply {
                    put("category_id", categoryId)
                    put("name", itemName)
                    put("price", newPrice)
                    put("stock_quantity", newStock)
                }
                if (isSubmittingAction) return@setPositiveButton
                isSubmittingAction = true
                getApi().createMenuItem(restaurantId, body.requestBody()).enqueue(object : Callback<ResponseBody> {
                    override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                        isSubmittingAction = false
                        if (isFinishing || isDestroyed) return
                        if (response.isSuccessful) {
                            Toast.makeText(this@MenuManageActivity, "Đã thêm món mới!", Toast.LENGTH_SHORT).show()
                            loadMenu()
                        } else {
                            Toast.makeText(this@MenuManageActivity, extractErrorMessage(response, "Lỗi thêm món"), Toast.LENGTH_LONG).show()
                        }
                    }

                    override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                        isSubmittingAction = false
                        if (isFinishing || isDestroyed) return
                        Toast.makeText(this@MenuManageActivity, "Lỗi: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun confirmDeleteItem(itemId: Int, name: String) {
        AlertDialog.Builder(this)
            .setTitle("Xóa món \"$name\"?")
            .setMessage("Thao tác này sẽ xóa món khỏi thực đơn trên hệ thống.")
            .setPositiveButton("Xóa") { _, _ ->
                if (isSubmittingAction) return@setPositiveButton
                isSubmittingAction = true
                getApi().deleteMenuItem(itemId).enqueue(object : Callback<ResponseBody> {
                    override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                        isSubmittingAction = false
                        if (isFinishing || isDestroyed) return
                        if (response.isSuccessful) {
                            val raw = runCatching { response.body()?.string().orEmpty().trim() }.getOrDefault("")
                            val serverMsg = runCatching {
                                if (raw.startsWith("{")) JSONObject(raw).optString("message", "").trim() else ""
                            }.getOrDefault("")
                            Toast.makeText(
                                this@MenuManageActivity,
                                serverMsg.ifBlank { "Đã xóa món thành công!" },
                                Toast.LENGTH_SHORT
                            ).show()
                            loadMenu()
                        } else {
                            Toast.makeText(this@MenuManageActivity, extractErrorMessage(response, "Lỗi xóa món"), Toast.LENGTH_LONG).show()
                        }
                    }

                    override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                        isSubmittingAction = false
                        if (isFinishing || isDestroyed) return
                        Toast.makeText(this@MenuManageActivity, "Lỗi: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun showEditDialog(itemId: Int, name: String, currentPrice: Long, currentStock: Int) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 10)
        }
        val edtPrice = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(currentPrice.toString())
        }
        val edtStock = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(currentStock.toString())
        }
        layout.addView(TextView(this).apply { text = "Giá bán (VNĐ):" })
        layout.addView(edtPrice)
        layout.addView(TextView(this).apply { text = "Tồn kho:" })
        layout.addView(edtStock)

        AlertDialog.Builder(this)
            .setTitle("Cập nhật: $name")
            .setView(layout)
            .setPositiveButton("Lưu") { _, _ ->
                val newPrice = edtPrice.text.toString().toLongOrNull() ?: 0L
                val newStock = edtStock.text.toString().toIntOrNull() ?: -1
                if (newPrice <= 0L || newStock < 0) {
                    Toast.makeText(this, "Giá phải > 0 và tồn kho phải >= 0", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                val body = JSONObject().apply {
                    put("price", newPrice)
                    put("stock_quantity", newStock)
                }
                if (isSubmittingAction) return@setPositiveButton
                isSubmittingAction = true
                getApi().updateMenuItem(itemId, body.requestBody()).enqueue(object : Callback<ResponseBody> {
                    override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                        isSubmittingAction = false
                        if (isFinishing || isDestroyed) return
                        if (response.isSuccessful) {
                            Toast.makeText(this@MenuManageActivity, "Đã cập nhật thành công!", Toast.LENGTH_SHORT).show()
                            loadMenu()
                        } else {
                            Toast.makeText(this@MenuManageActivity, extractErrorMessage(response, "Lỗi cập nhật"), Toast.LENGTH_LONG).show()
                        }
                    }
                    override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                        isSubmittingAction = false
                        if (isFinishing || isDestroyed) return
                        Toast.makeText(this@MenuManageActivity, "Lỗi: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}