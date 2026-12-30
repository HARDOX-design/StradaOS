package com.stradaos.launcher;

import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;

/**
 * 2.58: música Bluetooth de tres familias de pantallas donde el celular va por un módulo aparte y Android no ve ni la
 * canción ni la conexión. SOPORTE A UNA PANTALLA: cada familia solo actúa si está su app de fábrica; en las demás
 * pantallas esta clase no registra ni conecta nada. Leído (con jadx) de las exportaciones que mandaron los usuarios:
 *
 * <ul>
 * <li><b>Microntek / HCT</b> (#167, mohamedmohamedatia: Roadmaster RM D-292, PX5, Android 6): {@code android.microntek.mtcser}
 *     avisa con {@code com.microntek.bt.report} (music_info = «título\nartista…», connect_avstate) y
 *     {@code com.microntek.widget.btstatechange} (state 16 = sonando, 17 = en pausa). Los botones son avisos con nombre
 *     ({@code com.microntek.widget.btplaypause / btprev / next}).</li>
 * <li><b>nFore</b> (#169, tarek99sz: Changan Eado 2020, Android 4.4.2): servicio {@code com.nforetek.bt.service.NfServiceAvrcp},
 *     abierto y con varios oyentes a la vez.</li>
 * <li><b>Goodocom / Soling</b> (#132, Osamagamal1911: Symphony SY-52BTWIX, Allwinner T3, Android 4.4.2): servicio
 *     {@code com.goodocom.gocsdkfinal.btMusic.BtMusicService}, abierto y con varios oyentes a la vez.</li>
 * <li><b>CarService</b> (2.62, #179, lincentRoll: ROTISS, sp9853i, Android 8.1): {@code com.car.service} reparte la canción a quien
 *     se anote ({@code com.car.ipc.IRemote}: 1 = orden, 3 = anotarse, 4 = salirse), como hace su propia app «Música»
 *     ({@code com.car.music}). Android sí ve el Bluetooth, pero con la canción en blanco.</li>
 * </ul>
 *
 * Los números de cada orden cambian de una versión de fábrica a otra, y una orden equivocada podría contestar una llamada.
 * Por eso, antes de usar un servicio, {@link #matches} compara los números con los de la app instalada: si uno solo no
 * coincide, no se le manda nada. Las llamadas al servicio van en un hilo aparte. Sin lambdas ni APIs nuevas.
 */
final class FactoryBt {
    private FactoryBt() { }

    interface Listener { void onFactoryBt(); }   // en el hilo principal

    static final int NONE = 0, MTC = 1, NFORE = 2, GOC = 3, CARS = 4;
    private static final String[] NAMES = {"", "Microntek", "nFore", "Goodocom", "CarService"};
    private static final String MTC_SVC = "android.microntek.mtcser", MTC_APP = "com.microntek.btmusic";
    private static final String NF_PKG = "com.nforetek.bt", GOC_PKG = "com.goodocom.gocsdkfinal";
    static final String CAR_PKG = "com.car.service", CAR_BT = "com.car.bt";

    /** Qué familia es (NONE en cualquier otra pantalla). */
    static volatile int kind = NONE;
    static volatile String title, artist, album;
    static volatile long durMs = -1, posMs = -1;
    /** null = no se sabe. */
    static volatile Boolean playing, connected;
    /** La canción que se ve en la tarjeta la puso esta clase: solo así los botones van por aquí. */
    static volatile boolean shown;
    /** El celular se acaba de conectar para música (aviso de la pantalla, no una consulta). En el hilo principal. */
    static Runnable onConnected;

    /** Solo para la regresión (gancho «bt-fabrica:0»): como antes de la 2.58, para ver el «antes». */
    static boolean testOff;

    // diagnóstico
    private static volatile String state = "sin conectar";
    private static volatile int got, sent;
    private static volatile long lastAt;

    private static Context app;
    private static Listener listener;
    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static HandlerThread thread;
    private static Handler work;
    private static boolean receiving, bound;
    private static volatile IBinder svc;
    private static int tries;

    static boolean present() { return kind != NONE; }

