package com.graphos.app.apps.software

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SoftwareApp(vm: AppViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as GraphOSApp
    val runtime by vm.runtimeState.collectAsState()
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("Package operations use the installed Ubuntu runtime (apt/dpkg). No fake catalog.") }
    var busy by remember { mutableStateOf(false) }

    fun safePackage(raw: String): String? {
        val q = raw.trim()
        return if (Core.validatePackageName(q)) q else {
            output = "Invalid package name: '$q'. Use letters, digits, '.', '+' and '-' only."
            null
        }
    }

    fun run(label: String, cmd: String) {
        if (!runtime.installed) { output = "Runtime not installed. Install Ubuntu in Runtime Manager first."; return }
        busy = true
        output = "$label\n$ $cmd\n\nRunning..."
        scope.launch {
            val res = withContext(Dispatchers.IO) { app.container.runtimeManager.runInRuntime(cmd, timeoutMs = 120000) }
            output = "$label\n$ $cmd\n\n${res.output}\n${if (res.ok) "[ok]" else "[error exit=${res.exitCode}] ${res.error}"}"
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Software Center", style = MaterialTheme.typography.headlineSmall)
        Text("Real apt/dpkg frontend. Requires installed Ubuntu runtime and network for repo actions.", style = MaterialTheme.typography.bodySmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Package name / search") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = !busy, onClick = { run("Update package lists", "apt-get update") }) { Text("apt update") }
                    OutlinedButton(enabled = !busy, onClick = { run("Installed packages", "dpkg -l | head -n 60") }) { Text("List installed") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy && query.isNotBlank(), onClick = {
                        safePackage(query)?.let { q -> run("Search", "apt-cache search $q | head -n 40") }
                    }) { Text("Search") }
                    OutlinedButton(enabled = !busy && query.isNotBlank(), onClick = {
                        safePackage(query)?.let { q -> run("Show package", "apt-cache show $q | sed -n '1,40p'") }
                    }) { Text("Details") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy && query.isNotBlank(), onClick = {
                        safePackage(query)?.let { q ->
                            run("Install (noninteractive)", "DEBIAN_FRONTEND=noninteractive apt-get install -y $q")
                        }
                    }) { Text("Install") }
                    OutlinedButton(enabled = !busy && query.isNotBlank(), onClick = {
                        safePackage(query)?.let { q ->
                            run("Remove", "DEBIAN_FRONTEND=noninteractive apt-get remove -y $q")
                        }
                    }) { Text("Remove") }
                }
            }
        }
        Text("Output", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            Text(output, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}
