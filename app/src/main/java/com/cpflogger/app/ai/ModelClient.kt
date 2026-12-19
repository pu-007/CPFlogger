package com.cpflogger.app.ai

import ai.koog.agents.core.tools.*
import ai.koog.http.client.ktor.KtorKoogHttpClient
import ai.koog.prompt.dsl.prompt
import ai.koog.prompt.executor.clients.openai.OpenAIClientSettings
import ai.koog.prompt.executor.clients.openai.OpenAILLMClient
import ai.koog.prompt.llm.*
import ai.koog.prompt.message.*
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.jsonPrimitive

internal fun Throwable.requestHint(): String {
    val causes = generateSequence(this) { it.cause }.take(8).toList()
    val message = causes.joinToString { it.message.orEmpty() }
    return when {
        causes.any { it is java.net.UnknownHostException || it is java.net.ConnectException } -> "连接不上服务，请检查网络和 API 地址。"
        causes.any { it is javax.net.ssl.SSLException } -> "无法验证服务证书，请检查 HTTPS 地址。"
        causes.any { it is java.net.SocketTimeoutException || it is kotlinx.coroutines.TimeoutCancellationException } -> "请求超时，请重试。"
        "401" in message || "403" in message -> "服务拒绝访问，请核对 API Key 和模型权限。"
        "429" in message -> "调用过于频繁或额度不足，请稍后重试。"
        "404" in message -> "没有找到接口或模型，请检查地址是否包含 /v1，或手填模型。"
        else -> "请求未完成，请检查模型能力，或关闭工具调用再试。"
    }
}

class ModelClient(private val config: Service) {
    private suspend fun <T> request(block: suspend (OpenAILLMClient) -> T): T = withTimeout(90000L) {
        require(config.validEndpoint())
        val transport = HttpClient(OkHttp) { followRedirects = false; engine { config { followRedirects(false); followSslRedirects(false) } } }
        try {
            val client = OpenAILLMClient(config.token, OpenAIClientSettings(baseUrl = config.base.trimEnd('/') + "/",
                chatCompletionsPath = "chat/completions", modelsPath = "models"),KtorKoogHttpClient.Factory(transport))
            try { block(client) } finally { client.close() }
        } finally { transport.close() }
    }
    suspend fun models() = request { client -> client.models().map { it.id }.sorted() }

    suspend fun ask(instructions: String, history: List<Turn>, input: String, pictures: List<ByteArray>,
                    lookup: (String,String) -> String): String = request { client ->
        val model = LLModel(LLMProvider.OpenAI, if (pictures.isEmpty()) config.model else config.vision.ifBlank { config.model },
            listOf(LLMCapability.Completion,LLMCapability.OpenAIEndpoint.Completions,LLMCapability.Tools,LLMCapability.Vision.Image))
        val tools = listOf(
            "cardio" to "计算额外有氧净消耗，不写入。输入 项目 体重kg 分钟，支持步行、快走、慢跑、休闲骑行、慢速自由泳；其他需再加 MET；手表只加活动千卡。",
            "range" to "逐日统计，输入 起始日期/结束日期，如 2026-12-14/2026-12-19，最多90天",
            "meals" to "按日期和菜名查原餐与ID，输入 起始日期/结束日期 菜名",
            "budget" to "当天目标与剩余克数，输入 YYYY-MM-DD",
            "estimate" to "核算原始与入账热量，输入 三项克数如 60/30/10",
            "guide" to "查阅内置指南，输入单个关键词", "diary" to "查询已授权的某日，输入 YYYY-MM-DD",
            "menu" to "按菜名或食材查询常吃整餐，空串列出最近8份", "patterns" to "推断历史用餐习惯，输入 7、30 或 90 天",
            "coverage" to "归纳来源覆盖、较少项与可选食材，输入 7d、本周、上周 或 起始日期/结束日期",
            "portion" to "换算整餐份量，输入 份数 空格 原始餐文，如 0.5 60/30/10 #牛肉饭",
            "preview" to "仅校验一条提案，输入 修改/删除/目标/记忆/实测 完整行；不写入，成功后须在回复中原样返回提案").map { (name,desc) ->
            ToolDescriptor(name, desc, listOf(ToolParameterDescriptor("query",desc,ToolParameterType.String)))
        }
        val previous = mutableListOf<Pair<Message.Assistant,List<Pair<MessagePart.Tool.Call,String>>>>()
        repeat(4) { step ->
            val question = prompt("cpf") {
                system(instructions)
                for (turn in history) if (turn.user) user(turn.text) else assistant(turn.text)
                user {
                    text(input)
                    pictures.forEach { image(AttachmentSource.Image(AttachmentContent.Binary.Bytes(it),if (it.firstOrNull() == 0x89.toByte()) "png" else "jpeg")) }
                }
                for ((answer, results) in previous) {
                    message(answer)
                    for ((call,result) in results) toolResult(tool = call.tool, output = result, id = call.id)
                }
            }
            val reply = client.execute(question,model,if (config.tools && step < 3) tools else emptyList())
            val calls = reply.parts.filterIsInstance<MessagePart.Tool.Call>()
            if (calls.isEmpty()) return@request reply.textContent().trim().also { require(it.isNotBlank()) }
            require(config.tools && calls.size <= 6)
            previous += reply to calls.map { call ->
                val arg = runCatching { call.argsJson["query"]?.jsonPrimitive?.content }.getOrNull()
                val limit = if (call.tool in setOf("preview","portion")) 4096 else 100
                val result = if (arg == null || arg.length > limit) "请传入 query 字符串，最多 $limit 字" else lookup(call.tool,arg.trim())
                call to result.ifBlank { "没有匹配资料，不要推断零摄入" }
            }
        }
        error("请缩小问题范围")
    }
}
