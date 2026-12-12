package com.machine.outdoors.scannercarro.map;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.Projection;
import org.osmdroid.views.overlay.Overlay;

/** Círculos de alcance: interior con brillo = alcance seguro, exterior punteado = alcance total. */
public class RangeOverlay extends Overlay {

    private final float density;
    private GeoPoint center;
    private double safeM = Double.NaN;
    private double fullM = Double.NaN;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dashed = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Point p = new Point();
    private final Point q = new Point();

    public RangeOverlay(float density) {
        this.density = density;
        glow.setStyle(Paint.Style.STROKE);
        glow.setColor(Color.argb(70, 61, 213, 109));
        glow.setStrokeWidth(6 * density);
        dashed.setStyle(Paint.Style.STROKE);
        dashed.setColor(Color.argb(190, 220, 230, 225));
        dashed.setStrokeWidth(1.3f * density);
        dashed.setPathEffect(new DashPathEffect(new float[]{5 * density, 4 * density}, 0));
        text.setColor(Color.rgb(61, 213, 109));
        text.setTextSize(13 * density);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setTextAlign(Paint.Align.CENTER);
        text.setShadowLayer(3 * density, 0, 0, Color.BLACK);
    }

    /** Radios en metros en línea recta; NaN para ocultar. */
    public void set(GeoPoint center, double safeM, double fullM) {
        this.center = center;
        this.safeM = safeM;
        this.fullM = fullM;
    }

    private float radiusPx(Projection pj, double meters) {
        GeoPoint edge = center.destinationPoint(meters, 90);
        pj.toPixels(edge, q);
        return (float) Math.hypot(q.x - p.x, q.y - p.y);
    }

    @Override
    public void draw(Canvas c, MapView map, boolean shadow) {
        if (shadow || center == null || Double.isNaN(safeM) || safeM <= 0) return;
        Projection pj = map.getProjection();
        pj.toPixels(center, p);
        // Si el círculo es más grande que la pantalla no aporta nada (y teñiría todo el mapa)
        float limit = (float) Math.hypot(map.getWidth(), map.getHeight()) * 1.1f;

        if (!Double.isNaN(fullM) && fullM > safeM) {
            float rf = radiusPx(pj, fullM);
            if (rf < limit) c.drawCircle(p.x, p.y, rf, dashed);
        }
        float r = radiusPx(pj, safeM);
        if (r < 4 || r > limit) return;
        fill.setShader(new RadialGradient(p.x, p.y, r,
                new int[]{Color.argb(95, 61, 213, 109), Color.argb(55, 61, 213, 109), Color.argb(25, 61, 213, 109)},
                new float[]{0f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(p.x, p.y, r, fill);
        c.drawCircle(p.x, p.y, r, glow);
        c.drawCircle(p.x, p.y, r, dashed);

        // Etiqueta en el borde inferior derecho del círculo interior
        double a = Math.toRadians(35);
        float lx = p.x + (float) (Math.cos(a) * r) + 8 * density;
        float ly = p.y + (float) (Math.sin(a) * r);
        float w = text.measureText("ALCANCE");
        lx = Math.min(lx, c.getWidth() - w / 2 - 6 * density);
        c.drawText("ALCANCE", lx, ly, text);
        c.drawText("SEGURO", lx, ly + text.getTextSize() * 1.15f, text);
    }
}
