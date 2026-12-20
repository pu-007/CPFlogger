package com.cpflogger.app.data

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest

data class SplitDocument(
    val programZone: String,
    val userNoteZone: String,
)

object SplitBoundary {
    private val BOUNDARY_REGEX = Regex("(?m)^---(?:\\r?\\n|\\z)")

    fun split(text: String): SplitDocument {
        val match = requireNotNull(BOUNDARY_REGEX.find(text)) {
            "缺少独占一行的 --- 分界线"
        }
        return SplitDocument(
            programZone = text.substring(0, match.range.first),
            userNoteZone = text.substring(match.range.last + 1),
        )
    }

    fun splitOrNull(text: String): SplitDocument? =
        BOUNDARY_REGEX.find(text)?.let { match ->
            SplitDocument(
                programZone = text.substring(0, match.range.first),
                userNoteZone = text.substring(match.range.last + 1),
            )
        }

    fun checksum(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.take(4).joinToString("") { "%02x".format(it) }
    }
}

object AtomicFiles {
    fun readUtf8Strict(file: File): String =
        Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.readBytes())).toString()

    fun writeAtomic(file: File, content: String) {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(temp).use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
        Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
    }

    @Synchronized
    fun commitBatch(root: File, writes: List<Pair<File, String>>, copies: Map<File, File> = emptyMap()) {
        if (writes.isEmpty() && copies.isEmpty()) return
        replayPendingCommit(root)
        if (writes.size == 1 && copies.isEmpty()) {
            val (target, content) = writes.first()
            writeAtomic(target, content)
            return
        }
        val txDir = File(root, ".tx")
        txDir.mkdirs()
        val txLog = File(txDir, "pending-commit.txt")
        val documents = writes.toMap()
        val staged = (copies.keys + documents.keys).mapIndexed { idx, target ->
            require(target.canonicalFile.toPath().startsWith(root.canonicalFile.toPath()))
            require(target.path.none { it in "\r\n\t" })
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "${target.name}.tx$idx.tmp")
            FileOutputStream(tmp).use { out ->
                val source = copies[target]
                if (source != null) source.inputStream().use { it.copyTo(out) }
                else out.write(documents.getValue(target).toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            tmp to target
        }
        val logBody = staged.joinToString("\n") { (tmp, target) ->
            "${tmp.absolutePath}\t${target.absolutePath}"
        }
        writeAtomic(txLog, logBody)
        replayPendingCommit(root)
    }

    @Synchronized
    fun replayPendingCommit(root: File) {
        val txLog = File(root, ".tx/pending-commit.txt")
        if (!txLog.exists()) return
        val base = root.canonicalFile.toPath()
        val entries = readUtf8Strict(txLog).trimEnd('\n').lines().mapIndexed { index, line ->
            val fields = line.split('\t')
            require(fields.size == 2) { "恢复清单不完整，已保留原件" }
            val tmp = File(fields.first())
            val target = File(fields.last())
            require(target.canonicalFile.toPath().startsWith(base) && tmp.canonicalFile.toPath().startsWith(base) &&
                tmp == File(target.parentFile, "${target.name}.tx$index.tmp") && (tmp.isFile || target.isFile)) {
                "恢复文件不完整：${target.name}，已保留原件"
            }
            tmp to target
        }
        entries.forEach { (tmp, target) ->
            if (tmp.isFile) Files.move(tmp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        }
        check(txLog.delete()) { "未能完成恢复，请重试" }
    }
}
