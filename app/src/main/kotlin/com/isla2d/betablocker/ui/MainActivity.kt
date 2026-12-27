package com.isla2d.betablocker.ui

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.isla2d.betablocker.data.CensorSettings
import com.isla2d.betablocker.data.PreferencesManager
import com.isla2d.betablocker.service.CensoringAccessibilityService
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val accessibilityEnabled = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            BetaBlockerTheme {
                val settings by PreferencesManager(applicationContext).settingsFlow.collectAsState(
                    initial = CensorSettings()
                )
                val scope = rememberCoroutineScope()
                MainScreen(
                    accessibilityEnabled = accessibilityEnabled.value,
                    detectionEnabled = settings.detectionEnabled,
                    screenCaptureSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
                    onPrimaryAction = {
                        when {
                            !accessibilityEnabled.value -> openAccessibilitySettings()
                            else -> scope.launch {
                                PreferencesManager(applicationContext)
                                    .setDetectionEnabled(!settings.detectionEnabled)
                            }
                        }
                    },
                    onOpenSettings = {
                        startActivity(Intent(this, SettingsActivity::class.java))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        accessibilityEnabled.value = isAccessibilityServiceEnabled()
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val manager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        val serviceName = CensoringAccessibilityService::class.java.name
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { service ->
                val info = service.resolveInfo?.serviceInfo
                info?.packageName == packageName && info?.name == serviceName
            }
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

}

@androidx.compose.runtime.Composable
private fun MainScreen(
    accessibilityEnabled: Boolean,
    detectionEnabled: Boolean,
    screenCaptureSupported: Boolean,
    onPrimaryAction: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val actionLabel = when {
        !accessibilityEnabled -> "Grant accessibility access"
        detectionEnabled -> "Pause screen detection"
        else -> "Start screen detection"
    }
    val statusText = when {
        !screenCaptureSupported -> "Screen detection requires Android 11 or later"
        !accessibilityEnabled -> "Accessibility service is not enabled"
        detectionEnabled -> "Screen detection is running"
        else -> "Ready to detect faces on screen"
    }

    Surface {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Beta Blocker", style = MaterialTheme.typography.headlineLarge)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Screen censor", style = MaterialTheme.typography.titleLarge)
                    Text(statusText, style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = onPrimaryAction,
                        enabled = screenCaptureSupported,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (screenCaptureSupported) actionLabel else "Android 11+ required")
                    }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Permissions and privacy", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Requires Android 11 or later and accessibility access. " +
                            "Screen images are analyzed on this device and are not uploaded.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Button(onClick = onOpenSettings, modifier = Modifier.fillMaxWidth()) {
                Text("Censor settings")
            }
        }
    }
}

@androidx.compose.runtime.Composable
fun BetaBlockerTheme(content: @androidx.compose.runtime.Composable () -> Unit) {
    MaterialTheme(content = content)
}
