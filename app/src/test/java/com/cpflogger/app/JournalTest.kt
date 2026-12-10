package com.cpflogger.app

import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class JournalTest {
    @get:Rule val folder = TemporaryFolder()
    private val date = LocalDate.of(2026, 12, 10)
    private fun meal(text: String, time: String, factor: String): Meal {
        val parsed = parseMeal(text)!!
        return Meal(parsed.raw, parsed.note, LocalTime.parse(time), factor.toBigDecimal())
    }

    @Test fun publishedExampleSurvivesRestartAndUndo() {
        val journal = Journal(folder.root)
        assertNull(journal.load(date).target)
        assertTrue(folder.root.listFiles()!!.isEmpty())
        val breakfast = meal("63/36/16", "08:10", "1.00")
        val lunch = meal("60/30/10 #牛肉饭", "12:37", "1.20")
        val notes = "\r\n```\r\n---\r\n```\n\n下一顿  "
        val target = Target(2000.toBigDecimal(), parseMeal("5/3/2")!!.raw)
        journal.update(date) { it.copy(target = target, note = notes).put(breakfast).put(lunch).put(lunch) }
        val restored = Journal(folder.root).load(date)
        assertEquals("1080", restored.total.kcal.display(0))
        assertEquals("%54", percent(restored.total.kcal, restored.target?.kcal))
        assertEquals("15:8:7", restored.total.ratio)
        assertEquals("8:4:3", lunch.adjusted.ratio)
        assertEquals("占已吃 %50 · 占配额 %27", restored.portions(lunch))
        assertEquals(listOf("碳水 72 g · 占已吃 %53.3 · 占配额 %28.8", "蛋白质 36 g · 占已吃 %50 · 占配额 %24", "脂肪 12 g · 占已吃 %42.9 · 占配额 %27"), restored.details(lunch))
        val undone = journal.update(date) { it.copy(meals = it.meals.filterNot { m -> m.id == lunch.id }) }
        assertEquals("540", undone.total.kcal.display(0))
        assertEquals("占已吃 %100 · 占配额 %27", undone.portions(breakfast))
        assertEquals(notes, journal.load(date).note)
        assertEquals(target, journal.load(date.plusDays(1)).target)
        assertNull(journal.load(date.minusDays(1)).target)
    }

    @Test fun inputConsumesTheWholeLineAndPreservesLabels() {
        listOf("60/30", "60-80/30/10", "60g/120kcal/90kcal", "-1/2/3", "P60 C30 F10", "1e2/3/4", "1/2/3/4", "60///30/10").forEach { assertNull(it, parseMeal(it)) }
        assertEquals("半碗，2蛋", parseMeal("Carbs 60g, Protein 30g, Fat 10g ＃半碗，2蛋")?.note)
        assertEquals("0/2.5/10", parseMeal("碳水0克、蛋白质2.5 ／ 脂肪10")?.raw?.input())
        assertEquals("—", percent(0.toBigDecimal(), 0.toBigDecimal()))
        assertEquals("%0", percent(0.toBigDecimal(), 1.toBigDecimal()))
    }

    @Test fun damagedPageIsNeverReplaced() {
        val file = File(folder.root, "journal/2026/12/$date.md")
        file.parentFile!!.mkdirs(); file.writeText("原始内容")
        assertTrue(runCatching { Journal(folder.root).update(date) { it.copy(note = "new") } }.isFailure)
        assertEquals("原始内容", file.readText())
    }
}
