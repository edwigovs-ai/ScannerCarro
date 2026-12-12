package com.machine.outdoors.scannercarro.map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class MapMathTest {

    @Test
    public void decodesGooglePrecision5Example() {
        // Ejemplo de la documentación del formato
        List<double[]> p = PolylineCodec.decode("_p~iF~ps|U_ulLnnqC_mqNvxq`@", 5);
        assertEquals(3, p.size());
        assertEquals(38.5, p.get(0)[0], 1e-6);
        assertEquals(-120.2, p.get(0)[1], 1e-6);
        assertEquals(40.7, p.get(1)[0], 1e-6);
        assertEquals(-120.95, p.get(1)[1], 1e-6);
        assertEquals(43.252, p.get(2)[0], 1e-6);
        assertEquals(-126.453, p.get(2)[1], 1e-6);
    }

    @Test
    public void decodesPrecision6AndTruncated() {
        // Mismos puntos codificados con precisión 6 (×10 respecto a 5 no aplica; se codifica aparte)
        List<double[]> p = PolylineCodec.decode("_izlhA~rlgdF_{geC~ywl@_kwzCn`{nI", 6);
        assertEquals(3, p.size());
        assertEquals(38.5, p.get(0)[0], 1e-6);
        assertEquals(-120.2, p.get(0)[1], 1e-6);
        assertEquals(43.252, p.get(2)[0], 1e-6);
        assertTrue(PolylineCodec.decode("_izlhA~rlgdF_{ge", 6).size() <= 1);
        assertEquals(0, PolylineCodec.decode(null, 6).size());
    }

    @Test
    public void haversine() {
        // Bogotá -> Medellín ~ 240 km en línea recta
        double d = RouteInfo.distance(4.7110, -74.0721, 6.2442, -75.5812);
        assertEquals(240_000, d, 6_000);
        assertEquals(111_195, RouteInfo.distance(0, 0, 1, 0), 50);
    }

    @Test
    public void progressAlongRoute() {
        // Ruta en L: 0,0 -> 0,0.01 -> 0.01,0.01  (~1.11 km + 1.11 km)
        List<double[]> pts = new ArrayList<>();
        pts.add(new double[]{0, 0});
        pts.add(new double[]{0, 0.01});
        pts.add(new double[]{0.01, 0.01});
        RouteInfo r = new RouteInfo(pts, 0, 300, "", false);
        assertEquals(2224, r.distanceM, 5);

        RouteInfo.Progress start = r.progress(0, 0);
        assertEquals(0, start.offRouteM, 0.5);
        assertEquals(2224, start.remainingM, 5);

        // A mitad del primer tramo y 50 m fuera de la vía
        RouteInfo.Progress mid = r.progress(0.00045, 0.005);
        assertEquals(50, mid.offRouteM, 2);
        assertEquals(1668, mid.remainingM, 5);
        assertEquals(0.25, mid.fraction, 0.01);

        RouteInfo.Progress end = r.progress(0.01, 0.01);
        assertEquals(0, end.remainingM, 1);
    }

    @Test
    public void remainingScalesToRouterDistance() {
        RouteInfo r = RouteInfo.straight(0, 0, 0, 0.01);   // 1112 m de geometría
        RouteInfo scaled = new RouteInfo(listOf(r), 1500, 100, "", false);
        assertEquals(750, scaled.progress(0, 0.005).remainingM, 5);
        assertTrue(Double.isNaN(r.durationS));
    }

    private static List<double[]> listOf(RouteInfo r) {
        List<double[]> l = new ArrayList<>();
        for (int i = 0; i < r.size(); i++) l.add(new double[]{r.lats[i], r.lons[i]});
        return l;
    }

    @Test
    public void spanishInstructions() {
        assertEquals("Gira a la derecha por Calle 80", OsrmText.instruction("turn", "right", "Calle 80", 0));
        assertEquals("En la glorieta toma la segunda salida por Autopista Norte",
                OsrmText.instruction("roundabout", "right", "Autopista Norte", 2));
        assertEquals("Llegas a tu destino", OsrmText.instruction("arrive", null, "", 0));
        assertEquals("Sal por Carrera 7", OsrmText.instruction("depart", null, "Carrera 7", 0));
        assertEquals("Continúa", OsrmText.instruction("new name", "straight", "", 0));
        assertEquals("1.5 km", OsrmText.distance(1500));
        assertEquals("350 m", OsrmText.distance(347));
    }
}
