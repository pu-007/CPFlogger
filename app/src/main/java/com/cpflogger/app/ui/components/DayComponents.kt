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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cpflogger.app.SparklinePoint
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickSetupRedBanner(
    hasSetup: Boolean,
    body: BodyProfile?,
    onQuickSetupClick: () -> Unit,
    onBodyPillClick: () -> Unit,
) {
    val ext = LocalCpfColors.current
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Prominent Red Quick-Setup Capsule Button requested by user!
        Surface(
            onClick = onQuickSetupClick,
            color = ext.quickSetupRed,
            contentColor = ext.onQuickSetupRed,
            shape = CircleShape,
            shadowElevation = 2.dp,
            modifier = Modifier.defaultMinSize(minHeight = 38.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = if (!hasSetup) "⚡ 一键设置身体与饮食目标" else "⚡ 一键重设全部数据",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = ext.onQuickSetupRed,
                )
            }
        }

        // Real-time Height / Weight / BMI pill always visible at top!
        Surface(
            onClick = onBodyPillClick,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = CircleShape,
            modifier = Modifier.defaultMinSize(minHeight = 38.dp),
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val text = if (body != null) {
                    "${body.heightCm.display()}cm · ${body.weightKg.display()}kg · BMI ${body.bmi.display()}"
                } else {
                    "身高 — · 体重 — · BMI —（点此记录）"
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DaySummaryCard(
    day: Day,
    body: BodyProfile?,
    hasLifting: Boolean,
    onEditTargetClick: () -> Unit,
    onSwitchDayType: (DayType) -> Unit,
    onFactorClick: () -> Unit,
    onBodyClick: () -> Unit,
    onCalcBasisClick: () -> Unit,
) {
    val ext = LocalCpfColors.current
    var expanded by rememberSaveable { mutableStateOf(true) }
    val target = day.target
    val isOver = target != null && day.total.kcal > target.kcal

    Surface(
        onClick = { expanded = !expanded },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Row 1: Consumed / Target kcal + Completion Badge
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (day.date == LocalDate.now()) "今日已摄入" else "当日已摄入",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        verticalArrangement = Arrangement.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = day.total.kcal.display(0),
                            style = MaterialTheme.typography.displaySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "/ ${target?.kcal?.display(0) ?: "—"} kcal",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
                Surface(
                    color = if (isOver) ext.overTarget.copy(alpha = 0.18f) else MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape,
                ) {
                    Text(
                        text = percent(day.total.kcal, target?.kcal),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isOver) ext.overTarget else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }
            }

            if (target != null && day.total.kcal > target.kcal) {
                val diff = (day.total.kcal - target.kcal).display(0)
                Text(
                    text = "比当日目标多 $diff kcal · 放轻松，下一餐正常吃就好",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.overTarget,
                )
            }

            // Row 2: Target Energy Ratio vs Actual Energy Ratio (FlowRow for large font safety)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val targetRatioText = if (target != null) {
                    "目标供能比 ${target.ratioDisplay}（${target.mode.badge}）"
                } else {
                    "目标供能比 —（未设目标）"
                }
                Text(
                    text = targetRatioText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "实际供能比 ${day.total.ratio}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Row 3: Compact interactive micro-pills (Phase/DayType, Factor, Weight/BMI)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val phaseText = day.phase?.label ?: "未选阶段"
                val dt = day.dayType ?: if (hasLifting) DayType.TRAINING else DayType.NO_LIFT_DAILY
                MicroPill(
                    text = if (day.phase != null && hasLifting && dt != DayType.NO_LIFT_DAILY) {
                        "$phaseText · ${dt.shortLabel} ⇄"
                    } else if (day.phase != null) {
                        "$phaseText · ${dt.shortLabel}"
                    } else {
                        "点此设阶段"
                    },
                    highlighted = true,
                    onClick = {
                        if (day.phase != null && hasLifting && dt != DayType.NO_LIFT_DAILY) {
                            val nextDt = if (dt == DayType.TRAINING) DayType.REST else DayType.TRAINING
                            onSwitchDayType(nextDt)
                        } else {
                            onEditTargetClick()
                        }
                    },
                )
                MicroPill(
                    text = "新餐 ×${day.factor.display(2)}",
                    onClick = onFactorClick,
                )
                MicroPill(
                    text = if (body != null) {
                        "${body.weightKg.display()} kg · BMI ${body.bmi.display()}"
                    } else {
                        "记身高体重"
                    },
                    onClick = onBodyClick,
                )
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val isDark = MaterialTheme.colorScheme.background.red < 0.2f
                val families = listOf(
                    Triple(ext.carbsDeep, ext.carbsMid, ext.carbsLight),
                    Triple(ext.proteinDeep, ext.proteinMid, ext.proteinLight),
                    Triple(ext.fatDeep, ext.fatMid, ext.fatLight),
                )
                val colors = listOf(ext.carbs, ext.protein, ext.fat)
                NUTRIENT_LABELS.forEachIndexed { idx, name ->
                    val eaten = day.total.grams[idx]
                    val quota = target?.quota?.get(idx)
                    val progress = if (quota != null && quota.signum() > 0) {
                        (eaten.toFloat() / quota.toFloat()).coerceIn(0f, 1.25f)
                    } else 0f
                    val (cDeep, cMid, cLight) = families[idx]
                    val seg1Bg = if (isDark) cMid else cDeep
                    val seg2Bg = if (isDark) cMid.copy(alpha = 0.78f) else cMid
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MorandiMacroIslandPill(
                            symbol = NUTRIENT_SYMBOLS[idx],
                            label = name,
                            gramsText = "${eaten.display()} / ${quota?.display() ?: "—"}g",
                            eatenPercent = percent(day.total.energy[idx], day.total.kcal),
                            quotaPercent = percent(eaten, quota),
                            deepBg = seg1Bg,
                            midBg = seg2Bg,
                            lightBg = cLight,
                            deepFg = Color.White,
                            midFg = Color.White,
                            lightFg = cDeep,
                        )
                        LinearProgressIndicator(
                            progress = { progress.coerceAtMost(1f) },
                            color = if (progress > 1.05f) ext.overTarget else colors[idx],
                            trackColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape),
                        )
                    }
                }
                // Optional daily micronutrient / fiber / oil / salt aggregate strip
                val fiberSum = day.meals.mapNotNull { it.extras.fiberG }.fold(BigDecimal.ZERO, BigDecimal::add)
                val oilSum = day.meals.mapNotNull { it.extras.oilG }.fold(BigDecimal.ZERO, BigDecimal::add)
                val saltSum = day.meals.mapNotNull { it.extras.saltG }.fold(BigDecimal.ZERO, BigDecimal::add)
                val sodiumSum = day.meals.mapNotNull { it.extras.sodiumMg }.fold(BigDecimal.ZERO, BigDecimal::add)
                if (fiberSum.signum() > 0 || oilSum.signum() > 0 || saltSum.signum() > 0 || sodiumSum.signum() > 0) {
                    val microParts = buildList {
                        if (fiberSum.signum() > 0) add("膳食纤维 ${fiberSum.display()}g")
                        if (oilSum.signum() > 0) add("烹调油 ${oilSum.display()}g")
                        if (saltSum.signum() > 0) add("食盐 ${saltSum.display()}g")
                        if (sodiumSum.signum() > 0) add("钠 ${sodiumSum.display(0)}mg")
                    }
                    Text(
                        text = "🥗 今日微营养累计：${microParts.joinToString(" · ")}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onEditTargetClick) {
                        Text(if (day.date == LocalDate.now()) "调整今日目标" else "调整该日目标")
                    }
                    TextButton(onClick = onCalcBasisClick) {
                        Text("📐 查看公式与依据 ↗")
                    }
                }
            }
        }
    }
}

