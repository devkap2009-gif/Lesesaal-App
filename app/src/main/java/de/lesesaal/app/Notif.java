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
import android.app.RemoteInput;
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

    static PendingIntent pi(Context c, int i, JSONObject o, int flags) {
        Intent it = new Intent(c, Notif.class).setAction("de.lesesaal.app.NOTIFY." + i);
        if (o != null) { it.putExtra("t", o.optString("title", "Lumen")); it.putExtra("x", o.optString("text", "")); it.putExtra("kind", o.optString("kind", "")); it.putExtra("rid", o.optString("rid", "")); }
        return PendingIntent.getBroadcast(c, 7000 + i, it, flags | PendingIntent.FLAG_IMMUTABLE);
    }

    /* Aktionen aus der Mitteilung, die Lumen beim nächsten Öffnen abholt */
    static synchronized void queue(Context c, String type, String rid, String text) {
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        try {
            JSONArray q = new JSONArray(p.getString("queue", "[]"));
            JSONObject o = new JSONObject(); o.put("type", type); o.put("rid", rid == null ? "" : rid); o.put("text", text == null ? "" : text); o.put("at", System.currentTimeMillis());
            q.put(o); p.edit().putString("queue", q.toString()).apply();
        } catch (Exception ignored) {}
    }

    static synchronized String take(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        String q = p.getString("queue", "[]"); p.edit().putString("queue", "[]").apply(); return q;
    }

    static void show(Context c, String title, String text, String kind, String rid) {
        channel(c);
        int nid = (int) (System.currentTimeMillis() % 100000);
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("route", "pro".equals(kind) ? "tutor" : "planer");
        PendingIntent tap = PendingIntent.getActivity(c, nid, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, CH) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setContentIntent(tap).setColor(0xFFA07FF5);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
        /* Antworten → öffnet Lumen mit der Antwort, der AI Assistent antwortet sofort */
        Intent rep = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .setAction("de.lesesaal.app.REPLY." + nid).putExtra("route", "tutor").putExtra("ctx", title + ": " + text).putExtra("nid", nid);
        PendingIntent rpi = PendingIntent.getActivity(c, 20000 + nid, rep, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
        RemoteInput ri = new RemoteInput.Builder("reply").setLabel("Antwort an deinen AI Assistenten").build();
        b.addAction(new Notification.Action.Builder(null, "Antworten", rpi).addRemoteInput(ri).build());
        if ("rem".equals(kind) && rid != null && !rid.isEmpty()) {
            Intent dn = new Intent(c, Notif.class).setAction("de.lesesaal.app.DONE." + nid).putExtra("rid", rid).putExtra("nid", nid);
            b.addAction(new Notification.Action.Builder(null, "Erledigt", PendingIntent.getBroadcast(c, 30000 + nid, dn, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        }
        Intent sn = new Intent(c, Notif.class).setAction("de.lesesaal.app.SNOOZE." + nid).putExtra("t", title).putExtra("x", text).putExtra("kind", kind).putExtra("rid", rid).putExtra("nid", nid);
        b.addAction(new Notification.Action.Builder(null, "10 Min. später", PendingIntent.getBroadcast(c, 40000 + nid, sn, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)).build());
        try { ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(nid, b.build()); } catch (SecurityException ignored) {}
    }

    static void scheduleAll(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREF, 0);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        int prev = p.getInt("count", 0);
        for (int i = 0; i < prev; i++) {
            PendingIntent old = pi(c, i, null, PendingIntent.FLAG_NO_CREATE);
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
                PendingIntent x = pi(c, n, o, PendingIntent.FLAG_UPDATE_CURRENT);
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
        if (act == null) return;
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (act.startsWith("de.lesesaal.app.DONE")) {
            queue(c, "done", it.getStringExtra("rid"), null);
            nm.cancel(it.getIntExtra("nid", 0));
            return;
        }
        if (act.startsWith("de.lesesaal.app.SNOOZE")) {
            nm.cancel(it.getIntExtra("nid", 0));
            Intent again = new Intent(c, Notif.class).setAction("de.lesesaal.app.NOTIFY.snooze" + System.currentTimeMillis())
                    .putExtra("t", it.getStringExtra("t")).putExtra("x", it.getStringExtra("x")).putExtra("kind", it.getStringExtra("kind")).putExtra("rid", it.getStringExtra("rid"));
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            PendingIntent p = PendingIntent.getBroadcast(c, 50000 + (int) (System.currentTimeMillis() % 9999), again, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long at = System.currentTimeMillis() + 10 * 60 * 1000;
            if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p); else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
            return;
        }
        if (!act.startsWith("de.lesesaal.app.NOTIFY")) return;
        show(c, it.getStringExtra("t"), it.getStringExtra("x"), it.getStringExtra("kind"), it.getStringExtra("rid"));
    }
}
