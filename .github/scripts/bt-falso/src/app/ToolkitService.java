package app;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import com.falso.bt.App;

/** Imita com.syu.ms de las FYT (#127, #129): el módulo 0 lleva la fuente del sonido; el 2 (Bluetooth) no contesta nada. */
public class ToolkitService extends Service {
    public static void pon(final int f) {
        App.fuente = f;
        App.avisa("com.syu.ipc.IModuleCallback", 1, new App.Llena() { public void en(Parcel d) {
            d.writeInt(0); d.writeIntArray(new int[]{f}); d.writeFloatArray(null); d.writeStringArray(null); } });
    }

    private static final class Modulo extends Binder {
        final int id;
        Modulo(int i) { id = i; }
        @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
            if (code > 100) return super.onTransact(code, in, out, flags);
            in.enforceInterface("com.syu.ipc.IRemoteModule");
            if (code == 1) {
                int c = in.readInt();
                int[] v = in.createIntArray();
                App.log("orden " + id + ":" + c + (v != null && v.length > 0 ? "=" + v[0] : ""));
                if (id == 0 && c == 0 && v != null) pon(v[0]);
            } else if (code == 3 && id == 0) {
                IBinder cb = in.readStrongBinder();
                if (in.readInt() == 0) { App.oyentes.add(cb); pon(App.fuente); }
            }
            return true;
        }
    }

    @Override public IBinder onBind(Intent i) {
        return new Binder() {
            @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
                if (code != 1) return super.onTransact(code, in, out, flags);
                in.enforceInterface("com.syu.ipc.IRemoteToolkit");
                int id = in.readInt();
                out.writeNoException();
                out.writeStrongBinder(new Modulo(id));
                return true;
            }
        };
    }
}
