package com.group.smartfood.tv5

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.data.*
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter
import com.github.mikephil.charting.utils.ColorTemplate
import com.group.smartfood.R
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.UiFormatters
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class RevenueChartFragment : Fragment() {

    private var restaurantId: Int = 1
    private lateinit var tvTotalRevenue: TextView
    private lateinit var tvTotalOrders: TextView
    private lateinit var tvAvgOrder: TextView
    private lateinit var barChart: BarChart
    private lateinit var pieChart: PieChart

    companion object {
        fun newInstance(restaurantId: Int): RevenueChartFragment {
            return RevenueChartFragment().apply {
                arguments = Bundle().apply { putInt("restaurant_id", restaurantId) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        restaurantId = arguments?.getInt("restaurant_id", 1) ?: 1
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val scroll = ScrollView(ctx).apply {
            setBackgroundColor(Color.parseColor("#F9F9F9"))
        }
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F9F9F9"))
            setPadding(24, 24, 24, 24)
        }

        val topRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, 16)
        }
        topRow.addView(TextView(ctx).apply {
            text = "Tổng Quan Doanh Thu"
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#222222"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        topRow.addView(Button(ctx).apply {
            text = "Làm mới"
            textSize = 12f
            isAllCaps = false
            minWidth = 0
            minimumWidth = 0
            setPadding(24, 10, 24, 10)
            setBackgroundColor(Color.parseColor("#FF6A13"))
            setTextColor(Color.WHITE)
            setOnClickListener { fetchReport() }
        })
        root.addView(topRow)

        val kpiRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 24) }
        }

        tvTotalRevenue = TextView(ctx)
        tvTotalOrders = TextView(ctx)
        tvAvgOrder = TextView(ctx)

        kpiRow.addView(buildKpiCard(ctx, "Tổng doanh thu", "0 đ", Color.parseColor("#FF6A13"), tvTotalRevenue, 10))
        kpiRow.addView(buildKpiCard(ctx, "Đơn hoàn tất", "0 đơn", Color.parseColor("#222222"), tvTotalOrders, 10))
        kpiRow.addView(buildKpiCard(ctx, "TB / đơn", "0 đ", Color.parseColor("#222222"), tvAvgOrder, 0))
        root.addView(kpiRow)

        val barCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.tv5_bg_card)
            setPadding(20, 20, 20, 20)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 20) }
        }
        barCard.addView(TextView(ctx).apply {
            text = "Doanh Thu 7 Ngày Gần Nhất (VNĐ)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#222222"))
        })
        barChart = BarChart(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 600).apply { setMargins(0, 12, 0, 8) }
            description.isEnabled = false
        }
        barCard.addView(barChart)
        root.addView(barCard)

        val pieCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.tv5_bg_card)
            setPadding(20, 20, 20, 20)
        }
        pieCard.addView(TextView(ctx).apply {
            text = "Top 5 Món Bán Chạy"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#222222"))
        })
        pieChart = PieChart(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 650).apply { setMargins(0, 12, 0, 8) }
            description.isEnabled = false
        }
        pieCard.addView(pieChart)
        root.addView(pieCard)

        scroll.addView(root)
        fetchReport()
        return scroll
    }

    private fun buildKpiCard(
        ctx: Context,
        title: String,
        initialValue: String,
        valueColor: Int,
        valueView: TextView,
        endMarginPx: Int
    ): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.tv5_bg_card)
            setPadding(18, 18, 18, 18)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, endMarginPx, 0)
            }
            addView(TextView(ctx).apply {
                text = title
                textSize = 12f
                setTextColor(Color.parseColor("#777777"))
            })
            valueView.apply {
                text = initialValue
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(valueColor)
                setPadding(0, 6, 0, 0)
            }
            addView(valueView)
        }
    }

    private fun fetchReport() {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        val toDate = sdf.format(cal.time)
        cal.add(Calendar.DAY_OF_YEAR, -6)
        val fromDate = sdf.format(cal.time)

        val prefs = requireContext().getSharedPreferences(AppConfig.PREFS_NAME, Context.MODE_PRIVATE)
        val baseUrl = prefs.getString("base_url", AppConfig.BASE_URL) ?: AppConfig.BASE_URL
        val jwt = prefs.getString(AppConfig.KEY_JWT_TOKEN, "") ?: ""

        RetrofitClient.create(baseUrl, jwt).report(restaurantId, fromDate, toDate).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (!isAdded) return
                if (!response.isSuccessful) {
                    Toast.makeText(requireContext(), "Lỗi tải báo cáo: ${response.code()}", Toast.LENGTH_SHORT).show()
                    return
                }
                val raw = response.body()?.string().orEmpty().trim()
                if (raw.isEmpty()) return
                val json = JSONObject(raw)
                val dataObj = json.optJSONObject("data") ?: json

                val totalRevenue = dataObj.opt("total_revenue")
                    ?.toString()
                    ?.trim()
                    ?.toBigDecimalOrNull()
                    ?.setScale(0, RoundingMode.HALF_UP)
                    ?.toLong()
                    ?: 0L
                val totalOrders = dataObj.optInt("total_orders", 0)
                val avgOrder = if (totalOrders > 0) totalRevenue / totalOrders else 0L

                tvTotalRevenue.text = UiFormatters.formatVnd(totalRevenue)
                tvTotalOrders.text = "$totalOrders đơn"
                tvAvgOrder.text = UiFormatters.formatVnd(avgOrder)

                bindBarChart(dataObj.optJSONArray("daily_revenue") ?: JSONArray())
                bindPieChart(dataObj.optJSONArray("top_items") ?: JSONArray())
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (!isAdded) return
                Toast.makeText(requireContext(), "Lỗi: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun bindBarChart(dailyArr: JSONArray) {
        val entries = ArrayList<BarEntry>()
        val labels = ArrayList<String>()
        for (i in 0 until dailyArr.length()) {
            val row = dailyArr.optJSONObject(i) ?: continue
            val revRaw = (row.opt("revenue") ?: row.opt("total_revenue"))?.toString()?.trim()
            val revFloat = revRaw?.toBigDecimalOrNull()?.toFloat() ?: 0f
            entries.add(BarEntry(i.toFloat(), revFloat))
            labels.add(row.optString("date", row.optString("order_date", "")).take(10).takeLast(5))
        }
        barChart.data = BarData(BarDataSet(entries, "Doanh thu").apply { color = Color.parseColor("#FF6A13") })
        barChart.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
        barChart.invalidate()
    }

    private fun bindPieChart(topArr: JSONArray) {
        val entries = ArrayList<PieEntry>()
        for (i in 0 until topArr.length()) {
            val row = topArr.optJSONObject(i) ?: continue
            val qty = row.optInt("quantity_sold", row.optInt("total_sold", 0)).toFloat()
            if (qty > 0f) entries.add(PieEntry(qty, row.optString("item_name", row.optString("name", "Món ${i + 1}"))))
        }
        pieChart.data = PieData(PieDataSet(entries, "").apply { setColors(*ColorTemplate.MATERIAL_COLORS) })
        pieChart.invalidate()
    }
}