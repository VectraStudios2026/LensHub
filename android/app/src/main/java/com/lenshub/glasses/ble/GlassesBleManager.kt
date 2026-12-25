package com.lenshub.glasses.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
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
 * Manages:
 * 1) Detection of already-paired Bluetooth Classic glasses (M08T_F2B7) + battery level reading.
 * 2) BLE scanning, GATT connection, auto-subscribing to vendor NOTIFY characteristics,
 *    parsing Wi-Fi Direct IP announcements, and writing commands (with auto-characteristic fallback).
 */
class GlassesBleManager(private val context: Context) {

    companion object {
        val BATTERY_SERVICE_UUID: UUID = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb")
        val BATTERY_LEVEL_CHAR_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private val IP_REGEX = Regex("\\b(192\\.168\\.\\d{1,3}\\.\\d{1,3}|10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})\\b")
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager?.adapter
    private var gatt: BluetoothGatt? = null
    private var autoWriteChar: BluetoothGattCharacteristic? = null

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanResults = MutableStateFlow<List<BleScanItem>>(emptyList())
    val scanResults: StateFlow<List<BleScanItem>> = _scanResults.asStateFlow()

    private val _discoveredServices = MutableStateFlow<List<String>>(emptyList())
    val discoveredServices: StateFlow<List<String>> = _discoveredServices.asStateFlow()

    private val _discoveredWifiIp = MutableStateFlow<String?>(null)
    val discoveredWifiIp: StateFlow<String?> = _discoveredWifiIp.asStateFlow()

    private val _connectionLog = MutableStateFlow<List<String>>(listOf("Bluetooth Manager ready"))
    val connectionLog: StateFlow<List<String>> = _connectionLog.asStateFlow()

    var onBatteryUpdated: ((Int) -> Unit)? = null
    var onConnectionChanged: ((Boolean, String, String) -> Unit)? = null

    /**
     * Checks Android's already-paired/bonded Bluetooth devices for M08T / Lens / Cyan glasses
     * so LensHub immediately recognizes glasses already connected in phone Bluetooth settings.
     */
    @SuppressLint("MissingPermission")
    fun detectPairedGlasses(): BluetoothDevice? {
        return try {
            val bonded = adapter?.bondedDevices ?: return null
            val match = bonded.firstOrNull { dev ->
                val n = dev.name ?: ""
                n.contains("M08T", ignoreCase = true) ||
                    n.contains("Lens", ignoreCase = true) ||
                    n.contains("Cyan", ignoreCase = true) ||
                    n.contains("Glass", ignoreCase = true)
            }
            if (match != null) {
                val name = match.name ?: "M08T Glasses"
                log("Detected paired glasses: $name (${match.address})")
                onConnectionChanged?.invoke(true, name, match.address)
                readBluetoothClassicBattery(match)?.let { pct ->
                    onBatteryUpdated?.invoke(pct)
                    log("Read Bluetooth battery: $pct%")
                }
            }
            match
        } catch (e: SecurityException) {
            log("Grant Bluetooth Connect permission to auto-detect M08T")
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun readBluetoothClassicBattery(device: BluetoothDevice): Int? {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val level = method.invoke(device) as? Int
            if (level != null && level in 0..100) level else null
        } catch (_: Exception) {
            null
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: "Unnamed BLE"
            val item = BleScanItem(name = name, address = device.address, rssi = result.rssi)
            val current = _scanResults.value.toMutableList()
            val idx = current.indexOfFirst { it.address == item.address }
            if (idx >= 0) current[idx] = item else current.add(item)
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
                log("BLE connected to $name ($addr) — discovering GATT services...")
                onConnectionChanged?.invoke(true, name, addr)
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                autoWriteChar = null
                log("BLE disconnected from $name")
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val summary = mutableListOf<String>()
                var fallbackWrite: BluetoothGattCharacteristic? = null

                for (svc in gatt.services) {
                    val svcShort = svc.uuid.toString().lowercase()
                    val isStandard = svcShort.startsWith("00001800") || svcShort.startsWith("00001801")
                    val charList = svc.characteristics.joinToString(", ") { it.uuid.toString().take(8) }
                    summary.add("${svc.uuid} -> [$charList]")

                    for (ch in svc.characteristics) {
                        val props = ch.properties
                        val canWrite = (props and BluetoothGattCharacteristic.PROPERTY_WRITE) != 0 ||
                            (props and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
                        if (!isStandard && canWrite && fallbackWrite == null) {
                            fallbackWrite = ch
                        }
                        // Subscribe to vendor notifications so we capture M08T responses & Wi-Fi IP
                        if (!isStandard && ((props and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0)) {
                            enableNotifications(gatt, ch)
                        }
                    }
                }
                autoWriteChar = fallbackWrite
                _discoveredServices.value = summary
                log("Discovered ${gatt.services.size} GATT services${if (fallbackWrite != null) " (auto-write: ${fallbackWrite.uuid.toString().take(8)})" else ""}")

                val batteryChar = gatt.getService(BATTERY_SERVICE_UUID)
                    ?.getCharacteristic(BATTERY_LEVEL_CHAR_UUID)
                if (batteryChar != null) {
                    gatt.readCharacteristic(batteryChar)
                }
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            handleNotifyBytes(characteristic.uuid.toString().take(8), characteristic.value ?: return)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleNotifyBytes(characteristic.uuid.toString().take(8), value)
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
                    log("GATT Battery: $level%")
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
                    log("GATT Battery: $level%")
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun enableNotifications(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic) {
        try {
            gatt.setCharacteristicNotification(ch, true)
            val cccd = ch.getDescriptor(CCCD_UUID) ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        } catch (_: Exception) {
        }
    }

    private fun handleNotifyBytes(charShort: String, bytes: ByteArray) {
        val hex = bytes.joinToString(" ") { "%02X".format(it) }
        val ascii = String(bytes, Charsets.UTF_8)
        val ipMatch = IP_REGEX.find(ascii)?.value
        if (ipMatch != null) {
            _discoveredWifiIp.value = ipMatch
            log("Glasses announced Wi-Fi IP: $ipMatch")
        } else {
            log("BLE RX [$charShort]: ${hex.take(36)}")
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner
        if (scanner == null) {
            log("Bluetooth LE scanner unavailable")
            return
        }
        _scanResults.value = emptyList()
        _isScanning.value = true
        log("Scanning for M08T / AI Glasses...")
        try {
            scanner.startScan(scanCallback)
        } catch (e: SecurityException) {
            _isScanning.value = false
            log("Missing BLUETOOTH_SCAN permission")
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        if (!_isScanning.value) return
        _isScanning.value = false
        try {
            adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        stopScan()
        val device: BluetoothDevice = adapter?.getRemoteDevice(address) ?: run {
            log("Could not resolve device $address")
            return
        }
        try {
            gatt?.close()
            gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
            log("Connecting BLE GATT to $address...")
        } catch (e: SecurityException) {
            log("Missing BLUETOOTH_CONNECT permission")
        }
    }

    @SuppressLint("MissingPermission")
    fun autoConnectPairedGlasses() {
        val paired = detectPairedGlasses()
        if (paired != null) {
            connect(paired.address)
        } else {
            startScan()
        }
    }

    @SuppressLint("MissingPermission")
    fun disconnect() {
        try {
            gatt?.disconnect()
            gatt?.close()
            gatt = null
            autoWriteChar = null
            log("Disconnected BLE GATT")
        } catch (_: Exception) {
        }
    }

    @SuppressLint("MissingPermission")
    fun sendHexCommand(config: BleProtocolConfig, hexString: String, label: String): Boolean {
        val activeGatt = gatt
        val bytes = parseHex(hexString)
        if (bytes.isEmpty()) return false
        if (activeGatt == null) {
            log("BLE GATT not connected yet for $label — tap Pair BLE to link control channel")
            return false
        }
        return try {
            val configuredChar = try {
                activeGatt.getService(UUID.fromString(config.commandServiceUuid))
                    ?.getCharacteristic(UUID.fromString(config.commandCharUuid))
            } catch (_: Exception) {
                null
            }
            val char = configuredChar ?: autoWriteChar
            if (char == null) {
                log("No writable GATT characteristic found for $label")
                false
            } else {
                val writeType = if ((char.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    activeGatt.writeCharacteristic(char, bytes, writeType)
                } else {
                    @Suppress("DEPRECATION")
                    char.value = bytes
                    @Suppress("DEPRECATION")
                    activeGatt.writeCharacteristic(char)
                }
                log("Sent $label ($hexString) -> ${char.uuid.toString().take(8)}")
                true
            }
        } catch (e: Exception) {
            log("BLE write error: ${e.message}")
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
