package com.cpflogger.app.data

import com.cpflogger.app.domain.*
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.util.UUID

data class ImportConflictItem(
    val date: LocalDate,
    val localDay: Day,
    val importedDay: Day,
)

data class ImportSummary(
    val importedDays: Int,
    val importedMeasurements: Int,
    val conflicts: List<ImportConflictItem> = emptyList(),
    val externalTamperedDates: List<LocalDate> = emptyList(),
)

class Journal(val root: File) {

    init {
        AtomicFiles.replayPendingCommit(root)
    }

    private val measurementsFile get() = File(root, "profile/measurements.md")
    private val plansFile get() = File(root, "profile/plans.md")
    private val prefsFile get() = File(root, "settings/preferences.md")
    private val promptFile get() = File(root, "settings/ai-prompt.md")

    fun dayFile(date: LocalDate): File =
        File(root, "journal/${date.year}/${"%02d".format(date.monthValue)}/$date.md")

    private fun readDayFile(file: File): Day {
        val text = AtomicFiles.readUtf8Strict(file)
        return try { DayMarkdown.decode(text) } catch (failure: Exception) {
            throw IllegalArgumentException("${file.name}：${failure.message ?: "无法读取日记，已保留原件"}", failure)
        }.also {
            require(it.date.toString() == file.nameWithoutExtension) {
                "文件名与日记日期不匹配: ${file.name}"
            }
        }
    }

    @Synchronized
    fun loadMeasurements(): List<MeasurementEntry> {
        if (!measurementsFile.exists()) return emptyList()
        return ProfileMarkdown.decodeMeasurements(AtomicFiles.readUtf8Strict(measurementsFile)).first
    }

    @Synchronized
    fun loadPlans(): List<PlanEntry> {
        if (!plansFile.exists()) return emptyList()
        return ProfileMarkdown.decodePlans(AtomicFiles.readUtf8Strict(plansFile)).first
    }

    @Synchronized
    fun loadPreferences(): UserPreferences {
        if (!prefsFile.exists()) return UserPreferences()
        return ProfileMarkdown.decodePreferences(AtomicFiles.readUtf8Strict(prefsFile)).first
    }

    @Synchronized
    fun savePreferences(prefs: UserPreferences) {
        val existingNote = if (prefsFile.exists()) {
            ProfileMarkdown.decodePreferences(AtomicFiles.readUtf8Strict(prefsFile)).second
        } else ""
        AtomicFiles.writeAtomic(prefsFile, ProfileMarkdown.encodePreferences(prefs, existingNote))
    }

    @Synchronized
    fun loadPrompt(): String {
        if (!promptFile.exists()) return AiPromptDefaults.DEFAULT_PROMPT
        return runCatching { ProfileMarkdown.decodePrompt(AtomicFiles.readUtf8Strict(promptFile)).first }
            .getOrDefault(AiPromptDefaults.DEFAULT_PROMPT)
    }

    @Synchronized
    fun savePrompt(promptText: String) {
        val existingNote = if (promptFile.exists()) {
            ProfileMarkdown.decodePrompt(AtomicFiles.readUtf8Strict(promptFile)).second
        } else ""
        AtomicFiles.writeAtomic(promptFile, ProfileMarkdown.encodePrompt(promptText, existingNote))
    }

    @Synchronized
    fun load(date: LocalDate): Day {
        val file = dayFile(date)
        if (file.exists()) return readDayFile(file)

        val plans = loadPlans()
        val measurements = loadMeasurements()
        val previousSavedDay = File(root, "journal")
            .takeIf { it.exists() }
            ?.walkTopDown()
            ?.filter { it.isFile && it.extension == "md" && !it.name.contains(".conflict") && it.nameWithoutExtension < date.toString() }
            ?.maxByOrNull { it.nameWithoutExtension }
            ?.let { runCatching { readDayFile(it) }.getOrNull() }

        return EffectivePlanResolver.resolveBlankDay(
            date = date,
            plans = plans,
            measurements = measurements,
            fallbackDay = previousSavedDay,
        )
    }

    @Synchronized
    fun update(date: LocalDate, drafts: Map<UUID, File> = emptyMap(), change: (Day) -> Day): Day =
        updateWithFavorites(date, drafts, emptySet(), change)

