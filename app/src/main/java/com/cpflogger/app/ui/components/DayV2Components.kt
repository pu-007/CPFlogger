package com.cpflogger.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cpflogger.app.domain.*
import com.cpflogger.app.ui.theme.LocalCpfColors
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Beginner Onboarding Guide Card on the Day screen:
 * - Recommends Gemini or 蚂蚁阿福 (higher estimation accuracy)
 * - Explains cross-checking discrepancy between AIs (ask AI to explain e.g. rice volume or cooking oil)
 * - Reminds users to add manual/voice context after pasting the prompt (e.g. "米饭只吃了一半 / 后来加了一碗")
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BeginnerOnboardingCard(
    onCopyPrompt: () -> Unit,
    onQuickSetup: () -> Unit,
    onOpenGuide: () -> Unit,
    onDismiss: () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "🌱 新手极简上手指南（语音 + AI 估餐最省心）",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                Row {
                    TextButton(
                        onClick = { expanded = !expanded },
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text(if (expanded) "收起" else "展开") }
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                    ) { Text("不再提示") }
                }
            }

            if (expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RichMarkdownText(
                        text = "1. 推荐外部 AI：优先用 **Gemini** 或 **蚂蚁阿福** 拍图估餐，食物定量与中餐识别相对更准。如果两个 AI 估值差别大，可以让其中一个展开说明拆解依据——核对是不是米饭估少了、肉量高估了，或针对某道吸油菜追问。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    RichMarkdownText(
                        text = "2. 粘贴提示词后别忘了补一句（强烈推荐语音输入 🎙）：提示词末尾自带 `---` 换行补充区，点复制粘贴后直接语音说清真实情况，例如：「图片里的米饭我只吃了一半，后来又加了一碗」「鸡腿去了皮」「红油汤没喝」，AI 会算得准得多！",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "3. 1 秒入账：复制 AI 最后给出的代码块（含碳蛋脂及可选纤维/油盐/维生素/氨基酸），回到这里点底部「＋ 智能粘贴」即可自动入账。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onCopyPrompt,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("📋 一键复制防坑提示词") }
                    FilledTonalButton(
                        onClick = onQuickSetup,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) { Text("⚡ 30秒一键配额") }
                    OutlinedButton(
                        onClick = onOpenGuide,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("📚 食物定量速查") }
                }
            }
        }
    }
}

/**
 * Daily SongSong Science Quote Card with one-tap jump to bundled docs & timestamped Bilibili video.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyKnowledgeTipCard(
    date: LocalDate,
    onOpenReference: (path: String, anchor: String?) -> Unit,
    onOpenVideo: (String) -> Unit,
) {
    var offset by rememberSaveable(date.toString()) { mutableIntStateOf(0) }
    val tip = remember(date, offset) { SongSongKnowledgeBase.dailyTipFor(date, offset) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = "💡 每日一句 · ${tip.badge}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
                TextButton(
                    onClick = { offset++ },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("换一条 ↻", style = MaterialTheme.typography.labelMedium)
                }
            }
            Text(
                text = tip.quote,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = { onOpenReference(tip.refPath, tip.refAnchor) },
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                ) {
                    Text("📖 查看对应文档依据 ↗", style = MaterialTheme.typography.labelMedium)
                }
                if (tip.videoUrl != null && tip.videoLabel != null) {
                    TextButton(
                        onClick = { onOpenVideo(tip.videoUrl) },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    ) {
                        Text("${tip.videoLabel} 原片讲解 ↗", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/**
 * Dynamic-Island style segmented Morandi pill for a single macro nutrient (C / P / F):
 * Three adjacent segments of the same Morandi color family at 3 distinct luminance levels:
 *   [Label + Grams (Deep)] | [占已吃 % (Mid)] | [占配额 % (Light)]
 */
