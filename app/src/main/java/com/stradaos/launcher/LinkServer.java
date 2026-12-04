package com.stradaos.launcher;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Surface;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.OutputStream;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.SecureRandom;

/**
 * Receptor de StradaOS Link en la pantalla: avisa por la red local que está aquí, espera la conexión del celular,
 * comprueba que sea la app oficial y pasa el video al decodificador mientras el panel del celular está a la vista.
 * Solo corre con «Pantalla del celular» encendida (Ajustes → Conexión). Una sola sesión a la vez.
 */
final class LinkServer {

    interface Listener {
        /** Cambió el estado (conectado, desconectado, tamaño del video, demora). Siempre en el hilo principal. */
        void onLinkChanged();
        /** Un celular se acaba de conectar (para abrir el panel). */
        void onLinkConnected();
    }

    static final int OFF = 0, WAITING = 1, CONNECTED = 2;

    private static LinkServer inst;

    static LinkServer get() { return inst; }

    private final Context app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Listener listener;
    private final boolean allowTest;
    private volatile boolean running;
    private DatagramSocket udp;
    private ServerSocket server;
    private Socket sock;
    private OutputStream out;
    private WifiManager.MulticastLock mlock;
    private String name = "StradaOS";
    private final String id = Long.toHexString(new SecureRandom().nextLong());

    // estado (se lee desde el hilo principal)
    volatile int state = OFF;
    volatile String device = "";
    volatile int videoW, videoH;
    volatile int rttMs = -1;
    volatile boolean showing;
    volatile String error;
    /** r2b: último error al abrir el decodificador (StradaOS Prueba lo muestra en el panel). */
    volatile String decError;
    /** Ya se dibujó al menos un cuadro en el panel. */
    volatile boolean live;
    /** 2.45: el celular sabe recibir toques (StradaOS Link 1.1+ anunció CAP_TOUCH). */
    volatile boolean touchCapable;
    /** 2.45: estado del control táctil que manda el celular (Link.CTRL_*; -1 = aún no lo dijo). */
    volatile int control = -1;
    /** 2.45 r2: el celular sabe girar a horizontal (Link 1.1+) y su estado (Link.ORIENT_*; -1 = aún no lo dijo). */
    volatile boolean rotateCapable;
    volatile int orient = -1;
    /** 2.45: toques y botones que se mandaron en esta conexión (diagnóstico de StradaOS Prueba y regresión). */
    volatile int touchesSent;

    // 2.45: un solo hilo para los toques (llegan hasta 60 por segundo: un hilo por mensaje sería demasiado)
    private HandlerThread ctlThread;
    private Handler ctl;
    private final Object tlock = new Object();
    private byte[] pendingMove;

    // video
    private final Object lock = new Object();
    private Surface surface;
    private int surfW, surfH;
    private LinkDecoder dec;
    private byte[] csd;
    private int cfgW, cfgH;
    private long lastKeyAsk;
    /**
     * r8: cuadros por segundo que se le piden al celular (Link 1.0.5+ los manda a ritmo fijo). Vive en la sesión y no en
     * el decodificador, que se vuelve a abrir al girar el celular o al esconder el panel.
     */
    private static final int[] RATES = {30, 24, 20, 15};
    private volatile int rateIdx;
    private long lastSlower, lastFaster;
    private boolean rateLocked;          // subir el ritmo la volvió a atrasar: se queda así hasta desconectar

    private LinkServer(Context c, Listener l, boolean allowTest) {
        app = c.getApplicationContext();
        listener = l;
        this.allowTest = allowTest;
    }

    static void start(Context c, String screenName, Listener l, boolean allowTest) {
        if (inst != null) { inst.name = screenName; return; }
        inst = new LinkServer(c, l, allowTest);
        inst.name = screenName;
        inst.begin();
    }

    static void stop() {
        LinkServer s = inst;
        inst = null;
        if (s != null) s.end();
    }

    void setName(String n) { name = n; }

    private void begin() {
        running = true;
        state = WAITING;
        try {
            WifiManager wm = (WifiManager) app.getSystemService(Context.WIFI_SERVICE);
            if (wm != null) { mlock = wm.createMulticastLock("StradaOS Link"); mlock.setReferenceCounted(false); mlock.acquire(); }
        } catch (Throwable ignored) { }
        thread("StradaLinkUdp", new Runnable() { public void run() { udpLoop(); } });
        thread("StradaLinkBeacon", new Runnable() { public void run() { beaconLoop(); } });
        thread("StradaLinkTcp", new Runnable() { public void run() { acceptLoop(); } });
        changed();
    }

