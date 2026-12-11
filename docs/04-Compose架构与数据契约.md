# Kotlin + Jetpack Compose 工程架构与持久化契约

> 本文档面向开发者与 AI 编码 Agent，把所有计算精度、解析正则、Markdown 原子落盘与 Compose 状态流定死，确保写代码时零猜测、易测试、好拓展。

---

## 1. 模块与包结构（Single-Module Clean Feature Architecture）

首版采用单 `:app` 模块起步，内部严格保持**纯 Kotlin 领域层零 Android 依赖**，所有核心公式与 Markdown 解析器都可在本地 JVM 上毫秒级跑完单元测试。

```text
com.cpflogger.app/
├── domain/                  # 纯 Kotlin（禁止 import android.*）
│   ├── model/               # BigDecimal 精度模型：MacrosGrams, MealEntry, DaySnapshot, PlanConfig, DayType, Phase
│   ├── parser/              # MealInputParser（解析 60/30/10 #备注 与容错诊断）
│   ├── calculator/          # NutritionCalculator, RatioSimplifier, SongSongFormulaEngine
│   └── timeline/            # EffectivePlanResolver（按日期查找当时生效的目标、体重、修正系数）
├── data/                    # Markdown 真实数据源 + 轻量内存/文件索引
│   ├── markdown/            # DayMarkdownCodec, ProfileMarkdownCodec, SplitBoundaryPreserver
│   ├── repository/          # JournalRepository, PlanRepository, ReferenceRepository
│   └── saf/                 # SafImportExportManager（整目录原子导出、幂等合并与冲突副本）
├── system/                  # Android 系统桥接
│   ├── ClipboardHelper.kt   # 仅在用户点击「智能粘贴」时前台读取一次
│   └── ReminderScheduler.kt # WorkManager 每周本地时间测量提醒
└── ui/                      # Jetpack Compose (Material 3)
    ├── theme/               # CpfTheme.kt：Gruvbox Light/Dark、Type、CpfExtendedColors
    ├── navigation/          # CpfNavHost.kt + Modal/PermanentNavigationDrawer
    ├── components/          # 7 大复用无状态组件（DaySummaryCard, MealEntryCard 等）
    ├── day/                 # DayScreen, DayViewModel, DayUiState
    ├── stats/               # StatsScreen, StatsViewModel（日/周/月图 + 热力图）
    ├── reference/           # ReferenceScreen, ReferenceViewModel（松松19表丝滑切换器）
    └── settings/            # SettingsScreen, SettingsViewModel
```

---

## 2. 核心领域模型与数学契约（严谨无浮点漂移）

### 2.1 精度与舍入铁律
- **内部运算一律使用 `java.math.BigDecimal`**（绝不用 `Float` / `Double` 累加营养素，避免 `0.1 + 0.2 = 0.30000000000000004`）。
- **能量系数常量**：碳水 `4` kcal/g，蛋白质 `4` kcal/g，脂肪 `9` kcal/g。
- **展示层格式化规则**：
  - **热量 (kcal)**：`HALF_UP` 四舍五入取整数（如 `540 kcal`）。
  - **克数 (g)**：最多保留 1 位小数，尾随 `.0` 自动省去（`72.0` → `72 g`，`44.44` → `44.4 g`）。
  - **百分比**：**百分号统一前置**！`分子 ÷ 分母 × 100`，`HALF_UP` 最多保留 1 位小数，整数省去 `.0`（如 `%50`、`%53.3`、`%0`）；分母缺失或为 0 时返回 `"—"`。

### 2.2 关键不可变数据结构（`@Immutable` 赋能 Compose 跳过重组）

```kotlin
@Immutable
data class MacrosGrams(
    val carbs: BigDecimal,
    val protein: BigDecimal,
    val fat: BigDecimal,
) {
    val caloriesKcal: BigDecimal
        get() = carbs.multiply(FOUR) + protein.multiply(FOUR) + fat.multiply(NINE)

    fun scaledBy(factor: BigDecimal): MacrosGrams = MacrosGrams(
        carbs = carbs.multiply(factor),
        protein = protein.multiply(factor),
        fat = fat.multiply(factor),
    )
}

enum class Phase { CUTTING, BULKING }
enum class DayType { TRAINING, REST, NO_LIFT_DAILY }
enum class TargetMode { FORMULA_RECOMMENDED, MANUAL_RATIO, MANUAL_PER_KG }

@Immutable
data class MealEntry(
    val id: String,                  // ULID 或 UUIDv7，保证跨设备导入幂等去重
    val time: LocalTime,             // 用餐时刻 HH:mm
    val rawMacros: MacrosGrams,      // 外部 AI 估算或手填的原始克数
    val appliedFactor: BigDecimal,   // 入账时锁定的系数（如 1.20；点「按原值」则为 1.00）
    val isExactWeight: Boolean,      // 用户是否显式勾选「按原值 ×1.00」
    val note: String,                // # 后面的食物备注（纯单行安全文本）
) {
    val adjustedMacros: MacrosGrams get() = rawMacros.scaledBy(appliedFactor)
}
```

