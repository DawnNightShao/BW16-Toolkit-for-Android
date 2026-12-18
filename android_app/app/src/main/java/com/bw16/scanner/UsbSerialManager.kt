package com.bw16.scanner

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.hoho.android.usbserial.util.SerialInputOutputManager
import java.io.IOException

class UsbSerialManager(
    private val context: Context,
    private val onStatusChanged: (Boolean, String) -> Unit,
    private val onLineReceived: (String) -> Unit
) : SerialInputOutputManager.Listener {

    companion object {
        const val ACTION_USB_PERMISSION = "com.bw16.scanner.USB_PERMISSION"
        const val BAUD_RATE = 115200
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private var serialPort: UsbSerialPort? = null
    private var ioManager: SerialInputOutputManager? = null
    private val lineBuffer = StringBuilder()
    private var receiverRegistered = false

    val isConnected: Boolean
        get() = serialPort?.isOpen == true

    private val usbPermissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (ACTION_USB_PERMISSION == intent.action) {
                val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                }
                if (granted && device != null) {
                    connectDevice(device)
                } else {
                    postStatus(false, "USB 权限被拒绝")
                }
            }
        }
    }

    fun register() {
        if (receiverRegistered) return
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(usbPermissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(usbPermissionReceiver, filter)
        }
        receiverRegistered = true
    }

    fun unregister() {
        disconnect()
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(usbPermissionReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
    }

    fun connect() {
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
        if (drivers.isEmpty()) {
            postStatus(false, "未检测到 USB 串口设备 (请检查 OTG/Type-C 线)")
            return
        }
        val driver = drivers[0]
        val device = driver.device
        if (!usbManager.hasPermission(device)) {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_MUTABLE
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_IMMUTABLE
            } else {
                0
            }
            val permIntent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
            val pi = PendingIntent.getBroadcast(context, 0, permIntent, flags)
            usbManager.requestPermission(device, pi)
            postStatus(false, "请在弹窗中允许 USB 访问...")
            return
        }
        connectDevice(device)
    }

    private fun connectDevice(device: UsbDevice) {
        disconnect()
        val drivers = UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)
        val driver = drivers.firstOrNull { it.device.deviceId == device.deviceId } ?: run {
            postStatus(false, "找不到匹配的 USB 串口驱动")
            return
        }
        val connection = usbManager.openDevice(driver.device) ?: run {
            postStatus(false, "无法打开 USB 设备")
            return
        }

        try {
            val port = driver.ports[0]
            port.open(connection)
            port.setParameters(BAUD_RATE, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            port.dtr = false
            port.rts = false

            serialPort = port
            ioManager = SerialInputOutputManager(port, this).apply { start() }
            postStatus(true, "USB 已连接 (${driver.device.productName ?: "CH340"} @ $BAUD_RATE)")
        } catch (e: IOException) {
            postStatus(false, "USB 打开失败: ${e.message}")
            disconnect()
        }
    }

    fun sendCommand(cmd: String): Boolean {
        val port = serialPort ?: return false
        return try {
            val bytes = (cmd.trim() + "\r\n").toByteArray(Charsets.UTF_8)
            port.write(bytes, 1000)
            true
        } catch (e: IOException) {
            postStatus(false, "USB 发送失败: ${e.message}")
            disconnect()
            false
        }
    }

    fun disconnect() {
        try {
            ioManager?.listener = null
            ioManager?.stop()
        } catch (_: Exception) {
        }
        ioManager = null
        try {
            serialPort?.close()
        } catch (_: Exception) {
        }
        serialPort = null
        synchronized(lineBuffer) { lineBuffer.clear() }
        postStatus(false, "USB 未连接")
    }

    override fun onNewData(data: ByteArray) {
        val chunk = String(data, Charsets.UTF_8)
        synchronized(lineBuffer) {
            lineBuffer.append(chunk)
            while (true) {
                val idx = lineBuffer.indexOf("\n")
                if (idx < 0) break
                val line = lineBuffer.substring(0, idx).replace("\r", "")
                lineBuffer.delete(0, idx + 1)
                mainHandler.post { onLineReceived(line) }
            }
        }
    }

    override fun onRunError(e: Exception) {
        mainHandler.post {
            postStatus(false, "USB 连接中断: ${e.message}")
            disconnect()
        }
    }

    private fun postStatus(connected: Boolean, msg: String) {
        mainHandler.post { onStatusChanged(connected, msg) }
    }
}
