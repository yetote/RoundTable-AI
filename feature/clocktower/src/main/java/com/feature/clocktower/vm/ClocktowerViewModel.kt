package com.feature.clocktower.vm

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.core.ai.entity.IAI
import com.core.ai.factory.AIFactory
import com.core.ai.model.Friend
import com.core.ai.model.toFriend
import com.core.ai.probe.ApiCheck
import com.core.ai.probe.FriendProbeStore
import com.core.ai.probe.ProbeModelKey
import com.core.ai.probe.ProbeProgress
import com.core.repository.settings.CustomGroupCodec
import com.core.repository.storage.AIProviderSettings
import com.core.repository.storage.ClocktowerSettings
import com.core.repository.storage.FriendRepository
import com.core.repository.storage.TTSProviderSettings
import com.core.table.RetryDecision
import com.core.table.RetryableAI
import com.core.table.TableHumanSeatAI
import com.core.table.TableRetryPrompt
import com.core.tts.CloudSpeechEngine
import com.core.tts.SpeechEngine
import com.feature.clocktower.engine.ClocktowerController
import com.feature.clocktower.engine.ClocktowerSeatAgent
import com.feature.clocktower.engine.ClocktowerSnapshot
import com.feature.clocktower.engine.ClocktowerTable
import com.feature.clocktower.engine.ClocktowerUiState
import com.feature.clocktower.game.ClocktowerGame
import com.feature.clocktower.game.ClocktowerPlayer
import com.feature.clocktower.game.ClocktowerRole
import com.feature.clocktower.game.ClocktowerScript
import com.feature.clocktower.game.ClocktowerSeatProfile
import com.feature.clocktower.game.ClocktowerSetupRules
import com.feature.clocktower.game.SELF_PLAYER_ID
import com.feature.clocktower.store.ClocktowerGameFile
import com.feature.clocktower.store.ClocktowerGameSummary
import com.feature.clocktower.store.ClocktowerStore
import java.io.ByteArrayOutputStream
import java.util.UUID
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ClocktowerRecordView(
    val id: String,
    val table: ClocktowerTable,
)

data class ClocktowerNotice(
    val text: String,
    val error: Boolean = false,
)

data class ClocktowerRecastSeat(
    val seat: Int,
    val oldName: String,
    val gone: Boolean,
    val candidates: List<Friend>,
)

data class ClocktowerRecast(
    val gameId: String,
    val reason: String,
    val seats: List<ClocktowerRecastSeat>,
)

internal fun buildClocktowerRoster(
    pickedFriends: List<Friend>,
    humanPlays: Boolean,
    shuffleSeats: Boolean,
    random: Random = Random.Default,
): List<ClocktowerSeatProfile> {
    val base = buildList {
        if (humanPlays) add(ClocktowerSeatProfile(friendId = SELF_PLAYER_ID, name = "我", isHuman = true))
        pickedFriends.forEach { f ->
            add(ClocktowerSeatProfile(friendId = f.id, name = f.name, avatarPath = f.avatarPath, isHuman = false))
        }
    }
    return if (shuffleSeats) base.shuffled(random) else base
}

internal fun buildClocktowerRecast(
    gameId: String,
    table: ClocktowerTable,
    friends: List<Friend>,
    reachableIds: Set<String> = emptySet(),
): ClocktowerRecast? {
    val friendsById = friends.associateBy { it.id }
    val missing = table.game.players.filter { !it.isHuman && friendsById[it.friendId] == null }
    if (missing.isEmpty()) return null
    val retainedIds = table.game.players
        .filter { !it.isHuman && friendsById[it.friendId] != null }
        .map { it.friendId }
        .toSet()
    val candidates = friends
        .filter { it.id !in retainedIds }
        .sortedByDescending { it.id in reachableIds }
    val seats = missing.map { player ->
        ClocktowerRecastSeat(
            seat = player.seat,
            oldName = player.name,
            gone = true,
            candidates = candidates,
        )
    }
    val names = missing.joinToString("、") { "${it.seat}号「${it.name}」" }
    return ClocktowerRecast(
        gameId = gameId,
        reason = "原局 $names 已不在好友列表中",
        seats = seats,
    )
}

