package com.ruipangpang.weightlog.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 存档读写：与桌面版 store.py 同一套策略。
 * - 单文件 weightlog.json
 * - 先写 .tmp 再原子替换
 * - 每天第一次保存留一份 backups/weightlog-YYYY-MM-DD.json，保留 30 天
 * - 文件坏了：改名 weightlog.broken-时间戳.json 留证，回退最近一份备份，再不行重开新档
 */
class JsonStore(
    val dataDir: File,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    val dataFile = File(dataDir, "weightlog.json")
    private val backupDir = File(dataDir, "backups").apply { mkdirs() }

    fun load(): AppData {
        if (!dataFile.exists()) return AppData()
        return try {
            parseData(dataFile.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            quarantineBroken()
            val latest = latestBackup()
            if (latest != null) {
                try {
                    return parseData(latest.readText(Charsets.UTF_8))
                } catch (_: Exception) {
                    // 备份也坏了，继续重开新档
                }
            }
            AppData()
        }
    }

    @Synchronized
    fun save(data: AppData) {
        dataDir.mkdirs()
        val text = serializeData(data)
        val tmp = File(dataDir, "weightlog.tmp")
        tmp.writeText(text, Charsets.UTF_8)
        try {
            Files.move(
                tmp.toPath(),
                dataFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } catch (_: Exception) {
            Files.move(tmp.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        backupToday()
    }

    private fun quarantineBroken() {
        val stamp = java.text.SimpleDateFormat("yyyyMMddHHmmss", java.util.Locale.US).format(java.util.Date())
        try {
            dataFile.renameTo(File(dataDir, "weightlog.broken-$stamp.json"))
        } catch (_: Exception) {
        }
    }

    private fun backupToday() {
        try {
            val target = File(backupDir, "weightlog-${today().toString()}.json")
            if (target.exists()) return
            dataFile.copyTo(target, overwrite = true)
            pruneBackups(30)
        } catch (_: Exception) {
            // 备份失败不该影响正常使用
        }
    }

    private fun pruneBackups(keepDays: Int) {
        val cutoff = today().minusDays(keepDays.toLong())
        backupDir.listFiles()?.forEach { file ->
            if (!file.name.startsWith("weightlog-") || !file.name.endsWith(".json")) return@forEach
            val stampText = file.name.removePrefix("weightlog-").removeSuffix(".json")
            try {
                val stamp = LocalDate.parse(stampText, DateTimeFormatter.ISO_LOCAL_DATE)
                if (stamp.isBefore(cutoff)) file.delete()
            } catch (_: Exception) {
            }
        }
    }

    private fun latestBackup(): File? =
        backupDir.listFiles()
            ?.filter { it.name.startsWith("weightlog-") && it.name.endsWith(".json") }
            ?.maxByOrNull { it.name }

    companion object {
        // ── JSON ⇄ 模型 ──

        fun parseData(text: String): AppData {
            val root = JSONObject(text)
            val data = AppData()
            data.version = root.optInt("version", 1)

            val p = root.optJSONObject("profile")
            val profile = data.profile
            if (p != null) {
                profile.startWeightKg = p.optDouble("startWeightKg", 0.0).takeUnless { it.isNaN() } ?: 0.0
                val startDate = p.optString("startDate", "")
                profile.startDate = startDate.ifBlank { LocalDate.now().toString() }
                profile.targetWeightKg = if (p.has("targetWeightKg") && !p.isNull("targetWeightKg")) {
                    p.optDouble("targetWeightKg", 0.0).takeUnless { it.isNaN() }
                } else null
                profile.age = p.optInt("age", 30)
                profile.heightCm = p.optDouble("heightCm", 170.0).takeUnless { it.isNaN() } ?: 170.0
                profile.sex = p.optString("sex", "男").ifBlank { "男" }
                profile.onboarded = p.optBoolean("onboarded", false)
            }

            val days = root.optJSONArray("days")
            if (days != null) {
                for (i in 0 until days.length()) {
                    val o = days.optJSONObject(i) ?: continue
                    val record = DayRecord(date = o.optString("date", ""))
                    record.weightKg = if (o.has("weightKg") && !o.isNull("weightKg")) {
                        o.optDouble("weightKg", 0.0).takeUnless { it.isNaN() }
                    } else null
                    record.isCheatDay = o.optBoolean("isCheatDay", false)

                    o.optJSONArray("meals")?.let { arr ->
                        for (j in 0 until arr.length()) {
                            val m = arr.optJSONObject(j) ?: continue
                            record.meals.add(
                                Meal(
                                    mealType = m.optString("mealType", ""),
                                    name = m.optString("name", ""),
                                    kcal = m.optDouble("kcal", 0.0).takeUnless { it.isNaN() } ?: 0.0,
                                )
                            )
                        }
                    }

                    o.optJSONArray("exercises")?.let { arr ->
                        for (j in 0 until arr.length()) {
                            val e = arr.optJSONObject(j) ?: continue
                            record.exercises.add(
                                Exercise(
                                    part = e.optString("part", ""),
                                    item = e.optString("item", ""),
                                    sets = e.optInt("sets", 0),
                                    reps = e.optInt("reps", 0),
                                    weight = e.optDouble("weight", 0.0).takeUnless { it.isNaN() } ?: 0.0,
                                    minutes = e.optInt("minutes", 0),
                                    speed = e.optDouble("speed", 0.0).takeUnless { it.isNaN() } ?: 0.0,
                                    incline = e.optDouble("incline", 0.0).takeUnless { it.isNaN() } ?: 0.0,
                                )
                            )
                        }
                    }

                    o.optJSONArray("photos")?.let { arr ->
                        for (j in 0 until arr.length()) {
                            val name = arr.optString(j, "")
                            if (name.isNotBlank()) record.photos.add(name)
                        }
                    }

                    data.days.add(record)
                }
            }
            data.days.sortBy { it.date }
            return data
        }

        fun serializeData(data: AppData): String {
            val root = JSONObject()
            root.put("version", data.version)

            val p = JSONObject()
            p.put("startWeightKg", data.profile.startWeightKg)
            p.put("startDate", data.profile.startDate)
            p.put("targetWeightKg", data.profile.targetWeightKg ?: JSONObject.NULL)
            p.put("age", data.profile.age)
            p.put("heightCm", data.profile.heightCm)
            p.put("sex", data.profile.sex)
            p.put("onboarded", data.profile.onboarded)
            root.put("profile", p)

            val days = JSONArray()
            for (d in data.days) {
                val o = JSONObject()
                o.put("date", d.date)
                o.put("weightKg", d.weightKg ?: JSONObject.NULL)
                o.put("isCheatDay", d.isCheatDay)

                val meals = JSONArray()
                for (m in d.meals) {
                    meals.put(
                        JSONObject()
                            .put("mealType", m.mealType)
                            .put("name", m.name)
                            .put("kcal", m.kcal)
                    )
                }
                o.put("meals", meals)

                val exercises = JSONArray()
                for (e in d.exercises) {
                    exercises.put(
                        JSONObject()
                            .put("part", e.part)
                            .put("item", e.item)
                            .put("sets", e.sets)
                            .put("reps", e.reps)
                            .put("weight", e.weight)
                            .put("minutes", e.minutes)
                            .put("speed", e.speed)
                            .put("incline", e.incline)
                    )
                }
                o.put("exercises", exercises)

                val photos = JSONArray()
                d.photos.forEach { photos.put(it) }
                o.put("photos", photos)

                days.put(o)
            }
            root.put("days", days)
            return root.toString(2)
        }

        // 与桌面版 store.py 的同名函数等价：只读某天，不建空记录
        fun findDay(data: AppData, day: String): DayRecord? = data.days.firstOrNull { it.date == day }

        /** 取某天的记录，没有就建一条并按日期排序。 */
        fun getDay(data: AppData, day: String): DayRecord {
            findDay(data, day)?.let { return it }
            val record = DayRecord(date = day)
            data.days.add(record)
            data.days.sortBy { it.date }
            return record
        }
    }
}
