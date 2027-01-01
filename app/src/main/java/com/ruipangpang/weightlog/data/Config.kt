package com.ruipangpang.weightlog.data

import org.json.JSONObject
import java.io.File

/**
 * 配置。键名与桌面版 config.json 完全一致（中文键），改坏了自动退回默认值。
 * 桌面版里 config.json 放在 exe 旁或用户目录，这里放在应用私有目录 filesDir/config.json。
 */
data class AppConfig(
    // 界面
    var windowTitle: String = "减肥日志",
    var chartDays: Int = 30,
    // 代谢估算
    var baseActivityFactor: Double = 1.2,
    var strengthMet: Double = 3.5,
    var cardioMet: Double = 5.0,
    var secondsPerRep: Int = 3,
    var restSeconds: Int = 90,
    // 建议规则
    var fastLossPercentPerWeek: Double = 1.0,
    var stallWeeks: Int = 2,
    var cheatPerWeek: Int = 1,
    var cheatKcalLowerBound: Double = 1500.0,
    // 模型 API
    var aiEnabled: Boolean = false,
    var aiBaseUrl: String = "https://api.deepseek.com",
    var aiModel: String = "deepseek-flash",
    var aiTimeout: Int = 30,
    var aiDailyLimit: Int = 20,
    var aiUploadPolicy: String = "ask", // ask=每次问 / always=总是允许 / never=从不
    var aiDeepThinking: Boolean = false, // 默认关思考；开启后只作用于 AI 建议/助手对话/周报点评
) {
    companion object {
        fun load(file: File): AppConfig {
            val cfg = AppConfig()
            if (!file.exists()) return cfg
            val raw = try {
                JSONObject(file.readText(Charsets.UTF_8))
            } catch (_: Exception) {
                return cfg
            }

            fun num(section: String, key: String, fallback: Double): Double =
                raw.optJSONObject(section)?.let { sec ->
                    if (!sec.has(key) || sec.isNull(key)) fallback else sec.optDouble(key, fallback)
                }?.takeUnless { it.isNaN() } ?: fallback

            fun integer(section: String, key: String, fallback: Int): Int =
                raw.optJSONObject(section)?.let { sec ->
                    if (!sec.has(key) || sec.isNull(key)) fallback else sec.optInt(key, fallback)
                } ?: fallback

            fun text(section: String, key: String, fallback: String): String {
                val sec = raw.optJSONObject(section) ?: return fallback
                if (!sec.has(key) || sec.isNull(key)) return fallback
                val value = sec.optString(key, "")
                return value.ifBlank { fallback }
            }

            cfg.windowTitle = text("界面", "窗口标题", cfg.windowTitle)
            cfg.chartDays = integer("界面", "首屏显示天数", cfg.chartDays)

            cfg.baseActivityFactor = num("代谢估算", "基础活动系数", cfg.baseActivityFactor)
            cfg.strengthMet = num("代谢估算", "力量训练MET", cfg.strengthMet)
            cfg.cardioMet = num("代谢估算", "有氧训练MET", cfg.cardioMet)
            cfg.secondsPerRep = integer("代谢估算", "每组动作秒数", cfg.secondsPerRep)
            cfg.restSeconds = integer("代谢估算", "组间休息秒数", cfg.restSeconds)

            cfg.fastLossPercentPerWeek = num("建议规则", "每周掉得太快阈值_百分比", cfg.fastLossPercentPerWeek)
            cfg.stallWeeks = integer("建议规则", "撞墙判定_周数", cfg.stallWeeks)
            cfg.cheatPerWeek = integer("建议规则", "每周放纵餐次数", cfg.cheatPerWeek)
            cfg.cheatKcalLowerBound = num("建议规则", "放纵餐热量_下限", cfg.cheatKcalLowerBound)

            cfg.aiEnabled = raw.bool("模型API", "启用", cfg.aiEnabled)
            cfg.aiBaseUrl = text("模型API", "接口地址", cfg.aiBaseUrl)
            cfg.aiModel = text("模型API", "模型名", cfg.aiModel)
            cfg.aiTimeout = integer("模型API", "超时秒数", cfg.aiTimeout)
            cfg.aiDailyLimit = integer("模型API", "每日调用上限", cfg.aiDailyLimit)
            cfg.aiUploadPolicy = text("模型API", "上传图片前", cfg.aiUploadPolicy)
            cfg.aiDeepThinking = raw.bool("模型API", "深度思考", cfg.aiDeepThinking)

            return cfg
        }
    }
}

/** config.json 里手写的 true/false、1/0、是/否、开/关 都认，与桌面版口径一致。 */
private fun JSONObject.bool(section: String, key: String, fallback: Boolean): Boolean {
    val sec = optJSONObject(section) ?: return fallback
    if (!sec.has(key) || sec.isNull(key)) return fallback
    val raw = sec.opt(key)
    if (raw is Boolean) return raw
    return when (raw?.toString()?.trim()?.lowercase()) {
        "true", "1", "yes", "是", "开", "on" -> true
        "false", "0", "no", "否", "关", "off" -> false
        else -> fallback
    }
}

/**
 * 把「模型API」这一段写回 config.json，其余字段原样保留。
 * 桌面版同样只回写这一段，密钥不写进配置（密钥单独存在 ai-key.txt）。
 */
fun saveAiSection(file: File, cfg: AppConfig) {
    val raw = try {
        if (file.exists()) JSONObject(file.readText(Charsets.UTF_8)) else JSONObject()
    } catch (_: Exception) {
        JSONObject()
    }

    try {
        val section = JSONObject()
        section.put("_说明", "只有「启用」为 true 才会联网。密钥不写在这里，写在同目录的 ai-key.txt。")
        section.put("启用", cfg.aiEnabled)
        section.put("接口地址", cfg.aiBaseUrl)
        section.put("模型名", cfg.aiModel)
        section.put("超时秒数", cfg.aiTimeout)
        section.put("每日调用上限", cfg.aiDailyLimit)
        section.put("上传图片前", cfg.aiUploadPolicy)
        section.put("深度思考", cfg.aiDeepThinking)
        raw.put("模型API", section)

        file.parentFile?.mkdirs()
        file.writeText(raw.toString(2), Charsets.UTF_8)
    } catch (_: Exception) {
        // 写配置失败不该打断使用，与桌面版一致：静默忽略
    }
}
