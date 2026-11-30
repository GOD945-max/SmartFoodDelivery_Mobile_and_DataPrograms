package com.group.smartfood.ui.customer

import android.graphics.Color
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.group.smartfood.R
import com.group.smartfood.data.api.MenuCategoryDto
import com.group.smartfood.data.api.MenuItemDto
import com.group.smartfood.utils.UiFormatters

sealed class MenuListRow {
    data class CategoryHeader(val name: String, val count: Int) : MenuListRow()
    data class DishRow(val item: MenuItemDto) : MenuListRow()
}

class MenuAdapter(
    private val onAddClick: (MenuItemDto) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val rows = mutableListOf<MenuListRow>()

    fun submitCategories(categories: List<MenuCategoryDto>, showHeaders: Boolean = true) {
        rows.clear()
        for (cat in categories) {
            if (cat.items.isEmpty()) continue
            if (showHeaders) {
                rows.add(MenuListRow.CategoryHeader(cat.name, cat.items.size))
            }
            cat.items.forEach { item ->
                rows.add(MenuListRow.DishRow(item))
            }
        }
        notifyDataSetChanged()
    }

    fun submitItems(items: List<MenuItemDto>) {
        rows.clear()
        items.forEach { rows.add(MenuListRow.DishRow(it)) }
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is MenuListRow.CategoryHeader -> VIEW_TYPE_HEADER
        is MenuListRow.DishRow -> VIEW_TYPE_DISH
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == VIEW_TYPE_HEADER) {
            val tv = TextView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = dp(parent, 12)
                    bottomMargin = dp(parent, 8)
                }
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(parent.context, R.color.text_primary))
            }
            HeaderViewHolder(tv)
        } else {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_menu_dish, parent, false)
            DishViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is MenuListRow.CategoryHeader -> {
                (holder as HeaderViewHolder).bind(row)
            }
            is MenuListRow.DishRow -> {
                (holder as DishViewHolder).bind(row.item, onAddClick)
            }
        }
    }

    class HeaderViewHolder(private val tvHeader: TextView) : RecyclerView.ViewHolder(tvHeader) {
        fun bind(row: MenuListRow.CategoryHeader) {
            tvHeader.text = "${row.name} (${row.count})"
        }
    }

    class DishViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivDishImage: ImageView = itemView.findViewById(R.id.ivDishImage)
        private val tvDishName: TextView = itemView.findViewById(R.id.tvDishName)
        private val tvDishDesc: TextView = itemView.findViewById(R.id.tvDishDesc)
        private val tvDishCalories: TextView = itemView.findViewById(R.id.tvDishCalories)
        private val tvDietaryTags: TextView = itemView.findViewById(R.id.tvDietaryTags)
        private val tvStockBadge: TextView = itemView.findViewById(R.id.tvStockBadge)
        private val tvDishPrice: TextView = itemView.findViewById(R.id.tvDishPrice)
        private val btnAddDish: TextView = itemView.findViewById(R.id.btnAddDish)

        fun bind(item: MenuItemDto, onAddClick: (MenuItemDto) -> Unit) {
            val ctx = itemView.context
            tvDishName.text = item.name
            tvDishDesc.text = item.description.ifBlank { "Món ngon chế biến trong ngày" }
            tvDishDesc.visibility = if (item.description.isBlank()) View.GONE else View.VISIBLE

            if (item.calories > 0) {
                tvDishCalories.visibility = View.VISIBLE
                tvDishCalories.text = "${item.calories} kcal"
            } else {
                tvDishCalories.visibility = View.GONE
            }

            if (item.dietaryTags.isNotEmpty()) {
                tvDietaryTags.visibility = View.VISIBLE
                tvDietaryTags.text = item.dietaryTags.joinToString(" • ")
            } else {
                tvDietaryTags.visibility = View.GONE
            }

            tvDishPrice.text = UiFormatters.formatVnd(item.price)

            val imageUrl = item.imageUrl?.trim()
            if (!imageUrl.isNullOrEmpty()) {
                Glide.with(ivDishImage)
                    .load(imageUrl)
                    .centerCrop()
                    .transition(DrawableTransitionOptions.withCrossFade())
                    .placeholder(R.drawable.bg_tv4_badge_gray)
                    .error(R.drawable.bg_tv4_badge_gray)
                    .into(ivDishImage)
            } else {
                ivDishImage.setImageResource(R.drawable.bg_tv4_badge_gray)
            }

            if (item.isSoldOut) {
                itemView.alpha = 0.72f
                tvStockBadge.visibility = View.VISIBLE
                tvStockBadge.text = "Tạm hết hàng"
                tvStockBadge.setBackgroundResource(R.drawable.bg_tv4_badge_gray)
                tvStockBadge.setTextColor(Color.parseColor("#666666"))

                btnAddDish.isEnabled = false
                btnAddDish.isClickable = false
                btnAddDish.text = "Tạm hết hàng"
                btnAddDish.textSize = 11f
                btnAddDish.setBackgroundResource(R.drawable.bg_tv4_badge_gray)
                btnAddDish.setTextColor(Color.parseColor("#666666"))
                btnAddDish.setOnClickListener(null)
                itemView.setOnClickListener(null)
            } else {
                itemView.alpha = 1f
                if (item.isLowStock) {
                    tvStockBadge.visibility = View.VISIBLE
                    tvStockBadge.text = if (item.stockQuantity == 1) {
                        "Chỉ còn 1 phần!"
                    } else {
                        "Chỉ còn ${item.stockQuantity} phần!"
                    }
                    tvStockBadge.setBackgroundResource(R.drawable.bg_tv4_badge_orange)
                    tvStockBadge.setTextColor(ContextCompat.getColor(ctx, R.color.brand_primary))
                } else {
                    tvStockBadge.visibility = View.GONE
                }

                btnAddDish.isEnabled = true
                btnAddDish.isClickable = true
                btnAddDish.text = "+"
                btnAddDish.textSize = 18f
                btnAddDish.setBackgroundResource(R.drawable.bg_tv4_chip_active)
                btnAddDish.setTextColor(Color.WHITE)

                val clickAction = View.OnClickListener { onAddClick(item) }
                btnAddDish.setOnClickListener(clickAction)
                itemView.setOnClickListener(clickAction)
            }
        }
    }

    companion object {
        private const val VIEW_TYPE_HEADER = 0
        private const val VIEW_TYPE_DISH = 1

        private fun dp(view: View, value: Int): Int =
            (value * view.resources.displayMetrics.density).toInt()
    }
}
