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
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.MenuCategoryDto
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.data.local_room.CartRepository
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.UiFormatters
import kotlinx.coroutines.launch

class FlagshipMenuActivity : AppCompatActivity() {

    private var restaurantId: Int = 1
    private var restaurantName: String = ""
    private var isGroupOrder: Boolean = false
    private var roomCode: String = ""

    private var allCategories: List<MenuCategoryDto> = emptyList()
    private var selectedCategoryId: Int? = null

    private lateinit var llCategoryTabs: LinearLayout
    private lateinit var rvMenu: RecyclerView
    private lateinit var pbLoading: ProgressBar
    private lateinit var layoutCartBar: LinearLayout
    private lateinit var tvCartCount: TextView
    private lateinit var tvCartSubtotal: TextView
    private lateinit var menuAdapter: MenuAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_flagship_menu)

        val extraId = intent.getIntExtra("RESTAURANT_ID", -1)
        val extraName = intent.getStringExtra("RESTAURANT_NAME")
            ?: intent.getStringExtra("BRAND_NAME")
            ?: ""
        isGroupOrder = intent.getBooleanExtra("IS_GROUP_ORDER", false)
        roomCode = intent.getStringExtra("ROOM_CODE").orEmpty()

        val matchedSeed = when {
            extraId > 0 -> SeedFallbackData.getRestaurantById(extraId)
            extraName.isNotBlank() -> SeedFallbackData.restaurants.firstOrNull {
                it.name.contains(extraName, ignoreCase = true) ||
                    it.brandName.contains(extraName, ignoreCase = true)
            }
            else -> null
        } ?: SeedFallbackData.getRestaurantById(1)

        restaurantId = if (extraId > 0) extraId else (matchedSeed?.id ?: 1)
        restaurantName = extraName.ifBlank { matchedSeed?.name ?: "Highlands Coffee - Phố Đi Bộ Nguyễn Huệ" }

        val brandInfo = intent.getStringExtra("BRAND_INFO")
            ?: matchedSeed?.let { "Mở cửa ${it.openTime?.take(5) ?: "07:00"} - ${it.closeTime?.take(5) ?: "22:00"} • ${it.address}" }
            ?: "Cửa hàng chính hãng SmartFood"
        val coverUrl = intent.getStringExtra("COVER_IMAGE_URL") ?: matchedSeed?.coverImageUrl

        findViewById<TextView>(R.id.tvMenuBrandName).text = restaurantName
        findViewById<TextView>(R.id.tvMenuBrandHours).text = brandInfo
        findViewById<TextView>(R.id.btnBackMenu).setOnClickListener { finish() }

        val ivCover = findViewById<ImageView>(R.id.ivFlagshipCover)
        if (!coverUrl.isNullOrBlank()) {
            Glide.with(this)
                .load(coverUrl)
                .centerCrop()
                .placeholder(R.drawable.bg_banner_gradient)
                .error(R.drawable.bg_banner_gradient)
                .into(ivCover)
        } else {
            ivCover.setImageResource(R.drawable.bg_banner_gradient)
        }

        llCategoryTabs = findViewById(R.id.llFlagshipCategoryTabs)
        rvMenu = findViewById(R.id.rvFlagshipMenu)
        pbLoading = findViewById(R.id.pbFlagshipMenuLoading)
        layoutCartBar = findViewById(R.id.layoutFlagshipCartBar)
        tvCartCount = findViewById(R.id.tvFlagshipCartCount)
        tvCartSubtotal = findViewById(R.id.tvFlagshipCartSubtotal)

        menuAdapter = MenuAdapter { dish ->
            val sheet = ItemCustomizationBottomSheet.newInstance(
                item = dish,
                restaurantId = restaurantId,
                restaurantName = restaurantName,
                isGroupOrder = isGroupOrder,
                roomCode = roomCode
            )
            sheet.show(supportFragmentManager, ItemCustomizationBottomSheet.TAG)
        }
        rvMenu.layoutManager = LinearLayoutManager(this)
        rvMenu.adapter = menuAdapter

        observeSoloCartBar()
        loadMenu()
    }

    private fun observeSoloCartBar() {
        if (isGroupOrder) {
            layoutCartBar.visibility = View.GONE
            return
        }
        val cartRepo = CartRepository(this)
        findViewById<LinearLayout>(R.id.btnFlagshipOpenCart).setOnClickListener {
            startActivity(Intent(this, CartActivity::class.java))
        }
        cartRepo.cartItemsLiveData.observe(this) { items ->
            if (items.isNullOrEmpty()) {
                layoutCartBar.visibility = View.GONE
            } else {
                layoutCartBar.visibility = View.VISIBLE
                val qty = items.sumOf { it.quantity }
                val subtotal = cartRepo.calculateSubtotal(items)
                tvCartCount.text = "Xem giỏ hàng • $qty món"
                tvCartSubtotal.text = UiFormatters.formatVnd(subtotal)
            }
        }
    }

    private fun loadMenu() {
        pbLoading.visibility = View.VISIBLE
        val repo = CustomerApiRepository(SessionManager(this))

        lifecycleScope.launch {
            val result = repo.getMenu(restaurantId, allowOfflineFallback = true)
            pbLoading.visibility = View.GONE

            when (result) {
                is ApiResult.Success -> {
                    allCategories = result.data.categories
                    renderCategoryTabs()
                    renderSelectedCategory()
                }
                is ApiResult.Error -> {
                    val fallback = SeedFallbackData.getMenu(restaurantId)?.categories.orEmpty()
                    allCategories = fallback
                    renderCategoryTabs()
                    renderSelectedCategory()
                    Toast.makeText(
                        this@FlagshipMenuActivity,
                        "Không tải được thực đơn mới nhất (${result.message})",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun renderCategoryTabs() {
        llCategoryTabs.removeAllViews()
        val totalItems = allCategories.sumOf { it.items.size }
        addTabChip("Tất cả ($totalItems)", null)
        allCategories.forEach { cat ->
            addTabChip("${cat.name} (${cat.items.size})", cat.id)
        }
    }

    private fun addTabChip(label: String, categoryId: Int?) {
        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        val isActive = selectedCategoryId == categoryId

        val chip = TextView(this).apply {
            text = label
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(8), dp(14), dp(8))
            isClickable = true
            isFocusable = true
            setBackgroundResource(if (isActive) R.drawable.bg_tv4_chip_active else R.drawable.bg_tv4_chip_inactive)
            setTextColor(if (isActive) Color.WHITE else ContextCompat.getColor(this@FlagshipMenuActivity, R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener {
                selectedCategoryId = categoryId
                renderCategoryTabs()
                renderSelectedCategory()
            }
        }
        llCategoryTabs.addView(chip)
    }

    private fun renderSelectedCategory() {
        val filterId = selectedCategoryId
        if (filterId == null) {
            menuAdapter.submitCategories(allCategories, showHeaders = true)
        } else {
            val chosen = allCategories.filter { it.id == filterId }
            menuAdapter.submitCategories(chosen, showHeaders = false)
        }
    }
}
