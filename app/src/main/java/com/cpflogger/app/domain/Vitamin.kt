package com.cpflogger.app.domain

import java.util.Locale

enum class Vitamin(val foodSources: String) {
    A("深色蔬菜、蛋、奶"),
    B1("全谷物、豆类、猪肉"),
    B2("奶、蛋、肉类"),
    B3("肉、鱼、花生"),
    B5("肉、蛋、豆类、全谷物"),
    B6("鱼、禽肉、豆类"),
    B7("熟蛋、坚果、豆类"),
    B9("绿叶蔬菜、豆类、强化谷物"),
    B12("肉、鱼、蛋、奶或相应强化食品"),
    C("蔬菜、柑橘、猕猴桃"),
    D("富脂鱼类、蛋黄、相应强化食品"),
    E("坚果、种子、植物油"),
    K("绿叶蔬菜"),
}

fun parseVitaminHints(value: String): Set<Vitamin>? {
    val text = value.trim().uppercase(Locale.ROOT)
    if (text in setOf("?", "未知", "无法判断")) return null
    if (text in setOf("无", "NONE", "—")) return emptySet()
    require(text.isNotEmpty()) { "缺维后请填写代号、无或未知。" }
    return text.split(Regex("[,，、/\\s]+"))
        .map { code -> requireNotNull(Vitamin.entries.find { it.name == code }) { "维生素代号无法识别，请用 A、B1、B12、C 等代号。" } }
        .toSet()
}

fun Set<Vitamin>.vitaminCodes(): String = Vitamin.entries.filter { it in this }.joinToString(",") { it.name }
