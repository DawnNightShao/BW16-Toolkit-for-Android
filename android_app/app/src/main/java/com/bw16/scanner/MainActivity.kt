package com.bw16.scanner

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.widget.EditText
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
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MainActivity : AppCompatActivity() {

    private enum class ActiveTransport { NONE, BLE, USB }

    private lateinit var tvStatus: TextView
    private lateinit var tvTaskStatus: TextView
    private lateinit var tvCmdFeedback: TextView
    private lateinit var tvSummary: TextView
    private lateinit var tvLog: TextView
    private lateinit var tvToggleLog: TextView
    private lateinit var tvClearTargets: TextView
    private lateinit var scrollLog: ScrollView
    private lateinit var switchAuto: MaterialSwitch
    private lateinit var chipGroupBand: ChipGroup
    private lateinit var etCmd: EditText

    private lateinit var btnDisconnect: MaterialButton
    private lateinit var btnStop: MaterialButton
    private lateinit var btnScan: MaterialButton
    private lateinit var btnDeepScan: MaterialButton
    private lateinit var btnMonitor: MaterialButton
    private lateinit var btnDetect: MaterialButton
    private lateinit var btnDetectSummary: MaterialButton
    private lateinit var btnCapture: MaterialButton
    private lateinit var btnCapDump: MaterialButton
    private lateinit var btnDeauth: MaterialButton
    private lateinit var btnDisassoc: MaterialButton
    private lateinit var btnInterfere: MaterialButton
    private lateinit var btnBbh: MaterialButton
    private lateinit var btnDos: MaterialButton
    private lateinit var btnBeaconRand: MaterialButton
    private lateinit var btnBeaconClone: MaterialButton
    private lateinit var btnPortal: MaterialButton
    private lateinit var btnWebui: MaterialButton
    private lateinit var btnBleSpam: MaterialButton
    private lateinit var btnBleRestore: MaterialButton
    private lateinit var btnSendCmd: MaterialButton

    private val allScannedAps = mutableListOf<WifiApItem>()
    private val pendingScanBuffer = mutableListOf<WifiApItem>()
    private val selectedIndices = linkedSetOf<Int>()
    private var activeTransport = ActiveTransport.NONE
    private var currentBandFilter = "ALL"
    private var currentTaskLabel: String? = null
    private var hasHandshakeData = false

    private var pcapCollecting = false
    private val pcapHexFrames = mutableListOf<String>()

    private lateinit var adapter: WifiApAdapter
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
        tvTaskStatus = findViewById(R.id.tvTaskStatus)
        tvCmdFeedback = findViewById(R.id.tvCmdFeedback)
        tvSummary = findViewById(R.id.tvSummary)
        tvLog = findViewById(R.id.tvLog)
        tvToggleLog = findViewById(R.id.tvToggleLog)
        tvClearTargets = findViewById(R.id.tvClearTargets)
        scrollLog = findViewById(R.id.scrollLog)
        switchAuto = findViewById(R.id.switchAuto)
        chipGroupBand = findViewById(R.id.chipGroupBand)
        etCmd = findViewById(R.id.etCmd)

        btnDisconnect = findViewById(R.id.btnDisconnect)
        btnStop = findViewById(R.id.btnStop)
        btnScan = findViewById(R.id.btnScan)
        btnDeepScan = findViewById(R.id.btnDeepScan)
        btnMonitor = findViewById(R.id.btnMonitor)
        btnDetect = findViewById(R.id.btnDetect)
        btnDetectSummary = findViewById(R.id.btnDetectSummary)
        btnCapture = findViewById(R.id.btnCapture)
        btnCapDump = findViewById(R.id.btnCapDump)
        btnDeauth = findViewById(R.id.btnDeauth)
        btnDisassoc = findViewById(R.id.btnDisassoc)
        btnInterfere = findViewById(R.id.btnInterfere)
        btnBbh = findViewById(R.id.btnBbh)
        btnDos = findViewById(R.id.btnDos)
        btnBeaconRand = findViewById(R.id.btnBeaconRand)
        btnBeaconClone = findViewById(R.id.btnBeaconClone)
        btnPortal = findViewById(R.id.btnPortal)
        btnWebui = findViewById(R.id.btnWebui)
        btnBleSpam = findViewById(R.id.btnBleSpam)
        btnBleRestore = findViewById(R.id.btnBleRestore)
        btnSendCmd = findViewById(R.id.btnSendCmd)

        adapter = WifiApAdapter { ap ->
            if (selectedIndices.contains(ap.index)) {
                selectedIndices.remove(ap.index)
            } else {
                selectedIndices.add(ap.index)
            }
            applyFilter()
        }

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
                        currentTaskLabel = null
                        hasHandshakeData = false
                    } else if (connected) {
                        activeTransport = ActiveTransport.BLE
                        setFeedback("已连接 BLE，可点击快速扫描", "#66BB6A")
                    }
                    updateUiLocks()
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
                        currentTaskLabel = null
                        hasHandshakeData = false
                    } else if (connected) {
                        activeTransport = ActiveTransport.USB
                        setFeedback("已连接 USB 串口，可点击快速扫描", "#66BB6A")
                    }
                    updateUiLocks()
                }
            },
            onLineReceived = ::handleIncomingLine
        )
        usbManager.register()

        findViewById<MaterialButton>(R.id.btnBle).setOnClickListener { ensureBlePermissionsAndConnect() }
        findViewById<MaterialButton>(R.id.btnUsb).setOnClickListener {
            if (bleManager.isConnected) bleManager.disconnect()
            activeTransport = ActiveTransport.USB
            usbManager.connect()
        }
        btnDisconnect.setOnClickListener { disconnectAll() }
        btnStop.setOnClickListener { sendCmd("stop") }

        btnScan.setOnClickListener { sendCmd("scan") }
        btnDeepScan.setOnClickListener { sendCmd("deepscan") }
        switchAuto.setOnCheckedChangeListener { _, isChecked ->
            sendCmd(if (isChecked) "auto on" else "auto off")
        }

        btnMonitor.setOnClickListener { sendCmd("monitor all") }
        btnDetect.setOnClickListener { sendCmd("detect all") }
        btnDetectSummary.setOnClickListener { sendCmd("detect summary") }
        btnCapture.setOnClickListener { sendSelectedThen("capture start") }
        btnCapDump.setOnClickListener { sendCmd("capture dump") }

        btnDeauth.setOnClickListener { sendSelectedThen("deauth start") }
        btnDisassoc.setOnClickListener { sendSelectedThen("disassoc start") }
        btnInterfere.setOnClickListener { sendSelectedThen("interfere start") }
        btnBbh.setOnClickListener { sendSelectedThen("bbh start") }
        btnDos.setOnClickListener { sendSelectedThen("dos start") }

        btnBeaconRand.setOnClickListener { sendCmd("beacon random") }
        btnBeaconClone.setOnClickListener { sendSelectedThen("beacon clone") }
        btnPortal.setOnClickListener { sendCmd("portal start 1") }
        btnWebui.setOnClickListener { sendCmd("webui start") }
        btnBleSpam.setOnClickListener { sendCmd("ble spam all") }
        btnBleRestore.setOnClickListener { sendCmd("ble stop") }

        btnSendCmd.setOnClickListener {
            val raw = etCmd.text.toString().trim()
            if (raw.isNotEmpty()) {
                sendCmd(raw)
                etCmd.setText("")
            }
        }

        tvClearTargets.setOnClickListener {
            selectedIndices.clear()
            applyFilter()
            if (activeTransport != ActiveTransport.NONE) sendCmd("select clear")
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

        updateUiLocks()
    }

    override fun onDestroy() {
        super.onDestroy()
        bleManager.disconnect()
        usbManager.unregister()
    }

    private fun updateUiLocks() {
        val isConn = activeTransport != ActiveTransport.NONE
        val hasTarget = isConn && selectedIndices.isNotEmpty()
        val isRunning = isConn && currentTaskLabel != null

        btnDisconnect.isEnabled = isConn
        btnScan.isEnabled = isConn
        btnDeepScan.isEnabled = isConn
        switchAuto.isEnabled = isConn
        btnMonitor.isEnabled = isConn
        btnDetect.isEnabled = isConn
        btnDetectSummary.isEnabled = isConn
        btnBeaconRand.isEnabled = isConn
        btnPortal.isEnabled = isConn
        btnWebui.isEnabled = isConn
        btnBleSpam.isEnabled = isConn
        btnBleRestore.isEnabled = isConn
        btnSendCmd.isEnabled = isConn

        // Target-dependent locks
        btnCapture.isEnabled = hasTarget
        btnDeauth.isEnabled = hasTarget
        btnDisassoc.isEnabled = hasTarget
        btnInterfere.isEnabled = hasTarget
        btnBbh.isEnabled = hasTarget
        btnDos.isEnabled = hasTarget
        btnBeaconClone.isEnabled = hasTarget

        // Running & PCAP locks
        btnStop.isEnabled = isRunning
        btnCapDump.isEnabled = isConn && hasHandshakeData

        val taskStr = currentTaskLabel ?: "空闲 (IDLE)"
        tvTaskStatus.text = "任务：$taskStr  |  已选目标：${selectedIndices.size} 个"
    }

    private fun setFeedback(msg: String, colorHex: String = "#93C5FD") {
        tvCmdFeedback.text = msg
        tvCmdFeedback.setTextColor(Color.parseColor(colorHex))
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
        currentTaskLabel = null
        hasHandshakeData = false
        tvStatus.text = "状态：未连接"
        setFeedback("已断开连接", "#94A3B8")
        updateUiLocks()
    }

    private fun sendSelectedThen(cmd: String) {
        if (selectedIndices.isEmpty()) {
            Toast.makeText(this, "请先点击卡片选择至少 1 个目标 AP", Toast.LENGTH_SHORT).show()
            return
        }
        sendCmd("select " + selectedIndices.sorted().joinToString(","))
        sendCmd(cmd)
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
            setFeedback("已发送：$cmd ...", "#93C5FD")
        }
    }

    private fun handleIncomingLine(line: String) {
        appendLog(line)

        if (line.startsWith("[*] Scanning")) {
            pendingScanBuffer.clear()
            currentTaskLabel = "扫描中"
            tvSummary.text = "正在扫描 2.4G / 5G 热点..."
            setFeedback("正在扫描周边 2.4G / 5G 热点...", "#66BB6A")
            updateUiLocks()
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
            selectedIndices.clear()
            currentTaskLabel = null
            applyFilter()
            setFeedback("扫描完成：$line", "#66BB6A")
            return
        }

        if (line.startsWith("[MON] ")) {
            currentTaskLabel = "信道监视中"
            setFeedback(line, "#93C5FD")
            updateUiLocks()
            return
        }

        if (line.startsWith("[DETECT] ")) {
            currentTaskLabel = "攻击帧检测中"
            setFeedback("告警：$line", "#EF5350")
            updateUiLocks()
            return
        }

        if (line.startsWith("[BEACON] ")) {
            currentTaskLabel = "信标广播中"
            setFeedback(line, "#66BB6A")
            updateUiLocks()
            return
        }

        if (line.startsWith("[CAP] ")) {
            currentTaskLabel = "握手包抓取中"
            val m1 = line.contains("M1=1")
            val m2 = line.contains("M2=1")
            val m3 = line.contains("M3=1")
            val m4 = line.contains("M4=1")
            hasHandshakeData = m1 || m2 || m3 || m4
            setFeedback(if (m1 && m2) "已捕获 M1+M2！可点击导出 PCAP" else line, "#66BB6A")
            updateUiLocks()
            return
        }

        if (line.startsWith("[PORTAL] ") || line.startsWith("[WEBUI] ")) {
            setFeedback(line, "#93C5FD")
            return
        }

        if (line == "[CAP_DUMP_BEGIN]") {
            pcapCollecting = true
            pcapHexFrames.clear()
            return
        }

        if (pcapCollecting && line.startsWith("[PCAP_FRAME] ")) {
            val parts = line.split(" ")
            if (parts.size >= 3) pcapHexFrames.add(parts[2])
            return
        }

        if (line == "[CAP_DUMP_END]") {
            pcapCollecting = false
            savePcapFile(pcapHexFrames)
            return
        }

        if (line.startsWith("[!] ")) {
            setFeedback(line.removePrefix("[!] "), "#EF5350")
            return
        }

        if (line.startsWith("[*] ")) {
            val msg = line.removePrefix("[*] ")
            setFeedback(msg, "#66BB6A")
            when {
                msg.contains("Stopped mode") || msg.contains("Already IDLE") ||
                msg.contains("Web server stopped") || msg.contains("BLE UART advertisement restored") -> {
                    currentTaskLabel = null
                }
                msg.contains("Monitor started") -> currentTaskLabel = "信道监视中"
                msg.contains("detector started") -> currentTaskLabel = "攻击帧检测中"
                msg.contains("Deauth test started") -> currentTaskLabel = "Deauth 测试中"
                msg.contains("Disassoc test started") -> currentTaskLabel = "Disassoc 测试中"
                msg.contains("Beacon") && msg.contains("started") -> currentTaskLabel = "信标广播中"
                msg.contains("Channel Interference started") -> currentTaskLabel = "信道干扰中"
                msg.contains("Broadcast Blackhole") -> currentTaskLabel = "广播黑洞中"
                msg.contains("flood test started") -> currentTaskLabel = "AP 洪水中"
                msg.contains("Handshake capture started") -> currentTaskLabel = "握手包抓取中"
                msg.contains("Portal AP started") -> currentTaskLabel = "Portal 门户运行中"
                msg.contains("WebUI AP started") -> currentTaskLabel = "WebUI 运行中"
                msg.contains("BLE advertisement test started") -> currentTaskLabel = "BLE 广播中"
            }
            updateUiLocks()
        }
    }

    private fun savePcapFile(hexFrames: List<String>) {
        if (hexFrames.isEmpty()) {
            Toast.makeText(this, "当前没有可导出的握手帧", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir
            val outFile = File(dir, "bw16_handshake_${System.currentTimeMillis()}.pcap")
            FileOutputStream(outFile).use { fos ->
                val gh = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
                gh.putInt(0xa1b2c3d4.toInt())
                gh.putShort(2)
                gh.putShort(4)
                gh.putInt(0)
                gh.putInt(0)
                gh.putInt(65535)
                gh.putInt(105) // IEEE 802.11
                fos.write(gh.array())

                val nowSec = (System.currentTimeMillis() / 1000L).toInt()
                hexFrames.forEachIndexed { idx, hex ->
                    val bytes = ByteArray(hex.length / 2)
                    for (j in bytes.indices) {
                        bytes[j] = hex.substring(j * 2, j * 2 + 2).toInt(16).toByte()
                    }
                    val ph = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
                    ph.putInt(nowSec)
                    ph.putInt(idx * 1000)
                    ph.putInt(bytes.size)
                    ph.putInt(bytes.size)
                    fos.write(ph.array())
                    fos.write(bytes)
                }
            }
            Toast.makeText(this, "已导出 PCAP: ${outFile.absolutePath}", Toast.LENGTH_LONG).show()
            setFeedback("已保存 PCAP：${outFile.name}", "#66BB6A")
        } catch (e: Exception) {
            Toast.makeText(this, "导出失败: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun applyFilter() {
        val filtered = when (currentBandFilter) {
            "2.4G" -> allScannedAps.filter { it.band == "2.4G" }
            "5G" -> allScannedAps.filter { it.band == "5G" }
            else -> allScannedAps
        }
        adapter.submitList(filtered, selectedIndices)
        val c24 = allScannedAps.count { it.band == "2.4G" }
        val c5 = allScannedAps.count { it.band == "5G" }
        tvSummary.text = "显示 ${filtered.size} 个热点（总计 ${allScannedAps.size} | 2.4G: $c24 | 5G: $c5）"
        updateUiLocks()
    }

    private fun appendLog(line: String) {
        tvLog.append(line + "\n")
        scrollLog.post { scrollLog.fullScroll(View.FOCUS_DOWN) }
    }
}
