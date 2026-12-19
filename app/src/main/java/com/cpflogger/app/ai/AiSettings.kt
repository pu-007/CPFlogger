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
import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDate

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
fun AiSettings(model: DayModel, dismiss: () -> Unit) {
    val session = model.assistant
    val context = LocalContext.current
    var opts by remember { mutableStateOf(session.options) }
    var service by remember { mutableStateOf(opts.service) }
    var others by remember { mutableStateOf(opts.others) }
    var result by remember { mutableStateOf("") }
    var available by remember { mutableStateOf(listOf<String>()) }
    var memory by remember { mutableStateOf(false) }
    var clean by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val valid = service.validEndpoint() && service.model.isNotBlank()
    fun test(kind: String) {
        waiting = true; result = "连接中…"
        val client = ModelClient(service)
        scope.launch {
            result = try {
                withContext(Dispatchers.IO) {
                    if (kind == "列表") {
                        available = client.models(); "找到 ${available.size} 个模型"
                    } else {
                        var called = false
                        val image = if (kind == "图片") listOf(java.util.Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aC6sAAAAASUVORK5CYII=")) else emptyList()
                        val prompt = if (kind == "工具") "请调用 guide 工具，参数 query 为 test，成功后回复 OK" else "只回复 OK"
                        ModelClient(service.copy(tools = kind == "工具")).ask("连接测试",emptyList(),prompt,image) { _,_ -> called = true; "OK" }
                        if (kind == "工具" && !called) "模型未调用工具，可关闭工具调用" else "$kind 请求成功"
                    }
                }
            } catch (failure: Exception) { failure.requestHint() }
            waiting = false
        }
    }
    ModalBottomSheet(onDismissRequest = dismiss,sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).imePadding()) {
            Text("AI 与启动方式",style = MaterialTheme.typography.titleLarge)
            Column(Modifier.weight(1f,false).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Toggle("启用 AI 助手",opts.enabled) { opts = opts.copy(enabled = it) }
                if (opts.enabled) {
                    Text("使用自己的 OpenAI 兼容服务。发送的内容由所选服务处理，可能产生费用。密钥仅保存在本机。",style = MaterialTheme.typography.bodySmall)
                    FlowRow {
                        others.forEach { other -> TextButton({ others = (others - other) + listOf(service).filter { it.model.isNotBlank() }; service = other; available = emptyList() }) { Text("切换到 ${other.model}") } }
                        TextButton({ if (valid) others = (others + service).distinct(); service = Service(); available = emptyList() }) { Text("＋ 新配置") }
                        TextButton({ service = others.firstOrNull() ?: Service(); others = others.drop(1); available = emptyList() }) { Text("移除当前配置") }
                    }
                    OutlinedTextField(service.base,{ service = service.copy(base = it.trim(),token = ""); available = emptyList() },label = { Text("API 地址（含 /v1）") },singleLine = true,modifier = Modifier.fillMaxWidth(),isError = !service.validEndpoint())
                    OutlinedTextField(service.token,{ service = service.copy(token = it.trim()) },label = { Text("API Key") },visualTransformation = PasswordVisualTransformation(),singleLine = true,modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(service.model,{ service = service.copy(model = it.trim()) },label = { Text("对话模型") },singleLine = true,modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(service.vision,{ service = service.copy(vision = it.trim()) },label = { Text("图片模型 · 留空跟随对话模型") },singleLine = true,modifier = Modifier.fillMaxWidth())
                    Toggle("允许模型调用查询工具",service.tools) { service = service.copy(tools = it) }
                    FlowRow { listOf("列表","文字","图片","工具").forEach { kind ->
                        TextButton({ test(kind) },enabled = !waiting && (kind != "工具" || service.tools) && if (kind == "列表") service.validEndpoint() else valid) { Text(if (kind == "列表") "获取模型" else "测$kind") }
                    } }
                    if (available.isNotEmpty()) Column(Modifier.heightIn(max = 144.dp).verticalScroll(rememberScrollState())) {
                        available.forEach { name -> TextButton({ service = service.copy(model = name) }) { Text(name) } }
                    }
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
                TextButton({ memory = true }) { Text("管理 AI 记忆与习惯 ›") }
                Toggle("保存压缩餐照",opts.photos) { opts = opts.copy(photos = it) }
                Toggle("备份包含餐照",opts.backupPhotos) { opts = opts.copy(backupPhotos = it) }
                Toggle("备份包含对话",opts.backupChats) { opts = opts.copy(backupChats = it) }
                TextButton({ clean = true }) { Text("清理本机餐照") }
                Text("固定到桌面",style = MaterialTheme.typography.titleMedium)
                FlowRow { destinations.filterKeys { if (session.options.enabled) it != "paste" else it !in listOf("camera","chat") }.forEach { (route,label) ->
                    TextButton({ context.pin(route) }) { Text("＋$label") }
                } }
            }
            if (result.isNotBlank()) Text(result,style = MaterialTheme.typography.bodySmall)
            Button({
                runCatching { session.save(opts.copy(service = service,others = others.distinct() - service)) }
                    .onSuccess { dismiss() }.onFailure { result = "无法加密保存，请重试" }
            },Modifier.fillMaxWidth(),enabled = !waiting && (!opts.enabled || valid)) { Text("保存设置") }
        }
    }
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
    if (memory) MemoryDialog(model) { memory = false }
}

@Composable
private fun MemoryDialog(model: DayModel, close: () -> Unit) {
    val session = model.assistant
    val files = session.personal
    var current by remember { mutableStateOf("饮食喜好") }
    var lines by remember { mutableStateOf(files.memory()) }
    var input by remember { mutableStateOf("") }
    var days by remember { mutableStateOf("30") }
    val pattern by produceState("",days) { value = withContext(Dispatchers.IO) { model.journal.patterns(LocalDate.now(),days.toInt()) } }
    AlertDialog(onDismissRequest = close,title = { Text("个人记忆") },text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Choices(memoryCategories.keys.toList(),current) { current = it }
            lines[current].orEmpty().forEach { line -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(line, Modifier.weight(1f)); TextButton({ files.remember(current,lines.getValue(current)-line); lines = files.memory() }) { Text("删除") }
            } }
            OutlinedTextField(input,{ input = it },label = { Text("新增或纠正偏好") })
            TextButton({ files.remember(current,lines.getValue(current)+input.trim()); input = ""; lines = files.memory() },enabled = input.isNotBlank()) { Text("记住") }
            Text("从日记推断 · 仅本次查看",style = MaterialTheme.typography.titleSmall)
            Choices(listOf("7","30","90"),days) { days = it }
            Text(pattern)
        }
    },confirmButton = { TextButton(close) { Text("完成") } })
}
