package com.cpflogger.app.data

import android.content.Context
import com.cpflogger.app.domain.FuzzyMatcher
import com.cpflogger.app.domain.Phase
import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP

data class ReferenceSheetMeta(
    val path: String,
    val title: String,
    val category: String,
    val sheetNumber: Int?,
    val phaseTag: String?,
    val slotKey: String?,
    val slotLabel: String?,
)

data class ReferenceDocument(
    val meta: ReferenceSheetMeta,
    val programMarkdown: String,
    val userNote: String,
)

data class ReferenceSearchHit(
    val meta: ReferenceSheetMeta,
    val sectionHeading: String,
    val anchor: String?,
    val snippet: String,
    val score: Int = 0,
)

data class MealSlotPlanCard(
    val title: String,
    val dayTypeLabel: String, // "力训日" / "休息日" / "每日"
    val carbPct: BigDecimal?,
    val proteinPct: BigDecimal?,
    val tips: List<String>,
    val carbOptions: String,
    val proteinOptions: String,
    val extraNotes: List<String>,
)

object ReferenceCatalog {
    val ALL_SHEETS: List<ReferenceSheetMeta> = listOf(
        ReferenceSheetMeta("好人松松/README.md", "导读与总目录（19表全览）", "导读", 0, null, null, null),
        ReferenceSheetMeta("好人松松/导读/视频精华与时间戳索引.md", "视频精华：4 部核心视频字幕要点与时间戳直达", "导读", null, null, null, null),
        ReferenceSheetMeta("好人松松/导读/食物避坑与定量速查.md", "食物避坑、外卖法则与固定克数速查", "导读", null, null, null, null),
        ReferenceSheetMeta("好人松松/计算依据/公式与口径对照.md", "计算依据：原表公式与整餐估算对照", "计算依据", null, null, null, null),
        ReferenceSheetMeta("好人松松/减脂/01-早饭后练-早起版.md", "表 1：减脂 · 早饭后练（早起版）", "减脂", 1, "CUTTING", "early_morning", "早起早饭后"),
        ReferenceSheetMeta("好人松松/减脂/02-早饭后练-晚起版.md", "表 2：减脂 · 早饭后练（晚起版）", "减脂", 2, "CUTTING", "late_morning", "晚起早饭后"),
        ReferenceSheetMeta("好人松松/减脂/03-午饭前练.md", "表 3：减脂 · 午饭前练", "减脂", 3, "CUTTING", "before_lunch", "午饭前"),
        ReferenceSheetMeta("好人松松/减脂/04-午饭后练.md", "表 4：减脂 · 午饭后练", "减脂", 4, "CUTTING", "after_lunch", "午饭后"),
        ReferenceSheetMeta("好人松松/减脂/05-晚饭前练.md", "表 5：减脂 · 晚饭前练", "减脂", 5, "CUTTING", "before_dinner", "晚饭前"),
        ReferenceSheetMeta("好人松松/减脂/06-晚饭后练.md", "表 6：减脂 · 晚饭后练", "减脂", 6, "CUTTING", "after_dinner", "晚饭后"),
        ReferenceSheetMeta("好人松松/减脂/07-夜里练.md", "表 7：减脂 · 夜里练", "减脂", 7, "CUTTING", "night", "夜里练"),
        ReferenceSheetMeta("好人松松/减脂/08-无力训者.md", "表 8：减脂 · 无力训者", "减脂", 8, "CUTTING", "no_lift", "无力训"),
        ReferenceSheetMeta("好人松松/增肌/09-早饭后练-早起版.md", "表 9：增肌 · 早饭后练（早起版）", "增肌", 9, "BULKING", "early_morning", "早起早饭后"),
        ReferenceSheetMeta("好人松松/增肌/10-早饭后练-晚起版.md", "表 10：增肌 · 早饭后练（晚起版）", "增肌", 10, "BULKING", "late_morning", "晚起早饭后"),
        ReferenceSheetMeta("好人松松/增肌/11-午饭前练.md", "表 11：增肌 · 午饭前练", "增肌", 11, "BULKING", "before_lunch", "午饭前"),
        ReferenceSheetMeta("好人松松/增肌/12-午饭后练.md", "表 12：增肌 · 午饭后练", "增肌", 12, "BULKING", "after_lunch", "午饭后"),
        ReferenceSheetMeta("好人松松/增肌/13-晚饭前练.md", "表 13：增肌 · 晚饭前练", "增肌", 13, "BULKING", "before_dinner", "晚饭前"),
        ReferenceSheetMeta("好人松松/增肌/14-晚饭后练.md", "表 14：增肌 · 晚饭后练", "增肌", 14, "BULKING", "after_dinner", "晚饭后"),
        ReferenceSheetMeta("好人松松/增肌/15-夜里练.md", "表 15：增肌 · 夜里练", "增肌", 15, "BULKING", "night", "夜里练"),
        ReferenceSheetMeta("好人松松/有氧/16-有氧热量消耗.md", "表 16：每小时有氧运动的热量消耗", "有氧", 16, null, null, null),
        ReferenceSheetMeta("好人松松/问答/17-减脂问答汇总.md", "表 17：减脂 · 问答汇总（26问全解）", "问答", 17, null, null, null),
        ReferenceSheetMeta("好人松松/问答/18-增肌问答汇总.md", "表 18：增肌 · 问答汇总（18问全解）", "问答", 18, null, null, null),
    )

