package com.stradaos.launcher;

import android.media.MediaCodec;
import android.media.MediaFormat;
import android.view.Surface;

import java.nio.ByteBuffer;

/**
 * Decodificador H.264 del video que manda StradaOS Link. Usa el decodificador de la pantalla (MediaCodec existe desde
 * Android 4.1) y dibuja directo en la superficie del panel, sin copias. Las entradas llegan desde el hilo de la red y
 * las salidas se sacan en un hilo propio, así un cuadro nunca espera al siguiente.
 */
final class LinkDecoder {

    interface Events {
        /** El decodificador perdió cuadros o se reinició: hace falta un cuadro clave. */
        void needKeyframe();
        /** Primer cuadro dibujado (para quitar el «Conectando…» del panel). */
        void firstFrame();
        /** r5: el decodificador no se pudo vaciar: hay que cerrarlo y abrir uno nuevo. */
        void restart();
        /**
         * r8: el decodificador no alcanza con el ritmo actual (se le acumulan cuadros o no tiene dónde recibirlos):
         * LinkServer le pide al celular menos cuadros por segundo y, al llegar al mínimo, un video más pequeño.
         */
        void behind(int w, int h, String why);
        /** r8: 20 s sin atraso: si se había bajado el ritmo (por un atasco pasajero), se puede volver a subir uno. */
        void healthy();
    }

    final int width, height;
    private final MediaCodec codec;
    private final Events events;
    private ByteBuffer[] inputs;
    private volatile boolean running = true;
    private boolean waitKey = true;
    private boolean shown;
    private final Thread out;
    long frames, dropped;
    /**
     * r5: vuelve el delimitador (AUD, 00 00 00 01 09 F0) al final de cada cuadro, siempre encendido. En la r3 con y sin
     * dio parecido, pero en la r4 sin él el Picanto volvió a 79-133 ms con la pantalla quieta. No le hace daño a nadie.
     */
    private static final byte[] AUD = {0, 0, 0, 1, 9, (byte) 0xF0};
    /** r5: SPS + PPS para volver a dárselos al decodificador después de vaciarlo. */
    private final byte[] config;
    private volatile boolean needConfig;
    // r5: cuadros por segundo que llegan (diagnóstico de StradaOS Prueba)
    private long fpsFrom;
    private int fpsCount;
    private volatile int fps = -1;
    // r5: vaciados por atraso. r8: solo de emergencia (más de 0,6 s de atraso); lo normal es bajar el ritmo
    private long lastCatchUp;
    volatile int catchUpCount;
    private volatile int gen;
    private volatile boolean dead;
    // r8: cuadros que entraron al decodificador y cuadros que salieron (dibujados o saltados): la diferencia es la cola
    private volatile long queued, outs;
    private long lastCheck, behindSince, healthySince;
    private final long[] fullAt = new long[3];
    private int fullIdx;
    /** 2.44 r2: el SPS se ajustó para mostrar cada cuadro sin guardarlo (ver Sps). */
    final boolean spsFixed;
    // demora del decodificador: cuándo entró cada cuadro (cola en orden de entrada) y promedio de lo que tarda en salir
    private final long[] inPts = new long[64], inAt = new long[64];
    private int inHead, inCount, misses;
    private boolean orderMode, missLogged;
    private volatile float delayAvg = -1;

