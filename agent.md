# Agent 工程与产品铁律（`agent.md`）

在参与 **碳蛋脂（CPF）** 的任何代码编写、界面改动、文案调整、图标资源更新或版本发布前，请严格遵守以下不可违背的设计与工程原则。详细规格请查阅 [`docs/`](docs/README.md) 与 [`reference/好人松松/`](reference/好人松松/README.md)。

---

## 0. 开发过程、版本发布与 Changelog 规范

1. **目标平台与架构**：兼容 **Android 12+（`minSdk = 31`）**，Release 构建默认仅打包 **`arm64-v8a`**。
2. **统一构建入口（`justfile` + `VERSION`）**：
   - 版本号唯一事实来源为仓库根目录的 `VERSION` 文件，严禁在 `build.gradle.kts` 或 `justfile` 中硬编码版本号。
   - Android `versionName`、递增 `versionCode`（`主版 × 1,000,000 + 次版 × 1,000 + 修订`）、产物文件名 `release/CPF-<version>-arm64-v8a.apk` 与 Git 标签 `v<version>` 统一从 `VERSION` 派生。
   - 日常校验统一使用 `just test`（跑本地 JVM 单元测试）与 `just build`（编译 Release APK 并输出至根目录 `release/`）。
3. **任务拆解与进度同步**：任何功能开发须先拆解任务并实时维护 [`docs/PROCESS.md`](docs/PROCESS.md)，每完成一项能力或验收立即更新状态。
4. **强制维护 `CHANGELOG.md`（绑定 Git 提交哈希）**：
   - 每次发布新版本前，必须在仓库根目录 [`CHANGELOG.md`](CHANGELOG.md) 中记录该版本的所有功能变化、修复项，并**逐条或按版本列出对应的 Git 提交短哈希与提交说明**，确保每个版本演进可精确溯源。
5. **一键发布与 GitHub Release 上传**：
   - 本地打标发布：`just release <version>`（自动校验干净工作区、更新 `VERSION`、执行测试与构建、提交版本变更并打 Annotated Tag `v<version>`）。
   - 一键上传 GitHub Release：`just release <version> --github`（或 `just release-github <version>`），调用 `scripts/release.py --github` 推送分支与标签，并通过 GitHub CLI（`gh release create/upload`）将 `release/CPF-<version>-arm64-v8a.apk` 上传至远程仓库 Release，Release 文案自动汇总上一标签至当前标签之间的 Git Commit Messages。
6. **应用图标规范**：
   - 设计原图归档于 `docs/assets/icon.png`；Android 端统一配置 Adaptive Icon（`res/mipmap-anydpi-v26/ic_launcher.xml` 与 `ic_launcher_round.xml`，背景色 `#FDF7EA`，前景安全区 `res/drawable-nodpi/ic_launcher_foreground.png`）、各密度回退图标 `res/mipmap-*/ic_launcher*.png` 及应用内品牌标识 `res/drawable-nodpi/app_logo.png`。

---

## 1. 产品定位与外部 AI 协同铁律

1. **绝不在应用内绑死 AI API**：CPF 纯离线本地运行，零账号、零订阅、零 API Key 门槛。用户在外部任意 AI（豆包、千问、Kimi、ChatGPT 等）估餐对比后，通过「智能粘贴」或「手动输入」把选定的一行记入 CPF。
2. **输入语法唯一且克数统一（支持代码块一键复制）**：
   - 核心格式：`碳水克数 / 蛋白质克数 / 脂肪克数 #可选备注`（如 `60/30/10 #牛肉饭`）。三个数字**永远表示克数（g）**，热量按 `4 / 4 / 9 kcal/g` 自动折算；餐次统一以 `HH:mm` 用餐时刻标识。
   - 内置 AI 提示词须包含好人松松常见食物定量基准与吸油/高脂避坑要点，并要求 AI 最后单独输出 Markdown 代码块（` ```text ... ``` `），方便用户一键复制代码块后回 CPF「智能粘贴」直接解析入账。
3. **整餐估算 + 记餐后乘修正系数**：原松松套表在目标端乘了额外 `0.8`；CPF 采用「整餐估算」口径，目标端只乘真实阶段缺口/盈余（如减脂 `×0.80`、增肌 `×1.05`），而在记餐入账时对三项克数同步乘上阶段修正系数（如 `×1.20` 或 `×1.25`）；有称重或营养表的数据可单餐点「按原值 `×1.00`」。

---

