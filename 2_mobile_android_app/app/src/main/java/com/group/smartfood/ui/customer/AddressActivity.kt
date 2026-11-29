package com.group.smartfood.ui.customer
import com.group.smartfood.R
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
class AddressActivity:AppCompatActivity(){
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_address)
        val btnBack=findViewById<ImageView>(R.id.btnBack)
        val btnConfirmAddress=findViewById<Button>(R.id.btnConfirmAddress)
        btnBack.setOnClickListener{
            setResult(RESULT_CANCELED)
            finish()
        }
        btnConfirmAddress.setOnClickListener{
            val selectedAddress="123 Nguyễn Huệ, Quận 1, TP. Hồ Chí Minh"
            val resultIntent=Intent().putExtra(EXTRA_SELECTED_ADDRESS,selectedAddress)
            setResult(RESULT_OK,resultIntent)
            Toast.makeText(this,"Address selected and shipping fee updated",Toast.LENGTH_SHORT).show()
            finish()
        }
    }
    companion object{
        const val EXTRA_SELECTED_ADDRESS="SELECTED_ADDRESS"
    }
}