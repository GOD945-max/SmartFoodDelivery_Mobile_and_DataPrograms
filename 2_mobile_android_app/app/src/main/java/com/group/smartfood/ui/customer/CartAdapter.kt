package com.group.smartfood.ui.customer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.google.gson.JsonParser
import com.group.smartfood.R
import com.group.smartfood.data.local_room.CartItemEntity
import com.group.smartfood.utils.UiFormatters

class CartAdapter(
    private val onQuantityChanged: (item: CartItemEntity, newQty: Int) -> Unit,
    private val onRemoveClick: (item: CartItemEntity) -> Unit
) : RecyclerView.Adapter<CartAdapter.CartViewHolder>() {

    private val items = mutableListOf<CartItemEntity>()

    fun submitList(newItems: List<CartItemEntity>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CartViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_cart_dish, parent, false)
        return CartViewHolder(view)
    }

    override fun onBindViewHolder(holder: CartViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class CartViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivThumb: ImageView = itemView.findViewById(R.id.ivCartDishThumb)
        private val tvName: TextView = itemView.findViewById(R.id.tvCartDishName)
        private val tvOptions: TextView = itemView.findViewById(R.id.tvCartDishOptions)
        private val tvNote: TextView = itemView.findViewById(R.id.tvCartDishNote)
        private val tvLineTotal: TextView = itemView.findViewById(R.id.tvCartDishLineTotal)
        private val tvUnitPrice: TextView = itemView.findViewById(R.id.tvCartDishUnitPrice)
        private val tvQty: TextView = itemView.findViewById(R.id.tvCartDishQty)
        private val btnMinus: TextView = itemView.findViewById(R.id.btnQtyMinus)
        private val btnPlus: TextView = itemView.findViewById(R.id.btnQtyPlus)
        private val btnRemove: TextView = itemView.findViewById(R.id.btnRemoveCartDish)

        fun bind(item: CartItemEntity) {
            tvName.text = item.itemName
            tvQty.text = item.quantity.toString()
            tvLineTotal.text = UiFormatters.formatVnd(item.lineTotal)
            tvUnitPrice.text = if (item.extraPrice > 0L) {
                "${UiFormatters.formatVnd(item.effectiveUnitPrice)} / phần (gồm +${UiFormatters.formatVnd(item.extraPrice)})"
            } else {
                "${UiFormatters.formatVnd(item.effectiveUnitPrice)} / phần"
            }

            val optionsSummary = formatSelectedOptions(item.selectedOptionsJson)
            if (optionsSummary.isNotBlank()) {
                tvOptions.text = optionsSummary
                tvOptions.visibility = View.VISIBLE
            } else {
                tvOptions.visibility = View.GONE
            }

            val note = item.kitchenNote?.trim().orEmpty()
            if (note.isNotBlank()) {
                tvNote.text = "Ghi chú bếp: $note"
                tvNote.visibility = View.VISIBLE
            } else {
                tvNote.visibility = View.GONE
            }

            if (!item.imageUrl.isNullOrBlank()) {
                Glide.with(itemView.context)
                    .load(item.imageUrl)
                    .centerCrop()
                    .placeholder(R.drawable.app_logo)
                    .error(R.drawable.app_logo)
                    .into(ivThumb)
            } else {
                ivThumb.setImageResource(R.drawable.app_logo)
            }

            btnMinus.setOnClickListener {
                onQuantityChanged(item, item.quantity - 1)
            }
            btnPlus.setOnClickListener {
                onQuantityChanged(item, item.quantity + 1)
            }
            btnRemove.setOnClickListener {
                onRemoveClick(item)
            }
        }
    }

    companion object {
        fun formatSelectedOptions(rawJson: String?): String {
            if (rawJson.isNullOrBlank()) return ""
            return runCatching {
                val elem = JsonParser.parseString(rawJson)
                if (!elem.isJsonObject) return@runCatching rawJson.trim()
                val obj = elem.asJsonObject
                val parts = mutableListOf<String>()
                for ((key, value) in obj.entrySet()) {
                    if (value == null || value.isJsonNull) continue
                    when {
                        value.isJsonPrimitive -> {
                            val text = value.asString.trim()
                            if (text.isNotEmpty()) {
                                parts.add(formatKeyLabel(key, text))
                            }
                        }
                        value.isJsonArray -> {
                            val items = value.asJsonArray.mapNotNull { el ->
                                when {
                                    el.isJsonPrimitive -> el.asString.trim().takeIf { it.isNotEmpty() }
                                    el.isJsonObject -> el.asJsonObject.get("name")?.asString?.trim()
                                    else -> null
                                }
                            }
                            if (items.isNotEmpty()) {
                                parts.add(items.joinToString(", "))
                            }
                        }
                        value.isJsonObject -> {
                            val name = value.asJsonObject.get("name")?.asString?.trim()
                            if (!name.isNullOrEmpty()) {
                                parts.add(formatKeyLabel(key, name))
                            }
                        }
                    }
                }
                parts.joinToString(" • ")
            }.getOrDefault("")
        }

        private fun formatKeyLabel(key: String, value: String): String {
            return when (key.lowercase()) {
                "size" -> "Size $value"
                "sugar" -> "Đường $value"
                "ice" -> value
                "temp" -> value
                else -> value
            }
        }
    }
}
