package com.feature.clocktower.store

import com.core.table.TableTokenUsage
import com.core.table.TableVisibility
import com.feature.clocktower.engine.ClocktowerMessage
import com.feature.clocktower.engine.ClocktowerMsgKind
import com.feature.clocktower.engine.ClocktowerSnapshot
import com.feature.clocktower.engine.ClocktowerTable
import com.feature.clocktower.game.ClocktowerGame
import com.feature.clocktower.game.ClocktowerPhase
import com.feature.clocktower.game.ClocktowerPlayer
import com.feature.clocktower.game.ClocktowerRole
import com.feature.clocktower.game.ClocktowerScript
import com.feature.clocktower.game.ClocktowerWinner
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClocktowerGameFileTest {

    private fun sampleSnapshot(finished: Boolean = false): ClocktowerSnapshot {
        val players = listOf(
            ClocktowerPlayer(1, "f1", "墨玄", trueRole = ClocktowerRole.PHILOSOPHER, effectiveRole = ClocktowerRole.CLOCKMAKER, apparentRole = ClocktowerRole.CLOCKMAKER, philosopherOriginalRole = ClocktowerRole.PHILOSOPHER, abilityUsed = true),
            ClocktowerPlayer(2, "f2", "海棠", trueRole = ClocktowerRole.EVIL_TWIN, alive = !finished),
            ClocktowerPlayer(3, "f3", "塞勒", trueRole = ClocktowerRole.ARTIST),
            ClocktowerPlayer(4, "f4", "傻包", trueRole = ClocktowerRole.MUTANT),
            ClocktowerPlayer(5, "f5", "初晴", trueRole = ClocktowerRole.VORTEX, alive = !finished),
        )
        val game = ClocktowerGame(
            day = 2,
            phase = if (finished) ClocktowerPhase.FINISHED else ClocktowerPhase.DAY_PUBLIC,
            players = players,
            script = ClocktowerScript.SECTS_AND_VIOLETS,
            evilTwinSeat = 2,
            goodTwinSeat = 3,
            demonBluffs = listOf(ClocktowerRole.JUGGLER, ClocktowerRole.BARBER, ClocktowerRole.SAGE),
            storyHints = mapOf(2 to listOf("【首夜·爪牙互认】你的恶魔是 5号「初晴」。")),
            winner = if (finished) ClocktowerWinner.GOOD else null,
            winReason = if (finished) "5 号【涡流】已被处决，善良阵营获胜！" else null,
        )
        val table = ClocktowerTable(
            game = game,
            transcript = listOf(
                ClocktowerMessage(
                    day = 1,
                    phase = ClocktowerPhase.FIRST_NIGHT,
                    seat = 2,
                    kind = ClocktowerMsgKind.NIGHT_SECRET,
                    visibility = TableVisibility.Private(2),
                    text = "【首夜·爪牙互认】你的恶魔是 5号「初晴」。",
                ),
                ClocktowerMessage(
                    day = 1,
                    phase = ClocktowerPhase.DAY_WHISPER,
                    seat = 1,
                    kind = ClocktowerMsgKind.WHISPER,
                    visibility = TableVisibility.Participants(setOf(1, 3)),
                    text = "我是钟表匠",
                    reasoning = "先私聊试探一下",
                    usage = TableTokenUsage(input = 100, output = 20),
                ),
            ),
            totalUsage = TableTokenUsage(input = 100, output = 20),
        )
        return ClocktowerSnapshot(
            table = table,
            customPrompt = "本局全员积极盘涡流",
            limitName = "FAST",
            thinkingOff = setOf(2),
            hasHuman = false,
        )
    }

    @Test
    fun `导出的对局文件再读回来局面与配置完全一致`() {
        val snap = sampleSnapshot(finished = false)
        val encoded = ClocktowerGameFile.encode(snap, id = "ct-101", createdAt = 1700000000000L)
        val read = ClocktowerGameFile.read(encoded)

        assertTrue("正常文件应解析成功：$read", read is ClocktowerGameFile.Read.Ok)
        val ok = read as ClocktowerGameFile.Read.Ok
        assertEquals("ct-101", ok.game.id)
        assertEquals(1700000000000L, ok.game.createdAt)
        assertEquals(snap, ok.game.snapshot)
    }

    @Test
    fun `兼容导入带 BOM 的裸快照 JSON`() {
        val snap = sampleSnapshot(finished = true)
        val raw = "\uFEFF" + Json { encodeDefaults = true }.encodeToString(snap)
        val read = ClocktowerGameFile.read(raw)

        assertTrue(read is ClocktowerGameFile.Read.Ok)
        val ok = read as ClocktowerGameFile.Read.Ok
        assertEquals("", ok.game.id)
        assertEquals(0L, ok.game.createdAt)
        assertEquals(snap, ok.game.snapshot)
    }

    @Test
    fun `错误文件格式与未来版本及空玩家均给出明确拒绝原因`() {
        assertTrue(ClocktowerGameFile.read("").let { it is ClocktowerGameFile.Read.Rejected && it.reason.contains("空") })
        assertTrue(ClocktowerGameFile.read("{}").let { it is ClocktowerGameFile.Read.Rejected && it.reason.contains("太短") })
        assertTrue(
            ClocktowerGameFile.read("not a json file at all xxxxxxxxxxxxxxxxxxxxxxxxxxxx")
                .let { it is ClocktowerGameFile.Read.Rejected && it.reason.contains("JSON") },
        )
        val werewolfEnvelope = """{"format":"aifriend.werewolf.game","fileVersion":1,"gameId":"w1","createdAt":1,"table":{}}"""
        assertTrue(
            ClocktowerGameFile.read(werewolfEnvelope)
                .let { it is ClocktowerGameFile.Read.Rejected && it.reason.contains("血染钟楼") },
        )
        val futureFile = """{"format":"${ClocktowerGameFile.FORMAT}","fileVersion":99,"gameId":"x","createdAt":1,"snapshot":{}}"""
        assertTrue(
            ClocktowerGameFile.read(futureFile)
                .let { it is ClocktowerGameFile.Read.Rejected && it.reason.contains("升级") },
        )
        val emptyPlayers = ClocktowerGameFile.encode(
            ClocktowerSnapshot(table = ClocktowerTable(game = ClocktowerGame(players = emptyList()))),
            id = "bad",
            createdAt = 1L,
        )
        assertTrue(
            ClocktowerGameFile.read(emptyPlayers)
                .let { it is ClocktowerGameFile.Read.Rejected && it.reason.contains("缺少玩家") },
        )
    }
}
