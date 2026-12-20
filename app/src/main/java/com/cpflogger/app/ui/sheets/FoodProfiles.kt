package com.cpflogger.app.ui.sheets

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cpflogger.app.*
import com.cpflogger.app.data.FoodPreview
import com.cpflogger.app.ai.habitDays
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.components.*
import java.time.*
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyRoutine(state: AppUiState, model: DayModel, onCatchUp: (MealSlot) -> Unit) {
    val day = state.day ?: return
    val supplements = state.foods.filter { it.supplement }
    var expanded by remember(day.date) { mutableStateOf(false) }
    var skipping by remember(day.date) { mutableStateOf(false) }
    var pending by remember(day.date) { mutableStateOf<Pair<FoodItem, Intake?>?>(null) }
    val learning = model.assistant.options.patterns && state.isToday && state.preferences.guidance != Guidance.QUIET
    val habits by produceState(emptyList<Habit>(), day.date, state.summaries, learning, day.dayType, model.assistant.memoryRevision) {
        value = if (learning) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            model.journal.habitDays(day.date, 30, true).habitsFor(day.date, true, day.dayType)
        } else emptyList()
    }
    val now by produceState(nowTime(), learning) {
        while (learning) { value = nowTime(); kotlinx.coroutines.delay(60000) }
    }
    val hint = day.pendingHabit(habits, now, state.preferences.guidance, learning)
    var dismissed by androidx.compose.runtime.saveable.rememberSaveable(day.date) { mutableStateOf<MealSlot?>(null) }
    Column {
        if (hint != null && dismissed != hint.slot) {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("${hint.slot.label}还没记录，要补记吗？", style = MaterialTheme.typography.titleSmall)
                    FlowRow {
                        TextButton({ onCatchUp(hint.slot) }) { Text("补记${hint.slot.label}") }
                        TextButton({ skipping = true }) { Text("标记跳过") }
                        TextButton({ dismissed = hint.slot }) { Text("偶尔这样") }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton({ skipping = !skipping }) { ActionLabel(MealGlyph.History, day.skipped.joinToString("、") { it.label }.let { if (it.isBlank()) "标记跳过" else "跳过 · $it" }) }
            if (supplements.isNotEmpty() || day.intakes.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                FilledTonalButton({ expanded = !expanded }) { ActionLabel(MealGlyph.Leaf, "今日补剂 · ${day.intakes.size}") }
            }
        }
        if (skipping) {
            listOf(MealSlot.BREAKFAST, MealSlot.LUNCH, MealSlot.DINNER).forEach { slot ->
                val status = day.slotState(slot)
                if (status == SlotState.SKIPPED || status == SlotState.UNKNOWN) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(status == SlotState.SKIPPED, { skip -> model.commitDay(day.date, { current ->
                        current.copy(skipped = if (skip) current.skipped + slot else current.skipped - slot)
                    }) })
                    Text("跳过${slot.label}")
                }
            }
        }
        if (expanded) Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                day.intakes.forEach { intake ->
                    TextButton({ pending = intake.item to intake }) { ActionLabel(MealGlyph.Edit, "${intake.taken.toLocalTime()} · ${intake.item.name} ${intake.item.quantity.display()}${intake.item.unit}") }
                }
                supplements.forEach { food -> TextButton({ pending = food.item() to null }) { ActionLabel(MealGlyph.Add, food.name) } }
            }
        }
    }
    pending?.let { (item, old) -> IntakeDialog(state, model, item, old, { pending = null }, { pending = null }) }
}

