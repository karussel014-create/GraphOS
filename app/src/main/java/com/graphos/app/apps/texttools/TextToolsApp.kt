package com.graphos.app.apps.texttools

import android.util.Base64
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

private enum class TextMode(val label: String) {
    HASH_SHA256("SHA-256"),
    HASH_SHA1("SHA-1"),
    HASH_MD5("MD5"),
    BASE64_ENC("Base64 Encode"),
    BASE64_DEC("Base64 Decode"),
    URL_ENC("URL Encode"),
    URL_DEC("URL Decode"),
    UPPER("UPPERCASE"),
    LOWER("lowercase"),
    REVERSE("Reverse"),
    SORT("Sort lines"),
    DEDUP("Dedupe lines"),
    STATS("Stats")
}

private fun shaHex(text: String, algo: String): String {
    val digest = MessageDigest.getInstance(algo).digest(text.toByteArray(StandardCharsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
}

private fun applyMode(input: String, mode: TextMode): String = runCatching {
    when (mode) {
        TextMode.HASH_SHA256 -> shaHex(input, "SHA-256")
        TextMode.HASH_SHA1 -> shaHex(input, "SHA-1")
        TextMode.HASH_MD5 -> shaHex(input, "MD5")
        TextMode.BASE64_ENC -> Base64.encodeToString(input.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)
        TextMode.BASE64_DEC -> String(Base64.decode(input.trim(), Base64.DEFAULT), StandardCharsets.UTF_8)
        TextMode.URL_ENC -> URLEncoder.encode(input, "UTF-8")
        TextMode.URL_DEC -> URLDecoder.decode(input, "UTF-8")
        TextMode.UPPER -> input.uppercase(Locale.ROOT)
        TextMode.LOWER -> input.lowercase(Locale.ROOT)
        TextMode.REVERSE -> input.reversed()
        TextMode.SORT -> input.lines().sorted().joinToString("\n")
        TextMode.DEDUP -> input.lines().distinct().joinToString("\n")
        TextMode.STATS -> {
            val bytes = input.toByteArray(StandardCharsets.UTF_8).size
            val lines = if (input.isEmpty()) 0 else input.lines().size
            val words = input.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
            "Characters: ${input.length}\nUTF-8 bytes: $bytes\nLines: $lines\nWords: $words\nNon-whitespace chars: ${input.count { !it.isWhitespace() }}"
        }
    }
}.getOrElse { "Error: ${it.message ?: "invalid input for this operation"}" }

@Composable
fun TextToolsApp() {
    var mode by remember { mutableStateOf(TextMode.HASH_SHA256) }
    var input by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val result = remember(input, mode) { applyMode(input, mode) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Text Tools", style = MaterialTheme.typography.headlineSmall)

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextMode.entries.forEach { m ->
                FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
            maxLines = 10,
            label = { Text("Input text") },
            placeholder = { Text("Type or paste text here...") }
        )

        Text("Output (${mode.label})", style = MaterialTheme.typography.titleMedium)
        Card(Modifier.fillMaxWidth()) {
            SelectionContainer {
                Text(
                    text = result,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { clipboard.setText(AnnotatedString(result)) }) { Text("Copy result") }
            OutlinedButton(onClick = { input = result }) { Text("Use as input") }
            OutlinedButton(onClick = { input = "" }) { Text("Clear") }
        }
    }
}
