# CPF 内置技能

`builtin/` 是随 APK 打包的运行时指令，不是用户记忆库。0.5.2 共 13 项；0.6 调试版打包 15 项。组餐通过 `match_food` 查询版本，`preview_meal` 核算明细，`ask_choice` 提交原生询问。`time_context` 和 `library_review` 分别读取授权的时段与档案信息。详见[开发与维护规范](../docs/07-Skills开发与维护规范.md)。

| 当前入口 | 负责什么 |
| --- | --- |
| `meal-estimation`、`meal-recording`、`meal-library` | 估餐、记入、复用和调整整餐 |
| `meal-planning`、`meal-recommendation` | 搭配计划与下一餐建议 |
| `daily-cardio`、`plan-management` | 当日有氧与计划 |
| `journal-query`、`knowledge-search` | 日记检索和随包指南 |
| `dietary-patterns`、`memory-management` | 历史规律和明确偏好 |
| `nutrition-analysis`、`progress-review` | 营养分析与复盘 |

每个目录一个 UTF-8 `SKILL.md`，第一行为标题，第二行 `|` 分隔触发词，正文说明操作流程、示例与边界。`AssistantContext` 选择相关技能，客户端只开放已实现的有界工具。没有技能可以绕过授权、直接写文件或自行确认记账。勿将密钥和私人记录写入技能。
