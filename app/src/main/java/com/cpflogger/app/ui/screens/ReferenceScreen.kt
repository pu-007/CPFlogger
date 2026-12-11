package com.cpflogger.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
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
    var trainingRestFilter by rememberSaveable { mutableIntStateOf(0) } // 0: 全部, 1: 🟢 力训日饮食, 2: 🔵 休息日饮食
    var cardioCalcDialog by remember { mutableStateOf<Pair<String, BigDecimal>?>(null) }

    val closestWeightColHeader = remember(latestWeightKg, doc?.meta?.sheetNumber) {
        if (doc?.meta?.sheetNumber == 16 && latestWeightKg != null) {
            val w = latestWeightKg.toDouble().coerceIn(50.0, 120.0)
            val rounded5 = ((w / 5.0).let { kotlin.math.round(it).toInt() } * 5).coerceIn(50, 120)
            "${rounded5}kg"
        } else null
    }

    val processedMarkdown = remember(doc, applyQuota, currentDayTarget, activePlan, trainingRestFilter) {
        if (doc == null) ""
        else {
            val targetForQuota = currentDayTarget ?: activePlan?.let { it.targetFor(it.activeDayType()) }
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

    LaunchedEffect(doc?.meta?.path, anchor, blocks.size) {
        if (anchor != null && blocks.isNotEmpty()) {
            val targetIdx = blocks.indexOfFirst { b ->
                val bAnchor = when (b) {
                    is MdBlock.Heading -> b.anchor
                    is MdBlock.Paragraph -> b.anchor
                    is MdBlock.Quote -> b.anchor
                    is MdBlock.BulletList -> b.anchor
                    is MdBlock.CodeBlock -> b.anchor
                    is MdBlock.Table -> b.anchor
                    MdBlock.Divider -> null
                }
                bAnchor.equals(anchor, ignoreCase = true) ||
                    (b is MdBlock.Heading && b.text.lowercase().contains(anchor.lowercase()))
            }
            if (targetIdx >= 0) {
                listState.animateScrollToItem(targetIdx)
            }
        } else if (doc != null) {
            listState.scrollToItem(0)
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Top Search & Quick Catalog Bar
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
                        placeholder = { Text("全文搜松松19表：如 外卖、水饺、平台期、跑步、BMR…") },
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
                        Text(if (showCatalogPicker) "收起目录" else "目录 ▾")
                    }
                }

                // Category quick pills
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssistChip(
                        onClick = { onOpenSheet("好人松松/README.md", null); showCatalogPicker = false },
                        label = { Text("📖 总目录") },
                    )
                    AssistChip(
                        onClick = {
                            val pTag = if (activePlan?.phase == Phase.BULKING) "BULKING" else "CUTTING"
                            val slot = if (activePlan?.hasLifting == false && pTag == "CUTTING") "no_lift" else "before_dinner"
                            ReferenceCatalog.findPlanSheet(pTag, slot)?.let { onOpenSheet(it.path, null) }
                            showCatalogPicker = false
                        },
                        label = { Text("🎯 推荐饮食表") },
                    )
                    AssistChip(
                        onClick = { onOpenSheet("好人松松/导读/食物避坑与定量速查.md", null); showCatalogPicker = false },
                        label = { Text("🍱 外卖与定量速查") },
                    )
                    AssistChip(
                        onClick = { onOpenSheet("好人松松/有氧/16-有氧热量消耗.md", null); showCatalogPicker = false },
                        label = { Text("🏃 表16 有氧速查") },
                    )
                    AssistChip(
                        onClick = { onOpenSheet("好人松松/问答/17-减脂问答汇总.md", null); showCatalogPicker = false },
                        label = { Text("❓ 减脂26问") },
                    )
                    AssistChip(
                        onClick = { onOpenSheet("好人松松/问答/18-增肌问答汇总.md", null); showCatalogPicker = false },
                        label = { Text("💪 增肌18问") },
                    )
                    AssistChip(
                        onClick = { onOpenSheet("好人松松/计算依据/公式与口径对照.md", null); showCatalogPicker = false },
                        label = { Text("📐 公式依据") },
                    )
                }

                // 3D Quick Switch Bar when viewing Sheets 1–15!
                if (doc?.meta?.sheetNumber in 1..15 && searchQuery.isBlank() && !showCatalogPicker) {
                    SheetQuickSwitchBar(
                        currentMeta = doc!!.meta,
                        trainingRestFilter = trainingRestFilter,
                        applyQuota = applyQuota,
                        hasQuota = (currentDayTarget ?: activePlan?.let { it.targetFor(it.activeDayType()) }) != null,
                        onSwitchSheet = { onOpenSheet(it.path, null) },
                        onChangeDayFilter = { trainingRestFilter = it },
                        onToggleApplyQuota = onToggleApplyQuota,
                    )
                }
            }
        }

        // Full-text search results view
        if (searchQuery.isNotBlank()) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(
                        text = "共在 19 张工作表中找到 ${searchHits.size} 条与「$searchQuery」相关的内容：",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                itemsIndexed(searchHits) { _, hit ->
                    Surface(
                        onClick = {
                            onOpenSheet(hit.meta.path, hit.anchor)
                            onSearchQueryChange("")
                        },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${hit.meta.category} · ${hit.meta.title}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = hit.sectionHeading,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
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

        // Expandable 21-file catalog drawer view
        if (showCatalogPicker) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReferenceCatalog.ALL_SHEETS.groupBy { it.category }.forEach { (cat, sheets) ->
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
                                onOpenSheet(s.path, null)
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
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                        onLinkClick = { href ->
                            val resolved = ReferenceCatalog.resolveRelativeLink(doc.meta.path, href)
                            if (resolved != null) {
                                onOpenSheet(resolved.first, resolved.second)
                            } else if (href.startsWith("http")) {
                                runCatching { uriHandler.openUri(href) }
                            }
                        },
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
                    Spacer(Modifier.height(36.dp))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetQuickSwitchBar(
    currentMeta: ReferenceSheetMeta,
    trainingRestFilter: Int,
    applyQuota: Boolean,
    hasQuota: Boolean,
    onSwitchSheet: (ReferenceSheetMeta) -> Unit,
    onChangeDayFilter: (Int) -> Unit,
    onToggleApplyQuota: (Boolean) -> Unit,
) {
    val curPhase = currentMeta.phaseTag ?: "CUTTING"
    val curSlot = currentMeta.slotKey ?: "early_morning"

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Layer 1 + Quota substitution switch
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = curPhase == "CUTTING",
                    onClick = {
                        ReferenceCatalog.findPlanSheet("CUTTING", curSlot)?.let(onSwitchSheet)
                    },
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
            }
            if (hasQuota) {
                FilterChip(
                    selected = applyQuota,
                    onClick = { onToggleApplyQuota(!applyQuota) },
                    label = { Text(if (applyQuota) "✓ 已代入我的配额算克数" else "代入我的配额算克数") },
                )
            }
        }

        // Layer 2: Horizontal Training Time Slot Capsules
        val siblingSheets = remember(curPhase) {
            ReferenceCatalog.ALL_SHEETS.filter { it.phaseTag == curPhase }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            siblingSheets.forEach { s ->
                FilterChip(
                    selected = s.path == currentMeta.path,
                    onClick = { onSwitchSheet(s) },
                    label = { Text(s.slotLabel ?: s.title) },
                )
            }
        }

        // Layer 3: Training Day (Green) vs Rest Day (Blue)
        if (currentMeta.slotKey != "no_lift") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = trainingRestFilter == 0,
                    onClick = { onChangeDayFilter(0) },
                    label = { Text("全篇浏览") },
                )
                FilterChip(
                    selected = trainingRestFilter == 1,
                    onClick = { onChangeDayFilter(1) },
                    label = { Text("🟢 只看力训日饮食") },
                )
                FilterChip(
                    selected = trainingRestFilter == 2,
                    onClick = { onChangeDayFilter(2) },
                    label = { Text("🔵 只看休息日饮食") },
                )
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
