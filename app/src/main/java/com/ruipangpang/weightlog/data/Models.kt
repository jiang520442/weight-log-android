package com.ruipangpang.weightlog.data

import java.time.LocalDate

/**
 * 存档模型：与桌面版 weightlog.json 一一对应，字段名也保持英文原名，
 * 这样两边的存档 JSON 可以直接互拷（字段含义完全相同）。
 */

data class Profile(
    var startWeightKg: Double = 0.0,
    var startDate: String = LocalDate.now().toString(),
    var targetWeightKg: Double? = null,
    var age: Int = 30,
    var heightCm: Double = 170.0,
    var sex: String = "男",
    var onboarded: Boolean = false,
)

data class Meal(
    var mealType: String,
    var name: String,
    var kcal: Double,
)

data class Exercise(
    var part: String = "",
    var item: String = "",
    var sets: Int = 0,
    var reps: Int = 0,
    var weight: Double = 0.0,
    var minutes: Int = 0,
    var speed: Double = 0.0,
    var incline: Double = 0.0,
)

data class DayRecord(
    var date: String,
    var weightKg: Double? = null,
    var isCheatDay: Boolean = false,
    val meals: MutableList<Meal> = mutableListOf(),
    val exercises: MutableList<Exercise> = mutableListOf(),
    val photos: MutableList<String> = mutableListOf(),
)

data class AppData(
    var version: Int = 1,
    var profile: Profile = Profile(),
    val days: MutableList<DayRecord> = mutableListOf(),
)

/** 食物库一条。 */
data class Food(
    val name: String,
    val portion: String,
    val kcal: Double,
    val category: String = "",
)

/** 动作库一条。type = strength / cardio；met 缺失时按 config 的兜底值算；metrics 为空时按类型给默认。 */
data class ExerciseDef(
    val name: String,
    val type: String = "strength",
    val met: Double? = null,
    val acsm: String? = null,
    val metrics: List<String>? = null,
) {
    fun metricsOrDefault(isCardio: Boolean? = null): List<String> {
        metrics?.let { return it }
        val cardio = isCardio ?: (type == "cardio")
        return if (cardio) listOf("minutes", "speed", "incline") else emptyList()
    }
}
