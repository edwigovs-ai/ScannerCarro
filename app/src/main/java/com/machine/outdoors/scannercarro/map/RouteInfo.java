package com.machine.outdoors.scannercarro.map;

import java.util.ArrayList;
import java.util.List;

/** Ruta calculada (OSRM o línea recta) con utilidades para seguir el avance sobre ella. */
public class RouteInfo {

    public static final class Step {
        public final String instruction;
        public final double distanceM;

        public Step(String instruction, double distanceM) {
            this.instruction = instruction;
            this.distanceM = distanceM;
        }
    }

    /** Avance del vehículo respecto a la ruta. */
    public static final class Progress {
        public final double offRouteM;    // distancia del vehículo a la ruta
        public final double remainingM;   // distancia que falta por la ruta
        public final double fraction;     // 0..1 recorrido

        Progress(double offRouteM, double remainingM, double fraction) {
            this.offRouteM = offRouteM;
            this.remainingM = remainingM;
            this.fraction = fraction;
        }
    }

    public final double[] lats;
    public final double[] lons;
    private final double[] cumulative;     // metros desde el inicio hasta cada vértice
    public final double distanceM;         // distancia que informa el ruteador
    public final double durationS;         // NaN si no se conoce (línea recta)
    public final String summary;           // vías principales
    public final List<Step> steps = new ArrayList<>();
    public final boolean straightLine;

    public RouteInfo(List<double[]> points, double distanceM, double durationS, String summary, boolean straightLine) {
        int n = points.size();
        lats = new double[n];
        lons = new double[n];
        cumulative = new double[n];
        for (int i = 0; i < n; i++) {
            lats[i] = points.get(i)[0];
            lons[i] = points.get(i)[1];
            if (i > 0) cumulative[i] = cumulative[i - 1] + distance(lats[i - 1], lons[i - 1], lats[i], lons[i]);
        }
        this.distanceM = distanceM > 0 ? distanceM : (n > 0 ? cumulative[n - 1] : 0);
        this.durationS = durationS;
        this.summary = summary == null ? "" : summary;
        this.straightLine = straightLine;
    }

    public static RouteInfo straight(double lat1, double lon1, double lat2, double lon2) {
        List<double[]> pts = new ArrayList<>();
        pts.add(new double[]{lat1, lon1});
        pts.add(new double[]{lat2, lon2});
        return new RouteInfo(pts, 0, Double.NaN, "", true);
    }

    public int size() {
        return lats.length;
    }

    public double geometryLength() {
        return lats.length == 0 ? 0 : cumulative[lats.length - 1];
    }

    /** Distancia en metros (haversine). */
    public static double distance(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371008.8;
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2) + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * r * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** Proyecta la posición sobre el segmento más cercano de la ruta. */
    public Progress progress(double lat, double lon) {
        int n = lats.length;
        if (n == 0) return new Progress(Double.NaN, Double.NaN, 0);
        double total = geometryLength();
        if (n == 1 || total <= 0) {
            double d = distance(lat, lon, lats[0], lons[0]);
            return new Progress(d, d, 0);
        }
        double best = Double.MAX_VALUE, bestAlong = 0;
        double cosLat = Math.cos(Math.toRadians(lat));
        double mPerDeg = 111_195.0;
        for (int i = 0; i < n - 1; i++) {
            // Plano local con origen en el vértice i
            double ax = 0, ay = 0;
            double bx = (lons[i + 1] - lons[i]) * cosLat * mPerDeg;
            double by = (lats[i + 1] - lats[i]) * mPerDeg;
            double px = (lon - lons[i]) * cosLat * mPerDeg;
            double py = (lat - lats[i]) * mPerDeg;
            double len2 = bx * bx + by * by;
            double t = len2 > 0 ? ((px - ax) * bx + (py - ay) * by) / len2 : 0;
            t = Math.max(0, Math.min(1, t));
            double dx = px - t * bx, dy = py - t * by;
            double d = Math.sqrt(dx * dx + dy * dy);
            if (d < best) {
                best = d;
                bestAlong = cumulative[i] + t * (cumulative[i + 1] - cumulative[i]);
            }
        }
        // Escala la distancia restante a la que informa el ruteador (la geometría puede estar simplificada)
        double scale = distanceM > 0 ? distanceM / total : 1;
        double remaining = Math.max(0, total - bestAlong) * scale;
        return new Progress(best, remaining, bestAlong / total);
    }
}
