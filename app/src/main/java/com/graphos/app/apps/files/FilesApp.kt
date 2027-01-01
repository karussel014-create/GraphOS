package com.graphos.app.apps.files

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.graphos.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

data class FsItem(val name: String, val path: String, val isDir: Boolean, val size: Long, val modified: Long)

@Composable
fun FilesApp(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val home = remember { context.filesDir.absolutePath }
    var cwd by remember { mutableStateOf(home) }
    var items by remember { mutableStateOf(listOf<FsItem>()) }
    var selected by remember { mutableStateOf<FsItem?>(null) }
    var newFolderName by remember { mutableStateOf("") }
    var renameName by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("GraphOS home: $home") }

    fun refresh(filter: String = query) {
        val dir = File(cwd)
        val q = filter.trim().lowercase()
        val list = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?.map { FsItem(it.name, it.absolutePath, it.isDirectory, if (it.isFile) it.length() else 0L, it.lastModified()) }
            ?.filter { q.isBlank() || it.name.lowercase().contains(q) }
            ?: emptyList()
        items = list
        status = "Items: ${list.size}" + if (q.isNotBlank()) " (filtered)" else ""
    }

    LaunchedEffect(cwd) { refresh() }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "imported.bin"
                val dest = File(cwd, name)
                context.contentResolver.openInputStream(uri).use { input ->
                    dest.outputStream().use { out -> input?.copyTo(out) }
                }
                launch(Dispatchers.Main) { status = "Imported to ${dest.absolutePath}"; refresh() }
            }.onFailure { e -> launch(Dispatchers.Main) { status = "Import failed: ${e.message}" } }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri: Uri? ->
        val src = selected ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            runCatching {
                val f = File(src.path)
                if (!f.isFile) error("Select a file to export")
                context.contentResolver.openOutputStream(uri).use { out ->
                    f.inputStream().use { input -> input.copyTo(out!!) }
                }
                launch(Dispatchers.Main) { status = "Exported ${f.name}" }
            }.onFailure { e -> launch(Dispatchers.Main) { status = "Export failed: ${e.message}" } }
        }
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Text("Graph Files", style = MaterialTheme.typography.headlineSmall)
        Text(cwd, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val parent = File(cwd).parentFile
                if (parent != null && parent.absolutePath.startsWith(context.filesDir.parentFile?.absolutePath ?: context.filesDir.absolutePath)) {
                    cwd = parent.absolutePath
                }
            }) { Text("Up") }
            OutlinedButton(onClick = { cwd = home }) { Text("Home") }
            OutlinedButton(onClick = { refresh() }) { Text("Refresh") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Import (SAF)") }
            OutlinedButton(onClick = { if (selected != null) exportLauncher.launch(selected!!.name) else status = "Select a file first" }) { Text("Export (SAF)") }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it; refresh(it) }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("Search in folder") })
            OutlinedButton(onClick = { query = ""; refresh("") }) { Text("Clear") }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = newFolderName, onValueChange = { newFolderName = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("New folder") })
            Button(onClick = {
                val name = newFolderName.trim()
                if (name.isEmpty()) return@Button
                val ok = File(cwd, name).mkdirs()
                status = if (ok) "Folder created" else "Could not create folder"
                newFolderName = ""; refresh()
            }) { Text("Create") }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(value = renameName, onValueChange = { renameName = it }, modifier = Modifier.weight(1f), singleLine = true, placeholder = { Text("Rename selected to") })
            OutlinedButton(onClick = {
                val src = selected ?: run { status = "Select an item first"; return@OutlinedButton }
                val name = renameName.trim(); if (name.isEmpty()) { status = "Enter new name"; return@OutlinedButton }
                val dst = File(File(src.path).parentFile, name)
                val ok = File(src.path).renameTo(dst)
                status = if (ok) "Renamed to ${dst.name}" else "Rename failed"
                if (ok) selected = FsItem(dst.name, dst.absolutePath, dst.isDirectory, if (dst.isFile) dst.length() else 0L, dst.lastModified())
                refresh()
            }) { Text("Rename") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val src = selected ?: run { status = "Select an item first"; return@OutlinedButton }
                val f = File(src.path); val dst = File(cwd, f.name + ".copy")
                runCatching { if (f.isDirectory) error("Folder copy not supported in this build"); f.copyTo(dst, overwrite = false) }
                    .onSuccess { status = "Copied to ${dst.name}"; refresh() }
                    .onFailure { status = "Copy failed: ${it.message}" }
            }) { Text("Copy") }
            OutlinedButton(onClick = {
                val src = selected ?: run { status = "Select an item first"; return@OutlinedButton }
                val f = File(src.path); val dst = File(cwd, f.name)
                if (dst.absolutePath == f.absolutePath) { status = "Item is already here"; return@OutlinedButton }
                val ok = f.renameTo(dst)
                status = if (ok) "Moved ${dst.name}" else "Move failed"
                if (ok) selected = FsItem(dst.name, dst.absolutePath, dst.isDirectory, if (dst.isFile) dst.length() else 0L, dst.lastModified())
                refresh()
            }) { Text("Move here") }
            OutlinedButton(onClick = {
                val src = selected ?: run { status = "Select an item first"; return@OutlinedButton }
                val f = File(src.path)
                status = "Name: ${f.name}\nPath: ${f.absolutePath}\nType: ${if (f.isDirectory) "Folder" else "File"}\nSize: ${if (f.isFile) f.length() else 0} bytes\nModified: ${java.util.Date(f.lastModified())}"
            }) { Text("Info") }
            OutlinedButton(onClick = {
                val src = selected ?: run { status = "Select an item first"; return@OutlinedButton }
                val f = File(src.path)
                val ok = if (f.isDirectory) f.deleteRecursively() else f.delete()
                status = if (ok) "Deleted ${src.name}" else "Delete failed"
                if (ok) selected = null
                refresh()
            }) { Text("Delete") }
        }
        Spacer(Modifier.height(8.dp))
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize()) {
            items(items, key = { it.path }) { item ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        selected = item
                        if (item.isDir) cwd = item.path else renameName = item.name
                    }.padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text((if (item.isDir) "📁 " else "📄 ") + item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (item.isDir) "Folder" else "${item.size} bytes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (selected?.path == item.path) {
                        Text("Selected", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
