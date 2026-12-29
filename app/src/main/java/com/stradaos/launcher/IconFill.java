package com.stradaos.launcher;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;

/**
 * 2.60 (sashabeep, Reddit): «Llenar el círculo con el ícono». En la barra clásica cada app va en un círculo y su ícono,
 * cuando trae fondo, se veía como un cuadrado pequeño adentro. Con la opción encendida ese fondo llega hasta el borde.
 * Los íconos sin fondo (una silueta suelta) no se tocan: make devuelve null y quedan como siempre.
 */
final class IconFill {
    private IconFill() { }

    /** El ícono recortado en círculo, de px por px, o null si no tiene un fondo que llene el círculo. */
    static Bitmap make(Drawable d, int px) {
        if (d == null || px <= 0) return null;
        px = Math.max(48, Math.min(256, px));
        try {
            Bitmap b = Build.VERSION.SDK_INT >= 26 ? N.layers(d, px) : null;
            if (b == null) b = plain(d, px);
            Rect box = plate(b);
            return box == null ? null : circle(b, box, px);
        } catch (Throwable e) {   // también sin memoria: se queda el ícono de siempre
            return null;
        }
    }

    private static Bitmap plain(Drawable d, int px) {
        int iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight(), w = px, h = px;
        if (iw > 0 && ih > 0 && iw != ih) { if (iw > ih) h = Math.max(1, px * ih / iw); else w = Math.max(1, px * iw / ih); }
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        paint(d, new Canvas(b), (px - w) / 2, (px - h) / 2, w, h);
        return b;
    }

    private static void paint(Drawable d, Canvas c, int x, int y, int w, int h) {
        Rect old = d.copyBounds();
        d.setBounds(x, y, x + w, y + h);
        d.draw(c);
        d.setBounds(old);
    }

    /** El recuadro del fondo del ícono (sin el margen transparente ni la sombra), o null si es una silueta suelta. */
    static Rect plate(Bitmap b) {
        int n = b.getWidth(), l = n, t = n, r = -1, m = -1;
        int[] p = new int[n * n];
        b.getPixels(p, 0, n, 0, 0, n, n);
        for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) if ((p[y * n + x] >>> 24) >= 160) {
            if (x < l) l = x;
            if (x > r) r = x;
            if (y < t) t = y;
            if (y > m) m = y;
        }
        int w = r - l + 1, h = m - t + 1;
        if (w < n / 2 || h < n / 2 || Math.max(w, h) > 1.15f * Math.min(w, h)) return null;
        // ¿el círculo que cabe en el recuadro está lleno?
        int in = 0, full = 0;
        float cx = l + w / 2f, cy = t + h / 2f, rx = w / 2f, ry = h / 2f;
        for (int y = t; y <= m; y++) for (int x = l; x <= r; x++) {
            float dx = (x + 0.5f - cx) / rx, dy = (y + 0.5f - cy) / ry;
            if (dx * dx + dy * dy > 0.95f) continue;
            in++;
            if ((p[y * n + x] >>> 24) >= 160) full++;
        }
        return full >= in * 0.97f ? new Rect(l, t, r + 1, m + 1) : null;
    }

    private static Bitmap circle(Bitmap b, Rect box, int px) {
        Bitmap o = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix m = new Matrix();
        m.setTranslate(-box.left, -box.top);
        m.postScale(px / (float) box.width(), px / (float) box.height());
        sh.setLocalMatrix(m);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(sh);
        new Canvas(o).drawCircle(px / 2f, px / 2f, px / 2f, p);
        return o;
    }

    /** Android 8+: el ícono adaptable trae el fondo aparte y más grande; así llena el círculo sin estirarse. */
    @TargetApi(26)
    private static final class N {
        static Bitmap layers(Drawable d, int px) {
            if (!(d instanceof android.graphics.drawable.AdaptiveIconDrawable)) return null;
            android.graphics.drawable.AdaptiveIconDrawable a = (android.graphics.drawable.AdaptiveIconDrawable) d;
            if (a.getBackground() == null) return null;
            Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            int more = px / 4;   // de las 108 partes del dibujo se ven las 72 del centro
            paint(a.getBackground(), c, -more, -more, px + 2 * more, px + 2 * more);
            if (a.getForeground() != null) paint(a.getForeground(), c, -more, -more, px + 2 * more, px + 2 * more);
            return b;
        }
    }
}
