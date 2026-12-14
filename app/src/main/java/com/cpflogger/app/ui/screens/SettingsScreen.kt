package com.cpflogger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import com.cpflogger.app.ui.theme.LocalCpfColors
import com.cpflogger.app.ui.components.EnergyFormulaFields
import com.cpflogger.app.ui.components.LowEnergyTargetNote
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    activePlan: PlanEntry?,
    latestBody: BodyProfile?,
    preferences: UserPreferences,
    aiPrompt: String,
    onSavePlan: (plan: PlanEntry, recordBody: Boolean, promptFirstPhase: Phase?) -> Unit,
    onCopyPrompt: (String) -> Unit,
    onSavePrompt: (String) -> Unit,
    onUpdatePreferences: ((UserPreferences) -> UserPreferences) -> Unit,
    onOpenCardioSheet: () -> Unit,
    onOpenCalcBasis: () -> Unit,
    onOpenReference: (path: String, anchor: String?) -> Unit,
    onRequestExport: () -> Unit,
    onRequestImport: () -> Unit,
    onRequestNotificationPermissionIfNeeded: () -> Unit,
) {
    val uriHandler = LocalUriHandler.current

    // Card 1 & Card 2 state
    var heightText by rememberSaveable(activePlan?.id, latestBody?.measuredOn) {
        mutableStateOf((latestBody?.heightCm ?: activePlan?.heightCm ?: BigDecimal("170")).display())
    }
    var weightText by rememberSaveable(activePlan?.id, latestBody?.measuredOn) {
        mutableStateOf((latestBody?.weightKg ?: activePlan?.weightKg ?: BigDecimal("68.0")).display())
    }
    var gender by rememberSaveable(activePlan?.id) { mutableStateOf(activePlan?.gender ?: Gender.MALE) }
    var ageText by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.age ?: 26).toString()) }
    var phase by rememberSaveable(activePlan?.id) { mutableStateOf(activePlan?.phase ?: Phase.CUTTING) }
    var hasLifting by rememberSaveable(activePlan?.id) { mutableStateOf(activePlan?.hasLifting ?: true) }
    var trainingLevel by rememberSaveable(activePlan?.id) { mutableStateOf(activePlan?.trainingLevel ?: TrainingLevel.INTERMEDIATE) }
    var cardioText by rememberSaveable(activePlan?.id, activePlan?.weeklyCardioKcal) {
        mutableStateOf((activePlan?.weeklyCardioKcal ?: BigDecimal.ZERO).display(0))
    }

    var targetMode by rememberSaveable(activePlan?.id) { mutableStateOf(activePlan?.targetMode ?: TargetMode.FORMULA_RECOMMENDED) }
    var cutDeficitText by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.cuttingDeficitPercent ?: BigDecimal("20")).display()) }
    var bulkSurplusText by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.bulkingSurplusPercent ?: BigDecimal("5")).display()) }
    var bmrMethod by rememberSaveable(activePlan?.id) { mutableStateOf(activePlan?.bmrMethod ?: BmrMethod.MIFFLIN_ST_JEOR) }
    var leanMassText by rememberSaveable(activePlan?.id) { mutableStateOf(activePlan?.leanMassKg?.display().orEmpty()) }

    var manualTrainKcal by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.trainingTarget?.kcal ?: BigDecimal("2000")).display(0)) }
    var manualRestKcal by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.restTarget?.kcal ?: BigDecimal("1800")).display(0)) }
    var ratioC by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.manualRatioShares?.carbs ?: BigDecimal("5")).display()) }
    var ratioP by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.manualRatioShares?.protein ?: BigDecimal("3")).display()) }
    var ratioF by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.manualRatioShares?.fat ?: BigDecimal("2")).display()) }

    var cPerKgTrain by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.carbsPerKgTraining ?: BigDecimal("2.5")).display()) }
    var cPerKgRest by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.carbsPerKgRest ?: BigDecimal("1.9")).display()) }
    var pPerKg by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.proteinPerKg ?: BigDecimal("1.5")).display()) }
    var fixedFatG by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.manualFatGrams ?: BigDecimal("60")).display()) }

    var cutFactorText by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.cuttingFactor ?: BigDecimal("1.20")).display(2)) }
    var bulkFactorText by rememberSaveable(activePlan?.id) { mutableStateOf((activePlan?.bulkingFactor ?: BigDecimal("1.20")).display(2)) }

    var editingPrompt by rememberSaveable { mutableStateOf(false) }
    var promptDraft by rememberSaveable(aiPrompt) { mutableStateOf(aiPrompt) }

    val heightCm = decimal(heightText)?.takeIf { it > BigDecimal("80") && it < BigDecimal("250") }
    val weightKg = decimal(weightText)?.takeIf { it > BigDecimal("25") && it < BigDecimal("300") }
    val age = ageText.trim().toIntOrNull()?.takeIf { it in 10..100 }
    val cardio = decimal(cardioText)?.coerceAtLeast(BigDecimal.ZERO) ?: BigDecimal.ZERO
    val cutDef = decimal(cutDeficitText) ?: BigDecimal("20")
    val bulkSur = decimal(bulkSurplusText) ?: BigDecimal("5")
    val validEnergyPercentages = decimal(cutDeficitText)?.let { it >= BigDecimal.ZERO && it < BigDecimal("100") } == true &&
        decimal(bulkSurplusText)?.let { it >= BigDecimal.ZERO } == true
    val cutFactor = decimal(cutFactorText)?.takeIf { it.signum() > 0 } ?: BigDecimal("1.20")
    val bulkFactor = decimal(bulkFactorText)?.takeIf { it.signum() > 0 } ?: BigDecimal("1.20")

    val formulaPreview = remember(gender, age, heightCm, weightKg, phase, hasLifting, trainingLevel, cardio, cutDef, bulkSur, validEnergyPercentages, bmrMethod, leanMassText) {
        if (age != null && heightCm != null && weightKg != null && validEnergyPercentages) {
            SongSongFormulaEngine.calculate(
                gender = gender,
                age = age,
                heightCm = heightCm,
                weightKg = weightKg,
                phase = phase,
                hasLifting = hasLifting,
                trainingLevel = trainingLevel,
                weeklyCardioKcal = cardio,
                cuttingDeficitPercent = cutDef,
                bulkingSurplusPercent = bulkSur,
                bmrMethod = bmrMethod,
                leanMassKg = decimal(leanMassText),
            )
        } else null
    }

    val ratioShares = listOf(ratioC, ratioP, ratioF).mapNotNull(::decimal)
        .takeIf { it.size == 3 && it.any { value -> value.signum() > 0 } }?.let(::Macros)
    val targetsTriple = when (targetMode) {
        TargetMode.FORMULA_RECOMMENDED -> (formulaPreview as? FormulaOutcome.Success)?.let {
            Triple(it.trainingTarget, it.restTarget, it.noLiftTarget)
        }
        TargetMode.MANUAL_RATIO -> {
            val train = decimal(manualTrainKcal)?.takeIf { it.signum() > 0 }
            val rest = if (hasLifting) decimal(manualRestKcal)?.takeIf { it.signum() > 0 } else train
            if (train == null || rest == null || ratioShares == null) null else {
                val t = Target.fromRatio(train, ratioShares)
                Triple(t, Target.fromRatio(rest, ratioShares), t)
            }
        }
        TargetMode.MANUAL_PER_KG -> {
            val train = decimal(cPerKgTrain)
            val rest = if (hasLifting) decimal(cPerKgRest) else train
            val protein = decimal(pPerKg)
            val fat = decimal(fixedFatG)
            if (weightKg == null || train == null || rest == null || protein == null || fat == null ||
                (train + protein + fat).signum() == 0 || (rest + protein + fat).signum() == 0) null
            else SongSongFormulaEngine.calculatePerKgTargets(weightKg, train, rest, protein, fat)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // ==================== 卡片一：身体资料与当前阶段 ====================
        SettingsCard(
            title = "身体资料与当前阶段",
            subtitle = "算 BMI 只要身高体重；想让应用自动推荐配额，再补上年龄和阶段就行。",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it },
                    label = { Text("身高 (cm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text("体重 (kg)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (heightCm != null && weightKg != null) {
                val bp = BodyProfile(heightCm, weightKg, LocalDate.now())
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "当前 BMI ${bp.bmi.display()} · ${bp.bmiRangeLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "bmi") },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) { Text("ⓘ BMI 说明", style = MaterialTheme.typography.labelMedium) }
                }
                Text(
                    text = "结合腰围、训练表现和长期变化选择阶段。",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Gender.entries.forEach { g ->
                        FilterChip(
                            selected = gender == g,
                            onClick = { gender = g },
                            label = { Text(g.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = ageText,
                    onValueChange = { ageText = it },
                    label = { Text("年龄 (岁)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = "仅用于按松松套表 Mifflin–St Jeor 公式计算基础代谢。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("当前阶段", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Phase.entries.forEach { p ->
                    FilterChip(
                        selected = phase == p,
                        onClick = { phase = p },
                        label = { Text(p.label) },
                    )
                }
            }
            Text(
                text = "💡 减脂看 1–2 周体重变化（两三天全是水钠波动）；增肌月增重男 ≤1kg、女 ≤0.5kg 才算干净。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("平时做力量训练吗", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = hasLifting,
                    onClick = { hasLifting = true },
                    label = { Text("每周练 3–5 次") },
                )
                FilterChip(
                    selected = !hasLifting,
                    onClick = { hasLifting = false },
                    label = { Text("平时不练") },
                )
            }
            Text(
                text = "💡 有力训会区分力训日（高碳水练后餐）与休息日（只降碳水，蛋白脂肪不变）。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasLifting) {
                Text("力训基础（力训日额外加上训练消耗）", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrainingLevel.entries.forEach { lv ->
                        FilterChip(
                            selected = trainingLevel == lv,
                            onClick = { trainingLevel = lv },
                            label = { Text("${lv.label} (+${SongSongFormulaEngine.liftingBurnKcal(gender, lv).display(0)} kcal)") },
                        )
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = cardioText,
                    onValueChange = { cardioText = it },
                    label = { Text("每周有氧总消耗 (kcal/周)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                FilledTonalButton(onClick = onOpenCardioSheet) {
                    Text("去查有氧表")
                }
            }
            Text(
                text = "每周预估除以 7 分摊到每天，当前约 ${cardio.divide(BigDecimal("7"), 0, java.math.RoundingMode.HALF_UP)} kcal/天。周末可在日记里复盘实际量并调整下周。手动目标不会随有氧自动改变。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ==================== 卡片二：每日热量与碳蛋脂目标 ====================
        SettingsCard(
            title = "每日热量与碳蛋脂目标",
            subtitle = "你可以用松松套表公式自动算，也可以直接填自己定好的数字。",
        ) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TargetMode.entries.forEach { m ->
                    FilterChip(
                        selected = targetMode == m,
                        onClick = { targetMode = m },
                        label = { Text(m.label) },
                    )
                }
            }

            when (targetMode) {
                TargetMode.FORMULA_RECOMMENDED -> {
                    EnergyFormulaFields(bmrMethod, leanMassText, { bmrMethod = it }, { leanMassText = it },
                        { onOpenReference("好人松松/计算依据/公式与口径对照.md", "formula-choice") })
                    if (phase == Phase.CUTTING) {
                        OutlinedTextField(
                            value = cutDeficitText,
                            onValueChange = { cutDeficitText = it },
                            label = { Text("减脂热量缺口百分比（默认少吃 %20）") },
                            isError = !validEnergyPercentages,
                            supportingText = { Text("相对于维持消耗，填写 0 到 100 之间的数字") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        OutlinedTextField(
                            value = bulkSurplusText,
                            onValueChange = { bulkSurplusText = it },
                            label = { Text("增肌热量盈余百分比（默认多吃 %5）") },
                            isError = !validEnergyPercentages,
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            when (val out = formulaPreview) {
                                is FormulaOutcome.Success -> {
                                    LowEnergyTargetNote(if (hasLifting) minOf(out.trainingTarget.kcal, out.restTarget.kcal) else out.noLiftTarget.kcal) {
                                        onOpenReference("好人松松/计算依据/公式与口径对照.md", "reading-notes")
                                    }
                                    if (out.requiresManualForNoLiftBulking) {
                                        Text(
                                            "提示：原套表未单独列出「增肌且平时无力训」表格，以下按通用增肌扣脂比例推导，你也可切到手填比例微调。",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    if (hasLifting) {
                                        val t = out.trainingTarget
                                        val r = out.restTarget
                                        Text(
                                            "力训日：${t.kcal.display(0)} kcal · 碳水 ${t.quotas.carbs.display()}g / 蛋白 ${t.quotas.protein.display()}g / 脂肪 ${t.quotas.fat.display()}g（供能比 ${t.ratioDisplay}）",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            "休息日：${r.kcal.display(0)} kcal · 碳水 ${r.quotas.carbs.display()}g / 蛋白 ${r.quotas.protein.display()}g / 脂肪 ${r.quotas.fat.display()}g（供能比 ${r.ratioDisplay}）",
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    } else {
                                        val d = out.noLiftTarget
                                        Text(
                                            "每日统一：${d.kcal.display(0)} kcal · 碳水 ${d.quotas.carbs.display()}g / 蛋白 ${d.quotas.protein.display()}g / 脂肪 ${d.quotas.fat.display()}g（供能比 ${d.ratioDisplay}）",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                                is FormulaOutcome.QuotaConflict -> {
                                    Text(out.message, color = LocalCpfColors.current.gentleError)
                                }
                                null -> Text("补齐上方身高、体重与年龄即可自动生成推荐配额。")
                            }
                        }
                    }
                    TextButton(onClick = onOpenCalcBasis) {
                        Text("怎么算出来的？看原表依据 ↗")
                    }
                }

                TargetMode.MANUAL_RATIO -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = manualTrainKcal,
                            onValueChange = { manualTrainKcal = it },
                            label = { Text(if (hasLifting) "力训日热量 (kcal)" else "每日热量 (kcal)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        if (hasLifting) {
                            OutlinedTextField(
                                value = manualRestKcal,
                                onValueChange = { manualRestKcal = it },
                                label = { Text("休息日热量 (kcal)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(ratioC, { ratioC = it }, label = { Text("碳水比") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(ratioP, { ratioP = it }, label = { Text("蛋白比") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(ratioF, { ratioF = it }, label = { Text("脂肪比") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    targetsTriple?.first?.let { previewT ->
                        Text(
                            text = "约合每天 碳水 ${previewT.quotas.carbs.display()}g · 蛋白质 ${previewT.quotas.protein.display()}g · 脂肪 ${previewT.quotas.fat.display()}g",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                TargetMode.MANUAL_PER_KG -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(cPerKgTrain, { cPerKgTrain = it }, label = { Text(if (hasLifting) "力训碳 g/kg" else "碳水 g/kg") }, singleLine = true, modifier = Modifier.weight(1f))
                        if (hasLifting) {
                            OutlinedTextField(cPerKgRest, { cPerKgRest = it }, label = { Text("休息碳 g/kg") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(pPerKg, { pPerKg = it }, label = { Text("蛋白 g/kg") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(fixedFatG, { fixedFatG = it }, label = { Text("固定脂肪 g") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    targetsTriple?.first?.let { tTarget ->
                        Text(
                            text = "按当前 ${weightKg?.display()} kg 算：碳水 ${tTarget.quotas.carbs.display()}g · 蛋白质 ${tTarget.quotas.protein.display()}g · 脂肪 ${tTarget.quotas.fat.display()}g，共 ${tTarget.kcal.display(0)} kcal（供能比 ${tTarget.ratioDisplay}）",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    TextButton(
                        onClick = { runCatching { uriHandler.openUri("https://www.bilibili.com/video/BV1zu4m1N76R/?t=1020") } }
                    ) {
                        Text("去 B 站原视频 17:00 查配额表 ↗")
                    }
                }
            }

            Button(
                enabled = heightCm != null && weightKg != null && age != null && targetsTriple != null &&
                    decimal(cardioText) != null && validEnergyPercentages &&
                    decimal(cutFactorText)?.signum() == 1 && decimal(bulkFactorText)?.signum() == 1,
                onClick = {
                    if (heightCm == null || weightKg == null || age == null) return@Button
                    if (targetsTriple != null) {
                        val isFirstTimePhase = (phase == Phase.CUTTING && activePlan?.cuttingFactorConfirmed != true) ||
                            (phase == Phase.BULKING && activePlan?.bulkingFactorConfirmed != true)
                        val newPlan = PlanEntry(
                            effectiveDate = LocalDate.now(),
                            gender = gender,
                            age = age,
                            heightCm = heightCm,
                            weightKg = weightKg,
                            phase = phase,
                            hasLifting = hasLifting,
                            trainingLevel = trainingLevel,
                            weeklyCardioKcal = cardio,
                            weeklyCardioMinutes = activePlan?.weeklyCardioMinutes?.takeIf { cardio.compareTo(activePlan.weeklyCardioKcal) == 0 },
                            targetMode = targetMode,
                            cuttingDeficitPercent = cutDef,
                            bulkingSurplusPercent = bulkSur,
                            cuttingFactor = cutFactor,
                            bulkingFactor = bulkFactor,
                            cuttingFactorConfirmed = activePlan?.cuttingFactorConfirmed ?: false,
                            bulkingFactorConfirmed = activePlan?.bulkingFactorConfirmed ?: false,
                            trainingTarget = targetsTriple.first,
                            restTarget = targetsTriple.second,
                            noLiftTarget = targetsTriple.third,
                            bmrMethod = bmrMethod,
                            leanMassKg = decimal(leanMassText),
                            manualRatioShares = Macros(
                                decimal(ratioC) ?: BigDecimal("5"),
                                decimal(ratioP) ?: BigDecimal("3"),
                                decimal(ratioF) ?: BigDecimal("2"),
                            ),
                            carbsPerKgTraining = decimal(cPerKgTrain) ?: BigDecimal("2.5"),
                            carbsPerKgRest = decimal(cPerKgRest) ?: BigDecimal("1.9"),
                            proteinPerKg = decimal(pPerKg) ?: BigDecimal("1.5"),
                            manualFatGrams = decimal(fixedFatG) ?: BigDecimal("60"),
                        )
                        val bodyChanged = latestBody == null || heightCm.compareTo(latestBody.heightCm) != 0 ||
                            weightKg.compareTo(latestBody.weightKg) != 0
                        onSavePlan(newPlan, bodyChanged, if (isFirstTimePhase) phase else null)
                    }
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("保存身体资料与每日目标（仅对今天及今后生效）", fontWeight = FontWeight.Bold)
            }
        }

        // ==================== 卡片三：外部 AI 提示词与防少算系数 ====================
        SettingsCard(
            title = "外部 AI 提示词与防少算系数",
            subtitle = "不用绑 API、不花冤枉钱。把提示词存进输入法快捷短语，哪个 AI 好用就用哪个。",
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (editingPrompt) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = promptDraft,
                            onValueChange = { promptDraft = it },
                            minLines = 7,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { promptDraft = AiPromptDefaults.DEFAULT_PROMPT }) {
                                Text("恢复默认提示词")
                            }
                            Spacer(Modifier.weight(1f))
                            OutlinedButton(onClick = { promptDraft = aiPrompt; editingPrompt = false }) { Text("取消") }
                            Button(onClick = { editingPrompt = false; onSavePrompt(promptDraft) }) { Text("保存") }
                        }
                    }
                } else {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = aiPrompt,
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 8,
                        )
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onCopyPrompt(aiPrompt) }, shape = CircleShape) {
                    Text("📋 一键复制提示词", fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(onClick = { promptDraft = aiPrompt; editingPrompt = !editingPrompt }, shape = CircleShape) {
                    Text(if (editingPrompt) "收起编辑" else "编辑 / 恢复默认")
                }
            }
            Text(
                text = "小技巧：推荐使用 Gemini 或蚂蚁阿福拍图估餐；提示词末尾已留 --- 换行补充区，粘贴后可直接语音补一句「米饭只吃一半/鸡腿去皮」。复制 AI 末尾代码块回 CPF 点「＋ 智能粘贴」1 秒入账（含可选膳食纤维、盐和氨基酸评分）。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("减脂期 · 估餐修正系数", style = MaterialTheme.typography.labelLarge)
                TextButton(
                    onClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "calorie-scope") },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) { Text("系数科学依据 ↗", style = MaterialTheme.typography.labelMedium) }
            }
            FactorPresetRow(cutFactorText) { cutFactorText = it }
            Text("增肌期 · 估餐修正系数", style = MaterialTheme.typography.labelLarge)
            FactorPresetRow(bulkFactorText) { bulkFactorText = it }

            OutlinedButton(
                onClick = {
                    val base = activePlan
                    if (base != null) {
                        onSavePlan(
                            base.newRevision(LocalDate.now()).copy(
                                cuttingFactor = cutFactor,
                                bulkingFactor = bulkFactor,
                                cuttingFactorConfirmed = true,
                                bulkingFactorConfirmed = true,
                            ),
                            false,
                            null,
                        )
                    }
                },
                enabled = activePlan != null && decimal(cutFactorText)?.signum() == 1 && decimal(bulkFactorText)?.signum() == 1,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("保存修正系数（仅影响新记的餐）")
            }
        }

        // ==================== 卡片四：每周提醒与 Markdown 数据备份 ====================
        SettingsCard(
            title = "每周提醒与 Markdown 数据备份",
            subtitle = "所有记录都是你手机里的纯文本 Markdown 文件，随时整包带走。",
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("每周更新体重提醒", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "每天体重受水分和食物残渣影响波动很大，一周早上空腹称一次最有参考价值。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = preferences.reminderEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled) onRequestNotificationPermissionIfNeeded()
                        onUpdatePreferences { it.copy(reminderEnabled = enabled) }
                    },
                )
            }

            if (preferences.reminderEnabled) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1 to "周一", 3 to "周三", 5 to "周五", 6 to "周六", 7 to "周日").forEach { (dow, name) ->
                        FilterChip(
                            selected = preferences.reminderDayOfWeek == dow,
                            onClick = { onUpdatePreferences { it.copy(reminderDayOfWeek = dow) } },
                            label = { Text("$name 08:00") },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("外观", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = preferences.themeMode == mode,
                        onClick = { onUpdatePreferences { it.copy(themeMode = mode) } },
                        label = { Text(mode.label) },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text("左侧菜单历史记录默认分组", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HistoryGroupMode.entries.forEach { mode ->
                    FilterChip(
                        selected = preferences.historyGroupMode == mode,
                        onClick = { onUpdatePreferences { it.copy(historyGroupMode = mode) } },
                        label = { Text(mode.label) },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Surface(
                onClick = onRequestExport,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("📤 导出全部 Markdown 到文件夹", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "把所有日记、体重记录、计划历史和设置导出到你选的文件夹，电脑或 Obsidian 都能直接看。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                onClick = onRequestImport,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("📥 从文件夹导入恢复", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "换手机或合并笔记时用。一样的记录不会重复导入，有冲突会先让你挑。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FactorPresetRow(
    value: String,
    onChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "1.00" to "原值 ×1.00",
                "1.10" to "微调 ×1.10",
                "1.20" to "防少算 ×1.20",
                "1.25" to "套表等效 ×1.25",
            ).forEach { (v, lbl) ->
                FilterChip(
                    selected = value == v,
                    onClick = { onChange(v) },
                    label = { Text(lbl) },
                )
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text("自定义系数") },
            singleLine = true,
            modifier = Modifier.width(160.dp),
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable(title) { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(if (expanded) "收起" else "展开")
            }
            if (expanded) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                content()
            }
        }
    }
}
