package com.ruipangpang.weightlog.ui

import android.app.DatePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.ruipangpang.weightlog.ui.components.AppIcon
import com.ruipangpang.weightlog.ui.components.ButtonKind
import com.ruipangpang.weightlog.ui.components.ChoiceChip
import com.ruipangpang.weightlog.ui.components.CircleIconButton
import com.ruipangpang.weightlog.ui.components.CompactButton
import com.ruipangpang.weightlog.ui.components.CompactField
import com.ruipangpang.weightlog.ui.components.CompactSelect
import com.ruipangpang.weightlog.ui.components.GlassBottomBar
import com.ruipangpang.weightlog.ui.components.GlassCard
import com.ruipangpang.weightlog.ui.components.HintText
import com.ruipangpang.weightlog.ui.components.NavItem
import com.ruipangpang.weightlog.ui.components.PageBackdrop
import com.ruipangpang.weightlog.ui.components.PhotoThumb
import com.ruipangpang.weightlog.ui.components.SectionCard
import com.ruipangpang.weightlog.ui.components.StatusBadge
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
    checkedColor = AppColors.Primary,
    uncheckedColor = AppColors.TextMuted,
    checkmarkColor = Color.White,
)

@Composable
fun HomeScreen(vm: MainViewModel, app: AppState) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    val context = LocalContext.current

    val pickMedia = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(15)
    ) { uris ->
        if (uris.isNotEmpty()) vm.pickPhotos(uris)
    }
    val onPickPhotos: () -> Unit = {
        pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val onPickDate: () -> Unit = {
        val current = parseDateOrNull(app.date) ?: LocalDate.now()
        DatePickerDialog(
            context,
            { _, year, month, day -> vm.selectDay(LocalDate.of(year, month + 1, day).toString()) },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth,
        ).show()
    }

    // 以真实键盘像素高度判断（全键盘通常 240dp 以上，迷你候选条只有几十 dp），避开厂商 isImeVisible 布尔值失真
    val density = LocalDensity.current
    val imeBottomPx = WindowInsets.ime.getBottom(density)
    val isFullKeyboardOpen = imeBottomPx > with(density) { 160.dp.toPx() }

    PageBackdrop {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                TopHeader(vm = vm, app = app)
                DateStrip(vm = vm, dateIso = app.date, onPickDate = onPickDate)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .imePadding(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Crossfade(targetState = selectedTab, animationSpec = androidx.compose.animation.core.tween(220), label = "tabSwitch") { tab ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = if (isFullKeyboardOpen) 16.dp else 122.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            when (tab) {
                                0 -> OverviewTab(vm, app, onSwitchTab = { selectedTab = it })
                                1 -> DietTab(vm, app, onPickPhotos = onPickPhotos)
                                2 -> TrainingTab(vm, app)
                                else -> ProfileTab(vm, app)
                            }
                        }
                    }
                }
            }

            // 底部灵动毛玻璃导航：全键盘弹出时隐藏，避免被顶到键盘上方盖住内容；小候选条时保持显示
            if (!isFullKeyboardOpen) {
                GlassBottomBar(
                    items = listOf(
                        NavItem("首页", R.drawable.ic_home, app.weight?.takeIf { it != 0.0 }?.let { "${fmt(it, 1)} kg" } ?: "未称重"),
                        NavItem(
                            "饮食", R.drawable.ic_food,
                            if (app.summary.intake > 0) "${fmt(app.summary.intake)} kcal" else "${app.meals.size} 餐",
                        ),
                        NavItem(
                            "训练", R.drawable.ic_dumbbell,
                            if (app.exercises.isNotEmpty()) "${app.exercises.size} 项记录" else "本周 ${app.trainingHistory.weekCount} 练",
                        ),
                        NavItem(
                            "我的", R.drawable.ic_person,
                            if (vm.aiInfo?.enabled == true) "AI 已启用" else "AI 未启用",
                            hasAlert = vm.aiInfo?.enabled == true,
                        ),
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .widthIn(max = 560.dp),
                )
            }

            // 轻提示：顶部深色不透明胶囊，不穿透下方文字，也不挡住刚新增的列表项
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 140.dp)
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedVisibility(
                    visible = vm.statusText.isNotEmpty(),
                    enter = fadeIn() + slideInVertically { -it / 2 },
                    exit = fadeOut() + slideOutVertically { -it / 2 },
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 330.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xF2262A33))
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(AppColors.GoldSoft))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = vm.statusText,
                            fontSize = 12.5.sp,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

// ── 顶栏与日期条 ──

