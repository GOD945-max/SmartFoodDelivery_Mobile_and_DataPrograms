package com.group.smartfood.ui.customer

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.group.smartfood.R
import com.group.smartfood.data.api.MenuItemDto
import com.group.smartfood.data.local_room.AddCartResult
import com.group.smartfood.data.local_room.CartItemEntity
import com.group.smartfood.data.local_room.CartRepository
import com.group.smartfood.utils.SessionManager
import com.group.smartfood.utils.UiFormatters
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

data class OptionChoice(
    val label: String,
    val extraVnd: Long = 0L
)

data class OptionGroup(
    val key: String,
    val title: String,
    val isMultiSelect: Boolean,
    val choices: List<OptionChoice>
)

object MenuOptionParser {
    private val extraKRegex = Regex("""\(\+(\d+)k\)""", RegexOption.IGNORE_CASE)

    fun parse(optionsConfigJson: String?): List<OptionGroup> {
        if (optionsConfigJson.isNullOrBlank()) return emptyList()
        val obj = runCatching { JsonParser.parseString(optionsConfigJson).asJsonObject }.getOrNull()
            ?: return emptyList()

        val groups = mutableListOf<OptionGroup>()
        for ((key, el) in obj.entrySet()) {
            if (!el.isJsonArray) continue
            val arr = el.asJsonArray
            val choices = mutableListOf<OptionChoice>()
            for (itemEl in arr) {
                when {
                    itemEl.isJsonObject -> {
                        val o = itemEl.asJsonObject
                        val name = o.get("name")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
                            ?: o.get("label")?.takeIf { it.isJsonPrimitive }?.asString?.trim()
                            ?: continue
                        val extra = o.get("extra")?.takeIf { it.isJsonPrimitive }
                            ?.let { runCatching { it.asDouble.roundToLong() }.getOrNull() }
                            ?: o.get("price")?.takeIf { it.isJsonPrimitive }
                                ?.let { runCatching { it.asDouble.roundToLong() }.getOrNull() }
                            ?: 0L
                        choices.add(OptionChoice(name, extra.coerceAtLeast(0L)))
                    }
                    itemEl.isJsonPrimitive -> {
                        val raw = itemEl.asString.trim()
                        if (raw.isNotEmpty()) {
                            val match = extraKRegex.find(raw)
                            val inferredExtra = match?.groupValues?.getOrNull(1)?.toLongOrNull()?.times(1000L) ?: 0L
                            choices.add(OptionChoice(raw, inferredExtra))
                        }
                    }
                }
            }
            if (choices.isNotEmpty()) {
                val lower = key.lowercase()
                val isMulti = lower.contains("topping") || lower.startsWith("extra")
                groups.add(
                    OptionGroup(
                        key = key,
                        title = friendlyTitle(lower),
                        isMultiSelect = isMulti,
                        choices = choices
                    )
                )
            }
        }
        return groups
    }

