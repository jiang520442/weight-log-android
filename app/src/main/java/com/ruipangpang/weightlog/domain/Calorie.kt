package com.ruipangpang.weightlog.domain

import com.ruipangpang.weightlog.data.AppConfig
import com.ruipangpang.weightlog.data.AppData
import com.ruipangpang.weightlog.data.DayRecord
import com.ruipangpang.weightlog.data.Exercise
import com.ruipangpang.weightlog.data.ExerciseDef
import com.ruipangpang.weightlog.data.Profile
import java.time.LocalDate

/**
 * 热量估算。三种口径与桌面版 calorie.py 完全一致：
 * 1. 有氧器械（走/跑/爬坡走）用 ACSM 摄氧量方程，速度和坡度直接进公式；
 * 2. 其它有氧用 MET 折算；
 * 3. 力量训练按「每组 reps×秒数 + 组间休息」估净时长，再乘动作 MET。
 * 都是估算，误差 ±20~30%，界面必须标注。
 */
object Calorie {
    const val DEFAULT_MINUTES_PER_SET = 2.5

    data class Breakdown(
        val kcal: Double,
        val strengthMinutes: Double,
        val cardioMinutes: Double,
    )

    /** MET 折算：千卡 = MET × 3.5 × 体重 ÷ 200 × 分钟。 */
    fun metKcal(met: Double, weightKg: Double, minutes: Double): Double =
        met * 3.5 * weightKg / 200.0 * minutes

    /** ACSM 走／跑方程。坡度按百分比给，内部转成小数。 */
    fun acsmKcal(mode: String, speedKmh: Double, inclinePercent: Double, weightKg: Double, minutes: Double): Double {
        val speedMMin = speedKmh * 1000.0 / 60.0
        val grade = maxOf(0.0, inclinePercent) / 100.0
        val vo2 = if (mode == "run") {
            0.2 * speedMMin + 0.9 * speedMMin * grade + 3.5
        } else {
            0.1 * speedMMin + 1.8 * speedMMin * grade + 3.5
        }
        return vo2 * weightKg / 1000.0 * 5.0 * minutes
    }

    /** 力量动作的净时长：组数×(次数×每组秒数) + (组数−1)×组间休息。 */
    fun strengthMinutes(entry: Exercise, cfg: AppConfig): Double {
        val sets = entry.sets
        val reps = entry.reps
        if (sets <= 0) return 0.0
        if (reps <= 0) return sets * DEFAULT_MINUTES_PER_SET
        val workSeconds = sets.toDouble() * reps * cfg.secondsPerRep
        val restSeconds = maxOf(0, sets - 1).toDouble() * cfg.restSeconds
        return (workSeconds + restSeconds) / 60.0
    }

    /** 把一天的运动拆成：总消耗、力量时长、有氧时长。 */
    fun exerciseBreakdown(
        day: DayRecord,
        weightKg: Double,
        cfg: AppConfig,
        library: Map<String, ExerciseDef> = emptyMap(),
    ): Breakdown {
        var kcal = 0.0
        var strengthMin = 0.0
        var cardioMin = 0.0

        for (entry in day.exercises) {
            val meta = library[entry.item]
            if (entry.part == "有氧") {
                val minutes = entry.minutes.toDouble()
                if (minutes <= 0) continue
                cardioMin += minutes
                val speed = entry.speed
                val mode = meta?.acsm
                if (!mode.isNullOrBlank() && speed > 0) {
                    kcal += acsmKcal(mode, speed, entry.incline, weightKg, minutes)
                } else {
                    val met = meta?.met ?: cfg.cardioMet
                    kcal += metKcal(met, weightKg, minutes)
                }
            } else {
                val minutes = strengthMinutes(entry, cfg)
                if (minutes <= 0) continue
                strengthMin += minutes
                val met = meta?.met ?: cfg.strengthMet
                kcal += metKcal(met, weightKg, minutes)
            }
        }
        return Breakdown(kcal, strengthMin, cardioMin)
    }

    fun exerciseKcal(
        day: DayRecord,
        weightKg: Double,
        cfg: AppConfig,
        library: Map<String, ExerciseDef> = emptyMap(),
    ): Double = exerciseBreakdown(day, weightKg, cfg, library).kcal

    /** Mifflin-St Jeor。 */
    fun bmr(profile: Profile, weightKg: Double): Double {
        val value = 10 * weightKg + 6.25 * profile.heightCm - 5 * profile.age
        return if (profile.sex == "女") value - 161 else value + 5
    }

    fun tdee(
        data: AppData,
        day: DayRecord,
        cfg: AppConfig,
        weightKg: Double,
        library: Map<String, ExerciseDef> = emptyMap(),
    ): Double = bmr(data.profile, weightKg) * cfg.baseActivityFactor + exerciseKcal(day, weightKg, cfg, library)

    fun intake(day: DayRecord): Double = day.meals.sumOf { it.kcal }

    /** 缺口 = 消耗 − 摄入。正数是缺口，负数是吃超了。 */
    fun deficit(tdeeValue: Double, intakeValue: Double): Double = tdeeValue - intakeValue

    fun findWeight(data: AppData, day: String): Double? {
        val item = data.days.firstOrNull { it.date == day } ?: return null
        return if (item.weightKg.isTruthyWeight()) item.weightKg else null
    }

    fun currentWeight(data: AppData, today: LocalDate = LocalDate.now()): Double {
        findWeight(data, today.toString())?.let { return it }
        data.days.sortedByDescending { it.date }.forEach { item ->
            if (item.weightKg.isTruthyWeight()) return item.weightKg!!
        }
        val start = data.profile.startWeightKg
        return if (start > 0) start else 70.0
    }

    fun averageWeight(data: AppData, days: Int, end: LocalDate = LocalDate.now()): Double? {
        val endDay = end.toString()
        val startDay = end.minusDays((days - 1).toLong()).toString()
        val values = data.days
            .filter { it.weightKg.isTruthyWeight() && it.date >= startDay && it.date <= endDay }
            .map { it.weightKg!! }
        return if (values.isEmpty()) null else values.sum() / values.size
    }

    fun recentWeights(data: AppData, days: Int, today: LocalDate = LocalDate.now()): List<Pair<String, Double>> {
        val startDay = today.minusDays((days - 1).toLong()).toString()
        return data.days
            .filter { it.weightKg.isTruthyWeight() && it.date >= startDay }
            .map { it.date to it.weightKg!! }
            .sortedBy { it.first }
    }
}
