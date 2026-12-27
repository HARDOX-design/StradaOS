package com.stradaos.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;

/**
 * 2.58 (#129, Sp1ke08: FYT TS18 UIS8581A, Android 10): el pitido de los avisos y las alertas del OBD callaban la radio y el
 * Bluetooth hasta volver a abrir su app. SOPORTE SOLO PARA PANTALLAS FYT ({@link Fyt#detect}).
 *
 * En las FYT, {@code com.syu.ms} tiene una «fuente activa» (módulo 0, código 0): 1 radio, 2 llamada, 3 Bluetooth, 4 DVD,
 * 5 AUX, 6 TV, 7 iPod, 8 su reproductor, 10 otra app. La radio, el Bluetooth y el AUX no pasan por Android: si una app
 * hace cualquier sonido, la fuente cambia y nadie la devuelve. {@link #hold} recuerda la que sonaba antes del aviso y, al
 * terminar, la vuelve a pedir ({@code cmd(0, fuente)}), igual que hace {@code com.syu.bt} después de una llamada
 * (bAppIdBefore → requestAppId; leído de la versión 190002001 que mandó Sp1ke08).
 *
 * Si la fuente era de Android (Spotify, el reproductor…) o no se sabe, no hace nada. Si en ese momento entra una llamada o
 * el usuario cambia de fuente, tampoco. Sin lambdas ni APIs nuevas.
 */
final class FytSound implements ServiceConnection {
    private static final String D_TOOLKIT = "com.syu.ipc.IRemoteToolkit", D_MODULE = "com.syu.ipc.IRemoteModule",
        D_CALLBACK = "com.syu.ipc.IModuleCallback";
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private static FytSound inst;
    /** Fuente activa ahora; -1 = no se sabe. */
    static volatile int source = -1;

    private static int before = -1;
    private static boolean holding;
    private static long until;
    private static TextToSpeech voice;
    // diagnóstico
    private static int given;
    private static volatile String last = "ninguno";

    private final Context ctx;
    private volatile IBinder mod;
    private boolean bound;

    private FytSound(Context c) { ctx = c.getApplicationContext(); }

    static void start(Context c) {
        if (inst != null || !Fyt.detect(c)) return;
        FytSound f = new FytSound(c);
        try {
            Intent i = new Intent("com.syu.ms.toolkit");
            i.setPackage(Fyt.PKG);
            f.bound = f.ctx.bindService(i, f, Context.BIND_AUTO_CREATE);
        } catch (Throwable ignored) { }
        if (!f.bound) {                                   // como FytBt: por su nombre
            try { f.ctx.unbindService(f); } catch (Throwable ignored) { }
            try {
                f.bound = f.ctx.bindService(new Intent().setComponent(new ComponentName(Fyt.PKG, "app.ToolkitService")), f, Context.BIND_AUTO_CREATE);
            } catch (Throwable ignored) { }
        }
        note("conexión " + f.bound);
        inst = f;
    }

    private static void note(String m) { try { android.util.Log.i("StradaFyt", m); } catch (Throwable ignored) { } }

    static void stop() {
        FytSound f = inst;
        inst = null;
        source = -1;
        synchronized (FytSound.class) { holding = false; }
        UI.removeCallbacks(CHECK);
        UI.removeCallbacks(GIVE);
        if (f == null) return;
        IBinder m = f.mod;
        f.mod = null;
        if (m != null) f.send(m, 4);
        if (f.bound) try { f.ctx.unbindService(f); } catch (Throwable ignored) { }
    }

    /** Radio, Bluetooth, DVD, AUX, TV, iPod y las del carro: no pasan por Android. */
    private static boolean analog(int s) { return s == 1 || (s >= 3 && s <= 7) || s == 11 || s == 13; }

