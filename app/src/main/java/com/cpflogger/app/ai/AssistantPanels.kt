@file:OptIn(ExperimentalLayoutApi::class,ExperimentalMaterial3Api::class)
package com.cpflogger.app.ai

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import com.cpflogger.app.ui.components.*
import androidx.compose.ui.unit.dp
import com.cpflogger.app.*
import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import kotlinx.coroutines.*
import java.time.LocalDate

@Composable
fun ReferenceChooser(model: DayModel, state: AppUiState, close: () -> Unit) {
    var category by remember { mutableStateOf("日期") }
    val session = model.assistant
    val d = state.selectedDate
    var from by remember { mutableStateOf(d.toString()) }
    var to by remember { mutableStateOf(d.toString()) }
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(session.refs) }
    var query by remember(category) { mutableStateOf("") }
    var range by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    fun toggle(ref: Citation) {
        chosen = if (chosen.any { it.label == ref.label }) chosen.filterNot { it.label == ref.label } else chosen + ref
    }
    @Composable fun Option(label: String, title: String = label, action: () -> Unit) {
        if (!title.contains(query,true)) return
        val checked = chosen.any { it.label == label }
        Surface(onClick = action,enabled = !reading,shape = RoundedCornerShape(16.dp),color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                Text(title,Modifier.weight(1f),maxLines = 2,overflow = TextOverflow.Ellipsis)
                Checkbox(checked,null)
            }
        }
    }
    fun dates(first: LocalDate,last: LocalDate) {
        reading = true
        scope.launch {
            try {
            val refs = withContext(Dispatchers.IO) {
                generateSequence(first) { it.plusDays(1) }.takeWhile { it <= last }.take(90).map { model.journal.load(it).citation() }.toList()
            }
            if (first == last) toggle(refs.single()) else chosen = (chosen + refs).distinctBy { it.label }
            } catch (_: Exception) { error = "读取失败，请检查日期" } finally { reading = false }
        }
    }
    ModalBottomSheet(onDismissRequest = close,sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxHeight(.88f).padding(horizontal = 16.dp).imePadding(),verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("引用资料",Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
                TextButton(close) { Text("取消") }
            }
            OutlinedTextField(query,{ query = it },placeholder = { Text("搜索$category") },singleLine = true,shape = RoundedCornerShape(18.dp),modifier = Modifier.fillMaxWidth())
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("日期","单餐","饮食库","指南","档案").forEach { label ->
                    FilterChip(category == label,{ category = label },{ Text(label) })
                }
            }
            key(category) { Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(7.dp)) {
            when (category) {
                "日期" -> {
                    val end = weekEndingOn(d)
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton({ range = !range }) { Text("自选范围") }
                        TextButton({ dates(d.minusDays(6),d) }) { Text("近7天") }
                        TextButton({ dates(end.minusDays(6),d) }) { Text("本周") }
                        TextButton({ dates(end.minusDays(13),end.minusDays(7)) }) { Text("上周") }
                    }
                    if (range) {
                    OutlinedTextField(from,{ from = it },label = { Text("开始日期") })
                    OutlinedTextField(to,{ to = it },label = { Text("结束日期") })
                    val span = rangeQuery("$from/$to",d,true)
                    TextButton({ dates(span!!.start,span.endInclusive) },enabled = span != null) { Text("添加日期范围 · 最多 90 天") }
                    }
                    val counts = state.summaries.associate { it.date to it.mealCount }
                    (listOf(d,d.minusDays(1))+counts.keys.sortedDescending()).distinct().filter { query in it.toString() }.take(90).forEach { date ->
                        Option(date.withWeekday(),"${date.withWeekday()}   ·   ${counts[date] ?: 0} 餐") { dates(date,date) }
                    }
                }
                "单餐" -> state.day?.meals?.forEach { meal ->
                    val label = "${meal.time} ${meal.note} · ${meal.id.toString().take(6)}"
                    Option(label,"${meal.time}  ${meal.note}") { toggle(Citation(label,"$d ${meal.id} ${meal.toEditableInput()}",d,records = mapOf(d to listOf(meal)))) }
                }
                "饮食库" -> {
                    state.foods.forEach { food ->
                        val citation = food.citation()
                        Option(citation.label, "${food.name} · ${food.current.base.specification.ifBlank { food.current.base.evidence.label }}") { toggle(citation) }
                    }
                    state.library.forEach { item ->
                    val label = "饮食库 · ${item.food.note} · ${item.id.toString().take(6)}"
                    Option(label,item.food.note.ifBlank { "未命名餐次" }) { toggle(item.citation()) }
                }
                }
                "指南" -> ReferenceCatalog.ALL_SHEETS.forEach { meta -> Option(meta.title) {
                    toggle(Citation(meta.title,model.referenceRepo.readBundledRaw(meta.path),path = meta.path))
                } }
                "档案" -> {
                    Option("身体档案","身体档案 · 最近 30 次实测") { toggle(Citation("身体档案",state.measurements.takeLast(30).joinToString { "${it.date} ${it.weightKg}kg ${it.heightCm}cm" })) }
                    Option("当前计划") { toggle(Citation("当前计划","${state.activePlan?.phase?.label} ${state.day?.target?.kcal} kcal ${state.day?.target?.quotas?.displaySlash()}g")) }
                    Option("$d 私人笔记") { toggle(Citation("$d 私人笔记",state.day?.note.orEmpty())) }
                }
            }
            } }
            if (reading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotBlank()) Text(error,color = MaterialTheme.colorScheme.error)
            if (chosen.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                chosen.forEach { ref -> InputChip(true,{ toggle(ref) },{ Text("${ref.label.take(18)} ×") }) }
            }
            if (chosen.sumOf { it.content.length + it.label.length + 4 } > session.options.limit) Text("超过上下文长度，末尾资料将截断",style = MaterialTheme.typography.bodySmall)
            Button({
                session.selectRefs(chosen); close()
            },Modifier.fillMaxWidth().padding(bottom = 12.dp),enabled = !reading) { Text("确认引用 · ${chosen.size}") }
        }
    }
}

