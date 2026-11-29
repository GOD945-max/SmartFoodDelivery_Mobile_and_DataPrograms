package com.group.smartfood.tv5

import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class MenuManageActivity : AppCompatActivity() {

    private var restaurantId: Int = 1
    private lateinit var listContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restaurantId = intent.getIntExtra("restaurant_id", 1)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F5F6F8"))
            setPadding(24, 24, 24, 24)
        }
        root.addView(TextView(this).apply {
            text = "Quản Lý Thực Đơn & Tồn Kho"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, 20)
        })

        val scrollView = ScrollView(this)
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scrollView.addView(listContainer)
        root.addView(scrollView)

        setContentView(root)
        loadMenu()
    }

    private fun getApi() = getSharedPreferences("smartfood_prefs", MODE_PRIVATE).let { prefs ->
        val baseUrl = prefs.getString("base_url", "http://10.0.2.2:3000") ?: "http://10.0.2.2:3000"
        val jwt = prefs.getString("jwt_token", "") ?: ""
        RetrofitClient.create(baseUrl, jwt)
    }

    private fun loadMenu() {
        getApi().menu(restaurantId).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (!response.isSuccessful) {
                    Toast.makeText(this@MenuManageActivity, "Lỗi tải menu: ${response.code()}", Toast.LENGTH_SHORT).show()
                    return
                }
                val raw = response.body()?.string().orEmpty().trim()
                val items = if (raw.startsWith("[")) JSONArray(raw)
                else JSONObject(raw).optJSONArray("data") ?: JSONObject(raw).optJSONArray("menu") ?: JSONArray()
                renderMenu(items)
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Toast.makeText(this@MenuManageActivity, "Lỗi mạng: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun renderMenu(items: JSONArray) {
        listContainer.removeAllViews()
        for (i in 0 until items.length()) {
            val obj = items.getJSONObject(i)
            val id = obj.optInt("id", 0)
            val name = obj.optString("name", "Món #$id")
            val price = obj.optLong("price", 0L)
            val stock = obj.optInt("stock_quantity", 0)
            val isAvailable = obj.optBoolean("is_available", stock > 0)

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(Color.WHITE)
                setPadding(24, 20, 24, 20)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 16) }
            }

            card.addView(TextView(this).apply {
                text = "$name\nGiá: $price VNĐ • Tồn kho: $stock\nTrạng thái: ${if (isAvailable) "ĐANG BÁN" else "HẾT HÀNG"}"
                textSize = 15f
            })
            card.addView(Button(this).apply {
                text = "Sửa giá / Nhập tồn kho"
                setOnClickListener { showEditDialog(id, name, price, stock) }
            })
            listContainer.addView(card)
        }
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
                val body = JSONObject().apply {
                    put("price", edtPrice.text.toString().toLongOrNull() ?: currentPrice)
                    put("stock_quantity", edtStock.text.toString().toIntOrNull() ?: currentStock)
                }
                getApi().updateMenuItem(itemId, body.requestBody()).enqueue(object : Callback<ResponseBody> {
                    override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                        if (response.isSuccessful) {
                            Toast.makeText(this@MenuManageActivity, "Đã cập nhật thành công!", Toast.LENGTH_SHORT).show()
                            loadMenu()
                        } else {
                            Toast.makeText(this@MenuManageActivity, "Lỗi: ${response.code()}", Toast.LENGTH_SHORT).show()
                        }
                    }
                    override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                        Toast.makeText(this@MenuManageActivity, "Lỗi: ${t.message}", Toast.LENGTH_SHORT).show()
                    }
                })
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}