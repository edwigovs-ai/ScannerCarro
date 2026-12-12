package com.machine.outdoors.scannercarro.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;

import com.machine.outdoors.scannercarro.R;
import com.machine.outdoors.scannercarro.map.GeoServices;
import com.machine.outdoors.scannercarro.map.MapTiles;
import com.machine.outdoors.scannercarro.map.OsrmText;
import com.machine.outdoors.scannercarro.map.RangeOverlay;
import com.machine.outdoors.scannercarro.map.RouteInfo;
import com.machine.outdoors.scannercarro.view.ElevationChartView;
import com.machine.outdoors.scannercarro.view.HorizontalBarGaugeView;
import com.machine.outdoors.scannercarro.view.SpeedArcView;

import org.osmdroid.config.Configuration;
import org.osmdroid.config.IConfigurationProvider;
import org.osmdroid.events.MapEventsReceiver;
import org.osmdroid.tileprovider.MapTileProviderBasic;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.CopyrightOverlay;
import org.osmdroid.views.overlay.MapEventsOverlay;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.Polyline;
import org.osmdroid.views.overlay.ScaleBarOverlay;
import org.osmdroid.views.overlay.TilesOverlay;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Página MAPA (mapa.jpg): satélite oscuro, ruta real, alcance con el combustible y datos del viaje. */
final class MapPage {

    /** Datos de combustible que calcula el tablero. */
    static final class Fuel {
        boolean obdLive;
        float obdSpeed = Float.NaN;
        double avgKmL = Double.NaN;
        String avgLabel = "SIN DATOS";
        double rangeKm = Double.NaN;      // con todo el combustible
        double safeKm = Double.NaN;       // dejando la reserva
        double fuelPct = Double.NaN;
        double reserveL = Double.NaN;
    }

    /** Las vías no son rectas: el radio en el mapa es el alcance dividido por este factor. */
    private static final double ROAD_FACTOR = 1.25;
    private static final double OFF_ROUTE_M = 120;
    private static final long REROUTE_MS = 30_000;
    private static final int MAX_ALT_SAMPLES = 90;

    private static final String K_DEST_LAT = "map_dest_lat", K_DEST_LON = "map_dest_lon",
            K_DEST_NAME = "map_dest_name", K_DEST_SUB = "map_dest_sub", K_SATELLITE = "map_satellite";

    private final Activity activity;
    private final SharedPreferences prefs;
    private final GeoServices geo = new GeoServices();

    // ---- Estado (sobrevive a la rotación)
    private double destLat = Double.NaN, destLon = Double.NaN;
    private String destName = "", destSub = "";
    private RouteInfo route;
    private RouteInfo.Progress progress;
    private boolean routing;
    private long lastRouteMs;
    private String routeError;
    private boolean fitRoutePending;
    private boolean arrivedShown;
    private Location location;
    private float course = Float.NaN;           // rumbo calculado con el desplazamiento
    private Location lastCourseLoc;
    private final List<Float> altitudes = new ArrayList<>();
    private Location lastAltLoc;
    private long lastAltMs;
    private boolean follow = true;
    private boolean headingUp;
    private boolean satellite;
    private GeoPoint savedCenter;
    private double savedZoom = Double.NaN;
    private Fuel fuel = new Fuel();

    // ---- Vistas
    private View root;
    private MapView map;
    private Marker posMarker, destMarker;
    private Polyline routeGlow, routeLine;
    private RangeOverlay rangeOverlay;
    private TilesOverlay labelsOverlay;
    private ImageView btnCompass, btnRecenter;
    private TextView destNameTv, destSubTv, destDist, destTime, destTimeUnit, btnRouteDetails, tvStatus, tvRangeNote;
    private View destStats, btnDestClear, destActions;
    private ScaleBarOverlay scaleBar;
    private CopyrightOverlay copyright;
    private SpeedArcView speedArc;
    private TextView tvAvgCons, tvAvgConsSub, tvSafeRange, tvSafePct, tvElev;
    private HorizontalBarGaugeView safeBar;
    private ElevationChartView elevChart;
    private Cell cRange, cDest, cRoute, cPos;

    MapPage(Activity activity, SharedPreferences prefs) {
        this.activity = activity;
        this.prefs = prefs;
        satellite = prefs.getBoolean(K_SATELLITE, true);
        try {
            destLat = Double.parseDouble(prefs.getString(K_DEST_LAT, "NaN"));
            destLon = Double.parseDouble(prefs.getString(K_DEST_LON, "NaN"));
        } catch (NumberFormatException ignored) {
            destLat = destLon = Double.NaN;
        }
        destName = prefs.getString(K_DEST_NAME, "");
        destSub = prefs.getString(K_DEST_SUB, "");
    }

    /** Debe llamarse antes de crear cualquier MapView. */
    static void configure(Context ctx) {
        IConfigurationProvider cfg = Configuration.getInstance();
        cfg.load(ctx, ctx.getSharedPreferences("osmdroid", Context.MODE_PRIVATE));
        cfg.setUserAgentValue(GeoServices.USER_AGENT);
        File base = new File(ctx.getCacheDir(), "osmdroid");
        cfg.setOsmdroidBasePath(base);
        cfg.setOsmdroidTileCache(new File(base, "tiles"));
        cfg.setTileFileSystemCacheMaxBytes(200L * 1024 * 1024);
    }

