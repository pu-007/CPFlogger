package com.cpflogger.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Beginner Onboarding Guide Card on the Day screen:
 * - Recommends Gemini or 蚂蚁阿福 (higher estimation accuracy)
 * - Explains cross-checking discrepancy between AIs (ask AI to explain e.g. rice volume or cooking oil)
 * - Reminds users to add manual/voice context after pasting the prompt (e.g. "米饭只吃了一半 / 后来加了一碗")
 */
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
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RichMarkdownText(
                        text = "拍照交给你常用的 AI 估算，补充实际吃了多少、是否去皮或喝汤。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    RichMarkdownText(
                        text = "复制下方提示词给 AI，再把结果里的碳水、蛋白质、脂肪克数复制回来。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "点底部「智能粘贴」即可记一餐，也可以手动输入。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onCopyPrompt,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("📋 一键复制防坑提示词") }
                    if (onQuickSetup != null) FilledTonalButton(
                        onClick = onQuickSetup,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("⚡ 30秒一键配额") }
                    OutlinedButton(
                        onClick = onOpenGuide,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("📚 食物定量速查") }
                }
            }
        }
    }
}

/**
 * Daily SongSong Science Quote Card with one-tap jump to bundled docs & timestamped Bilibili video.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyKnowledgeTipCard(
    date: LocalDate,
    onOpenReference: (path: String, anchor: String?) -> Unit,
    onOpenVideo: (String) -> Unit,
) {
    var offset by rememberSaveable(date.toString()) { mutableIntStateOf(0) }
    val tip = remember(date, offset) { SongSongKnowledgeBase.dailyTipFor(date, offset) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("🌱 每日一句 · ${tip.badge}", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(
                    onClick = { offset = (offset + 1) % SongSongKnowledgeBase.DAILY_TIPS.size },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("换一条", style = MaterialTheme.typography.labelMedium)
                }
            }
            Text(
                text = tip.quote,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onOpenReference(tip.refPath, tip.refAnchor) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text("ⓘ 来源与说明", style = MaterialTheme.typography.labelMedium)
                }
                if (tip.videoUrl != null && tip.videoLabel != null) {
                    TextButton(
                        onClick = { onOpenVideo(tip.videoUrl) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) {
                        Text("${tip.videoLabel} ↗", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/**
 * Dynamic-Island style segmented Morandi pill for a single macro nutrient (C / P / F):
 * Three adjacent segments of the same Morandi color family at 3 distinct luminance levels:
 *   [Label + Grams (Deep)] | [占已吃 % (Mid)] | [占配额 % (Light)]
 */