    private fun friendlyTitle(key: String): String = when (key) {
        "sizes", "size" -> "Kích cỡ"
        "sugar" -> "Mức đường"
        "ice" -> "Mức đá"
        "toppings", "topping" -> "Topping thêm"
        "extra_cheese" -> "Phô mai thêm"
        "crust" -> "Đế bánh"
        "spicy_level" -> "Độ cay"
        "dressing" -> "Nước sốt"
        "rice" -> "Phần cơm"
        "egg" -> "Trứng ốp la"
        "fish_sauce" -> "Nước mắm"
        else -> key.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

class ItemCustomizationBottomSheet : BottomSheetDialogFragment() {

    var onItemAdded: (() -> Unit)? = null

    private var itemId: Int = 1
    private var restaurantId: Int = 1
    private var restaurantName: String = ""
    private var itemName: String = ""
    private var itemDesc: String = ""
    private var basePrice: Long = 0L
    private var stockQuantity: Int = 99
    private var imageUrl: String? = null
    private var optionsConfigJson: String? = null
    private var isGroupOrder: Boolean = false
    private var roomCode: String = ""

    private var quantity: Int = 1
    private val selectedSingle = LinkedHashMap<String, OptionChoice>()
    private val selectedMulti = LinkedHashMap<String, MutableSet<OptionChoice>>()

    private lateinit var tvQtyValue: TextView
    private lateinit var btnConfirmAdd: MaterialButton
    private lateinit var etKitchenNote: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let { args ->
            itemId = args.getInt(ARG_ITEM_ID, 1)
            restaurantId = args.getInt(ARG_RESTAURANT_ID, 1)
            restaurantName = args.getString(ARG_RESTAURANT_NAME).orEmpty()
            itemName = args.getString(ARG_ITEM_NAME).orEmpty()
            itemDesc = args.getString(ARG_ITEM_DESC).orEmpty()
            basePrice = args.getLong(ARG_ITEM_PRICE, 0L)
            stockQuantity = args.getInt(ARG_STOCK_QTY, 99)
            imageUrl = args.getString(ARG_IMAGE_URL)
            optionsConfigJson = args.getString(ARG_OPTIONS_JSON)
            isGroupOrder = args.getBoolean(ARG_IS_GROUP_ORDER, false)
            roomCode = args.getString(ARG_ROOM_CODE).orEmpty()
        }
    }

    override fun onStart() {
        super.onStart()
        val sheetDialog = dialog as? BottomSheetDialog ?: return
        sheetDialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        sheetDialog.behavior.skipCollapsed = true
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.bottom_sheet_item_customization, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val ivImage = view.findViewById<ImageView>(R.id.ivSheetDishImage)
        val tvName = view.findViewById<TextView>(R.id.tvSheetItemName)
        val tvPrice = view.findViewById<TextView>(R.id.tvSheetItemPrice)
        val tvStock = view.findViewById<TextView>(R.id.tvSheetStockNotice)
        val tvDesc = view.findViewById<TextView>(R.id.tvSheetItemDesc)
        val btnClose = view.findViewById<TextView>(R.id.btnCloseSheet)
        val llOptions = view.findViewById<LinearLayout>(R.id.llDynamicOptionsContainer)
        val btnMinus = view.findViewById<TextView>(R.id.btnQtyMinus)
        val btnPlus = view.findViewById<TextView>(R.id.btnQtyPlus)
        tvQtyValue = view.findViewById(R.id.tvQtyValue)
        btnConfirmAdd = view.findViewById(R.id.btnConfirmAdd)
        etKitchenNote = view.findViewById(R.id.etKitchenNote)

        tvName.text = itemName
        tvPrice.text = UiFormatters.formatVnd(basePrice)
        if (itemDesc.isNotBlank()) {
            tvDesc.visibility = View.VISIBLE
            tvDesc.text = itemDesc
        }
        if (stockQuantity in 1..3) {
            tvStock.visibility = View.VISIBLE
            tvStock.text = if (stockQuantity == 1) "Chỉ còn 1 phần!" else "Chỉ còn $stockQuantity phần!"
        }

        val cleanImg = imageUrl?.trim()
        if (!cleanImg.isNullOrEmpty()) {
            Glide.with(ivImage)
                .load(cleanImg)
                .centerCrop()
                .placeholder(R.drawable.bg_tv4_badge_gray)
                .error(R.drawable.bg_tv4_badge_gray)
                .into(ivImage)
        } else {
            ivImage.setImageResource(R.drawable.bg_tv4_badge_gray)
        }

        btnClose.setOnClickListener { dismiss() }

        val optionGroups = MenuOptionParser.parse(optionsConfigJson)
        renderDynamicOptions(llOptions, optionGroups)

        val maxQty = if (stockQuantity > 0) stockQuantity.coerceAtMost(99) else 99
        btnMinus.setOnClickListener {
            if (quantity > 1) {
                quantity--
                updateTotalDisplay()
            }
        }
        btnPlus.setOnClickListener {
            if (quantity < maxQty) {
                quantity++
                updateTotalDisplay()
            } else {
                Toast.makeText(requireContext(), "Đã đạt số lượng tối đa hiện có ($maxQty)", Toast.LENGTH_SHORT).show()
            }
        }

        updateTotalDisplay()

        btnConfirmAdd.setOnClickListener {
            submitCustomization()
        }
    }

    private fun renderDynamicOptions(container: LinearLayout, groups: List<OptionGroup>) {
        container.removeAllViews()
        val ctx = requireContext()

        if (groups.isEmpty()) {
            val tvNone = TextView(ctx).apply {
                text = "Món chế biến theo công thức tiêu chuẩn của quán."
                textSize = 13f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                setPadding(0, 0, 0, dp(8))
            }
            container.addView(tvNone)
            return
        }

        for (group in groups) {
            val tvTitle = TextView(ctx).apply {
                text = if (group.isMultiSelect) "${group.title} (Chọn nhiều)" else "${group.title} (Chọn 1)"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(10)
                    bottomMargin = dp(8)
                }
            }
            container.addView(tvTitle)

            if (group.isMultiSelect) {
                val chosenSet = selectedMulti.getOrPut(group.key) { LinkedHashSet() }
                for (choice in group.choices) {
                    val cb = CheckBox(ctx).apply {
                        val suffix = if (choice.extraVnd > 0L) " (+${UiFormatters.formatVnd(choice.extraVnd)})" else ""
                        text = "${choice.label}$suffix"
                        textSize = 14f
                        setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                        setOnCheckedChangeListener { _, isChecked ->
                            if (isChecked) chosenSet.add(choice) else chosenSet.remove(choice)
                            updateTotalDisplay()
                        }
                    }
                    container.addView(cb)
                }
            } else {
                val scroll = HorizontalScrollView(ctx).apply {
                    isHorizontalScrollBarEnabled = false
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(6) }
                }
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                val chips = mutableListOf<Pair<TextView, OptionChoice>>()
                group.choices.forEachIndexed { idx, choice ->
                    if (idx == 0) selectedSingle[group.key] = choice
                    val labelText = if (choice.extraVnd > 0L) {
                        "${choice.label} (+${UiFormatters.formatVnd(choice.extraVnd)})"
                    } else {
                        choice.label
                    }
                    val chip = TextView(ctx).apply {
                        text = labelText
                        textSize = 13f
                        setTypeface(null, Typeface.BOLD)
                        gravity = Gravity.CENTER
                        setPadding(dp(14), dp(9), dp(14), dp(9))
                        isClickable = true
                        isFocusable = true
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginEnd = dp(8) }
                    }
                    chips.add(chip to choice)
                    row.addView(chip)
                }

                fun refreshChips() {
                    val active = selectedSingle[group.key]
                    chips.forEach { (tv, ch) ->
                        if (ch == active) {
                            tv.setBackgroundResource(R.drawable.bg_tv4_chip_active)
                            tv.setTextColor(Color.WHITE)
                        } else {
                            tv.setBackgroundResource(R.drawable.bg_tv4_chip_inactive)
                            tv.setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                        }
                    }
                }
                chips.forEach { (tv, ch) ->
                    tv.setOnClickListener {
                        selectedSingle[group.key] = ch
                        refreshChips()
                        updateTotalDisplay()
                    }
                }
                refreshChips()
                scroll.addView(row)
                container.addView(scroll)
            }
        }
    }

    private fun computeExtraPrice(): Long {
        val singleExtra = selectedSingle.values.sumOf { it.extraVnd }
        val multiExtra = selectedMulti.values.sumOf { set -> set.sumOf { it.extraVnd } }
        return singleExtra + multiExtra
    }

    private fun buildSelectedOptionsJson(): String? {
        val obj = JsonObject()
        selectedSingle.forEach { (key, choice) ->
            obj.addProperty(key, choice.label)
        }
        selectedMulti.forEach { (key, set) ->
            if (set.isNotEmpty()) {
                val arr = JsonArray()
                set.forEach { arr.add(it.label) }
                obj.add(key, arr)
            }
        }
        return if (obj.size() > 0) obj.toString() else null
    }

    private fun buildOptionsSummary(): String {
        val parts = mutableListOf<String>()
        selectedSingle.values.forEach { parts.add(it.label) }
        selectedMulti.values.flatten().forEach { parts.add("+${it.label}") }
        return parts.joinToString(" • ")
    }

    private fun updateTotalDisplay() {
        tvQtyValue.text = quantity.toString()
        val total = (basePrice + computeExtraPrice()) * quantity
        val ctaPrefix = if (isGroupOrder) "Thêm vào phòng nhóm" else "Thêm vào giỏ"
        btnConfirmAdd.text = "$ctaPrefix • ${UiFormatters.formatVnd(total)}"
    }

    private fun submitCustomization() {
        val ctx = requireContext()
        val extraPrice = computeExtraPrice()
        val optionsJson = buildSelectedOptionsJson()
        val summary = buildOptionsSummary()
        val note = etKitchenNote.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }

        if (isGroupOrder) {
            val session = SessionManager(ctx)
            val memberName = session.getFullName()
                .ifBlank { session.getUsername() }
                .ifBlank { "Bạn (Chủ phòng)" }

            btnConfirmAdd.isEnabled = false
            GroupOrderManager.addItemToGroup(
                itemId = itemId,
                itemName = itemName,
                unitPrice = basePrice,
                extraPrice = extraPrice,
                quantity = quantity,
                selectedOptionsJson = optionsJson,
                optionsSummary = summary,
                kitchenNote = note,
                memberName = memberName,
                currentUserId = session.getUserId().coerceAtLeast(0)
            ) { _, _ ->
                if (!isAdded) return@addItemToGroup
                Toast.makeText(
                    ctx,
                    "Đã thêm ${quantity}x $itemName vào phòng nhóm",
                    Toast.LENGTH_SHORT
                ).show()
                onItemAdded?.invoke()
                dismiss()
            }
            return
        }

        val cartRepo = CartRepository(ctx)
        val entity = CartItemEntity(
            itemId = itemId,
            restaurantId = restaurantId,
            restaurantName = restaurantName.ifBlank { "SmartFood" },
            itemName = itemName,
            unitPrice = basePrice,
            extraPrice = extraPrice,
            quantity = quantity,
            selectedOptionsJson = optionsJson,
            kitchenNote = note,
            imageUrl = imageUrl
        )

        btnConfirmAdd.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            when (val res = cartRepo.addItem(entity, replaceRestaurantIfDifferent = false)) {
                is AddCartResult.Added -> {
                    Toast.makeText(
                        ctx,
                        "Đã thêm ${quantity}x $itemName vào giỏ hàng",
                        Toast.LENGTH_SHORT
                    ).show()
                    onItemAdded?.invoke()
                    dismiss()
                }
                is AddCartResult.RequiresRestaurantSwitch -> {
                    btnConfirmAdd.isEnabled = true
                    showRestaurantSwitchDialog(cartRepo, entity, res.existingRestaurantName)
                }
            }
        }
    }

    private fun showRestaurantSwitchDialog(
        cartRepo: CartRepository,
        entity: CartItemEntity,
        existingRestaurantName: String
    ) {
        val ctx = requireContext()
        AlertDialog.Builder(ctx)
            .setTitle("Làm mới giỏ hàng?")
            .setMessage(
                "Giỏ hàng hiện tại đang có món từ \"$existingRestaurantName\". " +
                    "Thêm món từ \"${entity.restaurantName}\" sẽ xóa các món cũ trong giỏ. Bạn có muốn tiếp tục?"
            )
            .setPositiveButton("Làm mới & Thêm") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    cartRepo.addItem(entity, replaceRestaurantIfDifferent = true)
                    Toast.makeText(
                        ctx,
                        "Đã làm mới giỏ và thêm ${entity.quantity}x ${entity.itemName}",
                        Toast.LENGTH_SHORT
                    ).show()
                    onItemAdded?.invoke()
                    dismiss()
                }
            }
            .setNegativeButton("Giữ giỏ cũ", null)
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val TAG = "ItemCustomizationBottomSheet"

        private const val ARG_ITEM_ID = "arg_item_id"
        private const val ARG_RESTAURANT_ID = "arg_restaurant_id"
        private const val ARG_RESTAURANT_NAME = "arg_restaurant_name"
        private const val ARG_ITEM_NAME = "arg_item_name"
        private const val ARG_ITEM_DESC = "arg_item_desc"
        private const val ARG_ITEM_PRICE = "arg_item_price"
        private const val ARG_STOCK_QTY = "arg_stock_qty"
        private const val ARG_IMAGE_URL = "arg_image_url"
        private const val ARG_OPTIONS_JSON = "arg_options_json"
        private const val ARG_IS_GROUP_ORDER = "arg_is_group_order"
        private const val ARG_ROOM_CODE = "arg_room_code"

        fun newInstance(
            item: MenuItemDto,
            restaurantId: Int,
            restaurantName: String,
            isGroupOrder: Boolean = false,
            roomCode: String = ""
        ): ItemCustomizationBottomSheet = ItemCustomizationBottomSheet().apply {
            arguments = Bundle().apply {
                putInt(ARG_ITEM_ID, item.id)
                putInt(ARG_RESTAURANT_ID, restaurantId)
                putString(ARG_RESTAURANT_NAME, restaurantName)
                putString(ARG_ITEM_NAME, item.name)
                putString(ARG_ITEM_DESC, item.description)
                putLong(ARG_ITEM_PRICE, item.price)
                putInt(ARG_STOCK_QTY, item.stockQuantity)
                putString(ARG_IMAGE_URL, item.imageUrl)
                putString(ARG_OPTIONS_JSON, item.optionsConfigJson)
                putBoolean(ARG_IS_GROUP_ORDER, isGroupOrder)
                putString(ARG_ROOM_CODE, roomCode)
            }
        }
    }
}
