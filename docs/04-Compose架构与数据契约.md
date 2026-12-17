# Compose 架构与数据契约

本应用为单 `:app` 模块，采用 Kotlin、Jetpack Compose 和 Material 3。本文描述当前实现，文件位置以 `app/src/main/java/com/cpflogger/app/` 为起点。

## 文件职责

| 位置 | 职责 |
| --- | --- |
| `MainActivity.kt` | 页面组合、抽屉导航、面板与系统交互入口 |
| `DayModel.kt` | `AndroidViewModel`，持有 `AppUiState` 与 `StateFlow`，通过协程读写数据 |
| `domain/` | 无 Android 依赖的模型、输入解析、营养计算、历史计划解析、图表数据、工具与知识条目 |
| `data/Journal.kt` | 日记、计划、实测、偏好、提示词、导入导出与冲突处理 |
| `data/MarkdownCodecs.kt` | Markdown 编解码、可选元数据、内容校验与自由备注保留 |
| `data/AtomicFiles.kt` | 严格 UTF-8 读取、原子替换与跨文件事务恢复 |
| `data/ReferenceRepository.kt` | 随包指南、全文搜索与个人批注 |
| `ui/components/` | 摘要、餐卡、图表、原生 Markdown、计算工具等组件 |
| `ui/screens/`、`ui/sheets/` | 统计、设置、指南及各类编辑面板 |
| `ui/theme/`、`system/` | Aqua 主题，以及备份和提醒等系统桥接 |

当前页面使用同一个 `DayModel` 状态入口，不要求为每页建立独立 ViewModel。资料由原生 Compose 渲染，无 WebView。资料原片、字幕与 XLSX 留在源码参考目录，APK 只包含阅读所需内容。

## 计算精度

### 公式与扩展字段

- `EnergyFormulas.kt` 保留默认 Mifflin，并提供需要可靠去脂体重的 Cunningham。计划附加 `bmrMethod` 和 `leanMassKg`，缺失时读取为旧版默认公式。
- 两种公式沿用原表活动量和宏量分配假设。18 岁以下不给出自动热量目标，手动记录可用。去脂体重仅使用采用值，不从体重变化自动反推。
- `ReferenceCalculators.metCardio()` 使用 `(MET−1)×kg×分钟/60` 估算新增活动热量，原表心率算法独立保留。
- `MealExtras.vitaminHints` 的 `null` 表示未知或未评估，空集合表示评估未提示，非空集合表示关注代号。编码使用 `缺维:`，旧 `维:` 自由文字兼容保留。
- AI 每轮输出最新整餐估算框，扩展字段包括纤维、油、三评分、氨基酸来源和缺维。盐只给评分。旧盐和钠数值可往返保存。前三项克数未知时进入纠错，未知评分跳过平均。
- `intakeStats()` 只汇总记餐日。目标完成度按同组日期的总摄入与总目标计算。估计缺口要求当天有消耗数据，计划缺口还要求有目标，两者分别显示参与天数。

- 营养克数与热量统一用 `BigDecimal` 计算。碳水、蛋白质、脂肪分别为 4、4、9 kcal/g。
- 餐次的原始克数乘该餐保存的系数，得到计入克数。修改默认系数不重算已有餐次。
- 热量显示四舍五入到整数，克数与百分比最多一位小数，省去尾随 `.0`。
- 百分号前置，如 `%54`。分母缺失或为零显示 `—`。
- 供能比按照热量化简，小整数近似的每项误差不超过 0.5 个百分点。近似值带 `≈`，必要时回退到精确比。
- 每餐的「占今天已吃」与「占全天配额」使用不同分母。前者随当日记录变化，后者以该日目标为准。
- 绘图时才转换为浮点坐标。日统计通过 `mealChartPoints()` 先按时间及稳定 UUID 排序，再精确累加。图表与餐次选择共用横向滚动区域，餐次宽度随字体放大。

`MealParser.kt` 接受三个非负克数及可选 `#备注`，保留纠错原文。热量单位、范围、多组数字和缺项返回纠错结果。评分与可选微营养字段沿用统一解析和持久化路径。

## 历史快照与消耗估计

