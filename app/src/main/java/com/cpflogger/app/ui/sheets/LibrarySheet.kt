@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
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
import androidx.compose.ui.unit.dp
import com.cpflogger.app.*
import com.cpflogger.app.domain.*
import androidx.compose.ui.semantics.*
import com.cpflogger.app.ui.components.*
import java.math.BigDecimal
import java.time.LocalTime
import java.util.UUID

@Composable
fun LibrarySheet(state: AppUiState, model: DayModel, focus: UUID?, read: () -> String, copy: (String) -> Unit,
                 dismiss: () -> Unit, insert: (Meal) -> Unit,
                 ai: ((LibraryItem) -> Unit)? = null, proposal: Parsed? = null) {
    val day = state.day ?: return
    var expanded by remember { mutableStateOf(focus) }
    var query by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(if (proposal != null) "更新" else "") }
    var draft by remember { mutableStateOf(proposal?.input().orEmpty()) }
    var count by remember { mutableStateOf("1") }
    var pending by remember { mutableStateOf<Meal?>(null) }
    var message by remember { mutableStateOf("") }
    val selected = state.library.find { it.id == expanded }
    val counts = remember(state.summaries) { state.summaries.flatMap { it.links }.groupingBy { it }.eachCount() }
    val refs = remember(state.summaries,selected) { state.summaries.filter { selected?.id in it.links }.sortedByDescending { it.date } }
    val total = counts[selected?.id] ?: 0
    fun serve(item: LibraryItem, portions: BigDecimal) {
        val meal = item.serve(nowTime(),day.factor,portions)
        if (state.isToday) insert(meal) else pending = meal
    }
    fun paste() {
        val clip = read()
        draft = if (isMealPrompt(clip,state.aiPrompt)) "" else mealInputText(clip)
    }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 18.dp).imePadding()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("我的饮食库",Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
                TextButton({ draft = ""; mode = "快速录入" }) { ActionLabel(MealGlyph.Add,"快速录入") }
            }
            if (state.library.size >= 5) OutlinedTextField(query,{ query = it },placeholder = { Text("搜索菜名或食材") },modifier = Modifier.fillMaxWidth(),singleLine = true)
            if (state.library.isEmpty()) Text("展开餐卡点 ☆ 收藏，或点快速录入添加整餐。",Modifier.padding(vertical = 20.dp))
            if (message.isNotEmpty()) Text(message,color = MaterialTheme.colorScheme.primary)
            val sorted = state.library.sortedWith(compareByDescending<LibraryItem> { it.id == focus }
                .thenByDescending { item -> state.summaries.lastOrNull { item.id in it.links }?.date }.thenByDescending { it.added })
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                items(sorted.filter { it.food.input().contains(query,true) },key = { it.id.toString() }) { item ->
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(14.dp),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f).clickable { expanded = if (expanded == item.id) null else item.id }) {
                                    Text(item.food.note.ifBlank { "未命名餐次" },style = MaterialTheme.typography.titleMedium)
                                    Text("${item.food.raw.kcal.display(0)} kcal · ${item.food.raw.displaySlash()} g",style = MaterialTheme.typography.bodyMedium)
                                }
                                val linked = counts[item.id] ?: 0
                                TextButton({ expanded = item.id; mode = "关联记录" },
                                    Modifier.semantics { contentDescription = "关联 $linked 次" },contentPadding = PaddingValues(8.dp)) {
                                    ActionLabel(MealGlyph.Link,linked.toString())
                                }
                                Surface(shape = RoundedCornerShape(14.dp),color = MaterialTheme.colorScheme.primaryContainer) {
                                    Box(Modifier.size(48.dp).combinedClickable(onClickLabel = "记一份",onLongClickLabel = "选择份量",
                                        onClick = { serve(item, BigDecimal.ONE) },onLongClick = { expanded = item.id; mode = "份量" }),contentAlignment = Alignment.Center) {
                                        Box(Modifier.semantics { contentDescription = "记一份" }) { Glyph(MealGlyph.Add) }
                                    }
                                }
                            }
                            if (expanded == item.id) {
                                if (item.food.extras.ingredients.isNotEmpty()) Text(item.food.extras.ingredients)
                                MacroAmounts(item.food.raw)
                                MealActions(buildList {
                                    if (ai != null) add(MealAction(MealGlyph.Magic,"AI 改餐","改餐") { ai(item) })
                                    else add(MealAction(MealGlyph.Magic,"改餐提示词","改餐") {
                                        copy("请根据接下来的要求增减食材，保留未改动部分。原餐 ${item.food.input()}\n" + state.aiPrompt)
                                        message = "已复制改餐提示词"
                                    })
                                    if (ai == null) add(MealAction(MealGlyph.Paste,"粘贴更新","更新") { paste(); mode = "更新" })
                                    add(MealAction(MealGlyph.Edit,"编辑") { draft = item.food.input(); mode = "编辑" })
                                    add(MealAction(MealGlyph.Copy,"复制") { copy(item.food.input()); message = "已复制本餐" })
                                    add(MealAction(MealGlyph.Delete,"删除") { mode = "删除" })
                                })
                            }
                        }
                    }
                }
            }
        }
    }
    pending?.let { meal -> MealClockTimePickerDialog(title = "补记 ${day.date}",initialTime = LocalTime.NOON,
        onDismiss = { pending = null },onConfirm = { insert(meal.copy(time = it)) }) }
    if (mode.isEmpty()) return
    val old = selected.takeUnless { mode == "快速录入" }
    var grams by remember(mode,old) { mutableStateOf(old?.food?.raw?.input()?.split('/').orEmpty()) }
    var name by remember(mode,old) { mutableStateOf(old?.food?.note.orEmpty()) }
    var extras by remember(mode,old) { mutableStateOf(old?.food?.extras?.toInputSegment().orEmpty()) }
    val parsed = if (mode == "编辑" && old != null) {
        if (grams.any { decimal(it) == null }) null else parseMeal(grams.joinToString("/") + " #$name | $extras")
    } else parseMeal(draft)
    val amount = decimal(count)?.takeIf { it.signum() > 0 && it <= 100.toBigDecimal() }
    fun save(asNew: Boolean) {
        val prior = if (asNew) null else old
        val next = if (mode == "删除") null else prior?.copy(food = parsed!!) ?: LibraryItem(food = parsed!!)
        model.changeLibrary(prior,next) {
            mode = ""; expanded = next?.id; message = if (next == null) "已解除关联，日记已保留" else "已保存"
        }
    }
    AlertDialog(onDismissRequest = { mode = "" },title = { Text(mode) },text = {
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (mode) {
                "份量" -> {
                    FlowRow { listOf("0.5","1","1.5","2").forEach { n -> TextButton({ count = n }) { Text("${n}份") } } }
                    OutlinedTextField(count,{ count = it },label = { Text("自定义份数") })
                }
                "关联记录" -> if (refs.isEmpty()) Text("还没有记录") else refs.forEach { ref ->
                    TextButton({ dismiss(); model.openDate(ref.date) }) { Text("${ref.date} · ${ref.links.count { it == old?.id }} 次") }
                }
                "删除" -> Text("从饮食库移除「${old?.food?.note}」？保留全部 $total 条用餐记录。")
                else -> {
                    if (mode == "编辑" && old != null) {
                        OutlinedTextField(name,{ name = it },label = { Text("菜名") },singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            grams.forEachIndexed { index, value ->
                                NumberField(value,{ next -> grams = grams.toMutableList().also { it[index] = next } },
                                    "${NUTRIENT_LABELS[index]} g",Modifier.weight(1f),error = decimal(value) == null)
                            }
                        }
                        OutlinedTextField(extras,{ extras = it },label = { Text("食材与评分") },maxLines = 4)
                    } else {
                        OutlinedTextField(draft,{ draft = it }, label = { Text("原始克数、菜名和营养") },maxLines = 6)
                        if (ai == null || old == null) TextButton({ paste() }) { ActionLabel(MealGlyph.Paste,"粘贴记录") }
                    }
                    if (parsed == null) Text(if (mode == "编辑") "请检查三项克数和营养评分" else "请粘贴完整记录，例如 60/30/10 #牛肉饭")
                    else if (old != null) {
                        Text("${old.food.note} → ${parsed.note}\n${old.food.raw.kcal.display(0)} → ${parsed.raw.kcal.display(0)} kcal\n${old.food.raw.displaySlash()} → ${parsed.raw.displaySlash()} g")
                        Text("同步修改 $total 条记录，涉及 ${refs.size} 天",color = MaterialTheme.colorScheme.tertiary)
                        TextButton({ save(true) },enabled = !state.busy) { Text("另存为新餐") }
                    } else Text("仅加入饮食库，暂不记入日记。")
                }
            }
        }
    },dismissButton = { TextButton({ mode = "" }) { Text("取消") } },confirmButton = {
        when (mode) {
            "关联记录" -> Unit
            "份量" -> Button({ serve(selected!!,amount!!) },enabled = amount != null) { Text("记入") }
            else -> Button({ save(false) },enabled = !state.busy && (mode == "删除" || parsed != null)) { Text(if (mode == "删除") "移除" else "确认保存") }
        }
    })
}
