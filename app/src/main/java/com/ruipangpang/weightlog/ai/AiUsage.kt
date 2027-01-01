package com.ruipangpang.weightlog.ai

import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** 每日调用次数，写成一个很小的 JSON，防止程序出 bug 时把账单刷爆。 */
class AiUsage(val file: File, var dailyLimit: Int) {
    private fun load(): JSONObject = try {
        if (file.exists()) JSONObject(file.readText(Charsets.UTF_8)) else JSONObject()
    } catch (_: Exception) {
        JSONObject()
    }

    fun usedToday(today: LocalDate = LocalDate.now()): Int {
        val data = load()
        return if (data.optString("date", "") == today.toString()) data.optInt("count", 0) else 0
    }

    fun remaining(today: LocalDate = LocalDate.now()): Int =
        maxOf(0, dailyLimit - usedToday(today))

    /** 调用前先看额度，用完就别再发请求了。 */
    fun ensureAvailable(today: LocalDate = LocalDate.now()) {
        if (remaining(today) <= 0) {
            throw AiError("今天已经调用 $dailyLimit 次，明天再来，或者改 config.json 里的上限")
        }
    }

    /** 只在请求成功之后扣次数，失败不该占额度。 */
    fun charge(today: LocalDate = LocalDate.now()) {
        try {
            val data = JSONObject()
            data.put("date", today.toString())
            data.put("count", usedToday(today) + 1)
            file.parentFile?.mkdirs()
            file.writeText(data.toString(), Charsets.UTF_8)
        } catch (_: Exception) {
        }
    }
}
