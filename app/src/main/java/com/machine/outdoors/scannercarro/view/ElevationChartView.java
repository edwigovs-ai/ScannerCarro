package com.machine.outdoors.scannercarro.view;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Perfil de elevación del recorrido (altitud GPS) con el punto actual resaltado. */
public class ElevationChartView extends View {

    private final List<Float> data = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint area = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path fillPath = new Path();
    private final float d;

    public ElevationChartView(Context c) {
        this(c, null);
    }

    public ElevationChartView(Context c, AttributeSet a) {
        super(c, a);
        d = getResources().getDisplayMetrics().density;
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(1.8f * d);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(Color.parseColor("#3DD56D"));
        label.setColor(Color.parseColor("#C2C9D2"));
        label.setTextSize(9 * d);
        grid.setColor(Color.parseColor("#1E252E"));
        grid.setStrokeWidth(d);
        dot.setColor(Color.WHITE);
        ring.setColor(Color.argb(110, 61, 213, 109));
    }

    public void setData(List<Float> altitudes) {
        data.clear();
        data.addAll(altitudes);
        invalidate();
    }

    private static float niceStep(float range) {
        float[] steps = {10, 20, 50, 100, 200, 250, 500, 1000};
        for (float s : steps) if (range / s <= 3) return s;
        return 2000;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (data.size() < 2) {
            label.setTextAlign(Paint.Align.CENTER);
            c.drawText("Recopilando altitud GPS…", w / 2, h / 2, label);
            return;
        }
        float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
        for (float v : data) {
            min = Math.min(min, v);
            max = Math.max(max, v);
        }
        float step = niceStep(Math.max(30, max - min));
        float lo = (float) Math.floor(min / step) * step;
        float hi = (float) Math.ceil(max / step) * step;
        if (hi - lo < step * 2) hi = lo + step * 2;

        label.setTextAlign(Paint.Align.LEFT);
        float labelW = label.measureText("0000") + 6 * d;
        float top = 6 * d, bottom = h - 4 * d;
        float left = labelW, right = w - 8 * d;

        for (float v = lo; v <= hi + 0.1f; v += step) {
            float y = bottom - (v - lo) / (hi - lo) * (bottom - top);
            c.drawLine(left, y, right, y, grid);
            c.drawText(String.format(Locale.US, "%.0f", v), 0, y + 3 * d, label);
        }

        path.reset();
        fillPath.reset();
        int n = data.size();
        float x = left, y = bottom;
        for (int i = 0; i < n; i++) {
            x = left + (right - left) * i / (n - 1);
            y = bottom - (data.get(i) - lo) / (hi - lo) * (bottom - top);
            if (i == 0) {
                path.moveTo(x, y);
                fillPath.moveTo(x, bottom);
            }
            path.lineTo(x, y);
            fillPath.lineTo(x, y);
        }
        fillPath.lineTo(x, bottom);
        fillPath.close();
        area.setShader(new LinearGradient(0, top, 0, bottom, Color.argb(120, 61, 213, 109), Color.argb(0, 61, 213, 109),
                Shader.TileMode.CLAMP));
        c.drawPath(fillPath, area);
        c.drawPath(path, line);
        c.drawCircle(x, y, 6 * d, ring);
        c.drawCircle(x, y, 3.5f * d, dot);
    }
}
