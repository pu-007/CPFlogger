package com.cpflogger.app

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.ImageDecoder
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.saveable.rememberSaveable
import com.cpflogger.app.ai.*
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.net.URLDecoder
import java.time.LocalDate
import java.util.UUID

val destinations = linkedMapOf("camera" to "拍照记录", "record" to "文字记录", "chat" to "AI 助手",
    "weight" to "记录体重", "today" to "今日日记", "stats" to "统计分析", "paste" to "智能粘贴")
internal fun shortcutRoutes(ai: Boolean) = if (ai) listOf("camera", "record", "chat", "weight", "today", "stats")
    else listOf("paste", "record", "stats", "weight", "today")

internal fun inactiveShortcuts(ai: Boolean) = shortcutRoutes(!ai) - shortcutRoutes(ai).toSet()
internal fun shortcutOrderKey(ai: Boolean) = "order-$ai"

internal fun orderedRoutes(ai: Boolean, limit: Int, stored: String?): List<String> {
    val choices = shortcutRoutes(ai)
    return (stored?.split(',')?.filter { it in choices }?.distinct() ?: choices.take(if (ai) 4 else 3)).take(limit.coerceAtLeast(0))
}

private fun String?.mime() = this?.substringBefore(';')?.trim()?.lowercase().orEmpty()

private val textTypes = setOf("text/plain", "text/markdown", "text/x-markdown", "application/markdown", "text/*")

internal fun allowedShare(type: String?, readGrant: Boolean, scheme: String?, authority: String?): Boolean {
    val mime = type.mime()
    return readGrant && scheme == "content" && !authority.isNullOrBlank() &&
        (mime in textTypes || mime.startsWith("image/") && mime.substringAfter('/').isNotBlank())
}

internal fun sharedImage(type: String?, readGrant: Boolean, scheme: String?, authority: String?,
                         canRead: () -> Boolean, resolveType: () -> String?): Boolean {
    require(allowedShare(type, readGrant, scheme, authority) && canRead())
    val mime = (resolveType() ?: type).mime()
    require(allowedShare(mime, readGrant, scheme, authority) && !mime.endsWith("/*"))
    val image = mime.startsWith("image/")
    require(image == type.mime().startsWith("image/"))
    return image
}

internal fun <T> shareItems(items: List<T>) = items.asSequence().distinct().take(MAX_PHOTOS).toList()

internal fun Context.shortcutOrder(ai: Boolean, limit: Int): List<String> {
    val stored = getSharedPreferences("desktop", Context.MODE_PRIVATE).getString(shortcutOrderKey(ai), null)
    return orderedRoutes(ai,limit,stored)
}

internal fun Context.saveShortcutOrder(ai: Boolean, order: List<String>): Boolean {
    val manager = getSystemService(ShortcutManager::class.java)
    require(order.size <= manager.maxShortcutCountPerActivity && order.distinct() == order && order.all { it in shortcutRoutes(ai) })
    if (!runCatching { manager.setDynamicShortcuts(order.mapIndexed { rank, route -> shortcut(route, rank) }) }.getOrDefault(false)) return false
    getSharedPreferences("desktop", Context.MODE_PRIVATE).edit().putString(shortcutOrderKey(ai), order.joinToString(",")).apply()
    return true
}

private fun Context.shortcut(route: String, rank: Int = 0): ShortcutInfo {
    val label = destinations.getValue(route)
    val intent = Intent(this,MainActivity::class.java)
    if (route == "weight") intent.action = "com.cpflogger.app.RECORD_WEIGHT"
    else intent.setAction(Intent.ACTION_VIEW).setData(Uri.parse("cpf://$route"))
    val icon = when(route) {
        "camera" -> android.R.drawable.ic_menu_camera
        "record" -> android.R.drawable.ic_menu_edit
        "chat" -> android.R.drawable.ic_dialog_email
        "paste" -> android.R.drawable.ic_menu_save
        "stats" -> android.R.drawable.ic_menu_agenda
        "weight" -> android.R.drawable.ic_menu_compass
        else -> R.mipmap.cpf_launcher_bitmap
    }
    return ShortcutInfo.Builder(this,route).setShortLabel(label).setRank(rank).setIcon(Icon.createWithResource(this,icon))
        .setIntent(intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)).build()
}
fun Context.syncShortcuts(ai: Boolean) {
    val manager = getSystemService(ShortcutManager::class.java)
    val routes = shortcutOrder(ai, manager.maxShortcutCountPerActivity)
    runCatching {
        val retired = manager.pinnedShortcuts.filter { it.isEnabled && (it.id == "library" || runCatching { UUID.fromString(it.id) }.isSuccess) }
        if (retired.isNotEmpty()) manager.disableShortcuts(retired.map { it.id },"请从日记底栏打开饮食库")
    }
    runCatching { manager.enableShortcuts(shortcutRoutes(ai)) }
    runCatching {
        if (manager.dynamicShortcuts.sortedBy { it.rank }.map { it.id } != routes) {
            manager.dynamicShortcuts = routes.mapIndexed { rank, route -> shortcut(route, rank) }
        }
    }
    runCatching { manager.disableShortcuts(inactiveShortcuts(ai),"请先切换记餐模式") }
}
fun Context.pin(route: String) {
    val manager = getSystemService(ShortcutManager::class.java)
    val requested = runCatching { manager.isRequestPinShortcutSupported && manager.requestPinShortcut(shortcut(route),null) }.getOrDefault(false)
    if (!requested) Toast.makeText(this,"当前桌面不支持固定图标，可长按应用图标试试",Toast.LENGTH_LONG).show()
}

