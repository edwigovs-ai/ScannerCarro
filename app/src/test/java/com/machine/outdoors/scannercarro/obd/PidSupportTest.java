package com.machine.outdoors.scannercarro.obd;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PidSupportTest {

    @Test
    public void decodesStandardBitmask() {
        // Ejemplo clásico: BE 1F A8 13 -> 01,03-07,0C-11,13,15,1C,1F,20
        PidSupport s = new PidSupport();
        assertTrue(s.addResponse(0x00, "41 00 BE 1F A8 13"));
        int[] yes = {0x01, 0x03, 0x04, 0x05, 0x06, 0x07, 0x0C, 0x0D, 0x0E, 0x0F, 0x10, 0x11, 0x13, 0x15, 0x1C, 0x1F, 0x20};
        for (int p : yes) assertTrue("PID " + p, s.has(p));
        assertFalse(s.has(0x02));
        assertFalse(s.has(0x0B));
        assertFalse(s.has(0x5E));
        assertTrue(s.hasNextTable(0x00));
    }

    @Test
    public void mergesSeveralEcus() {
        PidSupport s = new PidSupport();
        s.addResponse(0x00, "4100800000004100000000010");
        assertTrue(s.has(0x01));
    }

    @Test
    public void undetectedAssumesSupported() {
        PidSupport s = new PidSupport();
        assertFalse(s.addResponse(0x00, "UNABLE TO CONNECT"));
        assertTrue(s.has(0x46));
    }

    @Test
    public void emulatorTablesAreConsistent() throws Exception {
        EmulatedElmLink elm = new EmulatedElmLink();
        PidSupport s = new PidSupport();
        for (int base = 0; base <= 0xA0; base += 0x20) {
            if (!s.addResponse(base, elm.exchange(String.format("01%02X", base), 500)) || !s.hasNextTable(base)) break;
        }
        assertTrue(s.has(0x0B));
        assertTrue(s.has(0x46));
        assertTrue(s.has(0x51));
        assertFalse(s.has(0x10));   // sin MAF: usa speed-density
        assertFalse(s.has(0x5E));
    }
}
