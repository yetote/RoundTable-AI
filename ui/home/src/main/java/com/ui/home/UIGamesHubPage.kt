package com.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ui.common.pageInsetsTop
import com.ui.common.theme.UIActionBrush
import com.ui.common.theme.UIBlobBlue
import com.ui.common.theme.UIFieldFill
import com.ui.common.theme.UIFloatingBottomBarHeight
import com.ui.common.theme.UIFriendBarCreateButtonText
import com.ui.common.theme.UIFriendBarItemMetaColor
import com.ui.common.theme.UIFriendBarItemSubtitleColor
import com.ui.common.theme.UIFriendBarOnlineGreen
import com.ui.common.theme.UIFriendBarSubtitleColor
import com.ui.common.theme.UIFriendBarTagBgBlue
import com.ui.common.theme.UIFriendBarTitleColor
import com.ui.common.theme.UIGlassStroke
import com.ui.common.theme.UIGlassSurfaceStrong
import com.ui.common.theme.UIGradientBackground
import com.ui.common.theme.UIHomeHeaderBar
import com.ui.common.theme.UIIsStarryTheme
import com.ui.common.theme.UIRadiusCard
import com.ui.common.theme.uiCard

@Composable
fun UIGamesHubPage(
    userAvatarPath: String?,
    onPickUserAvatar: () -> Unit,
    werewolfActiveCount: Int,
    werewolfTotalCount: Int,
    undercoverActiveCount: Int,
    undercoverTotalCount: Int,
    clocktowerActiveCount: Int = 0,
    clocktowerTotalCount: Int = 0,
    onOpenWerewolf: () -> Unit,
    onNewWerewolf: () -> Unit,
    onOpenUndercover: () -> Unit,
    onNewUndercover: () -> Unit,
    onOpenClocktower: () -> Unit = {},
    onNewClocktower: () -> Unit = {},
) {
    UIGradientBackground(modifier = Modifier.pageInsetsTop()) {
        Column(modifier = Modifier.fillMaxSize()) {
            UIHomeHeaderBar(
                title = "桌游",
                userAvatarPath = userAvatarPath,
                onAvatarClick = onPickUserAvatar,
            )

            val starry = UIIsStarryTheme
            val werewolfBrush = if (starry) {
                Brush.linearGradient(listOf(Color(0xFF3B82F6), Color(0xFF9333EA), Color(0xFFE11D48)))
            } else {
                Brush.linearGradient(listOf(Color(0xFF1D1821), Color(0xFF5A1D24), Color(0xFFA63429)))
            }
            val undercoverBrush = if (starry) {
                Brush.linearGradient(listOf(Color(0xFF06B6D4), Color(0xFF3B82F6), Color(0xFF6366F1)))
            } else {
                Brush.linearGradient(listOf(Color(0xFF13293D), Color(0xFF234E70), Color(0xFF2D6A8F)))
            }
            val clocktowerBrush = if (starry) {
                Brush.linearGradient(listOf(Color(0xFF8B5CF6), Color(0xFFDB2777), Color(0xFFF59E0B)))
            } else {
                Brush.linearGradient(listOf(Color(0xFF24132B), Color(0xFF5D2143), Color(0xFF8C3B4B)))
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = UIFloatingBottomBarHeight
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "hub-subtitle") {
                    Text(
                        text = "选择桌游玩法，与 AI 好友同桌博弈",
                        fontSize = 13.sp,
                        color = UIFriendBarItemSubtitleColor,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }

                item(key = "card-werewolf") {
                    GameHubCard(
                        title = "狼人杀",
                        subtitle = "6–12 人策略推理 · 警上悍跳、夜晚博弈与 GM 实时台账",
                        icon = Icons.Filled.NightlightRound,
                        iconBrush = werewolfBrush,
                        ambientGlow = if (starry) Color(0x30F43F5E) else Color(0x16C84B2A),
                        activeCount = werewolfActiveCount,
                        totalCount = werewolfTotalCount,
                        defaultBadge = "经典推理",
                        tags = listOf("支持参战/观战", "自定义板子", "AI 语音朗读"),
                        onOpen = onOpenWerewolf,
                        onNewGame = onNewWerewolf,
                    )
                }

                item(key = "card-undercover") {
                    GameHubCard(
                        title = "谁是卧底",
                        subtitle = "4–12 人词语推理 · 随机起始发言、盲词伪装与白板爆词反杀",
                        icon = Icons.Filled.Psychology,
                        iconBrush = undercoverBrush,
                        ambientGlow = if (starry) Color(0x3038BDF8) else Color(0x162F5DA8),
                        activeCount = undercoverActiveCount,
                        totalCount = undercoverTotalCount,
                        defaultBadge = "经典词游",
                        tags = listOf("80+ 内置词库", "自定义词组", "白板爆词反杀"),
                        onOpen = onOpenUndercover,
                        onNewGame = onNewUndercover,
                    )
                }

                item(key = "card-clocktower") {
                    GameHubCard(
                        title = "血染钟楼",
                        subtitle = "5–12 人多剧本魔典推理 · 暗流涌动 / 黯月初升 / 梦陨春宵 / 群星混典",
                        icon = Icons.Filled.MenuBook,
                        iconBrush = clocktowerBrush,
                        ambientGlow = if (starry) Color(0x30A855F7) else Color(0x168C3B4B),
                        activeCount = clocktowerActiveCount,
                        totalCount = clocktowerTotalCount,
                        defaultBadge = "四大经典剧本",
                        tags = listOf("4 套剧本可选", "扮演说书人", "死后幽灵一票"),
                        onOpen = onOpenClocktower,
                        onNewGame = onNewClocktower,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameHubCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconBrush: Brush,
    ambientGlow: Color,
    activeCount: Int,
    totalCount: Int,
    defaultBadge: String,
    tags: List<String>,
    onOpen: () -> Unit,
    onNewGame: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .uiCard(shape = RoundedCornerShape(UIRadiusCard), elevation = 3.dp)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(ambientGlow, Color.Transparent),
                        center = Offset(size.width * 0.92f, size.height * 0.08f),
                        radius = size.width * 0.65f
                    ),
                    radius = size.width * 0.65f,
                    center = Offset(size.width * 0.92f, size.height * 0.08f)
                )
            }
            .clickable(onClick = onOpen)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .shadow(6.dp, RoundedCornerShape(15.dp), clip = false, ambientColor = ambientGlow, spotColor = ambientGlow)
                    .clip(RoundedCornerShape(15.dp))
                    .background(iconBrush)
                    .border(0.8.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(15.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = Color.White,
                    modifier = Modifier.size(25.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = UIFriendBarTitleColor,
                    )
                    Spacer(Modifier.width(8.dp))
                    val badgeText = when {
                        activeCount > 0 -> "进行中 $activeCount 局"
                        totalCount > 0 -> "历史 $totalCount 局"
                        else -> defaultBadge
                    }
                    val badgeBg = if (activeCount > 0) UIFriendBarOnlineGreen.copy(alpha = 0.16f) else UIFriendBarTagBgBlue
                    val badgeColor = if (activeCount > 0) UIFriendBarOnlineGreen else UIFriendBarCreateButtonText
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(badgeBg)
                            .border(0.6.dp, badgeColor.copy(alpha = 0.28f), RoundedCornerShape(50))
                            .padding(horizontal = 8.dp, vertical = 2.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (activeCount > 0) {
                            Box(
                                modifier = Modifier
                                    .size(5.5.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor)
                            )
                        }
                        Text(
                            text = badgeText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor,
                        )
                    }
                }
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = UIFriendBarSubtitleColor,
                )
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tags.forEach { tag ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(UIFieldFill)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = tag,
                        fontSize = 11.sp,
                        color = UIFriendBarItemMetaColor,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(UIGlassSurfaceStrong)
                    .border(0.85.dp, UIGlassStroke, RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpen)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "历史战绩",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = UIFriendBarTitleColor,
                )
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = UIFriendBarItemMetaColor,
                    modifier = Modifier.size(16.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .shadow(6.dp, RoundedCornerShape(12.dp), clip = false, ambientColor = UIBlobBlue, spotColor = UIBlobBlue)
                    .clip(RoundedCornerShape(12.dp))
                    .background(UIActionBrush)
                    .clickable(onClick = onNewGame)
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "新开一局",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
    }
}
