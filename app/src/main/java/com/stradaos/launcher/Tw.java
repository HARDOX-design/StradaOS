package com.stradaos.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;
import android.os.Parcel;
import android.os.SystemClock;

/**
 * Pantallas TW / Topway (chips Unisoc UIS8581A, UIS7862…; app Bluetooth de fábrica {@code com.tw.bt}), 2.47.
 *
 * Su Bluetooth del celular va por un módulo aparte: Android no ve el AVRCP ni hay sesión multimedia. Lo que suena
 * solo lo sabe {@code com.tw.bt}, que lo cuenta así (decompilado de la versión TW_THEME_Dev.20240827, exportada con
 * el botón del Diagnóstico del reproductor):
 * - Si alguien manda {@code com.unisound.intent.action.GET_ID3_INFO}, responde
 *   {@code com.unisound.intent.action.SEND_ID3_INFO} (musicTitle, musicArtist, musicProgress, musicDuration en ms)
 *   y desde ahí repite ese aviso con cada canción y cada segundo de avance, hasta que su proceso se reinicia.
 * - Al conectar un celular manda {@code com.android.bt.connected}: se vuelve a pedir.
 * - Los botones van por el servicio de comandos del equipo ({@code com.tw.service.xt/.CommandService}, interfaz
 *   {@code com.tw.service.xt.aidl.ITWCommandAidl}): btPlayMusic = 23 (play/pausa), btPre = 24, btNext = 25, que
 *   la app Bluetooth atiende. Si ese servicio no está o no deja conectarse, quedan las teclas multimedia de siempre.
 *
 * 2.62 (#187, SirLentas: TS7, sp7731e, Android 8.1; también #170): el {@code com.tw.bt} de 2021 (H20211231) NO contesta
 * GET_ID3_INFO. Leído (con jadx) de su exportación: avisa cada canción nueva con {@link #INFO} (musicTitle, «musicaArtist»)
 * y recibe antes el mismo dato del sistema con {@link #ATTR} (trackTitle, artist); si suena o no, con {@link #STATE}
 * (mPlayState: 10 = sonando). La canción que ya sonaba se le pregunta al servicio del equipo («btinfo»). Todo esto solo
 * corre mientras esa pantalla no haya contestado GET_ID3_INFO ({@link #old}): en las demás TW nada cambia.
 */
final class Tw {
    static final String PKG = "com.tw.bt";
    /** Revisión del soporte TW (se ve en el diagnóstico): para saber qué Prueba tiene instalada el usuario. */
    static final String REV = "TW 2.63 r1";
    static final String GET_ID3 = "com.unisound.intent.action.GET_ID3_INFO";
    static final String SEND_ID3 = "com.unisound.intent.action.SEND_ID3_INFO";
    static final String BT_CONNECTED = "com.android.bt.connected";
    static final String INFO = "com.tw.btmusic.info", ATTR = "com.android.getelementattrrsp",
        STATE = "com.unisound.intent.action.BT_MUSIC_PLAYING_STATE", BT_GONE = "com.android.bt.disconnected";
    private static final String XT_PKG = "com.tw.service.xt", XT_CLS = "com.tw.service.xt.CommandService";
    private static final String XT_IFACE = "com.tw.service.xt.aidl.ITWCommandAidl";

    /** Para el diagnóstico. */
    static boolean present;
    static int asked, got;
    static long lastAt;
    static String last = "ninguno", xt = "sin conectar";
    /** 2.55.2 (Phil): botones que fueron a una app de la pantalla (Apple Music…) en vez del Bluetooth de la TW. */
    static int appSent;
    static String appLast = "ninguna";
    /** 2.62: avisos del Bluetooth TW de antes (2021) y el último. */
    static int oldGot;
    static String oldLast = "ninguno";
    /** Solo para la regresión (gancho «tw-viejo:0»): como la 2.61, para ver el «antes». */
    static boolean oldTestOff;

    private static IBinder xtBinder;
    private static boolean binding;

    private Tw() { }

    static boolean check(Context c) {
        try { c.getPackageManager().getPackageInfo(PKG, 0); present = true; }
        catch (Throwable e) { present = false; }
        return present;
    }

    /** El Bluetooth de esta TW es de los que no contestan GET_ID3_INFO (se le preguntó y nunca respondió). */
    static boolean old() { return present && !oldTestOff && asked > 0 && got == 0; }

    /** Le pide a com.tw.bt la canción (y que siga avisando). */
    static void ask(Context c) {
        if (!present) return;
        try {
            Intent i = new Intent(GET_ID3);
            i.setPackage(PKG);
            c.sendBroadcast(i);
            asked++;
        } catch (Throwable ignored) { }
    }

