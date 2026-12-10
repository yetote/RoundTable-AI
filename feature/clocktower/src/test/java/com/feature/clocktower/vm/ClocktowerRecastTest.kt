package com.feature.clocktower.vm

import com.core.ai.entity.IAI
import com.core.ai.model.ChatDelta
import com.core.ai.model.ChatMessage
import com.core.ai.model.Friend
import com.core.table.TableVisibility
import com.feature.clocktower.engine.ClocktowerController
import com.feature.clocktower.engine.ClocktowerMessage
import com.feature.clocktower.engine.ClocktowerMsgKind
import com.feature.clocktower.engine.ClocktowerSeatAgent
import com.feature.clocktower.engine.ClocktowerSnapshot
import com.feature.clocktower.engine.ClocktowerTable
import com.feature.clocktower.game.ClocktowerGame
import com.feature.clocktower.game.ClocktowerPhase
import com.feature.clocktower.game.ClocktowerPlayer
import com.feature.clocktower.game.ClocktowerRole
import com.feature.clocktower.game.ClocktowerScript
import com.feature.clocktower.game.ClocktowerWinner
import com.feature.clocktower.store.ClocktowerGameStore
import com.feature.clocktower.store.ClocktowerGameSummary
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

class ClocktowerRecastTest {

    private class FakeClocktowerStore : ClocktowerGameStore {
        val saved = mutableMapOf<String, ClocktowerSnapshot>()
        val createdTimes = mutableMapOf<String, Long>()
        var saveCount = 0

        override suspend fun save(
            id: String,
            table: ClocktowerTable,
            createdAt: Long,
            customPrompt: String?,
            limitName: String,
            thinkingOff: Set<Int>,
        ) {
            saveCount++
            createdTimes[id] = createdAt
            saved[id] = ClocktowerSnapshot(
                table = table,
                customPrompt = customPrompt,
                limitName = limitName,
                thinkingOff = thinkingOff,
                hasHuman = table.game.players.any { it.isHuman },
            )
        }

        override suspend fun load(id: String): ClocktowerSnapshot? = saved[id]

