package com.cpflogger.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import java.math.BigDecimal
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BeginnerOnboardingCard(
    onCopyPrompt: () -> Unit,
    onQuickSetup: (() -> Unit)?,
    onOpenGuide: () -> Unit,
    onDismiss: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "第一次记餐？",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Row {
                    TextButton(
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text(if (expanded) "收起" else "展开") }
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text("不再提示") }
                }
            }

            if (expanded) {
                Text("俯拍整餐，再从侧面拍一张。把照片和提示词发给 AI，告诉它你吃了多少。复制结果框里的那一行，点「智能粘贴」。",
                    style = MaterialTheme.typography.bodyLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onCopyPrompt,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("复制估餐提示词") }
                    if (onQuickSetup != null) FilledTonalButton(
                        onClick = onQuickSetup,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("设置目标") }
                    OutlinedButton(
                        onClick = onOpenGuide,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("食物定量速查") }
                }
            }
        }
    }
}

@Composable
fun DailyKnowledgeTipCard(date: LocalDate, onOpenVideo: (String) -> Unit) {
    var offset by rememberSaveable(date.toString()) { mutableIntStateOf(0) }
    var expanded by rememberSaveable(date.toString()) { mutableStateOf(false) }
    val tip = SongSongKnowledgeBase.dailyTipFor(date, offset)
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(18.dp), color = scheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("🌱 每日一句", style = MaterialTheme.typography.titleSmall,
                    color = scheme.onSecondaryContainer, modifier = Modifier.weight(1f))
                TextButton(onClick = { offset = (offset + 1) % SongSongKnowledgeBase.DAILY_TIPS.size }) {
                    Text("换一条")
                }
            }
            Text(tip.badge, style = MaterialTheme.typography.titleLarge)
            Text(tip.quote, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
            if (expanded) {
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = scheme.onSecondaryContainer.copy(alpha = 0.15f))
                Text(tip.detail, style = MaterialTheme.typography.bodyLarge)
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起" else "展开讲讲 ▾") }
                if (expanded && tip.videoUrl != null && tip.videoLabel != null) {
                    TextButton(onClick = { onOpenVideo(tip.videoUrl) }) { Text("${tip.videoLabel} ↗") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScoreRow(scores: Map<MealMetric, Int>, modifier: Modifier = Modifier, showNumber: Boolean = true) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        MealMetric.entries.forEach { metric ->
            val raw = scores[metric] ?: return@forEach
            val score = if (metric == MealMetric.SALT) 5-raw else raw
            val value = if (showNumber) "●".repeat(score) + "○".repeat(5-score) else ScoreBand.of(score).label
            Text("${if (metric == MealMetric.SALT) "控盐" else metric.label.removePrefix("膳食")} $value", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

private val mealTimeFormat = DateTimeFormatter.ofPattern("HH:mm")

@Composable
internal fun MealTimeButton(time: LocalTime, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.primary
    Row(Modifier.clip(RoundedCornerShape(10.dp))
        .clickable(onClickLabel = "修改用餐时间", role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.size(20.dp)) {
            val stroke = 1.8.dp.toPx()
            drawCircle(ink, radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
            fun hand(turn: Double, length: Float) {
                val angle = turn * 2 * kotlin.math.PI
                val direction = Offset(kotlin.math.sin(angle).toFloat(), -kotlin.math.cos(angle).toFloat())
                drawLine(ink, center, center + direction * length, stroke, StrokeCap.Round)
            }
            hand((time.hour % 12 + time.minute / 60.0) / 12, 4.dp.toPx())
            hand(time.minute / 60.0, 6.dp.toPx())
        }
        Text(time.format(mealTimeFormat), style = MaterialTheme.typography.titleMedium, color = ink)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealEntryCard(
    day: Day,
    meal: Meal,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onQuickEditTime: () -> Unit,
    onQuickEditName: () -> Unit,
    onToggleExactFactor: () -> Unit,
    onEditContent: () -> Unit,
    onCopy: () -> Unit,
    onLibrary: () -> Unit,
    onDelete: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val energy = "${meal.adjusted.kcal.display(0)} kcal"
    Surface(onClick = onToggleExpand, color = scheme.surface, shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val scale = LocalDensity.current.fontScale
                val separateEnergy = maxWidth < 316.dp * scale
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (expanded) 6.dp else 12.dp)) {
                        MealTimeButton(meal.time, onQuickEditTime)
                        Text(meal.slot.label + meal.note.takeIf { it.isNotBlank() && it != meal.slot.label }?.let { " · $it" }.orEmpty(), style = MaterialTheme.typography.titleMedium,
                            maxLines = if (expanded) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                        if (expanded) IconButton(onClick = onLibrary,modifier = Modifier.semantics {
                            contentDescription = if (meal.libraryId == null) "加入饮食库" else "查看关联餐"
                        }) {
                            Text(if (meal.libraryId == null) "☆" else "★",style = MaterialTheme.typography.headlineSmall,color = scheme.primary)
                        }
                        if (!separateEnergy) Text(energy, style = MaterialTheme.typography.titleMedium)
                        Text(if (expanded) "▴" else "▾", color = scheme.onSurfaceVariant)
                    }
                    if (separateEnergy) Text(energy, style = MaterialTheme.typography.titleSmall)
                    MacroAmounts(meal.adjusted)
                    if (!expanded && meal.items.size > 1) Text(meal.items.joinToString(" · ") { item ->
                        item.name + if (item.quantity.compareTo(BigDecimal.ONE) == 0) "" else "×${item.quantity.display()}${item.unit}"
                    }, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (expanded) {
                HorizontalDivider(color = scheme.outlineVariant)
                val exact = meal.factor.compareTo(BigDecimal.ONE) == 0
                meal.actualDate?.let { Text("实际 ${it.withWeekday()} ${meal.time} · ${meal.zone.id}", style = MaterialTheme.typography.bodySmall) }
                if (!exact) {
                    val delta = meal.adjusted.kcal - meal.raw.kcal
                    Text("原始 ${meal.raw.displaySlash()} g · 修正 ${if (delta.signum() > 0) "+" else ""}${delta.display(0)} kcal", style = MaterialTheme.typography.bodySmall)
                }
                MealActions(buildList {
                    add(MealAction(MealGlyph.Tag,"改菜名","改名",onQuickEditName))
                    if (!exact || day.factor.compareTo(BigDecimal.ONE) != 0) {
                        add(MealAction(MealGlyph.Scale,if (exact) "用系数" else "按原值",if (exact) "系数" else "原值",onToggleExactFactor))
                    }
                    add(MealAction(MealGlyph.Edit,"编辑",run = onEditContent))
                    add(MealAction(MealGlyph.Copy,"复制",run = onCopy))
                    add(MealAction(MealGlyph.Delete,"删除",run = onDelete))
                })
                com.cpflogger.app.ai.Photos(meal.photos)
                meal.items.forEach { part ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${part.name} · ${part.quantity.display()}${part.unit}", style = MaterialTheme.typography.titleSmall)
                            val details = listOfNotNull(part.base.evidence.label,
                                part.eaten.takeIf { it < BigDecimal.ONE }?.let { "实吃 ${it.movePointRight(2).display()}%" },
                                part.reason.takeIf(String::isNotBlank)).joinToString(" · ")
                            Text(details, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        }
                        Text("${part.cpf!!.displaySlash()} g", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (meal.training != TrainingTag.NONE) Text(meal.training.label, color = scheme.tertiary)
                day.intakes.filter { it.mealId == meal.id }.forEach { Text("随餐 · ${it.item.name} ${it.item.quantity.display()}${it.item.unit}") }
                MealPortions(day, meal)
                HorizontalDivider(color = scheme.outlineVariant)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("供能分布", style = MaterialTheme.typography.titleSmall)
                    Text(if (exact) "按原值" else "${meal.raw.kcal.display(0)} kcal × ${meal.factor.display(2)}",
                        style = MaterialTheme.typography.titleSmall)
                }
                EnergyStrip(meal.adjusted)
                if (meal.extras.scores.isNotEmpty()) ScoreRow(meal.extras.scores)
                val details = listOfNotNull(
                    meal.extras.fiberG?.let { "纤维 ${it.display()} g" },
                    meal.extras.oilG?.let { "烹调油 ${it.display()} g" },
                    meal.extras.aminoAcids.takeIf { it.isNotBlank() && it != "未知" }?.let { "蛋白来源 $it" },
                )
                SourcePanel(meal.extras.sources, extra = (details + meal.extras.ingredients).filter { it.isNotBlank() }.joinToString(" · "))
            }
        }
    }
}

@Composable
fun VitaminHintRow(vitamins: Set<Vitamin>) {
    var showInfo by remember { mutableStateOf(false) }
    TextButton(onClick = { showInfo = true }) {
        Text(if (vitamins.isEmpty()) "🌿 本餐未提示缺维 ⓘ" else "🌿 维生素关注 ${vitamins.vitaminCodes()} ⓘ")
    }
    if (showInfo) AlertDialog(
        onDismissRequest = { showInfo = false },
        title = { Text("🌿 从食物补齐种类") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Vitamin.entries.filter { it in vitamins }.forEach { Text("${it.name} · ${it.foodSources}") }
                Text("旧记录提示这些食物来源较少，可以换着搭配。",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { showInfo = false }) { Text("知道啦") } },
    )
}
