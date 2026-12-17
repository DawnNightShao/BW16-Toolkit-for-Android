package com.bw16.scanner

data class WifiApItem(
    val index: Int,
    val band: String,      // "2.4G" or "5G"
    val channel: Int,
    val rssi: Int,
    val security: String,
    val bssid: String,
    val ssid: String
)

object WifiScanParser {
    // Matches: " 1  | 5G   | 149 |  -64 | WPA2-AES  | 44:F7:70:F1:4C:5B | Xiaomi_5316_5G"
    private val ROW_REGEX = Regex(
        """^\s*(\d+)\s*\|\s*(2\.4G|5G)\s*\|\s*(\d+)\s*\|\s*(-?\d+)\s*\|\s*([^|]+?)\s*\|\s*([0-9A-Fa-f:]{17})\s*\|\s*(.*)$"""
    )

    fun parseRow(line: String): WifiApItem? {
        val match = ROW_REGEX.matchEntire(line) ?: return null
        val g = match.groupValues
        return WifiApItem(
            index = g[1].toIntOrNull() ?: 0,
            band = g[2],
            channel = g[3].toIntOrNull() ?: 0,
            rssi = g[4].toIntOrNull() ?: -100,
            security = g[5].trim(),
            bssid = g[6].trim(),
            ssid = g[7].trim().ifEmpty { "<Hidden>" }
        )
    }
}
