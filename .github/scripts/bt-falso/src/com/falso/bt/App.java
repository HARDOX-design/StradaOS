package com.falso.bt;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.IBinder;
import android.os.Parcel;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;

/** Solo regresión: lo común de las pantallas falsas. Todo queda en el registro con la etiqueta BTFALSO. */
public class App extends android.app.Application {
    public static String titulo = "", artista = "";
    public static boolean suena = true;
    public static int fuente = 1;
    public static final List<IBinder> oyentes = new ArrayList<IBinder>();
    public static App yo;

    public static void log(String m) { Log.i("BTFALSO", m); }

    @Override public void onCreate() {
        super.onCreate();
        yo = this;
        titulo = "Cancion_" + getPackageName().replace('.', '_');
        artista = "Artista_falso";
        if (!getPackageName().equals("android.microntek.mtcser")) return;
        IntentFilter f = new IntentFilter("com.microntek.widget.btplaypause");
        f.addAction("com.microntek.widget.btprev");
        f.addAction("com.microntek.widget.next");
        f.addAction("com.microntek.widget.check");
        registerReceiver(new BroadcastReceiver() { public void onReceive(Context c, Intent i) {
            String a = i.getAction().substring(21);
            if (!a.equals("check")) log("boton " + a);
            if (a.equals("btplaypause")) suena = !suena;
            sendBroadcast(new Intent("com.microntek.widget.btstatechange").putExtra("state", suena ? 16 : 17));
        }}, f);
    }

    public interface Llena { void en(Parcel p); }

    /** Le avisa a todos los oyentes. */
    public static void avisa(String iface, int code, Llena x) {
        for (IBinder b : new ArrayList<IBinder>(oyentes)) {
            Parcel d = Parcel.obtain(), r = Parcel.obtain();
            try {
                d.writeInterfaceToken(iface);
                x.en(d);
                b.transact(code, d, r, 0);
                r.readException();
            } catch (Throwable e) { log("oyente: " + e); oyentes.remove(b); }
            finally { d.recycle(); r.recycle(); }
        }
    }
}
