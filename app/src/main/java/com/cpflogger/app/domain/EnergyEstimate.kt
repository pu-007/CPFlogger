package com.cpflogger.app.domain

import java.math.BigDecimal
import java.math.MathContext

data class EnergyEstimate(
    val bmr: BigDecimal,
    val restMaintenance: BigDecimal,
    val trainingMaintenance: BigDecimal,
    val plannedCardio: BigDecimal? = null,
) {
    fun maintenanceFor(dayType: DayType?): BigDecimal =
        if (dayType == DayType.TRAINING) trainingMaintenance else restMaintenance

    companion object {
        fun from(plan: PlanEntry): EnergyEstimate? {
            val bmr = runCatching {
                restingEnergy(plan.bmrMethod, plan.gender, plan.weightKg, plan.heightCm, plan.age, plan.leanMassKg)
            }.getOrNull() ?: return null
            val rest = bmr.divide(BigDecimal("0.7"), MathContext.DECIMAL128) +
                plan.weeklyCardioKcal.coerceAtLeast(BigDecimal.ZERO).divide(BigDecimal("7"), MathContext.DECIMAL128)
            val lifting = if (plan.hasLifting) SongSongFormulaEngine.liftingBurnKcal(plan.gender, plan.trainingLevel) else BigDecimal.ZERO
            return EnergyEstimate(bmr, rest, rest + lifting, plan.weeklyCardioKcal.coerceAtLeast(BigDecimal.ZERO).divide(BigDecimal("7"), MathContext.DECIMAL128))
        }
    }
}

data class MealChartPoint(val meal: Meal, val cumulativeKcal: BigDecimal)

fun Day.mealChartPoints(): List<MealChartPoint> {
    var cumulative = BigDecimal.ZERO
    val supplements = intakes.sortedBy { it.taken.toInstant() }
    var next = 0
    val ordered = meals.sortedWith(compareBy<Meal> { it.at(date).toInstant() }.thenBy { it.id.toString() })
    return ordered.map { meal ->
        val instant = meal.at(date).toInstant()
        while (next < supplements.size && supplements[next].taken.toInstant() <= instant) {
            cumulative += supplements[next++].item.cpf?.kcal ?: BigDecimal.ZERO
        }
        cumulative += meal.adjusted.kcal
        MealChartPoint(meal, cumulative)
    }
}

fun nearestChartIndex(position: Float, width: Float, padding: Float, count: Int): Int {
    if (count <= 1) return 0
    val fraction = ((position - padding) / (width - padding * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)
    return kotlin.math.round(fraction * (count - 1)).toInt()
}

/** A positive balance here means a deficit. Each comparison uses only its paired dates. */
data class IntakeStats(
    val days: Int,
    val meals: Int,
    val dailyMacros: Macros,
    val targetDays: Int,
    val targetCompletion: String?,
    val estimateDays: Int,
    val averageDeficit: BigDecimal?,
    val planDays: Int,
    val averagePlannedDeficit: BigDecimal?,
)

fun intakeStats(summaries: List<DaySummary>): IntakeStats? {
    val recorded = summaries.filter { it.mealCount > 0 }
    if (recorded.isEmpty()) return null
    val total = recorded.fold(Macros.ZERO) { sum, day -> sum + day.adjustedMacros }
    val targets = recorded.filter { it.targetKcal?.signum() == 1 }
    val estimates = recorded.filter { it.maintenanceKcal?.signum() == 1 }
    val plans = estimates.filter { it.targetKcal?.signum() == 1 }
    fun average(days: List<DaySummary>, value: (DaySummary) -> BigDecimal): BigDecimal? =
        if (days.isEmpty()) null else days.sumOf(value).divide(days.size.toBigDecimal(), MathContext.DECIMAL128)
    return IntakeStats(
        days = recorded.size,
        meals = recorded.sumOf { it.mealCount },
        dailyMacros = Macros(total.grams.map { it.divide(recorded.size.toBigDecimal(), MathContext.DECIMAL128) }),
        targetDays = targets.size,
        targetCompletion = if (targets.isEmpty()) null else percent(
            targets.sumOf { it.adjustedMacros.kcal }, targets.sumOf { requireNotNull(it.targetKcal) }),
        estimateDays = estimates.size,
        averageDeficit = average(estimates) { requireNotNull(it.maintenanceKcal) - it.adjustedMacros.kcal },
        planDays = plans.size,
        averagePlannedDeficit = average(plans) { requireNotNull(it.plannedMaintenance ?: it.maintenanceKcal) - requireNotNull(it.targetKcal) },
    )
}
