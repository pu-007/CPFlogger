package com.cpflogger.app

import com.cpflogger.app.ai.*
import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.*

class HabitTest {
    @get:Rule val temp = TemporaryFolder()
    private val sunday = LocalDate.parse("2026-12-20")

    @Test fun weekendBrunchAndSkippedBreakfastSuppressNudges() {
        val meal = parseMeal("20/10/6 #面包")!!.toMeal(LocalTime.of(10,30), 1.toBigDecimal()).copy(slot = MealSlot.BRUNCH)
        val days = (1L..3L).map { Day(sunday.minusWeeks(it)).put(meal) }
        val habits = days.habitsFor(sunday, true)
        assertEquals(3, habits.single().matchingWeekdays)
        val today = Day(sunday)
        fun pending(day: Day, enabled: Boolean = true) = day.pendingHabit(habits, LocalTime.NOON, Guidance.ACTIVE, enabled)
        assertEquals(MealSlot.BRUNCH, pending(today)?.slot)
        assertNull(pending(today, false))
        assertNull(pending(today.put(meal)))
        assertNull(pending(today.copy(skipped = setOf(MealSlot.BREAKFAST))))
        assertNull(today.pendingHabit(habits, LocalTime.NOON, Guidance.QUIET, true))
        assertTrue(days.habitsFor(sunday, false).isEmpty())
    }

    @Test fun expiryForgetAndBoundaryAreIndependent() {
        val personal = PersonalFiles(temp.root)
        val expiry = Instant.now().plusSeconds(3600)
        personal.setTemporary("出差", expiry)
        assertTrue("出差" in personal.temporary(expiry.minusSeconds(1)))
        assertFalse("出差" in personal.temporary(expiry))
        val journal = Journal(temp.root)
        val meal = parseMeal("20/10/6 #面包")!!.toMeal(LocalTime.of(1,30), 1.toBigDecimal()).copy(actualDate = sunday)
        journal.update(sunday.minusDays(1)) { it.put(meal) }
        assertTrue("面包" in journal.patterns(sunday, 7))
        personal.ignore("面包", true)
        assertFalse("面包" in journal.patterns(sunday, 7))
        val prefs = UserPreferences(dayBoundary = LocalTime.of(3,0), guidance = Guidance.QUIET)
        journal.savePreferences(prefs)
        assertEquals(prefs, journal.loadPreferences())
        assertTrue(journal.load(sunday).meals.isEmpty())
        assertEquals(sunday, journal.load(sunday.minusDays(1)).meals.single().actualDate)
    }

    @Test fun memoryMetadataUndoAndLimitedConversationSurviveRestart() {
        val files = PersonalFiles(temp.root)
        val category = "忌口与限制"
        files.remember(category, listOf("不吃花生"), "主动记住")
        val used = Instant.now()
        files.markUsed(files.memory(),used)
        val saved = files.entries(category)
        assertEquals(used,saved.single().lastUsed)
        assertEquals("主动记住", saved.single().source)
        files.remember(category,emptyList())
        files.markUsed(mapOf(category to listOf("不吃花生")))
        assertTrue(files.entries(category).isEmpty())
        files.restore(category,emptyList(),saved)
        assertThrows(IllegalArgumentException::class.java) { files.restore(category,emptyList(),saved) }
        val chat = Chat(title = "仅一轮", turns = listOf(Turn(true,"查笔记",true),Turn(false,"私密引用",true),Turn(true,"普通对话")))
        files.save(chat)
        val reopened = PersonalFiles(temp.root)
        assertEquals(saved,reopened.entries(category))
        assertEquals(listOf(chat.turns.last()),reopened.chats().single().turns.permittedHistory())
    }

