package com.failsmakes.windowsensor.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.failsmakes.windowsensor.model.RegisteredSensor
import com.failsmakes.windowsensor.repository.SensorRegistry
import com.failsmakes.windowsensor.ui.theme.glassBorder
import com.failsmakes.windowsensor.ui.theme.glassSurface
import com.failsmakes.windowsensor.ui.theme.glassTint
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    var sensors by remember { mutableStateOf(SensorRegistry.getAll(context)) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun refresh() {
        sensors = SensorRegistry.getAll(context)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    "Kayıtlı Sensörler",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }

            if (sensors.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassSurface(
                                shape = MaterialTheme.shapes.medium,
                                tint = glassTint(),
                                borderColor = glassBorder()
                            )
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Henüz kayıtlı sensör yok",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(sensors, key = { it.deviceId }) { sensor ->
                    RegisteredSensorRow(
                        sensor = sensor,
                        onRemove = {
                            SensorRegistry.remove(context, sensor.deviceId)
                            refresh()
                            scope.launch {
                                snackbarHostState.showSnackbar("${sensor.displayName()} kaldırıldı")
                            }
                        }
                    )
                }
            }

            item {
                Spacer(Modifier.height(8.dp))
                AddSensorForm(
                    onAdd = { deviceId, token, label ->
                        SensorRegistry.add(context, RegisteredSensor(deviceId, token, label))
                        refresh()
                        scope.launch {
                            snackbarHostState.showSnackbar("✅ Sensör eklendi")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun RegisteredSensorRow(sensor: RegisteredSensor, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(
                shape = MaterialTheme.shapes.small,
                tint = glassTint(),
                borderColor = glassBorder()
            )
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                sensor.displayName(),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "ID: ${sensor.deviceId}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = FontFamily.Monospace
            )
        }

        IconButton(onClick = onRemove) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = "Sensörü kaldır",
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}

@Composable
private fun AddSensorForm(onAdd: (deviceId: String, token: String, label: String) -> Unit) {
    var deviceId by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var tokenVisible by remember { mutableStateOf(false) }
    var deviceIdError by remember { mutableStateOf<String?>(null) }
    var tokenError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurface(
                shape = MaterialTheme.shapes.large,
                tint = glassTint(),
                borderColor = glassBorder()
            )
            .padding(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Yeni Sensör Ekle",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Spacer(Modifier.height(4.dp))

        Text(
            "Sensörün web arayüzünde (192.168.4.1) gördüğünüz Cihaz ID ve oluşturduğunuz token'ı girin.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(16.dp))

        OutlinedTextField(
            value = deviceId,
            onValueChange = { deviceId = it.uppercase(); deviceIdError = null },
            label = { Text("Cihaz ID (örn: A4B1C9)") },
            isError = deviceIdError != null,
            supportingText = deviceIdError?.let { { Text(it) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = sensorFieldColors()
        )

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = token,
            onValueChange = { token = it; tokenError = null },
            label = { Text("Firebase Token") },
            isError = tokenError != null,
            supportingText = tokenError?.let { { Text(it) } },
            singleLine = true,
            visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
            trailingIcon = {
                IconButton(onClick = { tokenVisible = !tokenVisible }) {
                    Icon(
                        if (tokenVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (tokenVisible) "Gizle" else "Göster"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = sensorFieldColors()
        )

        Spacer(Modifier.height(16.dp))

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Spacer(Modifier.height(16.dp))

        Text(
            "Kendi İsminiz (opsiyonel)",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(6.dp))

        OutlinedTextField(
            value = label,
            onValueChange = { label = it },
            label = { Text("Örn: Salon Penceresi") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = sensorFieldColors()
        )

        Spacer(Modifier.height(4.dp))

        Text(
            "Boş bırakırsanız sensörün kendi web arayüzünde tanımladığı isim kullanılır.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(18.dp))

        Button(
            onClick = {
                var hasError = false
                if (deviceId.isBlank()) {
                    deviceIdError = "Cihaz ID boş olamaz"
                    hasError = true
                }
                if (token.isBlank()) {
                    tokenError = "Token boş olamaz"
                    hasError = true
                }
                if (!hasError) {
                    onAdd(deviceId.trim(), token.trim(), label.trim())
                    deviceId = ""; token = ""; label = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium
        ) {
            Text("Sensörü Ekle")
        }
    }
}

@Composable
private fun sensorFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    cursorColor = MaterialTheme.colorScheme.primary
)
