package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.Map;

/**
 * 2.48 (#93, #96, #101): límite de velocidad de la vía y alertas de vía, con o sin ruta.
 *
 * Los datos son de OpenStreetMap y llegan por internet (Overpass) en teselas de ~1,6 km: las vías con su «maxspeed» (y
 * las demás, sin etiquetas, solo para no pegarse a la vía equivocada) y los puntos de la vía (radares, pasos a nivel,
 * reductores, peajes; los túneles salen de las vías con «tunnel=yes»). Cada tesela se guarda en la memoria de la
 * pantalla (files/vias, 21 días), así que por los caminos de siempre funciona sin internet. Sin internet ni tesela
 * guardada no sale nada (y los radares se buscan en el .map si hay uno). Los .map no traen «maxspeed».
 *
 * Todo corre en un hilo aparte que pide una tesela a la vez, con pausa entre pedidos y espera tras los errores; si un
 * servidor falla se prueba el siguiente. El cálculo del límite y de las alertas se hace en el hilo principal con lo que
 * ya está en memoria (unas miles de restas por lectura del GPS).
 */
final class RoadInfo {
    static final String TAG = "StradaVias";
    static final int CAM = 1, RAIL = 2, BUMP = 3, TOLL = 4, TUNNEL = 5;
    private static final double T = 0.015;               // lado de la tesela en grados (~1,6 km)
    private static final int FMT = 1;
    private static final long MAX_AGE = 21L * 86400000L;  // las teselas guardadas se renuevan a las 3 semanas
    private static final int MAX_FILES = 400;
    private static final String[] SERVERS = {
        "https://overpass-api.de/api/interpreter",
        "https://overpass.kumi.systems/api/interpreter",
        "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
    };
    private static final String HW = "^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|living_street|road"
        + "|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$";

    static final class Way {
        long id;
        double[] p;                    // lat0, lon0, lat1, lon1…
        double minLa, maxLa, minLo, maxLo;
        short all, fwd, bwd;           // km/h; 0 = no se sabe
    }

    static final class Poi {
        long id;                       // en los túneles, el de la vía (las dos bocas cuentan como una)
        int type;
        double la, lo;
        short sp;                      // radares: el límite que vigila, si lo trae
    }

    private static final class Tile {
        Way[] ways = new Way[0];
        Poi[] pois = new Poi[0];
        long at;                       // cuándo se bajó (System.currentTimeMillis)
        long retryAt;                  // incompleta (sin internet): cuándo volver a intentar
        boolean partial;
    }

    // ── estado que lee la pantalla (hilo principal) ──
    private static volatile int limitKmh;
    private static long limitAt;
    static volatile Poi alert;
    static volatile double alertDist;
    private static double alertFrom;
    private static long alertAt, alertSeen;
    static int demoLimit = -1;           // gancho «limite-demo»
    static boolean demoAlert;            // gancho «alerta-demo»

    private static long curId = -1, candId = -1;
    private static int candN, missN;
    private static double heading = Double.NaN;
    private static final HashMap<Long, Long> alerted = new HashMap<Long, Long>();

