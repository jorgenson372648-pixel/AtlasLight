package com.atlaslight.app.ble

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Build
import android.util.Log
import com.atlaslight.app.data.ControllerType
import com.atlaslight.app.data.LedDevice
import com.atlaslight.app.data.detectType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {

    private val tag = "AtlasBle"

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager.adapter
    private val scanner: BluetoothLeScanner? = adapter?.bluetoothLeScanner

    private val _devices = MutableStateFlow<List<LedDevice>>(emptyList())
    val devices: StateFlow<List<LedDevice>> = _devices.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _status = MutableStateFlow("Готов")
    val status: StateFlow<String> = _status.asStateFlow()

    // address -> Gatt
    private val gattMap = ConcurrentHashMap<String, BluetoothGatt>()
    private val writeCharMap = ConcurrentHashMap<String, BluetoothGattCharacteristic>()

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = result.scanRecord?.deviceName ?: device.name ?: return
            val address = device.address

            // Фильтруем только ELK / MELK / LED
            val upper = name.uppercase()
            if (!upper.contains("ELK") && !upper.contains("MELK") &&
                !upper.contains("LED") && !upper.contains("BLEDOM") &&
                !upper.contains("BLEDOB") && !upper.contains("BLEDDM")
            ) return

            _devices.update { list ->
                if (list.any { it.address == address }) list
                else list + LedDevice(
                    address = address,
                    name = name.trim(),
                    type = detectType(name)
                )
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(tag, "Scan failed: $errorCode")
            _isScanning.value = false
            _status.value = "Ошибка сканирования: $errorCode"
        }
    }

    fun startScan() {
        if (adapter == null || !adapter.isEnabled) {
            _status.value = "Bluetooth выключен"
            return
        }
        if (_isScanning.value) return

        _devices.value = emptyList()
        _isScanning.value = true
        _status.value = "Сканирование…"

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        // Сканируем без фильтра — фильтруем в callback
        scanner?.startScan(null, settings, scanCallback)

        // Авто-стоп через 12 секунд
        android.os.Handler(context.mainLooper).postDelayed({
            stopScan()
        }, 12_000)
    }

    fun stopScan() {
        if (!_isScanning.value) return
        try {
            scanner?.stopScan(scanCallback)
        } catch (e: Exception) {
            Log.w(tag, "stopScan error", e)
        }
        _isScanning.value = false
        _status.value = "Найдено устройств: ${_devices.value.size}"
    }

    fun connect(address: String) {
        val device = adapter?.getRemoteDevice(address) ?: run {
            _status.value = "Устройство не найдено"
            return
        }
        _status.value = "Подключение к $address…"
        stopScan()

        val gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, gattCallback)
        }
        gattMap[address] = gatt
    }

    fun disconnect(address: String) {
        gattMap[address]?.let {
            it.disconnect()
            it.close()
        }
        gattMap.remove(address)
        writeCharMap.remove(address)
        updateDevice(address) { it.copy(isConnected = false) }
        _status.value = "Отключено"
    }

    fun disconnectAll() {
        gattMap.keys.toList().forEach { disconnect(it) }
    }

    // ---------- Команды ----------

    fun power(address: String, on: Boolean) {
        val cmd = if (on) ElkProtocol.powerOn() else ElkProtocol.powerOff()
        write(address, cmd)
        updateDevice(address) { it.copy(isOn = on) }
    }

    fun setColor(address: String, r: Int, g: Int, b: Int) {
        write(address, ElkProtocol.setColor(r, g, b))
        updateDevice(address) { it.copy(red = r, green = g, blue = b, isOn = true) }
    }

    fun setBrightness(address: String, level: Int) {
        write(address, ElkProtocol.setBrightness(level))
        // fallback
        write(address, ElkProtocol.setBrightnessAlt(level))
        updateDevice(address) { it.copy(brightness = level) }
    }

    fun setEffect(address: String, mode: Int) {
        write(address, ElkProtocol.setEffect(mode))
        updateDevice(address) { it.copy(lastEffect = mode, isOn = true) }
    }

    fun setEffectSpeed(address: String, speed: Int) {
        write(address, ElkProtocol.setEffectSpeed(speed))
    }

    fun sendRaw(address: String, bytes: ByteArray) {
        write(address, bytes)
    }

    // Групповые команды
    fun powerGroup(addresses: List<String>, on: Boolean) {
        addresses.forEach { power(it, on) }
    }

    fun setColorGroup(addresses: List<String>, r: Int, g: Int, b: Int) {
        addresses.forEach { setColor(it, r, g, b) }
    }

    fun setBrightnessGroup(addresses: List<String>, level: Int) {
        addresses.forEach { setBrightness(it, level) }
    }

    // ---------- Internal ----------

    private fun write(address: String, data: ByteArray) {
        val gatt = gattMap[address]
        val char = writeCharMap[address]
        if (gatt == null || char == null) {
            Log.w(tag, "No write characteristic for $address")
            _status.value = "Нет характеристики записи"
            return
        }
        char.value = data
        char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        val ok = gatt.writeCharacteristic(char)
        Log.d(tag, "Write ${data.toHex()} → $ok")
        if (!ok) _status.value = "Ошибка записи"
    }

    private fun updateDevice(address: String, transform: (LedDevice) -> LedDevice) {
        _devices.update { list ->
            list.map { if (it.address == address) transform(it) else it }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device.address
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.e(tag, "Connection error $status for $address")
                _status.value = "Ошибка подключения: $status"
                gatt.close()
                gattMap.remove(address)
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.i(tag, "Connected $address")
                    _status.value = "Подключено, ищем сервисы…"
                    updateDevice(address) { it.copy(isConnected = true) }
                    // Небольшая задержка перед discovery (важно для ELK)
                    android.os.Handler(context.mainLooper).postDelayed({
                        gatt.discoverServices()
                    }, 600)
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.i(tag, "Disconnected $address")
                    updateDevice(address) { it.copy(isConnected = false) }
                    gatt.close()
                    gattMap.remove(address)
                    writeCharMap.remove(address)
                    _status.value = "Отключено"
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                _status.value = "Ошибка discovery: $status"
                return
            }
            val address = gatt.device.address
            val service = gatt.getService(UUID.fromString(ElkProtocol.SERVICE_UUID))
            if (service == null) {
                // Пробуем найти любую подходящую
                val found = gatt.services.firstOrNull { s ->
                    s.uuid.toString().contains("fff0", ignoreCase = true) ||
                    s.characteristics.any { c ->
                        c.uuid.toString().contains("fff3", ignoreCase = true) ||
                        c.uuid.toString().contains("ffe1", ignoreCase = true)
                    }
                }
                if (found == null) {
                    _status.value = "Сервис FFF0 не найден"
                    Log.e(tag, "Services: ${gatt.services.map { it.uuid }}")
                    return
                }
            }

            val writeChar = service?.getCharacteristic(UUID.fromString(ElkProtocol.WRITE_UUID))
                ?: gatt.services.flatMap { it.characteristics }
                    .firstOrNull {
                        it.uuid.toString().contains("fff3", ignoreCase = true) ||
                        it.uuid.toString().contains("ffe1", ignoreCase = true)
                    }

            if (writeChar == null) {
                _status.value = "Характеристика записи не найдена"
                Log.e(tag, "Chars: ${gatt.services.flatMap { it.characteristics }.map { it.uuid }}")
                return
            }

            writeCharMap[address] = writeChar
            _status.value = "Готово к управлению"

            // Синхронизация времени (необязательно, но полезно)
            val cal = java.util.Calendar.getInstance()
            write(address, ElkProtocol.syncTime(
                cal.get(java.util.Calendar.HOUR_OF_DAY),
                cal.get(java.util.Calendar.MINUTE),
                cal.get(java.util.Calendar.SECOND),
                cal.get(java.util.Calendar.DAY_OF_WEEK)
            ))
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w(tag, "Write failed: $status")
            }
        }
    }

    fun close() {
        stopScan()
        disconnectAll()
    }

    private fun ByteArray.toHex(): String =
        joinToString(" ") { "%02X".format(it) }
}
