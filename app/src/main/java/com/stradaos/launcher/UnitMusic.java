package com.stradaos.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.SystemClock;

/**
 * 2.63: música USB y radio de las apps de fábrica que no publican sesión multimedia pero sí avisan con broadcasts propios.
 * SOPORTE A UNAS PANTALLAS: cada fuente solo existe si su app está instalada; en las demás pantallas no se registra ningún
 * aviso nuevo y todo sigue igual. Datos leídos de las exportaciones de los usuarios:
 *
 * - {@link #TWM} {@code com.tw.music} (Topway T3, Android 8.1; Anselmo, TikTok): cada canción en {@code com.tw.launcher.musicinfo}
 *   (msg_Song, msg_Artist, msg_path, msg_Albumart = JPEG) y, cada segundo mientras suena, {@code music_progress_duration} (ms).
 *   Botones: com.tw.music.action.prev / next / pp.
 * - {@link #TWV} {@code com.tw.media} (Topway sp7731e, Android 8.1; #145 omar-devloop): solo avisa al empezar cada canción
 *   ({@code com.tw.music.info}: musicTitle, «musicaArtist», musicAlbum, musicPath). Ni tiempo ni pausa: si suena o no se sabe por
 *   el sonido del sistema. Botones por el servicio del equipo (31 siguiente, 32 anterior, 33 reproducir, 34 pausa).
 * - {@link #GALA} {@code com.acloud.stub.localmusic} (AC8227L «B9320B», Android 8.1; #110 leviathan0999): canción en
 *   {@code update.widget.songname}, estado en {@code …playbtnstate} y tiempo en {@code …update_proBar}. Botones xy.android.*media.
 * - {@link #FMR} {@code com.android.fmradio} de esa misma pantalla: frecuencia en {@code com.android.radio.widget.freq_volue} y
 *   si suena en {@code xy.android.radio.isplay}. Botones xy.android.*media, {@code xy.fmradio.quit} la apaga.
 * - {@link #TWR} {@code com.tw.radio} de la T3: contesta su frecuencia si se le pregunta, mientras la app siga abierta. No dice si
 *   se oye, así que solo sale cuando la tarjeta no tiene otra cosa que mostrar.
 */
final class UnitMusic {
    static final String TWM = "com.tw.music", TWV = "com.tw.media", GALA = "com.acloud.stub.localmusic",
        FMR = "com.android.fmradio", TWR = "com.tw.radio";
    /** Origen de la pista en Main.showTrack. */
    static final String MUSIC = "eqm", RADIO = "eqr";
    /** Revisión del soporte (se ve en el diagnóstico): para saber qué Prueba tiene instalada el usuario. */
    static final String REV = "Equipo 2.63 r1";

    private static final String TWM_SONG = "com.tw.launcher.musicinfo", TWM_TIME = "com.tw.launcher.music_progress_duration",
        TWV_SONG = "com.tw.music.info",
        G_SONG = "update.widget.songname", G_STATE = "update.widget.playbtnstate", G_TIME = "update.widget.update_proBar",
        F_FREQ = "com.android.radio.widget.freq_volue", F_STATE = "xy.android.radio.isplay",
        R_ASK = "com.txznet.launcher.radio.action.send", R_SAY = "com.txznet.launcher.radio.action.recv";

    /** Solo para la regresión (gancho «equipo-musica:0»): como antes de la 2.63, para ver el «antes». */
    static boolean testOff;
    static boolean twm, twv, gala, fmr, twr;
    static boolean present;

    // la canción de ahora
    private static String app, title, artist, album, path, tagTitle, tagArtist, tagAlbum, reading;
    private static Bitmap art;
    private static boolean on;
    private static long durMs = -1, posMs = -1, tickAt;
    // la radio
    private static String radioApp, station;
    private static boolean radioOn;
    private static long radioAt;
    private static boolean radioShown;

    // para el diagnóstico
    private static int songs, ticks, radios, sent;
    private static long lastAt;
    private static String lastBtn = "ninguno";

    private UnitMusic() { }

    private static boolean has(Context c, String p) {
        try { c.getPackageManager().getPackageInfo(p, 0); return true; } catch (Throwable e) { return false; }
    }

