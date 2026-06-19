package com.failsmakes.windowsensor.repository

import com.failsmakes.windowsensor.model.SensorData
import com.google.firebase.database.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Firebase Realtime Database'den sensör verilerini çeken repository.
 * /sensors/ kökü altındaki tüm düğümleri dinler.
 */
class SensorRepository {

    private val db: DatabaseReference =
        FirebaseDatabase.getInstance().reference.child("sensors")

    /**
     * Tüm sensörleri gerçek zamanlı dinleyen Flow.
     * Her değişiklikte güncel listeyi emit eder.
     */
    fun observeAllSensors(): Flow<List<SensorData>> = callbackFlow {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val sensors = mutableListOf<SensorData>()
                for (child in snapshot.children) {
                    val sensor = parseSensor(child)
                    if (sensor != null) sensors.add(sensor)
                }
                // Duruma göre sırala: önce açık, sonra kapalı
                sensors.sortWith(compareBy(
                    { it.effectiveStatus() != SensorData.STATUS_OPEN },
                    { -it.timestamp }
                ))
                trySend(sensors)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }

        db.addValueEventListener(listener)
        awaitClose { db.removeEventListener(listener) }
    }

    /**
     * Tek bir sensörü gerçek zamanlı dinleyen Flow.
     */
    fun observeSensor(deviceId: String): Flow<SensorData?> = callbackFlow {
        val ref = db.child(deviceId)
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(parseSensor(snapshot))
            }
            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }
        ref.addValueEventListener(listener)
        awaitClose { ref.removeEventListener(listener) }
    }

    private fun parseSensor(snapshot: DataSnapshot): SensorData? {
        if (!snapshot.exists()) return null
        val deviceId   = snapshot.key ?: return null
        val status     = snapshot.child("status").getValue(String::class.java) ?: SensorData.STATUS_UNKNOWN
        val batteryPct = snapshot.child("batteryPct").getValue(Long::class.java)?.toInt() ?: 0
        val voltage    = snapshot.child("voltage").getValue(Double::class.java) ?: 0.0
        val timestamp  = snapshot.child("timestamp").getValue(Long::class.java) ?: 0L
        val lastBoot   = snapshot.child("lastBoot").getValue(Long::class.java) ?: 0L

        return SensorData(
            deviceId   = deviceId,
            status     = status,
            batteryPct = batteryPct,
            voltage    = voltage,
            timestamp  = timestamp,
            lastBoot   = lastBoot
        )
    }
}
