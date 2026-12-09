package com.feature.clocktower.export

import com.ui.clocktower.data.UIClocktowerBubble
import com.ui.clocktower.data.UIClocktowerBubbleKind
import com.ui.clocktower.data.UIClocktowerReviewState
import com.ui.clocktower.data.UIClocktowerSeat
import com.ui.clocktower.data.zhLabel

/**
 * 血染钟楼复盘 -> Markdown 纯函数格式化器（正文不带实时时间戳，确保同局多次导出一致）。
 */
object ClocktowerMarkdown {

    fun of(review: UIClocktowerReviewState): String = buildString {
        append("# 血染钟楼复盘 · ").append(review.scriptTitle).append(" · ").append(review.winnerLabel).append("\n\n")
        if (review.winReason.isNotBlank()) {
            quote(review.winReason)
            append("\n")
        }
        append("第 ").append(review.day).append(" 天结束 · ").append(review.seats.size).append(" 人局 · ")
            .append(review.totalTokensText).append("\n")
        if (review.demonBluffsText.isNotBlank()) {
            append("\n").append(review.demonBluffsText).append("\n")
        }

        if (review.seats.isNotEmpty()) {
            append("\n## 魔典底牌\n\n")
            review.seats.forEach { seat ->
                append("- ").append(seatLine(seat)).append("\n")
            }
        }

        if (review.bubbles.isNotEmpty()) {
            append("\n## 逐日全录\n")
            val hasPrivate = review.bubbles.any {
                it.kind == UIClocktowerBubbleKind.WHISPER || it.kind == UIClocktowerBubbleKind.SECRET
            }
            if (hasPrivate) {
                append("\n> 含私聊与夜间密信/行动记录——这些内容在局中仅对应玩家可见。\n")
            }
            review.bubbles
                .groupBy { it.day }
                .entries
                .sortedBy { it.key }
                .forEach { (day, dayBubbles) ->
                    append("\n### 第 ").append(day).append(" 天\n")
                    dayBubbles.forEach { bubble ->
                        append("\n")
                        append(bubbleHeader(bubble))
                        append("\n")
                        quote(bubble.text.ifBlank { "（空）" })
                        if (bubble.reasoning.isNotBlank()) {
                            append("\n<details>\n<summary>思考过程</summary>\n\n")
                            quote(bubble.reasoning.trim())
                            append("</details>\n")
                        }
                    }
                }
        }
    }

    private fun seatLine(seat: UIClocktowerSeat): String = buildString {
        append("**").append(seat.seat).append(" 号 ").append(seat.name).append("**")
        if (seat.isHuman) append("（你）")
        val roleText = if (seat.apparentRoleLabel.isNotBlank() && seat.apparentRoleLabel != seat.trueRoleLabel) {
            "真身【${seat.trueRoleLabel}】 / 自认【${seat.apparentRoleLabel}】"
        } else {
            "【${seat.trueRoleLabel.ifBlank { seat.apparentRoleLabel }}】"
        }
        append(" · ").append(seat.team.zhLabel()).append(" · ").append(roleText)
        append(if (seat.alive) " · 存活" else " · 已死亡")
        val flags = seat.statusFlagLabels(isReview = true)
        if (flags.isNotEmpty()) {
            append(" · ").append(flags.joinToString("、"))
        }
        if (seat.modelLabel.isNotBlank()) {
            append(" · `").append(seat.modelLabel).append("`")
        }
    }

    private fun bubbleHeader(bubble: UIClocktowerBubble): String = buildString {
        val speaker = bubble.speakerName?.let { "**$it**" } ?: "**说书人**"
        append(speaker)
        val tag = when (bubble.kind) {
            UIClocktowerBubbleKind.STORYTELLER -> "公告"
            UIClocktowerBubbleKind.SPEECH -> "发言"
            UIClocktowerBubbleKind.WHISPER -> "私聊"
            UIClocktowerBubbleKind.NOMINATION -> "提名"
            UIClocktowerBubbleKind.VOTE -> "投票"
            UIClocktowerBubbleKind.SECRET -> "密信"
        }
        append(" · 【").append(tag).append("】")
        if (bubble.scopeTag.isNotBlank()) {
            append("（").append(bubble.scopeTag).append("）")
        }
        if (bubble.tokenText.isNotBlank()) {
            append(" · `").append(bubble.tokenText).append("`")
        }
    }

    private fun StringBuilder.quote(text: String) {
        text.lineSequence().forEach { append("> ").append(it).append("\n") }
    }
}
