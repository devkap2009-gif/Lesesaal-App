package de.lesesaal.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.app.PendingIntent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Message;
import android.provider.MediaStore;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.ArrayList;
import java.util.Locale;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.view.HapticFeedbackConstants;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    /** Lumen im Vollbild: das Artefakt-Fenster überdeckt die claude.ai-Leiste. */
    static final String FULLSCREEN_JS = "(function(){if(window.__lumenFS)return;window.__lumenFS=1;var st=document.createElement('style');st.textContent='html,body{background:'+(window.__lumenBg||'#000')+'!important;overflow:hidden!important}';var P=['position','fixed'],S=function(e,k,v){e.style.setProperty(k,v,'important')};function fix(){if(!/\\/artifact\\//.test(location.pathname))return;var best=null,area=0;document.querySelectorAll('iframe').forEach(function(f){var r=f.getBoundingClientRect(),a=r.width*r.height;if(a>area){area=a;best=f}});if(!best||area<40000)return;var vis=function(d){if(!d||best.contains(d)||d.contains(best))return false;var cs=getComputedStyle(d);if(cs.display==='none'||cs.visibility==='hidden'||+cs.opacity===0)return false;var r=d.getBoundingClientRect();return r.width>40&&r.height>40};var dlg=[].some.call(document.querySelectorAll('[role=dialog],[role=alertdialog],[aria-modal=true],[data-radix-popper-content-wrapper],[data-state=open][role],dialog[open]'),vis)||[].some.call(document.body.children,function(c){if(c.tagName==='SCRIPT'||c.tagName==='STYLE'||c.contains(best)||!vis(c))return false;var cs=getComputedStyle(c),r=c.getBoundingClientRect();return(cs.position==='fixed'||cs.position==='absolute')&&r.width*r.height>15000&&(+cs.zIndex||0)>=10&&!!c.querySelector('button,a,input')});if(dlg){S(best,'z-index','0');S(best,'visibility','hidden');return}S(best,'visibility','visible');if(!st.isConnected)(document.head||document.documentElement).appendChild(st);var p=best.parentElement;while(p&&p!==document.documentElement){S(p,'transform','none');S(p,'filter','none');S(p,'contain','none');S(p,'will-change','auto');S(p,'backdrop-filter','none');p=p.parentElement}S(best,'position','fixed');S(best,'top','0');S(best,'left','0');S(best,'right','0');S(best,'bottom','0');S(best,'width','100vw');S(best,'height','100%');S(best,'max-width','none');S(best,'max-height','none');S(best,'margin','0');S(best,'border','0');S(best,'border-radius','0');S(best,'z-index','2147483646');S(best,'background',window.__lumenBg||'#000')}new MutationObserver(fix).observe(document.documentElement,{subtree:true,childList:true,attributes:true,attributeFilter:['style','class']});setInterval(fix,1200);fix()})();";

    private static final String START = "https://claude.ai/artifact/VbXGUpKKowM9LNwWgq1nKC";
    private static final int FILE_REQ = 41;
    private static final int VOICE_REQ = 42;
    private volatile String voiceState = "idle";
    private volatile String voiceText = "";
    private TextToSpeech tts;
    private volatile boolean ttsReady = false;
    private volatile boolean ttsBusy = false;
    private WebView web;
    private Button loginBtn;
    private boolean inLogin = false;
    private View splash;
    private volatile boolean appReady = false, canBack = false;
    private volatile String pendingRoute = null;
    private ValueCallback<Uri[]> fileCb;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) {
                tts.setLanguage(Locale.GERMANY);
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override public void onStart(String id) { ttsBusy = true; }
                    @Override public void onDone(String id) { if (!tts.isSpeaking()) ttsBusy = false; }
                    @Override public void onError(String id) { ttsBusy = false; }
                });
                ttsReady = true;
            }
        });
        Window w = getWindow();
        w.setStatusBarColor(Color.parseColor("#000000"));
        w.setNavigationBarColor(Color.parseColor("#000000"));

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#000000"));
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#000000"));
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);

        /* Startbildschirm, bis Lumen geladen ist (claude.ai bleibt unsichtbar) */
        Holo.load(this);
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout sp = new LinearLayout(this);
        sp.setOrientation(LinearLayout.VERTICAL);
        sp.setGravity(Gravity.CENTER);
        sp.setBackgroundColor(Color.parseColor("#040A15"));
        sp.setClickable(true);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        sp.addView(logo, new LinearLayout.LayoutParams((int) (96 * dp), (int) (96 * dp)));
        TextView title = new TextView(this);
        title.setText("LUMEN");
        title.setTextColor(Color.parseColor("#EAF8FF"));
        title.setTextSize(30);
        title.setLetterSpacing(0.42f);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        title.setShadowLayer(18 * dp, 0, 0, Color.parseColor("#7FD4FF"));
        title.setPadding(0, (int) (14 * dp), 0, (int) (22 * dp));
        sp.addView(title, new LinearLayout.LayoutParams(-2, -2));
        ProgressBar pb = new ProgressBar(this);
        if (Build.VERSION.SDK_INT >= 21) pb.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Color.parseColor("#7FD4FF")));
        sp.addView(pb, new LinearLayout.LayoutParams((int) (28 * dp), (int) (28 * dp)));
        TextView tag = new TextView(this);
        tag.setText("DIMENSION LINK");
        tag.setTextColor(Color.parseColor("#7FD4FF"));
        tag.setTextSize(10); tag.setLetterSpacing(0.5f);
        tag.setPadding(0, 0, 0, (int) (18 * dp));
        sp.addView(tag, 2, new LinearLayout.LayoutParams(-2, -2));
        sp.setBackgroundColor(Color.TRANSPARENT);
        FrameLayout spw = new FrameLayout(this);
        spw.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{Color.parseColor("#0A1E3A"), Color.parseColor("#02060E")}));
        spw.setClickable(true);
        spw.addView(new Holo(this, 1.6f), new FrameLayout.LayoutParams(-1, -1));
        spw.addView(sp, new FrameLayout.LayoutParams(-1, -1));
        splash = spw;
        root.addView(spw, new FrameLayout.LayoutParams(-1, -1));
        logo.setAlpha(0f); logo.setScaleY(.05f); logo.animate().alpha(1f).scaleY(1f).setDuration(500).setStartDelay(120).start();
        title.setAlpha(0f); title.animate().alpha(1f).setDuration(400).setStartDelay(380).start();
        spw.post(() -> Holo.scan(spw));
        web.postDelayed(this::hideSplash, 15000);
        readRoute(getIntent());

        loginBtn = new Button(this);
        loginBtn.setText("Login-Link einfügen");
        loginBtn.setAllCaps(false);
        loginBtn.setTextColor(Color.parseColor("#000000"));
        loginBtn.setBackgroundColor(Color.parseColor("#FFFFFF"));
        loginBtn.setVisibility(View.GONE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = (int) (32 * getResources().getDisplayMetrics().density);
        root.addView(loginBtn, lp);
        loginBtn.setOnClickListener(v -> pasteLoginLink());
        setContentView(root);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        web.clearCache(true);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, true);

        web.addJavascriptInterface(new Bridge(), "LesesaalAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return handleUrl(req.getUrl());
            }
            @Override
            public void onPageFinished(WebView view, String url) {
                CookieManager.getInstance().flush();
                updateLoginButton(url);
                if (url != null && url.contains("claude.ai")) view.evaluateJavascript(FULLSCREEN_JS, null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCb != null) fileCb.onReceiveValue(null);
                fileCb = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                String[] types = p.getAcceptTypes();
                String type = "*/*";
                if (types != null && types.length > 0 && types[0] != null && !types[0].isEmpty() && types[0].contains("/")) type = types[0];
                i.setType(type);
                if (p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try { startActivityForResult(Intent.createChooser(i, "Datei wählen"), FILE_REQ); }
                catch (ActivityNotFoundException e) { fileCb = null; return false; }
                return true;
            }
            @Override
            public boolean onCreateWindow(WebView view, boolean dialog, boolean user, Message msg) {
                WebView tmp = new WebView(MainActivity.this);
                tmp.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                        Uri u = r.getUrl();
                        if (!handleUrl(u)) web.loadUrl(u.toString());
                        tmp.destroy();
                        return true;
                    }
                });
                ((WebView.WebViewTransport) msg.obj).setWebView(tmp);
                msg.sendToTarget();
                return true;
            }
        });
        web.setDownloadListener((url, ua, cd, mime, len) -> {
            if (url.startsWith("blob:") || url.startsWith("data:")) {
                String name = URLUtil.guessFileName(url, cd, mime);
                web.evaluateJavascript("(async()=>{try{const b=await (await fetch('" + url + "')).blob();const r=new FileReader();r.onload=()=>LesesaalAndroid.save('" + name.replace("'", "") + "',b.type||'" + mime + "',r.result.split(',')[1]);r.readAsDataURL(b)}catch(e){LesesaalAndroid.fail()}})()", null);
            } else {
                openExternal(Uri.parse(url));
            }
        });

        Uri data = getIntent() != null ? getIntent().getData() : null;
        web.loadUrl(data != null && isInternal(data) ? data.toString() : START);
    }

    private boolean isInternal(Uri u) {
        String h = u.getHost();
        if (h == null) return true;
        return h.equals("claude.ai") || h.endsWith(".claude.ai") || h.endsWith("anthropic.com")
            || h.endsWith("claudeusercontent.com") || h.endsWith("claude.com");
    }

    private boolean handleUrl(Uri u) {
        String scheme = u.getScheme();
        String host = u.getHost() == null ? "" : u.getHost();
        if (host.endsWith("accounts.google.com") || host.endsWith("appleid.apple.com")) {
            runOnUiThread(() -> new android.app.AlertDialog.Builder(MainActivity.this)
                .setTitle("Bitte mit E-Mail anmelden")
                .setMessage("Google und Apple erlauben die Anmeldung in App-Fenstern nicht.\n\n1. Gib auf der Login-Seite deine E-Mail-Adresse ein.\n2. Halte in der E-Mail von Anthropic den Login-Link gedrückt → „Link kopieren“.\n3. Tippe hier unten auf „Login-Link einfügen“.")
                .setPositiveButton("Verstanden", null).show());
            return true;
        }
        if ("http".equals(scheme) || "https".equals(scheme)) {
            if (isInternal(u)) return false;
            openExternal(u);
            return true;
        }
        openExternal(u);
        return true;
    }

    private void openExternal(Uri u) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); }
        catch (Exception e) { Toast.makeText(this, "Keine App zum Öffnen gefunden", Toast.LENGTH_SHORT).show(); }
    }

    private void updateLoginButton(String url) {
        boolean login = url != null && (url.contains("claude.ai/login") || url.contains("claude.ai/magic-link") || url.contains("claude.ai/onboarding"));
        loginBtn.setVisibility(login ? View.VISIBLE : View.GONE);
        if (url != null && !url.contains("/artifact/")) hideSplash();
        if (login) inLogin = true;
        else if (inLogin && url != null && url.contains("claude.ai") && !url.contains("/artifact/")) { inLogin = false; web.loadUrl(START); }
    }

    private void pasteLoginLink() {
        ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = cb != null ? cb.getPrimaryClip() : null;
        String text = clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null ? clip.getItemAt(0).getText().toString().trim() : "";
        if (text.startsWith("https://claude.ai/")) { web.loadUrl(text); }
        else Toast.makeText(this, "Kopiere zuerst den Login-Link aus der E-Mail von Anthropic", Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        Uri d = intent.getData();
        readRoute(intent);
        if (pendingRoute != null && appReady) sendRoute();
        else if (d != null && isInternal(d)) web.loadUrl(d.toString());
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == VOICE_REQ) {
            ArrayList<String> r = (res == RESULT_OK && data != null) ? data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) : null;
            if (r != null && !r.isEmpty()) { voiceText = r.get(0); voiceState = "done"; }
            else { voiceText = ""; voiceState = "cancel"; }
            return;
        }
        if (req != FILE_REQ || fileCb == null) return;
        Uri[] result = null;
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                result = new Uri[n];
                for (int i = 0; i < n; i++) result[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data.getData() != null) result = new Uri[]{data.getData()};
        }
        fileCb.onReceiveValue(result);
        fileCb = null;
    }

    @Override
    public void onBackPressed() {
        String u = web.getUrl();
        if (u != null && u.contains("/artifact/")) {
            /* Zurück innerhalb von Lumen (Dialog schließen, vorherige Seite) – sonst App in den Hintergrund wie eine echte App */
            if (canBack) web.evaluateJavascript("(function(){var f=document.querySelector('iframe');if(f&&f.contentWindow)f.contentWindow.postMessage({lumenBack:1},'*')})()", null);
            else moveTaskToBack(true);
            return;
        }
        if (web.canGoBack()) web.goBack();
        else web.loadUrl(START);
    }

    private void hideSplash() {
        runOnUiThread(() -> {
            if (splash == null || splash.getVisibility() != View.VISIBLE) return;
            splash.animate().alpha(0f).setDuration(260).withEndAction(() -> splash.setVisibility(View.GONE)).start();
        });
    }

    private void showSplash() {
        runOnUiThread(() -> { if (splash == null) return; splash.setAlpha(1f); splash.setVisibility(View.VISIBLE); web.postDelayed(this::hideSplash, 15000); });
    }

    private void readRoute(Intent it) {
        if (it == null) return;
        /* Antwort direkt aus einer Mitteilung */
        android.os.Bundle ri = android.app.RemoteInput.getResultsFromIntent(it);
        if (ri != null && ri.getCharSequence("reply") != null) {
            String txt = ri.getCharSequence("reply").toString();
            Notif.queue(this, "reply", null, txt);
            Notif.queue(this, "ctx", null, it.getStringExtra("ctx"));
            int nid = it.getIntExtra("nid", 0);
            if (nid != 0) ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(nid);
            it.removeExtra("android.remoteinput.resultsData");
        }
        String r = it.getStringExtra("route");
        if (r == null && it.getData() != null && "lumen".equals(it.getData().getScheme())) r = it.getData().getHost();
        if (r != null && r.matches("[a-z]{2,20}")) pendingRoute = r;
    }

    private void sendRoute() {
        String r = pendingRoute; if (r == null) return; pendingRoute = null;
        runOnUiThread(() -> web.evaluateJavascript("(function(){var f=document.querySelector('iframe');if(f&&f.contentWindow)f.contentWindow.postMessage({lumenRoute:'" + r + "'},'*')})()", null));
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    private long pausedAt = 0;

    @Override
    protected void onPause() {
        super.onPause();
        pausedAt = System.currentTimeMillis();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onResume() {
        super.onResume();
        /* Nach >5 Min im Hintergrund neu laden, damit Updates ankommen */
        if (pausedAt > 0 && System.currentTimeMillis() - pausedAt > 5 * 60 * 1000 && !inLogin && fileCb == null) {
            String u = web.getUrl();
            if (u == null || u.contains("/artifact/")) { web.clearCache(true); web.loadUrl(START); }
        }
    }

    private void hardReload() {
        appReady = false; showSplash();
        runOnUiThread(() -> { web.clearCache(true); web.loadUrl(START); });
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }

    private class Bridge {
        @JavascriptInterface
        public void reload() { hardReload(); }

        /* Lumen meldet: fertig geladen → Startbildschirm ausblenden, wartende Route (Shortcut/Benachrichtigung) öffnen */
        @JavascriptInterface
        public void appReady() { appReady = true; hideSplash(); sendRoute(); }

        @JavascriptInterface
        public void setCanBack(boolean b) { canBack = b; }

        @JavascriptInterface
        public void haptic() { runOnUiThread(() -> web.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)); }

        @JavascriptInterface
        public void exitApp() { runOnUiThread(() -> moveTaskToBack(true)); }

        /* Planer: echte Benachrichtigungen planen. json = [{id,at(ms),title,text}] */
        @JavascriptInterface
        public void scheduleNotifications(String json) {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                runOnUiThread(() -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 77));
            }
            Notif.save(getApplicationContext(), json == null ? "[]" : json);
        }

        @JavascriptInterface
        public void notifyNow(String title, String text, String kind) { Notif.show(getApplicationContext(), title, text, kind, ""); }

        @JavascriptInterface
        public String takeActions() { return Notif.take(getApplicationContext()); }

        @JavascriptInterface
        public boolean isMini() { return false; }

        @JavascriptInterface
        public String notifStatus() {
            boolean perm = Build.VERSION.SDK_INT < 33 || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED;
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            boolean batt = pm.isIgnoringBatteryOptimizations(getPackageName());
            boolean on = ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled();
            int n = getSharedPreferences(Notif.PREF, 0).getInt("count", 0);
            return "{\"perm\":" + (perm && on) + ",\"exact\":" + exact + ",\"battery\":" + batt + ",\"overlay\":" + Bubble.allowed(MainActivity.this) + ",\"planned\":" + n + "}";
        }

        @JavascriptInterface
        public void askNotifPermission() {
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 77);
                else {
                    Intent i = new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName());
                    try { startActivity(i); } catch (Exception e) { startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); }
                }
            });
        }

        @JavascriptInterface
        public void askBattery() {
            runOnUiThread(() -> {
                try { startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))); }
                catch (Exception e) { startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
            });
        }

        @JavascriptInterface
        public void testNotif() {
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(ALARM_SERVICE);
            Intent t = new Intent(getApplicationContext(), Notif.class).setAction("de.lesesaal.app.NOTIFY.test").putExtra("t", "🔔 Test von Lumen").putExtra("x", "So sehen deine Erinnerungen aus. Du kannst direkt hier antworten.").putExtra("kind", "pro").putExtra("rid", "");
            PendingIntent p = PendingIntent.getBroadcast(getApplicationContext(), 6999, t, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            am.set(android.app.AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 5000, p);
        }

        @JavascriptInterface
        public void startOverlay() {
            runOnUiThread(() -> {
                if (!Bubble.allowed(MainActivity.this)) {
                    startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                    return;
                }
                Intent s2 = new Intent(MainActivity.this, Bubble.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(s2); else startService(s2);
                moveTaskToBack(true);
            });
        }

        @JavascriptInterface
        public void syncDash(String json) { Dash.save(getApplicationContext(), json); }

        @JavascriptInterface
        public void startDash() {
            runOnUiThread(() -> {
                if (!Bubble.allowed(MainActivity.this)) {
                    startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                    return;
                }
                Intent s2 = new Intent(MainActivity.this, Bubble.class).setAction("dash");
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(s2); else startService(s2);
                moveTaskToBack(true);
            });
        }

        @JavascriptInterface
        public void stopOverlay() { stopService(new Intent(MainActivity.this, Bubble.class)); }

        @JavascriptInterface
        public boolean notificationsAllowed() {
            if (Build.VERSION.SDK_INT >= 33) return checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED;
            return true;
        }

        /* Lädt ein Spotify-Albumcover und gibt es als data:-URL zurück (nur Spotify-Bildserver) */
        @JavascriptInterface
        public String fetchImage(String u) {
            try {
                URL url = new URL(u);
                String h = url.getHost();
                if (!"https".equals(url.getProtocol()) || !(h.equals("i.scdn.co") || h.endsWith(".scdn.co") || h.endsWith(".spotifycdn.com"))) return "";
                HttpURLConnection c = (HttpURLConnection) url.openConnection();
                c.setConnectTimeout(4000); c.setReadTimeout(5000);
                if (c.getResponseCode() != 200) return "";
                String type = c.getContentType(); if (type == null || !type.startsWith("image/")) type = "image/jpeg";
                InputStream in = c.getInputStream(); ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n, tot = 0;
                while ((n = in.read(buf)) > 0) { tot += n; if (tot > 1500000) { in.close(); return ""; } bo.write(buf, 0, n); }
                in.close(); c.disconnect();
                return "data:" + type.split(";")[0] + ";base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }
        @JavascriptInterface
        public void openLogin() { runOnUiThread(() -> { inLogin = true; web.loadUrl("https://claude.ai/login"); }); }
        @JavascriptInterface
        public String voiceCaps() { return "{\"listen\":true,\"speak\":" + ttsReady + "}"; }
        @JavascriptInterface
        public void listen(String lang) {
            voiceText = ""; voiceState = "listening";
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, (lang == null || lang.isEmpty()) ? "de-DE" : lang);
                i.putExtra(RecognizerIntent.EXTRA_PROMPT, "Sprich mit deinem Mentor");
                try { startActivityForResult(i, VOICE_REQ); }
                catch (ActivityNotFoundException e) { voiceState = "unavailable"; }
            });
        }
        @JavascriptInterface
        public String voiceResult() {
            String st = voiceState;
            if (st.equals("done") || st.equals("cancel") || st.equals("unavailable")) { voiceState = "idle"; }
            return "{\"state\":\"" + st + "\",\"text\":" + org.json.JSONObject.quote(voiceText) + "}";
        }
        @JavascriptInterface
        public void speak(String text) {
            if (!ttsReady) return;
            ttsBusy = true;
            Bundle b = new Bundle();
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, b, "ls" + System.currentTimeMillis());
        }
        @JavascriptInterface
        public boolean speaking() { return ttsReady && (ttsBusy || tts.isSpeaking()); }
        @JavascriptInterface
        public void stopSpeak() { if (tts != null) { tts.stop(); ttsBusy = false; } }
        @JavascriptInterface
        public void save(String name, String mime, String b64) {
            try {
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                    v.put(MediaStore.Downloads.MIME_TYPE, mime);
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    try (OutputStream os = getContentResolver().openOutputStream(uri)) { os.write(bytes); }
                } else {
                    File f = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), name);
                    try (FileOutputStream os = new FileOutputStream(f)) { os.write(bytes); }
                }
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "Gespeichert in Downloads: " + name, Toast.LENGTH_LONG).show());
            } catch (Exception e) { fail(); }
        }
        @JavascriptInterface
        public void fail() {
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "Download fehlgeschlagen", Toast.LENGTH_SHORT).show());
        }
    }
}
