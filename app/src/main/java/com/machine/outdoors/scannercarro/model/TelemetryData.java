package com.machine.outdoors.scannercarro.model;

public class TelemetryData {
    public float speed = 0f;             // km/h (0 - 200)
    public float rpm = 0f;               // RPM (0 - 7000)
    public float coolantTemp = 0f;       // °C (PID 0105: Coolant Temp)
    public float oilTemp = 0f;           // °C
    public float ambientTemp = 24f;      // °C (PID 0146: Ambient Air Temp)
    public float batteryVoltage = 0f;    // V (ATRV: Battery Voltage)
    public float engineLoad = 0f;        // % (PID 0104: Engine Load)
    public float manifoldPressure = 0f;  // kPa (PID 010B: MAP)
    public float throttlePosition = 0f;  // % (PID 0111: TPS)
    public float instantEconomy = 0f;    // km/L
    public float stft = 0f;              // % (PID 0106: Short Term Fuel Trim)
    public float ltft = 0f;              // % (PID 0107: Long Term Fuel Trim)
    public float fuelLevel = 0f;         // % (PID 012F: Real Fuel Level from ECU)
    public float safeRangeKm = 0f;       // km
    public float totalRangeKm = 0f;      // km
    public float odometerKm = 36000f;    // km (Jeep Wrangler odometer base ~36,000 km)
    public float engineHours = 0f;       // h
    public float tripKm = 0f;            // km
    public String tripTime = "00:00 h";
    public String currentGear = "N";
    public String vehicleName = "CHEVROLET JOY 2023 1.4L";
    public String transmission = "MANUAL 5 VEL.";
    public boolean isConnected = false;
    public boolean isSimulated = false;  // Simulation disabled
    public String statusText = "DESCONECTADO";
    public String gpsCoordinates = "25°02'44 N  121°28'17 W";
    public int altitudeMeters = 870;
    public String lastUpdated = "--:--:--";

    public TelemetryData() {}
}
