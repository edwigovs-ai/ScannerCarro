package com.machine.outdoors.scannercarro.map;

import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Búsqueda de lugares (Nominatim / OpenStreetMap) y cálculo de rutas (OSRM).
 * Servicios públicos sin llave: Nominatim pide máximo 1 consulta por segundo y un User-Agent propio.
 */
public final class GeoServices {

    public static final String USER_AGENT = "CarInfo-ScannerCarro/1.0 (Android)";
    private static final String NOMINATIM = "https://nominatim.openstreetmap.org";
    private static final String OSRM = "https://router.project-osrm.org";

    public static final class Place {
        public final String name;
        public final String subtitle;
        public final double lat;
        public final double lon;

        public Place(String name, String subtitle, double lat, double lon) {
            this.name = name;
            this.subtitle = subtitle;
            this.lat = lat;
            this.lon = lon;
        }
    }

    public interface Callback<T> {
        void onResult(T result, String error);
    }

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private long lastNominatimMs;

    private <T> void post(Callback<T> cb, T result, String error) {
        main.post(() -> cb.onResult(result, error));
    }

    private String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        c.setRequestProperty("User-Agent", USER_AGENT);
        c.setRequestProperty("Accept-Language", "es");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    private void nominatimThrottle() {
        long wait = 1100 - (System.currentTimeMillis() - lastNominatimMs);
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        lastNominatimMs = System.currentTimeMillis();
    }

    private static Place placeFrom(JSONObject o) {
        String display = o.optString("display_name", "");
        String name = o.optString("name", "");
        String sub = display;
        if (name.isEmpty()) {
            int comma = display.indexOf(',');
            name = comma > 0 ? display.substring(0, comma) : display;
        }
        if (sub.startsWith(name)) sub = sub.substring(name.length()).replaceFirst("^,\\s*", "");
        return new Place(name, sub, Double.parseDouble(o.optString("lat", "0")), Double.parseDouble(o.optString("lon", "0")));
    }

    /** Busca lugares; si se conoce la posición, prioriza los cercanos. */
    public void search(String query, double nearLat, double nearLon, Callback<List<Place>> cb) {
        executor.execute(() -> {
            try {
                StringBuilder url = new StringBuilder(NOMINATIM).append("/search?format=jsonv2&limit=8&q=")
                        .append(URLEncoder.encode(query, "UTF-8"));
                if (!Double.isNaN(nearLat)) {
                    url.append(String.format(Locale.US, "&viewbox=%.4f,%.4f,%.4f,%.4f",
                            nearLon - 1.0, nearLat + 1.0, nearLon + 1.0, nearLat - 1.0));
                }
                nominatimThrottle();
                JSONArray arr = new JSONArray(get(url.toString()));
                List<Place> out = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) out.add(placeFrom(arr.getJSONObject(i)));
                post(cb, out, null);
            } catch (Exception e) {
                post(cb, null, "No se pudo buscar: revisa la conexión a internet");
            }
        });
    }

    /** Nombre del lugar en una coordenada (al mantener presionado el mapa). */
    public void reverse(double lat, double lon, Callback<Place> cb) {
        executor.execute(() -> {
            try {
                nominatimThrottle();
                JSONObject o = new JSONObject(get(String.format(Locale.US,
                        NOMINATIM + "/reverse?format=jsonv2&zoom=16&lat=%.6f&lon=%.6f", lat, lon)));
                Place p = placeFrom(o);
                post(cb, new Place(p.name, p.subtitle, lat, lon), null);
            } catch (Exception e) {
                post(cb, new Place("Punto en el mapa", String.format(Locale.US, "%.5f, %.5f", lat, lon), lat, lon), null);
            }
        });
    }

    /** Ruta en carro con OSRM; si falla devuelve null y el error. */
    public void route(double fromLat, double fromLon, double toLat, double toLon, Callback<RouteInfo> cb) {
        executor.execute(() -> {
            try {
                String url = String.format(Locale.US,
                        OSRM + "/route/v1/driving/%.6f,%.6f;%.6f,%.6f?overview=full&geometries=polyline6&steps=true",
                        fromLon, fromLat, toLon, toLat);
                JSONObject o = new JSONObject(get(url));
                if (!"Ok".equals(o.optString("code"))) {
                    post(cb, null, "No hay ruta por carretera hasta ese punto");
                    return;
                }
                JSONObject r = o.getJSONArray("routes").getJSONObject(0);
                List<double[]> pts = PolylineCodec.decode(r.getString("geometry"), 6);
                JSONObject leg = r.getJSONArray("legs").getJSONObject(0);
                RouteInfo info = new RouteInfo(pts, r.optDouble("distance", 0), r.optDouble("duration", Double.NaN),
                        leg.optString("summary", ""), false);
                JSONArray steps = leg.optJSONArray("steps");
                if (steps != null) {
                    for (int i = 0; i < steps.length(); i++) {
                        JSONObject s = steps.getJSONObject(i);
                        JSONObject m = s.getJSONObject("maneuver");
                        String text = OsrmText.instruction(m.optString("type"), m.optString("modifier", null),
                                s.optString("name", ""), m.optInt("exit", 0));
                        info.steps.add(new RouteInfo.Step(text, s.optDouble("distance", 0)));
                    }
                }
                post(cb, info, null);
            } catch (Exception e) {
                post(cb, null, "Sin conexión con el servidor de rutas");
            }
        });
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
