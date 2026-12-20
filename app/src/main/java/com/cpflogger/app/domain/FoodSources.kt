package com.cpflogger.app.domain

import java.math.BigDecimal
import java.time.LocalTime
import java.util.UUID

val vitaminFoods = Vitamin.entries.associate { it.name to it.foodSources }
val mineralFoods = linkedMapOf(
    "钙" to "牛奶、酸奶、豆腐", "铁" to "瘦肉、贝类、豆类", "锌" to "贝类、瘦肉、坚果",
    "镁" to "坚果、全谷物、绿叶蔬菜", "钾" to "豆类、薯类、香蕉", "磷" to "奶、鱼、豆类",
    "碘" to "加碘盐、海产品", "硒" to "鱼、蛋、肉类", "铜" to "贝类、坚果、豆类", "锰" to "全谷物、坚果",
)
val foodSources = vitaminFoods + mineralFoods

fun parseSources(text: String, allowed: Set<String>): Map<String, Int> = buildMap {
    if (text in setOf("未知", "?", "无法判断")) return@buildMap
    for (pair in text.split(Regex("[,，、\\s]+"))) {
        val fields = pair.split(':', '：', '=')
        val name = fields.first().uppercase()
        require(fields.size == 2 && name in allowed && name !in this)
        if (fields[1] !in listOf("?", "未知")) put(name, fields[1].toInt().also { require(it in 0..3) })
    }
}

fun Map<String,Int>.inGroup(group: Map<String,String>) = filterKeys { it in group }
fun Map<String,Int>.covered() = values.count { it > 0 }
fun lowSources(days: List<Map<String,Int>>, minDays: Int): List<String> = foodSources.keys.mapNotNull { name ->
    val known = days.mapNotNull { it[name] }
    if (known.count { it < 2 } >= minDays && known.sum() * 2 < known.size * 3) name to known.average() else null
}.sortedBy { it.second }.map { it.first }

fun Parsed.portion(amount: BigDecimal): Parsed {
    require(amount.signum() > 0)
    if (amount.compareTo(BigDecimal.ONE) == 0) return this
    return copy(raw = raw.scale(amount), extras = extras.copy(
        fiberG = extras.fiberG?.times(amount), oilG = extras.oilG?.times(amount),
        saltG = extras.saltG?.times(amount), sodiumMg = extras.sodiumMg?.times(amount),
        ingredients = extras.ingredients.takeIf { it.isNotEmpty() }?.let { "${amount.stripTrailingZeros().toPlainString()}份（$it）" }.orEmpty(),
    ))
}
fun Parsed.toMeal(time: LocalTime, factor: BigDecimal) = Meal(raw, note, time, factor, extras = extras)
fun Parsed.input() = toMeal(LocalTime.NOON, BigDecimal.ONE).toEditableInput()
fun Meal.content() = Parsed(raw, note, extras)
fun Meal.sameRecord(other: Meal?) = other != null && id == other.id && time == other.time && zone == other.zone &&
    actualDate == other.actualDate && offset == other.offset && slot == other.slot && training == other.training && items == other.items &&
    factor.compareTo(other.factor) == 0 && isExactWeight == other.isExactWeight && libraryId == other.libraryId &&
    servings.compareTo(other.servings) == 0 && photos == other.photos && toEditableInput() == other.toEditableInput()
fun Meal.editContent(next: Parsed) = copy(raw = next.raw, note = next.note, extras = next.extras,
    items = if (raw.input() == next.raw.input() && extras == next.extras) items else listOf(FoodItem.single(next)),
    libraryId = null, servings = BigDecimal.ONE)

data class LibraryItem(val id: UUID = UUID.randomUUID(), val food: Parsed, val added: Long = System.currentTimeMillis(),
    val items: List<FoodItem> = listOf(FoodItem.single(food)), val aliases: Set<String> = emptySet()) {
    init { require(items.totalCpf().input() == food.raw.input()) }
    fun serve(time: LocalTime, factor: BigDecimal, count: BigDecimal = BigDecimal.ONE): Meal {
        require(count.signum() > 0)
        return food.toMeal(time, factor).composed(items.map { it.portion(count) }).copy(libraryId = id, servings = count)
    }

    fun replace(next: Parsed) = copy(food = next, items = listOf(FoodItem.single(next)))
}
