package com.machine.outdoors.scannercarro.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.TypedValue;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.core.widget.NestedScrollView;

import com.machine.outdoors.scannercarro.R;
import com.machine.outdoors.scannercarro.model.DiagnosticReport;
import com.machine.outdoors.scannercarro.model.TelemetryData;
import com.machine.outdoors.scannercarro.model.VehicleInfo;
import com.machine.outdoors.scannercarro.model.VehicleProfile;
import com.machine.outdoors.scannercarro.obd.BtLog;
import com.machine.outdoors.scannercarro.obd.EmulatedElmLink;
import com.machine.outdoors.scannercarro.obd.ObdManager;
import com.machine.outdoors.scannercarro.view.CircularGaugeView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    /** Arranca en modo demostración: adb shell am start -n ... --ez demo true */
    public static final String EXTRA_DEMO = "demo";

    private static final int REQ_LOCATION_PERMS = 102;
    private static final String PREFS_NAME = "MachineScannerPrefs";
    private static final String KEY_ODOMETER = "odometer_km";
    private static final String KEY_ENGINE_HOURS = "engine_hours";
    private static final String KEY_LAST_DEVICE = "last_bluetooth_mac";
    private static final String KEY_LAST_VEHICLE = "last_vehicle_key";
    private static final long PERSIST_INTERVAL_MS = 5000;

    private enum LinkState { DISCONNECTED, CONNECTING, CONNECTED, DEMO, ERROR }

    private enum Page { DASH, MAP, DIAG }

    // Vistas
    private CircularGaugeView gaugeSpeed;
    private CircularGaugeView gaugeRpm;
    private DashWidgets.MetricCard cardCoolant, cardOil, cardAmbient, cardBattery, cardLoad,
            cardMap, cardThrottle, cardEconomy, cardStft, cardLtft;
    private DashWidgets.InfoCell infoFuel, infoRange, infoOdometer, infoEngineHours, infoVehicle;
    private TextView tvAmbientVal, tvStatusBadge, tvLastUpdated, tvGpsCoords, tvAltitude, tvVehicleSub;
    private ImageView btnBluetooth, ivGps, ivSignal;
    private NestedScrollView scrollDash;
    private View pageMapView, pageDiagView;
    private TextView tvDashTitle;

    // Páginas
    private Page page = Page.DASH;
    private MapPage mapPage;
    private DiagPage diagPage;
    private BluetoothSetup btSetup;

    // Estado
    private ObdManager obdManager;
    private TelemetryData currentData = new TelemetryData();
    private SharedPreferences prefs;
    private VehicleProfile profile;
    private LinkState linkState = LinkState.DISCONNECTED;
    private boolean demoActive = false;
    /** Intento automático al abrir la app: si falla no se interrumpe con un diálogo. */
    private boolean silentAttempt = false;
    /** La conexión actual ya entregó datos (los errores posteriores son desconexiones). */
    private boolean sessionHadData = false;
    private AlertDialog errorDialog;
    private long lastAutoAttemptMs;
    private boolean odometerKnown;
    private float engineHours;
    private long lastTelemetryMs;
    private long lastPersistMs;

    // GPS
    private LocationManager locationManager;
    private Location lastLocation;
    private final LocationListener locationListener = new LocationListener() {
        @Override public void onLocationChanged(@NonNull Location location) {
            onNewLocation(location);
        }
        @Override public void onProviderEnabled(@NonNull String provider) {}
        @Override public void onProviderDisabled(@NonNull String provider) {}
        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        odometerKnown = prefs.contains(KEY_ODOMETER);
        currentData.odometerKm = prefs.getFloat(KEY_ODOMETER, 0f);
        engineHours = prefs.getFloat(KEY_ENGINE_HOURS, 0f);
        // Último vehículo conectado (se reemplaza al leer el VIN en la próxima conexión)
        profile = VehicleProfile.load(prefs, prefs.getString(KEY_LAST_VEHICLE, VehicleProfile.NO_VIN));

        MapPage.configure(this);   // osmdroid: antes de crear el mapa
        setContentView(R.layout.activity_main);
        setupObd();
        mapPage = new MapPage(this, prefs);
        diagPage = new DiagPage(this, obdManager);
        btSetup = new BluetoothSetup(this, this::connectTo);
        initViews();
        requestLocation();

        // Atrás desde Mapa o Diagnóstico vuelve al tablero en lugar de cerrar la app
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (page != Page.DASH) {
                    showPage(Page.DASH);
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                }
            }
        });

        if (getIntent().getBooleanExtra(EXTRA_DEMO, false)) {
            startDemo();
        } else {
            autoConnectLastDevice();
        }
    }

    // ------------------------------------------------------------------ Vistas

    private void initViews() {
        gaugeRpm = findViewById(R.id.gaugeRpm);
        gaugeSpeed = findViewById(R.id.gaugeSpeed);
        gaugeRpm.configure(0f, 7000f, "RPM", "rpm", true);
        gaugeRpm.setRedZoneStart(6f / 7f);
        gaugeSpeed.configure(0f, 200f, "VELOCIDAD", "km/h", false);
        gaugeSpeed.setRedZoneStart(0.9f);

        cardCoolant = DashWidgets.MetricCard.bind(this, R.id.cardCoolant, getString(R.string.label_coolant_temp),
                R.drawable.ic_temp_liquid, null, "°C", 40f, 120f, "C", "H");
        cardOil = DashWidgets.MetricCard.bind(this, R.id.cardOil, getString(R.string.label_oil_temp),
                R.drawable.ic_temp_liquid, null, "°C", 40f, 130f, "C", "H");
        cardAmbient = DashWidgets.MetricCard.bind(this, R.id.cardAmbient, getString(R.string.label_ambient_temp),
                R.drawable.ic_temp_ambient, null, "°C", -10f, 50f, "-10", "50");
        cardBattery = DashWidgets.MetricCard.bind(this, R.id.cardBattery, getString(R.string.label_battery_voltage),
                R.drawable.ic_battery, null, "V", 10f, 16f, "L", "H");
        cardLoad = DashWidgets.MetricCard.bind(this, R.id.cardLoad, getString(R.string.label_engine_load),
                R.drawable.ic_engine, null, "%", 0f, 100f, "0", "100");
        cardMap = DashWidgets.MetricCard.bind(this, R.id.cardMap, getString(R.string.label_manifold_pressure),
                R.drawable.ic_manifold, null, "kPa", 0f, 200f, "0", "200");
        cardThrottle = DashWidgets.MetricCard.bind(this, R.id.cardThrottle, getString(R.string.label_throttle),
                R.drawable.ic_throttle, null, "%", 0f, 100f, "0", "100");
        cardEconomy = DashWidgets.MetricCard.bind(this, R.id.cardEconomy, getString(R.string.label_instant_economy),
                R.drawable.ic_fuel, null, "km/L", 0f, 20f, "0", "20");
        cardStft = DashWidgets.MetricCard.bind(this, R.id.cardStft, getString(R.string.label_stft),
                0, "STFT", "%", -25f, 25f, "-25", "25");
        cardLtft = DashWidgets.MetricCard.bind(this, R.id.cardLtft, getString(R.string.label_ltft),
                0, "LTFT", "%", -25f, 25f, "-25", "25");

        infoFuel = DashWidgets.InfoCell.bind(this, R.id.infoFuel, getString(R.string.label_fuel), R.drawable.ic_fuel, "%");
        if (infoFuel != null) infoFuel.withSub("RANGO: -- km").withBar(0f, 100f);
        infoRange = DashWidgets.InfoCell.bind(this, R.id.infoRange, getString(R.string.label_range), R.drawable.ic_road, "km");
        if (infoRange != null) infoRange.withSub("PROMEDIO: -- km/L");
        infoOdometer = DashWidgets.InfoCell.bind(this, R.id.infoOdometer, getString(R.string.label_odometer), R.drawable.ic_odometer, "km");
        if (infoOdometer != null) infoOdometer.withSub("");
        infoEngineHours = DashWidgets.InfoCell.bind(this, R.id.infoEngineHours, getString(R.string.label_engine_hours), R.drawable.ic_clock, "h");
        infoVehicle = DashWidgets.InfoCell.bind(this, R.id.infoVehicle, "VEHÍCULO", R.drawable.ic_car, "");
        if (infoVehicle != null) infoVehicle.withValueSize(13f).withSub("");

        tvAmbientVal = findViewById(R.id.tvAmbientVal);
        tvStatusBadge = findViewById(R.id.tvStatusBadge);
        tvLastUpdated = findViewById(R.id.tvLastUpdated);
        tvGpsCoords = findViewById(R.id.tvGpsCoords);
        tvAltitude = findViewById(R.id.tvAltitude);
        tvVehicleSub = findViewById(R.id.tvVehicleSub);
        btnBluetooth = findViewById(R.id.btnBluetooth);
        ivGps = findViewById(R.id.ivGps);
        ivSignal = findViewById(R.id.ivSignal);
        scrollDash = findViewById(R.id.scrollDash);

        // Acciones
        btnBluetooth.setOnClickListener(v -> onConnectPressed());
        tvStatusBadge.setOnClickListener(v -> onConnectPressed());
        if (infoOdometer != null) infoOdometer.root.setOnClickListener(v -> {
            if (currentData.odometerFromEcu) {
                Toast.makeText(this, "El odómetro se lee directamente de la ECU", Toast.LENGTH_SHORT).show();
            } else {
                showOdometerCalibrationDialog();
            }
        });
        if (infoVehicle != null) infoVehicle.root.setOnClickListener(v -> showVehicleProfileDialog());
        if (infoFuel != null) infoFuel.root.setOnClickListener(v -> showFillUpDialog());
        if (infoRange != null) infoRange.root.setOnClickListener(v -> showFuelInfoDialog());

        tvDashTitle = findViewById(R.id.tvDashTitle);
        pageMapView = findViewById(R.id.pageMap);
        pageDiagView = findViewById(R.id.pageDiag);
        mapPage.bind(pageMapView);
        mapPage.onResume();
        diagPage.bind(pageDiagView);
        diagPage.onConnectionChanged(obdManager.isConnected());

        findViewById(R.id.navInicio).setOnClickListener(v -> showPage(Page.DASH));
        findViewById(R.id.navTablero).setOnClickListener(v -> showPage(Page.DASH));
        findViewById(R.id.navMapa).setOnClickListener(v -> showPage(Page.MAP));
        findViewById(R.id.navMusica).setOnClickListener(v -> comingSoon("Música"));
        findViewById(R.id.navDiagnostico).setOnClickListener(v -> showPage(Page.DIAG));
        findViewById(R.id.navAjustes).setOnClickListener(v -> showSettingsDialog());

        applyTelemetryData(currentData);
        renderVehicle();
        renderLinkState();
        renderLocation();
        applyPage();
    }

    private void showPage(Page p) {
        if (p == Page.DASH && page == Page.DASH && scrollDash != null) scrollDash.smoothScrollTo(0, 0);
        page = p;
        applyPage();
        if (p == Page.DIAG) diagPage.onShown();
    }

    /** Muestra la página activa, cambia el título y resalta el botón del menú. */
    private void applyPage() {
        scrollDash.setVisibility(page == Page.DASH ? View.VISIBLE : View.GONE);
        pageMapView.setVisibility(page == Page.MAP ? View.VISIBLE : View.GONE);
        pageDiagView.setVisibility(page == Page.DIAG ? View.VISIBLE : View.GONE);
        tvDashTitle.setText(page == Page.MAP ? "MAPA" : page == Page.DIAG ? "DIAGNÓSTICO" : getString(R.string.dashboard_title));

        int activeId = page == Page.MAP ? R.id.navMapa : page == Page.DIAG ? R.id.navDiagnostico : R.id.navTablero;
        int[] navIds = {R.id.navInicio, R.id.navTablero, R.id.navMapa, R.id.navMusica, R.id.navDiagnostico, R.id.navAjustes};
        TypedValue ripple = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);
        int idle = ContextCompat.getColor(this, R.color.dash_label);
        int green = ContextCompat.getColor(this, R.color.dash_green);
        for (int id : navIds) {
            LinearLayout item = findViewById(id);
            boolean active = id == activeId;
            item.setBackgroundResource(active ? R.drawable.bg_nav_active : ripple.resourceId);
            ImageViewCompat.setImageTintList((ImageView) item.getChildAt(0), ColorStateList.valueOf(active ? green : idle));
            ((TextView) item.getChildAt(1)).setTextColor(active ? green : idle);
        }
    }

    private void comingSoon(String section) {
        Toast.makeText(this, section + ": próximamente", Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ OBD2

    private void setupObd() {
        obdManager = new ObdManager();
        obdManager.setInitialOdometer(currentData.odometerKm);
        obdManager.setFuelConfig(profile.fuelConfig());
        obdManager.restoreFuelState(profile.rawFuelSinceFillL, profile.kmSinceFill);
        obdManager.setListener(new ObdManager.ObdListener() {
            @Override
            public void onConnectionStateChanged(String state, boolean isConnected) {
                boolean connecting = !isConnected && state != null && state.startsWith("Conectando");
                if (isConnected) {
                    setLinkState(demoActive ? LinkState.DEMO : LinkState.CONNECTED);
                    if (!demoActive) Toast.makeText(MainActivity.this, "Conectado al escáner OBD2", Toast.LENGTH_SHORT).show();
                } else if (connecting) {
                    sessionHadData = false;
                    setLinkState(LinkState.CONNECTING);
                } else {
                    // demoActive solo lo apaga stopDemo(): este aviso puede llegar al cambiar de conexión
                    persistState();
                    // Tras un error se deja visible "REINTENTAR" en lugar de "DESCONECTADO"
                    setLinkState(linkState == LinkState.ERROR ? LinkState.ERROR : LinkState.DISCONNECTED);
                }
                diagPage.onConnectionChanged(isConnected);
            }

            @Override
            public void onDiagnosticReport(DiagnosticReport report, String message) {
                diagPage.onReport(report, message);
            }

            @Override
            public void onVehicleIdentified(VehicleInfo info) {
                onVehicle(info);
            }

            @Override
            public void onTelemetryReceived(TelemetryData data) {
                sessionHadData = true;
                onTelemetry(data);
            }

            @Override
            public void onError(String message) {
                if (!sessionHadData && !silentAttempt && !demoActive) {
                    showConnectError(message);
                } else if (!sessionHadData && silentAttempt) {
                    Toast.makeText(MainActivity.this, "No se pudo conectar solo con el lector. "
                            + "Toque el ícono de Bluetooth para ver el motivo.", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                }
                setLinkState(LinkState.ERROR);
            }
        });
    }

    /** El vehículo se identificó por su VIN: carga (o crea) su perfil. */
    private void onVehicle(VehicleInfo info) {
        persistState();
        String key = VehicleProfile.keyFor(info.vin);
        profile = VehicleProfile.load(prefs, key);
        profile.applyIdentification(info);
        if (demoActive && EmulatedElmLink.DEMO_VIN.equals(info.vin) && profile.needsSetup()) {
            // Perfil de ejemplo solo para el vehículo emulado
            profile.model = "Demo";
            profile.displacementL = 1.4;
            profile.tankL = 54;
            profile.setupAsked = true;
        }
        profile.save(prefs);
        if (!demoActive) prefs.edit().putString(KEY_LAST_VEHICLE, key).apply();

        obdManager.setFuelConfig(profile.fuelConfig());
        obdManager.restoreFuelState(profile.rawFuelSinceFillL, profile.kmSinceFill);
        renderVehicle();

        if (!info.hasVin()) {
            Toast.makeText(this, "La ECU no entregó el VIN; usando un perfil sin VIN", Toast.LENGTH_LONG).show();
        }
        if (profile.needsSetup() && !profile.setupAsked) {
            profile.setupAsked = true;
            profile.save(prefs);
            showVehicleProfileDialog();
        }
    }

    private void onTelemetry(TelemetryData data) {
        long now = System.currentTimeMillis();
        if (!demoActive && lastTelemetryMs > 0 && data.rpm > 300) {
            long dt = now - lastTelemetryMs;
            if (dt > 0 && dt < 5000) engineHours += dt / 3_600_000f;
        }
        lastTelemetryMs = now;

        currentData = data;
        profile.rawFuelSinceFillL = data.rawFuelSinceFillL;
        profile.kmSinceFill = data.kmSinceFill;
        if (data.odometerFromEcu) odometerKnown = true;
        applyTelemetryData(data);

        if (now - lastPersistMs > PERSIST_INTERVAL_MS) {
            lastPersistMs = now;
            persistState();
        }
    }

    private void persistState() {
        if (profile != null) profile.save(prefs);
        if (demoActive) return;
        SharedPreferences.Editor e = prefs.edit().putFloat(KEY_ENGINE_HOURS, engineHours);
        if (odometerKnown) e.putFloat(KEY_ODOMETER, currentData.odometerKm);
        e.apply();
    }

    /**
     * Conexión automática y silenciosa: al último lector usado o, si no hay, al único
     * lector OBD emparejado (p. ej. recién emparejado desde el menú Bluetooth de la radio).
     */
    private void autoConnectLastDevice() {
        if (demoActive || obdManager.isBusy() || !btSetup.hasConnectPermission()) return;
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) return;
        try {
            if (!adapter.isEnabled()) return;
            String lastMac = prefs.getString(KEY_LAST_DEVICE, null);
            BluetoothDevice device = lastMac != null
                    ? adapter.getRemoteDevice(lastMac)
                    : BluetoothSetup.singleObdBonded(adapter);
            if (device == null) return;
            lastAutoAttemptMs = System.currentTimeMillis();
            silentAttempt = true;
            if (lastMac == null) prefs.edit().putString(KEY_LAST_DEVICE, device.getAddress()).apply();
            BtLog.add("Conexión automática con " + device.getAddress());
            obdManager.connect(device);
        } catch (Exception ignored) {}
    }

    /** Conexión pedida por el usuario: los fallos se explican en un diálogo. */
    private void connectTo(BluetoothDevice device) {
        if (demoActive) stopDemo();
        silentAttempt = false;
        prefs.edit().putString(KEY_LAST_DEVICE, device.getAddress()).apply();
        obdManager.connect(device);
    }

    private void retryLastDevice() {
        String mac = prefs.getString(KEY_LAST_DEVICE, null);
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (mac == null || adapter == null || !btSetup.hasConnectPermission()) {
            showBluetoothDevicePicker();
            return;
        }
        try {
            connectTo(adapter.getRemoteDevice(mac));
        } catch (Exception e) {
            showBluetoothDevicePicker();
        }
    }

    private void showConnectError(String message) {
        if (errorDialog != null && errorDialog.isShowing()) errorDialog.dismiss();
        errorDialog = new AlertDialog.Builder(this)
                .setTitle("No se pudo conectar con el lector")
                .setMessage(message + "\n\nRevise:\n"
                        + "• Que el celular NO esté conectado al lector al mismo tiempo: el ELM327 acepta "
                        + "un solo equipo. Cierre la app en el celular o apague su Bluetooth.\n"
                        + "• Que el carro esté en contacto y el lector tenga la luz encendida.\n"
                        + "• Emparejar el lector desde aquí: Ajustes → Conectar escáner OBD2 → "
                        + "Buscar y emparejar un lector nuevo (PIN 1234 o 0000).\n"
                        + "• Si sigue fallando, abra Ajustes → Diagnóstico de Bluetooth y envíe una foto.")
                .setPositiveButton("Reintentar", (d, w) -> retryLastDevice())
                .setNeutralButton("Diagnóstico", (d, w) ->
                        btSetup.showReport(prefs.getString(KEY_LAST_DEVICE, null)))
                .setNegativeButton("Cerrar", null)
                .show();
    }

    private void onConnectPressed() {
        if (demoActive) {
            stopDemo();
            return;
        }
        showBluetoothDevicePicker();
    }

    private void startDemo() {
        demoActive = true;
        obdManager.connectEmulated();
    }

    private void stopDemo() {
        obdManager.disconnect();
        demoActive = false;
        // Vuelve al último vehículo real
        profile = VehicleProfile.load(prefs, prefs.getString(KEY_LAST_VEHICLE, VehicleProfile.NO_VIN));
        obdManager.setFuelConfig(profile.fuelConfig());
        obdManager.restoreFuelState(profile.rawFuelSinceFillL, profile.kmSinceFill);
        TelemetryData fresh = new TelemetryData();
        fresh.odometerKm = prefs.getFloat(KEY_ODOMETER, 0f);
        currentData = fresh;
        obdManager.setInitialOdometer(fresh.odometerKm);
        setLinkState(LinkState.DISCONNECTED);
        applyTelemetryData(currentData);
        renderVehicle();
    }

    private void setLinkState(LinkState state) {
        linkState = state;
        renderLinkState();
    }

    private void renderLinkState() {
        if (tvStatusBadge == null) return;
        int color;
        String text;
        switch (linkState) {
            case CONNECTED:
                color = DashWidgets.GREEN;
                text = getString(R.string.status_connected);
                break;
            case DEMO:
                color = DashWidgets.AMBER;
                text = "MODO DEMO";
                break;
            case CONNECTING:
                color = DashWidgets.AMBER;
                text = getString(R.string.status_connecting);
                break;
            case ERROR:
                color = DashWidgets.RED;
                text = "NO SE PUDO CONECTAR · TOCA PARA REINTENTAR";
                break;
            default:
                color = DashWidgets.RED;
                text = "DESCONECTADO · TOCA PARA CONECTAR";
        }
        tvStatusBadge.setText(text);
        tvStatusBadge.setTextColor(color);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        int px = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 7, getResources().getDisplayMetrics()));
        dot.setSize(px, px);
        tvStatusBadge.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null);

        boolean live = linkState == LinkState.CONNECTED || linkState == LinkState.DEMO;
        int idle = ContextCompat.getColor(this, R.color.dash_label);
        // Bluetooth verde solo con el lector real; la señal de datos también en demo
        ImageViewCompat.setImageTintList(btnBluetooth, ColorStateList.valueOf(linkState == LinkState.CONNECTED ? DashWidgets.GREEN : idle));
        ImageViewCompat.setImageTintList(ivSignal, ColorStateList.valueOf(live ? DashWidgets.GREEN : idle));
    }

    // ------------------------------------------------------------------ Datos en pantalla

    private static String f0(double v) {
        return String.format(Locale.US, "%.0f", v);
    }

    private static String f1(double v) {
        return String.format(Locale.US, "%.1f", v);
    }

    private static int tempColor(float t, float warn, float danger) {
        return t >= danger ? DashWidgets.RED : t >= warn ? DashWidgets.AMBER : DashWidgets.GREEN;
    }

    private void renderVehicle() {
        if (tvVehicleSub == null) return;
        boolean known = profile.isIdentified();
        String specs = profile.specs();
        String shortSpecs = profile.modelYear > 0 ? String.valueOf(profile.modelYear) : "";
        if (!Double.isNaN(profile.displacementL)) {
            shortSpecs += (shortSpecs.isEmpty() ? "" : " · ") + String.format(Locale.US, "%.1fL", profile.displacementL);
        }
        tvVehicleSub.setText(known
                ? (profile.displayName() + (shortSpecs.isEmpty() ? "" : " · " + shortSpecs))
                : "VEHÍCULO SIN IDENTIFICAR · CONECTA EL ESCÁNER");
        if (infoVehicle != null) {
            infoVehicle.value.setText(known ? profile.displayName() : "SIN IDENTIFICAR");
            String vin = profile.vin.length() == 17 ? "VIN …" + profile.vin.substring(11) : "";
            String sub = vin + (vin.isEmpty() || specs.isEmpty() ? "" : " · ") + specs;
            infoVehicle.sub.setText(sub.isEmpty() ? "TOCA PARA CONFIGURAR" : sub);
        }
    }

    private void applyTelemetryData(TelemetryData d) {
        boolean live = d.isConnected;
        float nan = Float.NaN;

        gaugeRpm.setValue(live ? d.rpm : nan);
        gaugeSpeed.setValue(live ? d.speed : nan);

        // Temperaturas: refrigerante, aceite y AMBIENTE (PID 0146 del lector)
        if (cardCoolant != null) {
            boolean ok = live && d.coolantTemp > 0;
            cardCoolant.set(ok ? f0(d.coolantTemp) : "--", ok ? d.coolantTemp : nan);
            cardCoolant.setBarColor(tempColor(d.coolantTemp, 100f, 108f));
        }
        if (cardOil != null) {
            boolean ok = live && d.oilTemp > 0;
            cardOil.label.setText(d.oilTempEstimated ? "TEMP. ACEITE (EST.)" : getString(R.string.label_oil_temp));
            cardOil.set(ok ? f0(d.oilTemp) : "--", ok ? d.oilTemp : nan);
            cardOil.setBarColor(tempColor(d.oilTemp, 115f, 125f));
        }
        boolean ambOk = live && !Float.isNaN(d.ambientTemp);
        if (cardAmbient != null) cardAmbient.set(ambOk ? f0(d.ambientTemp) : "--", ambOk ? d.ambientTemp : nan);
        if (tvAmbientVal != null) tvAmbientVal.setText(ambOk ? f0(d.ambientTemp) + "°C" : "--°C");

        if (cardBattery != null) {
            boolean ok = d.batteryVoltage > 0;
            cardBattery.set(ok ? f1(d.batteryVoltage) : "--", ok ? d.batteryVoltage : nan);
            cardBattery.setBarColor(d.batteryVoltage < 11.8f ? DashWidgets.RED : DashWidgets.GREEN);
        }
        if (cardLoad != null) cardLoad.set(live ? f0(d.engineLoad) : "--", live ? d.engineLoad : nan);
        if (cardMap != null) cardMap.set(live ? f0(d.manifoldPressure) : "--", live ? d.manifoldPressure : nan);
        if (cardThrottle != null) cardThrottle.set(live ? f0(d.throttlePosition) : "--", live ? d.throttlePosition : nan);
        if (cardStft != null) cardStft.set(live ? f1(d.stft) : "--", live ? d.stft : nan);
        if (cardLtft != null) cardLtft.set(live ? f1(d.ltft) : "--", live ? d.ltft : nan);

        // Consumo instantáneo: km/L en movimiento, L/h detenido, 0 L/h con corte de inyección
        if (cardEconomy != null) {
            if (!live || Float.isNaN(d.fuelRateLph)) {
                cardEconomy.unit.setText("km/L");
                cardEconomy.set("--", nan);
            } else if (d.fuelCut) {
                cardEconomy.unit.setText("L/h · CORTE");
                cardEconomy.set("0.0", 20f);
            } else if (!Float.isNaN(d.instantEconomy)) {
                cardEconomy.unit.setText("km/L");
                cardEconomy.set(f1(d.instantEconomy), d.instantEconomy);
            } else {
                cardEconomy.unit.setText("L/h");
                cardEconomy.set(f1(d.fuelRateLph), nan);
            }
        }

        // Promedio real: desde el último tanqueo lleno; si aún no hay, el del recorrido
        double avg = Double.NaN;
        double fuelSinceFill = profile.calibratedFuelSinceFill();
        if (profile.kmSinceFill > 5 && fuelSinceFill > 0.3) avg = profile.kmSinceFill / fuelSinceFill;
        else if (d.tripKm > 0.5 && d.tripFuelL > 0.02) avg = d.tripKm / d.tripFuelL;

        // Litros restantes: nivel de la ECU × tanque, o tanque lleno − consumido
        double remaining = Double.NaN;
        if (!Double.isNaN(profile.tankL)) {
            if (live && !Float.isNaN(d.fuelLevel)) remaining = d.fuelLevel / 100.0 * profile.tankL;
            else if (profile.lastFillFull) remaining = Math.max(0, profile.tankL - fuelSinceFill);
        }
        double range = remaining * avg;
        boolean rangeOk = !Double.isNaN(range);

        if (infoFuel != null) {
            boolean fuelOk = live && !Float.isNaN(d.fuelLevel);
            infoFuel.value.setText(fuelOk ? f0(d.fuelLevel) : "--");
            infoFuel.sub.setText("RANGO: " + (rangeOk ? f0(range) : "--") + " km");
            infoFuel.bar.setValue(fuelOk ? d.fuelLevel : nan);
            infoFuel.bar.setBarColor(fuelOk && d.fuelLevel < 15f ? DashWidgets.RED : DashWidgets.GREEN);
        }
        if (infoRange != null) {
            infoRange.value.setText(rangeOk ? f0(range) : "--");
            infoRange.sub.setText("PROMEDIO: " + (Double.isNaN(avg) ? "--" : f1(avg)) + " km/L");
        }
        if (infoOdometer != null) {
            boolean odoOk = d.odometerFromEcu || odometerKnown;
            infoOdometer.value.setText(odoOk ? String.format(Locale.US, "%,.0f", d.odometerKm) : "--");
            infoOdometer.sub.setText(d.odometerFromEcu ? "LEÍDO DE LA ECU" : odoOk ? "TOCA PARA AJUSTAR" : "TOCA PARA INGRESAR");
        }
        if (infoEngineHours != null) infoEngineHours.value.setText(f1(engineHours));

        // Mapa: alcance total y seguro (dejando 10 % del tanque de reserva)
        MapPage.Fuel f = new MapPage.Fuel();
        f.obdLive = live;
        f.obdSpeed = live ? d.speed : nan;
        f.avgKmL = avg;
        if (!Double.isNaN(avg)) {
            f.avgLabel = profile.kmSinceFill > 5 && fuelSinceFill > 0.3
                    ? String.format(Locale.US, "ÚLTIMOS %.0f km", profile.kmSinceFill)
                    : String.format(Locale.US, "ESTE RECORRIDO · %.1f km", d.tripKm);
        }
        f.rangeKm = range;
        if (!Double.isNaN(profile.tankL)) {
            f.reserveL = profile.tankL * 0.10;
            f.safeKm = Math.max(0, remaining - f.reserveL) * avg;
            f.fuelPct = live && !Float.isNaN(d.fuelLevel) ? d.fuelLevel : remaining / profile.tankL * 100.0;
        }
        mapPage.onFuel(f);

        if (tvLastUpdated != null) tvLastUpdated.setText("ACTUALIZADO: " + d.lastUpdated);
    }

    // ------------------------------------------------------------------ GPS

    private void requestLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            startGps();
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQ_LOCATION_PERMS);
        }
    }

    @SuppressLint("MissingPermission")
    private void startGps() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) return;
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        if (locationManager == null) return;
        try {
            Location last = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (last != null) onNewLocation(last);
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000, 0f, locationListener);
        } catch (Exception ignored) {}
    }

    private void onNewLocation(Location location) {
        lastLocation = location;
        renderLocation();
        mapPage.onLocation(location);
    }

    private static String dms(double deg, boolean lat) {
        String hemi = lat ? (deg >= 0 ? "N" : "S") : (deg >= 0 ? "E" : "W");
        double a = Math.abs(deg);
        int d = (int) a;
        double minF = (a - d) * 60.0;
        int m = (int) minF;
        int s = (int) Math.round((minF - m) * 60.0);
        if (s == 60) { s = 0; m++; }
        if (m == 60) { m = 0; d++; }
        return String.format(Locale.US, "%d°%02d'%02d\" %s", d, m, s, hemi);
    }

    private void renderLocation() {
        if (tvGpsCoords == null) return;
        boolean fix = lastLocation != null;
        if (fix) {
            tvGpsCoords.setText(dms(lastLocation.getLatitude(), true) + "   " + dms(lastLocation.getLongitude(), false));
            tvAltitude.setText(lastLocation.hasAltitude()
                    ? String.format(Locale.US, "ALTITUD: %.0f m", lastLocation.getAltitude())
                    : "ALTITUD: -- m");
        } else {
            tvGpsCoords.setText("GPS: sin señal");
            tvAltitude.setText("ALTITUD: -- m");
        }
        int idle = ContextCompat.getColor(this, R.color.dash_label);
        ImageViewCompat.setImageTintList(ivGps, ColorStateList.valueOf(fix ? DashWidgets.GREEN : idle));
    }

    // ------------------------------------------------------------------ Rotación

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        mapPage.detach();
        setContentView(R.layout.activity_main);
        initViews();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        boolean granted = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (requestCode == REQ_LOCATION_PERMS && granted) {
            startGps();
        } else if (requestCode == BluetoothSetup.REQ_CONNECT && granted) {
            showBluetoothDevicePicker();
        } else if (requestCode == BluetoothSetup.REQ_SCAN) {
            if (granted) {
                btSetup.startScan();
            } else {
                Toast.makeText(this, "Sin ese permiso Android no deja buscar equipos Bluetooth", Toast.LENGTH_LONG).show();
            }
            // En Android 11 o anterior el permiso de búsqueda es el de ubicación: sirve también al GPS
            if (granted && locationManager == null) startGps();
        }
    }

    // ------------------------------------------------------------------ Diálogos

    private void showBluetoothDevicePicker() {
        if (demoActive) stopDemo();
        if (obdManager.isConnected()) {
            obdManager.disconnect();
            Toast.makeText(this, "OBD2 Desconectado", Toast.LENGTH_SHORT).show();
            return;
        }

        btSetup.showPicker();
    }

    private void showSettingsDialog() {
        String demo = demoActive ? "Detener modo demostración" : "Iniciar modo demostración";
        String[] items = {"Conectar escáner OBD2", "Diagnóstico de Bluetooth", "Perfil del vehículo",
                "Registrar tanqueo", "Cálculo de consumo", "Calibrar odómetro", demo};
        new AlertDialog.Builder(this)
                .setTitle("Ajustes")
                .setItems(items, (d, which) -> {
                    switch (which) {
                        case 0: showBluetoothDevicePicker(); break;
                        case 1: btSetup.showReport(prefs.getString(KEY_LAST_DEVICE, null)); break;
                        case 2: showVehicleProfileDialog(); break;
                        case 3: showFillUpDialog(); break;
                        case 4: showFuelInfoDialog(); break;
                        case 5: showOdometerCalibrationDialog(); break;
                        default:
                            if (demoActive) stopDemo(); else startDemo();
                    }
                })
                .setNegativeButton("Cerrar", null)
                .show();
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private EditText numberField(LinearLayout parent, String hint, double value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (!Double.isNaN(value)) e.setText(String.format(Locale.US, "%.1f", value));
        parent.addView(e);
        return e;
    }

    private static double parseOrNaN(EditText e) {
        try {
            double v = Double.parseDouble(e.getText().toString().trim().replace(',', '.'));
            return v > 0 ? v : Double.NaN;
        } catch (Exception ex) {
            return Double.NaN;
        }
    }

    /** Lo leído del carro (solo lectura) + lo que OBD2 no expone (lo indica el usuario). */
    private void showVehicleProfileDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);

        TextView read = new TextView(this);
        StringBuilder sb = new StringBuilder("Leído del vehículo:\n");
        sb.append("• VIN: ").append(profile.vin.isEmpty() ? "no disponible" : profile.vin).append('\n');
        sb.append("• Marca: ").append(profile.manufacturer.isEmpty() ? "--" : profile.manufacturer);
        if (!profile.country.isEmpty()) sb.append(" (").append(profile.country).append(')');
        sb.append("\n• Año modelo: ").append(profile.modelYear > 0 ? String.valueOf(profile.modelYear) : "--");
        if (!profile.fuelType.isEmpty()) sb.append("\n• Combustible: ").append(profile.fuelType);
        if (!profile.obdStandard.isEmpty()) sb.append("\n• Norma: ").append(profile.obdStandard);
        sb.append("\n\nOBD2 no informa el modelo comercial, la cilindrada ni el tamaño del tanque. Indícalos una vez:");
        read.setText(sb);
        box.addView(read);

        EditText model = new EditText(this);
        model.setHint("Modelo (ej. Joy)");
        model.setText(profile.model);
        box.addView(model);
        EditText disp = numberField(box, "Cilindrada en litros (ej. 1.4)", profile.displacementL);
        EditText tank = numberField(box, "Capacidad del tanque en litros (ej. 54)", profile.tankL);

        new AlertDialog.Builder(this)
                .setTitle("Perfil del vehículo")
                .setView(box)
                .setPositiveButton("Guardar", (d, w) -> {
                    profile.model = model.getText().toString().trim();
                    profile.displacementL = parseOrNaN(disp);
                    profile.tankL = parseOrNaN(tank);
                    profile.setupAsked = true;
                    profile.save(prefs);
                    obdManager.setFuelConfig(profile.fuelConfig());
                    renderVehicle();
                    applyTelemetryData(currentData);
                })
                .setNegativeButton("Después", null)
                .show();
    }

    /** Registro de tanqueo: calibra el cálculo con los litros reales cargados. */
    private void showFillUpDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(8), dp(22), 0);
        TextView info = new TextView(this);
        info.setText(String.format(Locale.US,
                "Desde el último tanqueo lleno: %.0f km y %.1f L calculados.\n\n"
                        + "Para calibrar, tanquea hasta llenar y escribe los litros que marcó el surtidor. "
                        + "Usa la app en todos los recorridos entre tanqueos.",
                profile.kmSinceFill, profile.calibratedFuelSinceFill()));
        box.addView(info);
        EditText liters = numberField(box, "Litros cargados", Double.NaN);
        CheckBox full = new CheckBox(this);
        full.setText("Llené el tanque completo");
        full.setChecked(true);
        box.addView(full);

        new AlertDialog.Builder(this)
                .setTitle("Registrar tanqueo")
                .setView(box)
                .setPositiveButton("Registrar", (d, w) -> {
                    double l = parseOrNaN(liters);
                    if (Double.isNaN(l)) {
                        Toast.makeText(this, "Escribe los litros cargados", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String msg = profile.registerFill(l, full.isChecked());
                    profile.save(prefs);
                    obdManager.setFuelConfig(profile.fuelConfig());
                    obdManager.restoreFuelState(profile.rawFuelSinceFillL, profile.kmSinceFill);
                    applyTelemetryData(currentData);
                    new AlertDialog.Builder(this).setTitle("Tanqueo").setMessage(msg)
                            .setPositiveButton("OK", null).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /** Explica de dónde sale el consumo mostrado. */
    private void showFuelInfoDialog() {
        TelemetryData d = currentData;
        StringBuilder sb = new StringBuilder();
        sb.append("Fuente del cálculo: ").append(d.fuelSource.isEmpty() ? "sin conexión" : d.fuelSource).append('\n');
        if (!Double.isNaN(profile.displacementL)) {
            sb.append(String.format(Locale.US, "Cilindrada: %.1f L · Eficiencia volumétrica: %.0f%%\n",
                    profile.displacementL, profile.volumetricEff * 100));
        } else {
            sb.append("Cilindrada: sin configurar (necesaria si el carro no tiene sensor MAF)\n");
        }
        sb.append(String.format(Locale.US, "Corrección por tanqueos: ×%.3f (%d calibraciones)\n",
                profile.calibration, profile.calibratedFills));
        if (!Double.isNaN(profile.lastTankKmPerL)) {
            sb.append(String.format(Locale.US, "Consumo real del último tanque: %.1f km/L\n", profile.lastTankKmPerL));
        }
        sb.append(String.format(Locale.US, "\nEste recorrido: %.1f km · %.2f L", d.tripKm, d.tripFuelL));
        if (d.tripFuelL > 0.05) sb.append(String.format(Locale.US, " · %.1f km/L", d.tripKm / d.tripFuelL));
        sb.append(String.format(Locale.US, "\nDesde el último tanqueo lleno: %.1f km · %.2f L",
                profile.kmSinceFill, profile.calibratedFuelSinceFill()));
        sb.append("\n\nEl cálculo usa el aire que mide la ECU, la temperatura de admisión, la mezcla "
                + "comandada (si la ECU la reporta) y los ajustes de combustible (STFT/LTFT), y detecta el corte de inyección "
                + "en bajadas. Registra tus tanqueos llenos para ajustarlo a tu carro.");
        new AlertDialog.Builder(this)
                .setTitle("Cálculo de consumo")
                .setMessage(sb)
                .setPositiveButton("Registrar tanqueo", (x, y) -> showFillUpDialog())
                .setNegativeButton("Cerrar", null)
                .show();
    }

    private void showOdometerCalibrationDialog() {
        if (currentData.odometerFromEcu) {
            Toast.makeText(this, "El odómetro se lee directamente de la ECU", Toast.LENGTH_SHORT).show();
            return;
        }
        EditText input = new EditText(this);
        input.setHint("Kilometraje del tablero");
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (odometerKnown) input.setText(String.format(Locale.US, "%.0f", currentData.odometerKm));

        new AlertDialog.Builder(this)
                .setTitle("Odómetro")
                .setMessage("Esta ECU no informa el odómetro (PID A6). Escribe el kilometraje que marca el tablero; "
                        + "la app lo seguirá sumando con la velocidad.")
                .setView(input)
                .setPositiveButton("Guardar", (d, w) -> {
                    try {
                        float newOdo = Float.parseFloat(input.getText().toString().trim().replace(',', '.'));
                        currentData.odometerKm = newOdo;
                        odometerKnown = true;
                        obdManager.setInitialOdometer(newOdo);
                        prefs.edit().putFloat(KEY_ODOMETER, newOdo).apply();
                        applyTelemetryData(currentData);
                        Toast.makeText(this, "Odómetro actualizado", Toast.LENGTH_SHORT).show();
                    } catch (Exception ignored) {}
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapPage.onResume();
        // Al volver del menú Bluetooth (p. ej. tras emparejar el lector) se intenta conectar solo
        if (System.currentTimeMillis() - lastAutoAttemptMs > 20000) autoConnectLastDevice();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mapPage.onPause();
        persistState();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mapPage.destroy();
        btSetup.release();
        persistState();
        if (obdManager != null) obdManager.disconnect();
        if (locationManager != null) locationManager.removeUpdates(locationListener);
    }
}
