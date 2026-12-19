package com.cpflogger.app.ai

import android.app.Application
import android.net.Uri
import android.graphics.ImageDecoder
import java.io.File
import androidx.compose.runtime.*
import com.cpflogger.app.*
import com.cpflogger.app.domain.*
import kotlinx.coroutines.*
import java.util.UUID
import java.time.LocalDate

const val MAX_PHOTOS = 5

class AssistantSession(private val app: Application,private val model: DayModel,private val scope: CoroutineScope) {
    val store = ServiceStore(app)
    val personal = PersonalFiles(app.filesDir)
    var options by mutableStateOf(runCatching { store.load() }.getOrDefault(AiOptions()))
    var error by mutableStateOf("")
    var chat by mutableStateOf(Chat())
    var draft by mutableStateOf("")
    var refs by mutableStateOf(listOf<Citation>())
    var used by mutableStateOf(listOf<Citation>())
    var photos by mutableStateOf(listOf<UUID>())
    var activePhotos by mutableStateOf(listOf<UUID>())
    var menu by mutableStateOf<LibraryItem?>(null)
    var mealTime: java.time.LocalTime? = null
    var mealFactor: java.math.BigDecimal? = null
    var replyDate by mutableStateOf<LocalDate?>(null)
    var logged by mutableStateOf<Pair<LocalDate, UUID>?>(null)
    var busy by mutableStateOf(false)
    var loading by mutableIntStateOf(0)
    var proposalActive by mutableStateOf(false)
    var job: Job? = null
    fun start(next: Chat = Chat()) {
        job?.cancel(); job = null; busy = false
        discardDrafts()
        chat = next; draft = ""; used = emptyList(); refs = emptyList(); photos = emptyList(); activePhotos = emptyList()
        replyDate = null; mealFactor = null
        mealTime = null; logged = null; menu = null; error = ""; proposalActive = false
    }
    fun discardDrafts() {
        (photos + activePhotos).forEach { app.photoDraft(it).delete() }
        photos = emptyList(); activePhotos = emptyList()
    }
    fun recorded(day: LocalDate, id: UUID) {
        logged = day to id
        proposalActive = false
        activePhotos.forEach { app.photoDraft(it).delete() }
        activePhotos = emptyList()
    }
    fun save(config: AiOptions) {
        store.save(config)
        if (!config.enabled || options.service != config.service || config.access != options.access || options.patterns != config.patterns) start()
        if (!config.photos) {
            activePhotos.forEach { app.photoDraft(it).delete() }
            activePhotos = emptyList()
        }
        options = config; app.syncShortcuts(config.enabled)
    }
    private var pendingPhotos by mutableIntStateOf(0)
    val canAddPhoto get() = !busy && photos.size + pendingPhotos < MAX_PHOTOS
    fun addPhoto(uri: Uri) {
        if (uri.scheme == "content") addPhoto(ImageDecoder.createSource(app.contentResolver,uri))
    }
    fun addPhoto(source: ImageDecoder.Source, capture: File? = null) {
        if (!canAddPhoto) { capture?.delete(); error = "每次最多发送 $MAX_PHOTOS 张照片"; return }
        val owner = chat
        pendingPhotos++
        loading++
        scope.launch {
            try {
                val file = withContext(Dispatchers.IO) { app.compressedPhoto(source) }
                if (chat === owner) photos = photos + file else app.photoDraft(file).delete()
            } catch (_: Exception) { if (chat === owner) error = "无法读取这张图片，请重新选择" }
            finally { loading--; pendingPhotos--; capture?.delete() }
        }
    }
    private fun loadRefs(block: () -> List<Citation>) {
        val id = chat.id
        loading++
        scope.launch {
            try {
                val data = withContext(Dispatchers.IO) { block() }
                if (chat.id == id) refs = (refs + data).distinct()
            } catch (_: Exception) { if (chat.id == id) error = "无法读取资料，请重新选择" }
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
        if (!options.enabled || busy || loading > 0) return
        val query = draft.trim().ifBlank { if (photos.isEmpty()) return else "请根据照片估算这一餐" }
        val newPhotos = photos
        val config = options
        val current = chat
        val selected = refs
        val state = model.state.value
        val prior = current.turns.takeLast(12).filterNot { turn ->
            turn.user && listOf("仅这次","仅本次","只这次","这次不要记住").any { it in turn.text }
        }
        busy = true; error = ""; proposalActive = false
        job = scope.launch {
            try {
                val (reply,sources) = withContext(Dispatchers.IO) {
                    val context = AssistantContext(app.assets,model.journal,model.referenceRepo,state,config,personal)
                    val cardio = prior.any { it.user && "有氧" in it.text }
                    val (instructions,input) = context.build(if (cardio) "有氧对话：$query" else query,selected,newPhotos.isNotEmpty())
                    val answer = ModelClient(config.service).ask(instructions,prior,input,newPhotos.map { app.photoDraft(it).readBytes() },context::lookup)
                    answer to context.used.values.toList()
                }
                ensureActive()
                val next = current.copy(title = current.title.ifBlank { query.take(26) },turns = current.turns + Turn(true,query) + Turn(false,reply))
                withContext(Dispatchers.IO) { personal.save(next) }
                chat = next; used = sources; draft = ""; photos = emptyList(); refs = emptyList(); proposalActive = true; replyDate = state.selectedDate
                if (options.photos) activePhotos = (activePhotos + newPhotos).distinct()
                else newPhotos.forEach { app.photoDraft(it).delete() }
            } catch (_: TimeoutCancellationException) { error = "请求超时，内容已保留。请重试。" }
            catch (e: CancellationException) { throw e }
            catch (failure: Exception) { error = failure.requestHint() }
            finally { if (job == coroutineContext[Job]) busy = false }
        }
    }
}