    /** Lanza una excepción si el decodificador no acepta este tamaño (el celular baja la resolución y vuelve a probar). */
    LinkDecoder(Surface surface, int w, int h, byte[] csd, Events ev) throws Exception {
        width = w; height = h; events = ev;
        byte[][] sp = Link.splitCsd(csd);
        byte[] fixed = sp[0] != null ? Sps.lowLatency(sp[0]) : null;
        MediaCodec c = null;
        Exception last = null;
        boolean usedFix = false;
        StringBuilder errs = new StringBuilder();
        // r2b: escalera de intentos. Algunas pantallas (una tablet Huawei con Android 12) no abrían el decodificador en
        // la r2: primero SPS ajustado con las claves de baja demora, luego sin las claves, y al final todo como en la r1.
        int[][] ladder = fixed != null ? new int[][]{{1, 1}, {1, 0}, {0, 1}, {0, 0}} : new int[][]{{0, 1}, {0, 0}};
        for (int[] at : ladder) {
            if (c != null) break;
            boolean useFix = at[0] == 1, keys = at[1] == 1;
            byte[] s0 = useFix ? fixed : sp[0];
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
            if (s0 != null) f.setByteBuffer("csd-0", ByteBuffer.wrap(s0));
            if (sp[1] != null) f.setByteBuffer("csd-1", ByteBuffer.wrap(sp[1]));
            // un cuadro clave de 720p puede pasar del búfer que algunas pantallas dan por defecto
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, Math.max(256 * 1024, w * h));
            if (keys) {
                // pantallas nuevas: modo de baja demora y prioridad de tiempo real
                if (android.os.Build.VERSION.SDK_INT >= 30) f.setInteger("low-latency", 1);
                if (android.os.Build.VERSION.SDK_INT >= 23) f.setInteger("priority", 0);
            }
            MediaCodec m = null;
            try {
                m = MediaCodec.createDecoderByType("video/avc");
                m.configure(f, surface, null, 0);
                m.setVideoScalingMode(MediaCodec.VIDEO_SCALING_MODE_SCALE_TO_FIT);
                m.start();
                c = m;
                usedFix = useFix;
                if (errs.length() > 0) Guard.log("Link: decodificador abierto con SPS " + (useFix ? "ajustado" : "original")
                        + (keys ? "" : ", sin claves de baja demora") + " (antes: " + errs + ")");
            } catch (Exception e) {
                last = e;
                errs.append(errs.length() > 0 ? " | " : "").append(useFix ? "SPS aj." : "SPS orig.").append(keys ? "+claves" : "")
                        .append(": ").append(e.getClass().getSimpleName()).append(e.getMessage() != null ? " " + e.getMessage() : "");
                if (m != null) try { m.release(); } catch (Throwable ignored) { }
            }
        }
        if (c == null) {
            Exception e = new Exception(errs.toString(), last);
            throw e;
        }
        spsFixed = usedFix;
        byte[] s0 = usedFix ? fixed : sp[0];
        if (s0 != null && sp[1] != null) {
            config = new byte[s0.length + sp[1].length];
            System.arraycopy(s0, 0, config, 0, s0.length);
            System.arraycopy(sp[1], 0, config, s0.length, sp[1].length);
        } else config = null;
        codec = c;
        inputs = c.getInputBuffers();
        out = new Thread(new Runnable() { public void run() { drain(); } }, "StradaLinkOut");
        out.start();
    }

    /** Un cuadro desde la red. Si el decodificador está lleno se descarta y se espera el próximo cuadro clave. */
    /**
     * 2.47.2: feed (hilo de la sesión) y release (pantalla, al cerrar el panel) no pueden ir a la vez: si no, un cuadro
     * podía escribirse en el búfer de un decodificador recién liberado y la app se cerraba (visto en Android 4.1).
     */
    private final Object feedLock = new Object();

    void feed(byte[] d, int off, int len, long ptsUs, boolean key) {
        synchronized (feedLock) { feed0(d, off, len, ptsUs, key); }
    }

    private void feed0(byte[] d, int off, int len, long ptsUs, boolean key) {
        if (!running || dead) return;
        countFps();
        if (!waitKey && check()) return;
        if (waitKey && !key) { dropped++; return; }
        if (needConfig) {
            if (!key) { dropped++; return; }
            if (!queueConfig()) return;
        }
        if (key && spsFixed && hasSps(d, off, len)) {           // SPS repetido dentro del cuadro clave: también se ajusta
            byte[] f = Sps.fixAnnexB(d, off, len);
            if (f != null) { d = f; off = 0; len = f.length; }
        }
        try {
            // r8: si el decodificador no tiene dónde recibir, se espera un poco antes de botar el cuadro: hasta 400 ms un
            // cuadro clave (si se bota, se pide otro, y con un decodificador lento se botaba también ese: la imagen no
            // aparecía nunca; visto en el emulador de Android 10) y hasta 120 ms los demás. Esperar ya es señal de atraso.
            int i = codec.dequeueInputBuffer(40000);
            if (i < 0) {
                inputFull();
                for (int t = key ? 9 : 2; i < 0 && t > 0 && running && !dead; t--) i = codec.dequeueInputBuffer(40000);
            }
            if (i < 0) {
                dropped++;
                waitKey = true;
                events.needKeyframe();
                return;
            }
            ByteBuffer b = inputs[i];
            b.clear();
            if (len > b.capacity()) {          // cuadro más grande que el búfer: se descarta (pasa muy rara vez)
                codec.queueInputBuffer(i, 0, 0, ptsUs, 0);
                dropped++;
                waitKey = true;
                events.needKeyframe();
                return;
            }
            b.put(d, off, len);
            int n = len;
            if (len + AUD.length <= b.capacity()) { b.put(AUD); n += AUD.length; }
            synchronized (inPts) {
                if (inCount == inPts.length) { inHead = (inHead + 1) % inPts.length; inCount--; }
                int t = (inHead + inCount) % inPts.length;
                inPts[t] = ptsUs; inAt[t] = android.os.SystemClock.uptimeMillis(); inCount++;
            }
            codec.queueInputBuffer(i, 0, n, ptsUs, 0);
            queued++;
            waitKey = false;
            frames++;
        } catch (IllegalStateException e) {
            Guard.log("Link: decodificador " + e);
            waitKey = true;
            events.needKeyframe();
        }
    }

    private void drain() {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        while (running) {
            try {
                int g = gen;
                int o = codec.dequeueOutputBuffer(info, 20000);
                if (o >= 0) {
                    // r5: si ya hay otro cuadro listo detrás, este se suelta sin dibujar: siempre se ve el más nuevo
                    long pts = info.presentationTimeUs;
                    int nx;
                    while ((nx = codec.dequeueOutputBuffer(info, 0)) >= 0 && g == gen) {
                        codec.releaseOutputBuffer(o, false);
                        outs++;
                        measure(pts);
                        o = nx;
                        pts = info.presentationTimeUs;
                    }
                    if (g != gen) continue;           // se vació mientras tanto: esos números ya no valen
                    codec.releaseOutputBuffer(o, true);
                    outs++;
                    measure(pts);
                    if (!shown) { shown = true; events.firstFrame(); }
                }
                // INFO_OUTPUT_BUFFERS_CHANGED / INFO_OUTPUT_FORMAT_CHANGED / INFO_TRY_AGAIN_LATER: nada que hacer
            } catch (Throwable t) {
                if (running) { Guard.log("Link: salida " + t); try { Thread.sleep(30); } catch (InterruptedException e) { return; } }
            }
        }
    }

    /**
     * r9: antes se buscaba el pts exacto, pero el decodificador del Picanto (Android 4.2) devuelve casi siempre un pts
     * distinto al que entró con el ritmo fijo de Link 1.0.5 (fotos de la r8), así que «dec» salía «…» casi siempre. Ahora: los cuadros salen en el mismo
     * orden en que entran (sin cuadros B), así que se toma el más viejo de la cola que esté a menos de 8 ms del pts de
     * salida (los más viejos que él no salieron: se olvidan). Si 30 seguidos no coinciden, se cuenta solo por orden.
     */
    private void measure(long pts) {
        long now = android.os.SystemClock.uptimeMillis(), at = -1;
        synchronized (inPts) {
            if (!orderMode) {
                while (inCount > 0 && inPts[inHead] < pts - 8000) { inHead = (inHead + 1) % inPts.length; inCount--; }
                if (inCount > 0 && Math.abs(inPts[inHead] - pts) <= 8000) misses = 0;
                else if (++misses >= 30) {
                    orderMode = true;
                    Guard.log("Link: el pts de salida no coincide con el de entrada, la demora se mide por orden");
                } else if (!missLogged && inCount > 0) {
                    missLogged = true;
                    Guard.log("Link: pts distinto a la salida (entró " + inPts[inHead] + ", salió " + pts + ")");
                }
            }
            // por orden: los que el decodificador botó por dentro no se cuentan (la cola no puede ser más larga que lo que
            // de verdad está adentro), así la demora no crece sola
            if (orderMode) while (inCount > pending() + 1) { inHead = (inHead + 1) % inPts.length; inCount--; }
            if (inCount > 0 && (orderMode || Math.abs(inPts[inHead] - pts) <= 8000)) {
                at = inAt[inHead];
                inHead = (inHead + 1) % inPts.length; inCount--;
            }
        }
        if (at < 0) return;
        float d = now - at;
        delayAvg = delayAvg < 0 ? d : delayAvg * 0.85f + d * 0.15f;
    }

    private void countFps() {
        long now = android.os.SystemClock.uptimeMillis();
        if (fpsFrom == 0) fpsFrom = now;
        fpsCount++;
        if (now - fpsFrom >= 1000) {
            fps = Math.round(fpsCount * 1000f / (now - fpsFrom));
            fpsCount = 0;
            fpsFrom = now;
        }
    }

    /** Cuadros por segundo que llegan del celular, o -1 si aún no se sabe. */
    int fps() { return fps; }

    /** Cuadros dentro del decodificador (entraron y aún no salen). Lo normal en el Picanto: 1-3. */
    int pending() { return (int) Math.max(0, queued - outs); }

    /**
     * r8: ¿el decodificador alcanza? La causa de fondo de los retrasos de la r1-r7 era que el celular mandaba un ritmo
     * disparejo (hasta 48 cuadros por segundo moviéndose y 12-22 con la pantalla quieta): ahora StradaOS Link manda un
     * ritmo fijo, y si esta pantalla no alcanza con él, se le pide uno menor (30 → 24 → 20 → 15) en vez de vaciar.
     * Atrasado = 6 o más cuadros en cola, o más de 220 ms de demora, durante 2 s seguidos (una ráfaga del Wi-Fi no
     * cuenta). Emergencia (vaciar): 20 cuadros en cola o más de 0,6 s. Devuelve true si se vació (el cuadro se descarta).
     */
    private boolean check() {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastCheck < 250) return false;
        lastCheck = now;
        int p = pending();
        int d = delayAvg < 0 ? -1 : Math.round(delayAvg);
        if ((p >= 20 || d > 600) && now - lastCatchUp > 3000) {
            events.behind(width, height, "atraso de " + (d >= 0 ? d + " ms" : p + " cuadros"));
            catchUp(now, p, d);
            return true;
        }
        if (p < 6 && (d < 0 || d <= 220)) {
            behindSince = 0;
            // r9: si la demora no se pudo medir, vale solo la cola (antes el ritmo nunca volvía a subir)
            if (p <= 2 && d < 120) {
                if (healthySince == 0) healthySince = now;
                else if (now - healthySince >= 20000) { healthySince = 0; events.healthy(); }
            } else healthySince = 0;
            return false;
        }
        healthySince = 0;
        if (behindSince == 0) behindSince = now;
        else if (now - behindSince >= 2000) {
            behindSince = 0;
            events.behind(width, height, "cola de " + p + " cuadros, " + d + " ms");
        }
        return false;
    }

    /** r8: el decodificador no tenía dónde recibir el cuadro: tres veces en 2 s = no alcanza con este ritmo. */
    private void inputFull() {
        long now = android.os.SystemClock.uptimeMillis();
        long first = fullAt[fullIdx];
        fullAt[fullIdx] = now;
        fullIdx = (fullIdx + 1) % fullAt.length;
        if (first > 0 && now - first < 2000) {
            java.util.Arrays.fill(fullAt, 0);
            events.behind(width, height, "decodificador lleno");
        }
    }

    /** Emergencia: tira lo atrasado (flush), espera un cuadro clave y vuelve a ver la imagen al día. */
    private void catchUp(long now, int p, int d) {
        lastCatchUp = now;
        catchUpCount++;
        Guard.log("Link: el decodificador se atrasó (" + p + " cuadros, " + d + " ms), se vacía (" + catchUpCount + ")");
        gen++;
        try {
            codec.flush();
        } catch (Throwable t) {
            Guard.log("Link: flush " + t);
            dead = true;
            events.restart();
            return;
        }
        synchronized (inPts) { inHead = inCount = 0; misses = 0; }
        delayAvg = -1;
        queued = outs = 0;
        behindSince = 0;
        waitKey = true;
        needConfig = config != null;
        dropped++;
        events.needKeyframe();
    }

    /** Después de vaciarlo, el decodificador vuelve a recibir el SPS y el PPS antes del cuadro clave. */
    private boolean queueConfig() {
        try {
            int i = codec.dequeueInputBuffer(40000);
            if (i < 0) { events.needKeyframe(); return false; }
            ByteBuffer b = inputs[i];
            b.clear();
            b.put(config);
            codec.queueInputBuffer(i, 0, config.length, 0, MediaCodec.BUFFER_FLAG_CODEC_CONFIG);
            needConfig = false;
            return true;
        } catch (Throwable t) {
            Guard.log("Link: config " + t);
            dead = true;
            events.restart();
            return false;
        }
    }

    /** Lo que tarda un cuadro desde que llega hasta que se dibuja (promedio, ms), o -1 si aún no se sabe. */
    int delayMs() { return delayAvg < 0 ? -1 : Math.round(delayAvg); }

    private static boolean hasSps(byte[] d, int off, int len) {
        int end = Math.min(off + len, off + 256);
        for (int i = off; i + 3 < end; i++) if (d[i] == 0 && d[i + 1] == 0 && d[i + 2] == 1 && (d[i + 3] & 0x1F) == 7) return true;
        return false;
    }

    void release() {
        if (!running) return;
        running = false;
        try { out.join(300); } catch (InterruptedException ignored) { }
        synchronized (feedLock) {   // espera a que termine el cuadro que se está escribiendo (máx. ~0,4 s)
            try { codec.stop(); } catch (Throwable ignored) { }
            try { codec.release(); } catch (Throwable ignored) { }
        }
    }
}
