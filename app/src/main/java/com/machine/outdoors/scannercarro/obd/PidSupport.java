package com.machine.outdoors.scannercarro.obd;

import java.util.BitSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * PIDs del modo 01 que la ECU declara soportar (respuestas a 0100, 0120, 0140...).
 * Cada respuesta trae 4 bytes: el bit más alto es el PID base+1 y el más bajo base+32,
 * que a su vez indica si existe la siguiente tabla.
 */
public final class PidSupport {

    private final BitSet supported = new BitSet(256);
    private boolean detected = false;

    /** Registra la respuesta a "01XX" (XX = base). Devuelve true si la ECU respondió. */
    public boolean addResponse(int base, String raw) {
        if (raw == null) return false;
        String clean = raw.replaceAll("\\s", "").toUpperCase();
        Pattern p = Pattern.compile(String.format("41%02X([0-9A-F]{8})", base));
        Matcher m = p.matcher(clean);
        boolean any = false;
        while (m.find()) { // varias ECUs pueden responder: se unen sus PIDs
            long bits = Long.parseLong(m.group(1), 16);
            for (int i = 0; i < 32; i++) {
                if ((bits & (1L << (31 - i))) != 0) supported.set(base + 1 + i);
            }
            any = true;
        }
        if (any) detected = true;
        return any;
    }

    /** ¿La tabla base+0x20 existe? (bit del PID base+32). */
    public boolean hasNextTable(int base) {
        return supported.get(base + 0x20);
    }

    /** Si no se pudo detectar nada, se asume soportado para no perder datos. */
    public boolean has(int pid) {
        return !detected || supported.get(pid);
    }

    public boolean isDetected() {
        return detected;
    }

    public int count() {
        return supported.cardinality();
    }
}
