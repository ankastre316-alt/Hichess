package dev.ch3v.android

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    DeviceDashboard(
                        model = Build.MODEL ?: "Unknown",
                        androidVersion = Build.VERSION.RELEASE ?: "Unknown",
                        batteryLevel = { readBatteryLevel() },
                        networkType = { readNetworkType() }
                    )
                }
            }
        }
    }

    private fun readBatteryLevel(): Int {
        val manager = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            .takeIf { it in 0..100 } ?: -1
    }

    private fun readNetworkType(): String {
        val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = manager.activeNetwork ?: return "Offline"
        val caps = manager.getNetworkCapabilities(network) ?: return "Unavailable"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }
}

@Composable
private fun DeviceDashboard(
    model: String,
    androidVersion: String,
    batteryLevel: () -> Int,
    networkType: () -> String
) {
    var battery by remember { mutableIntStateOf(batteryLevel()) }
    var network by remember { mutableStateOf(networkType()) }
    var enrollmentConsent by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        battery = batteryLevel()
        network = networkType()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("CH3V Android", style = MaterialTheme.typography.headlineMedium)
        Text("Device dashboard · local only", style = MaterialTheme.typography.bodyMedium)

        InfoCard("Device", model)
        InfoCard("Android", androidVersion)
        InfoCard("Battery", if (battery >= 0) "$battery%" else "Unavailable")
        InfoCard("Network", network)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Remote administration", style = MaterialTheme.typography.titleMedium)
                Text(if (enrollmentConsent) "Local consent enabled" else "Not connected")
                Text(
                    if (enrollmentConsent) {
                        "You have enabled local enrollment consent on this screen. No server is configured and no device data is being sent."
                    } else {
                        "Remote access is off. You must explicitly enable enrollment before a future secure pairing flow can be started."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = { enrollmentConsent = !enrollmentConsent },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (enrollmentConsent) "Revoke local consent" else "Enable local enrollment consent")
                }
                Text(
                    "This control only changes this screen's local state. It does not pair a device or enable remote control.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun InfoCard(label: String, value: String) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
