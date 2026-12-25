package com.lenshub.glasses.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import com.lenshub.glasses.model.BleProtocolConfig
import com.lenshub.glasses.model.BleScanItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Manages real Android BLE scanning, GATT connection, standard Battery Service reading,
 * GATT service inspection, and customizable command writes for M08T / HeyCyan AI Glasses.
 */
class GlassesBleManager(private val context: Context) {

    companion object {
        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_CHAR_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private var gatt: BluetoothGatt? = null

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanResults = MutableStateFlow<List<BleScanItem>>(emptyList())
    val scanResults: StateFlow<List<BleScanItem>> = _scanResults.asStateFlow()

    private val _discoveredServices = MutableStateFlow<List<String>>(emptyList())
    val discoveredServices: StateFlow<List<String>> = _discoveredServices.asStateFlow()

    private val _connectionLog = MutableStateFlow<List<String>>(listOf("BLE Manager ready"))
    val connectionLog: StateFlow<List<String>> = _connectionLog.asStateFlow()

    var onBatteryUpdated: ((Int) -> Unit)? = null
    var onConnectionChanged: ((Boolean, String, String) -> Unit)? = null

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: "Unnamed BLE"
            val item = BleScanItem(name = name, address = device.address, rssi = result.rssi)
            val current = _scanResults.value.toMutableList()
            val idx = current.indexOfFirst { it.address == item.address }
            if (idx >= 0) current[idx] = item else current.add(item)
            // Prioritize M08T / Lens / Cyan glasses at top
            _scanResults.value = current.sortedWith(
                compareByDescending<BleScanItem> {
                    it.name.contains("M08T", ignoreCase = true) ||
                        it.name.contains("Lens", ignoreCase = true) ||
                        it.name.contains("Cyan", ignoreCase = true)
                }.thenByDescending { it.rssi }
            )
        }

        override fun onScanFailed(errorCode: Int) {
            _isScanning.value = false
            log("BLE scan failed (code=$errorCode)")
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val name = gatt.device.name ?: "M08T Glasses"
            val addr = gatt.device.address
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                log("Connected to $name ($addr) — discovering GATT services...")
                onConnectionChanged?.invoke(true, name, addr)
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                log("Disconnected from $name")
                onConnectionChanged?.invoke(false, name, addr)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val summary = gatt.services.map { svc ->
                    val chars = svc.characteristics.joinToString(", ") { it.uuid.toString().take(8) }
                    "${svc.uuid} -> [$chars]"
                }
                _discoveredServices.value = summary
                log("Discovered ${gatt.services.size} GATT services")
                val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                    ?.getCharacteristic(BATTERY_LEVEL_CHAR_UUID)
                if (batteryChar != null) {
                    gatt.readCharacteristic(batteryChar)
                }
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == BATTERY_LEVEL_CHAR_UUID) {
                val level = characteristic.value?.firstOrNull()?.toInt()?.and(0xFF)
                if (level != null) {
                    onBatteryUpdated?.invoke(level)
                    log("Battery level read: $level%")
                }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS && characteristic.uuid == BATTERY_LEVEL_CHAR_UUID) {
                val level = value.firstOrNull()?.toInt()?.and(0xFF)
                if (level != null) {
                    onBatteryUpdated?.invoke(level)
                    log("Battery level read: $level%")
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            log("Bluetooth LE scanner unavailable on this device")
            return
        }
        _scanResults.value = emptyList()
        _isScanning.value = true
        log("Scanning for M08T / AI Glasses over BLE...")
        try {
            scanner.startScan(scanCallback)
        } catch (e: SecurityException) {
            _isScanning.value = false
            log("Missing BLUETOOTH_SCAN permission: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!_isScanning.value) return
        _isScanning.value = false
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
            log("Stopped BLE scan")
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        stopScan()
        val device: BluetoothDevice = adapter?.getRemoteDevice(address) ?: run {
            log("Could not resolve Bluetooth device $address")
            return
        }
        try {
            gatt?.close()
            gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            log("Connecting to $address...")
        } catch (e: SecurityException) {
            log("Missing BLUETOOTH_CONNECT permission: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        try {
            gatt?.disconnect()
            gatt?.close()
            gatt = null
            log("Disconnected BLE GATT session")
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    fun sendHexCommand(config: BleProtocolConfig, hexString: String, label: String): Boolean {
        val activeGatt = gatt
        val bytes = parseHex(hexString)
        if (bytes.isEmpty()) {
            log("Invalid hex command for $label: $hexString")
            return false
        }
        if (activeGatt == null) {
            log("[Demo/Offline] Queued $label command: $hexString")
            return false
        }
        return try {
            val service = activeGatt.getService(UUID.fromString(config.commandServiceUuid))
            val char = service?.getCharacteristic(UUID.fromString(config.commandCharUuid))
            if (char == null) {
                log("GATT characteristic not found for $label. Check BLE Protocol Mapper in Settings.")
                false
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activeGatt.writeCharacteristic(
                        char,
                        bytes,
                        BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                    )
                } else {
                    @Suppress("DEPRECATION")
                    char.value = bytes
                    @Suppress("DEPRECATION")
                    activeGatt.writeCharacteristic(char)
                }
                log("Sent $label ($hexString) over BLE GATT")
                true
            }
        } catch (e: Exception) {
            log("BLE write error for $label: ${e.message}")
            false
        }
    }

    private fun log(msg: String) {
        _connectionLog.value = (listOf(msg) + _connectionLog.value).take(25)
    }

    fun parseHex(hex: String): ByteArray {
        val tokens = hex.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return try {
            ByteArray(tokens.size) { i -> tokens[i].toInt(16).toByte() }
        } catch (_: NumberFormatException) {
            ByteArray(0)
        }
    }
}