@Composable
private fun TopHeader(vm: MainViewModel, app: AppState) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.logo),
            contentDescription = "锐胖胖",
            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("锐胖胖", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = AppColors.Text)
                Spacer(Modifier.width(8.dp))
                StatusBadge(if (app.summary.recordedDays > 0) "已记 ${app.summary.recordedDays} 天" else "轻盈计划")
            }
            Text(
                text = "认真吃饭 · 好好训练 · 看趋势不焦虑",
                fontSize = 11.sp,
                color = AppColors.TextMuted,
                maxLines = 1,
            )
        }
        CircleIconButton(
            iconRes = R.drawable.ic_tune,
            onClick = { vm.openAi() },
            size = 38.dp,
            tint = AppColors.TextSub,
            background = AppColors.GlassStrong,
        )
    }
}

@Composable
private fun DateStrip(vm: MainViewModel, dateIso: String, onPickDate: () -> Unit) {
    val isToday = dateIso == LocalDate.now().toString()
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 692.dp)
                .clip(shape)
                .background(AppColors.GlassMedium)
                .border(1.dp, AppColors.HighlightBorder, shape)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(
                iconRes = R.drawable.ic_chevron_left,
                onClick = {
                    val d = parseDateOrNull(dateIso) ?: LocalDate.now()
                    vm.selectDay(d.minusDays(1).toString())
                },
                size = 34.dp,
                tint = AppColors.TextSub,
                background = Color(0x80FFF4EA),
            )
            Row(
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onPickDate).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(R.drawable.ic_calendar, "选择日期", modifier = Modifier.size(16.dp), tint = AppColors.Primary)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = formatDay(dateIso),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.Text,
                    maxLines = 1,
                )
                if (isToday) {
                    Spacer(Modifier.width(6.dp))
                    StatusBadge("今天", background = AppColors.PrimaryLight, color = AppColors.PrimaryDark)
                }
            }
            if (!isToday) {
                Text(
                    "回今天",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = AppColors.PrimaryDark,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(AppColors.PrimaryLight)
                        .clickable { vm.selectDay(LocalDate.now().toString()) }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                )
                Spacer(Modifier.width(4.dp))
            }
            CircleIconButton(
                iconRes = R.drawable.ic_chevron_right,
                onClick = {
                    val d = parseDateOrNull(dateIso) ?: LocalDate.now()
                    vm.selectDay(d.plusDays(1).toString())
                },
                size = 34.dp,
                tint = AppColors.TextSub,
                background = Color(0x80FFF4EA),
            )
        }
    }
}

// ── 通用小组件 ──

@Composable
private fun MetricTile(label: String, value: String, unit: String, modifier: Modifier = Modifier, highlight: Boolean = false) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (highlight) AppColors.PrimaryLight else Color(0xD9F8F5F1))
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(label, fontSize = 11.sp, color = if (highlight) AppColors.PrimaryDark else AppColors.TextMuted, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                value,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (highlight) AppColors.PrimaryDeep else AppColors.Text,
                maxLines = 1,
            )
            if (value != "—" && unit.isNotEmpty()) {
                Spacer(Modifier.width(4.dp))
                Text(unit, fontSize = 10.5.sp, color = AppColors.TextMuted, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
    }
}

@Composable
private fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    val f = fraction.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(AppColors.PrimaryLight)) {
        Box(
            modifier = Modifier
                .fillMaxWidth(if (f == 0f) 0.01f else f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(AppColors.PrimaryGradient),
        )
    }
}

