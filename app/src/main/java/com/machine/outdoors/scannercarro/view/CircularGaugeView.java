package com.machine.outdoors.scannercarro.view;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.Nullable;

/**
 * Custom circular instrument cluster dial matching the Machine Outdoors design.
 */
public class CircularGaugeView extends View {

    private float minValue = 0f;
    private float maxValue = 200f;
    private float currentValue = 0f;
    private float animatedValue = 0f;

    private String labelText = "VELOCIDAD";
    private String unitText = "km/h";
    private String subText = "";
    private boolean isRpm = false;

    private Paint trackPaint;
    private Paint arcPaint;
    private Paint majorTickPaint;
    private Paint minorTickPaint;
    private Paint tickTextPaint;
    private Paint valueTextPaint;
    private Paint labelTextPaint;
    private Paint unitTextPaint;
    private Paint subTextPaint;
    private Paint needlePaint;
    private Paint centerHubPaint;
    private Paint centerHubBorderPaint;

    private final RectF arcRect = new RectF();
    private final Path needlePath = new Path();

    // Gauge geometry: Start at 135° (bottom left) and sweep 270° to 45° (bottom right)
    private static final float START_ANGLE = 135f;
    private static final float SWEEP_ANGLE = 270f;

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
        trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setColor(Color.parseColor("#1C2430"));
        trackPaint.setStrokeCap(Paint.Cap.ROUND);

        arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);

        majorTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        majorTickPaint.setColor(Color.parseColor("#B0BEC5"));
        majorTickPaint.setStrokeCap(Paint.Cap.ROUND);

        minorTickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        minorTickPaint.setColor(Color.parseColor("#455A64"));
        minorTickPaint.setStrokeCap(Paint.Cap.ROUND);

        tickTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tickTextPaint.setColor(Color.parseColor("#CFD8DC"));
        tickTextPaint.setTextAlign(Paint.Align.CENTER);

        valueTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        valueTextPaint.setColor(Color.WHITE);
        valueTextPaint.setTextAlign(Paint.Align.CENTER);
        valueTextPaint.setFakeBoldText(true);

        labelTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        labelTextPaint.setColor(Color.parseColor("#78909C"));
        labelTextPaint.setTextAlign(Paint.Align.CENTER);
        labelTextPaint.setLetterSpacing(0.15f);

        unitTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        unitTextPaint.setColor(Color.parseColor("#90A4AE"));
        unitTextPaint.setTextAlign(Paint.Align.CENTER);

        subTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        subTextPaint.setColor(Color.parseColor("#00E676"));
        subTextPaint.setTextAlign(Paint.Align.CENTER);
        subTextPaint.setFakeBoldText(true);

        needlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        needlePaint.setStyle(Paint.Style.FILL);
        needlePaint.setColor(Color.parseColor("#00E676"));

        centerHubPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        centerHubPaint.setStyle(Paint.Style.FILL);
        centerHubPaint.setColor(Color.parseColor("#10151C"));

        centerHubBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        centerHubBorderPaint.setStyle(Paint.Style.STROKE);
        centerHubBorderPaint.setColor(Color.parseColor("#00E676"));
    }

    public void configure(float min, float max, String label, String unit, boolean rpm) {
        this.minValue = min;
        this.maxValue = max;
        this.labelText = label;
        this.unitText = unit;
        this.isRpm = rpm;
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
        animator.setDuration(220);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(animation -> {
            animatedValue = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    public void setSubText(String text) {
        this.subText = text;
        invalidate();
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
        float radius = (size / 2f) * 0.88f;

        float strokeWidth = size * 0.045f;
        trackPaint.setStrokeWidth(strokeWidth);
        arcPaint.setStrokeWidth(strokeWidth);

        arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius);

        // Draw background arc track
        canvas.drawArc(arcRect, START_ANGLE, SWEEP_ANGLE, false, trackPaint);

        // Draw dynamic value arc
        float progress = (animatedValue - minValue) / (maxValue - minValue);
        progress = Math.max(0f, Math.min(1f, progress));
        float currentSweep = progress * SWEEP_ANGLE;

        if (progress > 0.85f) {
            arcPaint.setColor(Color.parseColor("#FF3D00"));
            needlePaint.setColor(Color.parseColor("#FF3D00"));
            centerHubBorderPaint.setColor(Color.parseColor("#FF3D00"));
        } else if (progress > 0.70f) {
            arcPaint.setColor(Color.parseColor("#FFAB00"));
            needlePaint.setColor(Color.parseColor("#FFAB00"));
            centerHubBorderPaint.setColor(Color.parseColor("#FFAB00"));
        } else {
            arcPaint.setColor(Color.parseColor("#00E676"));
            needlePaint.setColor(Color.parseColor("#00E676"));
            centerHubBorderPaint.setColor(Color.parseColor("#00E676"));
        }

        if (currentSweep > 0) {
            canvas.drawArc(arcRect, START_ANGLE, currentSweep, false, arcPaint);
        }

        // Draw ticks and labels
        int totalMajorSteps = isRpm ? 7 : 10;
        int minorStepsPerMajor = 2;
        int totalTicks = totalMajorSteps * minorStepsPerMajor;

        majorTickPaint.setStrokeWidth(size * 0.012f);
        minorTickPaint.setStrokeWidth(size * 0.007f);
        tickTextPaint.setTextSize(size * 0.065f);

        float tickInnerRadiusMajor = radius - strokeWidth * 0.8f;
        float tickOuterRadius = radius - strokeWidth * 0.1f;
        float tickInnerRadiusMinor = radius - strokeWidth * 0.5f;
        float textRadius = radius - strokeWidth * 1.5f;

        for (int i = 0; i <= totalTicks; i++) {
            float tickFraction = (float) i / totalTicks;
            float angleDeg = START_ANGLE + tickFraction * SWEEP_ANGLE;
            double angleRad = Math.toRadians(angleDeg);

            boolean isMajor = (i % minorStepsPerMajor == 0);
            float innerR = isMajor ? tickInnerRadiusMajor : tickInnerRadiusMinor;
            Paint p = isMajor ? majorTickPaint : minorTickPaint;

            float x1 = (float) (cx + innerR * Math.cos(angleRad));
            float y1 = (float) (cy + innerR * Math.sin(angleRad));
            float x2 = (float) (cx + tickOuterRadius * Math.cos(angleRad));
            float y2 = (float) (cy + tickOuterRadius * Math.sin(angleRad));

            // Warning / danger tick colors for high RPM or Speed
            if (tickFraction > 0.85f) {
                p = majorTickPaint;
                majorTickPaint.setColor(Color.parseColor("#FF3D00"));
            } else {
                majorTickPaint.setColor(Color.parseColor("#B0BEC5"));
            }

            canvas.drawLine(x1, y1, x2, y2, p);

            // Draw major tick text
            if (isMajor) {
                float val = minValue + tickFraction * (maxValue - minValue);
                String tickStr;
                if (isRpm) {
                    tickStr = String.valueOf((int) (val / 1000f));
                } else {
                    tickStr = String.valueOf((int) val);
                }

                float tx = (float) (cx + textRadius * Math.cos(angleRad));
                float ty = (float) (cy + textRadius * Math.sin(angleRad) + tickTextPaint.getTextSize() * 0.35f);
                canvas.drawText(tickStr, tx, ty, tickTextPaint);
            }
        }

        // Draw needle
        float needleAngleDeg = START_ANGLE + progress * SWEEP_ANGLE;
        double needleAngleRad = Math.toRadians(needleAngleDeg);
        float needleLen = radius * 0.72f;

        needlePath.reset();
        float baseWidth = size * 0.035f;
        double perpAngleRad = needleAngleRad + Math.PI / 2.0;

        float nx = (float) (cx + needleLen * Math.cos(needleAngleRad));
        float ny = (float) (cy + needleLen * Math.sin(needleAngleRad));
        float bx1 = (float) (cx + baseWidth * Math.cos(perpAngleRad));
        float by1 = (float) (cy + baseWidth * Math.sin(perpAngleRad));
        float bx2 = (float) (cx - baseWidth * Math.cos(perpAngleRad));
        float by2 = (float) (cy - baseWidth * Math.sin(perpAngleRad));

        needlePath.moveTo(nx, ny);
        needlePath.lineTo(bx1, by1);
        needlePath.lineTo(bx2, by2);
        needlePath.close();

        canvas.drawPath(needlePath, needlePaint);

        // Center hub
        float hubRadius = size * 0.08f;
        canvas.drawCircle(cx, cy, hubRadius, centerHubPaint);
        centerHubBorderPaint.setStrokeWidth(size * 0.015f);
        canvas.drawCircle(cx, cy, hubRadius, centerHubBorderPaint);

        // Center digital readout texts
        labelTextPaint.setTextSize(size * 0.065f);
        valueTextPaint.setTextSize(size * 0.22f);
        unitTextPaint.setTextSize(size * 0.075f);
        subTextPaint.setTextSize(size * 0.08f);

        float labelY = cy - size * 0.16f;
        canvas.drawText(labelText, cx, labelY, labelTextPaint);

        String displayVal;
        if (isRpm) {
            displayVal = String.valueOf((int) animatedValue);
        } else {
            displayVal = String.valueOf((int) Math.round(animatedValue));
        }

        float valY = cy + size * 0.12f;
        canvas.drawText(displayVal, cx, valY, valueTextPaint);

        float unitY = cy + size * 0.23f;
        canvas.drawText(unitText, cx, unitY, unitTextPaint);

        if (subText != null && !subText.isEmpty()) {
            float subY = cy + size * 0.35f;
            canvas.drawText(subText, cx, subY, subTextPaint);
        }
    }
}