    /** El Bluetooth de la pantalla no es el de Android (va por un puerto serie): encenderlo o apagarlo no sirve. */
    static boolean serial() { return kind == MTC || kind == GOC; }

    static boolean hasSong() { return present() && (title != null || artist != null) && !Boolean.FALSE.equals(connected); }

    static boolean check(Context c) {
        int k = NONE;
        if (!testOff) {
            if (has(c, MTC_SVC) && has(c, MTC_APP)) k = MTC;
            // Android 4.4: no existe la versión de Google Play para esas pantallas
            else if (!Canal.PLAY && has(c, NF_PKG)) k = NFORE;
            else if (!Canal.PLAY && has(c, GOC_PKG)) k = GOC;
            else if (has(c, CAR_PKG) && has(c, CAR_BT)) k = CARS;
        }
        kind = k;
        return k != NONE;
    }

    private static boolean has(Context c, String pkg) {
        try { c.getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Throwable e) { return false; }
    }

    static void start(Context c, Listener l) {
        if (!present()) return;
        listener = l;
        if (thread != null) return;
        app = c.getApplicationContext();
        thread = new HandlerThread("StradaFactoryBt");
        thread.start();
        work = new Handler(thread.getLooper());
        tries = 0;
        if (kind == MTC) {
            IntentFilter f = new IntentFilter("com.microntek.bt.report");
            f.addAction("com.microntek.widget.btstatechange");
            try {
                if (Canal.PLAY && Build.VERSION.SDK_INT >= 33) app.registerReceiver(mtc, f, 2 /* RECEIVER_EXPORTED */);
                else app.registerReceiver(mtc, f);
                receiving = true;
                state = "escuchando";
            } catch (Throwable e) { state = "error " + e.getClass().getSimpleName(); }
            ui.postDelayed(mtcAsk, 1500);
        }
        if (!Canal.PLAY || kind == CARS) work.post(new Runnable() { public void run() {
            if (matches()) bind();
            else if (kind != MTC) state = "otra versión de la app de fábrica";
        }});
    }

    static void stop() {
        listener = null;
        ui.removeCallbacks(mtcAsk);
        if (receiving) { try { app.unregisterReceiver(mtc); } catch (Throwable ignored) { } receiving = false; }
        if (thread == null) return;
        final IBinder b = svc;
        final int k = kind;
        final HandlerThread t = thread;
        svc = null; thread = null;
        // enseguida, no en el hilo: si StradaOS vuelve a empezar, soltaría la conexión nueva
        if (bound) { bound = false; try { app.unbindService(conn); } catch (Throwable ignored) { } }
        work.removeCallbacksAndMessages(null);
        work.post(new Runnable() { public void run() {
            if (b != null && k == NFORE) call(b, NF_CMD, 3, nforeCb, false);
            if (b != null && k == GOC) call(b, GOC_CMD, 28, gocCb, false);
            if (b != null && k == CARS) carCall(b, 4, null);
            t.quit();
        }});
        work = null;
        ui.removeCallbacks(carSong);
        carT = carA = carAl = null;
        title = artist = album = null;
        durMs = posMs = -1;
        playing = connected = null;
        shown = false;
        state = "sin conectar";
    }

    // ───────────────────────── botones ─────────────────────────

    /** El celular está conectado y se le puede mandar ▶ aunque todavía no haya canción. */
    static boolean ready() { return present() && Boolean.TRUE.equals(connected) && (kind == MTC || svc != null); }

