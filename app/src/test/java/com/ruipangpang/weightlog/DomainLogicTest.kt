package com.ruipangpang.weightlog

import com.ruipangpang.weightlog.data.AppConfig
import com.ruipangpang.weightlog.data.AppData
import com.ruipangpang.weightlog.data.DayRecord
import com.ruipangpang.weightlog.data.Exercise
import com.ruipangpang.weightlog.data.ExerciseDef
import com.ruipangpang.weightlog.data.Meal
import com.ruipangpang.weightlog.data.Profile
import com.ruipangpang.weightlog.domain.Advice
import com.ruipangpang.weightlog.domain.AiGuard
import com.ruipangpang.weightlog.domain.AssistantBrain
import com.ruipangpang.weightlog.domain.AssistantSnapshot
import com.ruipangpang.weightlog.domain.Calorie
import com.ruipangpang.weightlog.domain.Weekly
import com.ruipangpang.weightlog.domain.exerciseLabel
import com.ruipangpang.weightlog.domain.formatDay
import com.ruipangpang.weightlog.domain.formatG
import com.ruipangpang.weightlog.domain.mealTypeForNow
import com.ruipangpang.weightlog.domain.pyFixed
import com.ruipangpang.weightlog.domain.pySignedFixed
import com.ruipangpang.weightlog.domain.shortDate
import com.ruipangpang.weightlog.domain.weekStartOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 领域逻辑回归测试：数字口径与 wen 案逐条对照桌面版 app/calorie.py、advice.py、weekly.py、ai.py。
 * 用固定日期，避免随测试运行日期漂移（桌面版 selfcheck 就吃过写死日期的亏）。
 */
class DomainLogicTest {

    private val cfg = AppConfig()

    private val library: Map<String, ExerciseDef> = mapOf(
        "平板杠铃卧推" to ExerciseDef("平板杠铃卧推", "strength", 6.0),
        "跑步机慢跑" to ExerciseDef("跑步机慢跑", "cardio", 8.3, "run", listOf("minutes", "speed", "incline")),
        "椭圆机" to ExerciseDef("椭圆机", "cardio", 5.0),
    )

    // ── 热量估算 ──

    @Test
    fun metKcalMatchesFormula() {
        // MET × 3.5 × 体重 ÷ 200 × 分钟
        assertEquals(441.0, Calorie.metKcal(6.0, 70.0, 60.0), 1e-9)
        assertEquals(36.75, Calorie.metKcal(6.0, 70.0, 5.0), 1e-9)
    }

    @Test
    fun acsmWalkMatchesFormula() {
        // v=100m/min, g=0 → VO2=0.1*100+3.5=13.5；kcal=13.5*70/1000*5*30
        assertEquals(141.75, Calorie.acsmKcal("walk", 6.0, 0.0, 70.0, 30.0), 1e-9)
    }

    @Test
    fun acsmRunWithInclineMatchesFormula() {
        val v = 8.5 * 1000 / 60.0
        val vo2 = 0.2 * v + 0.9 * v * 0.03 + 3.5
        val expected = vo2 * 70.0 / 1000.0 * 5.0 * 30.0
        assertEquals(expected, Calorie.acsmKcal("run", 8.5, 3.0, 70.0, 30.0), 1e-9)
    }

    @Test
    fun strengthMinutesFollowSetRestRule() {
        val e = Exercise(part = "胸", item = "平板杠铃卧推", sets = 4, reps = 10, weight = 60.0)
        // (4×10×3 + 3×90) / 60 = 390/60 = 6.5
        assertEquals(6.5, Calorie.strengthMinutes(e, cfg), 1e-9)
        // 没填次数时按每组 2.5 分钟
        assertEquals(10.0, Calorie.strengthMinutes(e.copy(reps = 0), cfg), 1e-9)
        assertEquals(0.0, Calorie.strengthMinutes(e.copy(sets = 0), cfg), 1e-9)
    }

