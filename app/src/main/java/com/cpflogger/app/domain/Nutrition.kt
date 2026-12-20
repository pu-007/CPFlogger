package com.cpflogger.app.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode.HALF_UP
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.UUID

private val ENERGY_WEIGHTS = listOf(4, 4, 9).map(Int::toBigDecimal)
val NUTRIENT_LABELS = listOf("碳水", "蛋白质", "脂肪")
val NUTRIENT_SYMBOLS = listOf("●", "■", "▲")

fun BigDecimal.display(digits: Int = 1): String =
    setScale(digits, HALF_UP).stripTrailingZeros().toPlainString()

fun percent(value: BigDecimal, total: BigDecimal?): String =
    if (total == null || total.signum() <= 0) "—"
    else value.movePointRight(2).divide(total, 1, HALF_UP).display() + "%"

enum class Gender(val label: String) {
    MALE("男"),
    FEMALE("女"),
}

enum class Phase(val label: String) {
    CUTTING("减脂"),
    BULKING("增肌"),
}

enum class DayType(val label: String, val shortLabel: String) {
    TRAINING("力训日", "力训日"),
    REST("休息日", "休息日"),
    NO_LIFT_DAILY("日常无力训", "无力训"),
}

enum class TrainingLevel(val label: String) {
    BEGINNER("新手"),
    INTERMEDIATE("有基础"),
    ADVANCED("老手"),
}

enum class TargetMode(val label: String, val badge: String) {
    FORMULA_RECOMMENDED("公式推荐", "公式推荐"),
    MANUAL_RATIO("手填热量与比例", "手设"),
    MANUAL_PER_KG("手填每公斤配额", "手设 g/kg"),
}

enum class HistoryGroupMode(val label: String) {
    MONTH("按月"),
    WEEK("按周"),
    DAY("按日"),
}

data class Macros(val grams: List<BigDecimal>) {
    constructor(carbs: BigDecimal, protein: BigDecimal, fat: BigDecimal) :
        this(listOf(carbs, protein, fat))

    init {
        require(grams.size == 3 && grams.all { it.signum() >= 0 }) {
            "三项营养素克数必须为非负数"
        }
    }

    val carbs: BigDecimal get() = grams[0]
    val protein: BigDecimal get() = grams[1]
    val fat: BigDecimal get() = grams[2]
    val energy: List<BigDecimal> = grams.zip(ENERGY_WEIGHTS, BigDecimal::multiply)
    val kcal: BigDecimal = energy.reduce(BigDecimal::add)
    val ratio: String by lazy { energyRatio(energy) }

    fun shareDifference(index: Int, target: Target?): BigDecimal? {
        if (kcal.signum() == 0 || target == null) return null
        val ideal = target.quotas
        val difference = energy[index] * ideal.kcal - ideal.energy[index] * kcal
        return difference.movePointRight(2).divide(kcal * ideal.kcal, 1, HALF_UP)
    }

    fun scale(factor: BigDecimal): Macros = Macros(grams.map { it * factor })
    operator fun plus(other: Macros): Macros = Macros(grams.zip(other.grams, BigDecimal::add))
    fun input(): String = grams.joinToString("/") { it.stripTrailingZeros().toPlainString() }
    fun displaySlash(): String = grams.joinToString("/") { it.display() }

    companion object {
        val ZERO = Macros(List(3) { BigDecimal.ZERO })
    }
}

data class Target(
    val kcal: BigDecimal,
    val quotas: Macros,
    val mode: TargetMode = TargetMode.MANUAL_RATIO,
    val manualShares: Macros? = null,
) {
    init {
        require(kcal.signum() > 0 && quotas.grams.any { it.signum() > 0 }) {
            "目标热量与配额必须大于零"
        }
    }

    val quota: List<BigDecimal> get() = quotas.grams

    val energyShares: List<Int>
        get() = if (mode == TargetMode.MANUAL_RATIO && manualShares != null) {
            shares(manualShares.grams)
        } else {
            shares(quotas.energy)
        }

    val ratioDisplay: String get() = energyShares.joinToString(" / ") { "$it%" }.ifEmpty { "—" }

    companion object {
        fun fromRatio(
            kcal: BigDecimal,
            shares: Macros,
            mode: TargetMode = TargetMode.MANUAL_RATIO,
        ): Target {
            require(kcal.signum() > 0 && shares.grams.any { it.signum() > 0 })
            val shareSum = shares.grams.reduce(BigDecimal::add)
            val quotas = shares.grams.zip(ENERGY_WEIGHTS) { part, weight ->
                (kcal * part).divide(shareSum * weight, MathContext.DECIMAL128)
            }
            return Target(kcal, Macros(quotas), mode, shares)
        }

        fun fromQuotas(
            quotas: Macros,
            kcalOverride: BigDecimal? = null,
            mode: TargetMode = TargetMode.FORMULA_RECOMMENDED,
        ): Target {
            val totalKcal = kcalOverride ?: quotas.kcal
            return Target(totalKcal, quotas, mode, null)
        }
    }
}

