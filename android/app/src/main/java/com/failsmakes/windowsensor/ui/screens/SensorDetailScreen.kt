package com.failsmakes.windowsensor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.failsmakes.windowsensor.model.SensorData
import com.failsmakes.windowsensor.repository.SensorRegistry
import com.failsmakes.windowsensor.repository.SensorRepository
import com.failsmakes.windowsensor.ui.theme.LocalStatusColors
import com.failsmakes.windowsensor.ui.theme.glassBorder
import com.failsmakes.windowsensor.ui.theme.glassSurface
import com.failsmakes.windowsensor.ui.theme.glassTint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SensorDetailScreen(
    deviceId: String,
    onBack: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repository = remember { SensorRepository() }
    val registered = remember(deviceId) {
        SensorRegistry.getAll(context).find { it.deviceId == deviceId }
    }

    var sensor by remember { mutableStateOf<SensorData?>(null) }

    LaunchedEffect(registered) {
        registered?.let { reg ->
            repository.observeSensor(reg).collect { data ->
                if (data != null) sensor = data
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(sensor?.displayName() ?: registered?.displayName() ?: deviceId)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (registered == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("Sensör bulunamadı", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        val currentSensor = sensor
        if (currentSensor == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
            return@Scaffold
        }

        SensorDetailContent(
            sensor = currentSensor,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }
}

@Composable
private fun SensorDetailContent(sensor: SensorData, modifier: Modifier = Modifier) {
    val statusColors = LocalStatusColors.current
    val isOpen = sensor.effectiveStatus() == SensorData.STATUS_OPEN
    val statusColor = if (isOpen) statusColors.open else statusColors.closed
    val dateFormat = remember { SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale("tr")) }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Hero durum kartı
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassSurface(
                    shape = MaterialTheme.shapes.large,
                    tint = glassTint(),
                    borderColor = statusColor
                )
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isOpen) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(40.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = if (isOpen) "Açık" else "Kapalı",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 32.sp),
                color = statusColor
            )

            if (sensor.isTimedOut()) {
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .clip(MaterialTheme.shapes.extraLarge)
                        .background(statusColors.closed.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = statusColors.closed,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        "70+ dakika sinyal yok — fiziksel kapalı",
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColors.closed
                    )
                }
            }
        }

        // Detay bilgi kartı
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .glassSurface(
                    shape = MaterialTheme.shapes.medium,
                    tint = glassTint(),
                    borderColor = glassBorder()
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            DetailRow(
                label = "Cihaz ID",
                value = if (sensor.deviceName.isNotBlank())
                    "${sensor.deviceId}  (${sensor.deviceName})"
                else sensor.deviceId,
                monospace = true
            )

            val tsMs = sensor.timestamp * 1000L
            DetailRow(
                label = "Son Bağlantı",
                value = if (tsMs > 0) dateFormat.format(Date(tsMs)) else "Bilinmiyor",
                caption = sensor.lastSeenLabel()
            )

            Column {
                Text(
                    "Pil Durumu",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val batteryColor = when {
                        sensor.batteryPct > 50 -> statusColors.batteryGood
                        sensor.batteryPct > 20 -> statusColors.batteryMid
                        else -> statusColors.batteryLow
                    }
                    LinearProgressIndicator(
                        progress = { sensor.batteryPct / 100f },
                        modifier = Modifier
                            .weight(1f)
                            .height(8.dp)
                            .clip(MaterialTheme.shapes.extraSmall),
                        color = batteryColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "${sensor.batteryPct}%",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            DetailRow(
                label = "Voltaj",
                value = "%.2fV".format(sensor.voltage),
                monospace = true
            )
        }
    }
}

@Composable
private fun DetailRow(
    label: String,
    value: String,
    caption: String? = null,
    monospace: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(horizontalAlignment = Alignment.End) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontFamily = if (monospace) FontFamily.Monospace else FontFamily.Default
            )
            if (caption != null) {
                Text(
                    caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