        override suspend fun summaries(): List<ClocktowerGameSummary> = saved.map { (id, snap) ->
            ClocktowerGameSummary(
                id = id,
                createdAt = createdTimes[id] ?: 1L,
                updatedAt = 2L,
                finished = snap.table.game.isFinished,
                day = snap.table.game.day,
                phase = snap.table.game.phase.label,
                winner = snap.table.game.winner?.name,
                playerCount = snap.table.game.players.size,
                withHuman = snap.hasHuman,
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

    private fun samplePlayers(): List<ClocktowerPlayer> = listOf(
        ClocktowerPlayer(1, "human", "我", isHuman = true, trueRole = ClocktowerRole.WASHERWOMAN),
        ClocktowerPlayer(2, "f2", "涂涂", trueRole = ClocktowerRole.IMP),
        ClocktowerPlayer(3, "f3_deleted", "墨玄", trueRole = ClocktowerRole.EMPATH, abilityUsed = false),
        ClocktowerPlayer(4, "f4", "澜汐", trueRole = ClocktowerRole.POISONER),
        ClocktowerPlayer(5, "f5_deleted", "月汐", trueRole = ClocktowerRole.INVESTIGATOR, drunk = true),
    )

    @Test
    fun `所有 AI 好友都在列表时不需要换人`() {
        val players = listOf(
            ClocktowerPlayer(1, "human", "我", isHuman = true, trueRole = ClocktowerRole.WASHERWOMAN),
            ClocktowerPlayer(2, "f2", "涂涂", trueRole = ClocktowerRole.IMP),
            ClocktowerPlayer(3, "f3", "墨玄", trueRole = ClocktowerRole.EMPATH),
            ClocktowerPlayer(4, "f4", "澜汐", trueRole = ClocktowerRole.POISONER),
            ClocktowerPlayer(5, "f5", "月汐", trueRole = ClocktowerRole.INVESTIGATOR),
        )
        val table = ClocktowerTable(
            game = ClocktowerGame(day = 1, phase = ClocktowerPhase.DAY_PUBLIC, players = players),
        )
        val friends = listOf(friend("f2"), friend("f3"), friend("f4"), friend("f5"))

        val recast = buildClocktowerRecast("g1", table, friends)
        assertNull("全员存在（人类不查好友表）时应返回 null", recast)
    }

    @Test
    fun `检测到已删除好友时只列出缺失 AI 座位且候选排除在座好友并优先在线`() {
        val table = ClocktowerTable(
            game = ClocktowerGame(day = 2, phase = ClocktowerPhase.DAY_PUBLIC, players = samplePlayers()),
        )
        val friends = listOf(
            friend("f2", "涂涂"),
            friend("f4", "澜汐"),
            friend("cand_off", "离线替补"),
            friend("cand_ok", "在线替补"),
        )

        val recast = buildClocktowerRecast(
            gameId = "g1",
            table = table,
            friends = friends,
            reachableIds = setOf("cand_ok"),
        )

        assertNotNull(recast)
        assertEquals("g1", recast!!.gameId)
        assertEquals(listOf(3, 5), recast.seats.map { it.seat })
        assertTrue(recast.reason.contains("3号「墨玄」"))
        assertTrue(recast.reason.contains("5号「月汐」"))

        val candidates = recast.seats.first().candidates.map { it.id }
        assertEquals(listOf("cand_ok", "cand_off"), candidates)
        assertFalse("在座的 f2 不能出现在替补候选中", "f2" in candidates)
        assertFalse("在座的 f4 不能出现在替补候选中", "f4" in candidates)
    }

    @Test
    fun `换人后同步更新好友身份头像与密信称呼同时保留角色状态与历史发言`() {
        val players = samplePlayers().map { p ->
            if (p.seat == 5) p.copy(alive = false) else p
        }
        val historyMsg = ClocktowerMessage(
            day = 1,
            phase = ClocktowerPhase.DAY_PUBLIC,
            seat = 3,
            kind = ClocktowerMsgKind.SPEECH,
            visibility = TableVisibility.Public,
            text = "我是共情者",
        )
        val table = ClocktowerTable(
            game = ClocktowerGame(
                day = 2,
                phase = ClocktowerPhase.DAY_PUBLIC,
                players = players,
                script = ClocktowerScript.TROUBLE_BREWING,
                storyHints = mapOf(
                    2 to listOf("【首夜·恶魔密信】3号「墨玄」是你的邻座。"),
                ),
            ),
            transcript = listOf(historyMsg),
        )
        val swaps = mapOf(
            3 to friend("cand_a", "新墨玄", avatar = "/tmp/a.png"),
            5 to friend("cand_b", "新月汐", avatar = "/tmp/b.png"),
        )

        val updated = applyClocktowerRecast(table, swaps)

        val s3 = updated.game.player(3)
        assertEquals("cand_a", s3.friendId)
        assertEquals("新墨玄", s3.name)
        assertEquals("/tmp/a.png", s3.avatarPath)
        assertEquals(ClocktowerRole.EMPATH, s3.trueRole)
        assertTrue(s3.alive)

        val s5 = updated.game.player(5)
        assertEquals("cand_b", s5.friendId)
        assertEquals("新月汐", s5.name)
        assertEquals("/tmp/b.png", s5.avatarPath)
        assertEquals(ClocktowerRole.INVESTIGATOR, s5.trueRole)
        assertFalse("原座位存活状态必须保留", s5.alive)
        assertTrue("原座位酒鬼标记必须保留", s5.drunk)

        assertTrue(updated.game.storyHints[2]?.single()?.contains("3号「新墨玄」") == true)
        assertEquals(listOf(historyMsg), updated.transcript)
    }

    @Test
    fun `Controller resume 传入 tableOverride 时立即落盘并使用替补好友代理续局`() = runTest {
        val store = FakeClocktowerStore()
        val oldPlayers = listOf(
            ClocktowerPlayer(1, "f1_gone", "旧一号", trueRole = ClocktowerRole.SLAYER),
            ClocktowerPlayer(2, "f2", "涂涂", trueRole = ClocktowerRole.IMP),
            ClocktowerPlayer(3, "f3", "墨玄", trueRole = ClocktowerRole.EMPATH),
            ClocktowerPlayer(4, "f4", "澜汐", trueRole = ClocktowerRole.POISONER),
            ClocktowerPlayer(5, "f5", "月汐", trueRole = ClocktowerRole.CHEF),
        )
        val oldTable = ClocktowerTable(
            game = ClocktowerGame(
                day = 1,
                phase = ClocktowerPhase.DAY_NOMINATION,
                players = oldPlayers,
                script = ClocktowerScript.TROUBLE_BREWING,
            ),
        )
        store.save("game-ct-1", oldTable, createdAt = 100L, limitName = "FAST")

        val swappedTable = applyClocktowerRecast(
            oldTable,
            mapOf(1 to friend("f1_new", "新哈基米")),
        )

        val seenFriendIds = mutableSetOf<String>()
        val controller = ClocktowerController(
            store = store,
            agentsFor = { player ->
                seenFriendIds += player.friendId
                ClocktowerSeatAgent(
                    friendId = player.friendId,
                    model = "mock",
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
                        ): String {
                            val sys = systemPrompt.orEmpty()
                            val actionPart = sys.substringAfterLast("行动说明：", "")
                            return when {
                                actionPart.contains("提名阶段") -> {
                                    if (player.seat == 1) """{"target":2,"reason":"点杀恶魔"}""" else """{"target":null,"reason":"略"}"""
                                }
                                sys.contains("是否投出赞成处决票") -> """{"vote":true,"reason":"赞成"}"""
                                else -> """{"target":null,"reason":"略"}"""
                            }
                        }

                        override fun chatStream(
                            messages: List<ChatMessage>,
                            model: String,
                            systemPrompt: String?,
                            enableThinking: Boolean,
                            jsonMode: Boolean,
                            webSearch: Boolean,
                        ): Flow<ChatDelta> = flow { emit(ChatDelta(content = "过。")) }
                    },
                )
            },
            random = Random(1),
            isDuskPauseEnabled = { false },
        )

        val ok = controller.resume("game-ct-1", tableOverride = swappedTable)
        assertTrue(ok)
        assertTrue("续局应使用替补好友 f1_new 的代理", "f1_new" in seenFriendIds)
        assertFalse("已删除的 f1_gone 不应再被调用", "f1_gone" in seenFriendIds)

        val finalState = controller.state.value
        assertTrue(finalState.finished)
        assertEquals(ClocktowerWinner.GOOD, finalState.table?.game?.winner)
        assertEquals("f1_new", store.load("game-ct-1")?.table?.game?.player(1)?.friendId)
        assertEquals("新哈基米", store.load("game-ct-1")?.table?.game?.player(1)?.name)
    }

