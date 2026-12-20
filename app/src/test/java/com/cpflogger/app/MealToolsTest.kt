package com.cpflogger.app

import com.cpflogger.app.ai.*
import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import com.sun.net.httpserver.HttpServer
import java.math.BigDecimal
import java.net.InetSocketAddress
import java.time.*
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MealToolsTest {
    @get:Rule val temp = TemporaryFolder()
    private val date = LocalDate.parse("2026-12-20")
    private val egg = FoodProfile("鸡蛋", listOf(Revision(ServingBase(parseMeal("0.5/6/5")!!.raw, unit = "个"), Instant.EPOCH)))
    private val request = """{"name":"牛肉面套餐","slot":"brunch","time":"10:48","items":[{"name":"牛肉面","quantity":"1","unit":"袋","cpf":["60","10","15"],"delta":["0","0","-5"],"reason":"半包油"},{"name":"素肉","quantity":"1","unit":"包","cpf":["8","12","2"]},{"foodId":"${egg.id}","revisionId":"${egg.current.id}","quantity":"2","unit":"个","cpf":["999","999","999"]}]}"""

    @Test fun onlyThisRoundsVisibleVersionsCanBeUsedAndStarsSaveWithOneMeal() {
        val journal = Journal(temp.newFolder())
        journal.commitFood(journal.previewFood(null, egg))
        val state = AppUiState(selectedDate = date, day = Day(date, factor = BigDecimal("1.20")), foods = listOf(egg))
        fun context(options: AiOptions) = AssistantContext(journal, state, options, PersonalFiles(journal.root), emptyList()) { emptyList() }
        val manual = context(AiOptions(access = "仅手动引用"))
        assertTrue(manual.lookup("match_food", "鸡蛋").contains("手动引用"))
        assertTrue(manual.lookup("preview_meal", request).startsWith("未生成"))
        assertNull(manual.cards.meal)
        val disabled = context(AiOptions(service = Service(tools = false)))
        assertTrue(disabled.lookup("preview_meal", request).contains("已关闭"))
        val assistant = context(AiOptions())
        assertTrue(assistant.lookup("match_food", "鸡蛋").contains(egg.current.id.toString()))
        assistant.lookup("preview_meal", request.replace("\"quantity\":\"2\"", "\"quantity\":\"3\""))
        val first = requireNotNull(assistant.cards.meal)
        assistant.lookup("preview_meal", request)
        val meal = requireNotNull(assistant.cards.meal)
        assertEquals(first.id, meal.id)
        assertEquals("69/34/22", meal.raw.input())
        assertEquals("732", meal.adjusted.kcal.display())
        assertTrue(journal.load(date).meals.isEmpty())
        val star = meal.items.first().id
        val saved = journal.updateWithFavorites(date, emptyMap(), setOf(star)) { it.put(meal) }
        assertEquals(2, journal.foods().size)
        assertEquals(3, saved.meals.single().items.size)
        assertNull(saved.meals.single().items[1].ref)
        assertNotNull(saved.meals.single().items.first().ref)
        assertEquals(egg.id, saved.meals.single().items.last().ref?.food)
        val restored = Journal(temp.newFolder())
        repeat(2) { restored.importMarkdownMap(journal.exportAllMarkdownFiles()) }
        assertEquals("732", restored.load(date).total.kcal.display())
        assertEquals(2, restored.foods().size)
    }

    @Test fun clippedFoodAndTemplateCannotAuthorizeTools() {
        val journal = Journal(temp.newFolder())
        val template = LibraryItem(food = parseMeal("0.5/6/5 #水煮蛋")!!,items = listOf(egg.item()))
        val state = AppUiState(selectedDate = date,foods = listOf(egg),library = listOf(template))
        for (reference in listOf(egg.citation(),template.citation())) {
            val assistant = AssistantContext(journal,state,AiOptions(access = "仅手动引用",limit = 70),PersonalFiles(journal.root),emptyList()) { emptyList() }
            assistant.build("核对",listOf(reference),false)
            val shown = assistant.used.values.single()
            assertTrue(shown.content.endsWith("[截断]"))
            assertNull(shown.food)
            assertNull(shown.template)
            assertTrue(assistant.cards.citedProfiles.isEmpty())
            assertTrue(assistant.cards.templates.isEmpty())
            assertTrue(assistant.lookup("preview_meal",request).startsWith("未生成"))
        }
    }

    @Test fun lateCatchUpUsesSelectedSlotWhenServiceOmitsIt() {
        val cards = MealTools(LocalTime.of(22, 30), BigDecimal.ONE, selectedSlot = MealSlot.DINNER)
        cards.invoke("preview_meal", """{"name":"晚饭","items":[{"name":"吐司","quantity":"1","unit":"片","cpf":["20","3","1"]}]}""")
        assertEquals(MealSlot.DINNER, cards.meal?.slot)
    }

    @Test fun partialRowsHandleEscapedNamesAndNeverBecomeConfirmable() {
        val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
        val input = request.replace("牛肉面", "牛肉}面\\\"[新]")
        val partial = input.substringBefore("素肉")
        assertEquals("牛肉}面\"[新]", cards.completeRows(partial).single().name)
        assertEquals(2, cards.completeRows(input).size)
        assertNull(cards.meal)
    }

    @Test fun labelRequiresExplicitCurrentProfileAndDoesNotWriteUntilConfirmation() {
        val journal = Journal(temp.newFolder())
        val food = egg.copy(name = "包装面包", packaging = Packaging.PACKED)
        journal.commitFood(journal.previewFood(null, food))
        val state = AppUiState(selectedDate = date, day = Day(date), foods = listOf(food))
        val assistant = AssistantContext(journal, state, AiOptions(access = "仅手动引用"), PersonalFiles(journal.root), emptyList()) { emptyList() }
        val args = """{"foodId":"${food.id}","revisionId":"${food.current.id}","base":"100","unit":"g","specification":"净含量 200g","cpf":["52","8","6"],"conversions":[{"unit":"袋","amount":"0.5"}]}"""
        assistant.lookup("preview_label", args)
        assertNull(assistant.cards.label)
        assistant.build("核对包装", listOf(food.citation()), true)
        assistant.lookup("preview_label", args)
        val proposal = requireNotNull(assistant.cards.label)
        assertEquals(food, journal.foods().single())
        assertEquals("104/16/12", proposal.proposed.item().copy(quantity = BigDecimal.ONE, unit = "袋").cpf!!.input())
        journal.commitFood(journal.previewFood(proposal.original, proposal.proposed))
        assertEquals(2, journal.foods().single().revisions.size)
        assertTrue(journal.load(date).meals.isEmpty())
    }

    @Test fun labelRejectsQueriesPlainTextClippingAndPreviousRevisions() {
        val journal = Journal(temp.root)
        val old = egg.copy(packaging = Packaging.PACKED)
        val current = old.copy(revisions = old.revisions + Revision(old.current.base, Instant.EPOCH.plusSeconds(1)))
        val state = AppUiState(selectedDate = date, foods = listOf(current))
        fun context(vararg refs: Citation, limit: Int = 12000) = AssistantContext(journal, state, AiOptions(limit = limit),
            PersonalFiles(temp.root), emptyList()) { listOf(current.citation()) }.apply {
            build("整理饮食库，核对包装", refs.toList(), true)
        }
        val args = """{"foodId":"${current.id}","revisionId":"${current.current.id}","base":"1","unit":"个","specification":"60g","cpf":["1","6","5"]}"""
        val automatic = context()
        for (tool in listOf("match_food", "library_review", "guide")) {
            assertTrue(current.current.id.toString() in automatic.lookup(tool, current.name))
            assertTrue(automatic.lookup("preview_label", args).startsWith("未生成"))
        }
        val citation = current.citation()
        for (assistant in listOf(context(citation.copy(food = null)), context(citation, limit = 70), context(old.citation()))) {
            assertTrue(assistant.lookup("preview_label", args).startsWith("未生成"))
            assertNull(assistant.cards.label)
        }
        val explicit = context(citation)
        explicit.lookup("preview_label", args)
        assertEquals(current, explicit.cards.label?.original)
        assertTrue(explicit.lookup("preview_label", args.replace(current.current.id.toString(), old.current.id.toString())).startsWith("未生成"))
        assertNull(explicit.cards.label)
    }

    @Test fun libraryReviewCanOnlyProposeVisibleMetadataAndUndoRechecksTheEntireBatch() {
        val journal = Journal(temp.root)
        val second = egg.copy(name = "鸡蛋小份", id = UUID.randomUUID())
        val profiles = listOf(egg, second)
        profiles.forEach { journal.commitFood(journal.previewFood(null,it)) }
        val state = AppUiState(selectedDate = date, day = Day(date), foods = profiles)
        val assistant = AssistantContext(journal,state,AiOptions(),PersonalFiles(temp.root),emptyList()) { emptyList() }
        val args = profiles.joinToString(",", "{\"changes\":[", "]}") { food ->
            """{"foodId":"${food.id}","revisionId":"${food.current.id}","alias":"别名${food.name}","packaging":"loose"}"""
        }
        assertTrue("主动" in assistant.lookup("library_review",""))
        assertTrue(assistant.lookup("preview_metadata",args).startsWith("未生成"))
        assistant.build("整理饮食库", emptyList(),false)
        assistant.lookup("library_review","")
        assertTrue(assistant.lookup("preview_metadata",args.replace("alias","cpf")).startsWith("未生成"))
        assertTrue(assistant.lookup("preview_metadata",args.replace("loose","unknown")).startsWith("未生成"))
        assertTrue(assistant.lookup("preview_metadata",args.replace("\"changes\"", "\"confirmed\":true,\"changes\"")).startsWith("未生成"))
        assistant.lookup("preview_metadata",args)
        val changes = assistant.cards.changes
        assertEquals(2, changes.size)
        assertEquals(profiles,journal.foods())
        journal.reviseMetadata(changes)
        val reverse = changes.map { MetadataChange(it.after,it.before) }
        journal.reviseMetadata(reverse)
        assertEquals(profiles,journal.foods())
        journal.reviseMetadata(changes.takeLast(1))
        assertThrows(IllegalArgumentException::class.java) { journal.reviseMetadata(changes) }
        assertEquals(egg,journal.foods().first())
        assertThrows(IllegalArgumentException::class.java) { journal.reviseMetadata(listOf(MetadataChange(egg,egg.copy(archived=true)))) }
    }

    @Test fun reviewOnlyAuthorizesCompleteRowsWithinTheQueryAndBudget() {
        val journal = Journal(temp.root)
        val clipped = FoodProfile("鸡蛋小份", listOf(Revision(egg.current.base)))
        val outside = FoodProfile("鸭蛋", listOf(Revision(egg.current.base)))
        val state = AppUiState(selectedDate = date, foods = listOf(egg, clipped, outside))
        fun review(limit: Int) = AssistantContext(journal, state, AiOptions(limit = limit), PersonalFiles(temp.root), emptyList()) { emptyList() }.apply {
            build("整理饮食库", emptyList(), false)
            lookup("library_review", "鸡蛋")
        }
        fun change(food: FoodProfile) = """{"foodId":"${food.id}","revisionId":"${food.current.id}","alias":"${food.name}别名"}"""
        val full = review(12000)
        val budget = full.used.values.sumOf { it.label.length + it.content.length + 4 }
        val assistant = review(budget - 1)
        assertTrue(assistant.used.values.last().content.endsWith("[截断]"))
        assertTrue(assistant.used.values.none { outside.name in it.content })
        val first = change(egg)
        for (other in listOf(change(clipped), change(outside), first, change(egg.copy(revisions = clipped.revisions)))) {
            assistant.lookup("preview_metadata", """{"changes":[$first]}""")
            assertEquals(egg, assistant.cards.changes.single().before)
            assertTrue(assistant.lookup("preview_metadata", """{"changes":[$first,$other]}""").startsWith("未生成"))
            assertTrue(assistant.cards.changes.isEmpty())
        }
    }

    @Test fun reviewRoundTripRechecksOnlySelectedProfilesOnCommitAndUndo() = runBlocking {
        val journal = Journal(temp.root)
        val verified = FoodProfile("鸡蛋", listOf(Revision(egg.current.base.copy(evidence = Evidence.LABEL), Instant.EPOCH)),
            brand = "甲", packaging = Packaging.PACKED)
        val excluded = FoodProfile("鸡蛋", listOf(Revision(egg.current.base, Instant.EPOCH)), brand = "乙")
        val profiles = listOf(verified, egg, excluded)
        profiles.forEach { journal.commitFood(journal.previewFood(null, it)) }
        val yesterday = date.minusDays(1)
        val meal = parseMeal("0.5/6/5 #早餐")!!.toMeal(LocalTime.NOON, BigDecimal.ONE).composed(listOf(verified.item()))
        journal.update(yesterday) { it.put(meal).copy(note = "\n合成备注\n---\n") }
        val history = journal.dayFile(yesterday).readBytes()
        val args = profiles.joinToString(",", "{\"changes\":[", "]}") { food ->
            """{"foodId":"${food.id}","revisionId":"${food.current.id}","alias":"${food.brand}早餐蛋"}"""
        }
        fun call(name: String, arguments: String) =
            """{"output":[{"type":"function_call","call_id":"$name","name":"$name","arguments":${JsonPrimitive(arguments)}}]}"""
        val replies = listOf(call("library_review", """{"query":"鸡蛋"}"""), call("preview_metadata", args), """{"output_text":"请核对"}""")
        val requests = CopyOnWriteArrayList<JsonObject>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/v1/responses") { exchange ->
            val bytes = replies[requests.size].toByteArray()
            requests += Json.parseToJsonElement(exchange.requestBody.bufferedReader().use { it.readText() }).jsonObject
            exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        val service = Service("http://127.0.0.1:${server.address.port}/v1", "synthetic", "sample", stream = false)
        val state = AppUiState(selectedDate = date, foods = profiles)
        val assistant = AssistantContext(journal, state, AiOptions(service = service), PersonalFiles(temp.root), emptyList()) { emptyList() }
        val (instructions, input) = assistant.build("整理饮食库，补充鸡蛋别名", emptyList(), false)
        server.start()
        try {
            assertEquals("请核对", ModelClient(service).ask(instructions, emptyList(), input, emptyList(), lookup = assistant::lookup))
        } finally { server.stop(0) }
        val shown = requests[1].objects("input").last().str("output")
        assertTrue(profiles.all { it.citation().content in shown })
        assertTrue("已准备 3 项" in requests[2].objects("input").last().str("output"))
        assertEquals(profiles, journal.foods())
        val changes = assistant.cards.changes
        val selected = changes.filterNot { it.before.id == excluded.id }
        fun revise(food: FoodProfile): FoodProfile {
            val next = food.copy(revisions = food.revisions + Revision(food.current.base.copy(specification = "新规格")))
            journal.commitFood(journal.previewFood(food, next))
            return next
        }
        val newer = revise(excluded)
        assertThrows(IllegalArgumentException::class.java) { journal.reviseMetadata(changes) }
        assertEquals(listOf(verified, egg, newer), journal.foods())
        journal.reviseMetadata(selected)
        val saved = verified.copy(aliases = setOf("甲早餐蛋"))
        val second = egg.copy(aliases = setOf("早餐蛋"))
        assertEquals(listOf(saved, second, newer), Journal(temp.root).foods())
        val changed = revise(second)
        assertThrows(IllegalArgumentException::class.java) { journal.reviseMetadata(selected.map { MetadataChange(it.after, it.before) }) }
        assertEquals(listOf(saved, changed, newer), journal.foods())
        assertArrayEquals(history, journal.dayFile(yesterday).readBytes())
    }

    @Test fun mergingIdenticalSpecsKeepsActualValuesAndRejectsChangedDependencies() {
        val journal = Journal(temp.root)
        val target = egg.copy(id = UUID.randomUUID(), name = "蛋", revisions = listOf(Revision(egg.current.base)))
        listOf(egg,target).forEach { journal.commitFood(journal.previewFood(null,it)) }
        val parts = listOf(egg.item().copy(quantity = 2.toBigDecimal()))
        val template = LibraryItem(food = Parsed(parts.totalCpf(),"一份蛋",MealExtras.EMPTY),items = parts)
        journal.changeLibrary(null,template)
        val old = journal.update(date) { it.put(template.serve(LocalTime.NOON,BigDecimal.ONE)) }
        fun preview() = journal.previewFood(egg,egg.copy(archived = true),target)
        val stale = preview()
        journal.update(date) { it.put(old.meals.single().copy(time = LocalTime.MIDNIGHT)) }
        assertThrows(IllegalArgumentException::class.java) { journal.commitFood(stale) }
        journal.commitFood(preview())
        assertEquals(old.total.input(),journal.load(date).total.input())
        assertEquals(target.id,journal.library().single().items.single().ref!!.food)
        assertEquals(target.id,journal.load(date).foods.single().ref!!.food)
        assertTrue(egg.name in journal.foods().single().aliases)
    }

    @Test fun recipeChangeAtMinuteBoundaryCannotLeakIntoOldMeal() {
        val zone = ZoneOffset.UTC
        val version = Revision(egg.current.base.copy(cpf = parseMeal("1/6/5")!!.raw), date.atTime(10,48,15).toInstant(zone))
        val newer = egg.copy(revisions = egg.revisions + version)
        assertEquals(egg.current, newer.forMinute(date.atTime(10,47).atZone(zone)))
        assertEquals(version, newer.forMinute(date.atTime(10,48).atZone(zone)))
        val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
        cards.authorize(newer, newer.item(), date, zone)
        val updated = request.replace(egg.current.id.toString(), version.id.toString())
        cards.invoke("preview_meal", updated.replace("10:48", "10:47"))
        assertNull(cards.meal)
        cards.invoke("preview_meal", updated)
        assertNotNull(cards.meal)
    }

    @Test fun afterMidnightUsesTheActualSundayRevisionNotFridaysOrSaturdays() {
        val version = Revision(egg.current.base, date.atStartOfDay().toInstant(ZoneOffset.UTC))
        val food = egg.copy(revisions = egg.revisions + version)
        val saturday = date.minusDays(1)
        val cards = MealTools(LocalTime.of(1,30), BigDecimal.ONE, date = saturday, zone = ZoneOffset.UTC, boundary = LocalTime.of(3,0))
        assertEquals(version, cards.applicable(food))
        cards.authorize(food, food.item())
        val input = request.replace(egg.current.id.toString(), version.id.toString()).replace("10:48", "01:30")
        cards.invoke("preview_meal", input)
        assertEquals(date, cards.meal!!.actualDate)
        assertEquals(saturday, cards.meal!!.at(saturday).toLocalDateTime().dietDate(LocalTime.of(3,0)))
        cards.invoke("preview_meal", input.replace("01:30", "03:00"))
        assertNull(cards.meal)
    }

    @Test fun requiredQuestionCannotBeBypassedByAnotherToolCall() {
        val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
        cards.shown[FoodRef(egg.id, egg.current.id)] = egg.item()
        cards.invoke("ask_choice", """{"questionId":"eggs","kind":"quantity","title":"鸡蛋数量","unit":"个"}""")
        cards.invoke("preview_meal", request)
        assertNull(cards.meal)
        assertEquals("eggs", cards.questions.single().id)
    }

    @Test fun templateAliasOnlyAuthorizesVisiblePartsAndNeverChangesTheTemplate() {
        val journal = Journal(temp.root)
        val parts = listOf(egg.item().copy(quantity = 3.toBigDecimal()), FoodItem.single(parseMeal("8/12/2 #素肉")!!))
        val template = LibraryItem(food = Parsed(parts.totalCpf(), "周末早午餐", MealExtras.EMPTY), items = parts, aliases = setOf("老样子"))
        journal.commitFood(journal.previewFood(null, egg))
        journal.changeLibrary(null, template)
        val state = AppUiState(selectedDate = date, day = Day(date), library = journal.library(), foods = journal.foods())
        fun assistant(options: AiOptions) = AssistantContext(journal, state, options, PersonalFiles(temp.root), emptyList()) { emptyList() }
        val args = """{"name":"周末早午餐","templateId":"${template.id}","items":[{"templateItemId":"${parts.first().id}","quantity":"2","unit":"个"},{"templateItemId":"${parts.last().id}","quantity":"1","unit":"份"}]}"""
        val question = "老样子少一个蛋"
        val manual = assistant(AiOptions(access = "仅手动引用"))
        assertFalse(template.id.toString() in manual.build(question,emptyList(),false).second)
        assertTrue(manual.lookup("preview_meal",args).startsWith("未生成"))
        val auto = assistant(AiOptions())
        assertTrue(template.id.toString() in auto.build(question,emptyList(),false).second)
        auto.lookup("preview_meal",args)
        val meal = requireNotNull(auto.cards.meal)
        assertEquals("9/24/12",meal.raw.input())
        assertEquals(template.id,meal.libraryId)
        assertEquals(3.toBigDecimal(),journal.library().single().items.first().quantity)
        assertNotEquals(parts.first().id,meal.items.first().id)
        assertNull(auto.cards.run { invoke("preview_meal",args.replace(parts.first().id.toString(),UUID.randomUUID().toString())); this.meal })
    }

    @Test fun sixWidgetsValidateIdsUnitsRangesAndOptionalAnswers() {
        val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
        questionKinds.forEach { kind ->
            val data = """{"questionId":"test","kind":"$kind","title":"测试","unit":"个","optional":true,"options":[{"id":"one","label":"一份"}]}"""
            cards.invoke("ask_choice",data)
            val question = cards.questions.single()
            assertEquals(kind,question.kind)
            assertTrue(question.optional)
            if (kind == "quantity") assertFalse(question.validAmount("1.0001"))
            assertTrue(cards.invoke("ask_choice",data.replace("\"title\"","\"missing\"")).startsWith("未生成"))
        }
    }

    @Test fun invalidReplacementRemovesOldCandidateAndQuestionsNeverCreateMeals() {
        val cards = MealTools(LocalTime.NOON, BigDecimal.ONE)
        cards.shown[FoodRef(egg.id, egg.current.id)] = egg.item()
        for (invalid in listOf(request.replace("\"-5\"", "\"-50\""), request.replace("\"个\"", "\"ml\""), request.replace("\"8\"", "null"), request.replace(egg.id.toString(), UUID.randomUUID().toString()))) {
            cards.invoke("preview_meal", request)
            assertNotNull(cards.meal)
            assertTrue(cards.invoke("preview_meal", invalid).startsWith("未生成"))
            assertNull(cards.meal)
        }
        val ask = """{"questionId":"eggs","kind":"quantity","title":"几个蛋？","unit":"个","min":"0.5","max":"5"}"""
        cards.invoke("ask_choice", ask)
        assertTrue(cards.questions.single().validAmount("1.5"))
        assertFalse(cards.questions.single().validAmount("-1"))
        assertFalse(cards.questions.single().validAmount("5.1"))
        for (invalid in listOf(ask.replace("quantity", "script"), """{"questions":[$ask,$ask]}""", ask.replace("quantity", "single"))) {
            assertTrue(cards.invoke("ask_choice", invalid).startsWith("未生成"))
            assertTrue(cards.questions.isEmpty())
        }
    }
}