    @Test fun bothMemoryActionsUndoOnlyTheirOwnUnchangedWrite() {
        val fact = Proposal.Fact("忌口与限制", "不吃花生")
        for (source in listOf("主动记住", "助手确认")) {
            val files = PersonalFiles(temp.newFolder())
            files.remember(fact.category, listOf("不吃虾"))
            files.markUsed(files.memory())
            val before = files.entries(fact.category)
            val undo = requireNotNull(files.rememberFact(fact, source))
            val saved = files.entries(fact.category)
            assertEquals(source, saved.last().source)
            assertNull(files.rememberFact(fact.copy(value = " 不吃花生 "), "助手确认"))
            assertEquals(saved, files.entries(fact.category))
            undo()
            assertEquals(before, files.entries(fact.category))
            assertThrows(IllegalArgumentException::class.java) { undo() }
            val stale = requireNotNull(files.rememberFact(fact, source))
            val prior = files.entries(fact.category)
            files.remember(fact.category, listOf("不吃芝麻"))
            assertThrows(IllegalArgumentException::class.java) { stale() }
            assertThrows(IllegalArgumentException::class.java) { files.remember(fact.category, emptyList(), expected = prior) }
            assertEquals(listOf("不吃芝麻"), files.memory()[fact.category])
            val forgotten = requireNotNull(files.rememberFact(fact, source))
            files.remember(fact.category, emptyList())
            assertThrows(IllegalArgumentException::class.java) { forgotten() }
            assertTrue(files.entries(fact.category).isEmpty())
        }
    }

    @Test fun nextRequestExcludesExpiredForgottenAndInferredDetailsEvenAfterReopening() {
        val files = PersonalFiles(temp.root)
        val journal = Journal(temp.root)
        val state = AppUiState(selectedDate = sunday, day = Day(sunday))
        val options = AiOptions(enabled = true)
        fun context(config: AiOptions) = AssistantContext(journal, state, config, files, emptyList()) { emptyList() }
        val category = "饮食喜好"
        val original = Chat().withReply("请保存偏好", "记忆 饮食喜好 喜欢豆浆", emptyList(), false)
        files.remember(category, listOf("喜欢豆浆"))
        files.setTemporary("出差", Instant.now().plusSeconds(600))
        val first = context(options)
        val input = first.build("推荐下一餐", emptyList(), false).second
        assertTrue("喜欢豆浆" in input && "出差" in input && "天习惯" in input)
        val chat = original.withReply("推荐下一餐", "出差时可喝豆浆", first.used.values.toList(), false)
            .withReply("整理饮食库", "经常吃煎蛋", listOf(Citation("饮食库整理", "可收藏搭配：煎蛋")), false)
            .withReply("你好", "你好呀", emptyList(), false)
        files.save(chat)
        files.setTemporary("出差", Instant.EPOCH)
        files.remember(category, listOf("喜欢红茶"))
        val history = PersonalFiles(temp.root).chats().single().turns
        assertEquals(chat.turns.takeLast(2), history.permittedHistory(options))
        val learningOff = options.copy(patterns = false)
        val manual = options.copy(access = "仅手动引用")
        assertEquals(history.permittedHistory(options), history.permittedHistory(learningOff))
        assertTrue(history.permittedHistory(manual).isEmpty())
        val next = context(learningOff).build("推荐下一餐", emptyList(), false).second
        assertTrue("喜欢红茶" in next)
        assertFalse("出差" in next || "豆浆" in next || "天习惯" in next)
        assertFalse("红茶" in context(manual).build("推荐下一餐", emptyList(), false).second)
        assertTrue("仅在本机" in manual.memoryScope() && "仅在本机" in options.copy(enabled = false).memoryScope())
        assertTrue("按需读取" in learningOff.memoryScope())
        files.remember(category, emptyList())
        assertFalse("红茶" in context(options).build("推荐下一餐", emptyList(), false).second)
    }

