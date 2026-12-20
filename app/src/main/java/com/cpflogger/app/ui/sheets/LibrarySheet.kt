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
                 ai: ((LibraryItem) -> Unit)? = null, proposal: Parsed? = null, review: ((FoodProfile?) -> Unit)? = null) {
    val day = state.day ?: return
    var tab by remember { mutableIntStateOf(if (focus != null || proposal != null) 1 else 0) }
    val restored = remember(day.date) { model.basket(day.date) }
    var composing by remember(day.date) { mutableStateOf(restored.isNotEmpty() && focus == null && proposal == null) }
    var basket by remember(day.date) { mutableStateOf(restored) }
    var manual by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }
    SideEffect { if (composing) model.rememberBasket(day.date, basket) }
    var editingParts by remember { mutableStateOf(false) }
    var template by remember { mutableStateOf<LibraryItem?>(null) }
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
        val time = nowTime()
        val meal = item.serve(time,day.factor,portions).copy(actualDate = day.date.actualDay(time,state.preferences.dayBoundary).takeUnless { it == day.date })
        if (composing) { basket += meal.items; return }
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
                if (review != null && !composing) IconButton({ review(null) }, Modifier.semantics { contentDescription = "整理饮食库" }) {
                    Glyph(MealGlyph.Magic, MaterialTheme.colorScheme.tertiary)
                }
                if (tab != 2) TextButton({
                    if (composing) { basket = emptyList(); model.rememberBasket(day.date, emptyList()) }
                    else basket = model.basket(day.date)
                    composing = !composing
                }) { ActionLabel(MealGlyph.Bowl, if (composing) "清空" else "组餐") }
                TextButton({ draft = ""; mode = if (tab == 1) "快速录入" else "新档案" }) { ActionLabel(MealGlyph.Add,"录入") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("常吃食物", "我的整餐", "补剂").forEachIndexed { index, text ->
                    FilterChip(tab == index, { tab = index; query = ""; mode = "" }, label = { Text(text) }, enabled = !composing || index != 2)
                }
            }
            if (state.library.size + state.foods.size >= 5) OutlinedTextField(query,{ query = it },placeholder = { Text("搜索名称、别名或食材") },modifier = Modifier.fillMaxWidth(),singleLine = true)
            if (composing) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton({ manual = true }) { ActionLabel(MealGlyph.Edit, "手填") }
                    FilledTonalButton({ if (basket.isEmpty()) manual = true else editingParts = true }, Modifier.weight(1f)) {
                        Text(if (basket.isEmpty()) "添加第一项" else "查看 ${basket.size} 项 · ${basket.totalCpf().kcal.display(0)} kcal")
                    }
                }
            }
            if (tab != 1) {
                ProfileList(state, model, tab == 2, query, mode == "新档案", { mode = "" }, dismiss, review) { item ->
                    if (composing) basket += item else {
                        basket = listOf(item)
                        editingParts = true
                    }
                }
                return@Column
            }
            if (state.library.isEmpty()) Text("展开餐卡点 ☆ 收藏，或点录入添加整餐。",Modifier.padding(vertical = 20.dp))
            if (message.isNotEmpty()) Text(message,color = MaterialTheme.colorScheme.primary)
            val sorted = state.library.sortedWith(compareByDescending<LibraryItem> { it.id == focus }
                .thenByDescending { item -> state.summaries.lastOrNull { item.id in it.links }?.date }.thenByDescending { it.added })
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                items(sorted.filter { it.food.input().contains(query,true) || it.aliases.any { name -> name.contains(query, true) } },key = { it.id.toString() }) { item ->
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
                                    add(MealAction(MealGlyph.Edit,"编辑") { template = item; editingParts = true })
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
    if (manual) {
        val food = parseMeal(manualText)
        AlertDialog(onDismissRequest = { manual = false }, title = { Text("本餐食物") }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EntryField(manualText, "例如 8/12/2 #手撕素肉") { manualText = it }
                Text(food?.let { "${it.raw.kcal.display(0)} kcal · 仅加入这次组餐" } ?: "填碳水、蛋白质、脂肪克数和名称", style = MaterialTheme.typography.bodySmall)
            }
        }, confirmButton = { Button({
            basket += FoodItem.single(requireNotNull(food)); manualText = ""; manual = false
        }, enabled = food != null) { Text("加入") } }, dismissButton = { TextButton({ manual = false }) { Text("返回") } })
    }
    if (editingParts) {
        val oldTemplate = template
        val parts = oldTemplate?.items ?: basket
        val initial = remember(parts) { Meal(parts.totalCpf(), oldTemplate?.food?.note ?: parts.joinToString(" + ") { it.name }, nowTime(), day.factor, items = parts).composed(parts) }
        CompositionDialog(initial, state, oldTemplate != null, { editingParts = false; template = null }, onPartsChanged = { parts ->
            if (composing && oldTemplate == null) basket = parts
        }) { result ->
            if (oldTemplate == null) {
                if (composing) model.rememberBasket(day.date, result.items)
                insert(result)
            } else model.changeLibrary(oldTemplate, oldTemplate.copy(food = result.content(), items = result.items)) {
                editingParts = false; template = null; message = "已更新模板，过去的餐次保持原样"
            }
        }
    }
    pending?.let { meal -> MealClockTimePickerDialog(title = "补记 ${day.date.withWeekday()}",initialTime = LocalTime.NOON,
        onDismiss = { pending = null },onConfirm = { time -> insert(meal.copy(time = time, slot = MealSlot.suggest(time),
            actualDate = day.date.actualDay(time, state.preferences.dayBoundary).takeUnless { it == day.date })) }) }
    if (mode.isEmpty() || mode == "新档案") return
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
        val next = if (mode == "删除") null else prior?.replace(parsed!!) ?: LibraryItem(food = parsed!!)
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
                    TextButton({ dismiss(); model.openDate(ref.date) }) { Text("${ref.date.withWeekday()} · ${ref.links.count { it == old?.id }} 次") }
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
                        Text("仅更新模板，已记的 $total 餐保持原样",color = MaterialTheme.colorScheme.tertiary)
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
