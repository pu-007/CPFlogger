package com.cpflogger.app.ai

import io.ktor.client.*
import io.ktor.client.engine.okhttp.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.utils.io.*
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.util.Base64
import java.util.concurrent.TimeUnit

val effortOptions = linkedMapOf("自动" to "", "快速" to "minimal", "轻度" to "low", "标准" to "medium", "深度" to "high")
val protocolOptions = listOf("自动", "Responses", "Chat")

internal class StreamTransport(private val service: Service, private val emit: (Progress) -> Unit) {
    private var responses = service.protocol != "Chat"
    private val messages = mutableListOf<JsonObject>()

    private fun message(role: String, text: String) = buildJsonObject { put("role", role); put("content", text) }

    private fun body(instructions: String, history: List<Turn>, input: String, pictures: List<ByteArray>, tools: Map<String,String>) = buildJsonObject {
        put("model", if (pictures.isEmpty()) service.model else service.vision.ifBlank { service.model })
        put("stream", service.stream)
        if (responses) { put("store", false); put("instructions", instructions) }
        effortOptions[service.effort]?.takeIf { it.isNotEmpty() && (responses || service.protocol == "Chat") }?.let { effort ->
            if (responses) putJsonObject("reasoning") { put("effort", effort); put("summary", "auto") }
            else put("reasoning_effort", effort)
        }
        putJsonArray(if (responses) "input" else "messages") {
            if (!responses) add(message("system", instructions))
            history.forEach { add(message(if (it.user) "user" else "assistant", it.text)) }
            addJsonObject {
                put("role", "user")
                putJsonArray("content") {
                    addJsonObject { put("type", if (responses) "input_text" else "text"); put("text", input) }
                    pictures.forEach { bytes ->
                        val mime = if (bytes.firstOrNull() == 0x89.toByte()) "png" else "jpeg"
                        val url = "data:image/$mime;base64,${Base64.getEncoder().encodeToString(bytes)}"
                        addJsonObject {
                            put("type", if (responses) "input_image" else "image_url")
                            if (responses) put("image_url", url) else putJsonObject("image_url") { put("url", url) }
                        }
                    }
                }
            }
            messages.forEach { add(it) }
        }
        if (tools.isNotEmpty()) putJsonArray("tools") {
            tools.forEach { (name, description) ->
                val function = buildJsonObject {
                    put("name", name); put("description", description)
                    put("parameters", parameters(name))
                    if (responses) put("strict", false)
                }
                addJsonObject {
                    put("type", "function")
                    if (responses) function.forEach { (key, value) -> put(key, value) } else put("function", function)
                }
            }
        }
    }

