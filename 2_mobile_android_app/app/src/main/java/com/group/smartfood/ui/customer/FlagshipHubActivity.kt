package com.group.smartfood.ui.customer

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.google.android.material.card.MaterialCardView
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.RestaurantDto
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.utils.SessionManager
import kotlinx.coroutines.launch
import java.util.Locale

class FlagshipHubActivity : AppCompatActivity() {

    private lateinit var rvFlagship: RecyclerView
    private lateinit var pbLoading: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var adapter: FlagshipRestaurantAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_flagship_hub)

        findViewById<TextView>(R.id.btnBackHub).setOnClickListener { finish() }
        rvFlagship = findViewById(R.id.rvFlagshipRestaurants)
        pbLoading = findViewById(R.id.pbFlagshipLoading)
        tvStatus = findViewById(R.id.tvFlagshipStatus)

        val isGroupOrder = intent.getBooleanExtra("IS_GROUP_ORDER", false)
        adapter = FlagshipRestaurantAdapter { restaurant ->
            openBrandMenu(restaurant, isGroupOrder)
        }
        rvFlagship.layoutManager = LinearLayoutManager(this)
        rvFlagship.adapter = adapter

        loadFlagshipRestaurants()
    }

    private fun loadFlagshipRestaurants() {
        pbLoading.visibility = View.VISIBLE
        val session = SessionManager(this)
        val repo = CustomerApiRepository(session)

        lifecycleScope.launch {
            val result = repo.getRestaurants(
                lat = session.getDeliveryLat(),
                lng = session.getDeliveryLng(),
                allowOfflineFallback = true
            )
            pbLoading.visibility = View.GONE

            when (result) {
                is ApiResult.Success -> {
                    val list = result.data.ifEmpty { SeedFallbackData.restaurants }
                    adapter.submitList(list)
                    if (result.fromOfflineFallback) {
                        tvStatus.visibility = View.VISIBLE
                        tvStatus.text = "Đang hiển thị danh sách cửa hàng chính hãng (ngoại tuyến)"
                    } else {
                        tvStatus.visibility = View.GONE
                    }
                }
                is ApiResult.Error -> {
                    adapter.submitList(SeedFallbackData.restaurants)
                    tvStatus.visibility = View.VISIBLE
                    tvStatus.text = "Không tải được từ máy chủ (${result.message}) — hiển thị danh sách mẫu"
                }
            }
        }
    }

    private fun openBrandMenu(restaurant: RestaurantDto, isGroupOrder: Boolean) {
        val hoursText = if (!restaurant.openTime.isNullOrBlank() && !restaurant.closeTime.isNullOrBlank()) {
            "Mở cửa ${restaurant.openTime.take(5)} - ${restaurant.closeTime.take(5)} • ${restaurant.address}"
        } else {
            restaurant.address
        }
        val intent = Intent(this, FlagshipMenuActivity::class.java).apply {
            putExtra("RESTAURANT_ID", restaurant.id)
            putExtra("RESTAURANT_NAME", restaurant.name)
            putExtra("BRAND_NAME", restaurant.brandName)
            putExtra("BRAND_INFO", hoursText)
            putExtra("COVER_IMAGE_URL", restaurant.coverImageUrl)
            putExtra("IS_FREESHIP", restaurant.isFreeship)
            putExtra("RATING", restaurant.rating)
            putExtra("PREP_TIME", restaurant.prepTimeMinutes)
            putExtra("IS_GROUP_ORDER", isGroupOrder)
        }
        startActivity(intent)
    }

    private class FlagshipRestaurantAdapter(
        private val onClick: (RestaurantDto) -> Unit
    ) : RecyclerView.Adapter<FlagshipRestaurantAdapter.Holder>() {

        private val items = mutableListOf<RestaurantDto>()

        fun submitList(list: List<RestaurantDto>) {
            items.clear()
            items.addAll(list)
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val density = ctx.resources.displayMetrics.density
            fun dp(v: Int): Int = (v * density).toInt()

            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_tv4_card)
                isClickable = true
                isFocusable = true
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(14) }
            }

            val imgCard = MaterialCardView(ctx).apply {
                radius = dp(12).toFloat()
                cardElevation = 0f
                strokeWidth = 0
                setCardBackgroundColor(Color.parseColor("#F0F0F0"))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    dp(144)
                )
            }
            val ivCover = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
            imgCard.addView(ivCover)
            card.addView(imgCard)

            val body = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(14))
            }

            val badgeRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tvBrandBadge = TextView(ctx).apply {
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.brand_primary))
                setBackgroundResource(R.drawable.bg_tv4_badge_orange)
                setPadding(dp(8), dp(3), dp(8), dp(3))
            }
            val tvFreeship = TextView(ctx).apply {
                text = "Freeship"
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.status_success))
                setBackgroundResource(R.drawable.bg_tv4_badge_green)
                setPadding(dp(8), dp(3), dp(8), dp(3))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(8) }
            }
            badgeRow.addView(tvBrandBadge)
            badgeRow.addView(tvFreeship)

            val tvName = TextView(ctx).apply {
                textSize = 16f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                setPadding(0, dp(8), 0, 0)
            }
            val tvAddress = TextView(ctx).apply {
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                setPadding(0, dp(4), 0, 0)
            }
            val tvMeta = TextView(ctx).apply {
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                setPadding(0, dp(8), 0, 0)
            }

            body.addView(badgeRow)
            body.addView(tvName)
            body.addView(tvAddress)
            body.addView(tvMeta)
            card.addView(body)

            return Holder(card, ivCover, tvBrandBadge, tvFreeship, tvName, tvAddress, tvMeta)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val r = items[position]
            holder.tvBrandBadge.text = "FLAGSHIP • ${r.brandName.uppercase(Locale.getDefault())}"
            holder.tvFreeship.visibility = if (r.isFreeship) View.VISIBLE else View.GONE
            holder.tvName.text = r.name
            holder.tvAddress.text = r.address
            val distStr = r.distanceKm?.let { String.format(Locale.US, " • %.1f km", it) }.orEmpty()
            holder.tvMeta.text = String.format(
                Locale.US,
                "★ %.2f • Chuẩn bị %d phút%s",
                r.rating,
                r.prepTimeMinutes,
                distStr
            )

            val cover = r.coverImageUrl?.trim()
            if (!cover.isNullOrEmpty()) {
                Glide.with(holder.ivCover)
                    .load(cover)
                    .centerCrop()
                    .transition(DrawableTransitionOptions.withCrossFade())
                    .placeholder(R.drawable.bg_tv4_badge_gray)
                    .error(R.drawable.bg_tv4_badge_gray)
                    .into(holder.ivCover)
            } else {
                holder.ivCover.setImageResource(R.drawable.bg_tv4_badge_gray)
            }

            holder.itemView.setOnClickListener { onClick(r) }
        }

        class Holder(
            view: View,
            val ivCover: ImageView,
            val tvBrandBadge: TextView,
            val tvFreeship: TextView,
            val tvName: TextView,
            val tvAddress: TextView,
            val tvMeta: TextView
        ) : RecyclerView.ViewHolder(view)
    }
}
