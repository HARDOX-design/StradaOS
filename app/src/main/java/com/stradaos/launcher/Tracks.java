package com.stradaos.launcher;

import android.content.Context;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * 2.62 (#102, bijindas): recorridos y puntos propios sobre el mapa del inicio, de un archivo GPX, KML, KMZ o GeoJSON.
 *
 * El archivo se lee una vez, aparte de la pantalla, y se guarda resumido en la carpeta privada de StradaOS («recorridos»):
 * así no hace falta que la USB siga puesta y abrir el inicio no cuesta nada. Las líneas se simplifican (se quitan los puntos
 * que no cambian el dibujo) y se cortan en tramos con su recuadro, para que una pantalla lenta solo mire lo que se ve.
 * No usa internet y no manda nada: los enlaces que traiga el archivo (íconos, «NetworkLink») no se abren.
 */
final class Tracks {
    private Tracks() { }

    static final int MAX_FILES = 12, MAX_POINTS = 300, MAX_VERTS = 40000, CHUNK = 48;
    private static final long MAX_BYTES = 24L * 1024 * 1024, MAX_JSON = 6L * 1024 * 1024;
    private static final int MAGIC = 0x53545231;   // «STR1»

    /** Un archivo ya leído. */
    static final class Item {
        String id, name = "";
        boolean on = true;
        /** Líneas en coordenadas del mundo (0..1, como las teselas): x0, y0, x1, y1… */
        final List<float[]> lines = new ArrayList<float[]>();
        /** Origen de las líneas: lo guardado en float es la diferencia con él (si no, un float solo da ~2 m). */
        double ox, oy;
        /** Recuadro de cada tramo de CHUNK puntos de cada línea: minX, minY, maxX, maxY. */
        final List<float[]> boxes = new ArrayList<float[]>();
        final List<Point> points = new ArrayList<Point>();
        double km;
        int verts;

        String describe() {
            StringBuilder b = new StringBuilder();
            if (!lines.isEmpty()) b.append(Units.miles ? String.format(I18n.num, "%.1f mi", km / Units.MI) : String.format(I18n.num, "%.1f km", km));
            if (!points.isEmpty()) {
                if (b.length() > 0) b.append(" · ");
                b.append(I18n.t("Puntos: {}").replace("{}", String.valueOf(points.size())));
            }
            return b.toString();
        }
    }

    static final class Point { String name = ""; double lat, lon; }

    static final class Bad extends Exception { Bad(String why) { super(why); } }
    static final String NOT_READ = "No se pudo leer el archivo", EMPTY = "El archivo no tiene recorridos ni puntos",
        BIG = "El archivo es muy grande para esta pantalla";

    /** Lo que hay cargado (se reemplaza entero: el mapa lo recorre mientras dibuja). */
    static volatile Item[] all = {};
    private static boolean loaded;

    static double wx(double lon) { return (lon + 180.0) / 360.0; }
    static double wy(double lat) {
        double r = Math.toRadians(Math.max(-85.0511, Math.min(85.0511, lat)));
        return (1.0 - Math.log(Math.tan(r) + 1.0 / Math.cos(r)) / Math.PI) / 2.0;
    }

    // ───────────────────────── guardados ─────────────────────────

    private static File dir(Context c) { return new File(c.getFilesDir(), "recorridos"); }

    /** Carga los guardados (una vez), aparte de la pantalla; «done» corre en ese mismo hilo solo si había alguno. */
    static void load(final Context c, final Runnable done) {
        if (loaded) return;
        loaded = true;
        if (!dir(c).isDirectory()) return;               // casi todos: no hay nada que cargar
        final Context app = c.getApplicationContext();
        Thread t = new Thread(new Runnable() { public void run() {
            List<Item> l = new ArrayList<Item>();
            File[] fs = dir(app).listFiles();
            if (fs != null) {
                java.util.Arrays.sort(fs);
                for (File f : fs) if (f.getName().endsWith(".str") && l.size() < MAX_FILES) {
                    try { l.add(read(f)); } catch (Throwable e) { Guard.log("recorrido " + f.getName() + ": " + e); }
                }
            }
            synchronized (Tracks.class) {
                for (Item x : all) l.add(x);              // por si se importó uno mientras tanto
                all = l.toArray(new Item[0]);
            }
            if (done != null && all.length > 0) done.run();
        }}, "StradaRecorridos");
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    static boolean any() { for (Item x : all) if (x.on) return true; return false; }

    static synchronized void add(Context c, Item x) throws Exception {
        if (all.length >= MAX_FILES) throw new Bad("full");
        x.id = Long.toString(System.currentTimeMillis(), 36);
        save(c, x);
        List<Item> l = new ArrayList<Item>(java.util.Arrays.asList(all));
        l.add(x);
        all = l.toArray(new Item[0]);
    }

    static synchronized void remove(Context c, Item x) {
        new File(dir(c), x.id + ".str").delete();
        List<Item> l = new ArrayList<Item>(java.util.Arrays.asList(all));
        l.remove(x);
        all = l.toArray(new Item[0]);
    }

    static synchronized void set(Context c, Item x, boolean on) {
        x.on = on;
        try { save(c, x); } catch (Throwable e) { Guard.log("recorrido: " + e); }
    }

    private static void save(Context c, Item x) throws Exception {
        File d = dir(c), tmp = new File(d, x.id + ".tmp"), to = new File(d, x.id + ".str");
        if (!d.isDirectory() && !d.mkdirs()) throw new Bad(NOT_READ);
        DataOutputStream o = new DataOutputStream(new java.io.BufferedOutputStream(new FileOutputStream(tmp)));
        try {
            o.writeInt(MAGIC);
            o.writeBoolean(x.on);
            o.writeUTF(x.name);
            o.writeDouble(x.km); o.writeDouble(x.ox); o.writeDouble(x.oy);
            o.writeInt(x.lines.size());
            for (float[] l : x.lines) { o.writeInt(l.length); for (float v : l) o.writeFloat(v); }
            o.writeInt(x.points.size());
            for (Point p : x.points) { o.writeUTF(p.name); o.writeDouble(p.lat); o.writeDouble(p.lon); }
        } finally { o.close(); }
        if (!tmp.renameTo(to)) { to.delete(); if (!tmp.renameTo(to)) throw new Bad(NOT_READ); }
    }

    private static Item read(File f) throws Exception {
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)));
        try {
            if (in.readInt() != MAGIC) throw new Bad(NOT_READ);
            Item x = new Item();
            x.id = f.getName().substring(0, f.getName().length() - 4);
            x.on = in.readBoolean();
            x.name = in.readUTF();
            x.km = in.readDouble(); x.ox = in.readDouble(); x.oy = in.readDouble();
            int n = in.readInt();
            if (n < 0 || n > MAX_VERTS) throw new Bad(NOT_READ);
            for (int i = 0; i < n; i++) {
                int m = in.readInt();
                if (m < 4 || m > MAX_VERTS * 2) throw new Bad(NOT_READ);
                float[] l = new float[m];
                for (int j = 0; j < m; j++) l[j] = in.readFloat();
                line(x, l);
            }
            n = in.readInt();
            for (int i = 0; i < n && i < MAX_POINTS; i++) {
                Point p = new Point();
                p.name = in.readUTF(); p.lat = in.readDouble(); p.lon = in.readDouble();
                x.points.add(p);
            }
            return x;
        } finally { in.close(); }
    }

    /** Agrega una línea ya resumida y calcula el recuadro de cada tramo. */
    private static void line(Item x, float[] l) {
        x.lines.add(l);
        x.verts += l.length / 2;
        int n = l.length / 2, ch = Math.max(1, (n - 2) / CHUNK + 1);
        float[] b = new float[ch * 4];
        for (int k = 0; k < ch; k++) {
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            for (int i = k * CHUNK; i <= Math.min(n - 1, (k + 1) * CHUNK); i++) {   // incluye el punto donde empieza el siguiente
                float a = l[i * 2], c = l[i * 2 + 1];
                x0 = Math.min(x0, a); x1 = Math.max(x1, a); y0 = Math.min(y0, c); y1 = Math.max(y1, c);
            }
            b[k * 4] = x0; b[k * 4 + 1] = y0; b[k * 4 + 2] = x1; b[k * 4 + 3] = y1;
        }
        x.boxes.add(b);
    }

    // ───────────────────────── leer un archivo ─────────────────────────

    private static final class Raw {
        final List<double[]> lines = new ArrayList<double[]>();   // lat, lon, lat, lon…
        final List<Point> points = new ArrayList<Point>();
        String title;
        long verts;
    }

    static boolean known(String name) {
        String n = name == null ? "" : name.toLowerCase(Locale.US);
        return n.endsWith(".gpx") || n.endsWith(".kml") || n.endsWith(".kmz") || n.endsWith(".geojson");
    }

    /** Lee el archivo (en un hilo aparte: puede tardar). El tipo se mira por el contenido, no por el nombre. */
    static Item parse(InputStream src, String fileName) throws Exception {
        byte[] data;
        try { data = bytes(src, MAX_BYTES); } finally { try { src.close(); } catch (Throwable ignored) { } }
        if (data.length > 3 && data[0] == 'P' && data[1] == 'K') data = unzip(data);
        int i = 0;
        while (i < data.length && i < 64 && (data[i] <= ' ')) i++;      // también salta la marca UTF-8 (bytes negativos)
        Raw r = new Raw();
        if (i < data.length && (data[i] == '{' || data[i] == '[')) {
            if (data.length > MAX_JSON) throw new Bad(BIG);
            geo(new JSONObject(new String(data, i, data.length - i, "UTF-8")), r, null, 0);
        } else xml(data, r);
        data = null;
        Item x = build(r);
        String n = r.title != null && r.title.trim().length() > 0 ? r.title.trim() : fileName == null ? "" : fileName.replaceAll("(?i)\\.(gpx|kml|kmz|geojson|json|xml)$", "");
        x.name = cut(n, 60);
        return x;
    }

    private static String cut(String s, int max) {
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > max ? s.substring(0, Character.isHighSurrogate(s.charAt(max - 1)) ? max - 1 : max).trim() : s;
    }

    private static byte[] bytes(InputStream in, long max) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > max) throw new Bad(BIG); }
        return o.toByteArray();
    }

    /** KMZ: un .zip con un .kml adentro («doc.kml» si está). */
    private static byte[] unzip(byte[] z) throws Exception {
        ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(z));
        byte[] first = null;
        ZipEntry e;
        int seen = 0;
        while ((e = in.getNextEntry()) != null && seen++ < 2000) {
            String n = e.getName().toLowerCase(Locale.US);
            if (!n.endsWith(".kml") && !n.endsWith(".gpx")) continue;
            byte[] b = bytes(in, MAX_BYTES);
            if (n.equals("doc.kml")) return b;
            if (first == null) first = b;
        }
        if (first == null) throw new Bad(EMPTY);
        return first;
    }

    private static void put(Raw r, String name, double lat, double lon) {
        if (!ok(lat, lon) || r.points.size() >= MAX_POINTS) return;
        Point p = new Point();
        p.name = name == null ? "" : cut(name, 60);
        p.lat = lat; p.lon = lon;
        r.points.add(p);
    }

    private static boolean ok(double lat, double lon) {
        return !Double.isNaN(lat) && !Double.isNaN(lon) && Math.abs(lat) <= 90 && Math.abs(lon) <= 180;
    }

    private static final class Pts {
        double[] a = new double[512];
        int n;
        void add(double lat, double lon) {
            if (!ok(lat, lon)) return;
            if (n + 2 > a.length) a = java.util.Arrays.copyOf(a, a.length * 2);
            a[n++] = lat; a[n++] = lon;
        }
        void flush(Raw r) throws Bad {
            if (n >= 4) { r.lines.add(java.util.Arrays.copyOf(a, n)); r.verts += n / 2; if (r.verts > 1500000) throw new Bad(BIG); }
            n = 0;
        }
    }

    private static double num(String s) { try { return Double.parseDouble(s.trim()); } catch (Throwable e) { return Double.NaN; } }

    /** GPX (trk, rte, wpt) y KML (LineString, LinearRing, Point, gx:Track). Sin entidades externas: XmlPullParser no las abre. */
    private static void xml(byte[] data, Raw r) throws Exception {
        XmlPullParser p = Xml.newPullParser();
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true);
        p.setInput(new ByteArrayInputStream(data), null);
        Pts pts = new Pts();
        boolean root = false, inWpt = false;
        double lat = 0, lon = 0;
        String name = null, mark = null;      // nombre del wpt (GPX) o del Placemark (KML)
        List<Point> pending = null;           // puntos del Placemark: el nombre puede venir después
        int depth = 0, markDepth = -1;
        try {
            for (int ev = p.next(); ev != XmlPullParser.END_DOCUMENT; ev = p.next()) {
                if (ev == XmlPullParser.START_TAG) {
                    depth++;
                    String t = p.getName();
                    if (!root) {
                        if (!"gpx".equals(t) && !"kml".equals(t) && !"Document".equals(t)) throw new Bad(EMPTY);
                        root = true;
                    } else if ("trkpt".equals(t) || "rtept".equals(t)) pts.add(num(p.getAttributeValue(null, "lat")), num(p.getAttributeValue(null, "lon")));
                    else if ("wpt".equals(t)) { inWpt = true; name = null; lat = num(p.getAttributeValue(null, "lat")); lon = num(p.getAttributeValue(null, "lon")); }
                    else if ("Placemark".equals(t)) { mark = null; markDepth = depth; pending = new ArrayList<Point>(); }
                    else if ("name".equals(t)) {
                        String v = text(p); depth--;
                        if (inWpt) name = v;
                        else if (markDepth > 0) { if (depth == markDepth) mark = v; }
                        else if (r.title == null && depth <= 3) r.title = v;
                    } else if ("coordinates".equals(t)) {
                        String v = text(p); depth--;
                        coords(v, pts);
                        if (pts.n == 2) { if (pending != null && pending.size() < MAX_POINTS) { Point q = new Point(); q.lat = pts.a[0]; q.lon = pts.a[1]; pending.add(q); } pts.n = 0; }
                        else pts.flush(r);
                    } else if ("coord".equals(t)) {      // gx:Track: «lon lat alt»
                        String[] v = text(p).trim().split("\\s+"); depth--;
                        if (v.length >= 2) pts.add(num(v[1]), num(v[0]));
                    }
                } else if (ev == XmlPullParser.END_TAG) {
                    String t = p.getName();
                    if ("trkseg".equals(t) || "rte".equals(t) || "Track".equals(t)) pts.flush(r);
                    else if ("wpt".equals(t)) { inWpt = false; put(r, name, lat, lon); }
                    else if ("Placemark".equals(t)) {
                        if (pending != null) for (Point q : pending) put(r, mark, q.lat, q.lon);
                        pending = null; markDepth = -1;
                    }
                    depth--;
                }
            }
        } catch (Bad e) {
            throw e;
        } catch (Exception e) {      // Android 4.1 avisa el final cortado con otro error (EOFException)
            // un archivo cortado (la grabación se interrumpió): sirve lo que alcanzó a leer
            pts.flush(r);
            if (r.lines.isEmpty() && r.points.isEmpty()) throw new Bad(root ? EMPTY : NOT_READ);
        }
    }

    /** El texto del elemento, sin fallar si adentro trae otros. Termina en su cierre. */
    private static String text(XmlPullParser p) throws Exception {
        StringBuilder b = new StringBuilder();
        for (int d = 1; d > 0; ) {
            int ev = p.next();
            if (ev == XmlPullParser.TEXT) b.append(p.getText());
            else if (ev == XmlPullParser.START_TAG) d++;
            else if (ev == XmlPullParser.END_TAG) d--;
            else if (ev == XmlPullParser.END_DOCUMENT) break;
        }
        return b.toString();
    }

    /** KML: «lon,lat[,alt] lon,lat[,alt]…» */
    private static void coords(String v, Pts pts) {
        int n = v.length(), i = 0;
        while (i < n) {
            while (i < n && v.charAt(i) <= ' ') i++;
            int j = i;
            while (j < n && v.charAt(j) > ' ') j++;
            if (j > i) {
                int a = v.indexOf(',', i);
                if (a > i && a < j) {
                    int b = v.indexOf(',', a + 1);
                    if (b < 0 || b > j) b = j;
                    pts.add(num(v.substring(a + 1, b)), num(v.substring(i, a)));
                }
            }
            i = j;
        }
    }

    private static void geo(JSONObject o, Raw r, String name, int deep) throws Exception {
        if (o == null || deep > 8) return;
        String t = o.optString("type");
        if (deep == 0 && r.title == null && o.optString("name").length() > 0) r.title = o.optString("name");
        if ("FeatureCollection".equals(t)) { JSONArray a = o.optJSONArray("features"); for (int i = 0; a != null && i < a.length(); i++) geo(a.optJSONObject(i), r, null, deep + 1); return; }
        if ("Feature".equals(t)) {
            JSONObject pr = o.optJSONObject("properties");
            geo(o.optJSONObject("geometry"), r, pr == null || pr.isNull("name") ? null : pr.optString("name"), deep + 1);
            return;
        }
        if ("GeometryCollection".equals(t)) { JSONArray a = o.optJSONArray("geometries"); for (int i = 0; a != null && i < a.length(); i++) geo(a.optJSONObject(i), r, name, deep + 1); return; }
        JSONArray c = o.optJSONArray("coordinates");
        if (c == null) return;
        if ("Point".equals(t)) put(r, name, c.optDouble(1), c.optDouble(0));
        else if ("MultiPoint".equals(t)) for (int i = 0; i < c.length(); i++) { JSONArray q = c.optJSONArray(i); if (q != null) put(r, name, q.optDouble(1), q.optDouble(0)); }
        else if ("LineString".equals(t)) ring(c, r);
        else if ("MultiLineString".equals(t) || "Polygon".equals(t)) for (int i = 0; i < c.length(); i++) ring(c.optJSONArray(i), r);
        else if ("MultiPolygon".equals(t)) for (int i = 0; i < c.length(); i++) { JSONArray q = c.optJSONArray(i); for (int j = 0; q != null && j < q.length(); j++) ring(q.optJSONArray(j), r); }
    }

    private static void ring(JSONArray c, Raw r) throws Exception {
        if (c == null) return;
        Pts pts = new Pts();
        for (int i = 0; i < c.length(); i++) { JSONArray q = c.optJSONArray(i); if (q != null) pts.add(q.optDouble(1), q.optDouble(0)); }
        pts.flush(r);
    }

    // ───────────────────────── resumir ─────────────────────────

    private static Item build(Raw r) throws Bad {
        if (r.lines.isEmpty() && r.points.isEmpty()) throw new Bad(EMPTY);
        Item x = new Item();
        for (double[] l : r.lines) for (int i = 2; i < l.length; i += 2) x.km += dist(l[i - 2], l[i - 1], l[i], l[i + 1]) / 1000;
        if (!r.lines.isEmpty()) { x.ox = wx(r.lines.get(0)[1]); x.oy = wy(r.lines.get(0)[0]); }
        // 3 m de tolerancia; si aun así son demasiados puntos para una pantalla lenta, más
        for (double tol = 3; ; tol *= 2) {
            x.lines.clear(); x.boxes.clear(); x.verts = 0;
            for (double[] l : r.lines) {
                double m = 1 / (40075016.0 * Math.max(0.05, Math.cos(Math.toRadians(l[0]))));   // 1 metro en coordenadas del mundo
                float[] s = simplify(l, tol * m, x.ox, x.oy);
                if (s.length >= 4) line(x, s);
            }
            if (x.verts <= MAX_VERTS || tol > 3000) break;
        }
        x.points.addAll(r.points);
        return x;
    }

    private static float[] simplify(double[] ll, double tol, double ox, double oy) {
        int n = ll.length / 2;
        double[] q = new double[n * 2];
        for (int i = 0; i < n; i++) {
            double a = wx(ll[i * 2 + 1]) - ox;
            if (a > 0.5) a -= 1; else if (a < -0.5) a += 1;   // cruza el meridiano 180
            q[i * 2] = a; q[i * 2 + 1] = wy(ll[i * 2]) - oy;
        }
        boolean[] keep = new boolean[n];
        keep[0] = keep[n - 1] = true;
        // Douglas-Peucker con pila propia (los recorridos largos desbordarían la de un hilo en Android 4)
        int[] st = new int[128];
        int sp = 0;
        st[sp++] = 0; st[sp++] = n - 1;
        double t2 = tol * tol;
        while (sp > 0) {
            int b = st[--sp], a = st[--sp], far = -1;
            double best = t2, ax = q[a * 2], ay = q[a * 2 + 1], dx = q[b * 2] - ax, dy = q[b * 2 + 1] - ay, len = dx * dx + dy * dy;
            for (int i = a + 1; i < b; i++) {
                double px = q[i * 2] - ax, py = q[i * 2 + 1] - ay;
                double u = len > 0 ? Math.max(0, Math.min(1, (px * dx + py * dy) / len)) : 0;
                double ex = px - u * dx, ey = py - u * dy, d = ex * ex + ey * ey;
                if (d > best) { best = d; far = i; }
            }
            if (far < 0) continue;
            keep[far] = true;
            if (sp + 4 > st.length) st = java.util.Arrays.copyOf(st, st.length * 2);
            st[sp++] = a; st[sp++] = far; st[sp++] = far; st[sp++] = b;
        }
        int k = 0;
        for (boolean v : keep) if (v) k++;
        float[] out = new float[k * 2];
        int o = 0;
        for (int i = 0; i < n; i++) if (keep[i]) { out[o++] = (float) q[i * 2]; out[o++] = (float) q[i * 2 + 1]; }
        return out;
    }

    static double dist(double la1, double lo1, double la2, double lo2) {
        double a = Math.toRadians(la2 - la1), b = Math.toRadians(lo2 - lo1);
        double h = Math.sin(a / 2) * Math.sin(a / 2) + Math.cos(Math.toRadians(la1)) * Math.cos(Math.toRadians(la2)) * Math.sin(b / 2) * Math.sin(b / 2);
        return 2 * 6371000 * Math.asin(Math.min(1, Math.sqrt(h)));
    }

    /** Dónde empieza (lat, lon): el primer punto del recorrido o, si no hay línea, el primer punto marcado. */
    static double[] start(Item x) {
        if (!x.lines.isEmpty()) {
            double y = x.oy + x.lines.get(0)[1], lon = (x.ox + x.lines.get(0)[0]) * 360 - 180;
            return new double[]{Math.toDegrees(Math.atan(Math.sinh(Math.PI * (1 - 2 * y)))), lon};
        }
        return new double[]{x.points.get(0).lat, x.points.get(0).lon};
    }

    // ───────────────────────── buscar archivos ─────────────────────────

    static List<File> find(Context c) {
        List<File> out = new ArrayList<File>(), roots = new ArrayList<File>();
        HashSet<String> seen = new HashSet<String>();
        int[] budget = {3000};
        roots.add(Backup.primary());
        roots.addAll(Backup.removable(c));
        if (!(Canal.PLAY && Store.saf())) { roots.add(new File("/storage")); roots.add(new File("/mnt")); }
        for (File r : roots) walk(r, 0, out, seen, budget);
        return out;
    }

    private static void walk(File d, int depth, List<File> out, HashSet<String> seen, int[] budget) {
        if (depth > 4 || out.size() >= 60 || budget[0]-- <= 0) return;
        File[] fs = null;
        try { if (!seen.add(d.getCanonicalPath())) return; fs = d.listFiles(); } catch (Throwable ignored) { }
        if (fs == null) return;
        for (File f : fs) {
            String n = f.getName();
            if (n.startsWith(".")) continue;
            if (f.isDirectory()) {
                if (n.equals("Android") || n.equals("obb") || n.equals("asec") || n.equals("secure") || n.equals("runtime") || n.equals("DCIM")) continue;
                walk(f, depth + 1, out, seen, budget);
            } else if (known(n) && f.length() > 20 && f.length() <= MAX_BYTES) {
                try { if (!seen.add(f.getCanonicalPath())) continue; } catch (Throwable ignored) { }
                out.add(f);
            }
        }
    }
}
