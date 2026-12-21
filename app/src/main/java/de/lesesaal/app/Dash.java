package de.lesesaal.app;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Eigenes, natives Schnell-Dashboard (ohne WebView): Uhr, Heute, nächste Klausur, Schnell-Erinnerung, KI-Frage, Kacheln. */
public class Dash {
    static final int ACC = Color.parseColor("#A07FF5"), ACC2 = Color.parseColor("#C1B1F8"), FG = Color.parseColor("#EDEDED"), MUTED = Color.parseColor("#8E8A9E");
    interface Close { void close(); }

    /* Lumen schickt die Daten (7 Tage) – hier gespeichert, damit das Dashboard sofort und ohne Internet da ist */
    static void save(Context c, String json) { c.getSharedPreferences(Notif.PREF, 0).edit().putString("dash", json == null ? "{}" : json).apply(); }

    private final Context c; private final Close close; private final float dpv;
    Dash(Context c, Close close) { this.c = c; this.close = close; this.dpv = c.getResources().getDisplayMetrics().density; }
    private int dp(float v) { return (int) (v * dpv); }

    private GradientDrawable card(int fill, int stroke, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(dp(r)); if (stroke != 0) g.setStroke(dp(1), stroke); return g; }
    private TextView tv(String s, float sp, int col, boolean bold) { TextView t = new TextView(c); t.setText(s); t.setTextSize(sp); t.setTextColor(col); if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return t; }
    private LinearLayout.LayoutParams lp(int w, int h, int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.topMargin = dp(top); return p; }
    private int kindColor(String k) {
        switch (k == null ? "" : k) {
            case "schule": return Color.parseColor("#7CBEF6"); case "gym": return Color.parseColor("#85CB94"); case "pflicht": return Color.parseColor("#D6B265");
            case "klausur": case "test": return Color.parseColor("#F19BAE"); case "hausaufgabe": return Color.parseColor("#D6B265"); case "rem": return Color.parseColor("#D1A3E6");
            default: return Color.parseColor("#F1A084");
        }
    }
    private void open(String route, String ask) {
        if (ask != null) { Notif.queue(c, "reply", null, ask); }
        c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("route", route));
        close.close();
    }
    private void hideKb(View v) { ((InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(), 0); }

    View build() {
        SharedPreferences p = c.getSharedPreferences(Notif.PREF, 0);
        JSONObject D; try { D = new JSONObject(p.getString("dash", "{}")); } catch (Exception e) { D = new JSONObject(); }
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(new Date());
        Calendar tc = Calendar.getInstance(); tc.add(Calendar.DATE, 1);
        String tomorrow = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(tc.getTime());
        String now = new SimpleDateFormat("HH:mm", Locale.GERMANY).format(new Date());

        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(14), dp(18), dp(28));
        sv.addView(col);

        /* Uhr & Datum (aktualisieren sich selbst) */
        TextClock clock = new TextClock(c);
        clock.setFormat24Hour("HH:mm"); clock.setFormat12Hour("HH:mm");
        clock.setTextSize(68); clock.setTextColor(FG); clock.setTypeface(Typeface.create("sans-serif-thin", Typeface.NORMAL));
        clock.setGravity(Gravity.CENTER); clock.setShadowLayer(dp(14), 0, 0, Color.parseColor("#66A07FF5"));
        col.addView(clock, lp(-1, -2, 4));
        TextClock date = new TextClock(c);
        date.setFormat24Hour("EEEE, d. MMMM"); date.setFormat12Hour("EEEE, d. MMMM");
        date.setTextSize(15); date.setTextColor(MUTED); date.setGravity(Gravity.CENTER);
        col.addView(date, lp(-1, -2, 0));
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String gr = h < 5 ? "Gute Nacht" : h < 11 ? "Guten Morgen" : h < 17 ? "Hallo" : h < 22 ? "Guten Abend" : "Gute Nacht";
        String nm = D.optString("name", "");
        TextView greet = tv(gr + (nm.isEmpty() ? "" : ", " + nm), 15, ACC2, true); greet.setGravity(Gravity.CENTER);
        col.addView(greet, lp(-1, -2, 6));

        /* KI-Frage */
        LinearLayout ask = new LinearLayout(c); ask.setGravity(Gravity.CENTER_VERTICAL);
        EditText q = new EditText(c);
        q.setHint("Frag deinen AI Assistenten …"); q.setHintTextColor(MUTED); q.setTextColor(FG); q.setTextSize(15); q.setSingleLine(true);
        q.setImeOptions(EditorInfo.IME_ACTION_SEND); q.setBackground(card(Color.parseColor("#1AFFFFFF"), Color.parseColor("#26FFFFFF"), 16));
        q.setPadding(dp(14), dp(11), dp(14), dp(11));
        ask.addView(q, new LinearLayout.LayoutParams(0, -2, 1));
        TextView go = tv("↑", 20, Color.BLACK, true); go.setGravity(Gravity.CENTER); go.setBackground(card(ACC, 0, 16));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(48), dp(46)); gl.leftMargin = dp(8);
        ask.addView(go, gl);
        Runnable send = () -> { String s = q.getText().toString().trim(); if (s.isEmpty()) return; hideKb(q); open("tutor", s); };
        go.setOnClickListener(v -> send.run());
        q.setOnEditorActionListener((v, a, e) -> { send.run(); return true; });
        col.addView(ask, lp(-1, -2, 18));

        /* nächste Klausur */
        JSONObject ex = D.optJSONObject("exam");
        if (ex != null) {
            LinearLayout ec = new LinearLayout(c); ec.setGravity(Gravity.CENTER_VERTICAL); ec.setPadding(dp(14), dp(12), dp(14), dp(12));
            ec.setBackground(card(Color.parseColor("#24F19BAE"), Color.parseColor("#66F19BAE"), 16));
            ec.addView(tv("📝  " + ex.optString("title"), 15, FG, true), new LinearLayout.LayoutParams(0, -2, 1));
            ec.addView(tv(ex.optString("when"), 13, ACC2, false));
            col.addView(ec, lp(-1, -2, 12));
        }

        /* Heute */
        col.addView(section("HEUTE", D.optJSONArray("items"), today, now, true), lp(-1, -2, 12));
        LinearLayout mo = section("MORGEN", D.optJSONArray("items"), tomorrow, null, false);
        if (mo != null) col.addView(mo, lp(-1, -2, 10));

        /* Schnell-Erinnerung (funktioniert offline, sofort als echte Mitteilung) */
        LinearLayout rc = new LinearLayout(c); rc.setOrientation(LinearLayout.VERTICAL); rc.setPadding(dp(14), dp(12), dp(14), dp(12));
        rc.setBackground(card(Color.parseColor("#12FFFFFF"), Color.parseColor("#18FFFFFF"), 18));
        rc.addView(tv("SCHNELL-ERINNERUNG", 11, MUTED, true));
        EditText rt = new EditText(c);
        rt.setHint("Erinnere mich an …"); rt.setHintTextColor(MUTED); rt.setTextColor(FG); rt.setTextSize(15); rt.setSingleLine(true);
        rt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES); rt.setBackground(null); rt.setPadding(0, dp(8), 0, dp(6));
        rc.addView(rt, new LinearLayout.LayoutParams(-1, -2));
        HorizontalScrollView hs = new HorizontalScrollView(c); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(c);
        String[][] opts = {{"15 Min.", "m15"}, {"1 Std.", "m60"}, {"Heute 18:00", "t18"}, {"Heute 21:00", "t21"}, {"Morgen 7:00", "n07"}, {"Morgen 15:00", "n15"}};
        for (String[] o : opts) {
            TextView ch = tv(o[0], 13, ACC2, true); ch.setPadding(dp(12), dp(7), dp(12), dp(7));
            ch.setBackground(card(Color.parseColor("#22A07FF5"), Color.parseColor("#55A07FF5"), 14));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2); cl.rightMargin = dp(8);
            ch.setOnClickListener(v -> {
                String s = rt.getText().toString().trim(); if (s.isEmpty()) { Toast.makeText(c, "Erst eintippen, woran du erinnert werden willst", Toast.LENGTH_SHORT).show(); return; }
                Calendar at = Calendar.getInstance();
                switch (o[1]) {
                    case "m15": at.add(Calendar.MINUTE, 15); break; case "m60": at.add(Calendar.MINUTE, 60); break;
                    case "t18": at.set(Calendar.HOUR_OF_DAY, 18); at.set(Calendar.MINUTE, 0); break; case "t21": at.set(Calendar.HOUR_OF_DAY, 21); at.set(Calendar.MINUTE, 0); break;
                    case "n07": at.add(Calendar.DATE, 1); at.set(Calendar.HOUR_OF_DAY, 7); at.set(Calendar.MINUTE, 0); break;
                    default: at.add(Calendar.DATE, 1); at.set(Calendar.HOUR_OF_DAY, 15); at.set(Calendar.MINUTE, 0);
                }
                at.set(Calendar.SECOND, 0);
                if (at.getTimeInMillis() <= System.currentTimeMillis()) at.add(Calendar.DATE, 1);
                quickReminder(s, at.getTimeInMillis());
                hideKb(rt); rt.setText("");
                Toast.makeText(c, "⏰ Erinnerung: " + new SimpleDateFormat("EEE HH:mm", Locale.GERMANY).format(at.getTime()), Toast.LENGTH_SHORT).show();
            });
            chips.addView(ch, cl);
        }
        hs.addView(chips);
        rc.addView(hs, lp(-1, -2, 4));
        col.addView(rc, lp(-1, -2, 12));

        /* Kacheln */
        GridLayout g = new GridLayout(c); g.setColumnCount(3);
        String[][] tiles = {{"✦", "AI Assistent", "tutor"}, {"▦", "Planer", "planer"}, {"♞", "Schach", "schach"}, {"✎", "Notizen", "notizen"}, {"❐", "Lesen", "bibliothek"}, {"◉", "Lumen", "dash"}};
        int w = (c.getResources().getDisplayMetrics().widthPixels - dp(36) - dp(20)) / 3;
        for (String[] t : tiles) {
            LinearLayout tl = new LinearLayout(c); tl.setOrientation(LinearLayout.VERTICAL); tl.setGravity(Gravity.CENTER); tl.setPadding(0, dp(14), 0, dp(12));
            tl.setBackground(card(Color.parseColor("#12FFFFFF"), Color.parseColor("#18FFFFFF"), 16));
            tl.addView(tv(t[0], 22, ACC, false));
            TextView lab = tv(t[1], 12, FG, false); lab.setPadding(0, dp(4), 0, 0); tl.addView(lab);
            tl.setOnClickListener(v -> open("dash".equals(t[2]) ? "tutor" : t[2], null));
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams(); gp.width = w; gp.setMargins(dp(3), dp(4), dp(3), dp(4));
            g.addView(tl, gp);
        }
        col.addView(g, lp(-1, -2, 10));
        return sv;
    }

    private LinearLayout section(String title, JSONArray items, String day, String now, boolean always) {
        LinearLayout box = new LinearLayout(c); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(14), dp(12), dp(14), dp(8));
        box.setBackground(card(Color.parseColor("#12FFFFFF"), Color.parseColor("#18FFFFFF"), 18));
        box.addView(tv(title, 11, MUTED, true));
        java.util.Set<String> done = c.getSharedPreferences(Notif.PREF, 0).getStringSet("dashdone", new java.util.HashSet<>());
        int n = 0;
        if (items != null) for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i); if (it == null || !day.equals(it.optString("d"))) continue;
            String rid = it.optString("rid", ""); if (!rid.isEmpty() && done.contains(rid)) continue;
            n++;
            LinearLayout row = new LinearLayout(c); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(0, dp(8), 0, dp(8));
            String t = it.optString("t", ""), e = it.optString("e", "");
            TextView tt = tv(t.isEmpty() ? "ganzt." : t, 14, kindColor(it.optString("k")), true); tt.setMinWidth(dp(56));
            row.addView(tt);
            LinearLayout tx = new LinearLayout(c); tx.setOrientation(LinearLayout.VERTICAL);
            tx.addView(tv(it.optString("x"), 15, FG, true));
            String sub = it.optString("s", ""); if (!sub.isEmpty()) tx.addView(tv(sub, 12, MUTED, false));
            row.addView(tx, new LinearLayout.LayoutParams(0, -2, 1));
            if (now != null && !t.isEmpty() && (e.isEmpty() ? t : e).compareTo(now) < 0) row.setAlpha(0.4f);
            if ("rem".equals(it.optString("k")) && !rid.isEmpty()) {
                TextView ok = tv("✓", 16, FG, false); ok.setGravity(Gravity.CENTER);
                GradientDrawable od = new GradientDrawable(); od.setShape(GradientDrawable.OVAL); od.setStroke(dp(1), Color.parseColor("#55FFFFFF")); ok.setBackground(od);
                ok.setOnClickListener(v -> {
                    Notif.queue(c, "done", rid, null);
                    java.util.Set<String> s2 = new java.util.HashSet<>(c.getSharedPreferences(Notif.PREF, 0).getStringSet("dashdone", new java.util.HashSet<>())); s2.add(rid);
                    c.getSharedPreferences(Notif.PREF, 0).edit().putStringSet("dashdone", s2).apply();
                    row.animate().alpha(0f).setDuration(180).withEndAction(() -> row.setVisibility(View.GONE)).start();
                });
                row.addView(ok, new LinearLayout.LayoutParams(dp(34), dp(34)));
            }
            box.addView(row);
            if (!always && n >= 4) break;
        }
        if (n == 0) { if (!always) return null; TextView em = tv("Heute ist nichts eingetragen.", 14, MUTED, false); em.setPadding(0, dp(8), 0, dp(6)); box.addView(em); }
        return box;
    }

    /* Erinnerung sofort als echte Mitteilung planen; Lumen übernimmt sie beim nächsten Öffnen in den Planer */
    private void quickReminder(String text, long at) {
        SharedPreferences p = c.getSharedPreferences(Notif.PREF, 0);
        try {
            JSONArray a = new JSONArray(p.getString("list", "[]"));
            JSONObject o = new JSONObject(); o.put("id", "q" + at); o.put("at", at); o.put("title", "⏰ " + text); o.put("text", "Erinnerung"); o.put("kind", "pro"); o.put("rid", "");
            a.put(o); p.edit().putString("list", a.toString()).apply();
            Notif.scheduleAll(c);
            Notif.queue(c, "addrem", null, new JSONObject().put("text", text).put("at", at).toString());
        } catch (Exception ignored) {}
    }
}
