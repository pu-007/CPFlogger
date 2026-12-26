package com.cpflogger.app

import com.cpflogger.app.ai.*
import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

class AssistantTest {
    @get:Rule val temp = TemporaryFolder()
    private val journal by lazy { Journal(temp.newFolder()) }
    private val memory by lazy { PersonalFiles(journal.root) }
    private val date = LocalDate.of(2026,12,19)
    private val original = parseMeal("60/30/10 #牛肉饭 | 食材:西兰花、米饭 维源:C:2 矿源:铁:1")!!
    private val meal = original.toMeal(LocalTime.NOON,"1.20".toBigDecimal())
    private val note = "\n秘密笔记\r\n---\n- 私人备注\n"
    private val skills by lazy {
        val folder = listOf(File("../skills/builtin"), File("skills/builtin")).first(File::isDirectory)
        folder.listFiles()!!.map { File(it,"SKILL.md") }.filter(File::isFile).map { it.readLines() }
    }
    private fun seed() {
        val target = Target.fromRatio(2000.toBigDecimal(),Macros(listOf(50,30,20).map(Int::toBigDecimal)))
        journal.update(date) { it.put(meal).copy(factor = meal.factor,target = target,note = note) }
        journal.update(date.minusDays(2)) { it.put(meal.copy(id = UUID.randomUUID())) }
        memory.remember("忌口与限制",listOf("不吃花生"))
    }
    private fun context(options: AiOptions = AiOptions()) = AssistantContext(journal,
        AppUiState(selectedDate = date, day = journal.load(date),summaries = journal.listDaySummaries(),library = journal.library(), foods = journal.foods()),
        options,memory,skills) { listOf(Citation("指南","章节 $it")) }

    @Test fun cardioIsIndependentOfPlanAndRoundTrips() {
        val estimate = EnergyEstimate(1400.toBigDecimal(),2100.toBigDecimal(),2400.toBigDecimal(),100.toBigDecimal())
        val before = journal.update(date) { it.copy(energyEstimate = estimate,meals = listOf(meal),note = note) }
        val walk = requireNotNull(CardioEntry.calculate("快走 68 20"))
        val run = requireNotNull(CardioEntry.calculate("慢跑 68 15"))
        assertEquals(86,walk.kcal)
        assertEquals(128,run.kcal)
        journal.update(date) { it.replaceCardio(null,walk).replaceCardio(null,run) }
        val loaded = journal.load(date)
        assertEquals(listOf(walk,run),loaded.cardio)
        assertEquals(2214.toBigDecimal(),loaded.actualBurn)
        val legacy = before.copy(energyEstimate = estimate.copy(plannedCardio = null))
        assertEquals("2000",legacy.actualBurn!!.display(0))
        assertEquals(legacy.actualBurn,legacy.copy(date = date.minusYears(1)).actualBurn)
        assertEquals(2514.toBigDecimal(),loaded.copy(dayType = DayType.TRAINING).actualBurn)
        assertEquals(before.target,loaded.target)
        assertEquals(note,loaded.note)
        assertTrue(journal.load(date.plusDays(1)).cardio.isEmpty())
        val summary = journal.listDaySummaries().first { it.date == date }
        assertEquals(2100.toBigDecimal(),summary.plannedMaintenance)
        assertEquals(2214.toBigDecimal(),summary.maintenanceKcal)
        journal.update(date) { it.replaceCardio(walk,walk.copy(kcal = 90)).replaceCardio(run,null) }
        assertEquals(2090.toBigDecimal(),journal.load(date).actualBurn)
    }

    @Test fun cardioToolValidatesWithoutWriting() {
        val assistant = context(AiOptions(access = "仅手动引用"))
        assertTrue(assistant.lookup("cardio","慢跑 68 15").contains("128 kcal"))
        assertTrue(journal.load(date).cardio.isEmpty())
        listOf("慢跑 -1 15","休闲骑行 68 1441","手表 -10","其他 68 20 0","快走 68 10 多余").forEach { assertNull(CardioEntry.calculate(it)) }
    }

