@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.cpflogger.app.ai

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import com.cpflogger.app.ui.components.*
import androidx.compose.ui.draw.clip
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
import java.time.LocalTime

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
                Image(bitmap.asImageBitmap(),"餐食照片",Modifier.size(70.dp).clip(RoundedCornerShape(12.dp)).clickable { viewing = id },contentScale = ContentScale.Crop)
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
    var time by remember { mutableStateOf(editing?.time ?: session.mealTime ?: if (state.isToday) nowTime() else LocalTime.NOON) }
    val parsed = parseMeal(draft)
    val factor = editing?.factor ?: session.mealFactor ?: day.factor
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(22.dp),color = colors.surface,modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (edit) OutlinedTextField(draft,{ draft = it },label = { Text("原始估算") },maxLines = 7)
            parsed?.let { p ->
                val macros = p.raw.scale(factor)
                Text(p.note.ifBlank { "本餐估算" },style = MaterialTheme.typography.titleLarge)
                if (p.extras.ingredients.isNotBlank()) Text(p.extras.ingredients,style = MaterialTheme.typography.bodyMedium)
                val balance = day.target?.kcal?.minus(day.total.kcal)?.plus(editing?.adjusted?.kcal ?: java.math.BigDecimal.ZERO)?.minus(macros.kcal)
                val energy = if (factor.compareTo(java.math.BigDecimal.ONE) == 0) "${macros.kcal.display(0)} kcal" else "${p.raw.kcal.display(0)} × ${factor.display(2)} → ${macros.kcal.display(0)} kcal"
                Text(energy + (balance?.let { "  ·  ${if (it.signum() < 0) "超出" else "还剩"} ${it.abs().display(0)} kcal" } ?: ""),color = colors.primary)
                MacroAmounts(macros); EnergyStrip(macros)
                SourcePanel(p.extras.sources)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton({ clock = true }) { Text("$time ▾") }
                    TextButton({ edit = !edit }) { Text(if (edit) "完成" else "编辑") }
                    TextButton({ onLibrary(p,false) }) { Text("☆ 另存") }
                    if (session.menu != null) TextButton({ onLibrary(p,true) }) { Text("更新原餐") }
                }
                Button({
                    val meal = editing?.editContent(p) ?: p.toMeal(time,factor)
                    onLog(meal.copy(time = time,photos = (meal.photos + session.activePhotos).distinct()))
                },Modifier.fillMaxWidth(),enabled = !state.busy) {
                    Text(if (editing != null) "更新 ${editing.note} · ${editing.adjusted.kcal.display(0)} → ${macros.kcal.display(0)} kcal" else if (state.isToday) "记入今天" else "记入 ${day.date}")
                }
                if (editing != null) TextButton({
                    onLog(p.toMeal(time,session.mealFactor ?: day.factor).copy(photos = session.activePhotos))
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
    val focus = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    var history by remember { mutableStateOf(false) }
    var choose by remember { mutableStateOf(false) }
    var sources by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(MAX_PHOTOS)) { it.forEach { uri -> session.addPhoto(uri) } }
    val filePicker = rememberLauncherForActivityResult(OpenDocument()) { it?.let(session::file) }
    val scroll = rememberScrollState()
    val recent by produceState(emptyList<Chat>(),session.chat) { value = withContext(Dispatchers.IO) { session.personal.chats().take(3) } }
    LaunchedEffect(session.chat,session.busy,session.error) {
        if (session.busy) focus.clearFocus()
        if (session.chat.turns.isEmpty() && !session.busy && session.error.isEmpty()) scroll.scrollTo(0)
        else { delay(150); scroll.scrollTo(scroll.maxValue) }
    }
    fun ask(question: String) { session.draft = question; session.send() }
    fun done() { session.proposalActive = false; feedback("已保存") }
    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
            TextButton(settings,Modifier.weight(1f)) { Text("${session.options.service.model} ▾",maxLines = 1,overflow = TextOverflow.Ellipsis) }
            TextButton({ history = true }) { Text("历史对话") }
            TextButton({ session.start() }) { Text("＋ 新对话") }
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
                    Column(Modifier.padding(22.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val balance = day.target?.kcal?.minus(day.total.kcal)
                        Text(if (state.isToday) "今天想吃点什么？" else day.date.toString(),style = MaterialTheme.typography.titleMedium)
                        Text(if (balance == null) "已记 ${day.meals.size} 餐" else "${if (balance.signum() < 0) "超出" else "还剩"} ${balance.abs().display(0)} kcal",style = MaterialTheme.typography.headlineLarge,fontWeight = FontWeight.Bold)
                        day.target?.let { t ->
                            Text(t.quota.mapIndexed { i,q -> "${NUTRIENT_LABELS[i]} ${(q-day.total.grams[i]).display()}g" }.joinToString("   "),style = MaterialTheme.typography.bodyMedium)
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
                        Row(Modifier.padding(14.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Glyph(action.symbol,colors.primary)
                            Text(if (compact) action.short else action.label,style = MaterialTheme.typography.titleSmall)
                        }
                    } }
                } }
                if (recent.isNotEmpty()) Text("最近对话",style = MaterialTheme.typography.titleMedium)
                recent.forEach { chat -> TextButton({ session.start(chat) }) { Text(chat.title) } }
            }
            session.chat.turns.forEachIndexed { i, turn ->
                val latest = i == session.chat.turns.lastIndex && !turn.user && session.proposalActive && session.replyDate == day.date
                if (turn.user) Surface(Modifier.align(Alignment.End),color = colors.primaryContainer,shape = RoundedCornerShape(16.dp)) { Text(turn.text,Modifier.padding(14.dp)) }
                else {
                    val lines = turn.text.lines()
                    val candidates = if (latest) lines.mapNotNull { parseMeal(it.trim().removePrefix("- ")) }.take(3) else emptyList()
                    val paired = candidates.size == 2 && "健康版" in turn.text && "放纵版" in turn.text
                    val text = lines.filterNot { it.startsWith("```") || latest && (parseMeal(it.trim().removePrefix("- ")) != null || isProposalLine(it)) || paired && it.trim('*',' ',':','：') in setOf("健康版","放纵版") }.joinToString("\n").trim()
                    if (text.isNotEmpty()) RichMarkdownText(text)
                    if (latest) {
                        var index by remember(session.chat.id,i) { mutableIntStateOf(0) }
                        if (candidates.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            candidates.indices.forEach { choice ->
                                val label = if (paired) listOf("健康版","放纵版")[choice] else "方案 ${choice + 1}"
                                FilterChip(index == choice,{ index = choice },{ Text(label) })
                            }
                        }
                        candidates.getOrNull(index)?.let { food -> key(session.chat.id,i,food) { Candidate(food,session,state,onLog,onLibrary) } }
                        ProposalCard(turn.text,model,state,::done)
                    }
                }
            }
            if (session.used.isNotEmpty()) {
                TextButton({ sources = !sources }) { Text("已查阅 ${session.used.size} 份资料 ▾") }
                if (sources) session.used.forEach { ref ->
                    var open by remember(ref) { mutableStateOf(false) }
                    TextButton({ open = !open }) { Text(ref.label + if (open) " ▴" else " ▾") }
                    if (open) {
                        Text(ref.content,Modifier.heightIn(max = 180.dp).verticalScroll(rememberScrollState()),style = MaterialTheme.typography.bodySmall)
                        ref.date?.let { date -> TextButton({ model.openDate(date) }) { Text("查看 $date 日记") } }
                        ref.path?.let { path -> TextButton({ model.openReference(path,ref.anchor,MainRoute.CHAT) }) { Text("查阅指南原文") } }
                    }
                }
            }
            if (session.busy) {
                Text(session.draft.ifBlank { "正在分析照片…" },style = MaterialTheme.typography.bodyMedium)
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (session.error.isNotEmpty()) Text(session.error,color = colors.error)
            Spacer(Modifier.height(4.dp))
        }
        Surface(shape = RoundedCornerShape(24.dp),modifier = Modifier.padding(bottom = 12.dp),tonalElevation = 2.dp) {
            Column(Modifier.padding(horizontal = 12.dp,vertical = 6.dp)) {
                if (session.loading > 0) LinearProgressIndicator()
                Photos(session.photos) { if (!session.busy) { session.photos -= it; context.photoDraft(it).delete() } }
                if (session.refs.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    session.refs.forEach { ref -> InputChip(true,{ session.refs -= ref },{ Text("${ref.label} ×") }) }
                }
                TextField(session.draft,{ if (it.endsWith("@") && it.length > session.draft.length) choose = true else session.draft = it },
                    placeholder = { Text(if (session.photos.isEmpty()) "问问饮食，或用 @ 引用资料" else "补充份量或剩菜情况…") },
                    enabled = !session.busy,modifier = Modifier.fillMaxWidth(), maxLines = 4,
                    colors = TextFieldDefaults.colors(focusedIndicatorColor = colors.surfaceVariant,unfocusedIndicatorColor = colors.surfaceVariant))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(camera,enabled = session.canAddPhoto,modifier = Modifier.semantics { contentDescription = "拍照" }) { Glyph(MealGlyph.Camera) }
                    IconButton({ picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },enabled = session.canAddPhoto,
                        modifier = Modifier.semantics { contentDescription = "相册" }) { Glyph(MealGlyph.Image) }
                    TextButton({ choose = true },enabled = !session.busy,contentPadding = PaddingValues(2.dp)) { ActionLabel(MealGlyph.Link,"引用") }
                    Spacer(Modifier.weight(1f))
                    if (session.busy) TextButton({ session.job?.cancel() }) { Text("停止") }
                    else FilledIconButton({
                        val phrase = session.draft.trim()
                        val memory = Regex("^(?:请|帮我)?记住[，,：: ]*(.+)").matchEntire(phrase)?.groupValues?.last()
                        if (memory != null && session.photos.isEmpty() && memory.length <= 300) {
                            val category = when {
                                listOf("过敏","不吃","忌口","不耐受").any { it in memory } -> "忌口与限制"
                                listOf("点","早餐","午餐","晚餐","时间").any { it in memory } -> "作息习惯"
                                "目标" in memory -> "个人目标"
                                else -> "饮食喜好"
                            }
                            val f = session.personal
                            runCatching {
                                val prior = f.memory().getValue(category)
                                if (memory in prior) feedback("已在记忆中") else {
                                    f.remember(category,prior+memory)
                                    memorySaved("已记住 · $category") {
                                        runCatching { f.remember(category,f.memory().getValue(category)-memory) }
                                            .onFailure { session.error = "未能撤销，请在记忆管理中移除" }
                                    }
                                }
                                session.draft = ""
                            }.onFailure { session.error = "记忆未保存，请重试" }
                        } else session.send()
                    },enabled = session.loading == 0 && (session.photos.isNotEmpty() || session.draft.isNotBlank())) { Icon(Icons.AutoMirrored.Filled.Send,"发送") }
                }
            }
        }
    }
    if (history) ChatHistory(session) { history = false }
    if (choose) ReferenceChooser(model,state,{ filePicker.launch(arrayOf("text/*")) }) { choose = false }
}
