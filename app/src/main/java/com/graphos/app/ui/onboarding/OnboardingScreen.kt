package com.graphos.app.ui.onboarding

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.graphos.app.ui.AppViewModel
import java.io.File

@Composable
fun OnboardingScreen(vm: AppViewModel) {
    val context = LocalContext.current
    val stats = remember {
        val internal = File(context.filesDir.absolutePath)
        val freeGb = internal.usableSpace / (1024.0 * 1024.0 * 1024.0)
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"
        val api = Build.VERSION.SDK_INT
        Triple(freeGb, abi, api)
    }
    val (freeGb, abi, api) = stats

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(Modifier.height(20.dp))
                Text("GraphOS", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                Text(
                    "A Linux-like desktop environment running inside Android. No root, no bootloader changes, no fake system claims.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                InfoCard(
                    icon = { Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.primary) },
                    title = "What GraphOS is",
                    body = "GraphOS provides a native desktop shell, apps, and an optional Ubuntu userspace via PRoot. It uses the Android host kernel and runs within normal app permissions."
                )
                InfoCard(
                    icon = { Icon(Icons.Default.Download, null, tint = MaterialTheme.colorScheme.primary) },
                    title = "Ubuntu runtime (optional)",
                    body = "Ubuntu rootfs is downloaded separately and stored in app-private storage. You can use the desktop and native apps before installing it. Installation needs network, storage space, and a verified rootfs manifest."
                )
                InfoCard(
                    icon = { Icon(Icons.Default.Storage, null, tint = MaterialTheme.colorScheme.primary) },
                    title = "Storage & permissions",
                    body = "GraphOS stores runtime files in app-private storage. It uses Storage Access Framework for user-selected folders/files. No broad storage permission is required."
                )

                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Device check", style = MaterialTheme.typography.titleMedium)
                        CheckRow("CPU ABI", abi, abi.contains("arm64"))
                        CheckRow("Android API", "$api (Android ${Build.VERSION.RELEASE ?: "?"})", api >= 26)
                        CheckRow("Free app storage", String.format("%.2f GB", freeGb), freeGb >= 2.0)
                        Text(
                            "Ubuntu arm64 rootfs + packages need free space (typically 1–4 GB depending on profile). Desktop-only mode works with much less.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { vm.completeOnboarding(desktopOnly = false) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Continue to desktop (install Ubuntu later)")
                }
                OutlinedButton(
                    onClick = { vm.completeOnboarding(desktopOnly = true) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Desktop-only mode")
                }
                Text(
                    "Offline-first after setup. No account. No paid APIs. You can change this in Settings > Runtime.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun InfoCard(icon: @Composable () -> Unit, title: String, body: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.padding(top = 2.dp)) { icon() }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun CheckRow(label: String, value: String, ok: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            Icons.Default.CheckCircle,
            contentDescription = if (ok) "OK" else "Warning",
            tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
        )
    }
}
