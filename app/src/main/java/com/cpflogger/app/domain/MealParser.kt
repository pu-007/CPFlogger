package com.cpflogger.app.domain

import java.math.BigDecimal

enum class CorrectionReason {
    MISSING_NUMBERS,
    TOO_MANY_NUMBERS,
    HAS_RANGE,
    HAS_KCAL_UNIT,
    EMPTY_OR_UNRELATED,
}

sealed interface ParseMealResult {
    data class Success(val raw: Macros, val note: String) : ParseMealResult
    data class NeedsCorrection(
        val rawInput: String,
        val reason: CorrectionReason,
        val message: String,
    ) : ParseMealResult
}

private const val NUMBER_TOKEN = "([0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)"
private val LABELS = listOf(
    "碳水化合物|碳水|carbs?|c",
    "蛋白质|蛋白|protein|p",
    "脂肪|fat|f",
)
private val MEAL_LINE_REGEX = Regex(
    LABELS.joinToString("(?:\\s*[/／,，、]\\s*|\\s+)") {
        "(?:(?:$it)\\s*[:：]?\\s*)?$NUMBER_TOKEN(?:\\s*(?:g|克))?"
    },
    RegexOption.IGNORE_CASE,
)
private val DECIMAL_REGEX = Regex(NUMBER_TOKEN)
private val CODE_FENCE_REGEX = Regex("```(?:[a-zA-Z0-9_-]+)?\\s*([\\s\\S]*?)```")

fun decimal(text: String): BigDecimal? =
    text.trim().takeIf { it.matches(DECIMAL_REGEX) }?.toBigDecimalOrNull()

data class Parsed(val raw: Macros, val note: String)

private fun parseSingleMealLine(line: String): Parsed? {
    val trimmed = line.trim().removeSurrounding("`").trim()
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split('#', '＃', limit = 2)
    val match = MEAL_LINE_REGEX.matchEntire(parts.first().trim()) ?: return null
    val grams = match.groupValues.drop(1).map(String::toBigDecimal)
    val cleanNote = parts.getOrElse(1) { "" }.trim().replace(Regex("[\\r\\n]+"), " ")
    return Parsed(Macros(grams), cleanNote)
}

fun parseMeal(input: String): Parsed? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null

    // 1. Prefer fenced Markdown code blocks (e.g. ```text\n60/30/10 #牛肉饭\n```) from AI replies.
    val fencedMatches = CODE_FENCE_REGEX.findAll(trimmed).toList()
    if (fencedMatches.isNotEmpty()) {
        for (block in fencedMatches.asReversed()) {
            val innerLines = block.groupValues[1].lines().map(String::trim).filter(String::isNotEmpty)
            if (innerLines.size == 1) {
                parseSingleMealLine(innerLines.first())?.let { return it }
            }
        }
    }

    // 2. Direct single-line syntax (strict whole-line validation).
    if ('\n' !in trimmed && '\r' !in trimmed) {
        return parseSingleMealLine(trimmed)
    }
    return null
}

fun diagnoseMealInput(input: String): ParseMealResult {
    parseMeal(input)?.let { return ParseMealResult.Success(it.raw, it.note) }

    val candidate = CODE_FENCE_REGEX.findAll(input).lastOrNull()?.groupValues?.get(1)?.trim()
        ?: input.trim()
    val valuesPart = candidate.substringBefore('#').substringBefore('＃').trim()

    if (valuesPart.isEmpty()) {
        return ParseMealResult.NeedsCorrection(
            rawInput = input,
            reason = CorrectionReason.EMPTY_OR_UNRELATED,
            message = "剪贴板里好像还没有碳蛋脂数据，直接输三个克数就行 👇",
        )
    }
    if (Regex("kcal|千卡|大卡", RegexOption.IGNORE_CASE).containsMatchIn(valuesPart)) {
        return ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.HAS_KCAL_UNIT,
            message = "检测到热量单位 kcal，这里三个数统一填「克数（g）」，热量会自动帮你算哦。",
        )
    }
    val rangeMatch = Regex("([0-9]+(?:\\.[0-9]+)?)\\s*[-~～–—至]\\s*([0-9]+(?:\\.[0-9]+)?)").find(valuesPart)
    if (rangeMatch != null) {
        return ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.HAS_RANGE,
            message = "写成了范围 ${rangeMatch.value}，挑一个你觉得最接近的数字吧。",
        )
    }
    val count = DECIMAL_REGEX.findAll(valuesPart).count()
    return when {
        count == 0 -> ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.EMPTY_OR_UNRELATED,
            message = "还没有读到三个克数，格式是「碳水/蛋白/脂肪 #备注」，例如 60/30/10 #牛肉饭。",
        )
        count == 1 -> ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.MISSING_NUMBERS,
            message = "还差蛋白质和脂肪 2 个数字，格式是「碳水/蛋白/脂肪」哦。",
        )
        count == 2 -> ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.MISSING_NUMBERS,
            message = "还差第 3 个数字（脂肪克数），格式是「碳水/蛋白/脂肪」哦。",
        )
        count >= 4 -> ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.TOO_MANY_NUMBERS,
            message = "读到了 $count 个数字，井号 # 前面只留「碳水/蛋白/脂肪」三个克数就行，热量会自动帮你算。",
        )
        else -> ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.EMPTY_OR_UNRELATED,
            message = "请按「碳水/蛋白/脂肪」顺序填三个非负克数，例如 60/30/10 #牛肉饭。",
        )
    }
}

fun correction(input: String): String = when (val res = diagnoseMealInput(input)) {
    is ParseMealResult.Success -> ""
    is ParseMealResult.NeedsCorrection -> res.message
}
