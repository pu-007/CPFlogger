package com.cpflogger.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal
import java.math.RoundingMode

private val Day.hints get() = meals.flatMap { it.extras.vitaminHints.orEmpty() }.filter { (sources[it.name] ?: 0) < 2 }.toSet()
val Day.needsAttention get() = meals.size >= 2 && (hints.isNotEmpty() || lowSources(listOf(sources),1).isNotEmpty() || dailyScores.any { (key,value) -> if (key == MealMetric.SALT) value >= 4 else value <= 1 })

@Composable
fun NutritionDashboard(day: Day, analyze: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val ext = LocalCpfColors.current
    val extras = day.meals.map { it.extras }
    var selected by remember { mutableStateOf<MealMetric?>(null) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(scheme.primaryContainer.copy(alpha = .52f),scheme.surfaceContainerLow))).padding(12.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("当日营养",Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
            if (analyze != null) TextButton(analyze) { ActionLabel(MealGlyph.Magic,"帮我看看") }
        }
        Row(Modifier.fillMaxWidth()) {
            MealMetric.entries.forEachIndexed { index, metric ->
                val values = extras.mapNotNull { it.scores[metric] }.map { if (metric == MealMetric.SALT) 5-it else it }
                val score = if (values.isEmpty()) null else values.sum().toBigDecimal().divide(values.size.toBigDecimal(),1,RoundingMode.HALF_UP)
                val color = listOf(ext.carbsDeep,scheme.primary,scheme.tertiary)[index]
                val progress by animateFloatAsState((score?.toFloat() ?: 0f)/5f)
                Column(Modifier.weight(1f).clickable { selected = metric },horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(68.dp),contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                            val stroke = Stroke(6.dp.toPx(),cap = StrokeCap.Round)
                            drawArc(color.copy(alpha = .12f),140f,260f,false,style = stroke)
                            if (progress > 0) drawArc(color,140f,260f*progress,false,style = stroke)
                        }
                        Text(score?.display() ?: "—",color = color,style = MaterialTheme.typography.titleMedium)
                    }
                    Text(if (metric == MealMetric.SALT) "控盐" else metric.label,style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        SourcePanel(day.sources,daily = true,suggest = day.meals.size >= 2)
        if (day.hints.isNotEmpty()) VitaminHintRow(day.hints)
        val amounts = listOf("纤维" to extras.mapNotNull { it.fiberG },"盐" to extras.mapNotNull { it.saltG },"油" to extras.mapNotNull { it.oilG })
            .filter { it.second.isNotEmpty() }.joinToString("  ·  ") { (label,values) -> "$label ${values.sumOf { it }.display()} g" }
        if (amounts.isNotEmpty()) Text("已记录  $amounts",style = MaterialTheme.typography.bodySmall)
    }
    selected?.let { metric ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(if (metric == MealMetric.SALT) "控盐" else metric.label) },text = {
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("满分 5 分，按有评分的餐次平均。未记录不计分。" + if (metric == MealMetric.SALT) "控盐分 = 5 − 盐量评分。" else "")
                day.meals.forEach { meal ->
                    val score = meal.extras.scores[metric]?.let { if (metric == MealMetric.SALT) 5-it else it }
                    Text("${meal.time}  ${meal.note}  ·  ${score ?: "—"}")
                    if (metric == MealMetric.AMINO && meal.extras.aminoAcids.isNotBlank()) Text(meal.extras.aminoAcids)
                }
                Text(when (metric) { MealMetric.SALT -> "少放酱料，汤汁分开。"; MealMetric.FIBER -> "搭配全谷物、豆类和蔬果。"; MealMetric.AMINO -> "轮换蛋、奶、鱼和大豆等蛋白来源。" },color = scheme.primary)
            }
        },confirmButton = { TextButton({ selected = null }) { Text("知道了") } })
    }
}

@Composable
fun BurnPanel(day: Day, open: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val extra = LocalCpfColors.current
    val cardio = day.cardio.sumOf { it.kcal }
    Surface(shape = RoundedCornerShape(18.dp),color = scheme.surfaceContainerLow) {
        Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            day.energyEstimate?.let { estimate ->
                val burn = requireNotNull(day.actualBurn)
                val lift = estimate.maintenanceFor(day.dayType) - estimate.restMaintenance
                val values = listOf(estimate.bmr,burn-estimate.bmr-lift-cardio.toBigDecimal(),lift,cardio.toBigDecimal())
                val colors = listOf(extra.carbs,extra.fat,extra.protein,scheme.tertiary)
                FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("全天消耗估计",style = MaterialTheme.typography.titleMedium)
                    Text("${burn.display(0)} kcal",style = MaterialTheme.typography.titleMedium,color = scheme.primary)
                }
                Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(6.dp)),horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    values.forEachIndexed { index, amount -> if (amount > BigDecimal.ZERO) Spacer(Modifier.fillMaxHeight().weight(amount.toFloat()).background(colors[index])) }
                }
                FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("基础","日常","力训","有氧").forEachIndexed { index,label ->
                        Text("$label ${values[index].display(0)}",style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            FilledTonalButton(open,Modifier.fillMaxWidth(),colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = scheme.primaryContainer,contentColor = scheme.onPrimaryContainer)) {
                ActionLabel(MealGlyph.Pulse,"当日有氧")
                Spacer(Modifier.weight(1f))
                Text("+$cardio kcal  ›")
            }
        }
    }
}
