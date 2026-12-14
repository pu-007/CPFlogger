package com.cpflogger.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReferenceEmbeddedMiniApps(
    openCardio: Boolean,
    latestWeightKg: BigDecimal?,
    currentTarget: Target?,
    applyToDraft: Boolean,
    onApplyWeeklyCardio: (BigDecimal) -> Unit,
    onOpenVideo: (String) -> Unit,
) {
    var expanded by rememberSaveable(openCardio) { mutableStateOf(openCardio) }
    var activeTool by rememberSaveable(openCardio) { mutableIntStateOf(if (openCardio) 1 else 0) }
    val toolStates = rememberSaveableStateHolder()
    val focus = LocalFocusManager.current
    TextButton(onClick = { expanded = true }) { Text("计算工具") }
    if (expanded) {
        ModalBottomSheet(
            onDismissRequest = { expanded = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()
                    .navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("计算工具", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { expanded = false }) { Text("完成") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("食物克数", "有氧预估", "水果换算").forEachIndexed { index, label ->
                        FilterChip(selected = activeTool == index, onClick = {
                            focus.clearFocus()
                            activeTool = index
                        }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
                toolStates.SaveableStateProvider(activeTool) {
                  when (activeTool) {
                    0 -> FoodWeightMiniApp(currentTarget, onOpenVideo)
                    1 -> HeartRateCardioMiniApp(latestWeightKg, applyToDraft, {
                        focus.clearFocus()
                        onApplyWeeklyCardio(it)
                    }, onOpenVideo)
                    2 -> FruitSwapMiniApp(onOpenVideo)
                  }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun FoodWeightMiniApp(
    currentTarget: Target?,
    onOpenVideo: (String) -> Unit,
) {
    var selectedIdx by rememberSaveable { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    val preset = FOOD_RATE_PRESETS[selectedIdx]
    var targetNutrientText by rememberSaveable(preset.nutrient) { mutableStateOf("") }
    var rateText by rememberSaveable(selectedIdx) { mutableStateOf(preset.ratePercent.toString()) }
    var editRate by rememberSaveable { mutableStateOf(false) }
    val grams = decimal(targetNutrientText)
    val rate = decimal(rateText)?.takeIf { it > BigDecimal.ZERO && it <= BigDecimal("100") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("选食物，填想获得的${preset.nutrient}克数。结果会自动更新。", style = MaterialTheme.typography.bodyMedium)
        ExposedDropdownMenuBox(expanded = menuOpen, onExpandedChange = { menuOpen = it }) {
            OutlinedTextField(value = preset.name, onValueChange = {}, readOnly = true,
                label = { Text("食物") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menuOpen) },
                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth())
            ExposedDropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                FOOD_RATE_PRESETS.forEachIndexed { index, food ->
                    DropdownMenuItem(text = { Text(food.name) }, onClick = { selectedIdx = index; menuOpen = false })
                }
            }
        }
        CalculatorNumberField(targetNutrientText, { targetNutrientText = it }, "目标${preset.nutrient}（g）",
            isError = targetNutrientText.isNotBlank() && grams == null)
        if (currentTarget != null) {
            val fraction = if (preset.nutrient == "碳水") BigDecimal("0.35") else BigDecimal("0.30")
            TextButton(onClick = {
                val quota = if (preset.nutrient == "碳水") currentTarget.quotas.carbs else currentTarget.quotas.protein
                targetNutrientText = (quota * fraction).setScale(0, HALF_UP).toPlainString()
            }) { Text("代入当日${preset.nutrient}配额的 %${fraction.movePointRight(2).display(0)}") }
        }
        TextButton(onClick = { editRate = !editRate }) {
            Text(if (editRate) "收起营养率" else "${preset.nutrient}率 %${rate?.display() ?: "—"} · 修改")
        }
        if (editRate || rate == null) {
            CalculatorNumberField(rateText, { rateText = it }, "每 100 g 食物含${preset.nutrient}（g）",
                isError = rate == null, hint = "可按包装修改，生重与熟重请保持一致")
        }
        if (grams != null && rate != null) {
            CalculatorResult("约 ${ReferenceCalculators.foodWeight(grams, rate).display()} g ${preset.name}",
                "提供约 ${grams.display()} g ${preset.nutrient}，按每 100 g 含 ${rate.display()} g 换算")
        }
        CalculatorDisclosure("营养率按原表给出常见值，可按包装修改。选择对应的生重或熟重数据，换算只计算指定营养素，记餐时仍计入整顿饭。")
        TextButton(onClick = { onOpenVideo("${SongSongKnowledgeBase.V1_BASE}?t=1390") }) {
            Text("查看原片 · 23:10 ↗")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeartRateCardioMiniApp(
    latestWeightKg: BigDecimal?,
    applyToDraft: Boolean,
    onApplyWeeklyCardio: (BigDecimal) -> Unit,
    onOpenVideo: (String) -> Unit,
) {
    var weightText by rememberSaveable(latestWeightKg) { mutableStateOf((latestWeightKg ?: BigDecimal("68")).display()) }
    var restHrText by rememberSaveable { mutableStateOf("65") }
    var activeHrText by rememberSaveable { mutableStateOf("125") }
    var minutesText by rememberSaveable { mutableStateOf("120") }
    var confirming by rememberSaveable { mutableStateOf(false) }
    var useHeartRate by rememberSaveable { mutableStateOf(false) }
    var activityIndex by rememberSaveable { mutableIntStateOf(0) }
    var activityMenuOpen by remember { mutableStateOf(false) }
    val activity = ReferenceCalculators.activities[activityIndex]
    val weight = decimal(weightText)?.takeIf { it.signum() > 0 }
    val resting = decimal(restHrText)?.takeIf { it.signum() > 0 }
    val active = decimal(activeHrText)?.takeIf { resting != null && it > resting }
    val minutes = decimal(minutesText)?.takeIf { it <= BigDecimal("10080") }
    val result = when {
        weight == null || minutes == null -> null
        !useHeartRate -> ReferenceCalculators.metCardio(weight, activity.met, minutes)
        resting != null && active != null -> ReferenceCalculators.heartRateCardio(weight, resting, active, minutes)
        else -> null
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (useHeartRate) "按原表心率近似式对照估算。" else "选运动、填每周时长，估算这周额外消耗。", style = MaterialTheme.typography.bodyMedium)
        if (!useHeartRate) ExposedDropdownMenuBox(expanded = activityMenuOpen, onExpandedChange = { activityMenuOpen = it }) {
            OutlinedTextField(value = activity.label, onValueChange = {}, readOnly = true,
                label = { Text("运动项目") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(activityMenuOpen) },
                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth())
            ExposedDropdownMenu(expanded = activityMenuOpen, onDismissRequest = { activityMenuOpen = false }) {
                ReferenceCalculators.activities.forEachIndexed { index, candidate ->
                    DropdownMenuItem(text = { Text(candidate.label) }, onClick = { activityIndex = index; activityMenuOpen = false })
                }
            }
        }
        CalculatorNumberField(weightText, { weightText = it }, "体重（kg）", isError = weight == null)
        if (useHeartRate) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalculatorNumberField(restHrText, { restHrText = it }, "静息心率", modifier = Modifier.weight(1f), isError = resting == null)
            CalculatorNumberField(activeHrText, { activeHrText = it }, "运动平均心率", modifier = Modifier.weight(1f), isError = active == null)
        }
        if (useHeartRate && active == null && activeHrText.isNotBlank()) Text("运动平均心率应高于静息心率。", color = MaterialTheme.colorScheme.error)
        CalculatorNumberField(minutesText, { minutesText = it }, "每周运动总时长（分钟）", isError = minutes == null,
            hint = "例如每次 30 分钟、每周 4 次，填 120")
        if (result != null) {
            CalculatorResult("${if (useHeartRate) "原表每周约" else "每周新增约"} ${result.weeklyKcal.display(0)} kcal",
                "每小时约 ${result.hourlyKcal.display(0)} kcal · 日均约 ${result.dailyKcal.display(0)} kcal")
            Button(onClick = { if (applyToDraft) onApplyWeeklyCardio(result.weeklyKcal) else confirming = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (applyToDraft) "填入设置草稿" else "使用这份有氧预估") }
            if (confirming) {
                AlertDialog(onDismissRequest = { confirming = false }, title = { Text("更新每周有氧预估？") },
                    text = { Text("从今天起使用每周 ${result.weeklyKcal.display(0)} kcal 的预估。历史日记和手动目标保持不变，已安排的下周计划另行调整。") },
                    confirmButton = { TextButton(onClick = { confirming = false; onApplyWeeklyCardio(result.weeklyKcal) }) { Text("确认使用") } },
                    dismissButton = { TextButton(onClick = { confirming = false }) { Text("取消") } })
            }
        }
        TextButton(onClick = { useHeartRate = !useHeartRate }) { Text(if (useHeartRate) "改用运动项目估算" else "对照原表心率法") }
        CalculatorDisclosure(if (useHeartRate) "原表心率式属于来源对照，未证明能准确预测所有人的消耗，每小时取整到十位。原表未明确区分总消耗与净消耗，结果不与项目法混加。心率受体能、环境与药物影响，不用于设定训练心率；50–120 kg 以外属于外推。"
            else "采用 2024 成人身体活动汇编的 MET 值，以 (MET−1)×体重×小时估计高于静息的新增消耗，再按 7 天分摊。已扣除 1 MET 静息基线，仍需避免重复计入日常活动。成人表主要适用于 19–59 岁，老年人和特殊人群需结合相应资料或个体测量。所有结果均为群体估计。")
        TextButton(onClick = { onOpenVideo("${SongSongKnowledgeBase.V1_BASE}?t=820") }) { Text("原表估算方法 · 13:40 ↗") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FruitSwapMiniApp(onOpenVideo: (String) -> Unit) {
    val fruits = listOf(
        "西瓜、草莓" to 7,
        "橙、柚、桃" to 10,
        "梨、蓝莓、猕猴桃" to 14,
        "香蕉、榴莲、菠萝蜜" to 28,
    )
    var fruitIdx by rememberSaveable { mutableIntStateOf(1) }
    var fruitGramText by rememberSaveable { mutableStateOf("") }
    var rateText by rememberSaveable(fruitIdx) { mutableStateOf(fruits[fruitIdx].second.toString()) }
    var editRate by rememberSaveable { mutableStateOf(false) }
    val fruitGrams = decimal(fruitGramText)
    val rate = decimal(rateText)?.takeIf { it <= BigDecimal("100") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("输入果肉重量，看看含多少碳水、与多少米饭相当。", style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            fruits.forEachIndexed { index, (label, _) ->
                FilterChip(selected = fruitIdx == index, onClick = { fruitIdx = index }, label = { Text(label) })
            }
        }
        CalculatorNumberField(fruitGramText, { fruitGramText = it }, "去皮去核后的果肉（g）", isError = fruitGramText.isNotBlank() && fruitGrams == null)
        TextButton(onClick = { editRate = !editRate }) {
            Text(if (editRate) "收起营养率" else "碳水率 %${rate?.display() ?: "—"} · 修改")
        }
        if (editRate || rate == null) {
            CalculatorNumberField(rateText, { rateText = it }, "每 100 g 果肉含碳水（g）", isError = rate == null,
                hint = "可按食品标签或常用数据库修改")
        }
        if (fruitGrams != null && rate != null) {
            val carbs = ReferenceCalculators.fruitCarbs(fruitGrams, rate)
            CalculatorResult("约 ${carbs.display()} g 碳水",
                "与约 ${ReferenceCalculators.foodWeight(carbs, BigDecimal("30")).display()} g 熟米饭的碳水相当（米饭按每 100 g 含 30 g 碳水）")
        }
        CalculatorDisclosure("水果预设来自原表的粗略分类，品种与成熟度会影响数值。米饭按碳水率 30% 换算，营养价值与水果不同。结果用于比较份量，不要求吃水果后固定扣主食。")
        TextButton(onClick = { onOpenVideo("${SongSongKnowledgeBase.V1_BASE}?t=1896") }) {
            Text("查看原片 · 31:36 ↗")
        }
    }
}

@Composable
private fun CalculatorDisclosure(text: String) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column {
        TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "收起说明" else "ⓘ 计算说明") }
        if (expanded) Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CalculatorNumberField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    hint: String? = null,
) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), isError = isError,
        supportingText = if (hint == null) null else { { Text(hint) } }, modifier = modifier.fillMaxWidth())
}

@Composable
private fun CalculatorResult(title: String, detail: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(title, detail) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            TextButton(onClick = { clipboard.setText(AnnotatedString("$title\n$detail")); copied = true }) {
                Text(if (copied) "已复制" else "复制结果")
            }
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
                var detailsExpanded by rememberSaveable(dayLabel, card.title) { mutableStateOf(false) }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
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

                        TextButton(onClick = { detailsExpanded = !detailsExpanded }) {
                            Text(if (detailsExpanded) "收起食物与原表提示" else "食物选择与原表提示")
                        }
                        if (detailsExpanded && card.carbOptions.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("🍚 主食任选其一", style = MaterialTheme.typography.labelMedium, color = ext.carbsDeep, fontWeight = FontWeight.Bold)
                                RichMarkdownText(
                                    text = card.carbOptions,
                                    style = MaterialTheme.typography.bodyMedium,
                                    onLinkClick = onLinkClick,
                                )
                            }
                        }
                        if (detailsExpanded && card.proteinOptions.isNotBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("🍗 蛋白质任选其一", style = MaterialTheme.typography.labelMedium, color = ext.proteinDeep, fontWeight = FontWeight.Bold)
                                RichMarkdownText(
                                    text = card.proteinOptions,
                                    style = MaterialTheme.typography.bodyMedium,
                                    onLinkClick = onLinkClick,
                                )
                            }
                        }
                        if (detailsExpanded && (card.tips.isNotEmpty() || card.extraNotes.isNotEmpty())) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("原表提示仅供对照，当前说明见页面顶部。", style = MaterialTheme.typography.labelMedium)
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
