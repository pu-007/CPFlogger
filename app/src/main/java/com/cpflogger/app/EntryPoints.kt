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
import java.util.UUID

val destinations = linkedMapOf("camera" to "拍照记录", "record" to "文字记录", "chat" to "AI 助手",
    "today" to "今日日记", "stats" to "统计分析", "paste" to "智能粘贴")
private fun Context.shortcut(route: String): ShortcutInfo {
    val label = destinations.getValue(route)
    val intent = Intent(this,MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("cpf://$route"))
    val icon = when(route) {
        "camera" -> android.R.drawable.ic_menu_camera
        "record" -> android.R.drawable.ic_menu_edit
        "chat" -> android.R.drawable.ic_dialog_email
        "paste" -> android.R.drawable.ic_menu_save
        "stats" -> android.R.drawable.ic_menu_agenda
        else -> R.mipmap.cpf_launcher_bitmap
    }
    return ShortcutInfo.Builder(this,route).setShortLabel(label).setIcon(Icon.createWithResource(this,icon))
        .setIntent(intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)).build()
}
fun Context.syncShortcuts(ai: Boolean) {
    val manager = getSystemService(ShortcutManager::class.java)
    val routes = if (ai) listOf("camera","record","chat","stats") else listOf("paste","record","stats")
    runCatching {
        val retired = manager.pinnedShortcuts.filter { it.isEnabled && (it.id == "library" || runCatching { UUID.fromString(it.id) }.isSuccess) }
        if (retired.isNotEmpty()) manager.disableShortcuts(retired.map { it.id },"请从日记底栏打开饮食库")
    }
    runCatching { manager.enableShortcuts(routes) }
    runCatching { manager.dynamicShortcuts = routes.take(manager.maxShortcutCountPerActivity).map { shortcut(it) } }
    runCatching { manager.disableShortcuts(if (ai) listOf("paste") else listOf("chat","camera"),"请先切换记餐模式") }
}
fun Context.pin(route: String) {
    val manager = getSystemService(ShortcutManager::class.java)
    val requested = runCatching { manager.isRequestPinShortcutSupported && manager.requestPinShortcut(shortcut(route),null) }.getOrDefault(false)
    if (!requested) Toast.makeText(this,"当前桌面不支持固定图标，可长按应用图标试试",Toast.LENGTH_LONG).show()
}

fun Context.attachment(id: UUID) = File(filesDir,"attachments/$id.jpg")
fun Context.photoDraft(id: UUID) = File(cacheDir,"meal-drafts/$id.jpg")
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
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    if (opened == session.chat.id.toString() && session.options.enabled) MealCamera(session) { opened = null }
    fun launchCamera() {
        session.error = ""
        opened = session.chat.id.toString()
    }
    val permission = rememberLauncherForActivityResult(RequestPermission()) { granted ->
        if (granted) launchCamera() else session.error = "未授权拍照。可重试、在系统设置中授权，或从相册选图。"
    }
    return {
        val camera = android.Manifest.permission.CAMERA
        if (context.checkSelfPermission(camera) == android.content.pm.PackageManager.PERMISSION_GRANTED) launchCamera()
        else permission.launch(camera)
    }
}

@Suppress("DEPRECATION")
fun handleEntry(intent: Intent, model: DayModel,state: AppUiState, text: (String) -> Unit, camera: () -> Unit,
                library: (UUID?) -> Unit, setup: () -> Unit,
                feedback: (String) -> Unit) {
    val ai = model.assistant
    fun chat(prompt: String) {
        if (!ai.options.enabled) { setup(); return }
        ai.start(); ai.draft = prompt; model.navigate(MainRoute.CHAT)
    }
    fun record(seed: String) {
        model.navigate(MainRoute.DAY)
        text(com.cpflogger.app.domain.mealInputText(seed.take(16000),state.aiPrompt))
    }
    runCatching {
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val uri = requireNotNull(intent.data)
                require(uri.scheme == "cpf" && uri.isHierarchical && uri.userInfo == null && uri.port == -1)
                val segment = uri.pathSegments.singleOrNull()
                require(uri.pathSegments.size <= 1 && (segment == null || uri.host in setOf("day","library")))
                fun date(value: String) = java.time.LocalDate.parse(value).also { require(it.year in 1..9999) }
                when (uri.host) {
                    "today" -> model.openDate(java.time.LocalDate.now())
                    "day" -> model.openDate(date(requireNotNull(segment)))
                    "record" -> {
                        val seed = uri.getQueryParameter("text").orEmpty()
                        val target = uri.getQueryParameter("date")?.let(::date)
                        if (target == null) record(seed) else model.openDate(target) { record(seed) }
                    }
                    "paste" -> record("") // Never read the clipboard solely on the strength of a URI.
                    "camera" -> if (ai.options.enabled) camera() else setup()
                    "library" -> library(segment?.let(UUID::fromString))
                    "chat" -> {
                        val count = uri.getQueryParameter("range")?.removeSuffix("d")?.toInt()?.also { require(it in 1..90) }
                        chat(uri.getQueryParameter("prompt").orEmpty().take(8000))
                        if (ai.options.enabled && count != null) ai.referenceDays(state.selectedDate,count)
                    }
                    "stats" -> model.navigate(MainRoute.STATS)
                    "settings" -> model.navigate(MainRoute.SETTINGS)
                    else -> feedback("无法识别这个入口")
                }
            }
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                val content = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty().take(16000)
                val uris = if (intent.action == Intent.ACTION_SEND_MULTIPLE) intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                    else listOfNotNull(intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
                if (uris.isEmpty()) record(content) else {
                    chat(content)
                    if (ai.options.enabled) uris.take(MAX_PHOTOS).filter { it.scheme == "content" }.forEach { uri ->
                        if (intent.type?.startsWith("image/") == true) ai.addPhoto(uri) else ai.file(uri)
                    }
                }
            }
            else -> Unit
        }
    }.onFailure { feedback("无法打开，请检查日期或分享内容") }
}