    @Test
    fun exerciseBreakdownSplitsStrengthAndCardio() {
        val day = DayRecord(date = "2026-11-28")
        day.exercises.add(Exercise(part = "胸", item = "平板杠铃卧推", sets = 4, reps = 10, weight = 60.0))
        day.exercises.add(Exercise(part = "有氧", item = "跑步机慢跑", minutes = 30, speed = 8.5, incline = 3.0))
        day.exercises.add(Exercise(part = "有氧", item = "椭圆机", minutes = 20))

        val b = Calorie.exerciseBreakdown(day, 70.0, cfg, library)
        val strengthKcal = Calorie.metKcal(6.0, 70.0, 6.5)
        val runKcal = Calorie.acsmKcal("run", 8.5, 3.0, 70.0, 30.0)
        val ellipseKcal = Calorie.metKcal(5.0, 70.0, 20.0)

        assertEquals(6.5, b.strengthMinutes, 1e-9)
        assertEquals(50.0, b.cardioMinutes, 1e-9)
        assertEquals(strengthKcal + runKcal + ellipseKcal, b.kcal, 1e-9)
    }

    @Test
    fun bmrMaleFemaleDiffer() {
        val male = Profile(age = 30, heightCm = 175.0, sex = "男")
        val female = Profile(age = 30, heightCm = 175.0, sex = "女")
        assertEquals(1748.75, Calorie.bmr(male, 80.0), 1e-9)
        assertEquals(1582.75, Calorie.bmr(female, 80.0), 1e-9)
    }

    @Test
    fun tdeeAndDeficitFollowProfileAndActivity() {
        val data = AppData()
        data.profile = Profile(age = 30, heightCm = 175.0, sex = "男", startWeightKg = 78.0)
        val day = DayRecord(date = "2026-11-28")
        day.meals.add(Meal("早餐", "米饭", 174.0))
        day.meals.add(Meal("午餐", "鸡胸肉", 300.0))
        val tdee = Calorie.tdee(data, day, cfg, 78.0, library)
        assertEquals(2074.5, tdee, 1e-9)
        assertEquals(474.0, Calorie.intake(day), 1e-9)
        assertEquals(tdee - 474.0, Calorie.deficit(tdee, Calorie.intake(day)), 1e-9)
    }

    @Test
    fun currentWeightFallsBackToLatestThenStartThen70() {
        val today = LocalDate.parse("2026-11-28")
        val data = AppData()
        data.profile.startWeightKg = 87.0

        assertEquals(87.0, Calorie.currentWeight(data, today), 1e-9)

        val older = DayRecord(date = "2026-11-20"); older.weightKg = 85.0
        val newer = DayRecord(date = "2026-11-25"); newer.weightKg = 84.0
        data.days.add(older); data.days.add(newer)
        assertEquals(84.0, Calorie.currentWeight(data, today), 1e-9)

        val todayRec = DayRecord(date = "2026-11-28"); todayRec.weightKg = 83.5
        data.days.add(todayRec)
        assertEquals(83.5, Calorie.currentWeight(data, today), 1e-9)

        val blank = AppData()
        assertEquals(70.0, Calorie.currentWeight(blank, today), 1e-9)
    }

    @Test
    fun averageAndRecentWeightsUseDateWindow() {
        val today = LocalDate.parse("2026-11-28")
        val data = AppData()
        listOf(
            "2026-11-10" to 88.0,
            "2026-11-22" to 80.0,
            "2026-11-23" to 79.0,
            "2026-11-28" to 78.0,
        ).forEach { (date, w) ->
            val d = DayRecord(date = date); d.weightKg = w; data.days.add(d)
        }

        // 最近 7 天 = 11-22..11-28
        assertEquals(79.0, Calorie.averageWeight(data, 7, today)!!, 1e-9)
        // 前 7 天 = 11-15..11-21 → 没有
        assertNull(Calorie.averageWeight(data, 7, today.minusDays(7)))
        val recent = Calorie.recentWeights(data, 7, today)
        assertEquals(listOf("2026-11-22", "2026-11-23", "2026-11-28"), recent.map { it.first })
    }

