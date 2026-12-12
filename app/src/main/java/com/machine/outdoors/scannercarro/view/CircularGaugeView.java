package com.machine.outdoors.scannercarro.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

/**
 * Reloj circular estilo "Tablero General": esfera oscura, marcas con números, un arco verde
 * que crece con el valor, zona roja fija al final y la lectura digital grande en el centro.
 */
public class CircularGaugeView extends View {

    private static final float START_ANGLE = 135f;
    private static final float SWEEP_ANGLE = 270f;

    private static final int GREEN = Color.parseColor("#3DD56D");
    private static final int RED = Color.parseColor("#E5393B");

    private float minValue = 0f;
    private float maxValue = 200f;
    private float currentValue = 0f;
    private float animatedValue = 0f;
    private boolean hasValue = false;

    private String labelText = "VELOCIDAD";
    private String unitText = "km/h";
    private boolean isRpm = false;
    private float redZoneStart = 0.86f;

    private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bezelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint redPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint majorTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint minorTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tickTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint valueTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint unitTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint markerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF arcRect = new RectF();
    private float lastShaderSize = -1f;

    private ValueAnimator animator;

    public CircularGaugeView(Context context) {
        super(context);
        init();
    }

    public CircularGaugeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public CircularGaugeView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        bezelPaint.setStyle(Paint.Style.STROKE);
        bezelPaint.setColor(Color.parseColor("#2B333D"));

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setColor(Color.parseColor("#1C232B"));
        trackPaint.setStrokeCap(Paint.Cap.BUTT);

        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setColor(GREEN);
        arcPaint.setStrokeCap(Paint.Cap.BUTT);

        glowPaint.setStyle(Paint.Style.STROKE);
        glowPaint.setColor(GREEN);
        glowPaint.setAlpha(45);

        redPaint.setStyle(Paint.Style.STROKE);
        redPaint.setColor(RED);
        redPaint.setStrokeCap(Paint.Cap.BUTT);

        majorTickPaint.setStrokeCap(Paint.Cap.ROUND);
        minorTickPaint.setStrokeCap(Paint.Cap.ROUND);
        minorTickPaint.setColor(Color.parseColor("#5B6672"));

