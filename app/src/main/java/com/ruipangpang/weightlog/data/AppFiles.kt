package com.ruipangpang.weightlog.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 应用私有目录布局（对应桌面版的「用户目录」）：
 *
 *   files/config.json        配置（首次启动从 assets 复制一份，之后可改）
 *   files/ai-key.txt         模型密钥（单独文件，不写进 config）
 *   files/data/weightlog.json  全部记录
 *   files/data/backups/      每日备份，保留 30 天
 *   files/data/photos/       照片，最多 15 张
 *   files/data/foods.json    食物库（首次从 assets 复制，可改）
 *   files/data/exercises.json 动作库（首次从 assets 复制，可改）
 *   files/data/ai-usage.json 今日模型调用次数
 */
class AppFiles(private val context: Context) {
    val rootDir: File = context.filesDir
    val dataDir: File = File(rootDir, "data")
    val configFile: File = File(rootDir, "config.json")
    val keyFile: File = File(rootDir, "ai-key.txt")
    val photosDir: File = File(dataDir, "photos")

    init {
        dataDir.mkdirs()
        photosDir.mkdirs()
        seedIfMissing("foods.json", File(dataDir, "foods.json"))
        seedIfMissing("exercises.json", File(dataDir, "exercises.json"))
        seedIfMissing("config.json", configFile)
    }

    private fun seedIfMissing(assetName: String, target: File) {
        if (target.exists()) return
        try {
            target.parentFile?.mkdirs()
            context.assets.open(assetName).use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (_: Exception) {
            // assets 缺失时上层会退回空库/默认值，不影响启动
        }
    }

    fun loadFoods(): List<Food> {
        val text = readLocalOrAsset(File(dataDir, "foods.json"), "foods.json") ?: return emptyList()
        return try {
            val array = JSONArray(text)
            val result = ArrayList<Food>(array.length())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val name = o.optString("name", "").trim()
                if (name.isEmpty()) continue
                result.add(
                    Food(
                        name = name,
                        portion = o.optString("portion", ""),
                        kcal = o.optDouble("kcal", 0.0).takeUnless { it.isNaN() } ?: 0.0,
                        category = o.optString("category", ""),
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadExerciseLibrary(): Map<String, List<ExerciseDef>> {
        val text = readLocalOrAsset(File(dataDir, "exercises.json"), "exercises.json") ?: return emptyMap()
        return try {
            val root = JSONObject(text)
            val result = LinkedHashMap<String, List<ExerciseDef>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val part = keys.next()
                if (part.startsWith("_")) continue
                val items = root.optJSONArray(part) ?: continue
                val list = ArrayList<ExerciseDef>()
                for (i in 0 until items.length()) {
                    val o = items.optJSONObject(i) ?: continue
                    val name = o.optString("name", "").trim()
                    if (name.isEmpty()) continue
                    list.add(
                        ExerciseDef(
                            name = name,
                            type = o.optString("type", "strength").ifBlank { "strength" },
                            met = if (o.has("met") && !o.isNull("met")) {
                                o.optDouble("met", 0.0).takeUnless { it.isNaN() }
                            } else null,
                            acsm = if (o.has("acsm") && !o.isNull("acsm")) {
                                o.optString("acsm", "").ifBlank { null }
                            } else null,
                            metrics = o.optJSONArray("metrics")?.let { arr ->
                                (0 until arr.length()).map { arr.optString(it, "") }.filter { it.isNotBlank() }
                            },
                        )
                    )
                }
                if (list.isNotEmpty()) result[part] = list
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun readLocalOrAsset(local: File, assetName: String): String? {
        if (local.exists()) {
            return try {
                local.readText(Charsets.UTF_8)
            } catch (_: Exception) {
                null
            }
        }
        return try {
            context.assets.open(assetName).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }
}
