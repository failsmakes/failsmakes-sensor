package com.failsmakes.windowsensor.ui

import android.os.Bundle
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.failsmakes.windowsensor.databinding.ActivitySettingsBinding
import com.failsmakes.windowsensor.model.RegisteredSensor
import com.failsmakes.windowsensor.repository.SensorRegistry
import com.google.android.material.snackbar.Snackbar

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private lateinit var adapter: RegisteredSensorAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.apply {
            setDisplayHomeAsUpEnabled(true)
            title = "Ayarlar"
        }

        setupRecyclerView()
        setupAddButton()
        refreshList()
    }

    private fun setupRecyclerView() {
        adapter = RegisteredSensorAdapter { sensor ->
            SensorRegistry.remove(this, sensor.deviceId)
            refreshList()
            Snackbar.make(binding.root, "${sensor.displayName()} kaldırıldı", Snackbar.LENGTH_SHORT).show()
        }
        binding.rvRegisteredSensors.apply {
            layoutManager = LinearLayoutManager(this@SettingsActivity)
            adapter = this@SettingsActivity.adapter
        }
    }

    private fun setupAddButton() {
        binding.btnAddSensor.setOnClickListener {
            val deviceId = binding.etDeviceId.text?.toString()?.trim()?.uppercase() ?: ""
            val token    = binding.etToken.text?.toString()?.trim() ?: ""
            val label    = binding.etLabel.text?.toString()?.trim() ?: ""

            var hasError = false
            if (deviceId.isEmpty()) {
                binding.tilDeviceId.error = "Cihaz ID boş olamaz"
                hasError = true
            } else {
                binding.tilDeviceId.error = null
            }
            if (token.isEmpty()) {
                binding.tilToken.error = "Token boş olamaz"
                hasError = true
            } else {
                binding.tilToken.error = null
            }
            if (hasError) return@setOnClickListener

            SensorRegistry.add(this, RegisteredSensor(deviceId, token, label))

            binding.etDeviceId.text?.clear()
            binding.etToken.text?.clear()
            binding.etLabel.text?.clear()

            refreshList()
            Toast.makeText(this, "✅ Sensör eklendi", Toast.LENGTH_SHORT).show()
        }
    }

    private fun refreshList() {
        val sensors = SensorRegistry.getAll(this)
        adapter.submitList(sensors)

        binding.layoutEmptyRegistry.visibility =
            if (sensors.isEmpty()) View.VISIBLE else View.GONE
        binding.rvRegisteredSensors.visibility =
            if (sensors.isEmpty()) View.GONE else View.VISIBLE
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> { onBackPressedDispatcher.onBackPressed(); true }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