    static void noteReceived(String title, String artist, long pos, long dur) {
        got++;
        lastAt = SystemClock.elapsedRealtime();
        last = "«" + title + "» — " + artist + (pos >= 0 ? " · " + (pos / 1000) + "/" + (dur / 1000) + " s" : "");
    }

    static void bind(Context c) {
        if (!present || binding || xtBinder != null) return;
        binding = true;
        try {
            Intent i = new Intent("com.tw.service.xt.CommandService.Bind");
            i.setClassName(XT_PKG, XT_CLS);
            if (!c.getApplicationContext().bindService(i, conn, Context.BIND_AUTO_CREATE)) {
                xt = "no disponible";
                binding = false;
            }
        } catch (Throwable e) {
            xt = "sin permiso";
            binding = false;
        }
    }

    private static final ServiceConnection conn = new ServiceConnection() {
        public void onServiceConnected(ComponentName n, IBinder s) { xtBinder = s; binding = false; xt = "conectado"; listening = false; }
        public void onServiceDisconnected(ComponentName n) { xtBinder = null; binding = false; xt = "desconectado"; }
    };

    /** which: 1 siguiente, -1 anterior, 0 play/pausa. false = no se pudo (se usan las teclas multimedia). */
    static boolean command(Context c, int which) {
        if (!present) return false;
        IBinder b = xtBinder;
        if (b == null || !b.isBinderAlive()) { xtBinder = null; bind(c); return false; }
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(XT_IFACE);
            b.transact(which > 0 ? 25 : which < 0 ? 24 : 23, d, r, 0);
            r.readException();
            BtBridge.log("TW: botón " + (which > 0 ? "siguiente" : which < 0 ? "anterior" : "play/pausa") + " por el servicio del equipo");
            return true;
        } catch (Throwable e) {
            xt = "error " + e.getClass().getSimpleName();
            return false;
        } finally {
            d.recycle();
            r.recycle();
        }
    }

    // ───────────────────────── 2.62: servicio del equipo, canción de antes y volumen ─────────────────────────
    // Órdenes de ITWCommandAidl: 1 = escuchar (ITWCommandCallbackAidl), 40 = subir volumen, 41 = bajar, 46 = preguntar el
    // volumen, 67 = pregunta general (Bundle). Avisos: 1 = volumen de la pantalla, 8 = respuesta general.
    private static final String XT_CB = "com.tw.service.xt.aidl.ITWCommandCallbackAidl";
    interface Song { void onTwSong(String title, String artist); }   // en el hilo principal
    static Song song;
    static Runnable onVolume;
    private static boolean listening;
    private static final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());

    /** El volumen de esta pantalla no es el de Android: los toques de − y + van por el servicio del equipo. */
    static boolean volOwn;
    /** Volumen que avisó la pantalla (-1 = no lo ha dicho) y el mayor visto. */
    static volatile int volNow = -1, volTop = 30;

    private static final android.os.Binder cb = new android.os.Binder() {
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
            if (code < FIRST_CALL_TRANSACTION || code > LAST_CALL_TRANSACTION) {
                if (code == INTERFACE_TRANSACTION && out != null) { out.writeString(XT_CB); return true; }
                return super.onTransact(code, in, out, flags);
            }
            try {
                in.enforceInterface(XT_CB);
                if (code == 1) {
                    int v = in.readInt();
                    if (v >= 0 && v <= 100) {
                        volNow = v;
                        if (v > volTop) volTop = v;
                        ui.post(new Runnable() { public void run() { Runnable r = onVolume; if (r != null && volOwn) r.run(); } });
                    }
                } else if (code == 8 && in.readInt() != 0) {
                    android.os.Bundle b = android.os.Bundle.CREATOR.createFromParcel(in);
                    if ("btinfo".equals(b.getString("action"))) {
                        final String t = b.getString("songName"), a = b.getString("artistName");
                        ui.post(new Runnable() { public void run() { Song s = song; if (s != null && old()) s.onTwSong(t, a); } });
                    }
                }
            } catch (Throwable e) { Guard.log("TW, aviso del equipo: " + e); }
            if (out != null && (flags & IBinder.FLAG_ONEWAY) == 0) out.writeNoException();
            return true;
        }
    };

    /** Una orden al servicio del equipo. «arg»: 0 = sin datos, 1 = el oyente, 2 = la pregunta «btinfo». */
    private static boolean xtCall(int code, int arg) {
        IBinder b = xtBinder;
        if (!present || b == null || !b.isBinderAlive()) return false;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(XT_IFACE);
            if (arg == 1) d.writeStrongBinder(cb);
            else if (arg == 2) {
                android.os.Bundle q = new android.os.Bundle();
                q.putString("type", "btinfo");
                d.writeInt(1);
                q.writeToParcel(d, 0);
            }
            if (!b.transact(code, d, r, 0)) return false;
            r.readException();
            return true;
        } catch (Throwable e) {
            return false;
        } finally {
            d.recycle();
            r.recycle();
        }
    }

    private static boolean listen() {
        if (!listening) listening = xtCall(1, 1);
        return listening;
    }

    /** Solo en las TW de antes: qué canción está sonando (la respuesta llega a {@link #song}). */
    static void askOld() { if (old() && listen()) xtCall(67, 2); }

    /** 2.63 (#145): un botón a la música USB de fábrica (com.tw.media), que los recibe por el servicio del equipo. */
    static boolean music(int code) {
        IBinder b = xtBinder;
        return b != null && b.isBinderAlive() && !oldTestOff && xtCall(code, 0);
    }

    // ── 2.63 (Anselmo, TikTok; también las T3 del #170): TW con com.tw.bt «1.0» (2023, chip T3, Android 8.1). SOPORTE A ESA
    // PANTALLA. No contesta GET_ID3_INFO, no manda los avisos de la 2.62 ni tiene el servicio del equipo. Sí atiende las órdenes
    // del asistente de voz TXZ (leído de su exportación): btmusic.action.send con action 8 = «¿qué suena?» (contesta
    // btmusic.action.recv con title y artist), 6 = siguiente, 7 = anterior, 4 = play/pausa; bt.action.send 3 = «¿hay celular?»
    // (contesta bt.action.recv, action 1 = conectado, 2 = no). Solo se pregunta a las TW que no contestaron lo de siempre.
    static final String TXZ_SONG = "com.txznet.launcher.btmusic.action.recv", TXZ_BT = "com.txznet.launcher.bt.action.recv";
    private static final String TXZ_ASK = "com.txznet.launcher.btmusic.action.send", TXZ_ASK_BT = "com.txznet.launcher.bt.action.send";
    static int txzGot, txzAsked;
    static String txzLast = "ninguno";
    /** null = no lo ha dicho. */
    static Boolean txzPhone;

    private static boolean txz(Context c, String action, int n) {
        if (!old()) return false;
        try {
            Intent i = new Intent(action);
            i.setPackage(PKG);
            i.putExtra("action", n);
            c.sendBroadcast(i);
            return true;
        } catch (Throwable e) { return false; }
    }

    /** ¿Qué canción del celular suena y sigue conectado? (las respuestas llegan a NowPlaying). */
    static void askTxz(Context c) {
        if (txz(c, TXZ_ASK_BT, 3) && txz(c, TXZ_ASK, 8)) txzAsked++;
    }

    /** Un botón al celular. false = esa pantalla no usa este camino. */
    static boolean txzCommand(Context c, int which) {
        if (txzGot == 0 || !txz(c, TXZ_ASK, which > 0 ? 6 : which < 0 ? 7 : 4)) return false;
        BtBridge.log("TW T3: botón " + (which > 0 ? "siguiente" : which < 0 ? "anterior" : "play/pausa") + " al Bluetooth");
        return true;
    }

    /** Sube o baja el volumen por el servicio del equipo. false = esa pantalla no lo tiene o no está conectado. */
    static boolean volume(int dir) {
        if (!present || oldTestOff) return false;
        boolean ear = listen();
        if (!xtCall(dir > 0 ? 40 : 41, 0)) return false;
        if (ear) ui.postDelayed(new Runnable() { public void run() { xtCall(46, 0); } }, 250);
        return true;
    }

    static String report() {
        if (!present) return "Pantalla TW (com.tw.bt): no aplica";
        return "Pantalla TW (com.tw.bt): pedidos " + asked + " · avisos " + got
            + (lastAt > 0 ? ", el último hace " + ((SystemClock.elapsedRealtime() - lastAt) / 1000) + " s: " + last : "")
            + "\n  botones por el servicio del equipo: " + xt
            + (old() ? "\n  Bluetooth TW de antes: " + oldGot + " avisos: " + oldLast : "")
            + (txzAsked > 0 ? "\n  Bluetooth TW T3: pedidos " + txzAsked + " · respuestas " + txzGot + " · celular " + (txzPhone == null ? "no lo dice" : txzPhone ? "conectado" : "no conectado") + " · " + txzLast : "")
            + TwSound.report()
            + (volOwn || volNow >= 0 ? "\n  volumen de la pantalla: " + (volNow < 0 ? "no lo dice" : String.valueOf(volNow)) + (volOwn ? " (botones por el servicio del equipo)" : "") : "")
            + (appSent > 0 ? "\n  botones a una app de la pantalla: " + appSent + " · " + appLast : "");
    }
}
