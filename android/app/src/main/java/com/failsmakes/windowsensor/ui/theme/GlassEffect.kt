package com.failsmakes.windowsensor.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Hafif buzlu cam (glassmorphism) hissi veren katmanlı yüzey.
 * Gerçek blur (Android 12+ RenderEffect) yerine, tüm API seviyelerinde
 * tutarlı görünen yarı saydam katman + ince kenarlık + üstten-alta
 * parlaklık geçişi kombinasyonu kullanılır — bu yaklaşım performans
 * sorunu yaratmaz ve minSdk 24 ile uyumludur.
 */
fun Modifier.glassSurface(
    shape: Shape,
    tint: Color,
    borderColor: Color
): Modifier = this
    .clip(shape)
    .background(
        brush = Brush.verticalGradient(
            colors = listOf(
                tint.copy(alpha = 0.92f),
                tint.copy(alpha = 0.78f)
            )
        )
    )
    .border(
        width = 1.dp,
        color = borderColor.copy(alpha = 0.35f),
        shape = shape
    )

/** MaterialTheme.colorScheme.surfaceContainer üzerinden cam efekti — kısayol */
@Composable
@ReadOnlyComposable
fun glassTint(): Color = MaterialTheme.colorScheme.surfaceContainer

@Composable
@ReadOnlyComposable
fun glassBorder(): Color = MaterialTheme.colorScheme.outline
