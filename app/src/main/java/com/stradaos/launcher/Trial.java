package com.stradaos.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.security.SecureRandom;
import java.util.Locale;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Probar un tema de pago 30 minutos viendo un anuncio (2.51).
 *
 * La app NO muestra anuncios ni lleva código de anuncios: la pantalla muestra un QR con el ID de la pantalla, el tema y
 * un número de un solo uso (nonce). El celular abre stradaos.org/probar, ve un anuncio con premio y el servicio de
 * Cloudflare (worker/) crea el código; la pantalla lo recibe sola (poll) o la persona lo escribe.
 *
 * Código: 8 letras de HMAC-SHA256(TrialKey.K, "STRADAOS-TRY-1|id|tema|nonce") en base32 de Crockford (Lic.b32).
 * La app hace la misma cuenta, así que el código también sirve sin internet en la pantalla. El límite de 1 prueba por
 * tema al día lo guarda el servicio (el celular siempre tiene internet para ver el anuncio).
 *
 * Los minutos solo cuentan con la pantalla encendida: se suman con uptimeMillis (no corre con el equipo dormido y no
 * depende de la hora del sistema), así cambiar la hora o quitar internet no alarga la prueba.
 *
 * Interruptor remoto: prueba.json en main (on, min, api). Se enciende cuando AdSense apruebe el sitio.
 *
 * 2.61 (Andrés, 29 dic.): mientras tanto, prueba GRATIS SIN ANUNCIO, 20 minutos y una sola vez por tema. No necesita
 * internet, llave ni servicio y no envía nada: lo ya probado queda en este equipo (try_used_<tema>), no vuelve al
 * restaurar una copia y solo se pierde al borrar todos los datos de StradaOS. Se apaga con "free": false en prueba.json;
 * si "on" también está encendido, quien ya usó la suya puede probar otra vez viendo el anuncio (1 vez al día).
 */
final class Trial {
    private Trial() { }

    static final String HEAD = "STRADAOS-TRY-1|";
    static final String DEFAULT_API = "https://stradaos-pruebas.stradaoslauncher.workers.dev";
    static final String PAGE = "https://stradaos.org/probar/";
    private static final String[] CONF = {
        "https://raw.githubusercontent.com/lordnordic-debug/StradaOS/main/prueba.json",
        "https://cdn.jsdelivr.net/gh/lordnordic-debug/StradaOS@main/prueba.json"};
    private static final String ALPHA = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";
    /** Un código pedido vale 30 minutos (lo mismo que guarda el servicio). */
    private static final long PENDING_MS = 30 * 60000L;
    /** Aviso cuando quedan 2 minutos. */
    static final long WARN_MS = 2 * 60000L;

    private static SharedPreferences p(Context c) { return c.getSharedPreferences("launcher", 0); }

    static boolean debug(Context c) { return c.getPackageName().endsWith(".debug"); }

    /** Llave de esta compilación. Sin la llave de publicación queda vacía; StradaOS Prueba usa una de prueba para que
     *  la regresión pueda recorrer las pantallas (esos códigos no los acepta el servicio de verdad). */
    static String key(Context c) {
        String k = TrialKey.K;
        if (k != null && k.length() > 0) return k;
        return debug(c) ? "stradaos-prueba-sin-llave" : "";
    }

    /** ¿Se ofrece «Probar 30 min»? Con llave, y encendido en prueba.json (o forzado en StradaOS Prueba). */
    static boolean enabled(Context c) {
        if (key(c).length() == 0) return false;
        SharedPreferences sp = p(c);
        // 2.61: en StradaOS Prueba solo con try_force (antes también con lic_test): si no, tras la gratis ofrecía la del anuncio
        return sp.getBoolean("try_on", false) || (debug(c) && sp.getBoolean("try_force", false));
    }

    static int minutes(Context c) {
        int m = p(c).getInt("try_min", 20);
        return m < 5 || m > 120 ? 20 : m;
    }

    /** Minutos de la prueba gratis sin anuncio («free_min» en prueba.json). */
    static int freeMinutes(Context c) {
        int m = p(c).getInt("try_free_min", 20);
        return m < 5 || m > 120 ? 20 : m;
    }

