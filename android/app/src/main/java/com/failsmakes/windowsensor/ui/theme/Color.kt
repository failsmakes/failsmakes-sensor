package com.failsmakes.windowsensor.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * FailsMakes Pencere Sensörü — Material 3 Renk Token Sistemi
 *
 * Palet kimliği: "Sakin Cam" — pencere/hava temasıyla uyumlu, doygunluğu
 * düşürülmüş adaçayı-teal birincil renk. Jenerik mor/indigo M3 demo
 * paletlerinden kasıtlı olarak uzak duruldu.
 *
 * Durum renkleri (açık/kapalı) Material rolüne değil, kendi semantic
 * token'larına bağlanır — bunlar tema değişse de anlamını korur.
 */

// ── Işık Modu — Primary (Sage Teal) ──────────────────────────────
val LightPrimary           = Color(0xFF4D6A5E)
val LightOnPrimary         = Color(0xFFFFFFFF)
val LightPrimaryContainer  = Color(0xFFCFE9DA)
val LightOnPrimaryContainer = Color(0xFF0A2018)

// ── Işık Modu — Secondary (Warm Sand) ────────────────────────────
val LightSecondary           = Color(0xFF8A7355)
val LightOnSecondary         = Color(0xFFFFFFFF)
val LightSecondaryContainer  = Color(0xFFF0E2C9)
val LightOnSecondaryContainer = Color(0xFF2C2009)

// ── Işık Modu — Tertiary (Dusty Blue, açık göstergesi için) ──────
val LightTertiary           = Color(0xFF4C6478)
val LightOnTertiary         = Color(0xFFFFFFFF)
val LightTertiaryContainer  = Color(0xFFD3E4F7)
val LightOnTertiaryContainer = Color(0xFF071E2D)

// ── Işık Modu — Surface roller ────────────────────────────────────
val LightBackground       = Color(0xFFF7F9F5)
val LightOnBackground     = Color(0xFF1A1C1A)
val LightSurface          = Color(0xFFF7F9F5)
val LightOnSurface        = Color(0xFF1A1C1A)
val LightSurfaceVariant   = Color(0xFFDFE4DD)
val LightOnSurfaceVariant = Color(0xFF434842)
val LightOutline          = Color(0xFF737970)
val LightSurfaceContainer       = Color(0xFFEDEFE9)
val LightSurfaceContainerHigh   = Color(0xFFE7E9E3)
val LightSurfaceContainerHighest = Color(0xFFE1E4DD)
val LightSurfaceContainerLow    = Color(0xFFF1F3ED)

val LightError           = Color(0xFFBA1A1A)
val LightOnError         = Color(0xFFFFFFFF)
val LightErrorContainer  = Color(0xFFFFDAD6)
val LightOnErrorContainer = Color(0xFF410002)

// ── Karanlık Mod — Primary ────────────────────────────────────────
// Saf siyah yerine derin gece-yeşili/lacivert taban kullanılır.
val DarkPrimary           = Color(0xFFB3CCBE)
val DarkOnPrimary         = Color(0xFF1F362B)
val DarkPrimaryContainer  = Color(0xFF354F41)
val DarkOnPrimaryContainer = Color(0xFFCFE9DA)

val DarkSecondary           = Color(0xFFD9C6A4)
val DarkOnSecondary         = Color(0xFF3D2F16)
val DarkSecondaryContainer  = Color(0xFF54452A)
val DarkOnSecondaryContainer = Color(0xFFF0E2C9)

val DarkTertiary           = Color(0xFFB3CAE0)
val DarkOnTertiary         = Color(0xFF1D3548)
val DarkTertiaryContainer  = Color(0xFF344C60)
val DarkOnTertiaryContainer = Color(0xFFD3E4F7)

// Derin gece-mavisi/gri taban — #000000 değil
val DarkBackground       = Color(0xFF12151A)
val DarkOnBackground     = Color(0xFFE2E3DE)
val DarkSurface          = Color(0xFF12151A)
val DarkOnSurface        = Color(0xFFE2E3DE)
val DarkSurfaceVariant   = Color(0xFF434842)
val DarkOnSurfaceVariant = Color(0xFFC3C8C0)
val DarkOutline          = Color(0xFF8D938A)
val DarkSurfaceContainer       = Color(0xFF1D2024)
val DarkSurfaceContainerHigh   = Color(0xFF272A2F)
val DarkSurfaceContainerHighest = Color(0xFF32353A)
val DarkSurfaceContainerLow    = Color(0xFF181B1F)

val DarkError           = Color(0xFFFFB4AB)
val DarkOnError         = Color(0xFF690005)
val DarkErrorContainer  = Color(0xFF93000A)
val DarkOnErrorContainer = Color(0xFFFFDAD6)

// ── Semantic durum renkleri (tema bağımsız sabitler) ──────────────
// Bunlar Material rolüne değil pencere durumuna bağlıdır; light/dark'ta
// hafif tonlanır ama anlamlarını her zaman korurlar.
val StatusOpenLight   = Color(0xFF3F7D5C)   // pencere açık — yeşil
val StatusOpenDark    = Color(0xFF8FD6AD)
val StatusClosedLight = Color(0xFFB6532E)   // pencere kapalı — terracotta (alarm kırmızısı değil)
val StatusClosedDark  = Color(0xFFFFB59C)

val BatteryGoodLight = Color(0xFF3F7D5C)
val BatteryGoodDark  = Color(0xFF8FD6AD)
val BatteryMidLight  = Color(0xFFA8821E)
val BatteryMidDark   = Color(0xFFE3C16A)
val BatteryLowLight  = Color(0xFFB6532E)
val BatteryLowDark   = Color(0xFFFFB59C)