@Composable
private fun InfoPill(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.padding(vertical = 4.dp)) {
        Text(label, fontSize = 11.sp, color = AppColors.TextMuted)
        Spacer(Modifier.height(2.dp))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AppColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ── ① 首页 ──

@Composable
private fun OverviewTab(vm: MainViewModel, app: AppState, onSwitchTab: (Int) -> Unit) {
    var weightText by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(app.date, app.weight, app.profile.startWeightKg) {
        val w = app.weight
        weightText = when {
            w != null && w != 0.0 -> formatG(w)
            app.profile.startWeightKg > 0 -> formatG(app.profile.startWeightKg)
            else -> ""
        }
    }

    val s = app.summary
    val weightShown = app.weight?.takeIf { it != 0.0 }
    val big = weightShown?.let { fmt(it, 1) } ?: s.weekAvg?.let { fmt(it, 1) } ?: "—"
    val bigHint = when {
        weightShown != null -> "今天的睡前体重"
        s.weekAvg != null -> "今天还没称，大号读数显示 7 日均重"
        else -> "还没记过体重，先记下今天的吧"
    }

    // 今日主卡：大数字 + 摄入/消耗/缺口 + 快速记体重
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日体重", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AppColors.TextSub)
            Spacer(Modifier.width(8.dp))
            if (weightShown != null) {
                StatusBadge("已记录", color = AppColors.Good, background = AppColors.GoodBg)
            } else {
                StatusBadge("待打卡")
            }
            Spacer(Modifier.weight(1f))
            Text(formatDay(app.date), fontSize = 11.sp, color = AppColors.TextMuted)
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(big, fontSize = 44.sp, fontWeight = FontWeight.Bold, color = AppColors.Text)
            Spacer(Modifier.width(6.dp))
            Text("kg", fontSize = 16.sp, fontWeight = FontWeight.Medium, color = AppColors.TextSub, modifier = Modifier.padding(bottom = 8.dp))
        }
        Text(bigHint, fontSize = 12.sp, color = AppColors.TextMuted)

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("摄入", if (s.intake > 0) fmt(s.intake) else "—", "kcal", Modifier.weight(1f))
            MetricTile("消耗约", fmt(s.tdee), "kcal", Modifier.weight(1f))
            MetricTile("热量缺口", s.deficit?.let { fmt(it) } ?: "—", "kcal", Modifier.weight(1f), highlight = true)
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CompactField(
                value = weightText,
                onValueChange = { weightText = it },
                modifier = Modifier.weight(1f),
                placeholder = "输入睡前体重（kg）",
                keyboardType = KeyboardType.Decimal,
            )
            CompactButton("保存体重", {
                val value = weightText.trim().toDoubleOrNull()
                if (value == null || value == 0.0) vm.setStatus("先填体重再保存。") else vm.saveWeight(value)
            })
        }

        ThinDivider(Modifier.padding(vertical = 10.dp))
        Row(Modifier.fillMaxWidth()) {
            InfoPill("7 日均重", s.weekAvg?.let { "${fmt(it, 1)} kg" } ?: "—", Modifier.weight(1f))
            InfoPill("距起点", s.deltaStart?.let { "${signed(it)} kg" } ?: "—", Modifier.weight(1f))
            InfoPill("距目标", s.toTarget?.let { "还差 ${fmt(it, 1)} kg" } ?: "未设目标", Modifier.weight(1.2f))
        }
        val durations = buildList {
            if (s.strengthMinutes > 0) add("力量 ${fmt(s.strengthMinutes)} 分")
            if (s.cardioMinutes > 0) add("有氧 ${fmt(s.cardioMinutes)} 分")
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xCCFFF7F0))
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("其中运动：${if (s.exerciseKcal > 0) "${fmt(s.exerciseKcal)} kcal" else "—"}", fontSize = 11.5.sp, color = AppColors.TextSub)
            Text("运动时长：${if (durations.isEmpty()) "—" else durations.joinToString(" · ")}", fontSize = 11.5.sp, color = AppColors.TextSub)
        }
        HintText("热量是估算值，不是实测。", Modifier.padding(top = 6.dp))
    }

    // 快捷入口
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(
            Triple("记饮食", "饮食已记 ${app.meals.size} 条", R.drawable.ic_food to 1),
            Triple("记训练", "今日 ${app.exercises.size} 项", R.drawable.ic_dumbbell to 2),
        ).forEach { (title, sub, iconAndTab) ->
            val (iconRes, tab) = iconAndTab
            GlassCard(modifier = Modifier.weight(1f), contentPadding = 0.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSwitchTab(tab) }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(AppColors.PrimaryLight),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(iconRes, title, modifier = Modifier.size(20.dp), tint = AppColors.PrimaryDark)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.Text)
                        Text(sub, fontSize = 11.sp, color = AppColors.TextMuted)
                    }
                }
            }
        }
    }

    // 体重曲线
    SectionCard(
        title = "近 30 天体重",
        iconRes = R.drawable.ic_trend,
        subtitle = "${app.chart.values.size} 个记录点",
        trailing = { StatusBadge("趋势") },
    ) {
        WeightLineChart(
            labels = app.chart.labels,
            values = app.chart.values,
            modifier = Modifier.fillMaxWidth().height(210.dp),
        )
        val count = app.chart.values.size
        HintText(
            text = if (count < 2) "至少两天的体重才能连线。" else "$count 个记录点，看趋势别看单天。",
            modifier = Modifier.padding(top = 6.dp),
        )
    }

    // 今日建议预览 + 助手引导
    SectionCard(
        title = "今日建议",
        iconRes = R.drawable.ic_bolt,
        trailing = {
            StatusBadge(
                "问锐胖胖 →",
                modifier = Modifier.clickable { vm.openAssistant() },
            )
        },
    ) {
        val items = app.advice.take(2)
        if (items.isEmpty()) {
            HintText("记录两天以上体重后，建议会更准。")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.forEach { AdviceItemView(it) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactButton("本周小结", { vm.requestWeekly() }, modifier = Modifier.weight(1f), kind = ButtonKind.Ghost)
            CompactButton("让 AI 说说", { vm.requestAiAdvice() }, modifier = Modifier.weight(1f), kind = ButtonKind.Ghost)
            CompactButton("问助手", { vm.openAssistant() }, modifier = Modifier.weight(1f))
        }
        // 首页也能直接看到刚生成的小结/AI 回复，避免用户以为按钮没反应
        ResultBoxes(vm)
    }
}