    static boolean check(Context c) {
        boolean o = !testOff;
        twm = o && has(c, TWM);
        twv = o && has(c, TWV);
        gala = o && has(c, GALA);
        fmr = o && gala && has(c, FMR);     // com.android.fmradio también es la radio de fábrica de MediaTek: solo con la música GALA
        twr = o && twm && has(c, TWR);      // las T3 traen las dos
        present = twm || twv || gala;
        if (!present) forget();
        return present;
    }

    static void listen(IntentFilter f) {
        if (twm) { f.addAction(TWM_SONG); f.addAction(TWM_TIME); }
        if (twv) f.addAction(TWV_SONG);
        if (gala) { f.addAction(G_SONG); f.addAction(G_STATE); f.addAction(G_TIME); }
        if (fmr) { f.addAction(F_FREQ); f.addAction(F_STATE); }
        if (twr) f.addAction(R_SAY);
    }

    static boolean mine(String a) {
        return present && a != null && (a.equals(TWM_SONG) || a.equals(TWM_TIME) || a.equals(TWV_SONG) || a.equals(G_SONG)
            || a.equals(G_STATE) || a.equals(G_TIME) || a.equals(F_FREQ) || a.equals(F_STATE) || a.equals(R_SAY));
    }

    /** La música suena ahora (con TWV no hay tiempos: se mira el sonido del sistema, ver onCheck). */
    static boolean sounding() {
        return present && on && title != null && (TWV.equals(app) || SystemClock.elapsedRealtime() - tickAt < 3500);
    }

    static boolean radioSounding() { return present && radioOn && station != null && !TWR.equals(radioApp); }

    /** Un aviso de estas apps. Devuelve qué mostrar, o null si no cambia nada. */
    static NowPlaying.Track on(String a, Bundle x) {
        long now = SystemClock.elapsedRealtime();
        if (a.equals(F_FREQ) || a.equals(F_STATE) || a.equals(R_SAY)) return onRadio(a, x, now);
        lastAt = now;
        if (a.equals(TWM_TIME) || a.equals(G_TIME)) {
            ticks++;
            String k = a.equals(TWM_TIME) ? TWM : GALA;
            if (title == null || !k.equals(app)) {
                String t = a.equals(G_TIME) ? text(x.getString("curplaysong")) : null;
                if (t == null) return null;                     // StradaOS abrió con la música sonando: falta el título
                forget();
                app = k;
                title = t;
            }
            long p = a.equals(TWM_TIME) ? x.getInt("msg_music_progress", -1) : x.getInt("proBarvalue", -1);
            long d = a.equals(TWM_TIME) ? x.getInt("msg_music_duration", -1) : x.getInt("proBarmax", -1);
            // GALA avisa el tiempo también en pausa: solo cuenta como sonando si avanzó
            if (k.equals(GALA) && p == posMs) return null;
            if (p >= 0) posMs = p;
            if (d > 0) durMs = d;
            tickAt = now;
            on = true;
            return track();
        }
        if (a.equals(G_STATE)) {
            if (title == null || !GALA.equals(app)) return null;
            on = x.getBoolean("PlayState", false);
            if (on) tickAt = now;
            return track();
        }
        songs++;
        String t, ar, al = null, p, k;
        byte[] pic = null;
        boolean play = true;
        if (a.equals(TWM_SONG)) {
            k = TWM;
            t = text(x.getString("msg_Song")); ar = text(x.getString("msg_Artist")); p = text(x.getString("msg_path"));
            pic = x.getByteArray("msg_Albumart");
        } else if (a.equals(TWV_SONG)) {
            k = TWV;
            t = text(x.getString("musicTitle")); ar = text(x.getString("musicaArtist")); al = text(x.getString("musicAlbum")); p = text(x.getString("musicPath"));
        } else {
            k = GALA;
            t = text(x.getString("curplaysong")); ar = null; p = text(x.getString("curplaysongpath"));
            play = x.getBoolean("PlayState", true);
        }
        if (t == null) t = name(p);
        if (t == null) return null;
        if (!k.equals(app) || !t.equals(title) || p != null && !p.equals(path)) {
            forget();
            app = k; title = t; path = p;
        }
        if (ar != null) artist = ar;
        if (al != null) album = al;
        if (pic != null && pic.length > 100) art = picture(pic);
        on = play;
        tickAt = now;
        return track();
    }

