package com.cpflogger.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import java.time.LocalTime

@Composable
internal fun Editor(kind: String, seed: String, day: Day, meal: Meal?, busy: Boolean, error: String,
                    dismiss: () -> Unit, saveMeal: (Meal) -> Unit, saveDay: ((Day) -> Day) -> Unit) {
    var text by rememberSaveable { mutableStateOf(when (kind) {
        "goal" -> day.target?.kcal?.toPlainString().orEmpty()
        "note" -> day.note
        "factor" -> day.factor.toPlainString()
        else -> seed
    }) }
    var shares by rememberSaveable { mutableStateOf(day.target?.shares?.input()?.replace('/', ':') ?: "5:3:2") }
    var time by rememberSaveable { mutableStateOf((meal?.time ?: nowTime()).toString()) }
    var multiplier by rememberSaveable { mutableStateOf((meal?.factor ?: day.factor).toPlainString()) }
    val parsed = remember(text, kind) { if (kind == "meal") parseMeal(text) else null }
    val target = remember(text, shares, kind) {
        val kcal = if (kind == "goal") decimal(text) else null
        val parts = shares.split(':', '：').map { decimal(it) }
        if (kcal != null && kcal.signum() > 0 && parts.size == 3 && parts.all { it != null } && parts.any { it?.signum() == 1 })
            Target(kcal, Macros(parts.filterNotNull())) else null
    }
    val hour = remember(time) { runCatching { LocalTime.parse(time).takeIf { time.length == 5 } }.getOrNull() }
    val factor = decimal(if (kind == "factor") text else multiplier)?.takeIf { it.signum() > 0 }
    val title = when (kind) { "goal" -> "每日热量与配额"; "factor" -> "新餐估算系数"; "note" -> "自由备注"; else -> if (meal == null) "记一顿饭" else "编辑这顿饭" }
    AlertDialog(onDismissRequest = { if (!busy) dismiss() }, title = { Text(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (kind) {
                "meal" -> {
                    Field(text, { text = it }, "碳水 / 蛋白质 / 脂肪 #备注")
                    Field(time, { time = it }, "用餐时间 HH:mm")
                    Field(multiplier, { multiplier = it }, "本餐系数")
                    TextButton({ multiplier = "1.00" }) { Text("按原值 ×1.00") }
                    Text(if (parsed == null) correction(text) else if (factor == null) "系数填一个大于零的数。" else if (hour == null) "时间写成 08:10 这样就好。" else "原始 ${parsed.raw.kcal.display(0)} kcal → 计入 ${(parsed.raw.kcal * factor).display(0)} kcal · 供能比 ${parsed.raw.ratio}")
                }
                "goal" -> {
                    Field(text, { text = it }, "每日目标 kcal")
                    Field(shares, { shares = it }, "碳 : 蛋 : 脂 供能比")
                    target?.let { Text("碳 / 蛋 / 脂约 ${it.quota.joinToString(" / ") { g -> g.display() }} g") }
                    Text("保存后，今天和以后的新日记都会用这个目标。")
                }
                "factor" -> { Field(text, { text = it }, "估算克数乘以多少？"); Text("只用在新记的餐上。填 1 就是按原值记。") }
                "note" -> OutlinedTextField(text, { text = it }, minLines = 4, label = { Text("写下今天的感受") })
            }
            if (error.isNotEmpty()) Text(error)
        }
    }, confirmButton = {
        val valid = when (kind) { "meal" -> parsed != null && hour != null && factor != null; "goal" -> target != null; "factor" -> factor != null; else -> true }
        TextButton(enabled = valid && !busy, onClick = {
            when (kind) {
                "goal" -> saveDay { it.copy(target = target) }
                "factor" -> saveDay { it.copy(factor = factor!!) }
                "note" -> saveDay { it.copy(note = text) }
                else -> saveMeal(meal?.copy(raw = parsed!!.raw, note = parsed.note, time = hour!!, factor = factor!!)
                    ?: Meal(parsed!!.raw, parsed.note, hour!!, factor!!))
            }
        }) { Text("保存") }
    }, dismissButton = { TextButton(enabled = !busy, onClick = dismiss) { Text("取消") } })
}

@Composable private fun Field(value: String, change: (String) -> Unit, label: String) {
    OutlinedTextField(value, change, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth())
}
