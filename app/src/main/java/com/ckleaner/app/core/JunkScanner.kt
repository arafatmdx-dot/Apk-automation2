package com.ckleaner.app.core

import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class JunkGroup(
    val id: String,
    val name: String,
    val note: String,
    val items: List<FEntry>,
    val preselect: Boolean,
    /** Safe enough for scheduled / widget auto-clean. */
    val auto: Boolean
) {
    val total: Long get() = items.sumOf { it.size }
}

object JunkScanner {
    private val tempExt = setOf("tmp", "temp", "log", "bak", "old", "chk", "dmp", "part", "crdownload", "temp_file")
    private val protectedTop = setOf(
        "DCIM", "Download", "Pictures", "Music", "Movies", "Documents", "Android",
        "Alarms", "Notifications", "Ringtones", "Podcasts", "Audiobooks", "Recordings"
    )

    suspend fun scan(ctx: Context, onProgress: (String) -> Unit = {}): List<JunkGroup> =
        withContext(Dispatchers.IO) {
            val root = Environment.getExternalStorageDirectory()
            val androidDir = File(root, "Android")
            val temp = mutableListOf<FEntry>()
            val apks = mutableListOf<FEntry>()
            val thumbs = mutableListOf<FEntry>()
            val empty = mutableListOf<FEntry>()
            var count = 0

            fun walk(dir: File, depth: Int) {
                if (depth > 16) return
                val kids = dir.listFiles() ?: return
                for (f in kids) {
                    if (f.isDirectory) {
                        if (dir == androidDir && (f.name == "data" || f.name == "obb")) continue
                        if (f.name.equals(".thumbnails", ignoreCase = true)) {
                            f.walkTopDown().filter { it.isFile }.forEach { thumbs += FEntry(it, it.length()) }
                            continue
                        }
                        walk(f, depth + 1)
                    } else {
                        if (++count % 300 == 0) onProgress(dir.path.removePrefix(root.path))
                        val ext = f.extension.lowercase()
                        when {
                            ext in tempExt -> temp += FEntry(f, f.length())
                            ext == "apk" || ext == "xapk" || ext == "apks" -> apks += FEntry(f, f.length())
                        }
                    }
                }
            }
            walk(root, 0)

            fun collectEmpty(dir: File, depth: Int): Boolean {
                val kids = dir.listFiles() ?: return false
                var allEmpty = true
                for (k in kids) {
                    if (k.isDirectory) {
                        if (depth == 0 && k.name == "Android") { allEmpty = false; continue }
                        if (!collectEmpty(k, depth + 1)) allEmpty = false
                    } else allEmpty = false
                }
                if (allEmpty && depth > 0 && !(depth == 1 && dir.name in protectedTop)) empty += FEntry(dir, 0)
                return allEmpty
            }
            onProgress("খালি ফোল্ডার খোঁজা হচ্ছে")
            collectEmpty(root, 0)

            onProgress("অবশিষ্ট ফোল্ডার খোঁজা হচ্ছে")
            val pm = ctx.packageManager
            val residual = mutableListOf<FEntry>()
            for (base in listOf(File(androidDir, "media"), File(androidDir, "data"))) {
                base.listFiles()?.forEach { d ->
                    if (d.isDirectory && d.name.contains('.') && !installed(pm, d.name)) {
                        residual += FEntry(d, d.dirSize())
                    }
                }
            }

            val own = listOfNotNull(ctx.cacheDir, ctx.externalCacheDir)
                .flatMap { d -> d.listFiles()?.map { FEntry(it, it.dirSize()) } ?: emptyList() }

            listOf(
                JunkGroup("temp", "অস্থায়ী ও লগ ফাইল", ".tmp, .log, অসম্পূর্ণ ডাউনলোড", temp, true, true),
                JunkGroup("thumbs", "থাম্বনেইল ক্যাশ", "গ্যালারি আবার নিজে বানিয়ে নেবে", thumbs, true, true),
                JunkGroup("empty", "খালি ফোল্ডার", "ভেতরে কিছু নেই", empty, true, true),
                JunkGroup("own", "CKleaner-এর নিজের ক্যাশ", "", own, true, true),
                JunkGroup("residual", "আনইনস্টল করা অ্যাপের অবশিষ্ট", "অ্যাপ নেই, ফোল্ডার রয়ে গেছে", residual, true, false),
                JunkGroup("apk", "APK ইনস্টলার ফাইল", "অ্যাপ ইনস্টলের পর আর লাগে না", apks, false, false),
            ).filter { it.items.isNotEmpty() }
        }

    private fun installed(pm: PackageManager, pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0); true
    } catch (e: Exception) { false }

    suspend fun delete(ctx: Context, items: List<FEntry>): Long = withContext(Dispatchers.IO) {
        var freed = 0L
        val paths = mutableListOf<String>()
        items.sortedByDescending { it.file.path.length }.forEach {
            if (it.file.deleteRecursively()) { freed += it.size; paths += it.file.path }
        }
        rescanMedia(ctx, paths)
        freed
    }
}
