package com.stradaos.launcher;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/**
 * 2.49 (#129, Critical-Signal en Reddit): los pitidos de los avisos (límite de la vía, alertas, velocidad, ruta).
 *
 * Antes sonaban con ToneGenerator en el canal de notificaciones, sin pedir el audio: en muchas pantallas ese canal está
 * mudo o no sale por los parlantes (Critical-Signal no los oía) y en las FYT, al sonar, el equipo cambia su salida de audio
 * y la radio se queda callada hasta volver a abrirla (#129). Ahora, de fábrica, suenan como la voz de la navegación: se
 * pide el audio un momento («baja el volumen y luego sigue»), se espera un poco para que el equipo cambie de canal, suena
 * el pitido en el canal de la música (Android 5+: como guía de navegación) y se devuelve el audio, así la radio o la
 * música vuelven solas. En Ajustes → Mapa y clima → «Cómo suenan los pitidos» se puede volver a lo de antes.
 */
final class Beep {
    private Beep() { }

    static final int ONE = 0, TWO = 1, UP = 2;
    private static final int RATE = 22050;
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static AudioManager am;
    private static boolean focused;
    private static AudioTrack playing;

    private static final AudioManager.OnAudioFocusChangeListener FOCUS = new AudioManager.OnAudioFocusChangeListener() {
        public void onAudioFocusChange(int f) { }
    };
    private static final Runnable DONE = new Runnable() { public void run() { finish(); } };

    /** Un pitido: ONE (uno), TWO (doble) o UP (dos tonos subiendo), de unos ms milisegundos. */
    static void play(Context c, int kind, int ms) {
        if (c == null) return;
        int route = 0;
        try { route = c.getSharedPreferences("launcher", 0).getInt("beep_route", 0); } catch (Throwable ignored) { }
        // 2.58 (#129): solo pantallas FYT con la radio, el Bluetooth o el AUX sonando: al terminar se les devuelve el sonido
        boolean fyt = FytSound.hold(1400 + ms, null);
        if (route == 1) { old(kind, ms); return; }
        try {
            if (am == null) am = (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
            UI.removeCallbacks(DONE);
            stopTrack();
            if (!focused && !fyt) {
                int r = am.requestAudioFocus(FOCUS, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK);
                focused = r == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            }
            short[] pcm = tone(kind, ms, fyt ? 500 : 260);   // 260 ms de silencio antes: el equipo cambia de canal sin cortar el pitido
            AudioTrack t = Build.VERSION.SDK_INT >= 21 ? BeepModern.track(pcm.length * 2)
                : new AudioTrack(AudioManager.STREAM_MUSIC, RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT,
                    pcm.length * 2, AudioTrack.MODE_STATIC);
            t.write(pcm, 0, pcm.length);
            t.play();
            playing = t;
            UI.postDelayed(DONE, pcm.length * 1000L / RATE + 250);
        } catch (Throwable e) {
            finish();
            old(kind, ms);   // si algo falla, como antes
        }
    }

    private static void stopTrack() {
        AudioTrack t = playing;
        playing = null;
        if (t != null) { try { t.stop(); } catch (Throwable ignored) { } try { t.release(); } catch (Throwable ignored) { } }
    }

    @SuppressWarnings("deprecation")
    private static void finish() {
        stopTrack();
        if (focused && am != null) { try { am.abandonAudioFocus(FOCUS); } catch (Throwable ignored) { } }
        focused = false;
    }

    /** Lo de antes (hasta 2.48): ToneGenerator en el canal de notificaciones. */
    private static void old(int kind, int ms) {
        try {
            final ToneGenerator tg = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80);
            tg.startTone(kind == TWO ? ToneGenerator.TONE_PROP_BEEP2 : kind == UP ? ToneGenerator.TONE_PROP_ACK : ToneGenerator.TONE_PROP_BEEP, ms);
            UI.postDelayed(new Runnable() { public void run() { try { tg.release(); } catch (Throwable ignored) { } } }, ms + 160);
        } catch (Throwable ignored) { }
    }

    static short[] tone(int kind, int ms, int leadMs) {
        ms = Math.max(120, Math.min(600, ms));
        int lead = RATE * leadMs / 1000, n = RATE * ms / 1000, tail = RATE * 60 / 1000;
        short[] out = new short[lead + n + tail];
        int half = n / 2, gap = RATE * 50 / 1000;
        for (int i = 0; i < n; i++) {
            double f; int start, len;
            if (kind == ONE) { f = 880; start = 0; len = n; }
            else if (i < half) { f = kind == UP ? 660 : 880; start = 0; len = kind == TWO ? half - gap : half; }
            else { f = kind == UP ? 990 : 880; start = half; len = n - half; }
            int k = i - start;
            if (k < 0 || k >= len) continue;
            int fade = RATE * 6 / 1000;
            double env = Math.min(1.0, Math.min(k, len - 1 - k) / (double) fade);
            out[lead + i] = (short) (Math.sin(2 * Math.PI * f * k / RATE) * env * 0.55 * Short.MAX_VALUE);
        }
        return out;
    }
}
