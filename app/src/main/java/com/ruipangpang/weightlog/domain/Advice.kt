package com.ruipangpang.weightlog.domain

import com.ruipangpang.weightlog.data.AppConfig
import com.ruipangpang.weightlog.data.AppData
import com.ruipangpang.weightlog.data.DayRecord
import com.ruipangpang.weightlog.data.ExerciseDef
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 建议全在本地算，不联网。每条都由固定规则触发，阈值来自 config。
 * 每条都带 basis（依据），与桌面版 advice.py 逐句一致。
 */
object Advice {
    data class Item(val level: String, val title: String, val text: String, val basis: String)

    private fun advice(level: String, title: String, text: String, basis: String) = Item(level, title, text, basis)

    fun build(
        data: AppData,
        day: DayRecord,
        cfg: AppConfig,
        library: Map<String, ExerciseDef> = emptyMap(),
        today: LocalDate = LocalDate.now(),
    ): List<Item> {
        val result = ArrayList<Item>()

        val weight = Calorie.currentWeight(data, today)
        val tdeeValue = Calorie.tdee(data, day, cfg, weight, library)
        val intakeValue = Calorie.intake(day)
        val gap = Calorie.deficit(tdeeValue, intakeValue)

        val recordedDays = data.days.count { it.weightKg.isTruthyWeight() }
        if (recordedDays < 4) {
            return listOf(
                advice(
                    "info",
                    "样本还太少",
                    "再记几天体重，趋势才看得出来。现在给的建议只能算开场白。",
                    "目前只有 $recordedDays 天体重记录",
                )
            )
        }

        // ── 趋势：最近 7 天均值 vs 前 7 天均值 ──
        val recent = Calorie.averageWeight(data, 7, today)
        val previous = Calorie.averageWeight(data, 7, today.minusDays(7))
        if (recent != null && previous != null && previous > 0) {
            val change = (recent - previous) / previous * 100
            val basis = "7 日均值 ${pyFixed(previous, 1)} → ${pyFixed(recent, 1)} kg，一周 ${pySignedFixed(change, 1)}%"
            when {
                change <= -cfg.fastLossPercentPerWeek -> result.add(
                    advice(
                        "warn",
                        "掉得比计划快",
                        "一周掉超过体重的 1%，掉的多半是水和肌肉。把每日摄入加上两三百大卡，或者减一次有氧。",
                        basis,
                    )
                )
                change >= 0.5 -> result.add(
                    advice(
                        "warn",
                        "这周在涨",
                        "先看两件事：放纵餐是不是多吃了一两顿，以及称重时间有没有变。",
                        basis,
                    )
                )
                kotlin.math.abs(change) < 0.15 -> result.add(
                    advice(
                        "info",
                        "体重没动",
                        "连续 ${cfg.stallWeeks} 周没变化的话，别再砍热量了——先加两次力量训练，或者把晚饭的碳水挪到练后。",
                        basis,
                    )
                )
                else -> result.add(
                    advice("good", "节奏正好", "这个速度掉下去，掉的多数是脂肪，能长期撑住。别加速。", basis)
                )
            }
        }

        // ── 今日缺口 ──
        if (day.isCheatDay) {
            result.add(
                advice(
                    "info",
                    "今天是放纵餐",
                    "这天的账不算进「超标」判断，按周平均看就行。明天照常吃，不用补偿性节食。",
                    "今日摄入 ${fmt(intakeValue)} kcal，已标记放纵餐",
                )
            )
        } else if (intakeValue > 0) {
            val basis = "消耗约 ${fmt(tdeeValue)} kcal，摄入 ${fmt(intakeValue)} kcal，缺口 ${fmt(gap)} kcal"
            when {
                gap > 800 -> result.add(
                    advice(
                        "warn",
                        "缺口太大",
                        "一天缺口超过 800 大卡，掉得快但容易连肌肉一起掉，晚上也容易饿到失控。",
                        basis,
                    )
                )
                gap < 0 -> result.add(
                    advice(
                        "info",
                        "今天吃超了",
                        "一天吃超不影响大局，看 7 天平均。下一餐正常吃，别用饿一顿去补。",
                        "消耗约 ${fmt(tdeeValue)} kcal，摄入 ${fmt(intakeValue)} kcal，超出 ${fmt(-gap)} kcal",
                    )
                )
                else -> result.add(
                    advice("good", "缺口在合理区间", "按这个吃法，一周大概能掉半公斤左右。", basis)
                )
            }
        } else {
            result.add(advice("info", "今天还没记饮食", "把三餐热量补上，缺口才算得出来。", "今日摄入为 0"))
        }

        // ── 放纵餐次数 ──
        val weekStart = weekStartOf(today)
        val cheatCount = data.days.count { it.isCheatDay && it.date >= weekStart.toString() }
        if (cheatCount > cfg.cheatPerWeek) {
            result.add(
                advice(
                    "warn",
                    "这周放纵餐超标",
                    "计划是每周 ${cfg.cheatPerWeek} 次，实际已经 $cheatCount 次。下周先把这个数压回去，再谈别的。",
                    "本周（${weekStart.monthValue}月${weekStart.dayOfMonth}日 起）标记 $cheatCount 次",
                )
            )
        }

        // ── 训练 ──
        val trained = data.days.filter { it.exercises.isNotEmpty() }
        if (trained.isEmpty()) {
            result.add(
                advice("info", "还没有训练记录", "先记一次，哪怕只练了两个部位。有了基线才谈得上加量。", "训练记录为空")
            )
        } else {
            val last = trained.maxByOrNull { it.date }!!
            val lastDate = parseDateOrNull(last.date)
            if (lastDate != null) {
                val gapDays = ChronoUnit.DAYS.between(lastDate, today)
                if (gapDays >= 3) {
                    result.add(
                        advice(
                            "info",
                            "已经 $gapDays 天没训练",
                            "肌肉不用会掉，掉的那部分会让基础代谢更低。今天练个背或者走四十分钟都算。",
                            "最近一次训练：${lastDate.monthValue}月${lastDate.dayOfMonth}日",
                        )
                    )
                }
            }
        }

        // ── 记录中断 ──
        val weighted = data.days.filter { it.weightKg.isTruthyWeight() }
        if (weighted.isNotEmpty()) {
            val last = weighted.maxByOrNull { it.date }!!
            val lastWeightDate = parseDateOrNull(last.date)
            if (lastWeightDate != null) {
                val missed = ChronoUnit.DAYS.between(lastWeightDate, today)
                if (missed >= 3) {
                    result.add(
                        advice(
                            "info",
                            "已经 $missed 天没记体重",
                            "断三天以上曲线就开始糊，缺口也没法判断。今天照实补一次，数字比平时高一点也别改。",
                            "最近一次体重：${lastWeightDate.monthValue}月${lastWeightDate.dayOfMonth}日",
                        )
                    )
                }
            }
        }

        // ── 目标 ──
        val target = data.profile.targetWeightKg
        if (target == null || target == 0.0) {
            result.add(
                advice(
                    "info",
                    "还没设目标体重",
                    "设一个之后，首屏会多出「距目标还差多少」，建议也能按目标节奏来判。",
                    "目标体重为空",
                )
            )
        }

        return result
    }

    private fun fmt(value: Double): String = pyFixed(value, 0)
}