@Composable
private fun MicroPill(
    text: String,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = CircleShape,
        modifier = Modifier.defaultMinSize(minHeight = 34.dp),
    ) {
        Box(
            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    var inspectedDate by remember(selectedDate) { mutableStateOf<LocalDate?>(null) }
    val primary = MaterialTheme.colorScheme.primary
    val targetLineColor = Color(0xFF7FA990)
    val dateFmt = remember { DateTimeFormatter.ofPattern("M/d") }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                val inspected = points.find { it.date == inspectedDate }
                Text(
                    text = if (inspected != null) {
                        val v = if (inspected.hasMealRecord) "${inspected.adjustedKcal.display(0)} kcal" else "未记录"
                        "${inspected.date.format(dateFmt)}：$v（再点进入当天）"
                    } else {
                        "● 实线已吃   --- 虚线目标（漏记断线）"
                    },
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
                        onClick = {
                            if (inspectedDate == p.date || p.date == selectedDate) {
                                onSelectDate(p.date)
                            } else {
                                inspectedDate = p.date
                            }
                        },
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Column(
                            Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealEntryCard(
    day: Day,
    meal: Meal,
    onEditTime: () -> Unit,
    onToggleExactFactor: () -> Unit,
    onEditContent: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by rememberSaveable(meal.id.toString()) { mutableStateOf(false) }

    Surface(
        onClick = { expanded = !expanded },
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = meal.time.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${meal.adjusted.kcal.display(0)} kcal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = meal.note.ifBlank { "未写菜名" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (meal.note.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (expanded) "▴" else "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = day.portions(meal),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (meal.isExactWeight || meal.factor.compareTo(BigDecimal.ONE) == 0) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = "原值 ×1.00",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = CircleShape,
                    ) {
                        Text(
                            text = "×${meal.factor.display(2)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "原始 ${meal.raw.displaySlash()} g（${meal.raw.kcal.display(0)} kcal）× ${meal.factor.display(2)} → 计入 ${meal.adjusted.displaySlash()} g（${meal.adjusted.kcal.display(0)} kcal）· 供能比 ${meal.adjusted.ratio}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                day.details(meal).forEach { detailLine ->
                    Text(
                        text = detailLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(onClick = onEditTime) { Text("改时间") }
                    TextButton(onClick = onToggleExactFactor) {
                        Text(
                            if (meal.factor.compareTo(BigDecimal.ONE) == 0) "恢复新餐系数" else "按原值 ×1.00"
                        )
                    }
                    TextButton(onClick = onEditContent) { Text("编辑内容") }
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = LocalCpfColors.current.gentleError),
                    ) { Text("删除") }
                }
            }
        }
    }
}

@Composable
fun DualAddBottomBar(
    enabled: Boolean,
    onSmartPaste: () -> Unit,
    onManualInput: () -> Unit,
) {
    val imeBottom = WindowInsets.ime.asPaddingValues().calculateBottomPadding()
    if (imeBottom > 40.dp) return

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape,
            shadowElevation = 4.dp,
            modifier = Modifier.widthIn(max = 520.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    enabled = enabled,
                    onClick = onSmartPaste,
                    shape = CircleShape,
                    modifier = Modifier
                        .weight(0.55f)
                        .heightIn(min = 48.dp),
                ) {
                    Text("＋ 智能粘贴", fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(
                    enabled = enabled,
                    onClick = onManualInput,
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier
                        .weight(0.45f)
                        .heightIn(min = 48.dp),
                ) {
                    Text("＋ 手动输入", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun MarkdownSplitNoteSection(
    note: String,
    titleBadge: String = "以下为自由备注 · 支持 Markdown",
    placeholder: String = "轻点此处写下今天的饮食感受、训练状态或随笔（支持标题、列表、代码块和额外 --- 分隔线）",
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
                            text = "编辑自由备注（上方计算数据不会受影响）",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row {
                            TextButton(onClick = { draft = note; editing = false }) { Text("取消") }
                            Button(onClick = { editing = false; onSaveNote(draft) }) { Text("完成保存") }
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
