package com.cpflogger.app.domain

import java.math.BigDecimal
import java.util.UUID

data class CardioEntry(val kind: String, val kcal: Int, val minutes: Int = 0, val id: UUID = UUID.randomUUID()) {
    init {
        require(kind in kinds && kcal in 1..10000 && minutes in 0..1440)
    }
    fun encode() = "$id:$kind:$kcal:$minutes"
    companion object {
        val activities = ReferenceCalculators.activities.associateBy { it.label.substringBefore(" ·") }
        val kinds = activities.keys + listOf("步行","其他","手表","手动")
        fun decode(value: String): CardioEntry {
            val parts = value.split(':')
            require(parts.size == 4)
            return CardioEntry(parts[1],parts[2].toInt(),parts[3].toInt(),UUID.fromString(parts[0]))
        }
        fun calculate(query: String): CardioEntry? = runCatching {
            val parts = query.trim().split(Regex("\\s+"))
            val kind = parts.first()
            if (kind in listOf("手表","手动")) {
                require(parts.size == 2)
                return@runCatching CardioEntry(kind,parts[1].toInt())
            }
            val weight = parts[1].toBigDecimal()
            val minutes = parts[2].toInt()
            require(weight in 20.toBigDecimal()..350.toBigDecimal() && minutes in 1..1440)
            val met = when (kind) {
                "步行" -> BigDecimal("3.0")
                "其他" -> parts[3].toBigDecimal().also { require(it > BigDecimal.ONE && it <= 25.toBigDecimal()) }
                else -> activities.getValue(kind).met
            }
            require(parts.size == if (kind == "其他") 4 else 3)
            CardioEntry(kind,ReferenceCalculators.metCardio(weight,met,minutes.toBigDecimal()).weeklyKcal.setScale(0,java.math.RoundingMode.HALF_UP).intValueExact(),minutes)
        }.getOrNull()
    }
}

val Day.actualBurn: BigDecimal? get() = energyEstimate?.let { estimate ->
    val expected = estimate.plannedCardio ?:
        (estimate.restMaintenance - estimate.bmr.divide(BigDecimal("0.7"),java.math.MathContext.DECIMAL128)).coerceAtLeast(BigDecimal.ZERO)
    estimate.maintenanceFor(dayType) - expected + cardio.sumOf { it.kcal }.toBigDecimal()
}

fun Day.replaceCardio(old: CardioEntry?, next: CardioEntry?): Day {
    require(old == null || old in cardio)
    val entries = if (old == null) cardio + listOfNotNull(next) else cardio.mapNotNull { if (it.id == old.id) next else it }
    require(entries.distinctBy { it.id }.size == entries.size && entries.sumOf { it.minutes } <= 1440)
    return copy(cardio = entries)
}
