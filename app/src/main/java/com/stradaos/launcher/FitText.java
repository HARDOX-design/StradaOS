package com.stradaos.launcher;

import android.content.Context;
import android.util.TypedValue;
import android.widget.TextView;

/**
 * 2.63 (#194, #84): textos de los tamaños de letra nuevos («XXL» y «3XL»). Casi todas las tarjetas miden lo mismo que siempre, así que un
 * texto que no quepa con la letra nueva se achica lo justo, y nunca por debajo de como se veía con «XL», que era la más grande.
 * Con S, M, L y XL no se usa (Main.tv pone un TextView de los de siempre): esos tamaños quedan exactamente igual.
 */
final class FitText extends TextView {
    /** Cuánto se puede achicar: el tamaño de «XL» frente al elegido. */
    private final float floor;
    private float base;
    private boolean busy;

    FitText(Context c, float floor) {
        super(c);
        this.floor = floor;
    }

    @Override public void setTextSize(int unit, float size) {
        super.setTextSize(unit, size);
        if (!busy) base = getTextSize();
    }

    @Override public void requestLayout() { if (!busy) super.requestLayout(); }

    /** El alto que pide una línea con el tamaño elegido, con sus márgenes. */
    float tall() {
        android.text.TextPaint p = new android.text.TextPaint(getPaint());
        p.setTextSize(base);
        android.graphics.Paint.FontMetrics m = p.getFontMetrics();
        return (m.descent - m.ascent) * 0.94f + getPaddingTop() + getPaddingBottom() + 1;
    }

    private void size(float px) {
        if (Math.abs(px - getTextSize()) < 0.5f) return;
        busy = true;
        super.setTextSize(TypedValue.COMPLEX_UNIT_PX, px);
        busy = false;
    }

    @Override protected void onMeasure(int ws, int hs) {
        if (base > 0) {
            float want = base;
            int wm = MeasureSpec.getMode(ws), hm = MeasureSpec.getMode(hs);
            if (hm != MeasureSpec.UNSPECIFIED) {
                float room = MeasureSpec.getSize(hs) - getCompoundPaddingTop() - getCompoundPaddingBottom();
                android.text.TextPaint p = new android.text.TextPaint(getPaint());
                p.setTextSize(base);
                android.graphics.Paint.FontMetrics m = p.getFontMetrics();
                float need = (m.descent - m.ascent) * 0.94f;      // los números y mayúsculas no usan todo el alto
                if (room > 0 && need > room) want = base * room / need;
            }
            // de una sola línea: que quepa a lo ancho antes de cortarse con «…»
            if (wm != MeasureSpec.UNSPECIFIED && getTransformationMethod() instanceof android.text.method.SingleLineTransformationMethod) {
                float room = MeasureSpec.getSize(ws) - getCompoundPaddingLeft() - getCompoundPaddingRight();
                android.text.TextPaint p = new android.text.TextPaint(getPaint());
                p.setTextSize(want);
                float need = android.text.Layout.getDesiredWidth(getText(), p) + 1;
                if (room > 0 && need > room) want = want * room / need;
            }
            size(Math.max(want, base * floor));
        }
        super.onMeasure(ws, hs);
    }
}
