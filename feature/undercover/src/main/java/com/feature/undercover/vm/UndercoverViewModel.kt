package com.feature.undercover.vm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.core.ai.entity.IAI
import com.core.ai.factory.AIFactory
import com.core.ai.model.Friend
import com.core.ai.model.toFriend
import com.core.ai.probe.ApiCheck
import com.core.ai.probe.ApiCheckState
import com.core.ai.probe.FriendProbeStore
import com.core.ai.probe.ProbeModelKey
import com.core.repository.storage.AIProviderSettings
import com.core.repository.storage.FriendRepository
import com.core.repository.storage.TTSProviderSettings
import com.core.tts.CloudSpeechEngine
import com.core.tts.SpeechEngine
import com.feature.undercover.engine.UndercoverController
import com.feature.undercover.engine.UndercoverSeatAgent
import com.feature.undercover.engine.UndercoverTable
import com.feature.undercover.engine.UndercoverUiState
import com.feature.undercover.game.RoleConfig
import com.feature.undercover.game.SELF_PLAYER_ID
import com.feature.undercover.game.SeatProfile
import com.feature.undercover.game.SpeechLength
import com.feature.undercover.game.TurnLimit
import com.feature.undercover.game.UndercoverPlayer
import com.feature.undercover.game.UndercoverRules
import com.feature.undercover.game.UndercoverWordBank
import com.feature.undercover.game.WordCategory
import com.feature.undercover.game.WordPair
import com.feature.undercover.store.UndercoverGameSummary
import com.feature.undercover.store.UndercoverStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class UndercoverRecordView(
    val id: String,
    val table: UndercoverTable,
)

data class UndercoverRecastSeat(
    val seat: Int,
    val oldName: String,
    val gone: Boolean,
    val candidates: List<Friend>,
)

data class UndercoverRecast(
    val gameId: String,
    val reason: String,
    val seats: List<UndercoverRecastSeat>,
)

internal fun buildUndercoverRecast(
    gameId: String,
    table: UndercoverTable,
    friends: List<Friend>,
    reachableIds: Set<String> = emptySet(),
): UndercoverRecast? {
    val friendsById = friends.associateBy { it.id }
    val missing = table.game.players.filter { !it.isHuman && friendsById[it.id] == null }
    if (missing.isEmpty()) return null
    val retainedIds = table.game.players
        .filter { !it.isHuman && friendsById[it.id] != null }
        .map { it.id }
        .toSet()
    val candidates = friends
        .filter { it.id !in retainedIds }
        .sortedByDescending { it.id in reachableIds }
    val seats = missing.map { player ->
        UndercoverRecastSeat(
            seat = player.seat,
            oldName = player.name,
            gone = true,
            candidates = candidates,
        )
    }
    val names = missing.joinToString("、") { "${it.seat}号「${it.name}」" }
    return UndercoverRecast(
        gameId = gameId,
        reason = "原局 $names 已不在好友列表中",
        seats = seats,
    )
}

