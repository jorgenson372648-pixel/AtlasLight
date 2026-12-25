package com.atlaslight.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.BluetoothSearching
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.atlaslight.app.ble.ElkProtocol
import com.atlaslight.app.data.LedDevice
import kotlin.math.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val devices by vm.devices.collectAsState()
    val isScanning by vm.isScanning.collectAsState()
    val status by vm.status.collectAsState()
    val selected by vm.selectedAddress.collectAsState()
    val selectedDevice = devices.find { it.address == selected }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Atlas Light", fontWeight = FontWeight.Bold)
                        Text(
                            status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (isScanning) vm.stopScan() else vm.startScan()
                    }) {
                        Icon(
                            if (isScanning) Icons.Default.Stop else Icons.Outlined.BluetoothSearching,
                            contentDescription = "Scan"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
        ) {
            // Список устройств
            Text(
                "Устройства",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            if (devices.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (isScanning) "Ищем ELK-контроллеры…" else "Нажми иконку Bluetooth для поиска",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(devices) { device ->
                        DeviceChip(
                            device = device,
                            selected = device.address == selected,
                            onClick = {
                                vm.selectDevice(device.address)
                                if (!device.isConnected) vm.connect(device.address)
                            },
                            onLongClick = { vm.disconnect(device.address) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            if (selectedDevice != null) {
                ControlPanel(
                    device = selectedDevice,
                    vm = vm
                )
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Выбери устройство",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceChip(
    device: LedDevice,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val borderColor = when {
        selected -> MaterialTheme.colorScheme.primary
        device.isConnected -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.outline
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor),
        modifier = Modifier
            .width(140.dp)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onClick() },
                    onLongPress = { onLongClick() }
                )
            }
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(
                device.displayName,
                maxLines = 1,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
            Text(
                device.typeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (device.isConnected) Color(0xFF00E5C0)
                            else Color.Gray
                        )
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (device.isConnected) "Онлайн" else "Оффлайн",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

@Composable
private fun ControlPanel(device: LedDevice, vm: MainViewModel) {
    val color by vm.selectedColor.collectAsState()
    val brightness by vm.brightness.collectAsState()
    val speed by vm.effectSpeed.collectAsState()

    Column(Modifier.fillMaxSize()) {
        // Power + brightness
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilledTonalButton(
                onClick = { vm.power(true) },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color(0xFF1B3A2A)
                )
            ) {
                Icon(Icons.Default.PowerSettingsNew, null)
                Spacer(Modifier.width(6.dp))
                Text("Вкл")
            }
            FilledTonalButton(
                onClick = { vm.power(false) },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color(0xFF3A1B1B)
                )
            ) {
                Icon(Icons.Default.PowerOff, null)
                Spacer(Modifier.width(6.dp))
                Text("Выкл")
            }
        }

        Spacer(Modifier.height(20.dp))

        // Color wheel
        Text("Цвет", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        ColorWheel(
            selectedColor = color,
            onColorSelected = { vm.setColor(it) },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .padding(horizontal = 24.dp)
        )

        Spacer(Modifier.height(12.dp))

        // Quick presets
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val presets = listOf(
                Triple(255, 0, 0),
                Triple(0, 255, 0),
                Triple(0, 0, 255),
                Triple(255, 255, 0),
                Triple(0, 255, 255),
                Triple(255, 0, 255),
                Triple(255, 255, 255),
                Triple(255, 120, 0),
            )
            items(presets) { (r, g, b) ->
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(r, g, b))
                        .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                        .clickable { vm.applyPresetColor(r, g, b) }
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // Brightness
        Text("Яркость  ${brightness.toInt()}%", style = MaterialTheme.typography.titleMedium)
        Slider(
            value = brightness,
            onValueChange = { vm.setBrightness(it) },
            valueRange = 1f..100f,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )

        Spacer(Modifier.height(12.dp))

        // Effects
        Text("Эффекты", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ElkProtocol.EFFECT_PRESETS) { preset ->
                FilterChip(
                    selected = device.lastEffect == preset.mode,
                    onClick = { vm.setEffect(preset.mode) },
                    label = { Text(preset.name) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Скорость эффекта  ${speed.toInt()}", style = MaterialTheme.typography.bodyMedium)
        Slider(
            value = speed,
            onValueChange = { vm.setEffectSpeed(it) },
            valueRange = 0f..100f
        )
    }
}

@Composable
fun ColorWheel(
    selectedColor: Color,
    onColorSelected: (Color) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        onColorSelected(colorFromOffset(offset, size.width.toFloat()))
                    }
                    detectDragGestures { change, _ ->
                        change.consume()
                        onColorSelected(colorFromOffset(change.position, size.width.toFloat()))
                    }
                }
        ) {
            val radius = size.minDimension / 2
            val center = Offset(size.width / 2, size.height / 2)

            // HSV wheel
            for (angle in 0 until 360 step 2) {
                val rad = Math.toRadians(angle.toDouble())
                val color = Color.hsv(angle.toFloat(), 1f, 1f)
                drawLine(
                    color = color,
                    start = center,
                    end = Offset(
                        center.x + (radius * cos(rad)).toFloat(),
                        center.y + (radius * sin(rad)).toFloat()
                    ),
                    strokeWidth = 8f
                )
            }

            // Center indicator
            drawCircle(
                color = selectedColor,
                radius = radius * 0.18f,
                center = center
            )
            drawCircle(
                color = Color.White,
                radius = radius * 0.18f,
                center = center,
                style = Stroke(width = 3f)
            )
        }
    }
}

private fun colorFromOffset(offset: Offset, size: Float): Color {
    val center = size / 2
    val dx = offset.x - center
    val dy = offset.y - center
    val angle = (atan2(dy, dx) * 180f / PI.toFloat() + 360f) % 360f
    val dist = sqrt(dx * dx + dy * dy)
    val sat = (dist / (size / 2)).coerceIn(0f, 1f)
    return Color.hsv(angle, sat.coerceAtLeast(0.15f), 1f)
}
