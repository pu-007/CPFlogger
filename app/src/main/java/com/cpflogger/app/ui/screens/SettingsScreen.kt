package com.cpflogger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import com.cpflogger.app.ui.components.TargetPreview
import com.cpflogger.app.ui.components.MeasurementFields
import com.cpflogger.app.ui.components.PairedNumbers
import com.cpflogger.app.ui.components.NumberField
import com.cpflogger.app.ui.components.RatioFields
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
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
    onMemory: () -> Unit,
    aiEnabled: Boolean, onAI: () -> Unit,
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
    val percentages = activePlan?.manualRatioShares?.grams?.let(::shares)?.takeIf { it.isNotEmpty() } ?: listOf(50,30,20)
    var ratioC by rememberSaveable(activePlan?.id) { mutableStateOf(percentages[0].toString()) }
    var ratioP by rememberSaveable(activePlan?.id) { mutableStateOf(percentages[1].toString()) }
    var ratioF by rememberSaveable(activePlan?.id) { mutableStateOf(percentages[2].toString()) }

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
        .takeIf { it.size == 3 && it.sumOf { value -> value }.compareTo(100.toBigDecimal()) == 0 }?.let(::Macros)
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
        FilledTonalButton(onAI,modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(if (aiEnabled) "✨ AI 助手已开启 · 模型与记忆" else "AI 与启动方式 · 连接模型")
        }
        ShortcutSettings(aiEnabled)
        OutlinedButton(onMemory, Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            com.cpflogger.app.ui.components.ActionLabel(com.cpflogger.app.ui.components.MealGlyph.History, "我的记忆")
        }
        SettingsCard(title = "饮食日与提醒", subtitle = "改分界时间不会移动以前的记录") {
            com.cpflogger.app.ui.sheets.Options(listOf(0, 2, 3, 4), preferences.dayBoundary.hour, { "%02d:00".format(it) }) { hour ->
                onUpdatePreferences { it.copy(dayBoundary = java.time.LocalTime.of(hour, 0)) }
            }
            com.cpflogger.app.ui.sheets.Options(Guidance.entries, preferences.guidance, { it.label }) { level ->
                if (level == Guidance.ACTIVE) onRequestNotificationPermissionIfNeeded()
                onUpdatePreferences { it.copy(guidance = level) }
            }
            Text(when (preferences.guidance) {
                Guidance.QUIET -> "仅在你提问时分析"
                Guidance.MODERATE -> "只在日记和记餐时轻提示"
                Guidance.ACTIVE -> "有用餐规律时可发本地提醒，需允许通知"
            }, style = MaterialTheme.typography.bodySmall)
        }
        // ==================== 卡片一：身体资料与当前阶段 ====================
        SettingsCard(
            title = "身体资料与当前阶段",
            subtitle = "身高、体重、年龄和训练习惯",
        ) {
            MeasurementFields(heightText, weightText, { heightText = it }, { weightText = it })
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
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Gender.entries.forEach { g ->
                    FilterChip(selected = gender == g, onClick = { gender = g }, label = { Text(g.label) },
                        modifier = Modifier.align(Alignment.CenterVertically))
                }
                NumberField(ageText, { ageText = it }, "年龄 (岁)", Modifier.width(120.dp), integer = true, error = age == null)
            }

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

            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(cardioText, { cardioText = it }, "每周有氧预期 (kcal)", Modifier.width(190.dp), error = decimal(cardioText) == null)
                TextButton(onClick = onOpenCardioSheet, modifier = Modifier.align(Alignment.CenterVertically)) { Text("估算有氧") }
            }
            Text("日均有氧 ${cardio.divide(BigDecimal("7"), 0, java.math.RoundingMode.HALF_UP)} kcal", style = MaterialTheme.typography.bodyLarge)
        }

        // ==================== 卡片二：每日热量与碳蛋脂目标 ====================
        SettingsCard(
            title = "每日热量与碳蛋脂目标",
            subtitle = "自动计算或手动设置热量和比例",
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
                    val cutting = phase == Phase.CUTTING
                    NumberField(if (cutting) cutDeficitText else bulkSurplusText,
                        { if (cutting) cutDeficitText = it else bulkSurplusText = it },
                        if (cutting) "减脂缺口 (%)" else "增肌盈余 (%)", Modifier.fillMaxWidth(),
                        error = !validEnergyPercentages)

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            when (val out = formulaPreview) {
                                is FormulaOutcome.Success -> {
                                    LowEnergyTargetNote(if (hasLifting) minOf(out.trainingTarget.kcal, out.restTarget.kcal) else out.noLiftTarget.kcal) {
                                        onOpenReference("好人松松/计算依据/公式与口径对照.md", "low-energy")
                                    }
                                    if (hasLifting) TargetPreview(out.restTarget, out.trainingTarget)
                                    else TargetPreview(out.noLiftTarget)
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
                    if (hasLifting) PairedNumbers(manualTrainKcal, { manualTrainKcal = it }, "力训日 (kcal)",
                        manualRestKcal, { manualRestKcal = it }, "休息日 (kcal)")
                    else NumberField(manualTrainKcal, { manualTrainKcal = it }, "每日热量 (kcal)", Modifier.fillMaxWidth())
                    RatioFields(ratioC, ratioP, ratioF, { ratioC = it }, { ratioP = it }, { ratioF = it })
                }

                TargetMode.MANUAL_PER_KG -> {
                    weightKg?.let { Text("按 ${it.display()} kg 计算") }
                    if (hasLifting) PairedNumbers(cPerKgTrain, { cPerKgTrain = it }, "力训碳水 g/kg",
                        cPerKgRest, { cPerKgRest = it }, "休息碳水 g/kg")
                    else NumberField(cPerKgTrain, { cPerKgTrain = it }, "碳水 g/kg", Modifier.fillMaxWidth())
                    PairedNumbers(pPerKg, { pPerKg = it }, "蛋白质 g/kg", fixedFatG, { fixedFatG = it }, "固定脂肪 g")
                    TextButton(
                        onClick = { runCatching { uriHandler.openUri("https://www.bilibili.com/video/BV1zu4m1N76R/?t=1020") } }
                    ) {
                        Text("去 B 站原视频 17:00 查配额表 ↗")
                    }
                }
            }

            if (targetMode != TargetMode.FORMULA_RECOMMENDED && targetsTriple != null) {
                if (hasLifting) TargetPreview(targetsTriple.second, targetsTriple.first)
                else TargetPreview(targetsTriple.third)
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
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("保存资料与目标 · 今天起生效", fontWeight = FontWeight.Bold)
            }
        }

        // ==================== 卡片三：AI 估餐与修正系数 ====================
        SettingsCard(
            title = "AI 估餐与修正系数",
            subtitle = if (aiEnabled) "设置新餐的修正倍数。" else "复制或编辑提示词，设置新餐的修正倍数。",
        ) {
            if (!aiEnabled) Surface(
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
                            minLines = 7, maxLines = 12,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            TextButton(onClick = { promptDraft = AiPromptDefaults.DEFAULT_PROMPT }) {
                                Text("恢复默认")
                            }
                            OutlinedButton(onClick = { promptDraft = aiPrompt; editingPrompt = false }) { Text("取消") }
                            Button(onClick = { editingPrompt = false; onSavePrompt(promptDraft) }) { Text("保存") }
                        }
                    }
                } else {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (aiPrompt == AiPromptDefaults.DEFAULT_PROMPT) "默认提示词 · 多角度估餐" else "自定义提示词",
                            style = MaterialTheme.typography.titleMedium)
                        Text("给 AI 发俯拍和侧面照，吃完再拍剩菜。复制最新估算框，回首页点「智能粘贴」。",
                            style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            if (!aiEnabled && !editingPrompt) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onCopyPrompt(aiPrompt) }, shape = RoundedCornerShape(14.dp)) {
                    Text("复制提示词", fontWeight = FontWeight.Bold)
                }
                FilledTonalButton(onClick = { promptDraft = aiPrompt; editingPrompt = !editingPrompt }, shape = RoundedCornerShape(14.dp)) {
                    Text("查看与编辑")
                }
            }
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
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("保存新餐系数")
            }
        }

        // ==================== 卡片四：每周提醒与 Markdown 数据备份 ====================
        SettingsCard(
            title = "每周提醒与 Markdown 数据备份",
            subtitle = "设置提醒、导入或导出日记",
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
                var choosing by remember { mutableStateOf(false) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { dow ->
                        FilterChip(
                            selected = preferences.reminderDayOfWeek == dow,
                            onClick = { onUpdatePreferences { it.copy(reminderDayOfWeek = dow) } },
                            label = { Text("周${"一二三四五六日"[dow - 1]}") },
                        )
                    }
                }
                TextButton({ choosing = true }) { Text("当地时间 ${preferences.reminderTime} ▾") }
                if (choosing) com.cpflogger.app.ui.sheets.MealClockTimePickerDialog("提醒时间", preferences.reminderTime, { choosing = false }) { value ->
                    choosing = false
                    onUpdatePreferences { it.copy(reminderTime = value) }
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
                        "自动跳过重复记录，冲突时可选择保留哪份。",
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
                "1.20" to "×1.20",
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
