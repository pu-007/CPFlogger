package com.cpflogger.app.domain

/**
 * Lightweight, zero-dependency fuzzy matcher supporting:
 * 1. Exact / multi-token substring matches (highest score)
 * 2. Ordered character subsequence matching (e.g. "减脂饭前" -> "减脂 · 午饭前练", "有氧心率" -> "按静息心率和运动心率查有氧")
 * 3. Synonym/alias expansion for fitness/nutrition terms (e.g. "bmr" <-> "基础代谢", "碳水" <-> "主食/米饭", "油" <-> "脂肪")
 */
object FuzzyMatcher {

    private val SYNONYM_GROUPS: List<Set<String>> = listOf(
        setOf("bmr", "基础代谢", "代谢", "mifflin"),
        setOf("tdee", "平衡热量", "维持热量", "日常消耗"),
        setOf("bmi", "体脂", "体重指数", "肥胖"),
        setOf("有氧", "跑步", "爬坡", "游泳", "心率", "单车", "跳绳", "cardio"),
        setOf("碳水", "主食", "米饭", "面条", "馒头", "面包", "土豆", "红薯", "carb"),
        setOf("蛋白", "蛋白质", "瘦肉", "鸡胸", "鸡腿", "鸡蛋", "蛋白粉", "protein"),
        setOf("脂肪", "吸油", "炒菜油", "肥肉", "坚果", "番茄炒蛋", "茄子", "fat"),
        setOf("平台期", "体重不掉", "不掉秤", "卡住", "波动"),
        setOf("外卖", "食堂", "外食", "聚餐", "餐馆"),
        setOf("喝酒", "白酒", "啤酒", "饮酒", "酒"),
        setOf("水果", "果糖", "香蕉", "苹果", "西瓜"),
        setOf("练后", "练后餐", "训后", "胰岛素", "窗口"),
        setOf("视频", "b站", "bilibili", "bv", "字幕", "时间戳"),
        setOf("纤维", "蔬菜", "膳食纤维", "钠", "盐", "氨基酸", "维生素"),
    )

    fun expandToken(token: String): List<String> {
        val t = token.lowercase().trim()
        if (t.isEmpty()) return emptyList()
        val group = SYNONYM_GROUPS.firstOrNull { g -> g.any { it == t || (t.length >= 2 && it.contains(t)) } }
        return if (group != null) (listOf(t) + group.filter { it != t }) else listOf(t)
    }

    /**
     * Returns relevance score >= 0 (0 means no match).
     * Higher score = tighter match.
     */
    fun score(text: String, query: String): Int {
        val cleanQuery = query.trim().lowercase()
        if (cleanQuery.isEmpty() || text.isBlank()) return 0
        val hay = text.lowercase()

        // Fast exact full-query match
        val exactIdx = hay.indexOf(cleanQuery)
        if (exactIdx >= 0) {
            return 120 - exactIdx.coerceAtMost(40)
        }

        val tokens = cleanQuery.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.size > 1) {
            var total = 0
            for (tok in tokens) {
                val s = matchToken(hay, tok)?.score ?: 0
                if (s == 0) return 0
                total += s
            }
            return total
        }
        return matchToken(hay, cleanQuery)?.score ?: 0
    }

    private data class Match(val score: Int, val ranges: List<IntRange>)

    fun highlightRanges(text: String, query: String): List<IntRange> =
        query.trim().split(Regex("\\s+")).filter(String::isNotEmpty).flatMap { token ->
            matchToken(text, token)?.ranges.orEmpty()
        }.distinct().sortedBy { it.first }

    private fun matchToken(text: String, token: String): Match? {
        fun literal(word: String, base: Int, penalty: Int): Match? {
            var index = text.indexOf(word, ignoreCase = true)
            if (index < 0) return null
            val score = base - index.coerceAtMost(penalty)
            val ranges = mutableListOf<IntRange>()
            while (index >= 0) {
                ranges += index until index + word.length
                index = text.indexOf(word, index + word.length, ignoreCase = true)
            }
            return Match(score, ranges)
        }
        literal(token, 90, 30)?.let { return it }
        if (token.length >= 2) {
            val positions = mutableListOf<Int>()
            for (c in token) {
                val next = text.indexOf(c, (positions.lastOrNull() ?: -1) + 1, ignoreCase = true)
                if (next < 0) break
                positions += next
            }
            if (positions.size == token.length) {
                val span = positions.last() - positions.first() + 1
                if (span <= token.length * 4 + 6) {
                    val adjacent = positions.zipWithNext().count { (a, b) -> b == a + 1 }
                    val score = 25 + (token.length * 35 / span).coerceIn(10, 45) + adjacent * 4
                    return Match(score, positions.map { it..it })
                }
            }
        }
        return expandToken(token).drop(1).firstNotNullOfOrNull { literal(it, 45, 20) }
    }
}
