package com.cpflogger.app.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.cpflogger.app.DayModel
import com.cpflogger.app.ui.components.Glyph
import com.cpflogger.app.ui.components.MealGlyph
import com.cpflogger.app.ui.theme.LocalCpfColors

@Composable
fun ModeChoice(model: DayModel) {
    var configuring by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val palette = LocalCpfColors.current
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding(),contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 500.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("碳蛋脂  ·  CPF",style = MaterialTheme.typography.titleMedium,color = colors.primary)
                Text("想怎么记录每一餐？",style = MaterialTheme.typography.headlineMedium)
                @Composable fun Option(ai: Boolean, title: String, detail: String, select: () -> Unit) {
                    val shades = if (ai) listOf(palette.assistantStart,palette.assistantEnd) else listOf(palette.carbsLight,colors.primaryContainer)
                    Surface(onClick = select,shape = RoundedCornerShape(24.dp),contentColor = colors.onSurface) {
                        Row(Modifier.fillMaxWidth().background(Brush.linearGradient(shades)).padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Glyph(if (ai) MealGlyph.Magic else MealGlyph.Leaf,if (ai) colors.secondary else colors.primary)
                            Column(Modifier.weight(1f),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(title,style = MaterialTheme.typography.titleLarge)
                                Text(detail,style = MaterialTheme.typography.bodyMedium)
                            }
                            Text("›",style = MaterialTheme.typography.headlineSmall)
                        }
                    }
                }
                Option(false,"离线日记","手动记录、智能粘贴，数据留在本机。",model.assistant::chooseOffline)
                Option(true,"开启 AI 助手","拍照估餐、文字记录和问答。需连接自己的 AI 服务。") { configuring = true }
                Text("随时可在设置中切换，已有记录会保留。",style = MaterialTheme.typography.bodySmall,color = colors.onSurfaceVariant)
            }
        }
    }
    if (configuring) AiSettings(model,firstRun = true) { configuring = false }
}
