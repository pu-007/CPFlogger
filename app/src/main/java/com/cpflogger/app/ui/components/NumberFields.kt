package com.cpflogger.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable
fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    integer: Boolean = false,
    error: Boolean = false,
    enabled: Boolean = true,
) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) },
        modifier = modifier, enabled = enabled, singleLine = true, shape = RoundedCornerShape(12.dp), isError = error,
        keyboardOptions = KeyboardOptions(keyboardType = if (integer) KeyboardType.Number else KeyboardType.Decimal))
}

@Composable
fun MeasurementFields(height: String, weight: String, onHeight: (String) -> Unit, onWeight: (String) -> Unit) {
    PairedNumbers(height, onHeight, "身高 (cm)", weight, onWeight, "体重 (kg)")
}

@Composable
fun PairedNumbers(first: String, onFirst: (String) -> Unit, firstLabel: String,
                  second: String, onSecond: (String) -> Unit, secondLabel: String) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val two = maxWidth >= 246.dp * LocalDensity.current.fontScale
        val field = Modifier.width(if (two) (maxWidth - 13.dp) / 2 else maxWidth)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(first, onFirst, firstLabel, field)
            NumberField(second, onSecond, secondLabel, field)
        }
    }
}

@Composable
fun RatioFields(c: String, p: String, f: String, onC: (String) -> Unit, onP: (String) -> Unit, onF: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val three = maxWidth >= 270.dp * LocalDensity.current.fontScale
        val field = Modifier.width(if (three) (maxWidth - 21.dp) / 3 else maxWidth)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberField(c, onC, "碳水 %", field)
            NumberField(p, onP, "蛋白 %", field)
            NumberField(f, onF, "脂肪 %", field)
        }
    }
    val total = listOf(c,p,f).mapNotNull { it.toBigDecimalOrNull() }.sumOf { it }
    if (total.compareTo(100.toBigDecimal()) != 0) Text("三项合计应为 100%")
}
