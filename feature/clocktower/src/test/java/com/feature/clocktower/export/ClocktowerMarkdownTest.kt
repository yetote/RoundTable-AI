package com.feature.clocktower.export

import com.ui.clocktower.data.UIClocktowerBubble
import com.ui.clocktower.data.UIClocktowerBubbleKind
import com.ui.clocktower.data.UIClocktowerReviewState
import com.ui.clocktower.data.UIClocktowerSeat
import com.ui.clocktower.data.UIClocktowerTeam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClocktowerMarkdownTest {

    @Test
    fun `导出 Markdown 确定性一致且完整涵盖底牌私聊密信与思考过程`() {
        val review = UIClocktowerReviewState(
            id = "rev-1",
            scriptTitle = "梦陨春宵",
            day = 3,
            winnerLabel = "善良阵营胜",
            evilWon = false,
            winReason = "7 号【涡流】已被处决，善良阵营获胜！",
            demonBluffsText = "恶魔伪装（不在场角色）：杂耍艺人、舞蛇人、理发师",
            totalTokensText = "12345 tokens",
            seats = listOf(
                UIClocktowerSeat(
                    seat = 1,
                    name = "墨玄",
                    alive = true,
                    isHuman = false,
                    modelLabel = "deepseek-chat",
                    apparentRoleLabel = "钟表匠",
                    trueRoleLabel = "哲学家",
                    team = UIClocktowerTeam.TOWNSFOLK,
                    usedAbilityLabel = "已用限次技能",
                ),
                UIClocktowerSeat(
                    seat = 7,
                    name = "初晴",
                    alive = false,
                    isHuman = false,
                    apparentRoleLabel = "涡流",
                    trueRoleLabel = "涡流",
                    team = UIClocktowerTeam.DEMON,
                ),
            ),
            bubbles = listOf(
                UIClocktowerBubble(
                    id = "b1",
                    day = 1,
                    seat = 1,
                    speakerName = "1号 墨玄",
                    kind = UIClocktowerBubbleKind.SECRET,
                    scopeTag = "秘密密信",
                    text = "【第 1 夜·哲学家】你声明并获得了【钟表匠】的能力。",
                    reasoning = "先选钟表匠拿全局信息",
                ),
                UIClocktowerBubble(
                    id = "b2",
                    day = 1,
                    seat = 7,
                    speakerName = "7号 初晴",
                    kind = UIClocktowerBubbleKind.SPEECH,
                    scopeTag = "白天公聊",
                    text = "我是舞蛇人。",
                    tokenText = "512t",
                ),
                UIClocktowerBubble(
                    id = "b3",
                    day = 3,
                    seat = null,
                    speakerName = null,
                    kind = UIClocktowerBubbleKind.STORYTELLER,
                    scopeTag = "终局结算",
                    text = "第 3 天黄昏：7 号被送上处决台并死亡。",
                ),
            ),
        )

        val md1 = ClocktowerMarkdown.of(review)
        val md2 = ClocktowerMarkdown.of(review)
        assertEquals("同局多次导出正文应完全一致", md1, md2)
        assertTrue(md1.contains("# 血染钟楼复盘 · 梦陨春宵 · 善良阵营胜"))
        assertTrue(md1.contains("> 7 号【涡流】已被处决，善良阵营获胜！"))
        assertTrue(md1.contains("恶魔伪装（不在场角色）：杂耍艺人、舞蛇人、理发师"))
        assertTrue(md1.contains("**1 号 墨玄** · 镇民 · 真身【哲学家】 / 自认【钟表匠】 · 存活 · 已用限次技能"))
        assertTrue(md1.contains("**7 号 初晴** · 恶魔 · 【涡流】 · 已死亡"))
        assertTrue(md1.contains("含私聊与夜间密信/行动记录"))
        assertTrue(md1.contains("### 第 1 天"))
        assertTrue(md1.contains("### 第 3 天"))
        assertTrue(md1.contains("<details>\n<summary>思考过程</summary>"))
        assertTrue(md1.contains("> 先选钟表匠拿全局信息"))
        assertTrue(md1.contains("**7号 初晴** · 【发言】（白天公聊） · `512t`"))
        assertTrue(md1.contains("**说书人** · 【公告】（终局结算）"))
    }
}
