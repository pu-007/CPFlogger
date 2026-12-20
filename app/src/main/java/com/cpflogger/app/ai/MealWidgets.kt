@file:OptIn(ExperimentalLayoutApi::class)
package com.cpflogger.app.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cpflogger.app.AppUiState
import com.cpflogger.app.DayModel
import com.cpflogger.app.data.MetadataChange
import com.cpflogger.app.domain.*
import com.cpflogger.app.nowTime
import com.cpflogger.app.ui.components.*
import com.cpflogger.app.ui.sheets.*
import java.time.LocalTime
import java.util.UUID

internal fun FoodProfile.packTitle() = listOf(name, brand, current.base.specification).filter(String::isNotBlank).joinToString(" · ")

@Composable
internal fun MetadataCard(changes: List<MetadataChange>, model: DayModel, state: AppUiState,
                          feedback: (String) -> Unit, saved: (String, () -> Unit) -> Unit) {
    var selected by remember(changes) { mutableStateOf(changes.toSet()) }
    val stale = selected.any { it.before !in state.foods }
    Surface(shape = RoundedCornerShape(22.dp),color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("整理饮食库 · ${selected.size} 项", style = MaterialTheme.typography.titleMedium)
            Text("只补充别名或包装，不改变营养和已记餐次。", style = MaterialTheme.typography.bodySmall)
            changes.forEach { change ->
                val food = change.before
                val base = food.current.base
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(change in selected, role = Role.Checkbox) { checked ->
                    selected = if (checked) selected + change else selected - change
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(change in selected,null)
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(food.packTitle())
                        Text("每 ${base.amount.display()}${base.unit} · ${base.cpf?.displaySlash()?.plus(" g") ?: "仅成分"} · ${base.evidence.label}", style = MaterialTheme.typography.bodySmall)
                        val aliases = change.after.aliases - change.before.aliases
                        if (aliases.isNotEmpty()) Text("新增别名 · ${aliases.joinToString()}", style = MaterialTheme.typography.bodySmall)
                        if (change.before.packaging != change.after.packaging) Text("${change.before.packaging.label} → ${change.after.packaging.label}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (stale) Text("档案已变化，请重新整理。",color = MaterialTheme.colorScheme.error)
            Button({
                val batch = selected.toList()
                model.reviseMetadata(batch, failed = { feedback("未能补充，请重新核对档案。") }) {
                    if (model.assistant.metadata == changes) model.assistant.proposalActive = false
                    saved("已补充 ${batch.size} 份档案") {
                        model.reviseMetadata(batch.map { MetadataChange(it.after, it.before) },
                            failed = { feedback("未能撤销，请核对档案是否已变化。") },
                            done = { feedback("已撤销整理") })
                    }
                }
            }, enabled = selected.isNotEmpty() && !stale && !state.busy) { Text("确认补充") }
        }
    }
}

@Composable
internal fun LabelReminderDialog(profile: FoodProfile, foods: List<FoodProfile>, session: AssistantSession, calibrate: () -> Unit) {
    var more by remember(profile.id) { mutableStateOf(false) }
    var error by remember(profile.id) { mutableStateOf("") }
    fun rememberChoice(value: String) {
        runCatching { session.personal.setLabelReminder(profile.id, value) }
            .onSuccess { session.labelReminder = null }
            .onFailure { error = "提醒偏好未保存，请稍后重试" }
    }
    fun later() = rememberChoice(java.time.LocalDate.now().plusDays(7).toString())
    AlertDialog(onDismissRequest = { if (error.isBlank()) later() else session.labelReminder = null }, title = { Text("${profile.packTitle()} · 已记入") }, text = {
        Column {
            Text("有标签的话，拍一张营养表和净含量，下次会更准。")
            if (more) {
                TextButton({
                    runCatching { session.personal.choosePack(profile, foods, true) }.onSuccess {
                        session.invalidateMemory(); session.labelReminder = null
                    }.onFailure { error = "未能更新默认规格，请重试" }
                }) { Text("一直买这个 · 设为同名食物默认规格") }
                TextButton({ rememberChoice("没有包装") }) { Text("没有包装") }
                TextButton({ rememberChoice("不再提醒") }) { Text("这款不再提醒") }
            } else TextButton({ more = true }) { Text("提醒设置") }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
        }
    }, dismissButton = { TextButton(::later) { Text("以后再说") } }, confirmButton = {
        Button({ session.labelReminder = null; calibrate() }) { ActionLabel(MealGlyph.Camera, "核对标签") }
    })
}

@Composable
internal fun LabelReview(draft: LabelDraft, model: DayModel, state: AppUiState, done: () -> Unit) {
    var editing by remember(draft) { mutableStateOf(false) }
    var preview by remember(draft) { mutableStateOf<com.cpflogger.app.data.FoodPreview?>(null) }
    val stale = draft.original !in state.foods
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${draft.original.name} · 待核对", style = MaterialTheme.typography.titleMedium)
            listOf("原档案" to draft.original, "新标签" to draft.proposed).forEach { (label, food) ->
                val base = food.current.base
                Text("$label · 每 ${base.amount.display()}${base.unit} · ${base.cpf?.displaySlash()?.plus(" g") ?: "仅成分"}")
                Text(listOf(food.brand, base.specification, base.label.entries.joinToString { "${it.key} ${it.value}" }).filter(String::isNotEmpty).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            }
            if (stale) Text("档案已变化，请重新引用。", color = MaterialTheme.colorScheme.error)
            Button({ editing = true }, Modifier.fillMaxWidth(), enabled = !stale && !state.busy) { ActionLabel(MealGlyph.Tag, "核对规格和克数") }
        }
    }
    if (editing) ProfileEditor(draft.original, draft.original.supplement, { editing = false }, draft.proposed) { next ->
        model.previewFood(draft.original, next) { preview = it }
    }
    preview?.let { proposal -> ImpactDialog(proposal, state.busy, { preview = null }) { selected ->
        model.commitFood(proposal, selected) { preview = null; editing = false; done() }
    } }
}

@Composable
internal fun QuestionCard(session: AssistantSession, state: AppUiState, camera: () -> Unit, album: () -> Unit) {
    val group = session.questions
    val previousPhotos = remember(group) { session.photos.toSet() }
    val answers = remember(group) { mutableStateMapOf<String, String>() }
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(22.dp), color = colors.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionLabel(MealGlyph.Magic, "确认一下")
            group.forEach { question -> key(question) {
                val id = question.id
                var custom by remember { mutableStateOf("") }
                var selected by remember { mutableStateOf(emptySet<String>()) }
                var skipped by remember { mutableStateOf(false) }
                Text(question.title, style = MaterialTheme.typography.titleMedium)
                if (!skipped) {
                    val answer = when (question.kind) {
                        "single", "multiple" -> {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                question.options.forEach { (code, label) ->
                                    FilterChip(code in selected, {
                                        selected = when {
                                            code in selected -> selected - code
                                            question.kind == "single" -> setOf(code)
                                            else -> selected + code
                                        }
                                        custom = ""
                                    }, { Text(label) })
                                }
                            }
                            if (question.custom) EntryField(custom, "其他") { custom = it.take(100); selected = emptySet() }
                            custom.trim().ifEmpty { selected.joinToString("、") { question.options.getValue(it) } }
                        }
                        "quantity" -> {
                            val choices = question.options.values.map { it.removeSuffix(question.unit).trim() }.filter(question::validAmount)
                            if (choices.isNotEmpty()) Options(choices, custom, { "$it${question.unit}" }) { custom = it }
                            EntryField(custom, "数量 · ${question.unit}") { custom = it.take(10) }
                            if (custom.isNotEmpty() && !question.validAmount(custom)) Text("请输入 ${question.min}–${question.max} ${question.unit}，最多三位小数", color = colors.error, style = MaterialTheme.typography.bodySmall)
                            if (question.validAmount(custom)) "$custom${question.unit}" else ""
                        }
                        "datetime" -> {
                            var date by remember { mutableStateOf(state.selectedDate) }
                            var time by remember { mutableStateOf<LocalTime?>(null) }
                            var picking by remember { mutableStateOf(false) }
                            Options(listOf(state.selectedDate.minusDays(1), state.selectedDate, state.selectedDate.plusDays(1)), date, { it.withWeekday() }) { date = it }
                            TextButton({ picking = true }) { ActionLabel(MealGlyph.History, time?.toString() ?: "选择时间") }
                            if (picking) MealClockTimePickerDialog(date.withWeekday(), time ?: nowTime(), { picking = false }, { time = it; picking = false })
                            time?.let { value ->
                                val dietary = date.atTime(value).dietDate(state.preferences.dayBoundary)
                                Text("建议记在 ${dietary.withWeekday()}", style = MaterialTheme.typography.bodySmall)
                                "${date.withWeekday()} $value，建议归属 $dietary"
                            }.orEmpty()
                        }
                        "photo" -> {
                            Row {
                                TextButton(camera, enabled = session.canAddPhoto) { ActionLabel(MealGlyph.Camera, "补拍") }
                                TextButton(album, enabled = session.canAddPhoto) { ActionLabel(MealGlyph.Image, "相册") }
                            }
                            val added = session.photos.count { it !in previousPhotos }
                            if (added > 0) "已补充 $added 张图片" else ""
                        }
                        else -> {
                            EntryField(custom, "补充说明") { custom = it.take(150) }
                            custom.trim()
                        }
                    }
                    SideEffect { answers[id] = answer }
                } else SideEffect { answers[id] = "跳过" }
                if (question.optional) TextButton({ skipped = !skipped }) { Text(if (skipped) "已跳过 · 重选" else "先跳过") }
            } }
            if (session.photos.isNotEmpty() || session.refs.isNotEmpty()) Text("继续时会一并发送输入框里的图片与引用，可点 × 移除。", style = MaterialTheme.typography.bodySmall)
            Button({ session.answer(group.joinToString("；") { "${it.title} ${answers.getValue(it.id)}" }) }, Modifier.fillMaxWidth(),
                enabled = session.loading == 0 && group.all { !answers[it.id].isNullOrBlank() }) { Text("确认并继续") }
        }
    }
}