        tickTextPaint.setColor(Color.parseColor("#E3E7EC"));
        tickTextPaint.setTextAlign(Paint.Align.CENTER);
        tickTextPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));

        valueTextPaint.setColor(Color.WHITE);
        valueTextPaint.setTextAlign(Paint.Align.CENTER);
        valueTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

        labelTextPaint.setColor(Color.parseColor("#AEB7C2"));
        labelTextPaint.setTextAlign(Paint.Align.CENTER);
        labelTextPaint.setLetterSpacing(0.06f);

        unitTextPaint.setColor(Color.parseColor("#AEB7C2"));
        unitTextPaint.setTextAlign(Paint.Align.CENTER);

        markerPaint.setColor(Color.WHITE);
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    public void configure(float min, float max, String label, String unit, boolean rpm) {
        this.minValue = min;
        this.maxValue = max;
        this.labelText = label;
        this.unitText = unit;
        this.isRpm = rpm;
        invalidate();
    }

    /** Fracción (0..1) del recorrido donde empieza la zona roja. */
    public void setRedZoneStart(float fraction) {
        this.redZoneStart = Math.max(0f, Math.min(1f, fraction));
        invalidate();
    }

    /** Valor NaN = sin dato: muestra "--". */
    public void setValue(float value) {
        if (Float.isNaN(value)) {
            if (animator != null) animator.cancel();
            hasValue = false;
            currentValue = minValue;
            animatedValue = minValue;
            invalidate();
            return;
        }
        float clamped = Math.max(minValue, Math.min(maxValue, value));
        if (hasValue && Math.abs(clamped - currentValue) < 0.1f) return;
        hasValue = true;
        currentValue = clamped;

        if (animator != null && animator.isRunning()) animator.cancel();
        animator = ValueAnimator.ofFloat(animatedValue, currentValue);
        animator.setDuration(220);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            animatedValue = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float size = Math.min(w, h);
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = size / 2f - dp(2f);

        // 1. Esfera con degradado y bisel
        if (lastShaderSize != size) {
            facePaint.setShader(new RadialGradient(cx, cy, radius,
                    new int[]{Color.parseColor("#1A2029"), Color.parseColor("#11161C"), Color.parseColor("#0A0D11")},
                    new float[]{0f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            lastShaderSize = size;
        }
        canvas.drawCircle(cx, cy, radius, facePaint);
        bezelPaint.setStrokeWidth(Math.max(1f, size * 0.008f));
        canvas.drawCircle(cx, cy, radius, bezelPaint);

        // 2. Arcos: pista, valor (verde) y zona roja fija
        float bandR = radius * 0.89f;
        float bandW = size * 0.024f;
        arcRect.set(cx - bandR, cy - bandR, cx + bandR, cy + bandR);
        trackPaint.setStrokeWidth(bandW);
        arcPaint.setStrokeWidth(bandW);
        redPaint.setStrokeWidth(bandW);
        glowPaint.setStrokeWidth(bandW * 3.2f);

        canvas.drawArc(arcRect, START_ANGLE, SWEEP_ANGLE, false, trackPaint);

        float progress = (animatedValue - minValue) / (maxValue - minValue);
        progress = Math.max(0f, Math.min(1f, progress));

        float greenSweep = Math.min(progress, redZoneStart) * SWEEP_ANGLE;
        if (hasValue && greenSweep > 0.5f) {
            canvas.drawArc(arcRect, START_ANGLE, greenSweep, false, glowPaint);
            canvas.drawArc(arcRect, START_ANGLE, greenSweep, false, arcPaint);
        }

        float redStartAngle = START_ANGLE + redZoneStart * SWEEP_ANGLE;
        float redSweep = (1f - redZoneStart) * SWEEP_ANGLE;
        redPaint.setAlpha(hasValue && progress > redZoneStart ? 255 : 200);
        canvas.drawArc(arcRect, redStartAngle, redSweep, false, redPaint);

        // 3. Marcas y números
        int majorSteps = isRpm ? (int) ((maxValue - minValue) / 1000f) : 10;
        int minorPerMajor = isRpm ? 4 : 2;
        int totalTicks = majorSteps * minorPerMajor;

        majorTickPaint.setStrokeWidth(size * 0.011f);
        minorTickPaint.setStrokeWidth(size * 0.006f);
        tickTextPaint.setTextSize(size * (isRpm ? 0.07f : 0.06f));

        float tickOuter = radius * 0.83f;
        float majorInner = tickOuter - radius * 0.085f;
        float minorInner = tickOuter - radius * 0.045f;
        float textR = radius * (isRpm ? 0.63f : 0.60f);

        for (int i = 0; i <= totalTicks; i++) {
            float f = (float) i / totalTicks;
            double a = Math.toRadians(START_ANGLE + f * SWEEP_ANGLE);
            boolean major = i % minorPerMajor == 0;
            boolean inRed = f >= redZoneStart - 0.001f;
            Paint p;
            if (major) {
                majorTickPaint.setColor(inRed ? RED : Color.parseColor("#D5DBE2"));
                p = majorTickPaint;
            } else {
                minorTickPaint.setColor(inRed ? RED : Color.parseColor("#5B6672"));
                p = minorTickPaint;
            }
            float inner = major ? majorInner : minorInner;
            float cos = (float) Math.cos(a);
            float sin = (float) Math.sin(a);
            canvas.drawLine(cx + inner * cos, cy + inner * sin, cx + tickOuter * cos, cy + tickOuter * sin, p);

            if (major) {
                float val = minValue + f * (maxValue - minValue);
                String s = isRpm ? String.valueOf(Math.round(val / 1000f)) : String.valueOf(Math.round(val));
                float tx = cx + textR * cos;
                float ty = cy + textR * sin - (tickTextPaint.descent() + tickTextPaint.ascent()) / 2f;
                canvas.drawText(s, tx, ty, tickTextPaint);
            }
        }

        // 4. Marcador en la punta del arco
        if (hasValue) {
            double ma = Math.toRadians(START_ANGLE + progress * SWEEP_ANGLE);
            markerPaint.setColor(progress > redZoneStart ? RED : Color.WHITE);
            canvas.drawCircle(cx + bandR * (float) Math.cos(ma), cy + bandR * (float) Math.sin(ma), bandW * 0.95f, markerPaint);
        }

        // 5. Lectura central
        labelTextPaint.setTextSize(size * (isRpm ? 0.062f : 0.052f));
        valueTextPaint.setTextSize(size * 0.2f);
        unitTextPaint.setTextSize(size * 0.068f);

        canvas.drawText(labelText, cx, cy - size * 0.125f, labelTextPaint);
        String display = hasValue ? String.valueOf(Math.round(animatedValue)) : "--";
        canvas.drawText(display, cx, cy + size * 0.075f, valueTextPaint);
        canvas.drawText(unitText, cx, cy + size * 0.165f, unitTextPaint);
    }
}
