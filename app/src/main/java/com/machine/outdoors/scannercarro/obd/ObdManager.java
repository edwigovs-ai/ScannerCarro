package com.machine.outdoors.scannercarro.obd;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.machine.outdoors.scannercarro.model.DiagnosticReport;
import com.machine.outdoors.scannercarro.model.DtcCode;
import com.machine.outdoors.scannercarro.model.TelemetryData;
import com.machine.outdoors.scannercarro.model.VehicleInfo;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sesión OBD2 con un ELM327: inicializa el adaptador, detecta qué PIDs soporta la ECU,
 * identifica el vehículo por su VIN y consulta en bucle solo los PIDs disponibles,
 * calculando el consumo con {@link FuelModel}.
 */
public class ObdManager {

    private static final String TAG = "ObdManager";

    public interface ObdListener {
        void onConnectionStateChanged(String state, boolean isConnected);
        void onVehicleIdentified(VehicleInfo info);
        void onTelemetryReceived(TelemetryData data);
        void onError(String message);
        /** Resultado de un escaneo de diagnóstico (o tras borrar códigos). */
        void onDiagnosticReport(DiagnosticReport report, String message);
    }

    private enum Task { SCAN, CLEAR }

    private interface LinkFactory {
        ElmLink open() throws Exception;
    }

    // PIDs del modo 01
    private static final int PID_FUEL_STATUS = 0x03, PID_LOAD = 0x04, PID_COOLANT = 0x05, PID_STFT = 0x06,
            PID_LTFT = 0x07, PID_MAP = 0x0B, PID_RPM = 0x0C, PID_SPEED = 0x0D, PID_IAT = 0x0F, PID_MAF = 0x10,
            PID_THROTTLE = 0x11, PID_OBD_STD = 0x1C, PID_FUEL_LEVEL = 0x2F, PID_LAMBDA = 0x44,
            PID_AMBIENT = 0x46, PID_FUEL_TYPE = 0x51, PID_ETHANOL = 0x52, PID_OIL_TEMP = 0x5C,
            PID_FUEL_RATE = 0x5E, PID_ODOMETER = 0xA6;

    private static final Pattern PATTERN_VOLTAGE = Pattern.compile("(\\d{1,2}\\.\\d{1,2})\\s*V?");

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final TelemetryData telemetryData = new TelemetryData();
    private final SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
    private ObdListener listener;

    private volatile ElmLink link;
    private volatile Thread workerThread;
    private volatile boolean isRunning = false;

    private volatile FuelModel.Config fuelConfig = FuelModel.Config.gasoline(Double.NaN, 0.85, 1.0);
    private volatile boolean fuelFromEcuType = false;
    private PidSupport support = new PidSupport();
    private final ConcurrentLinkedQueue<Task> tasks = new ConcurrentLinkedQueue<>();

    public void setListener(ObdListener listener) {
        this.listener = listener;
    }

    public void setInitialOdometer(float odometer) {
        if (odometer > 0 && !telemetryData.odometerFromEcu) telemetryData.odometerKm = odometer;
    }

    /** Cilindrada, eficiencia volumétrica y factor de calibración del perfil del vehículo. */
    public void setFuelConfig(FuelModel.Config config) {
        FuelModel.Config current = fuelConfig;
        // Conserva el combustible detectado en la ECU (PID 51/52)
        this.fuelConfig = fuelFromEcuType ? config.withFuel(current.stoichAfr, current.densityGPerL) : config;
    }

    /** Restaura los acumulados desde el último tanqueo lleno (persistidos por la app). */
    public synchronized void restoreFuelState(double rawFuelSinceFillL, double kmSinceFill) {
        telemetryData.rawFuelSinceFillL = rawFuelSinceFillL;
        telemetryData.kmSinceFill = kmSinceFill;
    }

    @SuppressLint("MissingPermission")
    public void connect(BluetoothDevice device) {
        String name = device.getName() != null ? device.getName() : device.getAddress();
        start(() -> new BluetoothElmLink(device), name);
    }

    /** Modo demostración: mismo flujo que un carro real contra un ELM327 emulado. */
    public void connectEmulated() {
        start(EmulatedElmLink::new, "vehículo de demostración");
    }

