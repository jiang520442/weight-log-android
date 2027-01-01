package com.ruipangpang.weightlog.ui

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruipangpang.weightlog.R
import com.ruipangpang.weightlog.core.AppState
import com.ruipangpang.weightlog.core.ExerciseRow
import com.ruipangpang.weightlog.core.MealRow
import com.ruipangpang.weightlog.core.PhotoRow
import com.ruipangpang.weightlog.data.ExerciseDef
import com.ruipangpang.weightlog.domain.Advice
import com.ruipangpang.weightlog.domain.formatDay
import com.ruipangpang.weightlog.domain.formatG
import com.ruipangpang.weightlog.domain.parseDateOrNull
import com.ruipangpang.weightlog.ui.components.ButtonKind
import com.ruipangpang.weightlog.ui.components.ChoiceChip
import com.ruipangpang.weightlog.ui.components.CompactButton
import com.ruipangpang.weightlog.ui.components.CompactField
import com.ruipangpang.weightlog.ui.components.CompactSelect
import com.ruipangpang.weightlog.ui.components.HintText
import com.ruipangpang.weightlog.ui.components.PhotoThumb
import com.ruipangpang.weightlog.ui.components.SectionCard
import com.ruipangpang.weightlog.ui.components.ThinDivider
import com.ruipangpang.weightlog.ui.components.WeightLineChart
import com.ruipangpang.weightlog.ui.components.fmt
import com.ruipangpang.weightlog.ui.components.signed
import com.ruipangpang.weightlog.ui.theme.AppColors
import java.time.LocalDate
import kotlin.math.max

private val MEAL_TYPES = listOf("早餐", "午餐", "晚餐", "加餐")
private val PART_NAMES = listOf("肩", "胸", "背", "有氧")

@Composable
private fun appCheckboxColors() = CheckboxDefaults.colors(
    checkedColor = AppColors.Accent,
    uncheckedColor = AppColors.Muted,
    checkmarkColor = Color.White,
)

@Composable
fun HomeScreen(vm: MainViewModel, app: AppState) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current

    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(15)
    ) { uris ->
        if (uris.isNotEmpty()) vm.pickPhotos(uris)
    }

    Column(Modifier.fillMaxSize().background(AppColors.Bg)) {
        TopBar(vm = vm, app = app, onPickDate = {
            val current = parseDateOrNull(app.date) ?: LocalDate.now()
            DatePickerDialog(
                context,
                { _, year, month, day -> vm.selectDay(LocalDate.of(year, month + 1, day).toString()) },
                current.year,
                current.monthValue - 1,
                current.dayOfMonth,
            ).show()
        })

        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ChartCard(app)
                SummaryCard(app)
                DietCard(vm, app, onPickPhotos = {
                    focus.clearFocus()
                    pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                })
                TrainingCard(vm, app)
                TrainingHistoryCard(app)
                AdviceCard(vm, app)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

// ── 顶栏：品牌 + 状态 + 日期 + 体重 + 基础数据 / AI 设置 ──

@Composable
private fun TopBar(vm: MainViewModel, app: AppState, onPickDate: () -> Unit) {
    var weightText by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(app.date, app.weight, app.profile.startWeightKg) {
        val w = app.weight
        weightText = when {
            w != null && w != 0.0 -> formatG(w)
            app.profile.startWeightKg > 0 -> formatG(app.profile.startWeightKg)
            else -> ""
        }
    }

    Column(Modifier.fillMaxWidth().background(AppColors.Card)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(R.drawable.logo),
                    contentDescription = "锐胖胖",
                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(7.dp)),
                )
                Spacer(Modifier.width(8.dp))
                Text("锐胖胖", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = AppColors.Text)
                Spacer(Modifier.weight(1f))
                CompactButton("基础数据", { vm.openProfile() }, kind = ButtonKind.Ghost)
                Spacer(Modifier.width(6.dp))
                CompactButton("AI 设置", { vm.openAi() }, kind = ButtonKind.Ghost)
            }

            // 始终占一行高度：状态出现/消失时下面的日期、体重、保存按钮不会跳动
            Text(
                text = vm.statusText,
                fontSize = 12.sp,
                color = AppColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(18.dp),
            )

            Spacer(Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val dateShape = RoundedCornerShape(8.dp)
                Box(
                    modifier = Modifier
                        .height(40.dp)
                        .clip(dateShape)
                        .background(Color.White)
                        .border(1.dp, AppColors.Line, dateShape)
                        .clickable(onClick = onPickDate)
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(app.date, fontSize = 14.sp, color = AppColors.Text)
                }

                CompactField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = "睡前体重 kg",
                    keyboardType = KeyboardType.Decimal,
                )

                CompactButton("保存", {
                    val value = weightText.trim().toDoubleOrNull()
                    if (value == null || value == 0.0) {
                        vm.setStatus("先填体重再保存。")
                    } else {
                        vm.saveWeight(value)
                    }
                })
            }
        }
        ThinDivider(Modifier.fillMaxWidth())
    }
}

