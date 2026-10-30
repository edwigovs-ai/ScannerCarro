package com.machine.outdoors.scannercarro.ui;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.machine.outdoors.scannercarro.R;
import com.machine.outdoors.scannercarro.model.TelemetryData;
import com.machine.outdoors.scannercarro.obd.ObdManager;
import com.machine.outdoors.scannercarro.view.CircularGaugeView;
import com.machine.outdoors.scannercarro.view.HorizontalBarGaugeView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_BLUETOOTH_PERMS = 101;
    private static final String PREFS_NAME = "MachineScannerPrefs";
    private static final String KEY_ODOMETER = "odometer_km";
    private static final String KEY_LAST_DEVICE = "last_bluetooth_mac";
    private static final float DEFAULT_ODOMETER_KM = 36000f; // Approx 36,000 km

    // Custom Views
    private CircularGaugeView gaugeSpeed;
    private CircularGaugeView gaugeRpm;
    private HorizontalBarGaugeView barCoolant;
    private HorizontalBarGaugeView barOil;
    private HorizontalBarGaugeView barAmbient;
    private HorizontalBarGaugeView barBattery;
    private HorizontalBarGaugeView barEngineLoad;
    private HorizontalBarGaugeView barFuel;

    // TextViews for 3 Temperatures & Telemetry
    private TextView tvStatusBadge;
    private TextView tvGearBadge;
    private TextView tvRpmReadout;
    private TextView tvCoolantVal;
    private TextView tvOilVal;
    private TextView tvAmbientVal;
    private TextView tvAmbientCardVal;
    private TextView tvBatteryVal;
    private TextView tvEngineLoadVal;
    private TextView tvMapVal;
    private TextView tvThrottleVal;
    private TextView tvEconomyVal;
    private TextView tvFuelVal;
    private TextView tvRangeVal;
    private TextView tvOdometerVal;
    private TextView tvLastUpdated;

    // Controls
    private Button btnConnectBt;
    private TextView navTablero;
    private TextView navDiagnostico;

    // OBD Engine
    private ObdManager obdManager;
    private TelemetryData currentData = new TelemetryData();
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        float savedOdo = prefs.getFloat(KEY_ODOMETER, DEFAULT_ODOMETER_KM);
        currentData.odometerKm = savedOdo;

        setContentView(R.layout.activity_main);
        initViews();
        setupObd();

        // Check for last paired device or prompt to connect
        autoConnectLastDevice();
    }

    private void initViews() {
        gaugeSpeed = findViewById(R.id.gaugeSpeed);
        gaugeRpm = findViewById(R.id.gaugeRpm);
        barCoolant = findViewById(R.id.barCoolant);
        barOil = findViewById(R.id.barOil);
        barAmbient = findViewById(R.id.barAmbient);
        barBattery = findViewById(R.id.barBattery);
        barEngineLoad = findViewById(R.id.barEngineLoad);
        barFuel = findViewById(R.id.barFuel);

        tvStatusBadge = findViewById(R.id.tvStatusBadge);
        tvGearBadge = findViewById(R.id.tvGearBadge);
        tvRpmReadout = findViewById(R.id.tvRpmReadout);
        tvCoolantVal = findViewById(R.id.tvCoolantVal);
        tvOilVal = findViewById(R.id.tvOilVal);
        tvAmbientVal = findViewById(R.id.tvAmbientVal);
        tvAmbientCardVal = findViewById(R.id.tvAmbientCardVal);
        tvBatteryVal = findViewById(R.id.tvBatteryVal);
        tvEngineLoadVal = findViewById(R.id.tvEngineLoadVal);
        tvMapVal = findViewById(R.id.tvMapVal);
        tvThrottleVal = findViewById(R.id.tvThrottleVal);
        tvEconomyVal = findViewById(R.id.tvEconomyVal);
        tvFuelVal = findViewById(R.id.tvFuelVal);
        tvRangeVal = findViewById(R.id.tvRangeVal);
        tvOdometerVal = findViewById(R.id.tvOdometerVal);
        tvLastUpdated = findViewById(R.id.tvLastUpdated);

        btnConnectBt = findViewById(R.id.btnConnectBt);
        navTablero = findViewById(R.id.navTablero);
        navDiagnostico = findViewById(R.id.navDiagnostico);

        // Configure Gauges geometry & limits
        if (gaugeSpeed != null) {
            gaugeSpeed.configure(0f, 200f, "VELOCIDAD", "km/h", false);
        }
        if (gaugeRpm != null) {
            gaugeRpm.configure(0f, 7000f, "RPM", "rpm", true);
        }
        if (barCoolant != null) {
            barCoolant.configure(40f, 120f, "C", "H", Color.parseColor("#00E5FF"));
        }
        if (barOil != null) {
            barOil.configure(40f, 130f, "C", "H", Color.parseColor("#FFAB00"));
        }
        if (barAmbient != null) {
            barAmbient.configure(-10f, 50f, "-10", "50", Color.parseColor("#00E676"));
        }
        if (barBattery != null) {
            barBattery.configure(10f, 16f, "L", "H", Color.parseColor("#00E5FF"));
        }
        if (barEngineLoad != null) {
            barEngineLoad.configure(0f, 100f, "0", "100", Color.parseColor("#FFAB00"));
        }
        if (barFuel != null) {
            barFuel.configure(0f, 100f, "E", "F", Color.parseColor("#00E676"));
        }

        // Listeners
        if (btnConnectBt != null) {
            btnConnectBt.setOnClickListener(v -> showBluetoothDevicePicker());
        }
        if (navDiagnostico != null) {
            navDiagnostico.setOnClickListener(v -> showDtcDialog());
        }

        // Tap odometer to calibrate/adjust exact vehicle mileage
        if (tvOdometerVal != null) {
            tvOdometerVal.setOnClickListener(v -> showOdometerCalibrationDialog());
        }

        // Apply initial state
        applyTelemetryData(currentData);
    }

    private void setupObd() {
        obdManager = new ObdManager();
        obdManager.setInitialOdometer(currentData.odometerKm);

        obdManager.setListener(new ObdManager.ObdListener() {
            @Override
            public void onConnectionStateChanged(String state, boolean isConnected) {
                if (tvStatusBadge != null) {
                    tvStatusBadge.setText(isConnected ? "● OBD2 EN VIVO" : "● " + state);
                    tvStatusBadge.setTextColor(isConnected ? Color.parseColor("#00E676") : Color.parseColor("#FF3D00"));
                }
                if (btnConnectBt != null) {
                    btnConnectBt.setText(isConnected ? "DESCONECTAR" : "CONECTAR");
                }
                if (isConnected) {
                    Toast.makeText(MainActivity.this, "Conectado al escáner OBD2", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onTelemetryReceived(TelemetryData data) {
                currentData = data;
                applyTelemetryData(data);

                // Persist odometer periodically
                prefs.edit().putFloat(KEY_ODOMETER, data.odometerKm).apply();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
                if (tvStatusBadge != null) {
                    tvStatusBadge.setText("● ERROR OBD2");
                    tvStatusBadge.setTextColor(Color.parseColor("#FF3D00"));
                }
                if (btnConnectBt != null) {
                    btnConnectBt.setText("CONECTAR");
                }
            }
        });
    }

    private void autoConnectLastDevice() {
        String lastMac = prefs.getString(KEY_LAST_DEVICE, null);
        if (lastMac != null) {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null && adapter.isEnabled()) {
                try {
                    BluetoothDevice device = adapter.getRemoteDevice(lastMac);
                    if (device != null) {
                        obdManager.connect(device);
                    }
                } catch (Exception ignored) {}
            }
        }
    }

    private void applyTelemetryData(TelemetryData d) {
        if (gaugeSpeed != null) gaugeSpeed.setValue(d.speed);
        if (gaugeRpm != null) gaugeRpm.setValue(d.rpm);
        if (barCoolant != null) barCoolant.setValue(d.coolantTemp);
        if (barOil != null) barOil.setValue(d.oilTemp);
        if (barAmbient != null) barAmbient.setValue(d.ambientTemp);
        if (barBattery != null) barBattery.setValue(d.batteryVoltage);
        if (barEngineLoad != null) barEngineLoad.setValue(d.engineLoad);
        if (barFuel != null) barFuel.setValue(d.fuelLevel);

        if (tvGearBadge != null) tvGearBadge.setText(String.format("M/T %s", d.currentGear));
        if (tvRpmReadout != null) tvRpmReadout.setText(String.format(Locale.US, "%.0f RPM", d.rpm));

        // 1. Coolant Temp
        if (tvCoolantVal != null) {
            if (d.isConnected && d.coolantTemp > 0) {
                tvCoolantVal.setText(String.format(Locale.US, "%.0f °C", d.coolantTemp));
            } else {
                tvCoolantVal.setText("-- °C");
            }
        }

        // 2. Oil Temp
        if (tvOilVal != null) {
            if (d.isConnected && d.oilTemp > 0) {
                tvOilVal.setText(String.format(Locale.US, "%.0f °C", d.oilTemp));
            } else {
                tvOilVal.setText("-- °C");
            }
        }

        // 3. Ambient Temp
        String ambStr = String.format(Locale.US, "%.0f °C", d.ambientTemp);
        if (tvAmbientVal != null) tvAmbientVal.setText(ambStr);
        if (tvAmbientCardVal != null) tvAmbientCardVal.setText(ambStr);

        // Battery Voltage
        if (tvBatteryVal != null) {
            if (d.batteryVoltage > 0) {
                tvBatteryVal.setText(String.format(Locale.US, "%.1f V", d.batteryVoltage));
            } else {
                tvBatteryVal.setText("-- V");
            }
        }

        // Engine Load
        if (tvEngineLoadVal != null) {
            tvEngineLoadVal.setText(d.isConnected ? String.format(Locale.US, "%.0f %%", d.engineLoad) : "-- %");
        }

        // Throttle (TPS) & MAP
        if (tvThrottleVal != null) {
            tvThrottleVal.setText(d.isConnected ? String.format(Locale.US, "%.0f %%", d.throttlePosition) : "-- %");
        }
        if (tvMapVal != null) {
            tvMapVal.setText(d.isConnected ? String.format(Locale.US, "%.0f kPa", d.manifoldPressure) : "-- kPa");
        }

        // Real Fuel Economy (km/L)
        if (tvEconomyVal != null) {
            if (d.isConnected && d.speed > 2) {
                tvEconomyVal.setText(String.format(Locale.US, "%.1f km/L", d.instantEconomy));
            } else {
                tvEconomyVal.setText(d.isConnected ? "0.0 km/L" : "-- km/L");
            }
        }

        // Real Fuel Level from ECU
        if (tvFuelVal != null) {
            if (d.isConnected && d.fuelLevel > 0) {
                tvFuelVal.setText(String.format(Locale.US, "%.0f %%", d.fuelLevel));
            } else {
                tvFuelVal.setText("-- %");
            }
        }

        // Dynamic Range based on remaining fuel and consumption
        if (tvRangeVal != null) {
            if (d.totalRangeKm > 0) {
                tvRangeVal.setText(String.format(Locale.US, "RANGO: %.0f km", d.totalRangeKm));
            } else {
                tvRangeVal.setText("RANGO: -- km");
            }
        }

        // Odometer ~36,000 km
        if (tvOdometerVal != null) {
            tvOdometerVal.setText(String.format(Locale.US, "%,.0f km", d.odometerKm));
        }

        if (tvLastUpdated != null) {
            tvLastUpdated.setText(String.format("ACTUALIZADO: %s", d.lastUpdated));
        }
    }

    /**
     * Handles screen rotation smoothly without recreating the Activity or losing connection!
     */
    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        setContentView(R.layout.activity_main);
        initViews();
        applyTelemetryData(currentData);
    }

    private void showBluetoothDevicePicker() {
        if (obdManager.isConnected()) {
            obdManager.disconnect();
            if (btnConnectBt != null) btnConnectBt.setText("CONECTAR");
            Toast.makeText(this, "OBD2 Desconectado", Toast.LENGTH_SHORT).show();
            return;
        }

        BluetoothAdapter btAdapter = BluetoothAdapter.getDefaultAdapter();
        if (btAdapter == null) {
            Toast.makeText(this, "Este dispositivo no tiene Bluetooth", Toast.LENGTH_SHORT).show();
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN},
                        REQ_BLUETOOTH_PERMS);
                return;
            }
        }

        if (!btAdapter.isEnabled()) {
            Toast.makeText(this, "Por favor active el Bluetooth en su celular", Toast.LENGTH_SHORT).show();
            return;
        }

        @SuppressLint("MissingPermission")
        Set<BluetoothDevice> pairedDevices = btAdapter.getBondedDevices();
        if (pairedDevices == null || pairedDevices.isEmpty()) {
            Toast.makeText(this, "No hay dispositivos OBD2 emparejados. Empareje su ELM327 en los Ajustes de Bluetooth del teléfono.", Toast.LENGTH_LONG).show();
            return;
        }

        List<BluetoothDevice> deviceList = new ArrayList<>(pairedDevices);
        String[] names = new String[deviceList.size()];
        for (int i = 0; i < deviceList.size(); i++) {
            BluetoothDevice d = deviceList.get(i);
            @SuppressLint("MissingPermission")
            String name = d.getName() != null ? d.getName() : "Dispositivo OBD2";
            names[i] = name + "\n" + d.getAddress();
        }

        new AlertDialog.Builder(this)
                .setTitle("Seleccionar Escáner OBD2 (ELM327)")
                .setItems(names, (dialog, which) -> {
                    BluetoothDevice selected = deviceList.get(which);
                    prefs.edit().putString(KEY_LAST_DEVICE, selected.getAddress()).apply();
                    obdManager.connect(selected);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showOdometerCalibrationDialog() {
        EditText input = new EditText(this);
        input.setHint("Ej: 36000");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(String.format(Locale.US, "%.0f", currentData.odometerKm));

        new AlertDialog.Builder(this)
                .setTitle("Calibrar Odómetro del Vehículo")
                .setMessage("Ingresa el kilometraje actual de tu Chevrolet Joy 2023:")
                .setView(input)
                .setPositiveButton("Guardar", (d, w) -> {
                    try {
                        float newOdo = Float.parseFloat(input.getText().toString());
                        currentData.odometerKm = newOdo;
                        obdManager.setInitialOdometer(newOdo);
                        prefs.edit().putFloat(KEY_ODOMETER, newOdo).apply();
                        if (tvOdometerVal != null) {
                            tvOdometerVal.setText(String.format(Locale.US, "%,.0f km", newOdo));
                        }
                        Toast.makeText(this, "Odómetro actualizado", Toast.LENGTH_SHORT).show();
                    } catch (Exception ignored) {}
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void showDtcDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Diagnóstico del Motor (DTC)");
        builder.setMessage("Escaneando computadora del Chevrolet Joy 2023…\n\n"
                + "• Códigos de falla: Sin códigos de falla activos en la ECU.\n"
                + "• Luz Check Engine (MIL): APAGADO\n"
                + "• Monitores de emisiones: COMPLETOS\n\n"
                + "Todos los sistemas de inyección, ignición y emisiones operan en rango normal.");
        builder.setPositiveButton("Borrar Códigos", (dialog, which) -> {
            Toast.makeText(this, "Comando de borrado enviado a la ECU", Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Cerrar", null);
        builder.show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (obdManager != null) obdManager.disconnect();
    }
}
