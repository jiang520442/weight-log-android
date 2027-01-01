package com.ruipangpang.weightlog.ui.dialogs

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ruipangpang.weightlog.ai.Dish
import com.ruipangpang.weightlog.core.AiStatus
import com.ruipangpang.weightlog.core.ProfileView
import com.ruipangpang.weightlog.domain.formatG
import com.ruipangpang.weightlog.ui.DishDialogState
import com.ruipangpang.weightlog.ui.UploadChoice
import com.ruipangpang.weightlog.ui.components.ButtonKind
import com.ruipangpang.weightlog.ui.components.CompactButton
import com.ruipangpang.weightlog.ui.components.CompactField
import com.ruipangpang.weightlog.ui.components.CompactSelect
import com.ruipangpang.weightlog.ui.components.HintText
import com.ruipangpang.weightlog.ui.components.LabeledField
import com.ruipangpang.weightlog.ui.components.PhotoThumb
import com.ruipangpang.weightlog.ui.components.decodeDataUrl
import com.ruipangpang.weightlog.ui.theme.AppColors

/** 统一的弹窗容器：居中的白卡片，内容可滚动，最大高度不超过屏幕的 86%。 */
@Composable
private fun AppDialog(
    onDismiss: () -> Unit,
    maxWidth: Dp = 420.dp,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
            val cardShape = RoundedCornerShape(26.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = maxWidth)
                    .heightIn(max = maxHeight)
                    .shadow(16.dp, cardShape, clip = false, ambientColor = AppColors.GlassShadow, spotColor = AppColors.GlassShadow),
                shape = cardShape,
                color = androidx.compose.ui.graphics.Color(0xFCFFFFFF),
                border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.HighlightBorder),
            ) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        content = content,
                    )
                    if (footer != null) {
                        Spacer(Modifier.height(10.dp))
                        androidx.compose.material3.HorizontalDivider(color = AppColors.Line, thickness = 1.dp)
                        Spacer(Modifier.height(10.dp))
                        footer()
                    }
                }
            }
        }
    }
}

@Composable
private fun DialogTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 16.dp)) {
        Box(
            modifier = Modifier
                .width(4.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(AppColors.Primary)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = AppColors.Text,
        )
    }
}

@Composable
private fun CheckRow(text: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = AppColors.Accent,
                uncheckedColor = AppColors.Muted,
                checkmarkColor = androidx.compose.ui.graphics.Color.White,
            ),
        )
        Text(text, fontSize = 14.sp, color = AppColors.Text)
    }
}

// ── 基础数据（首次启动向导 + 顶栏入口）──

