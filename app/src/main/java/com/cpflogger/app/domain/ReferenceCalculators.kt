package com.cpflogger.app.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode.HALF_UP

data class CardioEstimate(val hourlyKcal: BigDecimal, val weeklyKcal: BigDecimal, val dailyKcal: BigDecimal)
data class CardioActivity(val label: String, val met: BigDecimal, val code: String)

object ReferenceCalculators {
    val activities = listOf(
        CardioActivity("快走 · 平地 5.6–6.3 km/h", BigDecimal("4.8"), "17200"),
        CardioActivity("休闲骑行 · 低于 16 km/h", BigDecimal("4.0"), "01010"),
        CardioActivity("慢跑 · 8.0–8.4 km/h", BigDecimal("8.5"), "12030"),
        CardioActivity("慢速自由泳", BigDecimal("5.8"), "18240"),
    )

    fun metCardio(weightKg: BigDecimal, met: BigDecimal, weeklyMinutes: BigDecimal): CardioEstimate {
        require(weightKg > BigDecimal.ZERO && met >= BigDecimal.ONE)
        require(weeklyMinutes >= BigDecimal.ZERO && weeklyMinutes <= BigDecimal("10080"))
        val hourly = (met - BigDecimal.ONE) * weightKg
        val weekly = (hourly * weeklyMinutes).divide(BigDecimal("60"), 1, HALF_UP)
        return CardioEstimate(hourly, weekly, weekly.divide(BigDecimal("7"), 1, HALF_UP))
    }

    fun foodWeight(nutrientGrams: BigDecimal, ratePercent: BigDecimal): BigDecimal {
        require(nutrientGrams.signum() >= 0 && ratePercent > BigDecimal.ZERO && ratePercent <= BigDecimal("100"))
        return (nutrientGrams * BigDecimal("100")).divide(ratePercent, 1, HALF_UP)
    }

    fun fruitCarbs(fruitGrams: BigDecimal, ratePercent: BigDecimal): BigDecimal {
        require(fruitGrams.signum() >= 0 && ratePercent >= BigDecimal.ZERO && ratePercent <= BigDecimal("100"))
        return (fruitGrams * ratePercent).movePointLeft(2)
    }

    fun heartRateCardio(
        weightKg: BigDecimal,
        restingHeartRate: BigDecimal,
        activeHeartRate: BigDecimal,
        weeklyMinutes: BigDecimal,
    ): CardioEstimate {
        require(weightKg.signum() > 0 && restingHeartRate.signum() > 0 && activeHeartRate > restingHeartRate)
        require(weeklyMinutes >= BigDecimal.ZERO && weeklyMinutes <= BigDecimal("10080"))
        val perKg = (activeHeartRate.divide(restingHeartRate, MathContext.DECIMAL128) * BigDecimal("6.4") - BigDecimal("6.2"))
            .coerceAtLeast(BigDecimal.ZERO)
        val factor = when {
            weightKg >= BigDecimal("120") -> BigDecimal("0.90")
            weightKg >= BigDecimal("115") -> BigDecimal("0.92")
            weightKg >= BigDecimal("110") -> BigDecimal("0.90")
            weightKg >= BigDecimal("105") -> BigDecimal("0.92")
            weightKg >= BigDecimal("100") -> BigDecimal("0.94")
            weightKg >= BigDecimal("95") -> BigDecimal("0.96")
            weightKg >= BigDecimal("90") -> BigDecimal("0.98")
            else -> BigDecimal.ONE
        }
        val hourly = (perKg * weightKg * factor).setScale(-1, HALF_UP).setScale(0)
        val weekly = (hourly * weeklyMinutes).divide(BigDecimal("60"), 0, HALF_UP)
        return CardioEstimate(hourly, weekly, weekly.divide(BigDecimal("7"), 0, HALF_UP))
    }
}
