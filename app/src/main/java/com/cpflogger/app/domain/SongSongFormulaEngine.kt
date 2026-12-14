package com.cpflogger.app.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode.HALF_UP

sealed interface FormulaOutcome {
    data class Success(
        val bmr: BigDecimal,
        val dailyNonExercise: BigDecimal,
        val liftingBurn: BigDecimal,
        val dailyCardio: BigDecimal,
        val trainingMaintenance: BigDecimal,
        val restMaintenance: BigDecimal,
        val trainingTarget: Target,
        val restTarget: Target,
        val noLiftTarget: Target,
        val requiresManualForNoLiftBulking: Boolean = false,
    ) : FormulaOutcome

    data class QuotaConflict(
        val message: String,
        val minRequiredKcal: BigDecimal,
    ) : FormulaOutcome
}

object SongSongFormulaEngine {
    private val MC = MathContext.DECIMAL128
    private val FOUR = BigDecimal("4")
    private val NINE = BigDecimal("9")
    private val SEVEN = BigDecimal("7")
    private val HUNDRED = BigDecimal("100")
    private val POINT_SEVEN = BigDecimal("0.7")

    fun computeBmr(
        gender: Gender,
        weightKg: BigDecimal,
        heightCm: BigDecimal,
        age: Int,
    ): BigDecimal {
        val genderConst = if (gender == Gender.MALE) BigDecimal("5") else BigDecimal("-161")
        return BigDecimal("9.99") * weightKg +
            BigDecimal("6.25") * heightCm -
            BigDecimal("4.92") * age.toBigDecimal() +
            genderConst
    }

    fun liftingBurnKcal(gender: Gender, level: TrainingLevel): BigDecimal = when (gender) {
        Gender.MALE -> when (level) {
            TrainingLevel.BEGINNER -> BigDecimal("150")
            TrainingLevel.INTERMEDIATE -> BigDecimal("200")
            TrainingLevel.ADVANCED -> BigDecimal("250")
        }
        Gender.FEMALE -> when (level) {
            TrainingLevel.BEGINNER -> BigDecimal("100")
            TrainingLevel.INTERMEDIATE -> BigDecimal("150")
            TrainingLevel.ADVANCED -> BigDecimal("200")
        }
    }

    fun defaultFatGrams(phase: Phase, gender: Gender, weightKg: BigDecimal): BigDecimal = when (phase) {
        Phase.CUTTING -> when (gender) {
            Gender.FEMALE -> BigDecimal("50")
            Gender.MALE -> if (weightKg >= BigDecimal("120")) BigDecimal("70") else BigDecimal("60")
        }
        Phase.BULKING -> when (gender) {
            Gender.FEMALE -> BigDecimal("70")
            Gender.MALE -> BigDecimal("80")
        }
    }

    fun splitDayQuotas(
        phase: Phase,
        gender: Gender,
        weightKg: BigDecimal,
        hasLifting: Boolean,
        trainingKcal: BigDecimal,
        restKcal: BigDecimal,
        noLiftKcal: BigDecimal = restKcal,
    ): Result<Triple<Target, Target, Target>> {
        val fatG = defaultFatGrams(phase, gender, weightKg)
        val fatKcal = fatG * NINE
        val carbShare = when {
            phase == Phase.BULKING -> BigDecimal("0.70")
            hasLifting -> BigDecimal("0.64")
            else -> BigDecimal("0.68")
        }
        val proteinShare = BigDecimal.ONE - carbShare

        val trainRem = trainingKcal - fatKcal
        if (trainRem.signum() <= 0) {
            return Result.failure(
                IllegalArgumentException(
                    "目标不足以分配当前方案的 ${fatG.display()}g 脂肪（${fatKcal.display(0)} kcal），请提高目标或使用手动比例。"
                )
            )
        }
        val trainCarbs = (trainRem * carbShare).divide(FOUR, MC)
        val trainProtein = (trainRem * proteinShare).divide(FOUR, MC)
        val trainTarget = Target.fromQuotas(
            Macros(trainCarbs, trainProtein, fatG),
            kcalOverride = trainingKcal,
            mode = TargetMode.FORMULA_RECOMMENDED,
        )

        val restRem = restKcal - fatKcal - (trainProtein * FOUR)
        if (restRem.signum() < 0) {
            val minNeeded = (fatKcal + trainProtein * FOUR).setScale(0, HALF_UP)
            return Result.failure(
                IllegalArgumentException(
                    "休息日热量（${restKcal.display(0)} kcal）不够装下固定蛋白与脂肪（需至少 ${minNeeded.toPlainString()} kcal），调高一点或改手动比例吧。"
                )
            )
        }
        val restCarbs = restRem.divide(FOUR, MC)
        val restTarget = Target.fromQuotas(
            Macros(restCarbs, trainProtein, fatG),
            kcalOverride = restKcal,
            mode = TargetMode.FORMULA_RECOMMENDED,
        )

        val noLiftRem = noLiftKcal - fatKcal
        if (noLiftRem.signum() <= 0) {
            return Result.failure(
                IllegalArgumentException(
                    "目标不足以分配当前方案的 ${fatG.display()}g 脂肪（${fatKcal.display(0)} kcal），请提高目标或使用手动比例。"
                )
            )
        }
        val noLiftCarbShare = if (phase == Phase.CUTTING) BigDecimal("0.68") else BigDecimal("0.70")
        val noLiftProtShare = BigDecimal.ONE - noLiftCarbShare
        val noLiftTarget = Target.fromQuotas(
            Macros(
                (noLiftRem * noLiftCarbShare).divide(FOUR, MC),
                (noLiftRem * noLiftProtShare).divide(FOUR, MC),
                fatG,
            ),
            kcalOverride = noLiftKcal,
            mode = TargetMode.FORMULA_RECOMMENDED,
        )

        return Result.success(Triple(trainTarget, restTarget, noLiftTarget))
    }

