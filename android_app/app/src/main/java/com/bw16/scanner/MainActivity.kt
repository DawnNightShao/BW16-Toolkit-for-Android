package com.bw16.scanner

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MainActivity : AppCompatActivity() {

    private enum class ActiveTransport { NONE, BLE, USB }

    // Drawer & Header
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var rootLayout: LinearLayout
    private lateinit var drawerPanel: LinearLayout
    private lateinit var btnDrawerMenu: MaterialButton
    private lateinit var tvHeaderTitle: TextView
    private lateinit var btnGuide: MaterialButton

    private lateinit var drawerBtnSimple: MaterialButton
    private lateinit var drawerBtnPro: MaterialButton
    private lateinit var drawerBtnScanTab: MaterialButton
    private lateinit var drawerBtnToolsTab: MaterialButton
    private lateinit var drawerBtnGuide: MaterialButton
    private lateinit var drawerTvConn: TextView

    private lateinit var layoutSimpleScanTop: LinearLayout
    private lateinit var layoutSimpleToolsScroll: ScrollView

    private lateinit var layoutProTop: LinearLayout
    private lateinit var layoutProBottom: LinearLayout
    private lateinit var layoutSummaryRow: LinearLayout
    private lateinit var rvAps: RecyclerView

    // Shared Connection & Status Box
    private lateinit var tvStatus: TextView
    private lateinit var tvTaskStatus: TextView
    private lateinit var tvCmdFeedback: TextView
    private lateinit var tvSummary: TextView
    private lateinit var tvLog: TextView
    private lateinit var tvToggleLog: TextView
    private lateinit var scrollLog: ScrollView
    private lateinit var btnBle: MaterialButton
    private lateinit var btnUsb: MaterialButton
    private lateinit var btnDisconnect: MaterialButton
    private lateinit var btnStop: MaterialButton

    // Simple Mode Views
    private lateinit var sBtnScan: MaterialButton
    private lateinit var sBtnDeepScan: MaterialButton
    private lateinit var sTvClearTargets: TextView

    private lateinit var cardDetect: MaterialCardView
    private lateinit var cardMonitor: MaterialCardView
    private lateinit var cardCapture: MaterialCardView
    private lateinit var cardDeauth: MaterialCardView
    private lateinit var cardPortal: MaterialCardView
    private lateinit var cardBeacon: MaterialCardView
    private lateinit var cardBle: MaterialCardView

    private lateinit var sBtnDetect: MaterialButton
    private lateinit var sBtnDetectStop: MaterialButton
    private lateinit var sBtnMonitor: MaterialButton
    private lateinit var sBtnMonitorStop: MaterialButton
    private lateinit var sBtnCapture: MaterialButton
    private lateinit var sBtnCapDump: MaterialButton
    private lateinit var sBtnCaptureStop: MaterialButton
    private lateinit var sBtnDeauth: MaterialButton
    private lateinit var sBtnDeauthStop: MaterialButton
    private lateinit var sBtnPortal: MaterialButton
    private lateinit var sBtnPortalStop: MaterialButton
    private lateinit var sBtnBeacon: MaterialButton
    private lateinit var sBtnBeaconStop: MaterialButton
    private lateinit var sTvBeaconLive: TextView
    private lateinit var sBtnBleSpam: MaterialButton
    private lateinit var sBtnBleStop: MaterialButton

    // Pro Mode Views
    private lateinit var btnScan: MaterialButton
    private lateinit var btnDeepScan: MaterialButton
    private lateinit var switchAuto: MaterialSwitch
    private lateinit var chipGroupBand: ChipGroup
    private lateinit var tvClearTargets: TextView
    private lateinit var etCmd: EditText
    private lateinit var btnSendCmd: MaterialButton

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

    private val allScannedAps = mutableListOf<WifiApItem>()
    private val pendingScanBuffer = mutableListOf<WifiApItem>()
    private val selectedIndices = linkedSetOf<Int>()
    private var activeTransport = ActiveTransport.NONE
    private var currentBandFilter = "ALL"
    private var activeTaskKey: String? = null
    private var activeTaskLabel: String? = null
    private var hasHandshakeData = false
    private var isSimpleMode = true
    private var simpleTabIndex = 0 // 0 = Scan, 1 = Tools

    private var pcapCollecting = false
    private val pcapHexFrames = mutableListOf<String>()

    private lateinit var adapter: WifiApAdapter
    private lateinit var bleManager: BleUartManager
    private lateinit var usbManager: UsbSerialManager

    private val blePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            checkBluetoothEnabledAndPick()
        } else {
            val anyPermanentlyDenied = grants.keys.any { perm ->
                !ActivityCompat.shouldShowRequestPermissionRationale(this, perm)
            }
            if (anyPermanentlyDenied) {
                AlertDialog.Builder(this)
                    .setTitle("需要蓝牙权限")
                    .setMessage("请在系统应用设置中允许「附近设备 / 蓝牙」权限，以便扫描并连接 BW16。")
                    .setPositiveButton("去设置") { _, _ ->
                        startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", packageName, null)
                            )
                        )
                    }
                    .setNegativeButton("取消", null)
                    .show()
            } else {
                Toast.makeText(this, "请授予蓝牙权限后重试", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val enableBtLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (bleManager.isBluetoothEnabled()) {
            showBleDevicePickerDialog()
        } else {
            Toast.makeText(this, "蓝牙未开启，无法扫描设备", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        bindViews()
        setupSystemInsets()
        setupManagers()
        setupListeners()
        applyModeVisibility()
        updateUiLocks()
    }

    private fun setupSystemInsets() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true

        val basePad = (14 * resources.displayMetrics.density).toInt()
        val drawerPad = (16 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(drawerLayout) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            rootLayout.setPadding(
                basePad + bars.left,
                basePad + bars.top,
                basePad + bars.right,
                basePad + bars.bottom
            )
            drawerPanel.setPadding(
                drawerPad + bars.left,
                drawerPad + bars.top,
                drawerPad,
                drawerPad + bars.bottom
            )
            insets
        }
    }

    private fun bindViews() {
        drawerLayout = findViewById(R.id.drawerLayout)
        rootLayout = findViewById(R.id.rootLayout)
        drawerPanel = findViewById(R.id.drawerPanel)
        btnDrawerMenu = findViewById(R.id.btnDrawerMenu)
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle)
        btnGuide = findViewById(R.id.btnGuide)

        drawerBtnSimple = findViewById(R.id.drawerBtnSimple)
        drawerBtnPro = findViewById(R.id.drawerBtnPro)
        drawerBtnScanTab = findViewById(R.id.drawerBtnScanTab)
        drawerBtnToolsTab = findViewById(R.id.drawerBtnToolsTab)
        drawerBtnGuide = findViewById(R.id.drawerBtnGuide)
        drawerTvConn = findViewById(R.id.drawerTvConn)

        layoutSimpleScanTop = findViewById(R.id.layoutSimpleScanTop)
        layoutSimpleToolsScroll = findViewById(R.id.layoutSimpleToolsScroll)

        layoutProTop = findViewById(R.id.layoutProTop)
        layoutProBottom = findViewById(R.id.layoutProBottom)
        layoutSummaryRow = findViewById(R.id.layoutSummaryRow)
        rvAps = findViewById(R.id.rvAps)

        tvStatus = findViewById(R.id.tvStatus)
        tvTaskStatus = findViewById(R.id.tvTaskStatus)
        tvCmdFeedback = findViewById(R.id.tvCmdFeedback)
        tvSummary = findViewById(R.id.tvSummary)
        tvLog = findViewById(R.id.tvLog)
        tvToggleLog = findViewById(R.id.tvToggleLog)
        scrollLog = findViewById(R.id.scrollLog)

        btnBle = findViewById(R.id.btnBle)
        btnUsb = findViewById(R.id.btnUsb)
        btnDisconnect = findViewById(R.id.btnDisconnect)
        btnStop = findViewById(R.id.btnStop)

        sBtnScan = findViewById(R.id.sBtnScan)
        sBtnDeepScan = findViewById(R.id.sBtnDeepScan)
        sTvClearTargets = findViewById(R.id.sTvClearTargets)

        cardDetect = findViewById(R.id.cardDetect)
        cardMonitor = findViewById(R.id.cardMonitor)
        cardCapture = findViewById(R.id.cardCapture)
        cardDeauth = findViewById(R.id.cardDeauth)
        cardPortal = findViewById(R.id.cardPortal)
        cardBeacon = findViewById(R.id.cardBeacon)
        cardBle = findViewById(R.id.cardBle)

        sBtnDetect = findViewById(R.id.sBtnDetect)
        sBtnDetectStop = findViewById(R.id.sBtnDetectStop)
        sBtnMonitor = findViewById(R.id.sBtnMonitor)
        sBtnMonitorStop = findViewById(R.id.sBtnMonitorStop)
        sBtnCapture = findViewById(R.id.sBtnCapture)
        sBtnCapDump = findViewById(R.id.sBtnCapDump)
        sBtnCaptureStop = findViewById(R.id.sBtnCaptureStop)
        sBtnDeauth = findViewById(R.id.sBtnDeauth)
        sBtnDeauthStop = findViewById(R.id.sBtnDeauthStop)
        sBtnPortal = findViewById(R.id.sBtnPortal)
        sBtnPortalStop = findViewById(R.id.sBtnPortalStop)
        sBtnBeacon = findViewById(R.id.sBtnBeacon)
        sBtnBeaconStop = findViewById(R.id.sBtnBeaconStop)
        sTvBeaconLive = findViewById(R.id.sTvBeaconLive)
        sBtnBleSpam = findViewById(R.id.sBtnBleSpam)
        sBtnBleStop = findViewById(R.id.sBtnBleStop)

        btnScan = findViewById(R.id.btnScan)
        btnDeepScan = findViewById(R.id.btnDeepScan)
        switchAuto = findViewById(R.id.switchAuto)
        chipGroupBand = findViewById(R.id.chipGroupBand)
        tvClearTargets = findViewById(R.id.tvClearTargets)
        etCmd = findViewById(R.id.etCmd)
        btnSendCmd = findViewById(R.id.btnSendCmd)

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

        adapter = WifiApAdapter { ap ->
            if (selectedIndices.contains(ap.index)) {
                selectedIndices.remove(ap.index)
            } else {
                selectedIndices.add(ap.index)
            }
            applyFilter()
        }

        rvAps.layoutManager = LinearLayoutManager(this)
        rvAps.adapter = adapter
    }

    private fun setupManagers() {
        bleManager = BleUartManager(
            context = this,
            onStatusChanged = { connected, msg ->
                if (activeTransport == ActiveTransport.BLE || connected) {
                    tvStatus.text = "状态：$msg"
                    drawerTvConn.text = "BW16-Kit：$msg"
                    if (!connected && activeTransport == ActiveTransport.BLE) {
                        activeTransport = ActiveTransport.NONE
                        setActiveTask(null, null)
                        hasHandshakeData = false
                    } else if (connected) {
                        activeTransport = ActiveTransport.BLE
                        setFeedback("已连接 BLE（简单/专业模式共用此连接）", "#16A34A")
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
                    drawerTvConn.text = "BW16-Kit：$msg"
                    if (!connected && activeTransport == ActiveTransport.USB) {
                        activeTransport = ActiveTransport.NONE
                        setActiveTask(null, null)
                        hasHandshakeData = false
                    } else if (connected) {
                        activeTransport = ActiveTransport.USB
                        setFeedback("已连接 USB 串口（简单/专业模式共用此连接）", "#16A34A")
                    }
                    updateUiLocks()
                }
            },
            onLineReceived = ::handleIncomingLine
        )
        usbManager.register()
    }

    private fun setupListeners() {
        btnDrawerMenu.setOnClickListener { drawerLayout.openDrawer(GravityCompat.START) }
        btnGuide.setOnClickListener { showGuideDialog() }

        drawerBtnSimple.setOnClickListener {
            isSimpleMode = true
            applyModeVisibility()
            drawerLayout.closeDrawer(GravityCompat.START)
        }
        drawerBtnPro.setOnClickListener {
            isSimpleMode = false
            applyModeVisibility()
            drawerLayout.closeDrawer(GravityCompat.START)
        }
        drawerBtnScanTab.setOnClickListener {
            isSimpleMode = true
            simpleTabIndex = 0
            applyModeVisibility()
            drawerLayout.closeDrawer(GravityCompat.START)
        }
        drawerBtnToolsTab.setOnClickListener {
            isSimpleMode = true
            simpleTabIndex = 1
            applyModeVisibility()
            drawerLayout.closeDrawer(GravityCompat.START)
        }
        drawerBtnGuide.setOnClickListener {
            drawerLayout.closeDrawer(GravityCompat.START)
            showGuideDialog()
        }

        // Shared Connection Bar
        btnBle.setOnClickListener { ensureBlePermissionsAndPickDevice() }
        btnUsb.setOnClickListener { connectUsb() }
        btnDisconnect.setOnClickListener { disconnectAll() }
        btnStop.setOnClickListener { sendCmd("stop") }

        // Simple Mode Controls

        sBtnScan.setOnClickListener { sendCmd("scan") }
        sBtnDeepScan.setOnClickListener { sendCmd("deepscan") }
        sTvClearTargets.setOnClickListener { clearTargets() }

        sBtnDetect.setOnClickListener { sendCmd("detect all") }
        sBtnDetectStop.setOnClickListener { sendCmd("stop") }
        sBtnMonitor.setOnClickListener { sendCmd("monitor all") }
        sBtnMonitorStop.setOnClickListener { sendCmd("stop") }
        sBtnCapture.setOnClickListener { sendSelectedThen("capture start") }
        sBtnCapDump.setOnClickListener { sendCmd("capture dump") }
        sBtnCaptureStop.setOnClickListener { sendCmd("stop") }
        sBtnDeauth.setOnClickListener { sendSelectedThen("deauth start") }
        sBtnDeauthStop.setOnClickListener { sendCmd("stop") }
        sBtnPortal.setOnClickListener { sendCmd("portal start 1") }
        sBtnPortalStop.setOnClickListener { sendCmd("stop") }
        sBtnBeacon.setOnClickListener { sendCmd("beacon random") }
        sBtnBeaconStop.setOnClickListener { sendCmd("stop") }
        sBtnBleSpam.setOnClickListener { sendCmd("ble spam all") }
        sBtnBleStop.setOnClickListener { sendCmd("ble stop") }

        // Pro Mode Controls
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
        tvClearTargets.setOnClickListener { clearTargets() }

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
            tvToggleLog.text = if (show) "隐藏日志" else "显示日志"
        }
    }

    private fun applyModeVisibility() {
        val showScan = (simpleTabIndex == 0)
        tvHeaderTitle.text = when {
            !isSimpleMode -> "BW16 · 专业模式"
            showScan -> "BW16 · 扫描选热点"
            else -> "BW16 · 无线工具箱"
        }

        drawerBtnSimple.setBackgroundColor(Color.parseColor(if (isSimpleMode) "#ECF0FF" else "#FFFFFF"))
        drawerBtnSimple.setTextColor(Color.parseColor(if (isSimpleMode) "#183055" else "#525866"))
        drawerBtnPro.setBackgroundColor(Color.parseColor(if (!isSimpleMode) "#ECF0FF" else "#FFFFFF"))
        drawerBtnPro.setTextColor(Color.parseColor(if (!isSimpleMode) "#183055" else "#525866"))

        drawerBtnScanTab.setBackgroundColor(Color.parseColor(if (isSimpleMode && showScan) "#ECF0FF" else "#FFFFFF"))
        drawerBtnScanTab.setTextColor(Color.parseColor(if (isSimpleMode && showScan) "#183055" else "#525866"))
        drawerBtnToolsTab.setBackgroundColor(Color.parseColor(if (isSimpleMode && !showScan) "#ECF0FF" else "#FFFFFF"))
        drawerBtnToolsTab.setTextColor(Color.parseColor(if (isSimpleMode && !showScan) "#183055" else "#525866"))

        if (isSimpleMode) {
            layoutProTop.visibility = View.GONE
            layoutProBottom.visibility = View.GONE

            layoutSimpleScanTop.visibility = if (showScan) View.VISIBLE else View.GONE
            layoutSummaryRow.visibility = if (showScan) View.VISIBLE else View.GONE
            rvAps.visibility = if (showScan) View.VISIBLE else View.GONE
            layoutSimpleToolsScroll.visibility = if (showScan) View.GONE else View.VISIBLE
        } else {
            layoutSimpleScanTop.visibility = View.GONE
            layoutSimpleToolsScroll.visibility = View.GONE
            layoutProTop.visibility = View.VISIBLE
            layoutProBottom.visibility = View.VISIBLE
            layoutSummaryRow.visibility = View.VISIBLE
            rvAps.visibility = View.VISIBLE
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        bleManager.disconnect()
        usbManager.unregister()
    }

    private fun connectUsb() {
        if (activeTransport != ActiveTransport.NONE) return
        activeTransport = ActiveTransport.USB
        usbManager.connect()
    }

    private fun clearTargets() {
        selectedIndices.clear()
        applyFilter()
        if (activeTransport != ActiveTransport.NONE) sendCmd("select clear")
    }

    private fun setActiveTask(taskKey: String?, label: String?) {
        activeTaskKey = taskKey
        activeTaskLabel = label

        val cardMap = mapOf(
            "detect" to cardDetect,
            "monitor" to cardMonitor,
            "capture" to cardCapture,
            "deauth" to cardDeauth,
            "portal" to cardPortal,
            "beacon" to cardBeacon,
            "ble" to cardBle
        )
        cardMap.forEach { (key, card) ->
            val running = (taskKey == key)
            card.setCardBackgroundColor(Color.parseColor(if (running) "#F0FDF4" else "#FFFFFF"))
            card.strokeColor = Color.parseColor(if (running) "#16A34A" else "#E2E6EE")
            card.strokeWidth = if (running) 4 else 2
        }

        if (taskKey != "beacon") {
            sTvBeaconLive.visibility = View.GONE
            sTvBeaconLive.text = ""
        }
        updateUiLocks()
    }

    private fun updateUiLocks() {
        val isConn = activeTransport != ActiveTransport.NONE
        val hasTarget = isConn && selectedIndices.isNotEmpty()
        val isRunning = isConn && activeTaskKey != null

        // Shared Connection Bar Locks (prevent re-connecting when already connected)
        btnBle.isEnabled = !isConn
        btnUsb.isEnabled = !isConn
        btnDisconnect.isEnabled = isConn
        btnStop.isEnabled = isRunning

        // Simple Mode Locks
        sBtnScan.isEnabled = isConn
        sBtnDeepScan.isEnabled = isConn
        sBtnDetect.isEnabled = isConn
        sBtnMonitor.isEnabled = isConn
        sBtnPortal.isEnabled = isConn
        sBtnBeacon.isEnabled = isConn
        sBtnBleSpam.isEnabled = isConn
        sBtnCapture.isEnabled = hasTarget
        sBtnDeauth.isEnabled = hasTarget
        sBtnCapDump.isEnabled = isConn && hasHandshakeData

        sBtnDetectStop.isEnabled = isConn && activeTaskKey == "detect"
        sBtnMonitorStop.isEnabled = isConn && activeTaskKey == "monitor"
        sBtnCaptureStop.isEnabled = isConn && activeTaskKey == "capture"
        sBtnDeauthStop.isEnabled = isConn && activeTaskKey == "deauth"
        sBtnPortalStop.isEnabled = isConn && activeTaskKey == "portal"
        sBtnBeaconStop.isEnabled = isConn && activeTaskKey == "beacon"
        sBtnBleStop.isEnabled = isConn && activeTaskKey == "ble"

        // Pro Mode Locks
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

        btnCapture.isEnabled = hasTarget
        btnDeauth.isEnabled = hasTarget
        btnDisassoc.isEnabled = hasTarget
        btnInterfere.isEnabled = hasTarget
        btnBbh.isEnabled = hasTarget
        btnDos.isEnabled = hasTarget
        btnBeaconClone.isEnabled = hasTarget
        btnCapDump.isEnabled = isConn && hasHandshakeData

        val taskStr = activeTaskLabel ?: "空闲 (IDLE)"
        tvTaskStatus.text = "任务：$taskStr  |  已选目标：${selectedIndices.size} 个"
    }

    private fun setFeedback(msg: String, colorHex: String = "#004E9F") {
        tvCmdFeedback.text = msg
        tvCmdFeedback.setTextColor(Color.parseColor(colorHex))
    }

    private fun ensureBlePermissionsAndPickDevice() {
        if (activeTransport != ActiveTransport.NONE) return
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            checkBluetoothEnabledAndPick()
        } else {
            blePermissionLauncher.launch(missing.toTypedArray())
        }
    }

    @SuppressLint("MissingPermission")
    private fun checkBluetoothEnabledAndPick() {
        if (!bleManager.isBluetoothEnabled()) {
            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && !isLocationEnabled()) {
            Toast.makeText(this, "Android 11 及以下请先开启定位/GPS 开关", Toast.LENGTH_LONG).show()
        }
        showBleDevicePickerDialog()
    }

    private fun isLocationEnabled(): Boolean {
        val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return true
        return lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    private fun showBleDevicePickerDialog() {
        val foundMap = linkedMapOf<String, ScannedBleDevice>()
        val displayList = mutableListOf("正在搜索 BW16 设备...\n（请确认 BW16 已上电且已按 RST 启动）")
        val orderedDevices = mutableListOf<ScannedBleDevice>()
        val listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, displayList)

        fun startBleScan() {
            foundMap.clear()
            orderedDevices.clear()
            displayList.clear()
            displayList.add("正在搜索 BW16 设备...\n（请确认 BW16 已上电且已按 RST 启动）")
            listAdapter.notifyDataSetChanged()

            bleManager.startScanForDevices(
                onDeviceFound = { item ->
                    if (!item.isTarget) return@startScanForDevices
                    foundMap[item.address] = item
                    val sorted = foundMap.values.sortedByDescending { it.rssi }
                    orderedDevices.clear()
                    orderedDevices.addAll(sorted)
                    displayList.clear()
                    sorted.forEach { dev ->
                        displayList.add("${dev.name}\n${dev.address}   (${dev.rssi} dBm)")
                    }
                    listAdapter.notifyDataSetChanged()
                },
                onScanError = { err ->
                    Toast.makeText(this, err, Toast.LENGTH_SHORT).show()
                }
            )
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("连接 BW16 蓝牙设备")
            .setAdapter(listAdapter) { d, which ->
                if (which in orderedDevices.indices) {
                    val picked = orderedDevices[which]
                    activeTransport = ActiveTransport.BLE
                    bleManager.connectToDevice(picked.device, picked.name)
                    d.dismiss()
                }
            }
            .setNeutralButton("重新扫描", null)
            .setNegativeButton("取消") { d, _ ->
                bleManager.stopScan()
                d.dismiss()
            }
            .setOnDismissListener {
                bleManager.stopScan()
            }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                startBleScan()
            }
        }
        dialog.show()
        startBleScan()
    }

    private fun showGuideDialog() {
        val guideText = """
            【简单向导操作流程】
            1. 顶部连接：点击「连接蓝牙」选择 BW16-WiFi-Scan（或插上 USB OTG 点「USB 串口」）。连接后简单模式与专业模式共用同一条连接，切换模式无需重连！
            2. 扫描选热点：点击「快速扫 Wi-Fi」或「深度扫描」，点击列表卡片选中目标路由器（再点一次取消）。
            3. 无线工具箱：点击顶部「2. 无线工具箱」或左上角 ☰ 侧栏切换，每张卡片自带独立「停止」按钮。

            【专业模式常用指令】
            • scan / deepscan：快速扫描 / 逐信道深度扫描
            • monitor all / detect all：信道拥堵监视 / 断网帧检测
            • capture start / capture dump：抓取握手包 / 导出 .pcap
            • portal start [1-3]：开启 3 套样式的认证门户测试
            • webui start：开启 BW16-WebUI (密码 1234567890)
            • ble spam all / ble stop：BLE 广播测试与恢复
        """.trimIndent()

        AlertDialog.Builder(this)
            .setTitle("使用教程与指令速查")
            .setMessage(guideText)
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun disconnectAll() {
        bleManager.disconnect()
        usbManager.disconnect()
        activeTransport = ActiveTransport.NONE
        hasHandshakeData = false
        setActiveTask(null, null)
        tvStatus.text = "状态：未连接"
        drawerTvConn.text = "BW16-Kit：未连接"
        setFeedback("已断开连接", "#525866")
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
            setFeedback("已发送：$cmd ...", "#004E9F")
        }
    }

    private fun handleIncomingLine(line: String) {
        appendLog(line)

        if (line.startsWith("[*] Scanning")) {
            pendingScanBuffer.clear()
            setActiveTask("scan", "扫描中")
            tvSummary.text = "正在扫描 2.4G / 5G 热点..."
            setFeedback("正在扫描周边 2.4G / 5G 热点...", "#16A34A")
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
            setActiveTask(null, null)
            applyFilter()
            setFeedback("扫描完成：$line", "#16A34A")
            return
        }

        if (line.startsWith("[MON] ")) {
            setActiveTask("monitor", "信道监视中")
            setFeedback(line, "#004E9F")
            return
        }

        if (line.startsWith("[DETECT] ")) {
            setActiveTask("detect", "攻击帧检测中")
            setFeedback("告警：$line", "#BA1A1A")
            return
        }

        if (line.startsWith("[BEACON] ")) {
            setActiveTask("beacon", "假热点广播中")
            val ch = Regex("CH=(\\d+)").find(line)?.groupValues?.get(1) ?: "?"
            val ssid = Regex("SSID=([^\\s]+)").find(line)?.groupValues?.get(1) ?: ""
            sTvBeaconLive.visibility = View.VISIBLE
            sTvBeaconLive.text = "当前：$ssid (CH $ch)"
            setFeedback("假热点广播中：$ssid (CH $ch)", "#16A34A")
            return
        }

        if (line.startsWith("[CAP] ")) {
            setActiveTask("capture", "握手包抓取中")
            val m1 = line.contains("M1=1")
            val m2 = line.contains("M2=1")
            val m3 = line.contains("M3=1")
            val m4 = line.contains("M4=1")
            hasHandshakeData = m1 || m2 || m3 || m4
            setFeedback(if (m1 && m2) "已捕获 M1+M2！可点击导出 .pcap" else line, "#16A34A")
            updateUiLocks()
            return
        }

        if (line.startsWith("[PORTAL] ") || line.startsWith("[WEBUI] ")) {
            setFeedback(line, "#004E9F")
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
            setFeedback(line.removePrefix("[!] "), "#BA1A1A")
            return
        }

        if (line.startsWith("[*] ")) {
            val msg = line.removePrefix("[*] ")
            setFeedback(msg, "#16A34A")
            when {
                msg.contains("Stopped mode") || msg.contains("Already IDLE") ||
                msg.contains("Web server stopped") || msg.contains("BLE UART advertisement restored") -> {
                    setActiveTask(null, null)
                }
                msg.contains("Monitor started") -> setActiveTask("monitor", "信道监视中")
                msg.contains("detector started") -> setActiveTask("detect", "攻击帧检测中")
                msg.contains("Deauth test started") -> setActiveTask("deauth", "Deauth 测试中")
                msg.contains("Disassoc test started") -> setActiveTask("deauth", "Disassoc 测试中")
                msg.contains("Beacon") && msg.contains("started") -> setActiveTask("beacon", "假热点广播中")
                msg.contains("Channel Interference started") -> setActiveTask("interfere", "信道干扰中")
                msg.contains("Broadcast Blackhole") -> setActiveTask("bbh", "广播黑洞中")
                msg.contains("flood test started") -> setActiveTask("dos", "AP 洪水中")
                msg.contains("Handshake capture started") -> setActiveTask("capture", "握手包抓取中")
                msg.contains("Portal AP started") -> setActiveTask("portal", "Portal 门户运行中")
                msg.contains("WebUI AP started") -> setActiveTask("portal", "WebUI 运行中")
                msg.contains("BLE advertisement test started") -> setActiveTask("ble", "BLE 广播中")
            }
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
                gh.putInt(105)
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
            setFeedback("已保存 PCAP：${outFile.name}", "#16A34A")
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