    @Synchronized
    fun updateWithFavorites(date: LocalDate, drafts: Map<UUID, File>, starred: Set<UUID>, change: (Day) -> Day): Day {
        val before = load(date)
        val proposed = change(before).copy(isPersisted = true)
        val modified = proposed.meals.filter { it !in before.meals }.flatMap { it.items } + proposed.intakes.filter { it !in before.intakes }.map { it.item }
        if (modified.any { it.ref != null }) {
            val profiles = foods().associateBy { it.id }
            modified.forEach { item -> item.ref?.let { ref ->
                require(profiles[ref.food]?.revisions?.singleOrNull { it.id == ref.revision }?.base == item.base) { "食物档案已变化，请重新确认" }
            } }
        }
        val writes = linkedMapOf<File,String>()
        val next = stageFavorites(proposed, starred, writes)
        require(next.date == date)
        val photos = drafts.filterKeys { id -> next.meals.any { id in it.photos } }
            .mapKeys { (id, _) -> File(root, "attachments/$id.jpg").also { require(!it.exists()) } }
        writes[dayFile(date)] = DayMarkdown.encode(next)
        AtomicFiles.commitBatch(root, writes.toList(), photos)
        return next
    }

    @Synchronized
    fun saveWeeklyCardioReview(
        weekEnd: LocalDate,
        review: WeeklyCardioReview,
        today: LocalDate = LocalDate.now(),
    ) {
        require(weekEnd == weekEndingOn(weekEnd) && weekEnd <= weekEndingOn(today))
        val nextMonday = weekEnd.plusDays(1)
        require(review.nextKcal == null || nextMonday > today) { "历史复盘只能保存实际记录，不能修改过去的计划。" }
        val current = load(weekEnd)
        val storedReview = if (review.nextKcal == null) review.copy(nextMinutes = current.weeklyCardioReview?.nextMinutes, nextKcal = current.weeklyCardioReview?.nextKcal) else review
        val writes = mutableListOf(dayFile(weekEnd) to DayMarkdown.encode(current.copy(weeklyCardioReview = storedReview, isPersisted = true)))
        if (review.nextKcal != null) {
            val pair = if (plansFile.exists()) ProfileMarkdown.decodePlans(AtomicFiles.readUtf8Strict(plansFile))
                else emptyList<PlanEntry>() to ""
            val source = requireNotNull(EffectivePlanResolver.planEffectiveOn(pair.first, nextMonday)) { "请先设置每日目标。" }
            val updated = source.withWeeklyCardio(review.nextKcal, review.nextMinutes, nextMonday)
            writes += plansFile to ProfileMarkdown.encodePlans(pair.first + updated, pair.second)
        }
        AtomicFiles.commitBatch(root, writes)
    }

    @Synchronized
    fun savePlanAndApplyToDate(
        plan: PlanEntry,
        measurement: MeasurementEntry?,
        targetDate: LocalDate?,
    ): Day? {
        val existingPlansPair = if (plansFile.exists()) {
            ProfileMarkdown.decodePlans(AtomicFiles.readUtf8Strict(plansFile))
        } else emptyList<PlanEntry>() to ""

        val updatedPlans = existingPlansPair.first
            .filterNot { it.revisionKey == plan.revisionKey } + plan

        val writes = mutableListOf<Pair<File, String>>()
        writes += plansFile to ProfileMarkdown.encodePlans(updatedPlans, existingPlansPair.second)

        if (measurement != null) {
            val existingMeasPair = if (measurementsFile.exists()) {
                ProfileMarkdown.decodeMeasurements(AtomicFiles.readUtf8Strict(measurementsFile))
            } else emptyList<MeasurementEntry>() to ""
            val updatedMeas = existingMeasPair.first
                .filterNot { it.id == measurement.id } + measurement
            writes += measurementsFile to ProfileMarkdown.encodeMeasurements(updatedMeas, existingMeasPair.second)
        }

        var updatedDay: Day? = null
        if (targetDate != null) {
            val currentDay = load(targetDate)
            val chosenDayType = if (!plan.hasLifting) {
                DayType.NO_LIFT_DAILY
            } else if (currentDay.dayType != null && currentDay.dayType != DayType.NO_LIFT_DAILY) {
                currentDay.dayType
            } else {
                plan.defaultDayType
            }
            val nextDay = currentDay.copy(
                target = plan.targetFor(chosenDayType),
                factor = plan.factorFor(plan.phase),
                phase = plan.phase,
                dayType = chosenDayType,
                body = measurement?.toBodyProfile() ?: currentDay.body ?: BodyProfile(plan.heightCm, plan.weightKg, plan.effectiveDate),
                formulaVersion = plan.formulaVersion,
                energyEstimate = EnergyEstimate.from(plan),
                isPersisted = true,
            )
            writes += dayFile(targetDate) to DayMarkdown.encode(nextDay)
            updatedDay = nextDay
        }

        AtomicFiles.commitBatch(root, writes)
        return updatedDay
    }

