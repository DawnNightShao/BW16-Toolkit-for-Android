package com.bw16.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch

class MainActivity : AppCompatActivity() {

    private enum class ActiveTransport { NONE, BLE, USB }

    private lateinit var tvStatus: TextView
    private lateinit var tvSummary: TextView
    private lateinit var tvLog: TextView
    private lateinit var tvToggleLog: TextView
    private lateinit var scrollLog: ScrollView
    private lateinit var switchAuto: MaterialSwitch
    private lateinit var chipGroupBand: ChipGroup

    private val adapter = WifiApAdapter()
    private val allScannedAps = mutableListOf<WifiApItem>()
    private val pendingScanBuffer = mutableListOf<WifiApItem>()
    private var activeTransport = ActiveTransport.NONE
    private var currentBandFilter = "ALL" // "ALL", "2.4G", "5G"

    private lateinit var bleManager: BleUartManager
    private lateinit var usbManager: UsbSerialManager

    private val blePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            connectBleInternal()
        } else {
            Toast.makeText(this, "需要蓝牙权限才能连接 BW16", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        tvSummary = findViewById(R.id.tvSummary)
        tvLog = findViewById(R.id.tvLog)
        tvToggleLog = findViewById(R.id.tvToggleLog)
        scrollLog = findViewById(R.id.scrollLog)
        switchAuto = findViewById(R.id.switchAuto)
        chipGroupBand = findViewById(R.id.chipGroupBand)

        val rvAps = findViewById<RecyclerView>(R.id.rvAps)
        rvAps.layoutManager = LinearLayoutManager(this)
        rvAps.adapter = adapter

        bleManager = BleUartManager(
            context = this,
            onStatusChanged = { connected, msg ->
                if (activeTransport == ActiveTransport.BLE || connected) {
                    tvStatus.text = "状态：$msg"
                    if (!connected && activeTransport == ActiveTransport.BLE) {
                        activeTransport = ActiveTransport.NONE
                    } else if (connected) {
                        activeTransport = ActiveTransport.BLE
                    }
                }
            },
            onLineReceived = ::handleIncomingLine
        )

        usbManager = UsbSerialManager(
            context = this,
            onStatusChanged = { connected, msg ->
                if (activeTransport == ActiveTransport.USB || connected) {
                    tvStatus.text = "状态：$msg"
                    if (!connected && activeTransport == ActiveTransport.USB) {
                        activeTransport = ActiveTransport.NONE
                    } else if (connected) {
                        activeTransport = ActiveTransport.USB
                    }
                }
            },
            onLineReceived = ::handleIncomingLine
        )
        usbManager.register()

        findViewById<MaterialButton>(R.id.btnBle).setOnClickListener {
            ensureBlePermissionsAndConnect()
        }

        findViewById<MaterialButton>(R.id.btnUsb).setOnClickListener {
            if (bleManager.isConnected) bleManager.disconnect()
            activeTransport = ActiveTransport.USB
            usbManager.connect()
        }

        findViewById<MaterialButton>(R.id.btnDisconnect).setOnClickListener {
            disconnectAll()
        }

        findViewById<MaterialButton>(R.id.btnScan).setOnClickListener {
            sendCmd("scan")
        }

        switchAuto.setOnCheckedChangeListener { _, isChecked ->
            sendCmd(if (isChecked) "auto on" else "auto off")
        }

        chipGroupBand.setOnCheckedStateChangeListener { _, checkedIds ->
            val id = checkedIds.firstOrNull()
            currentBandFilter = when (id) {
                R.id.chip24g -> "2.4G"
                R.id.chip5g -> "5G"
                else -> "ALL"
            }
            applyFilter()
        }

        tvToggleLog.setOnClickListener {
            val show = scrollLog.visibility != View.VISIBLE
            scrollLog.visibility = if (show) View.VISIBLE else View.GONE
            tvToggleLog.text = if (show) "隐藏原始日志" else "显示原始日志"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bleManager.disconnect()
        usbManager.unregister()
    }

    private fun ensureBlePermissionsAndConnect() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            connectBleInternal()
        } else {
            blePermissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun connectBleInternal() {
        if (usbManager.isConnected) usbManager.disconnect()
        activeTransport = ActiveTransport.BLE
        bleManager.startConnect()
    }

    private fun disconnectAll() {
        bleManager.disconnect()
        usbManager.disconnect()
        activeTransport = ActiveTransport.NONE
        tvStatus.text = "状态：未连接"
    }

    private fun sendCmd(cmd: String) {
        val ok = when (activeTransport) {
            ActiveTransport.BLE -> bleManager.sendCommand(cmd)
            ActiveTransport.USB -> usbManager.sendCommand(cmd)
            ActiveTransport.NONE -> false
        }
        if (!ok) {
            Toast.makeText(this, "请先连接蓝牙 BLE 或 USB 串口", Toast.LENGTH_SHORT).show()
        } else {
            appendLog("> $cmd")
        }
    }

    private fun handleIncomingLine(line: String) {
        appendLog(line)

        if (line.startsWith("[*] Scanning")) {
            pendingScanBuffer.clear()
            tvSummary.text = "正在扫描 2.4G / 5G 热点..."
            return
        }

        val parsed = WifiScanParser.parseRow(line)
        if (parsed != null) {
            pendingScanBuffer.add(parsed)
            return
        }

        if (line.startsWith("Total:")) {
            allScannedAps.clear()
            allScannedAps.addAll(pendingScanBuffer)
            applyFilter()
        }
    }

    private fun applyFilter() {
        val filtered = when (currentBandFilter) {
            "2.4G" -> allScannedAps.filter { it.band == "2.4G" }
            "5G" -> allScannedAps.filter { it.band == "5G" }
            else -> allScannedAps
        }
        adapter.submitList(filtered)
        val c24 = allScannedAps.count { it.band == "2.4G" }
        val c5 = allScannedAps.count { it.band == "5G" }
        tvSummary.text = "显示 ${filtered.size} 个热点（总计 ${allScannedAps.size} | 2.4G: $c24 | 5G: $c5）"
    }

    private fun appendLog(line: String) {
        tvLog.append(line + "\n")
        scrollLog.post { scrollLog.fullScroll(View.FOCUS_DOWN) }
    }
}
