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

/**
 * 2.49 (#128, #127): música Bluetooth de las pantallas FYT (UIS7862, UIS8581A…; app Bluetooth de fábrica {@code com.syu.bt}).
 *
 * Como en las TW, el Bluetooth del celular va por un módulo aparte: Android no ve el AVRCP ni hay sesión multimedia.
 * {@code com.syu.bt} (decompilada de la versión 190043002 que mandó alaameshari en #128) lo lee del servicio de sistema
 * {@code com.syu.ms} (el mismo de {@link Fyt}, acción {@code com.syu.ms.toolkit}, sin permisos), módulo 2 (BT):
 * <ul>
 * <li>Avisos (registrándose al código): 0 = título, 1 = artista, 26 = álbum (en strs[0]); 2 = duración y 28 = posición,
 *     en ms (ints[0]); 13 = estado (1 = sonando); 34 = A2DP (2 = conectado, 0 = desconectado).</li>
 * <li>Botones ({@code cmd(código)}): 0 = anterior, 1 = siguiente, 2 = play/pausa.</li>
 * </ul>
 * Solo arranca si la pantalla es FYT y tiene {@code com.syu.bt}; en las demás no hace nada. Sin lambdas ni APIs nuevas.
 */
final class FytBt implements ServiceConnection {
    static final String BT_PKG = "com.syu.bt";

    private static final String D_TOOLKIT = "com.syu.ipc.IRemoteToolkit";
    private static final String D_MODULE = "com.syu.ipc.IRemoteModule";
    private static final String D_CALLBACK = "com.syu.ipc.IModuleCallback";
    private static final int M_BT = 2;
    static final int U_TITLE = 0, U_ARTIST = 1, U_TOTAL = 2, U_STATE = 13, U_ALBUM = 26, U_TIME = 28, U_A2DP = 34;
    private static final int[] CODES = {U_TITLE, U_ARTIST, U_TOTAL, U_STATE, U_ALBUM, U_TIME, U_A2DP};

    interface Listener { void onFytBt(); }   // en el hilo principal

    // estado (lo lee NowPlaying)
    static volatile String title, artist, album;
    static volatile long durMs = -1, posMs = -1;
    static volatile int playState = -1, a2dp = -1;

    // diagnóstico
    static boolean present;
    static volatile String state = "sin conectar";
    static volatile int got;
    static volatile long lastAt;

    private static FytBt inst;

    static boolean check(Context c) {
        boolean p = false;
        try {
            if (Fyt.detect(c)) { c.getPackageManager().getPackageInfo(BT_PKG, 0); p = true; }
        } catch (Throwable ignored) { }
        present = p;
        return p;
    }

    static void start(Context c, Listener l) {
        if (!present) return;
        try {
            if (inst != null) { inst.listener = l; return; }
            inst = new FytBt(c, l);
            inst.bind();
        } catch (Throwable e) { state = "error: " + e; inst = null; }
    }

    static void stop() {
        FytBt f = inst;
        inst = null;
        if (f != null) try { f.close(); } catch (Throwable ignored) { }
    }

    /** Botones: -1 anterior, 1 siguiente, 0 play/pausa. false si no se pudo (quedan las teclas multimedia). */
    static boolean command(int dir) {
        FytBt f = inst;
        // 2.58 (#127, Sp1ke08, TS18): la canción llega por el launcher y el módulo de com.syu.ms no atiende: la orden se
        // perdía sin avisar. com.syu.bt trae tres servicios para los botones del inicio, que sirven en los dos modos.
        if (f != null && byWidget && !testOff) return f.widgetCommand(dir);
        IBinder m = f != null ? f.mod : null;
        if (m == null) return false;
        Parcel d = Parcel.obtain();
        try {
            d.writeInterfaceToken(D_MODULE);
            d.writeInt(dir < 0 ? 0 : dir > 0 ? 1 : 2);
            d.writeIntArray(null);
            d.writeFloatArray(null);
            d.writeStringArray(null);
            m.transact(1, d, null, IBinder.FLAG_ONEWAY);
            return true;
        } catch (Throwable e) {
            return false;
        } finally { d.recycle(); }
    }