fun Context.attachment(id: UUID) = File(filesDir,"attachments/$id.jpg")
fun Context.photoDraft(id: UUID) = File(cacheDir,"meal-drafts/$id.jpg")
internal fun cleanCameraOutputs(cache: File, pending: String?, now: Long = System.currentTimeMillis()) {
    File(cache, "system-camera").listFiles().orEmpty().filter {
        it.isFile && it.name.matches(Regex("[0-9a-f-]{36}\\.jpg")) && it.name != "$pending.jpg" &&
            it.lastModified() < now - 24 * 60 * 60 * 1000L
    }.forEach { it.delete() }
}
fun Context.compressedPhoto(source: ImageDecoder.Source): UUID {
    val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val max = maxOf(info.size.width,info.size.height)
        if (max > 1440) decoder.setTargetSize((info.size.width*1440L/max).toInt().coerceAtLeast(1),(info.size.height*1440L/max).toInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val id = UUID.randomUUID()
    val file = photoDraft(id)
    file.parentFile?.mkdirs()
    val temp = File(file.path+".tmp")
    try {
        FileOutputStream(temp).use { out -> check(bitmap.compress(Bitmap.CompressFormat.JPEG,82,out)); out.fd.sync() }
        check(temp.renameTo(file))
    } finally { bitmap.recycle(); temp.delete() }
    return id
}

@Composable
fun rememberCapture(session: AssistantSession): () -> Unit {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("camera", Context.MODE_PRIVATE) }
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingOwner by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionOwner by rememberSaveable { mutableStateOf<String?>(null) }
    var permissionSystem by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val pending = pendingId
        withContext(Dispatchers.IO) { cleanCameraOutputs(context.cacheDir, pending) }
    }
    val capture = rememberLauncherForActivityResult(TakePicture()) { success ->
        val id = pendingId
        val owner = pendingOwner
        pendingId = null; pendingOwner = null
        if (id != null) {
            val file = File(context.cacheDir, "system-camera/$id.jpg")
            if (success && file.length() > 0 && session.options.enabled && owner == session.photoOwner) {
                session.addPhoto(ImageDecoder.createSource(file), file, saveOriginal = prefs.getBoolean("gallery", true))
            } else file.delete()
        }
    }
    fun nativeCapture() {
        if (!session.options.enabled || !session.canAddPhoto || pendingId != null) return
        val id = UUID.randomUUID().toString()
        val file = File(context.cacheDir, "system-camera/$id.jpg")
        file.parentFile?.mkdirs()
        pendingId = id; pendingOwner = session.photoOwner
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.camera", file)
        runCatching { capture.launch(uri) }.onFailure {
            pendingId = null; pendingOwner = null; file.delete()
            prefs.edit().putBoolean("system", false).apply()
            session.error = "系统相机未能打开，可用连拍或相册"
        }
    }
    fun launchCamera() { session.error = ""; opened = session.photoOwner }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        val owner = permissionOwner
        permissionOwner = null
        if (owner == session.photoOwner && session.options.enabled) {
            if (granted && session.canAddPhoto) {
                if (permissionSystem) nativeCapture() else launchCamera()
            } else if (!granted) session.error = "未授权拍照，可在系统设置中授权，或从相册选图。"
        }
    }
    fun openCamera(system: Boolean) {
        if (!session.options.enabled || !session.canAddPhoto) return
        prefs.edit().putBoolean("system", system).apply()
        if (context.checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            permissionOwner = session.photoOwner
            permissionSystem = system
            permission.launch(android.Manifest.permission.CAMERA)
        } else if (system) nativeCapture() else launchCamera()
    }
    if (opened == session.photoOwner && session.options.enabled) {
        MealCamera(session, systemCamera = { opened = null; openCamera(true) }) { opened = null }
    }
    return { openCamera(prefs.getBoolean("system", false)) }
}