    // ── 建议规则 ──

    private fun baseTrendData(prevWeight: Double, recentWeight: Double): AppData {
        val data = AppData()
        data.profile = Profile(age = 30, heightCm = 175.0, sex = "男", startWeightKg = prevWeight)
        // 前 7 天：11-15..11-21
        for (day in 15..21) {
            val d = DayRecord(date = "2026-11-%02d".format(day)); d.weightKg = prevWeight; data.days.add(d)
        }
        // 最近 7 天：11-22..11-28
        for (day in 22..28) {
            val d = DayRecord(date = "2026-11-%02d".format(day)); d.weightKg = recentWeight; data.days.add(d)
        }
        return data
    }

    private fun adviceFor(
        data: AppData,
        day: DayRecord? = null,
        today: LocalDate = LocalDate.parse("2026-11-28"),
    ): List<Advice.Item> {
        val record = day ?: data.days.first { it.date == today.toString() }
        return Advice.build(data, record, cfg, library, today)
    }

    @Test
    fun adviceTooFewSamplesShortCircuits() {
        val data = AppData()
        data.days.add(DayRecord(date = "2026-11-27").apply { weightKg = 80.0 })
        data.days.add(DayRecord(date = "2026-11-28").apply { weightKg = 79.0 })
        val result = adviceFor(data)
        assertEquals(1, result.size)
        assertEquals("样本还太少", result[0].title)
        assertEquals("目前只有 2 天体重记录", result[0].basis)
    }

    @Test
    fun adviceFastLossWarnAndGoodDeficit() {
        val data = baseTrendData(80.0, 78.0)
        val day = data.days.first { it.date == "2026-11-28" }
        day.meals.add(Meal("午餐", "米饭", 1500.0))

        val result = adviceFor(data, day)
        val titles = result.map { it.title }
        assertEquals(listOf("掉得比计划快", "缺口在合理区间", "还没有训练记录", "还没设目标体重"), titles)
        assertEquals("7 日均值 80.0 → 78.0 kg，一周 -2.5%", result[0].basis)
        assertEquals("warn", result[0].level)
        assertEquals("消耗约 2074 kcal，摄入 1500 kcal，缺口 574 kcal", result[1].basis)
        assertEquals("good", result[1].level)
    }

    @Test
    fun adviceRisingStallAndOnTrack() {
        assertEquals("这周在涨", adviceFor(baseTrendData(80.0, 80.8))[0].title)
        assertEquals("体重没动", adviceFor(baseTrendData(80.0, 80.0))[0].title)
        assertEquals("节奏正好", adviceFor(baseTrendData(80.0, 79.6))[0].title)
    }

    @Test
    fun adviceDailyDeficitBranches() {
        // 缺口太大：吃 500
        run {
            val data = baseTrendData(80.0, 78.0)
            val day = data.days.first { it.date == "2026-11-28" }
            day.meals.add(Meal("午餐", "米饭", 500.0))
            val item = adviceFor(data, day).first { it.title == "缺口太大" }
            assertEquals("warn", item.level)
            assertEquals("消耗约 2074 kcal，摄入 500 kcal，缺口 1574 kcal", item.basis)
        }
        // 吃超了：吃 2500，缺口 -425.5 → Python %.0f 为 -426？验证带「超出」
        run {
            val data = baseTrendData(80.0, 78.0)
            val day = data.days.first { it.date == "2026-11-28" }
            day.meals.add(Meal("晚餐", "火锅", 2500.0))
            val item = adviceFor(data, day).first { it.title == "今天吃超了" }
            assertTrue(item.basis.contains("超出 426 kcal"))
        }
        // 没记饮食
        run {
            val data = baseTrendData(80.0, 78.0)
            val item = adviceFor(data).first { it.title == "今天还没记饮食" }
            assertEquals("今日摄入为 0", item.basis)
        }
        // 放纵餐
        run {
            val data = baseTrendData(80.0, 78.0)
            val day = data.days.first { it.date == "2026-11-28" }
            day.isCheatDay = true
            day.meals.add(Meal("晚餐", "火锅", 2500.0))
            val item = adviceFor(data, day).first { it.title == "今天是放纵餐" }
            assertEquals("今日摄入 2500 kcal，已标记放纵餐", item.basis)
        }
    }

