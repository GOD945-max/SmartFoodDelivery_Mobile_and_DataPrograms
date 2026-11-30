package com.group.smartfood.data.local_room

import android.content.Context
import androidx.lifecycle.LiveData
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.group.smartfood.data.api.OrderRequestItem

sealed class AddCartResult {
    data class Added(val totalQuantity: Int) : AddCartResult()
    data class RequiresRestaurantSwitch(
        val existingRestaurantId: Int,
        val existingRestaurantName: String
    ) : AddCartResult()
}

/**
 * Offline Room Cart Repository with single-restaurant enforcement, same-configuration merging,
 * subtotal calculation, and TV5 SCR-16 cart_json bridge serialization.
 */
class CartRepository(private val cartDao: CartDao) {

    constructor(context: Context) : this(CartDatabase.getInstance(context).cartDao())

    val cartItemsLiveData: LiveData<List<CartItemEntity>> = cartDao.observeCartItems()
    val totalQuantityLiveData: LiveData<Int> = cartDao.observeTotalQuantity()

    suspend fun getAllItems(): List<CartItemEntity> = cartDao.getAllNow()

    suspend fun getCurrentRestaurantId(): Int? = cartDao.getDistinctRestaurantId()

    suspend fun hasDifferentRestaurant(targetRestaurantId: Int): Boolean {
        val currentId = cartDao.getDistinctRestaurantId()
        return currentId != null && currentId != targetRestaurantId
    }

    suspend fun addItem(
        item: CartItemEntity,
        replaceRestaurantIfDifferent: Boolean = false
    ): AddCartResult {
        val existingItems = cartDao.getAllNow()
        if (existingItems.isNotEmpty() && existingItems.first().restaurantId != item.restaurantId) {
            if (!replaceRestaurantIfDifferent) {
                val first = existingItems.first()
                return AddCartResult.RequiresRestaurantSwitch(
                    existingRestaurantId = first.restaurantId,
                    existingRestaurantName = first.restaurantName
                )
            }
            cartDao.clearCart()
        }

        val currentAfterCheck = if (existingItems.isNotEmpty() && existingItems.first().restaurantId != item.restaurantId) {
            emptyList()
        } else {
            existingItems
        }

        val normalizedOptions = normalizeText(item.selectedOptionsJson)
        val normalizedNote = normalizeText(item.kitchenNote)
        val matching = currentAfterCheck.firstOrNull { existing ->
            existing.itemId == item.itemId &&
                existing.extraPrice == item.extraPrice &&
                normalizeText(existing.selectedOptionsJson) == normalizedOptions &&
                normalizeText(existing.kitchenNote) == normalizedNote
        }

        if (matching != null) {
            val mergedQty = (matching.quantity + item.quantity).coerceIn(1, 99)
            cartDao.updateQuantity(matching.id, mergedQty)
        } else {
            cartDao.insert(item.copy(id = 0L, quantity = item.quantity.coerceIn(1, 99)))
        }

        val totalQty = cartDao.getAllNow().sumOf { it.quantity }
        return AddCartResult.Added(totalQty)
    }

    suspend fun updateQuantity(cartItemId: Long, newQuantity: Int) {
        if (newQuantity <= 0) {
            cartDao.deleteById(cartItemId)
        } else {
            cartDao.updateQuantity(cartItemId, newQuantity.coerceAtMost(99))
        }
    }

    suspend fun removeItem(cartItemId: Long) = cartDao.deleteById(cartItemId)

    suspend fun delete(item: CartItemEntity) = cartDao.delete(item)

    suspend fun clearCart() = cartDao.clearCart()

    fun calculateSubtotal(items: List<CartItemEntity>): Long = Companion.calculateSubtotal(items)

    fun toOrderRequestItems(
        items: List<CartItemEntity>,
        groupMemberName: String? = null
    ): List<OrderRequestItem> = Companion.toOrderRequestItems(items, groupMemberName)

    fun buildTv5CartJson(
        items: List<CartItemEntity>,
        restaurantLat: Double? = null,
        restaurantLng: Double? = null,
        deliveryFee: Long = 15000L,
        takeUtensils: Boolean = false,
        isGroupOrder: Boolean = false,
        groupBillSplitJson: String? = null,
        groupMemberName: String? = null
    ): String = Companion.buildTv5CartJson(
        items = items,
        restaurantLat = restaurantLat,
        restaurantLng = restaurantLng,
        deliveryFee = deliveryFee,
        takeUtensils = takeUtensils,
        isGroupOrder = isGroupOrder,
        groupBillSplitJson = groupBillSplitJson,
        groupMemberName = groupMemberName
    )