// ── ② 饮食页 ──

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DietTab(vm: MainViewModel, app: AppState, onPickPhotos: () -> Unit) {
    val focus = LocalFocusManager.current
    var foodSearch by rememberSaveable { mutableStateOf("") }
    var foodFocused by remember { mutableStateOf(false) }
    var portionText by rememberSaveable { mutableStateOf("1") }
    var customName by rememberSaveable { mutableStateOf("") }
    var customKcal by rememberSaveable { mutableStateOf("") }
    var editingMeal by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(app) { editingMeal = null }

    val s = app.summary
    val intakeRatio = if (s.tdee > 0) (s.intake / s.tdee).toFloat() else 0f

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日饮食能量", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.Text)
            Spacer(Modifier.weight(1f))
            StatusBadge(if (app.cheat) "放纵餐日" else "已记 ${app.meals.size} 条")
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(fmt(s.intake), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = AppColors.Text)
            Text(" / ${fmt(s.tdee)} kcal（摄入 / 估算消耗）", fontSize = 12.sp, color = AppColors.TextMuted, modifier = Modifier.padding(bottom = 5.dp, start = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        ProgressBar(intakeRatio)
        Spacer(Modifier.height(8.dp))
        Text(
            text = s.deficit?.let { "当前热量缺口约 ${fmt(it)} kcal" } ?: "记上饮食后会自动算热量缺口",
            fontSize = 12.sp,
            color = AppColors.PrimaryDark,
        )
    }

    SectionCard(
        title = "记一餐",
        iconRes = R.drawable.ic_food,
        trailing = { StatusBadge(vm.mealType) },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MEAL_TYPES.forEach { type ->
                ChoiceChip(
                    text = type,
                    selected = vm.mealType == type,
                    onClick = { vm.mealType = type },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CompactField(
                value = foodSearch,
                onValueChange = { foodSearch = it },
                modifier = Modifier.weight(1f).onFocusChanged { foodFocused = it.isFocused },
                placeholder = "搜食物，比如 米饭",
                imeAction = ImeAction.Done,
                onImeAction = {
                    submitLibraryFood(app, vm.mealType, foodSearch, portionText, vm::addFood, vm::setStatus, focus)
                    foodSearch = ""
                    portionText = "1"
                },
            )
            CompactField(
                value = portionText,
                onValueChange = { portionText = it },
                modifier = Modifier.width(58.dp),
                keyboardType = KeyboardType.Number,
                textAlign = TextAlign.End,
            )
            CompactButton("添加", {
                submitLibraryFood(app, vm.mealType, foodSearch, portionText, vm::addFood, vm::setStatus, focus)
                foodSearch = ""
                portionText = "1"
            })
        }

        val query = foodSearch.trim()
        if (foodFocused && query.isNotEmpty()) {
            val suggestions = app.foods.filter { it.name.contains(query) }.take(8)
            if (suggestions.isNotEmpty()) {
                SuggestionList(suggestions = suggestions.map { it.name to "${it.portion} ${fmt(it.kcal)} kcal" }) { name ->
                    foodSearch = name
                    focus.clearFocus()
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = app.cheat, onCheckedChange = { vm.setCheat(it) }, colors = appCheckboxColors())
            Text("今天有放纵餐", fontSize = 13.sp, color = AppColors.TextSub, modifier = Modifier.clickable { vm.setCheat(!app.cheat) })
            Spacer(Modifier.weight(1f))
            CompactButton("上传照片", onPickPhotos, kind = ButtonKind.Ghost)
        }

        if (app.photos.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                app.photos.forEach { photo ->
                    PhotoThumbItem(photo = photo, onPreview = { vm.previewPhoto(photo.name) }, onDelete = { vm.deletePhoto(photo.name) })
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        HintText("手填食物（库里搜不到时直接填热量）", Modifier.padding(bottom = 6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CompactField(value = customName, onValueChange = { customName = it }, modifier = Modifier.weight(1f), placeholder = "手填名称")
            CompactField(
                value = customKcal,
                onValueChange = { customKcal = it },
                modifier = Modifier.width(98.dp),
                placeholder = "热量 kcal",
                keyboardType = KeyboardType.Number,
                textAlign = TextAlign.End,
                imeAction = ImeAction.Done,
                onImeAction = {
                    if (submitCustomMeal(customName, customKcal, vm.mealType, vm)) {
                        customName = ""
                        customKcal = ""
                    }
                },
            )
            CompactButton("记一笔", {
                if (submitCustomMeal(customName, customKcal, vm.mealType, vm)) {
                    customName = ""
                    customKcal = ""
                }
            }, kind = ButtonKind.Ghost)
        }
    }

    SectionCard(
        title = "今日饮食列表",
        iconRes = R.drawable.ic_check,
        subtitle = "点条目可直接修改",
        trailing = { StatusBadge("${fmt(s.intake)} kcal") },
    ) {
        if (app.meals.isEmpty()) {
            HintText("今天还没记饮食。", Modifier.padding(vertical = 6.dp))
        } else {
            app.meals.forEachIndexed { index, meal ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                if (editingMeal == index) {
                    MealEditRow(
                        meal = meal,
                        onSave = { type, name, kcal -> editingMeal = null; vm.updateMeal(index, type, name, kcal) },
                        onCancel = { editingMeal = null },
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xCCFAF8F5))
                            .clickable { editingMeal = index }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusBadge(meal.mealType, background = AppColors.PrimaryLight)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            meal.name,
                            fontSize = 14.sp,
                            color = AppColors.Text,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("${fmt(meal.kcal)} kcal", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = AppColors.TextSub)
                        Spacer(Modifier.width(4.dp))
                        CompactButton("删除", { vm.deleteMeal(index) }, kind = ButtonKind.Plain)
                    }
                }
            }
        }
    }
}

private fun submitLibraryFood(
    app: AppState,
    mealType: String,
    foodSearch: String,
    portionText: String,
    addFood: (String, Double, String) -> Unit,
    setStatus: (String) -> Unit,
    focus: androidx.compose.ui.focus.FocusManager,
): Boolean {
    val name = foodSearch.trim()
    if (name.isEmpty()) return false
    val item = app.foods.firstOrNull { it.name == name }
    if (item == null) {
        setStatus("食物库里没有这一条，用下面「手填」记热量。")
        return false
    }
    val rawPortion = portionText.trim().toDoubleOrNull()
    val portion = max(1.0, if (rawPortion == null || rawPortion == 0.0) 1.0 else rawPortion)
    val label = if (portion > 1) "${item.name}×${formatG(portion)}" else item.name
    addFood(label, item.kcal * portion, mealType)
    focus.clearFocus()
    return true
}

private fun submitCustomMeal(customName: String, customKcal: String, mealType: String, vm: MainViewModel): Boolean {
    val name = customName.trim().ifEmpty { "手填食物" }
    val kcal = customKcal.trim().toDoubleOrNull() ?: 0.0
    if (kcal <= 0) {
        vm.setStatus("手填要写热量。")
        return false
    }
    vm.addCustom(name, kcal, mealType)
    return true
}

@Composable
private fun SuggestionList(suggestions: List<Pair<String, String>>, onSelect: (String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AppColors.Line),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Column {
            suggestions.forEach { (left, right) ->
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onSelect(left) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(left, fontSize = 14.sp, color = AppColors.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(right, fontSize = 12.sp, color = AppColors.TextMuted)
                }
            }
        }
    }
}

@Composable
private fun PhotoThumbItem(photo: PhotoRow, onPreview: () -> Unit, onDelete: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(Modifier.size(76.dp)) {
        PhotoThumb(
            dataUrl = photo.thumb,
            modifier = Modifier.fillMaxSize().clip(shape).border(1.dp, AppColors.HighlightBorder, shape).clickable(onClick = onPreview),
            contentDescription = photo.name,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(3.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(AppColors.GlassStrong)
                .border(1.dp, AppColors.HighlightBorder, CircleShape)
                .clickable(onClick = onDelete),
            contentAlignment = Alignment.Center,
        ) {
            AppIcon(R.drawable.ic_close, "删除照片", modifier = Modifier.size(12.dp), tint = AppColors.TextSub)
        }
    }
}

@Composable
private fun MealEditRow(meal: MealRow, onSave: (type: String, name: String, kcal: Double) -> Unit, onCancel: () -> Unit) {
    var type by remember { mutableStateOf(meal.mealType.takeIf { it in MEAL_TYPES } ?: MEAL_TYPES.first()) }
    var name by remember { mutableStateOf(meal.name) }
    var kcal by remember { mutableStateOf(formatG(meal.kcal)) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.PrimaryLight).padding(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactSelect(options = MEAL_TYPES.map { it to it }, selected = type, onSelect = { type = it }, modifier = Modifier.width(96.dp))
            CompactField(value = kcal, onValueChange = { kcal = it }, modifier = Modifier.weight(1f), placeholder = "热量 kcal", keyboardType = KeyboardType.Number, textAlign = TextAlign.End)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactField(value = name, onValueChange = { name = it }, modifier = Modifier.weight(1f), placeholder = "名称")
            CompactButton("存", { onSave(type, name.trim().ifEmpty { "手填食物" }, kcal.trim().toDoubleOrNull() ?: 0.0) })
            CompactButton("取消", onCancel, kind = ButtonKind.Plain)
        }
    }
}

// ── ③ 训练页 ──

@Composable
private fun TrainingTab(vm: MainViewModel, app: AppState) {
    val focus = LocalFocusManager.current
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

    LaunchedEffect(app) { editingIndex = null }

    val s = app.summary
    val history = app.trainingHistory
    val currentItems = app.exerciseLibrary[part] ?: emptyList()
    val entry = currentItems.firstOrNull { it.name == item.trim() }
    val isCardio = part == "有氧" || entry?.type == "cardio"
    val metrics = entry?.metricsOrDefault(isCardio) ?: if (isCardio) listOf("minutes", "speed", "incline") else emptyList()
    val speedEnabled = metrics.contains("speed")
    val inclineEnabled = metrics.contains("incline")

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

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MetricTile("运动消耗", if (s.exerciseKcal > 0) fmt(s.exerciseKcal) else "—", "kcal", Modifier.weight(1f), highlight = true)
        MetricTile("力量", fmt(s.strengthMinutes), "分钟", Modifier.weight(1f))
        MetricTile("有氧", fmt(s.cardioMinutes), "分钟", Modifier.weight(1f))
    }

    SectionCard(title = "训练", iconRes = R.drawable.ic_dumbbell, trailing = { StatusBadge(if (isCardio) "有氧" else "力量") }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PART_NAMES.forEach { name ->
                ChoiceChip(text = name, selected = part == name, onClick = { part = name; focus.clearFocus() }, modifier = Modifier.weight(1f))
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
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
            val suggestions = (if (query.isEmpty()) currentItems else currentItems.filter { it.name.contains(query) }).take(8)
            if (suggestions.isNotEmpty()) {
                SuggestionList(
                    suggestions = suggestions.map { def -> def.name to (if (def.type == "cardio" || def.metrics?.isNotEmpty() == true) "有氧" else "力量") }
                ) { chosen -> item = chosen; focus.clearFocus() }
            }
        }

        Spacer(Modifier.height(10.dp))
        if (isCardio) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniField("分钟", minutesText, { minutesText = it }, Modifier.weight(1f))
                MiniField("速度 km/h", speedText, { speedText = it }, Modifier.weight(1f), enabled = speedEnabled, keyboardType = KeyboardType.Decimal)
                MiniField("坡度 %", inclineText, { inclineText = it }, Modifier.weight(1f), enabled = inclineEnabled)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniField("组", setsText, { setsText = it }, Modifier.weight(1f))
                MiniField("次", repsText, { repsText = it }, Modifier.weight(1f))
                MiniField("重量 kg", liftText, { liftText = it }, Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
            }
        }

        Spacer(Modifier.height(12.dp))
        HintText("今日已记训练", Modifier.padding(bottom = 6.dp))
        if (app.exercises.isEmpty()) {
            HintText("今天还没训练记录。", Modifier.padding(vertical = 6.dp))
        } else {
            app.exercises.forEachIndexed { index, row ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                if (editingIndex == index) {
                    ExerciseEditRow(
                        row = row,
                        library = app.exerciseLibrary,
                        onSave = { p, i, st, r, w, mi, sp, inc -> editingIndex = null; vm.updateExercise(index, p, i, st, r, w, mi, sp, inc) },
                        onCancel = { editingIndex = null },
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xCCFAF8F5))
                            .clickable { editingIndex = index }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusBadge(row.part, background = AppColors.PrimaryLight)
                        Spacer(Modifier.width(10.dp))
                        val detailLabel = row.label.removePrefix("${row.part} ")
                        Text(detailLabel, fontSize = 14.sp, color = AppColors.Text, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        CompactButton("删除", { vm.deleteExercise(index) }, kind = ButtonKind.Plain)
                    }
                }
            }
        }
    }

    SectionCard(
        title = "训练记录",
        iconRes = R.drawable.ic_calendar,
        subtitle = "近 ${history.rangeDays} 天 · 本周 ${history.weekCount} 练",
        trailing = { StatusBadge("本周 ${history.weekCount} 练") },
    ) {
        if (history.days.isEmpty()) {
            HintText("最近两周还没有训练记录。", Modifier.padding(vertical = 6.dp))
        } else {
            history.days.forEachIndexed { index, day ->
                if (index > 0) Spacer(Modifier.height(10.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xCCFAF8F5)).padding(12.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(formatDay(day.date), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = AppColors.Text)
                        Text(day.parts.joinToString(" · "), fontSize = 11.sp, color = AppColors.PrimaryDark)
                    }
                    Spacer(Modifier.height(6.dp))
                    day.items.forEach { line ->
                        Text("· $line", fontSize = 12.5.sp, lineHeight = 19.sp, color = AppColors.TextSoft)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniField(label: String, value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, keyboardType: KeyboardType = KeyboardType.Number) {
    Column(modifier) {
        Text(label, fontSize = 11.sp, color = AppColors.TextMuted, modifier = Modifier.padding(bottom = 4.dp, start = 2.dp), maxLines = 1)
        CompactField(value = value, onValueChange = onValueChange, modifier = Modifier.fillMaxWidth(), enabled = enabled, keyboardType = keyboardType, textAlign = TextAlign.End)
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
    val metrics = entry?.metricsOrDefault(isCardio) ?: if (isCardio) listOf("minutes", "speed", "incline") else emptyList()
    val speedEnabled = metrics.contains("speed")
    val inclineEnabled = metrics.contains("incline")

    LaunchedEffect(speedEnabled) { if (!speedEnabled) speed = "0" }
    LaunchedEffect(inclineEnabled) { if (!inclineEnabled) incline = "0" }

    fun num(text: String): Int = text.trim().toIntOrNull() ?: text.trim().toDoubleOrNull()?.toInt() ?: 0
    fun dec(text: String): Double = text.trim().toDoubleOrNull() ?: 0.0

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(AppColors.PrimaryLight).padding(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PART_NAMES.forEach { name ->
                ChoiceChip(text = name, selected = part == name, onClick = { part = name }, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
        CompactField(value = item, onValueChange = { item = it }, modifier = Modifier.fillMaxWidth(), placeholder = "动作名")
        Spacer(Modifier.height(8.dp))
        if (isCardio) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniField("分钟", minutes, { minutes = it }, Modifier.weight(1f))
                MiniField("速度 km/h", speed, { speed = it }, Modifier.weight(1f), enabled = speedEnabled, keyboardType = KeyboardType.Decimal)
                MiniField("坡度 %", incline, { incline = it }, Modifier.weight(1f), enabled = inclineEnabled)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MiniField("组", sets, { sets = it }, Modifier.weight(1f))
                MiniField("次", reps, { reps = it }, Modifier.weight(1f))
                MiniField("重量 kg", weight, { weight = it }, Modifier.weight(1f), keyboardType = KeyboardType.Decimal)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            CompactButton("存", {
                onSave(part, item.trim().ifEmpty { "未命名" }, num(sets), num(reps), dec(weight), num(minutes), if (speedEnabled) dec(speed) else 0.0, if (inclineEnabled) dec(incline) else 0.0)
            })
            Spacer(Modifier.width(8.dp))
            CompactButton("取消", onCancel, kind = ButtonKind.Plain)
        }
    }
}

// ── ④ 我的 ──

@Composable
private fun ProfileTab(vm: MainViewModel, app: AppState) {
    val p = app.profile
    SectionCard(
        title = "基础数据",
        iconRes = R.drawable.ic_person,
        subtitle = "用于估算基础代谢与每日消耗",
        trailing = {
            Text(
                "修改",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = AppColors.PrimaryDark,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(AppColors.PrimaryLight).clickable { vm.openProfile() }.padding(horizontal = 10.dp, vertical = 5.dp),
            )
        },
    ) {
        Row(Modifier.fillMaxWidth()) {
            InfoPill("性别 / 年龄", "${p.sex} · ${p.age} 岁", Modifier.weight(1f))
            InfoPill("身高", "${formatG(p.heightCm)} cm", Modifier.weight(1f))
            InfoPill("起始体重", "${formatG(p.startWeightKg)} kg", Modifier.weight(1f))
            InfoPill("目标", p.targetWeightKg?.takeIf { it != 0.0 }?.let { "${formatG(it)} kg" } ?: "未设", Modifier.weight(1f))
        }
        HintText("起始日期：${p.startDate ?: "—"}", Modifier.padding(top = 4.dp))
    }

    SectionCard(
        title = "AI 与「锐胖胖」助手",
        iconRes = R.drawable.ic_spark,
        subtitle = "模型配置、拍照上传策略与额度",
        trailing = { StatusBadge(if (vm.aiInfo?.enabled == true) "已启用" else "未启用") },
    ) {
        val info = vm.aiInfo
        Row(Modifier.fillMaxWidth()) {
            InfoPill("当前模型", info?.model?.ifBlank { "未填写" } ?: "读取中", Modifier.weight(1f))
            InfoPill("今日额度", "${info?.usedToday ?: 0} / ${info?.dailyLimit ?: 20}", Modifier.weight(1f))
        }
        HintText("密钥只存在本机私有目录，不上传云端备份；关闭 AI 时应用完全不联网。")
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactButton("AI 设置", { vm.openAi() }, modifier = Modifier.weight(1f), kind = ButtonKind.Ghost)
            CompactButton("找锐胖胖聊聊", { vm.openAssistant() }, modifier = Modifier.weight(1f))
        }
    }

    SectionCard(title = "周报与建议", iconRes = R.drawable.ic_bolt, subtitle = "本地周报离线生成，AI 点评按需联网") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CompactButton("让 AI 说说", { vm.requestAiAdvice() }, modifier = Modifier.weight(1f), kind = ButtonKind.Ghost)
            CompactButton("本周小结", { vm.requestWeekly() }, modifier = Modifier.weight(1f))
        }
        HintText("「让 AI 说说」会把今天的数据发给模型，不上传照片。", Modifier.padding(top = 6.dp))
        ResultBoxes(vm)

        if (app.advice.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text("本地规则建议", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AppColors.TextSub, modifier = Modifier.padding(bottom = 8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                app.advice.forEach { item -> AdviceItemView(item) }
            }
        }
    }

    SectionCard(title = "关于锐胖胖", iconRes = R.drawable.ic_check) {
        Text("版本 1.0.0 · 原生 Kotlin + Jetpack Compose", fontSize = 13.sp, color = AppColors.Text)
        HintText("所有记录保存在手机本地，每日自动备份（保留近 30 天）。你的数据只属于你。", Modifier.padding(top = 4.dp))
    }
}

// ── 建议与周报结果框（首页 / 我的 共用）──

@Composable
private fun BoxTag(text: String, isWarn: Boolean = false) {
    StatusBadge(
        text,
        color = if (isWarn) AppColors.Warn else AppColors.PrimaryDark,
        background = if (isWarn) AppColors.WarnBg else AppColors.PrimaryLight,
    )
}

@Composable
private fun AiBoxSurface(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.AiBoxBg)
            .border(1.dp, AppColors.Line, RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        content()
    }
}

@Composable
private fun ResultBoxes(vm: MainViewModel) {
    vm.weeklyLines?.let { lines ->
        AiBoxSurface {
            BoxTag("本周小结")
            Spacer(Modifier.height(6.dp))
            Text(lines.joinToString("\n"), fontSize = 13.sp, lineHeight = 21.sp, color = AppColors.Text)
            vm.weeklyAi?.let { box ->
                ThinDivider(Modifier.padding(vertical = 8.dp))
                BoxTag(if (box.success) "AI 生成 · 仅供参考，不构成医疗建议" else "AI 生成失败", isWarn = !box.success)
                Spacer(Modifier.height(6.dp))
                Text(box.text, fontSize = 13.sp, lineHeight = 21.sp, color = AppColors.Text)
            }
            if (vm.weeklyAi == null) {
                Spacer(Modifier.height(6.dp))
                if (vm.weeklyAiRunning) {
                    Text("正在生成…", fontSize = 13.sp, color = AppColors.PrimaryDark)
                } else {
                    Text(
                        text = "让 AI 点评这份小结 →",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppColors.PrimaryDark,
                        modifier = Modifier.clickable { vm.requestAiWeekly() }.padding(vertical = 4.dp),
                    )
                }
            }
        }
    }

    vm.aiAdviceBox?.let { box ->
        AiBoxSurface {
            BoxTag(if (box.success) "AI 生成 · 仅供参考，不构成医疗建议" else "AI 生成失败", isWarn = !box.success)
            Spacer(Modifier.height(6.dp))
            Text(box.text, fontSize = 13.sp, lineHeight = 21.sp, color = AppColors.Text)
        }
    }
}

@Composable
private fun AdviceItemView(item: Advice.Item) {
    val barColor = when (item.level) {
        "warn" -> AppColors.Warn
        "good" -> AppColors.Good
        else -> AppColors.Primary
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(50)).background(barColor))
        Column(Modifier.padding(start = 10.dp)) {
            Text(item.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = AppColors.Text)
            Text(item.text, fontSize = 13.sp, lineHeight = 20.sp, color = AppColors.TextSoft)
            Text("依据：${item.basis}", fontSize = 11.sp, lineHeight = 16.sp, color = AppColors.TextMuted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
