package com.group.smartfood.tv5

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.utils.AppConfig
import okhttp3.ResponseBody
import org.json.JSONArray
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class RevenueChartFragment : Fragment() {

    private var restaurantId: Int = 1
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
        val scroll = ScrollView(ctx)
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }

        root.addView(TextView(ctx).apply {
            text = "Doanh Thu 7 Ngày Gần Nhất (VNĐ)"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
        })
        barChart = BarChart(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 600).apply { setMargins(0, 12, 0, 32) }
            description.isEnabled = false
        }
        root.addView(barChart)

        root.addView(TextView(ctx).apply {
            text = "Top 5 Món Bán Chạy"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
        })
        pieChart = PieChart(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 650).apply { setMargins(0, 12, 0, 32) }
            description.isEnabled = false
        }
        root.addView(pieChart)

        scroll.addView(root)
        fetchReport()
        return scroll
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
                val json = JSONObject(response.body()?.string().orEmpty())
                val dataObj = json.optJSONObject("data") ?: json
                bindBarChart(dataObj.optJSONArray("daily_revenue") ?: JSONArray())
                bindPieChart(dataObj.optJSONArray("top_items") ?: JSONArray())
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isAdded) Toast.makeText(requireContext(), "Lỗi: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun bindBarChart(dailyArr: JSONArray) {
        val entries = ArrayList<BarEntry>()
        val labels = ArrayList<String>()
        for (i in 0 until dailyArr.length()) {
            val row = dailyArr.getJSONObject(i)
            entries.add(BarEntry(i.toFloat(), row.optDouble("revenue", row.optDouble("total_revenue", 0.0)).toFloat()))
            labels.add(row.optString("date", row.optString("order_date", "")).take(10).takeLast(5))
        }
        barChart.data = BarData(BarDataSet(entries, "Doanh thu").apply { color = Color.parseColor("#FF5722") })
        barChart.xAxis.valueFormatter = IndexAxisValueFormatter(labels)
        barChart.invalidate()
    }

    private fun bindPieChart(topArr: JSONArray) {
        val entries = ArrayList<PieEntry>()
        for (i in 0 until topArr.length()) {
            val row = topArr.getJSONObject(i)
            val qty = row.optInt("quantity_sold", row.optInt("total_sold", 0)).toFloat()
            if (qty > 0f) entries.add(PieEntry(qty, row.optString("item_name", row.optString("name", "Món ${i + 1}"))))
        }
        pieChart.data = PieData(PieDataSet(entries, "").apply { setColors(*ColorTemplate.MATERIAL_COLORS) })
        pieChart.invalidate()
    }
}