internal sealed interface EntryTarget {
    data class Day(val date: LocalDate?) : EntryTarget
    data class Record(val text: String, val date: LocalDate? = null) : EntryTarget
    data class Chat(val prompt: String, val days: Int?) : EntryTarget
    data class Library(val id: UUID?) : EntryTarget
    data object Camera : EntryTarget
    data object Stats : EntryTarget
    data object Settings : EntryTarget
}

private const val RECORD_LIMIT = 16000
private const val CHAT_LIMIT = 8000

internal fun sharedDraft(type: String?, text: String, hasAttachments: Boolean): EntryTarget {
    if (hasAttachments) return EntryTarget.Chat(text.take(CHAT_LIMIT), null)
    require(type.mime() in textTypes && text.isNotBlank())
    return EntryTarget.Record(text.take(RECORD_LIMIT))
}

internal fun parseEntry(link: String): EntryTarget {
    val uri = URI(link)
    require(uri.scheme == "cpf" && uri.host != null && uri.rawAuthority == uri.host && uri.rawFragment == null)
    val path = uri.rawPath.orEmpty()
    require(path.isEmpty() || uri.host in setOf("day", "library") && path.startsWith('/') && path.length > 1)
    val allowed = when (uri.host) {
        "record" -> setOf("text", "date")
        "chat" -> setOf("prompt", "range")
        else -> emptySet()
    }
    val parameters = mutableMapOf<String, String>()
    uri.rawQuery?.split('&')?.forEach { pair ->
        val key = pair.substringBefore('=')
        require(key in allowed && key !in parameters)
        parameters[key] = URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8")
    }
    fun date(value: String) = LocalDate.parse(value).also { require(it.year in 1..9999) }
    return when (uri.host) {
        "today" -> EntryTarget.Day(null)
        "day" -> EntryTarget.Day(date(path.removePrefix("/")))
        "record" -> EntryTarget.Record(parameters["text"].orEmpty().take(RECORD_LIMIT), parameters["date"]?.let(::date))
        "paste" -> EntryTarget.Record("")
        "camera" -> EntryTarget.Camera
        "library" -> EntryTarget.Library(path.takeIf { it.isNotEmpty() }?.removePrefix("/")?.let { value ->
            UUID.fromString(value).also { require(it.toString().equals(value, ignoreCase = true)) }
        })
        "chat" -> {
            val count = parameters["range"]?.removeSuffix("d")?.toInt()?.also { require(it in 1..90) }
            EntryTarget.Chat(parameters["prompt"].orEmpty().take(CHAT_LIMIT), count)
        }
        "stats" -> EntryTarget.Stats
        "settings" -> EntryTarget.Settings
        else -> error("无法识别这个入口")
    }
}

@Suppress("DEPRECATION")
fun handleEntry(intent: Intent, model: DayModel,state: AppUiState, text: (String) -> Unit, camera: () -> Unit,
                library: (UUID?) -> Unit, setup: () -> Unit,
                feedback: (String) -> Unit) {
    val ai = model.assistant
    fun record(seed: String) {
        model.navigate(MainRoute.DAY)
        text(com.cpflogger.app.domain.mealInputText(seed,state.aiPrompt))
    }
    fun open(target: EntryTarget) {
        when (target) {
            is EntryTarget.Day -> model.openDate(target.date ?: state.today)
            is EntryTarget.Record -> {
                if (target.date == null) record(target.text) else model.openDate(target.date) { record(target.text) }
            }
            EntryTarget.Camera -> if (ai.options.enabled) camera() else setup()
            is EntryTarget.Library -> library(target.id)
            is EntryTarget.Chat -> {
                if (!ai.options.enabled) { setup(); return }
                ai.start(); ai.draft = target.prompt; model.navigate(MainRoute.CHAT)
                if (target.days != null) ai.referenceDays(state.selectedDate, target.days)
            }
            EntryTarget.Stats -> model.navigate(MainRoute.STATS)
            EntryTarget.Settings -> model.navigate(MainRoute.SETTINGS)
        }
    }
    runCatching {
        when (intent.action) {
            Intent.ACTION_VIEW -> open(parseEntry(requireNotNull(intent.dataString)))
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                val content = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
                val uris = if (intent.action == Intent.ACTION_SEND_MULTIPLE) intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                    else listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                val granted = intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0
                val context = model.getApplication<android.app.Application>()
                val attachments = shareItems(uris).map { uri ->
                    uri to sharedImage(intent.type, granted, uri.scheme, uri.authority, canRead = {
                        context.checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    }, resolveType = { context.contentResolver.getType(uri) })
                }
                open(sharedDraft(intent.type, content, attachments.isNotEmpty()))
                if (ai.options.enabled) attachments.forEach { (uri, image) ->
                    if (image) ai.addPhoto(uri) else ai.file(uri)
                }
            }
            else -> Unit
        }
    }.onFailure { feedback("无法打开，请检查日期或分享内容") }
}
