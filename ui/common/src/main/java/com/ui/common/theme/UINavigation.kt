package com.ui.common.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ui.common.UIAvatar
import com.ui.common.pageInsetsBottom

/** 一级页面底部预留空间，避免列表末尾被悬浮底栏遮挡。 */
val UIFloatingBottomBarHeight = 92.dp

data class UIBottomNavItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
)

data class UIUnderlineTabItem(
    val key: String,
    val label: String,
    val count: Int? = null,
)

/**
 * 底部悬浮统一玻璃胶囊导航栏 + 中央微光 `+` 主按钮。
 *
 * 将 4 个一级页面收拢在一条完整通透的胶囊坞里，彻底避免列表中文字从图标缝隙中碎裂穿出；
 * 中央悬浮圆钮以轻微抬升锚定视觉重心。
 */
@Composable
fun UIFloatingBottomBar(
    items: List<UIBottomNavItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onCenterAction: () -> Unit,
    modifier: Modifier = Modifier,
    centerContentDescription: String = "新建",
) {
    val leftItems = items.take(2)
    val rightItems = items.drop(2).take(2)
    val bottomFade = UIGradientBottom
    val dockShape = RoundedCornerShape(26.dp)
    val highlightColor = UIGlassHighlight

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        bottomFade.copy(alpha = 0.56f),
                        bottomFade.copy(alpha = 0.92f)
                    )
                )
            )
            .pageInsetsBottom()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 14.dp,
                        shape = dockShape,
                        clip = false,
                        ambientColor = UIShadowSoft,
                        spotColor = UIShadowSoft
                    )
                    .clip(dockShape)
                    .background(UIGlassBar)
                    .border(0.85.dp, UIGlassStroke, dockShape)
                    .drawWithContent {
                        drawContent()
                        val inset = 22.dp.toPx()
                        val y = 0.85.dp.toPx()
                        if (size.width > inset * 2f) {
                            drawLine(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, highlightColor, Color.Transparent),
                                    startX = inset,
                                    endX = size.width - inset
                                ),
                                start = Offset(inset, y),
                                end = Offset(size.width - inset, y),
                                strokeWidth = 0.9.dp.toPx()
                            )
                        }
                    }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                leftItems.forEach { item ->
                    BottomNavOrb(
                        item = item,
                        selected = item.key == selectedKey,
                        onClick = { onSelect(item.key) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.width(66.dp))

                rightItems.forEach { item ->
                    BottomNavOrb(
                        item = item,
                        selected = item.key == selectedKey,
                        onClick = { onSelect(item.key) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            CenterActionOrb(
                contentDescription = centerContentDescription,
                onClick = onCenterAction,
                modifier = Modifier.offset(y = (-6).dp)
            )
        }
    }
}

@Composable
private fun BottomNavOrb(
    item: UIBottomNavItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val bgColor by animateColorAsState(
        targetValue = if (selected) {
            if (UIIsStarryTheme) {
                Color(0x3838BDF8)
            } else {
                UIFriendBarTagBgBlue.copy(alpha = if (UIIsDarkTheme) 0.90f else 0.94f)
            }
        } else {
            Color.Transparent
        },
        animationSpec = tween(180),
        label = "navOrbBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) {
            if (UIIsStarryTheme) Color(0x557DD3FC) else UIFriendBarTagTextBlue.copy(alpha = 0.28f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(180),
        label = "navOrbBorder"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) {
            if (UIIsStarryTheme) Color(0xFF7DD3FC) else UIFriendBarTagTextBlue
        } else {
            UIFriendBarItemMetaColor
        },
        animationSpec = tween(180),
        label = "navOrbContent"
    )

    Column(
        modifier = modifier
            .padding(horizontal = 2.dp)
            .clip(shape)
            .background(bgColor, shape)
            .border(0.75.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.label,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = item.label,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CenterActionOrb(
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(54.dp)
            .shadow(
                elevation = 14.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = UIBlobBlue,
                spotColor = UIBlobBlue
            )
            .clip(CircleShape)
            .background(UIActionBrush, CircleShape)
            .border(1.5.dp, Color.White.copy(alpha = if (UIIsDarkTheme) 0.34f else 0.65f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(26.dp)
        )
    }
}

/**
 * 极简无框文字标签栏：选中项加粗 + 动态居中胶囊底标 + 等宽数字计数。
 */
@Composable
fun UIUnderlineTabs(
    tabs: List<UIUnderlineTabItem>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 20.dp,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEach { tab ->
            val selected = tab.key == selectedKey
            val interactionSource = remember { MutableInteractionSource() }
            val textColor by animateColorAsState(
                targetValue = if (selected) UIFriendBarTitleColor else UIFriendBarItemMetaColor,
                animationSpec = tween(180),
                label = "tabTextColor"
            )
            val indicatorWidth by animateDpAsState(
                targetValue = if (selected) 24.dp else 0.dp,
                animationSpec = tween(200),
                label = "tabIndicatorWidth"
            )

            Column(
                modifier = Modifier
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = { onSelect(tab.key) }
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = tab.label,
                        fontSize = 14.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = textColor,
                        maxLines = 1
                    )
                    if (tab.count != null) {
                        Text(
                            text = tab.count.toString(),
                            style = TextStyle(
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                                color = if (selected) UIFriendBarTagTextBlue else UIFriendBarItemMetaColor.copy(alpha = 0.78f)
                            ),
                            maxLines = 1
                        )
                    }
                }
                Spacer(Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .width(indicatorWidth)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) UIActionBrush else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
                )
            }
        }
    }
}

/**
 * 悬浮圆形图标按钮：用于顶栏、沉浸式详情页返回/菜单、搜索入口等。
 */
@Composable
fun UICircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 38.dp,
    tint: Color = UIFriendBarTitleColor,
    containerColor: Color = UIGlassSurfaceStrong,
    borderColor: Color = UIGlassStroke,
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(2.dp, CircleShape, clip = false, ambientColor = UIShadowSoft, spotColor = UIShadowSoft)
            .clip(CircleShape)
            .background(containerColor, CircleShape)
            .border(0.85.dp, borderColor, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * 一级页面简洁顶栏：左侧我的头像 + 清晰页面大标题 + 右侧极简图标按钮。
 */
@Composable
fun UIHomeHeaderBar(
    title: String,
    userAvatarPath: String?,
    onAvatarClick: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(UIActionBrush)
                .padding(1.5.dp)
                .clip(CircleShape)
                .background(UIGlassSurfaceStrong)
                .clickable(onClick = onAvatarClick),
            contentAlignment = Alignment.Center
        ) {
            UIAvatar(
                name = "我",
                avatarPath = userAvatarPath,
                size = 37.dp,
                shape = CircleShape,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.4).sp,
            color = UIFriendBarTitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )
    }
}
