package com.ruipangpang.weightlog

import com.ruipangpang.weightlog.data.AppConfig
import com.ruipangpang.weightlog.data.AppData
import com.ruipangpang.weightlog.data.DayRecord
import com.ruipangpang.weightlog.data.Exercise
import com.ruipangpang.weightlog.data.JsonStore
import com.ruipangpang.weightlog.data.Meal
import com.ruipangpang.weightlog.data.Profile
import com.ruipangpang.weightlog.data.saveAiSection
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate

/** 存档、配置、自愈、备份的单元测试（在临时目录里跑，不碰真实数据）。 */
class StorageConfigTest {

    private fun tempDir(): File = Files.createTempDirectory("weightlog-test-").toFile()

    @Test
    fun desktopFormatJsonIsParsedAndRoundTripped() {
        // 与桌面版 data/weightlog.json 同结构的样例
        val sample = """
            {
              "version": 1,
              "profile": {
                "startWeightKg": 87, "startDate": "2026-11-28",
                "targetWeightKg": 77, "age": 21, "heightCm": 172,
                "sex": "男", "onboarded": true
              },
              "days": [
                {
                  "date": "2026-11-28", "weightKg": 86.5, "isCheatDay": false,
                  "meals": [{"mealType": "早餐", "name": "米饭", "kcal": 174}],
                  "exercises": [
                    {"part": "胸", "item": "平板杠铃卧推", "sets": 4, "reps": 10, "weight": 60, "minutes": 0, "speed": 0, "incline": 0},
                    {"part": "有氧", "item": "跑步机慢跑", "sets": 0, "reps": 0, "weight": 0, "minutes": 30, "speed": 8.5, "incline": 3}
                  ],
                  "photos": ["20261128-101010-0.jpg"]
                }
              ]
            }
        """.trimIndent()

        val data = JsonStore.parseData(sample)
        assertEquals(87.0, data.profile.startWeightKg, 1e-9)
        assertEquals(77.0, data.profile.targetWeightKg!!, 1e-9)
        assertEquals(21, data.profile.age)
        assertEquals(172.0, data.profile.heightCm, 1e-9)
        assertTrue(data.profile.onboarded)
        assertEquals(1, data.days.size)
        val day = data.days[0]
        assertEquals("2026-11-28", day.date)
        assertEquals(86.5, day.weightKg!!, 1e-9)
        assertEquals(1, day.meals.size)
        assertEquals(174.0, day.meals[0].kcal, 1e-9)
        assertEquals(2, day.exercises.size)
        assertEquals("有氧", day.exercises[1].part)
        assertEquals(8.5, day.exercises[1].speed, 1e-9)
        assertEquals(listOf("20261128-101010-0.jpg"), day.photos)

        // 重新序列化再解析，字段不丢
        val again = JsonStore.parseData(JsonStore.serializeData(data))
        assertEquals(87.0, again.profile.startWeightKg, 1e-9)
        assertEquals(77.0, again.profile.targetWeightKg!!, 1e-9)
        assertEquals(86.5, again.days[0].weightKg!!, 1e-9)
        assertEquals(30, again.days[0].exercises[1].minutes)
        assertEquals(3.0, again.days[0].exercises[1].incline, 1e-9)

        // null 字段与默认值
        val minimal = JsonStore.parseData("""{"version": 1, "profile": {}, "days": [{"date": "2026-11-27"}]}""")
        assertEquals(30, minimal.profile.age)
        assertEquals(170.0, minimal.profile.heightCm, 1e-9)
        assertNull(minimal.profile.targetWeightKg)
        assertNull(minimal.days[0].weightKg)
        assertFalse(minimal.days[0].isCheatDay)
        assertTrue(minimal.days[0].meals.isEmpty())
    }

    @Test
    fun missingDayIsNotCreatedWhenBrowsing() {
        val data = AppData()
        assertNull(JsonStore.findDay(data, "2026-11-28"))
        assertTrue(data.days.isEmpty())

        // getDay 会建并保持按日期排序
        JsonStore.getDay(data, "2026-11-28")
        JsonStore.getDay(data, "2026-11-26")
        assertEquals(listOf("2026-11-26", "2026-11-28"), data.days.map { it.date })
    }

    @Test
    fun saveCreatesDailyBackupAndAtomicFile() {
        val dir = tempDir()
        val fixedToday = LocalDate.parse("2026-11-28")
        val store = JsonStore(dir) { fixedToday }
        val data = AppData()
        data.profile = Profile(startWeightKg = 80.0, startDate = "2026-11-28")
        data.days.add(DayRecord(date = "2026-11-28").apply { weightKg = 80.0 })

        // 预先放一份 30 天前的旧备份，今天第一次保存时应当被清掉（和桌面版一样只在写当日备份时清理）
        val old = File(File(dir, "backups"), "weightlog-2026-10-20.json")
        old.parentFile?.mkdirs()
        old.writeText("{}")

        store.save(data)

        assertTrue(File(dir, "weightlog.json").exists())
        assertFalse(File(dir, "weightlog.tmp").exists())
        val backup = File(File(dir, "backups"), "weightlog-2026-11-28.json")
        assertTrue(backup.exists())
        assertFalse(old.exists())

        val loaded = JsonStore(dir).load()
        assertEquals(80.0, loaded.days[0].weightKg!!, 1e-9)
    }

