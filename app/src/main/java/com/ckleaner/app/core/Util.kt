package com.ckleaner.app.core

import android.content.Context
import android.media.MediaScannerConnection
import android.widget.Toast
import java.io.File
import java.util.Locale

fun Long.toSize(): String {
    if (this < 1024) return "$this B"
    val units = arrayOf("KB", "MB", "GB", "TB")
    var v = this / 1024.0
    var i = 0
    while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
    return String.format(Locale.US, "%.1f %s", v, units[i])
}

fun Context.toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

fun File.dirSize(): Long =
    if (isFile) length() else walkTopDown().filter { it.isFile }.sumOf { it.length() }

/** File + its size, measured once on a background thread. */
data class FEntry(val file: File, val size: Long)

fun rescanMedia(ctx: Context, paths: List<String>) {
    if (paths.isNotEmpty()) MediaScannerConnection.scanFile(ctx, paths.toTypedArray(), null, null)
}

fun daysAgo(time: Long): String {
    if (time <= 0) return "কখনো না / অজানা"
    val d = (System.currentTimeMillis() - time) / 86_400_000L
    return when {
        d < 1 -> "আজ"
        d < 30 -> "$d দিন আগে"
        else -> "${d / 30} মাস আগে"
    }
}
