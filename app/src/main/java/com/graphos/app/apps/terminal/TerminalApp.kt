package com.graphos.app.apps.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.graphos.app.GraphOSApp
import com.graphos.app.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.TimeUnit

private class ShellSession(private val app: GraphOSApp, val name: String) {
    var process: Process? = null
    var writer: BufferedWriter? = null
    val output = StringBuilder()
    var running = false

    fun start(onOutput: (String) -> Unit, onExit: (Int) -> Unit) {
        if (running) return
        val pb = app.container.runtimeManager.buildShellProcess(null)
        val p = pb.start()
        process = p
        writer = BufferedWriter(OutputStreamWriter(p.outputStream))
        running = true
        Thread {
            try {
                BufferedReader(InputStreamReader(p.inputStream)).use { r ->
                    val buf = CharArray(1024)
                    var n: Int
                    while (r.read(buf).also { n = it } != -1) {
                        val chunk = String(buf, 0, n)
                        synchronized(output) {
                            output.append(chunk)
                            if (output.length > 16000) output.delete(0, output.length - 12000)
                        }
                        onOutput(chunk)
                    }
                }
            } catch (_: Exception) {}
            val code = try { p.waitFor() } catch (_: Exception) { -1 }
            running = false
            onExit(code)
        }.start()
    }

    fun send(line: String) {
        try {
            writer?.write(line)
            writer?.write("\n")
            writer?.flush()
        } catch (_: Exception) {}
    }

    fun stop() {
        try { writer?.write("exit\n"); writer?.flush() } catch (_: Exception) {}
        try { process?.waitFor(300, TimeUnit.MILLISECONDS) } catch (_: Exception) {}
        try { process?.destroy() } catch (_: Exception) {}
        running = false
    }
}

private class TerminalTab(val id: Int, val session: ShellSession, var screen: String = "", var history: List<String> = emptyList(), var historyIndex: Int = -1)

