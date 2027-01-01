package com.graphos.app.apps.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.graphos.app.data.AccentColor
import com.graphos.app.data.AppKind
import com.graphos.app.ui.AppViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsApp(vm: AppViewModel) {
    val settings by vm.settings.collectAsState()
    val runtime by vm.runtimeState.collectAsState()
    var customHex by remember(settings.customAccentHex) { mutableStateOf(settings.customAccentHex) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                SettingSwitch("Dark theme", settings.darkTheme) { v -> vm.updateSettings { it.copy(darkTheme = v) } }
                SettingSwitch("Reduced motion", settings.reducedMotion) { v -> vm.updateSettings { it.copy(reducedMotion = v) } }
                SettingSwitch("Show desktop icons", settings.showDesktopIcons) { v -> vm.updateSettings { it.copy(showDesktopIcons = v) } }
                Text("Accent", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentColor.entries.forEach { accent ->
                        OutlinedButton(onClick = { vm.updateSettings { it.copy(accentColor = accent) } }, enabled = settings.accentColor != accent) {
                            Text(accent.label)
                        }
                    }
                }
                if (settings.accentColor == AccentColor.CUSTOM) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = customHex, onValueChange = { customHex = it }, label = { Text("Custom accent (#RRGGBB)") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = { vm.updateSettings { it.copy(customAccentHex = customHex.trim()) } }) { Text("Apply") }
                    }
                }
                Text("Icon theme", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("yaru" to "Yaru", "graphos" to "GraphOS").forEach { (id, label) ->
                        OutlinedButton(onClick = { vm.updateSettings { it.copy(iconTheme = id) } }, enabled = settings.iconTheme != id) { Text(label) }
                    }
                }
                Text("Wallpaper", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("graphite", "ocean", "sunset", "forest", "aubergine", "ubuntu").forEach { wp ->
                        OutlinedButton(onClick = { vm.updateSettings { it.copy(wallpaperId = wp) } }, enabled = settings.wallpaperId != wp) {
                            Text(wp.replaceFirstChar { it.uppercase() })
                        }
                    }
                }
                Text("Theme preset: ${settings.themeName}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.updateSettings { it.copy(themeName = "graphos-default", darkTheme = true, accentColor = AccentColor.TEAL, wallpaperId = "graphite", iconTheme = "yaru") } }) { Text("GraphOS Default") }
                    OutlinedButton(onClick = { vm.updateSettings { it.copy(themeName = "ubuntu-yaru", darkTheme = true, accentColor = AccentColor.ORANGE, wallpaperId = "aubergine", iconTheme = "yaru") } }) { Text("Ubuntu Yaru") }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Desktop", style = MaterialTheme.typography.titleMedium)
                Text("Workspaces: ${settings.workspaceCount} (active ${settings.activeWorkspace + 1})")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.addWorkspace() }) { Text("Add workspace") }
                    OutlinedButton(onClick = {
                        vm.updateSettings {
                            val newCount = (it.workspaceCount - 1).coerceAtLeast(1)
                            val newActive = minOf(it.activeWorkspace, (newCount - 1).coerceAtLeast(0))
                            it.copy(workspaceCount = newCount, activeWorkspace = newActive)
                        }
                    }) { Text("Remove") }
                }
                SettingSwitch("Dock auto-hide (visual preference)", settings.dockAutoHide) { v -> vm.updateSettings { it.copy(dockAutoHide = v) } }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Runtime / Ubuntu", style = MaterialTheme.typography.titleMedium)
                Text("Installed: ${if (runtime.installed) "Yes" else "No"}")
                Text("Rootfs: ${runtime.rootfsPath.ifEmpty { "Not configured" }}", style = MaterialTheme.typography.bodySmall)
                Text("Ubuntu: ${runtime.ubuntuVersion.ifEmpty { "Unknown" }}", style = MaterialTheme.typography.bodySmall)
                Text("Health: ${runtime.lastHealthCheck}", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.openApp(AppKind.RUNTIME) }) { Text("Open Runtime Manager") }
                    OutlinedButton(onClick = { vm.runHealthCheck() }) { Text("Health check") }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("About", style = MaterialTheme.typography.titleMedium)
                Text("GraphOS 0.12.0")
                Text("Rootless Ubuntu-inspired desktop environment for Android. Ubuntu userspace via PRoot when installed.", style = MaterialTheme.typography.bodySmall)
                Text("No root required. No paid APIs. No mandatory account.", style = MaterialTheme.typography.bodySmall)
                Text("Limits: host Android kernel, no systemd as init, limited mounts/devices, PRoot performance overhead.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
