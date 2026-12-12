package com.machine.outdoors.scannercarro.obd;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Decodifica las respuestas del ELM327 a los modos 03 (códigos confirmados), 07 (pendientes)
 * y 0A (permanentes). Acepta:
 *  - CAN (ISO 15765): "43" + cantidad + pares de bytes, en una trama o en varias ("0:", "1:"...).
 *  - Protocolos antiguos (ISO 9141/KWP/J1850): líneas "43" + 6 bytes (3 códigos, relleno 0000).
 */
public final class DtcParser {

    private DtcParser() {}

    /** @param responseMode 0x43, 0x47 o 0x4A según el modo consultado. */
    public static List<String> parse(String raw, int responseMode) {
        Set<String> codes = new LinkedHashSet<>();
        if (raw == null) return new ArrayList<>(codes);
        String mode = String.format("%02X", responseMode);

        String[] lines = raw.toUpperCase(Locale.US).split("[\\r\\n]+");
        boolean canFrames = false;
        for (String l : lines) {
            if (l.trim().matches("[0-9A-F]\\s*:.*")) {
                canFrames = true;
                break;
            }
        }

        List<String> messages = new ArrayList<>();
        if (canFrames) {
            StringBuilder sb = new StringBuilder();
            for (String l : lines) {
                String line = l.trim();
                if (!line.matches("[0-9A-F]\\s*:.*")) continue; // línea de longitud
                sb.append(line.substring(line.indexOf(':') + 1).replaceAll("[^0-9A-F]", ""));
            }
            messages.add(sb.toString());
        } else {
            for (String l : lines) messages.add(l.replaceAll("[^0-9A-F]", ""));
        }

        for (String msg : messages) {
            if (!msg.startsWith(mode) || msg.length() % 2 != 0) continue;
            String data = msg.substring(2);
            int bytes = data.length() / 2;
            if (bytes % 2 == 1) {
                // CAN: el primer byte es la cantidad de códigos
                int count = Integer.parseInt(data.substring(0, 2), 16);
                data = data.substring(2);
                if (count * 4 < data.length()) data = data.substring(0, count * 4);
            }
            for (int i = 0; i + 4 <= data.length(); i += 4) {
                String pair = data.substring(i, i + 4);
                if (pair.equals("0000")) continue;
                codes.add(decode(pair));
            }
        }
        return new ArrayList<>(codes);
    }

    /** "0420" -> "P0420", "C123" -> "U0123"... */
    public static String decode(String twoBytesHex) {
        int a = Integer.parseInt(twoBytesHex.substring(0, 2), 16);
        char system = "PCBU".charAt(a >> 6);
        int d1 = (a >> 4) & 0x3;
        int d2 = a & 0xF;
        return String.format(Locale.US, "%c%d%X%s", system, d1, d2, twoBytesHex.substring(2, 4));
    }
}