    @Test
    fun adviceCheatCountOverLimit() {
        val data = baseTrendData(80.0, 78.0)
        data.days.first { it.date == "2026-11-24" }.isCheatDay = true
        data.days.first { it.date == "2026-11-28" }.isCheatDay = true
        val item = adviceFor(data).first { it.title == "这周放纵餐超标" }
        assertEquals("本周（11月23日 起）标记 2 次", item.basis)
        assertTrue(item.text.contains("计划是每周 1 次，实际已经 2 次"))
    }

    @Test
    fun adviceTrainingAndWeightGaps() {
        val data = baseTrendData(80.0, 78.0)
        data.days.first { it.date == "2026-11-24" }.exercises.add(
            Exercise(part = "胸", item = "平板杠铃卧推", sets = 4, reps = 10, weight = 60.0)
        )
        // 今天不记体重，最近一次是 11-28（窗口内都有体重）→ 没有断记；训练最近 11-24 → 4 天
        val result = adviceFor(data)
        val train = result.first { it.title == "已经 4 天没训练" }
        assertEquals("最近一次训练：11月24日", train.basis)

        // 断记体重：删掉 11-25 以后的体重
        data.days.filter { it.date >= "2026-11-25" }.forEach { it.weightKg = null }
        val result2 = adviceFor(data)
        assertTrue(result2.any { it.title == "已经 4 天没记体重" && it.basis == "最近一次体重：11月24日" })
    }

    @Test
    fun adviceTargetSetSuppressesPrompt() {
        val data = baseTrendData(80.0, 78.0)
        data.profile.targetWeightKg = 75.0
        assertFalse(adviceFor(data).any { it.title == "还没设目标体重" })
    }

    // ── 本周小结 ──

    @Test
    fun weeklySummaryMatchesDesktopOutput() {
        val today = LocalDate.parse("2026-11-28")
        val data = AppData()
        data.profile = Profile(age = 30, heightCm = 175.0, sex = "男", startWeightKg = 80.0, targetWeightKg = 75.0)

        // 上周：11-20 体重 80.2
        data.days.add(DayRecord(date = "2026-11-20").apply { weightKg = 80.2 })

        // 本周一 11-23：体重 80.0，吃 1800，练胸 4×11
        data.days.add(DayRecord(date = "2026-11-23").apply {
            weightKg = 80.0
            meals.add(Meal("早餐", "米饭", 1800.0))
            exercises.add(Exercise(part = "胸", item = "平板杠铃卧推", sets = 4, reps = 11, weight = 60.0))
        })
        // 11-24：体重 79.8，放纵餐，吃 1500
        data.days.add(DayRecord(date = "2026-11-24").apply {
            weightKg = 79.8
            isCheatDay = true
            meals.add(Meal("午餐", "火锅", 1500.0))
        })
        // 11-26：体重 79.4，跑步机慢跑 30 分钟 8.5km/h 坡度3
        data.days.add(DayRecord(date = "2026-11-26").apply {
            weightKg = 79.4
            exercises.add(Exercise(part = "有氧", item = "跑步机慢跑", minutes = 30, speed = 8.5, incline = 3.0))
        })
        // 11-28：体重 79.2，吃 1700
        data.days.add(DayRecord(date = "2026-11-28").apply {
            weightKg = 79.2
            meals.add(Meal("晚餐", "鸡胸肉", 1700.0))
        })

        val summary = Weekly.build(data, cfg, today, library)
        val lines = summary.lines

        assertEquals("本周 11/23–11/28，体重记了 4/6 天", lines[0])
        assertEquals("体重 80.0 → 79.2（-0.8 kg），周均 79.6，比上周 -0.6", lines[1])
        assertEquals("训练 2 次（胸 1、有氧 1），力量 7 分 · 有氧 30 分", lines[2])
        assertEquals("有记录的 3 天里，平均摄入 1667 kcal", lines[3])
        assertEquals("放纵餐 1 次（计划每周 1 次）", lines[4])
        assertEquals("断记：11/25、11/27", lines[5])

        val facts = summary.facts
        assertEquals("2026-11-23 ~ 2026-11-28", facts.getString("本周起止"))
        assertEquals(6, facts.getInt("已过天数"))
        assertEquals(4, facts.getInt("记录体重的天数"))
        assertEquals(80.0, facts.getJSONObject("体重").getDouble("本周首次"), 1e-9)
        assertEquals(79.2, facts.getJSONObject("体重").getDouble("本周最近"), 1e-9)
        assertEquals(79.6, facts.getJSONObject("体重").getDouble("本周均值"), 1e-9)
        assertEquals(80.2, facts.getJSONObject("体重").getDouble("上周均值"), 1e-9)
        assertEquals(2, facts.getJSONObject("训练").getInt("次数"))
        assertEquals(7, facts.getJSONObject("训练").getInt("力量分钟"))
        assertEquals(30, facts.getJSONObject("训练").getInt("有氧分钟"))
        assertEquals(3, facts.getJSONObject("饮食").getInt("有摄入记录的天数"))
        assertEquals(1667, facts.getJSONObject("饮食").getInt("平均摄入"))
        assertEquals(1, facts.getInt("放纵餐次数"))
        assertEquals(2, facts.getJSONArray("断记日期").length())
        assertEquals("2026-11-25", facts.getJSONArray("断记日期").getString(0))
    }

