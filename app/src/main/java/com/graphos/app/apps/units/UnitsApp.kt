package com.graphos.app.apps.units

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

private data class UnitDef(val label: String, val symbol: String, val toBase: Double)

private data class UnitCategory(
    val name: String,
    val baseUnit: String,
    val units: List<UnitDef>,
    val isTemperature: Boolean = false
)

private val categories = listOf(
    UnitCategory(
        "Length", "m",
        listOf(
            UnitDef("Millimeters", "mm", 0.001),
            UnitDef("Centimeters", "cm", 0.01),
            UnitDef("Meters", "m", 1.0),
            UnitDef("Kilometers", "km", 1000.0),
            UnitDef("Inches", "in", 0.0254),
            UnitDef("Feet", "ft", 0.3048),
            UnitDef("Yards", "yd", 0.9144),
            UnitDef("Miles", "mi", 1609.344)
        )
    ),
    UnitCategory(
        "Mass", "kg",
        listOf(
            UnitDef("Milligrams", "mg", 0.000001),
            UnitDef("Grams", "g", 0.001),
            UnitDef("Kilograms", "kg", 1.0),
            UnitDef("Metric tons", "t", 1000.0),
            UnitDef("Ounces", "oz", 0.028349523125),
            UnitDef("Pounds", "lb", 0.45359237)
        )
    ),
    UnitCategory(
        "Temperature", "°C",
        listOf(
            UnitDef("Celsius", "°C", 1.0),
            UnitDef("Fahrenheit", "°F", 1.0),
            UnitDef("Kelvin", "K", 1.0)
        ),
        isTemperature = true
    ),
    UnitCategory(
        "Data", "B",
        listOf(
            UnitDef("Bytes", "B", 1.0),
            UnitDef("Kilobytes (KB)", "KB", 1000.0),
            UnitDef("Megabytes (MB)", "MB", 1e6),
            UnitDef("Gigabytes (GB)", "GB", 1e9),
            UnitDef("Terabytes (TB)", "TB", 1e12),
            UnitDef("Kibibytes (KiB)", "KiB", 1024.0),
            UnitDef("Mebibytes (MiB)", "MiB", 1048576.0),
            UnitDef("Gibibytes (GiB)", "GiB", 1073741824.0),
            UnitDef("Bits", "bit", 0.125)
        )
    ),
    UnitCategory(
        "Speed", "m/s",
        listOf(
            UnitDef("Meters/second", "m/s", 1.0),
            UnitDef("Kilometers/hour", "km/h", 1.0 / 3.6),
            UnitDef("Miles/hour", "mph", 0.44704),
            UnitDef("Knots", "kn", 1852.0 / 3600.0)
        )
    ),
    UnitCategory(
        "Volume", "L",
        listOf(
            UnitDef("Milliliters", "mL", 0.001),
            UnitDef("Liters", "L", 1.0),
            UnitDef("Cubic meters", "m³", 1000.0),
            UnitDef("US cups", "cup", 0.2365882365),
            UnitDef("US pints", "pt", 0.473176473),
            UnitDef("US gallons", "gal", 3.785411784)
        )
    )
)

private fun convert(value: Double, from: UnitDef, to: UnitDef, temp: Boolean): Double {
    if (temp) {
        val celsius = when (from.symbol) {
            "°C" -> value
            "°F" -> (value - 32.0) * 5.0 / 9.0
            else -> value - 273.15
        }
        return when (to.symbol) {
            "°C" -> celsius
            "°F" -> celsius * 9.0 / 5.0 + 32.0
            else -> celsius + 273.15
        }
    }
    return value * from.toBase / to.toBase
}

private fun fmt(v: Double): String {
    if (!v.isFinite()) return v.toString()
    if (v != 0.0 && (kotlin.math.abs(v) >= 1e12 || kotlin.math.abs(v) < 1e-6)) {
        return String.format(Locale.US, "%.6e", v)
    }
    return BigDecimal(v).setScale(8, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
}

@Composable
private fun UnitPicker(label: String, units: List<UnitDef>, selected: Int, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { expanded = true }) {
                Text("${units[selected].label} (${units[selected].symbol})", maxLines = 1)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Select unit")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                units.forEachIndexed { idx, u ->
                    DropdownMenuItem(
                        text = { Text("${u.label} (${u.symbol})") },
                        onClick = {
                            onSelect(idx)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun UnitsApp() {
    var categoryIndex by remember { mutableStateOf(0) }
    var fromIndex by remember { mutableStateOf(2) }
    var toIndex by remember { mutableStateOf(0) }
    var input by remember { mutableStateOf("1") }

    val cat = categories[categoryIndex]
    val safeFrom = fromIndex.coerceIn(0, cat.units.lastIndex)
    val safeTo = toIndex.coerceIn(0, cat.units.lastIndex)
    val value = input.trim().toDoubleOrNull()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Unit Converter", style = MaterialTheme.typography.headlineSmall)

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEachIndexed { idx, c ->
                FilterChip(
                    selected = categoryIndex == idx,
                    onClick = {
                        categoryIndex = idx
                        fromIndex = 0
                        toIndex = if (c.units.size > 1) 1 else 0
                    },
                    label = { Text(c.name) }
                )
            }
        }

        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("Value") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        )

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.weight(1f)) {
                UnitPicker("From", cat.units, safeFrom) { fromIndex = it }
            }
            IconButton(onClick = {
                val f = safeFrom
                fromIndex = safeTo
                toIndex = f
            }) { Icon(Icons.Default.SwapHoriz, contentDescription = "Swap units") }
            Box(Modifier.weight(1f)) {
                UnitPicker("To", cat.units, safeTo) { toIndex = it }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Result", style = MaterialTheme.typography.labelLarge)
                val outText = if (value != null) {
                    "${fmt(convert(value, cat.units[safeFrom], cat.units[safeTo], cat.isTemperature))} ${cat.units[safeTo].symbol}"
                } else {
                    "Enter a valid number"
                }
                Text(outText, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
        }

        Text("Quick table from ${cat.units[safeFrom].symbol}", style = MaterialTheme.typography.titleMedium)
        cat.units.forEach { u ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("1 ${cat.units[safeFrom].symbol} in ${u.symbol}", style = MaterialTheme.typography.bodyMedium)
                Text(
                    if (value != null) "${fmt(convert(value, cat.units[safeFrom], u, cat.isTemperature))} ${u.symbol}" else "-",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