@Composable
internal fun ProfileList(state: AppUiState, model: DayModel, supplement: Boolean, query: String, adding: Boolean,
                         close: () -> Unit, dismiss: () -> Unit, review: ((FoodProfile?) -> Unit)?, choose: (FoodItem) -> Unit) {
    var editing by remember { mutableStateOf<FoodProfile?>(null) }
    var copyFrom by remember { mutableStateOf<FoodProfile?>(null) }
    var expanded by remember { mutableStateOf<UUID?>(null) }
    var preview by remember { mutableStateOf<FoodPreview?>(null) }
    var history by remember { mutableStateOf<FoodProfile?>(null) }
    var intake by remember { mutableStateOf<FoodItem?>(null) }
    val profiles = state.foods.filter { food -> food.supplement == supplement && (food.aliases + food.name + food.brand).any { it.contains(query, true) } }
        .sortedByDescending { food -> state.summaries.filter { food.id in it.links }.maxOfOrNull { it.date } }
    if (profiles.isEmpty()) Text(if (query.isNotEmpty()) "没找到匹配的档案" else if (supplement) "点录入保存常用补剂，服用时再记。" else "点录入添加常吃的食物，再用组餐搭配。", Modifier.padding(vertical = 20.dp))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
        items(profiles, key = { it.id.toString() }) { food ->
            val base = food.current.base
            val count = state.summaries.sumOf { day -> day.links.count { it == food.id } }
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable { expanded = if (expanded == food.id) null else food.id }) {
                            Text(food.name, style = MaterialTheme.typography.titleMedium)
                            Text("${base.amount.display()}${base.unit} · ${base.cpf?.let { "${it.kcal.display(0)} kcal" } ?: "仅成分"} · ${base.evidence.label}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton({ history = food }, contentPadding = PaddingValues(6.dp)) { ActionLabel(MealGlyph.Link, count.toString()) }
                        FilledTonalIconButton({
                            val time = nowTime()
                            val at = state.selectedDate.actualDay(time,state.preferences.dayBoundary).atTime(time).atZone(ZoneId.systemDefault())
                            val item = food.item(food.forMinute(at) ?: food.revisions.first())
                            if (supplement) intake = item else choose(item)
                        }, Modifier.semantics { contentDescription = "添加${food.name}" }) { Glyph(MealGlyph.Add) }
                    }
                    if (expanded == food.id) {
                        base.cpf?.let { MacroAmounts(it) }
                        val details = listOf(food.brand, base.specification, base.label.entries.joinToString { "${it.key} ${it.value}" }).filter(String::isNotBlank)
                        if (details.isNotEmpty()) Text(details.joinToString(" · "))
                        MealActions(listOfNotNull(if (review != null && food.packaging != Packaging.LOOSE) MealAction(MealGlyph.Magic, "校准包装", "校准") { review(food) } else null,
                            MealAction(MealGlyph.Edit, "编辑") { editing = food },
                            MealAction(MealGlyph.Copy, "另存新品", "新品") { copyFrom = food },
                            MealAction(MealGlyph.Delete, "移除") { model.previewFood(food, food.copy(archived = true)) { preview = it } }))
                        state.foods.filter { it.id != food.id && it.supplement == food.supplement && it.brand == food.brand && it.current.base == base }.forEach { target ->
                            TextButton({ model.previewFood(food, food.copy(archived = true), target) { preview = it } }) {
                                Text("相同规格 · 合并到 ${target.name} ›")
                            }
                        }
                    }
                }
            }
        }
    }
    if (adding || editing != null || copyFrom != null) ProfileEditor(editing, supplement, { editing = null; copyFrom = null; close() }, copyFrom ?: editing) { next ->
        model.previewFood(editing, next) { preview = it }
    }
    preview?.let { change ->
        ImpactDialog(change, state.busy, { preview = null }) { selected ->
            model.commitFood(change, selected) { preview = null; editing = null; copyFrom = null; close() }
        }
    }
    history?.let { food ->
        val days = state.summaries.filter { food.id in it.links }
        AlertDialog(onDismissRequest = { history = null }, title = { Text(food.name) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (days.isEmpty()) Text("还没有记录")
                days.sortedByDescending { it.date }.forEach { day ->
                    TextButton({ dismiss(); model.openDate(day.date) }) { Text("${day.date.withWeekday()} · ${day.links.count { it == food.id }} 次") }
                }
            }
        }, confirmButton = { TextButton({ history = null }) { Text("关闭") } })
    }
    intake?.let { item -> IntakeDialog(state, model, item, null, { intake = null }, dismiss) }
}

