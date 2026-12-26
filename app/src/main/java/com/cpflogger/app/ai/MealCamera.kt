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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cpflogger.app.ui.components.*
import java.io.File
import kotlinx.coroutines.delay

internal fun saveCameraOriginal(context: Context,file: File) {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME,"CPF_${System.currentTimeMillis()}.jpg")
        put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
        put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/CPF")
        put(MediaStore.Images.Media.IS_PENDING,1)
    }
    val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
    try {
        val descriptor = requireNotNull(resolver.openFileDescriptor(uri, "w"))
        android.os.ParcelFileDescriptor.AutoCloseOutputStream(descriptor).use { out ->
            file.inputStream().use { it.copyTo(out) }
            out.fd.sync()
        }
        values.clear(); values.put(MediaStore.Images.Media.IS_PENDING,0)
        check(resolver.update(uri,values,null,null) == 1)
    } catch (failure: Exception) { resolver.delete(uri,null,null); throw failure }
}

@androidx.annotation.OptIn(androidx.camera.camera2.interop.ExperimentalCamera2Interop::class)
@Composable
fun MealCamera(session: AssistantSession, systemCamera: () -> Unit, close: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current
    val controller = remember { LifecycleCameraController(context).apply {
        setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        imageCaptureMode = ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
    } }
    var ready by remember { mutableStateOf(false) }
    var taking by remember { mutableStateOf(false) }
    var queued by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(true) }
    var shutterPulse by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf(false) }
    val flashAlpha by animateFloatAsState(if (flash) .16f else 0f, tween(100), label = "shutter")
    LaunchedEffect(shutterPulse) {
        if (shutterPulse > 0) { flash = true; delay(120); flash = false }
    }
    val cameraOwner = remember { session.photoOwner }
    val captureCount = session.photoCount + queued + if (taking) 1 else 0
    var unavailable by remember { mutableStateOf(false) }
    val prefs = remember { context.getSharedPreferences("camera",Context.MODE_PRIVATE) }
    var gallery by remember { mutableStateOf(prefs.getBoolean("gallery",true)) }
    var canFlip by remember { mutableStateOf(false) }
    var zoom by remember { mutableStateOf(emptyList<Float>()) }
    var selectedZoom by remember { mutableFloatStateOf(1f) }
    var physical by remember { mutableStateOf(emptyList<Pair<String, CameraSelector>>()) }
    var selectedLens by remember { mutableStateOf("自动") }
    fun physicalLenses() {
        val info = controller.cameraInfo ?: return
        val logical = Camera2CameraInfo.from(info).cameraId
        physical = runCatching {
            info.physicalCameraInfos.sortedBy { Camera2CameraInfo.from(it).getCameraCharacteristic(android.hardware.camera2.CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.minOrNull() }
                .mapIndexed { index, lens ->
                    val id = Camera2CameraInfo.from(lens).cameraId
                    "镜头 ${index + 1}" to CameraSelector.Builder()
                        .requireLensFacing(info.lensFacing)
                        .addCameraFilter { cameras -> cameras.filter { Camera2CameraInfo.from(it).cameraId == logical } }
                        .setPhysicalCameraId(id).build()
                }
        }.getOrDefault(emptyList())
    }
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
                physicalLenses()
                ready = true
            }.onFailure { unavailable = true }
        },context.mainExecutor)
        onDispose { disposed = true; active = false; queued = 0; controller.unbind() }
    }
    fun takeNext() {
        if (!active || taking || queued == 0 || cameraOwner != session.photoOwner || !session.options.enabled) return
        queued--
        val owner = session.photoOwner
        val file = File(context.cacheDir,"camera/${java.util.UUID.randomUUID()}.jpg")
        file.parentFile?.mkdirs()
        taking = true
        session.error = ""
        fun failed() {
            taking = false
            file.delete()
            if (session.photoOwner == owner) session.error = "拍摄失败，请重试或从相册选图"
            takeNext()
        }
        runCatching {
            controller.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(),context.mainExecutor,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                        if (session.photoOwner == owner && session.options.enabled) {
                            session.addPhoto(ImageDecoder.createSource(file), file, saveOriginal = gallery)
                        } else file.delete()
                        taking = false
                        takeNext()
                    }
                    override fun onError(exception: ImageCaptureException) = failed()
                })
        }.onFailure { failed() }
    }
    fun capture() {
        if (!active || !ready || cameraOwner != session.photoOwner || !session.options.enabled || session.photoCount + queued + (if (taking) 1 else 0) >= MAX_PHOTOS) return
        queued++
        shutterPulse++
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        takeNext()
    }
    Dialog(onDismissRequest = { if (!taking) close() },properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Box(Modifier.fillMaxWidth().weight(1f),contentAlignment = Alignment.Center) {
                if (unavailable) Text("相机不可用，请返回后从相册选图",color = Color.White)
                else AndroidView(factory = { PreviewView(it).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    this.controller = controller
                } },modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flashAlpha)))
                if (!ready && !unavailable) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Text("正在打开相机", color = Color.White)
                }
                Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(Color.Black.copy(alpha = .55f)).padding(horizontal = 12.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    TextButton(systemCamera, enabled = !taking) { Text("系统相机", color = Color.White) }
                    Spacer(Modifier.weight(1f))
                    if (canFlip) FilledTonalIconButton({
                        val old = controller.cameraSelector
                        runCatching {
                            controller.cameraSelector = if (controller.cameraInfo?.lensFacing == CameraSelector.LENS_FACING_BACK) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                            selectedLens = "自动"
                            lenses()
                            physicalLenses()
                        }.onFailure {
                            runCatching { controller.cameraSelector = old }
                            session.error = "镜头切换失败，请重试"
                        }
                    },enabled = !taking,modifier = Modifier.semantics { contentDescription = "切换前后镜头" }) { Glyph(MealGlyph.Switch) }
                }
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Text("原图存相册",Modifier.weight(1f),color = Color.White,style = MaterialTheme.typography.bodyMedium)
                    Switch(gallery,{ gallery = it; prefs.edit().putBoolean("gallery",it).apply() },enabled = !taking,
                        modifier = Modifier.semantics { contentDescription = "原图存相册" })
                }
                }
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.4f))) {
                    if (physical.isNotEmpty()) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.Center) {
                        (listOf("自动" to (if (controller.cameraInfo?.lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA)) + physical).forEach { (label, selector) ->
                            TextButton({
                                val old = controller.cameraSelector
                                runCatching { controller.cameraSelector = selector; selectedLens = label; lenses() }.onFailure {
                                    runCatching { controller.cameraSelector = old }
                                    session.error = "这个镜头暂不可用，已保留原镜头"
                                }
                            }, enabled = !taking) { Text(label, color = if (selectedLens == label) Color(0xFFB0E9CE) else Color.White) }
                        }
                    }
                    if (zoom.isNotEmpty()) Row(Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        Text("变焦", color = Color.White, style = MaterialTheme.typography.labelSmall)
                        zoom.forEach { ratio -> TextButton({ controller.setZoomRatio(ratio); selectedZoom = ratio },enabled = !taking) {
                            Text("${ratio.toString().removeSuffix(".0")}×",color = if (ratio == selectedZoom) Color(0xFFB0E9CE) else Color.White)
                        } }
                    }
                    Photos(session.photos, session::removePhoto)
                    if (session.processingPhotos > 0 || queued > 0) Text("待拍 $queued 张 · 处理中 ${session.processingPhotos} 张",
                        Modifier.padding(8.dp).semantics { liveRegion = LiveRegionMode.Polite },color = Color.White,style = MaterialTheme.typography.labelMedium)
                    if (session.photos.isNotEmpty()) Text("移除只影响本次发送，相册原图保留",Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        color = Color.White,style = MaterialTheme.typography.labelSmall)
                    if (session.error.isNotEmpty()) Text(session.error,color = Color.White)
                    if (taking || session.loading > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("$captureCount / $MAX_PHOTOS",color = Color.White,style = MaterialTheme.typography.titleMedium)
                        Text(if (captureCount >= MAX_PHOTOS) "已选满" else "可连续拍",color = Color.White,style = MaterialTheme.typography.labelSmall)
                    }
                    Surface(onClick = ::capture,enabled = ready && captureCount < MAX_PHOTOS,
                        modifier = Modifier.size(76.dp).semantics { contentDescription = "快门" },shape = CircleShape,
                        color = if (ready && captureCount < MAX_PHOTOS) Color.White else Color.Gray) {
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
