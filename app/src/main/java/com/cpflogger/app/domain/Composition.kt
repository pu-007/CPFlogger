package com.cpflogger.app.domain

import java.math.BigDecimal
import java.math.MathContext
import java.time.*
import java.util.UUID

enum class MealSlot(val label: String) {
    BREAKFAST("早餐"), BRUNCH("早午餐"), LUNCH("午餐"), TEA("下午茶"), DINNER("晚餐"), NIGHT("夜宵"), SNACK("加餐");

    companion object {
        fun suggest(time: LocalTime) = when (time.hour) {
            in 5..10 -> BREAKFAST
            in 11..13 -> LUNCH
            in 14..16 -> TEA
            in 17..20 -> DINNER
            else -> NIGHT
        }
    }
}

enum class SlotState { EATEN, COMBINED, SKIPPED, UNKNOWN }
enum class TrainingTag(val label: String) { NONE("无"), BEFORE("练前"), AFTER("练后") }
enum class Evidence(val label: String) { LABEL("已核对"), MANUAL("手填"), ESTIMATE("估算") }
enum class Packaging(val label: String) { UNKNOWN("未确定"), PACKED("有包装"), LOOSE("无包装") }

fun LocalDate.withWeekday() = "$this 周${"一二三四五六日"[dayOfWeek.value - 1]}"
fun LocalDateTime.dietDate(boundary: LocalTime) = toLocalDate().minusDays(if (toLocalTime() < boundary) 1 else 0)
fun LocalDate.actualDay(time: LocalTime, boundary: LocalTime) = if (time < boundary) plusDays(1) else this
fun MealSlot.coveredSlots() = if (this == MealSlot.BRUNCH) setOf(MealSlot.BREAKFAST, MealSlot.LUNCH) else setOf(this)

val portionUnits = setOf("份", "个", "袋", "包", "瓶", "盒", "杯", "碗", "根", "块", "片", "勺", "粒", "枚", "条", "只", "克", "毫升", "g", "ml")

data class ServingBase(
    val cpf: Macros?,
    val amount: BigDecimal = BigDecimal.ONE,
    val unit: String = "份",
    val conversions: Map<String, BigDecimal> = emptyMap(),
    val evidence: Evidence = Evidence.MANUAL,
    val extras: MealExtras = MealExtras.EMPTY,
    val label: Map<String, String> = emptyMap(),
    val specification: String = "",
) {
    init {
        require(unit in portionUnits && amount.signum() > 0) { "请检查基准量和单位" }
        require(conversions.all { (key, value) -> key in portionUnits && key != unit && value.signum() > 0 })
        require(extras.sources.all { it.key in foodSources && it.value in 0..3 })
        require(label.all { it.key.isNotBlank() && it.value.isNotBlank() })
        require(cpf != null || label.isNotEmpty()) { "请填写碳蛋脂或补剂标签成分" }
    }

    fun amountIn(target: String) = if (unit == target) amount else requireNotNull(conversions[target]) { "缺少 $unit 和 $target 的换算" }
}

data class FoodRef(val food: UUID, val revision: UUID)

data class FoodItem(
    val name: String,
    val base: ServingBase,
    val quantity: BigDecimal = base.amount,
    val unit: String = base.unit,
    val eaten: BigDecimal = BigDecimal.ONE,
    val delta: List<BigDecimal> = List(3) { BigDecimal.ZERO },
    val reason: String = "",
    val actual: Macros? = null,
    val ref: FoodRef? = null,
    val id: UUID = UUID.randomUUID(),
) {
    init {
        require(name.isNotBlank() && name.none(Char::isISOControl)) { "请填写食物名称" }
        require(quantity.signum() > 0 && eaten in BigDecimal.ZERO..BigDecimal.ONE) { "请检查数量和实吃比例" }
        require(delta.size == 3)
        if (actual != null) require(ref == null && delta.all { it.signum() == 0 }) { "直接改值请解除关联并清空调整" }
        if (delta.any { it.signum() != 0 } || actual != null) require(reason.isNotBlank()) { "请写下调整依据" }
        if (base.cpf == null) require(actual == null && delta.all { it.signum() == 0 })
    }

    val ratio = (quantity * eaten).divide(base.amountIn(unit), MathContext.DECIMAL128)
    val cpf = actual ?: base.cpf?.let { original ->
        Macros(original.grams.zip(delta) { value, change ->
            (value * quantity * eaten).divide(base.amountIn(unit), MathContext.DECIMAL128) + change
        })
    }

    fun portion(count: BigDecimal) = copy(id = UUID.randomUUID(), quantity = quantity * count,
        delta = delta.map { it * count }, actual = actual?.scale(count))

    companion object {
        fun single(parsed: Parsed, id: UUID = UUID.randomUUID()) = FoodItem(parsed.note.ifBlank { "未命名" },
            ServingBase(parsed.raw, extras = parsed.extras), id = id)
    }
}

