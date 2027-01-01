package com.graphos.app.apps.runtime

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.graphos.app.GraphOSApp
import com.graphos.app.core.Core
import com.graphos.app.ui.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RuntimeApp(vm: AppViewModel) {
    val runtime by vm.runtimeState.collectAsState()
    val tasks by vm.tasks.collectAsState()
    val context = LocalContext.current
    val app = context.applicationContext as GraphOSApp
    val scope = rememberCoroutineScope()
    var importStatus by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var manifest by remember { mutableStateOf(app.container.runtimeManager.readManifest()) }
    var manifestUrl by remember(manifest) { mutableStateOf(manifest["rootfs.url"].orEmpty()) }
    var manifestSha by remember(manifest) { mutableStateOf(manifest["rootfs.sha256"].orEmpty()) }
    var manifestVersion by remember(manifest) { mutableStateOf(manifest["ubuntu.version"].orEmpty()) }
    var manifestArchive by remember(manifest) { mutableStateOf(manifest["rootfs.archive"].orEmpty()) }
    var manifestStatus by remember { mutableStateOf("") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            importStatus = "Copying rootfs archive into GraphOS..."
            val name = uri.lastPathSegment
            val res = app.container.runtimeManager.importRootfsArchive(uri, name)
            importStatus = res.fold(onSuccess = { it }, onFailure = { "Import failed: ${it.message}" })
            busy = false
            vm.refreshRuntimeState()
            vm.notify("Runtime import", importStatus, isError = res.isFailure)
            if (res.isSuccess) {
                importStatus += "\nExtracting and validating Ubuntu runtime..."
                vm.startRuntimeInstall()
            }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Runtime Manager", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ubuntu runtime (PRoot)", style = MaterialTheme.typography.titleMedium)
                Text("Status: ${if (runtime.installed) "Installed" else "Not installed"}")
                Text("Version: ${runtime.ubuntuVersion.ifEmpty { "Unknown / not set" }}", style = MaterialTheme.typography.bodySmall)
                Text("Rootfs path: ${runtime.rootfsPath.ifEmpty { "(none)" }}", style = MaterialTheme.typography.bodySmall)
                Text("PRoot: ${runtime.prootPath.ifEmpty { "Bundled PRoot not found (reinstall APK)" }}", style = MaterialTheme.typography.bodySmall)
                Text("Core engine: ${Core.engineLabel()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (runtime.lastError != null) Text("Last error: ${runtime.lastError}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.startRuntimeInstall() }) {
                        Text(if (runtime.installed) "Repair / Reinstall" else "Install from local archive")
                    }
                    OutlinedButton(onClick = { vm.runHealthCheck() }) { Text("Health check") }
                    OutlinedButton(onClick = { vm.refreshRuntimeState() }) { Text("Refresh") }
                }

                Button(
                    enabled = !busy,
                    onClick = {
                        importLauncher.launch(
                            arrayOf("application/gzip", "application/x-tar", "application/x-xz", "application/octet-stream", "*/*")
                        )
                    }
                ) {
                    Text("Pick Ubuntu rootfs & Install")
                }

                if (importStatus.isNotBlank()) Text(importStatus, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Quick setup: tap \"Install Ubuntu base (auto)\" to download the official Ubuntu 24.04.3 arm64 base rootfs " +
                    "(SHA-256 verified) and install it automatically. You can also pick a local archive via SAF. " +
                    "GraphOS extracts safely (root-escape checks by the core engine), configures DNS, and validates /bin/bash.\n\n" +
                    "PRoot is bundled inside the APK (libproot.so + libproot-loader.so + libtalloc.so in nativeLibraryDir) " +
                    "so it runs from an executable system-managed location on Android 10–15+. External PRoot binaries copied into app files are blocked by Android exec restrictions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Trusted source manifest", style = MaterialTheme.typography.titleMedium)
                Text("Default is the official Ubuntu 24.04.3 arm64 base image (SHA-256 pinned). You can override with your own trusted URL + SHA-256.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(value = manifestUrl, onValueChange = { manifestUrl = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("rootfs.url (https://...)") })
                OutlinedTextField(value = manifestSha, onValueChange = { manifestSha = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("rootfs.sha256 (64 hex chars)") })
                OutlinedTextField(value = manifestVersion, onValueChange = { manifestVersion = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("ubuntu.version") })
                OutlinedTextField(value = manifestArchive, onValueChange = { manifestArchive = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("rootfs.archive") })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        manifestStatus = app.container.runtimeManager.saveManifest(mapOf(
                            "rootfs.url" to manifestUrl,
                            "rootfs.sha256" to manifestSha,
                            "ubuntu.version" to manifestVersion,
                            "rootfs.archive" to manifestArchive
                        )).fold(onSuccess = { it }, onFailure = { "Save failed: ${it.message}" })
                        manifest = app.container.runtimeManager.readManifest()
                    }) { Text("Save manifest") }
                    OutlinedButton(onClick = { manifestStatus = app.container.runtimeManager.cleanupPartialFiles().fold(onSuccess = { it }, onFailure = { "Cleanup failed: ${it.message}" }) }) { Text("Clean .part files") }
                }
                if (manifestStatus.isNotBlank()) Text(manifestStatus, style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tasks / Logs", style = MaterialTheme.typography.titleMedium)
                if (tasks.isEmpty()) Text("No runtime tasks yet.", style = MaterialTheme.typography.bodySmall)
                tasks.take(10).forEach { t ->
                    Text("${t.title} — ${t.detail}${t.error?.let { " ($it)" } ?: ""}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