    fun calculate(
        gender: Gender,
        age: Int,
        heightCm: BigDecimal,
        weightKg: BigDecimal,
        phase: Phase,
        hasLifting: Boolean,
        trainingLevel: TrainingLevel,
        weeklyCardioKcal: BigDecimal,
        cuttingDeficitPercent: BigDecimal = BigDecimal("20"),
        bulkingSurplusPercent: BigDecimal = BigDecimal("5"),
        bmrMethod: BmrMethod = BmrMethod.MIFFLIN_ST_JEOR,
        leanMassKg: BigDecimal? = null,
    ): FormulaOutcome {
        require(age in 10..100 && heightCm.signum() > 0 && weightKg.signum() > 0)
        if (cuttingDeficitPercent < BigDecimal.ZERO || cuttingDeficitPercent >= HUNDRED || bulkingSurplusPercent < BigDecimal.ZERO) {
            return FormulaOutcome.QuotaConflict("缺口请填 0 到 100 之间的百分比，盈余不能为负数。", BigDecimal("1000"))
        }
        val bmr = runCatching { restingEnergy(bmrMethod, gender, weightKg, heightCm, age, leanMassKg) }
            .getOrElse { return FormulaOutcome.QuotaConflict(it.message ?: "请检查身体资料。", BigDecimal.ZERO) }
        val dailyNonEx = bmr.divide(POINT_SEVEN, MC)
        val liftBurn = if (hasLifting) liftingBurnKcal(gender, trainingLevel) else BigDecimal.ZERO
        val dailyCardio = weeklyCardioKcal.coerceAtLeast(BigDecimal.ZERO).divide(SEVEN, MC)

        val trainMaint = dailyNonEx + liftBurn + dailyCardio
        val restMaint = dailyNonEx + dailyCardio

        val factor = when (phase) {
            Phase.CUTTING -> (HUNDRED - cuttingDeficitPercent).divide(HUNDRED, MC)
            Phase.BULKING -> (HUNDRED + bulkingSurplusPercent).divide(HUNDRED, MC)
        }
        if (factor.signum() <= 0) {
            return FormulaOutcome.QuotaConflict("热量缺口比例过大，请调小缺口百分比。", BigDecimal("1000"))
        }

        val trainKcal = trainMaint * factor
        val restKcal = restMaint * factor
        val split = splitDayQuotas(phase, gender, weightKg, hasLifting, trainKcal, restKcal, restKcal)
        return split.fold(
            onSuccess = { (trainTarget, restTarget, noLiftTarget) ->
                FormulaOutcome.Success(
                    bmr = bmr,
                    dailyNonExercise = dailyNonEx,
                    liftingBurn = liftBurn,
                    dailyCardio = dailyCardio,
                    trainingMaintenance = trainMaint,
                    restMaintenance = restMaint,
                    trainingTarget = trainTarget,
                    restTarget = restTarget,
                    noLiftTarget = noLiftTarget,
                    requiresManualForNoLiftBulking = (phase == Phase.BULKING && !hasLifting),
                )
            },
            onFailure = { err ->
                val minFatKcal = defaultFatGrams(phase, gender, weightKg) * NINE
                FormulaOutcome.QuotaConflict(err.message ?: "目标热量过低", minFatKcal)
            }
        )
    }

    fun calculatePerKgTargets(
        weightKg: BigDecimal,
        carbsPerKgTraining: BigDecimal,
        carbsPerKgRest: BigDecimal,
        proteinPerKg: BigDecimal,
        fatGrams: BigDecimal,
    ): Triple<Target, Target, Target> {
        val trainMacros = Macros(
            carbsPerKgTraining * weightKg,
            proteinPerKg * weightKg,
            fatGrams,
        )
        val restMacros = Macros(
            carbsPerKgRest * weightKg,
            proteinPerKg * weightKg,
            fatGrams,
        )
        val trainTarget = Target.fromQuotas(trainMacros, mode = TargetMode.MANUAL_PER_KG)
        val restTarget = Target.fromQuotas(restMacros, mode = TargetMode.MANUAL_PER_KG)
        return Triple(trainTarget, restTarget, trainTarget)
    }
}
