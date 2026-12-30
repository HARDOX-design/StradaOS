package com.stradaos.launcher;

import android.content.SharedPreferences;
import android.os.SystemClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

/**
 * 2.61 (#152): los datos propios del OBD guardados en esta pantalla ({@link OwnPid}) y su lectura.
 *
 * Quien no agrega ninguno no nota nada: {@link #step} vuelve de inmediato y la lectura del auto es la de siempre. Con
 * datos propios se intercala como mucho una consulta cada tanto, para no frenar el velocímetro ni las alertas; dos datos que
 * salen de la misma respuesta se piden una sola vez. Un dato que no contesta se reintenta cada 30 s, y si el escáner se
 * corta dos veces por leerlos se dejan en pausa (el monitor sigue).
 */
final class Own {
    private Own() { }

    static final String PREF = "obd_own";
    /** Cuántos se leen a la vez (los demás se guardan apagados). */
    static final int MAX_ON = 12;

    // ───────────────────────── lista guardada ─────────────────────────

    private static String raw;                       // el texto del que salieron «list» y «live»
    private static List<OwnPid> list = new ArrayList<OwnPid>();
    private static Obd.Sensor[] live = {};           // un sensor por dato encendido
    private static String[] sigs = {};

    /** Pone al día la lista si lo guardado cambió (al editar, importar o restaurar una copia). */
    private static synchronized void sync(SharedPreferences p) {
        String s = p.getString(PREF, "");
        if (s.equals(raw)) return;
        List<OwnPid> l = new ArrayList<OwnPid>();
        try {
            JSONArray a = new JSONArray(s.length() == 0 ? "[]" : s);
            for (int i = 0; i < a.length() && l.size() < OwnPid.MAX_SAVED; i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                OwnPid x = new OwnPid();
                x.id = o.optString("id").replaceAll("[^0-9a-z]", "");
                x.name = o.optString("name"); x.header = o.optString("head"); x.cmd = o.optString("cmd");
                x.formula = o.optString("eq"); x.unit = OwnPid.cleanUnit(o.optString("unit"));   // 2.62 (#152): «C°» guardado por la 2.61
                x.min = (float) o.optDouble("min", 0); x.max = (float) o.optDouble("max", 100);
                x.on = o.optBoolean("on", true);
                // la copia de seguridad es un archivo que cualquiera puede tocar: lo que no sea de lectura no entra
                if (x.id.length() == 0 || OwnPid.refuse(x.header, x.cmd) != null) continue;
                l.add(x);
            }
        } catch (Throwable e) { Obd.log("datos propios: " + e); }
        List<Obd.Sensor> ls = new ArrayList<Obd.Sensor>();
        List<String> lg = new ArrayList<String>();
        for (OwnPid x : l) {
            if (!x.on || ls.size() >= MAX_ON) continue;
            String sig = x.id + "|" + x.name + "|" + x.header + "|" + x.cmd + "|" + x.formula + "|" + x.unit + "|" + x.min + "|" + x.max;
            Obd.Sensor k = null;
            for (int i = 0; i < sigs.length; i++) if (sigs[i].equals(sig)) k = live[i];       // no cambió: conserva su historial
            if (k == null) {
                k = new Obd.Sensor(x.key(), x.name, x.unit, Obd.OWN, false, x.min, x.max);
                k.own = true;
                k.oneDecimal = x.max - x.min <= 150 && !"°C".equals(x.unit) && !"°F".equals(x.unit) && !"%".equals(x.unit);
                k.load(p);
            }
            ls.add(k);
            lg.add(sig);
        }
        list = l;
        live = ls.toArray(new Obd.Sensor[0]);
        sigs = lg.toArray(new String[0]);
        raw = s;
    }

    /** Copia de la lista (se puede cambiar y guardar con {@link #save}). */
    static synchronized List<OwnPid> all(SharedPreferences p) {
        sync(p);
        List<OwnPid> out = new ArrayList<OwnPid>();
        for (OwnPid x : list) out.add(x.copy());
        return out;
    }

