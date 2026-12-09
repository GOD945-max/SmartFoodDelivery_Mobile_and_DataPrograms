package com.group.smartfood.tv5

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.group.smartfood.data.api.RetrofitClient
import com.group.smartfood.data.api.requestBody
import com.group.smartfood.utils.AppConfig
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import okhttp3.ResponseBody
import org.json.JSONObject
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class QrScannerActivity : AppCompatActivity() {

    private var orderId: String = "0"

    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startScan()
        } else {
            Toast.makeText(this, "Cần quyền Camera để quét mã QR", Toast.LENGTH_LONG).show()
            finish()
        }
    }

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
        orderId = intent.getStringExtra("order_id")
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it != "null" }
            ?: intent.getIntExtra("order_id", 0).toString()

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startScan()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun startScan() {
        barcodeLauncher.launch(ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt("Đưa mã QR trên máy Khách vào khung quét")
            setBeepEnabled(true)
            setOrientationLocked(true)
        })
    }

    private fun verifyQrToken(scannedToken: String) {
        val raw = scannedToken.trim()
        val token = if (raw.startsWith("{")) {
            try {
                val obj = JSONObject(raw)
                obj.optString("qr_verify_token").ifBlank { obj.optString("qr_token", raw) }
            } catch (_: Exception) {
                raw
            }
        } else {
            raw
        }

        val prefs = getSharedPreferences(AppConfig.PREFS_NAME, MODE_PRIVATE)
        val baseUrl = prefs.getString("base_url", AppConfig.BASE_URL) ?: AppConfig.BASE_URL
        val jwt = prefs.getString(AppConfig.KEY_JWT_TOKEN, "") ?: ""

        val body = JSONObject().apply {
            put("qr_verify_token", token)
            put("qr_token", token)
        }
        RetrofitClient.create(baseUrl, jwt).verifyQr(orderId, body.requestBody()).enqueue(object : Callback<ResponseBody> {
            override fun onResponse(call: Call<ResponseBody>, response: Response<ResponseBody>) {
                if (isFinishing || isDestroyed) return
                if (response.isSuccessful) {
                    AlertDialog.Builder(this@QrScannerActivity)
                        .setCancelable(false)
                        .setTitle("Xác thực QR thành công")
                        .setMessage("Đơn hàng #$orderId đã chuyển sang trạng thái COMPLETED.\nDoanh thu của quán đã được cập nhật.")
                        .setPositiveButton("Hoàn tất") { _, _ ->
                            setResult(RESULT_OK)
                            finish()
                        }
                        .show()
                } else {
                    val err = response.errorBody()?.string().orEmpty()
                    showErrorDialog("Mã QR không hợp lệ (${response.code()})", err.ifBlank { "Vui lòng kiểm tra lại mã QR của đơn #$orderId." })
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isFinishing || isDestroyed) return
                showErrorDialog("Lỗi mạng", t.message ?: "Không kết nối được máy chủ")
            }
        })
    }

    private fun showErrorDialog(title: String, msg: String) {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Quét lại") { _, _ -> startScan() }
            .setNegativeButton("Đóng") { _, _ -> finish() }
            .setCancelable(false)
            .show()
    }
}
