package com.cpflogger.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cpflogger.app.data.*
import com.cpflogger.app.ai.*
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import com.cpflogger.app.system.ReminderScheduler
import com.cpflogger.app.system.SafBackupHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.LocalDate

enum class MainRoute {
    DAY,
    CHAT,
    STATS,
    REFERENCE,
    SETTINGS,
}

data class SparklinePoint(
    val date: LocalDate,
    val hasMealRecord: Boolean,
    val adjustedKcal: BigDecimal,
    val targetKcal: BigDecimal?,
)

data class AppUiState(
    val route: MainRoute = MainRoute.DAY,
    val selectedDate: LocalDate = LocalDate.now(),
    val day: Day? = null,
    val sevenDayPoints: List<SparklinePoint> = emptyList(),
    val weeklyCardioReview: WeeklyCardioReview? = null,
    val library: List<LibraryItem> = emptyList(),
    val foods: List<FoodProfile> = emptyList(),
    val summaries: List<DaySummary> = emptyList(),
    val plans: List<PlanEntry> = emptyList(),
    val measurements: List<MeasurementEntry> = emptyList(),
    val preferences: UserPreferences = UserPreferences(),
    val aiPrompt: String = AiPromptDefaults.DEFAULT_PROMPT,
    val currentRefDoc: ReferenceDocument? = null,
    val currentRefAnchor: String? = null,
    val refReturnRoute: MainRoute? = null,
    val refSearchQuery: String = "",
    val refSearchHits: List<ReferenceSearchHit> = emptyList(),
    val globalSearchQuery: String = "",
    val pendingWeightSuggestion: WeightGoalSuggestion? = null,
    val pendingFirstPhaseSheet: Phase? = null,
    val pendingConflicts: List<ImportConflictItem> = emptyList(),
    val tamperedNoticeDates: List<LocalDate> = emptyList(),
    val busy: Boolean = false,
    val error: String = "",
) {
    val today: LocalDate get() = java.time.LocalDateTime.now().dietDate(preferences.dayBoundary)
    val isToday: Boolean get() = selectedDate == today
    val activePlan: PlanEntry?
        get() = EffectivePlanResolver.planEffectiveOn(plans, selectedDate)
    val currentPlan: PlanEntry?
        get() = EffectivePlanResolver.planEffectiveOn(plans, today)
    val latestBody: BodyProfile?
        get() = day?.body
            ?: EffectivePlanResolver.measurementEffectiveOn(measurements, selectedDate)
            ?: activePlan?.let { BodyProfile(it.heightCm, it.weightKg, it.effectiveDate) }
    val needsQuickSetup: Boolean
        get() = plans.isEmpty()
}

class DayModel(private val app: Application) : AndroidViewModel(app) {
    private val baskets = mutableMapOf<LocalDate, List<FoodItem>>()
    fun basket(date: LocalDate): List<FoodItem> = baskets[date].orEmpty()
    fun rememberBasket(date: LocalDate, items: List<FoodItem>) {
        if (items.isEmpty()) baskets.remove(date) else baskets[date] = items
    }
    internal val journal = Journal(app.filesDir)
    internal val referenceRepo = ReferenceRepository(app, journal)

    val assistant = com.cpflogger.app.ai.AssistantSession(app,this,viewModelScope)
    private val _state = MutableStateFlow(AppUiState(route = if (assistant.options.enabled && (assistant.options.start == "AI 助手" ||
        assistant.options.start == "上次页面" && assistant.store.lastChat)) MainRoute.CHAT else MainRoute.DAY))
    val state = _state.asStateFlow()

    init {
        refreshAll(initial = true)
    }

