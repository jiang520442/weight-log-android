package com.ruipangpang.weightlog.core

import com.ruipangpang.weightlog.ai.Dish
import com.ruipangpang.weightlog.data.ExerciseDef
import com.ruipangpang.weightlog.data.Food
import com.ruipangpang.weightlog.domain.Advice
import org.json.JSONObject

/**
 * 界面一次渲染所需的全部状态，对应桌面版 get_state() 的返回值。
 * 名字/字段语义与桌面版保持一致，方便逐项对照。
 */
data class MealRow(
    val label: String,
    val mealType: String,
    val name: String,
    val kcal: Double,
)

data class ExerciseRow(
    val label: String,
    val part: String,
    val item: String,
    val sets: Int,
    val reps: Int,
    val weight: Double,
    val minutes: Int,
    val speed: Double,
    val incline: Double,
)

data class PhotoRow(
    val name: String,
    val thumb: String,
)

data class HistoryDay(
    val date: String,
    val parts: List<String>,
    val items: List<String>,
)

data class TrainingHistory(
    val days: List<HistoryDay>,
    val weekCount: Int,
    val rangeDays: Int,
)

data class Summary(
    val intake: Double,
    val tdee: Double,
    val deficit: Double?,
    val exerciseKcal: Double,
    val strengthMinutes: Double,
    val cardioMinutes: Double,
    val weekAvg: Double?,
    val deltaStart: Double?,
    val toTarget: Double?,
    val recordedDays: Int,
)

data class ChartData(
    val labels: List<String>,
    val values: List<Double>,
)

data class ProfileView(
    val age: Int,
    val heightCm: Double,
    val sex: String,
    val startWeightKg: Double,
    val targetWeightKg: Double?,
    val startDate: String?,
    val firstRun: Boolean,
)

data class AppState(
    val date: String,
    val weight: Double?,
    val cheat: Boolean,
    val meals: List<MealRow>,
    val exercises: List<ExerciseRow>,
    val photos: List<PhotoRow>,
    val exerciseLibrary: Map<String, List<ExerciseDef>>,
    val trainingHistory: TrainingHistory,
    val summary: Summary,
    val advice: List<Advice.Item>,
    val chart: ChartData,
    val foods: List<Food>,
    val profile: ProfileView,
    val message: String = "",
)

/** 模型设置/状态的返回（对应桌面版 ai_status、ai_save_settings、ai_test）。 */
data class AiStatus(
    val enabled: Boolean = false,
    val baseUrl: String = "",
    val model: String = "",
    val hasKey: Boolean = false,
    val keyHint: String = "",
    val dailyLimit: Int = 20,
    val usedToday: Int = 0,
    val uploadPolicy: String = "ask",
    val deepThinking: Boolean = false,
    val keyFile: String = "",
    val ok: Boolean = true,
    val message: String = "",
)

data class ImportedPhoto(
    val name: String,
    val thumb: String,
    val path: String,
)

data class ImportOutcome(
    val ok: Boolean,
    val message: String,
    val state: AppState?,
    val added: List<ImportedPhoto>,
)

data class PhotoPreview(
    val ok: Boolean,
    val message: String = "",
    val dataUrl: String = "",
)

data class AiRecognizeResult(
    val ok: Boolean,
    val message: String = "",
    val dishes: List<Dish> = emptyList(),
    val usedToday: Int = 0,
    val dailyLimit: Int = 0,
)

data class AiAdviceResult(
    val ok: Boolean,
    val message: String = "",
    val text: String = "",
    val localRules: List<JSONObject> = emptyList(),
    val usedToday: Int = 0,
    val dailyLimit: Int = 0,
)

data class AiReviewResult(
    val ok: Boolean,
    val message: String = "",
    val text: String = "",
    val usedToday: Int = 0,
    val dailyLimit: Int = 0,
)

/** 「锐胖胖」助手的一条回复：isLocal=true 表示由本地数据直接回答，未调用模型。 */
data class AiChatResult(
    val ok: Boolean,
    val text: String = "",
    val message: String = "",
    val isLocal: Boolean = false,
    val usedToday: Int = 0,
    val dailyLimit: Int = 0,
)

/** 用户从系统选图器拿到的照片：扩展名 + 打开输入流的方法（由 ViewModel 用 ContentResolver 构造）。 */
data class PhotoSource(
    val ext: String,
    val open: () -> java.io.InputStream,
)
