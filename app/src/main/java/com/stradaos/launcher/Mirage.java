package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * Tema premium «Mirage Glass» (Bloque 32, 2.46): tarjetas de vidrio (liquid glass) flotando sobre un fondo de pantalla
 * que el usuario elige (9 incluidos, hechos para StradaOS, o una imagen suya de la memoria o una USB). A la izquierda (o
 * a la derecha) va la ventana del celular de StradaOS Link; sin celular conectado muestra el mapa en vivo.
 *
 * Android 4.1 no tiene desenfoque en vivo, así que el vidrio se arma así: el fondo se desenfoca UNA vez al elegirlo
 * (en una copia chica, con un desenfoque de caja propio) y cada tarjeta pinta su pedazo de esa copia (se ubica con la
 * posición de la tarjeta en la ventana), encima un velo con degradado y un borde de luz. No cuesta nada por cuadro. Las
 * sombras también se calculan una vez (una imagen chica desenfocada debajo de todas las tarjetas). clipPath no funciona
 * con la GPU antes de 4.3: las esquinas redondas del mapa y del video se tapan con el mismo vidrio ({@link Corners}).
 *
 * El reproductor lleva la carátula entera detrás y un vidrio que se funde con ella hacia abajo (la carátula también se
 * desenfoca una vez por canción, en {@link Cover}).
 */
final class Mirage {
    private Mirage() { }

    static final String ID = "mirage";

    /** Fondos incluidos (assets/mirage/&lt;id&gt;.jpg). «own» = la imagen del usuario (files/mirage_fondo.jpg). */
    static final String[] WALLS = {"atardecer", "liquido", "ciudad", "boreal", "oceano", "dunas", "neon", "grafito", "bosque"};
    static final String[] WALL_NAMES = {"Atardecer", "Líquido", "Ciudad", "Boreal", "Océano", "Dunas", "Neón", "Grafito", "Bosque"};
    static final String OWN = "own";

    /** Contexto de la app para leer los fondos (lo pone Main antes de armar el tema). */
    static Context app;
    static SharedPreferences prefs;

    static void init(Context c, SharedPreferences p) { app = c.getApplicationContext(); prefs = p; }

    // ── preferencias ──
    static String wall() {
        String w = prefs != null ? prefs.getString("mg_wall", WALLS[0]) : WALLS[0];
        if (OWN.equals(w)) return ownFile().exists() ? OWN : WALLS[0];
        for (String k : WALLS) if (k.equals(w)) return w;
        return WALLS[0];
    }
    /** 0 suave, 1 medio, 2 fuerte. */
    static int glassLevel() { return prefs != null ? Math.max(0, Math.min(2, prefs.getInt("mg_glass", 1))) : 1; }
    /** Oscurecer el fondo: 0 no, 1 un poco, 2 más. */
    static int dimLevel() { return prefs != null ? Math.max(0, Math.min(2, prefs.getInt("mg_dim", 1))) : 1; }
    /** La ventana del celular a la izquierda (de fábrica) o a la derecha. */
    static boolean windowLeft() { return prefs == null || !"right".equals(prefs.getString("mg_win", "left")); }

    static File ownFile() { return new File(app.getFilesDir(), "mirage_fondo.jpg"); }

    static String wallName(String id) {
        if (OWN.equals(id)) return "Tu imagen";
        for (int i = 0; i < WALLS.length; i++) if (WALLS[i].equals(id)) return WALL_NAMES[i];
        return WALL_NAMES[0];
    }

    /** Para la caché del fondo: cambia si cambia el fondo, el vidrio o el oscurecido. */
    static String key() {
        String w = wall();
        long m = OWN.equals(w) ? ownFile().lastModified() : 0;
        return w + m + ":" + glassLevel() + ":" + dimLevel();
    }

    // ── colores ──
    static int base(boolean l) { return l ? 0xFFE6E7EE : 0xFF15131F; }
    static int text(boolean l) { return l ? 0xFF15171C : 0xFFFFFFFF; }
    static int muted(boolean l) { return l ? 0xFF4A4E58 : 0xDBFFFFFF; }
    /** Sombra del texto sobre el vidrio (en claro no hace falta). */
    static int textShadow(boolean l) { return l ? 0 : 0x80000000; }

    // ── fondo ──

    /** El fondo desenfocado (chico) para el vidrio; lo arma {@link #background}. */
    static Bitmap blur;

