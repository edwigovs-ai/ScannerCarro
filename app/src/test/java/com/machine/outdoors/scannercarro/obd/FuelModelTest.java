package com.machine.outdoors.scannercarro.obd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FuelModelTest {

    private static FuelModel.Sample cruise() {
        FuelModel.Sample s = new FuelModel.Sample();
        s.rpm = 2000;
        s.speedKmh = 60;
        s.mapKpa = 40;
        s.iatC = 27;
        s.engineLoad = 35;
        s.fuelSystemStatus = 2;
        return s;
    }

    @Test
    public void speedDensityUsesIdealGasLaw() {
        // 2000 rpm, 40 kPa, 27 °C, 1.4 L, VE 85 % -> 9.21 g/s de aire
        double air = FuelModel.speedDensityAirGps(2000, 40, 27, 1.4, 0.85);
        assertEquals(9.207, air, 0.01);
    }

    @Test
    public void speedDensityCruiseIsPlausible() {
        FuelModel.Result r = FuelModel.compute(cruise(), FuelModel.Config.gasoline(1.4, 0.85, 1.0));
        assertEquals(FuelModel.Source.SPEED_DENSITY, r.source);
        assertEquals(3.027, r.lph, 0.01);          // L/h
        assertEquals(19.8, 60 / r.lph, 0.1);       // km/L a 60 km/h
    }

    @Test
    public void mafHasPriorityOverMap() {
        FuelModel.Sample s = cruise();
        s.mafGps = 10.0;
        FuelModel.Result r = FuelModel.compute(s, FuelModel.Config.gasoline(Double.NaN, 0.85, 1.0));
        assertEquals(FuelModel.Source.MAF, r.source);
        assertEquals(10.0 / 14.7 * 3600 / 745, r.lph, 1e-6);
    }

    @Test
    public void ecuFuelRateIsUsedDirectly() {
        FuelModel.Sample s = cruise();
        s.mafGps = 10.0;
        s.ecuFuelRateLph = 2.5;
        FuelModel.Result r = FuelModel.compute(s, FuelModel.Config.gasoline(1.4, 0.85, 1.0));
        assertEquals(FuelModel.Source.ECU_FUEL_RATE, r.source);
        assertEquals(2.5, r.lph, 1e-9);
    }

    @Test
    public void lambdaAndTrimsAdjustFuel() {
        FuelModel.Sample s = cruise();
        s.mafGps = 10.0;
        s.lambda = 0.9;   // mezcla rica comandada
        s.stft = 3;
        s.ltft = 2;       // +5 % de inyección
        FuelModel.Result r = FuelModel.compute(s, FuelModel.Config.gasoline(Double.NaN, 0.85, 1.0));
        assertEquals(10.0 / (14.7 * 0.9) * 1.05 * 3600 / 745, r.lph, 1e-6);
    }

    @Test
    public void decelerationFuelCutIsZero() {
        FuelModel.Sample s = cruise();
        s.fuelSystemStatus = 4;
        s.engineLoad = 6;
        s.mapKpa = 20;
        FuelModel.Result r = FuelModel.compute(s, FuelModel.Config.gasoline(1.4, 0.85, 1.0));
        assertTrue(r.fuelCut);
        assertEquals(0, r.lph, 0);
    }

    @Test
    public void powerEnrichmentIsNotFuelCut() {
        FuelModel.Sample s = cruise();
        s.fuelSystemStatus = 4;  // lazo abierto, pero a carga alta
        s.engineLoad = 85;
        assertTrue(FuelModel.compute(s, FuelModel.Config.gasoline(1.4, 0.85, 1.0)).lph > 0);
    }

    @Test
    public void calibrationScalesOnlyCalibratedRate() {
        FuelModel.Result r = FuelModel.compute(cruise(), FuelModel.Config.gasoline(1.4, 0.85, 1.1));
        assertEquals(r.rawLph * 1.1, r.lph, 1e-9);
    }

    @Test
    public void withoutAirDataThereIsNoEstimate() {
        FuelModel.Result r = FuelModel.compute(cruise(), FuelModel.Config.gasoline(Double.NaN, 0.85, 1.0));
        assertEquals(FuelModel.Source.NONE, r.source);
        assertTrue(Double.isNaN(r.lph));
    }

    @Test
    public void engineOffConsumesNothing() {
        FuelModel.Sample s = cruise();
        s.rpm = 0;
        assertEquals(0, FuelModel.compute(s, FuelModel.Config.gasoline(1.4, 0.85, 1.0)).lph, 0);
    }
}
