package com.failsmakes.windowsensor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.failsmakes.windowsensor.model.SensorData
import com.failsmakes.windowsensor.repository.SensorRegistry
import com.failsmakes.windowsensor.repository.SensorRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed class DashboardUiState {
    object Loading : DashboardUiState()
    data class Success(val sensors: List<SensorData>) : DashboardUiState()
    data class Error(val message: String) : DashboardUiState()
    object Empty : DashboardUiState()

    /** Kayıtlı hiç sensör yoksa (Ayarlar'dan eklenmeli) — boş listeden farklı durum */
    object NoSensorsRegistered : DashboardUiState()
}

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SensorRepository()

    private val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init { observeSensors() }

    private fun observeSensors() {
        val registered = SensorRegistry.getAll(getApplication())

        if (registered.isEmpty()) {
            _uiState.value = DashboardUiState.NoSensorsRegistered
            return
        }

        viewModelScope.launch {
            repository.observeRegisteredSensors(registered)
                .catch { e ->
                    _uiState.value = DashboardUiState.Error(e.message ?: "Bilinmeyen hata")
                }
                .collect { sensors ->
                    _uiState.value = when {
                        sensors.isEmpty() -> DashboardUiState.Empty
                        else              -> DashboardUiState.Success(sensors)
                    }
                }
        }
    }

    /** Ayarlar ekranından dönüldüğünde veya manuel yenilemede çağrılır */
    fun refresh() {
        _uiState.value = DashboardUiState.Loading
        observeSensors()
    }
}
