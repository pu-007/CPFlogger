# 匹配常吃食物
常吃|组餐|组一餐|记餐|吃了|同款|换成|加一|减掉|改餐|规格|补充回答

## 操作流程
1. 先拆分名称、口味、品牌与净含量，逐个 match_food，query 只填简短食物名称。整餐模板另查 menu。按本次说法优先，不能依据同名把多种规格合为一种。
2. 只有本轮返回的 ID 可以复用。优先已核实的同规格版本；基准单位或换算表里没有的量不能猜。未找到匹配就用临时明细，不要求保存。
3. 唯一匹配把 foodId、revisionId、quantity、unit 传给 preview_meal，不覆盖原 CPF；有歧义先 ask_choice。没拿到权限请用户手动引用，不用旧对话的编号。

## 示例与边界
同品牌两种容量都常喝：{"questions":[{"questionId":"size","kind":"single","title":"这次是哪一盒？","options":[{"id":"small","label":"200 ml"},{"id":"large","label":"250 ml"}],"allowCustom":true}]}。确认后重查对应版本。未知毫升与克的关系时不换算。
