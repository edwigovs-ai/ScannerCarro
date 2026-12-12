package com.machine.outdoors.scannercarro.obd;

import java.util.HashMap;
import java.util.Map;

/**
 * Extrae el VIN de la respuesta del ELM327 a "0902" y lo decodifica sin conexión:
 * fabricante y país por el WMI (caracteres 1-3) y año modelo por el carácter 10.
 * El modelo comercial y la cilindrada NO están en el VIN de forma estándar.
 */
public final class VinDecoder {

    private static final Map<String, String[]> WMI = new HashMap<>();

    static {
        // Sudamérica
        put("9BG", "CHEVROLET", "Brasil");
        put("9BW", "VOLKSWAGEN", "Brasil");
        put("9BD", "FIAT", "Brasil");
        put("9BF", "FORD", "Brasil");
        put("9BR", "TOYOTA", "Brasil");
        put("9BH", "HYUNDAI", "Brasil");
        put("93H", "HONDA", "Brasil");
        put("93Y", "RENAULT", "Brasil");
        put("94D", "NISSAN", "Brasil");
        put("9GA", "CHEVROLET", "Colombia");
        put("9FB", "RENAULT", "Colombia");
        put("8AG", "CHEVROLET", "Argentina");
        put("8AJ", "TOYOTA", "Argentina");
        put("8AW", "VOLKSWAGEN", "Argentina");
        put("8AP", "FIAT", "Argentina");
        put("8AD", "PEUGEOT", "Argentina");
        put("8AF", "FORD", "Argentina");
        put("8A1", "RENAULT", "Argentina");
        // Norteamérica
        put("3G1", "CHEVROLET", "México");
        put("3GN", "CHEVROLET", "México");
        put("3N1", "NISSAN", "México");
        put("3VW", "VOLKSWAGEN", "México");
        put("3FA", "FORD", "México");
        put("3HG", "HONDA", "México");
        put("3MZ", "MAZDA", "México");
        put("3KP", "KIA", "México");
        put("1G1", "CHEVROLET", "EE. UU.");
        put("1GC", "CHEVROLET", "EE. UU.");
        put("1FA", "FORD", "EE. UU.");
        put("1FT", "FORD", "EE. UU.");
        put("1HG", "HONDA", "EE. UU.");
        put("4T1", "TOYOTA", "EE. UU.");
        put("5YJ", "TESLA", "EE. UU.");
        put("2T1", "TOYOTA", "Canadá");
        // Asia
        put("KL1", "CHEVROLET", "Corea");
        put("KLA", "CHEVROLET", "Corea");
        put("KMH", "HYUNDAI", "Corea");
        put("KNA", "KIA", "Corea");
        put("KND", "KIA", "Corea");
        put("JTD", "TOYOTA", "Japón");
        put("JT2", "TOYOTA", "Japón");
        put("JHM", "HONDA", "Japón");
        put("JN1", "NISSAN", "Japón");
        put("JM1", "MAZDA", "Japón");
        put("JS2", "SUZUKI", "Japón");
        put("JF1", "SUBARU", "Japón");
        put("JMB", "MITSUBISHI", "Japón");
        put("MA3", "SUZUKI", "India");
        put("MAL", "HYUNDAI", "India");
        put("MR0", "TOYOTA", "Tailandia");
        put("MMB", "MITSUBISHI", "Tailandia");
        put("LSG", "CHEVROLET", "China");
        put("LGW", "GREAT WALL", "China");
        put("LVV", "CHERY", "China");
        // Europa
        put("WVW", "VOLKSWAGEN", "Alemania");
        put("WV1", "VOLKSWAGEN", "Alemania");
        put("WAU", "AUDI", "Alemania");
        put("WBA", "BMW", "Alemania");
        put("WDD", "MERCEDES-BENZ", "Alemania");
        put("WDB", "MERCEDES-BENZ", "Alemania");
        put("WF0", "FORD", "Alemania");
        put("VF1", "RENAULT", "Francia");
        put("VF3", "PEUGEOT", "Francia");
        put("VF7", "CITROËN", "Francia");
        put("ZFA", "FIAT", "Italia");
        put("VSS", "SEAT", "España");
        put("TMB", "ŠKODA", "Rep. Checa");
        put("SAL", "LAND ROVER", "Reino Unido");
        put("YV1", "VOLVO", "Suecia");
    }

    private static void put(String wmi, String make, String country) {
        WMI.put(wmi, new String[]{make, country});
    }

    private VinDecoder() {}

    /**
     * Acepta tanto el formato CAN multi-trama ("014", "0:490201...", "1:...") como el
     * formato antiguo de varias líneas "49 02 0N ...". Devuelve "" si no hay un VIN válido.
     */
    public static String parseVinResponse(String raw) {
        if (raw == null) return "";
        String[] lines = raw.toUpperCase().split("[\\r\\n]+");
        boolean canFormat = false;
        for (String l : lines) {
            if (l.matches("\\s*[0-9A-F]\\s*:.*")) {
                canFormat = true;
                break;
            }
        }
        StringBuilder hex = new StringBuilder();
        for (String l : lines) {
            String line = l.trim();
            if (canFormat) {
                if (!line.matches("[0-9A-F]\\s*:.*")) continue; // salta la línea de longitud "014"
                line = line.substring(line.indexOf(':') + 1);
            }
            line = line.replaceAll("[^0-9A-F]", "");
            if (line.length() % 2 != 0) continue;
            hex.append(line);
        }
        // Decodifica todos los bytes y se queda con los caracteres válidos de un VIN.
        // Los bytes de cabecera (0x49 = 'I', 0x02, 0x01, 0x00) nunca son válidos en un VIN.
        StringBuilder chars = new StringBuilder();
        for (int i = 0; i + 1 < hex.length(); i += 2) {
            char c = (char) Integer.parseInt(hex.substring(i, i + 2), 16);
            if (isVinChar(c)) chars.append(c);
        }
        if (chars.length() < 17) return "";
        return chars.substring(chars.length() - 17);
    }

    static boolean isVinChar(char c) {
        return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z' && c != 'I' && c != 'O' && c != 'Q');
    }

    /** Fabricante y país según el WMI; si no está en la tabla devuelve "WMI XXX". */
    public static String[] manufacturer(String vin) {
        if (vin == null || vin.length() < 3) return new String[]{"", ""};
        String[] r = WMI.get(vin.substring(0, 3));
        return r != null ? r : new String[]{"WMI " + vin.substring(0, 3), ""};
    }

    /**
     * Año modelo por el carácter 10. El código se repite cada 30 años: se elige el año
     * más reciente que no supere el año siguiente al actual.
     */
    public static int modelYear(String vin, int currentYear) {
        if (vin == null || vin.length() < 10) return 0;
        String codes = "ABCDEFGHJKLMNPRSTVWXY123456789"; // 1980..2009
        int idx = codes.indexOf(vin.charAt(9));
        if (idx < 0) return 0;
        int year = 1980 + idx;
        while (year + 30 <= currentYear + 1) year += 30;
        return year;
    }
}
