package com.tw.service.xt;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.util.Log;

/**
 * 2.55.2 (Phil Gable), solo para la regresión: imita el servicio de comandos de las pantallas TW / Topway
 * (com.tw.service.xt/.CommandService, interfaz com.tw.service.xt.aidl.ITWCommandAidl). Anota en el registro (etiqueta
 * TWFALSO) cada botón que le llega: 23 = play/pausa, 24 = anterior, 25 = siguiente. Con «build.sh SALIDA.apk com.tw.bt»
 * la misma app hace de la app Bluetooth de la TW (StradaOS solo mira que com.tw.bt esté instalada).
 * 2.62 (#187, #172): 1 = anotarse, 40/41 = volumen, 46 = preguntar el volumen, 67 = «btinfo» (la canción de las TW de antes).
 */
public class CommandService extends Service {
    static IBinder oyente;
    static int vol = 12;

    static void avisa(int code, int v, Bundle x) {
        if (oyente == null) return;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken("com.tw.service.xt.aidl.ITWCommandCallbackAidl");
            d.writeInt(v);
            if (x != null) x.writeToParcel(d, 0);
            oyente.transact(code, d, r, 0);
            r.readException();
        } catch (Throwable e) { Log.i("TWFALSO", "oyente: " + e); }
        finally { d.recycle(); r.recycle(); }
    }

    @Override public IBinder onBind(Intent i) {
        Log.i("TWFALSO", getPackageName() + ": onBind");
        return new Binder() {
            @Override protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws android.os.RemoteException {
                if (code >= 23 && code <= 25 || code == 1 || code == 40 || code == 41 || code == 46 || code == 67) {
                    data.enforceInterface("com.tw.service.xt.aidl.ITWCommandAidl");
                    if (code == 1) { oyente = data.readStrongBinder(); Log.i("TWFALSO", "se anoto"); }
                    else if (code != 46 && code != 67) Log.i("TWFALSO", getPackageName() + ": boton " + code);
                    if (code == 40) vol++;
                    if (code == 41) vol--;
                    if (code == 46) avisa(1, vol, null);
                    if (code == 67 && data.readInt() != 0 && "btinfo".equals(Bundle.CREATOR.createFromParcel(data).getString("type"))) {
                        Bundle x = new Bundle();
                        x.putString("action", "btinfo"); x.putString("dateType", "send");
                        x.putString("songName", "Cancion_que_ya_sonaba"); x.putString("artistName", "Artista_TW");
                        avisa(8, 1, x);
                    }
                    if (reply != null) reply.writeNoException();
                    return true;
                }
                return super.onTransact(code, data, reply, flags);
            }
        };
    }
}