    fun findByPath(path: String): ReferenceSheetMeta =
        ALL_SHEETS.find { it.path == path } ?: ALL_SHEETS.first()

    fun findPlanSheet(phaseTag: String, slotKey: String): ReferenceSheetMeta? =
        ALL_SHEETS.find { it.phaseTag == phaseTag && it.slotKey == slotKey }
            ?: ALL_SHEETS.firstOrNull { it.phaseTag == phaseTag }

    /** Filter sheets matching user's current phase & lifting habit for fast discovery. */
    fun recommendedSheetsFor(phase: Phase?, hasLifting: Boolean?): List<ReferenceSheetMeta> {
        val phaseTag = phase?.name
        return ALL_SHEETS.filter { meta ->
            when {
                meta.sheetNumber == null -> true // Guides & formulas always helpful
                meta.sheetNumber == 16 -> true // Cardio
                meta.sheetNumber == 17 -> phase != Phase.BULKING
                meta.sheetNumber == 18 -> phase == Phase.BULKING
                meta.sheetNumber == 8 -> phase != Phase.BULKING && hasLifting != true
                meta.sheetNumber in 1..15 -> {
                    val phaseOk = phaseTag == null || meta.phaseTag == phaseTag
                    val liftOk = if (hasLifting == false && phase != Phase.BULKING) meta.slotKey == "no_lift"
                    else if (hasLifting == true) meta.slotKey != "no_lift"
                    else true
                    phaseOk && liftOk
                }
                else -> false
            }
        }
    }

    fun resolveRelativePath(currentPath: String, relHref: String): String {
        val baseSegments = currentPath.split('/').dropLast(1).toMutableList()
        for (seg in relHref.substringBefore('#').split('/')) {
            when (seg) {
                "", "." -> Unit
                ".." -> if (baseSegments.isNotEmpty()) baseSegments.removeAt(baseSegments.lastIndex)
                else -> baseSegments.add(seg)
            }
        }
        return baseSegments.joinToString("/")
    }

    fun resolveRelativeLink(currentPath: String, href: String): Pair<String, String?>? {
        if (href.startsWith("http://") || href.startsWith("https://")) return null
        val anchor = href.substringAfter('#', "").ifBlank { null }
        val relFile = href.substringBefore('#')
        if (relFile.isBlank()) return currentPath to anchor
        val targetPath = resolveRelativePath(currentPath, relFile)
        return if (ALL_SHEETS.any { it.path == targetPath }) targetPath to anchor else null
    }

