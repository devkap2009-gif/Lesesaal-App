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
            PANEL = Color.parseColor("#4D0A1628"), FIELD = Color.parseColor("#26FFFFFF"), EDGE = 0, INK = Color.parseColor("#06101F");
    interface Close { void close(); }
    interface Engine { void ask(String id, String q, String mode); boolean ready(); }
    interface Answer { void partial(String text); void done(String text); }
    static Engine engine; static java.util.Map<String, Answer> waiting = new java.util.HashMap<>();
    static void onPartial(String id, String t) { Answer a = waiting.get(id); if (a != null) a.partial(t); }
    static void onDone(String id, String t) { Answer a = waiting.remove(id); if (a != null) a.done(t); }

    /* Lumen schickt die Daten (7 Tage) – hier gespeichert, damit das Dashboard sofort und ohne Internet da ist */
    static void save(Context c, String json) { c.getSharedPreferences(Notif.PREF, 0).edit().putString("dash", json == null ? "{}" : json).apply(); }

    private final Context c; private final Close close; private final float dpv;
    Dash(Context c, Close close) { this.c = c; this.close = close; this.dpv = c.getResources().getDisplayMetrics().density; }
    private int dp(float v) { return (int) (v * dpv); }

    /* Panel mit abgeschrägter Ecke oben links und unten rechts (wie die Vorlage) */
    static class Cut extends android.graphics.drawable.Drawable {
        final android.graphics.Paint f = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), st = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), hl = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), sc = new android.graphics.Paint(); final float k; boolean holo; final int fillC;
        Cut(int fill, int stroke, float k, float sw) { fillC = fill; f.setColor(fill); st.setColor(stroke); st.setStyle(android.graphics.Paint.Style.STROKE); st.setStrokeWidth(sw); this.k = k; hl.setColor(ACC); hl.setStrokeWidth(sw * 1.5f); hl.setStyle(android.graphics.Paint.Style.STROKE); sc.setColor(Color.argb(12, 127, 212, 255)); }
        @Override public void draw(android.graphics.Canvas c) {
            android.graphics.Rect b = getBounds(); float h = st.getStrokeWidth() / 2, l = b.left + h, t = b.top + h, r = b.right - h, bo = b.bottom - h;
            android.graphics.Path p = new android.graphics.Path(); p.moveTo(l + k, t); p.lineTo(r, t); p.lineTo(r, bo - k); p.lineTo(r - k, bo); p.lineTo(l, bo); p.lineTo(l, t + k); p.close();
            if (holo) {
                f.setShader(new android.graphics.LinearGradient(l, t, r * .6f, bo, new int[]{Color.argb(Math.min(255, Color.alpha(fillC) + 40), 22, 56, 98), fillC}, null, android.graphics.Shader.TileMode.CLAMP));
                c.drawPath(p, f);
                c.save(); c.clipPath(p); float u = sw() * 3; for (float y = t; y < bo; y += u) c.drawRect(l, y, r, y + sw() * .7f, sc);
                android.graphics.Paint tl = new android.graphics.Paint(); tl.setShader(new android.graphics.LinearGradient(l, t, r, t, new int[]{0, Color.argb(160, 127, 212, 255), 0}, null, android.graphics.Shader.TileMode.CLAMP)); c.drawRect(l, t, r, t + sw(), tl); c.restore();
                float m = sw() * 10, L = sw() * 16; hl.setAlpha(220);
                c.drawLine(r - m - L, t + m, r - m, t + m, hl); c.drawLine(r - m, t + m, r - m, t + m + L, hl);
                c.drawLine(l + m, bo - m, l + m + L, bo - m, hl); c.drawLine(l + m, bo - m - L, l + m, bo - m, hl);
            } else c.drawPath(p, f);
            if (st.getColor() != 0) c.drawPath(p, st);
        }
        private float sw() { return Math.max(1f, st.getStrokeWidth()); }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(android.graphics.ColorFilter cf) {} @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }
    private Cut cut(int fill, int stroke, float k) { Cut x = new Cut(fill, stroke, dp(k), dp(1)); x.holo = fill != ACC && Color.alpha(fill) < 255; return x; }
    private android.graphics.drawable.Drawable box(int fill, int stroke) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); if (stroke != 0) g.setStroke(dp(1), stroke); return g; }

    private GradientDrawable card(int fill, int stroke, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(dp(r)); if (stroke != 0) g.setStroke(dp(1), stroke); return g; }
    private TextView tv(String s, float sp, int col, boolean bold) { TextView t = new TextView(c); t.setText(s); t.setShadowLayer(dp(5), 0, dp(1), 0xB3000000); t.setTextSize(sp); t.setTextColor(col); if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); return t; }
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
        Holo.projectAll(col);
    }

    private View header() {
        LinearLayout col = new LinearLayout(c); col.setOrientation(LinearLayout.VERTICAL);
        JSONObject D; try { D = new JSONObject(c.getSharedPreferences(Notif.PREF, 0).getString("dash", "{}")); } catch (Exception e) { D = new JSONObject(); }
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

        return col;
    }


    /* ===== Gerüst: Kopf, Tabs, Inhalt, schwebender Knopf ===== */
    private android.widget.FrameLayout body; private final java.util.List<TextView> tabViews = new java.util.ArrayList<>(); private String tab = "start";
    View build() {
        tab = c.getSharedPreferences(Notif.PREF, 0).getString("dashtab", "start"); if ("strategie".equals(tab)) tab = "planer"; if ("logik".equals(tab)) tab = "notizen";
        android.widget.FrameLayout[] rr = new android.widget.FrameLayout[1];
        android.widget.FrameLayout root = new android.widget.FrameLayout(c) {
            @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) { if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) Holo.ripple(rr[0], e.getX(), e.getY()); return super.dispatchTouchEvent(e); }
        };
        rr[0] = root;
        root.addView(new Holo(c, 1f), new android.widget.FrameLayout.LayoutParams(-1, -1));
        LinearLayout outer = new LinearLayout(c); outer.setOrientation(LinearLayout.VERTICAL); outer.setPadding(dp(18), dp(10), dp(18), 0);
        View hd = header(); outer.addView(hd); Holo.glitch(hd, 260);
        LinearLayout tabs = new LinearLayout(c);
        String[][] T = {{"start", "Start"}, {"ki", "KI"}, {"planer", "Planer"}, {"notizen", "Notizen"}};
        for (String[] t : T) {
            TextView b = tv(t[1], 15, FG, false); b.setTag(t[0]); b.setGravity(Gravity.CENTER); b.setPadding(dp(14), dp(9), dp(14), dp(9));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2); bl.rightMargin = dp(8);
            b.setOnClickListener(v -> switchTab((String) v.getTag()));
            tabViews.add(b); tabs.addView(b, bl); Holo.project(b, 380 + tabViews.size() * 70L);
        }
        HorizontalScrollView ts = new HorizontalScrollView(c); ts.setHorizontalScrollBarEnabled(false); ts.addView(tabs);
        outer.addView(ts, lp(-1, -2, 14));
        body = new android.widget.FrameLayout(c);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, 0, 1); bp.topMargin = dp(12);
        outer.addView(body, bp);
        root.addView(outer, new android.widget.FrameLayout.LayoutParams(-1, -1));
        /* runder Knopf unten rechts: Assistent-Overlay */
        android.widget.FrameLayout fab = new android.widget.FrameLayout(c);
        GradientDrawable ring = new GradientDrawable(); ring.setShape(GradientDrawable.OVAL); ring.setColor(Color.parseColor("#990A1628")); ring.setStroke(dp(2), Color.parseColor("#557FD4FF"));
        fab.setBackground(ring);
        View dot = new View(c); GradientDrawable dd = new GradientDrawable(); dd.setShape(GradientDrawable.OVAL); dd.setColor(ACC); dd.setStroke(dp(3), Color.WHITE); dot.setBackground(dd);
        fab.addView(dot, new android.widget.FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER));
        android.widget.FrameLayout.LayoutParams fl = new android.widget.FrameLayout.LayoutParams(dp(62), dp(62), Gravity.BOTTOM | Gravity.END); fl.rightMargin = dp(18); fl.bottomMargin = dp(18);
        fab.setOnClickListener(v -> { c.startService(new Intent(c, Bubble.class).setAction("bubble")); close.close(); });
        android.animation.ObjectAnimator br = android.animation.ObjectAnimator.ofPropertyValuesHolder(dot, android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.08f), android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 1.08f));
        br.setDuration(1600); br.setRepeatCount(android.animation.ValueAnimator.INFINITE); br.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        fab.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() { public void onViewAttachedToWindow(View v) { br.start(); } public void onViewDetachedFromWindow(View v) { br.cancel(); } });
        root.addView(fab, fl);
        switchTab(tab);
        return root;
    }

    private void switchTab(String t) {
        tab = t; c.getSharedPreferences(Notif.PREF, 0).edit().putString("dashtab", t).apply();
        for (TextView b : tabViews) { boolean on = t.equals(b.getTag()); b.setBackground(on ? box(ACC, ACC) : box(FIELD, EDGE)); b.setTextColor(on ? INK : FG); }
        View v = "ki".equals(t) ? buildKI() : "planer".equals(t) ? buildPlaner() : "notizen".equals(t) ? buildNotes() : buildStart();
        body.removeAllViews(); body.addView(v, new android.widget.FrameLayout.LayoutParams(-1, -1));
        v.setAlpha(0f); v.setTranslationX(dp(18)); v.animate().alpha(1f).translationX(0).setDuration(220).setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
        if (v instanceof ScrollView && ((ScrollView) v).getChildCount() > 0 && ((ScrollView) v).getChildAt(0) instanceof android.view.ViewGroup) Holo.projectAll((android.view.ViewGroup) ((ScrollView) v).getChildAt(0));
        Holo.scan(body);
    }

    private ScrollView scroll(LinearLayout col) { ScrollView sv = new ScrollView(c); sv.setVerticalScrollBarEnabled(false); col.setPadding(0, dp(2), 0, dp(96)); sv.addView(col); return sv; }
    private LinearLayout panel(String title) {
        LinearLayout p = new LinearLayout(c); p.setOrientation(LinearLayout.VERTICAL); p.setPadding(dp(16), dp(14), dp(16), dp(16)); p.setBackground(cut(PANEL, EDGE, 16));
        if (title != null) { TextView h = tv(title, 15, ACC, false); h.setLetterSpacing(0.16f); p.addView(h); }
        return p;
    }
    private TextView chip(String s, boolean on) { TextView b = tv(s, 15, on ? INK : FG, false); b.setPadding(dp(14), dp(9), dp(14), dp(9)); b.setBackground(on ? box(ACC, ACC) : box(FIELD, EDGE)); return b; }
    private TextView bigBtn(String s) { TextView b = tv(s, 16, INK, true); b.setGravity(Gravity.CENTER); b.setPadding(0, dp(13), 0, dp(13)); b.setBackground(cut(ACC, 0, 12)); return b; }
    private EditText field(String hint, boolean multi) {
        EditText e = new EditText(c); e.setHint(hint); e.setHintTextColor(MUTED); e.setTextColor(FG); e.setTextSize(15); e.setBackground(box(FIELD, EDGE)); e.setPadding(dp(14), dp(12), dp(14), dp(12));
        if (!multi) e.setSingleLine(true); else { e.setMinLines(2); e.setMaxLines(5); e.setGravity(Gravity.TOP); }
        return e;
    }
    private LinearLayout row() { LinearLayout r = new LinearLayout(c); r.setGravity(Gravity.CENTER_VERTICAL); return r; }
    private LinearLayout.LayoutParams wrapR(int right) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.rightMargin = dp(right); return l; }

    /* ===== KI: direkt im Dashboard antworten ===== */
    private View buildKI() {
        LinearLayout col = new LinearLayout(c); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout p = panel("FRAG DEINE KI");
        EditText q = field("Was möchtest du wissen?", true);
        p.addView(q, lp(-1, -2, 12));
        LinearLayout r = row();
        String[][] quick = {{"Plan meinen Tag", "Plan meinen heutigen Tag anhand meiner Termine – kurz und konkret."}, {"Motivier mich", "Gib mir einen kurzen, ehrlichen Motivationsschub für das, was heute ansteht."}, {"Was steht an?", "Was steht heute und morgen an? Fass es kurz zusammen."}};
        HorizontalScrollView hs = new HorizontalScrollView(c); hs.setHorizontalScrollBarEnabled(false); hs.addView(r);
        p.addView(hs, lp(-1, -2, 10));
        TextView ans = tv("", 15, FG, false); ans.setLineSpacing(0, 1.25f); ans.setTextIsSelectable(true);
        LinearLayout ap = panel("ANTWORT"); ap.addView(ans, lp(-1, -2, 8)); ap.setVisibility(View.GONE);
        LinearLayout acts = row(); TextView toNote = chip("+ Notiz", false), toChat = chip("Im Chat weiter", false), toRem = chip("+ Erinnerung", false);
        acts.addView(toNote, wrapR(8)); acts.addView(toChat, wrapR(8)); acts.addView(toRem, wrapR(0));
        ap.addView(acts, lp(-1, -2, 12));
        TextView go = bigBtn("✦  Claude fragen");
        String[] lastQ = {""}, scrCtx = {""};
        Runnable ask = () -> {
            String s = q.getText().toString().trim(); if (s.isEmpty()) return; hideKb(q); lastQ[0] = s;
            ap.setVisibility(View.VISIBLE); ans.setText("…"); ans.setAlpha(0.6f);
            if (engine == null || !engine.ready()) { ans.setText("Die KI startet noch im Hintergrund – einen Moment, dann nochmal tippen. (Dafür muss Lumen einmal bei Claude angemeldet sein.)"); ans.setAlpha(1f); return; }
            String id = "q" + System.currentTimeMillis();
            waiting.put(id, new Answer() {
                public void partial(String t) { ans.post(() -> { ans.setAlpha(1f); ans.setText(clean(t)); }); }
                public void done(String t) { ans.post(() -> { ans.setAlpha(1f); ans.setText(clean(t)); ans.setScaleX(.98f); ans.setScaleY(.98f); ans.animate().scaleX(1f).scaleY(1f).setDuration(180).start(); }); }
            });
            engine.ask(id, s + scrCtx[0], "ki"); scrCtx[0] = "";
        };
        TextView scr = chip("📱 Bildschirm lesen", true);
        scr.setOnClickListener(v -> {
            if (!ScreenReader.on()) {
                Toast.makeText(c, "Einmal erlauben: unter „Installierte Apps“ → „Lumen · Bildschirm lesen“ einschalten", Toast.LENGTH_LONG).show();
                try { c.startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {}
                close.close(); return;
            }
            String[] sc = ScreenReader.read();
            if (sc == null || sc[1].isEmpty()) { Toast.makeText(c, "Auf dem Bildschirm war kein Text zu finden.", Toast.LENGTH_SHORT).show(); return; }
            if (q.getText().toString().trim().isEmpty()) q.setText("Was ist auf meinem Bildschirm? Fass es kurz zusammen und hilf mir damit.");
            scrCtx[0] = "\n\n[BILDSCHIRM – sichtbarer Text der App „" + sc[0] + "“]\n" + sc[1];
            Toast.makeText(c, "📱 " + sc[0] + " gelesen", Toast.LENGTH_SHORT).show();
            ask.run();
        });
        r.addView(scr, wrapR(8));
        for (String[] k : quick) { TextView ch = chip(k[0], false); ch.setOnClickListener(v -> { q.setText(k[1]); ask.run(); }); r.addView(ch, wrapR(8)); }
        go.setOnClickListener(v -> ask.run());
        p.addView(go, lp(-1, -2, 14));
        toNote.setOnClickListener(v -> { try { Notif.queue(c, "note", null, new JSONObject().put("title", lastQ[0].length() > 60 ? lastQ[0].substring(0, 60) + "…" : lastQ[0]).put("md", ans.getText().toString()).toString()); } catch (Exception ignored) {} Toast.makeText(c, "✎ Wird als Notiz gespeichert", Toast.LENGTH_SHORT).show(); });
        toChat.setOnClickListener(v -> open("tutor", lastQ[0]));
        toRem.setOnClickListener(v -> { switchTab("start"); });
        col.addView(p);
        col.addView(ap, lp(-1, -2, 12));
        col.addView(focusPanel(), lp(-1, -2, 12));
        return scroll(col);
    }
    private static String clean(String t) { return t == null ? "" : t.replaceAll("\\*\\*|__|`|#+ ", "").replaceAll("\\$([^$]+)\\$", "$1").trim(); }

    /* ===== Fokus-Timer (25 Min.) ===== */
    private View focusPanel() {
        SharedPreferences sp = c.getSharedPreferences(Notif.PREF, 0);
        LinearLayout p = panel("FOKUS · TIEFE ARBEIT");
        TextView big = tv("25:00", 46, FG, false); big.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL)); big.setShadowLayer(dp(10), 0, 0, Color.parseColor("#997FD4FF"));
        p.addView(big, lp(-1, -2, 6));
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY).format(new Date());
        TextView sub = tv("Heute: " + (today.equals(sp.getString("fday", "")) ? sp.getInt("fcount", 0) : 0) + " Sitzungen", 14, MUTED, false); p.addView(sub);
        android.widget.ProgressBar bar = new android.widget.ProgressBar(c, null, android.R.attr.progressBarStyleHorizontal); bar.setMax(1000);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACC)); bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#33FFFFFF")));
        p.addView(bar, lp(-1, dp(6), 12));
        LinearLayout r = row(); TextView st = chip("Start", true), rs = chip("Zurücksetzen", false), m5 = chip("5 Min. Pause", false);
        r.addView(st, wrapR(8)); r.addView(m5, wrapR(8)); r.addView(rs, wrapR(0)); p.addView(r, lp(-1, -2, 12));
        Runnable[] tick = new Runnable[1];
        Runnable paint = () -> {
            long end = sp.getLong("fend", 0), left = sp.getLong("fleft", 25 * 60000L), total = sp.getLong("ftotal", 25 * 60000L);
            long rem = end > 0 ? Math.max(0, end - System.currentTimeMillis()) : left;
            big.setText(String.format(Locale.GERMANY, "%02d:%02d", rem / 60000, (rem / 1000) % 60));
            bar.setProgress((int) (1000 - rem * 1000 / Math.max(1, total)));
            st.setText(end > 0 ? "Pause" : (rem < total ? "Weiter" : "Start"));
            if (end > 0 && rem == 0) {
                int n = today.equals(sp.getString("fday", "")) ? sp.getInt("fcount", 0) : 0;
                sp.edit().putLong("fend", 0).putLong("fleft", 25 * 60000L).putLong("ftotal", 25 * 60000L).putString("fday", today).putInt("fcount", n + 1).apply();
                sub.setText("Heute: " + (n + 1) + " Sitzungen");
                Toast.makeText(c, "✓ Fokus-Sitzung geschafft!", Toast.LENGTH_LONG).show();
            }
        };
        tick[0] = () -> { paint.run(); if (big.isAttachedToWindow()) big.postDelayed(tick[0], 1000); };
        big.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() { public void onViewAttachedToWindow(View v) { big.post(tick[0]); } public void onViewDetachedFromWindow(View v) { big.removeCallbacks(tick[0]); } });
        st.setOnClickListener(v -> {
            long end = sp.getLong("fend", 0);
            if (end > 0) sp.edit().putLong("fleft", Math.max(0, end - System.currentTimeMillis())).putLong("fend", 0).apply();
            else { long left = sp.getLong("fleft", 25 * 60000L); long at = System.currentTimeMillis() + left; sp.edit().putLong("fend", at).apply(); scheduleFocusEnd(at); }
            paint.run();
        });
        rs.setOnClickListener(v -> { sp.edit().putLong("fend", 0).putLong("fleft", 25 * 60000L).putLong("ftotal", 25 * 60000L).apply(); paint.run(); });
        m5.setOnClickListener(v -> { long at = System.currentTimeMillis() + 5 * 60000L; sp.edit().putLong("ftotal", 5 * 60000L).putLong("fleft", 5 * 60000L).putLong("fend", at).apply(); scheduleFocusEnd(at); paint.run(); });
        paint.run();
        return p;
    }
    private void scheduleFocusEnd(long at) {
        try {
            android.app.AlarmManager am = (android.app.AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            Intent t = new Intent(c, Notif.class).setAction("de.lesesaal.app.NOTIFY.focus").putExtra("t", "✓ Fokus-Zeit vorbei").putExtra("x", "Stark! Kurz durchatmen – oder gleich die nächste Runde.").putExtra("kind", "pro").putExtra("rid", "");
            android.app.PendingIntent pi = android.app.PendingIntent.getBroadcast(c, 6998, t, android.app.PendingIntent.FLAG_UPDATE_CURRENT | android.app.PendingIntent.FLAG_IMMUTABLE);
            if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi); else am.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Exception ignored) {}
    }

    /* ===== Notizen: lesen, schnell schreiben, mit KI ausformulieren ===== */
    private View buildNotes() {
        SharedPreferences sp = c.getSharedPreferences(Notif.PREF, 0);
        LinearLayout col = new LinearLayout(c); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout np = panel("NEUE NOTIZ");
        EditText ti = field("Titel", false); np.addView(ti, lp(-1, -2, 10));
        EditText bd = field("Gedanke, Idee, Mitschrift …", true); bd.setMinLines(4); bd.setMaxLines(10); np.addView(bd, lp(-1, -2, 8));
        LinearLayout r = row(); TextView save = chip("Speichern", true), ai = chip("✦ Ausformulieren", false), scr = chip("📱 Vom Bildschirm", false);
        r.addView(save, wrapR(8)); r.addView(ai, wrapR(8)); r.addView(scr, wrapR(0));
        HorizontalScrollView hs = new HorizontalScrollView(c); hs.setHorizontalScrollBarEnabled(false); hs.addView(r); np.addView(hs, lp(-1, -2, 12));
        col.addView(np);
        LinearLayout list = panel("DEINE NOTIZEN");
        col.addView(list, lp(-1, -2, 12));
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            while (list.getChildCount() > 1) list.removeViewAt(1);
            JSONArray N = null; try { N = new JSONObject(sp.getString("dash", "{}")).optJSONArray("notes"); } catch (Exception ignored) {}
            JSONArray L = null; try { L = new JSONArray(sp.getString("dnotes", "[]")); } catch (Exception ignored) { L = new JSONArray(); }
            java.util.List<JSONObject> all = new java.util.ArrayList<>();
            for (int i = 0; L != null && i < L.length(); i++) all.add(L.optJSONObject(i));
            for (int i = 0; N != null && i < N.length(); i++) { JSONObject o = N.optJSONObject(i); boolean dup = false; for (JSONObject x : all) if (x.optString("t").equals(o.optString("t")) && x.optString("x").equals(o.optString("x"))) dup = true; if (!dup) all.add(o); }
            if (all.isEmpty()) { list.addView(tv("Noch keine Notizen. Schreib oben deine erste.", 14, MUTED, false), lp(-1, -2, 8)); return; }
            int n = 0;
            for (JSONObject o : all) {
                if (o == null || n++ >= 25) continue;
                LinearLayout it = new LinearLayout(c); it.setOrientation(LinearLayout.VERTICAL); it.setPadding(dp(12), dp(10), dp(12), dp(10)); it.setBackground(box(Color.parseColor("#1A7FD4FF"), 0));
                TextView h = tv(o.optString("t", "Notiz"), 15, FG, true); it.addView(h);
                TextView x = tv(o.optString("x", "").replaceAll("[#*_`>]", "").trim(), 13, MUTED, false); x.setMaxLines(2); x.setEllipsize(android.text.TextUtils.TruncateAt.END); x.setLineSpacing(0, 1.2f);
                if (x.getText().length() > 0) it.addView(x, lp(-1, -2, 4));
                it.setOnClickListener(v -> { boolean open = x.getMaxLines() == 2; x.setMaxLines(open ? 60 : 2); x.setTextColor(open ? FG : MUTED); Holo.glitch(it, 0); });
                it.setOnLongClickListener(v -> { open("notizen", null); return true; });
                list.addView(it, lp(-1, -2, 8));
            }
            list.addView(tv("Tippen zum Aufklappen · lange drücken öffnet Lumen", 12, MUTED, false), lp(-1, -2, 10));
        };
        fill[0].run();
        save.setOnClickListener(v -> {
            String t = ti.getText().toString().trim(), b = bd.getText().toString().trim();
            if (t.isEmpty() && b.isEmpty()) return;
            if (t.isEmpty()) t = b.length() > 40 ? b.substring(0, 40) + "…" : b;
            try {
                Notif.queue(c, "note", null, new JSONObject().put("title", t).put("md", b).toString());
                JSONArray L; try { L = new JSONArray(sp.getString("dnotes", "[]")); } catch (Exception e) { L = new JSONArray(); }
                JSONArray nl = new JSONArray(); nl.put(new JSONObject().put("t", t).put("x", b)); for (int i = 0; i < Math.min(L.length(), 9); i++) nl.put(L.get(i));
                sp.edit().putString("dnotes", nl.toString()).apply();
            } catch (Exception ignored) {}
            hideKb(bd); ti.setText(""); bd.setText("");
            Toast.makeText(c, "✎ Gespeichert – landet in Lumen", Toast.LENGTH_SHORT).show();
            Holo.flash(body, .25f); fill[0].run(); if (list.getChildCount() > 1) Holo.project(list.getChildAt(1), 0);
        });
        ai.setOnClickListener(v -> {
            String b = bd.getText().toString().trim(); if (b.isEmpty()) { Toast.makeText(c, "Schreib erst ein paar Stichpunkte", Toast.LENGTH_SHORT).show(); return; }
            if (engine == null || !engine.ready()) { Toast.makeText(c, "Die KI startet noch – gleich nochmal tippen.", Toast.LENGTH_SHORT).show(); return; }
            String id = "n" + System.currentTimeMillis(); bd.setAlpha(.6f);
            waiting.put(id, new Answer() { public void partial(String t) { bd.post(() -> bd.setText(clean(t))); } public void done(String t) { bd.post(() -> { bd.setText(clean(t)); bd.setAlpha(1f); Holo.glitch(bd, 0); }); } });
            engine.ask(id, "Formuliere diese Notiz sauber und klar aus (gleiche Sprache, gut gegliedert, keine Einleitung, nur der Notiztext):\n\n" + b, "ki");
        });
        scr.setOnClickListener(v -> {
            if (!ScreenReader.on()) { Toast.makeText(c, "Erst „Lumen · Bildschirm lesen“ in den Bedienungshilfen einschalten", Toast.LENGTH_LONG).show(); try { c.startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (Exception ignored) {} close.close(); return; }
            String[] sc = ScreenReader.read(); if (sc == null || sc[1].isEmpty()) { Toast.makeText(c, "Kein Text gefunden.", Toast.LENGTH_SHORT).show(); return; }
            if (ti.getText().length() == 0) ti.setText("Aus " + sc[0]);
            bd.setText(sc[1].length() > 3000 ? sc[1].substring(0, 3000) + " …" : sc[1]); Holo.glitch(bd, 0);
        });
        return scroll(col);
    }

    /* ===== Planer: die nächsten 7 Tage ===== */
    private View buildPlaner() {
        SharedPreferences sp = c.getSharedPreferences(Notif.PREF, 0);
        JSONObject D; try { D = new JSONObject(sp.getString("dash", "{}")); } catch (Exception e) { D = new JSONObject(); }
        JSONArray it = D.optJSONArray("items");
        LinearLayout col = new LinearLayout(c); col.setOrientation(LinearLayout.VERTICAL);
        SimpleDateFormat key = new SimpleDateFormat("yyyy-MM-dd", Locale.GERMANY), lab = new SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY);
        String now = new SimpleDateFormat("HH:mm", Locale.GERMANY).format(new Date());
        Calendar cal = Calendar.getInstance(); int shown = 0;
        JSONObject ex = D.optJSONObject("exam");
        if (ex != null) {
            LinearLayout ec = new LinearLayout(c); ec.setGravity(Gravity.CENTER_VERTICAL); ec.setPadding(dp(14), dp(12), dp(14), dp(12));
            ec.setBackground(cut(Color.parseColor("#33F0607A"), 0, 12));
            ec.addView(tv("📝  " + ex.optString("title"), 15, FG, true), new LinearLayout.LayoutParams(0, -2, 1));
            ec.addView(tv(ex.optString("when"), 13, Color.parseColor("#F0607A"), false));
            col.addView(ec, lp(-1, -2, 0));
        }
        for (int i = 0; i < 7; i++) {
            String k = key.format(cal.getTime());
            String title = i == 0 ? "HEUTE" : i == 1 ? "MORGEN" : lab.format(cal.getTime()).toUpperCase(Locale.GERMANY);
            LinearLayout sec = section(title, it, k, i == 0 ? now : null, i == 0);
            if (sec != null) { col.addView(sec, lp(-1, -2, shown == 0 && ex == null ? 0 : 10)); shown++; }
            cal.add(Calendar.DATE, 1);
        }
        if (shown == 0) col.addView(tv("Diese Woche ist noch nichts eingetragen.", 15, MUTED, false));
        LinearLayout r = row(); TextView add = chip("+ Termin", true), plan = chip("✦ Plan meine Woche", false);
        r.addView(add, wrapR(8)); r.addView(plan, wrapR(0)); col.addView(r, lp(-1, -2, 14));
        TextView ans = tv("", 15, FG, false); ans.setLineSpacing(0, 1.25f); col.addView(ans, lp(-1, -2, 10));
        add.setOnClickListener(v -> open("planer", null));
        plan.setOnClickListener(v -> {
            ans.setText("…");
            if (engine == null || !engine.ready()) { ans.setText("Die KI startet noch – gleich nochmal tippen."); return; }
            String id = "p" + System.currentTimeMillis();
            waiting.put(id, new Answer() { public void partial(String t) { ans.post(() -> ans.setText(clean(t))); } public void done(String t) { ans.post(() -> ans.setText(clean(t))); } });
            engine.ask(id, "Schau dir meine nächsten 7 Tage an und gib mir einen kurzen, konkreten Wochenplan: wann lernen, wann Pause, worauf achten.", "ki");
        });
        return scroll(col);
    }

    /* ===== Strategie: Implikations-Karte mit Erwartungswert ===== */
    static class Opt { String name; int p, gain, loss; Opt(String n, int p, int g, int l) { name = n; this.p = p; gain = g; loss = l; } double ev() { return p / 100.0 * gain - (1 - p / 100.0) * loss; } }
    private java.util.List<Opt> loadOpts() {
        java.util.List<Opt> L = new java.util.ArrayList<>();
        try { JSONArray a = new JSONArray(c.getSharedPreferences(Notif.PREF, 0).getString("strat", "")); for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); L.add(new Opt(o.optString("n"), o.optInt("p"), o.optInt("g"), o.optInt("l"))); } } catch (Exception ignored) {}
        if (L.isEmpty()) { L.add(new Opt("Ohne Gehalt starten", 90, 40, 20)); L.add(new Opt("Erst Kunden finden", 29, 150, 10)); }
        return L;
    }
    private void saveOpts(java.util.List<Opt> L, String goal) {
        JSONArray a = new JSONArray(); try { for (Opt o : L) a.put(new JSONObject().put("n", o.name).put("p", o.p).put("g", o.gain).put("l", o.loss)); } catch (Exception ignored) {}
        c.getSharedPreferences(Notif.PREF, 0).edit().putString("strat", a.toString()).putString("stratgoal", goal).apply();
    }
    class MapView extends View {
        java.util.List<Opt> L; String goal; float anim = 0f;
        final android.graphics.Paint line = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), txt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), small = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG), fill = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        MapView(java.util.List<Opt> L, String goal) { super(c); this.L = L; this.goal = goal; line.setStyle(android.graphics.Paint.Style.STROKE); txt.setColor(FG); txt.setTextSize(dp(13)); txt.setTextAlign(android.graphics.Paint.Align.CENTER); small.setColor(ACC); small.setTextSize(dp(11)); small.setTextAlign(android.graphics.Paint.Align.CENTER);
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f); va.setDuration(700); va.setInterpolator(new android.view.animation.DecelerateInterpolator()); va.addUpdateListener(x -> { anim = (float) x.getAnimatedValue(); invalidate(); }); post(va::start); }
        private void node(android.graphics.Canvas cv, float cx, float cy, String t, String s, boolean hi) {
            float w = Math.min(getWidth() * 0.44f, Math.max(txt.measureText(t), small.measureText(s)) + dp(22)), h = dp(40);
            fill.setColor(Color.parseColor("#E60A1628")); cv.drawRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, fill);
            line.setColor(hi ? ACC : Color.parseColor("#4D78A8")); line.setStrokeWidth(dp(hi ? 2 : 1.3f)); cv.drawRect(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, line);
            String tt = t; while (txt.measureText(tt) > w - dp(12) && tt.length() > 4) tt = tt.substring(0, tt.length() - 2) + "…";
            cv.drawText(tt, cx, cy - dp(2), txt); cv.drawText(s, cx, cy + dp(13), small);
        }
        @Override protected void onDraw(android.graphics.Canvas cv) {
            float W = getWidth(), H = getHeight(); int n = L.size(); if (n == 0) return;
            int best = 0; for (int i = 1; i < n; i++) if (L.get(i).ev() > L.get(best).ev()) best = i;
            float ry = dp(28), oy = H * 0.5f, gy = H - dp(28);
            for (int i = 0; i < n; i++) {
                float ox = W * (i + 1) / (n + 1);
                Opt o = L.get(i); boolean hi = i == best;
                line.setColor(hi ? ACC : Color.parseColor("#5B86B4")); line.setStrokeWidth(dp(hi ? 3.2f : 1.8f) * (0.3f + 0.7f * o.p / 100f) + dp(1));
                android.graphics.Path pa = new android.graphics.Path(); pa.moveTo(W / 2, ry + dp(20)); pa.cubicTo(W / 2, (ry + oy) / 2, ox, (ry + oy) / 2, ox, oy - dp(20));
                android.graphics.Path pb = new android.graphics.Path(); pb.moveTo(ox, oy + dp(20)); pb.cubicTo(ox, (oy + gy) / 2, W / 2, (oy + gy) / 2, W / 2, gy - dp(20));
                android.graphics.PathMeasure pm = new android.graphics.PathMeasure(pa, false); android.graphics.Path seg = new android.graphics.Path(); pm.getSegment(0, pm.getLength() * Math.min(1f, anim * 2), seg, true); cv.drawPath(seg, line);
                pm = new android.graphics.PathMeasure(pb, false); seg = new android.graphics.Path(); pm.getSegment(0, pm.getLength() * Math.max(0f, anim * 2 - 1), seg, true); cv.drawPath(seg, line);
            }
            if (n >= 2) { android.graphics.Paint d = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); d.setColor(Color.parseColor("#F0607A")); d.setStyle(android.graphics.Paint.Style.STROKE); d.setStrokeWidth(dp(1.6f)); d.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(5), dp(4)}, 0)); d.setAlpha((int) (255 * anim));
                cv.drawLine(W / (n + 1), oy + dp(26), W * n / (n + 1), oy + dp(26), d); }
            node(cv, W / 2, ry, goal, "100 %", false);
            for (int i = 0; i < n; i++) { Opt o = L.get(i); node(cv, W * (i + 1) / (n + 1), oy, o.name, o.p + " %", i == best); }
            Opt b = L.get(best); node(cv, W / 2, gy, "Ergebnis", String.format(Locale.GERMANY, "EW %+.1f", b.ev()), true);
        }
    }
    private View buildStrat() {
        SharedPreferences sp = c.getSharedPreferences(Notif.PREF, 0);
        java.util.List<Opt> L = loadOpts(); String[] goal = {sp.getString("stratgoal", "Startup gründen")};
        LinearLayout col = new LinearLayout(c); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout p = panel("IMPLIKATIONS-KARTE");
        EditText g = field("Entscheidung / Ziel", false); g.setText(goal[0]); p.addView(g, lp(-1, -2, 10));
        MapView mv = new MapView(L, goal[0]); p.addView(mv, lp(-1, dp(300), 10));
        LinearLayout ev = panel("AUSWERTUNG"); TextView evBig = tv("", 34, FG, false); evBig.setShadowLayer(dp(8), 0, 0, Color.parseColor("#667FD4FF")); TextView evSub = tv("", 14, MUTED, false);
        ev.addView(tv("Erwartungswert der besten Option", 15, FG, false), lp(-1, -2, 6)); ev.addView(evBig); ev.addView(evSub);
        Runnable recalc = () -> {
            mv.goal = goal[0]; mv.invalidate();
            int best = 0; for (int i = 1; i < L.size(); i++) if (L.get(i).ev() > L.get(best).ev()) best = i;
            Opt b = L.get(best); evBig.setText(String.format(Locale.GERMANY, "%+.1f", b.ev()));
            /* größter Hebel: welche Größe der besten Option verändert den EW am meisten (+10 %) */
            double dp_ = (b.gain + b.loss) * 0.10, dg = b.p / 100.0 * b.gain * 0.10, dl = (1 - b.p / 100.0) * b.loss * 0.10;
            String lever = dp_ >= dg && dp_ >= dl ? "Wahrscheinlichkeit erhöhen" : dg >= dl ? "Gewinn vergrößern" : "Verlust begrenzen";
            evSub.setText("Beste Option: " + b.name + " · Größter Hebel: " + lever);
            saveOpts(L, goal[0]);
        };
        g.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence a, int b, int x, int d) {} public void onTextChanged(CharSequence a, int b, int x, int d) {} public void afterTextChanged(android.text.Editable e) { goal[0] = e.toString(); recalc.run(); } });
        LinearLayout edits = new LinearLayout(c); edits.setOrientation(LinearLayout.VERTICAL);
        Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            edits.removeAllViews();
            for (int i = 0; i < L.size(); i++) {
                Opt o = L.get(i); LinearLayout op = panel(null);
                EditText nm = field("Option", false); nm.setText(o.name); op.addView(nm);
                nm.addTextChangedListener(new android.text.TextWatcher() { public void beforeTextChanged(CharSequence a, int b, int x, int d) {} public void onTextChanged(CharSequence a, int b, int x, int d) {} public void afterTextChanged(android.text.Editable e) { o.name = e.toString(); recalc.run(); } });
                String[][] sl = {{"Erfolgswahrscheinlichkeit", "p", "100"}, {"Gewinn bei Erfolg", "g", "200"}, {"Verlust bei Misserfolg", "l", "200"}};
                for (String[] q : sl) {
                    TextView lab = tv("", 13, MUTED, false); op.addView(lab, lp(-1, -2, 10));
                    android.widget.SeekBar sb = new android.widget.SeekBar(c); sb.setMax(Integer.parseInt(q[2]));
                    sb.setProgressTintList(android.content.res.ColorStateList.valueOf(ACC)); sb.setThumbTintList(android.content.res.ColorStateList.valueOf(ACC));
                    int val = "p".equals(q[1]) ? o.p : "g".equals(q[1]) ? o.gain : o.loss; sb.setProgress(val);
                    lab.setText(q[0] + ": " + val + ("p".equals(q[1]) ? " %" : ""));
                    sb.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
                        public void onProgressChanged(android.widget.SeekBar s, int v, boolean u) { if ("p".equals(q[1])) o.p = v; else if ("g".equals(q[1])) o.gain = v; else o.loss = v; lab.setText(q[0] + ": " + v + ("p".equals(q[1]) ? " %" : "")); recalc.run(); }
                        public void onStartTrackingTouch(android.widget.SeekBar s) {} public void onStopTrackingTouch(android.widget.SeekBar s) {} });
                    op.addView(sb, lp(-1, -2, 2));
                }
                if (L.size() > 2) { TextView del = chip("Option entfernen", false); int idx = i; del.setOnClickListener(v -> { L.remove(idx); rebuild[0].run(); mv.L = L; recalc.run(); }); op.addView(del, lp(-2, -2, 10)); }
                edits.addView(op, lp(-1, -2, 10));
            }
        };
        rebuild[0].run();
        LinearLayout btns = row(); TextView add = chip("+ Option", true), askAi = chip("✦ Ist das zu optimistisch?", false);
        btns.addView(add, wrapR(8)); btns.addView(askAi, wrapR(0));
        add.setOnClickListener(v -> { if (L.size() >= 4) return; L.add(new Opt("Neue Option", 50, 50, 20)); rebuild[0].run(); mv.L = L; recalc.run(); });
        TextView aiAns = tv("", 14, FG, false); aiAns.setLineSpacing(0, 1.2f);
        askAi.setOnClickListener(v -> {
            StringBuilder b = new StringBuilder("Meine Implikations-Karte: Ziel „" + goal[0] + "“. Optionen: ");
            for (Opt o : L) b.append(o.name).append(" (p=").append(o.p).append("%, Gewinn ").append(o.gain).append(", Verlust ").append(o.loss).append(String.format(Locale.GERMANY, ", EW %+.1f", o.ev())).append("); ");
            b.append("Ist die Karte zu optimistisch? Was übersehe ich, und was ist der größte Hebel?");
            aiAns.setText("…");
            if (engine == null || !engine.ready()) { aiAns.setText("Die KI startet noch – gleich nochmal tippen."); return; }
            String id = "s" + System.currentTimeMillis();
            waiting.put(id, new Answer() { public void partial(String t) { aiAns.post(() -> aiAns.setText(clean(t))); } public void done(String t) { aiAns.post(() -> aiAns.setText(clean(t))); } });
            engine.ask(id, b.toString(), "strategie");
        });
        col.addView(p); col.addView(ev, lp(-1, -2, 12)); col.addView(btns, lp(-1, -2, 12)); col.addView(aiAns, lp(-1, -2, 10)); col.addView(edits, lp(-1, -2, 6));
        recalc.run();
        return scroll(col);
    }

    /* ===== Logik: Wahrheitstafel & Argumentprüfer (läuft komplett auf dem Handy) ===== */
    static class LP { final String s; int i = 0; LP(String s) { this.s = s.replaceAll("\\s+", ""); }
        interface F { boolean ev(java.util.Map<Character, Boolean> v); }
        java.util.Set<Character> vars = new java.util.TreeSet<>();
        F parse() { F f = iff(); if (i < s.length()) throw new RuntimeException("Unerwartet: " + s.charAt(i)); return f; }
        boolean eat(String... ops) { for (String o : ops) if (s.startsWith(o, i)) { i += o.length(); return true; } return false; }
        F iff() { F a = imp(); while (eat("↔", "<->", "<=>")) { F l = a, r = imp(); a = v -> l.ev(v) == r.ev(v); } return a; }
        F imp() { F a = or(); if (eat("→", "->", "=>")) { F l = a, r = imp(); return v -> !l.ev(v) || r.ev(v); } return a; }
        F or() { F a = and(); while (eat("∨", "v", "|", "||")) { F l = a, r = and(); a = v -> l.ev(v) || r.ev(v); } return a; }
        F and() { F a = not(); while (eat("∧", "&", "&&", "^")) { F l = a, r = not(); a = v -> l.ev(v) && r.ev(v); } return a; }
        F not() { if (eat("¬", "~", "!", "-")) { F x = not(); return v -> !x.ev(v); } return atom(); }
        F atom() {
            if (eat("(")) { F f = iff(); if (!eat(")")) throw new RuntimeException("Klammer fehlt"); return f; }
            if (eat("⊤", "1", "T")) return v -> true; if (eat("⊥", "0", "F")) return v -> false;
            if (i < s.length() && Character.isLetter(s.charAt(i)) && s.charAt(i) != 'v') { char ch = Character.toLowerCase(s.charAt(i++)); vars.add(ch); return v -> v.get(ch); }
            throw new RuntimeException(i < s.length() ? "Unerwartet: " + s.charAt(i) : "Ausdruck unvollständig");
        }
    }
    private View buildLogik() {
        LinearLayout col = new LinearLayout(c); col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout p = panel("WAHRHEITSTAFEL & ARGUMENTE");
        p.addView(tv("Formel, z. B. (p → q) ∧ p → q – oder ein Argument: p → q ; p ⊢ q", 13, MUTED, false), lp(-1, -2, 8));
        EditText f = field("(p → q) ∧ p → q", false); f.setText(c.getSharedPreferences(Notif.PREF, 0).getString("logf", "(p → q) ∧ p → q"));
        f.setTextSize(18); p.addView(f, lp(-1, -2, 10));
        GridLayout keys = new GridLayout(c); keys.setColumnCount(6);
        String[] K = {"¬", "∧", "∨", "→", "↔", "⊢", "p", "q", "r", "(", ")", ";"};
        int kw = (c.getResources().getDisplayMetrics().widthPixels - dp(36) - dp(32) - dp(30)) / 6;
        for (String k : K) { TextView b = chip(k, false); b.setGravity(Gravity.CENTER); b.setTextSize(17); GridLayout.LayoutParams gp = new GridLayout.LayoutParams(); gp.width = kw; gp.setMargins(dp(2), dp(3), dp(2), dp(3));
            b.setOnClickListener(v -> { int st = Math.max(0, f.getSelectionStart()); f.getText().insert(st, " ".equals(k) ? k : (k.length() == 1 && "¬()pqr".contains(k) ? k : " " + k + " ")); }); keys.addView(b, gp); }
        p.addView(keys, lp(-1, -2, 8));
        TextView go = bigBtn("Prüfen"); p.addView(go, lp(-1, -2, 12));
        LinearLayout res = panel("ERGEBNIS"); TextView verdict = tv("", 20, FG, true); TextView why = tv("", 13, MUTED, false);
        res.addView(verdict, lp(-1, -2, 6)); res.addView(why, lp(-1, -2, 2));
        GridLayout table = new GridLayout(c); res.addView(table, lp(-1, -2, 12));
        TextView ai = chip("✦ Erklär mir das", false); res.addView(ai, lp(-2, -2, 12));
        TextView aiAns = tv("", 14, FG, false); aiAns.setLineSpacing(0, 1.2f); res.addView(aiAns, lp(-1, -2, 8));
        res.setVisibility(View.GONE);
        Runnable run = () -> {
            String src = f.getText().toString().trim(); if (src.isEmpty()) return; hideKb(f); c.getSharedPreferences(Notif.PREF, 0).edit().putString("logf", src).apply();
            res.setVisibility(View.VISIBLE); table.removeAllViews(); aiAns.setText("");
            try {
                boolean arg = src.contains("⊢") || src.contains("|-");
                String[] parts = src.split("⊢|\\|-"); java.util.List<LP.F> prem = new java.util.ArrayList<>(); LP.F concl; java.util.Set<Character> vars = new java.util.TreeSet<>();
                java.util.List<String> heads = new java.util.ArrayList<>();
                if (arg) { for (String ps : parts[0].split(";")) { if (ps.trim().isEmpty()) continue; LP lp1 = new LP(ps); prem.add(lp1.parse()); vars.addAll(lp1.vars); heads.add(ps.trim()); } LP lc = new LP(parts.length > 1 ? parts[1] : ""); concl = lc.parse(); vars.addAll(lc.vars); heads.add(parts[1].trim()); }
                else { LP l = new LP(src); concl = l.parse(); vars.addAll(l.vars); heads.add(src); }
                java.util.List<Character> V = new java.util.ArrayList<>(vars); if (V.size() > 5) throw new RuntimeException("Höchstens 5 Variablen");
                int cols = V.size() + heads.size(); table.setColumnCount(cols);
                for (Character ch : V) cell(table, String.valueOf(ch), ACC, true);
                for (String h : heads) cell(table, h.length() > 12 ? h.substring(0, 11) + "…" : h, ACC, true);
                int rows = 1 << V.size(), trues = 0; boolean valid = true; String counter = null;
                for (int r = 0; r < rows; r++) {
                    java.util.Map<Character, Boolean> m = new java.util.HashMap<>();
                    for (int k = 0; k < V.size(); k++) m.put(V.get(k), ((r >> (V.size() - 1 - k)) & 1) == 0);
                    for (Character ch : V) cell(table, m.get(ch) ? "W" : "F", FG, false);
                    boolean allP = true; for (LP.F pf : prem) { boolean b = pf.ev(m); allP &= b; cell(table, b ? "W" : "F", b ? FG : MUTED, false); }
                    boolean cv = concl.ev(m); if (cv) trues++;
                    boolean bad = arg && allP && !cv; if (bad) { valid = false; if (counter == null) { StringBuilder sb = new StringBuilder(); for (Character ch : V) sb.append(ch).append("=").append(m.get(ch) ? "W " : "F "); counter = sb.toString().trim(); } }
                    cell(table, cv ? "W" : "F", bad ? Color.parseColor("#F0607A") : (cv ? ACC : MUTED), true);
                }
                if (arg) { verdict.setText(valid ? "✓ Gültig" : "✗ Ungültig"); verdict.setTextColor(valid ? ACC : Color.parseColor("#F0607A")); why.setText(valid ? "In jeder Zeile, in der alle Prämissen wahr sind, ist auch die Konklusion wahr." : "Gegenbeispiel: " + counter + " – Prämissen wahr, Konklusion falsch."); }
                else { boolean taut = trues == rows, contra = trues == 0; verdict.setText(taut ? "✓ Tautologie" : contra ? "✗ Widerspruch" : "◐ Erfüllbar (kontingent)"); verdict.setTextColor(taut ? ACC : contra ? Color.parseColor("#F0607A") : FG); why.setText(trues + " von " + rows + " Belegungen machen die Formel wahr."); }
            } catch (Exception e) { verdict.setText("Formel nicht lesbar"); verdict.setTextColor(Color.parseColor("#F0607A")); why.setText(e.getMessage() == null ? "Prüfe Klammern und Operatoren." : e.getMessage()); }
            res.setAlpha(0f); res.setTranslationY(dp(12)); res.animate().alpha(1f).translationY(0).setDuration(260).start();
        };
        go.setOnClickListener(v -> run.run());
        ai.setOnClickListener(v -> {
            aiAns.setText("…");
            if (engine == null || !engine.ready()) { aiAns.setText("Die KI startet noch – gleich nochmal tippen."); return; }
            String id = "l" + System.currentTimeMillis();
            waiting.put(id, new Answer() { public void partial(String t) { aiAns.post(() -> aiAns.setText(clean(t))); } public void done(String t) { aiAns.post(() -> aiAns.setText(clean(t))); } });
            engine.ask(id, "Erkläre kurz, warum gilt: " + f.getText() + " → " + verdict.getText() + ". " + why.getText(), "logik");
        });
        col.addView(p); col.addView(res, lp(-1, -2, 12));
        return scroll(col);
    }
    private void cell(GridLayout g, String s, int col, boolean bold) { TextView t = tv(s, 13, col, bold); t.setPadding(dp(8), dp(5), dp(8), dp(5)); t.setGravity(Gravity.CENTER); t.setBackground(box(Color.TRANSPARENT, Color.parseColor("#334D78A8"))); g.addView(t); }

    View buildStart() {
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
        col.setPadding(dp(18), dp(4), dp(18), dp(90));
        sv.addView(col);

        /* Jetzt / Als nächstes – live mit Fortschritt */
        live = new LinearLayout(c); live.setOrientation(LinearLayout.VERTICAL); live.setPadding(dp(14), dp(12), dp(14), dp(12));
        live.setBackground(cut(Color.parseColor("#4D102540"), 0, 14));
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
            ec.setBackground(cut(Color.parseColor("#33F0607A"), 0, 12));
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
