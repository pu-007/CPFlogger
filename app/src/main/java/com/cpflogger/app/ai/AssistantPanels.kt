@file:OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
package com.cpflogger.app.ai

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cpflogger.app.*
import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable
fun ReferenceChooser(model: DayModel, state: AppUiState, file: () -> Unit, close: () -> Unit) {
    var category by remember { mutableStateOf("日期") }
    val session = model.assistant
    val d = state.selectedDate
    var from by remember { mutableStateOf(d.toString()) }
    var to by remember { mutableStateOf(d.toString()) }
    val scope = rememberCoroutineScope()
    fun add(vararg refs: Citation) { session.refs = (session.refs + refs).distinctBy { it.label }; close() }
    fun dates(first: LocalDate,last: LocalDate) {
        scope.launch {
            val refs = withContext(Dispatchers.IO) {
                generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.take(90).map { model.journal.load(it).citation() }.toList()
            }
            add(*refs.toTypedArray())
        }
    }
    ModalBottomSheet(onDismissRequest = close,sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState()).imePadding()) {
            Text("引用资料",style = MaterialTheme.typography.titleLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("日期","单餐","饮食库","指南","档案","文件").forEach { label ->
                    FilterChip(category == label,{ if (label == "文件") { file(); close() } else category = label },{ Text(label) })
                }
            }
            when (category) {
                "日期" -> {
                    val end = weekEndingOn(d)
                    FlowRow {
                        TextButton({ dates(d,d) }) { Text("当前日") }
                        TextButton({ dates(d.minusDays(1),d.minusDays(1)) }) { Text("前一天") }
                        TextButton({ dates(d.minusDays(6),d) }) { Text("近7天") }
                        TextButton({ dates(end.minusDays(6),end) }) { Text("本周") }
                        TextButton({ dates(end.minusDays(13),end.minusDays(7)) }) { Text("上周") }
                    }
                    OutlinedTextField(from,{ from = it },label = { Text("开始日期") })
                    OutlinedTextField(to,{ to = it },label = { Text("结束日期") })
                    val span = rangeQuery("$from/$to",d,true)
                    TextButton({ dates(span!!.start,span.endInclusive) },enabled = span != null) { Text("添加日期范围 · 最多 90 天") }
                    state.summaries.asReversed().take(30).forEach { s -> TextButton({ dates(s.date,s.date) }) { Text("${s.date} · ${s.mealCount} 餐") } }
                }
                "单餐" -> state.day?.meals?.forEach { meal ->
                    TextButton({ add(Citation("${meal.time} ${meal.note}","$d ${meal.id} ${meal.toEditableInput()}",d,records = mapOf(d to listOf(meal)))) }) { Text("${meal.time} ${meal.note}") }
                }
                "饮食库" -> state.library.forEach { item -> TextButton({ add(Citation("饮食库 · ${item.food.note}",item.food.input())) }) { Text(item.food.note.ifBlank { "未命名餐次" }) } }
                "指南" -> ReferenceCatalog.ALL_SHEETS.forEach { meta -> TextButton({
                    add(Citation(meta.title,model.referenceRepo.readBundledRaw(meta.path),path = meta.path))
                }) { Text(meta.title) } }
                "档案" -> {
                    TextButton({ add(Citation("身体档案",state.measurements.takeLast(30).joinToString { "${it.date} ${it.weightKg}kg ${it.heightCm}cm" })) }) { Text("最近 30 次实测") }
                    TextButton({ add(Citation("当前计划","${state.activePlan?.phase?.label} ${state.day?.target?.kcal} kcal ${state.day?.target?.quotas?.displaySlash()}g")) }) { Text("当前饮食计划") }
                    TextButton({ add(Citation("$d 私人笔记",state.day?.note.orEmpty())) }) { Text("主动附上私人笔记") }
                }
            }
        }
    }
}

@Composable
fun ChatHistory(session: AssistantSession,close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(session.personal.chats()) }
    var edit by remember { mutableStateOf<Chat?>(null) }
    ModalBottomSheet(onDismissRequest = close) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
            OutlinedTextField(query,{ query = it },label = { Text("搜索对话") },modifier = Modifier.fillMaxWidth())
            all.filter { chat -> query in chat.title || chat.turns.any { query in it.text } }.forEach { chat ->
                Row(Modifier.fillMaxWidth()) {
                    TextButton({ session.start(chat); close() },Modifier.weight(1f)) { Text(chat.title) }
                    TextButton({ edit = chat }) { Text("管理") }
                }
            }
        }
    }
    edit?.let { chat ->
        var name by remember { mutableStateOf(chat.title) }
        AlertDialog(onDismissRequest = { edit = null },title = { Text("管理对话") },text = { OutlinedTextField(name,{ name = it },singleLine = true) },
            confirmButton = { TextButton({ val next = chat.copy(title = name); session.personal.save(next); if (chat.id == session.chat.id) session.chat = next; all = session.personal.chats(); edit = null }) { Text("保存名称") } },
            dismissButton = { TextButton({ session.personal.delete(chat.id); if (session.chat.id == chat.id) session.start(); all = session.personal.chats(); edit = null }) { Text("确认删除") } })
    }
}

@Composable
fun ProposalCard(text: String,model: DayModel,state: AppUiState,done: () -> Unit) {
    if (text.lineSequence().none(::isProposalLine)) return
    val actions by produceState<List<Proposal>?>(null,text,state.selectedDate,model.assistant.used) {
        value = withContext(Dispatchers.IO) { model.journal.proposals(text,state.selectedDate,model.assistant.used) }
    }
    val checked = actions ?: return
    if (checked.isEmpty()) {
        Text("未修改数据。请引用原餐并检查日期、份量或目标后重试。",color = MaterialTheme.colorScheme.error)
        return
    }
    Surface(shape = RoundedCornerShape(16.dp),color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(14.dp)) {
            Text("确认后生效 · ${checked.size} 项",style = MaterialTheme.typography.titleMedium)
            Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
            for (action in checked) Text(when (action) {
                is Proposal.Change -> "${action.date} ${action.before.time} ${action.before.toEditableInput()} → ${action.after?.input() ?: "删除"}" + if (action.before.libraryId != null) "（解除关联）" else ""
                is Proposal.Goal -> "${state.selectedDate} ${action.target.kcal} kcal · ${action.target.ratioDisplay}" + if (state.isToday) "，同步同阶段同日型默认目标" else "，只改当天"
                is Proposal.Weight -> "${state.selectedDate} 记录 ${action.body.heightCm} cm · ${action.body.weightKg} kg"
                is Proposal.Fact -> "${action.category} · ${action.value}"
            })
            }
            Button({ when (val action = checked.first()) {
                is Proposal.Change -> model.applyChanges(checked.filterIsInstance<Proposal.Change>(),done)
                is Proposal.Goal -> model.saveDayTargetWithBoundary(action.target,done)
                is Proposal.Weight -> model.recordBodyMeasurement(action.body.heightCm,action.body.weightKg,done)
                is Proposal.Fact -> { val f = model.assistant.personal; f.remember(action.category,f.memory().getValue(action.category)+action.value); done() }
            } },enabled = !state.busy) { Text("确认应用") }
        }
    }
}
