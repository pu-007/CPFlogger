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
    "(?:^|[\\s,，;；/]+)(食材|维源|矿源|膳食纤维评分|纤维评分|盐评分|氨基酸评分|膳食纤维|纤维|fiber|fib|烹调油|用油|油|oil|食盐|盐|salt|钠|sodium|na|缺维|维生素关注|维生素|维|vitamins?|vit|氨基酸|氨|aa|amino)\\s*[:：=]\\s*",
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
    var ingredients = ""
    val sources = mutableMapOf<String,Int>()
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
            "食材" -> ingredients = rawVal
            "维源", "矿源" -> try {
                sources += parseSources(rawVal, if (key == "维源") vitaminFoods.keys else mineralFoods.keys)
            } catch (_: IllegalArgumentException) { return null }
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
        vitaminHints = vitaminHints, ingredients = ingredients, sources = sources,
    )
}

fun parseMealExtras(segment: String): MealExtras = requireNotNull(readMealExtras(segment)) { "纤维、盐和氨基酸填 0–5 分。来源填 0–3 分，如 维源:B12:2 矿源:铁:1。" }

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

fun isMealPrompt(input: String, customPrompt: String = ""): Boolean {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return false
    if (trimmed == customPrompt.trim()) return true
    val prompt = AiPromptDefaults.DEFAULT_PROMPT.trimEnd()
    return trimmed.startsWith(prompt) && trimmed.indexOf("```", startIndex = prompt.length) < 0
}

fun mealInputText(input: String, customPrompt: String = ""): String {
    val trimmed = input.trim()
    if (isMealPrompt(trimmed, customPrompt)) return trimmed
    val last = CODE_FENCE_REGEX.findAll(trimmed).lastOrNull() ?: return trimmed
    if (trimmed.indexOf("```", last.range.last + 1) >= 0) return trimmed
    return last.groupValues[1].trim()
}

fun parseMeal(input: String): Parsed? {
    val line = mealInputText(input)
    if ('\n' in line || '\r' in line) return null
    return parseSingleMealLine(line)
}

fun diagnoseMealInput(input: String): ParseMealResult {
    parseMeal(input)?.let { return ParseMealResult.Success(it.raw, it.note, it.extras) }
    val candidate = mealInputText(input)
    if (isMealPrompt(candidate)) {
        return ParseMealResult.NeedsCorrection(candidate, CorrectionReason.EMPTY_OR_UNRELATED,
            "把提示词和照片发给 AI，再粘贴它回复的估算框。")
    }
    val beforePipe = candidate.substringBefore('|').substringBefore('｜').trim()
    val valuesPart = beforePipe.substringBefore('#').substringBefore('＃').trim()

    val extrasPart = candidate.replace('｜', '|').substringAfter('|', "")
    if (readMealExtras(extrasPart) == null) {
        return ParseMealResult.NeedsCorrection(input, CorrectionReason.INVALID_SCORE, "纤维、盐和氨基酸填 0–5 分。来源填 0–3 分，如 维源:B12:2 矿源:铁:1。")
    }
    if ("未知" in valuesPart) {
        val fields = valuesPart.split('/', '／')
        val missing = if (fields.size == 3) NUTRIENT_LABELS.filterIndexed { i, _ -> "未知" in fields[i] }
            else NUTRIENT_LABELS
        return ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.MISSING_NUMBERS,
            message = "请补齐${missing.joinToString("、")}克数。给 AI 补张侧面照或说明吃了几成，再粘贴新结果。",
        )
    }
    if (valuesPart.isEmpty()) {
        return ParseMealResult.NeedsCorrection(
            rawInput = input,
            reason = CorrectionReason.EMPTY_OR_UNRELATED,
            message = "依次填碳水、蛋白质和脂肪的克数。",
        )
    }
    if (Regex("kcal|千卡|大卡", RegexOption.IGNORE_CASE).containsMatchIn(valuesPart)) {
        return ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.HAS_KCAL_UNIT,
            message = "请填克数，热量会自动计算。",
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
            message = "接着填蛋白质和脂肪克数。",
        )
        count == 2 -> ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.MISSING_NUMBERS,
            message = "再填脂肪克数。",
        )
        count >= 4 -> ParseMealResult.NeedsCorrection(
            rawInput = candidate,
            reason = CorrectionReason.TOO_MANY_NUMBERS,
            message = "在 # 前只保留碳水、蛋白质和脂肪三个克数。",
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
