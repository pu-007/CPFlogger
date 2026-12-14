<div align="center">
  <h1><img src="docs/assets/icon.png" alt="碳蛋脂 CPF 图标" height="32" /> 碳蛋脂（CPF）</h1>
  <p><strong>一个极简、清新、不说教的安卓纯本地饮食日记 App。</strong><br />
  不管这道菜叫什么花哨名字，只记最本质的三个数：<strong>碳水、蛋白质、脂肪（C / P / F）</strong>。</p>
</div>

---

## 当前版本功能一览

- **🌱 记餐优先**。首页展示摄入、目标余量、三项营养进度和餐次。新手帮助、近七天趋势和计算详情按需展开，点击趋势图或日期一次进入当天日记。连续记录天数只计有餐次的日期。
- **⚡ 一键设置**。填写身体资料、阶段与力训习惯，生成每日目标。常用成人默认 Mifflin，有可靠去脂体重的长期训练者可比较 Cunningham，沿用原表活动和配额分配方案。新的一天默认休息日，可手动切换力训日。点体重记实测，采用新目标前先看差值。
- **🎨 Aqua 水青主题**。浅深主题减少描边与重复指标，保留可爱的三色营养胶囊、时间 emoji 和小图标。时间胶囊放在菜名前，和名称共用一行，下面显示三项克数。窄屏及大字号时热量移到下方，展开后查看系数、百分比、评分和维生素关注。设置按分组折叠。
- **每日缺口与每周有氧复盘**。一键设置支持缺口百分比，默认 20%。计算详情展示基于当日消耗快照的估计差额，未记完不视为全天成果，也不换算减重克数。有氧继续按周预估、日均分摊，周末记录实际时长和可选热量，可另设下周预估，从周一生效，本周历史和手动目标保持不变。
- **🥗 膳食纤维、盐和氨基酸评分**：例如 `60/30/10 #牛肉饭 | 膳食纤维评分:1 盐评分:4 氨基酸评分:3`。每项填 0 至 5 分，页首显示已评分餐次的平均状态，周、月统计显示不足、刚好和过多的天数。
- **🌿 维生素关注与统一 AI 输出**。支持 `缺维:A,C` 等简码，点开查看食物来源。提示词包含常见 AI 误判与参考份量，固定输出营养扩展字段，不确定写未知。维生素提示用于食物搭配，不诊断缺乏或建议补剂。
- **📚 离线指南与计算工具**。22 篇原生 Markdown、LaTeX 分式、模糊搜索、原片时间戳与 10 张 WebP 图示。常用结论优先，原表全文折叠对照。独立工具面板提供食物克数、有氧预估和水果换算，输入即时计算、保留草稿、复制反馈。有氧默认采用活动 MET 净新增消耗，原表心率法可展开对照。
- **📊 统计图表、身体档案与打卡热力图**：当日累计热量曲线 + 分餐碳蛋脂叠柱图、近 7 日 / 月度趋势（漏记日断线不拉低均值）、**身高、体重和 BMI 历史曲线**、每次实测和饮食档案的详情、历次默认目标趋势、月度打卡热力图（点任意灰格直接补记）。
- **📝 纯本地 Markdown 单一事实来源（SSOT）与整包备份**：所有日记、微营养、实测体重、计划历史、偏好与提示词均为纯文本 `.md`，日记以第一条独占一行的 `---` 分隔自由笔记，指南使用专用批注标记，支持通过系统文件夹选择器整目录导出与幂等合并导入。

---

## 界面预览

以下截图来自 Android 模拟器，使用合成验收数据。

<table>
  <tr>
    <td align="center"><img src="docs/assets/ui/home-aqua.png" width="230" alt="Aqua 首页与每日目标余量" /><br />🌱 清爽首页</td>
    <td align="center"><img src="docs/assets/ui/meal-capsules.png" width="230" alt="时间 emoji 与三色营养胶囊" /><br />🍱 彩色餐卡</td>
    <td align="center"><img src="docs/assets/ui/vitamin-hints.png" width="230" alt="维生素关注代号与食物来源" /><br />🌿 维生素关注</td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/ui/cardio-tool.png" width="230" alt="按活动项目估计新增有氧消耗" /><br />🏃 有氧小工具</td>
    <td align="center"><img src="docs/assets/ui/seven-meals.png" width="230" alt="七餐累计热量与可滚动餐次" /><br />📊 多餐统计</td>
    <td align="center"><img src="docs/assets/ui/dark-large-font.png" width="230" alt="深色主题下的大字号营养胶囊" /><br />🌙 深色与大字号</td>
  </tr>
</table>

## 构建、测试与一键发布

开发环境需要 JDK、Android SDK Platform 37、Build Tools（`aapt`、`apksigner`）、Python 3 和 `just`。发布到 GitHub 时需要已登录的 `gh` 和可推送的 `origin`。

```bash
just                         # 列出可用命令
just test                    # JVM 回归测试
just install-debug           # 安装到已连接的 Android 设备
just check                   # 检查差异、测试、构建、核验版本与签名
just release-github 0.3.0     # 示例，提交版本、打标签、推送、发布并核对附件
just verify-release 0.3.0     # 再次核对本地与远端 APK 的 SHA-256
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
  - [`01-UI视觉与主题规范.md`](docs/01-UI视觉与主题规范.md) —— Aqua 浅深配色、排版标尺与页面信息层级
  - [`02-UX交互体验与人性化细节.md`](docs/02-UX交互体验与人性化细节.md) —— 零门槛上手、智能粘贴容错、松松表格丝滑切换与防迷糊细节
  - [`03-设置项与弹窗文案规范.md`](docs/03-设置项与弹窗文案规范.md) —— 每个设置项怎么排、每个提示框怎么说人话
  - [`04-Compose架构与数据契约.md`](docs/04-Compose架构与数据契约.md) —— `BigDecimal` 计算契约、解析状态机与 Markdown 原子存储
- [`reference/好人松松/`](reference/好人松松/README.md) —— 完整转换并针对手机阅读优化的 19 张好人松松健身套表 + 4 部视频字幕精华 Markdown 文档库
- [`AGENT.md`](AGENT.md) —— 面向开发者与 AI 助手的核心工程、版本发布与体验守则

---

## 致谢与科学依据

本应用的饮食热量计算逻辑与内置离线指南参考并核验自 B 站 UP 主 **好人松松** 的配套 Excel 工具套表及 4 部核心公开视频（[BV1zu4m1N76R](https://www.bilibili.com/video/BV1zu4m1N76R/) · [BV1794y1a7y4](https://www.bilibili.com/video/BV1794y1a7y4/) · [BV1yX4y1q7LP](https://www.bilibili.com/video/BV1yX4y1q7LP/) · [BV1AM411r7z3](https://www.bilibili.com/video/BV1AM411r7z3/)），特此致谢。