## 2. 数据准确与历史不可篡改铁律

1. **计算一律用 `BigDecimal`**：严禁使用 `Float`/`Double` 累加克数或热量。显示时热量取整，克数与百分比最多 1 位小数（尾 `.0` 省去）。
2. **百分号一律前置，双分母并列**：格式严格写为 `%54`、`%53.3`（分母未知或为 0 显示 `—`）。每餐及展开的三项营养素同时提供**「占今天已吃」**和**「占全天配额」**。主比例统一展示**供能比**（化简误差上限 0.5 个百分点，近似值带 `≈`）。
3. **改今天 vs 改历史的严格边界**：
   - 在**今天**改目标 → 更新今日快照 + 今后**同阶段、同日型**默认目标，绝不改动历史记录和其他日型。
   - 在**历史日**改目标 → 仅修改那一天自己的快照。
   - 补记从未打开过的旧日 → 按截至该日生效的历史计划、体重和系数入账。
   - 调阶段修正系数 → 已入账的餐次保留原系数，仅新记的餐使用新系数。
   - 更新体重 → 立即更新今日 BMI 并记入测量表；公式模式下先展示新旧目标差值，**必须由用户点击确认采用**才更新目标。

---

## 3. Markdown 单一事实来源（SSOT）铁律

1. **第一个独占一行的 `---` 是神圣分界线**：
   - **上方为程序生成区**：严禁使用 YAML Frontmatter（因其包含两个 `---` 会破坏分界）！机器元数据统一使用单行 HTML 注释 `<!-- cpf:... -->`。
   - **下方为用户自由备注区**：重算或更新上方数据时，分界线下方的所有字符、空行、代码块乃至额外的 `---` 必须**逐字节原样保留**。
2. **先原子落盘，再提示成功**：所有写入必须先写 `.tmp` 临时文件并 `fsync` 刷盘后原子替换，跨文件操作通过 `.tx/pending-commit.txt` 事务日志保证一致。
3. **空白日 ≠ 0 大卡**：至少记 1 餐才算饮食打卡；漏记日在折线图中留缺口，统计均值只除以实际有记录的天数。

---

## 4. UI / UX 与「说人话」体验铁律

1. **技术栈**：纯原生 **Kotlin + Jetpack Compose (Material 3)**，`domain` 层保持零 Android 依赖；离线资料库（`reference/好人松松/` 共 21 篇 Markdown）通过 Assets 随包内置并用原生 Compose 组件渲染与全文搜索，严禁套用 WebView。
2. **清亮治愈绿 + 新人一键配置**：遵循 [`docs/01-UI视觉与主题规范.md`](docs/01-UI视觉与主题规范.md) 的晨间薄荷色板。日页顶部提供醒目的红色「⚡ 一键设置」胶囊按钮方便新人一屏配齐身体参数与公式推荐目标，并实时展示当前**身高 · 体重 · BMI**；热量超标使用温和的「暖琥珀色」如实提示差额，不用刺眼警报红指责用户。
3. **零门槛与最少点击**：首次打开直接进入今日页即可记餐，不弹强制问卷；合法剪贴板点击「智能粘贴」1 秒直接入账并给 `[撤销]`，只在格式有歧义时拉起带原文的纠错面板；仅在用户主动点击粘贴按钮时读取一次剪贴板。
4. **所有文案必须说人话**：弹窗、设置项副标题、纠错提示一律采用 [`docs/03-设置项与弹窗文案规范.md`](docs/03-设置项与弹窗文案规范.md) 中的直白短句，禁止向用户暴露工程黑话。

---

## 5. 文档导航地图

- 顶层方案：[`CPF-顶层设计.md`](CPF-顶层设计.md)
- 版本记录：[`CHANGELOG.md`](CHANGELOG.md) · 开发进度：[`docs/PROCESS.md`](docs/PROCESS.md)
- 视觉与主题：[`docs/01-UI视觉与主题规范.md`](docs/01-UI视觉与主题规范.md)
- 交互与细节：[`docs/02-UX交互体验与人性化细节.md`](docs/02-UX交互体验与人性化细节.md)
- 设置与文案：[`docs/03-设置项与弹窗文案规范.md`](docs/03-设置项与弹窗文案规范.md)
- 架构与契约：[`docs/04-Compose架构与数据契约.md`](docs/04-Compose架构与数据契约.md)
- 松松离线库：[`reference/好人松松/README.md`](reference/好人松松/README.md)
