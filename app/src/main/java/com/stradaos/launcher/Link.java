package com.stradaos.launcher;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;

/**
 * Protocolo de «Pantalla del celular» (2.44, StradaOS Link). Todo va por la red local, sin internet ni servidores:
 *
 * Descubrimiento (UDP 47321, texto UTF-8 con campos separados por «\n»):
 *   celular → difusión: «SOSL\n1\nPROBE»
 *   pantalla → respuesta directa y aviso cada 2 s por difusión: «SOSL\n1\nHERE\n<puerto TCP>\n<nombre>\n<id>»
 *
 * Sesión (TCP 47322, la pantalla es el servidor). Cada mensaje: tipo (1 byte), largo (4 bytes, big endian), datos.
 *   CHALLENGE pantalla→celular: versión (1), número al azar (32), ancho y alto de la pantalla en píxeles (2+2), nombre (UTF),
 *             y desde la 2.45 las capacidades de la pantalla (4; CAP_TOUCH = acepta tocar el celular desde aquí)
 *   AUTH      celular→pantalla: versión (1), versión de la app (UTF), nombre del celular (UTF), firma (2 + bytes),
 *             y desde Link 1.1 las capacidades del celular (4). Los dos lados ignoran lo que sobra al final, así que
 *             StradaOS 2.44 con Link 1.1 y StradaOS 2.45 con Link 1.0.x siguen funcionando (solo ver).
 *             La firma es SHA256withRSA sobre «SOSL1» + número al azar + nombre del celular (UTF-8), con la llave de
 *             StradaOS Link oficial: así StradaOS solo muestra la app oficial (la versión de prueba acepta además la
 *             llave de las pruebas automáticas).
 *   WELCOME / REJECT (motivo, 1)  pantalla→celular
 *   CONFIG    celular→pantalla: ancho y alto del video (2+2) + SPS/PPS de H.264 (Annex B)
 *   FRAME     celular→pantalla: banderas (1; 1 = cuadro clave), tiempo en µs (8), cuadro H.264 (Annex B)
 *   KEYFRAME  pantalla→celular: pide un cuadro clave (al abrir el panel o tras perder cuadros)
 *   VIEW      pantalla→celular: 1 = el panel está a la vista, 0 = escondido (el celular deja de mandar video)
 *   DEC_FAIL  pantalla→celular: ancho y alto (2+2) que el decodificador no aceptó; el celular baja la resolución
 *   FPS       pantalla→celular (2.44 r8): cuadros por segundo (1) que la pantalla alcanza a mostrar; el celular manda
 *             exactamente ese ritmo (30 al conectar). Las versiones que no lo conocen lo ignoran.
 *   CTRL      celular→pantalla (2.45, solo si los dos anunciaron CAP_TOUCH): estado del control táctil (1):
 *             CTRL_OFF = falta activar la accesibilidad de StradaOS Link, CTRL_ON = listo, CTRL_NO = el celular no
 *             puede (Android 5-6). Se manda al conectar y cada vez que cambia.
 *   TOUCH     pantalla→celular (2.45): acción (1: T_DOWN, T_MOVE, T_UP, T_CANCEL), x e y (2+2, de 0 a 65535 dentro del
 *             cuadro de video), ancho y alto del video que se tocó (2+2; si el celular ya giró, el toque se descarta)
 *   KEY       pantalla→celular (2.45): botón del sistema (1: K_BACK, K_HOME, K_RECENTS)
 *   ROTATE    pantalla→celular (2.45 r2, si el celular anunció CAP_ROTATE): 1 = poner el celular en horizontal,
 *             0 = dejarlo como el usuario lo tenga (vertical o girando solo)
 *   ORIENT    celular→pantalla (2.45 r2): bandera (1): ORIENT_CAN = puede girar (tiene el permiso «Mostrar sobre otras
 *             apps»), ORIENT_LAND = está forzado a horizontal. Al conectar y cada vez que cambia.
 *   PING/PONG en los dos sentidos: 8 bytes que se devuelven tal cual (para medir la demora)
 *   BYE       cualquiera de los dos: se termina la sesión
 */
final class Link {
    private Link() { }

    static final int VERSION = 1;
    static final int UDP_PORT = 47321;
    static final int TCP_PORT = 47322;
    static final String MAGIC = "SOSL";