### 2.3 输入解析器（`MealInputParser`）状态机契约
```kotlin
sealed interface ParseMealResult {
    data class Success(
        val raw: Macros,
        val note: String,
        val extras: MealExtras = MealExtras.EMPTY, // 可选 `| 纤维:Xg 油:Xg 盐:Xg 钠:Xmg 维:... 氨:...`
    ) : ParseMealResult
    data class NeedsCorrection(
        val rawInput: String,
        val reason: CorrectionReason, // MISSING_NUMBERS, TOO_MANY_NUMBERS, HAS_RANGE, HAS_KCAL_UNIT, EMPTY_OR_UNRELATED
    ) : ParseMealResult
}
```
**解析步骤（顺序不可乱）**：
1. 按**第一个半角 `#` 或全角 `＃`** 将输入一分为二：左侧为 `numbersPart`，右侧 `trim()` 后将换行替换为空格作为 `note`（`note` 里的任何数字如 `#2个鸡蛋` 绝不参与左侧提取）。
2. 检查 `numbersPart`：
   - 若含 `kcal` / `大卡` / `千卡`（不区分大小写）→ 返回 `NeedsCorrection(..., HAS_KCAL_UNIT)`。
   - 若数字之间含范围连接符 `~` / `-` / `–` / `—` / `至`（如 `60-80`）→ 返回 `NeedsCorrection(..., HAS_RANGE)`。
3. 从头到尾匹配三个字段。每个字段可带本位置的中英文标签、冒号和克数单位。第一项只接受碳水标签，第二项只接受蛋白质标签，第三项只接受脂肪标签。字段间使用空白或一个分隔符（`/／,，、`）及可选空白。`P60 C30 F10`、`60//30/10` 和未知文字都保留原文进入纠错。
4. 若解析出恰好 **3 个非负有限十进制数** → 返回 `Success`；若为 0 个 → `EMPTY_OR_UNRELATED`；若 1–2 个 → `MISSING_NUMBERS`；若 ≥4 个 → `TOO_MANY_NUMBERS`。

### 2.4 供能比化简算法（`RatioSimplifier`）
输入三项热量 `(cKcal, pKcal, fKcal)`：
1. 若三项全为 0 → 返回 `"—"`。
2. 同乘精度因子化为非负整数 `(C, P, F)`，除以三者的最大公约数 `gcd` 得到精确整数比 `(c0, p0, f0)`。
3. 若 `max(c0, p0, f0) <= 16` → 直接输出 `"$c0:$p0:$f0"`（不带 `≈`）。
4. **小整数近似优选**：在 `0..16` 空间枚举 `(x, y, z)`（原值为正的项候选必须 `>= 1`，原值为 0 的项固定为 `0`），检查每项供能份额误差 `|x/(x+y+z) - c0/(c0+p0+f0)| <= 0.005`（即 **0.5 个百分点**）。若存在合格解，选 `x+y+z` 最小者（同和选最大单项误差最小者），输出 `"≈ $x:$y:$z"`。
5. **一位小数回退**：依次令最大项缩放至 `M ∈ 2..10`，其余项按比例保留 1 位小数（尾 `.0` 省去，如 `1.1:2:0.8`）；若完全精确则不加 `≈`，若在 0.5 个百分点误差内则加 `≈`；极端比例仍超误差则回退精确整数比。

---

## 3. Markdown 单一事实来源（SSOT）文件格式契约

### 3.1 铁律：第一个独占一行的 `---` 是神圣边界
个人数据 Markdown 以第一个仅含三个半角短横的整行为界，允许 LF、CRLF 或文件末尾。识别前不裁剪空白，` ---` 和 `--- ` 都是普通内容。分界行的换行符之后即为自由备注的第一个字节。
- **分界线上方（Programmatic Zone）**：由程序生成与解析。严禁使用 YAML Frontmatter（因为 Frontmatter 自带两个 `---`，会破坏第一条 `---` 边界规则）！结构化机器元数据统一放在顶部的 HTML 注释行 `<!-- cpf:meta ... -->` 中，普通 Markdown 阅读器预览时完全隐形、干净美观。
- **分界线下方（User Free-Note Zone）**：**逐字节原样保留（Byte-for-Byte Preservation）**。用户写空行、代码块、列表，甚至在笔记里再写十条 `---` 分割线，程序重算上方餐次并重存文件时，分界线下方的字符串必须一字不改地拼回去！

### 3.2 每日文件标准模版（`journal/YYYY/MM/YYYY-MM-DD.md`）

当前日记写入 `day-v2`，仍可读取 `day-v1`。日期快照保存当日目标、日型、阶段、身体资料和新餐系数。餐次保存自己的 UUID、时间、时区、原始克数、系数和评分，展示时计算修正后克数。第一条独占一行的 `---` 以下保留用户笔记，离线指南副本使用 `<!-- cpf:begin-personal-note -->` 单独标记批注。

