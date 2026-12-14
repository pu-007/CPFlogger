package com.cpflogger.app.ui.sheets

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyCardioReviewSheet(
    weekEnd: LocalDate,
    existing: WeeklyCardioReview?,
    plannedKcal: BigDecimal,
    nextPlan: PlanEntry?,
    onDismiss: () -> Unit,
    onSave: (WeeklyCardioReview) -> Unit,
) {
    val nextMonday = weekEnd.plusDays(1)
    val canPlan = nextMonday > LocalDate.now() && nextPlan != null
    var minutesText by rememberSaveable(weekEnd.toString()) { mutableStateOf(existing?.actualMinutes?.toString().orEmpty()) }
    var kcalText by rememberSaveable(weekEnd.toString()) { mutableStateOf(existing?.actualKcal?.display(0).orEmpty()) }
    var changeNext by rememberSaveable(weekEnd.toString()) { mutableStateOf(false) }
    var showActualKcal by rememberSaveable(weekEnd.toString()) { mutableStateOf(existing?.actualKcal != null) }
    var showExplanation by rememberSaveable(weekEnd.toString()) { mutableStateOf(false) }
    var nextMinutesText by rememberSaveable(weekEnd.toString()) { mutableStateOf((existing?.nextMinutes ?: nextPlan?.weeklyCardioMinutes)?.toString().orEmpty()) }
    var nextKcalText by rememberSaveable(weekEnd.toString()) { mutableStateOf((existing?.nextKcal ?: nextPlan?.weeklyCardioKcal)?.display(0).orEmpty()) }
    val minutes = minutesText.toIntOrNull()?.takeIf { it in 0..10080 }
    val kcal = if (kcalText.isBlank()) null else decimal(kcalText)?.takeIf { it.signum() >= 0 }
    val nextMinutes = if (nextMinutesText.isBlank()) null else nextMinutesText.toIntOrNull()?.takeIf { it in 0..10080 }
    val nextKcal = decimal(nextKcalText)?.takeIf { it.signum() >= 0 }
    val preview = if (canPlan && changeNext && nextKcal != null) {
        runCatching { nextPlan.withWeeklyCardio(nextKcal, nextMinutes, nextMonday) }
    } else null
    val valid = minutes != null && (kcalText.isBlank() || kcal != null) &&
        (!changeNext || (canPlan && nextKcal != null && (nextMinutesText.isBlank() || nextMinutes != null) && preview?.isSuccess == true))
    val dateFormat = DateTimeFormatter.ofPattern("M月d日")

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 24.dp)
                .navigationBarsPadding().padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("本周有氧复盘", style = MaterialTheme.typography.titleLarge)
            Text("${weekEnd.minusDays(6).format(dateFormat)}至${weekEnd.format(dateFormat)}", style = MaterialTheme.typography.bodyMedium)
            Text("这周一共做了多久有氧？", style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(value = minutesText, onValueChange = { minutesText = it }, label = { Text("实际有氧总时长（分钟）") },
                supportingText = { Text(if (minutesText.isNotEmpty() && minutes == null) "请填写 0 到 10080 分钟" else "这周没有做有氧就填 0") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = minutesText.isNotEmpty() && minutes == null, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { showActualKcal = !showActualKcal }) { Text(if (showActualKcal) "收起热量估计" else "补充热量估计（可选）") }
            if (showActualKcal || (kcalText.isNotBlank() && kcal == null)) OutlinedTextField(value = kcalText, onValueChange = { kcalText = it }, label = { Text("实际估计消耗（kcal）") },
                supportingText = { Text("可以参考运动记录") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                isError = kcalText.isNotEmpty() && kcal == null, modifier = Modifier.fillMaxWidth())
            else if (kcal != null) Text("已填热量估计 ${kcal.display(0)} kcal", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (canPlan) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("调整下周预估", modifier = Modifier.weight(1f).padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
                    Switch(checked = changeNext, onCheckedChange = { changeNext = it })
                }
                if (!changeNext && existing?.nextKcal != null) Text("已安排的下周计划继续生效，本次只保存实际记录。", style = MaterialTheme.typography.bodyMedium)
                if (changeNext) {
                    Text("从 ${nextMonday.format(dateFormat)}起生效。这里只更新后续默认计划，已保存的日记保持原样。", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(value = nextMinutesText, onValueChange = { nextMinutesText = it }, label = { Text("下周预计时长（分钟，可不填）") },
                        supportingText = { if (nextMinutesText.isNotEmpty() && nextMinutes == null) Text("请填写 0 到 10080 分钟") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true, isError = nextMinutesText.isNotEmpty() && nextMinutes == null, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = nextKcalText, onValueChange = { nextKcalText = it }, label = { Text("下周预计有氧总消耗（kcal）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, isError = nextKcal == null, modifier = Modifier.fillMaxWidth())
                    Text(if (nextPlan.targetMode == TargetMode.FORMULA_RECOMMENDED) "有氧按 7 天分摊后参与目标计算。"
                        else "你使用手动目标，有氧预估更新后，手动热量与配额保持不变。", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    preview?.getOrNull()?.let { plan ->
                        Text("下周${plan.defaultDayType.shortLabel}目标 ${plan.targetFor(plan.defaultDayType).kcal.display(0)} kcal", style = MaterialTheme.typography.bodyMedium)
                    }
                    preview?.exceptionOrNull()?.let { Text(it.message ?: "请检查下周计划", color = MaterialTheme.colorScheme.error) }
                }
            }
            TextButton(onClick = { showExplanation = !showExplanation }) { Text(if (showExplanation) "收起说明" else "ⓘ 复盘如何生效") }
            if (showExplanation) Text("复盘时的周预估为 ${(existing?.plannedKcal ?: plannedKcal).display(0)} kcal，各天按当时的预估分摊。实际记录用于回顾，不重算本周目标或缺口。时长不会直接换算成固定热量。历史周只能补记实际；下周计划从周一生效，已保存日记保持原样。本周尚未结束时可先记，周末再补齐。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(enabled = valid, onClick = {
                onSave(WeeklyCardioReview(existing?.plannedKcal ?: plannedKcal, minutes!!, kcal,
                    if (changeNext) nextMinutes else existing?.nextMinutes,
                    if (changeNext) nextKcal else null))
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("保存复盘") }
        }
    }
}