`EffectivePlanResolver` 按生效日期与修订时间选择计划。新日期使用对应计划和测量，已保存日记使用自己的快照。新的一天有力训习惯时默认休息日，切换日型仅影响所选日期。

`EnergyEstimate` 保存采用计划对应的基础代谢、休息日维持消耗和力训日维持消耗。每周有氧预估除以 7，力训消耗只加到力训日。更新体重先保存实测，确认采用目标后才更新目标和消耗估计。

首页目标余量为目标减摄入。详情中的计划缺口为维持消耗减目标，当前估计差额为维持消耗减已记录摄入。缺少消耗快照的旧日记显示暂无估计，不用新资料反推历史。未记完的一天不作为全天减脂成果。

## 每周有氧复盘

`weekEndingOn()` 按周一至周日划分，复盘保存在该周周日的日记元数据中。

`WeeklyCardioReview` 分别保存复盘时周预估、实际分钟数、可选实际热量，以及可选的下周时长和热量。实际记录只用于回顾，不回写本周目标或消耗快照。

`Journal.saveWeeklyCardioReview()` 将周日日记与可选计划修订作为同一批事务提交。新计划从下周一生效，公式目标由 `withWeeklyCardio()` 重新计算，手动目标保持原值。历史周不能修改过去的计划。仅修改实际记录时保留之前已安排的下周计划，已有餐次、笔记与已保存未来日记均不改写。

## Markdown 格式

| 路径 | 数据 |
| --- | --- |
| `journal/YYYY/MM/YYYY-MM-DD.md` | 当日目标、身体和消耗快照、餐次、复盘及笔记 |
| `profile/measurements.md` | 每次实测，含稳定 ID 和记录时间 |
| `profile/plans.md` | 各次计划修订、公式参数、目标和每周有氧预估 |
| `settings/preferences.md` | 外观、提醒、分组和其他偏好 |
| `settings/ai-prompt.md` | 可编辑的外部 AI 提示词 |

个人数据第一个独占一行的 `---` 为程序区与自由备注区的分界。支持 LF、CRLF 和文件末尾，带额外空格的行不视为分界。下方文本逐字节保留，包含空行、代码块和后续分隔线。个人资料批注另用 `<!-- cpf:begin-personal-note -->` 标识。

当前日记写入 `day-v2`，兼容读取 `day-v1`。机器字段使用单行 HTML 注释，不使用 YAML frontmatter。新增字段均可选。

| 注释字段 | 含义 |
| --- | --- |
| `energyBmr`、`energyRest`、`energyTraining` | 当日采用的消耗估计 |
| `cardioPlanned`、`cardioMinutes`、`cardioActual` | 本周复盘时预估、实际分钟与可选热量 |
| `cardioNextMinutes`、`cardioNextKcal` | 复盘安排的下周预估 |
| 计划的 `cardioMinutes` | 可选每周预计分钟数 |
| 偏好的 `theme` | `SYSTEM`、`LIGHT`、`DARK`，旧版缺失或未知值回落到 `SYSTEM` |

餐次使用 UUID 保存时间、时区、原始克数、系数、备注及评分，派生结果由原始数据重新计算。

## 写入与导入

`Journal` 公开读写通过 `@Synchronized` 串行化。先落盘，再刷新页面并提示成功。单文件写入临时文件并刷盘后原子替换，跨文件写入由 `AtomicFiles.commitBatch()` 使用 `.tx/pending-commit.txt` 恢复日志，启动时重放未完成事务。

导入先严格解析，再比较快照、餐次、消耗估计、复盘与笔记。重复记录不重复加入，不同有效版本保留冲突副本。程序区校验失败时报告具体日期并保留可恢复内容。统计从 Markdown 读取和重建，不把缓存当作事实来源。

## 回归入口

使用 `just test`、`just build`、`just install-debug` 和 `just verify-apk`。`JournalTest.kt` 覆盖计算、旧版读取、跨文件事务、同日多次实测、历史生效、自由备注、导入冲突、多餐排序、图表点击、有氧复盘和工具输入边界。界面另由模拟器亲自核验，检查记录见 [内容与配图核验](05-内容与配图核验.md)。
