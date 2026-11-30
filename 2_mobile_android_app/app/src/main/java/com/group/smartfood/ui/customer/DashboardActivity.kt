package com.group.smartfood.ui.customer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.animation.AnimationUtils
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import android.widget.ViewFlipper
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.RestaurantDto
import com.group.smartfood.data.local_room.CartRepository
import com.group.smartfood.ui.auth.LoginActivity
import com.group.smartfood.utils.AppConfig
import com.group.smartfood.utils.LocationHelper
import com.group.smartfood.utils.SessionManager
import kotlinx.coroutines.launch

class DashboardActivity : AppCompatActivity() {

    private lateinit var tvDeliverAddress: TextView
    private lateinit var tvUserBadgeName: TextView
    private lateinit var tvUserBadgeTier: TextView
    private lateinit var searchBarStub: EditText
    private lateinit var layoutActiveFilters: LinearLayout
    private lateinit var tvActiveFilterSummary: TextView
    private lateinit var tvRestaurantsStatus: TextView
    private lateinit var pbRestaurants: ProgressBar
    private lateinit var tvEmptyRestaurants: TextView
    private lateinit var rvRestaurants: RecyclerView
    private lateinit var bottomNav: BottomNavigationView

    private lateinit var sessionManager: SessionManager
    private lateinit var apiRepository: CustomerApiRepository
    private lateinit var cartRepository: CartRepository
    private lateinit var restaurantAdapter: SampleRestaurantAdapter

    private var currentLat: Double = AppConfig.DEFAULT_LAT
    private var currentLng: Double = AppConfig.DEFAULT_LNG
    private var activeQuery: String = ""
    private var activeSortBy: String = SearchFilterActivity.SORT_NEAREST
    private var activeFreeshipOnly: Boolean = false
    private var suppressNavSelection = false

