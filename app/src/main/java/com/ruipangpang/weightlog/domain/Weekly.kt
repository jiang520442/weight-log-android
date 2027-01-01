package com.ruipangpang.weightlog.domain

import com.ruipangpang.weightlog.data.AppConfig
import com.ruipangpang.weightlog.data.AppData
import com.ruipangpang.weightlog.data.DayRecord
import com.ruipangpang.weightlog.data.ExerciseDef
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * 本周小结：把这一周的体重、训练、饮食、断记情况收成几行话。
 * 纯本地算，不联网；想听模型点评时再把这份结果发出去。
 * 文案、facts 结构和桌面版 weekly.py 完全一致。
 */
data class WeeklySummary(
    val lines: List<String>,
    val facts: JSONObject,
    val weekStart: String,
    val today: String,
)

object Weekly {
    private const val ONE_DAY: Long = 1

    fun build(
        data: AppData,
        cfg: AppConfig,
        today: LocalDate = LocalDate.now(),
        library: Map<String, ExerciseDef> = emptyMap(),
    ): WeeklySummary {
        val weekStart = weekStartOf(today)
        val lastWeekStart = weekStart.minusDays(7)

        val thisWeek = ArrayList<Pair<LocalDate, DayRecord>>()
        val lastWeek = ArrayList<Pair<LocalDate, DayRecord>>()
        for (item in data.days) {
            val d = parseDateOrNull(item.date) ?: continue
            if (!d.isBefore(weekStart) && !d.isAfter(today)) {
                thisWeek.add(d to item)
            } else if (!d.isBefore(lastWeekStart) && d.isBefore(weekStart)) {
                lastWeek.add(d to item)
            }
        }

        val elapsed = (ChronoUnit.DAYS.between(weekStart, today) + 1).toInt()
        val recorded = thisWeek.filter { it.second.weightKg.isTruthyWeight() }
        val thisWeights = thisWeek.mapNotNull { (_, item) -> item.weightKg?.takeIf { it.isTruthyWeight() } }
        val lastWeights = lastWeek.mapNotNull { (_, item) -> item.weightKg?.takeIf { it.isTruthyWeight() } }

        var weightStart: Double? = null
        var weightNow: Double? = null
        if (recorded.isNotEmpty()) {
            val ordered = thisWeek.sortedBy { it.first }
            val firsts = ordered.mapNotNull { (_, item) -> item.weightKg?.takeIf { it.isTruthyWeight() } }
            weightStart = firsts.firstOrNull()
            weightNow = firsts.lastOrNull()
        }

        val startWeight = data.profile.startWeightKg
        val weight = if (startWeight > 0) startWeight else (thisWeights.lastOrNull() ?: 70.0)

        val trainedDays = thisWeek.filter { it.second.exercises.isNotEmpty() }.map { it.second }
        val parts = LinkedHashMap<String, Int>()
        var strengthMin = 0.0
        var cardioMin = 0.0
        for (item in trainedDays) {
            for (entry in item.exercises) {
                if (entry.part.isNotEmpty()) {
                    parts[entry.part] = (parts[entry.part] ?: 0) + 1
                }
            }
            val breakdown = Calorie.exerciseBreakdown(item, weight, cfg, library)
            strengthMin += breakdown.strengthMinutes
            cardioMin += breakdown.cardioMinutes
        }

        val intakeDays = thisWeek.map { Calorie.intake(it.second) }.filter { it > 0 }
        val avgIntake: Double? = if (intakeDays.isEmpty()) null else intakeDays.sum() / intakeDays.size

        val cheatDays = thisWeek.filter { it.second.isCheatDay }.map { it.first }

        val missing = ArrayList<LocalDate>()
        for (offset in 0 until elapsed) {
            val day = weekStart.plusDays(offset.toLong())
            val hasWeight = thisWeek.any { (d, item) -> d == day && item.weightKg.isTruthyWeight() }
            if (!hasWeight) missing.add(day)
        }

        val avgThis = if (thisWeights.isEmpty()) null else thisWeights.sum() / thisWeights.size
        val avgLast = if (lastWeights.isEmpty()) null else lastWeights.sum() / lastWeights.size

        val lines = buildLines(
            weekStart = weekStart,
            today = today,
            elapsed = elapsed,
            recordedCount = recorded.size,
            weightStart = weightStart,
            weightNow = weightNow,
            avgThis = avgThis,
            avgLast = avgLast,
            trainedDays = trainedDays,
            parts = parts,
            strengthMin = strengthMin,
            cardioMin = cardioMin,
            intakeDayCount = intakeDays.size,
            avgIntake = avgIntake,
            cheatDayCount = cheatDays.size,
            cheatPerWeek = cfg.cheatPerWeek,
            missing = missing,
        )

        // ── facts（给模型和调试看的结构化数据，键名与桌面版一致）──
        val facts = JSONObject()
        facts.put("本周起止", "${weekStart} ~ $today")
        facts.put("已过天数", elapsed)
        facts.put("记录体重的天数", recorded.size)

        val factWeight = JSONObject()
        factWeight.put("本周首次", weightStart ?: JSONObject.NULL)
        factWeight.put("本周最近", weightNow ?: JSONObject.NULL)
        factWeight.put("本周均值", avgThis?.takeIf { it != 0.0 }?.let { round1(it) } ?: JSONObject.NULL)
        factWeight.put("上周均值", avgLast?.takeIf { it != 0.0 }?.let { round1(it) } ?: JSONObject.NULL)
        facts.put("体重", factWeight)

        val factTraining = JSONObject()
        factTraining.put("次数", trainedDays.size)
        val partFacts = JSONObject()
        parts.forEach { (name, count) -> partFacts.put(name, count) }
        factTraining.put("部位分布", partFacts)
        factTraining.put("力量分钟", pyRound0(strengthMin).toInt())
        factTraining.put("有氧分钟", pyRound0(cardioMin).toInt())
        facts.put("训练", factTraining)

        val factDiet = JSONObject()
        factDiet.put("有摄入记录的天数", intakeDays.size)
        factDiet.put("平均摄入", avgIntake?.let { pyRound0(it).toInt() } ?: JSONObject.NULL)
        facts.put("饮食", factDiet)

        facts.put("放纵餐次数", cheatDays.size)
        val factMissing = JSONArray()
        missing.forEach { factMissing.put(it.toString()) }
        facts.put("断记日期", factMissing)

        return WeeklySummary(lines, facts, weekStart.toString(), today.toString())
    }

