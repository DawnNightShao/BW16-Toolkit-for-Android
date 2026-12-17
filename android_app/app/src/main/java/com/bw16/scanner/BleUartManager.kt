package com.bw16.scanner

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.util.UUID

@SuppressLint("MissingPermission")
class BleUartManager(
    private val context: Context,
    private val onStatusChanged: (Boolean, String) -> Unit,
    private val onLineReceived: (String) -> Unit
) {
    companion object {
        val UART_SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val RX_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        val TX_CHAR_UUID: UUID = UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val TARGET_NAME = "BW16-WiFi-Scan"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val btAdapter: BluetoothAdapter? = btManager.adapter
    private var gatt: BluetoothGatt? = null
    private var rxChar: BluetoothGattCharacteristic? = null
    private var scanning = false
    private val lineBuffer = StringBuilder()

    val isConnected: Boolean
        get() = gatt != null && rxChar != null

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = device.name ?: result.scanRecord?.deviceName ?: ""
            val hasService = result.scanRecord?.serviceUuids?.any { it.uuid == UART_SERVICE_UUID } == true
            if (name == TARGET_NAME || hasService) {
                stopScan()
                postStatus(false, "已找到 $name，正在连接...")
                gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            postStatus(false, "BLE 扫描失败 (code=$errorCode)")
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                postStatus(false, "BLE 已连接，正在发现服务...")
                gatt.requestMtu(247)
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                cleanupGatt()
                postStatus(false, "BLE 已断开")
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                postStatus(false, "服务发现失败")
                disconnect()
                return
            }
            val service = gatt.getService(UART_SERVICE_UUID)
            rxChar = service?.getCharacteristic(RX_CHAR_UUID)
            val txChar = service?.getCharacteristic(TX_CHAR_UUID)

            if (rxChar == null || txChar == null) {
                postStatus(false, "未找到 NUS 串口服务")
                disconnect()
                return
            }

            gatt.setCharacteristicNotification(txChar, true)
            val descriptor = txChar.getDescriptor(CCCD_UUID)
            if (descriptor != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeDescriptor(descriptor, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                } else {
                    @Suppress("DEPRECATION")
                    descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                    @Suppress("DEPRECATION")
                    gatt.writeDescriptor(descriptor)
                }
            } else {
                postStatus(true, "BLE 已就绪 ($TARGET_NAME)")
            }
        }

        override fun onDescriptorWrite(gatt: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                postStatus(true, "BLE 已连接 ($TARGET_NAME)")
            } else {
                postStatus(false, "开启 BLE 通知失败")
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            val data = characteristic.value ?: return
            appendIncoming(String(data, Charsets.UTF_8))
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            appendIncoming(String(value, Charsets.UTF_8))
        }
    }

    private fun appendIncoming(chunk: String) {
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

    fun startConnect() {
        val adapter = btAdapter
        if (adapter == null || !adapter.isEnabled) {
            postStatus(false, "请先打开手机蓝牙")
            return
        }
        disconnect()
        val scanner = adapter.bluetoothLeScanner
        if (scanner == null) {
            postStatus(false, "BLE 扫描器不可用")
            return
        }
        scanning = true
        postStatus(false, "正在搜索 $TARGET_NAME ...")
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        scanner.startScan(null, settings, scanCallback)

        mainHandler.postDelayed({
            if (scanning) {
                stopScan()
                if (!isConnected) {
                    postStatus(false, "未搜索到 $TARGET_NAME")
                }
            }
        }, 12000)
    }

    private fun stopScan() {
        if (!scanning) return
        scanning = false
        btAdapter?.bluetoothLeScanner?.stopScan(scanCallback)
    }

    fun sendCommand(cmd: String): Boolean {
        val g = gatt ?: return false
        val rx = rxChar ?: return false
        val payload = (cmd.trim() + "\n").toByteArray(Charsets.UTF_8)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(rx, payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            rx.value = payload
            @Suppress("DEPRECATION")
            g.writeCharacteristic(rx)
        }
    }

    fun disconnect() {
        stopScan()
        cleanupGatt()
        postStatus(false, "BLE 未连接")
    }

    private fun cleanupGatt() {
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {
        }
        gatt = null
        rxChar = null
        synchronized(lineBuffer) { lineBuffer.clear() }
    }

    private fun postStatus(connected: Boolean, msg: String) {
        mainHandler.post { onStatusChanged(connected, msg) }
    }
}
