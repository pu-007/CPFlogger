package com.cpflogger.app.ai

import android.graphics.ImageDecoder
import android.content.ContentValues
import android.provider.MediaStore
import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cpflogger.app.photoDraft
import com.cpflogger.app.ui.components.*
import java.io.File
import kotlinx.coroutines.*

private fun saveOriginal(context: Context,file: File) {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME,"CPF_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/CPF")
        put(MediaStore.Images.Media.IS_PENDING,1)
    }
    val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
    try {
        requireNotNull(resolver.openOutputStream(uri)).use { out -> file.inputStream().use { it.copyTo(out) } }
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING,0)
        check(resolver.update(uri,values,null,null) == 1)
    } catch (failure: Exception) { resolver.delete(uri,null,null); throw failure }
}

@Composable
fun MealCamera(session: AssistantSession, close: () -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val controller = remember { LifecycleCameraController(context).apply {
        setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
    } }
    var ready by remember { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }
    var unavailable by remember { mutableStateOf(false) }
    val prefs = remember { context.getSharedPreferences("camera",Context.MODE_PRIVATE) }
    var gallery by remember { mutableStateOf(prefs.getBoolean("gallery",false)) }
    var canFlip by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(emptyList<Float>()) }
    var selectedZoom by remember { mutableFloatStateOf(1f) }
    val scope = rememberCoroutineScope()
    fun lenses() {
        val state = controller.zoomState.value ?: return
        selectedZoom = 1f
        zoom = listOf(state.minZoomRatio,1f,2f,3f).distinct().filter { it in state.minZoomRatio..state.maxZoomRatio }
    }
    DisposableEffect(controller,lifecycle) {
        var disposed = false
        val init = controller.initializationFuture
        init.addListener({
            if (!disposed) runCatching {
                init.get()
                if (!controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) controller.cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
                controller.bindToLifecycle(lifecycle)
                canFlip = controller.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) && controller.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                lenses()
                ready = true
            }.onFailure { unavailable = true }
        },context.mainExecutor)
        onDispose { disposed = true; controller.unbind() }
    }
    fun capture() {
        val owner = session.chat
        val file = File(context.cacheDir,"camera/${java.util.UUID.randomUUID()}.jpg")
        file.parentFile?.mkdirs()
        taking = true
        session.error = ""
        fun failed() {
            taking = false
            file.delete()
            if (session.chat === owner) session.error = "拍摄失败，请重试或从相册选图"
        }
        runCatching {
            controller.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),context.mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        scope.launch {
                            try {
                                if (gallery) runCatching { withContext(Dispatchers.IO) { saveOriginal(context,file) } }.onFailure { session.error = "未能保存到相册，餐照仍可发送" }
                                if (session.chat === owner) session.addPhoto(ImageDecoder.createSource(file),file) else file.delete()
                            } finally { taking = false }
                        }
                    }
                    override fun onError(exception: ImageCaptureException) = failed()
                })
        }.onFailure { failed() }
    }
    Dialog(onDismissRequest = { if (!taking) close() },properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Box(Modifier.fillMaxWidth().weight(1f),contentAlignment = Alignment.Center) {
                if (unavailable) Text("相机不可用，请返回后从相册选图",color = Color.White)
                else AndroidView(factory = { PreviewView(it).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    this.controller = controller
                } },modifier = Modifier.fillMaxSize())
                Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color.Black.copy(alpha = .55f)).padding(horizontal = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                    Text("原图存相册",color = Color.White)
                    Switch(gallery,{ gallery = it; prefs.edit().putBoolean("gallery",it).apply() },enabled = !taking)
                    Spacer(Modifier.weight(1f))
                    if (canFlip) FilledTonalIconButton({
                        controller.cameraSelector = if (controller.cameraSelector == CameraSelector.DEFAULT_BACK_CAMERA) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                        lenses()
                    },enabled = !taking,modifier = Modifier.semantics { contentDescription = "切换前后镜头" }) { Glyph(MealGlyph.Switch) }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.4f))) {
                    Row(Modifier.align(Alignment.CenterHorizontally)) {
                        zoom.forEach { ratio -> TextButton({ controller.setZoomRatio(ratio); selectedZoom = ratio },enabled = !taking) {
                            Text("${ratio.toString().removeSuffix(".0")}×",color = if (ratio == selectedZoom) Color.Yellow else Color.White)
                        } }
                    }
                    Photos(session.photos) { session.photos -= it; context.photoDraft(it).delete() }
                    if (session.error.isNotEmpty()) Text(session.error,color = Color.White)
                    if (taking || session.loading > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Text("${session.photos.size} / $MAX_PHOTOS",Modifier.weight(1f),color = Color.White,style = MaterialTheme.typography.titleMedium)
                    Surface(onClick = ::capture,enabled = ready && !taking && session.canAddPhoto,
                        modifier = Modifier.size(68.dp).semantics { contentDescription = "快门" },shape = CircleShape,
                        color = if (session.canAddPhoto && !taking) Color.White else Color.Gray) {
                        Box(contentAlignment = Alignment.Center) { Glyph(MealGlyph.Camera,Color.Black) }
                    }
                    Box(Modifier.weight(1f),contentAlignment = Alignment.CenterEnd) {
                        FilledTonalButton(close,enabled = !taking,contentPadding = PaddingValues(horizontal = 14.dp)) {
                            Text(if (session.photos.isEmpty() && session.loading == 0) "返回" else "完成")
                        }
                    }
                }
            }
        }
    }
}
