# CPF 内置技能

`builtin` 每个子目录包含一个 UTF-8 `SKILL.md`。第一行写标题，第二行用 `|` 分隔触发词，其余正文描述允许的行为和输出。构建时以 assets 打包。`AssistantContext` 选择匹配技能，`ModelClient` 仅开放有界的检索操作，写入提案由用户检查后交给日记服务。不要在技能中放密钥或个人数据。详见[维护规范](../docs/07-Skills开发与维护规范.md)。
