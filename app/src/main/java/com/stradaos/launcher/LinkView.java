package com.stradaos.launcher;

import android.content.Context;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * La pantalla del celular dentro de la ventana de un tema (Mirage Glass, 2.46): el video de StradaOS Link en un
 * TextureView, del tamaño del video y centrado en el recuadro, y los toques reenviados al celular igual que en el panel
 * del celular ({@link PhonePanel}): un dedo, en fracciones del cuadro de video, repitiendo la posición con el dedo
 * quieto. El panel no se toca: así lo que ya funciona sigue igual. Solo uno de los dos tiene la superficie del video a
 * la vez (LinkServer tiene una sola): Main suelta esta antes de abrir el panel y la vuelve a pedir al cerrarlo.
 */
final class LinkView extends FrameLayout implements TextureView.SurfaceTextureListener {

    private final float k;
    private final FrameLayout box;
    private final TextView waitTv, hintTv;
    private TextureView surface;
    private Surface out;
    private int fixedW, fixedH;
    private boolean active = true;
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

    LinkView(Context c, float scale) {
        super(c);
        k = scale;
        box = new FrameLayout(c);
        box.setBackgroundColor(0xFF000000);
        waitTv = new TextView(c);
        waitTv.setText(I18n.t("Conectando…"));
        waitTv.setTextColor(0xFFC5C8CE);
        waitTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14 * k);
        waitTv.setGravity(Gravity.CENTER);
        box.addView(waitTv, new LayoutParams(-1, -1));
        hintTv = new TextView(c);
        hintTv.setTextColor(0xFFFFFFFF);
        hintTv.setTextSize(TypedValue.COMPLEX_UNIT_PX, 12 * k);
        hintTv.setGravity(Gravity.CENTER);
        hintTv.setPadding(px(12), px(8), px(12), px(8));
        GradientDrawable hb = new GradientDrawable();
        hb.setColor(0xD9000000);
        hb.setCornerRadius(12 * k);
        hintTv.setBackground(hb);
        hintTv.setVisibility(GONE);
        LayoutParams hl = new LayoutParams(-2, -2);
        hl.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        hl.leftMargin = hl.rightMargin = hl.bottomMargin = px(10);
        box.addView(hintTv, hl);
        box.setOnTouchListener(new OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) { return videoTouch(v, e); }
        });
        addView(box, new LayoutParams(0, 0));
        setVisibility(GONE);
    }

    private int px(float dp) { return Math.round(dp * k); }

    /** false mientras el panel del celular tiene el video (Main lo abrió ampliado). */
    void setActive(boolean a) {
        if (active == a) return;
        active = a;
        refresh();
    }

    boolean showing() { return getVisibility() == VISIBLE && surface != null; }

    /** Lee el estado del receptor: con un celular conectado pone el video; si no, se esconde (se ve el mapa). */
    void refresh() {
        LinkServer srv = LinkServer.get();
        boolean conn = srv != null && srv.state == LinkServer.CONNECTED;
        if (!conn || !active) {
            removeSurface();
            setVisibility(conn ? INVISIBLE : GONE);
            return;
        }
        setVisibility(VISIBLE);
        int vw = srv.videoW, vh = srv.videoH;
        layoutBox(vw, vh);
        waitTv.setVisibility(srv.hasPicture() ? GONE : VISIBLE);
        if (vw > 0 && vh > 0 && (surface == null || vw != fixedW || vh != fixedH)) {
            removeSurface();
            addSurface(vw, vh);
        }
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        LinkServer srv = LinkServer.get();
        if (srv != null) post(new Runnable() { public void run() { LinkServer s2 = LinkServer.get(); if (s2 != null) layoutBox(s2.videoW, s2.videoH); } });
    }

    /** El recuadro del video: con la forma del video, lo más grande posible y centrado. */
    private void layoutBox(int vw, int vh) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float a = vw > 0 && vh > 0 ? vw / (float) vh : 9 / 19.5f;
        int bw = w, bh = Math.round(w / a);
        if (bh > h) { bh = h; bw = Math.round(h * a); }
        LayoutParams lp = (LayoutParams) box.getLayoutParams();
        if (lp.width == bw && lp.height == bh) return;
        cancelTouch();
        lp.width = bw;
        lp.height = bh;
        lp.gravity = Gravity.CENTER;
        box.setLayoutParams(lp);
    }

    /** Una vista encima del video (Mirage Glass: las esquinas redondas pintadas con el vidrio de la ventana). */
    void setOverlay(View v) {
        box.addView(v, new LayoutParams(-1, -1));
    }

    private void addSurface(int vw, int vh) {
        surface = new TextureView(getContext());
        fixedW = vw; fixedH = vh;
        surface.setSurfaceTextureListener(this);
        box.addView(surface, 0, new LayoutParams(-1, -1));
    }

    /** Suelta la superficie (el celular deja de mandar video si nadie más la pide). */
    void removeSurface() {
        cancelTouch();
        if (surface == null) return;
        TextureView t = surface;
        surface = null;
        LinkServer srv = LinkServer.get();
        if (srv != null && out != null) srv.setSurface(null, 0, 0);
        t.setSurfaceTextureListener(null);
        if (t.getParent() != null) ((FrameLayout) t.getParent()).removeView(t);
        if (out != null) { out.release(); out = null; }
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
        if (surface == null || st != surface.getSurfaceTexture()) return;
        st.setDefaultBufferSize(fixedW, fixedH);
        if (out != null) out.release();
        out = new Surface(st);
        LinkServer srv = LinkServer.get();
        if (srv != null) srv.setSurface(out, fixedW, fixedH);
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) { }

    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
        LinkServer srv = LinkServer.get();
        if (srv != null && out != null) srv.setSurface(null, 0, 0);
        if (out != null) { out.release(); out = null; }
        return true;
    }

    @Override public void onSurfaceTextureUpdated(SurfaceTexture st) { }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeSurface();
    }

    // ───────────── toques (los mismos del panel del celular) ─────────────

    private boolean videoTouch(View v, MotionEvent e) {
        LinkServer srv = LinkServer.get();
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            if (srv == null || srv.state != LinkServer.CONNECTED) return false;
            if (!srv.canTouch()) { showHint(touchHint(srv)); return true; }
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

    private void cancelTouch() {
        if (touchId >= 0 && touchSent) {
            LinkServer srv = LinkServer.get();
            if (srv != null) srv.touch(Link.T_CANCEL, lastX, lastY, fixedW, fixedH);
        }
        endTouch();
    }

    static String touchHint(LinkServer srv) {
        if (!srv.touchCapable) return I18n.t("Actualiza StradaOS Link para tocar el celular desde aquí");
        if (srv.control == Link.CTRL_NO) return I18n.t("Tu celular necesita Android 7 o más nuevo para tocarlo desde aquí");
        return I18n.t("Para tocar el celular desde aquí, activa el control táctil en StradaOS Link");
    }

    void showHint(String text) {
        hintTv.setText(text);
        hintTv.setVisibility(VISIBLE);
        hintTv.setAlpha(1f);
        hintTv.animate().cancel();
        removeCallbacks(hideHint);
        postDelayed(hideHint, 3500);
    }

    private final Runnable hideHint = new Runnable() { public void run() {
        hintTv.animate().alpha(0f).setDuration(250).withEndAction(new Runnable() { public void run() { hintTv.setVisibility(GONE); } }).start();
    }};

    /** Pruebas: un toque (o arrastre) de verdad sobre el video, en fracciones del recuadro (pasa por videoTouch). */
    void debugTouch(float x1, float y1, float x2, float y2) {
        final View v = box;
        if (v.getWidth() <= 0) return;
        final float w = v.getWidth(), h = v.getHeight();
        final long t0 = android.os.SystemClock.uptimeMillis();
        final float ax = x1 * w, ay = y1 * h, bx = x2 * w, by = y2 * h;
        MotionEvent d = MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, ax, ay, 0);
        v.dispatchTouchEvent(d);
        d.recycle();
        final int steps = (ax == bx && ay == by) ? 0 : 8;
        for (int i = 1; i <= steps + 1; i++) {
            final int n = i;
            postDelayed(new Runnable() { public void run() {
                long t = android.os.SystemClock.uptimeMillis();
                float f = steps == 0 ? 1 : Math.min(1f, n / (float) steps);
                boolean up = n == steps + 1;
                MotionEvent m = MotionEvent.obtain(t0, t, up ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE,
                        ax + (bx - ax) * f, ay + (by - ay) * f, 0);
                v.dispatchTouchEvent(m);
                m.recycle();
            }}, steps == 0 ? 80 : 30L * n);
        }
    }
}
