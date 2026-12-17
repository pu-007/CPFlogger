package com.cpflogger.app.domain

import java.math.BigDecimal
import java.time.LocalDate

data class KnowledgeTip(
    val id: String,
    val badge: String,
    val quote: String,
    val detail: String,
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
        KnowledgeTip(
            "weight-noise", "看懂体重曲线",
            "同样吃一碗饭，第二天的体重也会受水分和消化进度影响。",
            "肌肉和肝脏会把部分碳水存成糖原，同时储存水分。长距离运动后再补足主食，秤上的数字可能回升。试着起床上完厕所、早餐前称重，把这一周的平均值和上周比较。",
            BASIS, "reading-notes", "${V1_BASE}?t=282", "视频 04:42"),
        KnowledgeTip(
            "bmi-target", "BMI 怎么看",
            "BMI 用身高和体重描述体型，腰围和训练记录能补充更多细节。",
            "用体重公斤数除以身高米数的平方。比如 68 kg、1.70 m，BMI 约为 23.5。肌肉和脂肪都会计入体重，所以两个人的 BMI 相同，腰围也可能相差很大。量腰围时尽量固定位置和时间。",
            BASIS, "bmi"),
        KnowledgeTip(
            "cardio-choice", "从一次散步开始",
            "把散步接在午饭后面，更容易养成固定的运动习惯。",
            "先挑一条来回约 10 分钟的路线。走到呼吸稍快、能说完整句子但唱歌有点费劲，大致就是中等强度。等这一段走得轻松了，可以绕远一条街，或在晚饭后再走一趟。",
            BASIS, "reading-notes"),
        KnowledgeTip(
            "underreport-factor", "估餐系数怎么算",
            "外卖估餐可以留些余量，按包装和称重记的餐可以选「按原值」。",
            "例如一餐估出碳水 60 g、蛋白质 30 g、脂肪 10 g，共 450 kcal。用 1.2 倍系数，三项会一起变成 72、36、12 g，共 540 kcal。让 AI 报原始估值，系数留给记餐时处理。",
            BASIS, "calorie-scope", "${V1_BASE}?t=883", "视频 14:43"),
        KnowledgeTip(
            "hidden-oil", "一勺油的热量",
            "炒菜多用 10 g 油，整盘就多了约 90 kcal。",
            "脂肪每克提供约 9 kcal。两个人平分一盘用 20 g 油炒的茄子，若油都留在菜上，每人大约吃进 10 g。拍一张吃完后的盘底，能让估餐时看出还剩多少油汁。",
            FOOD, "fat-traps", "${V1_BASE}?t=1835", "视频 30:35"),
        KnowledgeTip(
            "fat-variety", "脂肪藏在哪里",
            "鸡蛋、牛奶和坚果里的脂肪，也算进一天的总量。",
            "一枚全蛋约有 5 g 脂肪，一杯 250 ml 全脂牛奶约有 8 g。两样放在一起，光脂肪就提供约 117 kcal。换成低脂奶时，看看包装上每 100 ml 的脂肪一栏再换算。",
            BASIS, "reading-notes"),
        KnowledgeTip(
            "meat-cut", "鸡腿怎么记",
            "带骨鸡腿拍张吃完后的照片，能看清剩了多少骨头和鸡皮。",
            "称重时可以用餐前重量减去剩下的骨头和皮。比如熟鸡腿重 180 g，吃完剩 50 g，实际吃下约 130 g。再按吃没吃皮选择对应的熟鸡腿肉数据，裹粉和酱汁单独考虑。",
            FOOD, "fat-traps", "${V1_BASE}?t=1568", "视频 26:08"),
        KnowledgeTip(
            "vegetables", "给一餐加点菜",
            "一碗面里加一把青菜、半个番茄，能多吃到纤维和不同的维生素。",
            "深绿色叶菜能提供叶酸，番茄、甜椒等蔬菜含有维生素 C。买菜时可以各挑一种。吃面容易很快又饿的话，试着再放个鸡蛋或几块豆腐，看看这顿饭能撑多久。",
            BASIS, "reading-notes"),
        KnowledgeTip(
            "post-workout", "练完吃什么",
            "练后的一顿家常饭，主食和蛋白质可以一起补。",
            "主食提供的碳水有助于恢复糖原，蛋白质给肌肉修复提供原料。马上要吃晚饭，可以选米饭、鸡肉和蔬菜。离正餐还早又有点饿，牛奶配香蕉也是方便的搭配。",
            BASIS, "reading-notes"),
        KnowledgeTip(
            "fruit-swap", "水果的份量",
            "比较水果和米饭的碳水，先称真正吃下去的那部分。",
            "假设一种水果每 100 g 可食部分含 12 g 碳水，吃 150 g 就有 18 g 碳水，约相当于 60 g 熟米饭的碳水。水果同时提供水分和纤维，削掉的皮和果核留在秤外。",
            FOOD, "nutrition-rates"),
        KnowledgeTip(
            "plant-protein", "豆谷搭配",
            "米饭和豆腐里的蛋白质，都可以计入这顿饭。",
            "谷物蛋白中的赖氨酸通常偏少，大豆能补上这部分。把豆腐加到盖饭里，或在早餐用豆浆配全麦面包，都是常见搭配。看豆浆包装时留意浓度，不同产品的蛋白质含量差别很大。",
            BASIS, "micro-nutrients", "${V3_BASE}?t=4330", "视频 72:10"),
        KnowledgeTip(
            "starchy-foods", "菜里的主食",
            "土豆、红薯和玉米都含淀粉，炒进菜里也要算碳水。",
            "一份土豆牛肉饭，若有 150 g 熟米饭和 100 g 土豆，按碳水率约 30% 和 18% 估，两样合起来约 63 g 碳水。估餐时分开描述土豆块和牛肉块各有多少。",
            FOOD, "nutrition-rates", "${V1_BASE}?t=1390", "视频 23:10"),
        KnowledgeTip(
            "satiety", "饱腹感从哪里来",
            "同样的碳水量，食物体积、纤维和蛋白质搭配都会影响饱腹感。",
            "可以做个早餐小比较。一天吃吐司配果汁，另一天把果汁换成完整水果，再配一枚鸡蛋。记下两次早餐的时间、份量和什么时候开始饿，看看哪种搭配更适合自己的上午。",
            BASIS, "reading-notes"),
        KnowledgeTip(
            "initial-weighing", "认识自己的饭碗",
            "给常用饭碗称一次半碗和满碗，以后看照片也能估个大概。",
            "把空碗放上秤，按去皮键归零。盛到平时的高度，读数若是 180 g，按熟米饭约 30% 碳水算就是 54 g。拍一张俯视、一张侧面，日后就有了自己的份量参照。",
            INDEX, "v1-tool", "${V1_BASE}?t=2035", "视频 33:55"),
        KnowledgeTip(
            "raw-cooked", "生重和熟重",
            "煮饭吸水，煎肉失水，查营养数据时要对上称重时的状态。",
            "假设 100 g 生米煮出 250 g 米饭，吃了其中 125 g，就相当于吃了 50 g 生米。手头只有生米包装时，用包装每 100 g 的数值乘 0.5，就能算出这碗饭的营养。",
            FOOD, "nutrition-rates"),
        KnowledgeTip(
            "food-label", "读懂营养表",
            "先找「每份」或「每 100 g」，再看整包到底有几份。",
            "一包酸奶净重 180 g，标签写每 100 g 含蛋白质 3.5 g。整包吃完就是 3.5 × 1.8，约 6.3 g。只吃半包就乘 0.9，碳水和脂肪也用同一个倍数。",
            BASIS, "recording-notes"),
        KnowledgeTip(
            "leftovers", "拍下剩了多少",
            "餐前拍全景，餐后用相同角度再拍一张，能看出实际吃下的份量。",
            "比如一盒饭吃完了肉，米饭剩三分之一，酱汁大多留在盒底。估餐时分别说明这三件事，比说「整份吃了七成」更清楚，因为米饭、肉和酱汁包含的营养不同。",
            BASIS, "recording-notes"),
        KnowledgeTip(
            "drinks", "饮料也有份量",
            "饮料标签常按每 100 ml 标示，喝了多少就按多少换算。",
            "一瓶 500 ml 的饮料每 100 ml 含 8 g 碳水，喝半瓶是 20 g 碳水，约 80 kcal。点奶茶时可以把杯型、甜度和珍珠等配料一起写进备注，方便下次比较。",
            BASIS, "reading-notes"),
        KnowledgeTip(
            "target-remainder", "余量和缺口",
            "目标余量看今天还能安排多少，计划缺口看目标与维持消耗相差多少。",
            "假设维持消耗约 2200 kcal，目标 1800 kcal，午饭后累计记了 1200 kcal。今天还剩 600 kcal 可以安排，计划缺口是 400 kcal。晚饭记入后，余量会跟着更新。",
            BASIS, "energy-balance"),
        KnowledgeTip(
            "deficit-default", "计划缺口怎么算",
            "减脂目标从估计的维持消耗中减去一部分，默认比例是 20%。",
            "以每天维持消耗 2000 kcal 为例，20% 对应 400 kcal，目标是 1600 kcal。把比例改为 15%，目标就变成 1700 kcal。回看几周的体重、饥饿感和训练恢复，再决定是否调整。",
            BASIS, "energy-balance"),
        KnowledgeTip(
            "maintenance", "一天的消耗",
            "从通勤走路到晚饭后收拾厨房，日常活动也会消耗能量。",
            "基础代谢是身体在静息状态下维持基本功能所需的能量。再加上日常活动、运动和消化食物等消耗，才接近全天的总量。通勤从骑车换成开车时，可以回头看看活动预估是否还合适。",
            BASIS, "bmr-tdee"),
        KnowledgeTip(
            "blank-days", "读懂趋势图",
            "趋势线的空白代表当天没记餐，平均值只算有记录的日子。",
            "比如三天里第一天记了 1800 kcal，第二天留空，第三天记了 1600 kcal，平均是 1700 kcal。只记了一顿早餐的日子也会参与平均，比较两周时可以先看看各天是否记全。",
            BASIS, "recording-notes"),
        KnowledgeTip(
            "continuity", "忙时怎么记",
            "来不及估一整餐时，先拍下餐盘和时间，晚点再补。",
            "照片里放一双筷子或常用勺子作大小参照。另拍一张侧面看饭堆高度，吃完补拍剩菜。补记时打开对应日期，填入整餐估值，点时钟就能改回实际用餐时间。",
            BASIS, "recording-notes"),
        KnowledgeTip(
            "over-target", "看一周的节奏",
            "偶尔一餐丰盛，放到整周里看，变化往往小得多。",
            "如果有一天比目标多 210 kcal，另外六天刚好达到目标，平均每天只多 30 kcal。下一餐照常吃，复盘时可以看看聚餐、加班或睡眠和食量之间有什么联系。",
            BASIS, "reading-notes"),
        KnowledgeTip(
            "weekly-cardio", "周末复盘",
            "把本周实际运动时长加起来，能帮你安排下周的运动。",
            "比如周二快走 30 分钟、周四骑车 40 分钟、周日游泳 30 分钟，本周合计 100 分钟。下周要出差，就按能抽出的时间重新预估，新的安排从周一开始。",
            BASIS, "weekly-cardio"),
        KnowledgeTip(
            "cardio-not-double", "额外运动怎么算",
            "估算额外有氧时，先看看哪些活动已经算进日常消耗。",
            "比如通勤步行一直算在日常活动里，今天又专门快走了 30 分钟，就把多走的这段计入有氧。用手表记录时可以看这次运动的活动热量，全天总消耗里还包含静息消耗。",
            BASIS, "weekly-cardio"),
        KnowledgeTip(
            "weekly-average", "有氧为什么按周算",
            "每周预估的有氧消耗分成七份，方便每天安排饮食。",
            "比如一周骑车三次，每次预计额外消耗 210 kcal，一周共 630 kcal，日均就是 90 kcal。周三休息时目标里也包含这份平均值，周四骑车时沿用同一份预算。",
            BASIS, "weekly-cardio"),
        KnowledgeTip(
            "history", "回看之前的目标",
            "日记会记住当天的目标，每餐也会保留当时用的修正系数。",
            "比如午餐按 1.2 倍记了 50 g 原始碳水，入账是 60 g。下午把新餐系数改成 1.1，晚餐同样的份量会记 55 g。点开午餐，仍能看到当时采用的倍数。",
            BASIS, "recording-notes"),
        KnowledgeTip(
            "notes", "给数字加点线索",
            "在备注里顺手记下什么时候饿，能帮你找到更合适的进餐节奏。",
            "试着写一行「七点吃早餐，十点开始饿，昨晚睡了六小时」。下次换了早餐或早睡一小时，也记一行。几天后把份量、睡眠和饥饿时间放在一起看，比较容易发现规律。",
            BASIS, "recording-notes"),
        KnowledgeTip(
            "fiber", "给早餐加点纤维",
            "把一部分精制主食换成全谷物，是增加膳食纤维的简单办法。",
            "白米里先掺一小把糙米，早餐也可以在酸奶里加一勺燕麦和几块水果。纤维能吸水，其中一部分还会被肠道细菌发酵。逐渐增加份量并喝够水，肠胃更容易适应。",
            BASIS, "micro-nutrients"),
        KnowledgeTip(
            "salt-water", "吃咸后的体重",
            "吃完较咸的火锅，第二天体重上升，常有一部分来自水分。",
            "盐分会影响体液平衡，也容易让人口渴。汤底、蘸料和加工肉丸都是一餐中常见的盐分来源。记火锅时补一句喝了几碗汤、用了多少蘸料，过几天再看看晨起体重的变化。",
            BASIS, "reading-notes"),
        KnowledgeTip(
            "tool-limits", "从单品算到整餐",
            "用换算工具找份量，再把配菜、油和酱汁一起记进整餐。",
            "想从米饭吃到约 45 g 碳水，按熟米饭约 30% 的碳水率换算，需要约 150 g。配上番茄炒蛋，鸡蛋会带来蛋白质和脂肪，炒菜油也要算，米饭本身还含少量蛋白质。",
            FOOD, "nutrition-rates"),
    )

    fun dailyTipFor(date: LocalDate, offset: Int = 0): KnowledgeTip =
        DAILY_TIPS[Math.floorMod(date.toEpochDay() + offset.toLong(), DAILY_TIPS.size.toLong()).toInt()]

    fun cardioGuidanceFor(phase: Phase, weightKg: BigDecimal?): String {
        val context = weightKg?.let { "可按 ${it.display()} kg 查表。" }.orEmpty()
        return "${phase.label}期间也可按体能与喜好安排有氧。${context}先估计能坚持的每周时长，周末再复盘实际完成量。"
    }
}
