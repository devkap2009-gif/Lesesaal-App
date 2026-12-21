package de.lesesaal.app;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Schwebende Lumen-Blase über allen Apps; antippen öffnet ein kleines Chatfenster. */
public class Bubble extends Service {
    static final String CH = "lumen_bubble";
    private WindowManager wm;
    private View bubble, panel;
    private WindowManager.LayoutParams bp, pp;
    private WebView web;
    private boolean ready = false;
    private View handle, dash;
    private WebView dweb, eng;
    private boolean engReady = false;
    private boolean dready = false;

    static boolean allowed(Context c) { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c); }

    @Override public IBinder onBind(Intent i) { return null; }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private int type() { return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        inst = this;
        if (intent != null && "stop".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        foreground();
        if (!allowed(this)) return START_STICKY;
        if (intent != null && "dash".equals(intent.getAction())) { if (handle == null) showHandle(); }
        else if (intent != null && "bubble".equals(intent.getAction())) { if (bubble == null) showBubble(); if (panel == null || panel.getParent() == null) togglePanel(); }
        else if (bubble == null) showBubble();
        return START_STICKY;
    }

    private void foreground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(new NotificationChannel(CH, "Lumen-Blase", NotificationManager.IMPORTANCE_MIN));
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, Bubble.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        Notification n = b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Lumen läuft über anderen Apps")
                .setContentText("Blase antippen oder oben am Strich nach unten wischen.")
                .addAction(new Notification.Action.Builder(null, "Beenden", stop).build()).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(42, n);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void showBubble() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        FrameLayout f = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Holo.c("#0B0B10"));
        bg.setStroke(dp(2), Holo.c("#7FD4FF"));
        f.setBackground(bg);
        f.setElevation(dp(8));
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.mipmap.ic_launcher);
        f.addView(ic, new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER));
        bubble = f;
        bp = new WindowManager.LayoutParams(dp(58), dp(58), type(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.TOP | Gravity.START;
        bp.x = getResources().getDisplayMetrics().widthPixels - dp(70);
        bp.y = dp(220);
        f.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy; float tx, ty; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN: sx = bp.x; sy = bp.y; tx = e.getRawX(); ty = e.getRawY(); moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        int dx = (int) (e.getRawX() - tx), dy = (int) (e.getRawY() - ty);
                        if (Math.abs(dx) > dp(6) || Math.abs(dy) > dp(6)) moved = true;
                        bp.x = sx + dx; bp.y = sy + dy; wm.updateViewLayout(bubble, bp); return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) togglePanel();
                        else { /* an den Rand schnappen */ int w = getResources().getDisplayMetrics().widthPixels; bp.x = bp.x + dp(29) < w / 2 ? dp(6) : w - dp(64); wm.updateViewLayout(bubble, bp); }
                        return true;
                }
                return false;
            }
        });
        wm.addView(bubble, bp);
    }

    private int statusBar() { int id = getResources().getIdentifier("status_bar_height", "dimen", "android"); return id > 0 ? getResources().getDimensionPixelSize(id) : dp(24); }

    /* Kleiner Strich oben: nach unten wischen öffnet das Dashboard */
    @SuppressLint("ClickableViewAccessibility")
    static Bubble inst; private GradientDrawable handlePill;
    /** Stil hat sich geändert → Wisch-Griff und offenes Dashboard neu einfärben. */
    static void restyle() {
        Bubble b = inst; if (b == null) return;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
            Holo.load(b);
            if (b.handlePill != null) { b.handlePill.setColor(Holo.c("#907FD4FF")); if (b.handle != null) b.handle.invalidate(); }
        });
    }
    private void showHandle() {
        if (wm == null) wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        FrameLayout f = new FrameLayout(this);
        View pill = new View(this);
        Holo.load(this);
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(3)); g.setColor(Holo.c("#907FD4FF"));
        pill.setBackground(g); handlePill = g;
        f.addView(pill, new FrameLayout.LayoutParams(dp(64), dp(5), Gravity.CENTER));
        handle = f;
        WindowManager.LayoutParams hp = new WindowManager.LayoutParams(dp(150), dp(30), type(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT);
        hp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        hp.y = statusBar() + dp(2);
        f.setOnTouchListener(new View.OnTouchListener() {
            float ty;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { ty = e.getRawY(); return true; }
                if (e.getAction() == MotionEvent.ACTION_UP) { float dy = e.getRawY() - ty; if (dy > dp(30) || Math.abs(dy) < dp(8)) openDash(); return true; }
                return true;
            }
        });
        wm.addView(handle, hp);
        startEngine();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void buildDash() {
        Holo.load(this);
        FrameLayout root = new FrameLayout(this) {
            @Override public boolean dispatchKeyEvent(android.view.KeyEvent ev) {
                if (ev.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK && ev.getAction() == android.view.KeyEvent.ACTION_UP) { closeDash(); return true; }
                return super.dispatchKeyEvent(ev);
            }
        };
        boolean s31 = Build.VERSION.SDK_INT >= 31;
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Holo.c(s31 ? "#B3040A15" : "#E6040A15"), Holo.c(s31 ? "#C7040A15" : "#EB040A15"), Holo.c(s31 ? "#D9040A15" : "#F2040A15")});
        root.setBackground(bg);
        Dash.TOP = statusBar(); Dash.BOTTOM = dp(36);
        View content = new Dash(this, this::closeDash).build();
        FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(-1, -1);
        root.addView(content, wl);
        TextView x = btn("✕", v -> closeDash());
        FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(dp(44), dp(40), Gravity.TOP | Gravity.END);
        xl.topMargin = statusBar() + dp(6); xl.rightMargin = dp(6);
        root.addView(x, xl);
        FrameLayout grip = new FrameLayout(this);
        View pill = new View(this);
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(3)); g.setColor(Holo.c("#B07FD4FF"));
        pill.setBackground(g);
        grip.addView(pill, new FrameLayout.LayoutParams(dp(80), dp(5), Gravity.CENTER));
        grip.setOnTouchListener(new View.OnTouchListener() {
            float ty;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) { ty = e.getRawY(); return true; }
                if (e.getAction() == MotionEvent.ACTION_MOVE) { float dy = Math.min(0, e.getRawY() - ty); dash.setTranslationY(dy); return true; }
                if (e.getAction() == MotionEvent.ACTION_UP) { if (ty - e.getRawY() > dp(40) || Math.abs(e.getRawY() - ty) < dp(8)) closeDash(); else dash.animate().translationY(0).setDuration(150).start(); return true; }
                return true;
            }
        });
        root.addView(grip, new FrameLayout.LayoutParams(-1, dp(36), Gravity.BOTTOM));
        dash = root;
    }

    /* unsichtbare Lumen-Instanz: beantwortet Fragen direkt im Dashboard (über deinen Claude-Login) */
    @SuppressLint("SetJavaScriptEnabled")
    private void startEngine() {
        if (eng != null) return;
        eng = new WebView(this);
        WebSettings s = eng.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(eng, true);
        eng.addJavascriptInterface(new MiniBridge(true, true), "LesesaalAndroid");
        eng.setWebChromeClient(new WebChromeClient());
        eng.setWebViewClient(new WebViewClient());
        eng.loadUrl(getString(R.string.start_url));
        WindowManager.LayoutParams ep = new WindowManager.LayoutParams(1, 1, type(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
        ep.gravity = Gravity.TOP | Gravity.START; ep.alpha = 0f;
        try { wm.addView(eng, ep); } catch (Exception ignored) {}
        Dash.engine = new Dash.Engine() {
            public boolean ready() { return engReady; }
            public void ask(String id, String q, String mode) {
                String msg = "{lumenAsk:{id:" + org.json.JSONObject.quote(id) + ",q:" + org.json.JSONObject.quote(q) + ",mode:" + org.json.JSONObject.quote(mode) + "}}";
                eng.post(() -> eng.evaluateJavascript("(function(){var f=document.querySelector('iframe');if(f&&f.contentWindow)f.contentWindow.postMessage(" + msg + ",'*')})()", null));
            }
        };
    }

    private WindowManager.LayoutParams dashParams() {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, type(),
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.TOP;
        p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        /* echtes Glas: Hintergrund-App unscharf (Android 12+, wenn das Handy es kann) */

        p.dimAmount = 0f;
        if (Build.VERSION.SDK_INT >= 31) { p.flags |= WindowManager.LayoutParams.FLAG_BLUR_BEHIND; p.setBlurBehindRadius(dp(36)); }
        return p;
    }

    private void openDash() {
        if (dash != null && dash.getParent() != null) return;
        buildDash();
        /* Hologramm-Projektion: Lichtlinie → klappt auf → Blitz */
        if (Holo.violet) { /* klassisch: weich von oben einblenden */
            dash.setTranslationY(-dp(60)); dash.setAlpha(0f); wm.addView(dash, dashParams());
            dash.animate().translationY(0).alpha(1f).setDuration(320).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
            if (handle != null) handle.setVisibility(View.GONE); return;
        }
        dash.setPivotY(0); dash.setPivotX(getResources().getDisplayMetrics().widthPixels / 2f);
        dash.setScaleY(.006f); dash.setScaleX(.15f); dash.setAlpha(0f);
        wm.addView(dash, dashParams());
        dash.animate().scaleX(1f).alpha(1f).setDuration(150).setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(() -> {
            dash.animate().scaleY(1f).setDuration(340).setInterpolator(new android.view.animation.OvershootInterpolator(.6f)).start();
            if (dash instanceof FrameLayout) Holo.flash((FrameLayout) dash, .55f);
        }).start();
        if (handle != null) handle.setVisibility(View.GONE);
    }

    private void closeDash() {
        if (dash == null || dash.getParent() == null) return;
        if (Holo.violet) { dash.animate().translationY(-dp(60)).alpha(0f).setDuration(220).withEndAction(() -> { try { wm.removeView(dash); } catch (Exception ignored) {} dash.setTranslationY(0); dash.setAlpha(1f); if (handle != null) handle.setVisibility(View.VISIBLE); }).start(); return; }
        if (dash instanceof FrameLayout) Holo.flash((FrameLayout) dash, .35f);
        dash.setPivotY(0);
        dash.animate().scaleY(.006f).setDuration(180).setInterpolator(new android.view.animation.AccelerateInterpolator(1.5f)).withEndAction(() ->
            dash.animate().scaleX(0f).alpha(0f).setDuration(110).withEndAction(() -> { try { wm.removeView(dash); } catch (Exception ignored) {} dash.setScaleX(1f); dash.setScaleY(1f); dash.setAlpha(1f); if (handle != null) handle.setVisibility(View.VISIBLE); }).start()).start();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void buildPanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Holo.c("#000000"));
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), Holo.c("#4D78A8"));
        box.setBackground(bg);
        box.setClipToOutline(true);
        box.setElevation(dp(12));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(6), dp(6), dp(6));
        TextView t = new TextView(this);
        t.setText("Lumen");
        t.setTextColor(Holo.c("#7FD4FF"));
        t.setTextSize(15);
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(btn("⤢", v -> { startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("route", "tutor")); togglePanel(); }));
        bar.addView(btn("—", v -> togglePanel()));
        bar.addView(btn("✕", v -> stopSelf()));
        box.addView(bar, new LinearLayout.LayoutParams(-1, dp(44)));
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.addJavascriptInterface(new MiniBridge(false), "LesesaalAndroid");
        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) {
                if (url != null && url.contains("claude.ai")) v.evaluateJavascript(MainActivity.FULLSCREEN_JS, null);
            }
        });
        web.loadUrl(getString(R.string.start_url));
        box.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        panel = box;
        int w = getResources().getDisplayMetrics().widthPixels, h = getResources().getDisplayMetrics().heightPixels;
        pp = new WindowManager.LayoutParams(Math.min(w - dp(20), dp(460)), (int) (h * 0.62), type(),
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS, PixelFormat.TRANSLUCENT);
        pp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        pp.y = dp(70);
        pp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
    }

    private TextView btn(String s, View.OnClickListener l) {
        TextView b = new TextView(this);
        b.setText(s);
        b.setTextColor(Holo.c("#EDEDED"));
        b.setTextSize(17);
        b.setGravity(Gravity.CENTER);
        b.setOnClickListener(l);
        b.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(36)));
        return b;
    }

    private void togglePanel() {
        if (panel == null) buildPanel();
        if (panel.getParent() == null) wm.addView(panel, pp);
        else wm.removeView(panel);
    }

    /** Teil der Brücke für das Mini-Fenster: Lumen meldet sich fertig → Chat öffnen, kompaktes Layout */
    private class MiniBridge {
        final boolean d, e;
        MiniBridge(boolean d) { this(d, false); }
        MiniBridge(boolean d, boolean e) { this.d = d; this.e = e; }
        @JavascriptInterface public boolean isEngine() { return e; }
        @JavascriptInterface public void dashPartial(String id, String t) { new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> Dash.onPartial(id, t)); }
        @JavascriptInterface public void dashDone(String id, String t) { new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> Dash.onDone(id, t)); }
        @JavascriptInterface public void syncDash(String json) { Dash.save(getApplicationContext(), json); }
        @JavascriptInterface public void appReady() {
            if (e) { engReady = true; return; }
            if (d) {
                if (dready) return; dready = true;
                dweb.post(() -> dweb.evaluateJavascript("(function(){var f=document.querySelector('iframe');if(f&&f.contentWindow)f.contentWindow.postMessage({lumenDash:1},'*')})()", null));
                return;
            }
            if (ready) return; ready = true;
            web.post(() -> web.evaluateJavascript("(function(){var f=document.querySelector('iframe');if(f&&f.contentWindow){f.contentWindow.postMessage({lumenMini:1},'*');f.contentWindow.postMessage({lumenRoute:'tutor'},'*')}})()", null));
        }
        @JavascriptInterface public void setCanBack(boolean b) {}
        @JavascriptInterface public void haptic() { WebView w = d ? dweb : web; if (w != null) w.post(() -> w.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)); }
        @JavascriptInterface public void exitApp() { if (e) return; if (d && dweb != null) dweb.post(Bubble.this::closeDash); else if (web != null) web.post(Bubble.this::togglePanel); }
        @JavascriptInterface public void scheduleNotifications(String json) { Notif.save(getApplicationContext(), json == null ? "[]" : json); }
        @JavascriptInterface public void notifyNow(String title, String text, String kind) { }
        @JavascriptInterface public String takeActions() { return "[]"; }
        @JavascriptInterface public boolean isMini() { return true; }
    }

    @Override
    public void onDestroy() {
        if (inst == this) inst = null;
        try { if (panel != null && panel.getParent() != null) wm.removeView(panel); } catch (Exception ignored) {}
        try { if (bubble != null) wm.removeView(bubble); } catch (Exception ignored) {}
        try { if (dash != null && dash.getParent() != null) wm.removeView(dash); } catch (Exception ignored) {}
        try { if (handle != null) wm.removeView(handle); } catch (Exception ignored) {}
        if (web != null) web.destroy();
        if (dweb != null) dweb.destroy();
        try { if (eng != null) { wm.removeView(eng); eng.destroy(); } } catch (Exception ignored) {}
        Dash.engine = null;
        super.onDestroy();
    }
}
