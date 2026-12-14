package com.cpflogger.app.domain

import java.math.BigDecimal
import java.math.MathContext

data class EnergyEstimate(
    val bmr: BigDecimal,
    val restMaintenance: BigDecimal,
    val trainingMaintenance: BigDecimal,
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
            return EnergyEstimate(bmr, rest, rest + lifting)
        }
    }
}

data class MealChartPoint(val meal: Meal, val cumulativeKcal: BigDecimal)

fun Day.mealChartPoints(): List<MealChartPoint> {
    var cumulative = BigDecimal.ZERO
    return meals.sortedWith(compareBy<Meal> { it.time }.thenBy { it.id.toString() }).map { meal ->
        cumulative += meal.adjusted.kcal
        MealChartPoint(meal, cumulative)
    }
}

fun nearestChartIndex(position: Float, width: Float, padding: Float, count: Int): Int {
    if (count <= 1) return 0
    val fraction = ((position - padding) / (width - padding * 2).coerceAtLeast(1f)).coerceIn(0f, 1f)
    return kotlin.math.round(fraction * (count - 1)).toInt()
}