    // 2.49 r3 (#127): en algunas FYT el módulo de com.syu.ms no avisa a StradaOS; com.syu.bt también le manda la canción
    // al launcher con un servicio («com.syu.widget.BtavService»: btav, btav_art, btav_totaltime, btav_curtime en ms y
    // btav_playpause = "1" sonando), un dato por vez. Llega por FytMusicService si StradaOS es el launcher.
    static volatile int widgetGot;
    static volatile long widgetAt;

    static void fromWidget(android.os.Bundle x) {
        if (x == null) return;
        if (x.containsKey("btav")) title = x.getString("btav");
        if (x.containsKey("btav_art")) artist = x.getString("btav_art");
        long t = num(x.getString("btav_totaltime")), p = num(x.getString("btav_curtime"));
        if (t >= 0) durMs = t;
        if (p >= 0) posMs = p;
        if (x.containsKey("btav_playpause")) playState = "1".equals(String.valueOf(x.getString("btav_playpause")).trim()) ? 1 : 0;
        if (a2dp == 0 && title != null) a2dp = -1;   // si suena con título, el celular está conectado
        if (!byModule && title != null && title.length() > 0) byWidget = true;
        widgetGot++;
        widgetAt = SystemClock.elapsedRealtime();
    }

    /** true = la última canción llegó por el launcher (y nunca por el módulo de com.syu.ms). */
    private static volatile boolean byWidget, byModule;
    /** Solo para la regresión (gancho «fyt-botones:0»): como antes de la 2.58. */
    static boolean testOff;

    private boolean widgetCommand(int dir) {
        try {
            Intent i = new Intent(dir > 0 ? "com.syu.bt.byav.widgetNext" : dir < 0 ? "com.syu.bt.byav.widgetPrev" : "com.syu.bt.byav.widgetPlayPause");
            i.setClassName(BT_PKG, dir > 0 ? "com.syu.broadcast.BtavNextService" : dir < 0 ? "com.syu.broadcast.BtavPrevService"
                : "com.syu.broadcast.BtavPlayPauseService");
            boolean ok = ctx.startService(i) != null;
            BtBridge.log("FYT: botón " + (dir > 0 ? "siguiente" : dir < 0 ? "anterior" : "play/pausa") + (ok ? "" : ": no disponible"));
            return ok;
        } catch (Throwable e) {
            Guard.log("FYT BT, botón: " + e);
            return false;
        }
    }

    private static long num(String s) {
        if (s == null) return -1;
        try { return Long.parseLong(s.trim()); } catch (Throwable e) { return -1; }
    }

    /** ¿Hay canción del Bluetooth FYT (el celular conectado y con título)? */
    static boolean hasSong() { return present && title != null && title.length() > 0 && a2dp != 0; }

    static String report() {
        if (!present) return "Pantalla FYT (com.syu.bt): no aplica";
        return "Pantalla FYT (com.syu.bt): " + state + " · avisos " + got
            + " · por el launcher " + widgetGot + (widgetAt > 0 ? " (hace " + ((SystemClock.elapsedRealtime() - widgetAt) / 1000) + " s)" : "")
            + (lastAt > 0 ? ", el último hace " + ((SystemClock.elapsedRealtime() - lastAt) / 1000) + " s" : "")
            + "\n  canción: " + (title == null ? "—" : title) + " — " + (artist == null ? "—" : artist)
            + " · estado " + playState + " · A2DP " + a2dp + " · " + (posMs / 1000) + "/" + (durMs / 1000) + " s";
    }

    // ───────────────────────── conexión ─────────────────────────

    private final Context ctx;
    private Listener listener;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Callback cb = new Callback();
    private IBinder tk, mod;
    private boolean bound, closed;

    private FytBt(Context c, Listener l) { ctx = c.getApplicationContext(); listener = l; }

    private final IBinder.DeathRecipient death = new IBinder.DeathRecipient() {
        public void binderDied() {
            state = "com.syu.ms se reinició";
            ui.postDelayed(new Runnable() { public void run() { if (!closed) { unbind(); bind(); } } }, 3000);
        }
    };