    /** which: 1 siguiente, -1 anterior, 0 play/pausa. false = no aplica (sigue lo de siempre). */
    static boolean command(final int which) {
        if (!present() || app == null) return false;
        if (kind == MTC) {
            try {
                app.sendBroadcast(new Intent(which > 0 ? "com.microntek.widget.next" : which < 0 ? "com.microntek.widget.btprev"
                    : "com.microntek.widget.btplaypause"));
            } catch (Throwable e) { return false; }
            if (which == 0) ui.postDelayed(mtcAsk, 900);
        } else {
            final IBinder b = svc;
            final Handler w = work;
            if (b == null || w == null || !b.isBinderAlive()) return false;
            final boolean on = Boolean.TRUE.equals(playing);
            w.post(new Runnable() { public void run() {
                if (kind == CARS) carCall(b, 1, which > 0 ? "bt.btavNext" : which < 0 ? "bt.btavPrev" : "bt.btavPlayPause");
                else if (kind == NFORE) call(b, NF_CMD, which > 0 ? 14 : which < 0 ? 15 : on ? 13 : 11, null, false);
                else call(b, GOC_CMD, which > 0 ? 12 : which < 0 ? 11 : on ? 9 : 10, null, true);
            }});
            w.postDelayed(ask, 900);
        }
        sent++;
        BtBridge.log(NAMES[kind] + ": botón " + (which > 0 ? "siguiente" : which < 0 ? "anterior" : "play/pausa"));
        return true;
    }

    /** Línea del diagnóstico; vacía en las demás pantallas. */
    static String report() {
        if (!present()) return "";
        return "\nBluetooth de la pantalla (" + NAMES[kind] + "): " + state
            + "\n  avisos: " + got + " · botones enviados: " + sent
            + (lastAt > 0 ? "\n  último aviso: hace " + ((SystemClock.elapsedRealtime() - lastAt) / 1000) + " s" : "")
            + "\n  canción: " + (title == null ? "—" : title) + " — " + (artist == null ? "—" : artist)
            + "\n  celular: " + (connected == null ? "no se sabe" : connected ? "conectado" : "desconectado")
            + " · " + (playing == null ? "no se sabe" : playing ? "sonando" : "en pausa");
    }

    // ───────────────────────── datos ─────────────────────────

    private static String clean(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.length() == 0 || "null".equalsIgnoreCase(s) || "Not Provided".equalsIgnoreCase(s) || "unknown".equalsIgnoreCase(s) ? null : s;
    }

    private static void song(String t, String a, String al) {
        t = clean(t); a = clean(a);
        if (t == null && a == null) return;               // aviso vacío (antes de que el celular mande la canción)
        if (t == null ? title != null : !t.equals(title)) { durMs = -1; posMs = -1; }
        title = t; artist = a; album = clean(al);
        if (!Boolean.TRUE.equals(connected)) connected = Boolean.TRUE;
    }

    private static void link(boolean on, boolean event) {
        boolean was = Boolean.TRUE.equals(connected);
        connected = on;
        if (!on) { title = artist = album = null; durMs = posMs = -1; playing = Boolean.FALSE; }
        else if (event && !was) ui.post(new Runnable() { public void run() {
            Runnable r = onConnected;
            if (r != null && listener != null) try { r.run(); } catch (Throwable e) { Guard.log("BT de fábrica: " + e); }
        }});
    }

    private static void changed() {
        got++;
        lastAt = SystemClock.elapsedRealtime();
        ui.post(new Runnable() { public void run() {
            Listener l = listener;
            if (l != null) try { l.onFactoryBt(); } catch (Throwable e) { Guard.log("BT de fábrica: " + e); }
        }});
    }

    // ───────────────────────── Microntek: avisos ─────────────────────────

    private static final Runnable mtcAsk = new Runnable() { public void run() {
        try { if (app != null && kind == MTC) app.sendBroadcast(new Intent("com.microntek.widget.check")); } catch (Throwable ignored) { }
    }};

    private static final BroadcastReceiver mtc = new BroadcastReceiver() {
        public void onReceive(Context c, Intent i) {
            try {
                Bundle x = i.getExtras();
                if (x == null || kind != MTC) return;
                if ("com.microntek.widget.btstatechange".equals(i.getAction())) {
                    int st = x.getInt("state", 0);
                    if (st != 16 && st != 17) return;
                    playing = st == 16;
                    if (!Boolean.TRUE.equals(connected)) connected = Boolean.TRUE;   // solo contesta con el celular conectado
                    changed();
                    return;
                }
                boolean any = false;
                if (x.containsKey("connect_avstate")) { link(x.getInt("connect_avstate", 0) >= 1, true); any = true; }
                if (x.containsKey("music_info")) { mtcSong(x.getString("music_info")); any = true; }
                if (any) changed();                       // los avisos de llamadas no se leen
            } catch (Throwable e) { Guard.log("Microntek: " + e); }
        }
    };

