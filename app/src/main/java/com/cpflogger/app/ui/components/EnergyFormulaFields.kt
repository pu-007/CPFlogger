package com.cpflogger.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "收起公式选择" else "${method.label} · 选择")
        }
        if (expanded) {
            Text("多数成年人先用 Mifflin。有可靠去脂体重的长期训练者，可比较 Cunningham。", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BmrMethod.entries.forEach { candidate ->
                    FilterChip(selected = method == candidate, onClick = { onMethodChange(candidate) }, label = { Text(candidate.label) })
                }
            }
            TextButton(onClick = onExplanation) { Text("ⓘ 人群与公式依据") }
        }
        if (method == BmrMethod.CUNNINGHAM) {
            OutlinedTextField(value = leanMassText, onValueChange = onLeanMassChange, label = { Text("去脂体重（kg）") },
                supportingText = { Text("去脂体重不是体脂率，采用可靠测量值") },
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
