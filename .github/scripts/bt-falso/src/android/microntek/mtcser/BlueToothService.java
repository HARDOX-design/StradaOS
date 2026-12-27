package android.microntek.mtcser;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import com.falso.bt.App;

/** Imita el servicio Bluetooth de Microntek (#167): aquí solo se lee; cualquier otra orden queda anotada como peligrosa. */
public class BlueToothService extends Service {
    @Override public IBinder onBind(Intent i) {
        return new Binder() {
            @Override protected boolean onTransact(int code, Parcel in, Parcel out, int flags) throws android.os.RemoteException {
                if (code > 100) return super.onTransact(code, in, out, flags);
                in.enforceInterface("android.microntek.mtcser.BTServiceInf");
                out.writeNoException();
                if (code == 3) out.writeByte((byte) 1);
                else if (code == 47) out.writeString(App.titulo + "\n" + App.artista + "\n ");
                else App.log("ORDEN INESPERADA " + code);
                return true;
            }
        };
    }
}