    @Test
    fun weeklySummaryEmptyWeekFallbacks() {
        val today = LocalDate.parse("2026-11-28")
        val data = AppData()
        val summary = Weekly.build(data, cfg, today, library)
        assertEquals("本周还没记体重", summary.lines[1])
        assertEquals("本周还没有训练记录", summary.lines[2])
        // 没有饮食记录时没有摄入那一行；没有放纵餐时不带计划说明
        assertTrue(summary.lines.any { it == "放纵餐 0 次" })
        assertTrue(summary.lines.last() == "断记：11/23、11/24、11/25、11/26、11/27、11/28")
    }

    // ── 文案护栏 ──

    @Test
    fun guardDropsDangerousAdvice() {
        val (allowed, reason) = AiGuard.guardAdvice("建议每天吃减肥药")
        assertFalse(allowed)
        assertTrue(reason.contains("「减肥药」"))
        assertFalse(AiGuard.guardAdvice("推荐去抽脂").first)
        assertFalse(AiGuard.guardAdvice("试试催吐").first)
    }

    @Test
    fun guardAllowsNegatedWarnings() {
        assertTrue(AiGuard.guardAdvice("不要依赖减肥药，也别用泻药。").first)
        assertTrue(AiGuard.guardAdvice("禁止使用利尿剂").first)
        assertTrue(AiGuard.guardAdvice("正常吃饭，别饿着").first)
        // 「不」离得太远不算否定
        assertFalse(AiGuard.guardAdvice("不用担心，我建议吃减肥药").first)
    }

    // ── 标签 / 格式化 ──

    @Test
    fun formatGMatchesPythonStyle() {
        assertEquals("60", formatG(60.0))
        assertEquals("8.5", formatG(8.5))
        assertEquals("0", formatG(0.0))
        assertEquals("8.33333", formatG(8.3333333))
        assertEquals("2.5", formatG(2.5))
    }

    @Test
    fun pyFormattingMatchesPythonTies() {
        // 2074.5 在 Python f"{:.0f}" 里是 2074（银行家舍入），Java 默认会变 2075
        assertEquals("2074", pyFixed(2074.5, 0))
        assertEquals("+2.5", pySignedFixed(2.5, 1))
        // -0.95 的二进制值略小于 -0.95，Python 格式化同样得到 -0.9
        assertEquals("-0.9", pySignedFixed(-0.95, 1))
        assertEquals("-2.5", pySignedFixed(-2.5, 1))
        assertEquals("+0.0", pySignedFixed(0.0, 1))
    }