    companion object {
        fun calculateSubtotal(items: List<CartItemEntity>): Long =
            items.sumOf { (it.unitPrice + it.extraPrice) * it.quantity }

        fun toOrderRequestItems(
            items: List<CartItemEntity>,
            groupMemberName: String? = null
        ): List<OrderRequestItem> {
            return items.map { item ->
                OrderRequestItem(
                    itemId = item.itemId,
                    quantity = item.quantity.coerceIn(1, 99),
                    extraPrice = item.extraPrice.coerceAtLeast(0L),
                    selectedOptionsJson = item.selectedOptionsJson?.takeIf { it.isNotBlank() },
                    kitchenNote = item.kitchenNote?.takeIf { it.isNotBlank() },
                    groupMemberName = groupMemberName?.takeIf { it.isNotBlank() }
                )
            }
        }

        /**
         * Builds the exact TV5 SCR-16 `cart_json` payload schema (audit #15 Section 4.2):
         * {
         *   "restaurant_id": Int, "restaurant_name": String,
         *   "restaurant_lat": Double?, "restaurant_lng": Double?,
         *   "delivery_fee": Long,
         *   "items": [{ "item_id", "name", "quantity", "unit_price", "extra_price",
         *               "selected_options", "kitchen_note", "group_member_name" }],
         *   "take_utensils": Boolean, "is_group_order": Boolean, "group_bill_split": Object?
         * }
         */
        fun buildTv5CartJson(
            items: List<CartItemEntity>,
            restaurantLat: Double? = null,
            restaurantLng: Double? = null,
            deliveryFee: Long = 15000L,
            takeUtensils: Boolean = false,
            isGroupOrder: Boolean = false,
            groupBillSplitJson: String? = null,
            groupMemberName: String? = null
        ): String {
            val first = items.firstOrNull()
            val root = JsonObject().apply {
                addProperty("restaurant_id", first?.restaurantId ?: 0)
                addProperty("restaurant_name", first?.restaurantName.orEmpty())
                if (restaurantLat != null) addProperty("restaurant_lat", restaurantLat)
                if (restaurantLng != null) addProperty("restaurant_lng", restaurantLng)
                addProperty("delivery_fee", deliveryFee.coerceAtLeast(0L))
                addProperty("take_utensils", takeUtensils)
                addProperty("is_group_order", isGroupOrder)

                val splitTrimmed = groupBillSplitJson?.trim()
                if (!splitTrimmed.isNullOrEmpty()) {
                    val splitElem = runCatching { JsonParser.parseString(splitTrimmed) }.getOrNull()
                    if (splitElem != null && splitElem.isJsonObject) {
                        add("group_bill_split", splitElem.asJsonObject)
                    }
                }

                val arr = JsonArray()
                items.forEach { cartItem ->
                    val obj = JsonObject().apply {
                        addProperty("item_id", cartItem.itemId)
                        addProperty("name", cartItem.itemName)
                        addProperty("quantity", cartItem.quantity.coerceIn(1, 99))
                        addProperty("unit_price", cartItem.unitPrice.coerceAtLeast(0L))
                        addProperty("extra_price", cartItem.extraPrice.coerceAtLeast(0L).toDouble())

                        val optStr = cartItem.selectedOptionsJson?.trim()
                        if (!optStr.isNullOrEmpty()) {
                            val parsedOpt = runCatching { JsonParser.parseString(optStr) }.getOrNull()
                            if (parsedOpt != null && parsedOpt.isJsonObject) {
                                add("selected_options", parsedOpt.asJsonObject)
                            }
                        }

                        val note = cartItem.kitchenNote?.trim()
                        if (!note.isNullOrEmpty()) {
                            addProperty("kitchen_note", note)
                        }

                        val member = groupMemberName?.trim()
                        if (!member.isNullOrEmpty()) {
                            addProperty("group_member_name", member)
                        }
                    }
                    arr.add(obj)
                }
                add("items", arr)
            }
            return root.toString()
        }

        private fun normalizeText(value: String?): String = value?.trim().orEmpty()
    }
}
