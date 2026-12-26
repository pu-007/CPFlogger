package com.cpflogger.app.ai

/** A small local router; permissions are still enforced by AssistantContext on every invocation. */
internal fun taskTools(question: String, options: AiOptions, hasPhoto: Boolean): Set<String> {
    if (!options.service.tools) return emptySet()
    fun mentions(vararg words: String) = words.any { question.contains(it, ignoreCase = true) }
    val names = linkedSetOf("guide", "ask_choice", "estimate")
    val review = mentions("复盘", "周报", "趋势", "分析", "统计", "这周", "本周", "上周", "最近", "review")
    val recommend = mentions("推荐", "吃啥", "吃什么", "下一餐", "安排", "计划", "搭配")
    val library = mentions("整理饮食库", "整理档案", "重复食物", "全库整理")
    val label = mentions("标签", "校准", "包装", "营养表")
    val change = mentions("修改", "删除", "改餐", "更正", "目标", "记住", "实测", "体重")
    val cardio = mentions("有氧", "跑步", "运动", "步行", "骑行", "游泳")
    // An unclassified short message may itself name a meal. Keep that fundamental path available.
    if (hasPhoto || !review && !library && !cardio || recommend) {
        names += listOf("match_food", "menu", "preview_meal", "time_context")
    }
    if (review || recommend) names += listOf("range", "coverage", "budget", "diary", "menu", "patterns")
    if (label) names += listOf("match_food", "preview_label")
    if (library) names += listOf("library_review", "preview_metadata")
    if (change) names += listOf("meals", "budget", "preview", "diary", "portion")
    if (cardio) names += "cardio"
    if (mentions("昨天", "前天", "查", "记录", "吃了")) names += listOf("diary", "meals")
    if (!options.patterns) names -= "patterns"
    if (options.access == "仅手动引用") names.retainAll(setOf(
        "guide", "estimate", "portion", "cardio", "preview", "ask_choice", "preview_meal", "preview_label", "preview_metadata"))
    return names
}

internal fun List<Turn>.budgetedHistory(limit: Int): List<Turn> {
    var remaining = limit.coerceIn(2000, 6000)
    return takeLast(12).asReversed().mapNotNull { turn ->
        if (remaining < 100) return@mapNotNull null
        val allowance = minOf(2000, remaining)
        val text = if (turn.text.length <= allowance) turn.text
            else turn.text.take(allowance - 20) + "\n[较早对话已截短，仅作参考]"
        remaining -= text.length
        turn.copy(text = text)
    }.asReversed()
}