    private static NowPlaying.Track onRadio(String a, Bundle x, long now) {
        radios++;
        if (a.equals(F_STATE)) {
            int v = x.getInt("isplay", 0);
            radioApp = FMR;
            radioOn = v != 0;
            radioAt = now;
            return station == null ? null : radio();
        }
        if (a.equals(F_FREQ)) {
            String band = text(x.getString("fmoram"));
            int f = x.getInt("freq", 0);
            if (f <= 0) return null;
            boolean am = "AM".equalsIgnoreCase(band);
            station = am ? f + " kHz" : mhz(f / 100f);
            radioApp = FMR;
            radioOn = true;
            radioAt = now;
            return radio();
        }
        if (!twr || x.getInt("action", 0) != 1) return null;
        float f = x.getFloat("frequency", 0);
        if (f <= 0) return null;
        // la T3 dice 981 por 98,1 MHz y 900 por 900 kHz, sin decir la banda: en el rango de FM se toma como FM
        station = f >= 875 && f <= 1080 ? mhz(f / 10f) : Math.round(f) + " kHz";
        radioApp = TWR;
        radioOn = true;
        radioAt = now;
        return radio();
    }

    private static String mhz(float f) { return String.format(java.util.Locale.US, "%.1f MHz", f); }

    private static NowPlaying.Track radio() {
        NowPlaying.Track t = new NowPlaying.Track();
        t.origin = RADIO;
        t.source = "Radio";
        t.title = station;
        t.playing = radioOn;
        t.artSet = true;
        radioShown = true;
        return t;
    }

    /** La T3 solo contesta la frecuencia con su radio abierta. */
    static void askRadio(Context c) {
        if (!twr) return;
        try {
            Intent i = new Intent(R_ASK);
            i.setPackage(TWR);
            i.putExtra("action", 10);
            c.sendBroadcast(i);
        } catch (Throwable ignored) { }
    }

    /** Revisión cada pocos segundos: pausas que la app no avisa y radios que se cerraron. Puede devolver null. */
    static NowPlaying.Track onCheck(boolean music) {
        long now = SystemClock.elapsedRealtime();
        if (radioShown && TWR.equals(radioApp) && now - radioAt > 12000) {
            radioShown = false;
            radioOn = false;
            station = null;
            NowPlaying.Track t = new NowPlaying.Track();
            t.origin = RADIO;
            t.clear = true;
            t.playing = false;
            return t;
        }
        if (title == null) return null;
        if (TWV.equals(app)) {
            if (now - tickAt < 3000 || music == on) return null;    // recién empezó: el sonido tarda un momento
            on = music;
            return track();
        }
        if (!on || now - tickAt < 3800) return null;
        on = false;
        return track();
    }

    private static void forget() {
        app = title = artist = album = path = tagTitle = tagArtist = tagAlbum = reading = null;
        art = null;
        durMs = posMs = -1;
        on = false;
    }

    static NowPlaying.Track track() {
        NowPlaying.Track t = new NowPlaying.Track();
        t.origin = MUSIC;
        t.source = "Música";
        t.title = tagTitle != null && (title.equals(name(path)) || NwdMusic.clean(title).equals(name(path))) ? tagTitle : NwdMusic.clean(title);
        t.artist = artist != null ? artist : tagArtist;
        t.album = album != null ? album : tagAlbum;
        t.playing = on;
        if (durMs > 0) t.durationMs = durMs;
        if (posMs >= 0) t.positionMs = posMs;
        if (art != null) { t.art = art; t.artSet = true; }
        return t;
    }

    private static String text(String s) {
        if (s == null) return null;
        s = s.trim();
        return s.length() == 0 || "<unknown>".equalsIgnoreCase(s) || "unknown".equalsIgnoreCase(s) || "null".equalsIgnoreCase(s) ? null : s;
    }