    /**
     * Llamar justo ANTES de hacer un sonido de unos ms milisegundos. true = la fuente es de la pantalla y se le va a devolver
     * el sonido al terminar. Con tts, espera también a que la voz acabe. En las demás pantallas devuelve false y no hace nada.
     */
    static boolean hold(long ms, TextToSpeech tts) {
        FytSound f = inst;
        if (f == null) return false;
        note("aviso con la fuente " + source + (f.mod == null ? ", sin módulo" : ""));
        if (f.mod == null) return false;
        synchronized (FytSound.class) {
            if (!holding) {
                if (!analog(source)) return false;
                before = source;
                holding = true;
                until = 0;
            }
            if (tts != null) voice = tts;
            until = Math.max(until, SystemClock.uptimeMillis() + ms);
            UI.removeCallbacks(GIVE);
            UI.removeCallbacks(CHECK);
            UI.postAtTime(CHECK, until);
        }
        return true;
    }

    private static final Runnable CHECK = new Runnable() { public void run() {
        synchronized (FytSound.class) {
            if (!holding) return;
            boolean talking = false;
            try { talking = voice != null && voice.isSpeaking(); } catch (Throwable ignored) { }
            if (talking) { UI.postDelayed(this, 400); return; }
            holding = false;
            voice = null;
            tries = 0;
        }
        GIVE.run();
    }};

    private static int tries;

    /** Devuelve la fuente; la pantalla a veces tarda en notar el cambio, así que se revisa dos veces más. */
    private static final Runnable GIVE = new Runnable() { public void run() {
        FytSound f = inst;
        IBinder m = f != null ? f.mod : null;
        int s = source, b = before;
        if (m == null || b < 0) return;
        if (tries == 0) last = b + " → " + s;
        else last += " → " + s;
        // 0 = ninguna, 10 = otra app (nosotros). Cualquier otra: una llamada o el usuario cambió de fuente; no se toca
        if (s != b && s != 0 && s != 10) return;
        if (tries > 0 && s == b) return;
        note("se devuelve la fuente " + b + " (ahora " + s + ")");
        if (cmd(m, b)) given++;
        if (++tries < 3) UI.postDelayed(this, 900);
    }};

    static String report() {
        if (inst == null) return "";
        return "\n  fuente del sonido FYT: " + (source < 0 ? "no se sabe" : String.valueOf(source))
            + " · devuelta después de un aviso: " + given + " · " + last;
    }

    // ───────────────────────── com.syu.ms ─────────────────────────

    public void onServiceConnected(ComponentName n, IBinder b) {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        IBinder m = null;
        try {
            d.writeInterfaceToken(D_TOOLKIT);
            d.writeInt(0);
            b.transact(1, d, r, 0);
            r.readException();
            m = r.readStrongBinder();
        } catch (Throwable e) { note("módulo: " + e);
        } finally { d.recycle(); r.recycle(); }
        note("módulo " + (m != null));
        mod = m;
        if (m != null) send(m, 3);
    }

    public void onServiceDisconnected(ComponentName n) { mod = null; source = -1; }

    /** 3 = avisar de la fuente (con la de ahora), 4 = dejar de avisar. */
    private void send(IBinder m, int tx) {
        Parcel d = Parcel.obtain();
        try {
            d.writeInterfaceToken(D_MODULE);
            d.writeStrongBinder(cb);
            d.writeInt(0);
            if (tx == 3) d.writeInt(1);
            m.transact(tx, d, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable ignored) {
        } finally { d.recycle(); }
    }

    private static boolean cmd(IBinder m, int value) {
        Parcel d = Parcel.obtain();
        try {
            d.writeInterfaceToken(D_MODULE);
            d.writeInt(0);
            d.writeIntArray(new int[]{value});
            d.writeFloatArray(null);
            d.writeStringArray(null);
            m.transact(1, d, null, IBinder.FLAG_ONEWAY);
            return true;
        } catch (Throwable e) {
            return false;
        } finally { d.recycle(); }
    }

    private final Binder cb = new Binder() {
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (out != null) out.writeString(D_CALLBACK);
                return true;
            }
            if (code == 1) {
                try {
                    in.enforceInterface(D_CALLBACK);
                    int c = in.readInt();
                    int[] v = in.createIntArray();
                    if (c == 0 && v != null && v.length > 0 && inst == FytSound.this) { source = v[0]; note("fuente " + source); }
                } catch (Throwable e) { note("aviso: " + e); }
                return true;
            }
            return super.onTransact(code, in, out, flags);
        }
    };
}