    private static void mtcSong(String s) {
        if (s == null) return;
        String[] p = s.split("\n");
        song(p[0], p.length > 1 ? p[1] : null, p.length > 2 ? p[2] : null);
    }

    // ───────────────────────── servicio (nFore, Goodocom y, solo para leer, Microntek) ─────────────────────────

    private static final String MTC_IF = "android.microntek.mtcser.BTServiceInf";
    private static final String NF_CMD = "com.nforetek.bt.aidl.INfCommandAvrcp", NF_CB = "com.nforetek.bt.aidl.INfCallbackAvrcp";
    private static final String GOC_CMD = "com.soling.autosdk.bt.music.IBTMusicManager", GOC_CB = "com.soling.autosdk.bt.music.IBTMusicListener";

    /** ¿Los números de las órdenes de la app instalada son los que se estudiaron? Solo lee constantes, no ejecuta la app. */
    private static boolean matches() {
        try {
            String pkg = kind == MTC ? MTC_SVC : kind == NFORE ? NF_PKG : kind == CARS ? CAR_PKG : GOC_PKG;
            ClassLoader cl = app.createPackageContext(pkg, Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY).getClassLoader();
            if (kind == MTC) return same(cl, MTC_IF, "getAVState", 3, "getMusicInfo", 47);
            if (kind == CARS) return same(cl, CAR_CMD, "cmd", 1, "get", 2, "register", 3, "unregister", 4) && same(cl, CAR_CB, "update", 1);
            if (kind == NFORE) return same(cl, NF_CMD, "registerAvrcpCallback", 2, "unregisterAvrcpCallback", 3, "getAvrcpConnectionState", 4,
                    "reqAvrcpPlay", 11, "reqAvrcpPause", 13, "reqAvrcpForward", 14, "reqAvrcpBackward", 15,
                    "reqAvrcp13GetElementAttributesPlaying", 27, "reqAvrcp13GetPlayStatus", 28)
                && same(cl, NF_CB, "onAvrcpServiceReady", 1, "onAvrcpStateChanged", 2, "retAvrcp13ElementAttributesPlaying", 8, "retAvrcp13PlayStatus", 9,
                    "onAvrcp13EventPlaybackStatusChanged", 12, "onAvrcp13EventTrackChanged", 13, "onAvrcp13EventPlaybackPosChanged", 16);
            return same(cl, GOC_CMD, "pause", 9, "play", 10, "prev", 11, "next", 12, "getBtMusicInfo", 25, "registerBTMusicListener", 27,
                    "unregisterBTMusicListener", 28, "getA2dpConnectionState", 31, "getAvrcp13GetPlayStatus", 36)
                && same(cl, GOC_CB, "onPlaybackStateChanged", 2, "onTrackProgress", 3, "syncBtMusicInfo", 4, "onA2dpStateChanged", 5);
        } catch (Throwable e) {
            Guard.log("BT de fábrica, versión: " + e);
            return false;
        }
    }

    private static boolean same(ClassLoader cl, String iface, Object... want) throws Exception {
        Class<?> stub = cl.loadClass(iface + "$Stub");
        for (int i = 0; i < want.length; i += 2) {
            java.lang.reflect.Field f = stub.getDeclaredField("TRANSACTION_" + want[i]);
            f.setAccessible(true);
            if (f.getInt(null) != ((Integer) want[i + 1]).intValue()) return false;
        }
        return true;
    }