    @Synchronized
    fun recordMeasurement(
        today: LocalDate,
        heightCm: BigDecimal,
        weightKg: BigDecimal,
    ): Pair<Day, WeightGoalSuggestion?> {
        val existingMeasPair = if (measurementsFile.exists()) {
            ProfileMarkdown.decodeMeasurements(AtomicFiles.readUtf8Strict(measurementsFile))
        } else emptyList<MeasurementEntry>() to ""

        val lastTime = existingMeasPair.first.lastOrNull { it.date == today }?.createdAtEpochMs ?: 0L
        val entry = MeasurementEntry(date = today, heightCm = heightCm, weightKg = weightKg,
            createdAtEpochMs = maxOf(System.currentTimeMillis(), lastTime + 1))
        val updatedMeas = existingMeasPair.first + entry
        val currentDay = load(today)
        val nextDay = currentDay.copy(
            body = entry.toBodyProfile(),
            isPersisted = true,
        )
        AtomicFiles.commitBatch(
            root,
            listOf(
                measurementsFile to ProfileMarkdown.encodeMeasurements(updatedMeas, existingMeasPair.second),
                dayFile(today) to DayMarkdown.encode(nextDay),
            ),
        )
        val activePlan = EffectivePlanResolver.planEffectiveOn(loadPlans(), today)
        val suggestion = EffectivePlanResolver.evaluateWeightUpdate(today, heightCm, weightKg, activePlan, currentDay.dayType)
        return nextDay to suggestion
    }

    @Synchronized
    fun listDaySummaries(): List<DaySummary> {
        val measurementsByDate = loadMeasurements().associateBy { it.date }
        val journalDir = File(root, "journal")
        val dayMap = mutableMapOf<LocalDate, Day>()
        if (journalDir.exists()) {
            journalDir.walkTopDown()
                .filter { it.isFile && it.extension == "md" && !it.name.contains(".conflict") }
                .forEach { file ->
                    runCatching { readDayFile(file) }.getOrNull()?.let { day ->
                        dayMap[day.date] = day
                    }
                }
        }
        val allDates = (dayMap.keys + measurementsByDate.keys).sorted()
        return allDates.map { date ->
            val day = dayMap[date]
            val meas = measurementsByDate[date]
            val keywords = buildString {
                append(date.toString())
                day?.meals?.forEach { m ->
                    if (m.note.isNotBlank()) {
                        append(' ')
                        append(m.note)
                    }
                }
                if (day?.note?.isNotBlank() == true) {
                    append(' ')
                    append(day.note.take(200))
                }
            }
            DaySummary(
                date = date,
                mealCount = day?.meals?.size ?: 0,
                adjustedMacros = day?.total ?: Macros.ZERO,
                targetKcal = day?.target?.kcal,
                hasUserNote = day?.note?.isNotBlank() == true,
                hasMeasurement = meas != null,
                measuredWeightKg = meas?.weightKg ?: day?.body?.weightKg,
                phase = day?.phase,
                dayType = day?.dayType,
                searchKeywords = keywords,
                dailyScores = day?.dailyScores.orEmpty(),
                sources = day?.sources.orEmpty(), supplementSources = day?.supplementSources.orEmpty(), intakeCount = day?.intakes.orEmpty().size,
                links = day?.meals.orEmpty().flatMap { meal -> listOfNotNull(meal.libraryId) + meal.items.mapNotNull { it.ref?.food }.distinct() } +
                    day?.intakes.orEmpty().mapNotNull { it.item.ref?.food },
                maintenanceKcal = day?.actualBurn,
                plannedMaintenance = day?.energyEstimate?.maintenanceFor(day.dayType),
                cardio = day?.cardio.orEmpty(),
            )
        }
    }

    @Synchronized
    fun loadReferenceUserNote(refRelativePath: String): String {
        val clean = refRelativePath.removePrefix("/")
        val file = File(root, "reference/$clean")
        if (!file.exists()) return ""
        return ReferenceMarkdown.note(AtomicFiles.readUtf8Strict(file))
    }

    @Synchronized
    fun saveReferenceUserCopy(refRelativePath: String, bundledMarkdown: String, userNote: String) {
        val clean = refRelativePath.removePrefix("/")
        val file = File(root, "reference/$clean")
        AtomicFiles.writeAtomic(file, ReferenceMarkdown.encode(bundledMarkdown, userNote))
    }

