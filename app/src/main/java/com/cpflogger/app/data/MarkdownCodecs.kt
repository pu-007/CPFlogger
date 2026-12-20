package com.cpflogger.app.data

import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.UUID

internal fun parseKvComment(line: String, expectedTag: String): Map<String, String>? {
    val prefix = "<!-- cpf:$expectedTag "
    if (!line.startsWith(prefix) || !line.endsWith(" -->")) return null
    val body = line.removePrefix(prefix).removeSuffix(" -->").trim()
    if (body.isEmpty()) return emptyMap()
    return body.split(Regex("\\s+")).mapNotNull { token ->
        val idx = token.indexOf('=')
        if (idx <= 0) null else token.substring(0, idx) to token.substring(idx + 1)
    }.toMap()
}

internal fun b64Encode(text: String): String =
    Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8)).ifEmpty { "_" }

internal fun b64Decode(token: String): String =
    if (token == "_" || token.isEmpty()) "" else Base64.getDecoder().decode(token).decodeToString()

internal fun escapeInlineMd(text: String): String =
    text.map { if (it.isISOControl()) " " else if (it in "\\`*_{}[]<>()#!|~&") "\\$it" else it.toString() }.joinToString("")

internal fun parseMacrosSlash(text: String): Macros =
    Macros(text.split('/').map(String::toBigDecimal))

object ReferenceMarkdown {
    private const val HEADER = "<!-- cpf:reference-copy-v2 -->"
    private const val BOUNDARY = "<!-- cpf:begin-personal-note -->"

    fun body(bundled: String): String = bundled.trimEnd().removeSuffix("\n---").trimEnd()

    fun encode(bundled: String, note: String): String =
        "$HEADER\n${body(bundled)}\n\n$BOUNDARY\n$note"

    fun note(copy: String): String {
        if (!copy.startsWith(HEADER)) return SplitBoundary.split(copy).userNoteZone
        val boundary = Regex("(?m)^<!-- cpf:begin-personal-note -->\\r?\\n").find(copy)
            ?: error("缺少指南批注边界")
        return copy.substring(boundary.range.last + 1)
    }
}

object DayMarkdown {

    data class DecodedDay(
        val day: Day,
        val checksumMatches: Boolean,
    )

    fun encode(day: Day): String {
        val bodyWithoutMeta = renderProgramBody(day)
        val sum = SplitBoundary.checksum(bodyWithoutMeta)
        val target = day.target
        val meta = buildString {
            append("<!-- cpf:day-v3")
            if (day.skipped.isNotEmpty()) append(" skipped=${day.skipped.joinToString(",")}")
            append(" date=${day.date}")
            append(" tz=${ZoneId.systemDefault().id}")
            append(" factor=${day.factor.stripTrailingZeros().toPlainString()}")
            append(" phase=${day.phase?.name ?: "_"}")
            append(" dayType=${day.dayType?.name ?: "_"}")
            append(" targetMode=${target?.mode?.name ?: "_"}")
            append(" targetKcal=${target?.kcal?.stripTrailingZeros()?.toPlainString() ?: "_"}")
            append(" quotas=${target?.quotas?.input() ?: "_"}")
            append(" shares=${target?.manualShares?.input() ?: "_"}")
            append(" heightCm=${day.body?.heightCm?.stripTrailingZeros()?.toPlainString() ?: "_"}")
            append(" weightKg=${day.body?.weightKg?.stripTrailingZeros()?.toPlainString() ?: "_"}")
            append(" measuredOn=${day.body?.measuredOn ?: "_"}")
            append(" formulaVer=${day.formulaVersion}")
            day.energyEstimate?.let { estimate ->
                append(" energyBmr=${estimate.bmr.toPlainString()}")
                append(" energyRest=${estimate.restMaintenance.toPlainString()}")
                append(" energyTraining=${estimate.trainingMaintenance.toPlainString()}")
                estimate.plannedCardio?.let { append(" energyCardio=${it.toPlainString()}") }
            }
            if (day.cardio.isNotEmpty()) append(" exercise=${day.cardio.joinToString(",") { it.encode() }}")
            day.weeklyCardioReview?.let { review ->
                append(" cardioPlanned=${review.plannedKcal.toPlainString()}")
                append(" cardioMinutes=${review.actualMinutes}")
                append(" cardioActual=${review.actualKcal?.toPlainString() ?: "_"}")
                append(" cardioNextMinutes=${review.nextMinutes ?: "_"}")
                append(" cardioNextKcal=${review.nextKcal?.toPlainString() ?: "_"}")
            }
            append(" checksum=$sum")
            append(" -->")
        }
        return buildString {
            appendLine(meta)
            append(bodyWithoutMeta)
            appendLine("---")
            append(day.note)
        }
    }

