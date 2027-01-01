package com.ruipangpang.weightlog.domain

/**
 * 模型建议的护栏：命中危险词就丢；但「不要依赖减肥药」这类劝阻句要放行，看词前面有没有否定。
 * 与桌面版 ai.py 的 BANNED_ADVICE_WORDS / NEGATIONS / guard_advice 完全一致。
 */
object AiGuard {
    val BANNED_ADVICE_WORDS = listOf("泻药", "利尿剂", "催吐", "断食", "绝食", "减肥药", "抽脂", "药物")
    val NEGATIONS = listOf("不", "别", "勿", "避免", "无需", "禁止", "切忌")

    fun guardAdvice(text: String): Pair<Boolean, String> {
        for (word in BANNED_ADVICE_WORDS) {
            var start = 0
            while (true) {
                val index = text.indexOf(word, start)
                if (index < 0) break
                val prefix = text.substring(maxOf(0, index - 6), index)
                if (NEGATIONS.none { prefix.contains(it) }) {
                    return false to "模型提到了「$word」，这条建议被丢弃，改用本地规则"
                }
                start = index + word.length
            }
        }
        return true to ""
    }
}