data class Revision(val base: ServingBase, val since: Instant = Instant.now(), val id: UUID = UUID.randomUUID())

data class FoodProfile(
    val name: String,
    val revisions: List<Revision>,
    val supplement: Boolean = false,
    val brand: String = "",
    val packaging: Packaging = Packaging.UNKNOWN,
    val aliases: Set<String> = emptySet(),
    val id: UUID = UUID.randomUUID(),
    val archived: Boolean = false,
) {
    init {
        require(name.isNotBlank() && name.none(Char::isISOControl) && revisions.isNotEmpty())
        require(revisions.distinctBy { it.id }.size == revisions.size)
        require(supplement || revisions.all { it.base.cpf != null })
    }

    val current get() = revisions.last()
    fun at(moment: Instant) = revisions.asReversed().filter { it.since <= moment }.maxByOrNull { it.since }
    fun forMinute(moment: ZonedDateTime) = at(moment.withSecond(0).withNano(0).plusMinutes(1).toInstant().minusNanos(1))
    fun item(revision: Revision = current) = FoodItem(name, revision.base, ref = FoodRef(id, revision.id))
}

data class Intake(val item: FoodItem, val taken: ZonedDateTime, val mealId: UUID? = null, val id: UUID = UUID.randomUUID())

fun FoodProfile.labelDue(reminders: Map<UUID, String>, today: LocalDate): Boolean {
    if (archived || packaging != Packaging.PACKED || current.base.evidence == Evidence.LABEL) return false
    val choice = reminders[id] ?: return true
    return runCatching { LocalDate.parse(choice) <= today }.getOrDefault(false)
}

fun List<FoodItem>.totalCpf(): Macros {
    require(isNotEmpty() && distinctBy { it.id }.size == size) { "请检查食物明细" }
    return fold(Macros.ZERO) { sum, item -> sum + requireNotNull(item.cpf) { "${item.name} 缺少碳蛋脂" } }
}

fun Meal.composed(parts: List<FoodItem>, title: String = note) = copy(raw = parts.totalCpf(), items = parts, note = title,
    extras = if (parts.size == 1 && parts[0].ratio.compareTo(BigDecimal.ONE) == 0) parts.first().base.extras
    else MealExtras(ingredients = parts.joinToString("、") { it.name }, sources = parts.coverage()))

fun List<FoodItem>.coverage(): Map<String, Int> {
    val strengths = mutableMapOf<String, BigDecimal>()
    filter { it.ratio.signum() > 0 }.groupBy { it.ref?.food?.toString() ?: it.name.trim().lowercase() }.values.forEach { group ->
        group.flatMap { it.base.extras.sources.keys }.distinct().forEach { key ->
            val contribution = group.sumOf { (it.base.extras.sources[key] ?: 0).toBigDecimal() * it.ratio }
            strengths[key] = strengths.getOrDefault(key, BigDecimal.ZERO) + contribution.min(3.toBigDecimal())
        }
    }
    return strengths.mapValues { (_, value) -> when {
        value.signum() == 0 -> 0
        value < BigDecimal("1.5") -> 1
        value < BigDecimal("2.5") -> 2
        else -> 3
    } }
}

fun List<FoodItem>.assessDay(): Map<MealMetric, Int> = buildMap {
    val active = this@assessDay.filter { it.ratio.signum() > 0 }
    fun score(metric: MealMetric, contribution: (FoodItem) -> BigDecimal?) {
        val values = active.mapNotNull(contribution)
        if (values.isNotEmpty()) put(metric, values.reduce(BigDecimal::add).min(5.toBigDecimal()).setScale(0, java.math.RoundingMode.HALF_UP).toInt())
    }
    score(MealMetric.FIBER) { item ->
        val extras = item.base.extras
        (extras.fiberG?.times(BigDecimal("0.2")) ?: extras.scores[MealMetric.FIBER]?.toBigDecimal())?.times(item.ratio)
    }
    score(MealMetric.SALT) { item ->
        val extras = item.base.extras
        (extras.saltG ?: extras.sodiumMg?.times(BigDecimal("0.0025")) ?: extras.scores[MealMetric.SALT]?.toBigDecimal())?.times(item.ratio)
    }
    val proteins = active.mapNotNull { item -> item.base.extras.scores[MealMetric.AMINO]?.let { it to item.cpf!!.protein } }
    val grams = proteins.sumOf { it.second }
    if (grams.signum() > 0) put(MealMetric.AMINO, proteins.sumOf { it.first.toBigDecimal() * it.second }
        .divide(grams, 0, java.math.RoundingMode.HALF_UP).toInt())
}