    @Test fun repeatedCombinationRequiresMultipleDatesAndRespectsIgnoreAndExistingTemplates() {
        val journal = Journal(temp.root)
        val parts = listOf("1/6/5 #鸡蛋", "20/4/3 #吐司").map { FoodItem.single(parseMeal(it)!!) }
        val meal = Meal(parts.totalCpf(),"早餐", LocalTime.of(8,0), 1.toBigDecimal(), items = parts)
        fun suggestions(templates: List<LibraryItem> = emptyList()) = journal.habitDays(sunday,30,true).routineMeals(templates)
        repeat(3) { journal.update(sunday) { it.put(meal.copy(id=java.util.UUID.randomUUID())) } }
        assertTrue(suggestions().isEmpty())
        for (offset in 1L..2L) journal.update(sunday.minusDays(offset)) { it.put(meal) }
        assertEquals(3,suggestions().single().days)
        assertTrue(suggestions(listOf(LibraryItem(food = meal.content(),items = parts.reversed()))).isEmpty())
        PersonalFiles(temp.root).ignore("鸡蛋",true)
        assertTrue(suggestions().isEmpty())
        assertTrue(journal.habitDays(sunday,30,false).isEmpty())
    }

    @Test fun packagingPromptsAreScopedToOneUnverifiedPackAndCanBeDeferredOrForgotten() {
        val base = ServingBase(parseMeal("20/4/3")!!.raw)
        val bread = FoodProfile("吐司", listOf(Revision(base)), packaging = Packaging.PACKED)
        val files = PersonalFiles(temp.root)
        assertTrue(bread.labelDue(files.labelReminders(), sunday))
        assertFalse(bread.copy(packaging = Packaging.LOOSE).labelDue(emptyMap(), sunday))
        assertFalse(bread.copy(packaging = Packaging.UNKNOWN).labelDue(emptyMap(), sunday))
        assertFalse(bread.copy(revisions = listOf(Revision(base.copy(evidence = Evidence.LABEL)))).labelDue(emptyMap(), sunday))
        files.setLabelReminder(bread.id, sunday.plusDays(7).toString())
        assertFalse(bread.labelDue(files.labelReminders(), sunday.plusDays(6)))
        assertTrue(bread.labelDue(files.labelReminders(), sunday.plusDays(7)))
        files.setLabelReminder(bread.id, "没有包装")
        val restored = PersonalFiles(temp.root)
        assertFalse(bread.labelDue(restored.labelReminders(), sunday.plusYears(1)))
        assertTrue(bread.copy(id = java.util.UUID.randomUUID()).labelDue(restored.labelReminders(), sunday))
        restored.setLabelReminder(bread.id, null)
        assertTrue(bread.labelDue(files.labelReminders(), sunday))
    }

    @Test fun defaultPackFollowsOnlyTheChosenVersionAndRemapsOnImport() {
        val journal = Journal(temp.newFolder())
        val files = PersonalFiles(journal.root)
        val base = ServingBase(parseMeal("20/4/3")!!.raw, specification = "100 g")
        val small = FoodProfile("吐司", listOf(Revision(base, Instant.EPOCH)), packaging = Packaging.PACKED)
        val large = FoodProfile("吐司", listOf(Revision(base.copy(specification = "300 g"), Instant.EPOCH)), packaging = Packaging.PACKED)
        val foods = listOf(small, large)
        foods.forEach { journal.commitFood(journal.previewFood(null,it)) }
        files.choosePack(small, foods, true)
        files.choosePack(large, foods, true)
        files.setLabelReminder(large.id, "不再提醒")
        assertEquals(setOf(large.item().ref), files.defaultPacks())
        fun lookup(profiles: List<FoodProfile>, options: AiOptions = AiOptions()) = AssistantContext(journal,
            AppUiState(selectedDate = sunday, foods = profiles), options, files, emptyList()) { emptyList() }.lookup("match_food", "吐司")
        val matches = lookup(foods)
        assertTrue(matches.indexOf("默认规格") >= 0 && matches.indexOf("300 g") < matches.indexOf("100 g"))
        assertFalse("默认规格" in lookup(foods, AiOptions(access = "仅手动引用")))
        val updated = large.copy(revisions = large.revisions + Revision(base, Instant.parse("2026-12-01T00:00:00Z")))
        assertFalse("默认规格" in lookup(listOf(updated)))
        val other = Journal(temp.newFolder())
        other.commitFood(other.previewFood(null,large.copy(brand = "不同品牌")))
        val note = "- ${large.id} 不再提醒\r\n---\n"
        java.io.File(journal.root,"memory/label-reminders.md").appendText(note)
        repeat(2) { other.importMarkdownMap(journal.exportAllMarkdownFiles()) }
        val restored = PersonalFiles(other.root)
        val imported = other.foods().single { it.current.id == large.current.id && it.brand.isEmpty() }
        assertNotEquals(large.id, imported.id)
        assertEquals(setOf(imported.item().ref), restored.defaultPacks())
        assertEquals(mapOf(imported.id to "不再提醒"), restored.labelReminders())
        assertTrue(java.io.File(other.root,"memory/label-reminders.md").readText().endsWith(note))
        restored.choosePack(imported, other.foods(), false)
        assertTrue(restored.defaultPacks().isEmpty())
    }

