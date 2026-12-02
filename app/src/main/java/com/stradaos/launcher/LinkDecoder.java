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
     * r3: marca el final de cada cuadro con un delimitador (AUD, 00 00 00 01 09 F0). Algunos decodificadores (el MediaTek
     * del Picanto: «dec» de 55 a 174 ms, más alto cuanto más quieta la pantalla) solo sueltan un cuadro cuando ven el
     * comienzo del siguiente. Ajuste de StradaOS Prueba «Empujar cada cuadro» (link_push).
     */
    static volatile boolean push = true;
    private static final byte[] AUD = {0, 0, 0, 1, 9, (byte) 0xF0};
    /** 2.44 r2: el SPS se ajustó para mostrar cada cuadro sin guardarlo (ver Sps). */
    final boolean spsFixed;
    // demora del decodificador: cuándo entró cada cuadro (por su pts) y promedio de lo que tarda en salir
    private final long[] inPts = new long[64], inAt = new long[64];
    private int inIdx;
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
        codec = c;
        inputs = c.getInputBuffers();
        out = new Thread(new Runnable() { public void run() { drain(); } }, "StradaLinkOut");
        out.start();
    }

    /** Un cuadro desde la red. Si el decodificador está lleno se descarta y se espera el próximo cuadro clave. */
    void feed(byte[] d, int off, int len, long ptsUs, boolean key) {
        if (!running) return;
        if (waitKey && !key) { dropped++; return; }
        if (key && spsFixed && hasSps(d, off, len)) {           // SPS repetido dentro del cuadro clave: también se ajusta
            byte[] f = Sps.fixAnnexB(d, off, len);
            if (f != null) { d = f; off = 0; len = f.length; }
        }
        try {
            int i = codec.dequeueInputBuffer(40000);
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
            if (push && len + AUD.length <= b.capacity()) { b.put(AUD); n += AUD.length; }
            synchronized (inPts) { inPts[inIdx] = ptsUs; inAt[inIdx] = android.os.SystemClock.uptimeMillis(); inIdx = (inIdx + 1) % inPts.length; }
            codec.queueInputBuffer(i, 0, n, ptsUs, 0);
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
                int o = codec.dequeueOutputBuffer(info, 20000);
                if (o >= 0) {
                    codec.releaseOutputBuffer(o, true);
                    measure(info.presentationTimeUs);
                    if (!shown) { shown = true; events.firstFrame(); }
                }
                // INFO_OUTPUT_BUFFERS_CHANGED / INFO_OUTPUT_FORMAT_CHANGED / INFO_TRY_AGAIN_LATER: nada que hacer
            } catch (Throwable t) {
                if (running) { Guard.log("Link: salida " + t); try { Thread.sleep(30); } catch (InterruptedException e) { return; } }
            }
        }
    }

    private void measure(long pts) {
        long now = android.os.SystemClock.uptimeMillis(), at = -1;
        synchronized (inPts) {
            for (int i = 0; i < inPts.length; i++) if (inPts[i] == pts && inAt[i] > 0) { at = inAt[i]; inAt[i] = 0; break; }
        }
        if (at < 0) return;
        float d = now - at;
        delayAvg = delayAvg < 0 ? d : delayAvg * 0.85f + d * 0.15f;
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
        try { codec.stop(); } catch (Throwable ignored) { }
        try { codec.release(); } catch (Throwable ignored) { }
    }
}
