package com.stradaos.launcher;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

import java.util.Locale;

/**
 * Las dos ventanas de Halo (2.57): dos apps a la vez, cada una calzada en el hueco de su tarjeta. Probado el 24 dic. 2026 en
 * emuladores de Android 9 a 17, en el S23 Ultra y en la Huawei TGR-W09 (pantalla «Prueba dos apps»).
 *
 * Android no deja animar la ventana de otra app ni esconder bien una sola. Por eso todo cambio es igual: StradaOS se pone
 * delante de las dos (hide), las tarjetas se mueven con su tapa (Host.moved) y vuelven encima solo las que deben verse (show),
 * de a una: MapWin.learn averigua el número de cada ventana encerrándolo entre dos marcas.
 */
final class HaloWin {
    interface Host {
        /** El hueco de la tarjeta en píxeles de la pantalla, o null si no cabe. */
        Rect hole(int k);
        /** La app de esa tarjeta si debe verse ahora, o null. */
        String want(int k);
        /** El inicio está a la vista, sin nada de StradaOS encima. */
        boolean live();
        /** Un diálogo de StradaOS está encima (no se puede medir si las ventanas siguen a la vista). */
        boolean covered();
        void moved();
        void focus(boolean ours);
        /** Se abrió a pantalla completa: esta pantalla no deja ventanas, o esa app no las acepta. */
        void failed(int k);
        /** La ventana lleva un buen rato puesta con StradaOS detrás: esta pantalla sí puede. */
        void works();
        /** Ya estaba abierta por fuera de StradaOS y Android no deja moverla. */
        void tell(String pkg);
    }

    static final int MOVE = 450;
    /** Cuánto debe durar una ventana para dar por hecho que la pantalla puede (Android tarda hasta 10 s en avisar que la app tapó todo). */
    static final int PROVED = 15000;
    private static final int SDK = Build.VERSION.SDK_INT;
    private static final String TAG = "StradaHalo";

    private final Activity a;
    private final Handler h;
    private final Host o;
    private final boolean[] shown = {false, false};
    private final String[] pkg = {null, null};      // lo que hay en cada hueco
    private final Rect[] sent = {null, null};
    private final long[] openAt = {0, 0};
    private final boolean[] out = {false, false};   // quedó sacada por la esquina
    private boolean busy, again, againMove, started = true, top = true, full, dead;
    private int tries, form = -1;
    private long otherAt, homeAt;
    private MapSeen seen;

    HaloWin(Activity a, Handler h, Host o) { this.a = a; this.h = h; this.o = o; }

    boolean any() { return shown[0] || shown[1]; }
    boolean shown(int k) { return shown[k]; }
    boolean busy() { return busy; }

    /** Deja las ventanas como deben estar. move: además cambiaron las tarjetas. */
    void sync(boolean move) {
        if (dead) return;
        if (busy) { again = true; againMove |= move; return; }
        boolean live = started && o.live(), hide = any() && (move || !live || changed());
        boolean show = live && missing();
        if (!move && !hide && !show) return;
        busy = true;
        tries = 0;
        if (hide) hide(0, move); else after(move);
    }

    /** Algo a la vista ya no corresponde (otra app, otro hueco, o esa tarjeta se escondió). */
    private boolean changed() {
        for (int k = 0; k < 2; k++) if (shown[k]) {
            String w = o.want(k);
            if (w == null || !w.equals(pkg[k]) || !same(o.hole(k), sent[k])) return true;
        }
        return false;
    }
    private static boolean same(Rect x, Rect y) { return x != null && y != null && Math.abs(x.left - y.left) + Math.abs(x.top - y.top) + Math.abs(x.right - y.right) + Math.abs(x.bottom - y.bottom) < 8; }
    private boolean missing() { for (int k = 0; k < 2; k++) if (!shown[k] && o.want(k) != null && o.hole(k) != null) return true; return false; }

    private void after(boolean move) {
        if (dead) return;
        if (!move) { show(0); return; }
        o.moved();
        h.postDelayed(new Runnable() { public void run() { if (!dead) show(0); } }, MOVE + 60);
    }

