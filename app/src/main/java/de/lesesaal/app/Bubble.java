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

    static boolean allowed(Context c) { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c); }

    @Override public IBinder onBind(Intent i) { return null; }

    private int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private int type() { return Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "stop".equals(intent.getAction())) { stopSelf(); return START_NOT_STICKY; }
        foreground();
        if (bubble == null && allowed(this)) showBubble();
        return START_STICKY;
    }

    private void foreground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(new NotificationChannel(CH, "Lumen-Blase", NotificationManager.IMPORTANCE_MIN));
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, Bubble.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        Notification n = b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Lumen-Blase aktiv")
                .setContentText("Tippe auf die Blase, um mit deinem AI Assistenten zu schreiben.")
                .addAction(new Notification.Action.Builder(null, "Blase beenden", stop).build()).setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(42, n);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void showBubble() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        FrameLayout f = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(Color.parseColor("#0B0B10"));
        bg.setStroke(dp(2), Color.parseColor("#A07FF5"));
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

    @SuppressLint("SetJavaScriptEnabled")
    private void buildPanel() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#000000"));
        bg.setCornerRadius(dp(20));
        bg.setStroke(dp(1), Color.parseColor("#3A2E66"));
        box.setBackground(bg);
        box.setClipToOutline(true);
        box.setElevation(dp(12));
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(6), dp(6), dp(6));
        TextView t = new TextView(this);
        t.setText("Lumen");
        t.setTextColor(Color.parseColor("#C1B1F8"));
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
        web.addJavascriptInterface(new MiniBridge(), "LesesaalAndroid");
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
        b.setTextColor(Color.parseColor("#EDEDED"));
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
        @JavascriptInterface public void appReady() {
            if (ready) return; ready = true;
            web.post(() -> web.evaluateJavascript("(function(){var f=document.querySelector('iframe');if(f&&f.contentWindow){f.contentWindow.postMessage({lumenMini:1},'*');f.contentWindow.postMessage({lumenRoute:'tutor'},'*')}})()", null));
        }
        @JavascriptInterface public void setCanBack(boolean b) {}
        @JavascriptInterface public void haptic() { web.post(() -> web.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP)); }
        @JavascriptInterface public void exitApp() { web.post(Bubble.this::togglePanel); }
        @JavascriptInterface public void scheduleNotifications(String json) { Notif.save(getApplicationContext(), json == null ? "[]" : json); }
        @JavascriptInterface public void notifyNow(String title, String text, String kind) { }
        @JavascriptInterface public String takeActions() { return "[]"; }
        @JavascriptInterface public boolean isMini() { return true; }
    }

    @Override
    public void onDestroy() {
        try { if (panel != null && panel.getParent() != null) wm.removeView(panel); } catch (Exception ignored) {}
        try { if (bubble != null) wm.removeView(bubble); } catch (Exception ignored) {}
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
