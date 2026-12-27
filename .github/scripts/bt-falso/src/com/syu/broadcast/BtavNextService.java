package com.syu.broadcast;
/** Imita el servicio de los botones del inicio de com.syu.bt (#127). */
public class BtavNextService extends android.app.Service {
    @Override public android.os.IBinder onBind(android.content.Intent i) { return null; }
    @Override public int onStartCommand(android.content.Intent i, int f, int id) { com.falso.bt.App.log("boton Next"); stopSelf(); return START_NOT_STICKY; }
}