    private fun renderProgramBody(day: Day): String = buildString {
        val target = day.target
        appendLine("# ${day.date.withWeekday()}")
        day.skipped.forEach { appendLine("- ${it.label} · 跳过") }
        appendLine()
        appendLine("## 已摄入 ${day.total.kcal.display(0)} / ${target?.kcal?.display(0) ?: "—"} kcal · ${percent(day.total.kcal, target?.kcal)}")
        appendLine()
        val phaseLine = buildList {
            day.phase?.let { add(it.label) }
            day.dayType?.let { add(it.label) }
            add("新餐估算 ×${day.factor.display(2)}")
        }.joinToString(" · ")
        appendLine("- $phaseLine")
        day.cardio.forEach { entry -> appendLine("- 有氧 · ${entry.kind} ${if (entry.minutes > 0) "${entry.minutes} 分钟" else ""} +${entry.kcal} kcal") }
        day.body?.let { b ->
            appendLine("- 身高 ${b.heightCm.display()} cm · 体重 ${b.weightKg.display()} kg · BMI ${b.bmi.display()} · 实测 ${b.measuredOn}")
        }
        day.weeklyCardioReview?.let { review ->
            appendLine("- 本周有氧复盘 · 实际 ${review.actualMinutes} 分钟 · 估计消耗 ${review.actualKcal?.display(0) ?: "未填"} kcal")
            appendLine("- 下周有氧计划 · ${review.nextMinutes ?: "未调整"} 分钟 · ${review.nextKcal?.display(0) ?: "未调整"} kcal")
            appendLine("- 复盘不改变本周已保存的目标和热量缺口，下周计划从周一生效。")
        }
        val targetRatioPart = if (target != null) "${target.ratioDisplay}（${target.mode.badge}）" else "—"
        appendLine("- 目标供能比 $targetRatioPart · 实际供能比 ${day.total.ratio}")
        NUTRIENT_LABELS.forEachIndexed { i, label ->
            val eaten = day.total.grams[i].display()
            val quota = target?.quota?.get(i)
            appendLine("- $label $eaten / ${quota?.display() ?: "—"} g · ${percent(day.total.grams[i], quota)}")
        }
        appendLine()
        appendLine("## 餐次")
        appendLine()
        for (meal in day.meals) {
            val noteToken = b64Encode(meal.note)
            val extrasSeg = meal.extras.toInputSegment()
            val extrasAttr = if (extrasSeg.isNotEmpty()) " extras=${b64Encode(extrasSeg)}" else ""
            val at = meal.at(day.date)
            appendLine("<!-- cpf:meal-v3 id=${meal.id} at=${at.toOffsetDateTime()} tz=${meal.zone.id} slot=${meal.slot} training=${meal.training} factor=${meal.factor} exact=${meal.isExactWeight} note=$noteToken$extrasAttr${meal.libraryId?.let { " libraryId=$it servings=${meal.servings}" }.orEmpty()}${if (meal.photos.isEmpty()) "" else " photos=${meal.photos.joinToString(",")}"} -->")
            val notePart = if (meal.note.isBlank()) {
                if (meal.isExactWeight) "按原值 ×1.00" else "估算 ×${meal.factor.display(2)}"
            } else {
                escapeInlineMd(meal.note) + if (meal.isExactWeight) " · 按原值 ×1.00" else ""
            }
            appendLine("### ${meal.time} ${meal.slot.label} · ${meal.adjusted.kcal.display(0)} kcal · $notePart · ${day.portions(meal)}")
            meal.items.forEach { appendItem(it, meal.id) }
            appendLine("  - 原始 ${meal.raw.displaySlash()} g · ${meal.raw.kcal.display(0)} kcal · ×${meal.factor.display(2)} → ${meal.adjusted.displaySlash()} g · ${meal.adjusted.kcal.display(0)} kcal（供能比 ${meal.adjusted.ratio}）")
            meal.photos.forEach { appendLine("  - [餐食照片](../../../attachments/$it.jpg)") }
            day.details(meal).forEach { appendLine("  - $it") }
            if (!meal.extras.isEmpty) {
                appendLine("  - 微营养与油盐：${escapeInlineMd(extrasSeg)}")
            }
        }
        if (day.intakes.isNotEmpty()) appendLine("## 补剂")
        day.intakes.forEach { intake ->
            appendLine("<!-- cpf:intake id=${intake.id} at=${intake.taken} meal=${intake.mealId ?: "_"} ${intake.item.fields()} -->")
            appendLine("- ${intake.taken.toLocalTime()} · ${intake.item.description()}")
        }
        appendLine()
    }

