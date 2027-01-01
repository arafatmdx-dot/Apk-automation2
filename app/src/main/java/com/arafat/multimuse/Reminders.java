package com.arafat.multimuse;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import java.util.List;

/** Reminds the person to look at a tab. The app itself never opens or touches the tab. */
public class Reminders extends BroadcastReceiver {
    private static final String CHANNEL = "reminders";

    static void schedule(Context c, Account a) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (a.remindAt == 0) am.cancel(intent(c, a.id));
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.remindAt, intent(c, a.id));
    }

    private static PendingIntent intent(Context c, String id) {
        return PendingIntent.getBroadcast(c, 0,
            new Intent(c, Reminders.class).setData(Uri.parse("multimuse:" + id)),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** A reply arrived while the person was elsewhere. Shows the account's name only, never the text. */
    static void reply(Context c, Account a) {
        show(c, a, "নতুন উত্তর এসেছে");
    }

    private static void show(Context c, Account a, String what) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Reminder ও উত্তর", NotificationManager.IMPORTANCE_HIGH));
        PendingIntent open = PendingIntent.getActivity(c, 0,
            new Intent(c, BrowserActivity.class).setData(Uri.parse("multimuse:" + a.id)).putExtra("id", a.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        nm.notify(a.id.hashCode(), new Notification.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_app).setContentTitle(a.name).setContentText(what)
            .setContentIntent(open).setAutoCancel(true).build());
    }

    @Override public void onReceive(Context c, Intent i) {
        Store store = new Store(c);
        List<Account> all = store.load();
        if (i.getAction() != null) { // the phone restarted or the app was updated: set them again
            for (Account a : all) if (a.remindAt != 0) schedule(c, a);
            return;
        }
        Account a = i.getData() == null ? null : store.find(all, i.getData().getSchemeSpecificPart());
        if (a == null) return;
        a.remindAt = 0;
        store.save(all);
        show(c, a, "এই account-টা দেখার সময় হয়েছে");
    }
}
