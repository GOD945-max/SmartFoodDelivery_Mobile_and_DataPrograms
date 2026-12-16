package com.group.smartfood.ui.customer

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.bitmap.RoundedCorners
import com.group.smartfood.R
import com.group.smartfood.data.api.RestaurantDto
import java.util.Locale

class SampleRestaurantAdapter(
    initialItems: List<RestaurantDto> = emptyList(),
    private val onItemClick: (RestaurantDto) -> Unit
) : RecyclerView.Adapter<SampleRestaurantAdapter.RestaurantViewHolder>() {

    private val items = mutableListOf<RestaurantDto>().apply { addAll(initialItems) }

    fun submitList(newItems: List<RestaurantDto>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    class RestaurantViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val ivCover: ImageView = itemView.findViewById(R.id.ivRestaurantCover)
        val tvName: TextView = itemView.findViewById(R.id.tvRestaurantName)
        val tvAddress: TextView = itemView.findViewById(R.id.tvRestaurantAddress)
        val tvMeta: TextView = itemView.findViewById(R.id.tvRestaurantMeta)
        val tvFreeshipBadge: TextView = itemView.findViewById(R.id.tvFreeshipBadge)
        val tvBrandBadge: TextView = itemView.findViewById(R.id.tvBrandBadge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RestaurantViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_restaurant, parent, false)
        return RestaurantViewHolder(view)
    }

    override fun onBindViewHolder(holder: RestaurantViewHolder, position: Int) {
        val restaurant = items[position]
        holder.tvName.text = restaurant.name
        holder.tvAddress.text = restaurant.address

        val ratingText = String.format(Locale.US, "★ %.2f", restaurant.rating)
        val distanceText = restaurant.distanceKm?.let {
            String.format(Locale.US, "%.2f km", it)
        } ?: "Gần bạn"
        val prepText = "${restaurant.prepTimeMinutes} phút"
        holder.tvMeta.text = "$ratingText  •  $distanceText  •  $prepText"

        holder.tvFreeshipBadge.visibility = if (restaurant.isFreeship) View.VISIBLE else View.GONE
        if (restaurant.brandName.isNotBlank()) {
            holder.tvBrandBadge.visibility = View.VISIBLE
            holder.tvBrandBadge.text = restaurant.brandName
        } else {
            holder.tvBrandBadge.visibility = View.GONE
        }

        val radiusPx = (10 * holder.itemView.resources.displayMetrics.density).toInt()
        Glide.with(holder.ivCover.context)
            .load(restaurant.coverImageUrl)
            .placeholder(R.drawable.app_logo)
            .error(R.drawable.app_logo)
            .transform(CenterCrop(), RoundedCorners(radiusPx))
            .into(holder.ivCover)

        holder.itemView.setOnClickListener { onItemClick(restaurant) }
    }

    override fun getItemCount(): Int = items.size
}
