<div align="center">
  <h1><img src="docs/assets/icon.png" alt="碳蛋脂 CPF 图标" height="32" /> 碳蛋脂（CPF）</h1>
  <p><strong>本地饮食日记，搭配可选的私人 AI 助手</strong><br />
  从一行克数到一句「老样子，少一个蛋」，热量始终来自<strong>碳水、蛋白质、脂肪（C / P / F）</strong>。</p>
</div>

---

## [下载 Android 版](https://github.com/pu-007/CPFlogger/releases/latest) · Android 12 及以上，arm64

当前发布版 **v0.7.0**。下面先介绍新设计，再列出下载版的实际入口。开发状态见[进度](docs/PROCESS.md)。

## 0.7 助手修复

修复普通会话受规律学习开关影响、追问后上下文丢失和多轮请求共用 90 秒预算的问题。正文支持原生 Markdown 表格、标题、代码块与复制；没有记餐卡时明确显示未记入，并可请求生成确认预览。测速区分 token/秒与字/秒，未收到公开摘要时明确说明服务未提供。相机移除物理镜头编号，保留前后切换与变焦，底部沿用应用主题。

121 项 JVM 测试与 lint 通过。共享 Android_API37 使用合成服务核对表格、复制、追问、确认入账及后台返回。真实服务在 TLS 阶段失败，不能据此承诺 gpt-6.3-astra 的实际速度、摘要或工具兼容；系统强杀恢复及厂商省电策略仍待验证。

下面是本轮开发版模拟器截图（合成数据）；0.6 的界面及离线模式实拍保留在后文，不将模拟服务视为真实模型性能。

<table><tr>
<td><img src="docs/assets/ui/ai-table-070-debug.png" width="230" alt="0.7 开发版原生表格与未记入状态" /></td>
<td><img src="docs/assets/ui/ai-camera-070-debug.png" width="230" alt="0.7 开发版简化相机，模拟器合成画面" /></td>
<td><img src="docs/assets/ui/ai-home-070-debug.png" width="230" alt="0.7 开发版确认入账后的首页" /></td>
</tr></table>

## 0.6 界面验收记录（历史）


本轮 AI 记餐优化：首页可直接拍照、选相册或文字记录；连拍快门排队，统一完成，原图默认存相册，系统相机作为备选。模型支持搜索与手填，测速和图片识别合并为一张卡，图片模型收入高级设置。正文流式显示，公开摘要与工具过程默认折叠；有效询问和候选由本地直接展示，减少重复请求。具体模型能力以检测结果为准。

本轮使用共享 Android_API37、合成餐照和本机模拟服务验证。下图为开发版实拍，测速数值来自模拟服务，不代表真实模型性能；真实接口在本机 TLS 阶段中断，尚未完成本轮真实生成测速。小米四摄与厂商系统相机仍需对应真机验证。

<table><tr>
<td align="center"><img src="docs/assets/ui/ai-setup-debug.png" width="230" alt="开发版统一检测卡，模拟服务首字和速度" /><br />连接与图片检测</td>
<td align="center"><img src="docs/assets/ui/ai-model-search-debug.png" width="230" alt="开发版模型搜索和手填" /><br />搜索模型</td>
<td align="center"><img src="docs/assets/ui/ai-home-large-debug.png" width="230" alt="开发版深色大字号首页，拍照相册文字三个入口" /><br />首页三入口</td>
</tr></table>

<table><tr>
<td align="center"><img src="docs/assets/ui/ai-camera-burst-debug.png" width="230" alt="开发版连拍五张后统一完成，模拟器合成场景" /><br />连续拍摄</td>
<td align="center"><img src="docs/assets/ui/ai-question-debug.png" width="230" alt="合成图片触发一组原生追问" /><br />必要时主动追问</td>
<td align="center"><img src="docs/assets/ui/ai-stream-process-debug.png" width="230" alt="流式尚未完成时的正文和可展开公开摘要" /><br />真实状态与流式正文</td>
</tr></table>