internal fun applyUndercoverRecast(
    table: UndercoverTable,
    swaps: Map<Int, Friend>,
): UndercoverTable {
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

class UndercoverViewModel(application: Application) : AndroidViewModel(application) {

    private val store = UndercoverStore(application)
    private val friendRepository = FriendRepository(application)
    private val providerSettings = AIProviderSettings(application)
    private val ttsSettings = TTSProviderSettings(application)
    private val aiFactory = AIFactory()

    private val speechEngine: SpeechEngine = CloudSpeechEngine(application)
    private val speechPlayer = UndercoverSpeechPlayer(
        scope = viewModelScope,
        engine = speechEngine,
    )

    val autoSpeak: StateFlow<Boolean> = speechPlayer.autoSpeak
    val speechReady: StateFlow<Boolean> = speechPlayer.speechReady
    val revealedIndex: StateFlow<Int> = speechPlayer.revealedIndex
    val speakingSeat: StateFlow<Int?> = speechPlayer.speakingSeat

    private val _showThinking = MutableStateFlow(false)
    val showThinking: StateFlow<Boolean> = _showThinking.asStateFlow()

    private val _friends = MutableStateFlow<List<Friend>>(emptyList())
    val friends: StateFlow<List<Friend>> = _friends.asStateFlow()

    private val _summaries = MutableStateFlow<List<UndercoverGameSummary>>(emptyList())
    val summaries: StateFlow<List<UndercoverGameSummary>> = _summaries.asStateFlow()

    private val _apiChecks = MutableStateFlow<Map<String, ApiCheck>>(emptyMap())
    val apiChecks: StateFlow<Map<String, ApiCheck>> = _apiChecks.asStateFlow()

    private val _probing = MutableStateFlow(false)
    val probing: StateFlow<Boolean> = _probing.asStateFlow()

    private val _starting = MutableStateFlow(false)
    val starting: StateFlow<Boolean> = _starting.asStateFlow()

    private val _historyError = MutableStateFlow<String?>(null)
    val historyError: StateFlow<String?> = _historyError.asStateFlow()

    private val _recast = MutableStateFlow<UndercoverRecast?>(null)
    val recast: StateFlow<UndercoverRecast?> = _recast.asStateFlow()

    private val _setupError = MutableStateFlow<String?>(null)
    val setupError: StateFlow<String?> = _setupError.asStateFlow()

    private val _recordView = MutableStateFlow<UndercoverRecordView?>(null)
    val recordView: StateFlow<UndercoverRecordView?> = _recordView.asStateFlow()

    private val ais = mutableMapOf<String, IAI>()
    private var friendById: Map<String, Friend> = emptyMap()
    private var playJob: Job? = null

    private val controller = UndercoverController(
        store = store,
        agentsFor = ::buildSeatAgent,
        awaitSpeechCatchUp = { t -> speechPlayer.awaitCaughtUp(t.transcript.size) },
    )
    val state: StateFlow<UndercoverUiState> = controller.state

    init {
        viewModelScope.launch {
            runCatching { providerSettings.load() }
            runCatching { ttsSettings.load() }
            speechPlayer.refreshAfterCredentialsLoaded()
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

    fun refresh() {
        refreshSummaries()
    }

    private fun refreshSummaries() {
        viewModelScope.launch {
            _summaries.value = runCatching { store.summaries() }.getOrDefault(emptyList())
        }
    }

    fun probeAll(force: Boolean = true) {
        if (_probing.value || _starting.value) return
        viewModelScope.launch {
            _probing.value = true
            try {
                FriendProbeStore.probe(
                    friends = _friends.value,
                    force = force,
                    loadCredentials = { runCatching { providerSettings.load() } },
                    aiFor = ::aiFor,
                )
            } finally {
                _probing.value = false
            }
        }
    }

    fun startNewGame(
        selectedFriendIds: List<String>,
        humanPlays: Boolean,
        categoryKey: String,
        useCustomWords: Boolean,
        customCivilianWord: String,
        customUndercoverWord: String,
        undercoverCount: Int,
        includeWhiteboard: Boolean,
        speechLengthKey: String,
        turnLimitKey: String,
        customPrompt: String,
    ) {
        if (_starting.value || _probing.value) return
        _setupError.value = null
        val pickedFriends = selectedFriendIds.mapNotNull { friendById[it] }
        val roster = buildList {
            if (humanPlays) add(SeatProfile(id = SELF_PLAYER_ID, name = "我"))
            pickedFriends.forEach { f -> add(SeatProfile(id = f.id, name = f.name, avatarPath = f.avatarPath)) }
        }
        val roleConfig = RoleConfig(
            undercoverCount = undercoverCount,
            whiteboardCount = if (includeWhiteboard && roster.size >= 5) 1 else 0,
        )
        val validation = UndercoverRules.validate(roster.size, roleConfig)
        if (validation != null) {
            _setupError.value = validation
            return
        }

        val category = WordCategory.entries.firstOrNull { it.name == categoryKey } ?: WordCategory.ALL
        val wordPair = if (useCustomWords) {
            val wordErr = UndercoverWordBank.validateCustomPair(customCivilianWord, customUndercoverWord)
            if (wordErr != null) {
                _setupError.value = wordErr
                return
            }
            WordPair(
                civilian = customCivilianWord.trim(),
                undercover = customUndercoverWord.trim(),
                category = WordCategory.ALL,
            )
        } else {
            val recentSigs = _summaries.value.take(15).map {
                UndercoverWordBank.pairSignature(it.civilianWord, it.undercoverWord)
            }.toSet()
            UndercoverWordBank.pick(category = category, excludeSignatures = recentSigs)
        }

        val speechLength = SpeechLength.entries.firstOrNull { it.name == speechLengthKey } ?: SpeechLength.STANDARD
        val turnLimit = TurnLimit.entries.firstOrNull { it.name == turnLimitKey } ?: TurnLimit.STANDARD

        playJob?.cancel()
        playJob = viewModelScope.launch {
            _setupError.value = null
            _starting.value = true
            val ready = try {
                runCatching { providerSettings.load() }
                FriendProbeStore.probe(
                    friends = pickedFriends,
                    force = false,
                    loadCredentials = { runCatching { providerSettings.load() } },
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
            configureSeatVoices(pickedFriends, humanPlays)
            try {
                controller.startNew(
                    roster = roster,
                    wordPair = wordPair,
                    roleConfig = roleConfig,
                    speechLength = speechLength,
                    turnLimit = turnLimit,
                    customPrompt = customPrompt.trim().takeIf { it.isNotEmpty() },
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
        playJob = viewModelScope.launch {
            _historyError.value = null
            _recast.value = null
            runCatching { providerSettings.load() }
            val snap = store.load(id)
            if (snap == null) {
                _historyError.value = "该存档无法读取"
                return@launch
            }
            val currentFriends = ensureFriendsLoaded()
            val reachableIds = _apiChecks.value
                .filterValues { it.state == ApiCheckState.OK }
                .keys
            val pendingRecast = buildUndercoverRecast(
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
            configureSeatVoicesByPlayers(snap.table.game.players, currentFriends.associateBy { it.id })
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
        playJob = viewModelScope.launch {
            _historyError.value = null
            runCatching { providerSettings.load() }
            val snap = store.load(gameId)
            if (snap == null) {
                _recast.value = null
                _historyError.value = "该存档无法读取"
                return@launch
            }
            val friendsMap = ensureFriendsLoaded().associateBy { it.id }
            val pickedFriends = mutableMapOf<Int, Friend>()
            for ((seat, newFriendId) in swaps) {
                val player = snap.table.game.player(seat)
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
                .map { it.id }
                .toSet()
            if (pickedFriends.values.any { it.id in retainedIds }) {
                _historyError.value = "替补好友已在当前对局中，请更换其他好友"
                return@launch
            }

            val updatedTable = applyUndercoverRecast(snap.table, pickedFriends)
            _recast.value = null
            speechPlayer.stop(clearQueue = true)
            speechPlayer.reset(updatedTable.transcript.size)
            configureSeatVoicesByPlayers(updatedTable.game.players, friendsMap)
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

    fun retryStep() {
        val current = state.value
        if (current.running || current.table == null) return
        playJob?.cancel()
        playJob = viewModelScope.launch {
            try {
                controller.retryCurrentStep()
            } catch (ce: CancellationException) {
                throw ce
            } finally {
                refreshSummaries()
            }
        }
    }

    fun openRecord(id: String) {
        viewModelScope.launch {
            val snap = store.load(id)
            if (snap == null) {
                _historyError.value = "该对局记录读取失败"
                return@launch
            }
            _recordView.value = UndercoverRecordView(id = id, table = snap.table)
        }
    }

    fun closeRecord() {
        _recordView.value = null
    }

    fun deleteGame(id: String) {
        viewModelScope.launch {
            if (state.value.gameId == id) {
                leaveTable()
            }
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
        playJob?.cancel()
        playJob = null
        speechPlayer.stop(clearQueue = true)
        controller.closeTable()
        refreshSummaries()
    }

    fun toggleAutoSpeak() {
        val size = state.value.table?.transcript?.size ?: 0
        speechPlayer.setAutoSpeak(!speechPlayer.autoSpeak.value, size)
    }

    fun toggleShowThinking() {
        _showThinking.value = !_showThinking.value
    }

    fun submitHumanSpeech(text: String) {
        val turn = state.value.humanTurn as? com.feature.undercover.engine.HumanTurnRequest.Speak ?: return
        turn.deferred.complete(text)
    }

    fun submitHumanVote(seat: Int) {
        val turn = state.value.humanTurn as? com.feature.undercover.engine.HumanTurnRequest.Vote ?: return
        turn.deferred.complete(seat)
    }

    fun submitHumanWhiteboardGuess(word: String) {
        val turn = state.value.humanTurn as? com.feature.undercover.engine.HumanTurnRequest.WhiteboardGuess ?: return
        turn.deferred.complete(word)
    }

    fun clearHistoryError() {
        _historyError.value = null
    }

    fun clearSetupError() {
        _setupError.value = null
    }

    private suspend fun ensureFriendsLoaded(): List<Friend> {
        return _friends.value.ifEmpty {
            runCatching { friendRepository.load().map { it.toFriend() } }.getOrDefault(emptyList())
        }.also { loaded ->
            if (loaded.isNotEmpty() && friendById.isEmpty()) {
                _friends.value = loaded
                friendById = loaded.associateBy { it.id }
            }
        }
    }

    private fun configureSeatVoices(friends: List<Friend>, humanPlays: Boolean) {
        val offset = if (humanPlays) 2 else 1
        val voiceMap = friends.mapIndexed { idx, f -> (idx + offset) to f.voiceId }.toMap()
        val cfgMap = friends.mapIndexed { idx, f -> (idx + offset) to f.ttsConfigId }.toMap()
        speechPlayer.configureVoices(voiceMap, cfgMap)
    }

    private fun configureSeatVoicesByPlayers(
        players: List<UndercoverPlayer>,
        friendsMap: Map<String, Friend> = friendById,
    ) {
        val voiceMap = mutableMapOf<Int, String?>()
        val cfgMap = mutableMapOf<Int, String?>()
        players.filter { !it.isHuman }.forEach { player ->
            val friend = friendsMap[player.id]
            voiceMap[player.seat] = friend?.voiceId
            cfgMap[player.seat] = friend?.ttsConfigId
        }
        speechPlayer.configureVoices(voiceMap, cfgMap)
    }

    private fun buildSeatAgent(player: UndercoverPlayer): UndercoverSeatAgent {
        if (player.isHuman) {
            return UndercoverSeatAgent(friendId = SELF_PLAYER_ID, model = "人类", thinkingEnabled = false)
        }
        val friend = friendById[player.id]
        return if (friend == null) {
            UndercoverSeatAgent(friendId = player.id, model = "", thinkingEnabled = false, ai = null)
        } else {
            val roleTag = friend.role.takeIf { it.isNotBlank() }?.let { "身份/气质：$it\n" }.orEmpty()
            UndercoverSeatAgent(
                friendId = friend.id,
                model = friend.model,
                thinkingEnabled = friend.thinkingEnabled,
                ai = aiFor(friend.brand),
                personaPrompt = (roleTag + friend.prompt.trim()).trim(),
            )
        }
    }

    private fun aiFor(brand: String): IAI? = ais[brand] ?: aiFactory.createAI(brand)?.also { ais[brand] = it }

    override fun onCleared() {
        super.onCleared()
        speechPlayer.release()
    }
}
