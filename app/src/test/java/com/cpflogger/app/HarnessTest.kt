package com.cpflogger.app

import com.cpflogger.app.ai.*
import com.cpflogger.app.domain.*
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.LocalTime
import java.math.BigDecimal
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class HarnessTest {
    @Test fun textSpeedDoesNotRequireProviderUsageAndResetsAcrossRequests() {
        var now = 0L
        val timing = Timing { now }
        timing.accept(Progress.Headers("responses", 10))
        timing.accept(Progress.Text("一"))
        now = 1_000_000_000
        timing.accept(Progress.Text("二三四"))
        assertEquals(3L, timing.characterSpeed)
        assertNull(timing.speed)
        timing.accept(Progress.Headers("responses", 10))
        assertNull(timing.characterSpeed)
        timing.accept(Progress.Text("完整正文", false))
        assertNull(timing.characterSpeed)
    }

    @Test fun learningOffKeepsOrdinaryConversationButNotRestrictedAttachments() {
        val history = Chat().withReply("午饭是牛肉", "吃了多少？", emptyList(), false)
            .withReply("私人附件", "附件摘要", emptyList(), true).turns
        assertEquals(history.take(2), history.permittedHistory(AiOptions(patterns = false)))
        val blocks = com.cpflogger.app.ui.components.parseMarkdownBlocks(
            "| 食物 | 碳水 |\n|---|---:|\n| 米饭 | 50 |")
        assertTrue(blocks.single() is com.cpflogger.app.ui.components.MdBlock.Table)
    }

    @Test fun completedResponseDoesNotWaitForGatewayToCloseConnection() = runBlocking {
        val returned = CountDownLatch(1)
        val timely = java.util.concurrent.atomic.AtomicBoolean()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.requestBody.use { it.readBytes() }
            exchange.responseHeaders.add("Content-Type", "text/event-stream")
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { out ->
                out.write("data: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\",\"output_text\":\"OK\"}}\n\n".toByteArray())
                out.flush()
                timely.set(returned.await(3, TimeUnit.SECONDS))
            }
        }
        server.start()
        try {
            val service = Service("http://127.0.0.1:${server.address.port}/v1", "test", "sample")
            assertEquals("OK", ModelClient(service).ask("", emptyList(), "测试", emptyList()) { _, _ -> "" })
            returned.countDown()
        } finally { server.stop(1) }
        assertTrue("收到完成事件后仍在等待网关断开连接", timely.get())
    }

    @Test fun textModelFailuresDoNotDisableSeparateVisionCapabilities() {
        val service = Service(model = "text", vision = "vision")
        val failedTools = Probe("工具", "服务不支持这项能力", 2, "Responses", null, null, null, "")
        val noStream = failedTools.copy(label = "流式", result = "未收到正文增量", response = 1)
        assertFalse(service.forTask("你好", false, listOf(failedTools, noStream)).tools)
        val vision = service.forTask("照片", true, listOf(failedTools, noStream))
        assertTrue(vision.tools)
        assertTrue(vision.stream)
    }

    @Test fun abandonedCameraOutputsExpireWithoutRemovingPendingOrFreshPhotos() {
        val cache = java.nio.file.Files.createTempDirectory("cpf-camera-test").toFile()
        try {
            val folder = java.io.File(cache, "system-camera").apply { mkdirs() }
            fun photo() = java.io.File(folder, "${java.util.UUID.randomUUID()}.jpg").apply { writeText("synthetic") }
            val abandoned = photo().apply { setLastModified(1) }
            val pending = photo().apply { setLastModified(1) }
            val fresh = photo()
            cleanCameraOutputs(cache, pending.nameWithoutExtension)
            assertFalse(abandoned.exists())
            assertTrue(pending.exists())
            assertTrue(fresh.exists())
        } finally { cache.deleteRecursively() }
    }

    @Test fun taskAndHistoryBudgetsPreservePermissionsAndBasicRecording() {
        val options = AiOptions()
        val meal = taskTools("两个鸡蛋", options, false)
        assertTrue("preview_meal" in meal && "ask_choice" in meal)
        assertFalse("preview_metadata" in meal || "range" in meal)
        val weekly = taskTools("复盘本周", options.copy(patterns = false), false)
        assertTrue("range" in weekly && "coverage" in weekly)
        assertFalse("patterns" in weekly || "preview_label" in weekly)
        val manual = taskTools("照片，复盘本周", options.copy(access = "仅手动引用"), true)
        assertFalse(manual.any { it in setOf("diary", "patterns", "range", "menu", "match_food") })
        assertTrue("cardio" in taskTools("有氧慢跑 68 15", options.copy(access = "仅手动引用"), false))
        assertTrue(taskTools("拍照", options.copy(service = Service(tools = false)), true).isEmpty())
        val history = List(20) { Turn(it % 2 == 0, "长".repeat(4000)) }.budgetedHistory(6000)
        assertTrue(history.sumOf { it.text.length } <= 6000)
        assertTrue(history.all { "截短" in it.text })
    }

    @Test fun validatedCardsEndBothProtocolsWithoutResendingTheImage() = runBlocking {
        for (responses in listOf(true, false)) {
            val requests = CopyOnWriteArrayList<JsonObject>()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val args = """{"questions":[{"questionId":"portion","kind":"single","title":"吃了多少？","options":[{"id":"half","label":"半份"},{"id":"one","label":"一份"}]}]}"""
            server.createContext("/") { exchange ->
                requests += Json.parseToJsonElement(exchange.requestBody.bufferedReader().use { it.readText() }).jsonObject
                val function = buildJsonObject { put("name", "ask_choice"); put("arguments", args) }
                val data = if (responses) buildJsonObject {
                    put("status", "completed")
                    putJsonArray("output") { addJsonObject {
                        put("type", "function_call"); put("call_id", "q1")
                        function.forEach { (k, v) -> put(k, v) }
                    } }
                } else buildJsonObject {
                    putJsonArray("choices") { addJsonObject {
                        put("finish_reason", "tool_calls")
                        putJsonObject("message") { putJsonArray("tool_calls") { addJsonObject {
                            put("id", "q1"); put("type", "function"); put("function", function)
                        } } }
                    } }
                }
                val bytes = data.toString().toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
            try {
                val service = Service("http://127.0.0.1:${server.address.port}/v1", "test", "sample", protocol = if (responses) "Responses" else "Chat")
                val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
                val answer = ModelClient(service).ask("", emptyList(), "估算照片", listOf(byteArrayOf(1, 2)),
                    toolNames = setOf("ask_choice"), completedCard = cards::completedCard, lookup = cards::invoke)
                assertEquals(cards.completedCard(), answer)
                assertEquals(1, requests.size)
                assertEquals(1, cards.questions.size)
                assertNull(cards.meal)
                assertEquals(1, requests.single().objects("tools").size)
            } finally { server.stop(0) }
        }
    }

    @Test fun invalidCardDoesNotEndTheRound() = runBlocking {
        val requests = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            requests += exchange.requestBody.bufferedReader().use { it.readText() }
            val data = if (requests.size == 1)
                """{"status":"completed","output":[{"type":"function_call","call_id":"bad","name":"preview_meal","arguments":"{}"}]}"""
            else """{"status":"completed","output":[{"type":"message","content":[{"type":"output_text","text":"请补充份量"}]}]}"""
            val bytes = data.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
            val service = Service("http://127.0.0.1:${server.address.port}/v1", "test", "sample")
            assertEquals("请补充份量", ModelClient(service).ask("", emptyList(), "记餐", emptyList(),
                completedCard = cards::completedCard, lookup = cards::invoke))
            assertEquals(2, requests.size)
            assertTrue(cards.invalid)
            assertNull(cards.meal)
        } finally { server.stop(0) }
    }

    @Test fun visibleTextArrivesBeforeResponseCompletes() = runBlocking {
        val received = CountDownLatch(1)
        val early = java.util.concurrent.atomic.AtomicBoolean()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            exchange.requestBody.use { it.readBytes() }
            exchange.responseHeaders.add("Content-Type", "text/event-stream")
            exchange.sendResponseHeaders(200, 0)
            exchange.responseBody.use { out ->
                out.write("data: {\"type\":\"response.output_text.delta\",\"delta\":\"正在生成\"}\n\n".toByteArray())
                out.flush()
                early.set(received.await(2, TimeUnit.SECONDS))
                out.write("data: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\"}}\n\n".toByteArray())
            }
        }
        server.start()
        try {
            val service = Service("http://127.0.0.1:${server.address.port}/v1", "test", "sample")
            ModelClient(service).ask("", emptyList(), "测试", emptyList(),
                progress = { if (it is Progress.Text) received.countDown() }) { _, _ -> "" }
            assertTrue("正文被缓冲到完整响应", early.get())
        } finally { server.stop(0) }
    }

    @Test fun summaryAndUsageNeverMasqueradeAsFirstVisibleText() {
        var now = 0L
        val timing = Timing { now }
        timing.accept(Progress.Headers("responses", 20))
        now = 100_000_000
        timing.accept(Progress.Summary("公开摘要"))
        assertNull(timing.firstMillis)
        now = 500_000_000
        timing.accept(Progress.Text("一"))
        now = 1_500_000_000
        timing.accept(Progress.Text("二"))
        timing.accept(Progress.Usage(11))
        assertEquals(500L, timing.firstMillis)
        assertEquals(10L, timing.speed)
        val full = Timing { now }
        full.accept(Progress.Text("完整回复", false))
        assertNull(full.firstMillis)
        assertNull(full.speed)
    }

    @Test fun modelListAcceptsCustomIdsWithoutVendorMetadata() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/models") { exchange ->
            val bytes = """{"data":[{"id":"local/my-model"},{"id":"other"},{"id":"local/my-model"},{"id":""}]}""".toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val service = Service("http://127.0.0.1:${server.address.port}/v1", "test")
            assertEquals(listOf("local/my-model", "other"), ModelClient(service).models())
        } finally { server.stop(0) }
    }

    @Test fun definiteOptionalParameterRejectionRetriesOnlyBeforeGeneration() = runBlocking {
        val requests = CopyOnWriteArrayList<JsonObject>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val data = Json.parseToJsonElement(exchange.requestBody.bufferedReader().use { it.readText() }).jsonObject
            requests += data
            val reject = data["reasoning"] != null
            val bytes = (if (reject) """{"error":{"message":"unsupported parameter reasoning"}}"""
                else """{"status":"completed","output_text":"OK"}""").toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(if (reject) 400 else 200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val service = Service("http://127.0.0.1:${server.address.port}/v1", "test", "custom")
            assertEquals("OK", ModelClient(service).ask("", emptyList(), "测试", emptyList()) { _, _ -> "" })
            assertEquals(2, requests.size)
            assertNull(requests.last()["reasoning"])
            assertEquals(requests.first()["model"], requests.last()["model"])
        } finally { server.stop(0) }
    }

    @Test fun opaqueReasoningContinuationIsPreservedWithoutExposingPrivateText() {
        val events = mutableListOf<Progress>()
        val reply = StreamReply(true, events::add)
        reply.accept("""{"status":"completed","output":[{"type":"reasoning","id":"r1","encrypted_content":"opaque","content":"private","summary":[{"type":"summary_text","text":"公开摘要"}]},{"type":"function_call","name":"guide","call_id":"q1","arguments":"{\"query\":\"test\"}"}]}""", false)
        assertEquals("opaque", reply.checked().continuation.first().str("encrypted_content"))
        assertNull(reply.continuation.first()["content"])
        assertEquals(listOf(Progress.Summary("公开摘要")), events)
    }

}
