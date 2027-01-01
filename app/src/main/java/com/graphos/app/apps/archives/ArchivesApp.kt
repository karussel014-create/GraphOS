package com.graphos.app.apps.archives

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.graphos.app.core.Core
import com.graphos.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun ArchivesApp(vm: AppViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("Select an archive to extract, or a folder to archive.") }
    var busy by remember { mutableStateOf(false) }
    var archiveUri by remember { mutableStateOf<Uri?>(null) }
    var archiveName by remember { mutableStateOf("") }
    var createSourceUri by remember { mutableStateOf<Uri?>(null) }
    var createExt by remember { mutableStateOf(".tar.gz") }

    val createOutputLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { outUri: Uri? ->
        val src = createSourceUri
        if (src == null || outUri == null) return@rememberLauncherForActivityResult
        val format = ArchiveEngine.inspectName(outUri.lastPathSegment.orEmpty()) ?: "TAR.GZ"
        busy = true
        status = "Creating $format archive..."
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val out = context.contentResolver.openOutputStream(outUri)
                    ?: error("Could not open output document")
                val count = out.use { stream ->
                    ArchiveEngine.createFromSaf(context, src, stream, format) { n ->
                        scope.launch(Dispatchers.Main) { status = "Creating $format archive... ($n entries)" }
                    }
                }
                "Created archive with $count entries (${format})."
            }
            withContext(Dispatchers.Main) {
                status = result.fold(onSuccess = { it }, onFailure = { "Create failed: ${it.message}" })
                busy = false
                createSourceUri = null
            }
        }
    }

    val pickCreateSourceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { srcUri: Uri? ->
        if (srcUri == null) return@rememberLauncherForActivityResult
        createSourceUri = srcUri
        createOutputLauncher.launch("graphos-archive$createExt")
    }

    val pickExtractDestLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { destUri: Uri? ->
        val src = archiveUri ?: return@rememberLauncherForActivityResult
        if (destUri == null) return@rememberLauncherForActivityResult
        busy = true
        status = "Extracting $archiveName..."
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val work = File(context.filesDir, "archives").apply { mkdirs() }
                val safe = Core.sanitizeRelativePath(archiveName) ?: "archive.bin"
                val local = File(work, "in-${System.currentTimeMillis()}-$safe")
                context.contentResolver.openInputStream(src).use { input ->
                    check(input != null) { "Could not open archive" }
                    local.outputStream().use { input.copyTo(it) }
                }
                val staging = File(work, "stage-${System.currentTimeMillis()}")
                val report = ArchiveEngine.extractToStaging(local, staging) { n ->
                    scope.launch(Dispatchers.Main) { status = "Inspecting $archiveName... ($n entries)" }
                }
                val (copied, conflicts) = ArchiveEngine.exportStagingToSaf(
                    context, staging, destUri
                ) { n ->
                    scope.launch(Dispatchers.Main) { status = "Extracting... ($n files written)" }
                }
                staging.deleteRecursively()
                local.delete()
                buildString {
                    append("Extracted $copied files from $archiveName.")
                    appendLine()
                    append("Entries: ${report.entries}, rejected: ${report.skipped}, existing conflicts skipped: $conflicts")
                    if (report.warnings.isNotEmpty()) {
                        appendLine()
                        append(report.warnings.take(6).joinToString("\n"))
                        if (report.warnings.size > 6) append("\n(+${report.warnings.size - 6} more)")
                    }
                }
            }
            withContext(Dispatchers.Main) {
                status = result.fold(onSuccess = { it }, onFailure = { "Extract failed: ${it.message}" })
                busy = false
            }
        }
    }

    val pickArchiveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "archive"
        val format = ArchiveEngine.inspectName(name)
        archiveUri = uri
        archiveName = name
        status = if (format != null) {
            "Selected: $name ($format). Now choose a destination folder."
        } else {
            "Selected: $name — unsupported format. Use .tar, .tar.gz, .tgz, .tar.xz, .txz or .zip."
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Archive Manager", style = MaterialTheme.typography.headlineSmall)
        Text(
            "Safe extraction and creation for .tar, .tar.gz, .tgz, .tar.xz, .txz and .zip. " +
                "Every entry is validated by the GraphOS core before writing; existing files are never silently overwritten.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Extract", style = MaterialTheme.typography.titleMedium)
                Text("Selected: ${archiveName.ifEmpty { "(none)" }}", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = {
                        pickArchiveLauncher.launch(arrayOf("*/*"))
                    }) { Text("Pick archive") }
                    Button(
                        enabled = !busy && archiveUri != null && ArchiveEngine.inspectName(archiveName) != null,
                        onClick = { pickExtractDestLauncher.launch(null) }
                    ) { Text("Extract to...") }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Create", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = {
                        createExt = ".tar.gz"
                        pickCreateSourceLauncher.launch(null)
                    }) { Text("Folder → .tar.gz") }
                    OutlinedButton(enabled = !busy, onClick = {
                        createExt = ".zip"
                        pickCreateSourceLauncher.launch(null)
                    }) { Text("Folder → .zip") }
                }
                Text(
                    "Both buttons create from a SAF folder; choose the output name/extension in the save dialog.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Text(status, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall)
        }
    }
}
