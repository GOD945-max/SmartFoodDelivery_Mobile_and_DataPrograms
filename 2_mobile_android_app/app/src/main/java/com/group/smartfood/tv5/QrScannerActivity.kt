package com.group.smartfood.tv5

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class QrScannerActivity : AppCompatActivity() {

    private var orderId: String = "0"

    private val barcodeLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents == null) {
            Toast.makeText(this, "Đã hủy quét QR", Toast.LENGTH_SHORT).show()
            finish()
        } else {
            verifyQrToken(result.contents)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        orderId = intent.getStringExtra("order_id") ?: intent.getIntExtra("order_id", 0).toString()

        barcodeLauncher.launch(ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Đưa mã QR trên máy Khách vào khung quét")
            setBeepEnabled(true)
            setOrientationLocked(true)
        })
    }

    private fun verifyQrToken(scannedToken: String) {
        val token = if (scannedToken.trim().startsWith("{")) {
            JSONObject(scannedToken).optString("qr_verify_token", scannedToken)
        } else {
            scannedToken.trim()
        }

        val prefs = getSharedPreferences("smartfood_prefs", MODE_PRIVATE)
        val baseUrl = prefs.getString("base_url", "http://10.0.2.2:3000") ?: "http://10.0.2.2:3000"
        val jwt = prefs.getString("jwt_token", "") ?: ""

        val body = JSONObject().apply { put("qr_verify_token", token) }
        RetrofitClient.create(baseUrl, jwt).verifyQr(orderId, body.requestBody()).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (response.isSuccessful) {
                    Toast.makeText(this@QrScannerActivity, "Xác nhận giao hàng thành công!", Toast.LENGTH_LONG).show()
                    setResult(RESULT_OK)
                    finish()
                } else {
                    Toast.makeText(this@QrScannerActivity, "Mã QR không hợp lệ (${response.code()})", Toast.LENGTH_LONG).show()
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                Toast.makeText(this@QrScannerActivity, "Lỗi mạng: ${t.message}", Toast.LENGTH_SHORT).show()
            }
        })
    }
}