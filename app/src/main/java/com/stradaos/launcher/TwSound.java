package com.stradaos.launcher;

import android.content.Context;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.Message;
import android.os.SystemClock;

import java.lang.reflect.Method;

/**
 * 2.63 (#183, reporte y mediciones de jaheaga: Topway TS10S, Android 12): la canción del celular se ve en la tarjeta pero no se
 * oye hasta abrir la pestaña de música de {@code com.tw.bt}. SOPORTE A ESAS PANTALLAS: solo con com.tw.bt de los que contestan
 * la canción (ver {@link Tw}), y solo si la pantalla dice que NO hay ninguna fuente de sonido puesta.
 *
 * Cómo lo hace la propia com.tw.bt (leída de las exportaciones): con la clase del sistema {@code android.tw.john.TWUtil} escucha
 * el aviso 769 (qué fuente suena: 0 ninguna, 1 radio, 3 música, 8 Bluetooth), lo pregunta con (769, 255) y pide la suya con
 * (40465, 192, 8). Aquí se hace lo mismo que su pestaña, sin abrirla.
 *
 * Nunca se le quita el sonido a nadie: con la radio, la música USB u otra app sonando, o en una llamada, no se pide nada. Dos
 * intentos como mucho por cada vez que el celular empieza a sonar. Si la pantalla no tiene esa clase, no pasa nada.
 */
final class TwSound {
    private static final int SOURCE = 769, REQUEST = 40465, MAIN = 192, BT = 8;
    private static Object util;
    private static Method write2, write3;
    private static boolean failed;
    private static int source = -1, tries, asked;
    private static long sinceAt, lastAt, askedAt, answerAt, requestAt;
    private static String note = "sin usar";
    /** Solo para la regresión (gancho «tw-sonido:N»): fuente que «dice» la pantalla; -2 = la de verdad. */
    static int testSource = -2;

    private TwSound() { }

    private static final Handler ui = new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message m) {
            if (m.what != SOURCE) return;
            int v = m.arg1 & 255;
            if (v != source) BtBridge.log("TW: fuente de sonido " + source + " → " + v);
            source = v;
            answerAt = SystemClock.elapsedRealtime();
        }
    };

    private static boolean open() {
        if (testSource != -2) return true;
        if (util != null) return true;
        if (failed) return false;
        try {
            Class<?> k = Class.forName("android.tw.john.TWUtil");
            Object u = k.getConstructor().newInstance();
            Object r = k.getMethod("open", short[].class).invoke(u, new Object[]{new short[]{SOURCE}});
            if (!(r instanceof Integer) || (Integer) r != 0) throw new IllegalStateException("open " + r);
            k.getMethod("addHandler", String.class, Handler.class).invoke(u, "stradaos", ui);
            write2 = k.getMethod("write", int.class, int.class);
            write3 = k.getMethod("write", int.class, int.class, int.class);
            k.getMethod("start").invoke(u);
            util = u;
            note = "escuchando";
        } catch (Throwable e) {
            failed = true;
            Throwable c = e.getCause() != null ? e.getCause() : e;
            note = "esta pantalla no lo tiene (" + c.getClass().getSimpleName() + ")";
        }
        return util != null;
    }

    private static void ask() {
        askedAt = SystemClock.elapsedRealtime();
        if (testSource != -2) { source = testSource; answerAt = askedAt; return; }
        try { write2.invoke(util, SOURCE, 255); } catch (Throwable ignored) { }
    }

    private static void request() {
        requestAt = SystemClock.elapsedRealtime();
        asked++;
        tries++;
        BtBridge.log("TW: la música del celular no se oye: se pide el sonido del Bluetooth");
        android.util.Log.i("StradaCaso", "tw-sonido: se pide el Bluetooth");
        if (testSource != -2) return;
        try { write3.invoke(util, REQUEST, MAIN, BT); } catch (Throwable ignored) { }
    }

    /** El tiempo de la canción del celular avanzó (cada segundo, en el hilo principal). */
    static void playing(final Context c) {
        if (!Tw.present || Tw.old()) return;
        long now = SystemClock.elapsedRealtime();
        if (sinceAt == 0 || now - lastAt > 4000) { sinceAt = now; tries = 0; }
        lastAt = now;
        if (source == BT || tries >= 2 || now - sinceAt < 3000 || requestAt > 0 && now - requestAt < 5000) return;
        if (busy(c) || !open()) return;
        if (now - askedAt > 4000) { ask(); return; }
        // solo con una respuesta nueva que diga «ninguna fuente»
        if (source != 0 || answerAt < askedAt) return;
        request();
        final long mine = requestAt;
        ui.postDelayed(new Runnable() { public void run() {
            // al cambiar de fuente com.tw.bt a veces pausa el celular (reportado por jaheaga): se reanuda una sola vez
            if (requestAt != mine || SystemClock.elapsedRealtime() - lastAt < 3000) return;
            BtBridge.log("TW: la canción quedó en pausa al pedir el sonido: se reanuda");
            Tw.command(c, 0);
        }}, 4500);
    }

    private static boolean busy(Context c) {
        try {
            AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
            return am.getMode() != AudioManager.MODE_NORMAL || am.isMusicActive() || UnitMusic.sounding()
                || android.os.Build.VERSION.SDK_INT >= 21 && MediaWatcher.otherPlaying(Tw.PKG);
        } catch (Throwable e) { return true; }
    }

    static void gone() { sinceAt = 0; tries = 0; }

    static String report() {
        return util == null && !failed ? "" : "\n  fuente de sonido: " + note + " · ahora " + source + " · pedida " + asked + " veces";
    }
}
