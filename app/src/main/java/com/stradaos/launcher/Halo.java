package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Halo (2.57): un degradado profundo con la luz entrando desde arriba a la derecha (día, tarde y noche), el velocímetro de aro
 * iluminado, la hora en puntos y dos tarjetas donde se abren dos apps a la vez. Sin tarjetas queda el tema limpio.
 *
 * Las medidas son las del boceto aprobado (22 dic. 2026): lienzo de 1024 × 600, o de 600 de ancho en vertical. Aquí todo va en
 * esas unidades; Main las pasa a las suyas con Zones.q.
 */
final class Halo {
    private Halo() { }

    static final String ID = "halo";

    static final int NIGHT = 0, DUSK = 1, DAY = 2;
    /** El momento del día que se ve. Cada uno tiene su versión oscura y su versión clara (el modo es el de Apariencia). */
    static int tod = NIGHT;

    /**
     * pick: lo que eligió el usuario (hl_bg): auto, dia, tarde, noche. min: minutos del día. sun: {amanecer, atardecer} en
     * minutos, o null con las horas fijas (tarde de 4:30 a 7 p. m. y de 5 a 7 a. m.).
     */
    static int pickTod(String pick, int min, int[] sun) {
        if ("dia".equals(pick)) return DAY;
        if ("tarde".equals(pick)) return DUSK;
        if ("noche".equals(pick)) return NIGHT;
        int up = 5 * 60, day = 7 * 60, eve = 16 * 60 + 30, dark = 19 * 60;
        if (sun != null && sun[1] - sun[0] > 180) { up = sun[0] - 40; day = sun[0] + 50; eve = sun[1] - 80; dark = sun[1] + 40; }
        return min >= day && min < eve ? DAY : min >= up && min < dark ? DUSK : NIGHT;
    }

    /** Un color por momento: oscuro (noche, tarde, día) y claro (noche, tarde, día). */
    private static int of(boolean l, int n, int e, int d, int ln, int le, int ld) { return l ? (tod == DAY ? ld : tod == DUSK ? le : ln) : tod == DAY ? d : tod == DUSK ? e : n; }

    static int base(boolean l) { return of(l, 0xFF0E1B35, 0xFF261B40, 0xFF1D4577, 0xFFB4BCDC, 0xFFEFC9B6, 0xFFA9C7E4); }
    static int text(boolean l) { return of(l, 0xFFF4F8FD, 0xFFFFF7F2, 0xFFFFFFFF, 0xFF13183A, 0xFF35182A, 0xFF0C1D33); }
    static int inverse(boolean l) { return l ? 0xFFFFFFFF : of(false, 0xFF0C1830, 0xFF2A1838, 0xFF12315A, 0, 0, 0); }
    static int line(boolean l) { return l ? text(true) & 0x00FFFFFF | 0x4D000000 : 0x47FFFFFF; }
    static int veil(boolean l) { return l ? 0x8CFFFFFF : 0x40FFFFFF; }
    static int tray(boolean l) { return of(l, 0xF7152646, 0xF7382546, 0xF71C4372, 0xF7E4E8F8, 0xF7FBEAE0, 0xF7E3EEFA); }

    // ── fondo ──

