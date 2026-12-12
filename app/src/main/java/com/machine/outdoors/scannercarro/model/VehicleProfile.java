package com.machine.outdoors.scannercarro.model;

import android.content.SharedPreferences;

import com.machine.outdoors.scannercarro.obd.FuelModel;

import java.util.Locale;

/**
 * Perfil de un vehículo, guardado por VIN. Combina lo que se lee del carro (VIN, marca, año,
 * combustible, norma OBD) con lo que el estándar OBD2 no expone y el usuario indica una vez
 * (modelo comercial, cilindrada, capacidad del tanque), más la calibración de consumo
 * aprendida de los tanqueos.
 */
public class VehicleProfile {

    public static final String NO_VIN = "SIN_VIN";
    public static final double DEFAULT_VE = 0.85;

    public final String key;
    // Leído del vehículo
    public String vin = "";
    public String manufacturer = "";
    public String country = "";
    public int modelYear = 0;
    public String fuelType = "";
    public String obdStandard = "";
    // Indicado por el usuario
    public String model = "";
    public double displacementL = Double.NaN;
    public double tankL = Double.NaN;
    public boolean setupAsked = false;
    // Calibración y acumulados de combustible
    public double volumetricEff = DEFAULT_VE;
    public double calibration = 1.0;
    public int calibratedFills = 0;
    public double rawFuelSinceFillL = 0;
    public double kmSinceFill = 0;
    public double pendingLiters = 0;      // tanqueos parciales desde el último lleno
    public boolean lastFillFull = false;
    public double lastTankKmPerL = Double.NaN;

    private VehicleProfile(String key) {
        this.key = key;
    }

    /** Perfil vacío (sin leer de preferencias). */
    public static VehicleProfile empty(String key) {
        return new VehicleProfile(key);
    }

    public static String keyFor(String vin) {
        return vin != null && vin.length() == 17 ? vin : NO_VIN;
    }

    public static VehicleProfile load(SharedPreferences p, String key) {
        VehicleProfile v = new VehicleProfile(key);
        String k = "veh_" + key + "_";
        v.vin = p.getString(k + "vin", NO_VIN.equals(key) ? "" : key);
        v.manufacturer = p.getString(k + "make", "");
        v.country = p.getString(k + "country", "");
        v.modelYear = p.getInt(k + "year", 0);
        v.fuelType = p.getString(k + "fuel", "");
        v.obdStandard = p.getString(k + "obd", "");
        v.model = p.getString(k + "model", "");
        v.displacementL = p.getFloat(k + "disp", Float.NaN);
        v.tankL = p.getFloat(k + "tank", Float.NaN);
        v.setupAsked = p.getBoolean(k + "asked", false);
        v.volumetricEff = p.getFloat(k + "ve", (float) DEFAULT_VE);
        v.calibration = p.getFloat(k + "cal", 1f);
        v.calibratedFills = p.getInt(k + "calFills", 0);
        v.rawFuelSinceFillL = p.getFloat(k + "rawFuel", 0f);
        v.kmSinceFill = p.getFloat(k + "kmFill", 0f);
        v.pendingLiters = p.getFloat(k + "pending", 0f);
        v.lastFillFull = p.getBoolean(k + "lastFull", false);
        v.lastTankKmPerL = p.getFloat(k + "lastTank", Float.NaN);
        return v;
    }

    public void save(SharedPreferences p) {
        String k = "veh_" + key + "_";
        p.edit()
                .putString(k + "vin", vin)
                .putString(k + "make", manufacturer)
                .putString(k + "country", country)
                .putInt(k + "year", modelYear)
                .putString(k + "fuel", fuelType)
                .putString(k + "obd", obdStandard)
                .putString(k + "model", model)
                .putFloat(k + "disp", (float) displacementL)
                .putFloat(k + "tank", (float) tankL)
                .putBoolean(k + "asked", setupAsked)
                .putFloat(k + "ve", (float) volumetricEff)
                .putFloat(k + "cal", (float) calibration)
                .putInt(k + "calFills", calibratedFills)
                .putFloat(k + "rawFuel", (float) rawFuelSinceFillL)
                .putFloat(k + "kmFill", (float) kmSinceFill)
                .putFloat(k + "pending", (float) pendingLiters)
                .putBoolean(k + "lastFull", lastFillFull)
                .putFloat(k + "lastTank", (float) lastTankKmPerL)
                .apply();
    }