    private void bind() {
        boolean ok = false;
        try {
            Intent i = new Intent("com.syu.ms.toolkit");
            i.setPackage(Fyt.PKG);
            ok = ctx.bindService(i, this, Context.BIND_AUTO_CREATE);
        } catch (Throwable ignored) { }
        if (!ok) {
            try { ctx.unbindService(this); } catch (Throwable ignored) { }
            try {
                Intent e = new Intent();
                e.setComponent(new ComponentName(Fyt.PKG, "app.ToolkitService"));
                ok = ctx.bindService(e, this, Context.BIND_AUTO_CREATE);
            } catch (Throwable ignored) { }
        }
        bound = ok;
        state = ok ? "conectando" : "no se encontró com.syu.ms";
    }

    private void unbind() {
        IBinder m, t;
        synchronized (this) { m = mod; t = tk; mod = tk = null; }
        if (m != null) for (int c : CODES) send(m, 4, c, false);
        if (t != null) try { t.unlinkToDeath(death, 0); } catch (Throwable ignored) { }
        if (bound) { try { ctx.unbindService(this); } catch (Throwable ignored) { } bound = false; }
    }

    private void close() {
        closed = true;
        ui.removeCallbacksAndMessages(null);
        unbind();
        state = "sin conectar";
    }

    public void onServiceConnected(ComponentName name, IBinder service) {
        try { service.linkToDeath(death, 0); } catch (Throwable ignored) { }
        IBinder m = module(service);
        synchronized (this) { tk = service; mod = m; }
        if (m != null) for (int c : CODES) send(m, 3, c, true);
        state = m != null ? "conectado" : "com.syu.ms no respondió";
    }

    public void onServiceDisconnected(ComponentName name) {
        synchronized (this) { tk = mod = null; }
        state = "desconectado";
    }

    private static IBinder module(IBinder t) {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(D_TOOLKIT);
            d.writeInt(M_BT);
            t.transact(1, d, r, 0);
            r.readException();
            return r.readStrongBinder();
        } catch (Throwable e) {
            return null;
        } finally { d.recycle(); r.recycle(); }
    }

    /** 3 = registrarse (con el valor actual), 4 = quitarse. */
    private void send(IBinder m, int tx, int code, boolean now) {
        Parcel d = Parcel.obtain();
        try {
            d.writeInterfaceToken(D_MODULE);
            d.writeStrongBinder(cb);
            d.writeInt(code);
            if (tx == 3) d.writeInt(now ? 1 : 0);
            m.transact(tx, d, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable ignored) {
        } finally { d.recycle(); }
    }

    private void onUpdate(int code, int[] ints, String[] strs) {
        String s = strs != null && strs.length > 0 ? strs[0] : null;
        int v = ints != null && ints.length > 0 ? ints[0] : Integer.MIN_VALUE;
        switch (code) {
            case U_TITLE:
                title = s;
                if (s != null && s.length() > 0) { byModule = true; byWidget = false; }
                break;
            case U_ARTIST: artist = s; break;
            case U_ALBUM: album = s; break;
            case U_TOTAL: if (v != Integer.MIN_VALUE) durMs = v; break;
            case U_TIME: if (v != Integer.MIN_VALUE) posMs = v; break;
            case U_STATE: if (v != Integer.MIN_VALUE) playState = v; break;
            case U_A2DP:
                if (v != Integer.MIN_VALUE) {
                    a2dp = v;
                    if (v == 0) { title = artist = album = null; posMs = durMs = -1; playState = 0; }
                }
                break;
            default: return;
        }
        got++;
        lastAt = SystemClock.elapsedRealtime();
        ui.post(new Runnable() { public void run() {
            Listener l = listener;
            if (!closed && l != null) try { l.onFytBt(); } catch (Throwable e) { Guard.log("FYT BT: " + e); }
        }});
    }

    private final class Callback extends Binder {
        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(D_CALLBACK);
                return true;
            }
            if (code == 1) {
                try {
                    data.enforceInterface(D_CALLBACK);
                    int c = data.readInt();
                    int[] ints = data.createIntArray();
                    data.createFloatArray();
                    String[] strs = data.createStringArray();
                    onUpdate(c, ints, strs);
                } catch (Throwable ignored) { }
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }
}
