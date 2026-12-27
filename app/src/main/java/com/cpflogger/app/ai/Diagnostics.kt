package com.cpflogger.app.ai

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import android.content.Context
import kotlinx.serialization.json.*

internal class Timing(private val clock: () -> Long = System::nanoTime) {
    private val start = clock()
    private var first: Long? = null
    private var last: Long? = null
    private var count = 0
    private var characters = 0
    private var firstCharacters = 0
    private var tokens: Int? = null
    private var requests = 0
    var protocol = ""
        private set
    var response: Long? = null
        private set
    var effort = ""
        private set
    val firstMillis get() = first?.let { (it - start) / 1_000_000 }
    val speed: Long? get() {
        val output = tokens ?: return null
        val duration = (last ?: return null) - (first ?: return null)
        if (requests != 1 || count < 2 || duration < 100_000_000 || output <= 1) return null
        return (output - 1L) * 1_000_000_000 / duration
    }
    val characterSpeed: Long? get() {
        val duration = (last ?: return null) - (first ?: return null)
        if (count < 2 || duration < 100_000_000) return null
        return (characters - firstCharacters).toLong() * 1_000_000_000 / duration
    }
    fun accept(event: Progress) {
        when (event) {
            is Progress.Headers -> {
                requests++
                first = null; last = null; count = 0; characters = 0; firstCharacters = 0; tokens = null
                if (response == null) response = event.millis
                protocol = if (event.protocol == "responses") "Responses" else "Chat"
            }
            is Progress.Text -> if (event.incremental && event.delta.isNotBlank()) {
                val now = clock()
                characters += event.delta.codePointCount(0, event.delta.length)
                if (first == null) { first = now; firstCharacters = characters }
                last = now
                count++
            }
            is Progress.Usage -> tokens = event.tokens
            is Progress.Effort -> effort = event.value
            else -> Unit
        }
    }
}

internal data class Probe(val label: String, val result: String, val total: Long, val protocol: String,
    val response: Long?, val firstMillis: Long?, val speed: Long?, val confirmed: String,
    val at: String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
    val requested: String = confirmed, val characterSpeed: Long? = null) {
    fun encode() = buildJsonObject {
        put("characters", characterSpeed); put("label", label); put("result", result); put("total", total); put("protocol", protocol)
        put("response", response); put("first", firstMillis); put("speed", speed); put("confirmed", confirmed); put("at", at); put("requested", requested)
    }
}

internal fun Service.probeKey(): String {
    val description = listOf(base.trimEnd('/'), token, model, vision, protocol, tools, stream).joinToString("\u0000")
    return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(java.security.MessageDigest.getInstance("SHA-256").digest(description.toByteArray()))
}

internal fun decodeProbes(raw: String): List<Probe> = runCatching {
    Json.parseToJsonElement(raw).jsonArray.map { value ->
        val row = value.jsonObject
        Probe(row.str("label"), row.str("result"), row.str("total").toLong(), row.str("protocol"),
            row.str("response").toLongOrNull(), row.str("first").toLongOrNull(), row.str("speed").toLongOrNull(), row.str("confirmed"), row.str("at"), row.str("requested"), row.str("characters").toLongOrNull())
    }
}.getOrDefault(emptyList())

internal class ProbeHistory(context: Context) {
    private val prefs = context.getSharedPreferences("model-diagnostics", Context.MODE_PRIVATE)
    fun read(service: Service) = decodeProbes(prefs.getString(service.probeKey(), "[]") ?: "[]")
    fun clear(service: Service) = prefs.edit().remove(service.probeKey()).apply()
    fun save(service: Service, reports: List<Probe>) {
        val data = JsonArray(reports.map { it.encode() })
        prefs.edit().putString(service.probeKey(), data.toString()).apply()
    }
}

internal fun List<Probe>.updated(report: Probe) = filterNot {
    it.label == report.label && it.requested == report.requested
} + report