    private void end() {
        running = false;
        state = OFF;
        try { if (udp != null) udp.close(); } catch (Throwable ignored) { }
        try { if (server != null) server.close(); } catch (Throwable ignored) { }
        closeSession(true);
        try { if (mlock != null) mlock.release(); } catch (Throwable ignored) { }
        synchronized (tlock) { if (ctlThread != null) { ctlThread.quit(); ctlThread = null; ctl = null; } }
        synchronized (lock) { if (dec != null) { dec.release(); dec = null; live = false; } }
    }

    private static void thread(String n, Runnable r) {
        // pila de 256 KB: como el hilo del escáner, para no depender de la pila chica de algunos Android 4.2
        Thread t = new Thread(null, r, n, 256 * 1024);
        t.setDaemon(true);
        t.start();
    }

    // ───────────── descubrimiento ─────────────

    private byte[] hereMsg() {
        try { return (Link.MAGIC + "\n" + Link.VERSION + "\nHERE\n" + Link.TCP_PORT + "\n" + name + "\n" + id).getBytes("UTF-8"); }
        catch (Exception e) { return new byte[0]; }
    }

    private void udpLoop() {
        for (int tries = 0; running && tries < 30; tries++) {
            try {
                DatagramSocket s = new DatagramSocket(null);
                s.setReuseAddress(true);
                s.setBroadcast(true);
                s.bind(new InetSocketAddress(Link.UDP_PORT));
                udp = s;
                byte[] buf = new byte[512];
                while (running) {
                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    s.receive(p);
                    String m = new String(p.getData(), 0, p.getLength(), "UTF-8");
                    if (m.startsWith(Link.MAGIC + "\n") && m.contains("\nPROBE")) {
                        byte[] r = hereMsg();
                        s.send(new DatagramPacket(r, r.length, p.getAddress(), p.getPort()));
                    }
                }
                return;
            } catch (Throwable t) {
                if (!running) return;
                Guard.log("Link: UDP " + t);
                SystemClock.sleep(3000);
            }
        }
    }

    /** Cada 2 s, mientras nadie está conectado: «aquí estoy» por difusión (el celular lo ve sin preguntar). */
    private void beaconLoop() {
        while (running) {
            if (state == WAITING && udp != null) {
                byte[] r = hereMsg();
                // la lista de redes cambia (Wi-Fi que se conecta): se vuelve a leer en cada aviso
                java.util.List<InetAddress> to = Link.broadcasts();
                for (InetAddress a : to) {
                    try { udp.send(new DatagramPacket(r, r.length, a, Link.UDP_PORT)); } catch (Throwable ignored) { }
                }
            }
            SystemClock.sleep(2000);
        }
    }

    // ───────────── sesión ─────────────

    private void acceptLoop() {
        for (int tries = 0; running && tries < 30; tries++) {
            try {
                ServerSocket ss = new ServerSocket();
                ss.setReuseAddress(true);
                ss.bind(new InetSocketAddress(Link.TCP_PORT));
                server = ss;
                while (running) {
                    Socket c = ss.accept();
                    if (sock != null) {                     // ya hay un celular: se rechaza con motivo
                        try {
                            Link.write(c.getOutputStream(), Link.REJECT, new byte[]{Link.R_BUSY});
                        } catch (Throwable ignored) { }
                        try { c.close(); } catch (Throwable ignored) { }
                        continue;
                    }
                    session(c);
                }
                return;
            } catch (Throwable t) {
                if (!running) return;
                Guard.log("Link: TCP " + t);
                SystemClock.sleep(3000);
            }
        }
    }