    @Synchronized
    fun clearPhotos() {
        val changes = listDaySummaries().filter { it.mealCount > 0 }.mapNotNull { summary ->
            val day = load(summary.date)
            if (day.meals.none { it.photos.isNotEmpty() }) null else dayFile(day.date) to DayMarkdown.encode(day.copy(meals = day.meals.map { it.copy(photos = emptyList()) }))
        }
        AtomicFiles.commitBatch(root, changes)
        File(root, "attachments").listFiles()?.filter { it.extension == "jpg" }?.forEach { it.delete() }
    }

    @Synchronized
    fun exportAllMarkdownFiles(): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val baseDirs = listOf("journal", "profile", "settings", "reference", "library", "memory", "conversations")
        for (dirName in baseDirs) {
            val dir = File(root, dirName)
            if (!dir.exists()) continue
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "md" }
                .sortedBy { it.absolutePath }
                .forEach { file ->
                    val rel = file.relativeTo(root).invariantSeparatorsPath
                    result[rel] = AtomicFiles.readUtf8Strict(file)
                }
        }
        return result
    }

    @Synchronized
    fun importMarkdownMap(files: Map<String, String>, photos: Map<UUID, File> = emptyMap()): ImportSummary {
        var importedDaysCount = 0
        var importedMeasCount = 0
        val conflicts = mutableListOf<ImportConflictItem>()
        val tamperedDates = mutableListOf<LocalDate>()

        val writes = linkedMapOf<File, String>()
        val copies = linkedMapOf<File, File>()
        val photoIds = mutableMapOf<UUID, UUID>()
        fun resolvePhoto(id: UUID): UUID = photoIds.getOrPut(id) {
            val source = photos[id] ?: return@getOrPut id
            require(source.length() in 1..4_194_304L)
            var candidate = id
            while (true) {
                val target = File(root, "attachments/$candidate.jpg")
                val existing = copies[target] ?: target.takeIf { it.isFile }
                if (existing == null) {
                    copies[target] = source
                    break
                }
                val data = source.readBytes()
                if (existing.readBytes().contentEquals(data)) break
                candidate = UUID.nameUUIDFromBytes(candidate.toString().toByteArray() + data)
            }
            candidate
        }
        fun mergeNote(local: String, incoming: String): String = when {
            local.isEmpty() -> incoming
            incoming.isEmpty() || local == incoming || local.endsWith("\n" + incoming) -> local
            else -> local + "\n" + incoming
        }

        files["profile/measurements.md"]?.let { text ->
            val (incoming, note) = ProfileMarkdown.decodeMeasurements(text)
            val (local, originalNote) = if (measurementsFile.exists()) {
                ProfileMarkdown.decodeMeasurements(AtomicFiles.readUtf8Strict(measurementsFile))
            } else emptyList<MeasurementEntry>() to ""
            val merged = (local + incoming).distinctBy { it.id }
            importedMeasCount = merged.size - local.size
            writes[measurementsFile] = ProfileMarkdown.encodeMeasurements(merged, mergeNote(originalNote, note))
        }
        files["profile/plans.md"]?.let { text ->
            val (incoming, note) = ProfileMarkdown.decodePlans(text)
            val (local, originalNote) = if (plansFile.exists()) {
                ProfileMarkdown.decodePlans(AtomicFiles.readUtf8Strict(plansFile))
            } else emptyList<PlanEntry>() to ""
            val merged = (local + incoming).distinctBy { it.revisionKey }
            writes[plansFile] = ProfileMarkdown.encodePlans(merged, mergeNote(originalNote, note))
        }
        files["settings/preferences.md"]?.let { text ->
            ProfileMarkdown.decodePreferences(text)
            writes[prefsFile] = text
        }
        files["settings/ai-prompt.md"]?.let { text ->
            ProfileMarkdown.decodePrompt(text)
            writes[promptFile] = text
        }

        val foodRefs = mergeFoods(files, writes)
        val movedFoods = foodRefs.filter { it.key.food != it.value.food }.mapKeys { it.key.food }.mapValues { it.value.food }
        val libraryIds = mergeLibrary(files, writes, foodRefs)
        for ((path, content) in files) {
            require(path.none(Char::isISOControl) && path.split('/').none { it in setOf("", "..", ".") }) { "备份路径无效" }
            if (!path.endsWith(".md")) continue
            val target = File(root, path)
            if (path.startsWith("reference/") || path.startsWith("memory/") || path.startsWith("conversations/") || (path.startsWith("journal/") && ".conflict" in path)) {
                val imported = if (path == DEFAULT_PACKS || path == LABEL_REMINDERS) remapPackEntries(path, content, movedFoods) else content
                if (!target.exists()) writes[target] = imported
                else if (AtomicFiles.readUtf8Strict(target) != imported) {
                    writes[conflictFile(target, imported)] = imported
                }
                continue
            }
            if (!path.startsWith("journal/")) continue
            val version = SplitBoundary.splitOrNull(content)?.programZone.orEmpty().lineSequence().firstOrNull { it.startsWith("<!-- cpf:day-") }
            require(version == null || version.startsWith("<!-- cpf:day-v3 ")) { "$path：不支持此版本，已保留原件" }
            val decoded = runCatching { DayMarkdown.decodeWithCheck(content) }.getOrNull()
            if (decoded == null) {
                // Keep the entire source when its fields cannot be decoded.
                val date = LocalDate.parse(target.nameWithoutExtension)
                tamperedDates += date
                writes[conflictFile(dayFile(date), content)] = content
                val recoveredNote = SplitBoundary.splitOrNull(content)?.userNoteZone
                if (!recoveredNote.isNullOrEmpty()) {
                    val current = load(date)
                    val note = mergeNote(current.note, recoveredNote)
                    if (note != current.note) {
                        writes[dayFile(date)] = DayMarkdown.encode(current.copy(note = note))
                        importedDaysCount++
                    }
                }
                continue
            }
            val incoming = decoded.day.copy(meals = decoded.day.meals.map { original ->
                val meal = original.copy(photos = original.photos.map(::resolvePhoto), items = original.items.map { it.remap(foodRefs) })
                val id = meal.libraryId ?: return@map meal
                meal.copy(libraryId = requireNotNull(libraryIds[id]) { "$path：找不到整餐模板" })
            }, intakes = decoded.day.intakes.map { it.copy(item = it.item.remap(foodRefs)) })
            require(target == dayFile(incoming.date)) { "备份日期与文件路径不符" }
            if (!decoded.checksumMatches) tamperedDates += incoming.date
            if (!target.exists()) {
                writes[target] = DayMarkdown.encode(incoming)
                importedDaysCount++
                continue
            }

            val local = readDayFile(target)
            if (local == incoming) continue
            val localHeader = local.copy(meals = emptyList(), intakes = emptyList(), note = "")
            val incomingHeader = incoming.copy(meals = emptyList(), intakes = emptyList(), note = "")
            val differingIntakes = incoming.intakes.any { intake -> local.intakes.any { it.id == intake.id && it != intake } }
            val differingNotes = local.note.isNotBlank() && incoming.note.isNotBlank() && local.note != incoming.note
            val localMeals = local.meals.associateBy { it.id }
            val differingMeals = incoming.meals.any { meal -> localMeals[meal.id]?.let { it != meal } == true }
            if (localHeader != incomingHeader || differingNotes || differingMeals || differingIntakes) {
                conflicts += ImportConflictItem(incoming.date, local, incoming)
                writes[conflictFile(target, content)] = DayMarkdown.encode(incoming)
            } else {
                val meals = (local.meals + incoming.meals).distinctBy { it.id }
                    .sortedWith(compareBy<Meal> { it.at(local.date).toInstant() }.thenBy { it.id.toString() })
                val merged = local.copy(meals = meals, intakes = (local.intakes + incoming.intakes).distinctBy { it.id }, note = local.note.ifBlank { incoming.note })
                if (merged != local) {
                    writes[target] = DayMarkdown.encode(merged)
                    importedDaysCount++
                }
            }
        }
        AtomicFiles.commitBatch(root, writes.toList(), copies)

        return ImportSummary(
            importedDays = importedDaysCount,
            importedMeasurements = importedMeasCount,
            conflicts = conflicts,
            externalTamperedDates = tamperedDates.distinct(),
        )
    }

    private fun conflictFile(file: File, contents: String) =
        File(file.parentFile, "${file.nameWithoutExtension}.conflict-${java.util.UUID.nameUUIDFromBytes(contents.toByteArray())}.md")

    @Synchronized
    fun resolveConflict(conflict: ImportConflictItem, useImported: Boolean) {
        val chosen = if (useImported) conflict.importedDay else conflict.localDay
        val backup = if (useImported) conflict.localDay else conflict.importedDay
        val mainFile = dayFile(conflict.date)
        val backupFile = conflictFile(mainFile, DayMarkdown.encode(backup))
        AtomicFiles.commitBatch(
            root,
            listOf(
                mainFile to DayMarkdown.encode(chosen.copy(isPersisted = true)),
                backupFile to DayMarkdown.encode(backup.copy(isPersisted = true)),
            ),
        )
    }
}
