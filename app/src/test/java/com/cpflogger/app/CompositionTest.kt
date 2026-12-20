package com.cpflogger.app

import com.cpflogger.app.domain.*
import com.cpflogger.app.data.*
import java.time.*
import java.math.BigDecimal
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CompositionTest {
    @get:Rule val temp = TemporaryFolder()
    private val date = LocalDate.parse("2026-12-20")
    private val time = LocalTime.parse("10:48")
    private val egg = FoodProfile("鸡蛋", listOf(Revision(ServingBase(parseMeal("0.5/6/5")!!.raw, unit = "个"), Instant.EPOCH)))
    private fun breakfast(): Meal {
        val noodle = FoodItem("牛肉面", ServingBase(parseMeal("60/10/15")!!.raw, unit = "袋"),
            delta = listOf(0, 0, -5).map(Int::toBigDecimal), reason = "半包油、未喝汤 -->\n---")
        val items = listOf(noodle, FoodItem.single(parseMeal("8/12/2 #素肉")!!), egg.item().copy(quantity = 2.toBigDecimal()))
        return Meal(Macros.ZERO, "牛肉面套餐", time, BigDecimal("1.20"), slot = MealSlot.BRUNCH).composed(items)
    }

    @Test fun combinationBackupAndIntake() {
        val source = Journal(temp.newFolder())
        source.commitFood(source.previewFood(null, egg))
        val meal = breakfast()
        val template = LibraryItem(food = meal.content(), items = meal.items)
        source.changeLibrary(null, template)
        val note = "\r\n---\r\n\n笔记  \r\n"
        val fish = Intake(FoodItem.single(parseMeal("0/0/1 #鱼油")!!), meal.at(date), meal.id)
        source.update(date) { it.put(meal).putIntake(fish).putIntake(fish).copy(note = note) }
        val target = Journal(temp.newFolder())
        repeat(2) { assertTrue(target.importMarkdownMap(source.exportAllMarkdownFiles()).conflicts.isEmpty()) }
        val saved = Journal(target.root).load(date)
        assertEquals(note, saved.note)
        assertEquals(3, saved.meals.single().items.size)
        assertEquals("69/34/22", saved.meals.single().raw.input())
        assertEquals("610", saved.meals.single().raw.kcal.display())
        assertEquals("732", saved.meals.single().adjusted.kcal.display())
        assertEquals("741", saved.total.kcal.display())
        assertEquals(SlotState.COMBINED, saved.slotState(MealSlot.BREAKFAST))
        assertEquals(SlotState.UNKNOWN, saved.slotState(MealSlot.DINNER))
        val onlySupplement = saved.removeMeal(meal.id)
        assertNull(onlySupplement.intakes.single().mealId)
        assertEquals("9", onlySupplement.total.kcal.display())
        assertEquals("610", target.library().single().serve(time, BigDecimal.ONE).adjusted.kcal.display())
        assertEquals(date.minusDays(1), date.atTime(1, 30).dietDate(LocalTime.of(3, 0)))
    }

    @Test fun selectiveCorrectionRechecksDependenciesAndPreservesSnapshots() {
        val journal = Journal(temp.newFolder())
        journal.commitFood(journal.previewFood(null, egg))
        val earlier = date.minusDays(1)
        listOf(earlier, date).forEach { day -> journal.update(day) { it.put(breakfast()) } }
        val corrected = egg.copy(revisions = egg.revisions + Revision(egg.current.base.copy(cpf = parseMeal("0.5/7/5")!!.raw)))
        val stale = journal.previewFood(egg, corrected)
        assertEquals(2, stale.impacts.size)
        journal.update(date) { it.put(it.meals.single().copy(training = TrainingTag.AFTER)) }
        assertThrows(IllegalArgumentException::class.java) { journal.commitFood(stale) }
        val preview = journal.previewFood(egg, corrected)
        val selection = setOf(preview.impacts.single { it.date == date }.selectionId)
        repeat(2) { journal.commitFood(preview, selection) }
        assertEquals("69/34/22", journal.load(earlier).meals.single().raw.input())
        assertEquals("69/36/22", journal.load(date).meals.single().raw.input())
        assertEquals(TrainingTag.AFTER, journal.load(date).meals.single().training)
        journal.commitFood(journal.previewFood(corrected, corrected.copy(archived = true)))
        assertTrue(journal.foods().isEmpty())
        assertNull(journal.load(date).meals.single().items.last().ref)
        assertEquals("69/36/22", journal.load(date).meals.single().raw.input())
    }

    @Test fun templateAndDiarySharingSnapshotCanBeCorrectedIndependently() {
        val journal = Journal(temp.newFolder())
        journal.commitFood(journal.previewFood(null, egg))
        val meal = breakfast()
        val template = LibraryItem(food = meal.content(), items = meal.items)
        journal.update(date) { it.put(meal) }
        journal.changeLibrary(null, template, date to meal)
        val change = egg.copy(revisions = egg.revisions + Revision(egg.current.base.copy(cpf = parseMeal("0.5/7/5")!!.raw)))
        val preview = journal.previewFood(egg, change)
        val selection = preview.impacts.single { it.date == null }.selectionId
        journal.commitFood(preview, setOf(selection))
        assertEquals("69/34/22", journal.load(date).meals.single().raw.input())
        assertEquals("69/36/22", journal.library().single().food.raw.input())
    }

    @Test fun conflictingFoodAndTemplateImportsKeepNewReferencesStable() {
        val source = Journal(temp.newFolder())
        val target = Journal(temp.newFolder())
        source.commitFood(source.previewFood(null, egg))
        val other = egg.copy(name = "另一个规格", revisions = listOf(egg.current.copy(base = egg.current.base.copy(cpf = parseMeal("1/7/6")!!.raw))))
        target.commitFood(target.previewFood(null, other))
        val meal = breakfast()
        val template = LibraryItem(food = meal.content(), items = meal.items)
        source.update(date) { it.put(meal) }
        source.changeLibrary(null, template, date to meal)
        target.changeLibrary(null, template.replace(parseMeal("1/2/3 #同编号模板")!!))
        repeat(2) { assertTrue(target.importMarkdownMap(source.exportAllMarkdownFiles()).conflicts.isEmpty()) }
        assertEquals(2, target.foods().size)
        assertEquals(2, target.library().size)
        val saved = target.load(date).meals.single()
        val id = target.foods().single { it.name == egg.name }.id
        assertNotEquals(egg.id, id)
        assertEquals(id, saved.items.last().ref?.food)
        assertEquals(id, target.library().single { it.id == saved.libraryId }.items.last().ref?.food)
        assertEquals("732", saved.adjusted.kcal.display())
    }

    @Test fun supplementLabelDoesNotTurnIntoFoodCoverageOrMeal() {
        val tablet = FoodItem("复合片", ServingBase(null, unit = "片", label = mapOf("维生素C" to "50 mg", "钙" to "80毫克", "铁" to "0mg", "锌" to "未知")))
        val intake = Intake(tablet, date.atTime(time).atZone(ZoneOffset.UTC))
        val day = DayMarkdown.decode(DayMarkdown.encode(Day(date).putIntake(intake).putIntake(intake)))
        assertTrue(day.meals.isEmpty())
        assertTrue(day.sources.isEmpty())
        assertEquals(mapOf("C" to 1, "钙" to 1), day.supplementSources)
        assertEquals("0", day.total.kcal.display())
        assertEquals(1, day.intakes.size)
        assertEquals(LocalDate.parse("2027-01-03"), weekEndingOn(LocalDate.parse("2026-12-31")))
    }

    @Test fun adjustingOneServingKeepsTemplateAndPreviousMealsIndependent() {
        val meal = breakfast()
        val template = LibraryItem(food = meal.content(), items = meal.items)
        val second = template.serve(time, BigDecimal.ONE)
        val changed = second.composed(second.items.map { if (it.ref?.food == egg.id) it.copy(quantity = 3.toBigDecimal()) else it })
        assertEquals("681", changed.raw.kcal.display())
        assertEquals("610", template.serve(time, BigDecimal.ONE).raw.kcal.display())
        assertEquals("610", meal.raw.kcal.display())
        assertTrue(meal.items.none { original -> changed.items.any { it.id == original.id } })
    }

    @Test fun overnightChartFollowsActualInstantsAndCountsSupplementOnce() {
        val evening = breakfast().copy(time = LocalTime.of(20, 0), slot = MealSlot.DINNER, zone = ZoneOffset.UTC)
        val late = breakfast().copy(time = LocalTime.of(1, 0), actualDate = date.plusDays(1), slot = MealSlot.NIGHT, zone = ZoneOffset.UTC)
        val oil = Intake(FoodItem.single(parseMeal("0/0/1 #鱼油")!!), late.at(date), late.id)
        val day = Day(date).put(late).put(evening).putIntake(oil).putIntake(oil)
        val points = DayMarkdown.decode(DayMarkdown.encode(day)).mealChartPoints()
        assertEquals(listOf(evening.id, late.id), points.map { it.meal.id })
        assertEquals(listOf("732", "1473"), points.map { it.cumulativeKcal.display() })
        assertEquals(0, day.total.kcal.compareTo(points.last().cumulativeKcal))
    }

    @Test fun splitPortionsDoNotMultiplyCoverage() {
        val base = ServingBase(parseMeal("30/5/5")!!.raw, 100.toBigDecimal(), "g", mapOf("袋" to 2.toBigDecimal()),
            extras = parseMealExtras("维源:A:0,C:3"))
        val whole = FoodItem("水果", base, 2.toBigDecimal(), "袋")
        val split = List(4) { whole.portion(BigDecimal("0.25")) }
        assertEquals(whole.cpf!!.input(), split.totalCpf().input())
        assertEquals(listOf(whole).coverage(), split.coverage())
        assertEquals(mapOf("A" to 0, "C" to 3), split.coverage())
        assertThrows(IllegalArgumentException::class.java) { whole.copy(unit = "ml") }
        assertThrows(IllegalArgumentException::class.java) { whole.copy(eaten = 2.toBigDecimal()) }
        assertThrows(IllegalArgumentException::class.java) { whole.copy(actual = Macros.ZERO, reason = "覆盖", ref = FoodRef(egg.id, UUID.randomUUID())) }
    }
}
