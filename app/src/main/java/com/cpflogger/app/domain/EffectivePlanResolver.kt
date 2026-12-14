package com.cpflogger.app.domain

import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP
import java.time.LocalDate

data class WeightGoalSuggestion(
    val newBody: BodyProfile,
    val dayType: DayType,
    val oldKcal: BigDecimal,
    val newKcal: BigDecimal,
    val diffKcal: BigDecimal,
    val proposedPlan: PlanEntry,
)

object EffectivePlanResolver {

    fun planEffectiveOn(plans: List<PlanEntry>, date: LocalDate): PlanEntry? =
        plans.asReversed().filter { !it.effectiveDate.isAfter(date) }
            .maxWithOrNull(compareBy<PlanEntry> { it.effectiveDate }.thenBy { it.createdAtEpochMs })

    fun measurementEffectiveOn(measurements: List<MeasurementEntry>, date: LocalDate): BodyProfile? =
        measurements.asReversed().filter { !it.date.isAfter(date) }
            .maxWithOrNull(MeasurementEntry.chronologicalOrder)
            ?.toBodyProfile()

    fun resolveBlankDay(
        date: LocalDate,
        plans: List<PlanEntry>,
        measurements: List<MeasurementEntry>,
        fallbackDay: Day? = null,
    ): Day {
        val plan = planEffectiveOn(plans, date)
        val body = measurementEffectiveOn(measurements, date)
        if (plan != null) {
            val dt = plan.defaultDayType
            return Day(
                date = date,
                target = plan.targetFor(dt),
                factor = plan.factorFor(plan.phase),
                phase = plan.phase,
                dayType = dt,
                body = body ?: BodyProfile(plan.heightCm, plan.weightKg, plan.effectiveDate),
                formulaVersion = plan.formulaVersion,
                isPersisted = false,
                energyEstimate = EnergyEstimate.from(plan),
            )
        }
        return Day(
            date = date,
            target = fallbackDay?.target,
            factor = fallbackDay?.factor ?: BigDecimal.ONE,
            phase = fallbackDay?.phase,
            dayType = if (fallbackDay?.dayType == DayType.NO_LIFT_DAILY) DayType.NO_LIFT_DAILY else DayType.REST,
            body = body ?: fallbackDay?.body,
            isPersisted = false,
        )
    }

    fun evaluateWeightUpdate(
        today: LocalDate,
        newHeightCm: BigDecimal,
        newWeightKg: BigDecimal,
        activePlan: PlanEntry?,
        currentDayType: DayType?,
    ): WeightGoalSuggestion? {
        if (activePlan == null || activePlan.targetMode != TargetMode.FORMULA_RECOMMENDED) return null
        val newBody = BodyProfile(newHeightCm, newWeightKg, today)
        val outcome = SongSongFormulaEngine.calculate(
            gender = activePlan.gender,
            age = activePlan.age,
            heightCm = newHeightCm,
            weightKg = newWeightKg,
            phase = activePlan.phase,
            hasLifting = activePlan.hasLifting,
            trainingLevel = activePlan.trainingLevel,
            weeklyCardioKcal = activePlan.weeklyCardioKcal,
            cuttingDeficitPercent = activePlan.cuttingDeficitPercent,
            bulkingSurplusPercent = activePlan.bulkingSurplusPercent,
            bmrMethod = activePlan.bmrMethod,
            leanMassKg = activePlan.leanMassKg,
        ) as? FormulaOutcome.Success ?: return null

        val dt = currentDayType ?: activePlan.defaultDayType
        val oldTarget = activePlan.targetFor(dt)
        val proposedPlan = activePlan.newRevision(today).copy(
            heightCm = newHeightCm,
            weightKg = newWeightKg,
            trainingTarget = outcome.trainingTarget,
            restTarget = outcome.restTarget,
            noLiftTarget = outcome.noLiftTarget,
        )
        val newTarget = proposedPlan.targetFor(dt)
        val oldRounded = oldTarget.kcal.setScale(0, HALF_UP)
        val newRounded = newTarget.kcal.setScale(0, HALF_UP)
        val diff = newRounded - oldRounded
        if (diff.signum() == 0) return null
        return WeightGoalSuggestion(
            newBody = newBody,
            dayType = dt,
            oldKcal = oldRounded,
            newKcal = newRounded,
            diffKcal = diff,
            proposedPlan = proposedPlan,
        )
    }
}
