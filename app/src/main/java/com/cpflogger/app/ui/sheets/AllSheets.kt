package com.cpflogger.app.ui.sheets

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cpflogger.app.data.ImportConflictItem
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import com.cpflogger.app.ui.components.ScoreRow
import com.cpflogger.app.ui.components.VitaminHintRow
import com.cpflogger.app.ui.components.EnergyFormulaFields
import com.cpflogger.app.ui.components.LowEnergyTargetNote
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class SetupDraft(
    val heightText: String,
    val weightText: String,
    val gender: Gender,
    val ageText: String,
    val phase: Phase,
    val hasLifting: Boolean,
    val trainingLevel: TrainingLevel,
    val cardioText: String,
    val factorText: String,
    val deficitText: String = "20",
    val surplusText: String = "5",
    val bmrMethod: BmrMethod = BmrMethod.MIFFLIN_ST_JEOR,
    val leanMassText: String = "",
) : java.io.Serializable {
    companion object {
        fun from(existingPlan: PlanEntry?, existingBody: BodyProfile?) = SetupDraft(
            heightText = (existingBody?.heightCm ?: existingPlan?.heightCm ?: BigDecimal("170")).display(),
            weightText = (existingBody?.weightKg ?: existingPlan?.weightKg ?: BigDecimal("68.0")).display(),
            gender = existingPlan?.gender ?: Gender.MALE,
            ageText = (existingPlan?.age ?: 26).toString(),
            phase = existingPlan?.phase ?: Phase.CUTTING,
            hasLifting = existingPlan?.hasLifting ?: true,
            trainingLevel = existingPlan?.trainingLevel ?: TrainingLevel.INTERMEDIATE,
            cardioText = (existingPlan?.weeklyCardioKcal ?: BigDecimal.ZERO).display(0),
            factorText = (existingPlan?.factorFor() ?: BigDecimal("1.20")).display(2),
            deficitText = (existingPlan?.cuttingDeficitPercent ?: BigDecimal("20")).display(),
            surplusText = (existingPlan?.bulkingSurplusPercent ?: BigDecimal("5")).display(),
            bmrMethod = existingPlan?.bmrMethod ?: BmrMethod.MIFFLIN_ST_JEOR,
            leanMassText = existingPlan?.leanMassKg?.display().orEmpty(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickSetupBottomSheet(
    existingPlan: PlanEntry?,
    draft: SetupDraft,
    onDraftChange: (SetupDraft) -> Unit,
    onDismiss: () -> Unit,
    onOpenReference: (path: String, anchor: String?) -> Unit,
    onSavePlan: (PlanEntry) -> Unit,
) {
    val (heightText, weightText, gender, ageText, phase, hasLifting, trainingLevel, cardioText, factorText) = draft

    val heightCm = decimal(heightText)?.takeIf { it > BigDecimal("80") && it < BigDecimal("250") }
    val weightKg = decimal(weightText)?.takeIf { it > BigDecimal("25") && it < BigDecimal("300") }
    val age = ageText.trim().toIntOrNull()?.takeIf { it in 10..100 }
    val cardio = decimal(cardioText)?.coerceAtLeast(BigDecimal.ZERO) ?: BigDecimal.ZERO
    val factor = decimal(factorText)?.takeIf { it > BigDecimal.ZERO && it <= BigDecimal("3") }
    val deficit = decimal(draft.deficitText)?.takeIf { it >= BigDecimal.ZERO && it < BigDecimal("100") }
    val surplus = decimal(draft.surplusText)?.takeIf { it >= BigDecimal.ZERO }
    var advanced by rememberSaveable { mutableStateOf(false) }

    val bmiPreview = remember(heightCm, weightKg) {
        if (heightCm != null && weightKg != null) BodyProfile(heightCm, weightKg, LocalDate.now()) else null
    }
    val formulaOutcome = remember(gender, age, heightCm, weightKg, phase, hasLifting, trainingLevel, cardio, deficit, surplus, draft.bmrMethod, draft.leanMassText) {
        if (age != null && heightCm != null && weightKg != null && deficit != null && surplus != null) {
            SongSongFormulaEngine.calculate(
                gender = gender,
                age = age,
                heightCm = heightCm,
                weightKg = weightKg,
                phase = phase,
                hasLifting = hasLifting,
                trainingLevel = trainingLevel,
                weeklyCardioKcal = cardio,
                cuttingDeficitPercent = deficit,
                bulkingSurplusPercent = surplus,
                bmrMethod = draft.bmrMethod,
                leanMassKg = decimal(draft.leanMassText),
            )
        } else null
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "设置每日目标",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "填好身体资料，按基础代谢和活动消耗估算每日目标。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { onDraftChange(draft.copy(heightText = it)) },
                    label = { Text("身高 (cm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { onDraftChange(draft.copy(weightText = it)) },
                    label = { Text("体重 (kg)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (bmiPreview != null) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "当前 BMI ${bmiPreview.bmi.display()} · ${bmiPreview.bmiRangeLabel}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "bmi") },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) { Text("BMI怎么看？↗", style = MaterialTheme.typography.labelMedium) }
                }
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
                            onClick = { onDraftChange(draft.copy(gender = g)) },
                            label = { Text(g.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = ageText,
                    onValueChange = { onDraftChange(draft.copy(ageText = it)) },
                    label = { Text("年龄 (岁)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            Text("当前阶段与训练习惯", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Phase.entries.forEach { p ->
                    FilterChip(
                        selected = phase == p,
                        onClick = { onDraftChange(draft.copy(phase = p)) },
                        label = { Text(p.label) },
                    )
                }
                FilterChip(
                    selected = hasLifting,
                    onClick = { onDraftChange(draft.copy(hasLifting = true)) },
                    label = { Text("每周力训 3–5 次") },
                )
                FilterChip(
                    selected = !hasLifting,
                    onClick = { onDraftChange(draft.copy(hasLifting = false)) },
                    label = { Text("平时不练") },
                )
            }

            if (hasLifting) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TrainingLevel.entries.forEach { lv ->
                        FilterChip(
                            selected = trainingLevel == lv,
                            onClick = { onDraftChange(draft.copy(trainingLevel = lv)) },
                            label = { Text("${lv.label} (+${SongSongFormulaEngine.liftingBurnKcal(gender, lv).display(0)}kcal)") },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = if (phase == Phase.CUTTING) draft.deficitText else draft.surplusText,
                onValueChange = { onDraftChange(if (phase == Phase.CUTTING) draft.copy(deficitText = it) else draft.copy(surplusText = it)) },
                label = { Text(if (phase == Phase.CUTTING) "每日热量缺口 (%)" else "每日热量盈余 (%)") },
                supportingText = { Text(if (phase == Phase.CUTTING) "默认 20%，相对于估计维持消耗" else "默认 5%，相对于估计维持消耗") },
                isError = if (phase == Phase.CUTTING) deficit == null else surplus == null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            EnergyFormulaFields(draft.bmrMethod, draft.leanMassText,
                { onDraftChange(draft.copy(bmrMethod = it)) }, { onDraftChange(draft.copy(leanMassText = it)) },
                { onOpenReference("好人松松/计算依据/公式与口径对照.md", "formula-choice") })
            TextButton(onClick = { advanced = !advanced }) { Text(if (advanced) "收起有氧与估餐设置" else "有氧与估餐设置") }
            if (advanced) {

            // Cardio input + Direct jump to Sheet 16 Cardio Table + Weight-aware scientific guidance!
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = cardioText,
                            onValueChange = { onDraftChange(draft.copy(cardioText = it)) },
                            label = { Text("每周有氧 (kcal/周)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = { onOpenReference("好人松松/有氧/16-有氧热量消耗.md", CARDIO_TOOL_ANCHOR) },
                            shape = CircleShape,
                        ) {
                            Text("有氧预估工具")
                        }
                    }
                    Text(
                        text = SongSongKnowledgeBase.cardioGuidanceFor(phase, weightKg),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = factorText,
                    onValueChange = { onDraftChange(draft.copy(factorText = it)) },
                    label = { Text("AI 防少算修正系数") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "calorie-scope") }
                ) { Text("为什么乘系数？↗", style = MaterialTheme.typography.labelMedium) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("1.00" to "原值 ×1.00", "1.10" to "微调 ×1.10", "1.20" to "推荐 ×1.20", "1.25" to "套表 ×1.25").forEach { (v, lbl) ->
                    AssistChip(
                        onClick = { onDraftChange(draft.copy(factorText = v)) },
                        label = { Text(lbl) },
                    )
                }
            }
            Text(
                text = "想给估餐留余量时可以上调，称重或包装数据可按原值。系数只影响新记的餐。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            }
            // Live Formula Preview Box
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (val out = formulaOutcome) {
                        is FormulaOutcome.Success -> {
                            Text(
                                text = "每日目标预览",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            if (hasLifting) {
                                val t = out.trainingTarget
                                val r = out.restTarget
                                Text(
                                    text = "力训日 ${t.kcal.display(0)} kcal · 休息日 ${r.kcal.display(0)} kcal",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            } else {
                                val d = out.noLiftTarget
                                Text(
                                    text = "每日 ${d.kcal.display(0)} kcal",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Text("基础代谢 ${out.bmr.display(0)} kcal，目标已包含设置的缺口或盈余。",
                                style = MaterialTheme.typography.bodyMedium)
                            LowEnergyTargetNote(if (hasLifting) minOf(out.trainingTarget.kcal, out.restTarget.kcal) else out.noLiftTarget.kcal) {
                                onOpenReference("好人松松/计算依据/公式与口径对照.md", "reading-notes")
                            }
                            Text("每周有氧预估均摊到每天，周末可复盘并调整下周。本周已保存目标保持原样。",
                                style = MaterialTheme.typography.bodyMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(
                                    onClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "bmr-tdee") },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                ) { Text("📐 看 BMR/配额公式 ↗", style = MaterialTheme.typography.labelMedium) }
                            }
                        }
                        is FormulaOutcome.QuotaConflict -> {
                            Text(out.message, color = LocalCpfColors.current.gentleError)
                        }
                        null -> {
                            Text("请填好合理的身高、体重与年龄以实时预览推荐配额。")
                        }
                    }
                }
            }
            }

            val canSave = formulaOutcome is FormulaOutcome.Success && heightCm != null && weightKg != null && age != null && factor != null
            Button(
                enabled = canSave,
                onClick = {
                    val out = formulaOutcome as FormulaOutcome.Success
                    val plan = PlanEntry(
                        effectiveDate = LocalDate.now(),
                        gender = gender,
                        age = age!!,
                        heightCm = heightCm!!,
                        weightKg = weightKg!!,
                        phase = phase,
                        hasLifting = hasLifting,
                        trainingLevel = trainingLevel,
                        weeklyCardioKcal = cardio,
                        weeklyCardioMinutes = existingPlan?.weeklyCardioMinutes?.takeIf { cardio.compareTo(existingPlan.weeklyCardioKcal) == 0 },
                        targetMode = TargetMode.FORMULA_RECOMMENDED,
                        cuttingFactor = if (phase == Phase.CUTTING) factor!! else (existingPlan?.cuttingFactor ?: BigDecimal("1.20")),
                        bulkingFactor = if (phase == Phase.BULKING) factor!! else (existingPlan?.bulkingFactor ?: BigDecimal("1.20")),
                        cuttingDeficitPercent = deficit!!,
                        bulkingSurplusPercent = surplus!!,
                        cuttingFactorConfirmed = phase == Phase.CUTTING || (existingPlan?.cuttingFactorConfirmed == true),
                        bulkingFactorConfirmed = phase == Phase.BULKING || (existingPlan?.bulkingFactorConfirmed == true),
                        trainingTarget = out.trainingTarget,
                        restTarget = out.restTarget,
                        noLiftTarget = out.noLiftTarget,
                        bmrMethod = draft.bmrMethod,
                        leanMassKg = decimal(draft.leanMassText),
                    )
                    onSavePlan(plan)
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = LocalCpfColors.current.quickSetupRed,
                    contentColor = LocalCpfColors.current.onQuickSetupRed,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            ) {
                Text("一键保存并启用这套方案", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MealInputBottomSheet(
    day: Day,
    initialText: String,
    editingMeal: Meal?,
    clipboardReader: () -> String,
    onCopyPrompt: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (Meal) -> Unit,
) {
    val isHistory = day.date != LocalDate.now()
    var text by rememberSaveable { mutableStateOf(initialText) }
    var selectedTime by remember {
        mutableStateOf(
            editingMeal?.time
                ?: if (isHistory) LocalTime.of(12, 0) else LocalTime.now().withSecond(0).withNano(0)
        )
    }
    var showClockPicker by remember { mutableStateOf(false) }
    var exactMode by rememberSaveable {
        mutableStateOf(editingMeal?.isExactWeight ?: false)
    }
    var customFactorText by rememberSaveable {
        mutableStateOf((editingMeal?.factor ?: day.factor).display(2))
    }

    val diagnosis = remember(text) { diagnoseMealInput(text) }
    val effectiveFactor = if (exactMode) BigDecimal.ONE else decimal(customFactorText)?.takeIf { it.signum() > 0 }
    val dateLabel = remember(day.date) { day.date.format(DateTimeFormatter.ofPattern("M月d日")) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when {
                        editingMeal != null -> "编辑这顿饭"
                        isHistory -> "补记 $dateLabel 的一餐"
                        else -> "记一顿饭"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                FilledTonalButton(
                    onClick = { showClockPicker = true },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = if (isHistory && editingMeal == null) "🕒 选时间 $selectedTime ▾" else "🕒 $selectedTime ▾",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = { Text("例：60/30/10 #牛肉饭 | 膳食纤维评分:1 盐评分:4 氨基酸评分:3") },
                modifier = Modifier.fillMaxWidth(),
            )

            // Quick symbol bar including micronutrient template insert!
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AssistChip(
                    onClick = { text += "/" },
                    label = { Text(" / ") },
                )
                AssistChip(
                    onClick = { text += if (text.endsWith(" ")) "#" else " #" },
                    label = { Text(" #菜名 ") },
                )
                AssistChip(
                    onClick = {
                        if (!text.contains("|")) {
                            text += " | 膳食纤维评分: 盐评分: 氨基酸评分:"
                        }
                    },
                    label = { Text("＋ 三项评分") },
                )
                AssistChip(
                    onClick = {
                        val clip = clipboardReader()
                        if (clip.isNotBlank()) text = clip
                    },
                    label = { Text("📋 粘贴剪贴板") },
                )
                FilterChip(
                    selected = exactMode,
                    onClick = { exactMode = !exactMode },
                    label = { Text("已是准数，不乘系数 ×1.00") },
                )
            }
            if (!exactMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customFactorText,
                        onValueChange = { customFactorText = it },
                        label = { Text("本餐估算修正系数") },
                        singleLine = true,
                        modifier = Modifier.width(160.dp),
                    )
                    Text(
                        text = "默认跟随当前阶段 ×${day.factor.display(2)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Live conversion preview or gentle correction tip!
            Surface(
                color = if (diagnosis is ParseMealResult.Success) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (diagnosis) {
                        is ParseMealResult.Success -> {
                            val f = effectiveFactor ?: BigDecimal.ONE
                            val previewText = if (exactMode || f.compareTo(BigDecimal.ONE) == 0) {
                                "按原值 ×1.00 计入 ${diagnosis.raw.kcal.display(0)} kcal · 供能比 ${diagnosis.raw.ratio}"
                            } else {
                                "原始 ${diagnosis.raw.kcal.display(0)} kcal  →  按 ×${f.display(2)} 计入 ${(diagnosis.raw.kcal * f).display(0)} kcal · 供能比 ${diagnosis.raw.ratio}"
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = previewText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                if (diagnosis.extras.scores.isNotEmpty()) {
                                    ScoreRow(diagnosis.extras.scores)
                                }
                                diagnosis.extras.vitaminHints?.let { VitaminHintRow(it) }
                            }
                        }
                        is ParseMealResult.NeedsCorrection -> {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = diagnosis.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (text.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else LocalCpfColors.current.gentleError,
                                )
                                if (diagnosis.reason == CorrectionReason.EMPTY_OR_UNRELATED) {
                                    TextButton(onClick = onCopyPrompt) {
                                        Text("📋 复制 AI 估餐提示词")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val canSave = diagnosis is ParseMealResult.Success && effectiveFactor != null
            Button(
                enabled = canSave,
                onClick = {
                    val ok = diagnosis as ParseMealResult.Success
                    val meal = if (editingMeal != null) {
                        editingMeal.copy(
                            raw = ok.raw,
                            note = ok.note,
                            time = selectedTime,
                            factor = effectiveFactor!!,
                            isExactWeight = exactMode,
                            extras = ok.extras,
                        )
                    } else {
                        Meal(
                            raw = ok.raw,
                            note = ok.note,
                            time = selectedTime,
                            factor = effectiveFactor!!,
                            isExactWeight = exactMode,
                            extras = ok.extras,
                        )
                    }
                    onSave(meal)
                },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("记下来", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showClockPicker) {
        MealClockTimePickerDialog(
            title = "选择用餐时间",
            initialTime = selectedTime,
            onDismiss = { showClockPicker = false },
            onConfirm = { picked ->
                selectedTime = picked
                showClockPicker = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealClockTimePickerDialog(
    title: String,
    initialTime: LocalTime,
    onDismiss: () -> Unit,
    onConfirm: (LocalTime) -> Unit,
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialTime.hour,
        initialMinute = initialTime.minute,
        is24Hour = true,
    )
    var useKeyboardInput by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { useKeyboardInput = !useKeyboardInput }) {
                    Text(if (useKeyboardInput) "🕐 时钟表盘" else "⌨️ 键盘输入")
                }
            }
        },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (useKeyboardInput) {
                    TimeInput(state = pickerState)
                } else {
                    TimePicker(state = pickerState)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(LocalTime.of(pickerState.hour, pickerState.minute)) }
            ) { Text("确定时间") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
fun QuickRenameMealDialog(
    meal: Meal,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var nameText by rememberSaveable(meal.id.toString()) { mutableStateOf(meal.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改餐次名称 / 备注") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${meal.time} · ${meal.adjusted.kcal.display(0)} kcal（${meal.adjusted.displaySlash()} g）",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = nameText,
                    onValueChange = { nameText = it },
                    label = { Text("菜名或备注（支持语音输入）") },
                    placeholder = { Text("如：黄焖鸡去皮 + 半盒米饭") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(nameText.trim()) }) { Text("保存名称") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDayTargetSheet(
    day: Day,
    activePlan: PlanEntry?,
    onDismiss: () -> Unit,
    onSaveTarget: (Target) -> Unit,
) {
    val isToday = day.date == LocalDate.now()
    val dateLabel = remember(day.date) { day.date.format(DateTimeFormatter.ofPattern("M月d日")) }
    var kcalText by rememberSaveable { mutableStateOf(day.target?.kcal?.display(0) ?: "2000") }
    var useFormulaSplit by rememberSaveable {
        mutableStateOf(day.target?.mode == TargetMode.FORMULA_RECOMMENDED && activePlan != null)
    }
    var ratioC by rememberSaveable { mutableStateOf(day.target?.manualShares?.carbs?.display() ?: "5") }
    var ratioP by rememberSaveable { mutableStateOf(day.target?.manualShares?.protein?.display() ?: "3") }
    var ratioF by rememberSaveable { mutableStateOf(day.target?.manualShares?.fat?.display() ?: "2") }

    val kcal = decimal(kcalText)?.takeIf { it.signum() > 0 }
    val cVal = decimal(ratioC)
    val pVal = decimal(ratioP)
    val fVal = decimal(ratioF)

    val computedResult: Result<Target>? = remember(kcal, useFormulaSplit, cVal, pVal, fVal, activePlan, day.dayType) {
        if (kcal == null) null
        else if (useFormulaSplit && activePlan != null) {
            val dt = day.dayType ?: activePlan.defaultDayType
            val trainKcal = if (dt == DayType.TRAINING) kcal else activePlan.trainingTarget.kcal
            val restKcal = if (dt == DayType.REST) kcal else activePlan.restTarget.kcal
            SongSongFormulaEngine.splitDayQuotas(
                phase = day.phase ?: activePlan.phase,
                gender = activePlan.gender,
                weightKg = activePlan.weightKg,
                hasLifting = activePlan.hasLifting,
                trainingKcal = trainKcal,
                restKcal = restKcal,
                noLiftKcal = kcal,
            ).map { (trainT, restT, noLiftT) ->
                when (dt) {
                    DayType.REST -> restT
                    DayType.NO_LIFT_DAILY -> noLiftT
                    DayType.TRAINING -> trainT
                }
            }
        } else if (cVal != null && pVal != null && fVal != null && (cVal + pVal + fVal).signum() > 0) {
            Result.success(Target.fromRatio(kcal, Macros(cVal, pVal, fVal), TargetMode.MANUAL_RATIO))
        } else null
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (isToday) "调整今日热量与配额" else "调整 $dateLabel 的热量与配额",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = kcalText,
                onValueChange = { kcalText = it },
                label = { Text("当日目标热量 (kcal)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            if (activePlan != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = useFormulaSplit,
                        onClick = { useFormulaSplit = true },
                        label = { Text("按松松方案固定脂肪分配") },
                    )
                    FilterChip(
                        selected = !useFormulaSplit,
                        onClick = { useFormulaSplit = false },
                        label = { Text("手填供能比") },
                    )
                }
                val dt = day.dayType ?: activePlan.defaultDayType
                val recTarget = activePlan.targetFor(dt)
                TextButton(
                    onClick = {
                        kcalText = recTarget.kcal.display(0)
                        useFormulaSplit = recTarget.mode == TargetMode.FORMULA_RECOMMENDED
                    }
                ) {
                    Text("↺ 恢复计划推荐值（${recTarget.kcal.display(0)} kcal）")
                }
            }

            if (!useFormulaSplit) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(ratioC, { ratioC = it }, label = { Text("碳水比") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(ratioP, { ratioP = it }, label = { Text("蛋白比") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(ratioF, { ratioF = it }, label = { Text("脂肪比") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }

            computedResult?.fold(
                onSuccess = { t ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = "换算配额：碳水 ${t.quotas.carbs.display()}g · 蛋白质 ${t.quotas.protein.display()}g · 脂肪 ${t.quotas.fat.display()}g（供能比 ${t.ratioDisplay}）",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                },
                onFailure = { err ->
                    Text(
                        text = err.message ?: "目标热量过低",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalCpfColors.current.gentleError,
                    )
                },
            )

            // Explicit Impact Boundary Explanation (Spec D3)
            val scopeNote = if (isToday) {
                val pLabel = (day.phase ?: activePlan?.phase)?.label ?: "当前"
                val dtLabel = (day.dayType ?: activePlan?.defaultDayType)?.label ?: "日型"
                "💡 保存后会更新今天，并作为今后「$pLabel · $dtLabel」的默认目标；以前的记录和其他日型目标保持不变。"
            } else {
                "💡 只会修改 $dateLabel 这一天的记录，不会改动你现在的默认目标。"
            }
            Text(
                text = scopeNote,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("取消")
                }
                Button(
                    enabled = computedResult?.isSuccess == true,
                    onClick = { computedResult?.getOrNull()?.let(onSaveTarget) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保存目标")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FirstPhaseCoefficientSheet(
    phase: Phase,
    currentFactor: BigDecimal,
    onDismiss: () -> Unit,
    onConfirm: (BigDecimal) -> Unit,
) {
    var selectedText by rememberSaveable { mutableStateOf(currentFactor.display(2)) }
    val factor = decimal(selectedText)?.takeIf { it.signum() > 0 }

    val presets = listOf(
        Triple("1.20", "× 1.20 · 上调 %20", "想给外卖、食堂和家常炒菜拍照估算留点余量时可选"),
        Triple("1.25", "× 1.25 · 对齐松松原表余量", "如果每餐都乘 1.25，全天目标完成度与把原预算乘 0.8 相同"),
        Triple("1.10", "× 1.10 · 轻微上调 %10", "平时吃得比较干净、少油少酱汁"),
        Triple("1.00", "× 1.00 · 不做修正", "AI 估多少就记多少，完全按原值算"),
    )

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "顺手选一下「${phase.label}期 · AI 估餐修正系数」",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "拍照片让 AI 估饭菜时，碗底的油和份量常会少算一点。CPF 可以在记餐后自动帮你乘个系数留出余量（自己上秤的食物随时能点「按原值」跳过）：",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            presets.forEach { (valStr, title, desc) ->
                val isSelected = selectedText == valStr
                Surface(
                    onClick = { selectedText = valStr },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            OutlinedTextField(
                value = selectedText,
                onValueChange = { selectedText = it },
                label = { Text("或者自填任意正数系数") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "💡 只会影响今后新记的餐，以前已入账的餐次保留原来的系数。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                enabled = factor != null,
                onClick = { factor?.let(onConfirm) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("就用这个（以后随时能在设置里改）", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecordMeasurementSheet(
    latestMeasurement: MeasurementEntry?,
    fallbackBody: BodyProfile?,
    onDismiss: () -> Unit,
    onSave: (BigDecimal, BigDecimal) -> Unit,
) {
    var weightText by rememberSaveable {
        mutableStateOf((latestMeasurement?.weightKg ?: fallbackBody?.weightKg ?: BigDecimal("68.0")).display())
    }
    var heightText by rememberSaveable {
        mutableStateOf((latestMeasurement?.heightCm ?: fallbackBody?.heightCm ?: BigDecimal("170")).display())
    }
    val w = decimal(weightText)?.takeIf { it > BigDecimal("25") && it < BigDecimal("300") }
    val h = decimal(heightText)?.takeIf { it > BigDecimal("80") && it < BigDecimal("250") }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "记录最新体重与身高",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            val sub = if (latestMeasurement != null) {
                "上次记录：${latestMeasurement.date} · ${latestMeasurement.weightKg.display()} kg"
            } else {
                "每天体重受水分和食糜影响波动很大，一周早起空腹称一次最有参考价值。"
            }
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text("体重 (kg)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it },
                    label = { Text("身高 (cm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            if (w != null && h != null) {
                val p = BodyProfile(h, w, LocalDate.now())
                Text(
                    text = "对应 BMI ${p.bmi.display()} · ${p.bmiRangeLabel}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Button(
                enabled = w != null && h != null,
                onClick = { onSave(h!!, w!!) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("保存实测数据", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ImportConflictDialog(
    conflict: ImportConflictItem,
    totalRemaining: Int,
    onResolve: (useImported: Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = {},
        title = { Text("发现 ${conflict.date} 有两个不同版本（剩 $totalRemaining 项）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("比如你在手机和电脑上都改过同一天的笔记。挑一份作为主记录吧，没选中的那份也会帮你存成备份文件，一个字都不会丢。")
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("📱 当前手机里的版本", fontWeight = FontWeight.Bold)
                        Text("${conflict.localDay.meals.size} 餐 · ${conflict.localDay.total.kcal.display(0)} kcal")
                        Text("${conflict.localDay.dayType?.label ?: "日型未设"} · 目标 ${conflict.localDay.target?.kcal?.display(0) ?: "—"} kcal · 系数 ×${conflict.localDay.factor.display(2)}")
                        Text("备注：${conflict.localDay.note.trim().take(60).ifBlank { "（无）" }}")
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(10.dp)) {
                        Text("📂 新导入文件夹的版本", fontWeight = FontWeight.Bold)
                        Text("${conflict.importedDay.meals.size} 餐 · ${conflict.importedDay.total.kcal.display(0)} kcal")
                        Text("${conflict.importedDay.dayType?.label ?: "日型未设"} · 目标 ${conflict.importedDay.target?.kcal?.display(0) ?: "—"} kcal · 系数 ×${conflict.importedDay.factor.display(2)}")
                        Text("备注：${conflict.importedDay.note.trim().take(60).ifBlank { "（无）" }}")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onResolve(true) }) { Text("改用新导入的") }
        },
        dismissButton = {
            OutlinedButton(onClick = { onResolve(false) }) { Text("保留手机里的") }
        },
    )
}