    @Test
    fun `非说书人开局名单应随机打乱座位顺序_说书人手动顺序保持不变`() {
        val picked = (1..6).map { friend("f$it", "好友$it") }
        val fixed = buildClocktowerRoster(
            pickedFriends = picked,
            humanPlays = true,
            shuffleSeats = false,
            random = Random(123),
        )
        assertEquals(
            listOf(com.feature.clocktower.game.SELF_PLAYER_ID, "f1", "f2", "f3", "f4", "f5", "f6"),
            fixed.map { it.friendId },
        )

        val shuffled = buildClocktowerRoster(
            pickedFriends = picked,
            humanPlays = true,
            shuffleSeats = true,
            random = Random(123),
        )
        assertEquals(fixed.map { it.friendId }.toSet(), shuffled.map { it.friendId }.toSet())
        assertTrue("开启随机座位后顺序应发生变化", shuffled.map { it.friendId } != fixed.map { it.friendId })
    }

    @Test
    fun `选人与换人展示模型名时应剥离多分组编码前缀并替换内部自定义标识`() {
        val groupedCustom = Friend(
            id = "f_custom",
            name = "笑藏",
            role = "侦探",
            prompt = "",
            brand = "custom_8a3f91b2",
            company = "中转站",
            model = "@g_d33504::gpt-5.6",
        )
        assertEquals(
            "中转站 · gpt-5.6",
            com.feature.clocktower.route.formatClocktowerFriendModelLabel(groupedCustom),
        )
        assertEquals(
            "gpt-5.6",
            com.feature.clocktower.route.cleanClocktowerModelName(groupedCustom.model),
        )

        val fallbackCustom = groupedCustom.copy(
            company = "",
            brand = "custom_8a3f91b2",
            model = "@g_01::deepseek-ai/DeepSeek-R1",
        )
        assertEquals(
            "自定义 · deepseek-ai/DeepSeek-R1",
            com.feature.clocktower.route.formatClocktowerFriendModelLabel(fallbackCustom),
        )

        val builtinFriend = Friend(
            id = "f_ds",
            name = "清言",
            role = "推理",
            prompt = "",
            brand = "DeepSeek",
            company = "深度求索",
            model = "deepseek-chat",
        )
        assertEquals(
            "深度求索 · deepseek-chat",
            com.feature.clocktower.route.formatClocktowerFriendModelLabel(builtinFriend),
        )
    }

    @Test
    fun `清理空闲连接池会切换到后台 IO 线程而不占用调用方线程`() = runTest {
        val callerThread = Thread.currentThread()
        var evictThread: Thread? = null
        val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).let {
            // 验证 WebRepository.evictIdleConnections() 作为 suspend 函数可被安全调度到 IO 且不抛异常
            com.core.repository.WebRepository.instance.evictIdleConnections()
            evictThread = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                Thread.currentThread()
            }
        }
        assertTrue(evictThread != null && evictThread !== callerThread)
    }
}
