package com.cpflogger.app.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

enum class Guidance(val label: String) { QUIET("安静"), MODERATE("适度"), ACTIVE("主动") }

data class Habit(val slot: MealSlot, val from: LocalTime, val until: LocalTime, val samples: Int, val matchingWeekdays: Int)

data class RoutineMeal(val meal: Meal, val days: Int, val latest: LocalDate)

internal fun List<FoodItem>.combination() = map { item ->
    item.ref?.food?.toString() ?: "${item.name.trim().lowercase()}:${item.base.specification}:${item.base.unit}:${item.base.cpf?.input()}"
}.distinct().sorted()

fun List<Day>.routineMeals(templates: List<LibraryItem>): List<RoutineMeal> {
    val known = templates.map { it.items.combination() }.toSet()
    return flatMap { day -> day.meals.map { day.date to it } }.groupBy { it.second.items.combination() }
        .mapNotNull { (key, entries) ->
            val days = entries.distinctBy { it.first }.size
            if (key.size < 2 || days < 3 || key in known) return@mapNotNull null
            val (date, meal) = entries.maxBy { it.first }
            RoutineMeal(meal, days, date)
        }.sortedWith(compareByDescending<RoutineMeal> { it.days }.thenByDescending { it.latest })
}

fun Day.pendingHabit(habits: List<Habit>, time: LocalTime, guidance: Guidance, learning: Boolean): Habit? {
    if (!learning || guidance == Guidance.QUIET) return null
    val main = setOf(MealSlot.BREAKFAST, MealSlot.BRUNCH, MealSlot.LUNCH, MealSlot.DINNER)
    return habits.filter { habit ->
        habit.slot in main && habit.samples >= 3 && slotState(habit.slot) == SlotState.UNKNOWN &&
            (habit.slot != MealSlot.BRUNCH || listOf(MealSlot.BREAKFAST, MealSlot.LUNCH).all { slotState(it) == SlotState.UNKNOWN }) &&
            (time.toSecondOfDay() - habit.until.toSecondOfDay()) in 1800..7200
    }.maxByOrNull { it.matchingWeekdays * 2 + it.samples }
}

fun List<Day>.habitsFor(date: LocalDate, enabled: Boolean, training: DayType? = null): List<Habit> {
    if (!enabled) return emptyList()
    val recent = filter { it.date < date && it.date >= date.minusDays(90) }
    return MealSlot.entries.mapNotNull outer@ { slot ->
        val observations = recent.mapNotNull { day ->
            val meal = day.meals.firstOrNull { it.slot == slot } ?: return@mapNotNull null
            val actual = meal.actualDate ?: day.date
            val age = ChronoUnit.DAYS.between(day.date, date)
            val weight = when {
                actual.dayOfWeek == date.dayOfWeek -> 5
                (actual.dayOfWeek.value >= 6) == (date.dayOfWeek.value >= 6) -> 2
                else -> 1
            } * (if (age <= 14) 3 else if (age <= 30) 2 else 1) * (if (training != null && day.dayType == training) 2 else 1)
            Triple(actual.dayOfWeek, meal.time, weight)
        }
        if (observations.size < 3) return@outer null
        val same = observations.filter { it.first == date.dayOfWeek }
        val sample = same.takeIf { it.size >= 3 } ?: observations
        val minutes = sample.flatMap { (_, time, weight) -> List(weight) { time.toSecondOfDay() / 60 } }.sorted()
        fun percentile(percent: Int) = LocalTime.ofSecondOfDay(minutes[(minutes.lastIndex * percent) / 100] * 60L)
        Habit(slot, percentile(20), percentile(80), sample.size, same.size)
    }
}
