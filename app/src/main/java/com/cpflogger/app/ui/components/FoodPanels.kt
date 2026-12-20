@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.cpflogger.app.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import com.cpflogger.app.domain.Target
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.time.LocalDate

@Composable
fun EnergyStrip(macros: Macros, target: Target? = null) {
    val parts = shares(macros.energy)
    if (parts.isEmpty()) return
    val c = LocalCpfColors.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        EnergyShareBar(macros)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val targets = target?.energyShares.orEmpty()
            val compact = maxWidth < (if (targets.isEmpty()) 240.dp else 322.dp) * LocalDensity.current.fontScale
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                parts.forEachIndexed { index, part ->
                    val delta = targets.getOrNull(index)?.let { part - it }
                    val label = NUTRIENT_LABELS[index]
                    val color = listOf(c.carbsDeep,c.proteinDeep,c.fatDeep)[index]
                    val description = when {
                        delta == null -> ""
                        delta > 0 -> "，比目标高 $delta 个百分点"
                        delta < 0 -> "，比目标低 ${-delta} 个百分点"
                        else -> "，与目标一致"
                    }
                    Text(buildAnnotatedString {
                        append(label)
                        append(if (compact) "\n" else " ")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("$part%") }
                        if (delta != null && delta != 0) {
                            withStyle(SpanStyle(fontSize = 0.92.em,fontWeight = FontWeight.Medium)) {
                                append(if (delta > 0) " +$delta%" else " $delta%")
                            }
                        }
                    },color = color,style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clearAndSetSemantics { contentDescription = "$label $part%$description" })
                }
            }
        }
    }
}