    static void paint(Canvas c, int w, int h, boolean light) {
        int[] lin, rad;
        if (light) {
            if (tod == DAY) { lin = new int[]{0xFFC6DCF1, 0xFFA9C7E4, 0xFF86ABD0}; rad = new int[]{0xFFFFFFFF, 0xFFEAF3FC, 0x99CDE0F3, 0x00AAC8E6}; }
            else if (tod == DUSK) { lin = new int[]{0xFFF7DCCB, 0xFFEFC9B6, 0xFFCFA0AC}; rad = new int[]{0xFFFFFDF6, 0xFFFFE9CF, 0x99FBD0AE, 0x00F1C8B4}; }
            else { lin = new int[]{0xFFCCD2EA, 0xFFB4BCDC, 0xFF929BC4}; rad = new int[]{0xFFF6F8FF, 0xFFE2E7F8, 0x99C9D0EB, 0x00B6BEDD}; }
        }
        else if (tod == DAY) { lin = new int[]{0xFF2C63A0, 0xFF1D4577, 0xFF0E2850}; rad = new int[]{0xFF8DBBE6, 0xFF5C94CF, 0x8C3F78B8, 0x002C63A0}; }
        else if (tod == DUSK) { lin = new int[]{0xFF4B2F5C, 0xFF261B40, 0xFF0D0A1D}; rad = new int[]{0xFFF3B48C, 0xFFC9786C, 0x9E8C4A60, 0x004A2A54}; }
        else { lin = new int[]{0xFF1D3154, 0xFF0E1B35, 0xFF050A17}; rad = new int[]{0xFF7C9DC2, 0xFF45658F, 0x8C263E66, 0x00142444}; }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h, lin, new float[]{0f, 0.54f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        RadialGradient g = new RadialGradient(0, 0, 1f, rad, new float[]{0f, 0.26f, 0.52f, 0.83f}, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setScale(w * 0.95f, h * 0.87f);
        m.postTranslate(w * 0.88f, -h * 0.06f);
        g.setLocalMatrix(m);
        p.setShader(g);
        c.drawRect(0, 0, w, h, p);
    }

    // ── dónde va cada cosa ──

    /** Lo que hay en el inicio: qué tarjetas se ven, cómo, y las medidas que salen de ahí. */
    static final class Zones {
        /** Unidades de StradaOS por unidad del boceto (1 acostada; 1,2 en vertical, que en StradaOS mide 720 de ancho). */
        final float q, W, H, bot;
        final boolean ver, low, flat, stack, swap;
        final boolean[] on;
        final int n;
        final RectF[] card = new RectF[2];
        final RectF hud, bar;

        /** dpH: alto de la pantalla en dp. Android no deja ventanas de menos de 220 dp de alto (prueba técnica, 24 dic.). */
        Zones(float w, float h, boolean vertical, float dpH, boolean a, boolean b, boolean stacked, boolean swapped) {
            ver = vertical;
            q = vertical ? 1.2f : 1f;
            W = w / q; H = h / q;
            low = !ver && dpH < 440;
            flat = !ver && dpH < 560;
            stack = stacked && !flat && !ver;
            swap = swapped;
            on = new boolean[]{a, b};
            n = (a ? 1 : 0) + (b ? 1 : 0);
            bot = H - 78;
            bar = box(12, H - 66, W - 24, 56);
            int l = slot(0), r = slot(1);
            float T = 12, ww = W - 24, B = bot;
            if (ver) {
                float all = B - T, hh = all * (n == 2 ? 338f : 424f) / 934f;
                hud = box(12, T, ww, n == 2 ? 232f / 934f * all : n == 1 ? 500f / 934f * all : all);
                card[l] = box(12, B - hh * (n == 2 ? 2 : 1) - (n == 2 ? 10 : 0), ww, hh);
                card[r] = box(12, B - hh, ww, hh);
            } else if (n == 2 && !stack) {
                float cw = (ww - 12) / 2, top = low ? 92 : 146;
                hud = box(12, T, ww, low ? 72 : 126);
                card[l] = box(12, top, cw, B - top);
                card[r] = box(24 + cw, top, cw, B - top);
            } else if (n == 2) {
                float ch = (B - 22) / 2, cw = ww - 380;
                hud = box(24 + cw, T, 368, B - T);
                card[l] = box(12, 12, cw, ch);
                card[r] = box(12, 22 + ch, cw, ch);
            } else if (n == 1) {
                boolean right = on[r];
                float cw = ww - 380;
                hud = box(right ? 12 : 24 + cw, T, 368, B - T);
                card[0] = box(right ? 392 : 12, T, cw, B - T);
                card[1] = new RectF(card[0]);
            } else {
                float cw = (ww - 12) / 2;
                hud = box(12, T, ww, B - T);
                card[l] = box(12, 146, cw, B - 146);
                card[r] = box(24 + cw, 146, cw, B - 146);
            }
        }

        int slot(int side) { return swap ? 1 - side : side; }

        /** El hueco de la app dentro de la tarjeta (sin el marco ni el nombre de abajo). */
        RectF inner(int k) { RectF c = card[k]; return new RectF(c.left + 6, c.top + 6, c.right - 6, c.bottom - 30); }
    }

    static RectF box(float x, float y, float w, float h) { return new RectF(x, y, x + w, y + h); }

    /** Cómo se reparte la zona de StradaOS según el espacio que le dejen las tarjetas. */
    static final class Hud {
        /** cx, cy, radio, barrido en grados, tamaño del número. */
        float[] ring;
        /** x, y y alto de la hora en puntos. */
        float[] clock;
        /** Ancho para la hora con su «p. m.»: «10:45» no puede pisar lo de al lado. */
        float clockW;
        RectF date, data, maint, wx, player;
        int cols = 2, rows = 0;   // rows 1: solo la primera fila
        /** 0 sin fondo, 1 cuadros grandes, 2 cuadros chicos. */
        int tile;
        float fDate = 16, fVal = 25, fName = 14, fTitle = 19, pad = 18, radius = 24, gap = 10;
        boolean longDate, wheel, peek;

        static Hud of(Zones z) {
            Hud u = new Hud();
            float x = z.hud.left, y = z.hud.top, w = z.hud.width(), h = z.hud.height(), W = z.W;
            if (z.n == 0 && !z.ver) {
                u.clock = new float[]{28, 36, 70};
                u.date = box(28, 120, 330, 26); u.fDate = 20; u.longDate = true;
                u.data = box(12, h + y - 208, 262, 208); u.tile = 1; u.fVal = 36;
                u.maint = box(W - 252, 34, 240, 290); u.wheel = true;
                u.wx = box(W - 252, y + h - 98, 240, 98);
                float pw = Math.min(620, W - 578);
                u.player = box((W - pw) / 2 + 11, y + h - 104, pw, 104); u.radius = 30; u.fTitle = 27; u.pad = 26; u.peek = true;
                u.ring = new float[]{W / 2 + 11, 206, 178, 270, 94};
            } else if (z.n == 2 && !z.ver && !z.stack) {
                // pantalla bajita: la barra de estado (sale con las ventanas) se lleva 24 dp de arriba, así que todo va debajo de ella
                float cy = z.low ? 82 : 128, r = z.low ? 58 : 100, ph = z.low ? 48 : 84, py = z.low ? 36 : 32;
                u.clock = new float[]{26, z.low ? 38 : 28, z.low ? 26 : 52};
                u.date = box(26, z.low ? 66 : 94, 190, z.low ? 18 : 24); if (z.low) u.fDate = 13;
                u.data = box(216, z.low ? 38 : 27, 184, z.low ? 46 : 96); u.gap = 6; if (z.low) { u.fVal = 22; u.fName = 12; u.rows = 1; }
                u.maint = box(W - 392, py, 180, ph);
                u.player = box(W - 202, py, 190, ph);
                u.ring = new float[]{W / 2 + 6, cy, r, 184, z.low ? 30 : 50};
            } else if (z.n == 2 && z.ver) {
                u.clock = new float[]{24, 28, 48};
                u.date = box(24, 90, 180, 24);
                u.data = box(410, 26, 180, 96); u.gap = 6;
                u.maint = box(12, y + h - 80, 282, 78);
                u.player = box(306, y + h - 80, 282, 78);
                u.ring = new float[]{304, 146, 100, 184, 50};
            } else if (z.n == 0) {
                float b = y + h;
                u.clock = new float[]{28, 34, 84};
                u.date = box(28, 132, 420, 28); u.fDate = 21; u.longDate = true;
                u.data = box(x, b - 368, w, 96); u.cols = 4; u.tile = 1; u.fVal = 32;
                u.maint = box(x, b - 258, w, 92);
                u.player = box(x, b - 136, w, 136); u.radius = 34; u.fTitle = 30; u.pad = 28; u.peek = true;
                float room = b - 368 - 176, r = Math.min(206, room / 1.76f);
                u.ring = new float[]{x + w / 2, 176 + r + (room - r * 1.76f) / 2, r, 270, r * 0.52f};
            } else {
                float k = Math.min(1.15f, h / 510f);
                u.clock = new float[]{x + 12, y + 16, 46};
                u.date = box(x + 12, y + 72, 220, 24);
                u.data = box(x, y + h - 208, w, 62); u.cols = 4; u.gap = 6; u.fVal = 23; u.fName = 12.5f; u.tile = 2;
                u.maint = box(x, y + h - 138, w, 60);
                u.player = box(x, y + h - 70, w, 70);
                u.ring = new float[]{x + w / 2, y + 206 * k, 114 * k, 262, 60 * k};
            }
            float to = z.n == 2 && !z.stack ? (z.ver ? u.ring[0] - u.ring[2] : u.data.left) - 10 : z.n == 0 && !z.ver ? u.ring[0] - u.ring[2] - 10 : x + w - 12;
            u.clockW = to - u.clock[0];
            return u;
        }

        /** Lo que se toca en la zona de StradaOS (la ventana de una app no puede quedar a menos de MapWin.AIR). */
        RectF[] touch() { return wx == null ? new RectF[]{maint, player} : new RectF[]{maint, player, wx}; }
    }

    // ── la hora en puntos y el velocímetro ──

    private static final String[][] DOTS = {
        {".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."}, {"..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."},
        {".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"}, {"####.", "....#", "....#", ".###.", "....#", "....#", "####."},
        {"...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."}, {"#####", "#....", "####.", "....#", "....#", "#...#", ".###."},
        {".###.", "#....", "#....", "####.", "#...#", "#...#", ".###."}, {"#####", "....#", "...#.", "...#.", "..#..", "..#..", "..#.."},
        {".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."}, {".###.", "#...#", "#...#", ".####", "....#", "....#", ".###."},
        {".", ".", "#", ".", "#", ".", "."}};

    static class Face extends View {
        final float s;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF o = new RectF();
        private boolean light;
        private int accent, txt;
        private float[] now, goal;
        private float q = 1, shown, want, limit = -1, room = 999;
        private boolean ok, mph;
        private long last;
        private String hm = "", ampm = "";
        private final float[] pts = new float[64 * 4];
        private final Typeface thin = Typeface.create("sans-serif-light", Typeface.NORMAL), reg = Typeface.create("sans-serif", Typeface.NORMAL);

        Face(Context c, float scale) { super(c); s = scale; }

        void setTheme(boolean l, int a) { light = l; accent = a; txt = text(l); invalidate(); }
        void setUnit(boolean miles) { mph = miles; invalidate(); }
        void setTime(String h, String a) { if (!h.equals(hm) || !a.equals(ampm)) { hm = h; ampm = a; invalidate(); } }
        void setSpeed(float v, boolean good) { if (v != want || good != ok) { want = v; ok = good; invalidate(); } }
        /** Límite de la vía en la unidad que se muestra, o menos de 1 si no se sabe. */
        void setLimit(float v) { if (v != limit) { limit = v; invalidate(); } }

        void go(Hud u, float unit, boolean animate) {
            q = unit;
            goal = new float[]{u.ring[0], u.ring[1], u.ring[2], u.ring[3], u.ring[4], u.clock[0], u.clock[1], u.clock[2]};
            room = u.clockW;
            if (now == null || !animate) now = goal.clone();
            last = 0;
            invalidate();
        }

        float max() { return mph ? 140 : 220; }

        @Override protected void onDraw(Canvas c) {
            if (now == null) return;
            long tm = SystemClock.uptimeMillis();
            float dt = last == 0 ? 16 : Math.min(60, tm - last);
            last = tm;
            float k = 1 - (float) Math.exp(-dt / 150), m = 0;
            for (int i = 0; i < now.length; i++) {
                float d = goal[i] - now[i];
                if (Math.abs(d) < 0.3f) now[i] = goal[i]; else { now[i] += d * k; m = 1; }
            }
            float dv = want - shown;
            if (Math.abs(dv) < 0.08f) shown = want; else { shown += dv * (1 - (float) Math.exp(-dt / 320)); m = 1; }
            float u = q * s;
            c.save();
            c.scale(u, u);
            draw(c, now[0], now[1], now[2], now[3], now[4], now[5], now[6], now[7]);
            c.restore();
            if (m > 0) postInvalidateDelayed(16); else last = 0;
        }

        /** Sin animación, para las miniaturas. */
        void draw2(Canvas c) { c.save(); c.scale(q * s, q * s); draw(c, now[0], now[1], now[2], now[3], now[4], now[5], now[6], now[7]); c.restore(); }

        private void draw(Canvas c, float cx, float cy, float r, float sw, float num, float tx, float ty, float th) {
            // la hora
            t.setTypeface(reg);
            float all = 0;
            for (int i = 0; i < hm.length(); i++) all += hm.charAt(i) == ':' ? 2 : 6;
            float need = (all - 1) * th / 7;
            t.setTextSize(Math.max(13, th * 0.25f));
            if (ampm.length() > 0) need += th * 0.16f + t.measureText(ampm);
            if (need > room) { float k = Math.max(0.5f, room / need); ty += th * (1 - k) / 2; th *= k; }
            float d = th / 7, x = tx;
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(txt);
            for (int i = 0; i < hm.length(); i++) {
                char ch = hm.charAt(i);
                int g = ch == ':' ? 10 : Character.digit(ch, 10);
                if (g < 0 || g > 10) continue;
                String[] f = DOTS[g];
                for (int j = 0; j < 7; j++) for (int n = 0; n < f[j].length(); n++)
                    if (f[j].charAt(n) == '#') c.drawCircle(x + (n + 0.5f) * d, ty + (j + 0.5f) * d, d * 0.4f, p);
                x += (f[0].length() + 1) * d;
            }
            t.setTextAlign(Paint.Align.LEFT);
            t.setColor(txt);
            if (ampm.length() > 0) {
                t.setTypeface(reg);
                t.setTextSize(Math.max(13, th * 0.25f));
                c.drawText(ampm, x - d + th * 0.16f, ty + th * 0.97f, t);
            }
            // el aro
            float a0 = 270 - sw / 2, max = max(), v = Math.max(0, Math.min(max, ok ? shown : 0)), gro = r * 0.044f;
            o.set(cx - r, cy - r, cx + r, cy + r);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(gro);
            p.setColor(Aurora.a(txt, light ? 0.16f : 0.12f));
            c.drawArc(o, a0, sw, false, p);
            if (v > 0.5f) {
                float on = v / max * sw;
                if (!light) {
                    for (int i = 0; i < 3; i++) {
                        p.setStrokeWidth(gro * (i == 0 ? 5.5f : i == 1 ? 3.8f : 2.3f));
                        p.setColor(Aurora.a(accent, i == 0 ? 0.05f : i == 1 ? 0.08f : 0.16f));
                        c.drawArc(o, a0, on, false, p);
                    }
                }
                p.setStrokeWidth(gro);
                p.setColor(accent);
                c.drawArc(o, a0, on, false, p);
                double e = Math.toRadians(a0 + on);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFFFFFFF);
                c.drawCircle(cx + (float) Math.cos(e) * r, cy + (float) Math.sin(e) * r, gro * 0.32f, p);
                p.setStyle(Paint.Style.STROKE);
            }
            // las marcas: finas del acento (prendidas hasta la velocidad) y una más gruesa cada 20
            p.setStrokeCap(Paint.Cap.BUTT);
            float step = r < 130 ? 5 : 2.5f;
            for (int pass = 0; pass < 3; pass++) {
                int n = 0;
                for (float g = 0; g <= max + 0.01f; g += step) {
                    boolean big = Math.abs(g % 20) < 0.01f;
                    if (pass == 2 ? !big : big || (pass == 1) != (g <= v)) continue;
                    double e = Math.toRadians(a0 + g / max * sw);
                    float co = (float) Math.cos(e), si = (float) Math.sin(e), r0 = r * (big ? 0.835f : 0.868f), r1 = r * 0.905f;
                    pts[n++] = cx + co * r0; pts[n++] = cy + si * r0; pts[n++] = cx + co * r1; pts[n++] = cy + si * r1;
                    if (n == pts.length) { ticks(c, pass, r, n); n = 0; }
                }
                ticks(c, pass, r, n);
            }
            t.setTextAlign(Paint.Align.CENTER);
            if (r > 109 && sw > 220) {
                t.setTypeface(reg);
                t.setTextSize(Math.max(13, r * 0.08f));
                for (int g = 0; g <= max; g += r > 150 ? 20 : 40) {
                    double e = Math.toRadians(a0 + g / max * sw);
                    c.drawText(String.valueOf(g), cx + (float) Math.cos(e) * r * 0.72f, cy + (float) Math.sin(e) * r * 0.72f + t.getTextSize() * 0.35f, t);
                }
            }
            if (limit >= 1 && limit <= max) {   // el límite de la vía: un puntico rojo sobre el aro
                double e = Math.toRadians(a0 + limit / max * sw);
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFFE5342B);
                c.drawCircle(cx + (float) Math.cos(e) * r, cy + (float) Math.sin(e) * r, gro * 0.8f, p);
                p.setStyle(Paint.Style.STROKE);
            }
            float f = Math.max(0, Math.min(1, (sw - 184) / 78));   // 1 aro completo, 0 medio aro
            if (f > 0.02f) {
                float ri = r * 0.58f;
                o.set(cx - ri, cy - ri, cx + ri, cy + ri);
                p.setStrokeWidth(1);
                p.setColor(txt);
                p.setShader(new LinearGradient(0, cy - ri, 0, cy - r * 0.2f, Aurora.a(txt, 0.55f * f), Aurora.a(txt, 0), Shader.TileMode.CLAMP));
                c.drawArc(o, 195, 150, false, p);
                p.setShader(null);
            }
            float base = cy + r * (0.27f * f - 0.20f * (1 - f));
            t.setTypeface(reg);
            t.setTextSize(num);
            t.setColor(txt);
            c.drawText(ok ? String.valueOf(Math.round(v)) : "--", cx, base, t);
            t.setTextSize(Math.max(15, r * 0.1f));
            t.setColor(light ? txt : accent);
            c.drawText(mph ? "mph" : "km/h", cx, base + Math.max(18, r * 0.16f), t);
        }

        private void ticks(Canvas c, int pass, float r, int n) {
            if (n == 0) return;
            p.setColor(pass == 2 ? txt : Aurora.a(accent, pass == 0 ? 1f : 0.42f));
            p.setStrokeWidth(pass == 2 ? Math.max(1.6f, r * 0.013f) : Math.max(1, r * 0.0075f));
            c.drawLines(pts, 0, n, p);
        }
    }