    static void save(SharedPreferences p, List<OwnPid> l) {
        JSONArray a = new JSONArray();
        try {
            for (OwnPid x : l) {
                if (x.id.length() == 0) x.id = newId(l);
                a.put(new JSONObject().put("id", x.id).put("name", x.name).put("head", x.header).put("cmd", x.cmd).put("eq", x.formula)
                    .put("unit", x.unit).put("min", x.min).put("max", x.max).put("on", x.on));
            }
        } catch (Throwable e) { Obd.log("datos propios: " + e); return; }
        if (l.isEmpty()) p.edit().remove(PREF).apply(); else p.edit().putString(PREF, a.toString()).apply();
        sync(p);
    }

    private static String newId(List<OwnPid> l) {
        while (true) {
            String id = Integer.toString((int) (Math.random() * 60000000) + 1000000, 36);
            boolean used = false;
            for (OwnPid x : l) if (id.equals(x.id)) used = true;
            if (!used) return id;
        }
    }

    /** Los que se están leyendo. */
    static Obd.Sensor[] on(SharedPreferences p) { sync(p); return live; }

    static boolean isKey(String key) { return key != null && key.startsWith("own_"); }

    static Obd.Sensor sensor(SharedPreferences p, String key) {
        if (!isKey(key)) return null;
        for (Obd.Sensor s : on(p)) if (s.key.equals(key)) return s;
        return null;
    }

    /** Lo mismo sin los ajustes a mano (lo de la última lectura de la lista). */
    static synchronized Obd.Sensor cached(String key) {
        if (isKey(key)) for (Obd.Sensor s : live) if (s.key.equals(key)) return s;
        return null;
    }

    static OwnPid find(List<OwnPid> l, String key) { for (OwnPid x : l) if (x.key().equals(key)) return x; return null; }

    static int countOn(List<OwnPid> l) { int n = 0; for (OwnPid x : l) if (x.on) n++; return n; }

    // ───────────────────────── lectura (en el hilo del escáner) ─────────────────────────

    private static final class Ask { int fails; long nextAt; String why; }
    private static final HashMap<String, Ask> asks = new HashMap<String, Ask>();
    private static int deaths;
    private static long lastAsk;
    private static boolean lastStd = true;
    static volatile boolean paused;

    /** Al encender el monitor. */
    static void reset(SharedPreferences p) {
        synchronized (asks) { asks.clear(); }
        lastAsk = 0;
        for (Obd.Sensor s : on(p)) { s.value = Float.NaN; s.level = Obd.OK; s.clearHistory(); s.badSince = 0; }
    }

    /** «Volver a intentar» o un cambio en la lista. */
    static void retry(SharedPreferences p) {
        deaths = 0; paused = false;
        p.edit().remove("obd_own_std").apply();
        synchronized (asks) { asks.clear(); }
    }

    /** La conexión se cortó mientras se leía un dato propio. Al apagar el auto también pasa: solo cuenta recién conectado. */
    static void died(boolean quick) {
        if (!quick) { deaths = 0; return; }
        if (++deaths >= 2 && !paused) {
            paused = true;
            Obd.log("el escáner se cortó dos veces al leer los datos propios: quedan en pausa");
        }
    }

    /** Por qué un dato no sale (en español), o null si va bien o todavía no se ha pedido. */
    static String why(OwnPid x) {
        synchronized (asks) { Ask a = asks.get(x.header + " " + x.cmd); return a == null || a.fails == 0 ? null : a.why; }
    }