    static final int NONE = 0, FREE = 1, AD = 2;

    /** Qué prueba se ofrece de este tema: la gratis (una sola vez), la del anuncio o ninguna. */
    static int offer(Context c, String theme) {
        if (active(c, theme)) return NONE;
        SharedPreferences sp = p(c);
        if (sp.getBoolean("try_free", true) && !used(c, theme)) return FREE;
        return enabled(c) ? AD : NONE;
    }

    /** ¿Ya usó aquí la prueba gratis de este tema? */
    static boolean used(Context c, String theme) { return p(c).getBoolean("try_used_" + theme, false); }

    /** La prueba gratis: queda anotada apenas empieza. */
    static void startFree(Context c, String theme, String current) {
        p(c).edit().putBoolean("try_used_" + theme, true).commit();
        start(c, theme, current, freeMinutes(c) * 60000L);
    }

    /** El tema en prueba ya es suyo (lo compró): se olvida la prueba y el tema se queda puesto. */
    static void drop(Context c) {
        p(c).edit().remove("try_theme").remove("try_left").remove("try_prev").remove("try_warned").remove("try_over").remove("try_tick").commit();
    }

    static String api(Context c) {
        String a = p(c).getString("try_api", DEFAULT_API);
        return okApi(a) ? a : DEFAULT_API;
    }

    /** Solo servicios propios: un prueba.json alterado no puede mandar la pantalla a otro sitio. */
    static boolean okApi(String a) {
        return a != null && a.matches("https://[a-z0-9-]+\\.stradaoslauncher\\.workers\\.dev") || "https://api.stradaos.org".equals(a);
    }

    /** Baja prueba.json (en un hilo aparte), como mucho cada 6 horas salvo que se pida. */
    static void refresh(final Context c, boolean force) {
        final SharedPreferences sp = p(c);
        long last = sp.getLong("try_conf_at", 0), now = System.currentTimeMillis();
        if (!force && last > 0 && now - last < 6 * 3600000L && now >= last) return;
        sp.edit().putLong("try_conf_at", now).apply();
        new Thread(new Runnable() { public void run() {
            Net.init(c);   // TLS 1.2 y raíces actuales en Android 4.x (refresh corre antes que el resto de la red)
            for (String u : CONF) {
                try {
                    JSONObject o = new JSONObject(new String(Net.get(u + "?t=" + (System.currentTimeMillis() / 600000), 10000), "UTF-8"));
                    SharedPreferences.Editor e = sp.edit().putBoolean("try_on", o.optBoolean("on", false))
                        .putBoolean("try_free", o.optBoolean("free", true));
                    int m = o.optInt("min", 20);
                    if (m >= 5 && m <= 120) e.putInt("try_min", m);
                    int f = o.optInt("free_min", 20);
                    if (f >= 5 && f <= 120) e.putInt("try_free_min", f);
                    String a = o.optString("api", "");
                    if (okApi(a)) e.putString("try_api", a);
                    String rp = o.optString("reportes", "");      // 2.63: servicio de «Enviar reporte» («» = apagado)
                    e.putString("report_api", Report.okApi(rp) ? rp : "");
                    e.apply();
                    return;
                } catch (Throwable e) {
                    // 2.54: sin internet al encender (lo normal en un carro) no es una falla
                    if (e instanceof java.io.IOException) Guard.note("Prueba de temas: " + e);
                    else Guard.log("Prueba de temas: " + e);
                }
            }
        }}).start();
    }

    // ───────────────────────── código ─────────────────────────

