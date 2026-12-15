package com.ckleaner.app.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import java.io.File

data class InfoSection(val title: String, val progress: Float?, val rows: List<Pair<String, String>>)

object DeviceInfo {
    data class Usage(val total: Long, val free: Long) {
        val used get() = total - free
        val pct get() = if (total == 0L) 0 else ((used * 100) / total).toInt()
    }

    fun storage(): Usage {
        val s = StatFs(Environment.getDataDirectory().path)
        return Usage(s.totalBytes, s.availableBytes)
    }

    fun ram(ctx: Context): Usage {
        val mi = ActivityManager.MemoryInfo()
        ctx.getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
        return Usage(mi.totalMem, mi.availMem)
    }

    private fun readSys(path: String): String? = try { File(path).readText().trim() } catch (_: Exception) { null }

    fun read(ctx: Context): List<InfoSection> {
        val st = storage()
        val ram = ram(ctx)
        val b = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (scale > 0) level * 100 / scale else 0
        val temp = (b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val volt = (b?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0) / 1000f
        val plugged = b?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val health = when (b?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "ভালো"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "অতিরিক্ত গরম"
            BatteryManager.BATTERY_HEALTH_DEAD -> "নষ্ট"
            BatteryManager.BATTERY_HEALTH_COLD -> "ঠান্ডা"
            else -> "অজানা"
        }
        val bm = ctx.getSystemService(BatteryManager::class.java)
        val currentMa = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) / 1000
        val tech = b?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "-"

        val cores = Runtime.getRuntime().availableProcessors()
        val coreRows = (0 until cores).map { i ->
            val cur = readSys("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")?.toLongOrNull()
            "কোর ${i + 1}" to (cur?.let { "${it / 1000} MHz" } ?: "বন্ধ/অজানা")
        }
        val maxF = readSys("/sys/devices/system/cpu/cpu${cores - 1}/cpufreq/cpuinfo_max_freq")?.toLongOrNull()
        val soc = if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE
        val up = SystemClock.elapsedRealtime() / 1000

        return listOf(
            InfoSection("স্টোরেজ", st.pct / 100f, listOf(
                "ব্যবহৃত" to "${st.used.toSize()} / ${st.total.toSize()}",
                "খালি" to st.free.toSize()
            )),
            InfoSection("RAM", ram.pct / 100f, listOf(
                "ব্যবহৃত" to "${ram.used.toSize()} / ${ram.total.toSize()}",
                "খালি" to ram.free.toSize()
            )),
            InfoSection("ব্যাটারি", pct / 100f, listOf(
                "চার্জ" to "$pct%",
                "অবস্থা" to if (plugged != 0) "চার্জ হচ্ছে" else "চার্জে নেই",
                "তাপমাত্রা" to "$temp °C",
                "ভোল্টেজ" to "$volt V",
                "কারেন্ট" to "$currentMa mA",
                "স্বাস্থ্য" to health,
                "প্রযুক্তি" to tech
            )),
            InfoSection("CPU", null, listOf(
                "চিপ" to soc,
                "কোর" to "$cores টি",
                "সর্বোচ্চ গতি" to (maxF?.let { "${it / 1000} MHz" } ?: "-")
            ) + coreRows),
            InfoSection("ফোন", null, listOf(
                "মডেল" to "${Build.MANUFACTURER} ${Build.MODEL}",
                "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
                "চালু আছে" to "${up / 3600} ঘণ্টা ${(up % 3600) / 60} মিনিট"
            ))
        )
    }
}