internal fun Service.forTask(query: String, hasImages: Boolean, reports: List<Probe>): Service {
    val separatedVision = hasImages && vision.isNotBlank() && vision != model
    val observed = reports.lastOrNull { (it.label == "图片") == separatedVision && it.response != null }
    val wire = if (protocol == "自动") observed?.protocol ?: "Responses" else protocol
    val verified = reports.filter { it.protocol == wire && (!separatedVision || it.label == "图片") }
    val requested = when {
        separatedVision -> "自动"
        effort != "自动" -> effort
        listOf("复盘", "周报", "趋势", "比较").any { it in query } -> "深度"
        hasImages || query.length > 100 -> "标准"
        verified.any { it.confirmed == "minimal" } -> "快速"
        else -> "轻度"
    }
    val effective = if (verified.any { it.label == "强度" && it.confirmed == effortOptions[requested] }) requested else "自动"
    val noStream = !separatedVision && verified.any { it.label == "流式" && it.result in listOf("未收到正文增量", "服务不支持这项能力") }
    val noTools = verified.any { it.label == "工具" && it.result == "服务不支持这项能力" }
    return copy(protocol = if (wire == "Chat") wire else protocol, effort = effective, stream = stream && !noStream, tools = tools && !noTools)
}

private class ProbeInterrupted : CancellationException()

internal suspend fun Service.probe(kind: String, photo: (String) -> ByteArray): Probe {
    val config = copy(tools = kind == "工具" || kind == "图片" && tools,
        stream = kind in listOf("文字", "流式", "插话") || kind == "图片" && stream,
        effort = if (kind == "强度") effort.takeUnless { it == "自动" } ?: "轻度" else "自动")
    val started = System.nanoTime()
    val timing = Timing()
    var protocolUsed = if (protocol == "Chat") "Chat" else "Responses"
    val outcome = try {
        val code = kotlin.random.Random.nextInt(1000,10000).toString()
        var called = false
        val prompt = when (kind) {
            "图片" -> "请只回复图中的四位数字。"
            "工具" -> "请调用 guide 工具，参数 query 为 test，成功后回复 OK"
            "文字", "流式" -> "请从一数到二十，用中文数字，逗号分隔。"
            "插话" -> "请逐行列出一到三十的数字。"
            else -> "只回复 OK"
        }
        val images = if (kind == "图片") listOf(photo(code)) else emptyList()
        val client = ModelClient(config)
        var interrupted = false
        if (kind == "插话") {
            try {
                client.ask("连接测试", emptyList(), prompt, images, { event ->
                    if (event is Progress.Text && event.incremental && event.delta.isNotBlank()) throw ProbeInterrupted()
                }) { _, _ -> "" }
            } catch (_: ProbeInterrupted) {
                currentCoroutineContext().ensureActive()
                interrupted = true
            }
        }
        val input = if (interrupted) "$prompt\n更正：不要列数字，只回复 OK" else prompt
        val answer = if (kind == "插话" && !interrupted) "" else client.ask("连接测试", emptyList(), input, images, timing::accept,
            toolNames = setOf("guide")) { name, query ->
            if (name == "guide" && query == "test") called = true
            "OK"
        }
        when {
            kind == "插话" && !interrupted -> "未收到增量，无法测试中断"
            kind == "插话" -> if (answer.trim() == "OK") "停止并重新请求通过" else "更正未生效"
            kind == "图片" -> if (Regex("(?<![0-9])$code(?![0-9])").containsMatchIn(answer)) "图片识别成功 · 读出 $code" else "未读对测试图"
            kind == "工具" && !called -> "未调用指定工具"
            kind == "流式" && timing.firstMillis == null -> "未收到正文增量"
            kind == "强度" && timing.effort != effortOptions[config.effort] -> "服务未确认强度"
            kind == "强度" -> "已确认${config.effort}"
            kind == "文字" && answer.isBlank() -> "未收到预期回复"
            kind == "文字" && timing.firstMillis == null -> "已返回完整回复，未收到正文增量"
            else -> "通过"
        }
    } catch (failure: Exception) {
        if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
        if (failure is ServiceFailure) protocolUsed = if (failure.path == "responses") "Responses" else "Chat"
        failure.requestHint(kind == "图片")
    }
    return Probe(kind, outcome, (System.nanoTime() - started) / 1_000_000, timing.protocol.ifBlank { protocolUsed },
        timing.response, timing.firstMillis.takeUnless { kind == "插话" }, timing.speed.takeUnless { kind == "插话" },
        if (kind == "强度" && outcome.startsWith("已确认")) timing.effort else "", requested = effortOptions[config.effort].orEmpty(), characterSpeed = timing.characterSpeed.takeUnless { kind == "插话" })
}
