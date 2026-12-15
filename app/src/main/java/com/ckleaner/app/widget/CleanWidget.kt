package com.ckleaner.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.Toast
import com.ckleaner.app.MainActivity
import com.ckleaner.app.R
import com.ckleaner.app.core.DeviceInfo
import com.ckleaner.app.core.toSize
import com.ckleaner.app.work.Scheduler

class CleanWidget : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, views(ctx)) }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == ACTION_CLEAN) {
            Toast.makeText(ctx, "CKleaner ক্লিন করছে…", Toast.LENGTH_SHORT).show()
            Scheduler.cleanNow(ctx)
        }
    }

    companion object {
        const val ACTION_CLEAN = "com.ckleaner.app.action.CLEAN"

        fun views(ctx: Context): RemoteViews {
            val st = DeviceInfo.storage()
            val ram = DeviceInfo.ram(ctx)
            return RemoteViews(ctx.packageName, R.layout.widget_clean).apply {
                setTextViewText(R.id.w_storage, "স্টোরেজ ${st.pct}% • ${st.free.toSize()} খালি")
                setProgressBar(R.id.w_bar, 100, st.pct, false)
                setTextViewText(R.id.w_ram, "RAM ${ram.pct}% ব্যবহৃত")
                setOnClickPendingIntent(
                    R.id.w_clean, PendingIntent.getBroadcast(
                        ctx, 0, Intent(ctx, CleanWidget::class.java).setAction(ACTION_CLEAN),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
                setOnClickPendingIntent(
                    R.id.w_root, PendingIntent.getActivity(
                        ctx, 1, Intent(ctx, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
            }
        }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            mgr.getAppWidgetIds(ComponentName(ctx, CleanWidget::class.java))
                .forEach { mgr.updateAppWidget(it, views(ctx)) }
        }
    }
}