    @Test
    fun brokenFileIsQuarantinedAndLatestBackupRestored() {
        val dir = tempDir()
        // 一份完好的备份
        File(dir, "backups").mkdirs()
        File(File(dir, "backups"), "weightlog-2026-11-27.json").writeText(
            JsonStore.serializeData(
                AppData().apply {
                    profile = Profile(startWeightKg = 85.0)
                    days.add(DayRecord(date = "2026-11-27").apply { weightKg = 85.0 })
                }
            )
        )
        // 主存档坏掉
        val broken = File(dir, "weightlog.json")
        broken.writeText("{ this is not json")

        val loaded = JsonStore(dir).load()
        assertEquals(85.0, loaded.days[0].weightKg!!, 1e-9)

        val quarantined = (dir.listFiles() ?: emptyArray()).filter { it.name.startsWith("weightlog.broken-") }
        assertEquals(1, quarantined.size)
        assertNotNull(quarantined.firstOrNull())
    }

    @Test
    fun configReadsChineseKeysAndToleratesBadValues() {
        val dir = tempDir()
        val file = File(dir, "config.json")
        file.writeText(
            """
            {
              "界面": {"窗口标题": "锐胖胖", "首屏显示天数": "bad"},
              "代谢估算": {"基础活动系数": 1.3, "力量训练MET": 4.0, "每组动作秒数": 3.5},
              "建议规则": {"每周放纵餐次数": 2},
              "模型API": {"启用": "是", "接口地址": "", "模型名": "deepseek-chat", "每日调用上限": 50}
            }
            """.trimIndent()
        )
        val cfg = AppConfig.load(file)
        assertEquals("锐胖胖", cfg.windowTitle)
        assertEquals(30, cfg.chartDays) // 不是数字 → 退回默认
        assertEquals(1.3, cfg.baseActivityFactor, 1e-9)
        assertEquals(4.0, cfg.strengthMet, 1e-9)
        assertEquals(3, cfg.secondsPerRep) // "3.5" 不是整数 → 默认 3
        assertEquals(2, cfg.cheatPerWeek)
        assertTrue(cfg.aiEnabled) // 中文「是」也认
        assertEquals("https://api.deepseek.com", cfg.aiBaseUrl) // 空串 → 默认地址
        assertEquals("deepseek-chat", cfg.aiModel)
        assertEquals(50, cfg.aiDailyLimit)
        assertEquals("ask", cfg.aiUploadPolicy)
        assertFalse("未配置深度思考时默认关闭", cfg.aiDeepThinking)
    }

    @Test
    fun deepThinkingTogglePersistsAndParsesChineseBool() {
        val dir = tempDir()
        val file = File(dir, "config.json")
        file.writeText("""{"模型API": {"深度思考": "开"}}""")
        assertTrue(AppConfig.load(file).aiDeepThinking)

        val cfg = AppConfig().apply { aiDeepThinking = false }
        saveAiSection(file, cfg)
        val reloaded = AppConfig.load(file)
        assertFalse(reloaded.aiDeepThinking)
        assertEquals(false, JSONObject(file.readText()).getJSONObject("模型API").getBoolean("深度思考"))
    }

    @Test
    fun savingAiSectionKeepsOtherConfigFields() {
        val dir = tempDir()
        val file = File(dir, "config.json")
        file.writeText("""{"界面": {"窗口标题": "锐胖胖", "首屏显示天数": 45}, "模型API": {"启用": false}}""")

        val cfg = AppConfig().apply {
            aiEnabled = true
            aiBaseUrl = "https://example.com/v1"
            aiModel = "my-model"
            aiDailyLimit = 10
            aiUploadPolicy = "always"
        }
        saveAiSection(file, cfg)

        val raw = JSONObject(file.readText())
        assertEquals("锐胖胖", raw.getJSONObject("界面").getString("窗口标题"))
        assertEquals(45, raw.getJSONObject("界面").getInt("首屏显示天数"))
        val section = raw.getJSONObject("模型API")
        assertTrue(section.getBoolean("启用"))
        assertEquals("https://example.com/v1", section.getString("接口地址"))
        assertEquals("my-model", section.getString("模型名"))
        assertEquals(10, section.getInt("每日调用上限"))
        assertEquals("always", section.getString("上传图片前"))
        assertTrue(section.has("超时秒数"))

        // 重读能还原
        val reloaded = AppConfig.load(file)
        assertTrue(reloaded.aiEnabled)
        assertEquals(45, reloaded.chartDays)
        assertEquals("my-model", reloaded.aiModel)
        assertEquals("always", reloaded.aiUploadPolicy)
    }

    @Test
    fun invalidConfigFallsBackToDefaults() {
        val dir = tempDir()
        val file = File(dir, "config.json")
        file.writeText("not json")
        val cfg = AppConfig.load(file)
        assertEquals("减肥日志", cfg.windowTitle)
        assertEquals(30, cfg.chartDays)
        assertFalse(cfg.aiEnabled)
        assertEquals(1, cfg.cheatPerWeek)
        assertEquals(20, cfg.aiDailyLimit)
    }

    @Test
    fun dataWithMealsSurvivesSaveLoad() {
        val dir = tempDir()
        val store = JsonStore(dir)
        val data = AppData()
        data.days.add(
            DayRecord(date = "2026-11-28").apply {
                weightKg = 78.3
                meals.add(Meal("加餐", "苹果", 95.0))
                exercises.add(Exercise(part = "背", item = "引体向上（宽握）", sets = 3, reps = 8, weight = 0.0))
            }
        )
        store.save(data)
        val loaded = JsonStore(dir).load()
        val day = loaded.days.first()
        assertEquals("加餐", day.meals[0].mealType)
        assertEquals("苹果", day.meals[0].name)
        assertEquals(95.0, day.meals[0].kcal, 1e-9)
        assertEquals("引体向上（宽握）", day.exercises[0].item)
        assertEquals(3, day.exercises[0].sets)
    }
}
