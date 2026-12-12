package com.machine.outdoors.scannercarro.obd;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.machine.outdoors.scannercarro.model.DiagnosticReport;
import com.machine.outdoors.scannercarro.model.DtcCode;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class DtcParserTest {

    @Test
    public void decodesSystemLetters() {
        assertEquals("P0420", DtcParser.decode("0420"));
        assertEquals("P0171", DtcParser.decode("0171"));
        assertEquals("C0035", DtcParser.decode("4035"));
        assertEquals("B1234", DtcParser.decode("9234"));
        assertEquals("U0100", DtcParser.decode("C100"));
        assertEquals("P2A00", DtcParser.decode("2A00"));
    }

    @Test
    public void parsesCanSingleFrameWithCount() {
        assertEquals(Arrays.asList("P0420", "P0171"), DtcParser.parse("430204200171", 0x43));
        assertEquals(Arrays.asList("P0133"), DtcParser.parse("43 01 01 33", 0x43));
    }

    @Test
    public void parsesCanMultiFrame() {
        // 4 códigos: 43 04 0133 0300 0420 0171 -> 10 bytes en dos tramas
        String raw = "00A\r0:43040133030004\r1:200171";
        assertEquals(Arrays.asList("P0133", "P0300", "P0420", "P0171"), DtcParser.parse(raw, 0x43));
    }

    @Test
    public void parsesLegacyLinesWithPadding() {
        String raw = "43 01 33 00 00 00 00\r43 04 20 01 71 03 00";
        assertEquals(Arrays.asList("P0133", "P0420", "P0171", "P0300"), DtcParser.parse(raw, 0x43));
    }

    @Test
    public void noCodes() {
        assertEquals(Collections.emptyList(), DtcParser.parse("4300", 0x43));
        assertEquals(Collections.emptyList(), DtcParser.parse("NO DATA", 0x43));
        assertEquals(Collections.emptyList(), DtcParser.parse("43 00 00 00 00 00 00", 0x43));
        assertEquals(Collections.emptyList(), DtcParser.parse(null, 0x43));
    }

    @Test
    public void pendingAndPermanentModes() {
        assertEquals(Arrays.asList("P0300"), DtcParser.parse("47010300", 0x47));
        assertEquals(Arrays.asList("P0420"), DtcParser.parse("4A010420", 0x4A));
        assertTrue(DtcParser.parse("47010300", 0x43).isEmpty()); // otro modo
    }

    @Test
    public void severalEcusOnSeparateLines() {
        String raw = "43010420\r43010700";
        assertEquals(Arrays.asList("P0420", "P0700"), DtcParser.parse(raw, 0x43));
    }

    @Test
    public void databaseDescribesKnownAndUnknownCodes() {
        DtcCode c = DtcDatabase.lookup("P0420", DtcCode.CONFIRMED);
        assertTrue(c.getDescription().contains("catalizador"));
        assertEquals(DtcCode.CONFIRMED, c.getType());
        assertTrue(DtcDatabase.lookup("P1234", DtcCode.PENDING).getDescription().contains("fabricante"));
        assertTrue(DtcDatabase.lookup("P0399", DtcCode.PENDING).getDescription().contains("encendido"));
    }

    @Test
    public void readinessStatusSparkIgnition() {
        // MIL encendida, 2 códigos; continuos disponibles y completos; catalizador, EVAP, O2 y calefactor O2
        DiagnosticReport r = DiagnosticReport.fromStatus(0x82, 0x07, 0x65, 0x04);
        assertTrue(r.milOn);
        assertEquals(2, r.reportedCount);
        assertFalse(r.compressionIgnition);
        assertEquals(1, r.incompleteMonitors()); // EVAP (bit 2 de D)
        DiagnosticReport.Monitor evap = null;
        for (DiagnosticReport.Monitor m : r.monitors) if (m.name.contains("EVAP")) evap = m;
        assertTrue(evap.available);
        assertFalse(evap.complete);
    }

    @Test
    public void emulatorCodesFlow() throws Exception {
        EmulatedElmLink elm = new EmulatedElmLink();
        assertEquals(Arrays.asList("P0420", "P0171"), DtcParser.parse(elm.exchange("03", 500), 0x43));
        assertEquals("44", elm.exchange("04", 500));
        assertTrue(DtcParser.parse(elm.exchange("03", 500), 0x43).isEmpty());
        assertEquals(Arrays.asList("P0420"), DtcParser.parse(elm.exchange("0A", 500), 0x4A));
    }
}
