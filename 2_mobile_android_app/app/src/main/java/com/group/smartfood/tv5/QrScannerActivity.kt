package com.group.smartfood.tv5

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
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
            Toast.makeText(this, "Chưa có quyền Camera — bạn có thể nhập mã QR thủ công", Toast.LENGTH_LONG).show()
            showManualQrInputDialog()
        }
    }

    private val barcodeLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents == null) {
            Toast.makeText(this, "Đã hủy quét camera", Toast.LENGTH_SHORT).show()
            showQrMethodChooser()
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

        showQrMethodChooser()
    }

    private fun showQrMethodChooser() {
        if (isFinishing || isDestroyed) return
        val options = arrayOf(
            "Quét mã QR bằng Camera",
            "Nhập mã QR thủ công (FF_QR_...)"
        )
        AlertDialog.Builder(this)
            .setTitle("Xác thực giao hàng • Đơn #$orderId")
            .setItems(options) { _, which ->
                if (which == 0) {
                    launchCameraScanWithPermission()
                } else {
                    showManualQrInputDialog()
                }
            }
            .setNegativeButton("Đóng") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
    }

    private fun launchCameraScanWithPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startScan()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun showManualQrInputDialog(prefill: String = "") {
        if (isFinishing || isDestroyed) return
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val hintLabel = TextView(this).apply {
            text = "Nhập mã xác thực QR trên màn hình Khách hàng để hoàn tất Đơn #$orderId:"
            setPadding(0, 0, 0, 16)
        }
        val edtQr = EditText(this).apply {
            hint = "VD: FF_QR_A9581935D883"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setSingleLine(true)
            setText(prefill)
        }
        container.addView(hintLabel)
        container.addView(edtQr)

        AlertDialog.Builder(this)
            .setTitle("Nhập mã QR • Đơn #$orderId")
            .setView(container)
            .setPositiveButton("Xác thực") { _, _ ->
                val code = edtQr.text.toString().trim()
                if (code.isEmpty()) {
                    Toast.makeText(this, "Vui lòng nhập mã QR hợp lệ", Toast.LENGTH_SHORT).show()
                    showManualQrInputDialog()
                } else {
                    verifyQrToken(code)
                }
            }
            .setNeutralButton("Quét Camera") { _, _ -> launchCameraScanWithPermission() }
            .setNegativeButton("Hủy") { _, _ -> finish() }
            .setOnCancelListener { finish() }
            .show()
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
                    showErrorDialog("Mã QR không hợp lệ (${response.code()})", err.ifBlank { "Vui lòng kiểm tra lại mã QR của đơn #$orderId." }, token)
                }
            }

            override fun onFailure(call: Call<ResponseBody>, t: Throwable) {
                if (isFinishing || isDestroyed) return
                showErrorDialog("Lỗi mạng", t.message ?: "Không kết nối được máy chủ", token)
            }
        })
    }

    private fun showErrorDialog(title: String, msg: String, lastToken: String = "") {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg)
            .setPositiveButton("Quét Camera") { _, _ -> launchCameraScanWithPermission() }
            .setNeutralButton("Nhập mã tay") { _, _ -> showManualQrInputDialog(lastToken) }
            .setNegativeButton("Đóng") { _, _ -> finish() }
            .setCancelable(false)
            .show()
    }
}
