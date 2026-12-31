package com.stradaos.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSession;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/** Pista en reproducción en Android 5+: cualquier app de música, Android Auto/CarPlay nativos, Bluetooth del sistema. */
public class MediaWatcher {
    private static MediaWatcher instance;
    private final Context ctx;
    private final NowPlaying.Listener listener;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private MediaSessionManager msm;
    private MediaController current;
    /** Todas las sesiones activas, cada una con su escucha: si otra app empieza a sonar (p. ej. un video que
     *  se puso en segundo plano), el reproductor pasa a ella aunque la lista de sesiones no haya cambiado. */
    private final List<MediaController> all = new ArrayList<MediaController>();
    private final List<MediaController.Callback> allCb = new ArrayList<MediaController.Callback>();

    // ── 2.54 r2: Z-Link (CarPlay / Android Auto por Wi-Fi de Zjinnova) tiene la canción pero no la comparte: su sesión
    // multimedia está vacía y la pasa por un canal propio (ver docs/ESTADO_PROYECTO.md). Mientras esa sesión vacía sea la
    // que se muestra y suene algo, el reproductor dice «Z-Link» / «Música del celular» en vez de «Nada sonando». Los botones siguen
    // yendo por la tecla multimedia, como antes (command devuelve false), porque así ya funcionaban.
    static final String ZLINK_SRC = "Z-Link";   // r3: sirve igual con CarPlay y con Android Auto (Z-Link no dice cuál es)
    static final String ZLINK_TITLE = "Música del celular";
    /** Desde cuándo (elapsedRealtime) la sesión vacía de Z-Link es la actual y suena algo; 0 = no. */
    private long zlSince;
    /** Última vez que sonó algo con esa sesión vacía como la actual. */
    private long zlLast;
    /** Lo último que se le mostró al reproductor fue «Z-Link». */
    private boolean zlShown;
    /** Sin sonido tanto tiempo, se deja de mostrar (el celular se desconectó o la app quedó abierta sin nada). */
    private static final long ZL_QUIET = 10 * 60 * 1000L;

    static boolean isZlink(String pkg) {
        return pkg != null && pkg.toLowerCase(java.util.Locale.US).contains("zlink");
    }

    public MediaWatcher(Context c, NowPlaying.Listener l) {
        ctx = c.getApplicationContext();
        listener = l;
        instance = this;
    }

    static void kick(Context c) { if (instance != null) instance.start(); }

    public boolean start() {
        try {
            msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            ComponentName cn = new ComponentName(ctx, MediaListener.class);
            msm.removeOnActiveSessionsChangedListener(sessions);
            msm.addOnActiveSessionsChangedListener(sessions, cn);
            pick(msm.getActiveSessions(cn));
            return true;
        } catch (Throwable e) {
            return false;   // sin "Acceso a notificaciones"
        }
    }

    public void stop() {
        ui.removeCallbacks(zlTick);
        try { if (msm != null) msm.removeOnActiveSessionsChangedListener(sessions); } catch (Throwable ignored) { }
        if (current != null) try { current.unregisterCallback(cb); } catch (Throwable ignored) { }
        current = null;
        watchAll(null);
    }

    private static boolean playing(MediaController m) {
        try {
            PlaybackState st = m.getPlaybackState();
            return st != null && (st.getState() == PlaybackState.STATE_PLAYING || st.getState() == PlaybackState.STATE_BUFFERING);
        } catch (Throwable e) { return false; }
    }

