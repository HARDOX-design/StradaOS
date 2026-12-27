package com.nforetek.bt.service;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Parcel;
import com.falso.bt.App;

/** Imita el servicio AVRCP de nFore (#169): mismos números y mismos avisos. */
public class NfServiceAvrcp extends Service {
    private static final String CB = "com.nforetek.bt.aidl.INfCallbackAvrcp";
    private final Handler h = new Handler();

    @Override public IBinder onBind(Intent i) {
        return new Binder() {
            @Override protected boolean onTransact(final int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
                if (code > 100) return super.onTransact(code, in, out, flags);
                in.enforceInterface("com.nforetek.bt.aidl.INfCommandAvrcp");
                int r = 1;
                if (code == 2) App.oyentes.add(in.readStrongBinder());
                else if (code == 3) App.oyentes.remove(in.readStrongBinder());
                else if (code == 4) r = 140;
                else if (code == 27) h.post(new Runnable() { public void run() { App.avisa(CB, 8, new App.Llena() { public void en(Parcel d) {
                    d.writeIntArray(new int[]{1, 2, 3, 7}); d.writeStringArray(new String[]{App.titulo, App.artista, "Disco", "200000"}); } }); } });
                else if (code == 28) h.post(new Runnable() { public void run() { App.avisa(CB, 9, new App.Llena() { public void en(Parcel d) {
                    d.writeLong(200000); d.writeLong(30000); d.writeByte((byte) (App.suena ? 1 : 2)); } }); } });
                else {
                    App.log("boton " + code);
                    if (code == 11) App.suena = true;
                    if (code == 13) App.suena = false;
                    if (code == 11 || code == 13) h.post(new Runnable() { public void run() { App.avisa(CB, 12, new App.Llena() { public void en(Parcel d) {
                        d.writeByte((byte) (App.suena ? 1 : 2)); } }); } });
                }
                if (out != null) { out.writeNoException(); out.writeInt(r); }
                return true;
            }
        };
    }
}
