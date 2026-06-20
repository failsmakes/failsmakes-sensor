package com.failsmakes.windowsensor.ui

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.failsmakes.windowsensor.R
import com.failsmakes.windowsensor.databinding.ActivitySensorDetailBinding
import com.failsmakes.windowsensor.model.RegisteredSensor
import com.failsmakes.windowsensor.model.SensorData
import com.failsmakes.windowsensor.repository.SensorRegistry
import com.failsmakes.windowsensor.repository.SensorRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class SensorDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySensorDetailBinding
    private val repository = SensorRepository()
    private val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale("tr"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySensorDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val deviceId = intent.getStringExtra("deviceId") ?: run { finish(); return }

        // Kayıtlı sensör listesinden bu deviceId'ye ait token'ı bul
        val registered = SensorRegistry.getAll(this).find { it.deviceId == deviceId }
        if (registered == null) {
            finish()
            return
        }

        setSupportActionBar(binding.toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            title = registered.displayName()   // Veri gelene kadar geçici başlık
        }

        observeSensor(registered)
    }

    private fun observeSensor(registered: RegisteredSensor) {
        lifecycleScope.launch {
            repository.observeSensor(registered).collect { sensor ->
                sensor ?: return@collect
                supportActionBar?.title = sensor.displayName()
                updateUI(sensor)
            }
        }
    }

    private fun updateUI(sensor: SensorData) {
        val isOpen = sensor.effectiveStatus() == SensorData.STATUS_OPEN

        val statusColor = if (isOpen)
            ContextCompat.getColor(this, R.color.status_open)
        else
            ContextCompat.getColor(this, R.color.status_closed)

        binding.apply {
            tvStatusValue.text = if (isOpen) "Açık" else "Kapalı"
            tvStatusValue.setTextColor(statusColor)

            ivStatusBig.setImageResource(
                if (isOpen) R.drawable.ic_window_open else R.drawable.ic_window_closed
            )
            ivStatusBig.setColorFilter(statusColor)

            tvDeviceIdValue.text = if (sensor.deviceName.isNotBlank())
                "${sensor.deviceId}  (${sensor.deviceName})"
            else
                sensor.deviceId
            tvBatteryValue.text  = "${sensor.batteryPct}%"
            tvVoltageValue.text  = "%.2fV".format(sensor.voltage)
            pbBatteryDetail.progress = sensor.batteryPct

            val tsMs = sensor.timestamp * 1000L
            tvLastSeenValue.text = if (tsMs > 0)
                dateFormat.format(Date(tsMs)) else "Bilinmiyor"

            tvLastSeenAgo.text = sensor.lastSeenLabel()

            tvTimeoutWarning.visibility =
                if (sensor.isTimedOut()) View.VISIBLE else View.GONE

            pbBatteryDetail.progressTintList = android.content.res.ColorStateList.valueOf(
                when {
                    sensor.batteryPct > 50 -> ContextCompat.getColor(this@SensorDetailActivity, R.color.battery_good)
                    sensor.batteryPct > 20 -> ContextCompat.getColor(this@SensorDetailActivity, R.color.battery_mid)
                    else                   -> ContextCompat.getColor(this@SensorDetailActivity, R.color.battery_low)
                }
            )
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> { onBackPressedDispatcher.onBackPressed(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
