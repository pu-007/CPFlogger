package com.cpflogger.app.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode.HALF_UP
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID

private val weights = listOf(4, 4, 9).map(Int::toBigDecimal)
val nutrients = listOf("碳水", "蛋白质", "脂肪")
fun BigDecimal.display(digits: Int = 1) = setScale(digits, HALF_UP).stripTrailingZeros().toPlainString()
fun percent(value: BigDecimal, total: BigDecimal?) = if (total == null || total.signum() == 0) "—"
    else "%" + value.movePointRight(2).divide(total, 1, HALF_UP).display()

data class Macros(val grams: List<BigDecimal>) {
    init { require(grams.size == 3 && grams.all { it.signum() >= 0 }) }
    val energy = grams.zip(weights, BigDecimal::multiply)
    val kcal = energy.reduce(BigDecimal::add)
    val ratio by lazy { energyRatio(energy) }
    fun scale(factor: BigDecimal) = Macros(grams.map { it * factor })
    operator fun plus(other: Macros) = Macros(grams.zip(other.grams, BigDecimal::add))
    fun input() = grams.joinToString("/") { it.toPlainString() }
}

data class Target(val kcal: BigDecimal, val shares: Macros) {
    init { require(kcal.signum() > 0 && shares.grams.any { it.signum() > 0 }) }
    val quota = shares.grams.zip(weights) { part, weight ->
        (kcal * part).divide(shares.grams.reduce(BigDecimal::add) * weight, MathContext.DECIMAL128)
    }
}

data class Meal(val raw: Macros, val note: String, val time: LocalTime, val factor: BigDecimal,
                val id: UUID = UUID.randomUUID(), val zone: ZoneId = ZoneId.systemDefault()) {
    init { require(factor.signum() > 0) }
    val adjusted = raw.scale(factor)
}

data class Day(val date: LocalDate, val meals: List<Meal> = emptyList(), val note: String = "",
               val target: Target? = null, val factor: BigDecimal = BigDecimal.ONE) {
    val total = meals.fold(Macros(List(3) { BigDecimal.ZERO })) { sum, meal -> sum + meal.adjusted }
    fun put(meal: Meal) = copy(meals = (meals.filterNot { it.id == meal.id } + meal).sortedBy { it.time })
    fun portions(meal: Meal) = "占已吃 ${percent(meal.adjusted.kcal, total.kcal)} · 占配额 ${percent(meal.adjusted.kcal, target?.kcal)}"
    fun details(meal: Meal) = nutrients.mapIndexed { i, name ->
        val amount = meal.adjusted.grams[i]
        "$name ${amount.display()} g · 占已吃 ${percent(amount, total.grams[i])} · 占配额 ${percent(amount, target?.quota?.get(i))}"
    }
}

// For sums up to 48 the permitted error in each numerator is at most 0.24.
// Thus rounding gives the only possible candidate for a given sum.
fun energyRatio(values: List<BigDecimal>): String {
    val sum = values.reduce(BigDecimal::add)
    if (sum.signum() == 0) return "—"
    val scale = values.maxOf { it.scale() }
    val integers = values.map { it.movePointRight(scale).toBigIntegerExact() }
    val gcd = integers.reduce { a, b -> a.gcd(b) }
    val exact = integers.map { it / gcd }
    val fallback = exact.joinToString(":")
    if (exact.max() <= 16.toBigInteger()) return fallback
    fun checked(parts: List<BigDecimal>): String? {
        val denom = parts.reduce(BigDecimal::add)
        val errors = values.indices.map { i -> (parts[i] * sum - values[i] * denom).abs() }
        if (values.indices.any { values[it].signum() != parts[it].signum() } || errors.max() * 200.toBigDecimal() > sum * denom) return null
        return (if (errors.max().signum() == 0) "" else "≈ ") + parts.joinToString(":") { it.display() }
    }
    for (n in 1..48) {
        val parts = values.map { (it * n.toBigDecimal()).divide(sum, 0, HALF_UP) }
        if (parts.max() <= 16.toBigDecimal() && parts.reduce(BigDecimal::add) == n.toBigDecimal()) checked(parts)?.let { return it }
    }
    for (n in 2..10) checked(values.map { (it * n.toBigDecimal()).divide(values.max(), 1, HALF_UP) })?.let { return it }
    return fallback
}
