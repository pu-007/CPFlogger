@file:OptIn(ExperimentalMaterial3Api::class)
package com.cpflogger.app.ui.screens

import android.content.pm.ShortcutManager
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cpflogger.app.*
import com.cpflogger.app.ui.components.*

private val shortcutInfo = mapOf(
    "record" to (MealGlyph.Edit to "手填一餐或描述食物"),
    "camera" to (MealGlyph.Camera to "直接拍摄餐食"),
    "paste" to (MealGlyph.Paste to "打开输入框，点按后粘贴"),
    "chat" to (MealGlyph.Magic to "向助手提问"),
    "today" to (MealGlyph.Bowl to "查看今天的记录"),
    "stats" to (MealGlyph.Chart to "查看趋势与周报"),
    "weight" to (MealGlyph.Scale to "直接打开测量表单"),
)

@Composable
internal fun ShortcutSettings(ai: Boolean) {
    var opened by remember { mutableStateOf(false) }
    OutlinedButton({ opened = true }, Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        ActionLabel(MealGlyph.Switch, "桌面快捷方式")
    }
    if (!opened) return
    val context = LocalContext.current
    val manager = remember { context.getSystemService(ShortcutManager::class.java) }
    val choices = shortcutRoutes(ai)
    val limit = minOf(manager.maxShortcutCountPerActivity, choices.size)
    var order by remember(ai) { mutableStateOf(context.shortcutOrder(ai, limit)) }
    var fixed by remember { mutableStateOf(false) }
    val canPin = fixed && runCatching { manager.isRequestPinShortcutSupported }.getOrDefault(false)
    var error by remember { mutableStateOf("") }
    fun move(route: String, direction: Int) {
        val from = order.indexOf(route)
        val to = from + direction
        if (from in order.indices && to in order.indices) order = order.toMutableList().apply { add(to, removeAt(from)) }
    }
    ModalBottomSheet(onDismissRequest = { opened = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("桌面快捷方式", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(!fixed, { fixed = false }, { Text("长按菜单") })
                FilterChip(fixed, { fixed = true }, { Text("固定到桌面") })
            }
            Text(if (!fixed) "已选 ${order.size}/$limit · 长按拖动排序，或点 ↑ 上移" else if (canPin) "选择入口后，在系统弹窗中确认添加" else "当前桌面不支持固定。保存长按菜单后，长按应用图标即可使用。", style = MaterialTheme.typography.bodyMedium)
            Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val rows = if (fixed) choices else order + (choices - order.toSet())
                rows.forEach { route -> key(route) {
                    val (icon, hint) = shortcutInfo.getValue(route)
                    val label = destinations.getValue(route)
                    val enabled = route in order
                    val drag = if (enabled && !fixed) Modifier.pointerInput(route) {
                        var distance = 0f
                        detectDragGesturesAfterLongPress(onDragStart = { distance = 0f }) { change, delta ->
                            change.consume()
                            distance += delta.y
                            val step = size.height + 6.dp.toPx()
                            if (kotlin.math.abs(distance) >= step * 0.65f) {
                                val direction = if (distance > 0) 1 else -1
                                move(route, direction)
                                distance -= direction * step
                            }
                        }
                    } else Modifier
                    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
                        Row(Modifier.fillMaxWidth().then(drag).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Glyph(icon, MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(label, style = MaterialTheme.typography.titleSmall)
                                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (fixed) FilledTonalIconButton({ context.pin(route) }, Modifier.semantics { contentDescription = "固定$label" }, enabled = canPin) { Glyph(MealGlyph.Add) }
                            else {
                                if (order.indexOf(route) > 0) IconButton({ move(route, -1) }, Modifier.semantics { contentDescription = "上移$label" }) { Text("↑", style = MaterialTheme.typography.titleLarge) }
                                Checkbox(enabled, { checked -> order = if (checked) order + route else order - route },
                                    enabled = enabled || order.size < limit, modifier = Modifier.semantics { contentDescription = label })
                            }
                        }
                    }
                } }
            }
            if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
            if (fixed && !canPin) Button({ fixed = false }, Modifier.fillMaxWidth()) { Text("改用长按菜单") }
            else if (fixed) TextButton({ opened = false }, Modifier.fillMaxWidth()) { Text("完成") }
            else Button({ if (context.saveShortcutOrder(ai, order)) opened = false else error = "桌面暂时没有更新，请稍后重试" }, Modifier.fillMaxWidth()) { Text("保存长按菜单") }
        }
    }
}