    static void step(Elm elm, SharedPreferences p, String addr) throws IOException {
        Obd.Sensor[] now = on(p);
        if (now.length == 0) return;
        long t = SystemClock.elapsedRealtime();
        if (paused) {   // en pausa: lo último que se leyó no se queda en el panel como si fuera de ahora
            for (Obd.Sensor s : now) if (s.has() && t - s.at > 5000) { s.value = Float.NaN; s.pushes++; }
            return;
        }
        // entre un pedido y el siguiente la lectura de siempre (velocidad, alertas) tiene su tiempo; más si cambió el filtro
        if (t - lastAsk < (elm.multi ? 500 : 1200) + (lastStd ? 0 : 500)) return;
        List<OwnPid> l;
        synchronized (Own.class) { l = list; }
        // el siguiente pedido al que le toca
        List<OwnPid> due = new ArrayList<OwnPid>();
        synchronized (asks) {
            for (OwnPid x : l) {
                if (!x.on || sensorIn(now, x) == null) continue;
                Ask a = asks.get(x.header + " " + x.cmd);
                if (a != null && a.nextAt > t) continue;
                boolean dup = false;
                for (OwnPid d : due) if (d.header.equals(x.header) && d.cmd.equals(x.cmd)) dup = true;
                if (!dup) due.add(x);
            }
        }
        if (due.isEmpty()) return;
        // el que lleva más tiempo esperando (con un turno por posición, la lista cambia de tamaño y alguno no salía nunca)
        OwnPid x = due.get(0);
        synchronized (asks) {
            long oldest = Long.MAX_VALUE;
            for (OwnPid d : due) {
                Ask a = asks.get(d.header + " " + d.cmd);
                long at = a == null ? 0 : a.nextAt;
                if (at < oldest) { oldest = at; x = d; }
            }
        }
        lastStd = Elm.std(x.header);
        OwnPid.Reply r = read(elm, p, addr, x);
        lastAsk = SystemClock.elapsedRealtime();
        int got = 0;
        String why = r.why;
        for (OwnPid y : l) {
            Obd.Sensor s = sensorIn(now, y);
            if (s == null || !y.header.equals(x.header) || !y.cmd.equals(x.cmd)) continue;
            if (r.data != null) try { s.push((float) OwnPid.eval(y.formula, r.data)); got++; continue; }
            catch (OwnPid.Bad e) { why = e.getMessage(); }
            if (s.has() && SystemClock.elapsedRealtime() - s.at > 30000) { s.value = Float.NaN; s.pushes++; }   // dejó de contestar: «—»
        }
        synchronized (asks) {
            String k = x.header + " " + x.cmd;
            Ask a = asks.get(k);
            if (a == null) asks.put(k, a = new Ask());
            a.why = why;
            a.fails = got > 0 ? 0 : a.fails + 1;
            if (a.fails == 3) Obd.log("dato propio " + k + ": " + why + " (se reintenta cada 30 s)");
            a.nextAt = SystemClock.elapsedRealtime() + (a.fails >= 3 ? 30000 : 900);
        }
    }

    private static Obd.Sensor sensorIn(Obd.Sensor[] a, OwnPid x) {
        String k = x.key();
        for (Obd.Sensor s : a) if (s.key.equals(k)) return s;
        return null;
    }

    static final String NO_RETURN = "Este escáner no vuelve bien a la lectura normal después de usar esa cabecera, así que StradaOS no la usa";

    /**
     * Una consulta. Con las cabeceras que cambian el filtro del escáner se comprueba, una vez por conexión, que la lectura
     * de siempre volvió; si no, se reconecta (eso lo deja como nuevo) y a la segunda vez no se usan más con este escáner.
     */
    private static OwnPid.Reply read(Elm elm, SharedPreferences p, String addr, OwnPid x) throws IOException {
        boolean std = Elm.std(x.header);
        if (!std && addr.equals(p.getString("obd_own_std", ""))) {
            OwnPid.Reply r = new OwnPid.Reply();
            r.why = NO_RETURN;
            return r;
        }
        OwnPid.Reply r = elm.ask(x.header, x.cmd);
        if (!std && !elm.ownChecked && !Elm.NO_FILTER.equals(r.why)) {
            elm.ownChecked = true;
            if (!elm.cmd("0100", 5000).contains("4100")) {
                if (++strikes >= 2) { p.edit().putString("obd_own_std", addr).apply(); Obd.log(NO_RETURN); }
                elm.ownDied = elm.ownStuck = true;
                throw new IOException("El escáner no volvió a la lectura normal");
            }
            strikes = 0;
        }
        return r;
    }

