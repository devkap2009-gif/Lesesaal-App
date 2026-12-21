package de.lesesaal.app;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** Hologramm-Look: drehende HUD-Ringe, Scanlines, aufsteigende Lichtrauten, Projektions-Animationen. */
public class Holo extends View {
    static int ACC = Color.parseColor("#7FD4FF");
    static boolean violet = false; // = klassischer Lumen-Stil (Schwarz, Grau, Violett)
    static boolean gold = false, soft = false;
    private static final String[][] GPAL = {
        {"7FD4FF", "E8C478"},
        {"BFEFFF", "F6E3B0"},
        {"E9F9FF", "FFF8E7"},
        {"DFF6FF", "FFF3D6"},
        {"EAF8FF", "FFF8EA"},
        {"040A15", "0B0806"},
        {"06101F", "1A1208"},
        {"0C1A30", "1C140C"},
        {"0A1628", "17110A"},
        {"102540", "2A1E10"},
        {"0A1E3A", "1F160B"},
        {"02060E", "060402"},
        {"F2F7FF", "FFF8EC"},
        {"8FA6C4", "C2AE8E"},
        {"4D78A8", "967339"},
        {"5B86B4", "A88449"},
        {"CFEFFF", "F8E8C0"},
        {"F0607A", "E6705A"}};
    private static final String[][] PAL = {
        {"7FD4FF", "A07FF5"},
        {"BFEFFF", "D9C9FF"},
        {"E9F9FF", "F3EEFF"},
        {"DFF6FF", "EDE6FF"},
        {"EAF8FF", "FFFFFF"},
        {"040A15", "000000"},
        {"06101F", "0A0A0D"},
        {"0C1A30", "141418"},
        {"0A1628", "101014"},
        {"102540", "17171C"},
        {"0A1E3A", "0B0B0E"},
        {"02060E", "000000"},
        {"F2F7FF", "FFFFFF"},
        {"8FA6C4", "9A9AA3"},
        {"4D78A8", "2A2A31"},
        {"5B86B4", "3A3A44"},
        {"CFEFFF", "E3D8FF"},
        {"F0607A", "F0607A"}};
    /** Farbe passend zum Stil: Eiskalt (Cyan) oder Lumen (Violett). */
    static int c(String hex) {
        String h = hex.startsWith("#") ? hex.substring(1) : hex;
        if (violet || gold) { String a = h.length() == 8 ? h.substring(0, 2) : "", rgb = h.length() == 8 ? h.substring(2) : h; for (String[] m : (gold ? GPAL : PAL)) if (m[0].equalsIgnoreCase(rgb)) { h = a + m[1]; break; } }
        return Color.parseColor("#" + h);
    }
    static int acc(int a) { return gold ? Color.argb(a, 232, 196, 120) : violet ? Color.argb(a, 160, 127, 245) : Color.argb(a, 127, 212, 255); }
    static int light(int a) { return gold ? Color.argb(a, 246, 227, 176) : violet ? Color.argb(a, 217, 201, 255) : Color.argb(a, 191, 239, 255); }
    static int deep(int a) { return gold ? Color.argb(a, 70, 50, 22) : violet ? Color.argb(a, 30, 30, 36) : Color.argb(a, 22, 56, 98); }
    static void load(Context c) {
        String sk = ""; try { sk = new org.json.JSONObject(c.getSharedPreferences(Notif.PREF, 0).getString("dash", "{}")).optString("skin"); } catch (Exception e) {}
        violet = "lumen".equals(sk); gold = "apollon".equals(sk); soft = violet || gold;
        ACC = c("#7FD4FF");
    }
    private final Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG), scan = new Paint(), beam = new Paint(), dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d; private float t = 0, spin = 0; private ValueAnimator va, sv; private final float strength;

    public Holo(Context c, float strength) {
        super(c); d = c.getResources().getDisplayMetrics().density; this.strength = strength;
        ln.setStyle(Paint.Style.STROKE); ln.setColor(ACC);
        scan.setColor(Holo.acc((int) (10 * strength + 4)));
        dot.setColor(Holo.c("#BFEFFF")); dot.setShadowLayer(6 * d, 0, 0, ACC);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        va = ValueAnimator.ofFloat(0f, 1f); va.setDuration(60000); va.setRepeatCount(ValueAnimator.INFINITE); va.setInterpolator(null);
        va.addUpdateListener(a -> { t = (float) a.getAnimatedValue() * 60f; invalidate(); }); va.start();
        sv = ValueAnimator.ofFloat(140f, 0f); sv.setDuration(1400); sv.setInterpolator(new android.view.animation.DecelerateInterpolator(2.2f)); sv.addUpdateListener(a -> spin = (float) a.getAnimatedValue()); sv.start();
    }
    @Override protected void onDetachedFromWindow() { if (va != null) va.cancel(); if (sv != null) sv.cancel(); super.onDetachedFromWindow(); }

    private void ring(Canvas c, float cx, float cy, float R, float rot, int alpha) {
        c.save(); c.translate(cx, cy);
        /* Skala */
        c.save(); c.rotate(rot * 4);
        ln.setAlpha(alpha); ln.setStrokeWidth(1.2f * d);
        for (int i = 0; i < 72; i++) { float a = (float) Math.toRadians(i * 5), l = (i % 6 == 0 ? 14 : 6) * d; c.drawLine((float) Math.cos(a) * R, (float) Math.sin(a) * R, (float) Math.cos(a) * (R - l), (float) Math.sin(a) * (R - l), ln); }
        c.restore();
        /* Energiebögen */
        c.save(); c.rotate(-rot * 9);
        ln.setStrokeWidth(3 * d); ln.setAlpha((int) (alpha * 1.2f) > 255 ? 255 : (int) (alpha * 1.2f));
        android.graphics.RectF o = new android.graphics.RectF(-R * .66f, -R * .66f, R * .66f, R * .66f);
        c.drawArc(o, 0, 110, false, ln); c.drawArc(o, 150, 40, false, ln); c.drawArc(o, 230, 90, false, ln);
        ln.setStrokeWidth(1 * d); ln.setAlpha(alpha / 2); c.drawCircle(0, 0, R * .58f, ln);
        c.restore();
        /* Sechseck */
        c.save(); c.rotate(rot * 2.5f);
        Path h = new Path(); for (int i = 0; i < 6; i++) { double a = Math.toRadians(60 * i - 90); float x = (float) Math.cos(a) * R * .46f, y = (float) Math.sin(a) * R * .46f; if (i == 0) h.moveTo(x, y); else h.lineTo(x, y); } h.close();
        ln.setStrokeWidth(1.4f * d); ln.setAlpha(alpha); c.drawPath(h, ln);
        c.restore();
        c.restore();
    }

    @Override protected void onDraw(Canvas c) {
        int W = getWidth(), H = getHeight(); if (W == 0) return;
        if (gold) { /* Apollon: Sonnenstrahlen von oben, Sonne atmet, Goldstaub steigt */
            float cx = W / 2f, cy = -H * .12f, R = Math.max(W, H) * 1.1f;
            glow(c, cx, H * .02f, W * (.55f + .05f * (float) Math.sin(t / 3.5f)), Color.argb((int) (90 * strength), 255, 226, 160));
            c.save(); c.translate(cx, cy); c.rotate(t * 2.2f);
            gp.setShader(new android.graphics.RadialGradient(0, 0, R * .75f, Color.argb((int) (34 * strength), 255, 220, 150), 0, Shader.TileMode.CLAMP));
            for (int i = 0; i < 30; i++) { c.save(); c.rotate(i * 12); android.graphics.Path ray = new android.graphics.Path(); ray.moveTo(0, 0); ray.lineTo(R * .045f, R); ray.lineTo(-R * .045f, R); ray.close(); c.drawPath(ray, gp); c.restore(); }
            c.restore();
            ln.setColor(Color.argb((int) (40 * strength), 232, 196, 120)); ln.setStrokeWidth(d); c.drawCircle(cx, -H * .02f, W * .62f, ln); ln.setColor(ACC);
            for (int i = 0; i < 14; i++) {
                float sp = 9 + (i * 5) % 8, ph = ((t / sp) + i * .41f) % 1f, x = W * (((i * 37 + 11) % 100) / 100f) + ph * 20 * d, y = H * (1.05f - ph * 1.1f);
                dot.setColor(Color.rgb(255, 231, 168)); dot.setShadowLayer(8 * d, 0, 0, Color.rgb(255, 214, 130)); dot.setAlpha((int) (220 * Math.sin(Math.PI * ph) * strength));
                c.drawCircle(x, y, (1 + i % 3) * d, dot);
            }
            return;
        }
        if (violet) { /* klassisch: zwei weiche violette Lichter, die langsam wandern */
            float a1 = (float) Math.sin(t / 9f), a2 = (float) Math.cos(t / 12f);
            glow(c, W * (.8f + .1f * a1), H * (.08f + .05f * a2), W * .9f, Color.argb((int) (60 * strength), 160, 127, 245));
            glow(c, W * (.15f + .1f * a2), H * (.85f + .05f * a1), W * .8f, Color.argb((int) (36 * strength), 120, 90, 230));
            return;
        }
        int a = (int) (70 * strength);
        int boost = (int) Math.min(255, a + spin * 1.2f);
        ring(c, W + 30 * d, -20 * d, 220 * d, t + spin, boost);
        ring(c, -60 * d, H - 160 * d, 140 * d, -t * 1.3f - spin, (int) (boost * .8f));
        /* Lichtrauten steigen auf */
        for (int i = 0; i < 12; i++) {
            float sp = 7 + (i * 7) % 9, ph = ((t / sp) + i * .37f) % 1f, x = W * (((i * 53) % 100) / 100f), y = H * (1.05f - ph * 1.1f), s = (2 + i % 3) * d;
            dot.setAlpha((int) (200 * Math.sin(Math.PI * ph) * strength));
            c.save(); c.translate(x, y); c.rotate(45 + ph * 180); c.drawRect(-s / 2, -s / 2, s / 2, s / 2, dot); c.restore();
        }
        /* Lichtstreifen */
        float by = ((t / 9f) % 1f) * (H + 240 * d) - 120 * d;
        beam.setShader(new LinearGradient(0, by - 60 * d, 0, by + 60 * d, new int[]{0, Holo.acc((int) (22 * strength)), 0}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, by - 60 * d, W, by + 60 * d, beam);
        /* Scanlines */
        for (float y = 0; y < H; y += 3 * d) c.drawRect(0, y, W, y + Math.max(1, d * .6f), scan);
    }

    private final Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private void glow(Canvas c, float x, float y, float r, int col) { gp.setShader(new android.graphics.RadialGradient(x, y, r, col, 0, Shader.TileMode.CLAMP)); c.drawCircle(x, y, r, gp); }

    /* ---------- Hilfen ---------- */

    /** Panel wird wie ein Hologramm aus einer Linie projiziert (mit kurzem Zucken). */
    static void project(View v, long delay) {
        if (soft) { float d = v.getResources().getDisplayMetrics().density; v.setAlpha(0f); v.setTranslationY(16 * d); v.animate().alpha(1f).translationY(0).setStartDelay(delay).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start(); return; }
        v.setPivotY(0); v.setAlpha(0f); v.setScaleY(.03f);
        ObjectAnimator grow = ObjectAnimator.ofPropertyValuesHolder(v, PropertyValuesHolder.ofFloat("scaleY", .03f, 1.03f, 1f), PropertyValuesHolder.ofFloat("alpha", 0f, 1f, 1f));
        grow.setDuration(380); grow.setInterpolator(new android.view.animation.DecelerateInterpolator(1.4f));
        ObjectAnimator jit = ObjectAnimator.ofPropertyValuesHolder(v, PropertyValuesHolder.ofFloat("translationX", 0, 4 * v.getResources().getDisplayMetrics().density, -3 * v.getResources().getDisplayMetrics().density, 0), PropertyValuesHolder.ofFloat("alpha", 1f, .45f, 1f, 1f));
        jit.setDuration(170);
        AnimatorSet s = new AnimatorSet(); s.playSequentially(grow, jit); s.setStartDelay(delay); s.start();
    }

    static void projectAll(ViewGroup col) { for (int i = 0; i < col.getChildCount(); i++) project(col.getChildAt(i), 60 + i * 70L); }

    /** Hologramm-Störung: kurzes Zucken und Flackern. */
    static void glitch(View v, long delay) {
        if (soft) { project(v, delay); return; }
        float d = v.getResources().getDisplayMetrics().density;
        ObjectAnimator g = ObjectAnimator.ofPropertyValuesHolder(v,
            PropertyValuesHolder.ofFloat("translationX", 0, 6 * d, -4 * d, 2 * d, 0),
            PropertyValuesHolder.ofFloat("alpha", 0f, 1f, .3f, 1f, 1f),
            PropertyValuesHolder.ofFloat("scaleX", 1.08f, .97f, 1.02f, 1f, 1f));
        g.setDuration(420); g.setStartDelay(delay); v.setAlpha(0f); g.start();
    }

    /** Kurzer heller Blitz über der ganzen Fläche. */
    static void flash(FrameLayout root, float from) {
        if (soft) return;
        View f = new View(root.getContext()); f.setBackgroundColor(Holo.c("#DFF6FF")); f.setAlpha(from); f.setElevation(40 * root.getResources().getDisplayMetrics().density);
        root.addView(f, new FrameLayout.LayoutParams(-1, -1));
        f.animate().alpha(0f).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(() -> root.removeView(f)).start();
    }

    /** Leuchtender Scanstrahl fährt einmal über die Fläche. */
    static void scan(FrameLayout root) {
        if (soft) return;
        float d = root.getResources().getDisplayMetrics().density;
        View s = new View(root.getContext());
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0, Holo.c("#E9F9FF"), 0});
        s.setBackground(g); s.setElevation(20 * d);
        root.addView(s, new FrameLayout.LayoutParams(-1, (int) (3 * d)));
        View glow = new View(root.getContext());
        glow.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0, Holo.acc(70), 0}));
        glow.setElevation(19 * d);
        root.addView(glow, new FrameLayout.LayoutParams(-1, (int) (40 * d)));
        root.post(() -> {
            int h = root.getHeight();
            s.animate().translationY(h).setDuration(650).setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator()).withEndAction(() -> root.removeView(s)).start();
            glow.setTranslationY(-20 * d);
            glow.animate().translationY(h - 20 * d).setDuration(650).setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator()).withEndAction(() -> root.removeView(glow)).start();
        });
    }

    /** Rautenimpuls beim Antippen. */
    static void ripple(FrameLayout root, float x, float y) {
        float d = root.getResources().getDisplayMetrics().density;
        View r = new View(root.getContext());
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(); g.setStroke((int) (1.5f * d), Holo.c("#BFEFFF"));
        if (soft) { g.setShape(android.graphics.drawable.GradientDrawable.OVAL); g.setStroke(gold ? (int) d : 0, Color.argb(200, 255, 230, 170)); g.setColor(gold ? Color.argb(40, 232, 196, 120) : Color.argb(60, 160, 127, 245)); }
        r.setBackground(g); r.setRotation(soft ? 0 : 45); r.setElevation(30 * d);
        int s = (int) (12 * d);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(s, s); r.setX(x - s / 2f); r.setY(y - s / 2f);
        root.addView(r, lp);
        r.animate().scaleX(soft ? 5 : 7).scaleY(soft ? 5 : 7).rotation(soft ? 0 : 135).alpha(0).setDuration(560).setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(() -> root.removeView(r)).start();
    }
}
