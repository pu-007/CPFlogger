package com.cpflogger.app.data

import com.cpflogger.app.domain.*
import java.math.BigDecimal
import java.util.UUID

internal fun Map<String, String>.optionalId(key: String) = getValue(key).takeUnless { it == "_" }?.let(UUID::fromString)

internal fun ServingBase.fields() = buildString {
    append("base=$amount unit=$unit cpf=${cpf?.grams?.joinToString("/") ?: "_"} evidence=$evidence")
    append(" convert=${conversions.entries.joinToString(",") { "${it.key}:${it.value}" }}")
    append(" label=${label.entries.joinToString(",") { "${b64Encode(it.key)}:${b64Encode(it.value)}" }}")
    append(" spec=${b64Encode(specification)} nutrition=${b64Encode(extras.toInputSegment())}")
}

internal fun Map<String, String>.base(): ServingBase {
    fun pairs(key: String) = getValue(key).split(',').filter(String::isNotEmpty).map { it.split(':').also { pair -> require(pair.size == 2) } }
    return ServingBase(getValue("cpf").takeUnless { it == "_" }?.let(::parseMacrosSlash), getValue("base").toBigDecimal(),
        getValue("unit"), pairs("convert").associate { it.first() to it.last().toBigDecimal() }, Evidence.valueOf(getValue("evidence")),
        parseMealExtras(b64Decode(getValue("nutrition"))), pairs("label").associate { b64Decode(it.first()) to b64Decode(it.last()) },
        b64Decode(getValue("spec")))
}

internal fun FoodItem.fields() = buildString {
    append("item=$id name=${b64Encode(name)} food=${ref?.food ?: "_"} rev=${ref?.revision ?: "_"} ${base.fields()}")
    append(" qty=$quantity as=$unit eaten=$eaten delta=${delta.joinToString("/")}")
    append(" actual=${actual?.grams?.joinToString("/") ?: "_"} reason=${b64Encode(reason)}")
}

internal fun Map<String, String>.item(): FoodItem {
    val food = optionalId("food")
    val revision = optionalId("rev")
    require((food == null) == (revision == null)) { "食物与版本必须一起指定" }
    return FoodItem(b64Decode(getValue("name")), base(), getValue("qty").toBigDecimal(), getValue("as"), getValue("eaten").toBigDecimal(),
        getValue("delta").split('/').map(String::toBigDecimal), b64Decode(getValue("reason")),
        getValue("actual").takeUnless { it == "_" }?.let(::parseMacrosSlash), food?.let { FoodRef(it, revision!!) }, UUID.fromString(getValue("item")))
}

internal fun FoodItem.description() = buildString {
    append("${escapeInlineMd(name)} ${quantity.display()}$unit")
    if (eaten.compareTo(BigDecimal.ONE) != 0) append(" · 吃了 ${eaten.movePointRight(2).display()}%")
    cpf?.let { append(" · ${it.displaySlash()} g") }
    append(" · ${base.evidence.label}")
    if (reason.isNotBlank()) append(" · ${escapeInlineMd(reason)}")
}

internal fun StringBuilder.appendItem(item: FoodItem, parent: UUID) {
    appendLine("<!-- cpf:item parent=$parent ${item.fields()} -->")
    appendLine("- ${item.description()}")
}

internal fun List<String>.itemsByParent() = filter { it.startsWith("<!-- cpf:item ") }.map {
    requireNotNull(parseKvComment(it, "item"))
}.groupBy({ UUID.fromString(it.getValue("parent")) }, { it.item() })
