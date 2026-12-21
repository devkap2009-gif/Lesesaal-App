package de.lesesaal.app;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.util.List;

/** Liest den sichtbaren Text der App unter dem Dashboard – nur auf Knopfdruck. */
public class ScreenReader extends AccessibilityService {
    static ScreenReader inst;
    static String lastPkg = "";

    @Override protected void onServiceConnected() { inst = this; }
    @Override public boolean onUnbind(android.content.Intent i) { inst = null; return super.onUnbind(i); }
    @Override public void onDestroy() { inst = null; super.onDestroy(); }
    @Override public void onInterrupt() {}
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e != null && e.getPackageName() != null) { String p = e.getPackageName().toString(); if (!p.equals(getPackageName()) && !p.contains("systemui")) lastPkg = p; }
    }

    static boolean on() { return inst != null; }

    /** Text aller App-Fenster außer Lumen selbst, oben nach unten. */
    static String[] read() {
        ScreenReader s = inst; if (s == null) return null;
        StringBuilder b = new StringBuilder(); String app = "";
        try {
            List<AccessibilityWindowInfo> ws = s.getWindows();
            for (AccessibilityWindowInfo w : ws) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo r = w.getRoot(); if (r == null) continue;
                CharSequence pk = r.getPackageName();
                if (pk != null && pk.toString().equals(s.getPackageName())) continue;
                if (app.isEmpty() && pk != null) app = pk.toString();
                walk(r, b, 0);
                if (b.length() > 7000) break;
            }
        } catch (Exception ignored) {}
        if (b.length() == 0) {
            try { AccessibilityNodeInfo r = s.getRootInActiveWindow(); if (r != null && r.getPackageName() != null && !r.getPackageName().toString().equals(s.getPackageName())) { app = r.getPackageName().toString(); walk(r, b, 0); } } catch (Exception ignored) {}
        }
        if (app.isEmpty()) app = lastPkg;
        String t = b.toString().trim(); if (t.length() > 7000) t = t.substring(0, 7000) + " …";
        return new String[]{appName(s, app), t};
    }

    private static void walk(AccessibilityNodeInfo n, StringBuilder b, int d) {
        if (n == null || d > 40 || b.length() > 7500) return;
        if (n.isVisibleToUser()) {
            CharSequence t = n.getText(); if (t == null || t.length() == 0) t = n.getContentDescription();
            if (t != null) { String s = t.toString().trim(); if (!s.isEmpty() && (b.length() < s.length() || b.lastIndexOf(s) < b.length() - s.length() - 1)) b.append(s).append('\n'); }
        }
        for (int i = 0; i < n.getChildCount(); i++) { AccessibilityNodeInfo c = n.getChild(i); walk(c, b, d + 1); }
    }

    private static String appName(android.content.Context c, String pkg) {
        try { return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { return pkg; }
    }
}
