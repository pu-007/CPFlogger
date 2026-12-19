package com.cpflogger.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal

@Composable
internal fun EnergyRing(eaten: BigDecimal, target: BigDecimal) {
    val scheme = MaterialTheme.colorScheme
    val color = if (eaten > target) LocalCpfColors.current.overTarget else scheme.primary
    val fraction = (eaten.toFloat() / target.toFloat()).coerceIn(0f, 1f)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(88.dp)) {
        Canvas(Modifier.fillMaxSize().padding(5.dp)) {
            val stroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
            drawCircle(scheme.surfaceVariant, style = stroke)
            if (fraction > 0f) drawArc(color, -90f, fraction * 360f, false, style = stroke)
        }
        Text(percent(eaten, target), style = MaterialTheme.typography.titleSmall, color = color)
    }
}

@Composable
internal fun EnergyShareBar(macros: Macros) {
    if (macros.kcal.signum() == 0) return
    val ext = LocalCpfColors.current
    val colors = listOf(ext.carbs, ext.protein, ext.fat)
    Row(Modifier.fillMaxWidth().height(11.dp).clip(CircleShape)) {
        macros.energy.forEachIndexed { index, value ->
            val weight = value.toFloat()
            if (weight > 0f) Spacer(Modifier.fillMaxHeight().weight(weight).background(colors[index]))
        }
    }
}

@Composable
internal fun MacroComparison(macros: Macros, target: Target?) {
    val ext = LocalCpfColors.current
    val inks = listOf(ext.carbsDeep, ext.proteinDeep, ext.fatDeep)
    val hasIntake = macros.kcal.signum() > 0
    Text("全天供能比", style = MaterialTheme.typography.titleMedium)
    @Composable fun ShareRow(title: String, values: Macros, ratio: String) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(ratio, style = MaterialTheme.typography.titleMedium)
            }
            EnergyShareBar(values)
        }
    }
    if (hasIntake) ShareRow("已摄入", macros, macros.ratio)
    if (target != null) ShareRow("目标", target.quotas, target.ratioDisplay)
    val compare = hasIntake && target != null
    if (compare) Text("与目标相差（百分点）", style = MaterialTheme.typography.bodyLarge)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NUTRIENT_LABELS.forEachIndexed { i, label ->
            val difference = macros.shareDifference(i, target)
            val delta = when {
                difference == null -> ""
                difference.signum() > 0 -> " +${difference.display()}"
                else -> " ${difference.display()}"
            }
            Text("$label$delta", color = inks[i], style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
internal fun MacroBreakdown(macros: Macros) {
    val ext = LocalCpfColors.current
    val inks = listOf(ext.carbsDeep, ext.proteinDeep, ext.fatDeep)
    EnergyShareBar(macros)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val vertical = maxWidth < 238.dp * LocalDensity.current.fontScale
        @Composable fun Nutrient(index: Int) {
            val grams = "${macros.grams[index].display()} g"
            val percent = shares(macros.energy).getOrNull(index)?.let { "$it%" } ?: "—"
            if (vertical) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(NUTRIENT_LABELS[index], color = inks[index])
                    Text("$grams · $percent", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(NUTRIENT_LABELS[index], style = MaterialTheme.typography.bodyLarge, color = inks[index])
                    Text(grams, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(percent, color = inks[index], style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (vertical) Column { NUTRIENT_LABELS.indices.forEach { Nutrient(it) } }
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            NUTRIENT_LABELS.indices.forEach { Nutrient(it) }
        }
    }
}

internal fun BigDecimal.balanceLabel(): String = when (setScale(0, java.math.RoundingMode.HALF_UP).signum()) {
    1 -> "缺口"
    -1 -> "盈余"
    else -> "持平"
}

@Composable
internal fun TargetPreview(daily: Target, training: Target? = null) {
    val scheme = MaterialTheme.colorScheme
    @Composable fun TargetRow(name: String, target: Target) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text("${target.kcal.display(0)} kcal", color = scheme.primary, style = MaterialTheme.typography.titleLarge)
        }
        EnergyShareBar(target.quotas)
        MacroAmounts(target.quotas)
        Text("供能比 ${target.ratioDisplay}", style = MaterialTheme.typography.bodyLarge)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (training != null) {
            TargetRow("力训日", training)
            androidx.compose.material3.HorizontalDivider(color = scheme.outlineVariant)
            TargetRow("休息日", daily)
        } else TargetRow("每日目标", daily)
    }
}

@Composable
internal fun MacroAmounts(macros: Macros) {
    val palette = LocalCpfColors.current
    val inks = listOf(palette.carbsDeep, palette.proteinDeep, palette.fatDeep)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NUTRIENT_LABELS.forEachIndexed { index, name ->
            Text("$name ${macros.grams[index].display()} g", style = MaterialTheme.typography.titleSmall,
                color = inks[index], modifier = Modifier.padding(end = 6.dp))
        }
    }
}