    private void done() {
        busy = false;
        Log.i(TAG, "listo 1=" + (shown[0] ? sent[0].toShortString() : "no") + " 2=" + (shown[1] ? sent[1].toShortString() : "no"));
        final boolean back = shown[0] && out[0] || shown[1] && out[1];
        for (int k = 0; k < 2; k++) if (shown[k]) out[k] = false;
        if (back && SDK >= 31) h.postDelayed(new Runnable() { public void run() {
            // Android 12 a 14 a veces pierde el pedido de traerla desde la esquina: se repite (si ya está en su lugar, no se nota)
            if (!dead && !busy && started && o.live()) for (int k = 0; k < 2; k++) if (shown[k]) MapWin.move(a, pkg[k], sent[k], form());
        } }, 500);
        if (again) { boolean m = againMove; again = againMove = false; sync(m); }
    }

    // ── esconder ──

    /** Marcas donde las ventanas libres flotan siempre encima (las mismas de Cristal). */
    private static boolean floats() {
        return (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(Locale.US)
            .matches(".*(samsung|xiaomi|redmi|poco|oppo|realme|oneplus|vivo|iqoo|huawei|honor|tecno|infinix|nubia|meizu).*");
    }

    /**
     * Huawei y Honor con Android 10 a 14: por la esquina. Pasándolas a pantalla completa la ventana hacía movimientos raros al
     * esconderse (TGR-W09, 24 dic.); Andrés comparó las dos formas y por la esquina se ve mejor. Si no alcanza, lo de siempre.
     */
    private static boolean cornerFirst() {
        return SDK >= 29 && SDK < 35 && (Build.MANUFACTURER + Build.BRAND).toLowerCase(Locale.US).matches(".*(huawei|honor).*");
    }

    /** how: 0 a pantalla completa detrás, 1 pidiéndola otra vez, 2 por la esquina, -1 lo que diga la marca. */
    private void hide(final int how, final boolean move) {
        o.focus(true);
        MapWin.cover(a);
        int m = !floats() && SDK >= 29 && SDK < 35 || cornerFirst() && tries == 0 ? 2 : floats() || tries > 0 ? how : -1;
        for (int k = 0; k < 2; k++) if (m >= 0 && pkg[k] != null && sent[k] != null) {
            if (m == 2) MapWin.corner(a, pkg[k], form()); else MapWin.full(a, pkg[k], m == 1);
            out[k] = m == 2;
        }
        full = m == 0 || m == 1;
        if (m >= 0) MapWin.cover(a);
        Log.i(TAG, "esconder, forma " + m);
        h.postDelayed(new Runnable() { public void run() {
            if (dead) return;
            boolean still = started && (SDK >= 35 && seen != null && seen.seen >= 0 ? !o.covered() && seen.seen == 0 : SDK >= 29 && !top);
            if (still && tries < 4) { tries++; hide(tries == 3 ? 2 : tries % 2, move); return; }
            if (still) Guard.log("Halo: las ventanas siguen a la vista (" + Build.MANUFACTURER + ", API " + SDK + ")");
            shown[0] = shown[1] = false;
            after(move);
        } }, tries == 0 ? 350 : 600);
    }

    // ── mostrar ──

    private int form() {
        if (form < 0) form = !MapWin.feature(a) && (Build.MANUFACTURER + Build.BRAND).toLowerCase(Locale.US).matches(".*(huawei|honor).*") ? MapWin.HUAWEI : MapWin.FREE;
        return form;
    }

    private void show(final int k) {
        if (dead) return;
        if (k > 1) { done(); return; }
        final String p = started && o.live() ? o.want(k) : null;
        final Rect r = p == null ? null : o.hole(k);
        if (r == null || shown[k]) { show(k + 1); return; }
        o.focus(false);
        watch();
        final boolean first = !p.equals(pkg[k]) || sent[k] == null || !MapWin.known(a, p);
        final int before = first ? MapWin.mark(a) : 0;
        String e = first ? MapWin.open(a, p, r, form()) : MapWin.move(a, p, r, form());
        pkg[k] = p;
        sent[k] = r;
        shown[k] = e == null;
        final long at = openAt[k] = first ? SystemClock.elapsedRealtime() : 0;   // una que solo se devuelve ya se sabe que acepta ventana
        if (first && e == null) h.postDelayed(new Runnable() { public void run() {
            if (!dead && started && shown[k] && p.equals(pkg[k]) && openAt[k] == at) o.works();
        } }, PROVED);
        Log.i(TAG, (first ? "abrir " : "devolver ") + p + " en " + r.toShortString() + (e == null ? "" : " ERROR " + e));
        // Android 12: el primer pedido la saca de pantalla completa con el tamaño viejo; el segundo la pone en su hueco
        final boolean twice = !first && full && SDK < 34;
        if (twice) h.postDelayed(new Runnable() { public void run() { if (!dead && shown[k] && r == sent[k]) MapWin.move(a, p, r, form()); } }, 120);
        h.postDelayed(new Runnable() { public void run() {
            if (dead) return;
            if (first) {
                int l = MapWin.learn(a, p, before);
                boolean known = MapWin.known(a, p);
                Log.i(TAG, "tarea " + l + " " + MapWin.tasks(a, p));
                if (!known) o.tell(p);
                else if (shown[k] && (SDK < 31 || l < 1 || !started)) MapWin.move(a, p, r, form());
            }
            show(k + 1);
        } }, first ? 1500 : twice ? 260 : 160);
    }

    /** Android 15+: medir si las ventanas siguen a la vista. */
    private void watch() {
        if (SDK < 35) return;
        if (seen == null) seen = new MapSeen(a, new Runnable() { public void run() { } });
        seen.start(a.getWindow().getDecorView().getWindowToken(), h);
    }

    // ── lo que avisa Main ──

    /** Tocaron la tapa: la app no está encima (la cerraron con su X). Se abre otra vez. */
    void reopen(int k) {
        if (busy) return;
        shown[k] = false;
        sent[k] = null;
        sync(true);
    }

    void onStart() { started = true; }

    void onStop() {
        started = false;
        if (!any() || busy && !recent()) { if (!busy) clear(); return; }
        long t = SystemClock.elapsedRealtime();
        boolean on = true;
        try { on = ((android.os.PowerManager) a.getSystemService(android.content.Context.POWER_SERVICE)).isScreenOn(); } catch (Throwable ignored) { }
        for (int k = 0; k < 2; k++) if (on && shown[k] && openAt[k] > 0 && t - openAt[k] < 5000 && otherAt < openAt[k] && homeAt < openAt[k]) {
            Log.i(TAG, "pantalla completa: " + pkg[k]);
            shown[k] = false; sent[k] = null;
            o.failed(k);
            break;
        }
        clear();
    }
    private boolean recent() { long t = SystemClock.elapsedRealtime(); return t - Math.max(openAt[0], openAt[1]) < 5000; }
    private void clear() { shown[0] = shown[1] = false; o.focus(true); }

    void onTop(boolean t) { top = t; }

    /** Android 9: cada toque en StradaOS manda las ventanas detrás; se vuelven a traer. */
    private final Runnable back = new Runnable() { public void run() {
        if (busy || dead) return;
        for (int k = 0; k < 2; k++) if (shown[k]) MapWin.move(a, pkg[k], sent[k], form());
    } };
    void onTouchUp() { if (SDK < 29 && any()) { h.removeCallbacks(back); h.postDelayed(back, 80); } }

    /** El botón Inicio trae StradaOS al frente y tapa las ventanas: se devuelven. */
    void onHome() {
        homeAt = SystemClock.elapsedRealtime();
        if (any()) h.postDelayed(new Runnable() { public void run() {
            if (busy || dead || !any()) return;
            if (!o.live() || changed()) { sync(false); return; }   // además se abrió algo de StradaOS: se esconden de verdad
            for (int k = 0; k < 2; k++) if (shown[k]) MapWin.move(a, pkg[k], sent[k], form());
        } }, 300);
    }

    /** StradaOS va a abrir otra app a pantalla completa: donde las ventanas flotan, quedarían encima de ella. */
    void leaving(Intent i) {
        otherAt = SystemClock.elapsedRealtime();
        // las que quedaron por la esquina también: dejarían su puntica sobre la app que se abre
        if (floats()) for (int k = 0; k < 2; k++) if (shown[k] || out[k]) { MapWin.full(a, pkg[k], false); out[k] = false; full = true; }
        if (any()) clear();
    }

    void kill() {
        dead = true;
        if (any() || floats() && (out[0] || out[1])) { MapWin.cover(a); if (floats()) { for (int k = 0; k < 2; k++) if (shown[k] || out[k]) MapWin.full(a, pkg[k], false); MapWin.cover(a); } }
        shown[0] = shown[1] = false;
        o.focus(true);
        if (seen != null) seen.stop();
    }
}