    private void session(final Socket c) {
        sock = c;
        thread("StradaLinkSession", new Runnable() { public void run() {
            try {
                c.setTcpNoDelay(true);
                c.setSoTimeout(9000);
                try { c.setReceiveBufferSize(512 * 1024); } catch (Throwable ignored) { }
                DataInputStream in = new DataInputStream(new BufferedInputStream(c.getInputStream(), 64 * 1024));
                out = c.getOutputStream();
                // 1) número al azar + datos de la pantalla
                byte[] nonce = new byte[32];
                new SecureRandom().nextBytes(nonce);
                ByteArrayOutputStream ch = new ByteArrayOutputStream();
                ch.write(Link.VERSION);
                ch.write(nonce);
                int[] wh = screenPx();
                ch.write(Link.u16pair(wh[0], wh[1]));
                Link.utf(ch, name);
                ch.write(Link.u32(Link.CAP_TOUCH | Link.CAP_ROTATE));   // 2.45: Link 1.0.x ignora lo que sobra
                Link.write(out, Link.CHALLENGE, ch.toByteArray());
                // 2) la firma de la app oficial
                Link.Msg a = Link.read(in);
                if (a.type != Link.AUTH) throw new java.io.IOException("se esperaba AUTH");
                int[] pos = {1};
                int ver = a.data[0] & 255;
                String appVer = Link.utf(a.data, pos);
                String dev = Link.utf(a.data, pos);
                int sl = Link.u16(a.data, pos[0]);
                byte[] sig = new byte[sl];
                System.arraycopy(a.data, pos[0] + 2, sig, 0, sl);
                int at = pos[0] + 2 + sl;                     // 2.45: capacidades del celular (Link 1.1+)
                int caps = a.data.length >= at + 4 ? Link.u32(a.data, at) : 0;
                if (ver != Link.VERSION) { Link.write(out, Link.REJECT, new byte[]{Link.R_VERSION}); fail("Versión de StradaOS Link distinta: actualiza las dos apps"); return; }
                if (!Link.verify(nonce, dev, sig, allowTest)) { Link.write(out, Link.REJECT, new byte[]{Link.R_SIGNATURE}); fail("Esa app no es StradaOS Link oficial"); return; }
                Link.write(out, Link.WELCOME, null);
                device = dev.length() > 0 ? dev : "Android";
                error = null;
                rttMs = -1;
                rateIdx = 0;                 // el celular arranca a 30
                lastSlower = lastFaster = 0;
                rateLocked = false;
                touchCapable = (caps & Link.CAP_TOUCH) != 0;
                rotateCapable = (caps & Link.CAP_ROTATE) != 0;
                control = -1;
                orient = -1;
                touchesSent = 0;
                synchronized (tlock) { pendingMove = null; }
                state = CONNECTED;
                Guard.log("Link: conectado " + device + " (" + appVer + ")" + (touchCapable ? " con control táctil" : ""));
                main.post(new Runnable() { public void run() { if (listener != null) { listener.onLinkChanged(); listener.onLinkConnected(); } } });
                sendView();
                thread("StradaLinkPing", new Runnable() { public void run() { pingLoop(c); } });
                // 3) video
                while (running && sock == c) {
                    Link.Msg m = Link.read(in);
                    switch (m.type) {
                        case Link.CONFIG: onConfig(m.data); break;
                        case Link.FRAME: onFrame(m.data); break;
                        case Link.PING: Link.write(out, Link.PONG, m.data); break;
                        case Link.PONG:
                            if (m.data.length == 8) { rttMs = (int) Math.max(0, SystemClock.uptimeMillis() - Link.u64(m.data, 0)); changed(); }
                            break;
                        case Link.CTRL:
                            if (m.data.length > 0 && (m.data[0] & 255) != control) {
                                control = m.data[0] & 255;
                                Guard.log("Link: control táctil " + (control == Link.CTRL_ON ? "listo" : control == Link.CTRL_NO ? "no disponible en este celular" : "sin activar en el celular"));
                                changed();
                            }
                            break;
                        case Link.ORIENT:
                            if (m.data.length > 0 && (m.data[0] & 255) != orient) {
                                orient = m.data[0] & 255;
                                Guard.log("Link: giro " + ((orient & Link.ORIENT_CAN) == 0 ? "sin permiso en el celular" : (orient & Link.ORIENT_LAND) != 0 ? "horizontal" : "normal"));
                                changed();
                            }
                            break;
                        case Link.BYE: throw new java.io.EOFException();
                        default: break;
                    }
                }
            } catch (Throwable t) {
                if (running && sock == c) Guard.log("Link: fin de sesión " + t);
            } finally {
                if (sock == c) closeSession(false);
            }
        }});
    }

    private void fail(String msg) {
        error = msg;
        Guard.log("Link: " + msg);
        changed();
    }

