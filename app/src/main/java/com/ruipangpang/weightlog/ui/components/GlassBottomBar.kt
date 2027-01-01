package com.ruipangpang.weightlog.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ruipangpang.weightlog.ui.theme.AppColors

data class NavItem(
    val label: String,
    val iconRes: Int,
    val status: String,
    val hasAlert: Boolean = false,
)

/**
 * 酷安式灵动毛玻璃底部导航：
 * - 半透明暖白玻璃底（GlassStrong）+ 1dp 高光白边 + 橙色柔影；
 * - 当前选中项背后有弹簧滑动的橙色浅底胶囊（300~420ms spring 曲线）；
 * - 每项包含：单色图标 + 标题 + 实时状态小字（未选中也有状态反馈）。
 */
@Composable
fun GlassBottomBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val barShape = RoundedCornerShape(28.dp)
    val pillShape = RoundedCornerShape(22.dp)
    val count = items.size.coerceAtLeast(1)
    val springSpec = spring<Float>(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(76.dp)
            .shadow(14.dp, barShape, clip = false, ambientColor = AppColors.GlassShadow, spotColor = AppColors.GlassShadow)
            .clip(barShape)
            .background(AppColors.GlassStrong)
            .border(1.dp, AppColors.HighlightBorder, barShape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
    ) {
        val itemWidthPx = constraints.maxWidth / count.toFloat()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val targetX = with(density) { itemWidthPx.toDp() } * selectedIndex
        val animatedX by animateFloatAsState(
            targetValue = targetX.value,
            animationSpec = springSpec,
            label = "navPillX",
        )

        // 弹簧滑块背景
        Box(
            modifier = Modifier
                .offset(x = animatedX.dp, y = 0.dp)
                .width(with(density) { itemWidthPx.toDp() })
                .fillMaxHeight()
                .clip(pillShape)
                .background(AppColors.PrimaryLight)
                .border(1.dp, AppColors.PrimarySoft.copy(alpha = 0.7f), pillShape),
        )

        Row(Modifier.fillMaxSize()) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val tint = if (selected) AppColors.PrimaryDark else AppColors.TextMuted
                val itemScale by animateFloatAsState(
                    targetValue = if (selected) 1f else 0.96f,
                    animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                    label = "navIconScale",
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(pillShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(index) },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Box {
                        AppIcon(
                            item.iconRes,
                            item.label,
                            modifier = Modifier.size(22.dp).graphicsLayer { scaleX = itemScale; scaleY = itemScale },
                            tint = tint,
                        )
                        if (item.hasAlert) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 2.dp, y = (-1).dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(AppColors.Primary),
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = item.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) AppColors.PrimaryDark else AppColors.TextSub,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.status,
                        fontSize = 9.5.sp,
                        color = if (selected) AppColors.PrimaryDark.copy(alpha = 0.85f) else AppColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
