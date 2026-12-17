package com.cpflogger.app.domain

import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

data class WeeklyCardioReview(
    val plannedKcal: BigDecimal,
    val actualMinutes: Int,
    val actualKcal: BigDecimal?,
    val nextMinutes: Int?,
    val nextKcal: BigDecimal?,
) {
    init {
        require(plannedKcal.signum() >= 0 && actualMinutes in 0..10080)
        require(actualKcal == null || actualKcal.signum() >= 0)
        require(nextMinutes == null || nextMinutes in 0..10080)
        require(nextKcal == null || nextKcal.signum() >= 0)
    }
}

fun weekEndingOn(date: LocalDate): LocalDate = date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))

fun PlanEntry.withWeeklyCardio(kcal: BigDecimal, minutes: Int?, effectiveOn: LocalDate): PlanEntry {
    require(kcal.signum() >= 0 && (minutes == null || minutes in 0..10080))
    val revised = newRevision(effectiveOn).copy(weeklyCardioKcal = kcal, weeklyCardioMinutes = minutes)
    if (targetMode != TargetMode.FORMULA_RECOMMENDED) return revised
    val result = SongSongFormulaEngine.calculate(gender, age, heightCm, weightKg, phase, hasLifting,
        trainingLevel, kcal, cuttingDeficitPercent, bulkingSurplusPercent, bmrMethod, leanMassKg)
    require(result is FormulaOutcome.Success) {
        (result as? FormulaOutcome.QuotaConflict)?.message ?: "无法计算下周目标，请检查设置。"
    }
    return revised.copy(trainingTarget = result.trainingTarget, restTarget = result.restTarget, noLiftTarget = result.noLiftTarget)
}

fun recordingStreak(summaries: List<DaySummary>, date: LocalDate): Int {
    val recordedDates = summaries.filter { it.mealCount > 0 && !it.date.isAfter(date) }.map { it.date }.toSet()
    var cursor = if (date in recordedDates) date else date.minusDays(1)
    var count = 0
    while (cursor in recordedDates) {
        count++
        cursor = cursor.minusDays(1)
    }
    return count
}

data class RecordingWeek(val dates: List<LocalDate>, val recorded: Set<LocalDate>, val streak: Int)

fun recordingWeek(summaries: List<DaySummary>, selected: LocalDate, today: LocalDate): RecordingWeek {
    val monday = weekEndingOn(selected).minusDays(6)
    val dates = (0L..6L).map(monday::plusDays)
    val recorded = summaries.filter { it.mealCount > 0 && it.date in dates && it.date <= today }.map { it.date }.toSet()
    return RecordingWeek(dates, recorded, if (selected > today) 0 else recordingStreak(summaries, selected))
}
