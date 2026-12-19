package com.bw16.scanner

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.card.MaterialCardView

class WifiApAdapter(
    private val onItemClick: (WifiApItem) -> Unit
) : RecyclerView.Adapter<WifiApAdapter.ViewHolder>() {

    private val items = mutableListOf<WifiApItem>()
    private var selectedIndices: Set<Int> = emptySet()

    fun submitList(newItems: List<WifiApItem>, selected: Set<Int> = emptySet()) {
        items.clear()
        items.addAll(newItems)
        selectedIndices = selected.toSet()
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_wifi_ap, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        val isSelected = selectedIndices.contains(item.index)

        holder.tvSsid.text = "[${item.index}] ${item.ssid}"
        holder.tvBand.text = item.band
        holder.tvBand.backgroundTintList = android.content.res.ColorStateList.valueOf(
            if (item.band == "5G") Color.parseColor("#0284C7") else Color.parseColor("#EA580C")
        )
        holder.tvRssi.text = "${item.rssi} dBm"
        holder.tvRssi.setTextColor(
            when {
                item.rssi >= -60 -> Color.parseColor("#16A34A")
                item.rssi >= -75 -> Color.parseColor("#D97706")
                else -> Color.parseColor("#DC2626")
            }
        )
        holder.tvDetails.text = "CH ${item.channel}  |  ${item.security}  |  ${item.bssid}"

        holder.cardAp.setCardBackgroundColor(
            Color.parseColor(if (isSelected) "#EFF6FF" else "#FFFFFF")
        )
        holder.cardAp.strokeColor = Color.parseColor(if (isSelected) "#3B82F6" else "#E5E7EB")
        holder.cardAp.strokeWidth = if (isSelected) 4 else 2

        holder.itemView.setOnClickListener { onItemClick(item) }
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardAp: MaterialCardView = view.findViewById(R.id.cardAp)
        val tvBand: TextView = view.findViewById(R.id.tvBand)
        val tvSsid: TextView = view.findViewById(R.id.tvSsid)
        val tvRssi: TextView = view.findViewById(R.id.tvRssi)
        val tvDetails: TextView = view.findViewById(R.id.tvDetails)
    }
}
