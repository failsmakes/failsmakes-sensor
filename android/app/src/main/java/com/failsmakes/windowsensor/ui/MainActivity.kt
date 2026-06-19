package com.failsmakes.windowsensor.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.failsmakes.windowsensor.databinding.ActivityMainBinding
import com.failsmakes.windowsensor.model.SensorData
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: DashboardViewModel by viewModels()
    private lateinit var adapter: SensorAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        setupSwipeRefresh()
        observeState()
    }

    private fun setupRecyclerView() {
        adapter = SensorAdapter { sensor ->
            val intent = Intent(this, SensorDetailActivity::class.java)
            intent.putExtra("deviceId", sensor.deviceId)
            startActivity(intent)
        }

        binding.rvSensors.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = this@MainActivity.adapter
            setHasFixedSize(true)
        }
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefresh.setOnRefreshListener {
            viewModel.refresh()
        }
        binding.swipeRefresh.setColorSchemeResources(
            android.R.color.holo_green_light,
            android.R.color.holo_blue_light
        )
    }

    private fun observeState() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                binding.swipeRefresh.isRefreshing = state is DashboardUiState.Loading

                when (state) {
                    is DashboardUiState.Loading -> {
                        binding.rvSensors.visibility    = View.GONE
                        binding.layoutEmpty.visibility  = View.GONE
                        binding.progressBar.visibility  = View.VISIBLE
                    }

                    is DashboardUiState.Success -> {
                        binding.progressBar.visibility  = View.GONE
                        binding.layoutEmpty.visibility  = View.GONE
                        binding.rvSensors.visibility    = View.VISIBLE

                        adapter.submitList(state.sensors)
                        updateSummary(state.sensors)
                    }

                    is DashboardUiState.Empty -> {
                        binding.progressBar.visibility  = View.GONE
                        binding.rvSensors.visibility    = View.GONE
                        binding.layoutEmpty.visibility  = View.VISIBLE
                    }

                    is DashboardUiState.Error -> {
                        binding.progressBar.visibility  = View.GONE
                        binding.swipeRefresh.isRefreshing = false
                        Snackbar.make(
                            binding.root,
                            "Hata: ${state.message}",
                            Snackbar.LENGTH_LONG
                        ).setAction("Tekrar Dene") { viewModel.refresh() }.show()
                    }
                }
            }
        }
    }

    private fun updateSummary(sensors: List<SensorData>) {
        val openCount   = sensors.count { it.effectiveStatus() == SensorData.STATUS_OPEN }
        val closedCount = sensors.size - openCount

        binding.tvSummary.text =
            "${sensors.size} sensör  •  $openCount açık  •  $closedCount kapalı"
    }
}
