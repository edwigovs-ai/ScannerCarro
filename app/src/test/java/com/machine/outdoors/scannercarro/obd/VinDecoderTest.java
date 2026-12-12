package com.machine.outdoors.scannercarro.obd;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class VinDecoderTest {

    @Test
    public void parsesCanMultiFrameResponse() {
        // VIN 1G1JC5444R7252367 en tramas ISO 15765 (ATS0, ATH0)
        String raw = "014\r0:490201314731\r1:4A433534343452\r2:37323532333637";
        assertEquals("1G1JC5444R7252367", VinDecoder.parseVinResponse(raw));
    }

    @Test
    public void parsesCanResponseWithSpaces() {
        String raw = "014\r0: 49 02 01 31 47 31\r1: 4A 43 35 34 34 34 52\r2: 37 32 35 32 33 36 37";
        assertEquals("1G1JC5444R7252367", VinDecoder.parseVinResponse(raw));
    }

    @Test
    public void parsesEmulatorVin() throws Exception {
        String raw = new EmulatedElmLink().exchange("0902", 1000);
        assertEquals(EmulatedElmLink.DEMO_VIN, VinDecoder.parseVinResponse(raw));
    }

    @Test
    public void parsesLegacyMultiLineResponse() {
        // Formato ISO 9141 / KWP: 5 líneas "49 02 0N" + 4 bytes
        String raw = "49 02 01 00 00 00 31\r49 02 02 47 31 4A 43\r49 02 03 35 34 34 34\r"
                + "49 02 04 52 37 32 35\r49 02 05 32 33 36 37";
        assertEquals("1G1JC5444R7252367", VinDecoder.parseVinResponse(raw));
    }

    @Test
    public void noDataGivesEmptyVin() {
        assertEquals("", VinDecoder.parseVinResponse("NO DATA"));
        assertEquals("", VinDecoder.parseVinResponse(null));
    }

    @Test
    public void decodesManufacturerAndYear() {
        assertEquals("CHEVROLET", VinDecoder.manufacturer("9BGKL69T0PB100001")[0]);
        assertEquals("Brasil", VinDecoder.manufacturer("9BGKL69T0PB100001")[1]);
        assertEquals("WMI ZZZ", VinDecoder.manufacturer("ZZZ00000000000000")[0]);
        assertEquals(2023, VinDecoder.modelYear("9BGKL69T0PB100001", 2026));
        assertEquals(2010, VinDecoder.modelYear("9BGKL69T0AB100001", 2026));
        assertEquals(2000, VinDecoder.modelYear("9BGKL69T0YB100001", 2026));
        assertEquals(2027, VinDecoder.modelYear("9BGKL69T0VB100001", 2026));
        assertEquals(1997, VinDecoder.modelYear("9BGKL69T0VB100001", 2020));
    }
}
