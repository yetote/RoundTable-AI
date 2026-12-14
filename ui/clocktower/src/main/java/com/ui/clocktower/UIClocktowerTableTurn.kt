package com.ui.clocktower

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ui.clocktower.data.UIClocktowerHumanAction
import com.ui.clocktower.data.UIClocktowerTeam
import com.ui.clocktower.data.UIClocktowerSeat
import com.ui.clocktower.data.UIClocktowerTableState
import com.ui.clocktower.data.accentColor
import com.ui.common.UIAvatar
import com.ui.common.pageInsetsBottom
import com.ui.common.table.UITableTokens
import com.ui.common.theme.UIActionBrush
import com.ui.common.theme.UIBlobBlue
import com.ui.common.theme.UIRadiusCard
import com.ui.common.theme.UIRadiusControl
import com.ui.common.theme.UIShadowSoft

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClocktowerTurnPanel(
    action: UIClocktowerHumanAction,
    night: Boolean,
    textColor: Color,
    dimColor: Color,
    surface: Color,
    draftText: String = "",
    onDraftChange: (String) -> Unit = {},
    onSubmitTarget: (Int?) -> Unit,
    onSubmitPair: (Int, Int) -> Unit,
    onSubmitVote: (Boolean) -> Unit,
    onSubmitWhisperReply: (Boolean) -> Unit = {},
    onSubmitText: (String) -> Unit,
    onSubmitRole: (String?) -> Unit = {},
    onSubmitTargetAndRole: (Int?, String) -> Unit = { _, _ -> },
    onSubmitJugglerGuesses: (List<Pair<Int, String>>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val dockShape = RoundedCornerShape(topStart = UIRadiusCard, topEnd = UIRadiusCard)
    val accent = if (night) UITableTokens.SelfBlueNight else UITableTokens.SelfBlue
    val ctrlFill = if (night) UITableTokens.NightControlFill else UITableTokens.DayControlFill
    val ctrlBorder = if (night) UITableTokens.NightControlBorder else UITableTokens.DayControlBorder
    // 记住说书人在本局中的信息展开偏好：长提示可一键收起，避免每次都要重新点
    var storytellerInfoExpanded by rememberSaveable { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 14.dp,
                shape = dockShape,
                clip = false,
                ambientColor = UIShadowSoft,
                spotColor = UIShadowSoft,
            )
            .clip(dockShape)
            .background(surface)
            .border(0.8.dp, if (night) UITableTokens.NightStroke else UITableTokens.DayStroke, dockShape)
            .pageInsetsBottom()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (action) {
            is UIClocktowerHumanAction.PickTarget -> {
                val hasCollapsibleInfo = (action.isStorytellerPick || !action.alertBanner.isNullOrBlank()) &&
                    (!action.alertBanner.isNullOrBlank() || action.subtitle.isNotBlank())
                val infoVisible = !hasCollapsibleInfo || storytellerInfoExpanded
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = action.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                        if (action.allowPass) {
                            Text(
                                text = action.passLabel,
                                fontSize = UITableTokens.FsMeta,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ctrlFill)
                                    .border(0.8.dp, ctrlBorder, RoundedCornerShape(50))
                                    .clickable { onSubmitTarget(null) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                        if (hasCollapsibleInfo) {
                            StorytellerInfoToggleButton(
                                expanded = storytellerInfoExpanded,
                                hasAlert = !action.alertBanner.isNullOrBlank(),
                                night = night,
                                textColor = textColor,
                                ctrlFill = ctrlFill,
                                ctrlBorder = ctrlBorder,
                                onToggle = { storytellerInfoExpanded = !storytellerInfoExpanded },
                            )
                        }
                    }
                    AnimatedVisibility(visible = infoVisible) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!action.alertBanner.isNullOrBlank()) {
                                StorytellerAlertBanner(text = action.alertBanner, night = night)
                            }
                            if (action.subtitle.isNotBlank()) {
                                Text(
                                    text = action.subtitle,
                                    fontSize = UITableTokens.FsMeta,
                                    color = if (action.isStorytellerPick) textColor.copy(alpha = 0.88f) else dimColor,
                                    lineHeight = 16.sp,
                                )
                            }
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        action.targets.forEach { t ->
                            val chipRole = t.trueRoleLabel.ifBlank { t.apparentRoleLabel }
                            val roleAccent = if (action.isStorytellerPick && t.team != UIClocktowerTeam.UNKNOWN) {
                                t.team.accentColor(night = night)
                            } else {
                                accent
                            }
                            val statusBgAlpha = if (night) 0.22f else 0.12f
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(roleAccent.copy(alpha = statusBgAlpha))
                                    .border(0.75.dp, roleAccent.copy(alpha = if (night) 0.48f else 0.30f), RoundedCornerShape(50))
                                    .clickable { onSubmitTarget(t.seat) }
                                    .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                UIAvatar(name = t.name, avatarPath = t.avatarPath, size = 20.dp, shape = CircleShape)
                                Text(
                                    text = if (action.isStorytellerPick && chipRole.isNotBlank()) {
                                        "${t.seat}号 ${t.name}·$chipRole"
                                    } else {
                                        "${t.seat}号 ${t.name}"
                                    },
                                    fontSize = UITableTokens.FsName,
                                    fontWeight = FontWeight.SemiBold,
                                    color = roleAccent,
                                )
                                if (action.isStorytellerPick) {
                                    if (t.poisoned) StorytellerMicroStatus("毒", if (night) Color(0xFFB88AF7) else UITableTokens.PoisonPurple)
                                    if (t.drunk) StorytellerMicroStatus("醉", Color(0xFFD9822B))
                                    if (t.isProtected || t.isExecutionProtected) StorytellerMicroStatus("护", if (night) UITableTokens.TealNight else UITableTokens.Teal)
                                    if (!t.alive) StorytellerMicroStatus("亡", UITableTokens.VoteRed)
                                }
                            }
                        }
                    }
                }
            }

            is UIClocktowerHumanAction.PickPair -> {
                val chosen = remember(action) { mutableStateListOf<Int>() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = action.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                    )
                    ClocktowerTag(
                        text = "已选 ${chosen.size}/2",
                        night = night,
                        color = accent,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    action.targets.forEach { t ->
                        val picked = t.seat in chosen
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (picked) accent
                                    else accent.copy(alpha = if (night) 0.18f else 0.10f),
                                )
                                .border(
                                    0.75.dp,
                                    accent.copy(alpha = if (picked) 0f else if (night) 0.42f else 0.25f),
                                    RoundedCornerShape(50),
                                )
                                .clickable {
                                    if (picked) chosen.remove(t.seat)
                                    else if (chosen.size < 2) chosen.add(t.seat)
                                }
                                .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            UIAvatar(name = t.name, avatarPath = t.avatarPath, size = 20.dp, shape = CircleShape)
                            Text(
                                text = "${t.seat}号 ${t.name}",
                                fontSize = UITableTokens.FsName,
                                fontWeight = FontWeight.SemiBold,
                                color = if (picked) Color.White else accent,
                            )
                        }
                    }
                }
                if (chosen.size == 2) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(UIRadiusControl))
                            .background(UIActionBrush)
                            .clickable { onSubmitPair(chosen[0], chosen[1]) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "确认查验 ${chosen[0]}号 与 ${chosen[1]}号",
                            fontSize = UITableTokens.FsAction,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }

            is UIClocktowerHumanAction.ClockwiseVote -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${action.nominatorSeat} 号提名 ${action.nomineeSeat} 号",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                    )
                    Text(
                        text = "${action.yesSoFar} / ${action.requiredVotes} 票",
                        fontSize = UITableTokens.FsName,
                        fontWeight = FontWeight.Bold,
                        color = UITableTokens.VoteRed,
                    )
                }
                val fraction = if (action.requiredVotes > 0) {
                    (action.yesSoFar.toFloat() / action.requiredVotes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(ctrlFill),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(UITableTokens.VoteRed),
                    )
                }
                val note = when {
                    action.mustAbstainByButler -> "受【管家】能力约束：主人未投赞成票，本轮只能弃权"
                    action.isGhostVote -> "你已死亡，投赞成将消耗本局唯一 1 枚幽灵票"
                    else -> "顺时针投票轮到你表态"
                }
                Text(text = note, fontSize = UITableTokens.FsMeta, color = dimColor)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (!action.mustAbstainByButler) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .shadow(
                                    elevation = 8.dp,
                                    shape = RoundedCornerShape(UIRadiusControl),
                                    clip = false,
                                    ambientColor = UIBlobBlue,
                                    spotColor = UIBlobBlue,
                                )
                                .clip(RoundedCornerShape(UIRadiusControl))
                                .background(UITableTokens.VoteRed)
                                .clickable { onSubmitVote(true) }
                                .padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (action.isGhostVote) "举起幽灵票" else "投赞成票",
                                fontSize = UITableTokens.FsAction,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(UIRadiusControl))
                            .background(ctrlFill)
                            .border(0.75.dp, ctrlBorder, RoundedCornerShape(UIRadiusControl))
                            .clickable { onSubmitVote(false) }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "弃权",
                            fontSize = UITableTokens.FsAction,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                        )
                    }
                }
            }

            is UIClocktowerHumanAction.WhisperInviteConfirm -> {
                Text(
                    text = action.promptTitle ?: "私聊邀请 · ${action.inviterSeat}号 ${action.inviterName}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                )
                Text(
                    text = action.promptBody ?: "${action.inviterSeat}号想邀你单独私聊，是否同意进入密室？（婉拒后本次直接跳过）",
                    fontSize = UITableTokens.FsMeta,
                    color = dimColor,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .shadow(
                                elevation = 8.dp,
                                shape = RoundedCornerShape(UIRadiusControl),
                                clip = false,
                                ambientColor = UIBlobBlue,
                                spotColor = UIBlobBlue,
                            )
                            .clip(RoundedCornerShape(UIRadiusControl))
                            .background(accent)
                            .clickable { onSubmitWhisperReply(true) }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = action.acceptLabel,
                            fontSize = UITableTokens.FsAction,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(UIRadiusControl))
                            .background(ctrlFill)
                            .border(0.75.dp, ctrlBorder, RoundedCornerShape(UIRadiusControl))
                            .clickable { onSubmitWhisperReply(false) }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = action.declineLabel,
                            fontSize = UITableTokens.FsAction,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                        )
                    }
                }
            }

            is UIClocktowerHumanAction.Speak -> {
                var input by rememberSaveable(action.title) { mutableStateOf(draftText) }
                LaunchedEffect(action, draftText) {
                    if (input.isEmpty() && draftText.isNotEmpty()) {
                        input = draftText
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = action.title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = textColor,
                        modifier = Modifier.weight(1f),
                    )
                    val endLabel = action.endRoomLabel
                    val endValue = action.endRoomValue
                    if (endLabel != null && endValue != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ctrlFill)
                                .border(0.75.dp, ctrlBorder, RoundedCornerShape(50))
                                .clickable {
                                    input = ""
                                    onDraftChange("")
                                    onSubmitText(endValue)
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = endLabel,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = dimColor,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(ctrlFill)
                            .border(0.75.dp, ctrlBorder, RoundedCornerShape(50))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        if (input.isEmpty()) {
                            Text(
                                text = action.hint,
                                fontSize = 13.sp,
                                color = dimColor.copy(alpha = 0.72f),
                            )
                        }
                        BasicTextField(
                            value = input,
                            onValueChange = {
                                input = it
                                onDraftChange(it)
                            },
                            textStyle = TextStyle(fontSize = 13.5.sp, color = textColor),
                            cursorBrush = SolidColor(accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.width(0.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(UIActionBrush)
                            .clickable {
                                val sent = input.trim().ifEmpty { "我先听大家盘一下信息。" }
                                input = ""
                                onDraftChange("")
                                onSubmitText(sent)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "发送",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            is UIClocktowerHumanAction.StorytellerInfo -> {
                var editedInfo by remember(action.seat, action.suggestedInfo, action.roleTitle) {
                    mutableStateOf(action.suggestedInfo)
                }
                val teamColor = action.team.accentColor(night = night)
                val statusColor = when {
                    action.statusSummary.contains("涡流") -> UITableTokens.VoteRed
                    action.statusSummary.contains("中毒") || action.statusSummary.contains("毒") ->
                        if (night) Color(0xFFB88AF7) else UITableTokens.PoisonPurple
                    action.statusSummary.contains("醉酒") || action.statusSummary.contains("醉") ->
                        if (night) Color(0xFFF5A54A) else Color(0xFFD9822B)
                    action.isHealthyAndSober ->
                        if (night) UITableTokens.SelfBlueNight else UITableTokens.SelfBlue
                    else ->
                        if (night) Color(0xFFB88AF7) else UITableTokens.PoisonPurple
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        UIAvatar(name = action.targetName, avatarPath = action.targetAvatarPath, size = 34.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "说书人裁定 · ${action.seat}号「${action.targetName}」",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = textColor,
                            )
                            Spacer(Modifier.height(2.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "${action.teamLabel} · ${action.roleTitle}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = teamColor,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(teamColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                                Text(
                                    text = action.statusSummary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (action.isHealthyAndSober) FontWeight.Medium else FontWeight.Bold,
                                    color = statusColor,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(statusColor.copy(alpha = if (action.isHealthyAndSober) 0.14f else 0.22f))
                                        .border(
                                            width = if (action.isHealthyAndSober) 0.dp else 0.8.dp,
                                            color = statusColor.copy(alpha = if (action.isHealthyAndSober) 0f else 0.55f),
                                            shape = RoundedCornerShape(50),
                                        )
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                        StorytellerInfoToggleButton(
                            expanded = storytellerInfoExpanded,
                            hasAlert = !action.alertBanner.isNullOrBlank(),
                            night = night,
                            textColor = textColor,
                            ctrlFill = ctrlFill,
                            ctrlBorder = ctrlBorder,
                            onToggle = { storytellerInfoExpanded = !storytellerInfoExpanded },
                        )
                    }

                    AnimatedVisibility(visible = storytellerInfoExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!action.alertBanner.isNullOrBlank()) {
                                StorytellerAlertBanner(text = action.alertBanner, night = night)
                            }

                            // 角色技能与场上参照信息
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(UIRadiusControl))
                                    .background(ctrlFill)
                                    .border(0.75.dp, ctrlBorder, RoundedCornerShape(UIRadiusControl))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "角色技能：${action.abilitySummary}",
                                    fontSize = 12.sp,
                                    color = textColor,
                                    lineHeight = 16.sp,
                                )
                                if (action.contextSummary.isNotBlank()) {
                                    Text(
                                        text = "判定参考：${action.contextSummary}",
                                        fontSize = 11.5.sp,
                                        color = dimColor,
                                        lineHeight = 15.sp,
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "本次给出信息（默认填入程序建议，可直接发送或修改）",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = dimColor,
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(UIRadiusControl))
                            .background(ctrlFill)
                            .border(0.75.dp, ctrlBorder, RoundedCornerShape(UIRadiusControl))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        BasicTextField(
                            value = editedInfo,
                            onValueChange = { editedInfo = it },
                            textStyle = TextStyle(fontSize = 13.sp, color = textColor, lineHeight = 18.sp),
                            cursorBrush = SolidColor(accent),
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(UIRadiusControl))
                            .background(UIActionBrush)
                            .clickable {
                                onSubmitText(editedInfo.trim().ifBlank { action.suggestedInfo })
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "确认给出信息",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                }
            }

            is UIClocktowerHumanAction.PickRole -> {
                var chosenRole by remember(action) { mutableStateOf<String?>(null) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = action.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                        if (action.allowPass) {
                            Text(
                                text = "跳过 / 不发动",
                                fontSize = UITableTokens.FsMeta,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ctrlFill)
                                    .border(0.8.dp, ctrlBorder, RoundedCornerShape(50))
                                    .clickable { onSubmitRole(null) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (action.subtitle.isNotBlank()) {
                        Text(
                            text = action.subtitle,
                            fontSize = UITableTokens.FsMeta,
                            color = dimColor,
                            lineHeight = 16.sp,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        action.roleNames.forEach { roleName ->
                            val selected = chosenRole == roleName
                            Text(
                                text = roleName,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) Color.White else accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) accent else accent.copy(alpha = if (night) 0.18f else 0.10f))
                                    .border(0.75.dp, accent.copy(alpha = if (selected) 0f else if (night) 0.42f else 0.25f), RoundedCornerShape(50))
                                    .clickable { chosenRole = roleName }
                                    .padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                    }
                    val activeRole = chosenRole
                    if (activeRole != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(UIRadiusControl))
                                .background(UIActionBrush)
                                .clickable { onSubmitRole(activeRole) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "确认选择【$activeRole】",
                                fontSize = UITableTokens.FsAction,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            is UIClocktowerHumanAction.PickTargetAndRole -> {
                var chosenSeat by remember(action) { mutableStateOf<Int?>(null) }
                var chosenRole by remember(action) { mutableStateOf<String?>(null) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = action.title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                        if (action.allowPass) {
                            Text(
                                text = "跳过 / 不选",
                                fontSize = UITableTokens.FsMeta,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(ctrlFill)
                                    .border(0.8.dp, ctrlBorder, RoundedCornerShape(50))
                                    .clickable { onSubmitTargetAndRole(null, "") }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (action.subtitle.isNotBlank()) {
                        Text(
                            text = action.subtitle,
                            fontSize = UITableTokens.FsMeta,
                            color = dimColor,
                            lineHeight = 16.sp,
                        )
                    }
                    Text(text = "1. 选择玩家", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = dimColor)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        action.targets.forEach { t ->
                            val picked = chosenSeat == t.seat
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (picked) accent else accent.copy(alpha = if (night) 0.18f else 0.10f))
                                    .border(0.75.dp, accent.copy(alpha = if (picked) 0f else if (night) 0.42f else 0.25f), RoundedCornerShape(50))
                                    .clickable { chosenSeat = t.seat }
                                    .padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                UIAvatar(name = t.name, avatarPath = t.avatarPath, size = 20.dp, shape = CircleShape)
                                Text(
                                    text = "${t.seat}号 ${t.name}",
                                    fontSize = UITableTokens.FsName,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (picked) Color.White else accent,
                                )
                            }
                        }
                    }
                    Text(text = "2. 指定角色", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = dimColor)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        action.roleNames.forEach { roleName ->
                            val picked = chosenRole == roleName
                            Text(
                                text = roleName,
                                fontSize = 11.5.sp,
                                fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                color = if (picked) Color.White else accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(if (picked) accent else ctrlFill)
                                    .border(0.7.dp, if (picked) accent else ctrlBorder, RoundedCornerShape(50))
                                    .clickable { chosenRole = roleName }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    val activeSeat = chosenSeat
                    val activeRole = chosenRole
                    if (activeSeat != null && activeRole != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(UIRadiusControl))
                                .background(UIActionBrush)
                                .clickable { onSubmitTargetAndRole(activeSeat, activeRole) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "确认选择 ${activeSeat}号 为【$activeRole】",
                                fontSize = UITableTokens.FsAction,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }

            is UIClocktowerHumanAction.PickJugglerGuesses -> {
                var pendingSeat by remember(action) { mutableStateOf<Int?>(null) }
                var pendingRole by remember(action) { mutableStateOf<String?>(null) }
                val guesses = remember(action) { mutableStateListOf<Pair<Int, String>>() }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${action.title}（${guesses.size}/5）",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "跳过猜测",
                            fontSize = UITableTokens.FsMeta,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(ctrlFill)
                                .border(0.8.dp, ctrlBorder, RoundedCornerShape(50))
                                .clickable { onSubmitJugglerGuesses(emptyList()) }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                        )
                    }
                    if (guesses.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            guesses.forEachIndexed { idx, (s, r) ->
                                Text(
                                    text = "${s}号=$r ✕",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(accent.copy(alpha = if (night) 0.22f else 0.12f))
                                        .border(0.7.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                                        .clickable { guesses.removeAt(idx) }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                    if (guesses.size < 5) {
                        Text(text = "选择玩家与猜测角色", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = dimColor)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            action.targets.forEach { t ->
                                val picked = pendingSeat == t.seat
                                Text(
                                    text = "${t.seat}号 ${t.name}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (picked) Color.White else accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (picked) accent else ctrlFill)
                                        .border(0.7.dp, if (picked) accent else ctrlBorder, RoundedCornerShape(50))
                                        .clickable { pendingSeat = t.seat }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            action.roleNames.forEach { roleName ->
                                val picked = pendingRole == roleName
                                Text(
                                    text = roleName,
                                    fontSize = 11.sp,
                                    fontWeight = if (picked) FontWeight.Bold else FontWeight.Medium,
                                    color = if (picked) Color.White else accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (picked) accent else ctrlFill)
                                        .border(0.7.dp, if (picked) accent else ctrlBorder, RoundedCornerShape(50))
                                        .clickable { pendingRole = roleName }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                        val s = pendingSeat
                        val r = pendingRole
                        if (s != null && r != null) {
                            Text(
                                text = "+ 添加「${s}号是【$r】」",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accent.copy(alpha = if (night) 0.22f else 0.12f))
                                    .border(0.75.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(50))
                                    .clickable {
                                        val existingIdx = guesses.indexOfFirst { it.first == s }
                                        if (existingIdx >= 0) guesses[existingIdx] = s to r
                                        else guesses += (s to r)
                                        pendingSeat = null
                                        pendingRole = null
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (guesses.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(UIRadiusControl))
                                .background(UIActionBrush)
                                .clickable { onSubmitJugglerGuesses(guesses.toList()) }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "公开提交 ${guesses.size} 组猜测",
                                fontSize = UITableTokens.FsAction,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StorytellerInfoToggleButton(
    expanded: Boolean,
    hasAlert: Boolean,
    night: Boolean,
    textColor: Color,
    ctrlFill: Color,
    ctrlBorder: Color,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(ctrlFill)
            .border(0.8.dp, ctrlBorder, RoundedCornerShape(50))
            .clickable(onClick = onToggle)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        if (!expanded && hasAlert) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (night) Color(0xFFF5A54A) else Color(0xFFD9822B)),
            )
        }
        Icon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
            contentDescription = if (expanded) "隐藏说书人信息" else "展开说书人信息",
            tint = textColor,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun StorytellerAlertBanner(
    text: String,
    night: Boolean,
) {
    val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return
    val activeLines = lines.filter { !it.startsWith("[未生效]") && !it.startsWith("[不适用]") }
    val primaryActive = activeLines.firstOrNull() ?: lines.first()
    val bannerColor = when {
        activeLines.isEmpty() -> if (night) Color(0xFF7D746B) else Color(0xFF8C847B)
        primaryActive.contains("涡流") || primaryActive.contains("双子") || primaryActive.contains("主谋") -> UITableTokens.VoteRed
        primaryActive.contains("毒") -> if (night) Color(0xFFB88AF7) else UITableTokens.PoisonPurple
        primaryActive.contains("醉") -> if (night) Color(0xFFF5A54A) else Color(0xFFD9822B)
        else -> if (night) UITableTokens.SelfBlueNight else UITableTokens.SelfBlue
    }
    val activeTextColor = if (night) Color(0xFFF3ECE2) else Color(0xFF1A1613)
    val inactiveTextColor = if (night) Color(0xFF8E857B) else Color(0xFF8C847B)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(UIRadiusControl))
            .background(bannerColor.copy(alpha = if (night) 0.14f else 0.08f))
            .border(1.dp, bannerColor.copy(alpha = if (night) 0.45f else 0.35f), RoundedCornerShape(UIRadiusControl))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        lines.forEach { rawLine ->
            val notApplicable = rawLine.startsWith("[不适用]")
            val inactive = rawLine.startsWith("[未生效]")
            val muted = notApplicable || inactive
            val badgeLabel = when {
                notApplicable -> "不适用"
                inactive -> "未生效"
                else -> "生效"
            }
            val displayText = rawLine
                .removePrefix("[不适用]")
                .removePrefix("[未生效]")
                .trim()
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = badgeLabel,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (muted) inactiveTextColor else Color.White,
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (muted) inactiveTextColor.copy(alpha = 0.14f)
                            else bannerColor,
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
                Text(
                    text = displayText,
                    fontSize = 11.8.sp,
                    fontWeight = if (muted) FontWeight.Normal else FontWeight.SemiBold,
                    color = if (muted) inactiveTextColor else activeTextColor,
                    textDecoration = if (muted) TextDecoration.LineThrough else TextDecoration.None,
                    lineHeight = 16.sp,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StorytellerMicroStatus(
    label: String,
    color: Color,
) {
    Text(
        text = label,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

@Composable
internal fun ClocktowerDraftDock(
    draft: String,
    night: Boolean,
    textColor: Color,
    dimColor: Color,
    surface: Color,
    hint: String = "先记两句发言思路，轮到你会自动填上...",
    onDraftChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dockShape = RoundedCornerShape(topStart = UIRadiusCard, topEnd = UIRadiusCard)
    val ctrlFill = if (night) UITableTokens.NightControlFill else UITableTokens.DayControlFill
    val ctrlBorder = if (night) UITableTokens.NightControlBorder else UITableTokens.DayControlBorder
    val accent = if (night) UITableTokens.SelfBlueNight else UITableTokens.SelfBlue

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, dockShape, ambientColor = UIShadowSoft, spotColor = UIShadowSoft)
            .clip(dockShape)
            .background(surface)
            .pageInsetsBottom()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "草稿",
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = dimColor,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(50))
                .background(ctrlFill)
                .border(0.75.dp, ctrlBorder, RoundedCornerShape(50))
                .padding(horizontal = 14.dp, vertical = 9.dp),
        ) {
            if (draft.isEmpty()) {
                Text(
                    text = hint,
                    fontSize = 12.5.sp,
                    color = dimColor.copy(alpha = 0.68f),
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                textStyle = TextStyle(fontSize = 13.sp, color = textColor),
                cursorBrush = SolidColor(accent),
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 白天广场自由发言与实时控制底栏：
 * - 展示公聊剩余倒计时与“敲钟进提名”提前结束按钮；
 * - 人类猎手未开枪时提供内联“猎手开枪”选人面板；
 * - 存活人类玩家无需等待轮次，可随时发送公聊插话（点名如「5号」将触发对应座位优先反驳）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClocktowerFreePublicDock(
    state: UIClocktowerTableState,
    night: Boolean,
    textColor: Color,
    dimColor: Color,
    surface: Color,
    draft: String,
    onDraftChange: ((String) -> Unit)?,
    onSendPublicSpeech: (String) -> Unit,
    onFireSlayerShot: (Int) -> Unit,
    onAdvancePhase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dockShape = RoundedCornerShape(topStart = UIRadiusCard, topEnd = UIRadiusCard)
    val ctrlFill = if (night) UITableTokens.NightControlFill else UITableTokens.DayControlFill
    val ctrlBorder = if (night) UITableTokens.NightControlBorder else UITableTokens.DayControlBorder
    val accent = if (night) UITableTokens.SelfBlueNight else UITableTokens.SelfBlue
    val canType = !state.spectating && state.selfSeat != null
    val countdown = rememberClocktowerCountdownText(state.deadlineMs)
    var showSlayerPicker by remember { mutableStateOf(false) }
    var text by rememberSaveable { mutableStateOf(draft) }

    LaunchedEffect(draft) {
        if (draft != text && text.isEmpty() && draft.isNotEmpty()) {
            text = draft
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, dockShape, ambientColor = UIShadowSoft, spotColor = UIShadowSoft)
            .clip(dockShape)
            .background(surface)
            .pageInsetsBottom()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (canType) "广场自由讨论 · 随时可插话" else "广场自由讨论进行中",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                modifier = Modifier.weight(1f),
            )
            if (countdown != null) {
                Text(
                    text = "⏱ $countdown",
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
            if (state.canSlayerShootInPublic && state.slayerTargets.isNotEmpty()) {
                Text(
                    text = if (showSlayerPicker) "收起开枪" else "猎手开枪",
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(UITableTokens.VoteRed.copy(alpha = if (showSlayerPicker) 0.24f else 0.14f))
                        .border(0.7.dp, UITableTokens.VoteRed.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .clickable { showSlayerPicker = !showSlayerPicker }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = UITableTokens.VoteRed,
                )
            }
            if (state.canAdvancePhase) {
                Text(
                    text = "敲钟进提名",
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.15f))
                        .border(0.7.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .clickable(onClick = onAdvancePhase)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
        }

        if (showSlayerPicker && state.canSlayerShootInPublic && state.slayerTargets.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.slayerTargets.forEach { target ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(ctrlFill)
                            .border(0.75.dp, UITableTokens.VoteRed.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .clickable {
                                showSlayerPicker = false
                                onFireSlayerShot(target.seat)
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "${target.seat}号 ${target.name}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = textColor,
                        )
                    }
                }
            }
        }

        if (canType) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(50))
                        .background(ctrlFill)
                        .border(0.75.dp, ctrlBorder, RoundedCornerShape(50))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    if (text.isEmpty()) {
                        Text(
                            text = "随时发言插话（如「5号解释下昨晚…」）",
                            fontSize = 12.5.sp,
                            color = dimColor.copy(alpha = 0.68f),
                        )
                    }
                    BasicTextField(
                        value = text,
                        onValueChange = {
                            text = it
                            onDraftChange?.invoke(it)
                        },
                        textStyle = TextStyle(fontSize = 13.sp, color = textColor),
                        cursorBrush = SolidColor(accent),
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val canSend = text.isNotBlank()
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (canSend) accent else ctrlFill)
                        .clickable(enabled = canSend) {
                            val clean = text.trim()
                            if (clean.isNotEmpty()) {
                                text = ""
                                onDraftChange?.invoke("")
                                onSendPublicSpeech(clean)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "发送公聊",
                        tint = if (canSend) Color.White else dimColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClocktowerStorytellerLiveDock(
    state: UIClocktowerTableState,
    night: Boolean,
    textColor: Color,
    dimColor: Color,
    surface: Color,
    draft: String,
    onDraftChange: ((String) -> Unit)?,
    onSendAnnouncement: (String) -> Unit,
    onExecuteRuleViolation: (targetSeat: Int, reason: String) -> Unit,
    onAdvancePhase: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val dockShape = RoundedCornerShape(topStart = UIRadiusCard, topEnd = UIRadiusCard)
    val ctrlFill = if (night) UITableTokens.NightControlFill else UITableTokens.DayControlFill
    val ctrlBorder = if (night) UITableTokens.NightControlBorder else UITableTokens.DayControlBorder
    val accent = if (night) UITableTokens.SelfBlueNight else UITableTokens.SelfBlue
    val countdown = rememberClocktowerCountdownText(state.deadlineMs)
    var showExecPicker by remember { mutableStateOf(false) }
    var pickedExecSeat by remember { mutableStateOf<Int?>(null) }
    var execReason by rememberSaveable { mutableStateOf("违反游戏规则") }
    var text by rememberSaveable { mutableStateOf(draft) }

    LaunchedEffect(draft) {
        if (draft != text && text.isEmpty() && draft.isNotEmpty()) {
            text = draft
        }
    }
    LaunchedEffect(state.storytellerExecTargets) {
        val stillAlive = pickedExecSeat?.let { p -> state.storytellerExecTargets.any { it.seat == p } } == true
        if (!stillAlive) pickedExecSeat = null
    }

    val selectedTarget = pickedExecSeat?.let { s ->
        state.storytellerExecTargets.firstOrNull { it.seat == s }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(10.dp, dockShape, ambientColor = UIShadowSoft, spotColor = UIShadowSoft)
            .clip(dockShape)
            .background(surface)
            .pageInsetsBottom()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "说书人主持 · 随时插话或处决违规者",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                modifier = Modifier.weight(1f),
            )
            if (countdown != null && state.phaseLabel == "广场公聊") {
                Text(
                    text = "⏱ $countdown",
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
            if (state.storytellerExecTargets.isNotEmpty()) {
                Text(
                    text = if (showExecPicker) "收起处决" else "违规处决",
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(UITableTokens.VoteRed.copy(alpha = if (showExecPicker) 0.24f else 0.14f))
                        .border(0.7.dp, UITableTokens.VoteRed.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .clickable {
                            showExecPicker = !showExecPicker
                            if (!showExecPicker) pickedExecSeat = null
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = UITableTokens.VoteRed,
                )
            }
            if (state.canAdvancePhase && state.phaseLabel == "广场公聊" && onAdvancePhase != null) {
                Text(
                    text = "敲钟进提名",
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.15f))
                        .border(0.7.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                        .clickable(onClick = onAdvancePhase)
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
        }

        if (showExecPicker && state.storytellerExecTargets.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                state.storytellerExecTargets.forEach { target ->
                    val selected = pickedExecSeat == target.seat
                    val isMadSubject = target.madRoleLabel != null || target.trueRoleLabel == "畸形秀演员"
                    val label = buildString {
                        append("${target.seat}号 ${target.name}")
                        if (isMadSubject) append("·疯狂")
                    }
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else textColor,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) UITableTokens.VoteRed else ctrlFill)
                            .border(
                                0.75.dp,
                                if (selected) UITableTokens.VoteRed else UITableTokens.VoteRed.copy(alpha = 0.4f),
                                RoundedCornerShape(50),
                            )
                            .clickable {
                                pickedExecSeat = target.seat
                                execReason = if (isMadSubject) "违背疯狂限制" else "违反游戏规则"
                            }
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
            if (selectedTarget != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("违背疯狂限制", "场外泄密", "违反游戏规则").forEach { preset ->
                        val pickedPreset = execReason == preset
                        Text(
                            text = preset,
                            fontSize = 10.5.sp,
                            color = if (pickedPreset) UITableTokens.VoteRed else dimColor,
                            fontWeight = if (pickedPreset) FontWeight.SemiBold else FontWeight.Normal,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (pickedPreset) UITableTokens.VoteRed.copy(alpha = 0.14f) else ctrlFill,
                                )
                                .border(
                                    0.7.dp,
                                    if (pickedPreset) UITableTokens.VoteRed.copy(alpha = 0.45f) else ctrlBorder,
                                    RoundedCornerShape(50),
                                )
                                .clickable { execReason = preset }
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(ctrlFill)
                            .border(0.75.dp, ctrlBorder, RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        if (execReason.isEmpty()) {
                            Text(
                                text = "处决原因（可选）",
                                fontSize = 11.5.sp,
                                color = dimColor.copy(alpha = 0.68f),
                            )
                        }
                        BasicTextField(
                            value = execReason,
                            onValueChange = { execReason = it.take(36) },
                            textStyle = TextStyle(fontSize = 12.sp, color = textColor),
                            cursorBrush = SolidColor(UITableTokens.VoteRed),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Text(
                        text = "当场处决 ${selectedTarget.seat}号",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(UITableTokens.VoteRed)
                            .clickable {
                                val reason = execReason.trim().ifEmpty { "违反游戏规则" }
                                val seat = selectedTarget.seat
                                showExecPicker = false
                                pickedExecSeat = null
                                onExecuteRuleViolation(seat, reason)
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(ctrlFill)
                    .border(0.75.dp, ctrlBorder, RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                if (text.isEmpty()) {
                    Text(
                        text = "说书人随时插话公告（如「3号请遵守疯狂规则」）",
                        fontSize = 12.5.sp,
                        color = dimColor.copy(alpha = 0.68f),
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        onDraftChange?.invoke(it)
                    },
                    textStyle = TextStyle(fontSize = 13.sp, color = textColor),
                    cursorBrush = SolidColor(accent),
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val canSend = text.isNotBlank()
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (canSend) accent else ctrlFill)
                    .clickable(enabled = canSend) {
                        val clean = text.trim()
                        if (clean.isNotEmpty()) {
                            text = ""
                            onDraftChange?.invoke("")
                            onSendAnnouncement(clean)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "发送说书人公告",
                    tint = if (canSend) Color.White else dimColor,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