    private void start(LinkFactory factory, String name) {
        disconnect();
        notifyState("Conectando a " + name + "…", false);
        resetSession();
        isRunning = true;
        workerThread = new Thread(() -> {
            try {
                ElmLink opened = factory.open();
                if (workerThread != Thread.currentThread()) {
                    // Se canceló o reemplazó esta sesión mientras se abría el canal
                    opened.close();
                    return;
                }
                link = opened;
                notifyState("Conectado a " + name, true);
                BtLog.add("Conectado a " + name);
                initElm327();
                detectSupportedPids();
                identifyVehicle();
                pollTelemetryLoop();
            } catch (Exception e) {
                // Solo la sesión vigente informa el error (no un intento viejo ya reemplazado)
                if (isRunning && workerThread == Thread.currentThread()) {
                    Log.e(TAG, "Fallo de conexión: " + e.getMessage(), e);
                    BtLog.add("Error: " + e.getMessage());
                    notifyError("Error al conectar con OBD2: " + e.getMessage());
                    disconnect();
                }
            }
        }, "obd-worker");
        workerThread.start();
    }

    /** Datos propios de cada conexión (otro carro puede tener otros sensores). */
    private synchronized void resetSession() {
        TelemetryData d = telemetryData;
        d.tripKm = 0;
        d.tripFuelL = 0;
        d.odometerFromEcu = false;
        d.oilTempEstimated = false;
        d.ambientTemp = Float.NaN;
        d.intakeTemp = Float.NaN;
        d.maf = Float.NaN;
        d.lambda = Float.NaN;
        d.fuelLevel = Float.NaN;
        d.fuelSystemStatus = -1;
        d.fuelSource = "";
        fuelFromEcuType = false;
        fuelConfig = fuelConfig.withFuel(14.7, 745.0);
    }

    public void disconnect() {
        tasks.clear();
        boolean wasActive = isRunning || link != null;
        isRunning = false;
        if (workerThread != null) {
            workerThread.interrupt();
            workerThread = null;
        }
        ElmLink l = link;
        link = null;
        if (l != null) l.close();
        telemetryData.isConnected = false;
        if (wasActive) notifyState("Desconectado", false);
    }

    /** Lee luz Check Engine, monitores y códigos (confirmados, pendientes y permanentes). */
    public boolean requestDiagnosticScan() {
        if (!isConnected()) return false;
        tasks.add(Task.SCAN);
        return true;
    }

    /** Modo 04: borra los códigos y apaga la luz Check Engine (reinicia los monitores). */
    public boolean requestClearCodes() {
        if (!isConnected()) return false;
        tasks.add(Task.CLEAR);
        return true;
    }

    /** Hay una sesión en curso (conectando o conectada). */
    public boolean isBusy() {
        return isRunning;
    }

    public boolean isConnected() {
        return isRunning && link != null;
    }

    private String send(String cmd, int timeoutMs) throws Exception {
        ElmLink l = link;
        if (l == null) throw new java.io.IOException("Sin conexión");
        return l.exchange(cmd, timeoutMs);
    }

    private void initElm327() throws Exception {
        String id = send("ATZ", 2500);   // reinicio (algunos clones tardan en responder)
        BtLog.add("ATZ → " + BtLog.clean(id));
        send("ATE0", 500);   // sin eco
        send("ATL0", 500);   // sin saltos de línea extra
        send("ATS0", 500);   // sin espacios
        send("ATH0", 500);   // sin cabeceras
        send("ATAT1", 500);  // tiempos adaptativos
        send("ATSP0", 800);  // protocolo automático
    }

    private void detectSupportedPids() throws Exception {
        support = new PidSupport();
        // La primera consulta puede tardar mientras el ELM busca el protocolo ("SEARCHING...")
        for (int base = 0x00; base <= 0xA0; base += 0x20) {
            String resp = send(String.format("01%02X", base), base == 0 ? 6000 : 1500);
            if (base == 0) BtLog.add("0100 → " + BtLog.clean(resp));
            if (!support.addResponse(base, resp) || !support.hasNextTable(base)) break;
        }
        Log.i(TAG, "PIDs soportados: " + support.count() + (support.isDetected() ? "" : " (detección fallida)"));
        BtLog.add("PIDs soportados: " + support.count() + (support.isDetected() ? "" : " (la ECU no respondió)"));
    }

