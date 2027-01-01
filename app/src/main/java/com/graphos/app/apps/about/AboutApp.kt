package com.graphos.app.apps.about

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.graphos.app.GraphOSApp
import com.graphos.app.core.Core
import com.graphos.app.ui.AppViewModel

@Composable
fun AboutApp(vm: AppViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as GraphOSApp
    val runtime by vm.runtimeState.collectAsState()
    val settings by vm.settings.collectAsState()
    val clipboard = LocalClipboardManager.current

    val report = buildString {
        appendLine("GraphOS 0.12.0")
        appendLine("Core: ${Core.engineLabel()}")
        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("Runtime installed: ${runtime.installed}")
        appendLine("Runtime rootfs: ${runtime.rootfsPath.ifEmpty { "(none)" }}")
        appendLine("PRoot: ${runtime.prootPath.ifEmpty { "(not found)" }}")
        appendLine("Workspace count: ${settings.workspaceCount}")
        appendLine("App files: ${context.filesDir.absolutePath}")
        appendLine()
        append(app.container.runtimeManager.runtimeStatusText())
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("About GraphOS", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("GraphOS 0.12.0", style = MaterialTheme.typography.titleLarge)
                Text("A rootless Ubuntu-inspired desktop environment for Android.", style = MaterialTheme.typography.bodyMedium)
                Text("No root. No custom ROM. No systemd. No fake features.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Diagnostics", style = MaterialTheme.typography.titleMedium)
                Text(report, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(report)); vm.notify("Copied", "Diagnostics copied to clipboard") }) {
                    Text("Copy diagnostics")
                }
            }
        }
    }
}
