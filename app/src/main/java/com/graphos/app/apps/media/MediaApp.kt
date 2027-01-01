package com.graphos.app.apps.media

import android.media.MediaPlayer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.graphos.app.ui.AppViewModel

@Composable
fun MediaApp(vm: AppViewModel) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var name by remember { mutableStateOf("No media selected") }
    var status by remember { mutableStateOf("Idle") }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            player?.release()
            val p = MediaPlayer()
            context.contentResolver.openFileDescriptor(uri, "r")?.use { fd ->
                p.setDataSource(fd.fileDescriptor)
            } ?: error("Could not open file")
            p.prepare()
            player = p
            name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "media"
            status = "Ready (${p.duration / 1000}s)"
        }.onFailure { status = "Failed: ${it.message}" }
    }

    DisposableEffect(Unit) { onDispose { player?.release() } }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Media Player", style = MaterialTheme.typography.headlineSmall)
        Text(name)
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { open.launch(arrayOf("audio/*", "video/*")) }) { Text("Open media") }
            OutlinedButton(onClick = { player?.start(); status = "Playing" }) { Text("Play") }
            OutlinedButton(onClick = { player?.pause(); status = "Paused" }) { Text("Pause") }
            OutlinedButton(onClick = { player?.let { it.seekTo(0); it.pause() }; status = "Stopped" }) { Text("Stop") }
        }
        Text("Uses Android MediaPlayer for local SAF-selected media. Codec support depends on device.", style = MaterialTheme.typography.bodySmall)
    }
}
