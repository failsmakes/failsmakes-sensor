package com.failsmakes.windowsensor.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Bento Grid kartları için ovalleştirilmiş köşe sistemi.
 * Küçük bileşenler 16dp, büyük/hero kartlar 24dp kullanır.
 */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

// Bento grid bileşenlerinde doğrudan referans için
val BentoCornerSmall = 16.dp
val BentoCornerLarge = 24.dp
