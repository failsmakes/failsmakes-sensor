package com.failsmakes.windowsensor.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.failsmakes.windowsensor.ui.theme.LocalStatusColors
import com.failsmakes.windowsensor.ui.theme.glassBorder
import com.failsmakes.windowsensor.ui.theme.glassSurface
import com.failsmakes.windowsensor.ui.theme.glassTint

/**
 * Bento Grid'in hero kutusu — dashboard'un en büyük ve ilk görülen elemanı.
 * Toplam sensör sayısı, açık/kapalı dağılımı ve "nefes alan" canlı durum
 * noktası (signature element) burada birleşir.
 */
@Composable
fun SummaryBentoCard(
    totalCount: Int,
    openCount: Int,
    closedCount: Int,
    modifier: Modifier = Modifier
) {
    val statusColors = LocalStatusColors.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .glassSurface(
                shape = MaterialTheme.shapes.large,
                tint = glassTint(),
                borderColor = glassBorder()
            )
            .padding(24.dp)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BreathingDot(
                    color = if (openCount > 0) statusColors.open else statusColors.closed
                )
                Text(
                    text = "Pencere Durumu",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "$totalCount",
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "sensör izleniyor",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatPill(
                    label = "Açık",
                    value = openCount,
                    color = statusColors.open
                )
                StatPill(
                    label = "Kapalı",
                    value = closedCount,
                    color = statusColors.closed
                )
            }
        }
    }
}

@Composable
private fun StatPill(label: String, value: Int, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .clip(MaterialTheme.shapes.extraLarge)
            .background(color = color.copy(alpha = 0.14f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = "$value $label",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

/** İmza animasyon: durum noktası yavaşça nefes alır gibi büyüyüp küçülür. */
@Composable
private fun BreathingDot(color: Color) {
    val transition = rememberInfiniteTransition(label = "breathing")
    val scale by transition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    Box(
        modifier = Modifier
            .size(12.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(color)
    )
}
