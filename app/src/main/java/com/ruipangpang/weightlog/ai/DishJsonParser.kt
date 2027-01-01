package com.ruipangpang.weightlog.ai

import org.json.JSONArray
import org.json.JSONObject

/**
 * 拍照认菜的模型回复解析器（纯 JVM，不依赖 Android，可单测）。
 *
 * 处理真实模型常见的非理想输出：
 * - `<think>` 思考块（思考中可能包含 { 示例括号）；
 * - Markdown ```json 代码围栏、前后寒暄说明；
 * - 顶层 JSON 数组、不同外层键（dishes/foods/items/results/list/menu）、嵌套在 data 下的 dishes；
 * - 中文字段名（菜名/热量/份量）、字符串热量（"180 kcal"）、多余尾逗号；
 * - JSON 被 max_tokens 截断时，抢救其中已经完整闭合的菜品对象。
 */
internal object DishJsonParser {

    private val wrapperKeys = listOf("dishes", "foods", "items", "results", "list", "menu", "菜品列表", "菜品")
    private val nameKeys = listOf("name", "dish", "food", "菜名", "食物名", "名称")
    private val kcalKeys = listOf("kcal", "calories", "calorie", "热量", "热量kcal", "大卡")
    private val portionKeys = listOf("portion", "serving", "amount", "份量", "分量")

    /** 解析模型原始文本为菜品列表；失败时抛带原因信息的 AiError。 */
    fun parse(rawText: String): List<Dish> {
        val text = stripReasoning(rawText).trim()
        if (text.isEmpty()) {
            throw AiError("模型没按 JSON 回话（返回为空）")
        }

        val spans = balancedSpans(text)

        // 1) 优先按完整包装对象解析（按含 dishes 优先、内容较长的优先排序）
        val sortedSpans = spans.sortedWith(
            compareByDescending<String> { score(it) }.thenByDescending { it.length }
        )
        var sawValidEmptyWrapper = false
        for (span in sortedSpans) {
            val obj = parseJsonObject(span) ?: continue
            val array = findWrapperArray(obj) ?: continue
            val dishes = mapDishes(array)
            if (dishes.isNotEmpty()) return dishes
            sawValidEmptyWrapper = true
        }

        // 2) 顶层数组 [...]
        for (span in sortedSpans.filter { it.trim().startsWith("[") }) {
            val arr = parseJsonArray(span) ?: continue
            val dishes = mapDishes(arr)
            if (dishes.isNotEmpty()) return dishes
            sawValidEmptyWrapper = true
        }

        // 3) 截断抢救：把各个完整闭合的单个菜品对象收集起来（只要带有 name 字段就认）
        val salvaged = ArrayList<Dish>()
        for (span in sortedSpans) {
            val obj = parseJsonObject(span) ?: continue
            if (!hasAnyKey(obj, nameKeys)) continue
            val list = mapDishes(JSONArray().put(obj))
            for (d in list) {
                if (salvaged.none { it.name == d.name && it.kcal == d.kcal }) salvaged.add(d)
            }
            if (salvaged.size >= 6) break
        }
        if (salvaged.isNotEmpty()) return salvaged.take(6)

        if (sawValidEmptyWrapper) {
            throw AiError("没认出食物，换张更清楚的图，或者手动填")
        }

        val preview = rawText.trim().replace('\n', ' ').take(50)
        throw AiError("模型没按 JSON 回话（返回：$preview${if (rawText.trim().length > 50) "…" else ""}）")
    }