@Composable
fun TerminalApp(vm: AppViewModel) {
    val context = LocalContext.current
    val app = context.applicationContext as GraphOSApp
    val runtime by vm.runtimeState.collectAsState()
    val settings by vm.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    val tabs = remember { mutableStateListOf<TerminalTab>() }
    var activeTab by remember { mutableIntStateOf(0) }
    var tabSeq by remember { mutableIntStateOf(1) }
    val scroll = rememberScrollState()

    fun append(tab: TerminalTab, text: String) {
        tab.screen = (tab.screen + text).takeLast(16000)
    }

    // initialize first tab
    LaunchedEffect(Unit) {
        if (tabs.isEmpty()) {
            val t = TerminalTab(id = tabSeq++, session = ShellSession(app, "Shell 1"))
            tabs.add(t)
            activeTab = 0
            append(t, "GraphOS Terminal (${if (runtime.installed) "Ubuntu runtime" else "Android shell"})\n")
            append(t, "Type commands below. Examples: ls, pwd, echo hello, uname -a\n\n")
            t.session.start(
                onOutput = { chunk ->
                    val idx = tabs.indexOfFirst { it.id == t.id }
                    if (idx >= 0) {
                        val cur = tabs[idx]
                        tabs[idx] = cur.copyState(screen = (cur.screen + chunk).takeLast(16000))
                        if (activeTab == idx) { /* scroll handled below */ }
                    }
                },
                onExit = { code ->
                    val idx = tabs.indexOfFirst { it.id == t.id }
                    if (idx >= 0) {
                        val cur = tabs[idx]
                        tabs[idx] = cur.copyState(screen = (cur.screen + "\n[session exited: $code]\n").takeLast(16000))
                    }
                }
            )
        }
    }

    val tab = tabs.getOrNull(activeTab)

    fun runCommand(cmd: String) {
        val t = tab ?: return
        if (cmd.isBlank()) return
        if (t.history.lastOrNull() != cmd) t.history = (t.history + cmd).takeLast(100)
        t.historyIndex = -1
        tabs[activeTab] = t.copyState(screen = (t.screen + "$ $cmd\n").takeLast(16000))
        t.session.send(cmd)
        input = ""
    }

    fun restartCurrent() {
        val t = tab ?: return
        t.session.stop()
        val newSession = ShellSession(app, t.session.name)
        val newTab = TerminalTab(id = t.id, session = newSession, screen = t.screen + "\n[restarting session]\n")
        tabs[activeTab] = newTab
        newSession.start(
            onOutput = { chunk ->
                val idx = tabs.indexOfFirst { it.id == newTab.id }
                if (idx >= 0) { val cur = tabs[idx]; tabs[idx] = cur.copyState(screen = (cur.screen + chunk).takeLast(16000)) }
            },
            onExit = { code ->
                val idx = tabs.indexOfFirst { it.id == newTab.id }
                if (idx >= 0) { val cur = tabs[idx]; tabs[idx] = cur.copyState(screen = (cur.screen + "\n[session exited: $code]\n").takeLast(16000)) }
            }
        )
    }

    fun addTab() {
        val id = tabSeq++
        val t = TerminalTab(id = id, session = ShellSession(app, "Shell $id"))
        tabs.add(t)
        activeTab = tabs.lastIndex
        t.session.start(
            onOutput = { chunk ->
                val idx = tabs.indexOfFirst { it2 -> it2.id == id }
                if (idx >= 0) { val cur = tabs[idx]; tabs[idx] = cur.copyState(screen = (cur.screen + chunk).takeLast(16000)) }
            },
            onExit = { code ->
                val idx = tabs.indexOfFirst { it2 -> it2.id == id }
                if (idx >= 0) { val cur = tabs[idx]; tabs[idx] = cur.copyState(screen = (cur.screen + "\n[session exited: $code]\n").takeLast(16000)) }
            }
        )
    }

    fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        tabs[index].session.stop()
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            addTab()
        } else if (activeTab >= tabs.size) activeTab = tabs.lastIndex
    }

    DisposableEffect(Unit) { onDispose { tabs.forEach { it.session.stop() } } }
    LaunchedEffect(tab?.screen?.length) { scroll.animateScrollTo(scroll.maxValue) }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Text("Terminal", style = MaterialTheme.typography.titleLarge)
            OutlinedButton(onClick = { addTab() }) { Text("+ Tab") }
            OutlinedButton(onClick = { tab?.let { tabs[activeTab] = it.copyState(screen = "") } }) { Text("Clear") }
            OutlinedButton(onClick = { restartCurrent() }) { Text("Restart") }
            OutlinedButton(onClick = { tab?.session?.stop() }) { Text("Stop") }
            OutlinedButton(onClick = { closeTab(activeTab) }) { Text("Close tab") }
            OutlinedButton(onClick = { runCommand("uname -a && pwd && echo USER=\$USER && echo SHELL=\$SHELL") }) { Text("Sysinfo") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            tabs.forEachIndexed { i, t ->
                FilterChip(selected = i == activeTab, onClick = { activeTab = i }, label = { Text(t.session.name) })
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Runtime: ${if (runtime.installed) "Ubuntu rootfs detected" else "Android shell fallback"} | Font: ${settings.terminalFontSize}sp | Health: ${runtime.lastHealthCheck}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        SelectionContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Text(
                text = tab?.screen ?: "",
                modifier = Modifier.fillMaxSize().background(Color(0xFF101315)).padding(10.dp).verticalScroll(scroll).horizontalScroll(rememberScrollState()),
                color = Color(0xFFD8E6E1),
                fontFamily = FontFamily.Monospace,
                fontSize = settings.terminalFontSize.sp,
                lineHeight = (settings.terminalFontSize + 5).sp
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = {
                val t = tab ?: return@OutlinedButton
                if (t.history.isNotEmpty()) {
                    val idx = if (t.historyIndex < 0) t.history.lastIndex else (t.historyIndex - 1).coerceAtLeast(0)
                    t.historyIndex = idx
                    input = t.history[idx]
                }
            }) { Text("History") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                singleLine = true,
                placeholder = { Text("Enter command (Up/Down for history)") },
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSend = { runCommand(input) }
                ),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Send
                ),
                modifier = Modifier.weight(1f).onKeyEvent { event ->
                    val t = tab ?: return@onKeyEvent false
                    if (t.history.isEmpty()) return@onKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                            val idx = if (t.historyIndex < 0) t.history.lastIndex else (t.historyIndex - 1).coerceAtLeast(0)
                            t.historyIndex = idx
                            input = t.history[idx]
                            true
                        }
                        android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (t.historyIndex < 0) return@onKeyEvent false
                            val next = t.historyIndex + 1
                            if (next >= t.history.size) { t.historyIndex = -1; input = "" } else { t.historyIndex = next; input = t.history[next] }
                            true
                        }
                        else -> false
                    }
                }
            )
            Button(onClick = { runCommand(input) }) { Text("Run") }
        }
    }
}

private fun TerminalTab.copyState(screen: String = this.screen, history: List<String> = this.history, historyIndex: Int = this.historyIndex): TerminalTab {
    return TerminalTab(id = id, session = session, screen = screen, history = history, historyIndex = historyIndex)
}
