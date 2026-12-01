package com.stradaos.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.graphics.SurfaceTexture;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Panel «Celular» (2.44): la pantalla del celular que manda StradaOS Link, encima de cualquier tema. Sale del lado
 * contrario al panel del vehículo (OBD) y toma la forma del celular: angosto y alto con el celular en vertical,
 * ancho con el celular en horizontal. «Ampliar» lo lleva a toda la pantalla. Sin celular conectado explica cómo
 * conectarlo (código QR de StradaOS Link y la dirección de esta pantalla).
 *
 * El video se dibuja en un TextureView, como el video del carrusel (VideoCard): así se ve igual en Android 4.1/4.2 (el
 * Picanto) que en los nuevos y se mueve con el panel. Las esquinas redondeadas se tapan con el color del panel.
 */
class PhonePanel extends FrameLayout implements TextureView.SurfaceTextureListener {

    interface Host {
        View backdrop();
        void openSettings();
        Bitmap qr(String text, int size);
        void onClosed();
    }

    static final String DOWNLOAD_URL = Updates.SITE_URL + "#link";

    private final float k, boardW, boardH;
    private final boolean left, narrow;
    private final Host host;
    private final ImageView blur;
    private final View dim;
    private final FrameLayout sheet;
    private final LinearLayout col;
    private final TextView title, status;
    private final Glyph expandBtn;
    private final FrameLayout body;
    private FrameLayout videoBox;
    private TextureView surface;
    private Surface out;
    private TextView waitTv;
    private View idleView;
    private boolean open, expanded, animating;
    private String shape = "";
    private Bitmap shot;
    private int fixedW, fixedH;

