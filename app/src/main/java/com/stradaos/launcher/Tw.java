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
 */
final class Tw {
    static final String PKG = "com.tw.bt";
    static final String GET_ID3 = "com.unisound.intent.action.GET_ID3_INFO";
    static final String SEND_ID3 = "com.unisound.intent.action.SEND_ID3_INFO";
    static final String BT_CONNECTED = "com.android.bt.connected";
    private static final String XT_PKG = "com.tw.service.xt", XT_CLS = "com.tw.service.xt.CommandService";
    private static final String XT_IFACE = "com.tw.service.xt.aidl.ITWCommandAidl";

    /** Para el diagnóstico. */
    static boolean present;
    static int asked, got;
    static long lastAt;
    static String last = "ninguno", xt = "sin conectar";

    private static IBinder xtBinder;
    private static boolean binding;

    private Tw() { }

    static boolean check(Context c) {
        try { c.getPackageManager().getPackageInfo(PKG, 0); present = true; }
        catch (Throwable e) { present = false; }
        return present;
    }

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
        public void onServiceConnected(ComponentName n, IBinder s) { xtBinder = s; binding = false; xt = "conectado"; }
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

    static String report() {
        if (!present) return "Pantalla TW (com.tw.bt): no aplica";
        return "Pantalla TW (com.tw.bt): pedidos " + asked + " · avisos " + got
            + (lastAt > 0 ? ", el último hace " + ((SystemClock.elapsedRealtime() - lastAt) / 1000) + " s: " + last : "")
            + "\n  botones por el servicio del equipo: " + xt;
    }
}
