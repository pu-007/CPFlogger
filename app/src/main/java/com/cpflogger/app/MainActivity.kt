package com.cpflogger.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.components.*
import com.cpflogger.app.ui.navigation.CpfDrawerContent
import com.cpflogger.app.ui.screens.ReferenceScreen
import com.cpflogger.app.ui.screens.SettingsScreen
import com.cpflogger.app.ui.screens.StatsScreen
import com.cpflogger.app.ui.sheets.*
import com.cpflogger.app.ui.theme.CpfTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ActiveSheet {
    NONE,
    QUICK_SETUP,
    MEAL_INPUT,
    EDIT_TARGET,
    EDIT_FACTOR,
    RECORD_WEIGHT,
    HISTORY_PASTE_TIME,
    CARDIO_REVIEW,
}

internal fun nowTime(): LocalTime = LocalTime.now().withSecond(0).withNano(0)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        setTaskDescription(android.app.ActivityManager.TaskDescription("碳蛋脂", R.mipmap.cpf_launcher_bitmap))
        val model = ViewModelProvider(this)[DayModel::class.java]
        val clipboard = getSystemService(ClipboardManager::class.java)
        val openMeasurementOnLaunch = intent?.getBooleanExtra("open_measurement", false) == true

        setContent {
            val state by model.state.collectAsState()
            val darkTheme = when (state.preferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT,
                        )
                    },
                )
            }
            CpfTheme(darkTheme = darkTheme) {
                CpfAppRoot(
                    model = model,
                    openMeasurementInitially = openMeasurementOnLaunch,
                    readClipboardOnce = {
                        clipboard.primaryClip?.let {
                            if (it.itemCount > 0) it.getItemAt(0).text?.toString() else null
                        }.orEmpty()
                    },
                    writeClipboard = { label, content ->
                        clipboard.setPrimaryClip(ClipData.newPlainText(label, content))
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CpfAppRoot(
    model: DayModel,
    openMeasurementInitially: Boolean,
    readClipboardOnce: () -> String,
    writeClipboard: (String, String) -> Unit,
) {
    val state by model.state.collectAsState()
    val haptic = LocalHapticFeedback.current
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val snackHost = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val isWideTablet = screenWidthDp >= 840

    var activeSheet by rememberSaveable {
        mutableStateOf(if (openMeasurementInitially) ActiveSheet.RECORD_WEIGHT else ActiveSheet.NONE)
    }
    var setupDraft by rememberSaveable { mutableStateOf<SetupDraft?>(null) }
    var returnToSetup by rememberSaveable { mutableStateOf(false) }
    fun openSetup() {
        if (setupDraft == null) setupDraft = SetupDraft.from(state.currentPlan,
            EffectivePlanResolver.measurementEffectiveOn(state.measurements, state.today))
        activeSheet = ActiveSheet.QUICK_SETUP
    }
    fun returnFromReference() {
        model.navigate(state.refReturnRoute ?: MainRoute.DAY)
        if (returnToSetup) {
            returnToSetup = false
            openSetup()
        }
    }

    var mealSeed by rememberSaveable { mutableStateOf("") }
    var editingMealId by rememberSaveable { mutableStateOf("") }
    var quickTimeMealId by rememberSaveable { mutableStateOf("") }
    var quickRenameMealId by rememberSaveable { mutableStateOf("") }
    var pendingHistoryPasteParsed by remember { mutableStateOf<Parsed?>(null) }
    var historyPasteTime by remember { mutableStateOf(LocalTime.of(12, 0)) }
    var lastPastedText by remember { mutableStateOf("") }
    var lastPastedClock by remember { mutableLongStateOf(-20_000L) }
    fun showFeedback(message: String, actionLabel: String? = null, onAction: () -> Unit = {}) {
        snackHost.currentSnackbarData?.dismiss()
        scope.launch {
            val res = snackHost.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed) onAction()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            model.exportToFolder(uri) { msg -> showFeedback(msg) }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            model.importFromFolder(uri) { msg -> showFeedback(msg) }
        }
    }
    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    // Safe midnight auto-rollover only when idle on Today page with no open sheet
    var observedToday by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(activeSheet, state.route, state.selectedDate) {
        while (true) {
            val realToday = LocalDate.now()
            if (realToday != observedToday) {
                val wasOnPreviousToday = state.selectedDate == observedToday
                observedToday = realToday
                if (wasOnPreviousToday && state.route == MainRoute.DAY && activeSheet == ActiveSheet.NONE) {
                    model.openDate(realToday, switchToDayRoute = false)
                }
            }
            delay(2_000L)
        }
    }

    BackHandler(enabled = drawerState.isOpen || state.route != MainRoute.DAY) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else if (state.route == MainRoute.REFERENCE && state.refReturnRoute != null) {
            returnFromReference()
        } else {
            model.navigate(MainRoute.DAY)
        }
    }

    val drawerComposable: @Composable () -> Unit = {
        CpfDrawerContent(
            currentRoute = state.route,
            selectedDate = state.selectedDate,
            summaries = state.summaries,
            groupMode = state.preferences.historyGroupMode,
            onChangeGroupMode = { g -> model.updatePreferences({ it.copy(historyGroupMode = g) }) },
            onSelectToday = {
                returnToSetup = false
                scope.launch { drawerState.close() }
                model.openDate(LocalDate.now(), switchToDayRoute = true)
            },
            onSelectStats = {
                returnToSetup = false
                scope.launch { drawerState.close() }
                model.navigate(MainRoute.STATS)
            },
            onSelectReference = {
                returnToSetup = false
                scope.launch { drawerState.close() }
                model.navigate(MainRoute.REFERENCE)
            },
            onSelectSettings = {
                returnToSetup = false
                scope.launch { drawerState.close() }
                model.navigate(MainRoute.SETTINGS)
            },
            onSelectHistoryDate = { d ->
                returnToSetup = false
                scope.launch { drawerState.close() }
                model.openDate(d, switchToDayRoute = true)
            },
            onCopyPrompt = {
                writeClipboard("AI估餐提示词", state.aiPrompt)
                scope.launch { drawerState.close() }
                showFeedback("提示词已复制！推荐去 Gemini / 蚂蚁阿福发图，并可在 --- 后语音补充细节")
            },
        )
    }

    val mainScaffold: @Composable () -> Unit = {
        val day = state.day
        val dateTitleFmt = remember { DateTimeFormatter.ofPattern("M月d日 EEEE", Locale.CHINA) }

        fun commitMealWithUndo(targetDay: Day, meal: Meal) {
            val prevMeal = targetDay.meals.find { it.id == meal.id }
            model.commitDay(targetDay.date, { it.put(meal) }) {
                activeSheet = ActiveSheet.NONE
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val factorHint = if (meal.isExactWeight || meal.factor.compareTo(BigDecimal.ONE) == 0) {
                    "按原值"
                } else {
                    "含 ×${meal.factor.display(2)} 修正"
                }
                showFeedback(
                    message = "已记入 ${meal.time} · ${meal.adjusted.kcal.display(0)} kcal（$factorHint）",
                    actionLabel = "撤销",
                ) {
                    model.commitDay(targetDay.date, { cur ->
                        if (prevMeal != null) cur.put(prevMeal)
                        else cur.copy(meals = cur.meals.filterNot { it.id == meal.id })
                    })
                }
            }
        }

        Scaffold(
            snackbarHost = { SnackbarHost(snackHost) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    navigationIcon = {
                        if (!isWideTablet) {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Default.Menu, contentDescription = "打开菜单")
                            }
                        }
                    },
                    title = {
                        val titleText = when (state.route) {
                            MainRoute.DAY -> {
                                val base = state.selectedDate.format(dateTitleFmt)
                                if (state.isToday) "$base · 今天" else base
                            }
                            MainRoute.STATS -> "统计与打卡"
                            MainRoute.REFERENCE -> "好人松松饮食指南"
                            MainRoute.SETTINGS -> "设置与目标"
                        }
                        Text(
                            text = titleText,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        if (state.route == MainRoute.DAY && !state.isToday) {
                            FilledTonalButton(
                                onClick = { model.openDate(LocalDate.now(), switchToDayRoute = true) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            ) {
                                Text("回到今天")
                            }
                        }
                        if (state.route == MainRoute.REFERENCE && state.refReturnRoute != null) {
                            TextButton(onClick = { returnFromReference() }) {
                                Text("返回上一页")
                            }
                        }
                        if (state.route != MainRoute.REFERENCE) {
                            IconButton(
                                onClick = {
                                    model.navigate(MainRoute.REFERENCE)
                                }
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "搜索指南与食物定量")
                            }
                        }
                    },
                )
            },
            bottomBar = {
                if (state.route == MainRoute.DAY && day != null) {
                    DualAddBottomBar(
                        enabled = !state.busy,
                        onSmartPaste = {
                            val clip = readClipboardOnce()
                            val parsed = parseMeal(clip)
                            if (parsed == null) {
                                mealSeed = clip
                                editingMealId = ""
                                activeSheet = ActiveSheet.MEAL_INPUT
                            } else {
                                val nowClock = SystemClock.elapsedRealtime()
                                if (clip == lastPastedText && nowClock - lastPastedClock < 10_000L) {
                                    showFeedback("刚才已经记过这一顿啦", "再记一份") {
                                        val meal = Meal(parsed.raw, parsed.note, nowTime(), day.factor, extras = parsed.extras)
                                        commitMealWithUndo(day, meal)
                                    }
                                } else if (!state.isToday) {
                                    pendingHistoryPasteParsed = parsed
                                    historyPasteTime = LocalTime.of(12, 0)
                                    activeSheet = ActiveSheet.HISTORY_PASTE_TIME
                                } else {
                                    lastPastedText = clip
                                    lastPastedClock = nowClock
                                    val meal = Meal(parsed.raw, parsed.note, nowTime(), day.factor, extras = parsed.extras)
                                    commitMealWithUndo(day, meal)
                                }
                            }
                        },
                        onManualInput = {
                            mealSeed = ""
                            editingMealId = ""
                            activeSheet = ActiveSheet.MEAL_INPUT
                        },
                    )
                }
            },
        ) { innerPadding ->
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.widthIn(max = 680.dp).fillMaxSize()) {
                    when (state.route) {
                        MainRoute.DAY -> {
                            if (day == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            } else {
                                DayPageContent(
                                    day = day,
                                    state = state,
                                    onQuickSetupClick = ::openSetup,
                                    onRecordWeightClick = { activeSheet = ActiveSheet.RECORD_WEIGHT },
                                    onEditTargetClick = { activeSheet = ActiveSheet.EDIT_TARGET },
                                    onSwitchDayType = { newDt ->
                                        model.switchDayTypeOnCurrentDay(newDt) {
                                            showFeedback("已切换当日为「${newDt.label}」配额")
                                        }
                                    },
                                    onEditFactorClick = { activeSheet = ActiveSheet.EDIT_FACTOR },
                                    onOpenReference = { path, anchor ->
                                        model.openReference(path, anchor, fromRoute = MainRoute.DAY)
                                    },
                                    onOpenVideo = { url -> runCatching { uriHandler.openUri(url) } },
                                    onDismissOnboarding = {
                                        model.updatePreferences({ it.copy(onboardingDismissed = true) })
                                    },
                                    onSelectDate = { d -> model.openDate(d, switchToDayRoute = true) },
                                    onAcceptWeightSuggestion = {
                                        model.acceptWeightGoalSuggestion {
                                            showFeedback("已换用新体重对应的推荐热量目标")
                                        }
                                    },
                                    onDismissWeightSuggestion = { model.dismissWeightGoalSuggestion() },
                                    onQuickEditMealTime = { m -> quickTimeMealId = m.id.toString() },
                                    onQuickRenameMeal = { m -> quickRenameMealId = m.id.toString() },
                                    onEditMeal = { m ->
                                        editingMealId = m.id.toString()
                                        mealSeed = m.toEditableInput()
                                        activeSheet = ActiveSheet.MEAL_INPUT
                                    },
                                    onToggleExactMeal = { m ->
                                        val nextExact = m.factor.compareTo(BigDecimal.ONE) != 0
                                        val nextFactor = if (nextExact) BigDecimal.ONE else day.factor
                                        model.commitDay(day.date, { cur ->
                                            cur.put(m.copy(factor = nextFactor, isExactWeight = nextExact))
                                        }) {
                                            showFeedback(if (nextExact) "已改为按原值 ×1.00" else "已恢复为 ×${day.factor.display(2)}")
                                        }
                                    },
                                    onDeleteMeal = { m ->
                                        model.commitDay(day.date, { cur ->
                                            cur.copy(meals = cur.meals.filterNot { it.id == m.id })
                                        }) {
                                            val title = m.note.ifBlank { "餐次" }
                                            showFeedback(
                                                "已删除 ${m.time} $title（${m.adjusted.kcal.display(0)} kcal）",
                                                "撤销",
                                            ) {
                                                model.commitDay(day.date, { it.put(m) })
                                            }
                                        }
                                    },
                                    onSaveNote = { newNote ->
                                        model.commitDay(day.date, { it.copy(note = newNote) }) {
                                            showFeedback("自由备注已保存")
                                        }
                                    },
                                    onCopyPrompt = {
                                        writeClipboard("AI估餐提示词", state.aiPrompt)
                                        showFeedback("提示词已复制！推荐去 Gemini / 蚂蚁阿福发图，并可在 --- 后语音补充细节")
                                    },
                                    onCardioReview = { activeSheet = ActiveSheet.CARDIO_REVIEW },
                                )
                            }
                        }

                        MainRoute.STATS -> {
                            StatsScreen(
                                day = day,
                                summaries = state.summaries,
                                measurements = state.measurements,
                                plans = state.plans,
                                onSelectDate = { d -> model.openDate(d, switchToDayRoute = true) },
                            )
                        }

                        MainRoute.REFERENCE -> {
                            ReferenceScreen(
                                doc = state.currentRefDoc,
                                anchor = state.currentRefAnchor,
                                activePlan = state.activePlan,
                                currentDayTarget = day?.target,
                                latestWeightKg = (if (returnToSetup) setupDraft?.weightText?.let(::decimal) else null) ?: state.latestBody?.weightKg,
                                applyQuota = state.preferences.applyQuotaInReference,
                                cardioApplyToDraft = returnToSetup || state.currentPlan == null,
                                searchQuery = state.refSearchQuery,
                                searchHits = state.refSearchHits,
                                onSearchQueryChange = model::searchReference,
                                onOpenSheet = { path, anchor -> model.openReference(path, anchor) },
                                onToggleApplyQuota = { enabled ->
                                    model.updatePreferences({ it.copy(applyQuotaInReference = enabled) })
                                },
                                onSaveReferenceNote = { note ->
                                    state.currentRefDoc?.meta?.path?.let { p ->
                                        model.saveReferenceNote(p, note) {
                                            showFeedback("资料页批注已保存")
                                        }
                                    }
                                },
                                onApplyWeeklyCardio = { weeklyKcal ->
                                    if (returnToSetup || state.currentPlan == null) {
                                        setupDraft = (setupDraft ?: SetupDraft.from(state.currentPlan,
                                            EffectivePlanResolver.measurementEffectiveOn(state.measurements, state.today)))
                                            .copy(cardioText = weeklyKcal.display(0))
                                        returnToSetup = false
                                        model.navigate(MainRoute.DAY)
                                        openSetup()
                                        showFeedback("每周有氧已填入设置草稿")
                                    } else {
                                        val returnRoute = state.refReturnRoute
                                        model.applyCardioWeeklyKcal(weeklyKcal) {
                                            if (returnRoute == MainRoute.SETTINGS) model.navigate(returnRoute)
                                            showFeedback("已更新今天起的每周有氧预估，历史日记保持不变")
                                        }
                                    }
                                },
                            )
                        }

                        MainRoute.SETTINGS -> {
                            SettingsScreen(
                                activePlan = state.currentPlan,
                                latestBody = EffectivePlanResolver.measurementEffectiveOn(state.measurements, state.today),
                                preferences = state.preferences,
                                aiPrompt = state.aiPrompt,
                                onSavePlan = { newPlan, recBody, promptFirstPhase ->
                                    model.saveFullPlan(
                                        plan = newPlan,
                                        recordBodyMeasurement = recBody,
                                        applyToCurrentToday = true,
                                        promptFirstPhaseFactor = promptFirstPhase,
                                    ) {
                                        showFeedback("设置与目标已保存")
                                    }
                                },
                                onCopyPrompt = { p ->
                                    writeClipboard("AI估餐提示词", p)
                                    showFeedback("提示词已复制！推荐去 Gemini / 蚂蚁阿福发图，并可在 --- 后语音补充细节")
                                },
                                onSavePrompt = { p ->
                                    model.saveAiPrompt(p) { showFeedback("自定义提示词已保存") }
                                },
                                onUpdatePreferences = { transform ->
                                    model.updatePreferences(transform)
                                },
                                onOpenCardioSheet = {
                                    model.openReference(
                                        path = "好人松松/有氧/16-有氧热量消耗.md",
                                        anchor = CARDIO_TOOL_ANCHOR,
                                        fromRoute = MainRoute.SETTINGS,
                                    )
                                },
                                onOpenCalcBasis = {
                                    model.openReference(
                                        path = "好人松松/计算依据/公式与口径对照.md",
                                        anchor = "bmr-tdee",
                                        fromRoute = MainRoute.SETTINGS,
                                    )
                                },
                                onOpenReference = { path, anchor ->
                                    model.openReference(path, anchor, fromRoute = MainRoute.SETTINGS)
                                },
                                onRequestExport = { exportLauncher.launch(null) },
                                onRequestImport = { importLauncher.launch(null) },
                                onRequestNotificationPermissionIfNeeded = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // ==================== Bottom Sheets & Dialogs ====================
        if (activeSheet == ActiveSheet.CARDIO_REVIEW) {
            val weekEnd = weekEndingOn(state.selectedDate)
            WeeklyCardioReviewSheet(
                weekEnd = weekEnd,
                existing = state.weeklyCardioReview,
                plannedKcal = EffectivePlanResolver.planEffectiveOn(state.plans, weekEnd)?.weeklyCardioKcal ?: BigDecimal.ZERO,
                nextPlan = EffectivePlanResolver.planEffectiveOn(state.plans, weekEnd.plusDays(1)),
                onDismiss = { activeSheet = ActiveSheet.NONE },
                onSave = { review -> model.saveWeeklyCardioReview(review) {
                    activeSheet = ActiveSheet.NONE
                    showFeedback(if (review.nextKcal != null) "复盘已保存，下周计划从周一生效，本周目标保持不变" else "有氧复盘已保存，原有目标保持不变")
                } },
            )
        }
        if (activeSheet == ActiveSheet.QUICK_SETUP) {
            QuickSetupBottomSheet(
                existingPlan = state.currentPlan,
                draft = setupDraft ?: SetupDraft.from(state.currentPlan, EffectivePlanResolver.measurementEffectiveOn(state.measurements, state.today)),
                onDraftChange = { setupDraft = it },
                onDismiss = { activeSheet = ActiveSheet.NONE },
                onOpenReference = { path, anchor ->
                    returnToSetup = true
                    activeSheet = ActiveSheet.NONE
                    model.openReference(path, anchor, fromRoute = MainRoute.DAY)
                },
                onSavePlan = { plan ->
                    model.saveFullPlan(plan, recordBodyMeasurement = true, applyToCurrentToday = true) {
                        activeSheet = ActiveSheet.NONE
                        setupDraft = null
                        showFeedback("🎉 一键设置完成！每日热量与碳蛋脂配额已生效")
                    }
                },
            )
        }

        if (activeSheet == ActiveSheet.MEAL_INPUT && day != null) {
            MealInputBottomSheet(
                day = day,
                initialText = mealSeed,
                editingMeal = day.meals.find { it.id.toString() == editingMealId },
                clipboardReader = readClipboardOnce,
                onCopyPrompt = {
                    writeClipboard("AI估餐提示词", state.aiPrompt)
                    showFeedback("提示词已复制！推荐去 Gemini / 蚂蚁阿福发图，并可在 --- 后语音补充细节")
                },
                onDismiss = { activeSheet = ActiveSheet.NONE },
                onSave = { meal -> commitMealWithUndo(day, meal) },
            )
        }
        if (activeSheet == ActiveSheet.EDIT_TARGET && day != null) {
            EditDayTargetSheet(
                day = day,
                activePlan = state.activePlan,
                onDismiss = { activeSheet = ActiveSheet.NONE },
                onSaveTarget = { newTarget ->
                    model.saveDayTargetWithBoundary(newTarget) {
                        activeSheet = ActiveSheet.NONE
                        showFeedback("目标配额已更新")
                    }
                },
            )
        }

        if (activeSheet == ActiveSheet.EDIT_FACTOR && day != null) {
            FirstPhaseCoefficientSheet(
                phase = day.phase ?: state.activePlan?.phase ?: Phase.CUTTING,
                currentFactor = day.factor,
                onDismiss = { activeSheet = ActiveSheet.NONE },
                onConfirm = { newFactor ->
                    model.updateNewMealFactor(newFactor) {
                        activeSheet = ActiveSheet.NONE
                        showFeedback("新餐修正系数已设为 ×${newFactor.display(2)}（已记餐次保持不变）")
                    }
                },
            )
        }

        state.pendingFirstPhaseSheet?.let { firstPhase ->
            FirstPhaseCoefficientSheet(
                phase = firstPhase,
                currentFactor = state.currentPlan?.factorFor(firstPhase) ?: BigDecimal("1.20"),
                onDismiss = { model.dismissFirstPhaseFactor() },
                onConfirm = { chosen ->
                    model.confirmFirstPhaseFactor(firstPhase, chosen) {
                        showFeedback("${firstPhase.label}期修正系数已设为 ×${chosen.display(2)}")
                    }
                },
            )
        }

        if (activeSheet == ActiveSheet.RECORD_WEIGHT) {
            RecordMeasurementSheet(
                latestMeasurement = state.measurements.lastOrNull { it.date <= state.selectedDate },
                fallbackBody = state.latestBody,
                onDismiss = { activeSheet = ActiveSheet.NONE },
                onSave = { h, w ->
                    model.recordBodyMeasurement(h, w) {
                        activeSheet = ActiveSheet.NONE
                        showFeedback("已更新身高体重（BMI ${BodyProfile(h, w, LocalDate.now()).bmi.display()}）")
                    }
                },
            )
        }

        if (activeSheet == ActiveSheet.HISTORY_PASTE_TIME && day != null && pendingHistoryPasteParsed != null) {
            MealClockTimePickerDialog(
                title = "补记 ${day.date} 的用餐时间",
                initialTime = historyPasteTime,
                onDismiss = { activeSheet = ActiveSheet.NONE },
                onConfirm = { picked ->
                    val p = pendingHistoryPasteParsed!!
                    val meal = Meal(p.raw, p.note, picked, day.factor, extras = p.extras)
                    commitMealWithUndo(day, meal)
                },
            )
        }

        if (quickTimeMealId.isNotEmpty() && day != null) {
            val targetMeal = day.meals.find { it.id.toString() == quickTimeMealId }
            if (targetMeal != null) {
                MealClockTimePickerDialog(
                    title = "修改用餐时间（${targetMeal.note.ifBlank { "本餐" }}）",
                    initialTime = targetMeal.time,
                    onDismiss = { quickTimeMealId = "" },
                    onConfirm = { picked ->
                        quickTimeMealId = ""
                        model.commitDay(day.date, { cur -> cur.put(targetMeal.copy(time = picked)) }) {
                            showFeedback("已将用餐时间调整为 $picked")
                        }
                    },
                )
            } else {
                quickTimeMealId = ""
            }
        }

        if (quickRenameMealId.isNotEmpty() && day != null) {
            val targetMeal = day.meals.find { it.id.toString() == quickRenameMealId }
            if (targetMeal != null) {
                QuickRenameMealDialog(
                    meal = targetMeal,
                    onDismiss = { quickRenameMealId = "" },
                    onConfirm = { newName ->
                        quickRenameMealId = ""
                        model.commitDay(day.date, { cur -> cur.put(targetMeal.copy(note = newName)) }) {
                            showFeedback("已更新餐次名称")
                        }
                    },
                )
            } else {
                quickRenameMealId = ""
            }
        }
        state.pendingConflicts.firstOrNull()?.let { conflict ->
            ImportConflictDialog(
                conflict = conflict,
                totalRemaining = state.pendingConflicts.size,
                onResolve = { useImported -> model.resolveImportConflict(conflict, useImported) },
            )
        }

        if (state.tamperedNoticeDates.isNotEmpty()) {
            val firstDate = state.tamperedNoticeDates.first()
            AlertDialog(
                onDismissRequest = { model.dismissTamperedNotice(null) },
                title = { Text("有 ${state.tamperedNoticeDates.size} 篇日记的上方数据区格式变了") },
                text = {
                    Text("$firstDate.md 分界线「---」上方的自动计算区好像被外部改过。我们已经完整保留了你下方的自由笔记，需要改餐次可以直接在日页里点一点哦。")
                },
                confirmButton = {
                    Button(onClick = { model.dismissTamperedNotice(firstDate) }) {
                        Text("知道了，去看看那天")
                    }
                },
            )
        }
    }

    if (isWideTablet) {
        PermanentNavigationDrawer(
            drawerContent = drawerComposable,
            content = mainScaffold,
        )
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = drawerComposable,
            content = mainScaffold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayPageContent(
    day: Day,
    state: AppUiState,
    onQuickSetupClick: () -> Unit,
    onRecordWeightClick: () -> Unit,
    onEditTargetClick: () -> Unit,
    onSwitchDayType: (DayType) -> Unit,
    onEditFactorClick: () -> Unit,
    onOpenReference: (path: String, anchor: String?) -> Unit,
    onOpenVideo: (String) -> Unit,
    onDismissOnboarding: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onAcceptWeightSuggestion: () -> Unit,
    onDismissWeightSuggestion: () -> Unit,
    onQuickEditMealTime: (Meal) -> Unit,
    onQuickRenameMeal: (Meal) -> Unit,
    onEditMeal: (Meal) -> Unit,
    onToggleExactMeal: (Meal) -> Unit,
    onDeleteMeal: (Meal) -> Unit,
    onSaveNote: (String) -> Unit,
    onCopyPrompt: () -> Unit,
    onCardioReview: () -> Unit,
) {
    var expandedMealIds by rememberSaveable(day.date.toString()) { mutableStateOf(emptyList<String>()) }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val showOnboarding = !state.preferences.onboardingDismissed && (state.needsQuickSetup || state.summaries.size <= 3)
    val mealHeaderIndex = 3 + listOf(state.pendingWeightSuggestion != null).count { it }
    var trendExpanded by rememberSaveable { mutableStateOf(false) }
    var reviewExpanded by rememberSaveable { mutableStateOf(false) }

    ScrollToTopList(
        spacing = 12.dp,
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 112.dp,
        ),
    ) {
        // Quick actions and current body measurements
        item(key = "top_quick_bar") {
            DayQuickActions(
                hasSetup = !state.needsQuickSetup,
                body = day.body ?: state.latestBody,
                onPrimaryClick = {
                    if (state.needsQuickSetup) onQuickSetupClick()
                    else scope.launch { listState.scrollToItem(mealHeaderIndex) }
                },
                onBodyPillClick = onRecordWeightClick,
            )
        }

        // Gentle Weight Update Goal Suggestion Card (Spec D4)
        state.pendingWeightSuggestion?.let { sug ->
            item(key = "weight_suggestion") {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "体重已更新为 ${sug.newBody.weightKg.display()} kg（BMI ${sug.newBody.bmi.display()}）",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        val deltaWord = if (sug.diffKcal.signum() < 0) "少 ${sug.diffKcal.abs().toPlainString()}" else "多 ${sug.diffKcal.toPlainString()}"
                        Text(
                            text = "按新体重算，建议${sug.dayType.label}目标从 ${sug.oldKcal.toPlainString()} 微调到 ${sug.newKcal.toPlainString()} kcal（$deltaWord kcal）。要现在换用新目标吗？",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onDismissWeightSuggestion) { Text("先不改目标") }
                            Button(onClick = onAcceptWeightSuggestion) { Text("换用新目标") }
                        }
                    }
                }
            }
        }

        // 2. Day Summary Card
        item(key = "summary_card") {
            DaySummaryCard(
                day = day,
                body = day.body ?: state.latestBody,
                hasLifting = state.activePlan?.hasLifting ?: false,
                onEditTargetClick = onEditTargetClick,
                onSwitchDayType = onSwitchDayType,
                onFactorClick = onEditFactorClick,
                onBodyClick = onRecordWeightClick,
                onCalcBasisClick = { onOpenReference("好人松松/计算依据/公式与口径对照.md", "macro-split") },
            )
        }

        // 3. 7-Day Calorie Sparkline
        item(key = "sparkline") {
            Column {
                if (state.activePlan != null && state.selectedDate <= state.today && state.selectedDate.dayOfWeek.value >= 6) {
                    FilledTonalButton(onClick = onCardioReview, modifier = Modifier.fillMaxWidth()) {
                        Text(if (state.weeklyCardioReview == null) "本周有氧复盘" else "查看本周有氧复盘")
                    }
                    Text("记录本周实际，调整下周预估，本周目标保持不变。", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { trendExpanded = !trendExpanded }, modifier = Modifier.fillMaxWidth()) {
                    val streak = recordingStreak(state.summaries, state.selectedDate)
                    Text(if (streak > 0) "连续记录 $streak 天 · 近 7 天趋势" else "近 7 天趋势", modifier = Modifier.weight(1f))
                    Text(if (trendExpanded) "收起" else "展开")
                }
                if (trendExpanded) SevenDayCalorieSparkline(
                    points = state.sevenDayPoints,
                    selectedDate = state.selectedDate,
                    onSelectDate = onSelectDate,
                )
            }
        }

        // 4. Meal List Section with One-Tap Expand/Collapse All!
        item(key = "meals_header") {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "用餐记录 · ${day.meals.size} 餐",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCopyPrompt) { Text("估餐提示词") }
                }
                    if (day.meals.isNotEmpty() && expandedMealIds.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                expandedMealIds = emptyList()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(
                                text = "收起所有餐次详情",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
            }
        }

        if (showOnboarding) {
            item(key = "beginner_onboarding") {
                BeginnerOnboardingCard(
                    onCopyPrompt = onCopyPrompt,
                    onQuickSetup = onQuickSetupClick.takeIf { state.needsQuickSetup },
                    onOpenGuide = { onOpenReference("好人松松/导读/食物避坑与定量速查.md", null) },
                    onDismiss = onDismissOnboarding,
                )
            }
        }

        if (day.meals.isEmpty()) {
            item(key = "empty_meals") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (state.isToday) {
                            Text("今天还没记饭菜呢 🥗", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "点下方「手动输入」记下碳蛋脂克数，或复制 AI 估餐结果后点「智能粘贴」。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text("这一天没有饮食记录", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "想补记当时的饭菜，点下方加号选个时间就行（会自动套用截至这一天的目标与系数）。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        } else {
            items(day.meals, key = { it.id.toString() }) { meal ->
                val idStr = meal.id.toString()
                val isExpanded = idStr in expandedMealIds
                MealEntryCardV2(
                    day = day,
                    meal = meal,
                    expanded = isExpanded,
                    onToggleExpand = {
                        expandedMealIds = if (isExpanded) expandedMealIds - idStr else expandedMealIds + idStr
                    },
                    onQuickEditTime = { onQuickEditMealTime(meal) },
                    onQuickEditName = { onQuickRenameMeal(meal) },
                    onToggleExactFactor = { onToggleExactMeal(meal) },
                    onEditContent = { onEditMeal(meal) },
                    onDelete = { onDeleteMeal(meal) },
                )
            }
        }

        if (state.activePlan != null && state.selectedDate <= state.today && state.selectedDate.dayOfWeek.value < 6) {
            item(key = "weekly_cardio_review") {
                Column {
                    TextButton(onClick = { reviewExpanded = !reviewExpanded }) {
                        Text(if (reviewExpanded) "收起每周有氧" else "每周有氧与复盘")
                    }
                    if (reviewExpanded) {
                        Text("每周预估均摊到每天。复盘保存实际完成量，下周计划从周一生效，本周目标保持不变。",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = onCardioReview) { Text("查看或补记复盘") }
                    }
                }
            }
        }

        item(key = "daily_knowledge_tip") {
            DailyKnowledgeTipCard(day.date, onOpenReference, onOpenVideo)
        }

        // 5. Sacred --- Split Free Markdown Note Section
        item(key = "split_note") {
            Spacer(Modifier.height(4.dp))
            MarkdownSplitNoteSection(
                note = day.note,
                onSaveNote = onSaveNote,
            )
        }

        if (state.error.isNotBlank()) {
            item(key = "error_banner") {
                Text(state.error, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
