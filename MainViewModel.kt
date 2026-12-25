package com.atlaslight.app.ui

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.atlaslight.app.ble.BleManager
import com.atlaslight.app.ble.ElkProtocol
import com.atlaslight.app.data.LedDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {

    val ble = BleManager(app)

    val devices = ble.devices
    val isScanning = ble.isScanning
    val status = ble.status

    private val _selectedAddress = MutableStateFlow<String?>(null)
    val selectedAddress: StateFlow<String?> = _selectedAddress.asStateFlow()

    private val _selectedColor = MutableStateFlow(Color(1f, 0f, 0f))
    val selectedColor: StateFlow<Color> = _selectedColor.asStateFlow()

    private val _brightness = MutableStateFlow(100f)
    val brightness: StateFlow<Float> = _brightness.asStateFlow()

    private val _effectSpeed = MutableStateFlow(50f)
    val effectSpeed: StateFlow<Float> = _effectSpeed.asStateFlow()

    fun selectDevice(address: String?) {
        _selectedAddress.value = address
    }

    fun startScan() = ble.startScan()
    fun stopScan() = ble.stopScan()

    fun connect(address: String) = ble.connect(address)
    fun disconnect(address: String) = ble.disconnect(address)

    fun power(on: Boolean) {
        val addr = _selectedAddress.value ?: return
        ble.power(addr, on)
    }

    fun setColor(color: Color) {
        _selectedColor.value = color
        val addr = _selectedAddress.value ?: return
        val r = (color.red * 255).toInt()
        val g = (color.green * 255).toInt()
        val b = (color.blue * 255).toInt()
        ble.setColor(addr, r, g, b)
    }

    fun setBrightness(value: Float) {
        _brightness.value = value
        val addr = _selectedAddress.value ?: return
        ble.setBrightness(addr, value.toInt())
    }

    fun setEffect(mode: Int) {
        val addr = _selectedAddress.value ?: return
        ble.setEffect(addr, mode)
    }

    fun setEffectSpeed(value: Float) {
        _effectSpeed.value = value
        val addr = _selectedAddress.value ?: return
        ble.setEffectSpeed(addr, value.toInt())
    }

    fun applyPresetColor(r: Int, g: Int, b: Int) {
        val c = Color(r / 255f, g / 255f, b / 255f)
        setColor(c)
    }

    override fun onCleared() {
        ble.close()
        super.onCleared()
    }
}
