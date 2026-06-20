package com.failsmakes.windowsensor.ui

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.failsmakes.windowsensor.R
import com.failsmakes.windowsensor.databinding.ActivityMainBinding
import com.failsmakes.windowsensor.model.SensorData
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: DashboardViewModel by viewModels()
    private lateinit var adapter: SensorAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)

        setupRecyclerView()
        setupSwipeRefresh()
        setupEmptyStateButton()
        observeState()
        subscribeFCM()
    }

    override fun onResume() {
        super.onResume()
        // Ayarlar'dan dönüldüğünde sensör listesi değişmiş olabilir
        viewModel.refresh()
    }

    // ── FCM Topic Aboneliği ──────────────────────────────────────
    private fun subscribeFCM() {
        FirebaseMessaging.getInstance()
            .subscribeToTopic("window_alerts")
            .addOnCompleteListener { task ->
                if (task.isSuccessful) Log.d("FCM", "window_alerts aboneliği OK")
                else Log.w("FCM", "Abonelik başarısız", task.exception)
            }
    }

    // ── Üst Menü ────────────────────────────────────────────────
    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_main, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_settings -> {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    // ── RecyclerView ─────────────────────────────────────────────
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
        binding.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
        binding.swipeRefresh.setColorSchemeResources(
            android.R.color.holo_green_light,
            android.R.color.holo_blue_light
        )
    }

    private fun setupEmptyStateButton() {
        binding.btnGoToSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun observeState() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                binding.swipeRefresh.isRefreshing = state is DashboardUiState.Loading
                when (state) {
                    is DashboardUiState.Loading -> {
                        binding.rvSensors.visibility   = View.GONE
                        binding.layoutEmpty.visibility = View.GONE
                        binding.progressBar.visibility = View.VISIBLE
                    }
                    is DashboardUiState.Success -> {
                        binding.progressBar.visibility = View.GONE
                        binding.layoutEmpty.visibility = View.GONE
                        binding.rvSensors.visibility   = View.VISIBLE
                        adapter.submitList(state.sensors)
                        updateSummary(state.sensors)
                    }
                    is DashboardUiState.Empty -> {
                        binding.progressBar.visibility = View.GONE
                        binding.rvSensors.visibility   = View.GONE
                        binding.layoutEmpty.visibility = View.VISIBLE
                        binding.tvEmptyTitle.text    = "Sensörden veri bekleniyor"
                        binding.tvEmptySubtitle.text = "Kayıtlı sensörünüz var ama henüz veri gelmedi"
                        binding.btnGoToSettings.visibility = View.GONE
                        binding.tvSummary.text = "0 sensör"
                    }
                    is DashboardUiState.NoSensorsRegistered -> {
                        binding.progressBar.visibility = View.GONE
                        binding.rvSensors.visibility   = View.GONE
                        binding.layoutEmpty.visibility = View.VISIBLE
                        binding.tvEmptyTitle.text    = "Henüz sensör eklenmedi"
                        binding.tvEmptySubtitle.text = "Cihaz ID ve token'ı Ayarlar'dan ekleyin"
                        binding.btnGoToSettings.visibility = View.VISIBLE
                        binding.tvSummary.text = "Sensör kayıtlı değil"
                    }
                    is DashboardUiState.Error -> {
                        binding.progressBar.visibility = View.GONE
                        binding.swipeRefresh.isRefreshing = false
                        Snackbar.make(binding.root, "Hata: ${state.message}", Snackbar.LENGTH_LONG)
                            .setAction("Tekrar Dene") { viewModel.refresh() }.show()
                    }
                }
            }
        }
    }

    private fun updateSummary(sensors: List<SensorData>) {
        val openCount = sensors.count { it.effectiveStatus() == SensorData.STATUS_OPEN }
        binding.tvSummary.text =
            "${sensors.size} sensör  •  $openCount açık  •  ${sensors.size - openCount} kapalı"
    }
}
