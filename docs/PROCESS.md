# 开发进度追踪（`docs/PROCESS.md`）

## 当前修复

- [x] 新手设置草稿、心率速算与同步返回
- [x] 指南正文、问答跳转、多词高亮与紧凑筛选
- [x] 日记卡片、供能比差值与多任务图标
- [x] 三项评分的输入、存储、日汇总与长期统计
- [x] 12 项 JVM 测试通过，Release APK 编译并验签。核对了指南资源、问答锚点和启动 Activity 的图标配置；多任务卡片外观待真机核验。

## v0.2.0 · 科学审核、全视频字幕时间戳、莫兰迪灵动岛与文档交互化（已完成）

完整落地 `README.md` 全部 14 项开发计划并对照 4 部好人松松视频 SRT 与 19 表 XLSX 完成科学性审核：

- [x] **科学审核与视频资料整合**：核对 4 部视频 SRT 字幕与 19 张 XLSX 原表公式，新增 `视频精华与时间戳索引.md`，全部 22 篇文档嵌入 197 处精确到秒的 B 站跳转链接，抽帧 10 张压缩 WebP 图示，`build.gradle.kts` 严格排除 `.mp4/.xlsx/.srt` 不打入安装包
- [x] **提示词与微营养素语法升级**：`AiPromptDefaults` 校对 23:10 营养率并末尾预留 `---\n` 语音补充区；`MealParser` 与 `MarkdownCodecs` 支持 `| 纤维: 油: 盐: 钠: 维: 氨:` 扩展解析、日汇总与往返持久化
- [x] **原生 LaTeX、Fuzzy Find 与嵌入式速算小程序**：`LatexMathFormatter` + `LatexFormulaCard` 原生渲染分式与符号；`FuzzyMatcher` 支持跳字与同义词模糊检索；`ReferenceMiniApps` 提供食物重量反算、心率有氧（对齐表 16 `ROUND(-1)` 与 90–120kg 阶梯递减）、水果置换主食三合一小程序与表 1–15 富文本分餐卡片，目录支持按用户阶段与力训习惯一键筛选
- [x] **日记与交互全面重构**：新手引导（推荐 Gemini / 蚂蚁阿福 + 语音补充）、每日一句（跳文档与视频时间戳）、莫兰迪三色系三档亮度灵动岛胶囊（满足 WCAG 4.5:1 对比度）、餐次一键展开/折叠、原始/计入双行 + 竖排前置供能比、预览胶囊直达时钟式 TimePicker 与快捷改名
- [x] **一键设置与统计界面增强**：一键设置与设置页按体重动态给出有氧建议并一键跳转表 16 及公式文档；统计页新增实测体重 + BMI 双曲线（身高变化隐式反映在 BMI）

---

## v0.1.1 · 全功能完整交付与松松离线库集成（已完成）

针对 v0.1.0 试用反馈，已完整实现顶层设计与 `docs/01~04` 全部产品能力、交互细节与发布自动化：

- [x] **工程与图标资源挂载**：接入 `DocumentFile`、`WorkManager`、Material 图标、Adaptive Icon 定制碳蛋脂图标（`docs/assets/icon.png` + `mipmap-*` + `app_logo`），并将 `reference/好人松松/` 共 21 篇离线 Markdown 随 APK Assets 打包
- [x] **领域层全量引擎（`domain`）**：
  - 好人松松公式推荐引擎（`SongSongFormulaEngine`：BMI、Mifflin-St Jeor BMR、日常消耗 `÷0.7`、力训消耗、有氧平摊 `÷7`、阶段缺口/盈余、扣脂后碳蛋分配、力训日/休息日固定蛋白脂肪联动）
  - 三种目标模式（公式推荐 / 手填热量与供能比 / 手填每公斤 `g/kg` 配额）
  - 历史时间线解析（`EffectivePlanResolver`：改今天 vs 改历史日严格边界、补记旧日追溯生效计划与体重、更新体重后差值确认采用机制）
  - 增强版 AI 估餐提示词（融合松松定量基准与吸油/高脂坑点，强制最后输出唯一一行 Markdown 代码块方便一键复制）与支持代码块围栏提取的 `MealParser`
- [x] **Markdown SSOT 持久化与备份（`data`）**：
  - `journal/YYYY/MM/YYYY-MM-DD.md`（支持 `day-v1` 无感自动升级至 `day-v2` 完整快照，严守第一个 `---` 神圣分界线逐字节保留自由备注）
  - `profile/measurements.md`、`profile/plans.md`、`settings/preferences.md`、`settings/ai-prompt.md` 及资料库个人批注副本
  - 原子落盘、跨文件 `.tx/pending-commit.txt` 事务恢复、SAF 整目录导入导出与冲突副本保护
- [x] **UI / UX 全界面与微交互（`ui`）**：
  - 晨间薄荷治愈色板 `CpfTheme.kt` + `LocalCpfColors`（浅色/深色自适应、`tnum` 等宽数字）
  - 左侧抽屉导航（今天 / 统计与打卡 / 松松饮食指南 + 按月/按周/按日分组与关键词过滤历史列表 + 底部设置与一键复制提示词；宽屏常驻适配）
  - 顶部醒目**红色「⚡ 一键设置身体与饮食目标」胶囊按钮** + 实时显示**身高 · 体重 · BMI**胶囊
  - 日页完整 7 大组件（`DaySummaryCard` 展开三项进度条与计算依据溯源、`SevenDayCalorieSparkline` 7日断线趋势图、`MealEntryCard` 双分母占比与快捷操作、`DualAddBottomBar` 键盘自适应、`MarkdownSplitNoteSection` 原生 Markdown 渲染与原地编辑）
  - 统计与打卡热力图页（当日累计折线与分餐 C/P/F 柱状图、近 7 日/月度趋势与空白日防拉低均值、月度打卡热力图点击补记）
  - 松松离线资料库原生渲染页（跨 19 表全文搜索高亮、表 1–15 阶段/时段/力训休息三维丝滑秒切、`[代入我的配额算克数]` 动态换算、表 16 体重列自动前置吸附与有氧平摊计算器、锚点溯源跳转与个人批注）
  - 设置与目标 4 大圆角卡片页 + 每周体重提醒调度
- [x] **文档规范、Changelog 与 GitHub Release 自动化**：
  - 新增 [`CHANGELOG.md`](../CHANGELOG.md) 记录各版本改动与对应 Git 提交，更新 [`agent.md`](../agent.md) 固化规范
  - `scripts/release.py --github` 与 `just release <version> --github` 一键通过 `gh` 将安装包及区间提交记录发布至 GitHub Release

---

## v0.1.0 · 日记闭环（已完成 · `c0cd137`）

| 工作 | 进度 |
| --- | --- |
| 核对交互与数学契约、建立 Android 工程 | 已建立单模块 Compose 工程，最低 API 31 |
| 三项克数解析、热量与双分母占比 | 已实现，标签按位置识别，备注数字不参与计算 |
| 按日期保存 Markdown、保留自由笔记 | 已实现，先刷盘再原子替换，空白浏览不建文件 |
| 今日页、粘贴、编辑、撤销、手设目标 | 已实现，单餐系数随餐保存，可编辑原始输入和时间 |
| 两餐算例回归与 APK 构建 | JVM 测试通过，release 包已验签；API 37 模拟器冷启动验证通过 |