data class BodyProfile(
    val heightCm: BigDecimal,
    val weightKg: BigDecimal,
    val measuredOn: LocalDate,
) {
    init {
        require(heightCm.signum() > 0 && weightKg.signum() > 0) {
            "身高与体重必须大于零"
        }
    }

    val bmi: BigDecimal by lazy {
        val meters = heightCm.movePointLeft(2)
        weightKg.divide(meters * meters, MathContext.DECIMAL128)
    }

    val bmiRangeLabel: String
        get() {
            val v = bmi.toDouble()
            return when {
                v < 18.5 -> "偏瘦 (<18.5)"
                v < 24.0 -> "正常 (18.5–24)"
                v < 28.0 -> "超重 (24–28)"
                else -> "偏高 (≥28)"
            }
        }
}

data class MeasurementEntry(
    val id: String = UUID.randomUUID().toString(),
    val date: LocalDate,
    val heightCm: BigDecimal,
    val weightKg: BigDecimal,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
) {
    companion object {
        val chronologicalOrder = compareBy<MeasurementEntry> { it.date }.thenBy { it.createdAtEpochMs }
    }

    fun toBodyProfile(): BodyProfile = BodyProfile(heightCm, weightKg, date)
}

enum class MealMetric(val label: String) {
    FIBER("膳食纤维"), SALT("盐"), AMINO("氨基酸");

    val inputKey get() = label + "评分"
}

enum class ScoreBand(val label: String) {
    LOW("偏少"), BALANCED("适中"), HIGH("偏多");

    companion object {
        fun of(score: Int): ScoreBand = when (score) {
            in 0..1 -> LOW
            in 2..3 -> BALANCED
            in 4..5 -> HIGH
            else -> error("评分须为 0 到 5")
        }
    }
}

data class MealExtras(
    val fiberG: BigDecimal? = null,
    val oilG: BigDecimal? = null,
    val saltG: BigDecimal? = null,
    val sodiumMg: BigDecimal? = null,
    val vitamins: String = "",
    val aminoAcids: String = "",
    val scores: Map<MealMetric, Int> = emptyMap(),
    val vitaminHints: Set<Vitamin>? = null,
    val ingredients: String = "",
    val sources: Map<String, Int> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = scores.isEmpty() && fiberG == null && oilG == null && saltG == null && sodiumMg == null &&
            vitamins.isBlank() && aminoAcids.isBlank() && vitaminHints == null && ingredients.isBlank() && sources.isEmpty()

    fun toInputSegment(): String {
        if (isEmpty) return ""
        val parts = buildList {
            if (ingredients.isNotBlank()) add("食材:$ingredients")
            listOf("维源" to vitaminFoods, "矿源" to mineralFoods).forEach { (label, group) ->
                val known = sources.inGroup(group)
                if (known.isNotEmpty()) add(label + ":" + known.entries.joinToString(",") { "${it.key}:${it.value}" })
            }
            scores.forEach { (metric, score) -> add("${metric.inputKey}:$score") }
            fiberG?.let { add("纤维:${it.stripTrailingZeros().toPlainString()}g") }
            oilG?.let { add("油:${it.stripTrailingZeros().toPlainString()}g") }
            saltG?.let { add("盐:${it.stripTrailingZeros().toPlainString()}g") }
            sodiumMg?.let { add("钠:${it.stripTrailingZeros().toPlainString()}mg") }
            if (vitamins.isNotBlank()) add("维:$vitamins")
            vitaminHints?.let { add("缺维:${it.vitaminCodes().ifEmpty { "无" }}") }
            if (aminoAcids.isNotBlank()) add("氨:$aminoAcids")
        }
        return parts.joinToString(" ")
    }


    companion object {
        val EMPTY = MealExtras()
    }
}

