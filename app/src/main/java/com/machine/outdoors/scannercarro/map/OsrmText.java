package com.machine.outdoors.scannercarro.map;

/** Instrucciones en español a partir de las maniobras de OSRM. */
public final class OsrmText {

    private OsrmText() {}

    static String direction(String modifier) {
        if (modifier == null) return "";
        switch (modifier) {
            case "uturn": return "da la vuelta en U";
            case "sharp right": return "gira cerrado a la derecha";
            case "right": return "gira a la derecha";
            case "slight right": return "mantente a la derecha";
            case "straight": return "sigue derecho";
            case "slight left": return "mantente a la izquierda";
            case "left": return "gira a la izquierda";
            case "sharp left": return "gira cerrado a la izquierda";
            default: return "";
        }
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String on(String name) {
        return name == null || name.trim().isEmpty() ? "" : " por " + name.trim();
    }

    public static String instruction(String type, String modifier, String name, int exit) {
        String dir = direction(modifier);
        String via = on(name);
        if (type == null) type = "";
        switch (type) {
            case "depart":
                return "Sal" + (via.isEmpty() ? "" : via);
            case "arrive":
                return "Llegas a tu destino";
            case "roundabout":
            case "rotary":
                return "En la glorieta toma la " + (exit > 0 ? ordinal(exit) + " salida" : "salida") + via;
            case "exit roundabout":
            case "exit rotary":
                return "Sal de la glorieta" + via;
            case "merge":
                return "Incorpórate" + via;
            case "on ramp":
                return "Toma la rampa" + via;
            case "off ramp":
                return "Toma la salida" + via;
            case "fork":
                return cap(dir.isEmpty() ? "toma el desvío" : dir.replace("gira", "toma el desvío")) + via;
            case "end of road":
                return "Al final de la vía, " + (dir.isEmpty() ? "continúa" : dir) + via;
            case "new name":
            case "continue":
                return "Continúa" + via;
            default:
                return cap(dir.isEmpty() ? "continúa" : dir) + via;
        }
    }

    static String ordinal(int n) {
        String[] o = {"", "primera", "segunda", "tercera", "cuarta", "quinta", "sexta", "séptima", "octava"};
        return n < o.length ? o[n] : n + "ª";
    }

    /** "1.2 km" o "350 m". */
    public static String distance(double m) {
        if (m >= 1000) return String.format(java.util.Locale.US, "%.1f km", m / 1000);
        return String.format(java.util.Locale.US, "%.0f m", Math.max(0, Math.round(m / 10.0) * 10.0));
    }
}