    /** El pedazo del fondo del inicio que queda detrás de una vista (el video en grande tapa las tarjetas sin que se note un corte). */
    static final class Behind extends Drawable {
        private final Bitmap bg;
        private final View holder, v;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        Behind(Bitmap b, View h, View of) { bg = b; holder = h; v = of; }
        @Override public void draw(Canvas c) {
            if (bg == null || bg.isRecycled() || holder == null || holder.getWidth() <= 0) { c.drawColor(base(Main.LIGHT)); return; }
            int[] a = new int[2], b = new int[2];
            holder.getLocationInWindow(a);
            v.getLocationInWindow(b);
            c.drawBitmap(bg, null, new RectF(a[0] - b[0], a[1] - b[1], a[0] - b[0] + holder.getWidth(), a[1] - b[1] + holder.getHeight()), p);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter x) { }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }

    // ── vidrio de borde fino ──

    /**
     * Sin desenfoque en vivo: el fondo es un degradado quieto y no hace falta (importa en las pantallas baratas). Se pinta una
     * sola vez en una imagen, como la miniatura: las tarjetas no cambian de tamaño mientras se mueven, así que moverlas cuesta
     * menos, y el emulador de Android 14 se caía con tantos bordes en degradado dibujados en vivo.
     */
    static class Glass extends Drawable {
        private final float r, w;
        private final boolean light;
        private final Paint f = new Paint(Paint.ANTI_ALIAS_FLAG), e = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF b = new RectF();