@Composable
internal fun CombinationCard(meal: Meal, model: DayModel, state: AppUiState, onLog: (Meal) -> Unit) {
    val session = model.assistant
    val colors = MaterialTheme.colorScheme
    var editing by remember { mutableStateOf(false) }
    val previous = state.day?.meals?.find { it.id == meal.id }
    val valid = (session.originalMeal?.sameRecord(previous) ?: (previous == null)) && meal.items.all { part -> part.ref?.let { ref -> state.foods.any { food ->
        food.id == ref.food && food.revisions.any { it.id == ref.revision && it.base == part.base }
    } } ?: true }
    Surface(shape = RoundedCornerShape(22.dp), color = colors.surface) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("${meal.time} ${meal.slot.label} · ${meal.note}", style = MaterialTheme.typography.titleMedium)
            meal.actualDate?.let { Text("实际 ${it.withWeekday()} · 记在 ${state.selectedDate.withWeekday()}", style = MaterialTheme.typography.bodySmall) }
            meal.items.forEach { part ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${part.name} · ${part.quantity.display()}${part.unit}")
                        Text("${part.cpf!!.displaySlash()} g · ${part.base.evidence.label}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                        if (part.reason.isNotBlank()) Text(part.reason, style = MaterialTheme.typography.bodySmall)
                    }
                    if (part.ref != null) Glyph(MealGlyph.Link, colors.primary)
                    else if (part.actual == null) {
                        val selected = part.id in session.starred
                        IconButton({ session.starred = if (selected) session.starred - part.id else session.starred + part.id },
                            Modifier.semantics { contentDescription = if (selected) "取消收藏${part.name}" else "收藏${part.name}" }) {
                            Text(if (selected) "★" else "☆", color = colors.primary, style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
            }
            HorizontalDivider()
            MacroAmounts(meal.adjusted)
            Text("${meal.raw.kcal.display(0)} × ${meal.factor.display(2)} → ${meal.adjusted.kcal.display(0)} kcal", color = colors.primary)
            if (!valid) Text("原餐或档案已改变，请重新估算。", color = colors.error)
            if (session.starred.isNotEmpty()) Text("同时收藏 ${session.starred.size} 种食物", style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton({ editing = true }) { ActionLabel(MealGlyph.Scale, "调整") }
                Button({ onLog(meal.copy(photos = (meal.photos + session.activePhotos).distinct())) }, Modifier.weight(1f),
                    enabled = valid && !state.busy && session.proposalActive && !session.busy) {
                    Text(if (previous != null) "更新 · ${previous.adjusted.kcal.display(0)} → ${meal.adjusted.kcal.display(0)}" else if (state.isToday) "记入今天" else "记入 ${state.selectedDate.withWeekday()}")
                }
            }
            if (previous != null) TextButton({ onLog(meal.copy(id = UUID.randomUUID(), items = meal.items.map { it.copy(id = UUID.randomUUID()) }, photos = session.activePhotos)) },
                enabled = !state.busy && valid && session.starred.isEmpty()) { Text("保留原餐，另记一餐") }
        }
    }
    if (editing) CompositionDialog(meal, state, false, { editing = false }) { next ->
        session.candidate = next
        session.starred = session.starred.intersect(next.items.filter { it.actual == null && it.ref == null }.map { it.id }.toSet())
        editing = false
    }
}
