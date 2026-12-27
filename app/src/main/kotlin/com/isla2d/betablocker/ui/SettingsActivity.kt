package com.isla2d.betablocker.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isla2d.betablocker.data.CensorSettings
import com.isla2d.betablocker.data.PreferencesManager
import kotlinx.coroutines.launch

class SettingsActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val preferencesManager = PreferencesManager(applicationContext)
        setContent {
            BetaBlockerTheme {
                val settings by preferencesManager.settingsFlow.collectAsState(
                    initial = CensorSettings()
                )
                val scope = rememberCoroutineScope()
                SettingsScreen(
                    settings = settings,
                    onStyleSelected = { style ->
                        scope.launch { preferencesManager.setCensorStyle(style) }
                    },
                    onSensitivityChanged = { sensitivity ->
                        scope.launch { preferencesManager.setSensitivity(sensitivity) }
                    },
                    onColorSelected = { color ->
                        scope.launch { preferencesManager.setCensorColor(color) }
                    },
                    onDetectionChanged = { enabled ->
                        scope.launch { preferencesManager.setDetectionEnabled(enabled) }
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(
    settings: CensorSettings,
    onStyleSelected: (String) -> Unit,
    onSensitivityChanged: (Float) -> Unit,
    onColorSelected: (Int) -> Unit,
    onDetectionChanged: (Boolean) -> Unit
) {
    var sensitivity by remember(settings.sensitivity) { mutableStateOf(settings.sensitivity) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Censor Settings", style = MaterialTheme.typography.headlineMedium)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Automatic detection", style = MaterialTheme.typography.titleMedium)
                Text(
                    "When enabled and the accessibility service is active, the app checks the screen " +
                        "for faces about once per second.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(if (settings.detectionEnabled) "Detection on" else "Detection off")
                    Switch(
                        checked = settings.detectionEnabled,
                        onCheckedChange = onDetectionChanged
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Censor style", style = MaterialTheme.typography.titleMedium)
                CensorStyleDropdown(
                    selected = settings.censorStyle,
                    onSelect = onStyleSelected
                )
                Text("Solid color", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "Black" to 0xFF000000.toInt(),
                        "Red" to 0xFFE53935.toInt(),
                        "Blue" to 0xFF1565C0.toInt()
                    ).forEach { (name, color) ->
                        FilterChip(
                            selected = settings.censorColor == color,
                            onClick = { onColorSelected(color) },
                            label = { Text(name) }
                        )
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Sensitivity: ${sensitivity.toInt()}%", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = sensitivity,
                    onValueChange = { sensitivity = it },
                    onValueChangeFinished = { onSensitivityChanged(sensitivity) },
                    valueRange = 0f..100f,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Text(
            "Face detection and censoring are processed locally. Android 11 or later is required.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun CensorStyleDropdown(
    selected: String,
    onSelect: (String) -> Unit
) {
    val options = listOf(
        "pixelate" to "Pixelate",
        "blur" to "Blur",
        "solid_box" to "Solid box"
    )
    var expanded by remember { mutableStateOf(false) }
    val label = options.firstOrNull { it.first == selected }?.second ?: "Pixelate"

    Column {
        Button(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, title) ->
                DropdownMenuItem(
                    text = { Text(title) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}