    private void identifyVehicle() throws Exception {
        VehicleInfo info = new VehicleInfo();
        info.supportedPids = support.count();
        info.vin = VinDecoder.parseVinResponse(send("0902", 3000));
        BtLog.add("VIN: " + (info.hasVin() ? info.vin : "no disponible"));
        if (info.hasVin()) {
            String[] m = VinDecoder.manufacturer(info.vin);
            info.manufacturer = m[0];
            info.country = m[1];
            info.modelYear = VinDecoder.modelYear(info.vin, Calendar.getInstance().get(Calendar.YEAR));
        }
        if (support.isDetected() && support.has(PID_OBD_STD)) {
            info.obdStandard = obdStandardName(byteA(send("011C", 400), PID_OBD_STD));
        }
        if (support.isDetected() && support.has(PID_FUEL_TYPE)) {
            int type = byteA(send("0151", 400), PID_FUEL_TYPE);
            info.fuelType = fuelTypeName(type);
            applyFuelType(type);
        }
        mainHandler.post(() -> {
            if (listener != null) listener.onVehicleIdentified(info);
        });
    }

    /** Ajusta la estequiometría según el combustible reportado por la ECU. */
    private void applyFuelType(int type) throws Exception {
        double ethanol = Double.NaN;
        if (support.has(PID_ETHANOL)) {
            int a = byteA(send("0152", 400), PID_ETHANOL);
            if (a >= 0) ethanol = a / 255.0;
        }
        double[] fuel;
        switch (type) {
            case 3: fuel = new double[]{9.0, 789}; break;        // etanol
            case 4: fuel = new double[]{14.5, 832}; break;       // diésel
            case 1: case 9: case 0x10:                            // gasolina / bi-combustible / flex
                fuel = Double.isNaN(ethanol) ? new double[]{14.7, 745} : FuelModel.ethanolBlend(ethanol);
                break;
            default: return;
        }
        fuelFromEcuType = true;
        fuelConfig = fuelConfig.withFuel(fuel[0], fuel[1]);
    }