`profile/measurements.md` 按测量 UUID 合并，每次保存身高体重均保留。同日按记录时间排序，旧版缺少时间的记录只显示日期。`profile/plans.md` 保存各次档案修订，按生效日和创建时间解析历史目标。导入先解析再按事务一起落盘，日期快照或同一餐次存在不同修改时保留冲突副本，供用户选择。

`settings/preferences.md` 的 `cpf:prefs-v1` 注释保存提醒、历史分组、资料库配额、新手引导和外观偏好。外观字段固定为 `theme=SYSTEM | LIGHT | DARK`，默认 `SYSTEM`。旧版备份缺少该字段或值无法识别时同样回落到 `SYSTEM`，未知新值不会阻止其余偏好与自由备注导入。

```markdown
<!-- cpf:day-v1 date=2026-12-10 tz=Asia/Shanghai phase=CUTTING dayType=TRAINING newMealFactor=1.20 targetMode=MANUAL_RATIO targetKcal=2000 quotaC=250 quotaP=150 quotaF=44.44 heightCm=170 weightKg=68.0 measuredOn=2026-12-07 formulaVer=songsong-1.0 checksum=a94f2c1b -->
# 2026-12-10 星期四

## 已摄入 1080 / 2000 kcal · %54

- 减脂 · 力训日 · 新餐估算 ×1.20
- 身高 170 cm · 体重 68 kg · BMI 23.5 · 实测 2026-12-07
- 目标供能比 5:3:2（手设） · 实际供能比 15:8:7
- 碳水 135 / 250 g · %54
- 蛋白质 72 / 150 g · %48
- 脂肪 28 / 44.4 g · %63

## 餐次

<!-- cpf:meal id=01JERK8A10 time=08:10 raw=63/36/16 factor=1.00 exact=true note="" -->
- 08:10 · 540 kcal · 按原值 ×1.00 · 占已吃 %50 · 占配额 %27
  - 原始 63/36/16 g · 540 kcal · ×1.00 → 63/36/16 g · 540 kcal
  - 碳水占已吃 %46.7、占配额 %25.2
  - 蛋白质占已吃 %50、占配额 %24
  - 脂肪占已吃 %57.1、占配额 %36

<!-- cpf:meal id=01JERK9Z22 time=12:37 raw=60/30/10 factor=1.20 exact=false note="牛肉饭" -->
- 12:37 · 540 kcal · 牛肉饭 · 占已吃 %50 · 占配额 %27
  - 原始 60/30/10 g · 450 kcal · ×1.20 → 72/36/12 g · 540 kcal
  - 碳水占已吃 %53.3、占配额 %28.8
  - 蛋白质占已吃 %50、占配额 %24
  - 脂肪占已吃 %42.9、占配额 %27

---

下午训练前感觉有点饿，下次看看换个用餐时间有没有区别。
```

### 3.3 原子写入与跨文件事务提交
1. **单文件原子写**：使用每日期独立的 `Mutex` 串行写入 `YYYY-MM-DD.md.tmp`，`fsync` 刷盘后 `atomicMove` 覆盖正式文件。只有落盘成功才更新内存流并弹出「已记录」提示。
2. **双文件联动提交（Journal + Plan / Measurement）**：例如「在今日页修改目标并同步更新默认计划」，先写两份 `.tmp` 并在 `pending-commit.json` 记下事务号，全部 rename 完成后清除日志；若进程意外中断，下次冷启动自动重放完成恢复。
3. **快速索引缓存**：`cache/day-summaries.json` 缓存每日 `(date, mealCount, adjustedKcal, adjustedC/P/F, targetKcal, hasUserNote, hasMeasurement)`，使热力图和周/月统计秒开；缓存丢失或导入新目录后，直接扫描 `.md` 全量重建。

---

## 4. Compose 渲染与性能守则

1. **单向数据流 (UDF)**：每个页面唯一暴露 `StateFlow<ScreenUiState>`，事件统一通过 `sealed interface UiAction` 上报给 `ViewModel`，一次性副作用（如拉起剪贴板为空的输入面板、弹 `Snackbar` 撤销）通过 `Channel<UiEffect>` 发送。
2. **禁止在 Composable 内做公式运算或正则切分**：所有百分比字符串（`"%53.3"`）、化简供能比（`"15:8:7"`）、折线图归一化坐标均在 `ViewModel` 后台协程算好，封装进 `@Immutable` 的 `UiModel` 再交给界面。
3. **离线资料库自定义轻量渲染**：`reference/好人松松/` 下的 Markdown 不套笨重的 `WebView`！用原生 Compose `LazyColumn` 解析标题、列表、引用块与横向可滚动 `ScrollableTable`，切换力训日/休息日时共享滚动状态，达到 120Hz 原生丝滑帧率。
