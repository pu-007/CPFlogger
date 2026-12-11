package com.cpflogger.app.data

import com.cpflogger.app.domain.*
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate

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
        return DayMarkdown.decode(text).also {
            require(it.date.toString() == file.nameWithoutExtension) {
                "文件名与日记日期不匹配: ${file.name}"
            }
        }
    }

    @Synchronized
    fun loadMeasurements(): List<MeasurementEntry> {
        if (!measurementsFile.exists()) return emptyList()
        return runCatching { ProfileMarkdown.decodeMeasurements(AtomicFiles.readUtf8Strict(measurementsFile)).first }
            .getOrElse { emptyList() }
    }

    @Synchronized
    fun loadPlans(): List<PlanEntry> {
        if (!plansFile.exists()) return emptyList()
        return runCatching { ProfileMarkdown.decodePlans(AtomicFiles.readUtf8Strict(plansFile)).first }
            .getOrElse { emptyList() }
    }

    @Synchronized
    fun loadPreferences(): UserPreferences {
        if (!prefsFile.exists()) return UserPreferences()
        return runCatching { ProfileMarkdown.decodePreferences(AtomicFiles.readUtf8Strict(prefsFile)).first }
            .getOrElse { UserPreferences() }
    }

    @Synchronized
    fun savePreferences(prefs: UserPreferences) {
        val existingNote = if (prefsFile.exists()) {
            runCatching { ProfileMarkdown.decodePreferences(AtomicFiles.readUtf8Strict(prefsFile)).second }.getOrDefault("")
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
            runCatching { ProfileMarkdown.decodePrompt(AtomicFiles.readUtf8Strict(promptFile)).second }.getOrDefault("")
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
    fun update(date: LocalDate, change: (Day) -> Day): Day {
        val next = change(load(date)).copy(isPersisted = true)
        require(next.date == date)
        AtomicFiles.writeAtomic(dayFile(date), DayMarkdown.encode(next))
        return next
    }

    @Synchronized
    fun savePlanAndApplyToDate(
        plan: PlanEntry,
        measurement: MeasurementEntry?,
        targetDate: LocalDate?,
    ): Day? {
        val existingPlansPair = if (plansFile.exists()) {
            runCatching { ProfileMarkdown.decodePlans(AtomicFiles.readUtf8Strict(plansFile)) }
                .getOrDefault(emptyList<PlanEntry>() to "")
        } else emptyList<PlanEntry>() to ""

        val updatedPlans = existingPlansPair.first
            .filterNot { it.id == plan.id } + plan

        val writes = mutableListOf<Pair<File, String>>()
        writes += plansFile to ProfileMarkdown.encodePlans(updatedPlans, existingPlansPair.second)

        var latestBody: BodyProfile = BodyProfile(plan.heightCm, plan.weightKg, plan.effectiveDate)
        if (measurement != null) {
            val existingMeasPair = if (measurementsFile.exists()) {
                runCatching { ProfileMarkdown.decodeMeasurements(AtomicFiles.readUtf8Strict(measurementsFile)) }
                    .getOrDefault(emptyList<MeasurementEntry>() to "")
            } else emptyList<MeasurementEntry>() to ""
            val updatedMeas = existingMeasPair.first
                .filterNot { it.date == measurement.date } + measurement
            writes += measurementsFile to ProfileMarkdown.encodeMeasurements(updatedMeas, existingMeasPair.second)
            latestBody = measurement.toBodyProfile()
        }

        var updatedDay: Day? = null
        if (targetDate != null) {
            val currentDay = load(targetDate)
            val chosenDayType = if (!plan.hasLifting) {
                DayType.NO_LIFT_DAILY
            } else if (currentDay.dayType != null && currentDay.dayType != DayType.NO_LIFT_DAILY) {
                currentDay.dayType
            } else {
                plan.activeDayType()
            }
            val nextDay = currentDay.copy(
                target = plan.targetFor(chosenDayType),
                factor = plan.factorFor(plan.phase),
                phase = plan.phase,
                dayType = chosenDayType,
                body = latestBody,
                formulaVersion = plan.formulaVersion,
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
        val entry = MeasurementEntry(date = today, heightCm = heightCm, weightKg = weightKg)
        val existingMeasPair = if (measurementsFile.exists()) {
            runCatching { ProfileMarkdown.decodeMeasurements(AtomicFiles.readUtf8Strict(measurementsFile)) }
                .getOrDefault(emptyList<MeasurementEntry>() to "")
        } else emptyList<MeasurementEntry>() to ""

        val updatedMeas = existingMeasPair.first.filterNot { it.date == today } + entry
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
        val suggestion = EffectivePlanResolver.evaluateWeightUpdate(today, heightCm, weightKg, activePlan)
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
            )
        }
    }

    @Synchronized
    fun loadReferenceUserNote(refRelativePath: String): String {
        val clean = refRelativePath.removePrefix("/")
        val file = File(root, "reference/$clean")
        if (!file.exists()) return ""
        return runCatching { SplitBoundary.split(AtomicFiles.readUtf8Strict(file)).userNoteZone }.getOrDefault("")
    }

    @Synchronized
    fun saveReferenceUserCopy(refRelativePath: String, bundledMarkdown: String, userNote: String) {
        val clean = refRelativePath.removePrefix("/")
        val file = File(root, "reference/$clean")
        val programZone = SplitBoundary.splitOrNull(bundledMarkdown)?.programZone ?: bundledMarkdown.trimEnd()
        val combined = buildString {
            append(programZone.trimEnd())
            appendLine()
            appendLine()
            appendLine("---")
            append(userNote)
        }
        AtomicFiles.writeAtomic(file, combined)
    }

    @Synchronized
    fun exportAllMarkdownFiles(): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val baseDirs = listOf("journal", "profile", "settings", "reference")
        for (dirName in baseDirs) {
            val dir = File(root, dirName)
            if (!dir.exists()) continue
            dir.walkTopDown()
                .filter { it.isFile && it.extension == "md" }
                .sortedBy { it.absolutePath }
                .forEach { file ->
                    val rel = file.relativeTo(root).invariantSeparatorsPath
                    runCatching { AtomicFiles.readUtf8Strict(file) }.getOrNull()?.let { content ->
                        result[rel] = content
                    }
                }
        }
        return result
    }

    @Synchronized
    fun importMarkdownMap(files: Map<String, String>): ImportSummary {
        var importedDaysCount = 0
        var importedMeasCount = 0
        val conflicts = mutableListOf<ImportConflictItem>()
        val tamperedDates = mutableListOf<LocalDate>()

        files["profile/measurements.md"]?.let { text ->
            runCatching { ProfileMarkdown.decodeMeasurements(text) }.getOrNull()?.let { (incList, incNote) ->
                val curList = loadMeasurements()
                val merged = (curList + incList).distinctBy { "${it.date}_${it.weightKg.stripTrailingZeros()}" }
                    .sortedBy { it.date }
                importedMeasCount = incList.size
                AtomicFiles.writeAtomic(measurementsFile, ProfileMarkdown.encodeMeasurements(merged, incNote))
            }
        }

        files["profile/plans.md"]?.let { text ->
            runCatching { ProfileMarkdown.decodePlans(text) }.getOrNull()?.let { (incPlans, incNote) ->
                val curPlans = loadPlans()
                val merged = (curPlans + incPlans).distinctBy { it.id }
                AtomicFiles.writeAtomic(plansFile, ProfileMarkdown.encodePlans(merged, incNote))
            }
        }

        files["settings/preferences.md"]?.let { text ->
            runCatching { ProfileMarkdown.decodePreferences(text) }.getOrNull()?.let { (prefs, note) ->
                AtomicFiles.writeAtomic(prefsFile, ProfileMarkdown.encodePreferences(prefs, note))
            }
        }

        files["settings/ai-prompt.md"]?.let { text ->
            runCatching { ProfileMarkdown.decodePrompt(text) }.getOrNull()?.let { (prompt, note) ->
                AtomicFiles.writeAtomic(promptFile, ProfileMarkdown.encodePrompt(prompt, note))
            }
        }

        files.filterKeys { it.startsWith("reference/") && it.endsWith(".md") }.forEach { (rel, content) ->
            val target = File(root, rel)
            if (!target.exists()) {
                AtomicFiles.writeAtomic(target, content)
            }
        }

        files.filterKeys { it.startsWith("journal/") && it.endsWith(".md") && !it.contains(".conflict") }
            .forEach { (_, text) ->
                val decoded = runCatching { DayMarkdown.decodeWithCheck(text) }.getOrNull()
                if (decoded != null) {
                    val incDay = decoded.day
                    if (!decoded.checksumMatches) {
                        tamperedDates += incDay.date
                    }
                    val localFile = dayFile(incDay.date)
                    if (!localFile.exists()) {
                        AtomicFiles.writeAtomic(localFile, DayMarkdown.encode(incDay))
                        importedDaysCount++
                    } else {
                        val localDay = runCatching { readDayFile(localFile) }.getOrNull()
                        if (localDay != null) {
                            val sameMeals = localDay.meals.map { "${it.id}:${it.raw.input()}:${it.factor}:${it.time}:${it.note}" } ==
                                incDay.meals.map { "${it.id}:${it.raw.input()}:${it.factor}:${it.time}:${it.note}" }
                            val sameNote = localDay.note == incDay.note
                            if (!sameMeals || !sameNote) {
                                // Merge distinct meals by UUID if note wasn't divergently edited; otherwise surface conflict choice
                                val bothNotesEdited = localDay.note.isNotBlank() && incDay.note.isNotBlank() && localDay.note != incDay.note
                                val conflictingMealRevision = localDay.meals.any { lm ->
                                    incDay.meals.any { im -> im.id == lm.id && (im.raw != lm.raw || im.factor != lm.factor || im.note != lm.note) }
                                }
                                if (bothNotesEdited || conflictingMealRevision) {
                                    conflicts += ImportConflictItem(incDay.date, localDay, incDay)
                                } else {
                                    val mergedMeals = (localDay.meals + incDay.meals).distinctBy { it.id }
                                        .sortedWith(compareBy<Meal> { it.time }.thenBy { it.id.toString() })
                                    val mergedNote = if (localDay.note.isNotBlank()) localDay.note else incDay.note
                                    val mergedDay = localDay.copy(meals = mergedMeals, note = mergedNote, isPersisted = true)
                                    AtomicFiles.writeAtomic(localFile, DayMarkdown.encode(mergedDay))
                                    importedDaysCount++
                                }
                            }
                        }
                    }
                } else {
                    // Unrecognized program zone: preserve user note below --- if possible
                    val split = SplitBoundary.splitOrNull(text)
                    val dateMatch = Regex("(\\d{4}-\\d{2}-\\d{2})").find(text)?.value?.let {
                        runCatching { LocalDate.parse(it) }.getOrNull()
                    }
                    if (split != null && dateMatch != null) {
                        tamperedDates += dateMatch
                        val base = load(dateMatch)
                        val recovered = base.copy(
                            note = if (base.note.isBlank()) split.userNoteZone else base.note + "\n" + split.userNoteZone,
                            isPersisted = true,
                        )
                        AtomicFiles.writeAtomic(dayFile(dateMatch), DayMarkdown.encode(recovered))
                    }
                }
            }

        return ImportSummary(
            importedDays = importedDaysCount,
            importedMeasurements = importedMeasCount,
            conflicts = conflicts,
            externalTamperedDates = tamperedDates.distinct(),
        )
    }

    @Synchronized
    fun resolveConflict(conflict: ImportConflictItem, useImported: Boolean) {
        val chosen = if (useImported) conflict.importedDay else conflict.localDay
        val backup = if (useImported) conflict.localDay else conflict.importedDay
        val mainFile = dayFile(conflict.date)
        val backupFile = File(mainFile.parentFile, "${conflict.date}.conflict-backup.md")
        AtomicFiles.commitBatch(
            root,
            listOf(
                mainFile to DayMarkdown.encode(chosen.copy(isPersisted = true)),
                backupFile to DayMarkdown.encode(backup.copy(isPersisted = true)),
            ),
        )
    }
}