    fun decodeWithCheck(text: String): DecodedDay {
        val split = SplitBoundary.split(text)
        val lines = split.programZone.lines()
        val firstComment = lines.firstOrNull { it.startsWith("<!-- cpf:") }
            ?: throw IllegalArgumentException("缺少 cpf 元数据头")
        require(firstComment.startsWith("<!-- cpf:day-v3 ") && firstComment == lines.first()) { "不支持此日记版本，已保留原件" }
        return decodeV3(lines, split.programZone, split.userNoteZone)
    }

    fun decode(text: String): Day = decodeWithCheck(text).day

    private fun decodeV3(lines: List<String>, programZone: String, userNote: String): DecodedDay {
        val head = requireNotNull(parseKvComment(lines.first(), "day-v3"))
        val date = LocalDate.parse(requireNotNull(head["date"]))
        val factor = requireNotNull(head["factor"]).toBigDecimal().also { require(it.signum() > 0) }
        val phase = head["phase"]?.takeIf { it != "_" }?.let(Phase::valueOf)
        val dayType = head["dayType"]?.takeIf { it != "_" }?.let(DayType::valueOf)
        val mode = head["targetMode"]?.takeIf { it != "_" }?.let(TargetMode::valueOf) ?: TargetMode.MANUAL_RATIO
        val targetKcal = head["targetKcal"]?.takeIf { it != "_" }?.toBigDecimal()
        val quotas = head["quotas"]?.takeIf { it != "_" }?.let(::parseMacrosSlash)
        val shares = head["shares"]?.takeIf { it != "_" }?.let(::parseMacrosSlash)
        val target = when {
            targetKcal != null && quotas != null -> Target(targetKcal, quotas, mode, shares)
            targetKcal != null && shares != null -> Target.fromRatio(targetKcal, shares, mode)
            else -> null
        }
        val heightCm = head["heightCm"]?.takeIf { it != "_" }?.toBigDecimal()
        val weightKg = head["weightKg"]?.takeIf { it != "_" }?.toBigDecimal()
        val measuredOn = head["measuredOn"]?.takeIf { it != "_" }?.let(LocalDate::parse)
        val body = if (heightCm != null && weightKg != null) {
            BodyProfile(heightCm, weightKg, measuredOn ?: date)
        } else null

        val rows = lines.drop(1).filter { it.startsWith("<!-- cpf:") }
        require(rows.all { it.substringAfter("cpf:").substringBefore(' ') in setOf("item", "intake", "meal-v3") }) { "不支持此记录版本" }
        val grouped = rows.itemsByParent().toMutableMap()
        val intakes = rows.filter { it.startsWith("<!-- cpf:intake ") }.map { line ->
            val fields = requireNotNull(parseKvComment(line, "intake"))
            Intake(fields.item(), java.time.ZonedDateTime.parse(fields.getValue("at")), fields.optionalId("meal"), UUID.fromString(fields.getValue("id")))
        }
        val meals = rows.filter { it.startsWith("<!-- cpf:meal-v3 ") }.map { line ->
            val kv = requireNotNull(parseKvComment(line, "meal-v3"))
            val at = java.time.OffsetDateTime.parse(kv.getValue("at"))
            val zone = ZoneId.of(kv.getValue("tz"))
            require(zone.rules.isValidOffset(at.toLocalDateTime(), at.offset))
            val parts = requireNotNull(grouped.remove(UUID.fromString(kv.getValue("id")))) { "餐次缺少明细" }
            val extrasRaw = kv["extras"]?.let(::b64Decode).orEmpty()
            Meal(
                raw = parts.totalCpf(), items = parts,
                note = b64Decode(kv["note"] ?: "_"),
                time = at.toLocalTime(), actualDate = at.toLocalDate().takeUnless { it == date },
                slot = MealSlot.valueOf(kv.getValue("slot")), training = TrainingTag.valueOf(kv.getValue("training")),
                offset = at.offset.takeIf { zone.rules.getValidOffsets(at.toLocalDateTime()).size > 1 },
                factor = requireNotNull(kv["factor"]).toBigDecimal(),
                isExactWeight = kv["exact"]?.toBooleanStrictOrNull() ?: (kv["factor"]?.toBigDecimal()?.compareTo(BigDecimal.ONE) == 0),
                id = UUID.fromString(requireNotNull(kv["id"])),
                zone = zone,
                extras = parseMealExtras(extrasRaw),
                libraryId = kv["libraryId"]?.let(UUID::fromString),
                servings = kv["servings"]?.toBigDecimal() ?: BigDecimal.ONE,
                photos = kv["photos"]?.split(',')?.map(UUID::fromString).orEmpty(),
            )
        }
        require(grouped.isEmpty()) { "食物明细没有对应餐次" }
        val day = Day(
            date = date,
            intakes = intakes, skipped = head["skipped"]?.split(',')?.map(MealSlot::valueOf)?.toSet().orEmpty(),
            meals = meals.sortedWith(compareBy<Meal> { it.at(date).toInstant() }.thenBy { it.id.toString() }),
            note = userNote,
            target = target,
            factor = factor,
            phase = phase,
            dayType = dayType,
            body = body,
            formulaVersion = head["formulaVer"] ?: "songsong-1.0",
            energyEstimate = listOf("energyBmr", "energyRest", "energyTraining")
                .mapNotNull { head[it]?.toBigDecimalOrNull()?.takeIf { amount -> amount.signum() > 0 } }
                .takeIf { it.size == 3 }?.let { EnergyEstimate(it[0], it[1], it[2],head["energyCardio"]?.toBigDecimal()) },
            cardio = head["exercise"]?.split(',')?.map(CardioEntry::decode).orEmpty(),
            weeklyCardioReview = head["cardioMinutes"]?.toInt()?.let { minutes ->
                WeeklyCardioReview(
                    plannedKcal = requireNotNull(head["cardioPlanned"]).toBigDecimal(),
                    actualMinutes = minutes,
                    actualKcal = head["cardioActual"]?.takeIf { it != "_" }?.toBigDecimal(),
                    nextMinutes = head["cardioNextMinutes"]?.takeIf { it != "_" }?.toInt(),
                    nextKcal = head["cardioNextKcal"]?.takeIf { it != "_" }?.toBigDecimal(),
                )
            },
            isPersisted = true,
        )
        val recordedSum = head["checksum"]
        val bodyAfterFirstLine = programZone.substringAfter('\n', "")
        val matches = recordedSum == null || SplitBoundary.checksum(bodyAfterFirstLine) == recordedSum
        return DecodedDay(day, matches)
    }

}