// ── 体重曲线 ──

@Composable
private fun ChartCard(app: AppState) {
    SectionCard(title = "近 30 天体重") {
        WeightLineChart(
            labels = app.chart.labels,
            values = app.chart.values,
            modifier = Modifier.fillMaxWidth().height(220.dp),
        )
        val count = app.chart.values.size
        HintText(
            text = if (count < 2) "至少两天的体重才能连线。" else "$count 个记录点，看趋势别看单天。",
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

// ── 今天 / 本周汇总 ──

@Composable
private fun KvRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 13.sp, color = AppColors.Muted)
        Text(value, fontSize = 13.sp, color = AppColors.Text)
    }
    ThinDivider()
}

@Composable
private fun SummaryCard(app: AppState) {
    val s = app.summary
    val weightShown = app.weight?.takeIf { it != 0.0 }
    val big = when {
        weightShown != null -> "${fmt(weightShown, 1)} kg"
        s.weekAvg != null -> "${fmt(s.weekAvg, 1)} kg"
        else -> "—"
    }
    val bigHint = when {
        weightShown != null -> "今天的睡前体重"
        s.weekAvg != null -> "今天还没称，显示 7 日均重"
        else -> "还没记体重"
    }

    val durations = ArrayList<String>()
    if (s.strengthMinutes > 0) durations.add("力量 ${fmt(s.strengthMinutes)} 分")
    if (s.cardioMinutes > 0) durations.add("有氧 ${fmt(s.cardioMinutes)} 分")

    SectionCard(title = "今天 / 本周") {
        Text(big, fontSize = 24.sp, fontWeight = FontWeight.Medium, color = AppColors.Text)
        HintText(bigHint, Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))

        KvRow("摄入", if (s.intake > 0) "${fmt(s.intake)} kcal" else "—")
        KvRow("消耗约", "${fmt(s.tdee)} kcal")
        KvRow("其中运动", if (s.exerciseKcal > 0) "${fmt(s.exerciseKcal)} kcal" else "—")
        KvRow("运动时长", if (durations.isEmpty()) "—" else durations.joinToString(" · "))
        KvRow("缺口", s.deficit?.let { "${fmt(it)} kcal" } ?: "—")
        KvRow("7 日均重", s.weekAvg?.let { "${fmt(it, 1)} kg" } ?: "—")
        KvRow("距起点", s.deltaStart?.let { "${signed(it)} kg" } ?: "—")
        KvRow("距目标", s.toTarget?.let { "还差 ${fmt(it, 1)} kg" } ?: "未设目标")

        HintText("热量是估算值，不是实测。", Modifier.padding(top = 8.dp))
    }
}