@Composable
fun MorandiMacroIslandPill(
    symbol: String,
    label: String,
    gramsText: String,
    eatenPercent: String,
    quotaPercent: String,
    deepBg: Color,
    midBg: Color,
    lightBg: Color,
    deepFg: Color = Color.White,
    midFg: Color = Color.White,
    lightFg: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        border = BorderStroke(0.8.dp, deepBg.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Segment 1: Nutrient name + grams (deepest tone)
            Box(
                modifier = Modifier
                    .weight(1.15f)
                    .fillMaxHeight()
                    .background(deepBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = "$symbol $label $gramsText",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = deepFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Segment 2: 占已吃 % (medium tone)
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .background(midBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "已吃 $eatenPercent",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = midFg,
                    maxLines = 1,
                )
            }
            // Segment 3: 占配额 % (lightest tone)
            Box(
                modifier = Modifier
                    .weight(0.95f)
                    .fillMaxHeight()
                    .background(lightBg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "配额 $quotaPercent",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = lightFg,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Upgraded MealEntryCard featuring:
 * - External expand/collapse support (for one-tap "全部展开 / 全部折叠")
 * - Interactive clickable preview pills for Time (opens Clock TimePicker!) and Name (opens quick inline rename!)
 * - Raw & Adjusted displayed cleanly on two separate lines, with Energy Ratio placed vertically on the left separated by a divider
 * - 3-family Morandi Dynamic-Island segmented pills for Carbs / Protein / Fat (grams | 占已吃 | 占配额)
 * - Micronutrient & fiber/oil/salt/vitamin/amino-acid tags display when present
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MealEntryCardV2(
    day: Day,
    meal: Meal,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onQuickEditTime: () -> Unit,
    onQuickEditName: () -> Unit,
    onToggleExactFactor: () -> Unit,
    onEditContent: () -> Unit,
    onDelete: () -> Unit,
) {
    val ext = LocalCpfColors.current
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f

    Surface(
        onClick = onToggleExpand,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
    ) {
        Column(
            Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top Row: Clickable Time Pill + Calories + Clickable Name Pill + Expand Indicator
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Clickable Time Preview Capsule -> opens Material 3 Clock Picker directly!
                Surface(
                    onClick = onQuickEditTime,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                    shape = CircleShape,
                ) {
                    Text(
                        text = "🕒 ${meal.time}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                Text(
                    text = "${meal.adjusted.kcal.display(0)} kcal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )

                // Clickable Name Preview Capsule -> quick rename without full edit!
                Surface(
                    onClick = onQuickEditName,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = CircleShape,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = if (meal.note.isBlank()) "✏️ 添加菜名" else "✏️ ${meal.note}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (meal.note.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }

                Text(
                    text = if (expanded) "▴" else "▾",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Second Row: Total Meal Dynamic-Island pill (占已吃 | 占配额) + Factor Badge
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Meal total calorie share pill
                Surface(
                    shape = CircleShape,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "已吃 ${percent(meal.adjusted.kcal, day.total.kcal)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                        Box(
                            Modifier
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = "配额 ${percent(meal.adjusted.kcal, day.target?.kcal)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }

                val isExact = meal.isExactWeight || meal.factor.compareTo(BigDecimal.ONE) == 0
                Surface(
                    onClick = onToggleExactFactor,
                    color = if (isExact) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = CircleShape,
                ) {
                    Text(
                        text = if (isExact) "原值 ×1.00" else "系数 ×${meal.factor.display(2)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isExact) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }

                if (!meal.extras.isEmpty && !expanded) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = CircleShape,
                    ) {
                        Text(
                            text = "🥗 含微营养/油盐",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (expanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Spec: 原始 / 计入 分两行显示；供能比竖着显示在碳蛋脂三个前面并单独分隔出来
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Left vertical Energy Ratio block (standalone & separated!)
                        val ratioParts = remember(meal.adjusted.ratio) {
                            val cleaned = meal.adjusted.ratio.removePrefix("≈").trim()
                            val isApprox = meal.adjusted.ratio.startsWith("≈")
                            isApprox to cleaned.split(':')
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .width(56.dp)
                                .padding(end = 6.dp),
                        ) {
                            Text(
                                text = if (ratioParts.first) "供能比≈" else "供能比",
                                style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            if (ratioParts.second.size == 3) {
                                Text(
                                    text = "碳 ${ratioParts.second[0]}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) ext.carbs else ext.carbsDeep,
                                )
                                Text(
                                    text = "蛋 ${ratioParts.second[1]}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) ext.protein else ext.proteinDeep,
                                )
                                Text(
                                    text = "脂 ${ratioParts.second[2]}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) ext.fat else ext.fatDeep,
                                )
                            } else {
                                Text(
                                    text = meal.adjusted.ratio,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        // Vertical Separator
                        Box(
                            Modifier
                                .width(1.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )

                        // Right: Two distinct lines for 原始 and 计入
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(start = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = "原始",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = "${meal.raw.displaySlash()} g · ${meal.raw.kcal.display(0)} kcal",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        text = "计入",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = "${meal.adjusted.displaySlash()} g · ${meal.adjusted.kcal.display(0)} kcal（×${meal.factor.display(2)}）",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Morandi 3-Family Dynamic-Island Segmented Pills for Carbs, Protein, Fat
                val families = listOf(
                    Triple(ext.carbsDeep, ext.carbsMid, ext.carbsLight),
                    Triple(ext.proteinDeep, ext.proteinMid, ext.proteinLight),
                    Triple(ext.fatDeep, ext.fatMid, ext.fatLight),
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NUTRIENT_LABELS.forEachIndexed { idx, name ->
                        val amount = meal.adjusted.grams[idx]
                        val (cDeep, cMid, cLight) = families[idx]
                        val seg1Bg = if (isDark) cMid else cDeep
                        val seg2Bg = if (isDark) cMid.copy(alpha = 0.78f) else cMid
                        val seg3Bg = cLight
                        val seg3Fg = cDeep
                        MorandiMacroIslandPill(
                            symbol = NUTRIENT_SYMBOLS[idx],
                            label = name,
                            gramsText = "${amount.display()}g",
                            eatenPercent = percent(amount, day.total.grams[idx]),
                            quotaPercent = percent(amount, day.target?.quota?.get(idx)),
                            deepBg = seg1Bg,
                            midBg = seg2Bg,
                            lightBg = seg3Bg,
                            deepFg = Color.White,
                            midFg = Color.White,
                            lightFg = seg3Fg,
                        )
                    }
                }

                // Micronutrients, Fiber, Oil, Salt, Vitamins, Amino Acids display!
                val extraChips = remember(meal.extras) { meal.extras.toDisplayChips() }
                if (extraChips.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "🥗 微营养素 · 纤维 / 油盐 / 维矿 / 氨基酸",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                extraChips.forEach { (k, v) ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = CircleShape,
                                        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                    ) {
                                        Text(
                                            text = "$k：$v",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Action Bar
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onQuickEditTime) { Text("🕒 改时间") }
                    TextButton(onClick = onQuickEditName) { Text("✏️ 改菜名") }
                    TextButton(onClick = onToggleExactFactor) {
                        Text(if (meal.factor.compareTo(BigDecimal.ONE) == 0) "恢复系数" else "按原值 ×1.00")
                    }
                    TextButton(onClick = onEditContent) { Text("编辑明细") }
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = ext.gentleError),
                    ) { Text("删除") }
                }
            }
        }
    }
}