object ProfileMarkdown {

    private fun checkedRows(split: SplitDocument, header: String, row: String): List<Map<String, String>> {
        val lines = split.programZone.lines()
        val meta = requireNotNull(lines.firstNotNullOfOrNull { parseKvComment(it, header) })
        val entries = lines.filter { it.startsWith("<!-- cpf:$row ") }.map { requireNotNull(parseKvComment(it, row)) }
        meta["count"]?.let { require(it.toInt() == entries.size) { "档案记录数不符" } }
        return entries
    }

    fun encodeMeasurements(entries: List<MeasurementEntry>, userNote: String = ""): String = buildString {
        appendLine("<!-- cpf:measurements-v1 count=${entries.size} -->")
        appendLine("# 身体实测档案")
        appendLine()
        val sorted = entries.sortedWith(MeasurementEntry.chronologicalOrder.reversed())
        if (sorted.isEmpty()) {
            appendLine("- 暂无记录")
        } else {
            for (m in sorted) {
                val profile = m.toBodyProfile()
                appendLine("<!-- cpf:measure id=${m.id} date=${m.date} ts=${m.createdAtEpochMs} heightCm=${m.heightCm.stripTrailingZeros().toPlainString()} weightKg=${m.weightKg.stripTrailingZeros().toPlainString()} -->")
                appendLine("- ${m.date} · 身高 ${m.heightCm.display()} cm · 体重 ${m.weightKg.display()} kg · BMI ${profile.bmi.display()}")
            }
        }
        appendLine()
        appendLine("---")
        append(userNote)
    }