data class Meal(
    val raw: Macros,
    val note: String,
    val time: LocalTime,
    val factor: BigDecimal,
    val isExactWeight: Boolean = factor.compareTo(BigDecimal.ONE) == 0,
    val id: UUID = UUID.randomUUID(),
    val zone: ZoneId = ZoneId.systemDefault(),
    val extras: MealExtras = MealExtras.EMPTY,
    val libraryId: UUID? = null,
    val servings: BigDecimal = BigDecimal.ONE,
    val photos: List<UUID> = emptyList(),
    val items: List<FoodItem> = listOf(FoodItem.single(Parsed(raw, note, extras), UUID.nameUUIDFromBytes("$id:0".toByteArray()))),
    val actualDate: LocalDate? = null,
    val offset: ZoneOffset? = null,
    val slot: MealSlot = MealSlot.suggest(time),
    val training: TrainingTag = TrainingTag.NONE,
) {
    init {
        require(servings.signum() > 0)
        require(raw.input() == items.totalCpf().input()) { "餐次合计与明细不符" }
        require(factor.signum() > 0) { "修正系数必须大于零" }
    }

    val adjusted: Macros = raw.scale(factor)

    fun at(dietDate: LocalDate): ZonedDateTime = ZonedDateTime.ofLocal((actualDate ?: dietDate).atTime(time), zone, offset)

    fun toEditableInput(): String = buildString {
        append(raw.input())
        if (note.isNotBlank()) append(" #").append(note)
        val seg = extras.toInputSegment()
        if (seg.isNotBlank()) append(" | ").append(seg)
    }
}

data class Day(
    val date: LocalDate,
    val meals: List<Meal> = emptyList(),
    val note: String = "",
    val target: Target? = null,
    val factor: BigDecimal = BigDecimal.ONE,
    val phase: Phase? = null,
    val dayType: DayType? = null,
    val body: BodyProfile? = null,
    val formulaVersion: String = "songsong-1.0",
    val isPersisted: Boolean = false,
    val energyEstimate: EnergyEstimate? = null,
    val weeklyCardioReview: WeeklyCardioReview? = null,
    val cardio: List<CardioEntry> = emptyList(),
    val intakes: List<Intake> = emptyList(),
    val skipped: Set<MealSlot> = emptySet(),
) {
    init {
        require(meals.distinctBy { it.id }.size == meals.size && intakes.distinctBy { it.id }.size == intakes.size) { "记录编号重复" }
        require(intakes.all { intake -> intake.mealId == null || meals.any { it.id == intake.mealId } }) { "找不到随餐记录" }
        require(skipped.all { slotState(it) == SlotState.SKIPPED }) { "该时段已有餐次" }
    }

    fun slotState(slot: MealSlot) = when {
        meals.any { it.slot == slot } -> SlotState.EATEN
        slot in setOf(MealSlot.BREAKFAST, MealSlot.LUNCH) && meals.any { it.slot == MealSlot.BRUNCH } -> SlotState.COMBINED
        slot in skipped -> SlotState.SKIPPED
        else -> SlotState.UNKNOWN
    }

    fun removeMeal(id: UUID) = copy(meals = meals.filterNot { it.id == id },
        intakes = intakes.map { if (it.mealId == id) it.copy(mealId = null) else it })

    fun putIntake(value: Intake) = copy(intakes = intakes.filterNot { it.id == value.id } + value)

    val total: Macros = meals.fold(Macros.ZERO) { sum, meal -> sum + meal.adjusted } +
        intakes.fold(Macros.ZERO) { sum, intake -> sum + (intake.item.cpf ?: Macros.ZERO) }

    val foods by lazy { meals.flatMap { it.items } }
    val sources by lazy { foods.coverage() }
    val supplementSources by lazy {
        val parts = intakes.map { it.item }.filter { it.eaten.signum() > 0 }
        val result = parts.coverage().toMutableMap()
        parts.forEach { part ->
            part.base.label.forEach { (key, value) ->
                val nutrient = key.trim().removePrefix("维生素").removePrefix("维").uppercase()
                val quantity = Regex("^([0-9]+(?:\\.[0-9]+)?)\\s*(?:mg|μg|µg|ug|g|IU|毫克|微克)$", RegexOption.IGNORE_CASE)
                    .matchEntire(value.trim())?.groupValues?.get(1)?.toBigDecimalOrNull()
                if (nutrient in foodSources && quantity != null && quantity.signum() > 0) result.putIfAbsent(nutrient, 1)
            }
        }
        result.toMap()
    }
    val dailyScores by lazy { foods.assessDay() }

    fun put(meal: Meal): Day = copy(
        meals = (meals.filterNot { it.id == meal.id } + meal).sortedWith(
            compareBy<Meal> { it.at(date).toInstant() }.thenBy { it.id.toString() }
        )
    )

    fun portions(meal: Meal): String =
        "占配额 ${percent(meal.adjusted.kcal, target?.kcal)}"

    fun details(meal: Meal): List<String> = NUTRIENT_LABELS.mapIndexed { i, name ->
        val amount = meal.adjusted.grams[i]
        "$name ${amount.display()} g · 占配额 ${percent(amount, target?.quota?.get(i))}"
    }
}

