package com.cpflogger.app

import com.cpflogger.app.ai.*
import com.cpflogger.app.data.Journal
import com.cpflogger.app.domain.*
import com.sun.net.httpserver.HttpServer
import java.math.BigDecimal
import java.net.InetSocketAddress
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MealConversationTest {
    @get:Rule val temp = TemporaryFolder()
    private val ask = """{"questions":[{"questionId":"eggs","kind":"quantity","title":"吃了几个鸡蛋？","unit":"个","min":"0.5","max":"6"}]}"""
    private val preview = """{"name":"牛肉面套餐","slot":"brunch","time":"10:48","items":[{"name":"牛肉面","quantity":"1","unit":"袋","cpf":["60","10","15"],"delta":["0","0","-5"],"reason":"油包只放一半"},{"name":"素肉","quantity":"1","unit":"包","cpf":["8","12","2"]},{"name":"鸡蛋","quantity":"2","unit":"个","cpf":["0.5","6","5"]}]}"""

    private fun events(responses: Boolean, step: Int): String {
        val name = if (step == 0) "ask_choice" else "preview_meal"
        val arguments = JsonPrimitive(if (step == 0) ask else preview)
        val text = if (step == 1) "请确认数量" else "已按两个鸡蛋估算"
        val call = step % 2 == 0
        val payload = if (responses) {
            val item = if (call) """{"type":"function_call","call_id":"call$step","name":"$name","arguments":$arguments}"""
                else """{"type":"message","content":[{"type":"output_text","text":"$text"}]}"""
            val part = if (call) """{"type":"response.output_item.done","output_index":0,"item":$item}"""
                else """{"type":"response.output_text.delta","delta":"$text"}"""
            listOf(part, """{"type":"response.completed","response":{"status":"completed","output":[$item]}}""")
        } else {
            val delta = if (call) """{"tool_calls":[{"index":0,"id":"call$step","function":{"name":"$name","arguments":$arguments}}]}""" else """{"content":"$text"}"""
            listOf("""{"choices":[{"delta":$delta,"finish_reason":null}]}""", """{"choices":[{"delta":{},"finish_reason":"${if (call) "tool_calls" else "stop"}"}]}""", "[DONE]")
        }
        return payload.joinToString("") { "data: $it\r\n\r\n" }
    }

    @Test fun responsesQuestionAndConfirmation() = conversation(true)
    @Test fun chatQuestionAndConfirmation() = conversation(false)

    @Test fun onlyTheFirstSessionRemovesOrphanedDraftsAndNotSavedPhotos() {
        val cleanup = DraftCleanup()
        val draft = temp.newFile("unrelated.jpg")
        val name = "${java.util.UUID.randomUUID()}.jpg"
        val cached = temp.newFolder("meal-drafts").resolve(name).apply { writeText("draft") }
        val partial = cached.resolveSibling("$name.tmp").apply { writeText("partial") }
        val capture = temp.newFolder("camera").resolve(name).apply { writeText("capture") }
        val saved = temp.newFolder("attachments").resolve(name).apply { writeText("saved") }
        cleanup.onFirstSession(temp.root)
        assertFalse(cached.exists() || partial.exists() || capture.exists())
        assertTrue(draft.exists() && saved.exists())
        cached.writeText("new")
        cleanup.onFirstSession(temp.root)
        assertEquals("new", cached.readText())
    }

    @Test fun disabledToolsKeepReplyReadOnlyWithoutDisablingManualEntry() {
        val service = Service(tools = false)
        val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
        val reply = "普通说明\n20/10/6 #面包\n有氧 快走 68 20\n记忆 饮食喜好 喜欢面包"
        val chat = Chat().withReply("估餐", reply, emptyList(), false)
        assertEquals(reply, chat.turns.last().text)
        assertFalse(service.allowsProposal(cards))
        assertNotNull(parseMeal(reply.lines()[1]))
        assertTrue(service.copy(tools = true).allowsProposal(cards))
        cards.invoke("ask_choice", ask)
        assertFalse(service.copy(tools = true).allowsProposal(cards))
    }

    @Test fun reselectReplacesOnlyLastAnswerAndCannotReplayOldTurns() {
        val prompt = "估算这顿饭"
        val earlier = "补充回答：时段 早午餐"
        val replaced = "补充回答：鸡蛋 3个"
        val corrected = "补充回答：鸡蛋 2个"
        val request = QuestionContext(prompt).answer(earlier).answer(replaced)
        val revised = request.reselect().answer(corrected)
        assertEquals(listOf(prompt, earlier, corrected), revised.prompt.lines())
        assertEquals(listOf(prompt, earlier, replaced), revised.reselect().answer(replaced).prompt.lines())
        assertEquals(listOf(prompt, replaced), QuestionContext(prompt).answer(earlier).reselect().answer(replaced).prompt.lines())
        val first = QuestionContext(prompt)
        val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
        val refs = listOf(Citation("文件", "面包"))
        assertFalse(first.restrictHistory(cards, emptyList(), emptyList()))
        assertTrue(first.restrictHistory(cards, refs, emptyList()))
        assertTrue(first.restrictHistory(cards, emptyList(), listOf(java.util.UUID.randomUUID())))
        assertTrue(revised.restrictHistory(cards, emptyList(), emptyList()))
        cards.invoke("ask_choice", ask)
        assertTrue(first.restrictHistory(cards, emptyList(), emptyList()))
        val prior = Chat().withReply("你好", "早上好", emptyList(), false)
        val chat = prior.withReply(prompt, "附件提到面包，什么时段？", refs, first.restrictHistory(cards, refs, emptyList()))
            .withReply(earlier, "照片里还有鸡蛋，几个？", emptyList(), true)
            .withReply(replaced, "三个鸡蛋的估算", emptyList(), true)
            .withReply(corrected, "两个鸡蛋的估算", emptyList(), true)
        val files = PersonalFiles(temp.root)
        files.save(chat)
        assertEquals(prior.turns, files.chats().single().turns.permittedHistory())
        val context = AssistantContext(Journal(temp.root), AppUiState(), AiOptions(), files, emptyList()) { emptyList() }
        val input = context.build(revised.prompt, emptyList(), false).second
        assertTrue(earlier in input && corrected in input)
        assertFalse(replaced in input || "面包" in input || "照片" in input)
    }

    @Test fun aTemporaryAnswerCannotResurfaceInAnotherRequest() {
        val history = listOf(Turn(true, "仅这次出差"), Turn(false, "按出差安排推荐"), Turn(true, "早餐吃什么"), Turn(false, "鸡蛋"))
        assertEquals(history.takeLast(2), history.permittedHistory())
        assertTrue(history.take(2).permittedHistory().isEmpty())
    }

    @Test fun unconfirmedPhotosNeverCarryOverToAnotherMealOrLabel() {
        val first = listOf("早餐", "侧面照")
        assertEquals(first, candidatePhotos(first, true, true, false))
        assertTrue(candidatePhotos(first, false, true, false).isEmpty())
        assertTrue(candidatePhotos(first, true, true, true).isEmpty())
        assertTrue(candidatePhotos(first, true, false, false).isEmpty())
        assertEquals(listOf("午餐"), candidatePhotos(listOf("午餐", "午餐"), true, true, false))
    }

    private fun conversation(responses: Boolean) = runBlocking {
        val directory = temp.newFolder()
        val journal = Journal(directory)
        val date = LocalDate.parse("2026-12-20")
        val requests = CopyOnWriteArrayList<JsonObject>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val path = if (responses) "/v1/responses" else "/v1/chat/completions"
        server.createContext(path) { exchange ->
            val request = Json.parseToJsonElement(exchange.requestBody.bufferedReader().use { it.readText() }).jsonObject
            val bytes = events(responses, requests.size).toByteArray()
            requests += request
            exchange.responseHeaders.add("Content-Type", "text/event-stream; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val service = Service("http://127.0.0.1:${server.address.port}/v1", "synthetic", "sample", protocol = if (responses) "自动" else "Chat")
            val state = AppUiState(selectedDate = date, day = Day(date, factor = BigDecimal("1.20")))
            fun context() = AssistantContext(journal, state, AiOptions(service = service), PersonalFiles(directory), emptyList()) { emptyList() }
            val first = context()
            val input = "早午餐牛肉面、素肉和鸡蛋"
            val client = ModelClient(service)
            val reply = client.ask("测试", emptyList(), input, emptyList(), lookup = first::lookup)
            assertTrue(first.cards.questions.single().validAmount("2"))
            assertNull(first.cards.meal)
            assertEquals("请确认数量", reply)
            val second = context()
            val initial = QuestionContext(input)
            val corrected = initial.answer("三个鸡蛋").reselect().answer("改成两个鸡蛋")
            val chat = Chat().withReply(input, reply, emptyList(), initial.restrictHistory(first.cards, emptyList(), emptyList()))
                .withReply("三个鸡蛋", "已按三个估算", emptyList(), true)
            val output = client.ask("测试", chat.turns.permittedHistory(), corrected.prompt, emptyList(), lookup = second::lookup)
            assertEquals("已按两个鸡蛋估算", output)
            assertEquals(4, requests.size)
            val field = if (responses) "input" else "messages"
            assertTrue(requests[1].objects(field).last().toString().contains("询问卡已准备"))
            assertTrue(requests[2].objects(field).last().toString().contains("改成两个鸡蛋"))
            assertTrue(input in requests[2].toString())
            assertFalse("三个" in requests[2].toString() || reply in requests[2].toString())
            assertTrue(requests[3].objects(field).last().toString().contains("610 kcal"))
            assertFalse(journal.dayFile(date).exists())
            val meal = requireNotNull(second.cards.meal)
            assertEquals(LocalTime.of(10,48), meal.time)
            repeat(2) { journal.update(date) { it.put(meal) } }
            val saved = Journal(directory).load(date)
            assertEquals("732", saved.total.kcal.display())
            assertEquals(3, saved.meals.single().items.size)
        } finally { server.stop(0) }
    }
}