    /**
     * 2.54: la sesión dice algo (un estado o una canción). Z-Link abre una vacía y la deja ahí: si estaba de primera, el
     * reproductor se quedaba con ella aunque otra app sí tuviera canción.
     */
    private static boolean useful(MediaController m) {
        if (m == null) return false;
        try {
            PlaybackState st = m.getPlaybackState();
            if (st != null && st.getState() != PlaybackState.STATE_NONE) return true;
            MediaMetadata md = m.getMetadata();
            return md != null && (md.getString(MediaMetadata.METADATA_KEY_TITLE) != null || md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) != null
                || md.getString(MediaMetadata.METADATA_KEY_ARTIST) != null);
        } catch (Throwable e) { return false; }
    }

    /**
     * 2.54.1 (Phil Gable, comprador de todos los temas: «desde la actualización los botones no pasan ni pausan»): en la
     * 2.54.0 CUALQUIER sesión vacía cedía el puesto a otra con canción. Hay reproductores que suenan con la sesión vacía
     * (solo la usan para las teclas): StradaOS se pasaba a la canción vieja de otra app y los botones le llegaban a ella.
     * Desde la 2.54.1 NINGUNA cede: la elección es exactamente la de la 2.53 para todos (r2, 18 dic.: tampoco Z-Link; su
     * sesión vacía ya era la que se mostraba en la pantalla de Javier, y si cediera, con una canción vieja en pausa de
     * otra app le pasaría lo mismo que a Phil). Lo de Z-Link es solo el aviso «Z-Link · Música del celular» de emit().
     * Regla: un arreglo para una pantalla actúa solo en esa pantalla; lo que ya funcionaba queda como estaba.
     */
    private static boolean skipEmpty(MediaController m) {
        return testOld254 && (m == null || !useful(m));
    }

    /** Solo para la regresión (gancho «musica-254:1»): elegir la sesión como la 2.54.0, para ver el fallo. */
    static boolean testOld254;

    private static boolean same(MediaController a, MediaController b) {
        return a != null && b != null && a.getSessionToken().equals(b.getSessionToken());
    }

    // ── 2.60 (sashabeep, Reddit): «Fuente del reproductor». Con una app elegida, la tarjeta se queda con la canción de esa app
    // aunque el celular mande otra por Bluetooth o suene otra cosa. Sin elegir (null, de fábrica) nada de esto corre: todo sigue
    // como siempre. Mientras la app elegida no tenga una canción (cerrada, recién abierta) también es como siempre.
    /** Paquete de la app elegida, o null = automática. */
    static volatile String fixed;
    /** Última vez (elapsedRealtime) que la app elegida tenía canción: entre una y otra a veces se queda sin datos un momento. */
    private static long fixedAt;

    private static boolean hasSong(MediaController m) {
        try {
            MediaMetadata md = m.getMetadata();
            if (md == null) return false;
            for (String k : new String[]{MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE, MediaMetadata.METADATA_KEY_ARTIST}) {
                String v = md.getString(k);
                if (v != null && v.trim().length() > 0 && !blank(v, tw(m))) return true;
            }
        } catch (Throwable ignored) { }
        return false;
    }

    private static boolean mine(MediaController m) {
        try { return m != null && fixed != null && fixed.equals(m.getPackageName()); } catch (Throwable e) { return false; }
    }

    /** La sesión de la app elegida: la que suena; si no, la que ya se mostraba; si no, la primera con canción. */
    private MediaController fixedIn(List<MediaController> list) {
        if (fixed == null || list == null) return null;
        MediaController first = null;
        for (MediaController m : list) if (mine(m) && hasSong(m)) {
            if (playing(m) || first == null || same(m, current) && !playing(first)) first = m;
            if (playing(m)) break;
        }
        return first;
    }

    /** La tarjeta es de la app elegida: los avisos de las demás fuentes no la cambian. */
    static boolean holds() {
        if (fixed == null) return false;
        MediaWatcher w = instance;
        if (w == null || !mine(w.current)) return false;
        long now = SystemClock.elapsedRealtime();
        if (hasSong(w.current)) { fixedAt = now; return true; }
        return fixedAt > 0 && now - fixedAt < 5000;
    }

    /** Cambió algo en una sesión. true = la regla de la app elegida ya decidió (las reglas de siempre no corren). */
    private boolean fixedStep(MediaController m) {
        if (fixed == null) return false;
        if (mine(m)) {
            if (hasSong(m) && !same(current, m) && (!holds() || playing(m) && !playing(current))) { switchTo(m); return true; }
            return holds();
        }
        return holds();
    }

    /** La tarjeta mostraba otra cosa: vuelve a mandar la canción de la app elegida. */
    void showNow() { emit(); }

    /** Escucha el estado de todas las sesiones (no solo la que se muestra). */
    private void watchAll(List<MediaController> list) {
        for (int i = 0; i < all.size(); i++) try { all.get(i).unregisterCallback(allCb.get(i)); } catch (Throwable ignored) { }
        all.clear();
        allCb.clear();
        if (list == null) return;
        for (final MediaController m : list) {
            if (Tw.present) noteScreenApp(m);   // 2.55.2: solo pantallas TW (solo anota)
            MediaController.Callback c = new MediaController.Callback() {
                public void onPlaybackStateChanged(PlaybackState st) {
                    if (Tw.present) noteScreenApp(m);   // 2.55.2: solo pantallas TW (solo anota)
                    if (fixedStep(m)) return;
                    // otra app empezó a sonar y la que se muestra no: pasar a la que suena
                    if (st != null && st.getState() == PlaybackState.STATE_PLAYING
                            && (current == null || (!current.getSessionToken().equals(m.getSessionToken()) && !playing(current)))) {
                        switchTo(m);
                    } else if (skipEmpty(current) && !same(current, m) && useful(m)) switchTo(m);
                }
                public void onMetadataChanged(MediaMetadata md) {
                    if (fixedStep(m)) return;
                    if (skipEmpty(current) && !same(current, m) && useful(m)) switchTo(m);
                }
            };
            try { m.registerCallback(c, ui); all.add(m); allCb.add(c); } catch (Throwable ignored) { }
        }
    }

    private void switchTo(MediaController best) {
        if (current != null && best != null && current.getSessionToken().equals(best.getSessionToken())) { emit(); return; }
        if (current != null) try { current.unregisterCallback(cb); } catch (Throwable ignored) { }
        current = best;
        if (current != null) current.registerCallback(cb, ui);
        // 2.54.1: qué app se muestra (para el diagnóstico en el registro y para la regresión)
        try { android.util.Log.i("StradaMusica", "se muestra " + (current != null ? current.getPackageName() : "ninguna")); } catch (Throwable ignored) { }
        emit();
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener sessions = new MediaSessionManager.OnActiveSessionsChangedListener() {
        public void onActiveSessionsChanged(List<MediaController> list) { pick(list); }
    };

    private void pick(List<MediaController> list) {
        watchAll(list);
        MediaController best = fixedIn(list);
        if (best == null && list != null) {
            for (MediaController m : list) if (playing(m)) { best = m; break; }
            // nada suena: se mantiene la que se mostraba si sigue activa; si no, la primera de la lista
            if (best == null && current != null)
                for (MediaController m : list) if (same(m, current)) { best = m; break; }
            // solo en la regresión (como la 2.54.0): la que se mostraba está vacía → la primera que tenga algo
            if (skipEmpty(best)) for (MediaController m : list) if (useful(m)) { best = m; break; }
            if (best == null && !list.isEmpty()) best = list.get(0);
        }
        switchTo(best);
    }

    /** Para el diagnóstico: cada sesión multimedia activa (app, estado, canción). «*» = la que se muestra. */
    static String report() {
        MediaWatcher w = instance;
        if (w == null) return "el lector no arrancó";
        List<MediaController> list;
        try {
            list = w.msm.getActiveSessions(new ComponentName(w.ctx, MediaListener.class));
        } catch (Throwable e) {
            return "sin acceso (" + e.getClass().getSimpleName() + ")";
        }
        if (list == null || list.isEmpty()) return "ninguna (ninguna app publica lo que suena)";
        StringBuilder sb = new StringBuilder(list.size() + "");
        for (MediaController m : list) {
            boolean cur = w.current != null && w.current.getSessionToken().equals(m.getSessionToken());
            String st = "?";
            try {
                PlaybackState p = m.getPlaybackState();
                if (p != null) st = p.getState() == PlaybackState.STATE_PLAYING ? "sonando"
                    : p.getState() == PlaybackState.STATE_PAUSED ? "en pausa"
                    : p.getState() == PlaybackState.STATE_BUFFERING ? "cargando" : "estado " + p.getState();
            } catch (Throwable ignored) { }
            String song = "sin datos de la canción";
            try {
                MediaMetadata md = m.getMetadata();
                if (md != null) {
                    String t = md.getString(MediaMetadata.METADATA_KEY_TITLE), a = md.getString(MediaMetadata.METADATA_KEY_ARTIST);
                    if (t != null || a != null) song = "«" + t + "» — " + a;
                }
            } catch (Throwable ignored) { }
            sb.append("\n  ").append(cur ? "* " : "· ").append(m.getPackageName()).append(": ").append(st).append(", ").append(song);
        }
        if (zlEmpty(w.current)) sb.append("\n  Z-Link sin canción: ").append(w.zlShown ? "se muestra «" + ZLINK_SRC + "»"
            : "esperando sonido (música activa: " + (w.musicOn() ? "sí" : "no") + ")");
        return sb.toString();
    }

    /** 2.54 r2: paquete de Z-Link si el reproductor muestra «Z-Link» (para abrirla al tocar el reproductor). */
    static String zlPkg() {
        MediaWatcher w = instance;
        try { return w != null && w.zlShown && w.current != null ? w.current.getPackageName() : null; } catch (Throwable e) { return null; }
    }

    /**
     * 2.56.1 (#162, jaheaga; solo lo usan las pantallas TW): true si una app distinta de «pkg» está sonando ahora y dice qué canción es (YouTube Music, Spotify…). Una sesión
     * vacía (Z-Link) no cuenta: ahí el Bluetooth puede ser lo único que sabe la canción.
     */
    static boolean otherPlaying(String pkg) {
        MediaWatcher w = instance;
        if (w == null) return false;
        for (MediaController m : w.all) {
            try {
                if (m.getPackageName().equals(pkg) || !playing(m)) continue;
                MediaMetadata md = m.getMetadata();
                if (md != null && (md.getString(MediaMetadata.METADATA_KEY_TITLE) != null
                        || md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) != null)) return true;
            } catch (Throwable ignored) { }
        }
        return false;
    }

    /** 2.56.1 (solo NWD, ver Main.nwdMusicHold): la música USB se detuvo; si otra app está sonando, se muestra. */
    void showIfPlaying() { if (current != null && playing(current)) emit(); }

    /** true si hay una sesión activa de cualquier app (aunque esté en pausa). */
    public boolean hasSession() { return current != null; }

    private final MediaController.Callback cb = new MediaController.Callback() {
        public void onMetadataChanged(MediaMetadata m) { emit(); }
        public void onPlaybackStateChanged(PlaybackState s) { emit(); }
        public void onSessionDestroyed() { start(); }
    };

    /** La sesión es de Z-Link y no dice nada (ni estado ni canción). */
    private static boolean zlEmpty(MediaController m) {
        try { return m != null && isZlink(m.getPackageName()) && !useful(m); } catch (Throwable e) { return false; }
    }

    /** Solo para la regresión (gancho «zlink-sonido»): null = el sonido real; true/false = forzado (el emulador va sin audio). */
    static Boolean testSound;

    /** ¿Suena algo ahora? (el sonido de Z-Link sale por la pantalla, no por Bluetooth) */
    private boolean musicOn() {
        if (testSound != null) return testSound;
        try { return ((android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE)).isMusicActive(); }
        catch (Throwable e) { return false; }
    }

    /** Una sesión vacía no avisa nada: mientras Z-Link sea la actual se revisa el sonido cada 2 s. */
    private final Runnable zlTick = new Runnable() {
        public void run() {
            if (!zlEmpty(current)) { zlSince = 0; if (zlShown) emit(); return; }
            boolean on = musicOn(), hold = zlStep(on);
            if (hold != zlShown || (hold && on != lastOn)) emit();   // emit vuelve a programar la revisión
            else ui.postDelayed(this, 2000);
        }
    };
    private boolean lastOn;

    /** Actualiza zlSince/zlLast; decide si se muestra «Z-Link». */
    private boolean zlStep(boolean on) {
        long now = SystemClock.elapsedRealtime();
        if (on) { if (zlSince == 0) zlSince = now; zlLast = now; }
        else if (zlSince != 0 && now - zlLast > ZL_QUIET) zlSince = 0;
        return zlSince != 0;
    }

    /** La sesión del Bluetooth de las pantallas Topway. */
    private static boolean tw(MediaController m) { return Tw.present && Tw.PKG.equals(m.getPackageName()); }

    static final String ANDROID_BT = "com.android.bluetooth";

    private static boolean btBlank(MediaController m) {
        try { return (NowPlaying.twOldShown || FactoryBt.kind == FactoryBt.CARS && FactoryBt.shown) && btApp.equals(m.getPackageName()); }
        catch (Throwable e) { return false; }
    }

    /** El paquete del Bluetooth de Android (la regresión pone aquí una app falsa, gancho «tw-sesion»). */
    static String btApp = ANDROID_BT;

    private static boolean isBt(MediaController m) {
        try { return m != null && btApp.equals(m.getPackageName()); } catch (Throwable e) { return false; }
    }

    /**
     * 2.62 (#187): SOPORTE SOLO PARA LAS TW DE ANTES (ver Tw.old). Lo que dice su sesión de Bluetooth no sirve: o «estado 0»
     * aunque suene, o un «en pausa» viejo. r2 (SirLentas, 31 dic.: con ese «en pausa» la r1 no actuaba, la pausa se iba al
     * servicio del equipo y ese servicio la acepta sin hacer nada): los botones van siempre a la sesión de Bluetooth (siguiente
     * y anterior ya le funcionaban por ahí) y se pausa o reproduce según lo que avisa la pantalla. Si en 2,5 s la pantalla no
     * avisa el cambio, se prueba el botón de su servicio, que decide con el estado que él conoce.
     * false = no aplica (sigue lo de siempre). «origin»: de dónde es la canción de la tarjeta.
     */
    boolean twOldCommand(final Context c, int which, String origin) {
        if (!Tw.old()) return false;
        MediaController m = isBt(current) ? current : null;
        if (m == null && "bt".equals(origin)) for (MediaController x : all) if (isBt(x)) { m = x; break; }
        if (m == null) return false;
        try {
            MediaController.TransportControls tc = m.getTransportControls();
            ui.removeCallbacks(twOldCheck);
            if (which != 0) {
                if (which > 0) tc.skipToNext(); else tc.skipToPrevious();
                BtBridge.log("TW de antes: " + (which > 0 ? "siguiente" : "anterior") + " por la sesión de Bluetooth");
                return true;
            }
            Boolean on = NowPlaying.twOldPlaying;
            final boolean pause;
            if (on != null) pause = on;
            else if (playing(m)) pause = true;
            else { pause = twOldGuess; twOldGuess = !twOldGuess; }   // la pantalla aún no ha dicho si suena: una vez cada cosa
            if (pause) tc.pause(); else tc.play();
            BtBridge.log("TW de antes: " + (pause ? "pausa" : "reproducir") + " por la sesión de Bluetooth" + (on == null ? " (sin aviso de la pantalla)" : "")
                + " · la sesión decía estado " + (m.getPlaybackState() == null ? "ninguno" : String.valueOf(m.getPlaybackState().getState())));
            twOldCheck = new Runnable() { public void run() {
                Boolean now = NowPlaying.twOldPlaying;
                if (now != null && now != pause) { BtBridge.log("TW de antes: respondió"); return; }
                BtBridge.log("TW de antes: sin respuesta en 2,5 s, se prueba el servicio del equipo");
                Tw.command(c, 0);
            }};
            ui.postDelayed(twOldCheck, 2500);
            return true;
        } catch (Throwable e) { return false; }
    }

    private Runnable twOldCheck = new Runnable() { public void run() { } };
    private boolean twOldGuess;

    private static boolean blank(String v, boolean tw) {
        if (v == null) return false;
        v = v.trim();
        // com.tw.bt (Topway TS10S, en español) manda además «Unavailable» como artista, y «Desconocido» en los dos al volver de la radio
        return "Not Provided".equalsIgnoreCase(v) || tw && ("Unavailable".equalsIgnoreCase(v) || "Desconocido".equalsIgnoreCase(v));
    }

    private void emit() {
        final NowPlaying.Track t = new NowPlaying.Track();
        t.origin = "ms";
        boolean noSong = false;
        // 2.54 r2: Z-Link con la sesión vacía
        boolean zl = zlEmpty(current);
        boolean on = zl && musicOn();
        boolean hold = zl && zlStep(on);
        if (!zl) zlSince = 0;
        ui.removeCallbacks(zlTick);
        if (zl) ui.postDelayed(zlTick, 2000);
        if (zlShown && !hold) {
            // se deja de mostrar: se borra la pista para que «Música del celular» no se quede pegada
            NowPlaying.Track c = new NowPlaying.Track();
            c.origin = "ms";
            c.clear = true;
            c.artSet = true;
            listener.onTrack(c);
        }
        zlShown = hold;
        lastOn = on;
        if (hold) {
            t.source = ZLINK_SRC;
            t.title = I18n.t(ZLINK_TITLE);
            t.playing = on;
            t.artSet = true;   // sin carátula
            listener.onTrack(t);
            return;
        }
        if (current == null) {
            t.clear = true;
            t.artSet = true;
        } else {
            try {
                t.source = String.valueOf(ctx.getPackageManager().getApplicationLabel(
                        ctx.getPackageManager().getApplicationInfo(current.getPackageName(), 0)));
            } catch (Throwable e) { t.source = current.getPackageName(); }
            MediaMetadata m = current.getMetadata();
            if (m != null) {
                t.title = m.getString(MediaMetadata.METADATA_KEY_TITLE);
                if (t.title == null) t.title = m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                t.artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST);
                if (t.artist == null) t.artist = m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
                t.album = m.getString(MediaMetadata.METADATA_KEY_ALBUM);
                // 2.58 (#110): el Bluetooth de Android pone «Not Provided» cuando el celular no dice qué suena; no es una canción
                boolean tw = tw(current);
                if (blank(t.title, tw) && (t.artist == null || t.artist.trim().length() == 0 || blank(t.artist, tw))) {
                    t.title = t.artist = t.album = null;
                    noSong = true;
                }
                // 2.62 (#187, #179): SOPORTE SOLO PARA ESAS PANTALLAS: el Bluetooth de Android abre una sesión con la canción en
                // blanco («») y la canción de verdad la pone el Bluetooth de fábrica. Solo cuando ya la puso, lo vacío no la tapa.
                if (btBlank(current) && (t.title == null || t.title.trim().length() == 0) && (t.artist == null || t.artist.trim().length() == 0)) {
                    t.title = t.artist = t.album = null;
                    noSong = true;
                }
                long d = m.getLong(MediaMetadata.METADATA_KEY_DURATION);
                if (d > 0) t.durationMs = d;
                Bitmap art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                t.art = art;
                t.artSet = true;
            }
            PlaybackState st = current.getPlaybackState();
            if (st != null) {
                t.playing = st.getState() == PlaybackState.STATE_PLAYING || st.getState() == PlaybackState.STATE_BUFFERING;
                long pos = st.getPosition();
                if (pos >= 0) {
                    if (t.playing && st.getLastPositionUpdateTime() > 0)
                        pos += (long) ((SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime()) * st.getPlaybackSpeed());
                    t.positionMs = pos;
                }
            }
        }
        // en pausa y sin canción: no se muestra nada (si otra fuente puso una canción, showTrack no la borra)
        if (noSong && !Boolean.TRUE.equals(t.playing)) { t.clear = true; t.artSet = true; }
        listener.onTrack(t);
    }

    // ── 2.55.2 (Phil Gable): pantallas TW / Topway (com.tw.bt) con una app de música instalada EN LA PANTALLA (Apple
    // Music…). SOPORTE A UNA PANTALLA: solo se usa si Tw.present (lo decide Main.mediaClick). Su diagnóstico (21 dic.):
    // con Apple Music sonando, los botones del reproductor se iban al servicio de comandos del equipo (el Bluetooth de la
    // TW, que no sonaba) y Apple Music no se enteraba. Aquí se busca la app de la pantalla a la que le tocan los botones.

    /** Sesión de una app de la pantalla: ni la del Bluetooth TW (com.tw.bt) ni Z-Link; con estado o canción. */
    private static boolean screenApp(MediaController m) {
        try {
            String p = m.getPackageName();
            if (Tw.old() && btApp.equals(p)) return false;   // 2.62 r2 (#187): el Bluetooth de Android no es una app de la pantalla (ver twOldCommand)
            return p != null && !Tw.PKG.equals(p) && !isZlink(p) && useful(m);
        } catch (Throwable e) { return false; }
    }

    /** Última app de la pantalla que sonó (o se pausó) y cuándo (elapsedRealtime): para volver a darle ▶ tras la pausa. */
    private MediaSession.Token twAppToken;
    private long twAppAt;

    /** Anota la app de la pantalla si suena o acaba de pausarse. */
    private void noteScreenApp(MediaController m) {
        if (m == null || !screenApp(m)) return;
        try {
            PlaybackState st = m.getPlaybackState();
            int s = st != null ? st.getState() : PlaybackState.STATE_NONE;
            if (s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING || s == PlaybackState.STATE_PAUSED) {
                twAppToken = m.getSessionToken();
                twAppAt = SystemClock.elapsedRealtime();
            }
        } catch (Throwable ignored) { }
    }

    /**
     * 2.55.2, solo pantallas TW: la app de la pantalla que debe recibir los botones, o null (siguen como antes).
     * 1) la que suena ahora; 2) si nada suena: la última que sonó (hasta 10 min), siempre que haya sonado DESPUÉS que el
     * Bluetooth de la TW (btMovedAt): así, quien sonó de último es quien recibe ▶.
     */
    private MediaController twTarget(long btMovedAt) {
        if (holds()) return current;   // 2.60: la app elegida en «Fuente del reproductor»
        for (MediaController m : all) if (playing(m) && screenApp(m)) return m;
        if (twAppToken == null || twAppAt <= btMovedAt || SystemClock.elapsedRealtime() - twAppAt > 10 * 60 * 1000L) return null;
        for (MediaController m : all) {
            try { if (twAppToken.equals(m.getSessionToken()) && screenApp(m)) return m; } catch (Throwable ignored) { }
        }
        return null;
    }

    /**
     * 2.55.2, solo pantallas TW: manda el botón a la app de la pantalla. Devuelve su nombre, o null si no hay ninguna
     * (entonces los botones siguen como antes).
     *
     * r2 (21 dic., 2.ª foto de Phil: Apple Music sonando y los botones sin efecto, sin ningún evento en el registro): no se
     * sabe si Apple Music atiende los controles de otra app. Se prueban tres caminos, uno tras otro, y solo se pasa al
     * siguiente si en 2 s la app no cambió (estado, canción o tiempo): (1) sus controles (TransportControls), (2) la tecla
     * multimedia a su sesión (dispatchMediaButtonEvent), (3) la tecla multimedia del sistema. Cada paso queda en el registro.
     */
    String twCommand(final int which, long btMovedAt) {
        final MediaController c = twTarget(btMovedAt);
        if (c == null) return null;
        String n;
        try {
            n = String.valueOf(ctx.getPackageManager().getApplicationLabel(ctx.getPackageManager().getApplicationInfo(c.getPackageName(), 0)));
        } catch (Throwable e) { n = c.getPackageName(); }
        final String name = n;
        twAppToken = c.getSessionToken();
        twAppAt = SystemClock.elapsedRealtime();
        Tw.appSent++;
        Tw.appLast = name + " (" + c.getPackageName() + ")";
        ui.removeCallbacks(twCheck);
        twStep(c, which, name, 1);
        return name;
    }

    private Runnable twCheck = new Runnable() { public void run() { } };

    /** Foto del estado de la app para saber si el botón le llegó: estado, canción y tiempo. */
    private static long[] twSnap(MediaController c) {
        long st = -1, pos = -1, title = 0;
        try {
            PlaybackState p = c.getPlaybackState();
            if (p != null) { st = p.getState(); pos = p.getPosition(); }
        } catch (Throwable ignored) { }
        try {
            MediaMetadata m = c.getMetadata();
            String t = m != null ? m.getString(MediaMetadata.METADATA_KEY_TITLE) : null;
            title = t != null ? t.hashCode() : 0;
        } catch (Throwable ignored) { }
        return new long[]{st, title, pos};
    }

    private static boolean twChanged(long[] a, long[] b, int which) {
        if (a[0] != b[0] || a[1] != b[1]) return true;
        // «anterior» a veces solo vuelve al principio de la misma canción
        return which == -1 && a[2] >= 0 && b[2] >= 0 && b[2] + 2000 < a[2];
    }

    /**
     * r3 (21 dic., Phil con la r2: siguiente y anterior sí, pero ~3 s después; pausa no): (a) se recuerda por app y por tipo
     * de botón (saltos / play-pausa) el camino que funcionó, y la próxima vez se empieza por ese (sin la espera de 2 s);
     * (b) en los caminos 2 y 3, play/pausa manda la tecla exacta (PAUSE o PLAY, decidida al tocar) en vez de la que alterna
     * (PLAY_PAUSE): si un camino le llegó tarde y se prueba otro, la app no vuelve a sonar sola.
     */
    private String twKey(MediaController c, int which) {
        return "tw_camino_" + c.getPackageName() + (which == 0 ? "_play" : "_salto");
    }

    private void twStep(final MediaController c, final int which, final String name, final int step) {
        boolean pause = which == 0 && playing(c);
        int first = 1;
        try {
            // r4 (21 dic., capturas de Phil con la r2): si este tipo de botón no ha aprendido su camino, se usa el que aprendió
            // el otro (saltos ↔ play/pausa). Phil tocó pausa 4 veces en 3 s: cada toque volvía a empezar por el camino 1 y la
            // pausa nunca llegó al 2, que es el que le sirve a Apple Music (lo aprendió «anterior»).
            android.content.SharedPreferences sp = ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE);
            first = sp.getInt(twKey(c, which), sp.getInt(twKey(c, which == 0 ? 1 : 0), 1));
        } catch (Throwable ignored) { }
        if (first < 1 || first > 3) first = 1;
        int[] order = first == 1 ? new int[]{1, 2, 3} : first == 2 ? new int[]{2, 1, 3} : new int[]{3, 1, 2};
        twTry(c, which, pause, name, order, 0);
    }

    private void twTry(final MediaController c, final int which, final boolean pause, final String name, final int[] order, final int idx) {
        final int step = order[idx];
        final long[] before = twSnap(c);
        final String btn = which > 0 ? "siguiente" : which < 0 ? "anterior" : "play/pausa";
        String how;
        try {
            if (step == 1) {
                MediaController.TransportControls tc = c.getTransportControls();
                if (which == 1) tc.skipToNext();
                else if (which == -1) tc.skipToPrevious();
                else if (pause) tc.pause(); else tc.play();
                how = "sus controles";
            } else {
                int code = which > 0 ? android.view.KeyEvent.KEYCODE_MEDIA_NEXT : which < 0 ? android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    : pause ? android.view.KeyEvent.KEYCODE_MEDIA_PAUSE : android.view.KeyEvent.KEYCODE_MEDIA_PLAY;
                long t = SystemClock.uptimeMillis();
                android.view.KeyEvent down = new android.view.KeyEvent(t, t, android.view.KeyEvent.ACTION_DOWN, code, 0);
                android.view.KeyEvent up = new android.view.KeyEvent(t, t, android.view.KeyEvent.ACTION_UP, code, 0);
                if (step == 2) {
                    c.dispatchMediaButtonEvent(down);
                    c.dispatchMediaButtonEvent(up);
                    how = "la tecla a su sesión";
                } else {
                    android.media.AudioManager am = (android.media.AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                    am.dispatchMediaKeyEvent(down);
                    am.dispatchMediaKeyEvent(up);
                    how = "la tecla del sistema";
                }
            }
            BtBridge.log("TW: botón " + btn + " a " + name + " por " + how);
        } catch (Throwable e) {
            BtBridge.log("TW: " + name + ", error con el camino " + step + ": " + e.getClass().getSimpleName());
            if (idx + 1 < order.length) twTry(c, which, pause, name, order, idx + 1);
            return;
        }
        twCheck = new Runnable() { public void run() {
            if (twChanged(before, twSnap(c), which)) {
                BtBridge.log("TW: " + name + " respondió (camino " + step + ")");
                try { ctx.getSharedPreferences("launcher", Context.MODE_PRIVATE).edit().putInt(twKey(c, which), step).apply(); } catch (Throwable ignored) { }
                return;
            }
            if (idx + 1 < order.length) {
                BtBridge.log("TW: " + name + " no respondió en 2 s (camino " + step + ")");
                twTry(c, which, pause, name, order, idx + 1);
            } else BtBridge.log("TW: " + name + " no respondió por ningún camino");
        }};
        ui.postDelayed(twCheck, 2000);
    }

    /** Controles: 1 siguiente, -1 anterior, 0 play/pausa. Devuelve false si no hay sesión. */
    public boolean command(int which) {
        MediaController c = current;
        if (c == null) return false;
        if (zlShown || zlEmpty(c)) return false;   // 2.54 r2: Z-Link vacía: la tecla multimedia, como antes
        MediaController.TransportControls tc = c.getTransportControls();
        if (which == 1) tc.skipToNext();
        else if (which == -1) tc.skipToPrevious();
        else {
            PlaybackState st = c.getPlaybackState();
            if (st != null && st.getState() == PlaybackState.STATE_PLAYING) tc.pause(); else tc.play();
        }
        return true;
    }
}
