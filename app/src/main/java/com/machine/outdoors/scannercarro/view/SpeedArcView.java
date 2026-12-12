package com.machine.outdoors.scannercarro.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import java.util.Locale;

/** Velocidad grande con unidad y un arco inferior (panel "VELOCIDAD ACTUAL" del mapa). */
public class SpeedArcView extends View {

    private float value = Float.NaN;
    private float max = 160f;
    private final Paint valuePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();

    private static final float START = 125f;
    private static final float SWEEP = 70f;

    public SpeedArcView(Context c) {
        this(c, null);
    }

    public SpeedArcView(Context c, AttributeSet a) {
        super(c, a);
        float d = getResources().getDisplayMetrics().density;
        valuePaint.setColor(Color.parseColor("#F1F3F6"));
        valuePaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        valuePaint.setTextAlign(Paint.Align.CENTER);
        unitPaint.setColor(Color.parseColor("#C2C9D2"));
        unitPaint.setTextAlign(Paint.Align.CENTER);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(Color.parseColor("#262D36"));
        track.setStrokeWidth(5 * d);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(Color.parseColor("#3DD56D"));
        arc.setStrokeWidth(5 * d);
        glow.setStyle(Paint.Style.STROKE);
        glow.setStrokeCap(Paint.Cap.ROUND);
        glow.setColor(Color.argb(60, 61, 213, 109));
        glow.setStrokeWidth(12 * d);
    }

    public void setValue(float kmh) {
        value = kmh;
        invalidate();
    }

    public void setMax(float max) {
        this.max = max;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        boolean ok = !Float.isNaN(value);

        float vs = Math.min(h * 0.46f, w * 0.30f);
        valuePaint.setTextSize(vs);
        unitPaint.setTextSize(Math.max(10 * d, vs * 0.26f));
        float baseline = vs * 0.92f;
        c.drawText(ok ? String.format(Locale.US, "%.0f", value) : "--", w / 2, baseline, valuePaint);
        c.drawText("km/h", w / 2, baseline + unitPaint.getTextSize() * 1.35f, unitPaint);

        // Arco tipo "sonrisa" en la parte baja
        float halfChord = w * 0.40f;
        float r = (float) (halfChord / Math.cos(Math.toRadians(90 - SWEEP / 2)));
        float bottom = h - glow.getStrokeWidth() / 2 - 1;
        float cx = w / 2, cy = bottom - r;
        oval.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(oval, START - SWEEP, SWEEP, false, track);
        if (ok && value > 0) {
            float f = Math.min(1f, value / max);
            float sw = Math.max(1f, SWEEP * f);
            c.drawArc(oval, START - sw, sw, false, glow);
            c.drawArc(oval, START - sw, sw, false, arc);
        }
    }
}