    private boolean hasDest() {
        return !Double.isNaN(destLat) && !Double.isNaN(destLon);
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, activity.getResources().getDisplayMetrics()));
    }

    private int color(int res) {
        return ContextCompat.getColor(activity, res);
    }

    private boolean landscape() {
        return activity.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    }

    // ------------------------------------------------------------------ Enlace de vistas

    void bind(View pageRoot) {
        root = pageRoot;
        if (root == null) return;
        FrameLayout holder = root.findViewById(R.id.mapHolder);
        createMap(holder);

        View card = root.findViewById(R.id.destCard);
        destNameTv = card.findViewById(R.id.destName);
        destSubTv = card.findViewById(R.id.destSub);
        destStats = card.findViewById(R.id.destStats);
        destDist = card.findViewById(R.id.destDist);
        destTime = card.findViewById(R.id.destTime);
        destTimeUnit = card.findViewById(R.id.destTimeUnit);
        btnRouteDetails = card.findViewById(R.id.btnRouteDetails);
        btnDestClear = card.findViewById(R.id.btnDestClear);
        destActions = card.findViewById(R.id.destActions);
        card.setOnClickListener(v -> {
            if (hasDest()) showRouteDetails(); else showSearchDialog();
        });
        btnRouteDetails.setOnClickListener(v -> {
            if (hasDest()) showRouteDetails(); else showSearchDialog();
        });
        btnDestClear.setOnClickListener(v -> clearDestination());

        btnCompass = root.findViewById(R.id.btnCompass);
        btnRecenter = root.findViewById(R.id.btnRecenter);
        btnCompass.setOnClickListener(v -> toggleHeadingUp());
        root.findViewById(R.id.btnZoomIn).setOnClickListener(v -> map.getController().zoomIn());
        root.findViewById(R.id.btnZoomOut).setOnClickListener(v -> map.getController().zoomOut());
        btnRecenter.setOnClickListener(v -> recenter());
        root.findViewById(R.id.btnLayers).setOnClickListener(v -> toggleLayer());
        root.findViewById(R.id.btnSearch).setOnClickListener(v -> showSearchDialog());
        tvStatus = root.findViewById(R.id.tvMapStatus);
        // En horizontal la franja flota sobre el mapa: la escala y los créditos van encima de ella
        View strip = root.findViewById(R.id.mapStrip);
        if (strip != null) {
            strip.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int off = v.getHeight() + dp(16);
                scaleBar.setScaleBarOffset(dp(12), off);
                copyright.setOffset(dp(54), off - dp(4));
                if (map != null) map.invalidate();
            });
        }
        tvRangeNote = root.findViewById(R.id.tvRangeNote);

        speedArc = root.findViewById(R.id.speedArc);
        tvAvgCons = root.findViewById(R.id.tvAvgCons);
        tvAvgConsSub = root.findViewById(R.id.tvAvgConsSub);
        tvSafeRange = root.findViewById(R.id.tvSafeRange);
        tvSafePct = root.findViewById(R.id.tvSafePct);
        safeBar = root.findViewById(R.id.safeBar);
        safeBar.configure(0f, 100f, "", "", DashWidgets.GREEN);
        tvElev = root.findViewById(R.id.tvElev);
        elevChart = root.findViewById(R.id.elevChart);

        cRange = new Cell(root.findViewById(R.id.stripRange), "RANGO ALCANZABLE");
        cRange.bar.setVisibility(View.VISIBLE);
        cRange.bar.configure(0f, 100f, "", "", DashWidgets.GREEN);
        cRange.unit.setText("km");
        cDest = new Cell(root.findViewById(R.id.stripDest), "DISTANCIA A DESTINO");
        cDest.unit.setText("km");
        cRoute = new Cell(root.findViewById(R.id.stripRoute), "RUTA");
        cRoute.valueRow.setVisibility(View.GONE);
        cPos = new Cell(root.findViewById(R.id.stripPos), "POSICIÓN");
        cPos.valueRow.setVisibility(View.GONE);
        cPos.l2.setTextColor(color(R.color.dash_text));

        refreshOverlays();
        renderAll();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void createMap(FrameLayout holder) {
        map = new MapView(activity);
        map.setMultiTouchControls(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        // Mosaicos algo más pequeños que 1 px = 1 dp: imagen más nítida y nombres legibles
        map.setTilesScaledToDpi(false);
        map.setTilesScaleFactor(Math.max(1f, activity.getResources().getDisplayMetrics().density * 0.75f));
        map.setHorizontalMapRepetitionEnabled(false);
        map.setVerticalMapRepetitionEnabled(false);
        map.setScrollableAreaLimitLatitude(MapView.getTileSystem().getMaxLatitude(), MapView.getTileSystem().getMinLatitude(), 0);
        map.setMinZoomLevel(3.0);
        map.setMaxZoomLevel(19.0);
        TilesOverlay base = map.getOverlayManager().getTilesOverlay();
        base.setLoadingBackgroundColor(Color.parseColor("#0A0D11"));
        base.setLoadingLineColor(Color.parseColor("#151B22"));
        holder.addView(map, 0, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Toques: el mapa no cede el gesto al desplazamiento de la página y, si se arrastra, deja de seguir
        final int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        final float[] down = new float[2];
        map.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                v.getParent().requestDisallowInterceptTouchEvent(true);
                down[0] = e.getX();
                down[1] = e.getY();
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && follow
                    && (Math.abs(e.getX() - down[0]) > slop || Math.abs(e.getY() - down[1]) > slop || e.getPointerCount() > 1)) {
                follow = false;
                renderControls();
            }
            return false;
        });

        float density = activity.getResources().getDisplayMetrics().density;
        rangeOverlay = new RangeOverlay(density);

        routeGlow = new Polyline();
        Paint g = routeGlow.getOutlinePaint();
        g.setColor(Color.argb(80, 61, 213, 109));
        g.setStrokeWidth(13 * density);
        g.setStrokeCap(Paint.Cap.ROUND);
        g.setStrokeJoin(Paint.Join.ROUND);
        g.setAntiAlias(true);
        routeLine = new Polyline();
        Paint l = routeLine.getOutlinePaint();
        l.setColor(Color.parseColor("#3DD56D"));
        l.setStrokeWidth(4.5f * density);
        l.setStrokeCap(Paint.Cap.ROUND);
        l.setStrokeJoin(Paint.Join.ROUND);
        l.setAntiAlias(true);

        destMarker = new Marker(map);
        destMarker.setIcon(ContextCompat.getDrawable(activity, R.drawable.ic_flag_checkered));
        destMarker.setAnchor(0.16f, 0.97f);
        destMarker.setInfoWindow(null);
        destMarker.setOnMarkerClickListener((m, mv) -> {
            showRouteDetails();
            return true;
        });

        posMarker = new Marker(map);
        Drawable arrow = ContextCompat.getDrawable(activity, R.drawable.ic_nav_arrow);
        posMarker.setIcon(arrow);
        posMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        posMarker.setFlat(true);
        posMarker.setInfoWindow(null);
        posMarker.setOnMarkerClickListener((m, mv) -> true);

        MapEventsOverlay events = new MapEventsOverlay(new MapEventsReceiver() {
            @Override public boolean singleTapConfirmedHelper(GeoPoint p) {
                return false;
            }

            @Override public boolean longPressHelper(GeoPoint p) {
                onLongPress(p);
                return true;
            }
        });
        map.getOverlays().add(events);

        ScaleBarOverlay scale = new ScaleBarOverlay(map);
        scaleBar = scale;
        scale.setCentred(false);
        scale.setAlignBottom(true);
        scale.setAlignRight(false);   // setCentred(false) la deja a la derecha
        scale.setScaleBarOffset(dp(12), dp(14));
        scale.setUnitsOfMeasure(ScaleBarOverlay.UnitsOfMeasure.metric);
        scale.getBarPaint().setColor(Color.parseColor("#D9F1F3F6"));
        scale.getBarPaint().setStrokeWidth(density * 1.5f);
        scale.getTextPaint().setColor(Color.parseColor("#F1F3F6"));
        scale.setTextSize(10 * density);
        scale.setMaxLength(1.4f);
        copyright = new CopyrightOverlay(activity);
        copyright.setTextColor(Color.parseColor("#B3F1F3F6"));
        copyright.setAlignBottom(true);
        copyright.setAlignRight(true);
        copyright.setOffset(dp(6), dp(4));

        applyLayer();
        map.getOverlays().add(rangeOverlay);
        map.getOverlays().add(routeGlow);
        map.getOverlays().add(routeLine);
        map.getOverlays().add(scale);
        map.getOverlays().add(copyright);

        // Vista inicial
        if (savedCenter != null && !Double.isNaN(savedZoom)) {
            map.getController().setZoom(savedZoom);
            map.getController().setCenter(savedCenter);
        } else if (location != null) {
            map.getController().setZoom(15.0);
            map.getController().setCenter(new GeoPoint(location.getLatitude(), location.getLongitude()));
        } else {
            map.getController().setZoom(6.0);
            map.getController().setCenter(new GeoPoint(4.6, -74.1));
        }
        if (headingUp && !Float.isNaN(course)) map.setMapOrientation(-course);
    }

    /** Rumbo: el del GPS si se mueve; si no lo da (o da 0 fijo), el del desplazamiento entre posiciones. */
    private void updateCourse(Location l) {
        if (lastCourseLoc == null) {
            lastCourseLoc = l;
            return;
        }
        float moved = lastCourseLoc.distanceTo(l);
        if (moved >= 8f) {
            float b = lastCourseLoc.bearingTo(l);
            course = b < 0 ? b + 360f : b;
            lastCourseLoc = l;
        } else if (l.hasBearing() && l.getBearing() != 0f && l.hasSpeed() && l.getSpeed() > 2f) {
            course = l.getBearing();
        }
    }

    private void applyLayer() {
        if (labelsOverlay != null) {
            map.getOverlays().remove(labelsOverlay);
            labelsOverlay.onDetach(map);
            labelsOverlay = null;
        }
        TilesOverlay base = map.getOverlayManager().getTilesOverlay();
        if (satellite) {
            map.setTileSource(MapTiles.SATELLITE);
            base.setColorFilter(MapTiles.darkSatelliteFilter());
            labelsOverlay = new TilesOverlay(new MapTileProviderBasic(activity, MapTiles.SATELLITE_LABELS), activity);
            labelsOverlay.setLoadingBackgroundColor(Color.TRANSPARENT);
            labelsOverlay.setLoadingLineColor(Color.TRANSPARENT);
            map.getOverlays().add(0, labelsOverlay);
        } else {
            map.setTileSource(MapTiles.DARK_STREETS);
            base.setColorFilter(null);
        }
        map.invalidate();
    }

    /** Antes de recrear el layout (rotación) o al cerrar. */
    void detach() {
        if (map == null) return;
        savedCenter = (GeoPoint) map.getMapCenter();
        savedZoom = map.getZoomLevelDouble();
        map.onDetach();
        map = null;
        root = null;
    }

    void onResume() {
        if (map != null) map.onResume();
    }

    void onPause() {
        if (map != null) map.onPause();
    }

    void destroy() {
        detach();
        geo.shutdown();
    }

    // ------------------------------------------------------------------ Entradas

    void onLocation(Location l) {
        boolean first = location == null;
        location = l;
        updateCourse(l);
        sampleAltitude(l);
        if (map != null && first && savedCenter == null) {
            map.getController().setZoom(15.0);
            map.getController().setCenter(new GeoPoint(l.getLatitude(), l.getLongitude()));
        }
        if (hasDest()) {
            if (route == null || route.straightLine) {
                if (route == null) route = RouteInfo.straight(l.getLatitude(), l.getLongitude(), destLat, destLon);
                if (!routing && System.currentTimeMillis() - lastRouteMs > (route.straightLine && lastRouteMs > 0 ? 60_000 : 0)) {
                    requestRoute();
                }
            }
            if (route != null) {
                progress = route.progress(l.getLatitude(), l.getLongitude());
                if (!route.straightLine && progress.offRouteM > OFF_ROUTE_M && !routing
                        && System.currentTimeMillis() - lastRouteMs > REROUTE_MS) {
                    requestRoute();   // fuera de la ruta: recalcular
                }
                double toDest = RouteInfo.distance(l.getLatitude(), l.getLongitude(), destLat, destLon);
                if (toDest < 50 && !arrivedShown) {
                    arrivedShown = true;
                    Toast.makeText(activity, "Llegaste a " + destName, Toast.LENGTH_LONG).show();
                }
            }
        }
        if (map != null) {
            GeoPoint p = new GeoPoint(l.getLatitude(), l.getLongitude());
            if (follow) map.getController().animateTo(p);
            if (headingUp && !Float.isNaN(course)) map.setMapOrientation(-course);
        }
        refreshOverlays();
        renderAll();
    }

    void onFuel(Fuel f) {
        fuel = f;
        if (root == null) return;
        renderPanels();
        renderStrip();
        if (map != null) {
            refreshRange();
            map.invalidate();
        }
    }

    private void sampleAltitude(Location l) {
        if (!l.hasAltitude()) return;
        float alt = (float) l.getAltitude();
        if (Build.VERSION.SDK_INT >= 34 && l.hasMslAltitude()) alt = (float) l.getMslAltitudeMeters();
        long now = System.currentTimeMillis();
        boolean moved = lastAltLoc == null || l.distanceTo(lastAltLoc) >= 25;
        if (moved || now - lastAltMs >= 15_000) {
            altitudes.add(alt);
            if (altitudes.size() > MAX_ALT_SAMPLES) altitudes.remove(0);
            lastAltLoc = l;
            lastAltMs = now;
        } else if (!altitudes.isEmpty()) {
            altitudes.set(altitudes.size() - 1, alt);
        }
    }

    // ------------------------------------------------------------------ Destino y ruta

    private void setDestination(GeoServices.Place p) {
        destLat = p.lat;
        destLon = p.lon;
        destName = p.name;
        destSub = p.subtitle;
        prefs.edit().putString(K_DEST_LAT, Double.toString(p.lat)).putString(K_DEST_LON, Double.toString(p.lon))
                .putString(K_DEST_NAME, p.name).putString(K_DEST_SUB, p.subtitle).apply();
        route = null;
        progress = null;
        routeError = null;
        arrivedShown = false;
        lastRouteMs = 0;
        follow = false;
        fitRoutePending = true;
        if (location != null) {
            route = RouteInfo.straight(location.getLatitude(), location.getLongitude(), destLat, destLon);
            progress = route.progress(location.getLatitude(), location.getLongitude());
            requestRoute();
        } else if (map != null) {
            map.getController().animateTo(new GeoPoint(destLat, destLon));
        }
        refreshOverlays();
        renderAll();
    }

    private void clearDestination() {
        destLat = destLon = Double.NaN;
        destName = destSub = "";
        route = null;
        progress = null;
        routeError = null;
        prefs.edit().remove(K_DEST_LAT).remove(K_DEST_LON).remove(K_DEST_NAME).remove(K_DEST_SUB).apply();
        refreshOverlays();
        renderAll();
    }

    private void requestRoute() {
        if (location == null || !hasDest()) return;
        routing = true;
        lastRouteMs = System.currentTimeMillis();
        final double tLat = destLat, tLon = destLon;
        renderStatus();
        geo.route(location.getLatitude(), location.getLongitude(), tLat, tLon, (r, error) -> {
            routing = false;
            if (tLat != destLat || tLon != destLon) return;   // cambió el destino mientras tanto
            if (r != null && r.size() > 1) {
                route = r;
                routeError = null;
            } else {
                routeError = error;
                if (location != null) route = RouteInfo.straight(location.getLatitude(), location.getLongitude(), destLat, destLon);
            }
            if (location != null && route != null) progress = route.progress(location.getLatitude(), location.getLongitude());
            refreshOverlays();
            if (fitRoutePending && r != null) {
                fitRoutePending = false;
                fitRoute();
            }
            renderAll();
        });
    }

    private void fitRoute() {
        if (map == null || route == null || route.size() < 2) return;
        List<GeoPoint> pts = new ArrayList<>();
        for (int i = 0; i < route.size(); i++) pts.add(new GeoPoint(route.lats[i], route.lons[i]));
        BoundingBox b = BoundingBox.fromGeoPoints(pts);
        // Margen extra donde flotan la tarjeta de destino, los controles y (en horizontal) la franja
        double lat = Math.max(b.getLatNorth() - b.getLatSouth(), 0.002);
        double lon = Math.max(b.getLonEast() - b.getLonWest(), 0.002);
        boolean land = landscape();
        BoundingBox box = new BoundingBox(
                Math.min(85, b.getLatNorth() + lat * (land ? 0.5 : 0.95)), b.getLonEast() + lon * 0.25,
                Math.max(-85, b.getLatSouth() - lat * (land ? 0.5 : 0.1)), b.getLonWest() - lon * (land ? 0.1 : 0.1));
        map.post(() -> {
            if (map != null) map.zoomToBoundingBox(box, true, dp(24));
        });
    }

    private void onLongPress(GeoPoint p) {
        Toast.makeText(activity, "Buscando el lugar…", Toast.LENGTH_SHORT).show();
        geo.reverse(p.getLatitude(), p.getLongitude(), (place, err) -> {
            if (place == null) return;
            new AlertDialog.Builder(activity)
                    .setTitle("¿Ir a este lugar?")
                    .setMessage(place.name + (place.subtitle.isEmpty() ? "" : "\n" + place.subtitle))
                    .setPositiveButton("Ir", (d, w) -> setDestination(place))
                    .setNegativeButton("Cancelar", null)
                    .show();
        });
    }

    private void showSearchDialog() {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);
        EditText input = new EditText(activity);
        input.setHint("Lugar, dirección o ciudad");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.addView(input);
        TextView tip = new TextView(activity);
        tip.setText("También puedes mantener presionado un punto del mapa.");
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        box.addView(tip);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Buscar destino")
                .setView(box)
                .setPositiveButton("Buscar", null)
                .setNegativeButton("Cancelar", null)
                .create();
        Runnable doSearch = () -> {
            String q = input.getText().toString().trim();
            if (q.length() < 2) return;
            dialog.dismiss();
            Toast.makeText(activity, "Buscando “" + q + "”…", Toast.LENGTH_SHORT).show();
            double lat = location != null ? location.getLatitude() : Double.NaN;
            double lon = location != null ? location.getLongitude() : Double.NaN;
            geo.search(q, lat, lon, (places, error) -> showResults(q, places, error));
        };
        input.setOnEditorActionListener((v, actionId, ev) -> {
            doSearch.run();
            return true;
        });
        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> doSearch.run()));
        dialog.show();
    }

    private void showResults(String q, List<GeoServices.Place> places, String error) {
        if (places == null || places.isEmpty()) {
            Toast.makeText(activity, error != null ? error : "Sin resultados para “" + q + "”", Toast.LENGTH_LONG).show();
            return;
        }
        if (location != null) {
            final double la = location.getLatitude(), lo = location.getLongitude();
            places = new ArrayList<>(places);
            places.sort((a, b) -> Double.compare(RouteInfo.distance(la, lo, a.lat, a.lon), RouteInfo.distance(la, lo, b.lat, b.lon)));
        }
        final List<GeoServices.Place> sorted = places;
        String[] items = new String[places.size()];
        for (int i = 0; i < places.size(); i++) {
            GeoServices.Place p = places.get(i);
            String dist = "";
            if (location != null) {
                dist = " · " + OsrmText.distance(RouteInfo.distance(location.getLatitude(), location.getLongitude(), p.lat, p.lon));
            }
            String sub = p.subtitle.length() > 70 ? p.subtitle.substring(0, 70) + "…" : p.subtitle;
            items[i] = p.name + dist + "\n" + sub;
        }
        new AlertDialog.Builder(activity)
                .setTitle("Resultados")
                .setItems(items, (d, which) -> setDestination(sorted.get(which)))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showRouteDetails() {
        if (!hasDest()) return;
        StringBuilder sb = new StringBuilder();
        sb.append(destName);
        if (!destSub.isEmpty()) sb.append('\n').append(destSub);
        sb.append("\n\n");
        if (route == null) {
            sb.append(location == null ? "Esperando señal GPS para trazar la ruta." : "Calculando ruta…");
        } else {
            double remaining = progress != null ? progress.remainingM : route.distanceM;
            sb.append("Distancia restante: ").append(OsrmText.distance(remaining)).append('\n');
            double sec = remainingSeconds();
            if (!Double.isNaN(sec)) sb.append("Tiempo estimado: ").append(durationText(sec)).append(" · llegada ").append(eta(sec)).append('\n');
            if (!route.summary.isEmpty()) sb.append("Por: ").append(route.summary).append('\n');
            if (route.straightLine) sb.append("Ruta en línea recta (sin conexión con el servidor de rutas).\n");
            String fuelTxt = fuelVerdict(remaining);
            if (fuelTxt != null) sb.append("Combustible: ").append(fuelTxt).append('\n');
            if (!route.steps.isEmpty()) {
                sb.append("\nIndicaciones:\n");
                int i = 1;
                for (RouteInfo.Step s : route.steps) {
                    sb.append(i++).append(". ").append(s.instruction);
                    if (s.distanceM > 0) sb.append(" — ").append(OsrmText.distance(s.distanceM));
                    sb.append('\n');
                }
            }
            sb.append("\nRutas: OSRM · Datos © OpenStreetMap");
        }
        new AlertDialog.Builder(activity)
                .setTitle("Detalles de ruta")
                .setMessage(sb.toString().trim())
                .setPositiveButton("Cerrar", null)
                .setNeutralButton("Recalcular", (d, w) -> {
                    lastRouteMs = 0;
                    requestRoute();
                })
                .setNegativeButton("Quitar destino", (d, w) -> clearDestination())
                .show();
    }

    // ------------------------------------------------------------------ Controles

    private void toggleHeadingUp() {
        headingUp = !headingUp;
        if (map != null) {
            if (headingUp && !Float.isNaN(course)) map.setMapOrientation(-course);
            if (!headingUp) map.setMapOrientation(0);
        }
        Toast.makeText(activity, headingUp ? "Mapa orientado según el rumbo" : "Mapa con el norte arriba", Toast.LENGTH_SHORT).show();
        renderControls();
    }

    private void recenter() {
        if (location == null) {
            Toast.makeText(activity, "Sin señal GPS todavía", Toast.LENGTH_SHORT).show();
            return;
        }
        follow = true;
        if (map != null) {
            if (map.getZoomLevelDouble() < 13) map.getController().setZoom(16.0);
            map.getController().animateTo(new GeoPoint(location.getLatitude(), location.getLongitude()));
        }
        renderControls();
    }

    private void toggleLayer() {
        satellite = !satellite;
        prefs.edit().putBoolean(K_SATELLITE, satellite).apply();
        if (map != null) applyLayer();
        Toast.makeText(activity, satellite ? "Capa: satélite" : "Capa: calles (modo oscuro)", Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ Dibujo

    private void refreshOverlays() {
        if (map == null) return;
        List<GeoPoint> pts = new ArrayList<>();
        if (route != null) {
            // Muestra solo lo que falta por recorrer cuando hay posición
            for (int i = 0; i < route.size(); i++) pts.add(new GeoPoint(route.lats[i], route.lons[i]));
        }
        routeGlow.setPoints(pts);
        routeLine.setPoints(pts);
        boolean dashed = route != null && route.straightLine;
        routeLine.getOutlinePaint().setPathEffect(dashed ? new DashPathEffect(new float[]{dp(8), dp(6)}, 0) : null);
        routeGlow.setVisible(!dashed);

        if (hasDest()) {
            destMarker.setPosition(new GeoPoint(destLat, destLon));
            if (!map.getOverlays().contains(destMarker)) map.getOverlays().add(destMarker);
        } else {
            map.getOverlays().remove(destMarker);
        }

        if (location != null) {
            posMarker.setPosition(new GeoPoint(location.getLatitude(), location.getLongitude()));
            if (!Float.isNaN(course)) posMarker.setRotation(-course);
            // El marcador de posición siempre encima
            map.getOverlays().remove(posMarker);
            map.getOverlays().add(posMarker);
        }
        refreshRange();
        map.invalidate();
    }

    private void refreshRange() {
        if (location == null || Double.isNaN(fuel.safeKm)) {
            rangeOverlay.set(null, Double.NaN, Double.NaN);
            return;
        }
        rangeOverlay.set(new GeoPoint(location.getLatitude(), location.getLongitude()),
                fuel.safeKm * 1000 / ROAD_FACTOR, fuel.rangeKm * 1000 / ROAD_FACTOR);
    }

    private void renderAll() {
        if (root == null) return;
        renderDestCard();
        renderControls();
        renderStatus();
        renderPanels();
        renderStrip();
    }

    private double remainingMeters() {
        if (route == null) return Double.NaN;
        return progress != null ? progress.remainingM : route.distanceM;
    }

    private double remainingSeconds() {
        if (route == null || Double.isNaN(route.durationS)) return Double.NaN;
        double total = route.distanceM;
        return total > 0 ? route.durationS * remainingMeters() / total : route.durationS;
    }

    private static String km(double m) {
        double k = m / 1000.0;
        return k >= 100 ? String.format(Locale.US, "%.0f", k) : String.format(Locale.US, "%.1f", k);
    }

    private static String durationText(double s) {
        long min = Math.round(s / 60.0);
        return min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min";
    }

    private static String eta(double s) {
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(System.currentTimeMillis() + (long) (s * 1000)));
    }

    /** ¿Alcanza el combustible? null si no se sabe. */
    private String fuelVerdict(double remainingM) {
        if (Double.isNaN(remainingM) || Double.isNaN(fuel.rangeKm)) return null;
        double k = remainingM / 1000.0;
        if (!Double.isNaN(fuel.safeKm) && k <= fuel.safeKm) return "suficiente";
        if (k <= fuel.rangeKm) return "llegas usando la reserva";
        return "no alcanza, tanquea antes";
    }

    private void renderDestCard() {
        boolean has = hasDest();
        destNameTv.setText(has ? destName : "Sin destino");
        destSubTv.setText(has ? (destSub.isEmpty() ? String.format(Locale.US, "%.5f, %.5f", destLat, destLon) : destSub)
                : "Busca un lugar o mantén presionado el mapa");
        destStats.setVisibility(has ? View.VISIBLE : View.GONE);
        btnDestClear.setVisibility(has ? View.VISIBLE : View.GONE);
        btnRouteDetails.setText(has ? "DETALLES DE RUTA" : "BUSCAR DESTINO");
        // En horizontal la tarjeta es compacta: tocarla abre los detalles (y desde ahí se quita el destino)
        destActions.setVisibility(has && landscape() ? View.GONE : View.VISIBLE);
        if (!has) return;
        double m = remainingMeters();
        destDist.setText(Double.isNaN(m) ? "--" : km(m));
        double s = remainingSeconds();
        if (Double.isNaN(s)) {
            destTime.setText("--");
            destTimeUnit.setText("min");
        } else {
            long min = Math.round(s / 60.0);
            if (min >= 60) {
                destTime.setText(String.format(Locale.US, "%d:%02d", min / 60, min % 60));
                destTimeUnit.setText("h");
            } else {
                destTime.setText(String.valueOf(min));
                destTimeUnit.setText("min");
            }
        }
    }

    private void renderControls() {
        if (btnRecenter == null) return;
        ImageViewCompat.setImageTintList(btnRecenter, ColorStateList.valueOf(follow ? DashWidgets.GREEN : color(R.color.dash_text)));
        btnCompass.setRotation(map != null ? map.getMapOrientation() : 0f);
        btnCompass.setBackgroundResource(headingUp ? R.drawable.bg_map_button_active : R.drawable.bg_map_button);
    }

    private void renderStatus() {
        if (tvStatus == null) return;
        String msg = null;
        if (location == null) msg = "Esperando señal GPS…";
        else if (routing) msg = "Calculando ruta…";
        else if (hasDest() && routeError != null) msg = routeError + " · línea recta";
        tvStatus.setVisibility(msg == null ? View.GONE : View.VISIBLE);
        if (msg != null) tvStatus.setText(msg);
    }

    private void renderPanels() {
        if (speedArc == null) return;
        float speed = Float.NaN;
        if (fuel.obdLive && !Float.isNaN(fuel.obdSpeed)) speed = fuel.obdSpeed;
        else if (location != null && location.hasSpeed()) speed = location.getSpeed() * 3.6f;
        speedArc.setValue(speed);

        tvAvgCons.setText(Double.isNaN(fuel.avgKmL) ? "--" : String.format(Locale.US, "%.1f", fuel.avgKmL));
        tvAvgConsSub.setText(fuel.avgLabel);

        tvSafeRange.setText(Double.isNaN(fuel.safeKm) ? "--" : String.format(Locale.US, "%.0f", fuel.safeKm));
        boolean pctOk = !Double.isNaN(fuel.fuelPct);
        safeBar.setValue(pctOk ? (float) fuel.fuelPct : Float.NaN);
        safeBar.setBarColor(pctOk && fuel.fuelPct < 15 ? DashWidgets.RED : DashWidgets.GREEN);
        tvSafePct.setText(pctOk ? String.format(Locale.US, "%.0f%%", fuel.fuelPct) : "--%");
        if (tvRangeNote != null) {
            tvRangeNote.setText(Double.isNaN(fuel.reserveL)
                    ? "Configura el tanque en Ajustes › Perfil del vehículo para calcular el alcance."
                    : String.format(Locale.US, "Reserva: %.0f L (10%% del tanque).\nCírculos del mapa: alcance en línea recta aprox.", fuel.reserveL));
        }

        Float alt = altitudes.isEmpty() ? null : altitudes.get(altitudes.size() - 1);
        tvElev.setText(alt == null ? "--" : String.format(Locale.US, "%.0f", alt));
        elevChart.setData(altitudes);
    }

    private void renderStrip() {
        if (cRange == null) return;
        boolean rangeOk = !Double.isNaN(fuel.rangeKm);
        cRange.value.setText(rangeOk ? String.format(Locale.US, "%.0f", fuel.rangeKm) : "--");
        boolean pctOk = !Double.isNaN(fuel.fuelPct);
        cRange.bar.setValue(pctOk ? (float) fuel.fuelPct : Float.NaN);
        cRange.bar.setBarColor(pctOk && fuel.fuelPct < 15 ? DashWidgets.RED : DashWidgets.GREEN);
        cRange.line(cRange.l1, pctOk ? String.format(Locale.US, "%.0f%%", fuel.fuelPct) : null);
        cRange.line(cRange.l3, rangeOk ? "Combustible actual" : "Sin datos de combustible");

        double m = remainingMeters();
        double s = remainingSeconds();
        cDest.value.setText(hasDest() && !Double.isNaN(m) ? km(m) : "--");
        cDest.line(cDest.l3, !hasDest() ? "Sin destino"
                : Double.isNaN(s) ? (route != null && route.straightLine ? "Línea recta" : "Calculando…")
                : durationText(s) + "   ETA " + eta(s));

        if (!hasDest()) {
            cRoute.line(cRoute.l1, "Sin ruta");
            cRoute.line(cRoute.l2, "Elige un destino");
            cRoute.line(cRoute.l3, null);
        } else {
            String name = route != null && !route.summary.isEmpty() ? route.summary : destName;
            cRoute.line(cRoute.l1, name);
            cRoute.line(cRoute.l2, route == null ? "Esperando GPS" : route.straightLine ? "Línea recta (sin ruteo)" : "Por carretera");
            String verdict = fuelVerdict(m);
            cRoute.line(cRoute.l3, verdict == null ? null : "Combustible " + verdict);
            if (verdict != null) {
                cRoute.l3.setTextColor(verdict.startsWith("suf") ? DashWidgets.GREEN
                        : verdict.startsWith("llegas") ? DashWidgets.AMBER : DashWidgets.RED);
            }
        }

        if (location != null) {
            cPos.line(cPos.l1, dms(location.getLatitude(), true));
            cPos.line(cPos.l2, dms(location.getLongitude(), false));
            cPos.line(cPos.l3, location.hasAccuracy() ? String.format(Locale.US, "GPS ±%.0f m", location.getAccuracy()) : "GPS");
            Drawable sig = ContextCompat.getDrawable(activity, R.drawable.ic_signal);
            if (sig != null) {
                sig = sig.mutate();
                sig.setTint(location.getAccuracy() < 25 ? DashWidgets.GREEN : DashWidgets.AMBER);
                sig.setBounds(0, 0, dp(12), dp(12));
            }
            cPos.l3.setCompoundDrawablesRelative(null, null, sig, null);
        } else {
            cPos.line(cPos.l1, "Sin señal GPS");
            cPos.line(cPos.l2, null);
            cPos.line(cPos.l3, null);
        }
    }

    static String dms(double deg, boolean lat) {
        String hemi = lat ? (deg >= 0 ? "N" : "S") : (deg >= 0 ? "E" : "O");
        double a = Math.abs(deg);
        int d = (int) a;
        double minF = (a - d) * 60.0;
        int m = (int) minF;
        int s = (int) Math.round((minF - m) * 60.0);
        if (s == 60) { s = 0; m++; }
        if (m == 60) { m = 0; d++; }
        return String.format(Locale.US, "%d° %02d' %02d\" %s", d, m, s, hemi);
    }

    /** Celda de la franja inferior. */
    private static final class Cell {
        final View valueRow;
        final TextView value, unit, l1, l2, l3;
        final HorizontalBarGaugeView bar;

        Cell(View root, String label) {
            ((TextView) root.findViewById(R.id.cellLabel)).setText(label);
            valueRow = root.findViewById(R.id.cellValueRow);
            value = root.findViewById(R.id.cellValue);
            unit = root.findViewById(R.id.cellUnit);
            bar = root.findViewById(R.id.cellBar);
            l1 = root.findViewById(R.id.cellLine1);
            l2 = root.findViewById(R.id.cellLine2);
            l3 = root.findViewById(R.id.cellLine3);
        }

        void line(TextView tv, String text) {
            tv.setVisibility(text == null ? View.GONE : View.VISIBLE);
            if (text != null) tv.setText(text);
        }
    }
}