    fun navigate(route: MainRoute) {
        if (route == MainRoute.CHAT || route == MainRoute.DAY) assistant.store.lastChat = route == MainRoute.CHAT
        val cur = _state.value
        _state.value = cur.copy(
            route = route,
            refReturnRoute = if (route != MainRoute.REFERENCE) null else cur.refReturnRoute,
        )
        if (route == MainRoute.REFERENCE && cur.currentRefDoc == null) {
            openReference(cur.preferences.lastReferencePath, null)
        }
    }

    fun openDate(date: LocalDate, switchToDayRoute: Boolean = true, done: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = runIo(isWrite = false) {
                val loadedDay = journal.load(date)
                val allSummaries = journal.listDaySummaries()
                val plans = journal.loadPlans()
                val measurements = journal.loadMeasurements()
                val spark = buildSevenDaySparkline(date, loadedDay, allSummaries, plans, measurements)
                _state.value = _state.value.copy(
                    route = if (switchToDayRoute) MainRoute.DAY else _state.value.route,
                    selectedDate = date,
                    day = loadedDay,
                    library = journal.library(),
                    foods = journal.foods(),
                    summaries = allSummaries,
                    plans = plans,
                    measurements = measurements,
                    sevenDayPoints = spark,
                    weeklyCardioReview = journal.load(weekEndingOn(date)).weeklyCardioReview,
                    pendingWeightSuggestion = null,
                    error = "",
                )
            }
            if (ok) {
                if (switchToDayRoute) assistant.store.lastChat = false
                done()
            }
        }
    }

    fun refreshAll(requested: LocalDate = _state.value.selectedDate, initial: Boolean = false) {
        viewModelScope.launch {
            runIo(isWrite = false) {
                val plans = journal.loadPlans()
                val measurements = journal.loadMeasurements()
                val prefs = journal.loadPreferences()
                val prompt = journal.loadPrompt()
                val date = if (initial) java.time.LocalDateTime.now().dietDate(prefs.dayBoundary) else requested
                val loadedDay = journal.load(date)
                val allSummaries = journal.listDaySummaries()
                val spark = buildSevenDaySparkline(date, loadedDay, allSummaries, plans, measurements)
                val refDoc = _state.value.currentRefDoc
                    ?: runCatching { referenceRepo.loadDocument(prefs.lastReferencePath) }.getOrNull()
                _state.value = _state.value.copy(
                    selectedDate = date,
                    day = loadedDay,
                    library = journal.library(),
                    foods = journal.foods(),
                    summaries = allSummaries,
                    plans = plans,
                    measurements = measurements,
                    preferences = prefs,
                    aiPrompt = prompt,
                    currentRefDoc = refDoc,
                    sevenDayPoints = spark,
                    weeklyCardioReview = journal.load(weekEndingOn(date)).weeklyCardioReview,
                    pendingWeightSuggestion = null,
                    error = "",
                )
            }
        }
    }

    private fun buildSevenDaySparkline(
        anchorDate: LocalDate,
        anchorDay: Day,
        summaries: List<DaySummary>,
        plans: List<PlanEntry>,
        measurements: List<MeasurementEntry>,
    ): List<SparklinePoint> {
        val summaryMap = summaries.associateBy { it.date }
        return (6 downTo 0).map { offset ->
            val d = anchorDate.minusDays(offset.toLong())
            if (d == anchorDate) {
                SparklinePoint(
                    date = d,
                    hasMealRecord = anchorDay.meals.isNotEmpty(),
                    adjustedKcal = anchorDay.total.kcal,
                    targetKcal = anchorDay.target?.kcal,
                )
            } else {
                val sum = summaryMap[d]
                val fallbackTarget = sum?.targetKcal
                    ?: EffectivePlanResolver.resolveBlankDay(d, plans, measurements).target?.kcal
                SparklinePoint(
                    date = d,
                    hasMealRecord = (sum?.mealCount ?: 0) > 0,
                    adjustedKcal = sum?.adjustedMacros?.kcal ?: BigDecimal.ZERO,
                    targetKcal = fallbackTarget,
                )
            }
        }
    }

    fun commitDay(
        date: LocalDate = _state.value.selectedDate,
        change: (Day) -> Day,
        draftPhotos: List<java.util.UUID> = emptyList(),
        starred: Set<java.util.UUID> = emptySet(),
        done: (Day) -> Unit = {},
    ) {
        viewModelScope.launch {
            var saved: Day? = null
            val ok = runIo(isWrite = true) {
                val next = journal.updateWithFavorites(date, draftPhotos.associateWith { app.photoDraft(it) }, starred, change)
                saved = next
                reloadAfterWrite(date, next)
            }
            val s = saved
            if (ok && s != null) done(s)
        }
    }

    fun applyChanges(changes: List<Proposal.Change>, done: () -> Unit) {
        viewModelScope.launch {
            if (runIo(true) {
                journal.applyChanges(changes)
                val date = _state.value.selectedDate
                reloadAfterWrite(date, journal.load(date))
            }) done()
        }
    }

    fun previewFood(old: FoodProfile?, next: FoodProfile, mergeInto: FoodProfile? = null, done: (FoodPreview) -> Unit) {
        viewModelScope.launch {
            var preview: FoodPreview? = null
            if (runIo(false) { preview = journal.previewFood(old, next, mergeInto) }) done(requireNotNull(preview))
        }
    }

    fun reviseMetadata(changes: List<MetadataChange>, failed: () -> Unit, done: () -> Unit = {}) {
        viewModelScope.launch {
            if (runIo(true) {
                journal.reviseMetadata(changes)
                val date = _state.value.selectedDate
                reloadAfterWrite(date, journal.load(date))
            }) done() else failed()
        }
    }

    fun commitFood(preview: FoodPreview, selected: Set<java.util.UUID>, done: () -> Unit) {
        viewModelScope.launch {
            if (runIo(true) {
                journal.commitFood(preview, selected)
                val date = _state.value.selectedDate
                reloadAfterWrite(date, journal.load(date))
            }) done()
        }
    }

    fun changeLibrary(old: LibraryItem?, next: LibraryItem?, origin: Pair<LocalDate, Meal>? = null, done: () -> Unit = {}) {
        viewModelScope.launch {
            if (runIo(true) {
                journal.changeLibrary(old, next, origin)
                val date = _state.value.selectedDate
                reloadAfterWrite(date, journal.load(date))
            }) done()
        }
    }

    fun switchDayTypeOnCurrentDay(newDayType: DayType, done: () -> Unit = {}) {
        val cur = _state.value
        val day = cur.day ?: return
        val plan = cur.activePlan
        commitDay(day.date, { current ->
            val updatedTarget = plan?.targetFor(newDayType) ?: current.target
            current.copy(dayType = newDayType, target = updatedTarget)
        }) { done() }
    }

    fun saveDayTargetWithBoundary(newTarget: Target, done: () -> Unit = {}) {
        val cur = _state.value
        val date = cur.selectedDate
        val isToday = date == LocalDate.now()
        viewModelScope.launch {
            val ok = runIo(isWrite = true) {
                val currentDay = journal.load(date)
                if (isToday) {
                    val activePlan = EffectivePlanResolver.planEffectiveOn(journal.loadPlans(), date)
                    if (activePlan != null) {
                        val dt = currentDay.dayType ?: activePlan.defaultDayType
                        val updatedPlan = activePlan.withTargetFor(dt, newTarget).newRevision(date)
                        val savedDay = journal.savePlanAndApplyToDate(updatedPlan, null, date)!!
                        reloadAfterWrite(date, savedDay)
                    } else {
                        val savedDay = journal.update(date) { it.copy(target = newTarget) }
                        reloadAfterWrite(date, savedDay)
                    }
                } else {
                    val savedDay = journal.update(date) { it.copy(target = newTarget) }
                    reloadAfterWrite(date, savedDay)
                }
            }
            if (ok) done()
        }
    }

    fun saveFullPlan(
        plan: PlanEntry,
        recordBodyMeasurement: Boolean,
        applyToCurrentToday: Boolean = true,
        promptFirstPhaseFactor: Phase? = null,
        done: () -> Unit = {},
    ) {
        viewModelScope.launch {
            val today = LocalDate.now()
            val targetDate = if (applyToCurrentToday) today else null
            val measurement = if (recordBodyMeasurement) {
                MeasurementEntry(date = today, heightCm = plan.heightCm, weightKg = plan.weightKg)
            } else null
            val ok = runIo(isWrite = true) {
                journal.savePlanAndApplyToDate(plan, measurement, targetDate)
                val openDate = _state.value.selectedDate
                val refreshedDay = journal.load(openDate)
                reloadAfterWrite(openDate, refreshedDay)
                if (promptFirstPhaseFactor != null) {
                    _state.value = _state.value.copy(pendingFirstPhaseSheet = promptFirstPhaseFactor)
                }
            }
            if (ok) done()
        }
    }

    fun confirmFirstPhaseFactor(phase: Phase, chosenFactor: BigDecimal, done: () -> Unit = {}) {
        val cur = _state.value
        val active = cur.currentPlan
        _state.value = cur.copy(pendingFirstPhaseSheet = null)
        if (active == null) {
            commitDay(cur.selectedDate, { it.copy(phase = phase, factor = chosenFactor) }) { done() }
            return
        }
        val updated = when (phase) {
            Phase.CUTTING -> active.newRevision(LocalDate.now()).copy(
                phase = phase,
                cuttingFactor = chosenFactor,
                cuttingFactorConfirmed = true,
            )
            Phase.BULKING -> active.newRevision(LocalDate.now()).copy(
                phase = phase,
                bulkingFactor = chosenFactor,
                bulkingFactorConfirmed = true,
            )
        }
        saveFullPlan(updated, recordBodyMeasurement = false, applyToCurrentToday = true, done = done)
    }

    fun dismissFirstPhaseFactor() {
        _state.value = _state.value.copy(pendingFirstPhaseSheet = null)
    }

    fun updateNewMealFactor(newFactor: BigDecimal, done: () -> Unit = {}) {
        val cur = _state.value
        val date = cur.selectedDate
        val isToday = date == LocalDate.now()
        viewModelScope.launch {
            val ok = runIo(isWrite = true) {
                val activePlan = if (isToday) EffectivePlanResolver.planEffectiveOn(journal.loadPlans(), date) else null
                if (isToday && activePlan != null) {
                    val p = cur.day?.phase ?: activePlan.phase
                    val updatedPlan = when (p) {
                        Phase.CUTTING -> activePlan.newRevision(date).copy(
                            cuttingFactor = newFactor,
                            cuttingFactorConfirmed = true,
                        )
                        Phase.BULKING -> activePlan.newRevision(date).copy(
                            bulkingFactor = newFactor,
                            bulkingFactorConfirmed = true,
                        )
                    }
                    journal.savePlanAndApplyToDate(updatedPlan, null, date)
                }
                val saved = journal.update(date) { it.copy(factor = newFactor) }
                reloadAfterWrite(date, saved)
            }
            if (ok) done()
        }
    }

    fun recordBodyMeasurement(heightCm: BigDecimal, weightKg: BigDecimal, done: () -> Unit = {}) {
        val measureDate = _state.value.selectedDate
        viewModelScope.launch {
            val ok = runIo(isWrite = true) {
                val (updatedDay, suggestion) = journal.recordMeasurement(measureDate, heightCm, weightKg)
                reloadAfterWrite(measureDate, updatedDay)
                _state.value = _state.value.copy(pendingWeightSuggestion = suggestion.takeIf { measureDate == LocalDate.now() })
            }
            if (ok) done()
        }
    }

    fun acceptWeightGoalSuggestion(done: () -> Unit = {}) {
        val sug = _state.value.pendingWeightSuggestion ?: return
        if (!_state.value.isToday) return
        saveFullPlan(sug.proposedPlan, recordBodyMeasurement = false, applyToCurrentToday = true, done = done)
    }

    fun dismissWeightGoalSuggestion() {
        _state.value = _state.value.copy(pendingWeightSuggestion = null)
    }

    fun updatePreferences(transform: (UserPreferences) -> UserPreferences, done: () -> Unit = {}) {
        viewModelScope.launch {
            val next = transform(_state.value.preferences)
            val ok = runIo(isWrite = true) {
                journal.savePreferences(next)
                ReminderScheduler.sync(app, next)
                _state.value = _state.value.copy(preferences = next)
            }
            if (ok) done()
        }
    }

    fun saveAiPrompt(newPrompt: String, done: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = runIo(isWrite = true) {
                journal.savePrompt(newPrompt)
                _state.value = _state.value.copy(aiPrompt = newPrompt)
            }
            if (ok) done()
        }
    }

    fun openReference(path: String, anchor: String? = null, fromRoute: MainRoute? = null) {
        viewModelScope.launch {
            runIo(isWrite = false) {
                val doc = referenceRepo.loadDocument(path)
                val nextPrefs = _state.value.preferences.copy(lastReferencePath = doc.meta.path)
                journal.savePreferences(nextPrefs)
                _state.value = _state.value.copy(
                    route = MainRoute.REFERENCE,
                    currentRefDoc = doc,
                    currentRefAnchor = anchor,
                    refSearchQuery = "",
                    refSearchHits = emptyList(),
                    refReturnRoute = fromRoute ?: _state.value.refReturnRoute,
                    preferences = nextPrefs,
                )
            }
        }
    }

    fun searchReference(query: String) {
        _state.value = _state.value.copy(refSearchQuery = query)
        viewModelScope.launch {
            val hits = withContext(Dispatchers.IO) { referenceRepo.searchAll(query) }
            if (_state.value.refSearchQuery == query) {
                _state.value = _state.value.copy(refSearchHits = hits)
            }
        }
    }

    fun saveReferenceNote(path: String, note: String, done: () -> Unit = {}) {
        viewModelScope.launch {
            val ok = runIo(isWrite = true) {
                referenceRepo.saveUserNote(path, note)
                val doc = referenceRepo.loadDocument(path)
                _state.value = _state.value.copy(currentRefDoc = doc)
            }
            if (ok) done()
        }
    }

    fun applyCardioWeeklyKcal(weeklyKcal: BigDecimal, done: () -> Unit = {}) {
        val plan = _state.value.currentPlan ?: return
        val updated = runCatching { plan.withWeeklyCardio(weeklyKcal, null, LocalDate.now()) }.getOrElse {
            _state.value = _state.value.copy(error = it.message ?: "无法更新有氧预估，请检查每日目标。")
            return
        }
        saveFullPlan(updated, recordBodyMeasurement = false, applyToCurrentToday = true, done = done)
    }

    fun saveWeeklyCardioReview(review: WeeklyCardioReview, done: () -> Unit = {}) {
        val selected = _state.value.selectedDate
        viewModelScope.launch {
            val saved = runIo(isWrite = true) {
                journal.saveWeeklyCardioReview(weekEndingOn(selected), review)
                reloadAfterWrite(selected, journal.load(selected))
            }
            if (saved) done()
        }
    }

    fun exportToFolder(uri: Uri, onFinished: (String) -> Unit) {
        viewModelScope.launch {
            var result = ""
            val ok = runIo(isWrite = false) {
                val files = journal.exportAllMarkdownFiles().filterKeys { assistant.options.backupChats || !it.startsWith("conversations/") }
                result = SafBackupHelper.exportToTree(app, uri, files, assistant.options.backupPhotos)
            }
            if (ok) onFinished(result)
        }
    }

    fun importFromFolder(uri: Uri, onFinished: (String) -> Unit) {
        viewModelScope.launch {
            var summary: ImportSummary? = null
            val ok = runIo(isWrite = true) {
                val imported = SafBackupHelper.importTree(app, uri, journal)
                summary = imported
                val openDate = _state.value.selectedDate
                val day = journal.load(openDate)
                reloadAfterWrite(openDate, day)
                _state.value = _state.value.copy(
                    preferences = journal.loadPreferences(),
                    aiPrompt = journal.loadPrompt(),
                    currentRefDoc = null,
                    pendingWeightSuggestion = null,
                    pendingConflicts = imported.conflicts,
                    tamperedNoticeDates = imported.externalTamperedDates,
                )
            }
            val finalSummary = summary
            if (ok && finalSummary != null) {
                ReminderScheduler.sync(app, _state.value.preferences)
                onFinished("导入成功！共恢复 ${finalSummary.importedDays} 篇饮食日记与 ${finalSummary.importedMeasurements} 次体重记录。")
            }
        }
    }

    fun resolveImportConflict(item: ImportConflictItem, useImported: Boolean) {
        viewModelScope.launch {
            runIo(isWrite = true) {
                journal.resolveConflict(item, useImported)
                val rem = _state.value.pendingConflicts.filterNot { it.date == item.date }
                val openDate = _state.value.selectedDate
                reloadAfterWrite(openDate, journal.load(openDate))
                _state.value = _state.value.copy(pendingConflicts = rem)
            }
        }
    }

    fun dismissTamperedNotice(jumpToDate: LocalDate?) {
        _state.value = _state.value.copy(tamperedNoticeDates = emptyList())
        if (jumpToDate != null) {
            openDate(jumpToDate, switchToDayRoute = true)
        }
    }

    private fun reloadAfterWrite(date: LocalDate, updatedDay: Day) {
        val summaries = journal.listDaySummaries()
        val plans = journal.loadPlans()
        val measurements = journal.loadMeasurements()
        val spark = buildSevenDaySparkline(date, updatedDay, summaries, plans, measurements)
        val previous = _state.value
        val suggestion = previous.pendingWeightSuggestion?.takeIf {
            date == LocalDate.now() && updatedDay.body == it.newBody && updatedDay.dayType == previous.day?.dayType &&
                plans == previous.plans
        }
        _state.value = previous.copy(
            selectedDate = date,
            day = updatedDay,
            pendingWeightSuggestion = suggestion,
            library = journal.library(),
            foods = journal.foods(),
            summaries = summaries,
            plans = plans,
            measurements = measurements,
            sevenDayPoints = spark,
            weeklyCardioReview = journal.load(weekEndingOn(date)).weeklyCardioReview,
            error = "",
        )
    }

    private suspend fun runIo(isWrite: Boolean, block: () -> Unit): Boolean {
        if (isWrite && _state.value.busy) return false
        if (isWrite) _state.value = _state.value.copy(busy = true)
        return try {
            withContext(Dispatchers.IO) { block() }
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            val message = failure.message.orEmpty()
            val reason = when {
                message.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}\\.md：.*")) -> message.substringBefore('：') + "：日记格式有误或版本不受支持，原文件还在。"
                message.startsWith("不支持此") -> "当前版本无法读取这份数据，已保留原件。"
                message.startsWith("关联记录有变化") || message.startsWith("食物档案已变化") -> "关联记录有变化，请重新预览后保存。"
                message == "该时段已有餐次" -> "这个时段已标记跳过或已有餐次，请先核对时段。"
                isWrite -> "这次没存好，请再试一次。"
                else -> "这页暂时打不开，原文件还在。"
            }
            _state.value = _state.value.copy(error = reason)
            false
        } finally {
            if (isWrite) _state.value = _state.value.copy(busy = false)
        }
    }
}
