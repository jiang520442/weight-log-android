package com.ruipangpang.weightlog.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruipangpang.weightlog.ui.theme.AppColors
import java.util.Locale

// ── 数字格式化 ──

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

// ── 矢量单色图标（统一 tint 着色）──

@Composable
fun AppIcon(
    resId: Int,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = AppColors.TextSub,
) {
    Icon(
        painter = painterResource(id = resId),
        contentDescription = contentDescription,
        modifier = modifier,
        tint = tint,
    )
}

// ── 动效：按压微缩放（120~150ms 弹簧回弹）──

@Composable
fun rememberPressScale(interactionSource: MutableInteractionSource): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    return scale
}

// ── 背景：暖白渐变铺底 + 柔焦橙金色光斑（毛玻璃的视觉底图）──

@Composable
fun PageBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize().background(AppColors.BackdropGradient)) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x55FFD2A6), Color(0x00FFD2A6)),
                    center = Offset(size.width * 0.92f, size.height * 0.1f),
                    radius = size.width * 0.62f,
                ),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.92f, size.height * 0.1f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x3DFFB980), Color(0x00FFB980)),
                    center = Offset(size.width * 0.06f, size.height * 0.48f),
                    radius = size.width * 0.58f,
                ),
                radius = size.width * 0.58f,
                center = Offset(size.width * 0.06f, size.height * 0.48f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x4DFFCFA3), Color(0x00FFCFA3)),
                    center = Offset(size.width * 0.88f, size.height * 0.9f),
                    radius = size.width * 0.65f,
                ),
                radius = size.width * 0.65f,
                center = Offset(size.width * 0.88f, size.height * 0.9f),
            )
        }
        content()
    }
}

// ── 毛玻璃卡片五层配方：半透明底 + 1dp 白高光描边 + 大圆角 + 暖橙柔影 + 内边距 ──

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(24.dp),
    glassColor: Color = AppColors.GlassMedium,
    elevation: Dp = 8.dp,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                clip = false,
                ambientColor = AppColors.GlassShadow,
                spotColor = AppColors.GlassShadow,
            )
            .fillMaxWidth(),
        shape = shape,
        color = glassColor,
        border = BorderStroke(1.dp, AppColors.HighlightBorder),
    ) {
        Column(Modifier.padding(contentPadding), content = content)
    }
}

/** 带标题栏的玻璃卡片：图标徽章 + 标题 + 副标题 + 右侧操作槽。 */
@Composable
fun SectionCard(
    title: String?,
    modifier: Modifier = Modifier,
    iconRes: Int? = null,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassCard(modifier = modifier) {
        if (title != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (iconRes != null) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(AppColors.PrimaryLight),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppIcon(iconRes, null, modifier = Modifier.size(18.dp), tint = AppColors.PrimaryDark)
                    }
                    Spacer(Modifier.width(10.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.Text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            color = AppColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (trailing != null) trailing()
            }
        }
        content()
    }
}

// ── 按钮：135° 橙色渐变主按钮 / 玻璃次按钮 / 文字按钮 ──

enum class ButtonKind { Primary, Ghost, Plain }

@Composable
fun CompactButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(14.dp)
    val height = if (kind == ButtonKind.Plain) 38.dp else 44.dp
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)

    val contentColor = when (kind) {
        ButtonKind.Primary -> Color.White
        ButtonKind.Ghost -> AppColors.PrimaryDark
        ButtonKind.Plain -> AppColors.TextSub
    }
    val bgModifier = when (kind) {
        ButtonKind.Primary -> if (enabled) Modifier.background(AppColors.PrimaryGradient) else Modifier.background(AppColors.PrimarySoft)
        ButtonKind.Ghost -> Modifier.background(AppColors.GlassStrong)
        ButtonKind.Plain -> Modifier.background(Color.Transparent)
    }
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(height)
            .clip(shape)
            .then(bgModifier)
            .then(if (kind == ButtonKind.Ghost) Modifier.border(1.dp, AppColors.PrimarySoft, shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = if (enabled) contentColor else AppColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 纯图标圆形按钮。 */
@Composable
fun CircleIconButton(
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    tint: Color = AppColors.TextSub,
    background: Color = AppColors.GlassStrong,
    contentDescription: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(size)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, AppColors.HighlightBorder, CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(iconRes, contentDescription, modifier = Modifier.size(size * 0.5f), tint = tint)
    }
}

// ── 输入框与下拉选择：圆角 14dp、暖白填充、聚焦橙色描边 ──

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
    height: Dp = 44.dp,
) {
    val shape = RoundedCornerShape(14.dp)
    var focused by remember { mutableStateOf(false) }

    // 使用 TextFieldValue 版本并保留内部 composition / selection，避免外部状态刷新（如状态提示自动消失）
    // 覆盖正在输入中的拼音或英文组词缓冲（真机百度输入法 vivo 版实测 String 重载会导致输入丢失）。
    var fieldValue by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    LaunchedEffect(value) {
        if (value != fieldValue.text) {
            fieldValue = fieldValue.copy(text = value, selection = TextRange(value.length), composition = null)
        }
    }

    BasicTextField(
        value = fieldValue,
        onValueChange = { next ->
            fieldValue = next
            if (next.text != value) onValueChange(next.text)
        },
        enabled = enabled,
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        textStyle = TextStyle(
            fontSize = fontSize,
            color = if (enabled) AppColors.Text else AppColors.TextMuted,
            textAlign = textAlign,
        ),
        cursorBrush = SolidColor(AppColors.Primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(
            onDone = { onImeAction?.invoke() },
            onGo = { onImeAction?.invoke() },
            onSend = { onImeAction?.invoke() },
        ),
        modifier = modifier.height(height).onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(if (enabled) AppColors.Card else AppColors.FieldDisabled)
                    .border(
                        width = if (focused) 1.5.dp else 1.dp,
                        color = if (focused) AppColors.Primary else AppColors.Line,
                        shape = shape,
                    )
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        color = AppColors.TextMuted,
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
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.height(44.dp)) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(if (enabled) AppColors.Card else AppColors.FieldDisabled)
                .border(1.dp, AppColors.Line, shape)
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = selectedLabel,
                fontSize = 14.sp,
                color = if (enabled) AppColors.Text else AppColors.TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            AppIcon(com.ruipangpang.weightlog.R.drawable.ic_chevron_down, null, modifier = Modifier.size(16.dp), tint = AppColors.TextMuted)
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

// ── 标签胶囊 / 分隔线 / 提示 ──

@Composable
fun StatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = AppColors.PrimaryDark,
    background: Color = AppColors.PrimaryLight,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = color, maxLines = 1)
    }
}

@Composable
fun ChoiceChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(13.dp)
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .height(38.dp)
            .clip(shape)
            .background(if (selected) Brush.linearGradient(listOf(Color(0xFFFF9A3D), Color(0xFFFF6A00))) else SolidColor(Color(0xFFF7F4F0)))
            .then(if (selected) Modifier.border(1.dp, AppColors.Primary, shape) else Modifier)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) Color.White else AppColors.TextSub,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun LabeledField(label: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Text(label, fontSize = 12.sp, color = AppColors.TextSub, modifier = Modifier.padding(bottom = 6.dp))
        content()
    }
}

@Composable
fun ThinDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = AppColors.Divider)
}

@Composable
fun HintText(text: String, modifier: Modifier = Modifier) {
    Text(text = text, fontSize = 12.sp, lineHeight = 17.sp, color = AppColors.TextMuted, modifier = modifier)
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
        Box(modifier.background(AppColors.PrimaryLight))
    }
}