    static final int CHALLENGE = 0x01, AUTH = 0x02, WELCOME = 0x03, REJECT = 0x04;
    static final int CONFIG = 0x10, FRAME = 0x11, KEYFRAME = 0x12, VIEW = 0x13, DEC_FAIL = 0x14, FPS = 0x15;
    static final int CTRL = 0x16, TOUCH = 0x17, KEY = 0x18, ROTATE = 0x19, ORIENT = 0x1A;
    static final int PING = 0x20, PONG = 0x21, BYE = 0x30;

    /** 2.45: capacidades que se anuncian en el saludo (CHALLENGE / AUTH). */
    static final int CAP_TOUCH = 1, CAP_ROTATE = 2;
    static final int ORIENT_CAN = 1, ORIENT_LAND = 2;
    static final int CTRL_OFF = 0, CTRL_ON = 1, CTRL_NO = 2;
    static final int T_DOWN = 0, T_MOVE = 1, T_UP = 2, T_CANCEL = 3;
    static final int K_BACK = 1, K_HOME = 2, K_RECENTS = 3;

    static final int R_SIGNATURE = 1, R_VERSION = 2, R_BUSY = 3;
    static final int MAX_MSG = 4 * 1024 * 1024;

    /** Llave pública de StradaOS Link oficial (X.509, RSA 2048). */
    private static final String KEY_OFFICIAL =
        "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEA8CZBwe+d/2p5YlNsx72XZNg2YnAbkaB+fdNdapkn1YKfOf9D9sA4yEI9Kw6kI7yUI1PDzjwXIT1MZZD5BLdt3HCtwBOrSsKbP8JmSxgMJxXwnGC7EjWWFDNHjvD+kQ4B0DLtTFb/OWX/0c3NKH0zgwHZ"
        + "+xLVJvWhLAh7oFtr77HrOSL5tQBGQdiRnCJSljaYIW57pUWl6T2tef0tk68F1VfeZymSyqZh0loKOFm/rOxTIhlXTHNLVVrcWU76FC273Q0T3ISuYCjIci+zks9vDxKV37IqR/0V4KsHw1K3CWm3lV0QPbrHg8bfY+xI4yaCr6ng/5h1u7a2V9lRDOyLrwIDAQAB";
    /** Llave de las pruebas automáticas (la privada, PKCS8 en base64, está en .github/scripts/link-prueba.key): solo en StradaOS Prueba. */
    private static final String KEY_TEST =
        "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAuIFw1NcokQHBQFSf+2shzuEsipinVjkDLAeDHi3Ms4MDgra9Fv6WH76Vyd+2coCeuM+eKAQdTTEuo+9jqfSH1+1XVS6cpL5625YrNtjouDQj5/CmikqNAi2yun7FTIsIWk2Wa4ZPr30s29psFm5+tbs0"
        + "vGRw2FDa3KX4KtASq9kgu1cdQf2i9BELN/nmZAzSbOzYBoIzsQWxHGb+MA8ofMagDYCHfqyZpC0Wq0xvZeHcTCCVORLF9G4w3joJFp40OXbknES85KZQI7sTlBDqPRGDPmhQDwpQkBjnj2bVrZuDNQeeOO8z6MtUlr7Q1a5Y9W7xqS8hRUL2t5OMBG1EYQIDAQAB";

    static final class Msg {
        final int type;
        final byte[] data;
        Msg(int type, byte[] data) { this.type = type; this.data = data; }
    }

    static Msg read(DataInputStream in) throws IOException {
        int t = in.read();
        if (t < 0) throw new EOFException();
        int n = in.readInt();
        if (n < 0 || n > MAX_MSG) throw new IOException("mensaje de " + n + " bytes");
        byte[] d = new byte[n];
        in.readFully(d);
        return new Msg(t, d);
    }

    /** Escribe un mensaje entero de una vez (el encabezado y los datos en el mismo paquete). */
    static void write(OutputStream out, int type, byte[] data) throws IOException {
        int n = data == null ? 0 : data.length;
        byte[] b = new byte[5 + n];
        b[0] = (byte) type;
        b[1] = (byte) (n >>> 24); b[2] = (byte) (n >>> 16); b[3] = (byte) (n >>> 8); b[4] = (byte) n;
        if (n > 0) System.arraycopy(data, 0, b, 5, n);
        synchronized (out) { out.write(b); out.flush(); }
    }