    @Test fun damagedPackBackupRejectsTheWholeImportBeforeWriting() {
        val journal = Journal(temp.root)
        val files = PersonalFiles(temp.root)
        val food = java.util.UUID.randomUUID()
        files.setLabelReminder(food, "没有包装")
        val original = journal.exportAllMarkdownFiles()
        val badEntries = listOf(
            DEFAULT_PACKS to "# 默认规格\n- $food invalid\n---\n",
            LABEL_REMINDERS to "# 包装核对提醒\n- $food 明天\n---\n",
            LABEL_REMINDERS to "# 包装核对提醒\n- $food 没有包装\n- $food 不再提醒\n---\n",
            DEFAULT_PACKS to "# 默认规格\n"
        )
        badEntries.forEach { entry ->
            val incoming = linkedMapOf("memory/preferences.md" to "# 饮食喜好\n- 牛奶\n---\n", entry)
            assertTrue(runCatching { journal.importMarkdownMap(incoming) }.isFailure)
            assertEquals(original, journal.exportAllMarkdownFiles())
            assertEquals(mapOf(food to "没有包装"), files.labelReminders())
        }
    }

    @Test fun diagnosticsExcludeSummaryAndNonStreamingContent() {
        var time = 0L
        val timing = Timing { time }
        timing.accept(Progress.Headers("responses", 20))
        timing.accept(Progress.Summary("摘要"))
        timing.accept(Progress.Text("普通回复", false))
        assertNull(timing.firstMillis)
        time = 200_000_000
        timing.accept(Progress.Text("一"))
        assertEquals(200L, timing.firstMillis)
        time = 700_000_000
        timing.accept(Progress.Text("二三"))
        assertNull(timing.speed)
        timing.accept(Progress.Usage(3))
        assertEquals(4L, timing.speed)
        timing.accept(Progress.Headers("responses", 40))
        assertNull(timing.speed)
    }

    @Test fun diagnosticsMatchTheModelAndNeverAssumeAnIgnoredEffortWasSupported() {
        val service = Service(model = "sample", token = "test-only", effort = "深度")
        val probe = Probe("强度", "已确认深度", 250, "Responses", 100, 120, null, "high")
        val reports = decodeProbes("[${probe.encode()}]")
        assertEquals(probe, reports.single())
        assertNotEquals(service.probeKey(), service.copy(model = "other").probeKey())
        assertNotEquals(service.probeKey(), service.copy(protocol = "Chat").probeKey())
        assertEquals("深度", service.forTask("复盘", false, reports).effort)
        assertEquals("自动", service.forTask("复盘", false, listOf(probe.copy(confirmed = ""))).effort)
        assertEquals("自动", service.copy(protocol = "Chat").forTask("复盘", false, reports).effort)
        assertEquals("自动", service.copy(vision = "other").forTask("复盘", true, reports).effort)
    }
}
