package com.atlaslight.app.data

import java.util.UUID

enum class ControllerType {
    BLEDOB,
    BLEDDM,
    BLEDOM,
    UNKNOWN
}

data class LedDevice(
    val address: String,
    val name: String,
    val type: ControllerType = ControllerType.UNKNOWN,
    val isConnected: Boolean = false,
    val isOn: Boolean = false,
    val red: Int = 255,
    val green: Int = 0,
    val blue: Int = 0,
    val brightness: Int = 100,
    val lastEffect: Int = -1
) {
    val displayName: String
        get() = name.ifBlank { address }

    val typeLabel: String
        get() = when (type) {
            ControllerType.BLEDOB -> "BLEDOB"
            ControllerType.BLEDDM -> "BLEDDM"
            ControllerType.BLEDOM -> "BLEDOM"
            ControllerType.UNKNOWN -> "ELK"
        }
}

fun detectType(name: String): ControllerType {
    val n = name.uppercase()
    return when {
        n.contains("BLEDOB") -> ControllerType.BLEDOB
        n.contains("BLEDDM") -> ControllerType.BLEDDM
        n.contains("BLEDOM") -> ControllerType.BLEDOM
        n.startsWith("ELK") || n.startsWith("MELK") -> ControllerType.BLEDOM
        else -> ControllerType.UNKNOWN
    }
}

data class DeviceGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val deviceAddresses: List<String>
)