    private fun stripReasoning(raw: String): String {
        var s = raw
        s = s.replace(Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE), " ")
        s = s.replace(Regex("<thinking>[\\s\\S]*?</thinking>", RegexOption.IGNORE_CASE), " ")
        // 部分模型输出只闭合了 </think> 没写开头标签的情况：若仍存在孤立的 </think>，只保留其后内容
        val closeIdx = s.lastIndexOf("</think>", ignoreCase = true)
        if (closeIdx >= 0) s = s.substring(closeIdx + "</think>".length)
        return s
    }

    private fun score(span: String): Int {
        val t = span.trim()
        return when {
            t.startsWith("{") && ("\"dishes\"" in t || "\"foods\"" in t || "\"菜名\"" in t) -> 3
            t.startsWith("{") -> 2
            else -> 1
        }
    }

    /** 扫描出所有成对闭合的 {…} 与 […] 片段（忽略字符串内的括号与转义引号）。 */
    private fun balancedSpans(text: String): List<String> {
        val spans = ArrayList<String>()
        val stack = ArrayList<Int>()
        var inString = false
        var quote = '"'
        var escaped = false

        for (i in text.indices) {
            val c = text[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == quote -> inString = false
                }
                continue
            }
            when (c) {
                '"', '\'' -> if (stack.isNotEmpty()) {
                    inString = true
                    quote = c
                    escaped = false
                }
                '{', '[' -> stack.add(i)
                '}', ']' -> {
                    if (stack.isNotEmpty()) {
                        val openIdx = stack.removeAt(stack.lastIndex)
                        val open = text[openIdx]
                        val ok = (open == '{' && c == '}') || (open == '[' && c == ']')
                        if (ok) {
                            spans.add(text.substring(openIdx, i + 1))
                        } else {
                            stack.clear()
                        }
                    }
                }
            }
        }
        return spans
    }

    private fun parseJsonObject(span: String): JSONObject? {
        if (!span.trim().startsWith("{")) return null
        try {
            return JSONObject(span.trim())
        } catch (_: Exception) {
            val cleaned = removeTrailingCommas(span.trim())
            try {
                return JSONObject(cleaned)
            } catch (_: Exception) {
                return null
            }
        }
    }

    private fun parseJsonArray(span: String): JSONArray? {
        if (!span.trim().startsWith("[")) return null
        try {
            return JSONArray(span.trim())
        } catch (_: Exception) {
            val cleaned = removeTrailingCommas(span.trim())
            try {
                return JSONArray(cleaned)
            } catch (_: Exception) {
                return null
            }
        }
    }

    private fun removeTrailingCommas(s: String): String =
        s.replace(Regex(",\\s*([}\\]])"), "$1")

    private fun findWrapperArray(obj: JSONObject): JSONArray? {
        for (k in wrapperKeys) {
            if (obj.has(k)) {
                when (val v = obj.opt(k)) {
                    is JSONArray -> return v
                    is String -> parseJsonArray(v)?.let { return it } // 数组被二次编码成字符串
                    is JSONObject -> {
                        // 只允许嵌套包装层（比如 {"dishes":{"list":[...]}}），不把它当单个菜品
                        findWrapperArray(v)?.let { return it }
                    }
                }
            }
        }
        obj.optJSONObject("data")?.let { inner -> findWrapperArray(inner)?.let { return it } }
        return null
    }

    private fun hasAnyKey(obj: JSONObject, keys: List<String>): Boolean = keys.any { obj.has(it) }

    private fun mapDishes(array: JSONArray): List<Dish> {
        val out = ArrayList<Dish>()
        for (i in 0 until minOf(array.length(), 6)) {
            val obj = array.optJSONObject(i) ?: continue
            val name = firstString(obj, nameKeys).trim()
            if (name.isEmpty()) continue
            val kcal = readKcal(obj)
            val portion = firstString(obj, portionKeys).trim()
            out.add(Dish(name = name, kcal = kcal, portion = portion))
        }
        return out
    }

    private fun firstString(obj: JSONObject, keys: List<String>): String {
        for (k in keys) {
            if (!obj.has(k)) continue
            val raw = obj.opt(k)
            if (raw == null || raw == JSONObject.NULL || raw is JSONArray || raw is JSONObject) continue
            val s = raw.toString().trim()
            if (s.isNotEmpty()) return s
        }
        return ""
    }

    private fun readKcal(obj: JSONObject): Int {
        for (k in kcalKeys) {
            if (!obj.has(k)) continue
            when (val v = obj.opt(k)) {
                is Number -> return v.toDouble().roundClamped()
                is String -> {
                    val match = Regex("-?\\d+(?:\\.\\d+)?").find(v)
                    match?.let { m ->
                        m.value.toDoubleOrNull()?.let { return it.roundClamped() }
                    }
                }
            }
        }
        return 0
    }

    private fun Double.roundClamped(): Int =
        if (isNaN() || isInfinite()) 0 else Math.round(this).toInt().coerceIn(0, 3000)
}