    private void pingLoop(Socket c) {
        byte[] b = new byte[8];
        while (running && sock == c) {
            long t = SystemClock.uptimeMillis();
            for (int i = 7; i >= 0; i--) { b[i] = (byte) t; t >>>= 8; }
            try { Link.write(out, Link.PING, b); } catch (Throwable e) { return; }
            SystemClock.sleep(2000);
        }
    }

    private void closeSession(boolean bye) {
        Socket c = sock;
        sock = null;
        if (c != null) {
            if (bye) try { Link.write(c.getOutputStream(), Link.BYE, null); } catch (Throwable ignored) { }
            try { c.close(); } catch (Throwable ignored) { }
        }
        synchronized (lock) {
            if (dec != null) { dec.release(); dec = null; live = false; }
            csd = null; cfgW = cfgH = 0;
        }
        boolean was = state == CONNECTED;
        if (running) state = WAITING;
        touchCapable = false;
        rotateCapable = false;
        control = -1;
        orient = -1;
        synchronized (tlock) { pendingMove = null; }
        videoW = videoH = 0;
        rttMs = -1;
        if (was) changed();
    }

    /** Termina la sesión desde la pantalla (botón «Desconectar»). */
    void disconnect() {
        thread("StradaLinkBye", new Runnable() { public void run() { closeSession(true); } });
    }

    private int[] screenPx() {
        android.util.DisplayMetrics dm = app.getResources().getDisplayMetrics();
        return new int[]{dm.widthPixels, dm.heightPixels};
    }

    private void onConfig(byte[] d) {
        int w = Link.u16(d, 0), h = Link.u16(d, 2);
        byte[] c = new byte[d.length - 4];
        System.arraycopy(d, 4, c, 0, c.length);
        boolean resized = w != videoW || h != videoH;
        synchronized (lock) {
            csd = c; cfgW = w; cfgH = h;
            if (dec != null) { dec.release(); dec = null; live = false; }
        }
        videoW = w; videoH = h;
        if (resized) changed();   // el panel cambia de forma (vertical ↔ horizontal) y pone la superficie del tamaño nuevo
        openDecoder();
    }

    private void onFrame(byte[] d) {
        LinkDecoder dd;
        synchronized (lock) { dd = dec; }
        if (dd == null) return;
        boolean key = (d[0] & 1) != 0;
        dd.feed(d, 9, d.length - 9, Link.u64(d, 1), key);
    }

    /** Abre el decodificador cuando hay video y la superficie del panel ya tiene el tamaño del video. */
    private void openDecoder() {
        synchronized (lock) {
            if (dec != null || surface == null || csd == null) return;
            if (surfW != cfgW || surfH != cfgH) return;      // espera a que la superficie tome el tamaño nuevo
            try {
                dec = new LinkDecoder(surface, cfgW, cfgH, csd, new LinkDecoder.Events() {
                    public void needKeyframe() { askKey(); }
                    public void firstFrame() { live = true; changed(); }
                    public void restart() { restartDecoder(); }
                    public void behind(int w, int h, String why) { slower(w, h, why); }
                    public void healthy() { faster(); }
                });
                error = null;
                decError = null;
            } catch (Throwable t) {
                Guard.log("Link: el decodificador no aceptó " + cfgW + "×" + cfgH + ": " + t);
                decError = cfgW + "×" + cfgH + " · " + (t.getMessage() != null ? t.getMessage() : t.toString());
                final int w = cfgW, h = cfgH;
                thread("StradaLinkFail", new Runnable() { public void run() {
                    try { Link.write(out, Link.DEC_FAIL, Link.u16pair(w, h)); } catch (Throwable ignored) { }
                }});
                return;
            }
        }
        askKey();
    }

