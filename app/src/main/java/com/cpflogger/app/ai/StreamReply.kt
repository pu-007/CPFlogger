package com.cpflogger.app.ai

import kotlinx.serialization.json.*

sealed interface Progress {
    data class Stage(val label: String) : Progress
    data class Tool(val label: String, val millis: Long) : Progress
    data class Text(val delta: String, val incremental: Boolean = true) : Progress
    data class Effort(val value: String) : Progress
    data class MealRows(val arguments: String) : Progress
    data class Summary(val delta: String) : Progress
    data class Headers(val protocol: String, val millis: Long) : Progress
    data class Usage(val tokens: Int) : Progress
}

internal fun JsonObject.str(key: String) = (get(key) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonObject.objects(key: String) = (get(key) as? JsonArray)?.map { it.jsonObject }.orEmpty()
internal data class ToolRequest(var id: String = "", var name: String = "", var args: String = "")

internal class StreamReply(private val responses: Boolean, private val emit: (Progress) -> Unit) {
    private val buffer = StringBuilder()
    private val tools = sortedMapOf<Int, ToolRequest>()
    private val previews = mutableMapOf<Int, StringBuilder>()
    private val outputItems = sortedMapOf<Int, JsonObject>()
    val continuation get() = outputItems.values.toList()
    private var summarySeen = false
    private var finished = false
    val completed get() = finished
    private var sequence = -1
    val calls get() = tools.values.toList()
    val text get() = buffer.toString().trim()

    private fun append(value: String, incremental: Boolean = true) {
        if (value.isEmpty()) return
        require(buffer.length + value.length <= 256000)
        buffer.append(value)
        emit(Progress.Text(value, incremental))
    }

    private fun summary(value: String) {
        if (value.isNotEmpty()) { summarySeen = true; emit(Progress.Summary(value)) }
    }

    fun accept(payload: String, streaming: Boolean) {
        if (payload == "[DONE]") return
        val event = Json.parseToJsonElement(payload).jsonObject
        if (finished) {
            if (!responses && event.objects("choices").isEmpty()) usage(event, "completion_tokens")
            return
        }
        require(event["error"] == null || event["error"] == JsonNull)
        if (responses) {
            val number = event.str("sequence_number").toIntOrNull()
            if (number != null) {
                if (number <= sequence) return
                sequence = number
            }
            if (!streaming) complete(event) else when (event.str("type")) {
                "response.created" -> emit(Progress.Stage("已连接，等待内容"))
                "response.in_progress" -> emit(Progress.Stage("服务正在处理"))
                "response.output_text.delta" -> append(event.str("delta"))
                "response.reasoning_summary_text.delta" -> summary(event.str("delta"))
                "response.output_item.added" -> {
                    val item = event.getValue("item").jsonObject
                    if (item.str("type") == "function_call") emit(Progress.Stage("正在准备工具参数"))
                    if (item.str("name") == "preview_meal") previews[event.str("output_index").toInt()] = StringBuilder()
                }
                "response.function_call_arguments.delta" -> previews[event.str("output_index").toInt()]?.let { partial ->
                    val delta = event.str("delta")
                    require(partial.length + delta.length <= 32768)
                    partial.append(delta)
                    if ('}' in delta) emit(Progress.MealRows(partial.toString()))
                }
                "response.output_item.done" -> tool(event.getValue("item").jsonObject, event.str("output_index").toInt())
                "response.completed" -> complete(event.getValue("response").jsonObject)
                "error", "response.failed", "response.incomplete" -> error("生成未完成")
            }
        } else {
            val choice = event.objects("choices").firstOrNull()
            if (choice != null) {
                val message = (choice[if (streaming) "delta" else "message"] as? JsonObject) ?: JsonObject(emptyMap())
                // Explicit public summaries only; reasoning_content / reasoning are never displayed.
                summary(message.str("reasoning_summary"))
                append(message.str("content"), streaming)
                message.objects("tool_calls").forEachIndexed { position, call ->
                    val index = call.str("index").toIntOrNull() ?: position
                    val record = tools.getOrPut(index) { ToolRequest() }
                    val function = call["function"] as? JsonObject ?: return@forEachIndexed
                    record.id += call.str("id")
                    record.name += function.str("name")
                    record.args += function.str("arguments")
                    require(record.args.length <= 32768)
                    if (streaming && record.name == "preview_meal" && '}' in function.str("arguments")) emit(Progress.MealRows(record.args))
                }
                when (choice.str("finish_reason")) {
                    "stop", "tool_calls" -> finished = true
                    "" -> Unit
                    else -> error("生成未完成")
                }
            }
            usage(event, "completion_tokens")
        }
    }

    private fun usage(data: JsonObject, key: String) {
        val usage = data["usage"] as? JsonObject ?: return
        val hidden = (usage["${key}_details"] as? JsonObject)?.str("reasoning_tokens")?.toIntOrNull() ?: 0
        if (tools.isEmpty()) usage.str(key).toIntOrNull()?.let { emit(Progress.Usage((it - hidden).coerceAtLeast(0))) }
    }

    private fun tool(item: JsonObject, index: Int) {
        when (item.str("type")) {
            "function_call", "message" -> outputItems[index] = item
            // Opaque provider state is only passed back to that provider in this request.
            // Private reasoning text is neither displayed nor persisted.
            "reasoning" -> outputItems[index] = JsonObject(item.filterKeys {
                it in setOf("type", "id", "summary", "encrypted_content", "status")
            })
        }
        if (item.str("type") == "function_call") tools[index] = ToolRequest(item.str("call_id"), item.str("name"), item.str("arguments"))
    }

    private fun complete(data: JsonObject) {
        require(data.str("status") in setOf("completed", "") && data["error"].let { it == null || it == JsonNull })
        val output = data.objects("output")
        output.forEachIndexed { index, item -> tool(item, index) }
        if (!summarySeen) output.filter { it.str("type") == "reasoning" }.forEach { item ->
            item.objects("summary").filter { it.str("type") == "summary_text" }.forEach { summary(it.str("text")) }
        }
        val final = output.flatMap { it.objects("content") }.filter { it.str("type") == "output_text" }.joinToString("") { it.str("text") }
        (data["reasoning"] as? JsonObject)?.str("effort")?.takeIf(String::isNotBlank)?.let { emit(Progress.Effort(it)) }
        if (buffer.isEmpty()) append(final.ifBlank { data.str("output_text") }, false)
        else if (final.isNotEmpty()) require(final == buffer.toString()) { "生成内容不完整" }
        usage(data, "output_tokens")
        finished = true
    }

    fun checked(): StreamReply {
        if (!finished || text.isBlank() && tools.isEmpty()) throw IncompleteReply()
        require(calls.all { it.id.isNotBlank() && it.name.isNotBlank() } && calls.distinctBy { it.id }.size == calls.size)
        return this
    }
}

internal class IncompleteReply : IllegalArgumentException("生成未完成")

internal fun String.visibleReply() = substringBefore("```").lineSequence().takeWhile { line ->
    !line.trimStart().startsWith('{') && !line.trimStart().startsWith('[') && !isProposalLine(line.trimStart())
}.joinToString("\n")