    private static void bind() {
        try {
            Intent i = new Intent();
            if (kind == MTC) i.setClassName(MTC_SVC, "android.microntek.mtcser.BlueToothService");
            else if (kind == CARS) { i.setAction(CAR_PKG); i.setClassName(CAR_PKG, "app.RemoteService"); }
            else if (kind == NFORE) { i.setAction("com.nforetek.bt.service.NfServiceAvrcp"); i.setClassName(NF_PKG, "com.nforetek.bt.service.NfServiceAvrcp"); }
            else { i.setAction("com.soling.auto.BT_MUSIC_SERVICE"); i.setClassName(GOC_PKG, "com.goodocom.gocsdkfinal.btMusic.BtMusicService"); }
            final Intent it = i;
            final int k = kind;
            ui.post(new Runnable() { public void run() {
                if (thread == null || kind != k || bound) return;
                try { bound = app.bindService(it, conn, Context.BIND_AUTO_CREATE); } catch (Throwable e) { Guard.log("BT de fábrica: " + e); }
                if (k != MTC) state = bound ? "conectando" : "no disponible";
            }});
        } catch (Throwable e) {
            if (kind != MTC) state = "error " + e.getClass().getSimpleName();
        }
    }

    private static final ServiceConnection conn = new ServiceConnection() {
        public void onServiceConnected(ComponentName n, IBinder b) {
            svc = b;
            Handler w = work;
            if (w == null) return;
            tries = 0;
            w.post(hello);
        }
        public void onServiceDisconnected(ComponentName n) {
            svc = null;
            if (kind == MTC) return;                      // la canción de la Microntek llega por avisos
            state = "desconectado";                       // Android vuelve a conectar solo (BIND_AUTO_CREATE)
            link(false, false);
            changed();
        }
    };

    /** Al conectar: pedir que avise y preguntar qué suena. Si la app de fábrica todavía está arrancando, se repite. */
    private static final Runnable hello = new Runnable() { public void run() {
        IBinder b = svc;
        if (b == null) return;
        if (kind == MTC) { mtcRead(b); return; }
        if (kind == CARS) { state = carCall(b, 3, null) ? "conectado" : "la app de fábrica no respondió"; return; }   // contesta con todo lo que sabe
        boolean ok;
        if (kind == NFORE) ok = call(b, NF_CMD, 2, nforeCb, false) == 1;
        else ok = call(b, GOC_CMD, 27, gocCb, false) != ERR;
        if (ok) {
            state = "conectado";
            int c = call(b, kind == NFORE ? NF_CMD : GOC_CMD, kind == NFORE ? 4 : 31, null, false);
            if (kind == NFORE ? c >= 140 : c >= 2) link(true, false);
            ask.run();
            return;
        }
        state = "la app de fábrica no respondió";
        Handler w = work;
        if (w != null && ++tries < 24) w.postDelayed(this, 5000);
    }};

    /** Vuelve a pedir la canción y el estado (la respuesta llega por el oyente). */
    private static final Runnable ask = new Runnable() { public void run() {
        IBinder b = svc;
        if (b == null) return;
        if (kind == NFORE) { call(b, NF_CMD, 27, null, false); call(b, NF_CMD, 28, null, false); }
        else if (kind == GOC) {
            call(b, GOC_CMD, 25, null, false);
            int st = call(b, GOC_CMD, 36, null, false);
            if (st == 1 || st == 2) { playing = st == 1; changed(); }
        }
    }};

    /** Microntek: la canción que ya sonaba cuando abrió StradaOS. Se lee una vez y se suelta el servicio. */
    private static void mtcRead(IBinder b) {
        Parcel d = Parcel.obtain(), r = Parcel.obtain(), d2 = Parcel.obtain(), r2 = Parcel.obtain();
        try {
            d.writeInterfaceToken(MTC_IF);
            b.transact(3, d, r, 0);
            r.readException();
            if (r.readByte() >= 1) {
                d2.writeInterfaceToken(MTC_IF);
                b.transact(47, d2, r2, 0);
                r2.readException();
                final String s = r2.readString();
                ui.post(new Runnable() { public void run() {
                    if (kind != MTC || title != null || listener == null) return;
                    if (connected == null) link(true, false);
                    mtcSong(s);
                    changed();
                }});
            }
        } catch (Throwable e) {
            Guard.log("Microntek, lectura: " + e);
        } finally { d.recycle(); r.recycle(); d2.recycle(); r2.recycle(); }
        svc = null;
        ui.post(new Runnable() { public void run() {
            if (kind == MTC && bound) { bound = false; try { app.unbindService(conn); } catch (Throwable ignored) { } }
        }});
    }

