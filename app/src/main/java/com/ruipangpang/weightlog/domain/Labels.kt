package com.ruipangpang.weightlog.domain

import com.ruipangpang.weightlog.data.Exercise
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max

/** 日期/数字/文案的小工具，口径与桌面版 main.py、app.js 保持一致。 */

fun parseDateOrNull(iso: String?): LocalDate? {
    if (iso.isNullOrBlank()) return null
    return try {
        LocalDate.parse(iso)
    } catch (_: DateTimeParseException) {
        null
    }
}

/** 按当前时间猜这一餐属于哪一顿，猜错了界面上的选择可以自己改。 */
fun mealTypeForNow(hour: Int = LocalTime.now().hour): String = when {
    hour < 10 -> "早餐"
    hour < 15 -> "午餐"
    hour < 21 -> "晚餐"
    else -> "加餐"
}

/** 每周第一天（周一）。Python weekday(): 周一=0；Java DayOfWeek: 周一=1。 */
fun weekStartOf(today: LocalDate): LocalDate = today.minusDays((today.dayOfWeek.value - 1).toLong())

/** Python 里 `if item.get("weightKg")` 的真值口径：null 和 0 都算没记。 */
fun Double?.isTruthyWeight(): Boolean = this != null && this != 0.0

/** 类似 Python 的 %g：整数不带小数点，小数最多 6 位有效数字。 */
fun formatG(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return value.toString()
    if (value == 0.0) return "0"
    val absValue = abs(value)
    if (absValue >= 1e-4 && absValue < 1e6) {
        val decimals = max(0, 6 - (floor(log10(absValue)).toInt() + 1))
        val text = BigDecimal(value.toString()).setScale(decimals, RoundingMode.HALF_EVEN)
            .stripTrailingZeros().toPlainString()
        return if (text == "-0") "0" else text
    }
    return String.format(java.util.Locale.US, "%g", value)
}

/**
 * Python 风格的定点格式化（`f"{x:.0f}"` / `f"{x:.1f}"`）：按二进制精确值做 round-half-even，
 * 和 Java String.format 的 HALF_UP 在 .5 边界上可能不同（例如 2074.5：Python 出 2074，Java 出 2075）。
 */
fun pyFixed(value: Double, decimals: Int): String =
    BigDecimal(value).setScale(decimals, RoundingMode.HALF_EVEN).toPlainString()

/** Python 风格的 `%+.1f`：非负数带加号。 */
fun pySignedFixed(value: Double, decimals: Int): String {
    val text = pyFixed(value, decimals)
    return if (value >= 0) "+$text" else text
}

/** Python round(x)（无小数位）的等价实现，返回 Long。 */
fun pyRound0(value: Double): Long =
    BigDecimal(value).setScale(0, RoundingMode.HALF_EVEN).toLong()

/** 把一条训练记录拼成界面上那行字。有氧带速度和坡度，力量带组次重量。 */
fun exerciseLabel(e: Exercise): String {
    val part = e.part
    val item = e.item
    if (part == "有氧" || e.minutes != 0) {
        val bits = mutableListOf("${e.minutes} 分钟")
        if (e.speed > 0) bits.add("${formatG(e.speed)} km/h")
        if (e.incline > 0) bits.add("坡度 ${formatG(e.incline)}%")
        return "$part $item " + bits.joinToString(" · ")
    }
    return "$part $item ${e.sets}×${e.reps} @ ${formatG(e.weight)}kg"
}

/** 训练记录列表里的日期："11月28日 周六"。 */
fun formatDay(iso: String): String {
    val date = parseDateOrNull(iso) ?: return iso
    val names = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    return "${date.monthValue}月${date.dayOfMonth}日 ${names[date.dayOfWeek.value - 1]}"
}

/** 图表横轴短日期："11/28"。 */
fun shortDate(iso: String): String {
    val date = parseDateOrNull(iso) ?: return iso
    return "${date.monthValue}/${date.dayOfMonth}"
}

/** 手机中文输入法常把 URL 的 : / . 自动转成 ：／、。，保存接口地址时统一归一化。 */
fun normalizeAiBaseUrl(raw: String): String {
    return raw.trim()
        .replace('：', ':')
        .replace('／', '/')
        .replace('、', '/')
        .replace('∖', '/')
        .replace("\\", "/")
        .replace('．', '.')
        .replace('。', '.')
        .replace(" ", "")
        .trimEnd('/')
}

/** 手机拼音输入法在模型名里可能插入分词符 ' 或全角连字符（如 deepseek－chat / mo'de'l），保存前清理。 */
fun normalizeAiModel(raw: String): String {
    return raw.trim()
        .replace('－', '-')
        .replace('—', '-')
        .replace('–', '-')
        .replace('‐', '-')
        .replace("'", "")
        .replace("’", "")
        .replace(" ", "")
}
