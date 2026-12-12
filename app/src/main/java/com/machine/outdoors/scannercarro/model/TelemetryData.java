package com.machine.outdoors.scannercarro.model;

/**
 * Instantánea de la telemetría leída del vehículo. Los valores NaN significan
 * "la ECU no lo reporta / aún sin lectura".
 */
public class TelemetryData implements Cloneable {
    public float speed = 0f;             // km/h (PID 010D)
    public float rpm = 0f;               // RPM (PID 010C)
    public float coolantTemp = 0f;       // °C (PID 0105)
    public float oilTemp = 0f;           // °C (PID 015C, o estimada si la ECU no la tiene)
    public boolean oilTempEstimated = false;
    public float ambientTemp = Float.NaN; // °C (PID 0146)
    public float intakeTemp = Float.NaN;  // °C (PID 010F)
    public float batteryVoltage = 0f;    // V (ATRV)
    public float engineLoad = 0f;        // % (PID 0104)
    public float manifoldPressure = 0f;  // kPa (PID 010B)
    public float maf = Float.NaN;        // g/s (PID 0110)
    public float throttlePosition = 0f;  // % (PID 0111)
    public float stft = 0f;              // % (PID 0106)
    public float ltft = 0f;              // % (PID 0107)
    public float lambda = Float.NaN;     // relación de equivalencia comandada (PID 0144)
    public int fuelSystemStatus = -1;    // PID 0103 (2 = lazo cerrado, 4 = lazo abierto por conducción / corte)
    public float fuelLevel = Float.NaN;  // % (PID 012F)

    // Consumo de combustible
    public float fuelRateLph = Float.NaN;   // L/h ya calibrado
    public float instantEconomy = Float.NaN; // km/L (NaN si el carro está detenido)
    public boolean fuelCut = false;          // corte de inyección en desaceleración
    public String fuelSource = "";           // de dónde sale el cálculo
    public double tripKm = 0;                // recorrido de esta conexión
    public double tripFuelL = 0;             // litros de esta conexión (calibrados)
    public double rawFuelSinceFillL = 0;     // litros SIN calibrar desde el último tanqueo lleno
    public double kmSinceFill = 0;           // km desde el último tanqueo lleno

    public float odometerKm = 0f;
    public boolean odometerFromEcu = false;  // PID 01A6
    public boolean isConnected = false;
    public String lastUpdated = "--:--:--";

    public TelemetryData() {}

    public TelemetryData snapshot() {
        try {
            return (TelemetryData) clone();
        } catch (CloneNotSupportedException e) {
            throw new AssertionError(e);
        }
    }
}