    private val addressLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val data = result.data!!
            val selectedAddress = data.getStringExtra(AddressActivity.EXTRA_SELECTED_ADDRESS)
            val lat = data.getDoubleExtra(AddressActivity.EXTRA_SELECTED_LAT, currentLat)
            val lng = data.getDoubleExtra(AddressActivity.EXTRA_SELECTED_LNG, currentLng)
            val safe = LocationHelper.resolveSafeVietnamLocation(lat, lng)
            currentLat = safe.first
            currentLng = safe.second
            if (!selectedAddress.isNullOrBlank()) {
                sessionManager.saveDeliveryAddress(selectedAddress, currentLat, currentLng)
                tvDeliverAddress.text = selectedAddress
            }
            loadRestaurants()
        }
    }

    private val searchFilterLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && result.data != null) {
            val data = result.data!!
            activeQuery = data.getStringExtra(SearchFilterActivity.EXTRA_SEARCH_QUERY).orEmpty().trim()
            activeSortBy = data.getStringExtra(SearchFilterActivity.EXTRA_SORT_BY)
                ?.takeIf { it.isNotBlank() } ?: SearchFilterActivity.SORT_NEAREST
            activeFreeshipOnly = data.getBooleanExtra(SearchFilterActivity.EXTRA_FREESHIP_ONLY, false)
            updateFilterUi()
            loadRestaurants()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        sessionManager = SessionManager(this)
        apiRepository = CustomerApiRepository(sessionManager)
        cartRepository = CartRepository(this)

        tvDeliverAddress = findViewById(R.id.tvDeliverAddress)
        tvUserBadgeName = findViewById(R.id.tvUserBadgeName)
        tvUserBadgeTier = findViewById(R.id.tvUserBadgeTier)
        searchBarStub = findViewById(R.id.searchBarStub)
        layoutActiveFilters = findViewById(R.id.layoutActiveFilters)
        tvActiveFilterSummary = findViewById(R.id.tvActiveFilterSummary)
        tvRestaurantsStatus = findViewById(R.id.tvRestaurantsStatus)
        pbRestaurants = findViewById(R.id.pbRestaurants)
        tvEmptyRestaurants = findViewById(R.id.tvEmptyRestaurants)
        rvRestaurants = findViewById(R.id.rvRestaurants)
        bottomNav = findViewById(R.id.bottomNav)

        restaurantAdapter = SampleRestaurantAdapter { restaurant ->
            openRestaurantMenu(restaurant)
        }
        rvRestaurants.layoutManager = LinearLayoutManager(this)
        rvRestaurants.adapter = restaurantAdapter

        bindUserHeader()

        findViewById<LinearLayout>(R.id.btnAccountLogout).setOnClickListener {
            showAccountDialog()
        }

        findViewById<LinearLayout>(R.id.layoutDeliverTo).setOnClickListener {
            addressLauncher.launch(Intent(this, AddressActivity::class.java))
        }

        searchBarStub.setOnClickListener {
            val intent = Intent(this, SearchFilterActivity::class.java).apply {
                putExtra(SearchFilterActivity.EXTRA_SEARCH_QUERY, activeQuery)
                putExtra(SearchFilterActivity.EXTRA_SORT_BY, activeSortBy)
                putExtra(SearchFilterActivity.EXTRA_FREESHIP_ONLY, activeFreeshipOnly)
            }
            searchFilterLauncher.launch(intent)
        }

        findViewById<TextView>(R.id.btnClearFilters).setOnClickListener {
            activeQuery = ""
            activeSortBy = SearchFilterActivity.SORT_NEAREST
            activeFreeshipOnly = false
            updateFilterUi()
            loadRestaurants()
        }

        val bannerFlipper = findViewById<ViewFlipper>(R.id.bannerFlipper)
        findViewById<LinearLayout>(R.id.bannerFavoriteShortcut).setOnClickListener {
            startActivity(Intent(this, FavoriteRestaurantsActivity::class.java))
        }

        findViewById<TextView>(R.id.btnNextBanner).setOnClickListener {
            bannerFlipper.inAnimation = AnimationUtils.loadAnimation(this, android.R.anim.slide_in_left)
            bannerFlipper.outAnimation = AnimationUtils.loadAnimation(this, android.R.anim.slide_out_right)
            bannerFlipper.showNext()
        }

        findViewById<LinearLayout>(R.id.btnFlagshipHub).setOnClickListener {
            startActivity(Intent(this, FlagshipHubActivity::class.java))
        }

        findViewById<LinearLayout>(R.id.btnGroupOrderRoom).setOnClickListener {
            startActivity(Intent(this, GroupOrderActivity::class.java))
        }

        setupBottomNav()
        observeCartBadge()
        updateFilterUi()
        initLocationAndLoadRestaurants()
    }

    override fun onResume() {
        super.onResume()
        bindUserHeader()
        suppressNavSelection = true
        bottomNav.selectedItemId = R.id.nav_home
        suppressNavSelection = false
    }

    private fun bindUserHeader() {
        val displayName = sessionManager.getUsername()
            .ifBlank { sessionManager.getFullName() }
            .ifBlank { "Khách hàng" }
        val tier = sessionManager.getMemberTier()
        tvUserBadgeName.text = displayName
        tvUserBadgeTier.text = "$tier • Thoát"
    }

    private fun showAccountDialog() {
        val fullName = sessionManager.getFullName().ifBlank { sessionManager.getUsername().ifBlank { "Khách hàng" } }
        val username = sessionManager.getUsername().ifBlank { "—" }
        val role = sessionManager.getUserRole().ifBlank { "CUSTOMER" }
        val tier = sessionManager.getMemberTier()
        val points = sessionManager.getLoyaltyPoints()

        AlertDialog.Builder(this)
            .setTitle("Tài khoản của bạn")
            .setMessage(
                "Họ tên: $fullName\n" +
                    "Tên đăng nhập: $username\n" +
                    "Vai trò: $role\n" +
                    "Hạng thành viên: $tier ($points điểm)"
            )
            .setPositiveButton("Đăng xuất / Đổi vai trò") { _, _ ->
                sessionManager.clearSession()
                val intent = Intent(this, LoginActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                finish()
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun setupBottomNav() {
        bottomNav.selectedItemId = R.id.nav_home
        bottomNav.setOnItemSelectedListener { item ->
            if (suppressNavSelection) return@setOnItemSelectedListener true
            when (item.itemId) {
                R.id.nav_home -> true
                R.id.nav_orders -> {
                    openCustomerOrders()
                    true
                }
                R.id.nav_group -> {
                    startActivity(Intent(this, GroupOrderActivity::class.java))
                    true
                }
                R.id.nav_cart -> {
                    startActivity(Intent(this, CartActivity::class.java))
                    true
                }
                else -> false
            }
        }
    }

    private fun openCustomerOrders() {
        val intent = Intent().setClassName(
            this,
            "com.group.smartfood.ui.customer.CustomerOrdersActivity"
        )
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "Màn hình Đơn hàng chưa được đăng ký trong bản build này",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun observeCartBadge() {
        cartRepository.totalQuantityLiveData.observe(this) { totalQty ->
            val count = totalQty ?: 0
            if (count > 0) {
                val badge = bottomNav.getOrCreateBadge(R.id.nav_cart)
                badge.isVisible = true
                badge.number = count
                badge.backgroundColor = getColor(R.color.brand_primary)
                badge.badgeTextColor = getColor(R.color.surface_card)
            } else {
                bottomNav.removeBadge(R.id.nav_cart)
            }
        }
    }

    private fun initLocationAndLoadRestaurants() {
        val prefs = getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE)
        val hasSavedAddress = prefs.contains(SessionManager.KEY_DELIVERY_ADDRESS)
        if (hasSavedAddress) {
            currentLat = sessionManager.getDeliveryLat()
            currentLng = sessionManager.getDeliveryLng()
            tvDeliverAddress.text = sessionManager.getDeliveryAddress()
            loadRestaurants()
        } else {
            tvDeliverAddress.text = sessionManager.getDeliveryAddress()
            LocationHelper.fetchCurrentOrFallbackLocation(this) { lat, lng, isFallback ->
                if (isFinishing || isDestroyed) return@fetchCurrentOrFallbackLocation
                currentLat = lat
                currentLng = lng
                if (isFallback) {
                    tvDeliverAddress.text = SessionManager.DEFAULT_DELIVERY_ADDRESS
                } else {
                    tvDeliverAddress.text = "Vị trí hiện tại (%.4f, %.4f)".format(lat, lng)
                }
                loadRestaurants()
            }
        }
    }

    private fun updateFilterUi() {
        searchBarStub.setText(activeQuery)
        val parts = mutableListOf<String>()
        if (activeQuery.isNotBlank()) parts.add("Từ khóa: \"$activeQuery\"")
        if (activeFreeshipOnly) parts.add("Freeship")
        if (activeSortBy == SearchFilterActivity.SORT_TOP_RATED) parts.add("Đánh giá cao nhất")
        if (activeSortBy == SearchFilterActivity.SORT_POPULAR) parts.add("Phổ biến nhất")

        if (parts.isEmpty()) {
            layoutActiveFilters.visibility = View.GONE
        } else {
            layoutActiveFilters.visibility = View.VISIBLE
            tvActiveFilterSummary.text = "Đang lọc: ${parts.joinToString(" • ")}"
        }
    }

    private fun loadRestaurants() {
        pbRestaurants.visibility = View.VISIBLE
        tvEmptyRestaurants.visibility = View.GONE

        lifecycleScope.launch {
            val queryParam = activeQuery.takeIf { it.isNotBlank() }
            when (val result = apiRepository.getRestaurants(currentLat, currentLng, queryParam)) {
                is ApiResult.Success -> {
                    pbRestaurants.visibility = View.GONE
                    val filtered = applyLocalFilters(result.data)
                    restaurantAdapter.submitList(filtered)
                    tvEmptyRestaurants.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE

                    tvRestaurantsStatus.visibility = View.VISIBLE
                    tvRestaurantsStatus.text = if (result.fromOfflineFallback) {
                        "${filtered.size} quán • Offline seed"
                    } else {
                        "${filtered.size} quán"
                    }
                }
                is ApiResult.Error -> {
                    pbRestaurants.visibility = View.GONE
                    tvEmptyRestaurants.visibility = View.VISIBLE
                    tvEmptyRestaurants.text = result.message
                    Toast.makeText(this@DashboardActivity, result.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun applyLocalFilters(raw: List<RestaurantDto>): List<RestaurantDto> {
        val freeshipFiltered = if (activeFreeshipOnly) {
            raw.filter { it.isFreeship }
        } else {
            raw
        }
        return when (activeSortBy) {
            SearchFilterActivity.SORT_TOP_RATED ->
                freeshipFiltered.sortedWith(compareByDescending<RestaurantDto> { it.rating }.thenBy { it.distanceKm ?: Double.MAX_VALUE })
            SearchFilterActivity.SORT_POPULAR ->
                freeshipFiltered.sortedWith(compareByDescending<RestaurantDto> { it.isFreeship }.thenByDescending { it.rating })
            else ->
                freeshipFiltered.sortedWith(compareBy<RestaurantDto> { it.distanceKm ?: Double.MAX_VALUE }.thenBy { it.id })
        }
    }

    private fun openRestaurantMenu(restaurant: RestaurantDto) {
        val intent = Intent(this, RestaurantMenuActivity::class.java).apply {
            putExtra("RESTAURANT_ID", restaurant.id)
            putExtra("RESTAURANT_NAME", restaurant.name)
            putExtra("IS_GROUP_ORDER", false)
        }
        startActivity(intent)
    }
}
