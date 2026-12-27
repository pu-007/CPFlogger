@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
package com.cpflogger.app.ai

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.cpflogger.app.*
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.sheets.EntryField
import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.io.ByteArrayOutputStream

private fun testPhoto(code: String): ByteArray {
    val bitmap = Bitmap.createBitmap(512,384,Bitmap.Config.ARGB_8888)
    try {
        val canvas = Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 144f
            textAlign = Paint.Align.CENTER
            isFakeBoldText = true
        }
        canvas.drawText(code,256f,244f,ink)
        return ByteArrayOutputStream().also { check(bitmap.compress(Bitmap.CompressFormat.JPEG,82,it)) }.toByteArray()
    } finally { bitmap.recycle() }
}

@Composable
private fun Toggle(title: String,value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
        Text(title,Modifier.weight(1f)); Switch(value,onChange)
    }
}
@Composable
private fun Choices(items: List<String>, current: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        items.forEach { item -> FilterChip(current == item,{ onSelect(item) }, { Text(item) }) }
    }
}
@Composable
fun AiSettings(model: DayModel, firstRun: Boolean = false, dismiss: () -> Unit) {
    val session = model.assistant
    val context = LocalContext.current
    var opts by remember { mutableStateOf(if (firstRun) session.options.copy(enabled = true) else session.options) }
    var service by remember { mutableStateOf(opts.service) }
    var others by remember { mutableStateOf(opts.others) }
    var result by remember(service) { mutableStateOf("") }
    var available by remember { mutableStateOf(listOf<String>()) }
    var advanced by remember { mutableStateOf(false) }
    var choosingModel by remember { mutableStateOf(false) }
    var memory by remember { mutableStateOf(false) }
    var clean by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(waiting) {
        if (waiting) {
            val start = System.nanoTime()
            while (waiting) {
                elapsed = (System.nanoTime() - start) / 1_000_000_000
                kotlinx.coroutines.delay(200)
            }
        }
    }
    val diagnostics = remember { ProbeHistory(context) }
    var probes by remember(service) { mutableStateOf(diagnostics.read(service)) }
    var expanded by remember(service) { mutableStateOf(false) }
    var generation by remember { mutableIntStateOf(0) }
    var confirmTest by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(service, opts.enabled) { generation++; running?.cancel(); waiting = false; result = "" }
    val scope = rememberCoroutineScope()
    val valid = service.validEndpoint() && service.model.isNotBlank()
    fun test(kind: String) {
        elapsed = 0; waiting = true; result = "连接中…"
        val snapshot = service
        val current = generation
        running = scope.launch {
            val outcome = try {
                if (kind == "列表") {
                    val names = withContext(Dispatchers.IO) { ModelClient(snapshot).models() }
                    if (current == generation && snapshot == service) available = names
                    "找到 ${names.size} 个模型"
                } else {
                    val checks = when (kind) {
                        "连接与图片" -> listOf("文字", "图片")
                        "完整" -> listOf("文字", "流式", "图片", "工具", "强度", "插话").filter { it != "工具" || snapshot.tools }
                        else -> listOf(kind)
                    }
                    for (check in checks) {
                        if (current != generation || service != snapshot) return@launch
                        result = "正在检测 · $check"
                        val report = withContext(Dispatchers.IO) { snapshot.probe(check, ::testPhoto) }
                        if (current != generation || service != snapshot) return@launch
                        probes = probes.updated(report)
                        diagnostics.save(snapshot, probes)
                    }
                    expanded = kind == "完整"
                    if (expanded) "检测结束" else probes.last().result
                }
            } catch (failure: CancellationException) { throw failure }
            catch (failure: Exception) { failure.requestHint(kind == "图片") }
            if (snapshot == service && generation == current) { result = outcome; waiting = false }
        }
    }
    if (confirmTest) AlertDialog(onDismissRequest = { confirmTest = false }, title = { Text("完整检测模型？") }, text = {
        Text("会分次发送合成文字和随机数字图片，测试流式、强度、停止后重新请求和已开启的工具。不会读取日记，服务可能计费。")
    }, confirmButton = { TextButton({ confirmTest = false; test("完整") }) { Text("开始检测") } },
        dismissButton = { TextButton({ confirmTest = false }) { Text("取消") } })
    ModalBottomSheet(onDismissRequest = dismiss,sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).imePadding()) {
            Text(if (firstRun) "连接 AI 助手" else "AI 与启动方式",style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!firstRun) Toggle("启用 AI 助手",opts.enabled) { opts = opts.copy(enabled = it) }
                if (opts.enabled) {
                    Text("使用自己的 OpenAI 兼容服务。发送的内容由所选服务处理，可能产生费用。密钥仅保存在本机。",style = MaterialTheme.typography.bodySmall)
                    if (!firstRun) FlowRow {
                        others.forEach { other -> TextButton({ others = (others - other) + listOf(service).filter { it.model.isNotBlank() }; service = other; available = emptyList() }) { Text("切换到 ${other.model}") } }
                        TextButton({ if (valid) others = (others + service).distinct(); service = Service(); available = emptyList() }) { Text("＋ 新配置") }
                        TextButton({ service = others.firstOrNull() ?: Service(); others = others.drop(1); available = emptyList() }) { Text("移除当前配置") }
                    }
                    OutlinedTextField(service.base,{ service = service.copy(base = it.trim(),token = ""); available = emptyList() },label = { Text("API 地址（含 /v1）") },singleLine = true,modifier = Modifier.fillMaxWidth(),isError = !service.validEndpoint())
                    OutlinedTextField(service.token,{ diagnostics.clear(service); service = service.copy(token = it.trim()); available = emptyList() },label = { Text("API Key") },visualTransformation = PasswordVisualTransformation(),singleLine = true,modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(service.model,{ service = service.copy(model = it.trim()) },label = { Text("模型") },
                        placeholder = { Text("输入模型名称") },singleLine = true,modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { TextButton({ choosingModel = true }) { Text("选择") } })
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(if (available.isEmpty()) "可手填，也可从服务获取列表" else "已获取 ${available.size} 个模型",
                            Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        TextButton({ choosingModel = true; test("列表") }, enabled = !waiting && service.validEndpoint()) { Text("刷新列表") }
                    }
                    val timing = probes.lastOrNull { it.label == "文字" } ?: probes.lastOrNull { it.label == "流式" }
                    val picture = probes.lastOrNull { it.label == "图片" }
                    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("连接与图片", style = MaterialTheme.typography.titleMedium)
                            if (probes.isEmpty() && !waiting) Text("尚未检测", style = MaterialTheme.typography.bodySmall)
                            if (waiting) { LinearProgressIndicator(Modifier.fillMaxWidth()); Text("$result · ${elapsed} 秒", style = MaterialTheme.typography.bodySmall) }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("正文首字", style = MaterialTheme.typography.labelMedium)
                                    Text(timing?.firstMillis?.let { "%.1f 秒".format(java.util.Locale.ROOT, it / 1000.0) } ?: "—", style = MaterialTheme.typography.titleLarge)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text("生成速度", style = MaterialTheme.typography.labelMedium)
                                    Text(timing?.speed?.let { "约 $it token/秒" } ?: timing?.characterSpeed?.let { "约 $it 字/秒" } ?: "未取得增量", style = MaterialTheme.typography.titleLarge)
                                }
                            }
                            if (timing != null) Text("文字 · ${timing.result}", style = MaterialTheme.typography.bodySmall)
                            Text(if (picture?.result?.startsWith("图片识别成功") == true) "图片识别通过" else "图片 · ${picture?.result ?: "未测"}", style = MaterialTheme.typography.bodySmall)
                            Button({
                                if (waiting) {
                                    generation++; running?.cancel(); waiting = false
                                    result = "检测已停止，已完成的结果保留"
                                } else test("连接与图片")
                            }, enabled = waiting || valid, modifier = Modifier.fillMaxWidth()) {
                                Text(if (waiting) "停止检测" else if (probes.isEmpty()) "检测连接与图片" else "重新检测")
                            }
                            Text("只发送合成文字和数字图片，服务可能计费。", style = MaterialTheme.typography.bodySmall)
                            TextButton({ expanded = !expanded }) { Text(if (expanded) "收起详情" else "查看详情") }
                            if (expanded) {
                                Text("首字只统计正文；没有 token 用量时显示实际字速。服务整段返回时无法测量生成速度。", style = MaterialTheme.typography.bodySmall)
                                probes.forEach { check ->
                                    Text("${check.label} · ${check.protocol} · ${check.result} · ${check.total} ms", style = MaterialTheme.typography.bodySmall)
                                }
                                timing?.let { Text("响应头 ${it.response?.let { ms -> "$ms ms" } ?: "—"} · ${it.at}", style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                    TextButton({ advanced = !advanced }) { Text(if (advanced) "收起高级设置" else "高级设置") }
                    if (advanced) {
                        OutlinedTextField(service.vision,{ service = service.copy(vision = it.trim()) },
                            label = { Text("独立图片模型 · 留空跟随主模型") },singleLine = true,modifier = Modifier.fillMaxWidth())
                        Text("接口 · 自动优先 Responses")
                        com.cpflogger.app.ui.sheets.Options(protocolOptions, service.protocol, { it }) { service = service.copy(protocol = it) }
                        Toggle("流式显示", service.stream) { service = service.copy(stream = it) }
                        Toggle("允许模型调用查询工具",service.tools) { service = service.copy(tools = it) }
                        Text("思考强度 · 检测确认后生效")
                        com.cpflogger.app.ui.sheets.Options(effortOptions.keys.toList(), service.effort, { it }) { service = service.copy(effort = it) }
                        if (service.effort != "自动" && probes.none { it.label == "强度" && it.confirmed == effortOptions[service.effort] }) {
                            TextButton({ test("强度") }, enabled = valid && !waiting) { Text("检测${service.effort}") }
                        }
                        FlowRow {
                            TextButton({ test("文字") }, enabled = valid && !waiting) { Text("只测文字") }
                            TextButton({ test("图片") }, enabled = valid && !waiting) { Text("只测图片") }
                            TextButton({ test("工具") }, enabled = valid && !waiting && service.tools) { Text("测工具") }
                            TextButton({ confirmTest = true }, enabled = valid && !waiting) { Text("完整检测") }
                        }
                    }
                }
                if (!firstRun && opts.enabled) {
                    Text("启动页面",style = MaterialTheme.typography.titleMedium)
                    Choices(listOf("日记","AI 助手","上次页面"),opts.start) { opts = opts.copy(start = it) }
                    Text("允许提供哪些资料",style = MaterialTheme.typography.titleMedium)
                    Choices(listOf("仅手动引用","按需读取","扩展分析"),opts.access) { opts = opts.copy(access = it) }
                    Text("按需可查所选日及此前 30 天、记忆和饮食库。扩展分析可查更早的日记。自由笔记需手动引用。",style = MaterialTheme.typography.bodySmall)
                    Toggle("分析近 7、30、90 天饮食习惯",opts.patterns) { opts = opts.copy(patterns = it) }
                    OutlinedTextField(opts.instruction,{ opts = opts.copy(instruction = it) },label = { Text("自定义助手提示词") },modifier = Modifier.fillMaxWidth())
                    Text("参考资料上限 · ${opts.limit} 字")
                    Slider(opts.limit.toFloat(),{ opts = opts.copy(limit = it.toInt()) },valueRange = 2000f..32000f,steps = 14)
                }
                if (!firstRun && (opts.enabled || session.options.service.model.isNotBlank())) {
                    TextButton({ memory = true }) { Text("管理 AI 记忆与习惯 ›") }
                    val cameraPrefs = remember { context.getSharedPreferences("camera", android.content.Context.MODE_PRIVATE) }
                    var systemCamera by remember { mutableStateOf(cameraPrefs.getBoolean("system", false)) }
                    var originalPhoto by remember { mutableStateOf(cameraPrefs.getBoolean("gallery", true)) }
                    Text("拍照方式", style = MaterialTheme.typography.titleMedium)
                    Choices(listOf("连拍", "系统相机"), if (systemCamera) "系统相机" else "连拍") {
                        systemCamera = it == "系统相机"; cameraPrefs.edit().putBoolean("system", systemCamera).apply()
                    }
                    Toggle("原图存相册", originalPhoto) {
                        originalPhoto = it; cameraPrefs.edit().putBoolean("gallery", it).apply()
                    }
                    Toggle("保存压缩餐照",opts.photos) { opts = opts.copy(photos = it) }
                    Toggle("备份包含餐照",opts.backupPhotos) { opts = opts.copy(backupPhotos = it) }
                    Toggle("备份包含对话",opts.backupChats) { opts = opts.copy(backupChats = it) }
                    TextButton({ clean = true }) { Text("清理本机餐照") }
                }
            }
            if (result.isNotBlank() && !waiting && probes.none { it.result == result } && result != "检测结束") Text(result,style = MaterialTheme.typography.bodySmall)
            Button({
                runCatching { session.save(opts.copy(service = service,others = others.distinct() - service)) }
                    .onSuccess { dismiss() }.onFailure { result = "无法加密保存，请重试" }
            },Modifier.fillMaxWidth(),enabled = !waiting && (!opts.enabled || valid)) { Text(if (firstRun) "开启并进入日记" else "保存设置") }
            if (firstRun) TextButton(dismiss,Modifier.fillMaxWidth()) { Text("返回选择模式") }
        }
    }
    if (choosingModel) ModelPicker(available, service.model, waiting,
        refresh = { if (!waiting && service.validEndpoint()) test("列表") },
        select = { service = service.copy(model = it); choosingModel = false },
        dismiss = { choosingModel = false })
    if (clean) AlertDialog(onDismissRequest = { clean = false },title = { Text("清理全部餐照？") },text = { Text("保留文字记录和营养数据。已导出的照片仍保留在备份中。") },
        confirmButton = { Button({
            clean = false
            scope.launch {
                session.start()
                result = runCatching { withContext(Dispatchers.IO) {
                    model.journal.clearPhotos()
                    File(context.cacheDir,"meal-drafts").deleteRecursively()
                    File(context.cacheDir,"camera").deleteRecursively()
                }; model.refreshAll(); "已清理餐照" }.getOrDefault("清理未完成，请重试")
            }
        }) { Text("清理") } })
    if (memory) MemoryDialog(model, onLearningChange = { opts = opts.copy(patterns = it) }) { memory = false }
}

