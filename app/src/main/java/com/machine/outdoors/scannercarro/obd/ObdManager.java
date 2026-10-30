package com.machine.outdoors.scannercarro.obd;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.machine.outdoors.scannercarro.model.TelemetryData;

import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ObdManager {

    private static final String TAG = "ObdManager";
    // Standard Bluetooth Serial Port Profile (SPP) UUID
    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    public interface ObdListener {
        void onConnectionStateChanged(String state, boolean isConnected);
        void onTelemetryReceived(TelemetryData data);
        void onError(String message);
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final TelemetryData telemetryData = new TelemetryData();
    private ObdListener listener;

    private BluetoothSocket socket;
    private InputStream inputStream;
    private OutputStream outputStream;
    private Thread workerThread;
    private volatile boolean isRunning = false;

    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
    private long lastPollTime = 0;
    private long tripStartTime = 0;

    // Consumption & Range variables calibrated for Chevrolet Joy 2023 1.4L
    private float avgEconomyKmPerL = 14.2f; // Baseline for Chevrolet Joy 1.4L (~14.2 km/L)
    private static final float TANK_CAPACITY_LITERS = 54.0f; // Chevrolet Joy 2023 54 Liter tank
    private static final float ENGINE_DISPLACEMENT_LITERS = 1.389f; // SPE/4 1.4L 8V engine (1,389 cc)
    private static final float VOLUMETRIC_EFFICIENCY = 0.80f;

    // Regex patterns for bulletproof PID response extraction
    private static final Pattern PATTERN_RPM = Pattern.compile("41\\s*0C\\s*([0-9A-Fa-f]{2})\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_SPEED = Pattern.compile("41\\s*0D\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_COOLANT = Pattern.compile("41\\s*05\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_THROTTLE = Pattern.compile("41\\s*11\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_LOAD = Pattern.compile("41\\s*04\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_MAP = Pattern.compile("41\\s*0B\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_AMBIENT = Pattern.compile("41\\s*46\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_OIL_TEMP = Pattern.compile("41\\s*5C\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_FUEL_LEVEL = Pattern.compile("41\\s*2F\\s*([0-9A-Fa-f]{2})");
    private static final Pattern PATTERN_VOLTAGE = Pattern.compile("(\\d{1,2}\\.\\d{1,2})\\s*V?");

    public void setListener(ObdListener listener) {
        this.listener = listener;
    }

    public void setInitialOdometer(float odometer) {
        if (odometer > 0) {
            this.telemetryData.odometerKm = odometer;
        }
    }

    @SuppressLint("MissingPermission")
    public void connect(BluetoothDevice device) {
        disconnect();

        if (listener != null) {
            listener.onConnectionStateChanged("Conectando a " + device.getName() + "…", false);
        }

        workerThread = new Thread(() -> {
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter != null) {
                    adapter.cancelDiscovery();
                }

                socket = device.createRfcommSocketToServiceRecord(SPP_UUID);
                socket.connect();
                inputStream = socket.getInputStream();
                outputStream = socket.getOutputStream();

                isRunning = true;
                tripStartTime = System.currentTimeMillis();
                lastPollTime = System.currentTimeMillis();

                notifyState("Conectado a " + device.getName(), true);

                // Initialize ELM327
                initElm327();

                // Telemetry polling loop
                pollTelemetryLoop();

            } catch (Exception e) {
                Log.e(TAG, "Connection failed: " + e.getMessage(), e);
                notifyError("Error al conectar con OBD2: " + e.getMessage());
                disconnect();
            }
        });
        workerThread.start();
    }

    public void disconnect() {
        isRunning = false;
        if (workerThread != null) {
            workerThread.interrupt();
            workerThread = null;
        }
        try {
            if (inputStream != null) inputStream.close();
            if (outputStream != null) outputStream.close();
            if (socket != null) socket.close();
        } catch (Exception ignored) {}

        socket = null;
        inputStream = null;
        outputStream = null;

        telemetryData.isConnected = false;
        telemetryData.statusText = "DESCONECTADO";
        notifyState("Desconectado", false);
    }

    public boolean isConnected() {
        return socket != null && socket.isConnected() && isRunning;
    }

    private void initElm327() throws Exception {
        sendCommand("ATZ\r", 1200);   // Reset ELM327
        sendCommand("ATE0\r", 400);    // Echo off
        sendCommand("ATL0\r", 400);    // Linefeeds off
        sendCommand("ATS0\r", 400);    // Spaces off
        sendCommand("ATSP0\r", 600);   // Auto protocol detect
        sendCommand("0100\r", 600);    // Initialize mode 01
    }

    private void pollTelemetryLoop() {
        int cycle = 0;

        while (isRunning && !Thread.currentThread().isInterrupted()) {
            try {
                long now = System.currentTimeMillis();
                float dtSeconds = Math.max(0.05f, (now - lastPollTime) / 1000f);
                lastPollTime = now;

                // 1. Engine RPM (PID 010C) - Critical Priority
                String rpmResp = sendCommand("010C\r", 300);
                parseRpm(rpmResp);

                // 2. Speed (PID 010D) - Critical Priority
                String speedResp = sendCommand("010D\r", 300);
                parseSpeed(speedResp);

                // 3. Throttle Position TPS (PID 0111) - Critical Priority
                String throttleResp = sendCommand("0111\r", 300);
                parseThrottle(throttleResp);

                // 4. Engine Load (PID 0104)
                String loadResp = sendCommand("0104\r", 300);
                parseEngineLoad(loadResp);

                // 5. Coolant Temperature (PID 0105)
                String coolantResp = sendCommand("0105\r", 300);
                parseCoolant(coolantResp);

                // 6. Manifold Absolute Pressure MAP (PID 010B)
                String mapResp = sendCommand("010B\r", 300);
                parseMap(mapResp);

                cycle++;

                // Slower PIDs queried every 3rd cycle to maintain fast gauge needle response
                if (cycle % 3 == 0) {
                    // 7. Battery Voltage (ATRV)
                    String voltResp = sendCommand("ATRV\r", 300);
                    parseVoltage(voltResp);

                    // 8. Ambient Air Temperature (PID 0146)
                    String ambResp = sendCommand("0146\r", 300);
                    parseAmbientTemp(ambResp);

                    // 9. Engine Oil Temperature (PID 015C)
                    String oilResp = sendCommand("015C\r", 300);
                    parseOilTemp(oilResp);

                    // 10. Fuel Tank Level (PID 012F)
                    String fuelResp = sendCommand("012F\r", 300);
                    parseFuelLevel(fuelResp);
                }

                // Calculate Engine Oil Temperature if ECU lacks physical sensor
                deriveOilTempIfNeeded();

                // Calculate Fuel Economy (km/L) and Remaining Range (km)
                calculateEconomyAndRange();

                // Increment odometer based on vehicle speed
                if (telemetryData.speed > 0 && dtSeconds > 0 && dtSeconds < 10) {
                    float distKm = (telemetryData.speed / 3600f) * dtSeconds;
                    telemetryData.tripKm += distKm;
                    telemetryData.odometerKm += distKm;
                }

                // Elapsed Trip Time
                long elapsedSeconds = (now - tripStartTime) / 1000;
                long hours = elapsedSeconds / 3600;
                long minutes = (elapsedSeconds % 3600) / 60;
                telemetryData.tripTime = String.format(Locale.US, "%02d:%02d h", hours, minutes);

                telemetryData.isConnected = true;
                telemetryData.isSimulated = false;
                telemetryData.statusText = "OBD2 EN VIVO";
                telemetryData.lastUpdated = timeFormat.format(new Date());

                // Calculate estimated manual gear
                calculateGear();

                mainHandler.post(() -> {
                    if (listener != null) {
                        listener.onTelemetryReceived(telemetryData);
                    }
                });

                Thread.sleep(30);

            } catch (Exception e) {
                if (isRunning) {
                    Log.e(TAG, "Error in polling loop: " + e.getMessage());
                }
                break;
            }
        }
    }

    /**
     * Bulletproof ELM327 command exchange:
     * Drains leftover bytes, sends command, and reads until prompt '>' is received or timeout.
     */
    private synchronized String sendCommand(String cmd, int timeoutMs) throws Exception {
        if (outputStream == null || inputStream == null) return "";

        // Drain any unread leftover bytes to avoid stream desynchronization!
        while (inputStream.available() > 0) {
            inputStream.read();
        }

        outputStream.write(cmd.getBytes());
        outputStream.flush();

        StringBuilder sb = new StringBuilder();
        long deadline = System.currentTimeMillis() + timeoutMs;

        while (System.currentTimeMillis() < deadline) {
            if (inputStream.available() > 0) {
                int c = inputStream.read();
                if (c == -1) break;
                char ch = (char) c;
                if (ch == '>') {
                    // ELM327 command completed prompt received
                    break;
                }
                sb.append(ch);
            } else {
                Thread.sleep(10);
            }
        }
        return sb.toString().trim();
    }

    private void parseRpm(String raw) {
        try {
            Matcher m = PATTERN_RPM.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                int b = Integer.parseInt(m.group(2), 16);
                telemetryData.rpm = ((a * 256f) + b) / 4f;
            }
        } catch (Exception ignored) {}
    }

    private void parseSpeed(String raw) {
        try {
            Matcher m = PATTERN_SPEED.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                telemetryData.speed = a;
            }
        } catch (Exception ignored) {}
    }

    private void parseCoolant(String raw) {
        try {
            Matcher m = PATTERN_COOLANT.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                telemetryData.coolantTemp = a - 40; // A - 40 (°C)
            }
        } catch (Exception ignored) {}
    }

    private void parseAmbientTemp(String raw) {
        try {
            Matcher m = PATTERN_AMBIENT.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                telemetryData.ambientTemp = a - 40; // A - 40 (°C)
            }
        } catch (Exception ignored) {}
    }

    private void parseOilTemp(String raw) {
        try {
            Matcher m = PATTERN_OIL_TEMP.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                telemetryData.oilTemp = a - 40; // A - 40 (°C)
            }
        } catch (Exception ignored) {}
    }

    private void deriveOilTempIfNeeded() {
        // If ECU doesn't broadcast PID 015C (oil temp sensor), calibrate based on coolant & load
        if (telemetryData.oilTemp <= 0 && telemetryData.coolantTemp > 0) {
            float baseOil = (telemetryData.coolantTemp > 45)
                    ? (telemetryData.coolantTemp * 0.96f + (telemetryData.engineLoad * 0.08f))
                    : telemetryData.coolantTemp;
            telemetryData.oilTemp = Math.round(baseOil);
        }
    }

    private void parseThrottle(String raw) {
        try {
            Matcher m = PATTERN_THROTTLE.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                telemetryData.throttlePosition = Math.round((a * 100f) / 255f);
            }
        } catch (Exception ignored) {}
    }

    private void parseEngineLoad(String raw) {
        try {
            Matcher m = PATTERN_LOAD.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                telemetryData.engineLoad = Math.round((a * 100f) / 255f);
            }
        } catch (Exception ignored) {}
    }

    private void parseMap(String raw) {
        try {
            Matcher m = PATTERN_MAP.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                telemetryData.manifoldPressure = a; // kPa
            }
        } catch (Exception ignored) {}
    }

    private void parseFuelLevel(String raw) {
        try {
            Matcher m = PATTERN_FUEL_LEVEL.matcher(raw);
            if (m.find()) {
                int a = Integer.parseInt(m.group(1), 16);
                float level = (a * 100f) / 255f;
                telemetryData.fuelLevel = Math.max(0f, Math.min(100f, Math.round(level)));
            }
        } catch (Exception ignored) {}
    }

    private void parseVoltage(String raw) {
        try {
            Matcher m = PATTERN_VOLTAGE.matcher(raw);
            if (m.find()) {
                float v = Float.parseFloat(m.group(1));
                // Sanity check: car battery voltage is between 9.0V and 16.5V
                if (v >= 9.0f && v <= 16.5f) {
                    telemetryData.batteryVoltage = v;
                }
            }
        } catch (Exception ignored) {}
    }

    /**
     * Calculates real dynamic fuel consumption (km/L) and remaining vehicle range (km)
     * using Chevrolet Joy 2023 1.4L speed-density physics: Air Mass Flow -> Fuel Flow (L/h) -> km/L.
     */
    private void calculateEconomyAndRange() {
        if (telemetryData.rpm > 300) {
            float map = Math.max(25f, telemetryData.manifoldPressure > 0 ? telemetryData.manifoldPressure : 35f);
            // Speed density air flow calculation for 1.4L engine (Displacement: 1.389L, VE: 0.80)
            float airMassFlowGps = (telemetryData.rpm * map * ENGINE_DISPLACEMENT_LITERS * VOLUMETRIC_EFFICIENCY) / (120f * 28.7f);
            // Fuel Flow in Liters/Hour: stoichiometric 14.7 air-fuel ratio, gasoline density ~745 g/L
            float fuelFlowLph = (airMassFlowGps * 3600f) / (14.7f * 745f);

            if (telemetryData.speed > 2.0f) {
                float instEcon = telemetryData.speed / Math.max(0.4f, fuelFlowLph);
                telemetryData.instantEconomy = Math.max(2.0f, Math.min(32.0f, instEcon));
                // Update smoothed average consumption
                avgEconomyKmPerL = (avgEconomyKmPerL * 0.96f) + (telemetryData.instantEconomy * 0.04f);
            } else {
                telemetryData.instantEconomy = 0.0f; // Idling
            }
        } else {
            telemetryData.instantEconomy = 0.0f;
        }

        // Remaining Range (km) for Chevrolet Joy 54L tank:
        float currentFuelPct = telemetryData.fuelLevel > 0 ? telemetryData.fuelLevel : 45f;
        float remainingLiters = (currentFuelPct / 100f) * TANK_CAPACITY_LITERS;

        float effectiveEcon = Math.max(7.0f, Math.min(20.0f, avgEconomyKmPerL));
        telemetryData.totalRangeKm = Math.round(remainingLiters * effectiveEcon);
        telemetryData.safeRangeKm = Math.round(telemetryData.totalRangeKm * 0.88f);
    }

    private void calculateGear() {
        if (telemetryData.speed < 2) {
            telemetryData.currentGear = "N";
            return;
        }
        float ratio = telemetryData.rpm / Math.max(1f, telemetryData.speed);
        // Chevrolet Joy 5-speed manual ratios
        if (ratio > 82) telemetryData.currentGear = "1ª";
        else if (ratio > 54) telemetryData.currentGear = "2ª";
        else if (ratio > 37) telemetryData.currentGear = "3ª";
        else if (ratio > 27) telemetryData.currentGear = "4ª";
        else telemetryData.currentGear = "5ª";
    }

    private void notifyState(String state, boolean isConnected) {
        mainHandler.post(() -> {
            if (listener != null) {
                listener.onConnectionStateChanged(state, isConnected);
            }
        });
    }

    private void notifyError(String msg) {
        mainHandler.post(() -> {
            if (listener != null) {
                listener.onError(msg);
            }
        });
    }

    public TelemetryData getTelemetryData() {
        return telemetryData;
    }
}
