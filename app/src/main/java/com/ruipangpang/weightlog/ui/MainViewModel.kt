package com.ruipangpang.weightlog.ui

import android.app.Application
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ruipangpang.weightlog.ai.Dish
import com.ruipangpang.weightlog.core.AiStatus
import com.ruipangpang.weightlog.core.AppState
import com.ruipangpang.weightlog.core.ImportedPhoto
import com.ruipangpang.weightlog.core.PhotoSource
import com.ruipangpang.weightlog.core.WeightLogRepository
import com.ruipangpang.weightlog.domain.mealTypeForNow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate

data class DishDialogState(
    val previewThumb: String,
    val dishes: List<Dish>,
)

data class PendingUpload(
    val model: String,
    val photo: ImportedPhoto,
)

/** AI 结果框：success=true 是「AI 生成 · 仅供参考…」，false 是失败提示。 */
data class AiBox(
    val success: Boolean,
    val text: String,
)

enum class UploadChoice { Once, Always, Cancel }

enum class ChatRole { User, Assistant }

data class ChatMessage(
    val id: Long,
    val role: ChatRole,
    val text: String,
    val isLocal: Boolean = false,
    val note: String = "",
)

/**
 * 界面状态机：对应桌面版 web/app.js 里的交互逻辑（渲染 + 事件处理）。
 * 所有磁盘/网络操作都在 IO 线程执行，结果回到主线程更新 State。
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private var repo: WeightLogRepository? = null

    var currentDay by mutableStateOf(LocalDate.now().toString())
        private set

    /** 这一餐算哪一顿：按当前时间猜默认值，用户可以在饮食卡片里改。 */
    var mealType by mutableStateOf(mealTypeForNow())

    var app by mutableStateOf<AppState?>(null)
        private set
    var aiInfo by mutableStateOf<AiStatus?>(null)
        private set
    var statusText by mutableStateOf("")
        private set
    var loading by mutableStateOf(true)
        private set

    // 弹窗
    var profileDialog by mutableStateOf(false)
        private set
    var aiDialog by mutableStateOf(false)
        private set
    var aiTestResult by mutableStateOf("")
        private set
    var uploadConfirm by mutableStateOf<PendingUpload?>(null)
        private set
    var dishDialog by mutableStateOf<DishDialogState?>(null)
        private set
    var previewImage by mutableStateOf<String?>(null)
        private set

    // 建议区
    var aiAdviceBox by mutableStateOf<AiBox?>(null)
        private set
    var weeklyLines by mutableStateOf<List<String>?>(null)
        private set
    var weeklyAi by mutableStateOf<AiBox?>(null)
        private set
    var weeklyAiRunning by mutableStateOf(false)
        private set

    // 「锐胖胖」AI 助手悬浮窗
    var assistantVisible by mutableStateOf(false)
        private set
    val chatMessages = mutableStateListOf<ChatMessage>()
    var chatSending by mutableStateOf(false)
        private set
    var assistantUnread by mutableStateOf(0)
        private set
    private var chatSeq = 0L

    private var statusJob: Job? = null
    private var statusSeq = 0

    init {
        viewModelScope.launch {
            val initialDay = currentDay
            val loaded = withContext(Dispatchers.IO) {
                val r = WeightLogRepository(application)
                Triple(r, r.getState(initialDay), r.aiStatus())
            }
            repo = loaded.first
            app = loaded.second
            aiInfo = loaded.third
            loading = false
            if (loaded.second.profile.firstRun) profileDialog = true
        }
    }

    // ── 小工具 ──

    fun setStatus(text: String) {
        statusText = text
        statusJob?.cancel()
        if (text.isNotEmpty()) {
            val seq = ++statusSeq
            val holdMs = if (text.startsWith("模型") || text.contains("失败") || text.contains("没认出") || text.contains("连不上")) 4500L else 2800L
            statusJob = viewModelScope.launch {
                delay(holdMs)
                if (seq == statusSeq) statusText = ""
            }
        }
    }

    private fun applyState(next: AppState) {
        app = next
        if (next.message.isNotEmpty()) setStatus(next.message)
    }

    private fun runState(block: (WeightLogRepository) -> AppState) {
        val r = repo ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { block(r) } }
            result.onSuccess { applyState(it) }
                .onFailure { setStatus("操作失败：${it.message ?: it}") }
        }
    }

    // ── 读 / 日期 ──

    fun selectDay(day: String) {
        val r = repo ?: return
        if (day == currentDay && app != null) return
        currentDay = day
        viewModelScope.launch {
            val next = withContext(Dispatchers.IO) { runCatching { r.getState(day) }.getOrNull() } ?: return@launch
            applyState(next)
        }
    }

    // ── 写 ──

    fun saveWeight(value: Double) = runState { it.saveWeight(value, currentDay) }

    fun addFood(name: String, kcal: Double, mealType: String) =
        runState { it.addMeal(name, kcal, currentDay, mealType) }

    fun addCustom(name: String, kcal: Double, mealType: String) =
        runState { it.addMeal(name, kcal, currentDay, mealType) }

    fun updateMeal(index: Int, mealType: String, name: String, kcal: Double) =
        runState { it.updateMeal(index, name, kcal, mealType, currentDay) }

    fun deleteMeal(index: Int) = runState { it.deleteMeal(index, currentDay) }

    fun setCheat(flag: Boolean) = runState { it.setCheat(flag, currentDay) }

    fun addExercise(
        part: String,
        item: String,
        sets: Int,
        reps: Int,
        weight: Double,
        minutes: Int,
        speed: Double,
        incline: Double,
    ) = runState {
        it.addExercise(part, item, sets, reps, weight, minutes, speed, incline, currentDay)
    }

    fun updateExercise(
        index: Int,
        part: String,
        item: String,
        sets: Int,
        reps: Int,
        weight: Double,
        minutes: Int,
        speed: Double,
        incline: Double,
    ) = runState {
        it.updateExercise(index, part, item, sets, reps, weight, minutes, speed, incline, currentDay)
    }

    fun deleteExercise(index: Int) = runState { it.deleteExercise(index, currentDay) }

    // ── 基础数据 ──

    fun openProfile() {
        profileDialog = true
    }

    fun cancelProfile() {
        profileDialog = false
        runState { it.markOnboarded(currentDay) }
    }

    fun saveProfile(age: Int, heightCm: Double, sex: String, startWeight: Double, targetWeight: Double?) {
        profileDialog = false
        runState { it.saveProfile(age, heightCm, sex, startWeight, targetWeight, currentDay) }
    }

    // ── 模型 API 设置 ──

    fun openAi() {
        aiTestResult = ""
        val r = repo ?: return
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { r.aiStatus() }
            aiInfo = info
            aiDialog = true
        }
    }

    fun closeAi() {
        aiDialog = false
    }

    fun saveAiSettings(
        baseUrl: String,
        model: String,
        key: String?,
        enabled: Boolean,
        dailyLimit: Int,
        uploadPolicy: String,
        deepThinking: Boolean,
    ) {
        aiDialog = false
        val r = repo ?: return
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { r.aiSaveSettings(baseUrl, model, key, enabled, dailyLimit, uploadPolicy, deepThinking) }.getOrNull()
            }
            if (saved == null) {
                setStatus("保存失败")
                return@launch
            }
            aiInfo = saved
            setStatus(saved.message.ifBlank { "已保存" })
        }
    }

    /** 在 AI 设置或小窗快捷开关里切换深度思考，立即持久化到 config.json。 */
    fun setDeepThinking(enabled: Boolean) {
        val r = repo ?: return
        val current = aiInfo
        if (current != null) aiInfo = current.copy(deepThinking = enabled)
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching { r.aiSaveSettings(null, null, null, null, null, null, enabled) }.getOrNull()
            }
            if (saved != null) {
                aiInfo = saved
                setStatus(if (enabled) "已开启深度思考（建议/对话/周报生效）" else "已关闭深度思考")
            }
        }
    }

    fun testAi() {
        aiTestResult = "测试中…"
        val r = repo ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { r.aiTest() }
            aiTestResult = result.message
        }
    }

    // ── 照片 ──

    private fun resolveExt(resolver: ContentResolver, uri: Uri): String {
        val fromMime = when (resolver.getType(uri)) {
            "image/jpeg", "image/jpg" -> ".jpg"
            "image/png" -> ".png"
            "image/webp" -> ".webp"
            "image/gif" -> ".gif"
            else -> null
        }
        if (fromMime != null) return fromMime

        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val name = cursor.getString(0) ?: ""
                    val dot = name.lastIndexOf('.')
                    if (dot >= 0) {
                        val ext = name.substring(dot).lowercase()
                        if (ext in setOf(".jpg", ".jpeg", ".png", ".webp", ".gif")) return ext
                    }
                }
            }
        } catch (_: Exception) {
        }
        return ".jpg"
    }

    private fun buildSources(uris: List<Uri>): List<PhotoSource> {
        val resolver = getApplication<Application>().contentResolver
        return uris.map { uri ->
            PhotoSource(ext = resolveExt(resolver, uri)) {
                resolver.openInputStream(uri) ?: throw IOException("打不开这张图片")
            }
        }
    }

    fun pickPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val r = repo ?: return
        val day = currentDay
        viewModelScope.launch {
            val sources = withContext(Dispatchers.IO) { buildSources(uris) }
            val outcome = withContext(Dispatchers.IO) {
                runCatching { r.importPhotos(day, sources) }.getOrNull()
            }
            if (outcome == null) {
                setStatus("导入照片失败")
                return@launch
            }
            if (!outcome.ok) {
                setStatus(outcome.message)
                return@launch
            }
            outcome.state?.let { applyState(it) } ?: setStatus(outcome.message)

            val info = aiInfo ?: withContext(Dispatchers.IO) { r.aiStatus() }.also { aiInfo = it }
            if (!info.enabled || info.uploadPolicy == "never") return@launch

            val photo = outcome.added.lastOrNull() ?: return@launch
            if (info.uploadPolicy == "ask") {
                uploadConfirm = PendingUpload(info.model, photo)
            } else {
                recognize(photo)
            }
        }
    }

    fun uploadDecision(choice: UploadChoice) {
        val pending = uploadConfirm ?: return
        uploadConfirm = null
        when (choice) {
            UploadChoice.Cancel -> Unit
            UploadChoice.Once -> recognize(pending.photo)
            UploadChoice.Always -> {
                val r = repo ?: return
                viewModelScope.launch {
                    val info = aiInfo ?: withContext(Dispatchers.IO) { r.aiStatus() }
                    val saved = withContext(Dispatchers.IO) {
                        r.aiSaveSettings(info.baseUrl, info.model, null, true, info.dailyLimit, "always")
                    }
                    aiInfo = saved
                    recognize(pending.photo)
                }
            }
        }
    }

    private fun recognize(photo: ImportedPhoto) {
        val r = repo ?: return
        val day = currentDay
        viewModelScope.launch {
            setStatus("正在识别…")
            val result = withContext(Dispatchers.IO) {
                runCatching { r.aiRecognize(photo.path, day) }.getOrNull()
            }
            if (result == null) {
                setStatus("识别失败，请稍后再试")
                return@launch
            }
            if (!result.ok) {
                setStatus(result.message)
                return@launch
            }
            dishDialog = DishDialogState(photo.thumb, result.dishes)
            setStatus("认出 ${result.dishes.size} 样，今天已用 ${result.usedToday}/${result.dailyLimit} 次")
        }
    }

    fun addDishes(selected: List<Pair<Dish, Double>>, mealType: String) {
        dishDialog = null
        val r = repo ?: return
        val day = currentDay
        viewModelScope.launch {
            val outcome = withContext(Dispatchers.IO) {
                var last: AppState? = null
                var added = 0
                for ((dish, multiply) in selected) {
                    last = runCatching {
                        r.addMeal(dish.name, Math.round(dish.kcal * multiply).toDouble(), day, mealType)
                    }.getOrNull()
                    if (last != null) added += 1
                }
                added to last
            }
            val (added, last) = outcome
            if (last != null) app = last
            setStatus(if (added > 0) "已加入 $added 条" else "一条都没选")
        }
    }

    fun deletePhoto(name: String) = runState { it.deletePhoto(name, currentDay) }

    fun previewPhoto(name: String) {
        val r = repo ?: return
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) { r.photoPreview(name) }
            if (!preview.ok) {
                setStatus(preview.message)
                return@launch
            }
            previewImage = preview.dataUrl
        }
    }

    fun closePreview() {
        previewImage = null
    }

    fun closeDish() {
        dishDialog = null
    }

    // ── 建议 / 周报 ──

    fun requestAiAdvice() {
        val r = repo ?: return
        val day = currentDay
        viewModelScope.launch {
            val info = aiInfo ?: withContext(Dispatchers.IO) { r.aiStatus() }.also { aiInfo = it }
            if (!info.enabled) {
                setStatus("先在「AI 设置」里启用")
                return@launch
            }
            setStatus("正在生成…")
            val result = withContext(Dispatchers.IO) {
                runCatching { r.aiAdvice(day) }.getOrNull()
            }
            if (result == null) {
                aiAdviceBox = AiBox(false, "请求失败。上面的本地建议照旧可用。")
                return@launch
            }
            if (!result.ok) {
                aiAdviceBox = AiBox(false, "${result.message}。上面的本地建议照旧可用。")
                return@launch
            }
            aiAdviceBox = AiBox(true, result.text)
            setStatus("今天已用 ${result.usedToday}/${result.dailyLimit} 次")
        }
    }

    // ── 「锐胖胖」助手会话 ──

    fun openAssistant() {
        assistantVisible = true
        assistantUnread = 0
        if (chatMessages.isEmpty()) {
            val r = repo
            val day = currentDay
            viewModelScope.launch {
                val welcome = withContext(Dispatchers.IO) {
                    runCatching { r?.assistantWelcome(day) }.getOrNull()
                } ?: "嗨，我是锐胖胖，你的减脂小搭子～想聊体重、饮食还是训练？"
                chatMessages.add(ChatMessage(++chatSeq, ChatRole.Assistant, welcome, isLocal = true))
            }
        }
    }

    /** 收起：收回成悬浮球，保留本次对话记录。 */
    fun collapseAssistant() {
        assistantVisible = false
    }

    /** 关闭：结束本次会话并清空消息，下次打开重新开始。 */
    fun closeAssistant() {
        assistantVisible = false
        assistantUnread = 0
        chatMessages.clear()
        chatSending = false
    }

    fun sendChat(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || chatSending) return
        val r = repo ?: return
        val history = chatMessages
            .filter { it.role == ChatRole.User || it.text.isNotBlank() }
            .map { (if (it.role == ChatRole.User) "user" else "assistant") to it.text }
        chatMessages.add(ChatMessage(++chatSeq, ChatRole.User, text))
        chatSending = true
        val day = currentDay
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { r.aiChat(text, history, day) }.getOrNull()
            }
            chatSending = false
            if (result == null) {
                chatMessages.add(ChatMessage(++chatSeq, ChatRole.Assistant, "网络开小差了，稍后再问问我吧。本地建议可以在「我的」页查看。", isLocal = true))
            } else {
                val note = if (!result.ok && result.message.isNotEmpty()) "模型没连上（${result.message}），先用本地数据回答你" else ""
                chatMessages.add(
                    ChatMessage(++chatSeq, ChatRole.Assistant, result.text, isLocal = result.isLocal, note = note)
                )
                val info = aiInfo
                if (info != null && !result.isLocal) aiInfo = info.copy(usedToday = result.usedToday)
            }
            if (!assistantVisible) assistantUnread += 1
        }
    }

    fun requestWeekly() {
        val r = repo ?: return
        val day = currentDay
        viewModelScope.launch {
            val summary = withContext(Dispatchers.IO) { r.weeklySummary(day) }
            weeklyLines = summary.lines
            weeklyAi = null
            weeklyAiRunning = false
        }
    }

    fun requestAiWeekly() {
        if (weeklyAiRunning) return
        val r = repo ?: return
        val day = currentDay
        weeklyAiRunning = true
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { r.aiWeekly(day) }.getOrNull()
            }
            weeklyAiRunning = false
            if (result == null) {
                weeklyAi = AiBox(false, "AI 没生成出来：请求失败")
                return@launch
            }
            if (result.ok) {
                weeklyAi = AiBox(true, result.text)
                setStatus("今天已用 ${result.usedToday}/${result.dailyLimit} 次")
            } else {
                weeklyAi = AiBox(false, "AI 没生成出来：${result.message}")
            }
        }
    }
}
