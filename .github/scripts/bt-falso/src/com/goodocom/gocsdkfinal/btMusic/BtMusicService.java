package com.goodocom.gocsdkfinal.btMusic;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import com.falso.bt.App;

/** Imita la música de Goodocom / Soling (#132): getBtMusicInfo devuelve vacío y la canción llega después por el oyente. */
public class BtMusicService extends Service {
    private static final String CB = "com.soling.autosdk.bt.music.IBTMusicListener";
    private static final Handler H = new Handler(android.os.Looper.getMainLooper());
    private static int fallos = 1;   // la primera vez, como cuando la app de fábrica todavía está arrancando

    public static void cancion() {
        H.postDelayed(new Runnable() { public void run() { App.avisa(CB, 4, new App.Llena() { public void en(Parcel d) {
            d.writeInt(1); d.writeString(App.titulo); d.writeString(App.artista); d.writeString(null); d.writeParcelable(null, 0); } }); } }, 100);
    }

    @Override public IBinder onBind(Intent i) {
        return new Binder() {
            @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
                if (code > 100) return super.onTransact(code, in, out, flags);
                in.enforceInterface("com.soling.autosdk.bt.music.IBTMusicManager");
                int r = 0;
                if (code == 27) {
                    if (fallos-- > 0) throw new NullPointerException("todavía arrancando");
                    App.oyentes.add(in.readStrongBinder());
                } else if (code == 28) App.oyentes.remove(in.readStrongBinder());
                else if (code == 25) cancion();
                else if (code == 31) r = 3;
                else if (code == 36) r = App.suena ? 1 : 2;
                else {
                    App.log("boton " + code);
                    if (code == 9 || code == 10) {
                        App.suena = code == 10;
                        H.post(new Runnable() { public void run() { App.avisa(CB, 2, new App.Llena() { public void en(Parcel d) { d.writeInt(App.suena ? 1 : 2); } }); } });
                    }
                }
                if (out != null) { out.writeNoException(); out.writeInt(r); }
                return true;
            }
        };
    }
}