    fun decodeMeasurements(text: String): Pair<List<MeasurementEntry>, String> {
        val split = SplitBoundary.split(text)
        val list = checkedRows(split, "measurements-v1", "measure")
            .map { kv ->
                MeasurementEntry(
                    id = kv["id"] ?: UUID.nameUUIDFromBytes(kv.toSortedMap().toString().toByteArray()).toString(),
                    date = LocalDate.parse(requireNotNull(kv["date"])),
                    createdAtEpochMs = kv["ts"]?.toLong() ?: 0L,
                    heightCm = requireNotNull(kv["heightCm"]).toBigDecimal(),
                    weightKg = requireNotNull(kv["weightKg"]).toBigDecimal(),
                )
            }
            .distinctBy { it.id }
            .sortedWith(MeasurementEntry.chronologicalOrder)
        return list to split.userNoteZone
    }

    private fun encodeTargetCompact(t: Target): String =
        "${t.kcal.stripTrailingZeros().toPlainString()}|${t.quotas.input()}|${t.mode.name}|${t.manualShares?.input() ?: "_"}"

    private fun decodeTargetCompact(raw: String): Target {
        val parts = raw.split('|')
        val kcal = parts[0].toBigDecimal()
        val quotas = parseMacrosSlash(parts[1])
        val mode = parts.getOrNull(2)?.let(TargetMode::valueOf) ?: TargetMode.FORMULA_RECOMMENDED
        val shares = parts.getOrNull(3)?.takeIf { it != "_" }?.let(::parseMacrosSlash)
        return Target(kcal, quotas, mode, shares)
    }

    fun encodePlans(plans: List<PlanEntry>, userNote: String = ""): String = buildString {
        appendLine("<!-- cpf:plans-v1 count=${plans.size} -->")
        appendLine("# 饮食目标与阶段计划历史")
        appendLine()
        val sorted = plans.sortedWith(compareByDescending<PlanEntry> { it.effectiveDate }.thenByDescending { it.createdAtEpochMs })
        if (sorted.isEmpty()) {
            appendLine("- 暂无计划")
        } else {
            for (p in sorted) {
                appendLine(
                    "<!-- cpf:plan id=${p.id} effective=${p.effectiveDate} ts=${p.createdAtEpochMs}" +
                        " gender=${p.gender.name} age=${p.age}" +
                        " heightCm=${p.heightCm.stripTrailingZeros().toPlainString()}" +
                        " weightKg=${p.weightKg.stripTrailingZeros().toPlainString()}" +
                        " phase=${p.phase.name} lift=${p.hasLifting} level=${p.trainingLevel.name}" +
                        " cardio=${p.weeklyCardioKcal.stripTrailingZeros().toPlainString()}" +
                        " cardioMinutes=${p.weeklyCardioMinutes ?: "_"}" +
                        " bmrMethod=${p.bmrMethod.name} leanMassKg=${p.leanMassKg?.stripTrailingZeros()?.toPlainString() ?: "_"}" +
                        " defDayType=${p.defaultDayType.name} mode=${p.targetMode.name}" +
                        " cutDef=${p.cuttingDeficitPercent.stripTrailingZeros().toPlainString()}" +
                        " bulkSur=${p.bulkingSurplusPercent.stripTrailingZeros().toPlainString()}" +
                        " cutFac=${p.cuttingFactor.stripTrailingZeros().toPlainString()}" +
                        " bulkFac=${p.bulkingFactor.stripTrailingZeros().toPlainString()}" +
                        " cutConf=${p.cuttingFactorConfirmed} bulkConf=${p.bulkingFactorConfirmed}" +
                        " trainT=${encodeTargetCompact(p.trainingTarget)}" +
                        " restT=${encodeTargetCompact(p.restTarget)}" +
                        " noLiftT=${encodeTargetCompact(p.noLiftTarget)}" +
                        " shares=${p.manualRatioShares.input()}" +
                        " cTrainKg=${p.carbsPerKgTraining.stripTrailingZeros().toPlainString()}" +
                        " cRestKg=${p.carbsPerKgRest.stripTrailingZeros().toPlainString()}" +
                        " pKg=${p.proteinPerKg.stripTrailingZeros().toPlainString()}" +
                        " fatG=${p.manualFatGrams.stripTrailingZeros().toPlainString()}" +
                        " formulaVer=${p.formulaVersion} -->"
                )
                val activeT = p.targetFor(p.defaultDayType)
                appendLine("- ${p.effectiveDate} 生效 · ${p.phase.label} · ${p.targetMode.label} · 默认 ${activeT.kcal.display(0)} kcal（新餐 ×${p.factorFor().display(2)}）")
            }
        }
        appendLine()
        appendLine("---")
        append(userNote)
    }