        /** radius y stroke en píxeles. */
        Glass(float radius, float stroke, boolean l) {
            r = radius; w = Math.max(1, stroke); light = l;
            e.setStyle(Paint.Style.STROKE);
            e.setStrokeWidth(w);
        }

        @Override protected void onBoundsChange(android.graphics.Rect a) {
            pic = null;
            b.set(a.left + w / 2, a.top + w / 2, a.right - w / 2, a.bottom - w / 2);
            int v1 = light ? 0x75FFFFFF : tod == DUSK ? 0x24FFCEBE : tod == DAY ? 0x2BD2E6FF : 0x21A0C0EA, v2 = light ? 0x33FFFFFF : tod == DUSK ? 0x0DE6A0AA : tod == DAY ? 0x12A8CCF5 : 0x0D78A0D6;
            int e1 = light ? 0xFFFFFFFF : 0xB8FFFFFF, e2 = light ? 0x8CFFFFFF : 0x24FFFFFF, e3 = light ? 0xE6FFFFFF : 0x73FFFFFF;
            f.setShader(new LinearGradient(a.left, a.top, a.left + a.width() * 0.4f, a.bottom, v1, v2, Shader.TileMode.CLAMP));
            e.setShader(new LinearGradient(a.left, a.top, a.right, a.bottom, new int[]{e1, e2, e2, e3}, new float[]{0, 0.3f, 0.72f, 1}, Shader.TileMode.CLAMP));
        }
        private Bitmap pic;

        @Override public void draw(Canvas c) {
            android.graphics.Rect a = getBounds();
            if (a.isEmpty()) return;
            if (c.isHardwareAccelerated()) try {
                if (pic == null) {
                    Bitmap n = Bitmap.createBitmap(a.width(), a.height(), Bitmap.Config.ARGB_8888);
                    Canvas x = new Canvas(n);
                    x.translate(-a.left, -a.top);
                    live(x);
                    pic = n;
                }
                c.drawBitmap(pic, a.left, a.top, null);
                return;
            } catch (Throwable ignored) { }   // sin memoria para la imagen: en vivo
            live(c);
        }

