package com.ruipangpang.weightlog.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.util.Base64
import com.ruipangpang.weightlog.ai.AiClient
import com.ruipangpang.weightlog.ai.AiError
import com.ruipangpang.weightlog.ai.AiUsage
import com.ruipangpang.weightlog.data.AppConfig
import com.ruipangpang.weightlog.data.AppData
import com.ruipangpang.weightlog.data.AppFiles
import com.ruipangpang.weightlog.data.DayRecord
import com.ruipangpang.weightlog.data.Exercise
import com.ruipangpang.weightlog.data.ExerciseDef
import com.ruipangpang.weightlog.data.Food
import com.ruipangpang.weightlog.data.JsonStore
import com.ruipangpang.weightlog.data.Meal
import com.ruipangpang.weightlog.data.saveAiSection
import com.ruipangpang.weightlog.domain.Advice
import com.ruipangpang.weightlog.domain.AssistantBrain
import com.ruipangpang.weightlog.domain.AssistantSnapshot
import com.ruipangpang.weightlog.domain.Calorie
import com.ruipangpang.weightlog.domain.AiGuard
import com.ruipangpang.weightlog.domain.Weekly
import com.ruipangpang.weightlog.domain.WeeklySummary
import com.ruipangpang.weightlog.domain.exerciseLabel
import com.ruipangpang.weightlog.domain.isTruthyWeight
import com.ruipangpang.weightlog.domain.mealTypeForNow
import com.ruipangpang.weightlog.domain.parseDateOrNull
import com.ruipangpang.weightlog.domain.normalizeAiBaseUrl
import com.ruipangpang.weightlog.domain.normalizeAiModel
import com.ruipangpang.weightlog.domain.pyFixed
import com.ruipangpang.weightlog.domain.pyRound0
import com.ruipangpang.weightlog.domain.weekStartOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 仓库门面：与桌面版 app/main.py 里的 Api 一一对应。
 * 所有方法都是同步阻塞的（文件读写在本地，AI 调用是阻塞 HTTP），
 * 由 ViewModel 放到 Dispatchers.IO 上调用，不阻塞界面线程。
 */
class WeightLogRepository(context: Context) {

    private val files = AppFiles(context.applicationContext)
    val dataDir: File = files.dataDir
    private val photosDir: File = files.photosDir
    private val configFile: File = files.configFile
    private val keyFile: File = files.keyFile
    private val store = JsonStore(dataDir)

    var config: AppConfig = AppConfig.load(configFile)
        private set

    private var data: AppData = store.load()
    private val foods: List<Food> = files.loadFoods()
    private val library: Map<String, List<ExerciseDef>> = files.loadExerciseLibrary()

    // 按动作名查 MET / ACSM 口径，算热量时用（同名后出现的覆盖先出现的，与桌面版字典推导一致）
    private val libraryIndex: Map<String, ExerciseDef> = LinkedHashMap<String, ExerciseDef>().apply {
        library.values.forEach { list -> list.forEach { put(it.name, it) } }
    }
    private val usage = AiUsage(File(dataDir, "ai-usage.json"), config.aiDailyLimit)
    private val thumbCache = HashMap<String, Pair<Long, String>>()

    // ── 读 ──