    /** Lee el fondo elegido, del tamaño justo para w×h (sin pasarse de unos 1280 px de ancho). null si no se pudo. */
    static Bitmap decode(String id, int maxW, int maxH) {
        InputStream in = null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            in = open(id);
            BitmapFactory.decodeStream(in, null, o);
            in.close();
            int ss = 1;
            while (o.outWidth / (ss * 2) >= maxW && o.outHeight / (ss * 2) >= maxH) ss *= 2;
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = ss;
            in = open(id);
            return BitmapFactory.decodeStream(in, null, o2);
        } catch (Throwable e) {
            Guard.log("Mirage: fondo " + id + ": " + e);
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Throwable ignored) { }
        }
    }

    private static InputStream open(String id) throws Exception {
        if (OWN.equals(id)) return new java.io.FileInputStream(ownFile());
        return app.getAssets().open("mirage/" + id + ".jpg");
    }

    /**
     * Fondo de la pantalla del tema: la imagen recortada al centro para llenar w×h, oscurecida según el ajuste. Deja en
     * {@link #blur} la copia chica desenfocada para el vidrio.
     */
    static Bitmap background(int w, int h, boolean light) {
        float k = Math.min(1f, 1280f / Math.max(w, h));
        int bw = Math.max(64, Math.round(w * k)), bh = Math.max(64, Math.round(h * k));
        Bitmap src = decode(wall(), bw, bh);
        if (src == null && !WALLS[0].equals(wall())) src = decode(WALLS[0], bw, bh);
        Bitmap out;
        try {
            out = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        } catch (Throwable e) {
            out = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            out.eraseColor(base(light));
            blur = out;
            return out;
        }
        Canvas c = new Canvas(out);
        c.drawColor(base(light));
        if (src != null) {
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            float sc = Math.max(bw / (float) src.getWidth(), bh / (float) src.getHeight());
            Matrix m = new Matrix();
            m.setScale(sc, sc);
            m.postTranslate((bw - src.getWidth() * sc) / 2f, (bh - src.getHeight() * sc) / 2f);
            c.drawBitmap(src, m, p);
            src.recycle();
        }
        int dim = dimLevel();
        if (dim > 0) c.drawColor(light ? (dim == 1 ? 0x1AFFFFFF : 0x40FFFFFF) : (dim == 1 ? 0x2E000000 : 0x5C000000));
        blur = blurred(out, glassLevel());
        return out;
    }

    /** Copia chica (1/8) del fondo, desenfocada con tres pasadas de un desenfoque de caja. */
    static Bitmap blurred(Bitmap src, int level) {
        int sw = Math.max(16, src.getWidth() / 8), sh = Math.max(16, src.getHeight() / 8);
        Bitmap small;
        try {
            // a mano (y no createScaledBitmap, que puede devolverla sin permiso de escritura)
            small = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
            new Canvas(small).drawBitmap(src, null, new RectF(0, 0, sw, sh), new Paint(Paint.FILTER_BITMAP_FLAG));
        } catch (Throwable e) { return src; }
        int r = level == 0 ? 2 : level == 2 ? 5 : 3;
        boxBlur(small, r, 3);
        return small;
    }

    /** Desenfoque de caja separable (horizontal y vertical) con sumas corridas; los bordes se repiten. */
    static void boxBlur(Bitmap b, int r, int passes) {
        int w = b.getWidth(), h = b.getHeight();
        if (r < 1 || w < 2 || h < 2) return;
        int[] px = new int[w * h], tmp = new int[w * h];
        b.getPixels(px, 0, w, 0, 0, w, h);
        for (int p = 0; p < passes; p++) {
            blurLine(px, tmp, w, h, r, true);
            blurLine(tmp, px, w, h, r, false);
        }
        if (!b.isMutable()) return;
        b.setPixels(px, 0, w, 0, 0, w, h);
    }

    private static void blurLine(int[] in, int[] out, int w, int h, int r, boolean horizontal) {
        int n = horizontal ? w : h, lines = horizontal ? h : w, div = 2 * r + 1;
        for (int l = 0; l < lines; l++) {
            int sa = 0, sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) {
                int c = in[idx(l, Math.max(0, Math.min(n - 1, i)), w, horizontal)];
                sa += c >>> 24; sr += (c >> 16) & 255; sg += (c >> 8) & 255; sb += c & 255;
            }
            for (int i = 0; i < n; i++) {
                out[idx(l, i, w, horizontal)] = ((sa / div) << 24) | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int ci = in[idx(l, Math.min(n - 1, i + r + 1), w, horizontal)];
                int co = in[idx(l, Math.max(0, i - r), w, horizontal)];
                sa += (ci >>> 24) - (co >>> 24);
                sr += ((ci >> 16) & 255) - ((co >> 16) & 255);
                sg += ((ci >> 8) & 255) - ((co >> 8) & 255);
                sb += (ci & 255) - (co & 255);
            }
        }
    }

    private static int idx(int line, int i, int w, boolean horizontal) { return horizontal ? line * w + i : i * w + line; }

    /** Miniatura de un fondo (para la ventana «Fondo» y la galería de temas), guardada mientras la app vive. */
    private static final HashMap<String, Bitmap> THUMBS = new HashMap<String, Bitmap>();
    static Bitmap thumb(String id) {
        String k = OWN.equals(id) ? OWN + ownFile().lastModified() : id;
        Bitmap b = THUMBS.get(k);
        if (b != null && !b.isRecycled()) return b;
        b = decode(id, 240, 140);
        if (b != null) THUMBS.put(k, b);
        return b;
    }

    // ── vidrio ──

    /**
     * Tarjeta de vidrio: su pedazo del fondo desenfocado, un velo con degradado diagonal, el borde de luz y un brillo
     * arriba. holder = la vista que tiene el fondo estirado a su tamaño (el mismo que usa el mapa de Aurora).
     */
    static class Card extends FrameLayout {
        final float s, radius;
        final boolean light;
        private final View holder;
        private final Paint pBlur = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint pFilm = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pTint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pHi = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Matrix m = new Matrix();
        private final int[] la = new int[2], lb = new int[2];
        private final Path path = new Path();
        private Bitmap shaderOf;
        private float tintW = -1, tintH = -1;

        Card(Context c, float scale, float radiusDp, boolean light, View holder) {
            super(c);
            s = scale;
            radius = radiusDp * scale;
            this.light = light;
            this.holder = holder;
            setWillNotDraw(false);
            int lv = glassLevel();
            pFilm.setColor(light ? 0 : (lv == 0 ? 0x14000000 : lv == 2 ? 0x24000000 : 0x1C000000));
            pEdge.setStyle(Paint.Style.STROKE);
            pEdge.setStrokeWidth(Math.max(1f, scale));
            pEdge.setColor(light ? 0xB3FFFFFF : 0x4DFFFFFF);
            pHi.setStyle(Paint.Style.STROKE);
            pHi.setStrokeWidth(Math.max(1f, scale));
        }

        private void ensureShaders(float w, float h) {
            Bitmap b = blur;
            if (b != null && b != shaderOf && !b.isRecycled()) {
                pBlur.setShader(new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                shaderOf = b;
            }
            if (w != tintW || h != tintH) {
                tintW = w; tintH = h;
                // degradado a 140° (de arriba a la izquierda hacia abajo a la derecha), como el diseño
                float vx = 0.643f, vy = 0.766f, len = Math.abs(w * vx) + Math.abs(h * vy);
                float cx = w / 2, cy = h / 2, x0 = cx - vx * len / 2, y0 = cy - vy * len / 2, x1 = cx + vx * len / 2, y1 = cy + vy * len / 2;
                float k = glassLevel() == 0 ? 0.8f : glassLevel() == 2 ? 1.25f : 1f;
                int[] cols = light
                    ? new int[]{Aurora.a(0xFFFFFFFF, Math.min(1, 0.62f * k)), Aurora.a(0xFFFFFFFF, Math.min(1, 0.44f * k)), Aurora.a(0xFFFFFFFF, Math.min(1, 0.52f * k))}
                    : new int[]{Aurora.a(0xFFFFFFFF, 0.24f * k), Aurora.a(0xFFFFFFFF, 0.07f * k), Aurora.a(0xFFFFFFFF, 0.12f * k)};
                pTint.setShader(new LinearGradient(x0, y0, x1, y1, cols, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
                pHi.setShader(new LinearGradient(0, 0, 0, Math.min(h, 16 * s),
                    light ? 0xFFFFFFFF : 0x8CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            }
        }

        /** Pinta el vidrio de esta tarjeta en el lienzo de «target» (esta misma o una que está encima), dentro de shape
         *  (en coordenadas de target). */
        void paintGlass(Canvas c, View target, Path shape, RectF round) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            ensureShaders(w, h);
            target.getLocationInWindow(la);
            getLocationInWindow(lb);
            float dx = lb[0] - la[0], dy = lb[1] - la[1];   // de la tarjeta a target
            if (shaderOf != null && holder != null && holder.getWidth() > 0) {
                int[] lh = new int[2];
                holder.getLocationInWindow(lh);
                m.setScale(holder.getWidth() / (float) shaderOf.getWidth(), holder.getHeight() / (float) shaderOf.getHeight());
                m.postTranslate(lh[0] - la[0], lh[1] - la[1]);
                pBlur.getShader().setLocalMatrix(m);
                draw(c, shape, round, pBlur);
            }
            if (pFilm.getColor() != 0) draw(c, shape, round, pFilm);
            m.setTranslate(dx, dy);
            pTint.getShader().setLocalMatrix(m);
            draw(c, shape, round, pTint);
        }

        private void draw(Canvas c, Path shape, RectF round, Paint p) {
            if (shape != null) c.drawPath(shape, p);
            else c.drawRoundRect(round, radius, radius, p);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            r.set(0, 0, w, h);
            paintGlass(c, this, null, r);
            float e = pEdge.getStrokeWidth() / 2;
            r.set(e, e, w - e, h - e);
            c.drawRoundRect(r, radius - e, radius - e, pEdge);
            r.set(e * 3, e * 3, w - e * 3, h - e * 3);
            c.drawRoundRect(r, radius - e * 3, radius - e * 3, pHi);
        }
    }

    /**
     * Esquinas redondas para lo que va dentro de una tarjeta de vidrio (el mapa o el video del celular): pinta el vidrio
     * de esa tarjeta solo en las cuatro esquinas, por fuera de un rectángulo redondeado. No recibe toques.
     */
    static final class Corners extends View {
        private final Card card;
        private final float rad;
        private final Path path = new Path();
        private final RectF r = new RectF();
        private float pw = -1, ph = -1;

        Corners(Context c, Card card, float radiusPx) {
            super(c);
            this.card = card;
            rad = radiusPx;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (w != pw || h != ph) {
                pw = w; ph = h;
                path.reset();
                path.setFillType(Path.FillType.EVEN_ODD);
                path.addRect(0, 0, w, h, Path.Direction.CW);
                r.set(0, 0, w, h);
                path.addRoundRect(r, rad, rad, Path.Direction.CW);
            }
            card.paintGlass(c, this, path, null);
        }
    }

    /**
     * Sombras suaves de todas las tarjetas, calculadas una vez: rectángulos oscuros en una imagen chica (1/4) que se
     * desenfoca y se dibuja estirada debajo de las tarjetas (en Android 4.1 no hay sombras de verdad sin capas).
     */
    static final class Shadows extends View {
        private final List<RectF> rects = new ArrayList<RectF>();
        private final List<Float> radii = new ArrayList<Float>();
        private final boolean light;
        private final float s;
        private Bitmap bmp;
        private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF dst = new RectF();

        Shadows(Context c, float scale, boolean light) {
            super(c);
            s = scale;
            this.light = light;
        }

        /** Una tarjeta en coordenadas del lienzo (dp del tablero). */
        void add(float x, float y, float w, float h, float radius) {
            rects.add(new RectF(x, y, x + w, y + h));
            radii.add(radius);
            bmp = null;
            invalidate();
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0 || rects.isEmpty()) return;
            if (bmp == null) {
                float q = 0.25f;
                int bw = Math.max(8, Math.round(w * q)), bh = Math.max(8, Math.round(h * q));
                try {
                    bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                } catch (Throwable e) { return; }
                Canvas bc = new Canvas(bmp);
                Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
                sp.setColor(light ? 0x2A1C2030 : 0x66000000);
                float k = s * q, off = 10 * k;
                RectF rr = new RectF();
                for (int i = 0; i < rects.size(); i++) {
                    RectF a = rects.get(i);
                    float rad = radii.get(i) * k;
                    rr.set(a.left * k + 2 * k, a.top * k + off, a.right * k - 2 * k, a.bottom * k + off);
                    bc.drawRoundRect(rr, rad, rad, sp);
                }
                boxBlur(bmp, Math.max(2, Math.round(7 * k)), 3);
            }
            dst.set(0, 0, w, h);
            c.drawBitmap(bmp, null, dst, p);
        }
    }

    // ── reproductor: la carátula detrás y un vidrio que se funde con ella ──

    /**
     * La tarjeta del reproductor entera: la carátula llena la tarjeta y, abajo (vertical) o a la izquierda (horizontal),
     * un vidrio hecho con la misma carátula desenfocada que se funde hacia la carátula nítida, más un velo oscuro para
     * que el texto se lea. Se arma una vez por canción (o al cambiar de tamaño). Sin carátula: un degradado del acento
     * con una nota.
     */
    static final class Cover extends PlayerArt {
        private final boolean horizontal;
        private final float s, radius;
        private final Bitmap note;
        private Bitmap art, comp;
        private Object compOf;
        private int compW, compH, accent;
        private final Paint pComp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint pEdge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final Matrix m = new Matrix();

        Cover(Context c, float scale, Bitmap note, boolean horizontal, float radiusDp, int accent) {
            super(c, scale, note);
            s = scale;
            this.note = note;
            this.horizontal = horizontal;
            this.accent = accent;
            radius = radiusDp * scale;
            pEdge.setStyle(Paint.Style.STROKE);
            pEdge.setStrokeWidth(Math.max(1f, scale));
            pEdge.setColor(0x4DFFFFFF);
        }

        @Override public void setArt(Bitmap b) {
            if (b == art) return;
            art = b;
            invalidate();
        }

        @Override public void setProgress(float p) { }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            Object key = art != null && !art.isRecycled() ? art : (Object) "none";
            if (comp == null || compOf != key || compW != w || compH != h) build(w, h, key);
            if (comp != null) {
                BitmapShader sh = new BitmapShader(comp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                m.setScale(w / (float) comp.getWidth(), h / (float) comp.getHeight());
                sh.setLocalMatrix(m);
                pComp.setShader(sh);
                r.set(0, 0, w, h);
                c.drawRoundRect(r, radius, radius, pComp);
            }
            float e = pEdge.getStrokeWidth() / 2;
            r.set(e, e, w - e, h - e);
            c.drawRoundRect(r, radius - e, radius - e, pEdge);
        }

        private void build(int w, int h, Object key) {
            compOf = key; compW = w; compH = h;
            float k = Math.min(1f, 640f / Math.max(w, h));
            int cw = Math.max(8, Math.round(w * k)), ch = Math.max(8, Math.round(h * k));
            Bitmap src = art != null && !art.isRecycled() ? art : placeholder(cw, ch);
            try {
                if (comp == null || comp.getWidth() != cw || comp.getHeight() != ch) {
                    if (comp != null) comp.recycle();
                    comp = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888);
                }
            } catch (Throwable e) { comp = null; return; }
            Canvas c = new Canvas(comp);
            c.drawColor(0xFF000000);
            Paint fp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            // la carátula nítida, recortada al centro para llenar la tarjeta
            float sc = Math.max(cw / (float) src.getWidth(), ch / (float) src.getHeight());
            Matrix mm = new Matrix();
            mm.setScale(sc, sc);
            mm.postTranslate((cw - src.getWidth() * sc) / 2f, (ch - src.getHeight() * sc) / 2f);
            c.drawBitmap(src, mm, fp);
            // el vidrio: la misma imagen desenfocada, con una máscara que la funde hacia la parte nítida
            Bitmap sm = blurred(comp, 2);
            Bitmap glass;
            try { glass = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888); } catch (Throwable e) { return; }
            Canvas gc = new Canvas(glass);
            gc.drawBitmap(sm, null, new RectF(0, 0, cw, ch), fp);
            if (sm != comp) sm.recycle();
            gc.drawColor(0x1AFFFFFF);
            Paint mask = new Paint();
            mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            if (horizontal) mask.setShader(new LinearGradient(cw * 0.48f, 0, cw * 0.82f, 0, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP));
            else mask.setShader(new LinearGradient(0, ch * 0.34f, 0, ch * 0.62f, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP));
            gc.drawRect(0, 0, cw, ch, mask);
            c.drawBitmap(glass, 0, 0, null);
            glass.recycle();
            // velo oscuro para que el texto blanco se lea
            Paint veil = new Paint(Paint.DITHER_FLAG);
            if (horizontal) veil.setShader(new LinearGradient(0, 0, cw, 0, new int[]{0x730A0614, 0x260A0614, 0x000A0614}, new float[]{0, 0.55f, 1}, Shader.TileMode.CLAMP));
            else veil.setShader(new LinearGradient(0, ch * 0.34f, 0, ch, 0x000A0614, 0x7A0A0614, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, cw, ch, veil);
            if (src != art) src.recycle();
        }

        /** Sin carátula: degradado del acento a un vino oscuro, con la nota en la parte de arriba. */
        private Bitmap placeholder(int w, int h) {
            Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            Paint p = new Paint(Paint.DITHER_FLAG);
            p.setShader(new LinearGradient(0, 0, w, h, accent | 0xFF000000, 0xFF5A1020, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            if (note != null) {
                float sz = Math.min(w, h) * (horizontal ? 0.42f : 0.30f);
                float cx = horizontal ? w * 0.84f : w / 2f, cy = horizontal ? h / 2f : h * 0.26f;
                Paint np = new Paint(Paint.FILTER_BITMAP_FLAG);
                np.setAlpha(210);
                c.drawBitmap(note, null, new RectF(cx - sz / 2, cy - sz / 2, cx + sz / 2, cy + sz / 2), np);
            }
            return b;
        }
    }

    // ── velocímetro: los tres estilos del ajuste «Velocímetro» ──

    /**
     * El aro de StradaOS (de las 8 a las 4) con el avance del color de acento. 2 mixto: el número grande al medio y una
     * aguja corta en el aro; 1 analógico: aguja entera con su eje; 0 digital: el número grande con la unidad. La aguja
     * y el número se acercan a la velocidad nueva cuadro a cuadro (como Gauge y FaroGauge). Llena la vista que le den.
     */
    static final class Speed extends View {
        private static final float START = 150f, SWEEP = 240f, TAU = 0.42f;
        private final float k;
        private int mode = 2, accent, text, muted, track;
        private boolean mph, ok, light;
        private float max = 200, target, val;
        private long last;
        private final Paint pArc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pDot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pTxt = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pBig = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Tach tach = new Tach();

        Speed(Context c, float scale) {
            super(c);
            k = scale;
            pArc.setStyle(Paint.Style.STROKE);
            pArc.setStrokeCap(Paint.Cap.ROUND);
            pBig.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }

        void setTheme(boolean l, int accent, int text, int muted) {
            light = l;
            this.accent = accent;
            this.text = text;
            this.muted = muted;
            track = l ? 0x24000000 : 0x38FFFFFF;
            invalidate();
        }
        void setMode(int m) { mode = m; invalidate(); }
        void setUnit(boolean isMph) { mph = isMph; max = isMph ? 120 : 200; invalidate(); }
        void setRpm(float rpm) { if (tach.set(rpm)) postInvalidateOnAnimation(); }
        void setSpeed(float v, boolean hasFix) {
            ok = hasFix;
            float t = hasFix ? Math.max(0, Math.min(max * 1.05f, v)) : 0;
            if (t == target) { invalidate(); return; }
            target = t;
            if (last == 0) last = SystemClock.uptimeMillis() - 16;
            postInvalidateOnAnimation();
        }

        private boolean step() {
            long now = SystemClock.uptimeMillis();
            float dt = Math.min(0.25f, (now - last) / 1000f);
            last = now;
            float a = 1f - (float) Math.exp(-dt / TAU);
            val += (target - val) * a;
            if (Math.abs(target - val) < 0.05f) { val = target; return false; }
            return true;
        }

        @Override protected void onDraw(Canvas c) {
            boolean moving = step();
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            String num = ok ? String.valueOf(Math.round(val)) : "--";
            String unit = mph ? "mph" : "km/h";
            if (mode == 0) {
                // digital: el número tan grande como quepa, con la unidad pegada abajo a la derecha
                float fs = Math.min(h * 0.92f, w * 0.52f);
                pBig.setTextSize(fs);
                pBig.setColor(text);
                pBig.setTextAlign(Paint.Align.LEFT);
                float nw = pBig.measureText(num);
                pTxt.setTextSize(Math.max(12 * k, fs * 0.2f));
                pTxt.setColor(muted);
                pTxt.setTextAlign(Paint.Align.LEFT);
                float uw = pTxt.measureText(" " + unit);
                if (nw + uw > w) { fs *= w / (nw + uw); pBig.setTextSize(fs); nw = pBig.measureText(num); }
                float base = h / 2 + fs * 0.36f;
                c.drawText(num, 0, base, pBig);
                c.drawText(" " + unit, nw, base, pTxt);
                if (tach.step()) moving = true;
                if (tach.visible()) tach.draw(c, w - h * 0.16f, h * 0.2f, h * 0.14f, 0xFFE5332A, text, muted);
            } else {
                // el aro del diseño: caja de 184×150 alrededor de un círculo de radio 82 centrado en (100, 104)
                float u = Math.min(w / 184f, h / 150f);
                float ox = (w - 184 * u) / 2 - 8 * u, oy = (h - 150 * u) / 2 - 14 * u;
                float cx = ox + 100 * u, cy = oy + 104 * u, r = 82 * u;
                rect.set(cx - r, cy - r, cx + r, cy + r);
                pArc.setStrokeWidth(10 * u);
                pArc.setColor(track);
                c.drawArc(rect, START, SWEEP, false, pArc);
                float frac = Math.max(0, Math.min(1, val / max));
                pArc.setColor(accent);
                if (frac > 0.002f) c.drawArc(rect, START, SWEEP * frac, false, pArc);
                int dotStep = mph ? 10 : 20, lblStep = mph ? 20 : 40;
                pDot.setColor(light ? Aurora.a(text, 0.7f) : 0xFFFFFFFF);
                pTxt.setTextSize(12 * u);
                pTxt.setColor(muted);
                pTxt.setTextAlign(Paint.Align.CENTER);
                for (int v = 0; v <= max; v += dotStep) {
                    double a = Math.toRadians(START + SWEEP * v / max);
                    c.drawCircle(cx + (float) ((r - 16 * u) * Math.cos(a)), cy + (float) ((r - 16 * u) * Math.sin(a)), 2.2f * u, pDot);
                    if (v % lblStep == 0)
                        c.drawText(String.valueOf(v), cx + (float) ((r - 32 * u) * Math.cos(a)), cy + (float) ((r - 32 * u) * Math.sin(a)) + 4 * u, pTxt);
                }
                double na = Math.toRadians(START + SWEEP * frac);
                float ca = (float) Math.cos(na), sa = (float) Math.sin(na);
                pArc.setColor(light ? text : 0xFFFFFFFF);
                pArc.setStrokeWidth(4 * u);
                pBig.setColor(text);
                pBig.setTextAlign(Paint.Align.CENTER);
                pTxt.setTextSize(13 * u);
                if (mode == 2) {
                    c.drawLine(cx + r * 0.50f * ca, cy + r * 0.50f * sa, cx + r * 0.97f * ca, cy + r * 0.97f * sa, pArc);
                    c.drawText(unit, cx, cy - 18 * u, pTxt);
                    pBig.setTextSize(46 * u);
                    c.drawText(num, cx, cy + 22 * u, pBig);
                    if (tach.step()) moving = true;
                    if (tach.visible()) tach.draw(c, cx, cy + 48 * u, 14 * u, 0xFFE5332A, text, muted);
                } else {
                    c.drawLine(cx, cy, cx + r * 0.86f * ca, cy + r * 0.86f * sa, pArc);
                    pDot.setColor(accent);
                    c.drawCircle(cx, cy, 8 * u, pDot);
                    pArc.setStrokeWidth(2.5f * u);
                    pArc.setColor(0xFFFFFFFF);
                    c.drawCircle(cx, cy, 8 * u, pArc);
                    c.drawText(unit, cx, cy + 50 * u, pTxt);
                    if (tach.step()) moving = true;
                    if (tach.visible()) tach.draw(c, cx, cy + 34 * u, 12 * u, 0xFFE5332A, text, muted);
                }
            }
            if (moving) postInvalidateOnAnimation();
        }
    }

    /** Ícono de dos flechas opuestas (⇄): pasa la ventana del celular al otro lado. */
    static final class Swap extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Swap(Context c, int color) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(color);
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), u = Math.min(w, h), cx = w / 2, cy = h / 2;
            float l = cx - u * 0.26f, r = cx + u * 0.26f, a = u * 0.1f, y1 = cy - u * 0.11f, y2 = cy + u * 0.11f;
            p.setStrokeWidth(Math.max(1.5f, u * 0.065f));
            path.reset();
            path.moveTo(l, y1); path.lineTo(r, y1);
            path.moveTo(r - a, y1 - a); path.lineTo(r, y1); path.lineTo(r - a, y1 + a);
            path.moveTo(r, y2); path.lineTo(l, y2);
            path.moveTo(l + a, y2 - a); path.lineTo(l, y2); path.lineTo(l + a, y2 + a);
            c.drawPath(path, p);
        }
    }

    // ── miniatura para la galería de temas ──

    /** Miniatura con el fondo de verdad, la ventana del celular (con el mapa) y las tarjetas de vidrio. */
    static final class Thumb extends View {
        final boolean portrait, light;
        boolean selected;
        private final float s;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pb = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        private final Matrix m = new Matrix();

        Thumb(Context c, float s, boolean portrait, boolean light) {
            super(c);
            this.s = s;
            this.portrait = portrait;
            this.light = light;
        }

        @Override protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            setMeasuredDimension(w, (int) (w * (portrait ? 1.42f : 0.586f)));
        }

        private void glass(Canvas c, float l, float t, float rt, float b, float rad) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(light ? 0x8CFFFFFF : 0x38FFFFFF);
            r.set(l, t, rt, b);
            c.drawRoundRect(r, rad, rad, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1f, s * 0.6f));
            p.setColor(light ? 0xCCFFFFFF : 0x59FFFFFF);
            c.drawRoundRect(r, rad, rad, p);
            p.setStyle(Paint.Style.FILL);
        }

        private void bar(Canvas c, float l, float t, float w, float h, int col) {
            p.setShader(null);
            p.setColor(col);
            r.set(l, t, l + w, t + h);
            c.drawRoundRect(r, h / 2, h / 2, p);
        }

        @Override protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float u = portrait ? w : h, rad = u * 0.06f, crad = u * 0.045f;
            Bitmap wp = thumb(prefs != null ? wall() : WALLS[0]);
            r.set(0, 0, w, h);
            if (wp != null) {
                BitmapShader sh = new BitmapShader(wp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                float sc = Math.max(w / (float) wp.getWidth(), h / (float) wp.getHeight());
                m.setScale(sc, sc);
                m.postTranslate((w - wp.getWidth() * sc) / 2f, (h - wp.getHeight() * sc) / 2f);
                sh.setLocalMatrix(m);
                pb.setShader(sh);
                c.drawRoundRect(r, rad, rad, pb);
                if (light) { p.setShader(null); p.setColor(0x1FFFFFFF); c.drawRoundRect(r, rad, rad, p); }
            } else {
                p.setShader(null);
                p.setColor(base(light));
                c.drawRoundRect(r, rad, rad, p);
            }
            int txt = light ? 0xE615171C : 0xF2FFFFFF, acc = Main.RED;
            float pad = u * 0.035f, gap = u * 0.028f;
            if (!portrait) {
                float ww = w * 0.27f;
                glass(c, pad, pad, pad + ww, h - pad, crad);
                // el mapa dentro de la ventana
                p.setColor(0xFF15181E);
                r.set(pad + gap * 0.6f, pad + gap * 0.6f, pad + ww - gap * 0.6f, h - pad - u * 0.11f);
                c.drawRoundRect(r, crad * 0.7f, crad * 0.7f, p);
                p.setColor(0xFF2A2F38);
                float mx = (r.left + r.right) / 2;
                c.drawRect(r.left, r.top + r.height() * 0.4f, r.right, r.top + r.height() * 0.4f + u * 0.012f, p);
                c.drawRect(mx - u * 0.006f, r.top, mx + u * 0.006f, r.bottom, p);
                p.setColor(acc);
                c.drawCircle(mx, r.top + r.height() * 0.72f, u * 0.018f, p);
                float x0 = pad + ww + gap, x1 = w - pad, cw = x1 - x0;
                float topH = h * 0.22f, dockH = h * 0.13f, midY = pad + topH + gap, midH = h - pad - dockH - gap - midY;
                float c1 = cw * 0.57f;
                glass(c, x0, pad, x0 + c1 - gap / 2, pad + topH, crad);
                bar(c, x0 + gap, pad + topH * 0.28f, c1 * 0.5f, topH * 0.3f, txt);
                bar(c, x0 + gap, pad + topH * 0.68f, c1 * 0.34f, topH * 0.1f, Aurora.a(txt, 0.6f));
                glass(c, x0 + c1 + gap / 2, pad, x1, pad + topH, crad);
                bar(c, x0 + c1 + gap * 1.5f, pad + topH * 0.35f, (cw - c1) * 0.4f, topH * 0.24f, txt);
                float s1 = cw * 0.44f;
                glass(c, x0, midY, x0 + s1 - gap / 2, midY + midH, crad);
                float gr = Math.min(s1 * 0.32f, midH * 0.36f), gcx = x0 + s1 / 2 - gap / 4, gcy = midY + midH * 0.52f;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeWidth(u * 0.018f);
                p.setColor(light ? 0x24000000 : 0x40FFFFFF);
                r.set(gcx - gr, gcy - gr, gcx + gr, gcy + gr);
                c.drawArc(r, 150, 240, false, p);
                p.setColor(acc);
                c.drawArc(r, 150, 70, false, p);
                p.setStyle(Paint.Style.FILL);
                // reproductor: la carátula detrás (degradado del acento) y el vidrio abajo
                float px0 = x0 + s1 + gap / 2;
                p.setShader(new LinearGradient(px0, midY, x1, midY + midH, acc | 0xFF000000, 0xFF5A1020, Shader.TileMode.CLAMP));
                r.set(px0, midY, x1, midY + midH);
                c.drawRoundRect(r, crad, crad, p);
                p.setShader(new LinearGradient(0, midY + midH * 0.35f, 0, midY + midH, 0x00000000, 0x80000000, Shader.TileMode.CLAMP));
                c.drawRoundRect(r, crad, crad, p);
                p.setShader(null);
                bar(c, px0 + gap, midY + midH * 0.62f, (x1 - px0) * 0.5f, midH * 0.07f, 0xF2FFFFFF);
                for (int i = -1; i <= 1; i++) {
                    p.setColor(0xF2FFFFFF);
                    c.drawCircle((px0 + x1) / 2 + i * (x1 - px0) * 0.2f, midY + midH * 0.85f, (i == 0 ? 0.03f : 0.02f) * u, p);
                }
                float dy = h - pad - dockH;
                glass(c, x0, dy, x1, h - pad, crad);
                p.setColor(Aurora.a(txt, 0.85f));
                for (int i = 0; i < 6; i++) c.drawCircle(x0 + cw * (i + 0.5f) / 6, dy + dockH * 0.5f, u * 0.022f, p);
            } else {
                float wh = h * 0.40f;
                glass(c, pad, pad, w - pad, pad + wh, crad);
                p.setColor(0xFF15181E);
                r.set(pad + gap * 0.6f, pad + gap * 0.6f, w - pad - gap * 0.6f, pad + wh - u * 0.1f);
                c.drawRoundRect(r, crad * 0.7f, crad * 0.7f, p);
                p.setColor(acc);
                c.drawCircle(w / 2f, r.top + r.height() * 0.7f, u * 0.025f, p);
                float y = pad + wh + gap, rowH = h * 0.12f, cw = (w - 2 * pad - gap) / 2;
                glass(c, pad, y, pad + cw, y + rowH, crad);
                bar(c, pad + gap, y + rowH * 0.3f, cw * 0.55f, rowH * 0.3f, txt);
                glass(c, pad + cw + gap, y, w - pad, y + rowH, crad);
                float dockH = h * 0.07f, my = y + rowH + gap, mh = h - pad - dockH - gap - my;
                glass(c, pad, my, pad + cw, my + mh, crad);
                p.setShader(new LinearGradient(pad + cw + gap, my, w - pad, my + mh, acc | 0xFF000000, 0xFF5A1020, Shader.TileMode.CLAMP));
                r.set(pad + cw + gap, my, w - pad, my + mh);
                c.drawRoundRect(r, crad, crad, p);
                p.setShader(null);
                glass(c, pad, h - pad - dockH, w - pad, h - pad, crad);
            }
            if (selected) {
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f * s);
                p.setColor(Main.RED);
                r.set(1.25f * s, 1.25f * s, w - 1.25f * s, h - 1.25f * s);
                c.drawRoundRect(r, rad, rad, p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }

    /** Casilla de un fondo en la ventana «Fondo»: la miniatura con un anillo y una palomita si está elegido. */
    static final class Tile extends View {
        private final String id;
        private final float s;
        boolean selected;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pb = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();
        private final Matrix m = new Matrix();
        private final Path chk = new Path();

        Tile(Context c, float s, String id) {
            super(c);
            this.s = s;
            this.id = id;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), rad = 12 * s, in = 3 * s;
            if (w <= 0 || h <= 0) return;
            Bitmap b = thumb(id);
            r.set(in, in, w - in, h - in);
            if (b != null) {
                BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                float sc = Math.max(r.width() / b.getWidth(), r.height() / b.getHeight());
                m.setScale(sc, sc);
                m.postTranslate(r.left + (r.width() - b.getWidth() * sc) / 2f, r.top + (r.height() - b.getHeight() * sc) / 2f);
                sh.setLocalMatrix(m);
                pb.setShader(sh);
                c.drawRoundRect(r, rad, rad, pb);
            } else {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF2A2C33);
                c.drawRoundRect(r, rad, rad, p);
            }
            p.setStyle(Paint.Style.STROKE);
            if (selected) {
                p.setStrokeWidth(3 * s);
                p.setColor(Main.RED);
                r.set(1.5f * s, 1.5f * s, w - 1.5f * s, h - 1.5f * s);
                c.drawRoundRect(r, rad + 1.5f * s, rad + 1.5f * s, p);
                float cr = 11 * s, cx = w - in - 6 * s - cr, cy = in + 6 * s + cr;
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy, cr, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.4f * s);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setStrokeJoin(Paint.Join.ROUND);
                p.setColor(0xFFFFFFFF);
                chk.reset();
                chk.moveTo(cx - cr * 0.42f, cy + cr * 0.02f);
                chk.lineTo(cx - cr * 0.1f, cy + cr * 0.34f);
                chk.lineTo(cx + cr * 0.46f, cy - cr * 0.32f);
                c.drawPath(chk, p);
            } else {
                p.setStrokeWidth(Math.max(1f, s));
                p.setColor(0x59FFFFFF);
                c.drawRoundRect(r, rad, rad, p);
            }
        }
    }
}