    @Test
    fun exerciseLabelsMatchDesktop() {
        val strength = Exercise(part = "胸", item = "平板杠铃卧推", sets = 4, reps = 10, weight = 60.0)
        assertEquals("胸 平板杠铃卧推 4×10 @ 60kg", exerciseLabel(strength))

        val cardio = Exercise(part = "有氧", item = "跑步机慢跑", minutes = 30, speed = 8.5, incline = 3.0)
        assertEquals("有氧 跑步机慢跑 30 分钟 · 8.5 km/h · 坡度 3%", exerciseLabel(cardio))

        val plainCardio = Exercise(part = "有氧", item = "椭圆机", minutes = 20)
        assertEquals("有氧 椭圆机 20 分钟", exerciseLabel(plainCardio))
    }

    @Test
    fun datesAndMealTypesFollowDesktop() {
        assertEquals("早餐", mealTypeForNow(9))
        assertEquals("午餐", mealTypeForNow(10))
        assertEquals("午餐", mealTypeForNow(14))
        assertEquals("晚餐", mealTypeForNow(15))
        assertEquals("晚餐", mealTypeForNow(20))
        assertEquals("加餐", mealTypeForNow(21))
        assertEquals("加餐", mealTypeForNow(23))

        assertEquals(LocalDate.parse("2026-11-23"), weekStartOf(LocalDate.parse("2026-11-28")))
        assertEquals("11月28日 周六", formatDay("2026-11-28"))
        assertEquals("11/28", shortDate("2026-11-28"))
    }

    @Test
    fun assistantBrainAnswersByTopicWithRealNumbers() {
        val snapshot = AssistantSnapshot(
            date = "2027-01-01",
            weightKg = 87.0,
            weekAvgKg = 87.2,
            startWeightKg = 90.0,
            targetWeightKg = 75.0,
            intakeKcal = 1200.0,
            tdeeKcal = 2200.0,
            deficitKcal = 1000.0,
            exerciseKcal = 180.0,
            strengthMinutes = 40.0,
            cardioMinutes = 0.0,
            mealCount = 2,
            exerciseCount = 3,
            isCheatDay = false,
            weekWorkoutCount = 2,
            adviceCount = 1,
        )
        assertTrue(AssistantBrain.reply("今天热量缺口多少", snapshot).contains("1000"))
        assertTrue(AssistantBrain.reply("今天吃得怎样", snapshot).contains("1200"))
        assertTrue(AssistantBrain.reply("体重趋势怎么样", snapshot).contains("87.0"))
        assertTrue(AssistantBrain.reply("练什么合适", snapshot).contains("本周累计 2 练"))
        // 安全护栏：不推荐药物或极端节食
        val allAnswers = listOf("吃多少", "怎么瘦", "练什么", "喝水", "睡眠", "放纵餐", "随便聊聊")
            .joinToString("\n") { AssistantBrain.reply(it, snapshot) }
        assertTrue(AiGuard.guardAdvice(allAnswers).first)
    }

    @Test
    fun normalizeAiBaseUrlConvertsChineseImePunctuation() {
        assertEquals(
            "http://127.0.0.1:8765",
            com.ruipangpang.weightlog.domain.normalizeAiBaseUrl("http：、、127。0。0。1：8765"),
        )
        assertEquals("https://api.deepseek.com", com.ruipangpang.weightlog.domain.normalizeAiBaseUrl(" https：//api．deepseek．com/ "))
    }

    @Test
    fun normalizeAiModelStripsPinyinApostropheAndFullwidthDash() {
        assertEquals("mock-vivo-model", com.ruipangpang.weightlog.domain.normalizeAiModel("mock－vivo－mo'de'l"))
        assertEquals("deepseek-chat", com.ruipangpang.weightlog.domain.normalizeAiModel(" deepseek-chat "))
    }
}
