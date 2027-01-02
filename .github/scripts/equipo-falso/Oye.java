package com.falso.equipo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * 2.63, solo para la regresión: hace de las apps de fábrica que avisan con broadcasts (com.tw.music, com.acloud.stub.localmusic,
 * com.android.fmradio, com.tw.radio y la com.tw.bt de las T3; ver UnitMusic y Tw). Anota en el registro (EQFALSO) cada botón que le
 * llega y contesta lo que contestan ellas. «com.falso.equipo.PON --es t TITULO --ei cel 1|2» cambia lo que dice.
 */
public class Oye extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction(), p = c.getPackageName();
        android.content.SharedPreferences s = c.getSharedPreferences("x", 0);
        if (a.endsWith(".PON")) { s.edit().putString("t", i.getStringExtra("t")).putInt("cel", i.getIntExtra("cel", 1)).commit(); return; }
        int n = i.getIntExtra("action", -1);
        if (a.startsWith("com.txznet")) {
            if (a.contains(".btmusic.") && n == 8) c.sendBroadcast(new Intent("com.txznet.launcher.btmusic.action.recv").putExtra("action", 1)
                .putExtra("title", s.getString("t", "")).putExtra("artist", "Artista_T3").putExtra("picUrl", "").putExtra("packageName", p));
            else if (a.contains(".bt.") && n == 3) c.sendBroadcast(new Intent("com.txznet.launcher.bt.action.recv").putExtra("action", s.getInt("cel", 1)).putExtra("packageName", p));
            else if (a.contains(".radio.") && n == 10) c.sendBroadcast(new Intent("com.txznet.launcher.radio.action.recv").putExtra("action", 1)
                .putExtra("frequency", 981f).putExtra("packageName", p));
            else Log.i("EQFALSO", p + ": txz " + n);
            return;
        }
        Log.i("EQFALSO", p + ": " + a.substring(a.lastIndexOf('.') + 1));
    }
}