    @Test fun onlyRelevantSkillsSelected() {
        assertEquals(15,skills.size)
        skills.forEach { lines ->
            assertTrue(lines.first().startsWith("# "))
            assertTrue(lines[1].split('|').all { it.isNotBlank() })
            val selected = matchingSkills(skills,lines[1].substringBefore('|'))
            assertTrue(lines.drop(2).joinToString("\n") in selected)
            assertTrue("## 操作流程" in lines && "## 示例与边界" in lines)
        }
        assertTrue(matchingSkills(skills,"你好").isEmpty())
        assertTrue("多角度" in context().build("",emptyList(),true).first)
    }

    @Test fun reviewPromptOmitsUnrelatedFormatsButPreservesRestrictions() {
        seed()
        val review = context().build("复盘本周", emptyList(), false)
        assertTrue("不吃花生" in review.second)
        assertTrue("记录 2 天" in review.second)
        assertFalse("修改 日期" in review.first)
        assertFalse("60/30/10 #菜名" in review.first)
        assertFalse("记餐和估餐使用 preview_meal" in review.first)
        assertTrue("修改 日期" in context().build("修改今天的餐次", emptyList(), false).first)
    }

    @Test fun disabledToolsGiveOnlyTextAdviceEvenForPhotosAndTwoMealRecommendations() {
        val question = "估算这餐，推荐健康版和放纵版，整理饮食库，记住我的喜好"
        val assistant = context(AiOptions(service = Service(tools = false)))
        val (instructions, input) = assistant.build(question, listOf(Citation("包装", "每包 60 克")), true)
        assertTrue("每包 60 克" in input)
        assertTrue("文字建议" in instructions && "手动操作" in instructions && "分清生重" in instructions)
        for (rule in cardTools.keys + listOf("match_food", "library_review", "range", "portion", "preview", "操作流程",
            "提出记忆", "修改 日期", "60/30/10", "框内只有一行", "候选独占一行")) {
            assertFalse(rule, rule in instructions)
        }
        val enabled = context().build(question, emptyList(), true).first
        assertTrue("preview_meal" in enabled && "library_review" in enabled && "修改 日期" in enabled)
    }

    @Test fun explicitOnlyNeverIncludesUnselectedPersonalData() {
        seed()
        val context = context(AiOptions(access = "仅手动引用"))
        val input = context.build("昨天推荐下一餐",listOf(Citation("文件","用户给的资料")),false).second
        assertTrue("用户给的资料" in input)
        for (value in listOf("花生","牛肉饭","秘密笔记")) assertFalse(value in input)
        for (tool in listOf("range","budget","patterns","menu","diary","coverage","meals")) {
            assertTrue(context.lookup(tool,"今天").contains("手动引用"))
        }
        assertTrue("章节 练后" in context.lookup("guide","练后"))
        assertTrue(context.used.values.none { it.records.isNotEmpty() })
    }

    @Test fun scopedQueriesRespectTimeAndKnownDays() {
        seed()
        journal.changeLibrary(null,LibraryItem(food = original))
        val context = context()
        val input = context.build("今天",emptyList(),false).second
        assertTrue("不吃花生" in input && "牛肉饭" in input && "秘密笔记" !in input)
        assertTrue("记录 2 天" in context.lookup("range","7d"))
        assertTrue("铁 偏少 2/2" in context.lookup("coverage","本周"))
        assertTrue("匹配 2 餐" in context.lookup("meals","7d 西兰花"))
        assertTrue("牛肉饭" in context.lookup("menu","西兰花"))
        assertTrue("1460" in context.lookup("budget","今天"))
        assertTrue("540" in context.lookup("estimate","60/30/10"))
        assertTrue(context.lookup("portion","0.5 60/30/10 #饭").startsWith("30/15/5"))
        assertTrue("扩展" in context.lookup("patterns","90"))
        assertTrue("已关闭" in context(AiOptions(patterns = false)).lookup("patterns","7"))
        assertTrue("2次" in context(AiOptions(access = "扩展分析")).lookup("patterns","90"))
        assertTrue("超出" in context.lookup("diary",date.minusDays(31).toString()))
        assertTrue("超出" in context.lookup("diary",date.plusDays(1).toString()))
        assertNull(rangeQuery("90d",date,false))
        assertNotNull(rangeQuery("90d",date,true))
        assertNull(rangeQuery("91d",date,true))
        assertNull(rangeQuery("2026-12-19/2026-12-18",date,true))
        assertEquals(date.minusDays(5)..date,rangeQuery("本周",date,false))
    }

