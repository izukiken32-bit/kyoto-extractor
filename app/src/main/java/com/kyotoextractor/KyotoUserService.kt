package com.kyotoextractor

import android.os.ParcelFileDescriptor
import android.util.Base64
import androidx.annotation.Keep
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import org.json.JSONObject

@Keep
class KyotoUserService : IFileService.Stub() {
    private val root = File("/storage/emulated/0/Android/data/com.kyotoplayer/files/downloads")

    override fun accessStatus(): String {
        return when {
            !root.exists() -> "Kyoto Player downloads folder was not found or is not visible to the Shizuku service."
            !root.isDirectory -> "The Kyoto Player downloads path is not a directory."
            !root.canRead() -> "Shizuku is running, but Android denied read access to this folder."
            else -> "Folder is visible. Original files will only be read."
        }
    }

    override fun scanDownloads(): Array<String> {
        if (!root.exists() || !root.isDirectory || !root.canRead()) {
            throw SecurityException(accessStatus())
        }
        val rootCanonical = root.canonicalFile
        val results = ArrayList<String>()
        val queue = ArrayDeque<Pair<File, Int>>()
        queue.add(rootCanonical to 0)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_FILES) {
            val (dir, depth) = queue.removeFirst()
            val children = dir.listFiles() ?: continue
            for (file in children) {
                if (visited >= MAX_FILES) break
                visited++
                val canonical = try { file.canonicalFile } catch (_: Exception) { continue }
                if (!canonical.path.startsWith(rootCanonical.path + File.separator)) continue
                if (file.isDirectory) {
                    if (depth < MAX_DEPTH) queue.add(file to depth + 1)
                    continue
                }
                if (!file.isFile) continue
                val status = when {
                    file.name.endsWith(".v3.exo", ignoreCase = true) -> "CACHE_FRAGMENT"
                    file.name.endsWith(".mp4", ignoreCase = true) && isCompleteMp4(file) -> "VALID_MP4"
                    else -> "UNRECOGNIZED"
                }
                if (status != "UNRECOGNIZED") {
                    val encodedPath = Base64.encodeToString(file.absolutePath.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    val encodedName = Base64.encodeToString(file.name.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                    results.add(JSONObject()
                        .put("path", encodedPath)
                        .put("name", encodedName)
                        .put("bytes", file.length())
                        .put("status", status)
                        .toString())
                }
            }
        }
        return results.toTypedArray()
    }

    override fun copyValidatedMp4(sourcePath: String, destination: ParcelFileDescriptor) {
        val base = root.canonicalFile
        val source = File(sourcePath).canonicalFile
        if (!source.path.startsWith(base.path + File.separator) || !source.isFile) {
            destination.close()
            throw SecurityException("Source is outside the approved Kyoto downloads folder.")
        }
        if (!source.name.endsWith(".mp4", ignoreCase = true) || !isCompleteMp4(source)) {
            destination.close()
            throw IllegalArgumentException("Only complete, validated MP4 files can be exported.")
        }
        ParcelFileDescriptor.AutoCloseOutputStream(destination).use { output ->
            FileInputStream(source).use { input -> input.copyTo(output, 64 * 1024) }
        }
    }

    private fun isCompleteMp4(file: File): Boolean {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val length = raf.length()
                if (length < 24L) return false
                var offset = 0L
                var hasFtyp = false
                var hasMoov = false
                var hasMdat = false
                var boxes = 0
                while (offset < length && boxes < MAX_BOXES) {
                    if (length - offset < 8L) return false
                    raf.seek(offset)
                    val size32 = raf.readInt().toLong() and 0xffffffffL
                    val typeBytes = ByteArray(4)
                    raf.readFully(typeBytes)
                    val type = String(typeBytes, Charsets.US_ASCII)
                    var header = 8L
                    val boxSize = when (size32) {
                        0L -> length - offset
                        1L -> {
                            if (length - offset < 16L) return false
                            header = 16L
                            raf.readLong()
                        }
                        else -> size32
                    }
                    if (boxSize < header || boxSize > length - offset) return false
                    if (type == "ftyp") hasFtyp = true
                    if (type == "moov") hasMoov = true
                    if (type == "mdat") hasMdat = true
                    offset += boxSize
                    boxes++
                }
                offset == length && boxes < MAX_BOXES && hasFtyp && hasMoov && hasMdat
            }
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val MAX_FILES = 4000
        private const val MAX_DEPTH = 8
        private const val MAX_BOXES = 10000
    }
}
