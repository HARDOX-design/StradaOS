package com.stradaos.launcher;

import java.io.ByteArrayOutputStream;

/**
 * 2.44 (Bloque 30, ronda 2): ajuste del SPS de H.264 para que el decodificador de la pantalla muestre cada cuadro apenas
 * lo termina, sin guardarlo.
 *
 * Si el SPS no dice cuántos cuadros puede reordenar el video (VUI → bitstream_restriction), muchos decodificadores de
 * radios (MediaTek/Autochips, como el del Picanto) llenan su memoria de cuadros antes de mostrar el primero: con un
 * video de 464×1024 eso son hasta 9 cuadros, y con la pantalla quieta el celular manda uno cada 100 ms, así que la
 * imagen llega casi un segundo tarde. Los celulares (Qualcomm, Exynos) casi nunca escriben ese dato. Aquí se agrega
 * (o se corrige) con max_num_reorder_frames = 0 y max_dec_frame_buffering = cuadros de referencia: el video de
 * StradaOS Link es Baseline, sin cuadros B, así que es exactamente lo que ya pasa (en otros perfiles solo se toca si el
 * SPS ya dice que no hay cuadros reordenados). Es lo mismo que hace Moonlight.
 *
 * Java puro (sin Android): se prueba en la computadora. Si algo del SPS no se entiende, devuelve null y se usa el
 * original sin tocar.
 */
final class Sps {

    private Sps() { }