    /**
     * r8: la pantalla no alcanza con el ritmo actual: primero menos cuadros por segundo (30 → 24 → 20 → 15) y, ya en
     * 15, un video más pequeño (hasta 480). Como mucho un cambio cada 4 s, para que el anterior alcance a notarse.
     */
    private void slower(final int w, final int h, String why) {
        long now = SystemClock.uptimeMillis();
        synchronized (RATES) {
            if (now - lastSlower < 4000) return;
            lastSlower = now;
            if (lastFaster > 0 && now - lastFaster < 15000) rateLocked = true;
        }
        final OutputStream o = out;
        if (o == null || state != CONNECTED) return;
        if (rateIdx < RATES.length - 1) {
            rateIdx++;
            final int f = RATES[rateIdx];
            Guard.log("Link: la pantalla no alcanza (" + why + "), se piden " + f + " cuadros por segundo");
            thread("StradaLinkFps", new Runnable() { public void run() {
                try { Link.write(o, Link.FPS, new byte[]{(byte) f}); } catch (Throwable ignored) { }
            }});
        } else if (Math.max(w, h) > 480) {
            Guard.log("Link: la pantalla no alcanza con " + w + "×" + h + " a " + RATES[rateIdx] + " fps (" + why + "), se pide un video más pequeño");
            thread("StradaLinkSlow", new Runnable() { public void run() {
                try { Link.write(o, Link.DEC_FAIL, Link.u16pair(w, h)); } catch (Throwable ignored) { }
            }});
        }
        changed();
    }

    /** r8: 20 s estable con el ritmo bajado: se sube uno (solo los cuadros por segundo, nunca el tamaño). */
    private void faster() {
        long now = SystemClock.uptimeMillis();
        synchronized (RATES) {
            if (rateIdx == 0 || rateLocked || now - lastSlower < 20000 || now - lastFaster < 20000) return;
            lastFaster = now;
        }
        final OutputStream o = out;
        if (o == null || state != CONNECTED) return;
        rateIdx--;
        final int f = RATES[rateIdx];
        Guard.log("Link: la pantalla va al día, se suben a " + f + " cuadros por segundo");
        thread("StradaLinkFps", new Runnable() { public void run() {
            try { Link.write(o, Link.FPS, new byte[]{(byte) f}); } catch (Throwable ignored) { }
        }});
        changed();
    }

    /** Cuadros por segundo pedidos al celular (diagnóstico de StradaOS Prueba). */
    int fpsTarget() { return RATES[rateIdx]; }

    /** Cuadros en cola dentro del decodificador (-1 = sin decodificador), para el diagnóstico de StradaOS Prueba. */
    int decoderPending() {
        LinkDecoder d;
        synchronized (lock) { d = dec; }
        return d == null ? -1 : d.pending();
    }

    /** Gancho de pruebas «celular-lento»: actúa como si la pantalla no alcanzara (para la regresión). */
    void debugSlower() {
        synchronized (RATES) { lastSlower = 0; }
        slower(videoW, videoH, "prueba");
    }

    /** r5: el decodificador no se pudo vaciar: se cierra y se abre otro con la misma configuración. */
    private void restartDecoder() {
        thread("StradaLinkRestart", new Runnable() { public void run() {
            synchronized (lock) { if (dec != null) { dec.release(); dec = null; } }
            openDecoder();
        }});
    }

    /** Cuadros por segundo que llegan (-1 = aún no se sabe), para el diagnóstico de StradaOS Prueba. */
    int decoderFps() {
        LinkDecoder d;
        synchronized (lock) { d = dec; }
        return d == null ? -1 : d.fps();
    }

    /** Veces que el decodificador se vació por atraso en esta conexión (diagnóstico de StradaOS Prueba). */
    int catchUps() {
        LinkDecoder d;
        synchronized (lock) { d = dec; }
        return d == null ? 0 : d.catchUpCount;
    }

    private void askKey() {
        long now = SystemClock.uptimeMillis();
        if (now - lastKeyAsk < 400) return;
        lastKeyAsk = now;
        final OutputStream o = out;
        if (o == null || state != CONNECTED) return;
        thread("StradaLinkKey", new Runnable() { public void run() {
            try { Link.write(o, Link.KEYFRAME, null); } catch (Throwable ignored) { }
        }});
    }

    private void sendView() {
        final OutputStream o = out;
        if (o == null || state != CONNECTED) return;
        final boolean on = showing;
        thread("StradaLinkView", new Runnable() { public void run() {
            try { Link.write(o, Link.VIEW, new byte[]{(byte) (on ? 1 : 0)}); } catch (Throwable ignored) { }
        }});
    }

    /** La superficie del panel (null = el panel se escondió). w×h = tamaño de su búfer. */
    void setSurface(Surface s, int w, int h) {
        synchronized (lock) {
            if (dec != null && (s != surface || w != surfW || h != surfH)) { dec.release(); dec = null; live = false; }
            surface = s; surfW = w; surfH = h;
        }
        boolean on = s != null;
        if (on != showing) { showing = on; sendView(); }
        if (on) openDecoder();
    }

