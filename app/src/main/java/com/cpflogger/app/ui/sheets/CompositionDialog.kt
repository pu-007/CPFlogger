@file:OptIn(ExperimentalLayoutApi::class)
package com.cpflogger.app.ui.sheets

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cpflogger.app.*
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.components.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

@Composable
internal fun EntryField(value: String, label: String, modifier: Modifier = Modifier.fillMaxWidth(), change: (String) -> Unit) {
    OutlinedTextField(value, change, modifier, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(15.dp))
}

@Composable
internal fun <T> Options(values: List<T>, current: T, label: (T) -> String, choose: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        values.forEach { value -> FilterChip(current == value, { choose(value) }, { Text(label(value)) }) }
    }
}

@Composable
fun CompositionDialog(initial: Meal, state: AppUiState, template: Boolean, close: () -> Unit,
                      onPartsChanged: (List<FoodItem>) -> Unit = {}, save: (Meal) -> Unit) {
    var parts by remember { mutableStateOf(initial.items) }
    LaunchedEffect(parts) { onPartsChanged(parts) }
    var name by remember { mutableStateOf(initial.note) }
    var time by remember { mutableStateOf(initial.time) }
    var slot by remember { mutableStateOf(initial.slot) }
    var training by remember { mutableStateOf(initial.training) }
    var exact by remember { mutableStateOf(initial.isExactWeight) }
    val isNew = state.day?.meals?.none { it.id == initial.id } == true && !template
    var actual by remember { mutableStateOf(initial.actualDate ?: if (isNew) state.selectedDate.actualDay(initial.time, state.preferences.dayBoundary) else state.selectedDate) }
    var editing by remember { mutableStateOf<FoodItem?>(null) }
    var adding by remember { mutableStateOf(false) }
    var timing by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(false) }
    val factor = if (exact) BigDecimal.ONE else if (!initial.isExactWeight) initial.factor else state.day!!.factor
    val moment = actual.atTime(time).atZone(initial.zone)
    val versions = remember(moment, parts, state.foods, isNew) {
        if (!isNew) emptyList() else parts.mapNotNull { item ->
            val ref = item.ref ?: return@mapNotNull null
            val food = state.foods.singleOrNull { it.id == ref.food } ?: return@mapNotNull null
            val revision = food.forMinute(moment) ?: return@mapNotNull null
            if (ref.revision == revision.id) null else item to food.item(revision)
        }
    }
    var retained by remember(moment, parts) { mutableStateOf(emptySet<java.util.UUID>()) }
    val unresolved = versions.filterNot { it.first.id in retained }
    val raw = parts.totalCpf()
    AlertDialog(onDismissRequest = close, title = {
        Column {
            Text(if (template) "整餐模板" else "${parts.size} 项 · ${raw.scale(factor).kcal.display(0)} kcal")
            Text("碳 / 蛋 / 脂  ${raw.displaySlash()} g", style = MaterialTheme.typography.bodyMedium)
        }
    }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            EntryField(name, "餐名") { name = it }
            if (!template) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ clock = true }) { ActionLabel(MealGlyph.History, time.toString()) }
                    TextButton({ timing = !timing }) { ActionLabel(MealGlyph.Tag, slot.label) }
                }
                if (timing) {
                    Options(MealSlot.entries, slot, { it.label }) { slot = it }
                    Options(TrainingTag.entries, training, { it.label }) { training = it }
                    Text("实际日期 · 记在 ${state.selectedDate.withWeekday()}")
                    Options(listOf(state.selectedDate, state.selectedDate.plusDays(1)), actual, { it.withWeekday() }) { actual = it }
                }
            }
            unresolved.forEach { (part, applicable) ->
                Text("${part.name} · 这个时间使用的是另一版规格", color = MaterialTheme.colorScheme.tertiary)
                val switched = runCatching { part.copy(base = applicable.base, ref = applicable.ref) }.getOrNull()
                Text("${part.cpf!!.displaySlash()} → ${switched?.cpf?.displaySlash() ?: "单位不同，请重新选量"} g", style = MaterialTheme.typography.bodySmall)
                Row {
                    TextButton({ retained = retained + part.id }) { Text("保留所选") }
                    TextButton({
                        val replacement = switched ?: applicable.copy(id = part.id)
                        parts = parts.map { if (it.id == part.id) replacement else it }
                        if (switched == null) editing = replacement
                    }) { Text(if (switched == null) "重新选量" else "按当时规格") }
                }
            }
            parts.forEach { part ->
                Surface(onClick = { editing = part }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${part.name} · ${part.quantity.display()}${part.unit}", style = MaterialTheme.typography.titleSmall)
                            Text("${part.cpf!!.displaySlash()} g · ${part.base.evidence.label}", style = MaterialTheme.typography.bodySmall)
                            if (part.reason.isNotBlank()) Text(part.reason, style = MaterialTheme.typography.bodySmall)
                        }
                        if (part.actual == null && part.delta.all { it.signum() == 0 }) {
                            val step = part.base.amountIn(part.unit)
                            listOf(-1, 1).forEach { direction ->
                                val amount = part.quantity + step * direction.toBigDecimal()
                                IconButton({ parts = parts.map { if (it.id == part.id) it.copy(quantity = amount) else it } },
                                    Modifier.semantics { contentDescription = (if (direction < 0) "减少" else "增加") + part.name + "一份" },
                                    enabled = amount.signum() > 0 && amount <= 100000.toBigDecimal()) {
                                    Text(if (direction < 0) "−" else "+", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        } else Glyph(MealGlyph.Scale, MaterialTheme.colorScheme.primary)
                    }
                }
            }
            TextButton({ adding = true }) { ActionLabel(MealGlyph.Add, "添加食物") }
            if (!template) Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(exact, { exact = it }); Text("按原值 · 当前 ×${factor.display(2)}")
            }
            Text(if (template) "仅更新模板，已记餐次保持原样" else "仅调整本餐，不改饮食库", style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = {
        Button({ save(initial.composed(parts, name.trim()).copy(time = time, slot = slot, training = training, factor = factor,
            actualDate = actual.takeUnless { it == state.selectedDate }, isExactWeight = exact)) }, enabled = !state.busy && unresolved.isEmpty()) { Text(if (template) "更新模板" else "保存这一餐") }
    }, dismissButton = { TextButton(close) { Text("取消") } })
    if (clock) MealClockTimePickerDialog(title = actual.withWeekday(), initialTime = time, onDismiss = { clock = false }, onConfirm = {
        if (slot == MealSlot.suggest(time)) slot = MealSlot.suggest(it)
        if (isNew && actual == state.selectedDate.actualDay(time, state.preferences.dayBoundary)) actual = state.selectedDate.actualDay(it, state.preferences.dayBoundary)
        time = it; clock = false
    })
    editing?.let { selected ->
        PartDialog(selected, parts.size > 1, { editing = null }) { updated ->
            parts = parts.mapNotNull { if (it.id == selected.id) updated else it }; editing = null
        }
    }
    if (adding) {
        var input by remember { mutableStateOf("") }
        val parsed = parseMeal(input)
        AlertDialog(onDismissRequest = { adding = false }, title = { Text("添加食物") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                EntryField(input, "例如 0.5/6/5 #鸡蛋") { input = it }
                state.foods.filterNot { it.supplement }.forEach { food ->
                    TextButton({ parts += food.item(food.forMinute(moment) ?: food.current); adding = false }) { ActionLabel(MealGlyph.Add, food.name) }
                }
            }
        }, confirmButton = { Button({ parts += FoodItem.single(parsed!!); adding = false }, enabled = parsed != null) { Text("添加") } })
    }
}

