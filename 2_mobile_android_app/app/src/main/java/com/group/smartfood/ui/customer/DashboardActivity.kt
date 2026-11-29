package com.group.smartfood.ui.customer

import android.content.Intent
import android.os.Bundle
import android.view.animation.AnimationUtils
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.widget.ViewFlipper
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.group.smartfood.R
import kotlinx.coroutines.launch

class DashboardActivity:AppCompatActivity(){
    private lateinit var tvDeliverAddress:TextView
    private lateinit var rvRestaurants:RecyclerView
    private lateinit var bottomNav:BottomNavigationView

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        tvDeliverAddress=findViewById(R.id.tvDeliverAddress)
        rvRestaurants=findViewById(R.id.rvRestaurants)
        bottomNav=findViewById(R.id.bottomNav)

        rvRestaurants.layoutManager=LinearLayoutManager(this)

        val layoutDeliverTo=findViewById<LinearLayout>(R.id.layoutDeliverTo)
        layoutDeliverTo.setOnClickListener{
            startActivity(Intent(this,AddressActivity::class.java))
        }

        val searchBarStub=findViewById<EditText>(R.id.searchBarStub)
        searchBarStub.setOnClickListener{
            startActivity(Intent(this,SearchFilterActivity::class.java))
        }

        val bannerFlipper=findViewById<ViewFlipper>(R.id.bannerFlipper)
        val bannerFavoriteShortcut=findViewById<LinearLayout>(R.id.bannerFavoriteShortcut)
        bannerFavoriteShortcut.setOnClickListener{
            startActivity(Intent(this,FavoriteRestaurantsActivity::class.java))
        }

        val btnNextBanner=findViewById<TextView>(R.id.btnNextBanner)
        btnNextBanner.setOnClickListener{
            bannerFlipper.inAnimation=AnimationUtils.loadAnimation(this,android.R.anim.slide_in_left)
            bannerFlipper.outAnimation=AnimationUtils.loadAnimation(this,android.R.anim.slide_out_right)
            bannerFlipper.showNext()
        }

        val btnFlagshipHub=findViewById<LinearLayout>(R.id.btnFlagshipHub)
        btnFlagshipHub.setOnClickListener{
            startActivity(Intent(this,FlagshipHubActivity::class.java))
        }

        val btnGroupOrderRoom=findViewById<LinearLayout>(R.id.btnGroupOrderRoom)
        btnGroupOrderRoom.setOnClickListener{
            startActivity(Intent(this,GroupOrderActivity::class.java))
        }

        setupBottomNav()
        loadRestaurants()
    }

    private fun setupBottomNav(){
        bottomNav.selectedItemId=R.id.nav_home
        bottomNav.setOnItemSelectedListener{item->
            when(item.itemId){
                R.id.nav_home->true
                R.id.nav_orders->{
                    Toast.makeText(this,"Orders screen coming soon",Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.nav_group->{
                    startActivity(Intent(this,GroupOrderActivity::class.java))
                    true
                }
                R.id.nav_cart->{
                    startActivity(Intent(this,CartActivity::class.java))
                    true
                }
                else->false
            }
        }
    }

    private fun loadRestaurants(){
        lifecycleScope.launch{
            try{
                val lat=10.7756
                val lng=106.6924
                tvDeliverAddress.text="Ho Chi Minh, Viet Nam ($lat, $lng)"
            }catch(e:Exception){
                Toast.makeText(this@DashboardActivity,"Failed to load restaurants",Toast.LENGTH_SHORT).show()
            }
        }
    }
}