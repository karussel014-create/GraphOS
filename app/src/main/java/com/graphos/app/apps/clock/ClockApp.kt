package com.graphos.app.apps.clock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ClockApp() {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var swRunning by remember { mutableStateOf(false) }
    var swBase by remember { mutableLongStateOf(0L) }
    var swElapsed by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            if (swRunning) swElapsed = now - swBase
            delay(250)
        }
    }

    val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(now))
    val date = SimpleDateFormat("EEEE, yyyy-MM-dd", Locale.getDefault()).format(Date(now))

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Clock", style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(time, style = MaterialTheme.typography.displayMedium)
                Text(date, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Stopwatch", style = MaterialTheme.typography.titleMedium)
                Text(formatMs(swElapsed), style = MaterialTheme.typography.displaySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        if (!swRunning) { swBase = System.currentTimeMillis() - swElapsed; swRunning = true }
                        else swRunning = false
                    }) { Text(if (swRunning) "Pause" else "Start") }
                    OutlinedButton(onClick = { swRunning = false; swElapsed = 0L }) { Text("Reset") }
                }
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val total = ms.coerceAtLeast(0)
    val s = (total / 1000) % 60
    val m = (total / 60000) % 60
    val h = total / 3600000
    val cs = (total / 10) % 100
    return "%02d:%02d:%02d.%02d".format(h, m, s, cs)
}
