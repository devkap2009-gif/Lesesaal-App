package de.lesesaal.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/** Echte Benachrichtigungen für Lumen: plant Alarme aus der Liste, die die Web-App schickt. */
public class Notif extends BroadcastReceiver {
    static final String PREF = "lumen_notif", CH = "lumen_plan";

    static void save(Context c, String json) {
        c.getSharedPreferences(PREF, 0).edit().putString("list", json).apply();
        scheduleAll(c);
    }

    static void channel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm.getNotificationChannel(CH) == null) {
                NotificationChannel ch = new NotificationChannel(CH, "Planer & Erinnerungen", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Stundenplan, Training, Klausuren, Hausaufgaben und Erinnerungen aus Lumen");
                nm.createNotificationChannel(ch);
            }
        }
    }

    static PendingIntent pi(Context c, int i, String title, String text, int flags) {
        Intent it = new Intent(c, Notif.class).setAction("de.lesesaal.app.NOTIFY." + i);
        if (title != null) { it.putExtra("t", title); it.putExtra("x", text); it.putExtra("n", i); }
        return PendingIntent.getBroadcast(c, 7000 + i, it, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    static void scheduleAll(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        int prev = p.getInt("count", 0);
        for (int i = 0; i < prev; i++) {
            PendingIntent old = pi(c, i, null, null, PendingIntent.FLAG_NO_CREATE);
            if (old != null) { am.cancel(old); old.cancel(); }
        }
        int n = 0;
        try {
            JSONArray a = new JSONArray(p.getString("list", "[]"));
            long now = System.currentTimeMillis();
            boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            for (int i = 0; i < a.length() && n < 64; i++) {
                JSONObject o = a.getJSONObject(i);
                long at = o.optLong("at", 0);
                if (at <= now) continue;
                PendingIntent x = pi(c, n, o.optString("title", "Lumen"), o.optString("text", ""), PendingIntent.FLAG_UPDATE_CURRENT);
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, x);
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, x);
                n++;
            }
        } catch (Exception ignored) {}
        p.edit().putInt("count", n).apply();
    }

    @Override
    public void onReceive(Context c, Intent it) {
        String act = it.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(act) || "android.intent.action.MY_PACKAGE_REPLACED".equals(act)
                || "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED".equals(act)) {
            scheduleAll(c);
            return;
        }
        if (act == null || !act.startsWith("de.lesesaal.app.NOTIFY")) return;
        channel(c);
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("route", "planer");
        PendingIntent tap = PendingIntent.getActivity(c, 1, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(it.getStringExtra("t"))
                .setContentText(it.getStringExtra("x"))
                .setStyle(new Notification.BigTextStyle().bigText(it.getStringExtra("x")))
                .setAutoCancel(true)
                .setContentIntent(tap)
                .setColor(0xFFA07FF5);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        try {
            ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE))
                    .notify((int) (System.currentTimeMillis() % 100000), b.build());
        } catch (SecurityException ignored) {}
    }
}
