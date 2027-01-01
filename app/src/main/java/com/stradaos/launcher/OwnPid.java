package com.stradaos.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 2.61 (#152, ELYES4042): un dato propio del OBD que agrega el usuario (nombre, computador, PID, fórmula y unidad), como los
 * «PIDs personalizados» de Torque Pro. Aquí va lo que no depende de Android: qué se le puede pedir al auto, cómo se separa la
 * respuesta, la fórmula y el archivo de Torque. Se guarda y se lee en {@link Own}.
 *
 * SOLO LECTURA. Muchas listas que circulan traen códigos que cambian cosas del auto (apagar el pitido de reversa, el aviso
 * del cinturón…). {@link #refuse} deja pasar únicamente los servicios que leen: 01, 09, 21 y 22, y solo a direcciones de
 * diagnóstico. Se revisa al guardar, al importar y otra vez justo antes de enviarlo ({@link Elm#ask}).
 */
final class OwnPid {
    String id = "";          // fijo: la clave del dato en la barra, las alertas y los gráficos es «own_» + id
    String name = "", header = "", cmd = "", formula = "", unit = "";
    float min = 0, max = 100;
    boolean on = true;

    String key() { return "own_" + id; }

    OwnPid copy() {
        OwnPid o = new OwnPid();
        o.id = id; o.name = name; o.header = header; o.cmd = cmd; o.formula = formula; o.unit = unit; o.min = min; o.max = max; o.on = on;
        return o;
    }

    /** El mismo pedido al auto con la misma cuenta (para no repetirlo al importar dos veces). */
    boolean same(OwnPid o) { return header.equals(o.header) && cmd.equals(o.cmd) && formula.replace(" ", "").equalsIgnoreCase(o.formula.replace(" ", "")); }

    // ───────────────────────── qué se puede pedir ─────────────────────────

    /** «0x22 1E 1C» → «221E1C»; el número de tramas que algunas listas ponen al final («221E1C1») se quita. */
    static String cleanCmd(String s) {
        String c = hex(s);
        if (c.length() == 7 && c.startsWith("22")) c = c.substring(0, 6);
        return c;
    }

    /** «0x7E1», «7E1» → «7E1». Vacío o «Auto» = consulta general (7DF). */
    static String cleanHeader(String s) {
        String c = hex(s);
        return "AUTO".equals(c) || "NULL".equals(c) || "7DF".equals(c) ? "" : c;
    }

    private static String hex(String s) {
        String c = s == null ? "" : s.trim().toUpperCase(Locale.US).replaceAll("[\\s\"']", "");
        return c.startsWith("0X") ? c.substring(2) : c;
    }

    static final String BAD_CMD = "El PID va en hexadecimal: 4 cifras (21D9) o 6 (221E1C)",
        WRITES = "Ese código puede cambiar algo en el auto. StradaOS solo lee, así que no lo envía",
        BAD_HEADER = "La cabecera debe ser de diagnóstico: 3 cifras (7E1) o, en autos de 29 bits, 18DAxxF1";

    /** Por qué no se le puede pedir esto al auto; null = se puede. Es una lista de lo permitido, no de lo prohibido. */
    static String refuse(String header, String cmd) {
        if (cmd == null || !cmd.matches("[0-9A-F]{2,}")) return BAD_CMD;
        String service = cmd.substring(0, 2);
        if (!"01".equals(service) && !"09".equals(service) && !"21".equals(service) && !"22".equals(service)) return WRITES;
        if (cmd.length() != ("22".equals(service) ? 6 : 4)) return BAD_CMD;
        if (header == null || header.length() == 0) return null;
        // 11 bits: 600-7FF es la zona de diagnóstico (los mensajes normales del auto van por debajo). 29 bits: 18DA/18DB…F1
        if (header.matches("[67][0-9A-F]{2}") || header.matches("(18)?D[AB][0-9A-F]{2}F1")) return null;
        return BAD_HEADER;
    }

    /** true si la cabecera es de 29 bits. */
    static boolean wide(String header) { return header.length() > 3; }

    // ───────────────────────── la respuesta ─────────────────────────

    /** Lo que contestó el auto a un pedido. */
    static final class Reply {
        byte[] data;             // los bytes después de «servicio + PID»: A, B, C… (null si no hay)
        boolean cut;             // llegó incompleta (faltan tramas)
        String raw = "";         // tal como la mandó el escáner
        String why;              // por qué no hay dato, en español
    }

    /**
     * Separa la respuesta: una línea «61D9…» o las tramas «00A», «0:61D9…», «1:…». Sin encabezados ni espacios, como deja
     * {@link Elm} al escáner. Si contestan varios computadores se queda con la más larga.
     */
    static Reply parse(String resp, String cmd) {
        Reply r = new Reply();
        r.raw = resp == null ? "" : resp.trim();
        String want = String.format(Locale.US, "%02X", Integer.parseInt(cmd.substring(0, 2), 16) + 0x40) + cmd.substring(2);
        StringBuilder frames = new StringBuilder();
        int total = -1, next = 0;
        boolean mixed = false, refused = false;
        String best = null;
        for (String line : r.raw.split("[\r\n]+")) {
            String l = line.trim();
            if (l.length() > 2 && l.charAt(1) == ':') {
                if (Character.digit(l.charAt(0), 16) != (next & 0xF)) mixed = true;
                next++;
                frames.append(l.substring(2).replaceAll("[^0-9A-F]", ""));
            } else if (l.matches("[0-9A-F]{3}")) {
                if (total >= 0) mixed = true;
                total = Integer.parseInt(l, 16);
            } else if (l.startsWith(want)) {
                String h = l.replaceAll("[^0-9A-F]", "");
                if (best == null || h.length() > best.length()) best = h;
            } else if (l.startsWith("7F" + cmd.substring(0, 2)) && !l.startsWith("78", 4)) refused = true;   // 78 = «espera, ya va»
        }
        if (frames.length() > 0 && !mixed && frames.indexOf(want) == 0) {
            String h = frames.toString();
            if (total > 0 && h.length() < total * 2) r.cut = true;
            if (total > 0 && h.length() > total * 2) h = h.substring(0, total * 2);
            if (best == null || h.length() > best.length()) best = h;
        }
        if (best == null) {
            r.why = refused ? "El auto no tiene ese dato (lo rechazó)" : "El auto no contestó. Revisa la cabecera y el PID, y que el motor esté encendido";
            return r;
        }
        String d = best.substring(want.length());
        r.data = new byte[d.length() / 2];
        for (int i = 0; i < r.data.length; i++) r.data[i] = (byte) Integer.parseInt(d.substring(i * 2, i * 2 + 2), 16);
        return r;
    }

    /** «A=60 B=100 C=7…», para la ventana de «Probar». */
    static String letters(byte[] d) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length && i < 78; i++) b.append(i > 0 ? "  " : "").append(letter(i)).append('=').append(d[i] & 0xFF);
        return b.toString();
    }

    static String letter(int i) { return i < 26 ? String.valueOf((char) ('A' + i)) : letter(i / 26 - 1) + (char) ('A' + i % 26); }

    // ───────────────────────── la fórmula ─────────────────────────

    /** Error de la fórmula, con el motivo en español. */
    static final class Bad extends Exception {
        final boolean few;       // la fórmula está bien, pero la respuesta trae menos bytes
        Bad(String m) { this(m, false); }
        Bad(String m, boolean few) { super(m); this.few = few; }
    }

    static final String BAD_FORMULA = "No entiendo la fórmula. Ejemplo: A*256+B o (A-40)/2",
        NO_FUNC = "StradaOS todavía no entiende esta función de Torque: {}",
        FEW = "La fórmula usa {}, pero la respuesta del auto no trae tantos bytes";

    /** Resultado de la fórmula con los bytes de la respuesta. */
    static double eval(String formula, byte[] d) throws Bad {
        Parser p = new Parser(formula, d);
        double v = p.all();
        if (Double.isNaN(v) || Double.isInfinite(v)) throw new Bad("La fórmula no da un número con esta respuesta", true);
        return v;
    }

    /** Revisa la fórmula sin conectarse (con todos los bytes puestos). Devuelve el motivo o null si está bien. */
    static String check(String formula) {
        byte[] d = new byte[78];
        for (int i = 0; i < d.length; i++) d[i] = (byte) (i + 1);
        try { eval(formula, d); return null; }
        catch (Bad e) { return e.few ? null : e.getMessage(); }
    }

    /**
     * Las fórmulas de Torque: + - * / ^ y paréntesis; & | y desplazamientos (< > o << >>); los bytes A…Z, AA…; {A:3} y
     * BIT(A:3); INT16(A:B), INT24, INT32, SIGNED, SIGNED8/16/24/32, FLOAT32, MIN, MAX, ABS, INT, SQRT, LOG, LOG10, LOG1P,
     * SIN, COS, TAN, y LOOKUP y CLOSEST con números. Los argumentos se separan con «:» y la coma vale como punto decimal.
     */
    private static final class Parser {
        private final String s;
        private final byte[] d;
        private int i, depth;

        Parser(String f, byte[] d) throws Bad {
            String t = f == null ? "" : f.toUpperCase(Locale.US).replaceAll("\\s+", "").replace(',', '.').replace('×', '*').replace('÷', '/')
                .replace('−', '-').replace('–', '-');
            if (t.length() == 0 || t.length() > 400) throw new Bad(BAD_FORMULA);
            this.s = t;
            this.d = d;
        }

        double all() throws Bad {
            double v = or();
            if (i < s.length()) throw new Bad(BAD_FORMULA);
            return v;
        }

        private boolean is(String t) { if (!s.startsWith(t, i)) return false; i += t.length(); return true; }

        private double or() throws Bad {
            if (++depth > 40) throw new Bad(BAD_FORMULA);
            double v = and();
            while (is("|")) v = (double) ((long) v | (long) and());
            depth--;
            return v;
        }
        private double and() throws Bad { double v = shift(); while (is("&")) v = (double) ((long) v & (long) shift()); return v; }
        private double shift() throws Bad {
            double v = sum();
            while (true) {
                if (is("<<") || is("<")) v = (double) ((long) v << bits(sum()));
                else if (is(">>") || is(">")) v = (double) ((long) v >> bits(sum()));
                else return v;
            }
        }
        private static int bits(double n) { return (int) Math.max(0, Math.min(62, n)); }
        private double sum() throws Bad {
            double v = mul();
            while (true) { if (is("+")) v += mul(); else if (is("-")) v -= mul(); else return v; }
        }
        private double mul() throws Bad {
            double v = unary();
            while (true) { if (is("*")) v *= unary(); else if (is("/")) v /= unary(); else if (is("%")) v %= unary(); else return v; }
        }
        private double unary() throws Bad {
            if (++depth > 40) throw new Bad(BAD_FORMULA);
            double v = is("-") ? -unary() : is("+") ? unary() : pow();
            depth--;
            return v;
        }
        private double pow() throws Bad { double v = atom(); return is("^") ? Math.pow(v, unary()) : v; }

        private double atom() throws Bad {
            if (i >= s.length()) throw new Bad(BAD_FORMULA);
            char c = s.charAt(i);
            if (c == '(') { i++; double v = or(); if (!is(")")) throw new Bad(BAD_FORMULA); return v; }
            if (c == '{') {                                   // {A:3} = bit 3 de A
                i++;
                double v = or();
                if (!is(":")) throw new Bad(BAD_FORMULA);
                double n = or();
                if (!is("}")) throw new Bad(BAD_FORMULA);
                return ((long) v >> bits(n)) & 1;
            }
            if (c == '[') throw new Bad(NO_FUNC.replace("{}", "[…]"));
            if (c >= '0' && c <= '9' || c == '.') {
                int from = i;
                while (i < s.length() && (s.charAt(i) >= '0' && s.charAt(i) <= '9' || s.charAt(i) == '.')) i++;
                try { return Double.parseDouble(s.substring(from, i)); } catch (NumberFormatException e) { throw new Bad(BAD_FORMULA); }
            }
            if (c < 'A' || c > 'Z') throw new Bad(BAD_FORMULA);
            int from = i;
            while (i < s.length() && (s.charAt(i) >= 'A' && s.charAt(i) <= 'Z' || i > from && s.charAt(i) >= '0' && s.charAt(i) <= '9')) i++;
            String w = s.substring(from, i);
            if (i < s.length() && (s.charAt(i) == '(' || s.charAt(i) == '{')) {
                if (s.charAt(i) == '{') throw new Bad(NO_FUNC.replace("{}", w));
                i++;
                return func(w);
            }
            if (w.length() > 2 || !w.matches("[A-Z]+")) throw new Bad(BAD_FORMULA);
            int n = w.length() == 1 ? w.charAt(0) - 'A' : (w.charAt(0) - 'A' + 1) * 26 + w.charAt(1) - 'A';
            if (n >= d.length) throw new Bad(FEW.replace("{}", w), true);
            return d[n] & 0xFF;
        }

        private double func(String w) throws Bad {
            if ("LOOKUP".equals(w) || "CLOSEST".equals(w)) return lookup("CLOSEST".equals(w));
            List<Double> a = new ArrayList<Double>();
            do a.add(or()); while (is(":"));
            if (!is(")")) throw new Bad(BAD_FORMULA);
            double x = a.get(0);
            int n = a.size();
            if (w.equals("INT16") && n == 2 || w.equals("INT24") && n == 3 || w.equals("INT32") && n == 4) {
                double v = 0;
                for (double b : a) v = v * 256 + b;
                return v;
            }
            if (w.equals("FLOAT32") && n == 4) {
                long v = 0;
                for (double b : a) v = v << 8 | (long) b & 0xFF;
                return Float.intBitsToFloat((int) v);
            }
            if (w.equals("BIT") && n == 2) return ((long) x >> bits(a.get(1))) & 1;
            if ((w.equals("MIN") || w.equals("MAX")) && n >= 2) {
                for (double b : a) x = w.equals("MIN") ? Math.min(x, b) : Math.max(x, b);
                return x;
            }
            if (n == 1) {
                if (w.equals("SIGNED") || w.equals("SIGNED8")) return (byte) (long) x;
                if (w.equals("SIGNED16")) return (short) (long) x;
                if (w.equals("SIGNED24")) return ((long) x << 40) >> 40;
                if (w.equals("SIGNED32")) return (int) (long) x;
                if (w.equals("ABS")) return Math.abs(x);
                if (w.equals("INT")) return (long) x;
                if (w.equals("SQRT")) return Math.sqrt(x);
                if (w.equals("LOG")) return Math.log(x);
                if (w.equals("LOG10")) return Math.log10(x);
                if (w.equals("LOG1P")) return Math.log1p(x);
                if (w.equals("SIN")) return Math.sin(x);
                if (w.equals("COS")) return Math.cos(x);
                if (w.equals("TAN")) return Math.tan(x);
            }
            throw new Bad(NO_FUNC.replace("{}", w));
        }

        /** LOOKUP(A:0:1=100:4~5=7): valor de la lista; el segundo dato es lo que sale si no está. CLOSEST: el más cercano. */
        private double lookup(boolean closest) throws Bad {
            if (s.indexOf('\'', i) >= 0) throw new Bad(NO_FUNC.replace("{}", "LOOKUP('…')"));
            double x = or(), out = Double.NaN, best = Double.MAX_VALUE;
            if (!is(":")) throw new Bad(BAD_FORMULA);
            if (i < s.length() && s.charAt(i) != ':') out = or();
            boolean found = false;
            while (is(":")) {
                double k = or(), k2 = is("~") ? or() : k;
                if (!is("=")) throw new Bad(BAD_FORMULA);
                double v = or();
                if (closest) { if (Math.abs(x - k) < best) { best = Math.abs(x - k); out = v; } }
                else if (!found && x >= Math.min(k, k2) && x <= Math.max(k, k2)) { out = v; found = true; }
            }
            if (!is(")")) throw new Bad(BAD_FORMULA);
            return out;
        }
    }

    // ───────────────────────── unidades y archivo de Torque ─────────────────────────

    /** Las unidades de Torque como las escribe StradaOS, para que °C, km/h y kPa sigan el ajuste de unidades. */
    static String cleanUnit(String u) {
        String t = u == null ? "" : u.trim();
        if ("null".equalsIgnoreCase(t)) return "";
        String l = t.toLowerCase(Locale.US).replace(" ", "").replace("º", "°").replace("˚", "°").replace("\uFFFD", "°").replace("\u00C2", "");
        if (l.equals("c") || l.equals("°c") || l.equals("c°") || l.equals("degc") || l.equals("deg.c") || l.equals("celsius")) return "°C";
        if (l.equals("f") || l.equals("°f") || l.equals("f°") || l.equals("degf") || l.equals("deg.f") || l.equals("fahrenheit")) return "°F";
        if (l.equals("km/h") || l.equals("kph") || l.equals("kmh")) return "km/h";
        if (l.equals("kpa")) return "kPa";
        if (l.equals("v") || l.equals("volt") || l.equals("volts")) return "V";
        if (l.equals("rpm")) return "rpm";
        if (l.equals("km")) return "km";
        return t.length() > 10 ? t.substring(0, 10) : t;
    }

    static final class Import {
        final List<OwnPid> ok = new ArrayList<OwnPid>();
        int repeated, writes, bad;      // ya estaban · pueden cambiar algo en el auto · no se entienden
        boolean torque;                 // el archivo tiene la forma de Torque Pro
    }

    static final int MAX_SAVED = 150;

    /** Lee un archivo .csv de Torque Pro (Name, ShortName, ModeAndPID, Equation, Min Value, Max Value, Units, Header…). */
    static Import torque(String text, List<OwnPid> have) {
        Import r = new Import();
        if (text.startsWith("\uFEFF")) text = text.substring(1);
        // Excel en español guarda con «;»
        int nl = text.indexOf('\n');
        String first = nl < 0 ? text : text.substring(0, nl);
        char sep = count(first, ';') > count(first, ',') ? ';' : count(first, '\t') > count(first, ',') ? '\t' : ',';
        int[] col = {0, 1, 2, 3, 4, 5, 6, 7};
        boolean head = false;
        for (List<String> f : rows(text, sep)) {
            if (!head) {
                head = true;
                int[] c = {-1, -1, -1, -1, -1, -1, -1, -1};
                String[] n = {"name", "shortname", "modeandpid", "equation", "minvalue", "maxvalue", "units", "header"};
                for (int i = 0; i < f.size(); i++) {
                    String h = f.get(i).toLowerCase(Locale.US).replaceAll("[^a-z]", "");
                    for (int k = 0; k < n.length; k++) if (c[k] < 0 && h.equals(n[k])) c[k] = i;
                }
                if (c[2] >= 0 && c[3] >= 0) { if (c[0] < 0 && c[2] > 0) c[0] = 0; col = c; r.torque = true; continue; }
                if (f.size() < 7) return r;                                      // no es de Torque
            }
            if (f.size() < 4) continue;
            OwnPid o = new OwnPid();
            o.name = at(f, col[0]);
            if (o.name.length() == 0) o.name = at(f, col[1]);
            if (o.name.length() == 0) o.name = at(f, col[2]);
            if (o.name.length() > 40) o.name = o.name.substring(0, 40).trim();
            o.cmd = cleanCmd(at(f, col[2]));
            o.formula = at(f, col[3]);
            o.min = num(at(f, col[4]), 0);
            o.max = num(at(f, col[5]), 100);
            if (!(o.max > o.min)) { o.min = 0; o.max = 100; }
            o.unit = cleanUnit(at(f, col[6]));
            o.header = cleanHeader(at(f, col[7]));
            String no = refuse(o.header, o.cmd);
            if (no != null || check(o.formula) != null) { if (WRITES.equals(no)) r.writes++; else r.bad++; continue; }
            r.torque = true;
            boolean dup = false;
            for (OwnPid x : have) if (x.same(o)) dup = true;
            for (OwnPid x : r.ok) if (x.same(o)) dup = true;
            if (dup) { r.repeated++; continue; }
            if (have.size() + r.ok.size() >= MAX_SAVED) break;
            r.ok.add(o);
        }
        return r;
    }

    private static int count(String s, char c) { int n = 0; for (int i = 0; i < s.length(); i++) if (s.charAt(i) == c) n++; return n; }
    private static String at(List<String> f, int i) { return i >= 0 && i < f.size() ? f.get(i).trim() : ""; }

    static float num(String s, float def) {
        try { float v = Float.parseFloat(s.trim().replace(',', '.')); return Float.isNaN(v) || Float.isInfinite(v) ? def : v; }
        catch (Throwable e) { return def; }
    }

    /** Filas de un .csv: comillas, comillas dobles adentro y saltos de línea entre comillas. */
    private static List<List<String>> rows(String t, char sep) {
        List<List<String>> out = new ArrayList<List<String>>();
        List<String> row = new ArrayList<String>();
        StringBuilder b = new StringBuilder();
        boolean q = false;
        for (int i = 0; i <= t.length() && out.size() < 3000; i++) {
            char c = i < t.length() ? t.charAt(i) : '\n';
            if (q && i < t.length()) {
                if (c != '"') b.append(c);
                else if (i + 1 < t.length() && t.charAt(i + 1) == '"') { b.append('"'); i++; }
                else q = false;
            } else if (c == '"') q = true;
            else if (c == sep) { row.add(b.toString()); b.setLength(0); }
            else if (c == '\n') {
                row.add(b.toString());
                b.setLength(0);
                boolean any = false;
                for (String x : row) if (x.trim().length() > 0) any = true;
                if (any) out.add(row);
                row = new ArrayList<String>();
            } else if (c != '\r') b.append(c);
        }
        return out;
    }
}
