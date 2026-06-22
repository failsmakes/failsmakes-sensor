package com.failsmakes.windowsensor.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.failsmakes.windowsensor.model.SensorData
import com.failsmakes.windowsensor.ui.DashboardUiState
import com.failsmakes.windowsensor.ui.DashboardViewModel
import com.failsmakes.windowsensor.ui.components.EmptyState
import com.failsmakes.windowsensor.ui.components.SensorBentoCard
import com.failsmakes.windowsensor.ui.components.SummaryBentoCard

/**
 * Dashboard — Bento Grid yerleşimi:
 *  ┌─────────────────────────┐
 *  │   Hero özet kutusu       │  ← tam genişlik, büyük
 *  ├─────────────┬───────────┤
 *  │  Sensör 1   │  Sensör 2 │  ← 2 kolonlu grid
 *  ├─────────────┼───────────┤
 *  │  Sensör 3   │  Sensör 4 │
 *  └─────────────┴───────────┘
 */
@Composable
fun DashboardScreen(
    onSensorClick: (String) -> Unit,
    onGoToSettings: () -> Unit,
    viewModel: DashboardViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    // Ayarlar ekranından dönüldüğünde sensör kayıt listesi değişmiş
    // olabilir; ekran tekrar görünür hale geldiğinde yeniden okunur.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refresh()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val state = uiState) {
            is DashboardUiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            is DashboardUiState.NoSensorsRegistered -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = "Henüz sensör eklenmedi",
                        subtitle = "Cihaz ID ve token'ı Ayarlar'dan ekleyin",
                        actionLabel = "Ayarlar'a Git",
                        onAction = onGoToSettings
                    )
                }
            }

            is DashboardUiState.Empty -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = "Sensörden veri bekleniyor",
                        subtitle = "Kayıtlı sensörünüz var ama henüz veri gelmedi"
                    )
                }
            }

            is DashboardUiState.Success -> {
                DashboardContent(
                    sensors = state.sensors,
                    onSensorClick = onSensorClick
                )
            }

            is DashboardUiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        title = "Bir şeyler ters gitti",
                        subtitle = state.message,
                        actionLabel = "Tekrar Dene",
                        onAction = { viewModel.refresh() }
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardContent(
    sensors: List<SensorData>,
    onSensorClick: (String) -> Unit
) {
    val openCount = sensors.count { it.effectiveStatus() == SensorData.STATUS_OPEN }
    val closedCount = sensors.size - openCount

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Hero kutusu — tam genişlik kaplaması için 2 kolonu birden kullanır
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
            SummaryBentoCard(
                totalCount = sensors.size,
                openCount = openCount,
                closedCount = closedCount
            )
        }

        items(sensors, key = { it.deviceId }) { sensor ->
            SensorBentoCard(
                sensor = sensor,
                onClick = { onSensorClick(sensor.deviceId) }
            )
        }

        // Tek sayıda sensör varsa son kart yalnız kalmasın diye alt boşluk
        item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(2) }) {
            Spacer(Modifier.height(8.dp))
        }
    }
}