    @Test fun repeatedReferencesDoNotReplaceMealsOrSpendTheBudgetTwice() {
        seed()
        val originalDay = journal.load(date).citation()
        val another = Citation(originalDay.label,"另一份同名资料")
        val tail = Citation("附件","末尾资料")
        val refs = listOf(originalDay,another,tail)
        val budget = refs.sumOf { it.content.length + it.label.length + 4 } + 4
        val assistant = context(AiOptions(access = "仅手动引用",limit = budget))
        val input = assistant.build("核对",listOf(originalDay,originalDay,another,tail),false).second
        assertEquals(3,assistant.used.size)
        assertEquals(refs.map { it.content },assistant.used.values.map { it.content })
        assistant.used.values.forEach { assertTrue("【${it.label}】\n${it.content}" in input) }
        assertTrue(journal.proposals("删除 $date ${meal.id}",date,assistant.used.values.toList()).single() is Proposal.Change)
    }

    @Test fun onlyActualVisibleMealsCanBeChanged() {
        seed()
        val day = journal.load(date)
        val command = "修改 $date ${meal.id} 30/15/5 #半份"
        val valid = day.citation()
        val forged = Citation("文件",valid.content,date)
        for (sources in listOf(listOf(forged),emptyList(),listOf(valid.limited(30)))) {
            assertTrue(journal.proposals(command,date,sources).isEmpty())
        }
        val context = context()
        context.build("修改",emptyList(),false)
        assertTrue("通过校验" in context.lookup("preview",command))
        assertEquals(day,journal.load(date))
        val change = journal.proposals(command,date,listOf(valid)).single() as Proposal.Change
        assertTrue(journal.proposals("$command\n$command",date,listOf(valid)).isEmpty())
        journal.applyChanges(listOf(change))
        val saved = journal.load(date)
        assertEquals(note,saved.note)
        assertEquals("270",saved.total.kcal.display())
        assertEquals(meal.id,saved.meals.single().id)
        assertTrue(journal.proposals(command,date,listOf(valid)).isEmpty())
        assertThrows(IllegalArgumentException::class.java) { journal.applyChanges(listOf(change)) }
    }

