package com.falso.zlink;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.media.session.MediaSession;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;
import android.view.KeyEvent;

/**
 * 2.54 r2, solo para la regresión: imita a Z-Link (com.zjinnova.zlink). Abre una sesión multimedia ACTIVA y VACÍA (sin
 * estado ni canción) y, con «sonido=1», reproduce silencio por STREAM_MUSIC desde un servicio en primer plano. Anota en
 * el registro (etiqueta ZLINKFALSO) los botones que le llegan. Uso:
 *   am start -n com.falso.zlink/.Z --es sonido 1|0     am start -n com.falso.zlink/.Z --es fin 1
 */
public class Z extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent i = new Intent(this, S.class);
        i.putExtras(getIntent());
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
        finish();
    }

    public static class S extends Service {
        static MediaSession session;
        static AudioTrack track;
        static volatile boolean on;

        @Override public IBinder onBind(Intent i) { return null; }

        @Override public int onStartCommand(Intent i, int f, int id) {
            Notification.Builder nb;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                nm.createNotificationChannel(new NotificationChannel("z", "ZLINK", NotificationManager.IMPORTANCE_LOW));
                nb = new Notification.Builder(this, "z");
            } else nb = new Notification.Builder(this);
            Notification n = nb.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("ZLINK").setContentText("Conectado").build();
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, 2 /* MEDIA_PLAYBACK */); else startForeground(1, n);
            if (i != null && "1".equals(i.getStringExtra("fin"))) { stopAll(); stopSelf(); return START_NOT_STICKY; }
            if (session == null) {
                session = new MediaSession(this, "zlink");
                session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
                session.setCallback(new MediaSession.Callback() {
                    @Override public boolean onMediaButtonEvent(Intent e) {
                        KeyEvent k = e.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                        if (k != null && k.getAction() == KeyEvent.ACTION_DOWN) {
                            Log.i("ZLINKFALSO", getPackageName() + ": tecla " + k.getKeyCode());
                            // 2.55.2 r2: la app de la pantalla que sí atiende la tecla (aunque ignore los controles)
                            if (conEstado) {
                                int c = k.getKeyCode();
                                if (c == KeyEvent.KEYCODE_MEDIA_NEXT || c == KeyEvent.KEYCODE_MEDIA_PREVIOUS) cancion();
                                else if (c == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) estado(!suena);
                                else if (c == KeyEvent.KEYCODE_MEDIA_PAUSE) estado(false);
                                else if (c == KeyEvent.KEYCODE_MEDIA_PLAY) estado(true);
                            }
                        }
                        return true;
                    }
                    // 2.55.2 r2: «ignora=1» = la app no atiende los controles de otras apps (como podría hacer Apple Music)
                    @Override public void onSkipToNext() { if (ignora) { Log.i("ZLINKFALSO", getPackageName() + ": ignora siguiente"); return; }
                        Log.i("ZLINKFALSO", getPackageName() + ": control siguiente"); if (conEstado) cancion(); }
                    @Override public void onSkipToPrevious() { if (ignora) { Log.i("ZLINKFALSO", getPackageName() + ": ignora anterior"); return; }
                        Log.i("ZLINKFALSO", getPackageName() + ": control anterior"); if (conEstado) cancion(); }
                    @Override public void onPlay() { if (ignora) { Log.i("ZLINKFALSO", getPackageName() + ": ignora play"); return; }
                        Log.i("ZLINKFALSO", getPackageName() + ": control play"); if (conEstado) estado(true); }
                    @Override public void onPause() { if (ignora) { Log.i("ZLINKFALSO", getPackageName() + ": ignora pausa"); return; }
                        Log.i("ZLINKFALSO", getPackageName() + ": control pausa"); if (conEstado) estado(false); }
                });
                // 2.54.1: «estado=pausa» = una app con una canción vieja en pausa (sesión CON datos), como la que se
                // quedaba con los botones en la pantalla de Phil
                if (i != null && "pausa".equals(i.getStringExtra("estado"))) {
                    session.setPlaybackState(new android.media.session.PlaybackState.Builder()
                        .setState(android.media.session.PlaybackState.STATE_PAUSED, 0, 1f)
                        .setActions(android.media.session.PlaybackState.ACTION_PLAY_PAUSE | android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT
                            | android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS).build());
                    session.setMetadata(new android.media.MediaMetadata.Builder()
                        .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, i.hasExtra("titulo") ? i.getStringExtra("titulo") : "Cancion vieja")
                        .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, i.hasExtra("artista") ? i.getStringExtra("artista") : "App vieja").build());
                }
                // 2.55.2 (Phil): «estado=sonando» = una app de música instalada en la pantalla (como Apple Music) que suena,
                // con canción; play/pausa le cambian el estado de verdad
                if (i != null && "sonando".equals(i.getStringExtra("estado"))) {
                    conEstado = true;
                    estado(true);
                    session.setMetadata(new android.media.MediaMetadata.Builder()
                        .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, "Cancion de la pantalla")
                        .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "App de la pantalla").build());
                }
                session.setActive(true);   // sin setPlaybackState ni setMetadata: vacía, como la de Z-Link
                Log.i("ZLINKFALSO", getPackageName() + ": sesión activa");
            }
            if (i != null && i.hasExtra("ignora")) ignora = "1".equals(i.getStringExtra("ignora"));
            // r4: «estado=sonando» con la sesión ya creada = volver a sonar (sin pasar por StradaOS)
            if (conEstado && i != null && "sonando".equals(i.getStringExtra("estado"))) estado(true);
            String s = i != null ? i.getStringExtra("sonido") : null;
            if ("1".equals(s)) startSound(); else if ("0".equals(s)) stopSound();
            return START_NOT_STICKY;
        }

        private void startSound() {
            if (on) return;
            on = true;
            new Thread(new Runnable() { public void run() {
                try {
                    int min = AudioTrack.getMinBufferSize(44100, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
                    track = new AudioTrack(AudioManager.STREAM_MUSIC, 44100, AudioFormat.CHANNEL_OUT_MONO,
                            AudioFormat.ENCODING_PCM_16BIT, Math.max(min, 8820), AudioTrack.MODE_STREAM);
                    track.play();
                    Log.i("ZLINKFALSO", "sonido: " + track.getPlayState());
                    short[] z = new short[2205];
                    while (on) track.write(z, 0, z.length);
                    track.stop(); track.release(); track = null;
                } catch (Throwable e) { Log.i("ZLINKFALSO", "sonido falló: " + e); on = false; }
            }}, "zlink-sonido").start();
        }

        private void stopSound() { on = false; }

        static boolean conEstado, ignora, suena;
        static int numero = 1;

        /** Otra canción (siguiente o anterior). */
        static void cancion() {
            if (session == null) return;
            numero++;
            session.setMetadata(new android.media.MediaMetadata.Builder()
                .putString(android.media.MediaMetadata.METADATA_KEY_TITLE, "Cancion de la pantalla " + numero)
                .putString(android.media.MediaMetadata.METADATA_KEY_ARTIST, "App de la pantalla").build());
        }

        static void estado(boolean on) {
            if (session == null) return;
            suena = on;
            boolean suena = on;
            session.setPlaybackState(new android.media.session.PlaybackState.Builder()
                .setState(suena ? android.media.session.PlaybackState.STATE_PLAYING : android.media.session.PlaybackState.STATE_PAUSED, 0, 1f)
                .setActions(android.media.session.PlaybackState.ACTION_PLAY_PAUSE | android.media.session.PlaybackState.ACTION_PLAY
                    | android.media.session.PlaybackState.ACTION_PAUSE | android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT
                    | android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS).build());
        }

        private void stopAll() {
            stopSound();
            if (session != null) { session.setActive(false); session.release(); session = null; }
            conEstado = false; ignora = false;
            Log.i("ZLINKFALSO", "fin");
        }
    }
}
