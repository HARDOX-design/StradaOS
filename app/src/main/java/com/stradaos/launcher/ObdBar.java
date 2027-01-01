package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * 2.52 (#105, afwsfsfeng): datos del motor en vivo en la barra de arriba, en todos los temas.
 *
 * Cada dato es una «ficha»: ícono, valor y unidad. Se encienden y se apagan con el botón de la barra (o en Ajustes →
 * Tu vehículo → Escáner OBD-II → Barra de arriba) y el usuario elige hasta {@link #MAX} datos y su orden.
 *
 * Nunca corta un texto: cada ficha reserva el ancho de su valor más largo (así no baila al cambiar los números) y se
 * acomoda al hueco que deja el tema: primero en una fila, achicando un poco la letra si hace falta; si hay alto, en
 * dos filas; y si ni así caben todas (pantallas verticales, la tarjeta del reloj de Mirage), se muestran las que
 * quepan y se van turnando cada pocos segundos, siempre completas.
 */
public class ObdBar extends View implements Obd.Listener {

    /** 2.62 (#152, ELYES): hasta 8 (antes 4). Los que no quepan juntos se turnan, como siempre. */
    static final int MAX = 8;
    /** Los de fábrica: los cuatro que pidió el #105. */
    static final String DEFAULT = "volt,coolant,cons,avg";
    /** Datos que se pueden elegir, en el orden en que salen en Ajustes. */
    static final String[] KEYS = {"volt", "coolant", "cons", "avg", "rpm", "speed", "fuel", "oilt", "intake", "ambient", "load"};

    /** Nombre (en español; se traduce al mostrarlo) de cada dato. */
    static String label(String key) {
        if ("volt".equals(key)) return "Batería";
        if ("coolant".equals(key)) return "Refrigerante";
        if ("cons".equals(key)) return "Consumo instantáneo";
        if ("avg".equals(key)) return "Consumo promedio";
        if ("rpm".equals(key)) return "RPM";
        if ("speed".equals(key)) return "Velocidad";
        if ("fuel".equals(key)) return "Nivel de combustible";
        if ("oilt".equals(key)) return "Aceite del motor";
        if ("intake".equals(key)) return "Aire de admisión";
        if ("ambient".equals(key)) return "Temperatura exterior";
        if ("load".equals(key)) return "Carga del motor";
        Obd.Sensor o = Own.cached(key);          // 2.61: dato propio, con el nombre que le puso el usuario
        return o != null ? o.label : key;
    }

    static String icon(String key) {
        if ("volt".equals(key)) return "battery_charging_full";
        if ("coolant".equals(key)) return "thermostat";
        if ("cons".equals(key) || "avg".equals(key)) return "local_gas_station";
        if ("rpm".equals(key)) return "speed";
        if ("speed".equals(key)) return "directions_car";
        if ("fuel".equals(key)) return "oil_barrel";
        if ("oilt".equals(key)) return "water_drop";
        if ("intake".equals(key)) return "air";
        if ("ambient".equals(key)) return "wb_sunny";
        if ("load".equals(key)) return "tune";
        Obd.Sensor o = Own.cached(key);
        if (o != null) return "°C".equals(o.unit) || "°F".equals(o.unit) ? "thermostat" : "V".equals(o.unit) ? "battery_charging_full"
            : "L".equals(o.unit) || "gal".equals(o.unit) ? "local_gas_station" : "tune";
        return "speed";
    }

    /**
     * 2.62 (#152, ELYES: «las tres temperaturas tienen el mismo termómetro»): los datos propios muestran su nombre corto en
     * vez del ícono, para distinguirlos de un vistazo. Los de fábrica siguen con su ícono. null = va el ícono.
     */
    static String tag(String key) {
        if (oldTags) return null;
        Obd.Sensor o = Own.cached(key);
        if (o == null || o.label == null) return null;
        String n = o.label.trim();
        if (n.length() == 0) return null;
        if (n.length() <= 8) return n;
        int sp = n.indexOf(' ');
        if (sp >= 3 && sp <= 8) return n.substring(0, sp);
        // abreviado con punto («Combust.»), sin partir una pareja de caracteres (emoji)
        int end = Character.isHighSurrogate(n.charAt(6)) ? 6 : 7;
        return n.substring(0, end).trim() + ".";
    }
    static boolean oldTags;   // solo StradaOS Prueba (gancho «obd-nombres:0»): con ícono, como la 2.61

    static Obd.Sensor sensor(String key) {
        if ("volt".equals(key)) return Obd.VOLT;
        if ("coolant".equals(key)) return Obd.COOLANT;
        if ("cons".equals(key)) return Obd.CONSUMPTION;
        if ("avg".equals(key)) return Obd.AVG;
        if ("rpm".equals(key)) return Obd.RPM;
        if ("speed".equals(key)) return Obd.SPEED;
        if ("fuel".equals(key)) return Obd.FUEL;
        if ("oilt".equals(key)) return Obd.OILT;
        if ("intake".equals(key)) return Obd.INTAKE;
        if ("ambient".equals(key)) return Obd.AMBIENT;
        if ("load".equals(key)) return Obd.LOAD;
        return Own.cached(key);
    }

    /** Lo elegido (sin repetidos ni claves viejas, como mucho {@link #MAX}). */
    static List<String> chosen(SharedPreferences p) {
        List<String> out = new ArrayList<String>();
        Own.on(p);                               // que los datos propios estén leídos
        String v = p.getString("obd_bar_items", DEFAULT);
        for (String k : v.split(",")) {
            k = k.trim();
            if (k.length() == 0 || out.contains(k) || sensor(k) == null) continue;
            out.add(k);
            if (out.size() >= MAX) break;
        }
        return out;
    }

    /** Ancho de reserva de cada valor (el más largo que suele tener), para que la ficha no cambie de ancho. */
    private static String template(String key) {
        if ("volt".equals(key) || "cons".equals(key) || "avg".equals(key)) return "88,8";
        if ("rpm".equals(key)) return "8888";
        if ("ambient".equals(key)) return "-88";
        Obd.Sensor o = Own.cached(key);
        if (o != null) {
            String a = o.fmt(o.min).replaceAll("[0-9]", "8"), b = o.fmt(o.max).replaceAll("[0-9]", "8");
            return a.length() > b.length() ? a : b;
        }
        return "888";
    }

    // ── lo que se muestra ──
    private final float k;
    private final List<String> keys = new ArrayList<String>();
    private int text, muted;
    private boolean twoRows;
    private final Paint val = new Paint(Paint.ANTI_ALIAS_FLAG), unit = new Paint(Paint.ANTI_ALIAS_FLAG),
        ic = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG),
        bgP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Rect src = new Rect();
    private int bg;
    private static final HashMap<String, Bitmap> ICONS = new HashMap<String, Bitmap>();
    private String sig = "";
    private Runnable tap, hold;

    // ── acomodo calculado (se rehace al cambiar el tamaño o los datos) ──
    private int rows = 1, perPage = 0, page = 0;
    private float scale = 1f;
    private float[] chipW;
    private long pageAt;
    private int laidW = -1, laidH = -1;
    private String laidKeys = "";

    public ObdBar(Context c, float k) {
        super(c);
        this.k = k;
        val.setTypeface(Typeface.DEFAULT_BOLD);
        unit.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));   // #152: la unidad menos delgada (Android 5+; antes, la normal)
        line.setStrokeWidth(Math.max(1, k));
        setColors(Main.TEXT, Main.MUTED);
        setClickable(true);
        reload();
    }

    /** Colores del tema: el del texto principal y el de los textos suaves (la fecha, por ejemplo). */
    ObdBar setColors(int text, int muted) {
        this.text = text;
        this.muted = muted;
        line.setColor((muted & 0x00FFFFFF) | 0x40000000);
        invalidate();
        return this;
    }

    /** Fondo de píldora detrás de las fichas (0 = sin fondo, como el clima de la barra). */
    ObdBar setPill(int color) { bg = color; invalidate(); return this; }

    /** Permite dos filas si el alto alcanza (la tarjeta del reloj de Mirage). */
    ObdBar setTwoRows(boolean v) { twoRows = v; laidW = -1; invalidate(); return this; }

    ObdBar setActions(Runnable tap, Runnable hold) { this.tap = tap; this.hold = hold; return this; }

    /** Vuelve a leer qué datos mostrar (después de cambiarlos en Ajustes). */
    void reload() {
        keys.clear();
        keys.addAll(chosen(getContext().getSharedPreferences("launcher", Context.MODE_PRIVATE)));
        laidW = -1;
        page = 0;
        invalidate();
    }

    int count() { return keys.size(); }
    /** Cuántas fichas se ven a la vez (las demás van por turnos). */
    int shownCount() { return perPage; }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        Obd.addListener(this);
        removeCallbacks(tick);
        postDelayed(tick, 1000);
    }

    @Override protected void onDetachedFromWindow() {
        Obd.removeListener(this);
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    /** Cada segundo: datos viejos (el escáner se calló) y el turno de las fichas que no caben juntas. */
    private final Runnable tick = new Runnable() { public void run() {
        if (getVisibility() == VISIBLE && getWidth() > 0) {
            if (perPage > 0 && perPage < keys.size() && SystemClock.elapsedRealtime() - pageAt > 4000) {
                pageAt = SystemClock.elapsedRealtime();
                page = (page + 1) % pages();
                invalidate();
            } else onObd();
        }
        postDelayed(this, 1000);
    }};

    private int pages() { return perPage <= 0 ? 1 : (keys.size() + perPage - 1) / perPage; }

    @Override public void onObd() {
        StringBuilder b = new StringBuilder();
        for (String key : keys) b.append(value(key)).append(unitOf(key)).append(level(key)).append('|');
        String s2 = b.toString();
        if (!s2.equals(sig)) { sig = s2; invalidate(); }
    }

    // ── valores ──

    private static boolean live() { return Obd.running() && Obd.status == Obd.LIVE; }

    private static boolean fresh(Obd.Sensor s) {
        return s.has() && s.at > 0 && SystemClock.elapsedRealtime() - s.at < (s.own ? 30000 : 10000);   // los propios se leen de a uno
    }

    /** El consumo instantáneo: en L/100 km (o mpg) andando; detenido, lo que gasta por hora. */
    private static Obd.Sensor consNow() {
        boolean moving = fresh(Obd.SPEED) && Obd.SPEED.value > 3;
        if (moving && fresh(Obd.CONSUMPTION)) return Obd.CONSUMPTION;
        if (fresh(Obd.FUEL_H)) return Obd.FUEL_H;
        return Obd.CONSUMPTION;
    }

    private static Obd.Sensor shown(String key) { return "cons".equals(key) ? consNow() : sensor(key); }

    static String value(String key) {
        Obd.Sensor s = shown(key);
        if (s == null || !live()) return "—";
        if (s == Obd.AVG ? !s.has() : !fresh(s)) return "—";
        return s.text();
    }

    static String unitOf(String key) {
        Obd.Sensor s = shown(key);
        if (s == null) return "";
        String u = s.dunit();
        return "L/100 km".equals(u) ? "L/100km" : u;
    }

    private static int level(String key) {
        Obd.Sensor s = shown(key);
        return s == null || !live() ? Obd.OK : s.level;
    }

    /** «14,1 V · 88 °C · …»: lo que se ve, en una línea (vista previa de Ajustes y pruebas). */
    String summary() {
        StringBuilder b = new StringBuilder();
        for (String key : keys) {
            if (b.length() > 0) b.append(" · ");
            b.append(value(key)).append(' ').append(unitOf(key));
        }
        return b.toString();
    }

    // ── medidas ──

    private float vSize(float sc) { return (rows == 2 ? 14 : 16) * k * sc; }

    private Bitmap bmp(String name) {
        Bitmap b = ICONS.get(name);
        if (b == null && !ICONS.containsKey(name)) {
            try {
                java.io.InputStream in = getContext().getAssets().open("ic/" + name + ".png");
                b = BitmapFactory.decodeStream(in);
                in.close();
            } catch (Throwable ignored) { }
            ICONS.put(name, b);
        }
        return b;
    }

    /** Ancho de una ficha con la escala dada: ícono, valor (lo más ancho entre la reserva y el de ahora) y unidad. */
    private float chipWidth(String key, float sc) {
        float vs = vSize(sc);
        val.setTextSize(vs);
        unit.setTextSize(vs * 0.72f);
        float vw = Math.max(val.measureText(template(key)), val.measureText(value(key)));
        if ("avg".equals(key)) vw += val.measureText("Ø") * 0.8f + vs * 0.15f;
        String u = unitOf(key);
        // la unidad más larga que puede tener (el consumo instantáneo cambia entre L/100 km y L/h)
        float uw = unit.measureText(u);
        if ("cons".equals(key)) {
            uw = Math.max(uw, unit.measureText(Obd.FUEL_H.dunit()));
            uw = Math.max(uw, unit.measureText(Obd.CONSUMPTION.dunit().replace("L/100 km", "L/100km")));
        }
        return headWidth(key, vs) + vs * 0.3f + vw + (uw > 0 ? vs * 0.22f + uw : 0);
    }

    /** Lo que va antes del valor: el ícono o, en un dato propio, su nombre corto (con la letra de la unidad). */
    private float headWidth(String key, float vs) {
        String t = tag(key);
        if (t == null) return vs * 1.05f;
        unit.setTextSize(vs * 0.72f);
        return unit.measureText(t);
    }

    private float gap(float sc) { return 22 * k * sc; }

    private float padX() { return bg != 0 ? 12 * k : 2 * k; }

    /** Cuánto ocupa todo junto (en una fila o en dos) con la escala dada; los anchos quedan en chipW. */
    private float total(List<String> ks, float sc, int nRows) {
        int n = ks.size();
        if (n == 0) return 0;
        chipW = new float[n];
        for (int i = 0; i < n; i++) chipW[i] = chipWidth(ks.get(i), sc);
        if (nRows == 1) {
            float t = 0;
            for (float w : chipW) t += w;
            return t + gap(sc) * (n - 1) + 2 * padX();
        }
        int cols = (n + 1) / 2;
        float t = 0;
        for (int c = 0; c < cols; c++) {
            float w = chipW[c];
            if (c + cols < n) w = Math.max(w, chipW[c + cols]);
            t += w;
        }
        return t + gap(sc) * (cols - 1) + 2 * padX();
    }

    /** Decide la fila (o filas), la escala y cuántas fichas van a la vez. */
    private void layoutChips() {
        int W = getWidth(), H = getHeight();
        StringBuilder names = new StringBuilder();
        for (String key : keys) names.append(tag(key)).append('|');
        String kk = keys.toString() + names + Units.summary();
        if (W == laidW && H == laidH && kk.equals(laidKeys)) return;
        laidW = W; laidH = H; laidKeys = kk;
        perPage = keys.size();
        page = 0;
        // #152 (2.55): más grande y legible donde hay espacio (hasta 1,4 veces); si no cabe, como antes
        float[] scales = {1.4f, 1.3f, 1.2f, 1.1f, 1f, 0.92f, 0.85f, 0.78f};
        // 2.62: con más de 4 datos, dos filas en cualquier tema si el alto alcanza; con 4 o menos queda como estaba
        boolean canTwo = twoRows && H >= 44 * k && keys.size() > 1 || keys.size() > 4 && H >= 28 * k;
        for (int nr = 1; nr <= (canTwo ? 2 : 1); nr++) {
            rows = nr;
            // en una fila, la letra no puede pasar del alto de la barra
            for (float sc : scales) {
                if (vSize(sc) * (nr == 2 ? 2.5f : 1.25f) > H) continue;
                if (total(keys, sc, nr) <= W) { scale = sc; return; }
            }
        }
        // no caben todas: las que quepan, por turnos (con la letra más chica que se permite)
        rows = canTwo ? 2 : 1;
        scale = scales[scales.length - 1];
        while (rows == 2 && vSize(scale) * 2.5f > H && scale > 0.6f) scale -= 0.04f;
        for (int n = keys.size() - 1; n >= 1; n--) {
            float worst = 0;
            for (int start = 0; start < keys.size(); start += n) {
                List<String> sub = keys.subList(start, Math.min(keys.size(), start + n));
                worst = Math.max(worst, total(sub, scale, rows == 2 && sub.size() > 1 ? 2 : 1));
            }
            if (worst <= W) { perPage = n; pageAt = SystemClock.elapsedRealtime(); return; }
        }
        perPage = 1;
        pageAt = SystemClock.elapsedRealtime();
    }

    // ── dibujo ──

    @Override protected void onDraw(Canvas c) {
        if (keys.isEmpty() || getWidth() <= 0) return;
        layoutChips();
        List<String> ks = keys;
        if (perPage < keys.size()) {
            int from = Math.min(keys.size() - 1, page * perPage);
            ks = keys.subList(from, Math.min(keys.size(), from + perPage));
        }
        int nRows = rows == 2 && ks.size() > 1 ? 2 : 1;
        float tw = total(ks, scale, nRows);
        float W = getWidth(), H = getHeight();
        float x0 = (W - tw) / 2f;
        if (bg != 0) {
            bgP.setColor(bg);
            float ph = nRows == 2 ? H : Math.min(H, vSize(scale) * 2.1f);
            rf.set(x0, (H - ph) / 2f, x0 + tw, (H + ph) / 2f);
            c.drawRoundRect(rf, ph / 2f, ph / 2f, bgP);
        }
        float vs = vSize(scale);
        int n = ks.size();
        if (nRows == 1) {
            float x = x0 + padX();
            for (int i = 0; i < n; i++) {
                if (i > 0) {
                    float lx = x - gap(scale) / 2f;
                    c.drawLine(lx, H / 2f - vs * 0.55f, lx, H / 2f + vs * 0.55f, line);
                }
                drawChip(c, ks.get(i), x, H / 2f, vs, chipW[i]);
                x += chipW[i] + gap(scale);
            }
        } else {
            int cols = (n + 1) / 2;
            float x = x0 + padX();
            for (int col = 0; col < cols; col++) {
                float w = chipW[col];
                if (col + cols < n) w = Math.max(w, chipW[col + cols]);
                if (col > 0) {
                    float lx = x - gap(scale) / 2f;
                    c.drawLine(lx, H * 0.18f, lx, H * 0.82f, line);
                }
                drawChip(c, ks.get(col), x, H * 0.27f, vs, w);
                if (col + cols < n) drawChip(c, ks.get(col + cols), x, H * 0.73f, vs, w);
                x += w + gap(scale);
            }
        }
    }

    private void drawChip(Canvas c, String key, float x, float cy, float vs, float w) {
        float is = headWidth(key, vs);
        String tg = tag(key);
        Bitmap b = tg == null ? bmp(icon(key)) : null;
        if (tg != null) {
            unit.setTextSize(vs * 0.72f);
            unit.setColor(muted);
            val.setTextSize(vs);
            Paint.FontMetrics um = val.getFontMetrics();
            c.drawText(tg, x, cy - (um.ascent + um.descent) / 2f, unit);
        }
        if (b != null) {
            src.set(0, 0, b.getWidth(), b.getHeight());
            rf.set(x, cy - is / 2f, x + is, cy + is / 2f);
            ic.setColorFilter(new PorterDuffColorFilter(muted, PorterDuff.Mode.SRC_IN));
            c.drawBitmap(b, src, rf, ic);
        }
        float tx = x + is + vs * 0.3f;
        int lv = level(key);
        val.setTextSize(vs);
        unit.setTextSize(vs * 0.72f);
        Paint.FontMetrics fm = val.getFontMetrics();
        float base = cy - (fm.ascent + fm.descent) / 2f;
        String v = value(key);
        if ("avg".equals(key)) {
            val.setColor(muted);
            c.drawText("Ø", tx, base, val);
            tx += val.measureText("Ø") * 0.8f + vs * 0.15f;
        }
        val.setColor("—".equals(v) ? muted : lv == Obd.CRIT ? ObdDialogs.DANGER : lv == Obd.WARN ? ObdDialogs.AMBER : text);
        c.drawText(v, tx, base, val);
        tx += val.measureText(v) + vs * 0.22f;
        String u = unitOf(key);
        if (u.length() > 0) {
            unit.setColor(muted);
            c.drawText(u, tx, base, unit);
        }
    }

    // ── toques: tocar abre el panel del vehículo; sostener, los ajustes de la barra ──
    private float downX, downY;
    private boolean held;

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY(); held = false;
                removeCallbacks(holdR);
                postDelayed(holdR, 600);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (Math.abs(e.getX() - downX) > 12 * k || Math.abs(e.getY() - downY) > 12 * k) removeCallbacks(holdR);
                return true;
            case MotionEvent.ACTION_UP:
                removeCallbacks(holdR);
                if (!held && tap != null) tap.run();
                return true;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(holdR);
                return true;
        }
        return super.onTouchEvent(e);
    }

    private final Runnable holdR = new Runnable() { public void run() { held = true; if (hold != null) hold.run(); } };

    /** Para el lector de pantalla: los datos como texto. */
    @Override public CharSequence getContentDescription() { return summary(); }
}
