package com.ruipangpang.weightlog.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import com.ruipangpang.weightlog.R
import com.ruipangpang.weightlog.ui.ChatRole
import com.ruipangpang.weightlog.ui.MainViewModel
import com.ruipangpang.weightlog.ui.theme.AppColors
import kotlinx.coroutines.launch

private val QUICK_QUESTIONS = listOf(
    "今天吃得怎样？",
    "热量缺口多少？",
    "体重趋势怎么样",
    "练什么合适？",
)

/**
 * 「锐胖胖」AI 助手入口：可拖拽悬浮球（松手自动吸附左右边缘）+ compact 毛玻璃聊天小窗。
 * 层级位于底栏之上、各页面内容之上；键盘弹出时通过 imePadding 自动避让。
 */
@Composable
fun FloatingAssistant(vm: MainViewModel) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenW = with(density) { maxWidth.toPx() }
        val screenH = with(density) { maxHeight.toPx() }
        val ballSizePx = with(density) { 56.dp.toPx() }
        val edgePx = with(density) { 12.dp.toPx() }
        val topLimitPx = with(density) { 70.dp.toPx() }
        val bottomReservePx = with(density) { 108.dp.toPx() }

        val animX = remember { androidx.compose.animation.core.Animatable(screenW - ballSizePx - edgePx) }
        val animY = remember { androidx.compose.animation.core.Animatable(screenH * 0.62f) }
        var initialized by remember { mutableStateOf(false) }
        var totalDrag by remember { mutableFloatStateOf(0f) }

        // 初始放在右下（底部导航上方）；旋转或尺寸变化时保证不跑出屏幕
        LaunchedEffect(screenW, screenH) {
            if (!initialized) {
                animX.snapTo(screenW - ballSizePx - edgePx)
                animY.snapTo(screenH - bottomReservePx - ballSizePx - with(density) { 28.dp.toPx() })
                initialized = true
            } else {
                val maxX = (screenW - ballSizePx - edgePx).coerceAtLeast(edgePx)
                val maxY = (screenH - bottomReservePx - ballSizePx).coerceAtLeast(topLimitPx)
                animX.snapTo(animX.value.coerceIn(edgePx, maxX))
                animY.snapTo(animY.value.coerceIn(topLimitPx, maxY))
            }
        }

        // 展开小窗时隐藏悬浮球，收起或关闭时带回弹动画回来
        AnimatedVisibility(
            visible = !vm.assistantVisible && initialized,
            modifier = Modifier.offset { IntOffset(animX.value.toInt(), animY.value.toInt()) },
            enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.7f, animationSpec = spring(dampingRatio = 0.7f)),
            exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.7f),
        ) {
            var ballPressed by remember { mutableStateOf(false) }
            val scale by animateFloatAsState(
                targetValue = if (ballPressed) 0.92f else 1f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium),
                label = "ballScale",
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(16.dp, CircleShape, clip = false, ambientColor = AppColors.Primary.copy(alpha = 0.3f), spotColor = AppColors.Primary)
                    .clip(CircleShape)
                    .background(AppColors.PrimaryGradient)
                    .border(2.dp, ColorWhite.copy(alpha = 0.92f), CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { vm.openAssistant() },
                    )
                    .pointerInput(screenW, screenH) {
                        detectDragGestures(
                            onDragStart = { totalDrag = 0f; ballPressed = true },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                totalDrag += dragAmount.getDistance()
                                val maxX = (screenW - ballSizePx - edgePx).coerceAtLeast(edgePx)
                                val maxY = (screenH - bottomReservePx - ballSizePx).coerceAtLeast(topLimitPx)
                                scope.launch {
                                    animX.snapTo((animX.value + dragAmount.x).coerceIn(edgePx, maxX))
                                    animY.snapTo((animY.value + dragAmount.y).coerceIn(topLimitPx, maxY))
                                }
                            },
                            onDragCancel = { ballPressed = false },
                            onDragEnd = {
                                ballPressed = false
                                // 松手吸附到较近的一侧屏幕边缘（弹簧过渡）
                                val maxX = (screenW - ballSizePx - edgePx).coerceAtLeast(edgePx)
                                val targetX = if (animX.value + ballSizePx / 2f < screenW / 2f) edgePx else maxX
                                scope.launch {
                                    animX.animateTo(
                                        targetX,
                                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                                    )
                                }
                            },
                        )
                    }
                    .graphicsLayer { scaleX = scale; scaleY = scale },
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(R.drawable.ic_spark, "锐胖胖 AI 助手", modifier = Modifier.size(28.dp), tint = ColorWhite)
                // 右下角状态小圆点
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(2.dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(if (vm.aiInfo?.enabled == true) AppColors.Good else AppColors.GoldSoft)
                        .border(2.dp, ColorWhite, CircleShape),
                )
            }
        }

        // compact 聊天小窗：锚点右下角展开
        AnimatedVisibility(
            visible = vm.assistantVisible,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .imePadding()
                .padding(end = 12.dp, bottom = 96.dp),
            enter = fadeIn(tween(160)) + scaleIn(
                initialScale = 0.86f,
                transformOrigin = TransformOrigin(1f, 1f),
                animationSpec = spring(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow),
            ) + slideInVertically { with(density) { 24.dp.roundToPx() } },
            exit = fadeOut(tween(140)) + scaleOut(
                targetScale = 0.9f,
                transformOrigin = TransformOrigin(1f, 1f),
                animationSpec = tween(150),
            ),
        ) {
            val panelHeight = (maxHeight * 0.56f).coerceIn(330.dp, 440.dp)
            CompactChatPanel(
                vm = vm,
                panelHeight = panelHeight,
                onCollapse = { vm.collapseAssistant() },
                onClose = { vm.closeAssistant() },
            )
        }
    }
}

