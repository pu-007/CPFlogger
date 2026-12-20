package com.cpflogger.app.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import com.cpflogger.app.ui.components.TargetPreview
import com.cpflogger.app.ui.components.MacroAmounts
import com.cpflogger.app.ui.components.MealTimeButton
import com.cpflogger.app.ui.components.MeasurementFields
import com.cpflogger.app.ui.components.NumberField
import com.cpflogger.app.ui.components.RatioFields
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
    val cardioInvalid = cardioText.isNotBlank() && decimal(cardioText) == null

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
                Text("设置每日目标", style = MaterialTheme.typography.titleLarge)
                MeasurementFields(heightText, weightText,
                    { onDraftChange(draft.copy(heightText = it)) }, { onDraftChange(draft.copy(weightText = it)) })
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Gender.entries.forEach { g ->
                        FilterChip(selected = gender == g, onClick = { onDraftChange(draft.copy(gender = g)) },
                            label = { Text(g.label) }, modifier = Modifier.align(Alignment.CenterVertically))
                    }
                    NumberField(ageText, { onDraftChange(draft.copy(ageText = it)) }, "年龄 (岁)",
                        Modifier.width(124.dp), integer = true, error = age == null)
                }
                bmiPreview?.let { body ->
                    TextButton(onClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "bmi") }) {
                        Text("BMI ${body.bmi.display()} · ${body.bmiRangeLabel}  ›", style = MaterialTheme.typography.titleMedium)
                    }
                }
                HorizontalDivider()
                Text("目标与训练", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Phase.entries.forEach { p ->
                        FilterChip(selected = phase == p, onClick = { onDraftChange(draft.copy(phase = p)) },
                            label = { Text(p.label) }, modifier = Modifier.align(Alignment.CenterVertically))
                    }
                    val cutting = phase == Phase.CUTTING
                    NumberField(if (cutting) draft.deficitText else draft.surplusText,
                        { onDraftChange(if (cutting) draft.copy(deficitText = it) else draft.copy(surplusText = it)) },
                        if (cutting) "缺口 (%)" else "盈余 (%)", Modifier.width(124.dp),
                        error = if (cutting) deficit == null else surplus == null)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(selected = hasLifting, onClick = { onDraftChange(draft.copy(hasLifting = true)) },
                        label = { Text("每周力训 3–5 次") })
                    FilterChip(selected = !hasLifting, onClick = { onDraftChange(draft.copy(hasLifting = false)) },
                        label = { Text("平时不练") })
                }
                if (hasLifting) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TrainingLevel.entries.forEach { level ->
                            FilterChip(selected = trainingLevel == level,
                                onClick = { onDraftChange(draft.copy(trainingLevel = level)) }, label = { Text(level.label) })
                        }
                    }
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(cardioText, { onDraftChange(draft.copy(cardioText = it)) }, "每周预期 (kcal)",
                        Modifier.width(172.dp), error = cardioInvalid)
                    TextButton(onClick = { onOpenReference("好人松松/有氧/16-有氧热量消耗.md", CARDIO_TOOL_ANCHOR) },
                        modifier = Modifier.align(Alignment.CenterVertically)) { Text("估算有氧") }
                }
                Text("每周有氧预期推荐先填 0，有固定习惯再设置。额外运动在当天营养详情里记录。",style = MaterialTheme.typography.bodySmall)
                EnergyFormulaFields(draft.bmrMethod, draft.leanMassText,
                    { onDraftChange(draft.copy(bmrMethod = it)) }, { onDraftChange(draft.copy(leanMassText = it)) },
                    { onOpenReference("好人松松/计算依据/公式与口径对照.md", "formula-choice") })
                HorizontalDivider()
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(factorText, { onDraftChange(draft.copy(factorText = it)) }, "估餐系数",
                        Modifier.width(172.dp), error = factor == null)
                    TextButton(onClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "calorie-scope") },
                        modifier = Modifier.align(Alignment.CenterVertically)) { Text("系数怎么算？") }
                }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("1.00", "1.10", "1.20", "1.25").forEach { v ->
                        FilterChip(selected = factor?.compareTo(BigDecimal(v)) == 0,
                            onClick = { onDraftChange(draft.copy(factorText = v)) }, label = { Text("×$v") })
                    }
                }
                if (factor == null) Text("系数应大于 0，最高为 3。", color = MaterialTheme.colorScheme.error)
                else Text("按包装或称重记餐，可以选原值 ×1.00。", style = MaterialTheme.typography.bodyLarge)
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        when (val out = formulaOutcome) {
                            is FormulaOutcome.Success -> {
                                if (hasLifting) TargetPreview(out.restTarget, out.trainingTarget)
                                else TargetPreview(out.noLiftTarget)
                                Text("基础代谢 ${out.bmr.display(0)} kcal", style = MaterialTheme.typography.bodyLarge)
                                LowEnergyTargetNote(if (hasLifting) minOf(out.trainingTarget.kcal, out.restTarget.kcal) else out.noLiftTarget.kcal) {
                                    onOpenReference("好人松松/计算依据/公式与口径对照.md", "low-energy")
                                }
                                Text("日均有氧 ${out.dailyCardio.display(0)} kcal" + if (hasLifting) " · 力训日额外 ${out.liftingBurn.display(0)} kcal" else "",
                                    style = MaterialTheme.typography.bodyMedium)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    TextButton(
                                        onClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "bmr-tdee") },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    ) { Text("查看计算过程", style = MaterialTheme.typography.titleSmall) }
                                }
                            }
                            is FormulaOutcome.QuotaConflict -> {
                                Text(out.message, color = LocalCpfColors.current.gentleError)
                            }
                            null -> {
                                Text("请检查身体资料和目标比例。")
                            }
                        }
                    }
                }
            }

            val canSave = !cardioInvalid && formulaOutcome is FormulaOutcome.Success && heightCm != null && weightKg != null && age != null && factor != null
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
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LocalCpfColors.current.quickSetupRed,
                    contentColor = LocalCpfColors.current.onQuickSetupRed,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp),
            ) {
                Text("保存并启用目标", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MealInputBottomSheet(
    boundary: LocalTime,
    initialSlot: MealSlot?,
    estimate: ((String, LocalTime, BigDecimal, MealSlot?) -> Unit)? = null,
    day: Day,
    initialText: String,
    editingMeal: Meal?,
    clipboardReader: () -> String,
    aiPrompt: String,
    onCopyPrompt: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (Meal) -> Unit,
) {
    val isHistory = day.date != java.time.LocalDateTime.now().dietDate(boundary)
    var text by rememberSaveable { mutableStateOf(initialText) }
    var selectedTime by rememberSaveable {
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

    val diagnosis = remember(text, aiPrompt) {
        if (isMealPrompt(text, aiPrompt)) {
            ParseMealResult.NeedsCorrection(text, CorrectionReason.EMPTY_OR_UNRELATED, "请粘贴 AI 回复里的估算框。")
        } else diagnoseMealInput(text)
    }
    val effectiveFactor = if (exactMode) BigDecimal.ONE else decimal(customFactorText)?.takeIf { it.signum() > 0 }
    val dateLabel = day.date.withWeekday()
    val suggested = day.date.actualDay(selectedTime, boundary)
    var actual by rememberSaveable(suggested) { mutableStateOf(suggested) }
    var selectedSlot by rememberSaveable { mutableStateOf(initialSlot) }
    val slot = selectedSlot ?: MealSlot.suggest(selectedTime)
    var details by rememberSaveable { mutableStateOf(false) }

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
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(when {
                    editingMeal != null -> "编辑这顿饭"
                    initialSlot != null -> "补记${slot.label}"
                    isHistory -> "补记 $dateLabel"
                    else -> "记一顿饭"
                }, style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.CenterVertically))
                if (editingMeal == null) MealTimeButton(selectedTime) { showClockPicker = true }
            }
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                label = { Text(if (estimate != null) "描述这顿饭，或输入三项克数" else "碳水 / 蛋白质 / 脂肪（克）") },
                placeholder = { Text("60/30/10 #牛肉饭") },
                shape = RoundedCornerShape(14.dp), minLines = 2, maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
            if (editingMeal == null && diagnosis is ParseMealResult.Success) {
                TextButton({ details = !details }) { Text("${slot.label} · 实际 ${actual.withWeekday()} ▾") }
                if (details) {
                    Options(MealSlot.entries, slot, { it.label }) { selectedSlot = it }
                    Text("归属日 $dateLabel · 实际日期可单独调整", style = MaterialTheme.typography.bodySmall)
                    Options(listOf(day.date, day.date.plusDays(1)), actual, { it.withWeekday() }) { actual = it }
                }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { text += "/" }) { Text("／", style = MaterialTheme.typography.titleMedium) }
                TextButton(onClick = { text += if (text.endsWith(" ")) "#" else " #" }) { Text("# 菜名") }
                TextButton(enabled = '|' !in text && '｜' !in text, onClick = {
                    text += " | 膳食纤维评分:未知 盐评分:未知 氨基酸评分:未知"
                }) { Text("＋评分") }
                TextButton(onClick = {
                    val clip = clipboardReader()
                    if (clip.isNotBlank()) text = mealInputText(clip, aiPrompt)
                }) { Text("粘贴") }
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                NumberField(if (exactMode) "1.00" else customFactorText, { customFactorText = it }, "本餐系数",
                    modifier = Modifier.width(144.dp), error = effectiveFactor == null,
                    enabled = !exactMode)
                Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("按原值", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = exactMode, onCheckedChange = { exactMode = it })
                }
            }
            when {
                text.isBlank() && estimate != null -> Text("例如，两个鸡蛋、一杯牛奶和一根香蕉")
                text.isBlank() && editingMeal == null -> TextButton(onClick = onCopyPrompt) { Text("复制 AI 估餐提示词") }
                diagnosis is ParseMealResult.NeedsCorrection && estimate != null && !isMealPrompt(text,aiPrompt) && diagnosis.reason != CorrectionReason.INVALID_SCORE -> Button({
                    val description = selectedSlot?.let { "${it.label}：$text" } ?: text
                    estimate(description, selectedTime, requireNotNull(effectiveFactor), selectedSlot)
                },Modifier.fillMaxWidth(),enabled = effectiveFactor != null) { Text("✨ 估算并预览") }
                diagnosis is ParseMealResult.NeedsCorrection -> Text(diagnosis.message,
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.tertiary)
                effectiveFactor == null -> Text("系数要大于 0", color = MaterialTheme.colorScheme.error)
                diagnosis is ParseMealResult.Success -> {
                    val adjusted = diagnosis.raw.scale(effectiveFactor)
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("计入 ${adjusted.kcal.display(0)} kcal", style = MaterialTheme.typography.titleMedium)
                                Text("供能比 ${adjusted.ratio}", style = MaterialTheme.typography.bodyLarge)
                            }
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                NUTRIENT_LABELS.forEachIndexed { i, name ->
                                    Text("$name ${adjusted.grams[i].display()} g", style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                            if (diagnosis.extras.scores.isNotEmpty()) ScoreRow(diagnosis.extras.scores)
                            com.cpflogger.app.ui.components.SourcePanel(diagnosis.extras.sources)
                            diagnosis.extras.vitaminHints?.takeIf { it.isNotEmpty() }?.let { VitaminHintRow(it) }
                        }
                    }
                }
            }

            if (editingMeal?.libraryId != null) {
                Text("改菜名或营养会解除关联，不影响其他餐。")
                TextButton({ onSave(editingMeal.editContent(editingMeal.content())) }) { Text("只解除这餐的关联") }
            }
            val canSave = diagnosis is ParseMealResult.Success && effectiveFactor != null
            if (canSave || estimate == null) Button(
                enabled = canSave,
                onClick = {
                    val ok = diagnosis as ParseMealResult.Success
                    val meal = if (editingMeal != null) {
                        val content = Parsed(ok.raw,ok.note,ok.extras)
                        val base = if (editingMeal.toEditableInput() == content.input()) editingMeal else editingMeal.editContent(content)
                        base.copy(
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
                            slot = slot, actualDate = actual.takeUnless { it == day.date },
                            time = selectedTime,
                            factor = effectiveFactor!!,
                            isExactWeight = exactMode,
                            extras = ok.extras,
                        )
                    }
                    onSave(meal)
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text(if (editingMeal == null) "记下来" else "保存修改", fontWeight = FontWeight.Bold)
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
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    var useKeyboardInput by rememberSaveable { mutableStateOf(config.screenHeightDp < 620 || config.fontScale > 1.4f) }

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
                    Text(if (useKeyboardInput) "用表盘" else "用键盘")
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
            ) { Text("确定") }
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
    val percentages = day.target?.let { shares(it.manualShares?.grams ?: it.quotas.energy) } ?: listOf(50,30,20)
    var ratioC by rememberSaveable { mutableStateOf(percentages[0].toString()) }
    var ratioP by rememberSaveable { mutableStateOf(percentages[1].toString()) }
    var ratioF by rememberSaveable { mutableStateOf(percentages[2].toString()) }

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
        } else if (cVal != null && pVal != null && fVal != null && (cVal + pVal + fVal).compareTo(100.toBigDecimal()) == 0) {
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

            NumberField(kcalText, { kcalText = it }, "当日目标 (kcal)", Modifier.fillMaxWidth(), error = kcal == null)

            if (activePlan != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilterChip(
                        selected = useFormulaSplit,
                        onClick = { useFormulaSplit = true },
                        label = { Text("固定脂肪") },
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
                        val recommended = shares(recTarget.manualShares?.grams ?: recTarget.quotas.energy)
                        ratioC = recommended[0].toString()
                        ratioP = recommended[1].toString()
                        ratioF = recommended[2].toString()
                    }
                ) {
                    Text("↺ 恢复计划推荐值（${recTarget.kcal.display(0)} kcal）")
                }
            }

            if (!useFormulaSplit) {
                RatioFields(ratioC, ratioP, ratioF, { ratioC = it }, { ratioP = it }, { ratioF = it })
            }

            computedResult?.fold(
                onSuccess = { t ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("供能比 ${t.ratioDisplay}", style = MaterialTheme.typography.titleMedium)
                            MacroAmounts(t.quotas)
                        }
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
                "今天及以后的「$pLabel · $dtLabel」使用此目标。"
            } else {
                "仅更新 $dateLabel 的目标。"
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
        Triple("1.20", "× 1.20 · 上调 20%", "想给外卖、食堂和家常炒菜拍照估算留点余量时可选"),
        Triple("1.25", "× 1.25 · 对齐松松原表余量", "如果每餐都乘 1.25，全天目标完成度与把原预算乘 0.8 相同"),
        Triple("1.10", "× 1.10 · 轻微上调 10%", "平时吃得比较干净、少油少酱汁"),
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
                text = "新系数从下一餐开始使用。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                enabled = factor != null,
                onClick = { factor?.let(onConfirm) },
                shape = RoundedCornerShape(14.dp),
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
                .verticalScroll(rememberScrollState())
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
                "尽量在相近时间称重，方便比较。"
            }
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            MeasurementFields(heightText, weightText, { heightText = it }, { weightText = it })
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
                shape = RoundedCornerShape(14.dp),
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
                Text("选择要使用的记录，另一份会另存为备份。")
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
