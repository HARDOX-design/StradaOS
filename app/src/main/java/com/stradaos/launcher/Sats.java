package com.stradaos.launcher;

import android.location.GpsSatellite;
import android.location.GpsStatus;
import android.location.LocationManager;
import android.os.Build;
import android.os.SystemClock;

/**
 * 2.47.2: cuántos satélites ve el GPS de la pantalla y cuántos usa, para el «Diagnóstico del mapa». Sirve para saber
 * con una sola foto si el GPS del equipo funciona (satélites a la vista) o si no le llega nada (antena desconectada,
 * bajo techo). Solo mira: no cambia cómo StradaOS usa la ubicación.
 * Android 7+ usa GnssStatus (en {@link SatsN}, aparte para que Android 4.x nunca cargue esa clase); antes, GpsStatus.
 */
final class Sats {
    private Sats() { }

    static volatile int seen = -1, used = -1;   // -1 = el GPS todavía no ha dicho nada
    static volatile long at;                    // elapsedRealtime del último informe
    private static GpsStatus.Listener legacy;
    private static Object modern;
    private static LocationManager lm;

    static void report(int s, int u) {
        seen = s;
        used = u;
        at = SystemClock.elapsedRealtime();
    }

    static synchronized void start(LocationManager m) {
        if (m == null || lm != null) return;
        lm = m;
        try {
            if (Build.VERSION.SDK_INT >= 24) { modern = SatsN.start(m); return; }
            legacy = new GpsStatus.Listener() {
                public void onGpsStatusChanged(int event) {
                    if (event != GpsStatus.GPS_EVENT_SATELLITE_STATUS) return;
                    try {
                        GpsStatus st = lm.getGpsStatus(null);
                        if (st == null) return;
                        int s = 0, u = 0;
                        for (GpsSatellite g : st.getSatellites()) { s++; if (g.usedInFix()) u++; }
                        report(s, u);
                    } catch (Throwable ignored) { }
                }
            };
            m.addGpsStatusListener(legacy);
        } catch (Throwable ignored) { }
    }

    static synchronized void stop() {
        if (lm == null) return;
        try {
            if (modern != null) SatsN.stop(lm, modern);
            if (legacy != null) lm.removeGpsStatusListener(legacy);
        } catch (Throwable ignored) { }
        modern = null;
        legacy = null;
        lm = null;
    }

    /** Línea del diagnóstico, en español (Main.mapDiag la traduce con I18n.lines). */
    static String line() {
        if (seen < 0) return "Satélites: el GPS no ha informado ninguno";
        long ago = (SystemClock.elapsedRealtime() - at) / 1000;
        return "Satélites: " + seen + " a la vista · " + used + " en uso" + (ago > 30 ? " (hace " + ago + " s)" : "");
    }
}