data class DaySummary(
    val date: LocalDate,
    val mealCount: Int,
    val adjustedMacros: Macros,
    val targetKcal: BigDecimal?,
    val hasUserNote: Boolean,
    val hasMeasurement: Boolean,
    val measuredWeightKg: BigDecimal?,
    val phase: Phase?,
    val dayType: DayType?,
    val searchKeywords: String = "",
    val dailyScores: Map<MealMetric, Int> = emptyMap(),
    val maintenanceKcal: BigDecimal? = null,
    val plannedMaintenance: BigDecimal? = maintenanceKcal,
    val cardio: List<CardioEntry> = emptyList(),
    val sources: Map<String,Int> = emptyMap(),
    val links: List<UUID> = emptyList(),
    val supplementSources: Map<String, Int> = emptyMap(),
    val intakeCount: Int = 0,
)

data class PlanEntry(
    val id: String = UUID.randomUUID().toString(),
    val effectiveDate: LocalDate,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val gender: Gender = Gender.MALE,
    val age: Int = 26,
    val heightCm: BigDecimal = BigDecimal("170"),
    val weightKg: BigDecimal = BigDecimal("68.0"),
    val phase: Phase = Phase.CUTTING,
    val hasLifting: Boolean = true,
    val trainingLevel: TrainingLevel = TrainingLevel.INTERMEDIATE,
    val weeklyCardioKcal: BigDecimal = BigDecimal.ZERO,
    val weeklyCardioMinutes: Int? = null,
    val targetMode: TargetMode = TargetMode.FORMULA_RECOMMENDED,
    val cuttingDeficitPercent: BigDecimal = BigDecimal("20"),
    val bulkingSurplusPercent: BigDecimal = BigDecimal("5"),
    val cuttingFactor: BigDecimal = BigDecimal("1.20"),
    val bulkingFactor: BigDecimal = BigDecimal("1.20"),
    val cuttingFactorConfirmed: Boolean = true,
    val bulkingFactorConfirmed: Boolean = false,
    val trainingTarget: Target,
    val restTarget: Target,
    val noLiftTarget: Target,
    val manualRatioShares: Macros = Macros(BigDecimal("5"), BigDecimal("3"), BigDecimal("2")),
    val carbsPerKgTraining: BigDecimal = BigDecimal("2.5"),
    val carbsPerKgRest: BigDecimal = BigDecimal("1.9"),
    val proteinPerKg: BigDecimal = BigDecimal("1.5"),
    val manualFatGrams: BigDecimal = BigDecimal("60"),
    val formulaVersion: String = "songsong-1.0",
    val bmrMethod: BmrMethod = BmrMethod.MIFFLIN_ST_JEOR,
    val leanMassKg: BigDecimal? = null,
) {
    fun newRevision(date: LocalDate): PlanEntry = copy(
        id = UUID.randomUUID().toString(),
        effectiveDate = date,
        createdAtEpochMs = maxOf(System.currentTimeMillis(), createdAtEpochMs + 1),
    )

    val revisionKey get() = id to createdAtEpochMs

    val defaultDayType: DayType get() = if (hasLifting) DayType.REST else DayType.NO_LIFT_DAILY

    fun targetFor(dayType: DayType): Target = when {
        !hasLifting || dayType == DayType.NO_LIFT_DAILY -> noLiftTarget
        dayType == DayType.REST -> restTarget
        else -> trainingTarget
    }

    fun factorFor(p: Phase = phase): BigDecimal = when (p) {
        Phase.CUTTING -> cuttingFactor
        Phase.BULKING -> bulkingFactor
    }

    fun withTargetFor(dayType: DayType, newTarget: Target): PlanEntry = when {
        !hasLifting || dayType == DayType.NO_LIFT_DAILY -> copy(noLiftTarget = newTarget)
        dayType == DayType.REST -> copy(restTarget = newTarget)
        else -> copy(trainingTarget = newTarget)
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

data class UserPreferences(
    val reminderEnabled: Boolean = false,
    val reminderDayOfWeek: Int = 1,
    val reminderTime: LocalTime = LocalTime.of(8, 0),
    val historyGroupMode: HistoryGroupMode = HistoryGroupMode.MONTH,
    val lastReferencePath: String = "好人松松/README.md",
    val applyQuotaInReference: Boolean = true,
    val onboardingDismissed: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dayBoundary: LocalTime = LocalTime.MIDNIGHT,
    val guidance: Guidance = Guidance.MODERATE,
)

// Largest remainder rounding keeps a three-part energy bar at exactly 100%.
fun shares(values: List<BigDecimal>): List<Int> {
    val sum = values.reduce(BigDecimal::add)
    if (sum.signum() == 0) return emptyList()
    val scaled = values.map { it.movePointRight(2) }
    val parts = scaled.map { it.divideToIntegralValue(sum).toInt() }.toMutableList()
    values.indices.sortedByDescending { scaled[it].remainder(sum) }.take(100 - parts.sum()).forEach { parts[it]++ }
    return parts
}
fun energyRatio(values: List<BigDecimal>) = shares(values).joinToString(" / ") { "$it%" }.ifEmpty { "—" }
