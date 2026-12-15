package com.ckleaner.app.core

import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AppItem(
    val pkg: String,
    val label: String,
    val icon: Bitmap?,
    val appBytes: Long,
    val dataBytes: Long,   // includes cache
    val cacheBytes: Long,
    val lastUsed: Long,
    val fgTime: Long,
    val system: Boolean
) {
    val total: Long get() = appBytes + dataBytes
}

object AppsRepo {
    suspend fun load(ctx: Context, includeSystem: Boolean): List<AppItem> = withContext(Dispatchers.IO) {
        val pm = ctx.packageManager
        val ssm = ctx.getSystemService(StorageStatsManager::class.java)
        val usm = ctx.getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val usage: Map<String, UsageStats> = try {
            usm.queryAndAggregateUsageStats(now - 90L * 86_400_000L, now)
        } catch (e: Exception) { emptyMap() }
        val user = Process.myUserHandle()
        pm.getInstalledApplications(0)
            .filter { it.packageName != ctx.packageName }
            .filter { ai ->
                val sys = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0
                val upd = ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP != 0
                includeSystem || !sys || upd
            }
            .map { ai ->
                var a = 0L; var d = 0L; var c = 0L
                try {
                    val st = ssm.queryStatsForPackage(ai.storageUuid, ai.packageName, user)
                    a = st.appBytes; d = st.dataBytes; c = st.cacheBytes
                } catch (_: Exception) {}
                val u = usage[ai.packageName]
                AppItem(
                    pkg = ai.packageName,
                    label = ai.loadLabel(pm).toString(),
                    icon = try { ai.loadIcon(pm).toBitmap(96, 96) } catch (_: Throwable) { null },
                    appBytes = a, dataBytes = d, cacheBytes = c,
                    lastUsed = u?.lastTimeUsed ?: 0L,
                    fgTime = u?.totalTimeInForeground ?: 0L,
                    system = ai.flags and ApplicationInfo.FLAG_SYSTEM != 0
                )
            }
    }

    fun openInfo(ctx: Context, pkg: String) {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Asks Android to kill background processes of all user apps. Returns RAM freed (approx). */
    suspend fun ramBoost(ctx: Context): Long = withContext(Dispatchers.IO) {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val before = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        ctx.packageManager.getInstalledApplications(0)
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 && it.packageName != ctx.packageName }
            .forEach { try { am.killBackgroundProcesses(it.packageName) } catch (_: Exception) {} }
        Thread.sleep(800)
        val after = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }.availMem
        (after - before).coerceAtLeast(0)
    }
}