@Composable
private fun PartDialog(item: FoodItem, removable: Boolean, close: () -> Unit, save: (FoodItem?) -> Unit) {
    var qty by remember { mutableStateOf(item.quantity.toPlainString()) }
    var unit by remember { mutableStateOf(item.unit) }
    var percent by remember { mutableStateOf(item.eaten.movePointRight(2).stripTrailingZeros().toPlainString()) }
    var override by remember { mutableStateOf(item.actual != null) }
    var adjustment by remember { mutableStateOf(item.delta.joinToString("/")) }
    var grams by remember { mutableStateOf(item.cpf!!.input()) }
    var reason by remember { mutableStateOf(item.reason) }
    val result = runCatching {
        item.copy(quantity = qty.toBigDecimal(), unit = unit, eaten = percent.toBigDecimal().movePointLeft(2),
            delta = if (override) List(3) { BigDecimal.ZERO } else adjustment.split('/').map(String::toBigDecimal),
            actual = if (override) Macros(grams.split('/').map(String::toBigDecimal)) else null,
            ref = if (override) null else item.ref, reason = reason.trim())
    }.getOrNull()
    AlertDialog(onDismissRequest = close, title = { Text(item.name) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EntryField(qty, "数量 · $unit", Modifier.weight(1f)) { qty = it }
                EntryField(percent, "实吃 %", Modifier.weight(1f)) { percent = it }
            }
            val units = listOf(item.base.unit) + item.base.conversions.keys
            if (units.size > 1) Options(units, unit, { it }) { unit = it }
            Options(listOf(false, true), override, { if (it) "直接改值" else "分项增减" }) { override = it }
            if (override) {
                EntryField(grams, "实吃碳蛋脂 · g") { grams = it }
                Text("仅此项解除关联，不再按份量换算")
            } else EntryField(adjustment, "增减克数，如 0/0/-5") { adjustment = it }
            EntryField(reason, "调整依据，如少放半包油") { reason = it }
            Text(result?.cpf?.let { "${it.displaySlash()} g · ${it.kcal.display(0)} kcal" } ?: "请检查份量、三项克数和调整依据")
            if (removable) TextButton({ save(null) }) { ActionLabel(MealGlyph.Delete, "移出本餐") }
        }
    }, confirmButton = { Button({ save(result!!) }, enabled = result != null) { Text("确定") } }, dismissButton = { TextButton(close) { Text("取消") } })
}
