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
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(
    day: Day?,
    summaries: List<DaySummary>,
    measurements: List<MeasurementEntry>,
    onSelectDate: (LocalDate) -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0: 日统计, 1: 周趋势, 2: 月趋势与热力图
    var currentMonthStr by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val currentMonth = remember(currentMonthStr) { YearMonth.parse(currentMonthStr) }
    val summaryMap = remember(summaries) { summaries.associateBy { it.date } }
    val ext = LocalCpfColors.current

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("当日明细图", "近 7 日趋势", "月度趋势与打卡热力图").forEachIndexed { idx, label ->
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

        // Body weight & BMI dual-curve card (height stays implicit via BMI; height change is reflected directly in BMI!)
        BodyWeightAndBmiTrendCard(
            measurements = measurements,
            latestBody = day?.body ?: measurements.maxByOrNull { it.date }?.toBodyProfile(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BodyWeightAndBmiTrendCard(
    measurements: List<MeasurementEntry>,
    latestBody: BodyProfile?,
) {
    val ext = LocalCpfColors.current
    val primary = MaterialTheme.colorScheme.primary
    val sortedAsc = remember(measurements) { measurements.sortedBy { it.date } }
    val dateFmt = remember { DateTimeFormatter.ofPattern("M/d") }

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
                Text("实测体重 & BMI 趋势", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (latestBody != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = "${latestBody.heightCm.display()}cm · BMI ${latestBody.bmi.display()}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (latestBody != null) {
                Text(
                    text = "最新实测（${latestBody.measuredOn}）：体重 ${latestBody.weightKg.display()} kg · 身高 ${latestBody.heightCm.display()} cm · BMI ${latestBody.bmi.display()}（${latestBody.bmiRangeLabel}）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "💡 身高变化自动折算进 BMI 曲线（不单列冗余身高轴）。松松建议减脂至男 BMI 22–23 / 女 20–21 转增肌。",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (sortedAsc.isEmpty()) {
                Text(
                    text = "还没有实测体重记录，在今日页顶部点击「身高·体重·BMI」胶囊即可 5 秒记录。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }

            // Dual-axis Canvas curve: Solid Green = Weight (kg), Dashed Blue = BMI
            if (sortedAsc.size >= 2) {
                val recentPoints = remember(sortedAsc) { sortedAsc.takeLast(12) }
                val weights = remember(recentPoints) { recentPoints.map { it.weightKg.toFloat() } }
                val bmis = remember(recentPoints) { recentPoints.map { it.toBodyProfile().bmi.toFloat() } }
                val minW = (weights.minOrNull() ?: 60f) - 1.5f
                val maxW = (weights.maxOrNull() ?: 70f) + 1.5f
                val minBmi = (bmis.minOrNull() ?: 18f) - 0.8f
                val maxBmi = (bmis.maxOrNull() ?: 26f) + 0.8f

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDot(primary, "● 实线：体重 (kg)")
                    LegendDot(ext.protein, "--- 虚线：BMI（含身高折算）")
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                ) {
                    val n = recentPoints.size
                    val padX = 16.dp.toPx()
                    val padY = 12.dp.toPx()
                    val usableW = (size.width - padX * 2).coerceAtLeast(1f)
                    val usableH = (size.height - padY * 2).coerceAtLeast(1f)
                    fun xAt(i: Int) = padX + usableW * i / (n - 1).toFloat()
                    fun yW(v: Float) = padY + usableH * (1f - ((v - minW) / (maxW - minW).coerceAtLeast(0.5f)).coerceIn(0f, 1f))
                    fun yB(v: Float) = padY + usableH * (1f - ((v - minBmi) / (maxBmi - minBmi).coerceAtLeast(0.5f)).coerceIn(0f, 1f))

                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                    for (i in 0 until n - 1) {
                        drawLine(
                            color = ext.protein,
                            start = Offset(xAt(i), yB(bmis[i])),
                            end = Offset(xAt(i + 1), yB(bmis[i + 1])),
                            strokeWidth = 2.2.dp.toPx(),
                            pathEffect = dash,
                        )
                        drawLine(
                            color = primary,
                            start = Offset(xAt(i), yW(weights[i])),
                            end = Offset(xAt(i + 1), yW(weights[i + 1])),
                            strokeWidth = 2.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                    for (i in 0 until n) {
                        drawCircle(ext.protein, radius = 3.5.dp.toPx(), center = Offset(xAt(i), yB(bmis[i])))
                        drawCircle(primary, radius = 4.5.dp.toPx(), center = Offset(xAt(i), yW(weights[i])))
                    }
                }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(recentPoints.first().date.format(dateFmt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("共 ${sortedAsc.size} 次真实上秤记录", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(recentPoints.last().date.format(dateFmt), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            sortedAsc.asReversed().take(8).forEach { m ->
                val p = m.toBodyProfile()
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(m.date.toString(), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${m.weightKg.display()} kg · BMI ${p.bmi.display()}（${p.bmiRangeLabel.substringBefore(' ')}）",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                    )
                }
            }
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

    var selectedMealIdx by remember(day.date, day.meals.size) { mutableIntStateOf(0) }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "${day.date} 当日累计热量曲线 & 分餐供能柱状图",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "● 碳水（竹叶青）   ■ 蛋白质（晴空蓝）   ▲ 脂肪（暖杏黄）",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("当日三项评分 · 已评餐次均值", style = MaterialTheme.typography.labelMedium)
            ScoreRow(day.dailyScores, showNumber = false)

            // Cumulative line by meal time + stacked bars per meal
            val primaryColor = MaterialTheme.colorScheme.primary
            val totalDayKcal = day.total.kcal.toFloat().coerceAtLeast(300f)
            val maxAxisKcal = maxOf(totalDayKcal, day.target?.kcal?.toFloat() ?: 0f, 500f) * 1.12f
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                val count = day.meals.size
                val slotW = size.width / count.coerceAtLeast(1)
                val barW = (slotW * 0.42f).coerceAtMost(42.dp.toPx())
                val usableH = size.height - 20.dp.toPx()
                val baseBottom = size.height - 6.dp.toPx()

                var runningKcal = 0f
                val cumPoints = mutableListOf<Offset>()

                day.meals.forEachIndexed { idx, m ->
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

                    runningKcal += (cKcal + pKcal + fKcal)
                    val cy = baseBottom - usableH * (runningKcal / maxAxisKcal).coerceIn(0f, 1f)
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
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                day.meals.forEachIndexed { idx, m ->
                    FilterChip(
                        selected = selectedMealIdx == idx,
                        onClick = { selectedMealIdx = idx },
                        label = { Text("${m.time} (${m.adjusted.kcal.display(0)})") },
                    )
                }
            }

            day.meals.getOrNull(selectedMealIdx)?.let { m ->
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
                        drawLine(Color(0xFF7FA990), Offset(x1, y1), Offset(x2, y2), strokeWidth = 2.dp.toPx(), pathEffect = dash)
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
                            val textColor = if (meals >= 2) Color.White else MaterialTheme.colorScheme.onSurface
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
                                                .background(if (meals >= 2) Color.White else MaterialTheme.colorScheme.primary)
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