    boolean hasPicture() { return live; }

    // ───────────── 2.45: control táctil ─────────────

    /** true si se puede tocar el celular desde la pantalla ahora mismo. */
    boolean canTouch() { return state == CONNECTED && touchCapable && control == Link.CTRL_ON; }

    /**
     * Un toque sobre el video: x e y de 0 a 1 dentro del cuadro de video de vw×vh. Los movimientos se juntan: si el
     * anterior aún no salió, se manda solo el último (con la red lenta no se hace cola).
     */
    void touch(int action, float x, float y, int vw, int vh) {
        if (!canTouch() || vw <= 0 || vh <= 0) return;
        int nx = Math.max(0, Math.min(65535, Math.round(x * 65535))), ny = Math.max(0, Math.min(65535, Math.round(y * 65535)));
        byte[] d = {(byte) action, (byte) (nx >>> 8), (byte) nx, (byte) (ny >>> 8), (byte) ny,
                    (byte) (vw >>> 8), (byte) vw, (byte) (vh >>> 8), (byte) vh};
        Handler hh = ctlHandler();
        if (hh == null) return;
        if (action == Link.T_MOVE) {
            boolean had;
            synchronized (tlock) { had = pendingMove != null; pendingMove = d; }
            if (!had) hh.post(sendMove);
            return;
        }
        final byte[] msg = d;
        hh.post(new Runnable() { public void run() {
            sendMove.run();                       // el último movimiento sale antes que el «arriba»
            send(Link.TOUCH, msg);
        }});
    }

    /** Botón del sistema del celular (Link.K_BACK, K_HOME, K_RECENTS). */
    void key(int k) {
        if (!canTouch()) return;
        final byte[] msg = {(byte) k};
        Handler hh = ctlHandler();
        if (hh != null) hh.post(new Runnable() { public void run() { send(Link.KEY, msg); } });
    }

    /** 2.45 r2: ¿se puede girar el celular desde aquí? (Link 1.1+ con el permiso «Mostrar sobre otras apps») */
    boolean canRotate() { return state == CONNECTED && rotateCapable && orient >= 0 && (orient & Link.ORIENT_CAN) != 0; }

    boolean landscape() { return orient >= 0 && (orient & Link.ORIENT_LAND) != 0; }

    /** Pide poner el celular en horizontal (true) o dejarlo normal (false). */
    void rotate(boolean land) {
        if (!canRotate()) return;
        final byte[] msg = {(byte) (land ? 1 : 0)};
        Handler hh = ctlHandler();
        if (hh != null) hh.post(new Runnable() { public void run() { send(Link.ROTATE, msg); } });
    }

    private final Runnable sendMove = new Runnable() { public void run() {
        byte[] d;
        synchronized (tlock) { d = pendingMove; pendingMove = null; }
        if (d != null) send(Link.TOUCH, d);
    }};

    private void send(int type, byte[] d) {
        OutputStream o = out;
        if (o == null || state != CONNECTED) return;
        try { Link.write(o, type, d); touchesSent++; } catch (Throwable ignored) { }
    }

    private Handler ctlHandler() {
        synchronized (tlock) {
            if (ctl == null && running) {
                ctlThread = new HandlerThread("StradaLinkCtl", android.os.Process.THREAD_PRIORITY_DISPLAY);
                ctlThread.start();
                ctl = new Handler(ctlThread.getLooper());
            }
            return ctl;
        }
    }

    /** Demora del decodificador de la pantalla en ms (-1 = aún no se sabe), para el diagnóstico de StradaOS Prueba. */
    int decoderDelayMs() {
        LinkDecoder d;
        synchronized (lock) { d = dec; }
        return d == null ? -1 : d.delayMs();
    }

    /** true si el decodificador usa el SPS ajustado (sin cuadros guardados). */
    boolean decoderFixed() {
        LinkDecoder d;
        synchronized (lock) { d = dec; }
        return d != null && d.spsFixed;
    }

    private void changed() {
        main.post(new Runnable() { public void run() { if (listener != null && inst == LinkServer.this) listener.onLinkChanged(); } });
    }
}