    @Synchronized
    fun getState(day: String? = null): AppState {
        val today = LocalDate.now()
        val date = day ?: today.toString()
        // 只是看一眼某个日期，不该往存档里塞空记录
        val record = JsonStore.findDay(data, date) ?: DayRecord(date = date)

        val weight = Calorie.currentWeight(data, today)
        val breakdown = Calorie.exerciseBreakdown(record, weight, config, libraryIndex)
        val tdeeValue = Calorie.tdee(data, record, config, weight, libraryIndex)
        val intakeValue = Calorie.intake(record)
        val gap = Calorie.deficit(tdeeValue, intakeValue)

        val profile = data.profile
        val start = profile.startWeightKg
        val target = profile.targetWeightKg
        val chartRows = Calorie.recentWeights(data, config.chartDays, today)

        return AppState(
            date = date,
            weight = record.weightKg,
            cheat = record.isCheatDay,
            meals = record.meals.map { m ->
                MealRow(
                    label = "${m.mealType} ${m.name}",
                    mealType = m.mealType,
                    name = m.name,
                    kcal = m.kcal,
                )
            },
            exercises = record.exercises.map { e ->
                ExerciseRow(
                    label = exerciseLabel(e),
                    part = e.part,
                    item = e.item,
                    sets = e.sets,
                    reps = e.reps,
                    weight = e.weight,
                    minutes = e.minutes,
                    speed = e.speed,
                    incline = e.incline,
                )
            },
            photos = record.photos.mapNotNull { name ->
                val file = File(photosDir, name)
                if (file.exists()) PhotoRow(name, thumb(file)) else null
            },
            exerciseLibrary = library,
            trainingHistory = trainingHistory(14, today),
            summary = Summary(
                intake = intakeValue,
                tdee = tdeeValue,
                deficit = if (intakeValue > 0) gap else null,
                exerciseKcal = breakdown.kcal,
                strengthMinutes = breakdown.strengthMinutes,
                cardioMinutes = breakdown.cardioMinutes,
                weekAvg = Calorie.averageWeight(data, 7, today),
                deltaStart = if (start > 0) weight - start else null,
                toTarget = if (target != null && target != 0.0) weight - target else null,
                recordedDays = data.days.count { it.weightKg.isTruthyWeight() },
            ),
            advice = Advice.build(data, record, config, libraryIndex, today),
            chart = ChartData(
                labels = chartRows.map { it.first },
                values = chartRows.map { it.second },
            ),
            foods = foods,
            profile = ProfileView(
                age = profile.age,
                heightCm = profile.heightCm,
                sex = profile.sex,
                startWeightKg = start,
                targetWeightKg = target,
                startDate = profile.startDate,
                firstRun = !(profile.onboarded || start > 0),
            ),
            message = "",
        )
    }

    /** 最近 N 天练过的日子，按日期倒序，用于界面上回看训练量。 */
    private fun trainingHistory(days: Int, today: LocalDate): TrainingHistory {
        val start = today.minusDays((days - 1).toLong()).toString()
        val weekStart = weekStartOf(today).toString()

        val rows = ArrayList<HistoryDay>()
        var weekCount = 0

        for (item in data.days.sortedByDescending { it.date }) {
            val day = item.date
            if (day < start) continue
            if (item.exercises.isEmpty()) continue
            if (day >= weekStart) weekCount += 1

            rows.add(
                HistoryDay(
                    date = day,
                    parts = item.exercises.map { it.part }.filter { it.isNotBlank() }.toSortedSet().toList(),
                    items = item.exercises.map { exerciseLabel(it) },
                )
            )
        }
        return TrainingHistory(days = rows, weekCount = weekCount, rangeDays = days)
    }

    // ── 写 ──

    @Synchronized
    fun saveWeight(weight: Double, day: String? = null): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        record.weightKg = round1(weight)

