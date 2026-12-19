@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
package com.cpflogger.app.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import kotlin.math.*

@Composable
private fun EnergyDial(amount: Int, change: (Int) -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    val buzz = LocalHapticFeedback.current
    val update by rememberUpdatedState(change)
    val current by rememberUpdatedState(amount)
    Box(Modifier.fillMaxWidth(),contentAlignment = Alignment.BottomCenter) {
        Canvas(Modifier.size(264.dp,144.dp).pointerInput(Unit) {
            detectDragGestures { event, _ ->
                event.consume()
                val angle = atan2((size.width/2f-event.position.y).coerceAtLeast(0f),event.position.x-size.width/2f)
                val next = (50-angle*50/PI).roundToInt()*10
                if (next != current) { buzz.performHapticFeedback(HapticFeedbackType.TextHandleMove); update(next) }
            }
        }) {
            val radius = min(size.width/2,size.height)-6.dp.toPx()
            val origin = Offset(size.width/2,radius+5.dp.toPx())
            for (index in 0..50) {
                val angle = PI * (1-index/50.0)
                val vector = Offset(cos(angle).toFloat(),-sin(angle).toFloat())
                drawLine(if (index*10 <= amount) color else color.copy(alpha=.2f),origin+vector*radius,
                    origin+vector*(radius-(if (index%5==0) 19.dp else 10.dp).toPx()),4.dp.toPx(),StrokeCap.Round)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$amount",style = MaterialTheme.typography.headlineLarge,color = color)
            Text("kcal",style = MaterialTheme.typography.labelMedium)
            Row {
                TextButton({ change((amount-10).coerceAtLeast(0)) }) { Text("−10") }
                TextButton({ change((amount+10).coerceAtMost(10000)) }) { Text("+10") }
            }
        }
    }
}

@Composable
fun CardioSheet(day: Day, save: (CardioEntry?,CardioEntry?,()->Unit)->Unit, ask: (() -> Unit)?,
                suggestion: CardioEntry? = null, close: () -> Unit) {
    var old by remember { mutableStateOf<CardioEntry?>(null) }
    var amount by remember { mutableStateOf((suggestion?.kcal ?: 100).toString()) }
    var calculator by remember { mutableStateOf(false) }
    var exact by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("快走") }
    var duration by remember { mutableStateOf("20") }
    var weight by remember { mutableStateOf(day.body?.weightKg?.display().orEmpty()) }
    var met by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    var distance by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    val minutes = when {
        kind == "步行" && steps.isNotBlank() -> steps.toIntOrNull()?.takeIf { it in 1..144000 }?.let { (it+50)/100 }
        kind == "慢跑" && distance.isNotBlank() -> decimal(distance)?.takeIf { it.signum() > 0 && it <= 192.toBigDecimal() }?.times(7.5.toBigDecimal())?.setScale(0,java.math.RoundingMode.HALF_UP)?.toInt()
        else -> duration.toIntOrNull()
    }
    val initial = old ?: suggestion
    val next = if (calculator) CardioEntry.calculate(if (kind == "手表") "手表 $amount" else "$kind $weight $minutes" + if (kind == "其他") " $met" else "")
        else amount.toIntOrNull()?.takeIf { it in 1..10000 }?.let { initial?.copy(kcal = it) ?: CardioEntry("手动",it) }
    fun submit(entry: CardioEntry?) {
        if (saving) return
        saving = true
        save(old,entry,close)
    }
    ModalBottomSheet(onDismissRequest = close,sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${day.date} · 有氧 ${day.cardio.sumOf { it.kcal }} kcal",style = MaterialTheme.typography.titleLarge)
            if (suggestion == null) day.cardio.forEach { entry ->
                TextButton({ old = entry; calculator = false; amount = entry.kcal.toString() },Modifier.fillMaxWidth()) {
                    Text(entry.kind + if (entry.minutes > 0) "  ${entry.minutes} 分钟" else "")
                    Spacer(Modifier.weight(1f)); Text("${entry.kcal} kcal   ›")
                }
            }
            if (initial != null) Text("${if (old == null) "建议添加" else "正在修改"} · ${initial.kind}  ${initial.minutes.takeIf { it > 0 }?.let { "$it 分钟" }.orEmpty()}",color = MaterialTheme.colorScheme.primary)
            if (!calculator) {
                EnergyDial(amount.toIntOrNull() ?: 0) { amount = it.toString() }
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf(50,100,200,300).forEach { kcal -> FilterChip(amount == "$kcal",{ amount = "$kcal" },{ Text("$kcal") }) }
                }
                if (exact) NumberField(amount,{ amount = it },"额外消耗 kcal")
                FlowRow(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                    TextButton({ exact = !exact }) { Text("输入") }
                    TextButton({ calculator = true }) { Text("快速计算") }
                    if (ask != null) TextButton({ close(); ask() }) { ActionLabel(MealGlyph.Magic,"AI 估算") }
                }
            } else {
                Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (CardioEntry.kinds - "手动").forEach { name -> FilterChip(kind == name,{ kind = name },{ Text(name) }) }
                }
                if (kind == "手表") NumberField(amount,{ amount = it },"额外活动热量 kcal") else {
                    Text(CardioEntry.activities[kind]?.label ?: if (kind == "步行") "平地步行约 3 MET · 按每分钟 100 步粗估" else "输入运动项目对应的 MET",style = MaterialTheme.typography.bodyMedium)
                    if (kind == "步行") NumberField(steps,{ steps = it },"额外步数（可选）")
                    if (kind == "慢跑") NumberField(distance,{ distance = it },"距离 km（可选，按 8 km/h）")
                    if (kind == "其他") NumberField(met,{ met = it },"MET")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(weight,{ weight = it },"体重 kg",Modifier.weight(1f))
                        if (!(kind == "步行" && steps.isNotBlank() || kind == "慢跑" && distance.isNotBlank())) NumberField(duration,{ duration = it },"分钟",Modifier.weight(1f))
                    }
                }
                Text("仅计平时之外的活动，步数与跑步不要重复计入。",style = MaterialTheme.typography.bodySmall)
                TextButton({ calculator = false }) { Text("返回轮盘") }
            }
            if (old != null) TextButton({ submit(null) },enabled = !saving) { Text("删除这次运动",color = MaterialTheme.colorScheme.error) }
            Button({ submit(next) },Modifier.fillMaxWidth(),enabled = !saving && next != null && day.cardio.sumOf { it.minutes }-(old?.minutes ?: 0)+next.minutes <= 1440) {
                Text(if (next == null) "请检查数值" else "${if (old == null) "确认添加" else "确认修改"}  ${next.kcal} kcal")
            }
        }
    }
}