    @Test fun atomicBatchRejectsStaleAndMixedActions() {
        seed()
        val days = listOf(journal.load(date),journal.load(date.minusDays(2)))
        val text = days.joinToString("\n") { "删除 ${it.date} ${it.meals.single().id}" }
        val refs = days.map { it.citation() }
        val changes = journal.proposals(text,date,refs).filterIsInstance<Proposal.Change>()
        assertEquals(2,changes.size)
        assertTrue(journal.proposals("$text\n实测 170 60",date,refs).isEmpty())
        journal.update(days.last().date) { it.copy(meals = emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { journal.applyChanges(changes) }
        assertEquals(days.first(),journal.load(date))
        journal.applyChanges(changes.take(1))
        assertTrue(journal.load(date).meals.isEmpty())
    }

    @Test fun localPlanAndMemoryValidation() {
        fun proposals(text: String) = journal.proposals(text,date,emptyList())
        assertTrue(proposals("目标 2000 50 30 20").single() is Proposal.Goal)
        assertTrue(proposals("实测 172 64.5").single() is Proposal.Weight)
        assertTrue(proposals("记忆 饮食喜好 很喜欢面食").single() is Proposal.Fact)
        listOf("目标 2000 10 20 30","目标 0 50 30 20","实测 300 67","实测 170 60 abc","记忆 文件 test").forEach {
            assertTrue(proposals(it).isEmpty())
        }
    }

    @Test fun photoImportIsStableAndClearPreservesMeals() {
        val id = UUID.randomUUID()
        val source = temp.newFile().apply { writeText("compressed") }
        journal.update(date,mapOf(id to source)) { it.put(meal.copy(photos = listOf(id))).copy(note = note) }
        val other = Journal(temp.newFolder())
        val existing = File(other.root,"attachments/$id.jpg").apply { requireNotNull(parentFile).mkdirs(); writeText("original") }
        repeat(2) { assertTrue(other.importMarkdownMap(journal.exportAllMarkdownFiles(),mapOf(id to source)).conflicts.isEmpty()) }
        val newId = other.load(date).meals.single().photos.single()
        assertNotEquals(id,newId)
        assertEquals("original",existing.readText())
        assertEquals("compressed",File(other.root,"attachments/$newId.jpg").readText())
        other.clearPhotos()
        assertEquals(note,other.load(date).note)
        assertTrue(other.load(date).meals.single().photos.isEmpty())
        assertTrue(requireNotNull(existing.parentFile).listFiles()!!.isEmpty())
    }

    @Test fun conversationsAndMemoryKeepNotesAndSurviveImport() {
        val chat = Chat(title = "晚餐",turns = listOf(Turn(true,"第一行\n---\n## 助手"),Turn(false,"答案")))
        memory.save(chat)
        val chatFile = File(journal.root,"conversations/${chat.id}.md")
        chatFile.appendText(note)
        memory.save(chat)
        assertEquals(chat,memory.chats().single())
        assertTrue(chatFile.readText().endsWith(note))
        memory.remember("饮食喜好",listOf("米饭","米饭"))
        val prefs = File(journal.root,"memory/preferences.md")
        prefs.appendText(note)
        assertEquals(listOf("米饭"),memory.memory()["饮食喜好"])
        memory.remember("饮食喜好",listOf("面食"))
        assertTrue(prefs.readText().endsWith(note))
        val other = Journal(temp.newFolder())
        other.importMarkdownMap(journal.exportAllMarkdownFiles())
        assertEquals(memory.memory(),PersonalFiles(other.root).memory())
        assertEquals(chat,PersonalFiles(other.root).chats().single())
    }

    @Test fun endpointsAndErrorsDoNotExposeTokens() {
        listOf("https://example.org/v1","http://127.0.0.1:8000/v1","http://localhost/v1").forEach { assertTrue(Service(base = it).validEndpoint()) }
        listOf("http://example.org","https://user@example.org","https://example.org?token=a","file:///test").forEach { assertFalse(Service(base = it).validEndpoint()) }
        assertFalse("secret" in Service(token = "secret").toString())
        val hint = Exception("401 secret").requestHint()
        assertTrue("API Key" in hint && "secret" !in hint)
    }

    @Test fun shortcutModesAndSharePermissionsAreIndependent() {
        assertEquals(listOf("camera","record","chat","weight"),orderedRoutes(true,6,null))
        assertEquals(listOf("paste","record","stats"),orderedRoutes(false,6,null))
        assertEquals(listOf("stats","paste"),orderedRoutes(false,2,"stats,stats,camera,paste,weight"))
        assertTrue(orderedRoutes(true,6,"").isEmpty())
        assertTrue(orderedRoutes(true,0,null).isEmpty())
        assertFalse("library" in shortcutRoutes(false) + shortcutRoutes(true))
        assertTrue(allowedShare("image/jpeg",true,"content","photos"))
        assertTrue(allowedShare("application/markdown",true,"content","files"))
        assertFalse(allowedShare("text/plain",false,"content","files"))
        assertFalse(allowedShare("text/plain",true,"file","files"))
        assertFalse(allowedShare("application/zip",true,"content","files"))
    }
}