@Composable
fun MorandiMacroIslandPill(
    symbol: String,
    label: String,
    gramsText: String,
    eatenPercent: String,
    quotaPercent: String,
    deepBg: Color,
    midBg: Color,
    lightBg: Color,
    deepFg: Color = MaterialTheme.colorScheme.onPrimary,
    midFg: Color = MaterialTheme.colorScheme.onPrimary,
    lightFg: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        border = BorderStroke(0.8.dp, deepBg.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Segment 1: Nutrient name + grams (deepest tone)
            Box(
                modifier = Modifier
                    .weight(1.5f)
                    .fillMaxHeight()
                    .background(deepBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "$symbol $label $gramsText",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = deepFg,
                )
            }
            // Segment 2: 占已吃 % (medium tone)
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .background(midBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "已吃 $eatenPercent",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = midFg,
                    maxLines = 1,
                )
            }
            // Segment 3: 占配额 % (lightest tone)
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .background(lightBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "配额 $quotaPercent",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = lightFg,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CompactPill(text: String, ink: Color, background: Color = ink.copy(alpha = 0.10f)) {
    Surface(shape = CircleShape, color = background) {
        Text(text, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
    }
}

@Composable
private fun CompactPillRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
private fun differenceColor(direction: Int): Color {
    val ext = LocalCpfColors.current
    return when {
        direction > 0 -> MaterialTheme.colorScheme.error
        direction < 0 -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
}

@Composable
fun EnergyShareRow(macros: Macros, target: Target?, showShare: Boolean) {
    val parts = macros.ratio.removePrefix("≈").split(':')
    CompactPillRow {
        NUTRIENT_LABELS.forEachIndexed { index, label ->
            val difference = macros.shareDifference(index, target)
            val sign = difference?.signum() ?: 0
            val delta = when {
                difference == null -> "—"
                sign == 0 -> "持平"
                sign > 0 -> "+${difference.display()}"
                else -> difference.display()
            }
            val share = if (showShare) " ${parts.getOrNull(index) ?: "—"}" else ""
            val comparison = if (difference == null && showShare) "" else " $delta"
            CompactPill("$label$share$comparison", if (difference == null) MaterialTheme.colorScheme.onSurfaceVariant else differenceColor(sign))
        }
    }
}

@Composable
fun ScoreRow(scores: Map<MealMetric, Int>, modifier: Modifier = Modifier, showNumber: Boolean = true) {
    CompactPillRow(modifier) {
        MealMetric.entries.forEach { metric ->
            val score = scores[metric]
            val band = score?.let(ScoreBand::of)
            val color = when (band) {
                ScoreBand.LOW -> differenceColor(-1)
                ScoreBand.HIGH -> differenceColor(1)
                ScoreBand.BALANCED -> differenceColor(0)
                null -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val value = if (score == null) "—" else if (showNumber) "$score" else band!!.label
            CompactPill("${metric.label} $value", color)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealEntryCardV2(
    day: Day,
    meal: Meal,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onQuickEditTime: () -> Unit,
    onQuickEditName: () -> Unit,
    onToggleExactFactor: () -> Unit,
    onEditContent: () -> Unit,
    onDelete: () -> Unit,
) {
    val ext = LocalCpfColors.current

    Surface(
        onClick = onToggleExpand,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val separateEnergy = maxWidth < 300.dp || LocalDensity.current.fontScale > 1.3f
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(onClick = onQuickEditTime, shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer) {
                            Text("🕒 ${meal.time}", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp))
                        }
                        Text(
                            text = meal.note.ifBlank { "未命名餐次" },
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = if (expanded) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (!separateEnergy) Text(
                            text = "${meal.adjusted.kcal.display(0)} kcal",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = if (expanded) "▴" else "▾",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (separateEnergy) CompactPill("🔥 ${meal.adjusted.kcal.display(0)} kcal", MaterialTheme.colorScheme.onSurfaceVariant)
                        CompactPill("🍚 碳水 ${meal.adjusted.carbs.display()} g", ext.carbsDeep, ext.carbsLight)
                        CompactPill("🥚 蛋白质 ${meal.adjusted.protein.display()} g", ext.proteinDeep, ext.proteinLight)
                        CompactPill("🥑 脂肪 ${meal.adjusted.fat.display()} g", ext.fatDeep, ext.fatLight)
                    }
                }
            }
            if (expanded) {
                CompactPillRow {
                    val ink = MaterialTheme.colorScheme.onSurfaceVariant
                    CompactPill("已吃 ${percent(meal.adjusted.kcal, day.total.kcal)}", ink)
                    CompactPill("配额 ${percent(meal.adjusted.kcal, day.target?.kcal)}", ink)
                    CompactPill("系数 ×${meal.factor.display(2)}", ink)
                }
                val ratioLabel = if (meal.adjusted.ratio.startsWith("≈")) "本餐近似供能比" else "本餐供能比"
                Text(if (day.target == null) ratioLabel else "$ratioLabel · 与目标相差的百分点",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                EnergyShareRow(meal.adjusted, day.target, showShare = true)

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    day.details(meal).forEach { detail ->
                        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (meal.extras.scores.isNotEmpty()) {
                    ScoreRow(meal.extras.scores)
                }
                meal.extras.vitaminHints?.let { VitaminHintRow(it) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onQuickEditTime) { Text("改时间") }
                    TextButton(onClick = onQuickEditName) { Text("改菜名") }
                    TextButton(onClick = onToggleExactFactor) {
                        Text(if (meal.factor.compareTo(BigDecimal.ONE) == 0) "恢复系数" else "按原值 ×1.00")
                    }
                    TextButton(onClick = onEditContent) { Text("编辑明细") }
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = ext.gentleError),
                    ) { Text("删除") }
                }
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
                Text("这些代号仅提示本餐的食物来源可能偏少。结合几天饮食看搭配，单餐或照片无法判断身体是否缺乏；没有提示也不代表营养已齐全。不要仅凭代号自行补充维生素。",
                    style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { showInfo = false }) { Text("知道啦") } },
    )
}
