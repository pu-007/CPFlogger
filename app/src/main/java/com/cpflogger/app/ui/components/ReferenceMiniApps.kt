package com.cpflogger.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cpflogger.app.data.MealSlotPlanCard
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP

private data class FoodRatePreset(
    val name: String,
    val nutrient: String, // "碳水" or "蛋白"
    val ratePercent: Int,
)

private val FOOD_RATE_PRESETS = listOf(
    FoodRatePreset("熟米饭(一般)", "碳水", 30),
    FoodRatePreset("外卖偏干饭", "碳水", 35),
    FoodRatePreset("熟面条", "碳水", 23),
    FoodRatePreset("干挂面/意面", "碳水", 70),
    FoodRatePreset("吐司/馒头", "碳水", 50),
    FoodRatePreset("干燕麦片", "碳水", 60),
    FoodRatePreset("土豆/甜玉米", "碳水", 18),
    FoodRatePreset("红薯", "碳水", 20),
    FoodRatePreset("熟瘦肉", "蛋白", 25),
    FoodRatePreset("生瘦肉", "蛋白", 20),
    FoodRatePreset("乳清蛋白粉", "蛋白", 75),
)

/**
 * Embedded mini-calculator suite inside ReferenceScreen to make SongSong's spreadsheets effortless to use.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReferenceEmbeddedMiniApps(
    openCardio: Boolean,
    latestWeightKg: BigDecimal?,
    currentTarget: Target?,
    onApplyWeeklyCardio: (BigDecimal) -> Unit,
    onOpenVideo: (String) -> Unit,
) {
    var expanded by rememberSaveable(openCardio) { mutableStateOf(openCardio) }
    var activeTool by rememberSaveable(openCardio) { mutableIntStateOf(if (openCardio) 1 else 0) } // 0: 食物重量换算, 1: 心率有氧计算, 2: 水果置换米饭

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "🧮 嵌入式速算小程序（代入你的数据）",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "食物克数反算 · 心率法有氧计算 · 水果置换熟米饭",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = { expanded = !expanded },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text(if (expanded) "收起 ▴" else "展开算一算 ▾")
                }
            }

            if (expanded) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("🍚 食物克数换算", "💓 心率有氧速算", "🍎 水果置换主食").forEachIndexed { i, lbl ->
                        FilterChip(
                            selected = activeTool == i,
                            onClick = { activeTool = i },
                            label = { Text(lbl) },
                        )
                    }
                }

                when (activeTool) {
                    0 -> FoodWeightMiniApp(currentTarget, onOpenVideo)
                    1 -> HeartRateCardioMiniApp(latestWeightKg, onApplyWeeklyCardio, onOpenVideo)
                    2 -> FruitSwapMiniApp(onOpenVideo)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FoodWeightMiniApp(
    currentTarget: Target?,
    onOpenVideo: (String) -> Unit,
) {
    var selectedIdx by rememberSaveable { mutableIntStateOf(0) }
    val preset = FOOD_RATE_PRESETS[selectedIdx]
    var targetNutrientText by rememberSaveable {
        mutableStateOf(
            currentTarget?.quotas?.carbs?.multiply(BigDecimal("0.35"))?.setScale(0, HALF_UP)?.toPlainString() ?: "60"
        )
    }
    val grams = decimal(targetNutrientText)

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FOOD_RATE_PRESETS.forEachIndexed { idx, p ->
                FilterChip(
                    selected = idx == selectedIdx,
                    onClick = { selectedIdx = idx },
                    label = { Text("${p.name} ${p.ratePercent}%") },
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = targetNutrientText,
                onValueChange = { targetNutrientText = it },
                label = { Text("本餐目标${preset.nutrient} (g)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            if (currentTarget != null) {
                AssistChip(
                    onClick = {
                        val base = if (preset.nutrient == "碳水") currentTarget.quotas.carbs * BigDecimal("0.35")
                        else currentTarget.quotas.protein * BigDecimal("0.30")
                        targetNutrientText = base.setScale(0, HALF_UP).toPlainString()
                    },
                    label = { Text("代入练后餐") },
                )
            }
        }
        if (grams != null && grams.signum() > 0) {
            val foodWeight = (grams * BigDecimal("100")).divide(preset.ratePercent.toBigDecimal(), 0, HALF_UP)
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "需要吃 ${preset.name} ≈ ${foodWeight.toPlainString()} g",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "公式：${grams.display()} g ÷ ${preset.ratePercent}% = ${foodWeight.toPlainString()} g",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        TextButton(onClick = { onOpenVideo("${SongSongKnowledgeBase.V1_BASE}?t=1390") }) {
            Text("▶ 看松松 23:10 营养率原片讲解 ↗")
        }
    }
}

@Composable
private fun HeartRateCardioMiniApp(
    latestWeightKg: BigDecimal?,
    onApplyWeeklyCardio: (BigDecimal) -> Unit,
    onOpenVideo: (String) -> Unit,
) {
    var weightText by rememberSaveable(latestWeightKg) { mutableStateOf((latestWeightKg ?: BigDecimal("68")).display()) }
    var restHrText by rememberSaveable { mutableStateOf("65") }
    var activeHrText by rememberSaveable { mutableStateOf("125") }
    var hoursPerWeekText by rememberSaveable { mutableStateOf("2") }

    val w = decimal(weightText)?.takeIf { it.signum() > 0 }
    val rHr = decimal(restHrText)?.takeIf { it > BigDecimal("35") }
    val aHr = decimal(activeHrText)?.takeIf { it > BigDecimal("60") }
    val hrs = decimal(hoursPerWeekText)?.coerceAtLeast(BigDecimal.ZERO) ?: BigDecimal.ZERO

    val result = remember(w, rHr, aHr, hrs) {
        if (w != null && rHr != null && aHr != null) {
            val perKg = (aHr.divide(rHr, 4, HALF_UP) * BigDecimal("6.4") - BigDecimal("6.2"))
                .coerceAtLeast(BigDecimal.ZERO)
            val adjFactor = when {
                w >= BigDecimal("120") -> BigDecimal("0.86")
                w >= BigDecimal("115") -> BigDecimal("0.88")
                w >= BigDecimal("110") -> BigDecimal("0.90")
                w >= BigDecimal("105") -> BigDecimal("0.92")
                w >= BigDecimal("100") -> BigDecimal("0.94")
                w >= BigDecimal("95") -> BigDecimal("0.96")
                w >= BigDecimal("90") -> BigDecimal("0.98")
                else -> BigDecimal.ONE
            }
            val perHour = (perKg * w * adjFactor).divide(BigDecimal.TEN, 0, HALF_UP) * BigDecimal.TEN
            val weekly = (perHour * hrs).setScale(0, HALF_UP)
            val daily = weekly.divide(BigDecimal("7"), 0, HALF_UP)
            Triple(perHour, weekly, daily)
        } else null
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(weightText, { weightText = it }, label = { Text("体重(kg)") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(restHrText, { restHrText = it }, label = { Text("静息心率") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(activeHrText, { activeHrText = it }, label = { Text("运动心率") }, singleLine = true, modifier = Modifier.weight(1f))
            OutlinedTextField(hoursPerWeekText, { hoursPerWeekText = it }, label = { Text("每周小时") }, singleLine = true, modifier = Modifier.weight(1f))
        }
        if (result != null) {
            val (perHour, weekly, daily) = result
            val extraRice = (daily * BigDecimal("80")).divide(BigDecimal("100"), 0, HALF_UP)
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "每小时约 ${perHour.toPlainString()} kcal · 每周 ${weekly.toPlainString()} kcal → 每日平摊 ${daily.toPlainString()} kcal",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "相当于每天可多吃约 ${extraRice.toPlainString()}g 熟米饭或等量熟瘦肉（减脂推荐心率 ~120）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onApplyWeeklyCardio(weekly) },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        ) { Text("同步到我的每周有氧") }
                        TextButton(onClick = { onOpenVideo("${SongSongKnowledgeBase.V1_BASE}?t=668") }) {
                            Text("▶ 有氧决策 11:08")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FruitSwapMiniApp(onOpenVideo: (String) -> Unit) {
    val fruits = listOf(
        "西瓜/草莓/蜜瓜 (7%)" to 7,
        "橙/柚/桃/葡萄/菠萝 (10%)" to 10,
        "梨/蓝莓/猕猴桃 (14%)" to 14,
        "香蕉/榴莲/菠萝蜜 (28%)" to 28,
    )
    var fruitIdx by rememberSaveable { mutableIntStateOf(1) }
    var fruitGramText by rememberSaveable { mutableStateOf("200") }
    val fg = decimal(fruitGramText)
    val rate = fruits[fruitIdx].second

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            fruits.forEachIndexed { i, (label, _) ->
                FilterChip(selected = fruitIdx == i, onClick = { fruitIdx = i }, label = { Text(label) })
            }
        }
        OutlinedTextField(
            value = fruitGramText,
            onValueChange = { fruitGramText = it },
            label = { Text("吃下的去皮果肉重量 (g)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (fg != null && fg.signum() > 0) {
            val fruitCarb = (fg * rate.toBigDecimal()).divide(BigDecimal("100"), 1, HALF_UP)
            val riceLess = (fruitCarb * BigDecimal("3")).setScale(0, HALF_UP)
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "含碳水 ≈ ${fruitCarb.display()} g → 正餐少吃约 ${riceLess.toPlainString()} g 熟米饭",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "口诀：每吃 10g 水果碳水 = 少吃 30g 熟米饭（水果仅作调节，不替代主食）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        TextButton(onClick = { onOpenVideo("${SongSongKnowledgeBase.V1_BASE}?t=1896") }) {
            Text("▶ 看松松 31:36 水果置换原片 ↗")
        }
    }
}

/**
 * Rich visual card deck for Meal-Slot Plans (Sheets 1–15), turning dense Excel tables into
 * intuitive visual cards with live personal gram bars and one-glance food swaps.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealSlotCardsDeck(
    cards: List<MealSlotPlanCard>,
    carbsQuota: BigDecimal?,
    proteinQuota: BigDecimal?,
    applyQuota: Boolean,
    onLinkClick: (String) -> Unit,
) {
    val ext = LocalCpfColors.current
    if (cards.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cards.groupBy { it.dayTypeLabel }.forEach { (dayLabel, slotCards) ->
            val badgeBg = if (dayLabel == "休息日") ext.proteinLight else ext.carbsLight
            val badgeFg = if (dayLabel == "休息日") ext.proteinDeep else ext.carbsDeep
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(color = badgeBg, shape = CircleShape) {
                    Text(
                        text = if (dayLabel == "休息日") "🔵 休息日分餐卡片" else if (dayLabel == "力训日") "🟢 力训日分餐卡片" else "🌿 每日分餐卡片",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                Text(
                    text = "${slotCards.size} 餐 · 任选一种主食/蛋白即可",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            slotCards.forEach { card ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = card.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            val isHighlightMeal = card.title.contains("练后")
                            if (isHighlightMeal) {
                                Surface(color = ext.carbsLight, shape = CircleShape) {
                                    Text(
                                        text = "⭐ 全天最大餐",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.carbsDeep,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }

                        // Visual Dual Ratio Pill Bars (Carbs & Protein)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            card.carbPct?.let { pct ->
                                val g = if (applyQuota && carbsQuota != null) (carbsQuota * pct).movePointLeft(2).setScale(0, HALF_UP) else null
                                val riceG = g?.let { (it * BigDecimal("10")).divide(BigDecimal("3"), 0, HALF_UP) }
                                NutrientSlotChip(
                                    label = "碳水 %${pct.display()}",
                                    detail = if (g != null) "${g}g（≈${riceG}g熟米饭）" else "占全天 %${pct.display()}",
                                    fraction = (pct.toFloat() / 50f).coerceIn(0.1f, 1f),
                                    bgColor = ext.carbsLight,
                                    barColor = ext.carbs,
                                    textColor = ext.carbsDeep,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            card.proteinPct?.let { pct ->
                                val g = if (applyQuota && proteinQuota != null) (proteinQuota * pct).movePointLeft(2).setScale(0, HALF_UP) else null
                                val meatG = g?.let { (it * BigDecimal("4")).setScale(0, HALF_UP) }
                                NutrientSlotChip(
                                    label = "蛋白 %${pct.display()}",
                                    detail = if (g != null) "${g}g（≈${meatG}g熟瘦肉）" else "占全天 %${pct.display()}",
                                    fraction = (pct.toFloat() / 40f).coerceIn(0.1f, 1f),
                                    bgColor = ext.proteinLight,
                                    barColor = ext.protein,
                                    textColor = ext.proteinDeep,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        if (card.carbOptions.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("🍚 主食任选其一", style = MaterialTheme.typography.labelMedium, color = ext.carbsDeep, fontWeight = FontWeight.Bold)
                                RichMarkdownText(
                                    text = card.carbOptions,
                                    style = MaterialTheme.typography.bodyMedium,
                                    onLinkClick = onLinkClick,
                                )
                            }
                        }
                        if (card.proteinOptions.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("🍗 蛋白质任选其一", style = MaterialTheme.typography.labelMedium, color = ext.proteinDeep, fontWeight = FontWeight.Bold)
                                RichMarkdownText(
                                    text = card.proteinOptions,
                                    style = MaterialTheme.typography.bodyMedium,
                                    onLinkClick = onLinkClick,
                                )
                            }
                        }
                        if (card.tips.isNotEmpty() || card.extraNotes.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    (card.tips + card.extraNotes).forEach { tip ->
                                        RichMarkdownText(
                                            text = "💡 $tip",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            onLinkClick = onLinkClick,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NutrientSlotChip(
    label: String,
    detail: String,
    fraction: Float,
    bgColor: Color,
    barColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier,
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = textColor)
            Text(detail, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = textColor)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(barColor.copy(alpha = 0.22f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
        }
    }
}