    // ───────────────────────── CarService (#179) ─────────────────────────

    private static final String CAR_CMD = "com.car.ipc.IRemote", CAR_CB = "com.car.ipc.ICallback";
    private static final String[] CAR_KEYS = {"bt.a2dpState", "bt.playState", "bt.id3Title", "bt.id3Artist", "bt.id3Album"};
    private static String carT, carA, carAl;       // solo en el hilo principal

    /** 1 = orden (nombre), 3 = anotarse, 4 = salirse. Ninguna trae respuesta. */
    private static boolean carCall(IBinder b, int code, String cmd) {
        Parcel d = Parcel.obtain();
        try {
            d.writeInterfaceToken(CAR_CMD);
            if (code == 1) {
                d.writeString(cmd);
                Bundle x = new Bundle();
                x.putString("_ipc_caller", app.getPackageName());
                d.writeInt(1);
                x.writeToParcel(d, 0);
            } else {
                d.writeStringArray(code == 3 ? CAR_KEYS : null);
                d.writeStrongBinder(carCb);
                if (code == 3) d.writeInt(1);              // que mande de una vez lo que ya sabe
            }
            return b.transact(code, d, null, IBinder.FLAG_ONEWAY);
        } catch (Throwable e) {
            return false;
        } finally { d.recycle(); }
    }

