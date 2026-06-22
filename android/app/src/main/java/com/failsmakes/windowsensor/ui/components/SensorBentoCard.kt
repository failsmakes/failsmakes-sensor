package com.failsmakes.windowsensor.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.failsmakes.windowsensor.model.SensorData
import com.failsmakes.windowsensor.ui.theme.LocalStatusColors
import com.failsmakes.windowsensor.ui.theme.glassBorder
import com.failsmakes.windowsensor.ui.theme.glassSurface
import com.failsmakes.windowsensor.ui.theme.glassTint

/**
 * Bento Grid'in standart sensör kartı. Açık pencere kartları durum
 * rengiyle hafif vurgulanır; kapalı/timeout kartları sönük kalır —
 * bu sayede grid taranırken dikkat doğal olarak açık pencerelere gider.
 */
@Composable
fun SensorBentoCard(
    sensor: SensorData,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalStatusColors.current
    val isOpen = sensor.effectiveStatus() == SensorData.STATUS_OPEN
    val isTimedOut = sensor.isTimedOut()
    val statusColor = if (isOpen) statusColors.open else statusColors.closed

    val emphasis by animateFloatAsState(
        targetValue = if (isOpen) 1f else 0f,
        animationSpec = tween(400),
        label = "emphasis"
    )

    Column(
        modifier = modifier
            .glassSurface(
                shape = MaterialTheme.shapes.medium,
                tint = glassTint(),
                borderColor = if (isOpen) statusColor else glassBorder()
            )
            .background(statusColor.copy(alpha = 0.05f * emphasis))
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isOpen) Icons.Filled.LockOpen else Icons.Filled.Lock,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = sensor.lastSeenLabel(),
                style = MaterialTheme.typography.labelSmall,
                color = if (isTimedOut) statusColors.closed else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = sensor.displayName(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Text(
            text = if (isOpen) "Açık" else "Kapalı",
            style = MaterialTheme.typography.titleLarge,
            color = statusColor
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = "ID: ${sensor.deviceId}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontFamily = FontFamily.Monospace
        )

        Spacer(Modifier.height(12.dp))

        BatteryRow(percent = sensor.batteryPct, voltage = sensor.voltage)
    }
}

@Composable
private fun BatteryRow(percent: Int, voltage: Double) {
    val statusColors = LocalStatusColors.current
    val batteryColor = when {
        percent > 50 -> statusColors.batteryGood
        percent > 20 -> statusColors.batteryMid
        else -> statusColors.batteryLow
    }
    val icon = when {
        percent > 60 -> Icons.Filled.BatteryFull
        percent > 20 -> Icons.Filled.BatteryStd
        else -> Icons.Filled.BatteryAlert
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = "Pil: %$percent, %.2f volt".format(voltage),
            tint = batteryColor,
            modifier = Modifier.size(14.dp)
        )
        Spacer(Modifier.width(6.dp))
        LinearProgressIndicator(
            progress = { percent / 100f },
            modifier = Modifier
                .weight(1f)
                .height(5.dp)
                .clip(MaterialTheme.shapes.extraSmall),
            color = batteryColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
        )
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "%.2fV".format(voltage),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
