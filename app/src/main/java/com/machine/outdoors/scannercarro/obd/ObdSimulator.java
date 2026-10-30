package com.machine.outdoors.scannercarro.obd;

import android.os.Handler;
import android.os.Looper;

import com.machine.outdoors.scannercarro.model.TelemetryData;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ObdSimulator {

    public interface TelemetryListener {
        void onTelemetryUpdate(TelemetryData data);
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final TelemetryData data = new TelemetryData();
    private TelemetryListener listener;
    private boolean isRunning = false;

    private float simPhase = 0f;
    private int currentGearNum = 3;
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());

    private final Runnable loopRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isRunning) return;
            updateSimulation();
            if (listener != null) {
                listener.onTelemetryUpdate(data);
            }
            handler.postDelayed(this, 100); // 10 Hz refresh
        }
    };

    public void start(TelemetryListener listener) {
        this.listener = listener;
        this.isRunning = true;
        this.data.isSimulated = true;
        this.data.isConnected = true;
        this.data.statusText = "SIMULACIÓN ACTIVA";
        handler.post(loopRunnable);
    }

    public void stop() {
        this.isRunning = false;
        handler.removeCallbacks(loopRunnable);
    }

    private void updateSimulation() {
        simPhase += 0.05f;

        // Smooth wave for throttle
        float throttleNorm = 0.5f + 0.35f * (float) Math.sin(simPhase * 0.4);
        data.throttlePosition = Math.round(throttleNorm * 100f);

        // RPM simulation linked with throttle & gear
        float baseRpm = 1800f + throttleNorm * 2200f + (float) (Math.random() * 80 - 40);
        data.rpm = Math.max(800f, Math.min(6500f, baseRpm));

        // Speed calculation based on RPM and Gear
        if (data.rpm > 3800 && currentGearNum < 5 && Math.sin(simPhase) > 0.8) {
            currentGearNum++;
        } else if (data.rpm < 2100 && currentGearNum > 1 && Math.sin(simPhase) < -0.8) {
            currentGearNum--;
        }
        data.currentGear = currentGearNum + "ª";

        // Speed
        float gearRatio = 0.45f + (currentGearNum * 0.38f);
        data.speed = Math.max(0f, Math.min(180f, (data.rpm / 1000f) * 22f * gearRatio));

        // Engine Load
        data.engineLoad = Math.round(25f + throttleNorm * 45f);

        // Coolant and Oil temperatures
        data.coolantTemp = 90f + 2f * (float) Math.sin(simPhase * 0.1);
        data.oilTemp = 88f + 1.5f * (float) Math.cos(simPhase * 0.1);

        // Battery Voltage
        data.batteryVoltage = 13.8f + 0.15f * (float) Math.sin(simPhase * 0.8);

        // Manifold pressure (kPa)
        data.manifoldPressure = Math.round(30f + throttleNorm * 40f);

        // Instant fuel economy
        if (data.speed > 5f) {
            data.instantEconomy = 8.5f + 2.5f * (float) Math.cos(simPhase * 0.2);
        } else {
            data.instantEconomy = 0f;
        }

        // Fuel trims
        data.stft = -1.6f + 1.2f * (float) Math.sin(simPhase * 0.5);
        data.ltft = 2.3f + 0.5f * (float) Math.cos(simPhase * 0.2);

        // Trip distance increment
        data.tripKm += (data.speed / 3600f) * 0.1f;
        data.odometerKm += (data.speed / 3600f) * 0.1f;

        data.lastUpdated = timeFormat.format(new Date());
    }

    public TelemetryData getCurrentData() {
        return data;
    }
}
