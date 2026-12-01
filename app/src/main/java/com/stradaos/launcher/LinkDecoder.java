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

    /** Lanza una excepción si el decodificador no acepta este tamaño (el celular baja la resolución y vuelve a probar). */
    LinkDecoder(Surface surface, int w, int h, byte[] csd, Events ev) throws Exception {
        width = w; height = h; events = ev;
        byte[][] sp = Link.splitCsd(csd);
        MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
        if (sp[0] != null) f.setByteBuffer("csd-0", ByteBuffer.wrap(sp[0]));
        if (sp[1] != null) f.setByteBuffer("csd-1", ByteBuffer.wrap(sp[1]));
        // un cuadro clave de 720p puede pasar del búfer que algunas pantallas dan por defecto
        f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, Math.max(256 * 1024, w * h));
        MediaCodec c = MediaCodec.createDecoderByType("video/avc");
        try {
            c.configure(f, surface, null, 0);
            c.setVideoScalingMode(MediaCodec.VIDEO_SCALING_MODE_SCALE_TO_FIT);
            c.start();
        } catch (Exception e) {
            try { c.release(); } catch (Throwable ignored) { }
            throw e;
        }
        codec = c;
        inputs = c.getInputBuffers();
        out = new Thread(new Runnable() { public void run() { drain(); } }, "StradaLinkOut");
        out.start();
    }

    /** Un cuadro desde la red. Si el decodificador está lleno se descarta y se espera el próximo cuadro clave. */
    void feed(byte[] d, int off, int len, long ptsUs, boolean key) {
        if (!running) return;
        if (waitKey && !key) { dropped++; return; }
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
            codec.queueInputBuffer(i, 0, len, ptsUs, 0);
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
                    if (!shown) { shown = true; events.firstFrame(); }
                }
                // INFO_OUTPUT_BUFFERS_CHANGED / INFO_OUTPUT_FORMAT_CHANGED / INFO_TRY_AGAIN_LATER: nada que hacer
            } catch (Throwable t) {
                if (running) { Guard.log("Link: salida " + t); try { Thread.sleep(30); } catch (InterruptedException e) { return; } }
            }
        }
    }

    void release() {
        if (!running) return;
        running = false;
        try { out.join(300); } catch (InterruptedException ignored) { }
        try { codec.stop(); } catch (Throwable ignored) { }
        try { codec.release(); } catch (Throwable ignored) { }
    }
}
