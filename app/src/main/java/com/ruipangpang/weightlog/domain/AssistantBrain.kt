package com.ruipangpang.weightlog.domain

/**
 * 「锐胖胖」助手的本地知识兜底：不需要联网、不花模型额度，
 * 用用户当天的真实记录与本周统计给出有针对性的回答。
 */
data class AssistantSnapshot(
    val date: String,
    val weightKg: Double?,
    val weekAvgKg: Double?,
    val startWeightKg: Double,
    val targetWeightKg: Double?,
    val intakeKcal: Double,
    val tdeeKcal: Double,
    val deficitKcal: Double?,
    val exerciseKcal: Double,
    val strengthMinutes: Double,
    val cardioMinutes: Double,
    val mealCount: Int,
    val exerciseCount: Int,
    val isCheatDay: Boolean,
    val weekWorkoutCount: Int,
    val adviceCount: Int,
)

object AssistantBrain {

    fun welcome(snapshot: AssistantSnapshot, aiEnabled: Boolean): String {
        val mode = if (aiEnabled) "模型已连接，可以自由和我聊" else "本地模式（不联网）；去「我的 → AI 设置」开启模型后能自由聊天"
        val todayPart = snapshot.weightKg?.let { "今天体重 ${fmt1(it)} kg 已记下。" } ?: "今天还没记体重，点首页就能打卡。"
        return "嗨，我是锐胖胖～$todayPart$mode。体重、饮食、训练都可以问我！"
    }

    fun reply(question: String, s: AssistantSnapshot): String {
        val q = question.trim()
        val weightLine = s.weightKg?.takeIf { it != 0.0 }?.let { "今天体重 ${fmt1(it)} kg" }
            ?: s.weekAvgKg?.let { "今天还没称体重，7 日均重 ${fmt1(it)} kg" }
            ?: "今天还没记体重"

        return when {
            q.contains("缺口") || q.contains("热量") || q.contains("吃多少") || q.contains("能吃") -> {
                if (s.intakeKcal > 0 && s.deficitKcal != null) {
                    "今天已摄入约 ${pyRound0(s.intakeKcal)} kcal，估算消耗 ${pyRound0(s.tdeeKcal)} kcal，缺口约 ${pyRound0(s.deficitKcal)} kcal。缺口在 300~600 kcal 比较稳，不用刻意挨饿。"
                } else {
                    "今天还没记饮食。估算一天总消耗约 ${pyRound0(s.tdeeKcal)} kcal，把三餐记上，我就能帮你算热量缺口了。"
                }
            }
            q.contains("吃") || q.contains("饮食") || q.contains("餐") || q.contains("碳水") || q.contains("蛋白") -> {
                val intake = if (s.intakeKcal > 0) "已摄入约 ${pyRound0(s.intakeKcal)} kcal（记了 ${s.mealCount} 条）" else "还没记饮食"
                val tail = when {
                    s.isCheatDay -> "今天标了放纵餐，偶尔放松没问题，明天正常吃、别报复性节食就好。"
                    s.intakeKcal > s.tdeeKcal -> "摄入已经超过估算消耗了，晚饭清淡点、加份蔬菜和蛋白质会更稳。"
                    else -> "建议每餐一掌心蛋白质（蛋/奶/鸡胸/鱼虾）+ 一拳主食 + 两拳蔬菜，饱腹又扛饿。"
                }
                "今天$intake。$tail"
            }
            q.contains("体重") || q.contains("瘦") || q.contains("掉秤") || q.contains("重") || q.contains("趋势") -> {
                val avgPart = s.weekAvgKg?.let { "7 日均重 ${fmt1(it)} kg，" } ?: ""
                val targetPart = s.targetWeightKg?.let { target ->
                    val diff = (s.weightKg ?: s.weekAvgKg ?: target) - target
                    if (diff > 0.2) "距离目标 ${fmt1(target)} kg 还差约 ${fmt1(diff)} kg。" else "已经很接近目标 ${fmt1(target)} kg 了！"
                } ?: "还没设目标体重，可以在「我的 → 基础数据」里填一个。"
                "$weightLine，$avgPart 看趋势比看某一天准多了。$targetPart"
            }
            q.contains("练") || q.contains("运动") || q.contains("训练") || q.contains("健身") -> {
                val todayPart = if (s.exerciseCount > 0) {
                    "今天已经记了 ${s.exerciseCount} 项运动（力量 ${pyRound0(s.strengthMinutes)} 分、有氧 ${pyRound0(s.cardioMinutes)} 分）"
                } else "今天还没训练记录"
                val weekPart = "本周累计 ${s.weekWorkoutCount} 练。"
                val tip = if (s.cardioMinutes < 20) "如果今天时间不多，快走或骑车 30 分钟就很好；力量训练记得选一个大肌群，别只练单部位。" else "今天的有氧量不错，记得拉伸放松一下，明天看状态安排休息或力量。"
                "$todayPart，$weekPart$tip"
            }
            q.contains("水") || q.contains("喝") -> "减脂期建议每天喝水 1500~2500 ml，少量多次；饭前喝一杯温水还能增加饱腹感。运动出汗多的时候可以适当加一点淡盐水。"
            q.contains("睡") || q.contains("熬夜") -> "尽量睡够 7~9 小时。睡不够容易饿得快、也更想吃高热量的东西；睡前两小时少喝水、放下手机会更容易入睡。"
            q.contains("放纵") || q.contains(" cheat", ignoreCase = true) || q.contains("欺骗") -> {
                if (s.isCheatDay) "今天已经是放纵餐啦，好好享受这一顿，不用有负罪感，明天恢复正常节奏就行。"
                else "一周安排 1 次放纵餐通常更容易长期坚持。如果今天想吃，可以在饮食页勾上「放纵餐」，下一顿稍微清淡点平衡回来。"
            }
            else -> {
                val base = buildString {
                    append("$weightLine。")
                    if (s.intakeKcal > 0) append("今天摄入约 ${pyRound0(s.intakeKcal)} kcal，") else append("今天还没记饮食，")
                    append("估算消耗 ${pyRound0(s.tdeeKcal)} kcal")
                    s.deficitKcal?.let { append("，缺口约 ${pyRound0(it)} kcal") }
                    append("；本周已训练 ${s.weekWorkoutCount} 次。")
                }
                base + "你可以问我「今天吃得怎样」「热量缺口多少」「练什么合适」，或者去「我的」页看本周小结和完整建议。"
            }
        }
    }

    private fun fmt1(value: Double): String = pyFixed(value, 1)
}
