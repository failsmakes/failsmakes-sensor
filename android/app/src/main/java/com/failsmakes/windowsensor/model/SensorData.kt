package com.failsmakes.windowsensor.model

/**
 * Firebase Realtime Database'den gelen sensör verisi.
 * /sensors/{deviceId}/{token}/ düğümüne karşılık gelir.
 */
data class SensorData(
    val deviceId: String = "",
    val deviceName: String = "",      // Cihazın web arayüzünde tanımlanan adı (Firebase'den gelir)
    val status: String = "unknown",   // "open" | "closed" | "unknown"
    val batteryPct: Int = 0,
    val voltage: Double = 0.0,
    val timestamp: Long = 0L,         // Unix timestamp (saniye)
    val lastBoot: Long = 0L,
    val localLabel: String = ""       // Kullanıcının Ayarlar'da girdiği yerel etiket (Firebase'de saklanmaz)
) {
    companion object {
        const val STATUS_OPEN    = "open"
        const val STATUS_CLOSED  = "closed"
        const val STATUS_UNKNOWN = "unknown"

        /** 70 dakika içinde sinyal gelmezse pencere "kapalı" sayılır */
        const val TIMEOUT_MINUTES = 70L
        const val TIMEOUT_MS      = TIMEOUT_MINUTES * 60 * 1000L
    }

    /**
     * Zaman aşımı kontrolü:
     * Eğer son timestamp'ten bu yana 70+ dakika geçtiyse true döner.
     * Bu durumda pencere fiziksel olarak kapanmış ve cihazın gücü kesilmiştir.
     */
    fun isTimedOut(): Boolean {
        if (timestamp == 0L) return true
        val lastSeenMs = timestamp * 1000L   // saniye → milisaniye
        return (System.currentTimeMillis() - lastSeenMs) > TIMEOUT_MS
    }

    /**
     * Gösterilecek etkin durum:
     * Timeout durumunda status "closed" olarak ezilir.
     */
    fun effectiveStatus(): String {
        return if (isTimedOut()) STATUS_CLOSED else status
    }

    /**
     * Görüntülenecek isim önceliği:
     * 1. Kullanıcının Ayarlar'da girdiği yerel etiket (varsa)
     * 2. Cihazın web arayüzünde tanımladığı device_name (Firebase'den gelen)
     * 3. Son çare: deviceId
     */
    fun displayName(): String {
        if (localLabel.isNotBlank()) return localLabel
        if (deviceName.isNotBlank()) return deviceName
        return deviceId
    }

    /**
     * Son görülme metni (insan okunabilir)
     */
    fun lastSeenLabel(): String {
        if (timestamp == 0L) return "Bilinmiyor"
        val diffMs   = System.currentTimeMillis() - (timestamp * 1000L)
        val diffMin  = diffMs / 60_000L
        val diffHour = diffMin / 60L
        return when {
            diffMin < 1    -> "Az önce"
            diffMin < 60   -> "${diffMin}dk önce"
            diffHour < 24  -> "${diffHour}sa önce"
            else           -> "${diffHour / 24}g önce"
        }
    }

    /** Pil durumu etiketi */
    fun batteryLabel(): String = "${batteryPct}% (%.2fV)".format(voltage)
}
