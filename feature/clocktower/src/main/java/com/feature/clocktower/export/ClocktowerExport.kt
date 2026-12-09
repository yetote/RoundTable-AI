package com.feature.clocktower.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.feature.clocktower.engine.ClocktowerSnapshot
import com.feature.clocktower.store.ClocktowerGameFile
import com.ui.clocktower.data.UIClocktowerReviewState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 血染钟楼分享导出：支持导出 Markdown 复盘文档，以及可导回续局/复盘的 `.ctwg` 对局文件。
 */
object ClocktowerExport {

    private const val MD_MIME = "text/plain"

    fun shareMarkdown(context: Context, review: UIClocktowerReviewState) {
        val markdown = ClocktowerMarkdown.of(review)
        val uri = runCatching {
            val dir = File(context.cacheDir, "export").apply { mkdirs() }
            val file = File(dir, markdownFileName())
            file.writeText(markdown)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull()

        val intent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = MD_MIME
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "血染钟楼复盘")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = MD_MIME
                putExtra(Intent.EXTRA_SUBJECT, "血染钟楼复盘")
                putExtra(Intent.EXTRA_TEXT, markdown)
            }
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "导出复盘"))
        }
    }

    fun shareGame(
        context: Context,
        snapshot: ClocktowerSnapshot,
        gameId: String,
        createdAt: Long,
    ) {
        val text = ClocktowerGameFile.encode(snapshot, gameId, createdAt)
        val uri = runCatching {
            val dir = File(context.cacheDir, "export").apply { mkdirs() }
            val file = File(dir, gameFileName())
            file.writeText(text)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = ClocktowerGameFile.MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "血染钟楼对局文件")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "分享对局文件"))
        }
    }

    private fun markdownFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "clocktower-review-$stamp.md"
    }

    private fun gameFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "clocktower-game-$stamp.${ClocktowerGameFile.EXTENSION}"
    }
}