    private void pollTelemetryLoop() throws Exception {
        int cycle = 0;
        long lastPoll = System.currentTimeMillis();
        boolean detected = support.isDetected();
        boolean useFuelRate = detected && support.has(PID_FUEL_RATE);
        boolean useMaf = !useFuelRate && detected && support.has(PID_MAF);
        boolean useMap = !useFuelRate && !useMaf && support.has(PID_MAP);
        TelemetryData d = telemetryData;
        FuelModel.Sample s = new FuelModel.Sample();

        while (isRunning && !Thread.currentThread().isInterrupted()) {
            Task task;
            while ((task = tasks.poll()) != null) runTask(task);

            // --- Rápidos: cada ciclo
            if (support.has(PID_RPM)) d.rpm = twoBytes(send("010C", 300), PID_RPM, d.rpm * 4f) / 4f;
            if (support.has(PID_SPEED)) d.speed = byteA(send("010D", 300), PID_SPEED, d.speed);
            if (support.has(PID_THROTTLE)) d.throttlePosition = byteA(send("0111", 300), PID_THROTTLE, d.throttlePosition * 2.55f) * 100f / 255f;
            if (support.has(PID_LOAD)) d.engineLoad = byteA(send("0104", 300), PID_LOAD, d.engineLoad * 2.55f) * 100f / 255f;
            if (useFuelRate) d.fuelRateLph = twoBytes(send("015E", 300), PID_FUEL_RATE, Float.NaN) / 20f;
            if (useMaf) d.maf = twoBytes(send("0110", 300), PID_MAF, Float.NaN) / 100f;
            if (support.has(PID_MAP)) d.manifoldPressure = byteA(send("010B", 300), PID_MAP, d.manifoldPressure);
            if (detected && support.has(PID_FUEL_STATUS)) d.fuelSystemStatus = (int) byteA(send("0103", 300), PID_FUEL_STATUS, d.fuelSystemStatus);

            // --- Lentos: cada 4 ciclos
            if (cycle % 4 == 0) {
                if (support.has(PID_COOLANT)) d.coolantTemp = byteA(send("0105", 300), PID_COOLANT, d.coolantTemp + 40) - 40;
                if (support.has(PID_IAT)) d.intakeTemp = byteA(send("010F", 300), PID_IAT, d.intakeTemp + 40) - 40;
                if (support.has(PID_STFT)) d.stft = trim(send("0106", 300), PID_STFT, d.stft);
                if (support.has(PID_LTFT)) d.ltft = trim(send("0107", 300), PID_LTFT, d.ltft);
                if (detected && support.has(PID_LAMBDA)) d.lambda = twoBytes(send("0144", 300), PID_LAMBDA, Float.NaN) * 2f / 65536f;
                parseVoltage(send("ATRV", 300));
            }
            // --- Muy lentos: cada 12 ciclos
            if (cycle % 12 == 0) {
                if (support.has(PID_AMBIENT)) d.ambientTemp = byteA(send("0146", 300), PID_AMBIENT, d.ambientTemp + 40) - 40;
                if (support.has(PID_FUEL_LEVEL)) d.fuelLevel = byteA(send("012F", 300), PID_FUEL_LEVEL, d.fuelLevel * 2.55f) * 100f / 255f;
                if (detected && support.has(PID_OIL_TEMP)) {
                    d.oilTemp = byteA(send("015C", 300), PID_OIL_TEMP, d.oilTemp + 40) - 40;
                    d.oilTempEstimated = false;
                }
                if (detected && support.has(PID_ODOMETER)) {
                    float odo = fourBytes(send("01A6", 400), PID_ODOMETER) / 10f;
                    if (odo > 0) {
                        d.odometerKm = odo;
                        d.odometerFromEcu = true;
                    }
                }
            }
            estimateOilTempIfMissing(d);

            long now = System.currentTimeMillis();
            double dt = Math.min(5.0, Math.max(0.01, (now - lastPoll) / 1000.0));
            lastPoll = now;

            // --- Consumo
            s.rpm = d.rpm;
            s.speedKmh = d.speed;
            s.mapKpa = useMap ? d.manifoldPressure : Double.NaN;
            s.iatC = d.intakeTemp;
            s.mafGps = useMaf ? d.maf : Double.NaN;
            s.ecuFuelRateLph = useFuelRate ? d.fuelRateLph : Double.NaN;
            s.lambda = d.lambda;
            s.stft = d.stft;
            s.ltft = d.ltft;
            s.engineLoad = d.engineLoad;
            s.fuelSystemStatus = d.fuelSystemStatus;
            FuelModel.Result r = FuelModel.compute(s, fuelConfig);
            double km = d.speed * dt / 3600.0;

            synchronized (this) {
                d.fuelSource = r.source.label;
                d.fuelCut = r.fuelCut;
                if (Double.isNaN(r.lph)) {
                    d.fuelRateLph = Float.NaN;
                    d.instantEconomy = Float.NaN;
                } else {
                    d.fuelRateLph = (float) r.lph;
                    d.instantEconomy = d.speed > 3 ? (float) Math.min(99.9, d.speed / Math.max(0.001, r.lph)) : Float.NaN;
                    d.tripFuelL += r.lph * dt / 3600.0;
                    d.rawFuelSinceFillL += r.rawLph * dt / 3600.0;
                }
                d.tripKm += km;
                d.kmSinceFill += km;
                if (!d.odometerFromEcu) d.odometerKm += (float) km;

                d.isConnected = true;
                d.lastUpdated = timeFormat.format(new Date());
                TelemetryData snap = d.snapshot();
                mainHandler.post(() -> {
                    if (listener != null && isRunning) listener.onTelemetryReceived(snap);
                });
            }
            cycle++;
            Thread.sleep(20);
        }
    }

    private void runTask(Task task) throws Exception {
        String message = null;
        if (task == Task.CLEAR) {
            String resp = send("04", 5000).replaceAll("\\s", "").toUpperCase(Locale.US);
            message = resp.contains("44")
                    ? "Códigos borrados. La luz Check Engine se apaga y los monitores quedan incompletos hasta completar ciclos de manejo."
                    : "La ECU no confirmó el borrado (respuesta: " + (resp.isEmpty() ? "sin respuesta" : resp)
                    + "). Intente con el motor apagado y el contacto en ON.";
        }
        DiagnosticReport report = scanDiagnostics();
        String msg = message;
        mainHandler.post(() -> {
            if (listener != null) listener.onDiagnosticReport(report, msg);
        });
    }