// ── 饮食 ──

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DietCard(vm: MainViewModel, app: AppState, onPickPhotos: () -> Unit) {
    var foodSearch by rememberSaveable { mutableStateOf("") }
    var foodFocused by remember { mutableStateOf(false) }
    var portionText by rememberSaveable { mutableStateOf("1") }
    var customName by rememberSaveable { mutableStateOf("") }
    var customKcal by rememberSaveable { mutableStateOf("") }
    var editingMeal by remember { mutableStateOf<Int?>(null) }
    val focus = LocalFocusManager.current

    // 存档一变（保存/删除/换日期）就退出就地编辑，和桌面端整页重绘的行为一致
    LaunchedEffect(app) { editingMeal = null }

    fun submitFood() {
        val name = foodSearch.trim()
        if (name.isEmpty()) return
        val item = app.foods.firstOrNull { it.name == name }
        if (item == null) {
            vm.setStatus("食物库里没有这一条，用下面「手填」记热量。")
            return
        }
        val rawPortion = portionText.trim().toDoubleOrNull()
        val portion = max(1.0, if (rawPortion == null || rawPortion == 0.0) 1.0 else rawPortion)
        val label = if (portion > 1) "${item.name}×${formatG(portion)}" else item.name
        vm.addFood(label, item.kcal * portion, vm.mealType)
        foodSearch = ""
        portionText = "1"
        focus.clearFocus()
    }

    fun submitCustom() {
        val name = customName.trim().ifEmpty { "手填食物" }
        val kcal = customKcal.trim().toDoubleOrNull() ?: 0.0
        if (kcal <= 0) {
            vm.setStatus("手填要写热量。")
            return
        }
        vm.addCustom(name, kcal, vm.mealType)
        customName = ""
        customKcal = ""
        focus.clearFocus()
    }

    SectionCard(title = "饮食") {
        // 这一餐算哪一顿
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MEAL_TYPES.forEach { type ->
                ChoiceChip(
                    text = type,
                    selected = vm.mealType == type,
                    onClick = { vm.mealType = type },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // 搜食物 + 份数 + 添加
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactField(
                value = foodSearch,
                onValueChange = { foodSearch = it },
                modifier = Modifier.weight(1f).onFocusChanged { foodFocused = it.isFocused },
                placeholder = "搜食物，比如 米饭",
                imeAction = ImeAction.Done,
                onImeAction = { submitFood() },
            )
            CompactField(
                value = portionText,
                onValueChange = { portionText = it },
                modifier = Modifier.width(52.dp),
                keyboardType = KeyboardType.Number,
                textAlign = TextAlign.End,
            )
            CompactButton("添加", { submitFood() })
        }

        val query = foodSearch.trim()
        if (foodFocused && query.isNotEmpty()) {
            val suggestions = app.foods.filter { it.name.contains(query) }.take(8)
            if (suggestions.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AppColors.Line),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) {
                    Column {
                        suggestions.forEach { food ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        foodSearch = food.name
                                        focus.clearFocus()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(food.name, fontSize = 14.sp, color = AppColors.Text, modifier = Modifier.weight(1f))
                                Text("${food.portion} ${fmt(food.kcal)} kcal", fontSize = 12.sp, color = AppColors.Muted)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // 放纵餐 + 上传照片
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = app.cheat,
                onCheckedChange = { vm.setCheat(it) },
                colors = appCheckboxColors(),
            )
            Text(
                "放纵餐",
                fontSize = 14.sp,
                color = AppColors.Muted,
                modifier = Modifier.clickable { vm.setCheat(!app.cheat) },
            )
            Spacer(Modifier.weight(1f))
            CompactButton("上传照片", onPickPhotos, kind = ButtonKind.Ghost)
        }

        // 当天照片：点图看大图，点 × 删掉
        if (app.photos.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                app.photos.forEach { photo ->
                    PhotoThumbItem(
                        photo = photo,
                        onPreview = { vm.previewPhoto(photo.name) },
                        onDelete = { vm.deletePhoto(photo.name) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        // 手填一行
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactField(
                value = customName,
                onValueChange = { customName = it },
                modifier = Modifier.weight(1f),
                placeholder = "手填名称",
            )
            CompactField(
                value = customKcal,
                onValueChange = { customKcal = it },
                modifier = Modifier.width(96.dp),
                placeholder = "热量 kcal",
                keyboardType = KeyboardType.Number,
                textAlign = TextAlign.End,
                imeAction = ImeAction.Done,
                onImeAction = { submitCustom() },
            )
            CompactButton("记一笔", { submitCustom() })
        }

        Spacer(Modifier.height(8.dp))

        if (app.meals.isEmpty()) {
            Text("今天还没记饮食。", fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.padding(vertical = 6.dp))
        } else {
            app.meals.forEachIndexed { index, meal ->
                if (editingMeal == index) {
                    MealEditRow(
                        meal = meal,
                        onSave = { type, name, kcal ->
                            editingMeal = null
                            vm.updateMeal(index, type, name, kcal)
                        },
                        onCancel = { editingMeal = null },
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = meal.label,
                            fontSize = 14.sp,
                            color = AppColors.Text,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { editingMeal = index }
                                .padding(vertical = 6.dp),
                        )
                        Text("${fmt(meal.kcal)} kcal", fontSize = 13.sp, color = AppColors.Muted)
                        Spacer(Modifier.width(8.dp))
                        CompactButton("删除", { vm.deleteMeal(index) }, kind = ButtonKind.Plain)
                    }
                }
                ThinDivider()
            }
        }
    }
}

@Composable
private fun PhotoThumbItem(photo: PhotoRow, onPreview: () -> Unit, onDelete: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(Modifier.size(72.dp)) {
        PhotoThumb(
            dataUrl = photo.thumb,
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .border(1.dp, AppColors.Line, shape)
                .clickable(onClick = onPreview),
            contentDescription = photo.name,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, AppColors.Line, CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            Text("×", fontSize = 14.sp, color = AppColors.Muted)
        }
    }
}

@Composable
private fun MealEditRow(
    meal: MealRow,
    onSave: (type: String, name: String, kcal: Double) -> Unit,
    onCancel: () -> Unit,
) {
    // 桌面版用的是 <select>，选项里没有当前值时会落到第一项「早餐」
    var type by remember { mutableStateOf(meal.mealType.takeIf { it in MEAL_TYPES } ?: MEAL_TYPES.first()) }
    var name by remember { mutableStateOf(meal.name) }
    var kcal by remember { mutableStateOf(formatG(meal.kcal)) }

    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactSelect(
                options = MEAL_TYPES.map { it to it },
                selected = type,
                onSelect = { type = it },
                modifier = Modifier.width(96.dp),
            )
            CompactField(
                value = kcal,
                onValueChange = { kcal = it },
                modifier = Modifier.weight(1f),
                placeholder = "热量 kcal",
                keyboardType = KeyboardType.Number,
                textAlign = TextAlign.End,
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.weight(1f),
                placeholder = "名称",
            )
            CompactButton("存", {
                onSave(type, name.trim().ifEmpty { "手填食物" }, kcal.trim().toDoubleOrNull() ?: 0.0)
            })
            CompactButton("取消", onCancel, kind = ButtonKind.Plain)
        }
    }
}

// ── 训练 ──

@Composable
private fun MiniField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Number,
) {
    Column(modifier) {
        Text(
            label,
            fontSize = 11.sp,
            color = AppColors.Muted,
            modifier = Modifier.padding(bottom = 2.dp, start = 2.dp),
        )
        CompactField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            enabled = enabled,
            keyboardType = keyboardType,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun TrainingCard(vm: MainViewModel, app: AppState) {
    var part by rememberSaveable { mutableStateOf("胸") }
    var item by rememberSaveable { mutableStateOf("") }
    var itemFocused by remember { mutableStateOf(false) }
    var setsText by rememberSaveable { mutableStateOf("4") }
    var repsText by rememberSaveable { mutableStateOf("10") }
    var liftText by rememberSaveable { mutableStateOf("0") }
    var minutesText by rememberSaveable { mutableStateOf("30") }
    var speedText by rememberSaveable { mutableStateOf("0") }
    var inclineText by rememberSaveable { mutableStateOf("0") }
    var editingIndex by remember { mutableStateOf<Int?>(null) }
    val focus = LocalFocusManager.current

    LaunchedEffect(app) { editingIndex = null }

    val currentItems = app.exerciseLibrary[part] ?: emptyList()
    val entry = currentItems.firstOrNull { it.name == item.trim() }
    val isCardio = part == "有氧" || entry?.type == "cardio"
    val metrics = entry?.metricsOrDefault(isCardio)
        ?: if (isCardio) listOf("minutes", "speed", "incline") else emptyList()
    val speedEnabled = metrics.contains("speed")
    val inclineEnabled = metrics.contains("incline")

    // 桌面版在速度/坡度不可用时会把输入框清零
    LaunchedEffect(speedEnabled) { if (!speedEnabled) speedText = "0" }
    LaunchedEffect(inclineEnabled) { if (!inclineEnabled) inclineText = "0" }

    fun submitExercise() {
        val itemName = item.trim().ifEmpty { "未命名" }
        vm.addExercise(
            part = part,
            item = itemName,
            sets = setsText.trim().toIntOrNull() ?: setsText.trim().toDoubleOrNull()?.toInt() ?: 0,
            reps = repsText.trim().toIntOrNull() ?: repsText.trim().toDoubleOrNull()?.toInt() ?: 0,
            weight = liftText.trim().toDoubleOrNull() ?: 0.0,
            minutes = minutesText.trim().toIntOrNull() ?: minutesText.trim().toDoubleOrNull()?.toInt() ?: 0,
            speed = if (speedEnabled) (speedText.trim().toDoubleOrNull() ?: 0.0) else 0.0,
            incline = if (inclineEnabled) (inclineText.trim().toDoubleOrNull() ?: 0.0) else 0.0,
        )
        item = ""
        liftText = "0"
        focus.clearFocus()
    }

    SectionCard(title = "训练") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PART_NAMES.forEach { name ->
                ChoiceChip(
                    text = name,
                    selected = part == name,
                    onClick = {
                        part = name
                        focus.clearFocus()
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactField(
                value = item,
                onValueChange = { item = it },
                modifier = Modifier.weight(1f).onFocusChanged { itemFocused = it.isFocused },
                placeholder = "选或输入动作",
                imeAction = ImeAction.Done,
                onImeAction = { submitExercise() },
            )
            CompactButton("添加", { submitExercise() })
        }

        val query = item.trim()
        if (itemFocused && currentItems.isNotEmpty()) {
            val suggestions = if (query.isEmpty()) {
                currentItems.take(8)
            } else {
                currentItems.filter { it.name.contains(query) }.take(8)
            }
            if (suggestions.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White,
                    border = BorderStroke(1.dp, AppColors.Line),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                ) {
                    Column {
                        suggestions.forEach { def ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        item = def.name
                                        focus.clearFocus()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(def.name, fontSize = 14.sp, color = AppColors.Text, modifier = Modifier.weight(1f))
                                if (def.type == "cardio" || def.metrics?.isNotEmpty() == true) {
                                    Text("有氧", fontSize = 12.sp, color = AppColors.Muted)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        if (isCardio) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniField("分钟", minutesText, { minutesText = it }, Modifier.weight(1f))
                MiniField("速度 km/h", speedText, { speedText = it }, Modifier.weight(1f), enabled = speedEnabled, keyboardType = KeyboardType.Decimal)
                MiniField("坡度 %", inclineText, { inclineText = it }, Modifier.weight(1f), enabled = inclineEnabled)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniField("组", setsText, { setsText = it }, Modifier.weight(1f))
                MiniField("次", repsText, { repsText = it }, Modifier.weight(1f))
                MiniField("重量 kg", liftText, { liftText = it }, Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
            }
        }

        Spacer(Modifier.height(8.dp))

        if (app.exercises.isEmpty()) {
            Text("今天还没训练记录。", fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.padding(vertical = 6.dp))
        } else {
            app.exercises.forEachIndexed { index, row ->
                if (editingIndex == index) {
                    ExerciseEditRow(
                        row = row,
                        library = app.exerciseLibrary,
                        onSave = { p, i, s, r, w, mi, sp, inc ->
                            editingIndex = null
                            vm.updateExercise(index, p, i, s, r, w, mi, sp, inc)
                        },
                        onCancel = { editingIndex = null },
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = row.label,
                            fontSize = 14.sp,
                            color = AppColors.Text,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { editingIndex = index }
                                .padding(vertical = 6.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        CompactButton("删除", { vm.deleteExercise(index) }, kind = ButtonKind.Plain)
                    }
                }
                ThinDivider()
            }
        }
    }
}

@Composable
private fun ExerciseEditRow(
    row: ExerciseRow,
    library: Map<String, List<ExerciseDef>>,
    onSave: (part: String, item: String, sets: Int, reps: Int, weight: Double, minutes: Int, speed: Double, incline: Double) -> Unit,
    onCancel: () -> Unit,
) {
    var part by remember { mutableStateOf(row.part.takeIf { it in PART_NAMES } ?: PART_NAMES.first()) }
    var item by remember { mutableStateOf(row.item) }
    var sets by remember { mutableStateOf(row.sets.toString()) }
    var reps by remember { mutableStateOf(row.reps.toString()) }
    var weight by remember { mutableStateOf(formatG(row.weight)) }
    var minutes by remember { mutableStateOf(row.minutes.toString()) }
    var speed by remember { mutableStateOf(formatG(row.speed)) }
    var incline by remember { mutableStateOf(formatG(row.incline)) }

    val entry = library[part]?.firstOrNull { it.name == item.trim() }
    val isCardio = part == "有氧" || entry?.type == "cardio"
    val metrics = entry?.metricsOrDefault(isCardio)
        ?: if (isCardio) listOf("minutes", "speed", "incline") else emptyList()
    val speedEnabled = metrics.contains("speed")
    val inclineEnabled = metrics.contains("incline")

    LaunchedEffect(speedEnabled) { if (!speedEnabled) speed = "0" }
    LaunchedEffect(inclineEnabled) { if (!inclineEnabled) incline = "0" }

    fun num(text: String): Int = text.trim().toIntOrNull() ?: text.trim().toDoubleOrNull()?.toInt() ?: 0
    fun dec(text: String): Double = text.trim().toDoubleOrNull() ?: 0.0

    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PART_NAMES.forEach { name ->
                ChoiceChip(
                    text = name,
                    selected = part == name,
                    onClick = { part = name },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        CompactField(
            value = item,
            onValueChange = { item = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "动作名",
        )
        Spacer(Modifier.height(6.dp))
        if (isCardio) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniField("分钟", minutes, { minutes = it }, Modifier.weight(1f))
                MiniField("速度 km/h", speed, { speed = it }, Modifier.weight(1f), enabled = speedEnabled, keyboardType = KeyboardType.Decimal)
                MiniField("坡度 %", incline, { incline = it }, Modifier.weight(1f), enabled = inclineEnabled)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MiniField("组", sets, { sets = it }, Modifier.weight(1f))
                MiniField("次", reps, { reps = it }, Modifier.weight(1f))
                MiniField("重量 kg", weight, { weight = it }, Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            CompactButton("存", {
                onSave(
                    part,
                    item.trim().ifEmpty { "未命名" },
                    num(sets),
                    num(reps),
                    dec(weight),
                    num(minutes),
                    if (speedEnabled) dec(speed) else 0.0,
                    if (inclineEnabled) dec(incline) else 0.0,
                )
            })
            Spacer(Modifier.width(8.dp))
            CompactButton("取消", onCancel, kind = ButtonKind.Plain)
        }
    }
}

// ── 训练记录（近 14 天）──

@Composable
private fun TrainingHistoryCard(app: AppState) {
    val history = app.trainingHistory
    SectionCard(title = "训练记录（近 ${history.rangeDays} 天 · 本周 ${history.weekCount} 练）") {
        if (history.days.isEmpty()) {
            Text("最近两周还没有训练记录。", fontSize = 13.sp, color = AppColors.Muted, modifier = Modifier.padding(vertical = 6.dp))
        } else {
            history.days.forEachIndexed { index, day ->
                if (index > 0) ThinDivider()
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(formatDay(day.date), fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AppColors.Text)
                        Text(day.parts.joinToString(" · "), fontSize = 12.sp, color = AppColors.Muted)
                    }
                    Spacer(Modifier.height(4.dp))
                    day.items.forEach { line ->
                        Text(line, fontSize = 13.sp, color = AppColors.TextSoft, modifier = Modifier.padding(vertical = 1.dp))
                    }
                }
            }
        }
    }
}

// ── 建议 ──

@Composable
private fun BoxTag(text: String) {
    Text(
        text = text,
        fontSize = 11.sp,
        color = AppColors.Muted,
        modifier = Modifier
            .border(1.dp, AppColors.Line, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 1.dp)
            .padding(bottom = 4.dp),
    )
}

@Composable
private fun AiBoxSurface(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = AppColors.AiBoxBg,
        border = BorderStroke(1.dp, AppColors.Line),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            content()
        }
    }
}

@Composable
private fun AdviceItemView(item: Advice.Item) {
    val barColor = when (item.level) {
        "warn" -> AppColors.Warn
        "good" -> AppColors.Good
        else -> AppColors.Line
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(2.dp).fillMaxHeight().background(barColor))
        Column(Modifier.padding(start = 10.dp)) {
            Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AppColors.Text)
            Text(item.text, fontSize = 14.sp, lineHeight = 21.sp, color = AppColors.TextSoft)
            Text("依据：${item.basis}", fontSize = 12.sp, lineHeight = 18.sp, color = AppColors.Muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun AdviceCard(vm: MainViewModel, app: AppState) {
    SectionCard(title = "建议") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactButton("让 AI 说说", { vm.requestAiAdvice() }, kind = ButtonKind.Ghost)
            CompactButton("本周小结", { vm.requestWeekly() }, kind = ButtonKind.Ghost)
        }
        HintText("会把今天的数据发给模型，不上传照片", Modifier.padding(top = 4.dp))

        vm.weeklyLines?.let { lines ->
            Spacer(Modifier.height(10.dp))
            AiBoxSurface {
                Column {
                    BoxTag("本周小结")
                    Text(lines.joinToString("\n"), fontSize = 14.sp, lineHeight = 22.sp, color = AppColors.Text)
                    vm.weeklyAi?.let { box ->
                        ThinDivider(Modifier.padding(vertical = 8.dp))
                        if (box.success) BoxTag("AI 生成 · 仅供参考，不构成医疗建议")
                        Text(box.text, fontSize = 14.sp, lineHeight = 22.sp, color = AppColors.Text)
                    }
                    if (vm.weeklyAi == null) {
                        Spacer(Modifier.height(6.dp))
                        if (vm.weeklyAiRunning) {
                            Text("正在生成…", fontSize = 13.sp, color = AppColors.Muted)
                        } else {
                            Text(
                                text = "让 AI 点评这份小结",
                                fontSize = 13.sp,
                                color = AppColors.Accent,
                                textDecoration = TextDecoration.Underline,
                                modifier = Modifier.clickable { vm.requestAiWeekly() }.padding(vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        vm.aiAdviceBox?.let { box ->
            Spacer(Modifier.height(10.dp))
            AiBoxSurface {
                Column {
                    BoxTag(if (box.success) "AI 生成 · 仅供参考，不构成医疗建议" else "AI 生成失败")
                    Text(box.text, fontSize = 14.sp, lineHeight = 22.sp, color = AppColors.Text)
                }
            }
        }

        if (app.advice.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                app.advice.forEach { item -> AdviceItemView(item) }
            }
        }
    }
}
