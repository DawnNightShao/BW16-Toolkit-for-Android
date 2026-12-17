package com.bw16.scanner

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class WifiApAdapter : RecyclerView.Adapter<WifiApAdapter.ViewHolder>() {

    private val items = mutableListOf<WifiApItem>()

    fun submitList(newItems: List<WifiApItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_wifi_ap, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.tvSsid.text = item.ssid
        holder.tvBand.text = item.band
        holder.tvBand.setBackgroundColor(
            if (item.band == "5G") Color.parseColor("#0277BD") else Color.parseColor("#EF6C00")
        )
        holder.tvRssi.text = "${item.rssi} dBm"
        holder.tvRssi.setTextColor(
            when {
                item.rssi >= -60 -> Color.parseColor("#66BB6A")
                item.rssi >= -75 -> Color.parseColor("#FFA726")
                else -> Color.parseColor("#EF5350")
            }
        )
        holder.tvDetails.text = "CH ${item.channel}  |  ${item.security}  |  ${item.bssid}"
    }

    override fun getItemCount(): Int = items.size

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvBand: TextView = view.findViewById(R.id.tvBand)
        val tvSsid: TextView = view.findViewById(R.id.tvSsid)
        val tvRssi: TextView = view.findViewById(R.id.tvRssi)
        val tvDetails: TextView = view.findViewById(R.id.tvDetails)
    }
}