private val ColorWhite = androidx.compose.ui.graphics.Color.White

@Composable
private fun CompactChatPanel(
    vm: MainViewModel,
    panelHeight: androidx.compose.ui.unit.Dp,
    onCollapse: () -> Unit,
    onClose: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val aiEnabled = vm.aiInfo?.enabled == true
    val shape = RoundedCornerShape(26.dp)

    Surface(
        modifier = Modifier
            .fillMaxWidth(0.93f)
            .widthIn(max = 356.dp)
            .height(panelHeight)
            .shadow(24.dp, shape, clip = false, ambientColor = AppColors.Primary.copy(alpha = 0.16f), spotColor = AppColors.Primary.copy(alpha = 0.12f)),
        shape = shape,
        color = AppColors.GlassStrong,
        border = androidx.compose.foundation.BorderStroke(1.dp, AppColors.HighlightBorder),
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
            // 头部：头像 + 名称 + 当前状态 + 收起/关闭
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(AppColors.PrimaryGradient),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(R.drawable.ic_spark, null, modifier = Modifier.size(20.dp), tint = ColorWhite)
                }
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("锐胖胖", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AppColors.Text, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        vm.chatSending -> AppColors.GoldSoft
                                        aiEnabled -> AppColors.Good
                                        else -> AppColors.TextMuted
                                    }
                                )
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = when {
                                vm.chatSending -> "正在思考…"
                                aiEnabled -> "AI 在线 · 今日 ${vm.aiInfo?.usedToday ?: 0}/${vm.aiInfo?.dailyLimit ?: 20}"
                                else -> "本地模式 · 不联网"
                            },
                            fontSize = 10.sp,
                            color = AppColors.TextMuted,
                            maxLines = 1,
                        )
                    }
                }
                CircleIconButton(
                    iconRes = R.drawable.ic_tune,
                    onClick = { vm.openAi() },
                    size = 30.dp,
                    tint = AppColors.TextSub,
                    background = AppColors.PrimaryLight,
                    contentDescription = "AI 设置",
                )
                Spacer(Modifier.width(4.dp))
                CircleIconButton(
                    iconRes = R.drawable.ic_minus,
                    onClick = onCollapse,
                    size = 30.dp,
                    tint = AppColors.TextSub,
                    background = Color(0x80FFF4EA),
                    contentDescription = "收起",
                )
                Spacer(Modifier.width(4.dp))
                CircleIconButton(
                    iconRes = R.drawable.ic_close,
                    onClick = onClose,
                    size = 30.dp,
                    tint = AppColors.TextSub,
                    background = Color(0x80FFF4EA),
                    contentDescription = "关闭",
                )
            }

            // 快捷问题
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QUICK_QUESTIONS.forEach { q ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (vm.chatSending) AppColors.Line else AppColors.PrimaryLight)
                            .clickable(enabled = !vm.chatSending) { vm.sendChat(q) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        Text(q, fontSize = 11.sp, color = AppColors.PrimaryDark, maxLines = 1)
                    }
                }
            }

            // 消息流
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 2.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
            ) {
                items(vm.chatMessages, key = { it.id }) { msg ->
                    MessageBubble(msg)
                }
                if (vm.chatSending) {
                    item(key = "typing") {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AppColors.Primary)
                            Spacer(Modifier.width(6.dp))
                            Text("锐胖胖正在输入…", fontSize = 11.sp, color = AppColors.TextMuted)
                        }
                    }
                }
            }

            LaunchedEffect(vm.chatMessages.size, vm.chatSending) {
                val target = vm.chatMessages.size + (if (vm.chatSending) 0 else -1)
                if (target >= 0 && vm.chatMessages.isNotEmpty()) {
                    listState.animateScrollToItem(target.coerceAtMost((vm.chatMessages.size - 1)))
                }
            }

            // 输入框 + 发送按钮
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CompactField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = if (aiEnabled) "和锐胖胖聊点什么…" else "问点什么（本地回答）…",
                    height = 42.dp,
                    fontSize = 13.sp,
                    imeAction = ImeAction.Send,
                    onImeAction = {
                        if (input.isNotBlank() && !vm.chatSending) {
                            vm.sendChat(input)
                            input = ""
                        }
                    },
                )
                Spacer(Modifier.width(8.dp))
                val canSend = input.isNotBlank() && !vm.chatSending
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .then(if (canSend) Modifier.background(AppColors.PrimaryGradient) else Modifier.background(AppColors.PrimarySoft))
                        .clickable(enabled = canSend) {
                            vm.sendChat(input)
                            input = ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(R.drawable.ic_send, "发送", modifier = Modifier.size(19.dp), tint = ColorWhite)
                }
            }
        }
    }
}