    private static int strikes;

    // ───────────────────────── archivos de Torque Pro ─────────────────────────

    /** Archivos .csv con la forma de Torque Pro en la memoria y las USB (también en .torque/extendedpids). En otro hilo. */
    static List<java.io.File> findCsv(android.content.Context c) {
        List<java.io.File> out = new ArrayList<java.io.File>();
        java.util.HashSet<String> seen = new java.util.HashSet<String>();
        int[] budget = {3000};
        List<java.io.File> roots = new ArrayList<java.io.File>();
        roots.add(Backup.primary());
        roots.addAll(Backup.removable(c));
        if (!(Canal.PLAY && Store.saf())) { roots.add(new java.io.File("/storage")); roots.add(new java.io.File("/mnt")); }
        for (java.io.File r : roots) walk(r, 0, out, seen, budget);
        return out;
    }

    private static void walk(java.io.File d, int depth, List<java.io.File> out, java.util.HashSet<String> seen, int[] budget) {
        if (depth > 4 || out.size() >= 60 || budget[0]-- <= 0) return;
        java.io.File[] fs = null;
        try { if (!seen.add(d.getCanonicalPath())) return; fs = d.listFiles(); } catch (Throwable ignored) { }
        if (fs == null) return;
        for (java.io.File f : fs) {
            String n = f.getName();
            if (f.isDirectory()) {
                if (n.startsWith(".") && !n.equals(".torque")) continue;
                if (n.equals("Android") || n.equals("obb") || n.equals("asec") || n.equals("secure") || n.equals("runtime") || n.equals("DCIM")) continue;
                walk(f, depth + 1, out, seen, budget);
            } else if (n.toLowerCase(java.util.Locale.US).endsWith(".csv") && f.length() > 20 && f.length() < MAX_FILE && looksTorque(f)) out.add(f);
        }
    }

    static final int MAX_FILE = 1024 * 1024;

    private static boolean looksTorque(java.io.File f) {
        java.io.InputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            byte[] b = new byte[600];
            int n = in.read(b);
            return n > 0 && new String(b, 0, n, "ISO-8859-1").toLowerCase(java.util.Locale.US).replace(" ", "").contains("modeandpid");
        } catch (Throwable e) { return false; }
        finally { try { if (in != null) in.close(); } catch (Throwable ignored) { } }
    }

    /** El texto del archivo: UTF-8 y, si no lo es (el «°» de Excel), Windows. null si es muy grande o no se puede leer. */
    static String readText(java.io.InputStream in) {
        try {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > MAX_FILE) return null; }
            String s = o.toString("UTF-8");
            return s.indexOf('\uFFFD') >= 0 ? o.toString("ISO-8859-1") : s;
        } catch (Throwable e) { return null; }
        finally { try { in.close(); } catch (Throwable ignored) { } }
    }

    // ───────────────────────── «Probar» ─────────────────────────

    interface TestCb { void on(OwnPid.Reply r); }
    private static OwnPid testPid;
    private static TestCb testCb;

    static synchronized void test(OwnPid x, TestCb cb) { testPid = x; testCb = cb; }

    /** Al comienzo de cada vuelta: si alguien tocó «Probar», se pregunta ya. */
    static void runTest(Elm elm, SharedPreferences p, String addr) throws IOException {
        final OwnPid x; final TestCb cb;
        synchronized (Own.class) { x = testPid; cb = testCb; testPid = null; testCb = null; }
        if (x == null) return;
        OwnPid.Reply r = null;
        try { r = read(elm, p, addr, x); }
        finally {
            if (r == null) { r = new OwnPid.Reply(); r.why = "Se cortó la conexión con el escáner al pedir este dato"; }
            final OwnPid.Reply f = r;
            Obd.log("probar " + x.header + " " + x.cmd + ": " + (f.raw.length() > 0 ? f.raw.replaceAll("[\r\n]+", " ") : "sin respuesta"));
            new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() { public void run() { cb.on(f); } });
        }
    }
}
