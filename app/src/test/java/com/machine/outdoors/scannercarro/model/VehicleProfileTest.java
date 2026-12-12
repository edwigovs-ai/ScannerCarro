package com.machine.outdoors.scannercarro.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VehicleProfileTest {

    @Test
    public void firstFullFillStartsMeasuring() {
        VehicleProfile p = VehicleProfile.empty("X");
        p.rawFuelSinceFillL = 12;
        p.kmSinceFill = 100;
        p.registerFill(30, true);
        assertTrue(p.lastFillFull);
        assertEquals(1.0, p.calibration, 0);
        assertEquals(0, p.rawFuelSinceFillL, 0);
        assertEquals(0, p.kmSinceFill, 0);
    }

    @Test
    public void fullToFullCalibrates() {
        VehicleProfile p = VehicleProfile.empty("X");
        p.lastFillFull = true;
        p.rawFuelSinceFillL = 30;   // la app calculó 30 L
        p.kmSinceFill = 400;
        p.registerFill(33, true);   // el surtidor marcó 33 L
        assertEquals(1.1, p.calibration, 1e-9);
        assertEquals(400 / 33.0, p.lastTankKmPerL, 1e-9);
        assertEquals(1, p.calibratedFills);
    }

    @Test
    public void partialFillsAreAddedToNextFull() {
        VehicleProfile p = VehicleProfile.empty("X");
        p.lastFillFull = true;
        p.rawFuelSinceFillL = 40;
        p.kmSinceFill = 500;
        p.registerFill(10, false);
        assertEquals(40, p.rawFuelSinceFillL, 0); // no reinicia
        p.registerFill(30, true);
        assertEquals(1.0, p.calibration, 1e-9);   // 10 + 30 = 40 L reales
    }

    @Test
    public void laterCalibrationsAreSmoothed() {
        VehicleProfile p = VehicleProfile.empty("X");
        p.lastFillFull = true;
        p.calibration = 1.1;
        p.calibratedFills = 1;
        p.rawFuelSinceFillL = 30;
        p.kmSinceFill = 400;
        p.registerFill(30, true);  // esta vez coincide: medido 1.0
        assertEquals(1.1 * 0.6 + 1.0 * 0.4, p.calibration, 1e-9);
    }

    @Test
    public void absurdRatioIsIgnored() {
        VehicleProfile p = VehicleProfile.empty("X");
        p.lastFillFull = true;
        p.rawFuelSinceFillL = 5;
        p.kmSinceFill = 300;
        p.registerFill(40, true);  // x8: la app no midió todos los recorridos
        assertEquals(1.0, p.calibration, 0);
        assertFalse(p.calibratedFills > 0);
    }
}
