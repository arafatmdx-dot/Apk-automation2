package com.ckleaner.app.core

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

object FileTools {
    private val root get() = Environment.getExternalStorageDirectory()

    private fun allFiles(): Sequence<File> {
        val skip = setOf(File(root, "Android/data").path, File(root, "Android/obb").path)
        return root.walkTopDown()
            .onEnter { it.path !in skip }
            .filter { it.isFile }
    }

    suspend fun largeFiles(min: Long = 50L shl 20, onProgress: (String) -> Unit): List<FEntry> =
        withContext(Dispatchers.IO) {
            onProgress("বড় ফাইল খোঁজা হচ্ছে…")
            allFiles().map { FEntry(it, it.length()) }.filter { it.size >= min }
                .sortedByDescending { it.size }.take(400).toList()
        }

    suspend fun oldDownloads(days: Int = 90, onProgress: (String) -> Unit): List<FEntry> =
        withContext(Dispatchers.IO) {
            onProgress("পুরনো ডাউনলোড খোঁজা হচ্ছে…")
            val cutoff = System.currentTimeMillis() - days * 86_400_000L
            File(root, Environment.DIRECTORY_DOWNLOADS).walkTopDown()
                .filter { it.isFile && it.lastModified() < cutoff }
                .map { FEntry(it, it.length()) }
                .sortedByDescending { it.size }.toList()
        }

    /** Groups of identical files (same size + same MD5). Oldest file first in each group. */
    suspend fun duplicates(onProgress: (String) -> Unit): List<List<FEntry>> =
        withContext(Dispatchers.IO) {
            onProgress("ফাইলের তালিকা তৈরি হচ্ছে…")
            val bySize = allFiles().filter { it.length() >= 20 * 1024 }
                .groupBy { it.length() }.values.filter { it.size > 1 }
            val result = mutableListOf<List<FEntry>>()
            bySize.forEachIndexed { i, grp ->
                if (i % 20 == 0) onProgress("মিলিয়ে দেখা হচ্ছে ${i + 1}/${bySize.size}")
                grp.groupBy { hash(it, partial = true) }.values.filter { it.size > 1 }.forEach { g ->
                    g.groupBy { hash(it, partial = false) }.values.filter { it.size > 1 }.forEach { same ->
                        result += same.sortedBy { it.lastModified() }.map { FEntry(it, it.length()) }
                    }
                }
            }
            result.sortedByDescending { it.first().size * (it.size - 1) }
        }

    private fun hash(f: File, partial: Boolean): String = try {
        val md = MessageDigest.getInstance("MD5")
        RandomAccessFile(f, "r").use { raf ->
            val buf = ByteArray(64 * 1024)
            if (partial) {
                var n = raf.read(buf)
                if (n > 0) md.update(buf, 0, n)
                if (raf.length() > buf.size * 2L) {
                    raf.seek(raf.length() - buf.size)
                    n = raf.read(buf)
                    if (n > 0) md.update(buf, 0, n)
                }
            } else {
                while (true) {
                    val n = raf.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        "err:" + f.path
    }

    suspend fun delete(ctx: Context, files: Collection<File>): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        val paths = mutableListOf<String>()
        files.forEach { f ->
            val s = f.dirSize()
            if (f.deleteRecursively()) { freed += s; paths += f.path }
        }
        rescanMedia(ctx, paths)
        freed
    }
}