    PhonePanel(Context c, float scale, float boardW, float boardH, boolean left, Host host) {
        super(c);
        this.k = scale;
        this.boardW = boardW;
        this.boardH = boardH;
        this.left = left;
        this.host = host;
        narrow = boardW < boardH;
        setVisibility(GONE);
        setClickable(true);

        blur = new ImageView(c);
        blur.setScaleType(ImageView.ScaleType.FIT_XY);
        addView(blur, new LayoutParams(-1, -1));
        dim = new View(c);
        dim.setBackgroundColor(Main.LIGHT ? 0x66FFFFFF : 0x77000000);
        addView(dim, new LayoutParams(-1, -1));
        dim.setOnClickListener(new OnClickListener() { public void onClick(View v) { close(); } });

        sheet = new FrameLayout(c);
        sheet.setClickable(true);
        addView(sheet, new LayoutParams(px(300), -1));
        sheet.setOnTouchListener(new OnTouchListener() {
            float x0; boolean drag;
            public boolean onTouch(View v, MotionEvent e) {
                if (expanded) return false;
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0 = e.getRawX(); drag = false; }
                else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    float dx = e.getRawX() - x0;
                    if (Math.abs(dx) > px(24)) drag = true;
                    if (drag) sheet.setTranslationX(PhonePanel.this.left ? Math.min(0, dx) : Math.max(0, dx));
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    if (drag && Math.abs(sheet.getTranslationX()) > px(90)) close();
                    else sheet.animate().translationX(0).setDuration(160).start();
                }
                return drag;
            }
        });

        col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(12), px(12), px(12), px(12));
        sheet.addView(col, new LayoutParams(-1, -1));

        // ── encabezado: ícono, título y estado, ampliar y cerrar ──
        LinearLayout head = new LinearLayout(c);
        head.setGravity(Gravity.CENTER_VERTICAL);
        Glyph icon = new Glyph(c, Glyph.PHONE, Main.RED);
        icon.setBackground(round(Main.LIGHT ? 0x14000000 : (Main.RED & 0x00FFFFFF) | 0x26000000, 12));
        head.addView(icon, new LinearLayout.LayoutParams(px(36), px(36)));
        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(px(10), 0, px(6), 0);
        title = tv(I18n.t("Celular"), 16, Main.TEXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(title);
        status = tv("", 12, Main.MUTED, false);
        status.setSingleLine(true);
        status.setEllipsize(TextUtils.TruncateAt.END);
        status.setPadding(0, px(3), 0, 0);
        titles.addView(status);
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        expandBtn = new Glyph(c, Glyph.EXPAND, Main.TEXT);
        expandBtn.setBackground(round(Main.BTN, 12));
        expandBtn.setContentDescription(I18n.t("Ampliar"));
        expandBtn.setOnClickListener(new OnClickListener() { public void onClick(View v) { setExpanded(!expanded); } });
        head.addView(expandBtn, lp(px(36), px(36), px(6), 0));
        Glyph x = new Glyph(c, Glyph.CLOSE, Main.TEXT);
        x.setBackground(round(Main.BTN, 12));
        x.setContentDescription(I18n.t("Cerrar"));
        x.setOnClickListener(new OnClickListener() { public void onClick(View v) { close(); } });
        head.addView(x, lp(px(36), px(36), px(6), 0));
        col.addView(head, new LinearLayout.LayoutParams(-1, px(40)));

        body = new FrameLayout(c);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, 0, 1);
        bl.topMargin = px(10);
        col.addView(body, bl);
    }

    boolean isOpen() { return open; }
    boolean isExpanded() { return expanded; }

    void open() {
        if (open) { refresh(); return; }
        open = true;
        animating = true;
        blur.setImageDrawable(null);
        blur.setAlpha(0f); dim.setAlpha(0f);
        setVisibility(VISIBLE);
        shape = "";
        refresh();
        float from = (left ? -1 : 1) * (sheetWidth() + px(30));
        sheet.setTranslationX(from);
        sheet.animate().translationX(0).setDuration(240).setInterpolator(new DecelerateInterpolator(1.6f)).withLayer()
            .withEndAction(new Runnable() { public void run() { post(new Runnable() { public void run() {
                animating = false;
                if (!open) return;
                takeShot();                                   // como el panel del vehículo: el difuminado entra después
                blur.animate().alpha(1f).setDuration(200).start();
                refresh();                                    // ahora sí se pone el video (la animación queda liviana)
            }}); }}).start();
        dim.animate().alpha(1f).setDuration(240).start();
    }

    void close() {
        if (!open) return;
        open = false;
        removeSurface();
        float to = (left ? -1 : 1) * (sheetWidth() + px(30));
        sheet.animate().translationX(to).setDuration(200).setInterpolator(new DecelerateInterpolator()).withLayer().start();
        dim.animate().alpha(0f).setDuration(200).start();
        blur.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() { public void run() { finishClose(); } }).start();
    }

    void closeNow() {
        if (!open) return;
        open = false;
        removeSurface();
        finishClose();
    }

    private void finishClose() {
        setVisibility(GONE);
        expanded = false;
        blur.setImageDrawable(null);
        if (shot != null) { shot.recycle(); shot = null; }
        host.onClosed();
    }

    void setExpanded(boolean e) {
        if (expanded == e) return;
        expanded = e;
        refresh();
    }

    private float sheetWidth() {
        LayoutParams lp = (LayoutParams) sheet.getLayoutParams();
        return lp.width > 0 ? lp.width : boardW * k;
    }

    // ───────────────────────── estado ─────────────────────────

    /** Lee el estado del receptor y acomoda el panel (forma, textos, video). */
    void refresh() {
        if (!open) return;
        LinkServer srv = LinkServer.get();
        boolean conn = srv != null && srv.state == LinkServer.CONNECTED;
        int vw = conn ? srv.videoW : 0, vh = conn ? srv.videoH : 0;
        String sh = (conn ? "c" + vw + "x" + vh : "i") + expanded + Main.LIGHT;
        if (!sh.equals(shape)) { shape = sh; layoutFor(conn, vw, vh); }
        if (conn) {
            title.setText(I18n.t("Celular"));
            String st = I18n.t("Conectado") + " · " + srv.device;
            if (srv.rttMs >= 0) st += " · " + srv.rttMs + " ms";
            status.setText(st);
            status.setTextColor(ObdDialogs.GOOD);
            boolean pic = srv.hasPicture();
            if (waitTv != null) waitTv.setVisibility(pic ? GONE : VISIBLE);
            if (surface == null && !animating && vw > 0) addSurface(vw, vh);
        } else {
            removeSurface();
            title.setText(I18n.t("Pantalla del celular"));
            String err = srv != null ? srv.error : null;
            status.setText(err != null ? I18n.t(err) : srv == null ? I18n.t("Apagada en Ajustes → Conexión") : I18n.t("Buscando celulares en la red…"));
            status.setTextColor(err != null ? ObdDialogs.DANGER : Main.MUTED);
        }
        expandBtn.setVisibility(conn ? VISIBLE : GONE);
        expandBtn.setType(expanded ? Glyph.SHRINK : Glyph.EXPAND);
    }

    private void layoutFor(boolean conn, int vw, int vh) {
        float W = boardW, H = boardH, m = expanded ? 0 : 14, pad = 12, head = 40, gap = 10;
        float sw;
        body.removeAllViews();
        removeSurface();
        videoBox = null; waitTv = null; idleView = null;
        if (!conn) {
            sw = narrow ? W * 0.92f : Math.min(620, W * 0.64f);
            idleView = buildIdle(sw - pad * 2);
            body.addView(idleView, new LayoutParams(-1, -1));
        } else {
            float availH = H - m * 2 - pad * 2 - head - gap;
            float a = vw > 0 && vh > 0 ? vw / (float) vh : 9 / 19.5f;
            float bw, bh;
            if (expanded) {
                sw = W;
                bw = W - pad * 2; bh = bw / a;
                if (bh > availH) { bh = availH; bw = bh * a; }
            } else if (a < 1) {                                // celular en vertical: angosto y alto
                bh = availH; bw = bh * a;
                float maxW = W * (narrow ? 0.92f : 0.6f) - pad * 2;
                if (bw > maxW) { bw = maxW; bh = bw / a; }
                sw = Math.max(300, bw + pad * 2);
            } else {                                           // en horizontal: ancho
                sw = W * (narrow ? 0.94f : 0.78f);
                bw = sw - pad * 2; bh = bw / a;
                if (bh > availH) { bh = availH; bw = bh * a; }
            }
            videoBox = new FrameLayout(getContext());
            videoBox.setBackgroundColor(0xFF000000);
            waitTv = tv(I18n.t("Conectando…"), 14, 0xFFC5C8CE, false);
            waitTv.setGravity(Gravity.CENTER);
            videoBox.addView(waitTv, new LayoutParams(-1, -1));
            // esquinas redondeadas: se tapan con el color del panel (encima del video)
            videoBox.addView(new Corners(getContext(), expanded ? 0xFF000000 : sheetColor(), px(16)), new LayoutParams(-1, -1));
            LayoutParams vl = new LayoutParams(px(bw), px(bh));
            vl.gravity = Gravity.CENTER_HORIZONTAL | (expanded ? Gravity.CENTER_VERTICAL : Gravity.TOP);
            body.addView(videoBox, vl);
        }
        LayoutParams sl = (LayoutParams) sheet.getLayoutParams();
        sl.width = expanded ? -1 : px(sw);
        sl.height = -1;
        sl.gravity = left ? Gravity.LEFT : Gravity.RIGHT;
        sl.topMargin = sl.bottomMargin = px(m);
        sl.leftMargin = left ? px(m) : 0;
        sl.rightMargin = left ? 0 : px(m);
        sheet.setLayoutParams(sl);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(expanded ? 0xFF000000 : sheetColor());
        bg.setCornerRadius(expanded ? 0 : px(24));
        if (!expanded) bg.setStroke(Math.max(1, px(1)), Main.LIGHT ? 0x14000000 : 0x1FFFFFFF);
        sheet.setBackground(bg);
        title.setTextColor(expanded ? 0xFFF2F3F5 : Main.TEXT);
    }

    private static int sheetColor() { return Main.CARD | 0xFF000000; }

    private void addSurface(int vw, int vh) {
        if (videoBox == null) return;
        surface = new TextureView(getContext());
        fixedW = vw; fixedH = vh;
        surface.setSurfaceTextureListener(this);
        videoBox.addView(surface, 0, new LayoutParams(-1, -1));
    }

    private void removeSurface() {
        if (surface == null) return;
        TextureView t = surface;
        surface = null;
        LinkServer srv = LinkServer.get();
        if (srv != null) srv.setSurface(null, 0, 0);
        t.setSurfaceTextureListener(null);
        if (t.getParent() != null) ((FrameLayout) t.getParent()).removeView(t);
        if (out != null) { out.release(); out = null; }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        if (surface == null || st != surface.getSurfaceTexture()) return;
        st.setDefaultBufferSize(fixedW, fixedH);          // el decodificador escribe del tamaño del video; el TextureView escala
        if (out != null) out.release();
        out = new Surface(st);
        LinkServer srv = LinkServer.get();
        if (srv != null) srv.setSurface(out, fixedW, fixedH);
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        LinkServer srv = LinkServer.get();
        if (srv != null) srv.setSurface(null, 0, 0);
        if (out != null) { out.release(); out = null; }
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }

    // ───────────────────────── sin celular: cómo conectar ─────────────────────────

    private View buildIdle(float w) {
        Context c = getContext();
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView sub = tv(I18n.t("Mira y usa tu celular aquí: mapas, música o la app que quieras"), 13, Main.MUTED, false);
        sub.setSingleLine(false);
        box.addView(sub);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(narrow ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        LinearLayout steps = new LinearLayout(c);
        steps.setOrientation(LinearLayout.VERTICAL);
        String[][] st = {
            {"Instala StradaOS Link", "En tu celular Android (5 o más nuevo): escanea el código o entra a la página de StradaOS."},
            {"Conecta los dos a la misma red", "Lo más fácil: la pantalla se conecta al punto de acceso (hotspot) del celular."},
            {"Toca «Transmitir» en el celular", "Android te pide permiso cada vez. El sonido sigue por el Bluetooth del carro."},
        };
        for (int i = 0; i < st.length; i++) {
            LinearLayout card = new LinearLayout(c);
            card.setPadding(px(12), px(10), px(12), px(10));
            card.setBackground(round(Main.LIGHT ? 0x0A000000 : 0x0FFFFFFF, 14));
            TextView n = tv(String.valueOf(i + 1), 14, 0xFFFFFFFF, true);
            n.setGravity(Gravity.CENTER);
            n.setBackground(round(Main.RED, 14));
            card.addView(n, new LinearLayout.LayoutParams(px(28), px(28)));
            LinearLayout t = new LinearLayout(c);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(px(12), 0, 0, 0);
            TextView h = tv(I18n.t(st[i][0]), 15, Main.TEXT, true);
            h.setSingleLine(false);
            t.addView(h);
            TextView d = tv(I18n.t(st[i][1]), 13, Main.SOFT, false);
            d.setSingleLine(false);
            d.setPadding(0, px(3), 0, 0);
            t.addView(d);
            card.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, -2);
            cl.topMargin = px(i == 0 ? 0 : 8);
            steps.addView(card, cl);
        }
        LinearLayout.LayoutParams stl = narrow ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1);
        row.addView(steps, stl);

        LinearLayout qrCol = new LinearLayout(c);
        qrCol.setOrientation(LinearLayout.VERTICAL);
        qrCol.setGravity(Gravity.CENTER_HORIZONTAL);
        ImageView qr = new ImageView(c);
        int q = px(narrow ? 170 : 150);
        try { qr.setImageBitmap(host.qr(DOWNLOAD_URL, q)); } catch (Throwable ignored) { }
        qr.setBackground(round(0xFFFFFFFF, 14));
        qr.setPadding(px(6), px(6), px(6), px(6));
        qrCol.addView(qr, new LinearLayout.LayoutParams(q + px(12), q + px(12)));
        List<String> ips = Link.localIps();
        TextView ip = tv(ips.isEmpty() ? I18n.t("Sin red: conecta la pantalla al Wi-Fi") : I18n.f("Esta pantalla: %s", TextUtils.join(", ", ips)), 12, Main.MUTED, false);
        ip.setSingleLine(false);
        ip.setGravity(Gravity.CENTER);
        ip.setPadding(0, px(8), 0, 0);
        qrCol.addView(ip, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams ql = narrow ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(px(178), -2);
        if (narrow) ql.topMargin = px(14); else ql.leftMargin = px(16);
        row.addView(qrCol, ql);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = px(12);
        box.addView(row, rl);

        TextView note = tv(I18n.t("iPhone: por ahora no. Con iPhone usa CarPlay (adaptador); con Android también puedes usar Android Auto."), 12, Main.MUTED, false);
        note.setSingleLine(false);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
        nl.topMargin = px(12);
        box.addView(note, nl);
        TextView set = tv(I18n.t("Ajustes de la pantalla del celular") + "  ›", 13, Main.RED, true);
        set.setPadding(0, px(10), 0, px(4));
        set.setOnClickListener(new OnClickListener() { public void onClick(View v) { closeNow(); host.openSettings(); } });
        box.addView(set);
        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(box);
        return sv;
    }

    // ───────────────────────── fondo difuminado ─────────────────────────

    private void takeShot() {
        View b = host.backdrop();
        if (b == null || b.getWidth() <= 0) return;
        try {
            int f = 6;
            int w = Math.max(1, b.getWidth() / f), h = Math.max(1, b.getHeight() / f);
            Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            cv.drawColor(Main.BG);
            cv.scale(1f / f, 1f / f);
            int vis = getVisibility();
            if (b != this) setVisibility(INVISIBLE);
            try { b.draw(cv); } finally { setVisibility(vis); }
            VehiclePanel.boxBlur(bm, 3);
            VehiclePanel.boxBlur(bm, 3);
            VehiclePanel.boxBlur(bm, 3);
            shot = bm;
            blur.setImageBitmap(bm);
        } catch (Throwable t) {
            blur.setImageDrawable(null);
            blur.setBackgroundColor(Main.BG);
        }
    }

    // ───────────────────────── piezas ─────────────────────────

    private int px(float v) { return Math.round(v * k); }

    private TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k * Main.FONT);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable round(int color, float r) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(r));
        return d;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.leftMargin = l; p.topMargin = t;
        return p;
    }

    /** Tapa las cuatro esquinas de un rectángulo con un color, para que se vea redondeado. */
    private static class Corners extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float r;
        Corners(Context c, int color, float r) { super(c); p.setColor(color); this.r = r; }
        @Override protected void onDraw(Canvas c) {
            if (r <= 0) return;
            float w = getWidth(), h = getHeight();
            path.reset();
            path.setFillType(Path.FillType.EVEN_ODD);
            path.addRect(0, 0, w, h, Path.Direction.CW);
            path.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
            c.drawPath(path, p);
        }
    }

    /** Íconos dibujados (celular, ampliar, achicar, cerrar): nítidos en cualquier tamaño, sin imágenes. */
    static class Glyph extends View {
        static final int PHONE = 0, EXPAND = 1, SHRINK = 2, CLOSE = 3;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int type;
        Glyph(Context c, int type, int color) {
            super(c);
            this.type = type;
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        void setType(int t) { if (t != type) { type = t; invalidate(); } }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h), cx = w / 2, cy = h / 2, u = s / 24f;
            p.setStrokeWidth(2 * u);
            if (type == PHONE) {
                c.drawRoundRect(new RectF(cx - 5.5f * u, cy - 9 * u, cx + 5.5f * u, cy + 9 * u), 2.5f * u, 2.5f * u, p);
                c.drawLine(cx - 1.2f * u, cy + 5.5f * u, cx + 1.2f * u, cy + 5.5f * u, p);
            } else if (type == CLOSE) {
                c.drawLine(cx - 5 * u, cy - 5 * u, cx + 5 * u, cy + 5 * u, p);
                c.drawLine(cx + 5 * u, cy - 5 * u, cx - 5 * u, cy + 5 * u, p);
            } else {
                float a = 7 * u, b = 3.5f * u;
                boolean out = type == EXPAND;
                for (int i = 0; i < 4; i++) {
                    float sx = i % 2 == 0 ? -1 : 1, sy = i < 2 ? -1 : 1;
                    float x = cx + sx * a, y = cy + sy * a;
                    // EXPAND: esquinas hacia afuera; SHRINK: hacia adentro
                    float dx = out ? -sx * b : sx * b, dy = out ? -sy * b : sy * b;
                    if (!out) { x = cx + sx * (a - b); y = cy + sy * (a - b); }
                    c.drawLine(x, y, x + dx, y, p);
                    c.drawLine(x, y, x, y + dy, p);
                }
            }
        }
    }

    /** Pestaña del borde: abre el panel con un toque o deslizando; un punto verde cuando hay un celular conectado. */
    static class Handle extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean left;
        private final float k;
        private final RectF r = new RectF();
        boolean connected;

        Handle(Context c, float scale, boolean left, final Runnable open) {
            super(c);
            this.k = scale;
            this.left = left;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(1.6f * scale);
            setContentDescription(I18n.t("Pantalla del celular"));
            setOnTouchListener(new OnTouchListener() {
                float x0; boolean fired;
                public boolean onTouch(View v, MotionEvent e) {
                    if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { x0 = e.getRawX(); fired = false; return true; }
                    if (e.getActionMasked() == MotionEvent.ACTION_MOVE && !fired) {
                        float dx = e.getRawX() - x0;
                        if ((Handle.this.left ? dx : -dx) > 20 * k) { fired = true; open.run(); }
                        return true;
                    }
                    if (e.getActionMasked() == MotionEvent.ACTION_UP && !fired) { open.run(); return true; }
                    return true;
                }
            });
        }

        void setConnected(boolean c) { if (c != connected) { connected = c; invalidate(); } }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), bw = 7 * k;
            float x = left ? 3 * k : w - bw - 3 * k;
            int col = Main.LIGHT ? 0x55000000 : 0x66FFFFFF;
            r.set(x, h * 0.34f, x + bw, h * 0.82f);
            p.setColor(col);
            c.drawRoundRect(r, bw / 2, bw / 2, p);
            // un celular chico encima de la barra: la distingue de la del vehículo
            float pw = 9 * k, ph = 14 * k, px0 = x + bw / 2 - pw / 2, py0 = h * 0.34f - ph - 6 * k;
            line.setColor(connected ? ObdDialogs.GOOD : col);
            c.drawRoundRect(new RectF(px0, py0, px0 + pw, py0 + ph), 2 * k, 2 * k, line);
        }
    }
}
