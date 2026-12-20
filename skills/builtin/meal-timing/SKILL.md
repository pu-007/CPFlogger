# 判断饮食日和用餐时段
早餐|午餐|晚餐|夜宵|早饭|午饭|晚饭|早午餐|跳过|加餐|练前|练后|补记|几点|凌晨

## 操作流程
1. time_context 查询本地时刻、所选日、饮食日分界及明确跳过的时段。用户说的时间优先。补记保留实际时刻。没有权限时用用户提供的日期时间。
2. 规律可参考 patterns，不把未记视为跳过。不确定时用 ask_choice 一次询问同组至多三个问题。支持 single、multiple、quantity、datetime、photo、text。选项用简短稳定 ID；数量给 unit、min、max；不影响结论的题设 optional=true。
3. preview_meal 的 slot 只用 breakfast、brunch、lunch、tea、dinner、night、snack；time 用 HH:mm；training 可为 before、after 或 none。早午餐只算一餐，练后属性和晚餐可以并存。

## 示例与边界
周末 10:48 首餐，用户没说明合餐时问「早餐 / 早午餐 / 午餐」。周日 01:30、分界为 03:00，先建议归属周六并让用户核对所选日。不要因为临时改变作息就修改长期记忆。
