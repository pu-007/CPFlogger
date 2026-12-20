package com.cpflogger.app

import com.cpflogger.app.domain.*
import com.cpflogger.app.data.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

class LibraryTest {
    @get:Rule val temp = TemporaryFolder()
    private val food = parseMeal("60/30/10 #牛肉饭 | 食材:米饭、牛肉 维源:A:0,B12:2,C:未知 矿源:钙:1,铁:3 纤维:3g")!!
    private val date = LocalDate.of(2026,12,12)
    @Test fun coverageAndRounding() {
        assertEquals(food, parseMeal(food.input()))
        assertNull(parseMeal("1/2/3 | 维源:B12:4"))
        assertNull(parseMeal("1/2/3 | 矿源:C:2"))
        assertEquals("34% / 33% / 33%", energyRatio(List(3) { 1.toBigDecimal() }))
        val day = Day(date, List(2) { food.toMeal(LocalTime.NOON, 1.toBigDecimal()) })
        assertEquals(mapOf("A" to 0,"B12" to 3,"钙" to 2,"铁" to 3), day.sources)
        assertEquals(listOf("A"), lowSources(listOf(day.sources,day.sources),2))
    }
    @Test fun crossDayUpdateAndUnlink() {
        val j = Journal(temp.newFolder())
        val item = LibraryItem(food = food)
        val meal = food.toMeal(LocalTime.NOON, "1.2".toBigDecimal()).copy(photos = listOf(UUID.randomUUID()))
        val note = "\n我的笔记\n---\n\n"
        j.update(date) { it.put(meal).copy(note = note) }
        j.changeLibrary(null,item,date to meal)
        val half = item.serve(LocalTime.MIDNIGHT, 1.toBigDecimal(), "0.5".toBigDecimal())
        val tomorrow = date.plusDays(1)
        j.update(tomorrow) { it.put(half).put(half.copy(id = UUID.randomUUID()).editContent(half.content())) }
        val other = Journal(temp.newFolder())
        other.importMarkdownMap(j.exportAllMarkdownFiles())
        val next = item.replace(parseMeal("80/30/10 #新版")!!)
        other.changeLibrary(item,next)
        assertEquals(note,other.load(date).note)
        val edited = other.load(date).meals.single()
        assertEquals(meal.id, edited.id)
        assertEquals(meal.photos, edited.photos)
        assertEquals("72", edited.adjusted.carbs.display())
        assertEquals("60",other.load(tomorrow).total.carbs.display())
        assertEquals("30/15/5",other.load(tomorrow).meals.single { it.id == half.id }.raw.input())
        assertEquals("80/30/10", other.library().single().serve(LocalTime.NOON, 1.toBigDecimal()).raw.input())
        other.changeLibrary(next,null)
        assertTrue(other.library().isEmpty())
        assertNull(other.load(date).meals.single().libraryId)
        assertEquals("60",other.load(tomorrow).total.carbs.display())
        val divergent = Journal(temp.newFolder())
        divergent.changeLibrary(null,next)
        repeat(2) { j.importMarkdownMap(divergent.exportAllMarkdownFiles()) }
        assertEquals(2,j.library().size)
    }
}
