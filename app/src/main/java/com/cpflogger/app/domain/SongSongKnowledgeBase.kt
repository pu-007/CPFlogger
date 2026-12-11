package com.cpflogger.app.domain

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

    val DAILY_TIPS: List<KnowledgeTip> = listOf(
        KnowledgeTip(
            id = "weight-noise",
            badge = "体重波动真相",
            quote = "两三天的体重变化没有意义：每日脂肪最多分解 30–50g，极易被食糜与水钠波动（多吃 3g 钠 ≈ 锁水 1kg）盖过；减脂看 1–2 周，增肌看 1 个月。",
            refPath = "好人松松/导读/视频精华与时间戳索引.md",
            refAnchor = "v1-tool",
            videoUrl = "${V1_BASE}?t=282",
            videoLabel = "▶ 视频 04:42",
        ),
        KnowledgeTip(
            id = "bmi-target",
            badge = "BMI 与转阶段",
            quote = "低体脂的前提是足够肌肉量。普通人减脂到男 BMI 22–23、女 20–21 即可转增肌，盲目追求腹肌反而容易“皮包骨”。",
            refPath = "好人松松/计算依据/公式与口径对照.md",
            refAnchor = "bmi",
            videoUrl = "${V1_BASE}?t=178",
            videoLabel = "▶ 视频 02:58",
        ),
        KnowledgeTip(
            id = "cardio-weight-rule",
            badge = "有氧决策法则",
            quote = "减脂是否做有氧看饿不饿：>80kg 默认不做，70–80kg 饿了再加，<70kg 建议每周 2 小时；有氧本质是“换取多吃的饮食额度”。",
            refPath = "好人松松/有氧/16-有氧热量消耗.md",
            refAnchor = null,
            videoUrl = "${V1_BASE}?t=668",
            videoLabel = "▶ 视频 11:08",
        ),
        KnowledgeTip(
            id = "underreport-factor",
            badge = "防少算系数依据",
            quote = "双标水研究证实：定量饮食中普通人平均少报 19% 热量，注册营养师也少报 10%。估餐乘 ×1.20~1.25 正是为了托底隐藏用油与漏算。",
            refPath = "好人松松/计算依据/公式与口径对照.md",
            refAnchor = "calorie-scope",
            videoUrl = "${V1_BASE}?t=883",
            videoLabel = "▶ 视频 14:43",
        ),
        KnowledgeTip(
            id = "fat-30g-traps",
            badge = "隐形脂肪刺客",
            quote = "一盘宽油番茄炒蛋、两根油条、两个蛋挞或一小块肥肉，轻松吃掉 30g 脂肪——直接花光全天一半脂肪配额！",
            refPath = "好人松松/导读/食物避坑与定量速查.md",
            refAnchor = "fat-traps",
            videoUrl = "${V1_BASE}?t=1835",
            videoLabel = "▶ 视频 30:35",
        ),
        KnowledgeTip(
            id = "fat-deficiency",
            badge = "防止脂肪缺乏",
            quote = "脂肪不是敌人！若早饭不吃蛋黄牛奶、正餐只吃无油清炖或水煮轻食，全天需补 20–30g 坚果或 3–4 个蛋黄，否则影响激素分泌。",
            refPath = "好人松松/导读/食物避坑与定量速查.md",
            refAnchor = "takeout-rules",
            videoUrl = "${V1_BASE}?t=1747",
            videoLabel = "▶ 视频 29:07",
        ),
        KnowledgeTip(
            id = "lean-meat-line",
            badge = "瘦肉红线",
            quote = "肉皮脂肪率 40%、白油层 90%。排骨、牛腩、肥牛、猪大排、肉丸、烤肠都不是瘦肉；食堂一份炒肉里的纯瘦肉通常不到 100g。",
            refPath = "好人松松/导读/食物避坑与定量速查.md",
            refAnchor = "fat-traps",
            videoUrl = "${V1_BASE}?t=1568",
            videoLabel = "▶ 视频 26:08",
        ),
        KnowledgeTip(
            id = "veg-order-insulin",
            badge = "进食顺序与胰岛素",
            quote = "平时各餐先吃、多吃绿叶菜菌菇（小几克膳食纤维即可平缓血糖）；唯独「练后餐」相反——先吃主食与瘦肉，少吃或后吃蔬菜以免压制胰岛素。",
            refPath = "好人松松/导读/视频精华与时间戳索引.md",
            refAnchor = "v2-takeout",
            videoUrl = "${V2_BASE}?t=1455",
            videoLabel = "▶ 视频 24:15",
        ),
        KnowledgeTip(
            id = "post-workout-window",
            badge = "练后餐黄金窗口",
            quote = "力训后半小时内吃下全天最大一顿碳水（占全天 35–40%）+ 足量瘦肉/蛋白粉，利用内源性胰岛素把营养推进肌纤维。",
            refPath = "好人松松/导读/视频精华与时间戳索引.md",
            refAnchor = "v3-diet-manual",
            videoUrl = "${V3_BASE}?t=2730",
            videoLabel = "▶ 视频 45:30",
        ),
        KnowledgeTip(
            id = "fruit-swap",
            badge = "水果置换主食",
            quote = "水果实质是糖水：每吃 10g 水果碳水，正餐就少吃 30g 熟米饭；切忌用大量水果替代主食，既易果糖超标又很快饿。",
            refPath = "好人松松/导读/食物避坑与定量速查.md",
            refAnchor = "nutrition-rates",
            videoUrl = "${V1_BASE}?t=1896",
            videoLabel = "▶ 视频 31:36",
        ),
        KnowledgeTip(
            id = "plant-protein-aa",
            badge = "植物蛋白不必剔除",
            quote = "日常以肉蛋奶为主时，主食附带的植物蛋白本身占比小，按氨基酸评分打折也就差 8–10g，不必费神剔除植物蛋白。",
            refPath = "好人松松/计算依据/公式与口径对照.md",
            refAnchor = "micro-nutrients",
            videoUrl = "${V3_BASE}?t=4330",
            videoLabel = "▶ 视频 72:10",
        ),
        KnowledgeTip(
            id = "pseudo-veg",
            badge = "伪蔬菜其实是主食",
            quote = "糯玉米(33%)、红薯(20%)、土豆(18%)、甜玉米(18%)、山药芋头(13%)全是碳水主食，千万别当不限量的绿叶蔬菜吃！",
            refPath = "好人松松/导读/食物避坑与定量速查.md",
            refAnchor = "nutrition-rates",
            videoUrl = "${V1_BASE}?t=1390",
            videoLabel = "▶ 视频 23:10",
        ),
        KnowledgeTip(
            id = "satiety-choice",
            badge = "按胃口选主食",
            quote = "减脂怕饿选高饱腹碳水（米饭/土豆/燕麦）；增肌吃不下练后大碳水，就用低饱腹碳水（面条/馒头/吐司/米粉）轻松吃够。",
            refPath = "好人松松/导读/视频精华与时间戳索引.md",
            refAnchor = "v3-diet-manual",
            videoUrl = "${V3_BASE}?t=3597",
            videoLabel = "▶ 视频 59:57",
        ),
        KnowledgeTip(
            id = "initial-weighing",
            badge = "初期定量建立目测",
            quote = "现在的机械是为了以后的灵活：初期称 1–2 周摸清常吃的一碗饭、一份菜多重，建立饮食基线后就能靠目测轻松控重。",
            refPath = "好人松松/问答/17-减脂问答汇总.md",
            refAnchor = "q4",
            videoUrl = "${V1_BASE}?t=2035",
            videoLabel = "▶ 视频 33:55",
        ),
    )

    fun dailyTipFor(date: LocalDate, offset: Int = 0): KnowledgeTip {
        val rawIdx = (date.toEpochDay().toInt() + offset) % DAILY_TIPS.size
        val idx = if (rawIdx < 0) rawIdx + DAILY_TIPS.size else rawIdx
        return DAILY_TIPS[idx]
    }

    /** Dynamic cardio recommendation sentence based on phase and body weight (Video 1 @ 11:08). */
    fun cardioGuidanceFor(phase: Phase, weightKg: java.math.BigDecimal?): String {
        if (phase == Phase.BULKING) {
            return "松松建议：增肌期默认不做有氧（0 kcal/周），无有氧配额一般不会饿；若有爱好/强迫有氧则查表填入。"
        }
        val w = weightKg?.toDouble()
        return when {
            w == null -> "松松建议：减脂 >80kg 默认不做；70–80kg 饿了再加；<70kg 建议每周约 2 小时有氧（不超过 4 小时/周）。"
            w >= 80.0 -> "松松建议（当前 ${weightKg.display()}kg ≥80kg）：大体重无有氧配额已较高，默认不做有氧（填 0），除非有强迫/爱好有氧。"
            w >= 70.0 -> "松松建议（当前 ${weightKg.display()}kg 属 70–80kg）：建议先不做有氧（填 0），试吃若觉得饿再每周加 1–2 小时有氧换取更多食量。"
            else -> "松松建议（当前 ${weightKg.display()}kg <70kg）：小体重基础代谢较低，建议每周做约 2 小时有氧（约 600–900 kcal/周）平摊到每天，吃得更舒服。"
        }
    }
}
