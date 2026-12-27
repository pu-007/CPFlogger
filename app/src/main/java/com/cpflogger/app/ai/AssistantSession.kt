package com.cpflogger.app.ai

import android.app.Application
import android.net.Uri
import android.graphics.ImageDecoder
import java.io.File
import androidx.compose.runtime.*
import com.cpflogger.app.*
import com.cpflogger.app.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.time.LocalDate
import kotlinx.coroutines.CoroutineStart

const val MAX_PHOTOS = 5

internal class DraftCleanup {
    private var started = false

    @Synchronized
    fun onFirstSession(cache: File) {
        if (started) return
        started = true
        val draft = Regex("[0-9a-f-]{36}\\.jpg(?:\\.tmp)?")
        for (folder in listOf("meal-drafts", "camera")) {
            File(cache, folder).listFiles().orEmpty().filter { it.isFile && draft.matches(it.name) }.forEach { it.delete() }
        }
    }
}

private val draftCleanup = DraftCleanup()

internal fun <T> candidatePhotos(sent: List<T>, savePhotos: Boolean, mealReady: Boolean, waiting: Boolean): List<T> =
    if (savePhotos && mealReady && !waiting) sent.distinct() else emptyList()

internal data class QuestionContext(val prompt: String, private val beforeAnswer: String? = null) {
    fun answer(query: String) = QuestionContext("$prompt\n$query", prompt)
    fun reselect() = QuestionContext(requireNotNull(beforeAnswer))
    fun restrictHistory(cards: MealTools, refs: List<Citation>, photos: List<UUID>) =
        beforeAnswer != null || cards.questions.isNotEmpty() || refs.isNotEmpty() || photos.isNotEmpty()
}

internal fun Service.allowsProposal(cards: MealTools) = tools && !cards.invalid && cards.questions.isEmpty()

private fun String.onlyThisTurn() = listOf("仅这次", "仅本次", "只这次", "只限本次", "仅本轮", "记住", "忘掉", "遗忘").any { it in this }

private fun String.hasMemoryProposal() = lineSequence().any { it.trimStart().startsWith("记忆 ") }

internal fun List<Turn>.permittedHistory(options: AiOptions = AiOptions()): List<Turn> {
    if (options.access == "仅手动引用") return emptyList()
    return filterIndexed { index, turn ->
        val user = if (turn.user) turn else getOrNull(index - 1)?.takeIf { it.user }
        val reply = if (!turn.user) turn else getOrNull(index + 1)?.takeUnless { it.user }
        user?.privateContext != true && reply?.privateContext != true && user?.text?.onlyThisTurn() != true &&
            reply?.text?.hasMemoryProposal() != true
    }.budgetedHistory(options.limit / 2)
}

internal fun Chat.withReply(query: String, reply: String, sources: List<Citation>, restricted: Boolean): Chat {
    val limited = restricted || query.onlyThisTurn() || reply.hasMemoryProposal() || sources.any {
        it.label.startsWith("当前临时状态") || it.label.startsWith("个人偏好") || "天习惯" in it.label || it.label.startsWith("饮食库整理") || it.content.startsWith("默认规格（")
    }
    return copy(title = title.ifBlank { query.take(26) }, turns = turns + Turn(true, query, limited) + Turn(false, reply, limited))
}

