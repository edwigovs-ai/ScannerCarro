package com.machine.outdoors.scannercarro.map;

import java.util.ArrayList;
import java.util.List;

/** Decodifica geometrías "encoded polyline" (precisión 5 o 6, OSRM usa 6). */
public final class PolylineCodec {

    private PolylineCodec() {}

    /** Devuelve pares {lat, lon}. */
    public static List<double[]> decode(String encoded, int precision) {
        List<double[]> out = new ArrayList<>();
        if (encoded == null) return out;
        double factor = Math.pow(10, precision);
        int index = 0, lat = 0, lon = 0;
        int len = encoded.length();
        while (index < len) {
            int[] r = next(encoded, index);
            if (r == null) break;
            lat += r[0];
            index = r[1];
            r = next(encoded, index);
            if (r == null) break;
            lon += r[0];
            index = r[1];
            out.add(new double[]{lat / factor, lon / factor});
        }
        return out;
    }

    /** Lee un valor con signo: {valor, nuevo índice}, o null si la cadena está truncada. */
    private static int[] next(String s, int index) {
        int result = 0, shift = 0, b;
        do {
            if (index >= s.length()) return null;
            b = s.charAt(index++) - 63;
            result |= (b & 0x1f) << shift;
            shift += 5;
        } while (b >= 0x20);
        int value = (result & 1) != 0 ? ~(result >> 1) : (result >> 1);
        return new int[]{value, index};
    }
}
