package com.graphos.app.apps.disks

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.graphos.app.GraphOSApp
import com.graphos.app.ui.AppViewModel

@Composable
fun DisksApp(vm: AppViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as GraphOSApp
    var report by remember { mutableStateOf(app.container.storageManager.storageReport()) }
    var status by remember { mutableStateOf("") }

    fun fmt(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        val gb = mb / 1024.0
        return if (gb >= 1) String.format("%.2f GB", gb) else String.format("%.1f MB", mb)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Disks & Storage", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("App-private storage (scoped)", style = MaterialTheme.typography.titleMedium)
                Text("Total: ${fmt(report.totalBytes)}")
                Text("Available: ${fmt(report.availableBytes)}")
                Text("Used: ${fmt(report.usedBytes)}")
                Text("App files: ${fmt(report.appFilesBytes)}")
                Text("Runtime: ${fmt(report.runtimeBytes)}")
                Text("Cache: ${fmt(report.cacheBytes)}")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val freed = app.container.storageManager.clearCache()
                report = app.container.storageManager.storageReport()
                status = "Cleared cache (${fmt(freed)})."
                vm.notify("Storage", status)
            }) { Text("Clear cache") }
            OutlinedButton(onClick = { report = app.container.storageManager.storageReport(); status = "Refreshed." }) { Text("Refresh") }
        }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall)
        Text(
            "Note: GraphOS shows app-accessible storage only. It does not partition/format disks or mount system partitions. " +
            "Use SAF import/export for user-selected locations.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
