package com.graphos.app.apps.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.graphos.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NotesApp(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dir = remember { File(context.filesDir, "notes").apply { mkdirs() } }
    var notes by remember { mutableStateOf(listOf<File>()) }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<File?>(null) }
    var status by remember { mutableStateOf("") }

    fun refresh() { notes = dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList() }
    LaunchedEffect(Unit) { refresh() }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Notes", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Note") }, modifier = Modifier.fillMaxWidth().weight(1f, fill = false), minLines = 5)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                val name = (title.ifBlank { "note-${System.currentTimeMillis()}" })
                    .replace(Regex("[^a-zA-Z0-9._ -]"), "_").trim().take(60).ifEmpty { "note" }
                scope.launch(Dispatchers.IO) {
                    val f = selected ?: File(dir, "$name.txt")
                    f.writeText(body)
                    scope.launch(Dispatchers.Main) {
                        selected = f; status = "Saved ${f.name}"; title = f.nameWithoutExtension; refresh()
                        vm.notify("Note saved", f.name)
                    }
                }
            }) { Text(if (selected == null) "Save" else "Update") }
            OutlinedButton(onClick = { selected = null; title = ""; body = ""; status = "New note" }) { Text("New") }
            OutlinedButton(enabled = selected != null, onClick = {
                val f = selected ?: return@OutlinedButton
                scope.launch(Dispatchers.IO) { f.delete(); scope.launch(Dispatchers.Main) { selected = null; title = ""; body = ""; status = "Deleted"; refresh() } }
            }) { Text("Delete") }
        }
        if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Saved notes (${notes.size})", style = MaterialTheme.typography.titleMedium)
        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(notes) { _, f ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(f.nameWithoutExtension, style = MaterialTheme.typography.titleSmall)
                        Text(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(f.lastModified())), style = MaterialTheme.typography.labelSmall)
                        OutlinedButton(onClick = {
                            scope.launch(Dispatchers.IO) {
                                val text = runCatching { f.readText() }.getOrDefault("")
                                scope.launch(Dispatchers.Main) { selected = f; title = f.nameWithoutExtension; body = text; status = "Loaded ${f.name}" }
                            }
                        }) { Text("Open") }
                    }
                }
            }
        }
    }
}