@Composable
private fun MessageBubble(msg: com.ruipangpang.weightlog.ui.ChatMessage) {
    val isUser = msg.role == ChatRole.User
    if (isUser) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            Box(
                modifier = Modifier
                    .widthIn(max = 240.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp))
                    .background(AppColors.PrimaryGradient)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text(msg.text, fontSize = 13.sp, lineHeight = 19.sp, color = ColorWhite)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Box(
                modifier = Modifier.size(24.dp).clip(CircleShape).background(AppColors.PrimaryLight),
                contentAlignment = Alignment.Center,
            ) {
                AppIcon(R.drawable.ic_spark, null, modifier = Modifier.size(14.dp), tint = AppColors.PrimaryDark)
            }
            Spacer(Modifier.width(6.dp))
            Column(
                modifier = Modifier
                    .widthIn(max = 252.dp)
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                    .background(Color(0xFAF7F5F2))
                    .border(1.dp, AppColors.HighlightBorder, RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                    .padding(horizontal = 11.dp, vertical = 8.dp),
            ) {
                if (msg.note.isNotEmpty()) {
                    Text(msg.note, fontSize = 10.sp, lineHeight = 14.sp, color = AppColors.Warn, modifier = Modifier.padding(bottom = 4.dp))
                }
                Text(msg.text, fontSize = 12.5.sp, lineHeight = 19.sp, color = AppColors.TextSoft)
                if (msg.isLocal) {
                    Text("本地数据参考", fontSize = 9.sp, color = AppColors.TextMuted, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }
}

