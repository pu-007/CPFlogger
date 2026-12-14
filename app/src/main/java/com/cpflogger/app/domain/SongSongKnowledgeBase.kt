package com.cpflogger.app.domain

import java.math.BigDecimal
import java.time.LocalDate

data class KnowledgeTip(
    val id: String,
    val badge: String,
    val quote: String,
    val refPath: String,
    val refAnchor: String? = null,
    val videoUrl: String? = null,
    val videoLabel: String? = null,
)

const val CARDIO_TOOL_ANCHOR = "heart-rate-calculator"

object SongSongKnowledgeBase {
    const val V1_BASE = "https://www.bilibili.com/video/BV1zu4m1N76R/"
    const val V2_BASE = "https://www.bilibili.com/video/BV1794y1a7y4/"
    const val V3_BASE = "https://www.bilibili.com/video/BV1yX4y1q7LP/"
    const val V4_BASE = "https://www.bilibili.com/video/BV1AM411r7z3/"

    private const val BASIS = "好人松松/计算依据/公式与口径对照.md"
    private const val FOOD = "好人松松/导读/食物避坑与定量速查.md"
    private const val INDEX = "好人松松/导读/视频精华与时间戳索引.md"

    val DAILY_TIPS: List<KnowledgeTip> = listOf(
        KnowledgeTip("weight-noise", "看长期变化", "体重会随水分、盐分、糖原和消化道内容物波动。尽量在相近条件下称重，结合几周趋势观察。", BASIS, "reading-notes", "${V1_BASE}?t=282", "视频 04:42"),
        KnowledgeTip("bmi-target", "BMI 的边界", "BMI 是粗略参考，不能单独判断肌肉量和体脂。调整阶段时，也看看腰围、力量表现和身体感受。", BASIS, "bmi"),
        KnowledgeTip("cardio-choice", "选能坚持的运动", "有氧可以帮助心肺健康与能量管理。按体能和喜好安排，先从能坚持的时长开始，逐步增加。", BASIS, "reading-notes"),
        KnowledgeTip("underreport-factor", "估餐留一点余地", "外卖的用油与份量容易估偏。修正系数是一种记账选择，称重或包装数据可用原值，避免重复放大。", BASIS, "calorie-scope", "${V1_BASE}?t=883", "视频 14:43"),
        KnowledgeTip("hidden-oil", "别漏掉烹调油", "同一道菜的热量会随用油量变化。估餐时补充烹调方式、酱汁和吃下的份量，通常比只报菜名更有帮助。", FOOD, "fat-traps", "${V1_BASE}?t=1835", "视频 30:35"),
        KnowledgeTip("fat-variety", "脂肪也要适量", "蛋黄、奶、鱼、坚果和烹调油都会提供脂肪。先看全天记录，再决定是否需要补充，不必机械加吃固定份量。", BASIS, "reading-notes"),
        KnowledgeTip("meat-cut", "肉的部位有差别", "带皮、肥瘦相间和裹粉油炸的肉，脂肪通常更多。描述部位与做法，能帮助更完整地估算整餐。", FOOD, "fat-traps", "${V1_BASE}?t=1568", "视频 26:08"),
        KnowledgeTip("vegetables", "蔬菜照常吃", "把蔬菜、全谷物和豆类安排进日常饮食。练后也可以正常吃蔬菜，按自己的消化舒适度选择份量。", BASIS, "reading-notes"),
        KnowledgeTip("post-workout", "练后不用赶时间", "训练前后的正常进餐都能补充营养。全天蛋白质与总摄入更值得关注，不必为错过半小时而焦虑。", BASIS, "reading-notes"),
        KnowledgeTip("fruit-swap", "水果可以吃", "完整水果提供水分、纤维和多种营养。份量换算能辅助安排碳水，水果和米饭的营养价值各有特点。", FOOD, "nutrition-rates"),
        KnowledgeTip("plant-protein", "植物蛋白也计入", "谷物、豆类和坚果中的蛋白质都可以记录。让蛋白来源多样化，比逐餐扣除植物蛋白更容易坚持。", BASIS, "micro-nutrients", "${V3_BASE}?t=4330", "视频 72:10"),
        KnowledgeTip("starchy-foods", "薯类也含碳水", "土豆、红薯、玉米和山药含有淀粉。把它们一起记入整餐碳水，同时保留饮食多样性。", FOOD, "nutrition-rates", "${V1_BASE}?t=1390", "视频 23:10"),
        KnowledgeTip("satiety", "观察自己的饱腹感", "不同主食的含水量、份量和搭配会影响饱腹感。记录哪种组合更舒服，逐步找到适合自己的吃法。", BASIS, "reading-notes"),
        KnowledgeTip("initial-weighing", "先认识常吃的份量", "偶尔称一称常用饭碗和食材，能帮助建立份量感。不方便称重时，保持一致的估算方式也有价值。", INDEX, "v1-tool", "${V1_BASE}?t=2035", "视频 33:55"),
        KnowledgeTip("raw-cooked", "生重熟重分清楚", "米饭和生米、熟肉和生肉的含水量不同。换算时让重量与营养数据使用同一种状态，减少误差。", FOOD, "nutrition-rates"),
        KnowledgeTip("food-label", "先看包装单位", "包装可能按每 100 g、每份或整包标示营养。先确认单位，再按实际吃掉的重量换算。", BASIS, "recording-notes"),
        KnowledgeTip("leftovers", "按实际吃下的记", "剩饭、骨头、果皮和没喝完的汤，可以在估餐描述里交代。记录吃下的可食部分即可。", BASIS, "recording-notes"),
        KnowledgeTip("drinks", "饮料也顺手记", "加糖饮料、奶茶和酒精饮品也会带来能量。能记录就记录，估不准也不用追求小数点后的精确。", BASIS, "reading-notes"),
        KnowledgeTip("target-remainder", "目标余量怎么读", "首页余量是当日目标减去已记录摄入。计算详情里的缺口还依赖消耗估计，未记完时先别当作全天结果。", BASIS, "energy-balance"),
        KnowledgeTip("deficit-default", "缺口可以调整", "减脂默认从估计维持消耗留出 20% 缺口。它是可调整的起点，留意饥饿、恢复与长期变化，避免一味压低摄入。", BASIS, "energy-balance"),
        KnowledgeTip("maintenance", "消耗是估计值", "基础代谢与运动公式提供起点，实际消耗会随日常活动变化。保持记录，再结合几周趋势调整更稳妥。", BASIS, "bmr-tdee"),
        KnowledgeTip("blank-days", "漏记就留空", "缺少记录的日期在图表里会断开。这样能提醒你哪些天信息不足，查看趋势时也更容易判断。", BASIS, "recording-notes"),
        KnowledgeTip("continuity", "一点点也有价值", "忙的时候先记下一餐，之后再补全。记录能帮助理解自己的习惯，连续性无需靠吃得更少来换取。", BASIS, "recording-notes"),
        KnowledgeTip("over-target", "超出后正常吃饭", "某天超过目标，可以平静记录。继续规律进餐和活动，避免因为一餐而过度节食或补偿性运动。", BASIS, "reading-notes"),
        KnowledgeTip("weekly-cardio", "周末花一分钟复盘", "记录本周实际有氧时长，再决定下周预估。实际记录用于回顾，已保存日记的目标保持原样。", BASIS, "weekly-cardio"),
        KnowledgeTip("cardio-not-double", "运动别重复算", "原计划已包含的日常活动，不要又全额加成额外有氧。手表热量与心率公式都存在误差，选一种口径并保持一致。", BASIS, "weekly-cardio"),
        KnowledgeTip("weekly-average", "日均有氧的含义", "每周有氧预估除以 7，用来平稳安排目标。日均数字并不表示当天真的完成了这些运动。", BASIS, "weekly-cardio"),
        KnowledgeTip("history", "历史有自己的目标", "每份日记保存当时采用的目标和系数。今天更新设置后，回看过去仍能理解当时的记录。", BASIS, "recording-notes"),
        KnowledgeTip("notes", "写一点身体感受", "用自由备注记下饥饿感、训练恢复或睡眠情况。数字和感受一起看，更容易找到可以坚持的安排。", BASIS, "recording-notes"),
        KnowledgeTip("fiber", "纤维慢慢增加", "蔬菜、水果、豆类和全谷物都能提供纤维。逐步增加并适当饮水，照顾自己的胃肠耐受。", BASIS, "micro-nutrients"),
        KnowledgeTip("salt-water", "盐分会影响体重", "吃咸后体重可能暂时上升，幅度因人而异。无须把某个钠摄入量固定换算成体重，也别急着减少下一餐。", BASIS, "reading-notes"),
        KnowledgeTip("tool-limits", "换算只看一部分", "食物换算工具只计算指定营养素。米饭也含蛋白质，肉类也含脂肪，记餐时仍要估算整顿饭。", FOOD, "nutrition-rates"),
    )

    fun dailyTipFor(date: LocalDate, offset: Int = 0): KnowledgeTip =
        DAILY_TIPS[Math.floorMod(date.toEpochDay() + offset.toLong(), DAILY_TIPS.size.toLong()).toInt()]

    fun cardioGuidanceFor(phase: Phase, weightKg: BigDecimal?): String {
        val context = weightKg?.let { "可按 ${it.display()} kg 查表。" }.orEmpty()
        return "${phase.label}期间也可按体能与喜好安排有氧。${context}先估计能坚持的每周时长，周末再复盘实际完成量。消耗仅供估计，运动强度需适合自己。"
    }
}