@Composable
fun ConversationRow(chat: Chat, open: () -> Unit, manage: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick = open).padding(start = 14.dp,end = 10.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Glyph(MealGlyph.History,colors.secondary)
        Column(Modifier.weight(1f).padding(vertical = 12.dp),verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(chat.title.ifBlank { "未命名对话" },style = MaterialTheme.typography.titleSmall,maxLines = 1,overflow = TextOverflow.Ellipsis)
            if (manage != null) chat.turns.lastOrNull()?.let { turn ->
                Text(turn.text.trimStart('#',' ','*').replace('\n',' '),style = MaterialTheme.typography.bodyMedium,color = colors.onSurfaceVariant,maxLines = 1,overflow = TextOverflow.Ellipsis)
            }
        }
        if (manage == null) Text("›",Modifier.padding(end = 8.dp),style = MaterialTheme.typography.titleLarge,color = colors.secondary)
        else TextButton(manage) { Text("管理") }
    }
}

@Composable
fun ChatHistory(session: AssistantSession,close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    val all by produceState(emptyList<Chat>(),revision) { value = withContext(Dispatchers.IO) { session.personal.chats() } }
    var edit by remember { mutableStateOf<Chat?>(null) }
    val filtered = remember(all,query) { all.filter { chat -> chat.title.contains(query,true) || chat.turns.any { it.text.contains(query,true) } } }
    ModalBottomSheet(onDismissRequest = close,sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),containerColor = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.84f).imePadding().padding(horizontal = 16.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("历史对话",Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
                TextButton(close) { Text("完成") }
            }
            OutlinedTextField(query,{ query = it },placeholder = { Text("搜索标题或对话内容") },singleLine = true,
                shape = MaterialTheme.shapes.large,modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(8.dp),contentPadding = PaddingValues(bottom = 16.dp)) {
                if (filtered.isEmpty()) item { Text(if (query.isBlank()) "还没有历史对话" else "没有找到相关对话",Modifier.padding(16.dp),color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(filtered,key = { it.id.toString() }) { chat ->
                    Surface(shape = MaterialTheme.shapes.medium,color = if (session.chat.id == chat.id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                        ConversationRow(chat,{ session.start(chat); close() },{ edit = chat })
                    }
                }
            }
        }
    }
    edit?.let { chat ->
        var name by remember { mutableStateOf(chat.title) }
        var deleting by remember { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { edit = null },title = { Text(if (deleting) "删除这段对话？" else "管理对话") },text = {
            if (deleting) Text("「${chat.title}」删除后无法恢复。")
            else OutlinedTextField(name,{ name = it },label = { Text("对话名称") },singleLine = true)
        },confirmButton = {
            if (deleting) Button({ session.personal.delete(chat.id); if (session.chat.id == chat.id) session.start(); revision++; edit = null },colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("确认删除") }
            else Button({ val next = chat.copy(title = name.trim()); session.personal.save(next); if (chat.id == session.chat.id) session.chat = next; revision++; edit = null },enabled = name.isNotBlank()) { Text("保存名称") }
        },dismissButton = {
            if (deleting) TextButton({ deleting = false }) { Text("取消") }
            else TextButton({ deleting = true }) { Text("删除",color = MaterialTheme.colorScheme.error) }
        })
    }
}

@Composable
fun ProposalCard(text: String,model: DayModel,state: AppUiState,done: () -> Unit, saveFact: (Proposal.Fact) -> Unit) {
    if (!model.assistant.options.service.tools || text.lineSequence().none(::isProposalLine)) return
    val actions by produceState<List<Proposal>?>(null,text,state.selectedDate,model.assistant.used) {
        value = withContext(Dispatchers.IO) { model.journal.proposals(text,state.selectedDate,model.assistant.used) }
    }
    val checked = actions ?: return
    var excluded by remember(checked) { mutableStateOf(emptySet<Proposal>()) }
    val selected = checked - excluded
    if (checked.isEmpty()) {
        Text("未修改数据。请引用原餐并检查日期、份量或目标后重试。",color = MaterialTheme.colorScheme.error)
        return
    }
    Surface(shape = RoundedCornerShape(16.dp),color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.padding(14.dp)) {
            Text("确认后生效 · ${selected.size} 项",style = MaterialTheme.typography.titleMedium)
            Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
            for (action in checked) Row(verticalAlignment = Alignment.CenterVertically) {
                if (checked.size > 1) Checkbox(action !in excluded, { keep -> excluded = if (keep) excluded - action else excluded + action })
                Text(when (action) {
                is Proposal.Change -> "${action.date.withWeekday()} ${action.before.time} ${action.before.toEditableInput()} → ${action.after?.input() ?: "删除"}" + if (action.before.libraryId != null) "（解除关联）" else ""
                is Proposal.Goal -> "${state.selectedDate} ${action.target.kcal} kcal · ${action.target.ratioDisplay}" + if (state.isToday) "，同步同阶段同日型默认目标" else "，只改当天"
                is Proposal.Weight -> "${state.selectedDate} 记录 ${action.body.heightCm} cm · ${action.body.weightKg} kg"
                is Proposal.Fact -> "${action.category} · ${action.value}"
            })
            }
            }
            Button({ when (val action = selected.first()) {
                is Proposal.Change -> model.applyChanges(selected.filterIsInstance<Proposal.Change>(),done)
                is Proposal.Goal -> model.saveDayTargetWithBoundary(action.target,done)
                is Proposal.Weight -> model.recordBodyMeasurement(action.body.heightCm,action.body.weightKg,done)
                is Proposal.Fact -> saveFact(action)
            } },enabled = !state.busy && selected.isNotEmpty()) { Text("确认应用") }
        }
    }
}
