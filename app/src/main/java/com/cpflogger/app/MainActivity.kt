package com.cpflogger.app

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cpflogger.app.domain.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val prompt = "请根据照片或描述估算整顿饭实际吃下的碳水化合物、蛋白质和脂肪克数。考虑份量、烹调方式、酱汁和隐形用油。每项给一个最可能的原始估计，不额外上调。只输出一行，格式为 60/30/10 #牛肉饭。"
internal fun nowTime(): LocalTime = LocalTime.now().withSecond(0).withNano(0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = ViewModelProvider(this)[DayModel::class.java]
        val clipboard = getSystemService(ClipboardManager::class.java)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xff6cd69d), background = Color(0xff0f1713), surface = Color(0xff16221c), primaryContainer = Color(0xff0f5232))
                else lightColorScheme(primary = Color(0xff21784e), background = Color(0xfff6fbf7), surface = Color.White, primaryContainer = Color(0xffd3f3e0), onPrimaryContainer = Color(0xff0a3820))
            MaterialTheme(colorScheme = colors) {
                Diary(model, { clipboard.primaryClip?.let { if (it.itemCount > 0) it.getItemAt(0).text?.toString() else null }.orEmpty() },
                    { clipboard.setPrimaryClip(ClipData.newPlainText("估餐提示词", prompt)) })
            }
        }
    }
}

@Composable
private fun Diary(model: DayModel, clipboard: () -> String, copyPrompt: () -> Unit) {
    val page by model.page.collectAsState()
    val busy by model.busy.collectAsState()
    val error by model.error.collectAsState()
    var sheet by rememberSaveable { mutableStateOf("") }
    var seed by rememberSaveable { mutableStateOf("") }
    var editing by rememberSaveable { mutableStateOf("") }
    var lastPaste by remember { mutableStateOf("") }
    var lastTime by remember { mutableLongStateOf(-10000L) }
    val snack = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun feedback(text: String, action: String? = null, onClick: () -> Unit = {}) {
        snack.currentSnackbarData?.dismiss()
        scope.launch { if (snack.showSnackbar(text, action, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) onClick() }
    }
    LaunchedEffect(sheet) {
        while (true) {
            val today = LocalDate.now()
            if ((sheet.isEmpty() || model.page.value == null) && model.page.value?.date != today && model.error.value.isEmpty()) model.open(today)
            delay(1000)
        }
    }
    val day = page
    if (day == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error.isEmpty()) CircularProgressIndicator() else Button({ model.open(LocalDate.now()) }) { Text("$error 重试") }
        }
        return
    }
    fun saveMeal(meal: Meal) {
        val previous = day.meals.find { it.id == meal.id }
        model.commit(day.date, { it.put(meal) }) {
            sheet = ""
            feedback("已记入 ${meal.time} · ${meal.adjusted.kcal.display(0)} kcal", "撤销") {
                model.commit(day.date, { current -> if (previous != null) current.put(previous) else current.copy(meals = current.meals.filterNot { it.id == meal.id }) }) {}
            }
        }
    }
    Scaffold(snackbarHost = { SnackbarHost(snack) }, bottomBar = {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            Button(enabled = !busy, onClick = {
                seed = clipboard(); editing = ""
                val parsed = parseMeal(seed)
                if (parsed == null) sheet = "meal" else {
                    val meal = Meal(parsed.raw, parsed.note, nowTime(), day.factor)
                    val clock = SystemClock.elapsedRealtime()
                    if (lastPaste == seed && clock - lastTime < 10000) feedback("刚才记过这一顿啦", "再记一份") { saveMeal(meal) }
                    else { lastTime = clock; lastPaste = seed; saveMeal(meal) }
                }
            }) { Text("＋ 智能粘贴") }
            FilledTonalButton(enabled = !busy, onClick = { editing = ""; seed = ""; sheet = "meal" }) { Text("＋ 手动输入") }
        }
    }) { insets ->
        LazyColumn(Modifier.fillMaxSize().padding(insets), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(day.date.format(DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA)), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            item { Summary(day, { sheet = "goal" }, { sheet = "factor" }) }
            item { Text("用餐记录 · ${day.meals.size} 餐", style = MaterialTheme.typography.titleMedium) }
            if (day.meals.isEmpty()) item { Text("今天还没记饭菜呢。可以直接输三个克数，也可以复制 AI 的估算。") }
            items(day.meals, key = { it.id.toString() }) { meal ->
                MealCard(day, meal, { editing = meal.id.toString(); seed = meal.raw.input() + if (meal.note.isBlank()) "" else " #${meal.note}"; sheet = "meal" }, {
                    model.commit(day.date, { current -> current.copy(meals = current.meals.filterNot { it.id == meal.id }) }) {
                        feedback("已删除 ${meal.time} 的记录", "撤销") { model.commit(day.date, { it.put(meal) }) {} }
                    }
                })
            }
            item { HorizontalDivider(); TextButton({ sheet = "note" }) { Text("自由备注 · 编辑") }; Text(day.note.ifBlank { "今天有什么想记下来的？" }) }
            item { TextButton({ copyPrompt(); feedback("提示词已复制，可以发给常用的 AI 了。") }) { Text("复制估餐提示词") } }
            if (error.isNotBlank()) item { Text(error) }
        }
    }
    if (sheet.isNotEmpty()) Editor(sheet, seed, day, day.meals.find { it.id.toString() == editing }, busy, error, { sheet = "" }, ::saveMeal) { change ->
        model.commit(day.date, change) { sheet = ""; feedback("已保存") }
    }
}

@Composable
private fun Summary(day: Day, goal: () -> Unit, factor: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("今日已摄入", style = MaterialTheme.typography.labelLarge)
            Text("${day.total.kcal.display(0)} kcal", style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold)
            val target = day.target
            Text(if (target == null) "还没设目标，也可以先记餐。" else "目标 ${target.kcal.display(0)} kcal · ${percent(day.total.kcal, target.kcal)}")
            if (target != null && day.total.kcal > target.kcal) Text("比今日目标多 ${(day.total.kcal - target.kcal).display(0)} kcal", color = if (isSystemInDarkTheme()) Color(0xfff4a259) else Color(0xff8a480e))
            Text("实际供能比 ${day.total.ratio} · 目标 ${target?.let { energyRatio(it.shares.grams) } ?: "—"}")
            if (expanded) nutrients.forEachIndexed { i, name -> Text("$name ${day.total.grams[i].display()} / ${target?.quota?.get(i)?.display() ?: "—"} g · ${percent(day.total.grams[i], target?.quota?.get(i))}") }
            Row { TextButton({ expanded = !expanded }) { Text(if (expanded) "收起" else "看克数") }; TextButton(goal) { Text("改目标") }; TextButton(factor) { Text("新餐 ×${day.factor}") } }
        }
    }
}

@Composable
private fun MealCard(day: Day, meal: Meal, edit: () -> Unit, delete: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Surface(onClick = { expanded = !expanded }, shape = RoundedCornerShape(16.dp), tonalElevation = 1.dp) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("${meal.time}   ${meal.adjusted.kcal.display(0)} kcal   ${meal.note}", style = MaterialTheme.typography.titleMedium)
            Text(day.portions(meal), style = MaterialTheme.typography.bodyMedium)
            if (expanded) {
                Text("原始 ${meal.raw.input()} g（${meal.raw.kcal.display(0)} kcal）× ${meal.factor} · 供能比 ${meal.adjusted.ratio}")
                day.details(meal).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Row { TextButton(edit) { Text("编辑") }; TextButton(delete) { Text("删除") } }
            }
        }
    }
}
