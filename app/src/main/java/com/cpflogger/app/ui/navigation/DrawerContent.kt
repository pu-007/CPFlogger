package com.cpflogger.app.ui.navigation

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cpflogger.app.MainRoute
import com.cpflogger.app.R
import com.cpflogger.app.domain.DaySummary
import com.cpflogger.app.domain.HistoryGroupMode
import com.cpflogger.app.domain.display
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.WeekFields
import java.util.Locale

@Composable
fun CpfDrawerContent(
    currentRoute: MainRoute,
    selectedDate: LocalDate,
    summaries: List<DaySummary>,
    groupMode: HistoryGroupMode,
    onChangeGroupMode: (HistoryGroupMode) -> Unit,
    onSelectToday: () -> Unit,
    onSelectStats: () -> Unit,
    onSelectLibrary: () -> Unit,
    onSelectReference: () -> Unit,
    onSelectSettings: () -> Unit,
    onSelectHistoryDate: (LocalDate) -> Unit,
    onCopyPrompt: () -> Unit,
    ai: Boolean,
) {
    var searchHistoryQuery by rememberSaveable { mutableStateOf("") }
    var collapsedGroups by rememberSaveable { mutableStateOf(setOf<String>()) }

    val filteredSummaries = remember(summaries, searchHistoryQuery) {
        val q = searchHistoryQuery.trim().lowercase()
        summaries.sortedByDescending { it.date }.filter { s ->
            q.isEmpty() || s.searchKeywords.lowercase().contains(q) || s.date.toString().contains(q)
        }
    }

    val grouped = remember(filteredSummaries, groupMode) {
        val wf = WeekFields.ISO
        when (groupMode) {
            HistoryGroupMode.MONTH -> filteredSummaries.groupBy {
                "${it.date.year}年 ${"%02d".format(it.date.monthValue)}月"
            }
            HistoryGroupMode.WEEK -> filteredSummaries.groupBy {
                "${it.date.year} 第${it.date.get(wf.weekOfWeekBasedYear())}周"
            }
            HistoryGroupMode.DAY -> mapOf("全部历史记录" to filteredSummaries)
        }
    }

    val rowFmt = remember { DateTimeFormatter.ofPattern("MM-dd E", Locale.CHINA) }

    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.width(305.dp),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // App Brand Header with new icon!
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.app_logo),
                    contentDescription = "碳蛋脂图标",
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Column {
                    Text("碳蛋脂 · CPF", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "纯本地 Markdown 饮食手账",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 3 Top Fixed Destinations
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NavigationDrawerItem(
                    label = { Text("📖 今天", fontWeight = FontWeight.SemiBold) },
                    selected = currentRoute == MainRoute.DAY && selectedDate == LocalDate.now(),
                    onClick = onSelectToday,
                    modifier = Modifier.height(48.dp),
                )
                if (ai) NavigationDrawerItem(
                    label = { Text("AI 助手", fontWeight = FontWeight.SemiBold) },
                    icon = { com.cpflogger.app.ui.components.Glyph(com.cpflogger.app.ui.components.MealGlyph.Magic) },
                    selected = currentRoute == MainRoute.CHAT, onClick = onCopyPrompt,
                    modifier = Modifier.height(48.dp),
                )
                NavigationDrawerItem(
                    label = { Text("饮食库", fontWeight = FontWeight.SemiBold) },
                    icon = { com.cpflogger.app.ui.components.Glyph(com.cpflogger.app.ui.components.MealGlyph.Bowl) },
                    selected = false, onClick = onSelectLibrary,
                    modifier = Modifier.height(48.dp),
                )
                NavigationDrawerItem(
                    label = { Text("📊 统计与打卡", fontWeight = FontWeight.SemiBold) },
                    selected = currentRoute == MainRoute.STATS,
                    onClick = onSelectStats,
                    modifier = Modifier.height(48.dp),
                )
                NavigationDrawerItem(
                    label = { Text("📚 松松饮食指南（19表）", fontWeight = FontWeight.SemiBold) },
                    selected = currentRoute == MainRoute.REFERENCE,
                    onClick = onSelectReference,
                    modifier = Modifier.height(48.dp),
                )
            }

            HorizontalDivider(
                Modifier.padding(vertical = 10.dp, horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )

            // Middle Scrollable History Section Header
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "历史日记 (${summaries.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    HistoryGroupMode.entries.forEach { mode ->
                        Surface(
                            onClick = { onChangeGroupMode(mode) },
                            color = if (groupMode == mode) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = CircleShape,
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (groupMode == mode) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchHistoryQuery,
                onValueChange = { searchHistoryQuery = it },
                placeholder = { Text("搜历史日期、菜名或备注…") },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )

            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (filteredSummaries.isEmpty()) {
                    item {
                        Text(
                            text = "还没有历史记录，记下第一餐就会自动归档到这里。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                } else {
                    grouped.entries.forEachIndexed { groupIdx, (groupTitle, itemsInGroup) ->
                        val isCollapsed = groupTitle in collapsedGroups
                        item(key = "hdr_$groupTitle") {
                            Surface(
                                onClick = {
                                    collapsedGroups = if (isCollapsed) collapsedGroups - groupTitle else collapsedGroups + groupTitle
                                },
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(groupTitle, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(if (isCollapsed) "展开 (${itemsInGroup.size}) ▾" else "收起 ▴", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                        if (!isCollapsed || groupIdx == 0 && collapsedGroups.isEmpty()) {
                            items(itemsInGroup, key = { it.date.toString() }) { s ->
                                val isCurrent = currentRoute == MainRoute.DAY && selectedDate == s.date
                                val rightBadge = when {
                                    s.mealCount > 0 -> "${s.adjustedMacros.kcal.display(0)} kcal · ${s.mealCount}餐"
                                    s.measuredWeightKg != null -> "体重 ${s.measuredWeightKg.display()}kg"
                                    s.hasUserNote -> "📝 备注"
                                    else -> "空白"
                                }
                                Surface(
                                    onClick = { onSelectHistoryDate(s.date) },
                                    color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = s.date.format(rowFmt),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        )
                                        Text(
                                            text = rightBadge,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Bottom Fixed Bar: Settings & Quick Copy AI Prompt
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalButton(
                    onClick = onSelectSettings,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("⚙️ 设置与目标")
                }
                if (!ai) OutlinedButton(
                    onClick = onCopyPrompt,
                    shape = CircleShape,
                ) {
                    Text("📋 提示词")
                }
            }
        }
    }
}