    static String code(Context c, String theme, String nonce) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(key(c).getBytes("UTF-8"), "HmacSHA256"));
            return Lic.b32(m.doFinal((HEAD + Lic.id(c) + "|" + theme + "|" + nonce).getBytes("UTF-8")), 8);
        } catch (Throwable e) {
            return null;
        }
    }

    /** Lo que escribió la persona → 8 letras (sin guion; O→0, I/L→1), o null. */
    static String norm(String in) {
        if (in == null) return null;
        String s = in.toUpperCase(Locale.US).replaceAll("[^0-9A-Z]", "").replace('O', '0').replace('I', '1').replace('L', '1');
        if (s.length() != 8) return null;
        for (int i = 0; i < 8; i++) if (ALPHA.indexOf(s.charAt(i)) < 0) return null;
        return s;
    }

    // ───────────────────────── solicitud pendiente (el QR) ─────────────────────────

    /** Crea un número nuevo para este tema y lo guarda como la solicitud pendiente. */
    static String newRequest(Context c, String theme) {
        byte[] r = new byte[8];
        new SecureRandom().nextBytes(r);
        String n = Lic.b32(r, 7);
        p(c).edit().putString("try_req_n", n).putString("try_req_t", theme).putLong("try_req_at", System.currentTimeMillis()).apply();
        return n;
    }

    static String pendingNonce(Context c, String theme) {
        SharedPreferences sp = p(c);
        long at = sp.getLong("try_req_at", 0), now = System.currentTimeMillis();
        if (!theme.equals(sp.getString("try_req_t", "")) || now < at || now - at > PENDING_MS) return null;
        return sp.getString("try_req_n", null);
    }

    static String url(Context c, String theme, String nonce) {
        return PAGE + "?i=" + Lic.id(c) + "&t=" + theme + "&n=" + nonce + "&m=" + minutes(c) + "&l=" + I18n.lang;
    }

    /** Tema de la solicitud pendiente (QR o anuncio en esta pantalla), o null si no hay o ya venció. */
    static String pendingTheme(Context c) {
        String t = p(c).getString("try_req_t", null);
        return t != null && pendingNonce(c, t) != null ? t : null;
    }

    /** 3.ª forma: ver el anuncio en el navegador de esta misma pantalla. Solo si la pantalla puede: Android 5 o más
     *  nuevo (TLS 1.2 y un navegador que corre los anuncios de Google; en Android 4.x el navegador ni abre la página),
     *  un navegador instalado y conexión a internet en este momento. */
    static boolean canHere(Context c) {
        if (android.os.Build.VERSION.SDK_INT < 21) return false;
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            android.net.NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            if (ni == null || !ni.isConnected()) return false;
            android.content.pm.ResolveInfo ri = c.getPackageManager().resolveActivity(
                new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(PAGE)),
                android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null && !c.getPackageName().equals(ri.activityInfo.packageName);
        } catch (Throwable e) {
            return false;
        }
    }

    /** La dirección para abrir en esta pantalla: la página muestra «Volver a StradaOS» al terminar. */
    static String urlHere(Context c, String theme, String nonce) {
        return url(c, theme, nonce) + "&v=1&p=" + c.getPackageName();
    }

    /** ¿El código escrito es el de la solicitud pendiente de este tema? */
    static boolean matches(Context c, String theme, String typed) {
        String n = pendingNonce(c, theme), want = n == null ? null : code(c, theme, n), got = norm(typed);
        return want != null && want.equals(got);
    }

    static final int WAIT = 0, OK = 1, NO_NET = 2, BAD = 3;

    /** Pregunta al servicio si ya está el código de la solicitud pendiente (en un hilo aparte). */
    static int poll(Context c, String theme) {
        String n = pendingNonce(c, theme);
        if (n == null) return BAD;
        Net.init(c);
        try {
            HttpURLConnection h = Net.open(api(c) + "/poll?i=" + Lic.id(c) + "&n=" + n, 10000);
            int rc = h.getResponseCode();
            if (rc != 200) { h.disconnect(); return rc == 404 ? WAIT : NO_NET; }
            JSONObject o = new JSONObject(new String(Backup.readAll(h.getInputStream()), "UTF-8"));
            h.disconnect();
            String got = o.optString("c", "");
            return theme.equals(o.optString("t", "")) && got.equals(code(c, theme, n)) ? OK : BAD;
        } catch (Throwable e) {
            return NO_NET;
        }
    }

    // ───────────────────────── la prueba ─────────────────────────

    /** Empieza la prueba de este tema: guarda el tema que estaba puesto para volver a él al terminar. */
    static void start(Context c, String theme, String current, long ms) {
        SharedPreferences sp = p(c);
        String prev = current;
        // si ya había una prueba de otro tema, se vuelve al tema de antes de esa prueba
        if (prev != null && prev.equals(sp.getString("try_theme", null))) prev = sp.getString("try_prev", "");
        sp.edit().putString("try_theme", theme).putLong("try_left", ms).putString("try_prev", prev == null ? "" : prev)
            .putBoolean("try_warned", false).putBoolean("try_over", false)
            .putLong("try_day_" + theme, System.currentTimeMillis())
            .putLong("try_tick", SystemClock.uptimeMillis())
            .remove("try_req_n").remove("try_req_t").remove("try_req_at").commit();
    }

    /** Tema en prueba (aunque ya se haya acabado el tiempo y espere a que el carro pare), o null. */
    static String theme(Context c) {
        String t = p(c).getString("try_theme", null);
        return t == null || t.length() == 0 ? null : t;
    }

    static boolean active(Context c, String theme) { return theme != null && theme.equals(theme(c)); }

    static long left(Context c) { return Math.max(0, p(c).getLong("try_left", 0)); }

    /** Minutos que faltan, redondeados hacia arriba (para mostrarlos). */
    static int leftMin(Context c) { return (int) ((left(c) + 59999) / 60000); }

    /** ¿Probó este tema en las últimas 20 horas en esta pantalla? (solo para avisar antes; el límite real es del servicio) */
    static boolean triedRecently(Context c, String theme) {
        long t = p(c).getLong("try_day_" + theme, 0), now = System.currentTimeMillis();
        return t > 0 && now >= t && now - t < 20 * 3600000L;
    }

    static final int TICK_NONE = 0, TICK_WARN = 1, TICK_OVER = 2;

    /** Descuenta el tiempo desde la última vez (solo con la pantalla encendida). Devuelve si toca avisar o terminar.
     *  La última marca (uptimeMillis) se guarda en las preferencias: en el celular, Android cierra la app en segundo plano
     *  y al volver la marca de memoria se perdía (S23, 13 dic.: 11 min afuera contaron 4). uptimeMillis vuelve a 0 al
     *  reiniciar el equipo: si la marca guardada es mayor que la hora actual, no se descuenta nada. */
    static int tick(Context c, boolean screenOn) {
        long now = SystemClock.uptimeMillis();
        SharedPreferences sp = p(c);
        long last = sp.getLong("try_tick", 0);
        long dt = last <= 0 || now < last ? 0 : now - last;
        String t = theme(c);
        if (t == null) return TICK_NONE;
        if (sp.getBoolean("try_over", false)) return TICK_OVER;
        SharedPreferences.Editor e = sp.edit().putLong("try_tick", now);
        // dt grande = la app estuvo congelada o cerrada en segundo plano: con la pantalla encendida ese rato también
        // cuenta, hasta 30 min por vez. uptimeMillis no corre con el equipo dormido (pantalla apagada).
        long left = sp.getLong("try_left", 0);
        if (screenOn && dt > 0) left = Math.max(0, left - Math.min(dt, 30 * 60000L));
        e.putLong("try_left", left);
        int r = TICK_NONE;
        if (left <= 0) { e.putBoolean("try_over", true); r = TICK_OVER; }
        else if (left <= WARN_MS && !sp.getBoolean("try_warned", false)) { e.putBoolean("try_warned", true); r = TICK_WARN; }
        e.apply();
        return r;
    }

    /** Termina la prueba. Devuelve el tema al que hay que volver ("" = el tema sin premium) o null si el tema en uso no
     *  era el de la prueba (no hay que cambiar nada). */
    static String end(Context c, String current) {
        SharedPreferences sp = p(c);
        String t = theme(c), prev = sp.getString("try_prev", "");
        drop(c);
        if (t == null || current == null || !current.equals(t)) return null;
        return prev == null ? "" : prev;
    }

    /** Solo para las pruebas en el emulador: deja la prueba en estos milisegundos. */
    static void setLeft(Context c, long ms) {
        p(c).edit().putLong("try_left", ms).putBoolean("try_over", false).putBoolean("try_warned", false)
            .putLong("try_tick", SystemClock.uptimeMillis()).apply();
    }
}
