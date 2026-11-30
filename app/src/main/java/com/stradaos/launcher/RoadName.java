package com.stradaos.launcher;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 2.43 (#85, RGalindo2004): nombre de la vía por la que va el carro, para la etiqueta debajo de la flecha del mapa
 * (como en Waze), también sin ruta.
 *
 * Con el mapa sin conexión (.map) y el carro dentro de él, se lee del archivo (OfflineMap.roadNameAt): no gasta
 * internet y responde al momento. Si no, se le pregunta a Photon (el mismo servicio de la búsqueda), con calma para no
 * abusar del servicio gratuito: como mucho una consulta cada 12 s y solo tras moverse 60 m; lo ya preguntado se
 * recuerda por zonas de ~50 m y, si una consulta falla, se espera un minuto. Todo en un hilo aparte; el mapa lee
 * {@link #current()} al dibujar.
 */
final class RoadName {
    private RoadName() { }

    private static volatile String name;
    private static volatile double nameLat = Double.NaN, nameLon;
    private static volatile boolean busy;
    private static volatile boolean fromFile;
    private static double qLat = Double.NaN, qLon;   // dónde fue la última consulta
    private static float qBr = Float.NaN;
    private static long qAt, failAt;
    private static double lastLat = Double.NaN, lastLon;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    /** El mapa: para redibujar cuando llega un nombre nuevo. */
    static Runnable onChange;

    private static final LinkedHashMap<Long, String> cache = new LinkedHashMap<Long, String>(64, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<Long, String> e) { return size() > 300; }
    };

    /** Nombre para mostrar ahora (null = nada): se olvida si el carro ya se alejó mucho de donde se supo. */
    static String current() {
        if (demo != null) return demo;
        String n = name;
        if (n == null || Double.isNaN(lastLat) || Double.isNaN(nameLat)) return null;
        double far = fromFile ? 80 : 350;
        return OfflineMap.distM(nameLat, nameLon, lastLat, lastLon) > far ? null : n;
    }

    private static volatile String demo;

    /** Pruebas (calle-demo): un nombre fijo; null vuelve a lo normal. */
    static void demo(String n, double lat, double lon) {
        demo = n;
        if (n == null) clear();
    }

    static void clear() {
        name = null; nameLat = Double.NaN; qLat = Double.NaN; qAt = 0;
    }

    /** Cada lectura del GPS (Main.feedMap). br = rumbo en grados o NaN si va despacio. */
    static void update(final Context c, final double lat, final double lon, final float br) {
        lastLat = lat; lastLon = lon;
        if (busy) return;
        final long now = SystemClock.uptimeMillis();
        final OfflineMap fm = LiveMapView.fileMap;
        final boolean file = fm != null && fm.contains(lat, lon);
        double moved = Double.isNaN(qLat) ? Double.MAX_VALUE : OfflineMap.distM(qLat, qLon, lat, lon);
        if (file) {
            boolean turned = !Float.isNaN(br) && !Float.isNaN(qBr) && Math.abs(((br - qBr) % 360 + 540) % 360 - 180) > 35;
            if (now - qAt < 1500 || (moved < 12 && !turned && fromFile)) return;
        } else {
            if (now - failAt < 60000) return;
            Long key = cell(lat, lon);
            String hit;
            boolean has;
            synchronized (cache) { has = cache.containsKey(key); hit = has ? cache.get(key) : null; }
            if (has) {
                if (moved >= 25 || fromFile) { qLat = lat; qLon = lon; qBr = br; set(hit, lat, lon, false); }
                return;
            }
            if (now - qAt < 12000 || moved < 60) return;
            if (!Nav.hasNetwork(c) || LiveMapView.isOffline()) return;
        }
        qLat = lat; qLon = lon; qBr = br; qAt = now;
        busy = true;
        final Context app = c.getApplicationContext();
        new Thread(new Runnable() { public void run() {
            String n = null;
            boolean ok = true;
            try {
                if (file) n = fm.roadNameAt(lat, lon, br);
                else {
                    n = photon(app, lat, lon);
                    synchronized (cache) { cache.put(cell(lat, lon), n == null ? "" : n); }
                }
            } catch (Throwable e) {
                ok = false;
                if (!file) failAt = SystemClock.uptimeMillis();
                android.util.Log.w("StradaMapa", "nombre de la calle: " + e);
            }
            if (ok) android.util.Log.i("StradaMapa", "calle " + (file ? "(archivo)" : "(Photon)") + ": " + n);
            final String fn = n;
            final boolean fok = ok;
            UI.post(new Runnable() { public void run() {
                busy = false;
                if (fok) set(fn == null || fn.length() == 0 ? null : fn, lat, lon, file);
            }});
        }}, "StradaCalle").start();
    }

    private static void set(String n, double lat, double lon, boolean file) {
        if (n != null && n.length() == 0) n = null;
        boolean changed = n != null && !n.equals(name);
        // sin nombre aquí: se deja el anterior hasta que current() lo olvide por distancia (evita parpadeos en los cruces)
        if (n != null) { name = n; nameLat = lat; nameLon = lon; fromFile = file; }
        if (changed && onChange != null) onChange.run();
    }

    /** Zona de ~55 m (1/2000 de grado) para recordar lo ya preguntado. */
    private static Long cell(double lat, double lon) {
        return Math.round(lat * 2000) * 1000003L + Math.round(lon * 2000);
    }

    /** Photon: la calle más cercana (capa «street», hasta 60 m); si no hay, la calle de la dirección más cercana. */
    private static volatile boolean noLayer;   // el servidor no entendió «layer=street»: se pregunta sin él

    private static String photon(Context c, double lat, double lon) throws Exception {
        String base = String.format(Locale.US, "https://photon.komoot.io/reverse?lat=%.5f&lon=%.5f&limit=1", lat, lon);
        String n = null;
        if (!noLayer) {
            try { n = pick(new String(Nav.navGet(c, base + "&radius=0.06&layer=street", 8000), "UTF-8")); }
            catch (Exception e) { noLayer = true; android.util.Log.w("StradaMapa", "Photon sin «layer»: " + e); }
        }
        if (n == null) n = pick(new String(Nav.navGet(c, base + "&radius=0.06", 8000), "UTF-8"));
        return n;
    }

    private static String pick(String raw) throws Exception {
        JSONArray fs = new JSONObject(raw).optJSONArray("features");
        if (fs == null || fs.length() == 0) return null;
        JSONObject p = fs.getJSONObject(0).optJSONObject("properties");
        if (p == null) return null;
        String n = "highway".equals(p.optString("osm_key")) || "street".equals(p.optString("type")) ? p.optString("name", "") : "";
        if (n.trim().length() == 0) n = p.optString("street", "");
        n = n.trim();
        return n.length() == 0 ? null : n;
    }
}
