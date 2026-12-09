package com.feature.clocktower.store

import com.feature.clocktower.engine.ClocktowerSnapshot
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 血染钟楼「对局文件」：包含一局的完整魔典与对话记录，导出后可在其他设备导回续局或复盘。
 */
object ClocktowerGameFile {

    const val FORMAT = "aifriend.clocktower.game"
    const val VERSION = 1
    const val EXTENSION = "ctwg"
    const val MIME = "application/octet-stream"

    private const val MIN_LENGTH = 40

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    data class Game(
        val id: String,
        val createdAt: Long,
        val snapshot: ClocktowerSnapshot,
    )

    sealed interface Read {
        data class Ok(val game: Game) : Read
        data class Rejected(val reason: String) : Read
    }

    fun encode(
        snapshot: ClocktowerSnapshot,
        id: String,
        createdAt: Long,
    ): String = json.encodeToString(
        ClocktowerGameFileDto(
            format = FORMAT,
            fileVersion = VERSION,
            gameId = id,
            createdAt = createdAt,
            snapshot = snapshot,
        ),
    )

    fun read(text: String): Read {
        val body = text.trim().removePrefix("\uFEFF").trim()
        if (body.isEmpty()) return Read.Rejected("这个文件是空的")
        if (body.length < MIN_LENGTH) return Read.Rejected("这个文件不像是对局文件（内容太短）")

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: return Read.Rejected("这个文件不是对局文件（读不出 JSON）")
        val format = root.stringOrNull("format")

        // 兼容直接导出的裸 ClocktowerSnapshot JSON
        if (format == null) {
            if (root["table"] == null) {
                return Read.Rejected("这个文件不是对局文件")
            }
            val snap = runCatching { json.decodeFromString<ClocktowerSnapshot>(body) }.getOrNull()
                ?: return Read.Rejected("这个文件不是血染钟楼对局文件（内容不完整）")
            if (snap.table.game.players.isEmpty()) {
                return Read.Rejected("对局文件内容不完整，缺少玩家信息")
            }
            return Read.Ok(Game(id = "", createdAt = 0L, snapshot = snap))
        }

        if (format != FORMAT) {
            return Read.Rejected("这不是 RoundTable-AI（AIFriend）的血染钟楼对局文件")
        }
        val fileVersion = root.intOrNull("fileVersion") ?: VERSION
        if (fileVersion > VERSION) {
            return Read.Rejected("文件来自更新版本的 App（v$fileVersion），升级之后再导入")
        }

        val dto = runCatching { json.decodeFromString<ClocktowerGameFileDto>(body) }.getOrNull()
            ?: return Read.Rejected("对局文件内容不完整，可能传坏了")
        if (dto.snapshot.table.game.players.isEmpty()) {
            return Read.Rejected("对局文件内容不完整，缺少玩家信息")
        }

        return Read.Ok(
            Game(
                id = dto.gameId.takeIf { it.isNotBlank() } ?: "",
                createdAt = dto.createdAt.coerceAtLeast(0L),
                snapshot = dto.snapshot,
            ),
        )
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.content }.getOrNull()

    private fun JsonObject.intOrNull(key: String): Int? =
        runCatching { this[key]?.jsonPrimitive?.content?.toIntOrNull() }.getOrNull()
}

@Serializable
internal data class ClocktowerGameFileDto(
    val format: String = ClocktowerGameFile.FORMAT,
    val fileVersion: Int = ClocktowerGameFile.VERSION,
    val gameId: String = "",
    val createdAt: Long = 0L,
    val snapshot: ClocktowerSnapshot,
)