@Composable
fun ProfileDialog(
    profile: ProfileView,
    onCancel: () -> Unit,
    onSave: (age: Int, heightCm: Double, sex: String, startWeight: Double, targetWeight: Double?) -> Unit,
) {
    var age by remember { mutableStateOf(profile.age.toString()) }
    var height by remember { mutableStateOf(formatG(profile.heightCm)) }
    var sex by remember { mutableStateOf(if (profile.sex == "女") "女" else "男") }
    var start by remember {
        mutableStateOf(if (profile.startWeightKg > 0) formatG(profile.startWeightKg) else "")
    }
    var hasTarget by remember {
        mutableStateOf(profile.targetWeightKg != null && profile.targetWeightKg != 0.0)
    }
    var target by remember {
        mutableStateOf(
            profile.targetWeightKg?.takeIf { it != 0.0 }?.let { formatG(it) } ?: ""
        )
    }
    var error by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current

    AppDialog(onDismiss = onCancel) {
        DialogTitle("基础数据")
        LabeledField("年龄") {
            CompactField(age, { age = it; error = "" }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Number)
        }
        LabeledField("身高（厘米）") {
            CompactField(height, { height = it; error = "" }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Decimal)
        }
        LabeledField("性别") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val options = listOf("男" to "男", "女" to "女")
                options.forEach { (value, label) ->
                    com.ruipangpang.weightlog.ui.components.ChoiceChip(
                        text = label,
                        selected = sex == value,
                        onClick = { sex = value },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        LabeledField("起始体重（公斤）") {
            CompactField(start, { start = it; error = "" }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Decimal)
        }
        CheckRow("设置目标体重", hasTarget, { hasTarget = it })
        Spacer(Modifier.height(6.dp))
        if (hasTarget) {
            LabeledField("目标体重（公斤）") {
                CompactField(target, { target = it; error = "" }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Decimal)
            }
        }
        if (error.isNotEmpty()) {
            Text(error, color = AppColors.Warn, fontSize = 12.sp, modifier = Modifier.padding(bottom = 8.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            CompactButton("取消", onCancel, kind = ButtonKind.Ghost)
            Spacer(Modifier.width(8.dp))
            CompactButton("保存", {
                focus.clearFocus()
                val ageValue = age.trim().toIntOrNull()
                val heightValue = height.trim().toDoubleOrNull()
                val startValue = start.trim().toDoubleOrNull()
                val targetValue = if (hasTarget) target.trim().toDoubleOrNull() else null
                when {
                    ageValue == null || ageValue !in 10..120 -> error = "年龄要填 10–120 之间的整数"
                    heightValue == null || heightValue !in 100.0..230.0 -> error = "身高要填 100–230 厘米"
                    startValue == null || startValue !in 20.0..300.0 -> error = "起始体重要填 20–300 公斤"
                    hasTarget && target.trim().isNotEmpty() && (targetValue == null || targetValue !in 20.0..300.0) ->
                        error = "目标体重要填 20–300 公斤"
                    else -> onSave(ageValue, heightValue, sex, startValue, targetValue?.takeIf { it != 0.0 })
                }
            })
        }
    }
}

// ── 模型 API 设置 ──

@Composable
fun AiSettingsDialog(
    info: AiStatus,
    testResult: String,
    onTest: () -> Unit,
    onCancel: () -> Unit,
    onSave: (baseUrl: String, model: String, key: String?, enabled: Boolean, dailyLimit: Int, uploadPolicy: String, deepThinking: Boolean) -> Unit,
) {
    var enabled by remember { mutableStateOf(info.enabled) }
    var baseUrl by remember { mutableStateOf(info.baseUrl) }
    var model by remember { mutableStateOf(info.model) }
    var key by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf(info.dailyLimit.toString()) }
    var policy by remember { mutableStateOf(info.uploadPolicy) }
    var deepThinking by remember { mutableStateOf(info.deepThinking) }
    val focus = LocalFocusManager.current

    AppDialog(
        onDismiss = onCancel,
        maxWidth = 440.dp,
        footer = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                CompactButton("测试连接", onTest, kind = ButtonKind.Ghost, enabled = testResult != "测试中…")
                Spacer(Modifier.weight(1f))
                CompactButton("取消", onCancel, kind = ButtonKind.Plain)
                Spacer(Modifier.width(8.dp))
                CompactButton("保存", {
                    focus.clearFocus()
                    val limitValue = (limit.trim().toIntOrNull() ?: 20).coerceAtLeast(1)
                    onSave(
                        baseUrl.trim(),
                        model.trim(),
                        key.trim().takeIf { it.isNotEmpty() },
                        enabled,
                        limitValue,
                        policy,
                        deepThinking,
                    )
                })
            }
        },
    ) {
        DialogTitle("模型 API")
        CheckRow("启用（关着就完全不联网）", enabled, { enabled = it })
        Spacer(Modifier.height(6.dp))
        LabeledField("接口地址") {
            CompactField(baseUrl, { baseUrl = it }, Modifier.fillMaxWidth(), placeholder = "https://api.deepseek.com", keyboardType = KeyboardType.Uri)
        }
        LabeledField("模型名") {
            CompactField(model, { model = it }, Modifier.fillMaxWidth(), placeholder = "deepseek-flash", keyboardType = KeyboardType.Ascii)
        }
        LabeledField("密钥") {
            CompactField(
                value = key,
                onValueChange = { key = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = "留空表示不改",
                keyboardType = KeyboardType.Password,
                visualTransformation = PasswordVisualTransformation(),
            )
        }
        HintText(
            if (info.hasKey) "已存密钥 ${info.keyHint}，留空表示不改"
            else "还没有密钥；DeepSeek 的在 platform.deepseek.com 申请",
            modifier = Modifier.padding(bottom = 10.dp),
        )
        LabeledField("每日调用上限") {
            CompactField(limit, { limit = it }, Modifier.fillMaxWidth(), keyboardType = KeyboardType.Number)
        }
        LabeledField("上传图片前") {
            CompactSelect(
                options = listOf(
                    "ask" to "每次问我",
                    "always" to "总是允许",
                    "never" to "从不（拍照识别不可用）",
                ),
                selected = policy,
                onSelect = { policy = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        CheckRow("深度思考（用于 AI 建议、助手对话、周报点评）", deepThinking, { deepThinking = it })
        HintText(
            "默认关闭：响应快、省 token。开启后复杂问题推理更充分，但响应更慢；拍照认菜与测试连接始终关闭思考。",
            modifier = Modifier.padding(bottom = 6.dp),
        )
        HintText("今天已调用 ${info.usedToday} / ${info.dailyLimit} 次", modifier = Modifier.padding(bottom = 4.dp))
        if (testResult.isNotEmpty()) {
            HintText(testResult, modifier = Modifier.padding(bottom = 4.dp))
        }
    }
}

// ── 上传照片前的确认 ──

@Composable
fun UploadConfirmDialog(
    model: String,
    onChoice: (UploadChoice) -> Unit,
) {
    AppDialog(onDismiss = { onChoice(UploadChoice.Cancel) }, maxWidth = 380.dp) {
        DialogTitle("这张图要发出去")
        Text(
            text = buildAnnotatedString {
                append("识别要把照片上传到 ")
                withStyle(SpanStyle(fontWeight = FontWeight.Medium, color = AppColors.Text)) { append(model) }
                append("。照片会离开这台设备，并经过对方的内容审核。")
            },
            fontSize = 14.sp,
            lineHeight = 21.sp,
            color = AppColors.TextSoft,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            CompactButton("取消", { onChoice(UploadChoice.Cancel) }, kind = ButtonKind.Ghost)
            Spacer(Modifier.width(8.dp))
            CompactButton("以后都允许", { onChoice(UploadChoice.Always) }, kind = ButtonKind.Ghost)
            Spacer(Modifier.width(8.dp))
            CompactButton("就这一次", { onChoice(UploadChoice.Once) })
        }
    }
}

// ── 拍照认菜结果 ──

private val PORTION_OPTIONS = listOf(
    0.5 to "半份",
    1.0 to "一份",
    1.5 to "一份半",
    2.0 to "两份",
)

@Composable
fun DishResultDialog(
    state: DishDialogState,
    onCancel: () -> Unit,
    onConfirm: (List<Pair<Dish, Double>>) -> Unit,
) {
    val checked = remember(state) {
        mutableStateListOf<Boolean>().also { list -> repeat(state.dishes.size) { list.add(true) } }
    }
    val portions = remember(state) {
        mutableStateListOf<Double>().also { list -> repeat(state.dishes.size) { list.add(1.0) } }
    }

    AppDialog(onDismiss = onCancel, maxWidth = 460.dp) {
        DialogTitle("识别结果")
        val shape = RoundedCornerShape(8.dp)
        PhotoThumb(
            dataUrl = state.previewThumb,
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(shape)
                .border(1.dp, AppColors.Line, shape),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.height(10.dp))
        state.dishes.forEachIndexed { index, dish ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = checked.getOrElse(index) { true },
                    onCheckedChange = { checked[index] = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = AppColors.Accent,
                        uncheckedColor = AppColors.Muted,
                        checkmarkColor = androidx.compose.ui.graphics.Color.White,
                    ),
                )
                Column(Modifier.weight(1f).padding(start = 2.dp)) {
                    Text(
                        text = dish.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppColors.Text,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (dish.portion.isNotBlank()) "${dish.kcal} kcal · ${dish.portion}" else "${dish.kcal} kcal",
                        fontSize = 12.sp,
                        color = AppColors.TextSub,
                    )
                }
                Spacer(Modifier.width(8.dp))
                CompactSelect(
                    options = PORTION_OPTIONS,
                    selected = portions.getOrElse(index) { 1.0 },
                    onSelect = { portions[index] = it },
                    modifier = Modifier.width(92.dp),
                )
            }
        }
        HintText(
            "份量由你定，模型只负责认菜。热量是模型的估算，别当实测。",
            modifier = Modifier.padding(top = 8.dp),
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            CompactButton("取消", onCancel, kind = ButtonKind.Ghost)
            Spacer(Modifier.width(8.dp))
            CompactButton("全部加入", {
                val selected = state.dishes.indices
                    .filter { checked.getOrElse(it) { true } }
                    .map { state.dishes[it] to portions.getOrElse(it) { 1.0 } }
                onConfirm(selected)
            })
        }
    }
}

// ── 看大图 ──

@Composable
fun ImagePreviewDialog(
    dataUrl: String,
    onClose: () -> Unit,
) {
    val bitmap: ImageBitmap? = remember(dataUrl) { decodeDataUrl(dataUrl) }
    AppDialog(onDismiss = onClose, maxWidth = 520.dp) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "照片",
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Fit,
            )
        } else {
            Text("照片已经不在了", fontSize = 14.sp, color = AppColors.Muted)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            CompactButton("关掉", onClose, kind = ButtonKind.Ghost)
        }
    }
}
