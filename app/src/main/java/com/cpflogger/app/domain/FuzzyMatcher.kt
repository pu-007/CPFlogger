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
                val s = scoreSingleToken(hay, tok)
                if (s == 0) return 0
                total += s
            }
            return total
        }
        return scoreSingleToken(hay, cleanQuery)
    }

    private fun scoreSingleToken(hay: String, token: String): Int {
        val idx = hay.indexOf(token)
        if (idx >= 0) return 90 - idx.coerceAtMost(30)

        // Ordered subsequence fuzzy match (requires at least 2 chars)
        if (token.length >= 2) {
            val subScore = subsequenceScore(hay, token)
            if (subScore > 0) return subScore
        }

        // Synonym fallback
        for (syn in expandToken(token).drop(1)) {
            val sIdx = hay.indexOf(syn)
            if (sIdx >= 0) return 45 - sIdx.coerceAtMost(20)
        }
        return 0
    }

    private fun subsequenceScore(hay: String, needle: String): Int {
        var ni = 0
        var firstPos = -1
        var lastPos = -1
        var consecutive = 0
        var prevMatch = -2

        for (hi in hay.indices) {
            if (hay[hi] == needle[ni]) {
                if (firstPos < 0) firstPos = hi
                if (hi == prevMatch + 1) consecutive++
                prevMatch = hi
                lastPos = hi
                ni++
                if (ni == needle.length) break
            }
        }
        if (ni < needle.length) return 0
        val span = (lastPos - firstPos + 1).coerceAtLeast(needle.length)
        // Reject wildly scattered matches (span > 4x needle length + 6)
        if (span > needle.length * 4 + 6) return 0
        val tightness = ((needle.length * 35) / span).coerceIn(10, 45)
        return 25 + tightness + consecutive * 4
    }
}
