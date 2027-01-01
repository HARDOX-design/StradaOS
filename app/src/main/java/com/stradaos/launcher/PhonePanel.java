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
        /** r4: el difuminado tapa toda la pantalla (true) o se va a destapar (false): el inicio deja de dibujarse detrás. */
        void cover(boolean covered);
        /** 2.44 r2: tarjetas junto al video (clima, velocidad y accesos directos). */
        boolean cardsOn();
        Weather.Now weather();
        boolean mph();
        void openWeather();
        /** Ícono de la app del acceso n (null = vacío o la app ya no está instalada). */
        android.graphics.drawable.Drawable slotIcon(int slot);
        void openSlot(int slot);
        void pickSlot(int slot);
        void slotMenu(int slot);
        /** StradaOS Prueba: muestra la demora del decodificador en el estado. */
        boolean testBuild();
    }

    static final int SLOTS = 6;

    /** Dónde se baja StradaOS Link: en la versión de Play, su ficha de Play (la página tiene Ko-fi); si no, la página. */
    static final String DOWNLOAD_URL = Canal.PLAY ? Updates.LINK_PLAY_URL : Updates.SITE_URL + "#link";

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
    // tarjetas (2.44 r2)
    private Gauge gauge;
    private float speedV;
    private boolean speedOk;
    private FrameLayout wxCard, appsCard;
    private float wxW, wxH, appsW, appsH;
    // control táctil (2.45)
    private LinearLayout navRow;
    private Glyph rotBtn;
    private boolean rotLand;
    private TextView hintTv;
    private int touchId = -1;
    private float lastX, lastY;
    private boolean touchSent;
    /**
     * 2.46: un toque no manda movimientos hasta que el dedo se aleja más que el margen de Android (touch slop) del
     * punto donde bajó. Las pantallas táctiles finas (la tablet Huawei: ~24 mensajes por toque) reportan temblores
     * del dedo; cada tanda de movimientos es un tramo más del gesto en el celular y el «arriba» llegaba tarde: Android
     * lo tomaba como pulsación larga. Así un toque llega como «abajo» + «arriba» en el mismo punto, como en el Picanto.
     */
    private float downX, downY;
    private boolean dragging;
    private static final float NAV_H = 34, NAV_GAP = 8;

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
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    // 2.45: deslizar para cerrar solo desde la barra de arriba (el video ahora recibe toques)
                    if (e.getY() > px(12 + 40 + 8)) return false;
                    x0 = e.getRawX(); drag = false;
                }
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

    /** Diagnóstico (StradaOS Prueba): esconde el difuminado y el oscurecido detrás del panel. */
    void debugBackdrop(boolean show) {
        blur.setVisibility(show ? VISIBLE : INVISIBLE);
        dim.setVisibility(show ? VISIBLE : INVISIBLE);
    }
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
                // r4: con el difuminado puesto, el inicio no se dibuja detrás (Picanto, Android 4.2: los bordes de las
                // tarjetas del tema Cards se colaban encima del panel, como pasaba con los Ajustes)
                blur.animate().alpha(1f).setDuration(200).withEndAction(new Runnable() { public void run() {
                    if (open && shot != null) host.cover(true);
                }}).start();
                refresh();                                    // ahora sí se pone el video (la animación queda liviana)
            }}); }}).start();
        dim.animate().alpha(1f).setDuration(240).start();
    }

    void close() {
        if (!open) return;
        open = false;
        cancelTouch();
        host.cover(false);
        removeSurface();
        float to = (left ? -1 : 1) * (sheetWidth() + px(30));
        sheet.animate().translationX(to).setDuration(200).setInterpolator(new DecelerateInterpolator()).withLayer().start();
        dim.animate().alpha(0f).setDuration(200).start();
        blur.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() { public void run() { finishClose(); } }).start();
    }

    void closeNow() {
        if (!open) return;
        open = false;
        cancelTouch();
        host.cover(false);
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
        // r4: se repite en cada actualización (cada ~2 s con el celular conectado) por si el inicio se volvió a mostrar
        // (al cerrar los Ajustes o al reconstruirse el tema mientras el panel estaba abierto)
        if (!animating && shot != null && blur.getAlpha() >= 1f) host.cover(true);
        LinkServer srv = LinkServer.get();
        boolean conn = srv != null && srv.state == LinkServer.CONNECTED;
        int vw = conn ? srv.videoW : 0, vh = conn ? srv.videoH : 0;
        boolean nav = conn && (srv.touchCapable || srv.rotateCapable);
        String sh = (conn ? "c" + vw + "x" + vh : "i") + expanded + Main.LIGHT + host.cardsOn() + nav;
        if (!sh.equals(shape)) { shape = sh; layoutFor(conn, vw, vh); }
        if (conn) {
            title.setText(I18n.t("Celular"));
            String st = I18n.t("Conectado") + " · " + srv.device;
            if (srv.rttMs >= 0) st += " · " + srv.rttMs + " ms";
            if (host.testBuild()) {
                int dm = srv.decoderDelayMs();
                int fp = srv.decoderFps(), cu = srv.catchUps(), q = srv.decoderPending();
                // r8: «llegan/pedidos fps» y «cola» (cuadros dentro del decodificador; lo normal es 1-3)
                st += " · dec " + (dm >= 0 ? dm + " ms" : "…") + (srv.decoderFixed() ? "" : " (SPS orig.)")
                        + (fp >= 0 ? " · " + fp + "/" + srv.fpsTarget() + " fps" : "") + (q >= 0 ? " · cola " + q : "")
                        + (cu > 0 ? " · vac " + cu : "");
                // 2.45: control táctil (-1 = Link sin control, 0 sin activar, 1 listo, 2 no puede) y mensajes mandados
                if (srv.touchCapable) st += " · toque " + srv.control + "/" + srv.touchesSent;
            }
            status.setText(st);
            status.setTextColor(ObdDialogs.GOOD);
            boolean pic = srv.hasPicture();
            if (waitTv != null) waitTv.setVisibility(pic ? GONE : VISIBLE);
            if (surface == null && !animating && vw > 0) addSurface(vw, vh);
            if (navRow != null) {
                float a = srv.canTouch() ? 1f : 0.4f;
                for (int i = 0; i < navRow.getChildCount(); i++) {
                    View b = navRow.getChildAt(i);
                    b.setAlpha(b == rotBtn ? (srv.canRotate() ? 1f : 0.4f) : a);
                }
                boolean land = srv.landscape();
                if (rotBtn != null && land != rotLand) {
                    rotLand = land;
                    rotBtn.setBackground(round(land ? Main.RED : (expanded ? 0xFF2A2E37 : Main.BTN), 12));
                    rotBtn.setColor(land ? 0xFFFFFFFF : (expanded ? 0xFFF2F3F5 : Main.TEXT));
                }
            }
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
        float sw, fitH = -1;
        body.removeAllViews();
        removeSurface();
        videoBox = null; waitTv = null; idleView = null;
        gauge = null; wxCard = appsCard = null;
        navRow = null; hintTv = null; rotBtn = null; rotLand = false;
        cancelTouch();
        if (!conn) {
            sw = narrow ? W * 0.92f : Math.min(620, W * 0.64f);
            idleView = buildIdle(sw - pad * 2);
            body.addView(idleView, new LayoutParams(-1, -1));
        } else {
            float bodyH = H - m * 2 - pad * 2 - head - gap;
            // 2.45: con StradaOS Link 1.1+ va debajo del video la fila Atrás · Inicio · Recientes
            LinkServer srv0 = LinkServer.get();
            boolean nav = srv0 != null && (srv0.touchCapable || srv0.rotateCapable);
            float navH = nav ? NAV_H + NAV_GAP : 0;
            float availH = bodyH - navH;
            float a = vw > 0 && vh > 0 ? vw / (float) vh : 9 / 19.5f;
            // 2.44 r2: tarjetas al lado del video (celular en vertical) o debajo (en horizontal)
            boolean cards = !expanded && host.cardsOn();
            final float colW = 196, rowMin = 112;
            boolean side = false, bottom = false;
            float bw, bh;
            if (expanded) {
                sw = W;
                bw = W - pad * 2; bh = bw / a;
                if (bh > availH) { bh = availH; bw = bh * a; }
            } else if (a < 1) {                                // celular en vertical: angosto y alto
                bh = availH; bw = bh * a;
                float maxW = W * (narrow ? 0.92f : 0.6f) - pad * 2;
                if (bw > maxW) { bw = maxW; bh = bw / a; }
                if (cards && !narrow) {
                    side = true;
                    sw = bw + colW + gap + pad * 2;
                } else {
                    if (cards && availH - rowMin - gap > 200) {
                        bottom = true;
                        float maxH = availH - Math.max(rowMin, Math.min(150, availH * 0.24f)) - gap;
                        if (bh > maxH) { bh = maxH; bw = bh * a; }
                    }
                    sw = Math.max(300, bw + pad * 2);
                    if (bottom) sw = Math.max(sw, W * 0.92f);
                }
            } else {                                           // en horizontal: ancho
                sw = W * (narrow ? 0.94f : 0.78f);
                bw = sw - pad * 2; bh = bw / a;
                float maxH = cards ? availH - rowMin - gap : availH;
                if (bh > maxH) { bh = maxH; bw = bh * a; }
                bottom = cards && availH - bh - gap >= rowMin;
                // r3: sin tarjetas debajo, el panel toma solo el alto del video (antes quedaba un hueco vacío abajo)
                if (!bottom && !expanded) fitH = pad * 2 + head + gap + bh + navH;
            }
            videoBox = new FrameLayout(getContext());
            videoBox.setBackgroundColor(0xFF000000);
            waitTv = tv(I18n.t("Conectando…"), 14, 0xFFC5C8CE, false);
            waitTv.setGravity(Gravity.CENTER);
            videoBox.addView(waitTv, new LayoutParams(-1, -1));
            // esquinas redondeadas: se tapan con el color del panel (encima del video)
            videoBox.addView(new Corners(getContext(), expanded ? 0xFF000000 : sheetColor(), px(16)), new LayoutParams(-1, -1));
            hintTv = tv("", 12, 0xFFFFFFFF, false);
            hintTv.setSingleLine(false);
            hintTv.setGravity(Gravity.CENTER);
            hintTv.setPadding(px(12), px(8), px(12), px(8));
            hintTv.setBackground(round(0xD9000000, 12));
            hintTv.setVisibility(GONE);
            LayoutParams hl = new LayoutParams(-2, -2);
            hl.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
            hl.leftMargin = hl.rightMargin = hl.bottomMargin = px(10);
            videoBox.addView(hintTv, hl);
            videoBox.setOnTouchListener(new OnTouchListener() {
                public boolean onTouch(View v, MotionEvent e) { return videoTouch(v, e); }
            });
            // con el panel ampliado, el video y la fila de botones quedan centrados juntos
            float top = expanded ? Math.max(0, (bodyH - bh - navH) / 2) : 0;
            LayoutParams vl = new LayoutParams(px(bw), px(bh));
            if (side) vl.gravity = Gravity.TOP | (left ? Gravity.LEFT : Gravity.RIGHT);   // las tarjetas hacia el centro
            else vl.gravity = Gravity.CENTER_HORIZONTAL | Gravity.TOP;
            vl.topMargin = px(top);
            body.addView(videoBox, vl);
            if (nav) {
                float nw = Math.max(bw, 180);
                navRow = buildNav(nw, srv0.touchCapable, srv0.rotateCapable);
                LayoutParams nl = new LayoutParams(px(nw), px(NAV_H));
                nl.gravity = Gravity.TOP | (side ? (left ? Gravity.LEFT : Gravity.RIGHT) : Gravity.CENTER_HORIZONTAL);
                nl.topMargin = px(top + bh + NAV_GAP);
                body.addView(navRow, nl);
            }
            if (side) {
                View col = buildCards(true, colW, bh + navH);
                LayoutParams cl = new LayoutParams(px(colW), px(bh + navH));
                cl.gravity = Gravity.TOP | (left ? Gravity.RIGHT : Gravity.LEFT);
                body.addView(col, cl);
            } else if (bottom) {
                float rw = sw - pad * 2, rh = availH - bh - gap;
                View row = buildCards(false, rw, rh);
                LayoutParams rl = new LayoutParams(px(rw), px(rh));
                rl.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                body.addView(row, rl);
            }
        }
        LayoutParams sl = (LayoutParams) sheet.getLayoutParams();
        sl.width = expanded ? -1 : px(sw);
        sl.height = fitH > 0 ? px(fitH) : -1;
        sl.gravity = (left ? Gravity.LEFT : Gravity.RIGHT) | (fitH > 0 ? Gravity.CENTER_VERTICAL : 0);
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
        cancelTouch();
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

    // ───────────────────────── control táctil (2.45) ─────────────────────────

    /**
     * Toques sobre el video: se mandan al celular como fracción del cuadro de video (el video llena el recuadro, así
     * que no hay barras negras que quitar). Un solo dedo: el primero que toca. Si el celular aún no permite tocar,
     * se explica por qué en un aviso sobre el video.
     */
    private boolean videoTouch(View v, MotionEvent e) {
        LinkServer srv = LinkServer.get();
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            if (srv == null || srv.state != LinkServer.CONNECTED) return false;
            if (!srv.canTouch()) { showHint(touchHint(srv)); return true; }
            // girando el celular: el video viejo y el recuadro nuevo no coinciden todavía
            if (!srv.hasPicture() || fixedW != srv.videoW || fixedH != srv.videoH || v.getWidth() <= 0) return true;
            touchId = e.getPointerId(0);
            downX = e.getX(0);
            downY = e.getY(0);
            dragging = false;
            send(srv, v, Link.T_DOWN, downX, downY);
            touchSent = true;
            removeCallbacks(hold);
            postDelayed(hold, 150);
            return true;
        }
        if (touchId < 0 || srv == null) return true;
        int i = e.findPointerIndex(touchId);
        switch (act) {
            case MotionEvent.ACTION_MOVE:
                if (i < 0) break;
                if (!dragging) {
                    float dx = e.getX(i) - downX, dy = e.getY(i) - downY;
                    if (dx * dx + dy * dy < slop() * slop()) break;   // temblor del dedo: sigue siendo un toque
                    dragging = true;
                }
                send(srv, v, Link.T_MOVE, e.getX(i), e.getY(i));
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerId(e.getActionIndex()) != touchId) break;
                // fall through: se levantó el dedo que se seguía
            case MotionEvent.ACTION_UP:
                if (!dragging) send(srv, v, Link.T_UP, downX, downY);   // un toque: se suelta donde bajó
                else send(srv, v, Link.T_UP, i >= 0 ? e.getX(i) : lastX * v.getWidth(), i >= 0 ? e.getY(i) : lastY * v.getHeight());
                endTouch();
                break;
            case MotionEvent.ACTION_CANCEL:
                cancelTouch();
                break;
            default: break;
        }
        return true;
    }

    private float slopPx = -1;
    private float slop() {
        if (slopPx < 0) slopPx = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
        return slopPx;
    }

    private void send(LinkServer srv, View v, int action, float x, float y) {
        lastX = Math.max(0, Math.min(1, x / v.getWidth()));
        lastY = Math.max(0, Math.min(1, y / v.getHeight()));
        srv.touch(action, lastX, lastY, fixedW, fixedH);
        if (action == Link.T_MOVE) { removeCallbacks(hold); postDelayed(hold, 150); }
    }

    /**
     * Con el dedo quieto se repite la posición cada 150 ms: el celular sabe que el dedo sigue abajo (pulsación larga)
     * y los tiempos del gesto siguen a los reales.
     */
    private final Runnable hold = new Runnable() { public void run() {
        LinkServer srv = LinkServer.get();
        if (touchId < 0 || srv == null) return;
        srv.touch(Link.T_MOVE, lastX, lastY, fixedW, fixedH);
        postDelayed(this, 150);
    }};

    private void endTouch() {
        touchId = -1;
        touchSent = false;
        removeCallbacks(hold);
    }

    /** El panel se cerró o cambió de forma con el dedo abajo: el gesto se termina en el celular. */
    private void cancelTouch() {
        if (touchId >= 0 && touchSent) {
            LinkServer srv = LinkServer.get();
            if (srv != null) srv.touch(Link.T_CANCEL, lastX, lastY, fixedW, fixedH);
        }
        endTouch();
    }

    private String touchHint(LinkServer srv) {
        if (!srv.touchCapable) return I18n.t("Actualiza StradaOS Link para tocar el celular desde aquí");
        if (srv.control == Link.CTRL_NO) return I18n.t("Tu celular necesita Android 7 o más nuevo para tocarlo desde aquí");
        return I18n.t("Para tocar el celular desde aquí, activa el control táctil en StradaOS Link");
    }

    private void showHint(String text) {
        final TextView t = hintTv;
        if (t == null) return;
        t.setText(text);
        t.setVisibility(VISIBLE);
        t.setAlpha(1f);
        t.animate().cancel();
        removeCallbacks(hideHint);
        postDelayed(hideHint, 3500);
    }

    private final Runnable hideHint = new Runnable() { public void run() {
        final TextView t = hintTv;
        if (t != null) t.animate().alpha(0f).setDuration(250).withEndAction(new Runnable() { public void run() { t.setVisibility(GONE); } }).start();
    }};

    /** Fila de botones del celular: Atrás · Inicio · Recientes (con el control táctil) y Girar (r2). */
    private LinearLayout buildNav(float w, boolean keysOn, boolean rotOn) {
        Context c = getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        int n = (keysOn ? 3 : 0) + (rotOn ? 1 : 0);
        float gap = 10, bw = Math.max(38, Math.min(56, (w - gap * (n - 1)) / n));
        if (bw * n + gap * (n - 1) > w) gap = 6;
        int col = expanded ? 0xFFF2F3F5 : Main.TEXT;
        int[] types = {Glyph.BACK, Glyph.HOME, Glyph.RECENTS};
        final int[] keys = {Link.K_BACK, Link.K_HOME, Link.K_RECENTS};
        String[] names = {"Atrás", "Inicio", "Recientes"};
        for (int i = 0; keysOn && i < 3; i++) {
            final int key = keys[i];
            Glyph g = new Glyph(c, types[i], col);
            g.setBackground(round(expanded ? 0xFF2A2E37 : Main.BTN, 12));
            g.setContentDescription(I18n.t(names[i]));
            g.setOnClickListener(new OnClickListener() { public void onClick(View v) { navKey(key); } });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(bw), px(NAV_H));
            if (row.getChildCount() > 0) l.leftMargin = px(gap);
            row.addView(g, l);
        }
        if (rotOn) {
            rotBtn = new Glyph(c, Glyph.ROTATE, col);
            rotBtn.setBackground(round(expanded ? 0xFF2A2E37 : Main.BTN, 12));
            rotBtn.setContentDescription(I18n.t("Girar el celular"));
            rotBtn.setOnClickListener(new OnClickListener() { public void onClick(View v) { rotateTap(); } });
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(bw), px(NAV_H));
            if (row.getChildCount() > 0) l.leftMargin = px(gap);
            row.addView(rotBtn, l);
        }
        return row;
    }

    /** r2: pone el celular en horizontal (se ve más grande) o lo deja como estaba. */
    private void rotateTap() {
        LinkServer srv = LinkServer.get();
        if (srv == null || srv.state != LinkServer.CONNECTED) return;
        if (!srv.canRotate()) {
            showHint(I18n.t("Para girar el celular desde aquí, permite «Mostrar sobre otras apps» en StradaOS Link"));
            return;
        }
        boolean land = !srv.landscape();
        srv.rotate(land);
        showHint(I18n.t(land ? "Celular en horizontal: las apps que solo funcionan en vertical pueden verse raras" : "Celular como estaba"));
    }

    private void navKey(int key) {
        LinkServer srv = LinkServer.get();
        if (srv == null || srv.state != LinkServer.CONNECTED) return;
        if (!srv.canTouch()) { showHint(touchHint(srv)); return; }
        srv.key(key);
    }

    /** Pruebas: un toque (o arrastre) de verdad sobre el video, en fracciones del recuadro (pasa por videoTouch). */
    void debugTouch(float x1, float y1, float x2, float y2) {
        final View v = videoBox;
        if (v == null || v.getWidth() <= 0) return;
        final float w = v.getWidth(), h = v.getHeight();
        final long t0 = android.os.SystemClock.uptimeMillis();
        final float ax = x1 * w, ay = y1 * h, bx = x2 * w, by = y2 * h;
        MotionEvent d = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, ax, ay, 0);
        v.dispatchTouchEvent(d);
        d.recycle();
        final int steps = (ax == bx && ay == by) ? 0 : 8;
        for (int i = 1; i <= steps + 1; i++) {
            final int k = i;
            postDelayed(new Runnable() { public void run() {
                long t = android.os.SystemClock.uptimeMillis();
                float f = steps == 0 ? 1 : Math.min(1f, k / (float) steps);
                boolean up = k == steps + 1;
                MotionEvent m = MotionEvent.obtain(t0, t, up ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE,
                        ax + (bx - ax) * f, ay + (by - ay) * f, 0);
                v.dispatchTouchEvent(m);
                m.recycle();
            }}, steps == 0 ? 80 : 30L * k);
        }
    }

    /** Pruebas: toca el botón n de la fila (0 Atrás, 1 Inicio, 2 Recientes, 3 Girar). */
    void debugNav(int n) {
        if (navRow != null && n >= 0 && n < navRow.getChildCount()) navRow.getChildAt(n).performClick();
    }

    // ───────────────────────── tarjetas: clima, velocidad y accesos (2.44 r2) ─────────────────────────

    /** column = al lado del video (de arriba abajo: clima, velocidad, accesos); si no, en fila debajo del video. */
    private View buildCards(boolean column, float w, float h) {
        Context c = getContext();
        FrameLayout box = new FrameLayout(c);
        float g = 10;
        float wxx, wxy, spx, spy, spw, sph, apx, apy;
        if (column) {
            appsW = w;
            float tile = (w - 20 - 12) / 3f;
            appsH = tile * 2 + 6 + 20;
            wxW = w;
            wxH = h >= 420 ? Math.min(168, Math.max(128, h * 0.31f)) : 0;
            spw = w; sph = h - appsH - wxH - g * (wxH > 0 ? 2 : 1);
            if (sph < 110) { wxH = 0; sph = h - appsH - g; }
            wxx = 0; wxy = 0;
            spx = 0; spy = wxH > 0 ? wxH + g : 0;
            apx = 0; apy = h - appsH;
        } else {
            appsH = h;
            float tile = Math.min(64, (h - 20 - 6) / 2f);
            appsW = tile * 3 + 12 + 20;
            sph = h; spw = Math.min(h * 1.25f, w * 0.28f);
            wxW = w - appsW - spw - g * 2; wxH = h;
            if (wxW < 150) { wxW = 0; spw = w - appsW - g; }
            wxx = 0; wxy = 0;
            spx = wxW > 0 ? wxW + g : 0; spy = 0;
            apx = w - appsW; apy = 0;
        }
        if (wxW > 0 && wxH > 0) {
            wxCard = card(c);
            wxCard.setOnClickListener(new OnClickListener() { public void onClick(View v) { host.openWeather(); } });
            box.addView(wxCard, at(wxx, wxy, wxW, wxH));
            fillWeather();
        }
        FrameLayout sp = card(c);
        gauge = new Gauge(c, k);
        gauge.setColors(Main.RED, Main.TEXT, Main.SOFT);
        gauge.setUnit(host.mph());
        gauge.setNumber(true);                           // «Mixto»: aguja y el número en el centro
        float gs = Math.min(spw, sph) - 12;
        LayoutParams gl = new LayoutParams(px(gs), px(gs));
        gl.gravity = Gravity.CENTER;
        sp.addView(gauge, gl);
        gauge.setSpeed(speedV, speedOk);
        box.addView(sp, at(spx, spy, spw, sph));
        appsCard = card(c);
        box.addView(appsCard, at(apx, apy, appsW, appsH));
        fillApps();
        return box;
    }

    private FrameLayout card(Context c) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(round(Main.LIGHT ? 0x10000000 : 0x0FFFFFFF, 16));     // r3: más visible en el tema claro
        return f;
    }

    private LayoutParams at(float x, float y, float w, float h) {
        LayoutParams l = new LayoutParams(px(w), px(h));
        l.gravity = Gravity.LEFT | Gravity.TOP;
        l.leftMargin = px(x); l.topMargin = px(y);
        return l;
    }

    /** Velocidad para el velocímetro de la tarjeta (ya convertida a km/h o mph). */
    void setSpeed(float v, boolean ok) {
        speedV = v; speedOk = ok;
        if (gauge != null) gauge.setSpeed(v, ok);
    }

    /** El clima o los accesos cambiaron. */
    void refreshCards() {
        if (gauge != null) gauge.setUnit(host.mph());
        fillWeather();
        fillApps();
    }

    private void fillWeather() {
        final FrameLayout card = wxCard;
        if (card == null) return;
        card.removeAllViews();
        Context c = getContext();
        Weather.Now n = host.weather();
        float w = wxW, h = wxH, p = 12;
        boolean wide = w >= h * 2.1f;
        float lw = wide ? w * 0.5f : w;
        float is = Math.min(40, h * 0.27f), ts = Math.min(36, Math.max(24, h * 0.24f));
        Faro.Icon ic = new Faro.Icon(c, n != null ? Faro.weatherIcon(n.code, n.day) : Faro.I_CLOUD, Main.TEXT);
        ic.setStroke(1.4f);
        card.addView(ic, at(p, p, is, is));
        TextView t = tv(n != null ? I18n.integer(Math.round(n.temp)) + "°" + (n.unit != null ? n.unit : "") : "--°", ts, Main.TEXT, false);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, ts * k);
        t.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        t.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        t.setSingleLine(true);
        card.addView(t, at(p + is + 4, p - 2, lw - p * 2 - is - 4, Math.max(is, ts * 1.15f)));
        float y = p + Math.max(is, ts * 1.15f) + 4;
        TextView d = tv(n != null ? I18n.t(Weather.describe(n.code)) : I18n.t("Cargando…"), 12, Main.MUTED, false);
        d.setSingleLine(true);
        d.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(d, at(p, y, lw - p * 2, 16));
        y += 20;
        if (n == null) return;
        String extra = "";
        if (!Double.isNaN(n.wind)) extra = I18n.t("Viento " + I18n.integer(Math.round(n.wind)) + " " + n.windUnit);
        if (n.humidity >= 0) extra += (extra.length() > 0 ? " · " : "") + I18n.t("Humedad " + I18n.integer(n.humidity) + "%");
        if (extra.length() > 0 && y + 16 <= h - p + 2) {
            TextView e = tv(extra, 11, Main.SOFT, false);
            e.setSingleLine(true);
            e.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(e, at(p, wide ? h - p - 14 : y, lw - p * 2, 15));
            if (!wide) y += 19;
        }
        // próximos días: a la derecha si la tarjeta es ancha; si no, debajo mientras quepan
        float dx = wide ? lw + 4 : p, dw = wide ? w - lw - 4 - p : w - p * 2, dy = wide ? p : y + 2;
        int rows = (int) ((h - p - dy) / 19);
        rows = Math.max(0, Math.min(wide ? 4 : 3, rows));
        java.text.SimpleDateFormat in = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        String todayIso = in.format(new java.util.Date());
        for (int i = 0, shown = 0; i < n.days.size() && shown < rows; i++) {
            Weather.Day dd = n.days.get(i);
            if (dd.date == null || dd.date.compareTo(todayIso) <= 0) continue;
            String name;
            try {
                name = I18n.sdf("EEE").format(in.parse(dd.date));
                name = name.substring(0, 1).toUpperCase(I18n.loc) + name.substring(1);
            } catch (Throwable e) { name = dd.date; }
            LinearLayout r = new LinearLayout(c);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(tv(name, 12, Main.MUTED, false), new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(tv(I18n.integer(Math.round(dd.hi)) + "°", 12, Main.TEXT, true));
            TextView lo = tv(I18n.integer(Math.round(dd.lo)) + "°", 12, Main.MUTED, false);
            lo.setGravity(Gravity.RIGHT);
            lo.setMinWidth(px(32));
            r.addView(lo);
            card.addView(r, at(dx, dy + shown * 19, dw, 18));
            shown++;
        }
    }

    private void fillApps() {
        final FrameLayout card = appsCard;
        if (card == null) return;
        card.removeAllViews();
        Context c = getContext();
        float p = 10, g = 6, w = appsW, h = appsH;
        int cols = 3, rows = 2;
        float tw = (w - p * 2 - g * (cols - 1)) / cols, th = (h - p * 2 - g * (rows - 1)) / rows;
        float t = Math.min(tw, th);
        float ox = (w - (t * cols + g * (cols - 1))) / 2, oy = (h - (t * rows + g * (rows - 1))) / 2;
        for (int i = 0; i < SLOTS; i++) {
            final int slot = i;
            android.graphics.drawable.Drawable d = host.slotIcon(i);
            FrameLayout tile = new FrameLayout(c);
            tile.setBackground(round(Main.LIGHT ? 0x14000000 : 0x14FFFFFF, 12));
            float isz = t * (d != null ? 0.66f : 0.4f);
            View iv;
            if (d != null) {
                ImageView im = new ImageView(c);
                im.setImageDrawable(d);
                im.setScaleType(ImageView.ScaleType.FIT_CENTER);
                iv = im;
                tile.setOnClickListener(new OnClickListener() { public void onClick(View v) { host.openSlot(slot); } });
                tile.setOnLongClickListener(new OnLongClickListener() { public boolean onLongClick(View v) { host.slotMenu(slot); return true; } });
            } else {
                iv = new Faro.Icon(c, Faro.I_PLUS, Main.MUTED);
                tile.setContentDescription(I18n.t("Acceso directo"));
                tile.setOnClickListener(new OnClickListener() { public void onClick(View v) { host.pickSlot(slot); } });
            }
            LayoutParams il = new LayoutParams(px(isz), px(isz));
            il.gravity = Gravity.CENTER;
            tile.addView(iv, il);
            card.addView(tile, at(ox + (i % cols) * (t + g), oy + (i / cols) * (t + g), t, t));
        }
    }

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
            {"Instala StradaOS Link", Canal.PLAY ? "En tu celular Android (5 o más nuevo): escanea el código o búscala en Google Play."
                : "En tu celular Android (5 o más nuevo): escanea el código o entra a la página de StradaOS."},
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
        LinkServer ls = LinkServer.get();
        if (host.testBuild() && ls != null && ls.decError != null) {      // StradaOS Prueba: por qué no se vio el video
            TextView de = tv("Decodificador: " + ls.decError + " · Android " + android.os.Build.VERSION.SDK_INT + " · "
                    + android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL, 11, ObdDialogs.DANGER, false);
            de.setSingleLine(false);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, -2);
            dl.topMargin = px(10);
            box.addView(de, dl);
        }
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
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k * Main.fontUi());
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
        static final int PHONE = 0, EXPAND = 1, SHRINK = 2, CLOSE = 3, BACK = 4, HOME = 5, RECENTS = 6, ROTATE = 7;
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
        void setColor(int c) { p.setColor(c); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), s = Math.min(w, h), cx = w / 2, cy = h / 2, u = s / 24f;
            p.setStrokeWidth(2 * u);
            if (type == PHONE) {
                c.drawRoundRect(new RectF(cx - 5.5f * u, cy - 9 * u, cx + 5.5f * u, cy + 9 * u), 2.5f * u, 2.5f * u, p);
                c.drawLine(cx - 1.2f * u, cy + 5.5f * u, cx + 1.2f * u, cy + 5.5f * u, p);
            } else if (type == BACK) {                  // 2.45: botones del celular, como los de Android
                Path t = new Path();
                t.moveTo(cx + 4.5f * u, cy - 6 * u);
                t.lineTo(cx - 5 * u, cy);
                t.lineTo(cx + 4.5f * u, cy + 6 * u);
                t.close();
                c.drawPath(t, p);
            } else if (type == ROTATE) {                // celular inclinado con dos flechas que giran (como el ícono de Android)
                c.save();
                c.rotate(-45, cx, cy);
                c.drawRoundRect(new RectF(cx - 3.6f * u, cy - 6.5f * u, cx + 3.6f * u, cy + 6.5f * u), 1.4f * u, 1.4f * u, p);
                c.restore();
                arrowArc(c, cx, cy, 9.6f * u, 280, 55, u);
                arrowArc(c, cx, cy, 9.6f * u, 100, 55, u);
            } else if (type == HOME) {
                c.drawCircle(cx, cy, 6 * u, p);
            } else if (type == RECENTS) {
                c.drawRoundRect(new RectF(cx - 5.5f * u, cy - 5.5f * u, cx + 5.5f * u, cy + 5.5f * u), 1.5f * u, 1.5f * u, p);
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
        /** Arco de start a start+sweep grados (sentido del reloj) con la punta de flecha al final. */
        private void arrowArc(Canvas c, float cx, float cy, float r, float start, float sweep, float u) {
            c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), start, sweep, false, p);
            double a = Math.toRadians(start + sweep);
            float ex = cx + (float) (r * Math.cos(a)), ey = cy + (float) (r * Math.sin(a));
            double back = a - Math.PI / 2;                      // hacia atrás por la tangente
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                double d = back + sgn * Math.toRadians(40);
                c.drawLine(ex, ey, ex + (float) (2.6f * u * Math.cos(d)), ey + (float) (2.6f * u * Math.sin(d)), p);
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
