package com.feature.undercover.vm

import com.core.ai.entity.IAI
import com.core.ai.model.ChatDelta
import com.core.ai.model.ChatMessage
import com.core.ai.model.Friend
import com.feature.undercover.engine.UndercoverController
import com.feature.undercover.engine.UndercoverMessage
import com.feature.undercover.engine.UndercoverMsgKind
import com.feature.undercover.engine.UndercoverSeatAgent
import com.feature.undercover.engine.UndercoverTable
import com.feature.undercover.engine.persistence.UndercoverSnapshot
import com.feature.undercover.game.SELF_PLAYER_ID
import com.feature.undercover.game.SpeechLength
import com.feature.undercover.game.TurnLimit
import com.feature.undercover.game.UndercoverGame
import com.feature.undercover.game.UndercoverPhase
import com.feature.undercover.game.UndercoverPlayer
import com.feature.undercover.game.UndercoverRole
import com.feature.undercover.game.UndercoverWinner
import com.feature.undercover.store.UndercoverGameStore
import com.feature.undercover.store.UndercoverGameSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class UndercoverRecastTest {

    private class FakeUndercoverStore : UndercoverGameStore {
        val saved = mutableMapOf<String, UndercoverSnapshot>()
        val createdTimes = mutableMapOf<String, Long>()

        override suspend fun save(
            id: String,
            table: UndercoverTable,
            createdAt: Long,
            speechLength: SpeechLength,
            turnLimit: TurnLimit,
            customPrompt: String?,
        ) {
            createdTimes[id] = createdAt
            saved[id] = UndercoverSnapshot(
                table = table,
                speechLength = speechLength,
                turnLimit = turnLimit,
                customPrompt = customPrompt,
            )
        }

        override suspend fun load(id: String): UndercoverSnapshot? = saved[id]

        override suspend fun summaries(): List<UndercoverGameSummary> = saved.map { (id, snap) ->
            UndercoverGameSummary(
                id = id,
                createdAt = createdTimes[id] ?: 1L,
                updatedAt = 2L,
                finished = snap.table.game.isFinished,
                round = snap.table.game.round,
                phase = snap.table.game.phase.name,
                winner = snap.table.game.winner?.name,
                playerCount = snap.table.game.players.size,
                withHuman = snap.table.game.players.any { it.isHuman },
                civilianWord = snap.table.game.civilianWord,
                undercoverWord = snap.table.game.undercoverWord,
            )
        }

        override suspend fun delete(id: String) {
            saved.remove(id)
        }

        override suspend fun deleteFinished() {
            saved.entries.removeAll { it.value.table.game.isFinished }
        }
    }

    private fun friend(id: String, name: String = id, avatar: String? = null) = Friend(
        id = id,
        name = name,
        role = "玩家",
        prompt = "",
        brand = "Deepseek",
        company = "深度求索",
        model = "deepseek-chat",
        avatarPath = avatar,
    )

    private fun samplePlayers(): List<UndercoverPlayer> = listOf(
        UndercoverPlayer(seat = 1, id = SELF_PLAYER_ID, name = "我", role = UndercoverRole.CIVILIAN, word = "可乐", alive = true),
        UndercoverPlayer(seat = 2, id = "f2_deleted", name = "旧二号", role = UndercoverRole.CIVILIAN, word = "可乐", alive = true),
        UndercoverPlayer(seat = 3, id = "f3", name = "三号", role = UndercoverRole.CIVILIAN, word = "可乐", alive = false),
        UndercoverPlayer(seat = 4, id = "f4_deleted", name = "旧四号", role = UndercoverRole.UNDERCOVER, word = "雪碧", alive = true),
    )

    private fun sampleTable(players: List<UndercoverPlayer> = samplePlayers()): UndercoverTable {
        val game = UndercoverGame(
            round = 2,
            phase = UndercoverPhase.VOTE,
            players = players,
            civilianWord = "可乐",
            undercoverWord = "雪碧",
            speakingOrder = listOf(1, 2, 4),
            spokenSeats = setOf(1, 2, 4),
        )
        return UndercoverTable(
            game = game,
            transcript = listOf(
                UndercoverMessage(
                    round = 1,
                    phase = UndercoverPhase.DESCRIBE,
                    seat = 2,
                    kind = UndercoverMsgKind.SPEECH,
                    text = "黑色带气饮料",
                ),
            ),
        )
    }

    @Test
    fun `所有 AI 好友均存在时不需要换人`() {
        val players = listOf(
            UndercoverPlayer(seat = 1, id = SELF_PLAYER_ID, name = "我", role = UndercoverRole.CIVILIAN, word = "可乐"),
            UndercoverPlayer(seat = 2, id = "f2", name = "二号", role = UndercoverRole.CIVILIAN, word = "可乐"),
            UndercoverPlayer(seat = 3, id = "f3", name = "三号", role = UndercoverRole.CIVILIAN, word = "可乐"),
            UndercoverPlayer(seat = 4, id = "f4", name = "四号", role = UndercoverRole.UNDERCOVER, word = "雪碧"),
        )
        val friends = listOf(friend("f2"), friend("f3"), friend("f4"))

        val recast = buildUndercoverRecast("uc-1", sampleTable(players), friends)
        assertNull(recast)
    }

    @Test
    fun `检测到已删除好友时只列出缺失座位并排除在座好友且优先在线候选`() {
        val table = sampleTable()
        val friends = listOf(
            friend("f3", "三号"),
            friend("cand_off", "离线候选"),
            friend("cand_on", "在线候选"),
        )

        val recast = buildUndercoverRecast(
            gameId = "uc-1",
            table = table,
            friends = friends,
            reachableIds = setOf("cand_on"),
        )

        assertNotNull(recast)
        assertEquals(listOf(2, 4), recast!!.seats.map { it.seat })
        assertTrue(recast.reason.contains("2号「旧二号」"))
        assertTrue(recast.reason.contains("4号「旧四号」"))

        val candidateIds = recast.seats.first().candidates.map { it.id }
        assertEquals(listOf("cand_on", "cand_off"), candidateIds)
        assertFalse("在座的 f3 不能出现在候选中", "f3" in candidateIds)
    }

    @Test
    fun `换人保留底牌词汇身份存活与历史发言记录`() {
        val table = sampleTable()
        val updated = applyUndercoverRecast(
            table,
            mapOf(
                2 to friend("new_2", "新二号", "/tmp/2.png"),
                4 to friend("new_4", "新四号", "/tmp/4.png"),
            ),
        )

        val p2 = updated.game.player(2)!!
        assertEquals("new_2", p2.id)
        assertEquals("新二号", p2.name)
        assertEquals("/tmp/2.png", p2.avatarPath)
        assertEquals(UndercoverRole.CIVILIAN, p2.role)
        assertEquals("可乐", p2.word)
        assertTrue(p2.alive)

        val p4 = updated.game.player(4)!!
        assertEquals("new_4", p4.id)
        assertEquals("新四号", p4.name)
        assertEquals(UndercoverRole.UNDERCOVER, p4.role)
        assertEquals("雪碧", p4.word)

        assertEquals(1, updated.transcript.size)
        assertEquals("黑色带气饮料", updated.transcript.single().text)
    }

    @Test
    fun `Controller resume 传入 tableOverride 时立即保存并使用替补好友完成本局`() = runTest {
        val store = FakeUndercoverStore()
        val oldPlayers = listOf(
            UndercoverPlayer(seat = 1, id = "f1_gone", name = "旧一号", role = UndercoverRole.CIVILIAN, word = "可乐", alive = true),
            UndercoverPlayer(seat = 2, id = "f2", name = "二号", role = UndercoverRole.CIVILIAN, word = "可乐", alive = true),
            UndercoverPlayer(seat = 3, id = "f3", name = "三号", role = UndercoverRole.CIVILIAN, word = "可乐", alive = true),
            UndercoverPlayer(seat = 4, id = "f4", name = "四号", role = UndercoverRole.UNDERCOVER, word = "雪碧", alive = true),
        )
        val oldTable = UndercoverTable(
            game = UndercoverGame(
                round = 1,
                phase = UndercoverPhase.VOTE,
                players = oldPlayers,
                civilianWord = "可乐",
                undercoverWord = "雪碧",
                speakingOrder = listOf(1, 2, 3, 4),
                spokenSeats = setOf(1, 2, 3, 4),
            ),
        )
        store.save("uc-resume-1", oldTable, createdAt = 100L, turnLimit = TurnLimit.FAST)

        val swappedTable = applyUndercoverRecast(
            oldTable,
            mapOf(1 to friend("f1_new", "新一号")),
        )

        val invokedFriendIds = mutableSetOf<String>()
        val controller = UndercoverController(
            store = store,
            agentsFor = { player ->
                invokedFriendIds += player.id
                val voteTarget = if (player.seat == 4) 1 else 4
                UndercoverSeatAgent(
                    friendId = player.id,
                    model = "mock-model",
                    thinkingEnabled = false,
                    ai = object : IAI {
                        override var brandName = "AI"
                        override var company = "AI"
                        override var modelSet = mutableSetOf<String>()
                        override val supportsJsonMode = true
                        override suspend fun requestModel() = Unit

                        @Suppress("DEPRECATION")
                        override suspend fun chat(message: String, model: String) = ""

                        override suspend fun chat(
                            messages: List<ChatMessage>,
                            model: String,
                            systemPrompt: String?,
                            enableThinking: Boolean,
                            jsonMode: Boolean,
                            webSearch: Boolean,
                        ): String = """{"target": $voteTarget, "reason": "发言不一致"}"""

                        override fun chatStream(
                            messages: List<ChatMessage>,
                            model: String,
                            systemPrompt: String?,
                            enableThinking: Boolean,
                            jsonMode: Boolean,
                            webSearch: Boolean,
                        ): Flow<ChatDelta> = flow { emit(ChatDelta(content = "测试发言")) }
                    },
                )
            },
            random = Random(3),
        )

        val ok = controller.resume("uc-resume-1", tableOverride = swappedTable)
        assertTrue(ok)
        assertTrue("续局应调用替补好友 f1_new", "f1_new" in invokedFriendIds)
        assertFalse("已删除好友 f1_gone 不应再被调用", "f1_gone" in invokedFriendIds)

        val finalState = controller.state.value
        assertTrue(finalState.finished)
        assertEquals(UndercoverWinner.CIVILIAN, finalState.table?.game?.winner)
        assertEquals("f1_new", store.load("uc-resume-1")?.table?.game?.player(1)?.id)
        assertEquals("新一号", store.load("uc-resume-1")?.table?.game?.player(1)?.name)
    }
}
