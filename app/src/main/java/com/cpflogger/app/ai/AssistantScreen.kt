@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.cpflogger.app.ai

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.animateColorAsState
import com.cpflogger.app.ui.theme.LocalCpfColors
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cpflogger.app.*
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.components.*
import com.cpflogger.app.ui.sheets.MealClockTimePickerDialog
import kotlinx.coroutines.*
import java.util.UUID

@Composable
fun Photos(ids: List<UUID>,remove: ((UUID) -> Unit)? = null) {
    if (ids.isEmpty()) return
    val context = LocalContext.current
    var viewing by remember { mutableStateOf<UUID?>(null) }
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ids.forEach { id ->
            val image by produceState<android.graphics.Bitmap?>(null,id,viewing) {
                value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile((if (remove != null) context.photoDraft(id) else context.attachment(id)).path,
                    BitmapFactory.Options().apply { inSampleSize = if (viewing == id) 1 else 4 }) }
            }
            image?.let { bitmap ->
                Box {
                    Image(bitmap.asImageBitmap(),"餐食照片",Modifier.size(76.dp).clip(RoundedCornerShape(14.dp)).clickable { viewing = id },contentScale = ContentScale.Crop)
                    if (remove != null) IconButton({ remove(id) },Modifier.align(Alignment.TopEnd).size(36.dp).semantics { contentDescription = "移除照片" }) {
                        Surface(shape = RoundedCornerShape(16.dp),color = MaterialTheme.colorScheme.scrim.copy(alpha = .7f)) {
                            Text("×",Modifier.padding(horizontal = 7.dp),color = androidx.compose.ui.graphics.Color.White)
                        }
                    }
                }
                if (viewing == id) AlertDialog(onDismissRequest = { viewing = null }, text = { Image(bitmap.asImageBitmap(),"照片") },
                    confirmButton = { TextButton({ viewing = null }) { Text("关闭") } },dismissButton = {
                        if (remove != null) TextButton({ remove(id); viewing = null }) { Text("移除照片") }
                    })
            }
        }
    }
}

@Composable
private fun Candidate(food: Parsed, session: AssistantSession, state: AppUiState, onLog: (Meal) -> Unit, onLibrary: (Parsed,Boolean) -> Unit) {
    val day = state.day ?: return
    val editing = day.meals.find { day.date == session.logged?.first && it.id == session.logged?.second }
    var draft by remember(food) { mutableStateOf(food.input()) }
    var edit by remember { mutableStateOf(false) }
    var clock by remember { mutableStateOf(false) }
    var time by rememberSaveable { mutableStateOf(editing?.time ?: session.taskTime) }
    val parsed = parseMeal(draft)
    val factor = editing?.factor ?: session.mealFactor ?: day.factor
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(22.dp),color = colors.surface,modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (edit) OutlinedTextField(draft,{ draft = it },label = { Text("原始估算") },maxLines = 7)
            parsed?.let { p ->
                val macros = p.raw.scale(factor)
                val slot = session.mealSlot ?: MealSlot.suggest(time)
                val actualDate = day.date.actualDay(time, state.preferences.dayBoundary).takeUnless { it == day.date }
                fun newMeal() = p.toMeal(time, session.mealFactor ?: day.factor).copy(slot = slot, actualDate = actualDate, photos = session.activePhotos)
                Text(p.note.ifBlank { "本餐估算" },style = MaterialTheme.typography.titleLarge)
                if (editing == null && (session.mealSlot != null || actualDate != null)) {
                    Text("${slot.label} · 实际 ${(actualDate ?: day.date).withWeekday()}", style = MaterialTheme.typography.bodySmall)
                }
                if (p.extras.ingredients.isNotBlank()) Text(p.extras.ingredients,style = MaterialTheme.typography.bodyMedium)
                val balance = day.target?.kcal?.minus(day.total.kcal)?.plus(editing?.adjusted?.kcal ?: java.math.BigDecimal.ZERO)?.minus(macros.kcal)
                val energy = if (factor.compareTo(java.math.BigDecimal.ONE) == 0) "${macros.kcal.display(0)} kcal" else "${p.raw.kcal.display(0)} × ${factor.display(2)} → ${macros.kcal.display(0)} kcal"
                Text(energy + (balance?.let { "  ·  ${if (it.signum() < 0) "超出" else "还剩"} ${it.abs().display(0)} kcal" } ?: ""),color = colors.primary)
                MacroAmounts(macros); EnergyStrip(macros)
                SourcePanel(p.extras.sources)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton({ clock = true }) { Text("$time ▾") }
                    TextButton({ edit = !edit }) { Text(if (edit) "完成" else "编辑") }
                    TextButton({ onLibrary(p,false) }) { ActionLabel(MealGlyph.Add,"另存") }
                    if (session.menu != null) TextButton({ onLibrary(p,true) }) { Text("更新原餐") }
                }
                Button({
                    val meal = editing?.editContent(p)
                    onLog(meal?.copy(time = time, photos = (meal.photos + session.activePhotos).distinct()) ?: newMeal())
                },Modifier.fillMaxWidth(),enabled = !state.busy) {
                    Text(if (editing != null) "更新 ${editing.note} · ${editing.adjusted.kcal.display(0)} → ${macros.kcal.display(0)} kcal" else if (state.isToday) "记入今天" else "记入 ${day.date}")
                }
                if (editing != null) TextButton({
                    onLog(newMeal())
                },enabled = !state.busy) { Text("保留原餐，记为新的一餐") }
            }
            if (parsed == null) Text(correction(draft),color = colors.error)
        }
    }
    if (clock) MealClockTimePickerDialog("用餐时间",time,{ clock = false },{ time = it; clock = false })
}