@Composable
internal fun IntakeDialog(state: AppUiState, model: DayModel, item: FoodItem, previous: Intake?, close: () -> Unit, done: () -> Unit) {
    var quantity by remember { mutableStateOf(item.quantity.toPlainString()) }
    var linked by remember { mutableStateOf(previous?.mealId) }
    val day = state.day ?: return
    val value = decimal(quantity)?.takeIf { it.signum() > 0 && it <= 10000.toBigDecimal() }
    val id = remember { previous?.id ?: UUID.randomUUID() }
    var time by remember { mutableStateOf(previous?.taken?.toLocalTime() ?: if (state.isToday) nowTime() else LocalTime.NOON) }
    var actual by remember { mutableStateOf(previous?.taken?.toLocalDate() ?: day.date.actualDay(time,state.preferences.dayBoundary)) }
    var clock by remember { mutableStateOf(false) }
    val at = day.meals.find { it.id == linked }?.at(day.date) ?: ZonedDateTime.ofLocal(actual.atTime(time),previous?.taken?.zone ?: ZoneId.systemDefault(),previous?.taken?.offset)
    val profile = state.foods.singleOrNull { it.id == item.ref?.food }
    val baseItem = if (previous == null && profile != null) profile.forMinute(at)?.let { profile.item(it) } else item
    if (clock) MealClockTimePickerDialog(actual.withWeekday(), time, { clock = false }, {
        time = it; actual = day.date.actualDay(it,state.preferences.dayBoundary); clock = false
    })
    AlertDialog(onDismissRequest = close, title = { Text(item.name) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            EntryField(quantity, "数量 · ${baseItem?.unit ?: item.unit}") { quantity = it }
            if (day.meals.isNotEmpty()) Options(listOf<UUID?>(null) + day.meals.map { it.id }, linked,
                { key -> day.meals.find { it.id == key }?.let { "${it.time} ${it.slot.label}" } ?: "单独服用" }) { linked = it }
            if (linked == null) {
                TextButton({ clock = true }) { ActionLabel(MealGlyph.History, "实际 $time") }
                Options(listOf(day.date,day.date.plusDays(1)), actual, { it.withWeekday() }) { actual = it }
            }
            Text("记在 ${day.date.withWeekday()}")
            if (baseItem == null) Text("这个时刻还没有可用规格，请核对日期。")
            else if (baseItem.ref != item.ref) Text("已选当时的规格：每 ${baseItem.quantity.display()}${baseItem.unit} · ${baseItem.base.specification}")
            baseItem?.base?.label?.takeIf { it.isNotEmpty() }?.let { labels ->
                Text("标签每 ${baseItem.base.amount.display()}${baseItem.base.unit} · " + labels.entries.joinToString { "${it.key} ${it.value}" }, style = MaterialTheme.typography.bodySmall)
            }
            if (previous != null) TextButton({ model.commitDay(day.date, { it.copy(intakes = it.intakes - previous) }) { done() } }) { Text("撤销这次服用") }
        }
    }, confirmButton = { Button({
        val entry = Intake(requireNotNull(baseItem).copy(quantity = value!!, id = item.id), at, linked, id)
        model.commitDay(day.date, { current ->
            require(current.intakes.singleOrNull { it.id == id } == previous)
            current.putIntake(entry)
        }) { done() }
    }, enabled = baseItem != null && value != null && !state.busy) { Text("保存") } }, dismissButton = { TextButton(close) { Text("取消") } })
}