    private static String name(String p) {
        if (p == null) return null;
        String n = p.substring(p.lastIndexOf('/') + 1);
        int k = n.lastIndexOf('.');
        return text(k > 0 ? n.substring(0, k) : n);
    }

    private static Bitmap picture(byte[] b) {
        try {
            BitmapFactory.Options op = new BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(b, 0, b.length, op);
            int s = 1;
            while (Math.max(op.outWidth, op.outHeight) / (s * 2) >= 500) s *= 2;
            op = new BitmapFactory.Options();
            op.inSampleSize = s;
            return BitmapFactory.decodeByteArray(b, 0, b.length, op);
        } catch (Throwable e) { return null; }
    }

    /** El archivo de la canción, para leer sus etiquetas y su carátula; null = no hace falta o ya se leyó. */
    static String toRead() {
        if (path == null || path.equals(reading) || artist != null && art != null) return null;
        reading = path;
        return path;
    }

    static NowPlaying.Track onTags(String p, NwdMusic.Tags r) {
        if (title == null || !p.equals(path)) return null;
        tagTitle = r.title;
        tagArtist = r.artist;
        tagAlbum = r.album;
        if (art == null) art = r.art;
        return tagTitle == null && tagArtist == null && art == null ? null : track();
    }

    /** La app que pone lo que muestra la tarjeta (para abrirla al tocar el reproductor). */
    static String openPkg(String origin) { return RADIO.equals(origin) ? radioApp : app; }

    /**
     * Un botón a la app de fábrica. which: 1 siguiente, -1 anterior, 0 play/pausa. false = esa app no lo atiende (sigue el
     * camino de siempre).
     */
    static boolean command(Context c, String origin, int which) {
        if (!present) return false;
        boolean ok;
        if (RADIO.equals(origin)) {
            if (!FMR.equals(radioApp) || which == 0 && !radioOn) return false;
            ok = send(c, FMR, which > 0 ? "xy.android.nextmedia" : which < 0 ? "xy.android.previousmedia" : "xy.fmradio.quit");
        } else if (TWM.equals(app)) ok = send(c, TWM, which > 0 ? "com.tw.music.action.next" : which < 0 ? "com.tw.music.action.prev" : "com.tw.music.action.pp");
        else if (GALA.equals(app)) ok = send(c, GALA, which > 0 ? "xy.android.nextmedia" : which < 0 ? "xy.android.previousmedia" : "xy.android.playpause");
        else if (TWV.equals(app)) {
            ok = Tw.music(which > 0 ? 31 : which < 0 ? 32 : on ? 34 : 33);
            if (ok && which == 0) { on = !on; tickAt = SystemClock.elapsedRealtime(); }
        } else return false;
        if (!ok) return false;
        sent++;
        lastBtn = (which > 0 ? "siguiente" : which < 0 ? "anterior" : "play/pausa") + " a " + (RADIO.equals(origin) ? radioApp : app);
        BtBridge.log("Equipo: botón " + lastBtn);
        return true;
    }

    private static boolean send(Context c, String pkg, String action) {
        try {
            Intent i = new Intent(action);
            i.setPackage(pkg);
            i.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            c.sendBroadcast(i);
            return true;
        } catch (Throwable e) { return false; }
    }

    /** Líneas del diagnóstico; vacío si la pantalla no tiene ninguna de estas apps. */
    static String report() {
        if (!present) return "";
        long now = SystemClock.elapsedRealtime();
        return "\nMúsica y radio de fábrica: " + (twm ? TWM + " " : "") + (twv ? TWV + " " : "") + (gala ? GALA + " " : "") + (fmr ? FMR + " " : "") + (twr ? TWR : "")
            + "\n  canciones avisadas: " + songs + " · avisos de tiempo: " + ticks + (lastAt > 0 ? " · el último hace " + (now - lastAt) / 1000 + " s" : "")
            + (title != null ? "\n  «" + title + "» — " + artist + (on ? " · sonando" : " · en pausa") : "")
            + "\n  radio: " + (radios == 0 ? "ningún aviso" : radios + " avisos, " + station + (radioOn ? " · encendida" : " · apagada"))
            + "\n  botones enviados: " + sent + " · " + lastBtn
            + "\n  StradaOS " + REV;
    }
}
