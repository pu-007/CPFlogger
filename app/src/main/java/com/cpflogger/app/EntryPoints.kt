package com.cpflogger.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.ImageDecoder
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.cpflogger.app.ai.*
import com.cpflogger.app.domain.LibraryItem
import kotlinx.coroutines.*
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

val destinations = linkedMapOf("camera" to "拍照记录", "record" to "文字记录", "chat" to "AI 助手", "library" to "饮食库",
    "today" to "今日日记", "stats" to "统计分析", "paste" to "智能粘贴")
private fun Context.shortcut(route: String, item: LibraryItem? = null): ShortcutInfo {
    val label = item?.food?.note?.ifBlank { "常吃餐" } ?: destinations.getValue(route)
    val intent = if (item == null) Intent(this,MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("cpf://$route"))
        else Intent(this,PinnedMealActivity::class.java).setAction(Intent.ACTION_VIEW).putExtra("item",item.id.toString())
    val icon = when(route) {
        "camera" -> android.R.drawable.ic_menu_camera
        "record" -> android.R.drawable.ic_menu_edit
        "chat" -> android.R.drawable.ic_dialog_email
        "paste" -> android.R.drawable.ic_menu_save
        "stats" -> android.R.drawable.ic_menu_agenda
        else -> R.mipmap.cpf_launcher_bitmap
    }
    return ShortcutInfo.Builder(this,item?.id?.toString() ?: route).setShortLabel(label.take(18)).setIcon(Icon.createWithResource(this,icon))
        .setIntent(intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)).build()
}
fun Context.syncShortcuts(ai: Boolean) {
    val manager = getSystemService(ShortcutManager::class.java)
    val routes = if (ai) listOf("camera","record","chat","library") else listOf("paste","record","library","stats")
    runCatching { manager.enableShortcuts(routes) }
    runCatching { manager.dynamicShortcuts = routes.take(manager.maxShortcutCountPerActivity).map { shortcut(it) } }
    runCatching { manager.disableShortcuts(if (ai) listOf("paste") else listOf("chat","camera"),"请先切换记餐模式") }
}
fun Context.pin(route: String, item: LibraryItem? = null) {
    val manager = getSystemService(ShortcutManager::class.java)
    val requested = runCatching { manager.isRequestPinShortcutSupported && manager.requestPinShortcut(shortcut(route,item),null) }.getOrDefault(false)
    if (!requested) Toast.makeText(this,"当前桌面不支持固定图标，可长按应用图标试试",Toast.LENGTH_LONG).show()
}

// Only launcher shortcuts created by this package can reach the private activity.
class PinnedMealActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = runCatching { UUID.fromString(intent.getStringExtra("item")) }.getOrNull()
        if (id != null) startActivity(Intent(this,MainActivity::class.java).setAction("cpf.PIN").putExtra("item",id.toString())
            .putExtra("nonce", internalPin).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}
internal val internalPin = UUID.randomUUID().toString()

fun Context.attachment(id: UUID) = File(filesDir,"attachments/$id.jpg")
fun Context.photoDraft(id: UUID) = File(cacheDir,"meal-drafts/$id.jpg")
fun Context.cameraFile() = File(cacheDir,"camera/capture.jpg").also { it.parentFile?.mkdirs() }
fun Context.compressedPhoto(uri: Uri): UUID {
    require(uri.scheme == "content")
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver,uri)) { decoder, info, _ ->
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
    val uri = remember { FileProvider.getUriForFile(context,"${context.packageName}.camera",context.cameraFile()) }
    val launcher = rememberLauncherForActivityResult(TakePicture()) { ok ->
        if (ok) session.addPhoto(uri,true) else context.cameraFile().delete()
    }
    fun launchCamera() {
        session.error = ""
        runCatching { launcher.launch(uri) }.onFailure { session.error = "相机不可用，请从相册选图" }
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
                library: (UUID?) -> Unit, setup: () -> Unit, insert: (com.cpflogger.app.domain.Day,com.cpflogger.app.domain.Meal) -> Unit,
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
            "cpf.PIN" -> if (intent.getStringExtra("nonce") == internalPin) {
                val item = state.library.find { it.id.toString() == intent.getStringExtra("item") }
                if (item == null) feedback("这份餐已从饮食库移除") else {
                    val today = model.journal.load(java.time.LocalDate.now())
                    model.navigate(MainRoute.DAY); insert(today,item.serve(nowTime(),today.factor))
                }
            }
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
                    if (ai.options.enabled) uris.take(5).filter { it.scheme == "content" && it.authority != "com.cpflogger.app.camera" }.forEach { uri ->
                        if (intent.type?.startsWith("image/") == true) ai.addPhoto(uri) else ai.file(uri)
                    }
                }
            }
            else -> Unit
        }
    }.onFailure { feedback("无法打开，请检查日期或分享内容") }
}