internal fun applyClocktowerRecast(
    table: ClocktowerTable,
    swaps: Map<Int, Friend>,
): ClocktowerTable {
    var updatedGame = table.game
    swaps.toSortedMap().forEach { (seat, friend) ->
        updatedGame = updatedGame.swapSeatIdentity(
            seat = seat,
            friendId = friend.id,
            name = friend.name,
            avatarPath = friend.avatarPath,
        )
    }
    return table.copy(game = updatedGame)
}

class ClocktowerViewModel(application: Application) : AndroidViewModel(application) {

    private val store = ClocktowerStore(application)
    private val friendRepository = FriendRepository(application)
    private val providerSettings = AIProviderSettings(application)
    private val ttsSettings = TTSProviderSettings(application)
    private val clocktowerSettings = ClocktowerSettings(application)
    private val aiFactory = AIFactory()

    private val speechEngine: SpeechEngine = CloudSpeechEngine(application)
    private val speechPlayer = ClocktowerSpeechPlayer(
        scope = viewModelScope,
        engine = speechEngine,
    )

    val autoSpeak: StateFlow<Boolean> = speechPlayer.autoSpeak
    val speechReady: StateFlow<Boolean> = speechPlayer.speechReady
    val revealedIndex: StateFlow<Int> = speechPlayer.revealedIndex
    val speakingSeat: StateFlow<Int?> = speechPlayer.speakingSeat
    val speechBusy: StateFlow<Boolean> = speechPlayer.speechBusy

    private val _showThinking = MutableStateFlow(false)
    val showThinking: StateFlow<Boolean> = _showThinking.asStateFlow()

    private val _personaOn = MutableStateFlow(true)
    val personaOn: StateFlow<Boolean> = _personaOn.asStateFlow()

    private val _bubbleVisible = MutableStateFlow<Map<Int, Boolean>>(emptyMap())
    val bubbleVisible: StateFlow<Map<Int, Boolean>> = _bubbleVisible.asStateFlow()

    private val _seatThinking = MutableStateFlow<Map<Int, Boolean>>(emptyMap())
    val seatThinking: StateFlow<Map<Int, Boolean>> = _seatThinking.asStateFlow()

    private val _dayDraft = MutableStateFlow("")
    val dayDraft: StateFlow<String> = _dayDraft.asStateFlow()

    private val _friends = MutableStateFlow<List<Friend>>(emptyList())
    val friends: StateFlow<List<Friend>> = _friends.asStateFlow()

    private val _summaries = MutableStateFlow<List<ClocktowerGameSummary>>(emptyList())
    val summaries: StateFlow<List<ClocktowerGameSummary>> = _summaries.asStateFlow()

    private val _apiChecks = MutableStateFlow<Map<String, ApiCheck>>(emptyMap())
    val apiChecks: StateFlow<Map<String, ApiCheck>> = _apiChecks.asStateFlow()

