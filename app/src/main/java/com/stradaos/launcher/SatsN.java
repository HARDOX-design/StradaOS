package com.stradaos.launcher;

import android.annotation.TargetApi;
import android.location.GnssStatus;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;

/** Android 7+ (API 24): satélites con GnssStatus. Solo se carga desde {@link Sats} con SDK_INT >= 24. */
@TargetApi(24)
final class SatsN {
    private SatsN() { }

    static Object start(LocationManager lm) {
        GnssStatus.Callback cb = new GnssStatus.Callback() {
            @Override public void onSatelliteStatusChanged(GnssStatus st) {
                int s = st.getSatelliteCount(), u = 0;
                for (int i = 0; i < s; i++) if (st.usedInFix(i)) u++;
                Sats.report(s, u);
            }
        };
        lm.registerGnssStatusCallback(cb, new Handler(Looper.getMainLooper()));
        return cb;
    }

    static void stop(LocationManager lm, Object cb) {
        lm.unregisterGnssStatusCallback((GnssStatus.Callback) cb);
    }
}
