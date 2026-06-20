package com.failsmakes.windowsensor.model

import org.json.JSONArray
import org.json.JSONObject

/**
 * Kullanıcının uygulamaya kayıtlı tek bir sensörü.
 * Firebase path'i: /sensors/{deviceId}/{token}/
 */
data class RegisteredSensor(
    val deviceId: String,
    val token: String,
    val label: String = ""   // İsteğe bağlı kullanıcı dostu isim (örn: "Salon Penceresi")
) {
    fun displayName(): String = label.ifBlank { deviceId }

    companion object {
        private const val KEY_DEVICE_ID = "deviceId"
        private const val KEY_TOKEN     = "token"
        private const val KEY_LABEL     = "label"

        fun toJson(sensor: RegisteredSensor): JSONObject =
            JSONObject().apply {
                put(KEY_DEVICE_ID, sensor.deviceId)
                put(KEY_TOKEN, sensor.token)
                put(KEY_LABEL, sensor.label)
            }

        fun fromJson(json: JSONObject): RegisteredSensor =
            RegisteredSensor(
                deviceId = json.optString(KEY_DEVICE_ID, ""),
                token    = json.optString(KEY_TOKEN, ""),
                label    = json.optString(KEY_LABEL, "")
            )

        fun listToJsonString(sensors: List<RegisteredSensor>): String {
            val arr = JSONArray()
            sensors.forEach { arr.put(toJson(it)) }
            return arr.toString()
        }

        fun listFromJsonString(jsonString: String): List<RegisteredSensor> {
            if (jsonString.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(jsonString)
                (0 until arr.length()).map { i -> fromJson(arr.getJSONObject(i)) }
            } catch (e: Exception) {
                emptyList()
            }
        }
    }
}
