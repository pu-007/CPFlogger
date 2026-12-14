package com.cpflogger.app.domain

import java.math.BigDecimal

enum class CorrectionReason {
    MISSING_NUMBERS,
    TOO_MANY_NUMBERS,
    HAS_RANGE,
    INVALID_SCORE,
    HAS_KCAL_UNIT,
    EMPTY_OR_UNRELATED,
}

sealed interface ParseMealResult {
    data class Success(
        val raw: Macros,
        val note: String,
        val extras: MealExtras = MealExtras.EMPTY,
    ) : ParseMealResult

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

private val EXTRA_KEY_REGEX = Regex(
    "(?:^|[\\s,，;；/]+)(膳食纤维评分|纤维评分|盐评分|氨基酸评分|膳食纤维|纤维|fiber|fib|烹调油|用油|油|oil|食盐|盐|salt|钠|sodium|na|缺维|维生素关注|维生素|维|vitamins?|vit|氨基酸|氨|aa|amino)\\s*[:：=]\\s*",
    RegexOption.IGNORE_CASE,
)

fun decimal(text: String): BigDecimal? =
    text.trim().takeIf { it.matches(DECIMAL_REGEX) }?.toBigDecimalOrNull()

data class Parsed(
    val raw: Macros,
    val note: String,
    val extras: MealExtras = MealExtras.EMPTY,
)

private fun readMealExtras(segment: String): MealExtras? {
    val clean = segment.trim()
    if (clean.isEmpty()) return MealExtras.EMPTY
    val matches = EXTRA_KEY_REGEX.findAll(clean).toList()
    if (matches.isEmpty()) return MealExtras.EMPTY

    val scores = mutableMapOf<MealMetric, Int>()
    var fiberG: BigDecimal? = null
    var oilG: BigDecimal? = null
    var saltG: BigDecimal? = null
    var sodiumMg: BigDecimal? = null
    var vitamins = ""
    var aminoAcids = ""
    var vitaminHints: Set<Vitamin>? = null

    for (idx in matches.indices) {
        val m = matches[idx]
        val key = m.groupValues[1].lowercase()
        val valStart = m.range.last + 1
        val valEnd = if (idx + 1 < matches.size) matches[idx + 1].range.first else clean.length
        val rawVal = clean.substring(valStart, valEnd)
            .trim()
            .trimEnd(',', '，', ';', '；', '|', '｜')
            .trim()
        val metric = when (key.removeSuffix("评分")) {
            "膳食纤维", "纤维" -> MealMetric.FIBER
            "盐", "食盐" -> MealMetric.SALT
            "氨基酸", "氨" -> MealMetric.AMINO
            else -> null
        }
        if (metric != null && key.endsWith("评分")) {
            if (rawVal in setOf("未知", "无法判断", "?")) continue
            val score = rawVal.singleOrNull()?.digitToIntOrNull()?.takeIf { it in 0..5 } ?: return null
            scores[metric] = score
            continue
        }
        if (key == "缺维" || key == "维生素关注") {
            vitaminHints = try { parseVitaminHints(rawVal) } catch (_: IllegalArgumentException) { return null }
            continue
        }
        if (rawVal.isEmpty()) continue

        fun numWithUnit(defaultMgToG: Boolean = false): BigDecimal? {
            val numMatch = DECIMAL_REGEX.find(rawVal) ?: return null
            val n = numMatch.groupValues[1].toBigDecimalOrNull() ?: return null
            val suffix = rawVal.substring(numMatch.range.last + 1).trim().lowercase()
            return if (defaultMgToG && (suffix.startsWith("mg") || suffix.startsWith("毫克"))) {
                n.movePointLeft(3)
            } else n
        }

        when (key) {
            "膳食纤维", "纤维", "fiber", "fib" -> fiberG = numWithUnit()
            "烹调油", "用油", "油", "oil" -> oilG = numWithUnit()
            "食盐", "盐", "salt" -> saltG = numWithUnit(defaultMgToG = true)
            "钠", "sodium", "na" -> {
                val numMatch = DECIMAL_REGEX.find(rawVal)
                val n = numMatch?.groupValues?.get(1)?.toBigDecimalOrNull()
                if (n != null) {
                    val suffix = rawVal.substring(numMatch.range.last + 1).trim().lowercase()
                    sodiumMg = if ((suffix == "g" || suffix == "克") && n < BigDecimal("50")) {
                        n.movePointRight(3)
                    } else n
                }
            }
            "维生素", "维", "vitamin", "vitamins", "vit" -> vitamins = rawVal.replace(Regex("[\\r\\n]+"), " ")
            "氨基酸", "氨", "aa", "amino" -> aminoAcids = rawVal.replace(Regex("[\\r\\n]+"), " ")
        }
    }
    return MealExtras(
        scores = scores,
        fiberG = fiberG,
        oilG = oilG,
        saltG = saltG,
        sodiumMg = sodiumMg,
        vitamins = vitamins,
        aminoAcids = aminoAcids,
        vitaminHints = vitaminHints,
    )
}

fun parseMealExtras(segment: String): MealExtras = requireNotNull(readMealExtras(segment)) { "评分请填 0 到 5，缺维请用 A、B1、B12、C 等代号，无法判断填未知。" }

private fun parseSingleMealLine(line: String): Parsed? {
    val trimmed = line.trim().removeSurrounding("`").trim()
    if (trimmed.isEmpty()) return null
    val pipeSplit = trimmed.split('|', '｜', limit = 2)
    val mainPart = pipeSplit[0].trim()
    val extrasPart = pipeSplit.getOrElse(1) { "" }.trim()

    val parts = mainPart.split('#', '＃', limit = 2)
    val match = MEAL_LINE_REGEX.matchEntire(parts.first().trim()) ?: return null
    val grams = match.groupValues.drop(1).map(String::toBigDecimal)
    val cleanNote = parts.getOrElse(1) { "" }.trim().replace(Regex("[\\r\\n]+"), " ")
    val extras = readMealExtras(extrasPart) ?: return null
    return Parsed(Macros(grams), cleanNote, extras)
}

fun parseMeal(input: String): Parsed? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null

    // 1. Prefer fenced Markdown code blocks (e.g. ```text\n60/30/10 #牛肉饭 | 纤维:4g 油:8g\n```) from AI replies.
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
    parseMeal(input)?.let { return ParseMealResult.Success(it.raw, it.note, it.extras) }

    val candidate = CODE_FENCE_REGEX.findAll(input).lastOrNull()?.groupValues?.get(1)?.trim()
        ?: input.trim()
    val beforePipe = candidate.substringBefore('|').substringBefore('｜').trim()
    val valuesPart = beforePipe.substringBefore('#').substringBefore('＃').trim()

    val extrasPart = candidate.replace('｜', '|').substringAfter('|', "")
    if (readMealExtras(extrasPart) == null) {
        return ParseMealResult.NeedsCorrection(input, CorrectionReason.INVALID_SCORE, "评分请填 0 到 5，缺维请用 A、B1、B12、C 等代号，无法判断填未知。")
    }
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
