package com.machine.outdoors.scannercarro.obd;

/**
 * Cálculo físico del caudal de combustible a partir de lo que la ECU realmente reporta.
 * Usa, en orden de preferencia:
 *  1. PID 015E  - caudal de combustible medido por la ECU (L/h).
 *  2. PID 0110  - flujo de aire MAF (g/s).
 *  3. PID 010B + 010F - presión del múltiple y temperatura de admisión (speed-density),
 *     que requiere la cilindrada y una eficiencia volumétrica (ajustada con los tanqueos).
 * Sobre el aire aplica la relación estequiométrica del combustible, la lambda comandada
 * (PID 0144) y los ajustes de combustible STFT/LTFT, y detecta el corte de inyección.
 * Clase sin dependencias de Android para poder probarla con JUnit.
 */
public final class FuelModel {

    /** Constante específica del aire seco en kPa·L/(g·K). */
    static final double R_AIR = 0.287058;
    static final double DEFAULT_IAT_C = 25.0;

    public enum Source {
        ECU_FUEL_RATE("Caudal ECU (PID 5E)"),
        MAF("Sensor MAF"),
        SPEED_DENSITY("MAP + temp. admisión"),
        NONE("Sin datos suficientes");

        public final String label;

        Source(String label) {
            this.label = label;
        }
    }

    /** Propiedades del combustible y del motor. Inmutable. */
    public static final class Config {
        public final double displacementL;   // NaN si se desconoce
        public final double volumetricEff;   // 0..1, solo para speed-density
        public final double calibration;     // factor aprendido de los tanqueos
        public final double stoichAfr;       // relación aire/combustible estequiométrica (masa)
        public final double densityGPerL;    // densidad del combustible

        public Config(double displacementL, double volumetricEff, double calibration,
                      double stoichAfr, double densityGPerL) {
            this.displacementL = displacementL;
            this.volumetricEff = volumetricEff;
            this.calibration = calibration;
            this.stoichAfr = stoichAfr;
            this.densityGPerL = densityGPerL;
        }

        public Config withFuel(double stoichAfr, double densityGPerL) {
            return new Config(displacementL, volumetricEff, calibration, stoichAfr, densityGPerL);
        }

        public static Config gasoline(double displacementL, double ve, double calibration) {
            return new Config(displacementL, ve, calibration, 14.7, 745.0);
        }
    }

    /** Lecturas de un ciclo. NaN = no disponible. */
    public static final class Sample {
        public double rpm = Double.NaN;
        public double speedKmh = Double.NaN;
        public double mapKpa = Double.NaN;
        public double iatC = Double.NaN;
        public double mafGps = Double.NaN;
        public double ecuFuelRateLph = Double.NaN;
        public double lambda = Double.NaN;
        public double stft = 0;
        public double ltft = 0;
        public double engineLoad = Double.NaN;
        public int fuelSystemStatus = -1;
    }

    public static final class Result {
        public final double rawLph;     // sin factor de calibración
        public final double lph;        // calibrado
        public final Source source;
        public final boolean fuelCut;

        Result(double rawLph, double calibration, Source source, boolean fuelCut) {
            this.rawLph = rawLph;
            this.lph = rawLph * calibration;
            this.source = source;
            this.fuelCut = fuelCut;
        }
    }

    private FuelModel() {}

    /** Aire aspirado por speed-density, en g/s. */
    public static double speedDensityAirGps(double rpm, double mapKpa, double iatC, double displacementL, double ve) {
        double tempK = (Double.isNaN(iatC) ? DEFAULT_IAT_C : iatC) + 273.15;
        // Motor de 4 tiempos: un llenado de cilindrada cada 2 revoluciones
        double litersPerSecond = (rpm / 120.0) * displacementL * ve;
        return litersPerSecond * mapKpa / (R_AIR * tempK);
    }

    /** Relación estequiométrica y densidad de una mezcla gasolina/etanol (fracción 0..1 de etanol). */
    public static double[] ethanolBlend(double ethanolFraction) {
        double e = Math.max(0, Math.min(1, ethanolFraction));
        return new double[]{14.7 * (1 - e) + 9.0 * e, 745.0 * (1 - e) + 789.0 * e};
    }

    public static Result compute(Sample s, Config c) {
        if (Double.isNaN(s.rpm) || s.rpm < 300) {
            return new Result(0, c.calibration, Source.NONE, false);
        }

        // Corte de inyección en desaceleración: lazo abierto "por condiciones de manejo"
        // con carga muy baja y el carro rodando. Las ECUs reportan estado 4 en ese caso.
        boolean cut = s.fuelSystemStatus == 4
                && !Double.isNaN(s.engineLoad) && s.engineLoad < 20
                && s.rpm > 1000
                && !Double.isNaN(s.speedKmh) && s.speedKmh > 5;

        if (!Double.isNaN(s.ecuFuelRateLph)) {
            return new Result(cut ? 0 : s.ecuFuelRateLph, c.calibration, Source.ECU_FUEL_RATE, cut);
        }

        double airGps;
        Source source;
        if (!Double.isNaN(s.mafGps)) {
            airGps = s.mafGps;
            source = Source.MAF;
        } else if (!Double.isNaN(s.mapKpa) && !Double.isNaN(c.displacementL) && c.displacementL > 0) {
            airGps = speedDensityAirGps(s.rpm, s.mapKpa, s.iatC, c.displacementL, c.volumetricEff);
            source = Source.SPEED_DENSITY;
        } else {
            return new Result(Double.NaN, c.calibration, Source.NONE, false);
        }
        if (cut) return new Result(0, c.calibration, source, true);

        double lambda = (!Double.isNaN(s.lambda) && s.lambda > 0.5 && s.lambda < 1.6) ? s.lambda : 1.0;
        double trim = 1.0 + (s.stft + s.ltft) / 100.0;
        trim = Math.max(0.7, Math.min(1.3, trim));

        double fuelGps = airGps / (c.stoichAfr * lambda) * trim;
        double lph = fuelGps * 3600.0 / c.densityGPerL;
        return new Result(lph, c.calibration, source, false);
    }
}