本轮 119 项 JVM 测试、lint（无错误）、Release 编译与 APK 校验通过；检测支持中止，Responses 收到完整完成事件后及时结束。完整结果和未验证项见[核验记录](docs/05-内容与配图核验.md#本轮结果)。

周日 10:48，你说「早午饭吃了茄皇牛肉面、手撕素肉、三个鸡蛋」。说到一半想起只吃了两个蛋，可以直接补一句。助手匹配你的常吃食物，按更正后的数量列出三项。点一次记入，日记里只有一张早午餐卡。离线也能手动选这三种食物组餐。

- **常吃的只核对一次。** 食物档案存包装规格和营养版本；整餐保存常用搭配；日记保留当次份量。换配方只影响今后，抄错数据可以预览后修正历史。
- **助手边处理边显示。** 实时显示正文、用时与实际查询，支持插话、简短选项卡、思考强度和接口测速。具体能力取决于模型与服务。
- **少问重复问题。** 明确偏好、自动学习的规律和临时安排分开管理。时间不确定时点选餐次，没记录不代表没吃。
- **同名商品按规格选。** 在「我的记忆 → 商品规格」选择常买的包装。只在允许读取时优先匹配，换版后重新选择，不改以前的餐次。
- **是否写入由你决定。** 关闭工具后，助手回答只显示文字；手填和本地「记住」仍可用。整理饮食库时可逐项取消，档案有变化时不会强行覆盖。
- **首页只看重点。** 维生素、矿物质与补剂按需展开，周报区分饮食与补剂来源。热量只按三项克数乘 4、4、9 求和。

**格式变化：** 开发版使用新的 Markdown 数据格式，不读取或迁移旧版日记和备份。旧数据请保留原件及对应版本。详见[顶层设计](CPF-顶层设计.md)。

以下为开发中的调试构建（版本基线 0.5.2），Android 17 / API 37 模拟器实拍。餐次均为合成数据，助手使用本机模拟服务。示例中三项合计 610 kcal，随餐鱼油另计 9 kcal，全天仍为一餐。

<table>
  <tr>
    <td align="center"><img src="docs/assets/ui/interject-two-debug.png" width="230" alt="助手生成期间补充更正" /><br />生成中插话</td>
    <td align="center"><img src="docs/assets/ui/qa-choice-debug.png" width="230" alt="选择牛肉面的油包用量" /><br />一次确认份量</td>
    <td align="center"><img src="docs/assets/ui/qa-meal-debug.png" width="230" alt="三项合成一张早午餐候选卡" /><br />AI 组餐</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/ui/offline-combine-debug.png" width="230" alt="离线调整组合餐明细" /><br />离线编辑</td>
    <td align="center"><img src="docs/assets/ui/supplement-debug.png" width="230" alt="今日补剂与随餐记录" /><br />今日补剂</td>
    <td align="center"><img src="docs/assets/ui/week-live-debug.png" width="230" alt="五行自然周营养热图" /><br />自然周覆盖</td>
  </tr>
</table>

## 两种记录方式

**离线日记**　无需账号或联网。手填三项克数、智能粘贴，或从私人饮食库选一份整餐。展开餐卡，点「复制」即可在另一天粘贴。点 ☆ 收藏，以后从饮食库的 ＋ 记入，长按可选半份。

**AI 助手**　在「设置与目标 → AI 与启动方式」填写 OpenAI 兼容服务地址、密钥和模型名。图片模型留空时沿用对话模型。开发版首次打开会先让你选择模式；新版「测图片」让模型识别本机生成的随机数字，不读取相册。

之后可在「设置与目标 → AI 与启动方式」切换模式、测试模型或指定启动页面。关闭 AI 后，智能粘贴和复制提示词入口会恢复，已有日记保留。

- **拍照记录**：拍整餐、补拍侧面和剩菜，或从相册选择最多五张。点发送后才上传。估算卡先显示原始热量、系数和计入后的余量，确认后才记餐。
- **文字记录**：输入「两颗鸡蛋、一杯牛奶」可请求估算；`60/30/10 #牛肉饭` 这类标准记录直接在本地解析。
- **问答和复盘**：用 `@` 引用某天、某一餐、时间段、整餐、指南、档案或文本文件。让助手查内置指南、比较两周数据，或按余量给出健康版和放纵版。修改、删除等操作先看本地预览，再确认。
- **私人饮食库**：点加号旁的链环查看关联记录。离线可粘贴更新，开启助手后可用 AI 增减食材。另存新版不会影响原餐；同步更新前会列出涉及的日期数和餐次数。单独改某餐内容会解除关联。
- **连续拍照**：同一取景页可拍多张，点缩略图查看或移除。每次最多发五张，点「完成」回到助手，确认发送才交给模型。

## 把常用操作放到桌面

**长按 CPF 应用图标**，可以直接拍照、文字记录、打开助手或查看统计。离线模式提供智能粘贴、文字记录和统计。

**想单独放一个图标？** v0.5.2 打开「设置与目标 → AI 与启动方式 → 固定到桌面」，点所需入口，按系统提示确认。无需开启 AI 即可固定离线入口。能否固定及显示数量由桌面启动器决定。

0.6 调试版打开 **设置与目标 → 桌面快捷方式**。在「长按菜单」勾选、拖动或点 ↑ 排序，保存后长按应用图标即可使用。两种模式分别保存顺序。「固定到桌面」还可单独添加记录体重、日记和统计等图标。[查看入口与权限说明](docs/09-URI与Android快捷方式.md)

<img src="docs/assets/ui/shortcuts-debug.png" width="250" alt="开发版桌面快捷方式设置，长按菜单和固定图标分开管理" />

## 从一条记录开始

打开就能记餐。手动输入 `60/30/10 #牛肉饭`，三个数字依次是碳水、蛋白质和脂肪的克数，原始热量为 450 kcal。按包装或称重记录时，选「按原值」。

不启用内置助手也能用外部 AI：点「复制提示词」，把全餐俯拍和侧面照一起发给常用的 AI，吃完可以补拍剩菜。前三项克数齐了，复制最新一行，回首页点「智能粘贴」。

```text
60/30/10 #牛肉饭 | 食材:米饭、牛肉、西兰花 纤维:3g 油:5g 膳食纤维评分:1 盐评分:未知 氨基酸评分:3 氨:牛肉 维源:A:1,B12:2,C:3,D:0 矿源:铁:2,钙:1,锌:2
```

## 当前版本功能一览

- **🌱 今日进度**。首页展示体重、BMI、摄入、目标余量和三项营养进度。供能差值直接跟在占比后，例如「碳水 37% +2%」表示比目标高 2 个百分点。本周每记一天就点亮一个日期，点击日期可直接补记。
- **⚡ 一键设置**。填写身体资料、阶段与力训习惯，生成每日目标。常用成人默认 Mifflin，有可靠去脂体重的长期训练者可比较 Cunningham，沿用原表活动和配额分配方案。新的一天默认休息日，可手动切换力训日。点体重记实测，采用新目标前先看差值。
- **🎨 三色餐卡**。松绿、鸢尾紫、暖杏对应碳水、蛋白质、脂肪。点时钟改时间，展开可改名、切换系数、编辑或删除。
- **每日缺口与每周有氧复盘**。展开营养详情，查看营养圆环、维生素与矿物质来源及消耗构成。点「当日有氧」拨轮、快速计算或让 AI 引导估算。每周预期推荐从 0 开始，只参与计划；实际缺口按当天额外活动和已记餐次估算。下周预估从周一生效。
- **助手与相机**。左侧菜单可打开助手。引用面板支持跨分类多选，文件按钮在相册旁。相机按设备支持显示前后镜头和变焦倍率；「原图存相册」默认开启，开启后存入 `Pictures/CPF`。移除草稿不会删除相册副本。
- **🥗 膳食纤维、盐和氨基酸评分**。每项填 0 至 5 分，周、月统计显示偏少、适中和偏多的天数。盐只需评分，未知项跳过。
- **🌿 食物来源覆盖**。13 种维生素与 10 种矿物质按 0–3 分记录，未知不计分。首页显示覆盖数与已评数，周热图汇总反复偏少的来源，点开看可搭配食物。不估算毫克、微克，也不据此判断身体是否缺乏。兼容旧 `缺维:A,C`。
- **📚 每日一句与离线指南**。32 条知识卡可在首页展开讲解。22 篇离线指南支持章节跳转、全文搜索和个人批注。计算工具提供食物克数、有氧预估和水果换算。
- **📊 统计图表、身体档案与打卡热力图**：当日累计热量曲线 + 分餐碳蛋脂叠柱图、近 7 日 / 月度趋势（漏记日断线不拉低均值）、**身高、体重和 BMI 历史曲线**、每次实测和饮食档案的详情、历次默认目标趋势、月度打卡热力图（点任意灰格直接补记）。
- **📝 纯本地 Markdown 单一事实来源（SSOT）与整包备份**：所有日记、微营养、实测体重、计划历史、偏好与提示词均为纯文本 `.md`，日记以第一条独占一行的 `---` 分隔自由笔记，指南使用专用批注标记，支持通过系统文件夹选择器整目录导出与幂等合并导入。

---

## 已有版本界面实拍

以下为 Android 17 模拟器实拍，日记为合成数据，模型回复来自本地 OpenAI 兼容模拟服务。

<table>
  <tr>
    <td align="center"><img src="docs/assets/ui/offline.png" width="230" alt="离线模式日记与目标余量" /><br />离线日记</td>
    <td align="center"><img src="docs/assets/ui/library.png" width="230" alt="整餐关联次数与单行快捷操作" /><br />私人饮食库</td>
    <td align="center"><img src="docs/assets/ui/coverage.png" width="230" alt="自然周维生素和矿物质来源热图" /><br />每周覆盖</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/ui/day-light.png" width="230" alt="浅色日记中的计划缺口与实际缺口" /><br />浅色日记</td>
    <td align="center"><img src="docs/assets/ui/day-dark.png" width="230" alt="深色日记中的供能比例与实际缺口" /><br />深色日记</td>
    <td align="center"><img src="docs/assets/ui/cardio.png" width="230" alt="每周有氧预期与记录复盘" /><br />有氧复盘</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/ui/assistant.png" width="230" alt="助手独立页与拍照、文字入口" /><br />AI 助手</td>
    <td align="center"><img src="docs/assets/ui/recommend.png" width="230" alt="健康版与放纵版切换、计入后的余量" /><br />下一餐推荐</td>
    <td align="center"><img src="docs/assets/ui/references.png" width="230" alt="按日期、餐次、文件等引用资料" /><br />引用资料</td>
  </tr>
</table>

## 数据与隐私

内置助手使用 [JetBrains Koog](https://github.com/JetBrains/koog) 对接你选择的服务，模型能力与费用取决于服务商。请求可包含问题、当前对话的最近消息、图片、引用和授权范围内的资料。可选「仅手动引用」「按需读取」或「扩展分析」。私人日记备注须主动附上。API Key 在本机通过 Android Keystore 加密保护，不随备份导出。

说「记住我不吃花生」可保存明确偏好；历史习惯按需从日记推断，可关闭。导出的 Markdown 包括明确记忆，餐照和对话默认不导出。导出目录是可读明文，请自行保管。清理本机餐照不会删除外部备份。

[内置 Skills（开发版 15 项）](skills/README.md) · [工具协议](docs/07-Skills开发与维护规范.md) · [快捷方式与分享](docs/09-URI与Android快捷方式.md) · [外部应用调用示例](docs/11-外部AI与自动化集成.md)

## 构建、测试与一键发布

开发环境需要 JDK、Android SDK Platform 37、Build Tools（`aapt`、`apksigner`）、Python 3 和 `just`。发布到 GitHub 时需要已登录的 `gh` 和可推送的 `origin`。

```bash
just                         # 列出可用命令
just test                    # JVM 回归测试
just doctor                  # 检查 JDK 21、Android SDK、KVM 和通用 Android_API37
just emu-run                 # 启动模拟器并安装、打开 x86_64 调试版
just screenshot              # 截取项目模拟器画面并打印路径
just logs                    # 跟踪项目模拟器上的应用日志
just emulator-stop           # 确认其他项目未使用后关闭通用模拟器
just install-debug           # 安装到所选 ARM64 真机
just check                   # 检查差异、测试、构建、核验版本与签名
just release-github 0.5.0     # 示例，提交版本、打标签、推送、发布并核对附件
just verify-release 0.5.0     # 再次核对本地与远端 APK 的 SHA-256
```

`just build` 输出 `release/CPF-<VERSION>-arm64-v8a.apk`。仅准备本地发布时运行 `just release <版本>`。开发提交、更新日志、安装升级验收和发布顺序见 [工程工作流](AGENT.md)。

各版本详细改动与对应 Git 提交记录见 [`CHANGELOG.md`](CHANGELOG.md)，开发进度见 [`docs/PROCESS.md`](docs/PROCESS.md)。

页面截图、原片配图与科学内容的核对说明见[内容与配图核验](docs/05-内容与配图核验.md)。

---

## 仓库目录导览

- [`CPF-顶层设计.md`](CPF-顶层设计.md) —— 核心产品逻辑、算例验证与架构边界
- [`CHANGELOG.md`](CHANGELOG.md) —— 各版本改动明细与对应 Git 提交哈希
- [`docs/`](docs/README.md) —— 开发与体验设计全集（Kotlin + Jetpack Compose 规范）
  - [`assets/icon.png`](docs/assets/icon.png) —— 应用主视觉图标原图（碳水麦穗 · 蛋白肉蛋 · 健康脂肪碗）
  - [`01-UI视觉与主题规范.md`](docs/01-UI视觉与主题规范.md) —— 松绿浅深配色、排版标尺与页面信息层级
  - [`02-UX交互体验与人性化细节.md`](docs/02-UX交互体验与人性化细节.md) —— 零门槛上手、智能粘贴容错、松松表格丝滑切换与防迷糊细节
  - [`03-设置项与弹窗文案规范.md`](docs/03-设置项与弹窗文案规范.md) —— 每个设置项怎么排、每个提示框怎么说人话
  - [`04-Compose架构与数据契约.md`](docs/04-Compose架构与数据契约.md) —— `BigDecimal` 计算契约、解析状态机与 Markdown 原子存储
- [`reference/好人松松/`](reference/好人松松/README.md) —— 完整转换并针对手机阅读优化的 19 张好人松松健身套表 + 4 部视频字幕精华 Markdown 文档库
- [`AGENT.md`](AGENT.md) —— 面向开发者与 AI 助手的核心工程、版本发布与体验守则

---

## 致谢与科学依据

本应用的饮食热量计算逻辑与内置离线指南参考并核验自 B 站 UP 主 **好人松松** 的配套 Excel 工具套表及 4 部核心公开视频（[BV1zu4m1N76R](https://www.bilibili.com/video/BV1zu4m1N76R/) · [BV1794y1a7y4](https://www.bilibili.com/video/BV1794y1a7y4/) · [BV1yX4y1q7LP](https://www.bilibili.com/video/BV1yX4y1q7LP/) · [BV1AM411r7z3](https://www.bilibili.com/video/BV1AM411r7z3/)），特此致谢。
