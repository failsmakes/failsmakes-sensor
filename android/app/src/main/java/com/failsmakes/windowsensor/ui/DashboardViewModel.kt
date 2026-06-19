package com.failsmakes.windowsensor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.failsmakes.windowsensor.model.SensorData
import com.failsmakes.windowsensor.repository.SensorRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

sealed class DashboardUiState {
    object Loading : DashboardUiState()
    data class Success(val sensors: List<SensorData>) : DashboardUiState()
    data class Error(val message: String) : DashboardUiState()
    object Empty : DashboardUiState()
}

class DashboardViewModel : ViewModel() {

    private val repository = SensorRepository()

    private val _uiState = MutableStateFlow<DashboardUiState>(DashboardUiState.Loading)
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init { observeSensors() }

    private fun observeSensors() {
        viewModelScope.launch {
            repository.observeAllSensors()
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

    fun refresh() {
        _uiState.value = DashboardUiState.Loading
        observeSensors()
    }
}