    fun decodePlans(text: String): Pair<List<PlanEntry>, String> {
        val split = SplitBoundary.split(text)
        val list = checkedRows(split, "plans-v1", "plan")
            .map { kv ->
                PlanEntry(
                    id = kv["id"] ?: UUID.nameUUIDFromBytes(kv.toSortedMap().toString().toByteArray()).toString(),
                    effectiveDate = LocalDate.parse(requireNotNull(kv["effective"])),
                    createdAtEpochMs = kv["ts"]?.toLongOrNull() ?: 0L,
                    gender = kv["gender"]?.let(Gender::valueOf) ?: Gender.MALE,
                    age = kv["age"]?.toIntOrNull() ?: 26,
                    heightCm = kv["heightCm"]?.toBigDecimal() ?: BigDecimal("170"),
                    weightKg = kv["weightKg"]?.toBigDecimal() ?: BigDecimal("68"),
                    phase = kv["phase"]?.let(Phase::valueOf) ?: Phase.CUTTING,
                    hasLifting = kv["lift"]?.toBooleanStrictOrNull() ?: true,
                    trainingLevel = kv["level"]?.let(TrainingLevel::valueOf) ?: TrainingLevel.INTERMEDIATE,
                    weeklyCardioKcal = kv["cardio"]?.toBigDecimal() ?: BigDecimal.ZERO,
                    weeklyCardioMinutes = kv["cardioMinutes"]?.takeIf { it != "_" }?.toInt()?.also { require(it >= 0) },
                    bmrMethod = kv["bmrMethod"]?.let(BmrMethod::valueOf) ?: BmrMethod.MIFFLIN_ST_JEOR,
                    leanMassKg = kv["leanMassKg"]?.takeIf { it != "_" }?.toBigDecimal(),
                    targetMode = kv["mode"]?.let(TargetMode::valueOf) ?: TargetMode.FORMULA_RECOMMENDED,
                    cuttingDeficitPercent = kv["cutDef"]?.toBigDecimal() ?: BigDecimal("20"),
                    bulkingSurplusPercent = kv["bulkSur"]?.toBigDecimal() ?: BigDecimal("5"),
                    cuttingFactor = kv["cutFac"]?.toBigDecimal() ?: BigDecimal("1.20"),
                    bulkingFactor = kv["bulkFac"]?.toBigDecimal() ?: BigDecimal("1.20"),
                    cuttingFactorConfirmed = kv["cutConf"]?.toBooleanStrictOrNull() ?: true,
                    bulkingFactorConfirmed = kv["bulkConf"]?.toBooleanStrictOrNull() ?: false,
                    trainingTarget = decodeTargetCompact(requireNotNull(kv["trainT"])),
                    restTarget = decodeTargetCompact(requireNotNull(kv["restT"])),
                    noLiftTarget = decodeTargetCompact(requireNotNull(kv["noLiftT"])),
                    manualRatioShares = kv["shares"]?.let(::parseMacrosSlash) ?: Macros(BigDecimal("5"), BigDecimal("3"), BigDecimal("2")),
                    carbsPerKgTraining = kv["cTrainKg"]?.toBigDecimal() ?: BigDecimal("2.5"),
                    carbsPerKgRest = kv["cRestKg"]?.toBigDecimal() ?: BigDecimal("1.9"),
                    proteinPerKg = kv["pKg"]?.toBigDecimal() ?: BigDecimal("1.5"),
                    manualFatGrams = kv["fatG"]?.toBigDecimal() ?: BigDecimal("60"),
                    formulaVersion = kv["formulaVer"] ?: "songsong-1.0",
                )
            }
            .distinctBy { it.revisionKey }
            .sortedWith(compareBy<PlanEntry> { it.effectiveDate }.thenBy { it.createdAtEpochMs })
        return list to split.userNoteZone
    }