@Composable
fun MealPortions(day: Day, meal: Meal) {
    val target = day.target ?: return
    val c = LocalCpfColors.current
    val amounts = listOf(meal.adjusted.kcal) + meal.adjusted.grams
    val goals = listOf(target.kcal) + target.quota
    Text("占全天配额", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        (listOf("热量") + NUTRIENT_LABELS).forEachIndexed { i, label ->
            val ink = listOf(MaterialTheme.colorScheme.primary,c.carbs,c.protein,c.fat)[i]
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 3.dp)) {
                val value = percent(amounts[i],goals[i])
                val ratio = if (goals[i].signum() > 0) (amounts[i].toFloat()/goals[i].toFloat()).coerceIn(0f,1f) else 0f
                Box(Modifier.sizeIn(minWidth = 58.dp, minHeight = 58.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.matchParentSize().padding(3.dp)) {
                        val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
                        drawCircle(ink.copy(alpha = .15f), style = stroke)
                        drawArc(ink,-90f,360*ratio,false,style = stroke)
                    }
                    Text(value,style = MaterialTheme.typography.labelMedium)
                }
                Text(label,style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun SourcePanel(scores: Map<String,Int>, daily: Boolean = false, suggest: Boolean = false,
                extra: String = "", analyze: (() -> Unit)? = null, day: Day? = null) {
    if (scores.isEmpty() && extra.isBlank()) return
    var group by remember { mutableIntStateOf(-1) }
    val groups = listOf(vitaminFoods,mineralFoods)
    val names = listOf("维生素","矿物质")
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        groups.forEachIndexed { index, items ->
            val known = scores.inGroup(items)
            TextButton(onClick = { group = index },contentPadding = PaddingValues(3.dp)) {
                val count = if (known.isEmpty()) "—" else if (daily) "${known.covered()}/${known.size}" else "${known.covered()} 种"
                Column(horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ActionLabel(if (index == 0) MealGlyph.Leaf else MealGlyph.Crystal,"${names[index]}  $count  ›")
                    if (daily) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        items.keys.forEach { key ->
                            val score = known[key]
                            val ink = if (index == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                            val dot = RoundedCornerShape(50)
                            Box(Modifier.size(7.dp).border(1.dp,ink.copy(alpha = if (score == null) .18f else .65f),dot)
                                .background(ink.copy(alpha = (score ?: 0)/3f),dot))
                        }
                    }
                }
            }
        }
        if (analyze != null) TextButton(onClick = analyze) { Text("✨") }
    }
    if (suggest) {
        val tips = lowSources(listOf(scores),1).distinctBy { foodSources[it]?.substringBefore('、') }.take(2)
        if (tips.isNotEmpty()) Text("可以搭配  " + tips.joinToString("  ·  ") { "${foodSources[it]?.substringBefore('、')}（$it）" },
            style = MaterialTheme.typography.bodyMedium)
    }
    if (group >= 0) AlertDialog(onDismissRequest = { group = -1 },title = { Text(names[group]) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (extra.isNotBlank()) Text(extra)
            Text("覆盖数 / 已评数。0 未见、1 少量、2 明显、3 丰富，横线为未知。不代表身体缺乏。",style = MaterialTheme.typography.bodySmall)
            var chosen by remember { mutableStateOf<String?>(null) }
            groups[group].entries.sortedBy { scores[it.key] ?: 4 }.forEach { (key, foods) ->
                Row(Modifier.fillMaxWidth().clickable(enabled = day != null) { chosen = if (chosen == key) null else key }.padding(vertical = 5.dp)) {
                    Text(key,Modifier.width(42.dp))
                    Text(scores[key]?.let { "●".repeat(it) + "○".repeat(3-it) } ?: "—",Modifier.width(64.dp), color = MaterialTheme.colorScheme.primary)
                    Text(foods, Modifier.weight(1f))
                }
                if (chosen == key && day != null) {
                    val food = day.foods.filter { (it.base.extras.sources[key] ?: 0) > 0 && it.eaten.signum() > 0 }
                    val supplements = day.intakes.map { it.item }.filter { item -> item.eaten.signum() > 0 && ((item.base.extras.sources[key] ?: 0) > 0 || item.base.label.keys.any { it.trim().removePrefix("维生素").removePrefix("维").uppercase() == key }) }
                    for ((label, parts) in listOf("食物" to food, "补剂" to supplements)) {
                        val items = parts.joinToString("、") { "${it.name} ${(it.quantity * it.eaten).display()}${it.unit} · ${it.base.evidence.label}" }
                        Text("$label · ${items.ifEmpty { "暂无明确来源" }}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }, confirmButton = { TextButton({ group = -1 }) { Text("知道了") } })
}

@Composable
fun CoverageWeek(dates: List<LocalDate>, summaries: Map<LocalDate,DaySummary>, onDate: (LocalDate) -> Unit,
                 analyze: (() -> Unit)?, foods: List<FoodProfile>) {
    val records = dates.map { summaries[it]?.takeIf { summary -> summary.mealCount > 0 } }
    val days = records.map { it?.sources.orEmpty() }
    var details by remember { mutableStateOf<Map<String,String>?>(null) }
    var selected by remember(dates) { mutableIntStateOf(-1) }
    val scheme = MaterialTheme.colorScheme
    @Composable fun line(name: String, group: Set<String>?, metric: MealMetric? = null, action: (() -> Unit)? = null) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp),verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(82.dp).then(if (action == null) Modifier else Modifier.clickable(onClick = action)).heightIn(min = 48.dp),contentAlignment = Alignment.CenterStart) {
                Text(name,style = MaterialTheme.typography.labelLarge)
            }
            days.forEachIndexed { i, day ->
                val values = group?.mapNotNull { day[it] }.orEmpty()
                val record = records[i]
                val rating = metric?.let { record?.dailyScores?.get(it) }?.let { if (metric == MealMetric.SALT) 5-it else it }
                val value = if (metric != null) rating?.let { it / 5f } else if (values.isEmpty()) null else values.sum().toFloat() / (3 * values.size)
                val tone = when (metric) { MealMetric.AMINO -> scheme.tertiary; MealMetric.FIBER -> scheme.primary; else -> if (group == mineralFoods.keys) scheme.tertiary else scheme.primary }
                val color = if (value == null) scheme.surfaceVariant else tone.copy(alpha = .14f + value * .86f)
                val caption = when { record == null -> "未记"; value == null -> "未评估"; rating != null -> "$rating 分"; else -> "已评 ${values.size} 项，覆盖 ${values.count { it > 0 }} 项" }
                val supplement = group?.any { (summaries[dates[i]]?.supplementSources?.get(it) ?: 0) > 0 } == true
                Box(Modifier.weight(1f).height(48.dp).clickable { selected = i }.padding(horizontal = 3.dp, vertical = 7.dp).semantics {
                    contentDescription = "${dates[i].withWeekday()} $name $caption" + if (supplement) "，另有补剂" else ""
                },contentAlignment = Alignment.Center) {
                    if (group == null && metric == null) Text("一二三四五六日"[dates[i].dayOfWeek.value-1].toString())
                    else Box(Modifier.fillMaxSize().clip(RoundedCornerShape(7.dp)).background(if (record == null) scheme.surfaceContainerLow else color), contentAlignment = Alignment.Center) {
                        if (record != null && value == null) Text("—", style = MaterialTheme.typography.labelSmall)
                        if (value == 0f) Text("0", style = MaterialTheme.typography.labelSmall)
                        if (supplement) Box(Modifier.align(Alignment.BottomEnd).padding(2.dp).size(7.dp).background(scheme.secondary, RoundedCornerShape(50)))
                    }
                }
            }
        }
    }
    Surface(shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("营养来源",Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
                if (analyze != null) TextButton(analyze) { Text("✨ 分析") }
            }
            line("",null)
            line("膳食纤维", null, MealMetric.FIBER)
            line("控盐", null, MealMetric.SALT)
            line("蛋白质量", null, MealMetric.AMINO)
            line("维生素 ›",vitaminFoods.keys) { details = vitaminFoods }
            line("矿物质 ›",mineralFoods.keys) { details = mineralFoods }
            val low = lowSources(days,2).take(3)
            if (low.isNotEmpty()) {
                Text("反复较少 · ${low.joinToString("、")}",Modifier.padding(top = 10.dp),style = MaterialTheme.typography.labelLarge)
                foods.firstOrNull { food -> !food.supplement && low.any { (food.current.base.extras.sources[it] ?: 0) >= 2 } }?.let {
                    Text("从常吃食物里搭配：${it.name}", style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (dates.any { summaries[it]?.supplementSources?.isNotEmpty() == true }) Text("角标 · 另有补剂，不改变食物评分",style = MaterialTheme.typography.bodySmall)
            if (records.count { it != null } < 2) Text("记录还少，暂不判断本周趋势。", style = MaterialTheme.typography.bodySmall)
            Text("深色表示较好 · 空白未记 · — 未评估",style = MaterialTheme.typography.bodySmall,color = scheme.onSurfaceVariant)
        }
    }
    details?.let { group -> ModalBottomSheet(onDismissRequest = { details = null },sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            line("来源",null)
            fun assessed(key: String) = days.any { key in it } || dates.any { key in summaries[it]?.supplementSources.orEmpty() }
            group.keys.filter(::assessed).groupBy { key -> days.mapIndexed { index, sources -> sources[key] to summaries[dates[index]]?.supplementSources?.get(key) } }.values.forEach { keys ->
                var spread by remember(keys) { mutableStateOf(false) }
                if (keys.size == 1) line(keys.first(), keys.toSet()) else {
                    line("${keys.first()} 等${keys.size}项 ${if (spread) "▴" else "▾"}", keys.toSet()) { spread = !spread }
                    if (spread) keys.forEach { line(it, setOf(it)) }
                }
            }
            val unknown = group.keys.count { !assessed(it) }
            if (unknown > 0) Text("另有 $unknown 项暂无评分",style = MaterialTheme.typography.bodySmall)
        }
    } }
    if (selected in dates.indices) AlertDialog(onDismissRequest = { selected = -1 },title = { Text(dates[selected].withWeekday()) },
        text = { Column {
            records[selected]?.dailyScores?.takeIf { it.isNotEmpty() }?.let { ScoreRow(it) }
            summaries[dates[selected]]?.let { if (it.intakeCount > 0) Text("另记补剂 ${it.intakeCount} 次 · ${it.supplementSources.filterValues { level -> level > 0 }.keys.joinToString().ifBlank { "未评估" }}") }
            if (days[selected].isEmpty()) Text("没有食物来源评分") else SourcePanel(days[selected],true,false)
        } }, confirmButton = { TextButton({ onDate(dates[selected]) }) { Text("查看日记") } })
}
