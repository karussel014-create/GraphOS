package com.graphos.app.apps.calculator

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

@Composable
fun CalculatorApp() {
    var expression by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("0") }
    var history by remember { mutableStateOf(listOf<String>()) }
    val buttons = listOf(
        listOf("C", "(", ")", "⌫"),
        listOf("7", "8", "9", "/"),
        listOf("4", "5", "6", "*"),
        listOf("1", "2", "3", "-"),
        listOf("0", ".", "%", "+"),
        listOf("=")
    )

    fun append(v: String) { expression += v }
    fun evaluate() {
        val expr = expression.trim()
        if (expr.isEmpty()) return
        val r = safeEval(expr)
        result = r.fold(onSuccess = { it }, onFailure = { "Error: ${it.message}" })
        if (r.isSuccess) history = (listOf("$expr = ${r.getOrNull()}") + history).take(20)
    }

    Column(Modifier.fillMaxSize().padding(12.dp)) {
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(expression.ifEmpty { "0" }, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                Text(result, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(8.dp))
        buttons.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { label ->
                    val mod = Modifier.weight(if (label == "=") 4f else 1f).padding(vertical = 4.dp)
                    val action = {
                        when (label) {
                            "C" -> { expression = ""; result = "0" }
                            "⌫" -> if (expression.isNotEmpty()) expression = expression.dropLast(1)
                            "=" -> evaluate()
                            else -> append(label)
                        }
                    }
                    if (label == "=") Button(onClick = action, modifier = mod) { Text(label) }
                    else OutlinedButton(onClick = action, modifier = mod) { Text(label) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("History", style = MaterialTheme.typography.titleSmall)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            history.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

private fun safeEval(input: String): Result<String> = runCatching {
    val tokens = tokenize(input.replace("%", "/100"))
    val parser = Parser(tokens)
    val value = parser.parseExpression()
    if (!parser.atEnd()) error("Unexpected token")
    value.stripTrailingZeros().toPlainString().ifEmpty { "0" }
}

private sealed class Tok {
    data class Num(val v: BigDecimal) : Tok()
    data class Op(val c: Char) : Tok()
    object LParen : Tok()
    object RParen : Tok()
}

private fun tokenize(s: String): List<Tok> {
    val out = mutableListOf<Tok>()
    var i = 0
    while (i < s.length) {
        val c = s[i]
        when {
            c.isWhitespace() -> i++
            c.isDigit() || c == '.' -> {
                val start = i
                i++
                while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
                out += Tok.Num(BigDecimal(s.substring(start, i)))
            }
            c in "+-*/" -> { out += Tok.Op(c); i++ }
            c == '(' -> { out += Tok.LParen; i++ }
            c == ')' -> { out += Tok.RParen; i++ }
            else -> error("Invalid char '$c'")
        }
    }
    return out
}

private class Parser(private val t: List<Tok>) {
    var i = 0
    fun atEnd() = i >= t.size
    private fun peek() = t.getOrNull(i)
    private fun eat() = t[i++]

    fun parseExpression(): BigDecimal {
        var v = parseTerm()
        while (true) {
            val p = peek()
            if (p is Tok.Op && (p.c == '+' || p.c == '-')) {
                eat()
                val r = parseTerm()
                v = if (p.c == '+') v + r else v - r
            } else break
        }
        return v
    }

    private fun parseTerm(): BigDecimal {
        var v = parseFactor()
        while (true) {
            val p = peek()
            if (p is Tok.Op && (p.c == '*' || p.c == '/')) {
                eat()
                val r = parseFactor()
                v = if (p.c == '*') v.multiply(r) else {
                    if (r.compareTo(BigDecimal.ZERO) == 0) error("Division by zero")
                    v.divide(r, MathContext(16, RoundingMode.HALF_UP))
                }
            } else break
        }
        return v
    }

    private fun parseFactor(): BigDecimal {
        val p = peek() ?: error("Unexpected end")
        return when (p) {
            is Tok.Op -> {
                if (p.c == '+') { eat(); parseFactor() }
                else if (p.c == '-') { eat(); parseFactor().negate() }
                else error("Unexpected operator")
            }
            is Tok.LParen -> {
                eat()
                val v = parseExpression()
                val n = peek()
                if (n !is Tok.RParen) error("Missing )")
                eat()
                v
            }
            is Tok.Num -> { eat(); p.v }
            is Tok.RParen -> error("Unexpected )")
        }
    }
}
