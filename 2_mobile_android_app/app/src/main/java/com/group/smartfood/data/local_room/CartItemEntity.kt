package com.group.smartfood.data.local_room

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cart_items")
data class CartItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val itemId: Int,
    val restaurantId: Int,
    val restaurantName: String,
    val itemName: String,
    val unitPrice: Long,
    val extraPrice: Long = 0L,
    val quantity: Int,
    val selectedOptionsJson: String? = null,
    val kitchenNote: String? = null,
    val imageUrl: String? = null
) {
    val effectiveUnitPrice: Long
        get() = unitPrice + extraPrice

    val lineTotal: Long
        get() = (unitPrice + extraPrice) * quantity
}
