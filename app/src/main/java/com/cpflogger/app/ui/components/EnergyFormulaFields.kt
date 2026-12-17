package com.cpflogger.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import java.math.BigDecimal

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnergyFormulaFields(
    method: BmrMethod,
    leanMassText: String,
    onMethodChange: (BmrMethod) -> Unit,
    onLeanMassChange: (String) -> Unit,
    onExplanation: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("代谢公式", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.align(androidx.compose.ui.Alignment.CenterVertically))
            TextButton(onClick = onExplanation) { Text("怎么选？") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BmrMethod.entries.forEach { candidate ->
                FilterChip(selected = method == candidate, onClick = { onMethodChange(candidate) },
                    label = { Text(candidate.label.substringBefore(" · ")) })
            }
        }
        if (method == BmrMethod.CUNNINGHAM) {
            OutlinedTextField(value = leanMassText, onValueChange = onLeanMassChange, label = { Text("去脂体重（kg）") },
                supportingText = { Text("填写体测报告上的去脂体重") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true,
                isError = leanMassText.isNotBlank() && decimal(leanMassText)?.signum() != 1,
                modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun LowEnergyTargetNote(kcal: BigDecimal, onExplanation: () -> Unit) {
    if (kcal <= BigDecimal("1200")) {
        TextButton(onClick = onExplanation) {
            Text(if (kcal < BigDecimal("800")) "ⓘ 极低热量目标，请在专业指导下使用" else "ⓘ 低热量目标，建议专业指导")
        }
    }
}