    private val _localProbing = MutableStateFlow(false)
    val probeProgress: StateFlow<ProbeProgress> = FriendProbeStore.progress
    val probing: StateFlow<Boolean> = combine(_localProbing, FriendProbeStore.progress) { local, prog ->
        local || prog.active
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _starting = MutableStateFlow(false)
    val starting: StateFlow<Boolean> = _starting.asStateFlow()

    private val _historyError = MutableStateFlow<String?>(null)
    val historyError: StateFlow<String?> = _historyError.asStateFlow()

    private val _notice = MutableStateFlow<ClocktowerNotice?>(null)
    val notice: StateFlow<ClocktowerNotice?> = _notice.asStateFlow()

    private val _setupError = MutableStateFlow<String?>(null)
    val setupError: StateFlow<String?> = _setupError.asStateFlow()

    private val _recordView = MutableStateFlow<ClocktowerRecordView?>(null)
    val recordView: StateFlow<ClocktowerRecordView?> = _recordView.asStateFlow()

    private val _recast = MutableStateFlow<ClocktowerRecast?>(null)
    val recast: StateFlow<ClocktowerRecast?> = _recast.asStateFlow()

    private var friendById: Map<String, Friend> = emptyMap()
    private var probeJob: Job? = null
    private var playJob: Job? = null
    private var leaveSaveJob: Job? = null
    private val humanSeatAi = TableHumanSeatAI()

    private val controller = ClocktowerController(
        store = store,
        agentsFor = ::buildSeatAgent,
        awaitSpeechCatchUp = { t -> speechPlayer.awaitCaughtUp(t.transcript.size) },
        storytellerAi = humanSeatAi,
        isDuskPauseEnabled = { speechPlayer.autoSpeak.value },
    )
    val state: StateFlow<ClocktowerUiState> = controller.state
    val retryPrompt: StateFlow<TableRetryPrompt?> = controller.retryCoordinator.prompt
    val pacingLimit = controller.pacing.limit
    val pacingThinkingOff = controller.pacing.thinkingOff
    val pacingPublicThinkingOff = controller.pacing.publicThinkingOff
    val pacingTimings = controller.pacing.timings

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { providerSettings.load() }
                runCatching { ttsSettings.load() }
            }
            speechPlayer.refreshAfterCredentialsLoaded()
        }
        viewModelScope.launch {
            runCatching { clocktowerSettings.personaOn.collect { _personaOn.value = it } }
        }
        viewModelScope.launch {
            friendRepository.observe().collect { list ->
                val converted = list.map { it.toFriend() }
                _friends.value = converted
                friendById = converted.associateBy { it.id }
                _apiChecks.value = FriendProbeStore.resolveForFriends(converted)
            }
        }
        viewModelScope.launch {
            FriendProbeStore.checks.collect { _: Map<ProbeModelKey, ApiCheck> ->
                _apiChecks.value = FriendProbeStore.resolveForFriends(_friends.value)
            }
        }
        viewModelScope.launch {
            controller.state.collect { ui ->
                val t = ui.table
                if (t != null) {
                    val humanSeat = t.game.players.firstOrNull { it.isHuman }?.seat
                    speechPlayer.offer(t.transcript, humanSeat)
                }
            }
        }
        refreshSummaries()
    }

    fun refresh() = refreshSummaries()

    private fun refreshSummaries() {
        viewModelScope.launch {
            _summaries.value = runCatching { store.summaries() }.getOrDefault(emptyList())
        }
    }

    fun probeAll(force: Boolean = true) {
        if (probing.value || _starting.value) return
        probeJob = viewModelScope.launch(Dispatchers.IO) {
            _localProbing.value = true
            try {
                FriendProbeStore.probe(
                    friends = _friends.value,
                    force = force,
                    loadCredentials = {
                        withContext(Dispatchers.IO) { runCatching { providerSettings.load() } }
                    },
                    aiFor = ::aiFor,
                )
            } finally {
                _localProbing.value = false
                probeJob = null
            }
        }
    }

    fun cancelProbe() {
        probeJob?.cancel()
        probeJob = null
    }

    fun startNewGame(
        selectedFriendIds: List<String>,
        humanPlays: Boolean,
        turnLimitKey: String,
        forcedRoleKey: String?,
        customPrompt: String,
        humanStoryteller: Boolean = false,
        manualRolesByFriendId: Map<String, String> = emptyMap(),
        drunkApparentRoleKey: String? = null,
        lunaticApparentRoleKey: String? = null,
        redHerringSeat: Int? = null,
        goodTwinSeat: Int? = null,
        grandmotherChildSeat: Int? = null,
        scriptKey: String = ClocktowerScript.TROUBLE_BREWING.name,
    ) {
        if (_starting.value || probing.value) return
        _setupError.value = null
        val script = ClocktowerScript.entries.firstOrNull { it.name == scriptKey } ?: ClocktowerScript.TROUBLE_BREWING
        val actualHumanPlays = humanPlays && !humanStoryteller
        val pickedFriends = selectedFriendIds.mapNotNull { friendById[it] }
        val roster = buildClocktowerRoster(
            pickedFriends = pickedFriends,
            humanPlays = actualHumanPlays,
            shuffleSeats = !humanStoryteller,
        )
        if (roster.size !in ClocktowerSetupRules.MIN_PLAYERS..ClocktowerSetupRules.MAX_PLAYERS) {
            _setupError.value = "血染钟楼需要 ${ClocktowerSetupRules.MIN_PLAYERS}–${ClocktowerSetupRules.MAX_PLAYERS} 名玩家"
            return
        }
        val manualRolesBySeat = if (humanStoryteller) {
            val mapped = pickedFriends.mapIndexedNotNull { idx, f ->
                val roleKey = manualRolesByFriendId[f.id] ?: return@mapIndexedNotNull null
                val role = ClocktowerRole.entries.firstOrNull { it.name == roleKey } ?: return@mapIndexedNotNull null
                (idx + 1) to role
            }.toMap()
            if (mapped.size != pickedFriends.size) {
                _setupError.value = "请为全部 ${pickedFriends.size} 位玩家指定有效角色"
                return
            }
            val check = ClocktowerSetupRules.validateManualDistribution(
                pickedFriends.indices.map { mapped.getValue(it + 1) },
                script = script,
            )
            if (!check.valid) {
                _setupError.value = check.error ?: "角色配比不符合《${script.zhName}》规则"
                return
            }
            mapped
        } else {
            null
        }
        val drunkApparentRole = drunkApparentRoleKey?.let { key ->
            ClocktowerRole.entries.firstOrNull { it.name == key }
        }
        val lunaticApparentRole = lunaticApparentRoleKey?.let { key ->
            ClocktowerRole.entries.firstOrNull { it.name == key }
        }
        val forcedRole = if (actualHumanPlays) {
            forcedRoleKey?.let { key -> ClocktowerRole.entries.firstOrNull { it.name == key } }
        } else {
            null
        }
        if (forcedRole?.requiresStoryteller == true && !humanStoryteller) {
            _setupError.value = "【${forcedRole.zhName}】需要说书人现场裁定，必须选择「扮演说书人」"
            return
        }

        playJob?.cancel()
        playJob = viewModelScope.launch(Dispatchers.IO) {
            leaveSaveJob?.join()
            _starting.value = true
            val ready = try {
                FriendProbeStore.probe(
                    friends = pickedFriends,
                    force = false,
                    loadCredentials = {
                        withContext(Dispatchers.IO) { runCatching { providerSettings.load() } }
                    },
                    aiFor = ::aiFor,
                )
            } finally {
                _starting.value = false
            }
            if (!ready) {
                _setupError.value = "部分选中好友的模型未通过连通性检测，请先检查 API Key 或更换成员"
                return@launch
            }
            speechPlayer.stop(clearQueue = true)
            speechPlayer.reset(0)
            _bubbleVisible.value = emptyMap()
            _dayDraft.value = ""
            _seatThinking.value = roster.mapIndexed { idx, p ->
                (idx + 1) to (!p.isHuman && (friendById[p.friendId]?.thinkingEnabled == true))
            }.toMap()
            configureSeatVoicesByRoster(roster)
            try {
                controller.startNew(
                    roster = roster,
                    limitName = turnLimitKey,
                    customPrompt = customPrompt.trim().takeIf { it.isNotEmpty() },
                    forcedHumanRole = forcedRole,
                    humanStoryteller = humanStoryteller,
                    manualRolesBySeat = manualRolesBySeat,
                    drunkApparentRole = drunkApparentRole,
                    lunaticApparentRole = lunaticApparentRole,
                    redHerringSeat = redHerringSeat,
                    goodTwinSeat = goodTwinSeat,
                    grandmotherChildSeat = grandmotherChildSeat,
                    script = script,
                )
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                refreshSummaries()
            }
        }
    }

    fun cancelStart() {
        if (!_starting.value) return
        playJob?.cancel()
        playJob = null
        _starting.value = false
    }

    fun resumeGame(id: String) {
        playJob?.cancel()
        playJob = viewModelScope.launch(Dispatchers.IO) {
            leaveSaveJob?.join()
            _historyError.value = null
            _recast.value = null
            runCatching { providerSettings.load() }
            val snap = store.load(id)
            if (snap == null) {
                _historyError.value = "该存档无法读取"
                return@launch
            }
            val currentFriends = _friends.value.ifEmpty {
                runCatching { friendRepository.load().map { it.toFriend() } }.getOrDefault(emptyList())
            }.also { loaded ->
                if (loaded.isNotEmpty() && friendById.isEmpty()) {
                    _friends.value = loaded
                    friendById = loaded.associateBy { it.id }
                }
            }
            val reachableIds = _apiChecks.value
                .filterValues { it.state == com.core.ai.probe.ApiCheckState.OK }
                .keys
            val pendingRecast = buildClocktowerRecast(
                gameId = id,
                table = snap.table,
                friends = currentFriends,
                reachableIds = reachableIds,
            )
            if (pendingRecast != null) {
                _recast.value = pendingRecast
                _historyError.value = "部分原局好友已被删除，请选择替补好友后继续这一局"
                return@launch
            }
            speechPlayer.stop(clearQueue = true)
            speechPlayer.reset(snap.table.transcript.size)
            _bubbleVisible.value = emptyMap()
            _dayDraft.value = ""
            _seatThinking.value = snap.table.game.players.associate { p ->
                p.seat to (!p.isHuman && (friendById[p.friendId]?.thinkingEnabled == true))
            }
            configureSeatVoicesByPlayers(snap.table.game.players)
            try {
                controller.resume(id)
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                refreshSummaries()
            }
        }
    }

    fun swapSeatsAndResume(gameId: String, swaps: Map<Int, String>) {
        if (swaps.isEmpty()) return
        playJob?.cancel()
        playJob = viewModelScope.launch(Dispatchers.IO) {
            leaveSaveJob?.join()
            _historyError.value = null
            runCatching { providerSettings.load() }
            val snap = store.load(gameId)
            if (snap == null) {
                _recast.value = null
                _historyError.value = "该存档无法读取"
                return@launch
            }
            val currentFriends = _friends.value.ifEmpty {
                runCatching { friendRepository.load().map { it.toFriend() } }.getOrDefault(emptyList())
            }.also { loaded ->
                if (loaded.isNotEmpty() && friendById.isEmpty()) {
                    _friends.value = loaded
                    friendById = loaded.associateBy { it.id }
                }
            }
            val friendsMap = currentFriends.associateBy { it.id }
            val pickedFriends = mutableMapOf<Int, Friend>()
            for ((seat, newFriendId) in swaps) {
                val player = snap.table.game.findPlayer(seat)
                if (player == null || player.isHuman) {
                    _historyError.value = "换人座位无效，请重试"
                    return@launch
                }
                val friend = friendsMap[newFriendId]
                if (friend == null) {
                    _historyError.value = "选中的替补好友不存在，请重新选择"
                    return@launch
                }
                pickedFriends[seat] = friend
            }
            if (pickedFriends.values.map { it.id }.toSet().size != pickedFriends.size) {
                _historyError.value = "同一位好友不能同时替补多个座位"
                return@launch
            }
            val retainedIds = snap.table.game.players
                .filter { !it.isHuman && it.seat !in pickedFriends.keys }
                .map { it.friendId }
                .toSet()
            if (pickedFriends.values.any { it.id in retainedIds }) {
                _historyError.value = "替补好友已在当前对局中，请更换其他好友"
                return@launch
            }

            val updatedTable = applyClocktowerRecast(snap.table, pickedFriends)
            _recast.value = null
            speechPlayer.stop(clearQueue = true)
            speechPlayer.reset(updatedTable.transcript.size)
            _bubbleVisible.value = emptyMap()
            _dayDraft.value = ""
            _seatThinking.value = updatedTable.game.players.associate { p ->
                p.seat to (!p.isHuman && (friendsMap[p.friendId]?.thinkingEnabled == true))
            }
            configureSeatVoicesByPlayers(updatedTable.game.players)
            try {
                controller.resume(gameId, tableOverride = updatedTable)
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                refreshSummaries()
            }
        }
    }

    fun clearRecast() {
        _recast.value = null
    }

    fun clearNotice() {
        _notice.value = null
    }

    fun notify(text: String, error: Boolean = false) {
        _notice.value = ClocktowerNotice(text = text, error = error)
    }

    suspend fun readSnapshot(id: String): Pair<ClocktowerSnapshot, Long>? {
        leaveSaveJob?.join()
        val snap = store.load(id) ?: return null
        val createdAt = runCatching { store.summaries().firstOrNull { it.id == id }?.createdAt }.getOrNull()
            ?: System.currentTimeMillis()
        return snap to createdAt
    }

    fun importGame(uri: Uri) {
        viewModelScope.launch {
            _notice.value = null
            _historyError.value = null
            val text = withContext(Dispatchers.IO) {
                runCatching { readImportText(uri) }
            }.getOrElse { err ->
                _notice.value = ClocktowerNotice("这个文件读不出来：${err.message ?: "没有读取权限"}", error = true)
                return@launch
            }
            when (val read = ClocktowerGameFile.read(text)) {
                is ClocktowerGameFile.Read.Rejected ->
                    _notice.value = ClocktowerNotice(read.reason, error = true)

                is ClocktowerGameFile.Read.Ok -> {
                    val gameFile = read.game
                    val (id, copied) = resolveImportId(gameFile.id)
                    val createdAt = gameFile.createdAt.takeIf { it > 0L } ?: System.currentTimeMillis()
                    val snap = gameFile.snapshot
                    runCatching {
                        store.save(
                            id = id,
                            table = snap.table,
                            createdAt = createdAt,
                            customPrompt = snap.customPrompt,
                            limitName = snap.limitName,
                            thinkingOff = snap.thinkingOff,
                        )
                    }.onFailure { err ->
                        _notice.value = ClocktowerNotice("写入存档失败：${err.message ?: "存储空间不足"}", error = true)
                        return@launch
                    }
                    refreshSummaries()
                    _notice.value = ClocktowerNotice(buildImportMessage(snap.table.game, copied))
                }
            }
        }
    }

    private fun readImportText(uri: Uri): String {
        val resolver = getApplication<Application>().contentResolver
        val stream = resolver.openInputStream(uri)
            ?: throw IllegalStateException("拿不到文件内容")
        val maxImportBytes = 8 * 1024 * 1024
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > maxImportBytes) {
                    throw IllegalStateException("文件超过 8MB，不像是一局对局")
                }
            }
            return out.toString("UTF-8")
        }
    }

    private suspend fun resolveImportId(preferred: String): Pair<String, Boolean> {
        val base = preferred.ifBlank { UUID.randomUUID().toString() }
        if (store.load(base) == null) return base to false
        var n = 2
        while (store.load("$base-import$n") != null) n++
        return "$base-import$n" to true
    }

    private fun buildImportMessage(game: ClocktowerGame, copied: Boolean): String {
        val shape = "${game.script.zhName} · ${game.players.size} 人局 · 第 ${game.day} 天" +
            if (game.isFinished) "结束" else "，还没打完"
        val head = if (copied) "这一局列表里已经有了，已另存一份：" else "已导入："
        val tail = if (game.isFinished) "" else "。要接着打，参与的 AI 角色得都在这台手机上"
        return head + shape + tail
    }

    fun openRecord(id: String) {
        viewModelScope.launch {
            leaveSaveJob?.join()
            val snap = store.load(id)
            if (snap == null) {
                _historyError.value = "该对局记录读取失败"
                return@launch
            }
            _recordView.value = ClocktowerRecordView(id = id, table = snap.table)
        }
    }

    fun closeRecord() {
        _recordView.value = null
    }

    fun deleteGame(id: String) {
        viewModelScope.launch {
            leaveSaveJob?.join()
            if (state.value.gameId == id) leaveTable()
            store.delete(id)
            refreshSummaries()
        }
    }

    fun clearFinished() {
        viewModelScope.launch {
            store.deleteFinished()
            refreshSummaries()
        }
    }

    fun leaveTable() {
        val activeJob = playJob
        playJob = null
        speechPlayer.stop(clearQueue = true)
        controller.closeTable()
        if (activeJob != null) {
            leaveSaveJob = viewModelScope.launch {
                runCatching { activeJob.cancelAndJoin() }
                refreshSummaries()
            }
        } else {
            refreshSummaries()
        }
    }

    fun toggleAutoSpeak() {
        setAutoSpeak(!speechPlayer.autoSpeak.value)
    }

    fun setAutoSpeak(enabled: Boolean) {
        val size = state.value.table?.transcript?.size ?: 0
        speechPlayer.setAutoSpeak(enabled, size)
    }

    fun toggleShowThinking() {
        _showThinking.value = !_showThinking.value
    }

    fun setShowThinking(enabled: Boolean) {
        _showThinking.value = enabled
    }

    fun hideThinkingBubble(seat: Int) = setBubbleVisible(seat, false)

    fun setBubbleVisible(seat: Int, visible: Boolean) {
        _bubbleVisible.update { it + (seat to visible) }
    }

    fun setTurnLimit(limitName: String) {
        viewModelScope.launch {
            controller.updateLimitAndSave(limitName)
        }
    }

    fun setSeatThinking(seat: Int, on: Boolean) {
        viewModelScope.launch {
            controller.setSeatThinking(seat, on)
        }
    }

    fun updateDraft(text: String) {
        _dayDraft.value = text
    }

    fun swapSeatInGame(seat: Int, newFriendId: String) {
        val previous = playJob
        playJob = viewModelScope.launch(Dispatchers.IO) {
            previous?.cancelAndJoin()
            controller.retryCoordinator.cancelAll()
            speechPlayer.stop(clearQueue = true)
            val currentTable = controller.state.value.table ?: return@launch
            if (currentTable.game.isFinished) return@launch
            val oldPlayer = currentTable.game.players.firstOrNull { it.seat == seat } ?: return@launch
            if (oldPlayer.isHuman) return@launch

            val targetFriend = friendById[newFriendId] ?: run {
                _historyError.value = "换人的好友资料找不到了，请重试"
                return@launch
            }
            if (currentTable.game.players.any { it.friendId == newFriendId }) {
                _historyError.value = "${targetFriend.name} 已经在这局里了，请换一位不在场上的好友"
                return@launch
            }

            val updatedGame = currentTable.game.swapSeatIdentity(
                seat = seat,
                friendId = targetFriend.id,
                name = targetFriend.name,
                avatarPath = targetFriend.avatarPath,
            )
            val newTable = currentTable.copy(game = updatedGame)
            controller.pacing.resetSeat(seat)
            _seatThinking.update { it + (seat to targetFriend.thinkingEnabled) }
            configureSeatVoicesByPlayers(updatedGame.players)
            speechPlayer.reset(newTable.transcript.size)
            try {
                controller.swapSeatAndResume(newTable)
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                refreshSummaries()
            }
        }
    }

    fun nudgeThinking() = controller.nudgeThinking()

    fun resolveRetry(retry: Boolean) {
        controller.retryCoordinator.resolve(if (retry) RetryDecision.RETRY else RetryDecision.GIVE_UP)
    }

    fun submitHumanTarget(target: Int?) {
        val json = if (target == null) """{"target":null}""" else """{"target":$target}"""
        humanSeatAi.submit(json)
    }

    fun submitHumanPair(first: Int, second: Int) {
        humanSeatAi.submit("""{"first":$first,"second":$second}""")
    }

    fun submitHumanVote(vote: Boolean) {
        humanSeatAi.submit("""{"vote":$vote}""")
    }

    fun submitHumanWhisperReply(accept: Boolean) {
        humanSeatAi.submit("""{"accept":$accept}""")
    }

    fun submitHumanText(text: String) {
        humanSeatAi.submit(text)
    }

    fun submitHumanRole(role: String?) {
        val encoded = if (role.isNullOrBlank()) {
            """{"role":null}"""
        } else {
            val escaped = role.replace("\\", "\\\\").replace("\"", "\\\"")
            """{"role":"$escaped"}"""
        }
        humanSeatAi.submit(encoded)
    }

    fun submitHumanTargetAndRole(target: Int?, role: String) {
        val escaped = role.replace("\\", "\\\\").replace("\"", "\\\"")
        val json = if (target == null) {
            """{"target":null,"role":""}"""
        } else {
            """{"target":$target,"role":"$escaped"}"""
        }
        humanSeatAi.submit(json)
    }

    fun submitHumanJugglerGuesses(guesses: List<Pair<Int, String>>) {
        val items = guesses.take(5).joinToString(",") { (seat, role) ->
            val escaped = role.replace("\\", "\\\\").replace("\"", "\\\"")
            """{"target":$seat,"role":"$escaped"}"""
        }
        humanSeatAi.submit("""{"guesses":[$items]}""")
    }

    fun sendOpenPublicSpeech(text: String) {
        controller.liveControls.sendPublicSpeech(text)
    }

    fun firePublicSlayerShot(targetSeat: Int) {
        controller.liveControls.fireSlayerShot(targetSeat)
    }

    fun sendStorytellerAnnouncement(text: String) {
        controller.liveControls.sendStorytellerAnnouncement(text)
    }

    fun executeStorytellerRuleViolation(targetSeat: Int, reason: String) {
        controller.liveControls.executeStorytellerRuleViolation(targetSeat, reason)
    }

    fun advancePhaseEarly() {
        controller.liveControls.advancePhase()
    }

    fun clearHistoryError() {
        _historyError.value = null
    }

    fun clearSetupError() {
        _setupError.value = null
    }

    private fun configureSeatVoicesByRoster(roster: List<ClocktowerSeatProfile>) {
        val voiceMap = roster.mapIndexedNotNull { idx, p ->
            if (p.isHuman) null else friendById[p.friendId]?.let { (idx + 1) to it.voiceId }
        }.toMap()
        val cfgMap = roster.mapIndexedNotNull { idx, p ->
            if (p.isHuman) null else friendById[p.friendId]?.let { (idx + 1) to it.ttsConfigId }
        }.toMap()
        speechPlayer.configureVoices(voiceMap, cfgMap)
    }

    private fun configureSeatVoicesByPlayers(players: List<ClocktowerPlayer>) {
        val voiceMap = players.mapNotNull { p ->
            if (p.isHuman) null else friendById[p.friendId]?.let { p.seat to it.voiceId }
        }.toMap()
        val cfgMap = players.mapNotNull { p ->
            if (p.isHuman) null else friendById[p.friendId]?.let { p.seat to it.ttsConfigId }
        }.toMap()
        speechPlayer.configureVoices(voiceMap, cfgMap)
    }

    private fun buildSeatAgent(player: ClocktowerPlayer): ClocktowerSeatAgent {
        if (player.isHuman) {
            return ClocktowerSeatAgent(
                friendId = SELF_PLAYER_ID,
                model = "人类",
                thinkingEnabled = false,
                ai = humanSeatAi,
            )
        }
        val friend = friendById[player.friendId]
        val rawAi = friend?.let { aiFor(it.brand) } ?: error("找不到好友模型配置：${player.name}")
        val wrapped = RetryableAI(
            delegate = rawAi,
            seat = player.seat,
            seatName = player.name,
            coordinator = controller.retryCoordinator,
            modelIdFormatter = CustomGroupCodec::rawModelId,
        )
        val personaPrompt = if (_personaOn.value) {
            val roleTag = friend.role.takeIf { it.isNotBlank() }?.let { "身份/气质：$it\n" }.orEmpty()
            (roleTag + friend.prompt.trim()).trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }
        return ClocktowerSeatAgent(
            friendId = friend.id,
            model = friend.model,
            thinkingEnabled = friend.thinkingEnabled,
            ai = wrapped,
            personaPrompt = personaPrompt,
        )
    }

    fun setPersonaOn(enabled: Boolean) {
        _personaOn.value = enabled
        viewModelScope.launch { runCatching { clocktowerSettings.setPersonaOn(enabled) } }
    }

    private fun aiFor(brand: String): IAI? = aiFactory.createAI(brand)

    override fun onCleared() {
        super.onCleared()
        speechPlayer.release()
    }
}