    private static final Binder carCb = new Binder() {
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code != 1) {
                if (code == INTERFACE_TRANSACTION && out != null) { out.writeString(CAR_CB); return true; }
                return super.onTransact(code, in, out, flags);
            }
            try {
                in.enforceInterface(CAR_CB);
                if (in.readInt() != 0) {
                    final Bundle x = Bundle.CREATOR.createFromParcel(in);
                    ui.post(new Runnable() { public void run() { carUpdate(x); } });
                }
            } catch (Throwable e) { Guard.log("CarService: " + e); }
            return true;
        }
    };

    private static void carUpdate(Bundle x) {
        if (kind != CARS || listener == null) return;
        try {
            String id = x.getString("id");
            if ("bt.a2dpState".equals(id)) {
                boolean on = x.getInt("value", 0) == 2;
                if (!on) { carT = carA = carAl = null; ui.removeCallbacks(carSong); }
                link(on, false);                           // Android ya avisa la conexión en esa pantalla
                changed();
            } else if ("bt.playState".equals(id)) {
                playing = x.getInt("value", 0) == 1;
                changed();
            } else if (id != null && id.startsWith("bt.id3")) {
                String v = x.getString("value");
                if (id.endsWith("Title")) carT = v; else if (id.endsWith("Artist")) carA = v; else carAl = v;
                // el título, el artista y el álbum llegan en avisos aparte: se juntan
                ui.removeCallbacks(carSong);
                ui.postDelayed(carSong, 200);
            }
        } catch (Throwable e) { Guard.log("CarService: " + e); }
    }

    private static final Runnable carSong = new Runnable() { public void run() { song(carT, carA, carAl); changed(); } };

    private static final int ERR = Integer.MIN_VALUE;

    /** Una orden sin datos (o con el oyente). Devuelve el número de la respuesta (0 si no trae) o ERR si falló. */
    private static int call(IBinder b, String iface, int code, IBinder arg, boolean oneway) {
        Parcel d = Parcel.obtain(), r = oneway ? null : Parcel.obtain();
        try {
            d.writeInterfaceToken(iface);
            if (arg != null) d.writeStrongBinder(arg);
            b.transact(code, d, r, oneway ? IBinder.FLAG_ONEWAY : 0);
            if (r == null) return 0;
            r.readException();
            return r.dataAvail() >= 4 ? r.readInt() : 0;
        } catch (Throwable e) {
            return ERR;
        } finally {
            d.recycle();
            if (r != null) r.recycle();
        }
    }

    // ───────────────────────── nFore: oyente ─────────────────────────

    private static final Binder nforeCb = new Binder() {
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code < FIRST_CALL_TRANSACTION || code > LAST_CALL_TRANSACTION) {
                if (code == INTERFACE_TRANSACTION && out != null) { out.writeString(NF_CB); return true; }
                return super.onTransact(code, in, out, flags);
            }
            try {
                in.enforceInterface(NF_CB);
                switch (code) {
                    case 1: again(); break;
                    case 2: {                             // dirección, estado de antes, estado (140 o más = conectado)
                        in.readString(); in.readInt();
                        link(in.readInt() >= 140, true);
                        if (Boolean.TRUE.equals(connected)) again();
                        changed();
                        break;
                    }
                    case 8: {                             // 1 título, 2 artista, 3 álbum, 7 duración en ms
                        int[] id = in.createIntArray();
                        String[] tx = in.createStringArray();
                        String t = null, a = null, al = null;
                        long len = -1;
                        for (int i = 0; id != null && tx != null && i < id.length && i < tx.length; i++) {
                            if (id[i] == 1) t = tx[i];
                            else if (id[i] == 2) a = tx[i];
                            else if (id[i] == 3) al = tx[i];
                            else if (id[i] == 7 && tx[i] != null) try { len = Long.parseLong(tx[i].trim()); } catch (Throwable ignored) { }
                        }
                        song(t, a, al);
                        if (len > 0) durMs = len;
                        changed();
                        break;
                    }
                    case 9: {
                        long len = in.readLong(), pos = in.readLong();
                        status(in.readByte());
                        if (len > 0) durMs = len;
                        if (pos >= 0 && pos < 0xFFFFFFFFL) posMs = pos;
                        changed();
                        break;
                    }
                    case 12: status(in.readByte()); again(); changed(); break;
                    case 13: again(); break;
                    case 16: { long pos = in.readLong(); if (pos >= 0 && pos < 0xFFFFFFFFL) { posMs = pos; changed(); } break; }
                    default: break;
                }
            } catch (Throwable e) { Guard.log("nFore: " + e); }
            if (out != null && (flags & IBinder.FLAG_ONEWAY) == 0) out.writeNoException();
            return true;
        }
    };

    /** 1 = sonando (3 y 4 = adelantando o devolviendo), 0 y 2 = quieto, -1 = error. */
    private static void status(byte st) {
        if (st == 1 || st == 3 || st == 4) playing = Boolean.TRUE;
        else if (st == 0 || st == 2) playing = Boolean.FALSE;
    }

    private static void again() {
        Handler w = work;
        if (w == null) return;
        w.removeCallbacks(ask);
        w.postDelayed(ask, 250);
    }

    // ───────────────────────── Goodocom: oyente ─────────────────────────

    private static final Binder gocCb = new Binder() {
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws RemoteException {
            if (code < FIRST_CALL_TRANSACTION || code > LAST_CALL_TRANSACTION) {
                if (code == INTERFACE_TRANSACTION && out != null) { out.writeString(GOC_CB); return true; }
                return super.onTransact(code, in, out, flags);
            }
            try {
                in.enforceInterface(GOC_CB);
                switch (code) {
                    case 2: {                             // 1 = sonando, 2 = en pausa
                        int st = in.readInt();
                        if (st == 1 || st == 2) { playing = st == 1; changed(); }
                        break;
                    }
                    case 3: {
                        long pos = in.readLong(), len = in.readLong();
                        if (pos >= 0) posMs = pos;
                        if (len > 0) durMs = len;
                        changed();
                        break;
                    }
                    case 4:                               // nombre, artista, álbum (y una carátula que siempre llega vacía)
                        if (in.readInt() != 0) { String t = in.readString(), a = in.readString(); song(t, a, in.readString()); changed(); }
                        break;
                    case 5: {
                        boolean on = in.readInt() == 1;
                        link(on, true);
                        if (on) again();
                        changed();
                        break;
                    }
                    default: break;
                }
            } catch (Throwable e) { Guard.log("Goodocom: " + e); }
            if (out != null && (flags & IBinder.FLAG_ONEWAY) == 0) out.writeNoException();
            return true;
        }
    };
}
