package app;

import android.os.Bundle;
import android.os.Parcel;
import com.falso.bt.App;

/** Imita com.car.service/app.RemoteService (#179): reparte la canción a los que se anotan y recibe órdenes por nombre. */
public class RemoteService extends android.app.Service {
    static final String CMD = "com.car.ipc.IRemote", CB = "com.car.ipc.ICallback";
    @Override public android.os.IBinder onBind(android.content.Intent i) { return b; }

    static void da(android.os.IBinder o, String id, Object v) {
        Bundle x = new Bundle();
        x.putString("id", id);
        if (v instanceof Integer) x.putInt("value", (Integer) v); else x.putString("value", (String) v);
        Parcel d = Parcel.obtain();
        try { d.writeInterfaceToken(CB); d.writeInt(1); x.writeToParcel(d, 0); o.transact(1, d, null, android.os.IBinder.FLAG_ONEWAY); }
        catch (Throwable e) { App.log("oyente: " + e); App.oyentes.remove(o); }
        finally { d.recycle(); }
    }
    public static void todos(String id, Object v) { for (android.os.IBinder o : new java.util.ArrayList<android.os.IBinder>(App.oyentes)) da(o, id, v); }

    private final android.os.Binder b = new android.os.Binder() {
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
            if (code < 1 || code > 4) return super.onTransact(code, in, out, flags);
            in.enforceInterface(CMD);
            if (code == 1) {
                String c = in.readString();
                App.log("boton " + c);
                if ("bt.btavPlayPause".equals(c)) { App.suena = !App.suena; todos("bt.playState", App.suena ? 1 : 2); }
            } else if (code == 3) {
                String[] k = in.createStringArray();
                android.os.IBinder o = in.readStrongBinder();
                App.oyentes.add(o);
                App.log("se anoto a " + java.util.Arrays.toString(k));
                if (in.readInt() != 0) for (String s : k)
                    da(o, s, "bt.a2dpState".equals(s) ? (Object) 2 : "bt.playState".equals(s) ? (Object) (App.suena ? 1 : 2)
                        : "bt.id3Title".equals(s) ? App.titulo : "bt.id3Artist".equals(s) ? App.artista : null);
            } else if (code == 4) { in.createStringArray(); App.oyentes.remove(in.readStrongBinder()); App.log("se salio"); }
            return true;
        }
    };
}