@Composable
internal fun ProfileEditor(old: FoodProfile?, supplement: Boolean, close: () -> Unit, initial: FoodProfile? = old, submit: (FoodProfile) -> Unit) {
    val base = initial?.current?.base
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var brand by remember { mutableStateOf(initial?.brand.orEmpty()) }
    var aliases by remember { mutableStateOf(old?.aliases?.joinToString("、").orEmpty()) }
    var spec by remember { mutableStateOf(base?.specification.orEmpty()) }
    var unit by remember { mutableStateOf(base?.unit ?: if (supplement) "粒" else "份") }
    var amount by remember { mutableStateOf(base?.amount?.toPlainString() ?: "1") }
    var cpf by remember { mutableStateOf(base?.cpf?.input().orEmpty()) }
    var source by remember { mutableStateOf(if (initial != null && old == null) Evidence.MANUAL else base?.evidence ?: Evidence.MANUAL) }
    var packaging by remember { mutableStateOf(initial?.packaging ?: Packaging.UNKNOWN) }
    var extras by remember { mutableStateOf(base?.extras?.toInputSegment().orEmpty()) }
    var labels by remember { mutableStateOf(base?.label?.entries?.joinToString("、") { "${it.key}:${it.value}" }.orEmpty()) }
    var conversions by remember { mutableStateOf(base?.conversions?.entries?.joinToString("、") { "${it.key}:${it.value}" }.orEmpty()) }
    var details by remember { mutableStateOf(initial != old) }
    fun pairs(text: String) = text.split('、', ',', '，').filter(String::isNotBlank).associate { entry ->
        val parts = entry.split(':', '：', limit = 2); require(parts.size == 2)
        parts.first().trim() to parts.last().trim()
    }
    val updated = runCatching {
        val macros = if (supplement && cpf.isBlank()) null else Macros(cpf.split('/').map { it.trim().toBigDecimal() })
        val nutrition = ServingBase(macros, amount.toBigDecimal(), unit.trim(), pairs(conversions).mapValues { it.value.toBigDecimal() },
            source, parseMealExtras(extras), pairs(labels), spec)
        val versions = old?.revisions.orEmpty() + if (nutrition == old?.current?.base) emptyList() else listOf(Revision(nutrition, if (old == null) Instant.EPOCH else Instant.now()))
        FoodProfile(name.trim(), versions, supplement, brand.trim(), packaging, aliases.split('、', ',', '，').map(String::trim).filter(String::isNotBlank).toSet(), old?.id ?: UUID.randomUUID())
    }.getOrNull()
    AlertDialog(onDismissRequest = close, title = { Text(if (supplement) "补剂档案" else "食物档案") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EntryField(name, "名称") { name = it }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EntryField(amount, "每份数量", Modifier.weight(1f)) { amount = it }
                EntryField(unit, "单位", Modifier.weight(1f)) { unit = it }
            }
            EntryField(cpf, if (supplement) "已知碳蛋脂 · 可留空" else "碳蛋脂 · 如 60/10/15") { cpf = it }
            if (supplement || details) EntryField(labels, "标签成分 · 如 维C:50mg") { labels = it }
            Options(Evidence.entries, source, { it.label }) { source = it }
            TextButton({ details = !details }) { ActionLabel(MealGlyph.Tag, if (details) "收起规格" else "品牌、换算与来源") }
            if (details) {
                Options(Packaging.entries, packaging, { it.label }) { packaging = it }
                EntryField(brand, "品牌") { brand = it }
                EntryField(spec, "口味、净含量与每包份数") { spec = it }
                EntryField(aliases, "别名 · 顿号分隔") { aliases = it }
                EntryField(conversions, "每份等量 · 如 g:100、袋:1") { conversions = it }
                EntryField(extras, "营养 · 如 维源:C:2 矿源:铁:1") { extras = it }
            }
            if (updated == null && name.isNotBlank()) Text("请检查份量、单位、碳蛋脂或标签成分", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { Button({ submit(updated!!) }, enabled = updated != null && updated != old) { Text("预览") } }, dismissButton = { TextButton(close) { Text("取消") } })
}

@Composable
internal fun ImpactDialog(change: FoodPreview, busy: Boolean, close: () -> Unit, confirm: (Set<UUID>) -> Unit) {
    val deleting = change.next.archived
    var correcting by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<UUID>()) }
    val changes = change.impacts
    val merge = change.mergeInto
    AlertDialog(onDismissRequest = close, title = { Text(if (merge != null) "合并相同规格？" else if (deleting) "移除${change.next.name}？" else change.next.name) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val before = change.old?.current?.base?.cpf?.displaySlash()
            val after = change.next.current.base.cpf?.displaySlash()
            if (merge != null) {
                Text("${change.next.name} → ${merge.name} · 每 ${merge.current.base.amount.display()}${merge.current.base.unit} · ${after ?: "仅成分"}")
                Text("保留目标档案，原名称和别名一并加入。营养相同的明细改连到目标，其余保留独立快照。热量不变。")
                changes.forEach { impact ->
                    Text("${impact.date?.withWeekday() ?: "整餐模板"} · ${impact.title} · ${if (impact.after?.ref == null) "留快照" else "改关联"}",style = MaterialTheme.typography.bodySmall)
                }
            } else if (deleting) Text("解除 ${changes.size} 项关联，保留已记份量和营养。") else {
                Text(listOfNotNull(before, after).joinToString(" → ").ifBlank { "仅记录标签成分" })
                if (changes.isNotEmpty()) {
                    Options(listOf(false, true), correcting, { if (it) "纠正历史" else "今后使用" }) { correcting = it }
                    if (correcting) {
                        val affected = changes.filter { it.selectionId in selected }
                        Text("已选 ${affected.filter { it.date == null }.distinctBy { it.owner }.size} 模板 · ${affected.filter { it.date != null }.distinctBy { it.owner }.size} 条 · ${affected.mapNotNull { it.date }.distinct().size} 天")
                        Text("总变化 ${affected.filter { it.date != null }.sumOf { it.delta }.display()} kcal")
                        changes.forEach { impact ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(impact.selectionId in selected, { checked -> selected = if (checked) selected + impact.selectionId else selected - impact.selectionId }, enabled = impact.after != null)
                                Column {
                                    Text("${impact.date?.withWeekday() ?: "整餐模板"} · ${impact.title}")
                                    val diff = impact.after?.let { "${impact.before.cpf?.displaySlash() ?: "—"} → ${it.cpf?.displaySlash() ?: "—"} g · ${impact.delta.display()} kcal" }
                                    Text(diff ?: "无法换算", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    } else Text("过去的餐次和已选版本保持原样")
                }
            }
        }
    }, confirmButton = { Button({ confirm(if (correcting) selected else emptySet()) }, enabled = !busy && (!correcting || selected.isNotEmpty())) { Text(if (merge != null) "确认合并" else if (deleting) "移除" else "确认保存") } }, dismissButton = { TextButton(close) { Text("返回") } })
}
