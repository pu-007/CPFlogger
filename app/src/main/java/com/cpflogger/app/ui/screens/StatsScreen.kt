package com.cpflogger.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.components.ScoreRow
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(
    day: Day?,
    summaries: List<DaySummary>,
    measurements: List<MeasurementEntry>,
    plans: List<PlanEntry>,
    onSelectDate: (LocalDate) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0: 日统计, 1: 周趋势, 2: 月趋势与热力图
    var currentMonthStr by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val currentMonth = remember(currentMonthStr) { YearMonth.parse(currentMonthStr) }
    val summaryMap = remember(summaries) { summaries.associateBy { it.date } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("当日", "近 7 天", "月度", "身体与档案").forEachIndexed { idx, label ->
                FilterChip(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    label = { Text(label) },
                )
            }
        }

        val recordedDaysTotal = summaries.count { it.mealCount > 0 }
        if (recordedDaysTotal <= 1) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (recordedDaysTotal == 1) {
                        "已点亮第 1 天 ✨ 再多记几天，这里就能连成漂亮的摄入趋势线啦。"
                    } else {
                        "还没有饮食打卡记录 🥗 回今日页记下第一顿饭即可点亮图表与热力图。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        when (tab) {
            0 -> DayDetailCharts(day)
            1 -> RangeTrendCard(
                title = "近 7 天摄入与目标对照",
                dates = (6 downTo 0).map { LocalDate.now().minusDays(it.toLong()) },
                summaryMap = summaryMap,
                onSelectDate = onSelectDate,
            )
            2 -> {
                val monthDates = remember(currentMonth) {
                    (1..currentMonth.lengthOfMonth()).map { currentMonth.atDay(it) }
                }
                RangeTrendCard(
                    title = "${currentMonth.year}年${currentMonth.monthValue}月 摄入概览",
                    dates = monthDates,
                    summaryMap = summaryMap,
                    onSelectDate = onSelectDate,
                )
                CalendarHeatmapCard(
                    yearMonth = currentMonth,
                    summaryMap = summaryMap,
                    onPrevMonth = { currentMonthStr = currentMonth.minusMonths(1).toString() },
                    onNextMonth = { currentMonthStr = currentMonth.plusMonths(1).toString() },
                    onSelectDate = onSelectDate,
                )
            }
        }

        if (tab == 3) {
            BodyHistoryCard(measurements)
            ProfileHistoryCard(plans)
        }
        Spacer(Modifier.height(24.dp))
    }
}

private val historyTimeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

private fun historyDate(date: LocalDate, timestamp: Long): String {
    if (timestamp == 0L) return date.toString()
    val recorded = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())
    val time = recorded.format(historyTimeFormat)
    return if (recorded.toLocalDate() == date) "$date · $time"
    else "$date（记录于 ${recorded.toLocalDate()} $time）"
}