    private val CARB_PCT_REGEX = Regex("碳水\\s*__\\s*g（全天([0-9.]+)%([^）]*)）")
    private val PROT_PCT_REGEX = Regex("蛋白质\\s*__\\s*g（全天([0-9.]+)%([^）]*)）")
    private val ANY_CARB_PCT = Regex("碳水[^（]*（全天([0-9.]+)%")
    private val ANY_PROT_PCT = Regex("蛋白质[^（]*（全天([0-9.]+)%")

    /**
     * Extracts structured meal-slot cards from Sheets 1–15 so the UI can render rich, intuitive
     * visual cards with live personal gram conversions instead of a wall of plain bullets.
     */
    fun extractMealSlotCards(markdown: String, filterMode: Int): List<MealSlotPlanCard> {
        val cards = mutableListOf<MealSlotPlanCard>()
        var currentSectionDayType = ""
        var title: String? = null
        var carbPct: BigDecimal? = null
        var protPct: BigDecimal? = null
        val tips = mutableListOf<String>()
        var carbOpt = ""
        var protOpt = ""
        val extraNotes = mutableListOf<String>()

        fun flush() {
            val t = title ?: return
            val include = when (filterMode) {
                1 -> currentSectionDayType != "休息日"
                2 -> currentSectionDayType != "力训日"
                else -> true
            }
            if (include && currentSectionDayType.isNotEmpty()) {
                cards += MealSlotPlanCard(
                    title = t,
                    dayTypeLabel = currentSectionDayType,
                    carbPct = carbPct,
                    proteinPct = protPct,
                    tips = tips.toList(),
                    carbOptions = carbOpt,
                    proteinOptions = protOpt,
                    extraNotes = extraNotes.toList(),
                )
            }
            title = null
            carbPct = null
            protPct = null
            tips.clear()
            carbOpt = ""
            protOpt = ""
            extraNotes.clear()
        }

        for (rawLine in markdown.lines()) {
            val line = rawLine.trim()
            if (line.startsWith("## ")) {
                flush()
                currentSectionDayType = when {
                    line.contains("力训日分餐") -> "力训日"
                    line.contains("休息日分餐") -> "休息日"
                    line.contains("每日分餐") || line.contains("每日饮食") -> "每日"
                    else -> ""
                }
                continue
            }
            if (currentSectionDayType.isEmpty()) continue
            if (line.startsWith("#### ")) {
                flush()
                title = line.removePrefix("#### ").trim()
                continue
            }
            if (title != null && line.startsWith("- ")) {
                val body = line.removePrefix("- ").trim()
                when {
                    body.startsWith("**本餐配额占比**") -> {
                        ANY_CARB_PCT.find(body)?.groupValues?.get(1)?.toBigDecimalOrNull()?.let { carbPct = it }
                        ANY_PROT_PCT.find(body)?.groupValues?.get(1)?.toBigDecimalOrNull()?.let { protPct = it }
                    }
                    body.startsWith("**用餐提示**") -> tips += body.substringAfter("**：", body.substringAfter("**:", "")).trim()
                    body.startsWith("**等价碳水") -> carbOpt = body.substringAfter("**：", body.substringAfter("**:", "")).trim()
                    body.startsWith("**等价蛋白质") -> protOpt = body.substringAfter("**：", body.substringAfter("**:", "")).trim()
                    body.startsWith("**补充说明**") -> extraNotes += body.substringAfter("**：", body.substringAfter("**:", "")).trim()
                }
            }
        }
        flush()
        return cards
    }

