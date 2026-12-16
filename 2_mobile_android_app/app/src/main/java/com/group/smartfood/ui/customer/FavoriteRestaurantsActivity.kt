package com.group.smartfood.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.group.smartfood.R
import com.group.smartfood.data.api.ApiResult
import com.group.smartfood.data.api.CustomerApiRepository
import com.group.smartfood.data.api.RestaurantDto
import com.group.smartfood.utils.SessionManager
import kotlinx.coroutines.launch

class FavoriteRestaurantsActivity : AppCompatActivity() {

    private lateinit var pbFavorites: ProgressBar
    private lateinit var tvFavoritesEmpty: TextView
    private lateinit var tvFavoritesSubtitle: TextView
    private lateinit var rvFavorites: RecyclerView
    private lateinit var adapter: SampleRestaurantAdapter

    private lateinit var sessionManager: SessionManager
    private lateinit var apiRepository: CustomerApiRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_favorite_restaurants)

        sessionManager = SessionManager(this)
        apiRepository = CustomerApiRepository(sessionManager)

        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }
        pbFavorites = findViewById(R.id.pbFavorites)
        tvFavoritesEmpty = findViewById(R.id.tvFavoritesEmpty)
        tvFavoritesSubtitle = findViewById(R.id.tvFavoritesSubtitle)
        rvFavorites = findViewById(R.id.rvFavoriteRestaurants)

        adapter = SampleRestaurantAdapter { restaurant ->
            openRestaurantMenu(restaurant)
        }
        rvFavorites.layoutManager = LinearLayoutManager(this)
        rvFavorites.adapter = adapter

        loadFavorites()
    }

    private fun loadFavorites() {
        pbFavorites.visibility = View.VISIBLE
        tvFavoritesEmpty.visibility = View.GONE

        lifecycleScope.launch {
            val lat = sessionManager.getDeliveryLat()
            val lng = sessionManager.getDeliveryLng()
            when (val result = apiRepository.getRestaurants(lat, lng, null)) {
                is ApiResult.Success -> {
                    pbFavorites.visibility = View.GONE
                    val sorted = result.data.sortedByDescending { it.rating }
                    adapter.submitList(sorted)
                    tvFavoritesEmpty.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
                    tvFavoritesSubtitle.text = "${sorted.size} quán được yêu thích quanh bạn"
                }
                is ApiResult.Error -> {
                    pbFavorites.visibility = View.GONE
                    tvFavoritesEmpty.visibility = View.VISIBLE
                    tvFavoritesEmpty.text = result.message
                    Toast.makeText(this@FavoriteRestaurantsActivity, result.message, Toast.LENGTH_SHORT).show()
                }
            }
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