        // 第一次记录当作起点，之后可在「基础数据」里改
        if (data.profile.startWeightKg <= 0) {
            data.profile.startWeightKg = record.weightKg!!
            data.profile.startDate = date
        }
        return persist(date, "已保存 $date 的体重")
    }

    @Synchronized
    fun addMeal(name: String, kcal: Double, day: String? = null, mealType: String? = null): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        record.meals.add(
            Meal(
                mealType = mealType?.takeIf { it.isNotBlank() } ?: mealTypeForNow(),
                name = name.ifBlank { "手填食物" },
                kcal = Math.round(kcal).toDouble(),
            )
        )
        return persist(date, "已记 $name ${fmt0(kcal)} kcal")
    }

    @Synchronized
    fun updateMeal(
        index: Int,
        name: String,
        kcal: Double,
        mealType: String? = null,
        day: String? = null,
    ): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        val meals = record.meals
        if (index !in meals.indices) return persist(date, "这条已经不在列表里了，刷新看看")

        val current = meals[index]
        current.mealType = mealType?.takeIf { it.isNotBlank() }
            ?: current.mealType.ifBlank { mealTypeForNow() }
        current.name = name.ifBlank { "手填食物" }
        current.kcal = Math.round(kcal).toDouble()
        return persist(date, "已改好这一条")
    }

    @Synchronized
    fun updateExercise(
        index: Int,
        part: String,
        item: String,
        sets: Int = 0,
        reps: Int = 0,
        weight: Double = 0.0,
        minutes: Int = 0,
        speed: Double = 0.0,
        incline: Double = 0.0,
        day: String? = null,
    ): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        val rows = record.exercises
        if (index !in rows.indices) return persist(date, "这条已经不在列表里了，刷新看看")

        val isCardio = part == "有氧"
        val row = rows[index]
        row.part = part
        row.item = item.ifBlank { "未命名" }
        row.sets = if (isCardio) 0 else sets
        row.reps = if (isCardio) 0 else reps
        row.weight = if (isCardio) 0.0 else weight
        row.minutes = if (isCardio) minutes else 0
        row.speed = if (isCardio) speed else 0.0
        row.incline = if (isCardio) incline else 0.0
        return persist(date, "已改好这一条")
    }

    @Synchronized
    fun deleteMeal(index: Int, day: String? = null): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        if (index in record.meals.indices) record.meals.removeAt(index)
        return persist(date, "已删掉一条饮食记录")
    }

    @Synchronized
    fun addExercise(
        part: String,
        item: String,
        sets: Int = 0,
        reps: Int = 0,
        weight: Double = 0.0,
        minutes: Int = 0,
        speed: Double = 0.0,
        incline: Double = 0.0,
        day: String? = null,
    ): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        val isCardio = part == "有氧"
        record.exercises.add(
            Exercise(
                part = part,
                item = item.ifBlank { "未命名" },
                sets = if (isCardio) 0 else sets,
                reps = if (isCardio) 0 else reps,
                weight = if (isCardio) 0.0 else weight,
                minutes = if (isCardio) minutes else 0,
                speed = if (isCardio) speed else 0.0,
                incline = if (isCardio) incline else 0.0,
            )
        )
        return persist(date, "已记 $part·$item")
    }

    @Synchronized
    fun deleteExercise(index: Int, day: String? = null): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        if (index in record.exercises.indices) record.exercises.removeAt(index)
        return persist(date, "已删掉一条训练记录")
    }

    @Synchronized
    fun setCheat(flag: Boolean, day: String? = null): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        record.isCheatDay = flag
        return persist(date, if (flag) "今天标记为放纵餐" else "已取消放纵餐标记")
    }

    @Synchronized
    fun saveProfile(
        age: Int,
        heightCm: Double,
        sex: String,
        startWeight: Double,
        targetWeight: Double? = null,
        day: String? = null,
    ): AppState {
        val profile = data.profile
        profile.age = age
        profile.heightCm = heightCm
        profile.sex = if (sex == "女") "女" else "男"
        profile.startWeightKg = startWeight
        profile.targetWeightKg = if (targetWeight != null && targetWeight != 0.0) targetWeight else null
        profile.onboarded = true
        if (profile.startDate.isBlank()) profile.startDate = LocalDate.now().toString()
        return persist(day ?: LocalDate.now().toString(), "基础数据已更新")
    }

    /** 向导被取消也记一笔，免得每次启动都弹；想改随时点顶栏「基础数据」。 */
    @Synchronized
    fun markOnboarded(day: String? = null): AppState {
        data.profile.onboarded = true
        return persist(day ?: LocalDate.now().toString(), "")
    }

    // ── 模型 API ──

    fun apiKey(): String {
        return try {
            if (keyFile.exists()) keyFile.readText(Charsets.UTF_8).trim() else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun client(): AiClient {
        if (!config.aiEnabled) throw AiError("还没启用模型 API，点顶栏「AI 设置」勾上启用")
        val key = apiKey()
        if (key.isEmpty()) throw AiError("还没填密钥，点顶栏「AI 设置」填一行")
        return AiClient(config.aiBaseUrl, config.aiModel, key, config.aiTimeout)
    }

    @Synchronized
    fun aiStatus(): AiStatus {
        val key = apiKey()
        return AiStatus(
            enabled = config.aiEnabled,
            baseUrl = config.aiBaseUrl,
            model = config.aiModel,
            hasKey = key.isNotEmpty(),
            keyHint = if (key.length > 12) "${key.take(5)}…${key.takeLast(4)}" else "",
            dailyLimit = config.aiDailyLimit,
            usedToday = usage.usedToday(),
            uploadPolicy = config.aiUploadPolicy,
            deepThinking = config.aiDeepThinking,
            keyFile = keyFile.absolutePath,
        )
    }

    @Synchronized
    fun aiSaveSettings(
        baseUrl: String?,
        model: String?,
        key: String? = null,
        enabled: Boolean? = null,
        dailyLimit: Int? = null,
        uploadPolicy: String? = null,
        deepThinking: Boolean? = null,
    ): AiStatus {
        val cleanBase = baseUrl?.let { normalizeAiBaseUrl(it) }
        if (!cleanBase.isNullOrBlank()) config.aiBaseUrl = cleanBase
        val cleanModel = model?.let { normalizeAiModel(it) }
        if (!cleanModel.isNullOrBlank()) config.aiModel = cleanModel
        if (enabled != null) config.aiEnabled = enabled
        if (dailyLimit != null && dailyLimit != 0) {
            config.aiDailyLimit = dailyLimit
            usage.dailyLimit = dailyLimit
        }
        if (uploadPolicy != null && uploadPolicy in setOf("ask", "always", "never")) {
            config.aiUploadPolicy = uploadPolicy
        }
        if (deepThinking != null) config.aiDeepThinking = deepThinking

        if (!key.isNullOrBlank()) {
            try {
                keyFile.writeText(key.trim(), Charsets.UTF_8)
            } catch (e: Exception) {
                return aiStatus().copy(ok = false, message = "密钥写入失败：${e.message ?: e}")
            }
        }

        saveAiSection(configFile, config)
        return aiStatus().copy(ok = true, message = "已保存")
    }

    @Synchronized
    fun aiTest(): AiStatus {
        return try {
            val c = client()
            usage.ensureAvailable()
            val reply = c.ping()
            usage.charge()
            aiStatus().copy(ok = true, message = "连通了，模型回：${reply.take(20)}")
        } catch (e: AiError) {
            aiStatus().copy(ok = false, message = e.message ?: "")
        }
    }

    @Synchronized
    fun importPhotos(day: String?, sources: List<PhotoSource>): ImportOutcome {
        val date = day ?: LocalDate.now().toString()
        photosDir.mkdirs()
        val record = JsonStore.getDay(data, date)
        val added = ArrayList<ImportedPhoto>()

        for (source in sources) {
            if (added.size >= 30) break
            val ext = source.ext.lowercase().let { if (it.startsWith(".")) it else ".$it" }
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val target = File(photosDir, "$stamp-${added.size}$ext")
            try {
                source.open().use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            } catch (_: Exception) {
                try {
                    if (target.exists()) target.delete()
                } catch (_: Exception) {
                }
                continue
            }
            record.photos.add(target.name)
            added.add(ImportedPhoto(target.name, thumb(target), target.absolutePath))
        }

        if (added.isEmpty()) {
            return ImportOutcome(ok = false, message = "没有导入成功的照片", state = null, added = emptyList())
        }

        val pruned = prunePhotos(15)
        store.save(data)

        val base = getState(date)
        val message = "已导入 ${added.size} 张" + if (pruned > 0) "，清掉 $pruned 张旧图" else ""
        return ImportOutcome(ok = true, message = message, state = base.copy(message = message), added = added)
    }

    /** 缩略图转成 data URL，按「路径 + 修改时间 + 尺寸」缓存。 */
    private fun thumb(file: File, size: Int = 96): String {
        if (!file.exists()) return ""
        val mtime = file.lastModified()
        val key = "${file.absolutePath}|$size"
        thumbCache[key]?.let { (stamp, dataUrl) ->
            if (stamp == mtime) return dataUrl
        }

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return ""

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= size && bounds.outHeight / (sample * 2) >= size) {
                sample *= 2
            }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply {
                inSampleSize = sample
            }) ?: return ""

            val maxSide = max(decoded.width, decoded.height)
            val scaled = if (maxSide > size) {
                val scale = size.toFloat() / maxSide
                val targetW = max(1, (decoded.width * scale).roundToInt())
                val targetH = max(1, (decoded.height * scale).roundToInt())
                Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            } else {
                decoded
            }

            // 统一铺白底再压 JPEG，与桌面版转 RGB 后保存 JPEG 的效果一致
            val rgb = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(rgb)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(scaled, 0f, 0f, null)

            val buffer = ByteArrayOutputStream()
            rgb.compress(Bitmap.CompressFormat.JPEG, 70, buffer)
            val dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(buffer.toByteArray(), Base64.NO_WRAP)

            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            rgb.recycle()

            thumbCache[key] = mtime to dataUrl
            dataUrl
        } catch (_: Exception) {
            ""
        }
    }

    /** 看大图用，按 720 长边生成一次性的 data URL。 */
    @Synchronized
    fun photoPreview(name: String): PhotoPreview {
        val path = File(photosDir, name)
        if (!path.exists()) return PhotoPreview(ok = false, message = "照片已经不在了")
        return PhotoPreview(ok = true, dataUrl = thumb(path, 720))
    }

    /** 只留最近 keep 张；顺带把记录里指向已删文件的引用清掉。 */
    private fun prunePhotos(keep: Int): Int {
        if (!photosDir.exists()) return 0
        val exts = setOf(".jpg", ".jpeg", ".png", ".webp", ".gif")
        val files = photosDir.listFiles()
            ?.filter { it.isFile && it.extension.lowercase().let { e -> ".$e" in exts } }
            ?.sortedByDescending { it.name }
            ?: return 0

        var removed = 0
        for (old in files.drop(keep)) {
            try {
                if (old.delete()) removed += 1
            } catch (_: Exception) {
            }
        }

        for (day in data.days) {
            if (day.photos.isNotEmpty()) {
                day.photos.retainAll { File(photosDir, it).exists() }
            }
        }
        return removed
    }

    @Synchronized
    fun deletePhoto(name: String, day: String? = null): AppState {
        val date = day ?: LocalDate.now().toString()
        val record = JsonStore.getDay(data, date)
        record.photos.removeAll { it == name }
        try {
            File(photosDir, name).delete()
        } catch (_: Exception) {
        }
        return persist(date, "已删掉这张照片")
    }

    @Synchronized
    @Suppress("UNUSED_PARAMETER")
    fun aiRecognize(path: String, day: String? = null): AiRecognizeResult {
        return try {
            val c = client()
            usage.ensureAvailable()
            val dishes = c.recognize(File(path))
            usage.charge()
            AiRecognizeResult(
                ok = true,
                dishes = dishes,
                usedToday = usage.usedToday(),
                dailyLimit = config.aiDailyLimit,
            )
        } catch (e: AiError) {
            AiRecognizeResult(
                ok = false,
                message = e.message ?: "",
                usedToday = usage.usedToday(),
                dailyLimit = config.aiDailyLimit,
            )
        }
    }

    private fun factsForAdvice(record: DayRecord, today: LocalDate): JSONObject {
        val weight = Calorie.currentWeight(data, today)
        val breakdown = Calorie.exerciseBreakdown(record, weight, config, libraryIndex)
        val tdeeValue = Calorie.tdee(data, record, config, weight, libraryIndex)
        val intakeValue = Calorie.intake(record)

        val weekStart = weekStartOf(today)
        val cheatCount = data.days.count { it.isCheatDay && it.date >= weekStart.toString() }

        val todayObj = JSONObject()
        todayObj.put("摄入kcal", pyRound0(intakeValue))
        todayObj.put("消耗kcal估算", pyRound0(tdeeValue))
        todayObj.put("其中运动kcal", pyRound0(breakdown.kcal))
        todayObj.put("缺口kcal", if (intakeValue > 0) pyRound0(tdeeValue - intakeValue) else JSONObject.NULL)
        todayObj.put("力量分钟", pyRound0(breakdown.strengthMinutes))
        todayObj.put("有氧分钟", pyRound0(breakdown.cardioMinutes))
        todayObj.put("是否放纵餐", record.isCheatDay)

        val recentAvg = Calorie.averageWeight(data, 7, today)?.let { round1(it) }?.takeIf { it != 0.0 }
        val prevAvg = Calorie.averageWeight(data, 7, today.minusDays(7))?.let { round1(it) }?.takeIf { it != 0.0 }

        val weightObj = JSONObject()
        weightObj.put("最近7日均值", recentAvg ?: JSONObject.NULL)
        weightObj.put("前7日均值", prevAvg ?: JSONObject.NULL)
        weightObj.put("起始", data.profile.startWeightKg)
        weightObj.put("目标", data.profile.targetWeightKg ?: JSONObject.NULL)

        val facts = JSONObject()
        facts.put("今日", todayObj)
        facts.put("体重kg", weightObj)
        facts.put("本周放纵餐次数", cheatCount)
        facts.put("有体重记录的天数", data.days.count { it.weightKg.isTruthyWeight() })
        return facts
    }

    @Synchronized
    fun aiAdvice(day: String? = null): AiAdviceResult {
        val today = LocalDate.now()
        val date = day ?: today.toString()
        val record = JsonStore.getDay(data, date)

        val localAdvice = Advice.build(data, record, config, libraryIndex, today)
        val localRules = localAdvice.map { JSONObject().put("结论", it.title).put("依据", it.basis) }
        val localRulesArray = JSONArray().apply { localRules.forEach { put(it) } }
        val facts = factsForAdvice(record, today)

        return try {
            val c = client()
            usage.ensureAvailable()
            val text = c.advice(facts, localRulesArray, deepThinking = config.aiDeepThinking)
            usage.charge()

            val (allowed, reason) = AiGuard.guardAdvice(text)
            if (!allowed) {
                AiAdviceResult(
                    ok = false,
                    message = reason,
                    localRules = localRules,
                    usedToday = usage.usedToday(),
                    dailyLimit = config.aiDailyLimit,
                )
            } else {
                AiAdviceResult(
                    ok = true,
                    text = text,
                    usedToday = usage.usedToday(),
                    dailyLimit = config.aiDailyLimit,
                )
            }
        } catch (e: AiError) {
            AiAdviceResult(
                ok = false,
                message = e.message ?: "",
                localRules = localRules,
                usedToday = usage.usedToday(),
                dailyLimit = config.aiDailyLimit,
            )
        }
    }

    /** 本周小结：纯本地算，不联网。 */
    @Synchronized
    fun weeklySummary(day: String? = null): WeeklySummary {
        val target = parseDateOrNull(day) ?: LocalDate.now()
        return Weekly.build(data, config, target, libraryIndex)
    }

    /** 把本周小结的结论交给模型点评一句。 */
    @Synchronized
    fun aiWeekly(day: String? = null): AiReviewResult {
        val target = parseDateOrNull(day) ?: LocalDate.now()
        val summary = Weekly.build(data, config, target, libraryIndex)
        val rulesArray = JSONArray().apply {
            summary.lines.forEach { line -> put(JSONObject().put("小结", line)) }
        }

        return try {
            val c = client()
            usage.ensureAvailable()
            val text = c.advice(summary.facts, rulesArray, deepThinking = config.aiDeepThinking)
            usage.charge()

            val (allowed, reason) = AiGuard.guardAdvice(text)
            if (!allowed) {
                AiReviewResult(
                    ok = false,
                    message = reason,
                    usedToday = usage.usedToday(),
                    dailyLimit = config.aiDailyLimit,
                )
            } else {
                AiReviewResult(
                    ok = true,
                    text = text,
                    usedToday = usage.usedToday(),
                    dailyLimit = config.aiDailyLimit,
                )
            }
        } catch (e: AiError) {
            AiReviewResult(
                ok = false,
                message = e.message ?: "",
                usedToday = usage.usedToday(),
                dailyLimit = config.aiDailyLimit,
            )
        }
    }

    // ── 「锐胖胖」AI 助手 ──

    private fun assistantSnapshot(date: String): AssistantSnapshot {
        val today = parseDateOrNull(date) ?: LocalDate.now()
        val record = JsonStore.getDay(data, date)
        val weight = Calorie.currentWeight(data, today)
        val breakdown = Calorie.exerciseBreakdown(record, weight, config, libraryIndex)
        val tdeeValue = Calorie.tdee(data, record, config, weight, libraryIndex)
        val intakeValue = Calorie.intake(record)
        val weekStart = weekStartOf(today)
        val weekWorkout = data.days.count { d ->
            val dt = parseDateOrNull(d.date)
            dt != null && !dt.isBefore(weekStart) && !dt.isAfter(today) && d.exercises.isNotEmpty()
        }
        val localAdvice = Advice.build(data, record, config, libraryIndex, today)
        return AssistantSnapshot(
            date = date,
            weightKg = record.weightKg.takeIf { it.isTruthyWeight() },
            weekAvgKg = Calorie.averageWeight(data, 7, today),
            startWeightKg = data.profile.startWeightKg,
            targetWeightKg = data.profile.targetWeightKg,
            intakeKcal = intakeValue,
            tdeeKcal = tdeeValue,
            deficitKcal = if (intakeValue > 0) tdeeValue - intakeValue else null,
            exerciseKcal = breakdown.kcal,
            strengthMinutes = breakdown.strengthMinutes,
            cardioMinutes = breakdown.cardioMinutes,
            mealCount = record.meals.size,
            exerciseCount = record.exercises.size,
            isCheatDay = record.isCheatDay,
            weekWorkoutCount = weekWorkout,
            adviceCount = localAdvice.size,
        )
    }

    fun assistantWelcome(day: String? = null): String {
        val date = day ?: LocalDate.now().toString()
        return AssistantBrain.welcome(assistantSnapshot(date), config.aiEnabled)
    }

    /**
     * 与「锐胖胖」对话：启用模型时走 OpenAI 兼容接口（共享每日额度 + 护栏），
     * 未启用模型时直接用本地真实数据回答；模型临时失败时也回退到本地数据回答。
     */
    @Synchronized
    fun aiChat(question: String, history: List<Pair<String, String>>, day: String? = null): AiChatResult {
        val date = day ?: LocalDate.now().toString()
        val snapshot = assistantSnapshot(date)
        val fallback = { AssistantBrain.reply(question, snapshot) }

        val c = try {
            client()
        } catch (e: AiError) {
            return AiChatResult(ok = true, text = fallback(), isLocal = true, usedToday = usage.usedToday(), dailyLimit = config.aiDailyLimit)
        }

        return try {
            usage.ensureAvailable()
            val facts = factsForAdvice(JsonStore.getDay(data, date), parseDateOrNull(date) ?: LocalDate.now())
            val messages = JSONArray()
                .put(
                    JSONObject().put("role", "system").put(
                        "content",
                        "你是「锐胖胖」，用户的减脂陪伴助手，语气亲切、像朋友聊天，回答简洁（100~160 字以内）。" +
                            "只能依据用户给的数据说话，不许编造数据。禁止医疗诊断、禁止建议每日摄入低于基础代谢、" +
                            "禁止推荐减肥药/泻药/利尿剂等任何药物或极端节食方法。结合用户当前数据自然回答即可，不必每次复述全部数字。" +
                            "\n用户当前数据（JSON）：" + facts.toString()
                    )
                )
            val recent = history.takeLast(6)
            for ((role, content) in recent) {
                if (role == "user" || role == "assistant") {
                    messages.put(JSONObject().put("role", role).put("content", content.take(600)))
                }
            }
            messages.put(JSONObject().put("role", "user").put("content", question))

            val deepThinking = config.aiDeepThinking
            val text = c.chat(
                messages,
                maxTokens = if (deepThinking) 2500 else 600,
                disableThinking = !deepThinking,
                deepThinking = deepThinking,
            ).trim().ifEmpty { throw AiError("模型返回了空内容") }
            usage.charge()
            val (allowed, reason) = AiGuard.guardAdvice(text)
            if (!allowed) {
                AiChatResult(
                    ok = true,
                    text = fallback(),
                    message = reason,
                    isLocal = true,
                    usedToday = usage.usedToday(),
                    dailyLimit = config.aiDailyLimit,
                )
            } else {
                AiChatResult(
                    ok = true,
                    text = text,
                    isLocal = false,
                    usedToday = usage.usedToday(),
                    dailyLimit = config.aiDailyLimit,
                )
            }
        } catch (e: AiError) {
            AiChatResult(
                ok = false,
                text = fallback(),
                message = e.message ?: "请求失败",
                isLocal = true,
                usedToday = usage.usedToday(),
                dailyLimit = config.aiDailyLimit,
            )
        }
    }

    // ── 内部 ──

    private fun persist(day: String, message: String): AppState {
        return try {
            store.save(data)
            getState(day).copy(message = message)
        } catch (e: Exception) {
            getState(day).copy(message = "保存失败：${e.message ?: e}")
        }
    }

    private fun round1(value: Double): Double =
        BigDecimal(value.toString()).setScale(1, RoundingMode.HALF_EVEN).toDouble()

    private fun fmt0(value: Double): String = pyFixed(value, 0)
}