    private suspend fun request(client: HttpClient, data: JsonObject, allowFallback: Boolean): StreamReply? {
        val path = if (responses) "responses" else "chat/completions"
        emit(Progress.Stage(if (responses) "连接 Responses" else "连接 Chat"))
        val start = System.nanoTime()
        return client.preparePost(service.base.trimEnd('/') + "/" + path) {
            bearerAuth(service.token)
            contentType(ContentType.Application.Json)
            setBody(data.toString())
        }.execute { response ->
            val code = response.status.value
            if (code !in 200..299) {
                val detail = response.bodyAsText().take(4096).lowercase()
                val unsupported = code in listOf(404, 405, 501) && "model" !in detail &&
                    (code != 404 || listOf("no context found", "endpoint", "route", "404 page not found", "unsupported", "/responses").any { it in detail })
                if (allowFallback && unsupported) return@execute null
                val parameter = if (code in listOf(400, 422) && listOf("not supported", "unsupported", "not available").any { it in detail }) {
                    listOf("stream", "reasoning", "tools").firstOrNull { it in detail }
                } else null
                throw ServiceFailure(code, path, if (unsupported) "protocol" else parameter)
            }
            emit(Progress.Headers(path, (System.nanoTime() - start) / 1_000_000))
            val result = StreamReply(responses, emit)
            if (response.contentType()?.contentSubtype == "event-stream") {
                val channel = response.bodyAsChannel()
                val payload = StringBuilder()
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val line = channel.readUTF8Line(2_097_152)
                    if (line.isNullOrEmpty()) {
                        if (payload.isNotEmpty()) {
                            if (payload.toString() == "[DONE]") break
                            result.accept(payload.toString(), true)
                            payload.clear()
                        }
                        if (line == null) break
                    } else if (line.startsWith("data:")) {
                        if (payload.isNotEmpty()) payload.append('\n')
                        payload.append(line.substring(5).trimStart())
                        require(payload.length <= 2_097_152)
                    }
                }
            } else result.accept(response.bodyAsText(), false)
            result.checked()
        }
    }

    private suspend fun results(calls: List<ToolRequest>, tools: Map<String,String>, lookup: (String,String) -> String) {
        require(calls.size <= 6 && calls.all { it.name in tools })
        require(calls.count { it.name in cardTools } <= 1) { "请一次只生成一张卡片" }
        if (!responses) messages += buildJsonObject {
            put("role", "assistant")
            putJsonArray("tool_calls") {
                calls.forEach { call -> addJsonObject {
                    put("id", call.id); put("type", "function")
                    putJsonObject("function") { put("name", call.name); put("arguments", call.args) }
                } }
            }
        }
        calls.forEach { call ->
            currentCoroutineContext().ensureActive()
            val label = tools.getValue(call.name).substringBefore('，').substringBefore('。').take(18)
            emit(Progress.Stage(label))
            val start = System.nanoTime()
            val structured = call.name in cardTools
            val query = if (structured) call.args else Json.parseToJsonElement(call.args).jsonObject.getValue("query").jsonPrimitive.also { require(it.isString) }.content
            val limit = if (structured) 32768 else if (call.name in setOf("preview", "portion")) 4096 else 100
            val output = if (query.length > limit) "最多 $limit 字" else lookup(call.name, query.trim()).ifBlank { "没有匹配资料，不要推断零摄入" }
            if (responses) messages += buildJsonObject {
                put("type", "function_call"); put("name", call.name); put("call_id", call.id); put("arguments", call.args)
            }
            messages += buildJsonObject {
                if (responses) { put("type", "function_call_output"); put("call_id", call.id); put("output", output) }
                else { put("role", "tool"); put("tool_call_id", call.id); put("content", output) }
            }
            currentCoroutineContext().ensureActive()
            emit(Progress.Tool(label, (System.nanoTime() - start) / 1_000_000))
        }
    }

    suspend fun generate(instructions: String, history: List<Turn>, input: String, pictures: List<ByteArray>, tools: Map<String,String>,
                         lookup: (String,String) -> String): String = withTimeout(90000L) {
        require(service.validEndpoint())
        val client = HttpClient(OkHttp) {
            followRedirects = false
            engine { config {
                followRedirects(false); followSslRedirects(false); retryOnConnectionFailure(false)
                readTimeout(90, TimeUnit.SECONDS); writeTimeout(90, TimeUnit.SECONDS)
            } }
        }
        try {
            var remaining = 6
            repeat(4) { step ->
                ensureActive()
                val allowed = if (service.tools && step < 3) tools else emptyMap()
                fun data() = body(instructions, history, input, pictures, allowed)
                val result = request(client, data(), step == 0 && service.protocol == "自动") ?: run {
                    responses = false
                    requireNotNull(request(client, data(), false))
                }
                ensureActive()
                if (result.calls.isEmpty()) return@withTimeout result.text
                remaining -= result.calls.size
                require(remaining >= 0)
                results(result.calls, allowed, lookup)
            }
            error("请缩小问题范围")
        } finally { client.close() }
    }
}

internal class ServiceFailure(val code: Int, val path: String, val unsupported: String?) : IllegalArgumentException("HTTP $code")
