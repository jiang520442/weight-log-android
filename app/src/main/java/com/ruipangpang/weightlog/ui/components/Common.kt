package com.ruipangpang.weightlog.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruipangpang.weightlog.ui.theme.AppColors
import java.util.Locale

// ── 数字格式化（对应 web/app.js 的 fmt / signed）──

fun fmt(value: Double?, digits: Int = 0): String {
    if (value == null) return "—"
    return String.format(Locale.US, "%.${digits}f", value)
}

fun signed(value: Double?, digits: Int = 1): String {
    if (value == null) return "—"
    val text = String.format(Locale.US, "%.${digits}f", value)
    return if (value > 0) "+$text" else text
}

/** data:image/jpeg;base64,... → Bitmap。 */
fun decodeDataUrl(dataUrl: String): ImageBitmap? {
    if (dataUrl.isEmpty()) return null
    return try {
        val comma = dataUrl.indexOf(',')
        if (comma < 0) return null
        val bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}

// ── 通用小控件：紧凑风格，贴近桌面端的 32px 输入框与按钮 ──

enum class ButtonKind { Primary, Ghost, Plain }

@Composable
fun CompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(8.dp)
    val height = if (kind == ButtonKind.Plain) 36.dp else 40.dp
    val contentColor = when (kind) {
        ButtonKind.Primary -> Color.White
        ButtonKind.Ghost -> AppColors.Accent
        ButtonKind.Plain -> AppColors.Muted
    }
    val bg = when (kind) {
        ButtonKind.Primary -> if (enabled) AppColors.Accent else AppColors.Accent.copy(alpha = 0.4f)
        ButtonKind.Ghost -> Color.White
        ButtonKind.Plain -> Color.Transparent
    }
    val border = when (kind) {
        ButtonKind.Primary -> null
        ButtonKind.Ghost -> BorderStroke(1.dp, AppColors.GhostBorder)
        ButtonKind.Plain -> null
    }
    Box(
        modifier = modifier
            .height(height)
            .clip(shape)
            .background(bg)
            .then(if (border != null) Modifier.border(border, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.45f),
            maxLines = 1,
        )
    }
}

@Composable
fun CompactField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    textAlign: TextAlign = TextAlign.Start,
    fontSize: TextUnit = 14.sp,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    height: Dp = 40.dp,
) {
    val shape = RoundedCornerShape(8.dp)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        textStyle = TextStyle(
            fontSize = fontSize,
            color = if (enabled) AppColors.Text else AppColors.Muted,
            textAlign = textAlign,
        ),
        cursorBrush = SolidColor(AppColors.Accent),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onImeAction?.invoke() },
            onGo = { onImeAction?.invoke() },
            onSend = { onImeAction?.invoke() },
        ),
        modifier = modifier.height(height),
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(if (enabled) Color.White else AppColors.FieldDisabled)
                    .border(1.dp, AppColors.Line, shape)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        color = AppColors.Muted.copy(alpha = 0.85f),
                        fontSize = fontSize,
                        maxLines = 1,
                    )
                }
                inner()
            }
        },
    )
}

@Composable
fun <T> CompactSelect(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selected }?.second ?: selected?.toString() ?: ""
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.height(40.dp)) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(if (enabled) Color.White else AppColors.FieldDisabled)
                .border(1.dp, AppColors.Line, shape)
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedLabel,
                fontSize = 14.sp,
                color = if (enabled) AppColors.Text else AppColors.Muted,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            Text("▾", fontSize = 12.sp, color = AppColors.Muted)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, label) ->
                DropdownMenuItem(
                    text = { Text(label, fontSize = 14.sp, color = AppColors.Text) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

/** 卡片：白底、1dp 边线、10dp 圆角、灰色小标题，与桌面端 .card 一致。 */
@Composable
fun SectionCard(
    title: String?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = AppColors.Card,
        border = BorderStroke(1.dp, AppColors.Line),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            if (title != null) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    letterSpacing = 0.6.sp,
                    color = AppColors.Muted,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            content()
        }
    }
}

/** 表单行：标签 + 输入框竖排。 */
@Composable
fun LabeledField(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Text(label, fontSize = 12.sp, color = AppColors.Muted, modifier = Modifier.padding(bottom = 4.dp))
        content()
    }
}

@Composable
fun ThinDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = AppColors.Divider)
}

/** 提示小字。 */
@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(text = text, fontSize = 12.sp, lineHeight = 17.sp, color = AppColors.Muted, modifier = modifier)
}

/** 选择型小标签（弹窗、部分选择用），对应桌面端的 select 选项。 */
@Composable
fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(if (selected) AppColors.Accent else Color.White)
            .border(1.dp, if (selected) AppColors.Accent else AppColors.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            color = if (selected) Color.White else AppColors.Text,
            maxLines = 1,
        )
    }
}

/** 照片缩略图/预览：data URL → Bitmap。 */
@Composable
fun PhotoThumb(
    dataUrl: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val bitmap = remember(dataUrl) { decodeDataUrl(dataUrl) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
        )
    } else {
        Box(modifier.background(AppColors.Grid))
    }
}
