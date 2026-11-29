package com.group.smartfood.ui.customer
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.group.smartfood.R
data class SampleRestaurant(
    val id: String,
    val name: String,
    val category: String,
    val avgPriceVnd: Int,
    val etaMinutes: Int
)
class SampleRestaurantAdapter(
    private val items: List<SampleRestaurant>,
    private val onItemClick: (SampleRestaurant) -> Unit
) : RecyclerView.Adapter<SampleRestaurantAdapter.RestaurantViewHolder>() {

    class RestaurantViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val tvName: TextView = itemView.findViewById(R.id.tvRestaurantName)
        val tvMeta: TextView = itemView.findViewById(R.id.tvRestaurantMeta)
        val tvPrice: TextView = itemView.findViewById(R.id.tvRestaurantPrice)
    }
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RestaurantViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_restaurant, parent, false)
        return RestaurantViewHolder(view)
    }
    override fun onBindViewHolder(holder: RestaurantViewHolder, position: Int) {
        val item = items[position]
        holder.tvName.text = item.name
        holder.tvMeta.text = "${item.category} • ${item.etaMinutes} mins"
        holder.tvPrice.text = "Avg: ${"%,d".format(item.avgPriceVnd).replace(',', '.')} VNĐ"
        holder.itemView.setOnClickListener { onItemClick(item) }
    }
    override fun getItemCount(): Int = items.size
}