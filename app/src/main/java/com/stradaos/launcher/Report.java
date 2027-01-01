package com.stradaos.launcher;

import android.content.Context;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 2.63: «Enviar reporte» desde la pantalla, para no pedir fotos ni .zip por GitHub o Drive. SOLO se envía cuando la persona lo toca,
 * después de ver qué lleva: el texto del diagnóstico, los datos del equipo, lo que escribió y, si es de música, las apps de fábrica
 * de Bluetooth, música y radio (las mismas de «Exportar la app de Bluetooth de fábrica»). Nunca la ubicación, los contactos ni nada
 * del celular.
 *
 * Va al servicio stradaos-reportes (carpeta reportes/ del repositorio), que lo guarda en un repositorio privado. La dirección llega
 * en prueba.json («reportes»): sin ella, el botón no envía y se muestra stradaos.org/reporte. La versión de Google Play no envía
 * nada desde la app: muestra la página.
 */
final class Report {
    private Report() { }

    static final String PAGE = "https://stradaos.org/reporte/";
    /** El servicio acepta hasta 95 MB por archivo (límite de Cloudflare: 100). */
    private static final long MAX = 88L * 1024 * 1024;

    interface Progress { void on(int percent); }

    static boolean okApi(String a) { return a != null && a.matches("https://stradaos-reportes\\.stradaoslauncher\\.workers\\.dev"); }

    private static String api(Context c) { return c.getSharedPreferences("launcher", 0).getString("report_api", ""); }

    static boolean direct(Context c) { return !Canal.PLAY && okApi(api(c)); }

    /** Las apps que caben en un envío, de la más útil a la menos (BtExport.candidates ya las ordena). */
    static List<BtExport.App> fit(List<BtExport.App> all) {
        List<BtExport.App> out = new ArrayList<BtExport.App>();
        long n = 0;
        for (BtExport.App a : all) if (n + a.size <= MAX) { out.add(a); n += a.size; }
        return out;
    }

    static final class Result { String id, error; }

    /** En un hilo aparte. apps puede ser null (reporte sin archivo). */
    static Result send(Context c, String topic, String note, String contact, String diag, List<BtExport.App> apps, Progress p) {
        Result r = new Result();
        File zip = null;
        try {
            Net.init(c);
            if (apps != null && !apps.isEmpty()) {
                File d = c.getCacheDir();
                File[] old = d.listFiles();
                if (old != null) for (File f : old) if (f.getName().startsWith("reporte-")) f.delete();
                zip = new File(d, "reporte-" + System.currentTimeMillis() + ".zip");
                BtExport.Result z = BtExport.writeZip(c, apps, new FileOutputStream(zip));
                if (z.error != null) throw new java.io.IOException("archivo: " + z.error);
            }
            JSONObject o = new JSONObject();
            o.put("tema", topic);
            o.put("nota", cut(note, 2000));
            o.put("contacto", cut(contact, 120));
            o.put("diagnostico", cut(diag, 24000));
            o.put("version", c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName);
            o.put("equipo", Build.MANUFACTURER + " / " + Build.MODEL + " / " + Build.DEVICE + " / " + Build.HARDWARE);
            o.put("android", Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ") " + Build.DISPLAY);
            o.put("pantalla", c.getResources().getDisplayMetrics().widthPixels + "x" + c.getResources().getDisplayMetrics().heightPixels);
            o.put("idioma", I18n.lang);
            o.put("canal", "app");
            o.put("archivo", zip != null ? zip.length() : 0);
            byte[] b = o.toString().getBytes("UTF-8");
            HttpURLConnection u = Net.open(api(c) + "/nuevo", 20000);
            u.setRequestMethod("POST");
            u.setDoOutput(true);
            u.setRequestProperty("Content-Type", "application/json");
            u.setFixedLengthStreamingMode(b.length);
            OutputStream os = u.getOutputStream();
            os.write(b);
            os.close();
            JSONObject a = answer(u);
            r.id = a.getString("id");
            if (zip != null) {
                u = Net.open(api(c) + "/archivo?id=" + URLEncoder.encode(r.id, "UTF-8") + "&k=" + URLEncoder.encode(a.getString("subir"), "UTF-8") + "&n=" + BtExport.zipName(), 60000);
                u.setReadTimeout(180000);
                u.setRequestMethod("PUT");
                u.setDoOutput(true);
                u.setRequestProperty("Content-Type", "application/zip");
                long total = zip.length(), done = 0;
                u.setFixedLengthStreamingMode((int) total);
                os = u.getOutputStream();
                InputStream in = new FileInputStream(zip);
                try {
                    byte[] buf = new byte[32768];
                    int n, last = -1;
                    while ((n = in.read(buf)) > 0) {
                        os.write(buf, 0, n);
                        done += n;
                        int pc = (int) (done * 100 / total);
                        if (pc != last && p != null) p.on(last = pc);
                    }
                } finally { in.close(); }
                os.close();
                answer(u);
            }
        } catch (Throwable e) {
            Guard.note("Reporte: " + e);
            r.error = r.id != null ? "archivo" : e instanceof java.io.IOException && e.getMessage() != null && e.getMessage().startsWith("limite") ? "limite" : "red";
        }
        if (zip != null) zip.delete();
        return r;
    }

    private static JSONObject answer(HttpURLConnection u) throws Exception {
        int code = u.getResponseCode();
        InputStream in = code >= 400 ? u.getErrorStream() : u.getInputStream();
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        if (in != null) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
            in.close();
        }
        if (code == 429) throw new java.io.IOException("limite");
        if (code >= 300) throw new java.io.IOException(String.format(Locale.US, "HTTP %d %s", code, cut(o.toString("UTF-8"), 120)));
        return new JSONObject(o.toString("UTF-8"));
    }

    private static String cut(String s, int n) { return s == null ? "" : s.length() > n ? s.substring(0, n) : s; }
}