    fun substitutePersonalQuota(
        line: String,
        carbsQuota: BigDecimal?,
        proteinQuota: BigDecimal?,
    ): String {
        var result = line
        if (carbsQuota != null && carbsQuota.signum() > 0) {
            result = CARB_PCT_REGEX.replace(result) { m ->
                val pct = m.groupValues[1].toBigDecimalOrNull()
                val suffix = m.groupValues[2]
                if (pct != null) {
                    val g = (carbsQuota * pct).movePointLeft(2)
                    val riceG = (g * BigDecimal("10")).divide(BigDecimal("3"), 0, HALF_UP) // 熟米饭 30%
                    "碳水 **${g.setScale(0, HALF_UP)} g**（全天${m.groupValues[1]}%$suffix · 约 ${riceG}g 熟米饭）"
                } else m.value
            }
        }
        if (proteinQuota != null && proteinQuota.signum() > 0) {
            result = PROT_PCT_REGEX.replace(result) { m ->
                val pct = m.groupValues[1].toBigDecimalOrNull()
                val suffix = m.groupValues[2]
                if (pct != null) {
                    val g = (proteinQuota * pct).movePointLeft(2)
                    val meatG = (g * BigDecimal("4")).setScale(0, HALF_UP) // 熟瘦肉 25%
                    "蛋白质 **${g.setScale(0, HALF_UP)} g**（全天${m.groupValues[1]}%$suffix · 约 ${meatG}g 熟瘦肉）"
                } else m.value
            }
        }
        return result
    }
}

class ReferenceRepository(
    private val context: Context,
    private val journal: Journal,
) {
    private val cache = mutableMapOf<String, String>()

    @Synchronized
    fun readBundledRaw(path: String): String = cache.getOrPut(path) {
        context.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    fun loadDocument(path: String): ReferenceDocument {
        val meta = ReferenceCatalog.findByPath(path)
        val raw = readBundledRaw(meta.path)
        val program = SplitBoundary.splitOrNull(raw)?.programZone ?: raw
        val userNote = journal.loadReferenceUserNote(meta.path)
        return ReferenceDocument(meta, program, userNote)
    }

    fun saveUserNote(path: String, note: String) {
        val meta = ReferenceCatalog.findByPath(path)
        val raw = readBundledRaw(meta.path)
        journal.saveReferenceUserCopy(meta.path, raw, note)
    }

    /** Fuzzy search across all bundled reference sheets, ranked by relevance score. */
    fun searchAll(query: String): List<ReferenceSearchHit> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val hits = mutableListOf<ReferenceSearchHit>()

        for (meta in ReferenceCatalog.ALL_SHEETS) {
            val raw = runCatching { readBundledRaw(meta.path) }.getOrNull() ?: continue
            val program = SplitBoundary.splitOrNull(raw)?.programZone ?: raw
            var currentHeading = meta.title
            var currentAnchor: String? = null
            var sheetHits = 0

            val titleScore = FuzzyMatcher.score(meta.title, q)
            if (titleScore > 0) {
                hits += ReferenceSearchHit(meta, meta.title, null, "直达章节：${meta.title}", titleScore + 40)
                sheetHits++
            }

            for (line in program.lines()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("<!-- cpf:anchor=") && trimmed.endsWith("-->")) {
                    currentAnchor = trimmed.removePrefix("<!-- cpf:anchor=").removeSuffix("-->").trim()
                    continue
                }
                if (trimmed.startsWith("<!--") || trimmed.startsWith("![")) continue
                if (trimmed.startsWith("#")) {
                    currentHeading = trimmed.trimStart('#').trim()
                    val hScore = FuzzyMatcher.score(currentHeading, q)
                    if (hScore > 0) {
                        hits += ReferenceSearchHit(meta, currentHeading, currentAnchor, "章节标题：$currentHeading", hScore + 25)
                        sheetHits++
                        if (sheetHits >= 6) break
                        continue
                    }
                }
                if (trimmed.isNotEmpty()) {
                    val lineScore = FuzzyMatcher.score(trimmed, q)
                    if (lineScore > 0) {
                        val cleanSnippet = trimmed.replace("**", "").take(115)
                        if (hits.none { it.meta.path == meta.path && it.sectionHeading == currentHeading && it.snippet == cleanSnippet }) {
                            hits += ReferenceSearchHit(
                                meta = meta,
                                sectionHeading = currentHeading,
                                anchor = currentAnchor,
                                snippet = cleanSnippet,
                                score = lineScore,
                            )
                            sheetHits++
                        }
                        if (sheetHits >= 6) break
                    }
                }
            }
        }
        return hits.sortedByDescending { it.score }.take(60)
    }
}
