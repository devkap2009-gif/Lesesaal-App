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
    static final int ACC = Color.parseColor("#7FD4FF"), ACC2 = Color.parseColor("#7FD4FF"), FG = Color.parseColor("#F2F7FF"), MUTED = Color.parseColor("#8FA6C4"),
            PANEL = Color.parseColor("#B30C1A30"), FIELD = Color.parseColor("#990A1628"), EDGE = Color.parseColor("#4D78A8"), INK = Color.parseColor("#06101F");
    interface Close { void close(); }

    /* Lumen schickt die Daten (7 Tage) – hier gespeichert, damit das Dashboard sofort und ohne Internet da ist */
    static void save(Context c, String json) { c.getSharedPreferences(Notif.PREF, 0).edit().putString("dash", json == null ? "{}" : json).apply(); }

    private final Context c; private final Close close; private final float dpv;
    Dash(Context c, Close close) { this.c = c; this.close = close; this.dpv = c.getResources().getDisplayMetrics().density; }
    private int dp(float v) { return (int) (v * dpv); }

    /* Panel mit abgeschrägter Ecke oben links und unten rechts (wie die Vorlage) */
    static class Cut extends android.graphics.drawable.Drawable {
        final android.graphics.Paint f = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), st = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); final float k;
        Cut(int fill, int stroke, float k, float sw) { f.setColor(fill); st.setColor(stroke); st.setStyle(android.graphics.Paint.Style.STROKE); st.setStrokeWidth(sw); this.k = k; }
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds(); float h = st.getStrokeWidth() / 2, l = b.left + h, t = b.top + h, r = b.right - h, bo = b.bottom - h;
            android.graphics.Path p = new android.graphics.Path(); p.moveTo(l + k, t); p.lineTo(r, t); p.lineTo(r, bo - k); p.lineTo(r - k, bo); p.lineTo(l, bo); p.lineTo(l, t + k); p.close();
            c.drawPath(p, f); if (st.getColor() != 0) c.drawPath(p, st);
        }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(android.graphics.ColorFilter cf) {} @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
    private Cut cut(int fill, int stroke, float k) { return new Cut(fill, stroke, dp(k), dp(1)); }
    private android.graphics.drawable.Drawable box(int fill, int stroke) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); if (stroke != 0) g.setStroke(dp(1), stroke); return g; }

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

    private LinearLayout live; private TextView liveTitle, liveMain, liveSub; private View liveBar, liveTrack; private JSONArray items; private String todayKey;
    private int mins(String hm) { try { return Integer.parseInt(hm.substring(0, 2)) * 60 + Integer.parseInt(hm.substring(3, 5)); } catch (Exception e) { return -1; } }
    /* aktualisiert die Live-Karte: läuft gerade (mit Balken) oder nächster Punkt mit Countdown */
    void updateLive() {
        if (live == null) return;
        Calendar n = Calendar.getInstance(); int now = n.get(Calendar.HOUR_OF_DAY) * 60 + n.get(Calendar.MINUTE);
        JSONObject cur = null, next = null; int cs = 0, ce = 0, ns = 0;
        java.util.Set<String> done = c.getSharedPreferences(Notif.PREF, 0).getStringSet("dashdone", new java.util.HashSet<>());
        if (items != null) for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i); if (it == null || !todayKey.equals(it.optString("d"))) continue;
            if (done.contains(it.optString("rid", "-"))) continue;
            int st = mins(it.optString("t", "")); if (st < 0) continue;
            int en = mins(it.optString("e", "")); if (en < 0) en = st + ("rem".equals(it.optString("k")) ? 0 : 45);
            if (st <= now && now < en && cur == null) { cur = it; cs = st; ce = en; }
            else if (st > now && next == null) { next = it; ns = st; }
        }
        if (cur != null) {
            liveTitle.setText("LÄUFT GERADE"); liveMain.setText(cur.optString("x"));
            liveSub.setText("noch " + (ce - now) + " Min. · bis " + String.format(Locale.GERMANY, "%02d:%02d", ce / 60, ce % 60) + (next != null ? "  ·  danach: " + next.optString("x") : ""));
            final float f = Math.max(0.02f, Math.min(1f, (now - cs) / (float) Math.max(1, ce - cs)));
            liveTrack.setVisibility(View.VISIBLE);
            liveTrack.post(() -> { android.view.ViewGroup.LayoutParams lpb = liveBar.getLayoutParams(); lpb.width = (int) (liveTrack.getWidth() * f); liveBar.setLayoutParams(lpb); });
        } else if (next != null) {
            int d = ns - now; liveTitle.setText("ALS NÄCHSTES");
            liveMain.setText(next.optString("x"));
            liveSub.setText((d < 60 ? "in " + d + " Min." : "in " + (d / 60) + " Std. " + (d % 60) + " Min.") + " · " + next.optString("t") + (next.optString("s").isEmpty() ? "" : " · " + next.optString("s")));
            liveTrack.setVisibility(View.GONE);
        } else {
            liveTitle.setText("HEUTE"); liveMain.setText("Für heute ist alles erledigt"); liveSub.setText("Zeit für etwas Eigenes – oder frag deinen AI Assistenten."); liveTrack.setVisibility(View.GONE);
        }
    }

    /* Karten nacheinander hereinschweben lassen */
    static void enter(android.view.ViewGroup col, float dp) {
        for (int i = 0; i < col.getChildCount(); i++) {
            View v = col.getChildAt(i); v.setAlpha(0f); v.setTranslationY(22 * dp);
            v.animate().alpha(1f).translationY(0).setStartDelay(60 + i * 45L).setDuration(320).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        }
    }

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

        /* Kopf: Uhr links, Tag/Datum daneben, Akku rechts */
        LinearLayout head = new LinearLayout(c); head.setGravity(Gravity.CENTER_VERTICAL); head.setPadding(0, dp(6), dp(44), 0);
        TextClock clock = new TextClock(c);
        clock.setFormat24Hour("HH:mm"); clock.setFormat12Hour("HH:mm");
        clock.setTextSize(52); clock.setTextColor(FG); clock.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        clock.setShadowLayer(dp(12), 0, 0, Color.parseColor("#997FD4FF"));
        android.animation.ValueAnimator pulse = android.animation.ValueAnimator.ofFloat(8f, 18f); pulse.setDuration(2600); pulse.setRepeatMode(android.animation.ValueAnimator.REVERSE); pulse.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        pulse.addUpdateListener(a -> clock.setShadowLayer(dp((float) a.getAnimatedValue()), 0, 0, Color.parseColor("#B37FD4FF")));
        clock.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() { public void onViewAttachedToWindow(View v) { pulse.start(); } public void onViewDetachedFromWindow(View v) { pulse.cancel(); } });
        head.addView(clock);
        LinearLayout dd = new LinearLayout(c); dd.setOrientation(LinearLayout.VERTICAL); dd.setPadding(dp(14), 0, 0, 0);
        TextClock day = new TextClock(c); day.setFormat24Hour("EEEE"); day.setFormat12Hour("EEEE"); day.setTextSize(17); day.setTextColor(MUTED);
        TextClock dat = new TextClock(c); dat.setFormat24Hour("d. MMM"); dat.setFormat12Hour("d. MMM"); dat.setTextSize(17); dat.setTextColor(MUTED);
        dd.addView(day); dd.addView(dat);
        head.addView(dd, new LinearLayout.LayoutParams(0, -2, 1));
        try { android.os.BatteryManager bm = (android.os.BatteryManager) c.getSystemService(Context.BATTERY_SERVICE); int pct = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY); if (pct > 0) head.addView(tv(pct + " %", 17, ACC, false)); } catch (Exception ignored) {}
        col.addView(head, lp(-1, -2, 0));
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String gr = h < 5 ? "Gute Nacht" : h < 11 ? "Guten Morgen" : h < 17 ? "Hallo" : h < 22 ? "Guten Abend" : "Gute Nacht";
        String nm = D.optString("name", "");
        TextView greet = tv(gr + (nm.isEmpty() ? "" : ", " + nm), 15, ACC, false);
        col.addView(greet, lp(-1, -2, 2));

        /* Jetzt / Als nächstes – live mit Fortschritt */
        live = new LinearLayout(c); live.setOrientation(LinearLayout.VERTICAL); live.setPadding(dp(14), dp(12), dp(14), dp(12));
        live.setBackground(cut(Color.parseColor("#B3102540"), Color.parseColor("#997FD4FF"), 14));
        liveTitle = tv("", 11, ACC, false); liveTitle.setLetterSpacing(0.16f); live.addView(liveTitle);
        liveMain = tv("", 17, FG, true); live.addView(liveMain, lp(-1, -2, 4));
        liveSub = tv("", 13, MUTED, false); live.addView(liveSub, lp(-1, -2, 2));
        android.widget.FrameLayout track = new android.widget.FrameLayout(c); track.setBackground(box(Color.parseColor("#33FFFFFF"), 0));
        liveBar = new View(c); liveBar.setBackground(box(ACC, 0));
        track.addView(liveBar, new android.widget.FrameLayout.LayoutParams(0, -1));
        liveTrack = track;
        live.addView(track, lp(-1, dp(4), 10));
        items = D.optJSONArray("items"); todayKey = today;
        col.addView(live, lp(-1, -2, 14));
        updateLive();

        /* KI-Frage */
        LinearLayout ask = new LinearLayout(c); ask.setGravity(Gravity.CENTER_VERTICAL);
        EditText q = new EditText(c);
        q.setHint("Frag deinen AI Assistenten …"); q.setHintTextColor(MUTED); q.setTextColor(FG); q.setTextSize(15); q.setSingleLine(true);
        q.setImeOptions(EditorInfo.IME_ACTION_SEND); q.setBackground(box(FIELD, EDGE));
        q.setPadding(dp(14), dp(11), dp(14), dp(11));
        ask.addView(q, new LinearLayout.LayoutParams(0, -2, 1));
        TextView go = tv("↑", 20, INK, true); go.setGravity(Gravity.CENTER); go.setBackground(cut(ACC, 0, 10));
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
            ec.setBackground(cut(PANEL, Color.parseColor("#B3F0607A"), 12));
            ec.addView(tv("📝  " + ex.optString("title"), 15, FG, true), new LinearLayout.LayoutParams(0, -2, 1));
            ec.addView(tv(ex.optString("when"), 13, Color.parseColor("#F0607A"), false));
            col.addView(ec, lp(-1, -2, 12));
        }

        /* Heute */
        col.addView(section("HEUTE", D.optJSONArray("items"), today, now, true), lp(-1, -2, 12));
        LinearLayout mo = section("MORGEN", D.optJSONArray("items"), tomorrow, null, false);
        if (mo != null) col.addView(mo, lp(-1, -2, 10));

        /* Schnell-Erinnerung (funktioniert offline, sofort als echte Mitteilung) */
        LinearLayout rc = new LinearLayout(c); rc.setOrientation(LinearLayout.VERTICAL); rc.setPadding(dp(14), dp(12), dp(14), dp(12));
        rc.setBackground(cut(PANEL, EDGE, 14));
        TextView rh = tv("SCHNELL-ERINNERUNG", 13, ACC, false); rh.setLetterSpacing(0.16f); rc.addView(rh);
        EditText rt = new EditText(c);
        rt.setHint("Erinnere mich an …"); rt.setHintTextColor(MUTED); rt.setTextColor(FG); rt.setTextSize(15); rt.setSingleLine(true);
        rt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES); rt.setBackground(null); rt.setPadding(0, dp(8), 0, dp(6));
        rc.addView(rt, new LinearLayout.LayoutParams(-1, -2));
        HorizontalScrollView hs = new HorizontalScrollView(c); hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(c);
        String[][] opts = {{"15 Min.", "m15"}, {"1 Std.", "m60"}, {"Heute 18:00", "t18"}, {"Heute 21:00", "t21"}, {"Morgen 7:00", "n07"}, {"Morgen 15:00", "n15"}};
        for (String[] o : opts) {
            TextView ch = tv(o[0], 13, ACC2, true); ch.setPadding(dp(12), dp(7), dp(12), dp(7));
            ch.setBackground(box(FIELD, EDGE)); ch.setTextColor(FG);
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
            tl.setBackground(box(FIELD, EDGE));
            tl.addView(tv(t[0], 22, ACC, false));
            TextView lab = tv(t[1], 12, FG, false); lab.setPadding(0, dp(4), 0, 0); tl.addView(lab);
            tl.setOnClickListener(v -> open("dash".equals(t[2]) ? "tutor" : t[2], null));
            GridLayout.LayoutParams gp = new GridLayout.LayoutParams(); gp.width = w; gp.setMargins(dp(3), dp(4), dp(3), dp(4));
            g.addView(tl, gp);
        }
        col.addView(g, lp(-1, -2, 10));
        enter(col, dpv);
        /* live: jede 30 Sek. aktualisieren, solange sichtbar */
        Runnable[] tick = new Runnable[1];
        tick[0] = () -> { updateLive(); if (sv.isAttachedToWindow()) sv.postDelayed(tick[0], 30000); };
        sv.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() { public void onViewAttachedToWindow(View v) { sv.postDelayed(tick[0], 30000); } public void onViewDetachedFromWindow(View v) { sv.removeCallbacks(tick[0]); } });
        return sv;
    }

    private LinearLayout section(String title, JSONArray items, String day, String now, boolean always) {
        LinearLayout box = new LinearLayout(c); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(14), dp(12), dp(14), dp(8));
        box.setBackground(cut(PANEL, EDGE, 14));
        TextView hd = tv(title, 13, ACC, false); hd.setLetterSpacing(0.16f); box.addView(hd);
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
                ok.setBackground(box(FIELD, EDGE));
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
