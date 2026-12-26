package com.cpflogger.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.cpflogger.app.SparklinePoint
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayQuickActions(
    hasSetup: Boolean,
    body: BodyProfile?,
    onPrimaryClick: () -> Unit,
    onBodyClick: () -> Unit,
) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        if (hasSetup) {
            TextButton(onClick = onPrimaryClick) { Text("用餐记录 ↓") }
        } else {
            Button(onClick = onPrimaryClick, shape = RoundedCornerShape(12.dp)) { Text("设置每日目标") }
        }
        TextButton(onClick = onBodyClick) {
            body?.let {
                Text("${it.weightKg.display()} kg  ·  BMI ${it.bmi.display()}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(10.dp))
            }
            Text("记录体重")
        }
    }
}

@Composable
private fun EnergyValue(label: String, value: BigDecimal, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$label · kcal", style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.padding(end = 6.dp))
        Text(value.display(0), color = color, style = MaterialTheme.typography.displaySmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DaySummaryCard(
    day: Day,
    onCardio: (CardioEntry?, CardioEntry?, () -> Unit) -> Unit,
    askCardio: (() -> Unit)?, analyze: (() -> Unit)?,
    hasLifting: Boolean,
    onEditTargetClick: () -> Unit,
    onSwitchDayType: (DayType) -> Unit,
    onFactorClick: () -> Unit,
    onCalcBasisClick: () -> Unit,
) {
    val ext = LocalCpfColors.current
    val scheme = MaterialTheme.colorScheme
    var expanded by rememberSaveable(day.date.toString()) { mutableStateOf(false) }
    val target = day.target
    Surface(color = scheme.surface, shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Column(Modifier.padding(start = 18.dp, top = 18.dp, end = 18.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val scale = LocalDensity.current.fontScale
                val showRing = target != null && maxWidth >= 294.dp * scale && scale <= 1.15f
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (showRing) EnergyRing(day.total.kcal, target.kcal)
                    FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        EnergyValue(if (day.date == LocalDate.now()) "今日摄入" else "当日摄入",
                            day.total.kcal, scheme.onSurface)
                        if (target != null) {
                            val remaining = target.kcal - day.total.kcal
                            val over = remaining.signum() < 0
                            EnergyValue(if (over) "超出目标" else "还剩", remaining.abs(),
                                if (over) ext.overTarget else scheme.primary)
                        }
                    }
                }
            }
            if (target != null) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("目标 ${target.kcal.display(0)} kcal", style = MaterialTheme.typography.bodyLarge)
                    day.energyEstimate?.let {
                        val plan = it.maintenanceFor(day.dayType) - target.kcal
                        Text("计划${plan.balanceLabel()} ${plan.abs().display(0)} kcal",
                            color = scheme.tertiary, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            EnergyStrip(day.total,target)
            if (day.meals.isNotEmpty() && day.energyEstimate != null) {
                val balance = requireNotNull(day.actualBurn) - day.total.kcal
                Surface(color = scheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
                    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("按已记 ${day.meals.size} 餐估算", style = MaterialTheme.typography.bodyLarge)
                        Text("实际${balance.balanceLabel()} ${balance.abs().display(0)} kcal", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            val colors = listOf(ext.carbs, ext.protein, ext.fat)
            NUTRIENT_LABELS.forEachIndexed { index, name ->
                val eaten = day.total.grams[index]
                val quota = target?.quota?.get(index)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(name, style = MaterialTheme.typography.titleSmall, color = listOf(ext.carbsDeep, ext.proteinDeep, ext.fatDeep)[index])
                        val goal = quota?.let { " / ${it.display()}" }.orEmpty()
                        Text("${eaten.display()}$goal g", style = MaterialTheme.typography.bodyLarge,
                            color = if (quota != null && eaten > quota) ext.overTarget else scheme.onSurface)
                    }
                    if (quota != null) {
                        val progress = if (quota.signum() > 0) (eaten.toFloat() / quota.toFloat()).coerceIn(0f, 1f) else 0f
                        LinearProgressIndicator(progress = { progress }, color = colors[index],
                            trackColor = colors[index].copy(alpha = 0.13f), drawStopIndicator = {}, gapSize = 0.dp,
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
                    }
                }
            }
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val compact = maxWidth < 320.dp * LocalDensity.current.fontScale
                val currentType = day.dayType ?: if (hasLifting) DayType.REST else DayType.NO_LIFT_DAILY
                Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) {
                    if (hasLifting && currentType != DayType.NO_LIFT_DAILY) {
                        TextButton(onClick = {
                            onSwitchDayType(if (currentType == DayType.TRAINING) DayType.REST else DayType.TRAINING)
                        },contentPadding = PaddingValues(3.dp)) { ActionLabel(MealGlyph.Switch,currentType.shortLabel) }
                    }
                    TextButton(onClick = onEditTargetClick,contentPadding = PaddingValues(3.dp)) { ActionLabel(MealGlyph.Goal,if (compact) "目标" else "调整目标") }
                    TextButton(onClick = { expanded = !expanded },contentPadding = PaddingValues(3.dp)) {
                        ActionLabel(MealGlyph.Chart,if (expanded) "收起" else if (compact) "详情" else "营养详情")
                        if (!expanded && day.needsAttention) Box(Modifier.size(7.dp).background(ext.fat,CircleShape))
                    }
                }
            }
            if (expanded) {
                HorizontalDivider(color = scheme.outlineVariant)
                NutritionDashboard(day,analyze)
                var exercise by remember { mutableStateOf(false) }
                BurnPanel(day) { exercise = true }
                if (exercise) CardioSheet(day,onCardio,askCardio) { exercise = false }
                HorizontalDivider(color = scheme.outlineVariant)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onFactorClick) { Text("新餐 ×${day.factor.display(2)}") }
                    TextButton(onClick = onCalcBasisClick) { Text("计算公式") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EnergyDetails(day: Day, showBalance: Boolean = true) {
    val estimate = day.energyEstimate ?: return
    val maintenance = day.actualBurn ?: return
    val scheme = MaterialTheme.colorScheme
    Surface(color = scheme.surfaceContainerLow, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("全天消耗估计", style = MaterialTheme.typography.titleMedium)
                Text("${maintenance.display(0)} kcal", style = MaterialTheme.typography.titleLarge, color = scheme.primary)
            }
            val activity = maintenance - estimate.bmr
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("基础代谢 ${estimate.bmr.display(0)}", style = MaterialTheme.typography.bodyLarge)
                Text("活动等 ${activity.display(0)}", style = MaterialTheme.typography.bodyLarge)
            }
            day.target?.let { target ->
                val planned = estimate.maintenanceFor(day.dayType) - target.kcal
                val difference = if (showBalance) "${planned.abs().display(0)} kcal · " else ""
                Text("${target.mode.badge} · 计划${planned.balanceLabel()} $difference${percent(planned.abs(), maintenance)}",
                    style = MaterialTheme.typography.bodyLarge, color = scheme.tertiary)
            }
            if (showBalance && day.meals.isNotEmpty()) {
                val difference = maintenance - day.total.kcal
                Text("按已记 ${day.meals.size} 餐估算 · ${difference.balanceLabel()} ${difference.abs().display(0)} kcal",
                    style = MaterialTheme.typography.titleMedium, color = scheme.primary)
            }
        }
    }
}

@Composable
fun CardioReviewButton(label: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(onClick = onClick,shape = RoundedCornerShape(18.dp),color = scheme.primaryContainer) {
        Row(Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(scheme.primaryContainer,scheme.secondaryContainer)))
            .heightIn(min = 52.dp).padding(horizontal = 14.dp,vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.size(32.dp).background(scheme.primary,CircleShape),contentAlignment = Alignment.Center) {
                Glyph(MealGlyph.Pulse,scheme.onPrimary)
            }
            Text(label,Modifier.weight(1f),style = MaterialTheme.typography.titleSmall)
            Text("›",style = MaterialTheme.typography.titleLarge,color = scheme.primary)
        }
    }
}

@Composable
fun WeekProgress(
    week: RecordingWeek,
    selected: LocalDate,
    today: LocalDate,
    expanded: Boolean,
    onToggle: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val days = week.recorded.size
    val heading = when {
        days == 7 -> "🎉 整周都记下来了"
        days == 0 -> "🌱 一周从一餐开始"
        week.streak >= 3 -> "🌿 连续记录 ${week.streak} 天"
        else -> "🌱 已点亮 $days 天"
    }
    Surface(color = scheme.surface, shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(heading, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onToggle) { Text(if (expanded) "收起趋势 ▴" else "近 7 天趋势 ▾") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.dates.forEachIndexed { index, date ->
                    val done = date in week.recorded
                    val color = when {
                        done -> scheme.primary
                        date == selected -> scheme.tertiary
                        date > today -> scheme.onSurfaceVariant
                        else -> scheme.onSurface
                    }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (date == selected) scheme.secondaryContainer else Color.Transparent)
                        .clickable(onClickLabel = "查看${date.monthValue}月${date.dayOfMonth}日") { onSelectDate(date) }
                        .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("一二三四五六日"[index].toString(), color = color, style = MaterialTheme.typography.labelLarge)
                        Box(Modifier.sizeIn(minWidth = 28.dp, minHeight = 28.dp)
                            .background(if (done) scheme.primary else Color.Transparent, CircleShape),
                            contentAlignment = Alignment.Center) {
                            Text(date.dayOfMonth.toString(), color = if (done) scheme.onPrimary else color,
                                style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SevenDayCalorieSparkline(
    points: List<SparklinePoint>,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
) {
    if (points.isEmpty()) return
    val primary = MaterialTheme.colorScheme.primary
    val targetLineColor = LocalCpfColors.current.chartTarget
    val dateFmt = remember { DateTimeFormatter.ofPattern("M/d") }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "近 7 天摄入趋势",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "点击查看日记",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            val maxVal = remember(points) {
                val maxEaten = points.filter { it.hasMealRecord }.maxOfOrNull { it.adjustedKcal.toFloat() } ?: 0f
                val maxTarget = points.mapNotNull { it.targetKcal?.toFloat() }.maxOrNull() ?: 0f
                maxOf(maxEaten, maxTarget, 1500f) * 1.15f
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .pointerInput(points, onSelectDate) {
                        detectTapGestures { position ->
                            val index = nearestChartIndex(position.x, size.width.toFloat(), 18.dp.toPx(), points.size)
                            onSelectDate(points[index].date)
                        }
                    }
            ) {
                val n = points.size
                if (n < 2) return@Canvas
                val padX = 18.dp.toPx()
                val padY = 12.dp.toPx()
                val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                val usableH = (size.height - padY * 2).coerceAtLeast(1f)

                fun xAt(i: Int) = padX + usableW * i / (n - 1).toFloat()
                fun yFor(v: Float) = padY + usableH * (1f - (v / maxVal).coerceIn(0f, 1f))

                // Dashed target line
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                for (i in 0 until n - 1) {
                    val t1 = points[i].targetKcal?.toFloat()
                    val t2 = points[i + 1].targetKcal?.toFloat()
                    if (t1 != null && t2 != null && t1 > 0f && t2 > 0f) {
                        drawLine(
                            color = targetLineColor,
                            start = Offset(xAt(i), yFor(t1)),
                            end = Offset(xAt(i + 1), yFor(t2)),
                            strokeWidth = 2.dp.toPx(),
                            pathEffect = dash,
                        )
                    }
                }

                // Solid intake line — breaks cleanly on blank days (hasMealRecord == false)!
                for (i in 0 until n - 1) {
                    val p1 = points[i]
                    val p2 = points[i + 1]
                    if (p1.hasMealRecord && p2.hasMealRecord) {
                        drawLine(
                            color = primary,
                            start = Offset(xAt(i), yFor(p1.adjustedKcal.toFloat())),
                            end = Offset(xAt(i + 1), yFor(p2.adjustedKcal.toFloat())),
                            strokeWidth = 2.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // Points & Today halo
                points.forEachIndexed { idx, p ->
                    val cx = xAt(idx)
                    if (p.hasMealRecord) {
                        val cy = yFor(p.adjustedKcal.toFloat())
                        if (p.date == LocalDate.now()) {
                            drawCircle(
                                color = primary.copy(alpha = 0.22f),
                                radius = 10.dp.toPx(),
                                center = Offset(cx, cy),
                            )
                        }
                        drawCircle(
                            color = primary,
                            radius = if (p.date == selectedDate) 5.5.dp.toPx() else 4.dp.toPx(),
                            center = Offset(cx, cy),
                        )
                    } else {
                        val baseCy = p.targetKcal?.toFloat()?.let(::yFor) ?: (padY + usableH)
                        drawCircle(
                            color = targetLineColor.copy(alpha = 0.45f),
                            radius = 3.dp.toPx(),
                            center = Offset(cx, baseCy),
                        )
                    }
                }
            }

            // Accessible 48dp touch targets per day label
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                points.forEach { p ->
                    val isTodayPoint = p.date == LocalDate.now()
                    val isSelected = p.date == selectedDate
                    Surface(
                        onClick = { onSelectDate(p.date) },
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Column(
                            Modifier.defaultMinSize(minHeight = 48.dp).padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (isTodayPoint) "今" else p.date.format(dateFmt),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DualAddBottomBar(
    enabled: Boolean,
    onSmartPaste: () -> Unit,
    ai: Boolean,
    onLibrary: () -> Unit,
    onManualInput: () -> Unit,
    onAlbum: () -> Unit = {},
) {
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    if (imeBottom > 40.dp) return
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val compact = configuration.screenWidthDp < 350 * configuration.fontScale
    val accents = LocalCpfColors.current

    Box(
        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.widthIn(max = 520.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onSmartPaste, enabled = enabled, shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(8.dp), modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
                ActionLabel(if (ai) MealGlyph.Camera else MealGlyph.Paste,when { ai -> "拍照"; compact -> "粘贴"; else -> "智能粘贴" })
            }
            if (ai) FilledTonalButton(onClick = onAlbum, enabled = enabled, shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(8.dp), modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
                ActionLabel(MealGlyph.Image, "相册")
            }
            FilledTonalButton(onClick = onManualInput, enabled = enabled, shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.filledTonalButtonColors(containerColor = accents.proteinLight,contentColor = accents.proteinDeep),
                contentPadding = PaddingValues(8.dp), modifier = Modifier.weight(1f).heightIn(min = 50.dp)) {
                ActionLabel(MealGlyph.Edit,when { ai -> "文字"; compact -> "手填"; else -> "手动输入" })
            }
            if (!ai) FilledTonalIconButton(onClick = onLibrary,enabled = enabled,
                colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = accents.fatLight,contentColor = accents.fatDeep),
                modifier = Modifier.size(50.dp).semantics { contentDescription = "饮食库" }) {
                Glyph(MealGlyph.Bowl)
            }
        }
    }
}

@Composable
fun MarkdownSplitNoteSection(
    note: String,
    titleBadge: String = "随手记",
    placeholder: String = "今天吃得怎么样？记下饱腹感、训练或心情…",
    onSaveNote: (String) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(note) { mutableStateOf(note) }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = CircleShape,
            ) {
                Text(
                    text = titleBadge,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
        }

        if (editing) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "编辑备注",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row {
                            TextButton(onClick = { draft = note; editing = false }) { Text("取消") }
                            Button(onClick = { editing = false; onSaveNote(draft) }) { Text("保存") }
                        }
                    }
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        minLines = 5,
                        placeholder = { Text(placeholder) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        } else {
            Surface(
                onClick = { draft = note; editing = true },
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (note.isBlank()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val blocks = remember(note) { parseMarkdownBlocks(note) }
                        blocks.forEach { block ->
                            MarkdownBlockView(block = block)
                        }
                    }
                }
            }
        }
    }
}