@Composable
fun AssistantScreen(model: DayModel,state: AppUiState,camera: () -> Unit,settings: () -> Unit,
                    record: () -> Unit, onLog: (Meal) -> Unit,onLibrary: (Parsed,Boolean) -> Unit,
                    feedback: (String) -> Unit, memorySaved: (String,() -> Unit) -> Unit) {
    val session = model.assistant
    val day = state.day ?: return
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    var history by remember { mutableStateOf(false) }
    var memoryOpen by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    var sources by remember { mutableStateOf(false) }
    var albumOwner by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(MAX_PHOTOS)) {
        if (albumOwner == session.photoOwner && session.options.enabled) it.distinct().forEach(session::addPhoto)
        albumOwner = null
    }
    fun openAlbum() { albumOwner = session.photoOwner; picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
    val filePicker = rememberLauncherForActivityResult(OpenMultipleDocuments()) { it.distinct().forEach(session::file) }
    val scroll = rememberScrollState()
    val recent by produceState(emptyList<Chat>(),session.chat,history) {
        if (!history && session.chat.turns.isEmpty()) value = withContext(Dispatchers.IO) { session.personal.chats().take(2) }
    }
    val palette = LocalCpfColors.current
    var composing by remember { mutableStateOf(false) }
    val rim by animateColorAsState(if (composing) colors.primary else colors.outlineVariant)
    var follow by remember(session.chat.id) { mutableStateOf(true) }
    val scrollScope = rememberCoroutineScope()
    LaunchedEffect(scroll, session.chat.id) {
        snapshotFlow { scroll.value to scroll.maxValue }.collect { (position, end) ->
            if (scroll.isScrollInProgress) follow = end - position < 24
            else if (follow && position < end && (session.chat.turns.isNotEmpty() || session.busy || session.error.isNotEmpty())) scroll.scrollTo(end)
        }
    }
    LaunchedEffect(session.started) {
        if (session.busy) { sources = false; focus.clearFocus(); follow = true; scroll.scrollTo(scroll.maxValue) }
    }
    LaunchedEffect(session.chat.id) { if (session.chat.turns.isEmpty()) scroll.scrollTo(0) }
    fun ask(question: String) { session.draft = question; session.send() }
    fun done() { session.proposalActive = false; feedback("已保存") }
    fun saveFact(fact: Proposal.Fact, source: String) {
        runCatching { session.personal.rememberFact(fact, source) }.onSuccess { undo ->
            if (source == "主动记住") session.draft = "" else session.proposalActive = false
            if (undo == null) feedback("已在记忆中") else {
                session.invalidateMemory()
                memorySaved("已记住 · ${fact.category}") {
                    runCatching(undo).onSuccess { session.invalidateMemory() }
                        .onFailure { feedback("未能撤销，请到我的记忆核对。") }
                }
            }
        }.onFailure { feedback("记忆未保存，请重试") }
    }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(settings,Modifier.weight(1f),contentPadding = PaddingValues(4.dp)) {
                Glyph(MealGlyph.Magic)
                Spacer(Modifier.width(6.dp))
                Text(session.options.service.model.ifBlank { "选择模型" },Modifier.weight(1f),maxLines = 1,overflow = TextOverflow.Ellipsis)
                Text(" ▾")
            }
            IconButton({ history = true },Modifier.semantics { contentDescription = "历史对话" }) { Glyph(MealGlyph.History,colors.secondary) }
            FilledTonalButton({ session.start() },contentPadding = PaddingValues(horizontal = 14.dp)) { ActionLabel(MealGlyph.Add,"新对话") }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (session.chat.turns.isEmpty() && session.photos.isNotEmpty() && !session.busy) {
                Surface(color = colors.primaryContainer,shape = RoundedCornerShape(22.dp),modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("已选 ${session.photos.size} / $MAX_PHOTOS 张照片",style = MaterialTheme.typography.titleLarge)
                        Text("侧面照能看清厚度，餐后照能扣掉剩菜。点缩略图查看或移除，发送后才交给模型。")
                    }
                }
            }
            if (session.chat.turns.isEmpty() && session.photos.isEmpty() && !session.busy) {
                Surface(color = colors.primaryContainer,shape = RoundedCornerShape(26.dp),modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.background(Brush.linearGradient(listOf(palette.assistantStart,palette.assistantEnd))).padding(20.dp),verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        val balance = day.target?.kcal?.minus(day.total.kcal)
                        Text(if (state.isToday) "今天想吃点什么？" else day.date.withWeekday(),style = MaterialTheme.typography.titleMedium)
                        Text(if (balance == null) "已记 ${day.meals.size} 餐" else "${if (balance.signum() < 0) "超出" else "还剩"} ${balance.abs().display(0)} kcal",style = MaterialTheme.typography.headlineLarge,fontWeight = FontWeight.Bold)
                        day.target?.let { t ->
                            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                t.quota.forEachIndexed { index,quota ->
                                    Column(Modifier.weight(1f)) {
                                        Text(NUTRIENT_LABELS[index],style = MaterialTheme.typography.labelMedium,color = colors.onSurfaceVariant)
                                        Text("${(quota-day.total.grams[index]).display()} g",style = MaterialTheme.typography.titleMedium,color = listOf(palette.carbsDeep,palette.proteinDeep,palette.fatDeep)[index])
                                    }
                                }
                            }
                        }
                    }
                }
                val configuration = androidx.compose.ui.platform.LocalConfiguration.current
                val compact = configuration.screenWidthDp < 330 * configuration.fontScale
                val actions = listOf(MealAction(MealGlyph.Camera,"拍照记录","拍照",camera),
                    MealAction(MealGlyph.Edit,"文字记录","文字",record),
                    MealAction(MealGlyph.Bowl,"下一餐吃啥","推荐") { ask("推荐下一餐，给出健康版和放纵版") },
                    MealAction(MealGlyph.Chart,"本周复盘","复盘") { ask("分析本周饮食与营养来源并复盘") })
                actions.chunked(2).forEach { pair -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { action -> Surface(onClick = action.run,shape = RoundedCornerShape(18.dp),modifier = Modifier.weight(1f)) {
                        Row(Modifier.padding(if (compact) 9.dp else 12.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            val (fill,ink) = when (action.symbol) {
                                MealGlyph.Camera -> palette.carbsLight to palette.carbsDeep
                                MealGlyph.Edit -> palette.assistantEnd to colors.secondary
                                MealGlyph.Bowl -> palette.fatLight to palette.fatDeep
                                else -> palette.proteinLight to palette.proteinDeep
                            }
                            Box(Modifier.size(36.dp).background(fill,RoundedCornerShape(13.dp)),contentAlignment = Alignment.Center) { Glyph(action.symbol,ink) }
                            Text(if (compact) action.short else action.label,style = MaterialTheme.typography.titleSmall,maxLines = 1,overflow = TextOverflow.Ellipsis)
                        }
                    } }
                } }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip({ memoryOpen = true }, { Text("我的记忆") })
                    listOf("组一餐" to "帮我组一餐：", "校准包装" to "校准包装，核对营养标签和净含量。", "整理饮食库" to "整理饮食库，检查同名、待核对包装、规格和常见搭配。").forEach { (label, prompt) ->
                        AssistChip({ session.draft = prompt }, { Text(label) }, enabled = session.draft.isBlank())
                    }
                }
                if (recent.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("最近对话",Modifier.weight(1f),style = MaterialTheme.typography.titleMedium)
                        TextButton({ history = true }) { Text("全部历史  ›") }
                    }
                    Surface(shape = MaterialTheme.shapes.large) {
                        Column {
                            recent.forEachIndexed { index,chat ->
                                if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp),color = colors.outlineVariant)
                                ConversationRow(chat,{ session.start(chat) })
                            }
                        }
                    }
                }
            }
            session.chat.turns.forEachIndexed { i, turn ->
                val latest = i == session.chat.turns.lastIndex && !turn.user && session.options.service.tools &&
                    (session.proposalActive || session.questions.isNotEmpty()) && session.replyDate == day.date
                if (turn.user) Surface(Modifier.align(Alignment.End).padding(start = 30.dp),color = colors.primaryContainer,
                    shape = RoundedCornerShape(21.dp,21.dp,7.dp,21.dp)) { SelectionContainer { Text(turn.text,Modifier.padding(horizontal = 16.dp,vertical = 12.dp)) } }
                else {
                    val lines = turn.text.lines()
                    val structured = latest && (session.candidate != null || session.questions.isNotEmpty() || session.labelDraft != null || session.metadata.isNotEmpty())
                    val candidates = if (latest && !structured) lines.mapNotNull { parseMeal(it.trim().removePrefix("- ")) }.take(3) else emptyList()
                    val paired = candidates.size == 2 && "健康版" in turn.text && "放纵版" in turn.text
                    val text = lines.filterNot { latest && (parseMeal(it.trim().removePrefix("- ")) != null || isProposalLine(it) || it.trim().startsWith("有氧 ") && CardioEntry.calculate(it.trim().removePrefix("有氧 ")) != null) || paired && it.trim('*',' ',':','：') in setOf("健康版","放纵版") }.joinToString("\n").trim()
                    if (text.isNotEmpty()) Surface(Modifier.padding(end = 12.dp),color = colors.surface,shape = RoundedCornerShape(7.dp,21.dp,21.dp,21.dp)) {
                        Column(Modifier.padding(horizontal = 16.dp,vertical = 12.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Glyph(MealGlyph.Magic,colors.primary)
                                Text("饮食助手",style = MaterialTheme.typography.labelLarge,color = colors.primary, modifier = Modifier.weight(1f))
                                TextButton({ clipboard.setText(androidx.compose.ui.text.AnnotatedString(turn.text)); feedback("已复制") }) { Text("复制") }
                            }
                            ConversationMarkdown(text)
                        }
                    }
                    if (latest && session.answerText.isNotEmpty()) TextButton({ session.reselect() }, enabled = !state.busy && session.canReselect) { Text("已选择：${session.answerText} · 重选") }
                    if (structured) {
                        if (session.metadata.isNotEmpty()) MetadataCard(session.metadata,model,state,feedback,memorySaved)
                        session.labelDraft?.let { LabelReview(it, model, state, ::done) }
                        if (session.questions.isNotEmpty()) QuestionCard(session, state, camera) { openAlbum() }
                        session.candidate?.let { CombinationCard(it, model, state, onLog) }
                    }
                    if (latest && !structured) {
                        if (candidates.isEmpty() && listOf("碳水", "蛋白", "脂肪", "千卡", "kcal", "估算").any { it in turn.text }) {
                            Text("这条回复没有记入日记", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            TextButton({
                                session.draft = "请把刚才这餐整理成可确认记入的预览，缺少的必要信息请先问我。"
                                session.send()
                            }, enabled = !session.busy && !state.busy) { Text("生成记餐预览") }
                        }
                        var index by remember(session.chat.id,i) { mutableIntStateOf(0) }
                        if (candidates.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            candidates.indices.forEach { choice ->
                                val label = if (paired) listOf("健康版","放纵版")[choice] else "方案 ${choice + 1}"
                                FilterChip(index == choice,{ index = choice },{ Text(label) })
                            }
                        }
                        candidates.getOrNull(index)?.let { food -> key(session.chat.id,i,food) { Candidate(food,session,state,onLog,onLibrary) } }
                        lines.mapNotNull { line -> line.trim().takeIf { it.startsWith("有氧 ") }?.let { CardioEntry.calculate(it.removePrefix("有氧 ")) } }.distinctBy { it.kind to it.kcal }.forEach { entry ->
                            var review by remember(session.chat.id,i,entry.kind,entry.kcal) { mutableStateOf(false) }
                            var saved by remember(session.chat.id,i,entry.kind,entry.kcal) { mutableStateOf(false) }
                            FilledTonalButton({ review = true },enabled = !saved) { Text(if (saved) "已记入 ${entry.kind}" else "核对 ${entry.kind} · +${entry.kcal} kcal") }
                            if (review) CardioSheet(day,{ old,next,finish -> model.commitDay(day.date,{ it.replaceCardio(old,next) }) { saved = true; finish() } },null,entry) { review = false }
                        }
                        ProposalCard(turn.text,model,state,::done) { saveFact(it, "助手确认") }
                    }
                }
            }
            if (!session.busy && session.stage.isNotBlank()) {
                TextButton({ sources = !sources }) { Text(session.stage + if (sources) " ▴" else " ▾") }
                if (sources) RequestTiming(session)
                if (sources) session.trace.forEach { tool -> Text("${tool.label} · ${if (tool.millis == 0L) "<1" else tool.millis} ms", style = MaterialTheme.typography.bodySmall) }
                if (sources && session.summary.isNotBlank()) Text(session.summary, style = MaterialTheme.typography.bodySmall)
                if (sources) session.used.forEach { ref ->
                    var open by remember(ref) { mutableStateOf(false) }
                    TextButton({ open = !open }) { Text(ref.label + if (open) " ▴" else " ▾") }
                    if (open) {
                        Text(ref.content,Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()),style = MaterialTheme.typography.bodySmall)
                        ref.date?.let { date -> TextButton({ model.openDate(date) }) { Text("查看 ${date.withWeekday()} 日记") } }
                        ref.path?.let { path -> TextButton({ model.openReference(path,ref.anchor,MainRoute.CHAT) }) { Text("查阅指南原文") } }
                    }
                }
            }
            if (session.busy) {
                var seconds by remember(session.started) { mutableLongStateOf(0L) }
                LaunchedEffect(session.started) {
                    while (session.busy) { seconds = (System.nanoTime() - session.started) / 100_000_000; kotlinx.coroutines.delay(200) }
                }
                Text(session.question,style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${session.stage} · ${seconds / 10}.${seconds % 10} 秒", Modifier.weight(1f), color = colors.primary)
                    TextButton({ session.stop() }) { Text("停止") }
                }
                LinearProgressIndicator(Modifier.fillMaxWidth())
                (session.candidate?.items ?: session.pendingRows).forEach { part -> Text("${part.name} · ${part.quantity.display()}${part.unit} · ${part.cpf!!.displaySlash()} g", style = MaterialTheme.typography.bodyMedium) }
                TextButton({ sources = !sources }) { Text(if (sources) "收起过程" else "查看过程") }
                if (sources) {
                    RequestTiming(session)
                    if (session.summary.isNotBlank()) Text(session.summary, style = MaterialTheme.typography.bodySmall)
                    session.trace.forEach { Text("${it.label} · ${if (it.millis == 0L) "<1" else it.millis} ms", style = MaterialTheme.typography.bodySmall) }
                    if (session.summary.isBlank() && session.trace.isEmpty()) Text("尚未收到公开摘要或工具结果", style = MaterialTheme.typography.bodySmall)
                }
                if (session.streamText.isNotBlank()) ConversationMarkdown(session.streamText.visibleReply())
                if (sources && session.canInterrupt) Text("插话将停止本次生成，带上补充重新请求，可能再次计费。", style = MaterialTheme.typography.bodySmall)
            } else if (session.streamText.isNotBlank()) {
                Text("未完成 · 仅供查看", style = MaterialTheme.typography.labelMedium)
                ConversationMarkdown(session.streamText.visibleReply())
            }
            if (session.error.isNotEmpty()) Surface(color = colors.errorContainer,shape = MaterialTheme.shapes.medium) { Text(session.error,Modifier.padding(14.dp),style = MaterialTheme.typography.bodyMedium) }
            if (session.retryable && session.draft.isNotBlank()) TextButton({ session.send() }, enabled = session.loading == 0) { Text("重新发送草稿") }
            Spacer(Modifier.height(4.dp))
        }
        if (!follow && scroll.canScrollForward && (session.busy || session.chat.turns.isNotEmpty())) TextButton({
            follow = true; scrollScope.launch { scroll.scrollTo(scroll.maxValue) }
        }, Modifier.align(Alignment.CenterHorizontally)) { Text("回到底部 ↓") }
        Surface(shape = RoundedCornerShape(26.dp),modifier = Modifier.padding(top = 8.dp,bottom = 12.dp),color = colors.surface,
            border = BorderStroke(if (composing) 1.5.dp else 1.dp,rim),shadowElevation = 2.dp) {
            Column(Modifier.padding(horizontal = 9.dp,vertical = 5.dp)) {
                if (session.loading > 0) LinearProgressIndicator()
                Photos(session.photos, session::removePhoto)
                if (session.refs.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    session.refs.forEach { ref -> InputChip(true,{ session.selectRefs(session.refs - ref) },{ Text("${ref.label.take(20)} ×") }) }
                }
                TextField(session.draft,{ if (it.endsWith("@") && it.length > session.draft.length) choose = true else session.draft = it },
                    placeholder = { Text(if (session.busy) "补充或纠正这次提问…" else if (session.photos.isEmpty()) "问问饮食，或用 @ 引用资料" else "补充份量或剩菜情况…") },
                    modifier = Modifier.fillMaxWidth().onFocusChanged { composing = it.isFocused }, maxLines = 4,
                    shape = MaterialTheme.shapes.large,
                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent,unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,disabledIndicatorColor = Color.Transparent,
                        focusedPlaceholderColor = colors.onSurfaceVariant,unfocusedPlaceholderColor = colors.onSurfaceVariant))
                CompositionLocalProvider(LocalContentColor provides colors.secondary) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                    IconButton(camera,enabled = session.canAddPhoto,modifier = Modifier.semantics { contentDescription = "拍照" }) { Glyph(MealGlyph.Camera) }
                    IconButton({ openAlbum() },enabled = session.canAddPhoto,
                        modifier = Modifier.semantics { contentDescription = "相册" }) { Glyph(MealGlyph.Image) }
                    IconButton({ filePicker.launch(arrayOf("text/*","application/markdown")) },modifier = Modifier.semantics { contentDescription = "文件" }) { Glyph(MealGlyph.File) }
                    IconButton({ choose = true },modifier = Modifier.semantics { contentDescription = "引用资料" }) { Glyph(MealGlyph.Link) }
                    var intensity by remember { mutableStateOf(false) }
                    Box {
                        IconButton({ intensity = true },Modifier.semantics { contentDescription = "本轮思考强度" }) { Glyph(MealGlyph.Scale) }
                        DropdownMenu(intensity, { intensity = false }) {
                            val available = remember(session.options.service) { ProbeHistory(context) }
                            effortOptions.keys.forEach { key ->
                                val service = session.options.service.copy(effort = key)
                                val enabled = key == "自动" || service.forTask("", session.photos.isNotEmpty(), available.read(service)).effort == key
                                DropdownMenuItem({ Text(if (enabled) key else "$key · 在设置中检测") }, {
                                    intensity = false
                                    if (enabled) session.effort = key else settings()
                                })
                            }
                        }
                    }
                    }
                    if (session.busy) FilledIconButton({ session.send() }, enabled = session.canInterrupt) { Icon(Icons.AutoMirrored.Filled.Send,"插话") }
                    else FilledIconButton({
                        val phrase = session.draft.trim()
                        val memory = Regex("^(?:请|帮我)?记住[，,：: ]*(.+)").matchEntire(phrase)?.groupValues?.last()
                        if (!session.awaitingAnswers && memory != null && session.photos.isEmpty() && memory.length <= 300) {
                            val category = when {
                                listOf("过敏","不吃","忌口","不耐受").any { it in memory } -> "忌口与限制"
                                listOf("点","早餐","午餐","晚餐","时间").any { it in memory } -> "作息习惯"
                                "目标" in memory -> "个人目标"
                                else -> "饮食喜好"
                            }
                            saveFact(Proposal.Fact(category, memory), "主动记住")
                        } else session.send()
                    },enabled = !state.busy && session.loading == 0 && session.questions.isEmpty() && (session.photos.isNotEmpty() || session.draft.isNotBlank()),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = colors.primary,contentColor = colors.onPrimary,
                            disabledContainerColor = colors.surfaceContainerHigh,disabledContentColor = colors.outline)) { Icon(Icons.AutoMirrored.Filled.Send,"发送") }
                }
                }
            }
        }
    }
    if (history) ChatHistory(session) { history = false }
    if (memoryOpen) MemoryDialog(model) { memoryOpen = false }
    if (choose) ReferenceChooser(model,state) { choose = false }
}


@Composable
private fun RequestTiming(session: AssistantSession) {
    fun millis(value: Long?) = value?.let { "%.1f 秒".format(java.util.Locale.ROOT, it / 1000.0) } ?: "—"
    session.characterSpeed?.let { Text("正文速度约 $it 字/秒", style = MaterialTheme.typography.bodySmall) }
    Text("服务响应 ${millis(session.responseMillis)} · 正文首字 ${millis(session.firstTextMillis)}",
        style = MaterialTheme.typography.bodySmall)
    Text("公开摘要 ${session.firstSummaryMillis?.let { millis(it) } ?: if (session.busy) "等待服务返回" else "服务未提供"} · ${session.requests} 次响应",
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ConversationMarkdown(text: String) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            blocks.forEach {
                MarkdownBlockView(it)
                if (it is MdBlock.Table && it.headers.size > 2) Text("左右滑动查看完整表格", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