class AssistantSession(private val app: Application,private val model: DayModel,private val scope: CoroutineScope) {
    init { draftCleanup.onFirstSession(app.cacheDir) }
    val store = ServiceStore(app)
    val personal = PersonalFiles(app.filesDir)
    var options by mutableStateOf(runCatching { store.load() }.getOrDefault(AiOptions()))
    var needsMode by mutableStateOf(!store.hasMode && listOf("journal","profile","settings","library").none { File(app.filesDir,it).exists() })
        private set
    fun chooseOffline() {
        store.chooseOffline()
        needsMode = false
    }
    var error by mutableStateOf("")
    internal var memoryRevision by mutableIntStateOf(0)
    internal fun invalidateMemory() {
        memoryRevision++
        sessionHistory = null
        app.getSystemService(android.app.NotificationManager::class.java).cancel(1002)
        if (busy) stop()
        proposalActive = false; awaitingAnswers = false; frozen = null; used = emptyList(); reuse = emptyList()
        questionContext = null; answerText = ""; trace = emptyList(); summary = ""; stage = ""
        answered = emptyList(); questions = emptyList(); candidate = null; labelDraft = null; metadata = emptyList(); starred = emptySet()
    }
    private var sessionHistory: List<Turn>? = null
    private var taskHistory = emptyList<Turn>()
    var chat by mutableStateOf(Chat())
    var draft by mutableStateOf("")
    var refs by mutableStateOf(listOf<Citation>())
    var used by mutableStateOf(listOf<Citation>())
    var photos by mutableStateOf(listOf<UUID>())
    var activePhotos by mutableStateOf(listOf<UUID>())
    var menu by mutableStateOf<LibraryItem?>(null)
    var mealTime: java.time.LocalTime? = null
    var mealSlot: MealSlot? = null
    var mealFactor: java.math.BigDecimal? = null
    var replyDate by mutableStateOf<LocalDate?>(null)
    var logged by mutableStateOf<Pair<LocalDate, UUID>?>(null)
    internal var labelReminder by mutableStateOf<FoodProfile?>(null)
    fun remindFor(meal: Meal, state: AppUiState) {
        if (!options.enabled || state.preferences.guidance == Guidance.QUIET || !state.isToday) return
        val ids = meal.items.mapNotNull { it.ref?.food }.toSet()
        val reminders = runCatching { personal.labelReminders() }.getOrNull() ?: return
        labelReminder = state.foods.firstOrNull { it.id in ids && it.labelDue(reminders, LocalDate.now()) }
    }
    var busy by mutableStateOf(false)
    var loading by mutableIntStateOf(0)
    var proposalActive by mutableStateOf(false)
    internal var questions by mutableStateOf(emptyList<Question>())
    internal var candidate by mutableStateOf<Meal?>(null)
    internal var labelDraft by mutableStateOf<LabelDraft?>(null)
    internal var metadata by mutableStateOf(emptyList<com.cpflogger.app.data.MetadataChange>())
    internal var pendingRows by mutableStateOf(emptyList<FoodItem>())
    internal var starred by mutableStateOf(emptySet<UUID>())
    internal var answered by mutableStateOf(emptyList<Question>())
    internal var answerText by mutableStateOf("")
    internal var awaitingAnswers by mutableStateOf(false)
        private set
    internal fun answer(text: String) {
        if (busy || loading != 0 || questions.isEmpty()) return
        answered = questions
        answerText = text
        draft = listOf("补充回答：$text", draft.trim()).filter(String::isNotBlank).joinToString("\n")
        send()
    }
    internal fun reselect() {
        if (busy || !canReselect || answered.isEmpty()) return
        questionContext = questionContext?.reselect() ?: return
        reuse = emptyList(); used = emptyList(); trace = emptyList(); summary = ""; stage = ""
        photos = (sentPhotos + photos).distinct().take(MAX_PHOTOS)
        refs = (sentRefs + refs).distinct()
        activePhotos = emptyList()
        questions = answered; candidate = null; labelDraft = null; metadata = emptyList(); starred = emptySet(); answerText = ""
        answered = emptyList(); proposalActive = false; awaitingAnswers = true
    }
    var job: Job? = null
    private val photoJobs = mutableSetOf<Job>()
    var question by mutableStateOf("")
    var stage by mutableStateOf("")
    var streamText by mutableStateOf("")
    var summary by mutableStateOf("")
    var effort by mutableStateOf<String?>(null)
    var started by mutableLongStateOf(0L)
    var trace by mutableStateOf(emptyList<Progress.Tool>())
    var firstTextMillis by mutableStateOf<Long?>(null)
    var firstSummaryMillis by mutableStateOf<Long?>(null)
    var responseMillis by mutableStateOf<Long?>(null)
    var requests by mutableIntStateOf(0)
    var characterSpeed by mutableStateOf<Long?>(null)
    var retryable by mutableStateOf(false)
    internal var originalMeal by mutableStateOf<Meal?>(null)
    private var revision = 0L
    private var owner = 0L
    val photoOwner get() = "${chat.id}:$owner"
    private var frozen: AppUiState? = null
    internal var taskTime = nowTime()
        private set
    private var taskZone = java.time.ZoneId.systemDefault()
    private var reuse = emptyList<Pair<String, String>>()
    private var sentPhotos = emptyList<UUID>()
    private var sentRefs = emptyList<Citation>()
    private var questionContext: QuestionContext? = null
    private var taskId = UUID.randomUUID()
    val canInterrupt get() = loading == 0 && (draft.isNotBlank() || sentPhotos != photos || sentRefs != refs)
    internal val canReselect get() = loading == 0 && (sentPhotos + photos).distinct().size <= MAX_PHOTOS
    fun stop() {
        revision++
        job?.cancel(); job = null
        retryable = busy
        if (busy) draft = listOf(question, draft).filter(String::isNotBlank).joinToString("\n")
        if (busy && questionContext != null) awaitingAnswers = true
        reuse = emptyList()
        busy = false; frozen = null; question = ""; stage = ""; summary = ""; candidate = null; labelDraft = null; pendingRows = emptyList()
    }
    fun start(next: Chat = Chat()) {
        owner++
        sessionHistory = null
        labelReminder = null
        stop(); effort = null
        trace = emptyList(); retryable = false; originalMeal = null; reuse = emptyList()
        questionContext = null; awaitingAnswers = false
        questions = emptyList(); answered = emptyList(); answerText = ""; starred = emptySet(); streamText = ""
        releaseDrafts()
        metadata = emptyList()
        sentPhotos = emptyList(); sentRefs = emptyList()
        chat = next; draft = ""; used = emptyList(); refs = emptyList(); photos = emptyList(); activePhotos = emptyList()
        replyDate = null; mealFactor = null
        mealTime = null; mealSlot = null; logged = null; menu = null; error = ""; proposalActive = false
        taskId = UUID.randomUUID()
    }
    private fun releaseDrafts() {
        val kept = (sentPhotos + activePhotos + photos).distinct()
        deleteWhenIdle(kept)
        photos = emptyList(); activePhotos = emptyList()
    }
    private var pendingDeletes = emptySet<UUID>()
    private fun deleteWhenIdle(ids: Collection<UUID>) {
        if (busy || loading > 0 || job?.isActive == true || photoJobs.isNotEmpty()) pendingDeletes = pendingDeletes + ids
        else ids.distinct().forEach { app.photoDraft(it).delete() }
    }
    private fun drainDeletes() {
        if (busy || loading > 0 || job?.isActive == true || photoJobs.isNotEmpty()) return
        val ready = pendingDeletes
        pendingDeletes = emptySet()
        ready.forEach { app.photoDraft(it).delete() }
    }
    fun removePhoto(id: UUID) {
        if (busy) stop()
        reuse = emptyList()
        photos = photos - id
        activePhotos = activePhotos - id
        sentPhotos = sentPhotos - id
        deleteWhenIdle(listOf(id))
    }
    fun selectRefs(selected: List<Citation>) {
        if (refs.any { it !in selected }) {
            if (busy) stop()
            sentRefs = sentRefs.filter { it in selected }
            reuse = emptyList()
        }
        refs = selected
    }
    fun recorded(day: LocalDate, id: UUID) {
        frozen = null
        questionContext = null; awaitingAnswers = false
        candidate = null; starred = emptySet(); answered = emptyList(); answerText = ""
        logged = day to id
        proposalActive = false
        val saved = (activePhotos + sentPhotos).distinct().filterNot { it in photos }
        sentPhotos = emptyList(); sentRefs = emptyList()
        activePhotos = emptyList()
        deleteWhenIdle(saved)
    }
    fun save(config: AiOptions) {
        store.save(config)
        if (options.patterns != config.patterns) com.cpflogger.app.system.ReminderScheduler.sync(app, model.state.value.preferences)
        if (!config.enabled || options.service != config.service || config.access != options.access || options.patterns != config.patterns ||
            config.limit < options.limit || options.photos && !config.photos || config.instruction != options.instruction) start()
        if (!config.photos) {
            val dropped = activePhotos
            activePhotos = emptyList()
            deleteWhenIdle(dropped)
        }
        options = config; needsMode = false; app.syncShortcuts(config.enabled)
    }
    private var pendingPhotos by mutableIntStateOf(0)
    val processingPhotos get() = pendingPhotos
    private val photoQueue = Mutex()
    val photoCount get() = photos.size + pendingPhotos
    val canAddPhoto get() = photoCount < MAX_PHOTOS
    fun addPhoto(uri: Uri) {
        if (uri.scheme == "content") addPhoto(ImageDecoder.createSource(app.contentResolver,uri))
    }
    fun addPhoto(source: ImageDecoder.Source, capture: File? = null, saveOriginal: Boolean = false) {
        if (!canAddPhoto) { capture?.delete(); error = "每次最多发送 $MAX_PHOTOS 张照片"; return }
        val generation = owner
        pendingPhotos++
        loading++
        val worker = scope.launch {
            try {
                photoQueue.withLock {
                    if (capture != null && saveOriginal) {
                        val saved = withContext(Dispatchers.IO) { runCatching { saveCameraOriginal(app, capture) }.isSuccess }
                        if (!saved && generation == owner) error = "原图未能存相册，照片仍可发送"
                    }
                    if (generation != owner) return@withLock
                    val file = withContext(Dispatchers.IO) { app.compressedPhoto(source) }
                    if (generation == owner) photos = photos + file else app.photoDraft(file).delete()
                }
            } catch (_: Exception) { if (generation == owner) error = "无法读取这张图片，请重新选择" }
            finally { loading--; pendingPhotos--; capture?.delete(); drainDeletes() }
        }
        photoJobs += worker
        worker.invokeOnCompletion {
            scope.launch(Dispatchers.Main.immediate) { photoJobs -= worker; drainDeletes() }
        }
    }
    private fun loadRefs(block: () -> List<Citation>) {
        val generation = owner
        loading++
        scope.launch {
            try {
                val data = withContext(Dispatchers.IO) { block() }
                if (generation == owner) refs = (refs + data).distinct()
            } catch (_: Exception) { if (generation == owner) error = "无法读取资料，请重新选择" }
            finally { loading-- }
        }
    }
    fun referenceDays(end: LocalDate, count: Int) = loadRefs {
        require(count in 1..90)
        List(count) { model.journal.load(end.minusDays(it.toLong())).citation() }
    }
    fun file(uri: Uri) {
        if (uri.scheme != "content") return
        loadRefs {
            val text = requireNotNull(app.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                val buffer = CharArray(options.limit)
                var size = 0
                while (size < buffer.size) {
                    val read = reader.read(buffer,size,buffer.size-size)
                    if (read < 0) break
                    size += read
                }
                require(size > 0)
                String(buffer,0,size)
            }
            listOf(Citation("文本附件 · ${uri.lastPathSegment?.substringAfterLast('/')?.takeLast(48)} · ${uri.hashCode().toUInt().toString(16)}",text))
        }
    }
    fun send() {
        if (!options.enabled || loading > 0 || busy && !canInterrupt) return
        val supplement = draft.trim().ifBlank {
            when {
                busy -> "按最新的照片和引用重新判断"
                photos.isNotEmpty() -> "请根据照片估算这一餐"
                else -> return
            }
        }
        val continuation = awaitingAnswers
        val state = if (busy || continuation) frozen ?: model.state.value else model.state.value
        val query = if (busy) question + "\n补充更正：" + supplement else supplement
        if (!busy && !continuation) {
            deleteWhenIdle((activePhotos + sentPhotos).filterNot { it in photos })
            activePhotos = emptyList()
            taskId = UUID.randomUUID()
            taskTime = mealTime ?: if (state.isToday) nowTime() else java.time.LocalTime.NOON
            taskZone = java.time.ZoneId.systemDefault()
            reuse = emptyList()
            originalMeal = state.day?.meals?.find { it.id == logged?.second && state.selectedDate == logged?.first }
            questionContext = null
        }
        val original = questionContext
        val request = original?.answer(query) ?: QuestionContext(query)
        val fullQuery = request.prompt
        awaitingAnswers = false
        val turn = ++revision
        val previous = job
        previous?.cancel()
        val newPhotos = photos
        val requested = options.service.copy(effort = effort ?: options.service.effort)
        val config = options.copy(service = requested.forTask(fullQuery, newPhotos.isNotEmpty(), ProbeHistory(app).read(requested)))
        val current = chat
        val selected = refs
        val previousQueries = if (busy) reuse else emptyList()
        if (!busy && !continuation) { answered = emptyList(); answerText = "" }
        candidate = null; labelDraft = null; starred = emptySet(); questions = emptyList(); pendingRows = emptyList()
        metadata = emptyList()
        val editing = originalMeal
        val requestedTime = editing?.time ?: taskTime
        val cards = MealTools(requestedTime,
            editing?.factor ?: mealFactor ?: state.day?.factor ?: java.math.BigDecimal.ONE, editing?.id ?: taskId,
            state.selectedDate, editing?.zone ?: taskZone, state.preferences.dayBoundary, editing, mealSlot)
        frozen = state; sentPhotos = newPhotos; sentRefs = selected
        question = query; draft = ""; streamText = ""; summary = ""; stage = "准备资料"
        started = System.nanoTime()
        firstTextMillis = null; firstSummaryMillis = null; responseMillis = null; requests = 0
        val prior = if (original != null) taskHistory else (sessionHistory ?: current.turns.permittedHistory(config)).budgetedHistory(config.limit / 2)
        if (original == null) taskHistory = prior
        retryable = false; trace = emptyList(); used = emptyList()
        busy = true; error = ""; proposalActive = false
        val timing = Timing()
        characterSpeed = null
        val launched = scope.launch(start = CoroutineStart.LAZY) {
            try {
                previous?.join()
                val (reply,sources, memories) = withContext(Dispatchers.IO) {
                    val context = AssistantContext(app.assets,model.journal,model.referenceRepo,state,config,personal)
                    context.cards = cards
                    context.onPreview = { preview -> scope.launch(Dispatchers.Main.immediate) {
                        if (revision == turn && busy && chat.id == current.id) { candidate = preview; pendingRows = emptyList() }
                    } }
                    val (instructions,input) = context.build(fullQuery,selected,newPhotos.isNotEmpty())
                    val reusable = previousQueries.map { (name, argument) -> context.lookup(name, argument) }
                    val prompt = if (reusable.isEmpty()) input else "已重新核对的查询资料：\n${reusable.joinToString("\n")}\n$input"
                    val answer = ModelClient(config.service).ask(instructions,prior,prompt,newPhotos.map { app.photoDraft(it).readBytes() }, { event ->
                        timing.accept(event)
                        val speed = timing.characterSpeed
                        val rows = if (event is Progress.MealRows) cards.completeRows(event.arguments) else emptyList()
                        scope.launch(Dispatchers.Main.immediate) {
                            if (revision == turn && busy && chat.id == current.id) {
                                characterSpeed = speed
                                when (event) {
                                is Progress.Stage -> stage = event.label
                                is Progress.Tool -> { trace = trace + event; stage = "已完成 ${trace.size} 项查询" }
                                is Progress.Headers -> { requests++; if (responseMillis == null) responseMillis = event.millis; stage = "已连接，等待内容" }
                                is Progress.Summary -> {
                                    if (firstSummaryMillis == null && event.delta.isNotBlank()) firstSummaryMillis = (System.nanoTime() - started) / 1_000_000
                                    stage = "正在分析"; summary = (summary + event.delta).take(32000)
                                }
                                is Progress.Text -> {
                                    if (firstTextMillis == null && event.incremental && event.delta.isNotBlank()) firstTextMillis = (System.nanoTime() - started) / 1_000_000
                                    stage = "生成中"; streamText += event.delta
                                }
                                is Progress.MealRows -> { candidate = null; pendingRows = rows; stage = "核对食物 · ${rows.size} 项" }
                                is Progress.Usage, is Progress.Effort -> Unit
                                }
                            }
                        }
                    }, toolNames = context.toolNames, completedCard = cards::completedCard) { name, argument ->
                        ensureActive()
                        val result = context.lookup(name, argument)
                        if (name in setOf("guide", "match_food", "menu", "time_context", "coverage", "diary", "range", "budget", "patterns")) {
                            scope.launch(Dispatchers.Main.immediate) {
                                if (revision == turn && busy && chat.id == current.id) reuse = (reuse + (name to argument)).distinct().takeLast(6)
                            }
                        }
                        result
                    }
                    Triple(answer, context.used.values.toList(), context.includedMemory)
                }
                ensureActive()
                if (revision != turn || chat.id != current.id) return@launch
                val next = current.withReply(query, reply, sources, request.restrictHistory(cards, selected, newPhotos))
                withContext(Dispatchers.IO) { personal.save(next); runCatching { personal.markUsed(memories) } }
                if (revision != turn || chat.id != current.id) return@launch
                reuse = emptyList()
                sessionHistory = (prior + Chat().withReply(fullQuery, reply, emptyList(), selected.isNotEmpty()).turns.permittedHistory(config)).budgetedHistory(config.limit / 2)
                chat = next; used = sources; proposalActive = config.service.allowsProposal(cards); replyDate = state.selectedDate
                if (cards.invalid) error = "候选资料不完整，请补充后再试。"
                questions = cards.questions
                labelDraft = cards.label
                metadata = cards.changes
                awaitingAnswers = questions.isNotEmpty()
                questionContext = request
                pendingRows = emptyList()
                if (!awaitingAnswers) {
                    photos = photos - newPhotos.toSet()
                    refs = refs - selected.toSet()
                    val mealReady = proposalActive && cards.changes.isEmpty() && cards.label == null && (cards.meal != null || reply.lineSequence().any { parseMeal(it.trim().removePrefix("- ")) != null })
                    activePhotos = candidatePhotos(newPhotos, options.photos, mealReady, awaitingAnswers)
                    val active = if (answered.isNotEmpty()) newPhotos.toSet() else activePhotos.toSet()
                    newPhotos.filterNot { it in active }.forEach {
                        app.photoDraft(it).delete()
                    }
                }
                candidate = cards.meal
                streamText = ""
                question = ""; effort = null
                val elapsed = "%.1f".format(java.util.Locale.ROOT, (System.nanoTime() - started) / 1_000_000_000.0)
                stage = "${if (awaitingAnswers) "等待你补充" else "已完成"} · $elapsed 秒 · ${sources.size} 份资料"
            } catch (_: TimeoutCancellationException) { if (revision == turn) error = "请求超时，内容已保留。请重试。" }
            catch (e: CancellationException) { throw e }
            catch (failure: Exception) { if (revision == turn) error = failure.requestHint(newPhotos.isNotEmpty()) }
            finally {
                if (revision == turn) {
                    busy = false
                    if (!awaitingAnswers && answered.isEmpty()) frozen = null
                    if (question.isNotEmpty()) {
                        candidate = null; pendingRows = emptyList(); retryable = true; frozen = null; reuse = emptyList()
                        awaitingAnswers = original != null
                        draft = listOf(question, draft).filter(String::isNotBlank).joinToString("\n")
                        question = ""; stage = ""
                    }
                }
            }
        }
        launched.invokeOnCompletion {
            scope.launch(Dispatchers.Main.immediate) {
                if (job === launched) job = null
                drainDeletes()
            }
        }
        job = launched
        launched.start()
    }
}
