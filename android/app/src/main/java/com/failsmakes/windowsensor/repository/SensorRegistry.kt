package com.failsmakes.windowsensor.repository

import android.content.Context
import com.failsmakes.windowsensor.model.RegisteredSensor

/**
 * Kullanıcının cihazına kayıtlı sensörlerin (deviceId + token) listesini
 * SharedPreferences üzerinde JSON dizisi olarak tutar.
 */
object SensorRegistry {

    private const val PREFS_NAME      = "failsmakes_prefs"
    private const val KEY_SENSOR_LIST = "registered_sensors"

    fun getAll(context: Context): List<RegisteredSensor> {
        val raw = prefs(context).getString(KEY_SENSOR_LIST, "") ?: ""
        return RegisteredSensor.listFromJsonString(raw)
    }

    fun saveAll(context: Context, sensors: List<RegisteredSensor>) {
        prefs(context).edit()
            .putString(KEY_SENSOR_LIST, RegisteredSensor.listToJsonString(sensors))
            .apply()
    }

    fun add(context: Context, sensor: RegisteredSensor) {
        val current = getAll(context).toMutableList()
        // Aynı deviceId varsa güncelle, yoksa ekle
        val existingIndex = current.indexOfFirst { it.deviceId == sensor.deviceId }
        if (existingIndex >= 0) current[existingIndex] = sensor else current.add(sensor)
        saveAll(context, current)
    }

    fun remove(context: Context, deviceId: String) {
        val current = getAll(context).filterNot { it.deviceId == deviceId }
        saveAll(context, current)
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
