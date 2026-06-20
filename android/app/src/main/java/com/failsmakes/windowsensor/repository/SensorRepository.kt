package com.failsmakes.windowsensor.repository

import com.failsmakes.windowsensor.model.RegisteredSensor
import com.failsmakes.windowsensor.model.SensorData
import com.google.firebase.database.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine

/**
 * Firebase Realtime Database'den sensör verilerini çeken repository.
 *
 * Path yapısı: /sensors/{deviceId}/{token}/...
 * Token, kullanıcının cihaza özel girdiği güvenlik anahtarıdır ve path'in
 * bir parçası olduğu için, hangi cihazların izleneceği yalnızca kullanıcının
 * kayıtlı sensör listesinden (deviceId + token çiftleri) bilinebilir.
 */
class SensorRepository {

    private val rootRef: DatabaseReference =
        FirebaseDatabase.getInstance().reference.child("sensors")

    /**
     * Kayıtlı sensör listesindeki her biri için ayrı bir dinleyici açar,
     * sonuçları birleştirip tek bir liste olarak yayınlar.
     * Sensör listesi boşsa boş liste yayınlar.
     */
    fun observeRegisteredSensors(registered: List<RegisteredSensor>): Flow<List<SensorData>> {
        if (registered.isEmpty()) {
            return callbackFlow {
                trySend(emptyList())
                awaitClose { }
            }
        }

        val flows = registered.map { reg -> observeSensor(reg) }

        return combine(flows) { results ->
            results.filterNotNull().sortedWith(compareBy(
                { it.effectiveStatus() != SensorData.STATUS_OPEN },
                { -it.timestamp }
            ))
        }
    }

    /**
     * Tek bir sensörü, doğru token path'i üzerinden gerçek zamanlı dinler.
     * Kayıtlı sensörün yerel etiketi (varsa) sonuca işlenir.
     * Token yanlışsa veya veri yoksa null yayınlar.
     */
    fun observeSensor(registered: RegisteredSensor): Flow<SensorData?> = callbackFlow {
        val deviceId = registered.deviceId
        val token    = registered.token

        if (deviceId.isBlank() || token.isBlank()) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }

        val ref = rootRef.child(deviceId).child(token)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(parseSensor(snapshot, deviceId, registered.label))
            }
            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    /** Geriye dönük uyumluluk: deviceId + token ile doğrudan dinleme (yerel etiket olmadan) */
    fun observeSensor(deviceId: String, token: String): Flow<SensorData?> =
        observeSensor(RegisteredSensor(deviceId = deviceId, token = token))

    private fun parseSensor(snapshot: DataSnapshot, deviceId: String, localLabel: String): SensorData? {
        if (!snapshot.exists()) return null
        val deviceName = snapshot.child("deviceName").getValue(String::class.java) ?: ""
        val status     = snapshot.child("status").getValue(String::class.java) ?: SensorData.STATUS_UNKNOWN
        val batteryPct = snapshot.child("batteryPct").getValue(Long::class.java)?.toInt() ?: 0
        val voltage    = snapshot.child("voltage").getValue(Double::class.java) ?: 0.0
        val timestamp  = snapshot.child("timestamp").getValue(Long::class.java) ?: 0L
        val lastBoot   = snapshot.child("lastBoot").getValue(Long::class.java) ?: 0L

        return SensorData(
            deviceId   = deviceId,
            deviceName = deviceName,
            status     = status,
            batteryPct = batteryPct,
            voltage    = voltage,
            timestamp  = timestamp,
            lastBoot   = lastBoot,
            localLabel = localLabel
        )
    }
}
