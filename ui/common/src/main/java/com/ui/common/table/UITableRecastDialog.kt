package com.ui.common.table

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ui.common.UIAvatar
import com.ui.common.theme.UIAtelierSand
import com.ui.common.theme.UIDialogButtons
import com.ui.common.theme.UIFriendBarItemMetaColor
import com.ui.common.theme.UIFriendBarRed
import com.ui.common.theme.UIFriendBarTagTextBlue
import com.ui.common.theme.UIFriendBarTitleColor
import com.ui.common.theme.UIGlassStroke
import com.ui.common.theme.UIIosDialog
import com.ui.common.theme.UIRadiusControl

data class UITableRecastCandidate(
    val id: String,
    val name: String,
    val model: String,
    val avatarPath: String? = null,
    val recommended: Boolean = false,
)

data class UITableRecastSeat(
    val seat: Int,
    val oldName: String,
    val oldModel: String = "",
    val gone: Boolean = true,
    val candidates: List<UITableRecastCandidate>,
)

data class UITableRecast(
    val gameId: String,
    val reason: String,
    val seats: List<UITableRecastSeat>,
)

/**
 * 续档换人弹窗：当原局参与的好友被删除或模型不可用时，为缺失座位选择替补好友并保留原身份与进度继续游戏。
 */
@Composable
fun UITableRecastDialog(
    data: UITableRecast,
    onConfirm: (Map<Int, String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var picks by remember(data.gameId, data.seats) {
        val used = mutableSetOf<String>()
        val initial = buildMap {
            data.seats.forEach { seat ->
                val auto = seat.candidates.firstOrNull { it.recommended && it.id !in used }
                    ?: seat.candidates.firstOrNull { it.id !in used }
                    ?: seat.candidates.firstOrNull()
                if (auto != null) {
                    put(seat.seat, auto.id)
                    used += auto.id
                }
            }
        }
        mutableStateOf(initial)
    }

    val allPicked = data.seats.all { picks[it.seat] != null }
    val unique = picks.values.toSet().size == picks.values.size
    val canSubmit = allPicked && unique

    UIIosDialog(
        title = "换人继续这一局",
        subtitle = if (data.reason.isNotBlank()) {
            "${data.reason}。换人后身份、状态与历史进度全部保留。"
        } else {
            "原座位有好友不可用。换人后身份、状态与历史进度全部保留。"
        },
        onDismiss = onDismiss,
        actions = {
            UIDialogButtons(
                confirmText = when {
                    !allPicked -> "请先选人"
                    !unique -> "勿选重复好友"
                    else -> "换人并继续"
                },
                confirmEnabled = canSubmit,
                onConfirm = { onConfirm(picks) },
                onCancel = onDismiss,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            data.seats.forEach { seat ->
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = buildString {
                            append("${seat.seat} 号 · 原 ${seat.oldName}")
                            if (seat.oldModel.isNotBlank()) append("（${seat.oldModel}）")
                            append(if (seat.gone) " 已被删除" else " 不可用")
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = UIFriendBarTitleColor,
                    )
                    if (seat.candidates.isEmpty()) {
                        Text(
                            text = "没有不在场上的备用好友可换，可先回好友页添加好友后再继续。",
                            fontSize = 12.sp,
                            color = UIFriendBarRed,
                        )
                    } else {
                        seat.candidates.forEach { candidate ->
                            val selected = picks[seat.seat] == candidate.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(UIRadiusControl))
                                    .background(
                                        if (selected) UIFriendBarTagTextBlue.copy(alpha = 0.12f)
                                        else UIAtelierSand.copy(alpha = 0.65f),
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) UIFriendBarTagTextBlue else UIGlassStroke,
                                        shape = RoundedCornerShape(UIRadiusControl),
                                    )
                                    .clickable { picks = picks + (seat.seat to candidate.id) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                UIAvatar(
                                    name = candidate.name,
                                    avatarPath = candidate.avatarPath,
                                    size = 28.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = candidate.name,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = UIFriendBarTitleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = candidate.model,
                                        fontSize = 11.sp,
                                        color = UIFriendBarItemMetaColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (candidate.recommended) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "可用",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = UIFriendBarTagTextBlue,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