@Composable
private fun ModelPicker(models: List<String>, selected: String, waiting: Boolean,
                        refresh: () -> Unit, select: (String) -> Unit, dismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val matches = remember(models, query) { models.filter { it.contains(query.trim(), ignoreCase = true) } }
    AlertDialog(onDismissRequest = dismiss, title = { Text("选择模型") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(query, { query = it }, label = { Text("搜索或输入模型") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
            androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 300.dp)) {
                items(matches.size, key = { matches[it] }) { index ->
                    val name = matches[index]
                    TextButton({ select(name) }, modifier = Modifier.fillMaxWidth()) {
                        Text((if (name == selected) "✓ " else "") + name, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (matches.isEmpty()) Text(if (models.isEmpty()) "可刷新列表，也可直接输入名称。" else "没有匹配的模型，可使用输入的名称。")
            if (query.isNotBlank() && query.trim() !in models) TextButton({ select(query.trim()) }) { Text("使用「${query.trim()}」") }
        }
    }, confirmButton = { TextButton(refresh, enabled = !waiting) { Text("刷新列表") } },
        dismissButton = { TextButton(dismiss) { Text("关闭") } })
}

internal fun AiOptions.memoryScope() = if (!enabled || access == "仅手动引用") "仅在本机管理，不自动发送" else "$access · 提问时可自动发送给助手"

@Composable
internal fun MemoryDialog(model: DayModel, onLearningChange: (Boolean) -> Unit = {}, close: () -> Unit) {
    val session = model.assistant
    val files = session.personal
    var current by remember { mutableStateOf("饮食喜好") }
    val state by model.state.collectAsState()
    var entries by remember(current) { mutableStateOf(if (current in memoryCategories) files.entries(current) else emptyList()) }
    var editing by remember(current) { mutableStateOf<MemoryEntry?>(null) }
    var undo by remember(current) { mutableStateOf<List<MemoryEntry>?>(null) }
    var message by remember(current) { mutableStateOf("") }
    fun update(next: List<String>) {
        runCatching {
            val saved = files.remember(current, next, expected = entries)
            undo = entries
            entries = saved
            editing = null; message = "已更新"
            session.invalidateMemory()
        }.onFailure { message = "未能保存，请检查内容并重试" }
    }
    var input by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("30") }
    var temporary by remember { mutableStateOf(files.temporary()) }
    var reminders by remember { mutableStateOf(runCatching { files.labelReminders() }.getOrNull()) }
    var defaults by remember { mutableStateOf(runCatching { files.defaultPacks() }.getOrNull()) }
    var ignored by remember { mutableStateOf(files.ignored()) }
    var duration by remember { mutableStateOf("今天") }
    val learning = session.options.patterns
    val pattern by produceState("",days,learning,ignored,current,state.today) {
        value = if (learning && current == "规律") withContext(Dispatchers.IO) { model.journal.patterns(state.today,days.toInt(),learning) } else ""
    }
    val routines by produceState(emptyList<RoutineMeal>(),current,learning,ignored,state.library,state.summaries) {
        value = if (learning && current == "常吃搭配") withContext(Dispatchers.IO) {
            model.journal.habitDays(state.today, 30, true).routineMeals(state.library)
        } else emptyList()
    }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.88f).padding(horizontal = 18.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("我的记忆", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                TextButton(close) { Text("完成") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (memoryCategories.keys.toList() + listOf("临时状态", "规律", "常吃搭配", "商品规格", "包装提醒")).forEach { category ->
                    FilterChip(category == current, { current = category; input = "" }, { Text(category) })
                }
            }
            val contentScroll = key(current) { rememberScrollState() }
            Column(Modifier.weight(1f).verticalScroll(contentScroll).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (!session.options.enabled || session.options.access == "仅手动引用") "仅在本机管理，不自动发送给模型。" else "按授权用于饮食助手。明确的忌口优先于推断。", style = MaterialTheme.typography.bodySmall)
            if (current == "包装提醒") {
                if (reminders == null) Text("无法读取包装提醒，已保留原件。")
                else if (reminders.orEmpty().isEmpty()) Text("还没有暂停提醒的食物。")
                reminders.orEmpty().forEach { (id, choice) ->
                    val food = model.state.value.foods.find { it.id == id }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${food?.packTitle() ?: "已移除的食物"} · $choice", Modifier.weight(1f))
                        TextButton({
                            runCatching { files.setLabelReminder(id, null); files.labelReminders() }
                                .onSuccess { reminders = it; message = "" }
                                .onFailure { message = "未能恢复提醒，请重试" }
                        }) { Text("恢复") }
                    }
                }
                if (message.isNotBlank()) Text(message)
            } else if (current == "商品规格") {
                if (defaults == null) Text("无法读取默认规格，已保留原件。")
                if (state.foods.isEmpty()) Text("在饮食库录入后，这里会显示已保存的规格。")
                state.foods.forEach { food ->
                    val base = food.current.base
                    Text(food.packTitle(), style = MaterialTheme.typography.titleMedium)
                    Text("饮食库 · ${base.evidence.label} · 每 ${base.amount.display()}${base.unit}", style = MaterialTheme.typography.bodySmall)
                    if (defaults != null && !food.supplement && food.packaging == Packaging.PACKED) {
                        val chosen = FoodRef(food.id, food.current.id) in defaults.orEmpty()
                        TextButton({
                            runCatching { files.choosePack(food, state.foods, !chosen); files.defaultPacks() }.onSuccess {
                                defaults = it; session.invalidateMemory(); message = ""
                            }.onFailure { message = "未能更新默认规格，请重试" }
                        }) { Text(if (chosen) "已设为默认规格 · 取消" else "设为同名食物的默认规格") }
                    }
                    HorizontalDivider()
                }
                if (message.isNotBlank()) Text(message)
            } else if (current == "常吃搭配") {
                if (routines.isEmpty() && state.library.isEmpty()) Text("还没有整餐模板。可在餐卡点 ☆ 收藏。")
                routines.take(5).forEach { routine -> key(routine.meal.id) {
                    val meal = routine.meal
                    var alias by remember { mutableStateOf("") }
                    Text("近 30 天出现 ${routine.days} 天 · 最近 ${routine.latest.withWeekday()}", style = MaterialTheme.typography.bodySmall)
                    Text(meal.items.joinToString("、") { "${it.name} ${it.quantity.display()}${it.unit}" })
                    EntryField(alias, "给这份搭配起个别名，如老样子") { alias = it.take(40) }
                    Button({ model.changeLibrary(null, LibraryItem(food = meal.content(), items = meal.items, aliases = setOf(alias.trim()))) }, enabled = !state.busy && alias.isNotBlank()) { Text("收藏为整餐") }
                } }
                state.library.forEach { template -> key(template) {
                    var aliases by remember { mutableStateOf(template.aliases.joinToString("、")) }
                    Text(template.food.note.ifBlank { "未命名整餐" }, style = MaterialTheme.typography.titleMedium)
                    EntryField(aliases, "整餐别名 · 顿号分隔") { aliases = it.take(150) }
                    val next = aliases.split('、', '，', ',').map(String::trim).filter(String::isNotBlank).toSet()
                    if (next != template.aliases) TextButton({ model.changeLibrary(template, template.copy(aliases = next)) }, enabled = !state.busy) { Text("保存别名") }
                } }
            } else if (current == "临时状态") {
                temporary.forEach { (entry, expiry) -> Row(verticalAlignment = Alignment.CenterVertically) {
                    val local = expiry.atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
                    Text("$entry\n至 ${local.toLocalDate()} ${local.toLocalTime().withNano(0)}", Modifier.weight(1f))
                    TextButton({ files.setTemporary(entry, null); temporary = files.temporary(); session.invalidateMemory() }) { Text("移除") }
                } }
                OutlinedTextField(input, { input = it.take(300) }, label = { Text("例如：出差，晚餐在外面吃") })
                Choices(listOf("今天", "3 天", "7 天"), duration) { duration = it }
                TextButton({
                    val until = LocalDate.now().plusDays(when (duration) { "今天" -> 1L; "3 天" -> 3L; else -> 7L }).atStartOfDay(java.time.ZoneId.systemDefault())
                    files.setTemporary(input, until.toInstant()); temporary = files.temporary(); input = ""; session.invalidateMemory()
                }, enabled = input.isNotBlank()) { Text("临时记住") }
            } else if (current == "规律") {
                Toggle("根据日记学习", learning) { session.save(session.options.copy(patterns = it)); onLearningChange(it) }
                if (learning) {
                    Choices(listOf("7","30","90"),days) { days = it }
                    Text(pattern)
                    OutlinedTextField(input, { input = it.take(80) }, label = { Text("忽略餐名、食物或时段") }, singleLine = true)
                    TextButton({ files.ignore(input.trim(), true); ignored = files.ignored(); session.invalidateMemory(); input = "" }, enabled = input.isNotBlank()) { Text("不再推断") }
                    ignored.forEach { name -> TextButton({ files.ignore(name, false); ignored = files.ignored(); session.invalidateMemory() }) { Text("恢复 · $name") } }
                }
            } else {
                fun date(value: java.time.Instant?) = value?.atZone(java.time.ZoneId.systemDefault())?.toLocalDate()?.withWeekday() ?: "—"
                entries.forEach { entry ->
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(entry.text, style = MaterialTheme.typography.titleMedium)
                            Text("${entry.source} · 更新 ${date(entry.updated)}\n最近使用 ${date(entry.lastUsed)}\n${session.options.memoryScope()}", style = MaterialTheme.typography.bodySmall)
                            Row {
                                TextButton({ editing = entry; input = entry.text }) { Text("纠正") }
                                TextButton({ update((entries - entry).map { it.text }); input = "" }) { Text("遗忘") }
                            }
                        }
                    }
                }
                EntryField(input, if (editing == null) "新增$current" else "纠正这条记忆") { input = it.take(300) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button({ update(entries.filterNot { it == editing }.map { it.text } + input.trim()); input = "" }, enabled = input.isNotBlank()) { Text(if (editing == null) "记住" else "保存纠正") }
                    if (editing != null) TextButton({ editing = null; input = "" }) { Text("取消") }
                    undo?.let { previous -> TextButton({
                        runCatching { files.restore(current, entries, previous) }.onSuccess {
                            entries = previous; undo = null; message = "已撤销"; session.invalidateMemory()
                        }.onFailure { message = "记忆已变化，请重新打开核对。" }
                    }) { Text("撤销") } }
                }
                if (message.isNotBlank()) Text(message)
            }
            }
        }
    }
}
