package com.cpflogger.app.domain

private const val number = "([0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)"
private val labels = listOf("碳水化合物|碳水|carbs?|c", "蛋白质|蛋白|protein|p", "脂肪|fat|f")
private val mealPattern = Regex(labels.joinToString("(?:\\s*[/／,，、]\\s*|\\s+)") {
    "(?:(?:$it)\\s*[:：]?\\s*)?$number(?:\\s*(?:g|克))?"
}, RegexOption.IGNORE_CASE)
private val decimalPattern = Regex(number)
fun decimal(text: String) = text.trim().takeIf { it.matches(decimalPattern) }?.toBigDecimalOrNull()

data class Parsed(val raw: Macros, val note: String)

fun parseMeal(input: String): Parsed? {
    val parts = input.trim().split('#', '＃', limit = 2)
    val match = mealPattern.matchEntire(parts.first().trim()) ?: return null
    return Parsed(Macros(match.groupValues.drop(1).map(String::toBigDecimal)),
        parts.getOrElse(1) { "" }.trim().replace(Regex("[\\r\\n]+"), " "))
}

fun correction(input: String): String {
    val values = input.substringBefore('#').substringBefore('＃')
    return when {
        Regex("kcal|千卡|大卡", RegexOption.IGNORE_CASE).containsMatchIn(values) -> "这里填的是克数，热量会帮你算。"
        Regex("[0-9]\\s*[-~～–—至]").containsMatchIn(values) -> "每项选一个最接近的数就好。"
        decimalPattern.findAll(values).count() == 2 -> "还差一个数，顺序是碳水 / 蛋白质 / 脂肪。"
        else -> "井号前按顺序填三个克数，例如 60/30/10。"
    }
}