        private void live(Canvas c) {
            float k = Math.min(r, Math.min(b.width(), b.height()) / 2);
            c.drawRoundRect(b, k, k, f);
            c.drawRoundRect(b, k, k, e);
        }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter x) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    // ── mantenimientos ──

    static final class Item {
        final String name, value, unit;
        final boolean due;
        int id;   // -1: el cambio de aceite; si no, su puesto en la lista de mantenimientos
        Item(String n, String v, String u, boolean d) { name = n; value = v; unit = u; due = d; }
    }

    /**
     * La rueda de números (tema limpio) o la pastilla (cuando las tarjetas dejan poco espacio). Un toque pasa al siguiente. En la
     * rueda también se deslizan los números, y la barrita de la derecha se arrastra (o se toca) como la de una lista.
     */
    static class Wheel extends View {
        private final float s;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<Item> l = new ArrayList<Item>();
        private boolean light, wheel;
        private int txt;
        private float at, q = 1;
        private int idx;
        private long last;
        private String title = "", none = "";
        private final Typeface thin = Typeface.create("sans-serif-light", Typeface.NORMAL), med = Typeface.create("sans-serif", Typeface.BOLD), reg = Typeface.create("sans-serif", Typeface.NORMAL);

        Wheel(Context c, float scale) { super(c); s = scale; }

        void setTheme(boolean lg) { light = lg; txt = text(lg); }
        void setTexts(String t, String n) { title = t; none = n; }
        /** Si el usuario pasó a otro, se queda en ese aunque el orden cambie (se ordenan solos mientras el carro anda). */
        void set(List<Item> items) {
            if (l.size() != items.size()) drag = 0;
            Item was = l.isEmpty() ? null : get(idx);
            boolean moved = was != null && get(idx) != l.get(0);
            l = items;
            if (drag == 0 && (idx < 0 || idx >= l.size() || moved && get(idx).id != was.id)) {
                int k = 0;
                if (moved) for (int i = 0; i < l.size(); i++) if (l.get(i).id == was.id) k = i;
                idx = k; at = k;
            }
            invalidate();
        }
        void mode(boolean w, float unit) { wheel = w; q = unit; invalidate(); }
        void next() { if (l.size() > 1) { idx++; last = 0; invalidate(); } }
        boolean empty() { return l.isEmpty(); }
        /** El que se está viendo. */
        Item current() { return l.isEmpty() ? null : get(idx); }

        // ── deslizar ──
        private static final int BAR = 1, NUM = 2;
        private int down, drag;   // dónde empezó el toque y qué se está arrastrando
        private float y0, at0;

        private float barAt(float y) { return Math.max(0, Math.min(1, (y / (q * s) - 67) / 138f)) * (l.size() - 1); }

        @Override public boolean onTouchEvent(android.view.MotionEvent e) {
            if (!wheel || l.size() < 2) return super.onTouchEvent(e);
            float u = q * s, y = e.getY();
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    down = e.getX() > getWidth() - 46 * u && y > 26 * u && y < 246 * u ? BAR : NUM;
                    drag = 0; y0 = y;
                    invalidate();
                    return super.onTouchEvent(e);
                case android.view.MotionEvent.ACTION_MOVE:
                    if (drag == 0 && down != 0 && Math.abs(y - y0) > android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop()) {
                        quit(e);   // ya no es un toque ni un toque sostenido
                        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                        drag = down; y0 = y;
                        int n = l.size();
                        idx = ((Math.round(at) % n) + n) % n;
                        at0 = at = idx;
                    }
                    if (drag == 0) return super.onTouchEvent(e);
                    at = drag == BAR ? barAt(y) : at0 - (y - y0) / (84 * u);
                    idx = Math.round(at);
                    invalidate();
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    if (drag == 0 && down == BAR) {
                        int k = Math.round(barAt(y)), n = l.size();
                        if (k != ((idx % n) + n) % n) { quit(e); idx = k; last = 0; down = 0; invalidate(); return true; }
                    }
                    // sigue
                case android.view.MotionEvent.ACTION_CANCEL:
                    boolean was = drag != 0;
                    drag = down = 0; last = 0;
                    invalidate();
                    return was || super.onTouchEvent(e);
            }
            return super.onTouchEvent(e);
        }

        @Override public boolean performLongClick() { down = 0; return super.performLongClick(); }   // al soltar no pasa a otro

        private void quit(android.view.MotionEvent e) {
            android.view.MotionEvent c = android.view.MotionEvent.obtain(e);
            c.setAction(android.view.MotionEvent.ACTION_CANCEL);
            super.onTouchEvent(c);
            c.recycle();
        }

        /** Cuánto crece la letra con «XXL» y «3XL» (1 en los demás tamaños). */
        float big = 1;

        private Item get(int i) { int n = l.size(); return l.get(((i % n) + n) % n); }

        private String cut(String t, float w) {
            if (p.measureText(t) <= w) return t;
            int n = p.breakText(t, true, Math.max(0, w - p.measureText("…")), null);
            return t.substring(0, n).trim() + "…";
        }

