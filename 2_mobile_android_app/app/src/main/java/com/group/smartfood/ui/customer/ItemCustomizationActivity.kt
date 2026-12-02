package com.group.smartfood.ui.customer

import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.group.smartfood.R
import com.group.smartfood.data.api.SeedFallbackData
import com.group.smartfood.data.local_room.AddCartResult
import com.group.smartfood.data.local_room.CartItemEntity
import com.group.smartfood.data.local_room.CartRepository
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.UiFormatters
import kotlinx.coroutines.launch

class ItemCustomizationActivity : AppCompatActivity() {

    private var selectedSize = "S"
    private var sizeExtraVnd = 0L
    private var selectedTemp = "Đá bình thường"
    private var selectedSugar = "Ngọt vừa (70%)"
    private var quantity = 1

    private var itemId = 1
    private var restaurantId = 1
    private var restaurantName = ""
    private var itemName = ""
    private var basePriceVnd = 0L
    private var imageUrl: String? = null
    private var isGroupOrder = false

    private var toppingSpecs: List<Pair<String, Long>> = listOf(
        "Thêm hạt sen / Trân châu trắng" to 10000L,
        "Thêm củ năng / Pudding trứng" to 10000L,
        "Thêm kem phô mai macchiato" to 12000L
    )

    private lateinit var cbTopping1: CheckBox
    private lateinit var cbTopping2: CheckBox
    private lateinit var cbTopping3: CheckBox
    private lateinit var etKitchenNote: EditText
    private lateinit var tvQtyValue: TextView
    private lateinit var btnDone: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_item_customization)

        itemId = intent.getIntExtra("ITEM_ID", -1)
        restaurantId = intent.getIntExtra("RESTAURANT_ID", -1)
        itemName = intent.getStringExtra("ITEM_NAME").orEmpty()
        restaurantName = intent.getStringExtra("RESTAURANT_NAME").orEmpty()
        imageUrl = intent.getStringExtra("ITEM_IMAGE_URL")
        isGroupOrder = intent.getBooleanExtra("IS_GROUP_ORDER", false)

        val fallbackItem = SeedFallbackData.allItems().firstOrNull {
            (itemId > 0 && it.id == itemId) || (itemName.isNotBlank() && it.name.equals(itemName, ignoreCase = true))
        }
        if (itemId <= 0) itemId = fallbackItem?.id ?: 1
        if (itemName.isBlank()) itemName = fallbackItem?.name ?: "Trà Sen Vàng (Đặc Biệt)"
        if (restaurantId <= 0) {
            restaurantId = SeedFallbackData.restaurants.firstOrNull { r ->
                restaurantName.isNotBlank() && (
                    r.name.contains(restaurantName, ignoreCase = true) ||
                        r.brandName.contains(restaurantName, ignoreCase = true)
                    )
            }?.id ?: 1
        }
        if (restaurantName.isBlank()) {
            restaurantName = SeedFallbackData.getRestaurantById(restaurantId)?.name
                ?: "Highlands Coffee - Phố Đi Bộ Nguyễn Huệ"
        }
        if (imageUrl.isNullOrBlank()) {
            imageUrl = fallbackItem?.imageUrl
        }

        val priceExtraLong = intent.getLongExtra("ITEM_PRICE_LONG", -1L)
        basePriceVnd = when {
            priceExtraLong > 0L -> priceExtraLong
            else -> UiFormatters.parseVndToLong(intent.getStringExtra("ITEM_PRICE"))
                .takeIf { it > 0L }
                ?: fallbackItem?.price
                ?: 49000L
        }

        val optionsJson = intent.getStringExtra("OPTIONS_CONFIG_JSON") ?: fallbackItem?.optionsConfigJson
        val parsedGroups = MenuOptionParser.parse(optionsJson)
        val parsedToppings = parsedGroups.firstOrNull { it.isMultiSelect }?.choices
        if (!parsedToppings.isNullOrEmpty()) {
            toppingSpecs = parsedToppings.take(3).map { it.label to it.extraVnd }
        }

        findViewById<TextView>(R.id.tvCustomItemName).text = itemName
        findViewById<TextView>(R.id.tvCustomItemPrice).text = UiFormatters.formatVnd(basePriceVnd)
        findViewById<TextView>(R.id.btnCloseCustomization).setOnClickListener { finish() }

        val btnS = findViewById<TextView>(R.id.btnSizeS)
        val btnM = findViewById<TextView>(R.id.btnSizeM)
        val btnL = findViewById<TextView>(R.id.btnSizeL)
        val btnXL = findViewById<TextView>(R.id.btnSizeXL)
        val sizeButtons = listOf(btnS, btnM, btnL, btnXL)

        btnS.setOnClickListener {
            selectChip(btnS, sizeButtons)
            selectedSize = "S"
            sizeExtraVnd = 0L
            updateTotalButton()
        }
        btnM.setOnClickListener {
            selectChip(btnM, sizeButtons)
            selectedSize = "M"
            sizeExtraVnd = 6000L
            updateTotalButton()
        }
        btnL.setOnClickListener {
            selectChip(btnL, sizeButtons)
            selectedSize = "L"
            sizeExtraVnd = 10000L
            updateTotalButton()
        }
        btnXL.setOnClickListener {
            selectChip(btnXL, sizeButtons)
            selectedSize = "XL"
            sizeExtraVnd = 15000L
            updateTotalButton()
        }

        val btnIced = findViewById<TextView>(R.id.btnTempIced)
        val btnHot = findViewById<TextView>(R.id.btnTempHot)
        val tempButtons = listOf(btnIced, btnHot)
        btnIced.setOnClickListener {
            selectChip(btnIced, tempButtons)
            selectedTemp = "Đá bình thường"
        }
        btnHot.setOnClickListener {
            selectChip(btnHot, tempButtons)
            selectedTemp = "Ít đá / Nóng"
        }

        val btnSugar = findViewById<TextView>(R.id.btnSugarYes)
        val btnNoSugar = findViewById<TextView>(R.id.btnSugarNo)
        val sugarButtons = listOf(btnSugar, btnNoSugar)
        btnSugar.setOnClickListener {
            selectChip(btnSugar, sugarButtons)
            selectedSugar = "Ngọt vừa (70%)"
        }
        btnNoSugar.setOnClickListener {
            selectChip(btnNoSugar, sugarButtons)
            selectedSugar = "Ít đường (30%)"
        }

        cbTopping1 = findViewById(R.id.cbTopping1)
        cbTopping2 = findViewById(R.id.cbTopping2)
        cbTopping3 = findViewById(R.id.cbTopping3)
        etKitchenNote = findViewById(R.id.etKitchenNote)
        tvQtyValue = findViewById(R.id.tvActivityQtyValue)
        btnDone = findViewById(R.id.btnDoneCustomization)

        val checkBoxes = listOf(cbTopping1, cbTopping2, cbTopping3)
        checkBoxes.forEachIndexed { idx, cb ->
            val spec = toppingSpecs.getOrNull(idx)
            if (spec == null) {
                cb.visibility = View.GONE
            } else {
                cb.visibility = View.VISIBLE
                cb.text = if (spec.second > 0L) {
                    "${spec.first} (+${UiFormatters.formatVnd(spec.second)})"
                } else {
                    spec.first
                }
                cb.setOnCheckedChangeListener { _, _ -> updateTotalButton() }
            }
        }

        findViewById<TextView>(R.id.btnActivityQtyMinus).setOnClickListener {
            if (quantity > 1) {
                quantity--
                updateTotalButton()
            }
        }
        findViewById<TextView>(R.id.btnActivityQtyPlus).setOnClickListener {
            if (quantity < 99) {
                quantity++
                updateTotalButton()
            }
        }

        updateTotalButton()

        btnDone.setOnClickListener {
            saveSelection()
        }
    }

    private fun computeExtraPrice(): Long {
        var extra = sizeExtraVnd
        val boxes = listOf(cbTopping1, cbTopping2, cbTopping3)
        boxes.forEachIndexed { idx, cb ->
            if (cb.visibility == View.VISIBLE && cb.isChecked) {
                extra += toppingSpecs.getOrNull(idx)?.second ?: 0L
            }
        }
        return extra
    }

    private fun buildSelectedToppings(): List<String> {
        val result = mutableListOf<String>()
        val boxes = listOf(cbTopping1, cbTopping2, cbTopping3)
        boxes.forEachIndexed { idx, cb ->
            if (cb.visibility == View.VISIBLE && cb.isChecked) {
                toppingSpecs.getOrNull(idx)?.first?.let { result.add(it) }
            }
        }
        return result
    }

    private fun buildSelectedOptionsJson(): String {
        val obj = JsonObject().apply {
            addProperty("size", selectedSize)
            addProperty("ice", selectedTemp)
            addProperty("sugar", selectedSugar)
            val toppings = buildSelectedToppings()
            if (toppings.isNotEmpty()) {
                val arr = JsonArray()
                toppings.forEach { arr.add(it) }
                add("toppings", arr)
            }
        }
        return obj.toString()
    }

    private fun buildOptionsSummary(): String {
        val parts = mutableListOf("Size $selectedSize", selectedTemp, selectedSugar)
        buildSelectedToppings().forEach { parts.add("+$it") }
        return parts.joinToString(" • ")
    }

    private fun updateTotalButton() {
        tvQtyValue.text = quantity.toString()
        val total = (basePriceVnd + computeExtraPrice()) * quantity
        val label = if (isGroupOrder) "Thêm vào phòng nhóm" else "Thêm vào giỏ"
        btnDone.text = "$label • ${UiFormatters.formatVnd(total)}"
    }

    private fun saveSelection() {
        val extraPrice = computeExtraPrice()
        val optionsJson = buildSelectedOptionsJson()
        val summary = buildOptionsSummary()
        val note = etKitchenNote.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        if (isGroupOrder) {
            val session = SessionManager(this)
            val memberName = session.getFullName()
                .ifBlank { session.getUsername() }
                .ifBlank { "Bạn (Chủ phòng)" }

            btnDone.isEnabled = false
            GroupOrderManager.addItemToGroup(
                itemId = itemId,
                itemName = itemName,
                unitPrice = basePriceVnd,
                extraPrice = extraPrice,
                quantity = quantity,
                selectedOptionsJson = optionsJson,
                optionsSummary = summary,
                kitchenNote = note,
                memberName = memberName,
                currentUserId = session.getUserId().coerceAtLeast(0)
            ) { _, _ ->
                Toast.makeText(this, "Đã thêm ${quantity}x $itemName vào phòng nhóm", Toast.LENGTH_SHORT).show()
                finish()
            }
            return
        }

        val cartRepository = CartRepository(this)
        val entity = CartItemEntity(
            itemId = itemId,
            restaurantId = restaurantId,
            restaurantName = restaurantName,
            itemName = itemName,
            unitPrice = basePriceVnd,
            extraPrice = extraPrice,
            quantity = quantity,
            selectedOptionsJson = optionsJson,
            kitchenNote = note,
            imageUrl = imageUrl
        )

        btnDone.isEnabled = false
        lifecycleScope.launch {
            when (val res = cartRepository.addItem(entity, replaceRestaurantIfDifferent = false)) {
                is AddCartResult.Added -> {
                    Toast.makeText(
                        this@ItemCustomizationActivity,
                        "Đã thêm ${quantity}x $itemName vào giỏ hàng",
                        Toast.LENGTH_SHORT
                    ).show()
                    finish()
                }
                is AddCartResult.RequiresRestaurantSwitch -> {
                    btnDone.isEnabled = true
                    AlertDialog.Builder(this@ItemCustomizationActivity)
                        .setTitle("Làm mới giỏ hàng?")
                        .setMessage(
                            "Giỏ hàng đang có món từ \"${res.existingRestaurantName}\". " +
                                "Thêm món từ \"$restaurantName\" sẽ xóa giỏ hàng hiện tại. Bạn có muốn tiếp tục?"
                        )
                        .setPositiveButton("Làm mới & Thêm") { _, _ ->
                            lifecycleScope.launch {
                                cartRepository.addItem(entity, replaceRestaurantIfDifferent = true)
                                Toast.makeText(
                                    this@ItemCustomizationActivity,
                                    "Đã làm mới giỏ và thêm ${quantity}x $itemName",
                                    Toast.LENGTH_SHORT
                                ).show()
                                finish()
                            }
                        }
                        .setNegativeButton("Giữ giỏ cũ", null)
                        .show()
                }
            }
        }
    }

    private fun selectChip(selected: TextView, allChips: List<TextView>) {
        allChips.forEach { chip ->
            chip.setBackgroundResource(R.drawable.bg_tv4_chip_inactive)
            chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        }
        selected.setBackgroundResource(R.drawable.bg_tv4_chip_active)
        selected.setTextColor(Color.WHITE)
    }
}