    // ── teselas y descarga ──
    private static final Object LOCK = new Object();
    private static final LinkedHashMap<Long, Tile> mem = new LinkedHashMap<Long, Tile>(24, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<Long, Tile> e) { return size() > 24; }
    };
    private static final LinkedList<Long> queue = new LinkedList<Long>();
    private static final HashSet<Long> pending = new HashSet<Long>();
    private static Thread worker;
    private static Context app;
    private static int server, failsInRow;
    private static long backoffUntil, lastNetAt;
    static volatile String lastInfo = "";

    private RoadInfo() { }

    /** Límite de la vía en km/h (0 = no se sabe o el GPS lleva rato callado). */
    static int limit() {
        if (demoLimit >= 0) return demoLimit;
        if (limitKmh <= 0 || SystemClock.elapsedRealtime() - limitAt > 30000) return 0;
        return limitKmh;
    }

    /** La alerta que se ve ahora (null si no hay o el GPS lleva rato callado). */
    static Poi current() {
        Poi a = alert;
        if (a != null && !demoAlert && SystemClock.elapsedRealtime() - alertSeen > 15000) { alert = null; return null; }
        return a;
    }

    static void clearDemo() { demoLimit = -1; demoAlert = false; alert = null; }

    static void demoAlert(int type) {
        if (type <= 0) { demoAlert = false; alert = null; return; }
        Poi p = new Poi();
        p.id = -type; p.type = type; p.sp = (short) (type == CAM ? 60 : 0);
        demoAlert = true; alert = p; alertDist = 300; alertAt = SystemClock.elapsedRealtime();
    }

    /**
     * Una lectura de ubicación (hilo principal). Devuelve true si cambió algo que se ve (límite o alerta).
     */
    static boolean update(Context c, Location l) {
        if (c == null || l == null) return false;
        SharedPreferences sp = c.getSharedPreferences("launcher", 0);
        boolean wantLim = sp.getBoolean("road_limit", true), wantAl = sp.getBoolean("road_alerts", false);
        int oldLim = limitKmh;
        Poi oldAl = alert;
        double oldD = alertDist;
        if (!wantLim) { limitKmh = 0; curId = -1; }
        if (!wantAl && !demoAlert) alert = null;
        if (!wantLim && !wantAl) return oldLim != limitKmh || oldAl != alert;
        if (l.hasAccuracy() && l.getAccuracy() > 60) return false;
        if (app == null) server = Math.max(0, Math.min(SERVERS.length - 1, sp.getInt("vias_server", 0)));   // el último que funcionó
        app = c.getApplicationContext();
        alertSeen = SystemClock.elapsedRealtime();
        double la = l.getLatitude(), lo = l.getLongitude();
        float kmh = l.hasSpeed() ? l.getSpeed() * 3.6f : 0;
        if (l.hasBearing() && kmh >= 8) heading = l.getBearing();
        ensure(la, lo, kmh);
        if (wantLim) matchLimit(la, lo, l.hasAccuracy() ? l.getAccuracy() : 15);
        if (wantAl && !demoAlert) checkAlerts(c, sp, la, lo, kmh);
        return oldLim != limitKmh || oldAl != alert || (alert != null && Math.abs(oldD - alertDist) >= 5);
    }

    // ───────────── límite ─────────────

    private static void matchLimit(double la, double lo, float acc) {
        double r = Math.max(18, Math.min(35, acc + 8));
        Object[] m = nearest(la, lo, r, heading);
        limitAt = SystemClock.elapsedRealtime();
        if (m == null) {
            if (++missN >= 3) { curId = -1; limitKmh = 0; }
            return;
        }
        missN = 0;
        Way w = (Way) m[0];
        boolean fwd = (Boolean) m[1];
        if (w.id != curId) {
            if (w.id == candId) candN++; else { candId = w.id; candN = 1; }
            if (curId != -1 && candN < 2) return;   // en los cruces: otra vía tiene que ganar dos veces seguidas
            curId = w.id; candN = 0;
        }
        limitKmh = wayLimit(w, fwd);
    }

    private static int wayLimit(Way w, boolean fwd) {
        int d = fwd ? w.fwd : w.bwd;
        return d > 0 ? d : w.all;
    }

    /** {Way, Boolean sentido de la vía} de la vía más cercana que va en el rumbo (o null). */
    private static Object[] nearest(double la, double lo, double r, double hd) {
        double cosLa = Math.cos(Math.toRadians(la));
        double mLa = 111320.0, mLo = 111320.0 * cosLa;
        double dLa = r / mLa, dLo = r / mLo;
        Way best = null;
        boolean bestFwd = true;
        double bestScore = Double.MAX_VALUE;
        for (Tile t : around(la, lo)) {
            for (Way w : t.ways) {
                if (la < w.minLa - dLa || la > w.maxLa + dLa || lo < w.minLo - dLo || lo > w.maxLo + dLo) continue;
                double[] p = w.p;
                for (int i = 0; i + 3 < p.length; i += 2) {
                    double ax = (p[i + 1] - lo) * mLo, ay = (p[i] - la) * mLa;
                    double bx = (p[i + 3] - lo) * mLo, by = (p[i + 2] - la) * mLa;
                    double vx = bx - ax, vy = by - ay, len2 = vx * vx + vy * vy;
                    if (len2 < 0.01) continue;
                    double u = Math.max(0, Math.min(1, -(ax * vx + ay * vy) / len2));
                    double px = ax + vx * u, py = ay + vy * u;
                    double d = Math.sqrt(px * px + py * py);
                    if (d > r) continue;
                    double score = d;
                    boolean fwd = true;
                    if (!Double.isNaN(hd)) {
                        double segBrg = Math.toDegrees(Math.atan2(vx, vy));
                        double diff = angDiff(segBrg, hd);
                        fwd = diff <= 90;
                        double a = Math.min(diff, 180 - diff);
                        if (a > 50) continue;
                        score += a * 0.4;
                    }
                    if (score < bestScore) { bestScore = score; best = w; bestFwd = fwd; }
                }
            }
        }
        return best == null ? null : new Object[]{best, bestFwd};
    }

    // ───────────── alertas ─────────────

    private static void checkAlerts(Context c, SharedPreferences sp, double la, double lo, float kmh) {
        long now = SystemClock.elapsedRealtime();
        for (Iterator<Map.Entry<Long, Long>> it = alerted.entrySet().iterator(); it.hasNext(); )
            if (now - it.next().getValue() > 600000L) it.remove();
        double hd = heading;
        Poi a = alert;
        if (a != null) {
            double d = dist(la, lo, a.la, a.lo);
            if (Double.isNaN(hd) || d < 12 || angDiff(brg(la, lo, a.la, a.lo), hd) > 70 || now - alertAt > 60000 || d > alertFrom + 150) {
                alert = null;
            } else { alertDist = d; return; }
        }
        if (Double.isNaN(hd) || kmh < 8) return;
        boolean early = sp.getBoolean("ra_early", false);
        double ms = kmh / 3.6;
        double cosLa = Math.cos(Math.toRadians(la));
        Poi best = null;
        double bestD = Double.MAX_VALUE;
        for (Tile t : around(la, lo)) {
            for (Poi p : t.pois) {
                if (!enabled(sp, p.type) || alerted.containsKey(p.id)) continue;
                if (p.type == BUMP && kmh < 25) continue;
                double reach = reach(p.type, ms) * (early ? 1.6 : 1);
                if (Math.abs(p.la - la) * 111320 > reach || Math.abs(p.lo - lo) * 111320 * cosLa > reach) continue;
                double d = dist(la, lo, p.la, p.lo);
                if (d > reach || d < 15 || d >= bestD) continue;
                double ang = angDiff(brg(la, lo, p.la, p.lo), hd);
                if (ang > 60 || d * Math.sin(Math.toRadians(ang)) > 30 + d * 0.04) continue;
                if (!onRoadAhead(t, p, hd)) continue;
                best = p; bestD = d;
            }
        }
        if (best == null) return;
        alert = best; alertDist = bestD; alertFrom = bestD; alertAt = now;
        alerted.put(best.id, now);
        announce(c, sp, best);
    }

    private static boolean enabled(SharedPreferences sp, int type) {
        switch (type) {
            case CAM: return sp.getBoolean("ra_cam", true);
            case RAIL: return sp.getBoolean("ra_rail", true);
            case BUMP: return sp.getBoolean("ra_bump", true);
            case TOLL: return sp.getBoolean("ra_toll", false);
            case TUNNEL: return sp.getBoolean("ra_tunnel", false);
        }
        return false;
    }

    /** Distancia del aviso: unos segundos antes de llegar, según la velocidad. */
    private static double reach(int type, double ms) {
        switch (type) {
            case TOLL: return clamp(ms * 25, 300, 1200);
            case BUMP: return clamp(ms * 7, 70, 220);
            case TUNNEL: return clamp(ms * 10, 120, 500);
            default: return clamp(ms * 12, 150, 600);
        }
    }

    /** El punto está sobre (o junto a) una vía que va en el mismo rumbo: no avisa lo de una calle paralela o cruzada. */
    private static boolean onRoadAhead(Tile t, Poi p, double hd) {
        if (t.ways.length == 0) return true;   // tesela sin vías (radares del .map): no se puede comprobar
        double cosLa = Math.cos(Math.toRadians(p.la));
        double mLa = 111320.0, mLo = 111320.0 * cosLa, r = 25;
        double dLa = r / mLa, dLo = r / mLo;
        for (Way w : t.ways) {
            if (p.la < w.minLa - dLa || p.la > w.maxLa + dLa || p.lo < w.minLo - dLo || p.lo > w.maxLo + dLo) continue;
            double[] q = w.p;
            for (int i = 0; i + 3 < q.length; i += 2) {
                double ax = (q[i + 1] - p.lo) * mLo, ay = (q[i] - p.la) * mLa;
                double bx = (q[i + 3] - p.lo) * mLo, by = (q[i + 2] - p.la) * mLa;
                double vx = bx - ax, vy = by - ay, len2 = vx * vx + vy * vy;
                if (len2 < 0.01) continue;
                double u = Math.max(0, Math.min(1, -(ax * vx + ay * vy) / len2));
                double px = ax + vx * u, py = ay + vy * u;
                if (px * px + py * py > r * r) continue;
                double diff = angDiff(Math.toDegrees(Math.atan2(vx, vy)), hd);
                if (Math.min(diff, 180 - diff) <= 45) return true;
            }
        }
        return false;
    }

    private static void announce(Context c, SharedPreferences sp, Poi p) {
        int how = sp.getInt("ra_how", 1);   // 0 solo en la pantalla, 1 pitido, 2 voz
        if (how == 2 && sp.getBoolean("nav_voice", true)) {
            try { Nav.speakRaw(c, I18n.t(voice(p.type))); return; } catch (Throwable ignored) { }
        }
        if (how >= 1) {
            try {
                final android.media.ToneGenerator tg = new android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 80);
                tg.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 300);
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                    public void run() { try { tg.release(); } catch (Throwable ignored) { } }
                }, 480);
            } catch (Throwable ignored) { }
        }
    }

    static String label(int type) {
        switch (type) {
            case CAM: return "Radar de velocidad";
            case RAIL: return "Paso a nivel";
            case BUMP: return "Reductor de velocidad";
            case TOLL: return "Peaje";
            case TUNNEL: return "Túnel";
        }
        return "";
    }

    private static String voice(int type) {
        switch (type) {
            case CAM: return "Radar de velocidad adelante";
            case RAIL: return "Paso a nivel adelante";
            case BUMP: return "Reductor de velocidad adelante";
            case TOLL: return "Peaje adelante";
            case TUNNEL: return "Túnel adelante";
        }
        return "";
    }

    // ───────────── teselas ─────────────

    private static int ix(double lo) { return (int) Math.floor((lo + 180) / T); }
    private static int iy(double la) { return (int) Math.floor((la + 90) / T); }
    private static long key(int x, int y) { return ((long) x << 32) | (y & 0xffffffffL); }

    /** Las teselas en memoria alrededor del punto (la suya y las 8 vecinas). */
    private static ArrayList<Tile> around(double la, double lo) {
        ArrayList<Tile> out = new ArrayList<Tile>(9);
        int x = ix(lo), y = iy(la);
        synchronized (LOCK) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dy = -1; dy <= 1; dy++) {
                    Tile t = mem.get(key(x + dx, y + dy));
                    if (t != null) out.add(t);
                }
        }
        return out;
    }

    /** Pide la tesela de la posición y, en movimiento, la de adelante y las del borde cercano. */
    private static void ensure(double la, double lo, float kmh) {
        request(la, lo);
        if (kmh < 5) return;
        double[][] offs = {{0, 250}, {90, 250}, {180, 250}, {270, 250}};
        for (double[] o : offs) { double[] q = offset(la, lo, o[0], o[1]); request(q[0], q[1]); }
        if (!Double.isNaN(heading)) { double[] q = offset(la, lo, heading, 800); request(q[0], q[1]); }
    }

    private static void request(double la, double lo) {
        int x = ix(lo), y = iy(la);
        long k = key(x, y);
        synchronized (LOCK) {
            Tile t = mem.get(k);
            if (t != null && (!t.partial || System.currentTimeMillis() < t.retryAt)) return;
            if (!pending.add(k)) return;
            queue.addFirst(k);
            while (queue.size() > 8) pending.remove(queue.removeLast());
            if (worker == null || !worker.isAlive()) {
                worker = new Thread(new Runnable() { public void run() { loop(); } }, "StradaVias");
                worker.setDaemon(true);
                worker.setPriority(Thread.MIN_PRIORITY);
                worker.start();
            } else LOCK.notifyAll();
        }
    }

    private static void loop() {
        while (true) {
            long k;
            synchronized (LOCK) {
                while (queue.isEmpty()) {
                    try { LOCK.wait(60000); } catch (InterruptedException e) { return; }
                    if (queue.isEmpty()) { worker = null; return; }
                }
                k = queue.removeFirst();
            }
            try { load(k); } catch (Throwable e) { Log.w(TAG, "tesela: " + e); }
            synchronized (LOCK) { pending.remove(k); }
        }
    }

    private static void load(long k) throws Exception {
        int x = (int) (k >> 32), y = (int) k;
        Context c = app;
        if (c == null) return;
        File f = new File(new File(c.getFilesDir(), "vias"), "t" + FMT + "_" + x + "_" + y + ".bin");
        Tile disk = null;
        if (f.exists()) {
            try { disk = read(f); } catch (Throwable e) { f.delete(); }
            if (disk != null && System.currentTimeMillis() - disk.at < MAX_AGE) { put(k, disk); return; }
        }
        long now = SystemClock.elapsedRealtime();
        if (now < backoffUntil) { put(k, fallback(disk, x, y, backoffUntil - now)); return; }
        long wait = 2500 - (now - lastNetAt);
        if (wait > 0) Thread.sleep(wait);
        try {
            Tile t = fetch(x, y);
            if (failsInRow > 0) c.getSharedPreferences("launcher", 0).edit().putInt("vias_server", server).apply();
            failsInRow = 0;
            put(k, t);
            try { write(f, t); } catch (Throwable e) { Log.w(TAG, "guardar: " + e); }
        } catch (Throwable e) {
            failsInRow++;
            server = (server + 1) % SERVERS.length;
            long pause = failsInRow >= SERVERS.length ? 180000L : 15000L;
            backoffUntil = SystemClock.elapsedRealtime() + pause;
            lastInfo = "error " + e.getMessage();
            Log.w(TAG, "Overpass " + e);
            put(k, fallback(disk, x, y, Math.max(pause, 60000L)));
        }
    }

    /** Sin internet: la tesela vieja guardada (si hay) o los radares del .map; se vuelve a intentar más tarde. */
    private static Tile fallback(Tile disk, int x, int y, long retryMs) {
        Tile t = disk;
        if (t == null) {
            t = new Tile();
            try {
                OfflineMap fm = LiveMapView.fileMap;
                if (fm != null) {
                    double s = y * T - 90, w = x * T - 180;
                    ArrayList<double[]> cams = fm.findSpeedCameras(s, w, s + T, w + T);
                    ArrayList<Poi> ps = new ArrayList<Poi>();
                    for (double[] cm : cams) {
                        Poi p = new Poi();
                        p.type = CAM; p.la = cm[0]; p.lo = cm[1]; p.sp = (short) cm[2];
                        p.id = (Math.round(p.la * 1e5) << 32) ^ Math.round(p.lo * 1e5);
                        ps.add(p);
                    }
                    t.pois = ps.toArray(new Poi[0]);
                }
            } catch (Throwable ignored) { }
        }
        t.partial = true;
        t.retryAt = System.currentTimeMillis() + retryMs;
        return t;
    }

    private static void put(long k, Tile t) { synchronized (LOCK) { mem.put(k, t); } }

    private static String query(double s, double w, double n, double e) {
        String b = "(" + fmt(s) + "," + fmt(w) + "," + fmt(n) + "," + fmt(e) + ")";
        return "[out:json][timeout:25];"
            + "way[highway~\"" + HW + "\"]" + b + "->.r;"
            + "(way.r[maxspeed];way.r[\"maxspeed:forward\"];way.r[\"maxspeed:backward\"];way.r[tunnel=yes];)->.t;"
            + ".t out geom qt;"
            + "(.r; - .t;)->.u;"
            + ".u out skel geom qt;"
            + "(node[highway=speed_camera]" + b + ";node[railway=level_crossing]" + b
            + ";node[traffic_calming~\"^(bump|hump|table|cushion)$\"]" + b + ";node[barrier=toll_booth]" + b + ";);"
            + "out qt;";
    }

    private static String fmt(double v) { return String.format(java.util.Locale.US, "%.5f", v); }

    private static Tile fetch(int x, int y) throws Exception {
        double s = y * T - 90, w = x * T - 180, m = 0.0004;
        String q = query(s - m, w - m, s + T + m, w + T + m);
        String url = SERVERS[server] + "?data=" + URLEncoder.encode(q, "UTF-8");
        lastNetAt = SystemClock.elapsedRealtime();
        long t0 = lastNetAt;
        try { if (app != null) Net.init(app); } catch (Throwable ignored) { }
        byte[] raw;
        try {
            raw = Net.get(url, 30000);
        } catch (javax.net.ssl.SSLException e) {
            // Android 4.1 no logra el saludo seguro con algunos servidores: los datos del mapa son públicos, se piden por http
            if (android.os.Build.VERSION.SDK_INT >= 21) throw e;
            raw = Net.get(url.replaceFirst("^https://", "http://"), 30000);
        }
        if (raw.length > 6 * 1024 * 1024) throw new Exception("respuesta muy grande");
        Tile t = parse(new String(raw, "UTF-8"));
        t.at = System.currentTimeMillis();
        lastInfo = "ok " + SERVERS[server].replace("https://", "").replaceAll("/.*", "") + " · " + raw.length / 1024 + " KB · "
            + (SystemClock.elapsedRealtime() - t0) + " ms";
        return t;
    }

    private static Tile parse(String body) throws Exception {
        JSONObject o = new JSONObject(body);
        String remark = o.optString("remark", "");
        if (remark.indexOf("error") >= 0) throw new Exception(remark);
        JSONArray els = o.getJSONArray("elements");
        HashMap<Long, Way> ways = new HashMap<Long, Way>();
        ArrayList<Poi> pois = new ArrayList<Poi>();
        for (int i = 0; i < els.length(); i++) {
            JSONObject e = els.optJSONObject(i);
            if (e == null) continue;
            String type = e.optString("type");
            JSONObject tg = e.optJSONObject("tags");
            if ("way".equals(type)) {
                JSONArray g = e.optJSONArray("geometry");
                if (g == null || g.length() < 2) continue;
                double[] p = new double[g.length() * 2];
                int n = 0;
                for (int j = 0; j < g.length(); j++) {
                    JSONObject pt = g.optJSONObject(j);
                    if (pt == null) continue;
                    p[n++] = pt.optDouble("lat"); p[n++] = pt.optDouble("lon");
                }
                if (n < 4) continue;
                Way w = new Way();
                w.id = e.optLong("id");
                w.p = n == p.length ? p : Arrays.copyOf(p, n);
                bounds(w);
                if (tg != null) {
                    w.all = parseSpeed(tg.optString("maxspeed", null));
                    w.fwd = parseSpeed(tg.optString("maxspeed:forward", null));
                    w.bwd = parseSpeed(tg.optString("maxspeed:backward", null));
                    if ("yes".equals(tg.optString("tunnel"))) {
                        for (int end = 0; end < 2; end++) {
                            Poi tp = new Poi();
                            tp.type = TUNNEL; tp.id = -w.id;   // negativo: no choca con el número de un nodo
                            tp.la = end == 0 ? w.p[0] : w.p[n - 2];
                            tp.lo = end == 0 ? w.p[1] : w.p[n - 1];
                            pois.add(tp);
                        }
                    }
                }
                Way old = ways.get(w.id);
                if (old == null || (old.all == 0 && old.fwd == 0 && old.bwd == 0)) ways.put(w.id, w);
            } else if ("node".equals(type) && tg != null) {
                int pt = 0;
                if ("speed_camera".equals(tg.optString("highway"))) pt = CAM;
                else if ("level_crossing".equals(tg.optString("railway"))) pt = RAIL;
                else if (tg.has("traffic_calming")) pt = BUMP;
                else if ("toll_booth".equals(tg.optString("barrier"))) pt = TOLL;
                if (pt == 0) continue;
                Poi p = new Poi();
                p.type = pt; p.id = e.optLong("id");
                p.la = e.optDouble("lat"); p.lo = e.optDouble("lon");
                if (Double.isNaN(p.la) || Double.isNaN(p.lo)) continue;
                if (pt == CAM) p.sp = parseSpeed(tg.optString("maxspeed", null));
                pois.add(p);
            }
        }
        Tile t = new Tile();
        t.ways = ways.values().toArray(new Way[0]);
        t.pois = pois.toArray(new Poi[0]);
        return t;
    }

    private static void bounds(Way w) {
        w.minLa = w.maxLa = w.p[0]; w.minLo = w.maxLo = w.p[1];
        for (int i = 2; i + 1 < w.p.length; i += 2) {
            w.minLa = Math.min(w.minLa, w.p[i]); w.maxLa = Math.max(w.maxLa, w.p[i]);
            w.minLo = Math.min(w.minLo, w.p[i + 1]); w.maxLo = Math.max(w.maxLo, w.p[i + 1]);
        }
    }

    /** «50», «50 mph», «50;30», «DE:urban»… a km/h (0 = no se sabe o sin límite). */
    static short parseSpeed(String v) {
        if (v == null) return 0;
        v = v.trim();
        if (v.length() == 0 || "none".equals(v) || "signals".equals(v) || "variable".equals(v)) return 0;
        Integer z = ZONES.get(v);
        if (z != null) return (short) (int) z;
        int i = 0, n = 0;
        while (i < v.length() && Character.isDigit(v.charAt(i)) && n < 400) n = n * 10 + (v.charAt(i++) - '0');
        if (i == 0 || n <= 0 || n > 200) return 0;
        String rest = v.substring(i).trim().toLowerCase(java.util.Locale.US);
        if (rest.startsWith("mph")) return (short) Math.round(n * 1.609344);
        if (rest.startsWith("knots")) return 0;
        return (short) n;
    }

    private static final HashMap<String, Integer> ZONES = new HashMap<String, Integer>();
    static {
        String[] z = {"DE:urban", "50", "DE:rural", "100", "AT:urban", "50", "AT:rural", "100", "CH:urban", "50", "CH:rural", "80",
            "CH:motorway", "120", "FR:urban", "50", "FR:rural", "80", "FR:motorway", "130", "IT:urban", "50", "IT:rural", "90",
            "IT:motorway", "130", "ES:urban", "50", "ES:rural", "90", "ES:motorway", "120", "PT:urban", "50", "PT:rural", "90",
            "PT:motorway", "120", "PL:urban", "50", "PL:rural", "90", "PL:motorway", "140", "HU:urban", "50", "HU:rural", "90",
            "HU:motorway", "130", "TR:urban", "50", "TR:rural", "90", "TR:motorway", "120", "RU:urban", "60", "RU:rural", "90",
            "RU:motorway", "110", "GB:nsl_single", "97", "GB:nsl_dual", "113", "GB:motorway", "113", "NL:urban", "50",
            "NL:rural", "80", "BE:urban", "50", "CZ:urban", "50", "CZ:rural", "90", "SK:urban", "50", "SK:rural", "90",
            "RO:urban", "50", "RO:rural", "90", "DK:urban", "50", "DK:rural", "80"};
        for (int i = 0; i + 1 < z.length; i += 2) ZONES.put(z[i], Integer.parseInt(z[i + 1]));
    }

    // ───────────── disco ─────────────

    private static void write(File f, Tile t) throws Exception {
        File dir = f.getParentFile();
        if (!dir.exists()) dir.mkdirs();
        prune(dir);
        File tmp = new File(dir, f.getName() + ".tmp");
        DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)));
        try {
            out.writeInt(FMT);
            out.writeLong(t.at);
            out.writeInt(t.ways.length);
            for (Way w : t.ways) {
                out.writeLong(w.id); out.writeShort(w.all); out.writeShort(w.fwd); out.writeShort(w.bwd);
                out.writeInt(w.p.length / 2);
                for (int i = 0; i + 1 < w.p.length; i += 2) {
                    out.writeInt((int) Math.round(w.p[i] * 1e6)); out.writeInt((int) Math.round(w.p[i + 1] * 1e6));
                }
            }
            out.writeInt(t.pois.length);
            for (Poi p : t.pois) {
                out.writeLong(p.id); out.writeByte(p.type);
                out.writeInt((int) Math.round(p.la * 1e6)); out.writeInt((int) Math.round(p.lo * 1e6));
                out.writeShort(p.sp);
            }
        } finally { out.close(); }
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
    }

    private static Tile read(File f) throws Exception {
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)));
        try {
            if (in.readInt() != FMT) throw new Exception("formato");
            Tile t = new Tile();
            t.at = in.readLong();
            int nw = in.readInt();
            if (nw < 0 || nw > 200000) throw new Exception("vías");
            t.ways = new Way[nw];
            for (int i = 0; i < nw; i++) {
                Way w = new Way();
                w.id = in.readLong(); w.all = in.readShort(); w.fwd = in.readShort(); w.bwd = in.readShort();
                int np = in.readInt();
                if (np < 2 || np > 100000) throw new Exception("puntos");
                w.p = new double[np * 2];
                for (int j = 0; j < np * 2; j++) w.p[j] = in.readInt() / 1e6;
                bounds(w);
                t.ways[i] = w;
            }
            int np = in.readInt();
            if (np < 0 || np > 200000) throw new Exception("puntos");
            t.pois = new Poi[np];
            for (int i = 0; i < np; i++) {
                Poi p = new Poi();
                p.id = in.readLong(); p.type = in.readByte();
                p.la = in.readInt() / 1e6; p.lo = in.readInt() / 1e6; p.sp = in.readShort();
                t.pois[i] = p;
            }
            return t;
        } finally { in.close(); }
    }

    /** No más de MAX_FILES teselas guardadas: se borran las más viejas. */
    private static void prune(File dir) {
        File[] fs = dir.listFiles();
        if (fs == null || fs.length < MAX_FILES) return;
        Arrays.sort(fs, new java.util.Comparator<File>() {
            public int compare(File a, File b) { long d = a.lastModified() - b.lastModified(); return d < 0 ? -1 : d > 0 ? 1 : 0; }
        });
        for (int i = 0; i < fs.length - MAX_FILES + 50; i++) fs[i].delete();
    }

    /** Ajustes → Borrar los datos guardados de las vías. */
    static int clearCache(Context c) {
        int n = 0;
        File[] fs = new File(c.getFilesDir(), "vias").listFiles();
        if (fs != null) for (File f : fs) if (f.delete()) n++;
        synchronized (LOCK) { mem.clear(); }
        limitKmh = 0; curId = -1; alert = null;
        return n;
    }

    static int cachedTiles(Context c) {
        File[] fs = new File(c.getFilesDir(), "vias").listFiles();
        return fs == null ? 0 : fs.length;
    }

    /**
     * Gancho «vias-real» (StradaOS Prueba): baja ya la tesela del punto por internet, sin mirar lo guardado, y anota en
     * el logcat (StradaVias) cuántas vías y puntos trajo y qué límite le sale al punto.
     */
    static void probe(final Context c, final double la, final double lo) {
        app = c.getApplicationContext();
        new Thread(new Runnable() { public void run() {
            int x = ix(lo), y = iy(la);
            try {
                Tile t = fetch(x, y);
                put(key(x, y), t);
                int lim = 0;
                int[] cnt = new int[6];
                for (Way w : t.ways) if (w.all > 0 || w.fwd > 0 || w.bwd > 0) lim++;
                for (Poi p : t.pois) if (p.type > 0 && p.type < 6) cnt[p.type]++;
                Object[] m = nearest(la, lo, 40, Double.NaN);
                String near = m == null ? "ninguna a 40 m" : "vía " + ((Way) m[0]).id + " límite " + wayLimit((Way) m[0], true) + " km/h";
                Log.w(TAG, "tesela " + x + "," + y + " " + lastInfo + " · vías " + t.ways.length + " (con límite " + lim + ") · radares "
                    + cnt[CAM] + " · pasos a nivel " + cnt[RAIL] + " · reductores " + cnt[BUMP] + " · peajes " + cnt[TOLL]
                    + " · bocas de túnel " + cnt[TUNNEL] + " · más cercana: " + near);
                File f = new File(new File(c.getFilesDir(), "vias"), "t" + FMT + "_" + x + "_" + y + ".bin");
                write(f, t);
                Tile back = read(f);
                Log.w(TAG, "guardada y leída: vías " + back.ways.length + " · puntos " + back.pois.length + " · " + f.length() / 1024 + " KB");
            } catch (Throwable e) {
                Log.w(TAG, "tesela " + x + "," + y + " ERROR " + e);
            }
        }}, "StradaViasPrueba").start();
    }

    // ───────────── geometría ─────────────

    private static double clamp(double v, double a, double b) { return Math.max(a, Math.min(b, v)); }

    static double dist(double la1, double lo1, double la2, double lo2) {
        double dLa = (la2 - la1) * 111320.0, dLo = (lo2 - lo1) * 111320.0 * Math.cos(Math.toRadians((la1 + la2) / 2));
        return Math.sqrt(dLa * dLa + dLo * dLo);
    }

    private static double brg(double la1, double lo1, double la2, double lo2) {
        double dLa = la2 - la1, dLo = (lo2 - lo1) * Math.cos(Math.toRadians((la1 + la2) / 2));
        return Math.toDegrees(Math.atan2(dLo, dLa));
    }

    /** Diferencia entre dos rumbos, de 0 a 180. */
    private static double angDiff(double a, double b) {
        double d = Math.abs(((a - b) % 360 + 360) % 360);
        return d > 180 ? 360 - d : d;
    }

    private static double[] offset(double la, double lo, double brgDeg, double m) {
        double r = Math.toRadians(brgDeg);
        return new double[]{la + Math.cos(r) * m / 111320.0, lo + Math.sin(r) * m / (111320.0 * Math.cos(Math.toRadians(la)))};
    }
}
