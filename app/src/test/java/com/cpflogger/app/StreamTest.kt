package com.cpflogger.app

import com.cpflogger.app.ai.*
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class StreamTest {
    @Test fun completedStreamsIgnoreLateContentAndToolCallbacks() {
        val events = mutableListOf<Progress>()
        val reply = StreamReply(false, events::add)
        reply.accept("""{"choices":[{"delta":{"content":"已结束"},"finish_reason":"stop"}]}""", true)
        reply.accept("""{"choices":[{"delta":{"content":"过期","tool_calls":[{"id":"late"}]}}]}""", true)
        reply.accept("""{"usage":{"completion_tokens":21,"completion_tokens_details":{"reasoning_tokens":20}}}""", true)
        assertEquals(listOf(Progress.Text("已结束"), Progress.Usage(1)), events)
        assertTrue(reply.checked().calls.isEmpty())
        val incomplete = StreamReply(false) {}
        incomplete.accept("""{"choices":[{"message":{"content":"1/2/3"}}]}""", false)
        assertThrows(IncompleteReply::class.java) { incomplete.checked() }
        assertEquals("早餐", "早餐\n{\"items\":[".visibleReply())
    }

    @Test fun actualProbeStopsThenSendsExactlyOneSyntheticCorrection() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val requests = java.util.concurrent.CopyOnWriteArrayList<String>()
        server.createContext("/v1/responses") { exchange ->
            val input = exchange.requestBody.bufferedReader().use { it.readText() }
            requests += input
            val answer = if ("更正" in input) "OK" else "一"
            val data = "data: {\"type\":\"response.output_text.delta\",\"delta\":\"$answer\"}\n\n" +
                "data: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\"}}\n\n"
            val bytes = data.toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/event-stream")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val service = Service("http://127.0.0.1:${server.address.port}/v1", "test", "sample")
            val report = service.probe("插话") { error("不应发图") }
            assertEquals("停止并重新请求通过", report.result)
            assertEquals(2, requests.size)
            assertFalse("更正" in requests.first())
            assertTrue("更正" in requests.last())
            assertTrue(requests.none { "tools" in it || "日记" in it })
            assertNull(report.firstMillis)
        } finally { server.stop(0) }
    }

    @Test fun automaticFallbackUsesOnlyMeasuredEffortsAndNeverRetriesMissingModels() {
        val service = Service(model = "sample")
        val fast = Probe("强度", "已确认快速", 1, "Chat", 1, null, null, "minimal")
        val deep = fast.copy(confirmed = "high", requested = "high")
        val reports = listOf(fast).updated(deep)
        assertEquals("快速", service.forTask("老样子", false, reports).effort)
        assertEquals("深度", service.forTask("周报", false, reports).effort)
        assertEquals("自动", service.forTask("周报", false, reports.updated(deep.copy(confirmed = ""))).effort)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val paths = java.util.concurrent.CopyOnWriteArrayList<String>()
        server.createContext("/") { exchange ->
            paths += exchange.requestURI.path
            exchange.requestBody.close()
            val bytes = "model not found".toByteArray()
            exchange.sendResponseHeaders(404, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val report = runBlocking { service.copy(base = "http://127.0.0.1:${server.address.port}/v1").probe("文字") { error("不应发图") } }
            assertTrue(report.result.contains("模型"))
            assertEquals(listOf("/v1/responses"), paths)
        } finally { server.stop(0) }
    }

    @Test fun onlyPublicSummaryAndCompleteResponsesBecomeVisible() {
        val events = mutableListOf<Progress>()
        val reply = StreamReply(true, events::add)
        reply.accept("""{"type":"response.reasoning_text.delta","delta":"private"}""", true)
        reply.accept("""{"type":"response.reasoning_summary_text.delta","delta":"查表"}""", true)
        val piece = """{"type":"response.output_text.delta","sequence_number":3,"delta":"早餐"}"""
        repeat(2) { reply.accept(piece, true) }
        assertThrows(IllegalArgumentException::class.java) { reply.checked() }
        reply.accept("""{"type":"response.completed","response":{"status":"completed","output":[{"type":"message","content":[{"type":"output_text","text":"早餐"}]}]}}""", true)
        assertEquals("早餐", reply.checked().text)
        assertEquals(listOf(Progress.Summary("查表"), Progress.Text("早餐")), events)
    }

    @Test fun interleavedChatToolFragmentsStaySeparate() {
        val reply = StreamReply(false) {}
        reply.accept("""{"choices":[{"delta":{"tool_calls":[{"index":0,"id":"a","function":{"name":"guide","arguments":"{\"query\":\""}},{"index":1,"id":"b","function":{"name":"menu","arguments":"{\"query\":\""}}]}}]}""", true)
        reply.accept("""{"choices":[{"delta":{"tool_calls":[{"index":1,"function":{"arguments":"鸡蛋\"}"}},{"index":0,"function":{"arguments":"脂肪\"}"}}]},"finish_reason":"tool_calls"}]}""", true)
        assertEquals(listOf("{\"query\":\"脂肪\"}", "{\"query\":\"鸡蛋\"}"), reply.checked().calls.map { it.args })
    }

    @Test fun interruptedOrForbiddenResponsesNeverRetryOrCommit() {
        for (code in listOf(200, 401, 429, 500)) {
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val requests = java.util.concurrent.atomic.AtomicInteger()
            server.createContext("/") { exchange ->
                requests.incrementAndGet()
                exchange.requestBody.use { it.readBytes() }
                val bytes = "data: {\"type\":\"response.output_text.delta\",\"delta\":\"1/2/3 #早餐\"}\n\n".toByteArray()
                exchange.responseHeaders.add("Content-Type", "text/event-stream")
                exchange.sendResponseHeaders(code, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
            try {
                val service = Service("http://127.0.0.1:${server.address.port}/v1", "test", "text")
                val answer = runCatching { runBlocking { ModelClient(service).ask("", emptyList(), "早餐", emptyList()) { _, _ -> "" } } }
                assertTrue(answer.isFailure)
                assertEquals(1, requests.get())
            } finally { server.stop(0) }
        }
    }
}