    /** 纯函数生成六行文案，方便单元测试（不依赖 org.json）。 */
    fun buildLines(
        weekStart: LocalDate,
        today: LocalDate,
        elapsed: Int,
        recordedCount: Int,
        weightStart: Double?,
        weightNow: Double?,
        avgThis: Double?,
        avgLast: Double?,
        trainedDays: List<DayRecord>,
        parts: Map<String, Int>,
        strengthMin: Double,
        cardioMin: Double,
        intakeDayCount: Int,
        avgIntake: Double?,
        cheatDayCount: Int,
        cheatPerWeek: Int,
        missing: List<LocalDate>,
    ): List<String> {
        val lines = ArrayList<String>()

        lines.add(
            "本周 ${weekStart.monthValue}/${weekStart.dayOfMonth}–${today.monthValue}/${today.dayOfMonth}，" +
                "体重记了 $recordedCount/$elapsed 天"
        )

        if (weightStart != null && weightNow != null) {
            val delta = weightNow - weightStart
            var text = "体重 ${pyFixed(weightStart, 1)} → ${pyFixed(weightNow, 1)}（${pySignedFixed(delta, 1)} kg）"
            if (avgThis != null && avgLast != null) {
                text += "，周均 ${pyFixed(avgThis, 1)}，比上周 ${pySignedFixed(avgThis - avgLast, 1)}"
            }
            lines.add(text)
        } else if (avgThis == null) {
            lines.add("本周还没记体重")
        }

        if (trainedDays.isNotEmpty()) {
            val partText = parts.entries
                .sortedByDescending { it.value }
                .joinToString("、") { "${it.key} ${it.value}" }
            val timing = ArrayList<String>()
            if (strengthMin != 0.0) timing.add("力量 ${pyFixed(strengthMin, 0)} 分")
            if (cardioMin != 0.0) timing.add("有氧 ${pyFixed(cardioMin, 0)} 分")
            lines.add(
                "训练 ${trainedDays.size} 次（$partText）" +
                    if (timing.isNotEmpty()) "，" + timing.joinToString(" · ") else ""
            )
        } else {
            lines.add("本周还没有训练记录")
        }

        if (avgIntake != null) {
            lines.add("有记录的 $intakeDayCount 天里，平均摄入 ${pyFixed(avgIntake, 0)} kcal")
        }

        lines.add("放纵餐 $cheatDayCount 次" + if (cheatDayCount > 0) "（计划每周 $cheatPerWeek 次）" else "")

        if (missing.isNotEmpty()) {
            lines.add("断记：" + missing.joinToString("、") { "${it.monthValue}/${it.dayOfMonth}" })
        }

        return lines
    }

    private fun round1(value: Double): Double =
        BigDecimal(value.toString()).setScale(1, RoundingMode.HALF_EVEN).toDouble()
}