    fun encodePreferences(prefs: UserPreferences, userNote: String = ""): String = buildString {
        appendLine(
            "<!-- cpf:prefs-v1 reminder=${prefs.reminderEnabled}" +
                " dayOfWeek=${prefs.reminderDayOfWeek}" +
                " time=${prefs.reminderTime}" +
                " group=${prefs.historyGroupMode.name}" +
                " applyQuota=${prefs.applyQuotaInReference}" +
                " onboardDone=${prefs.onboardingDismissed}" +
                " theme=${prefs.themeMode.name}" +
                " boundary=${prefs.dayBoundary}" +
                " guidance=${prefs.guidance.name}" +
                " lastRef=${b64Encode(prefs.lastReferencePath)} -->"
        )
        appendLine("# 应用偏好设置")
        appendLine()
        appendLine("- 每周称重提醒：${if (prefs.reminderEnabled) "开启（周${prefs.reminderDayOfWeek} ${prefs.reminderTime}）" else "关闭"}")
        appendLine("- 外观：${prefs.themeMode.label}")
        appendLine("- 饮食日从 ${prefs.dayBoundary} 开始 · ${prefs.guidance.label}提醒")
        appendLine("- 历史记录分组：${prefs.historyGroupMode.label}")
        appendLine("- 资料库代入配额：${if (prefs.applyQuotaInReference) "开启" else "关闭"}")
        appendLine()
        appendLine("---")
        append(userNote)
    }

    fun decodePreferences(text: String): Pair<UserPreferences, String> {
        val split = SplitBoundary.split(text)
        val kv = requireNotNull(split.programZone.lines().firstNotNullOfOrNull { parseKvComment(it, "prefs-v1") })
        val prefs = UserPreferences(
            reminderEnabled = kv["reminder"]?.toBooleanStrictOrNull() ?: false,
            reminderDayOfWeek = kv["dayOfWeek"]?.toIntOrNull()?.coerceIn(1, 7) ?: 1,
            reminderTime = kv["time"]?.let(LocalTime::parse) ?: LocalTime.of(8, 0),
            historyGroupMode = kv["group"]?.let(HistoryGroupMode::valueOf) ?: HistoryGroupMode.MONTH,
            lastReferencePath = kv["lastRef"]?.let(::b64Decode)?.ifBlank { "好人松松/README.md" } ?: "好人松松/README.md",
            applyQuotaInReference = kv["applyQuota"]?.toBooleanStrictOrNull() ?: true,
            onboardingDismissed = kv["onboardDone"]?.toBooleanStrictOrNull() ?: false,
            dayBoundary = kv["boundary"]?.let(LocalTime::parse) ?: LocalTime.MIDNIGHT,
            guidance = kv["guidance"]?.let(Guidance::valueOf) ?: Guidance.MODERATE,
            themeMode = kv["theme"]?.let { token ->
                ThemeMode.entries.find { it.name == token }
            } ?: ThemeMode.SYSTEM,
        )
        return prefs to split.userNoteZone
    }

    fun encodePrompt(promptText: String, userNote: String = ""): String = buildString {
        appendLine("<!-- cpf:prompt-v1 prompt=${b64Encode(promptText)} -->")
        appendLine("# 外部 AI 估餐提示词")
        appendLine()
        promptText.lines().forEach { line ->
            appendLine(if (line.isEmpty()) ">" else "> $line")
        }
        appendLine()
        appendLine("---")
        append(userNote)
    }

    fun decodePrompt(text: String): Pair<String, String> {
        val split = SplitBoundary.split(text)
        val kv = split.programZone.lines().firstNotNullOfOrNull { parseKvComment(it, "prompt-v1") }
        val prompt = b64Decode(requireNotNull(kv?.get("prompt"))).ifBlank { AiPromptDefaults.DEFAULT_PROMPT }
        return prompt to split.userNoteZone
    }
}
