package com.machine.outdoors.scannercarro.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

public class HorizontalBarGaugeView extends View {

    private float minValue = 0f;
    private float maxValue = 100f;
    private float currentValue = 50f;
    private float animatedValue = 50f;

    private String leftLabel = "C";
    private String rightLabel = "H";
    private int barColor = Color.parseColor("#00E676");
    private int trackColor = Color.parseColor("#1C2430");

    private Paint trackPaint;
    private Paint fillPaint;
    private Paint textPaint;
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
        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setStyle(Paint.Style.FILL);
        trackPaint.setColor(trackColor);

        fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setColor(barColor);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.parseColor("#78909C"));
        textPaint.setTextSize(26f);
    }

    public void configure(float min, float max, String left, String right, int color) {
        this.minValue = min;
        this.maxValue = max;
        this.leftLabel = left;
        this.rightLabel = right;
        this.barColor = color;
        fillPaint.setColor(barColor);
        invalidate();
    }

    public void setValue(float value) {
        float clamped = Math.max(minValue, Math.min(maxValue, value));
        if (Math.abs(clamped - currentValue) < 0.1f) return;
        currentValue = clamped;

        if (animator != null && animator.isRunning()) {
            animator.cancel();
        }
        animator = ValueAnimator.ofFloat(animatedValue, currentValue);
        animator.setDuration(200);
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

        float textWidth = 32f;
        float barLeft = textWidth + 10f;
        float barRight = w - textWidth - 10f;
        float barHeight = Math.min(14f, h * 0.4f);
        float barTop = (h - barHeight) / 2f;
        float barBottom = barTop + barHeight;

        // Draw left label
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(leftLabel, 4f, barBottom - 2f, textPaint);

        // Draw right label
        textPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(rightLabel, w - 4f, barBottom - 2f, textPaint);

        // Draw track
        float radius = barHeight / 2f;
        trackRect.set(barLeft, barTop, barRight, barBottom);
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        // Draw fill
        float progress = (animatedValue - minValue) / (maxValue - minValue);
        progress = Math.max(0f, Math.min(1f, progress));
        float fillRight = barLeft + progress * (barRight - barLeft);

        fillRect.set(barLeft, barTop, fillRight, barBottom);
        canvas.drawRoundRect(fillRect, radius, radius, fillPaint);
    }
}
