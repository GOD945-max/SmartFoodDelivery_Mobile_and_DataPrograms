package com.group.smartfood.ui.customer

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.google.android.material.button.MaterialButton
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.MenuCategoryDto
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.data.local_room.CartRepository
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.UiFormatters
import kotlinx.coroutines.launch
import java.util.Locale

class RestaurantMenuActivity : AppCompatActivity() {

    private var restaurantId: Int = 1
    private var restaurantName: String = ""
    private var isGroupOrder: Boolean = false
    private var roomCode: String = ""

    private var allCategories: List<MenuCategoryDto> = emptyList()
    private var selectedCategoryId: Int? = null
    private var hasLoadedOnce: Boolean = false

    private lateinit var txtMenuTitle: TextView
    private lateinit var txtMenuSubtitle: TextView
    private lateinit var tvModeBanner: TextView
    private lateinit var llCategoryTabs: LinearLayout
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var rvMenuItems: RecyclerView
    private lateinit var pbMenuLoading: ProgressBar
    private lateinit var layoutSoloCartBar: LinearLayout
    private lateinit var tvCartBarCount: TextView
    private lateinit var tvCartBarSubtotal: TextView
    private lateinit var layoutGroupReturnBar: LinearLayout
    private lateinit var btnReturnToGroupLobby: MaterialButton
    private lateinit var menuAdapter: MenuAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_restaurant_menu)

        val extraId = intent.getIntExtra("RESTAURANT_ID", -1)
        val extraName = intent.getStringExtra("RESTAURANT_NAME").orEmpty()
        isGroupOrder = intent.getBooleanExtra("IS_GROUP_ORDER", false)
        roomCode = intent.getStringExtra("ROOM_CODE").orEmpty().ifBlank { GroupOrderManager.roomCode }

        val seedRestaurant = when {
            extraId > 0 -> SeedFallbackData.getRestaurantById(extraId)
            extraName.isNotBlank() -> SeedFallbackData.restaurants.firstOrNull {
                it.name.contains(extraName, ignoreCase = true) ||
                    it.brandName.contains(extraName, ignoreCase = true)
            }
            else -> null
        } ?: SeedFallbackData.getRestaurantById(1)

        restaurantId = if (extraId > 0) extraId else (seedRestaurant?.id ?: 1)
        restaurantName = extraName.ifBlank { seedRestaurant?.name ?: "Highlands Coffee - Phố Đi Bộ Nguyễn Huệ" }

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        txtMenuTitle = findViewById(R.id.txtMenuTitle)
        txtMenuSubtitle = findViewById(R.id.txtMenuSubtitle)
        tvModeBanner = findViewById(R.id.tvMenuModeBanner)
        llCategoryTabs = findViewById(R.id.llMenuCategoryTabs)
        swipeRefresh = findViewById(R.id.swipeRefreshMenu)
        rvMenuItems = findViewById(R.id.rvMenuItems)
        pbMenuLoading = findViewById(R.id.pbMenuLoading)
        layoutSoloCartBar = findViewById(R.id.layoutSoloCartBar)
        tvCartBarCount = findViewById(R.id.tvCartBarCount)
        tvCartBarSubtotal = findViewById(R.id.tvCartBarSubtotal)
        layoutGroupReturnBar = findViewById(R.id.layoutGroupReturnBar)
        btnReturnToGroupLobby = findViewById(R.id.btnReturnToGroupLobby)

        txtMenuTitle.text = restaurantName
        txtMenuSubtitle.text = seedRestaurant?.let { r ->
            val shipText = if (r.isFreeship) "Freeship" else "Phí giao 15.000 đ"
            String.format(Locale.US, "★ %.2f • %d phút • %s", r.rating, r.prepTimeMinutes, shipText)
        } ?: "Thực đơn trực tuyến"

        menuAdapter = MenuAdapter { item ->
            val sheet = ItemCustomizationBottomSheet.newInstance(
                item = item,
                restaurantId = restaurantId,
                restaurantName = restaurantName,
                isGroupOrder = isGroupOrder,
                roomCode = roomCode
            )
            sheet.onItemAdded = {
                if (isGroupOrder) {
                    refreshGroupReturnBar()
                }
            }
            sheet.show(supportFragmentManager, ItemCustomizationBottomSheet.TAG)
        }

        rvMenuItems.layoutManager = LinearLayoutManager(this)
        rvMenuItems.adapter = menuAdapter

        swipeRefresh.setColorSchemeResources(R.color.brand_primary)
        swipeRefresh.setOnRefreshListener { loadMenu(isSwipeRefresh = true) }

        setupBottomBar()
        loadMenu(isSwipeRefresh = false)
    }

    override fun onResume() {
        super.onResume()
        if (hasLoadedOnce) {
            loadMenu(isSwipeRefresh = true)
        }
        if (isGroupOrder) {
            refreshGroupReturnBar()
        }
    }

    private fun setupBottomBar() {
        if (isGroupOrder) {
            layoutSoloCartBar.visibility = View.GONE
            tvModeBanner.visibility = View.VISIBLE
            tvModeBanner.text = "Chế độ Đặt Hàng Nhóm • Mã phòng ${roomCode.ifBlank { "Đang mở" }}"
            layoutGroupReturnBar.visibility = View.VISIBLE
            btnReturnToGroupLobby.setOnClickListener { finish() }
            refreshGroupReturnBar()
            return
        }

        layoutGroupReturnBar.visibility = View.GONE
        val cartRepo = CartRepository(this)
        findViewById<LinearLayout>(R.id.btnOpenCartFromMenu).setOnClickListener {
            startActivity(Intent(this, CartActivity::class.java))
        }
        cartRepo.cartItemsLiveData.observe(this) { items ->
            if (items.isNullOrEmpty()) {
                layoutSoloCartBar.visibility = View.GONE
            } else {
                layoutSoloCartBar.visibility = View.VISIBLE
                val totalQty = items.sumOf { it.quantity }
                val subtotal = cartRepo.calculateSubtotal(items)
                tvCartBarCount.text = "Giỏ hàng • $totalQty món"
                tvCartBarSubtotal.text = UiFormatters.formatVnd(subtotal)
            }
        }
    }

    private fun refreshGroupReturnBar() {
        val qty = GroupOrderManager.getTotalQuantity()
        val total = GroupOrderManager.getTotalAmount()
        btnReturnToGroupLobby.text = if (qty > 0) {
            "Về phòng nhóm ($qty món • ${UiFormatters.formatVnd(total)})"
        } else {
            "Quay lại phòng nhóm"
        }
    }

    private fun loadMenu(isSwipeRefresh: Boolean) {
        hasLoadedOnce = true
        if (!isSwipeRefresh) {
            pbMenuLoading.visibility = View.VISIBLE
        }
        val repo = CustomerApiRepository(SessionManager(this))

        lifecycleScope.launch {
            val result = repo.getMenu(restaurantId, allowOfflineFallback = true)
            pbMenuLoading.visibility = View.GONE
            swipeRefresh.isRefreshing = false

            when (result) {
                is ApiResult.Success -> {
                    allCategories = result.data.categories
                    GroupOrderManager.cacheMenuItems(result.data.allItems)
                    renderCategoryTabs()
                    renderFilteredMenu()
                    if (!isGroupOrder) {
                        if (result.fromOfflineFallback) {
                            tvModeBanner.visibility = View.VISIBLE
                            tvModeBanner.text = "Đang xem thực đơn ngoại tuyến — kéo xuống để làm mới tồn kho"
                        } else {
                            tvModeBanner.visibility = View.GONE
                        }
                    }
                }
                is ApiResult.Error -> {
                    val fallback = SeedFallbackData.getMenu(restaurantId)?.categories.orEmpty()
                    allCategories = fallback
                    GroupOrderManager.cacheMenuItems(fallback.flatMap { it.items })
                    renderCategoryTabs()
                    renderFilteredMenu()
                    Toast.makeText(
                        this@RestaurantMenuActivity,
                        "Không tải được thực đơn (${result.message})",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun renderCategoryTabs() {
        llCategoryTabs.removeAllViews()
        val totalCount = allCategories.sumOf { it.items.size }
        addCategoryChip("Tất cả ($totalCount)", null)
        allCategories.forEach { cat ->
            addCategoryChip("${cat.name} (${cat.items.size})", cat.id)
        }
    }

    private fun addCategoryChip(label: String, categoryId: Int?) {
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
            setTextColor(if (isActive) Color.WHITE else ContextCompat.getColor(this@RestaurantMenuActivity, R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener {
                selectedCategoryId = categoryId
                renderCategoryTabs()
                renderFilteredMenu()
            }
        }
        llCategoryTabs.addView(chip)
    }

    private fun renderFilteredMenu() {
        val catId = selectedCategoryId
        if (catId == null) {
            menuAdapter.submitCategories(allCategories, showHeaders = true)
        } else {
            menuAdapter.submitCategories(allCategories.filter { it.id == catId }, showHeaders = false)
        }
    }
}
