package com.ruipangpang.weightlog.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.graphics.Color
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
 * - 半透明暖白玻璃底 + 1dp 高光白边 + 暖橙柔影；
 * - 每项独立胶囊背景平滑变色过渡 + 图标弹簧缩放；
 * - 高度 heightIn 自适应内容：1.3 倍及以上系统字体下状态小字不被裁切；
 * - 每项包含图标、标题与实时状态小字。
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, barShape, clip = false, ambientColor = AppColors.GlassShadow, spotColor = AppColors.GlassShadow)
            .clip(barShape)
            .background(AppColors.GlassStrong)
            .border(1.dp, AppColors.HighlightBorder, barShape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            val selected = index == selectedIndex
            val pillBg by animateColorAsState(
                targetValue = if (selected) AppColors.PrimaryLight else Color.Transparent,
                animationSpec = tween(240),
                label = "navPillBg",
            )
            val pillBorder by animateColorAsState(
                targetValue = if (selected) AppColors.PrimarySoft.copy(alpha = 0.75f) else Color.Transparent,
                animationSpec = tween(240),
                label = "navPillBorder",
            )
            val iconScale by animateFloatAsState(
                targetValue = if (selected) 1f else 0.95f,
                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
                label = "navIconScale",
            )
            val tint = if (selected) AppColors.PrimaryDark else AppColors.TextMuted

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp)
                    .heightIn(min = 64.dp)
                    .clip(pillShape)
                    .background(pillBg)
                    .border(1.dp, pillBorder, pillShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(index) },
                    )
                    .padding(horizontal = 2.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box {
                    AppIcon(
                        item.iconRes,
                        item.label,
                        modifier = Modifier.size(21.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                        tint = tint,
                    )
                    if (item.hasAlert) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(AppColors.Primary),
                        )
                    }
                }
                Spacer(Modifier.size(3.dp))
                Text(
                    text = item.label,
                    fontSize = 11.5.sp,
                    lineHeight = 14.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) AppColors.PrimaryDark else AppColors.TextSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.status,
                    fontSize = 9.5.sp,
                    lineHeight = 12.sp,
                    color = if (selected) AppColors.PrimaryDark.copy(alpha = 0.88f) else AppColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