    public void applyIdentification(VehicleInfo info) {
        if (info.hasVin()) vin = info.vin;
        if (!info.manufacturer.isEmpty()) manufacturer = info.manufacturer;
        if (!info.country.isEmpty()) country = info.country;
        if (info.modelYear > 0) modelYear = info.modelYear;
        if (!info.fuelType.isEmpty()) fuelType = info.fuelType;
        if (!info.obdStandard.isEmpty()) obdStandard = info.obdStandard;
    }

    public FuelModel.Config fuelConfig() {
        return FuelModel.Config.gasoline(displacementL, volumetricEff, calibration);
    }

    public boolean needsSetup() {
        return Double.isNaN(displacementL) || Double.isNaN(tankL);
    }

    public boolean isIdentified() {
        return !manufacturer.isEmpty() || !vin.isEmpty();
    }

    /** "CHEVROLET JOY" / "CHEVROLET" / "VEHÍCULO SIN VIN". */
    public String displayName() {
        String name = (manufacturer + " " + model.toUpperCase(Locale.ROOT)).trim();
        if (!name.isEmpty()) return name;
        return vin.isEmpty() ? "VEHÍCULO SIN VIN" : "VIN " + vin;
    }

    /** "2023 · 1.4L · GASOLINA". */
    public String specs() {
        StringBuilder sb = new StringBuilder();
        if (modelYear > 0) sb.append(modelYear);
        if (!Double.isNaN(displacementL)) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(String.format(Locale.US, "%.1fL", displacementL));
        }
        if (!fuelType.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(fuelType.toUpperCase(Locale.ROOT));
        }
        return sb.toString();
    }

    public double calibratedFuelSinceFill() {
        return rawFuelSinceFillL * calibration;
    }

    /**
     * Registra un tanqueo. Con dos tanqueos llenos seguidos (más los parciales intermedios),
     * compara los litros reales cargados contra los calculados y ajusta la calibración.
     * Devuelve un mensaje para el usuario.
     */
    public String registerFill(double liters, boolean full) {
        if (!full) {
            pendingLiters += liters;
            return String.format(Locale.US,
                    "Tanqueo parcial de %.1f L registrado. La calibración se hará en el próximo tanqueo lleno.", liters);
        }
        String msg;
        double realLiters = pendingLiters + liters;
        if (lastFillFull && rawFuelSinceFillL > 1.0 && kmSinceFill > 20) {
            double measured = realLiters / rawFuelSinceFillL; // factor que hace coincidir el cálculo
            lastTankKmPerL = kmSinceFill / realLiters;
            if (measured >= 0.5 && measured <= 2.0) {
                double previous = calibration;
                calibration = calibratedFills == 0 ? measured : calibration * 0.6 + measured * 0.4;
                calibratedFills++;
                msg = String.format(Locale.US,
                        "Consumo real del tanque: %.1f km/L (%.0f km con %.1f L).\nLa app calculó %.1f L; corrección %.2f → %.2f.",
                        lastTankKmPerL, kmSinceFill, realLiters, rawFuelSinceFillL * previous, previous, calibration);
            } else {
                msg = String.format(Locale.US,
                        "Consumo real del tanque: %.1f km/L. La diferencia con el cálculo es demasiado grande (×%.2f); "
                                + "¿se usó la app en todos los recorridos? No se ajustó la calibración.",
                        lastTankKmPerL, measured);
            }
        } else if (lastFillFull) {
            msg = "Tanqueo lleno registrado. Se necesitan al menos 20 km recorridos con la app para calibrar.";
        } else {
            msg = "Tanqueo lleno registrado. Desde ahora se mide el consumo; en el próximo tanqueo lleno se calibrará.";
        }
        lastFillFull = true;
        pendingLiters = 0;
        rawFuelSinceFillL = 0;
        kmSinceFill = 0;
        return msg;
    }
}
