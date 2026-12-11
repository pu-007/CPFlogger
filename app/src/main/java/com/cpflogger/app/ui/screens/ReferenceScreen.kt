package com.cpflogger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import com.cpflogger.app.ui.components.*
import java.math.BigDecimal
import java.math.RoundingMode.HALF_UP

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReferenceScreen(
    doc: ReferenceDocument?,
    anchor: String?,
    activePlan: PlanEntry?,
    currentDayTarget: Target?,
    latestWeightKg: BigDecimal?,
    applyQuota: Boolean,
    searchQuery: String,
    searchHits: List<ReferenceSearchHit>,
    onSearchQueryChange: (String) -> Unit,
    onOpenSheet: (path: String, anchor: String?) -> Unit,
    onToggleApplyQuota: (Boolean) -> Unit,
    onSaveReferenceNote: (String) -> Unit,
    onApplyWeeklyCardio: (BigDecimal) -> Unit,
) {
    val uriHandler = LocalUriHandler.current
    var showCatalogPicker by rememberSaveable { mutableStateOf(false) }
    var filterCatalogByMyPlan by rememberSaveable { mutableStateOf(true) }
    var trainingRestFilter by rememberSaveable { mutableIntStateOf(0) } // 0: 全部, 1: 力训日, 2: 休息日
    var cardViewMode by rememberSaveable { mutableStateOf(true) } // Default rich visual cards for Sheets 1-15
    var cardioCalcDialog by remember { mutableStateOf<Pair<String, BigDecimal>?>(null) }

    val targetForQuota = currentDayTarget ?: activePlan?.let { it.targetFor(it.defaultDayType) }

    val closestWeightColHeader = remember(latestWeightKg, doc?.meta?.sheetNumber) {
        if (doc?.meta?.sheetNumber == 16 && latestWeightKg != null) {
            val w = latestWeightKg.toDouble().coerceIn(50.0, 120.0)
            val rounded5 = ((w / 5.0).let { kotlin.math.round(it).toInt() } * 5).coerceIn(50, 120)
            "${rounded5}kg"
        } else null
    }

    val mealSlotCards = remember(doc, trainingRestFilter) {
        if (doc != null && doc.meta.sheetNumber in 1..15) {
            ReferenceCatalog.extractMealSlotCards(doc.programMarkdown, trainingRestFilter)
        } else emptyList()
    }

    val processedMarkdown = remember(doc, applyQuota, targetForQuota, trainingRestFilter) {
        if (doc == null) ""
        else {
            val filtered = filterPlanDayTypeSection(doc.programMarkdown, trainingRestFilter)
            if (applyQuota && targetForQuota != null && doc.meta.sheetNumber in 1..15) {
                filtered.lines().joinToString("\n") { line ->
                    ReferenceCatalog.substitutePersonalQuota(
                        line = line,
                        carbsQuota = targetForQuota.quotas.carbs,
                        proteinQuota = targetForQuota.quotas.protein,
                    )
                }
            } else filtered
        }
    }

    val blocks = remember(processedMarkdown) { parseMarkdownBlocks(processedMarkdown) }
    val listState = rememberLazyListState()

    var jumpRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(jumpRequest, doc?.meta?.path, anchor, blocks.size, cardViewMode, mealSlotCards.size, closestWeightColHeader) {
        if (anchor == CARDIO_TOOL_ANCHOR) {
            listState.scrollToItem(0)
        } else if (anchor != null && blocks.isNotEmpty()) {
            val targetIdx = blocks.indexOfFirst { b ->
                val bAnchor = when (b) {
                    is MdBlock.Heading -> b.anchor
                    is MdBlock.Paragraph -> b.anchor
                    is MdBlock.Quote -> b.anchor
                    is MdBlock.BulletList -> b.anchor
                    is MdBlock.CodeBlock -> b.anchor
                    is MdBlock.MathBlock -> b.anchor
                    is MdBlock.ImageBlock -> b.anchor
                    is MdBlock.Table -> b.anchor
                    MdBlock.Divider -> null
                }
                bAnchor.equals(anchor, ignoreCase = true) ||
                    (b is MdBlock.Heading && b.text.lowercase().contains(anchor.lowercase()))
            }
            if (targetIdx >= 0) {
                val headerItems = 1 +
                    (if (doc?.meta?.sheetNumber in 1..15 && cardViewMode && mealSlotCards.isNotEmpty()) 1 else 0) +
                    (if (doc?.meta?.sheetNumber == 16 && closestWeightColHeader != null) 1 else 0)
                listState.animateScrollToItem(targetIdx + headerItems)
            }
        } else if (doc != null) {
            listState.scrollToItem(0)
        }
    }

    fun openSheet(path: String, section: String?) {
        if (doc?.meta?.path == path && anchor == section) jumpRequest++
        showCatalogPicker = false
        if (searchQuery.isNotEmpty()) onSearchQueryChange("")
        onOpenSheet(path, section)
    }

    fun openExternalOrRelative(href: String) {
        val currentPath = doc?.meta?.path ?: "好人松松/README.md"
        val resolved = ReferenceCatalog.resolveRelativeLink(currentPath, href)
        if (resolved != null) {
            openSheet(resolved.first, resolved.second)
        } else if (href.startsWith("http")) {
            runCatching { uriHandler.openUri(href) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Top Fuzzy Search & Quick Catalog Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("搜索指南 · 心率、饭前、BMR", maxLines = 1, modifier = Modifier.horizontalScroll(rememberScrollState())) },
                        singleLine = true,
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                TextButton(onClick = { onSearchQueryChange("") }) { Text("清空") }
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = { showCatalogPicker = !showCatalogPicker },
                        shape = CircleShape,
                    ) {
                        Text(if (showCatalogPicker) "收起目录" else "筛选目录 ▾")
                    }
                }

                // Category quick pills (including Video Timestamps & Personalized Filter!)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssistChip(
                        onClick = { openSheet("好人松松/README.md", null) },
                        label = { Text("📖 总目录") },
                    )
                    AssistChip(
                        onClick = { openSheet("好人松松/导读/视频精华与时间戳索引.md", null) },
                        label = { Text("🎬 视频时间戳索引") },
                    )
                    AssistChip(
                        onClick = {
                            val pTag = if (activePlan?.phase == Phase.BULKING) "BULKING" else "CUTTING"
                            val slot = if (activePlan?.hasLifting == false && pTag == "CUTTING") "no_lift" else "before_dinner"
                            ReferenceCatalog.findPlanSheet(pTag, slot)?.let { openSheet(it.path, null) }
                            showCatalogPicker = false
                        },
                        label = {
                            val pLbl = activePlan?.phase?.label ?: "减脂"
                            Text("🎯 我的${pLbl}表")
                        },
                    )
                    AssistChip(
                        onClick = { openSheet("好人松松/导读/食物避坑与定量速查.md", null) },
                        label = { Text("🍱 定量与避坑") },
                    )
                    AssistChip(
                        onClick = { openSheet("好人松松/有氧/16-有氧热量消耗.md", null) },
                        label = { Text("🏃 表16 有氧") },
                    )
                    AssistChip(
                        onClick = { openSheet("好人松松/问答/17-减脂问答汇总.md", null) },
                        label = { Text("❓ 减脂26问") },
                    )
                    AssistChip(
                        onClick = { openSheet("好人松松/问答/18-增肌问答汇总.md", null) },
                        label = { Text("💪 增肌18问") },
                    )
                    AssistChip(
                        onClick = { openSheet("好人松松/计算依据/公式与口径对照.md", null) },
                        label = { Text("📐 LaTeX公式") },
                    )
                }

                // 3D Quick Switch Bar when viewing Sheets 1–15
                if (doc?.meta?.sheetNumber in 1..15 && searchQuery.isBlank() && !showCatalogPicker) {
                    SheetQuickSwitchBar(
                        currentMeta = doc!!.meta,
                        trainingRestFilter = trainingRestFilter,
                        applyQuota = applyQuota,
                        cardViewMode = cardViewMode,
                        hasQuota = targetForQuota != null,
                        onSwitchSheet = { openSheet(it.path, null) },
                        onChangeDayFilter = { trainingRestFilter = it },
                        onToggleApplyQuota = onToggleApplyQuota,
                        onToggleCardView = { cardViewMode = !cardViewMode },
                    )
                }
            }
        }

        // Fuzzy Search results view
        if (searchQuery.isNotBlank()) {
            GuideList(spacing = 10.dp) {
                item {
                    Text(
                        text = "模糊检索命中 ${searchHits.size} 条（支持跳字匹配与同义词如 BMR/基础代谢、油/脂肪）：",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                itemsIndexed(searchHits) { _, hit ->
                    Surface(
                        onClick = {
                            openSheet(hit.meta.path, hit.anchor)
                        },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            RichMarkdownText(
                                highlightKeyword = searchQuery,
                                text = "${hit.meta.category} · ${hit.meta.title}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            RichMarkdownText(
                                text = hit.sectionHeading,
                                highlightKeyword = searchQuery,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            RichMarkdownText(
                                text = hit.snippet,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                highlightKeyword = searchQuery,
                            )
                        }
                    }
                }
            }
            return
        }

        // Expandable Catalog Drawer with "Filter by My Settings" smart switch!
        if (showCatalogPicker) {
            val filteredCatalog = remember(filterCatalogByMyPlan, activePlan) {
                if (filterCatalogByMyPlan && activePlan != null) {
                    ReferenceCatalog.recommendedSheetsFor(activePlan.phase, activePlan.hasLifting)
                } else {
                    ReferenceCatalog.ALL_SHEETS
                }
            }
            GuideList(spacing = 8.dp) {
                if (activePlan != null) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "按我的设置智能筛选表格",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "当前：${activePlan.phase.label} · ${if (activePlan.hasLifting) "有规律力训" else "无力训"} · ${activePlan.weightKg.display()}kg",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = filterCatalogByMyPlan,
                                    onCheckedChange = { filterCatalogByMyPlan = it },
                                )
                            }
                        }
                    }
                }
                filteredCatalog.groupBy { it.category }.forEach { (cat, sheets) ->
                    item {
                        Text(
                            text = cat,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    itemsIndexed(sheets) { _, s ->
                        val selected = s.path == doc?.meta?.path
                        Surface(
                            onClick = {
                                openSheet(s.path, null)
                                showCatalogPicker = false
                            },
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = s.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }
            }
            return
        }

        // Main Native Compose Document Reader
        if (doc == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            GuideList(spacing = 12.dp, state = listState) {
                // Embedded Interactive Mini-Apps at the top of Reference Screen
                item(key = "embedded_mini_apps") {
                    ReferenceEmbeddedMiniApps(
                        openCardio = anchor == CARDIO_TOOL_ANCHOR,
                        latestWeightKg = latestWeightKg,
                        currentTarget = targetForQuota,
                        onApplyWeeklyCardio = onApplyWeeklyCardio,
                        onOpenVideo = { url -> runCatching { uriHandler.openUri(url) } },
                    )
                }

                // Rich Meal-Slot Visual Cards Deck for Sheets 1–15 when cardViewMode is enabled
                if (doc.meta.sheetNumber in 1..15 && cardViewMode && mealSlotCards.isNotEmpty()) {
                    item(key = "meal_slot_cards_deck") {
                        MealSlotCardsDeck(
                            cards = mealSlotCards,
                            carbsQuota = targetForQuota?.quotas?.carbs,
                            proteinQuota = targetForQuota?.quotas?.protein,
                            applyQuota = applyQuota,
                            onLinkClick = ::openExternalOrRelative,
                        )
                    }
                }

                if (doc.meta.sheetNumber == 16 && closestWeightColHeader != null) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "💡 已将最接近你当前体重的「★ $closestWeightColHeader」列自动吸附到最前面！轻点任意运动行，可当场换算平摊到每天的有氧热量并填入计划。",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }

                itemsIndexed(blocks) { _, block ->
                    MarkdownBlockView(
                        block = block,
                        currentDocPath = doc.meta.path,
                        highlightedWeightColHeader = closestWeightColHeader,
                        onTableRowClick = if (doc.meta.sheetNumber == 16) { headers, row ->
                            val colIdx = if (closestWeightColHeader != null) {
                                headers.indexOf(closestWeightColHeader).takeIf { it >= 0 } ?: 2
                            } else 2
                            val kcalPerHour = row.getOrNull(colIdx)?.toBigDecimalOrNull()
                            val rowTitle = listOfNotNull(row.getOrNull(0), row.getOrNull(1)).joinToString(" · ")
                            if (kcalPerHour != null && kcalPerHour.signum() > 0) {
                                cardioCalcDialog = rowTitle to kcalPerHour
                            }
                        } else null,
                        onLinkClick = ::openExternalOrRelative,
                    )
                }

                item {
                    Spacer(Modifier.height(8.dp))
                    MarkdownSplitNoteSection(
                        note = doc.userNote,
                        titleBadge = "本篇个人饮食批注 · 随备份导出",
                        placeholder = "点此在本篇松松指南下方写下你的常点外卖、餐次微调或个人心得…",
                        onSaveNote = onSaveReferenceNote,
                    )
                }
            }
        }
    }

    cardioCalcDialog?.let { (sportName, kcalPerHour) ->
        var hoursText by rememberSaveable(sportName) { mutableStateOf("2") }
        val hours = decimal(hoursText) ?: BigDecimal.ZERO
        val weeklyTotal = (kcalPerHour * hours).setScale(0, HALF_UP)
        val dailyAvg = weeklyTotal.divide(BigDecimal("7"), 0, HALF_UP)

        AlertDialog(
            onDismissRequest = { cardioCalcDialog = null },
            title = { Text("有氧平摊计算器") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "$sportName（约 ${kcalPerHour.display(0)} kcal/小时）",
                        fontWeight = FontWeight.Bold,
                    )
                    OutlinedTextField(
                        value = hoursText,
                        onValueChange = { hoursText = it },
                        label = { Text("每周做几小时？") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = "每周总消耗 ${weeklyTotal.toPlainString()} kcal → 平摊到每天 ≈ ${dailyAvg.toPlainString()} kcal/天",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onApplyWeeklyCardio(weeklyTotal)
                        cardioCalcDialog = null
                    }
                ) {
                    Text("填入我的每周有氧计划")
                }
            },
            dismissButton = {
                TextButton(onClick = { cardioCalcDialog = null }) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun GuideList(
    spacing: Dp,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 72.dp),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
        if (state.canScrollBackward) {
            FilledTonalButton(
                onClick = { scope.launch { state.scrollToItem(0) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
            ) { Text("回到顶部") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetQuickSwitchBar(
    currentMeta: ReferenceSheetMeta,
    trainingRestFilter: Int,
    applyQuota: Boolean,
    cardViewMode: Boolean,
    hasQuota: Boolean,
    onSwitchSheet: (ReferenceSheetMeta) -> Unit,
    onChangeDayFilter: (Int) -> Unit,
    onToggleApplyQuota: (Boolean) -> Unit,
    onToggleCardView: () -> Unit,
) {
    val curPhase = currentMeta.phaseTag ?: "CUTTING"
    val curSlot = currentMeta.slotKey ?: "early_morning"

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = curPhase == "CUTTING",
                onClick = { ReferenceCatalog.findPlanSheet("CUTTING", curSlot)?.let(onSwitchSheet) },
                label = { Text("减脂方案") },
            )
            FilterChip(
                selected = curPhase == "BULKING",
                onClick = {
                    val nextSlot = if (curSlot == "no_lift") "early_morning" else curSlot
                    ReferenceCatalog.findPlanSheet("BULKING", nextSlot)?.let(onSwitchSheet)
                },
                label = { Text("增肌方案") },
            )
            FilterChip(
                selected = cardViewMode,
                onClick = onToggleCardView,
                label = { Text(if (cardViewMode) "🗂 分餐卡片" else "📄 仅原文") },
            )
            val siblingSheets = remember(curPhase) { ReferenceCatalog.ALL_SHEETS.filter { it.phaseTag == curPhase } }
            siblingSheets.forEach { s ->
                FilterChip(
                    selected = s.path == currentMeta.path,
                    onClick = { onSwitchSheet(s) },
                    label = { Text(s.slotLabel ?: s.title) },
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasQuota) {
                FilterChip(selected = applyQuota, onClick = { onToggleApplyQuota(!applyQuota) },
                    label = { Text("代入我的克数") })
            }
            if (currentMeta.slotKey != "no_lift") {
                val labels = listOf("全篇", "力训日", "休息日")
                SingleChoiceSegmentedButtonRow {
                    labels.forEachIndexed { index, label ->
                        SegmentedButton(
                            selected = index == trainingRestFilter,
                            onClick = { onChangeDayFilter(index) },
                            shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                            icon = {},
                        ) { Text(label) }
                    }
                }
            }
        }
    }
}

private fun filterPlanDayTypeSection(markdown: String, filterMode: Int): String {
    if (filterMode == 0) return markdown
    val lines = markdown.lines()
    val out = mutableListOf<String>()
    var skip = false
    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.startsWith("## ")) {
            skip = when (filterMode) {
                1 -> trimmed.contains("休息日分餐")
                2 -> trimmed.contains("力训日分餐")
                else -> false
            }
        }
        if (!skip) out += line
    }
    return out.joinToString("\n")
}
