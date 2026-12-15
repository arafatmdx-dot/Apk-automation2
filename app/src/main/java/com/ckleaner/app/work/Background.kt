package com.ckleaner.app.work

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ckleaner.app.MainActivity
import com.ckleaner.app.R
import com.ckleaner.app.core.JunkScanner
import com.ckleaner.app.core.Perms
import com.ckleaner.app.core.toSize
import com.ckleaner.app.widget.CleanWidget
import java.util.concurrent.TimeUnit

object Notifier {
    private const val CH = "ckleaner"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "CKleaner", NotificationManager.IMPORTANCE_DEFAULT))
    }

    @SuppressLint("MissingPermission")
    fun notify(ctx: Context, title: String, text: String) {
        if (!Perms.hasNotifications(ctx)) return
        ensureChannel(ctx)
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_stat_clean)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(1, n) } catch (_: SecurityException) {}
    }
}

object Scheduler {
    private const val PERIODIC = "auto_clean"
    private const val NOW = "clean_now"

    fun prefs(ctx: Context) = ctx.getSharedPreferences("ckleaner", Context.MODE_PRIVATE)
    fun current(ctx: Context) = prefs(ctx).getInt("schedule_days", 0)

    /** days = 0 → off, 1 → daily, 7 → weekly */
    fun set(ctx: Context, days: Int) {
        val wm = WorkManager.getInstance(ctx)
        if (days <= 0) wm.cancelUniqueWork(PERIODIC)
        else wm.enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<CleanWorker>(days.toLong(), TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
        )
        prefs(ctx).edit().putInt("schedule_days", days).apply()
    }

    fun cleanNow(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            NOW, ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<CleanWorker>().build()
        )
    }
}

class CleanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        if (!Perms.hasAllFiles(c)) {
            Notifier.notify(c, "CKleaner", "ফোন পরিষ্কারের সময় হয়েছে — অ্যাপ খুলে ক্লিন করুন")
            return Result.success()
        }
        val items = JunkScanner.scan(c).filter { it.auto }.flatMap { it.items }
        val freed = JunkScanner.delete(c, items)
        Notifier.notify(c, "CKleaner অটো ক্লিন", "${freed.toSize()} জায়গা খালি হয়েছে")
        CleanWidget.updateAll(c)
        return Result.success()
    }
}