    static byte[] u16pair(int a, int b) {
        return new byte[]{(byte) (a >>> 8), (byte) a, (byte) (b >>> 8), (byte) b};
    }

    static int u16(byte[] d, int at) { return ((d[at] & 255) << 8) | (d[at + 1] & 255); }

    static int u32(byte[] d, int at) { return (u16(d, at) << 16) | u16(d, at + 2); }

    static byte[] u32(int v) { return new byte[]{(byte) (v >>> 24), (byte) (v >>> 16), (byte) (v >>> 8), (byte) v}; }

    static long u64(byte[] d, int at) {
        long v = 0;
        for (int i = 0; i < 8; i++) v = (v << 8) | (d[at + i] & 255);
        return v;
    }

    static void utf(ByteArrayOutputStream o, String s) {
        byte[] b;
        try { b = (s == null ? "" : s).getBytes("UTF-8"); } catch (Exception e) { b = new byte[0]; }
        int n = Math.min(b.length, 400);
        o.write(n >>> 8); o.write(n);
        o.write(b, 0, n);
    }

    /** Lee un texto UTF (2 bytes de largo + bytes) desde pos[0] y avanza pos[0]. */
    static String utf(byte[] d, int[] pos) {
        int n = u16(d, pos[0]);
        pos[0] += 2;
        String s;
        try { s = new String(d, pos[0], n, "UTF-8"); } catch (Exception e) { s = ""; }
        pos[0] += n;
        return s;
    }

    /** ¿La firma es de StradaOS Link oficial (o, en la versión de prueba, de las pruebas automáticas)? */
    static boolean verify(byte[] nonce, String device, byte[] sig, boolean allowTest) {
        try {
            ByteArrayOutputStream m = new ByteArrayOutputStream();
            m.write("SOSL1".getBytes("UTF-8"));
            m.write(nonce);
            m.write(device.getBytes("UTF-8"));
            byte[] msg = m.toByteArray();
            if (check(KEY_OFFICIAL, msg, sig)) return true;
            return allowTest && check(KEY_TEST, msg, sig);
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean check(String b64, byte[] msg, byte[] sig) throws Exception {
        byte[] der = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
        PublicKey k = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initVerify(k);
        s.update(msg);
        return s.verify(sig);
    }

    /** Separa SPS y PPS (cada uno con su código de inicio) para csd-0 y csd-1 del decodificador. */
    static byte[][] splitCsd(byte[] d) {
        List<Integer> starts = new ArrayList<Integer>();
        for (int i = 0; i + 3 < d.length; i++) {
            if (d[i] == 0 && d[i + 1] == 0 && (d[i + 2] == 1 || (d[i + 2] == 0 && d[i + 3] == 1))) {
                starts.add(i);
                i += d[i + 2] == 1 ? 2 : 3;
            }
        }
        byte[] sps = null, pps = null;
        for (int j = 0; j < starts.size(); j++) {
            int a = starts.get(j), b = j + 1 < starts.size() ? starts.get(j + 1) : d.length;
            int hdr = d[a + 2] == 1 ? 3 : 4;
            if (a + hdr >= d.length) continue;
            int type = d[a + hdr] & 0x1F;
            byte[] nal = new byte[b - a];
            System.arraycopy(d, a, nal, 0, nal.length);
            if (type == 7 && sps == null) sps = nal;
            else if (type == 8 && pps == null) pps = nal;
        }
        return new byte[][]{sps, pps};
    }

    /** Direcciones IPv4 de esta pantalla en la red local (para conectar a mano desde el celular). */
    static List<String> localIps() {
        List<String> out = new ArrayList<String>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> ad = ni.getInetAddresses();
                while (ad.hasMoreElements()) {
                    InetAddress a = ad.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress()) out.add(a.getHostAddress());
                }
            }
        } catch (Throwable ignored) { }
        return out;
    }

    /** Direcciones de difusión de las redes locales (además de 255.255.255.255). */
    static List<InetAddress> broadcasts() {
        List<InetAddress> out = new ArrayList<InetAddress>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en != null && en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (java.net.InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (ia.getBroadcast() != null) out.add(ia.getBroadcast());
                }
            }
        } catch (Throwable ignored) { }
        try { out.add(InetAddress.getByName("255.255.255.255")); } catch (Throwable ignored) { }
        return out;
    }
}
