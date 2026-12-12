package com.machine.outdoors.scannercarro.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

/**
 * Barra fina estilo "Tablero General": etiqueta mínima a la izquierda, máxima a la derecha
 * y un relleno verde. Si el rango cruza el cero (p. ej. STFT/LTFT de -25 a 25) el relleno
 * nace desde el centro hacia el valor.
 */
public class HorizontalBarGaugeView extends View {

    private float minValue = 0f;
    private float maxValue = 100f;
    private float currentValue = Float.NaN;
    private float animatedValue = 0f;
    private boolean hasValue = false;

    private String leftLabel = "";
    private String rightLabel = "";

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF fillRect = new RectF();

    private ValueAnimator animator;

    public HorizontalBarGaugeView(Context context) {
        super(context);
        init();
    }

    public HorizontalBarGaugeView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public HorizontalBarGaugeView(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        trackPaint.setColor(Color.parseColor("#262D36"));
        fillPaint.setColor(Color.parseColor("#3DD56D"));
        centerPaint.setColor(Color.parseColor("#C2C9D2"));
        textPaint.setColor(Color.parseColor("#C2C9D2"));
        textPaint.setTextSize(sp(9f));
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private float sp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, getResources().getDisplayMetrics());
    }

    public void configure(float min, float max, String left, String right, int color) {
        this.minValue = min;
        this.maxValue = max;
        this.leftLabel = left != null ? left : "";
        this.rightLabel = right != null ? right : "";
        fillPaint.setColor(color);
        animatedValue = isBipolar() ? 0f : min;
        invalidate();
    }

    public void setBarColor(int color) {
        fillPaint.setColor(color);
        invalidate();
    }

    private boolean isBipolar() {
        return minValue < 0f && maxValue > 0f;
    }

    /** Valor NaN = sin dato: la barra queda vacía. */
    public void setValue(float value) {
        if (Float.isNaN(value)) {
            if (animator != null) animator.cancel();
            hasValue = false;
            currentValue = Float.NaN;
            animatedValue = isBipolar() ? 0f : minValue;
            invalidate();
            return;
        }
        float clamped = Math.max(minValue, Math.min(maxValue, value));
        if (hasValue && Math.abs(clamped - currentValue) < 0.05f) return;
        hasValue = true;
        currentValue = clamped;

        if (animator != null && animator.isRunning()) animator.cancel();
        animator = ValueAnimator.ofFloat(animatedValue, currentValue);
        animator.setDuration(250);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            animatedValue = (float) a.getAnimatedValue();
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

        float gap = dp(7f);
        float leftW = leftLabel.isEmpty() ? 0f : textPaint.measureText(leftLabel) + gap;
        float rightW = rightLabel.isEmpty() ? 0f : textPaint.measureText(rightLabel) + gap;

        float barLeft = leftW;
        float barRight = w - rightW;
        float barH = Math.min(dp(4f), h * 0.5f);
        float barTop = (h - barH) / 2f;
        float barBottom = barTop + barH;
        float textY = h / 2f - (textPaint.descent() + textPaint.ascent()) / 2f;

        if (!leftLabel.isEmpty()) {
            textPaint.setTextAlign(Paint.Align.LEFT);
            canvas.drawText(leftLabel, 0f, textY, textPaint);
        }
        if (!rightLabel.isEmpty()) {
            textPaint.setTextAlign(Paint.Align.RIGHT);
            canvas.drawText(rightLabel, w, textY, textPaint);
        }

        float r = barH / 2f;
        trackRect.set(barLeft, barTop, barRight, barBottom);
        canvas.drawRoundRect(trackRect, r, r, trackPaint);

        float span = maxValue - minValue;
        if (span <= 0f) return;
        float frac = Math.max(0f, Math.min(1f, (animatedValue - minValue) / span));
        float valueX = barLeft + frac * (barRight - barLeft);

        if (isBipolar()) {
            float zeroX = barLeft + ((0f - minValue) / span) * (barRight - barLeft);
            if (hasValue) {
                fillRect.set(Math.min(zeroX, valueX), barTop, Math.max(zeroX, valueX), barBottom);
                canvas.drawRoundRect(fillRect, r, r, fillPaint);
            }
            float tick = dp(1.5f);
            canvas.drawRect(zeroX - tick / 2f, barTop - dp(3f), zeroX + tick / 2f, barBottom + dp(3f), centerPaint);
        } else if (hasValue && valueX > barLeft) {
            fillRect.set(barLeft, barTop, valueX, barBottom);
            canvas.drawRoundRect(fillRect, r, r, fillPaint);
        }
    }
}
