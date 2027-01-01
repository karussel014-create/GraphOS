package com.graphos.app.apps.monitor

import android.os.Debug
import android.os.Process
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.graphos.app.ui.AppViewModel
import kotlinx.coroutines.delay

@Composable
fun MonitorApp(vm: AppViewModel) {
    val runtime by vm.runtimeState.collectAsState()
    val windows by vm.windows.collectAsState()
    val tasks by vm.tasks.collectAsState()
    var memMb by remember { mutableStateOf(0L) }
    var nativeMb by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            val info = Debug.MemoryInfo()
            Debug.getMemoryInfo(info)
            memMb = info.totalPss.toLong() / 1024L
            nativeMb = Debug.getNativeHeapAllocatedSize() / (1024L * 1024L)
            delay(2000)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("System Monitor", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("App process (actual)", style = MaterialTheme.typography.titleMedium)
                Text("PID: ${Process.myPid()}")
                Text("App PSS memory: ${memMb} MB")
                Text("Native PSS: ${nativeMb} MB")
                Text("Threads: ${Thread.activeCount()}")
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("GraphOS runtime", style = MaterialTheme.typography.titleMedium)
                Text("Installed: ${runtime.installed}")
                Text("Ubuntu: ${runtime.ubuntuVersion.ifEmpty { "Unknown" }}")
                Text("Rootfs: ${runtime.rootfsPath.ifEmpty { "(none)" }}")
                Text("PRoot: ${runtime.prootPath.ifEmpty { "(not found)" }}")
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Windows / tasks", style = MaterialTheme.typography.titleMedium)
                Text("Open windows: ${windows.size}")
                Text("Running tasks: ${tasks.count { it.running }}")
                windows.take(10).forEach { w -> Text("- ${w.title} [ws ${w.workspace + 1}] ${if (w.isMinimized) "(minimized)" else ""}", style = MaterialTheme.typography.bodySmall) }
            }
        }
        OutlinedButton(onClick = { vm.refreshRuntimeState() }) { Text("Refresh runtime state") }
        Text("Scope note: shows GraphOS-owned/app-visible metrics only. Android restricts system-wide process visibility.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
