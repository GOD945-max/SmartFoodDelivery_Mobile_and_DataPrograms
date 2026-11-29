package com.group.smartfood.ui.customer
import com.group.smartfood.R
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
class FlagshipMenuActivity:AppCompatActivity(){
    data class MenuItem(val name:String,val desc:String,val priceVnd:Int)
    private val popularItems=listOf(
        MenuItem("Cà Phê Sữa Đá","Traditional roasted Vietnamese iced coffee with condensed milk",39000),
        MenuItem("Bánh Mì Thịt Nướng","Crispy baguette with grilled pork, herbs, and house sauce",45000),
        MenuItem("Trà Đào Cam Sả","Chilled peach tea brewed with fresh lemongrass and orange",49000),
        MenuItem("Gỏi Cuốn Tôm Thịt","Fresh rice paper rolls with shrimp, pork, vermicelli, and peanut dip",42000),
        MenuItem("Chả Giò Giòn","Crispy fried spring rolls served with sweet and sour fish sauce",38000),
        MenuItem("Bún Chả Hà Nội","Grilled pork patties and belly with vermicelli and herbs",65000)
    )
    private val signatureItems=listOf(
        MenuItem("Cơm Tấm Sườn Bì Chả","Broken rice with grilled pork chop, shredded skin, and steamed egg",75000),
        MenuItem("Phở Bò Đặc Biệt","Slow-simmered beef broth with rare steak, brisket, and rice noodles",85000),
        MenuItem("Mì Quảng Tôm Thịt","Turmeric rice noodles with shrimp, pork, quail egg, and sesame cracker",78000)
    )
    private val comboItems=listOf(
        MenuItem("Combo Sáng Nhanh","1 Bánh Mì Thịt Nướng + 1 Cà Phê Sữa Đá",74000),
        MenuItem("Combo Nhóm 3 Người","3 Main Dishes + 3 Drinks for group dining",210000),
        MenuItem("Combo Chiều Thư Giãn","2 Trà Đào Cam Sả + 2 Chả Giò Giòn",155000)
    )
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_flagship_menu)
        val brandName=intent.getStringExtra("RESTAURANT_NAME")
            ?:intent.getStringExtra("BRAND_NAME")
            ?:"Flagship Kitchen"
        val brandInfo=intent.getStringExtra("BRAND_INFO")
            ?:"Open Daily • 07:00 - 22:00 • Ho Chi Minh City"
        val isGroupOrder=intent.getBooleanExtra("IS_GROUP_ORDER",false)
        findViewById<TextView>(R.id.tvMenuBrandName).text=brandName
        findViewById<TextView>(R.id.tvMenuBrandHours).text=brandInfo
        findViewById<TextView>(R.id.btnBackMenu).setOnClickListener{finish()}
        renderMenuItems(popularItems,brandName,isGroupOrder)
        val tabPopular=findViewById<Button>(R.id.tabPopular)
        val tabSignature=findViewById<Button>(R.id.tabSignature)
        val tabCombos=findViewById<Button>(R.id.tabCombos)

        tabPopular.setOnClickListener{
            highlightTab(tabPopular,tabSignature,tabCombos)
            renderMenuItems(popularItems,brandName,isGroupOrder)
        }
        tabSignature.setOnClickListener{
            highlightTab(tabSignature,tabPopular,tabCombos)
            renderMenuItems(signatureItems,brandName,isGroupOrder)
        }
        tabCombos.setOnClickListener{
            highlightTab(tabCombos,tabPopular,tabSignature)
            renderMenuItems(comboItems,brandName,isGroupOrder)
        }
    }
    private fun highlightTab(active:Button,other1:Button,other2:Button){
        active.backgroundTintList=ColorStateList.valueOf(Color.parseColor("#FF6A13"))
        active.setTextColor(Color.WHITE)
        listOf(other1,other2).forEach{
            it.backgroundTintList=ColorStateList.valueOf(Color.parseColor("#EEEEEE"))
            it.setTextColor(Color.parseColor("#444444"))
        }
    }
    private fun renderMenuItems(items:List<MenuItem>,brandName:String,isGroupOrder:Boolean){
        val container=findViewById<LinearLayout>(R.id.llMenuItemsContainer)
        container.removeAllViews()
        for(item in items){
            val row=LinearLayout(this).apply{
                orientation=LinearLayout.HORIZONTAL
                gravity=Gravity.CENTER_VERTICAL
                setBackgroundColor(Color.WHITE)
                setPadding(36,32,36,32)
                val params=LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                params.bottomMargin=24
                layoutParams=params
            }
            val infoCol=LinearLayout(this).apply{
                orientation=LinearLayout.VERTICAL
                layoutParams=LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1f)
            }
            val tvName=TextView(this).apply{
                text=item.name
                textSize=15f
                setTypeface(null,Typeface.BOLD)
                setTextColor(Color.parseColor("#222222"))
            }
            val tvDesc=TextView(this).apply{
                text=item.desc
                textSize=12f
                setTextColor(Color.parseColor("#777777"))
                setPadding(0,6,16,8)
            }
            val formattedPrice=formatVnd(item.priceVnd)
            val tvPrice=TextView(this).apply{
                text=formattedPrice
                textSize=14f
                setTypeface(null,Typeface.BOLD)
                setTextColor(Color.parseColor("#FF6A13"))
            }
            infoCol.addView(tvName)
            infoCol.addView(tvDesc)
            infoCol.addView(tvPrice)
            val currentItem=item
            val btnAdd=Button(this).apply{
                text="+"
                textSize=18f
                setTextColor(Color.WHITE)
                backgroundTintList=ColorStateList.valueOf(Color.parseColor("#FF6A13"))
                layoutParams=LinearLayout.LayoutParams(110,110)
                setOnClickListener{
                    val intent=Intent(this@FlagshipMenuActivity,ItemCustomizationActivity::class.java)
                    intent.putExtra("RESTAURANT_NAME",brandName)
                    intent.putExtra("IS_GROUP_ORDER",isGroupOrder)
                    intent.putExtra("ITEM_NAME",currentItem.name)
                    intent.putExtra("ITEM_PRICE",formattedPrice)
                    startActivity(intent)
                }
            }
            row.addView(infoCol)
            row.addView(btnAdd)
            container.addView(row)
        }
    }
    private fun formatVnd(amount:Int):String="${"%,d".format(amount).replace(',','.')} VNĐ"
}