package com.cpflogger.app.domain

import java.math.BigDecimal

enum class BmrMethod(val label: String) {
    MIFFLIN_ST_JEOR("Mifflin · 常用成人估算"),
    CUNNINGHAM("Cunningham · 去脂体重估算"),
}

fun restingEnergy(
    method: BmrMethod,
    gender: Gender,
    weightKg: BigDecimal,
    heightCm: BigDecimal,
    age: Int,
    leanMassKg: BigDecimal?,
): BigDecimal {
    require(weightKg > BigDecimal.ZERO && heightCm > BigDecimal.ZERO) { "身高与体重必须大于零。" }
    require(age >= 18) { "自动热量估算适用于成年人，未满 18 岁请使用专业人员制定的手动目标。" }
    val result = when (method) {
        BmrMethod.MIFFLIN_ST_JEOR -> SongSongFormulaEngine.computeBmr(gender, weightKg, heightCm, age)
        BmrMethod.CUNNINGHAM -> {
            require(leanMassKg != null && leanMassKg > BigDecimal.ZERO && leanMassKg <= weightKg) {
                "请填写有效的去脂体重，应大于 0 且不超过体重。"
            }
            BigDecimal("500") + BigDecimal("22") * leanMassKg
        }
    }
    require(result > BigDecimal.ZERO) { "身体资料无法得到有效估计，请检查输入。" }
    return result
}