@Composable
private fun HistoryChart(values: List<BigDecimal>, unit: String, firstDate: LocalDate, lastDate: LocalDate) {
    val color = MaterialTheme.colorScheme.primary
    val low = values.min()
    val high = values.max()
    val span = (high - low).toFloat()
    Text("范围 ${low.display()} – ${high.display()} $unit · 共 ${values.size} 次", style = MaterialTheme.typography.labelMedium)
    Canvas(Modifier.fillMaxWidth().height(86.dp)) {
        val pad = 5.dp.toPx()
        fun point(i: Int): Offset {
            val x = if (values.size == 1) size.width / 2 else pad + (size.width - 2 * pad) * i / values.lastIndex
            val y = if (span == 0f) size.height / 2 else pad + (size.height - 2 * pad) * (high - values[i]).toFloat() / span
            return Offset(x, y)
        }
        values.indices.forEach { i ->
            val current = point(i)
            if (i > 0) drawLine(color, point(i - 1), current, strokeWidth = 2.dp.toPx())
            drawCircle(color, 3.dp.toPx(), current)
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(firstDate.toString(), style = MaterialTheme.typography.labelSmall)
        Text(lastDate.toString(), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun BodyHistoryCard(measurements: List<MeasurementEntry>) {
    var metric by rememberSaveable { mutableIntStateOf(0) }
    var limit by rememberSaveable { mutableIntStateOf(8) }
    val latest = measurements.lastOrNull()
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("身高、体重与 BMI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (latest == null) {
                Text("在日记顶部点身高体重，即可添加第一条实测记录。")
                return@Column
            }
            Text("最新实测 · ${latest.heightCm.display()} cm · ${latest.weightKg.display()} kg · BMI ${latest.toBodyProfile().bmi.display()}")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("体重", "身高", "BMI").forEachIndexed { index, label ->
                    FilterChip(selected = metric == index, onClick = { metric = index }, label = { Text(label) })
                }
            }
            val values = remember(measurements, metric) {
                measurements.map { when (metric) {
                    0 -> it.weightKg
                    1 -> it.heightCm
                    else -> it.toBodyProfile().bmi
                } }
            }
            HistoryChart(values, listOf("kg", "cm", "")[metric], measurements.first().date, latest.date)
            HorizontalDivider()
            measurements.asReversed().take(limit).forEach { m ->
                Text(historyDate(m.date, m.createdAtEpochMs), style = MaterialTheme.typography.labelMedium)
                Text("${m.heightCm.display()} cm · ${m.weightKg.display()} kg · BMI ${m.toBodyProfile().bmi.display()}")
            }
            if (limit < measurements.size) TextButton(onClick = { limit += 8 }) { Text("查看更多实测记录") }
        }
    }
}

@Composable
private fun ProfileHistoryCard(plans: List<PlanEntry>) {
    var limit by rememberSaveable { mutableIntStateOf(5) }
    var expandedId by rememberSaveable { mutableStateOf("") }
    OutlinedCard(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("饮食档案历史", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (plans.isEmpty()) {
                Text("保存身体资料与饮食目标后，可在这里查看历次设置。")
                return@Column
            }
            Text("各次设置的默认日热量目标", style = MaterialTheme.typography.bodyMedium)
            val values = remember(plans) { plans.map { it.targetFor(it.defaultDayType).kcal } }
            HistoryChart(values, "kcal", plans.first().effectiveDate, plans.last().effectiveDate)
            plans.asReversed().take(limit).forEach { p ->
                val key = "${p.id}/${p.createdAtEpochMs}"
                HorizontalDivider()
                TextButton(onClick = { expandedId = if (expandedId == key) "" else key }) {
                    Text("${historyDate(p.effectiveDate, p.createdAtEpochMs)} · ${p.phase.label} ${if (key == expandedId) "▴" else "▾"}")
                }
                if (expandedId == key) {
                    Text("${p.gender.label} · ${p.age} 岁 · ${p.heightCm.display()} cm · ${p.weightKg.display()} kg")
                    val lifting = if (p.hasLifting) "有力训 · ${p.trainingLevel.label}" else "无力训"
                    Text("$lifting · 每周有氧 ${p.weeklyCardioKcal.display()} kcal")
                    Text("${p.targetMode.label} · 减脂缺口 %${p.cuttingDeficitPercent.display()} · 增肌盈余 %${p.bulkingSurplusPercent.display()}")
                    Text("估餐系数 · 减脂 ×${p.cuttingFactor.display(2)} · 增肌 ×${p.bulkingFactor.display(2)}")
                    val types = if (p.hasLifting) listOf(DayType.REST, DayType.TRAINING) else listOf(DayType.NO_LIFT_DAILY)
                    types.forEach { type ->
                        val t = p.targetFor(type)
                        Text("${type.label} · ${t.kcal.display(0)} kcal · 碳/蛋/脂 ${t.quotas.displaySlash()} g")
                    }
                    when (p.targetMode) {
                        TargetMode.MANUAL_RATIO -> Text("手设供能比 ${p.manualRatioShares.displaySlash()}")
                        TargetMode.MANUAL_PER_KG -> Text("每公斤碳水 力训 ${p.carbsPerKgTraining.display()} / 休息 ${p.carbsPerKgRest.display()} · 蛋白质 ${p.proteinPerKg.display()} · 固定脂肪 ${p.manualFatGrams.display()} g")
                        TargetMode.FORMULA_RECOMMENDED -> {
                            Text(p.bmrMethod.label)
                            p.leanMassKg?.takeIf { p.bmrMethod == BmrMethod.CUNNINGHAM }?.let { Text("采用去脂体重 ${it.display()} kg") }
                            Text("公式版本 ${p.formulaVersion}")
                        }
                    }
                }
            }
            if (limit < plans.size) TextButton(onClick = { limit += 5 }) { Text("查看更多档案") }
        }
    }
}

@Composable
private fun DayDetailCharts(day: Day?) {
    val ext = LocalCpfColors.current
    if (day == null || day.meals.isEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "所选日期（${day?.date ?: LocalDate.now()}）还没有餐次记录。",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(18.dp),
            )
        }
        return
    }

    var selectedMealId by rememberSaveable(day.date.toString()) { mutableStateOf(day.meals.first().id.toString()) }
    val chartPoints = remember(day.meals) { day.mealChartPoints() }
    val mealSlotWidth = 88.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "${day.date} · 分餐热量",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "柱形为各餐摄入，折线为累计摄入 · 左右滑动查看",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (day.dailyScores.isNotEmpty()) ScoreRow(day.dailyScores, showNumber = false)

            // Cumulative line by meal time + stacked bars per meal
            val primaryColor = MaterialTheme.colorScheme.primary
            val axisBase = maxOf(day.total.kcal, day.target?.kcal ?: BigDecimal.ZERO, BigDecimal("3000"))
            val maxAxisKcal = axisBase.divide(BigDecimal("1000"), 0, java.math.RoundingMode.CEILING).multiply(BigDecimal("1000")).toFloat()
            Text("纵轴 0–${maxAxisKcal.toInt()} kcal", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("碳水", color = ext.carbs, style = MaterialTheme.typography.labelMedium)
                Text("蛋白质", color = ext.protein, style = MaterialTheme.typography.labelMedium)
                Text("脂肪", color = ext.fat, style = MaterialTheme.typography.labelMedium)
            }
            Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Canvas(
                modifier = Modifier
                    .width(mealSlotWidth * chartPoints.size)
                    .height(150.dp)
            ) {
                val count = day.meals.size
                val slotW = size.width / count.coerceAtLeast(1)
                val barW = (slotW * 0.42f).coerceAtMost(42.dp.toPx())
                val usableH = size.height - 20.dp.toPx()
                val baseBottom = size.height - 6.dp.toPx()

                val cumPoints = mutableListOf<Offset>()

                chartPoints.forEachIndexed { idx, point ->
                    val m = point.meal
                    val cx = slotW * idx + slotW / 2f
                    val cKcal = m.adjusted.energy[0].toFloat()
                    val pKcal = m.adjusted.energy[1].toFloat()
                    val fKcal = m.adjusted.energy[2].toFloat()

                    val hC = usableH * (cKcal / maxAxisKcal)
                    val hP = usableH * (pKcal / maxAxisKcal)
                    val hF = usableH * (fKcal / maxAxisKcal)
                    var bottomY = baseBottom

                    drawRect(ext.carbs, Offset(cx - barW / 2f, bottomY - hC), Size(barW, hC))
                    bottomY -= hC
                    drawRect(ext.protein, Offset(cx - barW / 2f, bottomY - hP), Size(barW, hP))
                    bottomY -= hP
                    drawRect(ext.fat, Offset(cx - barW / 2f, bottomY - hF), Size(barW, hF))

                    val cy = baseBottom - usableH * (point.cumulativeKcal.toFloat() / maxAxisKcal).coerceIn(0f, 1f)
                    cumPoints += Offset(cx, cy)
                }

                for (i in 0 until cumPoints.size - 1) {
                    drawLine(
                        color = primaryColor,
                        start = cumPoints[i],
                        end = cumPoints[i + 1],
                        strokeWidth = 2.6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                cumPoints.forEach { pt ->
                    drawCircle(primaryColor, radius = 4.5.dp.toPx(), center = pt)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                chartPoints.forEach { point ->
                    FilterChip(
                        selected = selectedMealId == point.meal.id.toString(),
                        onClick = { selectedMealId = point.meal.id.toString() },
                        label = { Text(point.meal.time.toString()) },
                        modifier = Modifier.width(mealSlotWidth - 4.dp),
                    )
                }
            }
            }

            (day.meals.find { it.id.toString() == selectedMealId } ?: day.meals.first()).let { m ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "${m.time} ${m.note.ifBlank { "餐次详情" }} · 计入 ${m.adjusted.kcal.display(0)} kcal（供能比 ${m.adjusted.ratio}）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "碳水 ${m.adjusted.carbs.display()}g (${m.adjusted.energy[0].display(0)} kcal) · 蛋白质 ${m.adjusted.protein.display()}g (${m.adjusted.energy[1].display(0)} kcal) · 脂肪 ${m.adjusted.fat.display()}g (${m.adjusted.energy[2].display(0)} kcal)",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RangeTrendCard(
    title: String,
    dates: List<LocalDate>,
    summaryMap: Map<LocalDate, DaySummary>,
    onSelectDate: (LocalDate) -> Unit,
) {
    val ext = LocalCpfColors.current
    val primary = MaterialTheme.colorScheme.primary
    val recorded = remember(dates, summaryMap) {
        dates.mapNotNull { summaryMap[it]?.takeIf { s -> s.mealCount > 0 } }
    }
    val totalEaten = remember(recorded) {
        recorded.fold(BigDecimal.ZERO) { acc, s -> acc + s.adjustedMacros.kcal }
    }
    val avgEaten = remember(recorded, totalEaten) {
        if (recorded.isEmpty()) null
        else totalEaten.divide(recorded.size.toBigDecimal(), 0, HALF_UP)
    }
    val pairedWithTarget = remember(recorded) {
        recorded.filter { it.targetKcal != null && it.targetKcal.signum() > 0 }
    }
    val rangeCompletion = remember(pairedWithTarget) {
        if (pairedWithTarget.isEmpty()) "—"
        else {
            val sumIn = pairedWithTarget.fold(BigDecimal.ZERO) { a, b -> a + b.adjustedMacros.kcal }
            val sumT = pairedWithTarget.fold(BigDecimal.ZERO) { a, b -> a + (b.targetKcal ?: BigDecimal.ZERO) }
            percent(sumIn, sumT)
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = "本区间 ${recorded.size}/${dates.size} 天有记录 · 记录日均 ${avgEaten?.toPlainString() ?: "—"} kcal · 总摄入 ${totalEaten.display(0)} kcal",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "区间目标完成度：$rangeCompletion（共 ${pairedWithTarget.size} 天含有效目标可对照，漏记日不按 0 拉低均值）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("三项评分 · 按日统计", style = MaterialTheme.typography.titleSmall)
            MealMetric.entries.forEach { metric ->
                val scores = recorded.mapNotNull { it.dailyScores[metric] }
                val days = scores.groupingBy { ScoreBand.of(it) }.eachCount()
                val counts = ScoreBand.entries.joinToString(" · ") { "${it.label} ${days[it] ?: 0} 天" }
                Text("${metric.label}   " + if (scores.isEmpty()) "暂无评分" else counts,
                    style = MaterialTheme.typography.bodyMedium)
            }

            val maxKcal = remember(dates, summaryMap) {
                val m1 = recorded.maxOfOrNull { it.adjustedMacros.kcal.toFloat() } ?: 0f
                val m2 = dates.mapNotNull { summaryMap[it]?.targetKcal?.toFloat() }.maxOrNull() ?: 0f
                maxOf(m1, m2, 1800f) * 1.15f
            }

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                val n = dates.size
                if (n == 0) return@Canvas
                val slotW = size.width / n
                val barW = (slotW * 0.55f).coerceIn(4.dp.toPx(), 24.dp.toPx())
                val usableH = size.height - 14.dp.toPx()

                dates.forEachIndexed { i, d ->
                    val s = summaryMap[d]
                    val cx = slotW * i + slotW / 2f
                    if (s != null && s.mealCount > 0) {
                        val cH = usableH * (s.adjustedMacros.energy[0].toFloat() / maxKcal)
                        val pH = usableH * (s.adjustedMacros.energy[1].toFloat() / maxKcal)
                        val fH = usableH * (s.adjustedMacros.energy[2].toFloat() / maxKcal)
                        var bottomY = size.height - 4.dp.toPx()
                        drawRect(ext.carbs, Offset(cx - barW / 2f, bottomY - cH), Size(barW, cH))
                        bottomY -= cH
                        drawRect(ext.protein, Offset(cx - barW / 2f, bottomY - pH), Size(barW, pH))
                        bottomY -= pH
                        drawRect(ext.fat, Offset(cx - barW / 2f, bottomY - fH), Size(barW, fH))
                    }
                }

                // Target dashed line
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                for (i in 0 until n - 1) {
                    val t1 = summaryMap[dates[i]]?.targetKcal?.toFloat()
                    val t2 = summaryMap[dates[i + 1]]?.targetKcal?.toFloat()
                    if (t1 != null && t2 != null && t1 > 0f && t2 > 0f) {
                        val x1 = slotW * i + slotW / 2f
                        val x2 = slotW * (i + 1) + slotW / 2f
                        val y1 = size.height - 4.dp.toPx() - usableH * (t1 / maxKcal)
                        val y2 = size.height - 4.dp.toPx() - usableH * (t2 / maxKcal)
                        drawLine(ext.chartTarget, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.dp.toPx(), pathEffect = dash)
                    }
                }

                // Broken intake line across recorded days only
                for (i in 0 until n - 1) {
                    val s1 = summaryMap[dates[i]]
                    val s2 = summaryMap[dates[i + 1]]
                    if (s1 != null && s1.mealCount > 0 && s2 != null && s2.mealCount > 0) {
                        val x1 = slotW * i + slotW / 2f
                        val x2 = slotW * (i + 1) + slotW / 2f
                        val y1 = size.height - 4.dp.toPx() - usableH * (s1.adjustedMacros.kcal.toFloat() / maxKcal)
                        val y2 = size.height - 4.dp.toPx() - usableH * (s2.adjustedMacros.kcal.toFloat() / maxKcal)
                        drawLine(primary, Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
            }

            if (dates.size == 7) {
                val fmt = remember { DateTimeFormatter.ofPattern("M/d") }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    dates.forEach { d ->
                        TextButton(onClick = { onSelectDate(d) }, contentPadding = PaddingValues(2.dp)) {
                            Text(d.format(fmt), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarHeatmapCard(
    yearMonth: YearMonth,
    summaryMap: Map<LocalDate, DaySummary>,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val ext = LocalCpfColors.current
    val firstDay = yearMonth.atDay(1)
    // Monday = 1 .. Sunday = 7 -> leading blanks = dayOfWeek.value - 1
    val leadingBlanks = firstDay.dayOfWeek.value - DayOfWeek.MONDAY.value
    val totalDays = yearMonth.lengthOfMonth()
    val totalCells = ((leadingBlanks + totalDays + 6) / 7) * 7

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onPrevMonth) { Text("◀ 上月") }
                Text(
                    text = "${yearMonth.year}年 ${yearMonth.monthValue}月 打卡热力图",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                TextButton(onClick = onNextMonth) { Text("下月 ▶") }
            }

            Row(Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
                    Text(
                        text = w,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            for (week in 0 until (totalCells / 7)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (col in 0 until 7) {
                        val cellIdx = week * 7 + col
                        val dayNum = cellIdx - leadingBlanks + 1
                        if (dayNum !in 1..totalDays) {
                            Spacer(Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val cellDate = yearMonth.atDay(dayNum)
                            val sum = summaryMap[cellDate]
                            val meals = sum?.mealCount ?: 0
                            val hasNoteOrWeightOnly = meals == 0 && (sum?.hasUserNote == true || sum?.hasMeasurement == true)
                            val bg = when {
                                meals >= 3 -> ext.heatmapLevel3
                                meals == 2 -> ext.heatmapLevel2
                                meals == 1 -> ext.heatmapLevel1
                                else -> ext.heatmapEmpty
                            }
                            val textColor = when {
                                meals >= 2 -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            val isToday = cellDate == LocalDate.now()

                            Surface(
                                onClick = { onSelectDate(cellDate) },
                                color = bg,
                                shape = RoundedCornerShape(8.dp),
                                border = when {
                                    isToday -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                                    hasNoteOrWeightOnly -> BorderStroke(1.5.dp, ext.heatmapNoteBorder)
                                    else -> null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f),
                            ) {
                                Column(
                                    Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isToday || meals > 0) FontWeight.Bold else FontWeight.Normal,
                                        color = textColor,
                                    )
                                    if (isToday) {
                                        Box(
                                            Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(if (meals >= 2) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("图例：", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LegendDot(ext.heatmapEmpty, "无记录")
                LegendDot(ext.heatmapLevel1, "1餐")
                LegendDot(ext.heatmapLevel2, "2餐")
                LegendDot(ext.heatmapLevel3, "3+餐")
                Text("空心框=仅测体重/备注 · 点任一格可查看或补记", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(color))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