    /**
     * nal = un SPS con su código de inicio (00 00 01 o 00 00 00 01) o sin él. Devuelve el SPS nuevo con el mismo código
     * de inicio, o null si no se pudo leer (o no es un SPS).
     */
    static byte[] lowLatency(byte[] nal) {
        try {
            if (nal == null) return null;
            int sc = 0;
            if (nal.length > 4 && nal[0] == 0 && nal[1] == 0 && nal[2] == 1) sc = 3;
            else if (nal.length > 5 && nal[0] == 0 && nal[1] == 0 && nal[2] == 0 && nal[3] == 1) sc = 4;
            if (nal.length <= sc + 4 || (nal[sc] & 0x1F) != 7) return null;
            byte[] rbsp = unescape(nal, sc + 1, nal.length);
            byte[] fixed = rewrite(rbsp);
            if (fixed == null) return null;
            byte[] esc = escape(fixed);
            byte[] r = new byte[sc + 1 + esc.length];
            System.arraycopy(nal, 0, r, 0, sc + 1);
            System.arraycopy(esc, 0, r, sc + 1, esc.length);
            return r;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Busca los SPS dentro de un bloque Annex B (varios NAL) y los cambia; null si no había ninguno o no se pudo. */
    static byte[] fixAnnexB(byte[] d, int off, int len) {
        int end = off + len;
        java.util.ArrayList<int[]> nals = new java.util.ArrayList<int[]>();
        int start = -1;
        for (int i = off; i + 2 < end; i++) {
            if (d[i] == 0 && d[i + 1] == 0 && d[i + 2] == 1) {
                int s = i > off && d[i - 1] == 0 ? i - 1 : i;
                if (start >= 0) nals.add(new int[]{start, s});
                start = s;
                i += 2;
            }
        }
        if (start < 0) return null;
        nals.add(new int[]{start, end});
        boolean any = false;
        ByteArrayOutputStream o = new ByteArrayOutputStream(len + 16);
        if (nals.get(0)[0] > off) o.write(d, off, nals.get(0)[0] - off);
        for (int[] n : nals) {
            int hdr = d[n[0] + 2] == 1 ? 3 : 4;
            if (n[0] + hdr < n[1] && (d[n[0] + hdr] & 0x1F) == 7) {
                byte[] one = new byte[n[1] - n[0]];
                System.arraycopy(d, n[0], one, 0, one.length);
                byte[] f = lowLatency(one);
                if (f != null) { o.write(f, 0, f.length); any = true; continue; }
            }
            o.write(d, n[0], n[1] - n[0]);
        }
        return any ? o.toByteArray() : null;
    }

    // ───────────────────────── lectura y escritura del SPS ─────────────────────────

    /** rbsp sin el byte de encabezado del NAL. */
    static byte[] rewrite(byte[] rbsp) {
        R r = new R(rbsp);
        W w = new W();
        int profile = r.u(8); w.u(profile, 8);
        w.u(r.u(8), 8);                       // banderas de restricción
        w.u(r.u(8), 8);                       // nivel
        w.ue(r.ue());                         // seq_parameter_set_id
        if (profile == 100 || profile == 110 || profile == 122 || profile == 244 || profile == 44 || profile == 83
                || profile == 86 || profile == 118 || profile == 128 || profile == 138 || profile == 139 || profile == 134
                || profile == 135) {
            int chroma = r.ue(); w.ue(chroma);
            if (chroma == 3) w.u(r.u(1), 1);
            w.ue(r.ue());                     // bit_depth_luma_minus8
            w.ue(r.ue());                     // bit_depth_chroma_minus8
            w.u(r.u(1), 1);                   // qpprime_y_zero_transform_bypass_flag
            int sm = r.u(1); w.u(sm, 1);
            if (sm == 1) {
                int lists = chroma == 3 ? 12 : 8;
                for (int i = 0; i < lists; i++) {
                    int present = r.u(1); w.u(present, 1);
                    if (present == 1) {
                        int size = i < 6 ? 16 : 64, last = 8, next = 8;
                        for (int j = 0; j < size; j++) {
                            if (next != 0) {
                                int delta = r.se(); w.se(delta);
                                next = (last + delta + 256) % 256;
                            }
                            last = next == 0 ? last : next;
                        }
                    }
                }
            }
        }
        w.ue(r.ue());                         // log2_max_frame_num_minus4
        int poc = r.ue(); w.ue(poc);
        if (poc == 0) w.ue(r.ue());
        else if (poc == 1) {
            w.u(r.u(1), 1);
            w.se(r.se());
            w.se(r.se());
            int n = r.ue(); w.ue(n);
            if (n > 255) return null;
            for (int i = 0; i < n; i++) w.se(r.se());
        }
        int refs = r.ue(); w.ue(refs);
        w.u(r.u(1), 1);                       // gaps_in_frame_num_value_allowed_flag
        w.ue(r.ue());                         // pic_width_in_mbs_minus1
        w.ue(r.ue());                         // pic_height_in_map_units_minus1
        int fmo = r.u(1); w.u(fmo, 1);
        if (fmo == 0) w.u(r.u(1), 1);
        w.u(r.u(1), 1);                       // direct_8x8_inference_flag
        int crop = r.u(1); w.u(crop, 1);
        if (crop == 1) for (int i = 0; i < 4; i++) w.ue(r.ue());
        int dpb = Math.max(1, refs);
        // Baseline (66) no tiene cuadros B: siempre se puede. En otros perfiles solo si el SPS ya dice «0 reordenados»
        // (si no, cambiar el dato desordenaría el video).
        boolean base = profile == 66;
        int vui = r.u(1);
        w.u(1, 1);
        if (vui == 0) {
            if (!base) return null;
            // VUI nueva: todo apagado menos bitstream_restriction
            for (int i = 0; i < 8; i++) w.u(0, 1);   // aspect, overscan, video_signal, chroma_loc, timing, nal_hrd, vcl_hrd, pic_struct
            w.u(1, 1);
            restriction(w, 1, 2, 1, 15, 15, dpb);
        } else {
            int ar = r.u(1); w.u(ar, 1);
            if (ar == 1) {
                int idc = r.u(8); w.u(idc, 8);
                if (idc == 255) { w.u(r.u(16), 16); w.u(r.u(16), 16); }
            }
            int ov = r.u(1); w.u(ov, 1);
            if (ov == 1) w.u(r.u(1), 1);
            int vs = r.u(1); w.u(vs, 1);
            if (vs == 1) {
                w.u(r.u(3), 3);
                w.u(r.u(1), 1);
                int cd = r.u(1); w.u(cd, 1);
                if (cd == 1) w.u(r.u(24), 24);
            }
            int cl = r.u(1); w.u(cl, 1);
            if (cl == 1) { w.ue(r.ue()); w.ue(r.ue()); }
            int ti = r.u(1); w.u(ti, 1);
            if (ti == 1) { w.u(r.u(32), 32); w.u(r.u(32), 32); w.u(r.u(1), 1); }
            int nal = r.u(1); w.u(nal, 1);
            if (nal == 1 && !hrd(r, w)) return null;
            int vcl = r.u(1); w.u(vcl, 1);
            if (vcl == 1 && !hrd(r, w)) return null;
            if (nal == 1 || vcl == 1) w.u(r.u(1), 1);   // low_delay_hrd_flag
            w.u(r.u(1), 1);                   // pic_struct_present_flag
            int br = r.u(1);
            w.u(1, 1);
            if (br == 1) {
                int mv = r.u(1), bytes = r.ue(), bits = r.ue(), lh = r.ue(), lv = r.ue();
                int reorder = r.ue();         // max_num_reorder_frames y max_dec_frame_buffering: se cambian
                r.ue();
                if (!base && reorder != 0) return null;
                restriction(w, mv, bytes, bits, lh, lv, dpb);
            } else {
                if (!base) return null;
                restriction(w, 1, 2, 1, 15, 15, dpb);
            }
        }
        if (r.overrun()) return null;
        // rbsp_trailing_bits
        w.u(1, 1);
        w.align();
        return w.bytes();
    }

    private static void restriction(W w, int mv, int bytes, int bits, int lh, int lv, int dpb) {
        w.u(mv, 1);
        w.ue(bytes);
        w.ue(bits);
        w.ue(lh);
        w.ue(lv);
        w.ue(0);                              // max_num_reorder_frames
        w.ue(dpb);                            // max_dec_frame_buffering
    }

    private static boolean hrd(R r, W w) {
        int cnt = r.ue(); w.ue(cnt);
        if (cnt > 31) return false;
        w.u(r.u(4), 4);
        w.u(r.u(4), 4);
        for (int i = 0; i <= cnt; i++) { w.ue(r.ue()); w.ue(r.ue()); w.u(r.u(1), 1); }
        w.u(r.u(5), 5);
        w.u(r.u(5), 5);
        w.u(r.u(5), 5);
        w.u(r.u(5), 5);
        return true;
    }

    // ───────────────────────── bytes de prevención (00 00 03) ─────────────────────────

    static byte[] unescape(byte[] d, int from, int to) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(to - from);
        int zeros = 0;
        for (int i = from; i < to; i++) {
            int b = d[i] & 255;
            if (zeros >= 2 && b == 3) { zeros = 0; continue; }
            o.write(b);
            zeros = b == 0 ? zeros + 1 : 0;
        }
        return o.toByteArray();
    }

    static byte[] escape(byte[] d) {
        ByteArrayOutputStream o = new ByteArrayOutputStream(d.length + 8);
        int zeros = 0;
        for (byte x : d) {
            int b = x & 255;
            if (zeros >= 2 && b <= 3) { o.write(3); zeros = 0; }
            o.write(b);
            zeros = b == 0 ? zeros + 1 : 0;
        }
        return o.toByteArray();
    }

    // ───────────────────────── bits ─────────────────────────

    private static final class R {
        private final byte[] d;
        private int pos;
        R(byte[] d) { this.d = d; }
        int bit() {
            int i = pos >> 3;
            int b = i < d.length ? (d[i] >> (7 - (pos & 7))) & 1 : 0;
            pos++;
            return b;
        }
        int u(int n) { int v = 0; for (int i = 0; i < n; i++) v = (v << 1) | bit(); return v; }
        int ue() {
            int z = 0;
            while (bit() == 0) { if (++z > 31) throw new IllegalStateException("ue"); }
            return z == 0 ? 0 : (int) ((1L << z) - 1 + u(z));
        }
        int se() { int k = ue(); return (k & 1) == 1 ? (k + 1) / 2 : -(k / 2); }
        boolean overrun() { return pos > d.length * 8; }
    }

    private static final class W {
        private final ByteArrayOutputStream o = new ByteArrayOutputStream();
        private int cur, n;
        void bit(int b) { cur = (cur << 1) | (b & 1); if (++n == 8) { o.write(cur); cur = 0; n = 0; } }
        void u(int v, int bits) { for (int i = bits - 1; i >= 0; i--) bit((v >>> i) & 1); }
        void ue(int v) {
            long x = (long) v + 1;
            int len = 64 - Long.numberOfLeadingZeros(x);
            for (int i = 0; i < len - 1; i++) bit(0);
            for (int i = len - 1; i >= 0; i--) bit((int) ((x >>> i) & 1));
        }
        void se(int v) { ue(v <= 0 ? -2 * v : 2 * v - 1); }
        void align() { while (n != 0) bit(0); }
        byte[] bytes() { return o.toByteArray(); }
    }
}