        @Override protected void onDraw(Canvas c) {
            float u = q * s, W = getWidth() / u, H = getHeight() / u;
            c.save();
            c.scale(u, u);
            p.setColor(txt);
            if (l.isEmpty()) {
                p.setTypeface(reg); p.setTextSize((wheel ? 17 : 15) * big);
                p.setTextAlign(wheel ? Paint.Align.RIGHT : Paint.Align.LEFT);
                if (p.measureText(none) > W - 34) p.setTextSize(Math.max(12, p.getTextSize() * (W - 34) / p.measureText(none)));
                c.drawText(cut(none, W - 34), wheel ? W - 6 : 17, wheel ? 17 : H / 2 + 5, p);
                c.restore();
                return;
            }
            long tm = SystemClock.uptimeMillis();
            float dt = last == 0 ? 16 : Math.min(60, tm - last);
            last = tm;
            boolean move = drag == 0 && Math.abs(idx - at) > 0.004f;
            if (drag == 0) at = move ? at + (idx - at) * (1 - (float) Math.exp(-dt / 130)) : idx;
            Item it = get(Math.round(at));
            if (wheel) {
                p.setTextAlign(Paint.Align.RIGHT);
                p.setTypeface(reg); p.setTextSize(17);
                c.drawText(title, W - 28, 16, p);
                float top = 34, hh = 204, R = W - 28;
                // Los números se desvanecen arriba y abajo con un degradado en la misma letra. Con una capa aparte (saveLayer), el
                // emulador de Android 14 se caía entero al abrir la lista de apps; así, además, dibuja menos en las pantallas baratas
                c.save();
                c.clipRect(0, top, W, top + hh);
                int near = Math.round(at);
                for (int i = near - 1; i <= near + 1; i++) {
                    if (l.size() == 1 && i != near) continue;
                    Item a = get(i);
                    float d = i - at, y = top + 102 + d * 84, al = Math.max(0, 1 - Math.abs(d) * 0.62f);
                    p.setTypeface(thin);
                    p.setTextSize(88);
                    float nw = p.measureText(a.value), room = R - 14;
                    p.setTypeface(reg); p.setTextSize(20);
                    float uw = a.unit.length() > 0 ? p.measureText(a.unit) + 12 : 0;
                    p.setTypeface(thin);
                    float ts = nw + uw > room ? Math.max(26, 88 * (room - uw) / nw) : 88;
                    p.setTextSize(ts);
                    if (p.measureText(a.value) > room) p.setTextSize(ts * room / p.measureText(a.value));
                    int col = a.due ? 0xFFE5483B : txt;
                    p.setColor(Aurora.a(col, al));
                    p.setShader(new LinearGradient(0, top, 0, top + hh, new int[]{col & 0x00FFFFFF, col, col, col & 0x00FFFFFF}, new float[]{0, 0.27f, 0.73f, 1}, Shader.TileMode.CLAMP));
                    c.drawText(a.value, R, y + p.getTextSize() * 0.36f, p);
                    nw = p.measureText(a.value);
                    if (a.unit.length() > 0) { p.setTypeface(reg); p.setTextSize(20); c.drawText(a.unit, R - nw - 12, y - 6, p); }
                }
                p.setShader(null);
                c.restore();
                p.setColor(line(light));
                c.drawRect(W - 7, 46, W - 6, 226, p);
                float ky = l.size() < 2 ? 115 : 46 + 138f * (((at % l.size()) + l.size()) % l.size()) / (l.size() - 1);
                ky = Math.min(ky, 184);
                RectF knob = new RectF(W - 13, ky, W - 1, ky + 42);
                boolean held = down == BAR || drag == BAR;
                p.setColor(held ? txt : txt & 0x00FFFFFF | 0x33000000);   // un poco llena: se ve que se puede agarrar
                c.drawRoundRect(knob, 6, 6, p);
                p.setColor(txt); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f);
                c.drawRoundRect(knob, 6, 6, p);
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(med); p.setTextSize(19);
                p.setTextSize(Math.max(14, Math.min(19, 19 * (R - 2) / Math.max(1, p.measureText(it.name)))));
                c.drawText(cut(it.name, R), R, 264, p);
            } else {
                p.setTextAlign(Paint.Align.LEFT);
                float d = Math.abs(at - Math.round(at));
                float fs = Math.min(36, H * 0.52f), sub = Math.min(15, H * 0.24f), right = l.size() > 1 ? 40 : 16;
                p.setTypeface(thin); p.setTextSize(fs);
                float vw = p.measureText(it.value), mv = (W - 17 - right) * (it.unit.length() > 0 ? 0.5f : 0.62f);
                if (vw > mv) { p.setTextSize(Math.max(15, fs * mv / vw)); vw = p.measureText(it.value); }
                p.setColor(Aurora.a(it.due ? 0xFFE5483B : txt, 1 - d * 1.6f));
                c.drawText(it.value, 17, H / 2 + p.getTextSize() * 0.36f, p);
                float x = 17 + vw + 11, w = W - x - right;
                p.setTextSize(sub);
                p.setColor(Aurora.a(txt, 1 - d * 1.6f));
                boolean two = it.unit.length() > 0;
                p.setTypeface(reg);
                if (two) c.drawText(cut(it.unit, w), x, H / 2 - 3, p);
                p.setTypeface(med);
                c.drawText(cut(it.name, w), x, two ? H / 2 + sub : H / 2 + sub * 0.36f, p);
                if (l.size() > 1) {
                    p.setColor(txt); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setStrokeCap(Paint.Cap.ROUND);
                    c.drawLine(W - 26, H / 2 - 6, W - 20, H / 2, p); c.drawLine(W - 20, H / 2, W - 26, H / 2 + 6, p);
                    p.setStyle(Paint.Style.FILL);
                }
            }
            c.restore();
            if (move) postInvalidateDelayed(16); else last = 0;
        }
    }

    // ── tu viaje (sin escáner) ──

    /** Recorrido, tiempo en marcha, promedio y altitud, con el GPS. Se guarda por si la pantalla se apaga en una parada. */
    static final class Trip {
        private static double m;
        private static long ms, lastAt, savedAt;
        private static double alt = Double.NaN;
        private static boolean loaded;
        private static final long GAP = 2 * 3600000L;   // más de 2 horas sin andar: es otro viaje

        static void fix(SharedPreferences p, float kmh, double altitude) {
            long now = SystemClock.elapsedRealtime(), wall = System.currentTimeMillis();
            load(p, wall);
            if (!Double.isNaN(altitude)) alt = Double.isNaN(alt) ? altitude : alt + (altitude - alt) * 0.2;
            if (lastAt > 0 && kmh >= 3 && kmh < 260) {
                long d = Math.min(5000, now - lastAt);
                m += kmh / 3.6 * d / 1000.0;
                ms += d;
            }
            lastAt = now;
            if (now - savedAt > 20000 && kmh >= 3) {
                savedAt = now;
                p.edit().putFloat("hl_trip_m", (float) m).putLong("hl_trip_ms", ms).putLong("hl_trip_at", wall).apply();
            }
        }
        static void load(SharedPreferences p, long wall) {
            if (loaded) return;
            loaded = true;
            long at = p.getLong("hl_trip_at", 0);
            if (wall - at >= 0 && wall - at < GAP) { m = p.getFloat("hl_trip_m", 0); ms = p.getLong("hl_trip_ms", 0); }
        }
        static void reset(SharedPreferences p) { m = 0; ms = 0; loaded = true; p.edit().remove("hl_trip_m").remove("hl_trip_ms").remove("hl_trip_at").apply(); }

        static String[] value(int i, boolean mph, java.util.Locale lc) {
            double km = m / 1000.0;
            if (i == 0) { double v = mph ? km * 0.621371 : km; return new String[]{String.format("ar".equals(lc.getLanguage()) ? java.util.Locale.US : lc, v < 100 ? "%.1f" : "%.0f", v), mph ? "mi" : "km"}; }
            if (i == 1) return new String[]{ms / 3600000 + ":" + String.format(java.util.Locale.US, "%02d", ms / 60000 % 60), "h"};
            if (i == 2) { double v = ms < 1000 ? 0 : km / (ms / 3600000.0); return new String[]{String.valueOf(Math.round(mph ? v * 0.621371 : v)), mph ? "mph" : "km/h"}; }
            return new String[]{Double.isNaN(alt) ? "—" : String.valueOf(Math.round(mph ? alt * 3.28084 : alt)), mph ? "ft" : "m"};
        }
    }

    // ── íconos ──

    static final int G_DOWN = 0, G_UP = 1, G_BOTH_DOWN = 2, G_BOTH_UP = 3, G_SWAP = 4, G_STACK = 5, G_SIDE = 6, G_MAP = 7, G_CLOSE = 8, G_PLUS = 9, G_VIDEO = 10;

    static class Glyph extends View {
        private int type;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path a = new Path();
        Glyph(Context c, int t, int color) {
            super(c); type = t;
            p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(color);
        }
        void set(int t) { if (t != type) { type = t; invalidate(); } }
        void setColor(int c) { p.setColor(c); invalidate(); }
        private void l(float... v) { a.moveTo(v[0], v[1]); for (int i = 2; i < v.length; i += 2) a.lineTo(v[i], v[i + 1]); }
        @Override protected void onDraw(Canvas c) {
            float k = Math.min(getWidth(), getHeight()) / 24f;
            c.save(); c.translate((getWidth() - 24 * k) / 2, (getHeight() - 24 * k) / 2); c.scale(k, k);
            p.setStrokeWidth(1.8f);
            a.reset();
            switch (type) {
                case G_DOWN: l(5, 9, 12, 16, 19, 9); break;
                case G_UP: l(5, 15, 12, 8, 19, 15); break;
                case G_BOTH_DOWN: l(5, 5, 12, 11, 19, 5); l(5, 13, 12, 19, 19, 13); break;
                case G_BOTH_UP: l(5, 11, 12, 5, 19, 11); l(5, 19, 12, 13, 19, 19); break;
                case G_SWAP: l(4, 8, 20, 8); l(8, 4, 4, 8, 8, 12); l(20, 16, 4, 16); l(16, 12, 20, 16, 16, 20); break;
                case G_STACK: a.addRect(4, 4, 20, 11, Path.Direction.CW); a.addRect(4, 13, 20, 20, Path.Direction.CW); break;
                case G_SIDE: a.addRect(4, 5, 11, 19, Path.Direction.CW); a.addRect(13, 5, 20, 19, Path.Direction.CW); break;
                case G_MAP: l(9, 4, 3, 6, 3, 20, 9, 18, 15, 20, 21, 18, 21, 4, 15, 6, 9, 4); l(9, 4, 9, 18); l(15, 6, 15, 20); break;
                case G_VIDEO: a.addRoundRect(new RectF(3, 5, 21, 19), 3.5f, 3.5f, Path.Direction.CW); l(10, 9, 15, 12, 10, 15, 10, 9); break;
                case G_PLUS: l(12, 5, 12, 19); l(5, 12, 19, 12); break;
                default: l(6, 6, 18, 18); l(18, 6, 6, 18);
            }
            c.drawPath(a, p);
            c.restore();
        }
    }

    // ── miniatura para Personalización ──

    /**
     * El tema limpio de verdad, en chiquito: la hora en puntos, el aro, tus mantenimientos, el viaje, la música, el clima y la
     * barra, con los mismos dibujos del inicio. En oscuro se muestra de tarde y en claro de día.
     */
    static class Thumb extends View {
        final float s;
        final boolean portrait, light;
        boolean selected;
        int accent = 0xFFFF9A1F;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), t = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Typeface thin = Typeface.create("sans-serif-light", Typeface.NORMAL), reg = Typeface.create("sans-serif", Typeface.NORMAL), bold = Typeface.create("sans-serif", Typeface.BOLD);
        private Bitmap pic;
        private String picKey;

        Thumb(Context c, float scale, boolean portrait, boolean light) {
            super(c); s = scale; this.portrait = portrait; this.light = light;
            setWillNotDraw(false);
        }

        /** Sin esto la miniatura se quedaba con todo el alto de la tarjeta y tapaba el nombre y los botones (r1). */
        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            setMeasuredDimension(w, (int) (w * (portrait ? 1.42f : 0.586f)));
        }

        /**
         * La miniatura se pinta una sola vez en una imagen. Dibujada directo en la pantalla, el emulador de Android 14 se caía
         * entero al llegar a ella en la galería (25 dic.); así, además, la galería se desliza mejor.
         */
        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            String key = w + "x" + h + light + accent;
            if (pic == null || pic.isRecycled() || !key.equals(picKey)) {
                int was = tod;
                try {
                    pic = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    tod = light ? DAY : DUSK;
                    art(new Canvas(pic), w, h);
                    picKey = key;
                } catch (Throwable e) { pic = null; return; } finally { tod = was; }
            }
            float r = 12 * s;
            RectF b = new RectF(0, 0, w, h);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            p.setShader(new BitmapShader(pic, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));   // esquinas redondas sin clipPath (Android 4.2)
            c.drawRoundRect(b, r, r, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(selected ? 3 * s : Math.max(1, s));
            p.setColor(selected ? accent : 0x33FFFFFF);
            float in = p.getStrokeWidth() / 2;
            b.inset(in, in);
            c.drawRoundRect(b, r, r, p);
            p.setStyle(Paint.Style.FILL);
        }

        private void art(Canvas c, int w, int h) {
            paint(c, w, h, light);
            float k = Math.min(w / (portrait ? 720f : 1024f), h / (portrait ? 1200f : 600f));
            Zones z = new Zones(w / k, h / k, portrait, 600, false, false, false, false);
            Hud u = Hud.of(z);
            float q = k * z.q;
            Face f = new Face(getContext(), k);
            f.setTheme(light, accent);
            f.setTime("10:24", "");
            f.go(u, z.q, false);
            f.ok = true; f.want = f.shown = 88;
            f.draw2(c);
            c.save();
            c.scale(q, q);   // de aquí en adelante, en las unidades del boceto
            int txt = text(light);
            String d = "";
            try { d = I18n.sdf(I18n.datePattern()).format(new java.util.Date()); d = d.substring(0, 1).toUpperCase(I18n.loc) + d.substring(1); } catch (Throwable ignored) { }
            say(c, d, u.date.left, u.date.centerY(), u.fDate, reg, txt, u.date.width());
            // el viaje
            String[][] trip = {{"24,8", "km", "Recorrido"}, {"0:42", "h", "En marcha"}, {"36", "km/h", "Promedio"}, {"168", "m", "Altitud"}};
            int rows = 4 / u.cols;
            float cw = (u.data.width() - u.gap * (u.cols - 1)) / u.cols, ch = (u.data.height() - u.gap * (rows - 1)) / rows;
            for (int i = 0; i < 4; i++) {
                float x = u.data.left + (i % u.cols) * (cw + u.gap), y = u.data.top + (i / u.cols) * (ch + u.gap);
                glass(c, box(x, y, cw, ch), 28, light);
                float vw = say(c, trip[i][0], x + 15, y + ch * 0.41f, u.fVal, thin, txt, cw - 30);
                say(c, trip[i][1], x + 15 + vw + 5, y + ch * 0.41f + u.fVal * 0.17f, u.fVal * 0.52f, thin, txt, cw - 24 - vw);
                say(c, I18n.t(trip[i][2]), x + 15, y + ch * 0.74f, 18, reg, txt, cw - 24);
            }
            // los mantenimientos: la misma rueda
            Wheel wh = new Wheel(getContext(), 1);
            wh.setTheme(light);
            wh.setTexts(I18n.t("Próximo mantenimiento"), "");
            List<Item> l = new ArrayList<Item>();
            l.add(new Item(I18n.t("Cambio de aceite"), "1.200", "km", false));
            l.add(new Item(I18n.t("Refrigerante"), "5.000", "km", false));
            l.add(new Item(I18n.t("Correa de distribución"), "8.400", "km", false));
            wh.set(l);
            wh.mode(u.wheel, 1);
            if (!u.wheel) glass(c, u.maint, 24, light);
            stamp(c, wh, u.maint);
            // la música
            for (int i = 2; i >= 0; i--) {
                RectF b = new RectF(u.player);
                float in = b.width() * 0.0275f * i;
                b.left += in; b.right -= in;
                b.offset(0, -9 * i);
                if (i > 0) glass(c, b, 30, light); else cover(c, b);
            }
            RectF m = u.player;
            say(c, "Night Drive", m.left + u.pad, m.centerY() - 14, u.fTitle * 1.12f, reg, 0xFFFFFFFF, m.width() * 0.5f);
            say(c, "StradaOS", m.left + u.pad, m.centerY() + 20, 20, reg, 0xE6FFFFFF, m.width() * 0.5f);
            float bx = m.right - 40, by = m.centerY();
            icon(c, "skip_next", bx, by, 32, 0xFFFFFFFF); icon(c, "skip_previous", bx - 108, by, 32, 0xFFFFFFFF);
            p.setColor(0x47FFFFFF); c.drawCircle(bx - 54, by, 27, p);
            icon(c, "pause", bx - 54, by, 32, 0xFFFFFFFF);
            // el clima
            if (u.wx != null) {
                glass(c, u.wx, 30, light);
                Faro.Icon ic = new Faro.Icon(getContext(), Faro.I_SUN_CLOUD, txt);
                stamp(c, ic, box(u.wx.left + 20, u.wx.top + 16, 38, 38));
                say(c, "28°", u.wx.left + 68, u.wx.top + 36, 44, thin, txt, 90);
                say(c, I18n.t("Parcialmente nublado"), u.wx.left + 20, u.wx.top + 77, 17.5f, bold, txt, u.wx.width() - 30);
            }
            // la barra
            RectF b = z.bar;
            float tw = portrait ? 107 : 196, y = b.centerY();
            for (int i = 0; i < 2; i++) {
                float x = i == 0 ? b.left : b.right - tw;
                glass(c, box(x, b.top, tw, b.height()), 26, light);
                icon(c, i == 0 ? "map" : "music_note", x + 32, y, 30, txt);
                if (!portrait) say(c, I18n.t(i == 0 ? "Mapa" : "Música"), x + 58, y, 20, reg, txt, 90);
                stamp(c, new Glyph(getContext(), G_UP, txt), box(x + tw - 40, y - 13, 26, 26));
            }
            RectF n = new RectF(b.left + tw + 12, b.top, b.right - tw - 12, b.bottom);
            glass(c, n, 26, light);
            String[] ics = portrait ? new String[]{"radio", "photo_camera", "settings", "", "apps"} : new String[]{"radio", "bluetooth", "photo_camera", "public", "", "settings", "apps"};
            float st = n.width() / ics.length;
            for (int i = 0; i < ics.length; i++) {
                float x = n.left + st * (i + 0.5f);
                if (ics[i].length() > 0) { icon(c, ics[i], x, y, 28, txt); continue; }
                p.setColor(txt);
                c.drawRoundRect(box(x - 28, y - 22, 56, 44), 17, 17, p);
                stamp(c, new Glyph(getContext(), G_BOTH_UP, inverse(light)), box(x - 13, y - 13, 26, 26));
            }
            c.restore();
        }

        /** Texto centrado en y; se achica si no cabe. Devuelve su ancho. */
        private float say(Canvas c, String v, float x, float y, float size, Typeface f, int color, float max) {
            t.setTypeface(f); t.setColor(color); t.setTextSize(size);
            float w = t.measureText(v);
            if (w > max && w > 0) { t.setTextSize(size * max / w); w = max; }
            c.drawText(v, x, y + t.getTextSize() * 0.36f, t);
            return w;
        }

        private static void stamp(Canvas c, View v, RectF r) {
            v.layout(0, 0, Math.round(r.width()), Math.round(r.height()));
            c.save();
            c.translate(r.left, r.top);
            v.draw(c);
            c.restore();
        }

        private void icon(Canvas c, String name, float x, float y, float z, int color) {
            try {
                java.io.InputStream in = getContext().getAssets().open("ic/" + name + ".png");
                Bitmap b = android.graphics.BitmapFactory.decodeStream(in);
                in.close();
                b.setHasMipMap(true);   // de 96 a unos 9 px: así no se ve picado
                p.setColor(0xFFFFFFFF);   // la imagen toma la transparencia del último color
                p.setColorFilter(new android.graphics.PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
                c.drawBitmap(b, null, box(x - z / 2, y - z / 2, z, z), p);
            } catch (Throwable ignored) { }
            p.setColorFilter(null);
        }

        /** El reproductor de muestra: los colores de un atardecer, oscuros del lado del título. */
        private void cover(Canvas c, RectF r) {
            p.setColor(0xFFFFFFFF);
            p.setShader(new LinearGradient(r.left, r.bottom, r.right, r.top, new int[]{0xFF2B1650, 0xFF8E2A5B, 0xFFF0743E, 0xFFFFC27A}, new float[]{0, 0.42f, 0.82f, 1}, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, 30, 30, p);
            p.setShader(null);
        }

        private static void glass(Canvas c, RectF b, float r, boolean l) {
            Glass g = new Glass(r, 1.4f, l);
            g.setBounds(Math.round(b.left), Math.round(b.top), Math.round(b.right), Math.round(b.bottom));
            g.draw(c);
        }
    }
}
