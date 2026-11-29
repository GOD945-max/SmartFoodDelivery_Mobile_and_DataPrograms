package com.group.smartfood.ui.customer
import com.group.smartfood.R
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
class RestaurantMenuActivity:AppCompatActivity(){
    data class MenuItem(val name:String,val desc:String,val priceVnd:Int)
    private val menuItems=listOf(
        MenuItem("Cà Phê Sữa Đá","Traditional roasted Vietnamese iced coffee with condensed milk",39000),
        MenuItem("Bánh Mì Thịt Nướng","Crispy baguette with grilled pork, herbs, and house sauce",45000),
        MenuItem("Trà Đào Cam Sả","Chilled peach tea brewed with fresh lemongrass and orange",49000),
        MenuItem("Gỏi Cuốn Tôm Thịt","Fresh rice paper rolls with shrimp, pork, vermicelli, and peanut dip",42000),
        MenuItem("Chả Giò Giòn","Crispy fried spring rolls served with sweet and sour fish sauce",38000),
        MenuItem("Bún Chả Hà Nội","Grilled pork patties and belly with vermicelli and herbs",65000),
        MenuItem("Cơm Tấm Sườn Bì Chả","Broken rice with grilled pork chop, shredded skin, and steamed egg",75000),
        MenuItem("Phở Bò Đặc Biệt","Slow-simmered beef broth with rare steak, brisket, and rice noodles",85000)
    )
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_restaurant_menu)
        val btnBack=findViewById<ImageView>(R.id.btnBack)
        val txtMenuTitle=findViewById<TextView>(R.id.txtMenuTitle)
        val btnAdd1=findViewById<TextView>(R.id.btnAdd1)
        val btnAdd2=findViewById<TextView>(R.id.btnAdd2)
        btnBack.setOnClickListener{finish()}
        val restaurantName=intent.getStringExtra("RESTAURANT_NAME")?:"Restaurant Menu"
        val isGroupOrder=intent.getBooleanExtra("IS_GROUP_ORDER",false)
        txtMenuTitle.text=restaurantName
        val firstItem=menuItems[0]
        val secondItem=menuItems[1]
        btnAdd1.setOnClickListener{
            val intent=Intent(this,ItemCustomizationActivity::class.java).apply{
                putExtra("ITEM_NAME",firstItem.name)
                putExtra("ITEM_DESC",firstItem.desc)
                putExtra("ITEM_PRICE",formatVnd(firstItem.priceVnd))
                putExtra("RESTAURANT_NAME",restaurantName)
                putExtra("IS_GROUP_ORDER",isGroupOrder)
            }
            startActivity(intent)
        }
        btnAdd2.setOnClickListener{
            val intent=Intent(this,ItemCustomizationActivity::class.java).apply{
                putExtra("ITEM_NAME",secondItem.name)
                putExtra("ITEM_DESC",secondItem.desc)
                putExtra("ITEM_PRICE",formatVnd(secondItem.priceVnd))
                putExtra("RESTAURANT_NAME",restaurantName)
                putExtra("IS_GROUP_ORDER",isGroupOrder)
            }
            startActivity(intent)
        }
    }
    private fun formatVnd(amount:Int):String="${"%,d".format(amount).replace(',','.')} VNĐ"
}