    private DiagnosticReport scanDiagnostics() throws Exception {
        DiagnosticReport report;
        Matcher m = match(send("0101", 1500), 0x01, 4);
        if (m != null) {
            String h = m.group(1);
            report = DiagnosticReport.fromStatus(Integer.parseInt(h.substring(0, 2), 16), Integer.parseInt(h.substring(2, 4), 16),
                    Integer.parseInt(h.substring(4, 6), 16), Integer.parseInt(h.substring(6, 8), 16));
        } else {
            report = new DiagnosticReport();
        }
        addCodes(report, send("03", 3000), 0x43, DtcCode.CONFIRMED);
        addCodes(report, send("07", 3000), 0x47, DtcCode.PENDING);
        addCodes(report, send("0A", 3000), 0x4A, DtcCode.PERMANENT);
        report.timestamp = System.currentTimeMillis();
        return report;
    }

    private static void addCodes(DiagnosticReport report, String raw, int mode, String type) {
        for (String code : DtcParser.parse(raw, mode)) report.codes.add(DtcDatabase.lookup(code, type));
    }

    /** Si la ECU no tiene sensor de aceite: estimación, marcada como tal (no es una lectura). */
    private void estimateOilTempIfMissing(TelemetryData d) {
        if (support.isDetected() && support.has(PID_OIL_TEMP)) return;
        if (d.coolantTemp > 0) {
            d.oilTemp = d.coolantTemp > 45 ? Math.round(d.coolantTemp * 0.96f + d.engineLoad * 0.08f) : d.coolantTemp;
            d.oilTempEstimated = true;
        }
    }

    // ------------------------------------------------------------------ Decodificación

    private static Matcher match(String raw, int pid, int bytes) {
        String clean = raw == null ? "" : raw.replaceAll("\\s", "").toUpperCase(Locale.US);
        Matcher m = Pattern.compile(String.format("41%02X([0-9A-F]{%d})", pid, bytes * 2)).matcher(clean);
        return m.find() ? m : null;
    }

    private static int byteA(String raw, int pid) {
        Matcher m = match(raw, pid, 1);
        return m == null ? -1 : Integer.parseInt(m.group(1), 16);
    }

    /** Primer byte de datos, o el valor previo (en unidades crudas) si no hubo respuesta. */
    private static float byteA(String raw, int pid, float previousRaw) {
        int a = byteA(raw, pid);
        return a < 0 ? previousRaw : a;
    }

    private static float twoBytes(String raw, int pid, float previousRaw) {
        Matcher m = match(raw, pid, 2);
        return m == null ? previousRaw : Integer.parseInt(m.group(1), 16);
    }

    private static float fourBytes(String raw, int pid) {
        Matcher m = match(raw, pid, 4);
        return m == null ? -1 : (float) Long.parseLong(m.group(1), 16);
    }

    private static float trim(String raw, int pid, float previous) {
        int a = byteA(raw, pid);
        return a < 0 ? previous : (a - 128) * 100f / 128f;
    }

    private void parseVoltage(String raw) {
        Matcher m = PATTERN_VOLTAGE.matcher(raw == null ? "" : raw);
        if (m.find()) {
            float v = Float.parseFloat(m.group(1));
            if (v >= 9.0f && v <= 16.5f) telemetryData.batteryVoltage = v;
        }
    }

    private static String obdStandardName(int code) {
        switch (code) {
            case 1: return "OBD-II (CARB)";
            case 2: return "OBD (EPA)";
            case 3: return "OBD y OBD-II";
            case 6: return "EOBD (Europa)";
            case 7: return "EOBD y OBD-II";
            case 9: return "EOBD, OBD y OBD-II";
            case 11: return "JOBD (Japón)";
            case 33: return "OBDBr (Brasil)";
            default: return code < 0 ? "" : "Norma OBD " + code;
        }
    }

    private static String fuelTypeName(int code) {
        switch (code) {
            case 1: return "Gasolina";
            case 2: return "Metanol";
            case 3: return "Etanol";
            case 4: return "Diésel";
            case 5: return "GLP";
            case 6: return "GNV";
            case 8: return "Eléctrico";
            case 9: return "Bi-combustible gasolina";
            case 0x10: return "Flex";
            default: return "";
        }
    }

    // ------------------------------------------------------------------ Notificaciones

    private void notifyState(String state, boolean isConnected) {
        mainHandler.post(() -> {
            if (listener != null) listener.onConnectionStateChanged(state, isConnected);
        });
    }

    private void notifyError(String message) {
        mainHandler.post(() -> {
            if (listener != null) listener.onError(message);
        });
    }
}
